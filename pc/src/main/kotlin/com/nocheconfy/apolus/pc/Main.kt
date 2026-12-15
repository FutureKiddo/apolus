// Apolus para el PC: la misma app que en el móvil (comun/), en una ventana. Al abrir carga los ajustes, tu música y
// lo que sonaba; Esc (o el botón «atrás» del ratón) es el «atrás» del móvil y la barra espaciadora pausa.
package com.nocheconfy.apolus.pc

import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.runtime.LaunchedEffect
import kotlinx.coroutines.launch
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.input.key.isCtrlPressed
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
    if (args.any { it == "--prueba-marco" || it.startsWith("--prueba-fluidez=") }) System.setProperty("apolus.mudo", "1")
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
    args.firstOrNull { it.startsWith("--prueba-audio=") }?.let { return pruebaAudio(it.substringAfter('=')) }
    args.firstOrNull { it.startsWith("--prueba-entera=") }?.let { return pruebaEntera(it.substringAfter('=')) }
    args.firstOrNull { it.startsWith("--prueba-enlace=") }?.let { return pruebaEnlace(it.substringAfter('=')) }
    args.firstOrNull { it.startsWith("--prueba-lab=") }?.let { return pruebaLab(it.substringAfter('=')) }
    args.firstOrNull { it.startsWith("--prueba-amigos=") }?.let { return pruebaAmigos(it.substringAfter('=')) }
    Opciones.cargar(ctx)
    Escuchas.cargar(ctx)
    Sincronias.cargar(ctx)
    Favoritas.cargar(ctx)
    EnRed.cargar(ctx)
    Preferencias.cargar(ctx)
    com.nocheconfy.apolus.datos.AspectoListas.cargar(ctx)
    com.nocheconfy.apolus.sonido.Laboratorio.cargar(ctx)
    // tus amigos ven lo que suena aquí (si lo compartes)
    com.nocheconfy.apolus.amigos.Amigos.iniciar(ctx)
    com.nocheconfy.apolus.amigos.Amigos.seguir(com.nocheconfy.apolus.musica.Mando.estado) { com.nocheconfy.apolus.musica.Mando.posicion() }
    // «Apolus» para Windows: la barra de tareas lo junta con su acceso del menú Inicio (nombre e icono)
    runCatching { com.sun.jna.Native.load("shell32", Shell::class.java).SetCurrentProcessExplicitAppUserModelID(com.sun.jna.WString("Apolus")) }
    marcarAcceso(ctx)
    // --prueba-fluidez=buscar,biblioteca,inicio: una ventana de verdad (fuera de la pantalla, sin coger el foco) que baja
    // con la rueda por esas pantallas y mide cada cuánto sale un fotograma
    val pruebaFluidez = args.firstOrNull { it.startsWith("--prueba-fluidez=") }?.substringAfter('=')
    val pruebaMarco = args.any { it == "--prueba-marco" } || pruebaFluidez != null
    application {
        val estado = rememberWindowState(
            size = DpSize(1400.dp, 860.dp).takeIf { pruebaFluidez != null } ?: DpSize(1280.dp, 820.dp),
            position = if (pruebaFluidez != null) WindowPosition((-7000).dp, 60.dp) else WindowPosition.PlatformDefault,
        )
        // segundo plano: cerrar la ventana la esconde y la música sigue, con Apolus en los iconos ocultos (Bandeja.kt)
        var abierta by remember { mutableStateOf(true) }
        var menu by remember { mutableStateOf<java.awt.Point?>(null) }
        val ventana = remember { java.util.concurrent.atomic.AtomicReference<java.awt.Window?>(null) }
        // fuera de la ventana: F11 la necesita (y así sigue igual aunque la ventana se esconda)
        val nav = remember { Navegacion() }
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
                    // Ctrl + L: al buscador de arriba (como en Spotify)
                    e.isCtrlPressed && e.key == Key.L -> { FocoBuscador.pedir(); true }
                    // F11: el reproductor a pantalla completa (y otra vez, se sale)
                    e.key == Key.F11 -> {
                        val completa = com.nocheconfy.apolus.ui.PantallaCompleta
                        if (completa.si) completa.si = false
                        else if (Mando.estado.value.cancion != null) { nav.reproductor = true; completa.si = true }
                        true
                    }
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
            // pantalla completa (el reproductor): la ventana tapa todo el monitor, sin su barra de arriba
            val completa = com.nocheconfy.apolus.ui.PantallaCompleta.si
            val antes = remember { mutableStateOf(androidx.compose.ui.window.WindowPlacement.Floating) }
            LaunchedEffect(completa) {
                Marco.pantallaCompleta(window.windowHandle, completa)
                if (completa) {
                    if (estado.placement != androidx.compose.ui.window.WindowPlacement.Fullscreen) antes.value = estado.placement
                    // maximizada, Windows la «saca» unos píxeles por los lados: primero se suelta
                    if (estado.placement == androidx.compose.ui.window.WindowPlacement.Maximized) {
                        estado.placement = androidx.compose.ui.window.WindowPlacement.Floating
                        kotlinx.coroutines.delay(60)
                    }
                    estado.placement = androidx.compose.ui.window.WindowPlacement.Fullscreen
                } else if (estado.placement == androidx.compose.ui.window.WindowPlacement.Fullscreen) {
                    estado.placement = antes.value
                }
            }
            // si Windows la saca de la pantalla completa (Win + flecha…), el reproductor también sale
            LaunchedEffect(estado.placement) {
                if (estado.placement != androidx.compose.ui.window.WindowPlacement.Fullscreen && com.nocheconfy.apolus.ui.PantallaCompleta.si) {
                    kotlinx.coroutines.delay(400)
                    if (estado.placement != androidx.compose.ui.window.WindowPlacement.Fullscreen) com.nocheconfy.apolus.ui.PantallaCompleta.si = false
                }
            }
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
            if (pruebaMarco) LaunchedEffect(Unit) { if (pruebaFluidez != null) probarFluidez(window, nav, pruebaFluidez) else probarMarco(window, estado, nav) }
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
                if (propia.value && !completa) BarraTitulo(nav, estado, alMinimizar = { window.isMinimized = true }, alCerrar = cerrar)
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
    com.nocheconfy.apolus.datos.AspectoListas.cargar(ctx)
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
        // --portada-spotify=spotify:playlist:<id>: la carátula que tiene esa lista en Spotify (para probar que se encuentra)
        args.firstOrNull { it.startsWith("--portada-spotify=") }?.let { a ->
            println("portada-spotify: " + runBlocking { runCatching { com.nocheconfy.apolus.red.Red.portadaSpotify(a.substringAfter('=')) }.getOrElse { "fallo: ${it.message}" } })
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
    // --tablet: como en la tablet (con el dedo: riel de pie, botones grandes, sin volumen, filas que se deslizan)
    if ("--tablet" in args) com.nocheconfy.apolus.ui.Tactil.si = true
    val vistas = args.firstOrNull { it.startsWith("--ver=") }?.substringAfter('=')?.split(',') ?: listOf("inicio")
    for (v in vistas) {
        val nav = Navegacion()
        com.nocheconfy.apolus.ui.PanelAparatos.abierto = false
        com.nocheconfy.apolus.ui.PantallaCompleta.si = false
        com.nocheconfy.apolus.ui.EscenarioAlAbrir.menu = false
        com.nocheconfy.apolus.ui.EscenarioAlAbrir.temporizador = false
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
            v == "cola" -> { nav.vista = Vista.Cola; nav.reproductor = true }
            // --ver=completa:letra (el reproductor a pantalla completa; a los 3 s se esconden los mandos)
            v.startsWith("completa:") -> {
                nav.vista = when (v.substringAfter(':')) { "letra" -> Vista.Letra; "cola" -> Vista.Cola; else -> Vista.Reproductor }
                nav.reproductor = true
                com.nocheconfy.apolus.ui.PantallaCompleta.si = true
            }
            // --ver=menu-reproductor / menu-temporizador (el menú «⋯» del reproductor ancho)
            v == "menu-reproductor" || v == "menu-temporizador" -> {
                nav.vista = Vista.Letra; nav.reproductor = true
                com.nocheconfy.apolus.ui.EscenarioAlAbrir.menu = true
                com.nocheconfy.apolus.ui.EscenarioAlAbrir.temporizador = v == "menu-temporizador"
            }
            // --ver=sololetra (la letra sin la carátula al lado; se queda puesto en la copia de las pruebas)
            v == "sololetra" -> { com.nocheconfy.apolus.datos.Op.soloLetra.poner(true); nav.vista = Vista.Letra; nav.reproductor = true }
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
            // --ver=amigos / amigos-nuevo / amigo:a1 (amigos de mentira, sin servidor)
            v == "amigos" -> { com.nocheconfy.apolus.amigos.Amigos.simular(); fotosDePrueba(); nav.abrir(Pagina.Amigos) }
            v == "amigos-nuevo" -> { com.nocheconfy.apolus.amigos.Amigos.simular(conPerfil = false); nav.abrir(Pagina.Amigos) }
            v.startsWith("amigo:") -> { com.nocheconfy.apolus.amigos.Amigos.simular(); fotosDePrueba(); nav.abrir(Pagina.Amigo(v.substringAfter(':'))) }
            v == "inicio-amigos" -> { com.nocheconfy.apolus.amigos.Amigos.simular(); fotosDePrueba(); nav.seccion = Seccion.Inicio }
            v == "tu-amigos" -> { com.nocheconfy.apolus.amigos.Amigos.simular(); nav.seccion = Seccion.Tu }
            // --ver=recortar:<ruta de una foto> (encuadrar esa foto, como al cambiar la tuya)
            v.startsWith("recortar:") -> {
                com.nocheconfy.apolus.amigos.Amigos.simular()
                runCatching { com.nocheconfy.apolus.plataforma.Imagenes.foto(File(v.substringAfter(':')).readBytes(), 1600) }
                    .onSuccess { com.nocheconfy.apolus.ui.FotoAlAbrir.img = it }.onFailure { println("recortar: ${it.message}") }
            }
            // --ver=artista:Milo J (su página, con lo de internet)
            v.startsWith("artista:") -> nav.abrir(Pagina.ArtistaDeRed(com.nocheconfy.apolus.red.ArtistaRed("", v.substringAfter(':'), null)))
            // --ver=album-red:<búsqueda> (el primer álbum de internet que salga)
            v.startsWith("album-red:") -> runBlocking {
                runCatching { com.nocheconfy.apolus.red.Red.buscar(v.substringAfter(':'), com.nocheconfy.apolus.red.TipoRed.Albumes).albumes.firstOrNull() }
                    .getOrNull()?.let { nav.abrir(Pagina.AlbumDeRed(it)) } ?: println("album-red: nada")
            }
            v.startsWith("album") -> {
                val q = v.substringAfter(':', "")
                Biblioteca.albumes(Biblioteca.canciones.value).firstOrNull { it.titulo.contains(q, true) }?.let {
                    nav.abrir(Pagina.Lista(it.artista, it.titulo, it.canciones))
                }
            }
            // --ver=lista:Olimpo / lista:Musas / lista:Eco (las de Apolus, con su banner)
            v.startsWith("lista:") -> {
                val t = v.substringAfter(':')
                val canciones = when (t) {
                    "Musas" -> Favoritas.datos.value.mapNotNull { Biblioteca.cancion(it) }
                    "Eco" -> Escuchas.eco(Escuchas.datos.value, 40)
                    else -> Escuchas.olimpo(cuantas = 50)
                }
                nav.abrir(Pagina.Lista(if (t == "Musas") "Tus favoritas" else "Tus más escuchadas", t, canciones))
            }
            // --ver=artista-local:<nombre> (su página con lo tuyo, sin internet)
            v.startsWith("artista-local:") -> {
                val n = v.substringAfter(':')
                nav.abrir(Pagina.Lista("Artista", n, Biblioteca.canciones.value.filter { it.artistaPrincipal == n }, circular = true))
            }
        }
        // todo en un solo hilo (el bucle de runBlocking): si los delay() de las animaciones vuelven desde otro hilo,
        // ImageComposeScene puede bloquearse (dos cerrojos cruzados entre el reloj de fotogramas y su repartidor)
        runBlocking {
            val hilo = coroutineContext[kotlin.coroutines.ContinuationInterceptor]!!
            val recorte = if (v.startsWith("recortar:")) com.nocheconfy.apolus.ui.FotoAlAbrir.img.also { com.nocheconfy.apolus.ui.FotoAlAbrir.img = null } else null
            val escena = ImageComposeScene(ancho, alto, Density(1f), coroutineContext = hilo) {
                when {
                    v == "menu-bandeja" -> ContenidoMenuBandeja({}, {})
                    // el diálogo no se pinta fuera de pantalla: su contenido, sobre el fondo
                    recorte != null -> androidx.compose.foundation.layout.Box(
                        androidx.compose.ui.Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color(0xFF09090A)).padding(24.dp),
                        contentAlignment = androidx.compose.ui.Alignment.Center,
                    ) { com.nocheconfy.apolus.ui.EncuadreFoto(recorte, {}, {}) }
                    // --ver=editor-lista:<clave> (cambiar el banner y el icono; el diálogo, sobre el fondo)
                    v.startsWith("editor-lista:") -> androidx.compose.foundation.layout.Box(
                        androidx.compose.ui.Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color(0xFF09090A)).padding(24.dp),
                        contentAlignment = androidx.compose.ui.Alignment.Center,
                    ) {
                        val clave = v.substringAfter(':')
                        val dib = com.nocheconfy.apolus.ui.dibujoApolus(clave)
                        com.nocheconfy.apolus.ui.ContenidoEditorLista(clave, "Olimpo", { m ->
                            if (dib != null) com.nocheconfy.apolus.ui.MosaicoLista(dib.first, dib.second, m, com.nocheconfy.apolus.ui.esquinas(14))
                        }) {}
                    }
                    else -> App(nav)
                }
            }
            var t = 0L
            val espera = if (v.startsWith("artista:")) 16000 else if (v.startsWith("buscar") || v == "letra" || v == "sololetra" || v.startsWith("menu-")) 9000 else 3500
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
                        File(dir, nombreCaptura(v) + "-" + ms + ".png").writeBytes(img.encodeToData()!!.bytes)
                    }
                }
                t += 33_000_000
                kotlinx.coroutines.delay(33)
            }
            // --rueda=N: N golpes de rueda hacia abajo (uno cada 3 fotogramas) a media ventana, y lo que tarda cada
            // fotograma en hacerse (composición + medidas + dibujo, en la CPU): quieto, mientras baja y al pararse
            args.firstOrNull { it.startsWith("--rueda=") }?.substringAfter('=')?.toIntOrNull()?.let { golpes ->
                val donde = androidx.compose.ui.geometry.Offset(ancho * 0.62f, alto * 0.55f)
                val lienzo = java.awt.Canvas()
                suspend fun medir(fotogramas: Int, golpe: (Int) -> Boolean): List<Long> {
                    val tiempos = mutableListOf<Long>()
                    for (f in 0 until fotogramas) {
                        if (golpe(f)) {
                            @OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
                            escena.sendPointerEvent(
                                androidx.compose.ui.input.pointer.PointerEventType.Scroll, donde,
                                scrollDelta = androidx.compose.ui.geometry.Offset(0f, 1f),
                                nativeEvent = java.awt.event.MouseWheelEvent(lienzo, java.awt.event.MouseEvent.MOUSE_WHEEL, System.currentTimeMillis(), 0,
                                    donde.x.toInt(), donde.y.toInt(), 0, false, java.awt.event.MouseWheelEvent.WHEEL_UNIT_SCROLL, 3, 1),
                            )
                        }
                        t += 16_666_667
                        val t0 = System.nanoTime()
                        escena.render(t)
                        tiempos += (System.nanoTime() - t0) / 1000
                        kotlinx.coroutines.yield()
                    }
                    return tiempos
                }
                fun resumen(n: String, l: List<Long>) {
                    val s = l.sorted()
                    println("rueda $v · $n: media ${l.average().toInt() / 1000.0} ms · p90 ${s[(s.size * 9) / 10] / 1000.0} ms · máx ${s.last() / 1000.0} ms · ${l.count { it > 16_667 }} de ${l.size} pasan de 16,7 ms")
                }
                resumen("quieto", medir(60) { false })
                resumen("bajando", medir(golpes * 3) { it % 3 == 0 })
                resumen("parándose", medir(60) { false })
                File(dir, nombreCaptura(v) + "-rueda.png").writeBytes(escena.render(t).encodeToData()!!.bytes)
            }
            val img = escena.render(t)
            if (args.any { it.startsWith("--gesto=") }) println("gesto: suena «${Mando.estado.value.cancion?.titulo}» · página ${nav.pila.lastOrNull()?.let { it::class.simpleName + " " + (it as? Pagina.ArtistaDeRed)?.artista?.nombre.orEmpty() }}")
            File(dir, nombreCaptura(v) + ".png").writeBytes(img.encodeToData()!!.bytes)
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

/**
 * Baja entero el audio de YouTube de cada vídeo de [ids] como lo pide ProxyRed (trozos de 1 MB con «&range=») y dice
 * qué contesta YouTube a cada trozo: para saber si corta a partir de algún punto.
 */
private fun pruebaAudio(ids: String) {
    Opciones.cargar(Contexto.app)
    for (v in ids.split(',').map { it.trim() }.filter { it.isNotEmpty() }) {
        val t0 = System.currentTimeMillis()
        val a = try {
            com.nocheconfy.apolus.red.Red.audio(v, com.nocheconfy.apolus.datos.Op.redCalidad.v)
        } catch (e: Exception) {
            println("$v: no se pudo sacar el audio: ${e.message}"); continue
        }
        val cliente = Regex("""[?&]c=([A-Za-z_]+)""").find(a.url)?.groupValues?.get(1)
        val itag = Regex("""[?&]itag=(\d+)""").find(a.url)?.groupValues?.get(1)
        println("$v: ${a.mime} · ${a.kbps} kbps · ${a.tam} bytes · itag $itag · cliente $cliente · sacado en ${System.currentTimeMillis() - t0} ms")
        var pos = 0L
        var k = 0
        while (a.tam <= 0 || pos < a.tam) {
            val fin = if (a.tam > 0) minOf(a.tam - 1, pos + (1L shl 20) - 1) else pos + (1L shl 20) - 1
            val t1 = System.currentTimeMillis()
            val c = java.net.URL(a.url + "&range=$pos-$fin&rn=${k++}").openConnection() as java.net.HttpURLConnection
            c.connectTimeout = 15_000; c.readTimeout = 20_000; c.setRequestProperty("User-Agent", a.agente)
            val codigo = try { c.responseCode } catch (e: Exception) { println("   trozo $k ($pos-$fin): ${e.message}"); break }
            if (codigo >= 400) { println("   trozo $k ($pos-$fin): HTTP $codigo a los ${System.currentTimeMillis() - t1} ms"); break }
            val n = try { c.inputStream.use { it.readBytes().size } } catch (e: Exception) { println("   trozo $k ($pos-$fin): ${e.message}"); break }
            println("   trozo $k ($pos-$fin): HTTP $codigo · $n bytes en ${System.currentTimeMillis() - t1} ms")
            pos += n
            if (n.toLong() < fin - (pos - n) + 1) { println("   dio menos de lo pedido"); break }
        }
        println("   total $pos de ${a.tam} bytes")
    }
    kotlin.system.exitProcess(0)
}

/**
 * Toca enteras (sin sonido) las canciones de internet [ids] como en la app, con ProxyRed y ffmpeg, y apunta cada 5 s
 * por dónde va: si se queda parada a medias, se ve aquí.
 */
private fun pruebaEntera(ids: String) {
    System.setProperty("apolus.mudo", "1")
    val ctx = Contexto.app
    Opciones.cargar(ctx); Escuchas.cargar(ctx); EnRed.cargar(ctx)
    runBlocking { Biblioteca.cargar(ctx) }
    fun <T> enMain(f: () -> T): T = runBlocking(Dispatchers.Main) { f() }
    for (v in ids.split(',').map { it.trim() }.filter { it.isNotEmpty() }) {
        val c = EnRed.conocida(EnRed.idDe(v))
        if (c == null) { println("$v: no está entre las canciones de internet conocidas"); continue }
        println("${c.titulo} · ${c.artista} · dura ${c.duracion / 1000} s")
        enMain { Mando.tocar(listOf(c), 0) }
        val t0 = System.currentTimeMillis()
        var ultimo = -1L
        var quieta = 0
        while (true) {
            Thread.sleep(5000)
            val p = enMain { Mando.posicion() }
            val e = enMain { Mando.estado.value }
            println("   ${(System.currentTimeMillis() - t0) / 1000} s reales → va por ${p / 1000} s${if (!e.sonando) " (no suena)" else ""}")
            quieta = if (p == ultimo) quieta + 1 else 0
            ultimo = p
            if (quieta >= 4) { println("   SE HA QUEDADO PARADA en ${p / 1000} s"); break }
            if (!e.sonando || e.cancion?.id != c.id) { println("   acabó a los ${p / 1000} s (${Mando.diagnostico()})"); break }
        }
    }
    enMain { Mando.cerrar() }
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
/**
 * La fluidez de verdad (con la tarjeta gráfica): en cada pantalla de [vistas], 1 s quieta y luego 14 golpes de rueda
 * (uno cada 70 ms, como al girarla seguido); cuenta cada cuánto llega un fotograma. A 100 Hz deberían ser 10 ms.
 */
private suspend fun probarFluidez(w: androidx.compose.ui.awt.ComposeWindow, nav: Navegacion, vistas: String): Unit = kotlinx.coroutines.coroutineScope {
    kotlinx.coroutines.delay(2500)
    println("dibuja con ${w.renderApi} · pantalla ${w.graphicsConfiguration.device.displayMode.refreshRate} Hz")
    fun resumen(v: String, n: String, l: List<Long>) {
        if (l.isEmpty()) return println("fluidez $v · $n: sin fotogramas")
        val s = l.sorted()
        println("fluidez $v · $n: ${l.size} fotogramas · media ${"%.1f".format(l.average() / 1e6)} ms · p90 ${"%.1f".format(s[s.size * 9 / 10] / 1e6)} ms · " +
            "máx ${"%.1f".format(s.last() / 1e6)} ms · ${l.count { it > 15_000_000 }} tardan más de 15 ms")
    }
    for (v in vistas.split(',')) {
        when {
            v == "buscar" -> nav.ir(Seccion.Buscar)
            v == "biblioteca" -> nav.ir(Seccion.Biblioteca)
            v == "tu" -> nav.ir(Seccion.Tu)
            v.startsWith("artista:") -> { nav.ir(Seccion.Inicio); nav.abrir(Pagina.ArtistaDeRed(com.nocheconfy.apolus.red.ArtistaRed("", v.substringAfter(':'), null))) }
            else -> nav.ir(Seccion.Inicio)
        }
        kotlinx.coroutines.delay(if (v.startsWith("artista:")) 12_000 else 5000)
        val intervalos = java.util.Collections.synchronizedList(mutableListOf<Long>())
        val medir = this@coroutineScope.launch {
            var antes = 0L
            while (true) androidx.compose.runtime.withFrameNanos { t -> if (antes != 0L) intervalos += t - antes; antes = t }
        }
        kotlinx.coroutines.delay(1000)
        val quieto = intervalos.toList(); intervalos.clear()
        val raiz = w.contentPane
        val x = (raiz.width * 0.6).toInt()
        val y = (raiz.height * 0.55).toInt()
        suspend fun rueda(veces: Int, hacia: Int): List<Long> {
            intervalos.clear()
            repeat(veces) {
                javax.swing.SwingUtilities.invokeLater {
                    val c = javax.swing.SwingUtilities.getDeepestComponentAt(raiz, x, y) ?: raiz
                    val p = javax.swing.SwingUtilities.convertPoint(raiz, x, y, c)
                    c.dispatchEvent(java.awt.event.MouseWheelEvent(c, java.awt.event.MouseEvent.MOUSE_WHEEL, System.currentTimeMillis(), 0, p.x, p.y,
                        0, false, java.awt.event.MouseWheelEvent.WHEEL_UNIT_SCROLL, 3, hacia))
                }
                kotlinx.coroutines.delay(70)
            }
            kotlinx.coroutines.delay(700)
            return intervalos.toList()
        }
        // tres pasadas: la primera vez que se ve cada cosa (se compone, se cargan portadas, Java aún «calienta») y
        // luego por lo ya visto (subir) y otra vez abajo
        val primera = rueda(14, 1)
        val subiendo = rueda(14, -1)
        val otraVez = rueda(14, 1)
        // lo que pasa cada 15 s mientras suena música: se apunta lo escuchado y se recalculan Eco, Olimpo, tus artistas…
        val tic = mutableListOf<Long>()
        com.nocheconfy.apolus.datos.Escuchas.datos.value.keys.firstOrNull()?.let { id ->
            repeat(3) {
                kotlinx.coroutines.delay(300)
                intervalos.clear()
                com.nocheconfy.apolus.datos.Escuchas.sumar(id, 1000, false)
                kotlinx.coroutines.delay(500)
                tic += intervalos.toList()
            }
        }
        medir.cancel()
        resumen(v, "al apuntar lo escuchado (cada 15 s)", tic)
        resumen(v, "quieta", quieto)
        resumen(v, "1ª bajada", primera)
        resumen(v, "subiendo", subiendo)
        resumen(v, "2ª bajada", otraVez)
        val img = java.awt.image.BufferedImage(raiz.width, raiz.height, java.awt.image.BufferedImage.TYPE_INT_RGB)
        runCatching { javax.swing.SwingUtilities.invokeAndWait { raiz.paint(img.graphics) } }
    }
    kotlin.system.exitProcess(0)
}

private suspend fun probarMarco(w: androidx.compose.ui.awt.ComposeWindow, estado: androidx.compose.ui.window.WindowState, nav: Navegacion) {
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
    // la pantalla completa del reproductor (desde maximizada: al salir, vuelve a maximizada)
    if (Mando.estado.value.cancion == null) Biblioteca.canciones.value.takeIf { it.isNotEmpty() }?.let { Mando.preparar(it.take(20)) }
    kotlinx.coroutines.delay(500)
    nav.vista = Vista.Letra
    nav.reproductor = true
    kotlinx.coroutines.delay(800)
    com.nocheconfy.apolus.ui.PantallaCompleta.si = true
    kotlinx.coroutines.delay(3000)
    val pantalla = w.graphicsConfiguration.bounds
    println("pantalla del monitor: $pantalla · colocación ${estado.placement}")
    probar("completa")
    com.nocheconfy.apolus.ui.PantallaCompleta.si = false
    kotlinx.coroutines.delay(2500)
    println("al salir: colocación ${estado.placement}")
    probar("tras-completa")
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

/**
 * Prueba los amigos contra el servidor de verdad, como un aparato más (con -Dapolus.datos=<carpeta vacía>, para que
 * tenga su propia sesión): `--prueba-amigos=crear:Nombre,pedir:CODIGO,aceptar,sonar,ver,borrar` (en ese orden).
 */
/** El nombre del archivo de una captura (sin rutas dentro). */
private fun nombreCaptura(v: String) = if (v.startsWith("recortar:")) "recortar" else v.replace(':', '-').replace('/', '-').replace('\\', '-')

/** Para las capturas: portadas de tu biblioteca como fotos de los perfiles de mentira (tú, Hugo, Marcos y Álex). */
private fun fotosDePrueba() {
    val ctx = Contexto.app
    val conPortada = Biblioteca.canciones.value.asSequence().filter { it.ruta != null }.distinctBy { it.albumId }
        .mapNotNull { runCatching { com.nocheconfy.apolus.plataforma.Imagenes.deCancion(ctx, it, 320) }.getOrNull() }.take(4).toList()
    for ((id, img) in listOf("yo", "a1", "a3", "p1").zip(conPortada)) com.nocheconfy.apolus.amigos.Fotos.simuladas[id] = img
}

private fun pruebaAmigos(orden: String) = runBlocking {
    val ctx = Contexto.app
    Opciones.cargar(ctx)
    val a = com.nocheconfy.apolus.amigos.Amigos
    a.iniciar(ctx)
    runCatching { a.entrar() }.onFailure { println("amigos: entrar falló: ${it.message}") }
    for (paso in orden.split(',')) {
        val (que, dato) = paso.substringBefore(':') to paso.substringAfter(':', "")
        try {
            when (que) {
                "crear" -> { a.crear(dato); println("amigos: perfil ${a.perfil.value}") }
                "pedir" -> println("amigos: pedir → " + a.pedir(dato))
                "aceptar" -> {
                    a.refrescar()
                    for (s in a.lista.value.pedidas) { a.responder(s.id, true); println("amigos: aceptada ${s.nombre}") }
                }
                "sonar" -> {
                    val c = com.nocheconfy.apolus.datos.Cancion(
                        id = com.nocheconfy.apolus.datos.EnRed.idDe("dQw4w9WgXcQ"), titulo = "M.A.I", artista = "Milo J", album = "", albumId = 1,
                        duracion = 185_000, carpeta = "Internet", anadida = 0, pista = 0, tipo = "audio/webm", kbps = 0, red = "dQw4w9WgXcQ", portadaUrl = null,
                    )
                    a.alSonar(c, true, 12_000)
                    kotlinx.coroutines.delay(5_000)
                    println("amigos: publicado lo que suena")
                }
                "ver" -> {
                    a.refrescar()
                    val l = a.lista.value
                    println("amigos: ${l.amigos.size} amigos, ${l.pedidas.size} pedidas, ${l.enviadas.size} enviadas, desfase ${l.desfase} ms")
                    for (x in l.amigos) println("amigos:   ${x.nombre} · compartir ${x.compartir} · " +
                        (x.sonando?.let { "«${it.pista.titulo}» de ${it.pista.artista} · vivo ${it.vivo(l.ahora())} · portada ${it.pista.portada}" } ?: "nada"))
                }
                "borrar" -> { a.salir(true); println("amigos: perfil borrado (${a.perfil.value})") }
                // foto:<ruta de una foto>: tu foto (el cuadrado del centro); quitarfoto; fotos: guarda las de tus amigos en fotos-prueba
                "foto" -> {
                    val img = com.nocheconfy.apolus.plataforma.Imagenes.foto(File(dato).readBytes(), 1600)
                    val lado = minOf(img.width, img.height).toFloat()
                    val jpeg = com.nocheconfy.apolus.plataforma.Imagenes.jpegCuadrado(img, (img.width - lado) / 2, (img.height - lado) / 2, lado, 320)
                    a.ponerFoto(jpeg)
                    println("amigos: foto puesta (${jpeg.size} bytes, versión ${a.perfil.value?.foto})")
                }
                "quitarfoto" -> { a.ponerFoto(null); println("amigos: foto quitada (versión ${a.perfil.value?.foto})") }
                "fotos" -> {
                    a.refrescar()
                    val l = a.lista.value
                    val dir = File(ctx.filesDir, "fotos-prueba").apply { mkdirs() }
                    for ((id, nombre, v) in l.amigos.map { Triple(it.id, it.nombre, it.foto) } + l.pedidas.map { Triple(it.id, it.nombre, it.foto) } +
                        l.enviadas.map { Triple(it.id, it.nombre, it.foto) }) {
                        val img = v?.let { com.nocheconfy.apolus.amigos.Fotos.cargar(id, it) }
                        println("amigos:   foto de $nombre: versión $v → ${if (img != null) "${img.width}x${img.height}" else "ninguna"}")
                        if (img != null) File(dir, "$nombre.png").writeBytes(
                            org.jetbrains.skia.Image.makeFromBitmap(img.asSkiaBitmap()).encodeToData()!!.bytes)
                    }
                }
                // caratula:Título|Artista: la portada que verían tus amigos de una canción de tu móvil
                "caratula" -> {
                    val c = com.nocheconfy.apolus.datos.Cancion(
                        id = 1, titulo = dato.substringBefore('|'), artista = dato.substringAfter('|'), album = "", albumId = 1, duracion = 0,
                        carpeta = "", anadida = 0, pista = 0, tipo = "audio/mpeg", kbps = 0, red = null, portadaUrl = null,
                    )
                    println("amigos: portada de «${c.titulo}»: " + com.nocheconfy.apolus.amigos.Caratulas.buscar(c))
                }
            }
        } catch (e: Exception) {
            println("amigos: $que falló: ${e.message}")
        }
    }
}
