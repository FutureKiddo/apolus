// Las filas de Buscar antes de escribir nada, como las de Netflix: «Porque escuchaste «X»» (la mezcla de YouTube Music
// que sale de lo que más escuchas estos días), «En tendencia en España» (la lista pública de Apple Music, buscada en
// YouTube Music) y «Descubre más de» tu artista. Sin internet (o en la versión de la tienda), «Porque escuchaste» se
// hace con tu biblioteca.
//
// Se guardan (filesDir/descubrir.json) para que Buscar abra con ellas al instante; se rehacen cada 6 h o cuando cambia
// lo que más escuchas.
package com.nocheconfy.apolus.datos

import com.nocheconfy.apolus.plataforma.Contexto
import com.nocheconfy.apolus.red.Red
import com.nocheconfy.apolus.red.TipoRed
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Locale
import kotlin.math.pow

object Descubrir {
    data class Fila(
        val clave: String, val kicker: String, val titulo: String, val canciones: List<Cancion>,
        /** la página de la lista va con la foto redonda (la de un artista) */
        val circular: Boolean = false,
    )

    /** Una fila que aún se está haciendo (para enseñar su sitio mientras tanto). */
    data class Pendiente(val clave: String, val kicker: String, val titulo: String)

    private const val VIDA = 6 * 3600_000L

    private val _filas = MutableStateFlow<List<Fila>>(emptyList())
    val filas: StateFlow<List<Fila>> = _filas.asStateFlow()
    private val _pendientes = MutableStateFlow<List<Pendiente>>(emptyList())
    val pendientes: StateFlow<List<Pendiente>> = _pendientes.asStateFlow()

    private var archivo: File? = null
    private var hecho = 0L
    private var semillasDe = ""
    private val cerrojo = Mutex()
    private val ambito = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + Dispatchers.Default)

    /** Lee las guardadas y, por detrás, las rehace si toca (sigue aunque salgas de Buscar). */
    fun pedir(ctx: Contexto, forzar: Boolean = false) {
        cargar(ctx)
        ambito.launch { refrescar(forzar) }
    }

    fun cargar(ctx: Contexto) {
        if (archivo != null) return
        val f = File(ctx.filesDir, "descubrir.json")
        archivo = f
        if (!f.exists()) return
        runCatching {
            val j = JSONObject(f.readText())
            hecho = j.optLong("hecho")
            j.optJSONObject("buscadas")?.let { b -> for (k in b.keys()) EnRed.leer(b.getJSONObject(k))?.let { buscadas[k] = it } }
            semillasDe = j.optString("semillas")
            val a = j.getJSONArray("filas")
            _filas.value = (0 until a.length()).mapNotNull { i ->
                val o = a.getJSONObject(i)
                val cs = o.getJSONArray("c")
                val canciones = (0 until cs.length()).mapNotNull { k ->
                    val x = cs.getJSONObject(k)
                    if (x.has("l")) Biblioteca.cancion(x.getLong("l")) else EnRed.leer(x)
                }
                if (canciones.size < 3) null
                else Fila(o.getString("clave"), o.getString("k"), o.getString("t"), canciones, o.optBoolean("o"))
            }
        }
    }

    /**
     * Rehace las filas si son de hace más de 6 h o si ha cambiado lo que más escuchas ([forzar]: siempre). Cada fila
     * sale en cuanto está; las que fallan (sin internet) se quedan como estaban.
     */
    suspend fun refrescar(forzar: Boolean = false) = cerrojo.withLock {
        val semillas = semillas()
        val artista = artistaTop()
        val firma = (semillas.map { it.id } + listOfNotNull(artista)).joinToString("|")
        if (!forzar && _filas.value.isNotEmpty() && firma == semillasDe && System.currentTimeMillis() - hecho < VIDA) return@withLock
        if (semillas.isEmpty() && !Red.disponible) { _filas.value = emptyList(); return@withLock }

        val pais = Locale.getDefault().country.ifBlank { "ES" }
        val nombrePais = Locale("", pais).getDisplayCountry(Locale("es")).replaceFirstChar { it.uppercase() }
        val plan = buildList {
            semillas.getOrNull(0)?.let { add(Pendiente("porque-0", "Porque escuchaste", it.titulo)) }
            if (Red.disponible) add(Pendiente("tendencia", "En tendencia en", nombrePais))
            if (Red.disponible && artista != null) add(Pendiente("artista", "Descubre más de", artista))
            semillas.getOrNull(1)?.let { add(Pendiente("porque-1", "Porque escuchaste", it.titulo)) }
        }
        val viejas = _filas.value.associateBy { it.clave }
        _pendientes.value = plan.filter { p -> viejas[p.clave]?.titulo != p.titulo }
        val hechas = LinkedHashMap<String, Fila>()
        fun publicar() {
            _filas.value = plan.mapNotNull { p -> hechas[p.clave] ?: viejas[p.clave]?.takeIf { it.titulo == p.titulo } }
            _pendientes.value = _pendientes.value.filter { it.clave !in hechas }
        }
        for (p in plan) {
            val canciones = runCatching {
                when (p.clave) {
                    "porque-0" -> porque(semillas[0])
                    "porque-1" -> porque(semillas[1])
                    "tendencia" -> tendencias(pais)
                    else -> masDe(artista!!)
                }
            }.onFailure { System.err.println("Descubrir ${p.clave}: $it") }.getOrDefault(emptyList())
            if (canciones.size < 3) System.err.println("Descubrir ${p.clave}: solo ${canciones.size}")
            if (canciones.size >= 3) {
                EnRed.recordar(canciones)
                hechas[p.clave] = Fila(p.clave, p.kicker, p.titulo, canciones.take(30), circular = p.clave == "artista")
            }
            publicar()
        }
        _pendientes.value = emptyList()
        if (hechas.isNotEmpty()) {
            hecho = System.currentTimeMillis()
            semillasDe = firma
            guardar()
        }
    }

    /** canciones de fuera (Apple) ya buscadas en YouTube Music: «título|artista» → la canción (para no buscarlas cada vez) */
    private val buscadas = HashMap<String, Cancion>()

    /** Lo que más suena en tu país, cada canción buscada en YouTube Music (3 a la vez; las ya buscadas, de memoria). */
    private suspend fun tendencias(pais: String): List<Cancion> {
        val pedidas = Red.tendencias(pais)
        val turno = kotlinx.coroutines.sync.Semaphore(3)
        return kotlinx.coroutines.coroutineScope {
            pedidas.map { p ->
                async {
                    val clave = Biblioteca.normal(p.titulo) + "|" + Biblioteca.normal(p.artista)
                    synchronized(buscadas) { buscadas[clave] } ?: turno.withPermit {
                        runCatching { Red.cancionPara(p.titulo, p.artista) }.getOrNull()?.let { c -> c.copy(portadaUrl = p.portada ?: c.portadaUrl) }
                            ?.also { synchronized(buscadas) { buscadas[clave] = it } }
                    }
                }
            }.awaitAll().filterNotNull().distinctBy { it.id }
        }
    }

    /** Lo que más has escuchado estos días: los minutos y las veces cuentan, y lo de hoy pesa más (2 de artistas distintos). */
    private fun semillas(): List<Cancion> {
        val ahora = System.currentTimeMillis()
        val orden = Escuchas.datos.value.entries.mapNotNull { (id, e) ->
            Biblioteca.cancion(id)?.let { c -> c to (e.veces + e.ms / 180_000.0) * 0.5.pow((ahora - e.ultima) / (5 * 86_400_000.0)) }
        }.sortedByDescending { it.second }.map { it.first }
        val elegidas = mutableListOf<Cancion>()
        for (c in orden) {
            if (elegidas.none { it.artistaPrincipal == c.artistaPrincipal }) elegidas += c
            if (elegidas.size == 2) break
        }
        return elegidas
    }

    /** El artista que más minutos llevas escuchando. */
    private fun artistaTop(): String? {
        val porMs = HashMap<String, Long>()
        for ((id, e) in Escuchas.datos.value) Biblioteca.cancion(id)?.let { porMs[it.artistaPrincipal] = (porMs[it.artistaPrincipal] ?: 0) + e.ms }
        return porMs.maxByOrNull { it.value }?.key
    }

    /** «Porque escuchaste»: su mezcla de YouTube Music; sin internet, lo de su artista y lo que más escuchas de tu biblioteca. */
    private suspend fun porque(s: Cancion): List<Cancion> {
        if (Red.disponible) {
            val video = s.red ?: Red.cancionPara(s.titulo, s.artista)?.red
            if (video != null) {
                val mezcla = runCatching { Red.mezcla(video) }.getOrDefault(emptyList())
                    .filter { Biblioteca.normal(it.titulo) != Biblioteca.normal(s.titulo) }
                if (mezcla.size >= 4) return mezcla
            }
        }
        return withContext(Dispatchers.Default) {
            val todas = Biblioteca.canciones.value
            val suyas = todas.filter { it.artistaPrincipal == s.artistaPrincipal && it.id != s.id }.shuffled()
            val tuyas = Escuchas.datos.value.entries.sortedByDescending { it.value.ms }
                .mapNotNull { Biblioteca.cancion(it.key) }.filter { it.id != s.id && it.artistaPrincipal != s.artistaPrincipal }
            (suyas.take(12) + tuyas.take(14)).distinctBy { it.id }.shuffled(java.util.Random(s.id))
        }
    }

    /** Canciones de tu artista en YouTube Music que no tienes. */
    private suspend fun masDe(artista: String): List<Cancion> {
        val tuyas = Biblioteca.canciones.value.filter { it.artistaPrincipal == artista }.map { Biblioteca.normal(it.titulo) }.toSet()
        val quien = Biblioteca.normal(artista)
        return Red.buscar(artista, TipoRed.Canciones).canciones
            .filter { Biblioteca.normal(it.artista).contains(quien) && Biblioteca.normal(it.titulo) !in tuyas }
    }

    private fun guardar() {
        val f = archivo ?: return
        val memoria = JSONObject().apply { synchronized(buscadas) { for ((k, c) in buscadas.entries.toList().takeLast(300)) put(k, EnRed.json(c)) } }
        val j = JSONObject().put("hecho", hecho).put("semillas", semillasDe).put("buscadas", memoria).put("filas", JSONArray().apply {
            for (fila in _filas.value) put(JSONObject().put("clave", fila.clave).put("k", fila.kicker).put("t", fila.titulo).put("o", fila.circular)
                .put("c", JSONArray().apply { for (c in fila.canciones) put(if (c.red != null) EnRed.json(c) else JSONObject().put("l", c.id)) }))
        })
        runCatching {
            val tmp = File(f.parentFile, "descubrir.json.tmp")
            tmp.writeText(j.toString())
            reemplazar(tmp, f)
        }
    }
}
