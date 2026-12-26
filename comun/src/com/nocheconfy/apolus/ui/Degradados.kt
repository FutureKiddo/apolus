package com.nocheconfy.apolus.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

// Los degradados de las páginas (mirando cómo lo hace Spotify, sin copiarlo): el color de la portada, apagado para que
// no chille, que baja largo y sin escalones por detrás del nombre, los botones y las primeras canciones; una barra que
// se queda arriba al bajar, con el nombre y el play; y un fundido abajo, detrás del mini reproductor y la barra.

// ---------------------------------------------------------------- el tono

/** Tono, saturación y brillo (HSV) de [c]. */
private fun hsv(c: Color): Triple<Float, Float, Float> {
    val r = c.red
    val g = c.green
    val b = c.blue
    val max = maxOf(r, g, b)
    val d = max - minOf(r, g, b)
    var h = when {
        d == 0f -> 0f
        max == r -> 60f * (((g - b) / d) % 6f)
        max == g -> 60f * ((b - r) / d + 2f)
        else -> 60f * ((r - g) / d + 4f)
    }
    if (h < 0f) h += 360f
    return Triple(h, if (max == 0f) 0f else d / max, max)
}

/**
 * El color de la cabecera de una página: el de su portada, pero ni chillón ni negro (saturación media, brillo medio
 * bajo). Una portada gris o negra da un gris, no un color inventado.
 */
fun tonoPagina(c: Color): Color {
    val (h, s, v) = hsv(c)
    val sat = if (s < 0.12f) s else s.coerceIn(0.3f, 0.62f)
    return Color.hsv(h, sat, v.coerceIn(0.3f, 0.5f))
}

/** El fondo del mini reproductor: el tono de la portada, algo más oscuro (para leer el blanco encima). */
fun tonoMini(c: Color): Color = lerp(tonoPagina(c), Color.Black, 0.24f)

// ---------------------------------------------------------------- el velo

/**
 * El velo de una cabecera: [tono] lleno arriba y nada abajo, con una curva suave (sin la «raya» de un degradado de dos
 * colores). De [y0] a [y1]; [fuerza] lo apaga entero.
 */
fun veloBrush(tono: Color, y0: Float = 0f, y1: Float = Float.POSITIVE_INFINITY, fuerza: Float = 1f): Brush {
    val paradas = Array(12) { i ->
        val t = i / 11f
        val u = 1f - t
        t to tono.copy(alpha = fuerza * u * u * (3f - 2f * u))
    }
    return Brush.verticalGradient(*paradas, startY = y0, endY = y1)
}

/** El velo de arriba de un álbum o un artista («Color de portada»), en su caja. */
fun veloTinte(tinte: Color): Brush = veloBrush(tonoPagina(tinte))

/**
 * Pinta el velo de [tono] desde [desde] (arriba de la caja) hasta [extra] por DEBAJO de la caja: así sigue bajando por
 * detrás de los botones y las primeras canciones, como una sola luz y no una caja de color.
 */
fun Modifier.veloPagina(tono: Color, extra: Dp = 220.dp, desde: Dp = 0.dp, fuerza: Float = 1f): Modifier = drawBehind {
    val y0 = desde.toPx()
    val y1 = size.height + extra.toPx()
    if (y1 > y0) drawRect(veloBrush(tono, y0, y1, fuerza), topLeft = Offset(0f, y0), size = Size(size.width, y1 - y0))
}

// ---------------------------------------------------------------- la barra que se queda arriba

/** Dónde acaba (en la ventana) el nombre grande de la página: la barra de arriba sale cuando se esconde por debajo de ella. */
class MarcaTitulo {
    var abajo by mutableFloatStateOf(Float.NaN)
}

val LocalMarcaTitulo = compositionLocalOf<MarcaTitulo?> { null }

/** Apunta dónde está el nombre grande (para [PaginaConBarra]); fuera de una, no hace nada. */
fun Modifier.marcaTitulo(m: MarcaTitulo?): Modifier =
    if (m == null) this else onGloballyPositioned { m.abajo = it.boundsInRoot().bottom }

/**
 * Una página que baja (lista, álbum, artista) con la barra de Spotify: al pasar el nombre grande por debajo de ella, la
 * barra se llena del [tono] de la página y enseña el nombre, el botón de volver y el play. [contenido] recibe el estado
 * de su lista (para dárselo a su `LazyColumn`).
 */
@Composable
fun PaginaConBarra(
    titulo: String, tono: Color, nav: Navegacion, alReproducir: (() -> Unit)?,
    contenido: @Composable (LazyListState) -> Unit,
) {
    val lista = rememberLazyListState()
    val marca = remember { MarcaTitulo() }
    var arriba by remember { mutableFloatStateOf(0f) }
    Box(Modifier.fillMaxSize().onGloballyPositioned { arriba = it.boundsInRoot().top }) {
        CompositionLocalProvider(LocalMarcaTitulo provides marca) { contenido(lista) }
        BarraFija(lista, marca, arriba, titulo, tono, nav, alReproducir)
    }
}

@Composable
private fun BarraFija(
    lista: LazyListState, marca: MarcaTitulo, arriba: Float, titulo: String, tono: Color, nav: Navegacion,
    alReproducir: (() -> Unit)?,
) {
    val d = LocalDensity.current
    val escritorio = LocalEscritorio.current
    val alto = if (escritorio) 64.dp else 58.dp
    val barraAbajo = arriba + WindowInsets.statusBars.getTop(d) + with(d) { alto.toPx() }
    val rango = with(d) { 110.dp.toPx() }
    // el fondo se llena mientras el nombre se acerca; el nombre pequeño entra cuando el grande se ha ido
    val fondoF by remember(barraAbajo) {
        derivedStateOf {
            when {
                lista.firstVisibleItemIndex > 0 -> 1f
                marca.abajo.isNaN() -> 0f
                else -> ((barraAbajo + rango - marca.abajo) / rango).coerceIn(0f, 1f)
            }
        }
    }
    val nombreF by remember(barraAbajo) {
        derivedStateOf {
            when {
                lista.firstVisibleItemIndex > 0 -> 1f
                marca.abajo.isNaN() -> 0f
                else -> ((barraAbajo + rango * 0.15f - marca.abajo) / (rango * 0.4f)).coerceIn(0f, 1f)
            }
        }
    }
    if (fondoF <= 0.001f) return
    val color = lerp(tono, Color.Black, 0.3f)
    Box(
        Modifier.fillMaxWidth().graphicsLayer { alpha = fondoF }.background(color)
            .statusBarsPadding().height(alto),
    ) {
        Row(
            Modifier.fillMaxSize().padding(start = if (escritorio) 18.dp else 8.dp, end = if (escritorio) 22.dp else 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (nav.pila.isNotEmpty()) BotonIcono(Ic.Atras, "Volver", tam = 42.dp, iconoTam = 20.dp, fondo = Color.Transparent) {
                nav.pila.removeAt(nav.pila.lastIndex)
            }
            Text(
                titulo, style = titulo(if (escritorio) 22 else 19), maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(start = 8.dp, end = 12.dp).graphicsLayer {
                    alpha = nombreF
                    translationY = (1f - nombreF) * 10.dp.toPx()
                },
            )
            if (alReproducir != null) BotonPlay(
                false, if (escritorio) 44.dp else 42.dp,
                Modifier.graphicsLayer {
                    alpha = nombreF
                    scaleX = 0.7f + 0.3f * nombreF
                    scaleY = 0.7f + 0.3f * nombreF
                },
                alTocar = alReproducir,
            )
        }
    }
}

// ---------------------------------------------------------------- el fundido de abajo

/**
 * Detrás del mini reproductor y de la barra de secciones (en el móvil): la lista se apaga hacia abajo en vez de verse
 * cortada entre los dos y por debajo de la barra.
 */
@Composable
fun FundidoAbajo(alto: Dp, modifier: Modifier = Modifier) {
    Box(
        modifier.fillMaxWidth().height(alto).background(
            Brush.verticalGradient(
                0f to Color.Transparent, 0.35f to A.Negro.copy(alpha = 0.5f), 0.7f to A.Negro.copy(alpha = 0.84f),
                1f to A.Negro.copy(alpha = 0.95f),
            ),
        ),
    )
}

// ---------------------------------------------------------------- «Explorar» (Buscar)

/** El color de la tarjeta [i] de «Explorar»: tonos repartidos (ángulo de oro) para que dos vecinas no se parezcan. */
fun colorExplorar(i: Int): Color = Color.hsv((i * 137.508f + 12f) % 360f, 0.66f, 0.66f)

/** El dibujo de una onda (un género), por lo que suena. */
fun iconoOnda(nombre: String): androidx.compose.ui.graphics.vector.ImageVector {
    val n = nombre.lowercase()
    return when {
        listOf("trap", "rap", "drill", "hip hop", "phonk").any { it in n } -> Ic.Rayo
        listOf("regu", "cumbia", "bachata", "salsa", "afro", "funk").any { it in n } -> Ic.Llama
        listOf("house", "techno", "electr").any { it in n } -> Ic.Ola
        listOf("jazz", "soul", "r&b", "lo-fi", "clás").any { it in n } -> Ic.Luna
        listOf("rock", "metal", "punk", "indie").any { it in n } -> Ic.Disco
        "flamenco" in n -> Ic.Corazon
        "corridos" in n -> Ic.Nota
        else -> Ic.Estrella
    }
}

/**
 * Una tarjeta de «Explorar»: su color en degradado, el nombre arriba y, abajo a la derecha, una «carátula» inclinada con
 * su dibujo que se sale por el borde (la idea de las categorías de Spotify, con lo nuestro).
 */
@Composable
fun TarjetaExplorar(nombre: String, i: Int, modifier: Modifier = Modifier, alTocar: () -> Unit) {
    val color = colorExplorar(i)
    Box(
        modifier.aspectRatio(1.72f).pulsable(hundir = 0.96f, crecer = 1.02f, alTocar = alTocar).clip(esquinas(14))
            .background(Brush.linearGradient(listOf(lerp(color, Color.White, 0.06f), lerp(color, Color.Black, 0.38f)))),
    ) {
        Box(
            Modifier.align(Alignment.BottomEnd).offset(x = 14.dp, y = 8.dp).size(74.dp).rotate(24f)
                .shadow(10.dp, esquinas(10)).clip(esquinas(10))
                .background(Brush.linearGradient(listOf(lerp(color, Color.White, 0.42f), lerp(color, Color.Black, 0.12f)))),
            contentAlignment = Alignment.Center,
        ) { Icon(iconoOnda(nombre), null, Modifier.size(34.dp), tint = Color.White.copy(alpha = 0.92f)) }
        Text(
            nombre, style = titulo(18), maxLines = 2, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = 12.dp, top = 11.dp, end = 34.dp),
        )
    }
}
