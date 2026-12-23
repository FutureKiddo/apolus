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
import kotlinx.coroutines.launch
import kotlin.math.PI

/** En el móvil, el Context de Android. */
typealias Contexto = Context

val LocalContexto: ProvidableCompositionLocal<Context> get() = LocalContext

/** Cómo se llama donde está tu música («en tu móvil»). */
object Dispositivo {
    /** el diseño de escritorio (barra lateral, barra de reproducción abajo) con la ventana ancha */
    const val escritorio = false
    /** «móvil» o, en una tablet (pantalla de 600 dp o más por su lado corto), «tablet». */
    val nombre: String by lazy {
        if (android.content.res.Resources.getSystem().configuration.smallestScreenWidthDp >= 600) "tablet" else "móvil"
    }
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

/**
 * Pantalla completa (el reproductor en la tablet): mientras [si], sin la barra de estado ni la de abajo; deslizando
 * desde el borde salen un momento.
 */
@Composable
fun SinBarras(si: Boolean) {
    val v = LocalView.current
    DisposableEffect(si) {
        var c: Context = v.context
        while (c !is android.app.Activity && c is android.content.ContextWrapper) c = c.baseContext
        val ventana = (c as? android.app.Activity)?.window
        val mando = ventana?.let { androidx.core.view.WindowCompat.getInsetsController(it, v) }
        if (si && mando != null) {
            mando.systemBarsBehavior = androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            mando.hide(androidx.core.view.WindowInsetsCompat.Type.systemBars())
        }
        onDispose { if (si) mando?.show(androidx.core.view.WindowInsetsCompat.Type.systemBars()) }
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

/** Comparte un texto (tu código de amigo) con la hoja de compartir. False si no se ha podido (entonces se copia). */
fun compartirTexto(ctx: Contexto, texto: String): Boolean = runCatching {
    val i = android.content.Intent(android.content.Intent.ACTION_SEND).setType("text/plain").putExtra(android.content.Intent.EXTRA_TEXT, texto)
    ctx.startActivity(android.content.Intent.createChooser(i, null).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
    true
}.getOrDefault(false)

/**
 * Guarda una imagen PNG en tu galería (Imágenes › Apolus) y, con [compartir], abre la hoja de compartir con ella.
 * Devuelve dónde ha quedado («En tu galería, en Apolus») o null si no se ha podido.
 */
fun guardarImagen(ctx: Contexto, png: ByteArray, nombre: String, compartir: Boolean): String? = runCatching {
    val valores = android.content.ContentValues().apply {
        put(android.provider.MediaStore.Images.Media.DISPLAY_NAME, "$nombre.png")
        put(android.provider.MediaStore.Images.Media.MIME_TYPE, "image/png")
        put(android.provider.MediaStore.Images.Media.RELATIVE_PATH, android.os.Environment.DIRECTORY_PICTURES + "/Apolus")
        put(android.provider.MediaStore.Images.Media.IS_PENDING, 1)
    }
    val r = ctx.contentResolver
    val uri = r.insert(android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI, valores) ?: return null
    r.openOutputStream(uri)?.use { it.write(png) } ?: return null
    r.update(uri, android.content.ContentValues().apply { put(android.provider.MediaStore.Images.Media.IS_PENDING, 0) }, null, null)
    if (compartir) {
        val i = android.content.Intent(android.content.Intent.ACTION_SEND).setType("image/png")
            .putExtra(android.content.Intent.EXTRA_STREAM, uri).addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
        ctx.startActivity(android.content.Intent.createChooser(i, null).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
    }
    "En tu galería, en Apolus"
}.getOrNull()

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

/** El selector de fotos de Android, varias a la vez (las capturas de una lista, para «Traer listas › Desde capturas»). */
@Composable
fun rememberElegirImagenes(alElegir: (List<Pair<String, () -> java.io.InputStream>>) -> Unit): () -> Unit {
    val ctx = LocalContext.current
    val accion = androidx.compose.runtime.rememberUpdatedState(alElegir)
    val lanzar = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.PickMultipleVisualMedia()) { uris ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        accion.value(uris.mapIndexed { i, uri ->
            "Captura ${i + 1}" to { ctx.contentResolver.openInputStream(uri) ?: throw java.io.IOException("No se puede abrir la captura ${i + 1}") }
        })
    }
    return {
        lanzar.launch(androidx.activity.result.PickVisualMediaRequest(androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia.ImageOnly))
    }
}

/**
 * El texto de una captura, con su sitio (para «Desde capturas»): lo lee ML Kit en el móvil, sin internet. Las capturas
 * largas (las que bajan solas) se leen por trozos; las líneas se parten donde hay un hueco grande entre palabras.
 */
suspend fun leerTexto(ctx: Contexto, imagen: ByteArray): com.nocheconfy.apolus.datos.Traer.Captura =
    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
        val medidas = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(imagen, 0, imagen.size, medidas)
        val w = medidas.outWidth
        val h = medidas.outHeight
        if (w <= 0 || h <= 0) throw java.io.IOException("Eso no es una imagen")
        // una captura del PC en 4K: a la mitad (sobra para leerla)
        val muestra = if (w > 2200) 2 else 1
        val decodificador = if (Build.VERSION.SDK_INT >= 31) android.graphics.BitmapRegionDecoder.newInstance(imagen, 0, imagen.size)
        else @Suppress("DEPRECATION") android.graphics.BitmapRegionDecoder.newInstance(imagen, 0, imagen.size, false)
            ?: throw java.io.IOException("No se puede abrir esa imagen")
        val lector = com.google.mlkit.vision.text.TextRecognition.getClient(com.google.mlkit.vision.text.latin.TextRecognizerOptions.DEFAULT_OPTIONS)
        val trozos = ArrayList<com.nocheconfy.apolus.datos.Traer.Linea>()
        val trozo = 2600
        val solape = 240
        try {
            var y0 = 0
            while (y0 < h) {
                val alto = minOf(trozo, h - y0)
                val bmp = decodificador.decodeRegion(android.graphics.Rect(0, y0, w, y0 + alto), BitmapFactory.Options().apply { inSampleSize = muestra })
                    ?: throw java.io.IOException("No se puede abrir esa imagen")
                val res = try {
                    // la primera vez, Google Play puede estar aún bajando el lector: se espera un poco (como mucho ~30 s)
                    var intento = 0
                    var leido: com.google.mlkit.vision.text.Text? = null
                    while (leido == null) {
                        val r = runCatching {
                            kotlinx.coroutines.suspendCancellableCoroutine<com.google.mlkit.vision.text.Text> { sigue ->
                                lector.process(com.google.mlkit.vision.common.InputImage.fromBitmap(bmp, 0))
                                    .addOnSuccessListener { sigue.resumeWith(Result.success(it)) }
                                    .addOnFailureListener { sigue.resumeWith(Result.failure(it)) }
                            }
                        }
                        val fallo = r.exceptionOrNull()
                        if (fallo == null) { leido = r.getOrThrow(); break }
                        val bajando = fallo is com.google.mlkit.common.MlKitException && fallo.errorCode == com.google.mlkit.common.MlKitException.UNAVAILABLE
                        if (fallo is kotlinx.coroutines.CancellationException) throw fallo
                        if (!bajando) throw java.io.IOException(fallo.message ?: "No he podido leer esa captura", fallo)
                        if (++intento > 10) throw java.io.IOException("El lector de texto aún se está bajando (lo baja Google Play). Prueba en un minuto", fallo)
                        kotlinx.coroutines.delay(3000)
                    }
                    leido!!
                } finally {
                    bmp.recycle()
                }
                val primero = y0 == 0
                val ultimo = y0 + alto >= h
                val desde = if (primero) 0f else solape / 2f
                val hasta = if (ultimo) alto.toFloat() else alto - solape / 2f
                for (bloque in res.textBlocks) for (linea in bloque.lines) {
                    for (p in partirLinea(linea)) {
                        val cy = (p.y + p.alto / 2) * muestra
                        if (cy < desde || cy >= hasta) continue
                        trozos += com.nocheconfy.apolus.datos.Traer.Linea(p.texto, p.x * muestra, p.y * muestra + y0, p.ancho * muestra, p.alto * muestra)
                    }
                }
                if (ultimo) break
                y0 += trozo - solape
            }
        } finally {
            lector.close()
            decodificador.recycle()
        }
        com.nocheconfy.apolus.datos.Traer.Captura.dePixeles(w, h, trozos)
    }

/**
 * Pide a Google Play el lector de texto de ML Kit (si aún no lo tiene), al abrir «Desde capturas»: así, cuando elijas
 * las capturas, ya está. Sin Google Play, nada (al leer se dirá).
 */
fun prepararLector(ctx: Contexto) {
    runCatching {
        val lector = com.google.mlkit.vision.text.TextRecognition.getClient(com.google.mlkit.vision.text.latin.TextRecognizerOptions.DEFAULT_OPTIONS)
        com.google.android.gms.common.moduleinstall.ModuleInstall.getClient(ctx)
            .installModules(com.google.android.gms.common.moduleinstall.ModuleInstallRequest.newBuilder().addApi(lector).build())
            .addOnCompleteListener { lector.close() }
    }
}

/** Una línea de ML Kit, partida donde entre dos palabras hay un hueco de casi dos letras de alto (título | duración). */
private fun partirLinea(l: com.google.mlkit.vision.text.Text.Line): List<com.nocheconfy.apolus.datos.Traer.Linea> {
    val palabras = l.elements.filter { it.boundingBox != null }.sortedBy { it.boundingBox!!.left }
    val caja = l.boundingBox
    if (palabras.isEmpty()) return if (caja == null) emptyList()
    else listOf(com.nocheconfy.apolus.datos.Traer.Linea(l.text, caja.left.toFloat(), caja.top.toFloat(), caja.width().toFloat(), caja.height().toFloat()))
    val alto = palabras.map { it.boundingBox!!.height() }.sorted()[palabras.size / 2]
    val salida = ArrayList<com.nocheconfy.apolus.datos.Traer.Linea>()
    var grupo = arrayListOf(palabras[0])
    fun cerrar() {
        val x0 = grupo.minOf { it.boundingBox!!.left }
        val y0 = grupo.minOf { it.boundingBox!!.top }
        val x1 = grupo.maxOf { it.boundingBox!!.right }
        val y1 = grupo.maxOf { it.boundingBox!!.bottom }
        salida += com.nocheconfy.apolus.datos.Traer.Linea(grupo.joinToString(" ") { it.text }, x0.toFloat(), y0.toFloat(), (x1 - x0).toFloat(), (y1 - y0).toFloat())
    }
    for (i in 1 until palabras.size) {
        if (palabras[i].boundingBox!!.left - palabras[i - 1].boundingBox!!.right > alto * 1.8f) {
            cerrar()
            grupo = arrayListOf(palabras[i])
        } else grupo += palabras[i]
    }
    cerrar()
    return salida
}

/**
 * El selector de fotos de Android (para tu foto de perfil): devuelve cómo abrirlo. La foto llega girada como toca
 * (Android lee el giro de la cámara) y como mucho de 1600 px.
 */
@Composable
fun rememberElegirFoto(alElegir: (ImageBitmap) -> Unit): () -> Unit {
    val ctx = LocalContext.current
    val accion = androidx.compose.runtime.rememberUpdatedState(alElegir)
    val alcance = androidx.compose.runtime.rememberCoroutineScope()
    val lanzar = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        alcance.launch {
            val img = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { runCatching { abrirFoto(ctx, uri) }.getOrNull() }
            if (img != null) accion.value(img) else com.nocheconfy.apolus.ui.Avisos.decir("No se ha podido abrir esa foto")
        }
    }
    return {
        lanzar.launch(androidx.activity.result.PickVisualMediaRequest(androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia.ImageOnly))
    }
}

private fun abrirFoto(ctx: Context, uri: android.net.Uri): ImageBitmap {
    val origen = android.graphics.ImageDecoder.createSource(ctx.contentResolver, uri)
    val b = android.graphics.ImageDecoder.decodeBitmap(origen) { d, info, _ ->
        val w = info.size.width
        val h = info.size.height
        val k = maxOf(w, h) / 1600f
        if (k > 1f) d.setTargetSize((w / k).toInt().coerceAtLeast(1), (h / k).toInt().coerceAtLeast(1))
        d.allocator = android.graphics.ImageDecoder.ALLOCATOR_SOFTWARE
    }
    return b.asImageBitmap()
}

/**
 * Un aviso de Amigos (alguien te pide amistad, o te ha aceptado): una notificación que abre Amigos. [clave]: la misma
 * clave sustituye al aviso anterior. Sin permiso para notificar, nada.
 */
fun avisoAmigos(ctx: Contexto, titulo: String, texto: String, clave: String, foto: ImageBitmap?) {
    if (Build.VERSION.SDK_INT >= 33 &&
        ctx.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED) return
    val nm = ctx.getSystemService(android.app.NotificationManager::class.java) ?: return
    if (nm.getNotificationChannel("amigos") == null) {
        nm.createNotificationChannel(
            android.app.NotificationChannel("amigos", "Amigos", android.app.NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "Cuando alguien te pide amistad o acepta la tuya"
            }
        )
    }
    val abrir = android.app.PendingIntent.getActivity(
        ctx, 41,
        android.content.Intent(ctx, com.nocheconfy.apolus.MainActivity::class.java)
            .putExtra("abrir", "amigos")
            .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK or android.content.Intent.FLAG_ACTIVITY_SINGLE_TOP),
        android.app.PendingIntent.FLAG_IMMUTABLE or android.app.PendingIntent.FLAG_UPDATE_CURRENT,
    )
    val n = androidx.core.app.NotificationCompat.Builder(ctx, "amigos")
        .setSmallIcon(R.drawable.ic_aviso_amigos)
        .setContentTitle(titulo)
        .setContentText(texto)
        .setColor(0xFFE58FB4.toInt())
        .setCategory(androidx.core.app.NotificationCompat.CATEGORY_SOCIAL)
        .setContentIntent(abrir)
        .setAutoCancel(true)
        .apply { foto?.let { setLargeIcon(it.asAndroidBitmap()) } }
        .build()
    runCatching { nm.notify(clave.hashCode(), n) }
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

    /** Una imagen guardada entera (sin recortar), como mucho de [max] px de lado (el banner de una lista). */
    fun ancha(f: File, max: Int): ImageBitmap? = runCatching {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(f.path, o)
        var muestra = 1
        while (maxOf(o.outWidth, o.outHeight) / (muestra * 2) >= max) muestra *= 2
        val b = BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inSampleSize = muestra }) ?: return null
        val k = minOf(1f, max / maxOf(b.width, b.height).toFloat())
        (if (k < 1f) Bitmap.createScaledBitmap(b, (b.width * k).toInt().coerceAtLeast(1), (b.height * k).toInt().coerceAtLeast(1), true) else b).asImageBitmap()
    }.getOrNull()

    /** [img] entera como JPEG, como mucho de [max] px de lado (para guardar el banner de una lista). */
    fun jpeg(img: ImageBitmap, max: Int, calidad: Int = 86): ByteArray {
        var b = img.asAndroidBitmap()
        val k = minOf(1f, max / maxOf(b.width, b.height).toFloat())
        if (k < 1f) b = Bitmap.createScaledBitmap(b, (b.width * k).toInt().coerceAtLeast(1), (b.height * k).toInt().coerceAtLeast(1), true)
        return java.io.ByteArrayOutputStream().also { b.compress(Bitmap.CompressFormat.JPEG, calidad, it) }.toByteArray()
    }

    /** La misma imagen reducida a [lado]×[lado] (para sacarle los colores). */
    fun escalar(img: ImageBitmap, lado: Int): ImageBitmap =
        Bitmap.createScaledBitmap(img.asAndroidBitmap(), lado, lado, true).asImageBitmap()

    /**
     * El cuadrado ([x], [y], [lado], en píxeles de [img]) como JPEG de [fin]×[fin] (tu foto de perfil). Se reduce a la
     * mitad mientras sobre, que se ve más fino que de golpe; lo transparente queda oscuro.
     */
    fun jpegCuadrado(img: ImageBitmap, x: Float, y: Float, lado: Float, fin: Int, calidad: Int = 86): ByteArray {
        var b = img.asAndroidBitmap()
        var sx = x
        var sy = y
        var sl = lado
        while (sl / 2f >= fin && b.width >= 4 && b.height >= 4) {
            b = Bitmap.createScaledBitmap(b, b.width / 2, b.height / 2, true)
            sx /= 2f; sy /= 2f; sl /= 2f
        }
        val sale = Bitmap.createBitmap(fin, fin, Bitmap.Config.ARGB_8888)
        val lienzo = android.graphics.Canvas(sale)
        lienzo.drawColor(0xFF1E1E21.toInt())
        val src = android.graphics.Rect(sx.toInt(), sy.toInt(), (sx + sl).toInt(), (sy + sl).toInt())
        lienzo.drawBitmap(b, src, android.graphics.Rect(0, 0, fin, fin), android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG))
        return java.io.ByteArrayOutputStream().also { sale.compress(Bitmap.CompressFormat.JPEG, calidad, it) }.toByteArray()
    }

    /** Unos bytes de imagen enteros (sin recortar), como mucho de [max] px de lado (tu banner). */
    fun enteraDeBytes(b: ByteArray, max: Int): ImageBitmap? = runCatching {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(b, 0, b.size, o)
        var muestra = 1
        while (maxOf(o.outWidth, o.outHeight) / (muestra * 2) >= max) muestra *= 2
        val x = BitmapFactory.decodeByteArray(b, 0, b.size, BitmapFactory.Options().apply { inSampleSize = muestra }) ?: return null
        val k = minOf(1f, max / maxOf(x.width, x.height).toFloat())
        (if (k < 1f) Bitmap.createScaledBitmap(x, (x.width * k).toInt().coerceAtLeast(1), (x.height * k).toInt().coerceAtLeast(1), true) else x).asImageBitmap()
    }.getOrNull()

    /**
     * El rectángulo ([x], [y], [w], [h], en píxeles de [img]) como JPEG de [finW]×[finH] (tu banner). Como en
     * [jpegCuadrado], se reduce a la mitad mientras sobre.
     */
    fun jpegRecorte(img: ImageBitmap, x: Float, y: Float, w: Float, h: Float, finW: Int, finH: Int, calidad: Int = 84): ByteArray {
        var b = img.asAndroidBitmap()
        var sx = x; var sy = y; var sw = w; var sh = h
        while (sw / 2f >= finW && sh / 2f >= finH && b.width >= 4 && b.height >= 4) {
            b = Bitmap.createScaledBitmap(b, b.width / 2, b.height / 2, true)
            sx /= 2f; sy /= 2f; sw /= 2f; sh /= 2f
        }
        val sale = Bitmap.createBitmap(finW, finH, Bitmap.Config.ARGB_8888)
        val lienzo = android.graphics.Canvas(sale)
        lienzo.drawColor(0xFF1E1E21.toInt())
        val src = android.graphics.Rect(sx.toInt(), sy.toInt(), (sx + sw).toInt(), (sy + sh).toInt())
        lienzo.drawBitmap(b, src, android.graphics.Rect(0, 0, finW, finH), android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG))
        return java.io.ByteArrayOutputStream().also { sale.compress(Bitmap.CompressFormat.JPEG, calidad, it) }.toByteArray()
    }

    /** [img] como PNG (la tarjeta de tu Odisea). */
    fun png(img: ImageBitmap): ByteArray =
        java.io.ByteArrayOutputStream().also { img.asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()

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
