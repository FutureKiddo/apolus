// La copia de seguridad (Ajustes › Almacenamiento): lo escuchado, tus favoritas, las sincronías de las letras y los
// ajustes, en un archivo .json que guardas donde quieras. Cada canción va con su título, artista y duración (no con
// el número que le pone Android, que en otro móvil es distinto), y al importar se busca entre tu música.
package com.nocheconfy.apolus.datos

import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.abs

object Copia {
    private fun ident(c: Cancion) = JSONObject().put("t", c.titulo).put("a", c.artista).put("d", c.duracion)

    /** El archivo entero; [extra] son los ajustes de la interfaz (estilo, etiqueta…). */
    fun crear(extra: JSONObject): String {
        val escuchas = JSONArray()
        for ((id, e) in Escuchas.datos.value) Biblioteca.cancion(id)?.let {
            escuchas.put(ident(it).put("n", e.veces).put("u", e.ultima).put("ms", e.ms))
        }
        val favoritas = JSONArray()
        for (id in Favoritas.datos.value) Biblioteca.cancion(id)?.let { favoritas.put(ident(it)) }
        val sincronias = JSONArray()
        val porClave = Biblioteca.canciones.value.associateBy { Sincronias.clave(it) }
        for ((k, ms) in Sincronias.datos.value) porClave[k]?.let { sincronias.put(ident(it).put("ms", ms)) }
        return JSONObject()
            .put("apolus", 1)
            .put("total", Escuchas.totalMs.value)
            .put("escuchas", escuchas)
            .put("favoritas", favoritas)
            .put("sincronias", sincronias)
            .put("artistas", ArtistasFavoritos.exportar())
            .put("opciones", Opciones.exportar())
            .put("interfaz", extra)
            .toString(1)
    }

    data class Resultado(val encontradas: Int, val perdidas: Int, val interfaz: JSONObject?)

    /** Pone lo del archivo (sustituye lo que había). */
    fun restaurar(texto: String): Resultado {
        val j = JSONObject(texto)
        require(j.has("apolus")) { "No es una copia de Apolus" }
        val indice = Biblioteca.canciones.value.groupBy { clave(it.titulo, it.artista) }
        var encontradas = 0
        var perdidas = 0
        fun buscar(o: JSONObject): Cancion? {
            val c = indice[clave(o.optString("t"), o.optString("a"))]?.minByOrNull { abs(it.duracion - o.optLong("d")) }
            if (c != null) encontradas++ else perdidas++
            return c
        }

        val cs = JSONObject()
        j.optJSONArray("escuchas")?.let { a ->
            for (i in 0 until a.length()) {
                val o = a.getJSONObject(i)
                buscar(o)?.let { c -> cs.put(c.id.toString(), JSONObject().put("n", o.optInt("n")).put("u", o.optLong("u")).put("ms", o.optLong("ms"))) }
            }
        }
        Escuchas.importar(JSONObject().put("total", j.optLong("total")).put("canciones", cs))

        val favs = JSONArray()
        j.optJSONArray("favoritas")?.let { a -> for (i in 0 until a.length()) buscar(a.getJSONObject(i))?.let { favs.put(it.id) } }
        Favoritas.importar(favs)

        val sinc = JSONObject()
        j.optJSONArray("sincronias")?.let { a ->
            for (i in 0 until a.length()) {
                val o = a.getJSONObject(i)
                buscar(o)?.let { sinc.put(Sincronias.clave(it), o.optLong("ms")) }
            }
        }
        Sincronias.importar(sinc)
        j.optJSONArray("artistas")?.let { ArtistasFavoritos.importar(it) }

        j.optJSONObject("opciones")?.let { Opciones.importar(it) }
        return Resultado(encontradas, perdidas, j.optJSONObject("interfaz"))
    }

    private fun clave(t: String, a: String) = Biblioteca.normal(t) + "|" + Biblioteca.normal(Biblioteca.principal(a))
}
