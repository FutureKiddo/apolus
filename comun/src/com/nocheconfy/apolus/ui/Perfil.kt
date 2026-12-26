// El perfil (0.18): el de cada amigo y el tuyo («Tú»), como «Perfil con banner» de la variación «Color de portada».
//  · Arriba, un banner con su color: un fondo oscuro de su tono y dos círculos de luz que se salen por los bordes. Su
//    foto (o sus iniciales) va montada encima con un aro negro y, a su derecha, la pastilla «Amigos». Debajo, su nombre
//    en grande y una línea: desde cuándo sois amigos y cuántas listas tiene (cuánto escucha es solo suyo).
//  · Lo que suena ahora (con «Escuchar»), sus listas en tarjetas (las de dibujo, con su dibujo en un círculo de
//    cristal) y «Lo que más escucha» con tres pestañas: canciones, álbumes y artistas.
//  · La página se tiñe de su color por arriba (el tinte se va al bajar) y los botones también llevan su color.
// Sus listas y sus discos se abren en su propia página y se ponen con lo tuyo o de internet: la primera al momento y
// las demás detrás, en su orden, según se van encontrando.
package com.nocheconfy.apolus.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.nocheconfy.apolus.amigos.Amigo
import com.nocheconfy.apolus.amigos.Amigos
import com.nocheconfy.apolus.amigos.ArtistaAmigo
import com.nocheconfy.apolus.amigos.Banners
import com.nocheconfy.apolus.amigos.ListaAmigo
import com.nocheconfy.apolus.amigos.PerfilAmigo
import com.nocheconfy.apolus.amigos.Pista
import com.nocheconfy.apolus.amigos.Sonando
import com.nocheconfy.apolus.datos.Biblioteca
import com.nocheconfy.apolus.datos.Portadas
import com.nocheconfy.apolus.musica.EstadoMusica
import com.nocheconfy.apolus.musica.Mando
import com.nocheconfy.apolus.plataforma.Dispositivo
import com.nocheconfy.apolus.red.Red
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Calendar

// ---------------------------------------------------------------- piezas del perfil

/** El color vivo de alguien (su banner, el tinte de su página); [colorAmigo] es el apagado de sus iniciales. */
fun colorVivo(tono: Int): Color = Color.hsl((((tono % 360) + 360) % 360).toFloat(), 0.57f, 0.43f)

/** Sube lo de debajo [cuanto] (un margen negativo): la foto montada sobre el borde del banner. */
fun Modifier.subir(cuanto: Dp): Modifier = layout { medible, limites ->
    val p = medible.measure(limites)
    val s = cuanto.roundToPx()
    layout(p.width, (p.height - s).coerceAtLeast(0)) { p.place(0, -s) }
}

/**
 * El banner de un perfil: un fondo oscuro de un tono vecino al suyo y dos círculos de luz que se salen por los bordes,
 * el suyo abajo a la izquierda y otro (su tono girado) arriba a la derecha. Los círculos van con el alto: en el PC,
 * más ancho, no se hinchan.
 */
@Composable
fun BannerPerfil(tono: Int, modifier: Modifier = Modifier) {
    val h = (((tono % 360) + 360) % 360).toFloat()
    val suyo = Color.hsl(h, 0.57f, 0.43f)
    // el otro círculo y el fondo, girando hacia el azul o el violeta (con los tonos cálidos, al revés: si no, saldrían
    // verde lima y verde oliva)
    val giro = if (h in 120f..300f) 1f else -1f
    fun tono(g: Float) = ((h + giro * g) % 360f + 360f) % 360f
    val vecino = Color.hsl(tono(if (giro > 0) 71f else 55f), 0.66f, 0.52f)
    val fondoA = Color.hsl(tono(40f), 0.61f, 0.14f)
    val fondoB = Color.hsl(tono(54f), 0.52f, 0.17f)
    Spacer(
        modifier.clipToBounds().drawWithCache {
            val w = size.width
            val alto = size.height
            val fondo = Brush.linearGradient(listOf(fondoA, fondoB), start = Offset(0f, 0f), end = Offset(w, alto * 0.6f))
            onDrawBehind {
                drawRect(fondo)
                drawCircle(suyo, alto * 0.85f, Offset(w * 0.18f, alto * 1.3f))
                drawCircle(vecino, alto * 1.03f, Offset(w * 0.88f, -alto * 0.2f))
                drawCircle(Color.White.copy(alpha = 0.08f), alto * 0.59f, Offset(w * 0.6f, alto * 1.2f))
            }
        }
    )
}

/** El banner con foto de [id] (versión [v]) si tiene: de memoria al momento; si no, de lo guardado o del servidor. */
@Composable
fun rememberBanner(id: String?, v: Long?): ImageBitmap? {
    val img by produceState(if (id != null && v != null) Banners.enMemoria(id, v) else null, id, v) {
        value = if (id != null && v != null) Banners.cargar(id, v) else null
    }
    return img
}

/** El color de un perfil: el de la foto de su banner si tiene; si no, su tono. */
@Composable
fun rememberColorPerfil(tono: Int, id: String?, banner: Long?): Color {
    val img = rememberBanner(id, banner)
    val deFoto by produceState<Color?>(null, img) { value = img?.let { Color(Portadas.colorDeImagen("banner-$id-$banner", it)) } }
    val c by animateColorAsState(deFoto?.let { luzDe(it) } ?: colorVivo(tono), tween(700), label = "colorPerfil")
    return c
}

/**
 * El fondo del banner: la foto de su banner (versión [banner]) si tiene, con un velo arriba para los botones y otro
 * abajo para la foto montada; si no (o mientras llega), el de su color ([BannerPerfil]). [foto]: una ya cargada (la
 * vista previa al encuadrarlo).
 */
@Composable
fun FondoPerfil(tono: Int, id: String?, banner: Long?, modifier: Modifier = Modifier, foto: ImageBitmap? = null) {
    val cargada = rememberBanner(id, banner)
    val img = foto ?: cargada
    // la última que hubo, para que al quitarla se vaya apagando en vez de desaparecer de golpe
    var ultima by remember { mutableStateOf<ImageBitmap?>(null) }
    if (img != null) ultima = img
    val alfa by animateFloatAsState(if (img != null) 1f else 0f, tween(if (img != null) 450 else 300), label = "banner")
    Box(modifier.clipToBounds()) {
        BannerPerfil(tono, Modifier.matchParentSize())
        val mostrada = img ?: ultima
        if (mostrada != null && alfa > 0f) {
            Image(mostrada, null, Modifier.matchParentSize().graphicsLayer { alpha = alfa }, contentScale = ContentScale.Crop,
                filterQuality = FilterQuality.High)
            Spacer(
                Modifier.matchParentSize().graphicsLayer { alpha = alfa }.background(
                    Brush.verticalGradient(0f to Color.Black.copy(alpha = 0.42f), 0.38f to Color.Transparent, 0.7f to Color.Transparent,
                        1f to Color.Black.copy(alpha = 0.38f))
                )
            )
        }
    }
}

/**
 * La cabecera de un perfil: el banner de [tono] o su foto de banner ([banner]; con Volver a la izquierda y lo de [arriba] a la derecha), la foto
 * montada sobre su borde de abajo con [pastilla] a su derecha, el nombre en grande y [linea] debajo. [alFoto]: la foto
 * se puede tocar (la tuya, para cambiarla: lleva una camarita).
 */
@Composable
fun CabeceraPerfil(
    nombre: String, tono: Int, id: String?, foto: Long?, linea: String, nav: Navegacion,
    arriba: @Composable RowScope.() -> Unit = {}, pastilla: @Composable () -> Unit = {}, alFoto: (() -> Unit)? = null,
    banner: Long? = null,
) {
    val ancha = LocalEscritorio.current
    Column(Modifier.fillMaxWidth()) {
        Box(Modifier.fillMaxWidth()) {
            // el banner se apaga por abajo y deja ver el tinte de la página (sin la raya de donde acababa)
            FondoPerfil(
                tono, id, banner,
                Modifier.matchParentSize()
                    .graphicsLayer(compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen)
                    .drawWithContent {
                        drawContent()
                        drawRect(
                            Brush.verticalGradient(0f to Color.Black, 0.5f to Color.Black, 0.8f to Color.Black.copy(alpha = 0.55f), 1f to Color.Transparent),
                            blendMode = androidx.compose.ui.graphics.BlendMode.DstIn,
                        )
                    },
            )
            Spacer(Modifier.statusBarsPadding().height(if (ancha) 190.dp else 150.dp))
            Row(
                Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (nav.pila.isNotEmpty()) BotonIcono(Ic.Atras, "Volver", tam = 42.dp, fondo = Color.Black.copy(alpha = 0.35f)) {
                    nav.pila.removeAt(nav.pila.lastIndex)
                }
                Spacer(Modifier.weight(1f))
                arriba()
            }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp).subir(52.dp), verticalAlignment = Alignment.Bottom) {
            Box(if (alFoto != null) Modifier.pulsable(hundir = 0.95f, alTocar = alFoto) else Modifier) {
                Box(Modifier.size(104.dp).clip(CircleShape).background(Color.Black), contentAlignment = Alignment.Center) {
                    AvatarAmigo(nombre, tono, 96.dp, id = id, foto = foto)
                }
                if (alFoto != null) Box(
                    Modifier.align(Alignment.BottomEnd).size(30.dp).clip(CircleShape).background(Color.White)
                        .border(3.dp, Color.Black, CircleShape),
                    contentAlignment = Alignment.Center,
                ) { Icon(Ic.Camara, "Cambiar tu foto", Modifier.size(14.dp), tint = Color.Black) }
            }
            Spacer(Modifier.weight(1f))
            Box(Modifier.padding(bottom = 4.dp)) { pastilla() }
        }
        Text(
            nombre, style = titulo(if (nombre.length <= 14) 32 else 26), maxLines = 2, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = 18.dp, end = 18.dp, top = 10.dp),
        )
        if (linea.isNotEmpty()) Text(
            linea, style = cuerpo(13, A.Suave), maxLines = 2, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = 18.dp, end = 18.dp, top = 2.dp),
        )
    }
}

/** La pastilla de cristal a la derecha de la foto («Amigos»). */
@Composable
fun PastillaPerfil(texto: String, icono: ImageVector, alTocar: () -> Unit) {
    Row(
        Modifier.height(40.dp).pulsable(hundir = 0.95f, alTocar = alTocar).clip(CircleShape).background(Color.White.copy(alpha = 0.12f))
            .padding(horizontal = 18.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(icono, null, Modifier.size(18.dp), tint = A.Texto)
        Text(texto, style = cuerpo(15, A.Texto, FontWeight.SemiBold))
    }
}

/** El tinte de su color arriba de la página, que se va con lo de arriba al bajar (no se repinta nada al hacerlo). */
@Composable
fun TintePerfil(color: Color, estado: androidx.compose.foundation.lazy.LazyListState) {
    Box(
        Modifier.fillMaxWidth().height(560.dp).graphicsLayer {
            val arriba = estado.firstVisibleItemIndex == 0
            translationY = if (arriba) -estado.firstVisibleItemScrollOffset.toFloat() else 0f
            alpha = if (arriba) 1f else 0f
        }.background(veloTinte(color))
    )
}

private val MESES = listOf("enero", "febrero", "marzo", "abril", "mayo", "junio", "julio", "agosto", "septiembre", "octubre", "noviembre", "diciembre")

/** «marzo» (si es de este año) o «marzo de 2025». */
fun mesDe(ms: Long): String {
    val c = Calendar.getInstance().apply { timeInMillis = ms }
    val mes = MESES[c.get(Calendar.MONTH)]
    return if (c.get(Calendar.YEAR) == Calendar.getInstance().get(Calendar.YEAR)) mes else "$mes de ${c.get(Calendar.YEAR)}"
}

/** «47 h» o «35 min». */
fun tiempoCorto(ms: Long): String {
    val min = ms / 60_000
    return if (min >= 60) "${min / 60} h" else "$min min"
}

/** El título de una parte del perfil, con «Ver todo» a la derecha si se puede. */
@Composable
fun TituloSeccion(texto: String, modifier: Modifier = Modifier, alVerTodo: (() -> Unit)? = null) {
    Row(modifier.fillMaxWidth().padding(horizontal = 18.dp), verticalAlignment = Alignment.Bottom) {
        Text(texto, style = titulo(22), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        if (alVerTodo != null) Text(
            "Ver todo", style = cuerpo(13, A.Suave, FontWeight.SemiBold),
            modifier = Modifier.clip(CircleShape).clickable(onClick = alVerTodo).padding(horizontal = 6.dp, vertical = 2.dp),
        )
    }
}

/** Una lista en tarjeta: su imagen (124 de lado; [lado] null: todo el ancho), su nombre y cuántas canciones tiene. */
@Composable
fun TarjetaLista(nombre: String, detalle: String, imagen: @Composable (Modifier) -> Unit, lado: Dp? = 124.dp, alTocar: () -> Unit) {
    Column((if (lado != null) Modifier.width(lado) else Modifier.fillMaxWidth()).entrada().pulsable(hundir = 0.96f, crecer = 1.025f, alTocar = alTocar)) {
        imagen(if (lado != null) Modifier.size(lado) else Modifier.fillMaxWidth().aspectRatio(1f))
        Text(nombre, style = cuerpo(14, A.Texto, FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 6.dp))
        Text(detalle, style = cuerpo(12, A.Suave), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/**
 * Una lista con dibujo, en tarjeta: su color en degradado (hacia un tono vecino más claro) con rayas finas en diagonal
 * y su dibujo en un círculo de cristal abajo a la izquierda.
 */
@Composable
fun DibujoTarjeta(valor: String, modifier: Modifier, forma: Shape = esquinas(14)) {
    val partes = valor.split(':')
    val color = partes.getOrNull(2)?.toLongOrNull(16)?.let { Color(it.toInt()) } ?: COLORES_DIBUJO[0]
    val icono = DIBUJOS.firstOrNull { it.first == partes.getOrNull(1) }?.second ?: Ic.Nota
    BoxWithConstraints(
        modifier.clip(forma).drawWithCache {
            val fondo = Brush.linearGradient(listOf(color, luzDe(color, 26f)), start = Offset.Zero, end = Offset(size.width, size.height))
            val paso = 10.dp.toPx()
            val raya = Color.Black.copy(alpha = 0.13f)
            onDrawBehind {
                drawRect(fondo)
                var d = paso / 2f
                while (d * 1.4142f <= size.width + size.height + paso) {
                    val s = d * 1.4142f
                    drawLine(raya, Offset(s, 0f), Offset(0f, s), strokeWidth = paso)
                    d += paso * 2
                }
            }
        }
    ) {
        val lado = minOf(maxWidth, maxHeight)
        Box(
            Modifier.align(Alignment.BottomStart).padding(lado * 0.08f).size(lado * 0.32f).clip(CircleShape).background(Color.Black.copy(alpha = 0.45f)),
            contentAlignment = Alignment.Center,
        ) { Icon(icono, null, Modifier.size(lado * 0.16f), tint = Color.White) }
    }
}

/** Las portadas de las cuatro primeras, en cuadrícula (si hay menos, la primera). */
@Composable
fun MosaicoPistas(pistas: List<Pista>, modifier: Modifier, forma: Shape) {
    if (pistas.size < 4) {
        PortadaPista(pistas.firstOrNull() ?: Pista("", ""), modifier, lado = 320, forma = forma)
        return
    }
    Column(modifier.clip(forma)) {
        for (fila in 0 until 2) Row(Modifier.weight(1f).fillMaxWidth()) {
            for (col in 0 until 2) PortadaPista(pistas[fila * 2 + col], Modifier.weight(1f).fillMaxHeight(), lado = 160, forma = RectangleShape)
        }
    }
}

/** El icono de una lista de un amigo: su dibujo ([tarjeta]: el de las tarjetas, con su círculo), su carátula o el mosaico. */
@Composable
fun IconoListaAmigo(l: ListaAmigo, modifier: Modifier, forma: Shape = esquinas(14), tarjeta: Boolean = true) {
    val i = l.icono
    when {
        i != null && i.startsWith("dibujo:") -> if (tarjeta) DibujoTarjeta(i, modifier, forma) else ImagenAspecto(i, modifier, forma)
        i != null && i.startsWith("url:") -> ImagenAspecto(i, modifier, forma, lado = 320)
        else -> MosaicoPistas(l.pistas, modifier, forma)
    }
}

/** La foto de un artista: la que manda quien la enseña o, si no, la portada de algo suyo que tengas tú. */
@Composable
fun FotoArtista(nombre: String, url: String?, modifier: Modifier) {
    if (url != null) {
        PortadaUrl(url, modifier, lado = 128, forma = CircleShape, semilla = nombre.hashCode().toLong())
        return
    }
    val tuya = remember(nombre) { Biblioteca.canciones.value.firstOrNull { it.artistaPrincipal.equals(nombre, ignoreCase = true) } }
    if (tuya != null) Portada(tuya, modifier, lado = 128, forma = CircleShape)
    else Box(modifier.clip(CircleShape).background(degradado(nombre.hashCode().toLong())), contentAlignment = Alignment.Center) {
        Text(nombre.take(1).uppercase(), style = titulo(18))
    }
}

// ---------------------------------------------------------------- «Lo que más escucha»

/** Una fila de «Lo que más escucha»: su imagen, su nombre, lo de debajo, lo de la derecha y qué hacer al tocarla. */
class Destacada(
    val titulo: String, val debajo: String, val derecha: String, val imagen: @Composable (Modifier) -> Unit, val alTocar: () -> Unit,
)

/**
 * «Lo que más escucha»: el título, las pestañas que tengan algo ([elegida], la que se ve) y sus filas (5; con
 * [todas], todas).
 */
fun LazyListScope.loQueMas(
    titulo: String, pestanas: List<Pair<String, List<Destacada>>>, elegida: Int, alElegir: (Int) -> Unit, todas: Boolean, alVerTodas: () -> Unit,
) {
    val validas = pestanas.filter { it.second.isNotEmpty() }
    if (validas.isEmpty()) return
    val i = elegida.coerceIn(0, validas.lastIndex)
    item(key = "mas-titulo") { TituloSeccion(titulo, Modifier.padding(top = 26.dp)) }
    item(key = "mas-pestanas") {
        Row(Modifier.padding(start = 18.dp, end = 18.dp, top = 12.dp, bottom = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            validas.forEachIndexed { k, (nombre, _) -> Pastilla(nombre, k == i) { alElegir(k) } }
        }
    }
    val filas = validas[i].second
    itemsIndexed(if (todas) filas else filas.take(5), key = { n, _ -> "mas-${validas[i].first}-$n" }) { n, f -> FilaDestacada(n + 1, f) }
    if (filas.size > 5) item(key = "mas-ver") {
        Text(
            if (todas) "Ver menos" else "Ver ${filas.size - 5} más", style = cuerpo(14, A.Suave, FontWeight.SemiBold),
            modifier = Modifier.padding(start = 12.dp, top = 4.dp).clip(CircleShape).clickable(onClick = alVerTodas).padding(horizontal = 10.dp, vertical = 8.dp),
        )
    }
}

@Composable
private fun FilaDestacada(numero: Int, f: Destacada) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = f.alTocar).padding(horizontal = 18.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("$numero", style = cuerpo(15, A.Tenue, FontWeight.SemiBold), textAlign = TextAlign.Center, modifier = Modifier.width(20.dp))
        f.imagen(Modifier.padding(start = 12.dp).size(44.dp))
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(f.titulo, style = cuerpo(15, A.Texto, FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (f.debajo.isNotEmpty()) Text(f.debajo, style = cuerpo(13, A.Suave), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (f.derecha.isNotEmpty()) Text(f.derecha, style = cuerpo(13, A.Tenue))
    }
}

// ---------------------------------------------------------------- poner lo de un amigo

/** Lo de llenar la cola con una lista de un amigo sigue aunque cierres su página. */
private val alcanceListas = CoroutineScope(SupervisorJob() + Dispatchers.Main)
private var llenando: Job? = null

/**
 * Pone una lista (o un disco) de un amigo desde [i]: la primera en cuanto se encuentra (la tuya, su vídeo o buscándola)
 * con las que vienen detrás y ya se pueden poner sin buscar; las demás se van añadiendo al final, en su orden, según se
 * encuentran. Si pones otra cosa, deja de añadir.
 */
fun escucharLista(pistas: List<Pista>, i: Int, nombre: String) {
    if (pistas.isEmpty()) return
    llenando?.cancel()
    llenando = alcanceListas.launch {
        val p = pistas[i.coerceIn(pistas.indices)]
        val primera = Amigos.cancionDe(p)
        if (primera == null) {
            Avisos.decir(if (Red.disponible) "No se ha encontrado «${p.titulo}»" else "No tienes «${p.titulo}» en tu ${Dispositivo.nombre}")
            return@launch
        }
        val detras = pistas.drop(i + 1)
        val deUna = detras.takeWhile { Amigos.local(it) != null || it.video != null }
        Mando.tocar(listOf(primera) + deUna.mapNotNull { Amigos.local(it) ?: Amigos.cancionDe(it) }, 0, nombre = nombre)
        for (q in detras.drop(deUna.size).take(120)) {
            val c = Amigos.cancionDe(q) ?: continue
            if (Mando.desdeActual() != nombre) return@launch
            Mando.alFinal(c)
        }
    }
}

// ---------------------------------------------------------------- el perfil de un amigo

/** Para las capturas: la pestaña de «Lo que más escucha» que sale al abrir un perfil. */
object PestanaAlAbrir {
    var n = 0
}

/**
 * El perfil de un amigo o el tuyo (0.20: «Así te ven tus amigos», con lo que les llega del servidor; tu nombre, tu foto
 * y tu color, los de aquí, que son los de ahora).
 */
@Composable
fun AmigoPantalla(p: Pagina.Amigo, nav: Navegacion, estado: EstadoMusica) {
    val lista by Amigos.lista.collectAsState()
    val perfiles by Amigos.perfiles.collectAsState()
    val yo by Amigos.perfil.collectAsState()
    val alcance = rememberCoroutineScope()
    SeguirAmigos()
    // su perfil entero (sus listas, sus discos…): lo guardado al momento y, mientras se mira, del servidor cada 2 minutos
    LaunchedEffect(p.id) {
        Amigos.perfilGuardado(p.id)
        while (true) {
            runCatching { Amigos.cargarPerfil(p.id) }
            delay(120_000)
        }
    }
    val perfil = perfiles[p.id]
    val mio = yo?.takeIf { it.id == p.id }
    val a = lista.amigos.firstOrNull { it.id == p.id } ?: mio?.let { m ->
        perfil?.amigo?.copy(nombre = m.nombre, color = m.color, foto = m.foto, compartir = m.compartir, banner = m.banner)
            ?: Amigo(m.id, m.nombre, m.color, m.compartir, System.currentTimeMillis(), null, null, m.foto, m.banner)
    }
    val esYo = mio != null
    val ahora = lista.ahora()
    var menu by remember { mutableStateOf(false) }
    var quitar by remember { mutableStateOf(false) }
    var pestana by rememberSaveable(p.id) { mutableStateOf(PestanaAlAbrir.n) }
    var todas by rememberSaveable(p.id) { mutableStateOf(false) }
    val tono = a?.color ?: perfil?.amigo?.color ?: 0
    val banner = a?.banner ?: perfil?.amigo?.banner
    val color = rememberColorPerfil(tono, p.id, banner)
    val desplazado = rememberLazyListState()
    CompositionLocalProvider(LocalAcento provides luzDe(color)) {
        Box(Modifier.fillMaxSize()) {
            TintePerfil(color, desplazado)
            LazyColumn(Modifier.fillMaxSize().anchoLectura(860.dp), state = desplazado, contentPadding = PaddingValues(bottom = RellenoAbajo)) {
                item(key = "cabecera") {
                    CabeceraPerfil(
                        a?.nombre ?: perfil?.amigo?.nombre.orEmpty(), tono, p.id, a?.foto ?: perfil?.amigo?.foto,
                        if (a != null) lineaPerfil(a, perfil, ahora, esYo) else "", nav,
                        arriba = {
                            if (a != null && !esYo) BotonIcono(Ic.Mas, "Más opciones", tam = 42.dp, fondo = Color.Black.copy(alpha = 0.35f)) { menu = true }
                        },
                        pastilla = {
                            if (esYo) PastillaPerfil("Editar perfil", Ic.Pincel) { nav.abrir(Pagina.EditarPerfil) }
                            else if (a != null) PastillaPerfil("Amigos", Ic.Amigos) { menu = true }
                        },
                        banner = banner,
                    )
                }
                if (a == null) {
                    item { Vacio("Ya no está en tus amigos") }
                    return@LazyColumn
                }
                if (esYo) item(key = "asi") {
                    Row(
                        Modifier.padding(start = 18.dp, end = 18.dp, top = 16.dp).fillMaxWidth().vidrio(RoundedCornerShape(20.dp))
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Ic.Ojo, null, Modifier.size(20.dp), tint = A.Celeste)
                        Text(
                            if (a.compartir) "Así ven tu perfil tus amigos. Se pone al día solo, cada poco." else "Así te ven tus amigos: solo tu nombre y tu foto.",
                            style = cuerpo(13, A.Suave), modifier = Modifier.padding(start = 12.dp),
                        )
                    }
                }
                if (!a.compartir) item(key = "nocomparte") {
                    Column(Modifier.padding(start = 18.dp, end = 18.dp, top = 18.dp).fillMaxWidth().vidrio(RoundedCornerShape(22.dp)).padding(20.dp)) {
                        if (esYo) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("No compartes lo que escuchas", style = titulo(20), modifier = Modifier.weight(1f).padding(end = 12.dp))
                                Interruptor(false) { si ->
                                    alcance.launch { runCatching { Amigos.cambiarCompartir(si) }.onFailure { Avisos.decir(it.message ?: "No se ha podido") } }
                                }
                            }
                            Text("Enciéndelo y verán lo que suena, tus listas y lo que más escuchas.", style = cuerpo(14, A.Suave),
                                modifier = Modifier.padding(top = 6.dp))
                        } else {
                            Text("No comparte lo que escucha", style = titulo(20))
                            Text("${a.nombre} lo tiene apagado. Si lo enciende, verás aquí sus listas y lo que más escucha.", style = cuerpo(14, A.Suave),
                                modifier = Modifier.padding(top = 6.dp))
                        }
                    }
                }
                a.sonando?.takeIf { a.compartir }?.let { s ->
                    item(key = "ahora") { TarjetaAhora(a, s, ahora, alcance, Modifier.padding(start = 18.dp, end = 18.dp, top = 16.dp)) }
                }
                if (!a.compartir) return@LazyColumn
                val e = perfil?.estante
                val r = a.resumen
                if (e != null && e.listas.isNotEmpty()) item(key = "listas") {
                    Column(Modifier.padding(top = 24.dp)) {
                        TituloSeccion(if (esYo) "Tus listas" else "Sus listas", alVerTodo = if (e.listas.size > 2) ({ nav.abrir(Pagina.ListasDeAmigo(a.id)) }) else null)
                        LazyRow(
                            Modifier.padding(top = 12.dp), contentPadding = PaddingValues(horizontal = 18.dp), horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            items(e.listas, key = { it.clave }) { l ->
                                TarjetaLista(l.nombre, cuantas(l.total), { m -> IconoListaAmigo(l, m) }) { nav.abrir(Pagina.ListaDeAmigo(a.nombre, lista = l)) }
                            }
                        }
                    }
                }
                val canciones = e?.canciones?.takeIf { it.isNotEmpty() } ?: r?.canciones.orEmpty()
                val artistas = e?.artistas?.takeIf { it.isNotEmpty() } ?: r?.artistas.orEmpty().map { (n, ms) -> ArtistaAmigo(n, ms, null) }
                loQueMas(
                    if (esYo) "Lo que más escuchas" else "Lo que más escucha",
                    listOf(
                        "Canciones" to canciones.mapIndexed { i, c ->
                            Destacada(c.titulo, c.artista, if (c.veces > 0) "${c.veces}" else "", { m -> PortadaPista(c, m, lado = 128, forma = esquinas(14)) }) {
                                escuchar(alcance, canciones, i, "Lo que más pone ${a.nombre}")
                            }
                        },
                        "Álbumes" to e?.discos.orEmpty().map { d ->
                            Destacada(d.titulo, d.artista, if (d.veces > 0) "${d.veces}" else "", { m ->
                                PortadaPista(d.pistas.firstOrNull() ?: Pista(d.titulo, d.artista, portada = d.portada), m, lado = 128, forma = esquinas(14))
                            }) { nav.abrir(Pagina.ListaDeAmigo(a.nombre, disco = d)) }
                        },
                        "Artistas" to artistas.map { x ->
                            Destacada(x.nombre, if (x.ms > 0) tiempoCorto(x.ms) else "Artista", "", { m -> FotoArtista(x.nombre, x.portada, m) }) {
                                abrirArtistaPorNombre(nav, x.nombre)
                            }
                        },
                    ),
                    pestana, { pestana = it; todas = false }, todas, { todas = !todas },
                )
                if (r != null && r.recientes.isNotEmpty()) {
                    item(key = "ultimo") {
                        TituloSeccion(if (esYo) "Lo último que has escuchado" else "Lo último que ha escuchado", Modifier.padding(top = 26.dp, bottom = 6.dp))
                    }
                    itemsIndexed(r.recientes, key = { i, _ -> "r-$i" }) { i, c ->
                        FilaPista(c, estado, derecha = haceCuanto(c.cuando, System.currentTimeMillis()), modifier = Modifier.padding(horizontal = 14.dp)) {
                            escuchar(alcance, r.recientes, i, "Lo último de ${a.nombre}")
                        }
                    }
                }
            }
        }
    }
    if (menu && a != null && !esYo) Dialog(onDismissRequest = { menu = false }) {
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(30.dp)).background(Color(0xFF1E1E21)).padding(8.dp)) {
            Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                AvatarAmigo(a.nombre, a.color, 46.dp, id = a.id, foto = a.foto)
                Column(Modifier.padding(start = 12.dp)) {
                    Text(a.nombre, style = titulo(20), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(perfil?.desde?.let { "Amigos desde ${mesDe(it)}" } ?: "Activo ${haceCuanto(a.visto, ahora)}", style = cuerpo(13, A.Suave))
                }
            }
            FilaAccion(Ic.Cerrar, A.Rosa, "Quitar de tus amigos", "Dejáis de ver lo que escucha el otro") { menu = false; quitar = true }
        }
    }
    if (quitar && a != null) Confirmar(
        "¿Quitar a ${a.nombre}?", "Dejáis de ver lo que escucha el otro. Podéis volver a añadiros con el código.", "Quitar",
        { quitar = false },
    ) {
        quitar = false
        alcance.launch {
            runCatching { Amigos.quitar(a.id) }.onSuccess { if (nav.pila.isNotEmpty()) nav.pila.removeAt(nav.pila.lastIndex) }
                .onFailure { Avisos.decir(it.message ?: "No se ha podido") }
        }
    }
}

/**
 * La línea de debajo de su nombre: desde cuándo sois amigos y cuántas listas tiene (cuánto ha escuchado es solo suyo,
 * desde la 0.25). [esYo]: la tuya, tal como la ven («Así te ven tus amigos»).
 */
private fun lineaPerfil(a: Amigo, perfil: PerfilAmigo?, ahora: Long, esYo: Boolean = false): String = buildList {
    if (esYo) add("Tu perfil")
    else perfil?.desde?.let { add("Amigos desde ${mesDe(it)}") }
    if (a.compartir) {
        perfil?.estante?.listas?.size?.takeIf { it > 0 }?.let { add(if (it == 1) "1 lista" else "$it listas") }
    }
    if (size < 2 && !esYo) add("Activo ${haceCuanto(a.visto, ahora)}")
}.joinToString(" · ")

/** Lo que suena (o lo último que sonó), en una tarjeta con «Escuchar». */
@Composable
private fun TarjetaAhora(a: Amigo, s: Sonando, ahora: Long, alcance: CoroutineScope, modifier: Modifier = Modifier) {
    val vivo = s.vivo(ahora)
    Row(
        modifier.fillMaxWidth().entrada().vidrio(RoundedCornerShape(22.dp)).padding(start = 10.dp, end = 10.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PortadaPista(s.pista, Modifier.size(46.dp), lado = 160, forma = esquinas(14))
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (vivo) Ecualizador(Modifier.size(width = 13.dp, height = 10.dp), A.Verde)
                Text(
                    when {
                        vivo -> "AHORA"
                        s.pausa && ahora - s.en < 30 * 60_000 -> "EN PAUSA"
                        else -> "LO ÚLTIMO · ${haceCuanto(s.en, ahora).uppercase()}"
                    },
                    style = cuerpo(10, if (vivo) A.Verde else A.Suave, FontWeight.Bold), letterSpacing = 1.4.sp,
                    modifier = Modifier.padding(start = if (vivo) 6.dp else 0.dp),
                )
            }
            Text(
                buildAnnotatedString {
                    withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) { append(s.pista.titulo) }
                    withStyle(SpanStyle(color = A.Suave)) { append(" · ${s.pista.artista}") }
                },
                style = cuerpo(15), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.dp),
            )
        }
        Box(
            Modifier.height(36.dp).pulsable(hundir = 0.95f) { escuchar(alcance, listOf(s.pista), 0, "Lo que escucha ${a.nombre}") }
                .clip(CircleShape).background(A.Acento).padding(horizontal = 14.dp),
            contentAlignment = Alignment.Center,
        ) { Text("Escuchar", style = cuerpo(13, A.SobreAcento, FontWeight.SemiBold)) }
    }
}

// ---------------------------------------------------------------- una lista o un disco de un amigo

@Composable
fun ListaAmigoPantalla(p: Pagina.ListaDeAmigo, nav: Navegacion, estado: EstadoMusica) {
    val escritorio = LocalEscritorio.current
    val lado = if (escritorio) 18.dp else 10.dp
    val l = p.lista
    val d = p.disco
    val pistas = l?.pistas ?: d?.pistas.orEmpty()
    val cola = "${l?.nombre ?: d?.titulo} · ${p.de}"
    val muestra = remember(pistas) { pistas.firstNotNullOfOrNull { Amigos.local(it) } }
    val alReproducir = { escucharLista(pistas, 0, cola) }
    val alMezclar = { escucharLista(pistas.shuffled(), 0, cola) }
    val tinteDisco by rememberTinteImagen(d?.portada?.let { "url:$it" }.takeIf { muestra == null })
    val tinteCancion by rememberTinte(muestra, Color(0xFF4A4A52))
    val tinte = if (muestra == null && d?.portada != null) tinteDisco else tinteCancion
    CompositionLocalProvider(LocalAcento provides (if (d != null) luzDe(tinte) else LocalAcento.current)) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = RellenoAbajo)) {
            item(key = "cabecera") {
                if (l != null) Column {
                    CabeceraSobre(
                        null, "${l.detalle.substringBefore(" · ")} · de ${p.de}", l.nombre, "${cuantas(l.total)} · ${l.minutos} min", muestra, nav,
                        ancha = escritorio, icono = { m -> IconoListaAmigo(l, m, esquinas(12), tarjeta = false) }, alEditar = null,
                        bannerPropio = l.banner, tinteDe = l.icono ?: l.pistas.firstOrNull()?.portada?.let { "url:$it" },
                    )
                    AccionesPagina(alReproducir, alMezclar, Modifier.padding(horizontal = lado + 4.dp, vertical = 12.dp))
                } else if (d != null) {
                    val imagen: @Composable (Modifier) -> Unit = { m ->
                        PortadaPista(pistas.firstOrNull() ?: Pista(d.titulo, d.artista, portada = d.portada), m, lado = 640, forma = esquinas(if (escritorio) 10 else 20))
                    }
                    val cuenta = if (d.veces > 0) "${cuantas(pistas.size)} · ${p.de} lo ha puesto ${d.veces} ${if (d.veces == 1) "vez" else "veces"}"
                    else "${cuantas(pistas.size)} · de ${p.de}"
                    if (escritorio) CabeceraLista(d.artista, d.titulo, "Álbum · $cuenta", muestra, nav, imagen, alReproducir, alMezclar, tinte = tinte,
                        alKicker = { abrirArtistaPorNombre(nav, d.artista) })
                    else Column {
                        CabeceraTenida(tinte, "Álbum", d.titulo, cuenta, nav, redonda = false, imagen = imagen, artista = d.artista,
                            alArtista = { abrirArtistaPorNombre(nav, d.artista) })
                        AccionesPagina(alReproducir, alMezclar, Modifier.padding(horizontal = lado + 4.dp, vertical = 12.dp))
                    }
                }
            }
            itemsIndexed(pistas, key = { i, _ -> i }) { i, c ->
                FilaPista(c, estado, numero = if (d != null) i + 1 else null, modifier = Modifier.padding(horizontal = lado)) { escucharLista(pistas, i, cola) }
            }
            if (l != null && l.total > pistas.size) item(key = "mas") {
                Text("Y ${l.total - pistas.size} más en su lista", style = cuerpo(13, A.Tenue), modifier = Modifier.padding(horizontal = lado + 14.dp, vertical = 16.dp))
            }
        }
    }
}

/** Todas las listas de un amigo, en cuadrícula. */
@Composable
fun ListasAmigoPantalla(p: Pagina.ListasDeAmigo, nav: Navegacion) {
    val perfiles by Amigos.perfiles.collectAsState()
    val perfil = perfiles[p.id]
    val nombre = perfil?.amigo?.nombre.orEmpty()
    val listas = perfil?.estante?.listas.orEmpty()
    LazyVerticalGrid(
        GridCells.Adaptive(150.dp), Modifier.fillMaxSize().anchoLectura(1040.dp),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, bottom = RellenoAbajo),
        horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column(Modifier.statusBarsPadding().padding(top = 12.dp)) {
                BotonAtras(nav)
                Text("Listas de $nombre", style = titulo(34), maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 16.dp, start = 4.dp))
            }
        }
        items(listas.size, key = { listas[it].clave }) { i ->
            val l = listas[i]
            TarjetaLista(l.nombre, cuantas(l.total), { m -> IconoListaAmigo(l, m) }, lado = null) { nav.abrir(Pagina.ListaDeAmigo(nombre, lista = l)) }
        }
        if (listas.isEmpty()) item(span = { GridItemSpan(maxLineSpan) }) { Vacio("No tiene listas guardadas") }
    }
}
