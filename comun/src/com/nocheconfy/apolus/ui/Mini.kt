// El minirreproductor del PC (el botón de la barra de abajo, al lado de «pantalla completa»): una ventanita aparte,
// siempre encima de las demás, con lo que suena y sus mandos. La ventana la pone el PC (pc/…/Mini.kt); aquí va lo de
// dentro. Baja, va en tira: la portada a la izquierda y los mandos al lado. Si la estiras hacia abajo, la portada la
// llena y los mandos quedan debajo, sobre el aura de su color.
package com.nocheconfy.apolus.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import com.nocheconfy.apolus.datos.Cancion
import com.nocheconfy.apolus.musica.EstadoMusica
import com.nocheconfy.apolus.musica.Mando
import com.nocheconfy.apolus.musica.Repetir

object MiniReproductor {
    /** Si está abierto: el botón de la barra lo abre y lo cierra (el PC pone o quita la ventana). */
    var abierto by mutableStateOf(false)

    /** Desde este alto (y [ANCHO_GRANDE] de ancho) la portada llena la ventana; más bajo, va en tira. */
    val ALTO_GRANDE = 200.dp
    val ANCHO_GRANDE = 220.dp

    /** Los tamaños al abrirlo por primera vez y al pulsar «Portada grande» o «Portada pequeña». */
    val TIRA = DpSize(380.dp, 112.dp)
    val GRANDE = DpSize(320.dp, 440.dp)
}

/**
 * Lo de dentro del minirreproductor. [arrastre]: mover la ventana al arrastrar donde no hay botones (lo pone el PC).
 * [alCambiarTam]: pasar a grande (true) o a tira (false); [alAbrirApolus]: volver a la ventana de siempre.
 */
@Composable
fun ContenidoMini(
    arrastre: Modifier = Modifier,
    alCambiarTam: (Boolean) -> Unit = {},
    alAbrirApolus: () -> Unit = {},
    alCerrar: () -> Unit = {},
) {
    val estado by Mando.estado.collectAsState()
    val c = estado.cancion
    val tinte by rememberTinte(c)
    RelojAura {
        BoxWithConstraints(Modifier.fillMaxSize().background(Color.Black).then(arrastre)) {
            val grande = maxHeight >= MiniReproductor.ALTO_GRANDE && maxWidth >= MiniReproductor.ANCHO_GRANDE
            val botones: @Composable (Boolean) -> Unit = { sobreFoto ->
                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    BotonMini(if (grande) Ic.Reducir else Ic.Ampliar, if (grande) "Portada pequeña" else "Portada grande", sobreFoto) {
                        alCambiarTam(!grande)
                    }
                    BotonMini(Ic.AbrirFuera, "Abrir Apolus", sobreFoto, alTocar = alAbrirApolus)
                    BotonMini(Ic.Cerrar, "Cerrar el minirreproductor", sobreFoto, alTocar = alCerrar)
                }
            }
            Aura(tinte, Modifier.fillMaxSize(), fuerza = if (grande) 0.8f else 0.95f)
            when {
                c == null -> Box(Modifier.fillMaxSize()) {
                    Text("No suena nada", style = cuerpo(13, A.Suave), modifier = Modifier.align(Alignment.Center))
                    Box(Modifier.align(Alignment.TopEnd).padding(8.dp)) { botones(false) }
                }
                grande -> MiniGrande(c, estado) { botones(true) }
                else -> MiniTira(c, estado, conTiempo = maxWidth >= 360.dp) { botones(false) }
            }
            // el borde fino (Windows 11 redondea la ventana con este mismo radio)
            Box(Modifier.matchParentSize().border(1.dp, Color.White.copy(alpha = 0.10f), RoundedCornerShape(8.dp)))
        }
    }
}

/** En tira: la portada a la izquierda, el título y los mandos al lado y el tiempo de punta a punta abajo. */
@Composable
private fun MiniTira(c: Cancion, estado: EstadoMusica, conTiempo: Boolean, botones: @Composable () -> Unit) {
    val pos by rememberPosicion(estado.sonando)
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.weight(1f).fillMaxWidth().padding(start = 10.dp, top = 10.dp, end = 8.dp)) {
            Fundido(c, Modifier.fillMaxHeight().aspectRatio(1f), clave = { it.id }) { s ->
                Portada(s, Modifier.fillMaxSize(), lado = 256, forma = esquinas(6))
            }
            Column(Modifier.weight(1f).fillMaxHeight().padding(start = 12.dp)) {
                Row(verticalAlignment = Alignment.Top) {
                    Relevo(c, Modifier.weight(1f).padding(top = 1.dp, end = 4.dp), clave = { it.id }) { s ->
                        Column {
                            Text(s.titulo, style = cuerpo(14, A.Texto, FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(s.artista, style = cuerpo(12, A.Suave), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    botones()
                }
                Spacer(Modifier.weight(1f))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconoBarra(Ic.Retroceder, "Anterior", tam = 18.dp) { Mando.anterior() }
                    BotonPlay(estado.sonando, 32.dp, Modifier.padding(horizontal = 4.dp)) { Mando.alternar() }
                    IconoBarra(Ic.Avanzar, "Siguiente", tam = 18.dp) { Mando.siguiente() }
                    Spacer(Modifier.weight(1f))
                    if (conTiempo) Text("${tiempo(pos)} / ${tiempo(estado.duracion)}", style = cuerpo(11, A.Suave), maxLines = 1)
                    BotonCorazon(c, alto = 34.dp, fondo = Color.Transparent)
                }
            }
        }
        BarraTiempo(estado, pos, Modifier.fillMaxWidth().padding(horizontal = 8.dp))
    }
}

/** En grande: la portada llena lo de arriba y se funde con el aura; debajo, el título, el tiempo y los mandos. */
@Composable
private fun MiniGrande(c: Cancion, estado: EstadoMusica, botones: @Composable () -> Unit) {
    val pos by rememberPosicion(estado.sonando)
    Column(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1f).fillMaxWidth()) {
            Fundido(
                c,
                Modifier.fillMaxSize().graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
                    drawContent()
                    drawRect(Brush.verticalGradient(0.5f to Color.Black, 1f to Color.Transparent), blendMode = BlendMode.DstIn)
                },
                clave = { it.id },
            ) { s -> Portada(s, Modifier.fillMaxSize(), lado = 640, forma = RectangleShape) }
            Box(Modifier.align(Alignment.TopEnd).padding(8.dp)) { botones() }
        }
        Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 10.dp, bottom = 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Relevo(c, Modifier.weight(1f), clave = { it.id }) { s ->
                    Column {
                        Text(s.titulo, style = titulo(19), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(s.artista, style = cuerpo(13, A.Suave), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                BotonCorazon(c, alto = 38.dp, fondo = Color.Transparent)
            }
            BarraTiempo(estado, pos, Modifier.fillMaxWidth().padding(top = 4.dp, end = 6.dp))
            Row(Modifier.fillMaxWidth().padding(end = 6.dp)) {
                Text(tiempo(pos), style = cuerpo(11, A.Suave))
                Spacer(Modifier.weight(1f))
                Text(tiempo(estado.duracion), style = cuerpo(11, A.Suave), textAlign = TextAlign.End)
            }
            Row(
                Modifier.fillMaxWidth().padding(top = 2.dp, end = 6.dp),
                horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically,
            ) {
                IconoBarra(Ic.Aleatorio, "Aleatorio", activo = estado.aleatorio) { Mando.aleatorio() }
                IconoBarra(Ic.Retroceder, "Anterior", tam = 20.dp) { Mando.anterior() }
                BotonPlay(estado.sonando, 44.dp) { Mando.alternar() }
                IconoBarra(Ic.Avanzar, "Siguiente", tam = 20.dp) { Mando.siguiente() }
                IconoBarra(if (estado.repetir == Repetir.UNA) Ic.RepetirUna else Ic.Repetir, "Repetir", activo = estado.repetir != Repetir.NO) {
                    Mando.repetir()
                }
            }
        }
    }
}

/** El tiempo: se toca o se arrastra para saltar. */
@Composable
private fun BarraTiempo(estado: EstadoMusica, pos: Long, modifier: Modifier) {
    val f = if (estado.duracion > 0) pos.toFloat() / estado.duracion else 0f
    BarraFina(f, modifier) { x -> if (estado.duracion > 0) Mando.saltar((x * estado.duracion).toLong()) }
}

/** Los botones de la esquina: grises (blancos al pasar el ratón); sobre la portada, en un círculo oscuro. */
@Composable
private fun BotonMini(icono: ImageVector, nombre: String, sobreFoto: Boolean, tam: Dp = 28.dp, alTocar: () -> Unit) {
    val toque = remember { MutableInteractionSource() }
    val encima by toque.collectIsHoveredAsState()
    val tinta by animateColorAsState(if (encima || sobreFoto) A.Texto else A.Suave, tween(160), label = "botonMini")
    val fondo = when {
        sobreFoto -> Color.Black.copy(alpha = if (encima) 0.6f else 0.38f)
        encima -> Color.White.copy(alpha = 0.1f)
        else -> Color.Transparent
    }
    Box(
        Modifier.size(tam).pulsable(hundir = 0.88f, crecer = 1.06f, toque = toque, alTocar = alTocar).clip(CircleShape).background(fondo),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icono, nombre, Modifier.size(15.dp), tint = tinta)
    }
}
