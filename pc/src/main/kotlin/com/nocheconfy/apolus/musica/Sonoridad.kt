// «Igualar el volumen» (como Spotify): cada canción se mide una vez (sonoridad integrada en LUFS, con el ebur128 de
// ffmpeg) y las que vienen muy fuertes se bajan hasta −14 LUFS; las flojas no se suben (así nunca se satura). Lo medido
// se guarda en %APPDATA%\Apolus\sonoridad.json.
package com.nocheconfy.apolus.musica

import com.nocheconfy.apolus.datos.Cancion
import com.nocheconfy.apolus.datos.Op
import com.nocheconfy.apolus.datos.reemplazar
import com.nocheconfy.apolus.plataforma.Contexto
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlin.math.min
import kotlin.math.pow

object Sonoridad {
    private const val OBJETIVO = -14f
    private val medidas = ConcurrentHashMap<String, Float>()
    private val midiendo = ConcurrentHashMap.newKeySet<String>()
    private val archivo get() = File(Contexto.app.filesDir, "sonoridad.json")
    @Volatile private var cargada = false

    private fun cargar() {
        if (cargada) return
        cargada = true
        runCatching {
            val j = JSONObject(archivo.readText())
            for (k in j.keys()) medidas[k] = j.getDouble(k).toFloat()
        }
    }

    fun clave(c: Cancion): String = c.archivo ?: c.ruta ?: "red:${c.red}"

    /** Lo que hay que multiplicar el sonido de [c] (1 si no se iguala o aún no se ha medido). */
    fun ganancia(c: Cancion): Float? {
        if (!Op.igualarVolumen.v) return 1f
        cargar()
        val lufs = medidas[clave(c)] ?: return null
        return 10f.pow(min(0f, OBJETIVO - lufs) / 20f)
    }

    /** Mide [c] (leyendo [fuente] entera con ffmpeg) y devuelve su ganancia; null si no se pudo. */
    suspend fun medir(c: Cancion, fuente: String): Float? = withContext(Dispatchers.IO) {
        cargar()
        val k = clave(c)
        medidas[k]?.let { return@withContext ganancia(c) }
        if (!midiendo.add(k)) return@withContext null
        try {
            val exe = Motor.ffmpeg() ?: return@withContext null
            val p = ProcessBuilder(exe, "-hide_banner", "-nostats", "-nostdin", "-i", fuente, "-vn", "-af", "ebur128=framelog=quiet", "-f", "null", "-")
                .redirectErrorStream(true).start()
            val salida = p.inputStream.bufferedReader().readText()
            p.waitFor(2, TimeUnit.MINUTES)
            val lufs = Regex("""I:\s+(-?\d+(?:\.\d+)?) LUFS""").findAll(salida).lastOrNull()?.groupValues?.get(1)?.toFloatOrNull()
                ?: return@withContext null
            medidas[k] = lufs
            guardar()
            ganancia(c)
        } finally {
            midiendo.remove(k)
        }
    }

    @Synchronized
    private fun guardar() {
        runCatching {
            val tmp = File(archivo.path + ".tmp")
            tmp.writeText(JSONObject(medidas as Map<*, *>).toString())
            reemplazar(tmp, archivo)
        }
    }
}
