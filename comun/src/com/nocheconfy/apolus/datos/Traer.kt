// «Traer listas»: un solo sitio para traer una lista de otra app.
//  · Por su enlace: Spotify (la página pública para insertar), YouTube Music y YouTube (sus listas públicas o no
//    listadas). Ver Spotify.traerEnlace.
//  · Desde capturas: las apps que no dejan leer sus listas sin entrar en tu cuenta (Amazon Music, Apple Music, Deezer,
//    Tidal…). Haces capturas de la lista, Apolus lee el texto en tu aparato (no se sube a ningún sitio) y saca de ahí
//    cada canción y su artista. Aquí está lo de entender ese texto; leerlo es de cada aparato (plataforma.leerTexto).
package com.nocheconfy.apolus.datos

object Traer {
    /** De dónde viene una lista. [porEnlace]: se puede leer con su enlace; [color]: el suyo (ARGB), para su marca. */
    enum class Servicio(val nombre: String, val kicker: String, val porEnlace: Boolean, val color: Long) {
        Spotify("Spotify", "De Spotify", true, 0xFF1ED760),
        YoutubeMusic("YouTube Music", "De YouTube Music", true, 0xFFFF3B4E),
        Youtube("YouTube", "De YouTube", true, 0xFFFF3B4E),
        AmazonMusic("Amazon Music", "De Amazon Music", false, 0xFF25D1DA),
        AppleMusic("Apple Music", "De Apple Music", false, 0xFFFA4D68),
        Deezer("Deezer", "De Deezer", false, 0xFFA238FF),
        Tidal("Tidal", "De Tidal", false, 0xFFE8E8EC),
        SoundCloud("SoundCloud", "De SoundCloud", false, 0xFFFF7A1A),
        Capturas("tus capturas", "De tus capturas", false, 0xFFB9B9C2),
    }

    /** El enlace que hay en lo que se comparte («Escucha esto en Spotify: https://…»), o null si no hay ninguno. */
    fun enlace(texto: String): String? =
        Regex("""https?://\S+""").find(texto)?.value?.trimEnd('.', ',', ')', '»', '"', '\'')
            ?: Regex("""spotify:(playlist|album):[A-Za-z0-9]{22}""").find(texto)?.value

    /** De qué app es un enlace (o un texto con un enlace dentro); null si no es de ninguna que se conozca. */
    fun servicio(texto: String): Servicio? {
        val t = (enlace(texto) ?: return null).lowercase()
        return when {
            t.startsWith("spotify:") || Regex("""^https?://([a-z0-9-]+\.)*(spotify\.com|spotify\.link|spoti\.fi)/""").containsMatchIn(t) -> Servicio.Spotify
            Regex("""^https?://music\.youtube\.com/""").containsMatchIn(t) -> Servicio.YoutubeMusic
            Regex("""^https?://([a-z0-9-]+\.)*(youtube\.com|youtu\.be)/""").containsMatchIn(t) -> Servicio.Youtube
            Regex("""^https?://([a-z0-9-]+\.)*(music\.amazon\.[a-z.]+|amazon\.[a-z.]+/music|amzn\.(to|eu))/?""").containsMatchIn(t) ->
                if (t.contains("amzn.") && !t.contains("music")) null else Servicio.AmazonMusic
            Regex("""^https?://([a-z0-9-]+\.)*music\.apple\.com/""").containsMatchIn(t) -> Servicio.AppleMusic
            Regex("""^https?://([a-z0-9-]+\.)*(deezer\.com|deezer\.page\.link|dzr\.page\.link)/""").containsMatchIn(t) -> Servicio.Deezer
            Regex("""^https?://([a-z0-9-]+\.)*tidal\.com/""").containsMatchIn(t) -> Servicio.Tidal
            Regex("""^https?://([a-z0-9-]+\.)*soundcloud\.(com|app\.goo\.gl)/""").containsMatchIn(t) -> Servicio.SoundCloud
            else -> null
        }
    }

    // ------------------------------------------------------------ desde capturas

    /**
     * Un trozo de texto leído en una captura, con su sitio en ella, todo medido en anchos de la captura (x = 0,5 es la
     * mitad; [x], [y]: su esquina de arriba a la izquierda). Cada aparato parte las líneas donde hay un hueco grande
     * (el título y la duración, a cada lado, son dos trozos).
     */
    data class Linea(val texto: String, val x: Float, val y: Float, val ancho: Float, val alto: Float)

    /** El texto de una captura; [alto]: lo que mide de alto, en anchos (un móvil de pie, unos 2,2; una captura larga, más). */
    data class Captura(val lineas: List<Linea>, val alto: Float) {
        companion object {
            /** De píxeles ([ancho] × [altoPx]) a anchos de la captura. */
            fun dePixeles(ancho: Int, altoPx: Int, trozos: List<Linea>): Captura {
                val w = ancho.coerceAtLeast(1).toFloat()
                return Captura(trozos.map { Linea(it.texto, it.x / w, it.y / w, it.ancho / w, it.alto / w) }, altoPx / w)
            }
        }
    }

    /** Lo sacado de unas capturas: el nombre de la lista (si se ve), de qué app son y sus canciones, en orden. */
    data class Leida(val nombre: String?, val servicio: Servicio?, val pistas: List<Spotify.Pista>)

    /**
     * Las canciones de una lista, de las capturas de esa lista (en el orden en que se hicieron; si se solapan al
     * bajar, las repetidas cuentan una vez). Cada fila de una lista es casi siempre igual en todas las apps: la
     * carátula, el título y debajo, más pequeño, el artista (a veces «Artista • Álbum»); a la derecha, la duración o
     * «⋮». Así que se busca la columna donde empiezan más trozos de texto (la de los títulos) y se leen de dos en dos.
     */
    fun leerCapturas(capturas: List<Captura>): Leida {
        val pistas = ArrayList<Spotify.Pista>()
        val vistas = HashSet<String>()
        val soloTitulo = HashSet<String>()
        var nombre: String? = null
        for ((n, captura) in capturas.withIndex()) {
            val (filas, cabecera) = filas(captura)
            if (n == 0) nombre = cabecera
            for ((t, a) in filas) {
                val titulo = limpiarTitulo(t)
                val artista = limpiarArtista(a)
                if (titulo.length < 2 || esDeLaApp(titulo) || (nombre != null && Biblioteca.normal(titulo) == Biblioteca.normal(nombre!!))) continue
                val k = Biblioteca.mismaCancion(titulo, artista)
                val kt = Biblioteca.normal(titulo)
                // la misma canción en dos capturas (o una vez sin artista, cortada por abajo)
                if (k in vistas || (artista.isBlank() && kt in soloTitulo)) continue
                if (artista.isBlank()) {
                    // si ya hay una con este título y artista, esta es la misma cortada
                    if (pistas.any { Biblioteca.normal(it.titulo) == kt }) continue
                } else {
                    // la de antes era esta misma sin su artista (cortada por abajo en la captura anterior): se cambia
                    val i = pistas.indexOfLast { it.artista.isBlank() && Biblioteca.normal(it.titulo) == kt }
                    if (i >= 0) { pistas[i] = Spotify.Pista(titulo, artista); vistas += k; continue }
                }
                vistas += k
                soloTitulo += kt
                pistas += Spotify.Pista(titulo, artista)
            }
        }
        return Leida(nombre, servicioDeTexto(capturas.flatMap { it.lineas }.joinToString("\n") { it.texto }), pistas)
    }

    /** De qué app son las capturas, por lo que pone en ellas (si lo pone). */
    private fun servicioDeTexto(todo: String): Servicio? {
        val t = todo.lowercase()
        return when {
            "amazon music" in t || "amazon" in t && "prime" in t -> Servicio.AmazonMusic
            "apple music" in t -> Servicio.AppleMusic
            "youtube music" in t -> Servicio.YoutubeMusic
            "spotify" in t -> Servicio.Spotify
            "deezer" in t -> Servicio.Deezer
            "tidal" in t -> Servicio.Tidal
            "soundcloud" in t -> Servicio.SoundCloud
            else -> null
        }
    }

    /** Las filas de una captura (título y artista, o solo título) y el nombre de la lista si se ve arriba. */
    private fun filas(captura: Captura): Pair<List<Pair<String, String>>, String?> {
        // fuera la barra de arriba del móvil (la hora, la batería) y lo vacío
        var lineas = captura.lineas.filter { it.texto.isNotBlank() && (it.y >= 0.085f || captura.alto < 1f) }
        // abajo, la barra de la app (Inicio, Buscar, Biblioteca…) y, encima, lo que suena: fuera los dos
        val barra = lineas.filter { it.y > captura.alto - 0.42f && Biblioteca.normal(it.texto) in NAVEGACION }
        if (barra.size >= 2) {
            val tope = barra.minOf { it.y } - 0.26f
            lineas = lineas.filter { it.y < tope }
        }
        val utiles = lineas.filter { !esDeLaApp(it.texto) && !esNumero(it.texto) }
        if (utiles.isEmpty()) return emptyList<Pair<String, String>>() to null
        val altoTipico = utiles.map { it.alto }.sorted()[utiles.size / 2]

        // la columna de los títulos: donde empiezan más trozos (de los de tamaño normal; el nombre de la lista es grande)
        val normales = utiles.filter { it.alto <= altoTipico * 1.45f }
        val columna = normales.maxByOrNull { l -> normales.count { kotlin.math.abs(it.x - l.x) <= 0.02f } }?.x
            ?: return emptyList<Pair<String, String>>() to null
        // en ella (el artista puede empezar un poco más a la derecha, tras la «E» de explícita)
        val enColumna = normales.filter { it.x >= columna - 0.02f && it.x <= columna + 0.08f }.sortedBy { it.y }

        val filas = ArrayList<Pair<String, String>>()
        var i = 0
        while (i < enColumna.size) {
            val a = enColumna[i]
            val b = enColumna.getOrNull(i + 1)
            // el artista va justo debajo y no es más grande (se mide con el alto típico: «Beso» sin tildes ni colas
            // mide menos que «ROSALÍA, Rauw»)
            val ref = maxOf(a.alto, altoTipico)
            val pegada = b != null && b.y - (a.y + a.alto) < ref * 0.95f && b.alto <= ref * 1.3f && b.x >= a.x - 0.015f
            if (pegada) {
                filas += a.texto to b!!.texto
                i += 2
            } else {
                filas += a.texto to ""
                i += 1
            }
        }
        // el nombre de la lista: el texto más grande de la mitad de arriba (si es bastante más grande que las filas)
        val cabecera = utiles.filter { it.y < captura.alto * 0.6f && it.alto > altoTipico * 1.4f && it.texto.trim().length >= 2 }
            .maxByOrNull { it.alto }?.texto?.trim()
        return filas to cabecera
    }

    private fun limpiarTitulo(t: String): String = t.trim()
        .replace(Regex("""\s+\d{1,2}:\d{2}(:\d{2})?$"""), "")   // «Canción 3:45»
        .replace(Regex("""^\d{1,3}[.)]\s+"""), "")             // «12. Canción»
        .replace(Regex("""\s+[⋮…]+$|\s+\.{3}$"""), "")
        .replace(Regex("""^(E|🅴)\s+(?=\S)"""), "")
        .trim()

    private fun limpiarArtista(a: String): String {
        if (a.isBlank()) return ""
        var t = a.trim()
            .replace(Regex("""^(\[E]|E|🅴|Explicit|Expl[ií]cit[oa]?)\s+""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""\s+\d{1,2}:\d{2}(:\d{2})?$"""), "")
        val partes = t.split(" • ", " · ", " ● ", "•", "·").map { it.trim() }.filter { it.isNotBlank() }
        t = partes.firstOrNull { p ->
            val n = Biblioteca.normal(p)
            n !in setOf("cancion", "song", "video", "episodio", "episode", "single", "sencillo", "ep", "album") &&
                !esNumero(p) && !Regex("""^\d+([.,]\d+)?\s*(k|m|mil|mill?\.?)?\s*(reproducciones|plays|views|visualizaciones|escuchas)$""", RegexOption.IGNORE_CASE).matches(p)
        } ?: ""
        return t.trim()
    }

    /** «3:45», «12», «1.234», «45 %» … (números sueltos: duraciones, la posición en la lista, la batería). */
    private fun esNumero(t: String) = Regex("""^[\d\s:.,%#+-]+$""").matches(t.trim())

    /** Lo que pone la app y no es una canción: botones, la barra, «50 canciones · 3 h»… */
    private fun esDeLaApp(t: String): Boolean {
        val n = Biblioteca.normal(t)
        if (n.length < 2 || n in DE_LA_APP || n in NAVEGACION) return true
        if (Regex("""^\d+\s*(canciones|cancion|songs|song|temas|pistas|tracks|videos|elementos|items)\b""").containsMatchIn(n)) return true
        if (Regex("""^(\d+\s*(h|hr|hrs|horas?|min|minutos?|mins?|s|seg)\s*)+$""").matches(n)) return true
        return Regex("""^(creada por|created by|hecha para|made for|actualizada el|updated on|playlist ·|lista ·|album ·|ep ·|single ·)""").containsMatchIn(n) && n.length < 60
    }

    /** La barra de abajo de las apps de música (ya normalizado: minúsculas y sin tildes). */
    private val NAVEGACION = setOf(
        "inicio", "home", "buscar", "search", "biblioteca", "tu biblioteca", "library", "your library", "explorar", "explore",
        "find", "encontrar", "podcasts", "premium", "musica", "music", "samples", "muestras", "crear", "create", "radio",
        "novedades", "new", "para ti", "for you", "escuchar ahora", "listen now", "mi musica", "my music",
    )

    private val DE_LA_APP = setOf(
        "aleatorio", "reproduccion aleatoria", "orden aleatorio", "shuffle", "shuffle play", "reproducir",
        "descargar", "download", "descargada", "descargado", "downloaded", "compartir", "share", "anadir", "agregar", "add",
        "anadir canciones", "add songs", "seguir", "follow", "siguiendo", "following", "ordenar", "sort", "filtrar", "filter",
        "editar", "edit", "buscar en la lista", "find in playlist", "buscar en lista", "ver todo", "see all", "mostrar todo",
        "show all", "canciones", "songs", "lista", "playlist", "lista de reproduccion", "listas", "playlists",
        "album", "albumes", "albums", "ep", "single", "sencillo", "recomendadas", "recommended", "canciones recomendadas",
        "recommended songs", "actualizar", "refresh", "videos", "letras", "lyrics", "queue", "a continuacion", "up next",
        "amazon music", "amazon music unlimited", "prime", "hd", "ultra hd", "dolby atmos", "spatial audio", "audio espacial",
        "explicit", "explicito", "explicita", "spotify", "apple music", "youtube music", "deezer", "tidal", "soundcloud",
        "guardar", "me gusta", "liked songs", "canciones que te gustan", "favoritos", "favorites",
        "descargas", "downloads", "anadir a la biblioteca", "add to library", "en la biblioteca", "in library",
        "reproducir siguiente", "play next", "smart shuffle", "orden inteligente", "anadir a la lista",
        "add to playlist", "tu biblioteca", "your library", "recientes", "recents", "recently added", "anadidas recientemente",
        "titulo", "title", "artista", "artist", "duracion", "duration", "fecha en que se anadio", "date added", "reproducciones", "plays",
    )
}
