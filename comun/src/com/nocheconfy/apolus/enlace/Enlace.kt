// El Enlace: tus Apolus (móvil, tablet, PC) en la misma Wi-Fi, como Spotify Connect pero sin internet ni cuentas.
//
//  · Se encuentran solos: cada uno avisa por la Wi-Fi cada pocos segundos (UDP) y, además, prueba la última dirección
//    de los que ya conoce. Basta con que uno oiga al otro: la conexión (TCP) sirve para los dos sentidos.
//  · Se enlazan una vez, con un código de 6 cifras que sale igual en las dos pantallas (ver Cifra). Después, todo lo
//    que se dicen va cifrado y solo hablan con los suyos.
//  · Uno suena y los demás pueden mandarlo: cada aparato cuenta a los otros lo que suena en él (canción, por dónde va,
//    la cola, el volumen) y obedece las órdenes (pausa, siguiente, saltar…) de los aparatos enlazados.
//  · «Escuchar en…» pasa la cola entera y el punto exacto a otro aparato; el que la tenía se queda de mando a distancia.
//    Si allí no está la canción, suena desde el aparato que la tiene (por la Wi-Fi, con su contraseña).
//  · Las escuchas y los minutos se juntan (ver Escuchas).
//
// En el móvil y la tablet, cuando mandas otro aparato, la notificación, la pantalla de bloqueo y los botones de volumen
// también lo mandan (Servicio cambia el reproductor de su sesión por RemotoPlayer).
package com.nocheconfy.apolus.enlace

import com.nocheconfy.apolus.datos.Biblioteca
import com.nocheconfy.apolus.datos.Cancion
import com.nocheconfy.apolus.datos.EnRed
import com.nocheconfy.apolus.datos.Enlazadas
import com.nocheconfy.apolus.datos.Escuchas
import com.nocheconfy.apolus.datos.EsteAparato
import com.nocheconfy.apolus.datos.Op
import com.nocheconfy.apolus.datos.Opciones
import com.nocheconfy.apolus.datos.Sincronias
import com.nocheconfy.apolus.datos.reemplazar
import com.nocheconfy.apolus.musica.EstadoMusica
import com.nocheconfy.apolus.musica.Mando
import com.nocheconfy.apolus.plataforma.Contexto
import com.nocheconfy.apolus.plataforma.Dispositivo
import com.nocheconfy.apolus.plataforma.EnlaceAparato
import com.nocheconfy.apolus.plataforma.Reloj
import com.nocheconfy.apolus.ui.Avisos
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.sample
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.nio.channels.Channels
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

object Enlace {
    private val PUERTO = System.getProperty("apolus.enlace.puerto")?.toIntOrNull() ?: 47766
    private val UDP = System.getProperty("apolus.enlace.udp")?.toIntOrNull() ?: 47767
    /** pruebas en el PC: solo 127.0.0.1 (ni avisos por la Wi-Fi ni preguntas del cortafuegos) */
    private val soloLocal = System.getProperty("apolus.enlace.soloLocal") != null
    /** pruebas: acepta solo las peticiones de enlace */
    private val aceptarSolo = System.getProperty("apolus.enlace.aceptar") != null
    /** pruebas: no busca la canción en tu música (para probar que suena desde el otro aparato) */
    private val sinCoincidir = System.getProperty("apolus.enlace.sinCoincidir") != null

    /** Un aparato tuyo, como lo ve la interfaz. */
    data class Aparato(
        val id: String, val nombre: String, val tipo: String, val enlazado: Boolean, val conectado: Boolean,
        /** lo que suena en él (null si nada o si no se sabe) */
        val suena: Remoto?,
        val ip: String?,
    )

    /** Lo que suena en otro aparato (tal como lo contó la última vez). */
    data class Remoto(
        val cancion: Cancion?, val sonando: Boolean, val pos: Long, val recibido: Long, val duracion: Long,
        val aleatorio: Boolean, val repetir: Int, val desde: String, val desfase: Long, val volumen: Float,
        val cola: List<Pair<Int, Cancion>>,
        /** si ese aparato está mandando a otro (y no suena nada en él) */
        val controla: String?,
    ) {
        fun posicion(): Long {
            if (!sonando) return pos
            val p = pos + (Reloj.ms() - recibido)
            return if (duracion > 0) p.coerceAtMost(duracion) else p
        }
    }

    data class Peticion(val id: String, val nombre: String, val tipo: String, val codigo: String)

    enum class Fase { Conectando, Esperando, Hecho, Rechazado, Fallo }

    data class Enlazando(val id: String, val nombre: String, val codigo: String?, val fase: Fase)

    private class Par(val id: String, val nombre: String, val tipo: String, val clave: ByteArray, val ip: String?, val puerto: Int)

    private class Visto(val id: String, val nombre: String, val tipo: String, val ip: String, val puerto: Int, val cuando: Long)

    private val _aparatos = MutableStateFlow<List<Aparato>>(emptyList())
    val aparatos: StateFlow<List<Aparato>> = _aparatos.asStateFlow()

    private val _controlando = MutableStateFlow<String?>(null)
    /** El aparato que estás mandando desde aquí (null: suena aquí). */
    val controlando: StateFlow<String?> = _controlando.asStateFlow()

    private val _peticion = MutableStateFlow<Peticion?>(null)
    /** Otro aparato quiere enlazarse con este (la interfaz pregunta). */
    val peticion: StateFlow<Peticion?> = _peticion.asStateFlow()

    private val _enlazando = MutableStateFlow<Enlazando?>(null)
    val enlazando: StateFlow<Enlazando?> = _enlazando.asStateFlow()

    private val _nombre = MutableStateFlow("")
    val miNombre: StateFlow<String> = _nombre.asStateFlow()

    private val _activo = MutableStateFlow(false)
    val activo: StateFlow<Boolean> = _activo.asStateFlow()

    private lateinit var ctx: Contexto
    private var yo = ""
    private var miTipo = "pc"
    private val pares = ConcurrentHashMap<String, Par>()
    private val vistos = ConcurrentHashMap<String, Visto>()
    private val sesiones = ConcurrentHashMap<String, Sesion>()
    private val remotos = ConcurrentHashMap<String, Remoto>()
    private val conectando = ConcurrentHashMap.newKeySet<String>()
    private val ignorarAuto = ConcurrentHashMap.newKeySet<String>()
    private val oyentes = mutableListOf<(String) -> Unit>()
    private var servidor: ServerSocket? = null
    private var udp: DatagramSocket? = null
    private var bucle: Job? = null
    private var respuesta: CompletableFuture<Boolean>? = null
    @Volatile private var socketEnlace: Socket? = null
    private var iniciado = false

    private val principal = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val fondo = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** Mientras se obedece una orden de otro aparato (el mando de aquí no la desvía). */
    @Volatile private var ejecutando = false

    // ------------------------------------------------------------ arrancar

    @OptIn(FlowPreview::class)
    @Synchronized
    fun iniciar(c: Contexto) {
        if (iniciado) return
        iniciado = true
        ctx = c.applicationContext
        yo = EsteAparato.id(ctx)
        miTipo = EnlaceAparato.tipo(ctx)
        cargar()
        // lo que suena aquí, a los demás (agrupado: un cambio de canción mueve varias cosas a la vez)
        principal.launch { Mando.estado.collect { programarEstado() } }
        principal.launch {
            while (true) {
                delay(5_000)
                if (_controlando.value == null && Mando.estado.value.sonando) programarEstado()
            }
        }
        // las escuchas nuevas, a los demás (cada medio minuto como mucho, mientras suena)
        principal.launch { Escuchas.version.drop(1).sample(30_000).collect { difundirEscuchas() } }
        Opciones.escuchar { clave -> if (clave == Op.enlace.clave) principal.launch { aplicar() } }
        aplicar()
    }

    /**
     * En el PC, escuchar en la red hace que Windows pregunte por el cortafuegos, y en un ordenador que no es tuyo (el del
     * instituto) eso pide una cuenta de administrador. Así que el PC sin aparatos enlazados no escucha hasta que abres
     * «Dispositivos» (para enlazar uno); con alguno ya enlazado, escucha desde el principio, como siempre.
     */
    @Volatile private var despierto = false

    /** Al abrir «Dispositivos» o «Escuchar en»: que el PC se deje ver aunque aún no tenga aparatos enlazados. */
    fun despertar() {
        if (despierto) return
        despierto = true
        if (iniciado) principal.launch { aplicar() }
    }

    private fun aplicar() {
        if (Op.enlace.v && (miTipo != "pc" || despierto || pares.isNotEmpty())) arrancar() else parar()
    }

    private fun arrancar() {
        if (_activo.value) return
        _activo.value = true
        val dir = if (soloLocal) InetAddress.getByName("127.0.0.1") else null
        runCatching {
            ServerSocket().apply { reuseAddress = true; bind(InetSocketAddress(dir, PUERTO)) }
        }.onSuccess { s ->
            servidor = s
            thread(isDaemon = true, name = "Apolus-enlace") {
                while (!s.isClosed) {
                    val cliente = runCatching { s.accept() }.getOrNull() ?: continue
                    thread(isDaemon = true, name = "Apolus-enlace-entrada") { atender(cliente) }
                }
            }
        }.onFailure { System.err.println("Apolus: el Enlace no puede usar el puerto $PUERTO: ${it.message}") }
        if (!soloLocal) thread(isDaemon = true, name = "Apolus-descubrir") { escucharUdp() }
        bucle = fondo.launch {
            var vuelta = 0
            while (true) {
                if (!soloLocal) anunciar()
                val ahora = System.currentTimeMillis()
                vistos.entries.removeIf { ahora - it.value.cuando > 15_000 }
                if (vuelta++ % 2 == 0) for (p in pares.values) if (!sesiones.containsKey(p.id) && p.ip != null) conectarLuego(p.id, p.ip, p.puerto)
                publicar()
                delay(4_000)
            }
        }
        publicar()
    }

    private fun parar() {
        if (!_activo.value) return
        _activo.value = false
        bucle?.cancel()
        runCatching { servidor?.close() }
        runCatching { udp?.close() }
        servidor = null; udp = null
        for (s in sesiones.values) s.cerrar()
        sesiones.clear()
        remotos.clear()
        if (_controlando.value != null) controlar(null)
        publicar()
    }

    // ------------------------------------------------------------ lo guardado (enlace.json)

    private val archivo get() = File(ctx.filesDir, "enlace.json")

    private fun cargar() {
        val j = runCatching { JSONObject(archivo.readText()) }.getOrNull()
        _nombre.value = System.getProperty("apolus.enlace.nombre") ?: j?.optString("nombre")?.takeIf { it.isNotBlank() } ?: EnlaceAparato.nombre(ctx)
        val a = j?.optJSONArray("pares") ?: return
        for (i in 0 until a.length()) {
            val o = a.optJSONObject(i) ?: continue
            val p = runCatching { Par(o.getString("id"), o.optString("n", "Apolus"), o.optString("ap", "pc"), Cifra.deB64(o.getString("k")),
                o.optString("ip").takeIf { it.isNotBlank() }, o.optInt("p", PUERTO)) }.getOrNull() ?: continue
            pares[p.id] = p
        }
    }

    @Synchronized
    private fun guardar() {
        val a = JSONArray()
        for (p in pares.values) a.put(JSONObject().put("id", p.id).put("n", p.nombre).put("ap", p.tipo).put("k", Cifra.b64(p.clave))
            .put("ip", p.ip ?: "").put("p", p.puerto))
        val j = JSONObject().put("pares", a)
        if (_nombre.value != EnlaceAparato.nombre(ctx)) j.put("nombre", _nombre.value)
        runCatching {
            val tmp = File(ctx.filesDir, "enlace.json.tmp")
            tmp.writeText(j.toString())
            reemplazar(tmp, archivo)
        }
    }

    fun renombrar(nombre: String) {
        val n = nombre.trim().take(40)
        _nombre.value = n.ifBlank { EnlaceAparato.nombre(ctx) }
        guardar()
        programarEstado()
    }

    // ------------------------------------------------------------ lo que ve la interfaz

    private fun publicar() {
        val lista = mutableListOf<Aparato>()
        for (p in pares.values) {
            val s = sesiones[p.id]
            lista += Aparato(p.id, p.nombre, p.tipo, true, s != null, if (s != null) remotos[p.id] else null, s?.ip ?: p.ip)
        }
        for (v in vistos.values) if (!pares.containsKey(v.id)) lista += Aparato(v.id, v.nombre, v.tipo, false, false, null, v.ip)
        _aparatos.value = lista.sortedWith(compareBy<Aparato>({ !it.enlazado }, { !it.conectado }, { it.nombre.lowercase() }))
    }

    fun nombreDe(id: String?): String = id?.let { pares[it]?.nombre ?: vistos[it]?.nombre ?: _aparatos.value.firstOrNull { a -> a.id == it }?.nombre } ?: _nombre.value

    fun tipoDe(id: String?): String = id?.let { pares[it]?.tipo ?: vistos[it]?.tipo ?: _aparatos.value.firstOrNull { a -> a.id == it }?.tipo } ?: miTipo

    /** Lo que suena en el aparato que mandas (para la interfaz y el mando del PC). */
    fun remoto(): Remoto? = _controlando.value?.let { remotos[it] }

    fun posicionRemota(): Long = remoto()?.posicion() ?: 0L

    fun vistaRemota(): EstadoMusica {
        val r = remoto() ?: return EstadoMusica()
        return EstadoMusica(cancion = r.cancion, sonando = r.sonando, duracion = r.duracion, siguientes = r.cola,
            aleatorio = r.aleatorio, repetir = r.repetir, desde = r.desde)
    }

    /** El ajuste de la letra de la canción en el aparato que suena (o null si suena aquí). */
    fun desfaseRemoto(c: Cancion): Long? = remoto()?.takeIf { it.cancion?.id == c.id }?.desfase

    /** Para RemotoPlayer: avisa cuando llega lo que suena en un aparato. */
    fun escucharEstados(f: (String) -> Unit): () -> Unit {
        synchronized(oyentes) { oyentes += f }
        return { synchronized(oyentes) { oyentes -= f } }
    }

    // ------------------------------------------------------------ encontrarse en la Wi-Fi

    private fun anuncio(): ByteArray = JSONObject().put("apolus", 2).put("id", yo).put("n", _nombre.value).put("ap", miTipo).put("p", PUERTO)
        .toString().toByteArray()

    private fun anunciar() {
        val datos = anuncio()
        runCatching {
            DatagramSocket().use { s ->
                s.broadcast = true
                val destinos = mutableSetOf<InetAddress>(InetAddress.getByName("255.255.255.255"))
                for (n in NetworkInterface.getNetworkInterfaces().toList()) {
                    if (!n.isUp || n.isLoopback) continue
                    for (a in n.interfaceAddresses) a.broadcast?.let { destinos += it }
                }
                for (d in destinos) runCatching { s.send(DatagramPacket(datos, datos.size, d, UDP)) }
            }
        }
    }

    private fun escucharUdp() {
        runCatching {
            DatagramSocket(null).use { s ->
                udp = s
                s.reuseAddress = true
                s.bind(InetSocketAddress(UDP))
                val buf = ByteArray(2048)
                while (!s.isClosed) {
                    val p = DatagramPacket(buf, buf.size)
                    if (runCatching { s.receive(p) }.isFailure) continue
                    val j = runCatching { JSONObject(String(p.data, p.offset, p.length)) }.getOrNull() ?: continue
                    if (j.optInt("apolus") != 2) continue
                    val id = j.optString("id")
                    if (id.isBlank() || id == yo) continue
                    val ip = p.address.hostAddress ?: continue
                    val puerto = j.optInt("p", PUERTO)
                    val nuevo = !vistos.containsKey(id)
                    vistos[id] = Visto(id, j.optString("n", "Apolus").take(40), j.optString("ap", "pc"), ip, puerto, System.currentTimeMillis())
                    if (pares.containsKey(id) && !sesiones.containsKey(id)) conectarLuego(id, ip, puerto)
                    if (nuevo) publicar()
                }
            }
        }
    }

    /** Pide a un aparato que diga quién es (cuando no aparece solo: «Conectar por IP»). */
    fun buscarIp(ip: String, alAcabar: (String?) -> Unit) {
        fondo.launch {
            val r = runCatching {
                Socket().use { s ->
                    s.connect(InetSocketAddress(ip.trim(), PUERTO), 2_500)
                    s.soTimeout = 4_000
                    escribir(s.getOutputStream(), JSONObject().put("apolus", 2).put("t", "quien").toString())
                    val j = JSONObject(leerLinea(BufferedInputStream(s.getInputStream()), 8192) ?: error("sin respuesta"))
                    val id = j.getString("id")
                    vistos[id] = Visto(id, j.optString("n", "Apolus").take(40), j.optString("ap", "pc"), ip.trim(), j.optInt("p", PUERTO), System.currentTimeMillis() + 60_000)
                    if (pares.containsKey(id)) conectarLuego(id, ip.trim(), j.optInt("p", PUERTO))
                    publicar()
                    j.optString("n", "Apolus")
                }
            }.getOrNull()
            principal.launch { alAcabar(r) }
        }
    }

    /** Las direcciones de este aparato en tu Wi-Fi (para escribirlas en el otro si no se ven). */
    fun misIps(): List<String> = runCatching {
        NetworkInterface.getNetworkInterfaces().toList().filter { it.isUp && !it.isLoopback && !it.isVirtual }
            .flatMap { it.inetAddresses.toList() }.filterIsInstance<Inet4Address>().filter { it.isSiteLocalAddress }
            .mapNotNull { it.hostAddress }.distinct()
    }.getOrDefault(emptyList())

    // ------------------------------------------------------------ las conexiones

    private class Sesion(val par: Par, val socket: Socket, val entrada: BufferedInputStream, val canal: Cifra.Canal, val iniciador: String) {
        val ip: String? = socket.inetAddress?.hostAddress
        private val cola = LinkedBlockingQueue<String>()
        @Volatile var viva = true

        init {
            thread(isDaemon = true, name = "Apolus-enlace-envio") {
                runCatching {
                    val out = socket.getOutputStream()
                    while (viva) {
                        val l = cola.poll(12, TimeUnit.SECONDS)
                        if (l == null) { enviar(JSONObject().put("t", "ping")); continue }
                        escribir(out, l)
                    }
                }
                cerrar()
            }
        }

        @Synchronized
        fun enviar(j: JSONObject) {
            if (viva) cola.offer(canal.cifrar(j.toString()))
        }

        fun cerrar() {
            viva = false
            runCatching { socket.close() }
        }
    }

    private fun conectarLuego(id: String, ip: String, puerto: Int) {
        if (!_activo.value || sesiones.containsKey(id) || !conectando.add(id)) return
        thread(isDaemon = true, name = "Apolus-enlace-salida") {
            try { conectar(id, ip, puerto) } finally { conectando.remove(id) }
        }
    }

    /** Llamo yo: me presento, compruebo que es él y él que soy yo, y a hablar. */
    private fun conectar(id: String, ip: String, puerto: Int) {
        val par = pares[id] ?: return
        val s = Socket()
        try {
            s.connect(InetSocketAddress(ip, puerto), 2_000)
            s.soTimeout = 6_000
            val ent = BufferedInputStream(s.getInputStream())
            val out = s.getOutputStream()
            val miNonce = Cifra.alAzar()
            escribir(out, JSONObject().put("apolus", 2).put("t", "hola").put("id", yo).put("n", _nombre.value).put("ap", miTipo).put("p", PUERTO)
                .put("r", miNonce).toString())
            val j = JSONObject(leerLinea(ent, 8192) ?: return s.close())
            if (j.optString("t") == "desconocido") {
                // ese aparato ya no te tiene: hay que volver a enlazar
                s.close()
                return
            }
            if (j.optString("t") != "hola" || j.optString("id") != id) return s.close()
            val suNonce = j.getString("r")
            if (!Cifra.iguales(j.optString("m"), Cifra.firma(par.clave, "S|$miNonce|$suNonce"))) return s.close()
            escribir(out, JSONObject().put("t", "prueba").put("m", Cifra.firma(par.clave, "C|$miNonce|$suNonce")).toString())
            val clave = Cifra.hmac(par.clave, "K|$miNonce|$suNonce")
            actualizarPar(par, j, ip)
            val sesion = Sesion(pares[id] ?: par, s, ent, Cifra.Canal(clave, true), yo)
            registrar(sesion)
            leer(sesion)
        } catch (e: Exception) {
            runCatching { s.close() }
        }
    }

    /** Me llaman: puede ser otro Apolus (hola, enlazar, quién eres) o un reproductor pidiendo audio (HTTP). */
    private fun atender(s: Socket) {
        try {
            s.soTimeout = 8_000
            val ent = BufferedInputStream(s.getInputStream())
            val primera = leerLinea(ent, 8192) ?: return s.close()
            if (primera.startsWith("GET ") || primera.startsWith("HEAD ")) return servirHttp(s, primera, ent)
            val j = JSONObject(primera)
            if (j.optInt("apolus") != 2) return s.close()
            when (j.optString("t")) {
                "quien" -> {
                    escribir(s.getOutputStream(), JSONObject().put("id", yo).put("n", _nombre.value).put("ap", miTipo).put("p", PUERTO).toString())
                    s.close()
                }
                "enlazar" -> recibirEnlace(s, ent, j)
                "hola" -> {
                    val id = j.optString("id")
                    val par = pares[id]
                    val out = s.getOutputStream()
                    if (par == null) {
                        escribir(out, JSONObject().put("t", "desconocido").put("id", yo).toString())
                        return s.close()
                    }
                    val suNonce = j.getString("r")
                    val miNonce = Cifra.alAzar()
                    escribir(out, JSONObject().put("t", "hola").put("id", yo).put("n", _nombre.value).put("ap", miTipo).put("p", PUERTO)
                        .put("r", miNonce).put("m", Cifra.firma(par.clave, "S|$suNonce|$miNonce")).toString())
                    val prueba = JSONObject(leerLinea(ent, 8192) ?: return s.close())
                    if (!Cifra.iguales(prueba.optString("m"), Cifra.firma(par.clave, "C|$suNonce|$miNonce"))) return s.close()
                    val clave = Cifra.hmac(par.clave, "K|$suNonce|$miNonce")
                    actualizarPar(par, j, s.inetAddress.hostAddress)
                    val sesion = Sesion(pares[id] ?: par, s, ent, Cifra.Canal(clave, false), id)
                    registrar(sesion)
                    leer(sesion)
                }
                else -> s.close()
            }
        } catch (e: Exception) {
            runCatching { s.close() }
        }
    }

    private fun actualizarPar(par: Par, j: JSONObject, ip: String?) {
        val n = j.optString("n").take(40).ifBlank { par.nombre }
        val ap = j.optString("ap").ifBlank { par.tipo }
        val p = j.optInt("p", par.puerto)
        if (n != par.nombre || ap != par.tipo || ip != par.ip || p != par.puerto) {
            pares[par.id] = Par(par.id, n, ap, par.clave, ip ?: par.ip, p)
            guardar()
        }
    }

    private fun registrar(s: Sesion) {
        val id = s.par.id
        val antes = sesiones[id]
        if (antes != null && antes.viva) {
            // los dos se han llamado a la vez: se queda la que empezó el de número más bajo (los dos eligen la misma)
            val preferido = minOf(yo, id)
            val quedarNueva = s.iniciador == preferido || antes.iniciador != preferido
            if (!quedarNueva) { s.cerrar(); return }
            antes.cerrar()
        }
        sesiones[id] = s
        s.socket.soTimeout = 40_000
        publicar()
        principal.launch {
            s.enviar(miEstado())
            s.enviar(JSONObject().put("t", "escuchas").put("e", Escuchas.paraEnlace(_nombre.value)))
        }
    }

    private fun leer(s: Sesion) {
        try {
            while (s.viva) {
                val l = leerLinea(s.entrada, 32 shl 20) ?: break
                val texto = s.canal.descifrar(l) ?: break
                recibir(s, JSONObject(texto))
            }
        } catch (e: Exception) {
        } finally {
            s.cerrar()
            if (sesiones.remove(s.par.id, s)) alCaer(s.par.id)
        }
    }

    private fun alCaer(id: String) {
        // si lo estabas mandando, se queda lo último que se vio (en pausa) mientras vuelve
        if (_controlando.value == id) remotos[id]?.let { remotos[id] = it.copy(pos = it.posicion(), sonando = false, recibido = Reloj.ms()) }
        else remotos.remove(id)
        publicar()
        avisar(id)
        if (_controlando.value == id) principal.launch {
            Mando.refrescar()
            // un corte corto (el móvil cambia de antena) no suelta el mando
            delay(10_000)
            if (_controlando.value == id && !sesiones.containsKey(id)) {
                controlar(null)
                Avisos.decir("Se ha perdido la conexión con «${nombreDe(id)}»")
            }
        }
    }

    // ------------------------------------------------------------ enlazar (la primera vez)

    /** Pide enlazarse con un aparato que se ve en la Wi-Fi. */
    fun enlazar(id: String) {
        val v = vistos[id] ?: return
        if (_enlazando.value?.fase == Fase.Esperando) return
        _enlazando.value = Enlazando(id, v.nombre, null, Fase.Conectando)
        thread(isDaemon = true, name = "Apolus-enlazar") {
            val s = Socket()
            socketEnlace = s
            val fase = try {
                s.connect(InetSocketAddress(v.ip, v.puerto), 2_500)
                s.soTimeout = 10_000
                val ent = BufferedInputStream(s.getInputStream())
                val out = s.getOutputStream()
                val kp = Cifra.parClaves()
                val mia = Cifra.publica(kp)
                escribir(out, JSONObject().put("apolus", 2).put("t", "enlazar").put("id", yo).put("n", _nombre.value).put("ap", miTipo)
                    .put("p", PUERTO).put("pub", mia).toString())
                val j = JSONObject(leerLinea(ent, 8192) ?: error("sin respuesta"))
                if (j.optString("t") == "ocupado") error("ocupado")
                val suya = j.getString("pub")
                val secreto = Cifra.mezclar(kp.private, suya)
                _enlazando.value = Enlazando(id, v.nombre, Cifra.codigo(secreto, mia, suya), Fase.Esperando)
                s.soTimeout = 70_000
                val r = JSONObject(leerLinea(ent, 8192) ?: error("sin respuesta"))
                if (r.optString("t") == "aceptado") {
                    pares[id] = Par(id, j.optString("n", v.nombre).take(40), j.optString("ap", v.tipo), Cifra.clave(secreto, mia, suya), v.ip, j.optInt("p", v.puerto))
                    guardar()
                    escribir(out, JSONObject().put("t", "listo").toString())
                    Fase.Hecho
                } else Fase.Rechazado
            } catch (e: Exception) {
                if (_enlazando.value == null) null else Fase.Fallo
            } finally {
                runCatching { s.close() }
                socketEnlace = null
            }
            if (fase != null && _enlazando.value?.id == id) _enlazando.value = _enlazando.value?.copy(fase = fase)
            if (fase == Fase.Hecho) { publicar(); pares[id]?.let { conectarLuego(id, it.ip ?: v.ip, it.puerto) } }
        }
    }

    fun cancelarEnlace() {
        _enlazando.value = null
        runCatching { socketEnlace?.close() }
    }

    /** Me piden enlazar: enseño el código y espero a que digas que sí (como mucho un minuto). */
    private fun recibirEnlace(s: Socket, ent: BufferedInputStream, j: JSONObject) {
        val out = s.getOutputStream()
        val id = j.optString("id")
        if (id.isBlank() || id == yo || _peticion.value != null) {
            escribir(out, JSONObject().put("t", "ocupado").toString())
            return s.close()
        }
        val kp = Cifra.parClaves()
        val mia = Cifra.publica(kp)
        val suya = j.getString("pub")
        escribir(out, JSONObject().put("t", "enlazar").put("id", yo).put("n", _nombre.value).put("ap", miTipo).put("p", PUERTO).put("pub", mia).toString())
        val secreto = Cifra.mezclar(kp.private, suya)
        val nombre = j.optString("n", "Apolus").take(40)
        val tipo = j.optString("ap", "pc")
        val futuro = CompletableFuture<Boolean>()
        respuesta = futuro
        _peticion.value = Peticion(id, nombre, tipo, Cifra.codigo(secreto, suya, mia))
        if (aceptarSolo) futuro.complete(true)
        val si = runCatching { futuro.get(60, TimeUnit.SECONDS) }.getOrDefault(false)
        _peticion.value = null
        respuesta = null
        try {
            escribir(out, JSONObject().put("t", if (si) "aceptado" else "rechazado").toString())
            if (si) {
                s.soTimeout = 8_000
                // solo se guarda si el otro también lo ha guardado (si canceló a la vez, no queda a medias)
                val listo = JSONObject(leerLinea(ent, 8192) ?: error("sin respuesta"))
                if (listo.optString("t") == "listo") {
                    pares[id] = Par(id, nombre, tipo, Cifra.clave(secreto, suya, mia), s.inetAddress.hostAddress, j.optInt("p", PUERTO))
                    guardar()
                    publicar()
                    principal.launch { Avisos.decir("Enlazado con «$nombre»") }
                }
            }
        } catch (e: Exception) {
        } finally {
            runCatching { s.close() }
        }
    }

    /** Tu respuesta a [peticion]. */
    fun responder(si: Boolean) {
        respuesta?.complete(si)
    }

    /** Deja de estar enlazado con ese aparato (y se lo dice, si está conectado). */
    fun olvidar(id: String) {
        sesiones[id]?.let { s ->
            s.enviar(JSONObject().put("t", "adios"))
            fondo.launch { delay(600); s.cerrar() }
        }
        pares.remove(id)
        guardar()
        if (_controlando.value == id) controlar(null)
        remotos.remove(id)
        publicar()
    }

    // ------------------------------------------------------------ hablar

    private fun difundir(j: JSONObject) {
        for (s in sesiones.values) s.enviar(j)
    }

    private fun difundirEscuchas() {
        if (sesiones.isEmpty()) return
        difundir(JSONObject().put("t", "escuchas").put("e", Escuchas.paraEnlace(_nombre.value)))
    }

    private var envio: Job? = null

    /** Cuenta a los demás lo que suena aquí (un poco después, para juntar varios cambios). */
    private fun programarEstado() {
        if (!_activo.value) return
        envio?.cancel()
        envio = principal.launch {
            delay(120)
            if (sesiones.isNotEmpty()) difundir(miEstado())
        }
    }

    fun ident(c: Cancion): JSONObject {
        val o = JSONObject().put("k", c.id).put("t", c.titulo).put("a", c.artista).put("al", c.album).put("d", c.duracion)
            .put("ty", c.tipo).put("kb", c.kbps)
        c.red?.let { o.put("r", it); c.portadaUrl?.let { u -> o.put("pu", u) } }
        Enlazadas.origen(c)?.let { (ap, k) -> o.put("o", ap).put("ok", k) }
        return o
    }

    /** Lo que suena aquí, para los demás (en el hilo principal: el mando del móvil solo responde ahí). */
    private fun miEstado(): JSONObject {
        val j = JSONObject().put("t", "estado").put("vol", EnlaceAparato.volumen(ctx).toDouble())
        _controlando.value?.let { return j.put("ctl", it) }
        val e = Mando.estado.value
        val c = e.cancion ?: return j
        val cola = JSONArray()
        for ((i, s) in e.siguientes.take(50)) cola.put(JSONArray().put(i).put(ident(s)))
        return j.put("c", ident(c)).put("pos", Mando.posicion()).put("son", e.sonando).put("dur", e.duracion).put("ale", e.aleatorio)
            .put("rep", e.repetir).put("desde", e.desde).put("desf", Sincronias.de(c)).put("cola", cola)
    }

    private fun recibir(s: Sesion, j: JSONObject) {
        val par = s.par
        when (j.optString("t")) {
            "estado" -> {
                val r = leerRemoto(j, par.id)
                principal.launch { alEstado(par.id, r) }
            }
            "orden" -> principal.launch { obedecer(j, par.id) }
            "tocar" -> {
                val a = j.optJSONArray("lista") ?: JSONArray()
                val lista = (0 until a.length()).mapNotNull { a.optJSONObject(it)?.let { o -> resolver(o, par.id) } }
                principal.launch { recibirTocar(par, lista, j) }
            }
            "pedir" -> principal.launch { darReproduccion(par.id) }
            "escuchas" -> j.optJSONObject("e")?.let { e -> if (Escuchas.combinar(e)) principal.launch { difundirEscuchasMenos(par.id) } }
            "adios" -> {
                pares.remove(par.id)
                guardar()
                s.cerrar()
                principal.launch { if (_controlando.value == par.id) controlar(null) }
            }
        }
    }

    private fun difundirEscuchasMenos(id: String) {
        val j = JSONObject().put("t", "escuchas").put("e", Escuchas.paraEnlace(_nombre.value))
        for (s in sesiones.values) if (s.par.id != id) s.enviar(j)
    }

    private fun leerRemoto(j: JSONObject, de: String): Remoto {
        val c = j.optJSONObject("c")?.let { resolver(it, de) }
        val cola = mutableListOf<Pair<Int, Cancion>>()
        j.optJSONArray("cola")?.let { a ->
            for (i in 0 until a.length()) {
                val par = a.optJSONArray(i) ?: continue
                resolver(par.optJSONObject(1) ?: continue, de)?.let { cola += par.optInt(0) to it }
            }
        }
        return Remoto(c, j.optBoolean("son"), j.optLong("pos"), Reloj.ms(), j.optLong("dur"), j.optBoolean("ale"), j.optInt("rep"),
            j.optString("desde"), j.optLong("desf"), j.optDouble("vol", 1.0).toFloat(), cola, j.optString("ctl").takeIf { it.isNotBlank() })
    }

    private fun avisar(id: String) {
        val l = synchronized(oyentes) { oyentes.toList() }
        for (f in l) f(id)
    }

    private fun alEstado(id: String, r: Remoto) {
        if (!sesiones.containsKey(id)) return
        remotos[id] = r
        publicar()
        avisar(id)
        if (_controlando.value == id) {
            // el que mandabas ha pasado la música a otro: le sigues (si es tuyo) o vuelves aquí
            val otro = r.controla
            if (otro != null && r.cancion == null) {
                controlar(if (otro != yo && sesiones.containsKey(otro)) otro else null)
                return
            }
            // lo seguías tú solo y allí ya no queda música: vuelve lo de aquí
            if (seguido == id && r.cancion == null) {
                controlar(null)
                return
            }
            Mando.refrescar()
        }
        if (!r.sonando) ignorarAuto -= id
        // en todos (móvil, tablet y PC): si aquí no suena nada y suena en otro, se ve y se manda aquí, como en Spotify.
        // Lo que toques entonces va a ese aparato; «Escuchar aquí» se trae la música.
        if (Op.enlaceSeguir.v && _controlando.value == null && r.sonando && r.cancion != null && r.controla == null &&
            id !in ignorarAuto && !Mando.estado.value.sonando) {
            controlar(id)
            seguido = id
        }
    }

    // ------------------------------------------------------------ las canciones de un aparato a otro

    private var indice: Map<String, List<Cancion>> = emptyMap()
    private var indiceDe: List<Cancion>? = null

    private fun claveCancion(t: String, a: String) = Biblioteca.normal(t) + "|" + Biblioteca.normal(Biblioteca.principal(a))

    /** La canción que manda otro aparato, como la tengas aquí: la misma de internet, la tuya o, si no, desde allí. */
    private fun resolver(o: JSONObject, de: String): Cancion? {
        val k = o.optLong("k")
        val titulo = o.optString("t")
        val artista = o.optString("a")
        val album = o.optString("al")
        val dur = o.optLong("d")
        val origen = o.optString("o").ifBlank { de }
        val claveOrigen = if (o.has("o")) o.optLong("ok") else k
        if (origen == yo) Biblioteca.cancion(claveOrigen)?.let { return it }
        val red = o.optString("r").takeIf { it.isNotBlank() }
        if (red != null && com.nocheconfy.apolus.red.Red.disponible) {
            val id = EnRed.idDe(red)
            return Biblioteca.cancion(id) ?: Cancion(
                id = id, titulo = titulo, artista = artista, album = album, albumId = EnRed.albumIdDe(album, artista), duracion = dur,
                carpeta = "", anadida = 0, pista = 0, tipo = o.optString("ty", "audio/mp4"), kbps = o.optInt("kb"), red = red,
                portadaUrl = o.optString("pu").takeIf { it.isNotBlank() },
            ).also { Enlazadas.poner(it) }
        }
        if (!sinCoincidir) {
            val todas = Biblioteca.canciones.value
            if (indiceDe !== todas) { indice = todas.groupBy { claveCancion(it.titulo, it.artista) }; indiceDe = todas }
            indice[claveCancion(titulo, artista)]?.minByOrNull { kotlin.math.abs(it.duracion - dur) }
                ?.takeIf { dur <= 0 || kotlin.math.abs(it.duracion - dur) < 6_000 }?.let { return it }
        }
        val desde = if (pares.containsKey(origen)) origen else de
        return Enlazadas.de(desde, if (desde == origen) claveOrigen else k, titulo, artista, album, dur, o.optString("ty", "audio/mpeg"), o.optInt("kb"))
    }

    /** La dirección en tu Wi-Fi de una canción o portada de otro aparato (apolus-enlace://… → http://…). */
    fun http(ruta: String): String? {
        if (!ruta.startsWith("${Enlazadas.ESQUEMA}://")) return ruta
        val resto = ruta.removePrefix("${Enlazadas.ESQUEMA}://")
        val id = resto.substringBefore('/')
        val camino = resto.substringAfter('/')
        val p = pares[id] ?: return null
        val ip = sesiones[id]?.ip ?: p.ip ?: return null
        return "http://$ip:${p.puerto}/$camino?t=${Cifra.token(p.clave)}"
    }

    // ------------------------------------------------------------ mandar desde aquí

    /** El aparato que se empezó a mandar solo (porque sonaba allí y aquí no), para soltarlo cuando allí acabe. */
    private var seguido: String? = null

    /** Cambia el aparato que mandas desde aquí (null: vuelve a sonar aquí). */
    private fun controlar(id: String?) {
        if (_controlando.value == id) return
        seguido = null
        _controlando.value = id
        Mando.alCambiarEnlace(id)
        Mando.refrescar()
        programarEstado()
        publicar()
    }

    /** Para el mando del PC: si estás mandando otro aparato, la orden va allí (true) y no suena aquí. */
    fun mandar(orden: String, datos: JSONObject.() -> Unit = {}): Boolean {
        if (ejecutando) return false
        val id = _controlando.value ?: return false
        val s = sesiones[id]
        if (s == null) {
            Avisos.decir("Esperando a «${nombreDe(id)}»…")
            return true
        }
        s.enviar(JSONObject().put("t", "orden").put("o", orden).apply(datos))
        // lo que se nota al momento (pausa, saltar) se ve ya, sin esperar a la respuesta
        remotos[id]?.let { r ->
            val ahora = r.posicion()
            val nuevo = when (orden) {
                "alternar" -> r.copy(sonando = !r.sonando, pos = ahora, recibido = Reloj.ms())
                "seguir" -> r.copy(sonando = true, pos = ahora, recibido = Reloj.ms())
                "pausar" -> r.copy(sonando = false, pos = ahora, recibido = Reloj.ms())
                "saltar" -> r.copy(pos = JSONObject().apply(datos).optLong("ms"), recibido = Reloj.ms())
                "vol" -> r.copy(volumen = JSONObject().apply(datos).optDouble("v", r.volumen.toDouble()).toFloat())
                else -> null
            }
            if (nuevo != null) { remotos[id] = nuevo; avisar(id); Mando.refrescar(); publicar() }
        }
        return true
    }

    private fun tocarJson(lista: List<Cancion>, inicio: Int, ms: Long, sonar: Boolean, desde: String, poner: Boolean, aleatorio: Boolean = false): JSONObject {
        val a = JSONArray()
        for (c in lista) a.put(ident(c))
        return JSONObject().put("t", "tocar").put("lista", a).put("i", inicio).put("ms", ms).put("son", sonar).put("desde", desde)
            .put("modo", if (poner) "poner" else "pasar").put("ale", aleatorio)
    }

    /** Para los mandos: tocar [lista] en el aparato que mandas (true si se ha mandado allí). */
    fun ponerEnOtro(lista: List<Cancion>, inicio: Int, aleatorio: Boolean, nombre: String): Boolean {
        if (ejecutando) return false
        val id = _controlando.value ?: return false
        val s = sesiones[id] ?: run { Avisos.decir("Esperando a «${nombreDe(id)}»…"); return true }
        s.enviar(tocarJson(lista, inicio, 0, true, nombre, poner = true, aleatorio = aleatorio))
        return true
    }

    /**
     * «Escuchar en…»: pasa lo que suena (aquí o en el aparato que mandas) a [destino], o lo trae aquí (null). El que lo
     * tenía se pausa y queda de mando.
     */
    fun escucharEn(destino: String?) {
        val ctl = _controlando.value
        if (destino == null && ctl == null) {
            // aquí no suena nada y en otro sí: «este aparato» es traerla aquí
            if (!Mando.estado.value.sonando) remotos.entries.firstOrNull { it.value.sonando && it.value.cancion != null && sesiones.containsKey(it.key) }
                ?.let { traerDe(it.key) }
            return
        }
        if (destino == ctl) return
        if (destino == null) {
            traerDe(ctl!!)
            return
        }
        val s = sesiones[destino] ?: run { Avisos.decir("«${nombreDe(destino)}» no está conectado"); return }
        if (ctl != null) {
            // de un aparato a otro (p. ej. del PC a la tablet): lo de allí, tal cual
            val r = remotos[ctl]
            if (r?.cancion != null) {
                s.enviar(tocarJson(listOf(r.cancion) + r.cola.map { it.second }, 0, r.posicion(), r.sonando, r.desde, poner = false))
                sesiones[ctl]?.enviar(JSONObject().put("t", "orden").put("o", "pausar"))
            }
        } else {
            val e = Mando.estado.value
            val c = e.cancion
            if (c != null) s.enviar(tocarJson(listOf(c) + e.siguientes.map { it.second }, 0, Mando.posicion(), e.sonando, e.desde, poner = false))
        }
        ignorarAuto -= destino
        controlar(destino)
    }

    /**
     * «Reproducir en…» (el menú de una canción): pone [lista] desde [inicio] en [destino] (null = en este aparato). Lo
     * que sonaba en otro sitio se pausa; si es otro aparato, este queda de mando de aquel (como «Escuchar en»).
     */
    fun tocarEn(destino: String?, lista: List<Cancion>, inicio: Int, nombre: String) {
        if (lista.isEmpty()) return
        val ctl = _controlando.value
        if (destino == null) {
            if (ctl != null) {
                sesiones[ctl]?.enviar(JSONObject().put("t", "orden").put("o", "pausar"))
                ignorarAuto += ctl
                controlar(null)
            }
            Mando.tocar(lista, inicio, nombre = nombre)
            return
        }
        val s = sesiones[destino] ?: run { Avisos.decir("«${nombreDe(destino)}» no está conectado"); return }
        if (ctl != null && ctl != destino) sesiones[ctl]?.enviar(JSONObject().put("t", "orden").put("o", "pausar"))
        s.enviar(tocarJson(lista, inicio, 0, true, nombre, poner = true))
        ignorarAuto -= destino
        // (aquí se pausa, si sonaba: Mando.alCambiarEnlace)
        controlar(destino)
    }

    /** Trae aquí lo que suena en [id] (lo mandes o no desde aquí): allí se pausa y queda de mando de este. */
    fun traerDe(id: String) {
        val s = sesiones[id] ?: run { Avisos.decir("«${nombreDe(id)}» no está conectado"); return }
        ignorarAuto += id
        if (_controlando.value != null) controlar(null)
        s.enviar(JSONObject().put("t", "pedir"))
    }

    /** Me pasan la música: suena aquí desde el mismo punto. */
    private fun recibirTocar(par: Par, lista: List<Cancion>, j: JSONObject) {
        if (lista.isEmpty()) return
        if (_controlando.value != null) controlar(null)
        ejecutando = true
        try {
            if (j.optString("modo") == "poner") Mando.tocar(lista, j.optInt("i"), j.optBoolean("ale"), j.optString("desde"))
            else Mando.recibir(lista, j.optInt("i").coerceIn(lista.indices), j.optString("desde"), j.optLong("ms"), j.optBoolean("son", true))
        } finally {
            ejecutando = false
        }
        if (j.optString("modo") != "poner") Avisos.decir("Ahora suena aquí (desde «${par.nombre}»)")
        programarEstado()
    }

    /** Otro aparato quiere lo que suena aquí: se lo paso, me pauso y quedo de mando. */
    private fun darReproduccion(id: String) {
        val s = sesiones[id] ?: return
        val e = Mando.estado.value
        val c = e.cancion ?: return
        s.enviar(tocarJson(listOf(c) + e.siguientes.map { it.second }, 0, Mando.posicion(), e.sonando, e.desde, poner = false))
        if (e.sonando) obedecer(JSONObject().put("o", "pausar"), id)
        ignorarAuto -= id
        controlar(id)
    }

    /** Una orden de otro aparato, para lo que suena aquí. */
    private fun obedecer(j: JSONObject, de: String) {
        if (_controlando.value != null) return
        ejecutando = true
        try {
            val e = Mando.estado.value
            when (j.optString("o")) {
                "alternar" -> Mando.alternar()
                "seguir" -> if (!e.sonando) Mando.alternar()
                "pausar" -> if (e.sonando) Mando.alternar()
                "siguiente" -> Mando.siguiente()
                "anterior" -> Mando.anterior()
                // la de antes aunque esta vaya por la mitad (deslizar a pantalla completa en la tablet)
                "antes" -> Mando.cancionAnterior()
                "saltar" -> Mando.saltar(j.optLong("ms"))
                "irA" -> Mando.irA(j.optInt("i"))
                "quitar" -> Mando.quitar(j.optInt("i"))
                "mover" -> Mando.mover(j.optInt("de"), j.optInt("a"))
                "aleatorio" -> if (e.aleatorio != j.optBoolean("si")) Mando.aleatorio()
                "repetir" -> {
                    val orden = listOf(com.nocheconfy.apolus.musica.Repetir.NO, com.nocheconfy.apolus.musica.Repetir.TODAS, com.nocheconfy.apolus.musica.Repetir.UNA)
                    val pasos = (orden.indexOf(j.optInt("modo")) - orden.indexOf(e.repetir) + 3) % 3
                    repeat(pasos) { Mando.repetir() }
                }
                "vol" -> EnlaceAparato.ponerVolumen(ctx, j.optDouble("v", 1.0).toFloat().coerceIn(0f, 1f))
                "alFinal" -> j.optJSONObject("c")?.let { o -> resolver(o, de)?.let { Mando.alFinal(it) } }
                "despues" -> j.optJSONObject("c")?.let { o -> resolver(o, de)?.let { Mando.despues(it) } }
                "ahora" -> j.optJSONObject("c")?.let { o -> resolver(o, de)?.let { Mando.ahora(it) } }
            }
        } finally {
            ejecutando = false
        }
        programarEstado()
    }


    // ------------------------------------------------------------ el audio y las portadas para los demás (HTTP)

    private fun servirHttp(s: Socket, primera: String, ent: BufferedInputStream) {
        s.use { sock ->
            sock.soTimeout = 20_000
            val cabeceras = HashMap<String, String>()
            while (true) {
                val l = leerLinea(ent, 8192) ?: break
                if (l.isEmpty()) break
                val i = l.indexOf(':')
                if (i > 0) cabeceras[l.substring(0, i).trim().lowercase()] = l.substring(i + 1).trim()
            }
            val partes = primera.split(' ')
            val soloCabeceras = partes[0] == "HEAD"
            val camino = partes.getOrElse(1) { "/" }
            val ruta = camino.substringBefore('?')
            val token = camino.substringAfter('?', "").split('&').firstOrNull { it.startsWith("t=") }?.substring(2) ?: ""
            val out = sock.getOutputStream()
            fun responder(estado: String, tipo: String = "text/plain", largo: Long = 0, extra: String = "") =
                out.write(("HTTP/1.1 $estado\r\nContent-Type: $tipo\r\nContent-Length: $largo\r\nAccept-Ranges: bytes\r\n${extra}Connection: close\r\n\r\n").toByteArray())
            if (token.isBlank() || pares.values.none { Cifra.iguales(Cifra.token(it.clave), token) }) return responder("403 Forbidden")
            val trozos = ruta.trim('/').split('/')
            val c = trozos.getOrNull(1)?.toLongOrNull()?.let { Biblioteca.cancion(it) } ?: return responder("404 Not Found")
            when (trozos[0]) {
                "portada" -> {
                    val b = runCatching { EnlaceAparato.portada(ctx, c) }.getOrNull() ?: return responder("404 Not Found")
                    responder("200 OK", "image/jpeg", b.size.toLong())
                    if (!soloCabeceras) out.write(b)
                }
                "audio" -> {
                    val a = runCatching { EnlaceAparato.abrirAudio(ctx, c) }.getOrNull() ?: return responder("404 Not Found")
                    try {
                        val rango = cabeceras["range"]?.removePrefix("bytes=")?.split(',')?.firstOrNull()?.trim()
                        var desde = 0L
                        var hasta = a.tam - 1
                        if (rango != null) {
                            val ini = rango.substringBefore('-').toLongOrNull()
                            val fin = rango.substringAfter('-').toLongOrNull()
                            if (ini == null && fin != null) { desde = (a.tam - fin).coerceAtLeast(0) } else {
                                desde = ini ?: 0
                                if (fin != null) hasta = minOf(fin, a.tam - 1)
                            }
                            if (desde >= a.tam) return responder("416 Range Not Satisfiable", extra = "Content-Range: bytes */${a.tam}\r\n")
                        }
                        val largo = hasta - desde + 1
                        if (rango != null) responder("206 Partial Content", a.tipo, largo, "Content-Range: bytes $desde-$hasta/${a.tam}\r\n")
                        else responder("200 OK", a.tipo, largo)
                        if (!soloCabeceras) {
                            val canal = Channels.newChannel(out)
                            var hecho = 0L
                            while (hecho < largo) {
                                val n = a.canal.transferTo(desde + hecho, largo - hecho, canal)
                                if (n <= 0) break
                                hecho += n
                            }
                        }
                    } finally {
                        a.cerrar()
                    }
                }
                else -> responder("404 Not Found")
            }
            out.flush()
        }
    }

    // ------------------------------------------------------------ pruebas (sin interfaz)

    /** Para las pruebas en el PC: conecta con otro Apolus de prueba en 127.0.0.1 y se enlaza (los dos aceptan solos). */
    fun probarEnlace(puerto: Int, alAcabar: (Boolean) -> Unit) {
        fondo.launch {
            val ok = runCatching {
                Socket().use { s ->
                    s.connect(InetSocketAddress("127.0.0.1", puerto), 2_000)
                    s.soTimeout = 4_000
                    escribir(s.getOutputStream(), JSONObject().put("apolus", 2).put("t", "quien").toString())
                    val j = JSONObject(leerLinea(BufferedInputStream(s.getInputStream()), 8192)!!)
                    vistos[j.getString("id")] = Visto(j.getString("id"), j.optString("n"), j.optString("ap"), "127.0.0.1", puerto, System.currentTimeMillis() + 600_000)
                    j.getString("id")
                }
            }.getOrNull()
            if (ok == null) { alAcabar(false); return@launch }
            enlazar(ok)
            repeat(100) {
                delay(100)
                val f = _enlazando.value?.fase
                if (f == Fase.Hecho && sesiones.containsKey(ok)) { alAcabar(true); return@launch }
                if (f == Fase.Rechazado || f == Fase.Fallo) { alAcabar(false); return@launch }
            }
            alAcabar(false)
        }
    }

    /**
     * Para las capturas (sin red): un móvil que suena, una tablet y un PC sin enlazar. [modo]: «mando» (lo mandas desde
     * aquí), «peticion» (te piden enlazar), «enlazando» (esperando a que acepten) o nada.
     */
    fun simular(modo: String, tipo: String) {
        miTipo = tipo
        _nombre.value = if (tipo == "pc") "PC" else "Galaxy A57"
        _activo.value = true
        val c = Mando.estado.value.cancion
        val cola = Biblioteca.canciones.value.filter { it.id != c?.id }.take(6).mapIndexed { i, s -> i + 1 to s }
        val r = Remoto(c, true, 84_000, Reloj.ms(), c?.duracion ?: 0, false, 0, "Tu biblioteca", 0, 0.6f, cola, null)
        val otro = if (tipo == "pc") "sim-movil" else "sim-pc"
        remotos[otro] = r
        _aparatos.value = listOf(
            Aparato(otro, if (tipo == "pc") "Galaxy A57" else "PC", if (tipo == "pc") "movil" else "pc", true, true, r, "192.168.1.34"),
            Aparato("sim-tablet", "Galaxy Tab S9", "tablet", true, true, null, "192.168.1.40"),
            Aparato("sim-salon", "PC del salón", "pc", false, false, null, "192.168.1.52"),
        )
        when (modo) {
            "mando" -> { _controlando.value = otro; Mando.alCambiarEnlace(otro); Mando.refrescar() }
            "peticion" -> _peticion.value = Peticion("sim-tablet", "Galaxy Tab S9", "tablet", "482913")
            "enlazando" -> _enlazando.value = Enlazando("sim-salon", "PC del salón", "482913", Fase.Esperando)
        }
    }

    /** Para las pruebas: el id del primer aparato conectado. */
    fun primero(): String? = sesiones.keys.firstOrNull()

    // ------------------------------------------------------------ piezas

    internal fun escribir(out: OutputStream, linea: String) {
        out.write(linea.toByteArray(Charsets.UTF_8))
        out.write('\n'.code)
        out.flush()
    }

    /** Una línea (hasta \n), como mucho de [max] bytes; null si se acaba la conexión antes. */
    internal fun leerLinea(ent: InputStream, max: Int): String? {
        val b = java.io.ByteArrayOutputStream(256)
        while (true) {
            val c = ent.read()
            if (c < 0) return if (b.size() == 0) null else b.toString("UTF-8")
            if (c == '\n'.code) break
            if (c != '\r'.code) b.write(c)
            if (b.size() > max) throw java.io.IOException("línea demasiado larga")
        }
        return b.toString("UTF-8")
    }
}
