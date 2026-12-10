// Lo que en el móvil hace Android y en el PC hace otra cosa. El código de Apolus que comparten los dos (comun/src) usa
// solo esto; el PC tiene un archivo con los mismos nombres (pc/src/.../plataforma/Plataforma.kt).
package com.nocheconfy.apolus.plataforma

import android.content.Context
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Build
import android.util.Size
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.Typeface
import com.nocheconfy.apolus.R
import com.nocheconfy.apolus.datos.Cancion
import com.nocheconfy.apolus.datos.uri
import java.io.File
import kotlin.math.PI

/** En el móvil, el Context de Android. */
typealias Contexto = Context

val LocalContexto: ProvidableCompositionLocal<Context> get() = LocalContext

/** Cómo se llama donde está tu música («en tu móvil»). */
object Dispositivo {
    /** el diseño de escritorio (barra lateral, barra de reproducción abajo) con la ventana ancha */
    const val escritorio = false
    const val nombre = "móvil"
}

object Reloj {
    fun ms(): Long = android.os.SystemClock.uptimeMillis()
}

/** El tamaño de la pantalla en dp (alto real: el de la vista, con lo que tapan las barras). */
@Composable
fun pantalla(): Pantalla {
    val c = LocalConfiguration.current
    val v = LocalView.current
    val real = with(LocalDensity.current) { v.height.toDp().value.toInt() }.takeIf { it > 0 } ?: c.screenHeightDp
    return Pantalla(c.screenWidthDp, c.screenHeightDp, real)
}

/** Que la pantalla no se apague mientras [si]. */
@Composable
fun MantenerEncendida(si: Boolean) {
    val v = LocalView.current
    DisposableEffect(si) {
        if (si) v.keepScreenOn = true
        onDispose { if (si) v.keepScreenOn = false }
    }
}

/** El botón (o gesto) de atrás. */
@Composable
fun Atras(enabled: Boolean = true, onBack: () -> Unit) = BackHandler(enabled, onBack)

/** Ajustes guardados en el móvil (SharedPreferences). */
class Cajon(private val p: SharedPreferences) {
    fun todo(): Map<String, Any?> = p.all
    fun texto(k: String, def: String): String = p.getString(k, def) ?: def
    fun si(k: String, def: Boolean): Boolean = p.getBoolean(k, def)
    fun poner(k: String, v: Any) {
        p.edit().apply {
            when (v) {
                is Boolean -> putBoolean(k, v)
                is Float -> putFloat(k, v)
                is Int -> putFloat(k, v.toFloat())
                is String -> putString(k, v)
            }
        }.apply()
    }
}

object Almacen {
    fun abrir(ctx: Contexto, nombre: String) = Cajon(ctx.applicationContext.getSharedPreferences(nombre, Context.MODE_PRIVATE))
}

/** En el móvil, el desenfoque de verdad llega con Android 12. */
val desenfoqueReal: Boolean get() = Build.VERSION.SDK_INT >= 31

/** Si va por Wi-Fi (o cable): para «letras solo con Wi-Fi». */
fun conWifi(ctx: Contexto): Boolean {
    val cm = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as android.net.ConnectivityManager
    val cap = cm.getNetworkCapabilities(cm.activeNetwork) ?: return false
    return cap.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI) ||
        cap.hasTransport(android.net.NetworkCapabilities.TRANSPORT_ETHERNET)
}

@OptIn(ExperimentalTextApi::class)
object Fuentes {
    val interTight = FontFamily(
        Font(R.font.intertight, FontWeight.Bold, variationSettings = FontVariation.Settings(FontVariation.weight(700))),
        Font(R.font.intertight, FontWeight.ExtraBold, variationSettings = FontVariation.Settings(FontVariation.weight(800))),
    )

    val inter = FontFamily(
        Font(R.font.inter, FontWeight.Normal, variationSettings = FontVariation.Settings(FontVariation.weight(400))),
        Font(R.font.inter, FontWeight.Medium, variationSettings = FontVariation.Settings(FontVariation.weight(500))),
        Font(R.font.inter, FontWeight.SemiBold, variationSettings = FontVariation.Settings(FontVariation.weight(600))),
        Font(R.font.inter, FontWeight.Bold, variationSettings = FontVariation.Settings(FontVariation.weight(700))),
        Font(R.font.inter, FontWeight.ExtraBold, variationSettings = FontVariation.Settings(FontVariation.weight(800))),
    )

    private val propias = HashMap<String, FontFamily>()

    /** El tipo de letra de la letra (Personalizar), con su grosor (las variables, al grosor exacto). */
    fun familia(clave: String, peso: Int): FontFamily = when {
        clave.startsWith(com.nocheconfy.apolus.datos.FuentesPropias.PREFIJO) -> synchronized(propias) {
            propias.getOrPut("$clave|$peso") {
                com.nocheconfy.apolus.datos.FuentesPropias.archivo(clave)?.let { f ->
                    runCatching { FontFamily(Font(f, FontWeight(peso), variationSettings = FontVariation.Settings(FontVariation.weight(peso)))) }.getOrNull()
                } ?: interTight
            }
        }
        else -> deLaApp(clave, peso)
    }

    /** Si un archivo es un tipo de letra que Android sabe usar. */
    fun valida(f: File): Boolean = runCatching { android.graphics.Typeface.Builder(f).build() != null }.getOrDefault(false)

    private fun deLaApp(clave: String, peso: Int): FontFamily = when (clave) {
        "inter" -> FontFamily(Font(R.font.inter, FontWeight(peso), variationSettings = FontVariation.Settings(FontVariation.weight(peso))))
        "unbounded" -> FontFamily(Font(if (peso <= 350) R.font.unbounded_light else if (peso <= 550) R.font.unbounded_medium else R.font.unbounded_semibold))
        "bricolage" -> FontFamily(Font(if (peso <= 450) R.font.bricolage_regular else if (peso <= 650) R.font.bricolage_semibold else R.font.bricolage_extrabold))
        "sistema" -> FontFamily.SansSerif
        "condensada" -> FontFamily(Typeface(android.graphics.Typeface.create("sans-serif-condensed", android.graphics.Typeface.NORMAL)))
        "serifa" -> FontFamily.Serif
        "mono" -> FontFamily.Monospace
        "manuscrita" -> FontFamily.Cursive
        "informal" -> FontFamily(Typeface(android.graphics.Typeface.create("casual", android.graphics.Typeface.NORMAL)))
        else -> FontFamily(Font(R.font.intertight, FontWeight(peso), variationSettings = FontVariation.Settings(FontVariation.weight(peso))))
    }
}

/** El selector de archivos de Android para añadir un tipo de letra: devuelve cómo abrirlo. */
@Composable
fun rememberElegirFuente(alElegir: (nombre: String, datos: ByteArray) -> Unit): () -> Unit {
    val ctx = LocalContext.current
    val lanzar = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val nombre = runCatching {
            ctx.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        }.getOrNull() ?: "Mi letra.ttf"
        val datos = runCatching { ctx.contentResolver.openInputStream(uri)?.use { it.readBytes() } }.getOrNull() ?: return@rememberLauncherForActivityResult
        alElegir(nombre, datos)
    }
    return { lanzar.launch(arrayOf("font/ttf", "font/otf", "font/sfnt", "application/x-font-ttf", "application/x-font-otf", "application/font-sfnt", "application/octet-stream", "*/*")) }
}

/**
 * El selector de archivos de Android para tus datos de Spotify (el .zip o sus .json; uno o varios): devuelve cómo
 * abrirlo. A [alElegir] le llega el nombre de cada uno y cómo leerlo (sin cargarlo entero en memoria).
 */
@Composable
fun rememberElegirArchivos(alElegir: (List<Pair<String, () -> java.io.InputStream>>) -> Unit): () -> Unit {
    val ctx = LocalContext.current
    val lanzar = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        alElegir(uris.map { uri ->
            val nombre = runCatching {
                ctx.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                    if (c.moveToFirst()) c.getString(0) else null
                }
            }.getOrNull() ?: uri.lastPathSegment.orEmpty()
            nombre to { ctx.contentResolver.openInputStream(uri) ?: throw java.io.IOException("No se puede abrir $nombre") }
        })
    }
    return { lanzar.launch(arrayOf("application/zip", "application/x-zip-compressed", "application/json", "application/octet-stream", "*/*")) }
}

/** Lo que tienes copiado (para «Pegar»), si es texto. */
fun textoCopiado(ctx: Contexto): String? = runCatching {
    val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
    cm.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(ctx)?.toString()?.takeIf { it.isNotBlank() }
}.getOrNull()

/** El dibujo del icono de Apolus elegido (sin su cuadrado). */
@Composable
fun IconoApolus(clave: String, modifier: Modifier = Modifier) {
    Image(painterResource(com.nocheconfy.apolus.ui.dibujoIcono(clave)), "Apolus", modifier)
}

/**
 * Los kbps de verdad. En un MP3 de tasa variable, Android lee solo la primera trama (sale «32 kbps» aunque sean 112):
 * ahí se calcula con lo que ocupa el audio (sin la etiqueta ID3 con la portada) y lo que dura.
 */
fun kbpsReales(ctx: Contexto, c: Cancion): Int = runCatching {
    if (c.formato == "MP3" && c.duracion > 0) {
        val total = ctx.contentResolver.openAssetFileDescriptor(c.uri, "r")?.use { it.length } ?: -1L
        val etiqueta = ctx.contentResolver.openInputStream(c.uri)?.use { e ->
            val h = ByteArray(10)
            if (e.read(h) == 10 && h[0] == 'I'.code.toByte() && h[1] == 'D'.code.toByte() && h[2] == '3'.code.toByte())
                10L + ((h[6].toInt() and 0x7f) shl 21 or ((h[7].toInt() and 0x7f) shl 14) or ((h[8].toInt() and 0x7f) shl 7) or (h[9].toInt() and 0x7f))
            else 0L
        } ?: 0L
        if (total > etiqueta) return@runCatching ((total - etiqueta) * 8 / c.duracion).toInt()
    }
    val r = android.media.MediaMetadataRetriever()
    try {
        r.setDataSource(ctx, c.uri)
        r.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_BITRATE)?.toIntOrNull()?.div(1000)
    } finally { r.release() }
}.getOrNull() ?: c.kbps

/** Leer y preparar imágenes (las portadas). */
object Imagenes {
    /** Una imagen guardada, recortada al cuadrado del centro y como mucho de [lado] píxeles. */
    fun deArchivo(f: File, lado: Int): ImageBitmap? = cuadrada(BitmapFactory.decodeFile(f.path), lado)

    fun deBytes(b: ByteArray, lado: Int): ImageBitmap? = cuadrada(BitmapFactory.decodeByteArray(b, 0, b.size), lado)

    /** La portada que lleva dentro una canción del móvil (la que enseña Android). */
    fun deCancion(ctx: Contexto, c: Cancion, lado: Int): ImageBitmap? =
        ctx.contentResolver.loadThumbnail(c.uri, Size(lado, lado), null).asImageBitmap()

    /** La misma imagen reducida a [lado]×[lado] (para sacarle los colores). */
    fun escalar(img: ImageBitmap, lado: Int): ImageBitmap =
        Bitmap.createScaledBitmap(img.asAndroidBitmap(), lado, lado, true).asImageBitmap()

    private fun cuadrada(b: Bitmap?, t: Int): ImageBitmap? {
        b ?: return null
        val lado = minOf(b.width, b.height)
        val recorte = if (b.width == b.height) b else Bitmap.createBitmap(b, (b.width - lado) / 2, (b.height - lado) / 2, lado, lado)
        return (if (lado > t) Bitmap.createScaledBitmap(recorte, t, t, true) else recorte).asImageBitmap()
    }
}

/** El texto de la etiqueta del vinilo escrito en círculo alrededor de la portada, repetido hasta dar la vuelta entera. */
@Composable
fun AnilloEtiqueta(texto: String, modifier: Modifier) {
    val ctx = LocalContext.current
    val pincel = remember {
        android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            typeface = fuenteInter(ctx, 500)
            color = 0xA6FFFFFF.toInt()
        }
    }
    val camino = remember { android.graphics.Path() }
    Canvas(modifier) {
        val r = size.minDimension / 2
        val radio = r * 0.66f
        val vuelta = (2 * PI * radio).toFloat()
        var tam = r * 0.08f
        pincel.textSize = tam
        pincel.letterSpacing = 0.22f
        var base = texto.uppercase()
        var unidad = "$base  ·  "
        var ancho = pincel.measureText(unidad)
        if (ancho > vuelta) {
            tam = maxOf(r * 0.05f, tam * vuelta / ancho * 0.98f)
            pincel.textSize = tam
            while (pincel.measureText("$base…  ·  ") > vuelta && base.length > 4) base = base.dropLast(1)
            unidad = if (base.length < texto.length) "${base.trimEnd()}…  ·  " else "$base  ·  "
            ancho = pincel.measureText(unidad)
        }
        val veces = (vuelta / ancho).toInt().coerceAtLeast(1)
        val todo = unidad.repeat(veces)
        val sobra = vuelta - pincel.measureText(todo)
        if (sobra > 0) pincel.letterSpacing += sobra / todo.length / tam
        camino.reset()
        camino.addCircle(center.x, center.y, radio, android.graphics.Path.Direction.CW)
        drawIntoCanvas { it.nativeCanvas.drawTextOnPath(todo, camino, 0f, 0f, pincel) }
    }
}

private fun fuenteInter(ctx: Context, peso: Int): android.graphics.Typeface = runCatching {
    val f = android.graphics.fonts.Font.Builder(ctx.resources, R.font.inter).setWeight(peso).setFontVariationSettings("'wght' $peso").build()
    android.graphics.Typeface.CustomFallbackBuilder(android.graphics.fonts.FontFamily.Builder(f).build()).build()
}.getOrDefault(android.graphics.Typeface.DEFAULT)

/** Si el sistema pide menos movimiento (Opciones de desarrollador › Escala de animación a 0, o Quitar animaciones). */
@Composable
fun menosMovimiento(): Boolean {
    val ctx = LocalContext.current
    return remember {
        runCatching {
            android.provider.Settings.Global.getFloat(ctx.contentResolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
        }.getOrDefault(false)
    }
}
