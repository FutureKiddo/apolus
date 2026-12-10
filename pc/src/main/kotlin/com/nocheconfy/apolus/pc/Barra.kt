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
        // el centro: el buscador (lleva a Buscar)
        val encima = remember { MutableInteractionSource() }
        val hover by encima.collectIsHoveredAsState()
        Row(
            Modifier.align(Alignment.Center).width(anchoBuscador).height(34.dp).pulsable("buscar")
                .clip(CircleShape).background(if (hover) Color(0xFF2A2A2E) else Color(0xFF1F1F22)).hoverable(encima)
                .clickable { nav.reproductor = false; nav.ir(Seccion.Buscar) }.padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Ic.Lupa, null, Modifier.size(16.dp), tint = A.Suave)
            Text("¿Qué quieres escuchar?", style = cuerpo(14, A.Tenue), modifier = Modifier.padding(start = 10.dp), maxLines = 1)
        }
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
