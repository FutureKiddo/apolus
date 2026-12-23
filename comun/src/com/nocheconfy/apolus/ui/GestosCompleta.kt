// En la tablet, con el reproductor a pantalla completa: deslizar a los lados cambia de canción (a la izquierda, la
// siguiente; a la derecha, la de antes) y dos toques seguidos la paran o la siguen. Lo de en medio (la carátula, la
// letra, la cola) se va con el dedo y vuelve con la otra canción; al parar o seguir sale un momento el icono en grande.
package com.nocheconfy.apolus.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import com.nocheconfy.apolus.musica.Mando
import com.nocheconfy.apolus.musica.Repetir
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.abs

/**
 * Envuelve lo de en medio del escenario. Con [activo] (tablet + pantalla completa) lleva los gestos; si no, lo deja
 * tal cual. Los toques de dentro siguen funcionando (tocar una línea de la letra, una canción de la cola…): solo el
 * segundo toque de un «doble toque» se queda aquí.
 */
@Composable
fun GestosCompleta(activo: Boolean, s: Sonando, contenido: @Composable BoxScope.() -> Unit) {
    if (!activo) {
        Box(Modifier.fillMaxSize(), content = contenido)
        return
    }
    val estado by rememberUpdatedState(s.estado)
    // la canción que se ve (para que la nueva entre cuando ya está, no la de antes un momento)
    val vista = rememberUpdatedState(s.c.id)
    val corrida = remember { Animatable(0f) }
    val alcance = rememberCoroutineScope()
    val vibrar = LocalHapticFeedback.current
    val densidad = LocalDensity.current
    val umbral = with(densidad) { 120.dp.toPx() }
    val rapido = with(densidad) { 700.dp.toPx() }
    val ancho = remember { floatArrayOf(1f) }
    // el icono grande al parar o seguir (la vez, para que se repita aunque sea el mismo)
    var icono by remember { mutableStateOf(Ic.Pausa) }
    var vez by remember { mutableIntStateOf(0) }

    fun haySiguiente() = estado.siguientes.isNotEmpty() || estado.repetir == Repetir.TODAS

    Box(
        Modifier.fillMaxSize().onSizeChanged { ancho[0] = it.width.toFloat().coerceAtLeast(1f) }
            // dos toques: se mira antes que lo de dentro; el primero pasa (si toca algo, hace lo suyo) y el segundo, si
            // llega pronto y cerca, se queda aquí y para o sigue la canción
            .pointerInput(Unit) {
                var ultimoArriba = 0L
                var ultimoSitio = androidx.compose.ui.geometry.Offset.Zero
                awaitEachGesture {
                    val bajada = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    val doble = ultimoArriba != 0L && bajada.uptimeMillis - ultimoArriba <= viewConfiguration.doubleTapTimeoutMillis &&
                        (bajada.position - ultimoSitio).getDistance() <= 100.dp.toPx()
                    if (doble) {
                        ultimoArriba = 0L
                        bajada.consume()
                        val sonaba = estado.sonando
                        Mando.alternar()
                        icono = if (sonaba) Ic.Pausa else Ic.Play
                        vez++
                        vibrar.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        // lo que queda de este toque no le llega a nadie
                        while (true) {
                            val e = awaitPointerEvent(PointerEventPass.Initial)
                            e.changes.forEach { it.consume() }
                            if (e.changes.none { it.pressed }) break
                        }
                        return@awaitEachGesture
                    }
                    // ¿un toque? (se levanta pronto y sin moverse)
                    val arriba: PointerInputChange? = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                        var r: PointerInputChange? = null
                        while (true) {
                            val e = awaitPointerEvent(PointerEventPass.Initial)
                            val ch = e.changes.firstOrNull { it.id == bajada.id } ?: break
                            if ((ch.position - bajada.position).getDistance() > viewConfiguration.touchSlop) break
                            if (!ch.pressed) { r = ch; break }
                        }
                        r
                    }
                    if (arriba != null) { ultimoArriba = arriba.uptimeMillis; ultimoSitio = arriba.position } else ultimoArriba = 0L
                }
            }
            // deslizar a los lados (lo de dentro solo se mueve de arriba abajo: la letra, la cola)
            .pointerInput(Unit) {
                val rastro = VelocityTracker()
                // lo que lleva el dedo (al momento; la animación va un fotograma por detrás)
                var llevado = 0f
                detectHorizontalDragGestures(
                    onDragStart = { rastro.resetTracking(); llevado = corrida.value },
                    onDragEnd = {
                        val v = rastro.calculateVelocity().x
                        val x = llevado
                        val siguiente = (x < -umbral || (v < -rapido && x < 0f)) && haySiguiente()
                        val anterior = x > umbral || (v > rapido && x > 0f)
                        if (siguiente || anterior) {
                            // esta se va por su lado (con su carátula) y, ya fuera, cambia la canción y la nueva
                            // entra por el otro; si otro gesto corta la salida, la canción cambia igual
                            vibrar.performHapticFeedback(HapticFeedbackType.LongPress)
                            alcance.launch {
                                runCatching { corrida.animateTo(if (siguiente) -ancho[0] else ancho[0], tween(170, easing = FastOutLinearInEasing)) }
                                val antes = vista.value
                                if (siguiente) Mando.siguiente() else Mando.cancionAnterior()
                                // en el móvil el cambio llega un poco después (el servicio avisa): se espera a que se
                                // vea la otra, sin pasar de un momento (la de antes al principio de la cola no cambia)
                                withTimeoutOrNull(350) { snapshotFlow { vista.value }.first { it != antes } }
                                corrida.snapTo(if (siguiente) ancho[0] * 0.45f else -ancho[0] * 0.45f)
                                corrida.animateTo(0f, spring(dampingRatio = 0.86f, stiffness = 340f))
                            }
                        } else alcance.launch { corrida.animateTo(0f, spring(dampingRatio = 0.7f, stiffness = 500f)) }
                    },
                    onDragCancel = { alcance.launch { corrida.animateTo(0f, spring(dampingRatio = 0.7f, stiffness = 500f)) } },
                ) { cambio, d ->
                    rastro.addPosition(cambio.uptimeMillis, cambio.position)
                    cambio.consume()
                    // sin siguiente, hacia la izquierda cuesta (como una goma) y vuelve
                    val freno = if (llevado + d < 0f && !haySiguiente()) 0.3f else 1f
                    llevado += d * freno
                    val hasta = llevado
                    alcance.launch { corrida.snapTo(hasta) }
                }
            },
    ) {
        Box(
            Modifier.fillMaxSize().graphicsLayer {
                translationX = corrida.value
                alpha = 1f - (abs(corrida.value) / ancho[0]).coerceIn(0f, 1f) * 0.8f
            },
            content = contenido,
        )
        IconoGrande(icono, vez, Modifier.align(Alignment.Center))
    }
}

/** El icono de parar o seguir: aparece en grande y se va solo. */
@Composable
private fun IconoGrande(icono: androidx.compose.ui.graphics.vector.ImageVector, vez: Int, modifier: Modifier) {
    val a = remember { Animatable(0f) }
    LaunchedEffect(vez) {
        if (vez == 0) return@LaunchedEffect
        a.snapTo(1f)
        a.animateTo(0f, tween(700, delayMillis = 150))
    }
    Box(
        modifier.size(104.dp).graphicsLayer {
            alpha = a.value
            val k = 0.8f + 0.2f * (1f - (a.value - 0.6f).coerceAtLeast(0f) / 0.4f) + 0.15f * (1f - a.value)
            scaleX = k; scaleY = k
        }.clip(CircleShape).background(Color.Black.copy(alpha = 0.45f)),
        contentAlignment = Alignment.Center,
    ) { Icon(icono, null, Modifier.size(44.dp), tint = Color.White) }
}
