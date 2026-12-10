// Apolus para el PC: la misma app que en el móvil (comun/), en una ventana. Al abrir carga los ajustes, tu música y
// lo que sonaba; Esc (o el botón «atrás» del ratón) es el «atrás» del móvil y la barra espaciadora pausa.
package com.nocheconfy.apolus.pc

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.background
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.Modifier
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.graphics.decodeToImageBitmap
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.unit.Density
import com.nocheconfy.apolus.plataforma.Pantalla
import com.nocheconfy.apolus.plataforma.Ventana
import com.nocheconfy.apolus.ui.Busqueda
import com.nocheconfy.apolus.ui.Pagina
import com.nocheconfy.apolus.ui.Seccion
import com.nocheconfy.apolus.ui.Vista
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import java.io.File
import androidx.compose.runtime.remember
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import com.nocheconfy.apolus.datos.Biblioteca
import com.nocheconfy.apolus.datos.EnRed
import com.nocheconfy.apolus.datos.Escuchas
import com.nocheconfy.apolus.datos.Favoritas
import com.nocheconfy.apolus.datos.Opciones
import com.nocheconfy.apolus.datos.Sincronias
import com.nocheconfy.apolus.musica.Mando
import com.nocheconfy.apolus.musica.SesionWindows
import com.nocheconfy.apolus.plataforma.Atrases
import com.nocheconfy.apolus.plataforma.Contexto
import com.nocheconfy.apolus.ui.App
import com.nocheconfy.apolus.ui.Navegacion
import com.nocheconfy.apolus.ui.Preferencias

fun main(args: Array<String>) {
    // -Dclave=valor también en los argumentos (el Apolus.exe empaquetado no deja pasarlos a Java)
    for (a in args) if (a.startsWith("-D") && '=' in a) System.setProperty(a.substring(2).substringBefore('='), a.substringAfter('='))
    if (args.any { it.startsWith("--captura=") || it.startsWith("--prueba") || it.startsWith("--icono=") }) System.setProperty("apolus.prueba", "1")
    if (args.any { it == "--prueba-marco" }) System.setProperty("apolus.mudo", "1")
    // una sola copia: si Apolus ya está abierto (quizá en segundo plano, en los iconos ocultos), se enseña ese y ya
    if (System.getProperty("apolus.prueba") == null && System.getProperty("apolus.datos") == null && UnaSola.avisarALaOtra()) return
    val ctx = Contexto.app
    if (System.getProperty("apolus.prueba") == null) recuperarTmp(ctx)
    args.firstOrNull { it.startsWith("--captura=") }?.let { return captura(File(it.substringAfter('=')), args) }
    args.firstOrNull { it.startsWith("--clave-icono=") }?.let { System.setProperty("apolus.icono", it.substringAfter('=')) }
    args.firstOrNull { it.startsWith("--icono=") }?.let { return icono(File(it.substringAfter('='))) }
    args.firstOrNull { it.startsWith("--prueba-sesion=") }?.let { return pruebaSesion(it.substringAfter('=')) }
    args.firstOrNull { it.startsWith("--prueba-limitador=") }?.let { return pruebaLimitador(it.substringAfter('=')) }
    args.firstOrNull { it.startsWith("--prueba-sincro=") }?.let { return pruebaSincro(it.substringAfter('=')) }
    args.firstOrNull { it.startsWith("--prueba-sonido=") }?.let { return pruebaSonido(it.substringAfter('=')) }
    args.firstOrNull { it.startsWith("--prueba-letra=") }?.let { return pruebaLetra(it.substringAfter('=').toLong()) }
    args.firstOrNull { it.startsWith("--prueba-cambios") }?.let { return pruebaCambios(it.substringAfter('=', "5").toIntOrNull() ?: 5) }
    args.firstOrNull { it.startsWith("--prueba-enlace=") }?.let { return pruebaEnlace(it.substringAfter('=')) }
    args.firstOrNull { it.startsWith("--prueba-lab=") }?.let { return pruebaLab(it.substringAfter('=')) }
    Opciones.cargar(ctx)
    Escuchas.cargar(ctx)
    Sincronias.cargar(ctx)
    Favoritas.cargar(ctx)
    EnRed.cargar(ctx)
    Preferencias.cargar(ctx)
    com.nocheconfy.apolus.sonido.Laboratorio.cargar(ctx)
    // «Apolus» para Windows: la barra de tareas lo junta con su acceso del menú Inicio (nombre e icono)
    runCatching { com.sun.jna.Native.load("shell32", Shell::class.java).SetCurrentProcessExplicitAppUserModelID(com.sun.jna.WString("Apolus")) }
    marcarAcceso(ctx)
    val pruebaMarco = args.any { it == "--prueba-marco" }
    application {
        val estado = rememberWindowState(size = DpSize(1280.dp, 820.dp), position = WindowPosition.PlatformDefault)
        // segundo plano: cerrar la ventana la esconde y la música sigue, con Apolus en los iconos ocultos (Bandeja.kt)
        var abierta by remember { mutableStateOf(true) }
        var menu by remember { mutableStateOf<java.awt.Point?>(null) }
        val ventana = remember { java.util.concurrent.atomic.AtomicReference<java.awt.Window?>(null) }
        val salir = { menu = null; Bandeja.quitar(); Mando.cerrar(); SesionWindows.cerrar(); exitApplication() }
        val mostrar = {
            menu = null
            abierta = true
            if (estado.isMinimized) estado.isMinimized = false
            ventana.get()?.let { w ->
                // toFront solo no basta en Windows si otra ventana tiene el foco
                w.isAlwaysOnTop = true; w.toFront(); w.requestFocus(); w.isAlwaysOnTop = false
            }
        }
        val cerrar = {
            if (com.nocheconfy.apolus.datos.Op.seguirAlCerrar.v && !pruebaMarco && Bandeja.puesta) {
                abierta = false
                Mando.guardar()
                Bandeja.avisarLaPrimeraVez()
            } else salir()
        }
        if (!pruebaMarco) {
            LaunchedEffect(Unit) { UnaSola.escuchar { mostrar() } }
            // el icono de los iconos ocultos, mientras «Seguir en segundo plano al cerrar» esté puesto
            val enBandeja = com.nocheconfy.apolus.datos.Op.seguirAlCerrar.v
            val claveBandeja = com.nocheconfy.apolus.datos.Op.icono.v
            LaunchedEffect(enBandeja, claveBandeja) {
                if (enBandeja) runCatching { Bandeja.poner(Bandeja.imagenDe(claveBandeja), alAbrir = { mostrar() }, alMenu = { p -> menu = if (menu == null) p else null }) }
                else { Bandeja.quitar(); if (!abierta) mostrar() }
            }
            TextoBandeja()
        }
        menu?.let { MenuBandeja(it, alCerrar = { menu = null }, alAbrir = { mostrar() }, alSalir = { salir() }) }
        Window(
            onCloseRequest = cerrar,
            visible = abierta,
            state = estado,
            title = "Apolus",
            // cambia al momento si eliges otro en Ajustes › Personalización
            icon = remember(com.nocheconfy.apolus.datos.Op.icono.v) { iconoVentana() },
            onPreviewKeyEvent = { e ->
                when {
                    e.type != KeyEventType.KeyDown -> false
                    e.key == Key.Escape -> Atrases.atras()
                    else -> false
                }
            },
        ) {
            window.minimumSize = java.awt.Dimension(420, 640)
            ventana.set(window)
            if (pruebaMarco) { window.focusableWindowState = false; window.isAutoRequestFocus = false; window.isAlwaysOnTop = true }
            // la barra de arriba la dibuja Apolus (si no se puede, queda la de Windows en negro)
            val propia = remember { mutableStateOf(false) }
            LaunchedEffect(Unit) {
                tituloOscuro(window.windowHandle)
                propia.value = Marco.enganchar(window.windowHandle)
            }
            val nav = remember { Navegacion() }
            LaunchedEffect(Unit) {
                Biblioteca.cargar(ctx)
                Mando.restaurar()
                Mando.refrescar()
                if (!pruebaMarco) {
                    SesionWindows.iniciar()
                    PuenteElysium.iniciar(ctx)
                    com.nocheconfy.apolus.enlace.Enlace.iniciar(ctx)
                }
            }
            if (pruebaMarco) LaunchedEffect(Unit) { probarMarco(window, estado) }
            // el icono de Windows (menú Inicio, barra de tareas) = el elegido en Ajustes (ver IconoWindows)
            val claveIcono = com.nocheconfy.apolus.datos.Op.icono.v
            if (!pruebaMarco) LaunchedEffect(claveIcono) {
                val ico = runCatching { IconoWindows.preparar(ctx, claveIcono) }.getOrNull()
                if (ico != null) withContext(Dispatchers.IO) { runCatching { IconoWindows.ponerEnAccesos(ctx, ico) } }
            }
            var faltaFfmpeg by remember { mutableStateOf(!pruebaMarco && com.nocheconfy.apolus.musica.Motor.ffmpeg() == null) }
            // escondida (segundo plano), la interfaz se suelta entera: no gasta nada mientras solo suena la música; al volver
            // se monta otra vez en la misma página (nav se queda)
            if (abierta) androidx.compose.foundation.layout.Column(Modifier.fillMaxSize().background(Color.Black)) {
                if (propia.value) BarraTitulo(nav, estado, alMinimizar = { window.isMinimized = true }, alCerrar = cerrar)
                androidx.compose.foundation.layout.Box(Modifier.weight(1f)) { App(nav) }
            }
            if (faltaFfmpeg) com.nocheconfy.apolus.ui.Confirmar(
                "Falta ffmpeg",
                "Apolus lo usa para que suene tu música (y la de internet). ¿Lo instalo? Es gratis y lo instala Windows (winget); tarda un minuto.",
                "Instalar", { faltaFfmpeg = false },
            ) {
                faltaFfmpeg = false
                instalarFfmpeg()
            }
        }
    }
}

/**
 * Sin ventana: dibuja pantallas de Apolus a PNG (para probarlo sin tapar lo que haces). `--captura=<carpeta>` y
 * `--ver=inicio,buscar:<texto>,biblioteca,tu,ajustes,reproductor,letra` (sin sonido: lo que sonaba queda en pausa).
 */
private fun captura(dir: File, args: Array<String>) {
    dir.mkdirs()
    val ctx = Contexto.app
    Opciones.cargar(ctx); Escuchas.cargar(ctx); Sincronias.cargar(ctx); Favoritas.cargar(ctx); EnRed.cargar(ctx); Preferencias.cargar(ctx)
    com.nocheconfy.apolus.sonido.Laboratorio.cargar(ctx)
    // --lab=escenario,eq,8d,reverb,sonoridad,espacial,altavoces,escena:Concierto (en la copia de prueba)
    args.firstOrNull { it.startsWith("--lab=") }?.substringAfter('=')?.split(',')?.let { cosas ->
        com.nocheconfy.apolus.sonido.Laboratorio.cambiar { l0 ->
            var l = l0
            for (c in cosas) l = when {
                c == "escenario" -> l.copy(escenario = true)
                c == "eq" -> l.copy(eq = true, eqNombre = "Trap", eqGanancias = com.nocheconfy.apolus.sonido.Laboratorio.PRESETS_EQ.first { it.first == "Trap" }.second)
                c == "8d" -> l.copy(ochoD = true)
                c == "reverb" -> l.copy(reverb = true)
                c == "sonoridad" -> l.copy(sonoridad = true)
                c == "espacial" -> l.copy(espacial = true)
                c == "altavoces" -> l.copy(altavoces = true)
                c.startsWith("escena:") -> com.nocheconfy.apolus.sonido.Laboratorio.ESCENAS.firstOrNull { it.first.replace(' ', '_') == c.substringAfter(':') }
                    ?.let { l.copy(escenario = true, escena = it.second) } ?: l
                else -> l
            }
            l
        }
    }
    val ancho = args.firstOrNull { it.startsWith("--ancho=") }?.substringAfter('=')?.toInt() ?: 1280
    val alto = args.firstOrNull { it.startsWith("--alto=") }?.substringAfter('=')?.toInt() ?: 820
    Ventana.forzada = Pantalla(ancho, alto, alto)
    runBlocking {
        Biblioteca.cargar(ctx)
        withContext(Dispatchers.Main) {
            val q = args.firstOrNull { it.startsWith("--cancion=") }?.substringAfter('=')
            if (q != null) Biblioteca.buscar(Biblioteca.canciones.value, q).firstOrNull()?.let { Mando.preparar(listOf(it), nombre = "Tu biblioteca") }
            else Mando.restaurar()
            Mando.refrescar()
        }
    }
    args.firstOrNull { it.startsWith("--fuente=") }?.let { a ->
        val f = File(a.substringAfter('='))
        println("fuente añadida: " + com.nocheconfy.apolus.datos.FuentesPropias.anadir(f.name, f.readBytes()))
    }
    args.firstOrNull { it.startsWith("--estilo=") }?.let { Preferencias.ponerEstilo(ctx, it.substringAfter('=')) }
    // --mezclas=trap argentino,city pop: marca esas ondas y hace «Tus mezclas» antes de las capturas (como mucho 3 min)
    args.firstOrNull { it.startsWith("--mezclas=") }?.let { a ->
        val m = com.nocheconfy.apolus.datos.Mezclas
        m.cargar(ctx)
        val t0 = System.currentTimeMillis()
        runBlocking {
            for (o in a.substringAfter('=').replace('_', ' ').split(',').filter { it.isNotBlank() }) {
                m.gustarOnda(o, true)
            }
            kotlinx.coroutines.withTimeoutOrNull(180_000) { m.renovar(forzar = true) }
        }
        for (x in m.mezclas.value) println("mezcla ${x.kicker} «${x.titulo}» (${x.canciones.size}): ${x.detalle} · " +
            x.canciones.take(6).joinToString(" / ") { it.titulo + " — " + it.artista })
        println("mezclas en ${System.currentTimeMillis() - t0} ms")
    }
    // --descubrir: rehace las filas de Buscar antes de las capturas (con internet; como mucho 90 s) y cuenta qué salió
    if ("--descubrir" in args) runBlocking {
        val d = com.nocheconfy.apolus.datos.Descubrir
        d.cargar(ctx)
        val t0 = System.currentTimeMillis()
        kotlinx.coroutines.withTimeoutOrNull(90_000) { d.refrescar(forzar = true) }
        for (f in d.filas.value) println("fila ${f.kicker} «${f.titulo}»: ${f.canciones.size} · " + f.canciones.take(4).joinToString(" / ") { it.titulo + " — " + it.artista })
        println("descubrir en ${System.currentTimeMillis() - t0} ms")
    }
    // --spotify=<zip>: importa unos datos de Spotify (en la copia de prueba) y espera a que acabe de buscar (como mucho 4 min)
    // --spotify-hacer=siempre,olvidadas,anio:2024,megusta,lista:0 · --spotify-lista=<enlace>: hace esas listas y dice qué salió
    run {
        val sp = com.nocheconfy.apolus.datos.Spotify
        fun esperarTarea(maxMs: Long) {
            val t0 = System.currentTimeMillis()
            Thread.sleep(400)
            while (sp.tarea.value != null && System.currentTimeMillis() - t0 < maxMs) Thread.sleep(250)
        }
        fun contar(m: com.nocheconfy.apolus.datos.Mezclas.Mezcla?, dicho: String) {
            println("spotify: $dicho")
            if (m != null) println("  «${m.titulo}» (${m.canciones.size}): " + m.canciones.take(8).joinToString(" / ") {
                it.titulo + " — " + it.artista + if (it.red != null) " [yt]" else " [tuya]"
            })
        }
        // (varios, separados por comas: se importan uno detrás de otro, como si los pidieras otra vez)
        args.firstOrNull { it.startsWith("--spotify=") }?.let { a ->
            val t0 = System.currentTimeMillis()
            for (f in a.substringAfter('=').split(',').map(::File)) {
                val hecho = java.util.concurrent.CountDownLatch(1)
                sp.importar(ctx, listOf(f.name to { f.inputStream() })) { println("spotify: ${f.name}: $it (${System.currentTimeMillis() - t0} ms)"); hecho.countDown() }
                hecho.await(120, java.util.concurrent.TimeUnit.SECONDS)
                esperarTarea(240_000)
            }
            sp.historial.value?.let { h ->
                println("spotify: ${h.fuente} · ${h.totalMs / 3_600_000} h · ${h.veces} veces · ${h.distintas} canciones · ${h.artistas.size} artistas · años ${h.listaAnios}")
                println("spotify: artistas " + h.artistas.take(5).joinToString { "${it.first} ${it.second / 3_600_000} h" })
                println("spotify: top " + h.top(5).joinToString(" / ") { "${it.pista.titulo} — ${it.pista.artista} ×${it.veces}" })
                println("spotify: olvidadas ${h.olvidadas(50).size} · listas ${sp.listas.value.map { it.nombre + " (" + it.pistas.size + ")" }} · megusta ${sp.megusta.value.size}")
            }
            println("spotify: olimpo " + Escuchas.olimpo(cuantas = 8).joinToString(" / ") { it.titulo + " — " + it.artista + if (it.red != null) " [yt]" else "" })
            println("spotify: en tus escuchas ${Escuchas.hayDeFuera(Escuchas.SPOTIFY)} · total Apolus ${Escuchas.totalMs.value / 60_000} min")
            println("spotify: en ${System.currentTimeMillis() - t0} ms")
        }
        args.firstOrNull { it.startsWith("--spotify-hacer=") }?.substringAfter('=')?.split(',')?.forEach { que ->
            val hecho = java.util.concurrent.CountDownLatch(1)
            sp.hacer(ctx, que) { m, d -> contar(m, d); hecho.countDown() }
            hecho.await(300, java.util.concurrent.TimeUnit.SECONDS)
        }
        // --spotify-tarea: la barra de progreso, quieta (para verla en la captura)
        if ("--spotify-tarea" in args) sp.simularTarea(com.nocheconfy.apolus.datos.Spotify.Tarea("Buscando «Today’s Top Hits»", 34, 50))
        args.firstOrNull { it.startsWith("--spotify-lista=") }?.let { a ->
            val t0 = System.currentTimeMillis()
            val hecho = java.util.concurrent.CountDownLatch(1)
            sp.traerEnlace(ctx, a.substringAfter('=')) { m, d -> contar(m, d); hecho.countDown() }
            hecho.await(300, java.util.concurrent.TimeUnit.SECONDS)
            println("spotify: lista en ${System.currentTimeMillis() - t0} ms")
        }
    }
    // --enlace=mando|peticion|enlazando|nada: tus aparatos de mentira, para ver «Escuchar en» y compañía
    args.firstOrNull { it.startsWith("--enlace=") }?.let { a ->
        runBlocking(Dispatchers.Main) { com.nocheconfy.apolus.enlace.Enlace.simular(a.substringAfter('='), if (ancho >= 900) "pc" else "movil") }
    }
    val vistas = args.firstOrNull { it.startsWith("--ver=") }?.substringAfter('=')?.split(',') ?: listOf("inicio")
    for (v in vistas) {
        val nav = Navegacion()
        com.nocheconfy.apolus.ui.PanelAparatos.abierto = false
        when {
            v == "inicio" -> nav.seccion = Seccion.Inicio
            v.startsWith("buscar") -> {
                nav.seccion = Seccion.Buscar
                val q = v.substringAfter(':', "")
                Busqueda.texto = q
                Busqueda.buscado = q
            }
            v == "biblioteca" -> nav.seccion = Seccion.Biblioteca
            v == "tu" -> nav.seccion = Seccion.Tu
            v == "ajustes" -> nav.abrir(Pagina.Ajustes)
            v == "reproductor" -> { nav.vista = Vista.Reproductor; nav.reproductor = true }
            v == "letra" -> { nav.vista = Vista.Letra; nav.reproductor = true }
            v == "estilos" -> { nav.vista = Vista.Estilos; nav.reproductor = true }
            v == "aparatos" -> com.nocheconfy.apolus.ui.PanelAparatos.abierto = true
            v == "aparatos-reproductor" -> { nav.vista = Vista.Reproductor; nav.reproductor = true; com.nocheconfy.apolus.ui.PanelAparatos.abierto = true }
            v == "ondas" -> nav.abrir(Pagina.Ondas)
            v == "sonido" -> nav.abrir(Pagina.Sonido)
            v == "spotify" -> nav.abrir(Pagina.Spotify)
            // la última lista traída de Spotify
            v == "lista-spotify" -> com.nocheconfy.apolus.datos.Mezclas.mezclas.value.lastOrNull { it.tipo == "spotify" }
                ?.let { com.nocheconfy.apolus.ui.abrirMezcla(nav, it) }
            v.startsWith("mezcla") -> com.nocheconfy.apolus.datos.Mezclas.mezclas.value.getOrNull(v.substringAfter(':', "0").toIntOrNull() ?: 0)
                ?.let { com.nocheconfy.apolus.ui.abrirMezcla(nav, it) }
            v == "dispositivos" -> nav.abrir(Pagina.Ajuste(com.nocheconfy.apolus.ui.SubAjuste.Dispositivos))
            // --ver=ajuste:Reproduccion (cualquier página de Ajustes por su nombre en SubAjuste)
            v.startsWith("ajuste:") -> runCatching { com.nocheconfy.apolus.ui.SubAjuste.valueOf(v.substringAfter(':')) }.getOrNull()
                ?.let { nav.abrir(Pagina.Ajuste(it)) }
            v == "fuentes" || v.startsWith("personalizar") -> {
                com.nocheconfy.apolus.ui.PanelAlAbrir.fuentes = v == "fuentes"
                com.nocheconfy.apolus.ui.PanelAlAbrir.pestana = v.substringAfter(':', "3").toIntOrNull() ?: 3
                nav.vista = Vista.Letra; nav.reproductor = true; nav.personalizar = true
            }
            v.startsWith("album") -> {
                val q = v.substringAfter(':', "")
                Biblioteca.albumes(Biblioteca.canciones.value).firstOrNull { it.titulo.contains(q, true) }?.let {
                    nav.abrir(Pagina.Lista(it.artista, it.titulo, it.canciones))
                }
            }
        }
        // todo en un solo hilo (el bucle de runBlocking): si los delay() de las animaciones vuelven desde otro hilo,
        // ImageComposeScene puede bloquearse (dos cerrojos cruzados entre el reloj de fotogramas y su repartidor)
        runBlocking {
            val hilo = coroutineContext[kotlin.coroutines.ContinuationInterceptor]!!
            val escena = ImageComposeScene(ancho, alto, Density(1f), coroutineContext = hilo) { if (v == "menu-bandeja") ContenidoMenuBandeja({}, {}) else App(nav) }
            var t = 0L
            val espera = if (v.startsWith("buscar") || v == "letra") 9000 else 3500
            val inicio = System.currentTimeMillis()
            val fin = inicio + espera
            // --fotogramas=60,180,400: también guarda cómo está a esos milisegundos (para ver las animaciones de entrada)
            val fotos = args.firstOrNull { it.startsWith("--fotogramas=") }?.substringAfter('=')?.split(',')?.mapNotNull { it.trim().toLongOrNull() }
                ?.toMutableList() ?: mutableListOf()
            // --gesto=x1:y1:x2:y2 (píxeles): a los 2 s, un dedo pulsa en (x1, y1), arrastra hasta (x2, y2) y suelta
            var gesto = args.firstOrNull { it.startsWith("--gesto=") }?.substringAfter('=')?.split(':')?.mapNotNull { it.toFloatOrNull() }
                ?.takeIf { it.size == 4 }
            while (System.currentTimeMillis() < fin) {
                val img = escena.render(t)
                val ya = System.currentTimeMillis() - inicio
                val g = gesto
                if (g != null && ya >= 2000) {
                    gesto = null
                    @OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
                    run {
                        val antes = com.nocheconfy.apolus.sonido.Laboratorio.ajustes.value
                        escena.sendPointerEvent(androidx.compose.ui.input.pointer.PointerEventType.Press, androidx.compose.ui.geometry.Offset(g[0], g[1]))
                        for (k in 1..12) {
                            t += 16_000_000; escena.render(t)
                            val f = k / 12f
                            escena.sendPointerEvent(androidx.compose.ui.input.pointer.PointerEventType.Move,
                                androidx.compose.ui.geometry.Offset(g[0] + (g[2] - g[0]) * f, g[1] + (g[3] - g[1]) * f))
                        }
                        escena.sendPointerEvent(androidx.compose.ui.input.pointer.PointerEventType.Release, androidx.compose.ui.geometry.Offset(g[2], g[3]))
                        val despues = com.nocheconfy.apolus.sonido.Laboratorio.ajustes.value
                        println("gesto: escena antes ${antes.escena.altavoces.map { "${it.fuente.corto}(%.2f,%.2f)".format(it.x, it.z) }} oyente ${antes.escena.oyente}")
                        println("gesto: escena después ${despues.escena.altavoces.map { "${it.fuente.corto}(%.2f,%.2f)".format(it.x, it.z) }} oyente ${despues.escena.oyente} · eq ${despues.eqGanancias}")
                    }
                }
                fotos.firstOrNull()?.let { ms ->
                    if (ya >= ms) {
                        fotos.removeAt(0)
                        File(dir, v.replace(':', '-') + "-" + ms + ".png").writeBytes(img.encodeToData()!!.bytes)
                    }
                }
                t += 33_000_000
                kotlinx.coroutines.delay(33)
            }
            val img = escena.render(t)
            File(dir, v.replace(':', '-') + ".png").writeBytes(img.encodeToData()!!.bytes)
            escena.close()
        }
        println("captura: $v")
    }
    Mando.cerrar()
    kotlin.system.exitProcess(0)
}

/** Prueba el sonido sin que se oiga (volumen 0 dentro de Apolus): una del PC y una de internet, con saltos y pausa. */
private fun pruebaSonido(q: String) {
    System.setProperty("apolus.mudo", "1")
    val ctx = Contexto.app
    Opciones.cargar(ctx); Escuchas.cargar(ctx); EnRed.cargar(ctx)
    fun ver(que: String) = runBlocking(Dispatchers.Main) {
        val e = Mando.estado.value
        println("$que: ${e.cancion?.titulo} · suena=${e.sonando} · ${Mando.posicion()} ms de ${e.duracion}")
    }
    runBlocking {
        Biblioteca.cargar(ctx)
        val local = Biblioteca.buscar(Biblioteca.canciones.value, q).first()
        withContext(Dispatchers.Main) { Mando.tocar(listOf(local), nombre = "prueba") }
        Thread.sleep(3000); ver("del PC, a los 3 s")
        withContext(Dispatchers.Main) { Mando.saltar(60_000) }
        Thread.sleep(2000); ver("tras saltar a 1:00 (+2 s)")
        withContext(Dispatchers.Main) { Mando.alternar() }
        Thread.sleep(1500); ver("en pausa")
        withContext(Dispatchers.Main) { Mando.alternar() }
        Thread.sleep(1500); ver("seguir (+1,5 s)")
        val red = com.nocheconfy.apolus.red.Red.buscar("latin mafia hecho para ti", com.nocheconfy.apolus.red.TipoRed.Canciones).canciones
        val t0 = System.currentTimeMillis()
        withContext(Dispatchers.Main) { Mando.tocar(red, 0, nombre = "prueba red") }
        var arrancada = false
        while (System.currentTimeMillis() - t0 < 15_000) {
            Thread.sleep(250)
            if (runBlocking(Dispatchers.Main) { Mando.posicion() } > 200) { arrancada = true; break }
        }
        println("internet: empezó a sonar en ${System.currentTimeMillis() - t0} ms (${if (arrancada) "sí" else "NO"})")
        Thread.sleep(2000); ver("internet, +2 s")
        withContext(Dispatchers.Main) { Mando.saltar(100_000) }
        Thread.sleep(3000); ver("internet tras saltar a 1:40 (+3 s)")
    }
    runBlocking(Dispatchers.Main) { Mando.cerrar() }
    kotlin.system.exitProcess(0)
}

/**
 * Cambiar de canción y saltar, en silencio, con la cola que tenías (estado.json de la copia de prueba): cuánto tarda en
 * sonar cada una, si se corta al empezar (el «petardeo») y si al saltar va donde se pidió.
 */
private fun pruebaCambios(veces: Int) {
    System.setProperty("apolus.mudo", "1")
    val ctx = Contexto.app
    Opciones.cargar(ctx); Escuchas.cargar(ctx); EnRed.cargar(ctx)
    fun pos() = runBlocking(Dispatchers.Main) { Mando.posicion() }
    fun titulo() = runBlocking(Dispatchers.Main) { Mando.estado.value.cancion?.titulo }
    fun esperarSonido(desde: Long): Long {
        val t0 = System.currentTimeMillis()
        while (System.currentTimeMillis() - t0 < 20_000) {
            Thread.sleep(50)
            if (pos() > desde + 150) return System.currentTimeMillis() - t0
        }
        return -1
    }
    runBlocking {
        Biblioteca.cargar(ctx)
        withContext(Dispatchers.Main) { Mando.restaurar() }
        println("cola: ${titulo()}")
        repeat(veces) { k ->
            val t0 = System.currentTimeMillis()
            withContext(Dispatchers.Main) { if (k == 0) Mando.alternar() else Mando.siguiente() }
            val llega = esperarSonido(if (k == 0) pos() else 0)
            Thread.sleep(3000)
            println("${titulo()}: suena a los $llega ms · ${Mando.diagnostico()}")
            val objetivo = 60_000L
            withContext(Dispatchers.Main) { Mando.saltar(objetivo) }
            val t1 = System.currentTimeMillis()
            val tras = esperarSonido(objetivo)
            Thread.sleep(2000)
            val real = System.currentTimeMillis() - t1
            println("   saltar a 1:00: suena a los $tras ms · ${Mando.diagnostico()} · a los $real ms marca ${pos()} ms (sonando desde 1:00 serían ~${objetivo + real - tras})")
        }
    }
    runBlocking(Dispatchers.Main) { Mando.cerrar() }
    kotlin.system.exitProcess(0)
}

/** La letra que sale para la canción [id] (con la copia de tus datos): de dónde, cuánto dura y sus primeras líneas. */
private fun pruebaLetra(id: Long) {
    val ctx = Contexto.app
    Opciones.cargar(ctx); EnRed.cargar(ctx); com.nocheconfy.apolus.datos.Sincronias.cargar(ctx)
    runBlocking {
        Biblioteca.cargar(ctx)
        val c = Biblioteca.cancion(id) ?: run { println("no está la canción $id"); kotlin.system.exitProcess(1) }
        println("${c.titulo} · ${c.artista} · ${c.duracion} ms · ajuste antes ${com.nocheconfy.apolus.datos.Sincronias.de(c)} ms")
        val l = com.nocheconfy.apolus.letras.Letras.de(ctx, c)
        println("letra: ${l?.fuente} · dura ${l?.duracion} ms · ${l?.lineas?.size} líneas · ajuste ahora ${com.nocheconfy.apolus.datos.Sincronias.de(c)} ms")
        l?.lineas?.take(6)?.forEach { println("  ${it.t} ${it.texto}") }
    }
    kotlin.system.exitProcess(0)
}

private object Main

/** La barra de título de Windows 11 en negro, como Apolus (si no, sale blanca encima de la app negra). */
private fun tituloOscuro(hwnd: Long) {
    runCatching {
        val dwm = com.sun.jna.Native.load("dwmapi", Dwm::class.java)
        val p = com.sun.jna.Pointer(hwnd)
        dwm.DwmSetWindowAttribute(p, 20, intArrayOf(1), 4)          // modo oscuro
        dwm.DwmSetWindowAttribute(p, 35, intArrayOf(0x000000), 4)   // la barra, negra
        dwm.DwmSetWindowAttribute(p, 36, intArrayOf(0xEEEEEE), 4)   // el título, casi blanco
    }
}

@Suppress("FunctionName")
private interface Dwm : com.sun.jna.Library {
    fun DwmSetWindowAttribute(hwnd: com.sun.jna.Pointer, atributo: Int, valor: IntArray, tam: Int): Int
}

/** Dibuja el icono de Apolus (el elegido en Ajustes) a PNG de 256 px, para el icono del programa. */
private fun icono(f: File) {
    Opciones.cargar(Contexto.app)
    val clave = System.getProperty("apolus.icono") ?: com.nocheconfy.apolus.datos.Op.icono.v
    val escena = ImageComposeScene(256, 256, Density(1f)) { com.nocheconfy.apolus.ui.IconoApp(clave, 256.dp) }
    escena.render(0)
    f.writeBytes(escena.render(16_000_000).encodeToData()!!.bytes)
    escena.close()
    kotlin.system.exitProcess(0)
}

@Suppress("FunctionName")
private interface Shell : com.sun.jna.Library {
    fun SetCurrentProcessExplicitAppUserModelID(id: com.sun.jna.WString): Int
}

/**
 * El acceso de Apolus del menú Inicio lleva el mismo AppUserModelID («Apolus»): así Windows, FluentFlyout y Orbit saben
 * el nombre y el icono del reproductor. Se hace una vez (lo hace el ayudante, que sabe tocar accesos directos).
 */
private fun marcarAcceso(ctx: Contexto) {
    val marca = File(ctx.filesDir, "acceso-marcado")
    val lnk = File(System.getenv("APPDATA").orEmpty(), "Microsoft/Windows/Start Menu/Programs/Apolus.lnk")
    if (!lnk.exists() || (marca.exists() && marca.readText() == "${lnk.path}|${lnk.lastModified()}")) return
    val exe = SesionWindows.ayudante() ?: return
    Thread {
        runCatching {
            val p = ProcessBuilder(exe.path, "--acceso", lnk.path).start()
            if (p.waitFor() == 0) marca.writeText("${lnk.path}|${lnk.lastModified()}")
        }
    }.apply { isDaemon = true }.start()
}

/** Prueba la sesión de Windows sin que se oiga: pone dos canciones y cuenta cada 2 s qué hace Apolus (20 s). */
private fun pruebaSesion(q: String) {
    System.setProperty("apolus.mudo", "1")
    val ctx = Contexto.app
    Opciones.cargar(ctx); Escuchas.cargar(ctx); EnRed.cargar(ctx)
    runBlocking {
        Biblioteca.cargar(ctx)
        val lista = Biblioteca.buscar(Biblioteca.canciones.value, q).take(2)
        withContext(Dispatchers.Main) { SesionWindows.iniciar(); Mando.tocar(lista, nombre = "prueba") }
        repeat(10) {
            Thread.sleep(2000)
            val e = withContext(Dispatchers.Main) { Mando.estado.value }
            println("${(it + 1) * 2} s: ${e.cancion?.titulo} · suena=${e.sonando} · ${withContext(Dispatchers.Main) { Mando.posicion() }} ms")
        }
        withContext(Dispatchers.Main) { Mando.cerrar(); SesionWindows.cerrar() }
    }
    kotlin.system.exitProcess(0)
}

/**
 * Las versiones de antes no podían reemplazar archivos en Windows y dejaban lo último en «x.json.tmp»: si un .tmp es
 * más nuevo que su .json, es lo bueno y vuelve a su sitio (así no se pierde lo escuchado).
 */
private fun recuperarTmp(ctx: Contexto) {
    ctx.filesDir.listFiles { f -> f.name.endsWith(".json.tmp") }?.forEach { tmp ->
        val bueno = File(tmp.path.removeSuffix(".tmp"))
        if (!bueno.exists() || tmp.lastModified() > bueno.lastModified()) com.nocheconfy.apolus.datos.reemplazar(tmp, bueno) else tmp.delete()
    }
}

/** Prueba el ajuste solo de la letra (sin guardar nada: trabaja sobre la copia de pruebas). */
private fun pruebaSincro(q: String) {
    val ctx = Contexto.app
    Opciones.cargar(ctx); EnRed.cargar(ctx)
    runBlocking {
        Biblioteca.cargar(ctx)
        for (c in Biblioteca.buscar(Biblioteca.canciones.value, q).take(3)) {
            val l = com.nocheconfy.apolus.letras.Letras.de(ctx, c)
            val t0 = System.currentTimeMillis()
            val d = if (l != null && l.sincronizada && l.duracion > 0) com.nocheconfy.apolus.musica.SincroAuto.calcular(c, l, c.ruta!!) else null
            println("${c.titulo} — ${c.artista}: archivo ${c.duracion} ms, letra ${l?.duracion} ms (${l?.fuente}) → desfase $d ms en ${System.currentTimeMillis() - t0} ms")
        }
    }
    kotlin.system.exitProcess(0)
}

/** Cuántas muestras salen recortadas (al máximo) antes y después del limitador, en una canción entera. */
/**
 * Prueba el Laboratorio sin sonar: pasa una canción entera por la cadena con cada cosa encendida y mira que no salgan
 * NaN ni picos, cuánto cambia el nivel, si izquierda y derecha quedan parejas y cuánto tarda (frente a lo que dura).
 * No toca tus ajustes: el Laboratorio no se carga de disco y no guarda nada.
 */
private fun pruebaLab(ruta: String) {
    val L = com.nocheconfy.apolus.sonido.Laboratorio
    val p = ProcessBuilder(com.nocheconfy.apolus.musica.Motor.ffmpeg()!!, "-hide_banner", "-loglevel", "error", "-i", ruta, "-vn", "-f", "f32le",
        "-acodec", "pcm_f32le", "-ac", "2", "-ar", "48000", "-t", "75", "pipe:1").start()
    val bytes = p.inputStream.readBytes()
    val fb = java.nio.ByteBuffer.wrap(bytes).order(java.nio.ByteOrder.LITTLE_ENDIAN).asFloatBuffer()
    val entrada = FloatArray(fb.remaining()).also { fb.get(it) }
    val segundos = entrada.size / 2 / 48000.0
    fun db(x: Double) = 20 * kotlin.math.log10(x.coerceAtLeast(1e-9))
    fun medir(b: FloatArray): DoubleArray {
        var sl = 0.0; var sr = 0.0; var pico = 0.0; var nan = 0; var salto = 0.0
        for (i in b.indices step 2) {
            val a = b[i]; val c = b[i + 1]
            if (a.isNaN() || c.isNaN()) { nan++; continue }
            sl += a * a; sr += c * c; pico = maxOf(pico, kotlin.math.abs(a).toDouble(), kotlin.math.abs(c).toDouble())
            if (i >= 2) salto = maxOf(salto, kotlin.math.abs(a - b[i - 2]).toDouble())
        }
        val n = b.size / 2.0
        return doubleArrayOf(db(kotlin.math.sqrt((sl + sr) / (2 * n))), db(pico), db(kotlin.math.sqrt(sl / n)) - db(kotlin.math.sqrt(sr / n)), nan.toDouble(), salto)
    }
    val base = medir(entrada)
    println("canción: %.1f s · nivel %.1f dB · pico %.1f dB · I−D %.2f dB".format(segundos, base[0], base[1], base[2]))
    val pruebas = buildList<Pair<String, com.nocheconfy.apolus.sonido.Lab>> {
        val l0 = com.nocheconfy.apolus.sonido.Lab()
        add("todo apagado" to l0)
        for ((n, g) in L.PRESETS_EQ.drop(1)) add("ecualizador $n" to l0.copy(eq = true, eqGanancias = g))
        for ((n, e) in L.ESCENAS) add("escenario $n (cascos)" to l0.copy(escenario = true, escena = e))
        for ((n, e) in L.ESCENAS) add("escenario $n (altavoces)" to l0.copy(escenario = true, escena = e, altavoces = true))
        add("escenario Salón, tú en una esquina mirando atrás" to l0.copy(escenario = true, escena = L.ESCENAS[1].second.let { it.copy(oyente = it.oyente.copy(x = -0.9f, z = -0.9f, giro = 160f)) }))
        add("espacial (cruce 100 %, anchura 160 %)" to l0.copy(espacial = true, cruce = 1f, anchura = 1.6f))
        add("mono" to l0.copy(espacial = true, mono = true))
        add("8D" to l0.copy(ochoD = true))
        add("8D (altavoces)" to l0.copy(ochoD = true, altavoces = true))
        for ((n, t) in L.PRESETS_REVERB) add("reverb $n" to l0.copy(reverb = true, reverbTam = t.first, reverbAmortiguado = t.second, reverbMezcla = t.third))
        add("sonoridad +12 dB" to l0.copy(sonoridad = true, refuerzo = 12f, compresion = 0.6f))
        add("todo a la vez" to l0.copy(eq = true, eqGanancias = L.PRESETS_EQ[4].second, escenario = true, escena = L.ESCENAS[5].second, espacial = true,
            ochoD = true, reverb = true, sonoridad = true, refuerzo = 8f))
    }
    for ((nombre, lab) in pruebas) {
        L.cambiar { lab }
        val c = com.nocheconfy.apolus.sonido.Cadena(48000)
        val b = entrada.copyOf()
        val trozo = 2048 * 2
        val t0 = System.nanoTime()
        var i = 0
        while (i < b.size) {
            val n = minOf(trozo, b.size - i)
            val tmp = FloatArray(n); System.arraycopy(b, i, tmp, 0, n)
            if (c.activo) c.procesar(tmp, n / 2)
            System.arraycopy(tmp, 0, b, i, n)
            i += n
        }
        val ms = (System.nanoTime() - t0) / 1e6
        val m = medir(b)
        println("%-50s nivel %+5.1f dB · pico %5.1f dB · I−D %+5.2f dB · NaN %d · salto máx %.2f · %5.0f ms (%.0f× más rápido que sonar)".format(
            nombre, m[0] - base[0], m[1], m[2], m[3].toInt(), m[4], ms, segundos * 1000 / ms))
    }
    // encender a mitad de canción: que no chasquee (el salto máximo cerca del cambio, comparado con la canción)
    L.cambiar { com.nocheconfy.apolus.sonido.Lab() }
    val c = com.nocheconfy.apolus.sonido.Cadena(48000)
    val b = entrada.copyOf(48000 * 2 * 20)
    val trozo = 1024 * 2
    var i = 0
    var cambio = 0
    while (i < b.size) {
        if (i >= 48000 * 2 * 10 && cambio == 0) { cambio = i; L.cambiar { it.copy(escenario = true, reverb = true, eq = true, eqGanancias = L.PRESETS_EQ[1].second) } }
        val n = minOf(trozo, b.size - i)
        val tmp = FloatArray(n); System.arraycopy(b, i, tmp, 0, n)
        if (c.activo) c.procesar(tmp, n / 2)
        System.arraycopy(tmp, 0, b, i, n)
        i += n
    }
    var saltoAntes = 0f; var saltoCambio = 0f
    for (k in 2 until b.size step 2) {
        val d = kotlin.math.abs(b[k] - b[k - 2])
        if (k in (cambio - 48000)..<cambio) saltoAntes = maxOf(saltoAntes, d)
        if (k in cambio..(cambio + 4800)) saltoCambio = maxOf(saltoCambio, d)
    }
    println("encender a mitad: salto máx el segundo de antes %.3f · en los 100 ms del cambio %.3f".format(saltoAntes, saltoCambio))
    kotlin.system.exitProcess(0)
}

private fun pruebaLimitador(ruta: String) {
    val p = ProcessBuilder(com.nocheconfy.apolus.musica.Motor.ffmpeg()!!, "-hide_banner", "-loglevel", "error", "-i", ruta, "-vn", "-f", "f32le",
        "-acodec", "pcm_f32le", "-ac", "2", "-ar", "48000", "pipe:1").start()
    val f32 = p.inputStream.readBytes()
    var antes = 0
    val bb = java.nio.ByteBuffer.wrap(f32).order(java.nio.ByteOrder.LITTLE_ENDIAN).asFloatBuffer()
    while (bb.hasRemaining()) if (kotlin.math.abs(bb.get()) >= 1f) antes++
    for (igual in listOf(1f, 0.5f)) {
        val m = com.nocheconfy.apolus.musica.Motor().apply { igualar = igual }
        val s16 = m.probarConversion(f32)
        val sb = java.nio.ByteBuffer.wrap(s16).order(java.nio.ByteOrder.LITTLE_ENDIAN).asShortBuffer()
        var tope = 0; var max = 0
        while (sb.hasRemaining()) { val v = kotlin.math.abs(sb.get().toInt()); if (v >= 32767) tope++; if (v > max) max = v }
        println("ganancia $igual: muestras que pasan del máximo al descodificar $antes · al máximo tras Apolus $tope · pico ${"%.2f".format(20 * kotlin.math.log10(max / 32767.0))} dB")
    }
    kotlin.system.exitProcess(0)
}

/** Prueba la barra propia: abre la ventana sin quitarte el foco, mira qué hay en cada punto, hace capturas y se cierra. */
private suspend fun probarMarco(w: androidx.compose.ui.awt.ComposeWindow, estado: androidx.compose.ui.window.WindowState) {
    kotlinx.coroutines.delay(3000)
    val dir = File(System.getProperty("java.io.tmpdir"), "apolus-marco").apply { mkdirs() }
    val u = com.sun.jna.Native.load("user32", Golpe::class.java)
    val h = com.sun.jna.Pointer(w.windowHandle)
    // como Windows: se pregunta a la ventana que está debajo (la hija de Compose); si contesta HTTRANSPARENT (-1), a la principal
    fun punto(x: Int, y: Int): Long {
        val l = ((y.toLong() and 0xFFFF) shl 16) or (x.toLong() and 0xFFFF)
        val debajo = u.WindowFromPoint((y.toLong() shl 32) or (x.toLong() and 0xFFFFFFFFL)) ?: h
        val r = u.SendMessageW(debajo, 0x84, 0, l)
        return if (r == -1L) u.SendMessageW(h, 0x84, 0, l) else r
    }
    fun probar(nombre: String) {
        // la posición real según Windows (la de AWT tarda en ponerse al día al maximizar)
        val rr = IntArray(4).also { u.GetWindowRect(h, it) }
        val b = java.awt.Rectangle(rr[0], rr[1], rr[2] - rr[0], rr[3] - rr[1])
        val img = java.awt.Robot().createScreenCapture(java.awt.Rectangle(b.x, b.y, b.width, b.height))
        javax.imageio.ImageIO.write(img, "png", File(dir, "$nombre.png"))
        println("$nombre: ventana $b insets ${w.insets} · borde izq ${punto(b.x + 2, b.y + 300)} · barra vacía ${punto(b.x + 300, b.y + 20)} · " +
            "buscador ${punto(b.x + b.width / 2, b.y + 22)} · cerrar ${punto(b.x + b.width - 20, b.y + 20)} · esquina ${punto(b.x + b.width - 2, b.y + b.height - 2)} · contenido ${punto(b.x + 400, b.y + 400)}")
    }
    println("hijas enganchadas: ${Marco.hijasEnganchadas}")
    probar("normal")
    estado.placement = androidx.compose.ui.window.WindowPlacement.Maximized
    kotlinx.coroutines.delay(3000)
    probar("maximizada")
    println("capturas en $dir")
    kotlin.system.exitProcess(0)
}

@Suppress("FunctionName")
private interface Golpe : com.sun.jna.win32.StdCallLibrary {
    fun SendMessageW(hwnd: com.sun.jna.Pointer, msg: Int, wParam: Long, lParam: Long): Long
    fun WindowFromPoint(punto: Long): com.sun.jna.Pointer?
    fun GetWindowRect(hwnd: com.sun.jna.Pointer, r: IntArray): Boolean
}

/** El icono de la ventana y de la barra de tareas: el que tengas elegido en Ajustes › Personalización. */
private fun iconoVentana(): androidx.compose.ui.graphics.painter.Painter = runCatching {
    val escena = ImageComposeScene(128, 128, Density(1f)) { com.nocheconfy.apolus.ui.IconoApp(com.nocheconfy.apolus.datos.Op.icono.v, 128.dp) }
    escena.render(0)
    val img = escena.render(16_000_000)
    escena.close()
    BitmapPainter(org.jetbrains.skia.Image.makeFromEncoded(img.encodeToData()!!.bytes).toComposeImageBitmap())
}.getOrElse { BitmapPainter(Main::class.java.getResourceAsStream("/icono.png")!!.use { it.readBytes() }.decodeToImageBitmap()) }

/** Instala ffmpeg con winget (en segundo plano) y avisa al terminar. */
private fun instalarFfmpeg() {
    com.nocheconfy.apolus.ui.Avisos.decir("Instalando ffmpeg… (un minuto)")
    Thread {
        val ok = runCatching {
            val p = ProcessBuilder("winget", "install", "-e", "--id", "Gyan.FFmpeg", "--silent", "--accept-source-agreements", "--accept-package-agreements")
                .redirectErrorStream(true).start()
            p.inputStream.readBytes()
            p.waitFor(10, java.util.concurrent.TimeUnit.MINUTES)
            com.nocheconfy.apolus.musica.Motor.ffmpeg() != null
        }.getOrDefault(false)
        javax.swing.SwingUtilities.invokeLater {
            com.nocheconfy.apolus.ui.Avisos.decir(if (ok) "ffmpeg instalado: ya suena" else "No se pudo instalar ffmpeg (búscalo en winget: Gyan.FFmpeg)")
        }
    }.apply { isDaemon = true }.start()
}
