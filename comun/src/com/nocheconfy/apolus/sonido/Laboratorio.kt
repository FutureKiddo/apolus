// Lo que tienes puesto en el Laboratorio de sonido (filesDir/laboratorio.json): el ecualizador, el escenario (tus
// altavoces de mentira dentro de una habitación), el sonido espacial, el 8D, la reverb y la sonoridad. El hilo del
// sonido lee `ajustes.value` en cada trozo: se sustituye entero (nunca se cambia por dentro), así nota los cambios.
package com.nocheconfy.apolus.sonido

import com.nocheconfy.apolus.plataforma.Contexto
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.Executors

/** Las partes en que se separa la canción para ponerlas por la habitación. */
enum class Fuente(val nombre: String, val corto: String, val color: Long) {
    Voz("Voz", "V", 0xFFF472B6),
    Centro("Centro", "C", 0xFFFBBF24),
    Izquierda("Izquierda", "I", 0xFF60A5FA),
    Derecha("Derecha", "D", 0xFF34D399),
    Ambiente("Ambiente", "A", 0xFFA78BFA),
    Graves("Graves", "G", 0xFFF87171),
}

/** Un altavoz: x de pared a pared (−1 izquierda … 1 derecha), z de atrás (−1) a delante (1), y del suelo (0) al techo (1). */
data class Altavoz(val fuente: Fuente, val x: Float, val y: Float, val z: Float, val db: Float = 0f, val mudo: Boolean = false)

/** Dónde estás tú (en las mismas medidas) y hacia dónde miras (grados; a la derecha, positivo). */
data class Oyente(val x: Float = 0f, val y: Float = 0.35f, val z: Float = -0.2f, val giro: Float = 0f)

enum class Paredes(val nombre: String, val absorcion: Float, val amortiguado: Float) {
    Blandas("Blandas", 0.5f, 0.75f),
    Madera("Madera", 0.24f, 0.45f),
    Piedra("Piedra", 0.07f, 0.18f),
}

data class Escena(
    val altavoces: List<Altavoz>,
    val oyente: Oyente,
    /** 0 = un estudio pequeño … 1 = una sala de conciertos */
    val tam: Float,
    val paredes: Paredes,
    /** cuánto se oye la sala (los rebotes y el eco) */
    val sala: Float,
    val nombre: String? = null,
) {
    /** ancho, fondo y alto en metros */
    val ancho: Float get() = 3.8f * Math.pow(5.6, tam.toDouble()).toFloat()
    val fondo: Float get() = ancho * 1.25f
    val alto: Float get() = 2.6f + 7f * Math.pow(tam.toDouble(), 1.5).toFloat()
}

data class Lab(
    val eq: Boolean = false,
    val eqGanancias: List<Float> = List(10) { 0f },
    val eqNombre: String = "Plano",
    /** bajar el volumen lo que sube el ecualizador, para que no sature */
    val eqAuto: Boolean = true,
    val escenario: Boolean = false,
    val escena: Escena = Laboratorio.ESCENAS.first().second,
    val espacial: Boolean = false,
    /** el cruce para cascos: cuánto de cada lado llega a la otra oreja (0–1) */
    val cruce: Float = 0.5f,
    /** 0 = mono … 1 = como está … 2 = el doble de ancho */
    val anchura: Float = 1f,
    val mono: Boolean = false,
    val ochoD: Boolean = false,
    /** vueltas por segundo */
    val ochoVelocidad: Float = 0.12f,
    val ochoProfundidad: Float = 0.85f,
    val ochoEco: Float = 0.3f,
    val reverb: Boolean = false,
    val reverbTam: Float = 0.5f,
    val reverbAmortiguado: Float = 0.5f,
    val reverbMezcla: Float = 0.22f,
    val reverbNombre: String = "Sala",
    val sonoridad: Boolean = false,
    /** dB que se sube */
    val refuerzo: Float = 4f,
    val compresion: Float = 0.35f,
    /** lo oyes por altavoces (no cascos): el escenario y el 8D se hacen sin «cabeza» */
    val altavoces: Boolean = false,
) {
    val algo: Boolean get() = eq || escenario || espacial || ochoD || reverb || sonoridad
}

object Laboratorio {
    val BANDAS = doubleArrayOf(31.0, 62.0, 125.0, 250.0, 500.0, 1000.0, 2000.0, 4000.0, 8000.0, 16000.0)

    val PRESETS_EQ: List<Pair<String, List<Float>>> = listOf(
        "Plano" to List(10) { 0f },
        "Graves" to listOf(6f, 5f, 4f, 2f, 0f, 0f, 0f, 0f, 0f, 0f),
        "Agudos" to listOf(0f, 0f, 0f, 0f, 0f, 1f, 2f, 4f, 5f, 6f),
        "Voces" to listOf(-2f, -2f, -1f, 1f, 3f, 4f, 3f, 2f, 0f, -1f),
        "Trap" to listOf(7f, 6f, 3f, 0f, -1f, -1f, 1f, 2f, 3f, 3f),
        "Pop" to listOf(-1f, 0f, 2f, 3f, 3f, 2f, 0f, -1f, -1f, -1f),
        "Rock" to listOf(4f, 3f, 2f, 0f, -1f, -1f, 1f, 3f, 4f, 4f),
        "Electrónica" to listOf(5f, 4f, 2f, 0f, -2f, 0f, 1f, 3f, 4f, 5f),
        "Acústica" to listOf(3f, 2f, 1f, 1f, 2f, 2f, 3f, 3f, 2f, 1f),
        "Noche" to listOf(-2f, -1f, 0f, 0f, 0f, 0f, -1f, -3f, -5f, -6f),
    )

    private fun a(f: Fuente, x: Float, y: Float, z: Float) = Altavoz(f, x, y, z)

    /** Salas hechas: dónde está cada cosa, dónde estás tú y cómo es la habitación. */
    val ESCENAS: List<Pair<String, Escena>> = listOf(
        "Estudio" to Escena(
            listOf(a(Fuente.Voz, 0f, 0.42f, 0.5f), a(Fuente.Centro, 0f, 0.3f, 0.8f), a(Fuente.Izquierda, -0.58f, 0.4f, 0.45f),
                a(Fuente.Derecha, 0.58f, 0.4f, 0.45f), a(Fuente.Ambiente, 0f, 0.72f, -0.75f), a(Fuente.Graves, 0.62f, 0.04f, 0.78f)),
            Oyente(0f, 0.38f, -0.12f), 0.15f, Paredes.Madera, 0.3f, "Estudio",
        ),
        "Salón" to Escena(
            listOf(a(Fuente.Voz, 0f, 0.36f, 0.58f), a(Fuente.Centro, 0f, 0.28f, 0.84f), a(Fuente.Izquierda, -0.76f, 0.34f, 0.6f),
                a(Fuente.Derecha, 0.76f, 0.34f, 0.6f), a(Fuente.Ambiente, 0f, 0.6f, -0.85f), a(Fuente.Graves, -0.8f, 0.04f, 0.86f)),
            Oyente(0f, 0.32f, -0.25f), 0.32f, Paredes.Blandas, 0.42f, "Salón",
        ),
        "Primera fila" to Escena(
            listOf(a(Fuente.Voz, 0f, 0.3f, 0.6f), a(Fuente.Centro, 0f, 0.26f, 0.86f), a(Fuente.Izquierda, -0.46f, 0.3f, 0.68f),
                a(Fuente.Derecha, 0.46f, 0.3f, 0.68f), a(Fuente.Ambiente, 0f, 0.65f, -0.8f), a(Fuente.Graves, 0.3f, 0.04f, 0.9f)),
            Oyente(0f, 0.2f, 0.3f), 0.62f, Paredes.Madera, 0.52f, "Primera fila",
        ),
        "En el escenario" to Escena(
            listOf(a(Fuente.Voz, 0f, 0.3f, 0.3f), a(Fuente.Centro, 0f, 0.28f, -0.45f), a(Fuente.Izquierda, -0.68f, 0.28f, 0.02f),
                a(Fuente.Derecha, 0.68f, 0.28f, 0.02f), a(Fuente.Ambiente, 0f, 0.5f, 0.9f), a(Fuente.Graves, 0.36f, 0.04f, -0.55f)),
            Oyente(0f, 0.27f, 0f), 0.45f, Paredes.Madera, 0.4f, "En el escenario",
        ),
        "Rodeado" to Escena(
            listOf(a(Fuente.Voz, 0f, 0.38f, 0.5f), a(Fuente.Centro, 0f, 0.92f, -0.32f), a(Fuente.Izquierda, -0.72f, 0.38f, -0.38f),
                a(Fuente.Derecha, 0.72f, 0.38f, -0.38f), a(Fuente.Ambiente, 0f, 0.82f, -0.72f), a(Fuente.Graves, 0.5f, 0.04f, 0.62f)),
            Oyente(0f, 0.35f, 0f), 0.3f, Paredes.Blandas, 0.38f, "Rodeado",
        ),
        "Concierto" to Escena(
            listOf(a(Fuente.Voz, 0f, 0.22f, 0.7f), a(Fuente.Centro, 0f, 0.3f, 0.9f), a(Fuente.Izquierda, -0.44f, 0.24f, 0.78f),
                a(Fuente.Derecha, 0.44f, 0.24f, 0.78f), a(Fuente.Ambiente, 0f, 0.6f, -0.3f), a(Fuente.Graves, -0.22f, 0.03f, 0.92f)),
            Oyente(0f, 0.15f, -0.35f), 0.95f, Paredes.Piedra, 0.68f, "Concierto",
        ),
    )

    /** Reverbs hechas: nombre → (tamaño, amortiguado, mezcla). */
    val PRESETS_REVERB = listOf(
        "Habitación" to Triple(0.2f, 0.6f, 0.18f),
        "Sala" to Triple(0.5f, 0.5f, 0.22f),
        "Catedral" to Triple(0.95f, 0.25f, 0.3f),
        "Placa" to Triple(0.4f, 0.15f, 0.2f),
    )

    private val _ajustes = MutableStateFlow(Lab())
    val ajustes: StateFlow<Lab> = _ajustes.asStateFlow()
    private var archivo: File? = null
    private val escritor = Executors.newSingleThreadExecutor()

    fun cargar(ctx: Contexto) {
        if (archivo != null) return
        val f = File(ctx.filesDir, "laboratorio.json")
        archivo = f
        if (f.exists()) runCatching { _ajustes.value = leer(JSONObject(f.readText())) }
    }

    /** Cambia los ajustes. Mientras arrastras algo, [guardar] = false (y al soltar, [guardarYa]). */
    fun cambiar(guardar: Boolean = true, f: (Lab) -> Lab) {
        _ajustes.value = f(_ajustes.value)
        if (guardar) guardar()
    }

    fun guardarYa() = guardar()

    private fun guardar() {
        val f = archivo ?: return
        val texto = escribir(_ajustes.value).toString()
        escritor.execute {
            runCatching {
                val tmp = File(f.parentFile, "laboratorio.json.tmp")
                tmp.writeText(texto)
                com.nocheconfy.apolus.datos.reemplazar(tmp, f)
            }
        }
    }

    private fun escribir(l: Lab): JSONObject = JSONObject()
        .put("eq", l.eq).put("eqG", JSONArray(l.eqGanancias.map { it.toDouble() })).put("eqN", l.eqNombre).put("eqA", l.eqAuto)
        .put("esc", l.escenario).put("escena", JSONObject()
            .put("alt", JSONArray().apply {
                for (a in l.escena.altavoces) put(JSONObject().put("f", a.fuente.name).put("x", a.x.toDouble()).put("y", a.y.toDouble())
                    .put("z", a.z.toDouble()).put("db", a.db.toDouble()).put("m", a.mudo))
            })
            .put("oy", JSONObject().put("x", l.escena.oyente.x.toDouble()).put("y", l.escena.oyente.y.toDouble())
                .put("z", l.escena.oyente.z.toDouble()).put("g", l.escena.oyente.giro.toDouble()))
            .put("tam", l.escena.tam.toDouble()).put("par", l.escena.paredes.name).put("sala", l.escena.sala.toDouble())
            .put("n", l.escena.nombre ?: ""))
        .put("esp", l.espacial).put("cruce", l.cruce.toDouble()).put("anch", l.anchura.toDouble()).put("mono", l.mono)
        .put("8d", l.ochoD).put("8v", l.ochoVelocidad.toDouble()).put("8p", l.ochoProfundidad.toDouble()).put("8e", l.ochoEco.toDouble())
        .put("rev", l.reverb).put("rt", l.reverbTam.toDouble()).put("ra", l.reverbAmortiguado.toDouble()).put("rm", l.reverbMezcla.toDouble())
        .put("rn", l.reverbNombre)
        .put("son", l.sonoridad).put("ref", l.refuerzo.toDouble()).put("comp", l.compresion.toDouble()).put("alt", l.altavoces)

    private fun leer(j: JSONObject): Lab {
        val d = Lab()
        fun f(k: String, def: Float) = j.optDouble(k, def.toDouble()).toFloat()
        val e = j.optJSONObject("escena")
        val escena = if (e == null) d.escena else {
            val alt = e.optJSONArray("alt")
            val lista = (0 until (alt?.length() ?: 0)).mapNotNull { i ->
                val o = alt!!.getJSONObject(i)
                val fu = runCatching { Fuente.valueOf(o.getString("f")) }.getOrNull() ?: return@mapNotNull null
                Altavoz(fu, o.optDouble("x").toFloat(), o.optDouble("y").toFloat(), o.optDouble("z").toFloat(), o.optDouble("db", 0.0).toFloat(), o.optBoolean("m"))
            }
            val oy = e.optJSONObject("oy")
            Escena(
                if (lista.size == Fuente.entries.size) lista else d.escena.altavoces,
                if (oy == null) d.escena.oyente else Oyente(oy.optDouble("x").toFloat(), oy.optDouble("y", 0.35).toFloat(), oy.optDouble("z").toFloat(), oy.optDouble("g").toFloat()),
                e.optDouble("tam", 0.15).toFloat(), runCatching { Paredes.valueOf(e.getString("par")) }.getOrDefault(Paredes.Madera),
                e.optDouble("sala", 0.3).toFloat(), e.optString("n").ifBlank { null },
            )
        }
        val g = j.optJSONArray("eqG")
        return Lab(
            j.optBoolean("eq"), if (g != null && g.length() == 10) (0 until 10).map { g.getDouble(it).toFloat() } else d.eqGanancias,
            j.optString("eqN", d.eqNombre), j.optBoolean("eqA", true),
            j.optBoolean("esc"), escena,
            j.optBoolean("esp"), f("cruce", d.cruce), f("anch", d.anchura), j.optBoolean("mono"),
            j.optBoolean("8d"), f("8v", d.ochoVelocidad), f("8p", d.ochoProfundidad), f("8e", d.ochoEco),
            j.optBoolean("rev"), f("rt", d.reverbTam), f("ra", d.reverbAmortiguado), f("rm", d.reverbMezcla), j.optString("rn", d.reverbNombre),
            j.optBoolean("son"), f("ref", d.refuerzo), f("comp", d.compresion), j.optBoolean("alt"),
        )
    }
}
