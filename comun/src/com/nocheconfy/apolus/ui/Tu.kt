// «Tú» (0.20, tu perfil como el de tus amigos, con ellos dentro): arriba tu banner con tu color y tu foto montada
// encima (tócala para cambiarla), «Editar perfil» y los Ajustes; debajo, tus amigos (solicitudes, burbujas, lo que
// suena, «Añadir» y cómo te ven), tus aparatos y Spotify, tu año en música, tus listas en tarjetas, «Lo que más
// escuchas» (canciones, álbumes y artistas) y lo último que has escuchado. Al final, tu colección y los Ajustes.
package com.nocheconfy.apolus.ui

import com.nocheconfy.apolus.plataforma.Dispositivo

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import com.nocheconfy.apolus.plataforma.LocalContexto
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nocheconfy.apolus.amigos.Amigos
import com.nocheconfy.apolus.datos.AspectoListas
import com.nocheconfy.apolus.datos.Biblioteca
import com.nocheconfy.apolus.datos.Escuchas
import com.nocheconfy.apolus.datos.Favoritas
import com.nocheconfy.apolus.datos.Mezclas
import com.nocheconfy.apolus.musica.Mando
import java.util.Calendar

@Composable
fun TuPantalla(nav: Navegacion) {
    val canciones by Biblioteca.canciones.collectAsState()
    val escuchas by Escuchas.datos.collectAsState()
    val total by Escuchas.totalMs.collectAsState()
    val favs by Favoritas.datos.collectAsState()
    val mezclas by Mezclas.mezclas.collectAsState()
    val perfil by Amigos.perfil.collectAsState()
    val amigos by Amigos.lista.collectAsState()
    val anio = remember { Calendar.getInstance().get(Calendar.YEAR) }
    val foto = rememberFotoPerfil()
    val cambiarBanner = rememberBannerPerfil()

    val porCancion = remember(canciones, escuchas) { Escuchas.porCancion(escuchas).filter { it.second.veces > 0 } }
    val cabecera = remember(porCancion) { porCancion.sortedByDescending { it.second.veces }.take(20) }
    val discos = remember(canciones, porCancion) {
        val albumes = Biblioteca.albumes(canciones).associateBy { it.id }
        porCancion.filter { it.first.album.isNotBlank() }.groupBy { it.first.albumId }
            .mapNotNull { (id, l) -> albumes[id]?.let { Triple(it, l.sumOf { x -> x.second.ms }, l.sumOf { x -> x.second.veces }) } }
            .filter { it.second > 0 }.sortedByDescending { it.second }.take(12)
    }
    val artistas = remember(porCancion) { Escuchas.porArtista(porCancion).take(12) }
    val recientes = remember(porCancion) { porCancion.sortedByDescending { it.second.ultima }.take(8) }
    val distintas = porCancion.size
    val autoresOidos = remember(canciones, escuchas) { escuchas.keys.mapNotNull { Biblioteca.cancion(it)?.artistaPrincipal }.distinct().size }
    val musas = remember(canciones, favs) { favs.mapNotNull { Biblioteca.cancion(it) }.sortedBy { it.titulo.lowercase() } }
    val guardadas = mezclas.filter { it.guardada }
    val listas = (if (musas.isNotEmpty()) 1 else 0) + guardadas.size
    val ctx = LocalContexto.current
    LaunchedEffect(Unit) { Mezclas.cargar(ctx) }

    val tono = perfil?.color ?: 210
    val colorTu = rememberColorPerfil(tono, perfil?.id, perfil?.banner)
    var pestana by rememberSaveable { mutableStateOf(0) }
    var todas by rememberSaveable { mutableStateOf(false) }
    val desplazado = rememberLazyListState()
    Box(Modifier.fillMaxSize()) {
        TintePerfil(colorTu, desplazado)
        LazyColumn(Modifier.fillMaxSize().anchoLectura(1040.dp), state = desplazado, contentPadding = PaddingValues(bottom = RellenoAbajo)) {
            item(key = "cabecera") {
                val linea = buildList {
                    val n = amigos.amigos.size
                    if (perfil != null && n > 0) add(if (n == 1) "1 amigo" else "$n amigos")
                    if (listas > 0) add(if (listas == 1) "1 lista" else "$listas listas")
                    val min = total / 60_000
                    if (min > 0) add(if (min >= 120) "${min / 60} h escuchadas" else "$min min escuchados")
                    if (size < 2) add(cuantas(canciones.size) + " en tu ${Dispositivo.nombre}")
                }.joinToString(" · ")
                CabeceraPerfil(
                    perfil?.nombre ?: "Tú", tono, perfil?.id, perfil?.foto, linea, nav,
                    arriba = {
                        if (perfil != null) {
                            BotonIcono(Ic.Fondo, "Cambiar el banner", tam = 42.dp, fondo = Color.Black.copy(alpha = 0.35f)) { cambiarBanner() }
                            Spacer(Modifier.width(8.dp))
                        }
                        BotonIcono(Ic.Ajustes, "Ajustes", Modifier.zona("ajustes"), tam = 42.dp, fondo = Color.Black.copy(alpha = 0.35f)) { nav.abrir(Pagina.Ajustes) }
                    },
                    pastilla = { if (perfil != null) PastillaPerfil("Editar perfil", Ic.Pincel) { nav.abrir(Pagina.EditarPerfil) } },
                    alFoto = if (perfil != null) foto else null,
                    banner = perfil?.banner,
                )
            }
            // tus amigos (sin perfil: crearlo)
            item(key = "amigos") { AmigosEnTu(nav) }
            // tus aparatos, traer listas y (si lo has traído) tu Spotify
            item(key = "accesos") {
                Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 22.dp).fillMaxWidth().entrada().vidrio(RoundedCornerShape(24.dp))) {
                    Fila(Ic.Aparatos, A.Verde, "Tus aparatos", "Pasa la música entre tu móvil, tu tablet y tu PC") {
                        nav.abrir(Pagina.Ajuste(SubAjuste.Dispositivos))
                    }
                    Separador()
                    LaunchedEffect(Unit) { com.nocheconfy.apolus.datos.Spotify.cargar(ctx) }
                    val deSpotify by com.nocheconfy.apolus.datos.Spotify.historial.collectAsState()
                    Fila(Ic.Chispa, A.Fucsia, "Tus gustos", "Tus artistas y su escena · trae tu Wrapped o tu Recap") { nav.abrir(Pagina.Gustos) }
                    Separador()
                    Fila(Ic.Importar, A.Acento, "Traer listas", "De Spotify, YouTube Music y más") { nav.abrir(Pagina.Importar) }
                    Separador()
                    Fila(
                        Ic.Historial, A.VerdeVivo, "Tu Spotify",
                        deSpotify?.let { "${com.nocheconfy.apolus.datos.Spotify.horas(it.totalMs)} allí desde ${java.time.Instant.ofEpochMilli(it.desde).atZone(java.time.ZoneId.systemDefault()).year} · tus listas" }
                            ?: "Lo que has escuchado allí, con tus datos de Spotify",
                    ) { nav.abrir(Pagina.Spotify) }
                }
            }
            // del 1 de diciembre al 6 de enero: tu Odisea
            item(key = "odisea") { TarjetaAbrirOdisea(Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp).entrada()) }
            // el año: el tiempo escuchado en grande (solo lo ves tú: a tus amigos no les llega)
            item(key = "anio") {
                Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp).fillMaxWidth().entrada().vidrio(RoundedCornerShape(28.dp)).padding(22.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Tu $anio", style = cuerpo(13, A.Suave, FontWeight.SemiBold), modifier = Modifier.weight(1f))
                        Icon(Ic.Candado, null, Modifier.size(13.dp), tint = A.Tenue)
                        Text("Solo lo ves tú", style = cuerpo(12, A.Tenue), modifier = Modifier.padding(start = 5.dp))
                    }
                    Row(verticalAlignment = Alignment.Bottom, modifier = Modifier.padding(top = 4.dp)) {
                        // la cifra cuenta hasta su valor al abrir «Tú» (se ve pocas veces: aquí cabe un detalle)
                        val cuenta = remember { androidx.compose.animation.core.Animatable(0f) }
                        LaunchedEffect(total) { cuenta.animateTo(total.toFloat(), androidx.compose.animation.core.tween(1200, 150, easing = Salida)) }
                        // la unidad es la del valor final (que no cambie de «minutos» a «horas» mientras cuenta)
                        val unidad = horas(total).second
                        val min = cuenta.value.toLong() / 60_000
                        val cifra = if (unidad == "horas") "%.1f".format(min / 60f).replace('.', ',').removeSuffix(",0") else "$min"
                        Text(cifra, style = titulo(64))
                        Text(unidad, style = titulo(22, A.Suave), modifier = Modifier.padding(start = 8.dp, bottom = 10.dp))
                    }
                    Text("escuchando música en Apolus", style = cuerpo(14, A.Suave))
                    Row(Modifier.padding(top = 18.dp).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Cifra("$distintas", if (distintas == 1) "canción distinta" else "canciones distintas", A.Rosa, Modifier.weight(1f))
                        Cifra("$autoresOidos", if (autoresOidos == 1) "artista escuchado" else "artistas escuchados", A.Violeta, Modifier.weight(1f))
                    }
                    if (!com.nocheconfy.apolus.datos.Odisea.abierta()) Text(
                        "Tu Odisea, el resumen de tu año, se abre el 1 de diciembre.", style = cuerpo(13, A.Tenue),
                        modifier = Modifier.padding(top = 14.dp),
                    )
                }
            }
            // tus listas: tus «Me gusta» y las que has guardado
            if (listas > 0) item(key = "listas") {
                Column(Modifier.padding(top = 26.dp)) {
                    TituloSeccion("Tus listas")
                    LazyRow(Modifier.padding(top = 12.dp), contentPadding = PaddingValues(horizontal = 18.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        if (musas.isNotEmpty()) item(key = "musas") {
                            TarjetaLista("Musas", cuantas(musas.size), { m -> IconoListaTuya("musas", m) { DibujoTarjeta("dibujo:corazon:ffe5486a", it) } }) {
                                nav.abrir(Pagina.Lista("Tus favoritas", "Musas", musas))
                            }
                        }
                        items(guardadas, key = { it.id }) { mz ->
                            TarjetaLista(mz.titulo, cuantas(mz.canciones.size), { m ->
                                IconoListaTuya(mz.id, m) { PortadaMezcla(mz, it, conNombre = false, forma = esquinas(14)) }
                            }) { abrirMezcla(nav, mz) }
                        }
                    }
                }
            }
            loQueMas(
                "Lo que más escuchas",
                listOf(
                    "Canciones" to cabecera.mapIndexed { i, (c, e) ->
                        Destacada(c.titulo, c.artista, "${e.veces}", { m -> Portada(c, m, lado = 128, forma = esquinas(14)) }) {
                            Mando.tocar(cabecera.map { it.first }, i, nombre = "De cabecera")
                        }
                    },
                    "Álbumes" to discos.map { (a, _, veces) ->
                        Destacada(a.titulo, a.artista, "$veces", { m -> Portada(a.canciones.first(), m, lado = 128, forma = esquinas(14)) }) {
                            nav.abrir(Pagina.Lista(a.artista, a.titulo, a.canciones))
                        }
                    },
                    "Artistas" to artistas.map { (n, ms, c) ->
                        Destacada(n, tiempoCorto(ms), "", { m -> Portada(c, m, lado = 128, forma = CircleShape) }) {
                            abrirArtista(nav, n, canciones.filter { it.artistaPrincipal == n })
                        }
                    },
                ),
                pestana, { pestana = it; todas = false }, todas, { todas = !todas },
            )
            // lo último que has escuchado (como en el perfil de tus amigos)
            if (recientes.isNotEmpty()) {
                item(key = "ultimo") { TituloSeccion("Lo último que has escuchado", Modifier.padding(top = 26.dp, bottom = 6.dp)) }
                items(recientes.size, key = { "u-${recientes[it].first.id}" }) { i ->
                    val (c, e) = recientes[i]
                    FilaReciente(c, haceCuanto(e.ultima, System.currentTimeMillis())) {
                        Mando.tocar(recientes.map { it.first }, i, nombre = "Lo último que has escuchado")
                    }
                }
            }
            if (escuchas.isEmpty()) item { Vacio("Pon algo de música: aquí irá apareciendo tu año") }
            // tu biblioteca, en tres cifras
            item { Encabezado("En tu ${Dispositivo.nombre}", "Tu colección", Modifier.padding(top = 30.dp, bottom = 12.dp)) }
            item {
                val albumes = remember(canciones) { canciones.map { it.albumId }.distinct().size }
                val autores = remember(canciones) { canciones.map { it.artistaPrincipal }.distinct().size }
                Row(Modifier.padding(horizontal = 16.dp).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Cifra("${canciones.size}", if (canciones.size == 1) "canción" else "canciones", A.Azul, Modifier.weight(1f)) { nav.ir(Seccion.Biblioteca) }
                    Cifra("$albumes", if (albumes == 1) "álbum" else "álbumes", A.Naranja, Modifier.weight(1f)) { nav.ir(Seccion.Biblioteca) }
                    Cifra("$autores", if (autores == 1) "artista" else "artistas", A.Turquesa, Modifier.weight(1f)) { nav.ir(Seccion.Biblioteca) }
                }
            }
            item {
                Fila(Ic.Ajustes, A.Indigo, "Ajustes", "Reproductor, letras y biblioteca",
                    Modifier.padding(start = 16.dp, end = 16.dp, top = 22.dp).vidrio(RoundedCornerShape(24.dp))) {
                    nav.abrir(Pagina.Ajustes)
                }
            }
        }
    }
}

/** Una canción que has escuchado hace poco: su portada, título y artista, y cuándo. */
@Composable
private fun FilaReciente(c: com.nocheconfy.apolus.datos.Cancion, cuando: String, alTocar: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 14.dp).clip(RoundedCornerShape(16.dp)).menuCancion(c).pulsable(hundir = 0.98f, alTocar = alTocar)
            .padding(horizontal = 4.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Portada(c, Modifier.size(52.dp), lado = 128, forma = esquinas(12))
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(c.titulo, style = cuerpo(16, A.Texto, FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Row(verticalAlignment = Alignment.CenterVertically) {
                MarcasFila(c)
                Text(c.artista, style = cuerpo(13, A.Tenue), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        Text(cuando, style = cuerpo(13, A.Suave), modifier = Modifier.padding(end = 6.dp))
    }
}

/** El icono de una lista tuya en tarjeta: el dibujo que le pusiste (con su círculo), tu foto o la carátula, o [defecto]. */
@Composable
private fun IconoListaTuya(clave: String, modifier: Modifier, forma: Shape = esquinas(14), defecto: @Composable (Modifier) -> Unit) {
    val datos by AspectoListas.datos.collectAsState()
    val icono = datos[clave]?.icono
    when {
        icono == null -> defecto(modifier)
        icono.startsWith("dibujo:") -> DibujoTarjeta(icono, modifier, forma)
        else -> ImagenAspecto(icono, modifier, forma, lado = 320)
    }
}

@Composable
private fun Cifra(valor: String, nombre: String, color: Color, modifier: Modifier = Modifier, alTocar: (() -> Unit)? = null) {
    Column(
        modifier.then(if (alTocar != null) Modifier.pulsable(hundir = 0.97f, alTocar = alTocar) else Modifier).vidrio(RoundedCornerShape(22.dp))
            .padding(horizontal = 14.dp, vertical = 14.dp)
    ) {
        Box(Modifier.size(width = 18.dp, height = 4.dp).clip(RoundedCornerShape(2.dp)).background(color))
        Text(valor, style = titulo(28), maxLines = 1, modifier = Modifier.padding(top = 10.dp))
        Text(nombre, style = cuerpo(12, A.Suave), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

private fun horas(ms: Long): Pair<String, String> {
    val min = ms / 60_000
    return if (min < 120) "$min" to (if (min == 1L) "minuto" else "minutos")
    else "%.1f".format(min / 60f).replace('.', ',').removeSuffix(",0") to "horas"
}

@Composable
private fun Separador() {
    Box(Modifier.padding(start = 66.dp).fillMaxWidth().height(1.dp).background(A.Linea))
}

/** Una fila de ajuste: su icono sobre un cuadrito de su color, el nombre y una línea que explica. */
@Composable
private fun Fila(icono: ImageVector, color: Color, nombre: String, detalle: String, modifier: Modifier = Modifier, alTocar: (() -> Unit)? = null) {
    Row(
        modifier.fillMaxWidth().then(
            if (alTocar != null) Modifier.pulsable(hundir = 0.98f, alTocar = alTocar).clip(RoundedCornerShape(24.dp)) else Modifier
        ).padding(horizontal = 14.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(38.dp).clip(RoundedCornerShape(12.dp)).background(color.copy(alpha = 0.18f)), contentAlignment = Alignment.Center) {
            Icon(icono, null, Modifier.size(20.dp), tint = color)
        }
        Column(Modifier.weight(1f).padding(start = 14.dp)) {
            Text(nombre, style = cuerpo(16, A.Texto, FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(detalle, style = cuerpo(13, A.Suave), maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        if (alTocar != null) {
            Spacer(Modifier.width(8.dp))
            Icon(Ic.Derecha, null, Modifier.size(18.dp), tint = A.Tenue)
        }
    }
}
