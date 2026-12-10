// La letra ajustada sola a tu versión: las letras con tiempos son de la versión del disco, y muchos archivos tuyos son de
// YouTube (con silencio o una intro del vídeo delante: «squabble up» lleva 5,3 s de silencio). Cuando el archivo no dura
// lo mismo que la letra, aquí se busca cuánto va desplazado:
//
//   1. se escuchan los primeros segundos de tu archivo y de la canción oficial de YouTube Music (la que dura lo mismo que
//      la letra) y se comparan sus «golpes» (los cambios de volumen, cada 10 ms) para ver dónde encajan;
//   2. si no hay versión oficial o no encajan claro, vale el silencio del principio de tu archivo.
//
// El resultado se guarda como el ajuste de esa canción (el mismo que el de «Sincronizar», que se puede retocar a mano), y
// solo se hace una vez por canción (se apunta en sincro-auto.json). Si ya la habías ajustado tú, no se toca.
package com.nocheconfy.apolus.musica

import com.nocheconfy.apolus.datos.Cancion
import com.nocheconfy.apolus.datos.Sincronias
import com.nocheconfy.apolus.datos.reemplazar
import com.nocheconfy.apolus.letras.Letra
import com.nocheconfy.apolus.letras.Letras
import com.nocheconfy.apolus.plataforma.Contexto
import com.nocheconfy.apolus.red.Red
import com.nocheconfy.apolus.red.TipoRed
import com.nocheconfy.apolus.ui.Avisos
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.io.File
import java.util.concurrent.TimeUnit
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.sqrt

object SincroAuto {
    private const val HZ = 8000
    private const val MARCO = 80          // 10 ms a 8 kHz
    private const val VENTANA_S = 50      // los segundos de la versión oficial que se comparan

    private val alcance = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val archivo get() = File(Contexto.app.filesDir, "sincro-auto.json")
    private val hechas: MutableSet<String> by lazy {
        runCatching { JSONArray(archivo.readText()).let { a -> (0 until a.length()).map { a.getString(it) } } }.getOrDefault(emptyList()).toMutableSet()
    }
    private val enCurso = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()

    /** Al empezar una canción: si hace falta, se ajusta su letra (en segundo plano). */
    fun revisar(c: Cancion) {
        val f = c.archivo ?: c.ruta ?: return // las de internet sin guardar ya son la versión oficial
        val clave = Sincronias.clave(c)
        if (Sincronias.de(c) != 0L || synchronized(hechas) { clave in hechas } || !enCurso.add(clave)) return
        alcance.launch {
            try {
                val l = Letras.de(Contexto.app, c) ?: return@launch
                if (!l.sincronizada || l.duracion <= 0) return@launch
                val extra = c.duracion - l.duracion
                val desfase = if (abs(extra) < 1500) null else calcular(c, l, f)
                marcar(clave)
                if (desfase == null || abs(desfase) < 250) return@launch
                withContext(Dispatchers.Main) {
                    if (Sincronias.de(c) == 0L) {
                        Sincronias.poner(c, desfase)
                        Avisos.decir("Letra ajustada a tu versión (${"%+.1f".format(desfase / 1000.0).replace('.', ',')} s)")
                    }
                }
            } finally {
                enCurso.remove(clave)
            }
        }
    }

    /** Cuánto va la letra por detrás de tu archivo (ms), o null si no se sabe con seguridad. */
    fun calcular(c: Cancion, l: Letra, fuente: String): Long? {
        val extra = c.duracion - l.duracion
        val oficial = runCatching { kotlinx.coroutines.runBlocking { Red.buscar("${c.titulo} ${c.artistaPrincipal}", TipoRed.Canciones) }.canciones }
            .getOrDefault(emptyList())
            .filter { it.red != null && abs(it.duracion - l.duracion) <= 2500 }
            .minByOrNull { abs(it.duracion - l.duracion) }
        if (oficial != null) {
            val mia = golpes(fuente, VENTANA_S + max(0L, extra) / 1000 + 10)
            val suya = golpes(ProxyRed.url(oficial.red!!), VENTANA_S.toLong())
            if (mia != null && suya != null) {
                val desde = (minOf(0L, extra) / 10 - 300).toInt()
                val hasta = (max(0L, extra) / 10 + 800).toInt()
                encajar(mia, suya, desde, hasta)?.let { return it * 10L }
            }
        }
        // sin la oficial (o sin encajar claro): el silencio del principio de tu archivo
        val silencio = silencioInicial(fuente) ?: return null
        return if (silencio >= 800 && silencio <= max(0L, extra) + 1500) silencio else null
    }

    /** Los «golpes» de los primeros [segundos]: cuánto sube el volumen cada 10 ms (en escala logarítmica). */
    private fun golpes(fuente: String, segundos: Long): FloatArray? {
        val exe = Motor.ffmpeg() ?: return null
        return runCatching {
            val p = ProcessBuilder(exe, "-hide_banner", "-loglevel", "error", "-nostdin", "-t", "$segundos", "-i", fuente,
                "-vn", "-ac", "1", "-ar", "$HZ", "-f", "s16le", "-acodec", "pcm_s16le", "pipe:1")
                .redirectError(ProcessBuilder.Redirect.DISCARD).start()
            val datos = p.inputStream.readBytes()
            p.waitFor(1, TimeUnit.MINUTES)
            val n = datos.size / 2 / MARCO
            if (n < 300) return null
            val energia = FloatArray(n)
            for (i in 0 until n) {
                var suma = 0.0
                for (j in 0 until MARCO) {
                    val k = (i * MARCO + j) * 2
                    val s = ((datos[k].toInt() and 0xFF) or (datos[k + 1].toInt() shl 8)).toShort() / 32768.0
                    suma += s * s
                }
                energia[i] = ln(1e-6 + sqrt(suma / MARCO)).toFloat()
            }
            FloatArray(n) { i -> if (i == 0) 0f else max(0f, energia[i] - energia[i - 1]) }
        }.getOrNull()
    }

    /** El desplazamiento (en marcos de 10 ms) en que [mia] encaja mejor con [suya]; null si no está claro. */
    private fun encajar(mia: FloatArray, suya: FloatArray, desde: Int, hasta: Int): Int? {
        var mejor = -2.0
        var mejorLag = 0
        val notas = HashMap<Int, Double>()
        for (lag in desde..hasta) {
            // correlación de Pearson en la parte en que se solapan
            var n = 0
            var sa = 0.0; var sb = 0.0; var saa = 0.0; var sbb = 0.0; var sab = 0.0
            for (i in suya.indices) {
                val j = i + lag
                if (j < 0 || j >= mia.size) continue
                val a = mia[j].toDouble(); val b = suya[i].toDouble()
                sa += a; sb += b; saa += a * a; sbb += b * b; sab += a * b; n++
            }
            if (n < 1500) continue
            val cov = sab - sa * sb / n
            val va = saa - sa * sa / n
            val vb = sbb - sb * sb / n
            if (va <= 0 || vb <= 0) continue
            val r = cov / sqrt(va * vb)
            notas[lag] = r
            if (r > mejor) { mejor = r; mejorLag = lag }
        }
        // que el mejor sea claro: alto, y bastante mejor que cualquier otro lejos de él (±0,3 s)
        val segundo = notas.filter { abs(it.key - mejorLag) > 30 }.values.maxOrNull() ?: -1.0
        return if (mejor >= 0.3 && mejor - segundo >= 0.08) mejorLag else null
    }

    /** Lo que dura el silencio del principio del archivo (ms), con el silencedetect de ffmpeg. */
    private fun silencioInicial(fuente: String): Long? {
        val exe = Motor.ffmpeg() ?: return null
        return runCatching {
            val p = ProcessBuilder(exe, "-hide_banner", "-nostats", "-nostdin", "-t", "40", "-i", fuente, "-af", "silencedetect=noise=-45dB:d=0.3", "-f", "null", "-")
                .redirectErrorStream(true).start()
            val salida = p.inputStream.bufferedReader().readText()
            p.waitFor(1, TimeUnit.MINUTES)
            if (!Regex("""silence_start: 0(\.0+)?\b""").containsMatchIn(salida)) return 0L
            Regex("""silence_end: ([\d.]+)""").find(salida)?.groupValues?.get(1)?.toDoubleOrNull()?.times(1000)?.toLong()
        }.getOrNull()
    }

    private fun marcar(clave: String) {
        val texto = synchronized(hechas) { hechas += clave; JSONArray(hechas.toList()).toString() }
        runCatching {
            val tmp = File(archivo.path + ".tmp")
            tmp.writeText(texto)
            reemplazar(tmp, archivo)
        }
    }
}
