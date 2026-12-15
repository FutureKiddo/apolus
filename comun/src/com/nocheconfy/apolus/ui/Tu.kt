// «Tú»: tu año en música (tiempo escuchado, tus artistas y canciones de cabecera) y, desde aquí, los Ajustes, cada
// familia con su color para encontrarla de un vistazo.
package com.nocheconfy.apolus.ui

import com.nocheconfy.apolus.plataforma.Dispositivo

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import com.nocheconfy.apolus.plataforma.LocalContexto
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nocheconfy.apolus.datos.Biblioteca
import com.nocheconfy.apolus.datos.Cancion
import com.nocheconfy.apolus.datos.Escuchas
import com.nocheconfy.apolus.musica.Mando
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Calendar

@Composable
fun TuPantalla(nav: Navegacion) {
    val canciones by Biblioteca.canciones.collectAsState()
    val escuchas by Escuchas.datos.collectAsState()
    val total by Escuchas.totalMs.collectAsState()
    val anio = remember { Calendar.getInstance().get(Calendar.YEAR) }

    val artistas = remember(canciones, escuchas) {
        val m = HashMap<String, Long>()
        for ((id, e) in escuchas) Biblioteca.cancion(id)?.let { m[it.artistaPrincipal] = (m[it.artistaPrincipal] ?: 0) + e.ms }
        m.entries.filter { it.value > 0 }.sortedByDescending { it.value }.take(5).map { it.key to it.value }
    }
    val cabecera = remember(canciones, escuchas) {
        Escuchas.porCancion(escuchas).filter { it.second.veces > 0 }.sortedByDescending { it.second.veces }
            .map { it.first to it.second.veces }.take(5)
    }
    val distintas = remember(canciones, escuchas) { Escuchas.porCancion(escuchas).count { it.second.veces > 0 } }
    val autoresOidos = remember(canciones, escuchas) { escuchas.keys.mapNotNull { Biblioteca.cancion(it)?.artistaPrincipal }.distinct().size }

    LazyColumn(Modifier.fillMaxSize().anchoLectura(1040.dp), contentPadding = PaddingValues(bottom = RellenoAbajo)) {
        item {
            Row(Modifier.statusBarsPadding().padding(horizontal = 20.dp, vertical = 14.dp).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Tú", style = titulo(34), modifier = Modifier.weight(1f))
                BotonIcono(Ic.Ajustes, "Ajustes") { nav.abrir(Pagina.Ajustes) }
            }
        }
        if (com.nocheconfy.apolus.amigos.Amigos.disponible) item {
            val (detalle, nuevas) = detalleAmigosTu()
            Box {
                Fila(
                    Ic.Amigos, A.Rosa, "Amigos", detalle,
                    Modifier.padding(start = 16.dp, end = 16.dp, bottom = 10.dp).vidrio(RoundedCornerShape(24.dp)),
                ) { nav.abrir(Pagina.Amigos) }
                // solicitudes sin ver: un punto rosa en el icono
                if (nuevas > 0) Box(Modifier.padding(start = 56.dp, top = 8.dp).size(12.dp).clip(RoundedCornerShape(6.dp)).background(A.Rosa))
            }
        }
        item {
            Fila(
                Ic.Aparatos, A.Verde, "Tus aparatos", "Pasa la música entre tu móvil, tu tablet y tu PC",
                Modifier.padding(horizontal = 16.dp).vidrio(RoundedCornerShape(24.dp)),
            ) { nav.abrir(Pagina.Ajuste(SubAjuste.Dispositivos)) }
        }
        item {
            val ctx = LocalContexto.current
            LaunchedEffect(Unit) { com.nocheconfy.apolus.datos.Spotify.cargar(ctx) }
            val deSpotify by com.nocheconfy.apolus.datos.Spotify.historial.collectAsState()
            Fila(
                Ic.Importar, A.VerdeVivo, "Spotify",
                deSpotify?.let { "${com.nocheconfy.apolus.datos.Spotify.horas(it.totalMs)} allí desde ${java.time.Instant.ofEpochMilli(it.desde).atZone(java.time.ZoneId.systemDefault()).year} · tus listas" }
                    ?: "Trae tus listas y lo que has escuchado allí",
                Modifier.padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 10.dp).vidrio(RoundedCornerShape(24.dp)),
            ) { nav.abrir(Pagina.Spotify) }
        }
        // el año: el tiempo escuchado en grande
        item {
            Column(Modifier.padding(horizontal = 16.dp).fillMaxWidth().entrada().vidrio(RoundedCornerShape(28.dp)).padding(22.dp)) {
                Text("Tu $anio", style = cuerpo(13, A.Suave, FontWeight.SemiBold))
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
            }
        }
        if (artistas.isNotEmpty()) {
            item { Encabezado("A quien más escuchas", "Coro", Modifier.padding(top = 30.dp, bottom = 12.dp)) }
            item {
                val max = artistas.first().second.toFloat()
                Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    artistas.forEachIndexed { i, (nombre, ms) ->
                        // las barras crecen desde la izquierda, una detrás de otra
                        val crece = remember { androidx.compose.animation.core.Animatable(0f) }
                        LaunchedEffect(Unit) {
                            kotlinx.coroutines.delay(180L + i * 70L)
                            crece.animateTo(1f, androidx.compose.animation.core.tween(700, easing = Salida))
                        }
                        Column(Modifier.entrada(8.dp).pulsable(hundir = 0.98f) {
                            abrirArtista(nav, nombre, canciones.filter { it.artistaPrincipal == nombre })
                        }) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("${i + 1}", style = titulo(17, A.Tenue), modifier = Modifier.width(24.dp))
                                Text(nombre, style = cuerpo(16, A.Texto, FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                Text(minutos(ms), style = cuerpo(13, A.Suave))
                            }
                            Box(Modifier.padding(start = 24.dp, top = 6.dp).fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)).background(A.Vidrio)) {
                                Box(Modifier.fillMaxWidth((ms / max).coerceIn(0.04f, 1f) * crece.value.coerceAtLeast(0.001f)).fillMaxHeight().clip(RoundedCornerShape(3.dp))
                                    .background(if (i == 0) Color.White else Color.White.copy(alpha = 0.45f)))
                            }
                        }
                    }
                }
            }
        }
        if (cabecera.isNotEmpty()) {
            item {
                Encabezado("Las que más vuelven", "De cabecera", Modifier.padding(top = 30.dp, bottom = 10.dp)) {
                    nav.abrir(Pagina.Lista("Las que más vuelven", "De cabecera", cabecera.map { it.first }))
                }
            }
            itemsIndexed(cabecera) { i, (c, veces) ->
                val estado by Mando.estado.collectAsState()
                FilaCancion(c, estado.cancion?.id == c.id, Modifier.padding(horizontal = 10.dp), numero = i + 1, derecha = {
                    Text("$veces ${if (veces == 1) "vez" else "veces"}", style = cuerpo(13, A.Suave), modifier = Modifier.padding(end = 6.dp))
                }) { Mando.tocar(cabecera.map { it.first }, i, nombre = "De cabecera") }
            }
        }
        if (escuchas.isEmpty()) {
            item { Vacio("Pon algo de música: aquí irá apareciendo tu año") }
        }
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
            Fila(Ic.Ajustes, A.Indigo, "Ajustes", "Reproductor, letras y biblioteca", Modifier.padding(start = 16.dp, end = 16.dp, top = 22.dp).vidrio(RoundedCornerShape(24.dp))) {
                nav.abrir(Pagina.Ajustes)
            }
        }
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

private fun minutos(ms: Long): String {
    val min = ms / 60_000
    return if (min < 60) "$min min" else "${min / 60} h ${min % 60} min"
}

@Composable
private fun Grupo(nombre: String, color: Color) {
    Text(nombre, style = cuerpo(14, color, FontWeight.Bold), modifier = Modifier.padding(start = 8.dp, top = 22.dp, bottom = 8.dp))
}

@Composable
private fun Bloque(contenido: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().vidrio(RoundedCornerShape(24.dp))) { contenido() }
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
