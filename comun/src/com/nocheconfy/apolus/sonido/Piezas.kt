// Las piezas con las que se hace el sonido del Laboratorio: filtros (las fórmulas públicas del «Audio EQ Cookbook» de
// Robert Bristow-Johnson), líneas de retardo y una cabeza: dos orejas que oyen una fuente desde donde esté (el retraso
// entre una oreja y otra y la sombra de la cabeza, con el modelo esférico de Brown y Duda, 1998). Todo es nuestro y en
// Kotlin puro: lo usan igual el móvil y el PC.
package com.nocheconfy.apolus.sonido

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

const val SONIDO = 343f
/** radio de una cabeza media, en metros */
const val CABEZA = 0.0875f

/** Un biquad en forma directa II traspuesta (en Double: los graves de 31 Hz en Float se ensucian). */
class Biquad {
    private var b0 = 1.0; private var b1 = 0.0; private var b2 = 0.0; private var a1 = 0.0; private var a2 = 0.0
    private var z1 = 0.0; private var z2 = 0.0

    fun procesar(x: Float): Float {
        val y = b0 * x + z1
        z1 = b1 * x - a1 * y + z2
        z2 = b2 * x - a2 * y
        return y.toFloat()
    }

    fun limpiar() { z1 = 0.0; z2 = 0.0 }

    private fun poner(b0: Double, b1: Double, b2: Double, a0: Double, a1: Double, a2: Double) {
        this.b0 = b0 / a0; this.b1 = b1 / a0; this.b2 = b2 / a0; this.a1 = a1 / a0; this.a2 = a2 / a0
    }

    fun plano() = poner(1.0, 0.0, 0.0, 1.0, 0.0, 0.0)

    fun pico(sr: Int, f: Double, q: Double, db: Double) {
        if (abs(db) < 0.01) return plano()
        val a = 10.0.pow(db / 40); val w = 2 * PI * f / sr; val al = sin(w) / (2 * q); val c = cos(w)
        poner(1 + al * a, -2 * c, 1 - al * a, 1 + al / a, -2 * c, 1 - al / a)
    }

    fun graves(sr: Int, f: Double, db: Double, s: Double = 0.9) {
        if (abs(db) < 0.01) return plano()
        val a = 10.0.pow(db / 40); val w = 2 * PI * f / sr; val c = cos(w)
        val al = sin(w) / 2 * sqrt((a + 1 / a) * (1 / s - 1) + 2); val r = 2 * sqrt(a) * al
        poner(a * ((a + 1) - (a - 1) * c + r), 2 * a * ((a - 1) - (a + 1) * c), a * ((a + 1) - (a - 1) * c - r),
            (a + 1) + (a - 1) * c + r, -2 * ((a - 1) + (a + 1) * c), (a + 1) + (a - 1) * c - r)
    }

    fun agudos(sr: Int, f: Double, db: Double, s: Double = 0.9) {
        if (abs(db) < 0.01) return plano()
        val a = 10.0.pow(db / 40); val w = 2 * PI * f / sr; val c = cos(w)
        val al = sin(w) / 2 * sqrt((a + 1 / a) * (1 / s - 1) + 2); val r = 2 * sqrt(a) * al
        poner(a * ((a + 1) + (a - 1) * c + r), -2 * a * ((a - 1) + (a + 1) * c), a * ((a + 1) + (a - 1) * c - r),
            (a + 1) - (a - 1) * c + r, 2 * ((a - 1) - (a + 1) * c), (a + 1) - (a - 1) * c - r)
    }

    fun pasoBajo(sr: Int, f: Double, q: Double = 0.7071) {
        val w = 2 * PI * f / sr; val al = sin(w) / (2 * q); val c = cos(w)
        poner((1 - c) / 2, 1 - c, (1 - c) / 2, 1 + al, -2 * c, 1 - al)
    }

    fun pasoAlto(sr: Int, f: Double, q: Double = 0.7071) {
        val w = 2 * PI * f / sr; val al = sin(w) / (2 * q); val c = cos(w)
        poner((1 + c) / 2, -(1 + c), (1 + c) / 2, 1 + al, -2 * c, 1 - al)
    }

    /** Cuánto deja pasar a la frecuencia [f] (en dB): para dibujar la curva del ecualizador. */
    fun respuestaDb(sr: Int, f: Double): Double {
        val w = 2 * PI * f / sr
        val cr = cos(w); val ci = -sin(w); val c2r = cos(2 * w); val c2i = -sin(2 * w)
        val nr = b0 + b1 * cr + b2 * c2r; val ni = b1 * ci + b2 * c2i
        val dr = 1 + a1 * cr + a2 * c2r; val di = a1 * ci + a2 * c2i
        return 10 * kotlin.math.log10((nr * nr + ni * ni) / (dr * dr + di * di) + 1e-30)
    }
}

/** Linkwitz-Riley de 4.º orden (dos Butterworth seguidos): el paso bajo y el alto suman plano. */
class Cruce(sr: Int, f: Double, alto: Boolean) {
    private val a = Biquad(); private val b = Biquad()
    init { if (alto) { a.pasoAlto(sr, f); b.pasoAlto(sr, f) } else { a.pasoBajo(sr, f); b.pasoBajo(sr, f) } }
    fun procesar(x: Float) = b.procesar(a.procesar(x))
    fun limpiar() { a.limpiar(); b.limpiar() }
}

/** Una línea de retardo (potencia de 2) que se lee a cualquier distancia, con interpolación lineal. */
class Retardo(maximo: Int) {
    private val buf: FloatArray
    private val mascara: Int
    private var w = 0

    init {
        var n = 1
        while (n < maximo + 4) n = n shl 1
        buf = FloatArray(n)
        mascara = n - 1
    }

    val capacidad get() = mascara - 2

    fun escribir(x: Float) { buf[w] = x; w = (w + 1) and mascara }

    /** Lo que entró hace [d] muestras (d ≥ 1; 1 = lo último que entró). */
    fun leer(d: Float): Float {
        val dd = d.coerceIn(1f, capacidad.toFloat())
        val i = dd.toInt(); val f = dd - i
        val a = buf[(w - i) and mascara]; val b = buf[(w - i - 1) and mascara]
        return a + (b - a) * f
    }

    fun leerEntero(d: Int): Float = buf[(w - d.coerceIn(1, capacidad)) and mascara]

    fun limpiar() = buf.fill(0f)
}

/**
 * Una oreja: oye una fuente (su línea de retardo) con el retraso del camino y la sombra de la cabeza. La sombra es un
 * filtro de un polo y un cero que deja pasar los agudos (o los quita) según de dónde llega el sonido. Los cambios
 * (al arrastrar algo) se hacen poco a poco, para que no chasquee.
 */
class Oreja(private val sr: Int) {
    private var retraso = 1f; private var retrasoMeta = 1f
    private var ganancia = 0f; private var gananciaMeta = 0f
    private var alfa = 1f; private var alfaMeta = 1f
    private var b0 = 1f; private var b1 = 0f; private var a1 = 0f
    private var x1 = 0f; private var y1 = 0f
    private val k: Float
    init {
        // β = 2·ω0 = 2·c/a; bilineal con K = 2·sr
        k = (2f * sr) / (2f * SONIDO / CABEZA)
        coeficientes()
    }

    /**
     * [muestras] de retraso, [g] de ganancia y [angulo] entre la fuente y el eje de esta oreja (0 = de frente a la
     * oreja, π = del otro lado de la cabeza).
     */
    fun apuntar(muestras: Float, g: Float, angulo: Float, deGolpe: Boolean = false, sinCabeza: Boolean = false) {
        retrasoMeta = muestras
        gananciaMeta = g
        // α: 2 de frente a la oreja (agudos un poco arriba), 0,1 a 150° (la sombra), y algo de vuelta detrás
        val grados = Math.toDegrees(angulo.toDouble()).toFloat().coerceIn(0f, 180f)
        alfaMeta = if (sinCabeza) 1f else (1.05f + 0.95f * cos(Math.toRadians(grados / 150.0 * 180.0)).toFloat())
        if (deGolpe) { retraso = retrasoMeta; ganancia = gananciaMeta; alfa = alfaMeta; coeficientes() }
    }

    private fun coeficientes() {
        val d = 1f + k
        b0 = (1f + alfa * k) / d; b1 = (1f - alfa * k) / d; a1 = (1f - k) / d
    }

    fun leer(r: Retardo): Float {
        // cada muestra se acerca un poco a donde tiene que estar (≈ 20 ms)
        retraso += (retrasoMeta - retraso) * 0.002f
        ganancia += (gananciaMeta - ganancia) * 0.002f
        if (abs(alfaMeta - alfa) > 1e-4f) { alfa += (alfaMeta - alfa) * 0.01f; coeficientes() }
        val x = r.leer(retraso) * ganancia
        val y = b0 * x + b1 * x1 - a1 * y1 + 1e-20f
        x1 = x; y1 = y
        return y
    }

    fun limpiar() { x1 = 0f; y1 = 0f }
}

/** Un filtro de un polo (el «amortiguado» de las paredes: quita agudos poco a poco). */
class UnPolo {
    private var y = 0f
    var a = 1f
    fun procesar(x: Float): Float { y += a * (x - y) + 1e-20f; return y }
    fun limpiar() { y = 0f }
    fun corte(sr: Int, f: Double) { a = (1 - kotlin.math.exp(-2 * PI * f / sr)).toFloat() }
}

/**
 * Una sala: 8 líneas que se realimentan mezcladas (una «feedback delay network» con matriz de Householder), con su
 * amortiguado en cada vuelta. [rt60] es lo que tarda el eco en bajar 60 dB. La entrada es mono y la salida estéreo
 * (cada lado suma líneas distintas, así suena ancha).
 */
class Sala(private val sr: Int) {
    private val bases = intArrayOf(1031, 1327, 1523, 1777, 2053, 2281, 2539, 2803)
    private val lineas = Array(8) { Retardo(9000) }
    private val largos = IntArray(8)
    private val g = FloatArray(8)
    private val amort = Array(8) { UnPolo() }
    private val antes = Retardo(sr / 8)
    private var predelay = 1
    private val difusores = Array(2) { Retardo(1200) }
    private val o = FloatArray(8)

    fun ajustar(tam: Float, rt60: Float, amortiguado: Float, predelayMs: Float) {
        val escala = (0.55f + 1.6f * tam) * sr / 48000f
        for (i in 0 until 8) {
            largos[i] = (bases[i] * escala).toInt().coerceIn(64, lineas[i].capacidad)
            g[i] = 10f.pow(-3f * largos[i] / (rt60.coerceIn(0.15f, 6f) * sr))
            amort[i].corte(sr, 9000.0 - 7000.0 * amortiguado.coerceIn(0f, 1f))
        }
        predelay = (predelayMs * sr / 1000f).toInt().coerceIn(1, antes.capacidad)
    }

    /** Mete [x] (mono) y deja el eco en [sale] (izquierda, derecha). */
    fun procesar(x: Float, sale: FloatArray) {
        antes.escribir(x)
        val entra = antes.leerEntero(predelay)
        var suma = 0f
        for (i in 0 until 8) { o[i] = amort[i].procesar(lineas[i].leerEntero(largos[i])) * g[i]; suma += o[i] }
        val h = suma * 0.25f
        for (i in 0 until 8) lineas[i].escribir(o[i] - h + entra * 0.35f)
        var l = o[0] - o[2] + o[4] - o[6] + 0.5f * (o[1] - o[5])
        var r = o[1] - o[3] + o[5] - o[7] + 0.5f * (o[2] - o[6])
        // dos difusores (pasa-todo) para que no suene a «muelle»
        l = pasaTodo(difusores[0], l, 347); r = pasaTodo(difusores[1], r, 419)
        sale[0] = l * 0.5f; sale[1] = r * 0.5f
    }

    private fun pasaTodo(d: Retardo, x: Float, n: Int): Float {
        val v = d.leerEntero(n)
        val w = x + 0.5f * v
        d.escribir(w)
        return v - 0.5f * w
    }

    fun limpiar() { lineas.forEach { it.limpiar() }; amort.forEach { it.limpiar() }; antes.limpiar(); difusores.forEach { it.limpiar() } }
}

fun dbAGanancia(db: Float): Float = 10f.pow(db / 20f)

/** Un pasa-todo (Schroeder): no cambia el color, desordena la fase. Para que dos copias de lo mismo no suenen iguales. */
class PasaTodo(private val n: Int, private val g: Float = 0.5f) {
    private val d = Retardo(n + 2)
    fun procesar(x: Float): Float {
        val v = d.leerEntero(n)
        val w = x + g * v
        d.escribir(w)
        return v - g * w
    }
    fun limpiar() = d.limpiar()
}
