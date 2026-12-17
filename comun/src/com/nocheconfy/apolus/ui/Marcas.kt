// Las marcas pequeñas que van junto al artista en las listas, la cola y el reproductor:
//  - de dónde sale la canción: el círculo verde con la flecha (la has descargado de internet) o el disco duro (es un
//    archivo de tu móvil o de tu PC). Las que solo suenan por internet no llevan nada;
//  - «IA»: parece hecha con inteligencia artificial (ver datos/Ia.kt). Al tocarla en el reproductor dice por qué y deja
//    decir «No es IA».
package com.nocheconfy.apolus.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.nocheconfy.apolus.datos.Cancion
import com.nocheconfy.apolus.datos.Descargas
import com.nocheconfy.apolus.datos.EnRed
import com.nocheconfy.apolus.datos.Enlazadas
import com.nocheconfy.apolus.datos.Ia
import com.nocheconfy.apolus.datos.Op
import com.nocheconfy.apolus.plataforma.Dispositivo
import com.nocheconfy.apolus.plataforma.conDel
import com.nocheconfy.apolus.plataforma.conEl

/** El violeta de la etiqueta «IA». */
private val VioletaIa = Color(0xFFC4B5FD)

/** De dónde sale [c]: descargada, bajándose ahora, en tu aparato… o nada (solo por internet). */
enum class Origen { Descargada, Bajando, EnDisco, Nada }

@Composable
fun origenDe(c: Cancion): Pair<Origen, Float> {
    if (c.red != null) {
        val ids by EnRed.ids.collectAsState()
        if (c.archivo != null || c.id in ids) return Origen.Descargada to 1f
        val progreso by Descargas.progreso.collectAsState()
        progreso[c.id]?.let { return Origen.Bajando to it }
        return Origen.Nada to 0f
    }
    return if (Enlazadas.es(c)) Origen.Nada to 0f else Origen.EnDisco to 1f
}

/** La marca de origen de [c] (nada si solo suena por internet o si están apagadas en Ajustes). */
@Composable
fun MarcaOrigen(c: Cancion, modifier: Modifier = Modifier, tam: Dp = 14.dp) {
    if (!Op.marcasOrigen.v) return
    val (origen, cuanto) = origenDe(c)
    when (origen) {
        Origen.Descargada -> Box(modifier.size(tam).clip(CircleShape).background(A.VerdeVivo), contentAlignment = Alignment.Center) {
            Icon(Ic.FlechaAbajo, "Descargada", Modifier.size(tam * 0.72f), tint = Color.Black)
        }
        Origen.Bajando -> Canvas(modifier.size(tam)) {
            val g = 1.8.dp.toPx()
            val lado = Size(size.width - g, size.height - g)
            val o = Offset(g / 2, g / 2)
            drawArc(Color.White.copy(alpha = 0.18f), 0f, 360f, false, o, lado, style = Stroke(g))
            drawArc(A.VerdeVivo, -90f, 360f * cuanto.coerceAtLeast(0.06f), false, o, lado, style = Stroke(g, cap = StrokeCap.Round))
        }
        Origen.EnDisco -> Icon(Ic.DiscoDuro, "En ${Dispositivo.conEl}", modifier.size(tam + 1.dp), tint = A.Tenue)
        Origen.Nada -> {}
    }
}

/** Si [c] parece de IA (y la etiqueta está encendida): por qué; si no, null. Se vuelve a mirar al saberse algo nuevo. */
@Composable
fun iaDe(c: Cancion): Ia.Veredicto? {
    if (!Op.marcaIa.v) return null
    val cambios by Ia.cambios.collectAsState()
    return remember(c.id, c.artista, c.titulo, cambios, Op.noEsIa.v) { Ia.de(c) }
}

/** La etiqueta «IA»: pequeña en las listas; en el reproductor, más grande y se puede tocar. */
@Composable
fun EtiquetaIa(v: Ia.Veredicto, modifier: Modifier = Modifier, grande: Boolean = false) {
    Row(
        modifier.clip(RoundedCornerShape(if (grande) 7.dp else 5.dp)).background(VioletaIa.copy(alpha = 0.18f))
            .padding(horizontal = if (grande) 6.dp else 4.dp, vertical = if (grande) 2.dp else 1.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Ic.Chispa, null, Modifier.size(if (grande) 12.dp else 10.dp), tint = VioletaIa)
        Spacer(Modifier.width(3.dp))
        Text("IA", style = cuerpo(if (grande) 11 else 10, VioletaIa, FontWeight.Bold), maxLines = 1)
    }
}

/**
 * Lo que va delante del artista en una fila: la marca de origen y, si parece de IA, su etiqueta. No ocupa nada si no
 * hay ninguna.
 */
@Composable
fun MarcasFila(c: Cancion, modifier: Modifier = Modifier) {
    val ia = iaDe(c)
    val (origen, _) = origenDe(c)
    val conOrigen = Op.marcasOrigen.v && origen != Origen.Nada
    if (!conOrigen && ia == null) return
    Row(modifier.padding(end = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        if (conOrigen) MarcaOrigen(c)
        if (ia != null) EtiquetaIa(ia)
    }
}

/** En el reproductor: la etiqueta «IA» que, al tocarla, cuenta por qué y deja decir que no lo es. */
@Composable
fun EtiquetaIaReproductor(c: Cancion, modifier: Modifier = Modifier) {
    val ia = iaDe(c) ?: return
    var abierta by remember(c.id) { mutableStateOf(false) }
    EtiquetaIa(ia, modifier.clip(RoundedCornerShape(7.dp)).clickable { abierta = true }, grande = true)
    if (abierta) DialogoIa(c, ia) { abierta = false }
}

/** En Ajustes › Personalización (móvil y PC): las marcas de las listas y la etiqueta «IA». */
@Composable
fun AjustesMarcas() {
    Column {
        Text("Listas", style = titulo(30), modifier = Modifier.padding(start = 4.dp, top = 30.dp, bottom = 12.dp))
        Tarjeta {
            FilaSi(Ic.Descargar, A.VerdeVivo, "De dónde sale cada canción",
                "Junto al artista: el círculo verde, descargada; el disco, un archivo ${Dispositivo.conDel}", op = Op.marcasOrigen)
            FilaSi(Ic.Chispa, VioletaIa, "Etiqueta «IA»",
                "En las canciones que parecen hechas con inteligencia artificial: lo dice YouTube, su descripción o una lista abierta de artistas de IA",
                op = Op.marcaIa)
            val quitados = if (Op.noEsIa.v.isBlank()) 0 else Ia.cuantosPermitidos
            if (quitados > 0) FilaIr(Ic.Repetir, A.Suave, "Volver a marcar a todos",
                "Los artistas que quitaste con «No es IA»", valor = "$quitados", flecha = false, habilitada = Op.marcaIa.v) {
                Ia.olvidarPermitidos()
                Avisos.decir("Listo: se vuelven a marcar todos")
            }
        }
    }
}

@Composable
private fun DialogoIa(c: Cancion, v: Ia.Veredicto, cerrar: () -> Unit) {
    val porque = when (v.motivo) {
        Ia.Motivo.YouTube -> "YouTube la marca como «${v.texto}» (lo dice quien la sube, o YouTube)."
        Ia.Motivo.Descripcion -> "En su descripción o en su título pone «${v.texto}»."
        Ia.Motivo.Lista -> "${v.texto} está en la lista abierta de artistas de IA que mantiene la comunidad " +
            "(spotify-ai-blocker). Va por nombres, así que puede fallar si un artista de verdad se llama igual."
    }
    Dialog(onDismissRequest = cerrar) {
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(30.dp)).background(Color(0xFF1E1E21)).padding(22.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Ic.Chispa, null, Modifier.size(22.dp), tint = VioletaIa)
                Text("Parece hecha con IA", style = titulo(22), modifier = Modifier.padding(start = 10.dp))
            }
            Text(porque, style = cuerpo(15, A.Suave), modifier = Modifier.padding(top = 10.dp))
            Text("Si sabes que no lo es, quítale la etiqueta a ${c.artistaPrincipal}: no se le volverá a poner.",
                style = cuerpo(13, A.Tenue), modifier = Modifier.padding(top = 8.dp, bottom = 20.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.weight(1f).height(50.dp).clip(CircleShape).background(Color(0xFF2E2E32)).clickable(onClick = cerrar),
                    contentAlignment = Alignment.Center) { Text("Vale", style = cuerpo(15, A.Texto, FontWeight.SemiBold)) }
                Box(Modifier.weight(1f).height(50.dp).clip(CircleShape).background(VioletaIa).clickable {
                    Ia.noEs(c)
                    Avisos.decir("Hecho: ${c.artistaPrincipal} ya no se marca como IA")
                    cerrar()
                }, contentAlignment = Alignment.Center) { Text("No es IA", style = cuerpo(15, Color.Black, FontWeight.SemiBold)) }
            }
        }
    }
}
