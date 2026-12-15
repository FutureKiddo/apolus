// Apolus en el PC con la ventana ancha y en la tablet (como Spotify, con el aire de Apolus): una barra lateral con la
// navegación y tu biblioteca, el contenido en un panel redondeado, el panel «Sonando» a la derecha y la barra de
// reproducción a lo ancho abajo (la canción, los mandos con la barra del tiempo, y letra, cola, panel y volumen).
// En la tablet: todo se toca con el dedo (botones más grandes, sin volumen: tiene sus botones), las filas se deslizan
// y, de pie, la barra lateral se queda en un riel de iconos. En el móvil no se usa.
package com.nocheconfy.apolus.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.ui.draw.drawBehind
import androidx.compose.animation.core.EaseOutCubic
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.nocheconfy.apolus.datos.Biblioteca
import com.nocheconfy.apolus.datos.Cancion
import com.nocheconfy.apolus.datos.EnRed
import com.nocheconfy.apolus.datos.Escuchas
import com.nocheconfy.apolus.datos.Favoritas
import com.nocheconfy.apolus.datos.Op
import com.nocheconfy.apolus.datos.Portadas
import com.nocheconfy.apolus.letras.Letra
import com.nocheconfy.apolus.letras.Letras
import com.nocheconfy.apolus.musica.EstadoMusica
import com.nocheconfy.apolus.musica.Mando
import com.nocheconfy.apolus.musica.Repetir
import com.nocheconfy.apolus.plataforma.LocalContexto
import kotlin.math.roundToInt

/** Si Apolus se usa con el dedo (móvil, tablet) y no con ratón (PC). Las capturas del PC lo fingen con --tablet. */
object Tactil {
    var si: Boolean = !com.nocheconfy.apolus.plataforma.Dispositivo.escritorio
}

/** Los botones de la barra de abajo, para el dedo (más grandes). */
internal val LocalBarraTactil = staticCompositionLocalOf { false }

/** El color de los paneles del PC (un gris casi negro sobre el negro de la ventana, como Spotify). */
val PanelEscritorio = Color(0xFF121214)

/** El fondo de las pantallas: negro en el móvil; en el PC, el del panel en que están. */
val LocalFondo = staticCompositionLocalOf { Color.Black }

/** Lo que dejan abajo las listas para que no las tape el mini reproductor (en el PC, la barra va aparte). */
val LocalRellenoAbajo = staticCompositionLocalOf { 200.dp }

/** Las filas de canciones a lo ancho, con columnas (título, álbum, duración), como en el PC. */
val LocalFilaAncha = staticCompositionLocalOf { false }

/** En la página de un álbum: la tabla sin la columna «Álbum» (sería la misma en todas). */
val LocalSinAlbum = staticCompositionLocalOf { false }

/** En la tabla del PC: la columna «Fecha añadida» (en las listas, no en los álbumes). */
val LocalConFecha = staticCompositionLocalOf { false }

/** Si estamos en la ventana ancha del PC (barra lateral y barra de reproducción abajo). */
val LocalEscritorio = staticCompositionLocalOf { false }

/** En el PC, que una lista no se estire de lado a lado: como mucho [max], centrada (en el móvil, nada). */
@Composable
fun Modifier.anchoLectura(max: Dp): Modifier =
    if (LocalEscritorio.current) this.fillMaxWidth().wrapContentWidth(Alignment.CenterHorizontally).widthIn(max = max) else this

@Composable
fun Escritorio(nav: Navegacion, estado: EstadoMusica, contenido: @Composable () -> Unit) {
    val ancho = com.nocheconfy.apolus.plataforma.pantalla().ancho
    val tactil = Tactil.si
    // la tablet de pie: la barra lateral se queda en iconos (si no, el contenido quedaría muy estrecho)
    val riel = tactil && ancho < 900
    val cabePanel = ancho >= (if (tactil) 1180 else 1240)
    val conPanel = nav.panelSonando && estado.cancion != null && cabePanel
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        // la barra de estado y la de abajo del sistema (en el PC no hay)
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            Row(Modifier.weight(1f).fillMaxWidth().padding(start = 8.dp, end = 8.dp, top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (riel) RielLateral(nav, Modifier.width(84.dp).fillMaxHeight())
                else BarraLateral(nav, estado, Modifier.width(if (ancho >= 1300) 300.dp else if (tactil) 240.dp else 252.dp).fillMaxHeight())
                BoxWithConstraints(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(12.dp)).background(PanelEscritorio)) {
                    CompositionLocalProvider(
                        LocalFondo provides PanelEscritorio, LocalRellenoAbajo provides 36.dp, LocalEscritorio provides true,
                        LocalFilaAncha provides (maxWidth >= 720.dp),
                    ) { contenido() }
                    Aviso(Modifier.align(Alignment.BottomCenter).padding(bottom = 18.dp))
                }
                if (conPanel) PanelSonando(nav, estado, Modifier.width(if (ancho >= 1500) 360.dp else 320.dp).fillMaxHeight())
            }
            CompositionLocalProvider(LocalBarraTactil provides tactil) { BarraReproductor(nav, estado, compacta = riel, conBotonPanel = cabePanel) }
            TiraEnlace()
        }
        AnimatedVisibility(
            nav.reproductor && estado.cancion != null,
            enter = slideInVertically(tween(420, easing = EaseOutCubic)) { it } + fadeIn(tween(200)),
            exit = slideOutVertically(tween(320)) { it } + fadeOut(tween(250)),
        ) { ReproductorPantalla(nav, estado) }
    }
}

// ---------------------------------------------------------------- la barra lateral

/** La tablet de pie: la navegación en un riel de iconos con su nombre debajo. */
@Composable
private fun RielLateral(nav: Navegacion, modifier: Modifier) {
    val enPagina = nav.pila.lastOrNull()
    Column(
        modifier.clip(RoundedCornerShape(12.dp)).background(PanelEscritorio).padding(vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        IconoApp(Op.icono.v, 36.dp)
        Spacer(Modifier.height(14.dp))
        ItemRiel(Ic.Casa, "Inicio", nav.seccion == Seccion.Inicio && enPagina == null) { nav.ir(Seccion.Inicio) }
        ItemRiel(Ic.Lupa, "Buscar", nav.seccion == Seccion.Buscar && enPagina == null) { nav.ir(Seccion.Buscar) }
        ItemRiel(Ic.Biblioteca, "Biblioteca", nav.seccion == Seccion.Biblioteca && enPagina == null) { nav.ir(Seccion.Biblioteca) }
        ItemRiel(Ic.Persona, "Tú", nav.seccion == Seccion.Tu && enPagina == null) { nav.ir(Seccion.Tu) }
        Spacer(Modifier.weight(1f))
        ItemRiel(Ic.Aparatos, "Aparatos", enPagina is Pagina.Ajuste && enPagina.sub == SubAjuste.Dispositivos) {
            nav.pila.clear()
            nav.abrir(Pagina.Ajuste(SubAjuste.Dispositivos))
        }
        ItemRiel(Ic.Ajustes, "Ajustes", enPagina is Pagina.Ajustes || (enPagina is Pagina.Ajuste && enPagina.sub != SubAjuste.Dispositivos)) {
            if (enPagina !is Pagina.Ajustes) { nav.pila.clear(); nav.abrir(Pagina.Ajustes) }
        }
    }
}

@Composable
private fun ItemRiel(icono: ImageVector, nombre: String, activo: Boolean, alTocar: () -> Unit) {
    val fondo by animateColorAsState(Color.White.copy(alpha = if (activo) 0.12f else 0f), tween(220), label = "riel")
    val tinta by animateColorAsState(if (activo) A.Texto else A.Suave, tween(160), label = "rielTinta")
    Column(
        Modifier.width(80.dp).pulsable(hundir = 0.92f, alTocar = alTocar).padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(width = 56.dp, height = 34.dp).clip(CircleShape).background(fondo), contentAlignment = Alignment.Center) {
            Icon(icono, nombre, Modifier.size(22.dp), tint = tinta)
        }
        Text(nombre, style = cuerpo(12, tinta, FontWeight.SemiBold), maxLines = 1, modifier = Modifier.padding(top = 4.dp))
    }
}

private enum class Estante(val nombre: String) { Listas("Listas"), Albumes("Álbumes"), Artistas("Artistas") }

@Composable
private fun BarraLateral(nav: Navegacion, estado: EstadoMusica, modifier: Modifier) {
    val canciones by Biblioteca.canciones.collectAsState()
    val escuchas by Escuchas.datos.collectAsState()
    val favs by Favoritas.datos.collectAsState()
    val guardadas by EnRed.guardadas.collectAsState()
    var estante by remember { mutableStateOf(Estante.Listas) }
    val enPagina = nav.pila.lastOrNull()
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(PanelEscritorio).padding(vertical = 10.dp)) {
            Row(Modifier.padding(start = 18.dp, end = 12.dp, top = 6.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                IconoApp(Op.icono.v, 30.dp)
                Text("Apolus", style = titulo(22), modifier = Modifier.padding(start = 12.dp))
            }
            ItemNav(Ic.Casa, "Inicio", nav.seccion == Seccion.Inicio && enPagina == null) { nav.ir(Seccion.Inicio) }
            ItemNav(Ic.Lupa, "Buscar", nav.seccion == Seccion.Buscar && enPagina == null) { nav.ir(Seccion.Buscar) }
            ItemNav(Ic.Persona, "Tú", nav.seccion == Seccion.Tu && enPagina == null) { nav.ir(Seccion.Tu) }
            ItemNav(Ic.Aparatos, "Dispositivos", enPagina is Pagina.Ajuste && enPagina.sub == SubAjuste.Dispositivos) {
                nav.pila.clear()
                nav.abrir(Pagina.Ajuste(SubAjuste.Dispositivos))
            }
            ItemNav(Ic.Ajustes, "Ajustes", enPagina is Pagina.Ajustes || (enPagina is Pagina.Ajuste && enPagina.sub != SubAjuste.Dispositivos)) {
                if (enPagina !is Pagina.Ajustes) { nav.pila.clear(); nav.abrir(Pagina.Ajustes) }
            }
        }
        Column(Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(PanelEscritorio)) {
            Row(
                Modifier.fillMaxWidth().clickable { nav.ir(Seccion.Biblioteca) }.padding(start = 18.dp, end = 14.dp, top = 16.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Ic.Biblioteca, null, Modifier.size(22.dp), tint = if (nav.seccion == Seccion.Biblioteca && enPagina == null) A.Texto else A.Suave)
                Text("Tu biblioteca", style = cuerpo(15, A.Texto, FontWeight.Bold), modifier = Modifier.padding(start = 12.dp).weight(1f))
                Icon(Ic.Derecha, null, Modifier.size(16.dp), tint = A.Tenue)
            }
            LazyRow(contentPadding = PaddingValues(horizontal = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(Estante.entries.toList()) { e -> Pastilla(e.nombre, e == estante) { estante = e } }
            }
            // cada cosa con lo suyo: lo escuchado cambia cada 15 s, y no hace falta reordenar toda tu música por eso
            val recientes = remember(canciones) { canciones.sortedByDescending { it.anadida }.take(50) }
            val musas = estable(remember(canciones, favs) { favs.mapNotNull { Biblioteca.cancion(it) }.sortedBy { it.titulo.lowercase() } })
            val eco = estable(remember(canciones, escuchas) { com.nocheconfy.apolus.datos.Escuchas.eco(escuchas, 40) })
            val olimpo = estable(remember(canciones, escuchas) { com.nocheconfy.apolus.datos.Escuchas.olimpo(escuchas, 50) })
            val listas = remember(musas, eco, olimpo, recientes, guardadas) { listasDe(musas, eco, olimpo, recientes, guardadas) }
            val mezclas by com.nocheconfy.apolus.datos.Mezclas.mezclas.collectAsState()
            val guardadasMezclas = mezclas.filter { it.guardada }
            // los álbumes y los artistas, solo si los estás viendo
            val albumes = estable(remember(estante, canciones, escuchas) {
                if (estante != Estante.Albumes) return@remember emptyList()
                val ultima = HashMap<Long, Long>()
                for ((id, e) in escuchas) Biblioteca.cancion(id)?.let { c -> ultima[c.albumId] = maxOf(ultima[c.albumId] ?: 0L, e.ultima) }
                Biblioteca.albumes(canciones).sortedByDescending { ultima[it.id] ?: 0L }
            })
            val artistas = estable(remember(estante, canciones, escuchas) {
                if (estante != Estante.Artistas) return@remember emptyList()
                val ms = HashMap<String, Long>()
                for ((id, e) in escuchas) Biblioteca.cancion(id)?.let { c -> ms[c.artistaPrincipal] = (ms[c.artistaPrincipal] ?: 0L) + e.ms }
                Biblioteca.artistas(canciones).sortedByDescending { ms[it.nombre] ?: 0L }
            })
            LazyColumn(Modifier.weight(1f).padding(top = 8.dp), contentPadding = PaddingValues(start = 8.dp, end = 8.dp, bottom = 12.dp)) {
                when (estante) {
                    Estante.Listas -> {
                        items(listas, key = { it.titulo }) { l ->
                            ItemEstante(
                                { IconoLista(claveApolus(l.titulo), Modifier.size(48.dp), esquinas(6)) { Mosaico(l.icono, l.color) } },
                                l.titulo, "Lista · ${cuantas(l.canciones.size)}",
                                (enPagina as? Pagina.Lista)?.titulo == l.titulo,
                            ) { nav.pila.clear(); nav.abrir(Pagina.Lista(l.kicker, l.titulo, l.canciones)) }
                        }
                        // las mezclas que has guardado
                        items(guardadasMezclas, key = { it.id }) { m ->
                            ItemEstante(
                                { PortadaMezcla(m, Modifier.size(48.dp), conNombre = false, forma = esquinas(6)) }, m.titulo, detalleLista(m),
                                (enPagina as? Pagina.Lista)?.mezcla == m.id,
                            ) { nav.pila.clear(); abrirMezcla(nav, m) }
                        }
                        item(key = "spotify") {
                            ItemEstante({ Mosaico(Ic.Importar, Color(0xFF1FA463)) }, "Traer de Spotify", "Tus listas y tu historial", enPagina == Pagina.Spotify) {
                                nav.pila.clear(); nav.abrir(Pagina.Spotify)
                            }
                        }
                    }
                    Estante.Albumes -> items(albumes, key = { it.id }) { a ->
                        ItemEstante(
                            { Portada(a.canciones.first(), Modifier.size(48.dp), lado = 96, forma = esquinas(6)) }, a.titulo, "Álbum · ${a.artista}",
                            (enPagina as? Pagina.Lista)?.titulo == a.titulo,
                        ) { nav.pila.clear(); nav.abrir(Pagina.Lista(a.artista, a.titulo, a.canciones)) }
                    }
                    Estante.Artistas -> items(artistas, key = { it.nombre }) { a ->
                        ItemEstante(
                            { Portada(a.canciones.first(), Modifier.size(48.dp), lado = 96, forma = CircleShape) }, a.nombre, "Artista",
                            (enPagina as? Pagina.Lista)?.titulo == a.nombre || (enPagina as? Pagina.ArtistaDeRed)?.artista?.nombre == a.nombre,
                        ) { nav.pila.clear(); abrirArtista(nav, a.nombre, a.canciones) }
                    }
                }
            }
        }
    }
}

private class ListaLateral(val kicker: String, val titulo: String, val canciones: List<Cancion>, val icono: ImageVector, val color: Color)

/** Las listas de Apolus (las mismas de Inicio): Musas, Eco, Olimpo, recién llegadas y lo guardado de internet. */
private fun listasDe(musas: List<Cancion>, eco: List<Cancion>, olimpo: List<Cancion>, recientes: List<Cancion>, guardadas: List<Cancion>): List<ListaLateral> {
    // (musas: tus «Me gusta», también los de internet, los de las mezclas)
    return buildList {
        add(ListaLateral("Tus favoritas", "Musas", musas, Ic.Corazon, Color(0xFFE5486A)))
        if (eco.isNotEmpty()) add(ListaLateral("Escuchadas hace poco", "Eco", eco, Ic.Historial, Color(0xFF8E6CF0)))
        if (olimpo.isNotEmpty()) add(ListaLateral("Tus más escuchadas", "Olimpo", olimpo, Ic.Barras, Color(0xFFF5A524)))
        if (recientes.isNotEmpty()) add(ListaLateral("Lo nuevo", "Recién llegadas", recientes, Ic.Nota, Color(0xFF2DD4BF)))
        if (guardadas.isNotEmpty()) add(ListaLateral("De internet", EnRed.CARPETA, guardadas, Ic.Descargar, Color(0xFF34D399)))
    }
}

@Composable
private fun Mosaico(icono: ImageVector, color: Color) {
    Box(
        Modifier.size(48.dp).clip(esquinas(6)).background(Brush.linearGradient(listOf(color, lerp(color, Color.Black, 0.55f)))),
        contentAlignment = Alignment.Center,
    ) { Icon(icono, null, Modifier.size(22.dp), tint = Color.White) }
}

@Composable
private fun ItemNav(icono: ImageVector, nombre: String, activo: Boolean, alTocar: () -> Unit) {
    val encima = remember { MutableInteractionSource() }
    val hover by encima.collectIsHoveredAsState()
    val fondo by animateColorAsState(
        Color.White.copy(alpha = if (activo) 0.09f else if (hover) 0.04f else 0f), tween(if (hover) 140 else 240), label = "nav",
    )
    val tinta by animateColorAsState(if (activo || hover) A.Texto else A.Suave, tween(160), label = "navTinta")
    val tintaIcono by animateColorAsState(if (activo) A.Acento else tinta, tween(160), label = "navIcono")
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 8.dp).pulsable(hundir = 0.98f, toque = encima, alTocar = alTocar)
            .clip(RoundedCornerShape(10.dp)).background(fondo).padding(horizontal = 12.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icono, null, Modifier.size(22.dp), tint = tintaIcono)
        Text(nombre, style = cuerpo(15, tinta, FontWeight.Bold), modifier = Modifier.padding(start = 16.dp).weight(1f))
        // la sección en la que estás lleva un punto, que aparece desde pequeño
        AnimatedVisibility(activo, enter = fadeIn(tween(160)) + scaleIn(tween(260, easing = Salida), initialScale = 0.4f),
            exit = fadeOut(tween(120)) + scaleOut(tween(160), targetScale = 0.4f)) {
            Box(Modifier.size(6.dp).clip(CircleShape).background(A.Acento))
        }
    }
}

@Composable
private fun ItemEstante(imagen: @Composable () -> Unit, titulo: String, detalle: String, activo: Boolean, alTocar: () -> Unit) {
    val encima = remember { MutableInteractionSource() }
    val hover by encima.collectIsHoveredAsState()
    val fondo by animateColorAsState(
        Color.White.copy(alpha = if (activo) 0.1f else if (hover) 0.05f else 0f), tween(if (hover) 140 else 240), label = "estante",
    )
    Row(
        Modifier.fillMaxWidth().entrada(8.dp).pulsable(hundir = 0.98f, toque = encima, alTocar = alTocar).clip(RoundedCornerShape(8.dp))
            .background(fondo).padding(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        imagen()
        Column(Modifier.padding(start = 12.dp)) {
            Text(titulo, style = cuerpo(15, A.Texto, FontWeight.Medium), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(detalle, style = cuerpo(13, A.Tenue), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

// ---------------------------------------------------------------- la barra de reproducción

/**
 * [compacta]: la tablet de pie (menos sitio: sin el laboratorio ni «Guardar»). [conBotonPanel]: si cabe el panel
 * «Sonando» (si no, su botón no haría nada).
 */
@Composable
private fun BarraReproductor(nav: Navegacion, estado: EstadoMusica, compacta: Boolean = false, conBotonPanel: Boolean = true) {
    val tactil = LocalBarraTactil.current
    val c = estado.cancion
    val pos by rememberPosicion(estado.sonando)
    val tinte by rememberTinte(c)
    // el color de la canción entra por la izquierda, detrás de la portada (se va y viene con ella)
    val brillo by animateFloatAsState(if (c != null) 1f else 0f, tween(600), label = "brillo")
    Row(
        Modifier.fillMaxWidth().height(if (tactil) 96.dp else 92.dp)
            .drawBehind {
                drawRect(Brush.horizontalGradient(listOf(luzDe(tinte).copy(alpha = 0.16f * brillo), luzDe(tinte).copy(alpha = 0.04f * brillo), Color.Transparent),
                    endX = size.width * 0.45f))
            }
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // la canción
        Row(Modifier.weight(if (compacta) 0.34f else 0.3f), verticalAlignment = Alignment.CenterVertically) {
            if (c != null) {
                Relevo(c, Modifier.weight(1f, fill = false), clave = { it.id }) { s ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Portada(s, Modifier.size(60.dp).pulsable(hundir = 0.94f, crecer = 1.04f) { nav.vista = Vista.Reproductor; nav.reproductor = true },
                            lado = 128, forma = esquinas(8))
                        Column(Modifier.padding(start = 14.dp, end = 10.dp)) {
                            Text(s.titulo, style = cuerpo(15, A.Texto, FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            TextoArtistas(s.artista, cuerpo(13, A.Suave))
                        }
                    }
                }
                BotonCorazon(c, alto = if (tactil) 44.dp else 36.dp, fondo = Color.Transparent)
                if (!compacta) BotonGuardar(c, tam = if (tactil) 44.dp else 36.dp)
            }
        }
        // los mandos y el tiempo
        Column(Modifier.weight(0.4f).widthIn(max = 720.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(if (tactil) 8.dp else 14.dp)) {
                IconoBarra(Ic.Aleatorio, "Aleatorio", activo = estado.aleatorio) { Mando.aleatorio() }
                IconoBarra(Ic.Retroceder, "Anterior", tam = 20.dp) { Mando.anterior() }
                BotonPlay(estado.sonando, if (tactil) 46.dp else 40.dp) { Mando.alternar() }
                IconoBarra(Ic.Avanzar, "Siguiente", tam = 20.dp) { Mando.siguiente() }
                IconoBarra(if (estado.repetir == Repetir.UNA) Ic.RepetirUna else Ic.Repetir, "Repetir", activo = estado.repetir != Repetir.NO) { Mando.repetir() }
            }
            Row(Modifier.fillMaxWidth().padding(top = if (tactil) 0.dp else 4.dp), verticalAlignment = Alignment.CenterVertically) {
                // arrastrando, el tiempo de la izquierda dice adónde vas a saltar
                var arrastre by remember { mutableStateOf<Float?>(null) }
                Text(tiempo(arrastre?.let { (it * estado.duracion).toLong() } ?: pos), style = cuerpo(12, if (arrastre != null) A.Texto else A.Suave),
                    textAlign = TextAlign.End, modifier = Modifier.width(46.dp))
                BarraFina(if (c == null) 0f else if (estado.duracion > 0) pos.toFloat() / estado.duracion else 0f, Modifier.weight(1f).padding(horizontal = 10.dp),
                    alArrastrar = { arrastre = it }) { f ->
                    if (estado.duracion > 0) Mando.saltar((f * estado.duracion).toLong())
                }
                Text(tiempo(estado.duracion), style = cuerpo(12, A.Suave), modifier = Modifier.width(46.dp))
            }
        }
        // letra, cola, panel, volumen y pantalla grande
        Row(Modifier.weight(if (compacta) 0.26f else 0.3f), horizontalArrangement = Arrangement.spacedBy(if (tactil) 2.dp else 6.dp, Alignment.End),
            verticalAlignment = Alignment.CenterVertically) {
            IconoBarra(Ic.Letra, "Letra") { if (c != null) { nav.vista = Vista.Letra; nav.reproductor = true } }
            IconoBarra(Ic.Cola, "Cola") { if (c != null) { nav.vista = Vista.Cola; nav.reproductor = true } }
            if (conBotonPanel) IconoBarra(Ic.Panel, "Panel «Sonando»", activo = nav.panelSonando) { nav.panelSonando = !nav.panelSonando }
            val lab by com.nocheconfy.apolus.sonido.Laboratorio.ajustes.collectAsState()
            if (!compacta) IconoBarra(Ic.Ecualizador, "Laboratorio de sonido", activo = lab.algo || nav.pila.lastOrNull() == Pagina.Sonido) {
                if (nav.pila.lastOrNull() == Pagina.Sonido) nav.pila.removeAt(nav.pila.lastIndex) else nav.abrir(Pagina.Sonido)
            }
            val ctl by com.nocheconfy.apolus.enlace.Enlace.controlando.collectAsState()
            IconoBarra(Ic.Aparatos, "Escuchar en", activo = ctl != null, acento = if (ctl != null) A.Verde else null) { PanelAparatos.abierto = true }
            // la tablet tiene sus botones de volumen
            if (!tactil) Volumen()
            IconoBarra(Ic.Ampliar, "Reproductor a pantalla completa") { if (c != null) { nav.vista = Vista.Reproductor; nav.reproductor = true } }
        }
    }
}

/** Un icono de la barra: gris, blanco al pasar el ratón; si está activo, blanco (o [acento]) con un punto debajo. */
@Composable
internal fun IconoBarra(icono: ImageVector, nombre: String, activo: Boolean = false, acento: Color? = null, tam: Dp = 18.dp, alTocar: () -> Unit) {
    val encima = remember { MutableInteractionSource() }
    val hover by encima.collectIsHoveredAsState()
    val tinta by animateColorAsState(acento ?: if (activo || hover) A.Texto else A.Suave, tween(160), label = "icono")
    val dedo = LocalBarraTactil.current
    Box(Modifier.size(if (dedo) 46.dp else 36.dp).pulsable(hundir = 0.88f, crecer = 1.06f, toque = encima, alTocar = alTocar).clip(CircleShape),
        contentAlignment = Alignment.Center) {
        Icon(icono, nombre, Modifier.size(if (dedo) tam + 4.dp else tam), tint = tinta)
        AnimatedVisibility(activo, Modifier.align(Alignment.BottomCenter).padding(bottom = 3.dp),
            enter = fadeIn(tween(140)) + scaleIn(tween(240, easing = Salida), initialScale = 0.3f), exit = fadeOut(tween(120)) + scaleOut(tween(160), targetScale = 0.3f)) {
            Box(Modifier.size(4.dp).clip(CircleShape).background(acento ?: A.Texto))
        }
    }
}

/** Una barra fina (el tiempo, el volumen): engorda y enseña su bola al pasar el ratón; se toca o se arrastra. */
@Composable
internal fun BarraFina(fraccion: Float, modifier: Modifier = Modifier, alArrastrar: (Float?) -> Unit = {}, alCambiar: (Float) -> Unit) {
    val encima = remember { MutableInteractionSource() }
    val hover by encima.collectIsHoveredAsState()
    var arrastre by remember { mutableStateOf<Float?>(null) }
    // los gestos se montan una vez: sin esto se quedaban con lo que había al principio (la duración de la primera
    // canción que sonó), y saltar en otra caía antes o después de donde marcabas
    val cambiar by rememberUpdatedState(alCambiar)
    val avisar by rememberUpdatedState(alArrastrar)
    fun arrastrar(x: Float?) { arrastre = x; avisar(x) }
    val f = (arrastre ?: fraccion).coerceIn(0f, 1f)
    // con el dedo, más alta para acertar (la raya se ve igual de fina)
    BoxWithConstraints(
        modifier.height(if (LocalBarraTactil.current) 34.dp else 20.dp).hoverable(encima)
            .pointerInput(Unit) { detectTapGestures { o -> cambiar((o.x / size.width).coerceIn(0f, 1f)) } }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { o -> arrastrar((o.x / size.width).coerceIn(0f, 1f)) },
                    onDragEnd = { arrastre?.let { cambiar(it) }; arrastrar(null) },
                    onDragCancel = { arrastrar(null) },
                ) { cambio, _ -> arrastrar((cambio.position.x / size.width).coerceIn(0f, 1f)) }
            },
        contentAlignment = Alignment.CenterStart,
    ) {
        val activo = hover || arrastre != null
        val ancho = maxWidth
        Box(Modifier.fillMaxWidth().height(if (activo) 6.dp else 4.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.22f))) {
            Box(Modifier.width(ancho * f).fillMaxHeight().background(if (activo) A.Texto else Color.White.copy(alpha = 0.85f)))
        }
        if (activo) Box(
            Modifier.offset { IntOffset(((ancho * f).toPx() - 6.dp.toPx()).roundToInt(), 0) }.size(12.dp).shadow(3.dp, CircleShape)
                .clip(CircleShape).background(Color.White)
        )
    }
}

@Composable
internal fun Volumen() {
    // mandando otro aparato: su volumen (el del móvil, el de la tablet)
    val ctl by com.nocheconfy.apolus.enlace.Enlace.controlando.collectAsState()
    val aparatos by com.nocheconfy.apolus.enlace.Enlace.aparatos.collectAsState()
    val remoto = ctl?.let { id -> aparatos.firstOrNull { it.id == id }?.suena?.volumen }
    val v = remoto ?: Op.volumen.v
    fun poner(x: Float) {
        if (ctl == null || !com.nocheconfy.apolus.enlace.Enlace.mandar("vol") { put("v", x.toDouble()) }) Op.volumen.poner(x)
    }
    var antes by remember { mutableFloatStateOf(1f) }
    IconoBarra(if (v <= 0.001f) Ic.Mudo else Ic.Volumen, if (v <= 0.001f) "Quitar el silencio" else "Silenciar") {
        if (v > 0.001f) { antes = v; poner(0f) } else poner(antes.coerceAtLeast(0.2f))
    }
    BarraFina(v, Modifier.width(104.dp)) { poner(it) }
}

// ---------------------------------------------------------------- el panel «Sonando»

@Composable
private fun PanelSonando(nav: Navegacion, estado: EstadoMusica, modifier: Modifier) {
    val c = estado.cancion ?: return
    val ctx = LocalContexto.current
    val color by rememberTinte(c)
    val letra by produceState<Letra?>(null, c.id) { value = Letras.de(ctx, c)?.takeIf { it.sincronizada } }
    Box(modifier.clip(RoundedCornerShape(12.dp)).background(PanelEscritorio)) {
    // arriba, el aura del color de la canción (se funde con el panel hacia abajo)
    Box(Modifier.fillMaxWidth().height(560.dp)) {
        Aura(color, Modifier.fillMaxSize(), fuerza = 0.95f)
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent, PanelEscritorio.copy(alpha = 0.4f), PanelEscritorio))))
    }
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                val en = sonandoEn()
                Text(en ?: if (estado.desde.isBlank()) "Sonando" else "Sonando desde «${estado.desde}»", style = cuerpo(15, if (en != null) A.Verde else A.Texto, FontWeight.Bold),
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f))
                BotonIcono(Ic.Cerrar, "Cerrar el panel", tam = 32.dp, iconoTam = 14.dp, fondo = Color.Transparent) { nav.panelSonando = false }
            }
        }
        item {
            Fundido(c, clave = { it.id }) { s ->
                Portada(s, Modifier.fillMaxWidth().aspectRatio(1f).shadow(28.dp, esquinas(14), ambientColor = Color.Black, spotColor = Color.Black)
                    .pulsable(hundir = 0.98f) { nav.vista = Vista.Reproductor; nav.reproductor = true }, lado = 640, forma = esquinas(14))
            }
        }
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Relevo(c, Modifier.weight(1f), clave = { it.id }) { s ->
                    Column {
                        Text(s.titulo, style = titulo(24), maxLines = 2, overflow = TextOverflow.Ellipsis)
                        TextoArtistas(s.artista, cuerpo(15, A.Suave))
                    }
                }
                BotonCorazon(c, alto = 38.dp, fondo = Color.Transparent)
            }
        }
        item {
            Column(
                Modifier.fillMaxWidth().pulsable(hundir = 0.985f) { nav.vista = Vista.Letra; nav.reproductor = true }
                    .clip(RoundedCornerShape(16.dp)).background(fondoDe(color, 0.55f)).padding(18.dp),
            ) {
                Text("Letra", style = cuerpo(15, A.Texto, FontWeight.Bold))
                Spacer(Modifier.height(10.dp))
                val l = letra
                if (l != null) LineaConRelevo(l, c, estado.sonando, Modifier.fillMaxWidth(), tam = 20, maxLineas = 3)
                else Text("Toca para ver la letra", style = cuerpo(15, A.Suave))
            }
        }
        item(key = "artista") { SobreElArtista(c, nav) }
        item(key = "creditos") { Creditos(c) }
        if (estado.siguientes.isNotEmpty()) {
            item { Text("A continuación", style = cuerpo(15, A.Texto, FontWeight.Bold), modifier = Modifier.padding(top = 6.dp)) }
            items(estado.siguientes.take(8), key = { it.first }) { (i, s) ->
                ItemEstante({ Portada(s, Modifier.size(44.dp), lado = 96, forma = esquinas(6)) }, s.titulo, s.artista, false) { Mando.irA(i) }
            }
        }
    }
    }
}

/** «Sobre el artista» del panel «Sonando»: su foto, cuántos le escuchan y lo tuyo de él; al tocarla, su página. */
@Composable
private fun SobreElArtista(c: Cancion, nav: Navegacion) {
    val nombre = c.artistaPrincipal
    val perfil by produceState<com.nocheconfy.apolus.red.PerfilArtista?>(null, nombre) { value = perfilPorNombre(nombre) }
    val todas by Biblioteca.canciones.collectAsState()
    val tuyas = remember(todas, nombre) {
        val n = Biblioteca.normal(nombre)
        todas.count { " ${Biblioteca.normal(it.artista)} ".contains(" $n ") }
    }
    val foto = perfil?.foto ?: perfil?.artista?.foto
    Column(
        Modifier.fillMaxWidth().pulsable(hundir = 0.985f) { abrirArtistaPorNombre(nav, nombre) }
            .clip(RoundedCornerShape(16.dp)).background(A.Vidrio),
    ) {
        Box(Modifier.fillMaxWidth().aspectRatio(1.5f)) {
            if (foto != null) PortadaUrl(foto, Modifier.fillMaxSize(), lado = 640, forma = androidx.compose.ui.graphics.RectangleShape, semilla = nombre.hashCode().toLong())
            else Portada(c, Modifier.fillMaxSize(), lado = 640, forma = androidx.compose.ui.graphics.RectangleShape)
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to Color.Black.copy(alpha = 0.5f), 0.4f to Color.Transparent)))
            Text("Sobre el artista", style = cuerpo(15, Color.White, FontWeight.Bold), modifier = Modifier.padding(16.dp))
        }
        Column(Modifier.padding(16.dp)) {
            Text(perfil?.artista?.nombre ?: nombre, style = titulo(20), maxLines = 1, overflow = TextOverflow.Ellipsis)
            val datos = listOfNotNull(
                perfil?.artista?.seguidores?.let { oyentes(it) },
                if (tuyas > 0) "${cuantas(tuyas)} en tu ${com.nocheconfy.apolus.plataforma.Dispositivo.nombre}" else null,
            )
            if (datos.isNotEmpty()) Text(datos.joinToString(" · "), style = cuerpo(13, A.Suave), modifier = Modifier.padding(top = 4.dp))
        }
    }
}

/** «Créditos» del panel «Sonando»: quién canta (cada uno lleva a su página), el álbum y la calidad. */
@Composable
private fun Creditos(c: Cancion) {
    val nav = LocalNav.current
    val artistas = remember(c.artista) { partesArtistas(c.artista).filter { it.second }.map { it.first.trim() }.filter { it.isNotEmpty() }.distinct() }
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(A.Vidrio).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Créditos", style = cuerpo(15, A.Texto, FontWeight.Bold))
        artistas.forEachIndexed { i, a ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(a, style = cuerpo(15, A.Texto, FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(if (i == 0) "Artista principal" else "Colaboración", style = cuerpo(13, A.Tenue))
                }
                if (nav != null) Text(
                    "Ver perfil", style = cuerpo(13, A.Texto, FontWeight.SemiBold),
                    modifier = Modifier.clip(CircleShape).border(1.dp, Color.White.copy(alpha = 0.22f), CircleShape)
                        .clickable { abrirArtistaPorNombre(nav, a) }.padding(horizontal = 12.dp, vertical = 6.dp),
                )
            }
        }
        if (c.album.isNotBlank() && !c.album.equals(c.titulo, ignoreCase = true)) Column {
            Text(c.album, style = cuerpo(15, A.Texto, FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("Álbum", style = cuerpo(13, A.Tenue))
        }
        Column {
            Text(c.formato + if (c.kbps > 0) " · ${c.kbps} kbps" else "", style = cuerpo(15, A.Texto, FontWeight.SemiBold))
            Text(if (c.enLinea) "Calidad · suena por internet" else "Calidad", style = cuerpo(13, A.Tenue))
        }
    }
}

// ---------------------------------------------------------------- las listas en el PC

/**
 * La cabecera de un álbum o un artista en el PC: portada grande, el nombre enorme y, por detrás, el color de su
 * carátula ([tinte]; si no se da, el de [muestra]) bajando hasta desaparecer («Color de portada»). [alKicker]: lo de
 * encima del nombre se puede tocar (el artista de un álbum).
 */
@Composable
fun CabeceraLista(
    kicker: String, titulo: String, detalle: String, muestra: Cancion?, nav: Navegacion,
    imagen: @Composable (Modifier) -> Unit, alReproducir: () -> Unit, alMezclar: () -> Unit, extra: @Composable () -> Unit = {},
    tinte: Color? = null, alKicker: (() -> Unit)? = null,
) {
    val deMuestra by rememberTinte(muestra, Color(0xFF4A4A52))
    val color = tinte ?: deMuestra
    Box(Modifier.fillMaxWidth()) {
    Box(Modifier.matchParentSize().background(veloTinte(color)))
    Column(Modifier.fillMaxWidth()) {
        if (nav.pila.isNotEmpty()) {
            BotonIcono(Ic.Atras, "Volver", Modifier.padding(start = 24.dp, top = 18.dp), tam = 36.dp, iconoTam = 17.dp,
                fondo = Color.Black.copy(alpha = 0.35f)) { nav.pila.removeAt(nav.pila.lastIndex) }
        }
        Row(Modifier.padding(start = 28.dp, end = 28.dp, top = 26.dp, bottom = 22.dp), verticalAlignment = Alignment.Bottom) {
            imagen(Modifier.entrada(20.dp).size(212.dp).shadow(30.dp, esquinas(10), ambientColor = Color.Black, spotColor = Color.Black))
            Column(Modifier.padding(start = 26.dp)) {
                Text(kicker, style = cuerpo(14, A.Texto, FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.entrada(8.dp).then(if (alKicker != null) Modifier.clip(CircleShape).clickable(onClick = alKicker) else Modifier))
                Text(titulo, style = titulo(if (titulo.length <= 14) 72 else if (titulo.length <= 26) 50 else 36), maxLines = 2,
                    overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(vertical = 4.dp).entrada(16.dp))
                Text(detalle, style = cuerpo(14, A.Suave), maxLines = 1, modifier = Modifier.entrada(8.dp))
            }
        }
        Row(Modifier.padding(horizontal = 28.dp, vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically) {
            BotonPlay(false, 56.dp, Modifier.entrada(), alTocar = alReproducir)
            BotonIcono(Ic.Aleatorio, "Aleatorio", tam = 44.dp, iconoTam = 22.dp, fondo = Color.Transparent, color = A.Suave, alTocar = alMezclar)
            extra()
        }
    }
    }
}

/** Los nombres de las columnas de la tabla de canciones. */
@Composable
fun EncabezadoTabla(modifier: Modifier = Modifier) {
    Column(modifier.padding(top = 6.dp, bottom = 6.dp)) {
        Row(Modifier.padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("#", style = cuerpo(13, A.Tenue), modifier = Modifier.width(30.dp))
            Spacer(Modifier.width(52.dp))
            Text("Título", style = cuerpo(13, A.Tenue), modifier = Modifier.weight(1.3f).padding(horizontal = 12.dp))
            if (!LocalSinAlbum.current) Text("Álbum", style = cuerpo(13, A.Tenue), modifier = Modifier.weight(1f).padding(end = 16.dp))
            if (LocalConFecha.current) Text("Fecha añadida", style = cuerpo(13, A.Tenue), maxLines = 1, modifier = Modifier.width(128.dp).padding(end = 12.dp))
            Box(Modifier.width(52.dp).padding(end = 8.dp), contentAlignment = Alignment.CenterEnd) {
                Icon(Ic.Historial, "Duración", Modifier.size(15.dp), tint = A.Tenue)
            }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(Color.White.copy(alpha = 0.08f)))
    }
}
