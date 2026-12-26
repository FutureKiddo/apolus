// Las cabeceras de las páginas de canciones (0.17, lo que elegiste de las variaciones):
//  · Las listas como en «Gigante», algo más pequeñas: el banner arriba y, encima de su parte de abajo, el icono de la
//    lista, lo que es y su nombre en grande. Banner e icono se pueden cambiar (una foto tuya, la carátula de Spotify o
//    un dibujo con su color).
//  · Los álbumes y los artistas como en «Color de portada»: lo de arriba se tiñe del color de su carátula (o de su
//    foto) y los botones también llevan ese color.
package com.nocheconfy.apolus.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.nocheconfy.apolus.datos.AspectoListas
import com.nocheconfy.apolus.datos.Cancion
import com.nocheconfy.apolus.datos.EnRed
import com.nocheconfy.apolus.datos.Portadas
import com.nocheconfy.apolus.plataforma.Imagenes
import com.nocheconfy.apolus.plataforma.LocalContexto
import com.nocheconfy.apolus.plataforma.rememberElegirFoto
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

// ---------------------------------------------------------------- qué es cada página

/** Lo que es una página de canciones: cambia su cabecera. */
enum class ClaseLista { Lista, Album, Artista }

/** La clave con la que se guarda el aspecto de una lista (las tuyas y las de Apolus); null si no se puede cambiar. */
fun claveDe(p: Pagina.Lista): String? = p.mezcla ?: claveApolus(p.titulo)

/** Las listas de Apolus (las de Inicio y la barra del PC), por su nombre. */
fun claveApolus(titulo: String): String? = when (titulo) {
    "Musas" -> "musas"
    "Eco" -> "eco"
    "Olimpo" -> "olimpo"
    "Recién llegadas" -> "recientes"
    "De cabecera" -> "cabecera"
    EnRed.CARPETA -> "internet"
    else -> null
}

/** El dibujo de siempre de cada lista de Apolus (si no le has puesto otro). */
fun dibujoApolus(clave: String?): Pair<ImageVector, Color>? = when (clave) {
    "musas" -> Ic.Corazon to Color(0xFFE5486A)
    "eco" -> Ic.Historial to Color(0xFF8E6CF0)
    "olimpo" -> Ic.Barras to Color(0xFFF5A524)
    "recientes" -> Ic.Nota to Color(0xFF2DD4BF)
    "cabecera" -> Ic.Estrella to Color(0xFF2F78C4)
    "internet" -> Ic.Descargar to Color(0xFF34D399)
    else -> null
}

/** Un cuadro de color con su dibujo (el icono de siempre de las listas de Apolus). */
@Composable
fun MosaicoLista(icono: ImageVector, color: Color, modifier: Modifier, forma: Shape) {
    androidx.compose.foundation.layout.BoxWithConstraints(
        modifier.clip(forma).background(Brush.linearGradient(listOf(color, lerp(color, Color.Black, 0.55f)))),
        contentAlignment = Alignment.Center,
    ) { Icon(icono, null, Modifier.size(minOf(maxWidth, maxHeight) * 0.46f), tint = Color.White) }
}

fun claseDe(p: Pagina.Lista): ClaseLista = when {
    claveDe(p) != null -> ClaseLista.Lista
    p.circular || p.kicker == "Artista" -> ClaseLista.Artista
    p.kicker != "Carpeta" && p.canciones.isNotEmpty() && p.canciones.all { it.albumId == p.canciones[0].albumId } -> ClaseLista.Album
    else -> ClaseLista.Lista
}

/** El color de [tinte] puesto sobre [fondo] (para que una foto se funda con la página teñida, sin costura). */
fun tinteSobre(tinte: Color, fondo: Color, cuanto: Float = 0.5f): Color = lerp(fondo, lerp(tinte, Color.Black, 0.12f), cuanto)

// ---------------------------------------------------------------- imágenes de las listas

/** El color de una imagen guardada como en [AspectoListas] («url:…» o «archivo:…»), o de una dirección de internet. */
@Composable
fun rememberTinteImagen(valor: String?, reserva: Color = Color(0xFF3A3A40)): State<Color> {
    val ctx = LocalContexto.current
    val crudo by produceState<Color?>(null, valor) {
        value = when {
            valor == null -> null
            valor.startsWith("archivo:") -> Portadas.colorDeArchivo(File(valor.removePrefix("archivo:")))?.let { Color(it) }
            valor.startsWith("dibujo:") -> colorDibujo(valor)
            else -> Portadas.colorDeUrl(ctx, valor.removePrefix("url:"))?.let { Color(it) }
        }
    }
    return animateColorAsState(crudo ?: reserva, tween(800, easing = Cruce), label = "tinteImagen")
}

/** Las fotos de las listas ya abiertas (para no leerlas otra vez del disco al volver). */
private object FotosListas {
    private val mapa = object : LinkedHashMap<String, ImageBitmap>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ImageBitmap>?) = size > 16
    }

    fun enMemoria(ruta: String): ImageBitmap? = synchronized(mapa) { mapa[ruta] }

    fun cargar(ruta: String): ImageBitmap? {
        enMemoria(ruta)?.let { return it }
        val img = Imagenes.ancha(File(ruta), 1600) ?: return null
        synchronized(mapa) { mapa[ruta] = img }
        return img
    }
}

/** Una imagen de [AspectoListas]: una foto tuya, la carátula de Spotify o un dibujo con su color. */
@Composable
fun ImagenAspecto(valor: String, modifier: Modifier, forma: Shape = RectangleShape, lado: Int = 640) {
    when {
        valor.startsWith("url:") -> PortadaUrl(valor.removePrefix("url:"), modifier, lado = lado, forma = forma, semilla = valor.hashCode().toLong())
        valor.startsWith("archivo:") -> {
            val ruta = valor.removePrefix("archivo:")
            val img by produceState(FotosListas.enMemoria(ruta), ruta) { value = withContext(Dispatchers.IO) { FotosListas.cargar(ruta) } }
            Box(modifier.clip(forma).background(A.VidrioFuerte)) {
                img?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
            }
        }
        else -> DibujoLista(valor, modifier, forma)
    }
}

/** Los dibujos que se pueden poner de icono a una lista, y sus colores. */
val DIBUJOS: List<Pair<String, ImageVector>> = listOf(
    "luna" to Ic.Luna, "sol" to Ic.Brillo, "rayo" to Ic.Rayo, "corazon" to Ic.Corazon, "nota" to Ic.Nota, "disco" to Ic.Disco,
    "libro" to Ic.Libro, "estrella" to Ic.Estrella, "llama" to Ic.Llama, "pesa" to Ic.Pesa, "ola" to Ic.Ola, "cascos" to Ic.Auriculares,
)
val COLORES_DIBUJO: List<Color> = listOf(
    Color(0xFF6D4FD1), Color(0xFF2F78C4), Color(0xFF2FAE86), Color(0xFFE5486A), Color(0xFFF5A524), Color(0xFFE9C46A),
    Color(0xFF3A3F8F), Color(0xFF8D8A84),
)

private fun colorDibujo(valor: String): Color =
    valor.split(':').getOrNull(2)?.toLongOrNull(16)?.let { Color(it.toInt()) } ?: COLORES_DIBUJO[0]

fun valorDibujo(nombre: String, color: Color): String = "dibujo:$nombre:" + (color.value shr 32).toString(16)

@Composable
private fun DibujoLista(valor: String, modifier: Modifier, forma: Shape) {
    val nombre = valor.split(':').getOrNull(1)
    val color = colorDibujo(valor)
    val icono = DIBUJOS.firstOrNull { it.first == nombre }?.second ?: Ic.Nota
    androidx.compose.foundation.layout.BoxWithConstraints(
        modifier.clip(forma).background(Brush.linearGradient(listOf(lerp(color, Color.White, 0.12f), lerp(color, Color.Black, 0.5f)))),
        contentAlignment = Alignment.Center,
    ) { Icon(icono, null, Modifier.size(minOf(maxWidth, maxHeight) * 0.46f), tint = Color.White) }
}

/** El icono de la lista [clave] si le has puesto uno; si no, [defecto] (el mosaico de sus portadas, su carátula…). */
@Composable
fun IconoLista(clave: String?, modifier: Modifier, forma: Shape, defecto: @Composable (Modifier) -> Unit) {
    val datos by AspectoListas.datos.collectAsState()
    val icono = clave?.let { datos[it]?.icono }
    if (icono != null) ImagenAspecto(icono, modifier, forma, lado = 320) else defecto(modifier)
}

// ---------------------------------------------------------------- la cabecera de una lista («sobre»)

/**
 * La cabecera de una lista: el banner (el tuyo o, si no, el color de sus canciones moviéndose) con el icono, lo que es y
 * su nombre encima de su parte de abajo. [ancha]: la del PC (más alta y con el icono más grande).
 */
@Composable
fun CabeceraSobre(
    clave: String?, kicker: String, titulo: String, detalle: String, muestra: Cancion?, nav: Navegacion, ancha: Boolean,
    icono: @Composable (Modifier) -> Unit, alEditar: (() -> Unit)?,
    /** el banner de una lista que no es tuya (la de un amigo) */
    bannerPropio: String? = null,
    /** de dónde sacar el color si no hay banner ni [muestra] («dibujo:…» o «url:…») */
    tinteDe: String? = null,
) {
    val datos by AspectoListas.datos.collectAsState()
    val banner = bannerPropio ?: clave?.let { datos[it]?.banner }
    val tinteCancion by rememberTinte(muestra, Color(0xFF4A4A52))
    val deImagen = banner ?: tinteDe.takeIf { muestra == null }
    val tinteBanner by rememberTinteImagen(deImagen)
    val color = if (deImagen != null) tinteBanner else tinteCancion
    val alto = if (ancha) 300.dp else 236.dp
    val lado = if (ancha) 136.dp else 64.dp
    // el tono de la lista: el banner (o su color) se funde en él y él sigue bajando, largo, por detrás de los botones
    val tono = tonoPagina(color)
    Box(Modifier.fillMaxWidth().height(alto).veloPagina(tono, extra = if (ancha) 280.dp else 250.dp, desde = alto)) {
        if (banner != null) ImagenAspecto(banner, Modifier.fillMaxSize(), RectangleShape, lado = 1280)
        else {
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(lerp(tono, Color.White, 0.08f), tono))))
            Aura(color, Modifier.fillMaxSize(), fuerza = 0.9f)
        }
        // arriba, sombra para los botones; abajo, el tono (sin costura con el velo de debajo)
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(
            0f to Color.Black.copy(alpha = 0.32f), 0.3f to Color.Transparent, 0.42f to Color.Transparent,
            0.72f to tono.copy(alpha = 0.62f), 1f to tono,
        )))
        Row(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = if (ancha) 24.dp else 16.dp, vertical = if (ancha) 16.dp else 12.dp),
            verticalAlignment = Alignment.CenterVertically) {
            if (nav.pila.isNotEmpty()) BotonIcono(Ic.Atras, "Volver", tam = if (ancha) 36.dp else 42.dp, iconoTam = if (ancha) 17.dp else 20.dp,
                fondo = Color.Black.copy(alpha = 0.35f)) { nav.pila.removeAt(nav.pila.lastIndex) }
            Spacer(Modifier.weight(1f))
            if (alEditar != null) Row(
                Modifier.clip(CircleShape).background(Color.Black.copy(alpha = 0.4f)).clickable(onClick = alEditar)
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                Icon(Ic.Camara, null, Modifier.size(16.dp), tint = Color.White)
                Text("Cambiar banner", style = cuerpo(13, Color.White, FontWeight.SemiBold))
            }
        }
        Row(
            Modifier.align(Alignment.BottomStart).padding(start = if (ancha) 28.dp else 18.dp, end = 18.dp, bottom = if (ancha) 22.dp else 16.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            Box {
                icono(Modifier.size(lado).shadow(if (ancha) 26.dp else 14.dp, esquinas(if (ancha) 14 else 12)).border(
                    if (ancha) 0.dp else 3.dp, Color.Black, esquinas(12)))
                if (alEditar != null) Box(
                    Modifier.align(Alignment.BottomEnd).offset(6.dp, 6.dp).size(if (ancha) 34.dp else 28.dp).clip(CircleShape)
                        .background(A.Acento).border(3.dp, Color.Black, CircleShape).clickable(onClick = alEditar),
                    contentAlignment = Alignment.Center,
                ) { Icon(Ic.Pincel, "Cambiar el icono", Modifier.size(if (ancha) 16.dp else 13.dp), tint = A.SobreAcento) }
            }
            Column(Modifier.padding(start = if (ancha) 24.dp else 16.dp)) {
                Text(kicker, style = cuerpo(if (ancha) 14 else 13, Color(0xFFE6E6EA), FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
                val tam = if (ancha) (if (titulo.length <= 14) 64 else if (titulo.length <= 26) 46 else 34)
                          else (if (titulo.length <= 10) 40 else if (titulo.length <= 18) 32 else 26)
                Text(titulo, style = titulo(tam), maxLines = 2, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.marcaTitulo(LocalMarcaTitulo.current))
                if (ancha) Text(detalle, style = cuerpo(14, A.Suave), maxLines = 1, modifier = Modifier.padding(top = 6.dp))
            }
        }
    }
    if (!ancha) Text(detalle, style = cuerpo(13, A.Suave), maxLines = 2, overflow = TextOverflow.Ellipsis,
        modifier = Modifier.padding(start = 18.dp, end = 18.dp, top = 10.dp))
}

// ---------------------------------------------------------------- álbum y artista («Color de portada»)

/**
 * La cabecera de un álbum o un artista en el móvil: arriba se tiñe del color de su carátula, con la carátula (o la foto
 * del artista, redonda) en el centro, el nombre y lo demás debajo.
 */
@Composable
fun CabeceraTenida(
    tinte: Color, kicker: String, titulo: String, detalle: String, nav: Navegacion, redonda: Boolean,
    imagen: @Composable (Modifier) -> Unit, artista: String? = null, alArtista: (() -> Unit)? = null,
) {
    // el color de la carátula, largo: pasa por detrás del nombre, los botones y las primeras canciones
    Box(Modifier.fillMaxWidth().veloPagina(tonoPagina(tinte), extra = 210.dp)) {
        Column(Modifier.fillMaxWidth().statusBarsPadding().padding(top = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                if (nav.pila.isNotEmpty()) BotonIcono(Ic.Atras, "Volver", fondo = Color.Black.copy(alpha = 0.28f)) { nav.pila.removeAt(nav.pila.lastIndex) }
            }
            imagen(Modifier.padding(top = 6.dp).size(if (redonda) 196.dp else 236.dp)
                .shadow(30.dp, if (redonda) CircleShape else esquinas(20), ambientColor = Color.Black, spotColor = Color.Black))
            Text(kicker.uppercase(), style = cuerpo(12, Color(0xFFE6E6EA), FontWeight.Bold), letterSpacing = androidx.compose.ui.unit.TextUnit(2.5f, androidx.compose.ui.unit.TextUnitType.Sp),
                modifier = Modifier.padding(top = 18.dp))
            Text(titulo, style = titulo(if (titulo.length <= 14) 32 else 26), textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp).marcaTitulo(LocalMarcaTitulo.current))
            if (artista != null) Text(
                artista, style = cuerpo(15, A.Texto, FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 24.dp).clip(CircleShape)
                    .then(if (alArtista != null) Modifier.clickable(onClick = alArtista) else Modifier).padding(horizontal = 8.dp, vertical = 2.dp),
            )
            Text(detalle, style = cuerpo(13, A.Suave), textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 24.dp).padding(top = 2.dp))
        }
    }
}

/** Los botones de debajo de una cabecera: a la izquierda lo de la lista, a la derecha aleatorio y el play grande. */
@Composable
fun AccionesPagina(alReproducir: () -> Unit, alMezclar: () -> Unit, modifier: Modifier = Modifier, izquierda: @Composable () -> Unit = {}) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        izquierda()
        Spacer(Modifier.weight(1f))
        BotonIcono(Ic.Aleatorio, "Aleatorio", tam = 46.dp, iconoTam = 22.dp, fondo = Color.Transparent, color = A.Texto, alTocar = alMezclar)
        BotonPlay(false, 56.dp, alTocar = alReproducir)
    }
}

// ---------------------------------------------------------------- cambiar banner e icono

/** La ventanita para cambiar el banner y el icono de la lista [clave]. */
@Composable
fun EditorLista(clave: String, titulo: String, muestra: @Composable (Modifier) -> Unit, alCerrar: () -> Unit) {
    Dialog(onDismissRequest = alCerrar) { ContenidoEditorLista(clave, titulo, muestra, alCerrar) }
}

/** Lo de dentro de [EditorLista] (aparte, para poder verlo en las capturas de prueba, donde no salen los diálogos). */
@Composable
fun ContenidoEditorLista(clave: String, titulo: String, muestra: @Composable (Modifier) -> Unit, alCerrar: () -> Unit) {
    val datos by AspectoListas.datos.collectAsState()
    val a = datos[clave] ?: AspectoListas.Aspecto()
    val alcance = rememberCoroutineScope()
    var guardando by remember { mutableStateOf(false) }
    val elegirBanner = rememberElegirFoto { img ->
        guardando = true
        alcance.launch {
            val v = withContext(Dispatchers.Default) { AspectoListas.guardarFoto(clave, "banner", Imagenes.jpeg(img, 1600)) }
            if (v != null) AspectoListas.poner(clave, (AspectoListas.de(clave) ?: AspectoListas.Aspecto()).copy(banner = v))
            guardando = false
        }
    }
    val elegirIcono = rememberElegirFoto { img ->
        guardando = true
        alcance.launch {
            val v = withContext(Dispatchers.Default) {
                val lado = minOf(img.width, img.height).toFloat()
                AspectoListas.guardarFoto(clave, "icono", Imagenes.jpegCuadrado(img, (img.width - lado) / 2f, (img.height - lado) / 2f, lado, 512))
            }
            if (v != null) AspectoListas.poner(clave, (AspectoListas.de(clave) ?: AspectoListas.Aspecto()).copy(icono = v))
            guardando = false
        }
    }
    val dibujoActual = a.icono?.takeIf { it.startsWith("dibujo:") }
    var color by remember { mutableStateOf(dibujoActual?.let { colorDibujo(it) } ?: COLORES_DIBUJO[0]) }
    run {
        Column(
            Modifier.widthIn(max = 460.dp).fillMaxWidth().clip(RoundedCornerShape(30.dp)).background(Color(0xFF1E1E21))
                .verticalScroll(rememberScrollState()).padding(22.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text("Personalizar «$titulo»", style = titulo(22), maxLines = 2, overflow = TextOverflow.Ellipsis)
            // el banner
            Text("Banner", style = cuerpo(13, A.Rotulo, FontWeight.SemiBold))
            Box(Modifier.fillMaxWidth().aspectRatio(3.2f).clip(RoundedCornerShape(18.dp)).background(A.Vidrio)) {
                if (a.banner != null) ImagenAspecto(a.banner, Modifier.fillMaxSize(), RectangleShape, lado = 960)
                else Text("Sin banner: el color de sus canciones", style = cuerpo(13, A.Tenue), modifier = Modifier.align(Alignment.Center))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                BotonPastilla("Elegir foto", Ic.Camara) { if (!guardando) elegirBanner() }
                if (a.banner != null) BotonPastilla("Quitar", blanco = false) { AspectoListas.poner(clave, a.copy(banner = null)) }
            }
            // el icono
            Text("Icono", style = cuerpo(13, A.Rotulo, FontWeight.SemiBold), modifier = Modifier.padding(top = 4.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(76.dp)) {
                    if (a.icono != null) ImagenAspecto(a.icono, Modifier.fillMaxSize(), esquinas(14), lado = 320) else muestra(Modifier.fillMaxSize().clip(esquinas(14)))
                }
                Column(Modifier.padding(start = 14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    BotonPastilla("Elegir foto", Ic.Camara, blanco = false) { if (!guardando) elegirIcono() }
                    if (a.icono != null) Text("Quitar el icono", style = cuerpo(13, A.Suave, FontWeight.SemiBold),
                        modifier = Modifier.clip(CircleShape).clickable { AspectoListas.poner(clave, a.copy(icono = null)) }.padding(horizontal = 8.dp, vertical = 4.dp))
                }
            }
            Text("O un dibujo con su color:", style = cuerpo(13, A.Suave))
            for (fila in DIBUJOS.chunked(6)) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                for ((nombre, ic) in fila) {
                    val v = valorDibujo(nombre, color)
                    val si = a.icono?.split(':')?.getOrNull(1) == nombre && a.icono.startsWith("dibujo:")
                    Box(
                        Modifier.size(46.dp).clip(CircleShape).background(if (si) color else A.VidrioFuerte)
                            .clickable { AspectoListas.poner(clave, a.copy(icono = v)) },
                        contentAlignment = Alignment.Center,
                    ) { Icon(ic, nombre, Modifier.size(21.dp), tint = Color.White) }
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                for (c in COLORES_DIBUJO) {
                    val si = c == color
                    Box(
                        Modifier.size(32.dp).border(if (si) 2.dp else 0.dp, if (si) Color.White else Color.Transparent, CircleShape).padding(4.dp)
                            .clip(CircleShape).background(c).clickable {
                                color = c
                                // si ya lleva un dibujo, cambia de color al momento
                                val d = a.icono?.takeIf { it.startsWith("dibujo:") }?.split(':')?.getOrNull(1)
                                if (d != null) AspectoListas.poner(clave, a.copy(icono = valorDibujo(d, c)))
                            },
                    )
                }
            }
            Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.End) {
                BotonPastilla(if (guardando) "Guardando…" else "Hecho") { alCerrar() }
            }
        }
    }
}
