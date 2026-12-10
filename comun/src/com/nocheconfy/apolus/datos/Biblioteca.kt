// Tu música del móvil: lo que Android tiene apuntado (MediaStore), sin copiar nada, más las canciones de internet que
// has guardado (EnRed). Canciones, álbumes, artistas y carpetas salen de la misma lista.
package com.nocheconfy.apolus.datos

import com.nocheconfy.apolus.plataforma.Contexto
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.text.Normalizer

data class Cancion(
    val id: Long,
    val titulo: String,
    val artista: String,
    val album: String,
    val albumId: Long,
    val duracion: Long,
    val carpeta: String,
    val anadida: Long,
    val pista: Int,
    val tipo: String,
    val kbps: Int,
    /** el id del vídeo de YouTube, si la canción es de internet */
    val red: String? = null,
    /** su portada en internet */
    val portadaUrl: String? = null,
    /** dónde está guardada en el móvil (solo las de internet que has guardado) */
    val archivo: String? = null,
    /** en el PC: el archivo de tu carpeta de Música (en el móvil, Android la lee por su número) */
    val ruta: String? = null,
) {
    /** de internet y sin guardar: suena por internet */
    val enLinea: Boolean get() = red != null && archivo == null

    /** «MP3», «FLAC», «AAC»… para la etiqueta de calidad del reproductor. */
    val formato: String
        get() = when {
            tipo.contains("mpeg") -> "MP3"
            tipo.contains("flac") -> "FLAC"
            tipo.contains("mp4") || tipo.contains("aac") || tipo.contains("m4a") -> "AAC"
            tipo.contains("opus") || tipo.contains("webm") -> "OPUS"
            tipo.contains("ogg") -> "OGG"
            tipo.contains("wav") -> "WAV"
            else -> tipo.substringAfter('/').uppercase()
        }

    /** El primer artista («LATIN MAFIA, Omar Apollo» → «LATIN MAFIA»). */
    val artistaPrincipal: String get() = Biblioteca.principal(artista)
}

data class Album(val id: Long, val titulo: String, val artista: String, val canciones: List<Cancion>)
data class Artista(val nombre: String, val canciones: List<Cancion>)
data class Carpeta(val ruta: String, val nombre: String, val canciones: List<Cancion>)

object Biblioteca {
    private val _canciones = MutableStateFlow<List<Cancion>>(emptyList())
    val canciones: StateFlow<List<Cancion>> = _canciones.asStateFlow()

    private val _cargada = MutableStateFlow(false)
    val cargada: StateFlow<Boolean> = _cargada.asStateFlow()

    private var porId: Map<Long, Cancion> = emptyMap()

    fun cancion(id: Long): Cancion? = porId[id] ?: EnRed.conocida(id) ?: Enlazadas.de(id)

    private var delMovil: List<Cancion> = emptyList()

    /** Junta las del móvil con las guardadas de internet (al guardar o borrar una, sin volver a leer Android). */
    fun juntar() {
        val guardadas = EnRed.guardadas.value
        porId = delMovil.associateBy { it.id } + guardadas.associateBy { it.id }
        _canciones.value = if (guardadas.isEmpty()) delMovil
        else (delMovil + guardadas).sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.titulo })
        // las escuchas de tus otros aparatos se juntan con tus canciones (ahora que se saben)
        Escuchas.rehacer()
    }

    /** Lee tu música (en el móvil, lo que tiene apuntado Android; en el PC, tu carpeta de Música) y las guardadas. */
    suspend fun cargar(ctx: Contexto) = withContext(Dispatchers.IO) {
        val lista = Escaner.leer(ctx)
        EnRed.cargar(ctx)
        delMovil = lista
        juntar()
        _cargada.value = true
    }

    fun albumes(lista: List<Cancion>): List<Album> =
        lista.groupBy { it.albumId }.map { (id, cs) ->
            Album(id, cs.first().album, cs.groupingBy { it.artistaPrincipal }.eachCount().maxByOrNull { it.value }?.key.orEmpty(),
                cs.sortedWith(compareBy({ it.pista }, { it.titulo.lowercase() })))
        }.sortedBy { normal(it.titulo) }

    fun artistas(lista: List<Cancion>): List<Artista> =
        lista.groupBy { it.artistaPrincipal }.map { (n, cs) -> Artista(n, cs) }.sortedBy { normal(it.nombre) }

    fun carpetas(lista: List<Cancion>): List<Carpeta> =
        lista.groupBy { it.carpeta }.map { (ruta, cs) ->
            Carpeta(ruta, ruta.substringAfterLast('/').ifBlank { "Almacenamiento" }, cs)
        }.sortedBy { normal(it.nombre) }

    /** Lo que se escribe en el buscador contra título, artista y álbum (sin tildes ni mayúsculas). */
    fun buscar(lista: List<Cancion>, texto: String): List<Cancion> {
        val q = normal(texto)
        if (q.isBlank()) return emptyList()
        val palabras = q.split(' ').filter { it.isNotBlank() }
        return lista.filter { c ->
            val todo = normal("${c.titulo} ${c.artista} ${c.album}")
            palabras.all { todo.contains(it) }
        }.sortedByDescending { if (normal(it.titulo).startsWith(q)) 2 else if (normal(it.artista).startsWith(q)) 1 else 0 }
    }

    private val ADORNO = Regex(
        """\s*[(\[][^)\]]*\b(v[ií]deo|audio|visuali[sz]er|lyrics?|letra|official|oficial|videoclip|clip|4k|hd)\b[^)\]]*[)\]]""",
        RegexOption.IGNORE_CASE,
    )

    /** La misma canción aunque venga de sitios distintos: «Hecho para ti (Video Oficial)» de «Latin Mafia» y
     *  «Hecho para ti» de «LATIN MAFIA, Humbe» dan la misma clave (un remix o un directo siguen siendo otra). */
    fun mismaCancion(titulo: String, artista: String): String =
        normal(titulo.replace(ADORNO, "").ifBlank { titulo }) + "|" + normal(principal(artista))

    fun principal(artista: String): String =
        artista.split(",", "&", " feat.", " ft.", " x ", " X ", ";", " y ").first().trim().ifBlank { artista }

    fun normal(s: String): String =
        Normalizer.normalize(s.lowercase(), Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "")
            .replace(Regex("[^a-z0-9ñ ]"), " ").replace(Regex(" +"), " ").trim()
}
