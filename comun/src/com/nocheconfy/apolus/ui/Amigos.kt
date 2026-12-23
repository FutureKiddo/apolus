// Amigos en la interfaz (0.20): viven dentro de «Tú» (solicitudes, tus amigos en burbujas, lo que suena, «Añadir» con
// tu código y el suyo), «Tu perfil» (tu foto, tu nombre, tu color, tu código y tus aparatos) y la fila «Tus amigos» de
// Inicio. La página de cada amigo (y la tuya, tal como la ven) está en Perfil.kt.
package com.nocheconfy.apolus.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.produceState
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.nocheconfy.apolus.amigos.Amigo
import com.nocheconfy.apolus.amigos.Amigos
import com.nocheconfy.apolus.amigos.FalloNube
import com.nocheconfy.apolus.amigos.Fotos
import com.nocheconfy.apolus.amigos.Pista
import com.nocheconfy.apolus.amigos.Solicitud
import com.nocheconfy.apolus.datos.Biblioteca
import com.nocheconfy.apolus.musica.EstadoMusica
import com.nocheconfy.apolus.musica.Mando
import com.nocheconfy.apolus.plataforma.Dispositivo
import com.nocheconfy.apolus.plataforma.este
import com.nocheconfy.apolus.plataforma.Imagenes
import com.nocheconfy.apolus.plataforma.rememberElegirFoto
import com.nocheconfy.apolus.plataforma.LocalContexto
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** Para las capturas: una foto para encuadrar nada más abrir Amigos. */
object FotoAlAbrir {
    var img by mutableStateOf<ImageBitmap?>(null)
}

/** Desde un aviso de Amigos (te piden amistad, te han aceptado): abrir la página. */
object AmigosEntrante {
    var abrir by mutableStateOf(false)
}

// ---------------------------------------------------------------- piezas

/** El color de alguien (su tono, del 0 al 359), apagado para que el blanco de las iniciales se lea bien. */
fun colorAmigo(tono: Int): Color = Color.hsl(((tono % 360) + 360) % 360f, 0.42f, 0.40f)

private fun iniciales(nombre: String): String =
    nombre.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }.take(2).joinToString("") { it.take(1).uppercase() }.ifEmpty { "?" }

/**
 * Un círculo con la foto de alguien o, si no tiene (o aún no ha llegado), sus iniciales en su color. [id] y [foto]: de
 * quién es y qué versión de su foto tiene (null: ninguna).
 */
@Composable
fun AvatarAmigo(nombre: String, color: Int, tam: Dp, modifier: Modifier = Modifier, id: String? = null, foto: Long? = null) {
    val img = fotoDe(id, foto)
    Box(modifier.size(tam).clip(CircleShape).background(colorAmigo(color)), contentAlignment = Alignment.Center) {
        if (img != null) Image(img, nombre, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, filterQuality = FilterQuality.High)
        else Text(iniciales(nombre), style = titulo((tam.value * 0.36f).toInt().coerceAtLeast(11), Color.White))
    }
}

/** La foto [v] de [id] (de memoria, de lo guardado o del servidor); mientras llega, la que hubiera. */
@Composable
private fun fotoDe(id: String?, v: Long?): ImageBitmap? {
    val img by produceState(if (id != null && v != null) Fotos.enMemoria(id, v) else null, id, v) {
        value = if (id != null && v != null) Fotos.enMemoria(id, v) ?: Fotos.cargar(id, v) else null
    }
    return if (id == null || v == null) null else img
}

/** «ahora mismo», «hace 5 min», «hace 2 h», «ayer», «hace 3 días»… */
fun haceCuanto(cuando: Long, ahora: Long): String {
    val min = (ahora - cuando) / 60_000
    return when {
        cuando <= 0 -> ""
        min < 1 -> "ahora mismo"
        min < 60 -> "hace $min min"
        min < 24 * 60 -> "hace ${min / 60} h"
        min < 48 * 60 -> "ayer"
        min < 30L * 24 * 60 -> "hace ${min / (24 * 60)} días"
        else -> "hace mucho"
    }
}

/** La portada de la canción de un amigo: la tuya si la tienes; si no, la de internet. */
@Composable
fun PortadaPista(p: Pista, modifier: Modifier = Modifier, lado: Int = 256, forma: Shape = esquinas(14)) {
    val local = remember(p.titulo, p.artista) { Amigos.local(p) }
    if (local != null) Portada(local, modifier, lado = lado, forma = forma)
    else PortadaUrl(p.portada ?: p.video?.let { "https://i.ytimg.com/vi/$it/hqdefault.jpg" }, modifier, lado = lado, forma = forma,
        semilla = (p.titulo + p.artista).hashCode().toLong())
}

/** Escucha lo que ha puesto un amigo (desde [i], con lo que viene detrás si se puede poner sin buscar). */
internal fun escuchar(alcance: CoroutineScope, pistas: List<Pista>, i: Int, nombre: String) {
    alcance.launch {
        val primera = Amigos.cancionDe(pistas[i])
        if (primera == null) {
            Avisos.decir(if (com.nocheconfy.apolus.red.Red.disponible) "No se ha encontrado «${pistas[i].titulo}»" else "No tienes «${pistas[i].titulo}» en tu ${Dispositivo.nombre}")
            return@launch
        }
        val resto = pistas.drop(i + 1).mapNotNull { p -> Amigos.local(p) ?: p.video?.let { Amigos.cancionDe(p) } }
        Mando.tocar(listOf(primera) + resto, 0, nombre = nombre)
    }
}

/** Mientras se ve algo de amigos: se vuelve a preguntar cada 30 segundos. */
@Composable
internal fun SeguirAmigos() {
    val perfil by Amigos.perfil.collectAsState()
    LaunchedEffect(perfil?.id) {
        if (perfil == null) return@LaunchedEffect
        while (true) {
            runCatching { Amigos.refrescar() }
            delay(30_000)
        }
    }
}

/** Un campo de texto de cristal (como el buscador), con su botón a la derecha. */
@Composable
private fun Campo(
    texto: String, alCambiar: (String) -> Unit, pista: String, boton: String, modifier: Modifier = Modifier,
    codigo: Boolean = false, alPulsar: () -> Unit,
) {
    val teclado = LocalSoftwareKeyboardController.current
    Row(
        modifier.fillMaxWidth().height(54.dp).vidrio(RoundedCornerShape(27.dp), A.VidrioFuerte).padding(start = 20.dp, end = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.weight(1f)) {
            if (texto.isEmpty()) Text(pista, style = cuerpo(15, A.Tenue), maxLines = 1, overflow = TextOverflow.Ellipsis)
            BasicTextField(
                texto, { alCambiar(if (codigo) it.uppercase().filter { ch -> ch.isLetterOrDigit() }.take(8) else it.take(40)) },
                Modifier.fillMaxWidth(), singleLine = true,
                textStyle = if (codigo) titulo(18).copy(letterSpacing = 3.sp) else cuerpo(16, A.Texto), cursorBrush = SolidColor(A.Texto),
                keyboardOptions = KeyboardOptions(
                    capitalization = if (codigo) KeyboardCapitalization.Characters else KeyboardCapitalization.Words, imeAction = ImeAction.Done,
                ),
                keyboardActions = KeyboardActions(onDone = { teclado?.hide(); if (texto.isNotBlank()) alPulsar() }),
            )
        }
        Box(
            Modifier.height(42.dp).clip(CircleShape).background(if (texto.isNotBlank()) Color.White else A.Vidrio)
                .clickable(enabled = texto.isNotBlank()) { teclado?.hide(); alPulsar() }.padding(horizontal = 18.dp),
            contentAlignment = Alignment.Center,
        ) { Text(boton, style = cuerpo(15, if (texto.isNotBlank()) Color.Black else A.Tenue, FontWeight.SemiBold)) }
    }
}

/** Una cosa que hacer con su icono (como las filas de «Tú»). */
@Composable
internal fun FilaAccion(icono: androidx.compose.ui.graphics.vector.ImageVector, color: Color, nombre: String, detalle: String, alTocar: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).clickable(onClick = alTocar).padding(horizontal = 12.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(38.dp).clip(RoundedCornerShape(12.dp)).background(color.copy(alpha = 0.18f)), contentAlignment = Alignment.Center) {
            Icon(icono, null, Modifier.size(20.dp), tint = color)
        }
        Column(Modifier.weight(1f).padding(start = 14.dp)) {
            Text(nombre, style = cuerpo(16, if (color == A.Rosa) A.Rosa else A.Texto, FontWeight.SemiBold))
            if (detalle.isNotEmpty()) Text(detalle, style = cuerpo(13, A.Suave), maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

// ---------------------------------------------------------------- tus amigos, dentro de «Tú»

/** Para las capturas: abrir «Añadir amigos» nada más entrar en «Tú». */
object AnadirAlAbrir {
    var si by mutableStateOf(false)
}

/** Para las capturas: abrir «Unir a otro perfil tuyo» nada más entrar en «Tu perfil». */
object UnirAlAbrir {
    var si by mutableStateOf(false)
}

/** Mientras se ven tus amigos (se pinta «Tú»): no hace falta avisar de solicitudes, ya las ves. */
@Composable
private fun MirandoAmigos() {
    LaunchedEffect(Unit) {
        while (true) {
            withFrameNanos { }
            Amigos.miradoEn = System.currentTimeMillis()
            delay(4_000)
        }
    }
    DisposableEffect(Unit) { onDispose { Amigos.miradoEn = 0 } }
}

/**
 * Tus amigos en «Tú» (0.20: ya no tienen página aparte). Arriba, quien te quiere añadir; luego «Amigos» con «Añadir»
 * (tu código y el suyo, en una ventana), tus amigos en burbujas (con un aro verde si están escuchando algo), lo que
 * suena ahora, las solicitudes que esperan respuesta y cómo ven tu perfil. Sin perfil: crearlo aquí mismo.
 */
@Composable
fun AmigosEnTu(nav: Navegacion) {
    if (!Amigos.disponible) return
    val perfil by Amigos.perfil.collectAsState()
    val sabido by Amigos.sabido.collectAsState()
    val fallo by Amigos.fallo.collectAsState()
    val lista by Amigos.lista.collectAsState()
    val alcance = rememberCoroutineScope()
    var anadir by remember { mutableStateOf(AnadirAlAbrir.si) }
    LaunchedEffect(Unit) { AnadirAlAbrir.si = false }
    SeguirAmigos()
    // al abrir: quién es este aparato (si aún no se sabe) y lo tuyo al día
    LaunchedEffect(Unit) {
        if (!sabido) runCatching { Amigos.entrar() }
        Amigos.resumenSiToca()
    }
    val p = perfil
    Column(Modifier.fillMaxWidth().padding(top = 22.dp)) {
        when {
            p == null && !sabido -> Row(
                Modifier.padding(horizontal = 16.dp).fillMaxWidth().vidrio(RoundedCornerShape(24.dp)).padding(18.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(fallo ?: "Conectando con tus amigos…", style = cuerpo(15, A.Suave), modifier = Modifier.weight(1f))
                if (fallo != null) BotonIcono(Ic.Reintentar, "Reintentar", tam = 40.dp, iconoTam = 17.dp) {
                    alcance.launch { runCatching { Amigos.entrar() } }
                }
            }
            p == null -> TarjetaBienvenida(alcance)
            else -> {
                MirandoAmigos()
                ConPerfilEnTu(nav, p, lista, alcance) { anadir = true }
            }
        }
    }
    if (anadir && p != null) Dialog(onDismissRequest = { anadir = false }) { ContenidoAnadir(p) { anadir = false } }
}

@Composable
private fun ConPerfilEnTu(
    nav: Navegacion, p: com.nocheconfy.apolus.amigos.Perfil, lista: com.nocheconfy.apolus.amigos.ListaAmigos, alcance: CoroutineScope,
    alAnadir: () -> Unit,
) {
    val ahora = lista.ahora()
    val vivos = lista.amigos.filter { it.compartir && it.sonando?.vivo(ahora) == true }
    // quien te quiere añadir, lo primero
    if (lista.pedidas.isNotEmpty()) Column(
        Modifier.padding(start = 16.dp, end = 16.dp, bottom = 22.dp).fillMaxWidth().entrada().vidrio(RoundedCornerShape(24.dp))
            .padding(start = 14.dp, end = 10.dp, top = 14.dp, bottom = 4.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(8.dp).clip(CircleShape).background(A.Rosa))
            Text(
                if (lista.pedidas.size == 1) "Te quiere añadir" else "Te quieren añadir · ${lista.pedidas.size}",
                style = cuerpo(14, A.Texto, FontWeight.SemiBold), modifier = Modifier.padding(start = 8.dp),
            )
        }
        for (s in lista.pedidas) androidx.compose.runtime.key("p-${s.id}") { FilaSolicitud(s, ahora, alcance) }
    }
    // «Amigos» y «Añadir»
    Row(Modifier.fillMaxWidth().padding(start = 18.dp, end = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text("Amigos", style = titulo(22))
            Text(
                when {
                    lista.amigos.isEmpty() -> "Tu código: ${p.codigo.chunked(3).joinToString(" ")}"
                    vivos.isNotEmpty() -> "${cuantosAmigos(lista.amigos.size)} · ${vivos.size} escuchando ahora"
                    else -> cuantosAmigos(lista.amigos.size)
                },
                style = cuerpo(13, A.Suave), maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        Row(
            Modifier.height(38.dp).pulsable(hundir = 0.94f, crecer = 1.03f, alTocar = alAnadir).clip(CircleShape).background(A.VidrioFuerte)
                .padding(start = 12.dp, end = 16.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(Ic.Anadir, null, Modifier.size(16.dp), tint = A.Texto)
            Text("Añadir", style = cuerpo(14, A.Texto, FontWeight.SemiBold))
        }
    }
    if (lista.amigos.isEmpty()) TarjetaSinAmigos(p, alAnadir)
    else {
        // primero quien escucha algo ahora; luego, quien ha escuchado algo hace menos
        val orden = lista.amigos.sortedWith(
            compareByDescending<Amigo> { it.compartir && it.sonando?.vivo(ahora) == true }.thenByDescending { it.sonando?.en ?: it.visto }
        )
        LazyRow(
            Modifier.padding(top = 14.dp), contentPadding = PaddingValues(horizontal = 14.dp), horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(orden, key = { it.id }) { a -> BurbujaAmigo(a, ahora) { nav.abrir(Pagina.Amigo(a.id)) } }
            item(key = "+anadir") { BurbujaAnadir(alAnadir) }
        }
    }
    // lo que suena ahora, en grande, para ponerlo tú también
    if (vivos.isNotEmpty()) Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp)) {
        for (a in vivos.take(3)) androidx.compose.runtime.key("v-${a.id}") { TarjetaEscuchando(a, nav, alcance) }
    }
    // las tuyas que aún no han contestado
    if (lista.enviadas.isNotEmpty()) Column(Modifier.padding(start = 16.dp, end = 16.dp, top = if (vivos.isEmpty()) 14.dp else 4.dp)) {
        Text("Esperando respuesta", style = cuerpo(13, A.Tenue, FontWeight.SemiBold), modifier = Modifier.padding(start = 4.dp, bottom = 2.dp))
        for (s in lista.enviadas) androidx.compose.runtime.key("e-${s.id}") {
            Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                AvatarAmigo(s.nombre, s.color, 38.dp, id = s.id, foto = s.foto)
                Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                    Text(s.nombre, style = cuerpo(15, A.Texto, FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("Solicitud enviada ${haceCuanto(s.creada, ahora)}", style = cuerpo(12, A.Tenue), maxLines = 1)
                }
                Text(
                    "Retirar", style = cuerpo(14, A.Suave, FontWeight.SemiBold),
                    modifier = Modifier.clip(CircleShape).clickable { alcance.launch { runCatching { Amigos.quitar(s.id) } } }
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                )
            }
        }
    }
    // cómo te ven ellos: tu perfil tal como les llega
    Row(
        Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp).fillMaxWidth().pulsable(hundir = 0.98f) { nav.abrir(Pagina.Amigo(p.id)) }
            .vidrio(RoundedCornerShape(22.dp)).padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(38.dp).clip(RoundedCornerShape(12.dp)).background(A.Celeste.copy(alpha = 0.18f)), contentAlignment = Alignment.Center) {
            Icon(Ic.Ojo, null, Modifier.size(20.dp), tint = A.Celeste)
        }
        Column(Modifier.weight(1f).padding(start = 14.dp)) {
            Text("Así te ven tus amigos", style = cuerpo(16, A.Texto, FontWeight.SemiBold), maxLines = 1)
            Text(
                if (p.compartir) "Tu perfil tal como les llega: tus listas, lo que más escuchas…" else "No compartes lo que escuchas: solo ven tu nombre y tu foto",
                style = cuerpo(13, A.Suave), maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
        }
        Icon(Ic.Derecha, null, Modifier.size(18.dp), tint = A.Tenue)
    }
}

private fun cuantosAmigos(n: Int) = if (n == 1) "1 amigo" else "$n amigos"

/** Lo corto que sale bajo cada burbuja: si escucha algo ahora o desde cuándo no. */
private fun estadoCorto(a: Amigo, ahora: Long): String {
    val s = a.sonando
    return when {
        !a.compartir -> "No comparte"
        s == null -> haceCuanto(a.visto, ahora)
        s.vivo(ahora) -> "Escuchando"
        s.pausa && ahora - s.en < 30 * 60_000 -> "En pausa"
        else -> haceCuanto(s.en, ahora)
    }
}

/** Un amigo en burbuja: su foto (con un aro verde y unas barritas si está escuchando algo), su nombre y cómo está. */
@Composable
private fun BurbujaAmigo(a: Amigo, ahora: Long, alTocar: () -> Unit) {
    val vivo = a.compartir && a.sonando?.vivo(ahora) == true
    Column(
        Modifier.width(76.dp).entrada().pulsable(hundir = 0.94f, crecer = 1.04f, alTocar = alTocar),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(74.dp), contentAlignment = Alignment.Center) {
            if (vivo) Box(Modifier.matchParentSize().border(2.5.dp, A.VerdeVivo, CircleShape))
            AvatarAmigo(a.nombre, a.color, 62.dp, id = a.id, foto = a.foto)
            if (vivo) Box(
                Modifier.align(Alignment.BottomEnd).size(24.dp).clip(CircleShape).background(Color(0xFF0B0B0D)),
                contentAlignment = Alignment.Center,
            ) { Ecualizador(Modifier.size(11.dp), A.VerdeVivo) }
        }
        Text(
            a.nombre.trim().substringBefore(' '), style = cuerpo(13, A.Texto, FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 6.dp),
        )
        Text(estadoCorto(a, ahora), style = cuerpo(11, if (vivo) A.VerdeVivo else A.Tenue), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** La última burbuja: añadir a alguien. */
@Composable
private fun BurbujaAnadir(alTocar: () -> Unit) {
    Column(
        Modifier.width(76.dp).pulsable(hundir = 0.94f, crecer = 1.04f, alTocar = alTocar),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(74.dp), contentAlignment = Alignment.Center) {
            Box(
                Modifier.size(62.dp).clip(CircleShape).background(A.Vidrio).border(1.5.dp, Color.White.copy(alpha = 0.18f), CircleShape),
                contentAlignment = Alignment.Center,
            ) { Icon(Ic.Anadir, "Añadir", Modifier.size(24.dp), tint = A.Texto) }
        }
        Text("Añadir", style = cuerpo(13, A.Texto, FontWeight.SemiBold), modifier = Modifier.padding(top = 6.dp))
        Text("con su código", style = cuerpo(11, A.Tenue), maxLines = 1)
    }
}

/** Aún sin amigos: tu código en grande, para pasarlo, y cómo añadir el suyo. */
@Composable
private fun TarjetaSinAmigos(p: com.nocheconfy.apolus.amigos.Perfil, alAnadir: () -> Unit) {
    val ctx = LocalContexto.current
    val portapapeles = LocalClipboardManager.current
    Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp).fillMaxWidth().entrada().vidrio(RoundedCornerShape(26.dp)).padding(20.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy((-12).dp)) {
            for ((n, c) in listOf("A" to 18, "M" to 210, "L" to 300)) AvatarAmigo(n, c, 44.dp, Modifier.border(3.dp, Color(0xFF1A1A1D), CircleShape))
        }
        Text("Aún no tienes amigos aquí", style = titulo(21), modifier = Modifier.padding(top = 14.dp))
        Text(
            "Pásales tu código o pon el suyo. En cuanto acepten, verás lo que escuchan y sus listas.",
            style = cuerpo(14, A.Suave), modifier = Modifier.padding(top = 4.dp),
        )
        Text("TU CÓDIGO", style = cuerpo(11, A.Suave, FontWeight.Bold), letterSpacing = 2.sp, modifier = Modifier.padding(top = 16.dp))
        Text(p.codigo.chunked(3).joinToString(" "), style = titulo(34).copy(letterSpacing = 5.sp))
        Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            BotonPastilla("Compartir", Ic.Exportar) {
                if (!com.nocheconfy.apolus.plataforma.compartirTexto(ctx, textoCodigo(p))) {
                    portapapeles.setText(AnnotatedString(p.codigo))
                    Avisos.decir("Código copiado")
                }
            }
            BotonPastilla("Poner el suyo", blanco = false, alTocar = alAnadir)
        }
    }
}

private fun textoCodigo(p: com.nocheconfy.apolus.amigos.Perfil) = "Añádeme en Apolus: mi código de amigo es ${p.codigo}"

/** Lo de dentro de «Añadir amigos»: tu código (para pasarlo) y el suyo. Aparte, para verlo en las capturas. */
@Composable
internal fun ContenidoAnadir(p: com.nocheconfy.apolus.amigos.Perfil, alCerrar: () -> Unit) {
    val ctx = LocalContexto.current
    val portapapeles = LocalClipboardManager.current
    val alcance = rememberCoroutineScope()
    var codigo by remember { mutableStateOf("") }
    var ocupado by remember { mutableStateOf(false) }
    Column(Modifier.widthIn(max = 440.dp).fillMaxWidth().clip(RoundedCornerShape(30.dp)).background(Color(0xFF1E1E21)).padding(22.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Añadir amigos", style = titulo(24), modifier = Modifier.weight(1f))
            BotonIcono(Ic.Cerrar, "Cerrar", tam = 38.dp, iconoTam = 15.dp, alTocar = alCerrar)
        }
        Text("Os añadís con vuestros códigos. Cuando acepte, veréis lo que escucha el otro.", style = cuerpo(14, A.Suave),
            modifier = Modifier.padding(top = 4.dp))
        Column(Modifier.padding(top = 18.dp).fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Color.White.copy(alpha = 0.06f)).padding(18.dp)) {
            Text("TU CÓDIGO", style = cuerpo(11, A.Suave, FontWeight.Bold), letterSpacing = 2.sp)
            Text(p.codigo.chunked(3).joinToString(" "), style = titulo(40).copy(letterSpacing = 6.sp), modifier = Modifier.padding(top = 2.dp))
            Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                BotonPastilla("Compartir", Ic.Exportar) {
                    if (!com.nocheconfy.apolus.plataforma.compartirTexto(ctx, textoCodigo(p))) {
                        portapapeles.setText(AnnotatedString(p.codigo))
                        Avisos.decir("Código copiado")
                    }
                }
                BotonPastilla("Copiar", blanco = false) {
                    portapapeles.setText(AnnotatedString(p.codigo))
                    Avisos.decir("Código copiado")
                }
            }
        }
        Text("El suyo", style = cuerpo(15, A.Texto, FontWeight.SemiBold), modifier = Modifier.padding(start = 4.dp, top = 20.dp, bottom = 10.dp))
        Campo(codigo, { codigo = it.take(6) }, "Código de tu amigo", if (ocupado) "…" else "Añadir", codigo = true) {
            if (ocupado) return@Campo
            ocupado = true
            alcance.launch {
                try {
                    Avisos.decir(Amigos.pedir(codigo))
                    codigo = ""
                    alCerrar()
                } catch (e: FalloNube) {
                    Avisos.decir(e.message ?: "No se ha podido")
                } finally {
                    ocupado = false
                }
            }
        }
    }
}

/** Cambiar la contraseña de tu cuenta: la de ahora y la nueva (dos veces). */
@Composable
private fun ContenidoCambiarClave(alCerrar: () -> Unit) {
    val alcance = rememberCoroutineScope()
    var actual by remember { mutableStateOf("") }
    var nueva by remember { mutableStateOf("") }
    var otra by remember { mutableStateOf("") }
    var fallo by remember { mutableStateOf<String?>(null) }
    var ocupado by remember { mutableStateOf(false) }
    val puede = !ocupado && actual.isNotEmpty() && nueva.length >= 8 && nueva == otra
    Column(Modifier.widthIn(max = 440.dp).fillMaxWidth().clip(RoundedCornerShape(30.dp)).background(Color(0xFF1E1E21)).padding(22.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Cambiar la contraseña", style = titulo(22), modifier = Modifier.weight(1f))
            BotonIcono(Ic.Cerrar, "Cerrar", tam = 38.dp, iconoTam = 15.dp, alTocar = alCerrar)
        }
        Spacer(Modifier.height(16.dp))
        CampoCuenta(actual, { actual = it.take(72) }, "La de ahora", null, secreta = true)
        Spacer(Modifier.height(12.dp))
        CampoCuenta(nueva, { nueva = it.take(72) }, "La nueva", if (nueva.isNotEmpty() && nueva.length < 8) "Te faltan ${8 - nueva.length}" else "8 caracteres o más",
            secreta = true, nota = if (nueva.isNotEmpty() && nueva.length < 8) A.Rosa else A.Tenue)
        Spacer(Modifier.height(12.dp))
        CampoCuenta(otra, { otra = it.take(72) }, "Repite la nueva", if (otra.isNotEmpty() && otra != nueva) "No es la misma" else null, secreta = true, nota = A.Rosa)
        fallo?.let { Text(it, style = cuerpo(14, A.Rosa, FontWeight.SemiBold), modifier = Modifier.padding(top = 12.dp)) }
        BotonPastilla(if (ocupado) "Cambiando…" else "Cambiarla", modifier = Modifier.padding(top = 20.dp).fillMaxWidth()
            .graphicsLayer { alpha = if (puede || ocupado) 1f else 0.4f }) {
            if (!puede) return@BotonPastilla
            ocupado = true
            fallo = null
            alcance.launch {
                try {
                    Amigos.cambiarClave(actual, nueva)
                    Avisos.decir("Contraseña cambiada")
                    alCerrar()
                } catch (e: FalloNube) {
                    fallo = e.message
                } finally {
                    ocupado = false
                }
            }
        }
    }
}

/** Sin perfil (en «Tú»): elige tu nombre, o usa el de otro aparato tuyo. */
@Composable
private fun TarjetaBienvenida(alcance: CoroutineScope) {
    var nombre by remember { mutableStateOf("") }
    var ocupado by remember { mutableStateOf(false) }
    var otro by remember { mutableStateOf(false) }
    Column(Modifier.padding(horizontal = 16.dp).fillMaxWidth().entrada().vidrio(RoundedCornerShape(28.dp)).padding(22.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy((-12).dp)) {
            for ((n, c) in listOf("A" to 18, "M" to 210, "L" to 300)) AvatarAmigo(n, c, 48.dp, Modifier.border(3.dp, Color(0xFF1A1A1D), CircleShape))
        }
        Text("Lo que escuchan tus amigos", style = titulo(26), modifier = Modifier.padding(top = 16.dp))
        Text(
            "Elige el nombre que verán. Os añadís con vuestro código y ves lo que escuchan; ellos ven lo tuyo solo si quieres.",
            style = cuerpo(15, A.Suave), modifier = Modifier.padding(top = 6.dp, bottom = 16.dp),
        )
        Campo(nombre, { nombre = it }, "Tu nombre", if (ocupado) "…" else "Crear") {
            if (ocupado) return@Campo
            ocupado = true
            alcance.launch {
                try {
                    Amigos.crear(nombre)
                } catch (e: FalloNube) {
                    Avisos.decir(e.message ?: "No se ha podido")
                } finally {
                    ocupado = false
                }
            }
        }
        // si ya lo usas en otro aparato, el mismo perfil (y no uno nuevo para cada aparato)
        Text("¿Ya usas Apolus en tu móvil, tu tablet o tu PC?", style = cuerpo(14, A.Suave),
            modifier = Modifier.padding(start = 4.dp, top = 18.dp, bottom = 10.dp))
        BotonPastilla("Entrar con mi cuenta", Ic.Persona, modifier = Modifier.fillMaxWidth()) {
            Bienvenida.soloCuenta = true
            Bienvenida.paso = Bienvenida.Paso.Entrar
        }
        Spacer(Modifier.height(10.dp))
        BotonPastilla("Con un código de otro aparato", Ic.Aparatos, blanco = false, modifier = Modifier.fillMaxWidth()) { otro = true }
    }
    if (otro) Dialog(onDismissRequest = { otro = false }) { ContenidoUnirPerfil { otro = false } }
}

// ---------------------------------------------------------------- el mismo perfil en todos tus aparatos

/**
 * Lo de dentro de «Unir a otro perfil tuyo» (o, sin perfil, «Ya tengo perfil en otro aparato»): el código de 8 letras
 * que da tu otro aparato y, antes de unir, de quién es y qué pasará con el perfil de aquí. Aparte, para las capturas
 * ([prueba]: ya en el segundo paso, con ese perfil).
 */
@Composable
internal fun ContenidoUnirPerfil(prueba: com.nocheconfy.apolus.amigos.PerfilCodigo? = null, alCerrar: () -> Unit) {
    val perfil by Amigos.perfil.collectAsState()
    val alcance = rememberCoroutineScope()
    var codigo by remember { mutableStateOf(if (prueba != null) "K7QM2XPA" else "") }
    var visto by remember { mutableStateOf(prueba) }
    var ocupado by remember { mutableStateOf(false) }
    val p = perfil
    Column(Modifier.widthIn(max = 440.dp).fillMaxWidth().clip(RoundedCornerShape(30.dp)).background(Color(0xFF1E1E21)).padding(22.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(if (p != null) "Unir a otro perfil tuyo" else "Tu perfil de otro aparato", style = titulo(22), modifier = Modifier.weight(1f))
            BotonIcono(Ic.Cerrar, "Cerrar", tam = 38.dp, iconoTam = 15.dp, alTocar = alCerrar)
        }
        val v = visto
        if (v == null) {
            Text(
                (if (p != null) "¿Tienes otro perfil en tu móvil, tu tablet o tu PC? Júntalos en uno. " else "") +
                    "En ese aparato, Tú › Editar perfil › «Usar en otro aparato» te da un código de 8 letras.",
                style = cuerpo(15, A.Suave), modifier = Modifier.padding(top = 6.dp, bottom = 18.dp),
            )
            Campo(codigo, { codigo = it }, "Código de 8 letras", if (ocupado) "…" else "Seguir", codigo = true) {
                if (ocupado) return@Campo
                if (codigo.length < 8) {
                    Avisos.decir("El código tiene 8 letras")
                    return@Campo
                }
                ocupado = true
                alcance.launch {
                    try {
                        visto = Amigos.verCodigo(codigo)
                    } catch (e: FalloNube) {
                        Avisos.decir(e.message ?: "No se ha podido")
                    } finally {
                        ocupado = false
                    }
                }
            }
            return@Column
        }
        // de quién es el código
        Row(Modifier.padding(top = 18.dp).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            AvatarAmigo(v.nombre, v.color, 64.dp, id = v.id, foto = v.foto)
            Column(Modifier.weight(1f).padding(start = 14.dp)) {
                Text(v.nombre, style = titulo(22), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(if (v.aparatos == 1) "Tu perfil en 1 aparato" else "Tu perfil en ${v.aparatos} aparatos", style = cuerpo(13, A.Tenue))
            }
        }
        val este = Dispositivo.este.replaceFirstChar { it.uppercase() }
        Text(
            when {
                v.mismo -> "$este ya usa este perfil."
                p == null -> "$este usará este perfil: tu nombre, tu foto y tus amigos."
                p.aparatos > 1 -> "$este deja «${p.nombre}», que sigue en " +
                    (if (p.aparatos == 2) "tu otro aparato" else "tus otros ${p.aparatos - 1} aparatos") + ", y pasa a usar «${v.nombre}»."
                else -> "«${p.nombre}» se junta con «${v.nombre}»: tus amigos y tus solicitudes de aquí pasan con él. Te quedas con el " +
                    "nombre, la foto y el código de amigo de «${v.nombre}»."
            },
            style = cuerpo(15, A.Suave), modifier = Modifier.padding(top = 16.dp),
        )
        if (!v.mismo && p != null && p.aparatos <= 1) {
            Text("No se puede deshacer.", style = cuerpo(13, A.Tenue), modifier = Modifier.padding(top = 6.dp))
        }
        Row(Modifier.padding(top = 20.dp).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (v.mismo) {
                BotonPastilla("Hecho", Ic.Hecho, modifier = Modifier.weight(1f), alTocar = alCerrar)
                return@Row
            }
            BotonPastilla("Atrás", blanco = false, modifier = Modifier.weight(1f)) { visto = null }
            BotonPastilla(if (ocupado) "Uniendo…" else "Unir", Ic.Cadena, modifier = Modifier.weight(1f)) {
                if (ocupado || prueba != null) return@BotonPastilla
                ocupado = true
                alcance.launch {
                    try {
                        Amigos.unirAparato(codigo)
                        Avisos.decir("Listo: ${Dispositivo.este} usa «${v.nombre}»")
                        alCerrar()
                    } catch (e: FalloNube) {
                        Avisos.decir(e.message ?: "No se ha podido")
                    } finally {
                        ocupado = false
                    }
                }
            }
        }
    }
}

/**
 * Lo de dentro de «Usar en otro aparato»: el código (8 letras, 10 minutos, una vez) y dónde ponerlo. Mientras está
 * abierto mira cada pocos segundos si otro aparato lo ha usado; entonces lo dice y deja pedir otro (para el siguiente).
 * Aparte, para las capturas ([unidosPrueba]: como si ya lo hubieran usado).
 */
@Composable
internal fun ContenidoCodigoAparato(codigo: String, caduca: Long, unidosPrueba: Int? = null, alOtro: () -> Unit, alCerrar: () -> Unit) {
    val perfil by Amigos.perfil.collectAsState()
    // cuántos aparatos tenía tu perfil al sacar este código
    val antes = remember(codigo) { perfil?.aparatos ?: 1 }
    val ahora = unidosPrueba ?: (perfil?.aparatos ?: 1)
    val usado = ahora > antes
    var queda by remember(codigo) { mutableStateOf(caduca - System.currentTimeMillis()) }
    LaunchedEffect(codigo) { while (queda > 0) { delay(1000); queda = caduca - System.currentTimeMillis() } }
    LaunchedEffect(codigo, usado) {
        if (usado || unidosPrueba != null) {
            // el que se ha unido puede traer amigos (si su perfil se ha juntado con este)
            if (usado && unidosPrueba == null) runCatching { Amigos.refrescar() }
            return@LaunchedEffect
        }
        while (caduca > System.currentTimeMillis()) {
            delay(3_000)
            runCatching { Amigos.entrar() }
        }
    }
    Column(Modifier.widthIn(max = 440.dp).fillMaxWidth().clip(RoundedCornerShape(30.dp)).background(Color(0xFF1E1E21)).padding(24.dp)) {
        Text("Usar en otro aparato", style = titulo(22))
        Text(
            "Pon este código en el otro aparato: Tú › Editar perfil › «Unir a otro perfil tuyo». Si aún no tiene perfil: Tú › " +
                "«Ya tengo perfil en otro aparato».",
            style = cuerpo(15, A.Suave), modifier = Modifier.padding(top = 8.dp),
        )
        Text(
            codigo.chunked(4).joinToString(" "), style = titulo(40).copy(letterSpacing = 5.sp, color = if (usado) A.Tenue else A.Texto),
            modifier = Modifier.padding(top = 18.dp),
        )
        if (usado) Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(22.dp).clip(CircleShape).background(A.Verde), contentAlignment = Alignment.Center) {
                Icon(Ic.Visto, null, Modifier.size(14.dp), tint = Color.Black)
            }
            Text("Hecho: tu perfil ya está en $ahora aparatos", style = cuerpo(14, A.Texto, FontWeight.SemiBold),
                modifier = Modifier.padding(start = 10.dp))
        } else Text(
            if (queda > 0) "Vale ${queda / 60_000}:${"%02d".format((queda / 1000) % 60)} más, una sola vez" else "Ha caducado: pide otro",
            style = cuerpo(13, A.Tenue), modifier = Modifier.padding(top = 6.dp),
        )
        Row(Modifier.padding(top = 20.dp).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            // sin icono: en un móvil estrecho no cabría en una línea
            if (usado || queda <= 0) BotonPastilla("Otro código", blanco = false, modifier = Modifier.weight(1f), alTocar = alOtro)
            BotonPastilla("Hecho", Ic.Hecho, modifier = Modifier.weight(1f), alTocar = alCerrar)
        }
    }
}

// ---------------------------------------------------------------- «Tu perfil» (editar)

/** Los tonos que se pueden elegir para tu perfil (tu banner, tu color en las listas de tus amigos). */
private val TONOS_PERFIL = listOf(0, 18, 34, 48, 95, 140, 168, 190, 210, 232, 255, 278, 300, 328)

/**
 * «Tu perfil»: lo que ven tus amigos (tu foto, tu nombre, tu color y si compartes lo que escuchas), tu código de amigo
 * y tus aparatos (usar el perfil en otro, quitar este, borrarlo).
 */
@Composable
fun EditarPerfilPantalla(nav: Navegacion) {
    val perfil by Amigos.perfil.collectAsState()
    val alcance = rememberCoroutineScope()
    val ctx = LocalContexto.current
    val portapapeles = LocalClipboardManager.current
    var codigoAparato by remember { mutableStateOf<Pair<String, Long>?>(null) }
    var unir by remember { mutableStateOf(UnirAlAbrir.si) }
    LaunchedEffect(Unit) { UnirAlAbrir.si = false }
    fun nuevoCodigo() {
        alcance.launch {
            runCatching { Amigos.codigoAparato() }.onSuccess { codigoAparato = it }.onFailure { Avisos.decir(it.message ?: "No se ha podido") }
        }
    }
    var renombrar by remember { mutableStateOf(false) }
    var borrar by remember { mutableStateOf(false) }
    var salir by remember { mutableStateOf(false) }
    var cambiarClave by remember { mutableStateOf(false) }
    val foto = rememberFotoPerfil()
    val banner = rememberBannerPerfil()
    PaginaAjuste(nav, "Tu perfil") {
        val p = perfil
        if (p == null) {
            item { Vacio("No tienes perfil en ${Dispositivo.este}") }
            return@PaginaAjuste
        }
        item {
            // la vista previa de arriba de tu perfil: toca el banner o tu foto para cambiarlos
            Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 6.dp)) {
                VistaPreviaPerfil(p.nombre, p.color, p.id, p.foto, p.banner, alBanner = { banner() }, alFoto = { foto() })
                Text(if (p.aparatos > 1) "En ${p.aparatos} aparatos tuyos" else "En ${Dispositivo.este}", style = cuerpo(13, A.Tenue),
                    modifier = Modifier.padding(start = 96.dp, top = 2.dp))
            }
        }
        seccion("Cómo te ven")
        item {
            Tarjeta {
                FilaIr(Ic.Pincel, A.Violeta, "Tu nombre", valor = p.nombre) { renombrar = true }
                FilaIr(Ic.Camara, A.Azul, if (p.foto != null) "Cambiar tu foto" else "Poner una foto", "La ven tus amigos y a quien le pidas amistad") { foto() }
                FilaIr(Ic.Fondo, A.Naranja, if (p.banner != null) "Cambiar tu banner" else "Poner un banner",
                    if (p.banner != null) "Otra foto, ajustarlo o quitarlo" else "Una foto ancha arriba de tu perfil") { banner() }
                Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 14.dp)) {
                    Text("Tu color", style = cuerpo(16, A.Texto, FontWeight.SemiBold))
                    Text(if (p.banner != null) "El de tus iniciales (y tu banner, si lo quitas)" else "El de tu banner y tus iniciales", style = cuerpo(13, A.Suave))
                    androidx.compose.foundation.layout.FlowRow(
                        Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        for (h in TONOS_PERFIL) {
                            val elegido = h == p.color
                            Box(
                                Modifier.size(36.dp).clip(CircleShape).border(if (elegido) 2.5.dp else 0.dp, Color.White, CircleShape)
                                    .padding(if (elegido) 5.dp else 0.dp).clip(CircleShape).background(colorVivo(h))
                                    .clickable {
                                        if (!elegido) alcance.launch {
                                            runCatching { Amigos.cambiarColor(h) }.onFailure { Avisos.decir(it.message ?: "No se ha podido") }
                                        }
                                    },
                            )
                        }
                    }
                }
            }
        }
        item {
            Tarjeta(Modifier.padding(top = 12.dp)) {
                FilaSi(Ic.Amigos, A.Rosa, "Compartir lo que escucho",
                    if (p.compartir) "Tus amigos ven lo que suena, tus listas y lo que más escuchas (tus horas y cuántas veces, no: son solo tuyas)"
                    else "Tus amigos solo ven tu nombre, tu foto y tu banner",
                    p.compartir) { si -> alcance.launch { runCatching { Amigos.cambiarCompartir(si) }.onFailure { Avisos.decir(it.message ?: "No se ha podido") } } }
                FilaIr(Ic.Ojo, A.Celeste, "Ver cómo te ven", "Tu perfil tal como les llega") { nav.abrir(Pagina.Amigo(p.id)) }
            }
        }
        seccion("Tu código de amigo", "Pásaselo a quien quieras añadir")
        item {
            Tarjeta {
                Column(Modifier.padding(horizontal = 18.dp, vertical = 12.dp)) {
                    Text(p.codigo.chunked(3).joinToString(" "), style = titulo(40).copy(letterSpacing = 6.sp))
                    Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        BotonPastilla("Compartir", Ic.Exportar) {
                            if (!com.nocheconfy.apolus.plataforma.compartirTexto(ctx, textoCodigo(p))) {
                                portapapeles.setText(AnnotatedString(p.codigo))
                                Avisos.decir("Código copiado")
                            }
                        }
                        BotonPastilla("Copiar", blanco = false) {
                            portapapeles.setText(AnnotatedString(p.codigo))
                            Avisos.decir("Código copiado")
                        }
                    }
                }
            }
        }
        seccion("Tu cuenta")
        item {
            Tarjeta {
                if (p.usuario != null) {
                    FilaIr(Ic.Persona, A.Violeta, "@${p.usuario}", "Con tu usuario y tu contraseña entras en cualquier aparato", flecha = false) {}
                    FilaIr(Ic.Escudo, A.Azul, "Cambiar la contraseña") { cambiarClave = true }
                    FilaIr(Ic.Cerrar, A.Naranja, "Cerrar sesión en ${Dispositivo.este}", "Tu perfil te espera: vuelve cuando quieras con tu cuenta") { salir = true }
                } else {
                    FilaIr(Ic.Persona, A.Violeta, "Crear una cuenta", "Usuario y contraseña: el mismo perfil en todos tus aparatos, sin códigos") {
                        Bienvenida.soloCuenta = true
                        Bienvenida.paso = Bienvenida.Paso.Crear
                    }
                }
            }
        }
        seccion("Tus aparatos")
        item {
            Tarjeta {
                FilaIr(Ic.Aparatos, A.Verde, "Usar en otro aparato", "Con un código de 8 letras, sin escribir tu contraseña") { nuevoCodigo() }
                FilaIr(Ic.Cadena, A.Azul, "Unir a otro perfil tuyo", "Si otro aparato tiene su propio perfil, júntalos en uno") { unir = true }
                if (p.aparatos > 1 && p.usuario == null) FilaIr(Ic.Cerrar, A.Naranja, "Quitar ${Dispositivo.este}", "Tu perfil sigue en tus otros aparatos") { salir = true }
                FilaIr(Ic.Papelera, A.Rosa, "Borrar tu perfil", if (p.usuario != null) "Y tu cuenta: desapareces de la lista de tus amigos" else "Desapareces de la lista de tus amigos",
                    peligro = true) { borrar = true }
            }
        }
    }
    codigoAparato?.let { (c, caduca) ->
        Dialog(onDismissRequest = { codigoAparato = null }) {
            ContenidoCodigoAparato(c, caduca, alOtro = { nuevoCodigo() }) { codigoAparato = null }
        }
    }
    if (unir) Dialog(onDismissRequest = { unir = false }) { ContenidoUnirPerfil { unir = false } }
    val p = perfil
    if (renombrar && p != null) {
        Dialog(onDismissRequest = { renombrar = false }) {
            var nombre by remember { mutableStateOf(p.nombre) }
            Column(Modifier.widthIn(max = 440.dp).fillMaxWidth().clip(RoundedCornerShape(30.dp)).background(Color(0xFF1E1E21)).padding(22.dp)) {
                Text("Tu nombre", style = titulo(22), modifier = Modifier.padding(bottom = 14.dp))
                Campo(nombre, { nombre = it }, "Tu nombre", "Guardar") {
                    alcance.launch {
                        runCatching { Amigos.cambiarNombre(nombre) }.onSuccess { renombrar = false }.onFailure { Avisos.decir(it.message ?: "No se ha podido") }
                    }
                }
            }
        }
    }
    if (cambiarClave) Dialog(onDismissRequest = { cambiarClave = false }) { ContenidoCambiarClave { cambiarClave = false } }
    if (salir) Confirmar(
        if (p?.usuario != null) "¿Cerrar sesión en ${Dispositivo.este}?" else "¿Quitar ${Dispositivo.este}?",
        if (p?.usuario != null) "Tu perfil, tus amigos y tu cuenta siguen ahí. Para volver, entra con @${p.usuario}."
        else "Tu perfil y tus amigos siguen en tus otros aparatos. Aquí ya no saldrán.",
        if (p?.usuario != null) "Cerrar sesión" else "Quitar",
        { salir = false },
    ) {
        salir = false
        alcance.launch {
            runCatching { Amigos.salir(false) }.onSuccess { nav.ir(Seccion.Tu) }.onFailure { Avisos.decir(it.message ?: "No se ha podido") }
        }
    }
    if (borrar) Confirmar(
        "¿Borrar tu perfil?", "Desapareces de la lista de todos tus amigos y se borra lo que compartías. No se puede deshacer.", "Borrar",
        { borrar = false },
    ) {
        borrar = false
        alcance.launch {
            runCatching { Amigos.salir(true) }.onSuccess { nav.ir(Seccion.Tu) }.onFailure { Avisos.decir(it.message ?: "No se ha podido") }
        }
    }
}

/**
 * Tu foto: sin foto, abre el selector; con foto, pregunta si cambiarla o quitarla. Luego se encuadra ([RecortarFoto])
 * y se sube. Devuelve cómo empezar.
 */
@Composable
internal fun rememberFotoPerfil(): () -> Unit {
    val perfil by Amigos.perfil.collectAsState()
    var elegida by remember { mutableStateOf<ImageBitmap?>(null) }
    var opciones by remember { mutableStateOf(false) }
    val alcance = rememberCoroutineScope()
    val elegir = rememberElegirFoto { elegida = it }
    LaunchedEffect(Unit) { FotoAlAbrir.img?.let { elegida = it; FotoAlAbrir.img = null } }
    elegida?.let { img -> RecortarFoto(img, alListo = { elegida = null }, alCancelar = { elegida = null }) }
    val p = perfil
    if (opciones && p != null) {
        Dialog(onDismissRequest = { opciones = false }) {
            Column(
                Modifier.widthIn(max = 440.dp).fillMaxWidth().clip(RoundedCornerShape(30.dp)).background(Color(0xFF1E1E21)).padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                AvatarAmigo(p.nombre, p.color, 140.dp, id = p.id, foto = p.foto)
                Text("Tu foto", style = titulo(22), modifier = Modifier.padding(top = 18.dp))
                Text("La ven tus amigos y a quien le pidas amistad.", style = cuerpo(14, A.Suave), modifier = Modifier.padding(top = 4.dp, bottom = 20.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    BotonPastilla("Cambiar", Ic.Camara) { opciones = false; elegir() }
                    BotonPastilla("Quitar", Ic.Papelera, blanco = false) {
                        opciones = false
                        alcance.launch {
                            runCatching { Amigos.ponerFoto(null) }
                                .onSuccess { Avisos.decir("Foto quitada") }
                                .onFailure { Avisos.decir(it.message ?: "No se ha podido") }
                        }
                    }
                }
            }
        }
    }
    return { if (perfil?.foto != null) opciones = true else elegir() }
}

/**
 * Encuadrar tu foto antes de subirla: arrastra para moverla; pellizca (o la barra) para acercarla. Se ve en círculo,
 * como la verán tus amigos; se sube el cuadrado de [Fotos.LADO] px.
 */
@Composable
private fun RecortarFoto(img: ImageBitmap, alListo: () -> Unit, alCancelar: () -> Unit) {
    var ocupado by remember { mutableStateOf(false) }
    Dialog(onDismissRequest = { if (!ocupado) alCancelar() }) {
        EncuadreFoto(img, alListo, alCancelar) { ocupado = it }
    }
}

/** Lo de dentro de [RecortarFoto] (aparte, para poder verlo en las capturas). [alOcupar]: mientras se sube. */
@Composable
internal fun EncuadreFoto(img: ImageBitmap, alListo: () -> Unit, alCancelar: () -> Unit, alOcupar: (Boolean) -> Unit = {}) {
    var zoom by remember(img) { mutableStateOf(1f) }
    var mov by remember(img) { mutableStateOf(Offset.Zero) }
    var lado by remember { mutableStateOf(0f) }
    var ocupado by remember { mutableStateOf(false) }
    val alcance = rememberCoroutineScope()
    val menor = minOf(img.width, img.height).coerceAtLeast(1)
    // que la foto siempre tape el cuadrado entero
    fun limitar(o: Offset, z: Float): Offset {
        val s = lado / menor * z
        val mx = ((img.width * s - lado) / 2f).coerceAtLeast(0f)
        val my = ((img.height * s - lado) / 2f).coerceAtLeast(0f)
        return Offset(o.x.coerceIn(-mx, mx), o.y.coerceIn(-my, my))
    }
    LaunchedEffect(ocupado) { alOcupar(ocupado) }
    run {
        Column(Modifier.widthIn(max = 440.dp).fillMaxWidth().clip(RoundedCornerShape(30.dp)).background(Color(0xFF1E1E21)).padding(22.dp)) {
            Text("Encuadra tu foto", style = titulo(22))
            Text("Arrástrala para moverla y acércala si quieres.", style = cuerpo(14, A.Suave), modifier = Modifier.padding(top = 4.dp, bottom = 16.dp))
            Canvas(
                Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(22.dp)).background(Color.Black)
                    .onSizeChanged { lado = it.width.toFloat() }
                    .pointerInput(img) {
                        detectTransformGestures { _, pan, z, _ ->
                            zoom = (zoom * z).coerceIn(1f, 5f)
                            mov = limitar(mov + pan, zoom)
                        }
                    }
            ) {
                val s = size.width / menor * zoom
                val w = img.width * s
                val h = img.height * s
                drawImage(
                    img, IntOffset.Zero, IntSize(img.width, img.height),
                    IntOffset((size.width / 2 - w / 2 + mov.x).roundToInt(), (size.height / 2 - h / 2 + mov.y).roundToInt()),
                    IntSize(w.roundToInt(), h.roundToInt()), filterQuality = FilterQuality.High,
                )
                val r = size.minDimension / 2f
                val circulo = Path().apply { addOval(androidx.compose.ui.geometry.Rect(center, r)) }
                clipPath(circulo, ClipOp.Difference) { drawRect(Color.Black.copy(alpha = 0.62f)) }
                drawCircle(Color.White.copy(alpha = 0.85f), r - 1.dp.toPx(), style = Stroke(1.5.dp.toPx()))
            }
            Row(Modifier.fillMaxWidth().padding(top = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Ic.Lupa, null, Modifier.size(18.dp), tint = A.Suave)
                Deslizador((zoom - 1f) / 4f, Modifier.weight(1f).padding(start = 12.dp)) { f ->
                    zoom = 1f + 4f * f
                    mov = limitar(mov, zoom)
                }
            }
            Row(Modifier.fillMaxWidth().padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End)) {
                BotonPastilla("Cancelar", blanco = false) { if (!ocupado) alCancelar() }
                BotonPastilla(if (ocupado) "Guardando…" else "Usar esta foto", Ic.Hecho) {
                    if (ocupado || lado <= 0f) return@BotonPastilla
                    ocupado = true
                    // el cuadrado que se ve, en píxeles de la foto
                    val s = lado / menor * zoom
                    val fuente = (lado / s).coerceAtMost(menor.toFloat())
                    val x = (img.width / 2f - (lado / 2f + mov.x) / s).coerceIn(0f, img.width - fuente)
                    val y = (img.height / 2f - (lado / 2f + mov.y) / s).coerceIn(0f, img.height - fuente)
                    alcance.launch {
                        try {
                            val jpeg = withContext(Dispatchers.Default) { Imagenes.jpegCuadrado(img, x, y, fuente, Fotos.LADO) }
                            Amigos.ponerFoto(jpeg)
                            Avisos.decir("Foto cambiada")
                            alListo()
                        } catch (e: Exception) {
                            Avisos.decir((e as? FalloNube)?.message ?: "No se ha podido cambiar la foto")
                        } finally {
                            ocupado = false
                        }
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------- tu banner

/** Para las capturas: una foto que se abre en el encuadre del banner al entrar en «Tu perfil». */
object BannerAlAbrir {
    var img by mutableStateOf<ImageBitmap?>(null)
}

/** Cómo quedó encuadrado tu banner, para «Ajustar» luego: cuánto se acercó y el centro (en fracciones de la foto). */
internal class EncuadreBanner(val zoom: Float, val cx: Float, val cy: Float)

/**
 * La foto entera de la que salió tu banner, guardada en este aparato (filesDir/banner-original) para poder volver a
 * encuadrarla («Ajustar») sin perder lo que quedó fuera. Es de tu perfil [perfil]: con otro perfil no vale.
 */
private object BannerOriginal {
    private fun dir(ctx: com.nocheconfy.apolus.plataforma.Contexto) = java.io.File(ctx.filesDir, "banner-original")

    fun leer(ctx: com.nocheconfy.apolus.plataforma.Contexto, perfil: String): Pair<ImageBitmap, EncuadreBanner>? = runCatching {
        val d = dir(ctx)
        val j = org.json.JSONObject(java.io.File(d, "encuadre.json").readText())
        if (j.optString("perfil") != perfil) return null
        val img = Imagenes.enteraDeBytes(java.io.File(d, "original.jpg").readBytes(), 1600) ?: return null
        img to EncuadreBanner(j.optDouble("z", 1.0).toFloat(), j.optDouble("x", 0.5).toFloat(), j.optDouble("y", 0.5).toFloat())
    }.getOrNull()

    fun guardar(ctx: com.nocheconfy.apolus.plataforma.Contexto, perfil: String, img: ImageBitmap, e: EncuadreBanner) {
        runCatching {
            val d = dir(ctx).apply { mkdirs() }
            java.io.File(d, "original.jpg").writeBytes(Imagenes.jpeg(img, 1600, 88))
            java.io.File(d, "encuadre.json").writeText(
                org.json.JSONObject().put("perfil", perfil).put("z", e.zoom.toDouble()).put("x", e.cx.toDouble()).put("y", e.cy.toDouble()).toString()
            )
        }
    }

    fun borrar(ctx: com.nocheconfy.apolus.plataforma.Contexto) {
        runCatching { dir(ctx).deleteRecursively() }
    }
}

/**
 * Tu banner: sin banner, abre el selector de fotos; con banner, enseña cómo queda y deja elegir otra foto, ajustar el
 * encuadre o quitarlo (vuelve tu color). Devuelve cómo empezar.
 */
@Composable
internal fun rememberBannerPerfil(): () -> Unit {
    val perfil by Amigos.perfil.collectAsState()
    val ctx = LocalContexto.current
    var editando by remember { mutableStateOf<Pair<ImageBitmap, EncuadreBanner?>?>(null) }
    var opciones by remember { mutableStateOf(false) }
    var ocupado by remember { mutableStateOf(false) }
    val alcance = rememberCoroutineScope()
    val elegir = rememberElegirFoto { editando = it to null }
    LaunchedEffect(Unit) { BannerAlAbrir.img?.let { editando = it to null; BannerAlAbrir.img = null } }
    editando?.let { (img, e) ->
        Dialog(onDismissRequest = { if (!ocupado) editando = null }) {
            EncuadreBannerVista(img, e, alListo = { editando = null }, alCancelar = { editando = null }) { ocupado = it }
        }
    }
    val p = perfil
    if (opciones && p != null) {
        Dialog(onDismissRequest = { opciones = false }) {
            Column(Modifier.widthIn(max = 480.dp).fillMaxWidth().clip(RoundedCornerShape(30.dp)).background(Color(0xFF1E1E21)).padding(22.dp)) {
                VistaPreviaPerfil(p.nombre, p.color, p.id, p.foto, p.banner)
                Text("Tu banner", style = titulo(22), modifier = Modifier.padding(top = 16.dp))
                Text("Lo ven tus amigos arriba de tu perfil.", style = cuerpo(14, A.Suave), modifier = Modifier.padding(top = 4.dp, bottom = 18.dp))
                androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    BotonPastilla("Otra foto", Ic.Fondo) { opciones = false; elegir() }
                    BotonPastilla("Ajustar", Ic.Ampliar, blanco = false) {
                        opciones = false
                        alcance.launch {
                            val original = withContext(Dispatchers.IO) { BannerOriginal.leer(ctx, p.id) }
                            val actual = original ?: p.banner?.let { v -> com.nocheconfy.apolus.amigos.Banners.cargar(p.id, v) }?.let { it to null }
                            if (actual != null) editando = actual else Avisos.decir("No se ha podido abrir tu banner")
                        }
                    }
                    BotonPastilla("Quitar", Ic.Papelera, blanco = false) {
                        opciones = false
                        alcance.launch {
                            runCatching { Amigos.ponerBanner(null) }
                                .onSuccess { withContext(Dispatchers.IO) { BannerOriginal.borrar(ctx) }; Avisos.decir("Banner quitado: vuelve tu color") }
                                .onFailure { Avisos.decir(it.message ?: "No se ha podido") }
                        }
                    }
                }
            }
        }
    }
    return { if (perfil?.banner != null) opciones = true else elegir() }
}

/**
 * Cómo se ve tu perfil arriba (tu banner, tu foto montada y tu nombre), en pequeño. [foto]: el banner que se está
 * encuadrando (si no, el que tienes). [alBanner] y [alFoto]: tocarlos (en «Tu perfil», para cambiarlos).
 */
@Composable
internal fun VistaPreviaPerfil(
    nombre: String, tono: Int, id: String?, fotoV: Long?, banner: Long?, modifier: Modifier = Modifier,
    imagen: ImageBitmap? = null, alBanner: (() -> Unit)? = null, alFoto: (() -> Unit)? = null,
) {
    Column(modifier.fillMaxWidth()) {
        Box(Modifier.fillMaxWidth().aspectRatio(2f).clip(RoundedCornerShape(20.dp))
            .then(if (alBanner != null) Modifier.pulsable(hundir = 0.98f, alTocar = alBanner) else Modifier)) {
            FondoPerfil(tono, id, banner, Modifier.fillMaxSize(), foto = imagen)
            if (alBanner != null) Row(
                Modifier.align(Alignment.TopEnd).padding(10.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.45f))
                    .padding(horizontal = 12.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(Ic.Fondo, null, Modifier.size(15.dp), tint = Color.White)
                Text(if (banner != null) "Cambiar banner" else "Poner banner", style = cuerpo(13, Color.White, FontWeight.SemiBold))
            }
        }
        Row(Modifier.padding(start = 14.dp).subir(30.dp), verticalAlignment = Alignment.Bottom) {
            Box(if (alFoto != null) Modifier.pulsable(hundir = 0.95f, alTocar = alFoto) else Modifier) {
                Box(Modifier.size(70.dp).clip(CircleShape).background(Color(0xFF1E1E21)), contentAlignment = Alignment.Center) {
                    AvatarAmigo(nombre, tono, 62.dp, id = id, foto = fotoV)
                }
                if (alFoto != null) Box(
                    Modifier.align(Alignment.BottomEnd).size(26.dp).clip(CircleShape).background(Color.White).border(2.5.dp, Color(0xFF1E1E21), CircleShape),
                    contentAlignment = Alignment.Center,
                ) { Icon(Ic.Camara, "Cambiar tu foto", Modifier.size(12.dp), tint = Color.Black) }
            }
            Text(nombre, style = titulo(20), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 12.dp, bottom = 4.dp))
        }
    }
}

/**
 * Encuadrar tu banner antes de subirlo: arrastra para moverlo y acércalo (pellizcando o con la barra). Debajo se ve tu
 * foto y tu nombre como en tu perfil; las dos rayas marcan la franja que se ve en el PC y la tablet. Se sube el
 * rectángulo 2:1 que se ve, de [com.nocheconfy.apolus.amigos.Banners.ANCHO] px.
 */
@Composable
internal fun EncuadreBannerVista(img: ImageBitmap, inicial: EncuadreBanner?, alListo: () -> Unit, alCancelar: () -> Unit, alOcupar: (Boolean) -> Unit = {}) {
    val perfil by Amigos.perfil.collectAsState()
    val ctx = LocalContexto.current
    var zoom by remember(img) { mutableStateOf(inicial?.zoom ?: 1f) }
    // el centro de lo que se ve, en píxeles de la foto
    var cx by remember(img) { mutableStateOf((inicial?.cx ?: 0.5f) * img.width) }
    var cy by remember(img) { mutableStateOf((inicial?.cy ?: 0.5f) * img.height) }
    var marco by remember { mutableStateOf(IntSize.Zero) }
    var ocupado by remember { mutableStateOf(false) }
    val alcance = rememberCoroutineScope()
    // con zoom 1, la foto tapa el marco justo
    fun escala(z: Float = zoom) = if (marco.width == 0) 1f else maxOf(marco.width / img.width.toFloat(), marco.height / img.height.toFloat()) * z
    fun limitar() {
        val s = escala()
        val mw = marco.width / (2f * s)
        val mh = marco.height / (2f * s)
        cx = cx.coerceIn(mw.coerceAtMost(img.width / 2f), (img.width - mw).coerceAtLeast(img.width / 2f))
        cy = cy.coerceIn(mh.coerceAtMost(img.height / 2f), (img.height - mh).coerceAtLeast(img.height / 2f))
    }
    LaunchedEffect(ocupado) { alOcupar(ocupado) }
    LaunchedEffect(marco) { limitar() }
    Column(Modifier.widthIn(max = 520.dp).fillMaxWidth().clip(RoundedCornerShape(30.dp)).background(Color(0xFF1E1E21)).padding(22.dp)) {
        Text("Encuadra tu banner", style = titulo(22))
        Text("Arrástralo para moverlo y acércalo si quieres.", style = cuerpo(14, A.Suave), modifier = Modifier.padding(top = 4.dp, bottom = 16.dp))
        Canvas(
            Modifier.fillMaxWidth().aspectRatio(2f).clip(RoundedCornerShape(20.dp)).background(Color.Black)
                .onSizeChanged { marco = it }
                .pointerInput(img) {
                    detectTransformGestures { _, pan, z, _ ->
                        zoom = (zoom * z).coerceIn(1f, 5f)
                        val s = escala()
                        cx -= pan.x / s
                        cy -= pan.y / s
                        limitar()
                    }
                }
        ) {
            val s = escala()
            val w = img.width * s
            val h = img.height * s
            drawImage(
                img, IntOffset.Zero, IntSize(img.width, img.height),
                IntOffset((size.width / 2 - cx * s).roundToInt(), (size.height / 2 - cy * s).roundToInt()),
                IntSize(w.roundToInt(), h.roundToInt()), filterQuality = FilterQuality.High,
            )
            // la franja del PC (lo de arriba y abajo de las rayas no se ve allí)
            val banda = size.height * 0.36f
            for (y in listOf((size.height - banda) / 2f, (size.height + banda) / 2f)) {
                drawLine(Color.White.copy(alpha = 0.55f), Offset(0f, y), Offset(size.width, y), 1.dp.toPx(),
                    pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 5.dp.toPx())))
            }
        }
        // así se verá: tu foto montada encima, como en tu perfil
        val p = perfil
        if (p != null) Row(Modifier.padding(start = 14.dp).subir(30.dp), verticalAlignment = Alignment.Bottom) {
            Box(Modifier.size(70.dp).clip(CircleShape).background(Color(0xFF1E1E21)), contentAlignment = Alignment.Center) {
                AvatarAmigo(p.nombre, p.color, 62.dp, id = p.id, foto = p.foto)
            }
            Text(p.nombre, style = titulo(20), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 12.dp, bottom = 4.dp))
        }
        Text("Entre las rayas: lo que se ve en el PC y la tablet.", style = cuerpo(12, A.Tenue), modifier = Modifier.padding(top = 8.dp))
        Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Ic.Lupa, null, Modifier.size(18.dp), tint = A.Suave)
            Deslizador((zoom - 1f) / 4f, Modifier.weight(1f).padding(start = 12.dp)) { f ->
                zoom = 1f + 4f * f
                limitar()
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End)) {
            BotonPastilla("Cancelar", blanco = false) { if (!ocupado) alCancelar() }
            BotonPastilla(if (ocupado) "Guardando…" else "Usar banner", Ic.Hecho) {
                if (ocupado || marco.width <= 0) return@BotonPastilla
                ocupado = true
                val s = escala()
                val w = marco.width / s
                val h = marco.height / s
                val x = (cx - w / 2f).coerceIn(0f, (img.width - w).coerceAtLeast(0f))
                val y = (cy - h / 2f).coerceIn(0f, (img.height - h).coerceAtLeast(0f))
                val encuadre = EncuadreBanner(zoom, cx / img.width, cy / img.height)
                alcance.launch {
                    try {
                        // que quepa en el servidor (400 000 letras en base64): si la foto tiene mucho detalle, algo menos de calidad
                        val jpeg = withContext(Dispatchers.Default) {
                            var q = 84
                            var b = Imagenes.jpegRecorte(img, x, y, w, h, com.nocheconfy.apolus.amigos.Banners.ANCHO, com.nocheconfy.apolus.amigos.Banners.ALTO, q)
                            while (b.size > 290_000 && q > 50) {
                                q -= 10
                                b = Imagenes.jpegRecorte(img, x, y, w, h, com.nocheconfy.apolus.amigos.Banners.ANCHO, com.nocheconfy.apolus.amigos.Banners.ALTO, q)
                            }
                            b
                        }
                        Amigos.ponerBanner(jpeg)
                        perfil?.id?.let { id -> withContext(Dispatchers.IO) { BannerOriginal.guardar(ctx, id, img, encuadre) } }
                        Avisos.decir("Banner cambiado")
                        alListo()
                    } catch (e: Exception) {
                        Avisos.decir((e as? FalloNube)?.message ?: "No se ha podido cambiar el banner")
                    } finally {
                        ocupado = false
                    }
                }
            }
        }
    }
}

/** Quien te quiere añadir (dentro de su tarjeta, en «Tú»): rechazar o aceptar. */
@Composable
private fun FilaSolicitud(s: Solicitud, ahora: Long, alcance: CoroutineScope) {
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        AvatarAmigo(s.nombre, s.color, 46.dp, id = s.id, foto = s.foto)
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(s.nombre, style = cuerpo(16, A.Texto, FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(haceCuanto(s.creada, ahora).replaceFirstChar { it.uppercase() }, style = cuerpo(13, A.Tenue), maxLines = 1)
        }
        BotonIcono(Ic.Cerrar, "Rechazar", tam = 40.dp, iconoTam = 15.dp) { alcance.launch { runCatching { Amigos.responder(s.id, false) } } }
        Spacer(Modifier.width(8.dp))
        Box(
            Modifier.height(40.dp).clip(CircleShape).background(Color.White).clickable {
                alcance.launch {
                    runCatching { Amigos.responder(s.id, true) }
                        .onSuccess { Avisos.decir("Ya sois amigos: ${s.nombre}") }
                        .onFailure { Avisos.decir(it.message ?: "No se ha podido") }
                }
            }.padding(horizontal = 16.dp),
            contentAlignment = Alignment.Center,
        ) { Text("Aceptar", style = cuerpo(15, Color.Black, FontWeight.SemiBold)) }
    }
}

/** Un amigo que está escuchando algo ahora: su portada en grande, quién y qué, y para escucharlo tú también. */
@Composable
private fun TarjetaEscuchando(a: Amigo, nav: Navegacion, alcance: CoroutineScope) {
    val s = a.sonando ?: return
    Row(
        Modifier.fillMaxWidth().padding(bottom = 10.dp).entrada(10.dp).pulsable(hundir = 0.98f) { nav.abrir(Pagina.Amigo(a.id)) }
            .vidrio(RoundedCornerShape(24.dp)).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box {
            PortadaPista(s.pista, Modifier.size(72.dp), forma = esquinas(16))
            AvatarAmigo(a.nombre, a.color, 28.dp, Modifier.align(Alignment.BottomEnd).offset(6.dp, 6.dp).border(2.5.dp, Color(0xFF151517), CircleShape), a.id, a.foto)
        }
        Column(Modifier.weight(1f).padding(start = 18.dp, end = 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Ecualizador(Modifier.size(12.dp), A.VerdeVivo)
                Text(a.nombre, style = cuerpo(13, A.VerdeVivo, FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(start = 6.dp))
            }
            Text(s.pista.titulo, style = cuerpo(17, A.Texto, FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 3.dp))
            Text(s.pista.artista, style = cuerpo(14, A.Suave), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        BotonIcono(Ic.PlayR, "Escuchar «${s.pista.titulo}»", tam = 44.dp, iconoTam = 18.dp) {
            escuchar(alcance, listOf(s.pista), 0, "Lo que escucha ${a.nombre}")
        }
    }
}

/** Una canción de un amigo en una lista: su portada, título, artista y algo a la derecha (veces, cuándo). */
@Composable
internal fun FilaPista(p: Pista, estado: EstadoMusica, numero: Int? = null, derecha: String = "", modifier: Modifier = Modifier, alTocar: () -> Unit) {
    val local = remember(p.titulo, p.artista) { Amigos.local(p) }
    val suena = local != null && estado.cancion?.id == local.id
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable(onClick = alTocar).padding(horizontal = 4.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (numero != null) Text("$numero", style = titulo(17, A.Tenue), modifier = Modifier.width(28.dp))
        PortadaPista(p, Modifier.size(52.dp), lado = 128, forma = esquinas(12))
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(p.titulo, style = cuerpo(16, if (suena) A.VerdeVivo else A.Texto, FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(p.artista, style = cuerpo(13, A.Tenue), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (derecha.isNotEmpty()) Text(derecha, style = cuerpo(13, A.Suave), modifier = Modifier.padding(end = 6.dp))
    }
}

// ---------------------------------------------------------------- Inicio y «Tú»

/** En Inicio: tus amigos que han escuchado algo en las últimas horas (si no hay ninguno, no sale nada). */
@Composable
fun FilaAmigosInicio(nav: Navegacion) {
    if (!Amigos.disponible) return
    val perfil by Amigos.perfil.collectAsState()
    if (perfil == null) return
    val lista by Amigos.lista.collectAsState()
    SeguirAmigos()
    val ahora = lista.ahora()
    val activos = lista.amigos.filter { it.compartir && it.sonando != null && ahora - it.sonando.en < 12 * 3_600_000 }
        .sortedWith(compareByDescending<Amigo> { it.sonando!!.vivo(ahora) }.thenByDescending { it.sonando!!.en })
    if (activos.isEmpty()) return
    Column(Modifier.padding(top = 30.dp)) {
        Encabezado("Lo que escuchan", "Tus amigos", Modifier.padding(bottom = 14.dp)) { nav.ir(Seccion.Tu) }
        LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            items(activos, key = { it.id }) { a ->
                val s = a.sonando!!
                val vivo = s.vivo(ahora)
                Column(Modifier.width(148.dp).entrada().pulsable(hundir = 0.96f, crecer = 1.025f) { nav.abrir(Pagina.Amigo(a.id)) }) {
                    Box {
                        PortadaPista(s.pista, Modifier.size(148.dp), forma = esquinas(20))
                        AvatarAmigo(a.nombre, a.color, 36.dp, Modifier.align(Alignment.BottomStart).padding(8.dp).border(2.5.dp, Color(0xFF111113), CircleShape), a.id, a.foto)
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (vivo) Ecualizador(Modifier.size(11.dp).padding(end = 1.dp), A.VerdeVivo)
                        Text(a.nombre, style = cuerpo(13, if (vivo) A.VerdeVivo else A.Tenue, FontWeight.SemiBold), maxLines = 1,
                            overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = if (vivo) 5.dp else 0.dp))
                    }
                    Text(s.pista.titulo, style = cuerpo(15, A.Texto, FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(if (vivo) s.pista.artista else "${s.pista.artista} · ${haceCuanto(s.en, ahora)}", style = cuerpo(13, A.Tenue),
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

/** Si alguien te quiere añadir: el punto rosa de «Tú» (en la barra, el riel, la barra lateral y tu foto de Inicio). */
@Composable
fun hayPedidas(): Boolean {
    if (!Amigos.disponible) return false
    val perfil by Amigos.perfil.collectAsState()
    val lista by Amigos.lista.collectAsState()
    return perfil != null && lista.pedidas.isNotEmpty()
}

/** El punto rosa de las solicitudes, con un borde del color de lo de debajo para que se despegue. */
@Composable
fun PuntoAviso(modifier: Modifier = Modifier, tam: Dp = 10.dp) {
    Box(modifier.size(tam).clip(CircleShape).background(A.Rosa).border(1.5.dp, Color(0xFF0B0B0D), CircleShape))
}

/** Arriba a la derecha de Inicio: tu foto (sin perfil, el muñequito), con el punto rosa si alguien te quiere añadir. */
@Composable
fun BotonTu(nav: Navegacion) {
    val perfil by Amigos.perfil.collectAsState()
    val p = perfil
    val aviso = hayPedidas()
    Box(Modifier.size(44.dp).pulsable(hundir = 0.9f, crecer = 1.05f) { nav.ir(Seccion.Tu) }) {
        Box(Modifier.matchParentSize().clip(CircleShape).background(A.VidrioFuerte), contentAlignment = Alignment.Center) {
            if (p != null) AvatarAmigo(p.nombre, p.color, 40.dp, id = p.id, foto = p.foto)
            else Icon(Ic.Persona, "Tú", Modifier.size(20.dp), tint = A.Texto)
        }
        if (aviso) PuntoAviso(Modifier.align(Alignment.TopEnd), 12.dp)
    }
}
