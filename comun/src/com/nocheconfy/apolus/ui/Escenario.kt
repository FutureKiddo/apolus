// El reproductor en una pantalla ancha (el PC, la tablet en horizontal): «el escenario».
//   · arriba: de dónde suena, las pestañas Carátula · Letra · Cola, más opciones (⋯), pantalla completa y la X;
//   · en medio: la carátula en grande (con la línea de la letra que suena), o la letra con la carátula al lado, o la cola;
//   · abajo: el tiempo a lo ancho y los mandos.
// En pantalla completa (F11 en el PC) los mandos se esconden solos si no mueves el ratón ni tocas la pantalla.
// En el móvil (y la tablet de pie) sigue el reproductor de siempre (Reproductor.kt, LetraVista.kt).
package com.nocheconfy.apolus.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nocheconfy.apolus.datos.Biblioteca
import com.nocheconfy.apolus.datos.Op
import com.nocheconfy.apolus.datos.Sincronias
import com.nocheconfy.apolus.letras.Letra
import com.nocheconfy.apolus.musica.Mando
import com.nocheconfy.apolus.musica.Temporizador
import com.nocheconfy.apolus.plataforma.Atras
import com.nocheconfy.apolus.plataforma.MantenerEncendida
import com.nocheconfy.apolus.plataforma.SinBarras
import com.nocheconfy.apolus.plataforma.pantalla
import kotlinx.coroutines.delay
import kotlin.math.abs

/**
 * El reproductor a pantalla completa de verdad: en el PC, la ventana tapa todo el monitor (sin su barra ni la de
 * Windows: Main.kt lo mira); en la tablet, sin las barras de Android. Se sale con la X, con Esc o con F11.
 */
object PantallaCompleta {
    var si by mutableStateOf(false)
}

/** Si el reproductor va con el diseño ancho (el escenario): PC con la ventana ancha, tablet en horizontal. */
@Composable
fun reproductorAncho(): Boolean {
    val p = pantalla()
    return p.ancho >= 900 && p.ancho > p.alto
}

private val FondoBoton = Color.White.copy(alpha = 0.09f)

/** Para las capturas del PC: abrir el escenario con el menú «⋯» (y el temporizador) ya abiertos. */
object EscenarioAlAbrir {
    var menu = false
    var temporizador = false
}

@Composable
fun Escenario(s: Sonando) {
    val c = s.c
    val nav = s.nav
    val vista = if (nav.vista == Vista.Estilos) Vista.Reproductor else nav.vista
    val enLetra = vista == Vista.Letra
    val pos = rememberPosicionFina(s.estado.sonando)
    val l = (s.letra as? EstadoLetra.Lista)?.letra
    val suena = s.estado.sonando
    val paleta by rememberPaleta(c, s.tinte)
    val completa = PantallaCompleta.si
    var menu by remember { mutableStateOf(EscenarioAlAbrir.menu) }
    var sincronizando by remember { mutableStateOf(false) }
    val panel = nav.personalizar && enLetra

    // cerrar el reproductor (o que deje de caber el escenario) es salir de la pantalla completa
    DisposableEffect(Unit) { onDispose { PantallaCompleta.si = false } }
    // Esc / atrás: primero lo que esté abierto encima (el último que se pone manda)
    Atras(completa) { PantallaCompleta.si = false }
    Atras(sincronizando) { sincronizando = false }
    Atras(panel) { nav.personalizar = false }
    Atras(menu) { menu = false }
    LaunchedEffect(enLetra) { if (!enLetra) { nav.personalizar = false; sincronizando = false } }
    SinBarras(completa)
    MantenerEncendida(completa || (enLetra && Op.pantallaEncendida.v))

    // los mandos se esconden solos: en pantalla completa a los 3 s sin mover el ratón; en la letra, como en el móvil
    var movido by remember { mutableLongStateOf(0L) }
    var oculto by remember { mutableStateOf(false) }
    val puedeOcultar = !menu && !panel && !sincronizando &&
        (completa || (enLetra && suena && Op.inmersivo.v && l?.sincronizada == true))
    LaunchedEffect(movido, puedeOcultar) {
        oculto = false
        if (puedeOcultar) { delay(if (completa) 3000 else 5000); oculto = true }
    }
    val ocultoAhora by rememberUpdatedState(oculto)
    // con los mandos escondidos, el primer toque solo los enseña (no salta a la línea que tocas)
    val escondidoAlTocar = remember { booleanArrayOf(false) }
    val vigilar = Modifier.pointerInput(Unit) {
        awaitPointerEventScope {
            var ultimo = 0L
            while (true) {
                val ev = awaitPointerEvent(PointerEventPass.Initial)
                if (ev.changes.any { it.pressed && !it.previousPressed }) escondidoAlTocar[0] = ocultoAhora
                // el ratón se mueve sin parar: basta con avisar cada poco
                val ahora = System.nanoTime()
                if (ocultoAhora || ahora - ultimo > 250_000_000L) { ultimo = ahora; movido = ahora }
            }
        }
    }
    val ancho = pantalla().ancho

    Box(Modifier.fillMaxSize().then(vigilar)) {
        if (enLetra) FondoVisor(paleta, suena)
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            // las barras guardan su sitio al esconderse (así no se mueve nada de lo de en medio)
            Box(Modifier.fillMaxWidth().height(if (Tactil.si) 80.dp else 76.dp), contentAlignment = Alignment.Center) {
                androidx.compose.animation.AnimatedVisibility(!oculto, enter = fadeIn(tween(220)), exit = fadeOut(tween(600))) {
                    BarraArriba(s, vista, completa, menu) { menu = !menu }
                }
            }
            Box(Modifier.weight(1f).fillMaxWidth()) {
                // en la tablet a pantalla completa: deslizar a los lados cambia de canción y dos toques la paran o siguen
                GestosCompleta(completa && Tactil.si, s) {
                    AnimatedContent(
                        vista == Vista.Reproductor,
                        transitionSpec = { fadeIn(tween(280)) togetherWith fadeOut(tween(180)) },
                        label = "escenario",
                    ) { caratula ->
                        if (caratula) Caratula(s, pos)
                        else Hoja(s, pos, enLetra, l, sincronizando, escondidoAlTocar, paleta) { sincronizando = it }
                    }
                }
            }
            Box(Modifier.fillMaxWidth().height(if (Tactil.si) 140.dp else 128.dp)) {
                androidx.compose.animation.AnimatedVisibility(!oculto, enter = fadeIn(tween(220)), exit = fadeOut(tween(600))) {
                    BarraAbajo(s, pos, enLetra, l, sincronizando) { sincronizando = !sincronizando }
                }
            }
        }
        if (enLetra) BordeLuz(paleta, suena)

        // el menú de más opciones (se cierra tocando fuera)
        if (menu) Box(Modifier.fillMaxSize().clickable(remember { MutableInteractionSource() }, null) { menu = false })
        AnimatedVisibility(
            menu, Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(top = if (Tactil.si) 74.dp else 70.dp, end = 26.dp),
            enter = fadeIn(tween(140)) + scaleIn(tween(240, easing = Salida), initialScale = 0.92f, transformOrigin = TransformOrigin(1f, 0f)),
            exit = fadeOut(tween(120)) + scaleOut(tween(160), targetScale = 0.96f, transformOrigin = TransformOrigin(1f, 0f)),
        ) {
            MenuEscenario(s, l, alCerrar = { menu = false }, alSincronizar = { sincronizando = true })
        }

        // «Personalizar la letra», a la izquierda (la letra se sigue viendo a la derecha)
        AnimatedVisibility(
            panel, Modifier.align(Alignment.CenterStart),
            enter = fadeIn(tween(200)) + slideInHorizontally(tween(320)) { -it / 4 },
            exit = fadeOut(tween(180)) + slideOutHorizontally(tween(260)) { -it / 4 },
        ) {
            PanelPersonalizar(
                Modifier.statusBarsPadding().navigationBarsPadding().padding(16.dp).width((ancho * 0.42f).coerceAtMost(540f).dp).fillMaxHeight(),
                paleta = paleta, suena = suena, cancion = c,
            ) { nav.personalizar = false }
        }
    }
}

// ---------------------------------------------------------------- arriba

@Composable
private fun BarraArriba(s: Sonando, vista: Vista, completa: Boolean, menuAbierto: Boolean, alMenu: () -> Unit) {
    FilaCentrada(
        Modifier.fillMaxWidth().then(s.arrastre).padding(horizontal = 28.dp, vertical = 8.dp),
        izquierda = {
            SonandoDesde(s.estado.desde, Modifier.widthIn(max = 300.dp), tam = 15, centrado = false)
        },
        derecha = {
            BotonArriba(Ic.Mas, "Más opciones", activo = menuAbierto, alTocar = alMenu)
            Spacer(Modifier.width(8.dp))
            BotonArriba(if (completa) Ic.Reducir else Ic.Ampliar, if (completa) "Salir de la pantalla completa" else "Pantalla completa") {
                PantallaCompleta.si = !completa
            }
            Spacer(Modifier.width(8.dp))
            BotonArriba(Ic.Cerrar, "Cerrar el reproductor") { PantallaCompleta.si = false; s.nav.reproductor = false }
        },
    ) {
        Pestanas(vista) { s.nav.vista = it }
    }
}

/** Un botón redondo de arriba: gris translúcido, más claro con el ratón encima; [activo], blanco. */
@Composable
private fun BotonArriba(icono: ImageVector, nombre: String, activo: Boolean = false, alTocar: () -> Unit) {
    val encima = remember { MutableInteractionSource() }
    val hover by encima.collectIsHoveredAsState()
    val fondo by animateColorAsState(
        when { activo -> Color.White; hover -> Color.White.copy(alpha = 0.2f); else -> FondoBoton }, tween(160), label = "fondo",
    )
    val tinta by animateColorAsState(if (activo) Color.Black else A.Texto, tween(160), label = "tinta")
    val lado = if (Tactil.si) 46.dp else 40.dp
    Box(
        Modifier.size(lado).pulsable(hundir = 0.9f, crecer = 1.06f, toque = encima, alTocar = alTocar).clip(CircleShape).background(fondo),
        contentAlignment = Alignment.Center,
    ) { Icon(icono, nombre, Modifier.size(if (Tactil.si) 20.dp else 18.dp), tint = tinta) }
}

/** Carátula · Letra · Cola: una pastilla blanca que se desliza a la elegida. */
@Composable
private fun Pestanas(vista: Vista, alElegir: (Vista) -> Unit) {
    val opciones = listOf(Vista.Reproductor to "Carátula", Vista.Letra to "Letra", Vista.Cola to "Cola")
    val i = opciones.indexOfFirst { it.first == vista }.coerceAtLeast(0)
    val ancho = if (Tactil.si) 116.dp else 104.dp
    val alto = if (Tactil.si) 42.dp else 36.dp
    val x by animateDpAsState(ancho * i, spring(dampingRatio = 0.78f, stiffness = 520f), label = "pestana")
    Box(Modifier.clip(CircleShape).background(FondoBoton).padding(4.dp)) {
        Box(Modifier.offset(x = x).size(ancho, alto).clip(CircleShape).background(Color.White))
        Row {
            opciones.forEachIndexed { k, (v, nombre) ->
                val elegida = k == i
                val tinta by animateColorAsState(if (elegida) Color.Black else A.Texto, tween(200), label = "tinta")
                Box(
                    Modifier.size(ancho, alto).clip(CircleShape).clickable(remember { MutableInteractionSource() }, null) { alElegir(v) },
                    contentAlignment = Alignment.Center,
                ) { Text(nombre, style = cuerpo(14, tinta, if (elegida) FontWeight.Bold else FontWeight.Medium)) }
            }
        }
    }
}

// ---------------------------------------------------------------- en medio

/** La carátula en grande y, a su lado, el título y la línea de la letra que suena (o la siguiente canción). */
@Composable
private fun Caratula(s: Sonando, pos: State<Long>) {
    val c = s.c
    val escala by animateFloatAsState(if (s.estado.sonando) 1f else 0.9f, spring(dampingRatio = 0.62f, stiffness = 260f), label = "caratula")
    val l = (s.letra as? EstadoLetra.Lista)?.letra?.takeIf { it.sincronizada }
    val desfase = desfaseDe(c)
    BoxWithConstraints(Modifier.fillMaxSize().padding(horizontal = 64.dp, vertical = 10.dp), contentAlignment = Alignment.Center) {
        val lado = minOf(maxHeight, maxWidth * 0.46f)
        val forma = esquinas(24)
        // el título crece con la carátula (en un monitor grande, todo más grande)
        val grande = (lado.value / 11.5f).coerceIn(34f, 64f)
        val hueco = if (maxWidth > 1300.dp) 72.dp else 52.dp
        // el texto va siempre del mismo ancho y la línea de la letra tiene su sitio guardado (3 renglones): así nada se
        // mueve cuando la línea que suena es más larga o más corta (antes todo el bloque se recentraba con cada línea)
        val ancho = (maxWidth - lado - hueco).coerceIn(0.dp, 660.dp)
        val tamLinea = (grande * 0.56f).toInt().coerceIn(22, 36)
        val altoLinea = with(androidx.compose.ui.platform.LocalDensity.current) { (tamLinea * 1.1f * 3).sp.toDp() } + 8.dp
        Row(verticalAlignment = Alignment.CenterVertically) {
            Portada(
                c, Modifier.size(lado).graphicsLayer { scaleX = escala; scaleY = escala }
                    .shadow(44.dp, forma, ambientColor = s.tinte, spotColor = s.tinte),
                lado = 1000, forma = forma,
            )
            Spacer(Modifier.width(hueco))
            Column(Modifier.width(ancho)) {
                if (c.album.isNotBlank() && !c.album.equals(c.titulo, ignoreCase = true)) {
                    Text(c.album.uppercase(), style = cuerpo(13, A.Tenue, FontWeight.SemiBold).copy(letterSpacing = 1.4.sp),
                        maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(bottom = 10.dp))
                }
                Text(c.titulo, style = titulo(grande.toInt()), maxLines = 2, overflow = TextOverflow.Ellipsis)
                Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        c.artista, style = cuerpo((grande * 0.44f).toInt(), A.Suave, FontWeight.Medium), maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false).clip(RoundedCornerShape(8.dp)).clickable { irAlArtista(s) },
                    )
                    Spacer(Modifier.width(12.dp))
                    ChipFormato(c)
                }
                Spacer(Modifier.height(34.dp))
                if (l != null) {
                    // la línea que suena, grande; al tocarla, la letra entera
                    Box(Modifier.height(altoLinea)) {
                        Box(Modifier.clip(RoundedCornerShape(16.dp)).clickable { s.nav.vista = Vista.Letra }.padding(vertical = 4.dp)) {
                            LineaQueSuena(l, pos, desfase, tamLinea)
                        }
                    }
                } else {
                    Row(
                        Modifier.widthIn(max = 460.dp).height(64.dp).vidrio(RoundedCornerShape(20.dp)).clickable { s.nav.vista = Vista.Cola }
                            .padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) { SiguienteCancion(s, Modifier.weight(1f)) }
                }
            }
        }
    }
}

/** Aparte, para que solo esto se repinte a cada fotograma. */
@Composable
private fun LineaQueSuena(l: Letra, pos: State<Long>, desfase: Long, tam: Int) {
    LineaViva(l, pos.value - desfase, tam = tam, maxLineas = 3)
}

/** La letra (o la cola) con la carátula y el título a la izquierda. */
@Composable
private fun Hoja(
    s: Sonando, pos: State<Long>, enLetra: Boolean, l: Letra?, sincronizando: Boolean, escondidoAlTocar: BooleanArray,
    paleta: List<Color>, ponerSincronizando: (Boolean) -> Unit,
) {
    val c = s.c
    val solo = enLetra && Op.soloLetra.v
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val izq = (maxWidth * 0.34f).coerceIn(300.dp, 480.dp)
        val alto = maxHeight
        Row(Modifier.fillMaxSize().padding(start = 48.dp, end = 24.dp)) {
            AnimatedVisibility(!solo, enter = fadeIn(tween(260)) + expandHorizontally(tween(320)), exit = fadeOut(tween(180)) + shrinkHorizontally(tween(320))) {
                Column(Modifier.width(izq).fillMaxHeight().padding(end = 40.dp), verticalArrangement = Arrangement.Center) {
                    val lado = minOf(izq - 40.dp, alto - 96.dp).coerceAtLeast(120.dp)
                    val forma = esquinas(20)
                    Portada(c, Modifier.size(lado).shadow(30.dp, forma, ambientColor = s.tinte, spotColor = s.tinte), lado = 720, forma = forma)
                    Spacer(Modifier.height(18.dp))
                    TituloYArtista(c, Modifier.width(lado), tam = 24)
                }
            }
            Box(Modifier.weight(1f).fillMaxHeight()) {
                AnimatedContent(enLetra, transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(150)) }, label = "hoja") { letra ->
                    if (letra) {
                        Box(Modifier.fillMaxSize()) {
                            val desfase = desfaseDe(c)
                            when {
                                s.letra is EstadoLetra.Buscando -> Vacio("Buscando la letra…")
                                l == null -> Vacio("No hay letra para esta canción")
                                else -> Lineas(l, pos, desfase, sincronizando, s.tinte, paleta) { linea ->
                                    if (escondidoAlTocar[0]) return@Lineas
                                    if (sincronizando) Sincronias.poner(c, pos.value - linea.t) else Mando.saltar(linea.t + desfase)
                                }
                            }
                            if (l?.sincronizada == true) {
                                val distinta = l.duracion > 0 && c.duracion > 0 && abs(l.duracion - c.duracion) > 8000
                                Avisos(c, l, desfase, sincronizando, distinta, ponerSincronizando)
                            }
                        }
                    } else {
                        ListaCola(s)
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------- abajo

@Composable
private fun BarraAbajo(s: Sonando, pos: State<Long>, enLetra: Boolean, l: Letra?, sincronizando: Boolean, alSincronizar: () -> Unit) {
    val e = s.estado
    val c = s.c
    val tactil = Tactil.si
    CompositionLocalProvider(LocalBarraTactil provides tactil) {
        Column(Modifier.fillMaxSize().padding(horizontal = 36.dp).padding(bottom = if (tactil) 12.dp else 16.dp), verticalArrangement = Arrangement.Bottom) {
            BarraTiempo(e.duracion, pos)
            FilaCentrada(
                Modifier.fillMaxWidth().padding(top = 4.dp),
                izquierda = {
                    BotonCorazon(c, alto = 44.dp, fondo = FondoBoton)
                    BotonGuardar(c, Modifier.padding(start = 8.dp), tam = 44.dp, fondo = FondoBoton, sinMarca = true)
                    if (enLetra && l?.sincronizada == true) {
                        Spacer(Modifier.width(8.dp))
                        BotonIcono(
                            Ic.Sincronizar, "Sincronizar la letra", tam = 44.dp, fondo = if (sincronizando) Color.White else FondoBoton,
                            color = if (sincronizando) Color.Black else A.Texto, alTocar = alSincronizar,
                        )
                    }
                },
                derecha = {
                    if (!tactil) {
                        val lab by com.nocheconfy.apolus.sonido.Laboratorio.ajustes.collectAsState()
                        IconoBarra(Ic.Ecualizador, "Laboratorio de sonido", activo = lab.algo) {
                            PantallaCompleta.si = false
                            s.nav.reproductor = false
                            if (s.nav.pila.lastOrNull() != Pagina.Sonido) s.nav.abrir(Pagina.Sonido)
                        }
                    }
                    val ctl by com.nocheconfy.apolus.enlace.Enlace.controlando.collectAsState()
                    IconoBarra(Ic.Aparatos, "Escuchar en", activo = ctl != null, acento = if (ctl != null) A.Verde else null) { PanelAparatos.abierto = true }
                    // la tablet tiene sus botones de volumen
                    if (!tactil) Volumen()
                },
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(if (tactil) 20.dp else 16.dp)) {
                    TeclaAleatorio(e, 42.dp)
                    Tecla(Ic.Retroceder, "Anterior", 50.dp, iconoTam = 30.dp) { Mando.anterior() }
                    BotonPlay(e.sonando, if (tactil) 68.dp else 62.dp) { Mando.alternar() }
                    Tecla(Ic.Avanzar, "Siguiente", 50.dp, iconoTam = 30.dp) { Mando.siguiente() }
                    TeclaRepetir(e, 42.dp)
                }
            }
        }
    }
}

/** El tiempo a lo ancho: arrastrando, el de la izquierda dice adónde vas a saltar. */
@Composable
private fun BarraTiempo(duracion: Long, pos: State<Long>) {
    var arrastre by remember { mutableStateOf<Float?>(null) }
    val p = pos.value
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(tiempo(arrastre?.let { (it * duracion).toLong() } ?: p), style = cuerpo(13, if (arrastre != null) A.Texto else A.Suave),
            textAlign = TextAlign.End, modifier = Modifier.width(52.dp))
        BarraFina(if (duracion > 0) p.toFloat() / duracion else 0f, Modifier.weight(1f).padding(horizontal = 14.dp), alArrastrar = { arrastre = it }) { f ->
            if (duracion > 0) Mando.saltar((f * duracion).toLong())
        }
        Text(tiempo(duracion), style = cuerpo(13, A.Suave), modifier = Modifier.width(52.dp))
    }
}

// ---------------------------------------------------------------- el menú «⋯»

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MenuEscenario(s: Sonando, l: Letra?, alCerrar: () -> Unit, alSincronizar: () -> Unit) {
    val c = s.c
    val nav = s.nav
    val forma = RoundedCornerShape(22.dp)
    val alto = pantalla().alto
    Column(
        Modifier.width(if (Tactil.si) 350.dp else 330.dp).heightIn(max = (alto - 110).coerceAtLeast(240).dp)
            .shadow(28.dp, forma).clip(forma).background(Color(0xF71B1B1F)).border(1.dp, Color.White.copy(alpha = 0.08f), forma)
            .verticalScroll(rememberScrollState()).padding(vertical = 8.dp),
    ) {
        // ir a…
        FilaMenu(Ic.Persona, "Ir al artista", c.artistaPrincipal) { alCerrar(); irAlArtista(s) }
        val todas by Biblioteca.canciones.collectAsState()
        val album = remember(c.id, todas) {
            if (c.red != null || c.album.isBlank()) null
            else Biblioteca.albumes(todas.filter { it.albumId == c.albumId }).firstOrNull()?.takeIf { it.canciones.size > 1 }
        }
        if (album != null) FilaMenu(Ic.Disco, "Ir al álbum", album.titulo) {
            alCerrar()
            PantallaCompleta.si = false
            nav.reproductor = false
            nav.abrir(Pagina.Lista(album.artista, album.titulo, album.canciones))
        }
        SeparadorMenu()
        FilaMenu(
            if (PantallaCompleta.si) Ic.Reducir else Ic.Ampliar, "Pantalla completa", if (Tactil.si) null else "F11 · Esc para salir",
            derecha = { Interruptor(PantallaCompleta.si) { PantallaCompleta.si = it } },
        ) { PantallaCompleta.si = !PantallaCompleta.si }
        // la letra
        if (l != null) {
            FilaMenu(
                Ic.Letra, "Solo la letra", "Sin la carátula al lado",
                derecha = { Interruptor(Op.soloLetra.v) { Op.soloLetra.poner(it); if (it) nav.vista = Vista.Letra } },
            ) { Op.soloLetra.poner(!Op.soloLetra.v); if (Op.soloLetra.v) nav.vista = Vista.Letra }
            FilaMenu(Ic.Texto, "Tamaño de la letra", derecha = {
                val t = Op.tamLetra.v
                Row(verticalAlignment = Alignment.CenterVertically) {
                    BotonIcono(Ic.Menos, "Más pequeña", tam = 34.dp, iconoTam = 16.dp, fondo = FondoBoton) { Op.tamLetra.poner((t - 2f).coerceAtLeast(22f)) }
                    Text("${t.toInt()}", style = cuerpo(14, A.Texto, FontWeight.SemiBold), textAlign = TextAlign.Center, modifier = Modifier.width(34.dp))
                    BotonIcono(Ic.Anadir, "Más grande", tam = 34.dp, iconoTam = 16.dp, fondo = FondoBoton) { Op.tamLetra.poner((t + 2f).coerceAtMost(52f)) }
                }
            })
            FilaMenu(Ic.Paleta, "Personalizar la letra", "Tipo de letra, colores, fondo…") {
                alCerrar(); nav.vista = Vista.Letra; nav.personalizar = true
            }
            if (l.sincronizada) FilaMenu(Ic.Sincronizar, "Sincronizar la letra", "Si va adelantada o atrasada") {
                alCerrar(); nav.vista = Vista.Letra; alSincronizar()
            }
        }
        SeparadorMenu()
        // el temporizador
        var abierto by remember { mutableStateOf(EscenarioAlAbrir.temporizador) }
        val hasta = Temporizador.hasta
        val ahora by produceState(System.currentTimeMillis(), hasta) { while (true) { value = System.currentTimeMillis(); delay(10_000) } }
        val detalle = when {
            Temporizador.alAcabar -> "Al acabar esta canción"
            hasta != null -> "Dentro de ${((hasta - ahora + 59_999) / 60_000).coerceAtLeast(1)} min"
            else -> "Apagado"
        }
        FilaMenu(Ic.Luna, "Parar la música", detalle, activo = Temporizador.puesto, derecha = {
            Icon(if (abierto) Ic.Arriba else Ic.Abajo, null, Modifier.size(18.dp), tint = A.Suave)
        }) { abierto = !abierto }
        AnimatedVisibility(abierto, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
            FlowRow(
                Modifier.padding(start = 58.dp, end = 12.dp, bottom = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                for (m in listOf(15, 30, 45, 60)) ChipMenu(if (m == 60) "1 h" else "$m min") { Temporizador.poner(m); abierto = false }
                ChipMenu("Al acabar la canción") { Temporizador.alAcabarLaCancion(); abierto = false }
                if (Temporizador.puesto) ChipMenu("Quitar", apagar = true) { Temporizador.quitar(); abierto = false }
            }
        }
        // en la tablet, que no se apague mientras miras la letra
        if (Tactil.si) FilaMenu(
            Ic.Movil, "Pantalla siempre encendida", "Mientras miras la letra",
            derecha = { Interruptor(Op.pantallaEncendida.v) { Op.pantallaEncendida.poner(it) } },
        ) { Op.pantallaEncendida.poner(!Op.pantallaEncendida.v) }
    }
}

@Composable
internal fun FilaMenu(
    icono: ImageVector, titulo: String, detalle: String? = null, activo: Boolean = false,
    derecha: (@Composable () -> Unit)? = null, alTocar: (() -> Unit)? = null,
) {
    val encima = remember { MutableInteractionSource() }
    val hover by encima.collectIsHoveredAsState()
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 6.dp).clip(RoundedCornerShape(14.dp))
            .background(if (hover && alTocar != null) Color.White.copy(alpha = 0.06f) else Color.Transparent)
            .then(if (alTocar != null) Modifier.clickable(encima, null, onClick = alTocar) else Modifier)
            .padding(horizontal = 12.dp, vertical = if (Tactil.si) 11.dp else 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(32.dp).clip(CircleShape).background(if (activo) Color.White else FondoBoton),
            contentAlignment = Alignment.Center,
        ) { Icon(icono, null, Modifier.size(17.dp), tint = if (activo) Color.Black else A.Texto) }
        Column(Modifier.weight(1f).padding(start = 14.dp, end = 8.dp)) {
            Text(titulo, style = cuerpo(15, A.Texto, FontWeight.Medium), maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (detalle != null) Text(detalle, style = cuerpo(12, A.Suave), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        derecha?.invoke()
    }
}

@Composable
internal fun SeparadorMenu() {
    Box(Modifier.padding(horizontal = 18.dp, vertical = 6.dp).fillMaxWidth().height(1.dp).background(Color.White.copy(alpha = 0.08f)))
}

@Composable
internal fun ChipMenu(texto: String, apagar: Boolean = false, alTocar: () -> Unit) {
    Box(
        Modifier.height(34.dp).pulsable(hundir = 0.94f, alTocar = alTocar).clip(CircleShape)
            .background(if (apagar) A.Rosa.copy(alpha = 0.18f) else FondoBoton).padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center,
    ) { Text(texto, style = cuerpo(13, if (apagar) A.Rosa else A.Texto, FontWeight.Medium)) }
}

/** Cierra el reproductor y abre la página del artista que suena. */
internal fun irAlArtista(s: Sonando) {
    val nombre = s.c.artistaPrincipal
    PantallaCompleta.si = false
    s.nav.reproductor = false
    abrirArtista(s.nav, nombre, Biblioteca.canciones.value.filter { it.artistaPrincipal == nombre })
}
