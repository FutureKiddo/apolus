// Las fotos de perfil: la tuya y las de tus amigos.
//
// - Cada foto es un JPEG cuadrado pequeño (320 px). El servidor dice de cada perfil qué versión tiene (cuándo cambió):
//   si es la misma que ya está aquí guardada (filesDir/fotos/<perfil>-<versión>.jpg), no se vuelve a descargar.
// - Al cambiar, la vieja se borra.
package com.nocheconfy.apolus.amigos

import androidx.compose.ui.graphics.ImageBitmap
import com.nocheconfy.apolus.plataforma.Contexto
import com.nocheconfy.apolus.plataforma.Imagenes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.util.Base64
import java.util.concurrent.ConcurrentHashMap

object Fotos {
    /** El lado de las fotos que se suben (px). */
    const val LADO = 320

    private var carpeta: File? = null
    private val memoria = ConcurrentHashMap<String, ImageBitmap>()
    /** Las que se sabe que no hay (o que no puedes ver): para no preguntar cada vez. */
    private val sinFoto = ConcurrentHashMap.newKeySet<String>()
    private val cerrojo = Mutex()

    /** Para las capturas: fotos de mentira por perfil (y sin preguntar al servidor). */
    internal val simuladas = ConcurrentHashMap<String, ImageBitmap>()
    @Volatile internal var simulando = false

    fun iniciar(ctx: Contexto) {
        if (carpeta == null) carpeta = File(ctx.filesDir, "fotos").apply { mkdirs() }
    }

    private fun clave(id: String, v: Long) = "$id-$v"

    /** La que ya está en memoria (sin leer nada). */
    fun enMemoria(id: String, v: Long): ImageBitmap? = simuladas[id] ?: memoria[clave(id, v)]

    /** La foto [v] de [id]: de memoria, de lo guardado o del servidor. Null si no hay o no se puede. */
    suspend fun cargar(id: String, v: Long): ImageBitmap? {
        enMemoria(id, v)?.let { return it }
        val k = clave(id, v)
        if (k in sinFoto || simulando) return null
        return cerrojo.withLock {
            memoria[k]?.let { return@withLock it }
            withContext(Dispatchers.IO) {
                val dir = carpeta ?: return@withContext null
                val f = File(dir, "$k.jpg")
                if (f.exists()) runCatching { Imagenes.deBytes(f.readBytes(), LADO) }.getOrNull()?.let { memoria[k] = it; return@withContext it }
                val texto = runCatching { Nube.rpc("apolus_foto", JSONObject().put("otro", id)) }.getOrNull() ?: return@withContext null
                val j = runCatching { JSONObject(texto) }.getOrNull()
                val datos = j?.optString("datos").orEmpty()
                if (datos.isEmpty()) { sinFoto += k; return@withContext null }
                val bytes = runCatching { Base64.getDecoder().decode(datos) }.getOrNull() ?: return@withContext null
                val img = Imagenes.deBytes(bytes, LADO) ?: return@withContext null
                guardar(id, j!!.optLong("v", v), bytes)
                memoria[k] = img
                img
            }
        }
    }

    /** Guarda la foto [v] de [id] (y borra las suyas de antes). */
    internal fun guardar(id: String, v: Long, bytes: ByteArray) {
        val dir = carpeta ?: return
        runCatching {
            dir.listFiles()?.filter { it.name.startsWith("$id-") && it.name != "$id-$v.jpg" }?.forEach { it.delete() }
            File(dir, "$id-$v.jpg").writeBytes(bytes)
        }
        Imagenes.deBytes(bytes, LADO)?.let { memoria[clave(id, v)] = it }
        sinFoto.remove(clave(id, v))
    }

    /** Ya no tiene foto: fuera lo guardado. */
    internal fun olvidar(id: String) {
        memoria.keys.filter { it.startsWith("$id-") }.forEach { memoria.remove(it) }
        carpeta?.listFiles()?.filter { it.name.startsWith("$id-") }?.forEach { runCatching { it.delete() } }
    }

    internal fun base64(bytes: ByteArray): String = Base64.getEncoder().encodeToString(bytes)
}
