// Las fotos de perfil y los banners: los tuyos y los de tus amigos.
//
// - Cada foto es un JPEG cuadrado pequeño (320 px); cada banner, uno ancho (1280×640). El servidor dice de cada perfil
//   qué versión tiene (cuándo cambió): si es la misma que ya está aquí guardada (filesDir/fotos/<perfil>-<versión>.jpg,
//   filesDir/banners/…), no se vuelve a descargar.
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

/** Unas imágenes de perfil guardadas en [nombreCarpeta], que se piden con la función [rpc] del servidor. */
open class ImagenesPerfil(private val nombreCarpeta: String, private val rpc: String, private val lado: Int, private val cuadrada: Boolean) {
    private var carpeta: File? = null
    private val memoria = ConcurrentHashMap<String, ImageBitmap>()
    /** Las que se sabe que no hay (o que no puedes ver): para no preguntar cada vez. */
    private val sinImagen = ConcurrentHashMap.newKeySet<String>()
    private val cerrojo = Mutex()

    /** Para las capturas: imágenes de mentira por perfil (y sin preguntar al servidor). */
    internal val simuladas = ConcurrentHashMap<String, ImageBitmap>()
    @Volatile internal var simulando = false

    fun iniciar(ctx: Contexto) {
        if (carpeta == null) carpeta = File(ctx.filesDir, nombreCarpeta).apply { mkdirs() }
    }

    private fun clave(id: String, v: Long) = "$id-$v"

    fun deBytes(bytes: ByteArray): ImageBitmap? = if (cuadrada) Imagenes.deBytes(bytes, lado) else Imagenes.enteraDeBytes(bytes, lado)

    /** La que ya está en memoria (sin leer nada). */
    fun enMemoria(id: String, v: Long): ImageBitmap? = simuladas[id] ?: memoria[clave(id, v)]

    /** La versión [v] de [id]: de memoria, de lo guardado o del servidor. Null si no hay o no se puede. */
    suspend fun cargar(id: String, v: Long): ImageBitmap? {
        enMemoria(id, v)?.let { return it }
        val k = clave(id, v)
        if (k in sinImagen || simulando) return null
        return cerrojo.withLock {
            memoria[k]?.let { return@withLock it }
            withContext(Dispatchers.IO) {
                val dir = carpeta ?: return@withContext null
                val f = File(dir, "$k.jpg")
                if (f.exists()) runCatching { deBytes(f.readBytes()) }.getOrNull()?.let { memoria[k] = it; return@withContext it }
                val texto = runCatching { Nube.rpc(rpc, JSONObject().put("otro", id)) }.getOrNull() ?: return@withContext null
                val j = runCatching { JSONObject(texto) }.getOrNull()
                val datos = j?.optString("datos").orEmpty()
                if (datos.isEmpty()) { sinImagen += k; return@withContext null }
                val bytes = runCatching { Base64.getDecoder().decode(datos) }.getOrNull() ?: return@withContext null
                val img = deBytes(bytes) ?: return@withContext null
                guardar(id, j!!.optLong("v", v), bytes)
                memoria[k] = img
                img
            }
        }
    }

    /** Guarda la versión [v] de [id] (y borra las suyas de antes). */
    internal fun guardar(id: String, v: Long, bytes: ByteArray) {
        val dir = carpeta ?: return
        runCatching {
            dir.listFiles()?.filter { it.name.startsWith("$id-") && it.name != "$id-$v.jpg" }?.forEach { it.delete() }
            File(dir, "$id-$v.jpg").writeBytes(bytes)
        }
        deBytes(bytes)?.let { memoria[clave(id, v)] = it }
        sinImagen.remove(clave(id, v))
    }

    /** Ya no tiene: fuera lo guardado. */
    internal fun olvidar(id: String) {
        memoria.keys.filter { it.startsWith("$id-") }.forEach { memoria.remove(it) }
        carpeta?.listFiles()?.filter { it.name.startsWith("$id-") }?.forEach { runCatching { it.delete() } }
    }

    internal fun base64(bytes: ByteArray): String = Base64.getEncoder().encodeToString(bytes)
}

object Fotos : ImagenesPerfil("fotos", "apolus_foto", 320, cuadrada = true) {
    /** El lado de las fotos que se suben (px). */
    const val LADO = 320
}

object Banners : ImagenesPerfil("banners", "apolus_banner", 1280, cuadrada = false) {
    /** El tamaño de los banners que se suben (px): 2:1, lo que se ve en el móvil (en el PC, la franja del medio). */
    const val ANCHO = 1280
    const val ALTO = 640
}
