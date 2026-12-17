// Cómo suena una canción de internet: en la cola va como «apolus-red://yt/<id>» y, justo cuando ExoPlayer la va a
// leer, aquí se cambia por su archivo (si la has guardado) o por su audio de YouTube. Se hace en el hilo de carga de
// ExoPlayer, que puede esperar a internet sin trabar nada.
//
// El audio de YouTube se pide en trozos de 1 MB (con «&range=» en la dirección, como hace YouTube) y con el mismo
// «navegador» con el que se sacó: pedido de un tirón, YouTube lo frena a la velocidad de la canción (76 s para bajar
// una canción entera, frente a 0,2 s en trozos), y la barra no podría adelantarse.
package com.nocheconfy.apolus.musica

import android.content.Context
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.BaseDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.HttpDataSource
import com.nocheconfy.apolus.datos.Descargas
import com.nocheconfy.apolus.datos.EnRed
import com.nocheconfy.apolus.datos.Op
import com.nocheconfy.apolus.red.AudioRed
import com.nocheconfy.apolus.red.FalloRed
import com.nocheconfy.apolus.red.Red

@OptIn(UnstableApi::class)
object FuenteRed {
    const val ESQUEMA = "apolus-red"
    private const val TROZO = 1L shl 20

    fun uri(video: String): Uri = Uri.Builder().scheme(ESQUEMA).authority("yt").appendPath(video).build()

    /**
     * YouTube ha dado el principio de la canción pero niega lo que sigue (desde el byte [desde] de [tam]), aunque se
     * le pida con una dirección nueva. No se reintenta: se acaba lo que ya ha bajado y se avisa.
     */
    class CorteYoutube(val desde: Long, val tam: Long, causa: Throwable?) :
        java.io.IOException("YouTube no deja pasar del byte $desde de $tam", causa)

    /** ¿Este fallo es un [CorteYoutube]? */
    fun esCorte(e: Throwable?): Boolean = generateSequence(e) { it.cause }.any { it is CorteYoutube }

    /**
     * Cómo reintenta ExoPlayer lo que no carga: como siempre, salvo un [CorteYoutube], que no tiene arreglo (antes lo
     * reintentaba cada pocos segundos mientras la canción se quedaba parada).
     */
    class Reintentos : androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy() {
        override fun getRetryDelayMsFor(info: androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy.LoadErrorInfo): Long =
            if (esCorte(info.exception)) C.TIME_UNSET else super.getRetryDelayMsFor(info)
    }

    /** El id de YouTube de una dirección de la cola, o null si es una canción del móvil. */
    fun videoDe(uri: Uri?): String? = if (uri?.scheme == ESQUEMA) uri.lastPathSegment else null

    fun fabrica(ctx: Context): DataSource.Factory {
        val app = ctx.applicationContext
        val http = DefaultHttpDataSource.Factory()
            .setConnectTimeoutMs(15_000)
            .setReadTimeoutMs(20_000)
            .setAllowCrossProtocolRedirects(true)
        val normal = DefaultDataSource.Factory(app, http)
        return DataSource.Factory { Fuente(app, normal.createDataSource(), http.createDataSource()) }
    }

    /** El audio de [video] (y, de paso, apunta su álbum y su calidad para la etiqueta del reproductor). */
    private fun resolver(video: String): AudioRed {
        val a = try {
            Red.audio(video, Op.redCalidad.v)
        } catch (e: FalloRed) {
            throw e
        } catch (e: Exception) {
            throw FalloRed(e.message ?: "No se pudo sacar el audio", e)
        }
        EnRed.conocida(EnRed.idDe(video))?.let { c ->
            val album = a.album?.takeIf { it.isNotBlank() } ?: c.album
            val nueva = c.copy(album = album, albumId = EnRed.albumIdDe(album, c.artista), kbps = a.kbps, tipo = a.mime)
            if (nueva != c) EnRed.actualizar(nueva)
        }
        return a
    }

    /** Lo del móvil pasa tal cual; lo de internet, por su archivo guardado o en trozos desde YouTube. */
    private class Fuente(private val ctx: Context, private val normal: DataSource, private val http: DataSource) : BaseDataSource(true) {
        private var tal: DataSource? = null
        private var url: String? = null
        private var agente = ""
        private var video: String? = null
        private var tam = 0L
        private var pos = 0L
        private var fin = 0L
        private var vez = 0
        private var abierta = false

        override fun open(dataSpec: DataSpec): Long {
            val video = videoDe(dataSpec.uri)
            if (video == null) return normal.open(dataSpec).also { tal = normal }
            Descargas.archivoDe(ctx, video)?.let { f ->
                return normal.open(dataSpec.withUri(Uri.fromFile(f))).also { tal = normal }
            }
            val a = resolver(video)
            if (a.tam <= 0) {
                // sin saber lo que ocupa no se puede trocear: de un tirón
                val s = dataSpec.buildUpon().setUri(Uri.parse(a.url)).setHttpRequestHeaders(mapOf("User-Agent" to a.agente)).build()
                return normal.open(s).also { tal = normal }
            }
            transferInitializing(dataSpec)
            this.video = video
            tam = a.tam
            url = a.url
            agente = a.agente
            pos = dataSpec.position
            fin = if (dataSpec.length != C.LENGTH_UNSET.toLong()) minOf(a.tam, pos + dataSpec.length) else a.tam
            abierta = true
            if (pos < fin) abrirTrozo()
            transferStarted(dataSpec)
            return fin - pos
        }

        /**
         * Abre el trozo que toca. Si YouTube rechaza la dirección (403/410: caducada, o no le gusta), se pide otra y se
         * vuelve a probar aquí mismo, sin que ExoPlayer se entere: antes eso era un fallo y, a la segunda, se saltaba a
         * la siguiente canción (justo al minuto, al pedir el segundo mega, o al adelantar).
         *
         * Pero si pasado el primer trozo tampoco vale una dirección nueva, es que YouTube no deja pasar de ahí (da el
         * primer mega, ~1 min, y el resto lo niega): se dice enseguida con [CorteYoutube], sin reintentar en bucle (antes
         * la canción se quedaba parada casi un minuto, sin poder darle a nada).
         */
        private fun abrirTrozo() {
            var ultimo: java.io.IOException? = null
            for (intento in 0 until 4) {
                if (intento >= 2 && pos > 0) throw CorteYoutube(pos, tam, ultimo)
                if (intento > 0) {
                    try {
                        Thread.sleep(longArrayOf(0, 200, 600, 1500)[intento])
                    } catch (e: InterruptedException) {
                        Thread.currentThread().interrupt()
                        throw java.io.InterruptedIOException()
                    }
                    val v = video ?: break
                    Red.olvidarAudio(v)
                    val a = resolver(v)
                    if (a.tam != tam) throw java.io.IOException("YouTube da otro archivo (${a.tam} en vez de $tam bytes)")
                    url = a.url
                    agente = a.agente
                }
                val hasta = minOf(fin, pos + TROZO) - 1
                try {
                    http.open(
                        DataSpec.Builder()
                            .setUri(Uri.parse("$url&range=$pos-$hasta&rn=${vez++}"))
                            .setHttpRequestHeaders(mapOf("User-Agent" to agente))
                            .build()
                    )
                    return
                } catch (e: HttpDataSource.InvalidResponseCodeException) {
                    if (e.responseCode != 403 && e.responseCode != 410) throw e
                    android.util.Log.w("ApolusRed", "$video · trozo $pos-$hasta: HTTP ${e.responseCode} (intento ${intento + 1})")
                    runCatching { http.close() }
                    ultimo = e
                }
            }
            throw ultimo ?: java.io.IOException("YouTube no da el audio")
        }

        override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
            tal?.let { return it.read(buffer, offset, length) }
            if (length == 0) return 0
            if (pos >= fin) return C.RESULT_END_OF_INPUT
            var n = http.read(buffer, offset, length)
            if (n == C.RESULT_END_OF_INPUT) {
                // se acabó este trozo: el siguiente
                http.close()
                abrirTrozo()
                n = http.read(buffer, offset, length)
                if (n == C.RESULT_END_OF_INPUT) return C.RESULT_END_OF_INPUT
            }
            pos += n
            bytesTransferred(n)
            return n
        }

        override fun getUri(): Uri? = tal?.uri ?: url?.let { Uri.parse(it) }

        override fun getResponseHeaders(): Map<String, List<String>> = tal?.responseHeaders ?: http.responseHeaders

        override fun close() {
            tal?.let { it.close(); tal = null; return }
            try {
                http.close()
            } finally {
                if (abierta) {
                    abierta = false
                    transferEnded()
                }
                url = null
            }
        }
    }
}
