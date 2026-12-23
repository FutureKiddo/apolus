// La Odisea (ver datos/Odisea.kt): tu año en Apolus, en pantallas como historias. Toca a la derecha para seguir y a la
// izquierda para volver; mantén pulsado para pararla; en el PC, las flechas, la barra espaciadora y Esc.
//
// Es un viaje por mar: cada pantalla tiene su color y su mar abajo, y un barco que avanza según vas pasando (al final ha
// cruzado). Entre una pantalla y otra pasa una ola que la tapa. Mientras la ves suenan tus canciones del año (por su
// estribillo), y el mar, el laurel y las chispas se mueven con la música (el Espectro); al cerrarla vuelve lo que sonaba.
// Hay dos preguntas (tu artista y tu canción: primero adivinas, luego se ve), tu podio, la carrera de tus artistas mes a
// mes, tu viaje (un mapa con una isla por mes), tu cielo (un punto por día), tu héroe y, al final, tu tarjeta del año para
// guardarla o compartirla. Todo se hace aquí: nada de esto sale de tu aparato si no lo compartes tú.
package com.nocheconfy.apolus.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nocheconfy.apolus.amigos.Amigos
import com.nocheconfy.apolus.amigos.Pista
import com.nocheconfy.apolus.datos.Biblioteca
import com.nocheconfy.apolus.datos.Mezclas
import com.nocheconfy.apolus.datos.Odisea
import com.nocheconfy.apolus.datos.Spotify
import com.nocheconfy.apolus.musica.Espectro
import com.nocheconfy.apolus.musica.Mando
import com.nocheconfy.apolus.plataforma.Contexto
import com.nocheconfy.apolus.plataforma.Dispositivo
import com.nocheconfy.apolus.plataforma.Imagenes
import com.nocheconfy.apolus.plataforma.LocalContexto
import com.nocheconfy.apolus.plataforma.guardarImagen
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin
import kotlin.math.sqrt

object OdiseaVista {
    var abierta by mutableStateOf(false)
    var paso by mutableIntStateOf(0)

    /** Con tus canciones de fondo (el altavoz de arriba la quita). */
    var musica by mutableStateOf(true)

    /** Si la pregunta de la pantalla de ahora ya está respondida (mientras no, no pasa sola). */
    internal var respondida by mutableStateOf(false)

    /** Para las capturas: la pantalla quieta (ya entrada y sin pasar sola). */
    @Volatile var fija = false

    /** Para las capturas: las preguntas, sin responder (si no, respondidas bien). */
    @Volatile var pregunta = false

    fun abrir(desde: Int = 0) {
        paso = desde
        abierta = true
    }

    fun cerrar() {
        abierta = false
    }
}

/** El oro del laurel de Apolus (fijo: la Odisea no cambia con los temas de temporada). */
private val ORO = Color(0xFFE9C46A)
private val TINTA_OSCURA = Color(0xFF141414)

/** Lo que dura cada pantalla si no la tocas. */
private const val DURACION = 8_000

/** En las capturas (y en las pruebas) no suena nada. */
private val enPrueba: Boolean get() = System.getProperty("apolus.prueba") == "1"

/** Lo que hay detrás de una pantalla, además del mar. */
private enum class Cielo { Nada, Estrellas, Chispas }

/**
 * Una pantalla: su color, el de sus letras, el de su mar, lo que suena mientras se ve, cuánto dura (si es una pregunta,
 * espera a que respondas) y lo que enseña ([t]: cuánto ha entrado, de 0 a 1).
 */
private class Pantalla(
    val fondo: Color, val tinta: Color, val mar: Color, val suena: Odisea.Tema?,
    val duracion: Int = DURACION, val pregunta: Boolean = false, val cielo: Cielo = Cielo.Nada,
    val contenido: @Composable (t: Float) -> Unit,
)

// ---------------------------------------------------------------- la música: lo que suena y cómo se mueve

/** Cómo suena ahora (de la música que pones), para que el mar y lo demás se muevan con ella. Se lee al dibujar. */
private object Ritmo {
    var graves by mutableFloatStateOf(0f)
    var golpe by mutableFloatStateOf(0f)
    var pulso by mutableFloatStateOf(0f)
    val bandas = FloatArray(24)
    var tic by mutableIntStateOf(0)
}

/**
 * Tus canciones del año de fondo: cada pantalla pide la suya y suena desde su parte del medio (donde suele estar el
 * estribillo). Al cerrar, vuelve lo que sonaba antes (en su punto, sonando o en pausa). Si tocas «Ponla», la música ya
 * es tuya: no se cambia ni se devuelve.
 */
private object Banda {
    private class Antes(val lista: List<com.nocheconfy.apolus.datos.Cancion>, val ms: Long, val sonaba: Boolean, val desde: String)

    private var antes: Antes? = null
    private var puesta: Odisea.Tema? = null
    private var propia = false
    private var trabajo: Job? = null

    fun abrir() {
        propia = false
        puesta = null
        val e = Mando.estado.value
        antes = e.cancion?.let { Antes(listOf(it) + e.siguientes.map { s -> s.second }, Mando.posicion(), e.sonando, e.desde) }
    }

    fun poner(alcance: CoroutineScope, t: Odisea.Tema?) {
        if (propia || t == null || !OdiseaVista.musica || enPrueba) return
        val ya = puesta
        if (ya != null && Biblioteca.mismaCancion(ya.titulo, ya.artista) == Biblioteca.mismaCancion(t.titulo, t.artista)) return
        puesta = t
        trabajo?.cancel()
        trabajo = alcance.launch {
            delay(300) // si pasas rápido, no se carga cada una
            val c = Amigos.cancionDe(pista(t)) ?: return@launch
            val dura = if (c.duracion > 0) c.duracion else t.duracion
            Mando.recibir(listOf(c), 0, "Tu Odisea", if (dura > 90_000) dura * 3 / 10 else 0L, true)
        }
    }

    fun callar() {
        trabajo?.cancel()
        if (!propia && puesta != null && Mando.estado.value.sonando) Mando.alternar()
        puesta = null
    }

    /** Has puesto tú algo («Ponla»): desde aquí, la música no se toca. */
    fun tuya() {
        propia = true
        trabajo?.cancel()
    }

    fun cerrar() {
        trabajo?.cancel()
        if (!propia && puesta != null) {
            val a = antes
            if (a != null) Mando.recibir(a.lista, 0, a.desde, a.ms, a.sonaba)
            else if (Mando.estado.value.sonando) Mando.alternar()
        }
        antes = null
        puesta = null
    }
}

// ---------------------------------------------------------------- la capa

@Composable
fun CapaOdisea(nav: Navegacion) {
    AnimatedVisibility(
        OdiseaVista.abierta,
        enter = fadeIn(tween(350)) + scaleIn(tween(450, easing = Salida), initialScale = 0.96f),
        exit = fadeOut(tween(250)),
    ) {
        val anio = remember { Odisea.anio() }
        val ctx = LocalContexto.current
        val resumen by produceState<Odisea.Resumen?>(null) {
            runCatching { Spotify.cargar(ctx) }
            value = Odisea.calcular(anio)
        }
        DisposableEffect(Unit) {
            Banda.abrir()
            onDispose { Banda.cerrar() }
        }
        // por encima de todo: lo de debajo no se toca
        Box(Modifier.fillMaxSize().background(Color.Black).pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent() } }) {
            val r = resumen
            when {
                r == null -> Preparando(anio)
                !r.hayAlgo -> SinOdisea(anio)
                else -> Historias(r, nav)
            }
        }
    }
}

@Composable
private fun Preparando(anio: Int) {
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        Anillo(Modifier.size(120.dp), ORO)
        Text("Preparando tu Odisea $anio", style = cuerpo(15, Color.White.copy(alpha = 0.75f)), modifier = Modifier.padding(top = 24.dp))
    }
}

@Composable
private fun SinOdisea(anio: Int) {
    Box(Modifier.fillMaxSize().background(Color(0xFF0B0B0D))) {
        Mar(Modifier.fillMaxSize(), Color(0xFF1E2A3A))
        Column(
            Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(28.dp),
            verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text("Tu Odisea $anio aún está casi vacía", style = titulo(28, Color.White), textAlign = TextAlign.Center)
            Text(
                "Pon música en Apolus y vuelve: se va llenando sola con lo que escuchas.", style = cuerpo(16, Color.White.copy(alpha = 0.8f)),
                textAlign = TextAlign.Center, modifier = Modifier.padding(top = 10.dp, bottom = 26.dp).widthIn(max = 420.dp),
            )
            BotonOdisea("Cerrar", ORO, Color.Black) { OdiseaVista.cerrar() }
        }
    }
}

// ---------------------------------------------------------------- las historias

@Composable
private fun Historias(r: Odisea.Resumen, nav: Navegacion) {
    val pantallas = remember(r) { pantallasDe(r) }
    val total = pantallas.size
    val i = OdiseaVista.paso.coerceIn(0, total - 1)
    val p = pantallas[i]
    val alcance = rememberCoroutineScope()
    var pausado by remember { mutableStateOf(false) }
    val avance = remember { Animatable(0f) }
    var animado by remember { mutableIntStateOf(-1) }
    fun siguiente() { if (i < total - 1) OdiseaVista.paso = i + 1 }
    fun atras() { if (i > 0) OdiseaVista.paso = i - 1 }

    // la barra de arriba se llena; al llenarse, la siguiente (las preguntas esperan a que respondas)
    LaunchedEffect(i, pausado, OdiseaVista.respondida) {
        if (animado != i) {
            avance.snapTo(0f)
            animado = i
            OdiseaVista.respondida = OdiseaVista.fija && !OdiseaVista.pregunta
        }
        if (OdiseaVista.fija) { avance.snapTo(0.45f); return@LaunchedEffect }
        if (pausado || i == total - 1) return@LaunchedEffect
        if (p.pregunta && !OdiseaVista.respondida) return@LaunchedEffect
        val resto = ((1f - avance.value) * p.duracion).toInt().coerceAtLeast(1)
        avance.animateTo(1f, tween(resto, easing = LinearEasing))
        OdiseaVista.paso = i + 1
    }

    // la música de cada pantalla
    LaunchedEffect(i, OdiseaVista.musica) {
        if (OdiseaVista.musica) Banda.poner(alcance, p.suena ?: r.canciones.firstOrNull())
    }

    // cómo suena, cada fotograma (en las capturas, quieto)
    LaunchedEffect(Unit) {
        if (OdiseaVista.fija) {
            Ritmo.graves = 0.35f; Ritmo.golpe = 0.4f; Ritmo.pulso = 0.5f
            for (k in Ritmo.bandas.indices) Ritmo.bandas[k] = (0.25f + 0.6f * abs(sin(k * 0.7f))).coerceAtMost(1f)
            Ritmo.tic++
            return@LaunchedEffect
        }
        while (true) {
            withFrameNanos {
                val suena = Mando.estado.value.sonando
                Espectro.leer(suena)
                Ritmo.graves = Espectro.graves
                Ritmo.golpe = Espectro.golpe
                Ritmo.pulso = Espectro.pulso
                Espectro.bandas(Ritmo.bandas.size, Ritmo.bandas)
                Ritmo.tic++
            }
        }
    }

    // la ola entre pantallas: la de antes se queda debajo y la nueva sube (o baja, si vuelves) tapándola
    var mostrada by remember { mutableIntStateOf(i) }
    var debajo by remember { mutableIntStateOf(-1) }
    var adelante by remember { mutableStateOf(true) }
    val ola = remember { Animatable(1f) }
    LaunchedEffect(i) {
        if (i == mostrada) return@LaunchedEffect
        adelante = i > mostrada
        debajo = mostrada
        mostrada = i
        ola.snapTo(0f)
        ola.animateTo(1f, tween(if (OdiseaVista.fija) 1 else 1_000, easing = Cruce))
        debajo = -1
    }

    val foco = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { foco.requestFocus() } }
    val viaje = { ((i + avance.value) / total.coerceAtLeast(1)).coerceIn(0f, 1f) }
    Box(
        Modifier.fillMaxSize().focusRequester(foco).focusable().onPreviewKeyEvent { e ->
            if (e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
            when (e.key) {
                Key.DirectionRight, Key.Spacebar, Key.Enter -> { siguiente(); true }
                Key.DirectionLeft, Key.Backspace -> { atras(); true }
                Key.Escape -> { OdiseaVista.cerrar(); true }
                else -> false
            }
        }
    ) {
        // tocar a un lado o al otro (debajo de lo de cada pantalla: sus botones se tocan antes)
        Box(
            Modifier.fillMaxSize().pointerInput(total) {
                detectTapGestures(
                    onPress = {
                        pausado = true
                        tryAwaitRelease()
                        pausado = false
                    },
                    onTap = { o -> if (o.x < size.width * 0.3f) atras() else siguiente() },
                )
            }
        )
        val visibles = if (debajo >= 0 && debajo != mostrada) listOf(debajo, mostrada) else listOf(mostrada)
        for (k in visibles) key(k) {
            val q = pantallas[k]
            val tapando = k == mostrada && debajo >= 0
            val entrada = remember { Animatable(if (OdiseaVista.fija) 1f else 0f) }
            LaunchedEffect(Unit) { entrada.animateTo(1f, tween(1400, easing = LinearEasing)) }
            Box(
                Modifier.fillMaxSize().drawWithContent {
                    if (!tapando || ola.value >= 1f) drawContent()
                    else clipPath(caminoOla(size, ola.value, adelante)) { this@drawWithContent.drawContent() }
                }.background(q.fondo)
            ) {
                when (q.cielo) {
                    Cielo.Estrellas -> Estrellas(Modifier.fillMaxSize(), q.tinta)
                    Cielo.Chispas -> Chispas(Modifier.fillMaxSize(), ORO)
                    Cielo.Nada -> {}
                }
                Mar(Modifier.fillMaxSize(), q.mar, barco = viaje, tintaBarco = q.tinta)
                Box(
                    Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()
                        .padding(start = 26.dp, end = 26.dp, top = 76.dp, bottom = 28.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(Modifier.widthIn(max = 560.dp).fillMaxSize()) { q.contenido(entrada.value) }
                }
            }
        }
        // la espuma en el borde de la ola
        if (debajo >= 0) Canvas(Modifier.fillMaxSize()) {
            val o = ola.value
            if (o in 0.001f..0.999f) {
                drawPath(caminoBordeOla(size, o, adelante), Color.White.copy(alpha = 0.55f * sin(PI.toFloat() * o)), style = Stroke(3.dp.toPx(), cap = StrokeCap.Round))
            }
        }
        // arriba: cuánto queda, la música y cerrar
        Column(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 14.dp, vertical = 10.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                for (k in 0 until total) {
                    val lleno = when {
                        k < i -> 1f
                        k == i -> if (i == total - 1) 1f else avance.value
                        else -> 0f
                    }
                    Box(Modifier.weight(1f).height(3.dp).clip(CircleShape).background(p.tinta.copy(alpha = 0.28f))) {
                        Box(Modifier.fillMaxHeight().fillMaxWidth(lleno).background(p.tinta.copy(alpha = 0.95f)))
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Ic.Candado, null, Modifier.size(14.dp), tint = p.tinta.copy(alpha = 0.8f))
                Text("Tu Odisea ${r.anio} · solo la ves tú", style = cuerpo(13, p.tinta.copy(alpha = 0.85f), FontWeight.SemiBold),
                    modifier = Modifier.padding(start = 6.dp).weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                BotonIcono(
                    if (OdiseaVista.musica) Ic.Volumen else Ic.Mudo, if (OdiseaVista.musica) "Sin música" else "Con música",
                    tam = 40.dp, iconoTam = 17.dp, fondo = p.tinta.copy(alpha = 0.14f), color = p.tinta,
                ) {
                    OdiseaVista.musica = !OdiseaVista.musica
                    if (!OdiseaVista.musica) Banda.callar()
                }
                Spacer(Modifier.width(8.dp))
                BotonIcono(Ic.Cerrar, "Cerrar", tam = 40.dp, iconoTam = 16.dp, fondo = p.tinta.copy(alpha = 0.14f), color = p.tinta) { OdiseaVista.cerrar() }
            }
        }
    }
}

/** La ola que tapa: sube desde abajo (o baja desde arriba si vuelves), con su borde ondulado. */
private fun caminoOla(s: Size, o: Float, adelante: Boolean): Path = Path().apply {
    val borde = bordeOla(s, o, adelante)
    if (adelante) {
        moveTo(0f, s.height)
        borde.forEach { (x, y) -> lineTo(x, y) }
        lineTo(s.width, s.height)
    } else {
        moveTo(0f, 0f)
        borde.forEach { (x, y) -> lineTo(x, y) }
        lineTo(s.width, 0f)
    }
    close()
}

private fun caminoBordeOla(s: Size, o: Float, adelante: Boolean): Path = Path().apply {
    bordeOla(s, o, adelante).forEachIndexed { k, (x, y) -> if (k == 0) moveTo(x, y) else lineTo(x, y) }
}

private fun bordeOla(s: Size, o: Float, adelante: Boolean): List<Pair<Float, Float>> {
    val alto = s.height * 1.12f
    val nivel = if (adelante) s.height + s.height * 0.06f - alto * o else -s.height * 0.06f + alto * o
    val amp = s.height * 0.045f * sin(PI.toFloat() * o)
    val pasos = 40
    return (0..pasos).map { k ->
        val x = s.width * k / pasos
        x to nivel + sin(x / s.width * 2f * PI.toFloat() * 1.3f + o * 7f) * amp
    }
}

/** Cuánto ha entrado la pieza [orden] de una pantalla (van saliendo una detrás de otra). */
private fun aparece(t: Float, orden: Int): Float = aparecef(t, orden.toFloat())

private fun aparecef(t: Float, orden: Float): Float = Salida.transform(((t * 1400f - orden * 110f) / 520f).coerceIn(0f, 1f))

/** De 0 a 1 pasándose un poco y volviendo (para lo que «salta» al entrar). */
private fun rebote(x: Float): Float {
    val c = 1.9f
    val y = x - 1f
    return 1f + (c + 1f) * y * y * y + c * y * y
}

/** Sube y aparece con la pantalla (la pieza [orden]). */
private fun Modifier.aparecer(t: Float, orden: Int, subir: Dp = 22.dp): Modifier = graphicsLayer {
    val a = aparece(t, orden)
    alpha = a
    translationY = (1f - a) * subir.toPx()
}

/** Una cuenta que va de 0 a su valor, a lo largo de [ms] (en las capturas, ya contada). */
@Composable
private fun cuenta(ms: Int = 1800, espera: Int = 300): Float {
    val c = remember { Animatable(if (OdiseaVista.fija) 1f else 0f) }
    LaunchedEffect(Unit) { c.animateTo(1f, tween(ms, espera, easing = Salida)) }
    return c.value
}

// ---------------------------------------------------------------- las pantallas

private fun pantallasDe(r: Odisea.Resumen): List<Pantalla> = buildList {
    val top = r.canciones
    val quinta = top.getOrNull(4) ?: top.lastOrNull()
    add(Pantalla(Color(0xFF07080D), Color.White, Color(0xFF2A2212), quinta, cielo = Cielo.Estrellas) { t -> Portada(r, t) })
    r.primera?.let { c -> add(Pantalla(Color(0xFF0E1B3A), Color.White, Color(0xFF1C3566), c, cielo = Cielo.Estrellas) { t -> Primera(r, c, t) }) }
    add(Pantalla(Color(0xFF0E2A47), Color.White, Color(0xFF1D4A75), quinta, cielo = Cielo.Chispas) { t -> Tiempo(r, t) })
    val a = r.artistas.firstOrNull()
    if (a != null && r.artistas.size >= 4) add(Pantalla(Color(0xFF1B1030), Color.White, Color(0xFF34205C), a.muestra, pregunta = true, duracion = 4_500) { t ->
        PreguntaArtista(r, t)
    })
    if (a != null) add(Pantalla(Color(0xFF3D0E1E), Color.White, Color(0xFF6A1A33), a.muestra) { t -> ArtistaDelAnio(r, a, t) })
    if (r.artistas.size >= 3) add(Pantalla(Color(0xFF111114), Color.White, Color(0xFF2A2212), r.artistas.getOrNull(1)?.muestra, cielo = Cielo.Chispas) { t ->
        Podio(r, t)
    })
    if (r.carrera.isNotEmpty()) add(Pantalla(Color(0xFF0D1D2B), Color.White, Color(0xFF173A52), r.artistas.getOrNull(1)?.muestra, duracion = 11_000) { t ->
        Carrera(r, t)
    })
    val c = top.firstOrNull()
    if (c != null && top.size >= 4) add(Pantalla(Color(0xFF0F2E2C), Color.White, Color(0xFF1B5E5C), top.getOrNull(3), pregunta = true, duracion = 4_500) { t ->
        PreguntaCancion(r, t)
    })
    if (c != null) add(Pantalla(ORO, TINTA_OSCURA, Color(0xFFC9A24A), c) { t -> CancionDelAnio(r, c, t) })
    if (top.size >= 3) add(Pantalla(Color(0xFF0F3B3A), Color.White, Color(0xFF1B5E5C), c, duracion = 9_000) { t -> TusCanciones(r, t) })
    val segunda = top.getOrNull(1) ?: c
    if (r.conHoras && r.porMes.count { it > 0 } >= 2) add(Pantalla(Color(0xFF0B2236), Color.White, Color(0xFF15405F), segunda, duracion = 10_000) { t ->
        Viaje(r, t)
    })
    if (r.conHoras && r.horaFuerte >= 0) add(Pantalla(Color(0xFF16123A), Color.White, Color(0xFF2C2670), segunda, cielo = Cielo.Estrellas) { t -> TuReloj(r, t) })
    if (r.conHoras && r.mejorDia != null && r.dias >= 2) add(Pantalla(Color(0xFF070B1C), Color.White, Color(0xFF16204A), top.getOrNull(2) ?: c, duracion = 9_000) { t ->
        TuCielo(r, t)
    })
    val h = r.heroe
    add(Pantalla(fondoHeroe(h), Color.White, marHeroe(h), top.getOrNull(2) ?: c, cielo = Cielo.Chispas, duracion = 9_000) { t -> TuHeroe(r, h, t) })
    if (r.spotifyMs >= 3_600_000) add(Pantalla(Color(0xFF0B2E1B), Color.White, Color(0xFF16502F), segunda) { t -> FueraDeApolus(r, t) })
    add(Pantalla(Color(0xFF07080D), Color.White, Color(0xFF2A2212), c, cielo = Cielo.Estrellas) { t -> Final(r, t) })
}

@Composable
private fun Portada(r: Odisea.Resumen, t: Float) {
    val luz = rememberInfiniteTransition(label = "toca")
    val parpadeo by luz.animateFloat(0.45f, 1f, infiniteRepeatable(tween(1100), RepeatMode.Reverse), label = "parpadeo")
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(220.dp).graphicsLayer { val e = rebote(aparece(t, 0)); scaleX = 0.6f + 0.4f * e; scaleY = scaleX; alpha = aparece(t, 0) },
            contentAlignment = Alignment.Center) {
            Anillo(Modifier.fillMaxSize(), ORO, progreso = aparecef(t, 0.5f))
            // el año, cifra a cifra, subiendo desde una raya
            Row {
                "${r.anio}".forEachIndexed { n, ch ->
                    Box(Modifier.clipToBounds()) {
                        Text("$ch", style = titulo(56, ORO), modifier = Modifier.graphicsLayer {
                            val a = aparecef(t, 2f + n * 0.7f)
                            translationY = (1f - a) * size.height
                        })
                    }
                }
            }
        }
        Palabras("Tu Odisea", titulo(54, Color.White), t, 5f, Modifier.padding(top = 22.dp), centrado = true)
        Text(
            "Tu año en Apolus, como un viaje por mar. Lo que has escuchado, tus horas y tus manías: solo para ti.",
            style = cuerpo(17, Color.White.copy(alpha = 0.82f)), textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 12.dp).widthIn(max = 380.dp).aparecer(t, 7),
        )
        Text("Toca para zarpar", style = cuerpo(15, ORO, FontWeight.SemiBold),
            modifier = Modifier.padding(top = 30.dp).aparecer(t, 9).graphicsLayer { alpha = if (OdiseaVista.fija) 1f else parpadeo })
    }
}

@Composable
private fun Primera(r: Odisea.Resumen, c: Odisea.Tema, t: Float) {
    val cuando = r.primeraCuando.takeIf { it > 0 }?.let { Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()) }
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        Palabras("Tu año empezó con…", titulo(30, Color.White), t, 0f, centrado = true)
        // la portada da media vuelta y se queda de frente
        Box(Modifier.padding(top = 30.dp).size(230.dp).graphicsLayer {
            val e = aparece(t, 3)
            rotationY = (1f - e) * -100f
            cameraDistance = 14f * density
            alpha = (e * 3f).coerceAtMost(1f)
            val s = 0.85f + 0.15f * e
            scaleX = s; scaleY = s
        }) { PortadaPista(pista(c), Modifier.fillMaxSize(), lado = 640, forma = esquinas(20)) }
        Text(c.titulo, style = titulo(if (c.titulo.length <= 18) 38 else 28, Color.White), textAlign = TextAlign.Center, maxLines = 2,
            overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 26.dp).aparecer(t, 6))
        Text(c.artista, style = cuerpo(18, Color.White.copy(alpha = 0.78f), FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.aparecer(t, 7))
        if (cuando != null) Text(
            "El ${cuando.dayOfMonth} de ${MESES_ODISEA[cuando.monthValue - 1]}, a las ${"%02d:%02d".format(cuando.hour, cuando.minute)}: lo primero que sonó en ${r.anio}.",
            style = cuerpo(16, ORO, FontWeight.SemiBold), textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 16.dp).widthIn(max = 380.dp).aparecer(t, 9),
        )
    }
}

@Composable
private fun Tiempo(r: Odisea.Resumen, t: Float) {
    val c = cuenta(2400, 500)
    val top = r.canciones.firstOrNull()
    val frase = buildString {
        append("Son ${horasYMinutos(r.ms)}, sin un solo anuncio.")
        if (top != null && top.duracion > 30_000) {
            val veces = r.ms / top.duracion
            if (veces >= 3) append(" Te daría para escuchar «${top.titulo}» ${miles(veces)} veces seguidas.")
        }
    }
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center) {
        Palabras("Este año has escuchado", titulo(28, Color.White), t, 0f)
        Rueda(r.minutos, c, titulo(if (r.minutos >= 100_000) 74 else 92, ORO), Modifier.padding(top = 4.dp).aparecer(t, 3))
        Palabras("minutos de música", titulo(28, Color.White), t, 4f)
        TextoEscrito(frase, ((t * 1400f - 900f) / 1600f).coerceIn(0f, 1f).let { if (OdiseaVista.fija) 1f else it },
            cuerpo(18, Color.White.copy(alpha = 0.88f)), Modifier.padding(top = 22.dp))
    }
}

@Composable
private fun PreguntaArtista(r: Odisea.Resumen, t: Float) {
    val buena = r.artistas.first()
    val opciones = remember(r) { r.artistas.take(4).shuffled(java.util.Random(r.anio.toLong() * 31)) }
    var elegida by remember { mutableStateOf<Int?>(if (OdiseaVista.fija && !OdiseaVista.pregunta) opciones.indexOf(buena) else null) }
    val revela = remember { Animatable(if (elegida != null) 1f else 0f) }
    LaunchedEffect(elegida) {
        if (elegida != null) {
            OdiseaVista.respondida = true
            revela.animateTo(1f, tween(900, easing = LinearEasing))
        }
    }
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        Palabras("¿Quién crees que fue tu artista del año?", titulo(30, Color.White), t, 0f, centrado = true)
        Text(if (elegida == null) "Toca uno" else "", style = cuerpo(15, ORO, FontWeight.SemiBold), modifier = Modifier.padding(top = 8.dp).aparecer(t, 4))
        Column(Modifier.padding(top = 18.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
            for (fila in 0..1) Row(horizontalArrangement = Arrangement.spacedBy(22.dp)) {
                for (col in 0..1) {
                    val k = fila * 2 + col
                    val a = opciones[k]
                    val esBuena = a == buena
                    val v = revela.value
                    val e = elegida
                    Column(
                        Modifier.width(132.dp).aparecer(t, 5 + k).pulsable(hundir = 0.92f) { if (elegida == null) elegida = k }
                            .graphicsLayer {
                                if (e != null) {
                                    alpha = if (esBuena || k == e) 1f else 1f - 0.65f * v
                                    if (k == e && !esBuena) translationX = sin(v * PI.toFloat() * 7f) * (1f - v) * 14.dp.toPx()
                                    if (esBuena) { val s = 1f + 0.08f * sin(v.coerceAtMost(1f) * PI.toFloat() / 2f); scaleX = s; scaleY = s }
                                }
                            },
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box(Modifier.size(124.dp), contentAlignment = Alignment.Center) {
                            FotoOdisea(a, Modifier.size(104.dp))
                            if (e != null && esBuena) Anillo(Modifier.fillMaxSize(), ORO, progreso = v)
                        }
                        Text(a.nombre, style = cuerpo(16, if (e != null && esBuena) ORO else Color.White, FontWeight.Bold), maxLines = 1,
                            overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 6.dp))
                    }
                }
            }
        }
        val e = elegida
        Text(
            when { e == null -> " "; opciones[e] == buena -> "¡Lo sabías! Era ${buena.nombre}."; else -> "Casi: era ${buena.nombre}." },
            style = titulo(24, ORO), textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 24.dp).graphicsLayer { alpha = revela.value; translationY = (1f - revela.value) * 16.dp.toPx() },
        )
    }
}

@Composable
private fun ArtistaDelAnio(r: Odisea.Resumen, a: Odisea.Artista, t: Float) {
    val parte = if (r.ms > 0) (a.ms * 100 / r.ms).toInt() else 0
    val c = cuenta(1800, 1100)
    val giro = rememberInfiniteTransition(label = "rayos")
    val angulo by giro.animateFloat(0f, 360f, infiniteRepeatable(tween(40_000, easing = LinearEasing)), label = "angulo")
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        Palabras("Tu artista del año", titulo(26, Color.White), t, 0f, centrado = true)
        Box(Modifier.padding(top = 18.dp).size(270.dp), contentAlignment = Alignment.Center) {
            // rayos de luz que giran detrás (laten con los golpes de la música)
            Canvas(Modifier.fillMaxSize().graphicsLayer { alpha = aparece(t, 1) }) {
                val gira = if (OdiseaVista.fija) 12f else angulo
                rotate(gira) {
                    val rayos = 18
                    for (k in 0 until rayos) {
                        val a0 = k * 2f * PI.toFloat() / rayos
                        val ancho = 0.07f
                        val largo = size.minDimension / 2f
                        val p = Path().apply {
                            moveTo(center.x, center.y)
                            lineTo(center.x + cos(a0 - ancho) * largo, center.y + sin(a0 - ancho) * largo)
                            lineTo(center.x + cos(a0 + ancho) * largo, center.y + sin(a0 + ancho) * largo)
                            close()
                        }
                        drawPath(p, ORO.copy(alpha = 0.07f + 0.12f * Ritmo.golpe))
                    }
                }
            }
            Box(Modifier.size(236.dp).graphicsLayer { val e = rebote(aparece(t, 1)); scaleX = e.coerceAtLeast(0f); scaleY = scaleX },
                contentAlignment = Alignment.Center) {
                Anillo(Modifier.fillMaxSize(), ORO, progreso = aparecef(t, 2.5f))
                FotoOdisea(a, Modifier.size(172.dp))
            }
        }
        Palabras(a.nombre, titulo(if (a.nombre.length <= 14) 46 else 34, Color.White), t, 4f, Modifier.padding(top = 18.dp), centrado = true)
        Text(
            "${horasYMinutos((a.ms * c).toLong())} · ${escuchas((a.veces * c).toInt())}", style = cuerpo(18, ORO, FontWeight.SemiBold),
            modifier = Modifier.padding(top = 8.dp).aparecer(t, 6),
        )
        if (parte >= 5) Row(Modifier.padding(top = 14.dp).aparecer(t, 8), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(50.dp), contentAlignment = Alignment.Center) {
                Canvas(Modifier.fillMaxSize()) {
                    val g = 5.dp.toPx()
                    drawCircle(Color.White.copy(alpha = 0.16f), size.minDimension / 2f - g / 2f, style = Stroke(g))
                    drawArc(ORO, -90f, 360f * parte / 100f * c, false, topLeft = Offset(g / 2f, g / 2f),
                        size = Size(size.width - g, size.height - g), style = Stroke(g, cap = StrokeCap.Round))
                }
                Text("${(parte * c).toInt()}", style = titulo(16, Color.White))
            }
            Text("de cada 100 minutos de música, fueron suyos.", style = cuerpo(16, Color.White.copy(alpha = 0.85f)),
                modifier = Modifier.padding(start = 12.dp).widthIn(max = 230.dp))
        }
    }
}

@Composable
private fun Podio(r: Odisea.Resumen, t: Float) {
    val tres = r.artistas.take(3)
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center) {
        Palabras("Tu podio", titulo(44, Color.White), t, 0f)
        Text("Los que más sonaron en tu año", style = cuerpo(16, Color.White.copy(alpha = 0.75f)), modifier = Modifier.aparecer(t, 2))
        // segundo, primero y tercero; los cajones suben (primero el tercero) y encima cae cada uno
        Row(Modifier.padding(top = 26.dp).fillMaxWidth().height(300.dp), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            for ((lugar, orden, alto) in listOf(Triple(1, 4, 104), Triple(0, 6, 150), Triple(2, 3, 76))) {
                val a = tres.getOrNull(lugar) ?: continue
                val sube = aparecef(t, orden.toFloat())
                val cae = rebote(aparecef(t, orden + 1.6f))
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.graphicsLayer { alpha = cae.coerceIn(0f, 1f); translationY = (1f - cae) * -60.dp.toPx() }, contentAlignment = Alignment.Center) {
                        val foto = if (lugar == 0) 92.dp else 70.dp
                        Box(Modifier.size(foto + 26.dp), contentAlignment = Alignment.Center) {
                            if (lugar == 0) Anillo(Modifier.fillMaxSize(), ORO, progreso = aparecef(t, orden + 2.5f))
                            FotoOdisea(a, Modifier.size(foto))
                        }
                    }
                    Text(a.nombre, style = cuerpo(15, Color.White, FontWeight.Bold), maxLines = 2, overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center, modifier = Modifier.padding(vertical = 6.dp).graphicsLayer { alpha = cae.coerceIn(0f, 1f) })
                    Box(
                        Modifier.fillMaxWidth().height((alto * sube).dp).clip(RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp))
                            .background(if (lugar == 0) ORO else Color.White.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.TopCenter,
                    ) {
                        Text("${lugar + 1}", style = titulo(if (lugar == 0) 44 else 34, if (lugar == 0) TINTA_OSCURA else Color.White),
                            modifier = Modifier.padding(top = 8.dp).graphicsLayer { alpha = sube })
                    }
                }
            }
        }
        r.artistas.drop(3).take(2).forEachIndexed { n, a ->
            Row(Modifier.fillMaxWidth().padding(top = if (n == 0) 16.dp else 8.dp).aparecer(t, 9 + n), verticalAlignment = Alignment.CenterVertically) {
                Text("${n + 4}", style = titulo(22, Color.White.copy(alpha = 0.55f)), modifier = Modifier.width(30.dp))
                FotoOdisea(a, Modifier.size(42.dp))
                Text(a.nombre, style = cuerpo(17, Color.White, FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(start = 12.dp))
            }
        }
    }
}

@Composable
private fun Carrera(r: Odisea.Resumen, t: Float) {
    val carrera = r.carrera
    // los meses van pasando (de 0 a 12) y las barras crecen con lo que llevaba cada uno; se adelantan al cambiar de puesto
    val mes = remember { Animatable(if (OdiseaVista.fija) 12f else 0f) }
    LaunchedEffect(Unit) { mes.animateTo(12f, tween(8_200, 700, easing = LinearEasing)) }
    val m = mes.value
    val llevan = carrera.map { c ->
        val entero = floor(m).toInt().coerceIn(0, 12)
        var s = 0L
        for (k in 0 until entero) s += c.porMes[k]
        if (entero < 12) s += (c.porMes[entero] * (m - entero)).toLong()
        s
    }
    val maximo = (llevan.maxOrNull() ?: 1L).coerceAtLeast(1L)
    val puestos = llevan.indices.sortedByDescending { llevan[it] }
    val acabado = m >= 11.999f
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center) {
        Palabras("Tu carrera del año", titulo(36, Color.White), t, 0f)
        Text("Tus artistas, mes a mes", style = cuerpo(16, Color.White.copy(alpha = 0.75f)), modifier = Modifier.aparecer(t, 2))
        Box(Modifier.padding(top = 16.dp).fillMaxWidth().aparecer(t, 3)) {
            val mesVisto = floor(m).toInt().coerceIn(0, 11)
            Text(MESES_ODISEA[mesVisto].replaceFirstChar { it.uppercase() }, style = titulo(34, ORO), modifier = Modifier.align(Alignment.CenterEnd))
        }
        val fila = 62.dp
        Box(Modifier.padding(top = 14.dp).fillMaxWidth().height(fila * carrera.size).aparecer(t, 4)) {
            carrera.forEachIndexed { k, c ->
                val puesto = puestos.indexOf(k)
                val y by animateFloatAsState(puesto.toFloat(), spring(dampingRatio = 0.75f, stiffness = 200f), label = "puesto")
                val gana = acabado && puesto == 0
                Row(Modifier.offset(y = fila * y).fillMaxWidth().height(fila - 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(46.dp), contentAlignment = Alignment.Center) {
                        FotoOdisea(c.artista, Modifier.size(if (gana) 46.dp else 42.dp))
                    }
                    BoxWithConstraints(Modifier.weight(1f).padding(start = 10.dp)) {
                        val f = (llevan[k].toFloat() / maximo).coerceIn(0.02f, 1f)
                        Box(Modifier.fillMaxWidth(f).height(38.dp).clip(RoundedCornerShape(10.dp))
                            .background(if (gana) ORO else colorCarrera(k).copy(alpha = 0.85f)))
                        Row(Modifier.height(38.dp).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(c.artista.nombre, style = cuerpo(15, if (gana) TINTA_OSCURA else Color.White, FontWeight.Bold), maxLines = 1,
                                overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                            Text(horasCortas(llevan[k]), style = cuerpo(13, if (gana) TINTA_OSCURA else Color.White.copy(alpha = 0.85f), FontWeight.SemiBold))
                        }
                    }
                }
            }
        }
        val lider = carrera.getOrNull(puestos.first())?.artista?.nombre.orEmpty()
        Text(if (acabado) "Y ganó $lider." else " ", style = titulo(26, ORO), modifier = Modifier.padding(top = 12.dp))
    }
}

private fun colorCarrera(k: Int) = listOf(Color(0xFF4A78C2), Color(0xFFC2574A), Color(0xFF3E9C7A), Color(0xFF8A5CC2), Color(0xFFC28A3E))[k % 5]

@Composable
private fun PreguntaCancion(r: Odisea.Resumen, t: Float) {
    val buena = r.canciones.first()
    val opciones = remember(r) { r.canciones.take(4).shuffled(java.util.Random(r.anio.toLong() * 17 + 3)) }
    // en qué orden se encienden al responder: de la que menos a la que más
    val orden = remember(opciones) { opciones.indices.sortedBy { opciones[it].veces } }
    var elegida by remember { mutableStateOf<Int?>(if (OdiseaVista.fija && !OdiseaVista.pregunta) opciones.indexOf(buena) else null) }
    val revela = remember { Animatable(if (elegida != null) 1f else 0f) }
    LaunchedEffect(elegida) {
        if (elegida != null) {
            OdiseaVista.respondida = true
            revela.animateTo(1f, tween(1800, easing = LinearEasing))
        }
    }
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center) {
        Palabras("¿Cuál fue tu canción más escuchada?", titulo(30, Color.White), t, 0f)
        Text(if (elegida == null) "Toca una" else "", style = cuerpo(15, ORO, FontWeight.SemiBold), modifier = Modifier.padding(top = 6.dp).aparecer(t, 4))
        Column(Modifier.padding(top = 18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            opciones.forEachIndexed { k, c ->
                val e = elegida
                val esBuena = c == buena
                // cada fila se enciende en su turno (y dice cuántas veces la pusiste)
                val turno = orden.indexOf(k)
                val luz = if (e == null) 0f else ((revela.value * 4.6f - turno) / 1f).coerceIn(0f, 1f)
                val fondo = when {
                    esBuena && luz > 0.5f -> ORO
                    luz > 0f -> Color.White.copy(alpha = 0.1f + 0.12f * luz)
                    else -> Color.White.copy(alpha = 0.1f)
                }
                val tinta = if (esBuena && luz > 0.5f) TINTA_OSCURA else Color.White
                Row(
                    Modifier.fillMaxWidth().aparecer(t, 5 + k).graphicsLayer {
                        if (e == k && !esBuena) translationX = sin(revela.value.coerceAtMost(0.4f) / 0.4f * PI.toFloat() * 5f) * (1f - revela.value) * 12.dp.toPx()
                    }.pulsable(hundir = 0.97f) { if (elegida == null) elegida = k }
                        .clip(RoundedCornerShape(18.dp)).background(fondo)
                        .border(2.dp, if (e == k) Color.White.copy(alpha = 0.85f) else Color.Transparent, RoundedCornerShape(18.dp))
                        .padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    PortadaPista(pista(c), Modifier.size(52.dp), lado = 160, forma = esquinas(10))
                    Column(Modifier.weight(1f).padding(start = 12.dp)) {
                        Text(c.titulo, style = cuerpo(17, tinta, FontWeight.Bold), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(c.artista, style = cuerpo(14, tinta.copy(alpha = 0.75f)), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    if (luz > 0f) Text(veces(c.veces), style = titulo(17, tinta), modifier = Modifier.graphicsLayer { alpha = luz })
                    if (esBuena && luz > 0.5f) Icon(Ic.Visto, null, Modifier.padding(start = 6.dp).size(18.dp), tint = TINTA_OSCURA)
                }
            }
        }
        val e = elegida
        Text(
            when { e == null -> " "; opciones[e] == buena -> "¡Exacto!"; else -> "Era «${buena.titulo}»." },
            style = titulo(24, ORO), modifier = Modifier.padding(top = 20.dp).graphicsLayer { alpha = ((revela.value - 0.75f) * 4f).coerceIn(0f, 1f) },
        )
    }
}

@Composable
private fun CancionDelAnio(r: Odisea.Resumen, c: Odisea.Tema, t: Float) {
    val alcance = rememberCoroutineScope()
    val n = cuenta(1600, 1300)
    // el disco gira (más deprisa con cada golpe)
    var angulo by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        if (OdiseaVista.fija) { angulo = 40f; return@LaunchedEffect }
        var antes = 0L
        while (true) withFrameNanos { ns ->
            val dt = if (antes == 0L) 0f else (ns - antes) / 1e9f
            antes = ns
            angulo = (angulo + dt * (200f + 260f * Ritmo.golpe)) % 360f
        }
    }
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        Palabras("Tu canción del año", titulo(26, TINTA_OSCURA), t, 0f, centrado = true)
        Box(Modifier.padding(top = 22.dp).size(width = 310.dp, height = 230.dp)) {
            // el disco sale de la funda hacia la derecha
            Box(Modifier.align(Alignment.CenterStart).size(214.dp).graphicsLayer {
                translationX = aparece(t, 3) * 86.dp.toPx(); rotationZ = angulo
            }) { DiscoNegro(Modifier.fillMaxSize()) }
            PortadaPista(pista(c), Modifier.align(Alignment.CenterStart).size(220.dp).graphicsLayer {
                val e = rebote(aparece(t, 2)); scaleX = 0.7f + 0.3f * e; scaleY = scaleX; rotationZ = -4f * e; alpha = aparece(t, 2)
            }, lado = 640, forma = esquinas(18))
        }
        // las barras de la música
        Canvas(Modifier.padding(top = 14.dp).size(width = 240.dp, height = 34.dp).graphicsLayer { alpha = aparece(t, 4) }) {
            Ritmo.tic
            val b = Ritmo.bandas
            val w = size.width / b.size
            for (k in b.indices) {
                val h = (0.12f + 0.88f * b[k]) * size.height
                drawRoundRect(TINTA_OSCURA.copy(alpha = 0.8f), Offset(k * w + w * 0.2f, size.height - h), Size(w * 0.6f, h),
                    androidx.compose.ui.geometry.CornerRadius(w * 0.3f))
            }
        }
        Palabras(c.titulo, titulo(if (c.titulo.length <= 18) 40 else 30, TINTA_OSCURA), t, 5f, Modifier.padding(top = 14.dp), centrado = true)
        Text(c.artista, style = cuerpo(18, TINTA_OSCURA.copy(alpha = 0.75f), FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.aparecer(t, 7))
        Row(Modifier.padding(top = 12.dp).aparecer(t, 8), verticalAlignment = Alignment.Bottom) {
            Text("La pusiste ", style = titulo(22, TINTA_OSCURA))
            Rueda((c.veces).toLong(), n, titulo(30, TINTA_OSCURA))
            Text(if (c.veces == 1) " vez" else " veces", style = titulo(22, TINTA_OSCURA))
        }
        Box(Modifier.padding(top = 18.dp).aparecer(t, 9)) {
            BotonOdisea("Ponla", TINTA_OSCURA, ORO, Ic.PlayR) {
                Banda.tuya()
                escuchar(alcance, r.canciones.map { pista(it) }, 0, "Tu Odisea ${r.anio}")
            }
        }
    }
}

@Composable
private fun TusCanciones(r: Odisea.Resumen, t: Float) {
    val alcance = rememberCoroutineScope()
    val ctx = LocalContexto.current
    var guardada by remember { mutableStateOf(false) }
    var guardando by remember { mutableStateOf(false) }
    val cinco = r.canciones.take(5)
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center) {
        Palabras("Tus canciones", titulo(42, Color.White), t, 0f)
        Text("De la quinta a la primera", style = cuerpo(16, Color.White.copy(alpha = 0.75f)), modifier = Modifier.padding(bottom = 14.dp).aparecer(t, 2))
        val pistas = r.canciones.map { pista(it) }
        cinco.forEachIndexed { n, c ->
            // la cuenta atrás: entra la quinta, luego la cuarta… y la primera, la última y dorada
            val turno = 3f + (cinco.size - 1 - n) * 1.7f
            val a = rebote(aparecef(t, turno))
            val primera = n == 0
            Row(
                Modifier.fillMaxWidth().padding(vertical = 4.dp).graphicsLayer {
                    alpha = aparecef(t, turno)
                    translationX = (1f - a) * 140.dp.toPx()
                    rotationZ = (1f - a) * 4f
                }.clip(RoundedCornerShape(18.dp)).background(if (primera) ORO else Color.Transparent).padding(horizontal = if (primera) 10.dp else 0.dp, vertical = if (primera) 8.dp else 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val tinta = if (primera) TINTA_OSCURA else Color.White
                Text("${n + 1}", style = titulo(if (primera) 30 else 24, if (primera) TINTA_OSCURA else Color.White.copy(alpha = 0.55f)), modifier = Modifier.width(34.dp))
                PortadaPista(pistas[n], Modifier.size(if (primera) 62.dp else 52.dp), lado = 160, forma = esquinas(10))
                Column(Modifier.weight(1f).padding(start = 14.dp)) {
                    Text(c.titulo, style = cuerpo(if (primera) 20 else 18, tinta, FontWeight.Bold), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("${c.artista} · ${veces(c.veces)}", style = cuerpo(14, tinta.copy(alpha = 0.72f)), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        Row(Modifier.padding(top = 20.dp).aparecer(t, 13), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            BotonOdisea("Ponlas", ORO, TINTA_OSCURA, Ic.PlayR) {
                Banda.tuya()
                escuchar(alcance, pistas, 0, "Tu Odisea ${r.anio}")
            }
            BotonOdisea(
                when { guardada -> "En tu Biblioteca"; guardando -> "Guardando…"; else -> "Guardar lista" },
                Color.White.copy(alpha = 0.14f), Color.White, if (guardada) Ic.Hecho else Ic.Anadir,
            ) {
                if (guardada || guardando) return@BotonOdisea
                guardando = true
                alcance.launch {
                    val ok = runCatching { guardarLista(ctx, r) }.getOrDefault(false)
                    guardando = false
                    guardada = ok
                    Avisos.decir(if (ok) "«Tu Odisea ${r.anio}» ya está en tu Biblioteca" else "No se ha podido guardar la lista")
                }
            }
        }
    }
}

/** Tu viaje: un mapa con una isla por mes (más grande cuanto más sonó) y tu barco recorriéndolas. */
@Composable
private fun Viaje(r: Odisea.Resumen, t: Float) {
    val navega = remember { Animatable(if (OdiseaVista.fija) 1f else 0f) }
    LaunchedEffect(Unit) { navega.animateTo(1f, tween(6_500, 900, easing = LinearEasing)) }
    val v = navega.value
    val max = (r.porMes.maxOrNull() ?: 1L).coerceAtLeast(1L)
    val fuerte = r.porMes.indices.maxBy { r.porMes[it] }
    val medidor = rememberTextMeasurer()
    val conMusica = r.porMes.count { it > 0 }
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center) {
        Palabras("Tu viaje por ${r.anio}", titulo(36, Color.White), t, 0f)
        Text("Doce meses, doce islas: más grandes cuanta más música", style = cuerpo(16, Color.White.copy(alpha = 0.75f)), modifier = Modifier.aparecer(t, 2))
        Canvas(Modifier.padding(top = 14.dp).fillMaxWidth().aspectRatio(0.92f).aparecer(t, 3)) {
            val puntos = islas(size)
            // la ruta, a trazos, hasta donde ha llegado el barco
            val total = puntos.size - 1
            val recorrido = v * total
            val ruta = Path()
            ruta.moveTo(puntos[0].x, puntos[0].y)
            for (k in 1..total) {
                val f = (recorrido - (k - 1)).coerceIn(0f, 1f)
                if (f <= 0f) break
                val a = puntos[k - 1]
                val b = puntos[k]
                ruta.lineTo(a.x + (b.x - a.x) * f, a.y + (b.y - a.y) * f)
            }
            drawPath(ruta, ORO.copy(alpha = 0.75f), style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(8.dp.toPx(), 7.dp.toPx()))))
            // las islas: salen cuando el barco llega
            val base = size.width * 0.03f
            for (m in 0 until 12) {
                val llega = ((recorrido - m + 0.6f) * 2.2f).coerceIn(0f, 1f)
                val s = if (llega <= 0f) 0f else rebote(llega)
                val p = puntos[m]
                val valor = r.porMes[m].toFloat() / max
                if (r.porMes[m] <= 0L) {
                    drawCircle(Color.White.copy(alpha = 0.25f * s.coerceIn(0f, 1f)), base * 0.35f * s, p)
                } else {
                    val radio = (base + size.width * 0.045f * sqrt(valor)) * s
                    drawCircle(Color(0xFF2C6E8F).copy(alpha = 0.55f), radio * 1.35f, p)
                    drawCircle(Color(0xFFE8D29A), radio, p)
                    drawCircle(Color(0xFF3C8D5A), radio * 0.72f, Offset(p.x - radio * 0.08f, p.y - radio * 0.1f))
                    drawCircle(Color(0xFF5DB27A), radio * 0.34f, Offset(p.x - radio * 0.22f, p.y - radio * 0.26f))
                    if (m == fuerte && s > 0.9f) {
                        // la bandera de tu mes
                        val asta = Offset(p.x + radio * 0.2f, p.y - radio * 0.3f)
                        drawLine(Color.White, asta, Offset(asta.x, asta.y - radio * 1.2f - 10.dp.toPx()), 2.dp.toPx())
                        val bandera = Path().apply {
                            moveTo(asta.x, asta.y - radio * 1.2f - 10.dp.toPx())
                            lineTo(asta.x + 16.dp.toPx(), asta.y - radio * 1.2f - 5.dp.toPx())
                            lineTo(asta.x, asta.y - radio * 1.2f)
                            close()
                        }
                        drawPath(bandera, ORO)
                    }
                }
                if (s > 0.05f) {
                    val letra = medidor.measure("EFMAMJJASOND"[m].toString(), TextStyle(color = Color.White.copy(alpha = 0.8f * s.coerceIn(0f, 1f)),
                        fontSize = cuerpo(12).fontSize, fontWeight = FontWeight.SemiBold))
                    drawText(letra, topLeft = Offset(p.x - letra.size.width / 2f, p.y + base * 1.5f + size.width * 0.045f * sqrt(valor) * 1.35f))
                }
            }
            // el barco, donde va, mirando hacia donde navega
            val k = floor(recorrido).toInt().coerceIn(0, total - 1)
            val f = (recorrido - k).coerceIn(0f, 1f)
            val a = puntos[k]
            val b = puntos[k + 1]
            val pos = Offset(a.x + (b.x - a.x) * f, a.y + (b.y - a.y) * f)
            val haciaDerecha = b.x >= a.x
            dibujarBarco(pos, size.width * 0.085f, Color.White, if (haciaDerecha) 1f else -1f, atan2(b.y - a.y, abs(b.x - a.x)) * 0.25f)
        }
        Text(
            if (v >= 0.98f) "Tu mes: ${MESES_ODISEA[fuerte]}" else " ",
            style = titulo(22, ORO), modifier = Modifier.padding(top = 8.dp).graphicsLayer { alpha = ((v - 0.9f) * 10f).coerceIn(0f, 1f) },
        )
        Text("${horasYMinutos(r.porMes[fuerte])} de música ese mes. Navegaste $conMusica ${if (conMusica == 1) "mes" else "meses"} con música.",
            style = cuerpo(16, Color.White.copy(alpha = 0.8f)),
            modifier = Modifier.padding(top = 4.dp).aparecer(t, 6))
    }
}

/** Dónde va cada isla: tres filas de cuatro, en zigzag (izquierda a derecha, luego al revés), un poco desordenadas. */
private fun islas(s: Size): List<Offset> {
    val aleatorio = java.util.Random(12)
    return (0 until 12).map { m ->
        val fila = m / 4
        val col = if (fila % 2 == 0) m % 4 else 3 - m % 4
        val x = s.width * (0.14f + col * 0.24f) + (aleatorio.nextFloat() - 0.5f) * s.width * 0.06f
        val y = s.height * (0.17f + fila * 0.31f) + (aleatorio.nextFloat() - 0.5f) * s.height * 0.07f
        Offset(x, y)
    }
}

@Composable
private fun TuReloj(r: Odisea.Resumen, t: Float) {
    val h = r.horaFuerte
    val (titulo, frase) = when (h) {
        in 6..11 -> "Eres de mañanas" to "La música te acompaña desde que te levantas."
        in 12..15 -> "Eres de sobremesa" to "Después de comer es cuando más suena."
        in 16..20 -> "Eres de tardes" to "Tus tardes tienen banda sonora."
        in 2..5 -> "Eres de madrugada" to "Cuando todos duermen, tú das al play."
        else -> "Eres de noches" to "Lo tuyo es la música con la luz apagada."
    }
    val barre = cuenta(1700, 700)
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        Text("Tu reloj", style = cuerpo(18, ORO, FontWeight.SemiBold), modifier = Modifier.aparecer(t, 0))
        Palabras(titulo, titulo(40, Color.White), t, 1f, centrado = true)
        Box(Modifier.padding(vertical = 22.dp).size(280.dp).aparecer(t, 3, 0.dp), contentAlignment = Alignment.Center) {
            RelojHoras(r.porHora, h, barre, Modifier.fillMaxSize())
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.graphicsLayer { alpha = ((barre - 0.85f) * 6f).coerceIn(0f, 1f) }) {
                Text("%02d:00".format(h), style = titulo(34, Color.White))
                Text("tu hora", style = cuerpo(13, Color.White.copy(alpha = 0.7f)))
            }
        }
        Text("$frase A las ${"%02d:00".format(h)} es cuando más música suena.", style = cuerpo(17, Color.White.copy(alpha = 0.85f)),
            textAlign = TextAlign.Center, modifier = Modifier.widthIn(max = 420.dp).aparecer(t, 6))
    }
}

/** Tu cielo: un punto por día del año (una fila por mes), que se encienden; tu mejor día, una estrella; tu racha, unida. */
@Composable
private fun TuCielo(r: Odisea.Resumen, t: Float) {
    val (mejor, msMejor) = r.mejorDia ?: return
    val barrido = cuenta(2600, 600)
    val luz = rememberInfiniteTransition(label = "cielo")
    val tiempo by luz.animateFloat(0f, 2f * PI.toFloat(), infiniteRepeatable(tween(4_000, easing = LinearEasing)), label = "brillo")
    val max = (r.porDia.values.maxOrNull() ?: 1L).coerceAtLeast(1L)
    val racha = remember(r) { rachaMasLarga(r.porDia.keys) }
    val medidor = rememberTextMeasurer()
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center) {
        Palabras("Tu cielo de ${r.anio}", titulo(36, Color.White), t, 0f)
        Text("Cada estrella, un día con música", style = cuerpo(16, Color.White.copy(alpha = 0.75f)), modifier = Modifier.aparecer(t, 2))
        Canvas(Modifier.padding(top = 16.dp).fillMaxWidth().height(230.dp).aparecer(t, 3)) {
            val izq = 18.dp.toPx()
            val celda = (size.width - izq) / 31f
            val fila = size.height / 12f
            fun donde(d: LocalDate) = Offset(izq + (d.dayOfMonth - 0.5f) * celda, (d.monthValue - 0.5f) * fila)
            for (m in 0 until 12) {
                val l = medidor.measure("EFMAMJJASOND"[m].toString(), TextStyle(color = Color.White.copy(alpha = 0.5f), fontSize = cuerpo(10).fontSize))
                drawText(l, topLeft = Offset(0f, (m + 0.5f) * fila - l.size.height / 2f))
            }
            // todos los días, apagados; los que tuvieron música, encendidos (de enero a diciembre, al barrer)
            var d = LocalDate.of(r.anio, 1, 1)
            while (d.year == r.anio) {
                val p = donde(d)
                val ms = r.porDia[d] ?: 0L
                val llega = ((barrido * 12.6f - (d.monthValue - 1)) * 1.5f).coerceIn(0f, 1f)
                if (ms <= 0L) drawCircle(Color.White.copy(alpha = 0.12f), 1.4.dp.toPx(), p)
                else {
                    val v = sqrt(ms.toFloat() / max)
                    val titila = if (OdiseaVista.fija) 1f else 0.75f + 0.25f * sin(tiempo * 2f + d.dayOfYear * 1.7f)
                    drawCircle(Color.White.copy(alpha = (0.4f + 0.6f * v) * llega * titila), (1.8f + 2.6f * v).dp.toPx() * llega, p)
                }
                d = d.plusDays(1)
            }
            // tu racha, unida con una línea dorada
            if (racha.size >= 2 && barrido > 0.95f) {
                val ruta = Path()
                racha.forEachIndexed { k, dia -> val p = donde(dia); if (k == 0) ruta.moveTo(p.x, p.y) else ruta.lineTo(p.x, p.y) }
                drawPath(ruta, ORO.copy(alpha = 0.7f * ((barrido - 0.95f) * 20f).coerceIn(0f, 1f)), style = Stroke(1.6.dp.toPx(), cap = StrokeCap.Round))
            }
            // tu mejor día: una estrella grande que late
            if (barrido > 0.9f) {
                val p = donde(mejor)
                val late = 1f + 0.18f * Ritmo.golpe + 0.08f * sin(tiempo * 3f)
                dibujarEstrella(p, 9.dp.toPx() * late * ((barrido - 0.9f) * 10f).coerceIn(0f, 1f), ORO)
            }
        }
        Text("Tu día con más música: ${fecha(mejor)}", style = titulo(22, ORO), modifier = Modifier.padding(top = 14.dp).aparecer(t, 6))
        Text("${horasYMinutos(msMejor)} sonando ese día.", style = cuerpo(16, Color.White.copy(alpha = 0.85f)), modifier = Modifier.aparecer(t, 7))
        if (r.racha >= 2) Row(Modifier.padding(top = 18.dp).aparecer(t, 8), verticalAlignment = Alignment.CenterVertically) {
            Icon(Ic.Llama, null, Modifier.size(34.dp), tint = ORO)
            Column(Modifier.padding(start = 10.dp)) {
                Text("${r.racha} días seguidos", style = titulo(26, Color.White))
                Text("tu racha más larga (la línea dorada)", style = cuerpo(14, Color.White.copy(alpha = 0.75f)))
            }
        }
        Text("Pusiste música ${r.dias} ${if (r.dias == 1) "día" else "días"} este año.", style = cuerpo(16, Color.White.copy(alpha = 0.8f)),
            modifier = Modifier.padding(top = 12.dp).aparecer(t, 9))
    }
}

private fun rachaMasLarga(dias: Collection<LocalDate>): List<LocalDate> {
    val orden = dias.sorted()
    var mejor = emptyList<LocalDate>()
    var actual = ArrayList<LocalDate>()
    for (d in orden) {
        if (actual.isNotEmpty() && actual.last().plusDays(1) != d) actual = ArrayList()
        actual.add(d)
        if (actual.size > mejor.size) mejor = actual.toList()
    }
    return mejor
}

private fun fondoHeroe(h: Odisea.Heroe) = when (h) {
    Odisea.Heroe.Ulises -> Color(0xFF0C3346)
    Odisea.Heroe.Penelope -> Color(0xFF451B36)
    Odisea.Heroe.Sirenas -> Color(0xFF0D1638)
    Odisea.Heroe.Aquiles -> Color(0xFF4A1A0C)
    Odisea.Heroe.Orfeo -> Color(0xFF2B2140)
}

private fun marHeroe(h: Odisea.Heroe) = when (h) {
    Odisea.Heroe.Ulises -> Color(0xFF16586F)
    Odisea.Heroe.Penelope -> Color(0xFF6E2C58)
    Odisea.Heroe.Sirenas -> Color(0xFF1C2C66)
    Odisea.Heroe.Aquiles -> Color(0xFF7A2E16)
    Odisea.Heroe.Orfeo -> Color(0xFF473770)
}

@Composable
private fun TuHeroe(r: Odisea.Resumen, h: Odisea.Heroe, t: Float) {
    val top = r.canciones.firstOrNull()
    val (nombre, lema) = when (h) {
        Odisea.Heroe.Ulises -> "Ulises" to "Siempre buscando algo nuevo: lo tuyo es explorar."
        Odisea.Heroe.Penelope -> "Penélope" to "Fiel a lo tuyo: cuando algo te gusta, no lo sueltas."
        Odisea.Heroe.Sirenas -> "una Sirena" to "Tu música suena cuando el mundo duerme."
        Odisea.Heroe.Aquiles -> "Aquiles" to "Incansable: días enteros y rachas que no se rompen."
        Odisea.Heroe.Orfeo -> "Orfeo" to "La música va contigo a todas partes, como su lira."
    }
    val razones = buildList {
        when (h) {
            Odisea.Heroe.Ulises -> { add("${miles(r.distintas.toLong())} canciones distintas"); add("${r.autores} artistas") }
            Odisea.Heroe.Penelope -> {
                top?.let { add("«${it.titulo}», ${veces(it.veces)}") }
                r.artistas.firstOrNull()?.let { a -> if (r.ms > 0) add("${a.ms * 100 / r.ms} % de ${a.nombre}") }
            }
            Odisea.Heroe.Sirenas -> { add("${(r.deNoche * 100).toInt()} % de noche"); if (r.horaFuerte >= 0) add("tu hora: ${"%02d:00".format(r.horaFuerte)}") }
            Odisea.Heroe.Aquiles -> { if (r.racha >= 2) add("${r.racha} días seguidos"); r.mejorDia?.let { add("${horasYMinutos(it.second)} en un día") } }
            Odisea.Heroe.Orfeo -> { add("${miles(r.minutos)} minutos"); add("${r.dias.coerceAtLeast(1)} días con música") }
        }
    }.take(3)
    val giro = rememberInfiniteTransition(label = "heroe")
    val angulo by giro.animateFloat(0f, 360f, infiniteRepeatable(tween(50_000, easing = LinearEasing)), label = "angulo")
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        Text("Tu héroe de la Odisea", style = cuerpo(18, ORO, FontWeight.SemiBold), modifier = Modifier.aparecer(t, 0))
        Box(Modifier.padding(top = 14.dp).size(220.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize().graphicsLayer { alpha = aparece(t, 1); rotationZ = if (OdiseaVista.fija) 0f else angulo }) {
                for (k in 0 until 24) {
                    val a = k * 2f * PI.toFloat() / 24
                    val r0 = size.minDimension * 0.33f
                    val r1 = size.minDimension * (if (k % 2 == 0) 0.5f else 0.44f)
                    drawLine(ORO.copy(alpha = 0.22f + 0.2f * Ritmo.golpe), Offset(center.x + cos(a) * r0, center.y + sin(a) * r0),
                        Offset(center.x + cos(a) * r1, center.y + sin(a) * r1), 2.dp.toPx(), StrokeCap.Round)
                }
            }
            Canvas(Modifier.size(150.dp).graphicsLayer { val e = rebote(aparece(t, 2)); scaleX = e.coerceAtLeast(0f); scaleY = scaleX }) {
                drawCircle(Color.White.copy(alpha = 0.08f), size.minDimension / 2f)
                dibujarEmblema(h, aparecef(t, 3f), ORO)
            }
        }
        Palabras("Eres $nombre", titulo(44, Color.White), t, 5f, Modifier.padding(top = 18.dp), centrado = true)
        Text(lema, style = cuerpo(18, Color.White.copy(alpha = 0.88f)), textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 8.dp).widthIn(max = 380.dp).aparecer(t, 7))
        Row(Modifier.padding(top = 20.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            razones.forEachIndexed { n, texto ->
                Text(texto, style = cuerpo(14, Color.White, FontWeight.SemiBold), maxLines = 1,
                    modifier = Modifier.graphicsLayer { val a = rebote(aparecef(t, 8.5f + n)); alpha = aparecef(t, 8.5f + n); scaleX = a.coerceAtLeast(0f); scaleY = scaleX }
                        .clip(CircleShape).background(Color.White.copy(alpha = 0.14f)).padding(horizontal = 14.dp, vertical = 8.dp))
            }
        }
    }
}

@Composable
private fun FueraDeApolus(r: Odisea.Resumen, t: Float) {
    val c = cuenta(1800, 500)
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center) {
        Palabras("Y fuera de Apolus", titulo(28, Color.White), t, 0f)
        Rueda(r.spotifyMs / 3_600_000, c, titulo(92, Color(0xFF1ED760)), Modifier.aparecer(t, 2))
        Palabras("horas más en Spotify", titulo(28, Color.White), t, 3f)
        Text(
            "Lo sabemos porque trajiste tus datos de Spotify. No se mezcla con lo de Apolus: aquí solo cuenta lo que suena aquí.",
            style = cuerpo(16, Color.White.copy(alpha = 0.8f)), modifier = Modifier.padding(top = 18.dp).aparecer(t, 6),
        )
    }
}

@Composable
private fun Final(r: Odisea.Resumen, t: Float) {
    val capa = rememberGraphicsLayer()
    val alcance = rememberCoroutineScope()
    val ctx = LocalContexto.current
    var guardando by remember { mutableStateOf(false) }
    fun guardar(compartir: Boolean) {
        if (guardando) return
        guardando = true
        alcance.launch {
            try {
                val img = capa.toImageBitmap()
                val png = withContext(Dispatchers.Default) { Imagenes.png(img) }
                val donde = withContext(Dispatchers.IO) { guardarImagen(ctx, png, "Mi Odisea ${r.anio}", compartir) }
                if (!compartir || Dispositivo.escritorio) Avisos.decir(if (donde != null) "Guardada: $donde" else "No se ha podido guardar")
                else if (donde == null) Avisos.decir("No se ha podido compartir")
            } catch (_: Exception) {
                Avisos.decir("No se ha podido guardar")
            } finally {
                guardando = false
            }
        }
    }
    Box(Modifier.fillMaxSize()) {
        Hojas(Modifier.fillMaxSize())
        BoxWithConstraints(Modifier.fillMaxSize()) {
            // la tarjeta cabe entera con los botones debajo
            val alto = (maxHeight - 80.dp).coerceAtMost(620.dp)
            val ancho = minOf(maxWidth, alto * 0.62f)
            Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    Modifier.size(ancho, ancho / 0.62f).graphicsLayer {
                        val e = rebote(aparece(t, 0))
                        scaleX = 0.85f + 0.15f * e; scaleY = scaleX; alpha = aparece(t, 0); rotationZ = (1f - e) * -3f
                    }.drawWithContent {
                        capa.record { this@drawWithContent.drawContent() }
                        drawLayer(capa)
                    }
                ) { TarjetaOdisea(r, Modifier.fillMaxSize(), t) }
                Row(Modifier.padding(top = 18.dp).aparecer(t, 9), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (Dispositivo.escritorio) {
                        BotonOdisea(if (guardando) "Guardando…" else "Guardar imagen", ORO, TINTA_OSCURA, Ic.Descargar) { guardar(false) }
                        BotonOdisea("Otra vez", Color.White.copy(alpha = 0.14f), Color.White, Ic.Repetir) { OdiseaVista.paso = 0 }
                    } else {
                        // en el móvil caben justos: compartir, guardar y, en redondo, otra vez
                        BotonOdisea("Compartir", ORO, TINTA_OSCURA, Ic.Compartir) { guardar(true) }
                        BotonOdisea(if (guardando) "…" else "Guardar", Color.White.copy(alpha = 0.14f), Color.White, Ic.Descargar) { guardar(false) }
                        BotonIcono(Ic.Repetir, "Otra vez", tam = 48.dp, iconoTam = 18.dp, fondo = Color.White.copy(alpha = 0.14f), color = Color.White) { OdiseaVista.paso = 0 }
                    }
                }
            }
        }
    }
}

/**
 * Tu tarjeta del año (la que se guarda como imagen): tu artista y tu canción, tus cinco de cada, tus minutos y tu hora
 * (o tu héroe). Al llegar se va montando pieza a pieza ([t]); al guardarla ya está entera.
 */
@Composable
private fun TarjetaOdisea(r: Odisea.Resumen, modifier: Modifier, t: Float = 1f) {
    BoxWithConstraints(modifier.clip(RoundedCornerShape(26.dp)).background(Color(0xFF15120A))) {
        val k = (maxWidth / 340.dp).coerceIn(0.7f, 1.4f)
        fun tam(n: Int) = (n * k).toInt().coerceAtLeast(9)
        val tenue = Color.White.copy(alpha = 0.7f)
        Mar(Modifier.fillMaxSize(), Color(0xFF3A2E12))
        Column(Modifier.fillMaxSize().border(1.5.dp, ORO.copy(alpha = 0.55f), RoundedCornerShape(26.dp)).padding(20.dp * k)) {
            Row(Modifier.aparecer(t, 1), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(44.dp * k), contentAlignment = Alignment.Center) {
                    Anillo(Modifier.fillMaxSize(), ORO, quieto = true)
                    Text("${r.anio % 100}", style = titulo(tam(12), ORO))
                }
                Column(Modifier.padding(start = 10.dp * k)) {
                    Text("Mi Odisea ${r.anio}", style = titulo(tam(22), Color.White))
                    Text("en Apolus", style = cuerpo(tam(12), ORO, FontWeight.SemiBold))
                }
            }
            r.artistas.firstOrNull()?.let { a ->
                Row(Modifier.padding(top = 16.dp * k).aparecer(t, 2), verticalAlignment = Alignment.CenterVertically) {
                    FotoOdisea(a, Modifier.size(62.dp * k))
                    Column(Modifier.padding(start = 12.dp * k)) {
                        Text("Mi artista", style = cuerpo(tam(12), ORO, FontWeight.SemiBold))
                        Text(a.nombre, style = titulo(tam(21), Color.White), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            r.canciones.firstOrNull()?.let { c ->
                Row(Modifier.padding(top = 10.dp * k).aparecer(t, 3), verticalAlignment = Alignment.CenterVertically) {
                    PortadaPista(pista(c), Modifier.size(62.dp * k), lado = 256, forma = esquinas(12))
                    Column(Modifier.padding(start = 12.dp * k)) {
                        Text("Mi canción", style = cuerpo(tam(12), ORO, FontWeight.SemiBold))
                        Text(c.titulo, style = titulo(tam(21), Color.White), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(c.artista, style = cuerpo(tam(12), tenue), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            Row(Modifier.padding(top = 18.dp * k).fillMaxWidth().aparecer(t, 4)) {
                Column(Modifier.weight(1f)) {
                    Text("Artistas", style = cuerpo(tam(12), ORO, FontWeight.SemiBold), modifier = Modifier.padding(bottom = 4.dp))
                    r.artistas.take(5).forEachIndexed { n, a ->
                        Text("${n + 1}  ${a.nombre}", style = cuerpo(tam(14), Color.White, FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(vertical = 1.dp))
                    }
                }
                Spacer(Modifier.width(10.dp * k))
                Column(Modifier.weight(1f)) {
                    Text("Canciones", style = cuerpo(tam(12), ORO, FontWeight.SemiBold), modifier = Modifier.padding(bottom = 4.dp))
                    r.canciones.take(5).forEachIndexed { n, c ->
                        Text("${n + 1}  ${c.titulo}", style = cuerpo(tam(14), Color.White, FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(vertical = 1.dp))
                    }
                }
            }
            Spacer(Modifier.weight(1f))
            Row(Modifier.fillMaxWidth().aparecer(t, 6)) {
                Column(Modifier.weight(1f)) {
                    Text("Minutos", style = cuerpo(tam(12), ORO, FontWeight.SemiBold))
                    Text(miles(r.minutos), style = titulo(tam(30), Color.White))
                }
                Column(Modifier.weight(1f)) {
                    Text("Mi héroe", style = cuerpo(tam(12), ORO, FontWeight.SemiBold))
                    Text(
                        when (r.heroe) {
                            Odisea.Heroe.Ulises -> "Ulises"; Odisea.Heroe.Penelope -> "Penélope"; Odisea.Heroe.Sirenas -> "Sirena"
                            Odisea.Heroe.Aquiles -> "Aquiles"; Odisea.Heroe.Orfeo -> "Orfeo"
                        },
                        style = titulo(tam(30), Color.White), maxLines = 1,
                    )
                }
            }
        }
    }
}

// ---------------------------------------------------------------- piezas

/** Un texto que sale palabra a palabra, cada una subiendo desde una raya (desde la pieza [desde] de la pantalla). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Palabras(texto: String, estilo: TextStyle, t: Float, desde: Float, modifier: Modifier = Modifier, centrado: Boolean = false) {
    val palabras = remember(texto) { texto.split(' ').filter { it.isNotEmpty() } }
    val hueco = (estilo.fontSize.value * 0.26f).dp
    FlowRow(
        modifier,
        horizontalArrangement = if (centrado) Arrangement.spacedBy(hueco, Alignment.CenterHorizontally) else Arrangement.spacedBy(hueco),
    ) {
        palabras.forEachIndexed { n, p ->
            Box(Modifier.clipToBounds()) {
                Text(p, style = estilo, modifier = Modifier.graphicsLayer {
                    val a = aparecef(t, desde + n * 0.55f)
                    translationY = (1f - a) * size.height * 0.9f
                    alpha = (a * 1.6f).coerceAtMost(1f)
                })
            }
        }
    }
}

/** Un número que llega rodando, como un cuentakilómetros (las cifras de la derecha dan más vueltas). */
@Composable
private fun Rueda(valor: Long, progreso: Float, estilo: TextStyle, modifier: Modifier = Modifier) {
    val texto = miles(valor)
    val cifras = texto.count { it.isDigit() }
    Row(modifier) {
        var desdeDerecha = cifras
        for (ch in texto) {
            if (!ch.isDigit()) {
                Text("$ch", style = estilo)
                continue
            }
            desdeDerecha--
            val d = ch - '0'
            val vueltas = (desdeDerecha.coerceAtMost(3) + 1)
            val rodado = progreso * (d + 10 * (vueltas - 1).coerceAtLeast(0) + if (progreso < 1f) 10 else 0)
            val total = if (progreso >= 1f) d.toFloat() else rodado
            val a = floor(total).toInt()
            val f = total - a
            Box(Modifier.clipToBounds()) {
                Text("${a % 10}", style = estilo, modifier = Modifier.graphicsLayer { translationY = -f * size.height * 0.7f; alpha = 1f - f })
                Text("${(a + 1) % 10}", style = estilo, modifier = Modifier.graphicsLayer { translationY = (1f - f) * size.height * 0.7f; alpha = f })
            }
        }
    }
}

/** Un texto que se va escribiendo letra a letra (ocupa ya su sitio: lo que falta, transparente). */
@Composable
private fun TextoEscrito(texto: String, progreso: Float, estilo: TextStyle, modifier: Modifier = Modifier) {
    val n = (texto.length * progreso).toInt().coerceIn(0, texto.length)
    Text(buildAnnotatedString {
        append(texto.substring(0, n))
        withStyle(SpanStyle(color = Color.Transparent)) { append(texto.substring(n)) }
    }, style = estilo, modifier = modifier)
}

/** Un botón redondo de la Odisea, con sus colores (los de cada pantalla). */
@Composable
private fun BotonOdisea(texto: String, fondo: Color, tinta: Color, icono: ImageVector? = null, alTocar: () -> Unit) {
    Row(
        Modifier.height(48.dp).pulsable(hundir = 0.95f, crecer = 1.03f, alTocar = alTocar).clip(CircleShape).background(fondo).padding(horizontal = 20.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (icono != null) Icon(icono, null, Modifier.size(18.dp), tint = tinta)
        Text(texto, style = cuerpo(16, tinta, FontWeight.SemiBold), maxLines = 1)
    }
}

/** La foto de un artista: la de internet si se encuentra; si no, la portada de lo que más pusiste suyo. */
@Composable
private fun FotoOdisea(a: Odisea.Artista, modifier: Modifier) {
    val ctx = LocalContexto.current
    val n = remember(a.nombre) { Biblioteca.normal(a.nombre) }
    LaunchedEffect(a.nombre) {
        FotosArtistas.iniciar(ctx)
        FotosArtistas.pedir(a.nombre, exacto = true)
    }
    val url = FotosArtistas.fotos[n]?.second
    if (url != null) PortadaUrl(url, modifier, lado = 320, forma = CircleShape, semilla = a.nombre.hashCode().toLong())
    else PortadaPista(pista(a.muestra), modifier, lado = 320, forma = CircleShape)
}

/**
 * Una corona de laurel dorada: dos ramas que suben desde abajo por los lados y se quedan abiertas arriba, con sus hojas
 * por pares. [progreso]: cuántas hojas han salido ya (de abajo arriba, de 0 a 1). [quieto]: sin el brillo que va y
 * viene (la tarjeta). Brilla un poco más con los golpes de la música.
 */
@Composable
internal fun Anillo(modifier: Modifier, color: Color, quieto: Boolean = false, progreso: Float = 1f) {
    val luz = rememberInfiniteTransition(label = "laurel")
    val brillo by luz.animateFloat(0.78f, 1f, infiniteRepeatable(tween(2_400), RepeatMode.Reverse), label = "brillo")
    Canvas(modifier) {
        val r = size.minDimension / 2f
        val radio = r * 0.82f
        val b = if (quieto || OdiseaVista.fija) 1f else (brillo + 0.25f * Ritmo.golpe).coerceAtMost(1f)
        val pares = 9
        for (lado in listOf(-1f, 1f)) {
            // la rama: de abajo (90°) hasta arriba a cada lado (dejando abierto arriba)
            val desde = 90f
            val hasta = if (lado < 0) 90f + 150f else 90f - 150f
            drawArc(
                color.copy(alpha = 0.55f * b * progreso.coerceIn(0f, 1f)), if (lado < 0) desde else hasta, 150f, false,
                topLeft = Offset(center.x - radio, center.y - radio), size = Size(radio * 2f, radio * 2f),
                style = Stroke(r * 0.03f, cap = StrokeCap.Round),
            )
            for (k in 0 until pares) {
                val f = (k + 0.6f) / pares
                val sale = ((progreso * (pares + 2) - k) / 2f).coerceIn(0f, 1f)
                if (sale <= 0f) continue
                val gradosRama = desde + (hasta - desde) * f
                val ang = Math.toRadians(gradosRama.toDouble()).toFloat()
                val base = Offset(center.x + cos(ang) * radio, center.y + sin(ang) * radio)
                // hacia dónde sube la rama en ese punto (la tangente), y las hojas, una hacia fuera y otra hacia dentro
                val tang = ang + (if (lado < 0) 1f else -1f) * (PI.toFloat() / 2f)
                val largo = r * (0.2f - 0.07f * f) * sale
                for (haciaFuera in listOf(true, false)) {
                    val abre = if (haciaFuera) -0.62f else 0.62f
                    val dir = tang + abre * (if (lado < 0) -1f else 1f)
                    val fx = base.x + cos(dir) * largo
                    val fy = base.y + sin(dir) * largo
                    val nx = -sin(dir) * largo * 0.36f
                    val ny = cos(dir) * largo * 0.36f
                    val hoja = Path().apply {
                        moveTo(base.x, base.y)
                        quadraticTo((base.x + fx) / 2f + nx, (base.y + fy) / 2f + ny, fx, fy)
                        quadraticTo((base.x + fx) / 2f - nx, (base.y + fy) / 2f - ny, base.x, base.y)
                        close()
                    }
                    drawPath(hoja, color.copy(alpha = (if (haciaFuera) 1f else 0.72f) * b * sale))
                }
            }
        }
    }
}

/**
 * El mar de abajo: tres olas de [color] que se mueven despacio, cada una a su ritmo (más altas con los graves de la
 * música). Si hay [barco] (de 0 a 1: por dónde va tu viaje), navega sobre la ola de atrás.
 */
@Composable
private fun Mar(modifier: Modifier, color: Color, barco: (() -> Float)? = null, tintaBarco: Color = Color.White) {
    val ola = rememberInfiniteTransition(label = "mar")
    val fase by ola.animateFloat(0f, 2f * PI.toFloat(), infiniteRepeatable(tween(9_000, easing = LinearEasing)), label = "fase")
    Canvas(modifier) {
        val f = if (OdiseaVista.fija) 1.2f else fase
        val w = size.width
        val h = size.height
        val sube = 1f + 1.4f * Ritmo.graves + 0.6f * Ritmo.golpe
        fun altura(n: Int, x: Float): Float {
            val (alto, _, vel) = CAPAS_MAR[n]
            val amp = h * (0.018f + n * 0.006f) * sube
            return h * alto + sin(x / w * 2f * PI.toFloat() * (1.5f + n * 0.5f) + f * vel) * amp
        }
        for (n in CAPAS_MAR.indices) {
            val p = Path().apply {
                moveTo(0f, h)
                lineTo(0f, altura(n, 0f))
                var x = 0f
                while (x <= w + 8f) {
                    lineTo(x, altura(n, x))
                    x += 8f
                }
                lineTo(w, h)
                close()
            }
            if (n == CAPAS_MAR.lastIndex && barco != null) {
                // el barco, sobre la ola de delante (abajo del todo, sin tapar nada), y la ola le tapa la quilla
                val x = w * (0.08f + 0.84f * barco())
                val y = altura(n, x)
                val pendiente = (altura(n, x + 6f) - altura(n, x - 6f)) / 12f
                dibujarBarco(Offset(x, y + 4.dp.toPx()), 30.dp.toPx(), tintaBarco, 1f, atan2(pendiente, 1f))
            }
            drawPath(p, color.copy(alpha = CAPAS_MAR[n].second))
        }
    }
}

private val CAPAS_MAR = listOf(Triple(0.80f, 0.35f, 1f), Triple(0.86f, 0.55f, -1.4f), Triple(0.92f, 0.85f, 0.8f))

/** Un barco griego pequeño (casco, mástil, vela con raya y banderín): [donde] es el centro de la quilla. */
private fun DrawScope.dibujarBarco(donde: Offset, ancho: Float, color: Color, mira: Float, inclina: Float) {
    translate(donde.x, donde.y) {
        rotate(Math.toDegrees(inclina.toDouble()).toFloat(), pivot = Offset.Zero) {
            val w = ancho
            val casco = Path().apply {
                moveTo(-w * 0.5f * mira, -w * 0.12f)
                quadraticTo(-w * 0.36f * mira, w * 0.1f, 0f, w * 0.1f)
                quadraticTo(w * 0.36f * mira, w * 0.1f, w * 0.56f * mira, -w * 0.2f)
                lineTo(w * 0.4f * mira, -w * 0.12f)
                close()
            }
            drawPath(casco, color)
            drawLine(color, Offset(0f, -w * 0.12f), Offset(0f, -w * 0.78f), w * 0.04f)
            val vela = Path().apply {
                moveTo(-w * 0.3f, -w * 0.72f)
                quadraticTo(0f, -w * 0.62f + w * 0.06f * mira, w * 0.3f, -w * 0.72f)
                lineTo(w * 0.3f, -w * 0.24f)
                quadraticTo(0f, -w * 0.16f, -w * 0.3f, -w * 0.24f)
                close()
            }
            drawPath(vela, color.copy(alpha = 0.92f))
            drawLine(ORO, Offset(-w * 0.3f, -w * 0.48f), Offset(w * 0.3f, -w * 0.48f), w * 0.07f)
            val banderin = Path().apply {
                moveTo(0f, -w * 0.78f)
                lineTo(-w * 0.18f * mira, -w * 0.84f)
                lineTo(0f, -w * 0.9f)
                close()
            }
            drawPath(banderin, ORO)
        }
    }
}

/** Una estrella de cuatro puntas (tu mejor día en el cielo). */
private fun DrawScope.dibujarEstrella(c: Offset, r: Float, color: Color) {
    if (r <= 0f) return
    drawCircle(color.copy(alpha = 0.25f), r * 1.4f, c)
    val p = Path().apply {
        moveTo(c.x, c.y - r)
        quadraticTo(c.x, c.y, c.x + r, c.y)
        quadraticTo(c.x, c.y, c.x, c.y + r)
        quadraticTo(c.x, c.y, c.x - r, c.y)
        quadraticTo(c.x, c.y, c.x, c.y - r)
        close()
    }
    drawPath(p, color)
}

/** El dibujo de cada héroe, que se va trazando ([p], de 0 a 1). */
private fun DrawScope.dibujarEmblema(h: Odisea.Heroe, p: Float, color: Color) {
    val r = size.minDimension / 2f
    val c = center
    val grueso = r * 0.06f
    val trazo = Stroke(grueso, cap = StrokeCap.Round)
    val a = p.coerceIn(0f, 1f)
    when (h) {
        Odisea.Heroe.Ulises -> {
            // el barco, entero, sobre unas olas
            dibujarBarco(Offset(c.x, c.y + r * 0.22f), r * 1.15f * a, color, 1f, 0f)
            for (k in 0..1) {
                val y = c.y + r * (0.42f + k * 0.16f)
                val ola = Path().apply {
                    moveTo(c.x - r * 0.6f, y)
                    for (s in 1..4) quadraticTo(c.x - r * 0.6f + (s - 0.5f) * r * 0.3f, y - r * 0.08f, c.x - r * 0.6f + s * r * 0.3f, y)
                }
                drawPath(ola, color.copy(alpha = a * (0.8f - k * 0.3f)), style = trazo)
            }
        }
        Odisea.Heroe.Penelope -> {
            // el telar: el marco y los hilos, que se van tejiendo
            drawRoundRect(color.copy(alpha = a), Offset(c.x - r * 0.55f, c.y - r * 0.6f), Size(r * 1.1f, r * 1.2f),
                androidx.compose.ui.geometry.CornerRadius(r * 0.08f), style = trazo)
            val hilos = 7
            for (k in 0 until hilos) {
                val x = c.x - r * 0.42f + k * r * 0.84f / (hilos - 1)
                drawLine(color.copy(alpha = 0.6f * a), Offset(x, c.y - r * 0.5f), Offset(x, c.y - r * 0.5f + r * 1.0f * a), grueso * 0.5f)
            }
            val tejido = (a * 5).toInt()
            for (k in 0 until tejido) {
                val y = c.y + r * 0.42f - k * r * 0.16f
                drawLine(color, Offset(c.x - r * 0.46f, y), Offset(c.x + r * 0.46f, y), grueso * 0.9f, StrokeCap.Round)
            }
        }
        Odisea.Heroe.Sirenas -> {
            // la luna y el mar de noche
            drawCircle(color.copy(alpha = a), r * 0.34f, Offset(c.x + r * 0.18f, c.y - r * 0.22f))
            drawCircle(Color(0xFF0D1638), r * 0.3f, Offset(c.x + r * 0.32f, c.y - r * 0.3f))
            for (k in 0..2) {
                val y = c.y + r * (0.2f + k * 0.18f)
                val ola = Path().apply {
                    moveTo(c.x - r * 0.65f, y)
                    for (s in 1..5) quadraticTo(c.x - r * 0.65f + (s - 0.5f) * r * 0.26f, y + (if (s % 2 == 0) -1 else 1) * r * 0.08f, c.x - r * 0.65f + s * r * 0.26f, y)
                }
                drawPath(ola, color.copy(alpha = a * (1f - k * 0.25f)), style = trazo)
            }
        }
        Odisea.Heroe.Aquiles -> {
            // el escudo: anillos y una estrella en medio
            for (k in 0..2) {
                val sale = ((a * 3f) - k).coerceIn(0f, 1f)
                drawCircle(color.copy(alpha = sale), r * (0.7f - k * 0.2f), c, style = trazo)
            }
            dibujarEstrella(c, r * 0.22f * a, color)
        }
        Odisea.Heroe.Orfeo -> {
            // la lira: dos brazos curvos, el travesaño y las cuerdas
            val izq = Path().apply {
                moveTo(c.x - r * 0.18f, c.y + r * 0.5f)
                cubicTo(c.x - r * 0.7f, c.y + r * 0.3f, c.x - r * 0.62f, c.y - r * 0.3f, c.x - r * 0.38f, c.y - r * 0.62f)
            }
            val der = Path().apply {
                moveTo(c.x + r * 0.18f, c.y + r * 0.5f)
                cubicTo(c.x + r * 0.7f, c.y + r * 0.3f, c.x + r * 0.62f, c.y - r * 0.3f, c.x + r * 0.38f, c.y - r * 0.62f)
            }
            drawPath(izq, color.copy(alpha = a), style = trazo)
            drawPath(der, color.copy(alpha = a), style = trazo)
            drawLine(color.copy(alpha = a), Offset(c.x - r * 0.46f, c.y - r * 0.42f), Offset(c.x + r * 0.46f, c.y - r * 0.42f), grueso, StrokeCap.Round)
            drawLine(color.copy(alpha = a), Offset(c.x - r * 0.22f, c.y + r * 0.5f), Offset(c.x + r * 0.22f, c.y + r * 0.5f), grueso, StrokeCap.Round)
            for (k in 0 until 5) {
                val x = c.x - r * 0.16f + k * r * 0.08f
                val baja = (a * 5f - k).coerceIn(0f, 1f)
                drawLine(color.copy(alpha = 0.8f), Offset(x, c.y - r * 0.42f), Offset(x, c.y - r * 0.42f + r * 0.92f * baja), grueso * 0.4f)
            }
        }
    }
}

/** Estrellas que titilan (y destellan con los golpes de la música). */
@Composable
private fun Estrellas(modifier: Modifier, color: Color) {
    val luz = rememberInfiniteTransition(label = "estrellas")
    val tiempo by luz.animateFloat(0f, 2f * PI.toFloat(), infiniteRepeatable(tween(6_000, easing = LinearEasing)), label = "t")
    val puntos = remember { val a = java.util.Random(7); List(70) { Triple(a.nextFloat(), a.nextFloat() * 0.72f, a.nextFloat()) } }
    Canvas(modifier) {
        val tt = if (OdiseaVista.fija) 1f else tiempo
        for ((x, y, s) in puntos) {
            val tit = 0.45f + 0.55f * (0.5f + 0.5f * sin(tt * (1f + s * 2f) + s * 40f))
            drawCircle(color.copy(alpha = (0.25f + 0.5f * s) * tit + 0.2f * Ritmo.golpe * s), (0.6f + 1.4f * s).dp.toPx(), Offset(x * size.width, y * size.height))
        }
    }
}

/** Chispas doradas que suben despacio (más con la música). */
@Composable
private fun Chispas(modifier: Modifier, color: Color) {
    val luz = rememberInfiniteTransition(label = "chispas")
    val tiempo by luz.animateFloat(0f, 1f, infiniteRepeatable(tween(14_000, easing = LinearEasing)), label = "t")
    val chispas = remember { val a = java.util.Random(3); List(34) { floatArrayOf(a.nextFloat(), a.nextFloat(), 0.4f + a.nextFloat(), a.nextFloat()) } }
    Canvas(modifier) {
        val tt = if (OdiseaVista.fija) 0.3f else tiempo
        for (c in chispas) {
            val (x0, fase, vel, tam) = c.toList()
            val y = 1f - ((tt * vel + fase) % 1f)
            val x = x0 + sin((y * 6f + fase * 10f)) * 0.03f
            val alfa = (sin(y * PI.toFloat())) * (0.25f + 0.35f * tam) + 0.25f * Ritmo.pulso * tam
            drawCircle(color.copy(alpha = alfa.coerceIn(0f, 1f)), (1f + 2f * tam).dp.toPx(), Offset(x * size.width, y * size.height))
        }
    }
}

/** Hojas de laurel que caen despacio, girando (detrás de tu tarjeta del final). */
@Composable
private fun Hojas(modifier: Modifier) {
    val luz = rememberInfiniteTransition(label = "hojas")
    val tiempo by luz.animateFloat(0f, 1f, infiniteRepeatable(tween(12_000, easing = LinearEasing)), label = "t")
    val hojas = remember { val a = java.util.Random(11); List(18) { floatArrayOf(a.nextFloat(), a.nextFloat(), 0.5f + a.nextFloat(), a.nextFloat() * 360f) } }
    Canvas(modifier) {
        val tt = if (OdiseaVista.fija) 0.4f else tiempo
        for (h in hojas) {
            val (x0, fase, vel, giro) = h.toList()
            val y = ((tt * vel + fase) % 1f) * (size.height + 40f) - 20f
            val x = x0 * size.width + sin(y / size.height * 8f + fase * 6f) * 18.dp.toPx()
            val largo = 12.dp.toPx()
            rotate(giro + y * 0.4f, pivot = Offset(x, y)) {
                val p = Path().apply {
                    moveTo(x - largo / 2f, y)
                    quadraticTo(x, y - largo * 0.35f, x + largo / 2f, y)
                    quadraticTo(x, y + largo * 0.35f, x - largo / 2f, y)
                    close()
                }
                drawPath(p, ORO.copy(alpha = 0.55f))
            }
        }
    }
}

/** Un disco de vinilo negro con sus surcos (detrás de la portada de tu canción del año). */
@Composable
private fun DiscoNegro(modifier: Modifier) {
    Canvas(modifier) {
        val r = size.minDimension / 2f
        drawCircle(Color(0xFF101010), r)
        for (k in 1..9) drawCircle(Color.White.copy(alpha = 0.05f), r * (0.45f + k * 0.055f), style = Stroke(1.dp.toPx()))
        // un reflejo, para que se vea girar
        drawArc(Color.White.copy(alpha = 0.08f), -60f, 40f, true, topLeft = Offset.Zero, size = size)
        drawCircle(Color(0xFFB0372F), r * 0.3f)
        drawCircle(Color(0xFF101010), r * 0.04f)
    }
}

/**
 * Las 24 horas en círculo: una aguja que da la vuelta y, al pasar, sale la barra de esa hora (larga según lo que sonó);
 * [fuerte], en oro entero y latiendo con la música.
 */
@Composable
private fun RelojHoras(porHora: LongArray, fuerte: Int, barre: Float, modifier: Modifier) {
    val max = (porHora.maxOrNull() ?: 0L).coerceAtLeast(1L)
    Canvas(modifier) {
        val r = size.minDimension / 2f
        val r0 = r * 0.5f
        val largo = r * 0.46f
        val grueso = (2f * PI.toFloat() * r0 / 24f) * 0.55f
        for (h in 0 until 24) {
            val sale = ((barre * 24f - h) / 2f).coerceIn(0f, 1f)
            if (sale <= 0f) continue
            val ang = (h / 24f) * 2f * PI.toFloat() - PI.toFloat() / 2f
            val v = porHora[h] / max.toFloat()
            val late = if (h == fuerte && barre >= 1f) 1f + 0.12f * Ritmo.golpe else 1f
            val l = (0.06f + 0.94f * v) * largo * rebote(sale) * late
            val a = Offset(center.x + cos(ang) * r0, center.y + sin(ang) * r0)
            val b = Offset(center.x + cos(ang) * (r0 + l), center.y + sin(ang) * (r0 + l))
            drawLine(if (h == fuerte) ORO else ORO.copy(alpha = 0.25f + 0.4f * v), a, b, grueso, StrokeCap.Round)
        }
        if (barre < 1f) {
            val ang = barre * 2f * PI.toFloat() - PI.toFloat() / 2f
            drawLine(Color.White.copy(alpha = 0.8f), center, Offset(center.x + cos(ang) * (r0 + largo), center.y + sin(ang) * (r0 + largo)),
                2.dp.toPx(), StrokeCap.Round)
        }
    }
}

// ---------------------------------------------------------------- textos y ayudas

private fun pista(c: Odisea.Tema) = Pista(c.titulo, c.artista, c.red, c.portada, c.duracion)

private fun miles(n: Long): String = "%,d".format(java.util.Locale.forLanguageTag("es-ES"), n)

private fun horasYMinutos(ms: Long): String {
    val min = ms / 60_000
    val h = min / 60
    val m = min % 60
    return when {
        h == 0L -> "$min min"
        m == 0L -> "$h h"
        else -> "$h h $m min"
    }
}

/** Para las barras de la carrera: «3 h», «45 min». */
private fun horasCortas(ms: Long): String {
    val min = ms / 60_000
    return if (min >= 60) "${min / 60} h" else "$min min"
}

private fun veces(n: Int) = if (n == 1) "1 vez" else "${miles(n.toLong())} veces"

private fun escuchas(n: Int) = if (n == 1) "1 escucha" else "${miles(n.toLong())} escuchas"

private val MESES_ODISEA = listOf("enero", "febrero", "marzo", "abril", "mayo", "junio", "julio", "agosto", "septiembre", "octubre", "noviembre", "diciembre")

private fun fecha(d: LocalDate) = "${d.dayOfMonth} de ${MESES_ODISEA[d.monthValue - 1]}"

/** Guarda tus 50 canciones del año como una lista en tu Biblioteca («Tu Odisea 2026»). */
private suspend fun guardarLista(ctx: Contexto, r: Odisea.Resumen): Boolean {
    val canciones = r.canciones.mapNotNull { Amigos.cancionDe(pista(it)) }.distinctBy { it.id }
    if (canciones.isEmpty()) return false
    val ahora = System.currentTimeMillis()
    Mezclas.anadir(
        ctx, Mezclas.Mezcla("odisea:${r.anio}#$ahora", "spotify", "Tu Odisea", "Tu Odisea ${r.anio}", Mezclas.detalle(canciones), canciones,
            ahora, guardada = true, de = "odisea:${r.anio}", clase = "lista"),
    )
    return true
}

/** «Tu Odisea»: en Inicio y en «Tú» mientras está abierta (del 1 de diciembre al 6 de enero). */
@Composable
fun TarjetaAbrirOdisea(modifier: Modifier = Modifier) {
    if (!Odisea.abierta()) return
    val anio = remember { Odisea.anio() }
    Row(
        modifier.fillMaxWidth().pulsable(hundir = 0.98f) { OdiseaVista.abrir() }.clip(RoundedCornerShape(26.dp)).background(Color(0xFF15120A))
            .border(1.dp, ORO.copy(alpha = 0.45f), RoundedCornerShape(26.dp)).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(56.dp), contentAlignment = Alignment.Center) {
            Anillo(Modifier.fillMaxSize(), ORO)
            Text("${anio % 100}", style = titulo(16, ORO))
        }
        Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
            Text("Tu Odisea $anio", style = cuerpo(17, Color.White, FontWeight.Bold), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("Ya está aquí: tu año en música", style = cuerpo(13, Color.White.copy(alpha = 0.7f)), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Box(Modifier.size(40.dp).clip(CircleShape).background(ORO), contentAlignment = Alignment.Center) {
            Icon(Ic.PlayR, "Ver tu Odisea", Modifier.size(16.dp), tint = TINTA_OSCURA)
        }
    }
}

/** En Ajustes › Acerca de: abrir tu Odisea (en su época) o cuándo se abre. */
@Composable
fun FilaOdisea() {
    val abierta = Odisea.abierta()
    val anio = remember { Odisea.anio() }
    Tarjeta {
        FilaIr(Ic.Estrella, A.Naranja, "Tu Odisea $anio",
            if (abierta) "Tu año en música, solo para ti" else "Tu año en música: se abre del 1 de diciembre al 6 de enero",
            flecha = abierta) {
            if (abierta) OdiseaVista.abrir() else Avisos.decir("Tu Odisea se abre el 1 de diciembre")
        }
    }
}
