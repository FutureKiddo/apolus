// Cómo suena la música ahora, en 32 bandas (graves a la izquierda), para el visualizador, los fondos que bailan y el
// borde de luz de la letra (lo mismo que hacía el visor de Elysium para Android). Sin permiso de micrófono: el reproductor le pasa
// una copia del sonido antes de tocarlo (TeeAudioProcessor de Media3), aquí se analiza (FFT) y cada análisis se guarda
// con el momento en que va a sonar, para que lo que se ve vaya a tiempo con lo que se oye.
package com.nocheconfy.apolus.musica

import com.nocheconfy.apolus.plataforma.Reloj
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

object Espectro {
    const val BANDAS = 32
    private const val N = 1024          // muestras por análisis
    private const val PASO = 512        // cada cuántas muestras se analiza
    private const val LATENCIA_MS = 70L // lo que tarda el altavoz desde que el sonido sale del reproductor

    // ------------------------------------------------------------ lo que llega del reproductor (otro hilo)

    private var frecuencia = 44100
    private var canales = 2
    private var flotante = false
    private val ventana = FloatArray(N)
    private var llenas = 0
    private var desdeAnalisis = 0
    private var siguienteMs = 0L
    private val normalizador = Normalizador()
    private val re = FloatArray(N)
    private val im = FloatArray(N)
    private val hann = FloatArray(N) { (0.5 - 0.5 * cos(2 * PI * it / (N - 1))).toFloat() }

    /** Los análisis esperando su momento: (cuándo suena, bandas, nivel). */
    private class Trozo(var cuando: Long, val bandas: FloatArray, val nivel: Float)

    private val cola = ArrayDeque<Trozo>()
    private val cerrojo = Any()
    private var pausaDesde = 0L

    /** La velocidad de reproducción (a 1,25× el sonido se consume antes). */
    @Volatile var velocidad = 1f

    /** Cambia el sonido que llega (al empezar o al cambiar de formato): se empieza de cero. */
    fun formato(hz: Int, numCanales: Int, enFlotante: Boolean) {
        frecuencia = hz.coerceAtLeast(8000)
        canales = numCanales.coerceAtLeast(1)
        flotante = enFlotante
        llenas = 0
        desdeAnalisis = 0
        siguienteMs = 0
        synchronized(cerrojo) { cola.clear() }
    }

    /** Un trozo del sonido tal como sale hacia el altavoz (PCM de 16 bits o flotante, en el orden del sistema). */
    fun alimentar(buffer: ByteBuffer) {
        val b = buffer.duplicate().order(ByteOrder.nativeOrder())
        val float = flotante
        val bytes = if (float) 4 else 2
        val marco = bytes * canales
        while (b.remaining() >= marco) {
            var suma = 0f
            for (c in 0 until canales) suma += if (float) b.float else b.short / 32768f
            ventana[llenas % N] = suma / canales
            llenas++
            desdeAnalisis++
            if (llenas >= N && desdeAnalisis >= PASO) {
                desdeAnalisis = 0
                analizar()
            }
        }
    }

    /** Un análisis de las últimas N muestras, guardado con el momento en que va a sonar. */
    private fun analizar() {
        val inicio = llenas % N
        for (i in 0 until N) {
            re[i] = ventana[(inicio + i) % N] * hann[i]
            im[i] = 0f
        }
        fft(re, im)
        val bandas = FloatArray(BANDAS)
        val nivel = normalizador.bandas(re, im, bandas)
        // el sonido sale del reproductor de golpe (llena su búfer) y luego al ritmo de la música: cada trozo suena
        // justo después del anterior, o ya si va con retraso
        val ahora = Reloj.ms()
        val dura = (PASO * 1000L / frecuencia / velocidad.coerceIn(0.25f, 4f)).toLong().coerceAtLeast(1)
        siguienteMs = max(ahora, if (siguienteMs == 0L) ahora else siguienteMs + dura)
        synchronized(cerrojo) {
            cola.addLast(Trozo(siguienteMs + LATENCIA_MS, bandas, nivel))
            while (cola.size > 400) cola.removeFirst()
        }
    }

    /** Al pausar: lo que había en cola suena después (se corre lo que dure la pausa). */
    fun pausado() { pausaDesde = Reloj.ms() }

    fun reanudado() {
        val p = pausaDesde
        if (p == 0L) return
        pausaDesde = 0
        val corrido = Reloj.ms() - p
        synchronized(cerrojo) { for (t in cola) t.cuando += corrido }
        if (siguienteMs != 0L) siguienteMs += corrido
    }

    // ------------------------------------------------------------ lo que lee la interfaz (una vez por fotograma)

    private val objetivo = FloatArray(BANDAS)
    private val niveles = FloatArray(BANDAS)
    private val previos = FloatArray(BANDAS)
    private var pulsoObjetivo = 0f
    private var ultimoReal = 0L
    private var leidoMs = 0L
    private var ultimo = Reloj.ms()
    private var ultimoGolpe = 0L
    private var mediaGraves = 0f
    private var mediaFlujo = 0f

    var graves = 0f; private set
    var medios = 0f; private set
    var agudos = 0f; private set
    /** 1 justo en un golpe (bombo, caja…), y baja en un cuarto de segundo. */
    var golpe = 0f; private set
    /** Cuántos golpes van (para ver si hay uno nuevo). */
    var golpes = 0; private set
    var pulso = 0f; private set
    /** Sin sonido de verdad (aún no llega nada): un movimiento inventado, para que nada se quede muerto. */
    var simulado = true; private set
    /** Cuánto reacciona todo (Ajustes de la letra › Reacción). */
    var sensibilidad = 1f

    /** Los niveles de ahora, suavizados (suben rápido y bajan despacio). */
    fun leer(suena: Boolean): FloatArray {
        val ahora = Reloj.ms()
        if (ahora - leidoMs < 6) return niveles
        leidoMs = ahora
        val dt = min(0.1f, (ahora - ultimo) / 1000f)
        ultimo = ahora
        var llego = false
        synchronized(cerrojo) {
            var t: Trozo? = null
            while (cola.isNotEmpty() && cola.first().cuando <= ahora) t = cola.removeFirst()
            if (t != null) {
                System.arraycopy(t.bandas, 0, objetivo, 0, BANDAS)
                pulsoObjetivo = t.nivel
                llego = true
            }
        }
        if (llego) ultimoReal = ahora
        simulado = ahora - ultimoReal > 1500
        if (simulado) inventar(ahora)
        for (i in 0 until BANDAS) {
            val o = if (suena) min(1f, objetivo[i] * sensibilidad) else 0f
            niveles[i] = if (o > niveles[i]) niveles[i] + (o - niveles[i]) * min(1f, dt * 28) else niveles[i] - (niveles[i] - o) * min(1f, dt * 6)
        }
        val po = if (suena) min(1f, pulsoObjetivo * sensibilidad) else 0f
        pulso += (po - pulso) * min(1f, dt * if (po > pulso) 20 else 5)
        graves = media(0, 4)
        medios = media(4, 16)
        agudos = media(16, BANDAS)
        mediaGraves += (graves - mediaGraves) * min(1f, dt * 1.5f)
        // el golpe: un salto de los graves (el bombo) o de toda la mezcla a la vez
        var flujo = 0f
        for (i in 0 until BANDAS) {
            flujo += max(0f, niveles[i] - previos[i]) * if (i < 6) 1.6f else 1f
            previos[i] = niveles[i]
        }
        mediaFlujo += (flujo - mediaFlujo) * min(1f, dt * 2.5f)
        val bombo = graves > 0.16f && graves > mediaGraves * 1.22f + 0.045f
        val mezcla = flujo > 0.35f && flujo > mediaFlujo * 2.2f
        golpe = max(0f, golpe - dt * 3.5f)
        if (suena && (bombo || mezcla) && ahora - ultimoGolpe > 220) {
            golpe = min(1f, if (bombo) 0.55f + (graves - mediaGraves) * 2.5f else 0.45f + min(0.45f, flujo * 0.3f))
            ultimoGolpe = ahora
            golpes++
        }
        return niveles
    }

    /** Los niveles repartidos en [n] barras (entre las 32 bandas). */
    fun bandas(n: Int, dentro: FloatArray? = null): FloatArray {
        val r = if (dentro != null && dentro.size == n) dentro else FloatArray(n)
        for (i in 0 until n) {
            val pos = if (n == 1) 0f else i * (BANDAS - 1f) / (n - 1)
            val a = pos.toInt()
            val b = min(BANDAS - 1, a + 1)
            val f = pos - a
            r[i] = niveles[a] * (1 - f) + niveles[b] * f
        }
        return r
    }

    private fun media(desde: Int, hasta: Int): Float {
        var s = 0f
        for (i in desde until hasta) s += niveles[i]
        return s / max(1, hasta - desde)
    }

    /** Un vaivén suave con su golpe cada medio segundo, mientras no llega sonido de verdad. */
    private fun inventar(ms: Long) {
        val t = ms / 1000f
        val latido = ((ms % 500) / 500f).let { (1 - it).pow(3) }
        for (i in 0 until BANDAS) {
            val f = i / (BANDAS - 1f)
            objetivo[i] = (0.55f - f * 0.35f) * (0.5f + 0.5f * sin(t * (1.3f + f * 2.1f) + i * 0.7f)) * 0.8f + latido * (1 - f) * 0.35f
        }
        pulsoObjetivo = 0.4f + latido * 0.3f
    }

    // ------------------------------------------------------------ la FFT y las bandas

    /** FFT en el sitio (radix 2), de N puntos. */
    private fun fft(x: FloatArray, y: FloatArray) {
        val n = x.size
        var j = 0
        for (i in 1 until n) {
            var bit = n shr 1
            while (j and bit != 0) { j = j xor bit; bit = bit shr 1 }
            j = j xor bit
            if (i < j) {
                var t = x[i]; x[i] = x[j]; x[j] = t
                t = y[i]; y[i] = y[j]; y[j] = t
            }
        }
        var largo = 2
        while (largo <= n) {
            val ang = -2 * PI / largo
            val wr = cos(ang).toFloat()
            val wi = sin(ang).toFloat()
            var i = 0
            while (i < n) {
                var cr = 1f
                var ci = 0f
                for (k in 0 until largo / 2) {
                    val a = i + k
                    val b = a + largo / 2
                    val tr = x[b] * cr - y[b] * ci
                    val ti = x[b] * ci + y[b] * cr
                    x[b] = x[a] - tr; y[b] = y[a] - ti
                    x[a] += tr; y[a] += ti
                    val nr = cr * wr - ci * wi
                    ci = cr * wi + ci * wr
                    cr = nr
                }
                i += largo
            }
            largo = largo shl 1
        }
    }

    /** Las 32 bandas (repartidas como el oído: más estrechas abajo), en 0..1 respecto a lo más fuerte de hace poco. */
    private class Normalizador {
        private val mag = FloatArray(BANDAS)
        private var pico = 1f

        fun bandas(x: FloatArray, y: FloatArray, bandas: FloatArray): Float {
            val n = x.size / 2
            var mayor = 0f
            for (b in 0 until BANDAS) {
                val desde = max(1, (n - 1.0).pow(b / BANDAS.toDouble()).roundToInt())
                val hasta = max(desde + 1, (n - 1.0).pow((b + 1) / BANDAS.toDouble()).roundToInt())
                var m = 0f
                var k = desde
                while (k < hasta && k < n) { m = max(m, hypot(x[k], y[k])); k++ }
                // los agudos, algo subidos (la música tiene mucha menos energía arriba)
                m *= 10.0.pow(b * 22.0 / (BANDAS - 1) / 20).toFloat()
                mag[b] = m
                mayor = max(mayor, m)
            }
            pico = max(mayor, max(0.5f, pico * 0.9965f))  // se olvida un cuarto por segundo
            var suma = 0f
            for (b in 0 until BANDAS) {
                val db = if (mag[b] <= 1e-6f) -99f else (20 * log10(mag[b] / pico))
                bandas[b] = ((db + 33) / 33).coerceIn(0f, 1f)
                suma += bandas[b]
            }
            return min(1f, suma / BANDAS * 1.5f)
        }
    }
}
