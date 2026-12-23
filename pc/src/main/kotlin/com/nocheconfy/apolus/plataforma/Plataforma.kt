// Lo que en el móvil hace Android y en el PC hace otra cosa: los mismos nombres que
// app/src/main/java/.../plataforma/Plataforma.kt, para que el código compartido (comun/src) sea igual en los dos.
package com.nocheconfy.apolus.plataforma

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.loadXmlImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.platform.Font
import androidx.compose.ui.text.platform.SystemFont
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.sp
import com.nocheconfy.apolus.datos.Cancion
import org.jetbrains.skia.Image as SkImage
import org.jetbrains.skia.Rect
import org.jetbrains.skia.SamplingMode
import org.jetbrains.skia.Surface
import org.json.JSONObject
import org.xml.sax.InputSource
import java.io.File
import kotlin.math.PI

/** En el PC: dónde guarda Apolus lo suyo (%APPDATA%\Apolus) y su caché (%LOCALAPPDATA%\Apolus). */
class Contexto(val filesDir: File, val cacheDir: File) {
    val applicationContext: Contexto get() = this

    companion object {
        val app: Contexto by lazy {
            val reales = File(System.getenv("APPDATA") ?: System.getProperty("user.home"), "Apolus")
            val cache = File(System.getenv("LOCALAPPDATA") ?: reales.path, "Apolus\\cache")
            // las pruebas (--captura, --prueba-…) trabajan sobre una copia: nunca tocan tus escuchas ni tus ajustes
            // las pruebas del Enlace: dos Apolus a la vez, cada uno con su carpeta (una copia; tampoco tocan lo tuyo)
            val propia = System.getProperty("apolus.datos")?.let(::File)
            // la sesión de amigos no se copia nunca: dos aparatos con la misma sesión se la estropearían el uno al otro
            val noCopiar = setOf("nube.json", "amigos.json")
            val datos = if (propia != null) propia.also { d ->
                if (!d.exists()) { d.mkdirs(); reales.listFiles { f -> f.isFile && f.extension == "json" && f.name != "enlace.json" && f.name != "escuchas.json" && f.name !in noCopiar }?.forEach { it.copyTo(File(d, it.name), true) } }
            } else if (System.getProperty("apolus.prueba") == null) reales else {
                val copia = File(cache.parentFile, "prueba")
                copia.deleteRecursively()
                copia.mkdirs()
                // con el id de este aparato: si no, tus escuchas (guardadas a su nombre) parecerían de otro
                reales.listFiles { f -> f.isFile && (f.extension == "json" || f.name == "dispositivo-id.txt") && f.name !in noCopiar }?.forEach { it.copyTo(File(copia, it.name), true) }
                copia
            }
            Contexto(datos.apply { mkdirs() }, cache.apply { mkdirs() })
        }
    }
}

val LocalContexto = staticCompositionLocalOf { Contexto.app }

/** Cómo se llama donde está tu música («en tu PC»). */
object Dispositivo {
    /** el diseño de escritorio (barra lateral, barra de reproducción abajo) con la ventana ancha */
    const val escritorio = true
    const val nombre = "PC"
}

object Reloj {
    fun ms(): Long = System.nanoTime() / 1_000_000
}

/** Para dibujar sin ventana (las capturas de prueba): el tamaño que tendría. */
object Ventana {
    var forzada: Pantalla? = null
}

/** El tamaño de la ventana en dp. */
@Composable
fun pantalla(): Pantalla {
    Ventana.forzada?.let { return it }
    val v = LocalWindowInfo.current.containerSize
    val d = LocalDensity.current.density
    val alto = (v.height / d).toInt()
    return Pantalla((v.width / d).toInt(), alto, alto)
}

/** En el PC la pantalla no se apaga por mirar la letra (Windows ya lo decide). */
@Composable
fun MantenerEncendida(si: Boolean) {}

/** En el PC, la pantalla completa la hace la ventana (Main.kt mira PantallaCompleta): aquí no hay barras que esconder. */
@Composable
fun SinBarras(si: Boolean) {}

/** «Atrás»: la tecla Esc o el botón de atrás del ratón (el último que se ha puesto manda, como en Android). */
object Atrases {
    class Entrada(val activo: () -> Boolean, val accion: () -> Unit)

    val pila = mutableStateListOf<Entrada>()

    /** Hace el «atrás» de lo de encima; false si nadie lo quería. */
    fun atras(): Boolean {
        val e = pila.lastOrNull { it.activo() } ?: return false
        e.accion()
        return true
    }
}

@Composable
fun Atras(enabled: Boolean = true, onBack: () -> Unit) {
    val activo by rememberUpdatedState(enabled)
    val accion by rememberUpdatedState(onBack)
    DisposableEffect(Unit) {
        val e = Atrases.Entrada({ activo }, { accion() })
        Atrases.pila += e
        onDispose { Atrases.pila -= e }
    }
}

/** Ajustes guardados en el PC (un JSON por nombre en %APPDATA%\Apolus). */
class Cajon(private val f: File) {
    private val valores = LinkedHashMap<String, Any>()

    init {
        runCatching {
            val j = JSONObject(f.readText())
            for (k in j.keys()) when (val v = j.get(k)) {
                is Boolean -> valores[k] = v
                is Number -> valores[k] = v.toFloat()
                is String -> valores[k] = v
            }
        }
    }

    @Synchronized
    fun todo(): Map<String, Any?> = LinkedHashMap(valores)

    fun texto(k: String, def: String): String = valores[k] as? String ?: def
    fun si(k: String, def: Boolean): Boolean = valores[k] as? Boolean ?: def

    @Synchronized
    fun poner(k: String, v: Any) {
        valores[k] = if (v is Int) v.toFloat() else v
        val texto = JSONObject(valores as Map<*, *>).toString()
        runCatching {
            val tmp = File(f.path + ".tmp")
            tmp.writeText(texto)
            com.nocheconfy.apolus.datos.reemplazar(tmp, f)
        }
    }
}

/**
 * Guarda una imagen PNG en tu carpeta de Imágenes (Imágenes\\Apolus) y abre la carpeta con ella marcada. En el PC no
 * hay hoja de compartir: [compartir] no cambia nada. Devuelve dónde ha quedado o null si no se ha podido.
 */
@Suppress("UNUSED_PARAMETER")
fun guardarImagen(ctx: Contexto, png: ByteArray, nombre: String, compartir: Boolean): String? = runCatching {
    val casa = System.getProperty("user.home")
    val imagenes = listOf(File(casa, "Pictures"), File(casa, "Imágenes")).firstOrNull { it.isDirectory } ?: File(casa, "Pictures")
    val dir = File(imagenes, "Apolus").apply { mkdirs() }
    var f = File(dir, "$nombre.png")
    var n = 2
    while (f.exists()) f = File(dir, "$nombre ($n).png").also { n++ }
    f.writeBytes(png)
    if (System.getProperty("apolus.prueba") != "1") runCatching { ProcessBuilder("explorer.exe", "/select,", f.absolutePath).start() }
    "En Imágenes › Apolus"
}.getOrNull()

/** En el PC no hay hoja de compartir: quien llama lo copia al portapapeles. */
@Suppress("UNUSED_PARAMETER")
fun compartirTexto(ctx: Contexto, texto: String): Boolean = false

object Almacen {
    private val abiertos = HashMap<String, Cajon>()

    @Synchronized
    fun abrir(ctx: Contexto, nombre: String): Cajon = abiertos.getOrPut(nombre) { Cajon(File(ctx.filesDir, "$nombre.json")) }
}

/** En el PC el desenfoque de verdad funciona siempre. */
val desenfoqueReal: Boolean get() = true

/** En el PC no hay datos móviles: siempre «como con Wi-Fi». */
fun conWifi(ctx: Contexto): Boolean = true

/** Las fuentes de Apolus (las mismas que en el móvil, en pc/src/main/resources/fuentes). */
@OptIn(ExperimentalTextApi::class)
object Fuentes {
    private val datos = HashMap<String, ByteArray>()

    private fun leer(nombre: String): ByteArray = synchronized(datos) {
        datos.getOrPut(nombre) { Fuentes::class.java.getResourceAsStream("/fuentes/$nombre.ttf")!!.use { it.readBytes() } }
    }

    /** Una fuente variable a un grosor exacto (o una fija, sin [variable]). */
    private fun f(nombre: String, peso: Int, variable: Boolean = true) =
        if (variable) Font("$nombre-$peso", leer(nombre), FontWeight(peso), FontStyle.Normal, FontVariation.Settings(FontVariation.weight(peso)))
        else Font(nombre, leer(nombre), FontWeight(peso), FontStyle.Normal)

    val interTight = FontFamily(f("intertight", 700), f("intertight", 800))

    val inter = FontFamily(f("inter", 400), f("inter", 500), f("inter", 600), f("inter", 700), f("inter", 800))

    private val familias = HashMap<String, FontFamily>()
    private fun cache(clave: String, crear: () -> FontFamily) = synchronized(familias) { familias.getOrPut(clave, crear) }

    /** Una fuente de Windows (C:/Windows/Fonts) con sus ejes: la Bahnschrift estrecha hace de «Condensada». */
    private fun deWindows(archivo: String, peso: Int, vararg ejes: FontVariation.Setting): FontFamily? = runCatching {
        val f = File(System.getenv("WINDIR") ?: "C:/Windows", "Fonts/$archivo")
        FontFamily(Font("win-$archivo-$peso", f.readBytes(), FontWeight(peso), FontStyle.Normal, FontVariation.Settings(FontVariation.weight(peso), *ejes)))
    }.getOrNull()

    private val propias = HashMap<String, FontFamily>()

    fun familia(clave: String, peso: Int): FontFamily = when {
        clave.startsWith(com.nocheconfy.apolus.datos.FuentesPropias.PREFIJO) -> synchronized(propias) {
            propias.getOrPut("$clave|$peso") {
                com.nocheconfy.apolus.datos.FuentesPropias.archivo(clave)?.let { a ->
                    runCatching {
                        FontFamily(Font(a.path, a.readBytes(), FontWeight(peso), FontStyle.Normal, FontVariation.Settings(FontVariation.weight(peso))))
                    }.getOrNull()
                } ?: interTight
            }
        }
        else -> deLaApp(clave, peso)
    }

    /** Si un archivo es un tipo de letra que se puede usar. */
    fun valida(a: File): Boolean = runCatching { org.jetbrains.skia.FontMgr.default.makeFromData(org.jetbrains.skia.Data.makeFromBytes(a.readBytes())) != null }
        .getOrDefault(false)

    private fun deLaApp(clave: String, peso: Int): FontFamily = when (clave) {
        "inter" -> FontFamily(f("inter", peso))
        "unbounded" -> FontFamily(f(if (peso <= 350) "unbounded_light" else if (peso <= 550) "unbounded_medium" else "unbounded_semibold", peso, false))
        "bricolage" -> FontFamily(f(if (peso <= 450) "bricolage_regular" else if (peso <= 650) "bricolage_semibold" else "bricolage_extrabold", peso, false))
        // las de Windows (las genéricas de Java salían todas iguales)
        "sistema" -> FontFamily(SystemFont("Segoe UI", FontWeight(peso)))
        "condensada" -> cache("cond$peso") { deWindows("bahnschrift.ttf", peso, FontVariation.Setting("wdth", 75f)) ?: FontFamily.SansSerif }
        "serifa" -> FontFamily(SystemFont("Georgia", FontWeight(peso)))
        "mono" -> FontFamily(SystemFont("Consolas", FontWeight(peso)))
        "manuscrita" -> FontFamily(SystemFont("Segoe Script", FontWeight(peso)))
        "informal" -> FontFamily(SystemFont("Comic Sans MS", FontWeight(peso)))
        else -> FontFamily(f("intertight", peso))
    }
}

/** El selector de archivos de Windows para añadir un tipo de letra: devuelve cómo abrirlo. */
@Composable
fun rememberElegirFuente(alElegir: (nombre: String, datos: ByteArray) -> Unit): () -> Unit {
    val accion by rememberUpdatedState(alElegir)
    return remember {
        {
            val c = javax.swing.JFileChooser(File(System.getProperty("user.home"), "Downloads")).apply {
                dialogTitle = "Añadir un tipo de letra"
                fileFilter = javax.swing.filechooser.FileNameExtensionFilter("Tipos de letra (.ttf, .otf)", "ttf", "otf")
            }
            if (c.showOpenDialog(null) == javax.swing.JFileChooser.APPROVE_OPTION) {
                runCatching { c.selectedFile.readBytes() }.getOrNull()?.let { accion(c.selectedFile.name, it) }
            }
        }
    }
}

/** El selector de archivos de Windows para tu foto de perfil (girada como toca y como mucho de 1600 px). */
@Composable
fun rememberElegirFoto(alElegir: (ImageBitmap) -> Unit): () -> Unit {
    val accion by rememberUpdatedState(alElegir)
    return remember {
        {
            val inicio = File(System.getProperty("user.home"), "Pictures").takeIf { it.isDirectory } ?: File(System.getProperty("user.home"))
            val c = javax.swing.JFileChooser(inicio).apply {
                dialogTitle = "Elegir tu foto"
                fileFilter = javax.swing.filechooser.FileNameExtensionFilter("Fotos (.jpg, .png, .webp, .gif, .bmp)", "jpg", "jpeg", "png", "webp", "gif", "bmp")
            }
            if (c.showOpenDialog(null) == javax.swing.JFileChooser.APPROVE_OPTION) {
                val img = runCatching { Imagenes.foto(c.selectedFile.readBytes(), 1600) }.getOrNull()
                if (img != null) accion(img) else com.nocheconfy.apolus.ui.Avisos.decir("No se ha podido abrir esa foto")
            }
        }
    }
}

/**
 * Un aviso de Amigos (alguien te pide amistad, o te ha aceptado): un aviso de Windows desde el icono de la bandeja; al
 * tocarlo, Amigos. Sin icono en la bandeja, nada (la ventana ya lo enseña).
 */
@Suppress("UNUSED_PARAMETER")
fun avisoAmigos(ctx: Contexto, titulo: String, texto: String, clave: String, foto: ImageBitmap?) {
    com.nocheconfy.apolus.pc.Bandeja.aviso(titulo, texto) { com.nocheconfy.apolus.ui.AmigosEntrante.abrir = true }
}

/** El selector de archivos de Windows para tus datos de Spotify (el .zip o sus .json; uno o varios). */
@Composable
fun rememberElegirArchivos(alElegir: (List<Pair<String, () -> java.io.InputStream>>) -> Unit): () -> Unit {
    val accion by rememberUpdatedState(alElegir)
    return remember {
        {
            val c = javax.swing.JFileChooser(File(System.getProperty("user.home"), "Downloads")).apply {
                dialogTitle = "Tus datos de Spotify"
                isMultiSelectionEnabled = true
                fileFilter = javax.swing.filechooser.FileNameExtensionFilter("Datos de Spotify (.zip, .json)", "zip", "json")
            }
            if (c.showOpenDialog(null) == javax.swing.JFileChooser.APPROVE_OPTION) {
                val elegidos = c.selectedFiles.takeIf { it.isNotEmpty() }?.toList() ?: listOfNotNull(c.selectedFile)
                if (elegidos.isNotEmpty()) accion(elegidos.map { f -> f.name to { f.inputStream() } })
            }
        }
    }
}

/** El selector de archivos de Windows para las capturas de una lista («Traer listas › Desde capturas»), varias a la vez. */
@Composable
fun rememberElegirImagenes(alElegir: (List<Pair<String, () -> java.io.InputStream>>) -> Unit): () -> Unit {
    val accion by rememberUpdatedState(alElegir)
    return remember {
        {
            val fotos = File(System.getProperty("user.home"), "Pictures")
            val inicio = listOf(File(fotos, "Screenshots"), File(fotos, "Capturas de pantalla"), fotos).firstOrNull { it.isDirectory }
                ?: File(System.getProperty("user.home"))
            val c = javax.swing.JFileChooser(inicio).apply {
                dialogTitle = "Las capturas de tu lista"
                isMultiSelectionEnabled = true
                fileFilter = javax.swing.filechooser.FileNameExtensionFilter("Capturas (.png, .jpg, .webp, .bmp)", "png", "jpg", "jpeg", "webp", "bmp")
            }
            if (c.showOpenDialog(null) == javax.swing.JFileChooser.APPROVE_OPTION) {
                // en el orden de sus nombres (las capturas llevan la hora: así van de arriba abajo de la lista)
                val elegidos = (c.selectedFiles.takeIf { it.isNotEmpty() }?.toList() ?: listOfNotNull(c.selectedFile)).sortedBy { it.name.lowercase() }
                if (elegidos.isNotEmpty()) accion(elegidos.map { f -> f.name to { f.inputStream() } })
            }
        }
    }
}

/**
 * El texto de una captura, con su sitio (para «Desde capturas»): lo lee el lector de texto de Windows, en el PC y sin
 * internet (lo hace el ayudante ApolusSesion.exe: Java no llega ahí).
 */
@Suppress("UNUSED_PARAMETER")
suspend fun leerTexto(ctx: Contexto, imagen: ByteArray): com.nocheconfy.apolus.datos.Traer.Captura =
    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        val exe = com.nocheconfy.apolus.musica.SesionWindows.ayudante() ?: throw java.io.IOException("Falta el ayudante de Apolus (ApolusSesion.exe)")
        val f = File.createTempFile("apolus-captura", ".img")
        try {
            f.writeBytes(imagen)
            val p = ProcessBuilder(exe.path, "--ocr", f.path).start()
            val salida = p.inputStream.use { it.readBytes() }.decodeToString()
            val error = p.errorStream.use { it.readBytes() }.decodeToString().trim()
            if (!p.waitFor(90, java.util.concurrent.TimeUnit.SECONDS)) { p.destroy(); throw java.io.IOException("Leer esa captura tarda demasiado") }
            if (p.exitValue() != 0) throw java.io.IOException(error.ifBlank { "No he podido leer esa captura" })
            val j = org.json.JSONObject(salida)
            val l = j.getJSONArray("l")
            val trozos = (0 until l.length()).map { i ->
                val o = l.getJSONObject(i)
                com.nocheconfy.apolus.datos.Traer.Linea(o.optString("t"), o.optDouble("x").toFloat(), o.optDouble("y").toFloat(),
                    o.optDouble("w").toFloat(), o.optDouble("h").toFloat())
            }
            com.nocheconfy.apolus.datos.Traer.Captura.dePixeles(j.getInt("w"), j.getInt("h"), trozos)
        } finally {
            f.delete()
        }
    }

/** En el PC, el lector de texto ya viene con Windows: nada que preparar. */
@Suppress("UNUSED_PARAMETER")
fun prepararLector(ctx: Contexto) {}

/** Lo que tienes copiado (para «Pegar»), si es texto. */
fun textoCopiado(ctx: Contexto): String? = runCatching {
    java.awt.Toolkit.getDefaultToolkit().systemClipboard.getData(java.awt.datatransfer.DataFlavor.stringFlavor) as? String
}.getOrNull()?.takeIf { it.isNotBlank() }

/** El dibujo del icono de Apolus elegido (los mismos vectores que el móvil). */
@Composable
fun IconoApolus(clave: String, modifier: Modifier = Modifier) {
    if (clave == "Cromo") {
        // el laurel de cromo es una imagen (un render en 3D), no un dibujo de trazos
        val img = remember { SkImage.makeFromEncoded(Fuentes::class.java.getResourceAsStream("/iconos/ic_apolus_cromo.png")!!.use { it.readBytes() }).toComposeImageBitmap() }
        Image(img, "Apolus", modifier)
        return
    }
    val densidad = LocalDensity.current
    val nombre = when (clave) {
        "Lira" -> "lira"
        "Sol" -> "sol"
        "Laurel" -> "laurel"
        "Sonora" -> "sonora"
        else -> "frente"
    }
    val vector = remember(nombre) {
        Fuentes::class.java.getResourceAsStream("/iconos/ic_apolus_$nombre.xml")!!.use { loadXmlImageVector(InputSource(it), densidad) }
    }
    Image(rememberVectorPainter(vector), "Apolus", modifier)
}

/** Los kbps de verdad: lo que ocupa el archivo entre lo que dura (en las de internet, lo que dijo YouTube). */
fun kbpsReales(ctx: Contexto, c: Cancion): Int {
    val f = (c.archivo ?: c.ruta)?.let { File(it) } ?: return c.kbps
    if (c.kbps > 0) return c.kbps
    return if (f.exists() && c.duracion > 0) (f.length() * 8 / c.duracion).toInt() else 0
}

/** Leer y preparar imágenes (las portadas), con Skia. */
object Imagenes {
    fun deArchivo(f: File, lado: Int): ImageBitmap? = runCatching { deBytes(f.readBytes(), lado) }.getOrNull()

    fun deBytes(b: ByteArray, lado: Int): ImageBitmap? = runCatching { cuadrada(SkImage.makeFromEncoded(b), lado) }.getOrNull()

    /** Una foto entera (no recortada), girada como dice la cámara (EXIF) y como mucho de [max] px de lado. */
    fun foto(b: ByteArray, max: Int): ImageBitmap {
        val codec = org.jetbrains.skia.Codec.makeFromData(org.jetbrains.skia.Data.makeFromBytes(b))
        val origen = runCatching { codec.encodedOrigin }.getOrDefault(org.jetbrains.skia.EncodedOrigin.TOP_LEFT)
        val crudo = SkImage.makeFromBitmap(codec.readPixels())
        val girada = origen in setOf(
            org.jetbrains.skia.EncodedOrigin.LEFT_TOP, org.jetbrains.skia.EncodedOrigin.RIGHT_TOP,
            org.jetbrains.skia.EncodedOrigin.RIGHT_BOTTOM, org.jetbrains.skia.EncodedOrigin.LEFT_BOTTOM,
        )
        val w = if (girada) crudo.height else crudo.width
        val h = if (girada) crudo.width else crudo.height
        val k = minOf(1f, max / maxOf(w, h).toFloat())
        val sup = Surface.makeRasterN32Premul(maxOf(1, (w * k).toInt()), maxOf(1, (h * k).toInt()))
        sup.canvas.scale(k, k)
        sup.canvas.concat(origen.toMatrix(crudo.width, crudo.height))
        sup.canvas.drawImageRect(crudo, Rect.makeWH(crudo.width.toFloat(), crudo.height.toFloat()),
            Rect.makeWH(crudo.width.toFloat(), crudo.height.toFloat()), org.jetbrains.skia.FilterMipmap(org.jetbrains.skia.FilterMode.LINEAR, org.jetbrains.skia.MipmapMode.LINEAR), null, true)
        return sup.makeImageSnapshot().toComposeImageBitmap()
    }

    /** El cuadrado ([x], [y], [lado], en píxeles de [img]) como JPEG de [fin]×[fin] (tu foto de perfil); lo transparente, oscuro. */
    fun jpegCuadrado(img: ImageBitmap, x: Float, y: Float, lado: Float, fin: Int, calidad: Int = 86): ByteArray {
        val s = SkImage.makeFromBitmap(img.asSkiaBitmap())
        val sup = Surface.makeRasterN32Premul(fin, fin)
        sup.canvas.clear(0xFF1E1E21.toInt())
        sup.canvas.drawImageRect(s, Rect.makeXYWH(x, y, lado, lado), Rect.makeWH(fin.toFloat(), fin.toFloat()),
            org.jetbrains.skia.FilterMipmap(org.jetbrains.skia.FilterMode.LINEAR, org.jetbrains.skia.MipmapMode.LINEAR), null, true)
        return sup.makeImageSnapshot().encodeToData(org.jetbrains.skia.EncodedImageFormat.JPEG, calidad)!!.bytes
    }

    /** La portada de una canción de tu carpeta de Música: la que lleva dentro o, si no, la de su carpeta (cover.jpg…). */
    fun deCancion(ctx: Contexto, c: Cancion, lado: Int): ImageBitmap? {
        val f = File(c.ruta ?: return null)
        com.nocheconfy.apolus.datos.Escaner.portada(f)?.let { b -> deBytes(b, lado)?.let { return it } }
        val dir = f.parentFile ?: return null
        val suelta = listOf("cover.jpg", "folder.jpg", "cover.png", "folder.png", "front.jpg", "AlbumArtSmall.jpg")
            .map { File(dir, it) }.firstOrNull { it.exists() } ?: return null
        return deArchivo(suelta, lado)
    }

    /** Una imagen guardada entera (sin recortar), como mucho de [max] px de lado (el banner de una lista). */
    fun ancha(f: File, max: Int): ImageBitmap? = runCatching { foto(f.readBytes(), max) }.getOrNull()

    /** [img] entera como JPEG, como mucho de [max] px de lado (para guardar el banner de una lista). */
    fun jpeg(img: ImageBitmap, max: Int, calidad: Int = 86): ByteArray {
        val s = SkImage.makeFromBitmap(img.asSkiaBitmap())
        val k = minOf(1f, max / maxOf(s.width, s.height).toFloat())
        val w = maxOf(1, (s.width * k).toInt())
        val h = maxOf(1, (s.height * k).toInt())
        val sup = Surface.makeRasterN32Premul(w, h)
        sup.canvas.clear(0xFF1E1E21.toInt())
        sup.canvas.drawImageRect(s, Rect.makeWH(s.width.toFloat(), s.height.toFloat()), Rect.makeWH(w.toFloat(), h.toFloat()),
            org.jetbrains.skia.FilterMipmap(org.jetbrains.skia.FilterMode.LINEAR, org.jetbrains.skia.MipmapMode.LINEAR), null, true)
        return sup.makeImageSnapshot().encodeToData(org.jetbrains.skia.EncodedImageFormat.JPEG, calidad)!!.bytes
    }

    /** Unos bytes de imagen enteros (sin recortar), como mucho de [max] px de lado (tu banner). */
    fun enteraDeBytes(b: ByteArray, max: Int): ImageBitmap? = runCatching { foto(b, max) }.getOrNull()

    /** El rectángulo ([x], [y], [w], [h], en píxeles de [img]) como JPEG de [finW]×[finH] (tu banner). */
    fun jpegRecorte(img: ImageBitmap, x: Float, y: Float, w: Float, h: Float, finW: Int, finH: Int, calidad: Int = 84): ByteArray {
        val s = SkImage.makeFromBitmap(img.asSkiaBitmap())
        val sup = Surface.makeRasterN32Premul(finW, finH)
        sup.canvas.clear(0xFF1E1E21.toInt())
        sup.canvas.drawImageRect(s, Rect.makeXYWH(x, y, w, h), Rect.makeWH(finW.toFloat(), finH.toFloat()),
            org.jetbrains.skia.FilterMipmap(org.jetbrains.skia.FilterMode.LINEAR, org.jetbrains.skia.MipmapMode.LINEAR), null, true)
        return sup.makeImageSnapshot().encodeToData(org.jetbrains.skia.EncodedImageFormat.JPEG, calidad)!!.bytes
    }

    /** [img] como PNG (la tarjeta de tu Odisea). */
    fun png(img: ImageBitmap): ByteArray =
        SkImage.makeFromBitmap(img.asSkiaBitmap()).encodeToData(org.jetbrains.skia.EncodedImageFormat.PNG)!!.bytes

    /** La misma imagen reducida a [lado]×[lado] (para sacarle los colores). */
    fun escalar(img: ImageBitmap, lado: Int): ImageBitmap {
        val s = SkImage.makeFromBitmap(img.asSkiaBitmap())
        val sup = Surface.makeRasterN32Premul(lado, lado)
        sup.canvas.drawImageRect(s, Rect.makeWH(s.width.toFloat(), s.height.toFloat()), Rect.makeWH(lado.toFloat(), lado.toFloat()),
            SamplingMode.LINEAR, null, true)
        return sup.makeImageSnapshot().toComposeImageBitmap()
    }

    private fun cuadrada(i: SkImage, t: Int): ImageBitmap {
        val lado = minOf(i.width, i.height)
        val fin = minOf(lado, t)
        val sup = Surface.makeRasterN32Premul(fin, fin)
        val x = (i.width - lado) / 2f
        val y = (i.height - lado) / 2f
        sup.canvas.drawImageRect(i, Rect.makeXYWH(x, y, lado.toFloat(), lado.toFloat()), Rect.makeWH(fin.toFloat(), fin.toFloat()),
            SamplingMode.LINEAR, null, true)
        return sup.makeImageSnapshot().toComposeImageBitmap()
    }
}

/** El texto de la etiqueta del vinilo escrito en círculo alrededor de la portada, repetido hasta dar la vuelta entera. */
@Composable
fun AnilloEtiqueta(texto: String, modifier: Modifier) {
    val medidor = rememberTextMeasurer(64)
    val familia = remember { Fuentes.familia("inter", 500) }
    Canvas(modifier) {
        val r = size.minDimension / 2
        val radio = r * 0.66f
        val vuelta = (2 * PI * radio).toFloat()
        var tam = r * 0.08f
        fun estilo(t: Float) = TextStyle(fontFamily = familia, fontWeight = FontWeight.Medium, fontSize = (t / density).sp, color = Color(0xA6FFFFFF))
        fun anchos(s: String, t: Float): FloatArray {
            val e = estilo(t)
            return FloatArray(s.length) { medidor.measure(s[it].toString(), e).size.width.toFloat() }
        }
        var base = texto.uppercase()
        var unidad = "$base  ·  "
        val hueco = { t: Float -> t * 0.22f }
        fun largo(s: String, t: Float) = anchos(s, t).sum() + hueco(t) * s.length
        if (largo(unidad, tam) > vuelta) {
            tam = maxOf(r * 0.05f, tam * vuelta / largo(unidad, tam) * 0.98f)
            while (largo("$base…  ·  ", tam) > vuelta && base.length > 4) base = base.dropLast(1)
            unidad = if (base.length < texto.length) "${base.trimEnd()}…  ·  " else "$base  ·  "
        }
        val veces = (vuelta / largo(unidad, tam)).toInt().coerceAtLeast(1)
        val todo = unidad.repeat(veces)
        val a = anchos(todo, tam)
        // el espacio que sobra se reparte entre las letras, para cerrar la vuelta justo
        val separacion = hueco(tam) + (vuelta - a.sum() - hueco(tam) * todo.length).coerceAtLeast(0f) / todo.length
        val e = estilo(tam)
        var s = 0f
        for (i in todo.indices) {
            val ch = todo[i]
            val medio = s + a[i] / 2
            s += a[i] + separacion
            if (ch == ' ') continue
            val angulo = (medio / radio) * 180f / PI.toFloat()
            val t = medidor.measure(ch.toString(), e)
            // se dibuja arriba del todo y se gira a su sitio (la vuelta empieza a la derecha, como en el móvil)
            rotate(angulo + 90f, center) {
                drawText(t, topLeft = Offset(center.x - t.size.width / 2f, center.y - radio - t.firstBaseline))
            }
        }
    }
}

private interface Usuario32 : com.sun.jna.Library {
    fun SystemParametersInfoW(accion: Int, param: Int, valor: IntArray, ini: Int): Boolean
}

/** Windows con «Efectos de animación» apagado (Accesibilidad): solo fundidos, como en Elysium. */
private val menosEnWindows: Boolean by lazy {
    runCatching {
        val v = IntArray(1) { 1 }
        com.sun.jna.Native.load("user32", Usuario32::class.java).SystemParametersInfoW(0x1042, 0, v, 0) && v[0] == 0
    }.getOrDefault(false)
}

@Composable
fun menosMovimiento(): Boolean = menosEnWindows
