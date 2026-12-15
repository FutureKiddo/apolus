// La barra de arriba de Apolus en el PC (en lugar de la de Windows): el icono, atrás e Inicio a la izquierda, el buscador
// en el centro y minimizar, maximizar y cerrar a la derecha, dibujados por Apolus (cerrar se pone rojo al pasar el ratón,
// como en Windows 11). Lo vacío de la barra sirve para arrastrar la ventana (Marco).
package com.nocheconfy.apolus.pc

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.WindowState
import com.nocheconfy.apolus.datos.Op
import com.nocheconfy.apolus.pc.Marco.pulsable
import com.nocheconfy.apolus.plataforma.Atrases
import com.nocheconfy.apolus.ui.A
import com.nocheconfy.apolus.ui.Ic
import com.nocheconfy.apolus.ui.IconoApp
import com.nocheconfy.apolus.ui.Navegacion
import com.nocheconfy.apolus.ui.Seccion
import com.nocheconfy.apolus.ui.cuerpo
import com.nocheconfy.apolus.ui.Busqueda
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties

@Composable
fun BarraTitulo(nav: Navegacion, estado: WindowState, alMinimizar: () -> Unit, alCerrar: () -> Unit) {
    val maximizada = estado.placement == WindowPlacement.Maximized
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth().height(46.dp).background(Color.Black).onGloballyPositioned { Marco.altoBarra = it.size.height }) {
        val anchoBuscador = (maxWidth * 0.34f).coerceIn(220.dp, 440.dp)
        // izquierda: el icono, atrás e Inicio
        Row(Modifier.align(Alignment.CenterStart).padding(start = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            IconoApp(Op.icono.v, 24.dp)
            Spacer(Modifier.width(12.dp))
            val puedeVolver = nav.reproductor || nav.pila.isNotEmpty() || nav.seccion != Seccion.Inicio
            Redondo(Ic.Atras, "Atrás", puedeVolver, Modifier.pulsable("atras")) { Atrases.atras() }
            Spacer(Modifier.width(6.dp))
            Redondo(Ic.Casa, "Inicio", true, Modifier.pulsable("inicio")) { nav.reproductor = false; nav.ir(Seccion.Inicio) }
        }
        // el centro: el buscador de verdad (escribes aquí y se ve en Buscar; Ctrl + L lo enfoca)
        BuscadorArriba(nav, Modifier.align(Alignment.Center).width(anchoBuscador).height(36.dp).pulsable("buscar"))
        // derecha: minimizar, maximizar y cerrar
        Row(Modifier.align(Alignment.CenterEnd).fillMaxHeight()) {
            BotonVentana(Modifier.pulsable("min"), { alMinimizar() }) { c ->
                drawLine(c, Offset(size.width / 2 - 5.dp.toPx(), size.height / 2), Offset(size.width / 2 + 5.dp.toPx(), size.height / 2), 1.dp.toPx())
            }
            BotonVentana(Modifier.pulsable("max"), { estado.placement = if (maximizada) WindowPlacement.Floating else WindowPlacement.Maximized }) { c ->
                val l = 9.dp.toPx()
                val g = 1.dp.toPx()
                val x = size.width / 2 - l / 2
                val y = size.height / 2 - l / 2
                if (maximizada) {
                    // restaurar: dos cuadritos
                    val m = 2.dp.toPx()
                    drawRect(c, Offset(x + m, y - m), Size(l - m, l - m), style = Stroke(g))
                    drawRect(Color.Black, Offset(x, y), Size(l - m, l - m))
                    drawRect(c, Offset(x, y), Size(l - m, l - m), style = Stroke(g))
                } else drawRect(c, Offset(x, y), Size(l, l), style = Stroke(g))
            }
            BotonVentana(Modifier.pulsable("cerrar"), alCerrar, rojo = true) { c ->
                val l = 5.dp.toPx()
                val cx = size.width / 2
                val cy = size.height / 2
                drawLine(c, Offset(cx - l, cy - l), Offset(cx + l, cy + l), 1.dp.toPx())
                drawLine(c, Offset(cx - l, cy + l), Offset(cx + l, cy - l), 1.dp.toPx())
            }
        }
    }
}

/** Para enfocar el buscador de arriba desde el teclado (Ctrl + L). */
internal object FocoBuscador {
    val foco = FocusRequester()
    fun pedir() { runCatching { foco.requestFocus() } }
}

/**
 * El buscador de la barra de arriba (como el de Spotify): al entrar en él se va a Buscar, lo que escribes busca en tu PC
 * al momento e Intro busca en internet. Vacío y con el cursor dentro, debajo salen tus búsquedas recientes.
 */
@Composable
private fun BuscadorArriba(nav: Navegacion, modifier: Modifier) {
    DisposableEffect(Unit) {
        Busqueda.arriba = true
        onDispose { Busqueda.arriba = false }
    }
    var enfocado by remember { mutableStateOf(false) }
    var sobreLista by remember { mutableStateOf(false) }
    val encima = remember { MutableInteractionSource() }
    val hover by encima.collectIsHoveredAsState()
    val texto = Busqueda.texto
    fun aBuscar() {
        nav.reproductor = false
        if (nav.seccion != Seccion.Buscar || nav.pila.isNotEmpty()) nav.ir(Seccion.Buscar)
    }
    fun buscar(q: String) {
        Busqueda.buscar(q)
        aBuscar()
    }
    Box(modifier) {
        Row(
            Modifier.fillMaxSize().clip(CircleShape)
                .background(if (enfocado) Color(0xFF2A2A2E) else if (hover) Color(0xFF242428) else Color(0xFF1F1F22))
                .border(1.5.dp, if (enfocado) Color.White.copy(alpha = 0.85f) else Color.Transparent, CircleShape)
                .hoverable(encima).padding(start = 14.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Ic.Lupa, null, Modifier.size(17.dp), tint = if (enfocado) A.Texto else A.Suave)
            Box(Modifier.weight(1f).padding(horizontal = 10.dp), contentAlignment = Alignment.CenterStart) {
                if (texto.isEmpty()) Text("¿Qué quieres escuchar?", style = cuerpo(14, A.Tenue), maxLines = 1)
                BasicTextField(
                    texto,
                    { t ->
                        Busqueda.texto = t
                        if (t.isBlank()) Busqueda.buscado = ""
                        aBuscar()
                    },
                    Modifier.fillMaxWidth().focusRequester(FocoBuscador.foco)
                        .onFocusChanged { f -> enfocado = f.isFocused; if (f.isFocused) aBuscar() }
                        .onPreviewKeyEvent { e ->
                            if (e.type != KeyEventType.KeyDown) false
                            else if (e.key == Key.Enter || e.key == Key.NumPadEnter) { if (Busqueda.texto.isNotBlank()) buscar(Busqueda.texto); true }
                            else false
                        },
                    singleLine = true, textStyle = cuerpo(14, A.Texto), cursorBrush = SolidColor(A.Texto),
                )
            }
            if (texto.isNotEmpty()) Box(
                Modifier.size(26.dp).clip(CircleShape).clickable { Busqueda.texto = ""; Busqueda.buscado = "" },
                contentAlignment = Alignment.Center,
            ) { Icon(Ic.Cerrar, "Borrar", Modifier.size(14.dp), tint = A.Suave) }
            else if (!enfocado) Row(Modifier.padding(end = 6.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                // el atajo, como una tecla
                for (t in listOf("Ctrl", "L")) Text(t, style = cuerpo(11, A.Tenue, FontWeight.SemiBold),
                    modifier = Modifier.clip(RoundedCornerShape(5.dp)).background(Color.White.copy(alpha = 0.07f)).padding(horizontal = 6.dp, vertical = 2.dp))
            }
        }
        // las búsquedas recientes, debajo (vacío y con el cursor dentro)
        val recientes = Busqueda.recientes
        if ((enfocado || sobreLista) && texto.isBlank() && recientes.isNotEmpty()) {
            Popup(alignment = Alignment.TopCenter, offset = IntOffset(0, with(LocalDensity.current) { 42.dp.roundToPx() }),
                properties = PopupProperties(focusable = false)) {
                val sobre = remember { MutableInteractionSource() }
                val h by sobre.collectIsHoveredAsState()
                LaunchedEffect(h) { sobreLista = h }
                Column(
                    Modifier.width(maxOf(anchoMinimoLista, 300.dp)).hoverable(sobre).shadow(24.dp, RoundedCornerShape(14.dp))
                        .clip(RoundedCornerShape(14.dp)).background(Color(0xFF1E1E21)).padding(vertical = 8.dp),
                ) {
                    Text("Búsquedas recientes", style = cuerpo(13, A.Rotulo, FontWeight.SemiBold), modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp))
                    for (q in recientes.take(8)) {
                        val e2 = remember { MutableInteractionSource() }
                        val h2 by e2.collectIsHoveredAsState()
                        Row(
                            Modifier.fillMaxWidth().background(if (h2) Color.White.copy(alpha = 0.06f) else Color.Transparent).hoverable(e2)
                                .clickable { sobreLista = false; buscar(q) }.padding(horizontal = 16.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Ic.Historial, null, Modifier.size(17.dp), tint = A.Suave)
                            Text(q, style = cuerpo(14, A.Texto), maxLines = 1, overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f).padding(horizontal = 12.dp))
                            Box(Modifier.size(24.dp).clip(CircleShape).clickable { Busqueda.olvidar(q) }, contentAlignment = Alignment.Center) {
                                Icon(Ic.Cerrar, "Quitar", Modifier.size(12.dp), tint = A.Tenue)
                            }
                        }
                    }
                }
            }
        }
    }
}

private val anchoMinimoLista = 300.dp

@Composable
private fun Redondo(icono: ImageVector, nombre: String, activo: Boolean, modifier: Modifier, alTocar: () -> Unit) {
    val encima = remember { MutableInteractionSource() }
    val hover by encima.collectIsHoveredAsState()
    Box(
        modifier.size(32.dp).clip(CircleShape).background(if (hover && activo) Color(0xFF2A2A2E) else Color(0xFF151517))
            .hoverable(encima).clickable(enabled = activo, onClick = alTocar),
        contentAlignment = Alignment.Center,
    ) { Icon(icono, nombre, Modifier.size(16.dp), tint = if (activo) A.Texto else A.Tenue) }
}

/** Un botón de la ventana (46 de ancho, de arriba abajo de la barra, como los de Windows). */
@Composable
private fun BotonVentana(modifier: Modifier, alTocar: () -> Unit, rojo: Boolean = false,
                         dibujo: androidx.compose.ui.graphics.drawscope.DrawScope.(Color) -> Unit) {
    val encima = remember { MutableInteractionSource() }
    val hover by encima.collectIsHoveredAsState()
    Box(
        modifier.width(46.dp).fillMaxHeight()
            .background(if (hover) (if (rojo) Color(0xFFC42B1C) else Color.White.copy(alpha = 0.08f)) else Color.Transparent)
            .hoverable(encima).clickable(interactionSource = encima, indication = null, onClick = alTocar),
    ) {
        Canvas(Modifier.size(46.dp)) { dibujo(if (hover) Color.White else Color(0xFFDDDDE0)) }
    }
}
