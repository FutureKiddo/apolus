// Filas de tarjetas que se mueven de lado, como las de Netflix: el nombre a la izquierda y dos flechas a la derecha que
// pasan una «página» (lo que cabe a la vista), con un deslizamiento suave; también se arrastran con el dedo o la rueda.
// Las usa Buscar antes de escribir («Porque escuchaste», «En tendencia en», «Descubre más de»).
package com.nocheconfy.apolus.ui

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.layout
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nocheconfy.apolus.datos.Cancion
import com.nocheconfy.apolus.musica.EstadoMusica
import com.nocheconfy.apolus.musica.Mando
import kotlinx.coroutines.launch

/** Ensancha lo de dentro [lado] por cada lado: para que una fila llegue al borde aunque la lista tenga margen. */
fun Modifier.sangrar(lado: Dp): Modifier = if (lado == 0.dp) this else layout { medible, limites ->
    val extra = (lado * 2).roundToPx()
    val p = medible.measure(limites.copy(minWidth = limites.minWidth + extra, maxWidth = limites.maxWidth + extra))
    layout(limites.maxWidth, p.height) { p.place(-lado.roundToPx(), 0) }
}

@Composable
fun FilaDeCanciones(
    kicker: String, titulo: String, canciones: List<Cancion>, nav: Navegacion, estado: EstadoMusica,
    circular: Boolean = false, sangria: Dp = 0.dp,
) {
    val lista = rememberLazyListState()
    SeguirAlPrincipio(lista, canciones.firstOrNull()?.id)
    val ambito = rememberCoroutineScope()
    fun pasar(sentido: Int) = ambito.launch {
        val paso = lista.layoutInfo.viewportSize.width * 0.82f
        lista.animateScrollBy(sentido * paso, tween(520, easing = Cruce))
    }
    Column(Modifier.fillMaxWidth().sangrar(sangria).padding(top = 28.dp)) {
        Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 14.dp), verticalAlignment = Alignment.Bottom) {
            Column(Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).clickable { nav.abrir(Pagina.Lista(kicker, titulo, canciones, circular)) }) {
                Text(kicker, style = cuerpo(13, A.Tenue), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(titulo, style = titulo(23), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Flecha(Ic.Atras, "Anteriores", lista.canScrollBackward) { pasar(-1) }
            Spacer(Modifier.width(8.dp))
            Flecha(Ic.Derecha, "Siguientes", lista.canScrollForward) { pasar(1) }
        }
        LazyRow(
            Modifier.padding(top = 14.dp), state = lista,
            contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            itemsIndexed(canciones, key = { _, c -> c.id }) { i, c ->
                TarjetaCancion(c, estado.cancion?.id == c.id, estado.sonando) { Mando.tocar(canciones, i, nombre = "$kicker $titulo") }
            }
        }
    }
}

/** El sitio de una fila que aún se está haciendo: su nombre y tarjetas vacías que laten despacio. */
@Composable
fun FilaCargando(kicker: String, titulo: String, sangria: Dp = 0.dp) {
    val latido by rememberInfiniteTransition(label = "cargando").animateFloat(
        0.05f, 0.11f, infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "latido",
    )
    Column(Modifier.fillMaxWidth().sangrar(sangria).padding(top = 28.dp)) {
        Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 14.dp), verticalAlignment = Alignment.Bottom) {
            Column(Modifier.weight(1f)) {
                Text(kicker, style = cuerpo(13, A.Tenue), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(titulo, style = titulo(23), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Flecha(Ic.Atras, "Anteriores", false) {}
            Spacer(Modifier.width(8.dp))
            Flecha(Ic.Derecha, "Siguientes", false) {}
        }
        Row(Modifier.padding(start = 20.dp, top = 14.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            repeat(8) {
                Column(Modifier.width(148.dp)) {
                    Box(Modifier.size(148.dp).clip(esquinas(20)).background(Color.White.copy(alpha = latido)))
                    Box(Modifier.padding(top = 10.dp).width(110.dp).height(12.dp).clip(CircleShape).background(Color.White.copy(alpha = latido)))
                    Box(Modifier.padding(top = 7.dp).width(70.dp).height(10.dp).clip(CircleShape).background(Color.White.copy(alpha = latido * 0.7f)))
                }
            }
        }
    }
}

/** Una flecha de la fila: redonda y de cristal; apagada (y sin hacer nada) cuando ya no hay más hacia ese lado. */
@Composable
private fun Flecha(icono: ImageVector, nombre: String, puede: Boolean, alTocar: () -> Unit) {
    val opacidad by animateFloatAsState(if (puede) 1f else 0.32f, tween(180), label = "flecha")
    Box(
        Modifier.size(34.dp).alpha(opacidad).pulsable(hundir = 0.88f, crecer = 1.06f, alTocar = { if (puede) alTocar() })
            .clip(CircleShape).background(A.VidrioFuerte),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icono, nombre, Modifier.size(16.dp), tint = A.Texto)
    }
}
