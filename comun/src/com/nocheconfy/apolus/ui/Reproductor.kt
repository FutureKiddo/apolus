// El reproductor: sube desde abajo como una hoja (se cierra arrastrándolo hacia abajo desde arriba o desde la portada)
// y se viste con uno de los estilos (Portada, Vinilo, Póster, Mesilla). Desde él se abren la letra, la cola y el
// selector de estilos. Aquí están también las piezas que comparten los estilos: el fondo, los mandos grandes, la
// tarjeta de abajo y el barrido de la letra palabra a palabra.
package com.nocheconfy.apolus.ui
import com.nocheconfy.apolus.plataforma.Contexto

import com.nocheconfy.apolus.plataforma.desenfoqueReal
import com.nocheconfy.apolus.plataforma.kbpsReales
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import com.nocheconfy.apolus.plataforma.pantalla
import com.nocheconfy.apolus.plataforma.Dispositivo
import com.nocheconfy.apolus.plataforma.conDel
import com.nocheconfy.apolus.plataforma.conEl
import com.nocheconfy.apolus.plataforma.LocalContexto
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nocheconfy.apolus.datos.Cancion
import com.nocheconfy.apolus.datos.Favoritas
import com.nocheconfy.apolus.datos.Portadas
import com.nocheconfy.apolus.datos.Sincronias
import com.nocheconfy.apolus.letras.Letra
import com.nocheconfy.apolus.letras.Letras
import com.nocheconfy.apolus.letras.Linea
import com.nocheconfy.apolus.letras.Palabra
import com.nocheconfy.apolus.musica.EstadoMusica
import com.nocheconfy.apolus.musica.Mando
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Lo que necesita cada estilo. [previa]: dibujado en pequeño en el selector de estilos. [asoma]: en los paneles del
 * móvil, lo que ocupa abajo el panel siguiente, que asoma (el estilo deja ese hueco libre en vez de su tarjeta de abajo).
 */
data class Sonando(
    val nav: Navegacion,
    val estado: EstadoMusica,
    val c: Cancion,
    val letra: EstadoLetra,
    val tinte: Color,
    val arrastre: Modifier = Modifier,
    val previa: Boolean = false,
    val asoma: Dp = 0.dp,
)

val ESTILOS = listOf("portada" to "Portada", "vinilo" to "Vinilo", "poster" to "Póster", "mesilla" to "Mesilla")

sealed interface EstadoLetra {
    data object Buscando : EstadoLetra
    data object Ninguna : EstadoLetra
    data class Lista(val letra: Letra) : EstadoLetra
}

@Composable
fun ReproductorPantalla(nav: Navegacion, estado: EstadoMusica) {
    val c = estado.cancion ?: return
    val ctx = LocalContexto.current
    val colorPortada by produceState<Color?>(null, c.id) { value = Portadas.color(ctx, c)?.let { Color(it) } }
    val tinte by animateColorAsState(colorPortada ?: Color(0xFF6B6B75), tween(600), label = "tinte")
    val letra by produceState<EstadoLetra>(EstadoLetra.Buscando, c.id) {
        value = EstadoLetra.Buscando
        value = Letras.de(ctx, c)?.let { EstadoLetra.Lista(it) } ?: EstadoLetra.Ninguna
    }
    // la hoja: se arrastra hacia abajo para cerrarla
    val hoja = remember { Movil(0f) }
    val alcance = rememberCoroutineScope()
    val alto = with(LocalDensity.current) { pantalla().alto.dp.toPx() }
    val soltarHoja: (Float) -> Unit = { v ->
        if (hoja.v > alto * 0.2f || v > 2200f) nav.reproductor = false
        else hoja.ir(alcance, 0f, v, spring(dampingRatio = 0.85f, stiffness = 420f))
    }
    val arrastre = if (!com.nocheconfy.apolus.datos.Op.arrastrarCerrar.v) Modifier else Modifier.draggable(
        rememberDraggableState { d -> hoja.parar(); hoja.v = (hoja.v + d).coerceAtLeast(0f) },
        Orientation.Vertical,
        onDragStopped = { v -> soltarHoja(v) },
    )
    LaunchedEffect(nav.reproductor) {
        if (nav.reproductor) { hoja.parar(); hoja.v = 0f } else nav.menu = false
    }
    // el móvil (o la tablet) de pie: con «arriba y abajo», tres paneles en bucle (portada, letra y cola, uno debajo de
    // otro); con «a los lados», como siempre, pero la portada es un carrusel (portada, letra y cola). Si no, como siempre.
    val p = pantalla()
    val movilDePie = !reproductorAncho() && p.alto > p.ancho
    val paneles = movilDePie && com.nocheconfy.apolus.datos.Op.cambioVista.v == "vertical"
    nav.paneles = paneles
    nav.movilDePie = movilDePie
    val s = Sonando(nav, estado, c, letra, tinte, if (paneles) Modifier else arrastre)

    Box(
        Modifier.fillMaxSize()
            .graphicsLayer {
                translationY = hoja.v
                shape = RoundedCornerShape(if (hoja.v > 1f) 28.dp else 0.dp)
                clip = true
            }
            .background(Color(0xFF0C0C0E))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
    ) {
        Fondo(c, tinte)
        when {
            // PC y tablet en horizontal: el escenario (pestañas, X, pantalla completa)
            reproductorAncho() -> Escenario(s)
            paneles -> AnimatedContent(
                nav.vista == Vista.Estilos,
                transitionSpec = { (fadeIn(tween(260)) + slideInVertically(tween(320)) { it / 14 }) togetherWith fadeOut(tween(160)) },
                label = "estilos",
            ) { estilos ->
                if (estilos) EstilosPantalla(s) else Paneles(s)
            }
            else -> AnimatedContent(
                // la letra y la cola son la misma pantalla (cambia solo el centro)
                targetState = if (nav.vista == Vista.Cola) Vista.Letra else nav.vista,
                transitionSpec = { (fadeIn(tween(260)) + slideInVertically(tween(320)) { it / 14 }) togetherWith fadeOut(tween(160)) },
                label = "vista",
            ) { v ->
                when (v) {
                    Vista.Reproductor -> Estilo(s, Preferencias.estilo)
                    Vista.Letra, Vista.Cola -> VistaHoja(s)
                    Vista.Estilos -> EstilosPantalla(s)
                }
            }
        }
        if (!paneles && nav.vista != Vista.Estilos && !reproductorAncho()) Asa(arrastre, Modifier.align(Alignment.TopCenter))
        if (movilDePie) MenuReproductor(s)
    }
}

@Composable
fun Estilo(s: Sonando, estilo: String) {
    when (estilo) {
        "vinilo" -> EstiloVinilo(s)
        "poster" -> EstiloPoster(s)
        "mesilla" -> EstiloMesilla(s)
        else -> EstiloPortada(s)
    }
}

/** El fondo de todo el reproductor: la portada muy desenfocada y oscurecida (gris con el color de la canción) y su aura. */
@Composable
fun Fondo(c: Cancion, colorPortada: Color) {
    val tinte = if (com.nocheconfy.apolus.datos.Op.fondoColor.v) colorPortada else Color(0xFF3A3A40)
    Box(Modifier.fillMaxSize()) {
        if (desenfoqueReal && com.nocheconfy.apolus.datos.Op.fondoColor.v) {
            Portada(c, Modifier.fillMaxSize().scale(1.6f).blur(90.dp).alpha(0.35f), lado = 96, forma = RectangleShape)
        }
        // el color de la portada: limpio y con cuerpo arriba (su tono, ni chillón ni sucio) y bajando largo hasta casi
        // negro, con su mismo tono (como la pantalla de «Sonando» de Spotify, pero con la portada desenfocada debajo)
        val tono = if (com.nocheconfy.apolus.datos.Op.fondoColor.v) tonoPagina(tinte) else lerp(tinte, Color.Black, 0.4f)
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(
                    0f to tono.copy(alpha = 0.82f),
                    0.4f to lerp(tono, Color.Black, 0.4f).copy(alpha = 0.86f),
                    0.75f to lerp(tono, Color.Black, 0.72f).copy(alpha = 0.92f),
                    1f to lerp(tono, Color.Black, 0.86f).copy(alpha = 0.96f),
                )
            )
        )
        // el aura de Apolus: la luz de la portada moviéndose despacio por encima
        if (com.nocheconfy.apolus.datos.Op.fondoColor.v) Aura(colorPortada, Modifier.fillMaxSize(), fuerza = 0.5f)
    }
}

/** La rayita de arriba de la hoja (desde ahí se arrastra para cerrar). */
@Composable
fun Asa(arrastre: Modifier, modifier: Modifier = Modifier) {
    Box(modifier.statusBarsPadding().fillMaxWidth().height(30.dp).then(arrastre), contentAlignment = Alignment.Center) {
        Box(Modifier.size(42.dp, 5.dp).clip(RoundedCornerShape(3.dp)).background(Color.White.copy(alpha = 0.38f)))
    }
}

/** La posición de la canción a cada fotograma mientras suena (para que el barrido de la letra vaya fino). */
@Composable
fun rememberPosicionFina(sonando: Boolean): State<Long> = produceState(Mando.posicion(), sonando) {
    if (!sonando) {
        while (true) { value = Mando.posicion(); delay(300) }
    } else {
        while (true) withFrameNanos { value = Mando.posicion() }
    }
}

/** Cuánto hay que mover la letra de esta canción (lo que ajustaste al sincronizarla). */
@Composable
fun desfaseDe(c: Cancion): Long {
    val m by Sincronias.datos.collectAsState()
    // sonando en otro aparato: el ajuste de allí (el PC lo calcula solo para tu versión de la canción)
    val ctl by com.nocheconfy.apolus.enlace.Enlace.controlando.collectAsState()
    if (ctl != null) com.nocheconfy.apolus.enlace.Enlace.desfaseRemoto(c)?.let { return it }
    return m[Sincronias.clave(c)] ?: 0L
}

// ---------------------------------------------------------------- piezas de los estilos

/** Un botón que se encoge un poco al pulsarlo (los mandos del reproductor). */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun Tecla(
    icono: ImageVector, nombre: String, alto: Dp, modifier: Modifier = Modifier, ancho: Dp = alto, iconoTam: Dp = alto,
    fondo: Color = Color.Transparent, forma: Shape = CircleShape, color: Color = Color.White,
    alMantener: (() -> Unit)? = null, nombreMantener: String? = null, alTocar: () -> Unit,
) {
    val toque = remember { MutableInteractionSource() }
    val pulsada by toque.collectIsPressedAsState()
    val escala by animateFloatAsState(if (pulsada) 0.84f else 1f, spring(dampingRatio = 0.5f, stiffness = 900f), label = "tecla")
    Box(
        modifier.size(ancho, alto).graphicsLayer { scaleX = escala; scaleY = escala }.clip(forma).background(fondo)
            .then(
                if (alMantener == null) Modifier.clickable(interactionSource = toque, indication = null, onClick = alTocar)
                else Modifier.combinedClickable(interactionSource = toque, indication = null, onLongClickLabel = nombreMantener,
                    onLongClick = alMantener, onClick = alTocar)
            ),
        contentAlignment = Alignment.Center,
    ) {
        AnimatedContent(icono, transitionSpec = { (scaleIn(initialScale = 0.6f) + fadeIn()) togetherWith (scaleOut(targetScale = 0.6f) + fadeOut()) }, label = "icono") { i ->
            Icon(i, nombre, Modifier.size(iconoTam), tint = color)
        }
    }
}

/** Aleatorio, atrás, play/pausa, adelante y bucle, grandes y sin fondo (como en Mochy). */
@Composable
fun MandosGrandes(estado: EstadoMusica, modifier: Modifier = Modifier, tam: Dp = 66.dp) {
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
        TeclaAleatorio(estado, tam * 0.62f)
        Tecla(Ic.Retroceder, "Anterior", tam * 0.82f) { Mando.anterior() }
        Tecla(if (estado.sonando) Ic.PausaR else Ic.PlayR, if (estado.sonando) "Pausa" else "Seguir", tam) { Mando.alternar() }
        Tecla(Ic.Avanzar, "Siguiente", tam * 0.82f) { Mando.siguiente() }
        TeclaRepetir(estado, tam * 0.62f)
    }
}

/**
 * Un modo que se enciende y se apaga (aleatorio, bucle): blanco con un punto debajo si está puesto, apagado si no.
 * [nombre] dice lo que hace al tocarlo, para el lector de pantalla.
 */
@Composable
fun TeclaModo(
    icono: ImageVector, nombre: String, activo: Boolean, alto: Dp, modifier: Modifier = Modifier, ancho: Dp = alto,
    fondo: Color = Color.Transparent, forma: Shape = CircleShape, alTocar: () -> Unit,
) {
    val tinta by animateColorAsState(if (activo) Color.White else Color.White.copy(alpha = 0.5f), tween(160), label = "modo")
    Box(modifier.size(ancho, alto), contentAlignment = Alignment.Center) {
        Tecla(icono, nombre, alto, ancho = ancho, iconoTam = (alto * 0.5f).coerceIn(18.dp, 24.dp), fondo = fondo, forma = forma, color = tinta, alTocar = alTocar)
        AnimatedVisibility(activo, Modifier.align(Alignment.BottomCenter).padding(bottom = (alto * 0.1f).coerceAtMost(6.dp)),
            enter = fadeIn(tween(140)) + scaleIn(tween(240, easing = Salida), initialScale = 0.3f), exit = fadeOut(tween(120)) + scaleOut(tween(160), targetScale = 0.3f)) {
            Box(Modifier.size(4.dp).clip(CircleShape).background(Color.White))
        }
    }
}

@Composable
fun TeclaAleatorio(estado: EstadoMusica, alto: Dp, modifier: Modifier = Modifier, ancho: Dp = alto, fondo: Color = Color.Transparent, forma: Shape = CircleShape) =
    TeclaModo(Ic.Aleatorio, if (estado.aleatorio) "Quitar el aleatorio" else "Poner en aleatorio", estado.aleatorio, alto, modifier, ancho, fondo, forma) {
        Mando.aleatorio()
    }

/** El bucle: apagado → toda la lista → solo esta canción (y vuelta a empezar). */
@Composable
fun TeclaRepetir(estado: EstadoMusica, alto: Dp, modifier: Modifier = Modifier, ancho: Dp = alto, fondo: Color = Color.Transparent, forma: Shape = CircleShape) =
    TeclaModo(
        if (estado.repetir == com.nocheconfy.apolus.musica.Repetir.UNA) Ic.RepetirUna else Ic.Repetir,
        when (estado.repetir) {
            com.nocheconfy.apolus.musica.Repetir.NO -> "Repetir la lista"
            com.nocheconfy.apolus.musica.Repetir.UNA -> "Quitar el bucle"
            else -> "Repetir solo esta canción"
        },
        estado.repetir != com.nocheconfy.apolus.musica.Repetir.NO, alto, modifier, ancho, fondo, forma,
    ) { Mando.repetir() }

/** Los mandos en columna dentro de cuadritos (Vinilo y Póster). */
@Composable
fun MandosColumna(s: Sonando, modifier: Modifier = Modifier, ancho: Dp = 66.dp, alto: Dp = 50.dp) {
    val fondo = Color.White.copy(alpha = 0.1f)
    val forma = RoundedCornerShape(18.dp)
    Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        BotonCorazon(s.c, Modifier, alto, ancho, forma, fondo)
        // aleatorio y bucle, la mitad de anchos, en una fila (para que la columna no crezca tanto)
        Row(Modifier.width(ancho), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            val medio = (ancho - 6.dp) / 2
            TeclaAleatorio(s.estado, alto * 0.8f, ancho = medio, fondo = fondo, forma = RoundedCornerShape(14.dp))
            TeclaRepetir(s.estado, alto * 0.8f, ancho = medio, fondo = fondo, forma = RoundedCornerShape(14.dp))
        }
        Tecla(Ic.Retroceder, "Anterior", alto, ancho = ancho, iconoTam = 24.dp, fondo = fondo, forma = forma) { Mando.anterior() }
        Tecla(if (s.estado.sonando) Ic.PausaR else Ic.PlayR, "Pausa", alto, ancho = ancho, iconoTam = 24.dp, fondo = fondo, forma = forma) { Mando.alternar() }
        Tecla(Ic.Avanzar, "Siguiente", alto, ancho = ancho, iconoTam = 24.dp, fondo = fondo, forma = forma) { Mando.siguiente() }
    }
}

/**
 * El corazón: tocándolo, a tus favoritas (rosa). En las de internet dice además si está guardada en el aparato: verde
 * (lo que antes decía la marca verde de arriba, que ocupaba un botón entero). Manteniéndolo pulsado se guarda, o se
 * quita si ya lo estaba; mientras se baja, un anillo alrededor que se va llenando.
 */
@Composable
fun BotonCorazon(c: Cancion, modifier: Modifier = Modifier, alto: Dp = 44.dp, ancho: Dp = alto, forma: Shape = CircleShape,
                 fondo: Color = Color.White.copy(alpha = 0.16f)) {
    val favs by Favoritas.datos.collectAsState()
    val si = c.id in favs
    val ctx = LocalContexto.current
    val alcance = rememberCoroutineScope()
    val vibrar = androidx.compose.ui.platform.LocalHapticFeedback.current
    val progreso by com.nocheconfy.apolus.datos.Descargas.progreso.collectAsState()
    val guardadas by com.nocheconfy.apolus.datos.EnRed.guardadas.collectAsState()
    val deRed = c.red != null && com.nocheconfy.apolus.red.Red.disponible
    val guardada = if (deRed) guardadas.firstOrNull { it.id == c.id } else null
    val bajando = if (deRed) progreso[c.id] else null
    var quitar by remember { androidx.compose.runtime.mutableStateOf(false) }
    val color by animateColorAsState(
        when { guardada != null -> A.VerdeVivo; si -> A.Rosa; else -> Color.White }, tween(220), label = "corazon",
    )
    val enEl = Dispositivo.conEl
    val nombre = (if (si) "Quitar de favoritas" else "Añadir a favoritas") + if (guardada != null) " (guardada en $enEl)" else ""
    Box(modifier.size(ancho, alto), contentAlignment = Alignment.Center) {
        Tecla(
            if (si) Ic.Corazon else Ic.CorazonLinea, nombre, alto, ancho = ancho, iconoTam = 21.dp, fondo = fondo, forma = forma, color = color,
            alMantener = if (!deRed) null else ({
                vibrar.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                when {
                    guardada != null -> quitar = true
                    bajando != null -> Avisos.decir("Ya se está guardando en $enEl")
                    else -> {
                        com.nocheconfy.apolus.datos.Descargas.guardar(ctx, c)
                        Avisos.decir("Guardando «${c.titulo}» en $enEl…")
                    }
                }
            }),
            nombreMantener = if (guardada != null) "Quitar ${Dispositivo.conDel}" else "Guardar en $enEl",
        ) {
            Favoritas.alternar(c.id)
            // las primeras veces, se cuenta que manteniéndolo se guarda (ya no hay botón de guardar arriba)
            val pista = com.nocheconfy.apolus.datos.Op.pistaCorazon
            if (!si && deRed && guardada == null && bajando == null && pista.v < 3f) {
                pista.poner(pista.v + 1f)
                Avisos.decir("A tus favoritas. Mantén pulsado el corazón para guardarla en $enEl")
            }
        }
        if (bajando != null) {
            androidx.compose.foundation.Canvas(Modifier.size(minOf(ancho, alto) - 4.dp)) {
                val grosor = 2.4.dp.toPx()
                val lado = androidx.compose.ui.geometry.Size(size.width - grosor, size.height - grosor)
                val o = androidx.compose.ui.geometry.Offset(grosor / 2, grosor / 2)
                drawArc(Color.White.copy(alpha = 0.16f), 0f, 360f, false, o, lado, style = androidx.compose.ui.graphics.drawscope.Stroke(grosor))
                drawArc(A.VerdeVivo, -90f, 360f * bajando.coerceAtLeast(0.04f), false, o, lado,
                    style = androidx.compose.ui.graphics.drawscope.Stroke(grosor, cap = androidx.compose.ui.graphics.StrokeCap.Round))
            }
        }
    }
    if (quitar && guardada != null) {
        Confirmar(
            "¿Quitarla ${Dispositivo.conDel}?",
            "«${c.titulo}» deja de ocupar espacio y sale de tu Biblioteca. La puedes seguir escuchando por internet.",
            "Quitar", { quitar = false },
        ) {
            quitar = false
            alcance.launch { com.nocheconfy.apolus.datos.Descargas.borrar(ctx, guardada) }
        }
    }
}

/**
 * «Sonando desde» y de dónde: si el nombre no cabe, se desliza poco a poco para leerlo entero (con los bordes
 * difuminados), en vez de cortarse con «…».
 */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun SonandoDesde(desde: String, modifier: Modifier = Modifier, tam: Int = 14, centrado: Boolean = true) {
    Column(modifier, horizontalAlignment = if (centrado) Alignment.CenterHorizontally else Alignment.Start) {
        val en = sonandoEn()
        Text(en ?: "Sonando desde", style = cuerpo(12, if (en != null) A.Verde else A.Suave, if (en != null) FontWeight.SemiBold else FontWeight.Normal),
            maxLines = 1, overflow = TextOverflow.Ellipsis)
        TextoQueDesliza(desde.ifBlank { "Tu música" }, cuerpo(tam, A.Texto, FontWeight.SemiBold), centrado = centrado)
    }
}

/** Un texto de una línea: entero si cabe; si no, deslizándose de lado a lado con los bordes difuminados. */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun TextoQueDesliza(texto: String, estilo: androidx.compose.ui.text.TextStyle, modifier: Modifier = Modifier,
                    centrado: Boolean = false, margen: Dp = 14.dp) {
    BoxWithConstraints(modifier, contentAlignment = if (centrado) Alignment.Center else Alignment.CenterStart) {
        val medidor = androidx.compose.ui.text.rememberTextMeasurer()
        val ancho = remember(texto, estilo) { medidor.measure(texto, estilo, maxLines = 1, softWrap = false).size.width }
        if (ancho <= constraints.maxWidth) {
            Text(texto, style = estilo, maxLines = 1, softWrap = false)
        } else {
            Text(
                texto, style = estilo, maxLines = 1, softWrap = false,
                // el margen de los lados va dentro de lo que se desliza: quieto, el texto empieza donde ya no se difumina
                // (alineado a la izquierda, el hueco del difuminado sale por fuera, para que empiece a ras del resto)
                modifier = (if (centrado) Modifier.fillMaxWidth() else Modifier.salirPorLaIzquierda(margen)).fundidoLados(margen).basicMarquee(
                    iterations = Int.MAX_VALUE, initialDelayMillis = 1400, repeatDelayMillis = 2200, velocity = 30.dp,
                    spacing = androidx.compose.foundation.MarqueeSpacing(margen * 2),
                ).padding(horizontal = margen),
            )
        }
    }
}

/** Ocupa [m] más a la izquierda de su sitio (sin mover lo de al lado): para que un difuminado quede por fuera. */
private fun Modifier.salirPorLaIzquierda(m: Dp) = this.layout { medible, limites ->
    val extra = m.roundToPx()
    val ancho = limites.maxWidth
    val p = medible.measure(limites.copy(minWidth = ancho + extra, maxWidth = ancho + extra))
    layout(ancho, p.height) { p.place(-extra, 0) }
}

/** Difumina los dos lados (lo que entra y sale al deslizarse un texto). */
fun Modifier.fundidoLados(ancho: Dp = 16.dp) = this
    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
    .drawWithContent {
        drawContent()
        val f = (ancho.toPx() / size.width).coerceIn(0f, 0.3f)
        drawRect(
            Brush.horizontalGradient(0f to Color.Transparent, f to Color.Black, 1f - f to Color.Black, 1f to Color.Transparent),
            blendMode = BlendMode.DstIn,
        )
    }

/** El formato del archivo en un recuadro con borde (MP3 · 128 kbps). */
@Composable
fun ChipFormato(c: Cancion, modifier: Modifier = Modifier) {
    if (!com.nocheconfy.apolus.datos.Op.insignia.v) return
    val ctx = LocalContexto.current
    val kbps by produceState(c.kbps, c.id, c.kbps) {
        // las de internet ya traen su calidad (al empezar a sonar); las del móvil se miden
        value = if (c.red != null) c.kbps else kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { kbpsReales(ctx, c) }
    }
    Box(
        modifier.border(1.dp, Color.White.copy(alpha = 0.55f), RoundedCornerShape(7.dp)).padding(horizontal = 6.dp, vertical = 2.dp)
    ) { Text(c.formato + if (kbps > 0 && com.nocheconfy.apolus.datos.Op.kbps.v) " · $kbps kbps" else "", style = cuerpo(11, Color.White.copy(alpha = 0.85f), FontWeight.Medium), maxLines = 1) }
}

/**
 * Título y, debajo, el artista con el formato al lado. El título tiene la línea entera (antes el formato le quitaba
 * sitio y se cortaba enseguida) y, si aun así no cabe, se desliza.
 */
@Composable
fun TituloYArtista(c: Cancion, modifier: Modifier = Modifier, tam: Int = 26) {
    Column(modifier) {
        TextoQueDesliza(c.titulo, titulo(tam))
        Row(verticalAlignment = Alignment.CenterVertically) {
            // cada artista lleva a su página (cerrando el reproductor)
            val nav = LocalNav.current
            TextoArtistas(c.artista, cuerpo(tam - 9, A.Suave), Modifier.weight(1f, fill = false),
                antes = { nav?.reproductor = false; PantallaCompleta.si = false })
            Spacer(Modifier.width(8.dp))
            ChipFormato(c)
            EtiquetaIaReproductor(c, Modifier.padding(start = 6.dp))
        }
    }
}

/**
 * La tarjeta de abajo: la línea de la letra que suena, palabra a palabra (al tocarla se abre la letra entera); si no
 * hay letra con tiempos, la siguiente canción.
 */
@Composable
fun TarjetaAbajo(s: Sonando, pos: Long, modifier: Modifier = Modifier) {
    val l = (s.letra as? EstadoLetra.Lista)?.letra?.takeIf { it.sincronizada }
    val desfase = desfaseDe(s.c)
    Row(
        modifier.fillMaxWidth().height(64.dp).vidrio(RoundedCornerShape(22.dp))
            .clickable { s.nav.vista = if (s.letra is EstadoLetra.Lista) Vista.Letra else Vista.Cola }.padding(horizontal = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (l != null) {
            LineaViva(l, pos - desfase, Modifier.weight(1f), tam = 17)
        } else {
            SiguienteCancion(s, Modifier.weight(1f))
        }
    }
}

@Composable
fun SiguienteCancion(s: Sonando, modifier: Modifier = Modifier) {
    val sig = s.estado.siguientes.firstOrNull()?.second
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        if (sig != null) {
            Portada(sig, Modifier.size(40.dp), lado = 96, forma = esquinas(10))
            Column(Modifier.padding(start = 12.dp)) {
                Text("Siguiente canción", style = cuerpo(12, A.Tenue))
                Text("${sig.titulo} - ${sig.artista}", style = cuerpo(15, A.Texto, FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        } else {
            Text(if (s.letra is EstadoLetra.Buscando) "Buscando la letra…" else "Después de esta, nada más", style = cuerpo(14, A.Suave))
        }
    }
}

/** La línea de la letra que suena ahora (con su barrido). */
@Composable
fun LineaViva(l: Letra, pos: Long, modifier: Modifier = Modifier, tam: Int = 17, maxLineas: Int = 1) {
    val i = l.indice(pos)
    val linea = l.lineas.getOrNull(i)
    val texto = when {
        linea == null || linea.pausa -> AnnotatedString("• • •")
        else -> barrido(linea, l.lineas.getOrNull(i + 1)?.t, pos, brillo = false)
    }
    Text(texto, style = titulo(tam), maxLines = maxLineas, overflow = TextOverflow.Ellipsis, modifier = modifier)
}

/**
 * Una línea con su barrido: lo cantado en blanco, lo que falta en gris, y la palabra que suena encendiéndose letra a
 * letra con un brillo (como en Mochy). Sin tiempos por palabra, se reparte al ritmo de canto.
 */
fun barrido(
    linea: Linea, siguiente: Long?, pos: Long, palabras: List<Palabra>? = linea.palabras, texto: String = linea.texto,
    brillo: Boolean = true, apagado: Color = Color.White.copy(alpha = 0.4f), encendido: Color = Color.White,
    modo: String = "letra", mayus: Boolean = false, vivos: List<Color>? = null,
): AnnotatedString {
    val fin = siguiente ?: (linea.t + 5000)
    val ps = (palabras ?: estimar(texto, linea.t, fin)).let { p -> if (mayus) p.map { Palabra(it.t, it.texto.uppercase()) } else p }
    val total = ps.sumOf { it.texto.length + 1 }.coerceAtLeast(1)
    var hechas = 0
    return buildAnnotatedString {
        ps.forEachIndexed { k, w ->
            val ini = w.t
            val hasta = ps.getOrNull(k + 1)?.t?.let { minOf(it, ini + 6000) } ?: minOf(fin, ini + 450 + w.texto.length * 70L)
            // «karaoke por palabras»: la palabra entera se enciende al llegar; «sin efecto»: toda la línea encendida
            val p = when (modo) {
                "nada" -> 1f
                "karaoke" -> if (pos >= ini) 1f else 0f
                else -> ((pos - ini).toFloat() / (hasta - ini).coerceAtLeast(1)).coerceIn(0f, 1f)
            }
            val n = w.texto.length.coerceAtLeast(1)
            val sonando = p > 0f && p < 1f && brillo && com.nocheconfy.apolus.datos.Op.resplandor.v
            w.texto.forEachIndexed { j, ch ->
                val f = if (modo == "karaoke" || modo == "nada") p else (p * n - j).coerceIn(0f, 1f)
                // «colores vivos»: cada letra, del color que le toca a lo largo de la línea
                val luz = vivos?.let { v ->
                    val x = (hechas + j).toFloat() / total * (v.size - 1)
                    val a = x.toInt().coerceIn(0, v.size - 1)
                    lerp(v[a], v[(a + 1).coerceAtMost(v.size - 1)], x - a)
                } ?: encendido
                withStyle(
                    SpanStyle(
                        color = lerp(apagado, luz, f),
                        shadow = if (sonando && f > 0f) Shadow(luz.copy(alpha = 0.6f * f), blurRadius = 24f) else null,
                    )
                ) { append(ch) }
            }
            hechas += w.texto.length + 1
            if (k < ps.lastIndex) append(' ')
        }
    }
}

private fun estimar(texto: String, t0: Long, fin: Long): List<Palabra> {
    val trozos = texto.split(' ').filter { it.isNotBlank() }
    val letras = trozos.sumOf { it.length + 1 }.coerceAtLeast(1)
    val canto = (letras * 75L).coerceIn(600L, (fin - t0 - 150).coerceAtLeast(600L))
    var t = t0
    return trozos.map { w -> Palabra(t, w).also { t += canto * (w.length + 1) / letras } }
}

/** Difumina arriba y abajo lo que se sale (las listas de letra y la cola). */
fun Modifier.bordesSuaves(arriba: Float = 0.06f, abajo: Float = 0.86f) = this
    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
    .drawWithContent {
        drawContent()
        drawRect(
            Brush.verticalGradient(0f to Color.Transparent, arriba to Color.Black, abajo to Color.Black, 1f to Color.Transparent),
            blendMode = BlendMode.DstIn,
        )
    }

// ---------------------------------------------------------------- estilo Portada

/**
 * Una fila con botones a los lados y el centro centrado en todo el ancho (no en el hueco que queda), aunque a un lado
 * haya más botones que al otro. Si un texto largo no cabe centrado, se corre lo justo hacia el lado libre en vez de cortarse.
 * Con [simetrico], el centro nunca se corre: tiene a cada lado el sitio del lado más ancho, y un texto largo se desliza
 * dentro de ese hueco, siempre en mitad de la pantalla (la cabecera del reproductor).
 */
@Composable
internal fun FilaCentrada(
    modifier: Modifier = Modifier,
    hueco: Dp = 10.dp,
    simetrico: Boolean = false,
    izquierda: @Composable RowScope.() -> Unit,
    derecha: @Composable RowScope.() -> Unit,
    centro: @Composable () -> Unit,
) {
    Layout(
        content = {
            Row(verticalAlignment = Alignment.CenterVertically, content = izquierda)
            Row(verticalAlignment = Alignment.CenterVertically, content = derecha)
            Box(contentAlignment = Alignment.Center) { centro() }
        },
        modifier = modifier,
    ) { medibles, limites ->
        val suelto = limites.copy(minWidth = 0, minHeight = 0)
        val izq = medibles[0].measure(suelto)
        val der = medibles[1].measure(suelto)
        val ancho = limites.maxWidth
        val h = hueco.roundToPx()
        // todo el hueco entre los botones; luego, centrado en el ancho si cabe, y si no, corrido lo justo
        // (simétrico: el mismo margen a los dos lados, el del lado más ancho, así que siempre cabe centrado)
        val lado = maxOf(izq.width, der.width)
        val desde = (if (simetrico) lado else izq.width) + h
        val hasta = ancho - (if (simetrico) lado else der.width) - h
        val cen = medibles[2].measure(suelto.copy(maxWidth = (hasta - desde).coerceAtLeast(0)))
        val x = ((ancho - cen.width) / 2).coerceIn(desde, (hasta - cen.width).coerceAtLeast(desde))
        val alto = maxOf(izq.height, der.height, cen.height)
        layout(ancho, alto) {
            izq.placeRelative(0, (alto - izq.height) / 2)
            der.placeRelative(ancho - der.width, (alto - der.height) / 2)
            cen.placeRelative(x, (alto - cen.height) / 2)
        }
    }
}

/**
 * Portada: la carátula como una tarjeta (cuadrada, con esquinas redondeadas, márgenes y un halo de su color debajo),
 * centrada en el espacio que queda; se encoge un poco al pausar y vuelve con un rebote al sonar, y tocándola salen sus
 * opciones. Arriba, de dónde suena (en el móvil, con la X a un lado y los aparatos y «⋯» al otro); debajo, el título,
 * la barra, los mandos y la línea de la letra. Con «a los lados», la carátula es un carrusel con la letra y la cola.
 */
@Composable
private fun EstiloPortada(s: Sonando) {
    val pos by rememberPosicionFina(s.estado.sonando)
    val escala by animateFloatAsState(if (s.estado.sonando) 1f else 0.86f, spring(dampingRatio = 0.62f, stiffness = 260f), label = "portada")
    val config = pantalla()
    if (config.ancho >= 700 && config.ancho > config.alto) {
        // en horizontal (tablet): la portada a la izquierda y todo lo demás a la derecha
        Row(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(top = 30.dp, bottom = 18.dp, start = 40.dp, end = 40.dp),
            verticalAlignment = Alignment.CenterVertically) {
            BoxWithConstraints(Modifier.weight(0.46f).fillMaxHeight().then(s.arrastre), contentAlignment = Alignment.Center) {
                val lado = minOf(maxWidth, maxHeight)
                val forma = esquinas(26)
                Portada(s.c, Modifier.size(lado).graphicsLayer { scaleX = escala; scaleY = escala }
                    .shadow(34.dp, forma, ambientColor = s.tinte, spotColor = s.tinte), lado = 720, forma = forma)
            }
            Spacer(Modifier.width(48.dp))
            Column(Modifier.weight(0.54f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SonandoDesde(s.estado.desde, Modifier.weight(1f).padding(end = 12.dp), tam = 15, centrado = false)
                    BotonAparatos()
                    Spacer(Modifier.width(8.dp))
                    BotonIcono(Ic.Cola, "Cola", tam = 40.dp, iconoTam = 18.dp, fondo = Color.White.copy(alpha = 0.1f)) { s.nav.vista = Vista.Cola }
                }
                Spacer(Modifier.height(28.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TituloYArtista(s.c, Modifier.weight(1f), tam = 34)
                    Spacer(Modifier.width(10.dp))
                    BotonCorazon(s.c)
                    Spacer(Modifier.width(8.dp))
                    BotonIcono(Ic.Letra, "Letra", fondo = Color.White.copy(alpha = 0.16f)) { s.nav.vista = Vista.Letra }
                }
                Spacer(Modifier.height(18.dp))
                BarraCancion(pos, s.estado.duracion)
                Spacer(Modifier.height(6.dp))
                MandosGrandes(s.estado, tam = 64.dp)
                Spacer(Modifier.height(18.dp))
                TarjetaAbajo(s, pos)
            }
        }
        return
    }
    val paneles = s.asoma > 0.dp
    // «a los lados»: el recuadro de la portada es un carrusel (portada, letra y cola)
    val lados = s.nav.movilDePie && !s.nav.paneles && !s.previa
    val carrusel = rememberCarrusel()
    Column(Modifier.fillMaxSize().statusBarsPadding().then(if (paneles) Modifier else Modifier.navigationBarsPadding())) {
        Spacer(Modifier.height(30.dp))
        CabeceraReproductor(s, Modifier.fillMaxWidth().then(s.arrastre).padding(horizontal = 18.dp))
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().zona("rep-portada").then(s.arrastre), contentAlignment = Alignment.Center) {
            if (lados) CarruselPortada(s, carrusel, escala, maxWidth, maxHeight)
            else PortadaConOpciones(s, minOf(maxWidth - 56.dp, maxHeight - 24.dp).coerceAtLeast(120.dp), escala)
        }
        Column(Modifier.padding(horizontal = 28.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TituloYArtista(s.c, Modifier.weight(1f))
                Spacer(Modifier.width(10.dp))
                BotonCorazon(s.c)
                // en el móvil de pie, la letra está en el carrusel o en el panel de abajo
                if (!s.nav.movilDePie) {
                    Spacer(Modifier.width(8.dp))
                    BotonIcono(Ic.Letra, "Letra", fondo = Color.White.copy(alpha = 0.16f)) { s.nav.vista = Vista.Letra }
                }
            }
            Spacer(Modifier.height(16.dp))
            BarraCancion(pos, s.estado.duracion)
            Spacer(Modifier.height(4.dp))
            MandosGrandes(s.estado, tam = 62.dp)
            when {
                paneles -> Spacer(Modifier.height(s.asoma + 18.dp))
                lados -> {
                    Spacer(Modifier.height(16.dp))
                    TarjetaCarrusel(s, carrusel, pos)
                    Spacer(Modifier.height(12.dp))
                }
                else -> {
                    Spacer(Modifier.height(16.dp))
                    TarjetaAbajo(s, pos)
                    Spacer(Modifier.height(12.dp))
                }
            }
        }
    }
}

/**
 * Arriba del reproductor de pie: en el móvil, la X para cerrarlo a un lado y los aparatos y «⋯» al otro (guardar, ir
 * al artista, el estilo… están en el menú); si no, los aparatos a un lado y «⋯» al otro. «Sonando desde» queda justo
 * en mitad de la pantalla (aunque a la derecha haya dos botones y a la izquierda uno), y si no cabe se desliza ahí.
 */
@Composable
internal fun CabeceraReproductor(s: Sonando, modifier: Modifier = Modifier) {
    FilaCentrada(
        modifier,
        simetrico = true,
        izquierda = { if (s.nav.movilDePie) BotonCerrar(s) else BotonAparatos() },
        derecha = {
            if (s.nav.movilDePie) {
                BotonAparatos()
                Spacer(Modifier.width(8.dp))
            }
            BotonIcono(Ic.Mas, "Más opciones", Modifier.zona("rep-menu"), tam = 40.dp, iconoTam = 18.dp, fondo = Color.White.copy(alpha = 0.1f)) { s.nav.menu = true }
        },
    ) {
        SonandoDesde(s.estado.desde)
    }
}

/** La X que cierra el reproductor (en los paneles de arriba abajo, deslizar hacia abajo ya no lo cierra: pasa de panel). */
@Composable
internal fun BotonCerrar(s: Sonando, modifier: Modifier = Modifier, fondo: Color = Color.White.copy(alpha = 0.1f)) {
    BotonIcono(Ic.Cerrar, "Cerrar el reproductor", modifier, tam = 40.dp, iconoTam = 18.dp, fondo = fondo) {
        if (s.previa) return@BotonIcono
        s.nav.menu = false
        s.nav.reproductor = false
    }
}

