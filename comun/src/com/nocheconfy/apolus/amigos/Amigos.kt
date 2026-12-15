// Amigos: tu perfil (nombre y código de 6 letras), tus amigos, lo que escuchan ahora y lo que más escuchan.
//
// - Lo que suena aquí se publica unos segundos después de cambiar (si pasas canciones deprisa, solo la última) y
//   solo con «Compartir lo que escucho» encendido. Lo llama quien hace sonar la música: el servicio en el móvil, el
//   mando en el PC (Amigos.alSonar / Amigos.seguir).
// - Tu resumen (minutos, tus artistas, las que más pones, lo último) se publica como mucho cada 20 minutos.
// - Las canciones de tu móvil no tienen portada en internet: se busca la de la tienda de Apple (gratis, sin cuenta)
//   para que tus amigos la vean, y se recuerda.
// - Lo último que dijo el servidor se guarda (cajón «amigos») para enseñarlo al momento al abrir.
// - Tu foto (opcional) y las de tus amigos: Fotos.kt.
// - Avisos: cuando alguien te pide amistad o acepta la tuya. Se mira cada pocos minutos mientras Apolus está abierto
//   (o sonando, o en la bandeja del PC) y, en el móvil, también cada cuarto de hora con Apolus cerrado (RevisarAmigos).
package com.nocheconfy.apolus.amigos

import com.nocheconfy.apolus.datos.Biblioteca
import com.nocheconfy.apolus.datos.Cancion
import com.nocheconfy.apolus.datos.EnRed
import com.nocheconfy.apolus.datos.Enlazadas
import com.nocheconfy.apolus.datos.Escuchas
import com.nocheconfy.apolus.musica.EstadoMusica
import com.nocheconfy.apolus.plataforma.Almacen
import com.nocheconfy.apolus.plataforma.Cajon
import com.nocheconfy.apolus.plataforma.Contexto
import com.nocheconfy.apolus.plataforma.Dispositivo
import com.nocheconfy.apolus.red.Red
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/** [foto]: la versión de tu foto (cuándo cambió), o null si no tienes. */
data class Perfil(
    val id: String, val codigo: String, val nombre: String, val color: Int, val compartir: Boolean, val aparatos: Int, val foto: Long? = null,
)

/** Una canción tal como la ve un amigo: título, artista, vídeo de YouTube y portada (si los hay). */
data class Pista(
    val titulo: String, val artista: String, val video: String? = null, val portada: String? = null,
    val duracion: Long = 0, val veces: Int = 0, val cuando: Long = 0,
)

/** Lo que suena: [inicio] = cuándo empezó (ya restado lo que llevaba); [en] = cuándo se publicó (hora del servidor). */
data class Sonando(val pista: Pista, val inicio: Long, val pausa: Boolean, val en: Long) {
    /** Si sigue sonando ahora (no está en pausa y no acabó hace más de 2 minutos). */
    fun vivo(ahora: Long) = !pausa && inicio + pista.duracion + 120_000 > ahora
}

data class ResumenAmigo(
    val minutos: Long, val distintas: Int, val artistas: List<Pair<String, Long>>, val canciones: List<Pista>, val recientes: List<Pista>,
)

data class Amigo(
    val id: String, val nombre: String, val color: Int, val compartir: Boolean, val visto: Long,
    val sonando: Sonando?, val resumen: ResumenAmigo?, val foto: Long? = null,
)

/** [foto]: solo la de quien te pide amistad (la de quien se la has pedido tú no se ve hasta que acepte). */
data class Solicitud(val id: String, val nombre: String, val color: Int, val creada: Long, val foto: Long? = null)

private fun JSONObject.largoONulo(k: String): Long? = if (has(k) && !isNull(k)) optLong(k) else null

/** [desfase]: lo que va la hora del servidor por delante de la de este aparato. */
data class ListaAmigos(
    val amigos: List<Amigo> = emptyList(), val pedidas: List<Solicitud> = emptyList(), val enviadas: List<Solicitud> = emptyList(),
    val desfase: Long = 0,
) {
    fun ahora() = System.currentTimeMillis() + desfase
}

object Amigos {
    /** Si esta copia de Apolus tiene amigos (servidor configurado). */
    val disponible: Boolean get() = Nube.hay

    private val _perfil = MutableStateFlow<Perfil?>(null)
    val perfil: StateFlow<Perfil?> = _perfil.asStateFlow()

    private val _lista = MutableStateFlow(ListaAmigos())
    val lista: StateFlow<ListaAmigos> = _lista.asStateFlow()

    /** Ya se sabe si este aparato tiene perfil (se ha preguntado al servidor, o lo recordaba). */
    private val _sabido = MutableStateFlow(false)
    val sabido: StateFlow<Boolean> = _sabido.asStateFlow()

    /** Lo último que ha fallado al hablar con el servidor («Sin conexión»…), o null. */
    private val _fallo = MutableStateFlow<String?>(null)
    val fallo: StateFlow<String?> = _fallo.asStateFlow()

    private val alcance = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var cajon: Cajon? = null
    private var contexto: Contexto? = null
    @Volatile private var iniciado = false
    @Volatile private var entrado = false
    @Volatile private var simulado = false

    /**
     * Cuándo se vio por última vez la página «Amigos» en pantalla (la pone esa página mientras se pinta; con Apolus en
     * segundo plano deja de pintarse). Mientras se mira no hace falta avisar de nada.
     */
    @Volatile var miradoEn = 0L
    private val mirando: Boolean get() = System.currentTimeMillis() - miradoEn < 15_000

    /**
     * Prepara los amigos con lo guardado y entra en el servidor (si ya los usabas). [ctx]: el de la app (no el de una
     * pantalla), que se queda para los avisos. [fondo]: desde segundo plano, sin abrir Apolus: solo lo guardado.
     */
    fun iniciar(ctx: Contexto, fondo: Boolean = false) {
        if (!disponible) return
        synchronized(this) {
            if (!iniciado) {
                iniciado = true
                preparar(ctx)
            }
            if (fondo || entrado) return
            entrado = true
        }
        // quien nunca ha usado los amigos no tiene perfil: no se entra en el servidor hasta que lo crees
        if (!Nube.tieneSesion) return
        alcance.launch {
            runCatching { entrar() }
            if (_perfil.value != null) {
                runCatching { refrescar() }
                ultimoSonando?.let { (c, t, i) -> publicarSonando(c, t, i) }
                resumenSiToca()
            }
        }
    }

    private fun preparar(ctx: Contexto) {
        contexto = ctx
        Nube.iniciar(ctx)
        Caratulas.iniciar(ctx)
        Fotos.iniciar(ctx)
        val k = Almacen.abrir(ctx, "amigos")
        cajon = k
        // lo de la última vez, al momento
        runCatching { k.texto("yo", "").takeIf { it.isNotEmpty() }?.let { leerYo(JSONObject(it)); _sabido.value = true } }
        runCatching { k.texto("lista", "").takeIf { it.isNotEmpty() }?.let { _lista.value = leerLista(JSONObject(it), 0) } }
        if (!Nube.tieneSesion) {
            _perfil.value = null
            _sabido.value = true
        }
        // mientras Apolus siga abierto (o sonando, o en la bandeja): de vez en cuando, por si alguien te pide amistad
        alcance.launch {
            while (true) {
                delay(3 * 60_000)
                if (_perfil.value != null && !simulado && !mirando) runCatching { refrescar(fondo = true) }
            }
        }
    }

    /** Desde segundo plano (con Apolus cerrado): mira si hay solicitudes nuevas o si te han aceptado, y avisa. */
    suspend fun revisar(ctx: Contexto) {
        iniciar(ctx, fondo = true)
        if (_perfil.value == null || !Nube.tieneSesion) return
        runCatching { refrescar(fondo = true) }
    }

    // ------------------------------------------------------------ tu perfil

    private fun leerYo(j: JSONObject) {
        val p = j.optJSONObject("perfil")
        _perfil.value = p?.let {
            Perfil(it.getString("id"), it.getString("codigo"), it.getString("nombre"), it.optInt("color"), it.optBoolean("compartir", true),
                j.optInt("aparatos", 1), it.largoONulo("foto"))
        }
    }

    private fun guardarYo(texto: String) {
        val j = JSONObject(texto)
        leerYo(j)
        _sabido.value = true
        cajon?.poner("yo", texto)
        if (_perfil.value == null) {
            _lista.value = ListaAmigos()
            cajon?.poner("lista", "")
            cajon?.poner("conocidas", "")
        }
    }

    /** Pregunta al servidor quién es este aparato. */
    suspend fun entrar() = enRed { guardarYo(Nube.rpc("apolus_yo")) }

    suspend fun crear(nombre: String) {
        enRed { guardarYo(Nube.rpc("apolus_crear", JSONObject().put("nombre", nombre.trim()).put("aparato", Dispositivo.nombre))) }
        ultimoSonando?.let { (c, t, i) -> publicarSonando(c, t, i) }
        resumenSiToca(forzar = true)
    }

    suspend fun cambiarNombre(nombre: String) = enRed { guardarYo(Nube.rpc("apolus_cambiar", JSONObject().put("nombre", nombre.trim()))) }

    suspend fun cambiarColor(color: Int) = enRed { guardarYo(Nube.rpc("apolus_cambiar", JSONObject().put("color", color))) }

    suspend fun cambiarCompartir(si: Boolean) {
        enRed { guardarYo(Nube.rpc("apolus_cambiar", JSONObject().put("compartir", si))) }
        if (si) {
            ultimoSonando?.let { (c, t, i) -> publicarSonando(c, t, i) }
            resumenSiToca(forzar = true)
        }
    }

    /** Pone tu foto ([jpeg]: cuadrada, de [Fotos.LADO] px) o la quita (null). */
    suspend fun ponerFoto(jpeg: ByteArray?) {
        val yo = _perfil.value ?: return
        if (simulado) {
            if (jpeg != null) Fotos.simuladas[yo.id] = com.nocheconfy.apolus.plataforma.Imagenes.deBytes(jpeg, Fotos.LADO) ?: return
            else Fotos.simuladas.remove(yo.id)
            _perfil.value = yo.copy(foto = if (jpeg != null) System.currentTimeMillis() else null)
            return
        }
        enRed {
            val texto = Nube.rpc("apolus_poner_foto", JSONObject().put("datos", jpeg?.let { Fotos.base64(it) } ?: JSONObject.NULL))
            val v = JSONObject(texto).optJSONObject("perfil")?.largoONulo("foto")
            // primero la foto, para que al cambiar el perfil ya esté
            if (jpeg != null && v != null) Fotos.guardar(yo.id, v, jpeg) else Fotos.olvidar(yo.id)
            guardarYo(texto)
        }
    }

    /** Un código de 8 letras para usar este perfil en otro aparato tuyo: (código, cuándo caduca). */
    suspend fun codigoAparato(): Pair<String, Long> = enRed {
        val j = JSONObject(Nube.rpc("apolus_codigo_aparato"))
        j.getString("codigo") to j.getLong("caduca")
    }

    /** Este aparato pasa a usar el perfil de otro aparato tuyo. */
    suspend fun unirAparato(codigo: String) {
        enRed {
            val j = JSONObject(Nube.rpc("apolus_unir_aparato", JSONObject().put("codigo", codigo).put("aparato", Dispositivo.nombre)))
            if (!j.optBoolean("ok")) throw FalloNube(j.optString("error", "No se ha podido"))
            guardarYo(j.toString())
        }
        runCatching { refrescar() }
        ultimoSonando?.let { (c, t, i) -> publicarSonando(c, t, i) }
    }

    /** Este aparato deja el perfil ([todo]: se borra el perfil entero, con tus amistades). */
    suspend fun salir(todo: Boolean) = enRed {
        Nube.rpc("apolus_salir", JSONObject().put("todo", todo))
        guardarYo("""{"perfil":null}""")
    }

    // ------------------------------------------------------------ amigos

    /** Pide amistad con un código. Devuelve lo que ha pasado, para decirlo («Solicitud enviada a Hugo»). */
    suspend fun pedir(codigo: String): String = enRed {
        val j = JSONObject(Nube.rpc("apolus_pedir", JSONObject().put("codigo", codigo)))
        if (!j.optBoolean("ok")) throw FalloNube(j.optString("error", "No se ha podido"))
        val nombre = j.optString("nombre")
        if (j.optString("estado") == "amigos") "Ya sois amigos: $nombre" else "Solicitud enviada a $nombre"
    }.also { runCatching { refrescar() } }

    suspend fun responder(id: String, aceptar: Boolean) {
        enRed { Nube.rpc("apolus_responder", JSONObject().put("otro", id).put("aceptar", aceptar)) }
        runCatching { refrescar() }
    }

    suspend fun quitar(id: String) {
        enRed { Nube.rpc("apolus_quitar", JSONObject().put("otro", id)) }
        runCatching { refrescar() }
    }

    /**
     * Vuelve a pedir tus amigos y lo que escuchan (y avisa de lo nuevo). [fondo]: sin que lo estés mirando; así no
     * cuenta como «activo» para tus amigos.
     */
    suspend fun refrescar(fondo: Boolean = false) {
        if (simulado || _perfil.value == null) return
        val nueva = enRed {
            val texto = Nube.rpc("apolus_amigos", if (fondo) JSONObject().put("fondo", true) else JSONObject())
            leerLista(JSONObject(texto), System.currentTimeMillis()).also {
                _lista.value = it
                cajon?.poner("lista", texto)
            }
        }
        avisarNovedades(nueva)
    }

    // ------------------------------------------------------------ avisos

    private val cerrojoAvisos = Any()

    /**
     * Compara con lo que ya se conocía (cajón, «conocidas»: las solicitudes que te han hecho y las que has hecho tú):
     * una solicitud nueva o una tuya que ahora es amistad → aviso. La primera vez solo se apunta.
     */
    private suspend fun avisarNovedades(l: ListaAmigos) {
        val k = cajon ?: return
        val (nuevas, aceptadas) = synchronized(cerrojoAvisos) {
            val antes = k.texto("conocidas", "")
            k.poner("conocidas", JSONObject().put("p", JSONArray(l.pedidas.map { it.id })).put("e", JSONArray(l.enviadas.map { it.id })).toString())
            val j = antes.takeIf { it.isNotEmpty() }?.let { runCatching { JSONObject(it) }.getOrNull() } ?: return
            fun ids(a: JSONArray?) = (0 until (a?.length() ?: 0)).map { a!!.optString(it) }.toSet()
            val p = ids(j.optJSONArray("p"))
            val e = ids(j.optJSONArray("e"))
            l.pedidas.filter { it.id !in p } to l.amigos.filter { it.id in e }
        }
        if (mirando || simulado) return
        val ctx = contexto ?: return
        suspend fun foto(id: String, v: Long?) = v?.let { withTimeoutOrNull(6_000) { Fotos.cargar(id, it) } }
        when (nuevas.size) {
            0 -> {}
            1 -> nuevas[0].let { s ->
                com.nocheconfy.apolus.plataforma.avisoAmigos(ctx, "${s.nombre} te quiere añadir", "Acepta y veréis lo que escucha cada uno",
                    "pedida", foto(s.id, s.foto))
            }
            else -> com.nocheconfy.apolus.plataforma.avisoAmigos(ctx, "${nuevas.size} solicitudes de amistad",
                "${nombres(nuevas.map { it.nombre })} te quieren añadir", "pedida", null)
        }
        for (a in aceptadas) {
            com.nocheconfy.apolus.plataforma.avisoAmigos(ctx, "${a.nombre} te ha aceptado", "Ya sois amigos: mira lo que está escuchando",
                "aceptada-${a.id}", foto(a.id, a.foto))
        }
    }

    private fun nombres(n: List<String>): String = when (n.size) {
        0 -> ""
        1 -> n[0]
        2 -> "${n[0]} y ${n[1]}"
        3 -> "${n[0]}, ${n[1]} y ${n[2]}"
        else -> "${n[0]}, ${n[1]} y ${n.size - 2} más"
    }

    private suspend fun <T> enRed(bloque: () -> T): T = withContext(Dispatchers.IO) {
        try {
            bloque().also { _fallo.value = null }
        } catch (e: FalloNube) {
            _fallo.value = e.message
            throw e
        } catch (e: Exception) {
            _fallo.value = "Algo ha fallado"
            throw FalloNube("Algo ha fallado")
        }
    }

    // ------------------------------------------------------------ leer lo del servidor

    private fun leerLista(j: JSONObject, recibida: Long): ListaAmigos {
        fun solicitudes(a: JSONArray?) = (0 until (a?.length() ?: 0)).mapNotNull { a!!.optJSONObject(it) }.map {
            Solicitud(it.getString("id"), it.optString("nombre"), it.optInt("color"), it.optLong("creada"), it.largoONulo("foto"))
        }
        val amigos = j.optJSONArray("amigos")
        return ListaAmigos(
            amigos = (0 until (amigos?.length() ?: 0)).mapNotNull { amigos!!.optJSONObject(it) }.map { a ->
                Amigo(
                    id = a.getString("id"), nombre = a.optString("nombre"), color = a.optInt("color"), compartir = a.optBoolean("compartir", true),
                    visto = a.optLong("visto"),
                    sonando = a.optJSONObject("sonando")?.let { s ->
                        Sonando(pistaDe(s), s.optLong("i"), s.optBoolean("pausa"), a.optLong("sonando_en"))
                    },
                    resumen = a.optJSONObject("resumen")?.let { r ->
                        val arts = r.optJSONArray("artistas")
                        ResumenAmigo(
                            minutos = r.optLong("min"), distintas = r.optInt("distintas"),
                            artistas = (0 until (arts?.length() ?: 0)).mapNotNull { arts!!.optJSONObject(it) }.map { it.optString("n") to it.optLong("ms") },
                            canciones = pistas(r.optJSONArray("canciones")), recientes = pistas(r.optJSONArray("recientes")),
                        )
                    },
                    foto = a.largoONulo("foto"),
                )
            },
            pedidas = solicitudes(j.optJSONArray("pedidas")),
            enviadas = solicitudes(j.optJSONArray("enviadas")),
            desfase = if (recibida > 0 && j.has("ahora")) j.getLong("ahora") - recibida else _lista.value.desfase,
        )
    }

    private fun pistas(a: JSONArray?) = (0 until (a?.length() ?: 0)).mapNotNull { a!!.optJSONObject(it) }.map { pistaDe(it) }

    private fun pistaDe(o: JSONObject) = Pista(
        titulo = o.optString("t"), artista = o.optString("a"), video = o.optString("r").ifBlank { null },
        portada = o.optString("p").ifBlank { null }, duracion = o.optLong("d"), veces = o.optInt("v"), cuando = o.optLong("u"),
    )

    // ------------------------------------------------------------ publicar lo tuyo

    /** Lo último que ha sonado aquí (canción, sonando, inicio), para publicarlo en cuanto se pueda. */
    @Volatile private var ultimoSonando: Triple<Cancion, Boolean, Long>? = null
    private var publicacion: Job? = null
    private var publicado: String? = null

    /**
     * Lo llama quien hace sonar la música cada vez que cambia la canción, se pone o se pausa. [posicion]: lo que lleva
     * sonado de la canción (ms).
     */
    fun alSonar(c: Cancion?, sonando: Boolean, posicion: Long) {
        if (c == null || !iniciado || simulado) return
        val inicio = System.currentTimeMillis() - posicion.coerceAtLeast(0)
        ultimoSonando = Triple(c, sonando, inicio)
        val p = _perfil.value ?: return
        if (!p.compartir) return
        synchronized(this) {
            publicacion?.cancel()
            publicacion = alcance.launch {
                // al pasar canciones deprisa (o si se para un momento a cargar), solo cuenta la última
                delay(2_500)
                publicarSonando(c, sonando, inicio)
                if (sonando) resumenSiToca()
            }
        }
    }

    /** En el PC: sigue lo que suena en el mando de aquí. */
    fun seguir(estado: StateFlow<EstadoMusica>, posicion: () -> Long) {
        if (!iniciado) return
        alcance.launch {
            estado.map { it.cancion?.id to it.sonando }.distinctUntilChanged().collect {
                val e = estado.value
                alSonar(e.cancion, e.sonando, posicion())
            }
        }
    }

    private suspend fun publicarSonando(c: Cancion, sonando: Boolean, inicio: Long) {
        val p = _perfil.value ?: return
        if (!p.compartir) return
        val firma = "${c.id}|$sonando|${inicio / 5000}"
        if (firma == publicado) return
        val portada = withTimeoutOrNull(4_000) { Caratulas.buscar(c) }
        val datos = pistaJson(c, portada).put("d", c.duracion).put("i", inicio).put("pausa", !sonando)
        runCatching { withContext(Dispatchers.IO) { Nube.rpc("apolus_sonando", JSONObject().put("datos", datos)) } }
            .onSuccess { publicado = firma }
    }

    private fun pistaJson(c: Cancion, portada: String?) = JSONObject().put("t", c.titulo.take(120)).put("a", c.artista.take(120)).apply {
        c.red?.let { put("r", it) }
        portada?.let { put("p", it) }
    }

    @Volatile private var publicandoResumen = false

    /** Publica tu resumen si hace más de 20 minutos del último (o ya, con [forzar]). */
    fun resumenSiToca(forzar: Boolean = false) {
        val p = _perfil.value ?: return
        if (!p.compartir || simulado || publicandoResumen) return
        val ahora = System.currentTimeMillis()
        val ultimo = cajon?.texto("resumenEn", "0")?.toLongOrNull() ?: 0
        if (!forzar && ahora - ultimo < 20 * 60_000) return
        // sin tu biblioteca cargada saldría vacío y taparía el bueno
        if (!Biblioteca.cargada.value || Escuchas.datos.value.isEmpty()) return
        publicandoResumen = true
        alcance.launch {
            try {
                val datos = resumen()
                Nube.rpc("apolus_resumen", JSONObject().put("datos", datos))
                cajon?.poner("resumenEn", "$ahora")
            } catch (_: Exception) {
            } finally {
                publicandoResumen = false
            }
        }
    }

    private suspend fun resumen(): JSONObject {
        val escuchas = Escuchas.datos.value
        val porArtista = HashMap<String, Long>()
        for ((id, e) in escuchas) Biblioteca.cancion(id)?.let { porArtista[it.artistaPrincipal] = (porArtista[it.artistaPrincipal] ?: 0) + e.ms }
        val artistas = porArtista.entries.filter { it.value > 0 }.sortedByDescending { it.value }.take(8)
        val porCancion = Escuchas.porCancion(escuchas).filter { it.second.veces > 0 }
        val top = porCancion.sortedByDescending { it.second.veces }.take(8)
        val recientes = porCancion.sortedByDescending { it.second.ultima }.take(10)
        // las portadas: las de internet ya las tienen; las del móvil se buscan (una vez) en la tienda de Apple
        val portadas = HashMap<Long, String?>()
        withTimeoutOrNull(25_000) { for ((c, _) in top + recientes) if (c.id !in portadas) portadas[c.id] = Caratulas.buscar(c) }
        fun portada(c: Cancion) = portadas[c.id] ?: Caratulas.guardada(c)
        return JSONObject()
            .put("min", Escuchas.totalMs.value / 60_000)
            .put("distintas", porCancion.size)
            .put("artistas", JSONArray(artistas.map { JSONObject().put("n", it.key.take(80)).put("ms", it.value) }))
            .put("canciones", JSONArray(top.map { (c, e) -> pistaJson(c, portada(c)).put("v", e.veces) }))
            .put("recientes", JSONArray(recientes.map { (c, e) -> pistaJson(c, portada(c)).put("u", e.ultima) }))
    }

    // ------------------------------------------------------------ escuchar lo de un amigo

    /** La tuya si la tienes; si no, la de internet (su vídeo, o buscándola). Null si no se puede. */
    suspend fun cancionDe(p: Pista): Cancion? {
        local(p)?.let { return it }
        if (!Red.disponible) return null
        p.video?.let { v ->
            val id = EnRed.idDe(v)
            Biblioteca.cancion(id)?.let { return it }
            return Cancion(
                id = id, titulo = p.titulo, artista = p.artista.ifBlank { "Artista desconocido" }, album = "", albumId = EnRed.idDe("a|$v"),
                duracion = p.duracion, carpeta = "Internet", anadida = 0, pista = 0, tipo = "audio/webm", kbps = 0, red = v,
                portadaUrl = p.portada ?: "https://i.ytimg.com/vi/$v/hqdefault.jpg",
            ).also { Enlazadas.poner(it) }
        }
        return runCatching { Red.cancionPara(p.titulo, p.artista) }.getOrNull()
    }

    @Volatile private var indice: Pair<List<Cancion>, Map<String, Cancion>>? = null

    /** La misma canción en tu biblioteca (de tu móvil o guardada), si la tienes. */
    fun local(p: Pista): Cancion? {
        val todas = Biblioteca.canciones.value
        val i = indice?.takeIf { it.first === todas }?.second
            ?: todas.associateBy { Biblioteca.mismaCancion(it.titulo, it.artista) }.also { indice = todas to it }
        return i[Biblioteca.mismaCancion(p.titulo, p.artista)]
    }

    // ------------------------------------------------------------ para las capturas

    /** Amigos de mentira (para ver la pantalla sin servidor), con canciones de tu biblioteca. */
    fun simular(nombre: String = "Dylan", conPerfil: Boolean = true) {
        simulado = true
        iniciado = true
        entrado = true
        Fotos.simulando = true
        _sabido.value = true
        if (!conPerfil) { _perfil.value = null; return }
        _perfil.value = Perfil("yo", "7LDRR4", nombre, 210, true, 2, foto = 1)
        val todas = Biblioteca.canciones.value.shuffled(java.util.Random(7))
        fun pista(i: Int, veces: Int = 0, cuando: Long = 0) = todas.getOrNull(i)?.let {
            Pista(it.titulo, it.artista, it.red, it.portadaUrl, it.duracion, veces, cuando)
        } ?: Pista("Canción $i", "Artista", duracion = 200_000, veces = veces, cuando = cuando)
        val ahora = System.currentTimeMillis()
        fun resumen(desde: Int) = ResumenAmigo(
            minutos = 4210L + desde * 37, distintas = 312 + desde,
            artistas = (0 until 5).map { todas.getOrNull(desde + it * 3)?.artistaPrincipal.orEmpty().ifBlank { "Artista ${it + 1}" } to (900_000_000L - it * 140_000_000L) }
                .distinctBy { it.first },
            canciones = (0 until 5).map { pista(desde + 10 + it, veces = 48 - it * 7) },
            recientes = (0 until 6).map { pista(desde + 20 + it, cuando = ahora - it * 11 * 60_000L) },
        )
        _lista.value = ListaAmigos(
            amigos = listOf(
                Amigo("a1", "Hugo", 18, true, ahora, Sonando(pista(1), ahora - 64_000, false, ahora - 60_000), resumen(1), foto = 1),
                Amigo("a2", "Lucía Martín", 300, true, ahora - 3_600_000, Sonando(pista(2), ahora - 3 * 3_600_000, true, ahora - 3 * 3_600_000), resumen(2)),
                Amigo("a3", "Marcos", 140, true, ahora - 600_000, Sonando(pista(3), ahora - 50_000, false, ahora - 40_000), resumen(3), foto = 1),
                Amigo("a4", "Irene", 45, false, ahora - 86_400_000, null, null),
            ),
            pedidas = listOf(Solicitud("p1", "Álex Romero", 260, ahora - 1_800_000, foto = 1)),
            enviadas = listOf(Solicitud("e1", "Nerea", 95, ahora - 7_200_000)),
        )
    }
}

/**
 * Las portadas de las canciones del móvil, para tus amigos: se buscan en la tienda de Apple (gratis, sin cuenta) por
 * título y artista y se recuerdan (también las que no están, con «-», para no volver a preguntar).
 */
internal object Caratulas {
    private var cajon: Cajon? = null

    fun iniciar(ctx: Contexto) {
        if (cajon == null) cajon = Almacen.abrir(ctx, "caratulas")
    }

    private fun clave(c: Cancion) = Biblioteca.mismaCancion(c.titulo, c.artista)

    /** La que ya se sabe (sin preguntar a nadie). */
    fun guardada(c: Cancion): String? {
        if (c.red != null && c.portadaUrl != null) return c.portadaUrl
        return cajon?.texto(clave(c), "")?.takeIf { it.startsWith("http") }
    }

    suspend fun buscar(c: Cancion): String? {
        if (c.red != null) return c.portadaUrl ?: "https://i.ytimg.com/vi/${c.red}/hqdefault.jpg"
        val k = clave(c)
        val ya = cajon?.texto(k, "").orEmpty()
        if (ya == "-") return null
        if (ya.startsWith("http")) return ya
        val hallada = withContext(Dispatchers.IO) { runCatching { deApple(c.titulo, Biblioteca.principal(c.artista)) }.getOrNull() } ?: return null
        cajon?.poner(k, hallada.ifEmpty { "-" })
        return hallada.ifEmpty { null }
    }

    /** La portada en la tienda de Apple ("" si no está; excepción si no hay conexión). */
    private fun deApple(titulo: String, artista: String): String {
        val q = URLEncoder.encode("$artista $titulo", "UTF-8")
        val c = URL("https://itunes.apple.com/search?term=$q&entity=song&limit=8&country=ES").openConnection() as HttpURLConnection
        c.connectTimeout = 8_000
        c.readTimeout = 10_000
        if (c.responseCode != 200) throw java.io.IOException("Apple ${c.responseCode}")
        val texto = c.inputStream.use { it.readBytes().decodeToString() }
        val res = JSONObject(texto).optJSONArray("results") ?: return ""
        val a = Biblioteca.normal(artista)
        val t = Biblioteca.normal(titulo.replace(Regex("""\s*[(\[].*?[)\]]"""), "")).ifBlank { Biblioteca.normal(titulo) }
        for (i in 0 until res.length()) {
            val o = res.optJSONObject(i) ?: continue
            val oa = Biblioteca.normal(o.optString("artistName"))
            val ot = Biblioteca.normal(o.optString("trackName"))
            val mismoArtista = oa.isNotEmpty() && a.isNotEmpty() && (oa.contains(a) || a.contains(oa))
            val mismoTitulo = ot.isNotEmpty() && t.isNotEmpty() && (ot.contains(t) || t.contains(ot))
            if (mismoArtista && mismoTitulo) return o.optString("artworkUrl100").replace("100x100bb", "600x600bb")
        }
        return ""
    }
}
