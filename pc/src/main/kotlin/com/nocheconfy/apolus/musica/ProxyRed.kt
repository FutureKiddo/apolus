// En el PC, ffmpeg lee el audio de YouTube de aquí (http://127.0.0.1:<puerto>/yt/<id>), no de YouTube directamente:
// pedido de un tirón, YouTube lo frena a la velocidad de la canción (76 s para bajar una entera), así que este pequeño
// servidor, solo para este PC, lo pide en trozos de 1 MB con «&range=» y con el «navegador» con el que se sacó, y
// contesta los saltos (Range) que hace ffmpeg al adelantar. Lo mismo que FuenteRed en el móvil.
//
// Cada trozo se baja ENTERO de golpe (tarda 20–300 ms) y luego se le va dando a ffmpeg al ritmo de la canción; el
// siguiente ya se está bajando mientras. Antes se leía de YouTube al ritmo de la canción, con la conexión abierta casi
// un minuto por trozo: YouTube acababa cortándola (hacia el minuto y medio) y la canción se quedaba parada en seco,
// porque al cortarse a medias este servidor no cerraba la conexión con ffmpeg y ffmpeg esperaba para siempre. Ahora
// un trozo que falla se vuelve a pedir (con otra dirección si YouTube la rechaza), y si no hay manera se CIERRA la
// conexión (lanzando el error): ffmpeg se entera y vuelve a pedir desde donde iba.
//
// Si pasado el primer trozo YouTube niega el resto también con una dirección nueva (da el primer mega, ~1 min, y lo
// demás 403), no hay arreglo: se apunta el corte, se avisa, y a lo que ffmpeg vuelva a pedir desde ahí se le contesta
// que no hay más (416). Así suena lo que llegó y se pasa a la siguiente, en vez de quedarse parada esperando.
package com.nocheconfy.apolus.musica

import com.nocheconfy.apolus.datos.EnRed
import com.nocheconfy.apolus.datos.Op
import com.nocheconfy.apolus.red.AudioRed
import com.nocheconfy.apolus.red.Red
import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.URL
import java.util.concurrent.Executors
import java.util.concurrent.Future
import java.util.concurrent.atomic.AtomicInteger

object ProxyRed {
    private const val TROZO = 1L shl 20
    private var servidor: HttpServer? = null
    private val bajadas = Executors.newCachedThreadPool { r -> Thread(r, "Apolus-trozo").apply { isDaemon = true } }
    private val vuelta = AtomicInteger()

    /** YouTube no deja pasar del byte [desde] (ver la cabecera). */
    private class Corte(val desde: Long) : IOException("YouTube no deja pasar del byte $desde")

    /** Los cortes de los últimos minutos: id → (desde qué byte, cuándo). */
    private val cortes = java.util.concurrent.ConcurrentHashMap<String, Pair<Long, Long>>()

    private fun cortadaDesde(video: String): Long? = cortes[video]?.let { (desde, cuando) ->
        if (System.currentTimeMillis() - cuando < 10 * 60_000L) desde else { cortes.remove(video); null }
    }

    private fun apuntarCorte(video: String, desde: Long) {
        if (cortes.put(video, desde to System.currentTimeMillis()) != null) return
        apuntar(video, "YouTube corta desde el byte $desde")
        val titulo = EnRed.conocida(EnRed.idDe(video))?.titulo ?: "esta canción"
        javax.swing.SwingUtilities.invokeLater {
            com.nocheconfy.apolus.ui.Avisos.decir("YouTube ha cortado «$titulo» al primer minuto: ahora no deja escucharla entera")
        }
    }

    private val puerto: Int
        @Synchronized get() = (servidor ?: HttpServer.create(InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 16).also { s ->
            s.createContext("/yt/") { atender(it) }
            s.executor = Executors.newCachedThreadPool { r -> Thread(r, "Apolus-proxy").apply { isDaemon = true } }
            s.start()
            servidor = s
        }).address.port

    /** La dirección local por la que ffmpeg lee el audio de [video]. */
    fun url(video: String): String = "http://127.0.0.1:$puerto/yt/$video"

    /** Si [fuente] es una dirección de este servidor (una canción de YouTube sin guardar). */
    fun esSuya(fuente: String): Boolean = servidor != null && fuente.startsWith("http://127.0.0.1:$puerto/yt/")

    // el principio de la siguiente canción, ya bajado (al pasar a ella suena antes)
    private class Principio(val video: String, val total: Long, val datos: ByteArray)
    @Volatile private var principio: Principio? = null

    /** Baja ya la dirección y el primer trozo de [video] (la siguiente de la cola): al llegar a ella, sale al momento. */
    fun preparar(video: String) {
        if (principio?.video == video) return
        bajadas.execute {
            runCatching {
                val a = audio(video)
                if (a.tam > 0) principio = Principio(video, a.tam, trozo(video, a.tam, 0, minOf(a.tam, TROZO) - 1))
            }
        }
    }

    private fun atender(x: HttpExchange) {
        var aFfmpeg = false
        var cortar = false
        val video = x.requestURI.path.removePrefix("/yt/").trim('/')
        try {
            val a = try {
                audio(video)
            } catch (e: Exception) {
                apuntar(video, "no se pudo sacar el audio: ${e.message}")
                x.sendResponseHeaders(502, -1)
                return
            }
            val total = a.tam
            val (desde, pedido) = rango(x.requestHeaders.getFirst("Range"), total)
            // cortada: lo de antes del corte, sí (al volver atrás); desde el corte, «no hay más»
            val corte = cortadaDesde(video)
            if (corte != null && desde >= corte) {
                x.responseHeaders.add("Content-Range", "bytes */$total")
                x.sendResponseHeaders(416, -1)
                return
            }
            val hasta = if (corte != null) minOf(pedido, corte - 1) else pedido
            x.responseHeaders.add("Accept-Ranges", "bytes")
            x.responseHeaders.add("Content-Type", a.mime)
            if (total <= 0) {
                // sin saber lo que ocupa: de un tirón
                x.sendResponseHeaders(200, 0)
                x.responseBody.use { s -> abrir(a, null, video).use { it.copyTo(s) } }
                return
            }
            val largo = hasta - desde + 1
            if (x.requestHeaders.containsKey("Range")) {
                x.responseHeaders.add("Content-Range", "bytes $desde-$hasta/$total")
                x.sendResponseHeaders(206, if (x.requestMethod == "HEAD") -1 else largo)
            } else x.sendResponseHeaders(200, if (x.requestMethod == "HEAD") -1 else largo)
            if (x.requestMethod == "HEAD") return
            val s = x.responseBody
            var pos = desde
            fun pedir(d: Long): Future<ByteArray> {
                val fin = minOf(hasta, d + TROZO - 1)
                // el principio ya bajado de antes (si es justo este trozo)
                principio?.takeIf { it.video == video && it.total == total && d == 0L && fin == it.datos.size - 1L }?.let { p ->
                    principio = null
                    return java.util.concurrent.CompletableFuture.completedFuture(p.datos)
                }
                return bajadas.submit<ByteArray> { trozo(video, total, d, fin) }
            }
            var actual = pedir(pos)
            try {
                while (pos <= hasta) {
                    val datos = try {
                        actual.get()
                    } catch (e: java.util.concurrent.ExecutionException) {
                        throw e.cause ?: e
                    }
                    val sigue = pos + datos.size
                    // el siguiente se baja mientras este va saliendo hacia ffmpeg (al ritmo de la canción)
                    if (sigue <= hasta) actual = pedir(sigue)
                    aFfmpeg = true
                    s.write(datos)
                    aFfmpeg = false
                    pos = sigue
                }
                s.close()
            } finally {
                actual.cancel(true)
            }
        } catch (e: Exception) {
            // si fallaba al dárselo a ffmpeg es que ha cerrado él (ha saltado a otro punto o ha parado): nada que hacer
            if (!aFfmpeg) {
                // YouTube no da más: se corta la conexión con ffmpeg (lanzando el error, el servidor la cierra; con
                // x.close() a medias se quedaba abierta y ffmpeg esperando para siempre) y ffmpeg vuelve a pedir
                cortar = true
                if (e is Corte) apuntarCorte(video, e.desde) else apuntar(video, "se corta: ${e.message}")
                throw e
            }
        } finally {
            if (!cortar) runCatching { x.close() }
        }
    }

    /**
     * Un trozo entero (de [desde] a [hasta], los dos incluidos) del audio de [video], que ocupa [total]. Si falla, se
     * vuelve a pedir (hasta 5 veces, con una dirección nueva si YouTube la ha rechazado); si la nueva es de otro tamaño
     * (otro archivo), no se puede seguir.
     */
    private fun trozo(video: String, total: Long, desde: Long, hasta: Long): ByteArray {
        var ultimo: Exception? = null
        var negados = 0
        for (intento in 0 until 5) {
            if (desde > 0 && negados >= 2) throw Corte(desde)
            if (intento > 0) Thread.sleep(longArrayOf(0, 300, 800, 1600, 3000)[intento])
            if (Thread.currentThread().isInterrupted) throw InterruptedException()
            try {
                val a = audio(video)
                if (a.tam != total) throw IOException("YouTube da otro archivo (${a.tam} en vez de $total bytes)")
                val datos = abrir(a, "&range=$desde-$hasta&rn=${vuelta.getAndIncrement()}", video).use { it.readBytes() }
                if (datos.size.toLong() == hasta - desde + 1) return datos
                throw IOException("YouTube dio ${datos.size} de ${hasta - desde + 1} bytes")
            } catch (e: InterruptedException) {
                throw e
            } catch (e: Exception) {
                ultimo = e
                if (e.message == "HTTP 403" || e.message == "HTTP 410") negados++
                apuntar(video, "trozo $desde-$hasta, intento ${intento + 1}: ${e.message}")
            }
        }
        throw ultimo ?: IOException("sin datos")
    }

    private fun abrir(a: AudioRed, extra: String?, video: String) = (URL(a.url + (extra ?: "")).openConnection() as HttpURLConnection).run {
        connectTimeout = 10_000
        // un trozo entero llega en menos de un segundo: si en 10 s no llega nada, se vuelve a pedir
        readTimeout = 10_000
        setRequestProperty("User-Agent", a.agente)
        if (responseCode >= 400) {
            if (responseCode == 403 || responseCode == 410) Red.olvidarAudio(video)
            throw IOException("HTTP $responseCode")
        }
        inputStream
    }

    /** El audio y, de paso, lo que se sabe ahora de la canción (álbum, calidad) para la etiqueta del reproductor. */
    private fun audio(video: String): AudioRed {
        val a = Red.audio(video, Op.redCalidad.v)
        EnRed.conocida(EnRed.idDe(video))?.let { c ->
            val album = a.album?.takeIf { it.isNotBlank() } ?: c.album
            val nueva = c.copy(album = album, albumId = EnRed.albumIdDe(album, c.artista), kbps = a.kbps, tipo = a.mime)
            if (nueva != c) EnRed.actualizar(nueva)
        }
        return a
    }

    /** Lo que falla al pedir audio a YouTube: una línea en sonido.log (junto a los cortes del Motor), para saber qué pasó. */
    private fun apuntar(video: String, que: String) {
        System.err.println("Apolus: red $video · $que")
        runCatching {
            val f = File(com.nocheconfy.apolus.plataforma.Contexto.app.filesDir, "sonido.log")
            if (f.length() > 200_000) f.delete()
            f.appendText("${java.time.LocalDateTime.now().withNano(0)} · red $video · $que" + System.lineSeparator())
        }
    }

    /** «bytes=a-b» → (a, b), dentro de [0, total). */
    private fun rango(h: String?, total: Long): Pair<Long, Long> {
        val ultimo = (total - 1).coerceAtLeast(0)
        val m = h?.let { Regex("""bytes=(\d*)-(\d*)""").find(it) } ?: return 0L to ultimo
        val a = m.groupValues[1].toLongOrNull()
        val b = m.groupValues[2].toLongOrNull()
        return when {
            a == null && b != null -> (total - b).coerceAtLeast(0) to ultimo
            else -> (a ?: 0L).coerceIn(0, ultimo) to (b ?: ultimo).coerceIn(0, ultimo)
        }
    }
}
