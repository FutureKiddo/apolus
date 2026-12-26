// Biblioteca (tus listas, álbumes y artistas, como en Spotify: ver Estanteria.kt; y tus canciones y carpetas), Buscar (en el móvil y,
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

/** Para las capturas de prueba: abrir Biblioteca con una pastilla elegida. */
object BibliotecaAlAbrir {
    var listas = false
    var clase: Clase? = null
}

/**
 * La Biblioteca (0.23, como la de Spotify): arriba su nombre, la lupa y el «+» (traer una lista); las pastillas Listas ·
 * Álbumes · Artistas · Canciones · Carpetas; «Recientes» o «A–Z» y lista o cuadrícula; y, sin pastilla elegida, todo
 * junto. Al final, «Añadir artistas» y «Traer una lista».
 */
@Composable
fun BibliotecaPantalla(nav: Navegacion, estado: EstadoMusica) {
    val canciones by Biblioteca.canciones.collectAsState()
    val escuchas by com.nocheconfy.apolus.datos.Escuchas.datos.collectAsState()
    var clase by rememberSaveable { mutableStateOf(BibliotecaAlAbrir.clase ?: if (BibliotecaAlAbrir.listas) Clase.Listas else null) }
    var buscando by rememberSaveable { mutableStateOf(false) }
    var filtro by rememberSaveable { mutableStateOf("") }
    val az = com.nocheconfy.apolus.datos.Op.bibliotecaOrden.v == "az"
    val cuadricula = com.nocheconfy.apolus.datos.Op.bibliotecaCuadricula.v
    val cosas = rememberEstanteria()
    val vistas = remember(cosas, clase, az, filtro) { ordenarCosas(cosas, clase, az, filtro) }
    // «Canciones» y «Carpetas»: como antes, pero también por lo último escuchado
    val filtradas = remember(canciones, filtro, clase, az, escuchas.size) {
        if (clase != Clase.Canciones) return@remember emptyList()
        val l = if (filtro.isBlank()) canciones else Biblioteca.buscar(canciones, filtro)
        if (az) l.sortedBy { Biblioteca.normal(it.titulo) }
        else l.sortedByDescending { maxOf(escuchas[it.id]?.ultima ?: 0L, it.anadida) }
    }
    val carpetas = remember(canciones, filtro, clase) {
        if (clase != Clase.Carpetas) emptyList()
        else Biblioteca.carpetas(if (filtro.isBlank()) canciones else Biblioteca.buscar(canciones, filtro))
    }
    val enRejilla = cuadricula && clase != Clase.Canciones && clase != Clase.Carpetas
    val escritorio = LocalEscritorio.current

    LazyVerticalGrid(
        if (enRejilla) GridCells.Adaptive(if (escritorio) 168.dp else 104.dp) else GridCells.Fixed(1), Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = RellenoAbajo),
        horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(if (enRejilla) 16.dp else 2.dp),
    ) {
        item(key = "cabecera", span = { GridItemSpan(maxLineSpan) }) {
            Column(Modifier.statusBarsPadding().padding(top = 14.dp, bottom = 6.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Biblioteca", style = titulo(32), modifier = Modifier.weight(1f))
                    BotonIcono(Ic.Lupa, "Buscar en tu biblioteca", tam = 44.dp, iconoTam = 23.dp,
                        fondo = if (buscando) A.VidrioFuerte else Color.Transparent) {
                        buscando = !buscando
                        if (!buscando) filtro = ""
                    }
                    // traer una lista de otra app (Spotify, YouTube Music, Amazon Music…): el «+» de siempre
                    BotonIcono(Ic.Anadir, "Traer una lista", Modifier.zona("traer"), tam = 44.dp, iconoTam = 25.dp, fondo = Color.Transparent) { nav.abrir(Pagina.Importar) }
                }
                if (buscando) Buscador(filtro, { filtro = it }, "Buscar en tu biblioteca", enfocar = filtro.isEmpty())
                PastillasClase(Clase.entries.toList(), clase) { clase = it }
                if (clase != Clase.Carpetas) BarraOrden(
                    az, { com.nocheconfy.apolus.datos.Op.bibliotecaOrden.poner(if (az) "recientes" else "az") },
                    if (clase == Clase.Canciones) null else cuadricula,
                    { com.nocheconfy.apolus.datos.Op.bibliotecaCuadricula.poner(!cuadricula) },
                )
            }
        }
        when (clase) {
            Clase.Canciones -> itemsIndexed(filtradas, key = { _, c -> "c" + c.id }) { i, c ->
                FilaCancion(c, estado.cancion?.id == c.id) { Mando.tocar(filtradas, i, nombre = "Tu biblioteca") }
            }
            Clase.Carpetas -> items(carpetas, key = { "k" + it.ruta }) { k ->
                FilaGrupo(k.nombre, "${cuantas(k.canciones.size)} · " + if (k.ruta == com.nocheconfy.apolus.datos.EnRed.CARPETA) "suenan sin conexión" else k.ruta, {
                    Box(Modifier.size(56.dp).clip(RoundedCornerShape(16.dp)).background(A.VidrioFuerte), contentAlignment = Alignment.Center) {
                        Icon(Ic.Carpeta, null, Modifier.size(24.dp), tint = A.Texto)
                    }
                }) { nav.abrir(Pagina.Lista("Carpeta", k.nombre, k.canciones)) }
            }
            else -> {
                items(vistas, key = { it.clave }) { c ->
                    if (enRejilla) TarjetaCosa(c, nav) else FilaCosa(c, nav)
                }
                // (cuando ya está todo: si salieran antes, la lista se quedaría en ellas al llegar lo demás)
                if (filtro.isBlank() && cosas.isNotEmpty()) {
                    if (clase == null || clase == Clase.Artistas) item(key = "mas-artistas", span = { GridItemSpan(maxLineSpan) }) {
                        FilaAnadir("Añadir artistas", redonda = true) { buscarArtistas(nav) }
                    }
                    if (clase != Clase.Artistas) item(key = "mas-listas", span = { GridItemSpan(maxLineSpan) }) {
                        FilaAnadir("Traer una lista", redonda = false) { nav.abrir(Pagina.Importar) }
                    }
                }
            }
        }
        val nada = when (clase) {
            Clase.Canciones -> filtradas.isEmpty()
            Clase.Carpetas -> carpetas.isEmpty()
            else -> vistas.isEmpty()
        }
        if (nada) item(key = "vacio", span = { GridItemSpan(maxLineSpan) }) {
            Vacio(
                when {
                    filtro.isNotBlank() -> "Nada con «${filtro.trim()}» en tu biblioteca"
                    canciones.isEmpty() -> "Aún no hay música en tu ${Dispositivo.nombre}"
                    clase == Clase.Artistas -> "Toca el corazón en la página de un artista y saldrá aquí"
                    else -> "Aquí no hay nada todavía"
                },
            )
        }
    }
}

/** En Buscar, al pegar el enlace de una lista: «Traer esta lista», con el color de su app. */
@Composable
private fun TraerEnlace(s: com.nocheconfy.apolus.datos.Traer.Servicio, alTocar: () -> Unit) {
    val color = Color(s.color)
    Row(
        Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 8.dp).entrada().pulsable(hundir = 0.98f, alTocar = alTocar)
            .clip(RoundedCornerShape(24.dp)).background(color.copy(alpha = 0.14f)).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(48.dp).clip(RoundedCornerShape(14.dp)).background(color.copy(alpha = 0.22f)), contentAlignment = Alignment.Center) {
            Icon(if (s.porEnlace) Ic.Importar else Ic.Camara, null, Modifier.size(22.dp), tint = color)
        }
        Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
            Text(if (s.porEnlace) "Traer esta lista" else "Traerla desde capturas", style = cuerpo(16, A.Texto, FontWeight.SemiBold))
            Text(if (s.porEnlace) "Una lista de ${s.nombre}: mírala entrar en tu Biblioteca" else "${s.nombre} no deja leerla con el enlace",
                style = cuerpo(13, A.Suave), maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        Icon(Ic.Derecha, null, Modifier.size(18.dp), tint = A.Tenue)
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
    val gestorFoco = androidx.compose.ui.platform.LocalFocusManager.current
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
                // al buscar, el campo suelta el foco (no solo se esconde el teclado: así no vuelve a salir solo)
                keyboardActions = KeyboardActions(
                    onSearch = { alBuscar?.invoke(); teclado?.hide(); gestorFoco.clearFocus() },
                    onDone = { teclado?.hide(); gestorFoco.clearFocus() },
                ),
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
    val columnasExplorar = ((pantalla().ancho - 40) / 190).coerceIn(2, 6)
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
                    if (Red.disponible) "Canciones, artistas, álbumes…" else "Busca en tu ${Dispositivo.nombre}",
                    // en el móvil y la tablet no se enfoca solo: el teclado sale cuando tocas el campo
                    enfocar = !Tactil.si && buscado.isBlank(),
                    alBuscar = if (conInternet) ({ if (texto.isNotBlank()) buscar(texto) }) else null,
                )
                if (Red.disponible) Row(Modifier.horizontalScroll(androidx.compose.foundation.rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (f in Filtro.entries) Pastilla(f.nombre, f == filtro) { elegir(f) }
                }
            }
        }
        // un enlace de una lista (Spotify, YouTube Music, Amazon Music…): traerla
        val deLista = com.nocheconfy.apolus.datos.Traer.servicio(texto)
        if (deLista != null) item(key = "traer-enlace") {
            TraerEnlace(deLista) {
                EnlaceEntrante.enlace = texto.trim()
                texto = ""
                buscado = ""
                teclado?.hide()
            }
        }
        // mientras escribes: buscar lo escrito y lo que propone YouTube
        if (escribiendo && deLista == null) {
            item(key = "buscar-esto") { FilaSugerencia(texto.trim(), Ic.Globo, negrita = true, alRellenar = null) { buscar(texto) } }
            items(sugerencias.filter { it.trim() != texto.trim() }, key = { "s-$it" }) { q ->
                FilaSugerencia(q, Ic.Lupa, alRellenar = { texto = q }) { buscar(q) }
            }
        }
        if (conInternet && buscado.isNotBlank() && !escribiendo && deLista == null) {
            if (enTodo) resultadosTodo(red, buscado, estado.cancion?.id, nav, alVerTodo = { elegir(it) }, alReintentar = { vuelta++ })
            else resultadosRed(red, tipo, buscado, estado.cancion?.id, nav, columnasAlbumes, alReintentar = { vuelta++ })
        }
        if (donde != Donde.Internet && texto.isNotBlank() && deLista == null) {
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
        // «Explorar»: las ondas (géneros) en tarjetas de color; tocar una la busca
        if (Red.disponible && texto.isBlank()) {
            item(key = "explorar-titulo") { Text("Explorar", style = titulo(22), modifier = Modifier.padding(top = 14.dp, bottom = 12.dp)) }
            val cols = columnasExplorar
            val ondas = com.nocheconfy.apolus.datos.Mezclas.CATALOGO
            items(ondas.chunked(cols), key = { "explorar-" + it.first().nombre }) { fila ->
                Row(Modifier.padding(bottom = 12.dp).entrada(10.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    for (o in fila) TarjetaExplorar(o.nombre, ondas.indexOf(o), Modifier.weight(1f)) { buscar(o.busqueda) }
                    repeat(cols - fila.size) { Spacer(Modifier.weight(1f)) }
                }
            }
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
    // una lista tuya se lee en vivo: lo que le añades o le quitas (con el menú de una canción) se ve al momento
    val mezclas by com.nocheconfy.apolus.datos.Mezclas.mezclas.collectAsState()
    val mezcla = p.mezcla?.let { id -> mezclas.firstOrNull { it.id == id } }
    val canciones = mezcla?.canciones ?: p.canciones
    val minutos = canciones.sumOf { it.duracion } / 60000
    val escritorio = LocalEscritorio.current
    val tabla = LocalFilaAncha.current
    val lado = if (escritorio) 18.dp else 10.dp
    val unAlbum = remember(canciones) { canciones.map { it.albumId }.distinct().size == 1 }
    val clase = remember(p) { claseDe(p) }
    val clave = remember(p) { claveDe(p) }
    // «Fecha añadida», si se sabe de la mayoría
    val conFecha = remember(canciones, clase) {
        clase == ClaseLista.Lista && canciones.isNotEmpty() && canciones.count { it.anadida > 0 } * 2 >= canciones.size
    }
    val muestra = canciones.firstOrNull()
    val tinte by rememberTinte(muestra, Color(0xFF4A4A52))
    var editando by remember { mutableStateOf(false) }
    val alReproducir = { Mando.tocar(canciones, 0, nombre = p.titulo) }
    val alMezclar = { Mando.tocar(canciones, aleatorio = true, nombre = p.titulo) }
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
        LocalListaDeCancion provides p.mezcla?.takeIf { mezcla?.tipo == "spotify" },
    ) {
    // el color de la barra de arriba: el del banner de la lista si tiene, si no el de sus canciones
    val aspecto by com.nocheconfy.apolus.datos.AspectoListas.datos.collectAsState()
    val banner = clave?.let { aspecto[it]?.banner }
    val tinteBanner by rememberTinteImagen(banner)
    val tono = tonoPagina(if (clase == ClaseLista.Lista && banner != null) tinteBanner else tinte)
    PaginaConBarra(p.titulo, tono, nav, alReproducir.takeIf { canciones.isNotEmpty() }) { desplazada ->
    LazyColumn(Modifier.fillMaxSize(), state = desplazada, contentPadding = PaddingValues(bottom = RellenoAbajo)) {
        item(key = "cabecera") {
            if (clase == ClaseLista.Lista) Column {
                CabeceraSobre(
                    clave, p.kicker, p.titulo, "${cuantas(canciones.size)} · $minutos min", muestra, nav, ancha = escritorio,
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
                val cuenta = "${cuantas(canciones.size)} · $minutos min"
                if (escritorio) CabeceraLista(
                    if (artista) "Artista" else p.kicker, p.titulo, (if (artista) "Artista" else "Álbum") + " · $cuenta", muestra, nav, imagen,
                    alReproducir, alMezclar, extra = { if (artista) BotonGustaArtista(p.titulo, tam = 44.dp) }, tinte = tinte, alKicker = alArtista,
                ) else Column {
                    CabeceraTenida(tinte, if (artista) "Artista" else "Álbum", p.titulo, cuenta, nav, redonda = artista, imagen = imagen,
                        artista = if (artista) null else p.kicker, alArtista = alArtista)
                    AccionesPagina(alReproducir, alMezclar, Modifier.padding(horizontal = lado + 4.dp, vertical = 12.dp)) {
                        if (artista) BotonGustaArtista(p.titulo, tam = 44.dp)
                    }
                }
            }
        }
        if (escritorio && tabla) item(key = "columnas") { EncabezadoTabla(Modifier.padding(horizontal = lado)) }
        itemsIndexed(canciones, key = { _, c -> c.id }) { i, c ->
            FilaCancion(c, estado.cancion?.id == c.id, Modifier.padding(horizontal = lado),
                numero = if (escritorio || clase == ClaseLista.Album) i + 1 else null) { Mando.tocar(canciones, i, nombre = p.titulo) }
        }
        item(key = "coda") {
            Row(
                Modifier.padding(horizontal = lado + 10.dp, vertical = 24.dp).fillMaxWidth().height(44.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(cuantas(canciones.size).uppercase(), style = cuerpo(12, A.Tenue))
                Text("CODA", style = cuerpo(12, A.Suave, FontWeight.Bold), modifier = Modifier.weight(1f).padding(horizontal = 8.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center, letterSpacing = 6.sp)
                Text("$minutos MIN", style = cuerpo(12, A.Tenue))
            }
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

/** Lo de debajo del nombre de una lista guardada: «Mezcla · Duki, Trueno y más» o «De Spotify · 48 canciones» (o de donde se trajo). */
fun detalleLista(m: com.nocheconfy.apolus.datos.Mezclas.Mezcla): String =
    if (m.tipo == "spotify") "${m.kicker} · ${cuantas(m.canciones.size)}" else "Mezcla · ${m.detalle}"
