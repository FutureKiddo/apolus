// En el PC, ffmpeg lee el audio de YouTube de aquí (http://127.0.0.1:<puerto>/yt/<id>), no de YouTube directamente:
// pedido de un tirón, YouTube lo frena a la velocidad de la canción (76 s para bajar una entera), así que este pequeño
// servidor, solo para este PC, lo pide en trozos de 1 MB con «&range=» y con el «navegador» con el que se sacó, y
// contesta los saltos (Range) que hace ffmpeg al adelantar. Lo mismo que FuenteRed en el móvil.
package com.nocheconfy.apolus.musica

import com.nocheconfy.apolus.datos.EnRed
import com.nocheconfy.apolus.datos.Op
import com.nocheconfy.apolus.red.AudioRed
import com.nocheconfy.apolus.red.Red
import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.URL
import java.util.concurrent.Executors

object ProxyRed {
    private const val TROZO = 1L shl 20
    private var servidor: HttpServer? = null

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

    private fun atender(x: HttpExchange) {
        try {
            val video = x.requestURI.path.removePrefix("/yt/").trim('/')
            val a = try {
                audio(video)
            } catch (e: Exception) {
                x.sendResponseHeaders(502, -1)
                return
            }
            val total = a.tam
            val (desde, hasta) = rango(x.requestHeaders.getFirst("Range"), total)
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
            x.responseBody.use { s ->
                var pos = desde
                var vez = 0
                val buf = ByteArray(64 * 1024)
                while (pos <= hasta) {
                    val fin = minOf(hasta, pos + TROZO - 1)
                    abrir(a, "&range=$pos-$fin&rn=${vez++}", video).use { ent ->
                        while (true) {
                            val n = ent.read(buf)
                            if (n < 0) break
                            s.write(buf, 0, n)
                            pos += n
                        }
                    }
                    if (pos <= fin) break // YouTube dio menos de lo pedido: se corta aquí
                }
            }
        } catch (e: Exception) {
            // ffmpeg ha cerrado (ha saltado a otro punto o ha parado): nada que hacer
        } finally {
            x.close()
        }
    }

    private fun abrir(a: AudioRed, extra: String?, video: String) = (URL(a.url + (extra ?: "")).openConnection() as HttpURLConnection).run {
        connectTimeout = 15_000
        readTimeout = 20_000
        setRequestProperty("User-Agent", a.agente)
        if (responseCode >= 400) {
            if (responseCode == 403 || responseCode == 410) Red.olvidarAudio(video)
            throw java.io.IOException("HTTP $responseCode")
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
