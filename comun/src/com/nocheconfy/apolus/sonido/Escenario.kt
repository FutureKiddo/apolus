// El escenario: la canción se separa en partes (voz, centro, izquierda, derecha, ambiente y graves), cada parte suena
// desde su altavoz de mentira dentro de una habitación, y tú la oyes desde donde estés, mirando hacia donde mires.
// Lo directo llega a cada oreja con su retraso y la sombra de la cabeza; luego los primeros rebotes en las seis
// paredes (fuentes imagen de primer orden) y al final la cola de la sala (con el tiempo de Sabine según su tamaño
// y sus paredes). Con «altavoces» en vez de cascos se reparte entre los dos lados sin cabeza.
package com.nocheconfy.apolus.sonido

import kotlin.math.PI
import kotlin.math.acos
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

class Escenario(private val sr: Int) {
    private companion object {
        /** 0 Voz, 1 Centro, 2 Izquierda, 3 Derecha, 4 y 5 Ambiente (dos puntos, separados), 6 Graves */
        const val N = 7
        /** los rebotes: 6 puntos (los graves no) × 6 paredes */
        const val R = 36
        /** cuánto del lado (la diferencia entre izquierda y derecha) va al ambiente */
        const val AMB = 0.38f
        const val SUAVE = 0.002f
    }

    private val lineas = Array(N) { Retardo((sr * 0.24f).toInt()) }
    private val izq = Array(N) { Oreja(sr) }
    private val der = Array(N) { Oreja(sr) }
    private val detras = Array(N) { Biquad() }
    private val arriba = Array(N) { Biquad() }
    private val detrasDb = FloatArray(N) { 99f }
    private val arribaDb = FloatArray(N) { 99f }
    private val ganancia = FloatArray(N)

    // la separación: graves | (bajo + agudo = centro) | voz
    private val gravesLp = Cruce(sr, 120.0, false)
    private val restoHp = Cruce(sr, 120.0, true)
    private val bajoLp = Cruce(sr, 300.0, false)
    private val medioHp = Cruce(sr, 300.0, true)
    private val vozLp = Cruce(sr, 4000.0, false)
    private val agudoHp = Cruce(sr, 4000.0, true)
    private val escala = sr / 48000f
    private val difusores = arrayOf(
        PasaTodo((241 * escala).toInt()), PasaTodo((83 * escala).toInt()),
        PasaTodo((337 * escala).toInt()), PasaTodo((113 * escala).toInt()),
    )

    // los rebotes: de qué punto salen, retraso y ganancia de cada oreja (lo de ahora y adonde va)
    private val rPunto = IntArray(R) { it / 6 }
    private val rdl = FloatArray(R); private val rdlM = FloatArray(R)
    private val rdr = FloatArray(R); private val rdrM = FloatArray(R)
    private val rgl = FloatArray(R); private val rglM = FloatArray(R)
    private val rgr = FloatArray(R); private val rgrM = FloatArray(R)
    private val amortL = UnPolo(); private val amortR = UnPolo()

    private val sala = Sala(sr)
    private var mojado = 0f
    private val x = FloatArray(N)
    private val cola = FloatArray(2)
    private var primera = true

    private class Camino(val dist: Float, val lx: Float, val ly: Float, val lz: Float)

    private fun idx(f: Fuente) = when (f) {
        Fuente.Voz -> 0; Fuente.Centro -> 1; Fuente.Izquierda -> 2; Fuente.Derecha -> 3; Fuente.Ambiente -> 4; Fuente.Graves -> 6
    }

    /** El camino de más (o de menos) hasta una oreja que está a [psi] del sonido (Woodworth). */
    private fun rodeo(psi: Float): Float = if (psi < PI / 2) -CABEZA * cos(psi) else CABEZA * (psi - (PI / 2).toFloat())

    /**
     * Coloca la escena. Se llama cuando cambia algo (también mientras arrastras): lo que suena se va moviendo solo
     * hasta allí en unos milisegundos.
     */
    fun ajustar(e: Escena, enAltavoces: Boolean) {
        val w = e.ancho; val d = e.fondo; val h = e.alto
        val o = e.oyente
        val ox = o.x.coerceIn(-1f, 1f) * w / 2; val oy = o.y.coerceIn(0f, 1f) * h; val oz = o.z.coerceIn(-1f, 1f) * d / 2
        val giro = Math.toRadians(o.giro.toDouble())
        val fx = sin(giro).toFloat(); val fz = cos(giro).toFloat()
        val rx = cos(giro).toFloat(); val rz = -sin(giro).toFloat()

        // dónde está cada punto (en metros)
        val px = FloatArray(N); val py = FloatArray(N); val pz = FloatArray(N)
        for (a in e.altavoces) {
            val i = idx(a.fuente)
            val g = if (a.mudo) 0f else dbAGanancia(a.db)
            fun poner(j: Int, xx: Float) {
                px[j] = xx.coerceIn(-0.98f, 0.98f) * w / 2; py[j] = a.y.coerceIn(0.02f, 0.98f) * h; pz[j] = a.z.coerceIn(-0.98f, 0.98f) * d / 2
                ganancia[j] = g
            }
            if (a.fuente == Fuente.Ambiente) { poner(4, a.x - 0.42f); poner(5, a.x + 0.42f) } else poner(i, a.x)
        }

        // lo que necesita cada camino: distancia y dónde queda (x a tu derecha, y arriba, z delante)
        fun camino(xx: Float, yy: Float, zz: Float): Camino {
            val vx = xx - ox; val vy = yy - oy; val vz = zz - oz
            val lx = vx * rx + vz * rz; val lz = vx * fx + vz * fz
            return Camino(max(0.25f, sqrt(lx * lx + vy * vy + lz * lz)), lx, vy, lz)
        }
        val directos = Array(N) { camino(px[it], py[it], pz[it]) }

        // lo más cerca suena «ya»: se quita el retraso común (así no se retrasa la canción entera)
        var base = Float.MAX_VALUE
        for (i in 0 until N) if (ganancia[i] > 0f) base = min(base, (directos[i].dist - CABEZA) / SONIDO * sr)
        if (base == Float.MAX_VALUE) base = 0f
        base = max(0f, base - 2f)

        // el nivel: la media de lo que llega se deja como estaba la canción (lo lejos suena más bajo que lo cerca)
        var suma = 0f; var cuantos = 0
        for (i in 0 until N) if (ganancia[i] > 0f) { suma += 1f / max(directos[i].dist, 0.6f); cuantos++ }
        val norma = if (cuantos == 0) 1f else (cuantos / suma).coerceIn(0.5f, 16f)

        for (i in 0 until N) {
            val c = directos[i]
            val g = ganancia[i] * norma / max(c.dist, 0.6f)
            // detrás: menos agudos; arriba: un poco de brillo hacia los 8 kHz (como hace la oreja de verdad)
            val atras = max(0f, -c.lz / c.dist)
            val db1 = -5f * atras
            if (kotlin.math.abs(db1 - detrasDb[i]) > 0.25f) { detrasDb[i] = db1; detras[i].agudos(sr, 4500.0, db1.toDouble()) }
            val db2 = (6f * c.ly / c.dist).coerceIn(-3f, 5f)
            if (kotlin.math.abs(db2 - arribaDb[i]) > 0.25f) { arribaDb[i] = db2; arriba[i].pico(sr, 8000.0, 1.4, db2.toDouble()) }
            if (enAltavoces) {
                // los graves casi no se sitúan: un «sub» en una esquina no debe tirar la canción hacia ese lado
                val (gl, gr) = reparto(c, if (i == 6) 0.25f else 1f)
                val m = c.dist / SONIDO * sr - base
                izq[i].apuntar(m, g * gl, 0f, primera, sinCabeza = true)
                der[i].apuntar(m, g * gr, 0f, primera, sinCabeza = true)
            } else {
                val psiR = acos((c.lx / c.dist).coerceIn(-1f, 1f)); val psiL = (PI - psiR).toFloat()
                izq[i].apuntar((c.dist + rodeo(psiL)) / SONIDO * sr - base, g, psiL, primera)
                der[i].apuntar((c.dist + rodeo(psiR)) / SONIDO * sr - base, g, psiR, primera)
            }
        }

        // los rebotes en las seis paredes
        val refl = kotlin.math.sqrt(1f - e.paredes.absorcion)
        val nivel = (e.sala * 1.3f).coerceIn(0f, 1.3f)
        for (k in 0 until R) {
            val i = rPunto[k]
            val (ix, iy, iz) = when (k % 6) {
                0 -> Triple(w - px[i], py[i], pz[i])
                1 -> Triple(-w - px[i], py[i], pz[i])
                2 -> Triple(px[i], py[i], d - pz[i])
                3 -> Triple(px[i], py[i], -d - pz[i])
                4 -> Triple(px[i], -py[i], pz[i])
                else -> Triple(px[i], 2 * h - py[i], pz[i])
            }
            val c = camino(ix, iy, iz)
            val g = ganancia[i] * norma * refl * nivel / max(c.dist, 0.6f)
            if (enAltavoces) {
                val (gl, gr) = reparto(c)
                val m = c.dist / SONIDO * sr - base
                rdlM[k] = m; rdrM[k] = m; rglM[k] = g * gl; rgrM[k] = g * gr
            } else {
                val psiR = acos((c.lx / c.dist).coerceIn(-1f, 1f)); val psiL = (PI - psiR).toFloat()
                rdlM[k] = (c.dist + rodeo(psiL)) / SONIDO * sr - base
                rdrM[k] = (c.dist + rodeo(psiR)) / SONIDO * sr - base
                // sin filtro por rebote (son muchos): la oreja del lado oye algo más que la otra
                rglM[k] = g * (0.68f + 0.32f * cos(psiL)); rgrM[k] = g * (0.68f + 0.32f * cos(psiR))
            }
            if (primera) { rdl[k] = rdlM[k]; rdr[k] = rdrM[k]; rgl[k] = rglM[k]; rgr[k] = rgrM[k] }
        }
        val corte = 12000.0 - 9000.0 * e.paredes.amortiguado
        amortL.corte(sr, corte); amortR.corte(sr, corte)

        // la cola: Sabine con el volumen y la superficie de la habitación
        val vol = w * d * h
        val sup = 2 * (w * d + w * h + d * h)
        val rt60 = (0.161f * vol / (sup * e.paredes.absorcion)).coerceIn(0.25f, 3.2f)
        sala.ajustar(e.tam, rt60, e.paredes.amortiguado, 6f + 28f * e.tam)
        mojado = (e.sala * 0.32f * norma).coerceAtMost(1.1f)
        primera = false
    }

    /** Con altavoces: izquierda y derecha según hacia dónde queda (potencia constante), y algo menos si está detrás. */
    private fun reparto(c: Camino, cuanto: Float = 1f): Pair<Float, Float> {
        val lx = c.lx; val lz = c.lz
        val az = atan2(lx, lz)
        val p = sin(az).coerceIn(-1f, 1f) * cuanto
        val t = (p + 1f) * (PI / 4).toFloat()
        val atras = if (lz < 0) 0.8f else 1f
        return Pair(min(1.25f, cos(t) * 1.4142f) * atras, min(1.25f, sin(t) * 1.4142f) * atras)
    }

    /** Un marco estéreo: entra [l] y [r], sale en [sale] (izquierda, derecha). */
    fun procesar(l: Float, r: Float, sale: FloatArray) {
        val m = (l + r) * 0.5f; val s = (l - r) * 0.5f
        val graves = gravesLp.procesar(m)
        val resto = restoHp.procesar(m)
        val bajo = bajoLp.procesar(resto)
        val medio = medioHp.procesar(resto)
        val voz = vozLp.procesar(medio)
        val agudo = agudoHp.procesar(medio)
        val amb = s * AMB; val lado = s * (1f - AMB)
        x[0] = voz; x[1] = bajo + agudo; x[2] = lado; x[3] = -lado
        x[4] = difusores[1].procesar(difusores[0].procesar(amb))
        x[5] = -difusores[3].procesar(difusores[2].procesar(amb))
        x[6] = graves

        var eco = 0f
        for (i in 0 until N) {
            val y = arriba[i].procesar(detras[i].procesar(x[i]))
            lineas[i].escribir(y)
            if (i < 6) eco += y * ganancia[i]
        }
        var sl = 0f; var sr2 = 0f
        for (i in 0 until N) { sl += izq[i].leer(lineas[i]); sr2 += der[i].leer(lineas[i]) }

        var rl = 0f; var rr = 0f
        for (k in 0 until R) {
            rdl[k] += (rdlM[k] - rdl[k]) * SUAVE; rdr[k] += (rdrM[k] - rdr[k]) * SUAVE
            rgl[k] += (rglM[k] - rgl[k]) * SUAVE; rgr[k] += (rgrM[k] - rgr[k]) * SUAVE
            val ln = lineas[rPunto[k]]
            rl += ln.leer(rdl[k]) * rgl[k]; rr += ln.leer(rdr[k]) * rgr[k]
        }
        sl += amortL.procesar(rl); sr2 += amortR.procesar(rr)

        if (mojado > 0.001f) {
            sala.procesar(eco * 0.3f, cola)
            sl += cola[0] * mojado; sr2 += cola[1] * mojado
        }
        sale[0] = sl; sale[1] = sr2
    }

    fun limpiar() {
        lineas.forEach { it.limpiar() }; izq.forEach { it.limpiar() }; der.forEach { it.limpiar() }
        detras.forEach { it.limpiar() }; arriba.forEach { it.limpiar() }
        gravesLp.limpiar(); restoHp.limpiar(); bajoLp.limpiar(); medioHp.limpiar(); vozLp.limpiar(); agudoHp.limpiar()
        difusores.forEach { it.limpiar() }; amortL.limpiar(); amortR.limpiar(); sala.limpiar()
    }
}
