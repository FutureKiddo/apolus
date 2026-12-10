// Lo de internet en la interfaz (solo en la versión personal; en la de la tienda Red.disponible es false y nada de
// esto sale): los resultados de YouTube Music en Buscar, la página de un álbum y el botón de guardar en el móvil.
package com.nocheconfy.apolus.ui

import com.nocheconfy.apolus.plataforma.Dispositivo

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
import androidx.compose.ui.graphics.Color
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

/** Los resultados de internet dentro de la lista de Buscar. */
fun LazyListScope.resultadosRed(
    estado: EstadoRed, tipo: TipoRed, buscado: String, sonando: Long?, nav: Navegacion, columnas: Int,
    alTipo: (TipoRed) -> Unit, alReintentar: () -> Unit,
) {
    item(key = "red-cabecera") {
        Column(Modifier.padding(top = 18.dp, bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Ic.Globo, null, Modifier.size(16.dp), tint = A.Tenue)
                Text("EN INTERNET", style = cuerpo(13, A.Tenue, FontWeight.Bold), modifier = Modifier.padding(start = 8.dp))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (t in TipoRed.entries) Pastilla(t.nombre, t == tipo) { alTipo(t) }
            }
        }
    }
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
            if (tipo == TipoRed.Albumes) {
                if (r.albumes.isEmpty()) item { Vacio("Ningún álbum con «$buscado»") }
                val filas = r.albumes.chunked(columnas)
                items(filas.size) { i ->
                    Row(Modifier.padding(vertical = 7.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        for (a in filas[i]) TarjetaAlbumRed(a, Modifier.weight(1f)) { nav.abrir(Pagina.AlbumDeRed(a)) }
                        repeat(columnas - filas[i].size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            } else {
                if (r.canciones.isEmpty()) item { Vacio("Nada en internet con «$buscado»") }
                itemsIndexed(r.canciones, key = { _, c -> "red-${c.id}" }) { i, c ->
                    FilaCancion(c, sonando == c.id, derecha = { BotonGuardar(c) }) { Mando.tocar(r.canciones, i, nombre = "«$buscado»") }
                }
            }
        }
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
private fun TarjetaAlbumRed(a: AlbumRed, modifier: Modifier = Modifier, alTocar: () -> Unit) {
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
 * marca verde (tocándola, se puede borrar del móvil). En las del móvil no sale nada.
 */
@Composable
fun BotonGuardar(c: Cancion, modifier: Modifier = Modifier, tam: Dp = 40.dp, fondo: Color = Color.Transparent) {
    if (c.red == null || !Red.disponible) return
    val ctx = LocalContexto.current
    val alcance = rememberCoroutineScope()
    val progreso by Descargas.progreso.collectAsState()
    val guardadas by EnRed.guardadas.collectAsState()
    val guardada = guardadas.firstOrNull { it.id == c.id }
    val p = progreso[c.id]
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
            guardada != null -> Icon(Ic.Hecho, "Guardada en el ${Dispositivo.nombre}", Modifier.size(19.dp), tint = A.VerdeVivo)
            p != null -> {
                Canvas(Modifier.size(tam * 0.55f)) {
                    val grosor = 2.4.dp.toPx()
                    val lado = Size(size.width - grosor, size.height - grosor)
                    val o = Offset(grosor / 2, grosor / 2)
                    drawArc(Color.White.copy(alpha = 0.18f), 0f, 360f, false, o, lado, style = Stroke(grosor))
                    drawArc(Color.White, -90f, 360f * p.coerceAtLeast(0.04f), false, o, lado, style = Stroke(grosor, cap = StrokeCap.Round))
                }
            }
            else -> Icon(Ic.Descargar, "Guardar en el ${Dispositivo.nombre}", Modifier.size(20.dp), tint = A.Suave)
        }
    }
    if (borrar && guardada != null) {
        Confirmar(
            "¿Quitarla del ${Dispositivo.nombre}?", "«${c.titulo}» deja de ocupar espacio y sale de tu Biblioteca. La puedes seguir escuchando por internet.",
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
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 10.dp, end = 10.dp, bottom = RellenoAbajo)) {
        item {
            Column(Modifier.statusBarsPadding().padding(horizontal = 10.dp, vertical = 14.dp)) {
                BotonIcono(Ic.Atras, "Volver") { nav.pila.removeAt(nav.pila.lastIndex) }
                Spacer(Modifier.height(22.dp))
                PortadaUrl(a.portada, Modifier.size(196.dp), forma = esquinas(24), semilla = a.url.hashCode().toLong())
                Spacer(Modifier.height(18.dp))
                Text(a.titulo, style = titulo(if (a.titulo.length <= 12) 44 else 32), maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(
                    "Álbum · ${a.artista}" + if (lista.isNotEmpty()) " · ${cuantas(lista.size)} · $minutos min" else "",
                    style = cuerpo(14, A.Suave), modifier = Modifier.padding(top = 8.dp), maxLines = 2, overflow = TextOverflow.Ellipsis,
                )
                Row(Modifier.padding(top = 18.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    BotonPastilla("Reproducir", Ic.Play) { Mando.tocar(lista, 0, nombre = a.titulo) }
                    BotonIcono(Ic.Aleatorio, "Aleatorio", tam = 48.dp) { Mando.tocar(lista, aleatorio = true, nombre = a.titulo) }
                    BotonIcono(if (todas) Ic.Hecho else Ic.Descargar, if (todas) "Todo guardado" else "Guardar todo el álbum", tam = 48.dp,
                        color = if (todas) A.VerdeVivo else A.Texto) {
                        if (todas) Avisos.decir("Ya está todo el álbum en tu ${Dispositivo.nombre}")
                        else {
                            val n = Descargas.guardarTodas(ctx, lista)
                            Avisos.decir(if (n == 0) "Ya se está guardando" else "Guardando ${cuantas(n)}…")
                        }
                    }
                }
            }
        }
        when {
            fallo != null -> item {
                Column(Modifier.padding(10.dp).fillMaxWidth().vidrio().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(fallo.orEmpty(), style = titulo(20))
                    BotonPastilla("Reintentar", Ic.Reintentar) { vuelta++ }
                }
            }
            canciones == null -> items(8) { FilaFantasma() }
            else -> itemsIndexed(lista, key = { _, c -> c.id }) { i, c ->
                FilaCancion(c, estado.cancion?.id == c.id, numero = i + 1, derecha = { BotonGuardar(c) }) { Mando.tocar(lista, i, nombre = a.titulo) }
            }
        }
        if (lista.isNotEmpty()) item {
            Row(Modifier.padding(horizontal = 10.dp, vertical = 24.dp).fillMaxWidth().height(44.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(cuantas(lista.size).uppercase(), style = cuerpo(12, A.Tenue))
                Text("CODA", style = cuerpo(12, A.Suave, FontWeight.Bold), modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
                    textAlign = TextAlign.Center, letterSpacing = 6.sp)
                Text("$minutos MIN", style = cuerpo(12, A.Tenue))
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
