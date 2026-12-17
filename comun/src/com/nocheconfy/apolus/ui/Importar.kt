// «Traer una lista» (0.20, de un boceto a mano; 0.22: de cualquier app): traer una lista o un álbum por su enlace
// (Spotify, YouTube Music, YouTube) o desde capturas (Amazon Music y las demás) y verlo entrar.
//  · En el centro, la carátula de la lista en un círculo, con anillos alrededor que respiran y ondas que salen
//    mientras trabaja (y una más cada vez que entra una canción).
//  · Cada canción que se encuentra aparece fuera, en su esquina (la 1.ª abajo a la izquierda, la 2.ª arriba a la
//    izquierda, la 3.ª arriba a la derecha, la 4.ª abajo a la derecha, y vuelta a empezar un poco girada), y la lista
//    se la traga: entra en espiral, encoge y se mete detrás del círculo, que da un trago.
//  · Abajo, una barra de cristal con el enlace («Pegar») y «TRAER». Al acabar: «Abrir la lista» o «Traer otra». Encima,
//    las otras formas: «Desde capturas» y «Tu Spotify» (tu historial).
// Se llega desde Biblioteca (el botón «Traer» y la fila de Listas), Buscar (pegando el enlace), Compartir en el móvil,
// «Tú» y la barra de la izquierda en el PC.
// Si llegan muchas de golpe (las que ya tienes salen al momento) no se hace una cola eterna: vuelan unas pocas a la
// vez, más deprisa, y las que sobran entran sin vuelo (cuentan igual).
package com.nocheconfy.apolus.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nocheconfy.apolus.datos.Biblioteca
import com.nocheconfy.apolus.datos.Cancion
import com.nocheconfy.apolus.datos.Spotify
import com.nocheconfy.apolus.datos.Traer
import com.nocheconfy.apolus.plataforma.LocalContexto
import com.nocheconfy.apolus.plataforma.menosMovimiento
import com.nocheconfy.apolus.plataforma.textoCopiado
import com.nocheconfy.apolus.red.Red
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Un enlace que llega de fuera (compartido desde Spotify, YouTube Music… en el móvil, o pegado en Buscar): «Traer una
 * lista» se abre y lo trae solo.
 */
object EnlaceEntrante {
    var enlace by mutableStateOf<String?>(null)
}

/** Una portada en vuelo hacia la lista: la [n]-ésima en salir, desde [angulo] (grados; 0 = derecha, 90 = abajo). */
private class Vuelo(val cancion: Cancion, val angulo: Float, val nace: Long, val n: Int)

/** Lo que pasa en el escenario: lo que vuela, cuántas han salido y entrado, los tragos y las ondas. */
private class Tablado {
    val enVuelo = mutableStateListOf<Vuelo>()
    /** cuántas de las halladas ya han salido (o han entrado sin vuelo) */
    var lanzadas = 0
    /** cuántas han entrado ya en la lista (lo que dice la cuenta) */
    var dentro by mutableIntStateOf(0)
    /** sube con cada trago del círculo */
    var tragos by mutableIntStateOf(0)
    /** el reloj de los fotogramas (ns): lo leen el dibujo y las capas, no la composición */
    var reloj by mutableLongStateOf(0L)
    var ultimaSalida = 0L
    var ultimaOnda = 0L
    /** cuándo nació cada onda (ns) y si es de un trago (más viva) */
    val ondas = ArrayList<Pair<Long, Boolean>>()
}

// los tiempos de cada vuelo (ms): aparece, se queda un momento y se la traga la lista
private const val APARECE = 360f
private const val QUIETA = 240f
private const val ENTRA = 980f
private const val VUELO = APARECE + QUIETA + ENTRA

/** Las esquinas del dibujo, por orden: abajo a la izquierda, arriba a la izquierda, arriba a la derecha, abajo a la derecha. */
private val ESQUINAS = floatArrayOf(135f, 225f, 315f, 45f)

/** Cómo se la traga: despacio al principio y cada vez más deprisa (como si la absorbiera). */
private val Absorbe = CubicBezierEasing(0.55f, 0f, 0.9f, 0.4f)

@Composable
fun ImportarPantalla(nav: Navegacion) {
    val ctx = LocalContexto.current
    val imp by Spotify.importacion.collectAsState()
    var enlace by rememberSaveable { mutableStateOf("") }
    val foco = LocalFocusManager.current
    val i = imp

    fun empezar(e: String) {
        val t = e.trim()
        if (t.isBlank() || Spotify.importacion.value?.enMarcha == true) return
        foco.clearFocus(force = true)
        // de una app que no deja leer sus listas con el enlace: a «Desde capturas», que explica cómo
        val s = Traer.servicio(t)
        if (s != null && !s.porEnlace) {
            CapturasEstado.servicio = s
            enlace = ""
            nav.abrir(Pagina.Capturas)
            return
        }
        // si ya no estás aquí cuando acabe, que se sepa igual (se trae el enlace solo, sin el texto que lo acompaña)
        Spotify.traerEnlace(ctx, Traer.enlace(t) ?: t) { _, dicho -> if (nav.pila.lastOrNull() != Pagina.Importar) Avisos.decir(dicho) }
        enlace = ""
    }
    // una lista compartida desde otra app: se trae sola (si ya se está trayendo otra, se queda en el campo)
    LaunchedEffect(EnlaceEntrante.enlace) {
        val e = EnlaceEntrante.enlace ?: return@LaunchedEffect
        EnlaceEntrante.enlace = null
        if (Spotify.importacion.value?.enMarcha == true) enlace = e else empezar(e)
    }
    // si falla, el enlace vuelve al campo para reintentarlo
    LaunchedEffect(i?.desde, i?.fase) {
        if (i?.fase == Spotify.Importacion.Fase.Fallo && enlace.isBlank() && !i.deCapturas) enlace = i.enlace
    }

    // lo de esta importación (si se vuelve a la página a medias, lo ya encontrado cuenta como dentro, sin vuelo)
    val esc = remember(i?.desde) {
        Tablado().apply {
            val ya = Spotify.importacion.value?.halladas?.size ?: 0
            lanzadas = ya
            dentro = ya
        }
    }
    val menos = menosMovimiento()
    LaunchedEffect(esc) { animar(esc, menos) }

    val acabada = i?.fase == Spotify.Importacion.Fase.Hecha && esc.enVuelo.isEmpty() && esc.dentro >= i.halladas.size
    // buscadas todas, pero aún entran las últimas: para la barra, sigue importando
    val ocupada = i?.enMarcha == true || (i?.fase == Spotify.Importacion.Fase.Hecha && !acabada)
    val tinteImagen by rememberTinteImagen(i?.portada?.let { "url:$it" })
    val tinte = if (i?.portada != null) luzDe(tinteImagen) else A.Acento

    Box(Modifier.fillMaxSize()) {
        // la página se tiñe del color de la lista (arriba)
        Box(Modifier.fillMaxWidth().height(520.dp).background(veloTinte(if (i?.portada != null) tinteImagen else Color(0xFF2A2A30))))
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.statusBarsPadding().padding(start = 18.dp, end = 18.dp, top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                BotonAtras(nav)
                Column(Modifier.padding(start = 14.dp)) {
                    Text(i?.servicio?.kicker ?: "Spotify, YouTube Music y más", style = cuerpo(13, A.Rotulo, FontWeight.Medium))
                    Text("Traer una lista", style = titulo(26))
                }
            }
            // el escenario: la lista en el centro y las canciones entrando
            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().widthIn(max = 620.dp).align(Alignment.CenterHorizontally), contentAlignment = Alignment.Center) {
                val lado = minOf(maxWidth, maxHeight)
                val rCentro = (lado * 0.2f).coerceIn(62.dp, 128.dp)
                val tapa = (lado * 0.16f).coerceIn(50.dp, 86.dp)
                val rOrbita = minOf(maxWidth / 2 - tapa * 0.62f, maxHeight / 2 - tapa * 0.62f, rCentro * 2.35f)
                Ondas(esc, i, rCentro, tinte, Modifier.fillMaxSize())
                if (i == null) MuestraTuya(esc, rOrbita, tapa)
                for (v in esc.enVuelo) key(v.n) { PortadaEnVuelo(v, esc, rOrbita, tapa, menos) }
                Centro(i, esc, rCentro, acabada)
                Progreso(i, esc, rCentro, tinte, Modifier.fillMaxSize())
                Cuenta(i, esc, acabada, Modifier.offset(y = rCentro + 6.dp))
            }
            Rotulos(i, acabada, enlace)
            OtrasFormas(nav, i, acabada, Modifier.align(Alignment.CenterHorizontally))
            Barra(
                nav, i, acabada, ocupada, enlace, { enlace = it }, ::empezar,
                Modifier.align(Alignment.CenterHorizontally),
            )
        }
    }
}

/** El bucle de los fotogramas: saca las portadas en su turno, se traga las que llegan y suelta las ondas. */
private suspend fun animar(esc: Tablado, menos: Boolean) {
    while (true) {
        withFrameNanos { t ->
            esc.reloj = t
            val imp = Spotify.importacion.value
            val halladas = imp?.halladas.orEmpty()
            // las que ya han entrado: un trago y una onda
            val dentro = esc.enVuelo.count { (t - it.nace) / 1_000_000f >= VUELO }
            if (dentro > 0) {
                esc.enVuelo.removeAll { (t - it.nace) / 1_000_000f >= VUELO }
                esc.dentro += dentro
                esc.tragos++
                esc.ondas += t to true
            }
            // las que esperan: si son muchas, las más viejas entran sin vuelo; las demás salen en su turno, más
            // deprisa cuantas más esperan
            // (ya buscadas todas, las que quedan entran antes: no se hace esperar al final)
            val acabando = imp?.fase == Spotify.Importacion.Fase.Hecha
            val cola = if (acabando) 8 else 18
            var esperan = halladas.size - esc.lanzadas
            if (esperan > cola) {
                val sin = esperan - cola
                esc.lanzadas += sin
                esc.dentro += sin
                esperan = cola
            }
            if (esperan > 0 && esc.enVuelo.size < (if (acabando) 10 else 7)) {
                val cada = if (acabando) 110f else (820f / (1f + esperan / 2.2f)).coerceIn(130f, 440f)
                if ((t - esc.ultimaSalida) / 1_000_000f >= cada) {
                    val n = esc.lanzadas
                    // la primera vuelta, en las esquinas del dibujo; luego giran un poco (que no salgan siempre del mismo sitio)
                    val giro = if (n < 4) 0f else (((n / 4) * 23) % 50 - 25).toFloat()
                    val pizca = if (n < 4) 0f else ((n * 7919) % 17 - 8).toFloat()
                    esc.enVuelo += Vuelo(halladas[n], ESQUINAS[n % 4] + giro + pizca, t, n)
                    esc.lanzadas++
                    esc.ultimaSalida = t
                }
            }
            // las ondas de fondo: cada poco mientras trabaja; despacio mientras espera un enlace
            val trabajando = imp?.enMarcha == true
            val cadaOnda = when {
                menos -> Long.MAX_VALUE
                trabajando -> 1_500_000_000L
                imp == null -> 3_400_000_000L
                else -> Long.MAX_VALUE
            }
            if (t - esc.ultimaOnda >= cadaOnda) {
                esc.ondas += t to false
                esc.ultimaOnda = t
            }
            esc.ondas.removeAll { t - it.first > 2_600_000_000L }
        }
    }
}

/** Los anillos que respiran, las ondas que salen y el halo de su color detrás del círculo. */
@Composable
private fun Ondas(esc: Tablado, imp: Spotify.Importacion?, rCentro: Dp, tinte: Color, modifier: Modifier) {
    val trabajando = imp?.enMarcha == true
    Canvas(modifier) {
        val t = esc.reloj
        val c = center
        val rc = rCentro.toPx()
        val s = t / 1_000_000_000f
        // el halo
        drawCircle(Brush.radialGradient(listOf(tinte.copy(alpha = if (trabajando) 0.26f else 0.16f), Color.Transparent), c, rc * 2.4f), rc * 2.4f, c)
        // tres anillos que respiran (más hondo mientras trabaja)
        for (k in 0 until 3) {
            val base = rc * (1.3f + k * 0.34f)
            val hondo = (if (trabajando) 4.5f else 2f).dp.toPx()
            val r = base + sin(s * 1.7f + k * 1.3f) * hondo
            drawCircle(Color.White.copy(alpha = 0.11f - k * 0.03f), r, c, style = Stroke(1.dp.toPx()))
        }
        // las ondas: salen del borde del círculo y se apagan al alejarse
        for ((nace, trago) in esc.ondas) {
            val p = ((t - nace) / (if (trago) 1_300_000_000f else 2_500_000_000f)).coerceIn(0f, 1f)
            val e = Salida.transform(p)
            val r = rc * (1.04f + (if (trago) 0.75f else 1.45f) * e)
            val a = (if (trago) 0.55f else 0.32f) * (1f - p)
            drawCircle(tinte.copy(alpha = a), r, c, style = Stroke(((if (trago) 3f else 2f) * (1f - 0.6f * p)).dp.toPx()))
        }
    }
}

/** Mientras no hay enlace: cuatro portadas tuyas flotando en las esquinas del dibujo, esperando. */
@Composable
private fun MuestraTuya(esc: Tablado, rOrbita: Dp, tapa: Dp) {
    val muestra = remember {
        Biblioteca.canciones.value.filter { it.portadaUrl != null || it.ruta != null }.distinctBy { it.albumId }
            .shuffled(java.util.Random(11)).take(4)
    }
    val ro = with(LocalDensity.current) { rOrbita.toPx() }
    val bote = with(LocalDensity.current) { 5.dp.toPx() }
    muestra.forEachIndexed { k, c ->
        Portada(
            c, Modifier.size(tapa * 0.92f).graphicsLayer {
                val s = esc.reloj / 1_000_000_000f
                val ang = (ESQUINAS[k] * PI / 180.0).toFloat()
                translationX = ro * cos(ang)
                translationY = ro * sin(ang) + sin(s * 1.25f + k * 1.6f) * bote
                rotationZ = (if (k % 2 == 0) -7f else 7f) + sin(s * 0.9f + k) * 2f
                alpha = 0.5f
            },
            lado = 160, forma = esquinas(14),
        )
    }
}

/** Una portada que vuela: aparece en su esquina, se queda un momento y entra en espiral hasta meterse en el círculo. */
@Composable
private fun PortadaEnVuelo(v: Vuelo, esc: Tablado, rOrbita: Dp, tapa: Dp, menos: Boolean) {
    val ro = with(LocalDensity.current) { rOrbita.toPx() }
    Portada(
        v.cancion, Modifier.size(tapa).graphicsLayer {
            val ms = (esc.reloj - v.nace) / 1_000_000f
            var r: Float
            var ang = v.angulo
            var escala: Float
            var a = 1f
            var giro = 0f
            when {
                ms < APARECE -> {
                    val p = Salida.transform((ms / APARECE).coerceIn(0f, 1f))
                    r = ro * (1.1f - 0.1f * p)
                    ang -= 10f * (1f - p)
                    escala = 0.5f + 0.5f * p
                    a = p
                }
                ms < APARECE + QUIETA -> {
                    val q = (ms - APARECE) / QUIETA
                    r = ro + sin(q * PI.toFloat()) * 2.5f
                    escala = 1f
                }
                else -> {
                    val q = ((ms - APARECE - QUIETA) / ENTRA).coerceIn(0f, 1f)
                    val e = Absorbe.transform(q)
                    r = ro * (1f - e)
                    // en espiral (en el sentido del reloj) y encogiendo; al final se apaga detrás del círculo
                    if (!menos) {
                        ang += 85f * e
                        giro = 22f * e
                    }
                    escala = 1f - 0.72f * e
                    a = if (q > 0.86f) (1f - q) / 0.14f else 1f
                }
            }
            val rad = (ang * PI / 180.0).toFloat()
            translationX = r * cos(rad)
            translationY = r * sin(rad)
            scaleX = escala
            scaleY = escala
            rotationZ = giro
            alpha = a
        },
        lado = 160, forma = esquinas(14),
    )
}

/** El círculo de la lista: su carátula (o la primera que entra; sin nada, el icono), con un trago al entrar cada una. */
@Composable
private fun Centro(imp: Spotify.Importacion?, esc: Tablado, rCentro: Dp, acabada: Boolean) {
    val trago = remember { Animatable(1f) }
    LaunchedEffect(esc.tragos) {
        if (esc.tragos == 0) return@LaunchedEffect
        trago.animateTo(1.07f, tween(90, easing = Salida))
        trago.animateTo(1f, spring(dampingRatio = 0.42f, stiffness = 420f))
    }
    val final by animateFloatAsState(if (acabada) 1.04f else 1f, spring(dampingRatio = 0.5f, stiffness = 300f), label = "final")
    Box(
        Modifier.size(rCentro * 2 + 8.dp).graphicsLayer { val s = trago.value * final; scaleX = s; scaleY = s }
            .clip(CircleShape).background(Color(0xFF0B0B0D)).padding(4.dp).clip(CircleShape).background(Color(0xFF1E1E22)),
        contentAlignment = Alignment.Center,
    ) {
        val primera = imp?.halladas?.firstOrNull()
        when {
            imp?.portada != null -> PortadaUrl(imp.portada, Modifier.fillMaxSize(), lado = 480, forma = CircleShape, semilla = imp.nombre.hashCode().toLong())
            primera != null -> Portada(primera, Modifier.fillMaxSize(), lado = 480, forma = CircleShape)
            else -> Box(
                Modifier.fillMaxSize().background(Brush.linearGradient(listOf(Color(0xFF34343A), Color(0xFF17171A)))),
                contentAlignment = Alignment.Center,
            ) { Icon(if (imp == null) Ic.Cadena else Ic.Importar, null, Modifier.size(rCentro * 0.62f), tint = A.Texto.copy(alpha = 0.9f)) }
        }
    }
}

/** El aro de alrededor del círculo: lo que lleva buscado (o, mientras lee la lista, un trozo que gira). */
@Composable
private fun Progreso(imp: Spotify.Importacion?, esc: Tablado, rCentro: Dp, tinte: Color, modifier: Modifier) {
    if (imp == null) return
    val parte = if (imp.total > 0) imp.hechas.toFloat() / imp.total else 0f
    val hecho by animateFloatAsState(parte, tween(380, easing = Salida), label = "hecho")
    val leyendo = imp.fase == Spotify.Importacion.Fase.Leyendo
    Canvas(modifier) {
        val r = rCentro.toPx() + 13.dp.toPx()
        val ancho = 3.5.dp.toPx()
        val arriba = Offset(center.x - r, center.y - r)
        val caja = Size(r * 2, r * 2)
        drawCircle(Color.White.copy(alpha = 0.09f), r, center, style = Stroke(ancho))
        if (leyendo) {
            val giro = (esc.reloj / 1_000_000f / 1100f * 360f) % 360f
            drawArc(tinte, giro - 90f, 70f, false, arriba, caja, style = Stroke(ancho, cap = StrokeCap.Round))
        } else if (hecho > 0f) {
            drawArc(tinte, -90f, 360f * hecho, false, arriba, caja, style = Stroke(ancho, cap = StrokeCap.Round))
        }
    }
}

/** Bajo el círculo: cuántas han entrado ya (al acabar, con su marca de hecho). */
@Composable
private fun Cuenta(imp: Spotify.Importacion?, esc: Tablado, acabada: Boolean, modifier: Modifier) {
    if (imp == null || imp.fase == Spotify.Importacion.Fase.Leyendo || imp.fase == Spotify.Importacion.Fase.Fallo && esc.dentro == 0) return
    Row(
        modifier.height(34.dp).clip(CircleShape).background(if (acabada) A.Acento else Color(0xFF0B0B0D))
            .border(1.dp, if (acabada) Color.Transparent else Color.White.copy(alpha = 0.1f), CircleShape).padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        Icon(if (acabada) Ic.Hecho else Ic.Nota, null, Modifier.size(15.dp), tint = if (acabada) A.SobreAcento else A.Texto)
        Text("${esc.dentro}", style = cuerpo(15, if (acabada) A.SobreAcento else A.Texto, FontWeight.Bold))
    }
}

/** Lo que pasa, con palabras: el nombre de la lista y por dónde va. */
@Composable
private fun Rotulos(imp: Spotify.Importacion?, acabada: Boolean, enlace: String) {
    val escrito = if (imp == null || imp.fase == Spotify.Importacion.Fase.Fallo) Traer.servicio(enlace) else null
    val (arriba, abajo, color) = when {
        !Red.disponible -> Triple("En tu versión personal", "Traer una lista por su enlace busca sus canciones en YouTube Music, y eso solo está en tu versión personal de Apolus", A.Suave)
        escrito != null && !escrito.porEnlace -> Triple("Una lista de ${escrito.nombre}", "${escrito.nombre} no deja leer sus listas con el enlace: tráela desde capturas", A.Suave)
        escrito != null -> Triple("Una lista de ${escrito.nombre}", "Toca TRAER y mírala entrar en tu Biblioteca", A.Suave)
        imp == null -> Triple("Pega el enlace de una lista", "De Spotify, YouTube Music o YouTube: en la app, Compartir › Copiar enlace", A.Suave)
        imp.fase == Spotify.Importacion.Fase.Leyendo -> Triple("Leyendo la lista…", "En ${imp.servicio.nombre}", A.Suave)
        imp.fase == Spotify.Importacion.Fase.Fallo -> Triple("No se ha podido", imp.mensaje, A.Rosa)
        acabada -> Triple(imp.nombre, imp.mensaje, A.Suave)
        imp.fase == Spotify.Importacion.Fase.Hecha -> Triple(imp.nombre, "Guardando en tu Biblioteca…", A.Suave)
        else -> Triple(
            imp.nombre,
            buildString {
                if (imp.autor.isNotBlank()) append("De ${imp.autor} · ")
                // las de YouTube ya son de aquí: no se buscan, solo entran
                val yaDeAqui = imp.servicio == Traer.Servicio.YoutubeMusic || imp.servicio == Traer.Servicio.Youtube
                append("${imp.hechas} de ${imp.total} " + if (yaDeAqui) "dentro" else "buscadas")
            },
            A.Suave,
        )
    }
    Column(Modifier.fillMaxWidth().padding(start = 28.dp, end = 28.dp, bottom = 14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Relevo(arriba, alineado = Alignment.Center) {
            Text(it, style = titulo(24), maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
        }
        Text(abajo, style = cuerpo(14, color), maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 4.dp))
    }
}

/**
 * Las otras formas de traer una lista, entre los rótulos y la barra (mientras no se está trayendo ninguna): «Desde
 * capturas» (Amazon Music y cualquier otra app) y «Tu Spotify» (lo que has escuchado allí, de tus datos).
 */
@Composable
private fun OtrasFormas(nav: Navegacion, imp: Spotify.Importacion?, acabada: Boolean, modifier: Modifier) {
    val libre = imp == null || imp.fase == Spotify.Importacion.Fase.Fallo
    if (!libre || acabada) return
    Row(modifier.padding(bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OtraForma(Ic.Camara, "Desde capturas") { CapturasEstado.servicio = null; nav.abrir(Pagina.Capturas) }
        OtraForma(Ic.Historial, "Tu Spotify") { nav.abrir(Pagina.Spotify) }
    }
}

@Composable
private fun OtraForma(icono: androidx.compose.ui.graphics.vector.ImageVector, texto: String, alTocar: () -> Unit) {
    Row(
        Modifier.height(40.dp).pulsable(hundir = 0.94f, crecer = 1.03f, alTocar = alTocar).clip(CircleShape).background(A.VidrioFuerte)
            .border(1.dp, Color.White.copy(alpha = 0.06f), CircleShape).padding(start = 13.dp, end = 15.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        Icon(icono, null, Modifier.size(16.dp), tint = A.Texto)
        Text(texto, style = cuerpo(14, A.Texto, FontWeight.SemiBold), maxLines = 1)
    }
}

/**
 * La barra de abajo: el enlace (con «Pegar» si está vacío) y «TRAER». Mientras trae una, «TRAYENDO»; al acabar,
 * «Abrir la lista» y «Traer otra». Con un enlace de una app que no deja leerlo (Amazon Music…), «CAPTURAS». Sube con
 * el teclado.
 */
@Composable
private fun Barra(
    nav: Navegacion, imp: Spotify.Importacion?, acabada: Boolean, ocupada: Boolean, enlace: String, alCambiar: (String) -> Unit,
    alImportar: (String) -> Unit, modifier: Modifier,
) {
    val ctx = LocalContexto.current
    val teclado = WindowInsets.ime.asPaddingValues().calculateBottomPadding()
    val abajo = if (teclado + 12.dp > RellenoAbajo) teclado + 12.dp else RellenoAbajo
    val enMarcha = ocupada
    val puede = Red.disponible && !enMarcha
    Box(modifier.padding(start = 14.dp, end = 14.dp, bottom = abajo).widthIn(max = 640.dp).fillMaxWidth()) {
        if (acabada && imp?.mezcla != null) Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            BotonPastilla("Abrir la lista", Ic.PlayR, modifier = Modifier.weight(1f)) { abrirMezcla(nav, imp.mezcla) }
            BotonPastilla("Traer otra", blanco = false) { Spotify.olvidarImportacion() }
        } else Row(
            Modifier.fillMaxWidth().height(60.dp).clip(RoundedCornerShape(30.dp)).background(Color(0xF0202024))
                .border(1.dp, Color.White.copy(alpha = 0.07f), RoundedCornerShape(30.dp)).padding(start = 18.dp, end = 6.dp)
                .alpha(if (Red.disponible) 1f else 0.5f),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // el eslabón, del color de la app del enlace (si se sabe)
            val deQuien = Traer.servicio(if (enMarcha) imp?.enlace.orEmpty() else enlace)
            Icon(Ic.Cadena, null, Modifier.size(18.dp), tint = deQuien?.let { Color(it.color) } ?: A.Tenue)
            Box(Modifier.weight(1f).padding(start = 10.dp, end = 8.dp)) {
                if (enlace.isEmpty()) Text(
                    when {
                        !enMarcha -> "Enlace de la lista"
                        imp?.deCapturas == true -> "Desde capturas"
                        else -> imp?.enlace?.substringAfter("://")?.removePrefix("open.")?.removePrefix("www.") ?: "Enlace"
                    },
                    style = cuerpo(15, A.Tenue), maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                BasicTextField(
                    enlace, alCambiar, Modifier.fillMaxWidth(), enabled = puede, singleLine = true,
                    textStyle = cuerpo(15, A.Texto), cursorBrush = SolidColor(A.Texto),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                    keyboardActions = KeyboardActions(onGo = { alImportar(enlace) }),
                )
            }
            if (puede && enlace.isEmpty()) Text(
                "Pegar", style = cuerpo(14, A.Texto, FontWeight.SemiBold),
                modifier = Modifier.padding(end = 8.dp).clip(CircleShape).pulsable(hundir = 0.92f) { textoCopiado(ctx)?.let { alCambiar(it.trim()) } }
                    .background(A.VidrioFuerte).padding(horizontal = 14.dp, vertical = 8.dp),
            )
            else if (puede) BotonIcono(Ic.Cerrar, "Borrar", Modifier.padding(end = 6.dp), tam = 32.dp, iconoTam = 13.dp) { alCambiar("") }
            val listo = puede && enlace.isNotBlank()
            val aCapturas = listo && deQuien?.porEnlace == false
            Row(
                Modifier.height(48.dp).pulsable(hundir = 0.94f, crecer = 1.03f) { if (listo) alImportar(enlace) }
                    .clip(CircleShape).background(if (listo || enMarcha) A.Acento else A.VidrioFuerte).padding(horizontal = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (enMarcha) {
                    Ecualizador(Modifier.size(13.dp), A.SobreAcento)
                    Spacer(Modifier.width(8.dp))
                }
                Text(
                    when {
                        enMarcha -> "TRAYENDO"
                        aCapturas -> "CAPTURAS"
                        else -> "TRAER"
                    },
                    style = cuerpo(14, if (listo || enMarcha) A.SobreAcento else A.Tenue, FontWeight.Bold), letterSpacing = 1.3.sp,
                )
            }
        }
    }
}

/**
 * En «Spotify»: la entrada a «Importar», con un dibujo pequeño de lo que pasa allí (la lista en el centro, sus anillos
 * y cuatro canciones yendo hacia ella).
 */
@Composable
fun TarjetaImportar(modifier: Modifier = Modifier, alTocar: () -> Unit) {
    val acento = A.Acento
    Row(
        modifier.fillMaxWidth().pulsable(hundir = 0.98f, alTocar = alTocar).clip(RoundedCornerShape(28.dp)).background(Bloque).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Canvas(Modifier.size(76.dp).clip(RoundedCornerShape(20.dp)).background(Color(0xFF151518))) {
            val c = center
            val r = size.minDimension * 0.17f
            for (k in 0 until 2) drawCircle(Color.White.copy(alpha = 0.14f - k * 0.05f), r * (1.45f + k * 0.5f), c, style = Stroke(1.dp.toPx()))
            ESQUINAS.forEachIndexed { k, g ->
                val rad = (g * PI / 180.0).toFloat()
                val d = r * 2.45f
                val lado = r * 0.95f
                drawRoundRect(
                    listOf(Color(0xFFFF7A59), Color(0xFF6B8CFF), Color(0xFF34D399), Color(0xFFFBBF24))[k].copy(alpha = 0.9f),
                    Offset(c.x + d * cos(rad) - lado / 2, c.y + d * sin(rad) - lado / 2), Size(lado, lado),
                    androidx.compose.ui.geometry.CornerRadius(lado * 0.22f),
                )
            }
            drawCircle(acento, r, c)
        }
        Column(Modifier.weight(1f).padding(start = 16.dp, end = 8.dp)) {
            Text("Traer una lista", style = cuerpo(17, A.Texto, FontWeight.SemiBold))
            Text("Pega el enlace de una lista o un álbum (o tráela desde capturas) y mira cómo entra en tu Biblioteca", style = cuerpo(13, A.Suave),
                modifier = Modifier.padding(top = 2.dp))
        }
        Icon(Ic.Derecha, null, Modifier.size(18.dp), tint = A.Tenue)
    }
}
