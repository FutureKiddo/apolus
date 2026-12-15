// La conexión con el servidor de amigos (Supabase): cada aparato entra de forma anónima (sin correo ni contraseña) y
// solo llama a las funciones de servidor/amigos.sql, que miran quién es. La sesión se guarda aparte (cajón «nube»),
// fuera de la copia de seguridad: una sesión no se puede copiar a otro aparato.
package com.nocheconfy.apolus.amigos

import com.nocheconfy.apolus.plataforma.Almacen
import com.nocheconfy.apolus.plataforma.Cajon
import com.nocheconfy.apolus.plataforma.Contexto
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** Algo ha ido mal, con un motivo que se puede enseñar tal cual. */
class FalloNube(motivo: String) : Exception(motivo)

internal object Nube {
    /** Si esta copia de Apolus tiene servidor de amigos (ver comun/claves-ejemplo). */
    val hay: Boolean get() = ClavesNube.URL.isNotBlank() && ClavesNube.CLAVE.isNotBlank()

    private var cajon: Cajon? = null
    private val cerrojo = Any()

    fun iniciar(ctx: Contexto) {
        if (cajon == null) cajon = Almacen.abrir(ctx, "nube")
    }

    /** Si este aparato ya ha entrado alguna vez (si no, no tiene perfil: no hace falta ni preguntar). */
    val tieneSesion: Boolean get() = cajon?.texto("refresh", "").orEmpty().isNotEmpty()

    private class Respuesta(val codigo: Int, val cuerpo: String)

    private fun pedir(ruta: String, cuerpo: JSONObject, sesion: String?): Respuesta {
        val c = URL(ClavesNube.URL + ruta).openConnection() as HttpURLConnection
        try {
            c.requestMethod = "POST"
            c.connectTimeout = 12_000
            c.readTimeout = 20_000
            c.setRequestProperty("apikey", ClavesNube.CLAVE)
            c.setRequestProperty("Content-Type", "application/json")
            if (sesion != null) c.setRequestProperty("Authorization", "Bearer $sesion")
            c.doOutput = true
            c.outputStream.use { it.write(cuerpo.toString().toByteArray()) }
            val codigo = c.responseCode
            val texto = (if (codigo in 200..299) c.inputStream else c.errorStream)?.use { it.readBytes().decodeToString() }.orEmpty()
            return Respuesta(codigo, texto)
        } finally {
            c.disconnect()
        }
    }

    /** Una sesión válida: la crea la primera vez y la renueva cuando va a caducar. */
    private fun sesion(): String = synchronized(cerrojo) {
        val k = cajon ?: throw FalloNube("Los amigos aún no están listos")
        val token = k.texto("access", "")
        val caduca = k.texto("caduca", "0").toLongOrNull() ?: 0
        if (token.isNotEmpty() && System.currentTimeMillis() < caduca - 60_000) return token
        val refresco = k.texto("refresh", "")
        val r = if (refresco.isNotEmpty()) pedir("/auth/v1/token?grant_type=refresh_token", JSONObject().put("refresh_token", refresco), null)
        else pedir("/auth/v1/signup", JSONObject(), null)
        if (r.codigo !in 200..299) {
            // la sesión ya no vale (la han borrado): la próxima vez se entra de nuevo, como un aparato nuevo
            if (refresco.isNotEmpty() && r.codigo in 400..499) { k.poner("refresh", ""); k.poner("access", "") }
            throw FalloNube("No se ha podido entrar (${r.codigo})")
        }
        val j = JSONObject(r.cuerpo)
        val nuevo = j.getString("access_token")
        k.poner("access", nuevo)
        k.poner("refresh", j.getString("refresh_token"))
        k.poner("caduca", (System.currentTimeMillis() + j.optLong("expires_in", 3600) * 1000).toString())
        nuevo
    }

    /** Llama a una función del servidor y devuelve lo que contesta (JSON en texto). Solo desde un hilo de fondo. */
    fun rpc(nombre: String, params: JSONObject = JSONObject()): String {
        if (!hay) throw FalloNube("Esta copia de Apolus no tiene servidor de amigos")
        try {
            val r = pedir("/rest/v1/rpc/$nombre", params, sesion())
            if (r.codigo !in 200..299) {
                val motivo = runCatching { JSONObject(r.cuerpo).optString("message") }.getOrNull().orEmpty()
                throw FalloNube(motivo.ifBlank { "El servidor no responde (${r.codigo})" })
            }
            return r.cuerpo
        } catch (e: IOException) {
            throw FalloNube("Sin conexión")
        }
    }
}
