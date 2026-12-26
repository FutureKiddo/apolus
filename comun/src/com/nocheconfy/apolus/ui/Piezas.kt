// Las piezas que se repiten: la portada, las filas de canción, los botones, la barra con su círculo para arrastrar…
package com.nocheconfy.apolus.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import com.nocheconfy.apolus.plataforma.LocalContexto
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.graphics.graphicsLayer
import kotlinx.coroutines.launch
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.nocheconfy.apolus.datos.Cancion
import com.nocheconfy.apolus.datos.Portadas
import com.nocheconfy.apolus.musica.Mando
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

/** Un bloque de cristal sin borde (translúcido, como Mochy). */
fun Modifier.vidrio(forma: Shape = RoundedCornerShape(26.dp), color: Color = A.Vidrio) = this.clip(forma).background(color)

/** La portada de la canción; sin portada, un degradado con su propio color (siempre el mismo para cada canción). */
@Composable
fun Portada(c: Cancion?, modifier: Modifier = Modifier, lado: Int = 256, forma: Shape = esquinas(16)) {
    val ctx = LocalContexto.current
    val imagen by produceState<ImageBitmap?>(c?.let { Portadas.enMemoria(it, lado) }, c?.id, lado) {
        value = c?.let { Portadas.cargar(ctx, it, lado) }
        // de internet y sin red justo en ese momento: se vuelve a probar al rato (no se queda en el degradado)
        var espera = 5_000L
        while (value == null && c != null && c.portadaUrl != null && espera <= 40_000L) {
            delay(espera)
            espera *= 2
            value = Portadas.cargar(ctx, c, lado)
        }
    }
    Box(modifier.clip(forma).background(degradado(c?.albumId ?: 0))) {
        imagen?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
    }
}

private val TONOS = listOf(
    Color(0xFFB0472A) to Color(0xFF3A130B), Color(0xFF1D6F8C) to Color(0xFF0C2A36), Color(0xFF3B1F2B) to Color(0xFF120A0E),
    Color(0xFF6B4BD6) to Color(0xFF1A0F3A), Color(0xFF1D3B2C) to Color(0xFF0A1510), Color(0xFF8D8A84) to Color(0xFF2A2826),
)

fun degradado(semilla: Long): Brush {
    val (a, b) = TONOS[((semilla % TONOS.size + TONOS.size) % TONOS.size).toInt()]
    return Brush.linearGradient(listOf(a, b))
}

@Composable
fun BotonIcono(icono: ImageVector, descripcion: String, modifier: Modifier = Modifier, tam: Dp = 44.dp, iconoTam: Dp = 20.dp,
               fondo: Color = A.VidrioFuerte, color: Color = A.Texto, alTocar: () -> Unit) {
    Box(
        modifier.size(tam).pulsable(hundir = 0.9f, crecer = 1.05f, alTocar = alTocar).clip(CircleShape).background(fondo),
        contentAlignment = Alignment.Center,
    ) { Icon(icono, descripcion, Modifier.size(iconoTam), tint = color) }
}

@Composable
fun BotonPastilla(texto: String, icono: ImageVector? = null, blanco: Boolean = true, modifier: Modifier = Modifier, alTocar: () -> Unit) {
    Row(
        modifier.height(48.dp).pulsable(hundir = 0.95f, crecer = 1.03f, alTocar = alTocar).clip(RoundedCornerShape(24.dp))
            .background(if (blanco) A.Acento else A.VidrioFuerte).padding(horizontal = 20.dp),
        // centrado: si se estira (a lo ancho, o repartido con otro), lo de dentro sigue en medio
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
    ) {
        if (icono != null) Icon(icono, null, Modifier.size(19.dp), tint = if (blanco) A.SobreAcento else A.Texto)
        Text(texto, style = cuerpo(16, if (blanco) A.SobreAcento else A.Texto, FontWeight.SemiBold))
    }
}

/** El encabezado de una sección: arriba pequeño lo que es, debajo su nombre propio (Eco, Olimpo…). */
@Composable
fun Encabezado(kicker: String, nombre: String, modifier: Modifier = Modifier, alTocar: (() -> Unit)? = null) {
    Row(
        modifier.fillMaxWidth().entrada().then(if (alTocar != null) Modifier.clickable(onClick = alTocar) else Modifier).padding(horizontal = 20.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        Column {
            Text(kicker, style = cuerpo(13, A.Rotulo, FontWeight.Medium))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(nombre, style = titulo(23), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                if (alTocar != null) Icon(Ic.Derecha, null, Modifier.padding(start = 4.dp).size(18.dp), tint = A.Tenue)
            }
        }
    }
}

/** Las esquinas de las portadas, según «Bordes de portada» (Ajustes › Personalización). */
fun esquinas(dp: Int): Shape = RoundedCornerShape((dp * com.nocheconfy.apolus.datos.Op.bordes.v).dp)

/** «De dónde» suena, entre comillas (las búsquedas ya las traen: «así»). */
fun entreComillas(t: String) = if (t.startsWith("«")) t else "«$t»"

/** Un aviso pequeño que aparece un momento encima del mini reproductor. */
object Avisos {
    var texto by mutableStateOf<String?>(null)
        private set
    var vez by mutableIntStateOf(0)
        private set

    fun decir(t: String) {
        texto = t
        vez++
    }

    fun quitar() { texto = null }
}

/** Lo que hace deslizar una canción a un lado (Ajustes › Personalización › Gestos). */
data class AccionGesto(val clave: String, val corto: String, val largo: String, val icono: ImageVector, val color: Color)

val ACCIONES_GESTO = listOf(
    AccionGesto("cola", "Cola", "Añadir a la cola", Ic.Cola, Color(0xFF30B35A)),
    AccionGesto("despues", "Siguiente", "Poner la siguiente", Ic.Avanzar, Color(0xFF8E6CF0)),
    AccionGesto("favorita", "Me gusta", "Me gusta", Ic.Corazon, Color(0xFFE5486A)),
    AccionGesto("nada", "Nada", "Nada", Ic.Cerrar, Color(0xFF3A3A3F)),
)

private fun hacerGesto(clave: String, c: Cancion) {
    when (clave) {
        "cola" -> { Mando.alFinal(c); Avisos.decir("«${c.titulo}», al final de la cola") }
        "despues" -> { Mando.despues(c); Avisos.decir("«${c.titulo}» sonará la siguiente") }
        "favorita" -> {
            com.nocheconfy.apolus.datos.EnRed.recordar(listOf(c))
            com.nocheconfy.apolus.datos.Favoritas.alternar(c.id)
            val si = c.id in com.nocheconfy.apolus.datos.Favoritas.datos.value
            Avisos.decir(if (si) "Añadida a tus favoritas" else "Quitada de tus favoritas")
        }
    }
}

@Composable
fun FilaCancion(c: Cancion, sonando: Boolean, modifier: Modifier = Modifier, numero: Int? = null, derecha: @Composable (() -> Unit)? = null, alTocar: () -> Unit) {
    val der = com.nocheconfy.apolus.datos.Op.gestoDerecha.v
    val izq = com.nocheconfy.apolus.datos.Op.gestoIzquierda.v
    val corrida = remember { Animatable(0f) }
    val alcance = rememberCoroutineScope()
    val vibrar = LocalHapticFeedback.current
    val umbral = with(LocalDensity.current) { 110.dp.toPx() }
    var pasado by remember { mutableStateOf(false) }
    // en el PC: por columnas (título, álbum, duración), se resalta al pasar el ratón y no se desliza (con el ratón se
    // dispararía sin querer)
    val ancha = LocalFilaAncha.current
    val escritorio = LocalEscritorio.current
    val encima = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val hover by encima.collectIsHoveredAsState()
    val fondoFila by androidx.compose.animation.animateColorAsState(
        if (sonando) A.Vidrio else if (hover) Color.White.copy(alpha = 0.055f) else Color.White.copy(alpha = 0f),
        tween(if (hover) 140 else 240), label = "fila",
    )
    Box(modifier.fillMaxWidth().entrada(10.dp)) {
        val x = corrida.value
        if (x != 0f) {
            val accion = ACCIONES_GESTO.firstOrNull { it.clave == (if (x > 0) der else izq) }
            if (accion != null && accion.clave != "nada") {
                val f = (kotlin.math.abs(x) / umbral).coerceIn(0f, 1f)
                Row(
                    Modifier.matchParentSize().padding(vertical = 4.dp, horizontal = 4.dp),
                    horizontalArrangement = if (x > 0) Arrangement.Start else Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // la pastilla crece con el dedo: primero el icono y, cuando cabe, su nombre
                    val ancho = with(LocalDensity.current) { kotlin.math.abs(x).toDp() }
                    Row(
                        Modifier.width(ancho.coerceAtLeast(44.dp)).fillMaxHeight().graphicsLayer { alpha = 0.4f + 0.6f * f }
                            .clip(CircleShape).background(if (pasado) accion.color else accion.color.copy(alpha = 0.6f)).padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                    ) {
                        Icon(accion.icono, null, Modifier.size(20.dp), tint = Color.White)
                        if (ancho > 165.dp) Text(accion.largo, style = cuerpo(14, Color.White, FontWeight.SemiBold),
                            modifier = Modifier.padding(start = 8.dp), maxLines = 1)
                    }
                }
            }
        }
        Row(
            Modifier.fillMaxWidth().graphicsLayer { translationX = corrida.value }.clip(RoundedCornerShape(18.dp))
                .background(if (corrida.value != 0f && !sonando) Color.Black else fondoFila)
                .hoverable(encima)
                // botón derecho o mantener el dedo: el menú de la canción
                .menuCancion(c)
                .pointerInput(der, izq, escritorio) {
                    // con ratón no se desliza; en la tablet (diseño ancho, pero con el dedo), sí
                    if (escritorio && !Tactil.si) return@pointerInput
                    detectHorizontalDragGestures(
                        onDragEnd = {
                            val v = corrida.value
                            val accion = if (v > 0) der else izq
                            if (kotlin.math.abs(v) >= umbral) hacerGesto(accion, c)
                            pasado = false
                            alcance.launch { corrida.animateTo(0f, spring(dampingRatio = 0.7f, stiffness = 500f)) }
                        },
                        onDragCancel = { pasado = false; alcance.launch { corrida.animateTo(0f) } },
                    ) { cambio, d ->
                        val v = corrida.value
                        val lado = if (v + d > 0) der else izq
                        if (lado == "nada" && kotlin.math.abs(v) < 1f) return@detectHorizontalDragGestures
                        cambio.consume()
                        // más allá del umbral, cuesta más (como una goma)
                        val freno = if (kotlin.math.abs(v) > umbral) 0.35f else 1f
                        val nuevo = (v + d * freno).let { if (lado == "nada") 0f else it }
                        val ahora = kotlin.math.abs(nuevo) >= umbral
                        if (ahora != pasado) {
                            pasado = ahora
                            if (ahora) vibrar.performHapticFeedback(HapticFeedbackType.LongPress)
                        }
                        alcance.launch { corrida.snapTo(nuevo) }
                    }
                }
                .clickable(onClick = alTocar).padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (numero != null) Text("$numero", style = titulo(20), modifier = Modifier.width(30.dp))
            Box(Modifier.size(52.dp)) {
                Portada(c, Modifier.fillMaxSize(), lado = 96, forma = esquinas(12))
                androidx.compose.animation.AnimatedVisibility(sonando, Modifier.fillMaxSize(),
                    enter = androidx.compose.animation.fadeIn(tween(220)), exit = androidx.compose.animation.fadeOut(tween(180))) {
                    Box(Modifier.fillMaxSize().clip(esquinas(12)).background(Color(0x73000000)), contentAlignment = Alignment.Center) {
                        Ecualizador(Modifier.size(18.dp))
                    }
                }
            }
            Column(Modifier.weight(if (ancha) 1.3f else 1f).padding(horizontal = 12.dp)) {
                Text(c.titulo, style = cuerpo(16, if (sonando) A.Acento else A.Texto, FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    // delante: descargada / en tu disco, y la etiqueta «IA» si lo parece
                    MarcasFila(c)
                    // en la tabla del PC, cada artista lleva a su página
                    if (ancha) TextoArtistas(c.artista, cuerpo(13, A.Tenue))
                    else Text("${c.artista} · ${tiempo(c.duracion)}", style = cuerpo(13, A.Tenue), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            if (ancha) {
                if (!LocalSinAlbum.current) Text(c.album, style = cuerpo(14, A.Tenue), maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(end = 16.dp))
                if (LocalConFecha.current) Text(fechaCorta(c.anadida), style = cuerpo(14, A.Tenue), maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.width(128.dp).padding(end = 12.dp))
                Text(tiempo(c.duracion), style = cuerpo(14, A.Tenue), maxLines = 1, textAlign = androidx.compose.ui.text.style.TextAlign.End,
                    modifier = Modifier.width(52.dp).padding(end = 8.dp))
            }
            derecha?.invoke()
            // con el dedo: los tres puntos abren el menú de la canción, como en Spotify (mantener el dedo también lo abre)
            if (derecha == null && !ancha) {
                val lista = LocalListaDeCancion.current
                BotonIcono(Ic.Mas, "Más opciones", Modifier.padding(start = 2.dp), tam = 38.dp, iconoTam = 20.dp,
                    fondo = Color.Transparent, color = A.Tenue) { MenuCancion.abrir(c, null, lista) }
            }
        }
    }
}

/** Las tres barras de «sonando», moviéndose. */
@Composable
fun Ecualizador(modifier: Modifier = Modifier, color: Color = Color.White) {
    val t by produceState(0f) {
        while (true) {
            value = (System.nanoTime() / 1_000_000 % 100_000) / 1000f
            delay(33)
        }
    }
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.Bottom) {
        for (k in 0 until 3) {
            val alto = 0.35f + 0.65f * ((kotlin.math.sin((t * 7 + k * 2.1)).toFloat() + 1) / 2)
            Box(Modifier.weight(1f).fillMaxHeight(alto).clip(RoundedCornerShape(1.dp)).background(color))
        }
    }
}

fun tiempo(ms: Long): String {
    val s = (ms / 1000).coerceAtLeast(0)
    return "%d:%02d".format(s / 60, s % 60)
}

private val MESES_CORTOS = listOf("ene", "feb", "mar", "abr", "may", "jun", "jul", "ago", "sept", "oct", "nov", "dic")

/** Cuándo se añadió, dicho corto: «hoy», «hace 3 días» o «12 dic 2025» (vacío si no se sabe). */
fun fechaCorta(ms: Long): String {
    if (ms <= 0) return ""
    val dias = ((System.currentTimeMillis() - ms) / 86_400_000L).toInt()
    return when {
        dias <= 0 -> "Hoy"
        dias == 1 -> "Ayer"
        dias < 7 -> "Hace $dias días"
        else -> {
            val f = java.time.Instant.ofEpochMilli(ms).atZone(java.time.ZoneId.systemDefault()).toLocalDate()
            "${f.dayOfMonth} ${MESES_CORTOS[f.monthValue - 1]} ${f.year}"
        }
    }
}

/** La posición de la canción, al día (cada 100 ms mientras suena). */
@Composable
fun rememberPosicion(sonando: Boolean): State<Long> = produceState(Mando.posicion(), sonando) {
    while (true) {
        value = Mando.posicion()
        delay(if (sonando) 100 else 500)
    }
}

/**
 * La barra de la canción con su círculo: se arrastra viendo el tiempo al que se va, y al soltar salta ahí.
 */
@Composable
fun BarraCancion(posicion: Long, duracion: Long, modifier: Modifier = Modifier, color: Color = Color.White, estilo: String = "fina") {
    if (estilo == "nada") return
    var arrastrando by remember { mutableStateOf(false) }
    var fraccion by remember { mutableFloatStateOf(0f) }
    val f = if (arrastrando) fraccion else if (duracion > 0) (posicion.toFloat() / duracion).coerceIn(0f, 1f) else 0f
    val densidad = LocalDensity.current
    Column(modifier) {
        BoxWithConstraints(
            Modifier.fillMaxWidth().height(28.dp)
                .pointerInput(duracion) {
                    detectTapGestures { o -> if (duracion > 0) Mando.saltar((o.x / size.width * duracion).toLong()) }
                }
                .pointerInput(duracion) {
                    detectHorizontalDragGestures(
                        onDragStart = { o -> arrastrando = true; fraccion = (o.x / size.width).coerceIn(0f, 1f) },
                        onDragEnd = { if (duracion > 0) Mando.saltar((fraccion * duracion).toLong()); arrastrando = false },
                        onDragCancel = { arrastrando = false },
                    ) { cambio, _ -> fraccion = (cambio.position.x / size.width).coerceIn(0f, 1f) }
                },
            contentAlignment = Alignment.CenterStart,
        ) {
            val ancho = maxWidth
            when (estilo) {
                "onda" -> BarraOnda(f, color, arrastrando)
                "puntos" -> BarraPuntos(f, color)
                else -> {
                    // como en Mochy: una barra sin bola, que engorda al arrastrarla («gruesa», más gorda siempre)
                    val grosor = if (estilo == "gruesa") (if (arrastrando) 18.dp else 14.dp) else if (arrastrando) 12.dp else 7.dp
                    Box(Modifier.fillMaxWidth().height(grosor).clip(RoundedCornerShape(9.dp)).background(Color.White.copy(alpha = 0.22f))) {
                        Box(Modifier.width(ancho * f).fillMaxHeight().background(color))
                    }
                }
            }
            if (arrastrando) Box(
                Modifier.offset { IntOffset((with(densidad) { (ancho * f - 11.dp).toPx() }).roundToInt(), 0) }
                    .size(22.dp).clip(CircleShape).background(Color.White)
            )
        }
        Row(Modifier.fillMaxWidth().padding(top = 2.dp)) {
            Text(tiempo(if (arrastrando) (fraccion * duracion).toLong() else posicion), style = cuerpo(13, if (arrastrando) A.Texto else A.Suave, if (arrastrando) FontWeight.Bold else FontWeight.Normal))
            Spacer(Modifier.weight(1f))
            Text(tiempo(duracion), style = cuerpo(13, A.Suave))
        }
    }
}

/** La barra ondulada: lo que ya ha sonado es una onda que se mueve; lo que falta, una línea fina. */
@Composable
private fun BarraOnda(f: Float, color: Color, arrastrando: Boolean) {
    val fase by androidx.compose.animation.core.rememberInfiniteTransition(label = "onda").animateFloat(
        0f, (2 * Math.PI).toFloat(),
        androidx.compose.animation.core.infiniteRepeatable(androidx.compose.animation.core.tween(1400, easing = androidx.compose.animation.core.LinearEasing)),
        label = "fase",
    )
    androidx.compose.foundation.Canvas(Modifier.fillMaxWidth().height(24.dp)) {
        val y = size.height / 2
        val hasta = size.width * f
        val g = (if (arrastrando) 5f else 3.5f) * density
        drawLine(Color.White.copy(alpha = 0.22f), androidx.compose.ui.geometry.Offset(hasta, y), androidx.compose.ui.geometry.Offset(size.width, y),
            strokeWidth = g, cap = androidx.compose.ui.graphics.StrokeCap.Round)
        val camino = androidx.compose.ui.graphics.Path()
        var x = 0f
        val largo = 26f * density
        val alto = 4.5f * density
        camino.moveTo(0f, y + kotlin.math.sin(fase.toDouble()).toFloat() * alto)
        while (x < hasta) {
            x = minOf(hasta, x + 2f * density)
            camino.lineTo(x, y + kotlin.math.sin((x / largo * 2 * Math.PI.toFloat() + fase).toDouble()).toFloat() * alto)
        }
        drawPath(camino, color, style = androidx.compose.ui.graphics.drawscope.Stroke(g, cap = androidx.compose.ui.graphics.StrokeCap.Round))
    }
}

/** La barra de puntos: los ya sonados, encendidos. */
@Composable
private fun BarraPuntos(f: Float, color: Color) {
    androidx.compose.foundation.Canvas(Modifier.fillMaxWidth().height(16.dp)) {
        val paso = 9f * density
        val n = (size.width / paso).toInt().coerceAtLeast(2)
        val sep = size.width / (n - 1)
        for (i in 0 until n) {
            val x = i * sep
            val hecho = x <= size.width * f
            drawCircle(if (hecho) color else Color.White.copy(alpha = 0.22f), (if (hecho) 2.8f else 2.2f) * density,
                androidx.compose.ui.geometry.Offset(x, size.height / 2))
        }
    }
}

/** Una pastilla de opción (las pestañas de Biblioteca, Buscar…). */
@Composable
fun Pastilla(texto: String, elegida: Boolean, alTocar: () -> Unit) {
    val fondo by androidx.compose.animation.animateColorAsState(if (elegida) A.Acento else A.VidrioFuerte, tween(220, easing = Salida), label = "pastilla")
    val tinta by androidx.compose.animation.animateColorAsState(if (elegida) A.SobreAcento else A.Texto, tween(220, easing = Salida), label = "tinta")
    Box(
        Modifier.height(38.dp).pulsable(hundir = 0.95f, alTocar = alTocar).clip(RoundedCornerShape(19.dp)).background(fondo)
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center,
    ) { Text(texto, style = cuerpo(14, tinta, if (elegida) FontWeight.SemiBold else FontWeight.Medium)) }
}

@Composable
fun Vacio(texto: String, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
        Text(texto, style = cuerpo(15, A.Tenue))
    }
}


private object SinFirma

/**
 * Una fila (LazyRow con claves) que estaba al principio sigue al principio cuando le entra algo delante: la canción
 * que acabas de poner en Eco, las mezclas que llegan antes de «Tus ondas». Sin esto la fila se queda pegada a la que
 * antes iba primera y lo nuevo entra por la izquierda, fuera de la vista (y la primera tarjeta sale cortada).
 */
@Composable
fun SeguirAlPrincipio(lista: androidx.compose.foundation.lazy.LazyListState, firma: Any?) {
    val alPrincipio by androidx.compose.runtime.remember(lista) {
        androidx.compose.runtime.derivedStateOf { lista.firstVisibleItemIndex == 0 && lista.firstVisibleItemScrollOffset == 0 }
    }
    val vista = androidx.compose.runtime.remember { arrayOf<Any?>(SinFirma) }
    if (vista[0] != firma) {
        if (vista[0] !== SinFirma && alPrincipio) lista.requestScrollToItem(0)
        vista[0] = firma
    }
}

/**
 * [v], o el de la vez anterior si es igual. Compose compara por instancia lo que se pasa a cada pieza: una lista nueva
 * con lo mismo (Eco y Olimpo se rehacen cada 15 s de música) la volvía a pintar entera, y eso se notaba al bajar.
 */
@Composable
fun <T> estable(v: T): T {
    val guardado = androidx.compose.runtime.remember { arrayOfNulls<Any?>(1).also { it[0] = v } }
    if (guardado[0] != v) guardado[0] = v
    @Suppress("UNCHECKED_CAST")
    return guardado[0] as T
}
