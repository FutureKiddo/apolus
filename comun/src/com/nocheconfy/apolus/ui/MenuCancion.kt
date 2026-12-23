// El menú de una canción, el mismo en toda la app (las filas de las listas, las tarjetas, el mejor resultado, la cola,
// la barra de abajo del PC): en el PC, con el botón derecho (sale donde está el ratón, como en Spotify, y «Añadir a una
// lista» abre otro al lado); en el móvil y la tablet, manteniendo el dedo encima (sube de abajo, como el «⋯» del
// reproductor).
//
// Lo que tiene: reproducirla ahora (sin perder la cola; si mandas otro aparato, suena allí), reproducirla en tus otros
// aparatos del Enlace, ponerla la siguiente, añadirla a la cola (o quitarla, en la cola), añadirla a una de tus listas
// (o a una nueva), quitarla de la lista en la que estás, Me gusta, guardarla en el aparato, ir a su artista (o a cada
// uno, si son varios) y a su álbum, y copiar su enlace.
package com.nocheconfy.apolus.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToDownIgnoreConsumed
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.layoutId
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nocheconfy.apolus.datos.Biblioteca
import com.nocheconfy.apolus.datos.Cancion
import com.nocheconfy.apolus.datos.Descargas
import com.nocheconfy.apolus.datos.EnRed
import com.nocheconfy.apolus.datos.Favoritas
import com.nocheconfy.apolus.datos.Mezclas
import com.nocheconfy.apolus.enlace.Enlace
import com.nocheconfy.apolus.musica.Mando
import com.nocheconfy.apolus.plataforma.Atras
import com.nocheconfy.apolus.plataforma.Dispositivo
import com.nocheconfy.apolus.plataforma.LocalContexto
import com.nocheconfy.apolus.plataforma.conDel
import com.nocheconfy.apolus.plataforma.conEl
import com.nocheconfy.apolus.plataforma.este
import com.nocheconfy.apolus.red.Red
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

object MenuCancion {
    /**
     * Lo que se ha pedido: la canción; dónde (en la ventana: con el ratón, el menú sale ahí; null = sube de abajo); la
     * lista tuya en la que está (para «Quitar de esta lista») y su sitio en la cola (para «Quitar de la cola»).
     */
    class Peticion(val c: Cancion, val donde: Offset?, val lista: String?, val enCola: Int?)

    var abierto by mutableStateOf<Peticion?>(null)
        private set

    fun abrir(c: Cancion, donde: Offset?, lista: String? = null, enCola: Int? = null) {
        abierto = Peticion(c, donde, lista, enCola)
    }

    fun cerrar() {
        abierto = null
    }
}

/** Para las capturas: con qué parte abierta sale el menú («listas», «artistas» o null). */
object MenuCancionDePrueba {
    var sub: String? = null
}

/** La lista tuya (de tu Biblioteca) de la página en la que están las filas: para «Quitar de esta lista». */
val LocalListaDeCancion = compositionLocalOf<String?> { null }

/**
 * Abre el menú de [c]: con el botón derecho del ratón (sale donde está el ratón) o manteniendo el dedo encima (sube de
 * abajo; al soltar no se toca la canción ni se desliza). [enCola]: su sitio en la cola, si es una fila de la cola. Va
 * antes que el `clickable` (o el `pulsable`) de lo que se toca: así se queda con el gesto cuando abre el menú.
 */
fun Modifier.menuCancion(c: Cancion, enCola: Int? = null): Modifier = composed {
    val lista = LocalListaDeCancion.current
    val vibrar = LocalHapticFeedback.current
    val sitio = remember { arrayOfNulls<LayoutCoordinates>(1) }
    val cancion by rememberUpdatedState(c)
    onGloballyPositioned { sitio[0] = it }.pointerInput(lista, enCola) {
        awaitEachGesture {
            // (no awaitFirstDown: con ratón, solo despierta con el botón izquierdo)
            var bajada: PointerEvent
            do bajada = awaitPointerEvent(PointerEventPass.Initial)
            while (bajada.type != PointerEventType.Press || bajada.changes.none { it.changedToDownIgnoreConsumed() })
            val primero = bajada.changes.first { it.changedToDownIgnoreConsumed() }
            // el botón derecho: el menú, donde está el ratón
            if (bajada.buttons.isSecondaryPressed) {
                primero.consume()
                val donde = sitio[0]?.takeIf { it.isAttached }?.localToWindow(primero.position) ?: Offset.Zero
                MenuCancion.abrir(cancion, donde, lista, enCola)
                return@awaitEachGesture
            }
            // con el botón izquierdo, nada (mantenerlo apretado no abre nada, como en el PC de siempre)
            if (primero.type == PointerType.Mouse) return@awaitEachGesture
            // el dedo: si se levanta o se mueve (para deslizar la lista) antes de tiempo, no era para el menú
            val antes = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                while (true) {
                    val e = awaitPointerEvent(PointerEventPass.Initial)
                    val ch = e.changes.firstOrNull { it.id == primero.id } ?: break
                    if (!ch.pressed || ch.isConsumed || (ch.position - primero.position).getDistance() > viewConfiguration.touchSlop) break
                }
                true
            }
            if (antes != null) return@awaitEachGesture
            vibrar.performHapticFeedback(HapticFeedbackType.LongPress)
            MenuCancion.abrir(cancion, null, lista, enCola)
            // lo que queda del gesto (levantar el dedo) ya no es un toque
            while (true) {
                val e = awaitPointerEvent(PointerEventPass.Initial)
                e.changes.forEach { it.consume() }
                if (e.changes.none { it.pressed }) break
            }
        }
    }
}

// ---------------------------------------------------------------- lo que hay en el menú

private sealed interface EntradaMenu

private class OpcionMenu(
    val icono: ImageVector, val texto: String, val detalle: String? = null, val activa: Boolean = false,
    /** abre otra parte del menú («listas» o «artistas») en vez de hacer algo */
    val sub: String? = null,
    val alTocar: (() -> Unit)? = null,
) : EntradaMenu

private data object RayaMenu : EntradaMenu

private fun esteAparato(): String = Dispositivo.este.replaceFirstChar { it.uppercase() }

/** El enlace de la canción en YouTube Music (las de internet). */
private fun enlaceDe(c: Cancion) = "https://music.youtube.com/watch?v=${c.red}"

/** Los artistas de la canción, cada uno por separado («Duki, Bizarrap» → Duki y Bizarrap). */
private fun artistasDe(c: Cancion): List<String> =
    partesArtistas(c.artista).filter { it.second }.map { it.first.trim() }.filter { it.isNotEmpty() }.distinct()
        .ifEmpty { listOf(c.artistaPrincipal) }

/** Para ir a otra página desde el menú: cierra el reproductor y la pantalla completa si estaban abiertos. */
private inline fun irA(nav: Navegacion, abrir: () -> Unit) {
    PantallaCompleta.si = false
    nav.reproductor = false
    abrir()
}

@Composable
private fun opciones(q: MenuCancion.Peticion, nav: Navegacion, quitarGuardada: (Cancion) -> Unit): List<EntradaMenu> {
    val c = q.c
    val cerrar = MenuCancion::cerrar
    val estado by Mando.estado.collectAsState()
    val aparatos by Enlace.aparatos.collectAsState()
    val ctl by Enlace.controlando.collectAsState()
    val favoritas by Favoritas.datos.collectAsState()
    val todas by Biblioteca.canciones.collectAsState()
    val mezclas by Mezclas.mezclas.collectAsState()
    val progreso by Descargas.progreso.collectAsState()
    val guardadas by EnRed.guardadas.collectAsState()
    val ctx = LocalContexto.current
    val portapapeles = LocalClipboardManager.current
    val album = remember(c.id, todas) { albumDe(c, todas) }
    val artistas = remember(c.artista) { artistasDe(c) }
    val enLista = q.lista?.let { id -> mezclas.firstOrNull { it.id == id } }?.takeIf { m -> m.tipo == "spotify" && m.canciones.any { it.id == c.id } }
    return buildList {
        // ---- dónde y cuándo suena
        if (estado.cancion?.id != c.id) add(OpcionMenu(Ic.Play, "Reproducir ahora", ctl?.let { "En «${Enlace.nombreDe(it)}»" }) {
            cerrar(); Mando.ahora(c)
        })
        if (ctl != null) add(OpcionMenu(iconoDeAparato(Enlace.tipoDe(null)), "Reproducir aquí", esteAparato()) {
            cerrar(); Enlace.tocarEn(null, listOf(c), 0, c.titulo)
        })
        for (a in aparatos.filter { it.conectado && it.id != ctl }) add(
            OpcionMenu(iconoDeAparato(a.tipo), "Reproducir en «${a.nombre}»", if (a.suena?.sonando == true) "Ahora suena algo allí" else null) {
                cerrar(); Enlace.tocarEn(a.id, listOf(c), 0, c.titulo)
            }
        )
        add(OpcionMenu(Ic.Avanzar, "Poner la siguiente") { cerrar(); Mando.despues(c); Avisos.decir("«${c.titulo}» sonará la siguiente") })
        add(OpcionMenu(Ic.Cola, "Añadir a la cola") { cerrar(); Mando.alFinal(c); Avisos.decir("«${c.titulo}», al final de la cola") })
        if (q.enCola != null) add(OpcionMenu(Ic.Menos, "Quitar de la cola") { cerrar(); Mando.quitar(q.enCola) })
        add(RayaMenu)
        // ---- tuya
        add(OpcionMenu(Ic.Anadir, "Añadir a una lista", sub = "listas"))
        if (enLista != null) add(OpcionMenu(Ic.Papelera, "Quitar de esta lista", enLista.titulo) {
            cerrar(); Mezclas.quitarCancion(enLista.id, c.id); Avisos.decir("Quitada de «${enLista.titulo}»")
        })
        val gusta = c.id in favoritas
        add(OpcionMenu(if (gusta) Ic.Corazon else Ic.CorazonLinea, if (gusta) "Quitar de Me gusta" else "Me gusta", activa = gusta) {
            cerrar()
            EnRed.recordar(listOf(c))
            Favoritas.alternar(c.id)
            Avisos.decir(if (gusta) "Quitada de tus favoritas" else "Añadida a tus favoritas")
        })
        if (c.red != null && Red.disponible) {
            val guardada = guardadas.firstOrNull { it.id == c.id }
            val bajando = progreso[c.id]
            val en = Dispositivo.conEl
            add(when {
                guardada != null -> OpcionMenu(Ic.Hecho, "Guardada en $en", "Quitarla y dejar sitio", activa = true) { cerrar(); quitarGuardada(guardada) }
                bajando != null -> OpcionMenu(Ic.Descargar, "Guardando en $en…", "${(bajando * 100).toInt()} %")
                else -> OpcionMenu(Ic.Descargar, "Guardar en $en", "Para escucharla sin internet") {
                    cerrar(); Descargas.guardar(ctx, c); Avisos.decir("Guardando «${c.titulo}» en $en…")
                }
            })
        }
        add(RayaMenu)
        // ---- ir a…
        if (artistas.size > 1) add(OpcionMenu(Ic.Persona, "Ir al artista", artistas.joinToString(", "), sub = "artistas"))
        else add(OpcionMenu(Ic.Persona, "Ir al artista", artistas.first()) { cerrar(); irA(nav) { abrirArtistaPorNombre(nav, artistas.first()) } })
        if (album != null) add(OpcionMenu(Ic.Disco, "Ir al álbum", album.titulo) {
            cerrar(); irA(nav) { nav.abrir(Pagina.Lista(album.artista, album.titulo, album.canciones)) }
        })
        if (c.red != null) add(OpcionMenu(Ic.Cadena, "Copiar el enlace", "De YouTube Music") {
            cerrar(); portapapeles.setText(AnnotatedString(enlaceDe(c))); Avisos.decir("Enlace copiado")
        })
    }
}

/** Lo de dentro de «Ir al artista» cuando son varios: uno por fila. */
private fun opcionesArtistas(c: Cancion, nav: Navegacion): List<OpcionMenu> = artistasDe(c).map { n ->
    OpcionMenu(Ic.Persona, n) { MenuCancion.cerrar(); irA(nav) { abrirArtistaPorNombre(nav, n) } }
}

/** Añade [c] a [m] (o dice que ya estaba). */
private fun anadirA(m: Mezclas.Mezcla, c: Cancion) {
    MenuCancion.cerrar()
    Avisos.decir(if (Mezclas.anadirCancion(m.id, c)) "Añadida a «${m.titulo}»" else "Ya estaba en «${m.titulo}»")
}

/** Una lista nueva con [c] (sin nombre: «Mi lista n.º N»). */
private fun crearCon(nombre: String, c: Cancion) {
    MenuCancion.cerrar()
    val m = Mezclas.crearLista(nombre, listOf(c))
    Avisos.decir(if (m == null) "Espera un momento: aún se están leyendo tus listas" else "Lista «${m.titulo}» creada con «${c.titulo}»")
}

// ---------------------------------------------------------------- la capa (encima de todo)

/** El menú de una canción, si hay uno pedido: flotante (ratón) o desde abajo (dedo). Va encima de todo lo demás. */
@Composable
fun CapaMenuCancion(nav: Navegacion) {
    val p = MenuCancion.abierto
    Atras(p != null) { MenuCancion.cerrar() }
    // la última pedida, para que el menú se vaya con su animación
    val ultima = remember { arrayOfNulls<MenuCancion.Peticion>(1) }
    if (p != null) ultima[0] = p
    // quitar una canción guardada se pregunta antes (y el menú ya se ha cerrado)
    var quitar by remember { mutableStateOf<Cancion?>(null) }
    val ctx = LocalContexto.current
    val alcance = rememberCoroutineScope()
    var origen by remember { mutableStateOf(Offset.Zero) }
    val q = p ?: ultima[0]
    Box(Modifier.fillMaxSize().onGloballyPositioned { origen = it.positionInWindow() }) {
        if (q != null) {
            if (q.donde != null) MenuFlotante(q, p != null, q.donde - origen, nav) { quitar = it }
            else HojaCancion(q, p != null, nav) { quitar = it }
        }
    }
    quitar?.let { g ->
        Confirmar(
            "¿Quitarla ${Dispositivo.conDel}?",
            "«${g.titulo}» deja de ocupar espacio y sale de tu Biblioteca. La puedes seguir escuchando por internet.",
            "Quitar", { quitar = null },
        ) {
            quitar = null
            alcance.launch { Descargas.borrar(ctx, g) }
        }
    }
}

// ---------------------------------------------------------------- en el PC: donde está el ratón

private val FondoFlotante = Color(0xFF232327)

@Composable
private fun MenuFlotante(q: MenuCancion.Peticion, abierto: Boolean, donde: Offset, nav: Navegacion, quitarGuardada: (Cancion) -> Unit) {
    val entradas = opciones(q, nav, quitarGuardada)
    // la parte de al lado («listas», «artistas») y a qué altura del menú está su fila
    var sub by remember(q) { mutableStateOf(MenuCancionDePrueba.sub) }
    val alturas = remember(q) { mutableStateMapOf<String, Float>() }
    var arriba by remember(q) { mutableFloatStateOf(0f) }
    // pasando el ratón por una fila con «›» se abre su parte (un momento después, para poder ir en diagonal hacia ella)
    var encimaDe by remember(q) { mutableStateOf<OpcionMenu?>(null) }
    var enSub by remember(q) { mutableStateOf(false) }
    LaunchedEffect(encimaDe, enSub) {
        if (enSub) return@LaunchedEffect
        val o = encimaDe ?: return@LaunchedEffect
        if (o.sub == sub) return@LaunchedEffect
        delay(if (o.sub != null) 120 else 300)
        sub = o.sub
    }
    val visible = remember(q) { MutableTransitionState(false) }.apply { targetState = abierto }

    // fuera del menú: un toque (o la rueda) lo cierra, y no llega a lo de debajo
    if (abierto) Box(
        Modifier.fillMaxSize().pointerInput(Unit) {
            awaitPointerEventScope {
                while (true) {
                    val e = awaitPointerEvent()
                    if (e.type == PointerEventType.Press || e.type == PointerEventType.Scroll) {
                        e.changes.forEach { it.consume() }
                        MenuCancion.cerrar()
                    }
                }
            }
        }
    )
    Layout(
        content = {
            AnimatedVisibility(
                visible, Modifier.layoutId("menu"),
                enter = fadeIn(tween(110)) + scaleIn(tween(170, easing = Salida), initialScale = 0.96f, transformOrigin = TransformOrigin(0f, 0f)),
                exit = fadeOut(tween(90)),
            ) {
                PanelFlotante(264.dp, Modifier.onGloballyPositioned { arriba = it.positionInWindow().y }) {
                    for (e in entradas) when (e) {
                        RayaMenu -> Box(Modifier.padding(horizontal = 10.dp, vertical = 4.dp).fillMaxWidth().height(1.dp).background(Color.White.copy(alpha = 0.08f)))
                        is OpcionMenu -> FilaFlotante(
                            e, abiertaSub = e.sub != null && e.sub == sub,
                            modifier = if (e.sub != null) Modifier.onGloballyPositioned { alturas[e.sub] = it.positionInWindow().y } else Modifier,
                            alEncima = { si -> if (si) encimaDe = e else if (encimaDe === e) encimaDe = null },
                        ) { if (e.sub != null) sub = e.sub else e.alTocar?.invoke() }
                    }
                }
            }
            AnimatedVisibility(abierto && sub != null, Modifier.layoutId("lado"), enter = fadeIn(tween(110)), exit = fadeOut(tween(80))) {
                val toque = remember { MutableInteractionSource() }
                val dentro by toque.collectIsHoveredAsState()
                LaunchedEffect(dentro) { enSub = dentro }
                PanelFlotante(if (sub == "listas") 300.dp else 240.dp, Modifier.hoverable(toque)) {
                    when (sub) {
                        "listas" -> ElegirLista(q.c, compacta = true)
                        "artistas" -> for (o in opcionesArtistas(q.c, nav)) FilaFlotante(o, false, Modifier, {}) { o.alTocar?.invoke() }
                    }
                }
            }
        },
        modifier = Modifier.fillMaxSize(),
    ) { medibles, cons ->
        val libre = cons.copy(minWidth = 0, minHeight = 0)
        val ancho = cons.maxWidth
        val alto = cons.maxHeight
        // (lo que no se ve, ya ido con su animación, ni siquiera está: el menú, o su parte de al lado)
        val a = medibles.firstOrNull { it.layoutId == "menu" }?.measure(libre) ?: return@Layout layout(ancho, alto) {}
        val b = medibles.firstOrNull { it.layoutId == "lado" }?.measure(libre)
        val m = 8.dp.roundToPx()
        val hueco = 4.dp.roundToPx()
        // como los menús de Windows: a la derecha y abajo del ratón; si no cabe, al otro lado
        var x = donde.x.roundToInt()
        var y = donde.y.roundToInt()
        if (x + a.width > ancho - m) x = (x - a.width).coerceAtLeast(m)
        if (y + a.height > alto - m) y = (alto - m - a.height).coerceAtLeast(m)
        // la parte de al lado, a la altura de su fila (a la derecha; si no cabe, a la izquierda)
        layout(ancho, alto) {
            a.place(x, y)
            if (b != null) {
                var bx = x + a.width + hueco
                if (bx + b.width > ancho - m) bx = (x - b.width - hueco).coerceAtLeast(m)
                val fila = sub?.let { alturas[it] }?.let { it - arriba } ?: 0f
                val by = (y + fila.roundToInt() - 4.dp.roundToPx()).coerceAtMost(alto - m - b.height).coerceAtLeast(m)
                b.place(bx, by)
            }
        }
    }
}

@Composable
private fun PanelFlotante(ancho: Dp, modifier: Modifier = Modifier, contenido: @Composable ColumnScope.() -> Unit) {
    val forma = RoundedCornerShape(12.dp)
    Column(
        modifier.width(ancho).shadow(24.dp, forma).clip(forma).background(FondoFlotante)
            // lo que se toca dentro (también entre filas) no cierra el menú
            .pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent() } }
            .padding(4.dp),
        content = contenido,
    )
}

@Composable
private fun FilaFlotante(o: OpcionMenu, abiertaSub: Boolean, modifier: Modifier, alEncima: (Boolean) -> Unit, alTocar: () -> Unit) {
    val toque = remember { MutableInteractionSource() }
    val encima by toque.collectIsHoveredAsState()
    val avisar by rememberUpdatedState(alEncima)
    LaunchedEffect(encima) { avisar(encima) }
    val apagada = o.alTocar == null && o.sub == null
    Row(
        modifier.fillMaxWidth().height(if (o.detalle != null) 46.dp else 38.dp).clip(RoundedCornerShape(8.dp))
            .background(if ((encima || abiertaSub) && !apagada) Color.White.copy(alpha = 0.08f) else Color.Transparent)
            .hoverable(toque)
            .then(if (!apagada) Modifier.clickable(toque, null, onClick = alTocar) else Modifier)
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(o.icono, null, Modifier.size(18.dp), tint = if (o.activa) A.Acento else A.Suave)
        Column(Modifier.weight(1f).padding(start = 12.dp, end = 6.dp)) {
            Text(o.texto, style = cuerpo(14, if (apagada) A.Suave else A.Texto, FontWeight.Medium), maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (o.detalle != null) Text(o.detalle, style = cuerpo(12, A.Tenue), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (o.sub != null) Icon(Ic.Derecha, null, Modifier.size(14.dp), tint = A.Suave)
    }
}

// ---------------------------------------------------------------- con el dedo: desde abajo

@Composable
private fun BoxScope.HojaCancion(q: MenuCancion.Peticion, abierto: Boolean, nav: Navegacion, quitarGuardada: (Cancion) -> Unit) {
    AnimatedVisibility(abierto, Modifier.matchParentSize(), enter = fadeIn(tween(200)), exit = fadeOut(tween(180))) {
        Box(
            Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.55f))
                .clickable(remember { MutableInteractionSource() }, null) { MenuCancion.cerrar() }
        )
    }
    AnimatedVisibility(
        abierto, Modifier.align(Alignment.BottomCenter),
        enter = slideInVertically(tween(320, easing = Salida)) { it } + fadeIn(tween(200)),
        exit = slideOutVertically(tween(240)) { it } + fadeOut(tween(200)),
    ) {
        ContenidoHojaCancion(q, nav, quitarGuardada)
    }
}

/** Lo de dentro de la hoja (aparte, para verlo en las capturas). */
@Composable
internal fun ContenidoHojaCancion(q: MenuCancion.Peticion, nav: Navegacion, quitarGuardada: (Cancion) -> Unit) {
    val c = q.c
    var pagina by remember(q) { mutableStateOf(MenuCancionDePrueba.sub ?: "") }
    Atras(pagina.isNotEmpty()) { pagina = "" }
    val entradas = opciones(q, nav, quitarGuardada)
    val alto = com.nocheconfy.apolus.plataforma.pantalla().alto
    Column(
        Modifier.widthIn(max = 560.dp).fillMaxWidth().heightIn(max = (alto * 0.86f).dp)
            .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)).background(Color(0xFA1B1B1F))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
            .navigationBarsPadding().imePadding().padding(top = 8.dp, bottom = 10.dp),
    ) {
        Box(
            Modifier.align(Alignment.CenterHorizontally).size(36.dp, 4.dp).clip(RoundedCornerShape(2.dp))
                .background(Color.White.copy(alpha = 0.28f))
        )
        // la canción (en «listas» y «artistas», con su flecha para volver)
        Row(Modifier.padding(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            if (pagina.isNotEmpty()) Box(
                Modifier.padding(end = 10.dp).size(36.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.09f)).clickable { pagina = "" },
                contentAlignment = Alignment.Center,
            ) { Icon(Ic.Atras, "Volver", Modifier.size(18.dp), tint = A.Texto) }
            Portada(c, Modifier.size(52.dp), lado = 128, forma = esquinas(12))
            Column(Modifier.weight(1f).padding(start = 14.dp)) {
                Text(
                    when (pagina) { "listas" -> "Añadir a una lista"; "artistas" -> "Ir al artista"; else -> c.titulo },
                    style = titulo(18), maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                Text(if (pagina.isEmpty()) c.artista else "${c.titulo} · ${c.artista}", style = cuerpo(14, A.Suave), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        SeparadorMenu()
        AnimatedContent(
            pagina,
            transitionSpec = {
                val adelante = targetState.isNotEmpty()
                (slideInHorizontally(tween(260, easing = Salida)) { if (adelante) it / 3 else -it / 3 } + fadeIn(tween(200))) togetherWith
                    (slideOutHorizontally(tween(200)) { if (adelante) -it / 3 else it / 3 } + fadeOut(tween(150)))
            },
            label = "hoja",
        ) { pg ->
            when (pg) {
                "listas" -> ElegirLista(c, compacta = false)
                "artistas" -> Column(Modifier.verticalScroll(rememberScrollState())) {
                    for (o in opcionesArtistas(c, nav)) FilaMenu(o.icono, o.texto, alTocar = o.alTocar)
                }
                else -> Column(Modifier.verticalScroll(rememberScrollState())) {
                    for (e in entradas) when (e) {
                        RayaMenu -> SeparadorMenu()
                        is OpcionMenu -> FilaMenu(
                            e.icono, e.texto, e.detalle, activo = e.activa,
                            derecha = if (e.sub != null) ({ Icon(Ic.Derecha, null, Modifier.size(16.dp), tint = A.Suave) }) else null,
                            alTocar = if (e.sub != null) ({ pagina = e.sub }) else e.alTocar,
                        )
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------- «Añadir a una lista»

/** Tus listas para añadir [c] (con «Nueva lista» arriba). [compacta]: la del PC, al lado del menú. */
@Composable
private fun ElegirLista(c: Cancion, compacta: Boolean) {
    val mezclas by Mezclas.mezclas.collectAsState()
    val listas = remember(mezclas) { Mezclas.listasTuyas() }
    var buscado by remember { mutableStateOf("") }
    var nueva by remember { mutableStateOf<String?>(null) }
    val vistas = remember(listas, buscado) {
        val b = Biblioteca.normal(buscado)
        if (b.isEmpty()) listas else listas.filter { Biblioteca.normal(it.titulo).contains(b) }
    }
    Column {
        if (listas.size > 6) CampoMenu(buscado, { buscado = it }, "Buscar una lista", Ic.Lupa, compacta)
        val n = nueva
        if (n == null) FilaDeLista(compacta, Ic.Anadir, "Nueva lista", "Con esta canción", null) { nueva = "" }
        else CampoMenu(
            n, { nueva = it.take(60) }, Mezclas.nombreNuevo(), Ic.Anadir, compacta, enfocar = true,
            boton = "Crear", alAceptar = { crearCon(n, c) }, alCancelar = { nueva = null },
        )
        if (listas.isEmpty()) Text(
            "Aún no tienes listas: haz la primera con esta canción.", style = cuerpo(13, A.Tenue),
            modifier = Modifier.padding(horizontal = if (compacta) 12.dp else 24.dp, vertical = 10.dp),
        )
        else if (vistas.isEmpty()) Text(
            "Ninguna se llama así", style = cuerpo(13, A.Tenue),
            modifier = Modifier.padding(horizontal = if (compacta) 12.dp else 24.dp, vertical = 10.dp),
        )
        LazyColumn(Modifier.heightIn(max = if (compacta) 340.dp else 420.dp)) {
            items(vistas, key = { it.id }) { m ->
                val ya = m.canciones.any { it.id == c.id }
                FilaDeLista(compacta, null, m.titulo, if (ya) "Ya está aquí" else cuantas(m.canciones.size), m, ya) { anadirA(m, c) }
            }
        }
    }
}

/** Una fila de «Añadir a una lista»: su portada (o un icono) y su nombre; ✓ si la canción ya está en ella. */
@Composable
private fun FilaDeLista(
    compacta: Boolean, icono: ImageVector?, nombre: String, detalle: String, m: Mezclas.Mezcla?, ya: Boolean = false, alTocar: () -> Unit,
) {
    val toque = remember { MutableInteractionSource() }
    val encima by toque.collectIsHoveredAsState()
    val lado = if (compacta) 36.dp else 46.dp
    Row(
        Modifier.fillMaxWidth().padding(horizontal = if (compacta) 0.dp else 6.dp).clip(RoundedCornerShape(if (compacta) 8.dp else 14.dp))
            .background(if (encima) Color.White.copy(alpha = 0.08f) else Color.Transparent)
            .hoverable(toque).clickable(toque, null, onClick = alTocar)
            .padding(horizontal = if (compacta) 8.dp else 14.dp, vertical = if (compacta) 5.dp else 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (m != null) PortadaMezcla(m, Modifier.size(lado), conNombre = false, forma = esquinas(if (compacta) 6 else 10))
        else Box(Modifier.size(lado).clip(RoundedCornerShape(if (compacta) 6.dp else 10.dp)).background(Color.White.copy(alpha = 0.10f)), contentAlignment = Alignment.Center) {
            Icon(icono ?: Ic.Anadir, null, Modifier.size(if (compacta) 18.dp else 22.dp), tint = A.Texto)
        }
        Column(Modifier.weight(1f).padding(start = 12.dp, end = 6.dp)) {
            Text(nombre, style = cuerpo(if (compacta) 14 else 15, A.Texto, FontWeight.Medium), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(detalle, style = cuerpo(12, A.Tenue), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (ya) Icon(Ic.Hecho, null, Modifier.size(18.dp), tint = A.Acento)
    }
}

/** El campo de texto del menú (buscar una lista o el nombre de la nueva), con su botón si lo lleva. */
@Composable
private fun CampoMenu(
    texto: String, alCambiar: (String) -> Unit, pista: String, icono: ImageVector, compacta: Boolean, enfocar: Boolean = false,
    boton: String? = null, alAceptar: () -> Unit = {}, alCancelar: () -> Unit = {},
) {
    val foco = remember { FocusRequester() }
    if (enfocar) LaunchedEffect(Unit) { runCatching { foco.requestFocus() } }
    Row(
        Modifier.fillMaxWidth().padding(horizontal = if (compacta) 0.dp else 12.dp, vertical = 4.dp).height(if (compacta) 40.dp else 50.dp)
            .clip(RoundedCornerShape(if (compacta) 8.dp else 25.dp)).background(Color.White.copy(alpha = 0.08f))
            .padding(start = 12.dp, end = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(icono, null, Modifier.size(16.dp), tint = A.Suave)
        Box(Modifier.weight(1f)) {
            if (texto.isEmpty()) Text(pista, style = cuerpo(14, A.Tenue), maxLines = 1, overflow = TextOverflow.Ellipsis)
            BasicTextField(
                texto, alCambiar,
                Modifier.fillMaxWidth().focusRequester(foco).onPreviewKeyEvent { e ->
                    if (e.type != KeyEventType.KeyDown) false
                    else when (e.key) {
                        Key.Enter, Key.NumPadEnter -> { alAceptar(); true }
                        Key.Escape -> { alCancelar(); true }
                        else -> false
                    }
                },
                singleLine = true, textStyle = cuerpo(14, A.Texto), cursorBrush = SolidColor(A.Texto),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { alAceptar() }),
            )
        }
        if (boton != null) Box(
            Modifier.height(if (compacta) 30.dp else 38.dp).clip(CircleShape).background(Color.White).clickable(onClick = alAceptar)
                .padding(horizontal = 14.dp),
            contentAlignment = Alignment.Center,
        ) { Text(boton, style = cuerpo(13, Color.Black, FontWeight.SemiBold)) }
    }
}
