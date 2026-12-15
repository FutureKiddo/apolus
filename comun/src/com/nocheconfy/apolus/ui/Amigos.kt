// Amigos en la interfaz: la página «Amigos» (tu código, añadir, solicitudes, qué escucha cada uno), la página de un
// amigo (lo que suena, a quién más escucha, lo que más pone, lo último) y la fila «Tus amigos» de Inicio.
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
    else PortadaUrl(p.portada, modifier, lado = lado, forma = forma, semilla = (p.titulo + p.artista).hashCode().toLong())
}

/** Escucha lo que ha puesto un amigo (desde [i], con lo que viene detrás si se puede poner sin buscar). */
private fun escuchar(alcance: CoroutineScope, pistas: List<Pista>, i: Int, nombre: String) {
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
private fun SeguirAmigos() {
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

@Composable
private fun TituloGrupo(texto: String, modifier: Modifier = Modifier, sinHueco: Boolean = false) {
    Text(texto, style = titulo(22), modifier = modifier.padding(start = 4.dp, top = if (sinHueco) 2.dp else 28.dp, bottom = 10.dp))
}

/** Una cosa que hacer con su icono (como las filas de «Tú»). */
@Composable
private fun FilaAccion(icono: androidx.compose.ui.graphics.vector.ImageVector, color: Color, nombre: String, detalle: String, alTocar: () -> Unit) {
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

// ---------------------------------------------------------------- la página «Amigos»

@Composable
fun AmigosPantalla(nav: Navegacion) {
    val perfil by Amigos.perfil.collectAsState()
    val sabido by Amigos.sabido.collectAsState()
    val fallo by Amigos.fallo.collectAsState()
    val lista by Amigos.lista.collectAsState()
    val alcance = rememberCoroutineScope()
    SeguirAmigos()
    // mientras se ve (se pinta) esta página no hace falta avisar de solicitudes: ya las ves
    LaunchedEffect(Unit) {
        while (true) {
            withFrameNanos { }
            Amigos.miradoEn = System.currentTimeMillis()
            delay(4_000)
        }
    }
    DisposableEffect(Unit) { onDispose { Amigos.miradoEn = 0 } }
    // al abrir: quién es este aparato (si aún no se sabe) y lo tuyo al día
    LaunchedEffect(Unit) {
        if (!sabido) runCatching { Amigos.entrar() }
        Amigos.resumenSiToca()
    }
    PaginaAjuste(nav, "Amigos") {
        val p = perfil
        when {
            !Amigos.disponible -> item { Vacio("Esta copia de Apolus no tiene amigos") }
            p == null && !sabido -> item {
                Column(Modifier.fillMaxWidth().vidrio(RoundedCornerShape(26.dp)).padding(22.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(if (fallo != null) fallo.orEmpty() else "Conectando…", style = titulo(22))
                    if (fallo != null) BotonPastilla("Reintentar", Ic.Reintentar) { alcance.launch { runCatching { Amigos.entrar() } } }
                }
            }
            p == null -> bienvenida(alcance)
            else -> conPerfil(nav, alcance, lista, p.nombre)
        }
    }
}

/** Sin perfil: elige tu nombre (o usa el de otro aparato tuyo). */
private fun LazyListScope.bienvenida(alcance: CoroutineScope) {
    item {
        var nombre by remember { mutableStateOf("") }
        var ocupado by remember { mutableStateOf(false) }
        Column(Modifier.fillMaxWidth().entrada().vidrio(RoundedCornerShape(28.dp)).padding(22.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy((-12).dp)) {
                for ((n, c) in listOf("A" to 18, "M" to 210, "L" to 300)) AvatarAmigo(n, c, 52.dp, Modifier.border(3.dp, Color(0xFF1A1A1D), CircleShape))
            }
            Text("Lo que escuchan tus amigos", style = titulo(28), modifier = Modifier.padding(top = 18.dp))
            Text(
                "Elige el nombre que verán. Os añadís con vuestro código y ves lo que escuchan; ellos ven lo tuyo solo si quieres.",
                style = cuerpo(15, A.Suave), modifier = Modifier.padding(top = 8.dp, bottom = 18.dp),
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
        }
    }
    item {
        var codigo by remember { mutableStateOf("") }
        Column(Modifier.padding(top = 26.dp)) {
            Text("¿Ya lo tienes en otro aparato?", style = cuerpo(16, A.Texto, FontWeight.SemiBold), modifier = Modifier.padding(start = 4.dp))
            Text(
                "En el otro, Amigos › «Usar en otro aparato» te da un código de 8 letras.",
                style = cuerpo(13, A.Suave), modifier = Modifier.padding(start = 4.dp, top = 4.dp, bottom = 12.dp),
            )
            Campo(codigo, { codigo = it }, "Código de 8 letras", "Usar", codigo = true) {
                alcance.launch {
                    try {
                        Amigos.unirAparato(codigo)
                        Avisos.decir("Listo: ${Dispositivo.este} usa tu perfil")
                    } catch (e: FalloNube) {
                        Avisos.decir(e.message ?: "No se ha podido")
                    }
                }
            }
        }
    }
}

private fun LazyListScope.conPerfil(nav: Navegacion, alcance: CoroutineScope, lista: com.nocheconfy.apolus.amigos.ListaAmigos, miNombre: String) {
    item {
        // con sitio (tablet, PC): a la izquierda lo tuyo; a la derecha, tus amigos
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            if (maxWidth >= 760.dp) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(22.dp)) {
                Column(Modifier.weight(0.45f)) {
                    TuTarjeta()
                    CampoAnadir(alcance)
                    AjustesPerfil(miNombre, alcance)
                }
                Column(Modifier.weight(0.55f)) { ListasAmigos(nav, alcance, lista, arriba = true) }
            } else Column {
                TuTarjeta()
                CampoAnadir(alcance)
                ListasAmigos(nav, alcance, lista)
                AjustesPerfil(miNombre, alcance)
            }
        }
    }
}

/** Para añadir a alguien con su código. */
@Composable
private fun CampoAnadir(alcance: CoroutineScope) {
    var codigo by remember { mutableStateOf("") }
    Column(Modifier.padding(top = 22.dp)) {
        Campo(codigo, { codigo = it.take(6) }, "Código de un amigo", "Añadir", codigo = true) {
            alcance.launch {
                try {
                    Avisos.decir(Amigos.pedir(codigo))
                    codigo = ""
                } catch (e: FalloNube) {
                    Avisos.decir(e.message ?: "No se ha podido")
                }
            }
        }
    }
}

/**
 * Las solicitudes, quién escucha ahora, tus amigos y las que esperan respuesta. [arriba]: va en su propia columna, al
 * lado de tu tarjeta (el primer título sin hueco encima, para que empiecen a la misma altura).
 */
@Composable
private fun ListasAmigos(nav: Navegacion, alcance: CoroutineScope, lista: com.nocheconfy.apolus.amigos.ListaAmigos, arriba: Boolean = false) {
    val ahora = lista.ahora()
    var primero = arriba
    @Composable
    fun Titulo(t: String) {
        TituloGrupo(t, sinHueco = primero)
        primero = false
    }
    Column {
        if (lista.pedidas.isNotEmpty()) {
            Titulo(if (lista.pedidas.size == 1) "Te quiere añadir" else "Te quieren añadir")
            for (s in lista.pedidas) androidx.compose.runtime.key("p-${s.id}") { FilaSolicitud(s, ahora, alcance) }
        }
        val (ahoraSuenan, resto) = lista.amigos.partition { it.compartir && it.sonando?.vivo(ahora) == true }
        if (ahoraSuenan.isNotEmpty()) {
            Titulo("Escuchando ahora")
            for (a in ahoraSuenan) androidx.compose.runtime.key("v-${a.id}") { TarjetaEscuchando(a, nav, alcance) }
        }
        if (resto.isNotEmpty()) {
            Titulo(if (ahoraSuenan.isEmpty()) "Tus amigos" else "Los demás")
            Column(Modifier.fillMaxWidth().vidrio(RoundedCornerShape(24.dp)).padding(vertical = 6.dp)) {
                for (a in resto.sortedByDescending { it.sonando?.en ?: it.visto }) androidx.compose.runtime.key(a.id) {
                    FilaAmigo(a, ahora) { nav.abrir(Pagina.Amigo(a.id)) }
                }
            }
        }
        if (lista.amigos.isEmpty()) {
            Column(Modifier.padding(top = if (primero) 0.dp else 26.dp).fillMaxWidth().vidrio(RoundedCornerShape(24.dp)).padding(22.dp)) {
                Text("Aún no tienes amigos aquí", style = titulo(20))
                Text(
                    if (arriba) "Pásales tu código o pon el suyo. En cuanto acepten, verás lo que escuchan."
                    else "Pásales tu código (arriba) o pon el suyo. En cuanto acepten, verás lo que escuchan.",
                    style = cuerpo(14, A.Suave), modifier = Modifier.padding(top = 6.dp),
                )
            }
            primero = false
        }
        if (lista.enviadas.isNotEmpty()) {
            Titulo("Esperando respuesta")
            for (s in lista.enviadas) androidx.compose.runtime.key("e-${s.id}") {
                Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    AvatarAmigo(s.nombre, s.color, 44.dp, id = s.id, foto = s.foto)
                    Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                        Text(s.nombre, style = cuerpo(16, A.Texto, FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("Solicitud enviada ${haceCuanto(s.creada, ahora)}", style = cuerpo(13, A.Tenue), maxLines = 1)
                    }
                    Text("Retirar", style = cuerpo(14, A.Suave, FontWeight.SemiBold),
                        modifier = Modifier.clip(CircleShape).clickable { alcance.launch { runCatching { Amigos.quitar(s.id) } } }.padding(horizontal = 12.dp, vertical = 8.dp))
                }
            }
        }
    }
}

/** Tu tarjeta: tu nombre, tu código (para pasarlo) y si compartes lo que escuchas. */
@Composable
private fun TuTarjeta() {
    val perfil by Amigos.perfil.collectAsState()
    val p = perfil ?: return
    val portapapeles = LocalClipboardManager.current
    val ctx = LocalContexto.current
    val alcance = rememberCoroutineScope()
    val texto = "Añádeme en Apolus: mi código de amigo es ${p.codigo}"
    val foto = rememberFotoPerfil()
    Column(Modifier.fillMaxWidth().entrada().vidrio(RoundedCornerShape(28.dp)).padding(20.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.pulsable(hundir = 0.94f) { foto() }) {
                AvatarAmigo(p.nombre, p.color, 64.dp, id = p.id, foto = p.foto)
                Box(
                    Modifier.align(Alignment.BottomEnd).offset(4.dp, 4.dp).size(26.dp).clip(CircleShape).background(Color.White)
                        .border(2.5.dp, Color(0xFF1A1A1D), CircleShape),
                    contentAlignment = Alignment.Center,
                ) { Icon(Ic.Camara, "Cambiar tu foto", Modifier.size(14.dp), tint = Color.Black) }
            }
            Column(Modifier.weight(1f).padding(start = 16.dp)) {
                Text(p.nombre, style = titulo(24), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(if (p.aparatos > 1) "Tu perfil · en ${p.aparatos} aparatos" else "Tu perfil", style = cuerpo(13, A.Tenue))
            }
        }
        Text("TU CÓDIGO DE AMIGO", style = cuerpo(12, A.Suave, FontWeight.Bold), letterSpacing = 2.sp, modifier = Modifier.padding(top = 20.dp))
        Text(p.codigo.chunked(3).joinToString(" "), style = titulo(44).copy(letterSpacing = 6.sp), modifier = Modifier.padding(top = 4.dp))
        Row(Modifier.padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            BotonPastilla("Compartir", Ic.Exportar) {
                if (!com.nocheconfy.apolus.plataforma.compartirTexto(ctx, texto)) {
                    portapapeles.setText(AnnotatedString(p.codigo))
                    Avisos.decir("Código copiado")
                }
            }
            BotonPastilla("Copiar", blanco = false) {
                portapapeles.setText(AnnotatedString(p.codigo))
                Avisos.decir("Código copiado")
            }
        }
        Box(Modifier.padding(top = 18.dp).fillMaxWidth().height(1.dp).background(A.Linea))
        Row(Modifier.padding(top = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(end = 12.dp)) {
                Text("Compartir lo que escucho", style = cuerpo(16, A.Texto, FontWeight.SemiBold))
                Text(
                    if (p.compartir) "Tus amigos ven lo que suena y lo que más escuchas" else "Tus amigos solo ven tu nombre",
                    style = cuerpo(13, A.Suave),
                )
            }
            Interruptor(p.compartir) { si -> alcance.launch { runCatching { Amigos.cambiarCompartir(si) }.onFailure { Avisos.decir(it.message ?: "No se ha podido") } } }
        }
    }
}

/**
 * Tu foto: sin foto, abre el selector; con foto, pregunta si cambiarla o quitarla. Luego se encuadra ([RecortarFoto])
 * y se sube. Devuelve cómo empezar.
 */
@Composable
private fun rememberFotoPerfil(): () -> Unit {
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

@Composable
private fun FilaSolicitud(s: Solicitud, ahora: Long, alcance: CoroutineScope) {
    Row(
        Modifier.fillMaxWidth().padding(bottom = 8.dp).vidrio(RoundedCornerShape(22.dp)).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AvatarAmigo(s.nombre, s.color, 46.dp, id = s.id, foto = s.foto)
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(s.nombre, style = cuerpo(16, A.Texto, FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(haceCuanto(s.creada, ahora).replaceFirstChar { it.uppercase() }, style = cuerpo(13, A.Tenue), maxLines = 1)
        }
        BotonIcono(Ic.Cerrar, "Rechazar", tam = 42.dp, iconoTam = 16.dp) { alcance.launch { runCatching { Amigos.responder(s.id, false) } } }
        Spacer(Modifier.width(8.dp))
        Box(
            Modifier.height(42.dp).clip(CircleShape).background(Color.White).clickable {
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

/** Lo que dice un amigo debajo de su nombre: lo que suena, lo último que escuchó o que no comparte. */
private fun lineaDe(a: Amigo, ahora: Long): String {
    val s = a.sonando
    return when {
        !a.compartir -> "No comparte lo que escucha"
        s == null -> "Aún no ha escuchado nada"
        s.vivo(ahora) -> "${s.pista.titulo} · ${s.pista.artista}"
        s.pausa && ahora - s.en < 30 * 60_000 -> "En pausa: ${s.pista.titulo}"
        else -> "${s.pista.titulo} · ${haceCuanto(s.en, ahora)}"
    }
}

@Composable
private fun FilaAmigo(a: Amigo, ahora: Long, alTocar: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = alTocar).padding(horizontal = 14.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AvatarAmigo(a.nombre, a.color, 48.dp, id = a.id, foto = a.foto)
        Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
            Text(a.nombre, style = cuerpo(16, A.Texto, FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(lineaDe(a, ahora), style = cuerpo(13, A.Tenue), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        val s = a.sonando
        if (a.compartir && s != null) PortadaPista(s.pista, Modifier.size(42.dp), lado = 128, forma = esquinas(10))
        else Icon(Ic.Derecha, null, Modifier.size(18.dp), tint = A.Tenue)
    }
}

/** Abajo: usar el perfil en otro aparato, cambiar el nombre y borrar el perfil. */
@Composable
private fun AjustesPerfil(miNombre: String, alcance: CoroutineScope) {
    var codigo by remember { mutableStateOf<Pair<String, Long>?>(null) }
    var renombrar by remember { mutableStateOf(false) }
    var borrar by remember { mutableStateOf(false) }
    var salir by remember { mutableStateOf(false) }
    val perfil by Amigos.perfil.collectAsState()
    Column(Modifier.padding(top = 30.dp).fillMaxWidth().vidrio(RoundedCornerShape(24.dp)).padding(6.dp)) {
        FilaAccion(Ic.Aparatos, A.Verde, "Usar en otro aparato", "Tu móvil, tu PC y tu tablet con el mismo perfil") {
            alcance.launch {
                runCatching { Amigos.codigoAparato() }.onSuccess { codigo = it }.onFailure { Avisos.decir(it.message ?: "No se ha podido") }
            }
        }
        val foto = rememberFotoPerfil()
        FilaAccion(Ic.Camara, A.Azul, if (perfil?.foto != null) "Cambiar tu foto" else "Poner una foto", "La ven tus amigos y a quien le pidas amistad") { foto() }
        FilaAccion(Ic.Pincel, A.Violeta, "Cambiar tu nombre", miNombre) { renombrar = true }
        if ((perfil?.aparatos ?: 1) > 1) FilaAccion(Ic.Cerrar, A.Naranja, "Quitar ${Dispositivo.este}", "Tu perfil sigue en tus otros aparatos") { salir = true }
        FilaAccion(Ic.Papelera, A.Rosa, "Borrar tu perfil", "Desapareces de la lista de tus amigos") { borrar = true }
    }
    codigo?.let { (c, caduca) ->
        Dialog(onDismissRequest = { codigo = null }) {
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(30.dp)).background(Color(0xFF1E1E21)).padding(24.dp)) {
                Text("Usar en otro aparato", style = titulo(22))
                Text("En el otro: Tú › Amigos › «¿Ya lo tienes en otro aparato?» y pon este código.", style = cuerpo(15, A.Suave),
                    modifier = Modifier.padding(top = 8.dp))
                Text(c.chunked(4).joinToString(" "), style = titulo(40).copy(letterSpacing = 5.sp), modifier = Modifier.padding(top = 18.dp))
                var queda by remember { mutableStateOf(caduca - System.currentTimeMillis()) }
                LaunchedEffect(caduca) { while (queda > 0) { delay(1000); queda = caduca - System.currentTimeMillis() } }
                Text(if (queda > 0) "Vale ${queda / 60_000}:${"%02d".format((queda / 1000) % 60)} más, una sola vez" else "Ha caducado: pide otro",
                    style = cuerpo(13, A.Tenue), modifier = Modifier.padding(top = 6.dp, bottom = 20.dp))
                BotonPastilla("Hecho", Ic.Hecho) { codigo = null }
            }
        }
    }
    if (renombrar) {
        Dialog(onDismissRequest = { renombrar = false }) {
            var nombre by remember { mutableStateOf(miNombre) }
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(30.dp)).background(Color(0xFF1E1E21)).padding(22.dp)) {
                Text("Tu nombre", style = titulo(22), modifier = Modifier.padding(bottom = 14.dp))
                Campo(nombre, { nombre = it }, "Tu nombre", "Guardar") {
                    alcance.launch {
                        runCatching { Amigos.cambiarNombre(nombre) }.onSuccess { renombrar = false }.onFailure { Avisos.decir(it.message ?: "No se ha podido") }
                    }
                }
            }
        }
    }
    if (salir) Confirmar(
        "¿Quitar ${Dispositivo.este}?", "Tu perfil y tus amigos siguen en tus otros aparatos. Aquí ya no saldrán.", "Quitar",
        { salir = false },
    ) {
        salir = false
        alcance.launch { runCatching { Amigos.salir(false) }.onFailure { Avisos.decir(it.message ?: "No se ha podido") } }
    }
    if (borrar) Confirmar(
        "¿Borrar tu perfil?", "Desapareces de la lista de todos tus amigos y se borra lo que compartías. No se puede deshacer.", "Borrar",
        { borrar = false },
    ) {
        borrar = false
        alcance.launch { runCatching { Amigos.salir(true) }.onFailure { Avisos.decir(it.message ?: "No se ha podido") } }
    }
}

// ---------------------------------------------------------------- la página de un amigo

@Composable
fun AmigoPantalla(p: Pagina.Amigo, nav: Navegacion, estado: EstadoMusica) {
    val lista by Amigos.lista.collectAsState()
    val alcance = rememberCoroutineScope()
    SeguirAmigos()
    val a = lista.amigos.firstOrNull { it.id == p.id }
    var quitar by remember { mutableStateOf(false) }
    val ahora = lista.ahora()
    LazyColumn(Modifier.fillMaxSize().anchoLectura(860.dp), contentPadding = PaddingValues(start = 18.dp, end = 18.dp, bottom = RellenoAbajo)) {
        item {
            Column(Modifier.statusBarsPadding().padding(top = 12.dp)) {
                BotonAtras(nav)
                if (a != null) Row(Modifier.padding(top = 22.dp), verticalAlignment = Alignment.CenterVertically) {
                    AvatarAmigo(a.nombre, a.color, 92.dp, id = a.id, foto = a.foto)
                    Column(Modifier.weight(1f).padding(start = 18.dp)) {
                        Text("AMIGO", style = cuerpo(12, A.Suave, FontWeight.Bold), letterSpacing = 3.sp)
                        Text(a.nombre, style = titulo(if (a.nombre.length <= 12) 40 else 30), maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text("Activo ${haceCuanto(a.visto, ahora)}", style = cuerpo(13, A.Tenue))
                    }
                }
            }
        }
        if (a == null) {
            item { Vacio("Ya no está en tus amigos") }
            return@LazyColumn
        }
        val s = a.sonando
        when {
            !a.compartir -> item {
                Column(Modifier.padding(top = 22.dp).fillMaxWidth().vidrio(RoundedCornerShape(24.dp)).padding(22.dp)) {
                    Text("No comparte lo que escucha", style = titulo(20))
                    Text("${a.nombre} lo tiene apagado. Si lo enciende, lo verás aquí.", style = cuerpo(14, A.Suave), modifier = Modifier.padding(top = 6.dp))
                }
            }
            s != null -> item {
                val vivo = s.vivo(ahora)
                Row(
                    Modifier.padding(top = 22.dp).fillMaxWidth().entrada().vidrio(RoundedCornerShape(26.dp)).padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    PortadaPista(s.pista, Modifier.size(96.dp), lado = 320, forma = esquinas(18))
                    Column(Modifier.weight(1f).padding(start = 16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (vivo) Ecualizador(Modifier.size(12.dp).padding(end = 2.dp), A.VerdeVivo)
                            Text(
                                if (vivo) "ESCUCHANDO AHORA" else if (s.pausa && ahora - s.en < 30 * 60_000) "EN PAUSA" else "LO ÚLTIMO · ${haceCuanto(s.en, ahora).uppercase()}",
                                style = cuerpo(11, if (vivo) A.VerdeVivo else A.Suave, FontWeight.Bold), letterSpacing = 1.5.sp,
                                modifier = Modifier.padding(start = if (vivo) 6.dp else 0.dp),
                            )
                        }
                        Text(s.pista.titulo, style = titulo(22), maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp))
                        Text(s.pista.artista, style = cuerpo(14, A.Suave), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Box(Modifier.padding(top = 10.dp)) {
                            BotonPastilla("Escuchar", Ic.Play) { escuchar(alcance, listOf(s.pista), 0, "Lo que escucha ${a.nombre}") }
                        }
                    }
                }
            }
        }
        val r = a.resumen
        if (a.compartir && r != null) {
            item {
                Row(Modifier.padding(top = 12.dp).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    CifraAmigo(if (r.minutos >= 120) "${r.minutos / 60}" else "${r.minutos}", if (r.minutos >= 120) "horas en Apolus" else "minutos en Apolus", A.Rosa, Modifier.weight(1f))
                    CifraAmigo("${r.distintas}", if (r.distintas == 1) "canción distinta" else "canciones distintas", A.Violeta, Modifier.weight(1f))
                }
            }
            if (r.artistas.isNotEmpty()) {
                item { TituloGrupo("A quién más escucha") }
                item {
                    val max = r.artistas.first().second.coerceAtLeast(1).toFloat()
                    val canciones by Biblioteca.canciones.collectAsState()
                    Column(Modifier.fillMaxWidth().vidrio(RoundedCornerShape(24.dp)).padding(vertical = 6.dp)) {
                        r.artistas.take(5).forEachIndexed { i, (nombre, ms) ->
                            Column(Modifier.fillMaxWidth().clickable { abrirArtista(nav, nombre, canciones.filter { it.artistaPrincipal == nombre }) }
                                .padding(horizontal = 16.dp, vertical = 10.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text("${i + 1}", style = titulo(17, A.Tenue), modifier = Modifier.width(26.dp))
                                    Text(nombre, style = cuerpo(16, A.Texto, FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f))
                                    Icon(Ic.Derecha, null, Modifier.size(16.dp), tint = A.Tenue)
                                }
                                Box(Modifier.padding(start = 26.dp, top = 6.dp).fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp)).background(A.Vidrio)) {
                                    Box(Modifier.fillMaxWidth((ms / max).coerceIn(0.04f, 1f)).fillMaxHeight().clip(RoundedCornerShape(3.dp))
                                        .background(if (i == 0) Color.White else Color.White.copy(alpha = 0.45f)))
                                }
                            }
                        }
                    }
                }
            }
            if (r.canciones.isNotEmpty()) {
                item { TituloGrupo("Lo que más pone") }
                itemsIndexed(r.canciones, key = { i, _ -> "c-$i" }) { i, c ->
                    FilaPista(c, estado, numero = i + 1, derecha = "${c.veces} ${if (c.veces == 1) "vez" else "veces"}") {
                        escuchar(alcance, r.canciones, i, "Lo que más pone ${a.nombre}")
                    }
                }
            }
            if (r.recientes.isNotEmpty()) {
                item { TituloGrupo("Lo último que ha escuchado") }
                itemsIndexed(r.recientes, key = { i, _ -> "r-$i" }) { i, c ->
                    FilaPista(c, estado, derecha = haceCuanto(c.cuando, System.currentTimeMillis())) {
                        escuchar(alcance, r.recientes, i, "Lo último de ${a.nombre}")
                    }
                }
            }
        }
        item {
            Text(
                "Quitar de tus amigos", style = cuerpo(15, A.Rosa, FontWeight.SemiBold),
                modifier = Modifier.padding(top = 30.dp).clip(CircleShape).clickable { quitar = true }.padding(horizontal = 14.dp, vertical = 10.dp),
            )
        }
    }
    if (quitar && a != null) Confirmar(
        "¿Quitar a ${a.nombre}?", "Dejáis de ver lo que escucha el otro. Podéis volver a añadiros con el código.", "Quitar",
        { quitar = false },
    ) {
        quitar = false
        alcance.launch {
            runCatching { Amigos.quitar(a.id) }.onSuccess { if (nav.pila.isNotEmpty()) nav.pila.removeAt(nav.pila.lastIndex) }
                .onFailure { Avisos.decir(it.message ?: "No se ha podido") }
        }
    }
}

@Composable
private fun CifraAmigo(valor: String, nombre: String, color: Color, modifier: Modifier = Modifier) {
    Column(modifier.vidrio(RoundedCornerShape(22.dp)).padding(horizontal = 14.dp, vertical = 14.dp)) {
        Box(Modifier.size(width = 18.dp, height = 4.dp).clip(RoundedCornerShape(2.dp)).background(color))
        Text(valor, style = titulo(28), maxLines = 1, modifier = Modifier.padding(top = 10.dp))
        Text(nombre, style = cuerpo(12, A.Suave), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Una canción de un amigo en una lista: su portada, título, artista y algo a la derecha (veces, cuándo). */
@Composable
private fun FilaPista(p: Pista, estado: EstadoMusica, numero: Int? = null, derecha: String = "", alTocar: () -> Unit) {
    val local = remember(p.titulo, p.artista) { Amigos.local(p) }
    val suena = local != null && estado.cancion?.id == local.id
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable(onClick = alTocar).padding(horizontal = 4.dp, vertical = 7.dp),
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
        Encabezado("Lo que escuchan", "Tus amigos", Modifier.padding(bottom = 14.dp)) { nav.abrir(Pagina.Amigos) }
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

/** Lo que dice la fila «Amigos» de «Tú». */
@Composable
fun detalleAmigosTu(): Pair<String, Int> {
    val perfil by Amigos.perfil.collectAsState()
    val lista by Amigos.lista.collectAsState()
    if (perfil == null) return "Mira lo que escuchan tus amigos" to 0
    val ahora = lista.ahora()
    val pedidas = lista.pedidas.size
    val vivo = lista.amigos.firstOrNull { it.compartir && it.sonando?.vivo(ahora) == true }
    val texto = when {
        pedidas == 1 -> "${lista.pedidas.first().nombre} te quiere añadir"
        pedidas > 1 -> "$pedidas solicitudes nuevas"
        vivo != null -> "${vivo.nombre} escucha «${vivo.sonando!!.pista.titulo}»"
        lista.amigos.isEmpty() -> "Tu código: ${perfil!!.codigo} · pásaselo a tus amigos"
        lista.amigos.size == 1 -> "1 amigo"
        else -> "${lista.amigos.size} amigos"
    }
    return texto to pedidas
}
