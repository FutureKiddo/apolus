// Lo que traes de Spotify, gratis y sin cuenta de desarrollador:
//  · Una lista o un álbum por su enlace: se lee la página pública que da Spotify para ponerlos en otras webs (hasta
//    100 canciones; solo en la versión personal, ver Red.listaSpotify).
//  · Tus datos de Spotify (Privacidad › «Descargar tus datos»): el .zip trae lo que has escuchado (el historial
//    ampliado, desde que tienes la cuenta, o el del último año), tus listas y tus «Me gusta». Se lee aquí: no sale nada.
//
// Lo escuchado se suma a tus escuchas como si Spotify fuera otro aparato (Olimpo, «Tú», tus mezclas…; llega también a
// tus otros aparatos), sin sumar su tiempo al de Apolus (Op.spotifyCuenta lo apaga). Y con todo eso se hacen listas:
// lo más tuyo de siempre, tu año, lo que tenías olvidado, tus listas de allí…
//
// Cada canción se busca primero en tu música y, en la versión personal, en YouTube Music. Lo ya buscado se recuerda
// (filesDir/spotify.json, con todo lo demás).
package com.nocheconfy.apolus.datos

import com.nocheconfy.apolus.plataforma.Contexto
import com.nocheconfy.apolus.red.Red
import com.nocheconfy.apolus.red.TipoRed
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.File
import java.io.InputStream
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.concurrent.atomic.AtomicInteger
import java.util.zip.ZipInputStream
import kotlin.math.abs

object Spotify {
    /** Una canción de Spotify: lo justo para encontrarla aquí. [ms]: lo que dura (si se sabe). */
    data class Pista(val titulo: String, val artista: String, val album: String = "", val ms: Long = 0, val uri: String? = null) {
        /** la misma canción aunque llegue de sitios distintos (ver Biblioteca.mismaCancion) */
        val clave: String get() = Biblioteca.mismaCancion(titulo, artista)
    }

    /** Una lista de Spotify (de un enlace o de tus datos). [cortada]: Spotify solo enseñó las 100 primeras. */
    data class Lista(val nombre: String, val autor: String, val pistas: List<Pista>, val uri: String, val cortada: Boolean = false,
                     /** su carátula en Spotify (la propia, si la tiene) */
                     val portada: String? = null)

    /** Lo escuchado de una canción, todo sumado ([porAnio]: las veces de cada año). Una «vez» = 30 s o más, como Spotify. */
    class Oida(val pista: Pista) {
        var veces = 0
        var ms = 0L
        var primera = Long.MAX_VALUE
        var ultima = 0L
        var saltadas = 0
        val porAnio = HashMap<Int, Int>()

        fun copia() = Oida(pista).also { o ->
            o.veces = veces; o.ms = ms; o.primera = primera; o.ultima = ultima; o.saltadas = saltadas; o.porAnio.putAll(porAnio)
        }
    }

    /** Tu historial de Spotify, ya sumado. [fuente]: «ampliado» (desde siempre) o «anual» (el último año). [anios]: año → [ms, veces]. */
    class Historial(val fuente: String, val desde: Long, val hasta: Long, val pistas: List<Oida>, val anios: Map<Int, LongArray>, val importado: Long) {
        val totalMs: Long = anios.values.sumOf { it[0] }
        val veces: Long = anios.values.sumOf { it[1] }
        val distintas: Int = pistas.count { it.veces > 0 }

        /** Tus artistas: nombre → (minutos en ms, veces), de más a menos. */
        val artistas: List<Triple<String, Long, Int>> by lazy {
            val m = HashMap<String, Pair<String, LongArray>>()
            for (o in pistas) {
                val nombre = Biblioteca.principal(o.pista.artista)
                if (nombre.isBlank()) continue
                val k = Biblioteca.normal(nombre)
                val a = m.getOrPut(k) { nombre to LongArray(2) }.second
                a[0] += o.ms; a[1] += o.veces.toLong()
            }
            m.values.map { (n, a) -> Triple(n, a[0], a[1].toInt()) }.filter { it.second > 0 }.sortedByDescending { it.second }
        }

        fun top(n: Int): List<Oida> = pistas.filter { it.veces > 0 }
            .sortedWith(compareByDescending<Oida> { it.veces }.thenByDescending { it.ms }).take(n)

        fun delAnio(anio: Int, n: Int): List<Oida> = pistas.filter { (it.porAnio[anio] ?: 0) > 0 }
            .sortedWith(compareByDescending<Oida> { it.porAnio[anio] ?: 0 }.thenByDescending { it.ms }).take(n)

        /** Lo que ponías mucho (5 veces o más) y llevas medio año sin escuchar en Spotify. */
        fun olvidadas(n: Int): List<Oida> {
            val limite = System.currentTimeMillis() - 182L * 86_400_000L
            return pistas.filter { it.veces >= 5 && it.ultima < limite }.sortedByDescending { it.veces }.take(n)
        }

        /** Los años con algo, del más nuevo al más viejo. */
        val listaAnios: List<Int> get() = anios.filter { it.value[1] > 0 }.keys.sortedDescending()
    }

    /** Lo que se está haciendo ahora (para enseñarlo): «Leyendo tus datos…», «Buscando «X»» (34 de 100). */
    data class Tarea(val que: String, val hechas: Int = 0, val total: Int = 0)

    /**
     * Una lista que se trae por su enlace, para la página «Importar»: en qué va, cómo se llama, su carátula, cuántas
     * lleva buscadas de [total] y las que se han encontrado ([halladas], en el orden en que se encuentran: son las que
     * se ven entrar en la lista). Al acabar, [mezcla] (la lista ya guardada) y [mensaje] (lo que ha pasado).
     */
    data class Importacion(
        val enlace: String, val fase: Fase, val nombre: String = "", val autor: String = "", val portada: String? = null,
        val total: Int = 0, val hechas: Int = 0, val halladas: List<Cancion> = emptyList(),
        val mezcla: Mezclas.Mezcla? = null, val mensaje: String = "",
        /** cuándo empezó (cada importación es otra aunque sea el mismo enlace) */
        val desde: Long = System.nanoTime(),
        /** de dónde viene (Spotify, YouTube Music… o tus capturas) */
        val servicio: Traer.Servicio = Traer.Servicio.Spotify,
    ) {
        /** viene de capturas (no hay enlace que enseñar) */
        val deCapturas: Boolean get() = enlace.startsWith("capturas:")

        enum class Fase { Leyendo, Buscando, Hecha, Fallo }

        val enMarcha: Boolean get() = fase == Fase.Leyendo || fase == Fase.Buscando
    }

    private val _historial = MutableStateFlow<Historial?>(null)
    val historial: StateFlow<Historial?> = _historial.asStateFlow()
    private val _listas = MutableStateFlow<List<Lista>>(emptyList())
    /** tus listas de Spotify (de tus datos) */
    val listas: StateFlow<List<Lista>> = _listas.asStateFlow()
    private val _megusta = MutableStateFlow<List<Pista>>(emptyList())
    /** tus «Me gusta» de Spotify (de tus datos) */
    val megusta: StateFlow<List<Pista>> = _megusta.asStateFlow()
    private val _tarea = MutableStateFlow<Tarea?>(null)
    val tarea: StateFlow<Tarea?> = _tarea.asStateFlow()
    private val _importacion = MutableStateFlow<Importacion?>(null)
    /** la última lista traída por su enlace (o la que se está trayendo), para «Importar» */
    val importacion: StateFlow<Importacion?> = _importacion.asStateFlow()
    private val _cargado = MutableStateFlow(false)
    val cargado: StateFlow<Boolean> = _cargado.asStateFlow()

    /** clave de la canción → la de YouTube Music que se encontró (para no buscarla otra vez) */
    private val resueltas = HashMap<String, Cancion>()
    /** las que no están en YouTube Music (solo mientras la app está abierta) */
    private val noEstan = HashSet<String>()

    private var archivo: File? = null
    private val cerrojo = Mutex()
    private val ambito = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    /** cuántas canciones de una lista se buscan como mucho (las de tus datos pueden ser miles) */
    const val MAXIMO_LISTA = 200

    /** cuántas de tus más escuchadas se buscan en YouTube Music al importar (para que salgan en Olimpo y «Tú») */
    private const val BUSCAR_AL_IMPORTAR = 100

    /** cuántas canciones de tu historial pasan a tus escuchas (y a tus otros aparatos): las que más has puesto */
    private const val A_ESCUCHAS = 1000

    // ------------------------------------------------------------ leer y guardar

    suspend fun cargar(ctx: Contexto) = withContext(Dispatchers.IO) {
        synchronized(this@Spotify) {
            if (archivo != null) return@withContext
            archivo = File(ctx.filesDir, "spotify.json")
        }
        val f = archivo!!
        if (f.exists()) runCatching { leer(JSONObject(f.readText())) }.onFailure { System.err.println("Spotify: $it") }
        _cargado.value = true
    }

    private fun leer(j: JSONObject) {
        j.optJSONObject("historial")?.let { h ->
            val anios = HashMap<Int, LongArray>()
            h.optJSONObject("anios")?.let { a -> for (k in a.keys()) a.optJSONArray(k)?.let { v -> k.toIntOrNull()?.let { anios[it] = longArrayOf(v.optLong(0), v.optLong(1)) } } }
            val ps = h.optJSONArray("pistas") ?: JSONArray()
            val pistas = (0 until ps.length()).mapNotNull { i ->
                val o = ps.optJSONObject(i) ?: return@mapNotNull null
                Oida(Pista(o.optString("t"), o.optString("a"), o.optString("al"), 0, o.texto("u"))).apply {
                    veces = o.optInt("n"); ms = o.optLong("ms"); primera = o.optLong("p"); ultima = o.optLong("l"); saltadas = o.optInt("s")
                    o.optJSONObject("y")?.let { y -> for (k in y.keys()) k.toIntOrNull()?.let { porAnio[it] = y.optInt(k) } }
                }
            }
            _historial.value = Historial(h.optString("fuente", "ampliado"), h.optLong("desde"), h.optLong("hasta"), pistas, anios, h.optLong("importado"))
        }
        j.optJSONArray("listas")?.let { a ->
            _listas.value = (0 until a.length()).mapNotNull { i ->
                val o = a.optJSONObject(i) ?: return@mapNotNull null
                Lista(o.optString("n"), o.optString("au"), pistasDe(o.optJSONArray("p")), o.optString("u"))
            }
        }
        _megusta.value = pistasDe(j.optJSONArray("megusta"))
        j.optJSONObject("resueltas")?.let { r ->
            synchronized(resueltas) { for (k in r.keys()) r.optJSONObject(k)?.let { EnRed.leer(it) }?.let { resueltas[k] = it } }
        }
    }

    private fun pistasDe(a: JSONArray?): List<Pista> {
        a ?: return emptyList()
        return (0 until a.length()).mapNotNull { i ->
            val o = a.optJSONObject(i) ?: return@mapNotNull null
            Pista(o.optString("t"), o.optString("a"), o.optString("al"), o.optLong("ms"), o.texto("u"))
        }
    }

    private fun jsonDe(p: Pista) = JSONObject().put("t", p.titulo).put("a", p.artista).apply {
        if (p.album.isNotBlank()) put("al", p.album)
        if (p.ms > 0) put("ms", p.ms)
        p.uri?.let { put("u", it) }
    }

    private suspend fun guardar() = withContext(Dispatchers.IO) {
        val f = archivo ?: return@withContext
        val j = JSONObject().put("formato", 1)
        _historial.value?.let { h ->
            j.put("historial", JSONObject().put("fuente", h.fuente).put("desde", h.desde).put("hasta", h.hasta).put("importado", h.importado)
                .put("anios", JSONObject().apply { for ((y, v) in h.anios) put(y.toString(), JSONArray().put(v[0]).put(v[1])) })
                .put("pistas", JSONArray().apply {
                    for (o in h.pistas) put(jsonDe(o.pista).put("n", o.veces).put("ms", o.ms).put("p", o.primera).put("l", o.ultima).put("s", o.saltadas)
                        .put("y", JSONObject().apply { for ((y, n) in o.porAnio) put(y.toString(), n) }))
                }))
        }
        j.put("listas", JSONArray().apply {
            for (l in _listas.value) put(JSONObject().put("n", l.nombre).put("au", l.autor).put("u", l.uri)
                .put("p", JSONArray().apply { for (p in l.pistas) put(jsonDe(p)) }))
        })
        j.put("megusta", JSONArray().apply { for (p in _megusta.value) put(jsonDe(p)) })
        j.put("resueltas", JSONObject().apply { synchronized(resueltas) { for ((k, c) in resueltas) put(k, EnRed.json(c)) } })
        runCatching {
            val tmp = File(f.parentFile, "spotify.json.tmp")
            tmp.writeText(j.toString())
            reemplazar(tmp, f)
        }
    }

    // ------------------------------------------------------------ tus datos de Spotify

    /**
     * Lee lo que has elegido (el .zip que manda Spotify, o sus .json) y lo junta con lo que había: un historial
     * ampliado sustituye al de antes; el del último año solo añade lo que sea más nuevo que lo que ya tenías (así puedes
     * pedir tus datos otra vez sin que nada se cuente dos veces). Luego busca tus más escuchadas, para Olimpo y «Tú».
     * [alAcabar] recibe lo que hay que decirte.
     */
    fun importar(ctx: Contexto, archivos: List<Pair<String, () -> InputStream>>, alAcabar: (String) -> Unit) {
        ambito.launch {
            cargar(ctx)
            val dicho = cerrojo.withLock {
                _tarea.value = Tarea("Leyendo tus datos de Spotify")
                try {
                    runCatching { importarYa(archivos) }.getOrElse { e ->
                        System.err.println("Spotify: no se pudo leer: $e")
                        "No he podido leer ese archivo (${e.message ?: e.javaClass.simpleName})"
                    }
                } finally {
                    _tarea.value = null
                }
            }
            alAcabar(dicho)
            // lo más escuchado, buscado para que salga en tus listas (sigue aunque cierres la pantalla)
            if (_historial.value != null) cerrojo.withLock {
                try { buscarLoMasEscuchado() } finally { _tarea.value = null }
            }
        }
    }

    private suspend fun importarYa(archivos: List<Pair<String, () -> InputStream>>): String = withContext(Dispatchers.IO) {
        val viejo = _historial.value
        val lector = Lector(corte = viejo?.hasta ?: 0L)
        for ((nombre, abrir) in archivos) {
            when {
                nombre.endsWith(".zip", ignoreCase = true) -> ZipInputStream(BufferedInputStream(abrir())).use { z ->
                    var e = z.nextEntry
                    while (e != null) {
                        if (!e.isDirectory && e.name.endsWith(".json", ignoreCase = true)) lector.leer(e.name) { z.readBytes().decodeToString() }
                        e = z.nextEntry
                    }
                }
                nombre.endsWith(".json", ignoreCase = true) -> lector.leer(nombre) { abrir().use { it.readBytes().decodeToString() } }
            }
        }
        if (!lector.algo) return@withContext "Ese archivo no trae datos de Spotify: elige el .zip que te mandaron (my_spotify_data.zip)"

        val ahora = System.currentTimeMillis()
        var historialNuevo = false
        when {
            lector.ampliado.hay -> { _historial.value = lector.ampliado.historial("ampliado", ahora); historialNuevo = true }
            lector.anual.hay && viejo == null -> { _historial.value = lector.anual.historial("anual", ahora); historialNuevo = true }
            lector.anual.hay && viejo != null && lector.anual.pistas.isNotEmpty() -> { _historial.value = fusionar(viejo, lector.anual, ahora); historialNuevo = true }
        }
        lector.listas?.let { _listas.value = it }
        lector.megusta?.let { _megusta.value = it }
        guardar()
        if (historialNuevo) actualizarEscuchas()

        val partes = mutableListOf<String>()
        _historial.value?.takeIf { historialNuevo }?.let { h ->
            partes += "${horas(h.totalMs)} desde ${Instant.ofEpochMilli(h.desde).atZone(ZoneId.systemDefault()).year}"
        }
        lector.listas?.let { partes += if (it.size == 1) "1 lista" else "${it.size} listas" }
        lector.megusta?.let { partes += "${it.size} «Me gusta»" }
        if (partes.isEmpty()) "Ya tenías todo esto: no hay nada nuevo" else "Listo: " + partes.joinToString(", ")
    }

    /** Lo del último año encima de lo que ya había: solo lo más nuevo (el lector ya se saltó lo anterior a [viejo].hasta). */
    private fun fusionar(viejo: Historial, nuevo: Lector.Suma, ahora: Long): Historial {
        val porClave = LinkedHashMap<String, Oida>()
        for (o in viejo.pistas) porClave[o.pista.clave] = o.copia()
        for (n in nuevo.pistas.values) {
            val o = porClave.getOrPut(n.pista.clave) { Oida(n.pista) }
            o.veces += n.veces; o.ms += n.ms; o.saltadas += n.saltadas
            o.primera = minOf(o.primera, n.primera); o.ultima = maxOf(o.ultima, n.ultima)
            for ((y, v) in n.porAnio) o.porAnio.merge(y, v, Int::plus)
        }
        val anios = HashMap<Int, LongArray>()
        for ((y, v) in viejo.anios) anios[y] = v.copyOf()
        for ((y, v) in nuevo.anios) anios.getOrPut(y) { LongArray(2) }.let { a -> a[0] += v[0]; a[1] += v[1] }
        return Historial(viejo.fuente, minOf(viejo.desde, nuevo.desde), maxOf(viejo.hasta, nuevo.hasta), porClave.values.toList(), anios, ahora)
    }

    /** Quita todo lo de Spotify (las listas que ya hiciste se quedan en tu Biblioteca). */
    fun quitar(ctx: Contexto, alAcabar: () -> Unit) {
        ambito.launch {
            cargar(ctx)
            cerrojo.withLock {
                _historial.value = null
                _listas.value = emptyList()
                _megusta.value = emptyList()
                synchronized(resueltas) { resueltas.clear() }
                guardar()
                Escuchas.ponerDeFuera(Escuchas.SPOTIFY, "Spotify", null)
            }
            alAcabar()
        }
    }

    /** Pasa tus más escuchadas de Spotify a tus escuchas (como si Spotify fuera otro aparato). */
    private fun actualizarEscuchas() {
        val h = _historial.value ?: return
        val local = indiceLocal()
        val conocidas = synchronized(resueltas) { HashMap(resueltas) }
        Escuchas.ponerDeFuera(Escuchas.SPOTIFY, "Spotify", h.top(A_ESCUCHAS).map { o ->
            val c = local[o.pista.clave] ?: conocidas[o.pista.clave]
            // las de internet viajan con su vídeo (tus otros aparatos las enseñan aunque no las conozcan)
            val red = c?.red
            Escuchas.DeFuera(
                clave = o.pista.clave, veces = o.veces, ultima = o.ultima, ms = o.ms,
                titulo = c?.titulo ?: o.pista.titulo, artista = c?.artista ?: o.pista.artista,
                red = red, portada = if (red != null) c.portadaUrl else null, duracion = c?.duracion ?: 0,
            )
        })
    }

    /** Busca en YouTube Music tus más escuchadas que no tienes (versión personal), para que salgan en Olimpo y «Tú». */
    private suspend fun buscarLoMasEscuchado() {
        val h = _historial.value ?: return
        if (!Red.disponible) return
        val local = indiceLocal()
        val faltan = h.top(BUSCAR_AL_IMPORTAR).map { it.pista }
            .filter { p -> local[p.clave] == null && synchronized(resueltas) { resueltas[p.clave] } == null }
        if (faltan.isEmpty()) return
        encontrarTodas(faltan, "Buscando tus más escuchadas")
        guardar()
        actualizarEscuchas()
    }

    /** Para las capturas de prueba del PC: enseñar la barra de progreso sin hacer nada. */
    fun simularTarea(t: Tarea?) { _tarea.value = t }

    /** Para las capturas de prueba del PC: una importación de mentira (la página «Importar» la enseña igual). */
    fun simularImportacion(i: Importacion?) { _importacion.value = i }

    /** «Importar otra»: se olvida la que ya acabó (la que está en marcha, no). */
    fun olvidarImportacion() {
        if (_importacion.value?.enMarcha != true) _importacion.value = null
    }

    /** Lo que cuenta lo de Spotify en tus escuchas ha cambiado (Op.spotifyCuenta). */
    fun alCambiarCuenta() = Escuchas.rehacer()

    // ------------------------------------------------------------ listas

    /** Lo que se puede hacer con tus datos: «siempre», «olvidadas», «anio:2024», «megusta» o «lista:<n.º>». */
    fun hacer(ctx: Contexto, que: String, alAcabar: (Mezclas.Mezcla?, String) -> Unit) {
        ambito.launch {
            cargar(ctx)
            val h = _historial.value
            val (titulo, pistas) = when {
                que == "siempre" && h != null -> "Lo más tuyo" to h.top(50).map { it.pista }
                que == "olvidadas" && h != null -> "Redescubre" to h.olvidadas(50).map { it.pista }
                que.startsWith("anio:") && h != null -> que.substringAfter(':').toInt().let { y -> "Tu $y" to h.delAnio(y, 50).map { it.pista } }
                que == "megusta" -> "Me gusta" to _megusta.value
                que.startsWith("lista:") -> _listas.value.getOrNull(que.substringAfter(':').toInt())?.let { it.nombre to it.pistas } ?: ("" to emptyList())
                else -> "" to emptyList()
            }
            if (pistas.isEmpty()) return@launch alAcabar(null, "No hay canciones para esa lista")
            val (m, dicho) = cerrojo.withLock {
                try { hacerLista(ctx, titulo, "spotify:$que", pistas) } finally { _tarea.value = null }
            }
            alAcabar(m, dicho)
        }
    }

    /**
     * Una lista o un álbum de Spotify por su enlace (versión personal). Lo que va pasando se ve en [importacion]: la
     * carátula y el nombre en cuanto se lee y cada canción según se encuentra.
     */
    /**
     * Trae una lista por su enlace, sea de donde sea: Spotify (se busca cada canción), YouTube Music o YouTube (sus
     * canciones ya son de aquí). De las apps que no dejan leer sus listas (Amazon Music…), dice que se traiga desde
     * capturas. Lo que pasa se ve en [importacion].
     */
    fun traerEnlace(ctx: Contexto, enlace: String, alAcabar: (Mezclas.Mezcla?, String) -> Unit) {
        if (_importacion.value?.enMarcha == true) return
        val servicio = Traer.servicio(enlace)
        _importacion.value = Importacion(enlace, Importacion.Fase.Leyendo, servicio = servicio ?: Traer.Servicio.Spotify)
        ambito.launch {
            cargar(ctx)
            val (m, dicho) = cerrojo.withLock {
                try {
                    when {
                        servicio == null -> fallo("Ese enlace no es de una lista de Spotify, YouTube Music ni YouTube")
                        !servicio.porEnlace -> fallo("${servicio.nombre} no deja leer sus listas con el enlace. Haz capturas de la lista y tráela desde ellas")
                        servicio == Traer.Servicio.Spotify -> deSpotify(ctx, enlace)
                        else -> deYoutube(ctx, enlace, servicio)
                    }
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (e: Exception) {
                    fallo("No he podido traer esa lista")
                } finally {
                    _tarea.value = null
                }
            }
            alAcabar(m, dicho)
        }
    }

    /**
     * Trae una lista leída de tus capturas ([pistas], ya revisadas): se busca cada canción como las de Spotify.
     * Lo que pasa se ve en [importacion], como con un enlace.
     */
    fun traerPistas(ctx: Contexto, nombre: String, servicio: Traer.Servicio, pistas: List<Pista>, alAcabar: (Mezclas.Mezcla?, String) -> Unit) {
        if (_importacion.value?.enMarcha == true || pistas.isEmpty()) return
        val desde = System.currentTimeMillis()
        val total = minOf(pistas.size, MAXIMO_LISTA)
        _importacion.value = Importacion("capturas:$desde", Importacion.Fase.Buscando, nombre = nombre, total = total, servicio = servicio)
        ambito.launch {
            cargar(ctx)
            val (m, dicho) = cerrojo.withLock {
                try {
                    val (m, dicho) = hacerLista(ctx, nombre, "capturas:${servicio.name.lowercase()}:$desde", pistas, servicio.kicker, alHallar())
                    acabar(m, dicho, total)
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (e: Exception) {
                    fallo("No he podido traer esa lista")
                } finally {
                    _tarea.value = null
                }
            }
            alAcabar(m, dicho)
        }
    }

    private fun fallo(dicho: String): Pair<Mezclas.Mezcla?, String> {
        _importacion.update { it?.copy(fase = Importacion.Fase.Fallo, mensaje = dicho) }
        return null to dicho
    }

    private fun acabar(m: Mezclas.Mezcla?, dicho: String, total: Int): Pair<Mezclas.Mezcla?, String> {
        _importacion.update {
            it?.copy(fase = if (m != null) Importacion.Fase.Hecha else Importacion.Fase.Fallo, hechas = total, mezcla = m, mensaje = dicho)
        }
        return m to dicho
    }

    /** Cada canción según se busca: a la importación, para verla entrar. */
    private fun alHallar(): (Cancion?, Int) -> Unit = { c, hechas ->
        _importacion.update { i ->
            i?.copy(hechas = maxOf(i.hechas, hechas), halladas = if (c != null && i.halladas.none { it.id == c.id }) i.halladas + c else i.halladas)
        }
    }

    private suspend fun deSpotify(ctx: Contexto, enlace: String): Pair<Mezclas.Mezcla?, String> {
        _tarea.value = Tarea("Leyendo la lista de Spotify")
        val l = try {
            Red.listaSpotify(enlace)
        } catch (e: Exception) {
            return fallo(e.message ?: "No he podido leer esa lista")
        }
        val total = minOf(l.pistas.size, MAXIMO_LISTA)
        _importacion.update { it?.copy(fase = Importacion.Fase.Buscando, nombre = l.nombre, autor = l.autor, portada = l.portada, total = total) }
        val (m, dicho) = hacerLista(ctx, l.nombre, l.uri, l.pistas, Traer.Servicio.Spotify.kicker, alHallar())
        // su carátula de Spotify, como icono y banner de la lista
        if (m != null && l.portada != null) ponerPortada(ctx, m, l.portada)
        return acabar(m, if (m != null && l.cortada) "$dicho · Spotify solo enseña las 100 primeras" else dicho, total)
    }

    /** Una lista de YouTube Music o de YouTube: sus canciones ya son de aquí, solo se ven entrar (las tuyas, las tuyas). */
    private suspend fun deYoutube(ctx: Contexto, enlace: String, servicio: Traer.Servicio): Pair<Mezclas.Mezcla?, String> {
        _tarea.value = Tarea("Leyendo la lista de ${servicio.nombre}")
        val l = try {
            Red.listaYoutube(enlace, MAXIMO_LISTA)
        } catch (e: Exception) {
            return fallo(e.message ?: "No he podido leer esa lista")
        }
        val total = l.canciones.size
        _importacion.update { it?.copy(fase = Importacion.Fase.Buscando, nombre = l.nombre, autor = l.autor, portada = l.portada, total = total) }
        Biblioteca.cargada.first { it }
        EnRed.recordar(l.canciones)
        // si una ya la tienes en tu música, la tuya
        val local = indiceLocal()
        val canciones = l.canciones.map { c -> local[Biblioteca.mismaCancion(c.titulo, c.artista)]?.takeIf { it.red == null } ?: c }.distinctBy { it.id }
        val paso = (2600L / total.coerceAtLeast(1)).coerceIn(18L, 90L)
        val cada = alHallar()
        for ((k, c) in canciones.withIndex()) {
            cada(c, k + 1)
            kotlinx.coroutines.delay(paso)
        }
        val m = guardarTraida(ctx, l.nombre, "youtube:lista:${l.id}", servicio.kicker, canciones)
        if (l.portada != null) ponerPortada(ctx, m, l.portada)
        val dicho = "«${l.nombre}» ya está en tu Biblioteca" + if (l.cortada) " · solo las $MAXIMO_LISTA primeras" else ""
        return acabar(m, dicho, total)
    }

    private suspend fun ponerPortada(ctx: Contexto, m: Mezclas.Mezcla, portada: String) {
        AspectoListas.cargar(ctx)
        AspectoListas.poner(m.id, AspectoListas.Aspecto(banner = "url:$portada", icono = "url:$portada"))
    }

    /**
     * Una lista traída de fuera, guardada en tu Biblioteca como una mezcla guardada de tipo «spotify» (el nombre es
     * de cuando solo se traían de Spotify: ahora es cualquier lista traída; [kicker] dice de dónde).
     */
    private suspend fun guardarTraida(ctx: Contexto, titulo: String, de: String, kicker: String, canciones: List<Cancion>): Mezclas.Mezcla {
        val ahora = System.currentTimeMillis()
        val m = Mezclas.Mezcla("$de#$ahora", "spotify", kicker, titulo, Mezclas.detalle(canciones), canciones, ahora, guardada = true, de = de)
        Mezclas.anadir(ctx, m)
        return m
    }

    /** Busca cada canción y guarda la lista en tu Biblioteca (ver [guardarTraida]). */
    private suspend fun hacerLista(
        ctx: Contexto, titulo: String, de: String, todas: List<Pista>, kicker: String = Traer.Servicio.Spotify.kicker,
        alHallar: ((Cancion?, Int) -> Unit)? = null,
    ): Pair<Mezclas.Mezcla?, String> {
        Biblioteca.cargada.first { it }
        val pistas = todas.take(MAXIMO_LISTA)
        val halladas = encontrarTodas(pistas, "Buscando «$titulo»", alHallar).filterNotNull().distinctBy { it.id }
        guardar()
        if (halladas.isEmpty()) return null to
            if (Red.disponible) "No he encontrado ninguna canción de «$titulo»" else "Ninguna canción de «$titulo» está en tu ${com.nocheconfy.apolus.plataforma.Dispositivo.nombre}"
        val m = guardarTraida(ctx, titulo, de, kicker, halladas)
        val faltan = pistas.size - halladas.size
        return m to when {
            faltan <= 0 -> "«$titulo» ya está en tu Biblioteca"
            else -> "«$titulo»: ${halladas.size} de ${pistas.size} canciones (las demás no las encuentro)"
        } + if (todas.size > pistas.size) " · solo las $MAXIMO_LISTA primeras" else ""
    }

    // ------------------------------------------------------------ encontrar cada canción

    /** Tu música (y lo guardado de internet), por canción; las tuyas de verdad antes que las de internet. */
    private fun indiceLocal(): Map<String, Cancion> =
        Biblioteca.canciones.value.groupBy { Biblioteca.mismaCancion(it.titulo, it.artista) }
            .mapValues { (_, l) -> l.firstOrNull { it.red == null } ?: l.first() }

    /** La canción de aquí que es [p], si ya se sabe (de tu música o ya buscada): para enseñar su portada. */
    fun conocida(p: Pista): Cancion? =
        Biblioteca.canciones.value.firstOrNull { Biblioteca.mismaCancion(it.titulo, it.artista) == p.clave }
            ?: synchronized(resueltas) { resueltas[p.clave] }

    /** La canción de aquí que es [p]: de tu música, ya buscada o (versión personal) buscada ahora en YouTube Music. */
    suspend fun encontrar(p: Pista, local: Map<String, Cancion> = indiceLocal()): Cancion? {
        val k = p.clave
        local[k]?.let { return it }
        synchronized(resueltas) { resueltas[k] }?.let { return it }
        if (!Red.disponible || synchronized(noEstan) { k in noEstan }) return null
        val c = try {
            mejor(p)
        } catch (e: Exception) {
            // sin conexión o YouTube nos frena: no se apunta como que no está
            return null
        }
        if (c == null) synchronized(noEstan) { noEstan += k }
        else {
            synchronized(resueltas) { resueltas[k] = c }
            EnRed.recordar(listOf(c))
        }
        return c
    }

    /**
     * Todas, 3 a la vez, contando por dónde va (para la barra de progreso). En el mismo orden; null = no está.
     * [alHallar]: cada una según se busca (null si no está) y cuántas van.
     */
    private suspend fun encontrarTodas(pistas: List<Pista>, que: String, alHallar: ((Cancion?, Int) -> Unit)? = null): List<Cancion?> = coroutineScope {
        val local = indiceLocal()
        val turno = Semaphore(3)
        val hechas = AtomicInteger(0)
        _tarea.value = Tarea(que, 0, pistas.size)
        pistas.map { p ->
            async {
                val c = local[p.clave] ?: turno.withPermit { encontrar(p, local) }
                val n = hechas.incrementAndGet()
                _tarea.value = Tarea(que, n, pistas.size)
                alHallar?.invoke(c, n)
                c
            }
        }.awaitAll()
    }

    /** De lo que da YouTube Music al buscarla, la que mejor encaja: el mismo artista, el mismo título, lo que dura. */
    private suspend fun mejor(p: Pista): Cancion? {
        val quien = Biblioteca.principal(p.artista)
        val r = Red.buscar("${p.titulo} $quien".trim(), TipoRed.Canciones).canciones.take(8)
        if (r.isEmpty()) return null
        val base = tituloBase(p.titulo)
        val artista = Biblioteca.normal(quien)
        fun nota(c: Cancion): Int {
            var n = 0
            val ca = Biblioteca.normal(c.artista)
            if (artista.isNotBlank() && ca.isNotBlank() && (ca.contains(artista) || artista.contains(ca))) n += 2
            val ct = tituloBase(c.titulo)
            if (ct == base) n += 3 else if (ct.isNotBlank() && (ct.contains(base) || base.contains(ct))) n += 2
            if (p.ms > 0 && c.duracion > 0) {
                val d = abs(p.ms - c.duracion)
                n += when { d <= 4_000 -> 2; d <= 12_000 -> 1; d > 40_000 -> -2; else -> 0 }
            }
            return n
        }
        val (c, n) = r.map { it to nota(it) }.maxBy { it.second }
        return c.takeIf { n >= 3 }
    }

    /** «Hey Jude - Remastered 2015» y «Hey Jude (feat. …)» → «hey jude». */
    private fun tituloBase(t: String): String {
        val limpio = t.replace(Regex("""\s*[(\[][^)\]]*[)\]]"""), "").substringBefore(" - ").trim()
        return Biblioteca.normal(limpio).ifBlank { Biblioteca.normal(t) }
    }

    // ------------------------------------------------------------ el lector de los archivos de Spotify

    /** Va sumando lo que lee de cada archivo del .zip. [corte]: del historial del último año, solo lo posterior. */
    private class Lector(val corte: Long) {
        private val zona = ZoneId.systemDefault()
        /** «título|artista» → su clave (calcularla para cada escucha es lo que más tarda) */
        private val claves = HashMap<String, String>()

        class Suma {
            var hay = false
            val pistas = HashMap<String, Oida>()
            val anios = HashMap<Int, LongArray>()
            var desde = Long.MAX_VALUE
            var hasta = 0L
            fun historial(fuente: String, ahora: Long) =
                Historial(fuente, if (desde == Long.MAX_VALUE) 0 else desde, hasta, pistas.values.toList(), anios, ahora)
        }

        val ampliado = Suma()
        val anual = Suma()
        var listas: List<Lista>? = null
        var megusta: List<Pista>? = null
        val algo: Boolean get() = ampliado.hay || anual.hay || listas != null || megusta != null

        fun leer(ruta: String, texto: () -> String) {
            val n = ruta.substringAfterLast('/').substringAfterLast('\\')
            when {
                // el historial ampliado (desde siempre): «Streaming_History_Audio_2019-2021_0.json» (antes «endsong_0.json»)
                n.startsWith("Streaming_History_Audio", true) || Regex("""endsong_\d+\.json""", RegexOption.IGNORE_CASE).matches(n) ->
                    ampliadoDe(JSONArray(texto()))
                // el del último año (con «Datos de la cuenta»): «StreamingHistory_music_0.json» (antes «StreamingHistory0.json»)
                Regex("""StreamingHistory(_music_)?\d+\.json""", RegexOption.IGNORE_CASE).matches(n) -> anualDe(JSONArray(texto()))
                n.equals("YourLibrary.json", true) -> megusta = libreriaDe(JSONObject(texto()))
                Regex("""Playlist\d+\.json""", RegexOption.IGNORE_CASE).matches(n) -> listas = listas.orEmpty() + listasDe(JSONObject(texto()))
            }
        }

        private fun clave(t: String, a: String): String = claves.getOrPut("$t\u0000$a") { Biblioteca.mismaCancion(t, a) }

        private fun apuntar(s: Suma, t: String, a: String, album: String, uri: String?, ts: Long, ms: Long, saltada: Boolean) {
            val o = s.pistas.getOrPut(clave(t, a)) { Oida(Pista(t, a, album, 0, uri)) }
            val vez = ms >= 30_000
            o.ms += ms.coerceAtLeast(0)
            if (vez) o.veces++
            if (saltada || !vez) o.saltadas++
            if (ts < o.primera) o.primera = ts
            if (ts > o.ultima) o.ultima = ts
            val y = Instant.ofEpochMilli(ts).atZone(zona).year
            if (vez) o.porAnio.merge(y, 1, Int::plus)
            s.anios.getOrPut(y) { LongArray(2) }.let { it[0] += ms.coerceAtLeast(0); if (vez) it[1]++ }
            if (ts < s.desde) s.desde = ts
            if (ts > s.hasta) s.hasta = ts
        }

        private fun ampliadoDe(a: JSONArray) {
            ampliado.hay = true
            for (i in 0 until a.length()) {
                val o = a.optJSONObject(i) ?: continue
                // sin canción = un pódcast o un audiolibro
                val t = o.texto("master_metadata_track_name") ?: continue
                val ts = o.texto("ts")?.let { runCatching { Instant.parse(it).toEpochMilli() }.getOrNull() } ?: continue
                apuntar(ampliado, t, o.texto("master_metadata_album_artist_name") ?: "", o.texto("master_metadata_album_album_name") ?: "",
                    o.texto("spotify_track_uri"), ts, o.optLong("ms_played"), o.optBoolean("skipped"))
            }
        }

        private fun anualDe(a: JSONArray) {
            anual.hay = true
            for (i in 0 until a.length()) {
                val o = a.optJSONObject(i) ?: continue
                val t = o.texto("trackName") ?: continue
                // «2024-05-01 10:12», en UTC
                val ts = o.texto("endTime")?.let { runCatching { LocalDateTime.parse(it.trim().replace(' ', 'T')).toInstant(ZoneOffset.UTC).toEpochMilli() }.getOrNull() } ?: continue
                if (ts <= corte) continue
                apuntar(anual, t, o.texto("artistName") ?: "", "", null, ts, o.optLong("msPlayed"), false)
            }
        }

        private fun libreriaDe(j: JSONObject): List<Pista> {
            val a = j.optJSONArray("tracks") ?: return emptyList()
            return (0 until a.length()).mapNotNull { i ->
                val o = a.optJSONObject(i) ?: return@mapNotNull null
                Pista(o.texto("track") ?: return@mapNotNull null, o.texto("artist") ?: "", o.texto("album") ?: "", 0, o.texto("uri"))
            }
        }

        private fun listasDe(j: JSONObject): List<Lista> {
            val a = j.optJSONArray("playlists") ?: return emptyList()
            return (0 until a.length()).mapNotNull { i ->
                val p = a.optJSONObject(i) ?: return@mapNotNull null
                val items = p.optJSONArray("items") ?: JSONArray()
                val pistas = (0 until items.length()).mapNotNull { k ->
                    val tr = items.optJSONObject(k)?.optJSONObject("track") ?: return@mapNotNull null
                    Pista(tr.texto("trackName") ?: return@mapNotNull null, tr.texto("artistName") ?: "", tr.texto("albumName") ?: "", 0, tr.texto("trackUri"))
                }
                val nombre = p.texto("name") ?: "Lista sin nombre"
                if (pistas.isEmpty()) null else Lista(nombre, "Tú", pistas, "datos:$nombre")
            }
        }
    }

    /** «1.234 horas» / «45 minutos». */
    fun horas(ms: Long): String {
        val min = ms / 60_000
        return if (min < 120) "$min minutos" else "%,d horas".format(java.util.Locale("es", "ES"), min / 60)
    }
}

/** Un texto de un JSON, o null si no está o es null (en Android, optString de un null da «null»). */
private fun JSONObject.texto(k: String): String? = if (isNull(k)) null else optString(k).takeIf { it.isNotBlank() }
