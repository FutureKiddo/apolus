// Las portadas: la imagen que lleva dentro cada canción, en memoria para no leerla dos veces, y su color (para teñir
// el fondo del reproductor y de la letra con el color de la canción). Las de internet se bajan (y se guardan en la
// caché; las de las canciones guardadas, junto a su archivo) y se recortan cuadradas. Igual en el móvil y en el PC:
// lo único distinto (leer la imagen de la canción y descomprimirla) está en plataforma/Imagenes.
package com.nocheconfy.apolus.datos

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.toPixelMap
import com.nocheconfy.apolus.plataforma.Contexto
import com.nocheconfy.apolus.plataforma.Imagenes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import kotlin.math.abs

object Portadas {
    /** Las portadas ya leídas, hasta 48 MB (se van las que hace más que no se ven). */
    private val cache = object : LinkedHashMap<String, ImageBitmap>(64, 0.75f, true) {
        var bytes = 0L
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ImageBitmap>): Boolean {
            if (bytes <= 48L * 1024 * 1024) return false
            bytes -= peso(eldest.value)
            return true
        }
    }
    private fun peso(i: ImageBitmap) = i.width.toLong() * i.height * 4

    private fun deMemoria(clave: String): ImageBitmap? = synchronized(cache) { cache[clave] }
    private fun aMemoria(clave: String, i: ImageBitmap) = synchronized(cache) {
        cache.put(clave, i)?.let { cache.bytes -= peso(it) }
        cache.bytes += peso(i)
    }

    private val sinPortada = HashSet<Long>()
    private val colores = HashMap<Long, Int>()
    private val paletas = HashMap<Long, IntArray>()

    /** El color ya calculado de la portada (para pintar el primer fotograma sin pasar por el gris). */
    fun colorEnMemoria(c: Cancion): Int? = colores[c.id]

    fun enMemoria(c: Cancion, lado: Int): ImageBitmap? = deMemoria("${c.id}:${tam(lado)}")

    /** La portada de [c] de unos [lado] píxeles, o null si la canción no lleva. */
    suspend fun cargar(ctx: Contexto, c: Cancion, lado: Int): ImageBitmap? {
        val t = tam(lado)
        val clave = "${c.id}:$t"
        deMemoria(clave)?.let { return it }
        if (c.id in sinPortada) return null
        return withContext(Dispatchers.IO) {
            val enlazada = Enlazadas.es(c)
            val img = when {
                c.red != null -> deInternet(ctx, c, t)
                enlazada -> deEnlace(ctx, c, t)
                else -> runCatching { Imagenes.deCancion(ctx, c, t) }.getOrNull()
            }
            if (img == null && c.red == null && !enlazada) synchronized(sinPortada) { sinPortada += c.id }
            img?.also { aMemoria(clave, it) }
        }
    }

    /** La portada de una canción de internet: la guardada, la de la caché o, si no, bajada (de su tamaño). */
    private fun deInternet(ctx: Contexto, c: Cancion, t: Int): ImageBitmap? {
        val v = c.red ?: return null
        val guardada = Descargas.portadaDe(ctx, v)
        if (guardada.exists()) leer(guardada, t)?.let { return it }
        val url = c.portadaUrl ?: return null
        val dir = File(ctx.cacheDir, "portadas").apply { mkdirs() }
        return leerOBajar(File(dir, "${v}_$t.jpg"), listOf(tamano(url, t), url), t)
    }

    /** La portada de una canción que suena desde otro aparato enlazado: se la pide por la Wi-Fi (una vez). */
    private fun deEnlace(ctx: Contexto, c: Cancion, t: Int): ImageBitmap? {
        val dir = File(ctx.cacheDir, "portadas").apply { mkdirs() }
        val url = c.portadaUrl?.let { com.nocheconfy.apolus.enlace.Enlace.http(it) } ?: return null
        return leerOBajar(File(dir, "enlace_${-c.id}.jpg"), listOf(url), t)
    }

    /** Cualquier imagen de internet (la portada de un álbum de YouTube Music), cuadrada y de unos [lado] píxeles. */
    suspend fun deUrl(ctx: Contexto, url: String, lado: Int): ImageBitmap? {
        val t = tam(lado)
        val clave = "u${url.hashCode()}:$t"
        deMemoria(clave)?.let { return it }
        return withContext(Dispatchers.IO) {
            val dir = File(ctx.cacheDir, "portadas").apply { mkdirs() }
            leerOBajar(File(dir, "u${url.hashCode().toUInt()}_$t.jpg"), listOf(tamano(url, t), url), t)?.also { aMemoria(clave, it) }
        }
    }

    /** Al guardar una canción: su portada grande, junto a su archivo (para verla sin conexión). */
    fun guardar(ctx: Contexto, c: Cancion) {
        val v = c.red ?: return
        val url = c.portadaUrl ?: return
        val f = Descargas.portadaDe(ctx, v)
        deUnoEnUno(f) { if (!bajar(tamano(url, 640), f)) bajar(url, f) }
    }

    /** Las de YouTube Music se piden del tamaño justo (…=w120-h120… → =w640-h640…). */
    private fun tamano(url: String, t: Int): String = url.replace(Regex("""=w\d+-h\d+"""), "=w$t-h$t")

    /**
     * Un cerrojo por archivo. Al cambiar de canción piden la misma portada a la vez la tarjeta de Inicio, su color y la
     * paleta de la letra: antes las tres la bajaban al mismo «.tmp» y podía quedar a medias (y, sin reintento, la
     * portada se quedaba en el degradado y el fondo sin teñir). Ahora la baja la primera y las demás la esperan.
     */
    private val cerrojos = java.util.concurrent.ConcurrentHashMap<String, Any>()
    private inline fun <T> deUnoEnUno(f: File, bloque: () -> T): T = synchronized(cerrojos.computeIfAbsent(f.path) { Any() }) { bloque() }

    private fun leer(f: File, t: Int): ImageBitmap? = runCatching { Imagenes.deArchivo(f, t) }.getOrNull()

    /**
     * La imagen de [f] si ya está y se lee bien; si no (no está, o quedó estropeada), se baja de [urls] (la del tamaño
     * justo y, si esa falla, la original), con dos reintentos por si la red tarda en volver.
     */
    private fun leerOBajar(f: File, urls: List<String>, t: Int): ImageBitmap? = deUnoEnUno(f) {
        if (f.exists()) {
            leer(f, t)?.let { return@deUnoEnUno it }
            f.delete()
        }
        for (espera in longArrayOf(0L, 1_500L, 4_000L)) {
            if (espera > 0) Thread.sleep(espera)
            for (u in urls.distinct()) {
                if (!bajar(u, f)) continue
                leer(f, t)?.let { return@deUnoEnUno it }
                f.delete()
            }
        }
        null
    }

    private fun bajar(url: String, destino: File): Boolean {
        // cada bajada en su propio temporal: nunca dos escribiendo en el mismo archivo
        val tmp = File(destino.parentFile, "${destino.name}.${System.nanoTime()}.tmp")
        val ok = runCatching {
            val con = (URL(url).openConnection() as HttpURLConnection).apply { connectTimeout = 10_000; readTimeout = 15_000 }
            try {
                if (con.responseCode !in 200..299) return@runCatching false
                con.inputStream.use { ent -> tmp.outputStream().use { ent.copyTo(it) } }
                tmp.length() > 0 && reemplazar(tmp, destino)
            } finally { con.disconnect() }
        }.getOrDefault(false)
        if (!ok) tmp.delete()
        return ok
    }

    /** Los píxeles de una portada reducida a [lado]×[lado] (para sacar sus colores). */
    private fun pixeles(img: ImageBitmap, lado: Int): IntArray {
        val p = Imagenes.escalar(img, lado).toPixelMap()
        return IntArray(lado * lado) { p[it % lado, it / lado].toArgb() }
    }

    /** El color de una imagen de internet (la carátula de un álbum o la foto de un artista), como [color]. */
    suspend fun colorDeUrl(ctx: Contexto, url: String): Int? {
        coloresUrl[url]?.let { return it }
        val b = deUrl(ctx, url, 128) ?: return null
        return withContext(Dispatchers.Default) { colorDe(b) }.also { coloresUrl[url] = it }
    }

    /** El color de una foto tuya guardada (el banner de una lista). */
    suspend fun colorDeArchivo(f: java.io.File): Int? {
        coloresUrl[f.path]?.let { return it }
        val b = withContext(Dispatchers.IO) { Imagenes.deArchivo(f, 128) } ?: return null
        return withContext(Dispatchers.Default) { colorDe(b) }.also { coloresUrl[f.path] = it }
    }

    /** El color de una imagen ya cargada (el banner de un perfil), como [color]; [clave], para no calcularlo otra vez. */
    suspend fun colorDeImagen(clave: String, b: ImageBitmap): Int {
        coloresUrl[clave]?.let { return it }
        return withContext(Dispatchers.Default) { colorDe(Imagenes.escalar(b, 128)) }.also { coloresUrl[clave] = it }
    }

    private val coloresUrl = java.util.concurrent.ConcurrentHashMap<String, Int>()

    /** El color de la portada: el más vivo entre los que más salen, aclarado si es muy oscuro. */
    suspend fun color(ctx: Contexto, c: Cancion): Int? {
        colores[c.id]?.let { return it }
        val b = cargar(ctx, c, 128) ?: return null
        return withContext(Dispatchers.Default) { colorDe(b) }.also { colores[c.id] = it }
    }

    private fun colorDe(b: ImageBitmap): Int {
        run {
            var mejor = 0f
            var elegido = rgb(120, 120, 130)
            val hsv = FloatArray(3)
            for (p in pixeles(b, 24)) {
                aHsv(p, hsv)
                // vale más lo vivo y lo que no es ni negro ni blanco
                val nota = hsv[1] * (1f - abs(hsv[2] - 0.65f))
                if (nota > mejor) {
                    mejor = nota
                    elegido = p
                }
            }
            aHsv(elegido, hsv)
            hsv[2] = hsv[2].coerceIn(0.55f, 0.9f)
            hsv[1] = hsv[1].coerceIn(0.25f, 0.85f)
            return deHsv(hsv)
        }
    }

    /**
     * Tres colores de la portada (los que más salen entre los vivos), para los fondos animados de la letra. Si la
     * portada tiene menos, los que faltan salen del primero girando el tono.
     */
    suspend fun paleta(ctx: Contexto, c: Cancion): IntArray? {
        paletas[c.id]?.let { return it }
        val b = cargar(ctx, c, 128) ?: return null
        return withContext(Dispatchers.Default) {
            val peso = FloatArray(12)
            val rr = FloatArray(12)
            val gg = FloatArray(12)
            val bb = FloatArray(12)
            val hsv = FloatArray(3)
            for (px in pixeles(b, 32)) {
                aHsv(px, hsv)
                if (hsv[2] < 0.12f) continue
                val w = (0.15f + hsv[1]) * (1f - abs(hsv[2] - 0.62f))
                val k = ((hsv[0] / 30f).toInt()).coerceIn(0, 11)
                peso[k] += w
                rr[k] += rojo(px) * w; gg[k] += verde(px) * w; bb[k] += azul(px) * w
            }
            val orden = (0 until 12).filter { peso[it] > 0.5f }.sortedByDescending { peso[it] }
            val salen = orden.take(3).map { k ->
                aHsv(rgb((rr[k] / peso[k]).toInt(), (gg[k] / peso[k]).toInt(), (bb[k] / peso[k]).toInt()), hsv)
                hsv[1] = hsv[1].coerceIn(0.4f, 0.9f)
                hsv[2] = hsv[2].coerceIn(0.55f, 0.95f)
                deHsv(hsv)
            }.toMutableList()
            val primero = salen.firstOrNull() ?: rgb(120, 110, 200)
            var giro = 40f
            while (salen.size < 3) {
                aHsv(primero, hsv)
                hsv[0] = (hsv[0] + giro + 360) % 360
                hsv[1] = hsv[1].coerceAtLeast(0.45f)
                salen += deHsv(hsv)
                giro = -giro * 1.6f
            }
            salen.toIntArray().also { paletas[c.id] = it }
        }
    }

    private fun tam(lado: Int) = when {
        lado <= 96 -> 96
        lado <= 256 -> 256
        else -> 640
    }

    // ------------------------------------------------------------ colores (lo mismo que android.graphics.Color)

    private fun rojo(c: Int) = (c shr 16) and 0xFF
    private fun verde(c: Int) = (c shr 8) and 0xFF
    private fun azul(c: Int) = c and 0xFF
    private fun rgb(r: Int, g: Int, b: Int) = (0xFF shl 24) or (r.coerceIn(0, 255) shl 16) or (g.coerceIn(0, 255) shl 8) or b.coerceIn(0, 255)

    /** Tono (0..360), saturación y brillo (0..1). */
    private fun aHsv(c: Int, hsv: FloatArray) {
        val r = rojo(c) / 255f
        val g = verde(c) / 255f
        val b = azul(c) / 255f
        val max = maxOf(r, g, b)
        val min = minOf(r, g, b)
        val d = max - min
        hsv[2] = max
        hsv[1] = if (max == 0f) 0f else d / max
        hsv[0] = when {
            d == 0f -> 0f
            max == r -> 60f * (((g - b) / d) % 6f)
            max == g -> 60f * ((b - r) / d + 2f)
            else -> 60f * ((r - g) / d + 4f)
        }.let { if (it < 0) it + 360f else it }
    }

    private fun deHsv(hsv: FloatArray): Int {
        val h = ((hsv[0] % 360f) + 360f) % 360f
        val s = hsv[1].coerceIn(0f, 1f)
        val v = hsv[2].coerceIn(0f, 1f)
        val c = v * s
        val x = c * (1 - abs((h / 60f) % 2f - 1))
        val m = v - c
        val (r, g, b) = when {
            h < 60 -> Triple(c, x, 0f)
            h < 120 -> Triple(x, c, 0f)
            h < 180 -> Triple(0f, c, x)
            h < 240 -> Triple(0f, x, c)
            h < 300 -> Triple(x, 0f, c)
            else -> Triple(c, 0f, x)
        }
        return rgb(((r + m) * 255).toInt(), ((g + m) * 255).toInt(), ((b + m) * 255).toInt())
    }
}
