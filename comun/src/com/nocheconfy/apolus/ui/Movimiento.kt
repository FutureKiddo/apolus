// Las animaciones de Apolus en un sitio, con las mismas reglas que Elysium (Emil Kowalski, «design engineering»): lo
// que entra sale disparado y frena (ease-out fuerte), dura poco, nada nace de la nada (desde 0,985 y un poco más abajo),
// lo que se pulsa encoge y vuelve con un muelle, y si el sistema pide menos movimiento solo quedan los fundidos.
// Y el «aura»: la luz del color de la portada moviéndose despacio detrás de lo que suena (la idea del degradado de malla
// de Paper Shaders, hecha con degradados radiales para que vaya igual en el móvil y en el PC), con grano fino encima
// para que el degradado no haga escalones.
package com.nocheconfy.apolus.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nocheconfy.apolus.datos.Cancion
import com.nocheconfy.apolus.datos.Portadas
import com.nocheconfy.apolus.plataforma.LocalContexto
import com.nocheconfy.apolus.plataforma.menosMovimiento
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Sale disparado y frena: para lo que entra y lo que responde a la mano (cubic-bezier(0.23, 1, 0.32, 1)). */
val Salida = CubicBezierEasing(0.23f, 1f, 0.32f, 1f)

/** Para lo que va de un sitio a otro ya en pantalla, o un color que pasa a otro. */
val Cruce = CubicBezierEasing(0.77f, 0f, 0.175f, 1f)

// ---------------------------------------------------------------- la entrada en cascada

/**
 * Una pantalla recién abierta: lo que aparece en su primer instante entra en cascada (cada cosa 35 ms detrás de la
 * anterior); lo que llega después (al bajar por la lista) ya está quieto, para que desplazarse no sea un desfile.
 */
class Escena {
    internal val inicio = System.nanoTime()
    internal var siguiente = 0
}

val LocalEscena = staticCompositionLocalOf<Escena?> { null }

/** Aparece y sube un poco al abrirse la pantalla, detrás de lo anterior. Solo decora: responde desde el primer momento. */
fun Modifier.entrada(subir: Dp = 14.dp): Modifier = composed {
    val escena = LocalEscena.current
    val menos = menosMovimiento()
    val orden = remember {
        if (escena != null && System.nanoTime() - escena.inicio < 700_000_000L) escena.siguiente++ else -1
    }
    val p = remember { Animatable(if (orden < 0) 1f else 0f) }
    if (orden >= 0) LaunchedEffect(Unit) {
        delay(minOf(orden, 10) * 35L)
        p.animateTo(1f, tween(if (menos) 220 else 560, easing = if (menos) LinearEasing else Salida))
    }
    val px = with(LocalDensity.current) { subir.toPx() }
    Modifier.graphicsLayer {
        val v = p.value
        alpha = (v * 1.8f).coerceAtMost(1f)
        if (!menos && v < 1f) {
            translationY = (1f - v) * px
            val s = 0.985f + 0.015f * v
            scaleX = s
            scaleY = s
        }
    }
}

// ---------------------------------------------------------------- lo que se toca

/**
 * Lo que se toca: encoge un poco mientras está apretado ([hundir]) y vuelve con un muelle; con el ratón encima crece
 * un pelo ([crecer]). Sin la onda de Android salvo que se pida ([onda]): en portadas y tarjetas basta el gesto.
 */
fun Modifier.pulsable(
    hundir: Float = 0.97f, crecer: Float = 1f, onda: Boolean = false, toque: MutableInteractionSource? = null, alTocar: () -> Unit,
): Modifier = composed {
    val toque = toque ?: remember { MutableInteractionSource() }
    val pulsado by toque.collectIsPressedAsState()
    val encima by toque.collectIsHoveredAsState()
    val menos = menosMovimiento()
    val meta = when {
        menos -> 1f
        pulsado -> hundir
        encima -> crecer
        else -> 1f
    }
    val s by animateFloatAsState(
        meta, if (pulsado) tween(120, easing = Salida) else spring(dampingRatio = 0.62f, stiffness = 650f), label = "pulsar",
    )
    Modifier.graphicsLayer { scaleX = s; scaleY = s }
        .hoverable(toque)
        .clickable(interactionSource = toque, indication = if (onda) LocalIndication.current else null, onClick = alTocar)
}

/** El círculo de play/pausa: el icono se transforma en el otro, se hunde al pulsarlo y crece con el ratón encima. */
@Composable
fun BotonPlay(
    sonando: Boolean, tam: Dp, modifier: Modifier = Modifier, fondo: Color = A.Acento, color: Color = A.SobreAcento,
    alTocar: () -> Unit,
) {
    Box(
        modifier.size(tam).pulsable(hundir = 0.9f, crecer = 1.06f, alTocar = alTocar).clip(CircleShape).background(fondo),
        contentAlignment = Alignment.Center,
    ) {
        AnimatedContent(
            sonando,
            transitionSpec = {
                (scaleIn(tween(240, easing = Salida), initialScale = 0.5f) + fadeIn(tween(160))) togetherWith
                    (scaleOut(tween(150), targetScale = 0.5f) + fadeOut(tween(110)))
            },
            label = "play",
        ) { s -> Icon(if (s) Ic.PausaR else Ic.PlayR, if (s) "Pausa" else "Seguir", Modifier.size(tam * 0.46f), tint = color) }
    }
}

/**
 * Cambia lo que se enseña con un relevo (la canción que suena, una línea): lo viejo sube y se apaga, lo nuevo llega
 * desde abajo. [clave] dice cuándo es «otra cosa» (por defecto, cuando cambia el valor).
 */
@Composable
fun <T> Relevo(
    valor: T, modifier: Modifier = Modifier, clave: (T) -> Any? = { it }, alineado: Alignment = Alignment.CenterStart,
    contenido: @Composable (T) -> Unit,
) {
    val menos = menosMovimiento()
    AnimatedContent(
        valor, modifier, contentAlignment = alineado, contentKey = clave, label = "relevo",
        transitionSpec = {
            if (menos) fadeIn(tween(180)) togetherWith fadeOut(tween(120))
            else (fadeIn(tween(240, 60)) + slideInVertically(tween(440, easing = Salida)) { it / 3 }) togetherWith
                (fadeOut(tween(140)) + slideOutVertically(tween(200)) { -it / 4 }) using SizeTransform(clip = false)
        },
    ) { contenido(it) }
}

/** Una imagen que pasa a otra (la portada al cambiar de canción): la nueva aparece desde 0,94 mientras la vieja se funde. */
@Composable
fun <T> Fundido(valor: T, modifier: Modifier = Modifier, clave: (T) -> Any? = { it }, contenido: @Composable (T) -> Unit) {
    val menos = menosMovimiento()
    AnimatedContent(
        valor, modifier, contentKey = clave, label = "fundido",
        transitionSpec = {
            if (menos) fadeIn(tween(220)) togetherWith fadeOut(tween(220))
            else (fadeIn(tween(260)) + scaleIn(tween(480, easing = Salida), initialScale = 0.94f)) togetherWith
                (fadeOut(tween(220)) + scaleOut(tween(260), targetScale = 1.02f))
        },
    ) { contenido(it) }
}

// ---------------------------------------------------------------- el color de lo que suena

/** El color de la portada de [c] (el de reserva mientras se calcula), pasando despacio de una canción a otra. */
@Composable
fun rememberTinte(c: Cancion?, reserva: Color = Color(0xFF3A3A40)): State<Color> {
    val ctx = LocalContexto.current
    val crudo by produceState(c?.let { Portadas.colorEnMemoria(it) }?.let { Color(it) }, c?.id) {
        value = c?.let { Portadas.color(ctx, it) }?.let { Color(it) }
        var espera = 5_000L
        while (value == null && c != null && c.portadaUrl != null && espera <= 40_000L) {
            kotlinx.coroutines.delay(espera)
            espera *= 2
            value = Portadas.color(ctx, c)?.let { Color(it) }
        }
    }
    return animateColorAsState(crudo ?: reserva, tween(800, easing = Cruce), label = "tinte")
}

/** Un color de portada hecho luz: ni tan oscuro que no se vea ni tan saturado que chille ([girar] mueve el tono). */
fun luzDe(c: Color, girar: Float = 0f): Color {
    val r = c.red
    val g = c.green
    val b = c.blue
    val max = maxOf(r, g, b)
    val d = max - minOf(r, g, b)
    var h = when {
        d == 0f -> 0f
        max == r -> 60f * (((g - b) / d) % 6f)
        max == g -> 60f * ((b - r) / d + 2f)
        else -> 60f * ((r - g) / d + 4f)
    }
    if (h < 0f) h += 360f
    val s = if (max == 0f) 0f else d / max
    return Color.hsv((h + girar + 720f) % 360f, s.coerceAtMost(0.8f), max.coerceIn(0.5f, 0.88f))
}

/** Un oscuro con el tono de la portada (para fondos de tarjeta): como el de Elysium, L baja y sin chillar. */
fun fondoDe(c: Color, cuanto: Float = 0.62f): Color = lerp(luzDe(c), Color(0xFF0B0B0D), cuanto)

// ---------------------------------------------------------------- el aura

private const val PERIODO = 36.0

/**
 * El reloj de todas las auras: uno solo para la app (así, con tres auras en pantalla, se dibuja 15 veces por segundo y
 * no 45), y quieto mientras la ventana no tiene el foco o el sistema pide menos movimiento.
 */
val LocalRelojAura = staticCompositionLocalOf<State<Float>?> { null }

@Composable
fun RelojAura(contenido: @Composable () -> Unit) {
    val t = remember { mutableFloatStateOf(0.13f) }
    val menos = menosMovimiento()
    val enfocada = LocalWindowInfo.current.isWindowFocused
    if (!menos && enfocada) LaunchedEffect(Unit) {
        // sigue desde donde se quedó (sin salto al volver el foco)
        val t0 = System.nanoTime() - (t.floatValue * PERIODO * 1e9).toLong()
        while (true) {
            t.floatValue = (((System.nanoTime() - t0) / 1e9) / PERIODO % 1.0).toFloat()
            // 15 veces por segundo: las manchas son tan suaves que un paso de 2 px no se ve, y gasta la mitad
            delay(66)
        }
    }
    CompositionLocalProvider(LocalRelojAura provides t) { contenido() }
}

/**
 * El aura: dos manchas de luz del color de la portada (la segunda con el tono girado un poco) y una sombra de color
 * abajo, moviéndose despacio en círculos que vuelven a empezar sin salto; encima, grano fino. Va con el reloj de
 * [RelojAura] y solo repinta: no recompone nada.
 */
@Composable
fun Aura(color: Color, modifier: Modifier = Modifier, fuerza: Float = 1f) {
    val tinte = animateColorAsState(color, tween(900, easing = Cruce), label = "aura")
    val t = LocalRelojAura.current ?: remember { mutableFloatStateOf(0.13f) }
    Spacer(
        modifier.drawWithCache {
            val w = size.width
            val h = size.height
            val r = (w + h) / 2f
            onDrawBehind {
                val f = t.value * 2f * PI.toFloat()
                val luz = luzDe(tinte.value)
                val otra = luzDe(tinte.value, 32f)
                val a = Offset(w * (0.26f + 0.14f * sin(f)), h * (0.2f + 0.12f * cos(f)))
                val b = Offset(w * (0.78f + 0.1f * cos(2f * f + 1f)), h * (0.55f + 0.16f * sin(2f * f + 1f)))
                val c = Offset(w * (0.45f + 0.22f * sin(3f * f + 2f)), h * (1.02f + 0.05f * cos(f)))
                drawRect(manchaDe(luz, 0.5f * fuerza, a, r * 0.78f))
                drawRect(manchaDe(otra, 0.32f * fuerza, b, r * 0.6f))
                drawRect(manchaDe(lerp(luz, Color.Black, 0.35f), 0.3f * fuerza, c, r * 0.55f))
                drawRect(grano, alpha = 0.045f)
            }
        }
    )
}

/** Una mancha de luz que se apaga suave hacia fuera (no en cono). */
private fun manchaDe(c: Color, alfa: Float, centro: Offset, radio: Float): Brush = Brush.radialGradient(
    0f to c.copy(alpha = alfa), 0.3f to c.copy(alpha = alfa * 0.62f), 0.62f to c.copy(alpha = alfa * 0.2f), 1f to Color.Transparent,
    center = centro, radius = radio.coerceAtLeast(1f),
)

/** Un cuadrado de 128 px de ruido (blanco, negro y nada, a partes), repetido como textura. */
private val ruido: ImageBitmap by lazy {
    val lado = 128
    val img = ImageBitmap(lado, lado)
    val lienzo = Canvas(img)
    val azar = java.util.Random(7)
    val claros = ArrayList<Offset>()
    val oscuros = ArrayList<Offset>()
    for (y in 0 until lado) for (x in 0 until lado) {
        val v = azar.nextFloat()
        if (v < 0.25f) claros += Offset(x + 0.5f, y + 0.5f) else if (v > 0.75f) oscuros += Offset(x + 0.5f, y + 0.5f)
    }
    val pintura = Paint().apply { strokeWidth = 1f; isAntiAlias = false }
    pintura.color = Color.White
    lienzo.drawPoints(PointMode.Points, claros, pintura)
    pintura.color = Color.Black
    lienzo.drawPoints(PointMode.Points, oscuros, pintura)
    img
}

/** El grano: el ruido de [ruido] como pincel que se repite. */
val grano: Brush by lazy { ShaderBrush(ImageShader(ruido, TileMode.Repeated, TileMode.Repeated)) }
