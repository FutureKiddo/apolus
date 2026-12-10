// El Laboratorio dentro de ExoPlayer: recibe el sonido ya descodificado (16 bits, mono o estéreo), lo pasa por la
// cadena (ecualizador, escenario, 8D…) y lo devuelve en estéreo de 16 bits, que es lo que necesitan después la
// velocidad y el tono (Sonic). Siempre está puesto: si no hay nada encendido solo copia, y así encender algo se oye
// al momento sin esperar a la siguiente canción.
package com.nocheconfy.apolus.musica

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import com.nocheconfy.apolus.sonido.Cadena
import java.nio.ByteBuffer

@UnstableApi
class ProcesadorLab : BaseAudioProcessor() {
    private var cadena: Cadena? = null
    private var hz = 0
    private var canales = 2
    private var flot = FloatArray(0)

    override fun onConfigure(entrada: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (entrada.encoding != C.ENCODING_PCM_16BIT || entrada.channelCount !in 1..2) return AudioProcessor.AudioFormat.NOT_SET
        return AudioProcessor.AudioFormat(entrada.sampleRate, 2, C.ENCODING_PCM_16BIT)
    }

    override fun onFlush(streamMetadata: AudioProcessor.StreamMetadata) {
        canales = inputAudioFormat.channelCount
        val sr = inputAudioFormat.sampleRate
        if (sr <= 0) return
        val c = cadena
        // al saltar o cambiar de canción, que no se oiga la cola de lo de antes
        if (c == null || hz != sr) { cadena = Cadena(sr); hz = sr } else c.limpiar()
    }

    override fun onReset() {
        cadena = null
        hz = 0
    }

    override fun queueInput(entrada: ByteBuffer) {
        val bytes = entrada.remaining()
        if (bytes == 0) return
        val marcos = bytes / (2 * canales)
        val sale = replaceOutputBuffer(marcos * 4)
        val c = cadena
        if ((c == null || !c.activo) && canales == 2) {
            sale.put(entrada)
        } else {
            if (flot.size < marcos * 2) flot = FloatArray(marcos * 2)
            val f = flot
            var p = entrada.position()
            if (canales == 2) {
                for (i in 0 until marcos * 2) { f[i] = entrada.getShort(p) / 32768f; p += 2 }
            } else {
                for (i in 0 until marcos) { val v = entrada.getShort(p) / 32768f; f[2 * i] = v; f[2 * i + 1] = v; p += 2 }
            }
            entrada.position(entrada.limit())
            if (c != null && c.activo) c.procesar(f, marcos)
            for (i in 0 until marcos * 2) {
                val v = (f[i] * 32767f).toInt().coerceIn(-32768, 32767)
                sale.putShort(v.toShort())
            }
        }
        sale.flip()
    }
}
