// Tus mezclas: listas que hace Apolus solo, con lo que te gusta, y que se renuevan cada cierto tiempo (Op.mezclasCada,
// en días). Las que no guardas se borran en cada renovación y salen otras con canciones nuevas; las que guardas se
// quedan para siempre (en Biblioteca › Listas).
//
// De dónde salen:
//  · «Tus ondas»: los géneros que marcas con «Me gusta» (trap argentino, city pop…). Para cada una, las listas de
//    YouTube Music de esa onda y lo más nuevo («trap argentino 2026»): sale una mezcla de 50 con Duki, Trueno, Lit
//    Killa, Milo J… (como mucho 3 de cada artista).
//  · Tus artistas: los de las canciones que marcas con «Me gusta» y los que más escuchas → «Mezcla de Duki» (lo suyo
//    y lo que suena con él).
//  · «Descubrimiento»: lo que sale de lo que más te gusta, pero solo lo que no tienes ni has escuchado nunca.
//
// Para que siempre cambie: lo que ya se te propuso en las últimas renovaciones casi no vuelve (salvo lo que te gustó),
// lo que escuchas mucho estos días tampoco, y cada renovación baraja un poco distinto.
//
// Cada mezcla dura unas dos horas, como las de Spotify (no un número fijo de canciones), y va por tus gustos (ver
// Gustos): lo que no pega ni contigo ni con la mezcla (lo que mete a veces la radio de YouTube) se queda fuera.
package com.nocheconfy.apolus.datos

import com.nocheconfy.apolus.plataforma.Contexto
import com.nocheconfy.apolus.red.Red
import com.nocheconfy.apolus.red.TipoRed
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Calendar
import kotlin.random.Random

object Mezclas {
    data class Mezcla(
        val id: String,
        /** onda | artista | descubrir */
        val tipo: String,
        val kicker: String,
        val titulo: String,
        /** «Duki, Trueno, Milo J y más» */
        val detalle: String,
        val canciones: List<Cancion>,
        val creada: Long,
        val guardada: Boolean = false,
        /** de qué sale (la onda o el artista), para saber qué hay que rehacer */
        val de: String = "",
        /** en una traída: «album» o «lista» si lo has dicho tú; vacío = se adivina ([esAlbum]) */
        val clase: String = "",
    ) {
        /**
         * Si una lista traída es en realidad un álbum, un EP o un sencillo (para que no cuente como lista): los álbumes
         * de Spotify o de YouTube Music, o una lista cuyas canciones son todas del mismo disco y que se llama como él.
         */
        val esAlbum: Boolean get() = when {
            tipo != "spotify" -> false
            clase.isNotEmpty() -> clase == "album"
            de.startsWith("spotify:album:") || de.startsWith("youtube:lista:OLAK5uy_") -> true
            else -> {
                val discos = canciones.map { Biblioteca.normal(it.album) }.distinct()
                val t = Biblioteca.normal(titulo)
                // todas del mismo disco y la lista se llama como él; o un sencillo: una canción y la lista se llama como ella
                (discos.size == 1 && discos[0].isNotBlank() && (t == discos[0] || t.startsWith(discos[0] + " "))) ||
                    (canciones.size == 1 && t == Biblioteca.normal(canciones[0].titulo))
            }
        }

        /** «Álbum», «EP» o «Sencillo», por cuántas canciones tiene (como los cuenta Spotify). */
        val claseAlbum: String get() = when {
            canciones.size <= 3 -> "Sencillo"
            canciones.size <= 6 -> "EP"
            else -> "Álbum"
        }
    }

    /** Un género que se puede marcar: su nombre y lo que se busca en YouTube Music. */
    data class Onda(val nombre: String, val busqueda: String = nombre.lowercase())

    val CATALOGO = listOf(
        Onda("Trap argentino"), Onda("Reguetón", "reggaeton"), Onda("Rap español"), Onda("Trap latino"), Onda("Drill"),
        Onda("Pop latino"), Onda("Corridos tumbados"), Onda("Cumbia"), Onda("Bachata"), Onda("Salsa"), Onda("Flamenco"),
        Onda("R&B", "r&b"), Onda("Hip hop", "hip hop"), Onda("Pop"), Onda("Indie"), Onda("Rock alternativo"),
        Onda("City pop", "city pop japan"), Onda("Funk brasileño", "funk brasileiro"), Onda("Afrobeats"), Onda("K-pop", "kpop"),
        Onda("Phonk"), Onda("Lo-fi", "lofi hip hop"), Onda("House", "house music"), Onda("Techno"), Onda("Electrónica", "electronic music"),
        Onda("Jazz"), Onda("Soul"), Onda("Clásica", "classical music"), Onda("Metal"), Onda("Punk"),
    )

    /** Lo que dura una mezcla: unas dos horas, como las de Spotify (y como mucho [MAXIMO] canciones). */
    const val DURACION = 120 * 60_000L
    private const val MAXIMO = 60
    /** lo que se cuenta de una que no dice lo que dura */
    private const val SIN_DURACION = 200_000L
    /** más larga que esto (una sesión, un disco entero subido de una vez): no entra en una mezcla */
    private const val LARGA = 11 * 60_000L

    private val _mezclas = MutableStateFlow<List<Mezcla>>(emptyList())
    val mezclas: StateFlow<List<Mezcla>> = _mezclas.asStateFlow()

    /** las ondas que te gustan (por su nombre; las tuyas propias también) */
    private val _ondas = MutableStateFlow<List<String>>(emptyList())
    val ondas: StateFlow<List<String>> = _ondas.asStateFlow()

    /** lo que se está haciendo ahora (para enseñar su sitio): los «de» de las mezclas en camino */
    private val _haciendo = MutableStateFlow<Set<String>>(emptySet())
    val haciendo: StateFlow<Set<String>> = _haciendo.asStateFlow()

    private val _renovada = MutableStateFlow(0L)
    val renovada: StateFlow<Long> = _renovada.asStateFlow()

    /** los vídeos propuestos en cada una de las últimas renovaciones (la más nueva, al final) */
    private val propuestas = ArrayDeque<Set<String>>()
    private var archivo: File? = null
    @Volatile private var esperando = false
    private val cerrojo = Mutex()
    private val ambito = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    /** Cada cuánto se renuevan (Op.mezclasCada días). */
    val cada: Long get() = (Op.mezclasCada.v.toLong().coerceIn(1, 30)) * 86_400_000L

    /** Cuándo toca la próxima renovación. */
    fun proxima(): Long = _renovada.value + cada

    /** Si ya se han leído las guardadas (hasta entonces parece que no tienes ninguna). */
    @Volatile var leida = false
        private set

    fun cargar(ctx: Contexto) {
        if (archivo != null) return
        // las canciones de tu música se guardan por su número: hasta que no está leída tu biblioteca no se encuentran
        // (y una lista de Spotify hecha con tu música se perdería al guardar). Se lee en cuanto esté.
        if (!Biblioteca.cargada.value) {
            if (!esperando) { esperando = true; ambito.launch { Biblioteca.cargada.first { it }; cargar(ctx) } }
            return
        }
        val f = File(ctx.filesDir, "mezclas.json")
        archivo = f
        if (!f.exists()) { leida = true; unirOndas(Gustos.declarados.value.ondas); return }
        runCatching {
            val j = JSONObject(f.readText())
            _renovada.value = j.optLong("renovada")
            j.optJSONArray("ondas")?.let { a -> _ondas.value = (0 until a.length()).map { a.getString(it) } }
            j.optJSONArray("propuestas")?.let { a ->
                for (i in 0 until a.length()) a.getJSONArray(i).let { r -> propuestas += (0 until r.length()).map { r.getString(it) }.toSet() }
            }
            val ms = j.getJSONArray("mezclas")
            _mezclas.value = (0 until ms.length()).mapNotNull { i ->
                val o = ms.getJSONObject(i)
                val cs = o.getJSONArray("c")
                val canciones = (0 until cs.length()).mapNotNull { k -> cs.getJSONObject(k).let { x -> if (x.has("l")) Biblioteca.cancion(x.getLong("l")) else EnRed.leer(x) } }
                // (una lista hecha por ti se queda aunque le quites todas: es tuya)
                if (canciones.isEmpty() && !o.optString("de").startsWith(PROPIA)) null
                else Mezcla(o.getString("id"), o.getString("tipo"), o.getString("k"), o.getString("t"), o.optString("d"), canciones,
                    o.optLong("creada"), o.optBoolean("g"), o.optString("de"), o.optString("cl"))
            }
            for (m in _mezclas.value) EnRed.recordar(m.canciones)
        }
        leida = true
        // tus ondas van con tus gustos (y con tu cuenta): las de antes se apuntan y las de tu cuenta se marcan
        Gustos.ondasDeAntes(_ondas.value)
        unirOndas(Gustos.declarados.value.ondas)
    }

    /** Marca las ondas de [l] que falten (las de tu cuenta); sus mezclas se hacen en la próxima renovación. */
    fun unirOndas(l: List<String>) {
        val faltan = l.filter { o -> _ondas.value.none { it.equals(o, true) } }
        if (faltan.isEmpty()) return
        _ondas.value = _ondas.value + faltan
        guardar()
    }

    /** Lee lo guardado y, por detrás, renueva si toca (sigue aunque cierres la pantalla). */
    fun pedir(ctx: Contexto, forzar: Boolean = false) {
        ambito.launch {
            Biblioteca.cargada.first { it }
            cargar(ctx)
            renovar(forzar)
        }
    }

    fun mezcla(id: String): Mezcla? = _mezclas.value.firstOrNull { it.id == id }

    /** Marca (o desmarca) una onda; si es nueva, su mezcla se hace ya. */
    fun gustarOnda(nombre: String, si: Boolean) {
        val n = nombre.trim().ifBlank { return }.let { e -> CATALOGO.firstOrNull { it.nombre.equals(e, true) }?.nombre ?: e.replaceFirstChar { it.uppercase() } }
        _ondas.value = if (si) (_ondas.value.filter { !it.equals(n, true) } + n) else _ondas.value.filter { !it.equals(n, true) }
        if (!si) _mezclas.value = _mezclas.value.filter { it.guardada || !(it.tipo == "onda" && it.de.equals(n, true)) }
        guardar()
        Gustos.onda(n, si)
        if (si && Red.disponible) ambito.launch { cerrojo.withLock { hacerUna("onda", n) } }
    }

    /** Guardar una mezcla: ya no se borra al renovar (sale en tu Biblioteca para siempre). */
    fun guardarMezcla(id: String, si: Boolean) {
        // las de Spotify no se renuevan: o están guardadas o se quitan
        if (!si && mezcla(id)?.tipo == "spotify") return quitar(id)
        _mezclas.value = _mezclas.value.map { if (it.id == id) it.copy(guardada = si) else it }
        guardar()
    }

    /** Una traída cuenta como álbum («album») o como lista («lista»): lo eliges tú en su página. */
    fun ponerClase(id: String, clase: String) {
        _mezclas.value = _mezclas.value.map { if (it.id == id) it.copy(clase = clase) else it }
        guardar()
    }

    fun quitar(id: String) {
        _mezclas.value = _mezclas.value.filter { it.id != id }
        guardar()
    }

    /**
     * Una lista que no hace Apolus (la que traes de Spotify, tipo «spotify»): se guarda para siempre en tu Biblioteca.
     * Si ya había una de lo mismo ([Mezcla.de]), la cambia por esta.
     */
    suspend fun anadir(ctx: Contexto, m: Mezcla) {
        Biblioteca.cargada.first { it }
        cargar(ctx)
        EnRed.recordar(m.canciones)
        // (si ya la tenías y dijiste si era un álbum o una lista, se queda como dijiste)
        val antes = _mezclas.value.firstOrNull { it.tipo == m.tipo && it.de == m.de }
        _mezclas.value = _mezclas.value.filter { !(it.tipo == m.tipo && it.de == m.de) } + m.copy(guardada = true, clase = antes?.clase ?: m.clase)
        guardar()
    }

    // ---------------------------------------------------------------- tus listas (el menú de una canción)

    /** El «de» de las listas que haces tú desde el menú de una canción («Añadir a una lista › Nueva lista»). */
    const val PROPIA = "propia:"

    /**
     * Tus listas, a las que se pueden añadir canciones: las que traes (de Spotify, YouTube Music, capturas…) y las que
     * haces tú; no los álbumes ni las mezclas que hace Apolus. La última que has tocado, primero.
     */
    fun listasTuyas(): List<Mezcla> = _mezclas.value.filter { it.tipo == "spotify" && !it.esAlbum }.sortedByDescending { it.creada }

    /** Si [id] es una lista tuya que se puede cambiar (traída o hecha por ti, también un álbum traído). */
    fun esEditable(id: String?): Boolean = id != null && mezcla(id)?.tipo == "spotify"

    /** Añade [c] al final de la lista [id]. false si ya estaba (o si aún no se han leído tus listas). */
    fun anadirCancion(id: String, c: Cancion): Boolean {
        if (!leida) return false
        val m = mezcla(id) ?: return false
        if (m.canciones.any { it.id == c.id }) return false
        EnRed.recordar(listOf(c))
        // sube arriba en «Añadir a una lista» (la última que has tocado, primero)
        _mezclas.value = _mezclas.value.map { if (it.id == id) it.copy(canciones = it.canciones + c, creada = System.currentTimeMillis()) else it }
        guardar()
        return true
    }

    /** Quita la canción [cancion] de la lista [id]. */
    fun quitarCancion(id: String, cancion: Long) {
        _mezclas.value = _mezclas.value.map { m -> if (m.id == id) m.copy(canciones = m.canciones.filter { it.id != cancion }) else m }
        guardar()
    }

    /** Una lista nueva, tuya, con [canciones] (se guarda para siempre en tu Biblioteca, como las que traes). */
    fun crearLista(titulo: String, canciones: List<Cancion>): Mezcla? {
        if (!leida) return null
        val ahora = System.currentTimeMillis()
        val id = "propia-" + ahora.toString(36)
        val m = Mezcla(id, "spotify", "Creada por ti", titulo.trim().ifBlank { nombreNuevo() }, "", canciones, ahora,
            guardada = true, de = PROPIA + id, clase = "lista")
        EnRed.recordar(canciones)
        _mezclas.value = _mezclas.value + m
        guardar()
        return m
    }

    /** «Mi lista n.º 3»: el primer número que no tengas ya. */
    fun nombreNuevo(): String {
        val usados = _mezclas.value.map { it.titulo }.toSet()
        return (1..999).map { "Mi lista n.º $it" }.first { it !in usados }
    }

    /** «Duki, Trueno, Milo J y más»: los artistas que más salen. */
    fun detalle(l: List<Cancion>): String = detalleDe(l)

    /**
     * Si toca (o [forzar]): borra las que no guardaste y hace las de esta vez. Cada mezcla sale en cuanto está; si
     * no hay internet, se quedan las de antes.
     */
    suspend fun renovar(forzar: Boolean = false) = cerrojo.withLock {
        if (!Red.disponible || Demo.si) return@withLock
        val vivas = _mezclas.value.filter { !it.guardada }
        val toca = forzar || vivas.isEmpty() || System.currentTimeMillis() >= proxima()
        if (!toca) {
            // lo que falte (una onda nueva sin su mezcla) se hace igual
            for (o in _ondas.value) if (_mezclas.value.none { !it.guardada && it.tipo == "onda" && it.de.equals(o, true) }) hacerUna("onda", o)
            return@withLock
        }
        // la escena de tus artistas (lo que no se sepa o sea de hace más de un mes)
        runCatching { Gustos.completarVecinos() }
        val plan = planDeHoy()
        if (plan.isEmpty()) return@withLock
        _haciendo.value = plan.map { it.second }.toSet()
        // lo de la vez anterior se aparta para no repetirlo
        val antes = vivas.flatMap { m -> m.canciones.mapNotNull { it.red } }.toSet()
        if (antes.isNotEmpty()) { propuestas += antes; while (propuestas.size > 4) propuestas.removeFirst() }
        val nuevas = mutableListOf<Mezcla>()
        for ((tipo, de) in plan) {
            val m = runCatching { hacer(tipo, de) }.getOrNull()
            if (m != null) {
                nuevas += m
                // en cuanto sale, sustituye a la vieja del mismo tipo
                _mezclas.value = _mezclas.value.filter { it.guardada || !(it.tipo == m.tipo && it.de == m.de) } + m
            }
            _haciendo.value = _haciendo.value - de
        }
        _haciendo.value = emptySet()
        if (nuevas.isNotEmpty()) {
            // las que no se rehicieron esta vez (sin internet a medias) se quedan; las demás viejas ya se fueron
            _renovada.value = System.currentTimeMillis()
            _mezclas.value = ordenar(_mezclas.value)
            guardar()
        }
    }

    private suspend fun hacerUna(tipo: String, de: String) {
        _haciendo.value = _haciendo.value + de
        val m = runCatching { hacer(tipo, de) }.getOrNull()
        if (m != null) {
            _mezclas.value = ordenar(_mezclas.value.filter { it.guardada || !(it.tipo == m.tipo && it.de == m.de) } + m)
            guardar()
        }
        _haciendo.value = _haciendo.value - de
    }

    private fun ordenar(l: List<Mezcla>): List<Mezcla> {
        val orden = listOf("descubrir", "onda", "artista")
        return l.sortedWith(compareBy<Mezcla> { it.guardada }.thenBy { orden.indexOf(it.tipo) }.thenByDescending { it.creada })
    }

    /** Qué mezclas tocan: tus ondas (6 como mucho), tus 4 artistas y el descubrimiento. */
    private fun planDeHoy(): List<Pair<String, String>> = buildList {
        for (o in _ondas.value.takeLast(6)) add("onda" to o)
        for (a in artistasTuyos().take(4)) add("artista" to a)
        if (semillas(4).isNotEmpty() || Gustos.declarados.value.canciones.isNotEmpty()) add("descubrir" to "descubrir")
    }

    /** Para las pruebas del PC (--prueba-gustos): hace una sin guardarla ni tocar las tuyas. */
    suspend fun probar(tipo: String, de: String): Mezcla? = hacer(tipo, de)

    private suspend fun hacer(tipo: String, de: String): Mezcla? = when (tipo) {
        "onda" -> deOnda(de)
        "artista" -> deArtista(de)
        else -> descubrimiento()
    }

    // ── lo que te gusta ──

    /** Tus artistas, de más a menos (ver Gustos: lo escuchado, tus «Me gusta», los corazones y lo de tu Wrapped). */
    private fun artistasTuyos(): List<String> =
        Gustos.ranking().map { it.first }.filter { it.isNotBlank() && !it.equals("Artista desconocido", true) }

    /** Las canciones que más te gustan, de artistas distintos: tus «Me gusta» primero, luego lo más escuchado. */
    private fun semillas(n: Int): List<Cancion> {
        val favs = Favoritas.datos.value.mapNotNull { Biblioteca.cancion(it) }.shuffled(Random(ronda()))
        val oidas = Escuchas.datos.value.entries.sortedByDescending { it.value.veces * 3 + it.value.ms / 60_000 }.mapNotNull { Biblioteca.cancion(it.key) }
        val r = mutableListOf<Cancion>()
        for (c in favs + oidas) {
            if (r.none { it.artistaPrincipal == c.artistaPrincipal }) r += c
            if (r.size == n) break
        }
        return r
    }

    /** Un número distinto en cada renovación (para barajar distinto cada vez, pero igual dentro de la misma). */
    private fun ronda(): Long = System.currentTimeMillis() / cada

    // ── cómo se hace cada una ──

    private suspend fun deOnda(nombre: String): Mezcla? {
        val q = CATALOGO.firstOrNull { it.nombre.equals(nombre, true) }?.busqueda ?: nombre.lowercase()
        val año = Calendar.getInstance().get(Calendar.YEAR)
        val bolsa = Bolsa()
        // las listas de YouTube Music de esa onda: lo de arriba de cada una pesa más
        val listas = runCatching { Red.buscarListas(q) }.getOrDefault(emptyList()).take(3)
        listas.forEachIndexed { k, l ->
            runCatching { Red.lista(l.url, 100) }.getOrDefault(emptyList()).forEachIndexed { i, c -> bolsa.sumar(c, (1.0 - k * 0.15) / (1 + i / 30.0)) }
        }
        // lo más nuevo de la onda
        runCatching { Red.buscar("$q $año", TipoRed.Canciones).canciones }.getOrDefault(emptyList())
            .forEachIndexed { i, c -> bolsa.sumar(c, 1.1 / (1 + i / 10.0)) }
        // una onda es un género: tus gustos pesan, pero menos (si no, una de jazz saldría solo con tus raperos)
        val canciones = bolsa.elegir(porArtista = 3, gusto = 0.5)
        if (canciones.size < 10) return null
        return Mezcla("onda:$nombre#${System.currentTimeMillis()}", "onda", "Tu mezcla de", nombre, detalleDe(canciones), canciones,
            System.currentTimeMillis(), de = nombre)
    }

    private suspend fun deArtista(artista: String): Mezcla? {
        val bolsa = Bolsa()
        val suyas = runCatching { Red.buscar(artista, TipoRed.Canciones).canciones }.getOrDefault(emptyList())
            .filter { Biblioteca.normal(it.artista).contains(Biblioteca.normal(artista)) }
        suyas.forEachIndexed { i, c -> bolsa.sumar(c, 0.9 / (1 + i / 8.0)) }
        // lo que suena con él: la mezcla de su canción que más te gusta (o de la primera suya)
        val semilla = (Favoritas.datos.value.mapNotNull { Biblioteca.cancion(it) } + Escuchas.datos.value.keys.mapNotNull { Biblioteca.cancion(it) })
            .firstOrNull { it.artistaPrincipal == artista }
        val video = semilla?.red ?: semilla?.let { Red.cancionPara(it.titulo, it.artista)?.red } ?: suyas.firstOrNull()?.red
        if (video != null) runCatching { Red.mezcla(video) }.getOrDefault(emptyList()).forEachIndexed { i, c -> bolsa.sumar(c, 1.0 / (1 + i / 20.0)) }
        // y lo que sale de otra suya (más variedad)
        suyas.drop(1).firstOrNull { it.red != video }?.red?.let { v2 ->
            runCatching { Red.mezcla(v2) }.getOrDefault(emptyList()).forEachIndexed { i, c -> bolsa.sumar(c, 0.8 / (1 + i / 20.0)) }
        }
        // y lo de su escena que más te gusta: la radio de una canción de dos de sus vecinos
        val vecinos = Gustos.vecinosDe(artista).take(10).sortedByDescending { (n, f) -> f * (0.4 + Gustos.afinidad(n)) }.take(2)
        for ((v, f) in vecinos) {
            val c = runCatching { Red.buscar(v, TipoRed.Canciones).canciones }.getOrDefault(emptyList())
                .firstOrNull { Biblioteca.normal(it.artista).contains(Biblioteca.normal(v)) } ?: continue
            bolsa.sumar(c, 0.5 * f)
            c.red?.let { vid -> runCatching { Red.mezcla(vid) }.getOrDefault(emptyList()).forEachIndexed { i, s -> bolsa.sumar(s, 0.55 * f / (1 + i / 20.0)) } }
        }
        val canciones = bolsa.elegir(contexto = listOf(artista), porArtista = 4, delQueSale = artista to 12)
        if (canciones.size < 10) return null
        return Mezcla("artista:$artista#${System.currentTimeMillis()}", "artista", "Mezcla de", artista, detalleDe(canciones, primero = artista), canciones,
            System.currentTimeMillis(), de = artista)
    }

    private suspend fun descubrimiento(): Mezcla? {
        val bolsa = Bolsa(soloNuevo = true)
        val semillas = semillas(5)
        // las radios de lo que más te gusta (y de dos canciones de tu Wrapped)
        val deTuCuenta = Gustos.declarados.value.canciones.filter { it.artista.isNotBlank() }.shuffled(Random(ronda())).take(2)
        val videos = semillas.mapNotNull { s -> s.red ?: runCatching { Red.cancionPara(s.titulo, s.artista)?.red }.getOrNull() } +
            deTuCuenta.mapNotNull { runCatching { Red.cancionPara(it.titulo, it.artista)?.red }.getOrNull() }
        for (video in videos.distinct()) {
            runCatching { Red.mezcla(video) }.getOrDefault(emptyList()).forEachIndexed { i, c -> bolsa.sumar(c, 1.0 / (1 + i / 15.0)) }
        }
        // artistas de tu escena que aún no escuchas: lo más conocido suyo
        val oidos = Gustos.pesos().keys
        val nuevos = Gustos.ranking().take(8).flatMap { (a, p) -> Gustos.vecinosDe(a).take(6).map { (v, f) -> v to f * p } }
            .filter { Biblioteca.normal(it.first) !in oidos }
            .groupBy { Biblioteca.normal(it.first) }.map { (_, l) -> l.maxBy { it.second } }
            .sortedByDescending { it.second }.take(4)
        for ((v, f) in nuevos) {
            runCatching { Red.buscar(v, TipoRed.Canciones).canciones }.getOrDefault(emptyList())
                .filter { Biblioteca.normal(it.artista).contains(Biblioteca.normal(v)) }.take(4)
                .forEachIndexed { i, c -> bolsa.sumar(c, 0.8 * f / (1 + i)) }
        }
        val contexto = semillas.map { it.artistaPrincipal } + artistasTuyos().take(6)
        val canciones = bolsa.elegir(contexto = contexto, porArtista = 2)
        if (canciones.size < 8) return null
        return Mezcla("descubrir#${System.currentTimeMillis()}", "descubrir", "Para ti, cada ${cadaTexto()}", "Descubrimiento",
            detalleDe(canciones), canciones, System.currentTimeMillis(), de = "descubrir")
    }

    fun cadaTexto(): String = when (Op.mezclasCada.v.toInt()) { 1 -> "día"; 7 -> "semana"; else -> "${Op.mezclasCada.v.toInt()} días" }

    private fun detalleDe(l: List<Cancion>, primero: String? = null): String {
        val artistas = (listOfNotNull(primero) + l.groupingBy { it.artistaPrincipal }.eachCount().entries.sortedByDescending { it.value }.map { it.key })
            .distinctBy { Biblioteca.normal(it) }.take(3)
        return artistas.joinToString(", ") + " y más"
    }

    /**
     * Donde se juntan las candidatas con sus puntos. Al elegir: lo ya propuesto hace poco casi no cuenta (salvo si te
     * gustó), lo que escuchas mucho estos días cuenta menos, y un poco de azar distinto en cada renovación.
     */
    private class Bolsa(val soloNuevo: Boolean = false) {
        private val puntos = LinkedHashMap<String, Pair<Cancion, Double>>()

        fun sumar(c: Cancion, p: Double) {
            val clave = Biblioteca.normal(c.titulo) + "|" + Biblioteca.normal(c.artistaPrincipal)
            val antes = puntos[clave]
            puntos[clave] = (antes?.first ?: c) to ((antes?.second ?: 0.0) + p)
        }

        /**
         * Las mejores hasta llenar [duracion] (como mucho [maximo]): [porArtista] de cada artista (del de una «Mezcla de»,
         * [delQueSale]). Cada una vale sus puntos por lo que pega contigo y con [contexto] (los artistas de la mezcla);
         * [gusto]: cuánto cuenta eso (1: mucho; 0,5 en las ondas). Lo que no pega nada se queda fuera si con lo demás ya
         * se llena. Si no llega, se deja alguna más por artista.
         */
        fun elegir(
            contexto: Collection<String> = emptyList(), porArtista: Int, delQueSale: Pair<String, Int>? = null,
            gusto: Double = 1.0, duracion: Long = DURACION, maximo: Int = MAXIMO,
        ): List<Cancion> {
            val favs = Favoritas.datos.value
            val viejas = propuestas.flatten().toSet()
            val ahora = System.currentTimeMillis()
            val escuchas = Escuchas.datos.value
            val enTuBiblioteca = Biblioteca.canciones.value.map { Biblioteca.normal(it.titulo) + "|" + Biblioteca.normal(it.artistaPrincipal) }.toSet()
            val azar = Random(ronda() xor puntos.size.toLong())
            // con quién ha hecho canciones cada uno («Trueno y Milo J»): también cuenta para la escena
            Gustos.aprender(puntos.values.map { it.first })
            val notas = puntos.entries.mapNotNull { (clave, v) ->
                val (c, p) = v
                if (c.duracion > LARGA) return@mapNotNull null
                val gusta = c.id in favs
                val oida = escuchas[c.id]
                if (soloNuevo && (gusta || oida != null || clave in enTuBiblioteca)) return@mapNotNull null
                val af = Gustos.afinidad(c.artista, contexto)
                var n = p * (1.0 + gusto * (1.4 * af - 0.6))
                if (c.red != null && c.red in viejas && !gusta) n *= 0.12
                if (oida != null && ahora - oida.ultima < 7 * 86_400_000L && oida.veces >= 3) n *= 0.5
                n *= 0.8 + azar.nextDouble() * 0.4
                Triple(c, n, af)
            }.sortedByDescending { it.second }
            val afines = notas.filter { it.third >= 0.05 }
            val usar = if (gusto >= 1.0 && afines.sumOf { dura(it.first) } >= duracion * 1.15) afines else notas
            val r = mutableListOf<Cancion>()
            val puestas = HashSet<Long>()
            var total = 0L
            for (pasada in 0..1) {
                val porQuien = HashMap<String, Int>()
                for (c in r) porQuien.merge(Biblioteca.normal(c.artistaPrincipal), 1, Int::plus)
                for ((c, _, _) in usar) {
                    if (total >= duracion || r.size >= maximo) break
                    if (c.id in puestas) continue
                    // «Milo J», «Milo j» y «MILO J» son el mismo
                    val a = Biblioteca.normal(c.artistaPrincipal)
                    val tope = (if (delQueSale != null && a == Biblioteca.normal(delQueSale.first)) delQueSale.second else porArtista) + pasada * 2
                    if ((porQuien[a] ?: 0) >= tope) continue
                    porQuien.merge(a, 1, Int::plus)
                    puestas += c.id
                    r += c
                    total += dura(c)
                }
                if (total >= duracion || r.size >= maximo) break
            }
            return separar(r, azar)
        }

        private fun dura(c: Cancion) = if (c.duracion > 0) c.duracion else SIN_DURACION

        /** Que no suenen dos del mismo artista seguidas (si se puede). */
        private fun separar(l: List<Cancion>, azar: Random): List<Cancion> {
            // un poco revuelta (lo mejor no siempre delante), sin dos del mismo seguidas
            val quedan = l.chunked(6).flatMap { it.shuffled(azar) }.toMutableList()
            val r = mutableListOf<Cancion>()
            while (quedan.isNotEmpty()) {
                val i = quedan.indexOfFirst { Biblioteca.normal(it.artistaPrincipal) != r.lastOrNull()?.let { u -> Biblioteca.normal(u.artistaPrincipal) } }
                r += quedan.removeAt(if (i >= 0) i else 0)
            }
            return r
        }
    }

    private fun guardar() {
        val f = archivo ?: return
        val j = JSONObject().put("renovada", _renovada.value)
            .put("ondas", JSONArray(_ondas.value))
            .put("propuestas", JSONArray().apply { for (p in propuestas) put(JSONArray(p.toList())) })
            .put("mezclas", JSONArray().apply {
                for (m in _mezclas.value) put(JSONObject().put("id", m.id).put("tipo", m.tipo).put("k", m.kicker).put("t", m.titulo).put("d", m.detalle)
                    .put("creada", m.creada).put("g", m.guardada).put("de", m.de).put("cl", m.clase)
                    .put("c", JSONArray().apply { for (c in m.canciones) put(if (c.red != null) EnRed.json(c) else JSONObject().put("l", c.id)) }))
            })
        ambito.launch {
            runCatching {
                val tmp = File(f.parentFile, "mezclas.json.tmp")
                tmp.writeText(j.toString())
                reemplazar(tmp, f)
            }
        }
    }
}
