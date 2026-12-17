// El reproductor del móvil de pie con «arriba y abajo»: tres paneles uno debajo de otro, como hojas, y en bucle: la
// portada con los mandos, la letra en tiempo real, la cola y otra vez la portada. Cada uno asoma por debajo del anterior
// (bajo la portada, la letra con la línea que suena; bajo la letra, la cola con la siguiente canción; bajo la cola, la
// portada): se sube arrastrando hacia arriba o tocando lo que asoma, y se baja arrastrando hacia abajo (en la portada,
// hacia abajo sale la cola). Como deslizar ya no cierra el reproductor, cada panel lleva arriba una X (y atrás también).
//
// Aquí está también el menú «⋯» del reproductor del móvil (guardar en el móvil, ir al artista, el estilo…): antes eran
// botones arriba y no dejaban sitio a «Sonando desde».
package com.nocheconfy.apolus.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.nocheconfy.apolus.datos.Biblioteca
import com.nocheconfy.apolus.datos.Cancion
import com.nocheconfy.apolus.datos.Descargas
import com.nocheconfy.apolus.datos.EnRed
import com.nocheconfy.apolus.datos.Op
import com.nocheconfy.apolus.letras.Letra
import com.nocheconfy.apolus.musica.Temporizador
import com.nocheconfy.apolus.plataforma.Atras
import com.nocheconfy.apolus.plataforma.Dispositivo
import com.nocheconfy.apolus.plataforma.LocalContexto
import com.nocheconfy.apolus.plataforma.conDel
import com.nocheconfy.apolus.plataforma.conEl
import com.nocheconfy.apolus.plataforma.pantalla
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.round
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Lo que asoma un panel por debajo del anterior (más la barra de navegación del sistema). */
internal val ASOMA = 76.dp

/** Algo que se mueve con el dedo y luego se asienta con un muelle (sin que dos animaciones se pisen). */
@Stable
internal class Movil(inicial: Float) {
    var v by mutableFloatStateOf(inicial)
    private var trabajo: Job? = null

    fun parar() {
        trabajo?.cancel()
        trabajo = null
    }

    fun ir(alcance: CoroutineScope, a: Float, velocidad: Float = 0f, muelle: AnimationSpec<Float> = spring(dampingRatio = 0.86f, stiffness = 320f)) {
        parar()
        trabajo = alcance.launch { animate(v, a, velocidad, muelle) { x, _ -> v = x } }
    }
}

/** Para las capturas: los paneles quietos a medio camino (0 portada, 1 letra, 2 cola; 2,5 de la cola a la portada). */
internal object PanelesDePrueba {
    var posicion: Float? = null
}

private fun indiceDe(v: Vista) = when (v) { Vista.Letra -> 1; Vista.Cola -> 2; else -> 0 }
private fun vistaDe(i: Int) = when (i) { 1 -> Vista.Letra; 2 -> Vista.Cola; else -> Vista.Reproductor }

/** [i] dentro de 0..2 (el panel que es, dando las vueltas que haga falta). */
private fun vuelta(i: Int) = ((i % 3) + 3) % 3

/**
 * Dónde está el panel [k] con los paneles en [v], dando la vuelta: 0, arriba; de 0 a 1, ya pasado (yéndose hacia
 * atrás); de −1 a 0, subiendo; −1, asomando abajo; de −2 a −1, todavía más abajo (fuera de la pantalla).
 */
private fun relativo(k: Int, v: Float): Float {
    val x = v - k
    return x - floor((x + 2f) / 3f) * 3f
}

/**
 * Cómo se mueven los paneles con el dedo. [panel] cuenta paneles sin fin (0 la portada, 1 la letra, 2 la cola, 3 otra
 * vez la portada…, y hacia atrás igual): el panel k está arriba cuando [panel] vale k, k + 3, k − 3…
 */
@Stable
private class Pila(val panel: Movil, inicial: Int) {
    /** lo que sube un panel (el alto de la pantalla menos lo que asoma), en px */
    var paso = 1f
    /** el panel al que va (o en el que está), de 0 a 2 */
    var destino by mutableIntStateOf(inicial)
    var alcance: CoroutineScope? = null
    var nav: Navegacion? = null

    /** Al panel [i] (0 a 2) por el camino más corto: de la cola a la portada, hacia delante; de la portada a la cola, hacia atrás. */
    fun ir(i: Int, velocidad: Float = 0f) {
        val v = panel.v
        val base = floor(v / 3f) * 3f
        irA(listOf(base + i - 3f, base + i, base + i + 3f).minBy { abs(it - v) }, velocidad)
    }

    private fun irA(a: Float, velocidad: Float) {
        val i = vuelta(a.roundToInt())
        destino = i
        nav?.let { if (it.vista != vistaDe(i) && it.vista != Vista.Estilos) it.vista = vistaDe(i) }
        alcance?.let { panel.ir(it, a, velocidad) }
    }

    /** Mueve [d] px con el dedo (hacia abajo, positivo); lo usa todo. */
    fun mover(d: Float): Float {
        panel.parar()
        // es un bucle: se deja entre 0 y 3 (no se nota)
        val v = panel.v
        if (v < 0f || v >= 3f) panel.v = v - floor(v / 3f) * 3f
        panel.v -= d / paso
        return d
    }

    /** Al soltar ([velocidad] en px/s, hacia abajo positiva): al panel que toque. */
    fun soltar(velocidad: Float) {
        val p = panel.v
        val a = when {
            velocidad < -500f -> ceil(p)
            velocidad > 500f -> floor(p)
            else -> round(p)
        }
        irA(a, -velocidad / paso)
    }

    val enMedio get() = abs(panel.v - round(panel.v)) > 0.002f

    /**
     * Para lo que se desplaza dentro del panel [k] (la cola, una letra sin tiempos): al subir, primero sube el panel
     * hasta arriba del todo; en un extremo de la lista, lo que sobra mueve los paneles.
     */
    fun conexion(k: Int) = object : NestedScrollConnection {
        override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
            if (source != NestedScrollSource.UserInput) return Offset.Zero
            val d = available.y
            return if (enMedio || (d < 0f && relativo(k, panel.v) < -0.002f)) Offset(0f, mover(d)) else Offset.Zero
        }

        override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
            // con «Personalizar» abierto, su lista no mueve los paneles
            if (source != NestedScrollSource.UserInput || available.y == 0f || nav?.personalizar == true) return Offset.Zero
            return Offset(0f, mover(available.y))
        }

        override suspend fun onPreFling(available: Velocity): Velocity {
            if (enMedio) {
                soltar(available.y)
                return available
            }
            return Velocity.Zero
        }
    }
}

/** Dónde va un panel que está en [d] (ver [relativo]): debajo asomando, arriba, o (ya pasado) yéndose hacia atrás. */
private fun GraphicsLayerScope.colocar(d: Float, paso: Float, extra: Float = 0f) {
    if (d <= 0f) {
        translationY = -d * paso + extra
    } else {
        val f = d.coerceAtMost(1f)
        translationY = -f * paso * 0.3f
        alpha = 1f - f
        scaleX = 1f - 0.05f * f
        scaleY = scaleX
    }
}

/** Lo de dentro de un panel en [d]: se enciende al llegar (mientras asoma, solo se ve lo que asoma). */
private fun encendido(d: Float): Float = ((d + 1f - 0.2f) / 0.55f).coerceIn(0f, 1f)

/**
 * Lo que se ve lo que asoma de un panel en [d]: se ha ido antes de que su contenido empiece a [encendido] (cuando ha
 * subido 0,2), así nunca se pintan los dos a la vez uno encima del otro.
 */
private const val SE_VA = 0.18f
private fun asomando(d: Float): Float = 1f - ((d + 1f) / SE_VA).coerceIn(0f, 1f)

/** El fondo propio de una hoja en [d]: tapa lo de detrás mientras sube y, arriba del todo, deja ver el fondo del reproductor. */
private fun fondoDe(d: Float): Float = if (d >= 0f) 0f else (-d / 0.2f).coerceIn(0f, 1f)

/** Los tres paneles (ver arriba). */
@Composable
internal fun Paneles(s: Sonando) {
    val nav = s.nav
    val alcance = rememberCoroutineScope()
    val barra = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val asoma = ASOMA + barra
    val pila = remember { indiceDe(nav.vista).let { Pila(Movil(PanelesDePrueba.posicion ?: it.toFloat()), it) } }
    pila.alcance = alcance
    pila.nav = nav
    val panel = pila.panel
    // con los mandos de la letra escondidos (modo inmersivo), la cola tampoco asoma
    var inmersivo by remember { mutableStateOf(false) }
    val esconder by animateFloatAsState(if (inmersivo && pila.destino == 1) 1f else 0f, tween(450), label = "esconder")
    // lo que pide la navegación (un botón, atrás, el menú): a ese panel
    LaunchedEffect(nav.vista) {
        val i = indiceDe(nav.vista)
        if (nav.vista != Vista.Estilos && i != pila.destino && PanelesDePrueba.posicion == null) pila.ir(i)
    }
    val sp = s.copy(asoma = asoma)
    BoxWithConstraints(
        Modifier.fillMaxSize().draggable(
            rememberDraggableState { d -> pila.mover(d) },
            Orientation.Vertical,
            onDragStarted = { panel.parar() },
            onDragStopped = { v -> pila.soltar(v) },
        )
    ) {
        val asomaPx = with(LocalDensity.current) { asoma.toPx() }
        pila.paso = (constraints.maxHeight - asomaPx).coerceAtLeast(1f)
        // qué paneles se ven y cuáles asoman (cambia solo de vez en cuando, no a cada fotograma)
        val vistos = remember { List(3) { k -> derivedStateOf { relativo(k, panel.v).let { it > -1.25f && it < 0.995f } } } }
        val asomados = remember { List(3) { k -> derivedStateOf { relativo(k, panel.v) < -1f + SE_VA } } }
        // encima, el que va delante: el que se va, debajo; el que sube, encima; el que asoma después, más encima aún
        val ahora by remember { derivedStateOf { floor(panel.v).toInt() } }
        for (k in 0..2) key(k) {
            if (vistos[k].value) Hoja(
                k, pila, s.tinte, Modifier.zIndex(vuelta(k - ahora).toFloat()),
                extra = if (k == 2) ({ esconder * asomaPx }) else ({ 0f }),
            ) {
                Box(
                    Modifier.fillMaxSize().then(if (k > 0) Modifier.nestedScroll(remember { pila.conexion(k) }) else Modifier)
                        .graphicsLayer { alpha = encendido(relativo(k, panel.v)) }
                ) {
                    when (k) {
                        // 1: la portada y los mandos (con el estilo que tengas)
                        0 -> Estilo(sp, Preferencias.estilo)
                        // 2: la letra en tiempo real
                        1 -> VistaHoja(sp, enPanel = true, activo = pila.destino == 1, alOcultar = { inmersivo = it })
                        // 3: la cola
                        else -> ColaPanel(sp)
                    }
                }
                if (asomados[k].value) {
                    val m = Modifier.graphicsLayer { alpha = asomando(relativo(k, panel.v)) }
                    when (k) {
                        0 -> AsomoPortada(s, m) { pila.ir(0) }
                        1 -> AsomoLetra(s, m) { pila.ir(1) }
                        else -> AsomoCola(s, m) { pila.ir(2) }
                    }
                }
            }
        }
    }
}

/** Un panel ([k]): una hoja con las esquinas de arriba redondas mientras asoma, que sube con el dedo. */
@Composable
private fun Hoja(k: Int, pila: Pila, tinte: Color, modifier: Modifier, extra: () -> Float, contenido: @Composable BoxScope.() -> Unit) {
    val densidad = LocalDensity.current
    val radio = with(densidad) { 26.dp.toPx() }
    val sombra = with(densidad) { 18.dp.toPx() }
    val luz = with(densidad) { 34.dp.toPx() }
    val arriba = lerp(tinte, Color.Black, 0.62f)
    val abajo = lerp(tinte, Color.Black, 0.86f)
    Box(
        modifier.fillMaxSize()
            .graphicsLayer {
                val d = relativo(k, pila.panel.v)
                colocar(d, pila.paso, extra())
                val r = radio * abs(d).coerceAtMost(1f)
                shape = RoundedCornerShape(topStart = r, topEnd = r, bottomEnd = 0f, bottomStart = 0f)
                clip = true
                shadowElevation = sombra * fondoDe(d)
            }
            .drawBehind {
                val a = fondoDe(relativo(k, pila.panel.v))
                if (a > 0f) {
                    drawRect(Brush.verticalGradient(listOf(arriba, abajo)), alpha = a)
                    // el borde de arriba, con un poco de luz
                    drawRect(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.09f), Color.Transparent), endY = luz), alpha = a)
                }
            },
        content = contenido,
    )
}

/** Lo que asoma de un panel: la rayita y una fila; tocándolo, sube. */
@Composable
private fun Asomo(modifier: Modifier, alTocar: () -> Unit, fila: @Composable RowScope.() -> Unit) {
    Column(
        modifier.fillMaxWidth().height(ASOMA)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = alTocar)
            .padding(horizontal = 22.dp),
    ) {
        Box(
            Modifier.padding(top = 8.dp).align(Alignment.CenterHorizontally).size(36.dp, 4.dp)
                .clip(RoundedCornerShape(2.dp)).background(Color.White.copy(alpha = 0.28f))
        )
        Row(Modifier.fillMaxWidth().weight(1f), verticalAlignment = Alignment.CenterVertically) {
            fila()
            Icon(Ic.Arriba, null, Modifier.size(20.dp), tint = A.Suave)
        }
    }
}

/** Bajo la cola vuelve a asomar la portada (es un bucle): la canción que suena. */
@Composable
private fun AsomoPortada(s: Sonando, modifier: Modifier, alTocar: () -> Unit) {
    Asomo(modifier, alTocar) {
        Portada(s.c, Modifier.size(42.dp), lado = 96, forma = esquinas(10))
        Column(Modifier.weight(1f).padding(start = 12.dp, end = 10.dp)) {
            Text("Portada", style = cuerpo(12, A.Suave, FontWeight.Medium), maxLines = 1)
            Text(
                "${s.c.titulo} · ${s.c.artista}", style = cuerpo(15, A.Texto, FontWeight.SemiBold),
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** Bajo la portada asoma la letra: la línea que suena, encendiéndose palabra a palabra. */
@Composable
private fun AsomoLetra(s: Sonando, modifier: Modifier, alTocar: () -> Unit) {
    val l = (s.letra as? EstadoLetra.Lista)?.letra
    Asomo(modifier, alTocar) {
        Column(Modifier.weight(1f).padding(end = 10.dp)) {
            Text("Letra", style = cuerpo(12, A.Suave, FontWeight.Medium))
            when {
                l?.sincronizada == true -> LineaAsomo(l, s)
                l != null -> Text(
                    l.lineas.firstOrNull { !it.pausa && it.texto.isNotBlank() }?.texto.orEmpty(), style = titulo(17),
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                s.letra is EstadoLetra.Buscando -> Text("Buscando la letra…", style = cuerpo(15, A.Suave))
                else -> Text("No hay letra para esta canción", style = cuerpo(15, A.Suave))
            }
        }
    }
}

/** Aparte, para que solo esto se repinte a cada fotograma. */
@Composable
private fun LineaAsomo(l: Letra, s: Sonando) {
    val pos by rememberPosicionFina(s.estado.sonando)
    LineaViva(l, pos - desfaseDe(s.c), tam = 17)
}

/** Bajo la letra asoma la cola: la siguiente canción y cuántas vienen. */
@Composable
private fun AsomoCola(s: Sonando, modifier: Modifier, alTocar: () -> Unit) {
    val sig = s.estado.siguientes
    val primera = sig.firstOrNull()?.second
    Asomo(modifier, alTocar) {
        if (primera != null) Portada(primera, Modifier.size(42.dp), lado = 96, forma = esquinas(10))
        Column(Modifier.weight(1f).padding(start = if (primera != null) 12.dp else 0.dp, end = 10.dp)) {
            Text(
                if (sig.size > 1) "A continuación · ${sig.size} canciones" else "A continuación",
                style = cuerpo(12, A.Suave, FontWeight.Medium), maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            Text(
                primera?.let { "${it.titulo} · ${it.artista}" } ?: "Después de esta, nada más",
                style = cuerpo(15, A.Texto, FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * El panel de la cola: arriba lo mismo que en la portada (la X, de dónde suena, «⋯»), «Sonando ahora», lo que viene (se
 * ordena arrastrando del asa) y, abajo, la barra y los mandos; debajo asoma otra vez la portada.
 */
@Composable
private fun ColaPanel(s: Sonando) {
    Column(Modifier.fillMaxSize().statusBarsPadding().padding(top = 30.dp)) {
        CabeceraReproductor(s, Modifier.fillMaxWidth().padding(horizontal = 18.dp))
        Spacer(Modifier.height(4.dp))
        Box(Modifier.weight(1f).fillMaxWidth()) { ListaCola(s) }
        Column(Modifier.padding(horizontal = 24.dp).padding(top = 6.dp)) {
            BarraViva(s)
            Spacer(Modifier.height(2.dp))
            MandosGrandes(s.estado, tam = 56.dp)
        }
        Spacer(Modifier.height(s.asoma + 6.dp))
    }
}

/** La barra de la canción, aparte para que solo ella se repinte a cada fotograma. */
@Composable
private fun BarraViva(s: Sonando) {
    val pos by rememberPosicionFina(s.estado.sonando)
    BarraCancion(pos, s.estado.duracion)
}

// ---------------------------------------------------------------- el menú «⋯»

/** El menú «⋯» del reproductor del móvil: sale de abajo, sobre todo lo demás (atrás o tocando fuera, se cierra). */
@Composable
internal fun BoxScope.MenuReproductor(s: Sonando) {
    val nav = s.nav
    val abierto = nav.menu
    Atras(abierto) { nav.menu = false }
    AnimatedVisibility(abierto, Modifier.matchParentSize(), enter = fadeIn(tween(200)), exit = fadeOut(tween(180))) {
        Box(
            Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.55f))
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { nav.menu = false }
        )
    }
    AnimatedVisibility(
        abierto, Modifier.align(Alignment.BottomCenter),
        enter = slideInVertically(tween(320, easing = Salida)) { it } + fadeIn(tween(200)),
        exit = slideOutVertically(tween(240)) { it } + fadeOut(tween(200)),
    ) {
        ContenidoMenu(s) { nav.menu = false }
    }
}

/** Lo de dentro del menú «⋯» (aparte, para poder verlo en las capturas). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ContenidoMenu(s: Sonando, alCerrar: () -> Unit) {
    val c = s.c
    val nav = s.nav
    val alto = pantalla().alto
    Column(
        Modifier.fillMaxWidth().heightIn(max = (alto * 0.86f).dp)
            .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)).background(Color(0xFA1B1B1F))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
            .verticalScroll(rememberScrollState())
            .navigationBarsPadding().padding(top = 8.dp, bottom = 10.dp),
    ) {
        Box(
            Modifier.align(Alignment.CenterHorizontally).size(36.dp, 4.dp).clip(RoundedCornerShape(2.dp))
                .background(Color.White.copy(alpha = 0.28f))
        )
        // la canción
        Row(Modifier.padding(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Portada(c, Modifier.size(52.dp), lado = 128, forma = esquinas(12))
            Column(Modifier.weight(1f).padding(start = 14.dp)) {
                Text(c.titulo, style = titulo(18), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(c.artista, style = cuerpo(14, A.Suave), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        SeparadorMenu()
        // guardar (lo que antes era el botón de arriba)
        FilaGuardar(c)
        // ir a…
        FilaMenu(Ic.Persona, "Ir al artista", c.artistaPrincipal) { alCerrar(); irAlArtista(s) }
        val todas by Biblioteca.canciones.collectAsState()
        val album = remember(c.id, todas) { albumDe(c, todas) }
        if (album != null) FilaMenu(Ic.Disco, "Ir al álbum", album.titulo) {
            alCerrar()
            nav.reproductor = false
            nav.abrir(Pagina.Lista(album.artista, album.titulo, album.canciones))
        }
        SeparadorMenu()
        FilaMenu(Ic.Paleta, "Personalizar la letra", "Tipo de letra, colores, fondo…") {
            alCerrar(); nav.vista = Vista.Letra; nav.personalizar = true
        }
        FilaMenu(Ic.Estilos, "Estilo del reproductor", ESTILOS.firstOrNull { it.first == Preferencias.estilo }?.second ?: "Portada") {
            alCerrar(); nav.vista = Vista.Estilos
        }
        // cómo se pasa de la portada a la letra y la cola: deslizando la portada a los lados, o en paneles de arriba abajo
        val vertical = Op.cambioVista.v == "vertical"
        FilaMenu(
            Ic.Gesto, "Portada, letra y cola", if (vertical) "Deslizando arriba y abajo, en bucle" else "Deslizando la portada a los lados",
            derecha = { Text("Cambiar", style = cuerpo(13, A.Acento, FontWeight.SemiBold)) },
        ) {
            alCerrar()
            Op.cambioVista.poner(if (vertical) "lados" else "vertical")
            Avisos.decir(if (vertical) "Ahora la portada se desliza a los lados" else "Ahora son paneles de arriba abajo, en bucle")
        }
        FilaMenu(Ic.Laboratorio, "Laboratorio de sonido", "Ecualizador, escenario, 8D…") {
            alCerrar()
            nav.reproductor = false
            if (nav.pila.lastOrNull() != Pagina.Sonido) nav.abrir(Pagina.Sonido)
        }
        SeparadorMenu()
        // el temporizador
        var abierto by remember { mutableStateOf(false) }
        val hasta = Temporizador.hasta
        val ahora by produceState(System.currentTimeMillis(), hasta) { while (true) { value = System.currentTimeMillis(); delay(10_000) } }
        val detalle = when {
            Temporizador.alAcabar -> "Al acabar esta canción"
            hasta != null -> "Dentro de ${((hasta - ahora + 59_999) / 60_000).coerceAtLeast(1)} min"
            else -> "Apagado"
        }
        FilaMenu(Ic.Luna, "Parar la música", detalle, activo = Temporizador.puesto, derecha = {
            Icon(if (abierto) Ic.Arriba else Ic.Abajo, null, Modifier.size(18.dp), tint = A.Suave)
        }) { abierto = !abierto }
        AnimatedVisibility(abierto, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
            FlowRow(
                Modifier.padding(start = 58.dp, end = 12.dp, bottom = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                for (m in listOf(15, 30, 45, 60)) ChipMenu(if (m == 60) "1 h" else "$m min") { Temporizador.poner(m); abierto = false }
                ChipMenu("Al acabar la canción") { Temporizador.alAcabarLaCancion(); abierto = false }
                if (Temporizador.puesto) ChipMenu("Quitar", apagar = true) { Temporizador.quitar(); abierto = false }
            }
        }
    }
}

/** Guardar en el aparato una canción de internet (o quitarla, si ya lo está); mientras baja, cuánto lleva. */
@Composable
private fun FilaGuardar(c: Cancion) {
    if (c.red == null || !com.nocheconfy.apolus.red.Red.disponible) return
    val ctx = LocalContexto.current
    val alcance = rememberCoroutineScope()
    val progreso by Descargas.progreso.collectAsState()
    val guardadas by EnRed.guardadas.collectAsState()
    val guardada = guardadas.firstOrNull { it.id == c.id }
    val p = progreso[c.id]
    var quitar by remember { mutableStateOf(false) }
    val en = Dispositivo.conEl
    when {
        guardada != null -> FilaMenu(Ic.Hecho, "Guardada en $en", "Tócala para quitarla y dejar sitio", activo = true) { quitar = true }
        p != null -> FilaMenu(Ic.Descargar, "Guardando en $en…", "${(p * 100).toInt()} %")
        else -> FilaMenu(Ic.Descargar, "Guardar en $en", "Para escucharla sin internet") {
            Descargas.guardar(ctx, c)
            Avisos.decir("Guardando «${c.titulo}» en $en…")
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
