// «Odisea»: tu año en Apolus, contado en unas pantallas como el resumen de fin de año de otras apps, pero tuyo: se hace
// aquí con lo que has escuchado y no sale de tu aparato (salvo la tarjeta del final, si la compartes tú). Se abre una
// vez al año, del 1 de diciembre al 6 de enero (en enero, la del año que acaba de terminar).
//
// De dónde sale cada cosa:
//  · Lo que más escuchas y cuánto: la suma de lo escuchado en Apolus en tus aparatos enlazados, sin Spotify
//    (Escuchas.deApolus), menos lo que había al empezar el año. Para eso, la primera vez que se abre Apolus cada año se
//    guarda cómo estaba todo (filesDir/odisea/inicio-<año>.json). El primer año (sin nada guardado) cuenta todo.
//  · A qué hora, qué día, tu racha, tus meses: el diario de escuchas de este aparato (Diario.kt), que tiene cuándo.
//  · Spotify: si has traído tus datos, cuánto escuchaste allí ese año (aparte, sin mezclarlo).
package com.nocheconfy.apolus.datos

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

object Odisea {
    /** Para las capturas y las pruebas: abierta aunque no sea la época. */
    @Volatile var forzada = false

    /** Si ahora se puede ver: del 1 de diciembre al 6 de enero. */
    fun abierta(hoy: LocalDate = LocalDate.now()): Boolean =
        forzada || hoy.monthValue == 12 || (hoy.monthValue == 1 && hoy.dayOfMonth <= 6)

    /** El año de la Odisea que toca (en enero, el que acaba de terminar). */
    fun anio(hoy: LocalDate = LocalDate.now()): Int = if (hoy.monthValue == 1) hoy.year - 1 else hoy.year

    /** Cuándo se abre la próxima (para decirlo en «Tú»). */
    fun proxima(hoy: LocalDate = LocalDate.now()): LocalDate = LocalDate.of(if (hoy.monthValue == 12) hoy.year + 1 else hoy.year, 12, 1)

    // ------------------------------------------------------------ la foto de cómo empezó cada año

    private var carpeta: File? = null

    /** Al cargar lo escuchado: si este año aún no tiene su foto de inicio, se hace ahora. */
    @Synchronized
    fun alCargar(dir: File) {
        carpeta = dir
        val anio = LocalDate.now().year
        val f = File(dir, "inicio-$anio.json")
        if (f.exists()) return
        val primera = !dir.exists() || dir.list().isNullOrEmpty()
        dir.mkdirs()
        // la primera vez (Apolus nuevo o recién llegada la Odisea): todo lo escuchado cuenta para este año
        val foto = if (primera) JSONObject() else aJson(Escuchas.deApolus())
        runCatching {
            val tmp = File(dir, "inicio-$anio.json.tmp")
            tmp.writeText(foto.toString())
            reemplazar(tmp, f)
        }
    }

    /** Al borrar lo escuchado: se empieza de cero (la foto de este año, vacía). */
    @Synchronized
    fun alBorrar() {
        val dir = carpeta ?: return
        runCatching {
            dir.listFiles()?.forEach { it.delete() }
            File(dir, "inicio-${LocalDate.now().year}.json").writeText("{}")
        }
    }

    private fun aJson(m: Map<String, Escuchas.Suma>): JSONObject {
        val j = JSONObject()
        for ((k, s) in m) j.put(k, JSONObject().put("t", s.titulo).put("a", s.artista).put("n", s.veces).put("ms", s.ms)
            .apply { s.red?.let { put("r", it) }; s.portada?.let { put("p", it) }; if (s.duracion > 0) put("d", s.duracion) })
        return j
    }

    private fun leerFoto(anio: Int): Map<String, Escuchas.Suma>? {
        val f = File(carpeta ?: return null, "inicio-$anio.json")
        if (!f.exists()) return null
        return runCatching {
            val j = JSONObject(f.readText())
            val m = HashMap<String, Escuchas.Suma>()
            for (k in j.keys()) j.optJSONObject(k)?.let { o ->
                m[k] = Escuchas.Suma(o.optString("t"), o.optString("a"), o.optString("r").ifBlank { null }, o.optString("p").ifBlank { null },
                    o.optLong("d"), o.optInt("n"), o.optLong("ms"))
            }
            m
        }.getOrNull()
    }

    // ------------------------------------------------------------ el resumen

    /** Una canción de tu año: lo que trae para enseñarla y ponerla, y cuántas veces y cuánto la escuchaste. */
    data class Tema(val titulo: String, val artista: String, val red: String?, val portada: String?, val duracion: Long, val veces: Int, val ms: Long)

    /** Un artista de tu año, con su canción que más pusiste (para su foto si no hay otra). */
    data class Artista(val nombre: String, val veces: Int, val ms: Long, val muestra: Tema)

    /** Para la carrera de tus artistas: lo que sonó de cada uno cada mes (del diario de este aparato), en ms. */
    class Carrera(val artista: Artista, val porMes: LongArray)

    /**
     * Tu héroe de la Odisea: cómo escuchas, dicho con un personaje. Ulises, el que siempre busca algo nuevo; Penélope, la
     * fiel a lo suyo; las Sirenas, de noche; Aquiles, el incansable (rachas, días enteros); Orfeo, el de siempre con música.
     */
    enum class Heroe { Ulises, Penelope, Sirenas, Aquiles, Orfeo }

    class Resumen(
        val anio: Int,
        /** lo escuchado en Apolus ese año (ms) y cuántas escuchas */
        val ms: Long, val veces: Int,
        /** de más a menos (por veces): hasta 50 */
        val canciones: List<Tema>,
        /** de más a menos (por tiempo): hasta 10 */
        val artistas: List<Artista>,
        val distintas: Int, val autores: Int,
        /** del diario de este aparato: lo escuchado por hora del día (0..23) y por mes (0..11), en ms */
        val porHora: LongArray, val porMes: LongArray,
        /** tu día con más música y cuánto; los días con música; tu racha más larga de días seguidos */
        val mejorDia: Pair<LocalDate, Long>?, val dias: Int, val racha: Int,
        /** cuántas escuchas tiene el diario de ese año (pocas: no se enseña lo de horas y días) */
        val conDiario: Int,
        /** lo primero que sonó ese año, y cuándo (0 si no se sabe) */
        val primera: Tema?, val primeraCuando: Long,
        /** ese año en Spotify (si has traído tus datos), en ms; 0 si no */
        val spotifyMs: Long,
        /** lo que sonó cada día (del diario de este aparato) */
        val porDia: Map<LocalDate, Long> = emptyMap(),
        /** tus cinco artistas, mes a mes (vacía si el diario tiene poco) */
        val carrera: List<Carrera> = emptyList(),
    ) {
        val minutos: Long get() = ms / 60_000
        /** si hay bastante para contar algo */
        val hayAlgo: Boolean get() = canciones.isNotEmpty() && ms >= 60_000
        /** la hora del día con más música (o -1) */
        val horaFuerte: Int get() = if (porHora.all { it == 0L }) -1 else porHora.indices.maxBy { porHora[it] }
        val conHoras: Boolean get() = conDiario >= 15

        /** Cuánto de lo que sonó fue de noche (de 22:00 a 5:59), de 0 a 1. */
        val deNoche: Float get() {
            val total = porHora.sum()
            if (total <= 0L) return 0f
            return (listOf(22, 23, 0, 1, 2, 3, 4, 5).sumOf { porHora[it] }).toFloat() / total
        }

        /** El que más se parece a cómo escuchas (ver [Heroe]). */
        val heroe: Heroe get() {
            val notas = HashMap<Heroe, Float>()
            notas[Heroe.Orfeo] = 0.5f
            if (veces > 0) {
                val fiel = maxOf((canciones.firstOrNull()?.veces ?: 0).toFloat() / veces * 4f, (artistas.firstOrNull()?.ms ?: 0L).toFloat() / ms.coerceAtLeast(1) * 1.4f)
                notas[Heroe.Penelope] = fiel
                notas[Heroe.Ulises] = distintas.toFloat() / veces * 1.3f + (autores / 40f).coerceAtMost(1f) * 0.5f
            }
            if (conHoras) {
                notas[Heroe.Sirenas] = deNoche * 2.4f
                notas[Heroe.Aquiles] = maxOf(racha / 25f, (mejorDia?.second ?: 0L) / (5f * 3_600_000f)).coerceAtMost(1.3f)
            }
            return notas.maxBy { it.value }.key
        }
    }

    /** Hace la Odisea de [anio] (lo que tarda depende de lo escuchado: fuera del hilo de la ventana). */
    suspend fun calcular(anio: Int = anio()): Resumen = withContext(Dispatchers.Default) {
        val esteAnio = LocalDate.now().year
        val ahora = Escuchas.deApolus()
        // el final: lo de ahora (o, si ese año ya acabó, cómo empezó el siguiente)
        val fin = (if (anio < esteAnio) leerFoto(anio + 1) else null) ?: ahora
        val inicio = leerFoto(anio).orEmpty()
        val temas = fin.mapNotNull { (k, s) ->
            val b = inicio[k]
            val v = s.veces - (b?.veces ?: 0)
            val ms = s.ms - (b?.ms ?: 0)
            if (v <= 0 && ms < 30_000) null else Tema(s.titulo, s.artista, s.red, s.portada, s.duracion, v.coerceAtLeast(0), ms.coerceAtLeast(0))
        }
        val canciones = temas.sortedWith(compareByDescending<Tema> { it.veces }.thenByDescending { it.ms })
        val artistas = temas.filter { it.artista.isNotBlank() }
            .groupBy { Biblioteca.normal(Biblioteca.principal(it.artista)) }.values
            .map { g ->
                val nombre = g.groupBy { Biblioteca.principal(it.artista) }.maxBy { (_, x) -> x.sumOf { it.ms } }.key
                Artista(nombre, g.sumOf { it.veces }, g.sumOf { it.ms }, g.maxWith(compareBy<Tema> { it.veces }.thenBy { it.ms }))
            }
            .sortedByDescending { it.ms }

        // lo que tiene fecha: el diario de este aparato
        val lineas = Diario.del(anio)
        val zona = ZoneId.systemDefault()
        val porHora = LongArray(24)
        val porMes = LongArray(12)
        val porDia = HashMap<LocalDate, Long>()
        for (l in lineas) {
            val t = Instant.ofEpochMilli(l.inicio).atZone(zona)
            porHora[t.hour] += l.ms
            porMes[t.monthValue - 1] += l.ms
            porDia.merge(t.toLocalDate(), l.ms, Long::plus)
        }
        val dias = porDia.keys.sorted()
        var racha = 0
        var seguidos = 0
        var antes: LocalDate? = null
        for (d in dias) {
            seguidos = if (antes != null && antes.plusDays(1) == d) seguidos + 1 else 1
            racha = maxOf(racha, seguidos)
            antes = d
        }
        val primeraLinea = lineas.minByOrNull { it.inicio }
        val primera = primeraLinea?.let { l ->
            val k = Biblioteca.mismaCancion(l.titulo, l.artista)
            fin[k]?.let { Tema(it.titulo, it.artista, it.red, it.portada, it.duracion, 0, 0) }
                ?: Tema(l.titulo, l.artista, l.red, null, 0, 0, 0)
        }
        val spotify = Spotify.historial.value?.anios?.get(anio)?.getOrNull(0) ?: 0L

        // la carrera: tus cinco artistas, mes a mes (solo si el diario tiene de ellos en al menos tres meses)
        val cinco = artistas.take(5)
        val claves = cinco.map { Biblioteca.normal(it.nombre) }
        val meses = Array(cinco.size) { LongArray(12) }
        for (l in lineas) {
            val k = claves.indexOf(Biblioteca.normal(Biblioteca.principal(l.artista)))
            if (k >= 0) meses[k][Instant.ofEpochMilli(l.inicio).atZone(zona).monthValue - 1] += l.ms
        }
        val mesesConAlgo = (0 until 12).count { m -> meses.any { it[m] > 0 } }
        val carrera = if (cinco.size >= 3 && mesesConAlgo >= 3) cinco.mapIndexed { k, a -> Carrera(a, meses[k]) } else emptyList()

        Resumen(
            anio = anio, ms = temas.sumOf { it.ms }, veces = temas.sumOf { it.veces },
            canciones = canciones.take(50), artistas = artistas.take(10),
            distintas = temas.size, autores = artistas.size,
            porHora = porHora, porMes = porMes,
            mejorDia = porDia.maxByOrNull { it.value }?.toPair(), dias = porDia.size, racha = racha,
            conDiario = lineas.size, primera = primera, primeraCuando = primeraLinea?.inicio ?: 0L, spotifyMs = spotify,
            porDia = porDia, carrera = carrera,
        )
    }
}
