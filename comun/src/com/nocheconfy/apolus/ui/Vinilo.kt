// El estilo Vinilo (como el tocadiscos de Mochy, mejorado): un disco grande que se sale por la izquierda, con la
// portada en el centro y la etiqueta escrita alrededor (el título, el artista… o lo que tú escribas); gira a 33⅓,
// arranca y se para poco a poco, los brillos se quedan quietos mientras gira, y el brazo baja al sonar y va entrando
// hacia el centro según avanza la canción. Tocando el disco se elige la etiqueta.
package com.nocheconfy.apolus.ui
import com.nocheconfy.apolus.plataforma.AnilloEtiqueta

import com.nocheconfy.apolus.plataforma.Contexto
import com.nocheconfy.apolus.plataforma.Atras
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.EaseInOutSine
import androidx.compose.animation.core.EaseOutCubic
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import com.nocheconfy.apolus.plataforma.LocalContexto
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nocheconfy.apolus.datos.Cancion
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Las etiquetas que se pueden poner en el disco (clave, nombre), en el orden del panel. */
val OPCIONES_ETIQUETA = listOf(
    "propio" to "Texto propio",
    "titulo" to "Nombre de la canción",
    "artista" to "Artista",
    "album" to "Álbum",
    "ambos" to "Canción y artista",
    "nada" to "Ninguna",
)

fun textoEtiqueta(c: Cancion): String = when (Preferencias.etiqueta) {
    "artista" -> c.artista
    "album" -> c.album
    "ambos" -> "${c.titulo} · ${c.artista}"
    "propio" -> Preferencias.textoPropio.ifBlank { c.titulo }
    "nada" -> ""
    else -> c.titulo
}

@Composable
fun EstiloVinilo(s: Sonando) {
    var panel by remember { mutableStateOf(false) }
    Atras(panel && !s.previa) { panel = false }
    val pos by rememberPosicionFina(s.estado.sonando)
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val r = maxWidth * 0.7f
        Tocadiscos(s, pos, maxWidth * 0.19f, maxHeight * 0.3f, r, maxWidth, maxHeight) { panel = true }
        // en los paneles del móvil, abajo asoma la letra (en vez de la tarjeta con su línea)
        val paneles = s.asoma > 0.dp
        val pie = if (paneles) Modifier.padding(bottom = s.asoma) else Modifier.navigationBarsPadding()
        MandosColumna(s, Modifier.align(Alignment.BottomEnd).then(pie).padding(end = 18.dp, bottom = if (paneles) 86.dp else 170.dp))
        Column(Modifier.align(Alignment.BottomCenter).then(pie).padding(horizontal = 20.dp).padding(bottom = if (paneles) 10.dp else 14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Tecla(Ic.Arriba, "Letra", 54.dp, iconoTam = 22.dp, fondo = Color.White.copy(alpha = 0.12f)) { s.nav.vista = Vista.Letra }
                Spacer(Modifier.width(14.dp))
                TituloYArtista(s.c, Modifier.weight(1f), tam = 25)
            }
            if (!paneles) {
                Spacer(Modifier.height(16.dp))
                TarjetaAbajo(s, pos)
            }
        }
        // en el móvil de pie, la X para cerrarlo (con «arriba y abajo», deslizar ya no lo cierra)
        if (s.nav.movilDePie && !s.previa) {
            BotonCerrar(s, Modifier.align(Alignment.TopStart).statusBarsPadding().padding(start = 18.dp, top = 30.dp), fondo = Color(0x59000000))
        }
        if (!s.previa) HojaEtiqueta(panel, s.c) { panel = false }
    }
}

@Composable
private fun Tocadiscos(s: Sonando, pos: Long, cx: Dp, cy: Dp, r: Dp, ancho: Dp, alto: Dp, alTocarDisco: () -> Unit) {
    // el giro: arranca y se para poco a poco
    var angulo by remember { mutableFloatStateOf(0f) }
    val sonando = s.estado.sonando
    val velocidad by animateFloatAsState(
        if (sonando) 200f else 0f,
        if (sonando) tween(1100, easing = EaseInOutSine) else tween(1900, easing = EaseOutCubic),
        label = "velocidad",
    )
    val girando = velocidad > 0.05f
    LaunchedEffect(girando) {
        if (!girando) return@LaunchedEffect
        var antes = 0L
        while (true) {
            withFrameNanos { t ->
                if (antes != 0L) angulo = (angulo + (t - antes) / 1e9f * velocidad) % 360f
                antes = t
            }
        }
    }
    val bajado by animateFloatAsState(if (sonando) 1f else 0f, spring(dampingRatio = 0.85f, stiffness = 45f), label = "brazo")
    val avance = if (s.estado.duracion > 0) (pos.toFloat() / s.estado.duracion).coerceIn(0f, 1f) else 0f
    val tinte = s.tinte
    val texto = textoEtiqueta(s.c)

    Box(Modifier.fillMaxSize()) {
        Canvas(Modifier.fillMaxSize()) { plato(Offset(cx.toPx(), cy.toPx()), r.toPx(), tinte) }
        Box(
            Modifier.offset(cx - r, cy - r).wrapContentSize(Alignment.TopStart, unbounded = true).size(r * 2).then(s.arrastre)
                .graphicsLayer { rotationZ = angulo }
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = alTocarDisco)
        ) {
            Portada(s.c, Modifier.align(Alignment.Center).size(r), lado = 480, forma = CircleShape)
            if (texto.isNotBlank()) AnilloEtiqueta(texto, Modifier.fillMaxSize())
            Box(
                Modifier.align(Alignment.Center).size(12.dp).clip(CircleShape)
                    .background(Brush.radialGradient(listOf(Color(0xFFF2F2F5), Color(0xFF6E6E75))))
            )
        }
        Canvas(Modifier.offset(cx - r, cy - r).wrapContentSize(Alignment.TopStart, unbounded = true).size(r * 2)) { brillos(tinte) }
        Canvas(Modifier.fillMaxSize()) {
            val centro = Offset(cx.toPx(), cy.toPx())
            val pivote = Offset(ancho.toPx() * 0.875f, alto.toPx() * 0.075f)
            baseDelBrazo(pivote)
            brazo(centro, r.toPx(), pivote, bajado, avance)
        }
    }
}

/** La sombra, el vinilo con sus surcos (y la separación entre canciones), el anillo de puntos y la zona lisa. */
private fun DrawScope.plato(centro: Offset, r: Float, tinte: Color) {
    val g = 1.dp.toPx()
    val sombra = centro + Offset(0f, 14 * g)
    drawCircle(
        Brush.radialGradient(0.84f to Color.Black.copy(alpha = 0.7f), 1f to Color.Transparent, center = sombra, radius = r + 34 * g),
        radius = r + 34 * g, center = sombra,
    )
    drawCircle(Color(0xFF09090B), r, centro)
    var k = 0
    var rr = r * 0.985f
    while (rr > r * 0.82f) {
        drawCircle(Color.White.copy(alpha = if (k % 2 == 0) 0.055f else 0.025f), rr, centro, style = Stroke(0.8f * g))
        rr -= 1.8f * g
        k++
    }
    for (f in listOf(0.93f, 0.875f)) drawCircle(Color(0xFF1D1D22), r * f, centro, style = Stroke(2.2f * g))
    drawCircle(Color.White.copy(alpha = 0.16f), r * 0.955f, centro, style = Stroke(g, pathEffect = PathEffect.dashPathEffect(floatArrayOf(7 * g, 6 * g))))
    drawCircle(Color.White.copy(alpha = 0.1f), r - 0.8f * g, centro, style = Stroke(1.4f * g))
    drawCircle(Color(0xFF0E0E11), r * 0.815f, centro)
    drawCircle(Color.White.copy(alpha = 0.05f), r * 0.815f, centro, style = Stroke(g))
    drawCircle(tinte.copy(alpha = 0.8f), r * 0.505f, centro, style = Stroke(2 * g))
}

/** Dos reflejos de luz que no giran con el disco (es lo que hace que parezca de verdad). */
private fun DrawScope.brillos(tinte: Color) {
    val r = size.minDimension / 2
    val t = Color.Transparent
    drawCircle(
        Brush.sweepGradient(
            0f to t, 0.05f to Color.White.copy(alpha = 0.13f), 0.13f to t,
            0.50f to t, 0.555f to Color.White.copy(alpha = 0.09f), 0.63f to t, 1f to t,
            center = center,
        ),
        radius = r * 0.755f, center = center, style = Stroke(r * 0.49f),
    )
    drawCircle(
        Brush.sweepGradient(0f to t, 0.22f to t, 0.29f to tinte.copy(alpha = 0.14f), 0.36f to t, 1f to t, center = center),
        radius = r * 0.8f, center = center, style = Stroke(r * 0.38f),
    )
}

/** La base del brazo: un bloque oscuro arriba a la derecha, saliéndose por arriba. */
private fun DrawScope.baseDelBrazo(p: Offset) {
    val g = 1.dp.toPx()
    val izq = size.width * 0.79f
    val forma = Size(size.width - izq + 30 * g, p.y + 120 * g)
    drawRoundRect(Color(0xFF19191C), topLeft = Offset(izq, -40 * g), size = forma, cornerRadius = CornerRadius(30 * g))
    drawRoundRect(Color.White.copy(alpha = 0.06f), topLeft = Offset(izq, -40 * g), size = forma, cornerRadius = CornerRadius(30 * g), style = Stroke(g))
}

/** El brazo. Parado descansa fuera del disco; sonando, la aguja cae en el surco y va entrando según [avance]. */
private fun DrawScope.brazo(centro: Offset, r: Float, pivote: Offset, bajado: Float, avance: Float) {
    val g = 1.dp.toPx()
    val largo = (pivote - centro).getDistance()
    fun aguja(grados: Float): Offset {
        val a = grados * PI.toFloat() / 180f
        return Offset(pivote.x - largo * sin(a), pivote.y + largo * cos(a))
    }
    val objetivo = r * (0.965f - 0.12f * avance)
    var lo = 0f
    var hi = 80f
    repeat(22) {
        val mid = (lo + hi) / 2
        if ((aguja(mid) - centro).getDistance() > objetivo) lo = mid else hi = mid
    }
    val grados = lo * bajado
    translate(6 * g, 11 * g) { rotate(grados, pivote) { piezasDelBrazo(pivote, largo, Color.Black.copy(alpha = 0.4f)) } }
    rotate(grados, pivote) { piezasDelBrazo(pivote, largo, null) }
    drawCircle(Brush.radialGradient(listOf(Color(0xFFF4F4F7), Color(0xFF85858C)), center = pivote - Offset(2 * g, 2 * g), radius = 9 * g), 7 * g, pivote)
}

/** Contrapeso, caja del pivote, tubo (con su funda oscura) y cápsula, apuntando hacia abajo desde [p]. */
private fun DrawScope.piezasDelBrazo(p: Offset, largo: Float, sombra: Color?) {
    val g = 1.dp.toPx()
    fun color(c: Color) = sombra?.let { SolidColor(it) } ?: SolidColor(c)
    val metal = sombra?.let { SolidColor(it) }
        ?: Brush.horizontalGradient(listOf(Color(0xFF77777E), Color(0xFFF0F0F3), Color(0xFF85858C)), startX = p.x - 3 * g, endX = p.x + 3 * g)
    // contrapeso
    drawRoundRect(color(Color(0xFF232327)), topLeft = Offset(p.x - 17 * g, p.y - 62 * g), size = Size(34 * g, 30 * g), cornerRadius = CornerRadius(8 * g))
    // tubo: funda oscura y luego metal
    val fin = p.y + largo - 48 * g
    val funda = p.y + (largo - 48 * g) * 0.32f
    drawLine(metal, Offset(p.x, funda), Offset(p.x, fin), strokeWidth = 6 * g, cap = StrokeCap.Round)
    drawLine(color(Color(0xFF2B2B30)), Offset(p.x, p.y), Offset(p.x, funda), strokeWidth = 10 * g, cap = StrokeCap.Round)
    // caja del pivote
    drawRoundRect(color(Color(0xFF2A2A2E)), topLeft = Offset(p.x - 23 * g, p.y - 19 * g), size = Size(46 * g, 38 * g), cornerRadius = CornerRadius(10 * g))
    if (sombra == null) drawRoundRect(Color.White.copy(alpha = 0.08f), topLeft = Offset(p.x - 23 * g, p.y - 19 * g), size = Size(46 * g, 38 * g),
        cornerRadius = CornerRadius(10 * g), style = Stroke(g))
    // cápsula, un poco girada, con la aguja asomando
    val punta = Offset(p.x, p.y + largo)
    rotate(-14f, Offset(p.x, fin)) {
        drawRoundRect(color(Color(0xFF26262A)), topLeft = Offset(punta.x - 13 * g, fin - 4 * g), size = Size(26 * g, 54 * g), cornerRadius = CornerRadius(7 * g))
        if (sombra == null) {
            drawRoundRect(Color.White.copy(alpha = 0.1f), topLeft = Offset(punta.x - 13 * g, fin - 4 * g), size = Size(26 * g, 54 * g),
                cornerRadius = CornerRadius(7 * g), style = Stroke(g))
            drawLine(Color(0xFFD9D9DE), Offset(punta.x - 4 * g, fin + 50 * g), Offset(punta.x - 1 * g, fin + 62 * g), strokeWidth = 2.2f * g, cap = StrokeCap.Round)
        }
    }
}

// ---------------------------------------------------------------- el panel para elegir la etiqueta

/** El velo y el panel que sube desde abajo (en el Vinilo y en Estilos › Editar). */
@Composable
fun BoxScope.HojaEtiqueta(visible: Boolean, c: Cancion, alCerrar: () -> Unit) {
    AnimatedVisibility(visible, enter = fadeIn(tween(200)), exit = fadeOut(tween(200))) {
        Box(
            Modifier.fillMaxSize().background(Color(0x99000000))
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = alCerrar)
        )
    }
    AnimatedVisibility(
        visible, Modifier.align(Alignment.BottomCenter),
        enter = slideInVertically(tween(380, easing = EaseOutCubic)) { it },
        exit = slideOutVertically(tween(260)) { it },
    ) { PanelEtiqueta(c, alCerrar) }
}

@Composable
private fun PanelEtiqueta(c: Cancion, alCerrar: () -> Unit) {
    val ctx = LocalContexto.current
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp)).background(Color(0xFF111113))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
            .navigationBarsPadding().imePadding().padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 16.dp)
    ) {
        Box(Modifier.align(Alignment.CenterHorizontally).size(44.dp, 5.dp).clip(RoundedCornerShape(3.dp)).background(Color.White.copy(alpha = 0.3f)))
        Text("Etiqueta del disco", style = titulo(26), modifier = Modifier.padding(top = 18.dp))
        Text("Lo que se lee alrededor mientras gira", style = cuerpo(14, A.Suave), modifier = Modifier.padding(top = 2.dp, bottom = 16.dp))
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            for ((clave, nombre) in OPCIONES_ETIQUETA) {
                val elegida = Preferencias.etiqueta == clave
                val detalle = when (clave) {
                    "propio" -> Preferencias.textoPropio.ifBlank { "Lo que tú escribas" }
                    "titulo" -> c.titulo
                    "artista" -> c.artista
                    "album" -> c.album
                    "ambos" -> "${c.titulo} · ${c.artista}"
                    else -> "Solo la portada"
                }
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(if (elegida) Color(0xFF2A2A2E) else Color(0xFF1B1B1E))
                        .clickable { Preferencias.ponerEtiqueta(ctx, clave) }.padding(horizontal = 20.dp, vertical = 14.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(nombre, style = cuerpo(17, A.Texto, FontWeight.SemiBold))
                            if (detalle.isNotBlank()) Text(detalle, style = cuerpo(14, A.Suave), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        if (elegida) Text("ELEGIDA", style = cuerpo(12, A.Tenue, FontWeight.Bold), letterSpacing = 0.6.sp)
                    }
                    if (clave == "propio" && elegida) CampoEtiqueta(Modifier.padding(top = 10.dp))
                }
            }
        }
        Box(
            Modifier.padding(top = 16.dp).fillMaxWidth().height(56.dp).clip(RoundedCornerShape(28.dp)).background(Color(0xFF2A2A2E))
                .clickable(onClick = alCerrar),
            contentAlignment = Alignment.Center,
        ) { Text("Listo", style = cuerpo(16, A.Texto, FontWeight.SemiBold)) }
    }
}

/** El campo para escribir tu propio texto del disco. */
@Composable
fun CampoEtiqueta(modifier: Modifier = Modifier) {
    val ctx = LocalContexto.current
    BasicTextField(
        value = Preferencias.textoPropio,
        onValueChange = { Preferencias.ponerTextoPropio(ctx, it.take(40)) },
        singleLine = true,
        textStyle = cuerpo(16, A.Texto),
        cursorBrush = SolidColor(Color.White),
        modifier = modifier.fillMaxWidth(),
        decorationBox = { campo ->
            Box(
                Modifier.fillMaxWidth().height(46.dp).clip(RoundedCornerShape(23.dp)).background(Color.White.copy(alpha = 0.1f)).padding(horizontal = 16.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                if (Preferencias.textoPropio.isEmpty()) Text("Escribe la etiqueta", style = cuerpo(16, A.Tenue))
                campo()
            }
        },
    )
}
