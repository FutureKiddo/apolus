// La ventana del minirreproductor (lo de dentro está en comun/…/ui/Mini.kt): sin bordes, siempre encima de las demás,
// se arrastra desde cualquier sitio sin botones y se estira desde sus bordes. No tiene botón propio en la barra de
// tareas (es una ventana «de diálogo» sin dueño, que no bloquea nada) y recuerda dónde la dejaste.
package com.nocheconfy.apolus.pc

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.isPrimaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogModalityType
import androidx.compose.ui.window.DialogState
import androidx.compose.ui.window.DialogWindow
import androidx.compose.ui.window.WindowDecoration
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.rememberDialogState
import com.nocheconfy.apolus.datos.Op
import com.nocheconfy.apolus.musica.Mando
import com.nocheconfy.apolus.ui.ContenidoMini
import com.nocheconfy.apolus.ui.MiniReproductor
import com.sun.jna.Native
import com.sun.jna.Pointer
import com.sun.jna.win32.StdCallLibrary
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import java.awt.GraphicsEnvironment
import java.awt.Rectangle
import java.awt.Toolkit
import kotlin.math.roundToInt

/**
 * El minirreproductor. [junto]: la ventana grande (se abre en su pantalla); [alAbrirApolus]: volver a ella;
 * [alCerrar]: quitarlo (la música sigue). [prueba]: fuera de la pantalla y sin coger el foco (ver pruebaMini).
 */
@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
@Composable
fun VentanaMini(icono: Painter, junto: () -> java.awt.Window?, alAbrirApolus: () -> Unit, alCerrar: () -> Unit, prueba: Boolean = false) {
    val inicio = remember { if (prueba) Rectangle(-7000, 60, 380, 112) else dondeAbrir(junto()) }
    val estado = rememberDialogState(WindowPosition(inicio.x.dp, inicio.y.dp), DpSize(inicio.width.dp, inicio.height.dp))
    DialogWindow(
        onCloseRequest = alCerrar,
        state = estado,
        visible = true,
        title = "Apolus",
        icon = icono,
        decoration = WindowDecoration.Undecorated(6.dp),
        transparent = false,
        resizable = true,
        enabled = true,
        focusable = !prueba,
        alwaysOnTop = true,
        modalityType = DialogModalityType.Modeless,
        onPreviewKeyEvent = { e ->
            when {
                e.type != KeyEventType.KeyDown -> false
                // la barra espaciadora pausa, como en la ventana grande; Esc lo cierra
                e.key == Key.Spacebar -> { Mando.alternar(); true }
                e.key == Key.Escape -> { alCerrar(); true }
                else -> false
            }
        },
    ) {
        LaunchedEffect(Unit) {
            window.minimumSize = java.awt.Dimension(280, 96)
            redondear(window.windowHandle)
        }
        if (prueba) LaunchedEffect(Unit) { PruebaMini.cambiar = { grande -> cambiarTam(estado, window, grande, dentro = false) } }
        // recuerda dónde queda (cuando paras de moverla, no a cada píxel)
        if (!prueba) LaunchedEffect(estado) {
            snapshotFlow { estado.position to estado.size }.collectLatest { (p, t) ->
                delay(700)
                if (p is WindowPosition.Absolute) {
                    Op.miniVentana.poner("${p.x.value.roundToInt()},${p.y.value.roundToInt()},${t.width.value.roundToInt()},${t.height.value.roundToInt()}")
                }
            }
        }
        ContenidoMini(
            arrastre = Modifier.arrastrarVentana(window),
            alCambiarTam = { grande -> cambiarTam(estado, window, grande) },
            alAbrirApolus = alAbrirApolus,
            alCerrar = alCerrar,
        )
    }
}

/** Dónde abrirlo: donde lo dejaste (si sigue cabiendo en alguna pantalla) o abajo a la derecha de la de Apolus. */
private fun dondeAbrir(junto: java.awt.Window?): Rectangle {
    val guardada = Op.miniVentana.v.split(',').mapNotNull { it.trim().toIntOrNull() }.takeIf { it.size == 4 }?.let { (x, y, w, h) ->
        Rectangle(x, y, w.coerceAtLeast(280), h.coerceAtLeast(96))
    }
    if (guardada != null) {
        // que se vea al menos un buen trozo en alguna pantalla (si quitaste el monitor donde estaba, no)
        val visible = runCatching {
            GraphicsEnvironment.getLocalGraphicsEnvironment().screenDevices.any { d ->
                val i = d.defaultConfiguration.bounds.intersection(guardada)
                !i.isEmpty && i.width >= 120 && i.height >= 60
            }
        }.getOrDefault(true)
        if (visible) return guardada
    }
    val tam = MiniReproductor.TIRA
    val w = tam.width.value.roundToInt()
    val h = tam.height.value.roundToInt()
    val zona = zonaUtil(junto?.graphicsConfiguration) ?: return Rectangle(100, 100, w, h)
    return Rectangle(zona.x + zona.width - w - 24, zona.y + zona.height - h - 24, w, h)
}

/** Lo que se puede usar de la pantalla [gc] (sin la barra de tareas). */
private fun zonaUtil(gc: java.awt.GraphicsConfiguration?): Rectangle? = runCatching {
    val g = gc ?: GraphicsEnvironment.getLocalGraphicsEnvironment().defaultScreenDevice.defaultConfiguration
    val b = g.bounds
    val m = Toolkit.getDefaultToolkit().getScreenInsets(g)
    Rectangle(b.x + m.left, b.y + m.top, b.width - m.left - m.right, b.height - m.top - m.bottom)
}.getOrNull()

/**
 * «Portada grande» / «Portada pequeña»: cambia de tamaño sin moverse del rincón donde está (si está abajo, crece hacia
 * arriba; si está a la derecha, hacia la izquierda) y sin salirse de la pantalla.
 */
private fun cambiarTam(estado: DialogState, w: java.awt.Window, grande: Boolean, dentro: Boolean = true) {
    val nuevo = if (grande) MiniReproductor.GRANDE else MiniReproductor.TIRA
    val nw = nuevo.width.value.roundToInt()
    val nh = nuevo.height.value.roundToInt()
    val r = w.bounds
    val zona = zonaUtil(w.graphicsConfiguration) ?: Rectangle(r.x, r.y, nw, nh)
    var x = if (r.centerX > zona.centerX) r.x + r.width - nw else r.x
    var y = if (r.centerY > zona.centerY) r.y + r.height - nh else r.y
    if (dentro) {
        x = x.coerceIn(zona.x, (zona.x + zona.width - nw).coerceAtLeast(zona.x))
        y = y.coerceIn(zona.y, (zona.y + zona.height - nh).coerceAtLeast(zona.y))
    }
    estado.size = nuevo
    estado.position = WindowPosition(x.dp, y.dp)
}

/**
 * Arrastrar la ventana desde donde no hay nada que pulsar (los botones y la barra del tiempo se quedan el toque):
 * se mueve con el ratón, en coordenadas de la pantalla.
 */
private fun Modifier.arrastrarVentana(w: java.awt.Window): Modifier = pointerInput(w) {
    awaitEachGesture {
        awaitFirstDown(requireUnconsumed = true)
        if (!currentEvent.buttons.isPrimaryPressed) return@awaitEachGesture
        val desdeRaton = java.awt.MouseInfo.getPointerInfo()?.location ?: return@awaitEachGesture
        val desde = w.location
        while (true) {
            val e = awaitPointerEvent()
            if (e.changes.none { it.pressed }) break
            val p = java.awt.MouseInfo.getPointerInfo()?.location ?: break
            w.setLocation(desde.x + p.x - desdeRaton.x, desde.y + p.y - desdeRaton.y)
        }
    }
}

@Suppress("FunctionName")
private interface DwmMini : StdCallLibrary {
    fun DwmSetWindowAttribute(hwnd: Pointer, atributo: Int, valor: IntArray, tam: Int): Int
    fun DwmGetWindowAttribute(hwnd: Pointer, atributo: Int, valor: IntArray, tam: Int): Int
}

@Suppress("FunctionName")
private interface U32Mini : StdCallLibrary {
    fun GetWindowLongPtrW(hwnd: Pointer, indice: Int): Long
    fun GetWindow(hwnd: Pointer, que: Int): Pointer?
}

/** Para la prueba: cambiar a grande o a tira como el botón de la esquina. */
object PruebaMini {
    var cambiar: ((Boolean) -> Unit)? = null
}

/** Para la prueba: lo que dice Windows de la ventana (si va en la barra de tareas, su dueño, las esquinas). */
fun infoVentanaMini(hwnd: Long): String? = runCatching {
    val h = Pointer(hwnd)
    val u32 = Native.load("user32", U32Mini::class.java)
    val ex = u32.GetWindowLongPtrW(h, -20 /* GWL_EXSTYLE */)
    val dueno = u32.GetWindow(h, 4 /* GW_OWNER */)
    val esquinas = IntArray(1)
    val hr = Native.load("dwmapi", DwmMini::class.java).DwmGetWindowAttribute(h, 33, esquinas, 4)
    "appWindow=${ex and 0x40000L != 0L} toolWindow=${ex and 0x80L != 0L} topmost=${ex and 0x8L != 0L} dueño=${dueno != null} " +
        "esquinas=${if (hr == 0) esquinas[0].toString() else "no se puede leer (0x" + Integer.toHexString(hr) + ")"}"
}.getOrElse { "fallo: ${it.message}" }

/** Windows 11: esquinas redondeadas (sin el borde de Windows: el fino lo pinta Apolus). En Windows 10 no hace nada. */
private fun redondear(hwnd: Long) {
    runCatching {
        val dwm = Native.load("dwmapi", DwmMini::class.java)
        dwm.DwmSetWindowAttribute(Pointer(hwnd), 33 /* DWMWA_WINDOW_CORNER_PREFERENCE */, intArrayOf(2 /* redondas */), 4)
        dwm.DwmSetWindowAttribute(Pointer(hwnd), 34 /* DWMWA_BORDER_COLOR */, intArrayOf(0xFFFFFFFE.toInt() /* ninguno */), 4)
    }
}
