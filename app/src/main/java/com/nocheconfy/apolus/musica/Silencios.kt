// Dónde empieza a oírse y dónde se calla cada canción, para la mezcla entre canciones (Ajustes → Transición): así la
// siguiente entra mientras la de ahora se apaga, sin el silencio que traen muchas al final (ni el del principio de la
// siguiente). Se mira una sola vez por canción y en segundo plano: se descodifica su principio (hasta que suena algo,
// como mucho 8 s) y sus últimos 15 s, y se apunta en un archivo para no repetirlo. Es lo mismo que hace el motor del PC
// con el sonido que ya tiene delante.
package com.nocheconfy.apolus.musica

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.util.Log
import com.nocheconfy.apolus.datos.Cancion
import com.nocheconfy.apolus.datos.Enlazadas
import com.nocheconfy.apolus.datos.uri
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors

object Silencios {
    /** [inicioMs]: dónde empieza a oírse; [finMs]: lo último que se oye. */
    data class Bordes(val inicioMs: Long, val finMs: Long)

    /** −60 dB, como en el PC: por debajo no se oye */
    private const val UMBRAL = 0.001f
    private const val MAX_INICIO_US = 8_000_000L
    private const val COLA_US = 15_000_000L

    private val hechos = ConcurrentHashMap<Long, Bordes>()
    private val pedidos = ConcurrentHashMap.newKeySet<Long>()
    private val hilo = Executors.newSingleThreadExecutor { r ->
        Thread(r, "apolus-silencios").apply { priority = Thread.MIN_PRIORITY; isDaemon = true }
    }
    @Volatile private var archivo: File? = null

    /** Lo medido de la canción [id], o null si aún no se sabe. */
    fun de(id: Long): Bordes? = hechos[id]

    /** Mide [c] si no está medida. Solo las que están en el móvil: las de internet sin guardar o las de otro aparato
     *  no se pueden leer enteras (con esas, la mezcla cuenta con su duración). */
    fun medir(ctx: Context, c: Cancion) {
        if (hechos.containsKey(c.id) || !pedidos.add(c.id)) return
        if (c.enLinea || Enlazadas.es(c)) return
        val app = ctx.applicationContext
        val uri = c.uri
        hilo.execute {
            cargar(app)
            if (hechos.containsKey(c.id)) return@execute
            val t0 = System.nanoTime()
            val b = runCatching { analizar(app, uri) }
                .onFailure { Log.w("ApolusCruce", "no se pudo medir «${c.titulo}»: ${it.message}") }
                .getOrNull() ?: return@execute
            hechos[c.id] = b
            Log.d("ApolusCruce", "medida «${c.titulo}»: suena de ${b.inicioMs} a ${b.finMs} ms (${(System.nanoTime() - t0) / 1_000_000} ms)")
            runCatching { archivo?.appendText("${c.id} ${b.inicioMs} ${b.finMs}\n") }
        }
    }

    /** Lo medido otras veces (una línea por canción: «id inicio fin»). */
    private fun cargar(ctx: Context) {
        if (archivo != null) return
        val f = File(ctx.filesDir, "silencios1.txt")
        runCatching {
            if (f.exists()) f.forEachLine { l ->
                val p = l.split(' ')
                val id = p.getOrNull(0)?.toLongOrNull()
                val ini = p.getOrNull(1)?.toLongOrNull()
                val fin = p.getOrNull(2)?.toLongOrNull()
                if (id != null && ini != null && fin != null) hechos.putIfAbsent(id, Bordes(ini, fin))
            }
        }
        archivo = f
    }

    private fun analizar(ctx: Context, uri: Uri): Bordes? {
        val ex = MediaExtractor()
        try {
            ex.setDataSource(ctx, uri, null)
            val pista = (0 until ex.trackCount).firstOrNull {
                ex.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
            } ?: return null
            val formato = ex.getTrackFormat(pista)
            val mime = formato.getString(MediaFormat.KEY_MIME) ?: return null
            if (!formato.containsKey(MediaFormat.KEY_DURATION)) return null
            val duraUs = formato.getLong(MediaFormat.KEY_DURATION)
            if (duraUs <= 0) return null
            ex.selectTrack(pista)
            val dec = MediaCodec.createDecoderByType(mime)
            try {
                dec.configure(formato, null, null, 0)
                dec.start()
                val lector = Lector(ex, dec)
                // el principio: la primera muestra que se oye (si en 8 s no suena nada, se salta eso y ya)
                val ini = lector.recorrer(primera = true, hastaUs = MAX_INICIO_US)
                val inicioUs = if (ini >= 0) ini else MAX_INICIO_US.coerceAtMost(duraUs)
                // el final: la última que se oye en los últimos 15 s
                val desde = (duraUs - COLA_US).coerceAtLeast(0)
                ex.seekTo(desde, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
                dec.flush()
                val fin = lector.recorrer(primera = false, hastaUs = Long.MAX_VALUE)
                val finUs = (if (fin >= 0) fin else desde).coerceIn(inicioUs, duraUs)
                return Bordes(inicioUs / 1000, finUs / 1000)
            } finally {
                runCatching { dec.stop() }
                dec.release()
            }
        } finally {
            ex.release()
        }
    }

    /** Descodifica con [dec] lo que va sacando [ex] y busca dónde se oye algo. */
    private class Lector(private val ex: MediaExtractor, private val dec: MediaCodec) {
        private var hz = 44_100
        private var canales = 2
        private var flotante = false

        init {
            leerFormato(dec.outputFormat)
        }

        private fun leerFormato(f: MediaFormat) {
            if (f.containsKey(MediaFormat.KEY_SAMPLE_RATE)) hz = f.getInteger(MediaFormat.KEY_SAMPLE_RATE).coerceAtLeast(8000)
            if (f.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) canales = f.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1)
            flotante = f.containsKey(MediaFormat.KEY_PCM_ENCODING) && f.getInteger(MediaFormat.KEY_PCM_ENCODING) == AudioFormat.ENCODING_PCM_FLOAT
        }

        /** Con [primera]: el momento (µs) de la primera muestra que se oye, mirando hasta [hastaUs]. Sin ella: el de
         *  la última que se oye hasta el final. -1 si no se oye nada. */
        fun recorrer(primera: Boolean, hastaUs: Long): Long {
            // buscando la primera, no hace falta leer mucho más allá de [hastaUs] (sin ella, hasta el final)
            val limiteUs = if (primera) hastaUs + 300_000 else Long.MAX_VALUE
            val info = MediaCodec.BufferInfo()
            var sinEntrada = false
            var ultima = -1L
            var vueltas = 0
            while (vueltas++ < 200_000) {
                if (!sinEntrada) {
                    val i = dec.dequeueInputBuffer(5_000)
                    if (i >= 0) {
                        val buf = dec.getInputBuffer(i) ?: return ultima
                        val n = ex.readSampleData(buf, 0)
                        if (n < 0 || ex.sampleTime > limiteUs) {
                            dec.queueInputBuffer(i, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            sinEntrada = true
                        } else {
                            dec.queueInputBuffer(i, 0, n, ex.sampleTime, 0)
                            ex.advance()
                        }
                    }
                }
                val o = dec.dequeueOutputBuffer(info, 5_000)
                if (o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    leerFormato(dec.outputFormat)
                    continue
                }
                if (o < 0) continue
                val acaba = info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
                val out = dec.getOutputBuffer(o)
                if (out != null && info.size > 0) {
                    val m = if (primera) primeraQueSeOye(out, info) else ultimaQueSeOye(out, info)
                    if (m >= 0) {
                        val t = info.presentationTimeUs + m * 1_000_000L / hz
                        if (primera) {
                            dec.releaseOutputBuffer(o, false)
                            return t
                        }
                        ultima = t
                    }
                }
                dec.releaseOutputBuffer(o, false)
                if (acaba || (primera && info.presentationTimeUs > hastaUs)) break
            }
            return ultima
        }

        private fun alto(b: ByteBuffer, base: Int, marco: Int): Boolean {
            for (c in 0 until canales) {
                val v = if (flotante) b.getFloat(base + (marco * canales + c) * 4)
                else b.getShort(base + (marco * canales + c) * 2) / 32768f
                if (v > UMBRAL || v < -UMBRAL) return true
            }
            return false
        }

        private fun marcos(info: MediaCodec.BufferInfo) = info.size / ((if (flotante) 4 else 2) * canales)

        private fun primeraQueSeOye(out: ByteBuffer, info: MediaCodec.BufferInfo): Int {
            val b = out.order(ByteOrder.nativeOrder())
            for (m in 0 until marcos(info)) if (alto(b, info.offset, m)) return m
            return -1
        }

        private fun ultimaQueSeOye(out: ByteBuffer, info: MediaCodec.BufferInfo): Int {
            val b = out.order(ByteOrder.nativeOrder())
            for (m in marcos(info) - 1 downTo 0) if (alto(b, info.offset, m)) return m
            return -1
        }
    }
}
