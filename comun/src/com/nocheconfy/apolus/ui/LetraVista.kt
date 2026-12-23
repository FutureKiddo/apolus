// La letra y la cola, en una sola pantalla como en Mochy: arriba la canción, en medio la letra o la cola, a la derecha
// unos botones redondos, y abajo la barra, los mandos y una tarjeta (que no se mueven al pasar de una a otra).
//
// La letra: la línea que suena grande, encendiéndose palabra a palabra con un brillo; las demás del color de la
// portada, más suaves y (con «profundidad») desenfocadas según lo lejos que estén. En un dueto cada voz va a su lado
// (las dos a la vez, al centro) y lo que se canta de fondo va debajo, en pequeño. Si no tocas la pantalla unos
// segundos, los mandos se esconden y la letra ocupa todo. Si tu archivo es otra versión (un videoclip con intro…) y la
// letra va desfasada, se sincroniza tocando la línea justo cuando empieza a sonar.
//
// La cola: «Sonando ahora» y «A continuación», con un asa en cada canción para arrastrarla a otro sitio.
package com.nocheconfy.apolus.ui
import com.nocheconfy.apolus.musica.Repetir

import androidx.compose.animation.AnimatedContent
import com.nocheconfy.apolus.plataforma.Atras
import androidx.compose.animation.core.snap
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.EaseInOutSine
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import com.nocheconfy.apolus.plataforma.MantenerEncendida
import com.nocheconfy.apolus.datos.Op
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import com.nocheconfy.apolus.plataforma.pantalla
import androidx.compose.ui.draw.shadow
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.nocheconfy.apolus.datos.Cancion
import com.nocheconfy.apolus.datos.Sincronias
import com.nocheconfy.apolus.letras.Letra
import com.nocheconfy.apolus.letras.Linea
import com.nocheconfy.apolus.letras.Palabra
import com.nocheconfy.apolus.musica.Mando
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * La pantalla de letra y cola (según [Navegacion.vista]). [enPanel]: en el móvil de pie es el panel de la letra (la cola
 * es otro panel, que asoma por debajo en [Sonando.asoma]); [activo], si es el panel que se está mirando; [alOcultar]
 * dice cuándo se esconden los mandos (para esconder también lo que asoma).
 */
@Composable
fun VistaHoja(s: Sonando, enPanel: Boolean = false, activo: Boolean = true, alOcultar: (Boolean) -> Unit = {}) {
    val c = s.c
    val enLetra = enPanel || s.nav.vista == Vista.Letra
    // en el móvil (o la tablet) de pie: arriba, la X o «volver», y «⋯» en vez de guardar
    val movil = enPanel || s.nav.movilDePie
    val pos = rememberPosicionFina(s.estado.sonando)
    var sincronizando by remember { mutableStateOf(false) }
    val l = (s.letra as? EstadoLetra.Lista)?.letra
    // modo inmersivo: sin tocar la pantalla unos segundos, en la letra se esconden los mandos
    var toque by remember { mutableLongStateOf(0L) }
    var oculto by remember { mutableStateOf(false) }
    val limpio = Op.visDiseno.v == "limpio"
    val vinilo = Op.visDiseno.v == "vinilo"
    val panel = s.nav.personalizar && enLetra
    Atras(panel) { s.nav.personalizar = false }
    LaunchedEffect(enLetra, activo) { if (!enLetra || !activo) s.nav.personalizar = false }
    val paleta by rememberPaleta(c, s.tinte)
    val suena = s.estado.sonando
    val puedeOcultar = enLetra && activo && !sincronizando && !panel && l?.sincronizada == true &&
        ((s.estado.sonando && Op.inmersivo.v) || limpio)
    // «Mantener la pantalla encendida» mientras miras la letra
    MantenerEncendida(enLetra && activo && Op.pantallaEncendida.v)
    LaunchedEffect(toque, puedeOcultar) {
        oculto = false
        if (puedeOcultar) { delay(if (limpio) 3000 else 5000); oculto = true }
    }
    LaunchedEffect(oculto) { alOcultar(oculto) }
    // en la tablet en horizontal (o cualquier pantalla ancha): la portada y los mandos a la izquierda, la letra a la derecha
    val config = pantalla()
    val apaisado = config.ancho >= 700 && config.ancho > config.alto && !limpio
    // con los mandos escondidos, el primer toque solo los enseña (no salta a la línea que tocas)
    val escondidoAlTocar = remember { booleanArrayOf(false) }
    val ocultoAhora by rememberUpdatedState(oculto)
    val vigilar = Modifier.pointerInput(Unit) {
        awaitPointerEventScope {
            while (true) {
                val ev = awaitPointerEvent(PointerEventPass.Initial)
                if (ev.changes.any { it.pressed && !it.previousPressed }) escondidoAlTocar[0] = ocultoAhora
                toque = System.nanoTime()
            }
        }
    }
    val botonSincronizar: @Composable () -> Unit = {
        if (enLetra && l?.sincronizada == true) {
            BotonIcono(Ic.Sincronizar, "Sincronizar la letra", fondo = if (sincronizando) Color.White else Color.White.copy(alpha = 0.14f),
                color = if (sincronizando) Color.Black else A.Texto) { sincronizando = !sincronizando }
        }
    }
    val centro: @Composable (Modifier) -> Unit = { m ->
        Box(m) {
            AnimatedContent(enLetra, transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(150)) }, label = "centro") { letra ->
                if (letra) {
                    Box(Modifier.fillMaxSize()) {
                        val desfase = desfaseDe(c)
                        when {
                            s.letra is EstadoLetra.Buscando -> Vacio("Buscando la letra…")
                            l == null -> Vacio("No hay letra para esta canción")
                            else -> Lineas(l, pos, desfase, sincronizando, s.tinte, paleta, desplazable = !enPanel || !l.sincronizada) { linea ->
                                if (escondidoAlTocar[0]) return@Lineas
                                if (sincronizando) Sincronias.poner(c, pos.value - linea.t) else Mando.saltar(linea.t + desfase)
                            }
                        }
                        if (l?.sincronizada == true) {
                            val distinta = l.duracion > 0 && c.duracion > 0 && abs(l.duracion - c.duracion) > 8000
                            Avisos(c, l, desfase, sincronizando, distinta) { sincronizando = it }
                        }
                    }
                } else {
                    ListaCola(s)
                }
            }
            if (!sincronizando) BotonesLado(s, enLetra, oculto && !apaisado, enPanel)
        }
    }
    val tarjeta: @Composable () -> Unit = {
        if (enLetra) {
            Row(
                Modifier.fillMaxWidth().height(62.dp).vidrio(RoundedCornerShape(22.dp)).clickable { s.nav.vista = Vista.Cola }.padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) { SiguienteCancion(s, Modifier.weight(1f)) }
        } else {
            TarjetaAbajo(s, pos.value)
        }
    }

    Box(Modifier.fillMaxSize()) {
        if (enLetra) {
            FondoVisor(paleta, suena)
            if (Op.visVisualPos.v == "detras") {
                Visualizador(paleta, suena, Modifier.fillMaxWidth().fillMaxHeight(0.62f).align(Alignment.BottomCenter).padding(horizontal = 12.dp), detras = true)
            }
        }
        if (apaisado) {
            Row(Modifier.fillMaxSize().then(vigilar).statusBarsPadding().navigationBarsPadding().padding(top = 30.dp, bottom = 16.dp)) {
                Column(Modifier.weight(0.42f).fillMaxHeight().padding(start = 40.dp, end = 32.dp)) {
                    BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().then(s.arrastre), contentAlignment = Alignment.Center) {
                        val lado = minOf(maxWidth, maxHeight)
                        if (vinilo && enLetra) DiscoGirando(c, suena, lado)
                        else Portada(
                            c, Modifier.size(lado).shadow(30.dp, esquinas(22), ambientColor = s.tinte, spotColor = s.tinte),
                            lado = 720, forma = esquinas(22),
                        )
                    }
                    Spacer(Modifier.height(20.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f).padding(end = 10.dp)) {
                            Text(c.titulo, style = titulo(26), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(c.artista, style = cuerpo(16, A.Suave, FontWeight.Medium), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        BotonGuardar(c, Modifier.padding(end = 8.dp), fondo = Color.White.copy(alpha = 0.16f), tam = 44.dp, sinMarca = true)
                        botonSincronizar()
                        Spacer(Modifier.width(8.dp))
                        BotonCorazon(c)
                    }
                    Spacer(Modifier.height(12.dp))
                    if (enLetra && Op.visVisualPos.v == "abajo") Visualizador(paleta, suena, Modifier.fillMaxWidth().height(if (Op.visVisual.v == "nada") 0.dp else 56.dp))
                    BarraCancion(pos.value, s.estado.duracion, estilo = if (enLetra) Op.visAvance.v else "fina")
                    MandosGrandes(s.estado, tam = 56.dp)
                    Spacer(Modifier.height(12.dp))
                    tarjeta()
                }
                centro(Modifier.weight(0.58f).fillMaxHeight().padding(end = 12.dp))
            }
        } else Column(Modifier.fillMaxSize().then(vigilar)) {
            if (limpio && enLetra) Spacer(Modifier.then(s.arrastre).statusBarsPadding().fillMaxWidth().height(30.dp))
            else Row(
                Modifier.then(s.arrastre).statusBarsPadding()
                    .padding(top = if (movil) 30.dp else 28.dp, start = if (movil) 18.dp else 24.dp, end = 18.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // en el móvil de pie: en los paneles, la X (deslizar ya no cierra); a pantalla completa, volver a la portada
                if (enPanel) BotonCerrar(s, Modifier.padding(end = 12.dp))
                else if (movil) BotonIcono(
                    Ic.Reducir, "Volver a la portada", Modifier.padding(end = 12.dp), tam = 40.dp, iconoTam = 18.dp,
                    fondo = Color.White.copy(alpha = 0.1f),
                ) { s.nav.vista = Vista.Reproductor }
                val mini = if (movil) 52.dp else 60.dp
                if (vinilo && enLetra) DiscoGirando(c, suena, mini) else Portada(c, Modifier.size(mini), lado = 128, forma = esquinas(14))
                Column(Modifier.weight(1f).padding(start = if (movil) 12.dp else 16.dp)) {
                    Text(c.titulo, style = titulo(20), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(c.artista, style = cuerpo(15, A.Suave, FontWeight.Medium), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                // en el móvil, guardar está en el menú «⋯» (arriba no hay sitio)
                if (!movil) BotonGuardar(c, Modifier.padding(end = 8.dp), fondo = Color.White.copy(alpha = 0.16f), tam = 44.dp, sinMarca = true)
                if (enLetra) botonSincronizar() else BotonCorazon(c)
                if (movil) {
                    Spacer(Modifier.width(8.dp))
                    BotonIcono(Ic.Mas, "Más opciones", fondo = Color.White.copy(alpha = 0.14f)) { s.nav.menu = true }
                }
            }
            centro(Modifier.weight(1f).fillMaxWidth())
            AnimatedVisibility(
                !oculto,
                enter = expandVertically(tween(380)) + fadeIn(tween(380)),
                exit = shrinkVertically(tween(450)) + fadeOut(tween(300)),
            ) {
                Column(Modifier.padding(horizontal = 24.dp).padding(top = 6.dp)) {
                    if (enLetra && Op.visVisualPos.v == "abajo" && Op.visVisual.v != "nada") {
                        Visualizador(paleta, suena, Modifier.fillMaxWidth().height(60.dp).padding(bottom = 6.dp))
                    }
                    BarraCancion(pos.value, s.estado.duracion, estilo = if (enLetra) Op.visAvance.v else "fina")
                    Spacer(Modifier.height(4.dp))
                    MandosGrandes(s.estado, tam = 60.dp)
                    if (!enPanel) {
                        Spacer(Modifier.height(14.dp))
                        tarjeta()
                    }
                }
            }
            if (enPanel) {
                // el hueco de la cola que asoma (con los mandos escondidos, la cola se esconde y la letra baja hasta abajo)
                val barra = androidx.compose.foundation.layout.WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
                val pie by animateDpAsState(if (oculto) barra + 12.dp else s.asoma, tween(450), label = "pie")
                Spacer(Modifier.height(pie))
            } else Spacer(Modifier.navigationBarsPadding().height(12.dp))
        }
        if (enLetra) BordeLuz(paleta, suena)
        AnimatedVisibility(
            panel, if (apaisado) Modifier.align(Alignment.CenterStart) else Modifier.align(Alignment.BottomCenter),
            enter = fadeIn(tween(200)) + slideInVertically(tween(320)) { it / 3 }, exit = fadeOut(tween(180)) + slideOutVertically(tween(260)) { it / 3 },
        ) {
            PanelPersonalizar(
                if (apaisado) Modifier.statusBarsPadding().navigationBarsPadding().padding(16.dp).fillMaxWidth(0.42f).fillMaxHeight()
                else Modifier.navigationBarsPadding().padding(8.dp).fillMaxWidth().fillMaxHeight(0.6f),
                paleta = paleta, suena = suena, cancion = c,
            ) { s.nav.personalizar = false }
        }
    }
}

/** Los botones redondos de la derecha: en la letra, la cola y el corazón; en la cola, la letra, aleatorio y repetir. */
@Composable
private fun BoxScope.BotonesLado(s: Sonando, enLetra: Boolean, oculto: Boolean, enPanel: Boolean = false) {
    AnimatedVisibility(!oculto, Modifier.align(Alignment.BottomEnd), enter = fadeIn(), exit = fadeOut()) {
        Column(Modifier.padding(end = 20.dp, bottom = 6.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            val fondo = Color.White.copy(alpha = 0.16f)
            if (enLetra) {
                BotonIcono(Ic.Paleta, "Personalizar la letra", fondo = fondo) { s.nav.personalizar = true }
                if (!enPanel) BotonIcono(Ic.Arriba, "Ver la cola", fondo = fondo) { s.nav.vista = Vista.Cola }
                BotonCorazon(s.c)
            } else {
                BotonIcono(Ic.Letra, "Ver la letra", fondo = fondo) { s.nav.vista = Vista.Letra }
                val e = s.estado
                BotonIcono(Ic.Aleatorio, "Aleatorio", fondo = if (e.aleatorio) Color.White else fondo,
                    color = if (e.aleatorio) Color.Black else A.Texto) { Mando.aleatorio() }
                BotonIcono(if (e.repetir == Repetir.UNA) Ic.RepetirUna else Ic.Repetir, "Repetir",
                    fondo = if (e.repetir != Repetir.NO) Color.White else fondo,
                    color = if (e.repetir != Repetir.NO) Color.Black else A.Texto) { Mando.repetir() }
            }
        }
    }
}

// ---------------------------------------------------------------- la cola

@Composable
internal fun ListaCola(s: Sonando) {
    val siguientes = s.estado.siguientes
    val colaViva = rememberUpdatedState(siguientes)
    val alto = with(LocalDensity.current) { 74.dp.toPx() }
    var arrastrada by remember { mutableStateOf<Int?>(null) }
    var desplaz by remember { mutableFloatStateOf(0f) }
    val destino = arrastrada?.let { (it + (desplaz / alto).roundToInt()).coerceIn(0, siguientes.lastIndex) }
    LazyColumn(
        Modifier.fillMaxSize().bordesSuaves(0.02f, 0.82f),
        contentPadding = PaddingValues(start = 10.dp, end = 10.dp, bottom = 200.dp),
    ) {
        item { Text("Sonando ahora", style = titulo(22), modifier = Modifier.padding(start = 14.dp, top = 10.dp, bottom = 10.dp)) }
        item { FilaCola(s.c, sonando = true, sonandoAhora = s.estado.sonando, modifier = Modifier.menuCancion(s.c)) }
        item {
            Column(Modifier.padding(start = 14.dp, top = 22.dp, bottom = 8.dp)) {
                Text("A continuación", style = titulo(22))
                Text("Cola desde ${s.estado.desde.ifBlank { "tu música" }}", style = cuerpo(14, A.Suave), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        if (siguientes.isEmpty()) item { Vacio("Después de esta, nada más") }
        itemsIndexed(siguientes, key = { _, p -> p.first }) { k, (indice, c) ->
            val esta = arrastrada == k
            // las demás se apartan para dejar hueco a la que arrastras
            val hueco = when {
                arrastrada == null || esta || destino == null -> 0f
                k in (arrastrada!! + 1)..destino -> -alto
                k in destino until arrastrada!! -> alto
                else -> 0f
            }
            val corrido by animateFloatAsState(hueco, spring(dampingRatio = 0.8f, stiffness = 500f), label = "hueco")
            FilaCola(
                c, sonando = false, sonandoAhora = false,
                modifier = Modifier.menuCancion(c, enCola = indice).zIndex(if (esta) 1f else 0f).graphicsLayer {
                    translationY = if (esta) desplaz else corrido
                    if (esta) { scaleX = 1.03f; scaleY = 1.03f }
                }.then(if (esta) Modifier.clip(RoundedCornerShape(18.dp)).background(Color(0xFF2A2A2E)) else Modifier),
                asa = if (s.estado.aleatorio) null else Modifier.pointerInput(indice) {
                    detectDragGestures(
                        onDragStart = { arrastrada = k; desplaz = 0f },
                        onDragEnd = {
                            // se calcula al soltar (este bloque no se vuelve a crear en cada repintado)
                            val lista = colaViva.value
                            val a = arrastrada
                            val d = a?.let { (it + (desplaz / alto).roundToInt()).coerceIn(0, lista.lastIndex) }
                            if (a != null && d != null && d != a && a <= lista.lastIndex) Mando.mover(lista[a].first, lista[d].first)
                            arrastrada = null
                            desplaz = 0f
                        },
                        onDragCancel = { arrastrada = null; desplaz = 0f },
                    ) { cambio, d -> cambio.consume(); desplaz += d.y }
                },
            ) { Mando.irA(indice) }
        }
    }
}

@Composable
private fun FilaCola(c: Cancion, sonando: Boolean, sonandoAhora: Boolean, modifier: Modifier = Modifier, asa: Modifier? = null, alTocar: (() -> Unit)? = null) {
    Row(
        modifier.fillMaxWidth().height(74.dp).clip(RoundedCornerShape(20.dp))
            .background(if (sonando) Color.White.copy(alpha = 0.08f) else Color.Transparent)
            .then(if (alTocar != null) Modifier.clickable(onClick = alTocar) else Modifier).padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(52.dp)) {
            Portada(c, Modifier.fillMaxSize(), lado = 128, forma = esquinas(12))
            if (sonando) Box(Modifier.fillMaxSize().clip(RoundedCornerShape(12.dp)).background(Color(0x66000000)), contentAlignment = Alignment.Center) {
                if (sonandoAhora) Ecualizador(Modifier.size(18.dp)) else Icon(Ic.PlayR, null, Modifier.size(22.dp), tint = Color.White)
            }
        }
        Column(Modifier.weight(1f).padding(start = 14.dp, end = 8.dp)) {
            Text(c.titulo, style = cuerpo(17, A.Texto, FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Row(verticalAlignment = Alignment.CenterVertically) {
                MarcasFila(c)
                Text(c.artista, style = cuerpo(15, A.Suave), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        if (asa != null) Box(Modifier.size(44.dp).then(asa), contentAlignment = Alignment.Center) {
            Icon(Ic.Asa, "Arrastrar para mover", Modifier.size(22.dp), tint = A.Suave)
        }
    }
}

// ---------------------------------------------------------------- la letra

/** Arriba de la letra el aviso de que es de otra versión; abajo, el panel para sincronizarla. */
@Composable
internal fun BoxScope.Avisos(c: Cancion, l: Letra, desfase: Long, sincronizando: Boolean, distinta: Boolean, poner: (Boolean) -> Unit) {
    AnimatedVisibility(sincronizando, Modifier.align(Alignment.BottomCenter), enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
        PanelSincronia(c, desfase) { poner(false) }
    }
    AnimatedVisibility(!sincronizando && distinta && desfase == 0L, Modifier.align(Alignment.TopCenter), enter = fadeIn(), exit = fadeOut()) {
        AvisoVersion(l.duracion, c.duracion) { poner(true) }
    }
}

@Composable
internal fun Lineas(
    l: Letra, pos: State<Long>, desfase: Long, sincronizando: Boolean, tinte: Color, paleta: List<Color>,
    /** si se puede mover con el dedo (en los paneles del móvil, la sincronizada no: el dedo pasa de panel) */
    desplazable: Boolean = true,
    alTocar: (Linea) -> Unit,
) {
    val lista = rememberLazyListState()
    val actual by remember(l, desfase) { derivedStateOf { if (l.sincronizada) l.indice(pos.value - desfase) else -1 } }
    val profundidad = Preferencias.profundidad && !sincronizando
    // las líneas que no suenan, del color de la portada (como en Mochy)
    val color = if (Op.letraTinte.v) lerp(Color.White, tinte, 0.3f) else Color.White
    val ancha = pantalla().ancho >= 700
    val tam = Op.tamLetra.v * if (ancha) 1.2f else 1f
    val peso = pesoLetra()
    val fuente = Op.letFuente.v
    val familia = remember(fuente, peso) { familiaLetra(fuente, peso) }
    val mayus = Op.letMayusculas.v
    val base = TextStyle(
        fontFamily = familia, fontWeight = FontWeight(peso), fontSize = tam.sp, letterSpacing = Op.letEspaciado.v.em,
        lineHeight = (tam * Op.letInterlineado.v).sp,
        shadow = if (Op.letSombra.v) Shadow(Color.Black.copy(alpha = 0.6f), Offset(0f, 4f), 16f) else null,
    )
    val efecto = Op.letEfecto.v
    val cambio = Op.letCambio.v
    val cercanas = when (Op.letCercanas.v) { "cinco" -> 2; "tres" -> 1; "una" -> 0; else -> Int.MAX_VALUE }
    val alinear = Op.letAlineacion.v
    val encendido = when {
        efecto == "acento" -> lerp(tinte, Color.White, 0.15f)
        Op.letColor.v == "portada" -> lerp(tinte, Color.White, 0.35f)
        else -> Color.White
    }
    val vivos = if (Op.letColor.v == "vivos" && efecto != "acento") paleta.map { lerp(it, Color.White, 0.25f) } else null
    val modo = when (efecto) { "karaoke" -> "karaoke"; "acento", "nada" -> "nada"; else -> "letra" }
    val tiempo = when (cambio) { "golpe" -> 0; "fundido" -> 650; else -> 380 }
    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        val hueco = maxHeight * when (Op.letPosicion.v) { "arriba" -> 0.06f; "centro" -> 0.38f; else -> 0.24f }
        // el primer elemento es la intro (los puntos antes de que empiece a cantar): la línea i va en el i + 1
        LaunchedEffect(actual) {
            if (l.sincronizada) {
                if (cambio == "desliza") lista.animateScrollToItem(actual + 1) else lista.scrollToItem(actual + 1)
            }
        }
        LazyColumn(
            state = lista,
            userScrollEnabled = desplazable,
            modifier = Modifier.widthIn(max = 760.dp).fillMaxSize().bordesSuaves(0.05f, 0.9f),
            contentPadding = PaddingValues(start = 24.dp, end = 24.dp, top = if (l.sincronizada) hueco else 16.dp, bottom = maxHeight * 0.7f),
            verticalArrangement = Arrangement.spacedBy(26.dp),
        ) {
            item {
                val primera = l.lineas.firstOrNull { !it.pausa }
                // antes de la primera línea (una intro): tres puntos que se van llenando, como en Mochy
                if (l.sincronizada && actual < 0 && primera != null && primera.t > 1500) {
                    val ladoIntro = when {
                        alinear == "centro" -> Alignment.CenterHorizontally
                        alinear == "der" -> Alignment.End
                        l.dueto && primera.voz == "v2" -> Alignment.End
                        l.dueto && primera.voz == "v1000" -> Alignment.CenterHorizontally
                        else -> Alignment.Start
                    }
                    Column(Modifier.fillMaxWidth(), horizontalAlignment = ladoIntro) {
                        Puntos(true, Linea(minOf(0L, -desfase), ""), primera.t, pos, desfase, color)
                    }
                }
            }
            itemsIndexed(l.lineas) { i, linea ->
                val activa = i == actual
                val d = if (l.sincronizada) abs(i - actual) else 0
                val lado = when {
                    alinear == "centro" -> TextAlign.Center
                    alinear == "der" -> TextAlign.End
                    !l.dueto -> TextAlign.Start
                    linea.voz == "v2" -> TextAlign.End
                    linea.voz == "v1" -> TextAlign.Start
                    else -> TextAlign.Center
                }
                // «cuántas líneas se ven»: las lejanas desaparecen
                val oculta = l.sincronizada && d > cercanas && !(actual < 0 && i <= cercanas)
                val alfa by animateFloatAsState(
                    when {
                        oculta -> 0f
                        !l.sincronizada -> 0.92f
                        activa -> 1f
                        !profundidad -> 0.62f
                        d == 1 -> 0.55f
                        d == 2 -> 0.36f
                        else -> 0.24f
                    }, tween(tiempo), label = "alfa",
                )
                val nubla by animateDpAsState(if (activa || !profundidad) 0.dp else ((d - 1).coerceIn(0, 3) * 1.8f).dp, tween(tiempo), label = "nubla")
                val escala by animateFloatAsState(
                    when {
                        !l.sincronizada -> 1f
                        activa -> if (efecto == "crece") 1.07f else 1f
                        cambio == "zoom" -> 0.86f
                        else -> 0.96f
                    },
                    if (cambio == "golpe") snap() else if (cambio == "zoom") spring(dampingRatio = 0.55f, stiffness = 320f) else spring(dampingRatio = 0.8f, stiffness = 260f),
                    label = "escala",
                )
                val origen = when (lado) {
                    TextAlign.End -> TransformOrigin(1f, 0.5f)
                    TextAlign.Center -> TransformOrigin(0.5f, 0.5f)
                    else -> TransformOrigin(0f, 0.5f)
                }
                Column(
                    Modifier.fillMaxWidth()
                        .graphicsLayer { scaleX = escala; scaleY = escala; transformOrigin = origen; alpha = alfa }
                        .then(if (nubla > 0.dp) Modifier.blur(nubla, BlurredEdgeTreatment.Unbounded) else Modifier)
                        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, enabled = l.sincronizada) { alTocar(linea) },
                    horizontalAlignment = when (lado) {
                        TextAlign.End -> Alignment.End
                        TextAlign.Center -> Alignment.CenterHorizontally
                        else -> Alignment.Start
                    },
                ) {
                    val siguiente = l.lineas.getOrNull(i + 1)?.t
                    if (linea.pausa) {
                        Puntos(activa, linea, siguiente, pos, desfase, color)
                    } else {
                        val estilo = base.copy(textAlign = lado, color = if (activa) encendido else color)
                        if (activa) LineaActiva(linea, siguiente, pos, desfase, estilo, color, encendido, modo, efecto == "brillo", mayus, vivos)
                        else Text(if (mayus) linea.texto.uppercase() else linea.texto, style = estilo)
                        linea.coro?.let { coro ->
                            val estiloCoro = base.copy(fontSize = (tam * 0.64f).sp, lineHeight = (tam * 0.64f * Op.letInterlineado.v).sp,
                                textAlign = lado, color = color.copy(alpha = 0.8f))
                            val textoCoro = coro.joinToString(" ") { it.texto }
                            if (activa) CoroActivo(linea, coro, siguiente, pos, desfase, estiloCoro, color, encendido, modo, mayus)
                            else Text(if (mayus) textoCoro.uppercase() else textoCoro, style = estiloCoro, modifier = Modifier.padding(top = 6.dp))
                        }
                    }
                }
            }
        }
    }
}

/** Solo la línea que suena lee la posición a cada fotograma (las demás no se vuelven a dibujar). */
@Composable
private fun LineaActiva(linea: Linea, siguiente: Long?, pos: State<Long>, desfase: Long, estilo: TextStyle, color: Color, encendido: Color,
                        modo: String, brillo: Boolean, mayus: Boolean, vivos: List<Color>?) {
    Text(barrido(linea, siguiente, pos.value - desfase, apagado = color.copy(alpha = 0.45f), encendido = encendido, modo = modo,
        brillo = brillo, mayus = mayus, vivos = vivos), style = estilo)
}

@Composable
private fun CoroActivo(linea: Linea, coro: List<Palabra>, siguiente: Long?, pos: State<Long>, desfase: Long, estilo: TextStyle, color: Color,
                       encendido: Color, modo: String, mayus: Boolean) {
    Text(
        barrido(linea, siguiente, pos.value - desfase, palabras = coro, texto = coro.joinToString(" ") { it.texto }, apagado = color.copy(alpha = 0.35f),
            encendido = encendido, modo = modo, brillo = false, mayus = mayus),
        style = estilo, modifier = Modifier.padding(top = 6.dp),
    )
}

/** Una pausa (intro, solo): tres puntos que se van llenando hasta que vuelve la voz, latiendo despacio. */
@Composable
private fun Puntos(activa: Boolean, linea: Linea, siguiente: Long?, pos: State<Long>, desfase: Long, color: Color) {
    if (!activa) {
        Text("• • •", style = titulo(30, color))
        return
    }
    val latido by rememberInfiniteTransition(label = "latido").animateFloat(
        0.9f, 1.1f, infiniteRepeatable(tween(900, easing = EaseInOutSine), RepeatMode.Reverse), label = "latido",
    )
    val p = (((pos.value - desfase) - linea.t).toFloat() / ((siguiente ?: (linea.t + 4000)) - linea.t).coerceAtLeast(1)).coerceIn(0f, 1f)
    Row(Modifier.padding(vertical = 8.dp).graphicsLayer { scaleX = latido; scaleY = latido }, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        for (k in 0..2) {
            val f = (p * 3 - k).coerceIn(0f, 1f)
            Box(Modifier.size(13.dp).clip(CircleShape).background(lerp(color.copy(alpha = 0.35f), Color.White, f)))
        }
    }
}

@Composable
private fun PanelSincronia(c: Cancion, desfase: Long, alListo: () -> Unit) {
    Column(
        Modifier.padding(horizontal = 16.dp, vertical = 6.dp).fillMaxWidth().clip(RoundedCornerShape(24.dp))
            .background(Color(0xFA1C1C1F)).padding(16.dp)
    ) {
        Text("Sincronizar la letra", style = titulo(18))
        Text("Toca una línea justo cuando empiece a sonar. Se guarda para esta canción.", style = cuerpo(13, A.Suave),
            modifier = Modifier.padding(top = 2.dp))
        Row(Modifier.padding(top = 12.dp).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Pastilla("−0,5 s", false) { Sincronias.poner(c, desfase - 500) }
            Text(
                if (desfase == 0L) "Sin ajustar" else "Letra " + "%+.1f s".format(desfase / 1000f).replace('.', ','),
                style = cuerpo(15, A.Texto, FontWeight.SemiBold), textAlign = TextAlign.Center, modifier = Modifier.weight(1f),
            )
            Pastilla("+0,5 s", false) { Sincronias.poner(c, desfase + 500) }
        }
        Row(Modifier.padding(top = 10.dp).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Pastilla("Restablecer", false) { Sincronias.poner(c, 0) }
            Spacer(Modifier.weight(1f))
            Pastilla("Listo", true) { alListo() }
        }
    }
}

/** Cuando la letra es de otra versión (dura distinto que tu archivo): avisa y ofrece sincronizarla. */
@Composable
private fun AvisoVersion(dLetra: Long, dCancion: Long, alTocar: () -> Unit) {
    Row(
        Modifier.padding(horizontal = 16.dp, vertical = 6.dp).fillMaxWidth().clip(RoundedCornerShape(20.dp))
            .background(Color(0xE61C1C1F)).clickable(onClick = alTocar).padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Ic.Sincronizar, null, Modifier.size(20.dp), tint = A.Amarillo)
        Text(
            "Esta letra es de la versión de ${tiempo(dLetra)} y la tuya dura ${tiempo(dCancion)}. Si no va a tiempo, toca aquí para sincronizarla.",
            style = cuerpo(13, A.Texto), modifier = Modifier.padding(start = 12.dp),
        )
    }
}
