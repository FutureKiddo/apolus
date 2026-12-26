// Los temas de temporada: un ambiente detrás de todo (un color de fondo, un cielo), un efecto por encima (nieve, luces,
// brillos) que no se lleva los toques, y su propio acento. De momento, cinco ideas para Navidad, para elegir una.
package com.nocheconfy.apolus.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.statusBars
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalDensity
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.sin

/** Las cinco ideas para Navidad. */
enum class TemaNavidad(val clave: String, val nombre: String, val acento: Color) {
    /** Nieve que cae despacio, en tres profundidades, con un cielo frío arriba. */
    Nevada("nevada", "Nevada", Color(0xFFDCEBFA)),
    /** Una guirnalda de bombillas colgada arriba que parpadea (más viva mientras suena música). */
    Guirnalda("guirnalda", "Guirnalda", Color(0xFFF2564B)),
    /** La noche de Reyes: cielo azul de estrellas y la estrella de Oriente con su estela. */
    Reyes("reyes", "Noche de Reyes", Color(0xFFE9C46A)),
    /** Rojo terciopelo con brillos dorados que suben como burbujas de cava. */
    Terciopelo("terciopelo", "Terciopelo", Color(0xFFF3D28C)),
    /** Una franja de jersey de punto arriba (copos y abetos) y nieve de píxeles. */
    Jersey("jersey", "Jersey", Color(0xFFE5484D)),
    ;

    companion object {
        fun de(clave: String?): TemaNavidad? = entries.firstOrNull { it.clave == clave }
    }
}

object Temporada {
    /** El tema puesto (null = ninguno): lo elige [elegir] al abrir Apolus (o la captura, con `--temporada=`). */
    var tema by mutableStateOf<TemaNavidad?>(null)

    /** Ya está elegido (una vez por cada vez que se abre Apolus; las capturas lo fijan ellas). */
    @Volatile var fijado = false

    /** Si [hoy] es Navidad: del 1 de diciembre al 6 de enero. */
    fun esNavidad(hoy: java.util.Calendar = java.util.Calendar.getInstance()): Boolean {
        val mes = hoy.get(java.util.Calendar.MONTH)
        return mes == java.util.Calendar.DECEMBER || (mes == java.util.Calendar.JANUARY && hoy.get(java.util.Calendar.DAY_OF_MONTH) <= 6)
    }

    /** El que toca según Ajustes: «aleatorio», uno de los cinco (distinto del de la última vez); o el elegido; o ninguno. */
    fun elegir() {
        if (fijado) return
        fijado = true
        aplicar()
    }

    /** Al cambiarlo en Ajustes: se ve al momento. */
    fun aplicar() {
        val op = com.nocheconfy.apolus.datos.Op.temporada.v
        tema = when {
            op == "no" || !esNavidad() -> null
            op == "aleatorio" -> {
                val antes = com.nocheconfy.apolus.datos.Op.temporadaUltimo.v
                TemaNavidad.entries.filter { it.clave != antes }.random().also { com.nocheconfy.apolus.datos.Op.temporadaUltimo.poner(it.clave) }
            }
            else -> TemaNavidad.de(op) ?: TemaNavidad.entries.random()
        }
    }

    /** El saludo de los días señalados (con los temas encendidos), o null los demás días. */
    fun saludo(hoy: java.util.Calendar = java.util.Calendar.getInstance()): String? {
        if (com.nocheconfy.apolus.datos.Op.temporada.v == "no") return null
        val d = hoy.get(java.util.Calendar.DAY_OF_MONTH)
        return when (hoy.get(java.util.Calendar.MONTH)) {
            java.util.Calendar.DECEMBER -> when (d) { 24 -> "Feliz Nochebuena"; 25 -> "Feliz Navidad"; 31 -> "Feliz Nochevieja"; else -> null }
            java.util.Calendar.JANUARY -> when (d) { 1 -> "Feliz Año Nuevo"; 6 -> "Feliz día de Reyes"; else -> null }
            else -> null
        }
    }
}

/** Los segundos desde que se abrió (del reloj de fotogramas: en las capturas avanza con cada fotograma). */
@Composable
private fun rememberSegundos(): State<Float> {
    val t = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        val t0 = withFrameNanos { it }
        while (true) withFrameNanos { t.floatValue = (it - t0) / 1_000_000_000f }
    }
    return t
}

/** Un número «al azar» pero siempre el mismo para (i, k), entre 0 y 1. */
private fun azar(i: Int, k: Int): Float {
    var h = i * 374761393 + k * 668265263
    h = (h xor (h ushr 13)) * 1274126177
    h = h xor (h ushr 16)
    return (h and 0xFFFFFF) / 16777216f
}

private fun Float.dentroDe(m: Float): Float = ((this % m) + m) % m

/** El ambiente: detrás de todo (el fondo de la app). */
@Composable
fun FondoTemporada(modifier: Modifier = Modifier.fillMaxSize()) {
    val tema = Temporada.tema ?: return
    val t by rememberSegundos()
    Canvas(modifier) {
        when (tema) {
            TemaNavidad.Nevada -> {
                drawRect(Brush.verticalGradient(0f to Color(0xFF1A3350), 0.5f to Color(0xFF080D14), 1f to Color.Black))
                nieve(t, 0..1) // la nieve de lejos, detrás de las tarjetas
            }
            TemaNavidad.Guirnalda -> {
                drawRect(Brush.verticalGradient(0f to Color(0xFF2B160B), 0.3f to Color(0xFF0B0705), 1f to Color.Black))
                desenfocadas(t) // luces lejanas, fuera de foco
            }
            TemaNavidad.Reyes -> {
                drawRect(Brush.verticalGradient(0f to Color(0xFF0C1838), 0.5f to Color(0xFF060B1A), 1f to Color.Black))
                estrellas(t)
                fugaz(t)
            }
            TemaNavidad.Terciopelo -> {
                drawRect(Color(0xFF0A0205))
                drawRect(Brush.radialGradient(listOf(Color(0xFF6A0F22), Color(0xFF2C0610), Color.Transparent),
                    center = Offset(size.width * 0.5f, 0f), radius = size.height * 0.75f))
            }
            TemaNavidad.Jersey -> drawRect(Brush.verticalGradient(0f to Color(0xFF0E1A12), 0.35f to Color.Black))
        }
    }
}

/** El efecto: por encima de todo, sin quitar los toques. */
@Composable
fun CapaTemporada(sonando: Boolean, modifier: Modifier = Modifier.fillMaxSize()) {
    val tema = Temporada.tema ?: return
    val t by rememberSegundos()
    // solo arriba (en la cabecera) y apagándose al bajar: por encima de las canciones estorbaba al leerlas
    Canvas(modifier.graphicsLayer(compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen).drawWithContent {
        drawContent()
        drawRect(Brush.verticalGradient(0f to Color.Black, 0.2f to Color.Black, 0.44f to Color.Transparent),
            blendMode = androidx.compose.ui.graphics.BlendMode.DstIn)
    }) {
        when (tema) {
            TemaNavidad.Nevada -> nieve(t, 2..2) // y los copos grandes, por delante
            TemaNavidad.Terciopelo -> burbujas(t)
            TemaNavidad.Jersey -> nievePixel(t)
            TemaNavidad.Guirnalda, TemaNavidad.Reyes -> Unit
        }
    }
}

/**
 * El adorno de la cabecera de Inicio (detrás de las portadas, en el hueco de la izquierda; se va con ella al bajar):
 * la guirnalda, la estrella de Oriente, las bolas, la franja de punto.
 */
@Composable
fun AdornoTemporada(sonando: Boolean, modifier: Modifier = Modifier.fillMaxSize()) {
    val tema = Temporada.tema ?: return
    val t by rememberSegundos()
    val arriba = WindowInsets.statusBars.getTop(LocalDensity.current).toFloat()
    Canvas(modifier) {
        when (tema) {
            TemaNavidad.Nevada -> Unit
            TemaNavidad.Guirnalda -> guirnalda(t, sonando, arriba)
            TemaNavidad.Reyes -> estrellaDeOriente(t, arriba)
            TemaNavidad.Terciopelo -> bolas(t, arriba)
            TemaNavidad.Jersey -> punto(arriba + 64f * density)
        }
    }
}

// ------------------------------------------------------------ Nevada

private fun DrawScope.nieve(t: Float, capas: IntRange) {
    val dp = density
    val w = size.width
    val h = size.height
    val viento = sin(t * 0.13f) * 14f * dp
    for (i in 0 until 110) {
        val capa = i % 3 // 0 lejos, 1 en medio, 2 cerca
        if (capa !in capas) continue
        val r = (floatArrayOf(1.0f, 1.7f, 2.8f)[capa] + azar(i, 1) * 0.9f) * dp
        val vel = floatArrayOf(16f, 30f, 52f)[capa] * dp * (0.8f + azar(i, 4) * 0.4f)
        val recorrido = h + 40f * dp
        val y = (t * vel + azar(i, 3) * recorrido).dentroDe(recorrido) - 20f * dp
        val x = (azar(i, 2) * w + sin(t * (0.5f + azar(i, 5) * 0.6f) + i) * (5f + capa * 7f) * dp + viento * (capa + 1) / 3f)
            .dentroDe(w + 20f * dp) - 10f * dp
        val alfa = floatArrayOf(0.28f, 0.5f, 0.78f)[capa]
        if (capa == 2 && i % 4 == 2) copo(Offset(x, y), r * 2.4f, t * (0.4f + azar(i, 6)) + i, alfa)
        else drawCircle(Color.White.copy(alpha = alfa), r, Offset(x, y))
    }
}

/** Un copo de seis brazos (con sus ramitas). */
private fun DrawScope.copo(c: Offset, largo: Float, giro: Float, alfa: Float) {
    val color = Color.White.copy(alpha = alfa)
    val grosor = largo * 0.13f
    rotate(giro * 30f, c) {
        for (k in 0 until 6) {
            val a = k * PI.toFloat() / 3f
            val fin = Offset(c.x + cos(a) * largo, c.y + sin(a) * largo)
            drawLine(color, c, fin, grosor, StrokeCap.Round)
            val m = Offset(c.x + cos(a) * largo * 0.6f, c.y + sin(a) * largo * 0.6f)
            for (s in floatArrayOf(-1f, 1f)) {
                val b = a + s * 0.7f
                drawLine(color, m, Offset(m.x + cos(b) * largo * 0.32f, m.y + sin(b) * largo * 0.32f), grosor * 0.8f, StrokeCap.Round)
            }
        }
    }
}

// ------------------------------------------------------------ Guirnalda

private val BOMBILLAS = listOf(Color(0xFFFF4D4D), Color(0xFFFFC94D), Color(0xFF4DD68A), Color(0xFF5AA9FF), Color(0xFFFFF1C9))

/** La guirnalda: festones de bombillas de lado a lado bajo el saludo (la mitad derecha queda detrás de las portadas). */
private fun DrawScope.guirnalda(t: Float, sonando: Boolean, arriba: Float) {
    val dp = density
    val w = size.width
    val festones = maxOf(2, (w / (190f * dp)).roundToInt())
    val ancho = (w + 20f * dp) / festones
    val y0 = arriba + 58f * dp
    val ritmo = if (sonando) 2.4f else 1.1f
    var n = 0
    for (f in 0 until festones) {
        val x0 = -10f * dp + f * ancho
        val caida = (if (f % 2 == 0) 64f else 46f) * dp
        fun y(u: Float) = y0 + caida * 4f * u * (1f - u)
        val p = Path()
        for (k in 0..32) {
            val u = k / 32f
            if (k == 0) p.moveTo(x0, y(u)) else p.lineTo(x0 + u * ancho, y(u))
        }
        drawPath(p, Color(0xFF3A4A3C), style = Stroke(1.5f * dp))
        val porFeston = maxOf(5, (ancho / (27f * dp)).toInt())
        for (b in 0 until porFeston) {
            val u = (b + 0.5f) / porFeston
            val x = x0 + u * ancho
            val yb = y(u)
            val color = BOMBILLAS[n % BOMBILLAS.size]
            // parpadeo propio + una ola que recorre la guirnalda (más rápida con música)
            val ola = (t * ritmo * 3f - n * 0.55f).dentroDe(BOMBILLAS.size * 2f)
            val luz = (0.45f + 0.3f * (0.5f + 0.5f * sin(t * 2.1f * ritmo + n * 1.7f)) + if (ola < 1.2f) 0.35f * (1f - ola / 1.2f) else 0f).coerceIn(0f, 1f)
            val vaiven = sin(t * 1.3f + n * 0.9f) * 4f
            rotate(vaiven, Offset(x, yb)) {
                val centro = Offset(x, yb + 10f * dp)
                drawCircle(Brush.radialGradient(listOf(color.copy(alpha = 0.6f * luz), color.copy(alpha = 0f)), centro, 26f * dp), 26f * dp, centro)
                drawRoundRect(Color(0xFF2C3A30), Offset(x - 2.6f * dp, yb - 1f * dp), Size(5.2f * dp, 5.5f * dp), CornerRadius(1.2f * dp))
                drawOval(lerpColor(color.copy(alpha = 1f), Color.White, 0.3f * luz).copy(alpha = 0.55f + 0.45f * luz),
                    Offset(x - 4f * dp, yb + 3.8f * dp), Size(8f * dp, 12.5f * dp))
                drawOval(Color.White.copy(alpha = 0.6f * luz), Offset(x - 2f * dp, yb + 5.6f * dp), Size(2f * dp, 4.4f * dp))
            }
            n++
        }
    }
}

/** Luces lejanas fuera de foco (en el fondo): círculos blandos de los colores de las bombillas, casi quietos. */
private fun DrawScope.desenfocadas(t: Float) {
    val dp = density
    for (i in 0 until 18) {
        val color = BOMBILLAS[i % BOMBILLAS.size]
        val r = (16f + azar(i, 41) * 34f) * dp
        val c = Offset(
            azar(i, 42) * size.width + sin(t * 0.09f + i) * 16f * dp,
            azar(i, 43) * size.height + cos(t * 0.07f + i * 1.3f) * 12f * dp,
        )
        val a = (0.07f + azar(i, 44) * 0.08f) * (0.75f + 0.25f * sin(t * (0.4f + azar(i, 45)) + i))
        drawCircle(Brush.radialGradient(0f to color.copy(alpha = a), 0.7f to color.copy(alpha = a * 0.85f), 1f to color.copy(alpha = 0f), center = c, radius = r), r, c)
    }
}

private fun lerpColor(a: Color, b: Color, f: Float) = androidx.compose.ui.graphics.lerp(a, b, f.coerceIn(0f, 1f))

// ------------------------------------------------------------ Noche de Reyes

/** Las estrellas del cielo (en el fondo): pequeñas, cada una con su parpadeo. */
private fun DrawScope.estrellas(t: Float) {
    val dp = density
    for (i in 0 until 80) {
        val x = azar(i, 11) * size.width
        val y = azar(i, 12) * azar(i, 13) * size.height * 0.75f
        val r = (0.5f + azar(i, 14) * 1.1f) * dp
        val a = 0.25f + 0.55f * (0.5f + 0.5f * sin(t * (0.8f + azar(i, 15) * 2.2f) + i * 2.3f))
        drawCircle(Color(0xFFEAF0FF).copy(alpha = a), r, Offset(x, y))
    }
}

/** La estrella de Oriente con su estela (en la cabecera, arriba a la izquierda). */
private fun DrawScope.estrellaDeOriente(t: Float, arriba: Float) {
    val dp = density
    val c = Offset(62f * dp, arriba + 118f * dp)
    val oro = Color(0xFFFFE3A0)
    // la estela, hacia abajo a la derecha
    val fin = Offset(c.x + 150f * dp, c.y + 230f * dp)
    drawLine(Brush.linearGradient(listOf(oro.copy(alpha = 0.32f), oro.copy(alpha = 0f)), c, fin), c, fin, 10f * dp, StrokeCap.Round)
    drawLine(Brush.linearGradient(listOf(Color.White.copy(alpha = 0.5f), Color.White.copy(alpha = 0f)), c, fin), c, fin, 2.2f * dp, StrokeCap.Round)
    val late = 0.85f + 0.15f * sin(t * 1.6f)
    drawCircle(Brush.radialGradient(listOf(oro.copy(alpha = 0.42f * late), oro.copy(alpha = 0f)), c, 58f * dp), 58f * dp, c)
    // cuatro puntas (la de abajo, más larga)
    val puntas = listOf(Offset(0f, -1f) to 22f, Offset(1f, 0f) to 15f, Offset(0f, 1f) to 32f, Offset(-1f, 0f) to 15f)
    val cuerpo = Path()
    puntas.forEachIndexed { k, (d, l) ->
        val punta = Offset(c.x + d.x * l * dp * late, c.y + d.y * l * dp * late)
        val (sx, sy) = puntas[(k + 1) % 4].first
        val hombro = Offset(c.x + (d.x + sx) * 2.6f * dp, c.y + (d.y + sy) * 2.6f * dp)
        if (k == 0) cuerpo.moveTo(punta.x, punta.y) else cuerpo.lineTo(punta.x, punta.y)
        cuerpo.lineTo(hombro.x, hombro.y)
    }
    cuerpo.close()
    drawPath(cuerpo, Color(0xFFFFF4D6))
    drawCircle(Color.White, 3.2f * dp, c)
}

/** Una estrella fugaz cada 9 s, cruzando arriba en 1,1 s (en el fondo). */
private fun DrawScope.fugaz(t: Float) {
    val dp = density
    val ciclo = t.dentroDe(9f)
    if (ciclo < 1.1f) {
        val u = ciclo / 1.1f
        val ini = Offset(size.width * 0.95f, 40f * dp)
        val cabeza = Offset(ini.x - u * size.width * 0.55f, ini.y + u * 70f * dp)
        val cola = Offset(cabeza.x + 70f * dp, cabeza.y - 9f * dp)
        val a = sin(u * PI.toFloat())
        drawLine(Brush.linearGradient(listOf(Color.White.copy(alpha = 0.9f * a), Color.White.copy(alpha = 0f)), cabeza, cola), cabeza, cola, 1.8f * dp, StrokeCap.Round)
    }
}

// ------------------------------------------------------------ Terciopelo

private fun DrawScope.burbujas(t: Float) {
    val dp = density
    val h = size.height
    val oro = Color(0xFFF6D38A)
    for (i in 0 until 46) {
        val vel = (14f + azar(i, 21) * 22f) * dp
        val recorrido = h + 30f * dp
        val y = h + 15f * dp - (t * vel + azar(i, 22) * recorrido).dentroDe(recorrido)
        val x = azar(i, 23) * size.width + sin(t * 1.3f + i) * 4f * dp
        val r = (0.8f + azar(i, 24) * 1.6f) * dp
        val brillo = 0.35f + 0.65f * (0.5f + 0.5f * sin(t * (2f + azar(i, 25) * 3f) + i))
        // más visibles abajo, se apagan al subir
        val alto = (y / h).coerceIn(0f, 1f)
        val a = brillo * (0.25f + 0.6f * alto)
        drawCircle(oro.copy(alpha = a), r, Offset(x, y))
        if (i % 6 == 0 && brillo > 0.8f) {
            val l = r * 4.5f
            drawLine(oro.copy(alpha = a * 0.8f), Offset(x - l, y), Offset(x + l, y), 0.7f * dp, StrokeCap.Round)
            drawLine(oro.copy(alpha = a * 0.8f), Offset(x, y - l), Offset(x, y + l), 0.7f * dp, StrokeCap.Round)
        }
    }
}

/** Tres bolas de Navidad colgadas de hilos dorados, meciéndose (en la cabecera, a la izquierda). */
private fun DrawScope.bolas(t: Float, arriba: Float) {
    val dp = density
    // x, y del centro, radio (dp); y sus tres tonos: luz, medio, sombra
    val datos = listOf(
        Triple(Offset(34f, 150f), 17f, listOf(Color(0xFFFFF1C2), Color(0xFFD9A441), Color(0xFF4A2C06))),
        Triple(Offset(98f, 216f), 25f, listOf(Color(0xFFFF9C9C), Color(0xFFB3172F), Color(0xFF2E030B))),
        Triple(Offset(160f, 126f), 14f, listOf(Color(0xFFFFFAEB), Color(0xFFE6CF9A), Color(0xFF5C4520))),
    )
    val oro = Color(0xFFE9C46A)
    datos.forEachIndexed { i, (pos, radio, tonos) ->
        val ancla = Offset(pos.x * dp, 0f)
        val r = radio * dp
        rotate(sin(t * 0.8f + i * 2.1f) * 2.2f, ancla) {
            val c = Offset(pos.x * dp, arriba + pos.y * dp)
            drawLine(oro.copy(alpha = 0.55f), ancla, Offset(c.x, c.y - r - 6f * dp), 1f * dp)
            drawCircle(oro, 2.3f * dp, Offset(c.x, c.y - r - 6.5f * dp), style = Stroke(1.1f * dp))
            drawRoundRect(Brush.horizontalGradient(listOf(Color(0xFF8A6420), Color(0xFFF5DE9E), Color(0xFF8A6420)), c.x - r * 0.3f, c.x + r * 0.3f),
                Offset(c.x - r * 0.3f, c.y - r - 4.5f * dp), Size(r * 0.6f, 6f * dp), CornerRadius(1.4f * dp))
            drawCircle(Brush.radialGradient(0f to tonos[0], 0.42f to tonos[1], 1f to tonos[2], center = Offset(c.x - r * 0.38f, c.y - r * 0.42f), radius = r * 1.75f), r, c)
            // la roja lleva una cinta dorada
            if (i == 1) {
                val cinta = Path().apply {
                    moveTo(c.x - r, c.y - r * 0.12f)
                    quadraticTo(c.x, c.y + r * 0.16f, c.x + r, c.y - r * 0.12f)
                    lineTo(c.x + r, c.y + r * 0.12f)
                    quadraticTo(c.x, c.y + r * 0.42f, c.x - r, c.y + r * 0.12f)
                    close()
                }
                drawPath(cinta, Brush.horizontalGradient(listOf(Color(0xFF6E4A12), Color(0xFFF2D58C), Color(0xFF6E4A12)), c.x - r, c.x + r))
            }
            // el reflejo del terciopelo abajo y el brillo arriba
            drawCircle(Brush.radialGradient(listOf(Color(0x55FF4060), Color(0x00FF4060)), Offset(c.x + r * 0.35f, c.y + r * 0.75f), r * 0.7f), r * 0.7f, Offset(c.x + r * 0.35f, c.y + r * 0.75f))
            drawOval(Color.White.copy(alpha = 0.8f), Offset(c.x - r * 0.62f, c.y - r * 0.66f), Size(r * 0.46f, r * 0.28f))
            // y de vez en cuando un destello en el brillo
            val destello = ((t * 0.5f + i * 0.37f).dentroDe(1f) - 0.85f).coerceAtLeast(0f) / 0.15f
            if (destello > 0f) {
                val a = sin(destello * PI.toFloat())
                val g = Offset(c.x - r * 0.42f, c.y - r * 0.52f)
                val l = r * 0.9f * a
                drawLine(Color.White.copy(alpha = 0.9f * a), Offset(g.x - l, g.y), Offset(g.x + l, g.y), 1.1f * dp, StrokeCap.Round)
                drawLine(Color.White.copy(alpha = 0.9f * a), Offset(g.x, g.y - l), Offset(g.x, g.y + l), 1.1f * dp, StrokeCap.Round)
            }
        }
    }
}

// ------------------------------------------------------------ Jersey

private val ROJO_PUNTO = Color(0xFFC8302C)
private val BLANCO_PUNTO = Color(0xFFF4EFE6)
private val VERDE_PUNTO = Color(0xFF2E7D4F)

/** Copo (C) y abeto (A) de 7×7 puntos, como en los jerséis: X = punto blanco, V = verde, . = fondo. */
private val MOTIVOS = listOf(
    listOf("..X.X..", "X..X..X", ".X.X.X.", "XXX.XXX", ".X.X.X.", "X..X..X", "..X.X.."),
    listOf("...V...", "..VVV..", ".VVVVV.", "..VVV..", ".VVVVV.", "VVVVVVV", "...X..."),
)

/** La franja de punto (bajo el saludo, desde y0): una fila de cuadros, los motivos y los bordes en zigzag. */
private fun DrawScope.punto(y0: Float) {
    val dp = density
    val p = 3.4f * dp // un punto
    val filas = 13
    val alto = y0 + p * filas
    drawRect(ROJO_PUNTO, Offset(0f, y0), Size(size.width, p * filas))
    val columnas = (size.width / p).toInt() + 2
    fun puntada(col: Int, fila: Int, color: Color) {
        val x = col * p
        val y = y0 + fila * p
        // cada punto es una «V» de punto: dos óvalos inclinados
        rotate(-28f, Offset(x + p * 0.3f, y + p * 0.5f)) { drawOval(color, Offset(x, y + p * 0.12f), Size(p * 0.56f, p * 0.82f)) }
        rotate(28f, Offset(x + p * 0.7f, y + p * 0.5f)) { drawOval(color, Offset(x + p * 0.44f, y + p * 0.12f), Size(p * 0.56f, p * 0.82f)) }
    }
    for (c in 0 until columnas) {
        // fondo de punto (un poco más oscuro, para que se vea la textura)
        for (f in 0 until filas) puntada(c, f, Color(0xFFB02824))
        // cuadros arriba y abajo
        puntada(c, 0, if (c % 2 == 0) BLANCO_PUNTO else ROJO_PUNTO)
        puntada(c, 1, if (c % 2 == 1) BLANCO_PUNTO else ROJO_PUNTO)
        puntada(c, 11, if (c % 2 == 0) BLANCO_PUNTO else ROJO_PUNTO)
        // los motivos, de 7 de alto entre las filas 3 y 9, separados por 2 puntos
        val m = c / 9
        val dentro = c % 9
        if (dentro < 7) {
            val motivo = MOTIVOS[m % MOTIVOS.size]
            for (f in 0 until 7) when (motivo[f][dentro]) {
                'X' -> puntada(c, 3 + f, BLANCO_PUNTO)
                'V' -> puntada(c, 3 + f, VERDE_PUNTO)
            }
        }
    }
    // los bordes de arriba y de abajo, en zigzag
    for ((borde, hacia) in listOf(alto to 1f, y0 to -1f)) {
        val dientes = Path()
        dientes.moveTo(0f, borde)
        var x = 0f
        while (x < size.width + p * 2) {
            dientes.lineTo(x + p, borde + hacia * p * 0.9f)
            dientes.lineTo(x + p * 2, borde)
            x += p * 2
        }
        dientes.lineTo(size.width, borde)
        dientes.close()
        drawPath(dientes, ROJO_PUNTO)
    }
}

/** Nieve de píxeles (cuadraditos que caen a saltos, como la de un juego antiguo). */
private fun DrawScope.nievePixel(t: Float) {
    val dp = density
    val lado = 2.6f * dp
    val h = size.height
    for (i in 0 until 54) {
        val vel = (22f + azar(i, 31) * 26f) * dp
        val recorrido = h + 20f * dp
        val y = floor(((t * vel + azar(i, 32) * recorrido).dentroDe(recorrido)) / lado) * lado
        val x = floor((azar(i, 33) * size.width + (if (sin(t * 1.5f + i) > 0f) lado else 0f)) / lado) * lado
        val a = 0.3f + azar(i, 34) * 0.45f
        drawRect(Color.White.copy(alpha = a), Offset(x, y), Size(lado, lado))
        if (i % 5 == 0) {
            drawRect(Color.White.copy(alpha = a * 0.6f), Offset(x - lado, y), Size(lado, lado))
            drawRect(Color.White.copy(alpha = a * 0.6f), Offset(x + lado, y), Size(lado, lado))
            drawRect(Color.White.copy(alpha = a * 0.6f), Offset(x, y - lado), Size(lado, lado))
            drawRect(Color.White.copy(alpha = a * 0.6f), Offset(x, y + lado), Size(lado, lado))
        }
    }
}

// ------------------------------------------------------------ en Ajustes › Personalización

/** Lo que se puede elegir: aleatorio, cada uno de los cinco o ninguno. */
private val OPCIONES_TEMPORADA: List<Pair<String, String>> =
    listOf("aleatorio" to "Aleatorio") + TemaNavidad.entries.map { it.clave to it.nombre } + listOf("no" to "Ninguno")

/** «Temas de temporada»: cuál (o uno al azar cada vez que abres Apolus), con una muestra de cada uno. */
@Composable
fun BloqueTemporada(fondo: Color) {
    androidx.compose.foundation.layout.Column(
        Modifier.fillMaxWidth().clip(androidx.compose.foundation.shape.RoundedCornerShape(28.dp)).background(fondo).padding(vertical = 20.dp),
    ) {
        androidx.compose.foundation.layout.Column(Modifier.padding(horizontal = 20.dp)) {
            androidx.compose.material3.Text("Temas de temporada", style = cuerpo(16, A.Texto, androidx.compose.ui.text.font.FontWeight.SemiBold))
            androidx.compose.material3.Text(
                if (Temporada.esNavidad()) "Navidad, del 1 de diciembre al 6 de enero. Aleatorio: uno distinto cada vez que abres Apolus"
                else "Navidad, del 1 de diciembre al 6 de enero (ahora no toca)",
                style = cuerpo(13, A.Suave),
            )
        }
        androidx.compose.foundation.lazy.LazyRow(
            Modifier.padding(top = 16.dp), contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 20.dp),
            horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(14.dp),
        ) {
            items(OPCIONES_TEMPORADA.size) { i ->
                val (k, nombre) = OPCIONES_TEMPORADA[i]
                val si = com.nocheconfy.apolus.datos.Op.temporada.v == k
                androidx.compose.foundation.layout.Column(
                    Modifier.width(70.dp).pulsable(hundir = 0.92f) {
                        com.nocheconfy.apolus.datos.Op.temporada.poner(k)
                        Temporada.aplicar()
                    },
                    horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally,
                ) {
                    androidx.compose.foundation.layout.Box(
                        Modifier.size(52.dp).border(if (si) 2.dp else 0.dp, if (si) Color.White else Color.Transparent, CircleShape)
                            .padding(5.dp).clip(CircleShape),
                    ) { MuestraTemporada(k, Modifier.fillMaxSize()) }
                    androidx.compose.material3.Text(
                        nombre, style = cuerpo(12, if (si) A.Texto else A.Suave, if (si) androidx.compose.ui.text.font.FontWeight.SemiBold else androidx.compose.ui.text.font.FontWeight.Normal),
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center, maxLines = 2, modifier = Modifier.padding(top = 6.dp),
                    )
                }
            }
        }
    }
}

/** La muestra redonda de cada opción: su cielo y lo suyo (nieve, bombillas, la estrella, una bola, el punto). */
@Composable
private fun MuestraTemporada(k: String, modifier: Modifier) = Canvas(modifier) {
    val w = size.width
    val h = size.height
    when (k) {
        "nevada" -> {
            drawRect(Brush.verticalGradient(listOf(Color(0xFF2A4C74), Color(0xFF0B1420))))
            for (i in 0 until 9) drawCircle(Color.White.copy(alpha = 0.55f + azar(i, 3) * 0.4f), (0.8f + azar(i, 2) * 1.6f) * density,
                Offset(azar(i, 0) * w, azar(i, 1) * h))
        }
        "guirnalda" -> {
            drawRect(Color(0xFF1E100A))
            val p = Path().apply { moveTo(0f, h * 0.3f); quadraticTo(w * 0.5f, h * 0.75f, w, h * 0.3f) }
            drawPath(p, Color(0xFF3A4A3C), style = Stroke(1.2f * density))
            for (b in 0 until 4) {
                val u = (b + 0.5f) / 4f
                val x = u * w
                val y = h * 0.3f + h * 0.45f * 4f * u * (1f - u) * 0.5f + 3f * density
                drawCircle(BOMBILLAS[b].copy(alpha = 0.35f), 6f * density, Offset(x, y))
                drawCircle(BOMBILLAS[b], 2.6f * density, Offset(x, y))
            }
        }
        "reyes" -> {
            drawRect(Brush.verticalGradient(listOf(Color(0xFF15275A), Color(0xFF060B1A))))
            val c = Offset(w * 0.42f, h * 0.4f)
            drawLine(Color(0xFFFFE3A0).copy(alpha = 0.5f), c, Offset(w * 0.85f, h * 0.9f), 2f * density, StrokeCap.Round)
            drawCircle(Color(0xFFFFE3A0).copy(alpha = 0.35f), 7f * density, c)
            drawCircle(Color.White, 2.6f * density, c)
        }
        "terciopelo" -> {
            drawRect(Brush.radialGradient(listOf(Color(0xFF7A1428), Color(0xFF2A050E)), Offset(w * 0.5f, 0f), h))
            val c = Offset(w * 0.5f, h * 0.58f)
            drawLine(Color(0xFFE9C46A), Offset(c.x, 0f), Offset(c.x, c.y - 8f * density), 1f * density)
            drawCircle(Brush.radialGradient(0f to Color(0xFFFFF1C2), 0.45f to Color(0xFFD9A441), 1f to Color(0xFF4A2C06),
                center = Offset(c.x - 3f * density, c.y - 3f * density), radius = 13f * density), 8f * density, c)
        }
        "jersey" -> {
            drawRect(Color(0xFF0E1A12))
            drawRect(ROJO_PUNTO, Offset(0f, h * 0.32f), Size(w, h * 0.36f))
            for (i in 0 until 6) drawCircle(BLANCO_PUNTO, 1.6f * density, Offset(w * (i + 0.5f) / 6f, h * 0.5f))
        }
        "aleatorio" -> {
            val colores = TemaNavidad.entries.map { it.acento }
            for ((i, c) in colores.withIndex()) drawArc(c, i * 72f - 90f, 72f, true)
            drawCircle(Color(0xFF111114), w * 0.28f)
        }
        else -> {
            drawRect(Color(0xFF2A2A2E))
            drawLine(A.Tenue, Offset(w * 0.3f, h * 0.7f), Offset(w * 0.7f, h * 0.3f), 2f * density, StrokeCap.Round)
        }
    }
}
