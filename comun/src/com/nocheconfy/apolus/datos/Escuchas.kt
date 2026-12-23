// Lo que has escuchado: cuántas veces suena cada canción, cuándo fue la última y cuánto tiempo llevas en total. Sale
// de aquí «Eco» (lo último), «Olimpo» (lo que más) y el tiempo de «Tú».
//
// Con aparatos enlazados (ver Enlace), cada uno apunta solo lo suyo y pasa a los demás una copia entera con un número
// de versión que sube cada vez que cambia: quien recibe una versión más nueva de un aparato la cambia por la que tenía.
// Así nada se cuenta dos veces aunque llegue repetido o por otro camino (móvil → PC → tablet). Lo que ves es la suma de
// todos; las canciones de otro aparato se juntan con las tuyas por su vídeo de YouTube o por título y artista.
package com.nocheconfy.apolus.datos

import com.nocheconfy.apolus.plataforma.Contexto
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject
import java.io.File

data class Escucha(val veces: Int, val ultima: Long, val ms: Long)

object Escuchas {
    private val _datos = MutableStateFlow<Map<Long, Escucha>>(emptyMap())
    val datos: StateFlow<Map<Long, Escucha>> = _datos.asStateFlow()

    private val _total = MutableStateFlow(0L)
    val totalMs: StateFlow<Long> = _total.asStateFlow()

    /** Sube cada vez que cambia lo de este aparato (el Enlace lo manda a los demás). */
    private val _version = MutableStateFlow(0L)
    val version: StateFlow<Long> = _version.asStateFlow()

    /** Una canción apuntada, con lo justo para reconocerla en otro aparato (las de internet, con su portada [p] y lo
     *  que dura [d], para poder enseñarlas allí aunque no las conozca). */
    private data class Entrada(val n: Int, val u: Long, val ms: Long, val t: String, val a: String, val r: String?,
                               val p: String? = null, val d: Long = 0)

    /** Lo escuchado fuera de Apolus (Spotify), para [ponerDeFuera]. */
    data class DeFuera(val clave: String, val veces: Int, val ultima: Long, val ms: Long, val titulo: String, val artista: String,
                       val red: String? = null, val portada: String? = null, val duracion: Long = 0)

    /** El «aparato» de lo que traes de Spotify (ver Spotify.kt). */
    const val SPOTIFY = "spotify"

    /** Lo de otro aparato, tal como llegó. */
    private data class Ajena(val v: Long, val nombre: String, val total: Long, val canciones: Map<String, Entrada>)

    private var archivo: File? = null
    private var cargado = false
    private var yo = ""
    private val mias = HashMap<Long, Entrada>()
    private var miTotal = 0L
    private val ajenas = LinkedHashMap<String, Ajena>()
    /** cuándo se borró todo por última vez (se pasa a los demás: borrar en uno borra en todos) */
    private var limpieza = 0L

    /** Sube cada vez que cambia lo de los otros aparatos (para no volver a juntarlo si no ha cambiado: ver [juntar]). */
    private var cambioAjenas = 0L
    private var hechoCambio = -1L
    private var hechoCon: List<Cancion>? = null
    private var hechoSpotify = false
    /** Lo de los otros aparatos ya juntado con tus canciones, y su tiempo. */
    private var deOtros: Map<Long, Escucha> = emptyMap()
    private var totalOtros = 0L

    @Synchronized
    fun cargar(ctx: Contexto) {
        if (cargado) return
        cargado = true
        yo = EsteAparato.id(ctx)
        Diario.cargar(File(ctx.filesDir, "diario"))
        val f = File(ctx.filesDir, "escuchas.json").also { archivo = it }
        if (!f.exists()) return
        try {
            leer(JSONObject(f.readText()))
            juntar()
        } catch (e: Exception) {
            // un archivo roto no tumba la app: se empieza de cero
        }
        // la foto de cómo empezó el año, para la Odisea (la primera vez de cada año)
        runCatching { Odisea.alCargar(File(ctx.filesDir, "odisea")) }
    }

    /** Lo escuchado en Apolus de una canción (sumando tus aparatos), para la Odisea. */
    data class Suma(val titulo: String, val artista: String, val red: String?, val portada: String?, val duracion: Long,
                    val veces: Int, val ms: Long)

    /**
     * Lo escuchado en Apolus, por canción (Biblioteca.mismaCancion): lo de este aparato y lo de tus otros aparatos
     * enlazados, sin lo traído de Spotify. Con lo que trae cada una (título, artista, vídeo, portada), aunque aquí no la
     * tengas.
     */
    @Synchronized
    fun deApolus(): Map<String, Suma> {
        val m = HashMap<String, Suma>()
        fun sumar(e: Entrada, id: Long?) {
            val c = id?.let { Biblioteca.cancion(it) }
            val t = e.t.ifBlank { c?.titulo.orEmpty() }
            val a = e.a.ifBlank { c?.artista.orEmpty() }
            if (t.isBlank() || (e.n <= 0 && e.ms <= 0)) return
            val k = Biblioteca.mismaCancion(t, a)
            val x = m[k]
            m[k] = if (x == null) Suma(t, a, e.r ?: c?.red, e.p, e.d, e.n, e.ms)
            else x.copy(red = x.red ?: e.r, portada = x.portada ?: e.p, duracion = maxOf(x.duracion, e.d), veces = x.veces + e.n, ms = x.ms + e.ms)
        }
        for ((id, e) in mias) sumar(e, id)
        for ((quien, a) in ajenas) if (quien != SPOTIFY) for (e in a.canciones.values) sumar(e, null)
        return m
    }

    private fun entrada(o: JSONObject, def: Entrada? = null) = Entrada(
        o.optInt("n"), o.optLong("u"), o.optLong("ms"),
        o.optString("t").ifBlank { o.optString("titulo") }.ifBlank { def?.t ?: "" },
        o.optString("a").ifBlank { o.optString("artista") }.ifBlank { def?.a ?: "" },
        o.optString("r").ifBlank { o.optString("red") }.takeIf { it.isNotBlank() } ?: def?.r,
        o.optString("p").takeIf { it.isNotBlank() } ?: def?.p, o.optLong("d").takeIf { it > 0 } ?: def?.d ?: 0,
    )

    private fun tabla(o: JSONObject?): Map<String, Entrada> {
        o ?: return emptyMap()
        val m = HashMap<String, Entrada>()
        for (k in o.keys()) o.optJSONObject(k)?.let { m[k] = entrada(it) }
        return m
    }

    /** Lee las tres formas en que se ha guardado: la de ahora, la de la beta (por «origenes») y la primera. */
    private fun leer(j: JSONObject) {
        mias.clear(); ajenas.clear()
        cambioAjenas++
        limpieza = j.optLong("limpieza")
        when {
            j.optInt("formato") >= 2 -> {
                _version.value = j.optLong("v")
                miTotal = j.optLong("total")
                for ((k, e) in tabla(j.optJSONObject("canciones"))) k.toLongOrNull()?.let { mias[it] = e }
                j.optJSONObject("ajenas")?.let { a ->
                    for (id in a.keys()) {
                        if (id == yo) continue
                        val o = a.optJSONObject(id) ?: continue
                        ajenas[id] = Ajena(o.optLong("v"), o.optString("nombre"), o.optLong("total"), tabla(o.optJSONObject("canciones")))
                    }
                }
            }
            j.has("origenes") -> {
                val os = j.getJSONObject("origenes")
                for (id in os.keys()) {
                    val o = os.optJSONObject(id) ?: continue
                    if (id == yo) {
                        miTotal = o.optLong("total")
                        for ((k, e) in tabla(o.optJSONObject("canciones"))) k.toLongOrNull()?.let { mias[it] = e }
                    } else ajenas[id] = Ajena(0, "", o.optLong("total"), tabla(o.optJSONObject("canciones")))
                }
                // la beta guardaba también la suma: si no estaba lo de este aparato, la suma es lo suyo
                if (!os.has(yo) && ajenas.isEmpty()) {
                    miTotal = j.optLong("total")
                    for ((k, e) in tabla(j.optJSONObject("canciones"))) k.toLongOrNull()?.let { mias[it] = e }
                }
            }
            else -> {
                miTotal = j.optLong("total")
                for ((k, e) in tabla(j.optJSONObject("canciones"))) k.toLongOrNull()?.let { mias[it] = e }
            }
        }
    }

    /** Suma [ms] escuchados de la canción [id]; con [unaVez], cuenta otra escucha. */
    @Synchronized
    fun sumar(id: Long, ms: Long, unaVez: Boolean) {
        if (ms <= 0 && !unaVez) return
        if (!Op.registrarEscuchas.v) return
        val c = Biblioteca.cancion(id)
        val antes = mias[id]
        Diario.apuntar(id, c, ms, unaVez, c?.titulo ?: antes?.t ?: "", c?.artista ?: antes?.a ?: "")
        mias[id] = Entrada(
            (antes?.n ?: 0) + if (unaVez) 1 else 0, System.currentTimeMillis(), (antes?.ms ?: 0) + ms.coerceAtLeast(0),
            c?.titulo ?: antes?.t ?: "", c?.artista ?: antes?.a ?: "", c?.red ?: antes?.r,
            (if (c?.red != null) c.portadaUrl else null) ?: antes?.p, c?.duracion?.takeIf { it > 0 } ?: antes?.d ?: 0,
        )
        miTotal += ms.coerceAtLeast(0)
        _version.value = _version.value + 1
        juntar()
        guardar()
    }

    /** Borra todo lo escuchado (Ajustes › Comportamiento), aquí y en tus aparatos enlazados. */
    @Synchronized
    fun borrar() {
        Diario.borrar()
        Odisea.alBorrar()
        mias.clear(); ajenas.clear()
        cambioAjenas++
        miTotal = 0
        limpieza = System.currentTimeMillis()
        _version.value = _version.value + 1
        juntar()
        guardar()
    }

    /** Para la copia de seguridad. */
    @Synchronized
    fun exportar(): JSONObject = archivoJson()

    /** Lo de una copia de seguridad: sustituye lo de este aparato (lo de los demás vuelve a llegar solo). */
    @Synchronized
    fun importar(j: JSONObject) {
        val antes = _version.value
        leer(j)
        _version.value = maxOf(antes, _version.value) + 1
        juntar()
        guardar()
    }

    // ------------------------------------------------------------ lo de fuera (Spotify)

    /**
     * Lo escuchado en otro sitio ([canciones]; null lo quita): cuenta como un aparato más, así que sale en Olimpo, en
     * «Tú» y en tus mezclas, y llega solo a tus otros aparatos. Su tiempo NO se suma al de Apolus.
     */
    @Synchronized
    fun ponerDeFuera(id: String, nombre: String, canciones: List<DeFuera>?) {
        // quitarlo es dejarlo vacío con una versión nueva: si se borrara sin más, tus otros aparatos lo devolverían
        ajenas[id] = Ajena(maxOf(System.currentTimeMillis(), (ajenas[id]?.v ?: 0) + 1), nombre, 0, canciones.orEmpty().associate { c ->
            c.clave to Entrada(c.veces, c.ultima, c.ms, c.titulo, c.artista, c.red, c.portada, c.duracion)
        })
        cambioAjenas++
        // sube la versión para que el Enlace lo pase a los demás
        _version.value = _version.value + 1
        juntar()
        guardar()
    }

    @Synchronized
    fun hayDeFuera(id: String): Boolean = ajenas[id]?.canciones?.isNotEmpty() == true

    // ------------------------------------------------------------ con otros aparatos

    private fun jsonDe(t: Map<*, Entrada>): JSONObject {
        val o = JSONObject()
        for ((k, e) in t) o.put(k.toString(), JSONObject().put("n", e.n).put("u", e.u).put("ms", e.ms).put("t", e.t).put("a", e.a).apply {
            e.r?.let { put("r", it) }
            e.p?.let { put("p", it) }
            if (e.d > 0) put("d", e.d)
        })
        return o
    }

    /** Todo (lo mío y lo que sé de los demás), para mandarlo a otro aparato. */
    @Synchronized
    fun paraEnlace(nombre: String): JSONObject {
        // lo apuntado antes de esta versión no llevaba título: se completa ahora, para que el otro la reconozca
        for ((id, e) in mias.entries.toList()) if (e.t.isBlank()) Biblioteca.cancion(id)?.let { c ->
            mias[id] = e.copy(t = c.titulo, a = c.artista, r = c.red)
        }
        val todas = JSONObject()
        todas.put(yo, JSONObject().put("v", _version.value).put("nombre", nombre).put("total", miTotal).put("canciones", jsonDe(mias)))
        for ((id, a) in ajenas) todas.put(id, JSONObject().put("v", a.v).put("nombre", a.nombre).put("total", a.total).put("canciones", jsonDe(a.canciones)))
        return JSONObject().put("limpieza", limpieza).put("aparatos", todas)
    }

    /** Junta lo que llega de otro aparato. true si ha cambiado algo (para pasarlo a los demás). */
    @Synchronized
    fun combinar(j: JSONObject): Boolean {
        val suya = j.optLong("limpieza")
        var cambio = false
        if (suya > limpieza) {
            // en otro aparato se borró todo: aquí también
            limpieza = suya
            mias.clear(); ajenas.clear(); miTotal = 0
            cambioAjenas++
            _version.value = _version.value + 1
            cambio = true
        }
        val aparatos = j.optJSONObject("aparatos") ?: JSONObject()
        for (id in aparatos.keys()) {
            if (id == yo) continue
            val o = aparatos.optJSONObject(id) ?: continue
            val v = o.optLong("v")
            val antes = ajenas[id]
            if (antes != null && antes.v >= v) continue
            ajenas[id] = Ajena(v, o.optString("nombre"), o.optLong("total"), tabla(o.optJSONObject("canciones")))
            cambioAjenas++
            cambio = true
        }
        if (cambio) { juntar(); guardar() }
        return cambio
    }

    /**
     * Lo que se ve: lo de este aparato más lo de los demás, con sus canciones juntas con las de aquí. Lo de los demás
     * (recorrer toda tu música para reconocer sus canciones) solo se rehace si ha cambiado algo suyo, tu música u
     * Op.spotifyCuenta: antes se rehacía cada 15 s de música, en el hilo de la ventana, y daba tirones al bajar.
     */
    private fun juntar() {
        val todas = Biblioteca.canciones.value
        val spotify = Op.spotifyCuenta.v
        if (hechoCambio != cambioAjenas || hechoCon !== todas || hechoSpotify != spotify) {
            hechoCambio = cambioAjenas; hechoCon = todas; hechoSpotify = spotify
            juntarOtros(todas, spotify)
        }
        val m = HashMap<Long, Escucha>(deOtros.size + mias.size + 16)
        m.putAll(deOtros)
        for ((id, e) in mias) {
            val a = m[id]
            m[id] = if (a == null) Escucha(e.n, e.u, e.ms) else Escucha(a.veces + e.n, maxOf(a.ultima, e.u), a.ms + e.ms)
        }
        _datos.value = m
        _total.value = miTotal + totalOtros
    }

    private fun juntarOtros(todas: List<Cancion>, spotify: Boolean) {
        val m = HashMap<Long, Escucha>()
        var total = 0L
        if (ajenas.isNotEmpty()) {
            val indice = todas.groupBy { clave(it.titulo, it.artista) }
            // «Hecho para ti (Video Oficial)» de «Latin Mafia» es la misma que «Hecho para ti» de «LATIN MAFIA, Humbe»
            val parecidas = todas.groupBy { Biblioteca.mismaCancion(it.titulo, it.artista) }
            for ((quien, a) in ajenas) {
                // lo de Spotify, solo si quieres que cuente (Op.spotifyCuenta)
                if (quien == SPOTIFY && !spotify) continue
                total += a.total.coerceAtLeast(0)
                for (e in a.canciones.values) {
                    val id = e.r?.let { deInternet(it, e) }
                        ?: indice[clave(e.t, e.a)]?.firstOrNull()?.id
                        ?: parecidas[Biblioteca.mismaCancion(e.t, e.a)]?.firstOrNull()?.id
                        ?: continue  // no la tienes aquí: cuenta en el tiempo total, pero no sale en las listas
                    val x = m[id]
                    m[id] = if (x == null) Escucha(e.n, e.u, e.ms) else Escucha(x.veces + e.n, maxOf(x.ultima, e.u), x.ms + e.ms)
                }
            }
        }
        deOtros = m
        totalOtros = total
    }

    /**
     * El número de una de internet que llega de otro aparato (o de Spotify). Si aquí no se conoce, se enseña con lo que
     * trae (título, artista, portada, duración) para que salga en tus listas y suene por internet igual; sin internet
     * (versión de la tienda), solo cuenta si ya está aquí.
     */
    private fun deInternet(video: String, e: Entrada): Long? {
        val id = EnRed.idDe(video)
        if (Biblioteca.cancion(id) != null) return id
        if (!com.nocheconfy.apolus.red.Red.disponible || e.t.isBlank()) return null
        Enlazadas.poner(Cancion(
            id = id, titulo = e.t, artista = e.a.ifBlank { "Artista desconocido" }, album = "", albumId = EnRed.idDe("a|$video"),
            duracion = e.d, carpeta = "Internet", anadida = 0, pista = 0, tipo = "audio/webm", kbps = 0, red = video,
            portadaUrl = e.p ?: "https://i.ytimg.com/vi/$video/hqdefault.jpg",
        ))
        return id
    }

    /** Cada canción una sola vez, para las listas (Eco, Olimpo, «Tú», las mezclas): las versiones de la misma (el vídeo
     *  y el audio de YouTube, la tuya y la de internet…) se suman, y se enseña la que más has puesto. */
    fun porCancion(m: Map<Long, Escucha> = datos.value): List<Pair<Cancion, Escucha>> {
        // Inicio, la barra de la izquierda, «Tú», las mezclas… lo piden a la vez con lo mismo: se hace una vez
        val todas = Biblioteca.canciones.value
        porCancionDe?.let { (mm, t, r) -> if (mm === m && t === todas) return r }
        val r = agrupar(m)
        porCancionDe = Triple(m, todas, r)
        return r
    }

    @Volatile private var porCancionDe: Triple<Map<Long, Escucha>, List<Cancion>, List<Pair<Cancion, Escucha>>>? = null

    /**
     * Tus artistas de más a menos escuchado (lo que llevas oído de cada uno), con la canción que más pones de cada uno
     * (para su foto). «Milo J» y «MILO J» son el mismo: se juntan, con el nombre con el que más lo escuchas.
     */
    fun porArtista(l: List<Pair<Cancion, Escucha>>): List<Triple<String, Long, Cancion>> =
        l.filter { it.first.artistaPrincipal.isNotBlank() }.groupBy { Biblioteca.normal(it.first.artistaPrincipal) }.values
            .map { g ->
                val nombre = g.groupBy { it.first.artistaPrincipal }.maxBy { (_, x) -> x.sumOf { it.second.ms } }.key
                Triple(nombre, g.sumOf { it.second.ms }, g.maxBy { it.second.veces }.first)
            }
            .filter { it.second > 0 }.sortedByDescending { it.second }

    private fun agrupar(m: Map<Long, Escucha>): List<Pair<Cancion, Escucha>> {
        val grupos = LinkedHashMap<String, MutableList<Pair<Cancion, Escucha>>>()
        for ((id, e) in m) {
            val c = Biblioteca.cancion(id) ?: continue
            grupos.getOrPut(Biblioteca.mismaCancion(c.titulo, c.artista)) { ArrayList(1) }.add(c to e)
        }
        return grupos.values.map { g ->
            if (g.size == 1) g[0]
            else g.maxWith(compareBy<Pair<Cancion, Escucha>> { it.second.veces }.thenBy { it.second.ms }.thenBy { it.first.id }).first to
                Escucha(g.sumOf { it.second.veces }, g.maxOf { it.second.ultima }, g.sumOf { it.second.ms })
        }
    }

    /** Lo último que has escuchado, cada canción una vez. */
    fun eco(m: Map<Long, Escucha> = datos.value, cuantas: Int = 40): List<Cancion> =
        porCancion(m).sortedByDescending { it.second.ultima }.take(cuantas).map { it.first }

    /** Lo que más has escuchado, cada canción una vez (las versiones de la misma suman juntas). */
    fun olimpo(m: Map<Long, Escucha> = datos.value, cuantas: Int = 50): List<Cancion> =
        porCancion(m).filter { it.second.veces > 0 }
            .sortedWith(compareByDescending<Pair<Cancion, Escucha>> { it.second.veces }.thenByDescending { it.second.ms })
            .take(cuantas).map { it.first }

    /** Al cambiar tu música (las de otro aparato que antes no estaban aquí ya pueden juntarse). */
    @Synchronized
    fun rehacer() { if (ajenas.isNotEmpty()) { cambioAjenas++; juntar() } }

    private fun clave(t: String, a: String) = Biblioteca.normal(t) + "|" + Biblioteca.normal(Biblioteca.principal(a))

    private fun archivoJson(): JSONObject = archivoJson(mias, ajenas, _version.value, miTotal, limpieza)

    private fun archivoJson(mias: Map<Long, Entrada>, ajenas: Map<String, Ajena>, v: Long, total: Long, limpieza: Long): JSONObject {
        val aj = JSONObject()
        for ((id, a) in ajenas) aj.put(id, JSONObject().put("v", a.v).put("nombre", a.nombre).put("total", a.total).put("canciones", jsonDe(a.canciones)))
        return JSONObject().put("formato", 2).put("v", v).put("total", total).put("canciones", jsonDe(mias))
            .put("ajenas", aj).put("limpieza", limpieza)
    }

    /** Se guarda en segundo plano (ver Guardado): aquí se apunta cada 15 s mientras suena la música. */
    private fun guardar() {
        if (archivo == null) return
        Guardado.hacer("escuchas") {
            // una foto de lo de ahora (rápida) y el archivo se hace fuera, sin parar a quien apunte entretanto
            val (f, foto) = synchronized(this) {
                val f = archivo ?: return@hacer
                f to Triple(HashMap(mias), LinkedHashMap(ajenas), longArrayOf(_version.value, miTotal, limpieza))
            }
            val (m, a, n) = foto
            val tmp = File(f.parentFile, "escuchas.json.tmp")
            tmp.writeText(archivoJson(m, a, n[0], n[1], n[2]).toString())
            reemplazar(tmp, f)
        }
    }
}
