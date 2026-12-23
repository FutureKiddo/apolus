// El mando de Apolus en el PC: la cola, el aleatorio, repetir y lo que suena, con las mismas funciones que el mando
// del móvil (que habla con Media3), para que la interfaz compartida sea igual. Suena con Motor (ffmpeg); las de
// internet pasan por ProxyRed (o por su archivo si están guardadas). También cuenta lo escuchado (Eco, Olimpo, «Tú») y
// recuerda la cola y por dónde iba al cerrar (estado.json, como en el móvil).
package com.nocheconfy.apolus.musica

import com.nocheconfy.apolus.datos.Biblioteca
import com.nocheconfy.apolus.datos.Cancion
import com.nocheconfy.apolus.datos.Descargas
import com.nocheconfy.apolus.datos.EnRed
import com.nocheconfy.apolus.datos.Escuchas
import com.nocheconfy.apolus.datos.Op
import com.nocheconfy.apolus.enlace.Enlace
import com.nocheconfy.apolus.red.Red
import com.nocheconfy.apolus.plataforma.Contexto
import com.nocheconfy.apolus.ui.Avisos
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

object Mando {
    private val _estado = MutableStateFlow(EstadoMusica())
    val estado: StateFlow<EstadoMusica> = _estado.asStateFlow()

    private val motor = Motor()
    private val alcance = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    /** La cola en su orden (los números que usa la interfaz para irA, quitar y mover). */
    private val cola = mutableListOf<Cancion>()
    /** El orden en que suena (con el aleatorio, mezclado): posiciones de [cola]. */
    private var orden = mutableListOf<Int>()
    private var pos = -1
    private var mezclar = false
    private var modoRepetir = Repetir.NO
    private var desde = ""
    private var sonando = false
    private var fallosSeguidos = 0

    // «Reproducción automática» (ver Continuar)
    /** sube cada vez que pones otra cola: lo que llegue para la de antes ya no se añade */
    private var generacion = 0
    /** buscando ya las que seguirán a esta cola (para no pedirlas dos veces) */
    private var buscandoMas: kotlinx.coroutines.Job? = null
    /** la cola se ha acabado mientras se buscaban: en cuanto lleguen, suenan */
    private var esperandoMas = false

    // lo escuchado de la canción de ahora
    private var tramoDesde = 0L
    private var acumulado = 0L
    private var contada = false

    init {
        // la siguiente ya suena (mezclada con la que acababa o justo detrás): se pasa a ella sin parar el motor
        motor.alCruzar = { id, sesion -> alcance.launch { alCruzar(id, sesion) } }
        // cada segundo: la barra y la letra piden la posición solas; aquí se apunta lo escuchado y se guarda el estado
        alcance.launch {
            var n = 0
            while (true) {
                delay(1000)
                if (++n % 15 == 0) { cerrarTramo(); guardar() }
            }
        }
    }

    private val actual: Cancion? get() = orden.getOrNull(pos)?.let { cola.getOrNull(it) }

    fun desdeActual() = desde

    /** Para las pruebas: cómo arrancó y si se cortó la que suena. */
    fun diagnostico() = motor.diagnostico()

    fun ponerDesde(n: String) {
        desde = n
        refrescar()
    }

    fun posicion(): Long = when {
        Enlace.controlando.value != null -> Enlace.posicionRemota()
        actual == null -> 0
        else -> motor.posicionMs().coerceAtLeast(0)
    }

    fun refrescar() {
        // mandando otro aparato (Enlace): se ve lo que suena allí
        if (Enlace.controlando.value != null) { _estado.value = Enlace.vistaRemota(); return }
        // lo que va después, para que el motor lo arranque antes de que acabe esta
        motor.siguiente = proxima()
        val c = actual?.let { Biblioteca.cancion(it.id) ?: it }
        val siguientes = mutableListOf<Pair<Int, Cancion>>()
        for (k in pos + 1 until orden.size) {
            if (siguientes.size >= 200) break
            val i = orden[k]
            cola.getOrNull(i)?.let { siguientes += i to (Biblioteca.cancion(it.id) ?: it) }
        }
        _estado.value = EstadoMusica(
            cancion = c, sonando = sonando, duracion = c?.duracion ?: 0, siguientes = siguientes,
            aleatorio = mezclar, repetir = modoRepetir, desde = desde,
        )
    }

    /** Pone [lista] empezando por [inicio] (o en aleatorio). [nombre]: de dónde suena («Eco», un álbum…). */
    fun tocar(lista: List<Cancion>, inicio: Int = 0, aleatorio: Boolean = false, nombre: String = "") {
        if (lista.isEmpty()) return
        if (Enlace.ponerEnOtro(lista, inicio, aleatorio, nombre)) return
        EnRed.recordar(lista)
        desde = nombre
        mezclar = aleatorio || (Op.mantenerAleatorio.v && mezclar)
        generacion++
        cola.clear()
        cola += lista
        val primera = if (aleatorio) lista.indices.random() else inicio.coerceIn(lista.indices)
        orden = if (mezclar) (listOf(primera) + cola.indices.filter { it != primera }.shuffled()).toMutableList() else cola.indices.toMutableList()
        pos = if (mezclar) 0 else primera
        empezar(0, true)
    }

    /** Lo que te pasa otro aparato (Enlace): la cola tal cual, desde el punto [ms], sonando o en pausa. */
    fun recibir(lista: List<Cancion>, inicio: Int, nombre: String, ms: Long, sonar: Boolean) {
        if (lista.isEmpty()) return
        EnRed.recordar(lista)
        desde = nombre
        mezclar = false
        generacion++
        cola.clear()
        cola += lista
        orden = cola.indices.toMutableList()
        pos = inicio.coerceIn(lista.indices)
        empezar(ms.coerceAtLeast(0), sonar)
    }

    /** El Enlace avisa de que mandas otro aparato (aquí se pausa) o de que vuelves a este. */
    fun alCambiarEnlace(aparato: String?) {
        if (aparato != null && sonando) {
            cerrarTramo()
            motor.pausar()
            sonando = false
            guardar()
        }
        refrescar()
    }

    fun alternar() {
        if (Enlace.mandar("alternar")) return
        if (actual == null) return
        if (!motor.activo) { empezar(posicion().takeIf { it < (actual?.duracion ?: 0) - 1000 } ?: 0, true); return }
        if (motor.pausa) {
            motor.seguir()
            sonando = true
            tramoDesde = System.currentTimeMillis()
            seguirSiAcaba()
        } else {
            cerrarTramo()
            motor.pausar()
            sonando = false
            guardar()
        }
        refrescar()
    }

    fun siguiente() {
        if (Enlace.mandar("siguiente")) return
        if (orden.isEmpty()) return
        if (pos + 1 < orden.size) { pos++; empezar(0, true) }
        else if (modoRepetir == Repetir.TODAS) { pos = 0; empezar(0, true) }
    }

    fun anterior() {
        if (Enlace.mandar("anterior")) return
        if (orden.isEmpty()) return
        if (posicion() > 3000 || pos == 0) empezar(0, true) else { pos--; empezar(0, true) }
    }

    /** La canción de antes, aunque esta vaya ya por la mitad (al deslizar el reproductor a pantalla completa). */
    fun cancionAnterior() {
        if (Enlace.mandar("antes")) return
        if (orden.isEmpty()) return
        if (pos > 0) pos-- else if (modoRepetir == Repetir.TODAS) pos = orden.lastIndex
        empezar(0, true)
    }

    fun saltar(ms: Long) {
        if (Enlace.mandar("saltar") { put("ms", ms.coerceAtLeast(0)) }) return
        if (actual == null) return
        empezar(ms.coerceAtLeast(0), sonando)
    }

    fun irA(indice: Int) {
        if (Enlace.mandar("irA") { put("i", indice) }) return
        val k = orden.indexOf(indice)
        if (k < 0) return
        pos = k
        empezar(0, true)
    }

    fun quitar(indice: Int) {
        if (Enlace.mandar("quitar") { put("i", indice) }) return
        if (indice !in cola.indices) return
        val esActual = orden.getOrNull(pos) == indice
        cola.removeAt(indice)
        val k = orden.indexOf(indice)
        orden = orden.filter { it != indice }.map { if (it > indice) it - 1 else it }.toMutableList()
        if (k in 0 until pos) pos--
        if (esActual) { if (pos >= orden.size) { pos = orden.size - 1; parar() } else empezar(0, sonando) }
        refrescar()
    }

    /** Mueve la canción de la posición [desde] a [hasta] de la cola (en el orden en que suena). */
    fun mover(desde: Int, hasta: Int) {
        if (Enlace.mandar("mover") { put("de", desde); put("a", hasta) }) return
        if (desde !in cola.indices || hasta !in cola.indices || desde == hasta) return
        if (mezclar) {
            val a = orden.indexOf(desde)
            val b = orden.indexOf(hasta)
            if (a < 0 || b < 0) return
            val x = orden.removeAt(a)
            orden.add(b, x)
            if (a == pos) pos = b else if (a < pos && b >= pos) pos-- else if (a > pos && b <= pos) pos++
        } else {
            val actualIdx = orden.getOrNull(pos)
            val c = cola.removeAt(desde)
            cola.add(hasta, c)
            orden = cola.indices.toMutableList()
            pos = when (actualIdx) {
                desde -> hasta
                null -> pos
                else -> if (desde < actualIdx && hasta >= actualIdx) actualIdx - 1 else if (desde > actualIdx && hasta <= actualIdx) actualIdx + 1 else actualIdx
            }
        }
        refrescar()
    }

    /** Añade [c] al final de la cola. */
    fun alFinal(c: Cancion) {
        if (Enlace.mandar("alFinal") { put("c", Enlace.ident(c)) }) return
        EnRed.recordar(listOf(c))
        if (cola.isEmpty()) return tocar(listOf(c))
        cola += c
        orden += cola.lastIndex
        refrescar()
    }

    /** Añade [c] justo después de la que suena. */
    fun despues(c: Cancion) {
        if (Enlace.mandar("despues") { put("c", Enlace.ident(c)) }) return
        EnRed.recordar(listOf(c))
        if (cola.isEmpty()) return tocar(listOf(c))
        val i = (orden.getOrNull(pos) ?: cola.lastIndex) + 1
        cola.add(i, c)
        orden = orden.map { if (it >= i) it + 1 else it }.toMutableList()
        orden.add(pos + 1, i)
        refrescar()
    }

    /** «Reproducir ahora» (el menú de una canción): [c] suena ya, sin perder la cola (entra justo después de la que sonaba). */
    fun ahora(c: Cancion) {
        if (Enlace.mandar("ahora") { put("c", Enlace.ident(c)) }) return
        EnRed.recordar(listOf(c))
        if (cola.isEmpty()) return tocar(listOf(c))
        despues(c)
        pos = (pos + 1).coerceAtMost(orden.lastIndex)
        empezar(0, true)
    }

    fun aleatorio() {
        if (Enlace.mandar("aleatorio") { put("si", !_estado.value.aleatorio) }) return
        mezclar = !mezclar
        val ahora = orden.getOrNull(pos) ?: 0
        if (mezclar) {
            val resto = cola.indices.filter { it != ahora }.shuffled()
            orden = (listOf(ahora) + resto).toMutableList()
            pos = 0
        } else {
            orden = cola.indices.toMutableList()
            pos = ahora
        }
        refrescar()
    }

    fun repetir() {
        if (Enlace.mandar("repetir") {
                put("modo", when (_estado.value.repetir) { Repetir.NO -> Repetir.TODAS; Repetir.TODAS -> Repetir.UNA; else -> Repetir.NO })
            }) return
        modoRepetir = when (modoRepetir) {
            Repetir.NO -> Repetir.TODAS
            Repetir.TODAS -> Repetir.UNA
            else -> Repetir.NO
        }
        refrescar()
    }

    // ------------------------------------------------------------ sonar

    private fun fuente(c: Cancion): String? {
        c.archivo?.let { if (File(it).exists()) return it }
        // las de otro aparato enlazado: por su dirección en tu Wi-Fi
        c.ruta?.let { return if (it.startsWith(com.nocheconfy.apolus.datos.Enlazadas.ESQUEMA)) Enlace.http(it) else it }
        val v = c.red ?: return null
        Descargas.archivoDe(Contexto.app, v)?.let { return it.path }
        return ProxyRed.url(v)
    }

    /** Deja [lista] puesta en pausa en [inicio] (sin sonar). */
    fun preparar(lista: List<Cancion>, inicio: Int = 0, nombre: String = "") {
        if (lista.isEmpty()) return
        EnRed.recordar(lista)
        desde = nombre
        generacion++
        cola.clear()
        cola += lista
        orden = cola.indices.toMutableList()
        pos = inicio.coerceIn(lista.indices)
        empezar(0, false)
    }

    private fun empezar(ms: Long, sonar: Boolean) {
        cerrarTramo()
        val c = actual ?: return parar()
        val f = fuente(c) ?: return fallo(c, "No se encuentra el archivo")
        if (ms == 0L) { acumulado = 0; contada = false }
        sonando = sonar
        tramoDesde = if (sonar) System.currentTimeMillis() else 0
        // «Igualar el volumen»: lo medido de esta canción (si aún no, se mide ahora y se aplica poco a poco)
        val g = Sonoridad.ganancia(c)
        medirSiFalta(c, f)
        prepararSiguiente()
        // la letra ajustada a tu versión, si dura distinto que la del disco
        SincroAuto.revisar(c)
        motor.abrir(c.id, f, ms, sonar, g ?: 1f,
            alAcabar = { acaba -> alcance.launch { if (actual?.id == acaba) alAcabar() } },
            alFallar = { falla, m -> alcance.launch { actual?.takeIf { it.id == falla }?.let { fallo(it, m) } } },
        )
        fallosSeguidos = 0
        refrescar()
        guardar()
        if (sonar) seguirSiAcaba()
    }

    /**
     * «Reproducción automática»: si la que empieza es la última de la cola (y no se repite nada), se buscan ya
     * canciones parecidas y se añaden detrás, para que al acabar esta siga sonando (con su fundido, como las demás).
     */
    private fun seguirSiAcaba() {
        if (Enlace.controlando.value != null || orden.isEmpty()) return
        if (!com.nocheconfy.apolus.datos.Continuar.toca(modoRepetir == Repetir.NO, pos == orden.lastIndex)) return
        if (buscandoMas?.isActive == true) return
        val vez = generacion
        val base = orden.mapNotNull { cola.getOrNull(it) }
        buscandoMas = alcance.launch {
            val mas = runCatching { com.nocheconfy.apolus.datos.Continuar.parecidas(base) }.getOrDefault(emptyList())
            // mientras tanto has puesto otra cola, o ya no es la última (has añadido tú más): nada que hacer
            if (vez != generacion || mas.isEmpty()) { esperandoMas = false; return@launch }
            val desde0 = cola.size
            val ultima = orden.lastIndex
            cola += mas
            orden.addAll(desde0 until cola.size)
            // se acabó mientras se buscaban (y sigue en la última): suena ya la primera de las nuevas
            if (esperandoMas && pos == ultima) {
                esperandoMas = false
                pos++
                empezar(0, true)
            } else {
                esperandoMas = false
                prepararSiguiente()
                refrescar()
                guardar()
            }
        }
    }

    /** «Igualar el volumen» de [c] si aún no está medida: se mide ahora (sonando ya) y se aplica poco a poco. */
    private fun medirSiFalta(c: Cancion, f: String) {
        if (Sonoridad.ganancia(c) != null || f.startsWith("http")) return
        alcance.launch { Sonoridad.medir(c, f)?.let { motor.igualar(c.id, it) } }
    }

    /**
     * La siguiente de la cola, para que esté lista cuando suene: medida y, si es de internet, con su audio ya pedido a
     * YouTube (pedirlo es casi todo lo que tardaba en sonar al pasar de canción: 1,5–2,7 s) y su primer trozo bajado.
     */
    private fun prepararSiguiente() {
        orden.getOrNull(pos + 1)?.let { cola.getOrNull(it) }?.let { sig ->
            val fs = fuente(sig)
            if (Sonoridad.ganancia(sig) == null) fs?.takeIf { !it.startsWith("http") }?.let {
                alcance.launch { Sonoridad.medir(sig, it)?.let { g -> motor.igualar(sig.id, g); refrescar() } }
            }
            val v = sig.red
            if (v != null && fs != null && ProxyRed.esSuya(fs)) ProxyRed.preparar(v)
        }
    }

    /** Lo que sonará al acabar esta (lo mismo que haría alAcabar), para que el motor lo arranque antes y lo enlace. */
    private fun proxima(): Motor.Proxima? {
        if (pos !in orden.indices) return null
        val i = when {
            modoRepetir == Repetir.UNA -> pos
            pos + 1 < orden.size -> pos + 1
            modoRepetir == Repetir.TODAS -> 0
            else -> return null
        }
        val sig = orden.getOrNull(i)?.let { cola.getOrNull(it) } ?: return null
        val f = fuente(sig) ?: return null
        val a = actual
        return Motor.Proxima(sig.id, f, Sonoridad.ganancia(sig) ?: 1f, a != null && i == pos + 1 && a.seguidaEnDisco(sig))
    }

    /** La siguiente ya suena (ha entrado mezclándose con la que acababa, o justo detrás): se pasa a ella sin parar nada. */
    private fun alCruzar(id: Long, sesion: Int) {
        if (sesion != motor.sesion) return // mientras tanto has puesto tú otra
        cerrarTramo()
        val i = when {
            modoRepetir == Repetir.UNA -> pos
            pos + 1 < orden.size -> pos + 1
            modoRepetir == Repetir.TODAS && orden.isNotEmpty() -> 0
            else -> -1
        }
        // la que el motor ha puesto (si la cola cambió justo en ese momento, se busca)
        pos = if (i >= 0 && cola.getOrNull(orden[i])?.id == id) i
        else orden.indices.firstOrNull { cola.getOrNull(orden[it])?.id == id } ?: return
        val c = actual ?: return
        acumulado = 0
        contada = false
        tramoDesde = if (sonando) System.currentTimeMillis() else 0
        fuente(c)?.let { medirSiFalta(c, it) }
        prepararSiguiente()
        SincroAuto.revisar(c)
        fallosSeguidos = 0
        refrescar()
        guardar()
        seguirSiAcaba()
    }

    private fun alAcabar() {
        cerrarTramo()
        when {
            modoRepetir == Repetir.UNA -> empezar(0, true)
            pos + 1 < orden.size -> { pos++; empezar(0, true) }
            modoRepetir == Repetir.TODAS && orden.isNotEmpty() -> { pos = 0; empezar(0, true) }
            else -> {
                sonando = false; refrescar(); guardar()
                // «Reproducción automática»: si aún se buscan las que siguen (o ni se empezó), suenan en cuanto lleguen
                if (Op.seguirSonando.v && Enlace.controlando.value == null) { esperandoMas = true; seguirSiAcaba() }
            }
        }
    }

    /** Una que no suena (sin conexión, archivo borrado…): se avisa y se pasa a la siguiente. */
    private fun fallo(c: Cancion, mensaje: String) {
        sonando = false
        Avisos.decir(if (c.enLinea) "No se pudo escuchar «${c.titulo}» (¿sin conexión?)" else "No se pudo tocar «${c.titulo}»")
        System.err.println("Apolus: ${c.titulo}: $mensaje")
        if (Op.saltarSiFalla.v && fallosSeguidos < 5 && pos + 1 < orden.size) {
            fallosSeguidos++
            pos++
            val n = fallosSeguidos
            empezar(0, true)
            fallosSeguidos = n
        } else refrescar()
    }

    private fun parar() {
        motor.parar()
        sonando = false
        refrescar()
    }

    // ------------------------------------------------------------ lo escuchado

    private fun cerrarTramo() {
        val c = actual
        if (tramoDesde <= 0 || c == null || !sonando) {
            tramoDesde = if (sonando) System.currentTimeMillis() else 0
            return
        }
        val ahora = System.currentTimeMillis()
        val ms = ahora - tramoDesde
        tramoDesde = ahora
        if (ms <= 0) return
        acumulado += ms
        val contar = !contada && acumulado >= 30_000
        if (contar) contada = true
        Escuchas.sumar(c.id, ms, contar)
    }

    // ------------------------------------------------------------ recordar la última canción

    private val archivoEstado get() = File(Contexto.app.filesDir, "estado.json")

    fun guardar() {
        if (!Op.recordar.v || cola.isEmpty()) return
        val ids = JSONArray()
        for (c in cola) ids.put(c.id)
        val j = JSONObject()
            .put("ids", ids).put("orden", JSONArray(orden)).put("pos", pos)
            .put("ms", posicion()).put("aleatorio", mezclar).put("repetir", modoRepetir).put("desde", desde)
        // se escribe en segundo plano (cada 15 s, mientras bajas con la rueda); si se pide otra vez antes, va la última
        estadoPorEscribir.set(j.toString())
        com.nocheconfy.apolus.datos.Guardado.hacer("estado") {
            val texto = estadoPorEscribir.getAndSet(null) ?: return@hacer
            val tmp = File(Contexto.app.filesDir, "estado.json.tmp")
            tmp.writeText(texto)
            com.nocheconfy.apolus.datos.reemplazar(tmp, archivoEstado)
        }
    }

    private val estadoPorEscribir = java.util.concurrent.atomic.AtomicReference<String?>(null)

    /** Al abrir: deja puesta (en pausa) la cola donde se quedó. */
    suspend fun restaurar() {
        if (!Op.recordar.v || cola.isNotEmpty()) return
        val j = withContext(Dispatchers.IO) { runCatching { JSONObject(archivoEstado.readText()) }.getOrNull() } ?: return
        val ids = j.optJSONArray("ids") ?: return
        val lista = (0 until ids.length()).map { Biblioteca.cancion(ids.optLong(it)) }
        if (lista.any { it == null } || lista.isEmpty()) {
            // alguna ya no está: se queda solo con las que sí, en orden
            val quedan = lista.filterNotNull()
            if (quedan.isEmpty()) return
            cola += quedan
            orden = cola.indices.toMutableList()
            pos = 0
        } else {
            cola += lista.filterNotNull()
            val o = j.optJSONArray("orden")
            orden = if (o != null && o.length() == cola.size) (0 until o.length()).map { o.getInt(it) }.toMutableList() else cola.indices.toMutableList()
            pos = j.optInt("pos").coerceIn(0, orden.lastIndex)
        }
        mezclar = j.optBoolean("aleatorio")
        modoRepetir = j.optInt("repetir", Repetir.NO)
        desde = j.optString("desde")
        empezar(j.optLong("ms").coerceAtLeast(0), false)
    }

    /** Al cerrar Apolus. */
    fun cerrar() {
        cerrarTramo()
        guardar()
        motor.parar()
        // lo que se está escribiendo en segundo plano (escuchas, diario, cola), antes de que se cierre del todo
        com.nocheconfy.apolus.datos.Guardado.esperar()
    }
}
