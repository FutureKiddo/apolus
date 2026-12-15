// La barra de arriba propia de Apolus (como Spotify): la ventana sigue siendo de Windows (se redimensiona por los bordes,
// se arrastra, se pega a los lados, doble clic maximiza, sombra y esquinas redondeadas de Windows 11), pero su barra de
// título la dibuja Apolus. Para eso se «engancha» el procedimiento de la ventana (JNA):
//   · WM_NCCALCSIZE: toda la ventana es de Apolus (sin la barra de Windows); maximizada, sin salirse de la pantalla;
//   · WM_NCHITTEST: los bordes redimensionan, la franja de arriba arrastra (menos donde hay botones), lo demás es de Apolus.
// Ojo: lo que dibuja Compose es una ventana HIJA (SunAwtCanvas) que tapa toda la ventana, y Windows le pregunta a ella
// qué hay bajo el ratón (no a la principal). Por eso también se enganchan las hijas: donde la principal diría «borde» o
// «barra», la hija contesta HTTRANSPARENT y Windows le pasa la pregunta a la principal (así se arrastra y redimensiona).
package com.nocheconfy.apolus.pc

import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import com.sun.jna.Native
import com.sun.jna.Pointer
import com.sun.jna.win32.StdCallLibrary
import java.util.concurrent.ConcurrentHashMap

object Marco {
    /** El alto de la barra de arriba, en píxeles de la ventana (lo pone la barra al dibujarse). */
    @Volatile var altoBarra = 0

    /** Lo que se puede pulsar dentro de la barra (botones, buscador): ahí no se arrastra la ventana. */
    private val pulsables = ConcurrentHashMap<Any, Rect>()

    /** Marca algo de la barra como pulsable. */
    fun Modifier.pulsable(clave: Any): Modifier = onGloballyPositioned { pulsables[clave] = it.boundsInWindow() }

    @Volatile private var activo = false
    private var anterior: Pointer? = null
    private var procedimiento: Procedimiento? = null // se guarda: si Java lo recoge, la ventana se cae

    @Suppress("FunctionName")
    private interface U32 : StdCallLibrary {
        fun SetWindowLongPtrW(hwnd: Pointer, indice: Int, proc: Procedimiento): Long
        fun CallWindowProcW(anterior: Pointer, hwnd: Pointer, msg: Int, wParam: Long, lParam: Long): Long
        fun GetWindowRect(hwnd: Pointer, r: IntArray): Boolean
        fun ScreenToClient(hwnd: Pointer, p: IntArray): Boolean
        fun IsZoomed(hwnd: Pointer): Boolean
        fun GetDpiForWindow(hwnd: Pointer): Int
        fun GetSystemMetricsForDpi(indice: Int, dpi: Int): Int
        fun SetWindowPos(hwnd: Pointer, despues: Pointer?, x: Int, y: Int, cx: Int, cy: Int, flags: Int): Boolean
        fun EnumChildWindows(padre: Pointer, proc: AlEnumerar, dato: Pointer?): Boolean
        fun DefWindowProcW(hwnd: Pointer, msg: Int, wParam: Long, lParam: Long): Long
    }

    private interface AlEnumerar : StdCallLibrary.StdCallCallback {
        fun callback(hwnd: Pointer, dato: Pointer?): Boolean
    }

    /** Una ventana hija enganchada: su procedimiento de antes y el nuestro (guardado: si Java lo recoge, se cae). */
    private class Hija(@Volatile var anterior: Pointer? = null, var proc: Procedimiento? = null)

    private val hijas = ConcurrentHashMap<Long, Hija>()
    private var principal: Pointer? = null

    @Suppress("FunctionName")
    private interface Dwm : StdCallLibrary {
        fun DwmExtendFrameIntoClientArea(hwnd: Pointer, margenes: IntArray): Int
        fun DwmSetWindowAttribute(hwnd: Pointer, atributo: Int, valor: IntArray, tam: Int): Int
    }

    /** En pantalla completa (el reproductor): ni bordes para redimensionar ni barra para arrastrar. */
    @Volatile var completa = false
        private set

    /** Entra o sale de la pantalla completa: además, sin las esquinas redondeadas ni el borde fino de Windows 11. */
    fun pantallaCompleta(hwnd: Long, si: Boolean) {
        completa = si
        runCatching {
            val dwm = Native.load("dwmapi", Dwm::class.java)
            // DWMWA_WINDOW_CORNER_PREFERENCE: 1 = sin redondear; 0 = lo que decida Windows
            dwm.DwmSetWindowAttribute(Pointer(hwnd), 33, intArrayOf(if (si) 1 else 0), 4)
            // DWMWA_BORDER_COLOR: ninguno (0xFFFFFFFE) o el de Windows (0xFFFFFFFF)
            dwm.DwmSetWindowAttribute(Pointer(hwnd), 34, intArrayOf(if (si) 0xFFFFFFFE.toInt() else 0xFFFFFFFF.toInt()), 4)
        }
    }

    private interface Procedimiento : StdCallLibrary.StdCallCallback {
        fun callback(hwnd: Pointer, msg: Int, wParam: Long, lParam: Long): Long
    }

    private val u32 by lazy { Native.load("user32", U32::class.java) }

    /** Quita la barra de Windows de la ventana [hwnd] (desde aquí la dibuja Apolus). */
    fun enganchar(hwnd: Long): Boolean = runCatching {
        if (activo) return true
        val h = Pointer(hwnd)
        val proc = object : Procedimiento {
            override fun callback(hwnd: Pointer, msg: Int, wParam: Long, lParam: Long): Long = try {
                atender(hwnd, msg, wParam, lParam)
            } catch (e: Throwable) {
                u32.CallWindowProcW(anterior!!, hwnd, msg, wParam, lParam)
            }
        }
        procedimiento = proc
        anterior = Pointer(u32.SetWindowLongPtrW(h, -4 /* GWLP_WNDPROC */, proc))
        principal = h
        activo = true
        engancharHijas(h)
        // la sombra y el borde de Windows 11 siguen (un píxel de «marco» arriba)
        runCatching { Native.load("dwmapi", Dwm::class.java).DwmExtendFrameIntoClientArea(h, intArrayOf(0, 0, 1, 0)) }
        // que Windows recalcule el marco ya
        u32.SetWindowPos(h, null, 0, 0, 0, 0, 0x0001 or 0x0002 or 0x0004 or 0x0010 or 0x0020)
        true
    }.getOrDefault(false)

    private fun atender(hwnd: Pointer, msg: Int, wParam: Long, lParam: Long): Long {
        when (msg) {
            0x0083 -> if (wParam != 0L) { // WM_NCCALCSIZE: todo es de Apolus
                if (u32.IsZoomed(hwnd) && !completa) {
                    // maximizada, Windows la saca unos píxeles por cada lado: se meten para que no se corte nada
                    val dpi = u32.GetDpiForWindow(hwnd).takeIf { it > 0 } ?: 96
                    val f = u32.GetSystemMetricsForDpi(32 /* SM_CXFRAME */, dpi) + u32.GetSystemMetricsForDpi(92 /* SM_CXPADDEDBORDER */, dpi)
                    val r = Pointer(lParam)
                    r.setInt(0, r.getInt(0) + f); r.setInt(4, r.getInt(4) + f)
                    r.setInt(8, r.getInt(8) - f); r.setInt(12, r.getInt(12) - f)
                }
                return 0
            }
            0x0084 -> return quePunto(hwnd, lParam) // WM_NCHITTEST
            // WM_SIZE / WM_PARENTNOTIFY: por si Compose ha creado otra hija (al cambiar de tamaño o de pantalla)
            0x0005, 0x0210 -> runCatching { engancharHijas(hwnd) }
            0x0086 -> return u32.CallWindowProcW(anterior!!, hwnd, msg, wParam, -1) // WM_NCACTIVATE: que no pinte la barra de Windows
        }
        return u32.CallWindowProcW(anterior!!, hwnd, msg, wParam, lParam)
    }

    /** Engancha las ventanas hijas que aún no lo estén (ver el comentario de arriba). */
    private val alEnumerar = object : AlEnumerar {
        override fun callback(hwnd: Pointer, dato: Pointer?): Boolean {
            val clave = Pointer.nativeValue(hwnd)
            if (hijas.containsKey(clave)) return true
            val hija = Hija()
            hijas[clave] = hija
            hija.proc = object : Procedimiento {
                override fun callback(hwnd: Pointer, msg: Int, wParam: Long, lParam: Long): Long {
                    val antes = hija.anterior ?: return u32.DefWindowProcW(hwnd, msg, wParam, lParam)
                    return try {
                        when {
                            // donde la principal diría «borde» o «barra»: que decida ella (HTTRANSPARENT)
                            msg == 0x0084 && principal?.let { quePunto(it, lParam) } != 1L -> -1L
                            msg == 0x0082 -> { hijas.remove(clave); u32.CallWindowProcW(antes, hwnd, msg, wParam, lParam) } // WM_NCDESTROY
                            else -> u32.CallWindowProcW(antes, hwnd, msg, wParam, lParam)
                        }
                    } catch (e: Throwable) {
                        u32.CallWindowProcW(antes, hwnd, msg, wParam, lParam)
                    }
                }
            }
            hija.anterior = Pointer(u32.SetWindowLongPtrW(hwnd, -4 /* GWLP_WNDPROC */, hija.proc!!))
            return true
        }
    }

    private fun engancharHijas(padre: Pointer) {
        u32.EnumChildWindows(padre, alEnumerar, null)
    }

    /** Para la prueba: cuántas hijas hay enganchadas. */
    val hijasEnganchadas: Int get() = hijas.size

    /** Qué hay bajo el ratón: un borde para redimensionar, la barra para arrastrar o lo de Apolus. */
    private fun quePunto(hwnd: Pointer, lParam: Long): Long {
        if (completa) return 1 // HTCLIENT: todo es de Apolus
        val x = (lParam and 0xFFFF).toShort().toInt()
        val y = ((lParam shr 16) and 0xFFFF).toShort().toInt()
        val r = IntArray(4)
        u32.GetWindowRect(hwnd, r)
        if (!u32.IsZoomed(hwnd)) {
            val dpi = u32.GetDpiForWindow(hwnd).takeIf { it > 0 } ?: 96
            val b = 7 * dpi / 96
            val izq = x < r[0] + b
            val der = x >= r[2] - b
            val arr = y < r[1] + b
            val aba = y >= r[3] - b
            when {
                arr && izq -> return 13; arr && der -> return 14
                aba && izq -> return 16; aba && der -> return 17
                izq -> return 10; der -> return 11; arr -> return 12; aba -> return 15
            }
        }
        val p = intArrayOf(x, y)
        u32.ScreenToClient(hwnd, p)
        if (p[1] in 0 until altoBarra && pulsables.values.none { it.contains(androidx.compose.ui.geometry.Offset(p[0].toFloat(), p[1].toFloat())) }) {
            return 2 // HTCAPTION: arrastrar, doble clic, pegar a los lados
        }
        return 1 // HTCLIENT
    }
}
