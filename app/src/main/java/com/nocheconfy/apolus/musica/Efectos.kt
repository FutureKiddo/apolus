// El sonido de Apolus (Audio Lab): el ecualizador, los graves, el sonido 3D y el volumen extra son los efectos que
// trae Android (gratis, sin librerías), enganchados a la sesión de audio del reproductor; la velocidad y el tono los
// hace ExoPlayer. Cada móvil trae los suyos: si alguno no está, su ajuste dice que no se puede.
package com.nocheconfy.apolus.musica

import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import android.media.audiofx.LoudnessEnhancer
import android.media.audiofx.Virtualizer
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import com.nocheconfy.apolus.datos.Op

private const val LABORATORIO_PROPIO = true

object Efectos {
    private var eq: Equalizer? = null
    private var graves: BassBoost? = null
    private var tresD: Virtualizer? = null
    private var volumen: LoudnessEnhancer? = null
    private var sesion = 0

    /** Sube cada vez que cambia algo (la interfaz lo lee para redibujarse). */
    var version by mutableIntStateOf(0)
        private set

    val hayEcualizador get() = eq != null
    val hayGraves get() = graves?.strengthSupported == true
    val hay3d get() = tresD?.strengthSupported == true
    val hayVolumen get() = volumen != null

    fun conectar(sesionAudio: Int) {
        if (sesionAudio == sesion && eq != null) return
        soltar()
        sesion = sesionAudio
        // desde la 0.10 el sonido lo hace el Laboratorio de Apolus (igual en el móvil y en el PC); los efectos de
        // Android no se enganchan, para que no se sumen dos ecualizadores
        if (sesionAudio == 0 || LABORATORIO_PROPIO) return
        eq = runCatching { Equalizer(0, sesionAudio) }.getOrNull()
        graves = runCatching { BassBoost(0, sesionAudio) }.getOrNull()
        tresD = runCatching { Virtualizer(0, sesionAudio) }.getOrNull()
        volumen = runCatching { LoudnessEnhancer(sesionAudio) }.getOrNull()
        aplicar()
    }

    fun soltar() {
        for (e in listOfNotNull(eq, graves, tresD, volumen)) runCatching { e.release() }
        eq = null; graves = null; tresD = null; volumen = null
        sesion = 0
    }

    /** Pone todos los efectos como dicen los ajustes. */
    fun aplicar() {
        eq?.let { e ->
            runCatching {
                val preset = Op.eqPreset.v.toInt()
                if (preset >= 0 && preset < e.numberOfPresets) e.usePreset(preset.toShort())
                else niveles().forEachIndexed { b, n -> if (b < e.numberOfBands) e.setBandLevel(b.toShort(), n.toShort()) }
                e.enabled = Op.eq.v
            }
        }
        graves?.let { g -> runCatching { if (g.strengthSupported) g.setStrength(Op.gravesFuerza.v.toInt().toShort()); g.enabled = Op.graves.v } }
        tresD?.let { t -> runCatching { if (t.strengthSupported) t.setStrength(Op.sonido3dFuerza.v.toInt().toShort()); t.enabled = Op.sonido3d.v } }
        volumen?.let { l -> runCatching { l.setTargetGain(Op.volumenExtraMb.v.toInt()); l.enabled = Op.volumenExtra.v } }
        version++
    }

    fun ritmo(p: Player) {
        Espectro.velocidad = Op.velocidad.v.coerceIn(0.5f, 2f)
        p.playbackParameters = PlaybackParameters(Op.velocidad.v.coerceIn(0.5f, 2f), Op.tono.v.coerceIn(0.5f, 2f))
    }

    // ------------------------------------------------------------ el ecualizador, para la pantalla

    fun bandas(): Int = runCatching { eq?.numberOfBands?.toInt() }.getOrNull() ?: 0
    fun rango(): Pair<Int, Int> = runCatching { eq?.bandLevelRange?.let { it[0].toInt() to it[1].toInt() } }.getOrNull() ?: (-1500 to 1500)
    fun frecuencia(b: Int): Int = runCatching { eq?.getCenterFreq(b.toShort())?.div(1000) }.getOrNull() ?: 0
    fun presets(): List<String> = runCatching {
        val e = eq ?: return@runCatching emptyList()
        (0 until e.numberOfPresets).map { e.getPresetName(it.toShort()) }
    }.getOrNull() ?: emptyList()

    /** Los niveles de cada banda (mB): los del preset elegido o los tuyos. */
    fun niveles(): List<Int> {
        val e = eq
        val preset = Op.eqPreset.v.toInt()
        if (e != null && preset >= 0) {
            return runCatching {
                e.usePreset(preset.toShort())
                (0 until e.numberOfBands).map { e.getBandLevel(it.toShort()).toInt() }
            }.getOrDefault(emptyList())
        }
        val guardados = Op.eqNiveles.v.split(',').mapNotNull { it.trim().toIntOrNull() }
        return if (guardados.isNotEmpty()) guardados else List(bandas()) { 0 }
    }

    fun ponerNivel(banda: Int, mB: Int) {
        val n = niveles().toMutableList()
        while (n.size <= banda) n += 0
        n[banda] = mB
        Op.eqPreset.poner(-1f)
        Op.eqNiveles.poner(n.joinToString(","))
        aplicar()
    }

    fun ponerPreset(i: Int) {
        Op.eqPreset.poner(i.toFloat())
        aplicar()
    }

    /** El nombre de lo que suena ahora en el ecualizador (para la tarjeta de Audio Lab). */
    fun nombreActual(): String {
        if (!Op.eq.v) return "Apagado"
        val p = Op.eqPreset.v.toInt()
        return presets().getOrNull(p)?.let { nombrePreset(it) } ?: "Personalizado"
    }

    /** Los presets de Android vienen en inglés. */
    fun nombrePreset(n: String): String = when (n.lowercase()) {
        "normal" -> "Normal"
        "classical" -> "Clásica"
        "dance" -> "Baile"
        "flat" -> "Plano"
        "folk" -> "Folk"
        "heavy metal" -> "Metal"
        "hip hop" -> "Hip hop"
        "jazz" -> "Jazz"
        "pop" -> "Pop"
        "rock" -> "Rock"
        else -> n
    }
}
