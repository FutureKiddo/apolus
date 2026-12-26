// Lo de internet en la interfaz (solo en la versión personal; en la de la tienda Red.disponible es false y nada de
// esto sale): los resultados de YouTube Music en Buscar, la página de un álbum y el botón de guardar en el móvil.
package com.nocheconfy.apolus.ui

import com.nocheconfy.apolus.plataforma.Dispositivo
import com.nocheconfy.apolus.plataforma.conDel
import com.nocheconfy.apolus.plataforma.conEl

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.layout.ContentScale
import com.nocheconfy.apolus.plataforma.LocalContexto
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nocheconfy.apolus.datos.Cancion
import com.nocheconfy.apolus.datos.Descargas
import com.nocheconfy.apolus.datos.EnRed
import com.nocheconfy.apolus.datos.Portadas
import com.nocheconfy.apolus.musica.EstadoMusica
import com.nocheconfy.apolus.musica.Mando
import com.nocheconfy.apolus.red.AlbumRed
import com.nocheconfy.apolus.red.ArtistaRed
import com.nocheconfy.apolus.red.PerfilArtista
import com.nocheconfy.apolus.red.CanalRed
import com.nocheconfy.apolus.red.FalloRed
import com.nocheconfy.apolus.red.Red
import com.nocheconfy.apolus.red.ResultadosRed
import com.nocheconfy.apolus.red.TipoRed
import kotlinx.coroutines.launch

/** Lo último buscado y los álbumes abiertos, para no volver a pedirlos al ir y volver. */
private object Recientes {
    val busquedas = object : LinkedHashMap<String, ResultadosRed>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ResultadosRed>?) = size > 24
    }
    val albumes = object : LinkedHashMap<String, List<Cancion>>(8, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, List<Cancion>>?) = size > 12
    }
}

sealed interface EstadoRed {
    data object Nada : EstadoRed
    data object Cargando : EstadoRed
    data class Listo(val r: ResultadosRed) : EstadoRed
    data class Fallo(val mensaje: String) : EstadoRed
}

/** Busca [texto] en YouTube Music (o lo saca de lo reciente). Se vuelve a pedir al cambiar [vuelta]. */
@Composable
fun rememberBusquedaRed(texto: String, tipo: TipoRed, vuelta: Int): EstadoRed {
    var estado by remember { mutableStateOf<EstadoRed>(EstadoRed.Nada) }
    LaunchedEffect(texto, tipo, vuelta) {
        if (!Red.disponible || texto.isBlank()) { estado = EstadoRed.Nada; return@LaunchedEffect }
        val clave = "${tipo.name}|${texto.trim().lowercase()}"
        Recientes.busquedas[clave]?.let { estado = EstadoRed.Listo(it); return@LaunchedEffect }
        estado = EstadoRed.Cargando
        estado = try {
            EstadoRed.Listo(Red.buscar(texto.trim(), tipo).also { Recientes.busquedas[clave] = it })
        } catch (e: FalloRed) {
            EstadoRed.Fallo(e.message ?: "YouTube no responde")
        }
    }
    return estado
}

/** Los resultados de internet de un tipo (Canciones, Artistas, Álbumes o Vídeos) dentro de Buscar. */
fun LazyListScope.resultadosRed(
    estado: EstadoRed, tipo: TipoRed, buscado: String, sonando: Long?, nav: Navegacion, columnas: Int,
    alReintentar: () -> Unit,
) {
    item(key = "red-hueco") { Spacer(Modifier.height(6.dp)) }
    when (estado) {
        EstadoRed.Nada -> Unit
        EstadoRed.Cargando -> items(6) { FilaFantasma() }
        is EstadoRed.Fallo -> item(key = "red-fallo") {
            Column(Modifier.padding(top = 8.dp).fillMaxWidth().vidrio().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(estado.mensaje, style = titulo(20))
                Text("No se ha podido buscar «$buscado» en internet.", style = cuerpo(14, A.Suave))
                BotonPastilla("Reintentar", Ic.Reintentar) { alReintentar() }
            }
        }
        is EstadoRed.Listo -> {
            val r = estado.r
            if (tipo == TipoRed.Artistas) {
                if (r.artistas.isEmpty()) item { Vacio("Ningún artista con «$buscado»") }
                items(r.artistas, key = { "art-${it.url}" }) { a -> FilaArtistaRed(a) { nav.abrir(Pagina.ArtistaDeRed(a)) } }
            } else if (tipo == TipoRed.Albumes) {
                if (r.albumes.isEmpty()) item { Vacio("Ningún álbum con «$buscado»") }
                val filas = r.albumes.chunked(columnas)
                items(filas.size) { i ->
                    Row(Modifier.padding(vertical = 7.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        for (a in filas[i]) TarjetaAlbumRed(a, Modifier.weight(1f)) { nav.abrir(Pagina.AlbumDeRed(a)) }
                        repeat(columnas - filas[i].size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            } else {
                // el artista que has buscado («Milo J»), arriba del todo: a su página
                destacado(r.artistas, buscado)?.let { a ->
                    item(key = "red-artista") { TarjetaArtistaDestacado(a) { nav.abrir(Pagina.ArtistaDeRed(a)) } }
                }
                if (r.canciones.isEmpty()) item { Vacio("Nada en internet con «$buscado»") }
                itemsIndexed(r.canciones, key = { _, c -> "red-${c.id}" }) { i, c ->
                    FilaCancion(c, sonando == c.id, derecha = { BotonGuardar(c) }) { Mando.tocar(r.canciones, i, nombre = "«$buscado»") }
                }
            }
        }
    }
}

/**
 * «Todo» en Buscar (como el diseño Laurel): el mejor resultado en una tarjeta (el artista buscado o, si no, la primera
 * canción) con su play, sus álbumes en una fila y las canciones; cada sección con «Ver todo» lleva a su pastilla.
 */
fun LazyListScope.resultadosTodo(
    estado: EstadoRed, buscado: String, sonando: Long?, nav: Navegacion, alVerTodo: (Filtro) -> Unit, alReintentar: () -> Unit,
) {
    when (estado) {
        EstadoRed.Nada -> Unit
        EstadoRed.Cargando -> {
            item(key = "todo-fantasma") { Box(Modifier.padding(top = 10.dp).fillMaxWidth().height(104.dp).clip(esquinas(22)).background(A.Vidrio)) }
            items(5) { FilaFantasma() }
        }
        is EstadoRed.Fallo -> item(key = "red-fallo") {
            Column(Modifier.padding(top = 8.dp).fillMaxWidth().vidrio().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(estado.mensaje, style = titulo(20))
                Text("No se ha podido buscar «$buscado» en internet.", style = cuerpo(14, A.Suave))
                BotonPastilla("Reintentar", Ic.Reintentar) { alReintentar() }
            }
        }
        is EstadoRed.Listo -> {
            val r = estado.r
            val artista = destacado(r.artistas, buscado)
            if (artista == null && r.canciones.isEmpty() && r.albumes.isEmpty()) {
                item(key = "todo-vacio") { Vacio("Nada en internet con «$buscado»") }
                return
            }
            item(key = "todo-mejor") {
                Column(Modifier.padding(top = 8.dp)) {
                    SeccionBuscar("Mejor resultado")
                    if (artista != null) MejorArtista(artista, nav)
                    else r.canciones.firstOrNull()?.let { c -> MejorCancion(c, sonando == c.id) { Mando.tocar(r.canciones, 0, nombre = "«$buscado»") } }
                }
            }
            if (r.albumes.isNotEmpty()) item(key = "todo-albumes") {
                Column(Modifier.padding(top = 24.dp)) {
                    SeccionBuscar("Álbumes", artista?.let { "De ${it.nombre}" }) { alVerTodo(Filtro.Albumes) }
                    val suyos = remember(r.albumes, artista) {
                        if (artista == null) r.albumes
                        else r.albumes.sortedByDescending { com.nocheconfy.apolus.datos.Biblioteca.normal(it.artista).contains(com.nocheconfy.apolus.datos.Biblioteca.normal(artista.nombre)) }
                    }
                    androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        items(suyos.take(14), key = { it.url }) { a ->
                            TarjetaAlbumRed(a, Modifier.width(150.dp)) { nav.abrir(Pagina.AlbumDeRed(a)) }
                        }
                    }
                }
            }
            if (r.canciones.isNotEmpty()) {
                item(key = "todo-canciones") {
                    Column(Modifier.padding(top = 24.dp)) { SeccionBuscar("Canciones", null) { alVerTodo(Filtro.Canciones) } }
                }
                itemsIndexed(r.canciones.take(6), key = { _, c -> "todo-${c.id}" }) { i, c ->
                    FilaCancion(c, sonando == c.id, derecha = { BotonGuardar(c) }) { Mando.tocar(r.canciones, i, nombre = "«$buscado»") }
                }
            }
        }
    }
}

/** El título de una sección de Buscar (con su rótulo encima y «Ver todo» a la derecha, si lo hay). */
@Composable
private fun SeccionBuscar(titulo: String, rotulo: String? = null, alVerTodo: (() -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().padding(bottom = 12.dp), verticalAlignment = Alignment.Bottom) {
        Column(Modifier.weight(1f)) {
            if (rotulo != null) Text(rotulo, style = cuerpo(13, A.Rotulo, FontWeight.Medium), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(titulo, style = titulo(22), maxLines = 1)
        }
        if (alVerTodo != null) Text("Ver todo", style = cuerpo(13, A.Suave, FontWeight.SemiBold),
            modifier = Modifier.clip(CircleShape).clickable(onClick = alVerTodo).padding(horizontal = 8.dp, vertical = 4.dp))
    }
}

/** La tarjeta del mejor resultado cuando es un artista: su foto, su nombre, sus oyentes y un play (suenan sus populares). */
@Composable
private fun MejorArtista(a: ArtistaRed, nav: Navegacion) {
    val alcance = androidx.compose.runtime.rememberCoroutineScope()
    var cargando by remember { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().entrada().pulsable(hundir = 0.98f) { nav.abrir(Pagina.ArtistaDeRed(a)) }.vidrio(esquinas(22)).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PortadaUrl(a.foto, Modifier.size(84.dp), lado = 256, forma = CircleShape, semilla = a.url.hashCode().toLong())
        Column(Modifier.weight(1f).padding(horizontal = 16.dp)) {
            Text(a.nombre, style = titulo(26), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(listOfNotNull("Artista", oyentes(a.seguidores)).joinToString(" · "), style = cuerpo(13, A.Tenue),
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp))
        }
        BotonPlay(false, 50.dp) {
            if (cargando) return@BotonPlay
            cargando = true
            alcance.launch {
                val p = runCatching { Red.artista(a) }.getOrNull()
                cargando = false
                if (p != null && p.populares.isNotEmpty()) Mando.tocar(p.populares, 0, nombre = a.nombre)
                else Avisos.decir("No se han podido traer las canciones de ${a.nombre}")
            }
        }
    }
}

/** La tarjeta del mejor resultado cuando es una canción. */
@Composable
private fun MejorCancion(c: Cancion, suena: Boolean, alTocar: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().entrada().menuCancion(c).pulsable(hundir = 0.98f, alTocar = alTocar).vidrio(esquinas(22)).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Portada(c, Modifier.size(84.dp), lado = 256, forma = esquinas(14))
        Column(Modifier.weight(1f).padding(horizontal = 16.dp)) {
            Text(c.titulo, style = titulo(24).copy(color = if (suena) A.Acento else A.Texto), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                MarcasFila(c)
                Text("Canción · ${c.artista}", style = cuerpo(13, A.Tenue), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        BotonPlay(false, 50.dp, alTocar = alTocar)
    }
}

/** El artista que se busca: el que se llama igual, o el primero si su nombre va dentro de lo buscado («milo j tal vez»). */
private fun destacado(artistas: List<ArtistaRed>, buscado: String): ArtistaRed? {
    val q = com.nocheconfy.apolus.datos.Biblioteca.normal(buscado)
    if (q.isEmpty()) return null
    artistas.firstOrNull { com.nocheconfy.apolus.datos.Biblioteca.normal(it.nombre) == q }?.let { return it }
    val primero = artistas.firstOrNull() ?: return null
    val n = com.nocheconfy.apolus.datos.Biblioteca.normal(primero.nombre)
    return primero.takeIf { n.length >= 3 && " $q ".contains(" $n ") }
}

/**
 * «44,2 M de oyentes al mes», «850 mil oyentes al mes»… o nada si no se sabe. YouTube Music ya no da los
 * suscriptores de un artista sino su audiencia mensual (lo que antes era el número de la búsqueda).
 */
fun oyentes(n: Long): String? = when {
    n <= 0 -> null
    n >= 1_000_000 -> (n / 100_000).let { d -> if (d % 10 == 0L) "${d / 10} M" else "${d / 10},${d % 10} M" } + " de oyentes al mes"
    n >= 10_000 -> "${n / 1000} mil oyentes al mes"
    n >= 1000 -> "${n / 1000}.${(n % 1000).toString().padStart(3, '0')} oyentes al mes"
    else -> "$n oyentes al mes"
}

/**
 * Abrir un artista de tu Biblioteca: con internet, su página entera (foto, populares, álbumes y lo que tienes de él);
 * sin internet (versión de la tienda), la lista de sus canciones como siempre.
 */
fun abrirArtista(nav: Navegacion, nombre: String, canciones: List<Cancion>) {
    if (Red.disponible) nav.abrir(Pagina.ArtistaDeRed(ArtistaRed("", nombre, null)))
    else nav.abrir(Pagina.Lista("Artista", nombre, canciones, circular = true))
}

@Composable
private fun TarjetaArtistaDestacado(a: ArtistaRed, alTocar: () -> Unit) {
    Row(
        Modifier.padding(top = 4.dp, bottom = 12.dp).fillMaxWidth().entrada().pulsable(hundir = 0.98f, alTocar = alTocar)
            .vidrio(esquinas(24)).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PortadaUrl(a.foto, Modifier.size(84.dp), lado = 256, forma = CircleShape, semilla = a.url.hashCode().toLong())
        Column(Modifier.weight(1f).padding(horizontal = 16.dp)) {
            Text(a.nombre, style = titulo(26), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(listOfNotNull("Artista", oyentes(a.seguidores)).joinToString(" · "), style = cuerpo(13, A.Tenue),
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp))
        }
        Box(Modifier.size(40.dp).clip(CircleShape).background(A.VidrioFuerte), contentAlignment = Alignment.Center) {
            Icon(Ic.Derecha, "Ver artista", Modifier.size(18.dp), tint = A.Texto)
        }
    }
}

@Composable
private fun FilaArtistaRed(a: ArtistaRed, alTocar: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().entrada(10.dp).pulsable(hundir = 0.98f, alTocar = alTocar).padding(horizontal = 10.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PortadaUrl(a.foto, Modifier.size(56.dp), lado = 160, forma = CircleShape, semilla = a.url.hashCode().toLong())
        Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
            Text(a.nombre, style = cuerpo(16, A.Texto, FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(oyentes(a.seguidores) ?: "Artista", style = cuerpo(13, A.Tenue), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Icon(Ic.Derecha, null, Modifier.size(18.dp), tint = A.Tenue)
    }
}

/** Una fila gris mientras llegan los resultados (con la forma de una canción). */
@Composable
private fun FilaFantasma() {
    Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(52.dp).clip(esquinas(12)).background(A.Vidrio))
        Column(Modifier.padding(start = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.width(170.dp).height(13.dp).clip(CircleShape).background(A.Vidrio))
            Box(Modifier.width(110.dp).height(11.dp).clip(CircleShape).background(A.Vidrio))
        }
    }
}

@Composable
fun TarjetaAlbumRed(a: AlbumRed, modifier: Modifier = Modifier, alTocar: () -> Unit) {
    Column(modifier.entrada().pulsable(hundir = 0.96f, crecer = 1.02f, alTocar = alTocar)) {
        PortadaUrl(a.portada, Modifier.fillMaxWidth().aspectRatio(1f), forma = esquinas(20), semilla = a.url.hashCode().toLong())
        Spacer(Modifier.height(8.dp))
        Text(a.titulo, style = cuerpo(15, A.Texto, FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(a.artista, style = cuerpo(13, A.Tenue), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Una imagen de internet (la portada de un álbum), con el mismo degradado de fondo que las demás mientras llega. */
@Composable
fun PortadaUrl(url: String?, modifier: Modifier = Modifier, lado: Int = 640, forma: Shape = esquinas(16), semilla: Long = 0) {
    val ctx = LocalContexto.current
    val imagen by produceState<ImageBitmap?>(null, url, lado) {
        value = url?.let { Portadas.deUrl(ctx, it, lado) }
    }
    Box(modifier.clip(forma).background(degradado(semilla))) {
        imagen?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
    }
}

/**
 * Guardar en el móvil una canción de internet: la flecha; mientras baja, un círculo que se va llenando; guardada, la
 * marca verde (tocándola, se puede borrar del móvil). En las del móvil no sale nada. [sinMarca]: guardada, no sale
 * (junto al corazón, que ya se pone verde).
 */
@Composable
fun BotonGuardar(c: Cancion, modifier: Modifier = Modifier, tam: Dp = 40.dp, fondo: Color = Color.Transparent, sinMarca: Boolean = false) {
    if (c.red == null || !Red.disponible) return
    val ctx = LocalContexto.current
    val alcance = rememberCoroutineScope()
    val progreso by Descargas.progreso.collectAsState()
    val guardadas by EnRed.guardadas.collectAsState()
    val guardada = guardadas.firstOrNull { it.id == c.id }
    val p = progreso[c.id]
    if (sinMarca && guardada != null) return
    var borrar by remember { mutableStateOf(false) }
    Box(
        modifier.size(tam).clip(CircleShape).background(fondo).clickable {
            when {
                guardada != null -> borrar = true
                p == null -> {
                    Descargas.guardar(ctx, c)
                    Avisos.decir("Guardando «${c.titulo}»…")
                }
            }
        },
        contentAlignment = Alignment.Center,
    ) {
        when {
            guardada != null -> Icon(Ic.Hecho, "Guardada en ${Dispositivo.conEl}", Modifier.size(19.dp), tint = A.VerdeVivo)
            p != null -> {
                Canvas(Modifier.size(tam * 0.55f)) {
                    val grosor = 2.4.dp.toPx()
                    val lado = Size(size.width - grosor, size.height - grosor)
                    val o = Offset(grosor / 2, grosor / 2)
                    drawArc(Color.White.copy(alpha = 0.18f), 0f, 360f, false, o, lado, style = Stroke(grosor))
                    drawArc(Color.White, -90f, 360f * p.coerceAtLeast(0.04f), false, o, lado, style = Stroke(grosor, cap = StrokeCap.Round))
                }
            }
            else -> Icon(Ic.Descargar, "Guardar en ${Dispositivo.conEl}", Modifier.size(20.dp), tint = A.Suave)
        }
    }
    if (borrar && guardada != null) {
        Confirmar(
            "¿Quitarla ${Dispositivo.conDel}?", "«${c.titulo}» deja de ocupar espacio y sale de tu Biblioteca. La puedes seguir escuchando por internet.",
            "Quitar", { borrar = false },
        ) {
            borrar = false
            alcance.launch { Descargas.borrar(ctx, guardada) }
        }
    }
}

/** La página de un álbum de YouTube Music: portada, nombre, Reproducir / Aleatorio / Guardar todo y sus canciones. */
@Composable
fun AlbumRedPantalla(p: Pagina.AlbumDeRed, nav: Navegacion, estado: EstadoMusica) {
    val a = p.album
    val ctx = LocalContexto.current
    var vuelta by remember { mutableIntStateOf(0) }
    var fallo by remember { mutableStateOf<String?>(null) }
    var canciones by remember { mutableStateOf(Recientes.albumes[a.url]) }
    LaunchedEffect(a.url, vuelta) {
        if (canciones != null) return@LaunchedEffect
        fallo = null
        try {
            canciones = Red.album(a).also { Recientes.albumes[a.url] = it }
        } catch (e: FalloRed) {
            fallo = e.message ?: "YouTube no responde"
        }
    }
    val guardadas by EnRed.guardadas.collectAsState()
    val lista = canciones.orEmpty()
    val minutos = lista.sumOf { it.duracion } / 60000
    val todas = lista.isNotEmpty() && lista.all { c -> guardadas.any { it.id == c.id } }
    val escritorio = LocalEscritorio.current
    val tabla = LocalFilaAncha.current
    val lado = if (escritorio) 18.dp else 10.dp
    // «Color de portada»: arriba se tiñe de su carátula, y los botones llevan ese color
    val tinte by rememberTinteImagen(a.portada?.let { "url:$it" })
    val alReproducir = { Mando.tocar(lista, 0, nombre = a.titulo) }
    val alMezclar = { Mando.tocar(lista, aleatorio = true, nombre = a.titulo) }
    val alArtista = { abrirArtista(nav, a.artista, com.nocheconfy.apolus.datos.Biblioteca.canciones.value.filter { it.artistaPrincipal == a.artista }) }
    val guardarTodo: @Composable () -> Unit = {
        BotonIcono(if (todas) Ic.Hecho else Ic.Descargar, if (todas) "Todo guardado" else "Guardar todo el álbum", tam = 44.dp,
            fondo = Color.Transparent, color = if (todas) A.VerdeVivo else A.Suave) {
            if (todas) Avisos.decir("Ya está todo el álbum en tu ${Dispositivo.nombre}")
            else {
                val n = Descargas.guardarTodas(ctx, lista)
                Avisos.decir(if (n == 0) "Ya se está guardando" else "Guardando ${cuantas(n)}…")
            }
        }
    }
    val detalle = "Álbum" + if (lista.isNotEmpty()) " · ${cuantas(lista.size)} · $minutos min" else ""
    val imagen: @Composable (Modifier) -> Unit = { m ->
        PortadaUrl(a.portada, m, forma = esquinas(if (escritorio) 10 else 20), semilla = a.url.hashCode().toLong())
    }
    androidx.compose.runtime.CompositionLocalProvider(LocalAcento provides luzDe(tinte), LocalSinAlbum provides true) {
    PaginaConBarra(a.titulo, tonoPagina(tinte), nav, alReproducir.takeIf { lista.isNotEmpty() }) { desplazada ->
    LazyColumn(Modifier.fillMaxSize(), state = desplazada, contentPadding = PaddingValues(bottom = RellenoAbajo)) {
        item(key = "cabecera") {
            if (escritorio) CabeceraLista(a.artista, a.titulo, detalle, null, nav, imagen, alReproducir, alMezclar, extra = guardarTodo,
                tinte = tinte, alKicker = alArtista)
            else Column {
                CabeceraTenida(tinte, "Álbum", a.titulo, detalle.removePrefix("Álbum · "), nav, redonda = false, imagen = imagen,
                    artista = a.artista, alArtista = alArtista)
                AccionesPagina(alReproducir, alMezclar, Modifier.padding(horizontal = lado + 4.dp, vertical = 12.dp), izquierda = guardarTodo)
            }
        }
        if (escritorio && tabla && lista.isNotEmpty()) item(key = "columnas") { EncabezadoTabla(Modifier.padding(horizontal = lado)) }
        when {
            fallo != null -> item {
                Column(Modifier.padding(horizontal = lado + 10.dp, vertical = 10.dp).fillMaxWidth().vidrio().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(fallo.orEmpty(), style = titulo(20))
                    BotonPastilla("Reintentar", Ic.Reintentar) { vuelta++ }
                }
            }
            canciones == null -> items(8) { Box(Modifier.padding(horizontal = lado)) { FilaFantasma() } }
            else -> itemsIndexed(lista, key = { _, c -> c.id }) { i, c ->
                FilaCancion(c, estado.cancion?.id == c.id, Modifier.padding(horizontal = lado), numero = i + 1, derecha = { BotonGuardar(c) }) {
                    Mando.tocar(lista, i, nombre = a.titulo)
                }
            }
        }
        if (lista.isNotEmpty()) item {
            Row(Modifier.padding(horizontal = lado + 10.dp, vertical = 24.dp).fillMaxWidth().height(44.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(cuantas(lista.size).uppercase(), style = cuerpo(12, A.Tenue))
                Text("CODA", style = cuerpo(12, A.Suave, FontWeight.Bold), modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
                    textAlign = TextAlign.Center, letterSpacing = 6.sp)
                Text("$minutos MIN", style = cuerpo(12, A.Tenue))
            }
        }
    }
    }
    }
}

/** Vídeos públicos de un canal: conservan el título, el autor y el ID del vídeo original de YouTube. */
@Composable
fun CanalRedPantalla(p: Pagina.CanalDeRed, nav: Navegacion, estado: EstadoMusica) {
    var vuelta by remember { mutableIntStateOf(0) }
    var canal by remember { mutableStateOf<CanalRed?>(null) }
    var fallo by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(p.url, vuelta) {
        canal = null
        fallo = null
        try {
            canal = Red.canal(p.url)
        } catch (e: FalloRed) {
            fallo = e.message ?: "YouTube no responde"
        }
    }
    val canciones = canal?.canciones.orEmpty()
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = RellenoAbajo)) {
        item {
            Column(Modifier.statusBarsPadding().padding(top = 14.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                BotonAtras(nav)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    PortadaUrl(canal?.portada, Modifier.size(64.dp), forma = esquinas(20), semilla = p.url.hashCode().toLong())
                    Column(Modifier.weight(1f).padding(start = 14.dp)) {
                        Text(canal?.nombre ?: p.nombre, style = titulo(30), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("Vídeos públicos de YouTube · se reproducen en Apolus", style = cuerpo(13, A.Tenue), maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
                if (canciones.isNotEmpty()) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        BotonPastilla("Reproducir", Ic.Play) { Mando.tocar(canciones, 0, nombre = canal?.nombre ?: p.nombre) }
                        BotonIcono(Ic.Aleatorio, "Aleatorio", tam = 48.dp) { Mando.tocar(canciones, aleatorio = true, nombre = canal?.nombre ?: p.nombre) }
                        Text(cuantas(canciones.size), style = cuerpo(13, A.Tenue))
                    }
                }
            }
        }
        when {
            fallo != null -> item {
                Column(Modifier.padding(vertical = 12.dp).fillMaxWidth().vidrio().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(fallo.orEmpty(), style = titulo(20))
                    Text("No se pudieron cargar los vídeos de este canal.", style = cuerpo(14, A.Suave))
                    BotonPastilla("Reintentar", Ic.Reintentar) { vuelta++ }
                }
            }
            canal == null -> items(6) { FilaFantasma() }
            canciones.isEmpty() -> item { Vacio("Este canal no tiene vídeos públicos disponibles") }
            else -> itemsIndexed(canciones, key = { _, c -> "ohana-${c.id}" }) { i, c ->
                FilaCancion(c, estado.cancion?.id == c.id) { Mando.tocar(canciones, i, nombre = canal?.nombre ?: p.nombre) }
            }
        }
    }
}

/** Los perfiles ya abiertos, para no esperar al volver. */
private object PerfilesAbiertos {
    val mapa = object : LinkedHashMap<String, PerfilArtista>(8, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, PerfilArtista>?) = size > 12
    }
}

/** El perfil de un artista por su nombre (recordado como los ya abiertos); null sin internet o si no se encuentra. */
suspend fun perfilPorNombre(nombre: String): PerfilArtista? {
    if (!Red.disponible || nombre.isBlank()) return null
    val clave = "n|" + com.nocheconfy.apolus.datos.Biblioteca.normal(nombre)
    synchronized(PerfilesAbiertos.mapa) { PerfilesAbiertos.mapa[clave] }?.let { return it }
    val p = try { Red.artista(ArtistaRed("", nombre, null)) } catch (e: Exception) { return null }
    synchronized(PerfilesAbiertos.mapa) { PerfilesAbiertos.mapa[clave] = p }
    return p
}

/**
 * La página de un artista: su foto en grande arriba, que se funde con el fondo, su nombre encima; Reproducir y
 * Aleatorio; lo que tienes de él en el móvil; sus canciones más escuchadas; sus álbumes y sencillos; y sus vídeos.
 */
@Composable
fun ArtistaRedPantalla(p: Pagina.ArtistaDeRed, nav: Navegacion, estado: EstadoMusica) {
    val a = p.artista
    val clave = a.url.ifBlank { "n|" + com.nocheconfy.apolus.datos.Biblioteca.normal(a.nombre) }
    var vuelta by remember { mutableIntStateOf(0) }
    var perfil by remember { mutableStateOf(PerfilesAbiertos.mapa[clave]) }
    var fallo by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(clave, vuelta) {
        if (perfil != null) return@LaunchedEffect
        fallo = null
        try {
            perfil = Red.artista(a).also { PerfilesAbiertos.mapa[clave] = it }
        } catch (e: FalloRed) {
            fallo = e.message ?: "YouTube no responde"
        }
    }
    val nombre = perfil?.artista?.nombre ?: a.nombre
    val todas by com.nocheconfy.apolus.datos.Biblioteca.canciones.collectAsState()
    // lo que tienes de él (sin las de internet que ya salen abajo)
    val locales = remember(todas, nombre) {
        val n = com.nocheconfy.apolus.datos.Biblioteca.normal(nombre)
        todas.filter { " ${com.nocheconfy.apolus.datos.Biblioteca.normal(it.artista)} ".contains(" $n ") }
    }
    val populares = perfil?.populares.orEmpty()
    val videos = perfil?.videos.orEmpty()
    val albumes = perfil?.albumes.orEmpty()
    var todasPopulares by remember { mutableStateOf(false) }
    val escritorio = LocalEscritorio.current
    val fondo = LocalFondo.current
    val semilla = (a.url.ifBlank { a.nombre }).hashCode().toLong()
    val foto = perfil?.foto ?: a.foto
    // si te gusta, se apunta su canal y su foto (para la Biblioteca)
    LaunchedEffect(perfil) {
        val p = perfil ?: return@LaunchedEffect
        com.nocheconfy.apolus.datos.ArtistasFavoritos.actualizar(nombre, p.artista?.url ?: a.url, p.foto ?: a.foto)
    }
    // «Color de portada»: la página se tiñe del color de su foto, y los botones también
    val tinteFoto by rememberTinteImagen(foto?.let { "url:$it" })
    val tinteLocal by rememberTinte(locales.firstOrNull())
    val tinte = if (foto != null) tinteFoto else tinteLocal
    val debajo = tinteSobre(tinte, fondo, 0.42f)
    val paraTocarArriba = remember(populares, locales) {
        (populares + locales).distinctBy { com.nocheconfy.apolus.datos.Biblioteca.mismaCancion(it.titulo, it.artista) }
    }
    androidx.compose.runtime.CompositionLocalProvider(LocalAcento provides luzDe(tinte)) {
    PaginaConBarra(nombre, tonoPagina(tinte), nav, paraTocarArriba.takeIf { it.isNotEmpty() }?.let { l -> { Mando.tocar(l, 0, nombre = nombre) } }) { desplazada ->
    LazyColumn(Modifier.fillMaxSize(), state = desplazada, contentPadding = PaddingValues(bottom = RellenoAbajo)) {
        item(key = "cabecera") {
            Box(Modifier.fillMaxWidth().height(if (escritorio) 340.dp else 420.dp)) {
                if (foto != null) FotoArtista(foto, Modifier.fillMaxSize(), semilla)
                else if (locales.isNotEmpty()) Portada(locales.first(), Modifier.fillMaxSize(), lado = 720, forma = RectangleShape)
                else Box(Modifier.fillMaxSize().background(degradado(semilla)))
                // arriba, algo de sombra para el botón de volver; abajo, se funde con el color de la foto
                Box(
                    Modifier.fillMaxSize().background(
                        Brush.verticalGradient(
                            0f to Color.Black.copy(alpha = 0.45f), 0.28f to Color.Transparent, 0.62f to debajo.copy(alpha = 0.4f), 1f to debajo,
                        ),
                    ),
                )
                BotonAtras(nav, Modifier.statusBarsPadding().padding(start = 20.dp, top = 14.dp))
                Column(Modifier.align(Alignment.BottomStart).padding(horizontal = 20.dp)) {
                    Text("ARTISTA", style = cuerpo(12, A.Suave, FontWeight.Bold), letterSpacing = 3.sp)
                    Text(
                        nombre, style = titulo(if (nombre.length <= 10) 60 else if (nombre.length <= 18) 46 else 34),
                        maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.dp).marcaTitulo(LocalMarcaTitulo.current),
                    )
                }
            }
        }
        item(key = "acciones") {
            Column(Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(debajo, fondo))).padding(horizontal = 20.dp).padding(top = 10.dp, bottom = 6.dp)) {
                val datos = listOfNotNull(
                    perfil?.artista?.seguidores?.let { oyentes(it) } ?: oyentes(a.seguidores),
                    if (locales.isNotEmpty()) "${cuantas(locales.size)} en tu ${Dispositivo.nombre}" else null,
                )
                if (datos.isNotEmpty()) Text(datos.joinToString(" · "), style = cuerpo(14, A.Suave), maxLines = 1, overflow = TextOverflow.Ellipsis)
                val paraTocar = (populares + locales).distinctBy { com.nocheconfy.apolus.datos.Biblioteca.mismaCancion(it.titulo, it.artista) }
                Row(Modifier.padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (paraTocar.isNotEmpty()) {
                        BotonPastilla("Reproducir", Ic.Play) { Mando.tocar(paraTocar, 0, nombre = nombre) }
                        BotonIcono(Ic.Aleatorio, "Aleatorio", tam = 48.dp) { Mando.tocar(paraTocar, aleatorio = true, nombre = nombre) }
                    }
                    // te gusta: sale en tu Biblioteca (con su foto)
                    BotonGustaArtista(nombre, perfil?.artista?.url ?: a.url, foto)
                }
            }
        }
        if (locales.isNotEmpty()) item(key = "movil") {
            Row(
                Modifier.padding(horizontal = 20.dp).padding(top = 22.dp).fillMaxWidth().entrada(10.dp)
                    .pulsable(hundir = 0.98f) { nav.abrir(Pagina.Lista("Artista", nombre, locales, circular = true)) }
                    .vidrio(esquinas(20)).padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Portada(locales.first(), Modifier.size(52.dp), lado = 128, forma = esquinas(14))
                Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                    Text("En tu ${Dispositivo.nombre}", style = cuerpo(16, A.Texto, FontWeight.SemiBold))
                    Text(cuantas(locales.size) + " de $nombre", style = cuerpo(13, A.Tenue), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Icon(Ic.Derecha, null, Modifier.size(18.dp), tint = A.Tenue)
            }
        }
        item(key = "populares-titulo") { TituloSeccion("Populares") }
        when {
            fallo != null && perfil == null -> item(key = "fallo") {
                Column(Modifier.padding(horizontal = 20.dp, vertical = 8.dp).fillMaxWidth().vidrio().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(fallo.orEmpty(), style = titulo(20))
                    Text("No se ha podido traer lo de $nombre de internet.", style = cuerpo(14, A.Suave))
                    BotonPastilla("Reintentar", Ic.Reintentar) { vuelta++ }
                }
            }
            perfil == null -> items(5) { Box(Modifier.padding(horizontal = 10.dp)) { FilaFantasma() } }
            populares.isEmpty() -> item { Vacio("YouTube Music no tiene canciones de $nombre") }
            else -> {
                val vistas = if (todasPopulares) populares else populares.take(5)
                itemsIndexed(vistas, key = { _, c -> "pop-${c.id}" }) { i, c ->
                    FilaCancion(c, estado.cancion?.id == c.id, Modifier.padding(horizontal = 10.dp), numero = i + 1, derecha = { BotonGuardar(c) }) {
                        Mando.tocar(populares, i, nombre = "Populares de $nombre")
                    }
                }
                if (populares.size > 5) item(key = "pop-mas") {
                    Text(
                        if (todasPopulares) "Ver menos" else "Ver más", style = cuerpo(14, A.Texto, FontWeight.SemiBold),
                        modifier = Modifier.padding(start = 10.dp, top = 6.dp).clip(CircleShape).clickable { todasPopulares = !todasPopulares }
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                    )
                }
            }
        }
        if (albumes.isNotEmpty()) {
            item(key = "albumes-titulo") { TituloSeccion("Álbumes y sencillos") }
            item(key = "albumes") {
                LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    items(albumes, key = { it.url }) { al -> TarjetaAlbumRed(al, Modifier.width(156.dp)) { nav.abrir(Pagina.AlbumDeRed(al)) } }
                }
            }
        }
        if (videos.isNotEmpty()) {
            item(key = "videos-titulo") { TituloSeccion("Vídeos") }
            item(key = "videos") {
                LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    itemsIndexed(videos, key = { _, v -> v.id }) { i, v ->
                        Column(Modifier.width(248.dp).entrada().pulsable(hundir = 0.96f, crecer = 1.02f) { Mando.tocar(videos, i, nombre = "Vídeos de $nombre") }) {
                            PortadaUrl(v.portadaUrl, Modifier.fillMaxWidth().aspectRatio(16f / 9f), lado = 480, forma = esquinas(18), semilla = v.id)
                            Spacer(Modifier.height(8.dp))
                            Text(v.titulo, style = cuerpo(15, A.Texto, FontWeight.SemiBold), maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
        item(key = "fin") { Spacer(Modifier.height(24.dp)) }
    }
    }
    }
}

@Composable
private fun TituloSeccion(texto: String) {
    Text(texto, style = titulo(24), modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 30.dp, bottom = 10.dp))
}

/** La foto del artista a todo lo ancho, un poco hacia arriba (donde suele estar la cara). */
@Composable
private fun FotoArtista(url: String, modifier: Modifier, semilla: Long) {
    val ctx = LocalContexto.current
    val imagen by produceState<ImageBitmap?>(null, url) { value = Portadas.deUrl(ctx, url, 900) }
    Box(modifier.background(degradado(semilla))) {
        imagen?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, alignment = BiasAlignment(0f, -0.35f)) }
    }
}
