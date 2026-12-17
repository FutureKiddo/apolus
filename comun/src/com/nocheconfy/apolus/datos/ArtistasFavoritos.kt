// Los artistas que te gustan (el corazón de la página de un artista): salen en tu Biblioteca, redondos, como en
// Spotify. Se guardan en este aparato (artistas-favoritos.json) y van en la copia de seguridad.
package com.nocheconfy.apolus.datos

import com.nocheconfy.apolus.plataforma.Contexto
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

object ArtistasFavoritos {
    /** [url]: su canal de YouTube Music (vacío si solo lo tienes en tu música); [foto]: la última que se vio; [desde]: cuándo. */
    data class Favorito(val nombre: String, val url: String = "", val foto: String? = null, val desde: Long = System.currentTimeMillis())

    private val _datos = MutableStateFlow<List<Favorito>>(emptyList())
    val datos: StateFlow<List<Favorito>> = _datos.asStateFlow()
    private var archivo: File? = null

    fun cargar(ctx: Contexto) {
        val f = File(ctx.filesDir, "artistas-favoritos.json").also { archivo = it }
        if (f.exists()) runCatching { _datos.value = leer(JSONArray(f.readText())) }
    }

    private fun leer(a: JSONArray): List<Favorito> = (0 until a.length()).mapNotNull { i ->
        val o = a.optJSONObject(i) ?: return@mapNotNull null
        val n = o.optString("n").ifBlank { return@mapNotNull null }
        Favorito(n, o.optString("u"), o.optString("f").ifBlank { null }, o.optLong("d"))
    }

    fun exportar(): JSONArray = JSONArray().apply {
        for (a in _datos.value) put(JSONObject().put("n", a.nombre).put("u", a.url).put("f", a.foto ?: "").put("d", a.desde))
    }

    fun importar(a: JSONArray) {
        _datos.value = leer(a)
        guardar()
    }

    private fun mismo(a: Favorito, nombre: String, url: String) =
        (url.isNotBlank() && a.url == url) || Biblioteca.normal(a.nombre) == Biblioteca.normal(nombre)

    fun leGusta(nombre: String, url: String = ""): Boolean = _datos.value.any { mismo(it, nombre, url) }

    /** Te gusta o deja de gustarte; devuelve si ahora te gusta. */
    fun alternar(nombre: String, url: String = "", foto: String? = null): Boolean {
        val ya = leGusta(nombre, url)
        _datos.value = if (ya) _datos.value.filterNot { mismo(it, nombre, url) } else _datos.value + Favorito(nombre, url, foto)
        guardar()
        return !ya
    }

    /** Al abrir su página: se apunta su canal y su foto (para verla en la Biblioteca sin conexión de por medio). */
    fun actualizar(nombre: String, url: String, foto: String?) {
        val a = _datos.value.firstOrNull { mismo(it, nombre, url) } ?: return
        if ((url.isBlank() || a.url == url) && (foto == null || a.foto == foto)) return
        _datos.value = _datos.value.map { if (it === a) it.copy(url = url.ifBlank { it.url }, foto = foto ?: it.foto) else it }
        guardar()
    }

    private fun guardar() {
        val f = archivo ?: return
        runCatching { f.writeText(exportar().toString()) }
    }
}
