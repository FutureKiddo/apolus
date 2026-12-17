// Las canciones de internet que Apolus ya conoce: las que has escuchado, puesto en la cola, marcado con «Me gusta» o
// guardado. Se apuntan aquí (filesDir/red.json) para que la cola, Eco, Olimpo, tus favoritas y las letras sincronizadas
// las encuentren otra vez al abrir la app, igual que las del móvil. Cada una tiene un número fijo sacado de su id de
// YouTube (negativo, para no chocar nunca con los de Android).
//
// Las guardadas llevan además su archivo (filesDir/guardadas/<id>.webm o .m4a) y salen en tu Biblioteca.
package com.nocheconfy.apolus.datos

import com.nocheconfy.apolus.plataforma.Contexto
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.Executors

object EnRed {
    const val CARPETA = "Guardadas de internet"
    private const val MAXIMO = 4000

    // por orden de uso: las más viejas (ni guardadas ni favoritas) se olvidan pasadas las 4000
    private val conocidas = LinkedHashMap<Long, Cancion>(256, 0.75f, true)
    private val _guardadas = MutableStateFlow<List<Cancion>>(emptyList())
    val guardadas: StateFlow<List<Cancion>> = _guardadas.asStateFlow()
    /** Los números de las guardadas, para la marca verde de las listas (mirar en un conjunto es más rápido). */
    private val _ids = MutableStateFlow<Set<Long>>(emptySet())
    val ids: StateFlow<Set<Long>> = _ids.asStateFlow()
    private var archivo: File? = null
    private val escritor = Executors.newSingleThreadExecutor()

    /** El número de Apolus de un vídeo de YouTube: siempre el mismo y siempre negativo. */
    fun idDe(video: String): Long {
        var h = 1125899906842597L
        for (ch in video) h = 31 * h + ch.code
        return -((h and Long.MAX_VALUE) % 1_000_000_000_000L) - 1
    }

    /** Para juntar en Biblioteca las guardadas del mismo álbum. */
    fun albumIdDe(album: String, artista: String): Long = idDe("álbum|${Biblioteca.normal(album)}|${Biblioteca.normal(artista)}")

    @Synchronized
    fun cargar(ctx: Contexto) {
        if (archivo != null) return
        val f = File(ctx.filesDir, "red.json")
        archivo = f
        // lo que se sabe de las canciones hechas con IA (por detrás: no retrasa nada)
        Ia.cargar(ctx)
        if (!f.exists()) return
        runCatching {
            val a = JSONArray(f.readText())
            for (i in 0 until a.length()) leer(a.getJSONObject(i))?.let { conocidas[it.id] = it }
        }
        // una guardada cuyo archivo ya no está vuelve a ser solo de internet
        for ((id, c) in conocidas.entries.toList()) if (c.archivo != null && !File(c.archivo).exists()) conocidas[id] = c.copy(archivo = null)
        publicar()
    }

    @Synchronized
    fun conocida(id: Long): Cancion? = if (id < 0) conocidas[id] else null

    /** Apunta las canciones de internet de [lista] (las del móvil no hacen falta). */
    fun recordar(lista: List<Cancion>) {
        var cambio = false
        synchronized(this) {
            for (c in lista) {
                if (c.red == null) continue
                val antes = conocidas[c.id]
                // si ya estaba guardada, se queda guardada (lo que llega de una búsqueda no trae el archivo)
                val nueva = if (antes?.archivo != null && c.archivo == null) antes else c
                if (antes != nueva) { conocidas[c.id] = nueva; cambio = true }
            }
            if (cambio) recortar()
        }
        if (cambio) escribir()
    }

    /** Cambia lo que se sabe de una canción (el álbum o la calidad, al sonar; el archivo, al guardarla). */
    fun actualizar(c: Cancion) {
        synchronized(this) { conocidas[c.id] = c }
        if (c.archivo != null || _guardadas.value.any { it.id == c.id }) publicar()
        escribir()
    }

    fun guardada(id: Long): Cancion? = _guardadas.value.firstOrNull { it.id == id }

    /** Vuelve a dejar [id] solo en internet (su archivo ya se ha borrado). */
    fun quitarGuardada(id: Long) {
        synchronized(this) { conocidas[id]?.let { conocidas[id] = it.copy(archivo = null) } }
        publicar()
        escribir()
    }

    @Synchronized
    private fun publicar() {
        val lista = conocidas.values.filter { it.archivo != null }.sortedByDescending { it.anadida }
        _guardadas.value = lista
        _ids.value = lista.mapTo(HashSet(lista.size * 2)) { it.id }
    }

    private fun recortar() {
        if (conocidas.size <= MAXIMO) return
        val favs = Favoritas.datos.value
        val sobran = conocidas.size - MAXIMO
        conocidas.values.filter { it.archivo == null && it.id !in favs }.take(sobran).forEach { conocidas.remove(it.id) }
    }

    private fun escribir() {
        val f = archivo ?: return
        val texto = synchronized(this) { JSONArray().apply { for (c in conocidas.values) put(json(c)) }.toString() }
        escritor.execute {
            runCatching {
                val tmp = File(f.parentFile, "red.json.tmp")
                tmp.writeText(texto)
                reemplazar(tmp, f)
            }
        }
    }

    fun json(c: Cancion) = JSONObject()
        .put("v", c.red).put("t", c.titulo).put("a", c.artista).put("al", c.album).put("d", c.duracion)
        .put("p", c.portadaUrl ?: "").put("f", c.archivo ?: "").put("k", c.kbps).put("ti", c.tipo).put("an", c.anadida)

    fun leer(j: JSONObject): Cancion? {
        val v = j.optString("v").ifBlank { return null }
        val album = j.optString("al")
        val artista = j.optString("a")
        return Cancion(
            id = idDe(v), titulo = j.optString("t"), artista = artista, album = album, albumId = albumIdDe(album, artista),
            duracion = j.optLong("d"), carpeta = if (j.optString("f").isNotBlank()) CARPETA else "Internet",
            anadida = j.optLong("an"), pista = 0, tipo = j.optString("ti", "audio/webm"), kbps = j.optInt("k"),
            red = v, portadaUrl = j.optString("p").ifBlank { null }, archivo = j.optString("f").ifBlank { null },
        )
    }
}
