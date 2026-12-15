// Apolus en segundo plano en el PC (como Spotify): al cerrar la ventana la música sigue, con su icono en los iconos
// ocultos de la barra de tareas. Un clic en el icono vuelve a abrir la ventana; con el derecho sale un menú pequeño con lo
// que suena, sus mandos, «Abrir Apolus» y «Salir». Y una sola copia: si abres Apolus otra vez (menú Inicio, escritorio),
// se enseña la ventana del que ya está abierto en vez de arrancar otro que sonaría a la vez.
package com.nocheconfy.apolus.pc

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.key
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogWindow
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.rememberDialogState
import com.nocheconfy.apolus.musica.Mando
import com.nocheconfy.apolus.plataforma.Contexto
import com.nocheconfy.apolus.ui.A
import com.nocheconfy.apolus.ui.BotonPlay
import com.nocheconfy.apolus.ui.Ic
import com.nocheconfy.apolus.ui.Portada
import com.nocheconfy.apolus.ui.cuerpo
import com.nocheconfy.apolus.ui.pulsable
import com.sun.jna.Native
import com.sun.jna.win32.StdCallLibrary
import java.awt.Image
import java.awt.MouseInfo
import java.awt.Point
import java.awt.SystemTray
import java.awt.TrayIcon
import java.awt.event.MouseAdapter
import java.awt.event.MouseEvent
import java.awt.event.WindowAdapter
import java.awt.event.WindowEvent
import java.awt.image.BaseMultiResolutionImage
import java.io.ByteArrayInputStream
import java.io.File
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import javax.imageio.ImageIO
import javax.swing.SwingUtilities
import kotlin.concurrent.thread

object Bandeja {
    private var icono: TrayIcon? = null

    /** Si el icono está puesto (si Windows no deja ponerlo, cerrar la ventana cierra Apolus del todo). */
    val puesta: Boolean get() = icono != null

    /** El icono de Apolus elegido en Ajustes, en los tamaños que usa la bandeja (16 px y los de pantallas con zoom). */
    fun imagenDe(clave: String): Image = BaseMultiResolutionImage(
        *listOf(16, 20, 24, 32, 40, 48).map { ImageIO.read(ByteArrayInputStream(IconoWindows.png(clave, it))) }.toTypedArray()
    )

    /**
     * Pone el icono (o le cambia la imagen si ya está). [alAbrir]: clic; [alMenu]: clic derecho, con el sitio del ratón
     * en la pantalla (en las mismas unidades que las ventanas). Desde el hilo de la ventana.
     */
    fun poner(imagen: Image, alAbrir: () -> Unit, alMenu: (Point) -> Unit) {
        alAbrirVentana = alAbrir
        icono?.let { it.image = imagen; return }
        if (!SystemTray.isSupported()) return
        val t = TrayIcon(imagen, "Apolus").apply {
            isImageAutoSize = true
            // tocar el aviso (o doble clic en el icono)
            addActionListener {
                java.awt.EventQueue.invokeLater {
                    alAbrirVentana?.invoke()
                    alTocarAviso?.invoke()
                    alTocarAviso = null
                }
            }
            addMouseListener(object : MouseAdapter() {
                override fun mouseReleased(e: MouseEvent) {
                    val donde = MouseInfo.getPointerInfo()?.location ?: e.locationOnScreen
                    when {
                        e.button == MouseEvent.BUTTON1 -> alAbrir()
                        e.button == MouseEvent.BUTTON3 || e.isPopupTrigger -> alMenu(donde)
                    }
                }
            })
        }
        runCatching { SystemTray.getSystemTray().add(t); icono = t }
    }

    /** Lo que se lee al pasar el ratón por encima: «Apolus» y lo que suena. */
    fun texto(t: String) {
        icono?.toolTip = t.take(120)
    }

    /**
     * La primera vez que se cierra la ventana: un aviso de Windows diciendo dónde se ha quedado Apolus (si no, parece
     * que se ha cerrado y la música sigue sin saber por qué).
     */
    fun avisarLaPrimeraVez() {
        val marca = File(Contexto.app.filesDir, "aviso-segundo-plano")
        if (marca.exists()) return
        runCatching { marca.writeText("1") }
        icono?.displayMessage("Apolus sigue sonando", "Está en los iconos ocultos de la barra de tareas. Para salir del todo: clic derecho › Salir de Apolus.",
            TrayIcon.MessageType.NONE)
    }

    /** Lo que hace tocar el último aviso (o null). */
    @Volatile private var alTocarAviso: (() -> Unit)? = null
    private var alAbrirVentana: (() -> Unit)? = null

    /** Un aviso de Windows (desde el icono); al tocarlo se abre la ventana y [alTocar]. */
    fun aviso(titulo: String, texto: String, alTocar: () -> Unit) {
        val t = icono ?: run { println("aviso: $titulo · $texto"); return }
        alTocarAviso = alTocar
        java.awt.EventQueue.invokeLater { runCatching { t.displayMessage(titulo, texto, TrayIcon.MessageType.NONE) } }
    }

    fun quitar() {
        icono?.let { runCatching { SystemTray.getSystemTray().remove(it) } }
        icono = null
    }
}

/** Una sola copia de Apolus en el PC: la segunda le pide a la primera que se enseñe y se va. */
object UnaSola {
    private const val PUERTO = 47768 // el Enlace usa 47766 (TCP) y 47767 (UDP)
    private var servidor: ServerSocket? = null

    @Suppress("FunctionName")
    private interface User32 : StdCallLibrary {
        fun AllowSetForegroundWindow(pid: Int): Boolean
    }

    /** true si ya había un Apolus abierto (y se le ha dicho que se enseñe): entonces este no debe arrancar. */
    fun avisarALaOtra(): Boolean = runCatching {
        Socket().use { s ->
            s.connect(InetSocketAddress(InetAddress.getLoopbackAddress(), PUERTO), 500)
            // la que se acaba de abrir es la que tiene permiso de Windows para pasar delante: se lo cede a la otra
            runCatching { Native.load("user32", User32::class.java).AllowSetForegroundWindow(-1) }
            s.getOutputStream().apply { write("mostrar\n".toByteArray()); flush() }
            true
        }
    }.getOrDefault(false)

    /** Escucha a las copias que se abran después: [alPedir] (en el hilo de la ventana) cuando quieren que se enseñe. */
    fun escuchar(alPedir: () -> Unit) {
        if (servidor != null) return
        val s = runCatching { ServerSocket(PUERTO, 4, InetAddress.getLoopbackAddress()) }.getOrNull() ?: return
        servidor = s
        thread(isDaemon = true, name = "Apolus-una-sola") {
            while (!s.isClosed) {
                runCatching {
                    s.accept().use { c ->
                        c.soTimeout = 1000
                        if (c.getInputStream().bufferedReader().readLine() == "mostrar") SwingUtilities.invokeLater(alPedir)
                    }
                }
            }
        }
    }
}

/** Lo que dice el icono al pasar el ratón: lo que suena (aparte, para que cambiar de canción no redibuje la ventana). */
@Composable
fun TextoBandeja() {
    val e by Mando.estado.collectAsState()
    val c = e.cancion
    androidx.compose.runtime.LaunchedEffect(c?.id) { Bandeja.texto(if (c == null) "Apolus" else "Apolus · ${c.titulo} — ${c.artista}") }
}

/**
 * El menú del icono (clic derecho): lo que suena con sus mandos, «Abrir Apolus» y «Salir de Apolus». Sale encima del
 * ratón (la bandeja está abajo a la derecha) y se cierra al hacer clic fuera o con Esc.
 */
@Composable
fun MenuBandeja(donde: Point, alCerrar: () -> Unit, alAbrir: () -> Unit, alSalir: () -> Unit) {
    val ancho = 300
    val alto = 232
    val zona = java.awt.GraphicsEnvironment.getLocalGraphicsEnvironment().maximumWindowBounds
    val x = (donde.x - ancho + 16).coerceIn(zona.x + 8, zona.x + zona.width - ancho - 8)
    val y = (donde.y - alto - 10).coerceIn(zona.y + 8, zona.y + zona.height - alto - 8)
    val estado = rememberDialogState(position = WindowPosition(x.dp, y.dp), size = DpSize(ancho.dp, alto.dp))
    DialogWindow(
        onCloseRequest = alCerrar, state = estado, title = "Apolus", undecorated = true, transparent = true, resizable = false,
        onPreviewKeyEvent = { if (it.key == Key.Escape) { alCerrar(); true } else false },
    ) {
        DisposableEffect(window) {
            window.isAlwaysOnTop = true
            // al hacer clic en cualquier otro sitio, la ventanita deja de estar activa: se cierra
            val fuera = object : WindowAdapter() {
                override fun windowDeactivated(e: WindowEvent) = alCerrar()
            }
            window.addWindowListener(fuera)
            window.toFront()
            window.requestFocus()
            onDispose { window.removeWindowListener(fuera) }
        }
        ContenidoMenuBandeja(alAbrir, alSalir)
    }
}

/** Lo de dentro del menú (aparte para poder verlo en las capturas: `--ver=menu-bandeja --ancho=300 --alto=232`). */
@Composable
fun ContenidoMenuBandeja(alAbrir: () -> Unit, alSalir: () -> Unit) {
    val e by Mando.estado.collectAsState()
    val c = e.cancion
    val forma = RoundedCornerShape(14.dp)
    Column(
        Modifier.fillMaxSize().clip(forma).background(Color(0xFA19191C)).border(1.dp, Color.White.copy(alpha = 0.09f), forma)
            .padding(10.dp),
    ) {
        Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
            Portada(c, Modifier.size(48.dp), lado = 96, forma = RoundedCornerShape(8.dp))
            Column(Modifier.padding(start = 12.dp).weight(1f)) {
                Text(c?.titulo ?: "Apolus", style = cuerpo(14, A.Texto, FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(c?.artista ?: "No suena nada", style = cuerpo(12, A.Suave), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        Row(
            Modifier.fillMaxWidth().padding(vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(22.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MandoMenu(Ic.Retroceder, "Anterior", c != null) { Mando.anterior() }
            BotonPlay(e.sonando, 42.dp) { if (c != null) Mando.alternar() }
            MandoMenu(Ic.Avanzar, "Siguiente", c != null) { Mando.siguiente() }
        }
        Spacer(Modifier.fillMaxWidth().padding(vertical = 4.dp).height(1.dp).background(Color.White.copy(alpha = 0.07f)))
        OpcionMenu(Ic.Ampliar, "Abrir Apolus", alAbrir)
        OpcionMenu(Ic.Cerrar, "Salir de Apolus", alSalir)
    }
}

@Composable
private fun MandoMenu(icono: ImageVector, nombre: String, activo: Boolean, alTocar: () -> Unit) {
    Box(Modifier.size(38.dp).clip(CircleShape).pulsable(hundir = 0.88f, crecer = 1.08f) { if (activo) alTocar() }, contentAlignment = Alignment.Center) {
        Icon(icono, nombre, Modifier.size(20.dp), tint = if (activo) A.Texto else A.Suave.copy(alpha = 0.5f))
    }
}

@Composable
private fun OpcionMenu(icono: ImageVector, texto: String, alTocar: () -> Unit) {
    val encima = remember { MutableInteractionSource() }
    val hover by encima.collectIsHoveredAsState()
    Row(
        Modifier.fillMaxWidth().height(38.dp).clip(RoundedCornerShape(8.dp))
            .background(if (hover) Color.White.copy(alpha = 0.08f) else Color.Transparent)
            .pulsable(hundir = 0.98f, toque = encima, alTocar = alTocar).padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icono, null, Modifier.size(17.dp), tint = A.Suave)
        Text(texto, style = cuerpo(13, A.Texto), modifier = Modifier.padding(start = 12.dp))
    }
}
