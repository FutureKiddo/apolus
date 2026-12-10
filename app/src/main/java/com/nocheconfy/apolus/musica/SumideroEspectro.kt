// En el móvil, el sonido llega al analizador (Espectro) por el TeeAudioProcessor de Media3, antes de tocarlo.
package com.nocheconfy.apolus.musica

import androidx.media3.common.C
import androidx.media3.exoplayer.audio.TeeAudioProcessor
import java.nio.ByteBuffer

object SumideroEspectro : TeeAudioProcessor.AudioBufferSink {
    override fun flush(sampleRateHz: Int, channelCount: Int, encoding: Int) =
        Espectro.formato(sampleRateHz, channelCount, encoding == C.ENCODING_PCM_FLOAT)

    override fun handleBuffer(buffer: ByteBuffer) = Espectro.alimentar(buffer)
}
