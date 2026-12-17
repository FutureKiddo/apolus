// El reproductor del móvil de pie con «a los lados»: el recuadro de la portada es un carrusel. Deslizándolo a los lados
// pasa a la letra y a la cola, y luego otra vez a la portada (en bucle, hacia los dos lados), y solo cambia ese recuadro:
// el título, la barra y los mandos se quedan donde están. Debajo, unos puntos dicen en cuál estás.
//
// Tocando la portada salen encima sus opciones (ir al artista o al álbum, guardarla, personalizar la letra, el sonido…),
// también con «arriba y abajo».
package com.nocheconfy.apolus.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nocheconfy.apolus.datos.Biblioteca
import com.nocheconfy.apolus.datos.Cancion
import com.nocheconfy.apolus.datos.Descargas
import com.nocheconfy.apolus.datos.EnRed
import com.nocheconfy.apolus.musica.Mando
import com.nocheconfy.apolus.plataforma.Atras
import com.nocheconfy.apolus.plataforma.Dispositivo
import com.nocheconfy.apolus.plataforma.LocalContexto
import com.nocheconfy.apolus.plataforma.conDel
import com.nocheconfy.apolus.plataforma.conEl
import com.nocheconfy.apolus.plataforma.desenfoqueReal
import kotlinx.coroutines.launch
import kotlin.math.abs

/** Páginas del carrusel: muchas y empezando por el medio, para que dé la vuelta sin fin (la página n es la n % 3). */
private const val TOTAL = 3 * 2000
private const val INICIO = 3 * 1000

/** Para las capturas: en qué página empieza el carrusel (0 portada, 1 letra, 2 cola), a medio deslizar y con las opciones abiertas. */
internal object CarruselDePrueba {
    var pagina = 0
    var fraccion = 0f
    var opciones = false
}

@Composable
internal fun rememberCarrusel(): PagerState =
    rememberPagerState(INICIO + CarruselDePrueba.pagina, CarruselDePrueba.fraccion) { TOTAL }

/** A la página [i] (0 portada, 1 letra, 2 cola) por el camino más corto (de la cola a la portada, hacia delante). */
internal suspend fun PagerState.irA(i: Int) {
    val ahora = currentPage
    val d = ((i - ahora % 3) % 3 + 3) % 3
    animateScrollToPage(ahora + if (d == 2) -1 else d)
}

/** Lo lejos que está [a] de [b] dando la vuelta (0 a 1,5). */
private fun distancia(a: Float, b: Float): Float {
    var x = (a - b) % 3f
    if (x < 0f) x += 3f
    return minOf(x, 3f - x)
}

/**
 * El recuadro de la portada que se desliza a los lados: portada, letra, cola, portada… [ancho] y [alto]: el sitio que
 * tiene (el recuadro es cuadrado, con margen, y debajo van los puntos).
 */
@Composable
internal fun CarruselPortada(s: Sonando, estado: PagerState, escala: Float, ancho: Dp, alto: Dp) {
    val lado = minOf(ancho - 56.dp, alto - 46.dp).coerceAtLeast(120.dp)
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        HorizontalPager(estado, Modifier.weight(1f).fillMaxWidth()) { n ->
            Box(
                Modifier.fillMaxSize().graphicsLayer {
                    // la que se va se encoge y se apaga un poco (y la que llega, al revés)
                    val o = abs(estado.currentPage - n + estado.currentPageOffsetFraction).coerceAtMost(1f)
                    scaleX = 1f - 0.08f * o
                    scaleY = scaleX
                    alpha = 1f - 0.35f * o
                },
                contentAlignment = Alignment.Center,
            ) {
                when (n % 3) {
                    0 -> PortadaConOpciones(s, lado, escala, estado)
                    1 -> PaginaLetra(s, lado)
                    else -> PaginaCola(s, lado)
                }
            }
        }
        Puntos(estado, Modifier.padding(bottom = 4.dp))
    }
}

/** Los tres puntos de debajo (el de la página que ves, alargado; van con el dedo). Tocando uno, se va a esa. */
@Composable
private fun Puntos(estado: PagerState, modifier: Modifier = Modifier) {
    val alcance = rememberCoroutineScope()
    Row(modifier.height(22.dp), verticalAlignment = Alignment.CenterVertically) {
        for (i in 0..2) {
            val luz by remember(estado) {
                derivedStateOf { (1f - distancia(estado.currentPage + estado.currentPageOffsetFraction, i.toFloat())).coerceIn(0f, 1f) }
            }
            Box(
                Modifier.size(28.dp, 22.dp).clickable(remember { MutableInteractionSource() }, null) { alcance.launch { estado.irA(i) } },
                contentAlignment = Alignment.Center,
            ) {
                Box(Modifier.size(6.dp + 12.dp * luz, 6.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.3f + 0.6f * luz)))
            }
        }
    }
}

/** El fondo de la letra y la cola en el recuadro: del color de la portada, muy oscuro. */
private fun fondoRecuadro(tinte: Color) = Brush.verticalGradient(
    listOf(lerp(tinte, Color.Black, 0.5f).copy(alpha = 0.94f), lerp(tinte, Color.Black, 0.8f).copy(alpha = 0.96f))
)

/**
 * La portada, con su halo; tocándola salen encima sus opciones. [estado]: el carrusel en el que va, si va en uno (al
 * deslizar a otra página, las opciones se cierran).
 */
@Composable
internal fun PortadaConOpciones(s: Sonando, lado: Dp, escala: Float, estado: PagerState? = null) {
    var abiertas by remember { mutableStateOf(CarruselDePrueba.opciones && !s.previa) }
    Atras(abiertas) { abiertas = false }
    if (estado != null) LaunchedEffect(estado.currentPage) { if (estado.currentPage % 3 != 0) abiertas = false }
    val forma = esquinas(26)
    val nublado by animateDpAsState(if (abiertas) 20.dp else 0.dp, tween(260), label = "nublado")
    Box(
        Modifier.size(lado).graphicsLayer { scaleX = escala; scaleY = escala }
            .shadow(34.dp, forma, ambientColor = s.tinte, spotColor = s.tinte)
    ) {
        Portada(
            s.c,
            Modifier.fillMaxSize()
                .then(if (desenfoqueReal && nublado > 0.dp) Modifier.blur(nublado, BlurredEdgeTreatment(forma)) else Modifier)
                .clickable(remember { MutableInteractionSource() }, null, enabled = !s.previa) { abiertas = true },
            lado = 720, forma = forma,
        )
        AnimatedVisibility(abiertas, Modifier.matchParentSize(), enter = fadeIn(tween(220)), exit = fadeOut(tween(180))) {
            OpcionesPortada(s, forma) { abiertas = false }
        }
    }
}

/** El álbum de la canción en tu biblioteca, si tiene más de una (las de internet, no). */
internal fun albumDe(c: Cancion, todas: List<Cancion>) =
    if (c.red != null || c.album.isBlank()) null
    else Biblioteca.albumes(todas.filter { it.albumId == c.albumId }).firstOrNull()?.takeIf { it.canciones.size > 1 }

private class Opcion(val icono: ImageVector, val texto: String, val activa: Boolean = false, val alTocar: () -> Unit)

/** Las opciones encima de la portada, en botones redondos de tres en tres (tocando fuera, se cierran). */
@Composable
private fun OpcionesPortada(s: Sonando, forma: Shape, alCerrar: () -> Unit) {
    val c = s.c
    val nav = s.nav
    val ctx = LocalContexto.current
    val alcance = rememberCoroutineScope()
    val todas by Biblioteca.canciones.collectAsState()
    val album = remember(c.id, todas) { albumDe(c, todas) }
    val progreso by Descargas.progreso.collectAsState()
    val guardadas by EnRed.guardadas.collectAsState()
    val guardada = guardadas.firstOrNull { it.id == c.id }
    val bajando = progreso[c.id]
    var quitar by remember { mutableStateOf(false) }
    val en = Dispositivo.conEl
    val opciones = buildList {
        add(Opcion(Ic.Persona, "Artista") { alCerrar(); irAlArtista(s) })
        if (album != null) add(Opcion(Ic.Disco, "Álbum") {
            alCerrar()
            nav.reproductor = false
            nav.abrir(Pagina.Lista(album.artista, album.titulo, album.canciones))
        })
        if (c.red != null && com.nocheconfy.apolus.red.Red.disponible) add(
            when {
                guardada != null -> Opcion(Ic.Hecho, "Guardada", activa = true) { quitar = true }
                bajando != null -> Opcion(Ic.Descargar, "${(bajando * 100).toInt()} %") {}
                else -> Opcion(Ic.Descargar, "Guardar") {
                    Descargas.guardar(ctx, c)
                    Avisos.decir("Guardando «${c.titulo}» en $en…")
                }
            }
        )
        add(Opcion(Ic.Paleta, "Personalizar letra") { alCerrar(); nav.vista = Vista.Letra; nav.personalizar = true })
        add(Opcion(Ic.Laboratorio, "Sonido") {
            alCerrar()
            nav.reproductor = false
            if (nav.pila.lastOrNull() != Pagina.Sonido) nav.abrir(Pagina.Sonido)
        })
        if (size < 5) add(Opcion(Ic.Estilos, "Estilo") { alCerrar(); nav.vista = Vista.Estilos })
        add(Opcion(Ic.Mas, "Más") { alCerrar(); nav.menu = true })
    }
    Box(
        Modifier.fillMaxSize().clip(forma).background(Color.Black.copy(alpha = 0.5f))
            .clickable(remember { MutableInteractionSource() }, null, onClick = alCerrar),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            for (fila in opciones.chunked(3)) {
                Row(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.Top) {
                    for (o in fila) BotonOpcion(o)
                }
            }
        }
    }
    if (quitar && guardada != null) {
        Confirmar(
            "¿Quitarla ${Dispositivo.conDel}?",
            "«${c.titulo}» deja de ocupar espacio y sale de tu Biblioteca. La puedes seguir escuchando por internet.",
            "Quitar", { quitar = false },
        ) {
            quitar = false
            alcance.launch { Descargas.borrar(ctx, guardada) }
        }
    }
}

@Composable
private fun BotonOpcion(o: Opcion) {
    Column(
        Modifier.width(88.dp).pulsable(hundir = 0.92f, alTocar = o.alTocar).padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.size(54.dp).clip(CircleShape).background(if (o.activa) Color.White else Color.White.copy(alpha = 0.18f)),
            contentAlignment = Alignment.Center,
        ) { Icon(o.icono, null, Modifier.size(23.dp), tint = if (o.activa) Color.Black else Color.White) }
        Text(
            o.texto, style = cuerpo(12, Color.White, FontWeight.Medium), textAlign = TextAlign.Center, maxLines = 2,
            modifier = Modifier.padding(top = 6.dp),
        )
    }
}

/** La letra en el recuadro: la línea que suena, encendiéndose (tocando una, salta ahí); arriba, para verla en grande. */
@Composable
private fun PaginaLetra(s: Sonando, lado: Dp) {
    val c = s.c
    val l = (s.letra as? EstadoLetra.Lista)?.letra
    val pos = rememberPosicionFina(s.estado.sonando)
    val paleta by rememberPaleta(c, s.tinte)
    val forma = esquinas(26)
    Box(Modifier.size(lado).shadow(26.dp, forma, ambientColor = s.tinte, spotColor = s.tinte).clip(forma).background(fondoRecuadro(s.tinte))) {
        when {
            s.letra is EstadoLetra.Buscando -> Vacio("Buscando la letra…", Modifier.align(Alignment.Center))
            l == null -> Vacio("No hay letra para esta canción", Modifier.align(Alignment.Center))
            else -> {
                val desfase = desfaseDe(c)
                val d = LocalDensity.current
                // la letra de siempre (con tu tipo de letra, sus colores…), más pequeña para que quepa en el recuadro
                CompositionLocalProvider(LocalDensity provides Density(d.density, d.fontScale * 0.66f)) {
                    Lineas(l, pos, desfase, false, s.tinte, paleta, desplazable = !l.sincronizada) { linea -> Mando.saltar(linea.t + desfase) }
                }
            }
        }
        BotonIcono(
            Ic.Ampliar, "Ver la letra en grande", Modifier.align(Alignment.TopEnd).padding(10.dp), tam = 34.dp, iconoTam = 15.dp,
            fondo = Color.White.copy(alpha = 0.12f),
        ) { s.nav.vista = Vista.Letra }
    }
}

/** La cola en el recuadro: lo que viene (tocando una, suena). Para ordenarla, la cola en grande (arriba). */
@Composable
private fun PaginaCola(s: Sonando, lado: Dp) {
    val sig = s.estado.siguientes
    val forma = esquinas(26)
    Column(Modifier.size(lado).shadow(26.dp, forma, ambientColor = s.tinte, spotColor = s.tinte).clip(forma).background(fondoRecuadro(s.tinte))) {
        Row(Modifier.fillMaxWidth().padding(start = 18.dp, end = 10.dp, top = 12.dp, bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(end = 8.dp)) {
                Text("A continuación", style = titulo(18), maxLines = 1)
                Text(
                    if (sig.isEmpty()) "Nada más en la cola"
                    else "${sig.size} ${if (sig.size == 1) "canción" else "canciones"} · ${s.estado.desde.ifBlank { "tu música" }}",
                    style = cuerpo(12, A.Suave), maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
            BotonIcono(Ic.Ampliar, "Ver la cola en grande", tam = 34.dp, iconoTam = 15.dp, fondo = Color.White.copy(alpha = 0.12f)) {
                s.nav.vista = Vista.Cola
            }
        }
        if (sig.isEmpty()) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) { Vacio("Después de esta, nada más") }
        } else {
            LazyColumn(
                Modifier.weight(1f).fillMaxWidth().bordesSuaves(0.03f, 0.86f),
                contentPadding = PaddingValues(start = 8.dp, end = 8.dp, top = 4.dp, bottom = 22.dp),
            ) {
                itemsIndexed(sig, key = { _, p -> p.first }) { _, (indice, c) -> FilaMini(c) { Mando.irA(indice) } }
            }
        }
    }
}

@Composable
private fun FilaMini(c: Cancion, alTocar: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().height(58.dp).clip(RoundedCornerShape(16.dp)).clickable(onClick = alTocar).padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Portada(c, Modifier.size(42.dp), lado = 96, forma = esquinas(10))
        Column(Modifier.weight(1f).padding(start = 12.dp)) {
            Text(c.titulo, style = cuerpo(15, A.Texto, FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Row(verticalAlignment = Alignment.CenterVertically) {
                MarcasFila(c)
                Text(c.artista, style = cuerpo(13, A.Suave), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/**
 * La tarjeta de abajo con el carrusel: con la portada o la cola delante, la línea que suena (tocándola, la letra); con
 * la letra delante (o sin letra con tiempos), la siguiente canción (tocándola, la cola).
 */
@Composable
internal fun TarjetaCarrusel(s: Sonando, estado: PagerState, pos: Long, modifier: Modifier = Modifier) {
    val alcance = rememberCoroutineScope()
    val l = (s.letra as? EstadoLetra.Lista)?.letra?.takeIf { it.sincronizada }
    val enLetra by remember(estado) { derivedStateOf { estado.currentPage % 3 == 1 } }
    val linea = l != null && !enLetra
    Row(
        modifier.fillMaxWidth().height(64.dp).vidrio(RoundedCornerShape(22.dp))
            .clickable { alcance.launch { estado.irA(if (linea) 1 else 2) } }.padding(horizontal = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Crossfade(linea, Modifier.weight(1f), animationSpec = tween(260), label = "tarjeta") { conLinea ->
            if (conLinea && l != null) LineaViva(l, pos - desfaseDe(s.c), tam = 17) else SiguienteCancion(s)
        }
    }
}
