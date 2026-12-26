// Apolus en la «sesión multimedia» de Windows: lo que suena sale en el panel de volumen, en FluentFlyout y en Elysium (la
// isla, la Interfaz Ctrl+Shift+F12 y los widgets), y las teclas de música del teclado o los botones de Elysium lo manejan.
// Java no llega ahí, así que lo hace el ayudante ApolusSesion.exe (pc/sesion, en C#): aquí se le cuenta lo que suena y se
// obedece lo que pulsan fuera.
package com.nocheconfy.apolus.musica

import androidx.compose.ui.graphics.asSkiaBitmap
import com.nocheconfy.apolus.datos.Cancion
import com.nocheconfy.apolus.datos.Portadas
import com.nocheconfy.apolus.plataforma.Contexto
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image
import org.json.JSONObject
import java.io.File
import java.io.Writer
import kotlin.concurrent.thread

object SesionWindows {
    private val alcance = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var proceso: Process? = null
    private var escritor: Writer? = null
    private val portadas = HashMap<Long, String>()
    private var ultimo = ""

    /** El ayudante: junto a Apolus (instalado) o en pc/recursos/windows (mientras se programa). */
    fun ayudante(): File? = listOfNotNull(
        System.getProperty("compose.application.resources.dir")?.let { File(it, "ApolusSesion.exe") },
        File("recursos/windows/ApolusSesion.exe"), File("pc/recursos/windows/ApolusSesion.exe"),
    ).firstOrNull { it.exists() }

    fun iniciar() {
        if (proceso != null) return
        val exe = ayudante() ?: return
        val p = runCatching { ProcessBuilder(exe.path).redirectError(ProcessBuilder.Redirect.DISCARD).start() }.getOrNull() ?: return
        proceso = p
        escritor = p.outputStream.bufferedWriter(Charsets.UTF_8)
        thread(isDaemon = true, name = "Apolus-sesion") {
            runCatching {
                p.inputStream.bufferedReader(Charsets.UTF_8).forEachLine { orden -> alcance.launch { obedecer(orden.trim()) } }
            }
        }
        // lo que suena, cada vez que cambia; y la posición cada 5 s (Elysium la usa para la letra)
        alcance.launch { Mando.estado.collect { enviar(it, forzar = false) } }
        alcance.launch {
            while (true) {
                delay(5000)
                val e = Mando.estado.value
                if (e.sonando) enviar(e, forzar = true)
            }
        }
    }

    /** Lo que se pulsa fuera de Apolus (teclas de música, panel de volumen, Elysium). */
    private fun obedecer(orden: String) {
        val e = Mando.estado.value
        when {
            orden == "play" -> if (!e.sonando) Mando.alternar()
            orden == "pause" -> if (e.sonando) Mando.alternar()
            orden == "next" -> Mando.siguiente()
            orden == "prev" -> Mando.anterior()
            orden.startsWith("seek ") -> orden.substringAfter(' ').toLongOrNull()?.let { Mando.saltar(it) }
        }
        // que Windows vea el cambio aunque el estado de la interfaz sea el mismo
        alcance.launch { delay(250); enviar(Mando.estado.value, forzar = true) }
    }

    private suspend fun enviar(e: EstadoMusica, forzar: Boolean) {
        val c = e.cancion
        val j = JSONObject()
        if (c == null) j.put("s", "nada")
        else {
            j.put("t", c.titulo).put("a", c.artista).put("al", c.album)
                .put("p", portada(c).orEmpty())
                .put("s", if (e.sonando) "sonando" else "pausa")
                .put("pos", Mando.posicion()).put("dur", e.duracion)
        }
        val texto = j.toString()
        // sin cambios (salvo la posición, que se manda cuando toca) no se repite
        val sinPos = JSONObject(texto).apply { remove("pos") }.toString()
        if (!forzar && sinPos == ultimo) return
        ultimo = sinPos
        withContext(Dispatchers.IO) {
            runCatching {
                escritor?.apply { write(texto); write("\n"); flush() }
            }.onFailure { proceso = null; escritor = null }
        }
    }

    /** La portada de la canción en un .jpg (el ayudante se la pasa a Windows), una vez por canción. */
    private suspend fun portada(c: Cancion): String? {
        portadas[c.id]?.let { return it }
        val img = Portadas.cargar(Contexto.app, c, 640) ?: return null
        val f = withContext(Dispatchers.IO) {
            runCatching {
                val dir = File(Contexto.app.cacheDir, "sesion").apply { mkdirs() }
                val f = File(dir, "${c.id.toULong()}.jpg")
                if (!f.exists()) f.writeBytes(Image.makeFromBitmap(img.asSkiaBitmap()).encodeToData(EncodedImageFormat.JPEG, 90)!!.bytes)
                f.path
            }.getOrNull()
        } ?: return null
        portadas[c.id] = f
        return f
    }

    fun cerrar() {
        runCatching { escritor?.close() }
        proceso?.waitFor(1, java.util.concurrent.TimeUnit.SECONDS)
        proceso?.destroy()
        proceso = null
    }
}
