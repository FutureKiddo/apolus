// Tus gustos: lo que Apolus sabe que te gusta, para que tus mezclas, la reproducción automática y Descubrimiento vayan
// por ahí y no saquen artistas que no pintan nada.
//  · Lo que dices tú (va con tu cuenta, igual en todos tus aparatos): los artistas, canciones y ondas que traes de tu
//    Wrapped de Spotify o tu Recap de YouTube Music (de sus capturas) y lo que quitas o pones a mano.
//  · Lo que escuchas: los minutos con cada artista, tus «Me gusta» y los artistas con corazón.
//  · Los vecinos de cada artista: los de su escena («Puede que también te guste» de YouTube Music, que se pide una vez al
//    mes para tus artistas) y con quién ha hecho canciones («PUMAS» de Trueno y Milo J). Así, de una lista de Milo J
//    sale Trueno, Paulo Londra o Nicki Nicole, y no lo primero que traiga la radio.
package com.nocheconfy.apolus.datos

import com.nocheconfy.apolus.plataforma.Contexto
import com.nocheconfy.apolus.red.Red
import com.nocheconfy.apolus.red.TipoRed
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

object Gustos {
    /** Un artista que te gusta: [peso] de 0 a 1; [fuente] de dónde sale («Spotify Wrapped 2026»…); [corazon]: con corazón. */
    data class ArtistaGusto(val nombre: String, val peso: Double, val fuente: String = "", val corazon: Boolean = false)

    data class CancionGusto(val titulo: String, val artista: String, val fuente: String = "")

    /** Lo que dices tú (lo que va con tu cuenta). [cambiado]: cuándo cambió (ms; gana el aparato que lo cambió después). */
    data class Declarados(
        val artistas: List<ArtistaGusto> = emptyList(),
        val canciones: List<CancionGusto> = emptyList(),
        val ondas: List<String> = emptyList(),
        val cambiado: Long = 0,
    ) {
        val vacio: Boolean get() = artistas.isEmpty() && canciones.isEmpty() && ondas.isEmpty()
    }

    private val _declarados = MutableStateFlow(Declarados())
    val declarados: StateFlow<Declarados> = _declarados.asStateFlow()

    /** Sube cada vez que se aprende algo de los vecinos (para repintar lo que dependa de ellos). */
    private val _vecindad = MutableStateFlow(0)
    val vecindad: StateFlow<Int> = _vecindad.asStateFlow()

    private var archivo: File? = null
    private var archivoVecinos: File? = null
    @Volatile private var cargado = false
    private val ambito = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val cerrojoRed = Mutex()
    private val cerrojoNube = Mutex()

    /** vecinos[a][b]: lo cerca que está b de a (0–1); [pedidos]: cuándo se pidieron a YouTube Music los de cada uno. */
    private val vecinos = ConcurrentHashMap<String, ConcurrentHashMap<String, Double>>()
    private val pedidos = ConcurrentHashMap<String, Long>()
    /** cómo se escribe cada artista (por su forma normalizada) */
    private val nombres = ConcurrentHashMap<String, String>()

    private const val COLABORACION = 0.9
    private const val MES = 30L * 86_400_000L

    fun cargar(ctx: Contexto) {
        synchronized(this) { if (cargado) return; cargado = true }
        val f = File(ctx.filesDir, "gustos.json").also { archivo = it }
        val v = File(ctx.filesDir, "vecinos.json").also { archivoVecinos = it }
        runCatching { if (f.exists()) _declarados.value = leer(JSONObject(f.readText())) }
        runCatching { if (v.exists()) leerVecinos(JSONObject(v.readText())) }
        ambito.launch {
            // con quién ha hecho canciones cada artista de tu música
            Biblioteca.cargada.first { it }
            aprender(Biblioteca.canciones.value)
        }
        // las fotos que faltaron la otra vez (sin prisa: al abrir hay mucho que pedir)
        completarFotos(_declarados.value.artistas.filter { it.corazon }.map { it.nombre }, tras = 30_000)
        // al tener perfil (al abrir, al entrar en tu cuenta…), tus gustos con los de tu cuenta
        ambito.launch {
            com.nocheconfy.apolus.amigos.Amigos.perfil.map { it?.id }.distinctUntilChanged().collect { id -> if (id != null) sincronizar() }
        }
    }

    // ---------------------------------------------------------------- lo que dices tú

    fun json(d: Declarados = _declarados.value): JSONObject = JSONObject().put("v", 1)
        .put("artistas", JSONArray().apply {
            for (a in d.artistas) put(JSONObject().put("n", a.nombre).put("p", a.peso).put("f", a.fuente).put("c", a.corazon))
        })
        .put("canciones", JSONArray().apply { for (c in d.canciones) put(JSONObject().put("t", c.titulo).put("a", c.artista).put("f", c.fuente)) })
        .put("ondas", JSONArray(d.ondas))

    fun leer(j: JSONObject, cambiado: Long = j.optLong("cambiado")): Declarados {
        val a = j.optJSONArray("artistas") ?: JSONArray()
        val c = j.optJSONArray("canciones") ?: JSONArray()
        val o = j.optJSONArray("ondas") ?: JSONArray()
        return Declarados(
            artistas = (0 until a.length()).mapNotNull { i ->
                val x = a.optJSONObject(i) ?: return@mapNotNull null
                val n = x.optString("n").trim().ifBlank { return@mapNotNull null }
                ArtistaGusto(n, x.optDouble("p", 0.8).coerceIn(0.0, 1.0), x.optString("f"), x.optBoolean("c"))
            }.distinctBy { Biblioteca.normal(it.nombre) },
            canciones = (0 until c.length()).mapNotNull { i ->
                val x = c.optJSONObject(i) ?: return@mapNotNull null
                val t = x.optString("t").trim().ifBlank { return@mapNotNull null }
                CancionGusto(t, x.optString("a").trim(), x.optString("f"))
            }.distinctBy { Biblioteca.normal(it.titulo) + "|" + Biblioteca.normal(it.artista) },
            ondas = (0 until o.length()).mapNotNull { o.optString(it).trim().ifBlank { null } }.distinctBy { it.lowercase() },
            cambiado = cambiado,
        )
    }

    /**
     * Añade lo traído (de unas capturas): lo que ya estaba se queda con el peso mayor. [corazon]: los artistas, también
     * con corazón (salen en tu Biblioteca). Las ondas se marcan (sus mezclas se hacen solas).
     */
    fun anadir(artistas: List<ArtistaGusto>, canciones: List<CancionGusto>, ondas: List<String>, corazon: Boolean) {
        val d = _declarados.value
        val porNombre = LinkedHashMap<String, ArtistaGusto>()
        for (a in d.artistas) porNombre[Biblioteca.normal(a.nombre)] = a
        for (a in artistas) {
            val k = Biblioteca.normal(a.nombre)
            val antes = porNombre[k]
            porNombre[k] = if (antes == null) a.copy(corazon = corazon || a.corazon)
            else antes.copy(peso = max(antes.peso, a.peso), fuente = if (a.peso > antes.peso) a.fuente else antes.fuente, corazon = antes.corazon || corazon)
        }
        val cs = (d.canciones + canciones).distinctBy { Biblioteca.normal(it.titulo) + "|" + Biblioteca.normal(Biblioteca.principal(it.artista)) }
        val os = (d.ondas + ondas).distinctBy { it.lowercase() }
        cambiar(d.copy(artistas = porNombre.values.sortedByDescending { it.peso }, canciones = cs, ondas = os))
        if (corazon) {
            for (a in artistas) if (!ArtistasFavoritos.leGusta(a.nombre)) ArtistasFavoritos.alternar(a.nombre)
            completarFotos(artistas.map { it.nombre })
        }
        for (o in ondas) if (Mezclas.ondas.value.none { it.equals(o, true) }) Mezclas.gustarOnda(o, true)
    }

    fun quitarArtista(nombre: String) {
        val d = _declarados.value
        cambiar(d.copy(artistas = d.artistas.filter { Biblioteca.normal(it.nombre) != Biblioteca.normal(nombre) }))
    }

    fun quitarCancion(c: CancionGusto) {
        val d = _declarados.value
        cambiar(d.copy(canciones = d.canciones.filter { it != c }))
    }

    /** Una onda marcada o desmarcada (lo llama Mezclas.gustarOnda): así va también con tu cuenta. */
    fun onda(nombre: String, si: Boolean) {
        val d = _declarados.value
        val ya = d.ondas.any { it.equals(nombre, true) }
        if (si == ya) return
        cambiar(d.copy(ondas = if (si) d.ondas + nombre else d.ondas.filter { !it.equals(nombre, true) }))
    }

    /**
     * Las ondas que ya tenías marcadas antes de que hubiera gustos (o las de este aparato que no están en los de tu
     * cuenta): se juntan sin contar como un cambio, para no pisar los de tu cuenta con los de un aparato que acaba de
     * llegar. Van al servidor con el próximo cambio de verdad.
     */
    fun ondasDeAntes(l: List<String>) {
        val d = _declarados.value
        val faltan = l.filter { o -> d.ondas.none { it.equals(o, true) } }
        if (faltan.isEmpty()) return
        _declarados.value = d.copy(ondas = d.ondas + faltan)
        guardar()
    }

    private fun cambiar(nuevo: Declarados) {
        _declarados.value = nuevo.copy(cambiado = System.currentTimeMillis())
        pesosDe = null
        guardar()
        subirLuego()
    }

    private fun guardar() {
        val f = archivo ?: return
        val j = json().put("cambiado", _declarados.value.cambiado)
        ambito.launch { runCatching { val t = File(f.parentFile, f.name + ".tmp"); t.writeText(j.toString()); reemplazar(t, f) } }
    }

    /** La foto y el canal de los artistas con corazón que no los tengan (para verlos bien en tu Biblioteca). */
    private fun completarFotos(quienes: List<String>, tras: Long = 0) {
        if (!Red.disponible || quienes.isEmpty()) return
        ambito.launch {
            if (tras > 0) delay(tras)
            // de una en una y con calma (al bajar tus gustos a un aparato nuevo, también se hacen tus mezclas); si
            // YouTube falla dos veces, las que falten se buscan otra vez
            var fallos = 0
            for (n in quienes) {
                val f = ArtistasFavoritos.datos.value.firstOrNull { Biblioteca.normal(it.nombre) == Biblioteca.normal(n) } ?: continue
                if (f.foto != null && f.url.isNotBlank()) continue
                if (fallos >= 2) break
                val r = runCatching { Red.buscar(n, TipoRed.Artistas).artistas }.onFailure { fallos++ }.getOrNull()
                val a = r?.firstOrNull { Biblioteca.normal(it.nombre) == Biblioteca.normal(n) }
                if (a != null) ArtistasFavoritos.actualizar(f.nombre, a.url, a.foto)
                delay(700)
            }
        }
    }

    // ---------------------------------------------------------------- con tu cuenta

    private var subida: Job? = null

    private fun subirLuego() {
        subida?.cancel()
        subida = ambito.launch { delay(2_000); sincronizar() }
    }

    /**
     * Tus gustos con los de tu cuenta: si los del servidor son más nuevos, se quedan esos (y sus ondas se marcan); si lo
     * son los de aquí, se mandan. Sin perfil en el servidor, nada.
     */
    suspend fun sincronizar() = withContext(Dispatchers.IO) {
        cerrojoNube.withLock {
            val amigos = com.nocheconfy.apolus.amigos.Amigos
            if (!amigos.conPerfil) return@withLock
            runCatching {
                val local = _declarados.value
                val remoto = amigos.gustosNube()
                val cuandoRemoto = remoto?.optLong("cambiado") ?: -1L
                if (remoto != null && cuandoRemoto > local.cambiado) {
                    aplicar(leer(remoto.optJSONObject("datos") ?: JSONObject(), cuandoRemoto))
                } else if (local.cambiado > cuandoRemoto && (!local.vacio || remoto != null)) {
                    val r = amigos.ponerGustosNube(json(local), local.cambiado)
                    val cuando = r?.optLong("cambiado") ?: -1L
                    if (r != null && cuando > local.cambiado) aplicar(leer(r.optJSONObject("datos") ?: JSONObject(), cuando))
                }
            }
        }
    }

    /** Los de tu cuenta, aquí: los artistas con corazón lo ganan en este aparato y las ondas se marcan. */
    private fun aplicar(d: Declarados) {
        _declarados.value = d
        pesosDe = null
        guardar()
        for (a in d.artistas) if (a.corazon && !ArtistasFavoritos.leGusta(a.nombre)) ArtistasFavoritos.alternar(a.nombre)
        completarFotos(d.artistas.filter { it.corazon }.map { it.nombre })
        // las ondas de este aparato no se quitan: se juntan
        val aqui = Mezclas.ondas.value
        Mezclas.unirOndas(d.ondas)
        ondasDeAntes(aqui)
    }

    // ---------------------------------------------------------------- cuánto te gusta cada artista

    @Volatile private var pesosDe: Pair<List<Any?>, Map<String, Double>>? = null

    /** Cuánto te gusta cada artista (por su nombre normalizado), de 0 a 1. */
    fun pesos(): Map<String, Double> {
        val esc = Escuchas.datos.value
        val favs = Favoritas.datos.value
        val corazones = ArtistasFavoritos.datos.value
        val d = _declarados.value
        val todas = Biblioteca.canciones.value
        val claves = listOf(esc, favs, corazones, d, todas)
        pesosDe?.let { (k, v) -> if (k.size == claves.size && k.indices.all { k[it] === claves[it] }) return v }
        // lo escuchado: los minutos y las veces (las que traes de Spotify cuentan veces sin minutos); el primero de una
        // colaboración cuenta entero y los demás, la mitad
        val oido = HashMap<String, Double>()
        for ((id, e) in esc) {
            val c = Biblioteca.cancion(id) ?: continue
            val v = e.ms + e.veces * 150_000.0
            if (v <= 0) continue
            artistasDe(c.artista).forEachIndexed { i, a ->
                val n = Biblioteca.normal(a)
                if (n.isNotEmpty() && n != "artista desconocido") { oido.merge(n, if (i == 0) v else v * 0.5, Double::plus); nombres.putIfAbsent(n, a) }
            }
        }
        val r = HashMap<String, Double>()
        val tope = oido.values.maxOrNull() ?: 0.0
        if (tope > 0) for ((n, v) in oido) r[n] = sqrt(v / tope) * 0.95
        val likes = HashMap<String, Int>()
        for (id in favs) Biblioteca.cancion(id)?.let { likes.merge(Biblioteca.normal(it.artistaPrincipal), 1, Int::plus) }
        for ((n, k) in likes) r[n] = min(1.0, (r[n] ?: 0.0) + min(0.35, 0.12 * k))
        for (a in corazones) { val n = Biblioteca.normal(a.nombre); r[n] = max(r[n] ?: 0.0, 0.75); nombres.putIfAbsent(n, a.nombre) }
        for (a in d.artistas) { val n = Biblioteca.normal(a.nombre); r[n] = max(r[n] ?: 0.0, a.peso); nombres[n] = a.nombre }
        for (c in d.canciones) artistasDe(c.artista).forEachIndexed { i, a ->
            val n = Biblioteca.normal(a)
            if (n.isNotEmpty()) { r[n] = max(r[n] ?: 0.0, if (i == 0) 0.55 else 0.4); nombres.putIfAbsent(n, a) }
        }
        pesosDe = claves to r
        return r
    }

    /** Tus artistas de más a menos (con su nombre bien escrito) y cuánto te gustan. */
    fun ranking(): List<Pair<String, Double>> =
        pesos().entries.sortedByDescending { it.value }.map { (nombres[it.key] ?: it.key) to it.value }

    /** Cómo se escribe un artista que se conoce (por su forma normalizada). */
    fun nombre(normal: String): String = nombres[normal] ?: normal

    /**
     * Lo que pega [artista] contigo, de 0 a 1: si te gusta él, si es de la escena de lo que suena ([contexto]: los
     * artistas de la lista o la cola) o de la escena de tus artistas. Uno que no tiene nada que ver: 0.
     */
    fun afinidad(artista: String, contexto: Collection<String> = emptyList()): Double {
        val p = pesos()
        val top = topDe(p)
        val ctx = contexto.map { Biblioteca.normal(Biblioteca.principal(it)) }.filter { it.isNotEmpty() }.distinct().take(20)
        var mejor = 0.0
        for (a in artistasDe(artista)) {
            val n = Biblioteca.normal(a)
            if (n.isEmpty()) continue
            mejor = max(mejor, p[n] ?: 0.0)
            for (c in ctx) mejor = max(mejor, if (c == n) 1.0 else 0.95 * cercania(c, n))
            for ((t, pt) in top) if (t != n) mejor = max(mejor, 0.85 * pt * cercania(t, n))
            if (mejor >= 1.0) break
        }
        return mejor.coerceIn(0.0, 1.0)
    }

    /** Lo cerca que está [artista] de lo que suena ([contexto]), sin contar si te gusta a ti: 1 si es uno de ellos. */
    fun escena(artista: String, contexto: Collection<String>): Double {
        val ctx = contexto.map { Biblioteca.normal(Biblioteca.principal(it)) }.filter { it.isNotEmpty() }.distinct().take(20)
        var mejor = 0.0
        for (a in artistasDe(artista)) {
            val n = Biblioteca.normal(a)
            if (n.isEmpty()) continue
            for (c in ctx) mejor = max(mejor, if (c == n) 1.0 else 0.95 * cercania(c, n))
            if (mejor >= 1.0) break
        }
        return mejor.coerceIn(0.0, 1.0)
    }

    @Volatile private var topDe: Pair<Map<String, Double>, List<Pair<String, Double>>>? = null

    private fun topDe(p: Map<String, Double>): List<Pair<String, Double>> {
        topDe?.let { (k, v) -> if (k === p) return v }
        val v = p.entries.sortedByDescending { it.value }.take(30).map { it.key to it.value }
        topDe = p to v
        return v
    }

    /** Lo cerca que están dos artistas (normalizados): vecinos directos, o vecinos de un vecino (menos). */
    private fun cercania(a: String, b: String): Double {
        var r = relacion(a, b)
        if (r >= 0.9) return r
        val va = vecinos[a] ?: return r
        for ((x, f) in va) {
            if (x == b) continue
            val g = relacion(x, b)
            if (g > 0) r = max(r, 0.55 * f * g)
        }
        return r
    }

    private fun relacion(a: String, b: String): Double = max(vecinos[a]?.get(b) ?: 0.0, vecinos[b]?.get(a) ?: 0.0)

    /** Los vecinos de [artista] (los más cercanos primero), con su nombre bien escrito. */
    fun vecinosDe(artista: String): List<Pair<String, Double>> {
        val n = Biblioteca.normal(Biblioteca.principal(artista))
        val r = HashMap<String, Double>()
        vecinos[n]?.forEach { (b, f) -> r[b] = max(r[b] ?: 0.0, f) }
        for ((a, m) in vecinos) m[n]?.let { f -> if (a != n) r[a] = max(r[a] ?: 0.0, f) }
        return r.entries.sortedByDescending { it.value }.map { (nombres[it.key] ?: it.key) to it.value }
    }

    // ---------------------------------------------------------------- los vecinos

    /** «Trueno y Milo J», «Metro Boomin, Future & Chris Brown» → cada uno (respetando «Tyler, The Creator» y compañía). */
    fun artistasDe(s: String): List<String> {
        val r = ArrayList<String>(2)
        var resto = s.trim()
        var vueltas = 0
        while (resto.isNotEmpty() && vueltas++ < 8) {
            val p = Biblioteca.principal(resto).trim()
            if (p.isEmpty()) break
            r += p
            val i = resto.indexOf(p)
            if (i < 0) break
            resto = resto.substring(i + p.length)
            while (true) {
                val m = SEPARADOR.find(resto) ?: break
                resto = resto.substring(m.range.last + 1)
            }
            resto = resto.trim()
        }
        return r.ifEmpty { listOf(s.trim()) }
    }

    private val SEPARADOR = Regex("""^\s*(,|&|;|\+|/|\bfeat\.?|\bft\.?|\bx\b|\by\b|\bcon\b|\bwith\b|\band\b)\s*""", RegexOption.IGNORE_CASE)
    private val INVITADO = Regex("""[(\[]\s*(?:feat\.?|ft\.?|con|with)\s+([^)\]]+)[)\]]""", RegexOption.IGNORE_CASE)

    /** Los invitados que van en el título («PUMAS (feat. Milo J)», «2.0.1.9 (con Taiu, TATOOL)»). */
    fun invitadosDe(titulo: String): List<String> = INVITADO.findAll(titulo).flatMap { artistasDe(it.groupValues[1]) }.toList()

    /** Aprende de unas canciones con quién ha hecho música cada artista. */
    fun aprender(canciones: Collection<Cancion>) {
        var nuevo = false
        for (c in canciones) {
            val quienes = (artistasDe(c.artista) + invitadosDe(c.titulo)).filter { it.isNotBlank() }
            if (quienes.size < 2) continue
            val ns = quienes.map { Biblioteca.normal(it) }
            quienes.forEachIndexed { i, q -> nombres.putIfAbsent(ns[i], q) }
            val distintos = ns.filter { it.isNotEmpty() && it != "artista desconocido" }.distinct()
            for (a in distintos) for (b in distintos) if (a != b) nuevo = enlazar(a, b, COLABORACION) || nuevo
        }
        if (nuevo) { _vecindad.value++; guardarVecinosLuego() }
    }

    private fun enlazar(a: String, b: String, f: Double): Boolean {
        val m = vecinos.getOrPut(a) { ConcurrentHashMap() }
        val antes = m[b] ?: 0.0
        if (f <= antes) return false
        m[b] = f
        return true
    }

    /**
     * Pide a YouTube Music los vecinos de tus artistas (y de [tambien]: los de lo que suena) que no los tengan o los
     * tengan de hace más de un mes. Como mucho [cuantos] de tus artistas y 15 peticiones cada vez.
     */
    suspend fun completarVecinos(cuantos: Int = 8, tambien: Collection<String> = emptyList()) {
        if (!Red.disponible) return
        cerrojoRed.withLock {
            val quienes = (tambien.map { Biblioteca.principal(it) } + ranking().take(cuantos).map { it.first })
                .filter { it.isNotBlank() && !it.equals("Artista desconocido", true) }.distinctBy { Biblioteca.normal(it) }
            val ahora = System.currentTimeMillis()
            var pedidas = 0
            var falladas = 0
            for (a in quienes) {
                val n = Biblioteca.normal(a)
                if (ahora - (pedidos[n] ?: 0L) < MES) continue
                // como mucho 8 cada vez; si YouTube falla dos veces, otro día (no se le insiste)
                if (pedidas >= 8 || falladas >= 2) break
                pedidas++
                val l = runCatching { Red.relacionados(a) }.getOrNull() ?: run { falladas++; null } ?: continue
                pedidos[n] = ahora
                l.forEachIndexed { i, b ->
                    val nb = Biblioteca.normal(b)
                    if (nb.isNotEmpty() && nb != n) { enlazar(n, nb, (1.0 - i * 0.04).coerceAtLeast(0.6)); nombres.putIfAbsent(nb, b) }
                }
            }
            if (pedidas > 0) { _vecindad.value++; guardarVecinos() }
        }
    }

    private fun leerVecinos(j: JSONObject) {
        j.optJSONObject("v")?.let { v ->
            for (a in v.keys()) {
                val m = ConcurrentHashMap<String, Double>()
                val o = v.getJSONObject(a)
                for (b in o.keys()) m[b] = o.optDouble(b)
                vecinos[a] = m
            }
        }
        j.optJSONObject("p")?.let { p -> for (a in p.keys()) pedidos[a] = p.optLong(a) }
        j.optJSONObject("n")?.let { n -> for (a in n.keys()) nombres.putIfAbsent(a, n.optString(a)) }
    }

    private var guardadoVecinos: Job? = null

    private fun guardarVecinosLuego() {
        guardadoVecinos?.cancel()
        guardadoVecinos = ambito.launch { delay(3_000); guardarVecinos() }
    }

    private fun guardarVecinos() {
        val f = archivoVecinos ?: return
        val usados = HashSet<String>()
        val v = JSONObject()
        for ((a, m) in vecinos) { if (m.isEmpty()) continue; v.put(a, JSONObject(m as Map<*, *>)); usados += a; usados += m.keys }
        val n = JSONObject()
        for (a in usados) nombres[a]?.let { if (it != a) n.put(a, it) }
        val j = JSONObject().put("v", v).put("p", JSONObject(pedidos as Map<*, *>)).put("n", n)
        runCatching { val t = File(f.parentFile, f.name + ".tmp"); t.writeText(j.toString()); reemplazar(t, f) }
    }

    // ---------------------------------------------------------------- tu Wrapped, de sus capturas

    /** Lo leído en unas capturas: los artistas en su orden (con su puesto), las canciones, las ondas y de qué app son. */
    data class Leidos(
        val artistas: List<ArtistaGusto>,
        val canciones: List<CancionGusto>,
        val ondas: List<String>,
        /** los artistas que no se han encontrado en YouTube Music (se enseñan sin marcar) */
        val dudosos: Set<String> = emptySet(),
        /** lo leído cortado por el borde («TAME IM…», «Superhero (Hero…»): artistas por su nombre, canciones «c|título» */
        val cortados: Set<String> = emptySet(),
    ) {
        val vacio: Boolean get() = artistas.isEmpty() && canciones.isEmpty() && ondas.isEmpty()
    }

    private val CAB_ARTISTAS = Regex("""top de artistas|artistas m[aá]s (escuchad|o[ií]d)|tus artistas|top artists|artistas favoritos|your top artists""", RegexOption.IGNORE_CASE)
    private val CAB_CANCIONES = Regex("""top de canciones|canciones m[aá]s (escuchad|o[ií]d)|tus canciones|top songs|canciones favoritas|temas m[aá]s|your top songs""", RegexOption.IGNORE_CASE)
    private val CAB_GENERO = Regex("""g[eé]nero (top|favorito|principal)|top genre|tu g[eé]nero""", RegexOption.IGNORE_CASE)
    private val CAB_OTRA = Regex("""minutos de escucha|minutes listened|tiempo de escucha|spotify\.com|compartir|desliza|siguiente|la m[uú]sica de tu a[nñ]o""", RegexOption.IGNORE_CASE)
    private val MINUTOS = Regex("""^\s*[\d.,\s]+\s*(minutos|minutes|min|horas|hours|reproducciones|plays|veces)\b""", RegexOption.IGNORE_CASE)
    private val PUESTO = Regex("""^\s*#?\d{1,2}[.)º°]?\s+""")
    private val RUIDO = Regex("""^(youtube|youtube music|spotify|wrapped|recap|apple music|replay|compartir|share|siguiente|next)$""", RegexOption.IGNORE_CASE)

    /** Géneros bien escritos (el lector junta a veces las palabras: «Poprap» → «Pop rap»). */
    private val GENEROS = listOf(
        "Pop rap", "Trap", "Trap argentino", "Trap latino", "Reggaetón", "Hip hop", "Rap", "Rap latino", "R&B", "Indie",
        "Indie pop", "Rock", "Pop", "Pop latino", "Jazz", "Electrónica", "House", "Techno", "Drill", "Dembow", "Afrobeats",
        "K-pop", "Lo-fi", "Soul", "Neo soul", "Funk", "Metal", "Punk", "Corridos", "Bachata", "Salsa", "Cumbia", "Flamenco",
        "Bedroom pop", "Synthpop", "Rock psicodélico", "Música urbana", "Urbano latino", "Dance pop", "Alternativo",
    )

    private fun generoBien(g: String): String {
        fun clave(s: String) = Biblioteca.normal(s).filter { it.isLetterOrDigit() }
        val k = clave(g)
        return (Mezclas.CATALOGO.map { it.nombre } + GENEROS).firstOrNull { clave(it) == k }
            ?: g.lowercase().replaceFirstChar { it.uppercase() }
    }

    /** De qué app son unas capturas, por lo que pone en ellas («Spotify Wrapped 2026», «YouTube Music Recap 2026»). */
    private fun fuenteDe(todo: String, año: String?): String {
        val app = when {
            Regex("""wrapped|spotify""", RegexOption.IGNORE_CASE).containsMatchIn(todo) -> "Spotify Wrapped"
            Regex("""youtube""", RegexOption.IGNORE_CASE).containsMatchIn(todo) -> "YouTube Music Recap"
            Regex("""replay|apple music""", RegexOption.IGNORE_CASE).containsMatchIn(todo) -> "Apple Music Replay"
            else -> "Tus capturas"
        }
        return if (año != null && app != "Tus capturas") "$app $año" else app
    }

    /**
     * Lo que hay en capturas de tu Wrapped de Spotify, tu Recap de YouTube Music o parecidos: busca los rótulos («Top
     * de artistas», «Tus canciones más escuchadas», «Género top») y lee lo que hay debajo de cada uno (si hay dos uno al
     * lado del otro, cada columna con el suyo). Las capturas sin rótulos (las de los nombres en grande) no cuentan.
     */
    fun leerCapturas(capturas: List<Traer.Captura>): Leidos {
        val artistas = LinkedHashMap<String, ArtistaGusto>()
        val canciones = LinkedHashMap<String, CancionGusto>()
        val ondas = LinkedHashSet<String>()
        val cortados = HashSet<String>()
        val grandes = ArrayList<Pair<List<Traer.Linea>, String>>()
        // el puesto de cada artista en cada app (para los de los nombres en grande, que no lo llevan escrito)
        val puestos = HashMap<String, Int>()
        // el año, de la captura que lo diga («tu banda sonora del 2026»): vale para todas
        val año = capturas.firstNotNullOfOrNull { c -> Regex("""\b20\d\d\b""").find(c.lineas.joinToString(" ") { it.texto })?.value }
        for (cap in capturas) {
            // lo que empieza pegado al borde derecho es de la tarjeta de al lado, que asoma («Artista…», «Pódcas…»)
            val lineas = cap.lineas.filter { it.texto.isNotBlank() && it.x < 0.86f }.sortedWith(compareBy({ it.y }, { it.x }))
            val fuente = fuenteDe(cap.lineas.joinToString(" ") { it.texto }, año)
            val cabeceras = lineas.filter { CAB_ARTISTAS.containsMatchIn(it.texto) || CAB_CANCIONES.containsMatchIn(it.texto) || CAB_GENERO.containsMatchIn(it.texto) }
            // sin rótulos: la de los nombres en grande (Recap de YouTube Music), se lee al final
            if (cabeceras.isEmpty()) { grandes += cap.lineas.filter { it.texto.isNotBlank() }.sortedWith(compareBy({ it.y }, { it.x })) to fuente; continue }
            val cortes = lineas.filter { CAB_OTRA.containsMatchIn(it.texto) }
            for (h in cabeceras) {
                // su columna: si hay otro rótulo a la misma altura, hasta la mitad entre los dos
                val misma = cabeceras.filter { it !== h && kotlin.math.abs(it.y - h.y) < 0.04 }
                val izq = misma.filter { it.x < h.x }.maxOfOrNull { (it.x + h.x) / 2 } ?: -1f
                val der = misma.filter { it.x > h.x }.minOfOrNull { (it.x + h.x) / 2 } ?: 2f
                // hasta el siguiente rótulo de su columna (o hasta un «Minutos de escucha»)
                val enColumna = { l: Traer.Linea -> l.x + l.ancho * 0.1f >= izq && l.x < der }
                val fin = (cabeceras + cortes).filter { it !== h && it.y > h.y + 0.02 && enColumna(it) }.minOfOrNull { it.y } ?: Float.MAX_VALUE
                val debajo = lineas.filter { it.y > h.y + h.alto * 0.6f && it.y < fin && enColumna(it) && it !in cabeceras }
                    .filter { !MINUTOS.containsMatchIn(it.texto) && !esSoloNumero(it.texto) && !RUIDO.matches(it.texto.trim()) && !CAB_OTRA.containsMatchIn(it.texto) }
                when {
                    CAB_GENERO.containsMatchIn(h.texto) -> debajo.firstOrNull()?.let { l ->
                        val g = sinPuesto(l.texto)
                        if (g.length in 2..30) ondas += generoBien(g)
                    }
                    CAB_ARTISTAS.containsMatchIn(h.texto) -> {
                        var puesto = 0
                        for (l in debajo) {
                            val n = sinPuesto(l.texto)
                            if (n.length < 2 || n.length > 40) continue
                            puesto++
                            val k = Biblioteca.normal(n)
                            val p = (1.0 - (puesto - 1) * 0.05).coerceAtLeast(0.55)
                            puestos.putIfAbsent("$fuente|$k", puesto)
                            val antes = artistas[k]
                            artistas[k] = if (antes == null) ArtistaGusto(n, p, fuente)
                            else antes.copy(peso = min(1.0, max(antes.peso, p) + if (antes.fuente != fuente) 0.05 else 0.0))
                        }
                    }
                    else -> {
                        // de dos en dos: el título y, justo debajo (alineado a la izquierda o al centro), el artista, si no
                        // lleva puesto delante; de una fila a la siguiente hay más hueco que del título a su artista. El
                        // artista puede medir algo más que el título («rusowsky»: la «y» baja de la línea)
                        var i = 0
                        while (i < debajo.size) {
                            val t = debajo[i]
                            val sig = debajo.getOrNull(i + 1)
                            val conArtista = sig != null && !PUESTO.containsMatchIn(sig.texto) && sig.y - t.y < t.alto * 2.6f &&
                                sig.alto <= t.alto * 1.3f &&
                                (kotlin.math.abs(sig.x - t.x) < 0.08f || kotlin.math.abs(sig.x + sig.ancho / 2 - t.x - t.ancho / 2) < 0.06f)
                            val titulo = sinPuesto(t.texto)
                            val artista = if (conArtista) sinPuesto(sig!!.texto) else ""
                            if (titulo.length in 1..80) {
                                val k = Biblioteca.normal(titulo) + "|" + Biblioteca.normal(Biblioteca.principal(artista))
                                canciones.putIfAbsent(k, CancionGusto(titulo, artista, fuente))
                                if (t.texto.trimEnd().endsWith("...") || t.texto.trimEnd().endsWith("…") || t.x + t.ancho >= 0.97f)
                                    cortados += "c|" + Biblioteca.normal(titulo)
                            }
                            i += if (conArtista) 2 else 1
                        }
                    }
                }
            }
        }
        // las de los nombres en grande, uno debajo de otro (el Recap de YouTube Music): sin puestos escritos, así que
        // el puesto sale del primero que ya se sabe (los de antes pueden estar tapados); los cortados por el borde
        // («TAME IM…») se completan con lo ya leído o, al comprobar, con YouTube Music
        for ((lineas, deLaCaptura) in grandes) {
            val nombres = lineas.filter { l ->
                val t = l.texto.trim()
                l.alto >= 0.06f && '?' !in t && !RUIDO.matches(t) && !CAB_OTRA.containsMatchIn(t) && !esSoloNumero(t) &&
                    t.count { it.isLetter() } >= 3 && t.count { it.isLetter() || it == ' ' || it == '.' || it == '$' } >= t.length * 0.8 &&
                    t.split(' ').size <= 5
            }
            if (nombres.size < 3) continue
            val vistos = nombres.map { l ->
                val t = l.texto.trim()
                val k = Biblioteca.normal(t)
                val corto = l.x + l.ancho >= 0.97f || l.x <= 0.015f
                // la última letra de uno cortado no es de fiar (media letra)
                val conocido = artistas.values.firstOrNull { a ->
                    val n = Biblioteca.normal(a.nombre)
                    n == k || (corto && k.length >= 5 && n.startsWith(k.dropLast(1).trim()))
                }
                // en mayúsculas por el diseño («BAD BUNNY»): escrito normal, hasta que YouTube Music diga cómo es
                val bonito = if (t == t.uppercase() && t.any { it.isLetter() }) t.lowercase().split(' ').joinToString(" ") { w -> w.replaceFirstChar { it.uppercase() } } else t
                Triple(conocido?.nombre ?: bonito, corto && conocido == null, conocido)
            }
            // de qué app es (si la captura no lo dice: la que tiene más de estos nombres en su lista) y el puesto, del
            // primero que ya está en la lista de esa app
            val conocidos = vistos.mapNotNull { it.third?.let { a -> Biblioteca.normal(a.nombre) } }
            val fuente = if (deLaCaptura != "Tus capturas") deLaCaptura else puestos.keys.map { it.substringBeforeLast('|') }.distinct()
                .maxByOrNull { f -> conocidos.count { k -> "$f|$k" in puestos } }?.takeIf { f -> conocidos.any { k -> "$f|$k" in puestos } } ?: deLaCaptura
            val desplazado = vistos.withIndex().firstNotNullOfOrNull { (i, v) ->
                v.third?.let { puestos["$fuente|" + Biblioteca.normal(it.nombre)] }?.let { it - (i + 1) }
            } ?: 0
            vistos.forEachIndexed { i, (nombre, corto, _) ->
                if (corto && Biblioteca.normal(nombre).length < 5) return@forEachIndexed
                val puesto = (i + 1 + desplazado).coerceAtLeast(1)
                val p = (1.0 - (puesto - 1) * 0.05).coerceAtLeast(0.55)
                val k = Biblioteca.normal(nombre)
                val antes = artistas[k]
                artistas[k] = antes?.copy(peso = max(antes.peso, p)) ?: ArtistaGusto(nombre, p, fuente)
                if (corto) cortados += nombre
            }
        }
        return Leidos(artistas.values.toList(), canciones.values.toList(), ondas.toList(), cortados = cortados)
    }

    /** Un título leído al que el lector se ha comido una palabra («What Did Miss?» y «What Did I Miss?»). */
    private fun casiIgual(leido: String, titulo: String): Boolean {
        val a = Biblioteca.normal(leido).split(' ').filter { it.isNotEmpty() }
        val b = Biblioteca.normal(titulo).split(' ').filter { it.isNotEmpty() }
        return a.size >= 2 && b.containsAll(a) && b.size - a.size <= 1
    }

    private fun sinPuesto(t: String) = t.replace(PUESTO, "").trim().trimEnd('.', '…').trim()

    private fun esSoloNumero(t: String) = Regex("""^[\d\s:.,%#+\-]+$""").matches(t.trim())

    /**
     * Con internet: cada artista con su nombre de YouTube Music («Milo j» → «Milo J»; los que no salen, a dudosos) y a
     * cada canción sin artista, el suyo si es de uno de los artistas leídos o de los tuyos.
     */
    suspend fun comprobar(l: Leidos): Leidos = withContext(Dispatchers.IO) {
        if (!Red.disponible) return@withContext l
        fun junto(s: String) = Biblioteca.normal(s).replace(" ", "")
        val dudosos = HashSet<String>()
        // de 4 en 4; si YouTube falla varias veces seguidas (sin internet, o frena por pedirle mucho), se deja: lo
        // leído se queda como está
        val turnos = Semaphore(4)
        val fallos = java.util.concurrent.atomic.AtomicInteger(0)
        suspend fun <T> pedir(f: suspend () -> T): T? {
            if (fallos.get() >= 3) return null
            return turnos.withPermit {
                if (fallos.get() >= 3) null
                else runCatching { f() }.onSuccess { fallos.set(0) }.onFailure { fallos.incrementAndGet() }.getOrNull()
            }
        }
        val buenos = coroutineScope { l.artistas.map { a -> async {
            val corto = a.nombre in l.cortados
            val k = Biblioteca.normal(a.nombre)
            val r = pedir { Red.buscar(a.nombre, TipoRed.Artistas).artistas }
            val bueno = r?.firstOrNull { Biblioteca.normal(it.nombre) == k }
                // «Miloj» (el lector juntó «Milo j») → Milo J
                ?: r?.take(3)?.firstOrNull { junto(it.nombre) == junto(a.nombre) }
                // «EMPIRE OF THE…» → Empire of the Sun, «COSMO SH…» → Cosmo Sheldrake (mejor uno que siga todo lo leído;
                // si no, sin la última letra, que puede ser media)
                ?: if (corto && k.length >= 5) r?.take(4)?.let { l ->
                    l.firstOrNull { val n = Biblioteca.normal(it.nombre); n.length > k.length && n.startsWith(k) }
                        ?: l.firstOrNull { val n = Biblioteca.normal(it.nombre); n.length > k.length && n.startsWith(k.dropLast(1).trim()) }
                } else null
            // cortado y sin artista que siga lo leído: entre las canciones («COSMO SH» → las de Cosmo Sheldrake)
            val deCanciones = if (bueno == null && r != null && corto && k.length >= 5) {
                pedir { Red.buscar(a.nombre, TipoRed.Canciones).canciones }.orEmpty().take(6).flatMap { artistasDe(it.artista) }.let { l ->
                    l.firstOrNull { val n = Biblioteca.normal(it); n.length > k.length && n.startsWith(k) }
                        ?: l.firstOrNull { val n = Biblioteca.normal(it); n.length > k.length && n.startsWith(k.dropLast(1).trim()) }
                }
            } else null
            when {
                bueno != null -> a.copy(nombre = bueno.nombre) to true
                deCanciones != null -> a.copy(nombre = deCanciones) to true
                else -> a to (r == null)
            }
        } }.awaitAll() }
        // los que han quedado iguales («Milo j», «Miloj», «MILO J»), juntos: el nombre bueno y el peso mayor (algo más
        // si salen en dos apps)
        val juntos = LinkedHashMap<String, Pair<ArtistaGusto, Boolean>>()
        for ((a, bien) in buenos) {
            val k = junto(a.nombre)
            val antes = juntos[k]
            juntos[k] = if (antes == null) a to bien else {
                val (b, bienB) = antes
                val nombre = if (bienB || !bien) b.nombre else a.nombre
                val peso = min(1.0, max(a.peso, b.peso) + if (a.fuente != b.fuente) 0.05 else 0.0)
                val fuente = if (a.fuente != b.fuente && a.fuente.isNotBlank() && b.fuente.isNotBlank()) "${b.fuente} y ${a.fuente}" else b.fuente
                b.copy(nombre = nombre, peso = peso, fuente = fuente) to (bien || bienB)
            }
        }
        val artistas = juntos.values.map { (a, bien) -> if (!bien) dudosos += a.nombre; a }
        val conocidos = (artistas.map { Biblioteca.normal(it.nombre) } + ranking().take(40).map { Biblioteca.normal(it.first) }).toSet()
        val canciones = coroutineScope { l.canciones.map { c -> async {
            if (c.artista.isNotBlank()) {
                val r = pedir { Red.cancionPara(c.titulo, c.artista) }
                if (r != null && Biblioteca.normal(r.titulo).startsWith(Biblioteca.normal(c.titulo).take(4))) c.copy(titulo = r.titulo) else c
            } else {
                val kt = Biblioteca.normal(c.titulo)
                val corto = "c|$kt" in l.cortados
                val r = (pedir { Red.buscar(c.titulo, TipoRed.Canciones).canciones } ?: emptyList()).take(6)
                val de = r.firstOrNull { s -> artistasDe(s.artista).any { Biblioteca.normal(it) in conocidos } && Biblioteca.normal(s.titulo).startsWith(kt.take(4)) }
                    // si no es de nadie que conozcas: la primera o la segunda que salen, si se llaman igual (o empiezan
                    // igual, si estaba cortado): lo de un Wrapped es lo que más suena, sale arriba
                    ?: r.take(2).firstOrNull { s -> Biblioteca.normal(s.titulo) == kt || casiIgual(kt, s.titulo) }
                    ?: if (corto && kt.length >= 6) r.take(4).firstOrNull { s -> Biblioteca.normal(s.titulo).startsWith(kt) } else null
                if (de != null) c.copy(titulo = de.titulo, artista = de.artista) else c
            }
        } }.awaitAll() }
        // sin respuesta de YouTube: nada a dudosos (no es que no existan)
        l.copy(artistas = artistas, canciones = canciones, dudosos = if (fallos.get() >= 3) emptySet() else dudosos)
    }
}
