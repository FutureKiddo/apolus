// Internet en tu versión personal de Apolus: buscar en YouTube Music, abrir sus álbumes y sacar el audio de cada
// canción, con NewPipe Extractor (libre, GPL, sin cuenta ni claves). Esta versión NO se publica en la tienda (lo de
// YouTube va contra sus condiciones); la de la tienda tiene otro Red.kt que dice que no hay internet.
package com.nocheconfy.apolus.red

import com.nocheconfy.apolus.datos.Cancion
import com.nocheconfy.apolus.datos.EnRed
import com.nocheconfy.apolus.datos.Biblioteca
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import org.schabi.newpipe.extractor.MediaFormat
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.Page
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.downloader.Downloader
import org.schabi.newpipe.extractor.downloader.Request
import org.schabi.newpipe.extractor.downloader.Response
import org.schabi.newpipe.extractor.exceptions.AgeRestrictedContentException
import org.schabi.newpipe.extractor.exceptions.GeographicRestrictionException
import org.schabi.newpipe.extractor.exceptions.PaidContentException
import org.schabi.newpipe.extractor.exceptions.PrivateContentException
import org.schabi.newpipe.extractor.exceptions.ReCaptchaException
import org.schabi.newpipe.extractor.exceptions.SignInConfirmNotBotException
import org.schabi.newpipe.extractor.exceptions.YoutubeMusicPremiumContentException
import org.schabi.newpipe.extractor.channel.ChannelInfo
import org.schabi.newpipe.extractor.channel.ChannelInfoItem
import org.schabi.newpipe.extractor.channel.tabs.ChannelTabInfo
import org.schabi.newpipe.extractor.localization.ContentCountry
import org.schabi.newpipe.extractor.localization.Localization
import org.schabi.newpipe.extractor.playlist.PlaylistInfo
import org.schabi.newpipe.extractor.playlist.PlaylistInfoItem
import org.schabi.newpipe.extractor.search.SearchInfo
import org.schabi.newpipe.extractor.services.youtube.YoutubeParsingHelper
import org.schabi.newpipe.extractor.services.youtube.linkHandler.YoutubeSearchQueryHandlerFactory
import org.schabi.newpipe.extractor.stream.AudioTrackType
import org.schabi.newpipe.extractor.stream.DeliveryMethod
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import org.schabi.newpipe.extractor.stream.StreamType
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs

object Red {
    const val disponible = true
    private const val NAVEGADOR = "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:153.0) Gecko/20100101 Firefox/153.0"

    @Volatile
    private var listo = false
    private val audios = ConcurrentHashMap<String, AudioRed>()
    private val perfiles = ConcurrentHashMap<String, PerfilArtista>()

    private fun iniciar() {
        if (listo) return
        synchronized(this) {
            if (listo) return
            val l = Locale.getDefault()
            val pais = l.country.ifBlank { "ES" }
            NewPipe.init(Bajador, Localization(l.language.ifBlank { "es" }, pais), ContentCountry(pais))
            listo = true
        }
    }

    /** Lo que YouTube propone mientras escribes. */
    suspend fun sugerencias(texto: String): List<String> = withContext(Dispatchers.IO) {
        iniciar()
        runCatching { ServiceList.YouTube.suggestionExtractor.suggestionList(texto) }.getOrDefault(emptyList()).take(6)
    }

    /** Busca en YouTube Music. Al buscar canciones, también quién es (para la tarjeta del artista arriba). */
    suspend fun buscar(texto: String, tipo: TipoRed): ResultadosRed = withContext(Dispatchers.IO) {
        iniciar()
        if (tipo != TipoRed.Canciones) return@withContext buscarSolo(texto, tipo)
        coroutineScope {
            // «Todo» en Buscar: el mejor resultado (el artista), sus álbumes y las canciones, a la vez
            val artistas = async { runCatching { artistas(texto) }.getOrDefault(emptyList()) }
            val albumes = async { runCatching { buscarSolo(texto, TipoRed.Albumes).albumes }.getOrDefault(emptyList()) }
            buscarSolo(texto, tipo).copy(artistas = artistas.await(), albumes = albumes.await())
        }
    }

    private fun buscarSolo(texto: String, tipo: TipoRed): ResultadosRed {
        iniciar()
        val yt = ServiceList.YouTube
        val filtro = when (tipo) {
            TipoRed.Canciones -> YoutubeSearchQueryHandlerFactory.MUSIC_SONGS
            TipoRed.Videos -> YoutubeSearchQueryHandlerFactory.MUSIC_VIDEOS
            TipoRed.Albumes -> YoutubeSearchQueryHandlerFactory.MUSIC_ALBUMS
            TipoRed.Artistas -> YoutubeSearchQueryHandlerFactory.MUSIC_ARTISTS
        }
        val info = try {
            SearchInfo.getInfo(yt, yt.searchQHFactory.fromQuery(texto, listOf(filtro), ""))
        } catch (e: Exception) {
            throw FalloRed(mensaje(e), e)
        }
        return when (tipo) {
            TipoRed.Albumes -> ResultadosRed(albumes = info.relatedItems.filterIsInstance<PlaylistInfoItem>().map { albumDe(it) })
            TipoRed.Artistas -> ResultadosRed(artistas = info.relatedItems.filterIsInstance<ChannelInfoItem>().map { artistaRedDe(it) })
            else -> ResultadosRed(canciones = info.relatedItems.filterIsInstance<StreamInfoItem>().mapNotNull { cancionDe(it, tipo == TipoRed.Videos) })
        }
    }

    private fun artistas(texto: String): List<ArtistaRed> {
        val yt = ServiceList.YouTube
        val info = SearchInfo.getInfo(yt, yt.searchQHFactory.fromQuery(texto, listOf(YoutubeSearchQueryHandlerFactory.MUSIC_ARTISTS), ""))
        return info.relatedItems.filterIsInstance<ChannelInfoItem>().map { artistaRedDe(it) }
    }

    /**
     * La página de un artista: sus canciones más escuchadas (lo primero que da YouTube Music al buscarlo, solo las
     * suyas), sus álbumes y sencillos, sus vídeos y su foto en grande. Si [a] no trae dirección (uno de tu
     * Biblioteca), se busca por el nombre. Se recuerda mientras la app está abierta.
     */
    suspend fun artista(a: ArtistaRed): PerfilArtista = withContext(Dispatchers.IO) {
        iniciar()
        val clave = a.url.ifBlank { "n|" + Biblioteca.normal(a.nombre) }
        perfiles[clave]?.let { return@withContext it }
        val quien = if (a.url.isNotBlank()) a else {
            val l = try { artistas(a.nombre) } catch (e: Exception) { throw FalloRed(mensaje(e), e) }
            l.firstOrNull { Biblioteca.normal(it.nombre) == Biblioteca.normal(a.nombre) }
                ?: l.firstOrNull()?.takeIf { esDe(it.nombre, a.nombre) || esDe(a.nombre, it.nombre) }
                ?: a
        }
        val nombre = quien.nombre
        coroutineScope {
            val canciones = async { runCatching { buscarSolo(nombre, TipoRed.Canciones).canciones }.getOrNull() }
            val albumes = async { runCatching { buscarSolo(nombre, TipoRed.Albumes).albumes }.getOrNull() }
            val videos = async { runCatching { buscarSolo(nombre, TipoRed.Videos).canciones }.getOrNull() }
            // la foto del canal (más grande y nítida que la de la búsqueda); si tarda, la de la búsqueda.
            // Va fuera de este coroutineScope: lo de NewPipe no se puede cortar a medias y no hay que esperarlo.
            val id = Regex("""/channel/(UC[A-Za-z0-9_-]{22})""").find(quien.url)?.groupValues?.get(1)
            val canal = id?.let {
                CoroutineScope(Dispatchers.IO).async {
                    runCatching { ChannelInfo.getInfo(ServiceList.YouTube, "https://www.youtube.com/channel/$it") }.getOrNull()
                }
            }
            val cs = canciones.await()
            val al = albumes.await()
            val vs = videos.await()
            if (cs == null && al == null && vs == null) throw FalloRed("YouTube no responde")
            val suyas = cs.orEmpty().filter { esDe(it.artista, nombre) }.ifEmpty { cs.orEmpty() }
            val info = canal?.let { withTimeoutOrNull(4_000) { it.await() } }
            PerfilArtista(
                artista = quien,
                foto = info?.avatars?.maxByOrNull { it.height }?.url ?: quien.foto,
                populares = suyas.take(10),
                albumes = al.orEmpty().filter { esDe(it.artista, nombre) }.distinctBy { it.url },
                videos = vs.orEmpty().filter { esDe(it.artista, nombre) }.take(12),
            ).also { perfiles[clave] = it }
        }
    }

    /** Si [artistas] («Milo J, Nicki Nicole») lleva a [nombre] («Milo J») entero, no un trozo («Milo»). */
    private fun esDe(artistas: String, nombre: String): Boolean {
        val n = Biblioteca.normal(nombre)
        return n.isNotEmpty() && " ${Biblioteca.normal(artistas)} ".contains(" $n ")
    }

    private fun artistaRedDe(c: ChannelInfoItem) = ArtistaRed(
        url = c.url, nombre = artistaDe(c.name.orEmpty()), foto = c.thumbnails.maxByOrNull { it.height }?.url?.let { fotoGrande(it) },
        seguidores = c.subscriberCount,
    )

    /** Las fotos de Google se piden del tamaño que se quiera: «…=w120-h120-l90-rj» → «…=w720-h720-l90-rj». */
    private fun fotoGrande(url: String) = url.replace(Regex("""=w\d+-h\d+"""), "=w720-h720").replace(Regex("""=s\d+(?=-|$)"""), "=s720")

    /** Las canciones de un álbum, en orden, todas con su portada y su nombre. */
    suspend fun album(a: AlbumRed): List<Cancion> = withContext(Dispatchers.IO) {
        iniciar()
        val yt = ServiceList.YouTube
        try {
            val info = PlaylistInfo.getInfo(yt, a.url)
            val items = info.relatedItems.toMutableList()
            var pagina: Page? = info.nextPage
            while (Page.isValid(pagina) && items.size < 300) {
                val mas = PlaylistInfo.getMoreItems(yt, a.url, pagina)
                items += mas.items
                pagina = mas.nextPage
            }
            val portada = a.portada ?: info.thumbnails.maxByOrNull { it.height }?.url
            items.mapIndexedNotNull { i, s ->
                cancionDe(s, false)?.let { c ->
                    c.copy(album = a.titulo, albumId = EnRed.albumIdDe(a.titulo, a.artista), portadaUrl = portada ?: c.portadaUrl, pista = i + 1)
                }
            }
        } catch (e: Exception) {
            throw FalloRed(mensaje(e), e)
        }
    }

    /**
     * La mezcla de YouTube Music que sale de una canción (lo que suena «a partir de» ella), sin esa canción. Si YouTube
     * Music no la da, la mezcla normal de YouTube (vídeos, con el título limpio).
     */
    suspend fun mezcla(video: String): List<Cancion> = withContext(Dispatchers.IO) {
        iniciar()
        val yt = ServiceList.YouTube
        var fallo: Exception? = null
        for (lista in listOf("RDAMVM$video", "RD$video")) {
            val url = "https://www.youtube.com/watch?v=$video&list=$lista"
            try {
                val info = PlaylistInfo.getInfo(yt, url)
                val items = info.relatedItems.toMutableList()
                if (Page.isValid(info.nextPage) && items.size < 40) runCatching { items += PlaylistInfo.getMoreItems(yt, url, info.nextPage).items }
                val l = items.filterIsInstance<StreamInfoItem>().mapNotNull { cancionDe(it, esVideo = !it.uploaderName.orEmpty().endsWith(" - Topic")) }
                    .filter { it.red != video }.distinctBy { it.id }
                if (l.size >= 4) return@withContext l
            } catch (e: Exception) {
                fallo = e
            }
        }
        throw FalloRed(fallo?.let { mensaje(it) } ?: "YouTube no tiene mezcla para esta canción", fallo)
    }

    /** La canción de YouTube Music que mejor encaja con un título y un artista (la primera de ese artista), o null. */
    suspend fun cancionPara(titulo: String, artista: String): Cancion? = withContext(Dispatchers.IO) {
        val r = runCatching { buscar("$titulo $artista", TipoRed.Canciones).canciones }.getOrDefault(emptyList())
        val quien = Biblioteca.normal(Biblioteca.principal(artista))
        r.take(6).firstOrNull { val a = Biblioteca.normal(it.artista); a.contains(quien) || quien.contains(a) } ?: r.firstOrNull()
    }

    /** Una canción de una lista de fuera (Apple Music): lo justo para buscarla en YouTube Music. */
    data class Pedida(val titulo: String, val artista: String, val portada: String?)

    /** Lo que más suena ahora en [pais]: la lista pública y gratis de Apple Music (sin cuenta), en orden. */
    suspend fun tendencias(pais: String, cuantas: Int = 25): List<Pedida> = withContext(Dispatchers.IO) {
        val texto = try {
            val c = (URL("https://rss.marketingtools.apple.com/api/v2/${pais.lowercase()}/music/most-played/$cuantas/songs.json").openConnection() as HttpURLConnection)
            c.connectTimeout = 10_000; c.readTimeout = 15_000
            c.instanceFollowRedirects = true
            c.setRequestProperty("User-Agent", NAVEGADOR)
            if (c.responseCode != 200) throw IOException("Apple ${c.responseCode}")
            c.inputStream.use { it.readBytes().decodeToString() }
        } catch (e: Exception) {
            throw FalloRed(mensaje(e), e)
        }
        val res = JSONObject(texto).getJSONObject("feed").getJSONArray("results")
        (0 until res.length()).map { res.getJSONObject(it) }.map { j ->
            Pedida(j.optString("name"), j.optString("artistName"), j.optString("artworkUrl100").replace("100x100bb", "600x600bb").ifBlank { null })
        }
    }

    /**
     * Una lista o un álbum público de Spotify por su enlace («Compartir › Copiar enlace»), sin cuenta: se lee la página
     * que da Spotify para ponerlo en otras webs. Spotify solo enseña ahí las 100 primeras canciones.
     */
    suspend fun listaSpotify(enlace: String): com.nocheconfy.apolus.datos.Spotify.Lista = withContext(Dispatchers.IO) {
        val (tipo, id) = idSpotify(enlace)
            // un enlace corto (spotify.link…): se sigue hasta el de verdad
            ?: enlace.trim().takeIf { it.startsWith("http") && it.contains("spoti", ignoreCase = true) }?.let { idSpotify(seguir(it)) }
            ?: throw FalloRed("Ese enlace no es de una lista ni de un álbum de Spotify")
        val e = entidadSpotify(tipo, id)
        val nombre = e.optString("name").ifBlank { e.optString("title") }.ifBlank { "Lista de Spotify" }
        val pistas = e.optJSONArray("trackList") ?: throw FalloRed("Esa lista no existe o es privada")
        val lista = (0 until pistas.length()).mapNotNull { i ->
            val t = pistas.optJSONObject(i) ?: return@mapNotNull null
            if (t.optString("entityType", "track") != "track") return@mapNotNull null
            com.nocheconfy.apolus.datos.Spotify.Pista(
                titulo = t.optString("title").ifBlank { return@mapNotNull null },
                // «Bad Bunny, Chencho Corleone» (con espacios duros)
                artista = t.optString("subtitle").replace('\u00A0', ' ').replace(Regex("""\s*,\s*"""), ", ").trim(),
                album = if (tipo == "album") nombre else "",
                ms = t.optLong("duration"),
                uri = t.optString("uri").ifBlank { null },
            )
        }
        if (lista.isEmpty()) throw FalloRed("Esa lista está vacía o es privada")
        com.nocheconfy.apolus.datos.Spotify.Lista(nombre, e.optString("subtitle").replace('\u00A0', ' '), lista, "spotify:$tipo:$id",
            cortada = lista.size >= 100, portada = portadaDe(e))
    }

    /** La carátula de una lista de Spotify ya traída («spotify:playlist:<id>»), para las que se trajeron sin ella. */
    suspend fun portadaSpotify(uri: String): String? = withContext(Dispatchers.IO) {
        val partes = uri.split(':')
        if (partes.size != 3) return@withContext null
        runCatching { portadaDe(entidadSpotify(partes[1], partes[2])) }.getOrNull()
    }

    /** La imagen más grande de las que da Spotify para la lista (su carátula propia, o el mosaico que hace él). */
    private fun portadaDe(e: JSONObject): String? {
        fun mayor(a: org.json.JSONArray?, ancho: String): String? {
            a ?: return null
            var mejor: String? = null
            var w = -1
            for (i in 0 until a.length()) {
                val o = a.optJSONObject(i) ?: continue
                val u = o.optString("url").ifBlank { null } ?: continue
                val x = o.optInt(ancho, 0)
                if (x > w) { w = x; mejor = u }
            }
            return mejor
        }
        return mayor(e.optJSONObject("coverArt")?.optJSONArray("sources"), "width")
            ?: mayor(e.optJSONObject("visualIdentity")?.optJSONArray("image"), "maxWidth")
            ?: mayor(e.optJSONArray("images"), "width")
    }

    /** Los datos de una lista o un álbum de Spotify, de su página para insertar (la pública, sin cuenta). */
    private fun entidadSpotify(tipo: String, id: String): JSONObject {
        val html = try {
            val c = (URL("https://open.spotify.com/embed/$tipo/$id").openConnection() as HttpURLConnection)
            c.connectTimeout = 10_000; c.readTimeout = 15_000
            c.setRequestProperty("User-Agent", NAVEGADOR)
            c.setRequestProperty("Accept-Language", "es-ES,es;q=0.9")
            if (c.responseCode != 200) throw IOException("Spotify ${c.responseCode}")
            c.inputStream.use { it.readBytes().decodeToString() }
        } catch (e: Exception) {
            throw FalloRed(mensaje(e), e)
        }
        val datos = Regex("""<script id="__NEXT_DATA__"[^>]*>(.*?)</script>""", RegexOption.DOT_MATCHES_ALL).find(html)?.groupValues?.get(1)
            ?: throw FalloRed("Spotify no ha dado la lista; prueba otra vez")
        val e = runCatching {
            JSONObject(datos).getJSONObject("props").getJSONObject("pageProps").getJSONObject("state").getJSONObject("data").getJSONObject("entity")
        }.getOrNull() ?: throw FalloRed("Esa lista no existe o es privada")
        return e
    }

    /** «https://open.spotify.com/intl-es/playlist/<id>?si=…» o «spotify:album:<id>» → («playlist», id). */
    private fun idSpotify(texto: String): Pair<String, String>? =
        Regex("""(?:open\.spotify\.com/(?:intl-[a-zA-Z-]+/)?(?:embed/)?|spotify:)(playlist|album)[/:]([A-Za-z0-9]{22})""")
            .find(texto)?.let { it.groupValues[1] to it.groupValues[2] }

    /** Sigue un enlace corto y devuelve adónde lleva (la dirección final y lo que dice la página, por si redirige dentro). */
    private fun seguir(url: String): String = runCatching {
        val c = (URL(url).openConnection() as HttpURLConnection)
        c.connectTimeout = 10_000; c.readTimeout = 10_000
        c.instanceFollowRedirects = true
        c.setRequestProperty("User-Agent", NAVEGADOR)
        // como mucho 300 KB (readNBytes no está en los Android de antes de la 13)
        val cuerpo = c.inputStream.use { s ->
            val todo = java.io.ByteArrayOutputStream()
            val trozo = ByteArray(8192)
            while (todo.size() < 300_000) { val n = s.read(trozo); if (n < 0) break; todo.write(trozo, 0, n) }
            todo.toByteArray().decodeToString()
        }
        c.url.toString() + "\n" + cuerpo
    }.getOrDefault("")

    /** Listas de YouTube Music que encajan con [texto] (para las mezclas de una onda: «trap argentino»…). */
    suspend fun buscarListas(texto: String): List<AlbumRed> = withContext(Dispatchers.IO) {
        iniciar()
        val yt = ServiceList.YouTube
        try {
            val info = SearchInfo.getInfo(yt, yt.searchQHFactory.fromQuery(texto, listOf(YoutubeSearchQueryHandlerFactory.MUSIC_PLAYLISTS), ""))
            info.relatedItems.filterIsInstance<PlaylistInfoItem>().map { albumDe(it) }
        } catch (e: Exception) {
            throw FalloRed(mensaje(e), e)
        }
    }

    /** Las canciones de una lista de YouTube (hasta [maximo]), cada una con lo suyo (no se les pone el nombre de la lista). */
    suspend fun lista(url: String, maximo: Int = 120): List<Cancion> = withContext(Dispatchers.IO) {
        iniciar()
        val yt = ServiceList.YouTube
        try {
            val info = PlaylistInfo.getInfo(yt, url)
            val items = info.relatedItems.toMutableList()
            var pagina: Page? = info.nextPage
            while (Page.isValid(pagina) && items.size < maximo) {
                val mas = PlaylistInfo.getMoreItems(yt, url, pagina)
                items += mas.items
                pagina = mas.nextPage
            }
            items.filterIsInstance<StreamInfoItem>().take(maximo)
                .mapNotNull { cancionDe(it, esVideo = !it.uploaderName.orEmpty().endsWith(" - Topic")) }.distinctBy { it.id }
        } catch (e: Exception) {
            throw FalloRed(mensaje(e), e)
        }
    }

    /** Los vídeos públicos de un canal, convertidos a canciones con el ID del vídeo como fuente original. */
    suspend fun canal(url: String): CanalRed = withContext(Dispatchers.IO) {
        iniciar()
        val yt = ServiceList.YouTube
        try {
            val info = ChannelInfo.getInfo(yt, url)
            val videos = info.tabs.firstOrNull { tab ->
                tab.contentFilters.any { it.equals("videos", ignoreCase = true) } ||
                    tab.url.trimEnd('/').endsWith("/videos", ignoreCase = true)
            } ?: info.tabs.firstOrNull() ?: throw FalloRed("Este canal no muestra vídeos públicos")
            val primera = ChannelTabInfo.getInfo(yt, videos)
            val items = primera.relatedItems.toMutableList()
            var pagina: Page? = primera.nextPage
            while (Page.isValid(pagina) && items.size < 300) {
                val siguiente = pagina ?: break
                val mas = ChannelTabInfo.getMoreItems(yt, videos, siguiente)
                items += mas.items
                pagina = mas.nextPage
            }
            CanalRed(
                url = info.url,
                nombre = info.name.ifBlank { "Canal de YouTube" },
                portada = info.avatars.maxByOrNull { it.height }?.url,
                canciones = items.filterIsInstance<StreamInfoItem>().mapNotNull { cancionDe(it, true) },
            )
        } catch (e: Exception) {
            if (e is FalloRed) throw e
            throw FalloRed(mensaje(e), e)
        }
    }

    /**
     * El audio de un vídeo (espera a internet: solo desde un hilo de fondo). [calidad]: «alta» (Opus, el mejor) o
     * «ahorro» (el más ligero que suene bien). Se recuerda hasta poco antes de que caduque.
     */
    fun audio(video: String, calidad: String): AudioRed {
        val clave = "$video|$calidad"
        audios[clave]?.takeIf { it.caduca > System.currentTimeMillis() }?.let { return it }
        iniciar()
        val info = try {
            StreamInfo.getInfo(ServiceList.YouTube, "https://www.youtube.com/watch?v=$video")
        } catch (e: Exception) {
            throw FalloRed(mensaje(e), e)
        }
        val todos = info.audioStreams.filter { it.deliveryMethod == DeliveryMethod.PROGRESSIVE_HTTP && it.isUrl && !it.content.isNullOrBlank() }
        // el audio original (no el doblado por la IA de YouTube)
        val originales = todos.filter { it.audioTrackType == null || it.audioTrackType == AudioTrackType.ORIGINAL }.ifEmpty { todos }
        if (originales.isEmpty()) throw FalloRed("Este vídeo no tiene audio que se pueda escuchar")
        val elegido = if (calidad == "ahorro") {
            originales.filter { it.averageBitrate > 0 }.minByOrNull { abs(it.averageBitrate - 64) } ?: originales.first()
        } else {
            originales.filter { it.format == MediaFormat.WEBMA_OPUS }.maxByOrNull { it.averageBitrate }
                ?: originales.maxBy { it.averageBitrate }
        }
        val url = elegido.content
        val agente = if (YoutubeParsingHelper.isVisionOsStreamingUrl(url)) YoutubeParsingHelper.getVisionOsUserAgent(null) else NAVEGADOR
        val caduca = Regex("""[?&]expire=(\d+)""").find(url)?.groupValues?.get(1)?.toLongOrNull()?.let { it * 1000 - 30 * 60_000 }
            ?: (System.currentTimeMillis() + 3 * 3600_000)
        val a = AudioRed(
            url = url, agente = agente, mime = if (elegido.format == MediaFormat.M4A) "audio/mp4" else "audio/webm",
            kbps = elegido.averageBitrate.coerceAtLeast(0), tam = elegido.itagItem?.contentLength ?: -1,
            album = albumDeDescripcion(info.description?.content().orEmpty()), caduca = caduca,
        )
        audios[clave] = a
        return a
    }

    /** Para cuando YouTube rechaza una dirección (ha caducado antes de tiempo): la próxima vez se pide otra. */
    fun olvidarAudio(video: String) {
        audios.keys.removeIf { it.startsWith("$video|") }
    }

    // ------------------------------------------------------------ de lo de YouTube a lo de Apolus

    private val ID_VIDEO = Regex("""[?&]v=([A-Za-z0-9_-]{11})""")

    private fun cancionDe(s: StreamInfoItem, esVideo: Boolean): Cancion? {
        if (s.streamType == StreamType.LIVE_STREAM || s.streamType == StreamType.AUDIO_LIVE_STREAM) return null
        val v = ID_VIDEO.find(s.url)?.groupValues?.get(1) ?: return null
        var artista = artistaDe(s.uploaderName.orEmpty()).ifBlank { "Artista desconocido" }
        var titulo = (if (esVideo) tituloDeVideo(s.name.orEmpty(), artista) else s.name.orEmpty()).ifBlank { "Sin título" }
        if (esVideo) DE_OTRO.find(titulo)?.takeIf { !NO_ES_ARTISTA.containsMatchIn(it.groupValues[2]) }?.let { m ->
            artista = m.groupValues[1].trim()
            titulo = m.groupValues[2].trim()
        }
        return Cancion(
            id = EnRed.idDe(v), titulo = titulo, artista = artista, album = "", albumId = EnRed.idDe("a|$v"),
            duracion = s.duration.coerceAtLeast(0) * 1000, carpeta = "Internet", anadida = 0, pista = 0, tipo = "audio/webm", kbps = 0,
            red = v, portadaUrl = s.thumbnails.maxByOrNull { it.height }?.url,
        )
    }

    private fun albumDe(p: PlaylistInfoItem) = AlbumRed(
        url = p.url, titulo = p.name.orEmpty().replace(Regex("""^(Album|Álbum|EP|Single|Sencillo) · """), ""),
        artista = artistaDe(p.uploaderName.orEmpty()), portada = p.thumbnails.maxByOrNull { it.height }?.url,
    )

    /** «LATIN MAFIA - Topic» → «LATIN MAFIA»; «Fred again . .» → «Fred again..» */
    private fun artistaDe(s: String) = s.removeSuffix(" - Topic").replace(Regex("""\s+\."""), ".")
        .replace(CANAL_OFICIAL, "").trim()

    /** «Artista - Título» en un vídeo que no ha subido el artista (un sello, un canal de música). */
    private val DE_OTRO = Regex("""^([^\-–—|]{2,40}?)\s+[-–—]\s+(.{2,})$""")

    /** «Cuestiones - Live from NPR's Tiny Desk»: lo de después del guion es la versión, no el título. */
    private val NO_ES_ARTISTA = Regex("""^(live|en vivo|en directo|ac[uú]stic|remaster|versi[oó]n|remix|session|sesi[oó]n|from|desde|ft\.|feat)""", RegexOption.IGNORE_CASE)

    /** «高中正義 公式チャンネル», «Quevedo Official», «KAROL G VEVO» → el nombre solo (los canales de vídeo de las mezclas). */
    private val CANAL_OFICIAL = Regex("""^official\s+|\s*(公式チャンネル|公式|official( youtube)?( channel)?|canal oficial|oficial|vevo)$""", RegexOption.IGNORE_CASE)

    private val ETIQUETA = Regex(
        """\s*[(\[][^)\]]*(v[ií]deo|audio|visuali[sz]er|lyrics?|letra|official|oficial|videoclip|clip|4k|hd)[^)\]]*[)\]]""",
        RegexOption.IGNORE_CASE,
    )

    /** «LATIN MAFIA - Julieta (Video Oficial)» → «Julieta». */
    private fun tituloDeVideo(nombre: String, artista: String): String {
        var t = nombre.replace(ETIQUETA, "").trim()
        for (sep in listOf(" - ", " – ", " — ", " | ")) {
            val i = t.indexOf(sep)
            if (i > 0 && t.substring(0, i).trim().equals(artista, ignoreCase = true)) {
                t = t.substring(i + sep.length).trim()
                break
            }
        }
        return t.ifBlank { nombre }
    }

    /**
     * Las canciones de YouTube Music llevan una descripción automática: «Provided to YouTube by …», luego
     * «Canción · Artista», luego el álbum, luego ℗ y la fecha. Aquí se saca el álbum.
     */
    private fun albumDeDescripcion(d: String): String? {
        if (!d.contains("Provided to YouTube by")) return null
        val partes = d.split("<br><br>", "\n\n").map { sinHtml(it).trim() }
        val i = partes.indexOfFirst { it.startsWith("Provided to YouTube by") }
        val album = partes.getOrNull(i + 2) ?: return null
        return album.takeUnless { it.startsWith("℗") || it.startsWith("©") || it.startsWith("Released on") || it.isBlank() }
    }

    /** Quita las etiquetas y traduce los &amp; &#39;… de un trozo de HTML. */
    private fun sinHtml(h: String): String = h.replace(Regex("<[^>]+>"), "")
        .replace(Regex("&#(x?)([0-9a-fA-F]+);")) { m ->
            val n = if (m.groupValues[1].isEmpty()) m.groupValues[2].toIntOrNull() else m.groupValues[2].toIntOrNull(16)
            n?.let { String(Character.toChars(it)) } ?: m.value
        }
        .replace("&quot;", "\"").replace("&apos;", "'").replace("&lt;", "<").replace("&gt;", ">").replace("&nbsp;", " ").replace("&amp;", "&")

    private fun mensaje(e: Throwable): String = when (e) {
        is GeographicRestrictionException -> "No está disponible en tu país"
        is AgeRestrictedContentException -> "Tiene restricción de edad"
        is YoutubeMusicPremiumContentException -> "Solo con YouTube Music Premium"
        is PaidContentException -> "Es de pago"
        is PrivateContentException -> "Es privada"
        is SignInConfirmNotBotException, is ReCaptchaException -> "YouTube te ha frenado un rato; prueba más tarde"
        is IOException -> "Sin conexión"
        else -> if (e.cause is IOException) "Sin conexión" else "YouTube no responde"
    }

    /** Cómo pide NewPipe las cosas a YouTube: con la conexión normal de Android. */
    private object Bajador : Downloader() {
        override fun execute(r: Request): Response {
            val c = (URL(r.url()).openConnection() as HttpURLConnection).apply {
                requestMethod = r.httpMethod()
                connectTimeout = 15_000
                readTimeout = 20_000
                setRequestProperty("User-Agent", NAVEGADOR)
            }
            for ((k, vs) in r.headers()) vs.forEachIndexed { i, v -> if (i == 0) c.setRequestProperty(k, v) else c.addRequestProperty(k, v) }
            r.dataToSend()?.let { datos ->
                c.doOutput = true
                c.outputStream.use { it.write(datos) }
            }
            val codigo = c.responseCode
            if (codigo == 429) throw ReCaptchaException("reCaptcha", r.url())
            val cuerpo = (if (codigo >= 400) c.errorStream else c.inputStream)?.use { it.readBytes().decodeToString() }.orEmpty()
            return Response(codigo, c.responseMessage, c.headerFields.filterKeys { it != null }.mapKeys { it.key!! }, cuerpo, c.url.toString())
        }
    }
}
