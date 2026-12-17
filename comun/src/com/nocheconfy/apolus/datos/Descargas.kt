// Guardar canciones de internet en el móvil, para escucharlas sin conexión. Se bajan de una en una (en orden) a
// filesDir/guardadas/<id>.webm (o .m4a) con su portada al lado (<id>.jpg); mientras, se van escribiendo en un .part, así
// que una a medias nunca se toma por buena. Quedan dentro de Apolus (no en tu carpeta de Música) y salen en Biblioteca.
//
// Se piden como cuando suenan (FuenteRed): en trozos de 1 MB con «&range=» en la dirección y, si YouTube rechaza una
// dirección, con otra. Hasta la 0.21.1 se pedían con la cabecera Range en trozos de 2 MB, y YouTube contestaba 403 desde
// el primero: no se guardaba nada. Al guardar varias (un álbum) se avisa una vez, al acabar, no por cada canción.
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
import kotlinx.coroutines.delay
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
    private const val TROZO = 1L shl 20

    /** La tanda: lo que se ha puesto a bajar desde que no se bajaba nada (para avisar una vez al acabar). */
    private val cerrojo = Any()
    private var tanda = 0
    private var tandaBien = 0
    private var tandaCorte = 0

    /** Cómo acabó una canción: guardada, cortada por YouTube (da el principio y niega el resto) u otro fallo. */
    private enum class Final { Guardada, Corte, Fallo }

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
        if (c.red == null || c.archivo != null || EnRed.guardada(c.id) != null) return
        // la tanda y lo que se baja cambian juntos (avisar() mira las dos a la vez): si no, una que se pone a bajar justo
        // cuando acaba otra contaría en la tanda sin verse aún en camino, y el aviso diría que no se pudo guardar
        synchronized(cerrojo) {
            if (c.id in _progreso.value) return
            tanda++
            _progreso.update { it + (c.id to 0f) }
        }
        EnRed.recordar(listOf(c))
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

    private const val CORTE = "corte"

    private suspend fun bajar(ctx: Contexto, c: Cancion) {
        val v = c.red ?: return
        var final = Final.Fallo
        try {
            var a = Red.audio(v, "alta")
            var total = a.tam
            val parte = File(carpeta(ctx), "$v.part")
            parte.delete()
            var hecho = 0L
            var vez = 0
            parte.outputStream().use { salida ->
                val buf = ByteArray(64 * 1024)
                // en trozos: de un tirón YouTube lo frena a la velocidad de la canción
                while (total <= 0 || hecho < total) {
                    var con: HttpURLConnection? = null
                    for (intento in 0 until 4) {
                        // pasado el primer trozo, si tampoco vale una dirección nueva, YouTube no deja bajarla entera
                        // (da el principio y niega el resto: ver FuenteRed.CorteYoutube)
                        if (intento >= 2 && hecho > 0) throw FalloRed(CORTE)
                        if (intento > 0) {
                            // dirección caducada, o que no le gusta: otra
                            delay(longArrayOf(0, 200, 600, 1500)[intento])
                            Red.olvidarAudio(v)
                            val nueva = Red.audio(v, "alta")
                            if (nueva.tam != total) {
                                // otro archivo (otro formato): vale si aún no se ha bajado nada
                                if (hecho > 0) throw FalloRed("YouTube da otro archivo")
                                total = nueva.tam
                            }
                            a = nueva
                        }
                        val hasta = if (total > 0) minOf(total, hecho + TROZO) - 1 else -1
                        val k = (URL(if (total > 0) "${a.url}&range=$hecho-$hasta&rn=${vez++}" else a.url).openConnection() as HttpURLConnection).apply {
                            connectTimeout = 15_000
                            readTimeout = 20_000
                            setRequestProperty("User-Agent", a.agente)
                        }
                        val codigo = k.responseCode
                        if (codigo == 403 || codigo == 410) {
                            k.disconnect()
                            continue
                        }
                        if (codigo >= 400) {
                            k.disconnect()
                            throw FalloRed("HTTP $codigo")
                        }
                        con = k
                        break
                    }
                    val abierta = con ?: throw FalloRed("YouTube no da el audio")
                    var leidos = 0L
                    try {
                        abierta.inputStream.use { ent ->
                            while (true) {
                                val n = ent.read(buf)
                                if (n < 0) break
                                salida.write(buf, 0, n)
                                hecho += n
                                leidos += n
                                if (total > 0) _progreso.update { it + (c.id to (hecho.toFloat() / total).coerceIn(0f, 0.99f)) }
                            }
                        }
                    } finally {
                        abierta.disconnect()
                    }
                    if (total <= 0 || leidos == 0L) break
                }
            }
            if (total > 0 && hecho < total) throw FalloRed("Se cortó a medias")
            val ext = if (a.mime.contains("mp4") || a.mime.contains("m4a")) "m4a" else "webm"
            val archivo = File(carpeta(ctx), "$v.$ext")
            if (!reemplazar(parte, archivo)) throw FalloRed("No se pudo guardar el archivo")
            Portadas.guardar(ctx, c)
            val album = a.album?.takeIf { it.isNotBlank() } ?: c.album.ifBlank { c.titulo }
            val guardada = c.copy(
                archivo = archivo.path, album = album, albumId = EnRed.albumIdDe(album, c.artista), tipo = a.mime, kbps = a.kbps,
                anadida = System.currentTimeMillis(), carpeta = EnRed.CARPETA,
            )
            EnRed.actualizar(guardada)
            withContext(Dispatchers.Main) {
                Biblioteca.juntar()
                Mando.refrescar()
            }
            final = Final.Guardada
        } catch (e: Exception) {
            File(carpeta(ctx), "$v.part").delete()
            final = if (e.message == CORTE) Final.Corte else Final.Fallo
        } finally {
            _progreso.update { it - c.id }
            avisar(c, final)
        }
    }

    /** Una sola: cómo ha ido. Varias (un álbum): nada hasta que acaba la última, y entonces cuántas. */
    private suspend fun avisar(c: Cancion, final: Final) {
        val texto = synchronized(cerrojo) {
            when (final) {
                Final.Guardada -> tandaBien++
                Final.Corte -> tandaCorte++
                Final.Fallo -> {}
            }
            val acabada = _progreso.value.isEmpty()
            val n = tanda
            val bien = tandaBien
            val cortadas = tandaCorte
            if (acabada) {
                tanda = 0
                tandaBien = 0
                tandaCorte = 0
            }
            when {
                n <= 1 -> when (final) {
                    Final.Guardada -> "Guardada: «${c.titulo}»"
                    Final.Corte -> "YouTube no deja bajar «${c.titulo}» entera ahora mismo"
                    Final.Fallo -> "No se pudo guardar «${c.titulo}»"
                }
                !acabada -> null
                bien == n -> "Guardadas las $n canciones"
                bien == 0 -> if (cortadas == n) "YouTube no deja bajar estas canciones enteras ahora mismo" else "No se ha podido guardar ninguna"
                else -> "Guardadas $bien de $n: " +
                    if (cortadas > 0) "YouTube no deja bajar enteras las demás ahora mismo" else "las demás no se han podido guardar"
            }
        } ?: return
        withContext(Dispatchers.Main) { Avisos.decir(texto) }
    }
}
