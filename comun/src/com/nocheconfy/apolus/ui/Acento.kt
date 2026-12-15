// El acento de Apolus (Ajustes › Personalización): el color de lo que importa (reproducir, lo elegido, lo que suena y
// los rótulos). Por defecto el dorado del laurel; también plata (la del icono de cromo), blanco (el Apolus de antes),
// unos cuantos colores y «De la portada», que cambia con cada canción.
package com.nocheconfy.apolus.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.nocheconfy.apolus.datos.Op

/** El bloque «Acento» de Personalización: una fila de muestras redondas; la elegida, con su anillo. */
@Composable
fun BloqueAcento(fondo: Color) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(fondo).padding(vertical = 20.dp)) {
        Row(Modifier.padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Acento", style = cuerpo(16, A.Texto, FontWeight.SemiBold))
                Text("El color de reproducir, de lo elegido y de lo que suena", style = cuerpo(13, A.Suave))
            }
            // una muestra de cómo queda
            BotonPastilla("Reproducir", Ic.Play) {}
        }
        LazyRow(
            Modifier.padding(top = 16.dp), contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            items(ACENTOS) { (k, nombre) ->
                val si = Op.acento.v == k
                Column(
                    Modifier.width(64.dp).pulsable(hundir = 0.92f) { Op.acento.poner(k) },
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(
                        Modifier.size(46.dp).border(if (si) 2.dp else 0.dp, if (si) Color.White else Color.Transparent, CircleShape)
                            .padding(5.dp).clip(CircleShape).background(muestra(k)),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (si) Icon(Ic.Visto, null, Modifier.size(18.dp), tint = sobreAcento(acentoDe(k)))
                    }
                    Text(nombre, style = cuerpo(12, if (si) A.Texto else A.Suave, if (si) FontWeight.SemiBold else FontWeight.Normal),
                        textAlign = TextAlign.Center, maxLines = 2, modifier = Modifier.padding(top = 6.dp))
                }
            }
        }
    }
}

/** El círculo de cada acento: la plata con su brillo de cromo y «De la portada» con varios colores. */
private fun muestra(k: String): Brush = when (k) {
    "plata" -> Brush.linearGradient(listOf(Color(0xFFF4F6F9), Color(0xFF9DA3AD), Color(0xFFE9ECF1), Color(0xFF6F7580)))
    "oro" -> Brush.linearGradient(listOf(Color(0xFFF6DE9A), Color(0xFFE9C46A), Color(0xFFB98F35)))
    "portada" -> Brush.sweepGradient(listOf(Color(0xFFFF8FAB), Color(0xFFE9C46A), Color(0xFF7EE2A8), Color(0xFF8EC5FF), Color(0xFFC4AAFF), Color(0xFFFF8FAB)))
    else -> androidx.compose.ui.graphics.SolidColor(acentoDe(k))
}
