// La app entera: las cuatro secciones de la barra de abajo (Inicio, Buscar, Biblioteca, Tú), las páginas que se
// abren encima (una lista, un álbum, Ajustes…), el mini reproductor y la barra de cristal esmerilado, y el reproductor,
// que sube desde abajo.
package com.nocheconfy.apolus.ui
import com.nocheconfy.apolus.plataforma.Almacen
import com.nocheconfy.apolus.plataforma.Cajon

import com.nocheconfy.apolus.plataforma.Contexto
import com.nocheconfy.apolus.plataforma.Atras
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.EaseOutCubic
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import kotlinx.coroutines.flow.first
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import com.nocheconfy.apolus.plataforma.pantalla
import com.nocheconfy.apolus.plataforma.Dispositivo
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nocheconfy.apolus.datos.Cancion
import com.nocheconfy.apolus.musica.EstadoMusica
import com.nocheconfy.apolus.musica.Mando
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeEffect
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState

enum class Seccion(val nombre: String) { Inicio("Inicio"), Buscar("Buscar"), Biblioteca("Biblioteca"), Tu("Tú") }

enum class Vista { Reproductor, Letra, Cola, Estilos }

sealed interface Pagina {
    data class Lista(
        val kicker: String, val titulo: String, val canciones: List<Cancion>, val circular: Boolean = false,
        /** si es una de «Tus mezclas»: su id (para el botón de guardar) */
        val mezcla: String? = null,
    ) : Pagina
    /** «Tus ondas»: los géneros que te gustan para las mezclas */
    data object Ondas : Pagina
    /** «Tus gustos»: tus artistas (y su escena), tus canciones, tus ondas; traer tu Wrapped o tu Recap */
    data object Gustos : Pagina
    /** el Laboratorio de sonido (ecualizador, escenario, 8D…) */
    data object Sonido : Pagina
    /** «Tu Spotify»: lo que has escuchado allí y tus listas de allí (de tus datos de Spotify) */
    data object Spotify : Pagina
    /** «Traer una lista»: por su enlace (Spotify, YouTube Music, YouTube), viéndola entrar (la lista se traga las canciones) */
    data object Importar : Pagina
    /** «Desde capturas»: una lista de Amazon Music (o de cualquier app), leída de tus capturas */
    data object Capturas : Pagina
    data object Ajustes : Pagina
    data class Ajuste(val sub: SubAjuste) : Pagina
    /** un álbum de YouTube Music (versión personal) */
    data class AlbumDeRed(val album: com.nocheconfy.apolus.red.AlbumRed) : Pagina
    /** Los vídeos públicos de un canal de YouTube, en la versión personal. */
    data class CanalDeRed(val url: String, val nombre: String) : Pagina
    /** La página de un artista (foto, populares, álbumes, vídeos y lo tuyo), en la versión personal. */
    data class ArtistaDeRed(val artista: com.nocheconfy.apolus.red.ArtistaRed) : Pagina
    /** tu perfil: tu foto, tu nombre, tu color, tu código de amigo y tus aparatos (los amigos están en «Tú») */
    data object EditarPerfil : Pagina
    /** un amigo: lo que suena, sus listas, lo que más escucha */
    data class Amigo(val id: String) : Pagina
    /** una lista o un disco de un amigo ([de]: su nombre) */
    data class ListaDeAmigo(
        val de: String, val lista: com.nocheconfy.apolus.amigos.ListaAmigo? = null, val disco: com.nocheconfy.apolus.amigos.DiscoAmigo? = null,
    ) : Pagina
    /** todas las listas de un amigo */
    data class ListasDeAmigo(val id: String) : Pagina
}

class Navegacion {
    var seccion by mutableStateOf(Seccion.Inicio)
    val pila = mutableStateListOf<Pagina>()
    var reproductor by mutableStateOf(false)
    var vista by mutableStateOf(Vista.Reproductor)
    /** El panel «Personalizar» de la letra, abierto. */
    var personalizar by mutableStateOf(false)
    /** El menú «⋯» del reproductor del móvil, abierto. */
    var menu by mutableStateOf(false)
    /** El reproductor va en paneles (el móvil de pie, con «arriba y abajo»): portada, letra y cola, uno debajo de otro. */
    var paneles = false
    /** El reproductor está en el móvil (o la tablet) de pie: arriba, X para cerrar y «⋯» para el menú. */
    var movilDePie = false
    /** En el PC: el panel «Sonando» de la derecha. */
    // en el PC, abierto; en la tablet, cerrado hasta que lo abras (el contenido se queda más ancho)
    var panelSonando by mutableStateOf(!Tactil.si)

    fun abrir(p: Pagina) { pila += p }
    fun ir(s: Seccion) { pila.clear(); seccion = s }
}

/** Lo que se recuerda entre veces (el estilo del reproductor…). */
object Preferencias {
    var estilo by mutableStateOf("portada")
        private set

    /** lo que se lee alrededor de la portada en el vinilo (ver OPCIONES_ETIQUETA) */
    var etiqueta by mutableStateOf("titulo")
        private set
    var textoPropio by mutableStateOf("")
        private set

    /** en la letra, las líneas lejanas más apagadas y desenfocadas (como Mochy); si no, todas nítidas */
    var profundidad by mutableStateOf(true)
        private set

    private var cajon: Cajon? = null
    private fun cajon(ctx: Contexto) = cajon ?: Almacen.abrir(ctx, "apolus").also { cajon = it }

    fun ponerProfundidad(ctx: Contexto, si: Boolean) {
        profundidad = si
        cajon(ctx).poner("profundidad", si)
    }

    fun cargar(ctx: Contexto) {
        val p = cajon(ctx)
        estilo = p.texto("estilo", "portada")
        etiqueta = p.texto("etiqueta", "titulo")
        textoPropio = p.texto("textoPropio", "")
        profundidad = p.si("profundidad", true)
    }

    fun ponerEtiqueta(ctx: Contexto, e: String) {
        etiqueta = e
        cajon(ctx).poner("etiqueta", e)
    }

    fun ponerTextoPropio(ctx: Contexto, t: String) {
        textoPropio = t
        cajon(ctx).poner("textoPropio", t)
    }

    fun ponerEstilo(ctx: Contexto, e: String) {
        estilo = e
        cajon(ctx).poner("estilo", e)
    }
}

/** El hueco que dejan abajo el mini reproductor y la barra (las listas siguen por debajo, desenfocadas). */
val RellenoAbajo: androidx.compose.ui.unit.Dp
    @Composable get() = LocalRellenoAbajo.current

/** Abrir el reproductor desde fuera (un widget de Elysium en Android). */
object ReproductorEntrante {
    var abrir by mutableStateOf(false)
}

/**
 * Para soltar el buscador desde fuera: en Android, al irte a otra app (si se quedaba con el foco, al volver salía el
 * teclado encima de todo).
 */
object SoltarFoco {
    var accion: (() -> Unit)? = null
    fun ahora() { accion?.invoke() }
}

/** La app, con un solo reloj para las auras (ver [RelojAura]). */
@Composable
fun App(nav: Navegacion) = RelojAura {
    androidx.compose.runtime.CompositionLocalProvider(LocalNav provides nav) { AppDentro(nav) }
}

@Composable
private fun AppDentro(nav: Navegacion) {
    val haze = rememberHazeState()
    val estado by Mando.estado.collectAsState()
    // el teclado no se queda: ni al abrir el reproductor ni al volver de otra app
    val foco = androidx.compose.ui.platform.LocalFocusManager.current
    androidx.compose.runtime.DisposableEffect(foco) {
        SoltarFoco.accion = { foco.clearFocus(force = true) }
        onDispose { SoltarFoco.accion = null }
    }
    LaunchedEffect(nav.reproductor) { if (nav.reproductor) foco.clearFocus(force = true) }
    // una lista compartida desde otra app (móvil) o pegada en Buscar: a «Traer una lista», que la trae sola
    LaunchedEffect(EnlaceEntrante.enlace) {
        if (EnlaceEntrante.enlace != null && nav.pila.lastOrNull() != Pagina.Importar) {
            nav.reproductor = false
            nav.abrir(Pagina.Importar)
        }
    }

    // el acento «De la portada»: el color de lo que suena (uno por canción, sin animar: lo lee toda la app)
    if (com.nocheconfy.apolus.datos.Op.acento.v == "portada") {
        val ctx = com.nocheconfy.apolus.plataforma.LocalContexto.current
        val c = estado.cancion
        LaunchedEffect(c?.id) {
            val crudo = c?.let { com.nocheconfy.apolus.datos.Portadas.color(ctx, it) } ?: return@LaunchedEffect
            TintePortada.luz = luzDe(Color(crudo))
        }
    }

    // el tema de temporada de esta vez (en Navidad, uno de los cinco al azar)
    LaunchedEffect(Unit) {
        Temporada.elegir()
        // la primera vez: tu cuenta, tus artistas y el recorrido
        Bienvenida.alAbrir()
    }

    // las listas traídas de Spotify antes de la 0.17 aún no tienen su carátula: se le pone (una vez, en cuanto se leen)
    val ctxApp = com.nocheconfy.apolus.plataforma.LocalContexto.current
    LaunchedEffect(Unit) {
        com.nocheconfy.apolus.datos.AspectoListas.cargar(ctxApp)
        com.nocheconfy.apolus.datos.Mezclas.cargar(ctxApp)
        val todas = com.nocheconfy.apolus.datos.Mezclas.mezclas.first { l -> l.any { it.tipo == "spotify" } }
        com.nocheconfy.apolus.datos.AspectoListas.completarSpotify(todas)
    }

    // desde un aviso de Amigos (te piden amistad, te han aceptado): a «Tú», donde están tus amigos
    LaunchedEffect(AmigosEntrante.abrir) {
        if (AmigosEntrante.abrir) {
            AmigosEntrante.abrir = false
            nav.reproductor = false
            nav.ir(Seccion.Tu)
        }
    }

    // desde un widget de Elysium («elysium.pantalla» = «reproductor»): el reproductor abierto
    LaunchedEffect(ReproductorEntrante.abrir) {
        if (ReproductorEntrante.abrir) {
            ReproductorEntrante.abrir = false
            nav.vista = Vista.Reproductor
            nav.reproductor = true
        }
    }

    Atras(enabled = OdiseaVista.abierta || Bienvenida.paso != null || Recorrido.activo || nav.reproductor || nav.pila.isNotEmpty() || nav.seccion != Seccion.Inicio) {
        when {
            // en la Odisea, se cierra; en la bienvenida, un paso atrás; en el recorrido, se acaba
            OdiseaVista.abierta -> OdiseaVista.cerrar()
            Bienvenida.paso != null -> Bienvenida.atras()
            Recorrido.activo -> cerrarRecorrido(nav)
            // en los paneles, atrás sube de uno en uno: de la cola a la letra, y de la letra a la portada
            nav.reproductor && nav.paneles && nav.vista == Vista.Cola -> nav.vista = Vista.Letra
            nav.reproductor && nav.vista != Vista.Reproductor -> nav.vista = Vista.Reproductor
            nav.reproductor -> nav.reproductor = false
            nav.pila.isNotEmpty() -> nav.pila.removeAt(nav.pila.lastIndex)
            else -> nav.seccion = Seccion.Inicio
        }
    }

    // en el PC con la ventana ancha, y en la tablet (de pie o tumbada): barra lateral (o riel), paneles y barra de
    // reproducción abajo, como Spotify. En el móvil tumbado, no (es ancho pero bajito).
    val p = pantalla()
    if (if (Tactil.si) minOf(p.ancho, p.alto) >= 600 else p.ancho >= 900) {
        Box(Modifier.fillMaxSize()) {
            FondoTemporada()
            Escritorio(nav, estado) { Contenido(nav, estado) }
            CapaTemporada(estado.sonando)
            CapaEnlace(nav)
            CapaMenuCancion(nav)
            CapaBienvenida(nav)
            CapaRecorrido(nav, estado)
            CapaOdisea(nav)
        }
        return
    }

    Box(Modifier.fillMaxSize().background(A.Negro)) {
        Box(Modifier.fillMaxSize().hazeSource(haze)) {
            FondoTemporada()
            Contenido(nav, estado)
        }
        // detrás del mini reproductor y la barra (en el móvil): la lista se apaga hacia abajo en vez de verse cortada
        if (pantalla().ancho < 600) {
            val altoFundido by androidx.compose.animation.core.animateDpAsState(
                if (estado.cancion != null) 196.dp else 124.dp, tween(420), label = "fundido",
            )
            val abajoSistema = with(androidx.compose.ui.platform.LocalDensity.current) {
                WindowInsets.navigationBars.getBottom(this).toDp()
            }
            FundidoAbajo(altoFundido + abajoSistema, Modifier.align(Alignment.BottomCenter))
        }
        // la nieve, las luces… por encima de todo menos del reproductor (no se lleva los toques)
        CapaTemporada(estado.sonando)

        if (pantalla().ancho >= 600) {
            Column(Modifier.align(Alignment.BottomCenter), horizontalAlignment = Alignment.CenterHorizontally) {
                Aviso()
                BarraTablet(nav, estado, haze)
            }
        } else Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding().padding(bottom = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Aviso(Modifier.align(Alignment.CenterHorizontally))
            AnimatedVisibility(estado.cancion != null, enter = fadeIn() + slideInVertically { it / 2 }, exit = fadeOut()) {
                MiniReproductor(estado, haze) { nav.vista = Vista.Reproductor; nav.reproductor = true }
            }
            BarraSecciones(nav, haze)
        }

        AnimatedVisibility(
            nav.reproductor && estado.cancion != null,
            enter = slideInVertically(tween(420, easing = EaseOutCubic)) { it } + fadeIn(tween(200)),
            exit = slideOutVertically(tween(320)) { it } + fadeOut(tween(250)),
        ) {
            ReproductorPantalla(nav, estado)
        }

        // «Escuchar en» y los avisos de enlazar (tus aparatos)
        CapaEnlace(nav)
        // el menú de una canción (botón derecho o mantener el dedo)
        CapaMenuCancion(nav)
        // la primera vez (y el recorrido), por encima de todo
        CapaBienvenida(nav)
        CapaRecorrido(nav, estado)
        // tu Odisea (el resumen del año), por encima de todo
        CapaOdisea(nav)
    }
}

@Composable
private fun MiniReproductor(estado: EstadoMusica, haze: HazeState, alAbrir: () -> Unit) {
    val c = estado.cancion ?: return
    val pos by rememberPosicion(estado.sonando)
    val tinte by rememberTinte(c)
    Box(
        Modifier.padding(horizontal = 12.dp).fillMaxWidth().height(68.dp).zona("mini").pulsable(hundir = 0.98f, alTocar = alAbrir)
            .clip(RoundedCornerShape(24.dp)).hazeEffect(haze, cristalBarra())
            .pointerInput(Unit) {
                var total = 0f
                detectVerticalDragGestures(onDragStart = { total = 0f }) { c, d ->
                    total += d
                    if (com.nocheconfy.apolus.datos.Op.miniArriba.v && total < -40.dp.toPx()) {
                        c.consume()
                        total = 0f
                        alAbrir()
                    }
                }
            }
    ) {
        // del color de su portada (apagado, casi opaco, como en Spotify); pasa despacio de una canción a otra
        val tono = tonoMini(tinte)
        Box(Modifier.matchParentSize().background(Brush.horizontalGradient(listOf(
            tono.copy(alpha = 0.97f), androidx.compose.ui.graphics.lerp(tono, Color.Black, 0.25f).copy(alpha = 0.95f),
        ))))
        // y un brillo fino arriba, para que no parezca una pegatina plana
        Box(Modifier.matchParentSize().background(Brush.verticalGradient(0f to Color.White.copy(alpha = 0.08f), 0.45f to Color.Transparent)))
        Row(Modifier.fillMaxSize().padding(start = 12.dp, end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Relevo(c, Modifier.weight(1f), clave = { it.id }) { s ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Portada(s, Modifier.size(46.dp), lado = 96, forma = esquinas(12))
                    Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                        Text(s.titulo, style = cuerpo(15, A.Texto, FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        // mandando otro aparato: dónde suena, en verde (como en Spotify)
                        val en = sonandoEn()
                        Text(en ?: s.artista, style = cuerpo(13, if (en != null) A.Verde else A.Suave, if (en != null) FontWeight.SemiBold else FontWeight.Normal),
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            if (hayAparatos()) BotonAparatos(tam = 40.dp, iconoTam = 20.dp, fondo = Color.Transparent)
            Tecla(if (estado.sonando) Ic.Pausa else Ic.Play, if (estado.sonando) "Pausa" else "Seguir", 44.dp, iconoTam = 24.dp) { Mando.alternar() }
            Tecla(Ic.Siguiente, "Siguiente", 44.dp, iconoTam = 24.dp) { Mando.siguiente() }
        }
        val f = if (estado.duracion > 0) (pos.toFloat() / estado.duracion).coerceIn(0f, 1f) else 0f
        Box(Modifier.align(Alignment.BottomStart).padding(horizontal = 14.dp).fillMaxWidth().height(2.dp).background(Color.White.copy(alpha = 0.16f))) {
            Box(Modifier.fillMaxWidth(f).fillMaxHeight().background(Color.White))
        }
    }
}

@Composable
private fun BarraSecciones(nav: Navegacion, haze: HazeState) {
    Row(
        Modifier.padding(horizontal = 20.dp).fillMaxWidth().height(62.dp).clip(RoundedCornerShape(31.dp))
            .hazeEffect(haze, cristalBarra()).padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        val pedidas = hayPedidas()
        for (s in Seccion.entries) {
            val activa = nav.seccion == s
            val peso by animateFloatAsState(if (activa) 1.8f else 1f, spring(dampingRatio = 0.8f, stiffness = 500f), label = "peso")
            Row(
                Modifier.weight(peso).height(50.dp).zona("nav-${s.nombre}").clip(RoundedCornerShape(25.dp))
                    .background(if (activa) A.Acento.copy(alpha = 0.95f) else Color.Transparent)
                    .clickable { if (activa) nav.pila.clear() else nav.ir(s) },
                horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
            ) {
                Box {
                    Icon(iconoDe(s), s.nombre, Modifier.size(if (activa) 20.dp else 22.dp), tint = if (activa) A.SobreAcento else A.Texto)
                    // alguien te quiere añadir (tus amigos están en «Tú»)
                    if (s == Seccion.Tu && pedidas && !activa) PuntoAviso(Modifier.align(Alignment.TopEnd).offset(x = 4.dp, y = (-3).dp), 9.dp)
                }
                AnimatedVisibility(activa) {
                    Row {
                        Box(Modifier.width(8.dp))
                        Text(s.nombre, style = cuerpo(14, A.SobreAcento, FontWeight.SemiBold), maxLines = 1)
                    }
                }
            }
        }
    }
}

/** La pantalla que toca (una sección o la página abierta encima), con su transición. */
@Composable
fun Contenido(nav: Navegacion, estado: EstadoMusica) {
    val destino: Any = nav.pila.lastOrNull() ?: nav.seccion
    AnimatedContent(
        targetState = destino,
        transitionSpec = {
            (fadeIn(tween(220)) + slideInHorizontally(tween(420, easing = Salida)) { it / 14 }) togetherWith fadeOut(tween(130))
        },
        label = "pantalla",
    ) { d ->
        // cada pantalla, al abrirse, hace entrar lo suyo en cascada (Modifier.entrada)
        androidx.compose.runtime.CompositionLocalProvider(LocalEscena provides androidx.compose.runtime.remember { Escena() }) {
        when (d) {
            Seccion.Inicio -> InicioPantalla(nav, estado)
            Seccion.Buscar -> BuscarPantalla(nav, estado)
            Seccion.Biblioteca -> BibliotecaPantalla(nav, estado)
            Seccion.Tu -> TuPantalla(nav)
            is Pagina.Lista -> ListaPantalla(d, nav, estado)
            Pagina.Ajustes -> AjustesPantalla(nav)
            is Pagina.Ajuste -> AjustePantalla(d.sub, nav)
            is Pagina.AlbumDeRed -> AlbumRedPantalla(d, nav, estado)
            is Pagina.CanalDeRed -> CanalRedPantalla(d, nav, estado)
            is Pagina.ArtistaDeRed -> ArtistaRedPantalla(d, nav, estado)
            Pagina.EditarPerfil -> EditarPerfilPantalla(nav)
            Pagina.Importar -> ImportarPantalla(nav)
            Pagina.Capturas -> CapturasPantalla(nav)
            is Pagina.Amigo -> AmigoPantalla(d, nav, estado)
            is Pagina.ListaDeAmigo -> ListaAmigoPantalla(d, nav, estado)
            is Pagina.ListasDeAmigo -> ListasAmigoPantalla(d, nav)
            Pagina.Ondas -> OndasPantalla(nav)
            Pagina.Gustos -> GustosPantalla(nav)
            Pagina.Sonido -> SonidoPantalla(nav)
            Pagina.Spotify -> SpotifyPantalla(nav)
        }
        }
    }
}

/** En la tablet (como Mochy): una sola pastilla con la canción, los mandos, las secciones y aleatorio/repetir. */
@Composable
private fun BarraTablet(nav: Navegacion, estado: EstadoMusica, haze: HazeState, modifier: Modifier = Modifier) {
    Row(
        modifier.navigationBarsPadding().padding(bottom = 12.dp).height(74.dp).clip(RoundedCornerShape(37.dp))
            .hazeEffect(haze, cristalBarra()).padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val c = estado.cancion
        if (c != null) {
            Row(
                Modifier.width(250.dp).zona("mini").clip(RoundedCornerShape(27.dp)).clickable { nav.vista = Vista.Reproductor; nav.reproductor = true }.padding(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Portada(c, Modifier.size(52.dp), lado = 128, forma = esquinas(12))
                Column(Modifier.weight(1f).padding(start = 12.dp)) {
                    Text(c.titulo, style = cuerpo(16, A.Texto, FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    val en = sonandoEn()
                    Text(en ?: c.artista, style = cuerpo(13, if (en != null) A.Verde else A.Suave, if (en != null) FontWeight.SemiBold else FontWeight.Normal),
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            Tecla(Ic.Retroceder, "Anterior", 44.dp, iconoTam = 26.dp) { Mando.anterior() }
            Tecla(if (estado.sonando) Ic.PausaR else Ic.PlayR, if (estado.sonando) "Pausa" else "Seguir", 50.dp, iconoTam = 30.dp) { Mando.alternar() }
            Tecla(Ic.Avanzar, "Siguiente", 44.dp, iconoTam = 26.dp) { Mando.siguiente() }
            Box(Modifier.padding(horizontal = 12.dp).size(1.dp, 34.dp).background(Color.White.copy(alpha = 0.14f)))
        }
        val pedidas = hayPedidas()
        for (sec in Seccion.entries) {
            val activa = nav.seccion == sec
            Box(
                Modifier.padding(horizontal = 3.dp).size(width = 62.dp, height = 52.dp).zona("nav-${sec.nombre}").clip(RoundedCornerShape(26.dp))
                    .background(if (activa) Color.White.copy(alpha = 0.18f) else Color.Transparent)
                    .clickable { if (activa) nav.pila.clear() else nav.ir(sec) },
                contentAlignment = Alignment.Center,
            ) {
                Icon(iconoDe(sec), sec.nombre, Modifier.size(24.dp), tint = if (activa) A.Acento else A.Texto)
                if (sec == Seccion.Tu && pedidas && !activa) PuntoAviso(Modifier.align(Alignment.Center).offset(x = 11.dp, y = (-11).dp), 9.dp)
            }
        }
        if (c != null) {
            Box(Modifier.padding(horizontal = 12.dp).size(1.dp, 34.dp).background(Color.White.copy(alpha = 0.14f)))
            BotonIcono(Ic.Aleatorio, "Aleatorio", fondo = Color.Transparent, color = if (estado.aleatorio) Color.White else A.Tenue, iconoTam = 22.dp) { Mando.aleatorio() }
            BotonIcono(if (estado.repetir == com.nocheconfy.apolus.musica.Repetir.UNA) Ic.RepetirUna else Ic.Repetir, "Repetir", fondo = Color.Transparent,
                color = if (estado.repetir != com.nocheconfy.apolus.musica.Repetir.NO) Color.White else A.Tenue, iconoTam = 22.dp) { Mando.repetir() }
        }
        if (hayAparatos()) BotonAparatos(tam = 44.dp, iconoTam = 22.dp, fondo = Color.Transparent)
    }
}

/** El aviso pequeño de [Avisos]: aparece, se queda dos segundos y se va. */
@Composable
fun Aviso(modifier: Modifier = Modifier) {
    val texto = Avisos.texto
    // al irse, el aviso se desvanece con su texto (si no, quedaba un momento una pastilla blanca vacía)
    val ultimo = remember { arrayOf("") }
    if (texto != null) ultimo[0] = texto
    LaunchedEffect(Avisos.vez) {
        if (texto != null) { kotlinx.coroutines.delay(2200); Avisos.quitar() }
    }
    AnimatedVisibility(texto != null, modifier, enter = fadeIn() + slideInVertically { it / 2 }, exit = fadeOut()) {
        Text(
            ultimo[0], style = cuerpo(14, Color.Black, FontWeight.SemiBold), maxLines = 2,
            modifier = Modifier.padding(horizontal = 24.dp).clip(RoundedCornerShape(20.dp)).background(Color.White)
                .padding(horizontal = 16.dp, vertical = 10.dp),
        )
    }
}

private fun iconoDe(s: Seccion): ImageVector = when (s) {
    Seccion.Inicio -> Ic.Casa
    Seccion.Buscar -> Ic.Lupa
    Seccion.Biblioteca -> Ic.Biblioteca
    Seccion.Tu -> Ic.Persona
}
