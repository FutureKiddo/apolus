// Amigos: tu perfil (nombre y código de 6 letras), tus amigos, lo que escuchan ahora y lo que más escuchan.
//
// - Lo que suena aquí se publica unos segundos después de cambiar (si pasas canciones deprisa, solo la última) y
//   solo con «Compartir lo que escucho» encendido. Lo llama quien hace sonar la música: el servicio en el móvil, el
//   mando en el PC (Amigos.alSonar / Amigos.seguir).
// - Tu resumen (tus artistas, las que más pones, lo último) se publica como mucho cada 20 minutos. Sin cifras (0.25):
//   tus minutos y cuántas veces pones cada cosa no salen de tu aparato (el servidor también las quita).
// - Tu estante (tus listas con sus canciones, los discos y artistas que más escuchas, lo que tienes) va aparte: es
//   grande y solo lo piden tus amigos al abrir tu perfil. Se publica como mucho cada 20 minutos y solo si ha cambiado.
//   El de un amigo (apolus_perfil) se guarda en amigos/perfil-<id>.json para enseñarlo al momento la próxima vez.
// - Las canciones de tu móvil no tienen portada en internet: se busca la de la tienda de Apple (gratis, sin cuenta)
//   para que tus amigos la vean, y se recuerda.
// - Lo último que dijo el servidor se guarda (cajón «amigos») para enseñarlo al momento al abrir.
// - Tu foto y tu banner (opcionales) y los de tus amigos: Fotos.kt.
// - Avisos: cuando alguien te pide amistad o acepta la tuya. Se mira cada pocos minutos mientras Apolus está abierto
//   (o sonando, o en la bandeja del PC) y, en el móvil, también cada cuarto de hora con Apolus cerrado (RevisarAmigos).
package com.nocheconfy.apolus.amigos

import com.nocheconfy.apolus.datos.AspectoListas
import com.nocheconfy.apolus.datos.Biblioteca
import com.nocheconfy.apolus.datos.Cancion
import com.nocheconfy.apolus.datos.EnRed
import com.nocheconfy.apolus.datos.Enlazadas
import com.nocheconfy.apolus.datos.Escuchas
import com.nocheconfy.apolus.datos.EsteAparato
import com.nocheconfy.apolus.datos.Favoritas
import com.nocheconfy.apolus.datos.Mezclas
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
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * [foto] y [banner]: la versión de tu foto y de tu banner (cuándo cambiaron), o null si no tienes; [usuario]: el de tu
 * cuenta, o null si no tienes.
 */
data class Perfil(
    val id: String, val codigo: String, val nombre: String, val color: Int, val compartir: Boolean, val aparatos: Int, val foto: Long? = null,
    val usuario: String? = null, val banner: Long? = null,
)

/**
 * De quién es un código de aparato (sin gastarlo), para preguntar antes de unir este aparato a ese perfil.
 * [mismo]: este aparato ya usa ese perfil.
 */
data class PerfilCodigo(val id: String, val nombre: String, val color: Int, val foto: Long?, val aparatos: Int, val mismo: Boolean)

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

/**
 * Lo que alguien comparte de lo que escucha: sus artistas, lo que más pone y lo último. Desde la 0.25 sin cifras (sus
 * minutos, cuántas veces): son solo suyas. Las de antes, si llegan, son 0.
 */
data class ResumenAmigo(
    val minutos: Long, val distintas: Int, val artistas: List<Pair<String, Long>>, val canciones: List<Pista>, val recientes: List<Pista>,
)

data class Amigo(
    val id: String, val nombre: String, val color: Int, val compartir: Boolean, val visto: Long,
    val sonando: Sonando?, val resumen: ResumenAmigo?, val foto: Long? = null, val banner: Long? = null,
)

/** [foto]: solo la de quien te pide amistad (la de quien se la has pedido tú no se ve hasta que acepte). */
data class Solicitud(val id: String, val nombre: String, val color: Int, val creada: Long, val foto: Long? = null)

private fun JSONObject.largoONulo(k: String): Long? = if (has(k) && !isNull(k)) optLong(k) else null

/**
 * Una lista de alguien: su nombre, lo que es («Mezcla · …», «De Spotify»), su icono y su banner («dibujo:…» o
 * «url:…»; sin icono, el mosaico de sus portadas), sus minutos y sus canciones ([total]: cuántas tiene, aunque no
 * vengan todas).
 */
data class ListaAmigo(
    val nombre: String, val clave: String, val detalle: String, val icono: String?, val banner: String?, val minutos: Long,
    val pistas: List<Pista>, val total: Int = pistas.size,
)

/** Un disco que escucha alguien: su título, su artista, su portada, cuántas veces y cuánto, y las canciones que tiene. */
data class DiscoAmigo(val titulo: String, val artista: String, val portada: String?, val veces: Int, val ms: Long, val pistas: List<Pista>)

/** Un artista que escucha alguien, con la portada de la que más pone de él. */
data class ArtistaAmigo(val nombre: String, val ms: Long, val portada: String?)

/** Lo que tiene alguien en su música. */
data class Coleccion(val canciones: Int, val discos: Int, val artistas: Int)

/** Lo que alguien enseña en su perfil (ver servidor/amigos.sql). */
data class Estante(
    val listas: List<ListaAmigo>, val canciones: List<Pista>, val discos: List<DiscoAmigo>, val artistas: List<ArtistaAmigo>,
    val coleccion: Coleccion?,
)

/** El perfil de un amigo (o el tuyo): lo de la lista de amigos, desde cuándo sois amigos y su estante (si comparte). */
data class PerfilAmigo(val amigo: Amigo, val desde: Long?, val estante: Estante?, val estanteEn: Long = 0)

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
     * Cuándo se vieron por última vez tus amigos en pantalla (en «Tú»: lo pone mientras se pinta; con Apolus en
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
                estanteSiToca()
            }
        }
    }

    private fun preparar(ctx: Contexto) {
        contexto = ctx
        Nube.iniciar(ctx)
        Caratulas.iniciar(ctx)
        Fotos.iniciar(ctx)
        Banners.iniciar(ctx)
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
                j.optInt("aparatos", 1), it.largoONulo("foto"), it.optString("usuario").takeIf { u -> u.isNotBlank() && !it.isNull("usuario") },
                it.largoONulo("banner"))
        }
    }

    private fun guardarYo(texto: String) {
        val j = JSONObject(texto)
        val antes = _perfil.value?.id
        leerYo(j)
        _sabido.value = true
        cajon?.poner("yo", texto)
        if (antes != null && _perfil.value != null && _perfil.value?.id != antes) {
            // este aparato usa ahora otro perfil (el de otro aparato tuyo): lo de antes ya no vale. Lo conocido, a
            // cero, para no avisar de solicitudes que ya viste en el otro aparato; lo que suena, a publicar otra vez.
            _lista.value = ListaAmigos()
            _perfiles.value = emptyMap()
            cajon?.poner("lista", "")
            cajon?.poner("conocidas", "")
            cajon?.poner("estanteFirma", "")
            publicado = null
        }
        if (_perfil.value == null) {
            _lista.value = ListaAmigos()
            cajon?.poner("lista", "")
            cajon?.poner("conocidas", "")
            cajon?.poner("estanteFirma", "")
            _perfiles.value = emptyMap()
            contexto?.let { c -> runCatching { File(c.filesDir, "amigos").deleteRecursively() } }
        }
    }

    /** Pregunta al servidor quién es este aparato (con los amigos de mentira de las capturas, nada). */
    suspend fun entrar() {
        if (simulado) return
        enRed { guardarYo(Nube.rpc("apolus_yo")) }
    }

    suspend fun crear(nombre: String) {
        enRed { guardarYo(Nube.rpc("apolus_crear", JSONObject().put("nombre", nombre.trim()).put("aparato", Dispositivo.nombre))) }
        ultimoSonando?.let { (c, t, i) -> publicarSonando(c, t, i) }
        resumenSiToca(forzar = true)
        estanteSiToca(forzar = true)
    }

    suspend fun cambiarNombre(nombre: String) = enRed { guardarYo(Nube.rpc("apolus_cambiar", JSONObject().put("nombre", nombre.trim()))) }

    suspend fun cambiarColor(color: Int) = enRed { guardarYo(Nube.rpc("apolus_cambiar", JSONObject().put("color", color))) }

    suspend fun cambiarCompartir(si: Boolean) {
        enRed { guardarYo(Nube.rpc("apolus_cambiar", JSONObject().put("compartir", si))) }
        if (si) {
            ultimoSonando?.let { (c, t, i) -> publicarSonando(c, t, i) }
            resumenSiToca(forzar = true)
            // el servidor lo borró al dejar de compartir
            estanteSiToca(forzar = true)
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

    /** Pone tu banner ([jpeg]: de [Banners.ANCHO]×[Banners.ALTO] px) o lo quita (null): vuelve tu color. */
    suspend fun ponerBanner(jpeg: ByteArray?) {
        val yo = _perfil.value ?: return
        if (simulado) {
            if (jpeg != null) Banners.simuladas[yo.id] = Banners.deBytes(jpeg) ?: return
            else Banners.simuladas.remove(yo.id)
            _perfil.value = yo.copy(banner = if (jpeg != null) System.currentTimeMillis() else null)
            return
        }
        enRed {
            val texto = Nube.rpc("apolus_poner_banner", JSONObject().put("datos", jpeg?.let { Banners.base64(it) } ?: JSONObject.NULL))
            val v = JSONObject(texto).optJSONObject("perfil")?.largoONulo("banner")
            if (jpeg != null && v != null) Banners.guardar(yo.id, v, jpeg) else Banners.olvidar(yo.id)
            guardarYo(texto)
        }
    }

    /** Un código de 8 letras para usar este perfil en otro aparato tuyo: (código, cuándo caduca). */
    suspend fun codigoAparato(): Pair<String, Long> = enRed {
        val j = JSONObject(Nube.rpc("apolus_codigo_aparato"))
        j.getString("codigo") to j.getLong("caduca")
    }

    /** De quién es un código de aparato (sin gastarlo): para preguntar antes de [unirAparato]. */
    suspend fun verCodigo(codigo: String): PerfilCodigo = enRed {
        val j = JSONObject(Nube.rpc("apolus_ver_codigo", JSONObject().put("codigo", codigo)))
        if (!j.optBoolean("ok")) throw FalloNube(j.optString("error", "No se ha podido"))
        val id = j.getString("id")
        val v = j.largoONulo("foto")
        // su foto viene con él: aún no es tu perfil ni tu amigo, y si no, no se podría ver
        val datos = j.optString("datos")
        if (v != null && datos.isNotEmpty() && !j.isNull("datos")) {
            runCatching { java.util.Base64.getDecoder().decode(datos) }.getOrNull()?.let { Fotos.guardar(id, v, it) }
        }
        PerfilCodigo(id, j.optString("nombre"), j.optInt("color"), v, j.optInt("aparatos", 1), j.optBoolean("mismo"))
    }

    /**
     * Este aparato pasa a usar el perfil de otro aparato tuyo. Si tenía el suyo y era su último aparato, el servidor lo
     * junta con ese (sus amigos pasan con él); si está en más aparatos, se queda con ellos.
     */
    suspend fun unirAparato(codigo: String) {
        enRed {
            val j = JSONObject(Nube.rpc("apolus_unir_aparato", JSONObject().put("codigo", codigo).put("aparato", Dispositivo.nombre)))
            if (!j.optBoolean("ok")) throw FalloNube(j.optString("error", "No se ha podido"))
            guardarYo(j.toString())
        }
        runCatching { refrescar() }
        ultimoSonando?.let { (c, t, i) -> publicarSonando(c, t, i) }
        // tus listas de aquí, al estante del perfil (junto a las de tus otros aparatos), y tu resumen
        resumenSiToca(forzar = true)
        estanteSiToca(forzar = true)
    }

    // ------------------------------------------------------------ tu cuenta (usuario y contraseña)

    /** Lo de la cuenta, sin apuntarlo como fallo general («Conectando…»): una contraseña mala no es estar sin conexión. */
    private suspend fun <T> deCuenta(bloque: () -> T): T = withContext(Dispatchers.IO) {
        try {
            bloque()
        } catch (e: FalloNube) {
            throw e
        } catch (e: Exception) {
            throw FalloNube("Algo ha fallado")
        }
    }

    /** Si [usuario] se puede coger: null si sí; si no, por qué. */
    suspend fun usuarioLibre(usuario: String): String? = deCuenta {
        val j = JSONObject(Nube.rpc("apolus_libre", JSONObject().put("usuario", usuario)))
        when {
            !j.optBoolean("ok") -> j.optString("error", "Ese usuario no vale")
            !j.optBoolean("libre") -> "Ese usuario ya lo tiene otra persona"
            else -> null
        }
    }

    /** Crea tu cuenta para tu perfil (si este aparato aún no tiene, lo crea con [nombre]). */
    suspend fun crearCuenta(usuario: String, clave: String, nombre: String?) {
        val nuevo = _perfil.value == null
        deCuenta {
            guardarYo(Nube.rpc("apolus_crear_cuenta", JSONObject().put("usuario", usuario.trim()).put("clave", clave)
                .put("nombre", nombre?.trim() ?: JSONObject.NULL).put("aparato", Dispositivo.nombre)))
        }
        if (nuevo) {
            ultimoSonando?.let { (c, t, i) -> publicarSonando(c, t, i) }
            resumenSiToca(forzar = true)
            estanteSiToca(forzar = true)
        }
    }

    /**
     * Entra con tu usuario y tu contraseña: este aparato pasa a tu perfil. Si tenía el suyo (sin cuenta) y era su último
     * aparato, el servidor lo junta con el tuyo (sus amigos pasan con él), como con el código de 8 letras.
     */
    suspend fun entrarCuenta(usuario: String, clave: String) {
        deCuenta {
            val j = JSONObject(Nube.rpc("apolus_entrar", JSONObject().put("usuario", usuario.trim()).put("clave", clave).put("aparato", Dispositivo.nombre)))
            if (!j.optBoolean("ok")) throw FalloNube(j.optString("error", "No se ha podido"))
            guardarYo(j.toString())
        }
        runCatching { refrescar() }
        ultimoSonando?.let { (c, t, i) -> publicarSonando(c, t, i) }
        resumenSiToca(forzar = true)
        estanteSiToca(forzar = true)
    }

    suspend fun cambiarClave(actual: String, nueva: String) = deCuenta {
        val j = JSONObject(Nube.rpc("apolus_cambiar_clave", JSONObject().put("actual", actual).put("nueva", nueva)))
        if (!j.optBoolean("ok")) throw FalloNube(j.optString("error", "No se ha podido"))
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
        _perfiles.value = _perfiles.value - id
        withContext(Dispatchers.IO) { runCatching { archivoPerfil(id)?.delete() } }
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

    // ------------------------------------------------------------ el perfil de un amigo (con su estante)

    private val _perfiles = MutableStateFlow<Map<String, PerfilAmigo>>(emptyMap())

    /** Los perfiles ya abiertos (el de cada amigo con sus listas, sus discos…), por su id. */
    val perfiles: StateFlow<Map<String, PerfilAmigo>> = _perfiles.asStateFlow()

    private fun archivoPerfil(id: String): File? =
        contexto?.let { File(File(it.filesDir, "amigos"), "perfil-${id.filter { ch -> ch.isLetterOrDigit() || ch == '-' }}.json") }

    /** Lo que se guardó del perfil de [id] la última vez (para enseñarlo al momento, mientras llega el de ahora). */
    suspend fun perfilGuardado(id: String) {
        if (simulado || _perfiles.value.containsKey(id)) return
        val f = archivoPerfil(id) ?: return
        val p = withContext(Dispatchers.IO) { runCatching { if (f.exists()) leerPerfil(JSONObject(f.readText())) else null }.getOrNull() } ?: return
        if (!_perfiles.value.containsKey(id)) _perfiles.value = _perfiles.value + (id to p)
    }

    /** Pide al servidor el perfil de [id] (el tuyo o el de un amigo) con su estante, y lo guarda. */
    suspend fun cargarPerfil(id: String) {
        if (simulado || _perfil.value == null) return
        val texto = enRed { Nube.rpc("apolus_perfil", JSONObject().put("otro", id)) }.trim()
        val f = archivoPerfil(id)
        // null: ya no sois amigos
        if (!texto.startsWith("{")) {
            _perfiles.value = _perfiles.value - id
            withContext(Dispatchers.IO) { runCatching { f?.delete() } }
            return
        }
        _perfiles.value = _perfiles.value + (id to leerPerfil(JSONObject(texto)))
        withContext(Dispatchers.IO) { runCatching { f?.parentFile?.mkdirs(); f?.writeText(texto) } }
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
            amigos = objetos(amigos).map { leerAmigo(it) },
            pedidas = solicitudes(j.optJSONArray("pedidas")),
            enviadas = solicitudes(j.optJSONArray("enviadas")),
            desfase = if (recibida > 0 && j.has("ahora")) j.getLong("ahora") - recibida else _lista.value.desfase,
        )
    }

    private fun leerAmigo(a: JSONObject) = Amigo(
        id = a.getString("id"), nombre = a.optString("nombre"), color = a.optInt("color"), compartir = a.optBoolean("compartir", true),
        visto = a.optLong("visto"),
        sonando = a.optJSONObject("sonando")?.let { s ->
            Sonando(pistaDe(s), s.optLong("i"), s.optBoolean("pausa"), a.optLong("sonando_en"))
        },
        resumen = a.optJSONObject("resumen")?.let { r ->
            ResumenAmigo(
                minutos = r.optLong("min"), distintas = r.optInt("distintas"),
                artistas = objetos(r.optJSONArray("artistas")).map { it.optString("n") to it.optLong("ms") },
                canciones = pistas(r.optJSONArray("canciones")), recientes = pistas(r.optJSONArray("recientes")),
            )
        },
        foto = a.largoONulo("foto"),
        banner = a.largoONulo("banner"),
    )

    private fun leerPerfil(j: JSONObject) = PerfilAmigo(
        amigo = leerAmigo(j), desde = j.largoONulo("desde"), estante = j.optJSONObject("estante")?.let { leerEstante(it) },
        estanteEn = j.optLong("estante_en"),
    )

    private fun leerEstante(e: JSONObject) = Estante(
        listas = objetos(e.optJSONArray("listas")).map { l ->
            val s = pistas(l.optJSONArray("s"))
            ListaAmigo(
                l.optString("n"), l.optString("k"), l.optString("d"), l.optString("i").ifBlank { null }, l.optString("b").ifBlank { null },
                l.optLong("m"), s, l.optInt("c", s.size).coerceAtLeast(s.size),
            )
        },
        canciones = pistas(e.optJSONArray("canciones")),
        discos = objetos(e.optJSONArray("discos")).map { d ->
            val p = d.optString("p").ifBlank { null }
            // las canciones de un disco llevan su portada
            DiscoAmigo(d.optString("t"), d.optString("a"), p, d.optInt("v"), d.optLong("ms"),
                pistas(d.optJSONArray("s")).map { if (it.portada == null) it.copy(portada = p) else it })
        },
        artistas = objetos(e.optJSONArray("artistas")).map { ArtistaAmigo(it.optString("n"), it.optLong("ms"), it.optString("p").ifBlank { null }) },
        coleccion = e.optJSONObject("coleccion")?.let { Coleccion(it.optInt("canciones"), it.optInt("discos"), it.optInt("artistas")) },
    )

    private fun objetos(a: JSONArray?): List<JSONObject> = (0 until (a?.length() ?: 0)).mapNotNull { a!!.optJSONObject(it) }

    private fun pistas(a: JSONArray?) = objetos(a).map { pistaDe(it) }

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
                if (sonando) {
                    resumenSiToca()
                    estanteSiToca()
                }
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
        // «Milo J» y «MILO J» son el mismo artista: se juntan y se queda el nombre con el que más lo escuchas
        val nombres = HashMap<String, HashMap<String, Long>>()
        for ((id, e) in escuchas) Biblioteca.cancion(id)?.let {
            val n = it.artistaPrincipal
            nombres.getOrPut(Biblioteca.normal(n)) { HashMap() }.merge(n, e.ms, Long::plus)
        }
        for (v in nombres.values) porArtista[v.maxBy { it.value }.key] = v.values.sum()
        val artistas = porArtista.entries.filter { it.value > 0 }.sortedByDescending { it.value }.take(8)
        val porCancion = Escuchas.porCancion(escuchas).filter { it.second.veces > 0 }
        val top = porCancion.sortedByDescending { it.second.veces }.take(8)
        val recientes = porCancion.sortedByDescending { it.second.ultima }.take(10)
        // las portadas: las de internet ya las tienen; las del móvil se buscan (una vez) en la tienda de Apple
        val portadas = HashMap<Long, String?>()
        withTimeoutOrNull(25_000) { for ((c, _) in top + recientes) if (c.id !in portadas) portadas[c.id] = Caratulas.buscar(c) }
        fun portada(c: Cancion) = portadas[c.id] ?: Caratulas.guardada(c)
        // sin cifras: tus minutos y cuántas veces pones cada cosa son solo tuyos (el orden sí dice lo que más)
        return JSONObject()
            .put("artistas", JSONArray(artistas.map { JSONObject().put("n", it.key.take(80)) }))
            .put("canciones", JSONArray(top.map { (c, _) -> pistaJson(c, portada(c)) }))
            .put("recientes", JSONArray(recientes.map { (c, e) -> pistaJson(c, portada(c)).put("u", e.ultima) }))
    }

    // ------------------------------------------------------------ tu estante (lo que enseñas en tu perfil)

    @Volatile private var publicandoEstante = false

    /**
     * Publica tu estante (tus listas, los discos y artistas que más escuchas, lo que más pones) si hace más de 20 minutos
     * del último y ha cambiado algo (o ya, con [forzar]). Solo con lo tuyo ya leído: si no, saldría vacío y taparía el
     * bueno.
     */
    fun estanteSiToca(forzar: Boolean = false) {
        val p = _perfil.value ?: return
        if (!p.compartir || simulado || publicandoEstante) return
        val ahora = System.currentTimeMillis()
        val ultimo = cajon?.texto("estanteEn", "0")?.toLongOrNull() ?: 0
        if (!forzar && ahora - ultimo < 20 * 60_000) return
        if (!Biblioteca.cargada.value || !Mezclas.leida || !Favoritas.leida || Escuchas.datos.value.isEmpty()) return
        publicandoEstante = true
        alcance.launch {
            try {
                // después del resumen (los dos buscan portadas: mejor no a la vez)
                withTimeoutOrNull(60_000) { while (publicandoResumen) delay(500) }
                val datos = estante()
                val texto = datos.toString()
                val firma = "${texto.length}-${texto.hashCode()}"
                val mandado = cajon?.texto("estanteMandado", "0")?.toLongOrNull() ?: 0
                // si no ha cambiado nada no se manda (salvo cada medio día, por si el servidor lo perdió)
                if (forzar || firma != cajon?.texto("estanteFirma", "") || ahora - mandado > 12 * 3_600_000) {
                    Nube.rpc("apolus_estante", JSONObject().put("datos", juntarConOtros(datos, p.id)))
                    cajon?.poner("estanteFirma", firma)
                    cajon?.poner("estanteMandado", "$ahora")
                }
                cajon?.poner("estanteEn", "$ahora")
            } catch (_: Exception) {
            } finally {
                publicandoEstante = false
            }
        }
    }

    /** La marca de este aparato en las listas del estante: una huella corta de su número (el número no sale de aquí). */
    private fun marcaAparato(): String {
        val id = contexto?.let { EsteAparato.id(it) } ?: Dispositivo.nombre
        return java.security.MessageDigest.getInstance("SHA-256").digest("estante:$id".toByteArray())
            .take(6).joinToString("") { "%02x".format(it) }
    }

    /**
     * Cada aparato tuyo manda el estante entero, pero las listas son de cada uno (las del móvil no están en el PC): antes
     * de mandarlo se leen las que publicaron tus otros aparatos y se quedan, si ese aparato ha publicado en el último
     * mes. Las de aquí van primero y, si una está en los dos (la misma clave), gana la de aquí. Si no se puede leer lo
     * que hay, no se manda nada (mejor eso que borrar las listas del otro).
     */
    private suspend fun juntarConOtros(datos: JSONObject, yo: String, marca: String = marcaAparato()): JSONObject {
        val ahora = System.currentTimeMillis()
        val mias = objetos(datos.optJSONArray("listas"))
        for (l in mias) l.put("o", marca)
        val vistos = JSONObject().put(marca, ahora)
        val texto = Nube.rpc("apolus_perfil", JSONObject().put("otro", yo)).trim()
        val antes = if (texto.startsWith("{")) JSONObject(texto).optJSONObject("estante") else null
        val otras = mutableListOf<JSONObject>()
        if (antes != null) {
            val suyos = antes.optJSONObject("aparatos") ?: JSONObject()
            for (k in suyos.keys()) if (k != marca && suyos.optLong(k) > ahora - 30L * 86_400_000) vistos.put(k, suyos.optLong(k))
            val claves = mias.map { it.optString("k") }.toSet()
            for (l in objetos(antes.optJSONArray("listas"))) {
                val o = l.optString("o")
                if (o.isNotEmpty() && o != marca && vistos.has(o) && l.optString("k") !in claves) otras += l
            }
        }
        datos.put("aparatos", vistos)
        datos.put("listas", JSONArray(mias + otras.take((24 - mias.size).coerceAtLeast(0))))
        // que quepa en el servidor (500 000): las de los otros, con menos canciones; y si ni así, solo las de aquí
        if (datos.toString().length > 400_000) for (l in otras) l.optJSONArray("s")?.let { x -> while (x.length() > 25) x.remove(x.length() - 1) }
        if (datos.toString().length > 480_000) datos.put("listas", JSONArray(mias))
        return datos
    }

    // ---------------------------------------------------------------- tus gustos (ver datos/Gustos)

    /** Si este aparato tiene perfil en el servidor (para llevar tus gustos a tus otros aparatos). */
    val conPerfil: Boolean get() = disponible && !simulado && Nube.tieneSesion && _perfil.value != null

    /** Tus gustos guardados en el servidor ({datos, cambiado}), o null si no hay. Solo desde un hilo de fondo. */
    fun gustosNube(): JSONObject? = objetoONulo(Nube.rpc("apolus_gustos"))

    /** Manda tus gustos ([cuando]: cuándo cambiaron) y devuelve los que quedan en el servidor ({datos, cambiado}). */
    fun ponerGustosNube(datos: JSONObject, cuando: Long): JSONObject? =
        objetoONulo(Nube.rpc("apolus_poner_gustos", JSONObject().put("datos", datos).put("cuando", cuando)))

    private fun objetoONulo(t: String): JSONObject? = t.trim().let { if (it.isEmpty() || it == "null") null else JSONObject(it) }

    /** Para la prueba (--prueba-amigos=…,juntar): publica [datos] como si lo mandara el aparato [marca]. */
    suspend fun publicarComo(datos: JSONObject, marca: String) {
        val p = _perfil.value ?: error("Sin perfil")
        Nube.rpc("apolus_estante", JSONObject().put("datos", juntarConOtros(datos, p.id, marca)))
    }

    private class Fuente(val clave: String, val titulo: String, val detalle: String, val canciones: List<Cancion>)

    /** Una imagen de una lista que se puede enseñar fuera (las fotos tuyas se quedan en tu aparato). */
    private fun compartible(v: String?) = v?.takeIf { it.startsWith("url:") || it.startsWith("dibujo:") }

    private suspend fun estante(): JSONObject {
        val todas = Biblioteca.canciones.value
        val porCancion = Escuchas.porCancion(Escuchas.datos.value).filter { it.second.veces > 0 }
        // Las portadas que no se saben se buscan en la tienda de Apple, unas pocas cada vez y sin prisa (no le gusta que
        // le pregunten mucho seguido): las demás, la próxima vez.
        var preguntas = 0
        val hasta = System.currentTimeMillis() + 45_000
        suspend fun portada(c: Cancion): String? {
            if (c.red != null || Caratulas.sabida(c)) return Caratulas.buscar(c)
            if (preguntas >= 20 || System.currentTimeMillis() > hasta) return null
            preguntas++
            return withTimeoutOrNull(10_000) { Caratulas.buscar(c) }.also { delay(900) }
        }
        // lo que más pones
        val canciones = JSONArray()
        for ((c, _) in porCancion.sortedByDescending { it.second.veces }.take(20)) canciones.put(pistaJson(c, portada(c)))
        // los discos que más escuchas, con las canciones que tienes de cada uno
        val albumes = Biblioteca.albumes(todas).associateBy { it.id }
        val porDisco = porCancion.filter { it.first.album.isNotBlank() }.groupBy { it.first.albumId }
            .map { (id, l) -> Triple(id, l.sumOf { it.second.ms }, l.sumOf { it.second.veces }) }
            .filter { it.second > 0 }.sortedByDescending { it.second }.take(12)
        val discos = JSONArray()
        for ((id, _, _) in porDisco) {
            val a = albumes[id] ?: continue
            val d = JSONObject().put("t", a.titulo.take(120)).put("a", a.artista.take(120))
            portada(a.canciones.first())?.let { d.put("p", it) }
            d.put("s", JSONArray(a.canciones.take(40).map { c ->
                JSONObject().put("t", c.titulo.take(120)).put("a", c.artista.take(120)).apply { c.red?.let { put("r", it) } }
            }))
            discos.put(d)
        }
        // tus artistas, con la portada de la que más pones de cada uno
        val artistas = JSONArray()
        Escuchas.porArtista(porCancion).take(12)
            .forEach { (n, _, c) -> artistas.put(JSONObject().put("n", n.take(80)).apply { portada(c)?.let { put("p", it) } }) }
        // tus listas: tus «Me gusta» (Musas) y las que has guardado (mezclas y las traídas de Spotify)
        val musas = Favoritas.datos.value.mapNotNull { Biblioteca.cancion(it) }.sortedBy { it.titulo.lowercase() }
        val fuentes = buildList {
            if (musas.isNotEmpty()) add(Fuente("musas", "Musas", "Sus «Me gusta»", musas))
            for (m in Mezclas.mezclas.value) if (m.guardada && m.canciones.isNotEmpty())
                add(Fuente(m.id, m.titulo, if (m.tipo == "spotify") m.kicker else "Mezcla · ${m.detalle}", m.canciones))
        }.take(24)
        // las cuatro primeras de cada lista, con portada seguro (son su icono si no tiene otro); luego, las demás que se pueda
        val portadas = HashMap<Long, String?>()
        for (f in fuentes) for (c in f.canciones.take(4)) if (c.id !in portadas) portadas[c.id] = portada(c)
        for (f in fuentes) for (c in f.canciones.drop(4).take(150)) if (c.id !in portadas && (c.red != null || Caratulas.sabida(c) || preguntas < 20)) portadas[c.id] = portada(c)
        fun listas(max: Int, todasConPortada: Boolean) = JSONArray(fuentes.map { f ->
            val aspecto = AspectoListas.de(f.clave)
            JSONObject().put("n", f.titulo.take(80)).put("k", f.clave.take(80)).put("d", f.detalle.take(120))
                .put("m", f.canciones.sumOf { it.duracion } / 60_000).apply {
                    (compartible(aspecto?.icono) ?: if (f.clave == "musas") "dibujo:corazon:ffe5486a" else null)?.let { put("i", it) }
                    compartible(aspecto?.banner)?.let { put("b", it) }
                    if (f.canciones.size > max) put("c", f.canciones.size)
                    put("s", JSONArray(f.canciones.take(max).mapIndexed { i, c -> pistaJson(c, if (i < 4 || todasConPortada) portadas[c.id] else null) }))
                }
        })
        val datos = JSONObject().put("canciones", canciones).put("discos", discos).put("artistas", artistas)
            .put("coleccion", JSONObject().put("canciones", todas.size).put("discos", albumes.size).put("artistas", Biblioteca.artistas(todas).size))
        // que no pase de unos 300 KB: primero, sin las portadas de dentro de las listas; luego, menos canciones de cada una
        for ((max, con) in listOf(150 to true, 150 to false, 60 to false)) {
            datos.put("listas", listas(max, con))
            if (datos.toString().length <= 300_000) return datos
        }
        return datos.put("listas", listas(25, false))
    }

    /**
     * Para probarlo sin servidor: arma tu estante como se mandaría, lo pasa a texto y lo lee como lo leería un amigo
     * (igual que llega de apolus_perfil), y lo pone como el perfil de [id] para verlo en su página. Devuelve el texto.
     */
    suspend fun estanteDePrueba(id: String, nombre: String, color: Int): String {
        val texto = estante().toString()
        val ahora = System.currentTimeMillis()
        val j = JSONObject().put("ahora", ahora).put("id", id).put("nombre", nombre).put("color", color).put("compartir", true)
            .put("visto", ahora - 60_000).put("desde", ahora - 90L * 86_400_000).put("estante", JSONObject(texto)).put("estante_en", ahora)
        _perfiles.value = _perfiles.value + (id to leerPerfil(JSONObject(j.toString())))
        return texto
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

    /** Para las capturas: tu perfil en [n] aparatos (después de [simular]). */
    fun simularAparatos(n: Int) {
        _perfil.value = _perfil.value?.copy(aparatos = n)
    }

    /** Para las capturas: con perfil y sin amigos todavía (después de [simular]). */
    fun simularSinAmigos() {
        _lista.value = ListaAmigos()
        _perfiles.value = emptyMap()
    }

    /**
     * Amigos de mentira (para ver la pantalla sin servidor), con canciones de tu biblioteca. Sin cifras (horas, veces,
     * cuántas distintas), como llegan de verdad: el servidor las quita.
     */
    fun simular(nombre: String = "Alex", conPerfil: Boolean = true) {
        simulado = true
        iniciado = true
        entrado = true
        Fotos.simulando = true
        Banners.simulando = true
        _sabido.value = true
        if (!conPerfil) { _perfil.value = null; return }
        _perfil.value = Perfil("yo", "7LDRR4", nombre, 210, true, 2, foto = 1)
        val todas = Biblioteca.canciones.value.shuffled(java.util.Random(7))
        fun pista(i: Int, veces: Int = 0, cuando: Long = 0) = todas.getOrNull(i)?.let {
            Pista(it.titulo, it.artista, it.red, it.portadaUrl, it.duracion, veces, cuando)
        } ?: Pista("Canción $i", "Artista", duracion = 200_000, veces = veces, cuando = cuando)
        val ahora = System.currentTimeMillis()
        fun resumen(desde: Int) = ResumenAmigo(
            minutos = 0L, distintas = 0,
            artistas = (0 until 5).map { todas.getOrNull(desde + it * 3)?.artistaPrincipal.orEmpty().ifBlank { "Artista ${it + 1}" } to 0L }
                .distinctBy { it.first },
            canciones = (0 until 5).map { pista(desde + 10 + it) },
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
        // sus perfiles, con listas, discos y artistas de tu biblioteca
        val albumes = Biblioteca.albumes(Biblioteca.canciones.value).filter { it.titulo.isNotBlank() && it.canciones.size >= 3 }
        fun pistaSimulada(c: Cancion) = Pista(c.titulo, c.artista, c.red, c.portadaUrl, c.duracion)
        fun estante(desde: Int): Estante {
            val listas = listOf(
                Triple("Para el gym", "dibujo:rayo:ffff5a36", 48), Triple("Noches", "dibujo:luna:ff3a3f8f", 31),
                Triple("Cádiz", "dibujo:sol:fff5a524", 22), Triple("Lo de siempre", null, 64), Triple("Coche", null, 18),
            ).mapIndexed { i, (n, icono, cuantas) ->
                val s = (0 until cuantas).map { pista(desde * 5 + i * 9 + it) }
                ListaAmigo(n, "s$desde-$i", if (icono == null) "De Spotify" else "Mezcla", icono, null, s.sumOf { it.duracion } / 60_000, s)
            }
            val discos = albumes.shuffled(java.util.Random(desde.toLong())).take(8).mapIndexed { i, a ->
                DiscoAmigo(a.titulo, a.artista, a.canciones.first().portadaUrl, 0, 0L, a.canciones.map { pistaSimulada(it) })
            }
            val artistas = (0 until 12).mapNotNull { todas.getOrNull(desde + it * 3) }.distinctBy { it.artistaPrincipal }.take(8)
                .map { c -> ArtistaAmigo(c.artistaPrincipal, 0L, c.portadaUrl) }
            return Estante(listas, (0 until 12).map { pista(desde + 10 + it) }, discos, artistas, Coleccion(812 + desde, 64, 120))
        }
        _perfiles.value = _lista.value.amigos.mapIndexed { i, a ->
            a.id to PerfilAmigo(a, ahora - (40L + i * 30) * 86_400_000L, if (a.compartir) estante(i + 1) else null, ahora - 600_000)
        }.toMap()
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

    /** Si ya se sabe (sin preguntar a nadie) si tiene portada o no. */
    fun sabida(c: Cancion): Boolean = c.red != null || cajon?.texto(clave(c), "").orEmpty().isNotEmpty()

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
