// El aspecto propio de cada lista: su banner (la imagen ancha de arriba de su página) y su icono (una foto tuya, la
// carátula que tenía en Spotify o un dibujo con su color). Vale para tus listas guardadas (las mezclas y las traídas de
// Spotify) y para las de Apolus (Musas, Eco, Olimpo…), cada una por su clave.
//
// Se guarda en filesDir/listas.json; las fotos que eliges, en filesDir/listas/ (JPEG). Las carátulas de Spotify se
// guardan como su dirección (se bajan y se recuerdan como las demás portadas de internet).
package com.nocheconfy.apolus.datos

import com.nocheconfy.apolus.plataforma.Contexto
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject
import java.io.File

object AspectoListas {
    /**
     * [banner] e [icono]: «archivo:<ruta>» (una foto tuya), «url:<dirección>» (la carátula de Spotify) o, solo el
     * icono, «dibujo:<nombre>:<color ARGB>».
     */
    data class Aspecto(val banner: String? = null, val icono: String? = null) {
        val vacio get() = banner == null && icono == null
    }

    private val _datos = MutableStateFlow<Map<String, Aspecto>>(emptyMap())
    val datos: StateFlow<Map<String, Aspecto>> = _datos.asStateFlow()

    private var archivo: File? = null
    private var dir: File? = null

    @Synchronized
    fun cargar(ctx: Contexto) {
        if (archivo != null) return
        val f = File(ctx.filesDir, "listas.json").also { archivo = it }
        dir = File(ctx.filesDir, "listas")
        if (!f.exists()) return
        runCatching {
            val j = JSONObject(f.readText())
            val m = HashMap<String, Aspecto>()
            for (k in j.keys()) j.optJSONObject(k)?.let { o ->
                m[k] = Aspecto(o.optString("b").ifBlank { null }, o.optString("i").ifBlank { null })
            }
            _datos.value = m
        }
    }

    fun de(clave: String): Aspecto? = _datos.value[clave]

    @Synchronized
    fun poner(clave: String, a: Aspecto) {
        val antes = _datos.value[clave]
        // las fotos que ya no se usan, fuera
        for (viejo in listOfNotNull(antes?.banner, antes?.icono)) if (viejo != a.banner && viejo != a.icono) borrarFoto(viejo)
        _datos.value = if (a.vacio) _datos.value - clave else _datos.value + (clave to a)
        guardar()
    }

    /** Guarda una foto elegida (ya en JPEG) para la lista [clave]; devuelve lo que va en [Aspecto]. */
    fun guardarFoto(clave: String, que: String, jpeg: ByteArray): String? {
        val d = dir ?: return null
        d.mkdirs()
        val f = File(d, "${clave.hashCode().toUInt()}-$que-${System.currentTimeMillis()}.jpg")
        return runCatching { f.writeBytes(jpeg); "archivo:${f.path}" }.getOrNull()
    }

    private fun borrarFoto(v: String) {
        if (v.startsWith("archivo:")) runCatching { File(v.removePrefix("archivo:")).delete() }
    }

    /** En segundo plano; lo que se escribe se lee al escribir (si se pide dos veces seguidas, va lo último). */
    private fun guardar() {
        val f = archivo ?: return
        Guardado.hacer("listas") {
            val j = JSONObject()
            for ((k, a) in _datos.value) j.put(k, JSONObject().apply { a.banner?.let { put("b", it) }; a.icono?.let { put("i", it) } })
            val tmp = File(f.parentFile, "listas.json.tmp")
            tmp.writeText(j.toString())
            reemplazar(tmp, f)
        }
    }

    /** Las listas de Spotify traídas antes de que Apolus guardara su carátula: se le pone (si la lista es pública). */
    suspend fun completarSpotify(mezclas: List<Mezclas.Mezcla>) {
        if (!com.nocheconfy.apolus.red.Red.disponible) return
        for (m in mezclas) {
            if (m.tipo != "spotify" || !m.de.startsWith("spotify:playlist:") || de(m.id)?.icono != null) continue
            val url = runCatching { com.nocheconfy.apolus.red.Red.portadaSpotify(m.de) }.getOrNull() ?: continue
            val a = de(m.id) ?: Aspecto()
            poner(m.id, a.copy(icono = "url:$url", banner = a.banner ?: "url:$url"))
        }
    }
}
