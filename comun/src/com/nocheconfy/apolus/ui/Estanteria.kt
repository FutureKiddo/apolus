// Tu biblioteca como la de Spotify (0.23): primero todo junto (tus listas, tus álbumes y los artistas que te gustan,
// con lo último que has escuchado arriba), y pastillas para quedarte con una cosa. Las listas traídas que en realidad
// son un álbum, un EP o un sencillo salen como álbumes, no como listas. Lo usan la pantalla de Biblioteca y «Tu
// biblioteca» de la barra del PC.
package com.nocheconfy.apolus.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nocheconfy.apolus.datos.Album
import com.nocheconfy.apolus.datos.ArtistasFavoritos
import com.nocheconfy.apolus.datos.Biblioteca
import com.nocheconfy.apolus.datos.Cancion
import com.nocheconfy.apolus.datos.EnRed
import com.nocheconfy.apolus.datos.Escucha
import com.nocheconfy.apolus.datos.Escuchas
import com.nocheconfy.apolus.datos.Favoritas
import com.nocheconfy.apolus.datos.Mezclas
import com.nocheconfy.apolus.plataforma.LocalContexto
import com.nocheconfy.apolus.red.ArtistaRed
import com.nocheconfy.apolus.red.Red
import com.nocheconfy.apolus.red.TipoRed
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Las pastillas de la Biblioteca (sin ninguna elegida: todo junto). */
enum class Clase(val nombre: String) { Listas("Listas"), Albumes("Álbumes"), Artistas("Artistas"), Canciones("Canciones"), Carpetas("Carpetas") }

/** De dónde sale cada cosa (para dibujarla y abrirla). */
sealed interface Procedencia {
    /** Musas, Eco, Olimpo, Recién llegadas y lo guardado de internet */
    data class DeApolus(val clave: String, val kicker: String, val titulo: String, val canciones: List<Cancion>) : Procedencia
    /** una lista que has guardado o traído (o un álbum traído) */
    data class DeMezcla(val m: Mezclas.Mezcla) : Procedencia
    /** un álbum de tu música */
    data class DeAlbum(val a: Album) : Procedencia
    data class DeArtista(val nombre: String, val url: String, val foto: String?, val canciones: List<Cancion>, val teGusta: Boolean) : Procedencia
}

/**
 * Una cosa de la estantería. [orden]: 0 = fijada arriba (Musas y las de Apolus), 1 = lo tuyo, 2 = lo demás (los artistas
 * de tu música que no has marcado: solo en «Artistas», detrás). [enGeneral]: si sale en la vista de todo junto.
 */
data class Cosa(
    val clave: String, val clase: Clase, val titulo: String, val detalle: String, val reciente: Long,
    val orden: Int, val enGeneral: Boolean, val de: Procedencia,
) {
    val redonda: Boolean get() = clase == Clase.Artistas
}

/** Lo de la vez anterior, para no ver la Biblioteca vacía un momento al volver a ella. */
private object UltimaEstanteria {
    @Volatile var cosas: List<Cosa> = emptyList()
}

/** Todo lo de tu biblioteca, al día (se rehace por detrás al cambiar algo). */
@Composable
fun rememberEstanteria(): List<Cosa> {
    val canciones by Biblioteca.canciones.collectAsState()
    val escuchas by Escuchas.datos.collectAsState()
    val favs by Favoritas.datos.collectAsState()
    val guardadas by EnRed.guardadas.collectAsState()
    val mezclas by Mezclas.mezclas.collectAsState()
    val gustan by ArtistasFavoritos.datos.collectAsState()
    val ctx = LocalContexto.current
    // las guardadas (y las traídas) también sin internet, en la versión de la tienda
    LaunchedEffect(Unit) { Mezclas.cargar(ctx) }
    val cosas by produceState(UltimaEstanteria.cosas, canciones, escuchas, favs, guardadas, mezclas, gustan) {
        value = withContext(Dispatchers.Default) { estanteria(canciones, escuchas, favs, guardadas, mezclas, gustan) }
            .also { UltimaEstanteria.cosas = it }
    }
    return estable(cosas)
}

private fun estanteria(
    canciones: List<Cancion>, escuchas: Map<Long, Escucha>, favs: Set<Long>, guardadas: List<Cancion>,
    mezclas: List<Mezclas.Mezcla>, gustan: List<ArtistasFavoritos.Favorito>,
): List<Cosa> {
    fun ultima(cs: List<Cancion>): Long {
        var u = 0L
        for (c in cs) { val e = escuchas[c.id]?.ultima ?: 0L; if (e > u) u = e }
        return u
    }
    val r = ArrayList<Cosa>()
    // las de Apolus: Musas fijada arriba siempre; las demás, solo en «Listas»
    val musas = favs.mapNotNull { Biblioteca.cancion(it) }.sortedBy { it.titulo.lowercase() }
    r += Cosa("apolus:musas", Clase.Listas, "Musas", "Lista · ${cuantas(musas.size)}", Long.MAX_VALUE, 0, true,
        Procedencia.DeApolus("musas", "Tus favoritas", "Musas", musas))
    if (canciones.isNotEmpty()) {
        val eco = Escuchas.eco(escuchas, 40)
        val olimpo = Escuchas.olimpo(escuchas, 50)
        val recientes = canciones.sortedByDescending { it.anadida }.take(50)
        val apolus = listOf(
            Triple("eco", "Escuchadas hace poco", "Eco") to eco,
            Triple("olimpo", "Tus más escuchadas", "Olimpo") to olimpo,
            Triple("recientes", "Lo nuevo", "Recién llegadas") to recientes,
            Triple("internet", "De internet", EnRed.CARPETA) to guardadas,
        )
        for ((i, par) in apolus.withIndex()) {
            val (que, cs) = par
            if (cs.isEmpty()) continue
            r += Cosa("apolus:${que.first}", Clase.Listas, que.third, "Lista · ${cuantas(cs.size)}", Long.MAX_VALUE - 1 - i, 0, false,
                Procedencia.DeApolus(que.first, que.second, que.third, cs))
        }
    }
    // tus listas guardadas y traídas (las que son un álbum, con los álbumes)
    val traidos = HashSet<String>()
    for (m in mezclas) {
        if (!m.guardada) continue
        val album = m.esAlbum
        val artista = m.canciones.groupingBy { it.artistaPrincipal }.eachCount().maxByOrNull { it.value }?.key.orEmpty()
        if (album) traidos += Biblioteca.normal(m.titulo) + "|" + Biblioteca.normal(artista)
        val detalle = when {
            album -> "${m.claseAlbum} · $artista"
            m.tipo == "spotify" -> "Lista · ${m.kicker.replaceFirstChar { it.lowercase() }}"
            else -> "Mezcla · ${m.detalle}"
        }
        r += Cosa("mezcla:${m.id}", if (album) Clase.Albumes else Clase.Listas, m.titulo, detalle, maxOf(m.creada, ultima(m.canciones)), 1, true,
            Procedencia.DeMezcla(m))
    }
    // los álbumes de tu música (en todo junto, los que tienes de verdad: 4 canciones o más)
    for (a in Biblioteca.albumes(canciones)) {
        // (si lo has traído también, sale una vez: el traído)
        if (a.canciones.isEmpty() || (Biblioteca.normal(a.titulo) + "|" + Biblioteca.normal(a.artista)) in traidos) continue
        val anadido = a.canciones.maxOf { it.anadida }
        r += Cosa("album:${a.id}", Clase.Albumes, a.titulo.ifBlank { "Sin álbum" }, "Álbum · ${a.artista}", maxOf(anadido, ultima(a.canciones)), 1,
            a.canciones.size >= 4, Procedencia.DeAlbum(a))
    }
    // los artistas que te gustan; los demás de tu música, solo en «Artistas» y detrás
    // («MILO J» y «Milo J» son el mismo: se juntan, con el nombre que más se repite)
    val porNombre = Biblioteca.artistas(canciones).groupBy { Biblioteca.normal(it.nombre) }.mapValues { (_, l) ->
        if (l.size == 1) l[0] else com.nocheconfy.apolus.datos.Artista(l.maxBy { it.canciones.size }.nombre, l.flatMap { it.canciones })
    }
    val vistos = HashSet<String>()
    for (f in gustan) {
        val n = Biblioteca.normal(f.nombre)
        if (!vistos.add(n)) continue
        val cs = porNombre[n]?.canciones.orEmpty()
        r += Cosa("artista:$n", Clase.Artistas, f.nombre, "Artista", maxOf(f.desde, ultima(cs)), 1, true,
            Procedencia.DeArtista(f.nombre, f.url, f.foto, cs, true))
    }
    for ((n, a) in porNombre) {
        if (!vistos.add(n)) continue
        r += Cosa("artista:$n", Clase.Artistas, a.nombre, "Artista · ${cuantas(a.canciones.size)}", ultima(a.canciones), 2, false,
            Procedencia.DeArtista(a.nombre, "", null, a.canciones, false))
    }
    return r
}

/**
 * Lo que se ve: todo junto ([clase] null) o una cosa; [texto] busca en todo (también en lo que no sale junto). Primero
 * lo fijado; luego por lo último escuchado (o añadido) o de la A a la Z.
 */
fun ordenarCosas(cosas: List<Cosa>, clase: Clase?, az: Boolean, texto: String): List<Cosa> {
    val q = Biblioteca.normal(texto.trim())
    val porOrden = compareBy<Cosa> { it.orden }
    val cmp = if (az) porOrden.thenBy { Biblioteca.normal(it.titulo) } else porOrden.thenByDescending { it.reciente }
    return cosas.asSequence()
        .filter { if (clase == null) it.enGeneral || (q.isNotEmpty() && it.orden > 0) else it.clase == clase }
        .filter { q.isEmpty() || Biblioteca.normal(it.titulo).contains(q) || Biblioteca.normal(it.detalle).contains(q) }
        .sortedWith(cmp)
        .toList()
}

fun abrirCosa(nav: Navegacion, c: Cosa) {
    when (val o = c.de) {
        is Procedencia.DeApolus -> nav.abrir(Pagina.Lista(o.kicker, o.titulo, o.canciones))
        is Procedencia.DeMezcla -> abrirMezcla(nav, o.m)
        is Procedencia.DeAlbum -> nav.abrir(Pagina.Lista(o.a.artista, o.a.titulo, o.a.canciones))
        is Procedencia.DeArtista ->
            if (Red.disponible) nav.abrir(Pagina.ArtistaDeRed(ArtistaRed(o.url, o.nombre, o.foto)))
            else nav.abrir(Pagina.Lista("Artista", o.nombre, o.canciones, circular = true))
    }
}

/** Si [p] (la página abierta) es la de esta cosa: para marcarla en la barra del PC. */
fun Cosa.abiertaEn(p: Pagina?): Boolean = when (val o = de) {
    is Procedencia.DeApolus -> p is Pagina.Lista && p.mezcla == null && p.titulo == o.titulo
    is Procedencia.DeMezcla -> p is Pagina.Lista && p.mezcla == o.m.id
    is Procedencia.DeAlbum -> p is Pagina.Lista && p.mezcla == null && p.titulo == o.a.titulo && p.kicker == o.a.artista
    is Procedencia.DeArtista -> (p is Pagina.Lista && p.circular && p.titulo == o.nombre) || (p is Pagina.ArtistaDeRed && p.artista.nombre == o.nombre)
}

/** «Añadir artistas»: Buscar, en artistas de internet (en la versión de la tienda, Buscar sin más). */
fun buscarArtistas(nav: Navegacion) {
    if (Red.disponible) {
        Busqueda.donde = Donde.Internet
        Busqueda.tipo = TipoRed.Artistas
    }
    nav.ir(Seccion.Buscar)
}

/** La imagen de una cosa: la carátula, el icono de la lista o la foto del artista (redonda). */
@Composable
fun ImagenCosa(c: Cosa, modifier: Modifier, grande: Boolean = false) {
    val forma = if (c.redonda) CircleShape else esquinas(if (grande) 14 else 8)
    val lado = if (grande) 320 else 128
    when (val o = c.de) {
        is Procedencia.DeApolus -> IconoLista(o.clave, modifier, forma) { m ->
            val d = dibujoApolus(o.clave)
            if (d != null) MosaicoLista(d.first, d.second, m, forma) else Portada(o.canciones.firstOrNull(), m, lado = lado, forma = forma)
        }
        // un álbum traído, con su carátula tal cual (sin la franja de color de las mezclas)
        is Procedencia.DeMezcla ->
            if (c.clase == Clase.Albumes) IconoLista(o.m.id, modifier, forma) { m -> Portada(o.m.canciones.firstOrNull(), m, lado = lado, forma = forma) }
            else PortadaMezcla(o.m, modifier, conNombre = false, forma = forma)
        is Procedencia.DeAlbum -> Portada(o.a.canciones.firstOrNull(), modifier, lado = lado, forma = forma)
        is Procedencia.DeArtista ->
            if (o.foto != null) PortadaUrl(o.foto, modifier, lado = lado, forma = forma, semilla = o.nombre.hashCode().toLong())
            else Portada(o.canciones.firstOrNull(), modifier, lado = lado, forma = forma)
    }
}

/** El detalle de debajo, con la chincheta delante si está fijada. */
@Composable
private fun DetalleCosa(c: Cosa, centrado: Boolean = false) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (c.orden == 0) Icon(Ic.Fijada, "Fijada", Modifier.padding(end = 5.dp).size(13.dp), tint = A.Acento)
        Text(c.detalle, style = cuerpo(13, A.Tenue), maxLines = 1, overflow = TextOverflow.Ellipsis,
            textAlign = if (centrado) TextAlign.Center else null)
    }
}

/** Una fila de la Biblioteca (en lista): la imagen a la izquierda, el nombre y qué es. */
@Composable
fun FilaCosa(c: Cosa, nav: Navegacion, lado: Dp = 64.dp) {
    Row(
        Modifier.fillMaxWidth().entrada(10.dp).pulsable(hundir = 0.98f) { abrirCosa(nav, c) }.padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ImagenCosa(c, Modifier.size(lado))
        Column(Modifier.weight(1f).padding(start = 14.dp)) {
            Text(c.titulo, style = cuerpo(16, A.Texto, FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
            DetalleCosa(c)
        }
    }
}

/** Una tarjeta de la Biblioteca (en cuadrícula). */
@Composable
fun TarjetaCosa(c: Cosa, nav: Navegacion) {
    Column(
        Modifier.entrada().pulsable(hundir = 0.96f, crecer = 1.02f) { abrirCosa(nav, c) },
        horizontalAlignment = if (c.redonda) Alignment.CenterHorizontally else Alignment.Start,
    ) {
        ImagenCosa(c, Modifier.fillMaxWidth().aspectRatio(1f), grande = true)
        Spacer(Modifier.height(8.dp))
        Text(c.titulo, style = cuerpo(14, A.Texto, FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis,
            textAlign = if (c.redonda) TextAlign.Center else null)
        DetalleCosa(c, centrado = c.redonda)
    }
}

/** «Añadir artistas» / «Traer una lista», al final (como los «+» de Spotify). */
@Composable
fun FilaAnadir(texto: String, redonda: Boolean, lado: Dp = 64.dp, alTocar: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().entrada(10.dp).pulsable(hundir = 0.98f, alTocar = alTocar).padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(lado).clip(if (redonda) CircleShape else esquinas(8)).background(A.VidrioFuerte), contentAlignment = Alignment.Center) {
            Icon(Ic.Anadir, null, Modifier.size(lado * 0.38f), tint = A.Texto)
        }
        Text(texto, style = cuerpo(16, A.Texto, FontWeight.SemiBold), modifier = Modifier.padding(start = 14.dp))
    }
}

/** Las pastillas: sin ninguna elegida, todas; con una, la «X» para volver a todo junto y la elegida. */
@Composable
fun PastillasClase(clases: List<Clase>, elegida: Clase?, alElegir: (Clase?) -> Unit) {
    androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
        if (elegida != null) item(key = "x") {
            Box(
                Modifier.size(38.dp).entrada(0.dp).pulsable(hundir = 0.9f) { alElegir(null) }.clip(CircleShape).background(A.VidrioFuerte),
                contentAlignment = Alignment.Center,
            ) { Icon(Ic.Cerrar, "Quitar el filtro", Modifier.size(16.dp), tint = A.Texto) }
        }
        val vistas = if (elegida != null) listOf(elegida) else clases
        items(vistas.size, key = { vistas[it].name }) { i ->
            val c = vistas[i]
            Pastilla(c.nombre, c == elegida) { alElegir(if (c == elegida) null else c) }
        }
    }
}

/** «Recientes» / «A–Z» (tocar cambia) y, si cabe, lista o cuadrícula. */
@Composable
fun BarraOrden(az: Boolean, alCambiarOrden: () -> Unit, cuadricula: Boolean?, alCambiarVista: () -> Unit, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Row(
            Modifier.clip(CircleShape).pulsable(hundir = 0.96f, alTocar = alCambiarOrden).padding(vertical = 6.dp, horizontal = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Ic.Ordenar, null, Modifier.size(16.dp), tint = A.Texto)
            Text(if (az) "A–Z" else "Recientes", style = cuerpo(14, A.Texto, FontWeight.SemiBold), modifier = Modifier.padding(start = 8.dp))
        }
        Spacer(Modifier.weight(1f))
        if (cuadricula != null) BotonIcono(
            if (cuadricula) Ic.Filas else Ic.Cuadricula, if (cuadricula) "Ver en lista" else "Ver en cuadrícula",
            tam = 36.dp, iconoTam = 18.dp, fondo = androidx.compose.ui.graphics.Color.Transparent, color = A.Texto, alTocar = alCambiarVista,
        )
    }
}

/** El corazón de un artista: te gusta (sale en tu Biblioteca) o no. */
@Composable
fun BotonGustaArtista(nombre: String, url: String = "", foto: String? = null, tam: Dp = 48.dp) {
    val gustan by ArtistasFavoritos.datos.collectAsState()
    val gusta = remember(gustan, nombre, url) { ArtistasFavoritos.leGusta(nombre, url) }
    val color by androidx.compose.animation.animateColorAsState(
        if (gusta) androidx.compose.ui.graphics.Color(0xFFE5486A) else A.Texto, androidx.compose.animation.core.tween(200), label = "gusta",
    )
    BotonIcono(
        if (gusta) Ic.Corazon else Ic.CorazonLinea, if (gusta) "Ya no me gusta" else "Me gusta este artista",
        tam = tam, iconoTam = 24.dp, fondo = androidx.compose.ui.graphics.Color.Transparent, color = color,
    ) {
        val ahora = ArtistasFavoritos.alternar(nombre, url, foto)
        Avisos.decir(if (ahora) "Te gusta $nombre · está en tu Biblioteca" else "Quitado de tu Biblioteca")
    }
}

