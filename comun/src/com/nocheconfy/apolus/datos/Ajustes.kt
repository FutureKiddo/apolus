// Dos cosas pequeñas que se guardan en el móvil: cuánto hay que mover la letra de cada canción (cuando tu archivo es
// otra versión, p. ej. el videoclip con intro, y la letra de internet es la del single) y tus favoritas (el corazón).
package com.nocheconfy.apolus.datos

import com.nocheconfy.apolus.plataforma.Contexto
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

object Sincronias {
    private val _datos = MutableStateFlow<Map<String, Long>>(emptyMap())
    val datos: StateFlow<Map<String, Long>> = _datos.asStateFlow()
    private var archivo: File? = null

    /** Por canción y duración: si cambias el archivo por otra versión, su ajuste ya no vale. */
    fun clave(c: Cancion) = "${c.id}|${c.duracion / 1000}"

    /** Cuánto va la letra por detrás de la canción (ms): la línea que empieza en t suena en t + esto. */
    fun de(c: Cancion): Long = _datos.value[clave(c)] ?: 0L

    fun cargar(ctx: Contexto) {
        val f = File(ctx.filesDir, "sincronias.json").also { archivo = it }
        if (!f.exists()) return
        runCatching {
            val j = JSONObject(f.readText())
            _datos.value = j.keys().asSequence().associateWith { j.getLong(it) }
        }
    }

    fun exportar(): JSONObject = JSONObject(_datos.value as Map<*, *>)

    fun importar(j: JSONObject) {
        val m = j.keys().asSequence().associateWith { j.getLong(it) }
        _datos.value = m
        val f = archivo ?: return
        runCatching { f.writeText(JSONObject(m as Map<*, *>).toString()) }
    }

    fun borrar() = importar(JSONObject())

    fun poner(c: Cancion, ms: Long) {
        val m = HashMap(_datos.value)
        if (ms == 0L) m.remove(clave(c)) else m[clave(c)] = ms
        _datos.value = m
        val f = archivo ?: return
        runCatching { f.writeText(JSONObject(m as Map<*, *>).toString()) }
    }
}

object Favoritas {
    private val _datos = MutableStateFlow<Set<Long>>(emptySet())
    val datos: StateFlow<Set<Long>> = _datos.asStateFlow()
    private var archivo: File? = null

    /** Si ya se han leído (hasta entonces parece que no tienes ninguna). */
    @Volatile var leida = false
        private set

    fun cargar(ctx: Contexto) {
        val f = File(ctx.filesDir, "favoritas.json").also { archivo = it }
        if (f.exists()) runCatching {
            val a = JSONArray(f.readText())
            _datos.value = (0 until a.length()).map { a.getLong(it) }.toSet()
        }
        leida = true
    }

    fun exportar(): JSONArray = JSONArray(_datos.value.toList())

    fun importar(a: JSONArray) {
        val s = (0 until a.length()).map { a.getLong(it) }.toSet()
        _datos.value = s
        val f = archivo ?: return
        runCatching { f.writeText(JSONArray(s.toList()).toString()) }
    }

    fun alternar(id: Long) {
        val s = _datos.value.toMutableSet()
        if (!s.remove(id)) s += id
        _datos.value = s
        val f = archivo ?: return
        runCatching { f.writeText(JSONArray(s.toList()).toString()) }
    }
}
