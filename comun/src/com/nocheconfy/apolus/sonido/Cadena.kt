// La cadena del Laboratorio: por donde pasa el sonido antes de salir (en el PC antes de pasar a 16 bits; en el móvil
// dentro de ExoPlayer). Ecualizador → espacial → escenario → 8D → reverb → sonoridad → limitador. Cada parte se
// enciende y se apaga fundiéndose (40 ms), así nada chasquea al tocar los ajustes con la música sonando.
package com.nocheconfy.apolus.sonido

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.tanh

object Ecualizador {
    /** Pone las 10 bandas: la primera y la última son estantes; las del medio, campanas de una octava. */
    fun poner(f: Array<Biquad>, sr: Int, g: List<Float>) {
        for (i in 0 until 10) {
            val db = g.getOrElse(i) { 0f }.toDouble()
            when (i) {
                0 -> f[i].graves(sr, 50.0, db)
                9 -> f[i].agudos(sr, 10000.0, db)
                else -> f[i].pico(sr, Laboratorio.BANDAS[i], 1.41, db)
            }
        }
    }

    /** La curva que hace (dB) en [frecuencias]: para dibujarla y para saber cuánto bajar antes. */
    fun curva(g: List<Float>, frecuencias: DoubleArray, sr: Int = 48000): FloatArray {
        val f = Array(10) { Biquad() }
        poner(f, sr, g)
        return FloatArray(frecuencias.size) { k -> f.sumOf { it.respuestaDb(sr, frecuencias[k]) }.toFloat() }
    }

    /**
     * Lo que hay que bajar antes para que lo que sube no sature (dB, ≤ 0). Solo algo más de la mitad de lo que sube:
     * bajarlo todo hace que cualquier ajuste suene más flojo, y lo poco que se pase lo recoge el limitador del final.
     */
    fun previo(g: List<Float>): Float {
        val fs = DoubleArray(64) { 20.0 * Math.pow(1000.0, it / 63.0) }
        return -0.6f * max(0f, curva(g, fs).max())
    }
}

/** El 8D: la canción da vueltas alrededor de tu cabeza (con un poco de sala para que parezca que está ahí). */
private class OchoD(private val sr: Int) {
    private val linea = Retardo(sr / 20)
    private val oi = Oreja(sr); private val od = Oreja(sr)
    private val eco = Sala(sr).apply { ajustar(0.55f, 1.6f, 0.45f, 18f) }
    private val cola = FloatArray(2)
    private var fase = 0.0
    private var cuenta = 0

    private fun rodeo(psi: Double): Double = if (psi < PI / 2) -CABEZA * cos(psi) else CABEZA * (psi - PI / 2)

    private fun apuntar(enAltavoces: Boolean, deGolpe: Boolean) {
        val az = fase
        val dist = 1.4
        if (enAltavoces) {
            val t = (sin(az) + 1) * PI / 4
            val atras = if (cos(az) < 0) 0.82 else 1.0
            oi.apuntar(2f, (cos(t) * 1.41 * atras).toFloat(), 0f, deGolpe, sinCabeza = true)
            od.apuntar(2f, (sin(t) * 1.41 * atras).toFloat(), 0f, deGolpe, sinCabeza = true)
        } else {
            // ángulo entre el sonido y cada oreja; la oreja que mira al sonido lo oye antes y más fuerte
            val psiR = kotlin.math.acos(sin(az).coerceIn(-1.0, 1.0)); val psiL = PI - psiR
            val base = (dist - CABEZA) / SONIDO * sr - 2
            oi.apuntar(((dist + rodeo(psiL)) / SONIDO * sr - base).toFloat(), (0.72 + 0.28 * cos(psiL)).toFloat(), psiL.toFloat(), deGolpe)
            od.apuntar(((dist + rodeo(psiR)) / SONIDO * sr - base).toFloat(), (0.72 + 0.28 * cos(psiR)).toFloat(), psiR.toFloat(), deGolpe)
        }
    }

    fun procesar(l: Float, r: Float, vueltas: Float, eco: Float, enAltavoces: Boolean, sale: FloatArray) {
        val m = (l + r) * 0.5f
        linea.escribir(m)
        if (cuenta-- <= 0) {
            cuenta = 64
            fase = (fase + 2 * PI * vueltas * 64 / sr) % (2 * PI)
            apuntar(enAltavoces, false)
        }
        var a = oi.leer(linea); var b = od.leer(linea)
        if (eco > 0.01f) { this.eco.procesar(m * 0.5f, cola); a += cola[0] * eco; b += cola[1] * eco }
        sale[0] = a; sale[1] = b
    }

    fun limpiar(enAltavoces: Boolean) { linea.limpiar(); oi.limpiar(); od.limpiar(); eco.limpiar(); apuntar(enAltavoces, true) }
}

/**
 * Deja lo que sale de un efecto al mismo nivel que lo que entró (mide los dos despacio, en ~1,5 s): así mover un
 * altavoz lejos o girar la cabeza cambia dónde suena, no cuánto. En silencio no cambia nada.
 */
private class Igualador(sr: Int) {
    private var entra = 0f; private var sale = 0f; private var g = 1f
    private val k = 1f - exp(-1f / (1.5f * sr))
    private val kg = 1f - exp(-1f / (0.3f * sr))
    fun medir(xl: Float, xr: Float, yl: Float, yr: Float): Float {
        entra += (xl * xl + xr * xr - entra) * k
        sale += (yl * yl + yr * yr - sale) * k
        if (entra > 1e-7f && sale > 1e-9f) g += ((kotlin.math.sqrt(entra / sale)).coerceIn(0.4f, 4f) - g) * kg
        return g
    }
    fun limpiar() { entra = 0f; sale = 0f; g = 1f }
}

class Cadena(private val sr: Int) {
    private companion object {
        const val EQ = 0; const val ESP = 1; const val ESC = 2; const val OCHO = 3; const val REV = 4; const val SON = 5
    }

    private var visto: Lab? = null
    private val objetivo = FloatArray(6)
    private val mezcla = FloatArray(6)
    private val paso = 1f / (sr * 0.04f)

    private val eq = Array(2) { Array(10) { Biquad() } }
    private var eqPrevio = 1f
    private var eqVisto: List<Float>? = null

    // espacial
    private var anchura = 1f
    private var mono = false
    private var cruce = 0f
    private val cruceL = Retardo(64); private val cruceR = Retardo(64)
    private val cruceLp = arrayOf(UnPolo().apply { corte(sr, 700.0) }, UnPolo().apply { corte(sr, 700.0) })
    private val cruceMuestras = (0.0003f * sr)

    private val escenario = Escenario(sr)
    private val ocho = OchoD(sr)
    private val igualEsc = Igualador(sr)
    private val igualOcho = Igualador(sr)
    private var ochoVueltas = 0.12f; private var ochoProf = 0.85f; private var ochoEco = 0.3f
    private var enAltavoces = false

    private val sala = Sala(sr)
    private var salaMezcla = 0.2f

    // sonoridad
    private var refuerzo = 1f
    private var umbralDb = -12f
    private var razon = 2f
    /** el nivel medio de los últimos ~40 ms (la potencia, no los picos: así no aplasta cada golpe de la batería) */
    private var env = 0f
    private val kNivel = 1f - exp(-1f / (0.04f * sr))
    /** lo que se baja (dB), que llega en 10 ms y se suelta en 250 ms; se recalcula cada 8 muestras */
    private var bajaDb = 0f
    private var compGan = 1f
    private var cuentaComp = 0
    private val ataque = 1f - exp(-8f / (0.01f * sr))
    private val suelta = 1f - exp(-8f / (0.25f * sr))

    // el limitador del final
    private var pico = 0f
    private val bajada = 1f - exp(-1f / (0.06f * sr))

    private val t = FloatArray(2)

    /** Hay algo encendido (o apagándose): si no, la canción pasa tal cual. */
    val activo: Boolean get() = Laboratorio.ajustes.value.algo || mezcla.any { it > 0f }

    private fun configurar(l: Lab) {
        val antes = visto
        enAltavoces = l.altavoces
        objetivo[EQ] = if (l.eq) 1f else 0f
        objetivo[ESP] = if (l.espacial) 1f else 0f
        objetivo[ESC] = if (l.escenario) 1f else 0f
        objetivo[OCHO] = if (l.ochoD) 1f else 0f
        objetivo[REV] = if (l.reverb) 1f else 0f
        objetivo[SON] = if (l.sonoridad) 1f else 0f
        if (eqVisto != l.eqGanancias) {
            eqVisto = l.eqGanancias
            for (c in 0 until 2) Ecualizador.poner(eq[c], sr, l.eqGanancias)
        }
        eqPrevio = if (l.eqAuto) dbAGanancia(Ecualizador.previo(l.eqGanancias)) else 1f
        anchura = l.anchura; mono = l.mono; cruce = if (l.altavoces) 0f else l.cruce * 0.45f
        if (antes == null || antes.escena != l.escena || antes.altavoces != l.altavoces || (l.escenario && !antes.escenario)) escenario.ajustar(l.escena, l.altavoces)
        ochoVueltas = l.ochoVelocidad; ochoProf = l.ochoProfundidad; ochoEco = l.ochoEco
        if (antes == null || antes.reverbTam != l.reverbTam || antes.reverbAmortiguado != l.reverbAmortiguado)
            sala.ajustar(l.reverbTam, 0.35f + 3f * l.reverbTam * l.reverbTam + 0.4f * l.reverbTam, l.reverbAmortiguado, 8f + 24f * l.reverbTam)
        salaMezcla = l.reverbMezcla
        refuerzo = dbAGanancia(l.refuerzo)
        umbralDb = -10f - 4f * l.compresion
        razon = 2f + 6f * l.compresion
        visto = l
    }

    /** Pasa [marcos] marcos estéreo intercalados de [b] por la cadena (en su sitio). */
    fun procesar(b: FloatArray, marcos: Int) {
        val l = Laboratorio.ajustes.value
        if (l !== visto) configurar(l)
        var nada = true
        for (k in 0 until 6) {
            if (objetivo[k] > 0f && mezcla[k] == 0f) when (k) { // se enciende: empieza limpio
                ESC -> { escenario.limpiar(); igualEsc.limpiar() }
                OCHO -> { ocho.limpiar(enAltavoces); igualOcho.limpiar() }
                REV -> sala.limpiar()
                EQ -> eq.forEach { c -> c.forEach { it.limpiar() } }
                SON -> { env = 0f; bajaDb = 0f; compGan = 1f }
                else -> {}
            }
            if (objetivo[k] > 0f || mezcla[k] > 0f) nada = false
        }
        if (nada) { pico = 0f; return }

        var i = 0
        val n = marcos * 2
        while (i < n) {
            for (k in 0 until 6) {
                val o = objetivo[k]; val m = mezcla[k]
                if (m != o) mezcla[k] = if (m < o) min(o, m + paso) else max(o, m - paso)
            }
            var L = b[i]; var R = b[i + 1]

            // ecualizador
            var m = mezcla[EQ]
            if (m > 0f) {
                var a = L * eqPrevio; var c = R * eqPrevio
                val fl = eq[0]; val fr = eq[1]
                for (j in 0 until 10) { a = fl[j].procesar(a); c = fr[j].procesar(c) }
                L += (a - L) * m; R += (c - R) * m
            }

            // espacial: mono, anchura y el cruce para cascos
            m = mezcla[ESP]
            if (m > 0f) {
                val mm = (L + R) * 0.5f
                val s = if (mono) 0f else (L - R) * 0.5f * anchura
                var a = mm + s; var c = mm - s
                if (cruce > 0f) {
                    cruceL.escribir(a); cruceR.escribir(c)
                    val deR = cruceLp[0].procesar(cruceR.leer(cruceMuestras + 1f))
                    val deL = cruceLp[1].procesar(cruceL.leer(cruceMuestras + 1f))
                    val k = 1f / (1f + cruce * 0.5f)
                    a = (a + deR * cruce) * k; c = (c + deL * cruce) * k
                }
                L += (a - L) * m; R += (c - R) * m
            }

            // escenario
            m = mezcla[ESC]
            if (m > 0f) {
                escenario.procesar(L, R, t)
                val g = igualEsc.medir(L, R, t[0], t[1])
                L += (t[0] * g - L) * m; R += (t[1] * g - R) * m
            }

            // 8D
            m = mezcla[OCHO]
            if (m > 0f) {
                ocho.procesar(L, R, ochoVueltas, ochoEco, enAltavoces, t)
                val g = igualOcho.medir(L, R, t[0], t[1])
                t[0] *= g; t[1] *= g
                val p = ochoProf * m
                L += (t[0] - L) * p; R += (t[1] - R) * p
            }

            // reverb
            m = mezcla[REV]
            if (m > 0f) {
                sala.procesar((L + R) * 0.5f, t)
                val w = salaMezcla * 1.5f * m
                val seco = 1f - salaMezcla * 0.35f * m
                L = L * seco + t[0] * w; R = R * seco + t[1] * w
            }

            // sonoridad: subir y comprimir (que lo bajo suene más sin que lo fuerte se pase)
            m = mezcla[SON]
            if (m > 0f) {
                val a = L * refuerzo; val c = R * refuerzo
                env += ((a * a + c * c) * 0.5f - env) * kNivel
                if (cuentaComp-- <= 0) {
                    cuentaComp = 8
                    val nivel = 10f * log10(env + 1e-12f)
                    val objetivo = if (nivel > umbralDb) (umbralDb + (nivel - umbralDb) / razon) - nivel else 0f
                    bajaDb += (objetivo - bajaDb) * (if (objetivo < bajaDb) ataque else suelta)
                    compGan = dbAGanancia(bajaDb)
                }
                L += (a * compGan - L) * m; R += (c * compGan - R) * m
            }

            // el final: los golpes que se pasan un poco (hasta +1,5 dB) se redondean (como al masterizar: no se oye y no
            // baja el volumen de lo demás); lo que se pase más lo baja el limitador (al momento, y suelta en 60 ms)
            val x = max(abs(L), abs(R))
            pico = if (x > pico) x else pico + (x - pico) * bajada
            if (pico > 1.18f) { val g = 1.18f / pico; L *= g; R *= g }
            if (L.isNaN() || R.isNaN()) { L = 0f; R = 0f; escenario.limpiar(); sala.limpiar() }
            b[i] = suave(L); b[i + 1] = suave(R)
            i += 2
        }
    }

    private fun suave(x: Float): Float {
        val a = abs(x)
        return if (a <= 0.9f) x else kotlin.math.sign(x) * (0.9f + 0.1f * tanh((a - 0.9f) / 0.1f))
    }

    /** Al cambiar de canción o saltar: que no se oiga la cola de lo anterior. */
    fun limpiar() {
        escenario.limpiar(); ocho.limpiar(enAltavoces); sala.limpiar()
        eq.forEach { c -> c.forEach { it.limpiar() } }
        cruceL.limpiar(); cruceR.limpiar(); cruceLp.forEach { it.limpiar() }
        env = 0f; bajaDb = 0f; compGan = 1f; pico = 0f
        igualEsc.limpiar(); igualOcho.limpiar()
    }
}
