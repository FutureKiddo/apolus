// Lo que se ve de «Tus mezclas»: la fila de Inicio (cada mezcla con su mosaico de 4 portadas y su nombre encima), el
// botón de guardar de su página y «Tus ondas», donde marcas los géneros que te gustan y cada cuánto se renuevan.
package com.nocheconfy.apolus.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nocheconfy.apolus.datos.Cancion
import com.nocheconfy.apolus.datos.Mezclas
import com.nocheconfy.apolus.datos.Op
import com.nocheconfy.apolus.musica.EstadoMusica
import com.nocheconfy.apolus.plataforma.LocalContexto
import com.nocheconfy.apolus.red.Red
import kotlinx.coroutines.launch

/** Abre una mezcla en su página (la de una lista, con «Guardar»). */
fun abrirMezcla(nav: Navegacion, m: Mezclas.Mezcla) = nav.abrir(Pagina.Lista(m.kicker, m.titulo, m.canciones, mezcla = m.id))

/** Cuánto falta para que se renueve, dicho corto: «hoy», «mañana», «en 3 días». */
fun cuandoSeRenueva(): String {
    val dias = ((Mezclas.proxima() - System.currentTimeMillis()) / 86_400_000L).toInt()
    return when { dias <= 0 -> "hoy"; dias == 1 -> "mañana"; else -> "en $dias días" }
}

/**
 * La portada de una mezcla (0.17, como las «Mix diario» pero nuestra): la carátula de su artista a todo lo ancho, que
 * abajo se funde en un color (el de la carátula en las de un artista, uno propio por onda y violeta en «Descubre»), con
 * una etiqueta arriba y su nombre en grande. Sin nombre (en las cabeceras y la barra del PC), la carátula con una franja
 * de su color abajo.
 */
@Composable
fun PortadaMezcla(m: Mezclas.Mezcla, modifier: Modifier, conNombre: Boolean = true, forma: androidx.compose.ui.graphics.Shape = esquinas(20)) {
    // el icono que le has puesto (o la carátula que tenía en Spotify), si lo tiene
    val aspecto by com.nocheconfy.apolus.datos.AspectoListas.datos.collectAsState()
    val propio = aspecto[m.id]?.icono
    if (propio != null) {
        Box(modifier.clip(forma)) {
            ImagenAspecto(propio, Modifier.fillMaxSize(), forma, lado = 320)
            if (conNombre && !propio.startsWith("url:")) NombreMezcla(m.titulo)
        }
        return
    }
    // la canción que da la cara: en la de un artista, una suya
    val cara = remember(m.id) {
        val de = m.de.substringAfter(':').trim()
        m.canciones.firstOrNull { de.isNotEmpty() && it.artistaPrincipal.equals(de, ignoreCase = true) } ?: m.canciones.firstOrNull()
    }
    val tinte by rememberTinte(cara, Color(0xFF4A4A52))
    val color = when (m.tipo) {
        "descubrir" -> Color(0xFF6D4FD1)
        "onda" -> COLORES_DIBUJO[(m.de.ifBlank { m.titulo }.hashCode() and 0x7fffffff) % COLORES_DIBUJO.size]
        else -> lerp(tinte, Color.Black, 0.25f)
    }
    Box(modifier.clip(forma).background(A.VidrioFuerte)) {
        Portada(cara, Modifier.fillMaxSize(), lado = 320, forma = RoundedCornerShape(0.dp))
        if (conNombre) {
            Box(Modifier.matchParentSize().background(Brush.verticalGradient(0.3f to Color.Transparent, 0.62f to color.copy(alpha = 0.72f), 1f to color)))
            val etiqueta = when (m.tipo) { "descubrir" -> "NUEVO"; "onda" -> "ONDA"; else -> "MEZCLA" }
            Text(etiqueta, style = cuerpo(9, Color.White, FontWeight.Bold), letterSpacing = 1.6.sp,
                modifier = Modifier.align(Alignment.TopStart).padding(9.dp).clip(RoundedCornerShape(6.dp)).background(color).padding(horizontal = 7.dp, vertical = 3.dp))
            val larga = m.titulo.split(' ').maxOfOrNull { it.length } ?: 0
            Text(m.titulo, style = titulo(if (larga <= 8) 22 else if (larga <= 12) 18 else 15), color = Color.White, maxLines = 2,
                overflow = TextOverflow.Ellipsis, modifier = Modifier.align(Alignment.BottomStart).padding(horizontal = 12.dp, vertical = 11.dp))
        } else Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().fillMaxHeight(0.1f).background(color))
    }
}

/** El nombre de una mezcla abajo de su portada, sobre un velo oscuro. */
@Composable
private fun androidx.compose.foundation.layout.BoxScope.NombreMezcla(titulo: String) {
    Box(Modifier.matchParentSize().background(Brush.verticalGradient(0.35f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.78f))))
    // la palabra más larga tiene que caber entera (nunca «Descubrimien-to»)
    val larga = titulo.split(' ').maxOfOrNull { it.length } ?: 0
    Text(titulo, style = titulo(if (larga <= 9) 20 else if (larga <= 12) 17 else 15), color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis,
        modifier = Modifier.align(Alignment.BottomStart).padding(12.dp))
}

@Composable
private fun TarjetaMezcla(m: Mezclas.Mezcla, alTocar: () -> Unit) {
    Column(Modifier.width(148.dp).entrada().pulsable(hundir = 0.96f, crecer = 1.025f, alTocar = alTocar)) {
        Box {
            PortadaMezcla(m, Modifier.size(148.dp))
            if (m.guardada) Box(Modifier.align(Alignment.TopEnd).padding(8.dp).size(26.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.55f)),
                contentAlignment = Alignment.Center) { Icon(Ic.MarcadorLleno, "Guardada", Modifier.size(13.dp), tint = Color.White) }
        }
        Spacer(Modifier.height(8.dp))
        Text(m.kicker, style = cuerpo(13, A.Tenue), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(m.detalle, style = cuerpo(13, A.Suave), maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

/** Una mezcla en camino: su sitio, latiendo. */
@Composable
private fun TarjetaHaciendo(nombre: String) {
    Column(Modifier.width(148.dp)) {
        Box(Modifier.size(148.dp).clip(esquinas(20)).background(A.VidrioFuerte), contentAlignment = Alignment.BottomStart) {
            Text(nombre, style = titulo(19), color = A.Suave, maxLines = 2, modifier = Modifier.padding(12.dp))
        }
        Spacer(Modifier.height(8.dp))
        Text("Haciéndola…", style = cuerpo(13, A.Tenue))
    }
}

/** La última tarjeta de la fila: para ir a «Tus ondas». */
@Composable
private fun TarjetaOndas(nav: Navegacion, vacio: Boolean) {
    Column(Modifier.width(148.dp).entrada().pulsable(hundir = 0.96f, crecer = 1.025f) { nav.abrir(Pagina.Ondas) }) {
        Box(Modifier.size(148.dp).clip(esquinas(20)).background(A.VidrioFuerte).border(1.dp, Color.White.copy(alpha = 0.08f), esquinas(20)),
            contentAlignment = Alignment.Center) {
            Icon(Ic.Ondas, null, Modifier.size(34.dp), tint = A.Texto)
        }
        Spacer(Modifier.height(8.dp))
        Text(if (vacio) "Elige tus ondas" else "Tus ondas", style = cuerpo(15, A.Texto, FontWeight.SemiBold), maxLines = 1)
        Text(if (vacio) "Y te hago mezclas" else "Añade géneros", style = cuerpo(13, A.Tenue), maxLines = 1)
    }
}

/** La fila de Inicio: «Hechas para ti · Tus mezclas», con flechas, y lo que se está haciendo en su sitio. */
@Composable
fun FilaMezclas(nav: Navegacion) {
    if (!Red.disponible) return
    val ctx = LocalContexto.current
    val mezclas by Mezclas.mezclas.collectAsState()
    val haciendo by Mezclas.haciendo.collectAsState()
    LaunchedEffect(Unit) { Mezclas.pedir(ctx) }
    val vivas = mezclas.filter { !it.guardada }
    val lista = rememberLazyListState()
    val ambito = rememberCoroutineScope()
    SeguirAlPrincipio(lista, vivas.map { it.id } + haciendo)
    // en el recorrido se ilumina todo: el título y las tarjetas
    Column(Modifier.padding(top = 30.dp).zona("mezclas")) {
        Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 14.dp), verticalAlignment = Alignment.Bottom) {
            Column(Modifier.weight(1f)) {
                Text(if (vivas.isEmpty()) "Hechas para ti" else "Se renuevan ${cuandoSeRenueva()}", style = cuerpo(13, A.Rotulo, FontWeight.Medium), maxLines = 1)
                Text("Tus mezclas", style = titulo(23), maxLines = 1)
            }
            listOf(Ic.Atras to -1, Ic.Derecha to 1).forEachIndexed { i, (ic, s) ->
                if (i == 1) Spacer(Modifier.width(8.dp))
                val puede = if (s < 0) lista.canScrollBackward else lista.canScrollForward
                Box(Modifier.size(34.dp).pulsable(hundir = 0.88f) {
                    if (puede) ambito.launch { lista.animateScrollBy(s * lista.layoutInfo.viewportSize.width * 0.82f, tween(520, easing = Cruce)) }
                }.clip(CircleShape).background(A.VidrioFuerte), contentAlignment = Alignment.Center) {
                    Icon(ic, null, Modifier.size(16.dp), tint = if (puede) A.Texto else A.Tenue)
                }
            }
        }
        LazyRow(Modifier.padding(top = 14.dp), state = lista, contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            items(vivas, key = { it.id }) { m -> TarjetaMezcla(m) { abrirMezcla(nav, m) } }
            items(haciendo.filter { de -> vivas.none { it.de == de } }.toList(), key = { "h-$it" }) { TarjetaHaciendo(if (it == "descubrir") "Descubrimiento" else it) }
            item(key = "ondas") { TarjetaOndas(nav, vivas.isEmpty() && haciendo.isEmpty()) }
        }
    }
}

/** El botón «Guardar» de la página de una mezcla: lleno si ya está guardada. En una lista traída (Spotify…), «Quitar». */
@Composable
fun BotonGuardarMezcla(id: String, tam: Dp = 48.dp, alQuitar: () -> Unit = {}) {
    val mezclas by Mezclas.mezclas.collectAsState()
    val m = mezclas.firstOrNull { it.id == id }
    if (m?.tipo == "spotify") {
        var preguntar by remember { mutableStateOf(false) }
        BotonIcono(Ic.Papelera, "Quitar de tu biblioteca", tam = tam, iconoTam = 20.dp, fondo = Color.Transparent, color = A.Texto) { preguntar = true }
        if (preguntar) Confirmar("¿Quitar «${m.titulo}»?", "Se quita de tu Biblioteca. Puedes volver a traerla cuando quieras.", "Quitar",
            { preguntar = false }) {
            preguntar = false
            Mezclas.quitar(id)
            alQuitar()
            Avisos.decir("Quitada de tu biblioteca")
        }
        return
    }
    val guardada = m?.guardada == true
    val color by animateColorAsState(if (guardada) A.Verde else A.Texto, tween(200), label = "guardar")
    BotonIcono(if (guardada) Ic.MarcadorLleno else Ic.Marcador, if (guardada) "Quitar de tu biblioteca" else "Guardar en tu biblioteca",
        tam = tam, iconoTam = 21.dp, fondo = Color.Transparent, color = color) {
        Mezclas.guardarMezcla(id, !guardada)
        Avisos.decir(if (guardada) "Ya no está guardada: se irá al renovar" else "Guardada en tu biblioteca para siempre")
    }
}

/** La línea de debajo del nombre de una mezcla: cuándo se va (o que está guardada). */
@Composable
fun AvisoMezcla(id: String, modifier: Modifier = Modifier) {
    val mezclas by Mezclas.mezclas.collectAsState()
    val m = mezclas.firstOrNull { it.id == id } ?: return
    if (m.tipo == "spotify") {
        // una traída que es un álbum (o un EP, o un sencillo) no cuenta como lista: sale en «Álbumes». Se puede cambiar.
        val album = m.esAlbum
        Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                "Traída ${m.kicker.replaceFirstChar { it.lowercase() }} · en " + if (album) "Álbumes" else "Listas",
                style = cuerpo(13, A.Verde), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
            )
            Text(
                if (album) "Es una lista" else "Es un álbum", style = cuerpo(13, A.Texto, FontWeight.SemiBold),
                modifier = Modifier.padding(start = 10.dp).clip(RoundedCornerShape(16.dp)).background(A.VidrioFuerte)
                    .pulsable(hundir = 0.94f) {
                        Mezclas.ponerClase(m.id, if (album) "lista" else "album")
                        Avisos.decir(if (album) "Ahora sale en Listas" else "Ahora sale en Álbumes")
                    }
                    .padding(horizontal = 12.dp, vertical = 6.dp),
            )
        }
        return
    }
    Text(
        if (m.guardada) "Guardada en tu biblioteca" else "Se renueva ${cuandoSeRenueva()} · guárdala para quedártela",
        style = cuerpo(13, if (m.guardada) A.Verde else A.Tenue), modifier = modifier,
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OndasPantalla(nav: Navegacion) {
    val ondas by Mezclas.ondas.collectAsState()
    var propia by remember { mutableStateOf("") }
    var cada by remember { mutableStateOf(Op.mezclasCada.v.toInt()) }
    val todas = remember(ondas) { (Mezclas.CATALOGO.map { it.nombre } + ondas).distinctBy { it.lowercase() } }
    LazyColumn(Modifier.fillMaxSize().anchoLectura(980.dp), contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = RellenoAbajo)) {
        item {
            Column(Modifier.statusBarsPadding().padding(top = 14.dp)) {
                BotonIcono(Ic.Atras, "Volver") { nav.pila.removeAt(nav.pila.lastIndex) }
                Text("Tus ondas", style = titulo(40), modifier = Modifier.padding(top = 20.dp))
                Text("Marca los géneros que te gustan y te hago una mezcla de cada uno, con lo que más suena ahora. " +
                    "Las que no guardes se cambian por otras nuevas cada ${Mezclas.cadaTexto()}.",
                    style = cuerpo(15, A.Suave), modifier = Modifier.padding(top = 10.dp))
            }
        }
        item {
            FlowRow(Modifier.padding(top = 22.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                for (o in todas) {
                    val si = ondas.any { it.equals(o, true) }
                    Row(
                        Modifier.pulsable(hundir = 0.94f) { Mezclas.gustarOnda(o, !si) }.clip(CircleShape)
                            .background(if (si) Color.White else A.VidrioFuerte).padding(start = 14.dp, end = 12.dp, top = 9.dp, bottom = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(o, style = cuerpo(15, if (si) Color.Black else A.Texto, FontWeight.SemiBold))
                        Spacer(Modifier.width(7.dp))
                        Icon(if (si) Ic.Corazon else Ic.CorazonLinea, null, Modifier.size(15.dp), tint = if (si) Color(0xFFE5486A) else A.Tenue)
                    }
                }
            }
        }
        item {
            Text("¿No está la tuya?", style = cuerpo(15, A.Texto, FontWeight.SemiBold), modifier = Modifier.padding(top = 26.dp, bottom = 10.dp))
            Row(Modifier.fillMaxWidth().height(50.dp).clip(RoundedCornerShape(25.dp)).background(A.VidrioFuerte).padding(start = 18.dp, end = 6.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) {
                    if (propia.isEmpty()) Text("Escribe un género: «jersey club», «bossa nova»…", style = cuerpo(15, A.Tenue), maxLines = 1)
                    BasicTextField(propia, { propia = it.take(40) }, singleLine = true, textStyle = cuerpo(15, A.Texto), cursorBrush = SolidColor(A.Texto),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { if (propia.isNotBlank()) { Mezclas.gustarOnda(propia, true); propia = "" } }),
                        modifier = Modifier.fillMaxWidth())
                }
                BotonIcono(Ic.Anadir, "Añadir", tam = 38.dp, iconoTam = 17.dp) { if (propia.isNotBlank()) { Mezclas.gustarOnda(propia, true); propia = "" } }
            }
        }
        item {
            Text("Renovar las mezclas", style = cuerpo(15, A.Texto, FontWeight.SemiBold), modifier = Modifier.padding(top = 26.dp, bottom = 10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for ((d, n) in listOf(1 to "Cada día", 3 to "Cada 3 días", 7 to "Cada semana")) Pastilla(n, cada == d) { cada = d; Op.mezclasCada.poner(d.toFloat()) }
            }
            Text("Las que guardas se quedan siempre en tu biblioteca. Lo que ya te propuse no vuelve enseguida (salvo lo que te gustó).",
                style = cuerpo(13, A.Tenue), modifier = Modifier.padding(top = 12.dp))
            val ctx = LocalContexto.current
            Box(Modifier.padding(top = 18.dp)) { BotonPastilla("Renovar ahora", Ic.Reintentar) { Mezclas.pedir(ctx, forzar = true); nav.pila.removeAt(nav.pila.lastIndex) } }
        }
    }
}
