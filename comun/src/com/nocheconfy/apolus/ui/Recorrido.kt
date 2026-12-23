// El recorrido por Apolus: la pantalla se oscurece menos en un hueco, que va de una cosa a otra (Oráculo, tus mezclas,
// la barra, Buscar, la Biblioteca, «Tú», los Ajustes y el reproductor) con una tarjeta que cuenta para qué sirve. Cada
// cosa se apunta con Modifier.zona("…") (solo mientras hay recorrido); si una no está en pantalla (en el PC, sin nada
// sonando…), ese paso se salta. Se ve al acabar la bienvenida y, cuando quieras, desde Ajustes › Acerca de Apolus.
//
// La tarjeta se desliza con el dedo (a la izquierda, el siguiente; a la derecha, el anterior): sigue al dedo, se va por
// su lado y el paso nuevo entra por el otro. Al principio enseña que se puede (un dedo que se desliza y la tarjeta que se
// asoma); en el PC, también con las flechas del teclado. Al llegar a cada cosa sale una onda desde el hueco.
package com.nocheconfy.apolus.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.scaleIn
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.composed
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.key
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.nocheconfy.apolus.datos.Op
import com.nocheconfy.apolus.musica.EstadoMusica
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.exp
import kotlin.math.roundToInt
import kotlin.math.sin

object Recorrido {
    /** El paso que se ve (-1: no hay recorrido). */
    var paso by mutableIntStateOf(-1)
        internal set
    val activo: Boolean get() = paso >= 0

    /** Dónde está cada cosa: lo último que se colocó con esa clave (si sigue en pantalla, [LayoutCoordinates.isAttached]). */
    internal val zonas = HashMap<String, LayoutCoordinates>()

    /** Para traer cada cosa a la vista si está más abajo (en una lista que se desplaza). */
    @OptIn(ExperimentalFoundationApi::class)
    internal val traer = HashMap<String, BringIntoViewRequester>()

    fun empezar() {
        zonas.clear()
        paso = 0
    }

    fun terminar() {
        paso = -1
        zonas.clear()
        traer.clear()
    }

    /** El sitio de [clave] en la pantalla, o null si ahora no está. */
    internal fun donde(clave: String): Rect? {
        val c = zonas[clave] ?: return null
        if (!c.isAttached) return null
        val r = runCatching { c.boundsInRoot() }.getOrNull() ?: return null
        return r.takeIf { it.width > 1f && it.height > 1f }
    }
}

/** Apunta dónde está esto para el recorrido (solo mientras hay uno: si no, no hace nada). */
@OptIn(ExperimentalFoundationApi::class)
fun Modifier.zona(clave: String): Modifier =
    if (!Recorrido.activo) this else composed {
        val traer = remember { BringIntoViewRequester() }
        DisposableEffect(clave, traer) {
            Recorrido.traer[clave] = traer
            onDispose { if (Recorrido.traer[clave] === traer) Recorrido.traer.remove(clave) }
        }
        this.bringIntoViewRequester(traer).onGloballyPositioned { Recorrido.zonas[clave] = it }
    }

/**
 * Un paso: lo que se ilumina ([zonas]: la primera que esté; ninguna: la tarjeta sola), qué es y para qué sirve, y lo
 * que hay que abrir antes. [siFalta]: si no está lo que se ilumina, el paso se salta.
 */
private class PasoRecorrido(
    val zonas: List<String>, val titulo: String, val texto: String, val siFalta: Boolean = true,
    val icono: ImageVector = Ic.Info,
    val preparar: (Navegacion) -> Unit = {},
)

private fun pasos(sonando: Boolean): List<PasoRecorrido> = buildList {
    add(PasoRecorrido(listOf("oraculo"), "Oráculo", (if (com.nocheconfy.apolus.datos.Oraculo.conDeFuera) "Toca Girar y suena tu música al azar, mezclada con más de lo que te gusta." else "Toca Girar y suena toda tu música al azar.") + " «Tu ${com.nocheconfy.apolus.datos.Odisea.anio()}» es tu año en Apolus: en diciembre, tu Odisea.",
        icono = Ic.Dado) {
        it.reproductor = false
        it.ir(Seccion.Inicio)
    })
    // cada paso abre lo suyo (también al ir hacia atrás)
    val inicio: (Navegacion) -> Unit = { it.reproductor = false; it.ir(Seccion.Inicio) }
    add(PasoRecorrido(listOf("mezclas"), "Tus mezclas",
        "Listas nuevas hechas con lo que escuchas y con los géneros que te gustan. Se renuevan solas cada pocos días.", icono = Ic.Chispa, preparar = inicio))
    if (sonando) add(PasoRecorrido(listOf("mini"), "Lo que suena",
        "Tócalo, o desliza hacia arriba, para abrir el reproductor con la letra y la cola.", icono = Ic.Nota, preparar = inicio))
    add(PasoRecorrido(listOf("nav-Buscar"), "Buscar",
        "Tu música y la de internet: canciones, artistas y álbumes. Si pegas el enlace de una lista de Spotify o YouTube Music, la traes entera.",
        icono = Ic.Lupa) {
        it.ir(Seccion.Buscar)
    })
    add(PasoRecorrido(listOf("nav-Biblioteca"), "Tu biblioteca",
        "Tus listas, tus álbumes, los artistas que te gustan y tus canciones. Arriba eliges qué ver.", icono = Ic.Biblioteca) {
        it.ir(Seccion.Biblioteca)
    })
    add(PasoRecorrido(listOf("traer"), "Traer tus listas",
        "Con el «+» traes tus listas de Spotify o YouTube Music por su enlace, y las de Amazon Music con capturas de pantalla.", icono = Ic.Importar) {
        it.ir(Seccion.Biblioteca)
    })
    add(PasoRecorrido(listOf("nav-Tú"), "Tú",
        "Tu perfil y tus amigos: ves lo que escuchan ahora y ellos lo tuyo, si quieres. Con tu cuenta, el mismo perfil en todos tus aparatos.", icono = Ic.Persona) {
        it.ir(Seccion.Tu)
    })
    add(PasoRecorrido(listOf("ajustes", "nav-Ajustes"), "Ajustes",
        "El sonido (ecualizador, mezclar una canción con la siguiente), el aspecto (acento, icono, temas de temporada) y tus aparatos.", icono = Ic.Ajustes) {
        it.ir(Seccion.Tu)
    })
    if (sonando) {
        val lados = Op.cambioVista.v == "lados"
        add(PasoRecorrido(listOf("rep-portada"), "El reproductor",
            if (lados) "Desliza la portada a los lados para pasar a la letra y a la cola. La letra va al ritmo, palabra a palabra."
            else "Desliza hacia arriba para ver la letra y la cola. La letra va al ritmo, palabra a palabra.", icono = Ic.Disco) {
            it.vista = Vista.Reproductor
            it.reproductor = true
        })
        add(PasoRecorrido(listOf("rep-menu"), "Más opciones",
            "Guardar la canción, ir al artista o al disco, el temporizador para dormir, el estilo del reproductor…", icono = Ic.Mas) {
            it.vista = Vista.Reproductor
            it.reproductor = true
        })
    }
    add(PasoRecorrido(emptyList(), "Ya lo tienes", "Puedes volver a ver este recorrido cuando quieras en Ajustes › Acerca de Apolus.", siFalta = false,
        icono = Ic.Visto) {
        it.reproductor = false
        it.ir(Seccion.Inicio)
    })
}

/** El recorrido, por encima de todo (también del reproductor). */
@Composable
fun CapaRecorrido(nav: Navegacion, estado: EstadoMusica) {
    if (!Recorrido.activo) return
    val lista = remember { pasos(estado.cancion != null) }
    val i = Recorrido.paso.coerceAtMost(lista.lastIndex)
    val paso = lista[i]
    val alcance = rememberCoroutineScope()
    // dónde está lo de este paso (siguiéndolo si se mueve) y el hueco que se ve (que va hacia ahí)
    var objetivo by remember { mutableStateOf<Rect?>(null) }
    var listo by remember { mutableStateOf(false) }
    var hueco by remember { mutableStateOf<Rect?>(null) }
    var latido by remember { mutableFloatStateOf(0f) }
    // la pantalla se oscurece al empezar (no de golpe); la onda que sale del hueco al llegar a cada cosa
    val oscuro = remember { Animatable(0f) }
    val onda = remember { Animatable(1f) }
    // la tarjeta: cuánto se ha llevado con el dedo (px) y si ya se ha deslizado alguna vez (para dejar de enseñarlo)
    val arrastre = remember { Animatable(0f) }
    var deslizado by remember { mutableStateOf(false) }
    var yendo by remember { mutableStateOf(false) }
    // hacia dónde fue el último cambio (1: adelante), para que el paso nuevo entre por el lado que toca
    var sentido by remember { mutableIntStateOf(1) }
    val foco = remember { FocusRequester() }
    val toque = LocalHapticFeedback.current
    val densidadPx = LocalDensity.current.density

    LaunchedEffect(Unit) {
        runCatching { foco.requestFocus() }
        oscuro.animateTo(1f, tween(420))
    }

    LaunchedEffect(i) {
        listo = false
        // fuera del reproductor, cerrado (al ir hacia atrás desde él)
        if (paso.zonas.none { it.startsWith("rep-") }) nav.reproductor = false
        paso.preparar(nav)
        // lo que se acaba de abrir tarda un poco en colocarse (la transición de pantalla)
        delay(if (i == 0) 250 else 120)
        // si está más abajo (o debajo de la barra), se trae a la vista con sitio debajo para la tarjeta
        paso.zonas.firstNotNullOfOrNull { z -> Recorrido.traer[z]?.let { z to it } }?.let { (z, t) ->
            val c = Recorrido.zonas[z]
            if (c != null && c.isAttached) {
                val tam = c.size
                runCatching { t.bringIntoView(Rect(0f, -densidadPx * 40f, tam.width.toFloat(), tam.height + densidadPx * 300f)) }
                delay(200)
            }
        }
        var r: Rect? = null
        val hasta = System.currentTimeMillis() + 1500
        while (paso.zonas.isNotEmpty() && System.currentTimeMillis() < hasta) {
            r = paso.zonas.firstNotNullOfOrNull { Recorrido.donde(it) }
            if (r != null) {
                delay(260) // que acabe de llegar a su sitio
                r = paso.zonas.firstNotNullOfOrNull { Recorrido.donde(it) } ?: r
                break
            }
            delay(60)
        }
        if (r == null && paso.zonas.isNotEmpty() && paso.siFalta) {
            // no está (en el PC, con otro estilo de reproductor…): al siguiente (o al anterior, si se iba hacia atrás)
            val otro = i + sentido
            if (otro in lista.indices) Recorrido.paso = otro else if (otro < 0) Recorrido.paso = i + 1 else Recorrido.terminar()
            return@LaunchedEffect
        }
        objetivo = r
        if (hueco == null || r == null) hueco = r
        listo = true
        launch { onda.snapTo(0f); onda.animateTo(1f, tween(1100, easing = LinearOutSlowInEasing)) }
        var antes = 0L
        while (true) {
            withFrameNanos { t ->
                val dt = if (antes == 0L) 0.016f else ((t - antes) / 1e9f).coerceAtMost(0.05f)
                antes = t
                latido = (latido + dt) % 1000f
                val o = paso.zonas.firstNotNullOfOrNull { Recorrido.donde(it) } ?: objetivo
                objetivo = o
                val h = hueco
                hueco = if (o == null || h == null) o else {
                    val f = 1f - exp(-dt * 11f)
                    Rect(h.left + (o.left - h.left) * f, h.top + (o.top - h.top) * f, h.right + (o.right - h.right) * f, h.bottom + (o.bottom - h.bottom) * f)
                }
            }
        }
    }

    val densidad = LocalDensity.current
    BoxWithConstraints(
        Modifier.fillMaxSize()
            .focusRequester(foco).focusable()
            .onPreviewKeyEvent { e ->
                if (e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                when (e.key) {
                    Key.DirectionRight, Key.Enter, Key.Spacebar -> { sentido = 1; Recorrido.paso.let { if (it < lista.lastIndex) Recorrido.paso = it + 1 else cerrarRecorrido(nav) }; true }
                    Key.DirectionLeft -> { if (i > 0) { sentido = -1; Recorrido.paso = i - 1 }; true }
                    Key.Escape -> { cerrarRecorrido(nav); true }
                    else -> false
                }
            }
            // nada de lo de debajo se toca mientras tanto
            .pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent().changes.forEach { it.consume() } } },
    ) {
        val ancho = constraints.maxWidth.toFloat()
        val alto = constraints.maxHeight.toFloat()
        val margen = with(densidad) { 8.dp.toPx() }
        val h = hueco?.let { Rect(it.left - margen, it.top - margen, it.right + margen, it.bottom + margen) }
        val acento = A.Acento
        val ultimo = i == lista.lastIndex

        /** Al paso [destino]: la tarjeta se va por su lado y la nueva entra por el otro. */
        fun ir(destino: Int) {
            if (yendo) return
            if (destino > lista.lastIndex) { cerrarRecorrido(nav); return }
            if (destino < 0) {
                alcance.launch { arrastre.animateTo(0f, spring(dampingRatio = 0.6f, stiffness = 500f)) }
                return
            }
            yendo = true
            val adelante = destino > i
            sentido = if (adelante) 1 else -1
            toque.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            alcance.launch {
                arrastre.animateTo(if (adelante) -ancho * 0.7f else ancho * 0.7f, tween(170, easing = FastOutLinearInEasing))
                Recorrido.paso = destino
                arrastre.snapTo(if (adelante) ancho * 0.45f else -ancho * 0.45f)
                yendo = false
                arrastre.animateTo(0f, spring(dampingRatio = 0.72f, stiffness = 340f))
            }
        }

        Canvas(Modifier.fillMaxSize().graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }) {
            drawRect(Color.Black.copy(alpha = 0.78f * oscuro.value))
            if (h != null) {
                val radio = CornerRadius(minOf(22.dp.toPx(), h.height / 2f))
                drawRoundRect(Color.Black, h.topLeft, h.size, radio, blendMode = BlendMode.Clear)
                // un anillo que late alrededor
                val l = 0.5f + 0.5f * sin(latido * 4f)
                val crece = 3.dp.toPx() * l
                drawRoundRect(acento.copy(alpha = 0.35f + 0.45f * (1f - l)), Offset(h.left - crece, h.top - crece),
                    Size(h.width + crece * 2, h.height + crece * 2), CornerRadius(radio.x + crece), style = Stroke(2.dp.toPx()))
                // la onda al llegar: un aro que sale y se apaga
                val o = onda.value
                if (o < 1f) {
                    val sale = 26.dp.toPx() * o
                    drawRoundRect(acento.copy(alpha = 0.55f * (1f - o) * (1f - o)), Offset(h.left - sale, h.top - sale),
                        Size(h.width + sale * 2, h.height + sale * 2), CornerRadius(radio.x + sale), style = Stroke(3.dp.toPx() * (1f - o) + 1f))
                }
            }
        }

        // la tarjeta: debajo de lo iluminado si está arriba, encima si está abajo; sin nada, en medio
        var altoTarjeta by remember { mutableFloatStateOf(0f) }
        val estrecha = maxWidth < 600.dp
        val anchoTarjeta = if (estrecha) ancho - with(densidad) { 32.dp.toPx() } else with(densidad) { 420.dp.toPx() }
        val hueco16 = with(densidad) { 18.dp.toPx() }
        val debajo = h != null && h.center.y < alto * 0.55f
        val (x, y) = if (h == null) {
            (ancho - anchoTarjeta) / 2f to (alto - altoTarjeta) / 2f
        } else {
            val cx = if (estrecha) (ancho - anchoTarjeta) / 2f else (h.center.x - anchoTarjeta / 2f).coerceIn(hueco16, ancho - anchoTarjeta - hueco16)
            val cy = if (debajo) (h.bottom + hueco16).coerceAtMost(alto - altoTarjeta - hueco16)
            else (h.top - hueco16 - altoTarjeta).coerceAtLeast(hueco16)
            cx to cy
        }
        // de un sitio a otro, deslizándose (no a saltos)
        val xa by animateFloatAsState(x, spring(dampingRatio = 0.8f, stiffness = 260f), label = "x")
        val ya by animateFloatAsState(y, spring(dampingRatio = 0.8f, stiffness = 260f), label = "y")
        // la flecha que apunta a lo iluminado (desde el borde de la tarjeta), si está a su lado
        val flecha = h?.let { (it.center.x - xa).coerceIn(with(densidad) { 34.dp.toPx() }, anchoTarjeta - with(densidad) { 34.dp.toPx() }) }
        val apuntaArriba = debajo

        // enseñar que se desliza: la tarjeta se asoma a la izquierda y vuelve, cada poco (hasta que lo hagas)
        LaunchedEffect(listo, deslizado) {
            // (en las capturas, quieta)
            if (!listo || deslizado || ultimo || i > 1 || System.getProperty("apolus.prueba") == "1") return@LaunchedEffect
            delay(900)
            while (!deslizado) {
                if (!yendo) {
                    arrastre.animateTo(-ancho * 0.09f, tween(380, easing = FastOutSlowInEasing))
                    arrastre.animateTo(0f, spring(dampingRatio = 0.45f, stiffness = 260f))
                }
                delay(3200)
            }
        }

        AnimatedVisibility(listo, enter = fadeIn(tween(220)) + scaleIn(tween(260), initialScale = 0.94f), exit = fadeOut(tween(120))) {
            val fondo = Color(0xFF161618)
            Column(
                Modifier.offset { IntOffset(xa.roundToInt(), ya.roundToInt()) }
                    .width(with(densidad) { anchoTarjeta.toDp() })
                    .onSizeChanged { altoTarjeta = it.height.toFloat() }
                    .graphicsLayer {
                        translationX = arrastre.value
                        rotationZ = arrastre.value / ancho * 7f
                        alpha = 1f - (kotlin.math.abs(arrastre.value) / ancho * 1.1f).coerceIn(0f, 0.85f)
                    }
                    .pointerInput(i) {
                        detectHorizontalDragGestures(
                            onDragEnd = {
                                val umbral = ancho * 0.2f
                                when {
                                    arrastre.value < -umbral -> { deslizado = true; ir(i + 1) }
                                    arrastre.value > umbral -> { deslizado = true; ir(i - 1) }
                                    else -> alcance.launch { arrastre.animateTo(0f, spring(dampingRatio = 0.55f, stiffness = 420f)) }
                                }
                            },
                            onDragCancel = { alcance.launch { arrastre.animateTo(0f, spring()) } },
                        ) { cambio, d ->
                            cambio.consume()
                            if (yendo) return@detectHorizontalDragGestures
                            // en los extremos cuesta (no hay más por ese lado)
                            val tope = (d > 0 && i == 0) || (d < 0 && ultimo)
                            alcance.launch { arrastre.snapTo(arrastre.value + d * if (tope) 0.3f else 1f) }
                        }
                    }
                    .drawBehind {
                        val r = 28.dp.toPx()
                        drawRoundRect(fondo, cornerRadius = CornerRadius(r))
                        drawRoundRect(acento.copy(alpha = 0.28f), cornerRadius = CornerRadius(r), style = Stroke(1.dp.toPx()))
                        if (flecha != null) {
                            val w = 11.dp.toPx()
                            val alto = 9.dp.toPx()
                            val pico = Path().apply {
                                if (apuntaArriba) { moveTo(flecha - w, 0.5f); lineTo(flecha, -alto); lineTo(flecha + w, 0.5f) }
                                else { moveTo(flecha - w, size.height - 0.5f); lineTo(flecha, size.height + alto); lineTo(flecha + w, size.height - 0.5f) }
                                close()
                            }
                            drawPath(pico, fondo)
                        }
                    }
                    .padding(20.dp),
            ) {
                key(i) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (ultimo) Box(Modifier.size(54.dp), contentAlignment = Alignment.Center) {
                            Anillo(Modifier.fillMaxSize(), acento)
                            Icon(Ic.Visto, null, Modifier.size(20.dp), tint = acento)
                        } else Box(
                            Modifier.entrada(8.dp).size(44.dp).clip(RoundedCornerShape(15.dp)).background(acento.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center,
                        ) { Icon(paso.icono, null, Modifier.size(22.dp), tint = acento) }
                        Column(Modifier.weight(1f).padding(start = 14.dp)) {
                            Text(paso.titulo, style = titulo(23), modifier = Modifier.entrada(10.dp))
                            Text(if (ultimo) "Recorrido terminado" else "Paso ${i + 1} de ${lista.size}", style = cuerpo(13, A.Suave, FontWeight.Medium))
                        }
                        if (!ultimo) Text(
                            "Saltar", style = cuerpo(14, A.Suave, FontWeight.SemiBold),
                            modifier = Modifier.clip(RoundedCornerShape(20.dp)).clickable { cerrarRecorrido(nav) }.padding(horizontal = 10.dp, vertical = 8.dp),
                        )
                    }
                    Text(paso.texto, style = cuerpo(15, A.Texto), modifier = Modifier.padding(top = 12.dp).entrada(12.dp))
                }
                Row(Modifier.padding(top = 18.dp).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    PuntosRecorrido(lista.size, i, acento, Modifier.weight(1f))
                    if (i > 0 && !ultimo) {
                        BotonIcono(Ic.Atras, "Atrás", tam = 44.dp, iconoTam = 20.dp) { ir(i - 1) }
                        Spacer(Modifier.width(10.dp))
                    }
                    BotonPastilla(if (ultimo) "Terminar" else if (i == 0) "Empezar" else "Siguiente") {
                        if (ultimo) cerrarRecorrido(nav) else ir(i + 1)
                    }
                }
            }
        }

        // debajo de la tarjeta (o encima, si no cabe): un dedo que se desliza, mientras no lo hayas hecho tú
        AnimatedVisibility(listo && !deslizado && i <= 1, enter = fadeIn(tween(400, delayMillis = 500)), exit = fadeOut(tween(200))) {
            val altoAviso = with(densidad) { 40.dp.toPx() }
            val ay = if (debajo || h == null) (ya + altoTarjeta + with(densidad) { 14.dp.toPx() }).coerceAtMost(alto - altoAviso)
            else (ya - altoAviso - with(densidad) { 14.dp.toPx() }).coerceAtLeast(0f)
            Row(
                Modifier.offset { IntOffset(0, ay.roundToInt()) }.fillMaxWidth().height(40.dp),
                horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
            ) {
                DedoDeslizando(Modifier.size(width = 74.dp, height = 30.dp), acento)
                Text("Desliza para pasar", style = cuerpo(14, Color.White.copy(alpha = 0.85f), FontWeight.SemiBold),
                    modifier = Modifier.padding(start = 10.dp))
            }
        }
    }
}

/** Los puntos de abajo: uno por paso; el de ahora, largo y del color del acento (se estira al llegar). */
@Composable
private fun PuntosRecorrido(total: Int, actual: Int, acento: Color, modifier: Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        for (n in 0 until total) {
            val largo by animateFloatAsState(if (n == actual) 1f else 0f, spring(dampingRatio = 0.7f, stiffness = 420f), label = "punto")
            Box(
                Modifier.padding(end = 5.dp).height(6.dp).width((6 + 14 * largo).dp).clip(RoundedCornerShape(3.dp))
                    .background(if (n <= actual) acento.copy(alpha = 0.45f + 0.55f * largo) else Color.White.copy(alpha = 0.2f)),
            )
        }
    }
}

/** Un dedo (un círculo) que va de derecha a izquierda dejando su rastro, una y otra vez. */
@Composable
private fun DedoDeslizando(modifier: Modifier, color: Color) {
    val t = rememberInfiniteTransition(label = "dedo")
    val f by t.animateFloat(0f, 1f, infiniteRepeatable(tween(1600, easing = LinearEasing)), label = "f")
    Canvas(modifier) {
        val r = size.height * 0.28f
        // 0–0.15 aparece, 0.15–0.7 se desliza, 0.7–1 se va
        val mueve = ((f - 0.15f) / 0.55f).coerceIn(0f, 1f)
        val suave = mueve * mueve * (3f - 2f * mueve)
        val desde = size.width - r - 2f
        val hasta = r + 2f
        val cx = desde + (hasta - desde) * suave
        val alfa = when {
            f < 0.15f -> f / 0.15f
            f > 0.75f -> (1f - (f - 0.75f) / 0.25f).coerceAtLeast(0f)
            else -> 1f
        }
        // el rastro
        val pasos = 10
        for (k in 1..pasos) {
            val atras = cx + (desde - cx) * (k / pasos.toFloat()) * 0.9f
            drawCircle(color.copy(alpha = 0.22f * alfa * (1f - k / pasos.toFloat())), r * (1f - k * 0.05f), Offset(atras, center.y))
        }
        drawCircle(Color.White.copy(alpha = 0.92f * alfa), r, Offset(cx, center.y))
        drawCircle(color.copy(alpha = alfa), r, Offset(cx, center.y), style = Stroke(2.dp.toPx()))
    }
}

/** Fuera del recorrido: todo como estaba (en Inicio, sin el reproductor abierto encima). */
fun cerrarRecorrido(nav: Navegacion) {
    Recorrido.terminar()
    nav.reproductor = false
    nav.ir(Seccion.Inicio)
}

/** En Ajustes › Acerca de: volver a verlo. */
@Composable
fun FilaRecorrido(nav: Navegacion) {
    Tarjeta {
        FilaIr(Ic.Info, A.Celeste, "Recorrido por Apolus", "Qué hay en cada sitio y para qué sirve") {
            nav.ir(Seccion.Inicio)
            Recorrido.empezar()
        }
    }
}
