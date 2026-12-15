// Biblioteca (canciones, álbumes, artistas y carpetas del móvil, más lo guardado de internet), Buscar (en el móvil y,
// en la versión personal, en YouTube Music) y la página de una lista (Eco, Olimpo, un álbum, un artista, una carpeta…).
package com.nocheconfy.apolus.ui

import com.nocheconfy.apolus.plataforma.LocalContexto
import com.nocheconfy.apolus.plataforma.Dispositivo
import com.nocheconfy.apolus.plataforma.pantalla

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
                        IconoLista("musas", Modifier.size(56.dp), RoundedCornerShape(16.dp)) { m ->
                            MosaicoLista(Ic.Corazon, Color(0xFFE5486A), m, RoundedCornerShape(16.dp))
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
                    abrirArtista(nav, a.nombre, a.canciones)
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

    /** Buscar [q] en internet (y apuntarlo en las recientes). */
    fun buscar(q: String) {
        texto = q
        buscado = q.trim()
        if (q.isNotBlank()) apuntar(q.trim())
    }

    /** En el PC, el buscador va en la barra de arriba (y Buscar no lleva el suyo). */
    var arriba by mutableStateOf(false)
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
    // Se busca en segundo plano: el texto sale al momento al escribir aunque tengas miles de canciones (antes se
    // buscaba en el hilo de la pantalla y lo escrito aparecía con retraso). Mientras, se ven los resultados de antes.
    var resultados by remember { mutableStateOf(Biblioteca.buscar(canciones, texto)) }
    var resultadosDe by remember { mutableStateOf(texto) }
    LaunchedEffect(canciones, texto) {
        val q = texto
        resultados = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { Biblioteca.buscar(canciones, q) }
        resultadosDe = q
    }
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
        Busqueda.buscar(q)
        teclado?.hide()
    }
    // la pastilla elegida sale de dónde y qué se busca
    val filtro = when {
        donde == Donde.Movil -> Filtro.Aqui
        donde == Donde.Todo -> Filtro.Todo
        else -> when (tipo) {
            TipoRed.Artistas -> Filtro.Artistas
            TipoRed.Albumes -> Filtro.Albumes
            TipoRed.Videos -> Filtro.Videos
            else -> Filtro.Canciones
        }
    }
    fun elegir(f: Filtro) {
        when (f) {
            Filtro.Todo -> { donde = Donde.Todo; tipo = TipoRed.Canciones }
            Filtro.Aqui -> donde = Donde.Movil
            Filtro.Canciones -> { donde = Donde.Internet; tipo = TipoRed.Canciones }
            Filtro.Artistas -> { donde = Donde.Internet; tipo = TipoRed.Artistas }
            Filtro.Albumes -> { donde = Donde.Internet; tipo = TipoRed.Albumes }
            Filtro.Videos -> { donde = Donde.Internet; tipo = TipoRed.Videos }
        }
    }
    val enTodo = filtro == Filtro.Todo && conInternet
    LazyColumn(Modifier.fillMaxSize().anchoLectura(1280.dp), Busqueda.lista, contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = RellenoAbajo)) {
        item(key = "cabecera") {
            Column(Modifier.statusBarsPadding().padding(top = 14.dp, bottom = 10.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Text("Buscar", style = titulo(34))
                // en el PC el buscador va en la barra de arriba (Ctrl + L)
                if (!Busqueda.arriba) Buscador(
                    texto, { texto = it; if (it.isBlank()) buscado = "" },
                    if (Red.disponible) "Canciones, artistas, álbumes…" else "Busca en tu ${Dispositivo.nombre}", enfocar = buscado.isBlank(),
                    alBuscar = if (conInternet) ({ if (texto.isNotBlank()) buscar(texto) }) else null,
                )
                if (Red.disponible) Row(Modifier.horizontalScroll(androidx.compose.foundation.rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (f in Filtro.entries) Pastilla(f.nombre, f == filtro) { elegir(f) }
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
        if (conInternet && buscado.isNotBlank() && !escribiendo) {
            if (enTodo) resultadosTodo(red, buscado, estado.cancion?.id, nav, alVerTodo = { elegir(it) }, alReintentar = { vuelta++ })
            else resultadosRed(red, tipo, buscado, estado.cancion?.id, nav, columnasAlbumes, alReintentar = { vuelta++ })
        }
        if (donde != Donde.Internet && texto.isNotBlank()) {
            // en «Todo», solo las primeras de aquí (lo demás, en «En tu PC / móvil»)
            val cuantasVer = if (donde == Donde.Todo && Red.disponible) 4 else 100
            item(key = "movil-cabecera") {
                Row(Modifier.padding(top = 22.dp, bottom = 6.dp), verticalAlignment = Alignment.Bottom) {
                    Column(Modifier.weight(1f)) {
                        Text("Lo tuyo", style = cuerpo(13, A.Rotulo, FontWeight.Medium))
                        Text("En tu ${Dispositivo.nombre}", style = titulo(22))
                    }
                    if (resultados.size > cuantasVer) Text("Ver las ${resultados.size}", style = cuerpo(13, A.Texto, FontWeight.SemiBold),
                        modifier = Modifier.clip(CircleShape).clickable { elegir(Filtro.Aqui) }.padding(horizontal = 8.dp, vertical = 4.dp))
                }
            }
            if (resultados.isEmpty() && resultadosDe == texto) item(key = "movil-vacio") { Vacio("Nada en tu ${Dispositivo.nombre} con «$texto»") }
            itemsIndexed(resultados.take(cuantasVer), key = { _, c -> "m-${c.id}" }) { i, c ->
                FilaCancion(c, estado.cancion?.id == c.id) { Mando.tocar(resultados, i, nombre = "Búsqueda") }
            }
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
                Text("Búsquedas recientes", style = titulo(22), modifier = Modifier.padding(top = 12.dp, bottom = 6.dp))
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

/** Las pastillas de Buscar: todo junto, una cosa de internet o solo lo de este aparato. */
enum class Filtro(val nombre: String) {
    Todo("Todo"), Canciones("Canciones"), Artistas("Artistas"), Albumes("Álbumes"), Videos("Vídeos"), Aqui("En tu ${Dispositivo.nombre}")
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

/**
 * La página de unas canciones. Una lista (tuya o de Apolus) lleva su banner con el icono y el nombre encima (los dos se
 * pueden cambiar); un álbum o un artista se tiñen del color de su carátula, y sus botones también.
 */
@Composable
fun ListaPantalla(p: Pagina.Lista, nav: Navegacion, estado: EstadoMusica) {
    val minutos = p.canciones.sumOf { it.duracion } / 60000
    val escritorio = LocalEscritorio.current
    val tabla = LocalFilaAncha.current
    val lado = if (escritorio) 18.dp else 10.dp
    val unAlbum = remember(p.canciones) { p.canciones.map { it.albumId }.distinct().size == 1 }
    val clase = remember(p) { claseDe(p) }
    val clave = remember(p) { claveDe(p) }
    // «Fecha añadida», si se sabe de la mayoría
    val conFecha = remember(p.canciones, clase) {
        clase == ClaseLista.Lista && p.canciones.isNotEmpty() && p.canciones.count { it.anadida > 0 } * 2 >= p.canciones.size
    }
    val mezcla = p.mezcla?.let { com.nocheconfy.apolus.datos.Mezclas.mezcla(it) }
    val muestra = p.canciones.firstOrNull()
    val tinte by rememberTinte(muestra, Color(0xFF4A4A52))
    var editando by remember { mutableStateOf(false) }
    val alReproducir = { Mando.tocar(p.canciones, 0, nombre = p.titulo) }
    val alMezclar = { Mando.tocar(p.canciones, aleatorio = true, nombre = p.titulo) }
    // el icono de siempre (si no le has puesto otro)
    val porDefecto: @Composable (Modifier) -> Unit = { m ->
        val dibujo = dibujoApolus(clave)
        when {
            mezcla != null -> PortadaMezcla(mezcla, m, conNombre = false, forma = esquinas(12))
            dibujo != null -> MosaicoLista(dibujo.first, dibujo.second, m, esquinas(12))
            else -> Portada(muestra, m, lado = 640, forma = if (p.circular) CircleShape else esquinas(12))
        }
    }
    val acento = if (clase != ClaseLista.Lista) luzDe(tinte) else LocalAcento.current
    androidx.compose.runtime.CompositionLocalProvider(
        LocalSinAlbum provides unAlbum, LocalConFecha provides conFecha, LocalAcento provides acento,
    ) {
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = RellenoAbajo)) {
        item(key = "cabecera") {
            if (clase == ClaseLista.Lista) Column {
                CabeceraSobre(
                    clave, p.kicker, p.titulo, "${cuantas(p.canciones.size)} · $minutos min", muestra, nav, ancha = escritorio,
                    icono = { m -> IconoLista(clave, m, esquinas(12), porDefecto) },
                    alEditar = if (clave != null) ({ editando = true }) else null,
                )
                AccionesPagina(alReproducir, alMezclar, Modifier.padding(horizontal = lado + 4.dp, vertical = 12.dp)) {
                    if (p.mezcla != null) BotonGuardarMezcla(p.mezcla, 44.dp) { cerrarPagina(nav, p) }
                    if (clave != null) BotonIcono(Ic.Pincel, "Cambiar el banner y el icono", tam = 44.dp, fondo = Color.Transparent, color = A.Suave) { editando = true }
                }
                if (p.mezcla != null) AvisoMezcla(p.mezcla, Modifier.padding(horizontal = lado + 10.dp).padding(bottom = 6.dp))
            } else {
                val artista = clase == ClaseLista.Artista
                val imagen: @Composable (Modifier) -> Unit = { m -> Portada(muestra, m, lado = 640, forma = if (artista) CircleShape else esquinas(if (escritorio) 10 else 20)) }
                // el artista de un álbum se puede tocar
                val alArtista: (() -> Unit)? = if (artista || muestra == null) null else ({
                    val nombre = muestra.artistaPrincipal
                    abrirArtista(nav, nombre, Biblioteca.canciones.value.filter { it.artistaPrincipal == nombre })
                })
                val cuenta = "${cuantas(p.canciones.size)} · $minutos min"
                if (escritorio) CabeceraLista(
                    if (artista) "Artista" else p.kicker, p.titulo, (if (artista) "Artista" else "Álbum") + " · $cuenta", muestra, nav, imagen,
                    alReproducir, alMezclar, tinte = tinte, alKicker = alArtista,
                ) else Column {
                    CabeceraTenida(tinte, if (artista) "Artista" else "Álbum", p.titulo, cuenta, nav, redonda = artista, imagen = imagen,
                        artista = if (artista) null else p.kicker, alArtista = alArtista)
                    AccionesPagina(alReproducir, alMezclar, Modifier.padding(horizontal = lado + 4.dp, vertical = 12.dp))
                }
            }
        }
        if (escritorio && tabla) item(key = "columnas") { EncabezadoTabla(Modifier.padding(horizontal = lado)) }
        itemsIndexed(p.canciones, key = { _, c -> c.id }) { i, c ->
            FilaCancion(c, estado.cancion?.id == c.id, Modifier.padding(horizontal = lado),
                numero = if (escritorio || clase == ClaseLista.Album) i + 1 else null) { Mando.tocar(p.canciones, i, nombre = p.titulo) }
        }
        item(key = "coda") {
            Row(
                Modifier.padding(horizontal = lado + 10.dp, vertical = 24.dp).fillMaxWidth().height(44.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(cuantas(p.canciones.size).uppercase(), style = cuerpo(12, A.Tenue))
                Text("CODA", style = cuerpo(12, A.Suave, FontWeight.Bold), modifier = Modifier.weight(1f).padding(horizontal = 8.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center, letterSpacing = 6.sp)
                Text("$minutos MIN", style = cuerpo(12, A.Tenue))
            }
        }
    }
    }
    if (editando && clave != null) EditorLista(clave, p.titulo, porDefecto) { editando = false }
}

fun cuantas(n: Int) = if (n == 1) "1 canción" else "$n canciones"

/** Cierra la página [p] si es la de arriba (la lista que acabas de quitar). */
private fun cerrarPagina(nav: Navegacion, p: Pagina) {
    if (nav.pila.lastOrNull() == p) nav.pila.removeAt(nav.pila.lastIndex)
}

/** Lo de debajo del nombre de una lista guardada: «Mezcla · Duki, Trueno y más» o «De Spotify · 48 canciones». */
fun detalleLista(m: com.nocheconfy.apolus.datos.Mezclas.Mezcla): String =
    if (m.tipo == "spotify") "De Spotify · ${cuantas(m.canciones.size)}" else "Mezcla · ${m.detalle}"
