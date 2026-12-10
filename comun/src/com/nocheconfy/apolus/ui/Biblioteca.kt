// Biblioteca (canciones, álbumes, artistas y carpetas del móvil, más lo guardado de internet), Buscar (en el móvil y,
// en la versión personal, en YouTube Music) y la página de una lista (Eco, Olimpo, un álbum, un artista, una carpeta…).
package com.nocheconfy.apolus.ui

import com.nocheconfy.apolus.plataforma.LocalContexto
import com.nocheconfy.apolus.plataforma.Dispositivo
import com.nocheconfy.apolus.plataforma.pantalla

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import com.nocheconfy.apolus.datos.Biblioteca
import com.nocheconfy.apolus.red.Red
import com.nocheconfy.apolus.red.TipoRed
import kotlinx.coroutines.delay
import com.nocheconfy.apolus.musica.EstadoMusica
import com.nocheconfy.apolus.musica.Mando

private enum class Tipo(val nombre: String) { Listas("Listas"), Canciones("Canciones"), Albumes("Álbumes"), Artistas("Artistas"), Carpetas("Carpetas") }

@Composable
fun BibliotecaPantalla(nav: Navegacion, estado: EstadoMusica) {
    val canciones by Biblioteca.canciones.collectAsState()
    var tipo by rememberSaveable { mutableStateOf(Tipo.Albumes) }
    var filtro by rememberSaveable { mutableStateOf("") }
    val filtradas = remember(canciones, filtro) { if (filtro.isBlank()) canciones else Biblioteca.buscar(canciones, filtro) }
    val albumes = remember(filtradas) { Biblioteca.albumes(filtradas) }
    val artistas = remember(filtradas) { Biblioteca.artistas(filtradas) }
    val carpetas = remember(filtradas) { Biblioteca.carpetas(filtradas) }
    val favs by com.nocheconfy.apolus.datos.Favoritas.datos.collectAsState()
    val musas = remember(canciones, favs) { favs.mapNotNull { Biblioteca.cancion(it) }.sortedBy { it.titulo.lowercase() } }
    val mezclas by com.nocheconfy.apolus.datos.Mezclas.mezclas.collectAsState()
    val mezclasGuardadas = mezclas.filter { it.guardada }
    val ctx = LocalContexto.current
    // las guardadas (y las traídas de Spotify) también sin internet, en la versión de la tienda
    LaunchedEffect(Unit) { com.nocheconfy.apolus.datos.Mezclas.cargar(ctx) }

    LazyVerticalGrid(
        GridCells.Adaptive(160.dp), Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = RellenoAbajo),
        horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column(Modifier.statusBarsPadding().padding(top = 14.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Text("Biblioteca", style = titulo(32))
                Buscador(filtro, { filtro = it }, "Buscar en tu biblioteca")
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(Tipo.entries.toList()) { t -> Pastilla(t.nombre, t == tipo) { tipo = t } }
                }
            }
        }
        when (tipo) {
            Tipo.Listas -> {
                item(key = "musas", span = { GridItemSpan(maxLineSpan) }) {
                    FilaGrupo("Musas", "Tus «Me gusta» · ${cuantas(musas.size)}", {
                        Box(Modifier.size(56.dp).clip(RoundedCornerShape(16.dp)).background(Color(0xFFE5486A)), contentAlignment = Alignment.Center) {
                            Icon(Ic.Corazon, null, Modifier.size(24.dp), tint = Color.White)
                        }
                    }) { nav.abrir(Pagina.Lista("Tus favoritas", "Musas", musas)) }
                }
                items(mezclasGuardadas, key = { it.id }, span = { GridItemSpan(maxLineSpan) }) { m ->
                    FilaGrupo(m.titulo, detalleLista(m), { PortadaMezcla(m, Modifier.size(56.dp), conNombre = false, forma = RoundedCornerShape(16.dp)) }) {
                        abrirMezcla(nav, m)
                    }
                }
                item(key = "spotify", span = { GridItemSpan(maxLineSpan) }) {
                    FilaGrupo("Traer de Spotify", "Tus listas y lo que has escuchado allí", {
                        Box(Modifier.size(56.dp).clip(RoundedCornerShape(16.dp)).background(A.VidrioFuerte), contentAlignment = Alignment.Center) {
                            Icon(Ic.Importar, null, Modifier.size(24.dp), tint = A.VerdeVivo)
                        }
                    }) { nav.abrir(Pagina.Spotify) }
                }
                if (mezclasGuardadas.isEmpty()) item(span = { GridItemSpan(maxLineSpan) }) {
                    Vacio("Las mezclas que guardes (Inicio › Tus mezclas) y las listas que traigas de Spotify se quedan aquí para siempre")
                }
            }
            Tipo.Canciones -> itemsIndexed(filtradas, key = { _, c -> c.id }, span = { _, _ -> GridItemSpan(maxLineSpan) }) { i, c ->
                FilaCancion(c, estado.cancion?.id == c.id) { Mando.tocar(filtradas, i, nombre = "Tu biblioteca") }
            }
            Tipo.Albumes -> items(albumes, key = { it.id }) { a ->
                Column(Modifier.entrada().pulsable(hundir = 0.96f, crecer = 1.02f) { nav.abrir(Pagina.Lista(a.artista, a.titulo, a.canciones)) }) {
                    Portada(a.canciones.first(), Modifier.fillMaxWidth().aspectRatio(1f), lado = 256, forma = esquinas(20))
                    Spacer(Modifier.height(8.dp))
                    Text(a.titulo, style = cuerpo(15, A.Texto, FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(a.artista, style = cuerpo(13, A.Tenue), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            Tipo.Artistas -> items(artistas, key = { it.nombre }, span = { GridItemSpan(maxLineSpan) }) { a ->
                FilaGrupo(a.nombre, cuantas(a.canciones.size), { Portada(a.canciones.first(), Modifier.size(56.dp), lado = 96, forma = CircleShape) }) {
                    nav.abrir(Pagina.Lista("Artista", a.nombre, a.canciones, circular = true))
                }
            }
            Tipo.Carpetas -> items(carpetas, key = { it.ruta }, span = { GridItemSpan(maxLineSpan) }) { k ->
                FilaGrupo(k.nombre, "${cuantas(k.canciones.size)} · " + if (k.ruta == com.nocheconfy.apolus.datos.EnRed.CARPETA) "suenan sin conexión" else k.ruta, {
                    Box(Modifier.size(56.dp).clip(RoundedCornerShape(16.dp)).background(A.VidrioFuerte), contentAlignment = Alignment.Center) {
                        Icon(Ic.Carpeta, null, Modifier.size(24.dp), tint = A.Texto)
                    }
                }) { nav.abrir(Pagina.Lista("Carpeta", k.nombre, k.canciones)) }
            }
        }
        if (canciones.isEmpty()) item(span = { GridItemSpan(maxLineSpan) }) { Vacio("Aún no hay música en tu ${Dispositivo.nombre}") }
    }
}

@Composable
private fun FilaGrupo(nombre: String, detalle: String, imagen: @Composable () -> Unit, alTocar: () -> Unit) {
    Row(Modifier.fillMaxWidth().entrada(10.dp).pulsable(hundir = 0.98f, alTocar = alTocar).padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        imagen()
        Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
            Text(nombre, style = cuerpo(16, A.Texto, FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(detalle, style = cuerpo(13, A.Tenue), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Icon(Ic.Derecha, null, Modifier.size(18.dp), tint = A.Tenue)
    }
}

/** El buscador: un campo de cristal con su lupa y su botón de borrar. [alBuscar]: la tecla «Buscar» del teclado. */
@Composable
fun Buscador(texto: String, alCambiar: (String) -> Unit, pista: String, enfocar: Boolean = false, alBuscar: (() -> Unit)? = null) {
    val foco = remember { FocusRequester() }
    val teclado = LocalSoftwareKeyboardController.current
    if (enfocar) LaunchedEffect(Unit) { foco.requestFocus() }
    Row(
        Modifier.then(if (LocalEscritorio.current) Modifier.widthIn(max = 620.dp) else Modifier).fillMaxWidth().height(52.dp)
            .vidrio(RoundedCornerShape(26.dp), A.VidrioFuerte).padding(start = 18.dp, end = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Ic.Lupa, null, Modifier.size(19.dp), tint = A.Suave)
        Box(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            if (texto.isEmpty()) Text(pista, style = cuerpo(15, A.Tenue), maxLines = 1, overflow = TextOverflow.Ellipsis)
            BasicTextField(
                texto, alCambiar, Modifier.fillMaxWidth().focusRequester(foco), singleLine = true,
                textStyle = cuerpo(16, A.Texto), cursorBrush = SolidColor(A.Texto),
                keyboardOptions = KeyboardOptions(imeAction = if (alBuscar != null) ImeAction.Search else ImeAction.Done),
                keyboardActions = KeyboardActions(onSearch = { alBuscar?.invoke(); teclado?.hide() }, onDone = { teclado?.hide() }),
            )
        }
        if (texto.isNotEmpty()) BotonIcono(Ic.Cerrar, "Borrar", tam = 34.dp, iconoTam = 15.dp) { alCambiar("") }
    }
}

enum class Donde(val nombre: String) { Todo("Todo"), Movil("En tu ${Dispositivo.nombre}"), Internet("Internet") }

/**
 * Lo que tienes buscado: fuera de la pantalla para que siga ahí al abrir un álbum y volver, o al ir a otra sección.
 * Las búsquedas recientes se guardan en el móvil (las 12 últimas).
 */
object Busqueda {
    var texto by mutableStateOf("")
    var donde by mutableStateOf(if (Red.disponible) Donde.Todo else Donde.Movil)
    /** lo último que se ha buscado en internet (al pulsar «Buscar» o una sugerencia) */
    var buscado by mutableStateOf("")
    var tipo by mutableStateOf(TipoRed.Canciones)
    val lista = LazyListState()

    val recientes: List<String> get() = com.nocheconfy.apolus.datos.Op.busquedasRecientes.v.split('\n').filter { it.isNotBlank() }

    fun apuntar(q: String) {
        val nuevas = (listOf(q) + recientes.filter { !it.equals(q, ignoreCase = true) }).take(12)
        com.nocheconfy.apolus.datos.Op.busquedasRecientes.poner(nuevas.joinToString("\n"))
    }

    fun olvidar(q: String) {
        com.nocheconfy.apolus.datos.Op.busquedasRecientes.poner(recientes.filter { it != q }.joinToString("\n"))
    }
}

@Composable
fun BuscarPantalla(nav: Navegacion, estado: EstadoMusica) {
    val canciones by Biblioteca.canciones.collectAsState()
    val teclado = LocalSoftwareKeyboardController.current
    var texto by Busqueda::texto
    var donde by Busqueda::donde
    var buscado by Busqueda::buscado
    var tipo by Busqueda::tipo
    var vuelta by remember { mutableIntStateOf(0) }
    val conInternet = Red.disponible && donde != Donde.Movil
    val resultados = remember(canciones, texto) { Biblioteca.buscar(canciones, texto) }
    val red = rememberBusquedaRed(if (conInternet) buscado else "", tipo, vuelta)
    val escribiendo = conInternet && texto.isNotBlank() && texto.trim() != buscado.trim()
    val sugerencias by produceState(emptyList<String>(), texto, escribiendo) {
        if (!escribiendo) { value = emptyList(); return@produceState }
        delay(220)
        value = Red.sugerencias(texto.trim())
    }
    val columnasAlbumes = ((pantalla().ancho - 40) / 175).coerceIn(2, 7)
    val ctx = LocalContexto.current
    val filas by com.nocheconfy.apolus.datos.Descubrir.filas.collectAsState()
    val pendientes by com.nocheconfy.apolus.datos.Descubrir.pendientes.collectAsState()
    LaunchedEffect(canciones.isNotEmpty()) { if (canciones.isNotEmpty()) com.nocheconfy.apolus.datos.Descubrir.pedir(ctx) }
    fun buscar(q: String) {
        texto = q
        buscado = q.trim()
        Busqueda.apuntar(q.trim())
        teclado?.hide()
    }
    LazyColumn(Modifier.fillMaxSize().anchoLectura(1280.dp), Busqueda.lista, contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = RellenoAbajo)) {
        item(key = "cabecera") {
            Column(Modifier.statusBarsPadding().padding(top = 14.dp, bottom = 10.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Text("Buscar", style = titulo(32))
                Buscador(
                    texto, { texto = it; if (it.isBlank()) buscado = "" },
                    if (Red.disponible) "Canciones, artistas, álbumes…" else "Busca en tu ${Dispositivo.nombre}", enfocar = buscado.isBlank(),
                    alBuscar = if (conInternet) ({ if (texto.isNotBlank()) buscar(texto) }) else null,
                )
                if (Red.disponible) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (d in Donde.entries) Pastilla(d.nombre, d == donde) { donde = d }
                }
            }
        }
        // mientras escribes: buscar lo escrito y lo que propone YouTube
        if (escribiendo) {
            item(key = "buscar-esto") { FilaSugerencia(texto.trim(), Ic.Globo, negrita = true, alRellenar = null) { buscar(texto) } }
            items(sugerencias.filter { it.trim() != texto.trim() }, key = { "s-$it" }) { q ->
                FilaSugerencia(q, Ic.Lupa, alRellenar = { texto = q }) { buscar(q) }
            }
        }
        if (donde != Donde.Internet && texto.isNotBlank()) {
            // en «Todo», solo las primeras del móvil (lo demás, en «En tu móvil»)
            val cuantasVer = if (donde == Donde.Todo && Red.disponible) 4 else 100
            item(key = "movil-cabecera") {
                Row(Modifier.padding(top = 10.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(if (Dispositivo.nombre == "PC") Ic.Pc else Ic.Movil, null, Modifier.size(16.dp), tint = A.Tenue)
                    Text("EN TU ${Dispositivo.nombre.uppercase()}", style = cuerpo(13, A.Tenue, FontWeight.Bold), modifier = Modifier.padding(start = 8.dp).weight(1f))
                    if (resultados.size > cuantasVer) Text("Ver las ${resultados.size}", style = cuerpo(13, A.Texto, FontWeight.SemiBold),
                        modifier = Modifier.clip(CircleShape).clickable { donde = Donde.Movil }.padding(horizontal = 8.dp, vertical = 4.dp))
                }
            }
            if (resultados.isEmpty()) item(key = "movil-vacio") { Vacio("Nada en tu ${Dispositivo.nombre} con «$texto»") }
            itemsIndexed(resultados.take(cuantasVer), key = { _, c -> "m-${c.id}" }) { i, c ->
                FilaCancion(c, estado.cancion?.id == c.id) { Mando.tocar(resultados, i, nombre = "Búsqueda") }
            }
        }
        if (conInternet && buscado.isNotBlank() && !escribiendo) {
            resultadosRed(red, tipo, buscado, estado.cancion?.id, nav, columnasAlbumes, alTipo = { tipo = it }, alReintentar = { vuelta++ })
        }
        // antes de escribir: las filas para descubrir (las que aún se hacen, con su sitio guardado)
        if (texto.isBlank()) {
            val hechas = filas.associateBy { it.clave }
            val orden = (filas.map { it.clave } + pendientes.map { it.clave }).distinct()
                .sortedBy { k -> listOf("porque-0", "tendencia", "artista", "porque-1").indexOf(k) }
            for (k in orden) {
                val f = hechas[k]
                val p = pendientes.firstOrNull { it.clave == k }
                item(key = "d-$k-${p?.titulo ?: f?.titulo}") {
                    if (p != null || f == null) FilaCargando(p?.kicker ?: "", p?.titulo ?: "", sangria = 20.dp)
                    else FilaDeCanciones(f.kicker, f.titulo, f.canciones, nav, estado, f.circular, sangria = 20.dp)
                }
            }
            if (orden.isNotEmpty()) item(key = "d-fin") { Spacer(Modifier.height(18.dp)) }
        }
        if (Red.disponible && texto.isBlank()) item(key = "ohana-canal") {
            FilaSugerencia("Ohana · canciones del canal", Ic.Globo, alRellenar = null) {
                nav.abrir(Pagina.CanalDeRed("https://www.youtube.com/@Ohana-xs7fb", "Ohana"))
            }
        }
        val recientes = if (Red.disponible) Busqueda.recientes else emptyList()
        if (texto.isBlank() && recientes.isNotEmpty()) {
            item(key = "recientes") {
                Text("BÚSQUEDAS RECIENTES", style = cuerpo(13, A.Tenue, FontWeight.Bold), modifier = Modifier.padding(top = 10.dp, bottom = 6.dp))
            }
            items(recientes, key = { "r-$it" }) { q ->
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable { buscar(q) }.padding(start = 6.dp, top = 2.dp, bottom = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Ic.Historial, null, Modifier.size(19.dp), tint = A.Suave)
                    Text(q, style = cuerpo(16, A.Texto), maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f).padding(horizontal = 14.dp, vertical = 12.dp))
                    BotonIcono(Ic.Cerrar, "Quitar", tam = 36.dp, iconoTam = 14.dp, fondo = Color.Transparent, color = A.Tenue) { Busqueda.olvidar(q) }
                }
            }
        } else if (texto.isBlank() && filas.isEmpty() && pendientes.isEmpty()) item(key = "pista") {
            Vacio(if (Red.disponible) "Busca en tu ${Dispositivo.nombre} y en YouTube Music" else "Escribe una canción, un artista o un álbum")
        }
    }
}

/** Una sugerencia: tocarla busca; la flecha la copia al buscador para seguir escribiendo. */
@Composable
private fun FilaSugerencia(q: String, icono: androidx.compose.ui.graphics.vector.ImageVector, negrita: Boolean = false,
                           alRellenar: (() -> Unit)?, alTocar: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable(onClick = alTocar).padding(start = 6.dp, top = 2.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icono, null, Modifier.size(19.dp), tint = A.Suave)
        Text(
            if (negrita) "Buscar «$q»" else q, style = cuerpo(16, A.Texto, if (negrita) FontWeight.SemiBold else FontWeight.Normal),
            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(horizontal = 14.dp, vertical = 12.dp),
        )
        if (alRellenar != null) BotonIcono(Ic.Rellenar, "Copiar al buscador", tam = 40.dp, iconoTam = 18.dp, fondo = Color.Transparent,
            color = A.Tenue) { alRellenar() }
    }
}

@Composable
fun ListaPantalla(p: Pagina.Lista, nav: Navegacion, estado: EstadoMusica) {
    val minutos = p.canciones.sumOf { it.duracion } / 60000
    val escritorio = LocalEscritorio.current
    val tabla = LocalFilaAncha.current
    val lado = if (escritorio) 0.dp else 10.dp
    val unAlbum = remember(p.canciones) { p.canciones.map { it.albumId }.distinct().size == 1 }
    androidx.compose.runtime.CompositionLocalProvider(LocalSinAlbum provides unAlbum) {
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = lado, end = lado, bottom = RellenoAbajo)) {
        if (escritorio) {
            item {
                val mezcla = p.mezcla?.let { com.nocheconfy.apolus.datos.Mezclas.mezcla(it) }
                CabeceraLista(p.kicker, p.titulo, "${cuantas(p.canciones.size)} · $minutos min", p.canciones.firstOrNull(), nav,
                    imagen = { m ->
                        if (mezcla != null) PortadaMezcla(mezcla, m, conNombre = false, forma = esquinas(10))
                        else Portada(p.canciones.firstOrNull(), m, lado = 640, forma = if (p.circular) CircleShape else esquinas(10))
                    },
                    alReproducir = { Mando.tocar(p.canciones, 0, nombre = p.titulo) },
                    alMezclar = { Mando.tocar(p.canciones, aleatorio = true, nombre = p.titulo) },
                    extra = { if (p.mezcla != null) { BotonGuardarMezcla(p.mezcla, 44.dp) { cerrarPagina(nav, p) }; AvisoMezcla(p.mezcla) } })
            }
            if (tabla) item { EncabezadoTabla(Modifier.padding(horizontal = 18.dp)) }
        } else item {
            Column(Modifier.statusBarsPadding().padding(horizontal = 10.dp, vertical = 14.dp)) {
                BotonIcono(Ic.Atras, "Volver") { nav.pila.removeAt(nav.pila.lastIndex) }
                Spacer(Modifier.height(22.dp))
                val mezcla = p.mezcla?.let { com.nocheconfy.apolus.datos.Mezclas.mezcla(it) }
                if (mezcla != null) {
                    PortadaMezcla(mezcla, Modifier.size(150.dp), conNombre = false)
                    Spacer(Modifier.height(16.dp))
                } else if (p.circular && p.canciones.isNotEmpty()) {
                    Portada(p.canciones.first(), Modifier.size(120.dp), lado = 256, forma = CircleShape)
                    Spacer(Modifier.height(16.dp))
                }
                Text(p.titulo, style = titulo(if (p.titulo.length <= 10) 54 else 36), maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text("${p.kicker} · ${cuantas(p.canciones.size)} · $minutos min", style = cuerpo(14, A.Suave), modifier = Modifier.padding(top = 8.dp))
                if (p.mezcla != null) AvisoMezcla(p.mezcla, Modifier.padding(top = 4.dp))
                Row(Modifier.padding(top = 18.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    BotonPastilla("Reproducir", Ic.Play) { Mando.tocar(p.canciones, 0, nombre = p.titulo) }
                    BotonIcono(Ic.Aleatorio, "Aleatorio", tam = 48.dp) { Mando.tocar(p.canciones, aleatorio = true, nombre = p.titulo) }
                    if (p.mezcla != null) BotonGuardarMezcla(p.mezcla) { cerrarPagina(nav, p) }
                }
            }
        }
        itemsIndexed(p.canciones, key = { _, c -> c.id }) { i, c ->
            FilaCancion(c, estado.cancion?.id == c.id, Modifier.padding(horizontal = if (escritorio) 18.dp else 0.dp),
                numero = if (escritorio) i + 1 else null) { Mando.tocar(p.canciones, i, nombre = p.titulo) }
        }
        item {
            Row(
                Modifier.padding(horizontal = 10.dp, vertical = 24.dp).fillMaxWidth().height(44.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(cuantas(p.canciones.size).uppercase(), style = cuerpo(12, A.Tenue))
                Text("CODA", style = cuerpo(12, A.Suave, FontWeight.Bold), modifier = Modifier.weight(1f).padding(horizontal = 8.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center, letterSpacing = 6.sp)
                Text("$minutos MIN", style = cuerpo(12, A.Tenue))
            }
        }
    }
    }
}

fun cuantas(n: Int) = if (n == 1) "1 canción" else "$n canciones"

/** Cierra la página [p] si es la de arriba (la lista que acabas de quitar). */
private fun cerrarPagina(nav: Navegacion, p: Pagina) {
    if (nav.pila.lastOrNull() == p) nav.pila.removeAt(nav.pila.lastIndex)
}

/** Lo de debajo del nombre de una lista guardada: «Mezcla · Duki, Trueno y más» o «De Spotify · 48 canciones». */
fun detalleLista(m: com.nocheconfy.apolus.datos.Mezclas.Mezcla): String =
    if (m.tipo == "spotify") "De Spotify · ${cuantas(m.canciones.size)}" else "Mezcla · ${m.detalle}"
