// El diario de escuchas: cada vez que suena una canción queda una línea con cuándo empezó y cuánto la oíste. «Escuchas»
// solo guarda la suma por canción (sirve para Eco y Olimpo); el diario es lo que hace falta para el resumen del año
// (qué escuchabas en marzo, a qué hora, tu racha…).
//
// Un archivo por mes en filesDir/diario («2026-12.jsonl»), una línea por escucha, y solo se añade al final: nunca se
// reescribe lo de antes. La escucha que está sonando vive en «abierta.json» (pequeño, se reescribe cada 15 s) y se pasa
// al mes cuando cambia de canción o pasan 10 minutos sin noticias de ella (si la app se cerró, al volver a abrirla).
// Cada aparato apunta lo suyo; el resumen juntará los diarios de todos.
package com.nocheconfy.apolus.datos

import org.json.JSONObject
import java.io.File
import java.time.Instant
import java.time.ZoneId

object Diario {
    /** Pasado este rato sin sumar nada, la escucha abierta se da por terminada. */
    private const val SILENCIO = 10 * 60_000L

    private data class Abierta(val id: Long, val inicio: Long, var ultima: Long, var ms: Long, var contada: Boolean,
                               val t: String, val a: String, val r: String?)

    private var carpeta: File? = null
    private var abierta: Abierta? = null

    @Synchronized
    fun cargar(dir: File) {
        if (carpeta != null) return
        carpeta = dir.also { it.mkdirs() }
        val f = File(dir, "abierta.json")
        abierta = runCatching {
            val o = JSONObject(f.readText())
            Abierta(o.getLong("id"), o.getLong("i"), o.getLong("u"), o.getLong("ms"), o.optBoolean("c"),
                o.optString("t"), o.optString("a"), o.optString("r").ifBlank { null })
        }.getOrNull()
        if (abierta.let { it != null && System.currentTimeMillis() - it.ultima > SILENCIO }) cerrar()
    }

    /** Lo llama Escuchas.sumar cada vez que se oyen [ms] más de [c] (y con [cuenta], cuando ya cuenta como escucha). */
    @Synchronized
    fun apuntar(id: Long, c: Cancion?, ms: Long, cuenta: Boolean, titulo: String, artista: String) {
        carpeta ?: return
        val ahora = System.currentTimeMillis()
        val a = abierta
        // otra canción, mucho rato sin noticias o la misma otra vez (ya contada y vuelve a contar): escucha nueva
        val sigue = a != null && a.id == id && ahora - a.ultima < SILENCIO && !(cuenta && a.contada)
        if (!sigue) {
            if (a != null) cerrar()
            abierta = Abierta(id, ahora - ms.coerceAtLeast(0), ahora, 0, false, titulo, artista, c?.red)
        }
        abierta!!.apply {
            this.ms += ms.coerceAtLeast(0)
            ultima = ahora
            if (cuenta) contada = true
        }
        guardarAbierta()
    }

    /** Pasa la escucha abierta a su mes. */
    @Synchronized
    fun cerrar() {
        val a = abierta ?: return
        abierta = null
        val dir = carpeta ?: return
        guardarAbierta()  // ya no hay: se borra «abierta.json»
        if (a.ms < 5_000) return // un toque sin escuchar de verdad
        val mes = Instant.ofEpochMilli(a.inicio).atZone(ZoneId.systemDefault()).let { "%04d-%02d".format(it.year, it.monthValue) }
        val linea = JSONObject().put("i", a.inicio).put("ms", a.ms).put("id", a.id).put("t", a.t).put("a", a.a)
            .apply { a.r?.let { put("r", it) }; if (a.contada) put("c", 1) }
        // en segundo plano y en orden (ver Guardado), como «abierta.json»
        Guardado.hacer { File(dir, "$mes.jsonl").appendText(linea.toString() + "\n") }
    }

    /** «abierta.json» como esté al escribirlo (si ya no hay escucha abierta, se borra), en segundo plano. */
    private fun guardarAbierta() {
        val dir = carpeta ?: return
        Guardado.hacer("diario") {
            val texto = synchronized(this) {
                abierta?.let { a ->
                    JSONObject().put("id", a.id).put("i", a.inicio).put("u", a.ultima).put("ms", a.ms).put("c", a.contada)
                        .put("t", a.t).put("a", a.a).apply { a.r?.let { put("r", it) } }.toString()
                }
            }
            if (texto == null) { File(dir, "abierta.json").delete(); return@hacer }
            val tmp = File(dir, "abierta.json.tmp")
            tmp.writeText(texto)
            reemplazar(tmp, File(dir, "abierta.json"))
        }
    }

    /** Una escucha del diario, para el resumen. */
    data class Linea(val inicio: Long, val ms: Long, val id: Long, val titulo: String, val artista: String, val red: String?, val contada: Boolean)

    /** Todo lo apuntado en [anio] en este aparato (lo que está sonando incluido). */
    @Synchronized
    fun del(anio: Int): List<Linea> {
        val dir = carpeta ?: return emptyList()
        val out = ArrayList<Linea>()
        dir.listFiles { f -> f.name.startsWith("$anio-") && f.name.endsWith(".jsonl") }?.sortedBy { it.name }?.forEach { f ->
            runCatching {
                f.forEachLine { l ->
                    if (l.isBlank()) return@forEachLine
                    runCatching {
                        val o = JSONObject(l)
                        out += Linea(o.getLong("i"), o.optLong("ms"), o.optLong("id"), o.optString("t"), o.optString("a"),
                            o.optString("r").ifBlank { null }, o.optInt("c") == 1)
                    }
                }
            }
        }
        abierta?.takeIf { Instant.ofEpochMilli(it.inicio).atZone(ZoneId.systemDefault()).year == anio }?.let {
            out += Linea(it.inicio, it.ms, it.id, it.t, it.a, it.r, it.contada)
        }
        return out
    }

    /** Borrar lo escuchado (Ajustes › Comportamiento) borra también el diario de este aparato. */
    @Synchronized
    fun borrar() {
        abierta = null
        val dir = carpeta ?: return
        // después de lo que quedaba por escribir (si no, volvería a aparecer)
        Guardado.hacer { dir.listFiles()?.forEach { it.delete() } }
    }
}
