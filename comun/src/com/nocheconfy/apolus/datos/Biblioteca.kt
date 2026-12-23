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

    /** Si [otra] va justo detrás de esta en su disco: entonces no se mezclan, suenan seguidas, como en el disco. */
    fun seguidaEnDisco(otra: Cancion): Boolean =
        album.isNotBlank() && album.equals(otra.album, ignoreCase = true) && pista > 0 && otra.pista == pista + 1 &&
            (albumId == otra.albumId || artista.equals(otra.artista, ignoreCase = true))
}

data class Album(val id: Long, val titulo: String, val artista: String, val canciones: List<Cancion>)
data class Artista(val nombre: String, val canciones: List<Cancion>)
data class Carpeta(val ruta: String, val nombre: String, val canciones: List<Cancion>)

object Biblioteca {
    // Hechos una vez (antes se creaban en cada llamada: miles de veces por letra al buscar).
    private val MARCAS = Regex("\\p{Mn}+")
    private val RAROS = Regex("[^a-z0-9ñ ]")
    private val ESPACIOS = Regex(" +")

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

    fun albumes(lista: List<Cancion>): List<Album> {
        // casi siempre te piden los de toda tu música, la misma lista: se hace una vez
        albumesDe?.let { (l, r) -> if (l === lista) return r }
        val r = lista.groupBy { it.albumId }.map { (id, cs) ->
            Album(id, cs.first().album, cs.groupingBy { it.artistaPrincipal }.eachCount().maxByOrNull { it.value }?.key.orEmpty(),
                cs.sortedWith(compareBy({ it.pista }, { it.titulo.lowercase() })))
        }.sortedBy { normal(it.titulo) }
        albumesDe = lista to r
        return r
    }

    fun artistas(lista: List<Cancion>): List<Artista> {
        artistasDe?.let { (l, r) -> if (l === lista) return r }
        val r = lista.groupBy { it.artistaPrincipal }.map { (n, cs) -> Artista(n, cs) }.sortedBy { normal(it.nombre) }
        artistasDe = lista to r
        return r
    }

    @Volatile private var albumesDe: Pair<List<Cancion>, List<Album>>? = null
    @Volatile private var artistasDe: Pair<List<Cancion>, List<Artista>>? = null

    fun carpetas(lista: List<Cancion>): List<Carpeta> =
        lista.groupBy { it.carpeta }.map { (ruta, cs) ->
            Carpeta(ruta, ruta.substringAfterLast('/').ifBlank { "Almacenamiento" }, cs)
        }.sortedBy { normal(it.nombre) }

    /**
     * Lo que se escribe en el buscador contra título, artista y álbum (sin tildes ni mayúsculas). Rápido aunque
     * tengas miles de canciones: el texto de cada una ya preparado se guarda (ver [indice]) y no se rehace en cada letra.
     */
    fun buscar(lista: List<Cancion>, texto: String): List<Cancion> {
        val q = normal(texto)
        if (q.isBlank()) return emptyList()
        val palabras = q.split(' ').filter { it.isNotBlank() }
        val ind = indice(lista)
        return lista.filter { c ->
            val todo = ind[c.id]?.todo ?: return@filter false
            palabras.all { todo.contains(it) }
        }.sortedByDescending { c ->
            val i = ind[c.id]
            if (i?.titulo?.startsWith(q) == true) 2 else if (i?.artista?.startsWith(q) == true) 1 else 0
        }
    }

    /** El texto de búsqueda de una canción, ya sin tildes ni mayúsculas. */
    private class Clave(val todo: String, val titulo: String, val artista: String)

    @Volatile
    private var indiceDe: Pair<List<Cancion>, Map<Long, Clave>>? = null

    /** Las claves de búsqueda de [lista] (se rehacen solo si cambia la lista: al llegar o quitarse canciones). */
    private fun indice(lista: List<Cancion>): Map<Long, Clave> {
        indiceDe?.let { (l, m) -> if (l === lista) return m }
        val m = HashMap<Long, Clave>(lista.size * 2)
        for (c in lista) m[c.id] = Clave(normal("${c.titulo} ${c.artista} ${c.album}"), normal(c.titulo), normal(c.artista))
        indiceDe = lista to m
        return m
    }

    private val ADORNO = Regex(
        """\s*[(\[][^)\]]*\b(v[ií]deo|audio|visuali[sz]er|lyrics?|letra|official|oficial|videoclip|clip|4k|hd)\b[^)\]]*[)\]]""",
        RegexOption.IGNORE_CASE,
    )

    /** La misma canción aunque venga de sitios distintos: «Hecho para ti (Video Oficial)» de «Latin Mafia» y
     *  «Hecho para ti» de «LATIN MAFIA, Humbe» dan la misma clave (un remix o un directo siguen siendo otra). */
    fun mismaCancion(titulo: String, artista: String): String =
        mismas.getOrPut2("$titulo\u0000$artista") { normal(titulo.replace(ADORNO, "").ifBlank { titulo }) + "|" + normal(principal(artista)) }

    fun principal(artista: String): String =
        principales.getOrPut2(artista) {
            val t = artista.trim()
            ENTEROS.firstOrNull { n -> t.startsWith(n, ignoreCase = true) && sigueOtro(t.substring(n.length)) }?.let { t.take(it.length) }
                ?: t.split(",", "&", " feat.", " ft.", " x ", " X ", ";", " y ").first().trim().ifBlank { artista }
        }

    /**
     * Artistas con una coma, un «&» o una «y» en el nombre: no son dos artistas («Tyler, The Creator» no es «Tyler» con
     * otro). Se miran al principio de lo que pone en el artista, y detrás tiene que acabar o venir otro artista.
     */
    private val ENTEROS = listOf(
        "Tyler, The Creator", "Earth, Wind & Fire", "Crosby, Stills, Nash & Young", "Crosby, Stills & Nash", "Emerson, Lake & Palmer",
        "Peter, Paul and Mary", "Blood, Sweat & Tears", "Simon & Garfunkel", "Daryl Hall & John Oates", "Hall & Oates", "Mumford & Sons",
        "Chase & Status", "Sly & The Family Stone", "Belle & Sebastian", "Iron & Wine", "Above & Beyond", "Hootie & The Blowfish",
        "Marina & The Diamonds", "Bob Marley & The Wailers", "Tom Petty & The Heartbreakers", "Echo & The Bunnymen",
        "Siouxsie & The Banshees", "Kool & The Gang", "Sam & Dave", "Ike & Tina Turner", "Florence + The Machine",
        "Wisin & Yandel", "Wisin y Yandel", "Zion & Lennox", "Zion y Lennox", "Jesse & Joy", "Chino & Nacho", "Alexis & Fido",
        "Alexis y Fido", "Ángel & Khriz", "Ángel y Khriz", "Angel & Khriz", "Angel y Khriz", "Héctor & Tito", "Héctor y Tito",
        "Jowell & Randy", "Jowell y Randy", "Andy & Lucas", "Andy y Lucas", "Baby Rasta & Gringo", "Baby Rasta y Gringo",
        "R.K.M & Ken-Y", "Carlos y Alejandra",
    ).sortedByDescending { it.length }

    private fun sigueOtro(resto: String): Boolean {
        val r = resto.trimStart()
        return r.isEmpty() || r[0] in ",&;(" || resto.startsWith(" feat", true) || resto.startsWith(" ft", true) ||
            resto.startsWith(" x ", true) || resto.startsWith(" y ") || resto.startsWith(" con ", true) || resto.startsWith(" with ", true)
    }

    fun normal(s: String): String =
        normales.getOrPut2(s) { Normalizer.normalize(s.lowercase(), Normalizer.Form.NFD).replace(MARCAS, "").replace(RAROS, " ").replace(ESPACIOS, " ").trim() }

    // Lo de arriba se pide miles de veces (Eco, Olimpo, juntar lo de tus aparatos, cada artista…) y con las mismas
    // palabras: se calcula una vez y se recuerda. Antes, cada 15 s de música se rehacía todo en el hilo de la ventana
    // y daba tirones al bajar. (Si se llenan, se vacían: son solo atajos.)
    private val mismas = java.util.concurrent.ConcurrentHashMap<String, String>()
    private val principales = java.util.concurrent.ConcurrentHashMap<String, String>()
    private val normales = java.util.concurrent.ConcurrentHashMap<String, String>()

    private inline fun java.util.concurrent.ConcurrentHashMap<String, String>.getOrPut2(k: String, hacer: () -> String): String {
        get(k)?.let { return it }
        if (size > 60_000) clear()
        val v = hacer()
        put(k, v)
        return v
    }
}
