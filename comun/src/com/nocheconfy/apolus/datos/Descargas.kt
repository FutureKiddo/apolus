// Guardar canciones de internet en el móvil, para escucharlas sin conexión. Se bajan de una en una (en orden) a
// filesDir/guardadas/<id>.webm (o .m4a) con su portada al lado (<id>.jpg); mientras, se van escribiendo en un .part, así
// que una a medias nunca se toma por buena. Quedan dentro de Apolus (no en tu carpeta de Música) y salen en Biblioteca.
package com.nocheconfy.apolus.datos

import com.nocheconfy.apolus.plataforma.Contexto
import com.nocheconfy.apolus.musica.Mando
import com.nocheconfy.apolus.red.FalloRed
import com.nocheconfy.apolus.red.Red
import com.nocheconfy.apolus.ui.Avisos
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

object Descargas {
    /** Lo que se está bajando: id → cuánto lleva (0..1; 0 también si espera su turno). */
    private val _progreso = MutableStateFlow<Map<Long, Float>>(emptyMap())
    val progreso: StateFlow<Map<Long, Float>> = _progreso.asStateFlow()

    private val alcance = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val cola = Channel<Pair<Contexto, Cancion>>(Channel.UNLIMITED)
    private const val TROZO = 2L * 1024 * 1024

    init {
        alcance.launch { for ((ctx, c) in cola) bajar(ctx, c) }
    }

    fun carpeta(ctx: Contexto) = File(ctx.filesDir, "guardadas").apply { mkdirs() }

    /** El archivo de un vídeo ya guardado, o null. */
    fun archivoDe(ctx: Contexto, video: String): File? =
        listOf("webm", "m4a").map { File(carpeta(ctx), "$video.$it") }.firstOrNull { it.exists() && it.length() > 0 }

    fun portadaDe(ctx: Contexto, video: String): File = File(carpeta(ctx), "$video.jpg")

    /** Pone [c] a bajarse (si es de internet y no está ya guardada ni en camino). */
    fun guardar(ctx: Contexto, c: Cancion) {
        if (c.red == null || c.archivo != null || EnRed.guardada(c.id) != null || c.id in _progreso.value) return
        EnRed.recordar(listOf(c))
        _progreso.update { it + (c.id to 0f) }
        cola.trySend(ctx.applicationContext to c)
    }

    fun guardarTodas(ctx: Contexto, lista: List<Cancion>): Int {
        val nuevas = lista.filter { it.red != null && it.archivo == null && EnRed.guardada(it.id) == null && it.id !in _progreso.value }
        nuevas.forEach { guardar(ctx, it) }
        return nuevas.size
    }

    /** Borra el archivo de una guardada (sigue en internet, en tu historial y en tus favoritas). */
    suspend fun borrar(ctx: Contexto, c: Cancion) {
        val v = c.red ?: return
        withContext(Dispatchers.IO) {
            listOf("webm", "m4a", "jpg", "part").forEach { File(carpeta(ctx), "$v.$it").delete() }
        }
        EnRed.quitarGuardada(c.id)
        withContext(Dispatchers.Main) {
            Biblioteca.juntar()
            Mando.refrescar()
        }
    }

    suspend fun borrarTodas(ctx: Contexto) {
        val todas = EnRed.guardadas.value
        withContext(Dispatchers.IO) { carpeta(ctx).deleteRecursively() }
        todas.forEach { EnRed.quitarGuardada(it.id) }
        withContext(Dispatchers.Main) {
            Biblioteca.juntar()
            Mando.refrescar()
        }
    }

    /** Lo que ocupan las guardadas, en bytes. */
    fun ocupan(ctx: Contexto): Long = carpeta(ctx).listFiles()?.sumOf { it.length() } ?: 0L

    private suspend fun bajar(ctx: Contexto, c: Cancion) {
        val v = c.red ?: return
        try {
            val a = Red.audio(v, "alta")
            val ext = if (a.mime.contains("mp4") || a.mime.contains("m4a")) "m4a" else "webm"
            val parte = File(carpeta(ctx), "$v.part")
            parte.delete()
            var hecho = 0L
            val total = a.tam
            parte.outputStream().use { salida ->
                val buf = ByteArray(64 * 1024)
                // en trozos: YouTube frena las descargas largas de una sola vez
                while (total <= 0 || hecho < total) {
                    val fin = if (total > 0) minOf(total, hecho + TROZO) - 1 else -1
                    val con = (URL(a.url).openConnection() as HttpURLConnection).apply {
                        connectTimeout = 15_000
                        readTimeout = 20_000
                        setRequestProperty("User-Agent", a.agente)
                        if (total > 0) setRequestProperty("Range", "bytes=$hecho-$fin")
                    }
                    val codigo = con.responseCode
                    if (codigo >= 400) throw FalloRed("HTTP $codigo")
                    var leidos = 0L
                    con.inputStream.use { ent ->
                        while (true) {
                            val n = ent.read(buf)
                            if (n < 0) break
                            salida.write(buf, 0, n)
                            hecho += n
                            leidos += n
                            if (total > 0) _progreso.update { it + (c.id to (hecho.toFloat() / total).coerceIn(0f, 0.99f)) }
                        }
                    }
                    con.disconnect()
                    if (total <= 0 || leidos == 0L) break
                }
            }
            if (total > 0 && hecho < total) throw FalloRed("Se cortó a medias")
            val final = File(carpeta(ctx), "$v.$ext")
            if (!reemplazar(parte, final)) throw FalloRed("No se pudo guardar el archivo")
            Portadas.guardar(ctx, c)
            val album = a.album?.takeIf { it.isNotBlank() } ?: c.album.ifBlank { c.titulo }
            val guardada = c.copy(
                archivo = final.path, album = album, albumId = EnRed.albumIdDe(album, c.artista), tipo = a.mime, kbps = a.kbps,
                anadida = System.currentTimeMillis(), carpeta = EnRed.CARPETA,
            )
            EnRed.actualizar(guardada)
            withContext(Dispatchers.Main) {
                Biblioteca.juntar()
                Mando.refrescar()
                Avisos.decir("Guardada: «${c.titulo}»")
            }
        } catch (e: Exception) {
            File(carpeta(ctx), "$v.part").delete()
            withContext(Dispatchers.Main) { Avisos.decir("No se pudo guardar «${c.titulo}»") }
        } finally {
            _progreso.update { it - c.id }
        }
    }
}
