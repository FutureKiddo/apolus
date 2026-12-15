// El sonido de Apolus en el PC: ffmpeg descodifica cualquier cosa (mp3, flac, opus, el audio de YouTube…) a PCM de
// 48 kHz en coma flotante, Apolus le pone el volumen (y el de «Igualar el volumen») y lo pasa a 16 bits con un limitador
// suave: muchos MP3 de ahora pasan del máximo al descodificarlos (squabble up, +1,4 dB) y, recortados a lo bruto, los
// graves «petaban». Luego Java lo manda al altavoz. De paso, cada trozo pasa por el analizador (Espectro), igual que en el
// móvil, para el visualizador, los fondos que bailan y el borde de luz. Pausar es dejar de escribir (con un fundido),
// y saltar a otro punto es volver a arrancar ffmpeg desde ahí.
package com.nocheconfy.apolus.musica

import com.nocheconfy.apolus.datos.Op
import java.io.File
import java.io.InputStream
import com.nocheconfy.apolus.sonido.Cadena
import java.nio.ByteBuffer
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioSystem
import javax.sound.sampled.SourceDataLine
import kotlin.concurrent.thread

class Motor {
    companion object {
        const val HZ = 48_000
        private const val MARCO = 4 // 2 canales × 16 bits
        /** Lo que se deja escrito antes de que el altavoz arranque (150 ms). */
        private const val PREVIO = HZ * MARCO * 15 / 100

        private var exe: String? = null
        private var probe: String? = null

        /** ffmpeg: el que va junto a Apolus, el del PATH o el de winget. */
        fun ffmpeg(): String? = exe ?: buscar("ffmpeg.exe")?.also { exe = it }

        fun ffprobe(): String? = probe ?: buscar("ffprobe.exe")?.also { probe = it }

        private fun buscar(nombre: String): String? {
            val junto = System.getProperty("compose.application.resources.dir")?.let { File(it, nombre) }
            if (junto?.exists() == true) return junto.path
            System.getenv("PATH").orEmpty().split(';').map { File(it.trim(), nombre) }.firstOrNull { it.exists() }?.let { return it.path }
            val winget = File(System.getenv("LOCALAPPDATA").orEmpty(), "Microsoft\\WinGet\\Packages")
            return winget.listFiles { f -> f.name.startsWith("Gyan.FFmpeg") }?.firstNotNullOfOrNull { p ->
                p.walkTopDown().maxDepth(3).firstOrNull { it.name.equals(nombre, true) }?.path
            }
        }
    }

    private val formato = AudioFormat(HZ.toFloat(), 16, 2, true, false)
    private var linea: SourceDataLine? = null
    private val cerrojo = Object()

    @Volatile private var proceso: Process? = null
    @Volatile private var hilo: Thread? = null
    /** El altavoz espera a tener sonido dentro para arrancar (ver bucle). */
    @Volatile private var porArrancar = false
    @Volatile private var vez = 0
    @Volatile private var pausado = false
    @Volatile private var inicioMs = 0L
    @Volatile private var marcosAlEmpezar = 0L
    @Volatile private var ganancia = 0f
    @Volatile private var objetivo = 1f
    @Volatile private var pasoFundido = 1f

    /** «Igualar el volumen»: lo que se multiplica esta canción (se llega poco a poco, en ~1,5 s). */
    @Volatile var igualar = 1f
    private var igualActual = 1f

    /** Volumen de Apolus (0..1), aparte del de Windows. */
    private val mudo = System.getProperty("apolus.mudo") != null
    val volumen: Float get() = if (mudo) 0f else Op.volumen.v

    val activo: Boolean get() = proceso != null

    // para las pruebas: cuándo empezó a sonar desde que se pidió y cuántas veces se quedó el altavoz sin nada (un corte
    // así es lo que se oye como un «petardeo»)
    @Volatile private var pedidoEn = 0L
    @Volatile private var sonoEn = 0L
    @Volatile private var vacios = 0
    @Volatile private var vaciosPrimerSegundo = 0

    @Volatile private var deAhora = ""

    /** Si la que acaba de sonar se quedó sin sonido alguna vez: una línea en sonido.log (para saber si petardea). */
    private fun apuntarCortes() {
        if (vacios == 0 || deAhora.isEmpty()) return
        val nombre = deAhora.substringAfterLast('/').substringAfterLast(File.separatorChar)
        val linea = "${java.time.LocalDateTime.now().withNano(0)} · $nombre · ${diagnostico()}" + System.lineSeparator()
        runCatching {
            val f = File(com.nocheconfy.apolus.plataforma.Contexto.app.filesDir, "sonido.log")
            if (f.length() > 200_000) f.delete()
            f.appendText(linea)
        }
    }

    /** «arranca en N ms · M cortes (K en el primer segundo)» de la canción de ahora. */
    fun diagnostico(): String =
        "arranca en ${if (sonoEn > 0) "${(sonoEn - pedidoEn) / 1_000_000} ms" else "—"} · $vacios cortes ($vaciosPrimerSegundo en el primer segundo)"

    private fun linea(): SourceDataLine = linea ?: AudioSystem.getSourceDataLine(formato).also {
        // ≈250 ms: con 120 ms cualquier tirón del ordenador (al cambiar de canción se carga la portada, la letra, los
        // colores…) lo dejaba sin sonido un instante y petardeaba. Saltar sigue siendo al momento (se vacía), el
        // visualizador se acompasa solo (Espectro) y la pausa se funde igual.
        it.open(formato, HZ * MARCO * 25 / 100)
        linea = it
    }

    /** Toca [fuente] (un archivo o una dirección http) desde [desdeMs]. [alAcabar]: al llegar al final; [alFallar]: si no suena. */
    fun abrir(fuente: String, desdeMs: Long, sonar: Boolean, alAcabar: () -> Unit, alFallar: (String) -> Unit) {
        parar()
        // que la anterior suelte el altavoz: si no, lo último que escribía se colaba al empezar esta
        hilo?.let { if (it !== Thread.currentThread()) runCatching { it.join(300) } }
        val ff = ffmpeg() ?: return alFallar("Falta ffmpeg en el PC")
        val mia = ++vez
        apuntarCortes()
        pedidoEn = System.nanoTime(); sonoEn = 0L; vacios = 0; vaciosPrimerSegundo = 0
        deAhora = fuente
        val l = linea()
        l.flush()
        inicioMs = desdeMs
        marcosAlEmpezar = l.longFramePosition
        pausado = !sonar
        ganancia = 0f
        objetivo = 1f
        igualActual = igualar
        pasoFundido = 1f / (HZ * 0.03f) // 30 ms al arrancar, para que no chasquee
        Espectro.formato(HZ, 2, false)
        // arranca en el bucle, cuando ya haya sonido escrito: arrancado vacío, lo primero llegaba a trompicones
        l.stop()
        porArrancar = true
        val args = buildList {
            add(ff); add("-hide_banner"); add("-loglevel"); add("error"); add("-nostdin")
            if (desdeMs > 0) { add("-ss"); add("%.3f".format(java.util.Locale.ROOT, desdeMs / 1000.0)) }
            // si lo de internet se queda sin llegar 30 s, ffmpeg vuelve a pedirlo desde donde iba (y no espera para siempre)
            if (fuente.startsWith("http")) {
                add("-reconnect"); add("1"); add("-reconnect_streamed"); add("1"); add("-reconnect_delay_max"); add("4")
                add("-rw_timeout"); add("30000000")
            }
            add("-i"); add(fuente)
            add("-vn"); add("-f"); add("f32le"); add("-acodec"); add("pcm_f32le"); add("-ac"); add("2"); add("-ar"); add("$HZ"); add("pipe:1")
        }
        val p = try {
            ProcessBuilder(args).redirectError(ProcessBuilder.Redirect.PIPE).start()
        } catch (e: Exception) {
            return alFallar("No se pudo arrancar ffmpeg")
        }
        proceso = p
        val errores = StringBuilder()
        thread(isDaemon = true, name = "ffmpeg-err") { runCatching { p.errorStream.bufferedReader().forEachLine { if (errores.length < 2000) errores.appendLine(it) } } }
        hilo = thread(isDaemon = true, name = "Apolus-sonido", priority = Thread.MAX_PRIORITY) {
            bucle(mia, p, p.inputStream, l, alAcabar) { alFallar(errores.toString().ifBlank { "No se pudo leer" }) }
        }
    }

    private fun bucle(mia: Int, p: Process, entrada: InputStream, l: SourceDataLine, alAcabar: () -> Unit, alFallar: () -> Unit) {
        // llega en flotante (8 bytes por marco estéreo) y sale en 16 bits (4 bytes por marco)
        val buf = ByteArray(16384)
        val sale = ByteArray(8192)
        // el Laboratorio (ecualizador, escenario, 8D…): uno por canción, así no se oye la cola de la anterior
        val flot = FloatArray(buf.size / 4)
        val cadena = Cadena(HZ)
        var resto = 0
        var escritos = 0L
        try {
            while (vez == mia) {
                synchronized(cerrojo) { while (pausado && vez == mia && ganancia <= 0f) cerrojo.wait(200) }
                if (vez != mia) return
                val n = entrada.read(buf, resto, buf.size - resto)
                if (n < 0) break
                val total = resto + n
                val utiles = total - total % (MARCO * 2)
                val salen = aDieciseis(buf, utiles, sale, flot, cadena)
                Espectro.alimentar(ByteBuffer.wrap(sale, 0, salen))
                if (escritos == 0L) sonoEn = System.nanoTime()
                else if (!pausado && !porArrancar && l.available() >= l.bufferSize - MARCO * 48) {
                    vacios++
                    if (System.nanoTime() - sonoEn < 1_000_000_000L) vaciosPrimerSegundo++
                }
                var hecho = 0
                while (hecho < salen && vez == mia) hecho += l.write(sale, hecho, salen - hecho)
                escritos += salen
                if (porArrancar && (escritos >= PREVIO || l.available() < sale.size)) arrancar(l)
                resto = total - utiles
                if (resto > 0) System.arraycopy(buf, utiles, buf, 0, resto)
                // terminado el fundido de pausa: se para de verdad
                if (pausado && ganancia <= 0f) synchronized(cerrojo) { l.stop() }
            }
            if (vez != mia) return
            p.waitFor()
            if (escritos == 0L) { proceso = null; alFallar(); return }
            arrancar(l) // una tan corta que no llegó a llenar lo de antes
            l.drain()
            if (vez == mia) { proceso = null; alAcabar() }
        } catch (e: Exception) {
            if (vez == mia) { proceso = null; alFallar() }
        }
    }

    private fun arrancar(l: SourceDataLine) = synchronized(cerrojo) {
        if (porArrancar && !pausado) { porArrancar = false; l.start() }
    }

    /**
     * De flotante a 16 bits: volumen, fundidos e «Igualar el volumen», y un limitador suave a partir de −1 dB (lo que pasa
     * de ahí se curva hacia el máximo en vez de recortarse). Devuelve los bytes escritos en [sale].
     */
    private fun aDieciseis(b: ByteArray, n: Int, sale: ByteArray, flot: FloatArray, cadena: Cadena?): Int {
        // primero a flotantes, y por el Laboratorio si hay algo encendido
        var j = 0
        var p = 0
        while (p < n) {
            flot[j++] = Float.fromBits((b[p].toInt() and 0xFF) or ((b[p + 1].toInt() and 0xFF) shl 8) or ((b[p + 2].toInt() and 0xFF) shl 16) or (b[p + 3].toInt() shl 24))
            p += 4
        }
        if (cadena != null && cadena.activo) cadena.procesar(flot, j / 2)
        val v = volumen.coerceIn(0f, 1f)
        var g = ganancia
        val o = objetivo
        val paso = pasoFundido
        var ig = igualActual
        val igObjetivo = igualar
        val igPaso = 1f / (HZ * 1.5f)
        val umbral = 0.891f
        val margen = 1f - umbral
        var i = 0
        var k = 0
        while (i < n) {
            if (g != o) g = if (g < o) minOf(o, g + paso) else maxOf(o, g - paso)
            if (ig != igObjetivo) ig = if (ig < igObjetivo) minOf(igObjetivo, ig + igPaso) else maxOf(igObjetivo, ig - igPaso)
            val f = g * v * v * ig
            for (c in 0 until 2) {
                var x = flot[i / 4] * f
                val a = kotlin.math.abs(x)
                if (a > umbral) x = kotlin.math.sign(x) * (umbral + margen * kotlin.math.tanh((a - umbral) / margen))
                val r = (x * 32767f).toInt().coerceIn(-32768, 32767)
                sale[k] = r.toByte()
                sale[k + 1] = (r shr 8).toByte()
                i += 4
                k += 2
            }
        }
        ganancia = g
        igualActual = ig
        return k
    }

    /** Para las pruebas: pasa un trozo flotante por la misma conversión que al sonar (volumen al máximo). */
    fun probarConversion(f32: ByteArray): ByteArray {
        ganancia = 1f; objetivo = 1f; igualActual = igualar
        val n = f32.size - f32.size % (MARCO * 2)
        val sale = ByteArray(n / 2)
        aDieciseis(f32, n, sale, FloatArray(n / 4), null)
        return sale
    }

    fun pausar() {
        if (pausado) return
        pausado = true
        val ms = if (Op.fundido.v) Op.fundidoMs.v.coerceAtLeast(1f) else 1f
        pasoFundido = 1f / (HZ * ms / 1000f)
        objetivo = 0f
        Espectro.pausado()
        if (!Op.fundido.v) { ganancia = 0f; linea?.stop() }
    }

    fun seguir() {
        if (!pausado) return
        val ms = if (Op.fundido.v) Op.fundidoMs.v.coerceAtLeast(1f) else 1f
        pasoFundido = 1f / (HZ * ms / 1000f)
        objetivo = 1f
        pausado = false
        Espectro.reanudado()
        synchronized(cerrojo) {
            if (!porArrancar) linea?.start()
            cerrojo.notifyAll()
        }
    }

    val pausa: Boolean get() = pausado

    /** Dónde va (ms): lo que ya ha sonado por el altavoz desde donde empezó. */
    fun posicionMs(): Long {
        val l = linea ?: return inicioMs
        return inicioMs + (l.longFramePosition - marcosAlEmpezar) * 1000 / HZ
    }

    fun parar() {
        apuntarCortes(); vacios = 0
        vez++
        proceso?.let { runCatching { it.destroyForcibly() } }
        proceso = null
        synchronized(cerrojo) { cerrojo.notifyAll() }
        linea?.let { it.stop(); it.flush() }
    }
}
