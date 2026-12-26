// La letra a tu gusto, como el visor de letras de Elysium para Android: los fondos (la portada, colores vivos, aurora, ondas,
// estrellas y los que bailan con la música: latido, anillos, barras gigantes, lava, túnel y rayos), el visualizador,
// el borde de luz alrededor de la pantalla, el disco que gira y los tipos de letra. Y el panel «Personalizar», con
// las mismas pestañas que en Elysium para Android (Diseño, Fondo, Visual, Letra, Efectos, Barra, Borde): cada cambio se ve al momento.
package com.nocheconfy.apolus.ui

import com.nocheconfy.apolus.plataforma.rememberElegirFuente
import com.nocheconfy.apolus.plataforma.menosMovimiento
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import com.nocheconfy.apolus.plataforma.Atras
import com.nocheconfy.apolus.datos.FuentesPropias
import androidx.compose.material3.Icon
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.TextStyle
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.border
import com.nocheconfy.apolus.plataforma.Reloj
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import com.nocheconfy.apolus.plataforma.LocalContexto
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.Typeface
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nocheconfy.apolus.plataforma.Fuentes
import com.nocheconfy.apolus.datos.Cancion
import com.nocheconfy.apolus.datos.Op
import com.nocheconfy.apolus.datos.OpNum
import com.nocheconfy.apolus.datos.OpSi
import com.nocheconfy.apolus.datos.OpTexto
import com.nocheconfy.apolus.datos.Portadas
import com.nocheconfy.apolus.datos.restablecerLetra
import com.nocheconfy.apolus.musica.Espectro
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

// ---------------------------------------------------------------- las opciones (como en Elysium para Android)

val DISENOS = listOf("cabecera" to "Cabecera", "limpio" to "Solo letra", "vinilo" to "Vinilo")
val FONDOS = listOf("portada" to "Portada difuminada", "color" to "Colores vivos", "aurora" to "Aurora", "ondas" to "Ondas",
    "estrellas" to "Estrellas", "negro" to "Negro")
val FONDOS_BAILAN = listOf("latido" to "Latido", "anillos" to "Anillos", "gigantes" to "Barras gigantes", "lava" to "Lava",
    "tunel" to "Túnel", "rayos" to "Rayos")
val VELOS = listOf("suave" to "Suave", "medio" to "Medio", "fuerte" to "Fuerte")
val VISUALES = listOf("nada" to "Ninguno", "barras" to "Barras", "bloques" to "Bloques", "espejo" to "Espejo", "linea" to "Línea",
    "onda" to "Onda", "puntos" to "Puntos")
val VISUAL_POS = listOf("abajo" to "Abajo, sobre los botones", "detras" to "Detrás de la letra, en grande")
val VISUAL_COLORES = listOf("degradado" to "Degradado", "altura" to "Según la altura", "acento" to "Solo un color")
val FUENTES = listOf("intertight" to "Inter Tight", "inter" to "Inter", "unbounded" to "Unbounded", "bricolage" to "Bricolage",
    "sistema" to "Sistema", "condensada" to "Condensada", "serifa" to "Con serifa", "mono" to "Monoespaciada",
    "manuscrita" to "Manuscrita", "informal" to "Informal")
val GROSORES = listOf("fina" to "Fina", "normal" to "Normal", "negrita" to "Negrita", "extra" to "Extra")
val ALINEACIONES = listOf("izq" to "Izquierda", "centro" to "Centro", "der" to "Derecha")
val POSICIONES = listOf("arriba" to "Arriba", "tercio" to "Un poco arriba", "centro" to "En el centro")
val CERCANAS = listOf("todas" to "Toda la letra", "cinco" to "Cinco líneas", "tres" to "Tres líneas", "una" to "Solo la de ahora")
val COLORES_LETRA = listOf("blanco" to "Blanco", "portada" to "De la portada", "vivos" to "Colores vivos")
val EFECTOS_LETRA = listOf("brillo" to "Brillo", "karaoke" to "Karaoke por palabras", "letra" to "Karaoke letra a letra",
    "crece" to "Crece", "acento" to "En el color de la portada", "nada" to "Sin efecto")
val CAMBIOS = listOf("desliza" to "Desliza", "fundido" to "Fundido", "zoom" to "Zoom", "golpe" to "De golpe")
val AVANCES = listOf("fina" to "Fina", "gruesa" to "Gruesa", "onda" to "Ondulada", "puntos" to "Puntos", "nada" to "Sin barra")
val BORDES = listOf("nada" to "Sin borde", "musica" to "Colores de la música", "arcoiris" to "Arcoíris", "blanco" to "Blanco")
val BORDE_MOVS = listOf("giro" to "Luz que gira", "degradado" to "Degradado que gira", "latido" to "Latido")

fun pesoLetra(): Int = when (Op.letGrosor.v) { "fina" -> 300; "normal" -> 500; "negrita" -> 700; else -> 800 }

/** El tipo de letra elegido, con su grosor (las variables, al grosor exacto). */
fun familiaLetra(clave: String, peso: Int): FontFamily = Fuentes.familia(clave, peso)

/** Los tres colores de la portada (para los fondos, el visualizador y el borde). */
@Composable
fun rememberPaleta(c: Cancion, tinte: Color): State<List<Color>> {
    val ctx = LocalContexto.current
    return produceState(listOf(tinte, lerp(tinte, Color.White, 0.3f), lerp(tinte, Color.Black, 0.3f)), c.id) {
        Portadas.paleta(ctx, c)?.let { p -> value = p.map { Color(it) } }
    }
}

/** El reloj de los dibujos: cambia en cada fotograma (solo mientras se ve). */
@Composable
private fun rememberReloj(): State<Long> = produceState(Reloj.ms()) {
    while (true) withFrameMillis { value = Reloj.ms() }
}

// ---------------------------------------------------------------- el fondo

private class EstadoFondo {
    val inicio = Reloj.ms()
    var antes = inicio
    val estrellas = ArrayList<FloatArray>()
    val anillos = ArrayList<FloatArray>()
    var golpesVistos = 0
    var viaje = 0f
    var giro = 0f
    var gigantes = FloatArray(28)
    val falsos = FloatArray(Espectro.BANDAS)
}

/**
 * Una música inventada para las muestras del panel cuando no suena nada: un bombo cada 0,6 s y unas bandas que suben
 * y bajan, para que se vea cómo bailaría cada fondo, visualizador o borde.
 */
private object Falso {
    private const val GOLPE = 0.6f
    fun graves(t: Float) = 0.34f + 0.3f * golpe(t) + 0.08f * sin(t * 1.3f)
    fun medios(t: Float) = 0.32f + 0.16f * sin(t * 1.7f + 1f) + 0.08f * sin(t * 4.1f)
    fun agudos(t: Float) = 0.24f + 0.14f * sin(t * 2.9f + 2f)
    fun golpe(t: Float): Float = max(0f, 1f - ((t / GOLPE) % 1f) * 3.2f)
    fun golpes(t: Float): Int = (t / (GOLPE * 2)).toInt()
    fun nivel(i: Int, n: Int, t: Float): Float {
        val x = i / max(1f, n - 1f)
        val base = 0.62f - 0.4f * x + 0.22f * golpe(t) * (1 - x)
        val mueve = 0.18f * sin(t * 2.3f + i * 0.7f) + 0.12f * sin(t * 3.7f + i * 1.9f)
        return (base + mueve).coerceIn(0.04f, 1f)
    }
    fun niveles(t: Float, dentro: FloatArray): FloatArray {
        for (i in dentro.indices) dentro[i] = nivel(i, dentro.size, t)
        return dentro
    }
    fun bandas(t: Float, dentro: FloatArray): FloatArray = niveles(t, dentro)
}

private fun nuevaEstrella(cualquiera: Boolean) = floatArrayOf(
    (Math.random().toFloat() - 0.5f) * 2f, (Math.random().toFloat() - 0.5f) * 2f,
    if (cualquiera) 0.1f + Math.random().toFloat() * 0.9f else 1f, (Math.random() * 3).toInt().toFloat(),
)

/**
 * Lo que se ve detrás de la letra (si es «Portada difuminada», ya lo pinta el reproductor). Con [clave], [velo] y
 * [escala] se dibuja otro fondo en pequeño (las muestras del panel «Personalizar»); con [muestra], si no suena nada,
 * baila con una música inventada para que se vea cómo es.
 */
@Composable
fun FondoVisor(
    paleta: List<Color>, suena: Boolean, modifier: Modifier = Modifier, clave: String? = null, velo: String? = null,
    escala: Float = 1f, muestra: Boolean = false, reloj: State<Long>? = null,
) {
    val modo = clave ?: Op.visFondo.v
    if (modo == "portada") return
    val relojEstado = reloj ?: rememberReloj()
    val e = remember { EstadoFondo() }
    Canvas(modifier.fillMaxSize()) {
        val ahora = relojEstado.value
        val dt = min(0.05f, (ahora - e.antes) / 1000f)
        e.antes = ahora
        val t = (ahora - e.inicio) / 1000f
        if (modo == "negro") { drawRect(Color.Black); return@Canvas }
        val d = density * escala
        val falso = muestra && !suena
        val vivo = suena || falso
        Espectro.sensibilidad = Op.visReaccion.v
        val n = if (falso) Falso.niveles(t, e.falsos) else Espectro.leer(suena)
        val gr = if (falso) Falso.graves(t) else Espectro.graves
        val me = if (falso) Falso.medios(t) else Espectro.medios
        val ag = if (falso) Falso.agudos(t) else Espectro.agudos
        val go = if (falso) Falso.golpe(t) else Espectro.golpe
        val w = size.width
        val h = size.height
        val c = Offset(w / 2, h / 2)
        drawRect(lerp(Color(0xFF06060C), paleta[0], 0.1f))
        when (modo) {
            "color" -> {
                // tres manchas grandes de luz que pasean despacio y se hinchan con el sonido
                val fuerza = floatArrayOf(gr, me, ag)
                for (i in 0..2) {
                    val cx = w * (0.5f + 0.38f * sin(t * (0.07f + i * 0.023f) + i * 2.1f))
                    val cy = h * (0.5f + 0.36f * cos(t * (0.06f + i * 0.019f) + i * 1.3f))
                    val r = max(w, h) * (0.5f + 0.06f * i + fuerza[i] * 0.25f)
                    drawCircle(Brush.radialGradient(listOf(paleta[i].copy(alpha = min(0.9f, 0.56f + fuerza[i] * 0.38f)), Color.Transparent), Offset(cx, cy), r), r, Offset(cx, cy))
                }
            }
            "aurora" -> for (i in 0..3) {
                // cortinas de luz que avanzan, más altas con los medios
                val y0 = h * (0.2f + i * 0.09f)
                val amp = h * (0.035f + me * 0.05f) * (1 - i * 0.12f)
                val largo = w / (2.2f + i * 0.6f)
                val fase = t * (0.25f + i * 0.07f)
                val ruta = Path().apply {
                    moveTo(0f, h)
                    var x = 0f
                    while (true) {
                        val xx = min(x, w)
                        lineTo(xx, y0 + sin(xx / largo * 2 * PI.toFloat() - fase * 2 * PI.toFloat()) * amp +
                            sin(xx / (largo * 0.43f) * 2 * PI.toFloat() - fase * 4.3f) * amp * 0.28f)
                        if (xx >= w) break
                        x += max(6f, w / 120f)
                    }
                    lineTo(w, h); close()
                }
                val col = paleta[i % 3]
                drawPath(ruta, Brush.verticalGradient(listOf(col.copy(alpha = min(0.86f, 0.38f + me * 0.44f + go * 0.19f)), col.copy(alpha = 0.09f), Color.Transparent),
                    y0 - h * 0.08f, y0 + h * 0.55f))
            }
            "ondas" -> for (i in 0..2) {
                // olas abajo, que corren y crecen con los graves
                val y0 = h * (0.62f + i * 0.1f)
                val largo = w / (1.6f + i * 0.7f)
                val amp = h * (0.03f + gr * 0.09f)
                val ruta = Path().apply {
                    moveTo(0f, h)
                    var x = 0f
                    while (true) {
                        val xx = min(x, w)
                        lineTo(xx, y0 + sin(xx / largo * 2 * PI.toFloat() - t * (0.9f + i * 0.35f)) * amp)
                        if (xx >= w) break
                        x += max(6f, w / 120f)
                    }
                    lineTo(w, h); close()
                }
                drawPath(ruta, Brush.verticalGradient(listOf(paleta[i].copy(alpha = 0.56f), paleta[i].copy(alpha = 0.06f)), y0 - h * 0.08f, h))
            }
            "estrellas" -> {
                // estrellas que salen del centro, más deprisa cuanto más fuerte suena
                if (e.estrellas.isEmpty()) repeat(260) { e.estrellas += nuevaEstrella(true) }
                val vel = (0.05f + (gr + me) * 0.45f + go * 0.6f) * if (vivo) 1f else 0.3f
                for (i in e.estrellas.indices) {
                    val s = e.estrellas[i]
                    s[2] -= vel * dt
                    if (s[2] <= 0.02f) { e.estrellas[i] = nuevaEstrella(false); continue }
                    val sx = w / 2 + s[0] / s[2] * w * 0.5f
                    val sy = h / 2 + s[1] / s[2] * h * 0.5f
                    if (sx < 0 || sy < 0 || sx > w || sy > h) { e.estrellas[i] = nuevaEstrella(false); continue }
                    drawCircle(paleta[s[3].toInt()].copy(alpha = (60 + (1 - s[2]) * 195) / 255f), max(1f, (1 - s[2]) * density * max(escala, 0.85f) * 2.8f), Offset(sx, sy))
                }
                val r = max(w, h) * 0.4f
                drawCircle(Brush.radialGradient(listOf(paleta[1].copy(alpha = min(0.78f, 0.16f + gr * 0.44f)), Color.Transparent), c, r), r, c)
            }
            "latido" -> {
                // un resplandor desde el centro que late con los graves
                val r = max(w, h) * (0.35f + gr * 0.45f + go * 0.2f)
                drawCircle(Brush.radialGradient(0f to paleta[1].copy(alpha = min(0.94f, 0.44f + gr * 0.5f)), 0.5f to paleta[0].copy(alpha = min(0.78f, 0.25f + me * 0.38f)),
                    1f to Color.Transparent, center = c, radius = r), r, c)
            }
            "anillos" -> {
                // un anillo nuevo en cada golpe, que se abre y se apaga
                val golpes = if (falso) Falso.golpes(t) else Espectro.golpes
                if (golpes != e.golpesVistos) {
                    e.golpesVistos = golpes
                    e.anillos += floatArrayOf(0f, min(1f, (if (falso) 0.75f else Espectro.golpe) * Op.visReaccion.v), (e.anillos.size % 3).toFloat())
                }
                val maximo = hypot(w, h) / 2
                val it = e.anillos.iterator()
                while (it.hasNext()) {
                    val a = it.next()
                    a[0] += dt * (0.45f + a[1] * 0.4f)
                    if (a[0] > 1) { it.remove(); continue }
                    drawCircle(paleta[a[2].toInt()].copy(alpha = 0.9f * (1 - a[0]) * (0.4f + a[1] * 0.6f)), maximo * a[0], c,
                        style = Stroke(d * (3 + a[1] * 10) * (1 - a[0] * 0.6f)))
                }
                val r = max(w, h) * 0.3f
                drawCircle(Brush.radialGradient(listOf(paleta[1].copy(alpha = min(0.63f, 0.13f + gr * 0.38f)), Color.Transparent), c, r), r, c)
            }
            "gigantes" -> {
                // el espectro en barras enormes y suaves, de borde a borde
                e.gigantes = if (falso) Falso.bandas(t, e.gigantes) else Espectro.bandas(e.gigantes.size, e.gigantes)
                val ancho = w / e.gigantes.size
                for (i in e.gigantes.indices) {
                    val alto = max(h * 0.04f, min(1f, e.gigantes[i]) * h * 0.85f)
                    val col = lerp(paleta[0], paleta[2], i / (e.gigantes.size - 1f))
                    drawRect(Brush.verticalGradient(listOf(col.copy(alpha = 0.63f), col.copy(alpha = 0.06f)), h - alto, h),
                        Offset(i * ancho + d, h - alto), Size(ancho - 2 * d, alto))
                }
            }
            "lava" -> for (i in 0..5) {
                // burbujas de lava: cada una sigue una parte del sonido y crece con ella
                val f = if (i < 2) gr else if (i < 4) me else ag
                val cx = w * (0.5f + 0.42f * sin(t * (0.11f + i * 0.031f) + i * 1.7f))
                val cy = h * (0.5f + 0.4f * sin(t * (0.08f + i * 0.027f) + i * 2.9f))
                val r = min(w, h) * (0.16f + f * 0.32f)
                drawCircle(Brush.radialGradient(0f to paleta[i % 3].copy(alpha = 0.88f), 0.6f to paleta[i % 3].copy(alpha = 0.44f), 1f to Color.Transparent,
                    center = Offset(cx, cy), radius = r), r, Offset(cx, cy))
            }
            "tunel" -> {
                // aros que vienen hacia ti, más deprisa cuanto más fuerte suena
                e.viaje += dt * (0.25f + (gr + me) * 1.2f + go * 1.5f) * if (vivo) 1f else 0.2f
                val maximo = hypot(w, h) / 2
                for (k in 0 until 14) {
                    val z = ((k / 14f) + e.viaje) % 1f
                    val r = maximo * z * z
                    drawRoundRect(paleta[k % 3].copy(alpha = (40 + z * 180) / 255f), Offset(w / 2 - r * 1.4f, h / 2 - r), Size(r * 2.8f, r * 2),
                        CornerRadius(r * 0.3f), style = Stroke(d * (1 + z * 6)))
                }
            }
            "rayos" -> {
                // rayos de luz desde el centro, que giran y se alargan con el sonido
                e.giro += dt * (6 + me * 30)
                val largo = hypot(w, h)
                for (k in 0 until 18) {
                    val f = n[(k * 3) % Espectro.BANDAS] * Op.visReaccion.v
                    val a = Math.toRadians((e.giro + k * 20f).toDouble())
                    val ancho = Math.toRadians((3 + f * 7).toDouble())
                    val ruta = Path().apply {
                        moveTo(c.x, c.y)
                        lineTo(c.x + cos(a - ancho).toFloat() * largo, c.y + sin(a - ancho).toFloat() * largo)
                        lineTo(c.x + cos(a + ancho).toFloat() * largo, c.y + sin(a + ancho).toFloat() * largo)
                        close()
                    }
                    drawPath(ruta, Brush.radialGradient(listOf(paleta[k % 3].copy(alpha = min(0.78f, 0.25f + f * 0.56f)), Color.Transparent), c, largo * (0.3f + f * 0.5f)))
                }
            }
        }
        // el velo: oscurece para que la letra se lea bien
        drawRect(Color.Black.copy(alpha = when (velo ?: Op.visVelo.v) { "suave" -> 0.22f; "fuerte" -> 0.6f; else -> 0.4f }))
        if (Op.visDestellos.v && go > 0.05f) drawRect(Color.White.copy(alpha = go * 0.16f))
    }
}

// ---------------------------------------------------------------- el visualizador

/** El visualizador. Con [clave], [colores], [cantidad] y [escala], otro en pequeño (las muestras del panel), como en [FondoVisor]. */
@Composable
fun Visualizador(
    paleta: List<Color>, suena: Boolean, modifier: Modifier = Modifier, detras: Boolean = false, clave: String? = null,
    colores: String? = null, cantidad: Int? = null, escala: Float = 1f, muestra: Boolean = false, reloj: State<Long>? = null,
) {
    val modo = clave ?: Op.visVisual.v
    if (modo == "nada") return
    val relojEstado = reloj ?: rememberReloj()
    val buf = remember { mutableStateOf(FloatArray(0)) }
    val inicio = remember { Reloj.ms() }
    Canvas(modifier) {
        val t = (relojEstado.value - inicio) / 1000f
        val d = density * escala
        val falso = muestra && !suena
        Espectro.sensibilidad = Op.visReaccion.v
        if (!falso) Espectro.leer(suena)
        val n = (cantidad ?: Op.visCantidad.v.toInt()).coerceIn(8, 64)
        val dentro = if (buf.value.size == n) buf.value else FloatArray(n)
        val v = (if (falso) Falso.niveles(t, dentro) else Espectro.bandas(n, dentro)).also { buf.value = it }
        val w = size.width
        val h = size.height
        val alfa = if (detras) 0.4f else 0.95f
        fun color(i: Int, nivel: Float): Color = when (colores ?: Op.visVisualColor.v) {
            "altura" -> lerp(paleta[0], Color.White, nivel.coerceIn(0f, 1f) * 0.85f)
            "acento" -> paleta[0]
            else -> lerp(paleta[0], paleta[2], i / max(1f, n - 1f))
        }.copy(alpha = alfa)
        val paso = w / n
        val ancho = paso * 0.62f
        when (modo) {
            "barras" -> for (i in 0 until n) {
                val alto = max(3f * d, v[i] * h)
                drawRoundRect(color(i, v[i]), Offset(i * paso + (paso - ancho) / 2, h - alto), Size(ancho, alto), CornerRadius(ancho / 2))
            }
            "bloques" -> {
                val lado = ancho
                val filas = (h / (lado * 1.3f)).toInt().coerceAtLeast(3)
                for (i in 0 until n) {
                    val encendidos = (v[i] * filas).toInt().coerceAtLeast(1)
                    for (f in 0 until encendidos) {
                        drawRoundRect(color(i, f / filas.toFloat()), Offset(i * paso + (paso - lado) / 2, h - (f + 1) * lado * 1.3f), Size(lado, lado), CornerRadius(lado * 0.25f))
                    }
                }
            }
            "espejo" -> for (i in 0 until n) {
                val alto = max(3f * d, v[i] * h * 0.5f)
                drawRoundRect(color(i, v[i]), Offset(i * paso + (paso - ancho) / 2, h / 2 - alto), Size(ancho, alto * 2), CornerRadius(ancho / 2))
            }
            "linea", "onda" -> {
                val ruta = Path()
                var px = 0f
                var py = 0f
                for (i in 0 until n) {
                    val x = i * paso + paso / 2
                    val y = h - max(2f * d, v[i] * h * if (modo == "onda") 0.5f else 0.95f) - if (modo == "onda") h * 0.25f else 0f
                    if (i == 0) ruta.moveTo(x, y) else ruta.cubicTo((px + x) / 2, py, (px + x) / 2, y, x, y)
                    px = x
                    py = y
                }
                if (modo == "onda") {
                    // la onda, rellena y reflejada por debajo
                    val arriba = Path().apply { addPath(ruta); lineTo(w - paso / 2, h * 0.75f); lineTo(paso / 2, h * 0.75f); close() }
                    drawPath(arriba, Brush.verticalGradient(listOf(paleta[0].copy(alpha = alfa * 0.8f), paleta[2].copy(alpha = alfa * 0.1f)), 0f, h * 0.75f))
                }
                drawPath(ruta, Brush.horizontalGradient(listOf(paleta[0].copy(alpha = alfa), paleta[2].copy(alpha = alfa))),
                    style = Stroke(3f * d, cap = StrokeCap.Round))
            }
            "puntos" -> for (i in 0 until n) {
                drawCircle(color(i, v[i]), max(2.5f * d, ancho * 0.45f), Offset(i * paso + paso / 2, h - v[i] * (h - ancho) - ancho / 2))
            }
        }
    }
}

// ---------------------------------------------------------------- el borde de luz

private class EstadoBorde {
    var antes = Reloj.ms()
    var fase = 0f
    var pulso = 0f
}

/**
 * El marco de luz alrededor de la pantalla, que se mueve y late con los graves. Con [clave], [mov] y [escala], otro en
 * pequeño (las muestras del panel), como en [FondoVisor].
 */
@Composable
fun BordeLuz(
    paleta: List<Color>, suena: Boolean, modifier: Modifier = Modifier, clave: String? = null, mov: String? = null,
    escala: Float = 1f, muestra: Boolean = false, reloj: State<Long>? = null,
) {
    val modo = clave ?: Op.visBorde.v
    if (modo == "nada") return
    val relojEstado = reloj ?: rememberReloj()
    val e = remember { EstadoBorde() }
    val medida = remember { PathMeasure() }
    val trozo = remember { Path() }
    Canvas(modifier.fillMaxSize()) {
        val ahora = relojEstado.value
        val dt = min(0.1f, (ahora - e.antes) / 1000f)
        e.antes = ahora
        val t = ahora / 1000f
        val falso = muestra && !suena
        val vivo = suena || falso
        Espectro.sensibilidad = Op.visReaccion.v
        if (!falso) Espectro.leer(suena)
        val oye = Op.visBordeLatido.v && vivo
        val objetivo = if (!oye) 0f else if (falso) min(1f, Falso.graves(t) * 1.2f + Falso.golpe(t) * 0.5f)
            else min(1f, Espectro.graves * 1.2f + Espectro.golpe * 0.5f)
        e.pulso += (objetivo - e.pulso) * min(1f, dt * if (objetivo > e.pulso) 22f else 3.2f)
        val linea = when (Op.visBordeGrosor.v.toInt()) { 1 -> 2.5f; 3 -> 8f; else -> 4.5f } * density * escala
        val radio = 30f * density * escala
        val dentro = linea / 2 + 2f * density * escala
        val marco = Path().apply { addRoundRect(RoundRect(dentro, dentro, size.width - dentro, size.height - dentro, CornerRadius(radio))) }
        medida.setPath(marco, true)
        val largo = medida.length
        val vel = when (Op.visBordeVel.v.toInt()) { 1 -> 0.55f; 3 -> 1.9f; else -> 1f }
        e.fase = (e.fase + dt * 0.11f * (if (vivo) 1f else 0.35f) * vel * (1f + e.pulso * 2.2f)) % 1f

        fun colorEn(f: Float): Color {
            val x = ((f % 1f) + 1f) % 1f
            return when (modo) {
                "blanco" -> Color.White
                "arcoiris" -> Color.hsv(x * 360f, 0.75f, 1f)
                else -> {
                    val k = x * 3f
                    val i = k.toInt() % 3
                    lerp(paleta[i], paleta[(i + 1) % 3], k - k.toInt())
                }
            }
        }
        fun tramo(desde: Float, hasta: Float, color: Color, ancho: Float) {
            var a = desde
            var b = hasta
            while (a < 0) { a += largo; b += largo }
            trozo.reset()
            if (b <= largo) medida.getSegment(a, b, trozo, true)
            else { medida.getSegment(a, largo, trozo, true); medida.getSegment(0f, b - largo, trozo, true) }
            drawPath(trozo, color, style = Stroke(ancho, cap = StrokeCap.Butt))
        }
        val partes = 72
        val giro = e.fase
        when (mov ?: Op.visBordeMov.v) {
            "latido" -> {
                val latir = if (oye) e.pulso else 0.45f
                for (k in 0 until partes) {
                    val col = colorEn(k / partes.toFloat() + t * 0.02f)
                    tramo(k * largo / partes, (k + 1) * largo / partes + 1f, col.copy(alpha = 0.12f + 0.12f * latir), linea * 4)
                    tramo(k * largo / partes, (k + 1) * largo / partes + 1f, col.copy(alpha = 0.72f + 0.28f * latir), linea * (1 + 0.45f * latir))
                }
            }
            "degradado" -> {
                val latir = if (oye) e.pulso else 0.4f
                for (k in 0 until partes) {
                    val col = colorEn(k / partes.toFloat() + giro)
                    tramo(k * largo / partes, (k + 1) * largo / partes + 1f, col.copy(alpha = 0.14f + 0.12f * latir), linea * 4)
                    tramo(k * largo / partes, (k + 1) * largo / partes + 1f, col.copy(alpha = 0.8f + 0.2f * latir), linea * (1 + 0.4f * latir))
                }
            }
            else -> {
                // una luz con su estela que da vueltas (y otra enfrente, más pequeña), sobre el marco apagado
                val latir = if (oye) e.pulso else 0.3f
                for (k in 0 until partes) {
                    tramo(k * largo / partes, (k + 1) * largo / partes + 1f, colorEn(k / partes.toFloat()).copy(alpha = 0.18f + 0.1f * latir), linea * 0.8f)
                }
                for ((donde, fuerza, estela) in listOf(Triple(giro, 1f, 0.26f + 0.08f * latir), Triple((giro + 0.5f) % 1f, 0.55f, 0.16f + 0.06f * latir))) {
                    val cabeza = donde * largo
                    val cola = estela * largo
                    val n = 36
                    for (i in n downTo 1) {
                        val k = i / n.toFloat()
                        val a = cabeza - cola * k
                        val b = cabeza - cola * (k - 1f / n) + 1f
                        val luz = (1 - k + 1f / n).let { it * it } * fuerza
                        val col = colorEn(donde - estela * k)
                        tramo(a, b, col.copy(alpha = min(1f, luz * (0.12f + 0.1f * latir))), linea + linea * 5 * (1 - k))
                        tramo(a, b, col.copy(alpha = min(1f, luz)), linea * (1 + 0.6f * latir) * (0.5f + 0.5f * (1 - k)))
                    }
                    val p = medida.getPosition(((cabeza % largo) + largo) % largo)
                    drawCircle(lerp(colorEn(donde), Color.White, 0.55f).copy(alpha = 0.95f * fuerza), linea * (0.8f + 0.3f * latir), p)
                    drawCircle(lerp(colorEn(donde), Color.White, 0.3f).copy(alpha = 0.18f * fuerza), linea * 3.5f, p)
                }
            }
        }
    }
}

// ---------------------------------------------------------------- el disco que gira (diseño «Vinilo»)

@Composable
fun DiscoGirando(c: Cancion, suena: Boolean, lado: Dp, modifier: Modifier = Modifier) {
    var angulo by remember { mutableFloatStateOf(0f) }
    val relojEstado = rememberReloj()
    val reloj by relojEstado
    val antes = remember { longArrayOf(Reloj.ms()) }
    Box(modifier.size(lado)) {
        Canvas(Modifier.fillMaxSize()) {
            val r = size.minDimension / 2
            drawCircle(Color(0xFF0A0A0C), r)
            var k = r * 0.97f
            var i = 0
            while (k > r * 0.5f) { drawCircle(Color.White.copy(alpha = if (i % 2 == 0) 0.06f else 0.025f), k, style = Stroke(0.8f * density)); k -= 2.2f * density; i++ }
            drawCircle(Color.White.copy(alpha = 0.12f), r - 0.6f * density, style = Stroke(1.2f * density))
        }
        // el giro se calcula al dibujar (no rehace la pantalla en cada fotograma)
        Portada(c, Modifier.align(Alignment.Center).size(lado * 0.48f).graphicsLayer {
            val ahora = reloj
            if (suena) angulo = (angulo + (ahora - antes[0]) / 1000f * 200f) % 360f
            antes[0] = ahora
            rotationZ = angulo
        }, lado = 320, forma = CircleShape)
        Box(Modifier.align(Alignment.Center).size(lado * 0.05f).clip(CircleShape).background(Color(0xFF0A0A0C)))
    }
}

// ---------------------------------------------------------------- el panel «Personalizar»

private class Pestana(val nombre: String, val icono: ImageVector)

private val PESTANAS = listOf(
    Pestana("Diseño", Ic.Estilos), Pestana("Fondo", Ic.Fondo), Pestana("Visual", Ic.Ondas), Pestana("Letra", Ic.Texto),
    Pestana("Efectos", Ic.Brillo), Pestana("Barra", Ic.Avance), Pestana("Borde", Ic.Marco),
)

/** Si aún no se sabe el color de la canción. */
private val PALETA_GRIS = listOf(Color(0xFF6E6E78), Color(0xFFA0A0AA), Color(0xFF4A4A54))

/**
 * Las opciones de la letra, en pestañas (como en Elysium para Android). Cada opción se ve antes de elegirla: los fondos, los
 * visualizadores y los bordes en pequeño y moviéndose (con lo que suena o, en pausa, con una música inventada); el
 * resto, en dibujos. Y lo que eliges se ve detrás, al momento.
 */
@Composable
fun PanelPersonalizar(
    modifier: Modifier = Modifier, paleta: List<Color> = PALETA_GRIS, suena: Boolean = false, cancion: Cancion? = null,
    alCerrar: () -> Unit,
) {
    var pestana by remember { mutableStateOf(PanelAlAbrir.pestana) }
    // el menú propio de los tipos de letra (con sus ejemplos), dentro del mismo panel
    var fuentes by remember { mutableStateOf(PanelAlAbrir.fuentes) }
    val ctx = LocalContexto.current
    val menos = menosMovimiento()
    // un solo reloj para todas las muestras que se mueven
    val reloj = rememberReloj()
    val colores = if (paleta.size >= 3) paleta else PALETA_GRIS
    CompositionLocalProvider(LocalEscena provides remember { Escena() }) {
        Box(
            modifier.clip(RoundedCornerShape(30.dp)).background(Color(0xFC121214))
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
        ) {
            // arriba, el aura del color de la canción, que se apaga hacia abajo
            Aura(
                colores[0],
                Modifier.fillMaxWidth().height(200.dp).graphicsLayer { alpha = 0.6f; compositingStrategy = CompositingStrategy.Offscreen }
                    .drawWithContent {
                        drawContent()
                        drawRect(Brush.verticalGradient(listOf(Color.Black, Color.Transparent)), blendMode = BlendMode.DstIn)
                    },
                fuerza = 0.75f,
            )
            Column(Modifier.fillMaxSize().padding(top = 10.dp)) {
                Box(Modifier.align(Alignment.CenterHorizontally).size(40.dp, 5.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.28f)))
                Row(Modifier.padding(start = 22.dp, end = 14.dp, top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Personalizar", style = titulo(26), maxLines = 1)
                        Text("Se ve detrás, al momento", style = cuerpo(13, A.Suave), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Spacer(Modifier.width(10.dp))
                    Row(
                        Modifier.height(36.dp).pulsable(hundir = 0.95f, crecer = 1.03f) {
                            restablecerLetra(); Preferencias.ponerProfundidad(ctx, true); Avisos.decir("La letra vuelve a ser la de siempre")
                        }.clip(CircleShape).background(Color.White.copy(alpha = 0.1f)).padding(horizontal = 13.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(Ic.Reintentar, null, Modifier.size(15.dp), tint = A.Texto)
                        Text("Restablecer", style = cuerpo(13, A.Texto, FontWeight.SemiBold), maxLines = 1)
                    }
                    Spacer(Modifier.width(8.dp))
                    BotonIcono(Ic.Cerrar, "Cerrar", tam = 36.dp, iconoTam = 15.dp, fondo = Color.White.copy(alpha = 0.1f)) { alCerrar() }
                }
                AnimatedContent(
                    fuentes, Modifier.fillMaxWidth().weight(1f), label = "fuentes",
                    transitionSpec = {
                        val dir = if (targetState) 1 else -1
                        if (menos) fadeIn(tween(160)) togetherWith fadeOut(tween(100))
                        else (fadeIn(tween(200, 40)) + slideInHorizontally(tween(340, easing = Salida)) { dir * it / 8 }) togetherWith
                            (fadeOut(tween(120)) + slideOutHorizontally(tween(220, easing = Salida)) { -dir * it / 14 })
                    },
                ) { enFuentes ->
                    if (enFuentes) MenuFuentes(Modifier.fillMaxSize()) { fuentes = false }
                    else Column(Modifier.fillMaxSize()) {
                        BarraPestanas(pestana) { pestana = it }
                        AnimatedContent(
                            pestana, Modifier.fillMaxWidth().weight(1f), label = "pestaña",
                            transitionSpec = {
                                val dir = if (targetState > initialState) 1 else -1
                                if (menos) fadeIn(tween(160)) togetherWith fadeOut(tween(100))
                                else (fadeIn(tween(200, 40)) + slideInHorizontally(tween(320, easing = Salida)) { dir * it / 16 }) togetherWith
                                    (fadeOut(tween(110)) + slideOutHorizontally(tween(200, easing = Salida)) { -dir * it / 26 })
                            },
                        ) { p ->
                            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, bottom = 28.dp)) {
                                ContenidoPestana(p, colores, suena, cancion, reloj) { fuentes = true }
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Las pestañas: siete del mismo ancho (caben siempre, también en el móvil), con su icono encima del nombre; la elegida,
 * en una pastilla blanca que se desliza de una a otra con un muelle.
 */
@Composable
private fun BarraPestanas(elegida: Int, alElegir: (Int) -> Unit) {
    val menos = menosMovimiento()
    val donde = remember { Animatable(elegida.toFloat()) }
    LaunchedEffect(elegida) {
        if (menos) donde.snapTo(elegida.toFloat()) else donde.animateTo(elegida.toFloat(), spring(dampingRatio = 0.82f, stiffness = 480f))
    }
    Row(
        Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 2.dp).fillMaxWidth().clip(RoundedCornerShape(22.dp))
            .background(Color.White.copy(alpha = 0.07f)).padding(4.dp).drawBehind {
                val celda = size.width / PESTANAS.size
                drawRoundRect(Color.White, Offset(donde.value * celda, 0f), Size(celda, size.height), CornerRadius(18.dp.toPx()))
            },
    ) {
        PESTANAS.forEachIndexed { i, p ->
            val tinta by animateColorAsState(if (i == elegida) Color.Black else A.Suave, tween(200, easing = Salida), label = "pestaña")
            Column(
                Modifier.weight(1f).height(54.dp).clip(RoundedCornerShape(18.dp)).clickable { alElegir(i) },
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
            ) {
                Icon(p.icono, null, Modifier.size(18.dp), tint = tinta)
                Text(p.nombre, style = cuerpo(11, tinta, FontWeight.SemiBold), maxLines = 1, modifier = Modifier.padding(top = 4.dp))
            }
        }
    }
}

/** Unas pocas opciones en línea (el grosor y la velocidad del borde), con la misma pastilla que se desliza. */
@Composable
private fun Segmentos(opciones: List<String>, elegida: Int, alElegir: (Int) -> Unit) {
    val menos = menosMovimiento()
    val donde = remember { Animatable(elegida.toFloat()) }
    LaunchedEffect(elegida) {
        if (menos) donde.snapTo(elegida.toFloat()) else donde.animateTo(elegida.toFloat(), spring(dampingRatio = 0.82f, stiffness = 480f))
    }
    Row(
        Modifier.fillMaxWidth().clip(CircleShape).background(Bloque).padding(4.dp).drawBehind {
            val celda = size.width / opciones.size
            drawRoundRect(Color.White, Offset(donde.value * celda, 0f), Size(celda, size.height), CornerRadius(size.height / 2))
        },
    ) {
        opciones.forEachIndexed { i, o ->
            val tinta by animateColorAsState(if (i == elegida) Color.Black else A.Texto, tween(200, easing = Salida), label = "segmento")
            Box(Modifier.weight(1f).height(40.dp).clip(CircleShape).clickable { alElegir(i) }, contentAlignment = Alignment.Center) {
                Text(o, style = cuerpo(14, tinta, FontWeight.SemiBold), maxLines = 1)
            }
        }
    }
}

/** Lo de cada pestaña. */
@Composable
private fun ContenidoPestana(p: Int, paleta: List<Color>, suena: Boolean, cancion: Cancion?, reloj: State<Long>, alAbrirFuentes: () -> Unit) {
    val ctx = LocalContexto.current
    when (p) {
        0 -> {
            Opciones("Diseño", DISENOS, Op.visDiseno, nota = "«Solo letra» quita la cabecera y esconde los mandos hasta que tocas la pantalla. «Vinilo» pone un disco que gira en vez de la portada.") { k ->
                Esquema(paleta) { dibujarDiseno(k, paleta) }
            }
            Opciones("Dónde va la línea que suena", POSICIONES, Op.letPosicion) { k -> Esquema(paleta) { dibujarPosicion(k) } }
            Opciones("Cuántas líneas se ven", CERCANAS, Op.letCercanas) { k -> Esquema(paleta) { dibujarCercanas(k) } }
        }
        1 -> {
            Opciones("Fondo", FONDOS, Op.visFondo) { k ->
                if (k == "portada") MuestraPortada(cancion, paleta)
                else FondoVisor(paleta, suena, Modifier.fillMaxSize(), clave = k, velo = "suave", escala = 0.5f, muestra = true, reloj = reloj)
            }
            Opciones("Que bailan con la música", FONDOS_BAILAN, Op.visFondo) { k ->
                FondoVisor(paleta, suena, Modifier.fillMaxSize(), clave = k, velo = "suave", escala = 0.5f, muestra = true, reloj = reloj)
            }
            val base = Op.visFondo.v.takeIf { it != "portada" && it != "negro" } ?: "color"
            Opciones("Oscurecer el fondo", VELOS, Op.visVelo) { k ->
                FondoVisor(paleta, suena, Modifier.fillMaxSize(), clave = base, velo = k, escala = 0.5f, muestra = true, reloj = reloj)
                Esquema(null) { lineasLetra(brillo = 1f) }
            }
            Grupo {
                FilaDeslizador("Cuánto reaccionan a la música", "${(Op.visReaccion.v * 100).toInt()} %", Op.visReaccion.v, 0.3f, 2f, "poco", "mucho", paso = 0.05f) {
                    Op.visReaccion.poner(it)
                }
                Separador()
                FilaSi("Destellos en cada golpe", Op.visDestellos.v) { Op.visDestellos.poner(it) }
            }
        }
        2 -> {
            Opciones("Visualizador", VISUALES, Op.visVisual) { k ->
                Visualizador(paleta, suena, Modifier.fillMaxSize().padding(horizontal = 10.dp, vertical = 10.dp), clave = k, cantidad = 14,
                    escala = 0.6f, muestra = true, reloj = reloj)
            }
            Opciones("Dónde", VISUAL_POS, Op.visVisualPos) { k -> Esquema(paleta) { dibujarDondeVisual(k, paleta) } }
            val visual = Op.visVisual.v.takeIf { it != "nada" } ?: "barras"
            Opciones("Colores", VISUAL_COLORES, Op.visVisualColor) { k ->
                Visualizador(paleta, suena, Modifier.fillMaxSize().padding(horizontal = 10.dp, vertical = 10.dp), clave = visual, colores = k,
                    cantidad = 14, escala = 0.6f, muestra = true, reloj = reloj)
            }
            Grupo {
                FilaDeslizador("Barras", "${Op.visCantidad.v.toInt()}", Op.visCantidad.v, 16f, 64f, "16", "64", paso = 8f) { Op.visCantidad.poner(it) }
            }
            Nota("Escucha lo que suena en Apolus directamente, sin pedir el micrófono.")
        }
        3 -> {
            Spacer(Modifier.height(16.dp))
            TarjetaFuente(alAbrirFuentes)
            val clave = Op.letFuente.v
            FuentesPropias.version.intValue
            Opciones("Grosor", GROSORES, Op.letGrosor) { k ->
                val peso = when (k) { "fina" -> 300; "normal" -> 500; "negrita" -> 700; else -> 800 }
                val familia = remember(clave, peso) { familiaLetra(clave, peso) }
                Esquema(null) {}
                Text(ejemplo("Aa"), Modifier.align(Alignment.Center), style = TextStyle(fontFamily = familia, fontWeight = FontWeight(peso), fontSize = 30.sp, color = Color.White), maxLines = 1)
            }
            Grupo {
                FilaDeslizador("Tamaño", "${Op.tamLetra.v.toInt()}", Op.tamLetra.v, 20f, 48f, "pequeña", "grande", paso = 1f) { Op.tamLetra.poner(it) }
                Separador()
                FilaDeslizador("Espacio entre líneas", "%.2f".format(Op.letInterlineado.v).replace('.', ','), Op.letInterlineado.v, 0.9f, 1.6f, "juntas", "separadas", paso = 0.05f) {
                    Op.letInterlineado.poner(it)
                }
                Separador()
                FilaDeslizador("Espacio entre letras", "%+.2f".format(Op.letEspaciado.v).replace('.', ','), Op.letEspaciado.v, -0.06f, 0.15f, "juntas", "separadas", paso = 0.01f) {
                    Op.letEspaciado.poner(it)
                }
                Separador()
                FilaSi("Mayúsculas", Op.letMayusculas.v) { Op.letMayusculas.poner(it) }
            }
            Opciones("Alineación", ALINEACIONES, Op.letAlineacion, nota = "A la izquierda, en los duetos cada voz va a su lado (como en Mochy).") { k ->
                Esquema(paleta) { dibujarAlineacion(k) }
            }
            Opciones("Color de la línea que suena", COLORES_LETRA, Op.letColor) { k ->
                val familia = remember(clave) { familiaLetra(clave, 700) }
                val estilo = TextStyle(fontFamily = familia, fontWeight = FontWeight(700), fontSize = 30.sp)
                Esquema(null) {}
                Text(
                    ejemplo("Aa"), Modifier.align(Alignment.Center), maxLines = 1,
                    style = when (k) {
                        "portada" -> estilo.copy(color = lerp(paleta[0], Color.White, 0.35f))
                        "vivos" -> estilo.copy(brush = Brush.linearGradient(paleta.map { lerp(it, Color.White, 0.25f) }))
                        else -> estilo.copy(color = Color.White)
                    },
                )
            }
            Grupo { FilaSi("Las demás líneas, del color de la portada", Op.letraTinte.v) { Op.letraTinte.poner(it) } }
        }
        4 -> {
            val clave = Op.letFuente.v
            val peso = pesoLetra()
            val familia = remember(clave, peso) { familiaLetra(clave, peso) }
            Opciones("La línea que suena", EFECTOS_LETRA, Op.letEfecto) { k ->
                Esquema(null) {}
                MuestraEfecto(k, familia, peso, paleta, Modifier.align(Alignment.Center))
            }
            // las cuatro maneras de pasar de línea, enseñándose a la vez cada segundo y medio
            val paso by produceState(0) { while (true) { delay(1500); value++ } }
            Opciones("Cómo pasa a la siguiente", CAMBIOS, Op.letCambio) { k ->
                Esquema(null) {}
                MuestraCambio(k, paso, familia, peso, Modifier.align(Alignment.Center))
            }
            Grupo {
                FilaSi("Resplandor en la palabra que suena", Op.resplandor.v) { Op.resplandor.poner(it) }
                Separador()
                FilaSi("Sombra", Op.letSombra.v) { Op.letSombra.poner(it) }
                Separador()
                FilaSi("Desenfocar las líneas lejanas", Preferencias.profundidad) { Preferencias.ponerProfundidad(ctx, it) }
            }
        }
        5 -> {
            Opciones("Barra de avance", AVANCES, Op.visAvance) { k ->
                Esquema(paleta) { dibujarAvance(k, reloj.value) }
            }
            Grupo { FilaSi("Esconder los mandos al leer", Op.inmersivo.v) { Op.inmersivo.poner(it) } }
        }
        else -> {
            Opciones("Borde de luz", BORDES, Op.visBorde) { k ->
                Esquema(null) { lineasLetra(brillo = 0.5f) }
                BordeLuz(paleta, suena, Modifier.fillMaxSize(), clave = k, escala = 0.5f, muestra = true, reloj = reloj)
            }
            val borde = Op.visBorde.v.takeIf { it != "nada" } ?: "musica"
            Opciones("Cómo se mueve", BORDE_MOVS, Op.visBordeMov) { k ->
                Esquema(null) { lineasLetra(brillo = 0.5f) }
                BordeLuz(paleta, suena, Modifier.fillMaxSize(), clave = borde, mov = k, escala = 0.5f, muestra = true, reloj = reloj)
            }
            Seccion("Grosor") {
                Segmentos(listOf("Fino", "Medio", "Grueso"), Op.visBordeGrosor.v.toInt().coerceIn(1, 3) - 1) { Op.visBordeGrosor.poner(it + 1f) }
            }
            Seccion("Velocidad") {
                Segmentos(listOf("Lenta", "Normal", "Rápida"), Op.visBordeVel.v.toInt().coerceIn(1, 3) - 1) { Op.visBordeVel.poner(it + 1f) }
            }
            Grupo { FilaSi("Late con los graves", Op.visBordeLatido.v) { Op.visBordeLatido.poner(it) } }
        }
    }
}

// ---------------------------------------------------------------- las piezas del panel

/** Un apartado: su título y, debajo, lo suyo. */
@Composable
private fun Seccion(titulo: String, contenido: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(top = 20.dp)) {
        Text(titulo, style = cuerpo(15, A.Texto, FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = 2.dp, bottom = 10.dp))
        contenido()
    }
}

/** Unas opciones en muestras (cada una, con su dibujo); la elegida, con borde blanco y su marca. */
@Composable
private fun Opciones(
    titulo: String, opciones: List<Pair<String, String>>, op: OpTexto, minimo: Dp = 104.dp, alto: Float = 0.64f, nota: String? = null,
    dibujo: @Composable BoxScope.(String) -> Unit,
) {
    Seccion(titulo) {
        Rejilla(opciones.size, minimo) { i, ancho ->
            val (k, n) = opciones[i]
            Muestra(n, op.v == k, ancho, ancho * alto, { op.poner(k) }) { dibujo(k) }
        }
        if (nota != null) Nota(nota)
    }
}

/**
 * Una rejilla de muestras del mismo ancho: tantas columnas como quepan (hasta seis), y si sobraría una sola en otra
 * fila, se aprietan un poco para que quepa.
 */
@Composable
private fun Rejilla(cuantas: Int, minimo: Dp, celda: @Composable (Int, Dp) -> Unit) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val hueco = 10.dp
        var columnas = ((maxWidth + hueco) / (minimo + hueco)).toInt().coerceIn(2, 6)
        if (cuantas == columnas + 1 && (maxWidth - hueco * columnas) / cuantas >= minimo * 0.78f) columnas = cuantas
        val densidad = LocalDensity.current
        val ancho = with(densidad) { kotlin.math.floor((maxWidth - hueco * (columnas - 1)).toPx() / columnas).toDp() }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(hueco), verticalArrangement = Arrangement.spacedBy(12.dp), maxItemsInEachRow = columnas) {
            repeat(cuantas) { celda(it, ancho) }
        }
    }
}

/** Una muestra: el dibujo de la opción en una tarjeta y su nombre debajo. */
@Composable
private fun Muestra(nombre: String, elegida: Boolean, ancho: Dp, alto: Dp, alTocar: () -> Unit, dibujo: @Composable BoxScope.() -> Unit) {
    val forma = RoundedCornerShape(16.dp)
    val borde by animateColorAsState(if (elegida) Color.White else Color.White.copy(alpha = 0.08f), tween(220, easing = Salida), label = "borde")
    val grosor by animateDpAsState(if (elegida) 2.dp else 1.dp, tween(220, easing = Salida), label = "grosor")
    val tinta by animateColorAsState(if (elegida) A.Texto else A.Suave, tween(220, easing = Salida), label = "nombre")
    Column(Modifier.width(ancho).entrada(8.dp).pulsable(hundir = 0.96f, crecer = 1.02f, alTocar = alTocar)) {
        Box(Modifier.fillMaxWidth().height(alto)) {
            Box(Modifier.matchParentSize().clip(forma).background(Color(0xFF0B0B0D))) { dibujo() }
            Box(Modifier.matchParentSize().border(grosor, borde, forma))
            androidx.compose.animation.AnimatedVisibility(
                elegida, Modifier.align(Alignment.TopEnd).offset(x = 7.dp, y = (-7).dp),
                enter = scaleIn(spring(dampingRatio = 0.6f, stiffness = 700f), initialScale = 0.5f) + fadeIn(tween(120)),
                exit = scaleOut(tween(140), targetScale = 0.7f) + fadeOut(tween(120)),
            ) {
                Box(
                    Modifier.size(23.dp).clip(CircleShape).background(Color(0xFF121214)).padding(2.5.dp).clip(CircleShape).background(Color.White),
                    contentAlignment = Alignment.Center,
                ) { Icon(Ic.Visto, "Elegido", Modifier.size(12.dp), tint = Color.Black) }
            }
        }
        Text(
            nombre, style = cuerpo(13, tinta, if (elegida) FontWeight.SemiBold else FontWeight.Medium).copy(lineHeight = 16.sp),
            maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 2.dp, top = 7.dp),
        )
    }
}

/** El fondo de una muestra dibujada: una pantalla de Apolus en pequeño (del color de la canción, o negra). */
@Composable
private fun BoxScope.Esquema(paleta: List<Color>?, dibujo: DrawScope.() -> Unit) {
    Canvas(Modifier.matchParentSize()) {
        if (paleta != null) drawRect(Brush.linearGradient(listOf(fondoDe(paleta[0], 0.45f), Color(0xFF0B0B0D)), Offset.Zero, Offset(size.width * 0.6f, size.height * 1.2f)))
        dibujo()
    }
}

/** «Portada difuminada»: la portada de lo que suena, borrosa y un poco oscurecida. */
@Composable
private fun BoxScope.MuestraPortada(c: Cancion?, paleta: List<Color>) {
    if (c != null) Portada(c, Modifier.matchParentSize().blur(10.dp), lado = 128, forma = RectangleShape)
    else Box(Modifier.matchParentSize().background(Brush.linearGradient(paleta)))
    Box(Modifier.matchParentSize().background(Color.Black.copy(alpha = 0.22f)))
}

/** La palabra de ejemplo con cada efecto de la línea que suena. */
@Composable
private fun MuestraEfecto(k: String, familia: FontFamily, peso: Int, paleta: List<Color>, modifier: Modifier) {
    val base = TextStyle(fontFamily = familia, fontWeight = FontWeight(peso), fontSize = if (k == "crece") 23.sp else 18.sp, color = Color.White)
    val apagado = SpanStyle(color = Color.White.copy(alpha = 0.32f))
    val texto = buildAnnotatedString {
        val s = ejemplo("Tu voz")
        when (k) {
            "karaoke" -> { append(s.take(3)); withStyle(apagado) { append(s.drop(3)) } }
            "letra" -> { append(s.take(4)); withStyle(apagado) { append(s.drop(4)) } }
            else -> append(s)
        }
    }
    val estilo = when (k) {
        "brillo" -> base.copy(shadow = Shadow(Color.White.copy(alpha = 0.85f), Offset.Zero, 16f))
        "acento" -> base.copy(color = lerp(paleta[0], Color.White, 0.15f))
        "nada" -> base.copy(color = Color.White.copy(alpha = 0.86f))
        else -> base
    }
    Text(texto, modifier, style = estilo, maxLines = 1, softWrap = false)
}

private val PALABRAS = listOf("Uno", "Dos", "Tres")

/** Una palabra que pasa a la siguiente como lo haría la letra con [k] (desliza, fundido, zoom o de golpe). */
@Composable
private fun MuestraCambio(k: String, paso: Int, familia: FontFamily, peso: Int, modifier: Modifier) {
    AnimatedContent(
        paso, modifier, label = "cambio",
        transitionSpec = {
            when (k) {
                "fundido" -> fadeIn(tween(650)) togetherWith fadeOut(tween(650))
                "zoom" -> (scaleIn(tween(380, easing = Salida), initialScale = 0.6f) + fadeIn(tween(240))) togetherWith
                    (scaleOut(tween(300), targetScale = 1.4f) + fadeOut(tween(200)))
                "golpe" -> EnterTransition.None togetherWith ExitTransition.None
                else -> (slideInVertically(tween(380, easing = Salida)) { it } + fadeIn(tween(240))) togetherWith
                    (slideOutVertically(tween(380, easing = Salida)) { -it } + fadeOut(tween(200)))
            } using SizeTransform(clip = false)
        },
    ) { n ->
        Text(ejemplo(PALABRAS[n % PALABRAS.size]), style = TextStyle(fontFamily = familia, fontWeight = FontWeight(peso), fontSize = 18.sp, color = Color.White), maxLines = 1)
    }
}

/** Unas opciones de más (deslizadores e interruptores) juntas en un bloque, separadas por líneas. */
@Composable
private fun Grupo(contenido: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().padding(top = 20.dp).clip(RoundedCornerShape(20.dp)).background(Bloque), content = contenido)
}

@Composable
private fun Separador() = Box(Modifier.padding(start = 16.dp).fillMaxWidth().height(1.dp).background(A.Linea))

@Composable
private fun Nota(texto: String) = Text(texto, style = cuerpo(12, A.Tenue), modifier = Modifier.padding(start = 2.dp, end = 2.dp, top = 10.dp))

/** Un interruptor dentro de un [Grupo] (toda la fila se toca). */
@Composable
private fun FilaSi(titulo: String, valor: Boolean, alCambiar: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable { alCambiar(!valor) }.padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(titulo, style = cuerpo(15, A.Texto, FontWeight.Medium), modifier = Modifier.weight(1f))
        Spacer(Modifier.width(10.dp))
        Interruptor(valor, alCambiar)
    }
}

// ---------------------------------------------------------------- los dibujos de las muestras

/** Una raya redondeada (una línea de texto en pequeño). */
private fun DrawScope.raya(x: Float, y: Float, largo: Float, grueso: Float, color: Color) =
    drawRoundRect(color, Offset(x, y - grueso / 2), Size(largo, grueso), CornerRadius(grueso / 2))

/** Unas líneas de letra en el centro (la de en medio, encendida), para ver cómo se lee encima. */
private fun DrawScope.lineasLetra(brillo: Float) {
    val w = size.width
    val h = size.height
    val g = h * 0.075f
    raya(w * 0.2f, h * 0.32f, w * 0.48f, g, Color.White.copy(alpha = 0.3f * brillo))
    raya(w * 0.2f, h * 0.5f, w * 0.6f, g, Color.White.copy(alpha = brillo))
    raya(w * 0.2f, h * 0.68f, w * 0.38f, g, Color.White.copy(alpha = 0.3f * brillo))
}

private fun DrawScope.dibujarDiseno(k: String, paleta: List<Color>) {
    val w = size.width
    val h = size.height
    val m = w * 0.11f
    val g = h * 0.07f
    val tenue = Color.White.copy(alpha = 0.3f)
    when (k) {
        "limpio" -> {
            val gg = h * 0.09f
            raya(m, h * 0.24f, w * 0.5f, gg, tenue)
            raya(m, h * 0.43f, w * 0.74f, gg, Color.White)
            raya(m, h * 0.62f, w * 0.58f, gg, tenue)
            raya(m, h * 0.81f, w * 0.42f, gg, tenue)
        }
        "vinilo" -> {
            val r = h * 0.2f
            val c = Offset(m + r, h * 0.3f)
            drawCircle(Color(0xFF050506), r, c)
            drawCircle(Color.White.copy(alpha = 0.12f), r * 0.78f, c, style = Stroke(density * 0.7f))
            drawCircle(Color.White.copy(alpha = 0.08f), r * 0.6f, c, style = Stroke(density * 0.7f))
            drawCircle(lerp(paleta[0], Color.White, 0.2f), r * 0.4f, c)
            raya(c.x + r + h * 0.08f, h * 0.24f, w * 0.32f, h * 0.05f, Color.White.copy(alpha = 0.8f))
            raya(c.x + r + h * 0.08f, h * 0.35f, w * 0.2f, h * 0.04f, Color.White.copy(alpha = 0.4f))
            raya(m, h * 0.66f, w * 0.66f, g, Color.White)
            raya(m, h * 0.82f, w * 0.48f, g, tenue)
        }
        else -> {
            val lado = h * 0.3f
            drawRoundRect(lerp(paleta[0], Color.White, 0.2f), Offset(m, h * 0.13f), Size(lado, lado), CornerRadius(lado * 0.16f))
            raya(m + lado + h * 0.08f, h * 0.22f, w * 0.34f, h * 0.05f, Color.White.copy(alpha = 0.8f))
            raya(m + lado + h * 0.08f, h * 0.33f, w * 0.22f, h * 0.04f, Color.White.copy(alpha = 0.4f))
            raya(m, h * 0.62f, w * 0.66f, g, Color.White)
            raya(m, h * 0.79f, w * 0.48f, g, tenue)
        }
    }
}

private fun DrawScope.dibujarPosicion(k: String) {
    val w = size.width
    val h = size.height
    val m = w * 0.11f
    val g = h * 0.075f
    val paso = h * 0.16f
    val y0 = h * when (k) { "arriba" -> 0.16f; "centro" -> 0.5f; else -> 0.33f }
    val largos = floatArrayOf(0.5f, 0.62f, 0.44f, 0.56f, 0.4f, 0.5f)
    var y = y0 - paso
    var i = 0
    while (y > g) { raya(m, y, w * largos[i++ % 6], g, Color.White.copy(alpha = 0.16f)); y -= paso }
    raya(m, y0, w * 0.68f, g * 1.15f, Color.White)
    y = y0 + paso
    while (y < h - g) { raya(m, y, w * largos[i++ % 6], g, Color.White.copy(alpha = 0.3f)); y += paso }
}

private fun DrawScope.dibujarCercanas(k: String) {
    val w = size.width
    val h = size.height
    val g = h * 0.07f
    val paso = h * 0.15f
    val cuantas = when (k) { "una" -> 0; "tres" -> 1; "cinco" -> 2; else -> 4 }
    val largos = floatArrayOf(0.62f, 0.5f, 0.56f, 0.42f, 0.48f)
    for (d in -cuantas..cuantas) {
        val y = h / 2 + d * paso
        if (y < g || y > h - g) continue
        val largo = w * if (d == 0) 0.66f else largos[abs(d) % 5]
        val alfa = if (d == 0) 1f else if (k == "todas") 0.34f - abs(d) * 0.05f else 0.34f
        raya((w - largo) / 2, y, largo, if (d == 0) g * 1.15f else g, Color.White.copy(alpha = alfa))
    }
}

private fun DrawScope.dibujarAlineacion(k: String) {
    val w = size.width
    val h = size.height
    val m = w * 0.13f
    val g = h * 0.075f
    val largos = floatArrayOf(0.62f, 0.44f, 0.54f, 0.34f)
    for (i in 0..3) {
        val largo = w * largos[i]
        val x = when (k) { "centro" -> (w - largo) / 2; "der" -> w - m - largo; else -> m }
        raya(x, h * (0.24f + i * 0.17f), largo, g, Color.White.copy(alpha = if (i == 1) 1f else 0.3f))
    }
}

private fun DrawScope.dibujarDondeVisual(k: String, paleta: List<Color>) {
    val w = size.width
    val h = size.height
    val m = w * 0.1f
    val g = h * 0.07f
    val altos = floatArrayOf(0.4f, 0.7f, 0.55f, 0.9f, 0.6f, 0.8f, 0.45f, 0.65f, 0.35f, 0.5f, 0.3f, 0.42f)
    val n = altos.size
    if (k == "detras") {
        val paso = (w - 2 * m) / n
        for (i in 0 until n) {
            val alto = altos[i] * h * 0.62f
            drawRoundRect(lerp(paleta[0], paleta[2], i / (n - 1f)).copy(alpha = 0.42f), Offset(m + i * paso + paso * 0.18f, h * 0.92f - alto),
                Size(paso * 0.64f, alto), CornerRadius(paso * 0.32f))
        }
        raya(m, h * 0.34f, w * 0.5f, g, Color.White.copy(alpha = 0.3f))
        raya(m, h * 0.52f, w * 0.7f, g, Color.White)
        raya(m, h * 0.7f, w * 0.44f, g, Color.White.copy(alpha = 0.3f))
    } else {
        raya(m, h * 0.18f, w * 0.48f, g, Color.White.copy(alpha = 0.3f))
        raya(m, h * 0.36f, w * 0.68f, g, Color.White)
        val paso = (w - 2 * m) / n
        for (i in 0 until n) {
            val alto = altos[i] * h * 0.2f
            drawRoundRect(lerp(paleta[0], paleta[2], i / (n - 1f)), Offset(m + i * paso + paso * 0.18f, h * 0.74f - alto),
                Size(paso * 0.64f, alto), CornerRadius(paso * 0.32f))
        }
        raya(m, h * 0.83f, w - 2 * m, h * 0.035f, Color.White.copy(alpha = 0.25f))
        drawCircle(Color.White, h * 0.055f, Offset(w / 2, h * 0.92f + h * 0.01f))
    }
}

/** La barra de avance de cada estilo (al 58 %), con los mandos debajo. */
private fun DrawScope.dibujarAvance(k: String, ms: Long) {
    val w = size.width
    val h = size.height
    val m = w * 0.1f
    val y = h * 0.4f
    val hasta = m + (w - 2 * m) * 0.58f
    val pista = Color.White.copy(alpha = 0.22f)
    when (k) {
        "fina", "gruesa" -> {
            val g = (if (k == "gruesa") 8f else 4f) * density
            raya(m, y, w - 2 * m, g, pista)
            raya(m, y, hasta - m, g, Color.White)
        }
        "onda" -> {
            val g = 2.6f * density
            drawLine(pista, Offset(hasta, y), Offset(w - m, y), g, StrokeCap.Round)
            val fase = (ms % 1400L) / 1400f * 2 * PI.toFloat()
            val largo = 15f * density
            val alto = 3f * density
            val ruta = Path()
            var x = m
            ruta.moveTo(x, y + sin(fase) * alto)
            while (x < hasta) {
                x = min(hasta, x + 1.5f * density)
                ruta.lineTo(x, y + sin((x - m) / largo * 2 * PI.toFloat() + fase) * alto)
            }
            drawPath(ruta, Color.White, style = Stroke(g, cap = StrokeCap.Round))
        }
        "puntos" -> {
            val paso = 6.5f * density
            val n = ((w - 2 * m) / paso).toInt().coerceAtLeast(2)
            val sep = (w - 2 * m) / (n - 1)
            for (i in 0 until n) {
                val x = m + i * sep
                val hecho = x <= hasta
                drawCircle(if (hecho) Color.White else pista, (if (hecho) 2f else 1.6f) * density, Offset(x, y))
            }
        }
    }
    // los mandos: anterior, play y siguiente
    val yb = h * 0.74f
    drawCircle(Color.White, h * 0.11f, Offset(w / 2, yb))
    drawCircle(Color.White.copy(alpha = 0.45f), h * 0.05f, Offset(w / 2 - h * 0.32f, yb))
    drawCircle(Color.White.copy(alpha = 0.45f), h * 0.05f, Offset(w / 2 + h * 0.32f, yb))
}

// ---------------------------------------------------------------- los tipos de letra, con sus ejemplos

/** Para las capturas de prueba: abrir el panel ya en el menú de los tipos de letra. */
object PanelAlAbrir {
    var fuentes = false
    var pestana = 0
}

/** Cómo se llama un tipo de letra (de Apolus o añadido). */
fun nombreFuente(clave: String): String = FUENTES.firstOrNull { it.first == clave }?.second
    ?: FuentesPropias.lista().firstOrNull { it.first == clave }?.second ?: "Inter Tight"

/** Un texto de ejemplo tal como saldría en la letra (en mayúsculas si están puestas). */
private fun ejemplo(s: String) = if (Op.letMayusculas.v) s.uppercase() else s

/** En la pestaña «Letra»: el tipo de letra puesto, escrito con él; al tocarlo se abre su menú. */
@Composable
private fun TarjetaFuente(alAbrir: () -> Unit) {
    val clave = Op.letFuente.v
    val peso = pesoLetra()
    FuentesPropias.version.intValue
    val familia = remember(clave, peso) { familiaLetra(clave, peso) }
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Bloque).clickable(onClick = alAbrir).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text("Tipo de letra", style = cuerpo(15, A.Texto, FontWeight.SemiBold))
            Text(ejemplo("Así se ve tu letra"), style = TextStyle(fontFamily = familia, fontWeight = FontWeight(peso), fontSize = 26.sp, color = Color.White),
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 8.dp, bottom = 4.dp))
            Text(nombreFuente(clave), style = cuerpo(13, A.Tenue))
        }
        Text("Cambiar", style = cuerpo(14, A.Suave, FontWeight.SemiBold), modifier = Modifier.padding(start = 10.dp, end = 4.dp))
        Icon(Ic.Derecha, null, Modifier.size(18.dp), tint = A.Tenue)
    }
}

/** El menú de los tipos de letra: cada uno en una tarjeta con su ejemplo, y los tuyos (con «Añadir»). */
@Composable
private fun MenuFuentes(modifier: Modifier, alVolver: () -> Unit) {
    Atras { alVolver() }
    val propias = remember(FuentesPropias.version.intValue) { FuentesPropias.lista() }
    var borrar by remember { mutableStateOf<Pair<String, String>?>(null) }
    val anadir = rememberElegirFuente { nombre, datos ->
        val clave = FuentesPropias.anadir(nombre, datos)
        if (clave == null) Avisos.decir("Ese archivo no es un tipo de letra que se pueda usar")
        else {
            Op.letFuente.poner(clave)
            Avisos.decir("«${nombreFuente(clave)}» añadida y puesta")
        }
    }
    Column(modifier) {
        Row(Modifier.padding(start = 12.dp, end = 16.dp, top = 12.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            BotonIcono(Ic.Atras, "Volver", tam = 38.dp, iconoTam = 16.dp) { alVolver() }
            Column(Modifier.padding(start = 12.dp).weight(1f)) {
                Text("Tipos de letra", style = titulo(22))
                Text("Toca uno y se ve detrás al momento", style = cuerpo(12, A.Tenue))
            }
        }
        LazyVerticalGrid(
            GridCells.Adaptive(150.dp), Modifier.fillMaxWidth().weight(1f),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) { TituloGrupo("De Apolus") }
            items(FUENTES, key = { it.first }) { (k, n) -> MuestraFuente(k, n, Op.letFuente.v == k, null) { Op.letFuente.poner(k) } }
            item(span = { GridItemSpan(maxLineSpan) }) {
                Column(Modifier.padding(top = 10.dp)) {
                    TituloGrupo("Tuyas")
                    Text("Añade archivos .ttf u .otf (en Google Fonts los hay gratis). Se guardan dentro de Apolus.", style = cuerpo(12, A.Tenue),
                        modifier = Modifier.padding(start = 4.dp, top = 2.dp))
                }
            }
            items(propias, key = { it.first }) { (k, n) ->
                MuestraFuente(k, n, Op.letFuente.v == k, { borrar = k to n }) { Op.letFuente.poner(k) }
            }
            item(key = "añadir") { TarjetaAnadir(anadir) }
        }
    }
    borrar?.let { (k, n) ->
        Confirmar("¿Quitar «$n»?", "Se borra de Apolus. Si la tenías puesta, vuelve la de siempre.", "Quitar", { borrar = null }) {
            FuentesPropias.borrar(k)
            borrar = null
        }
    }
}

@Composable
private fun TituloGrupo(t: String) = Text(t, style = cuerpo(15, A.Texto, FontWeight.Bold), modifier = Modifier.padding(start = 4.dp, top = 4.dp))

/** Una tarjeta con «Aa» y una frase escritas con ese tipo de letra (con el grosor y las mayúsculas que tengas). */
@Composable
private fun MuestraFuente(clave: String, nombre: String, elegida: Boolean, alBorrar: (() -> Unit)?, alTocar: () -> Unit) {
    val peso = pesoLetra()
    val familia = remember(clave, peso) { familiaLetra(clave, peso) }
    val forma = RoundedCornerShape(20.dp)
    Box(
        Modifier.fillMaxWidth().height(156.dp).clip(forma).background(if (elegida) Color(0xFF2A2A2F) else Bloque)
            .border(if (elegida) 2.dp else 1.dp, if (elegida) Color.White else Color.White.copy(alpha = 0.06f), forma)
            .clickable(onClick = alTocar).padding(14.dp),
    ) {
        Column(Modifier.fillMaxSize()) {
            Text(ejemplo("Aa"), style = TextStyle(fontFamily = familia, fontWeight = FontWeight(peso), fontSize = 42.sp, color = Color.White), maxLines = 1)
            Text(ejemplo("Cuando suena tu canción"), style = TextStyle(fontFamily = familia, fontWeight = FontWeight(peso), fontSize = 15.sp,
                lineHeight = 19.sp, color = Color.White.copy(alpha = 0.78f)), maxLines = 2, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 2.dp))
            Spacer(Modifier.weight(1f))
            Text(nombre, style = cuerpo(12, if (elegida) A.Texto else A.Tenue, FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (elegida) Box(Modifier.align(Alignment.TopEnd).size(24.dp).clip(CircleShape).background(Color.White), contentAlignment = Alignment.Center) {
            Icon(Ic.Hecho, "Puesta", Modifier.size(14.dp), tint = Color.Black)
        } else if (alBorrar != null) {
            BotonIcono(Ic.Cerrar, "Quitar", Modifier.align(Alignment.TopEnd), tam = 28.dp, iconoTam = 12.dp, fondo = Color.Black.copy(alpha = 0.35f)) { alBorrar() }
        }
    }
}

/** La tarjeta para añadir un tipo de letra tuyo. */
@Composable
private fun TarjetaAnadir(alTocar: () -> Unit) {
    val forma = RoundedCornerShape(20.dp)
    Column(
        Modifier.fillMaxWidth().height(156.dp).clip(forma).border(1.5.dp, Color.White.copy(alpha = 0.28f), forma).clickable(onClick = alTocar).padding(14.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
    ) {
        Box(Modifier.size(46.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.12f)), contentAlignment = Alignment.Center) {
            Icon(Ic.Anadir, null, Modifier.size(22.dp), tint = A.Texto)
        }
        Text("Añadir tipo de letra", style = cuerpo(14, A.Texto, FontWeight.SemiBold), modifier = Modifier.padding(top = 10.dp))
        Text(".ttf u .otf", style = cuerpo(12, A.Tenue))
    }
}
