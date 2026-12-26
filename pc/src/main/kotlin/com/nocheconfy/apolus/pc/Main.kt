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
import com.nocheconfy.apolus.datos.Op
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
    // internet como el navegador: el proxy y los certificados de Windows (redes de institutos, oficinas…)
    RedDeWindows.usar()
    if (args.any { it.startsWith("--captura=") || it.startsWith("--prueba") || it.startsWith("--icono=") }) System.setProperty("apolus.prueba", "1")
    // (las capturas, siempre en silencio: un gesto de prueba puede poner a sonar una canción)
    if (args.any { it == "--prueba-marco" || it.startsWith("--prueba-fluidez=") || it.startsWith("--captura=") }) System.setProperty("apolus.mudo", "1")
    // una sola copia: si Apolus ya está abierto (quizá en segundo plano, en los iconos ocultos), se enseña ese y ya
    if (System.getProperty("apolus.prueba") == null && System.getProperty("apolus.datos") == null && UnaSola.avisarALaOtra()) return
    val ctx = Contexto.app
    if (System.getProperty("apolus.prueba") == null) recuperarTmp(ctx)
    args.firstOrNull { it.startsWith("--captura=") }?.let { return captura(File(it.substringAfter('=')), args) }
    args.firstOrNull { it.startsWith("--clave-icono=") }?.let { System.setProperty("apolus.icono", it.substringAfter('=')) }
    args.firstOrNull { it.startsWith("--icono=") }?.let { return icono(File(it.substringAfter('='))) }
    args.firstOrNull { it.startsWith("--prueba-sesion=") }?.let { return pruebaSesion(it.substringAfter('=')) }
    args.firstOrNull { it.startsWith("--prueba-limitador=") }?.let { return pruebaLimitador(it.substringAfter('=')) }
    args.firstOrNull { it.startsWith("--prueba-cruce=") }?.let { return pruebaCruce(it.substringAfter('=')) }
    args.firstOrNull { it.startsWith("--prueba-cola=") }?.let { return pruebaCola(it.substringAfter('=')) }
    args.firstOrNull { it.startsWith("--prueba-sincro=") }?.let { return pruebaSincro(it.substringAfter('=')) }
    args.firstOrNull { it.startsWith("--prueba-sonido=") }?.let { return pruebaSonido(it.substringAfter('=')) }
    args.firstOrNull { it.startsWith("--prueba-letra=") }?.let { return pruebaLetra(it.substringAfter('=').toLong()) }
    args.firstOrNull { it.startsWith("--prueba-ia") }?.let { return pruebaIa(it.substringAfter('=', "").split(',').filter { v -> v.isNotBlank() }) }
    args.firstOrNull { it.startsWith("--prueba-cambios") }?.let { return pruebaCambios(it.substringAfter('=', "5").toIntOrNull() ?: 5) }
    args.firstOrNull { it.startsWith("--prueba-audio=") }?.let { return pruebaAudio(it.substringAfter('=')) }
    args.firstOrNull { it.startsWith("--prueba-guardar=") }?.let { return pruebaGuardar(it.substringAfter('=')) }
    // --prueba-buscar=<búsqueda>[|<otra>]: las primeras canciones de internet que salen, con su vídeo (para probarlas)
    args.firstOrNull { it.startsWith("--prueba-buscar=") }?.let { a ->
        Opciones.cargar(Contexto.app)
        for (q in a.substringAfter('=').split('|')) {
            val r = runCatching { runBlocking { com.nocheconfy.apolus.red.Red.buscar(q, com.nocheconfy.apolus.red.TipoRed.Canciones) } }
            r.onFailure { println("$q: ${it.message}") }
            r.getOrNull()?.canciones?.take(4)?.forEach { c -> println("$q → ${c.red} · ${c.titulo} · ${c.artista} · ${c.duracion / 1000} s") }
        }
        kotlin.system.exitProcess(0)
    }
    args.firstOrNull { it.startsWith("--prueba-entera=") }?.let { return pruebaEntera(it.substringAfter('=')) }
    args.firstOrNull { it.startsWith("--prueba-enlace=") }?.let { return pruebaEnlace(it.substringAfter('=')) }
    if ("--prueba-escucha" in args) return pruebaEscucha()
    args.firstOrNull { it.startsWith("--prueba-lab=") }?.let { return pruebaLab(it.substringAfter('=')) }
    args.firstOrNull { it.startsWith("--prueba-amigos=") }?.let { return pruebaAmigos(it.substringAfter('=')) }
    args.firstOrNull { it.startsWith("--prueba-gustos=") }?.let { return pruebaGustos(it.substringAfter('=')) }
    if (args.any { it == "--prueba-mini" }) return pruebaMini()
    Opciones.cargar(ctx)
    Escuchas.cargar(ctx)
    Sincronias.cargar(ctx)
    Favoritas.cargar(ctx)
    com.nocheconfy.apolus.datos.ArtistasFavoritos.cargar(ctx); com.nocheconfy.apolus.datos.Gustos.cargar(ctx)
    EnRed.cargar(ctx)
    Preferencias.cargar(ctx)
    com.nocheconfy.apolus.datos.AspectoListas.cargar(ctx)
    com.nocheconfy.apolus.sonido.Laboratorio.cargar(ctx)
    // lo que necesita la primera canción de internet, ya pedido (en segundo plano): así suena antes
    com.nocheconfy.apolus.red.Red.calentar()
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
        // el minirreproductor (el botón de la barra de abajo): una ventanita siempre encima; al abrirlo, la grande se
        // minimiza (sigue en la barra de tareas) y «Abrir Apolus» la trae de vuelta
        val mini = com.nocheconfy.apolus.ui.MiniReproductor
        if (mini.abierto && !pruebaMarco) VentanaMini(
            icono = remember(com.nocheconfy.apolus.datos.Op.icono.v) { iconoVentana() },
            junto = { ventana.get() },
            alAbrirApolus = { mini.abierto = false; mostrar() },
            alCerrar = { mini.abierto = false },
        )
        LaunchedEffect(mini.abierto) { if (mini.abierto && abierta && !pruebaMarco) estado.isMinimized = true }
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
                    PuenteElysium.iniciar(ctx) { mostrar() }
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
    Opciones.cargar(ctx); Escuchas.cargar(ctx); Sincronias.cargar(ctx); Favoritas.cargar(ctx); com.nocheconfy.apolus.datos.ArtistasFavoritos.cargar(ctx); com.nocheconfy.apolus.datos.Gustos.cargar(ctx); EnRed.cargar(ctx); Preferencias.cargar(ctx)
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
        // --demo (con -Dapolus.datos=<carpeta de ejemplo> y la música de ejemplo): escuchas, favoritas, artistas que te
        // gustan y listas traídas inventadas, para las capturas de la web
        if ("--demo" in args) { com.nocheconfy.apolus.datos.Demo.si = true; prepararDemo(ctx) }
        withContext(Dispatchers.Main) {
            val q = args.firstOrNull { it.startsWith("--cancion=") }?.substringAfter('=')
            // --desde=…: de dónde dice que suena (para ver cómo cabe un nombre largo)
            val desde = args.firstOrNull { it.startsWith("--desde=") }?.substringAfter('=') ?: "Tu biblioteca"
            // --cancion-red=<búsqueda>: la primera canción de internet que salga (p. ej. una hecha con IA)
            val qRed = args.firstOrNull { it.startsWith("--cancion-red=") }?.substringAfter('=')
            val deRed = qRed?.let { t ->
                runCatching { withContext(Dispatchers.IO) { com.nocheconfy.apolus.red.Red.buscar(t, com.nocheconfy.apolus.red.TipoRed.Canciones) } }
                    .getOrNull()?.canciones?.firstOrNull()
            }
            if (deRed != null) Mando.preparar(listOf(deRed), nombre = desde)
            else if (q != null) Biblioteca.buscar(Biblioteca.canciones.value, q).firstOrNull()?.let { c ->
                // --cola=album: detrás, el resto de su álbum (para ver la cola con canciones)
                val resto = if (args.contains("--cola=album")) Biblioteca.canciones.value.filter { it.albumId == c.albumId && it.id != c.id } else emptyList()
                Mando.preparar(listOf(c) + resto, nombre = if (resto.isEmpty()) desde else c.album)
            }
            else Mando.restaurar()
            // --en=<segundos>: por dónde va (para la letra)
            args.firstOrNull { it.startsWith("--en=") }?.substringAfter('=')?.toLongOrNull()?.let { Mando.saltar(it * 1000) }
            // --sonar: y que suene (en silencio: las capturas van mudas), p. ej. para ver qué pasa al acabarse la cola
            if ("--sonar" in args) Mando.alternar()
            Mando.refrescar()
        }
    }
    args.firstOrNull { it.startsWith("--fuente=") }?.let { a ->
        val f = File(a.substringAfter('='))
        println("fuente añadida: " + com.nocheconfy.apolus.datos.FuentesPropias.anadir(f.name, f.readBytes()))
    }
    args.firstOrNull { it.startsWith("--estilo=") }?.let { Preferencias.ponerEstilo(ctx, it.substringAfter('=')) }
    // --modo=lados|vertical: cómo se pasa de la portada a la letra y la cola en el móvil de pie (solo esta vez, sin guardarlo)
    args.firstOrNull { it.startsWith("--modo=") }?.let { Opciones.probar("cambioVista", it.substringAfter('=')) }
    // --temporada=nevada|guirnalda|reyes|terciopelo|jersey: con ese tema de temporada
    // (las capturas, sin tema si no se pide: lo que se enseña en la web no cambia con las fechas)
    com.nocheconfy.apolus.ui.Temporada.fijado = true
    // la bienvenida no sale sola en las capturas: --bienvenida=hola|crear|entrar|artistas|listo la enseña en ese paso
    com.nocheconfy.apolus.ui.Bienvenida.fijada = true
    args.firstOrNull { it.startsWith("--bienvenida=") }?.let { a ->
        com.nocheconfy.apolus.ui.Bienvenida.paso = com.nocheconfy.apolus.ui.Bienvenida.Paso.entries.firstOrNull { it.name.equals(a.substringAfter('='), true) }
    }
    // --recorrido=N: el recorrido, en su paso N (desde 0)
    args.firstOrNull { it.startsWith("--recorrido=") }?.substringAfter('=')?.toIntOrNull()?.let { n ->
        com.nocheconfy.apolus.ui.Recorrido.empezar()
        com.nocheconfy.apolus.ui.Recorrido.paso = n
    }
    args.firstOrNull { it.startsWith("--temporada=") }?.let { com.nocheconfy.apolus.ui.Temporada.tema = com.nocheconfy.apolus.ui.TemaNavidad.de(it.substringAfter('=')) }
    // --odisea=N: tu Odisea (el resumen del año), quieta en su pantalla N (desde 0), aunque no sea diciembre.
    // --odisea=N:pregunta, con las preguntas sin responder; --odisea=N:mover, sin quedarse quieta (para --video)
    args.firstOrNull { it.startsWith("--odisea=") }?.substringAfter('=')?.let { a ->
        val n = a.substringBefore(':').toIntOrNull() ?: return@let
        val extra = a.substringAfter(':', "")
        com.nocheconfy.apolus.datos.Odisea.forzada = true
        com.nocheconfy.apolus.ui.OdiseaVista.fija = extra != "mover"
        com.nocheconfy.apolus.ui.OdiseaVista.pregunta = extra == "pregunta"
        com.nocheconfy.apolus.ui.OdiseaVista.abrir(n)
    }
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
    // --continuar: las que seguirían a la cola de ahora al acabarse («Reproducción automática»)
    if ("--continuar" in args) runBlocking {
        val e = Mando.estado.value
        val cola = listOfNotNull(e.cancion) + e.siguientes.map { it.second }
        val t0 = System.currentTimeMillis()
        val l = com.nocheconfy.apolus.datos.Continuar.parecidas(cola)
        println("continuar: ${l.size} en ${System.currentTimeMillis() - t0} ms tras «${cola.lastOrNull()?.titulo}» (${cola.size} en la cola): " +
            l.take(10).joinToString(" / ") { it.titulo + " — " + it.artista + if (it.red != null) " [yt]" else " [tuya]" })
    }
    // --oraculo: la cola de «Girar» (tu música y las de fuera según tus gustos)
    if ("--oraculo" in args) {
        com.nocheconfy.apolus.datos.Mezclas.cargar(ctx)
        val t0 = System.currentTimeMillis()
        val l = com.nocheconfy.apolus.datos.Oraculo.cola(ctx)
        println("oraculo: ${l.size} canciones (${l.count { it.red != null }} de fuera) en ${System.currentTimeMillis() - t0} ms: " +
            l.take(14).joinToString(" / ") { it.titulo + " — " + it.artista + if (it.red != null) " [yt]" else " [tuya]" })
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
            sp.traerEnlace(ctx, a.substringAfter('=')) { m, d -> contar(m, d); m?.let { println("  kicker: ${it.kicker} · de: ${it.de}") }; hecho.countDown() }
            hecho.await(300, java.util.concurrent.TimeUnit.SECONDS)
            println("spotify: lista en ${System.currentTimeMillis() - t0} ms")
        }
        // --buscar-listas=<texto>: las listas de YouTube Music que salen al buscarlo (sus enlaces, para probar «Traer listas»)
        args.firstOrNull { it.startsWith("--buscar-listas=") }?.let { a ->
            runBlocking { runCatching { com.nocheconfy.apolus.red.Red.buscarListas(a.substringAfter('=')) } }
                .onSuccess { l -> l.take(6).forEach { println("lista: ${it.titulo} — ${it.artista} · ${it.url}") } }
                .onFailure { println("lista: fallo $it") }
        }
        // --leer-capturas=<a.png,b.png>: lee esas capturas como «Desde capturas» y dice qué lista sale
        args.firstOrNull { it.startsWith("--leer-capturas=") }?.let { a ->
            val t0 = System.currentTimeMillis()
            val capturas = a.substringAfter('=').split(',').map { f ->
                runBlocking { com.nocheconfy.apolus.plataforma.leerTexto(ctx, File(f).readBytes()) }
            }
            val l = com.nocheconfy.apolus.datos.Traer.leerCapturas(capturas)
            println("capturas: «${l.nombre}» · ${l.servicio?.nombre} · ${l.pistas.size} canciones (${System.currentTimeMillis() - t0} ms)")
            l.pistas.forEachIndexed { i, p -> println("  ${i + 1}. ${p.titulo} — ${p.artista}") }
            // --traer: y la trae como «Desde capturas» (buscando cada una)
            if ("--traer" in args) {
                val hecho = java.util.concurrent.CountDownLatch(1)
                sp.traerPistas(ctx, l.nombre ?: "Lista de prueba", l.servicio ?: com.nocheconfy.apolus.datos.Traer.Servicio.Capturas, l.pistas) { m, d ->
                    contar(m, d); m?.let { println("  kicker: ${it.kicker} · de: ${it.de}") }; hecho.countDown()
                }
                hecho.await(300, java.util.concurrent.TimeUnit.SECONDS)
            }
        }
    }
    // --gustos-capturas=<a.jpg,b.jpg>: «Tus gustos» como si eligieras esas capturas (espera a que se lean y se busquen);
    // con --gustos-guardar, además, lo guarda
    args.firstOrNull { it.startsWith("--gustos-capturas=") }?.let { a ->
        val e = com.nocheconfy.apolus.ui.GustosEstado
        e.leer(ctx, a.substringAfter('=').split(',').map { f -> File(f).name to { File(f).inputStream() as java.io.InputStream } })
        val t0 = System.currentTimeMillis()
        while ((e.leyendo != null || e.comprobando || (e.leidos == null && e.aviso == null)) && System.currentTimeMillis() - t0 < 120_000) Thread.sleep(200)
        println("gustos: ${e.leidos?.artistas?.size} artistas · ${e.leidos?.canciones?.size} canciones · aviso ${e.aviso}")
        if ("--gustos-guardar" in args) runBlocking(Dispatchers.Main) { e.guardar() }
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
        com.nocheconfy.apolus.ui.PanelesDePrueba.posicion = null
        com.nocheconfy.apolus.ui.CarruselDePrueba.pagina = 0
        com.nocheconfy.apolus.ui.CarruselDePrueba.fraccion = 0f
        com.nocheconfy.apolus.ui.CarruselDePrueba.opciones = false
        com.nocheconfy.apolus.ui.MenuCancion.cerrar()
        com.nocheconfy.apolus.ui.MenuCancionDePrueba.sub = null
        when {
            v == "inicio" -> nav.seccion = Seccion.Inicio
            // --ver=menu-cancion:raton|dedo[:listas|artistas][:biblioteca]: el menú de una canción (la que suena), ya
            // abierto: con el ratón (donde estaría el puntero) o con el dedo (desde abajo); con su parte de al lado abierta
            v.startsWith("menu-cancion") -> {
                com.nocheconfy.apolus.datos.Mezclas.cargar(ctx)
                val partes = v.split(':')
                com.nocheconfy.apolus.ui.MenuCancionDePrueba.sub = partes.firstOrNull { it == "listas" || it == "artistas" }
                nav.seccion = if ("biblioteca" in partes) Seccion.Biblioteca else Seccion.Inicio
                val c = Mando.estado.value.cancion ?: Biblioteca.canciones.value.firstOrNull()
                if (c != null) com.nocheconfy.apolus.ui.MenuCancion.abrir(
                    c, if (partes.getOrNull(1) == "dedo") null else androidx.compose.ui.geometry.Offset(ancho * 0.42f, alto * 0.22f),
                )
            }
            v.startsWith("buscar") -> {
                nav.seccion = Seccion.Buscar
                val q = v.substringAfter(':', "")
                Busqueda.texto = q
                Busqueda.buscado = q
            }
            v == "biblioteca" -> nav.seccion = Seccion.Biblioteca
            // --ver=biblioteca-listas: Biblioteca en «Listas» (con «Traer una lista» arriba)
            v == "biblioteca-listas" -> {
                com.nocheconfy.apolus.ui.BibliotecaAlAbrir.listas = true
                com.nocheconfy.apolus.datos.Mezclas.cargar(ctx)
                nav.seccion = Seccion.Biblioteca
            }
            // --ver=biblioteca:<listas|albumes|artistas|canciones>[:rejilla][:az]: con una pastilla elegida (o «todo»)
            v.startsWith("biblioteca:") -> {
                val partes = v.split(':')
                com.nocheconfy.apolus.ui.BibliotecaAlAbrir.clase = com.nocheconfy.apolus.ui.Clase.entries.firstOrNull {
                    com.nocheconfy.apolus.datos.Biblioteca.normal(it.nombre) == partes[1]
                }
                if ("rejilla" in partes) com.nocheconfy.apolus.datos.Opciones.probar("bibliotecaCuadricula", true)
                if ("az" in partes) com.nocheconfy.apolus.datos.Opciones.probar("bibliotecaOrden", "az")
                com.nocheconfy.apolus.datos.Mezclas.cargar(ctx)
                // «demo» (en la copia de las capturas): dos artistas que te gustan y un álbum y un sencillo traídos
                if ("demo" in partes) {
                    val todas = com.nocheconfy.apolus.datos.Biblioteca.canciones.value
                    val artistas = com.nocheconfy.apolus.datos.Biblioteca.artistas(todas).sortedByDescending { it.canciones.size }.take(2)
                    for (a in artistas) if (!com.nocheconfy.apolus.datos.ArtistasFavoritos.leGusta(a.nombre)) com.nocheconfy.apolus.datos.ArtistasFavoritos.alternar(a.nombre)
                    val discos = com.nocheconfy.apolus.datos.Biblioteca.albumes(todas).sortedByDescending { it.canciones.size }
                    val ahora = System.currentTimeMillis()
                    kotlinx.coroutines.runBlocking {
                        discos.getOrNull(1)?.let { d ->
                            com.nocheconfy.apolus.datos.Mezclas.anadir(ctx, com.nocheconfy.apolus.datos.Mezclas.Mezcla("spotify:album:demo#$ahora", "spotify",
                                "De Spotify", d.titulo, d.artista, d.canciones, ahora, guardada = true, de = "spotify:album:demo"))
                        }
                        discos.getOrNull(2)?.let { d ->
                            com.nocheconfy.apolus.datos.Mezclas.anadir(ctx, com.nocheconfy.apolus.datos.Mezclas.Mezcla("youtube:lista:demo#$ahora", "spotify",
                                "De YouTube Music", d.canciones.first().titulo, d.artista, d.canciones.take(1), ahora - 1, guardada = true, de = "youtube:lista:demo"))
                        }
                    }
                }
                nav.seccion = Seccion.Biblioteca
            }
            // --ver=capturas[:amazon|lista|leyendo]: «Desde capturas» (vacía, desde un enlace de Amazon Music, con una lista
            // leída de unas capturas de mentira, o leyendo)
            v == "capturas" || v.startsWith("capturas:") -> {
                val e = com.nocheconfy.apolus.ui.CapturasEstado
                e.olvidar()
                when (v.substringAfter(':', "")) {
                    "amazon" -> e.servicio = com.nocheconfy.apolus.datos.Traer.Servicio.AmazonMusic
                    "leyendo" -> e.leyendo = 1 to 4
                    "lista" -> {
                        e.servicio = com.nocheconfy.apolus.datos.Traer.Servicio.AmazonMusic
                        e.nombre = "Éxitos para el coche"
                        e.leidas = 2
                        e.pistas.addAll(listOf(
                            "Flowers" to "Miley Cyrus", "La Bachata" to "Manuel Turizo", "TQG" to "KAROL G, Shakira",
                            "Ella Baila Sola" to "Eslabon Armado, Peso Pluma", "De Música Ligera" to "Soda Stereo", "Despechá" to "ROSALÍA",
                            "Quevedo: Bzrp Music Sessions, Vol. 52" to "Bizarrap, Quevedo", "7 rings" to "Ariana Grande",
                            "Tití Me Preguntó" to "Bad Bunny", "Vampiros" to "Rels B", "Columbia" to "Quevedo", "Beso" to "ROSALÍA, Rauw Alejandro",
                        ).map { (t, a) -> com.nocheconfy.apolus.datos.Spotify.Pista(t, a) })
                    }
                }
                nav.abrir(Pagina.Importar)
                nav.abrir(Pagina.Capturas)
            }
            v == "tu" -> nav.seccion = Seccion.Tu
            v == "ajustes" -> nav.abrir(Pagina.Ajustes)
            v == "reproductor" -> { nav.vista = Vista.Reproductor; nav.reproductor = true }
            v == "letra" -> { nav.vista = Vista.Letra; nav.reproductor = true }
            v == "cola" -> { nav.vista = Vista.Cola; nav.reproductor = true }
            // --ver=menu (el menú «⋯» del reproductor del móvil)
            v == "menu" -> { nav.vista = Vista.Reproductor; nav.reproductor = true; nav.menu = true }
            // --ver=lados:1 (con «a los lados», el carrusel de la portada en la letra; 0.4: a medio deslizar; «opciones»:
            // con la portada tocada)
            v.startsWith("lados:") -> {
                val x = v.substringAfter(':')
                if (x == "opciones") com.nocheconfy.apolus.ui.CarruselDePrueba.opciones = true
                else x.toFloatOrNull()?.let { f ->
                    val pagina = kotlin.math.round(f).toInt()
                    com.nocheconfy.apolus.ui.CarruselDePrueba.pagina = pagina
                    com.nocheconfy.apolus.ui.CarruselDePrueba.fraccion = f - pagina
                }
                nav.vista = Vista.Reproductor; nav.reproductor = true
            }
            // --ver=paneles:0.5 (los paneles del móvil a medio camino: 0 portada, 1 letra, 2 cola)
            v.startsWith("paneles:") -> {
                com.nocheconfy.apolus.ui.PanelesDePrueba.posicion = v.substringAfter(':').toFloatOrNull()
                nav.vista = Vista.Reproductor; nav.reproductor = true
            }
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
            v == "gustos" -> nav.abrir(Pagina.Gustos)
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
            // --ver=amigos / amigos-nuevo / amigo:a1 (amigos de mentira, sin servidor; desde la 0.20 están en «Tú»)
            v == "amigos" -> { com.nocheconfy.apolus.amigos.Amigos.simular(); fotosDePrueba(); nav.seccion = Seccion.Tu }
            v == "amigos-nuevo" -> { com.nocheconfy.apolus.amigos.Amigos.simular(conPerfil = false); nav.seccion = Seccion.Tu }
            // --ver=amigos-solo (con perfil y sin amigos todavía)
            v == "amigos-solo" -> {
                com.nocheconfy.apolus.amigos.Amigos.simular(); fotosDePrueba()
                com.nocheconfy.apolus.amigos.Amigos.simularSinAmigos()
                nav.seccion = Seccion.Tu
            }
            // --ver=anadir («Añadir amigos»: su contenido, sobre el fondo) / perfil («Tu perfil») / yo[:pestaña] (cómo te ven)
            v == "anadir" -> { com.nocheconfy.apolus.amigos.Amigos.simular(); fotosDePrueba() }
            v == "perfil" -> { com.nocheconfy.apolus.amigos.Amigos.simular(); fotosDePrueba(); nav.abrir(Pagina.EditarPerfil) }
            // --ver=unir[:confirmar|:otros|:nuevo] («Unir a otro perfil tuyo»: el código; o ya de quién es, con tu perfil solo
            // aquí, también en otro aparato o sin perfil aquí) / codigo-aparato[:usado] («Usar en otro aparato»; usado: otro
            // aparato ya lo ha puesto). Los diálogos, sobre el fondo.
            v == "unir" || v.startsWith("unir:") || v.startsWith("codigo-aparato") -> {
                val a = com.nocheconfy.apolus.amigos.Amigos
                a.simular(conPerfil = v != "unir:nuevo"); fotosDePrueba()
                a.simularAparatos(if (v == "unir" || v == "unir:confirmar") 1 else 2)
            }
            v.startsWith("yo") && (v == "yo" || v.startsWith("yo:")) -> {
                com.nocheconfy.apolus.datos.Mezclas.cargar(ctx)
                com.nocheconfy.apolus.amigos.Amigos.simular(); fotosDePrueba()
                runBlocking { com.nocheconfy.apolus.amigos.Amigos.estanteDePrueba("yo", "Alex", 210) }
                com.nocheconfy.apolus.ui.PestanaAlAbrir.n = v.substringAfter(':', "0").toIntOrNull() ?: 0
                nav.seccion = Seccion.Tu
                nav.abrir(Pagina.Amigo("yo"))
            }
            // --ver=importar[:leyendo|buscando|hecha|fallo] (la página de importar; buscando: van llegando canciones de mentira)
            v == "importar" || v.startsWith("importar:") -> {
                com.nocheconfy.apolus.datos.Mezclas.cargar(ctx)
                nav.abrir(Pagina.Importar)
                importacionDePrueba(v.substringAfter(':', ""))
            }
            // --ver=amigo:a1 / amigo:a1:1 (con la pestaña «Álbumes» de «Lo que más escucha»; 2: «Artistas»)
            v.startsWith("amigo:") -> {
                com.nocheconfy.apolus.amigos.Amigos.simular(); fotosDePrueba()
                val (id, pestana) = v.substringAfter(':').split(':').let { it[0] to (it.getOrNull(1)?.toIntOrNull() ?: 0) }
                com.nocheconfy.apolus.ui.PestanaAlAbrir.n = pestana
                nav.abrir(Pagina.Amigo(id))
            }
            // --ver=amigo-real[:pestaña]: Hugo con TU estante (armado con tu música, pasado a texto y leído como le
            // llegaría a un amigo), para ver que lo que se manda se lee y se ve bien; dice cuánto pesa y qué lleva
            v.startsWith("amigo-real") -> {
                com.nocheconfy.apolus.datos.Mezclas.cargar(ctx)
                com.nocheconfy.apolus.amigos.Amigos.simular(); fotosDePrueba()
                val a = com.nocheconfy.apolus.amigos.Amigos
                val t0 = System.currentTimeMillis()
                val texto = runBlocking { a.estanteDePrueba("a1", "Hugo", 25) }
                val e = a.perfiles.value["a1"]?.estante
                println("estante: ${texto.length} caracteres en ${System.currentTimeMillis() - t0} ms · Mezclas leídas ${com.nocheconfy.apolus.datos.Mezclas.leida}")
                if (e == null) println("estante: no se ha leído") else {
                    println("estante: ${e.listas.size} listas: " + e.listas.joinToString { "${it.nombre} (${it.pistas.size}/${it.total}, icono ${it.icono?.take(24)})" })
                    println("estante: ${e.canciones.size} canciones, ${e.canciones.count { it.portada != null }} con portada · " + e.canciones.take(3).joinToString { it.titulo })
                    println("estante: ${e.discos.size} discos, ${e.discos.count { it.portada != null }} con portada · " + e.discos.take(3).joinToString { "${it.titulo} (${it.pistas.size})" })
                    println("estante: ${e.artistas.size} artistas, ${e.artistas.count { it.portada != null }} con foto · " + e.artistas.take(4).joinToString { it.nombre })
                    println("estante: colección ${e.coleccion}")
                }
                com.nocheconfy.apolus.ui.PestanaAlAbrir.n = v.substringAfter(':', "0").toIntOrNull() ?: 0
                nav.abrir(Pagina.Amigo("a1"))
            }
            // --ver=lista-amigo:a1:0 / disco-amigo:a1:0 (una lista o un disco de un amigo de mentira)
            v.startsWith("lista-amigo:") || v.startsWith("disco-amigo:") -> {
                com.nocheconfy.apolus.amigos.Amigos.simular(); fotosDePrueba()
                val (id, n) = v.substringAfter(':').split(':').let { it[0] to (it.getOrNull(1)?.toIntOrNull() ?: 0) }
                val perfil = com.nocheconfy.apolus.amigos.Amigos.perfiles.value[id]
                val e = perfil?.estante
                nav.abrir(Pagina.Amigo(id))
                if (perfil != null && e != null) nav.abrir(
                    if (v.startsWith("lista")) Pagina.ListaDeAmigo(perfil.amigo.nombre, lista = e.listas[n]) else Pagina.ListaDeAmigo(perfil.amigo.nombre, disco = e.discos[n])
                )
            }
            v.startsWith("listas-amigo:") -> {
                com.nocheconfy.apolus.amigos.Amigos.simular(); fotosDePrueba()
                nav.abrir(Pagina.Amigo(v.substringAfter(':'))); nav.abrir(Pagina.ListasDeAmigo(v.substringAfter(':')))
            }
            v == "inicio-amigos" -> { com.nocheconfy.apolus.amigos.Amigos.simular(); fotosDePrueba(); nav.seccion = Seccion.Inicio }
            v == "tu-amigos" -> { com.nocheconfy.apolus.amigos.Amigos.simular(); nav.seccion = Seccion.Tu }
            // --ver=recortar:<ruta de una foto> (encuadrar esa foto, como al cambiar la tuya)
            v.startsWith("recortar:") -> {
                com.nocheconfy.apolus.amigos.Amigos.simular()
                runCatching { com.nocheconfy.apolus.plataforma.Imagenes.foto(File(v.substringAfter(':')).readBytes(), 1600) }
                    .onSuccess { com.nocheconfy.apolus.ui.FotoAlAbrir.img = it }.onFailure { println("recortar: ${it.message}") }
            }
            // --ver=banner:<ruta de una foto> (encuadrar esa foto como tu banner)
            v.startsWith("banner:") -> { com.nocheconfy.apolus.amigos.Amigos.simular(); fotosDePrueba() }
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
        // --banner=<ruta de una foto>: tu perfil (de mentira) con esa foto de banner, recortada al centro en 2:1
        args.firstOrNull { it.startsWith("--banner=") }?.let { a ->
            runCatching {
                val img = com.nocheconfy.apolus.plataforma.Imagenes.foto(File(a.substringAfter('=')).readBytes(), 1600)
                val h = minOf(img.height.toFloat(), img.width / 2f)
                val jpeg = com.nocheconfy.apolus.plataforma.Imagenes.jpegRecorte(img, (img.width - h * 2f) / 2f, (img.height - h) / 2f, h * 2f, h, 1280, 640)
                runBlocking { com.nocheconfy.apolus.amigos.Amigos.ponerBanner(jpeg) }
            }.onFailure { println("banner: ${it.message}") }
        }
        val fotoBanner = if (v.startsWith("banner:")) runCatching {
            com.nocheconfy.apolus.plataforma.Imagenes.foto(File(v.substringAfter(':')).readBytes(), 1600)
        }.getOrNull() else null
        // todo en un solo hilo (el bucle de runBlocking): si los delay() de las animaciones vuelven desde otro hilo,
        // ImageComposeScene puede bloquearse (dos cerrojos cruzados entre el reloj de fotogramas y su repartidor)
        runBlocking {
            val hilo = coroutineContext[kotlin.coroutines.ContinuationInterceptor]!!
            val recorte = if (v.startsWith("recortar:")) com.nocheconfy.apolus.ui.FotoAlAbrir.img.also { com.nocheconfy.apolus.ui.FotoAlAbrir.img = null } else null
            // --densidad=2.625: los mismos dp a los píxeles de un móvil de verdad (el A57: --ancho=411 --alto=914)
            val densidad = args.firstOrNull { it.startsWith("--densidad=") }?.substringAfter('=')?.toFloatOrNull() ?: 1f
            val escena = ImageComposeScene((ancho * densidad).toInt(), (alto * densidad).toInt(), Density(densidad), coroutineContext = hilo) {
                when {
                    v == "menu-bandeja" -> ContenidoMenuBandeja({}, {})
                    // --ver=mini: el minirreproductor (--ancho=380 --alto=112 en tira; más alto, con la portada grande)
                    v == "mini" -> com.nocheconfy.apolus.ui.ContenidoMini()
                    // el diálogo no se pinta fuera de pantalla: su contenido, sobre el fondo
                    recorte != null -> androidx.compose.foundation.layout.Box(
                        androidx.compose.ui.Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color(0xFF09090A)).padding(24.dp),
                        contentAlignment = androidx.compose.ui.Alignment.Center,
                    ) { com.nocheconfy.apolus.ui.EncuadreFoto(recorte, {}, {}) }
                    fotoBanner != null -> androidx.compose.foundation.layout.Box(
                        androidx.compose.ui.Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color(0xFF09090A)).padding(18.dp),
                        contentAlignment = androidx.compose.ui.Alignment.Center,
                    ) { com.nocheconfy.apolus.ui.EncuadreBannerVista(fotoBanner, null, {}, {}) }
                    // --ver=anadir: «Añadir amigos» (el diálogo, sobre el fondo)
                    v == "anadir" -> androidx.compose.foundation.layout.Box(
                        androidx.compose.ui.Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color(0xFF09090A)).padding(24.dp),
                        contentAlignment = androidx.compose.ui.Alignment.Center,
                    ) { com.nocheconfy.apolus.amigos.Amigos.perfil.value?.let { com.nocheconfy.apolus.ui.ContenidoAnadir(it) {} } }
                    v == "unir" || v.startsWith("unir:") -> androidx.compose.foundation.layout.Box(
                        androidx.compose.ui.Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color(0xFF09090A)).padding(24.dp),
                        contentAlignment = androidx.compose.ui.Alignment.Center,
                    ) {
                        val prueba = if (v == "unir") null else com.nocheconfy.apolus.amigos.PerfilCodigo("a1", "Alexito", 255, 1, 1, false)
                        com.nocheconfy.apolus.ui.ContenidoUnirPerfil(prueba) {}
                    }
                    v.startsWith("codigo-aparato") -> androidx.compose.foundation.layout.Box(
                        androidx.compose.ui.Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color(0xFF09090A)).padding(24.dp),
                        contentAlignment = androidx.compose.ui.Alignment.Center,
                    ) {
                        val hasta = remember { System.currentTimeMillis() + 9 * 60_000L + 41_500 }
                        com.nocheconfy.apolus.ui.ContenidoCodigoAparato("K7QM2XPA", hasta, unidosPrueba = if (v.endsWith(":usado")) 3 else 2, alOtro = {}) {}
                    }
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
            // --espera=ms: cuánto se deja correr antes de la foto (si no, lo de cada vista)
            val espera = args.firstOrNull { it.startsWith("--espera=") }?.substringAfter('=')?.toIntOrNull()
                ?: if (v.startsWith("artista:")) 16000 else if (v.startsWith("buscar") || v == "letra" || v == "sololetra" || v.startsWith("menu-")) 9000 else 3500
            val inicio = System.currentTimeMillis()
            val fin = inicio + espera
            // --fotogramas=60,180,400: también guarda cómo está a esos milisegundos (para ver las animaciones de entrada)
            val fotos = args.firstOrNull { it.startsWith("--fotogramas=") }?.substringAfter('=')?.split(',')?.mapNotNull { it.trim().toLongOrNull() }
                ?.toMutableList() ?: mutableListOf()
            // --gesto=x1:y1:x2:y2 (píxeles): a los 2 s, un dedo pulsa en (x1, y1), arrastra hasta (x2, y2) y suelta
            var gesto = args.firstOrNull { it.startsWith("--gesto=") }?.substringAfter('=')?.split(':')?.mapNotNull { it.toFloatOrNull() }
                ?.takeIf { it.size == 4 }
            // --clic-derecho=x:y (píxeles): a los 2 s, el botón derecho del ratón ahí · --mantener=x:y: a los 2 s, un dedo
            // que se queda quieto ahí 0,8 s y se levanta (los dos dicen después si se abrió el menú de una canción)
            var clicDerecho = args.firstOrNull { it.startsWith("--clic-derecho=") }?.substringAfter('=')?.split(':')?.mapNotNull { it.toFloatOrNull() }
                ?.takeIf { it.size == 2 }
            var mantener = args.firstOrNull { it.startsWith("--mantener=") }?.substringAfter('=')?.split(':')?.mapNotNull { it.toFloatOrNull() }
                ?.takeIf { it.size == 2 }
            // --doble-toque=x:y (píxeles): a los 2 s, dos toques de dedo seguidos ahí (dice después si suena o no)
            var dobleToque = args.firstOrNull { it.startsWith("--doble-toque=") }?.substringAfter('=')?.split(':')?.mapNotNull { it.toFloatOrNull() }
                ?.takeIf { it.size == 2 }
            while (System.currentTimeMillis() < fin) {
                val img = escena.render(t)
                val ya = System.currentTimeMillis() - inicio
                val cd = clicDerecho
                if (cd != null && ya >= 2000) {
                    clicDerecho = null
                    val antes = Mando.estado.value.cancion?.titulo
                    val p = androidx.compose.ui.geometry.Offset(cd[0], cd[1])
                    @OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
                    run {
                        val raton = androidx.compose.ui.input.pointer.PointerType.Mouse
                        escena.sendPointerEvent(androidx.compose.ui.input.pointer.PointerEventType.Move, p, timeMillis = t / 1_000_000, type = raton)
                        t += 16_000_000; escena.render(t)
                        escena.sendPointerEvent(androidx.compose.ui.input.pointer.PointerEventType.Press, p, timeMillis = t / 1_000_000, type = raton,
                            buttons = androidx.compose.ui.input.pointer.PointerButtons(isSecondaryPressed = true),
                            button = androidx.compose.ui.input.pointer.PointerButton.Secondary)
                        t += 90_000_000; escena.render(t)
                        escena.sendPointerEvent(androidx.compose.ui.input.pointer.PointerEventType.Release, p, timeMillis = t / 1_000_000, type = raton,
                            buttons = androidx.compose.ui.input.pointer.PointerButtons(),
                            button = androidx.compose.ui.input.pointer.PointerButton.Secondary)
                    }
                    t += 16_000_000; escena.render(t)
                    println("clic derecho: menú de «${com.nocheconfy.apolus.ui.MenuCancion.abierto?.c?.titulo}» en ${com.nocheconfy.apolus.ui.MenuCancion.abierto?.donde} · suena «$antes» → «${Mando.estado.value.cancion?.titulo}»")
                }
                val dt = dobleToque
                if (dt != null && ya >= 2000) {
                    dobleToque = null
                    val antes = Mando.estado.value.sonando
                    val p = androidx.compose.ui.geometry.Offset(dt[0], dt[1])
                    val dedo = androidx.compose.ui.input.pointer.PointerType.Touch
                    repeat(2) {
                        @OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
                        escena.sendPointerEvent(androidx.compose.ui.input.pointer.PointerEventType.Press, p, timeMillis = t / 1_000_000, type = dedo)
                        t += 50_000_000; escena.render(t); kotlinx.coroutines.delay(50)
                        @OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
                        escena.sendPointerEvent(androidx.compose.ui.input.pointer.PointerEventType.Release, p, timeMillis = t / 1_000_000, type = dedo)
                        t += 90_000_000; escena.render(t); kotlinx.coroutines.delay(90)
                    }
                    kotlinx.coroutines.delay(300)
                    println("doble toque: sonaba $antes → suena ${Mando.estado.value.sonando} · vista ${nav.vista}")
                }
                val mt = mantener
                if (mt != null && ya >= 2000) {
                    mantener = null
                    val antes = Mando.estado.value.cancion?.titulo
                    val p = androidx.compose.ui.geometry.Offset(mt[0], mt[1])
                    val dedo = androidx.compose.ui.input.pointer.PointerType.Touch
                    @OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
                    escena.sendPointerEvent(androidx.compose.ui.input.pointer.PointerEventType.Press, p, timeMillis = t / 1_000_000, type = dedo)
                    // con delay(): así corre el reloj de «mantener» (va en este mismo hilo)
                    repeat(25) { t += 33_000_000; escena.render(t); kotlinx.coroutines.delay(33) }
                    @OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
                    escena.sendPointerEvent(androidx.compose.ui.input.pointer.PointerEventType.Release, p, timeMillis = t / 1_000_000, type = dedo)
                    t += 16_000_000; escena.render(t)
                    println("mantener: menú de «${com.nocheconfy.apolus.ui.MenuCancion.abierto?.c?.titulo}» (desde abajo: ${com.nocheconfy.apolus.ui.MenuCancion.abierto?.donde == null}) · suena «$antes» → «${Mando.estado.value.cancion?.titulo}»")
                }
                val g = gesto
                if (g != null && ya >= 2000) {
                    gesto = null
                    @OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
                    run {
                        val antes = com.nocheconfy.apolus.sonido.Laboratorio.ajustes.value
                        // con la hora de cada fotograma (como un dedo de verdad: 12 pasos de 16 ms), para que la velocidad salga bien;
                        // --gesto-lento: 40 pasos de 50 ms (soltando ya parado, sin velocidad)
                        val lento = args.contains("--gesto-lento")
                        val pasos = if (lento) 40 else 12
                        val cada = if (lento) 50_000_000L else 16_000_000L
                        val tocar = androidx.compose.ui.input.pointer.PointerType.Touch
                        escena.sendPointerEvent(androidx.compose.ui.input.pointer.PointerEventType.Press, androidx.compose.ui.geometry.Offset(g[0], g[1]),
                            timeMillis = t / 1_000_000, type = tocar)
                        for (k in 1..pasos) {
                            t += cada; escena.render(t)
                            val f = k / pasos.toFloat()
                            escena.sendPointerEvent(androidx.compose.ui.input.pointer.PointerEventType.Move,
                                androidx.compose.ui.geometry.Offset(g[0] + (g[2] - g[0]) * f, g[1] + (g[3] - g[1]) * f),
                                timeMillis = t / 1_000_000, type = tocar)
                        }
                        if (lento) { t += 200_000_000; escena.render(t) }
                        escena.sendPointerEvent(androidx.compose.ui.input.pointer.PointerEventType.Release, androidx.compose.ui.geometry.Offset(g[2], g[3]),
                            timeMillis = t / 1_000_000, type = tocar)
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
            // --video=N: N fotogramas más, cada 1/30 s (nombre-v000.png…), para montar un vídeo de las animaciones
            args.firstOrNull { it.startsWith("--video=") }?.substringAfter('=')?.toIntOrNull()?.let { n ->
                for (k in 0 until n) {
                    t += 33_333_333
                    val f = escena.render(t)
                    File(dir, nombreCaptura(v) + "-v" + k.toString().padStart(3, '0') + ".png").writeBytes(f.encodeToData()!!.bytes)
                    kotlinx.coroutines.yield()
                }
            }
            val img = escena.render(t)
            if ("--sonar" in args) Mando.estado.value.let { e -> println("sonar: suena «${e.cancion?.titulo}» (${if (e.sonando) "sonando" else "parada"}) · ${e.siguientes.size} detrás: " + e.siguientes.take(4).joinToString(" / ") { it.second.titulo + " — " + it.second.artista }) }
            if (args.any { it.startsWith("--gesto=") }) println("gesto: suena «${Mando.estado.value.cancion?.titulo}» · página ${nav.pila.lastOrNull()?.let { it::class.simpleName + " " + (it as? Pagina.ArtistaDeRed)?.artista?.nombre.orEmpty() }} · vista ${nav.vista} · reproductor ${if (nav.reproductor) "abierto" else "cerrado"}")
            File(dir, nombreCaptura(v) + ".png").writeBytes(img.encodeToData()!!.bytes)
            escena.close()
        }
        println("captura: $v")
    }
    Mando.cerrar()
    kotlin.system.exitProcess(0)
}

/**
 * Prueba la ventana del minirreproductor: la abre fuera de la pantalla (sin quitarte el foco), mira cómo es (siempre
 * encima, sin botón en la barra de tareas, esquinas de Windows 11), la pasa a grande y otra vez a tira, y se cierra.
 */
private fun pruebaMini() {
    System.setProperty("apolus.mudo", "1")
    val ctx = Contexto.app
    Opciones.cargar(ctx); Escuchas.cargar(ctx); Favoritas.cargar(ctx); com.nocheconfy.apolus.datos.ArtistasFavoritos.cargar(ctx); com.nocheconfy.apolus.datos.Gustos.cargar(ctx)
    runBlocking { Biblioteca.cargar(ctx); withContext(Dispatchers.Main) { Mando.restaurar(); Mando.refrescar() } }
    application {
        VentanaMini(remember { iconoVentana() }, junto = { null }, alAbrirApolus = {}, alCerrar = { exitApplication() }, prueba = true)
        LaunchedEffect(Unit) {
            kotlinx.coroutines.delay(2500)
            val d = java.awt.Window.getWindows().filterIsInstance<androidx.compose.ui.awt.ComposeDialog>().firstOrNull { it.isDisplayable }
            if (d == null) println("mini: no hay ventana") else {
                println("mini: suena «${Mando.estado.value.cancion?.titulo}»")
                println("mini: encima=${d.isAlwaysOnTop} sinBordes=${d.isUndecorated} estirable=${d.isResizable} modal=${d.modalityType} " +
                    "dueño=${d.owner?.javaClass?.simpleName} visible=${d.isVisible} enfocable=${d.focusableWindowState}")
                println("mini: tira ${d.bounds.width}x${d.bounds.height} en ${d.bounds.x},${d.bounds.y} · mínimo ${d.minimumSize.width}x${d.minimumSize.height}")
                println("mini: windows ${infoVentanaMini(d.windowHandle)}")
                PruebaMini.cambiar?.invoke(true)
                kotlinx.coroutines.delay(1000)
                println("mini: grande ${d.bounds.width}x${d.bounds.height} en ${d.bounds.x},${d.bounds.y}")
                PruebaMini.cambiar?.invoke(false)
                kotlinx.coroutines.delay(1000)
                println("mini: tira otra vez ${d.bounds.width}x${d.bounds.height} en ${d.bounds.x},${d.bounds.y}")
            }
            exitApplication()
        }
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
 * «Guardar» de verdad (Descargas, como en el móvil), sobre la copia de tus datos: [que] = un álbum que buscar
 * («album:KAROL G Tropicoqueta») o ids de YouTube separados por comas. Espera a que acabe y dice qué se ha guardado y el
 * aviso que saldría.
 */
private fun pruebaGuardar(que: String) {
    val ctx = Contexto.app
    Opciones.cargar(ctx); EnRed.cargar(ctx)
    runBlocking { Biblioteca.cargar(ctx) }
    val red = com.nocheconfy.apolus.red.Red
    val lista: List<com.nocheconfy.apolus.datos.Cancion> = runBlocking {
        if (que.startsWith("album:")) {
            val a = red.buscar(que.substringAfter(':'), com.nocheconfy.apolus.red.TipoRed.Albumes).albumes.firstOrNull()
                ?: run { println("no sale ningún álbum"); kotlin.system.exitProcess(1) }
            println("álbum: ${a.titulo} · ${a.artista}")
            red.album(a)
        } else que.split(',').map { it.trim() }.filter { it.isNotEmpty() }.mapNotNull { v ->
            red.buscar(v, com.nocheconfy.apolus.red.TipoRed.Canciones).canciones.firstOrNull { it.red == v }
                ?: run { println("$v: no sale al buscarlo"); null }
        }
    }
    // solo las que no estén ya guardadas en la copia (para que se bajen de verdad)
    for (c in lista) runBlocking { if (EnRed.guardada(c.id) != null) com.nocheconfy.apolus.datos.Descargas.borrar(ctx, c) }
    val t0 = System.currentTimeMillis()
    val n = com.nocheconfy.apolus.datos.Descargas.guardarTodas(ctx, lista)
    println("guardando $n canciones…")
    var avisos = 0
    var ultimo = com.nocheconfy.apolus.ui.Avisos.vez
    while (com.nocheconfy.apolus.datos.Descargas.progreso.value.isNotEmpty() && System.currentTimeMillis() - t0 < 600_000) {
        Thread.sleep(250)
        if (com.nocheconfy.apolus.ui.Avisos.vez != ultimo) { ultimo = com.nocheconfy.apolus.ui.Avisos.vez; avisos++; println("   aviso: ${com.nocheconfy.apolus.ui.Avisos.texto}") }
    }
    Thread.sleep(800)
    if (com.nocheconfy.apolus.ui.Avisos.vez != ultimo) { avisos++; println("   aviso: ${com.nocheconfy.apolus.ui.Avisos.texto}") }
    for (c in lista) {
        val f = c.red?.let { com.nocheconfy.apolus.datos.Descargas.archivoDe(ctx, it) }
        println("   ${if (f != null) "ok " else "NO "} ${c.titulo} · ${f?.length() ?: 0} bytes")
    }
    println("${lista.count { c -> c.red?.let { com.nocheconfy.apolus.datos.Descargas.archivoDe(ctx, it) } != null }} de ${lista.size} guardadas en " +
        "${(System.currentTimeMillis() - t0) / 1000} s · $avisos avisos")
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

/**
 * El detector de IA (con la copia de tus datos): cuántas de tu biblioteca marca y por qué, y lo que dice de [videos]
 * (ids de YouTube) después de sacar su audio y preguntar a YouTube por su etiqueta.
 */
private fun pruebaIa(videos: List<String>) {
    val ctx = Contexto.app
    Opciones.cargar(ctx); EnRed.cargar(ctx)
    val Ia = com.nocheconfy.apolus.datos.Ia
    runBlocking {
        var n = 0
        while (Ia.tamLista == 0 && n++ < 60) kotlinx.coroutines.delay(500)
        println("lista de artistas de IA: ${Ia.tamLista} nombres")
        Biblioteca.cargar(ctx)
        val todas = Biblioteca.canciones.value
        val marcadas = todas.mapNotNull { c -> Ia.de(c)?.let { c to it } }
        println("tu biblioteca: ${todas.size} canciones, marcadas como IA: ${marcadas.size}")
        marcadas.take(30).forEach { (c, v) -> println("  IA ${v.motivo} «${v.texto}» · ${c.titulo} · ${c.artista}") }
        // casos a mano: artistas de la lista, con alguien de verdad, nombres cortos, títulos
        for ((titulo, artista) in listOf("Livin' on Borrowed Time" to "Breaking Rust", "Dust on the Wind" to "The Velvet Sundown",
                "Tension" to "Dj Goja x Jason Derulo x Melody", "Algo" to "Iris", "Hola (AI Cover)" to "Fulano", "Normal" to "Bad Bunny")) {
            val c = com.nocheconfy.apolus.datos.Cancion(titulo.hashCode().toLong(), titulo, artista, "", 0, 0, "", 0, 0, "audio/mpeg", 0)
            println("  a mano: $titulo · $artista → ${Ia.de(c)?.let { "${it.motivo} «${it.texto}»" } ?: "no es IA"}")
        }
        for (v in videos) {
            val t = System.currentTimeMillis()
            val a = runCatching { com.nocheconfy.apolus.red.Red.audio(v, "alta") }
            println("\n$v: audio ${if (a.isSuccess) "bien" else "FALLO ${a.exceptionOrNull()?.message}"} en ${System.currentTimeMillis() - t} ms")
            // la etiqueta llega por detrás
            var k = 0
            var veredicto: com.nocheconfy.apolus.datos.Ia.Veredicto? = null
            val c = com.nocheconfy.apolus.datos.Cancion(EnRed.idDe(v), "?", if (v == videos.first()) "Alguien" else "Otro", "", 0, 0, "Internet", 0, 0,
                "audio/webm", 0, red = v)
            while (k++ < 20) { veredicto = Ia.de(c); if (veredicto != null) break; kotlinx.coroutines.delay(300) }
            println("   veredicto: ${veredicto?.let { "${it.motivo} «${it.texto}»" } ?: "no es IA"}")
        }
        kotlinx.coroutines.delay(800)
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
 * El acceso de Apolus del menú Inicio lleva el mismo AppUserModelID («Apolus»): así Windows, FluentFlyout y Elysium saben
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

/**
 * El paso de una canción a otra, sin sonar: «a|b|ms|salida.raw[|disco]» toca [a] y detrás [b] con el motor de verdad, pero
 * a un archivo (PCM 16 bits, 48 kHz, estéreo), con la mezcla de [ms] (0: sin mezcla). «disco»: como si fueran seguidas
 * del mismo disco. Dice en qué marco entra la siguiente; luego se mira el archivo (huecos, cómo se mezclan).
 */
private fun pruebaCruce(arg: String) {
    val p = arg.split('|')
    val ms = p.getOrNull(2)?.toFloatOrNull() ?: 6000f
    val salida = File(p.getOrNull(3) ?: "cruce.raw")
    Opciones.cargar(Contexto.app)
    Op.volumen.poner(1f)
    Op.cruceDiscos.poner(true)
    if (ms <= 0f) Op.cruce.poner(false) else { Op.cruce.poner(true); Op.cruceMs.poner(ms) }
    val altavoz = com.nocheconfy.apolus.musica.AltavozArchivo(salida)
    val m = com.nocheconfy.apolus.musica.Motor(altavoz)
    val fin = java.util.concurrent.CountDownLatch(1)
    fun s(marcos: Long) = "%.3f s".format(java.util.Locale.ROOT, marcos / 48000.0)
    m.alCruzar = { id, _ ->
        println("entra la $id en el marco ${altavoz.marcos} (${s(altavoz.marcos)} de salida), empezando en su ${m.posicionMs()} ms")
        m.siguiente = null
    }
    m.siguiente = com.nocheconfy.apolus.musica.Motor.Proxima(2, p[1], 1f, p.getOrNull(4) == "disco")
    m.abrir(1, p[0], 0, true, 1f,
        alAcabar = { _ -> println("acabó: ${altavoz.marcos} marcos (${s(altavoz.marcos)})"); fin.countDown() },
        alFallar = { _, e -> println("falló: $e"); fin.countDown() })
    if (!fin.await(120, java.util.concurrent.TimeUnit.SECONDS)) println("no acabó en 2 min")
    altavoz.cerrar()
    kotlin.system.exitProcess(0)
}

/**
 * La cola de verdad (Mando y el altavoz, sin sonido) con archivos sueltos: «ruta1|ruta2|…|ms». Cada medio segundo dice
 * qué suena y por dónde va: la siguiente tiene que entrar sola al empezar la mezcla, con su posición desde el principio.
 */
/**
 * Tus gustos, paso a paso (en la copia de las pruebas: no toca lo tuyo). Los pasos van separados por «|»:
 * leer:<a.jpg,b.jpg> (lee tu Wrapped o tu Recap y los busca) · guardar (lo leído, a tus gustos) · mezcla:<artista> ·
 * descubrir · onda:<género> (hace esa mezcla y dice cuánto dura y de quién es) · continuar:<artista> (lo que sonaría al
 * acabarse una lista suya) · ranking (tus artistas y su escena).
 */
private fun pruebaGustos(arg: String) {
    System.setProperty("apolus.mudo", "1")
    val ctx = Contexto.app
    Opciones.cargar(ctx); Escuchas.cargar(ctx); EnRed.cargar(ctx); Favoritas.cargar(ctx)
    com.nocheconfy.apolus.datos.ArtistasFavoritos.cargar(ctx)
    runBlocking { Biblioteca.cargar(ctx) }
    val g = com.nocheconfy.apolus.datos.Gustos
    g.cargar(ctx)
    val red = com.nocheconfy.apolus.red.Red
    var leidos: com.nocheconfy.apolus.datos.Gustos.Leidos? = null
    fun minutos(l: List<com.nocheconfy.apolus.datos.Cancion>) = l.sumOf { if (it.duracion > 0) it.duracion else 200_000L } / 60_000.0
    fun contar(l: List<com.nocheconfy.apolus.datos.Cancion>, contexto: List<String>) {
        val sin = l.count { it.duracion <= 0 }
        println("  ${l.size} canciones · %.0f min (%.1f h)%s".format(java.util.Locale.ROOT, minutos(l), minutos(l) / 60, if (sin > 0) " · $sin sin duración" else ""))
        val porArtista = l.groupingBy { it.artistaPrincipal }.eachCount().entries.sortedByDescending { it.value }
        println("  artistas (${porArtista.size}): " + porArtista.joinToString(", ") { "${it.key} ${it.value}" })
        val nada = l.filter { g.afinidad(it.artista, contexto) < 0.05 }
        println("  sin nada que ver contigo ni con lo que suena: ${nada.size}" + if (nada.isEmpty()) "" else " → " + nada.joinToString(", ") { it.artista })
        l.forEachIndexed { i, c -> println("   %2d. %s — %s · %d:%02d · afinidad %.2f".format(java.util.Locale.ROOT, i + 1, c.titulo, c.artista, c.duracion / 60_000, c.duracion / 1000 % 60, g.afinidad(c.artista, contexto))) }
    }
    for (paso in arg.split('|').map { it.trim() }.filter { it.isNotEmpty() }) {
        val que = paso.substringBefore(':')
        val de = paso.substringAfter(':', "")
        val t0 = System.currentTimeMillis()
        println("== $paso")
        when (que) {
            "leer" -> {
                val capturas = de.split(',').map { f -> runBlocking { com.nocheconfy.apolus.plataforma.leerTexto(ctx, File(f).readBytes()) } }
                val l = g.leerCapturas(capturas)
                println("  leído en ${System.currentTimeMillis() - t0} ms: ${l.artistas.size} artistas · ${l.canciones.size} canciones · ondas ${l.ondas}")
                val b = runBlocking { g.comprobar(l) }
                leidos = b
                b.artistas.forEach { println("   artista: ${it.nombre} · %.2f · ${it.fuente}%s".format(java.util.Locale.ROOT, it.peso, if (it.nombre in b.dudosos) " · NO SALE" else "")) }
                b.canciones.forEach { println("   canción: ${it.titulo} — ${it.artista.ifBlank { "?" }} · ${it.fuente}") }
                println("  comprobado en ${System.currentTimeMillis() - t0} ms")
            }
            "lineas" -> for (f in de.split(',')) {
                val c = runBlocking { com.nocheconfy.apolus.plataforma.leerTexto(ctx, File(f).readBytes()) }
                println("  ${File(f).name}: ${c.lineas.size} líneas")
                c.lineas.sortedWith(compareBy({ it.y }, { it.x })).forEach { l ->
                    println("   x %.3f y %.3f ancho %.3f alto %.3f · %s".format(java.util.Locale.ROOT, l.x, l.y, l.ancho, l.alto, l.texto))
                }
            }
            "cortados" -> leidos?.let { println("  cortados: ${it.cortados} · dudosos: ${it.dudosos}") }
            "guardar" -> leidos?.let { l ->
                g.anadir(l.artistas.filter { it.nombre !in l.dudosos }, l.canciones.filter { it.artista.isNotBlank() }, l.ondas, corazon = true)
                println("  guardado: ${g.declarados.value.artistas.size} artistas · ${g.declarados.value.canciones.size} canciones · ondas ${g.declarados.value.ondas}")
            }
            "ranking" -> {
                runBlocking { g.completarVecinos() }
                g.ranking().take(15).forEach { (n, p) -> println("   %-22s %.2f · con %s".format(java.util.Locale.ROOT, n, p, g.vecinosDe(n).take(6).joinToString(", ") { it.first })) }
            }
            "mezcla", "descubrir", "onda" -> {
                runBlocking { g.completarVecinos() }
                val tipo = if (que == "mezcla") "artista" else que
                val m = runBlocking { com.nocheconfy.apolus.datos.Mezclas.probar(tipo, de.ifBlank { "descubrir" }) }
                if (m == null) println("  no sale") else {
                    println("  «${m.titulo}» · ${m.detalle} (${System.currentTimeMillis() - t0} ms)")
                    contar(m.canciones, if (que == "mezcla") listOf(de) else emptyList())
                }
            }
            "continuar" -> {
                val cola = runCatching { runBlocking { red.buscar(de, com.nocheconfy.apolus.red.TipoRed.Canciones).canciones } }.getOrElse { println("  sin red: $it"); emptyList() }
                    .filter { Biblioteca.normal(it.artista).contains(Biblioteca.normal(de)) }.take(10)
                println("  la lista: " + cola.joinToString(", ") { it.titulo })
                val r = runBlocking { com.nocheconfy.apolus.datos.Continuar.parecidas(cola) }
                println("  sigue con (${System.currentTimeMillis() - t0} ms):")
                contar(r, cola.map { it.artista })
            }
            else -> println("  ¿$que?")
        }
    }
    kotlin.system.exitProcess(0)
}

private fun pruebaCola(arg: String) {
    System.setProperty("apolus.mudo", "1")
    val partes = arg.split('|')
    val ms = partes.last().toFloatOrNull()
    val rutas = if (ms != null) partes.dropLast(1) else partes
    val ctx = Contexto.app
    Opciones.cargar(ctx); Escuchas.cargar(ctx); EnRed.cargar(ctx)
    if (ms != null) { if (ms <= 0f) Op.cruce.poner(false) else { Op.cruce.poner(true); Op.cruceMs.poner(ms) } }
    val canciones = rutas.mapIndexed { i, r ->
        com.nocheconfy.apolus.datos.Cancion(900_000L + i, File(r).nameWithoutExtension, "Prueba", "", 0, 0, File(r).parent, 0, 0, "audio/flac", 0, ruta = r)
    }
    runBlocking(Dispatchers.Main) { Mando.tocar(canciones, 0) }
    val t0 = System.currentTimeMillis()
    var antes: String? = null
    while (System.currentTimeMillis() - t0 < 120_000) {
        Thread.sleep(500)
        val (e, p) = runBlocking(Dispatchers.Main) { Mando.estado.value to Mando.posicion() }
        val t = (System.currentTimeMillis() - t0) / 1000.0
        val titulo = e.cancion?.titulo
        println("%6.1f s · %s · %s%s".format(java.util.Locale.ROOT, t, titulo, "%.1f s".format(java.util.Locale.ROOT, p / 1000.0), if (e.sonando) "" else " (parada)")
            + if (titulo != antes) "   ← cambia" else "")
        antes = titulo
        if (!e.sonando) break
    }
    runBlocking(Dispatchers.Main) { Mando.cerrar() }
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
        val s16 = com.nocheconfy.apolus.musica.Motor().probarConversion(f32, igual)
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
/**
 * Para las capturas de «Importar»: una lista de mentira con canciones de tu biblioteca. [fase]: «leyendo», «hecha»,
 * «fallo» o «buscando» (por defecto con algo escrito: van llegando, como de verdad); vacío, la página esperando.
 */
private fun importacionDePrueba(fase: String) {
    if (fase.isEmpty()) return
    val sp = com.nocheconfy.apolus.datos.Spotify
    val todas = Biblioteca.canciones.value.filter { it.portadaUrl != null || it.ruta != null }.distinctBy { it.albumId }
        .shuffled(java.util.Random(5)).take(46)
    val portada = todas.firstOrNull { it.portadaUrl != null }?.portadaUrl
    val base = com.nocheconfy.apolus.datos.Spotify.Importacion(
        "https://open.spotify.com/playlist/37i9dQZF1DX10zKzsJ2jva", com.nocheconfy.apolus.datos.Spotify.Importacion.Fase.Leyendo,
    )
    val leida = base.copy(fase = com.nocheconfy.apolus.datos.Spotify.Importacion.Fase.Buscando, nombre = "Noches de verano", autor = "Alex",
        portada = portada, total = 50)
    fun hecha() = leida.copy(
        fase = com.nocheconfy.apolus.datos.Spotify.Importacion.Fase.Hecha, hechas = 50, halladas = todas,
        mezcla = com.nocheconfy.apolus.datos.Mezclas.Mezcla("prueba#1", "spotify", "De Spotify", "Noches de verano",
            com.nocheconfy.apolus.datos.Mezclas.detalle(todas), todas, System.currentTimeMillis(), guardada = true, de = "prueba"),
        mensaje = "«Noches de verano»: ${todas.size} de 50 canciones (las demás no las encuentro)",
    )
    when (fase) {
        "leyendo" -> sp.simularImportacion(base)
        // una de YouTube Music, a medias
        "youtube" -> sp.simularImportacion(leida.copy(enlace = "https://music.youtube.com/playlist?list=PL-2728rI_SBgxzxipCd40uNntpAZOZjJv",
            servicio = com.nocheconfy.apolus.datos.Traer.Servicio.YoutubeMusic, nombre = "Las 100 Mejores Del Rock En Tu Idioma", autor = "Familia Lopez",
            hechas = 31, total = 100, halladas = todas.take(28)))
        "hecha" -> sp.simularImportacion(hecha())
        "fallo" -> sp.simularImportacion(base.copy(fase = com.nocheconfy.apolus.datos.Spotify.Importacion.Fase.Fallo,
            mensaje = "Ese enlace no es de una lista ni de un álbum de Spotify"))
        else -> {
            sp.simularImportacion(leida)
            Thread {
                Thread.sleep(500)
                for ((k, c) in todas.withIndex()) {
                    // las primeras de golpe (las que ya tenías), luego cada poco (las que se buscan)
                    Thread.sleep(if (k < 5) 60 else 300)
                    val ahora = sp.importacion.value ?: return@Thread
                    sp.simularImportacion(ahora.copy(hechas = minOf(50, k + 3), halladas = ahora.halladas + c))
                }
                Thread.sleep(400)
                sp.simularImportacion(hecha())
            }.apply { isDaemon = true }.start()
        }
    }
}

/** Lo de [captura] `--demo`: solo la primera vez (lo hecho se queda en la carpeta de ejemplo). */
private suspend fun prepararDemo(ctx: Contexto) {
    val todas = Biblioteca.canciones.value.sortedBy { it.ruta }
    if (todas.isEmpty()) return
    val r = java.util.Random(11)
    val orden = todas.shuffled(r)
    if (Escuchas.datos.value.isEmpty()) {
        for ((i, c) in orden.withIndex().reversed()) {
            val veces = when { i < 6 -> 30 - i * 3; i < 20 -> 8 - i / 4; i < 40 -> 2; else -> 0 }
            repeat(veces) { Escuchas.sumar(c.id, c.duracion, true) }
        }
    }
    if (Favoritas.datos.value.isEmpty()) for (c in orden.take(16)) Favoritas.alternar(c.id)
    val artistas = Biblioteca.artistas(todas).sortedByDescending { it.canciones.size }
    if (com.nocheconfy.apolus.datos.ArtistasFavoritos.datos.value.isEmpty()) {
        for (a in artistas.take(3)) com.nocheconfy.apolus.datos.ArtistasFavoritos.alternar(a.nombre)
    }
    val m = com.nocheconfy.apolus.datos.Mezclas
    m.cargar(ctx)
    // «Tus mezclas» con la música de ejemplo (sin canciones de internet)
    for (x in m.mezclas.value) if (x.tipo != "spotify" && x.canciones.any { it.red != null }) m.quitar(x.id)
    if (m.mezclas.value.none { it.tipo != "spotify" }) {
        val ahora = System.currentTimeMillis()
        suspend fun viva(id: String, tipo: String, kicker: String, titulo: String, de: String, cs: List<com.nocheconfy.apolus.datos.Cancion>) {
            m.anadir(ctx, com.nocheconfy.apolus.datos.Mezclas.Mezcla(id, tipo, kicker, titulo, m.detalle(cs), cs, ahora, de = de))
            m.guardarMezcla(id, false)
        }
        for ((k, a) in artistas.take(2).withIndex()) {
            val cs = (a.canciones + orden.filter { it.artistaPrincipal != a.nombre }.take(14)).shuffled(java.util.Random(k.toLong()))
            viva("artista:${a.nombre}#$ahora", "artista", "Mezcla de", a.nombre, a.nombre, cs)
        }
        viva("onda:Synthpop#$ahora", "onda", "Tu mezcla de", "Synthpop", "Synthpop", orden.take(20))
        viva("descubrir#$ahora", "descubrir", "Para ti, cada 3 días", "Descubrimiento", "", orden.takeLast(20))
    }
    if (m.mezclas.value.none { it.tipo == "spotify" }) {
        val ahora = System.currentTimeMillis()
        val disco = Biblioteca.albumes(todas).maxBy { it.canciones.size }
        m.anadir(ctx, com.nocheconfy.apolus.datos.Mezclas.Mezcla("spotify:album:demo#$ahora", "spotify", "De Spotify", disco.titulo, disco.artista, disco.canciones, ahora - 7_200_000,
            guardada = true, de = "spotify:album:demo"))
        val coche = orden.drop(3).take(18)
        m.anadir(ctx, com.nocheconfy.apolus.datos.Mezclas.Mezcla("spotify:playlist:demo#$ahora", "spotify", "De Spotify", "Para el coche", m.detalle(coche), coche, ahora - 3_600_000,
            guardada = true, de = "spotify:playlist:demo"))
        val noches = orden.drop(12).take(14)
        m.anadir(ctx, com.nocheconfy.apolus.datos.Mezclas.Mezcla("youtube:lista:PLdemo#$ahora", "spotify", "De YouTube Music", "Noches de verano", m.detalle(noches), noches, ahora - 600_000,
            guardada = true, de = "youtube:lista:PLdemo"))
    }
}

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
                // codigo: uno para usar este perfil en otro aparato; quien:CODIGO (de quién es, sin gastarlo); unir:CODIGO
                "codigo" -> a.codigoAparato().let { (c, hasta) -> println("amigos: código de aparato $c (caduca en ${(hasta - System.currentTimeMillis()) / 1000} s)") }
                "quien" -> println("amigos: quien → ${a.verCodigo(dato)}")
                "unir" -> {
                    a.unirAparato(dato)
                    val l = a.lista.value
                    println("amigos: unido → ${a.perfil.value} · amigos ${l.amigos.map { it.nombre }} · pedidas ${l.pedidas.map { it.nombre }}")
                }
                "sesion" -> println("amigos: perfil ${a.perfil.value?.let { "${it.nombre} (${it.id}) en ${it.aparatos} aparatos" }}")
                // juntar: dos aparatos del mismo perfil publican su estante; cada uno conserva las listas del otro
                "juntar" -> {
                    val yo = a.perfil.value?.id ?: error("sin perfil")
                    fun lista(n: String, k: String) = org.json.JSONObject().put("n", n).put("k", k).put("m", 10)
                        .put("s", org.json.JSONArray().put(org.json.JSONObject().put("t", "Canción de $n").put("a", "Alguien")))
                    fun estante(vararg l: org.json.JSONObject) = org.json.JSONObject().put("listas", org.json.JSONArray(l.toList()))
                        .put("canciones", org.json.JSONArray()).put("discos", org.json.JSONArray()).put("artistas", org.json.JSONArray())
                    suspend fun ver(que: String, esperado: List<String>) {
                        a.cargarPerfil(yo)
                        val hay = a.perfiles.value[yo]?.estante?.listas?.map { it.nombre }
                        println("amigos: ${if (hay == esperado) "ok  " else "MAL "} $que → $hay")
                    }
                    a.publicarComo(estante(lista("Lista del móvil", "m1")), "aaaa")
                    ver("el móvil publica la suya", listOf("Lista del móvil"))
                    a.publicarComo(estante(lista("Lista del PC", "p1")), "bbbb")
                    ver("el PC publica la suya y se queda la del móvil", listOf("Lista del PC", "Lista del móvil"))
                    a.publicarComo(estante(lista("Otra del móvil", "m2")), "aaaa")
                    ver("el móvil cambia la suya: la vieja se va, la del PC se queda", listOf("Otra del móvil", "Lista del PC"))
                    a.publicarComo(estante(lista("La misma, desde el PC", "m2")), "bbbb")
                    ver("la misma lista en los dos: gana la del último", listOf("La misma, desde el PC"))
                    a.publicarComo(estante(), "aaaa")
                    ver("el móvil ya no tiene listas: se quedan las del PC", listOf("La misma, desde el PC"))
                }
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
