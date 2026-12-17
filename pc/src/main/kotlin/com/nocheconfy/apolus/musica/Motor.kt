// El sonido de Apolus en el PC: ffmpeg descodifica cualquier cosa (mp3, flac, opus, el audio de YouTube…) a PCM de
// 48 kHz en coma flotante, Apolus le pone el volumen (y el de «Igualar el volumen») y lo pasa a 16 bits con un limitador
// suave: muchos MP3 de ahora pasan del máximo al descodificarlos (squabble up, +1,4 dB) y, recortados a lo bruto, los
// graves «petaban». Luego Java lo manda al altavoz. De paso, cada trozo pasa por el analizador (Espectro), igual que en el
// móvil, para el visualizador, los fondos que bailan y el borde de luz. Pausar es dejar de escribir (con un fundido),
// y saltar a otro punto es volver a arrancar ffmpeg desde ahí.
//
// Cada canción (una «voz») se descodifica hasta 20 s por delante de lo que suena. Así, antes de llegar al final, ya se
// sabe dónde acaba de verdad (sin su silencio del final) y la siguiente ya está arrancada: entra mezclándose con la que
// acaba (Ajustes › Transición, hasta 10 s, sin su silencio del principio) o justo detrás, sin hueco, si la mezcla está
// quitada o las dos van seguidas en su disco.
package com.nocheconfy.apolus.musica

import com.nocheconfy.apolus.datos.Op
import com.nocheconfy.apolus.sonido.Cadena
import java.io.File
import java.nio.ByteBuffer
import java.util.concurrent.CopyOnWriteArraySet
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioSystem
import javax.sound.sampled.SourceDataLine
import kotlin.concurrent.thread
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/** A dónde va el sonido: el altavoz de Windows o, en las pruebas, un archivo. */
interface Altavoz {
    /** Bytes que caben en su búfer. */
    val tamano: Int
    /** Bytes libres ahora mismo en su búfer. */
    fun libre(): Int
    fun escribir(b: ByteArray, desde: Int, n: Int): Int
    fun arrancar()
    fun detener()
    /** Tira lo que tiene sin sonar. */
    fun vaciar()
    /** Espera a que suene todo lo que tiene. */
    fun apurar()
    /** Marcos que ya han sonado. */
    val marcos: Long
}

private class AltavozWindows(private val l: SourceDataLine) : Altavoz {
    override val tamano: Int get() = l.bufferSize
    override fun libre() = l.available()
    override fun escribir(b: ByteArray, desde: Int, n: Int) = l.write(b, desde, n)
    override fun arrancar() = l.start()
    override fun detener() = l.stop()
    override fun vaciar() = l.flush()
    override fun apurar() = l.drain()
    override val marcos: Long get() = l.longFramePosition
}

/**
 * Para las pruebas: lo que sonaría, a un archivo (PCM de 16 bits, 48 kHz, estéreo), [ritmo] veces más rápido que un
 * altavoz (así ffmpeg tiene, en proporción, el mismo tiempo que sonando de verdad para arrancar la siguiente).
 */
class AltavozArchivo(destino: File, private val ritmo: Float = 4f) : Altavoz {
    private val salida = destino.outputStream().buffered(1 shl 16)
    @Volatile private var escritos = 0L
    private var t0 = 0L
    override val tamano = Motor.HZ
    override fun libre() = 0
    override fun escribir(b: ByteArray, desde: Int, n: Int): Int {
        if (t0 == 0L) t0 = System.nanoTime()
        salida.write(b, desde, n)
        escritos += n / 4
        val debe = (escritos * 1_000_000_000L / (Motor.HZ * ritmo)).toLong()
        val va = System.nanoTime() - t0
        if (debe > va) Thread.sleep((debe - va) / 1_000_000)
        return n
    }
    override fun arrancar() {}
    override fun detener() {}
    override fun vaciar() {}
    override fun apurar() = salida.flush()
    override val marcos: Long get() = escritos
    fun cerrar() = salida.close()
}

class Motor(private val deprueba: Altavoz? = null) {
    companion object {
        const val HZ = 48_000
        private const val MARCO = 4 // 2 canales × 16 bits (lo que va al altavoz)
        /** Lo que se deja escrito antes de que el altavoz arranque (150 ms). */
        private const val PREVIO = HZ * MARCO * 15 / 100
        /** Lo que cada canción se descodifica por delante de lo que suena (20 s): da para ver dónde acaba y mezclar 10 s. */
        private const val ADELANTO = HZ * 20
        /** Por debajo de −60 dB es silencio (al buscar dónde empieza y dónde acaba de verdad una canción). */
        private const val SILENCIO = 0.001f
        /** Lo más que se salta del silencio del principio de la que entra (8 s). */
        private const val MAX_SILENCIO_INICIO = HZ * 8
        /** Marcos por vuelta del mezclador (≈21 ms). */
        private const val BLOQUE = 1024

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

        private fun flotante(b: ByteArray, p: Int) =
            Float.fromBits((b[p].toInt() and 0xFF) or ((b[p + 1].toInt() and 0xFF) shl 8) or ((b[p + 2].toInt() and 0xFF) shl 16) or (b[p + 3].toInt() shl 24))
    }

    /** La que va después (la pone Mando): se arranca antes de que acabe la de ahora, para mezclarlas o ponerlas seguidas. */
    data class Proxima(val id: Long, val fuente: String, val igualar: Float, val mismoDisco: Boolean)

    /** Lo que sonará al acabar la de ahora (null: nada, se para). */
    @Volatile var siguiente: Proxima? = null

    /** Avisa (desde el hilo del sonido) de que ya suena [id], la siguiente; [sesion]: la de abrir() en que pasó. */
    @Volatile var alCruzar: ((id: Long, sesion: Int) -> Unit)? = null

    private val formato = AudioFormat(HZ.toFloat(), 16, 2, true, false)
    private var linea: Altavoz? = null
    private val cerrojo = Object()
    /** Todas las voces con su ffmpeg abierto (para cerrarlas al parar y para «Igualar el volumen» de la que entra). */
    private val voces = CopyOnWriteArraySet<Voz>()

    /** La que suena: la que manda en la posición. */
    @Volatile private var voz: Voz? = null
    @Volatile private var hilo: Thread? = null
    /** El altavoz espera a tener sonido dentro para arrancar (ver bucle). */
    @Volatile private var porArrancar = false
    @Volatile private var vez = 0
    @Volatile private var pausado = false
    /** El marco del altavoz en que suena lo primero que se escribe tras abrir(). */
    @Volatile private var marcoBase = 0L
    @Volatile private var ganancia = 0f
    @Volatile private var objetivo = 1f
    @Volatile private var pasoFundido = 1f

    /** De dónde sale la posición: los ms de la canción que suenan en el marco [marco] del altavoz. */
    private class Reloj(val inicioMs: Long, val marco: Long)
    @Volatile private var reloj = Reloj(0, 0)
    /** Acabada (o parada) del todo: su posición queda fija (el altavoz de Windows, ya vacío, da vueltas a su búfer). */
    @Volatile private var quieta: Long? = null

    /** Volumen de Apolus (0..1), aparte del de Windows. */
    private val mudo = System.getProperty("apolus.mudo") != null && deprueba == null
    val volumen: Float get() = if (mudo) 0f else if (deprueba != null) 1f else Op.volumen.v

    val activo: Boolean get() = voz != null

    /** Cada abrir() es una sesión nueva: lo que llega de una anterior (un alCruzar tardío) ya no vale. */
    val sesion: Int get() = vez

    // para las pruebas: cuándo empezó a sonar desde que se pidió y cuántas veces se quedó el altavoz sin nada (un corte
    // así es lo que se oye como un «petardeo»)
    @Volatile private var pedidoEn = 0L
    @Volatile private var sonoEn = 0L
    @Volatile private var vacios = 0
    @Volatile private var vaciosPrimerSegundo = 0

    @Volatile private var deAhora = ""

    /** -Dapolus.trazaMotor: lo que decide el mezclador, a la consola (para las pruebas). */
    private val traza = System.getProperty("apolus.trazaMotor") != null
    private fun traza(texto: () -> String) { if (traza) System.err.println("motor: " + texto()) }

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

    private fun linea(): Altavoz = linea ?: (deprueba ?: AltavozWindows(AudioSystem.getSourceDataLine(formato).also {
        // ≈250 ms: con 120 ms cualquier tirón del ordenador (al cambiar de canción se carga la portada, la letra, los
        // colores…) lo dejaba sin sonido un instante y petardeaba. Saltar sigue siendo al momento (se vacía), el
        // visualizador se acompasa solo (Espectro) y la pausa se funde igual.
        it.open(formato, HZ * MARCO * 25 / 100)
    })).also { linea = it }

    /**
     * Toca [fuente] (un archivo o una dirección http) desde [desdeMs], con su «Igualar el volumen» [igualar]. [alAcabar]:
     * al llegar al final sin nada detrás, con la que ha acabado (la siguiente entra sola: ver [siguiente] y [alCruzar]);
     * [alFallar]: si no suena.
     */
    fun abrir(id: Long, fuente: String, desdeMs: Long, sonar: Boolean, igualar: Float, alAcabar: (id: Long) -> Unit, alFallar: (id: Long, motivo: String) -> Unit) {
        parar()
        // que la anterior suelte el altavoz: si no, lo último que escribía se colaba al empezar esta
        hilo?.let { if (it !== Thread.currentThread()) runCatching { it.join(300) } }
        if (ffmpeg() == null) return alFallar(id, "Falta ffmpeg en el PC")
        val mia = ++vez
        apuntarCortes()
        pedidoEn = System.nanoTime(); sonoEn = 0L; vacios = 0; vaciosPrimerSegundo = 0
        deAhora = fuente
        val l = linea()
        l.vaciar()
        marcoBase = l.marcos
        reloj = Reloj(desdeMs, marcoBase)
        quieta = null
        pausado = !sonar
        ganancia = 0f
        objetivo = 1f
        pasoFundido = 1f / (HZ * 0.03f) // 30 ms al arrancar, para que no chasquee
        Espectro.formato(HZ, 2, false)
        // arranca en el bucle, cuando ya haya sonido escrito: arrancado vacío, lo primero llegaba a trompicones
        l.detener()
        porArrancar = true
        val v = Voz(id, fuente, desdeMs, igualar)
        if (!v.arrancar()) return alFallar(id, v.errores())
        voz = v
        hilo = thread(isDaemon = true, name = "Apolus-sonido", priority = Thread.MAX_PRIORITY) {
            bucle(mia, v, l, alAcabar, alFallar)
        }
    }

    /** «Igualar el volumen» de la canción [id], medido ya sonando (o la que va a entrar): se llega poco a poco. */
    fun igualar(id: Long, g: Float) {
        for (v in voces) if (v.id == id) v.igualar = g
    }

    // ------------------------------------------------------------ cada canción

    /** Una canción: su ffmpeg y lo que ya ha descodificado (flotante, estéreo), esperando a sonar. */
    private inner class Voz(val id: Long, val fuente: String, desdeMs: Long, igualar: Float) {
        private val anillo = FloatArray(ADELANTO * 2)
        private val llave = Object()
        private var metidos = 0L
        private var sacados = 0L
        /** ffmpeg ya ha dado todo lo que tenía: lo que queda está en el anillo. */
        @Volatile var terminada = false
            private set
        @Volatile private var cerrada = false
        private var proceso: Process? = null
        private val avisos = StringBuilder()
        /** Desde dónde empieza (ms). */
        private val desde = desdeMs

        /** «Igualar el volumen» de esta canción: a dónde va y por dónde va (se llega poco a poco, en ~1,5 s). */
        @Volatile var igualar = igualar
        var igualActual = igualar
        /** Los ms de la canción que tiene su primer marco (más el silencio del principio, si se saltó). */
        var inicioMs = desdeMs
        /** Hasta qué marco suena (la que acaba, sin su silencio del final). */
        var fin = Long.MAX_VALUE

        val consumidos: Long get() = synchronized(llave) { sacados }
        fun hay(): Int = synchronized(llave) { (metidos - sacados).toInt() }
        /** Acabó sin dar nada: no se puede tocar. */
        val fallida: Boolean get() = terminada && synchronized(llave) { metidos == 0L }
        fun errores(): String = synchronized(avisos) { avisos.toString() }.ifBlank { "No se pudo leer" }

        fun arrancar(): Boolean {
            val ff = ffmpeg() ?: run { synchronized(avisos) { avisos.append("Falta ffmpeg en el PC") }; terminada = true; return false }
            val args = buildList {
                add(ff); add("-hide_banner"); add("-loglevel"); add("error"); add("-nostdin")
                if (desde > 0) { add("-ss"); add("%.3f".format(java.util.Locale.ROOT, desde / 1000.0)) }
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
                synchronized(avisos) { avisos.append("No se pudo arrancar ffmpeg") }
                terminada = true
                return false
            }
            proceso = p
            voces += this
            thread(isDaemon = true, name = "ffmpeg-err") {
                runCatching { p.errorStream.bufferedReader().forEachLine { synchronized(avisos) { if (avisos.length < 2000) avisos.appendLine(it) } } }
            }
            thread(isDaemon = true, name = "Apolus-descodifica", priority = Thread.NORM_PRIORITY + 2) { leer(p) }
            return true
        }

        private fun leer(p: Process) {
            val buf = ByteArray(32768)
            var resto = 0
            try {
                val entrada = p.inputStream
                while (!cerrada) {
                    val n = entrada.read(buf, resto, buf.size - resto)
                    if (n < 0) break
                    val total = resto + n
                    val utiles = total - total % 8 // un marco estéreo flotante: 8 bytes
                    meter(buf, utiles)
                    resto = total - utiles
                    if (resto > 0) System.arraycopy(buf, utiles, buf, 0, resto)
                }
                if (!cerrada) p.waitFor()
            } catch (_: Exception) {
                // cerrada a mitad (has cambiado de canción) o ffmpeg se cayó: lo que haya dado, suena
            } finally {
                synchronized(llave) { terminada = true; llave.notifyAll() }
            }
        }

        /** Mete lo descodificado en el anillo; si está lleno (20 s por delante), espera a que suene. */
        private fun meter(b: ByteArray, n: Int) {
            var p = 0
            var quedan = n / 8
            while (quedan > 0) {
                var libres: Int
                var w: Long
                synchronized(llave) {
                    while (!cerrada && metidos - sacados >= ADELANTO) llave.wait(250)
                    if (cerrada) return
                    libres = (ADELANTO - (metidos - sacados)).toInt()
                    w = metidos
                }
                val k = minOf(libres, quedan)
                for (f in 0 until k) {
                    val i = (w % ADELANTO).toInt() * 2
                    anillo[i] = flotante(b, p)
                    anillo[i + 1] = flotante(b, p + 4)
                    p += 8
                    w++
                }
                synchronized(llave) { metidos = w; llave.notifyAll() }
                quedan -= k
            }
        }

        /** Saca hasta [n] marcos a [dest] (desde su marco [en]); si aún no hay nada, espera hasta [esperaMs]. */
        fun sacar(dest: FloatArray, en: Int, n: Int, esperaMs: Long): Int {
            if (n <= 0) return 0
            var r: Long
            var k: Int
            synchronized(llave) {
                if (metidos == sacados && esperaMs > 0 && !terminada) {
                    val hasta = System.nanoTime() + esperaMs * 1_000_000
                    while (metidos == sacados && !terminada && !cerrada) {
                        val falta = (hasta - System.nanoTime()) / 1_000_000
                        if (falta <= 0) break
                        llave.wait(falta)
                    }
                }
                r = sacados
                k = minOf(n.toLong(), metidos - sacados).toInt()
            }
            for (f in 0 until k) {
                val i = ((r + f) % ADELANTO).toInt() * 2
                dest[(en + f) * 2] = anillo[i]
                dest[(en + f) * 2 + 1] = anillo[i + 1]
            }
            if (k > 0) synchronized(llave) { sacados = r + k; llave.notifyAll() }
            return k
        }

        /** Espera (como mucho [ms]) a que llegue algo. */
        fun esperar(ms: Long) = synchronized(llave) { if (metidos == sacados && !terminada && !cerrada) llave.wait(ms) }

        /** Tira [n] marcos (el silencio del principio). */
        fun saltar(n: Int) = synchronized(llave) {
            sacados += minOf(n.toLong(), metidos - sacados)
            llave.notifyAll()
        }

        /** Cuántos de los que quedan hay hasta el último con sonido (incluido): lo que queda sin su silencio del final. */
        fun audiblesQuedan(): Int {
            val (primero, tope) = synchronized(llave) { sacados to metidos }
            var m = tope - 1
            while (m >= primero) {
                val i = (m % ADELANTO).toInt() * 2
                if (abs(anillo[i]) > SILENCIO || abs(anillo[i + 1]) > SILENCIO) return (m - primero + 1).toInt()
                m--
            }
            return 0
        }

        /** Marcos de silencio del principio que ya se le han saltado. */
        private var saltados = 0

        /**
         * Salta el silencio del principio que ya ha llegado (en total, como mucho 8 s), y su posición cuenta lo saltado.
         * Devuelve true (para encadenar en una condición).
         */
        fun saltarSilencio(): Boolean {
            val s = silencioInicial(MAX_SILENCIO_INICIO - saltados)
            if (s > 0) {
                saltar(s)
                saltados += s
                inicioMs = desde + saltados * 1000L / HZ
            }
            return true
        }

        /** Cuántos marcos de silencio hay al principio de lo que queda (como mucho [max]). */
        fun silencioInicial(max: Int): Int {
            if (max <= 0) return 0
            val (primero, hay) = synchronized(llave) { sacados to metidos }
            val tope = minOf(hay, primero + max)
            var m = primero
            while (m < tope) {
                val i = (m % ADELANTO).toInt() * 2
                if (abs(anillo[i]) > SILENCIO || abs(anillo[i + 1]) > SILENCIO) break
                m++
            }
            return (m - primero).toInt()
        }

        fun cerrar() {
            cerrada = true
            voces -= this
            proceso?.let { runCatching { it.destroyForcibly() } }
            synchronized(llave) { llave.notifyAll() }
        }
    }

    // ------------------------------------------------------------ el paso de una a otra

    /** Cómo acaba la que suena: hasta qué marco suena, en cuál entra la siguiente y si se mezclan. */
    private class Plan(val prox: Proxima?, val fin: Long, val entraEn: Long, val mezclar: Boolean)

    /** La mezcla en marcha: la que acaba ([saliente], bajando) y lo que lleva la que entra subiendo. */
    private class Cruce(var saliente: Voz?, val largo: Int) { var hecho = 0 }

    private fun mismaProxima(a: Proxima?, b: Proxima?) = a?.id == b?.id && a?.fuente == b?.fuente && a?.mismoDisco == b?.mismoDisco

    /** Con la que suena ya leída entera (quedan ≤ 20 s): dónde acaba de verdad y desde dónde entra [prox]. */
    private fun planear(v: Voz, prox: Proxima?): Plan {
        val ya = v.consumidos
        val quedan = v.hay().toLong()
        val mezclar = prox != null && Op.cruce.v && !(Op.cruceDiscos.v && prox.mismoDisco)
        // sin mezcla: entera (con su silencio del final, como en el disco) y la siguiente justo detrás
        if (!mezclar) return Plan(prox, ya + quedan, ya + quedan, false)
        val audibles = v.audiblesQuedan().toLong()
        // como mucho lo elegido, lo que le queda con sonido y un tercio de lo que dura (una muy corta no se la come la mezcla)
        val dura = v.inicioMs * HZ / 1000 + ya + quedan
        val largo = minOf((Op.cruceMs.v.coerceIn(0f, 10_000f) * HZ / 1000f).toLong(), audibles, dura / 3)
        return Plan(prox, ya + audibles, ya + audibles - largo, true)
    }

    /** «Igualar el volumen» de [v] en sus [marcos] de [b] (subiendo o bajando poco a poco si acaba de cambiar). */
    private fun aplicarIgualar(v: Voz, b: FloatArray, marcos: Int) {
        var ig = v.igualActual
        val obj = v.igualar
        if (ig == obj) {
            if (ig != 1f) for (i in 0 until marcos * 2) b[i] *= ig
            return
        }
        val paso = 1f / (HZ * 1.5f)
        for (f in 0 until marcos) {
            if (ig != obj) ig = if (ig < obj) minOf(obj, ig + paso) else maxOf(obj, ig - paso)
            b[2 * f] *= ig
            b[2 * f + 1] *= ig
        }
        v.igualActual = ig
    }

    private fun bucle(mia: Int, primera: Voz, l: Altavoz, alAcabar: (Long) -> Unit, alFallar: (Long, String) -> Unit) {
        val mezcla = FloatArray(BLOQUE * 2)
        val otra = FloatArray(BLOQUE * 2)
        val sale = ByteArray(BLOQUE * MARCO)
        // el Laboratorio (ecualizador, escenario, 8D…): uno cada vez que pones tú una canción, así no se oye la cola de la
        // anterior; en una mezcla las dos pasan juntas por él, como en una mesa de DJ
        val cadena = Cadena(HZ)
        var actual = primera
        var plan: Plan? = null
        var entrante: Voz? = null
        var cruce: Cruce? = null
        var escritos = 0L
        val cuarto = (PI / 2).toFloat()
        try {
            while (vez == mia) {
                synchronized(cerrojo) { while (pausado && vez == mia && ganancia <= 0f) cerrojo.wait(200) }
                if (vez != mia) return

                // la primera acabó sin dar nada: no se puede tocar
                if (escritos == 0L && actual === primera && primera.fallida) {
                    voz = null
                    alFallar(primera.id, primera.errores())
                    return
                }

                // 1. la que suena ya está leída entera: cómo acaba y la siguiente, arrancada ya (si cambia la cola, otra)
                if (cruce == null && actual.terminada) {
                    val prox = siguiente
                    if (plan == null || !mismaProxima(plan.prox, prox)) {
                        plan = planear(actual, prox)
                        traza { "plan para ${actual.id}: prox=${prox?.id} fin=${plan?.fin} entraEn=${plan?.entraEn} mezclar=${plan?.mezclar} (va por ${actual.consumidos}, quedan ${actual.hay()})" }
                        entrante?.let { e -> if (prox == null || e.id != prox.id || e.fuente != prox.fuente) { e.cerrar(); entrante = null } }
                        if (prox != null && entrante == null) {
                            val nueva = Voz(prox.id, prox.fuente, 0L, prox.igualar)
                            if (nueva.arrancar()) entrante = nueva
                            if (vez != mia) { nueva.cerrar(); return }
                        }
                    }
                    prox?.let { pr -> entrante?.takeIf { it.id == pr.id }?.igualar = pr.igualar }
                }

                // 2. cuántos marcos tocan (sin pasarse del punto en que entra la siguiente)
                var n = BLOQUE
                val p = plan
                if (cruce == null && p != null) {
                    val hasta = p.entraEn - actual.consumidos
                    if (hasta > 0) n = minOf(n.toLong(), hasta).toInt()
                    else {
                        val e = entrante
                        if (e == null || e.fallida) {
                            // nada detrás (o no se puede tocar): la de ahora hasta el final, y se acaba como siempre
                            if (e != null) { e.cerrar(); entrante = null }
                            if (actual.hay() == 0) { traza { "fin de ${actual.id}: nada detrás" }; break }
                            n = minOf(n, actual.hay())
                        } else if (p.mezclar && e.hay() > 0 && e.saltarSilencio() && e.hay() == 0) {
                            // lo que ha llegado de la siguiente aún es todo silencio: la de ahora sigue mientras llega su sonido
                            val resto = (p.fin - actual.consumidos).toInt()
                            if (resto <= 0) { e.esperar(100); continue }
                            n = minOf(n, resto)
                        } else if (e.hay() > 0) {
                            // entra la siguiente (si se mezclan, ya sin su silencio del principio)
                            var largo = if (p.mezclar) (p.fin - actual.consumidos).coerceIn(0, Int.MAX_VALUE.toLong()).toInt() else 0
                            // una muy corta, ya leída entera: la mezcla, como mucho la mitad de ella
                            if (largo > 0 && e.terminada) largo = minOf(largo, e.hay() / 2)
                            if (largo > 0) {
                                actual.fin = p.fin
                                cruce = Cruce(actual, largo)
                            } else actual.cerrar()
                            val marco = marcoBase + escritos
                            reloj = Reloj(e.inicioMs, marco)
                            actual = e
                            voz = e
                            entrante = null
                            plan = null
                            traza { "entra ${e.id} (salta ${e.inicioMs} ms) mezclando $largo marcos" }
                            alCruzar?.invoke(e.id, mia)
                            continue
                        } else {
                            // la siguiente aún no suena (internet lento): la de ahora sigue hasta su final mientras llega
                            val resto = (p.fin - actual.consumidos).toInt()
                            if (resto <= 0) { e.esperar(100); continue } // aquí sí habrá un hueco: no hay nada que tocar
                            n = minOf(n, resto)
                        }
                    }
                }

                // 3. lo de la que suena (y, en la mezcla, lo de la que acaba)
                val k = actual.sacar(mezcla, 0, n, 200)
                if (k == 0) {
                    // la que entró se acabó (o se cortó) antes que la mezcla: se termina la mezcla y sigue lo de siempre
                    cruce?.let { c -> if (actual.terminada && actual.hay() == 0) { c.saliente?.cerrar(); cruce = null } }
                    continue
                }
                aplicarIgualar(actual, mezcla, k)
                cruce?.let { c ->
                    val s = c.saliente
                    val ks = if (s == null) 0 else s.sacar(otra, 0, minOf(k.toLong(), (s.fin - s.consumidos).coerceAtLeast(0)).toInt(), 0)
                    if (s != null) aplicarIgualar(s, otra, ks)
                    // a igual potencia: la que entra sube con el seno y la que sale baja con el coseno (no hay bache a mitad)
                    for (f in 0 until k) {
                        val t = ((c.hecho + f).toFloat() / c.largo).coerceAtMost(1f)
                        val sube = sin(t * cuarto)
                        mezcla[2 * f] *= sube
                        mezcla[2 * f + 1] *= sube
                        if (f < ks) {
                            val baja = cos(t * cuarto)
                            mezcla[2 * f] += otra[2 * f] * baja
                            mezcla[2 * f + 1] += otra[2 * f + 1] * baja
                        }
                    }
                    c.hecho += k
                    if (s != null && (ks < k || s.consumidos >= s.fin)) { s.cerrar(); c.saliente = null }
                    if (c.hecho >= c.largo) { c.saliente?.cerrar(); cruce = null }
                }
                if (cadena.activo) cadena.procesar(mezcla, k)
                val bytes = aDieciseis(mezcla, k, sale)
                Espectro.alimentar(ByteBuffer.wrap(sale, 0, bytes))
                if (escritos == 0L) sonoEn = System.nanoTime()
                else if (!pausado && !porArrancar && l.libre() >= l.tamano - MARCO * 48) {
                    vacios++
                    if (System.nanoTime() - sonoEn < 1_000_000_000L) vaciosPrimerSegundo++
                }
                var hecho = 0
                while (hecho < bytes && vez == mia) hecho += l.escribir(sale, hecho, bytes - hecho)
                escritos += k
                if (porArrancar && (escritos * MARCO >= PREVIO || l.libre() < sale.size)) arrancar(l)
                // terminado el fundido de pausa: se para de verdad
                if (pausado && ganancia <= 0f) synchronized(cerrojo) { l.detener() }
            }
            if (vez != mia) return
            // se acabó y no hay nada detrás
            arrancar(l) // una tan corta que no llegó a llenar lo de antes
            traza { "a apurar el altavoz" }
            l.apurar()
            traza { "apurado" }
            if (vez == mia) {
                quieta = posicionMs()
                voz = null
                alAcabar(actual.id)
            }
        } catch (e: Exception) {
            if (vez == mia) { voz = null; alFallar(actual.id, e.message ?: "No se pudo leer") }
        } finally {
            actual.takeIf { vez != mia || voz == null }?.cerrar()
            entrante?.cerrar()
            cruce?.saliente?.cerrar()
        }
    }

    private fun arrancar(l: Altavoz) = synchronized(cerrojo) {
        if (porArrancar && !pausado) { porArrancar = false; l.arrancar() }
    }

    /**
     * A 16 bits: el volumen, los fundidos de pausa y un limitador suave a partir de −1 dB (lo que pasa de ahí se curva hacia
     * el máximo en vez de recortarse). Devuelve los bytes escritos en [sale].
     */
    private fun aDieciseis(flot: FloatArray, marcos: Int, sale: ByteArray): Int {
        val v = volumen.coerceIn(0f, 1f)
        var g = ganancia
        val o = objetivo
        val paso = pasoFundido
        val umbral = 0.891f
        val margen = 1f - umbral
        var k = 0
        for (f in 0 until marcos) {
            if (g != o) g = if (g < o) minOf(o, g + paso) else maxOf(o, g - paso)
            val m = g * v * v
            for (c in 0 until 2) {
                var x = flot[f * 2 + c] * m
                val a = abs(x)
                if (a > umbral) x = kotlin.math.sign(x) * (umbral + margen * kotlin.math.tanh((a - umbral) / margen))
                val r = (x * 32767f).toInt().coerceIn(-32768, 32767)
                sale[k] = r.toByte()
                sale[k + 1] = (r shr 8).toByte()
                k += 2
            }
        }
        ganancia = g
        return k
    }

    /** Para las pruebas: pasa un trozo flotante por la misma conversión que al sonar (volumen al máximo, «igualar» [igual]). */
    fun probarConversion(f32: ByteArray, igual: Float): ByteArray {
        ganancia = 1f; objetivo = 1f
        val marcos = f32.size / 8
        val flot = FloatArray(marcos * 2) { flotante(f32, it * 4) * igual }
        val sale = ByteArray(marcos * MARCO)
        aDieciseis(flot, marcos, sale)
        return sale
    }

    fun pausar() {
        if (pausado) return
        pausado = true
        val ms = if (Op.fundido.v) Op.fundidoMs.v.coerceAtLeast(1f) else 1f
        pasoFundido = 1f / (HZ * ms / 1000f)
        objetivo = 0f
        Espectro.pausado()
        if (!Op.fundido.v) { ganancia = 0f; linea?.detener() }
    }

    fun seguir() {
        if (!pausado) return
        val ms = if (Op.fundido.v) Op.fundidoMs.v.coerceAtLeast(1f) else 1f
        pasoFundido = 1f / (HZ * ms / 1000f)
        objetivo = 1f
        pausado = false
        Espectro.reanudado()
        synchronized(cerrojo) {
            if (!porArrancar) linea?.arrancar()
            cerrojo.notifyAll()
        }
    }

    val pausa: Boolean get() = pausado

    /** Dónde va (ms): lo que ya ha sonado por el altavoz desde donde empezó la canción de ahora. */
    fun posicionMs(): Long {
        quieta?.let { return it }
        val r = reloj
        val l = linea ?: return r.inicioMs
        return r.inicioMs + ((l.marcos - r.marco) * 1000 / HZ).coerceAtLeast(0)
    }

    fun parar() {
        apuntarCortes(); vacios = 0
        if (voz != null) quieta = posicionMs()
        vez++
        for (v in voces) v.cerrar()
        voz = null
        synchronized(cerrojo) { cerrojo.notifyAll() }
        linea?.let { it.detener(); it.vaciar() }
    }
}
