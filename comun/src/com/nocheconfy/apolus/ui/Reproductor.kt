// El reproductor: sube desde abajo como una hoja (se cierra arrastrándolo hacia abajo desde arriba o desde la portada)
// y se viste con uno de los estilos (Portada, Vinilo, Póster, Mesilla). Desde él se abren la letra, la cola y el
// selector de estilos. Aquí están también las piezas que comparten los estilos: el fondo, los mandos grandes, la
// tarjeta de abajo y el barrido de la letra palabra a palabra.
package com.nocheconfy.apolus.ui
import com.nocheconfy.apolus.plataforma.Contexto

import com.nocheconfy.apolus.plataforma.desenfoqueReal
import com.nocheconfy.apolus.plataforma.kbpsReales
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.Layout
import com.nocheconfy.apolus.plataforma.pantalla
import com.nocheconfy.apolus.plataforma.LocalContexto
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nocheconfy.apolus.datos.Cancion
import com.nocheconfy.apolus.datos.Favoritas
import com.nocheconfy.apolus.datos.Portadas
import com.nocheconfy.apolus.datos.Sincronias
import com.nocheconfy.apolus.letras.Letra
import com.nocheconfy.apolus.letras.Letras
import com.nocheconfy.apolus.letras.Linea
import com.nocheconfy.apolus.letras.Palabra
import com.nocheconfy.apolus.musica.EstadoMusica
import com.nocheconfy.apolus.musica.Mando
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Lo que necesita cada estilo. [previa]: dibujado en pequeño en el selector de estilos. */
data class Sonando(
    val nav: Navegacion,
    val estado: EstadoMusica,
    val c: Cancion,
    val letra: EstadoLetra,
    val tinte: Color,
    val arrastre: Modifier = Modifier,
    val previa: Boolean = false,
)

val ESTILOS = listOf("portada" to "Portada", "vinilo" to "Vinilo", "poster" to "Póster", "mesilla" to "Mesilla")

sealed interface EstadoLetra {
    data object Buscando : EstadoLetra
    data object Ninguna : EstadoLetra
    data class Lista(val letra: Letra) : EstadoLetra
}

@Composable
fun ReproductorPantalla(nav: Navegacion, estado: EstadoMusica) {
    val c = estado.cancion ?: return
    val ctx = LocalContexto.current
    val colorPortada by produceState<Color?>(null, c.id) { value = Portadas.color(ctx, c)?.let { Color(it) } }
    val tinte by animateColorAsState(colorPortada ?: Color(0xFF6B6B75), tween(600), label = "tinte")
    val letra by produceState<EstadoLetra>(EstadoLetra.Buscando, c.id) {
        value = EstadoLetra.Buscando
        value = Letras.de(ctx, c)?.let { EstadoLetra.Lista(it) } ?: EstadoLetra.Ninguna
    }
    // la hoja: se arrastra hacia abajo para cerrarla
    val bajada = remember { Animatable(0f) }
    val alcance = rememberCoroutineScope()
    val alto = with(LocalDensity.current) { pantalla().alto.dp.toPx() }
    val arrastre = if (!com.nocheconfy.apolus.datos.Op.arrastrarCerrar.v) Modifier else Modifier.draggable(
        rememberDraggableState { d -> alcance.launch { bajada.snapTo((bajada.value + d).coerceAtLeast(0f)) } },
        Orientation.Vertical,
        onDragStopped = { v ->
            if (bajada.value > alto * 0.2f || v > 2200f) nav.reproductor = false
            else bajada.animateTo(0f, spring(dampingRatio = 0.85f, stiffness = 420f))
        },
    )
    LaunchedEffect(nav.reproductor) { if (nav.reproductor) bajada.snapTo(0f) }
    val s = Sonando(nav, estado, c, letra, tinte, arrastre)

    Box(
        Modifier.fillMaxSize().graphicsLayer { translationY = bajada.value }
            .clip(RoundedCornerShape(if (bajada.value > 1f) 28.dp else 0.dp)).background(Color(0xFF0C0C0E))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
    ) {
        Fondo(c, tinte)
        // PC y tablet en horizontal: el escenario (pestañas, X, pantalla completa); el móvil, lo de siempre
        if (reproductorAncho()) Escenario(s) else AnimatedContent(
            // la letra y la cola son la misma pantalla (cambia solo el centro)
            targetState = if (nav.vista == Vista.Cola) Vista.Letra else nav.vista,
            transitionSpec = { (fadeIn(tween(260)) + slideInVertically(tween(320)) { it / 14 }) togetherWith fadeOut(tween(160)) },
            label = "vista",
        ) { v ->
            when (v) {
                Vista.Reproductor -> Estilo(s, Preferencias.estilo)
                Vista.Letra, Vista.Cola -> VistaHoja(s)
                Vista.Estilos -> EstilosPantalla(s)
            }
        }
        if (nav.vista != Vista.Estilos && !reproductorAncho()) Asa(arrastre, Modifier.align(Alignment.TopCenter))
    }
}

@Composable
fun Estilo(s: Sonando, estilo: String) {
    when (estilo) {
        "vinilo" -> EstiloVinilo(s)
        "poster" -> EstiloPoster(s)
        "mesilla" -> EstiloMesilla(s)
        else -> EstiloPortada(s)
    }
}

/** El fondo de todo el reproductor: la portada muy desenfocada y oscurecida (gris con el color de la canción) y su aura. */
@Composable
fun Fondo(c: Cancion, colorPortada: Color) {
    val tinte = if (com.nocheconfy.apolus.datos.Op.fondoColor.v) colorPortada else Color(0xFF3A3A40)
    Box(Modifier.fillMaxSize()) {
        if (desenfoqueReal && com.nocheconfy.apolus.datos.Op.fondoColor.v) {
            Portada(c, Modifier.fillMaxSize().scale(1.6f).blur(90.dp).alpha(0.35f), lado = 96, forma = RectangleShape)
        }
        // el color de la portada, oscurecido (como en Mochy: con una portada dorada, el fondo es marrón dorado)
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(
                    listOf(
                        lerp(tinte, Color.Black, 0.52f).copy(alpha = 0.74f),
                        lerp(tinte, Color.Black, 0.74f).copy(alpha = 0.84f),
                        Color.Black.copy(alpha = 0.9f),
                    )
                )
            )
        )
        // el aura de Apolus: la luz de la portada moviéndose despacio por encima
        if (com.nocheconfy.apolus.datos.Op.fondoColor.v) Aura(colorPortada, Modifier.fillMaxSize(), fuerza = 0.5f)
    }
}

/** La rayita de arriba de la hoja (desde ahí se arrastra para cerrar). */
@Composable
fun Asa(arrastre: Modifier, modifier: Modifier = Modifier) {
    Box(modifier.statusBarsPadding().fillMaxWidth().height(30.dp).then(arrastre), contentAlignment = Alignment.Center) {
        Box(Modifier.size(42.dp, 5.dp).clip(RoundedCornerShape(3.dp)).background(Color.White.copy(alpha = 0.38f)))
    }
}

/** La posición de la canción a cada fotograma mientras suena (para que el barrido de la letra vaya fino). */
@Composable
fun rememberPosicionFina(sonando: Boolean): State<Long> = produceState(Mando.posicion(), sonando) {
    if (!sonando) {
        while (true) { value = Mando.posicion(); delay(300) }
    } else {
        while (true) withFrameNanos { value = Mando.posicion() }
    }
}

/** Cuánto hay que mover la letra de esta canción (lo que ajustaste al sincronizarla). */
@Composable
fun desfaseDe(c: Cancion): Long {
    val m by Sincronias.datos.collectAsState()
    // sonando en otro aparato: el ajuste de allí (el PC lo calcula solo para tu versión de la canción)
    val ctl by com.nocheconfy.apolus.enlace.Enlace.controlando.collectAsState()
    if (ctl != null) com.nocheconfy.apolus.enlace.Enlace.desfaseRemoto(c)?.let { return it }
    return m[Sincronias.clave(c)] ?: 0L
}

// ---------------------------------------------------------------- piezas de los estilos

/** Un botón que se encoge un poco al pulsarlo (los mandos del reproductor). */
@Composable
fun Tecla(
    icono: ImageVector, nombre: String, alto: Dp, modifier: Modifier = Modifier, ancho: Dp = alto, iconoTam: Dp = alto,
    fondo: Color = Color.Transparent, forma: Shape = CircleShape, color: Color = Color.White, alTocar: () -> Unit,
) {
    val toque = remember { MutableInteractionSource() }
    val pulsada by toque.collectIsPressedAsState()
    val escala by animateFloatAsState(if (pulsada) 0.84f else 1f, spring(dampingRatio = 0.5f, stiffness = 900f), label = "tecla")
    Box(
        modifier.size(ancho, alto).graphicsLayer { scaleX = escala; scaleY = escala }.clip(forma).background(fondo)
            .clickable(interactionSource = toque, indication = null, onClick = alTocar),
        contentAlignment = Alignment.Center,
    ) {
        AnimatedContent(icono, transitionSpec = { (scaleIn(initialScale = 0.6f) + fadeIn()) togetherWith (scaleOut(targetScale = 0.6f) + fadeOut()) }, label = "icono") { i ->
            Icon(i, nombre, Modifier.size(iconoTam), tint = color)
        }
    }
}

/** Aleatorio, atrás, play/pausa, adelante y bucle, grandes y sin fondo (como en Mochy). */
@Composable
fun MandosGrandes(estado: EstadoMusica, modifier: Modifier = Modifier, tam: Dp = 66.dp) {
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
        TeclaAleatorio(estado, tam * 0.62f)
        Tecla(Ic.Retroceder, "Anterior", tam * 0.82f) { Mando.anterior() }
        Tecla(if (estado.sonando) Ic.PausaR else Ic.PlayR, if (estado.sonando) "Pausa" else "Seguir", tam) { Mando.alternar() }
        Tecla(Ic.Avanzar, "Siguiente", tam * 0.82f) { Mando.siguiente() }
        TeclaRepetir(estado, tam * 0.62f)
    }
}

/**
 * Un modo que se enciende y se apaga (aleatorio, bucle): blanco con un punto debajo si está puesto, apagado si no.
 * [nombre] dice lo que hace al tocarlo, para el lector de pantalla.
 */
@Composable
fun TeclaModo(
    icono: ImageVector, nombre: String, activo: Boolean, alto: Dp, modifier: Modifier = Modifier, ancho: Dp = alto,
    fondo: Color = Color.Transparent, forma: Shape = CircleShape, alTocar: () -> Unit,
) {
    val tinta by animateColorAsState(if (activo) Color.White else Color.White.copy(alpha = 0.5f), tween(160), label = "modo")
    Box(modifier.size(ancho, alto), contentAlignment = Alignment.Center) {
        Tecla(icono, nombre, alto, ancho = ancho, iconoTam = (alto * 0.5f).coerceIn(18.dp, 24.dp), fondo = fondo, forma = forma, color = tinta, alTocar = alTocar)
        AnimatedVisibility(activo, Modifier.align(Alignment.BottomCenter).padding(bottom = (alto * 0.1f).coerceAtMost(6.dp)),
            enter = fadeIn(tween(140)) + scaleIn(tween(240, easing = Salida), initialScale = 0.3f), exit = fadeOut(tween(120)) + scaleOut(tween(160), targetScale = 0.3f)) {
            Box(Modifier.size(4.dp).clip(CircleShape).background(Color.White))
        }
    }
}

@Composable
fun TeclaAleatorio(estado: EstadoMusica, alto: Dp, modifier: Modifier = Modifier, ancho: Dp = alto, fondo: Color = Color.Transparent, forma: Shape = CircleShape) =
    TeclaModo(Ic.Aleatorio, if (estado.aleatorio) "Quitar el aleatorio" else "Poner en aleatorio", estado.aleatorio, alto, modifier, ancho, fondo, forma) {
        Mando.aleatorio()
    }

/** El bucle: apagado → toda la lista → solo esta canción (y vuelta a empezar). */
@Composable
fun TeclaRepetir(estado: EstadoMusica, alto: Dp, modifier: Modifier = Modifier, ancho: Dp = alto, fondo: Color = Color.Transparent, forma: Shape = CircleShape) =
    TeclaModo(
        if (estado.repetir == com.nocheconfy.apolus.musica.Repetir.UNA) Ic.RepetirUna else Ic.Repetir,
        when (estado.repetir) {
            com.nocheconfy.apolus.musica.Repetir.NO -> "Repetir la lista"
            com.nocheconfy.apolus.musica.Repetir.UNA -> "Quitar el bucle"
            else -> "Repetir solo esta canción"
        },
        estado.repetir != com.nocheconfy.apolus.musica.Repetir.NO, alto, modifier, ancho, fondo, forma,
    ) { Mando.repetir() }

/** Los mandos en columna dentro de cuadritos (Vinilo y Póster). */
@Composable
fun MandosColumna(s: Sonando, modifier: Modifier = Modifier, ancho: Dp = 66.dp, alto: Dp = 50.dp) {
    val fondo = Color.White.copy(alpha = 0.1f)
    val forma = RoundedCornerShape(18.dp)
    Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        BotonCorazon(s.c, Modifier, alto, ancho, forma, fondo)
        // aleatorio y bucle, la mitad de anchos, en una fila (para que la columna no crezca tanto)
        Row(Modifier.width(ancho), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            val medio = (ancho - 6.dp) / 2
            TeclaAleatorio(s.estado, alto * 0.8f, ancho = medio, fondo = fondo, forma = RoundedCornerShape(14.dp))
            TeclaRepetir(s.estado, alto * 0.8f, ancho = medio, fondo = fondo, forma = RoundedCornerShape(14.dp))
        }
        Tecla(Ic.Retroceder, "Anterior", alto, ancho = ancho, iconoTam = 24.dp, fondo = fondo, forma = forma) { Mando.anterior() }
        Tecla(if (s.estado.sonando) Ic.PausaR else Ic.PlayR, "Pausa", alto, ancho = ancho, iconoTam = 24.dp, fondo = fondo, forma = forma) { Mando.alternar() }
        Tecla(Ic.Avanzar, "Siguiente", alto, ancho = ancho, iconoTam = 24.dp, fondo = fondo, forma = forma) { Mando.siguiente() }
    }
}

@Composable
fun BotonCorazon(c: Cancion, modifier: Modifier = Modifier, alto: Dp = 44.dp, ancho: Dp = alto, forma: Shape = CircleShape,
                 fondo: Color = Color.White.copy(alpha = 0.16f)) {
    val favs by Favoritas.datos.collectAsState()
    val si = c.id in favs
    Tecla(if (si) Ic.Corazon else Ic.CorazonLinea, if (si) "Quitar de favoritas" else "Añadir a favoritas", alto, modifier,
        ancho = ancho, iconoTam = 21.dp, fondo = fondo, forma = forma, color = if (si) A.Rosa else Color.White) { Favoritas.alternar(c.id) }
}

/** El formato del archivo en un recuadro con borde (MP3 · 128 kbps). */
@Composable
fun ChipFormato(c: Cancion, modifier: Modifier = Modifier) {
    if (!com.nocheconfy.apolus.datos.Op.insignia.v) return
    val ctx = LocalContexto.current
    val kbps by produceState(c.kbps, c.id, c.kbps) {
        // las de internet ya traen su calidad (al empezar a sonar); las del móvil se miden
        value = if (c.red != null) c.kbps else kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { kbpsReales(ctx, c) }
    }
    Box(
        modifier.border(1.dp, Color.White.copy(alpha = 0.55f), RoundedCornerShape(7.dp)).padding(horizontal = 6.dp, vertical = 2.dp)
    ) { Text(c.formato + if (kbps > 0 && com.nocheconfy.apolus.datos.Op.kbps.v) " · $kbps kbps" else "", style = cuerpo(11, Color.White.copy(alpha = 0.85f), FontWeight.Medium), maxLines = 1) }
}

/** Título (con su formato al lado) y artista. */
@Composable
fun TituloYArtista(c: Cancion, modifier: Modifier = Modifier, tam: Int = 26) {
    Column(modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(c.titulo, style = titulo(tam), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
            Spacer(Modifier.width(8.dp))
            ChipFormato(c)
        }
        // cada artista lleva a su página (cerrando el reproductor)
        val nav = LocalNav.current
        TextoArtistas(c.artista, cuerpo(tam - 9, A.Suave), antes = { nav?.reproductor = false; PantallaCompleta.si = false })
    }
}

/**
 * La tarjeta de abajo: la línea de la letra que suena, palabra a palabra (al tocarla se abre la letra entera); si no
 * hay letra con tiempos, la siguiente canción.
 */
@Composable
fun TarjetaAbajo(s: Sonando, pos: Long, modifier: Modifier = Modifier) {
    val l = (s.letra as? EstadoLetra.Lista)?.letra?.takeIf { it.sincronizada }
    val desfase = desfaseDe(s.c)
    Row(
        modifier.fillMaxWidth().height(64.dp).vidrio(RoundedCornerShape(22.dp))
            .clickable { s.nav.vista = if (s.letra is EstadoLetra.Lista) Vista.Letra else Vista.Cola }.padding(horizontal = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (l != null) {
            LineaViva(l, pos - desfase, Modifier.weight(1f), tam = 17)
        } else {
            SiguienteCancion(s, Modifier.weight(1f))
        }
    }
}

@Composable
fun SiguienteCancion(s: Sonando, modifier: Modifier = Modifier) {
    val sig = s.estado.siguientes.firstOrNull()?.second
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        if (sig != null) {
            Portada(sig, Modifier.size(40.dp), lado = 96, forma = esquinas(10))
            Column(Modifier.padding(start = 12.dp)) {
                Text("Siguiente canción", style = cuerpo(12, A.Tenue))
                Text("${sig.titulo} - ${sig.artista}", style = cuerpo(15, A.Texto, FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        } else {
            Text(if (s.letra is EstadoLetra.Buscando) "Buscando la letra…" else "Después de esta, nada más", style = cuerpo(14, A.Suave))
        }
    }
}

/** La línea de la letra que suena ahora (con su barrido). */
@Composable
fun LineaViva(l: Letra, pos: Long, modifier: Modifier = Modifier, tam: Int = 17, maxLineas: Int = 1) {
    val i = l.indice(pos)
    val linea = l.lineas.getOrNull(i)
    val texto = when {
        linea == null || linea.pausa -> AnnotatedString("• • •")
        else -> barrido(linea, l.lineas.getOrNull(i + 1)?.t, pos, brillo = false)
    }
    Text(texto, style = titulo(tam), maxLines = maxLineas, overflow = TextOverflow.Ellipsis, modifier = modifier)
}

/**
 * Una línea con su barrido: lo cantado en blanco, lo que falta en gris, y la palabra que suena encendiéndose letra a
 * letra con un brillo (como en Mochy). Sin tiempos por palabra, se reparte al ritmo de canto.
 */
fun barrido(
    linea: Linea, siguiente: Long?, pos: Long, palabras: List<Palabra>? = linea.palabras, texto: String = linea.texto,
    brillo: Boolean = true, apagado: Color = Color.White.copy(alpha = 0.4f), encendido: Color = Color.White,
    modo: String = "letra", mayus: Boolean = false, vivos: List<Color>? = null,
): AnnotatedString {
    val fin = siguiente ?: (linea.t + 5000)
    val ps = (palabras ?: estimar(texto, linea.t, fin)).let { p -> if (mayus) p.map { Palabra(it.t, it.texto.uppercase()) } else p }
    val total = ps.sumOf { it.texto.length + 1 }.coerceAtLeast(1)
    var hechas = 0
    return buildAnnotatedString {
        ps.forEachIndexed { k, w ->
            val ini = w.t
            val hasta = ps.getOrNull(k + 1)?.t?.let { minOf(it, ini + 6000) } ?: minOf(fin, ini + 450 + w.texto.length * 70L)
            // «karaoke por palabras»: la palabra entera se enciende al llegar; «sin efecto»: toda la línea encendida
            val p = when (modo) {
                "nada" -> 1f
                "karaoke" -> if (pos >= ini) 1f else 0f
                else -> ((pos - ini).toFloat() / (hasta - ini).coerceAtLeast(1)).coerceIn(0f, 1f)
            }
            val n = w.texto.length.coerceAtLeast(1)
            val sonando = p > 0f && p < 1f && brillo && com.nocheconfy.apolus.datos.Op.resplandor.v
            w.texto.forEachIndexed { j, ch ->
                val f = if (modo == "karaoke" || modo == "nada") p else (p * n - j).coerceIn(0f, 1f)
                // «colores vivos»: cada letra, del color que le toca a lo largo de la línea
                val luz = vivos?.let { v ->
                    val x = (hechas + j).toFloat() / total * (v.size - 1)
                    val a = x.toInt().coerceIn(0, v.size - 1)
                    lerp(v[a], v[(a + 1).coerceAtMost(v.size - 1)], x - a)
                } ?: encendido
                withStyle(
                    SpanStyle(
                        color = lerp(apagado, luz, f),
                        shadow = if (sonando && f > 0f) Shadow(luz.copy(alpha = 0.6f * f), blurRadius = 24f) else null,
                    )
                ) { append(ch) }
            }
            hechas += w.texto.length + 1
            if (k < ps.lastIndex) append(' ')
        }
    }
}

private fun estimar(texto: String, t0: Long, fin: Long): List<Palabra> {
    val trozos = texto.split(' ').filter { it.isNotBlank() }
    val letras = trozos.sumOf { it.length + 1 }.coerceAtLeast(1)
    val canto = (letras * 75L).coerceIn(600L, (fin - t0 - 150).coerceAtLeast(600L))
    var t = t0
    return trozos.map { w -> Palabra(t, w).also { t += canto * (w.length + 1) / letras } }
}

/** Difumina arriba y abajo lo que se sale (las listas de letra y la cola). */
fun Modifier.bordesSuaves(arriba: Float = 0.06f, abajo: Float = 0.86f) = this
    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
    .drawWithContent {
        drawContent()
        drawRect(
            Brush.verticalGradient(0f to Color.Transparent, arriba to Color.Black, abajo to Color.Black, 1f to Color.Transparent),
            blendMode = BlendMode.DstIn,
        )
    }

// ---------------------------------------------------------------- estilo Portada

/**
 * Portada: la carátula como una tarjeta (cuadrada, con esquinas redondeadas, márgenes y un halo de su color debajo),
 * centrada en el espacio que queda; se encoge un poco al pausar y vuelve con un rebote al sonar. Arriba, de dónde suena
 * con Estilos y Cola a los lados; debajo, el título, la barra, los mandos y la línea de la letra.
 */
/**
 * Una fila con botones a los lados y el centro centrado en todo el ancho (no en el hueco que queda), aunque a un lado
 * haya más botones que al otro. Si un texto largo no cabe centrado, se corre lo justo hacia el lado libre en vez de cortarse.
 */
@Composable
internal fun FilaCentrada(
    modifier: Modifier = Modifier,
    hueco: Dp = 10.dp,
    izquierda: @Composable RowScope.() -> Unit,
    derecha: @Composable RowScope.() -> Unit,
    centro: @Composable () -> Unit,
) {
    Layout(
        content = {
            Row(verticalAlignment = Alignment.CenterVertically, content = izquierda)
            Row(verticalAlignment = Alignment.CenterVertically, content = derecha)
            Box(contentAlignment = Alignment.Center) { centro() }
        },
        modifier = modifier,
    ) { medibles, limites ->
        val suelto = limites.copy(minWidth = 0, minHeight = 0)
        val izq = medibles[0].measure(suelto)
        val der = medibles[1].measure(suelto)
        val ancho = limites.maxWidth
        val h = hueco.roundToPx()
        // todo el hueco entre los botones; luego, centrado en el ancho si cabe, y si no, corrido lo justo
        val desde = izq.width + h
        val hasta = ancho - der.width - h
        val cen = medibles[2].measure(suelto.copy(maxWidth = (hasta - desde).coerceAtLeast(0)))
        val x = ((ancho - cen.width) / 2).coerceIn(desde, (hasta - cen.width).coerceAtLeast(desde))
        val alto = maxOf(izq.height, der.height, cen.height)
        layout(ancho, alto) {
            izq.placeRelative(0, (alto - izq.height) / 2)
            der.placeRelative(ancho - der.width, (alto - der.height) / 2)
            cen.placeRelative(x, (alto - cen.height) / 2)
        }
    }
}

@Composable
private fun EstiloPortada(s: Sonando) {
    val pos by rememberPosicionFina(s.estado.sonando)
    val escala by animateFloatAsState(if (s.estado.sonando) 1f else 0.86f, spring(dampingRatio = 0.62f, stiffness = 260f), label = "portada")
    val config = pantalla()
    if (config.ancho >= 700 && config.ancho > config.alto) {
        // en horizontal (tablet): la portada a la izquierda y todo lo demás a la derecha
        Row(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(top = 30.dp, bottom = 18.dp, start = 40.dp, end = 40.dp),
            verticalAlignment = Alignment.CenterVertically) {
            BoxWithConstraints(Modifier.weight(0.46f).fillMaxHeight().then(s.arrastre), contentAlignment = Alignment.Center) {
                val lado = minOf(maxWidth, maxHeight)
                val forma = esquinas(26)
                Portada(s.c, Modifier.size(lado).graphicsLayer { scaleX = escala; scaleY = escala }
                    .shadow(34.dp, forma, ambientColor = s.tinte, spotColor = s.tinte), lado = 720, forma = forma)
            }
            Spacer(Modifier.width(48.dp))
            Column(Modifier.weight(0.54f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        val en = sonandoEn()
                        Text(en ?: "Sonando desde", style = cuerpo(13, if (en != null) A.Verde else A.Suave, if (en != null) FontWeight.SemiBold else FontWeight.Normal))
                        Text(s.estado.desde.ifBlank { "Tu música" }, style = cuerpo(15, A.Texto, FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    BotonIcono(Ic.Estilos, "Estilos", tam = 40.dp, iconoTam = 18.dp, fondo = Color.White.copy(alpha = 0.1f)) { s.nav.vista = Vista.Estilos }
                    Spacer(Modifier.width(8.dp))
                    BotonGuardar(s.c, Modifier.padding(end = 8.dp), fondo = Color.White.copy(alpha = 0.1f))
                    BotonAparatos()
                    Spacer(Modifier.width(8.dp))
                    BotonIcono(Ic.Cola, "Cola", tam = 40.dp, iconoTam = 18.dp, fondo = Color.White.copy(alpha = 0.1f)) { s.nav.vista = Vista.Cola }
                }
                Spacer(Modifier.height(28.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TituloYArtista(s.c, Modifier.weight(1f), tam = 34)
                    Spacer(Modifier.width(10.dp))
                    BotonCorazon(s.c)
                    Spacer(Modifier.width(8.dp))
                    BotonIcono(Ic.Letra, "Letra", fondo = Color.White.copy(alpha = 0.16f)) { s.nav.vista = Vista.Letra }
                }
                Spacer(Modifier.height(18.dp))
                BarraCancion(pos, s.estado.duracion)
                Spacer(Modifier.height(6.dp))
                MandosGrandes(s.estado, tam = 64.dp)
                Spacer(Modifier.height(18.dp))
                TarjetaAbajo(s, pos)
            }
        }
        return
    }
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        Spacer(Modifier.height(30.dp))
        // un botón a la izquierda y dos o tres a la derecha: «Sonando desde» va centrado en la pantalla, no en el hueco
        FilaCentrada(
            Modifier.fillMaxWidth().then(s.arrastre).padding(horizontal = 18.dp),
            izquierda = {
                BotonIcono(Ic.Estilos, "Estilos", tam = 40.dp, iconoTam = 18.dp, fondo = Color.White.copy(alpha = 0.1f)) { s.nav.vista = Vista.Estilos }
            },
            derecha = {
                BotonGuardar(s.c, Modifier.padding(end = 8.dp), fondo = Color.White.copy(alpha = 0.1f))
                BotonAparatos()
                Spacer(Modifier.width(8.dp))
                BotonIcono(Ic.Cola, "Cola", tam = 40.dp, iconoTam = 18.dp, fondo = Color.White.copy(alpha = 0.1f)) { s.nav.vista = Vista.Cola }
            },
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                val en = sonandoEn()
                Text(en ?: "Sonando desde", style = cuerpo(12, if (en != null) A.Verde else A.Suave, if (en != null) FontWeight.SemiBold else FontWeight.Normal),
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(s.estado.desde.ifBlank { "Tu música" }, style = cuerpo(14, A.Texto, FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().then(s.arrastre), contentAlignment = Alignment.Center) {
            val lado = minOf(maxWidth - 56.dp, maxHeight - 24.dp).coerceAtLeast(120.dp)
            val forma = esquinas(26)
            Portada(
                s.c,
                Modifier.size(lado).graphicsLayer { scaleX = escala; scaleY = escala }
                    .shadow(34.dp, forma, ambientColor = s.tinte, spotColor = s.tinte),
                lado = 720, forma = forma,
            )
        }
        Column(Modifier.padding(horizontal = 28.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TituloYArtista(s.c, Modifier.weight(1f))
                Spacer(Modifier.width(10.dp))
                BotonCorazon(s.c)
                Spacer(Modifier.width(8.dp))
                BotonIcono(Ic.Letra, "Letra", fondo = Color.White.copy(alpha = 0.16f)) { s.nav.vista = Vista.Letra }
            }
            Spacer(Modifier.height(16.dp))
            BarraCancion(pos, s.estado.duracion)
            Spacer(Modifier.height(4.dp))
            MandosGrandes(s.estado, tam = 62.dp)
            Spacer(Modifier.height(16.dp))
            TarjetaAbajo(s, pos)
            Spacer(Modifier.height(12.dp))
        }
    }
}

