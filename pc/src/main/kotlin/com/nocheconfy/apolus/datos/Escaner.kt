// Tu música del PC: la carpeta Música (o la que elijas en Ajustes), leída con sus etiquetas (título, artista, álbum,
// pista, portada) gracias a jaudiotagger; lo que no entiende (opus, webm…) se le pregunta a ffprobe. Lo leído se apunta
// en %APPDATA%\Apolus\biblioteca-pc.json para que la siguiente vez abra al momento (solo se relee lo que ha cambiado).
package com.nocheconfy.apolus.datos

import com.nocheconfy.apolus.musica.Motor
import com.nocheconfy.apolus.plataforma.Contexto
import org.jaudiotagger.audio.AudioFileIO
import org.jaudiotagger.tag.FieldKey
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.logging.Level
import java.util.logging.Logger

object Escaner {
    /** jaudiotagger escribe mucho por consola: se calla (se guarda el Logger, si no Java olvida el ajuste). */
    private val callado = Logger.getLogger("org.jaudiotagger").also { it.level = Level.OFF }
    private val EXTENSIONES = setOf("mp3", "flac", "m4a", "aac", "ogg", "oga", "opus", "wav", "wma", "aiff", "aif", "webm", "mka")

    /** La carpeta de tu música (Ajustes › Comportamiento › Carpeta de música; si no, la de Windows). */
    fun carpeta(): File = Op.carpetaMusica.v.takeIf { it.isNotBlank() }?.let { File(it) }
        ?: File(System.getProperty("user.home"), "Music")

    fun leer(ctx: Contexto): List<Cancion> {
        val raiz = carpeta()
        if (!raiz.isDirectory) return emptyList()
        val indice = File(ctx.filesDir, "biblioteca-pc.json")
        val antes = runCatching {
            val a = JSONArray(indice.readText())
            (0 until a.length()).associate { a.getJSONObject(it).let { o -> o.getString("r") to o } }
        }.getOrDefault(emptyMap())
        val archivos = raiz.walkTopDown()
            .onEnter { !it.name.startsWith(".") && !it.name.equals("\$RECYCLE.BIN", true) }
            .filter { it.isFile && it.extension.lowercase() in EXTENSIONES }
            .toList()
        // lo nuevo o cambiado se lee en paralelo (leer etiquetas es lento con mil canciones)
        val nuevas = java.util.concurrent.ConcurrentHashMap<String, JSONObject>()
        val hilos = Executors.newFixedThreadPool(Runtime.getRuntime().availableProcessors().coerceIn(2, 6))
        for (f in archivos) {
            val o = antes[f.path]
            if (o != null && o.optLong("m") == f.lastModified() && o.optLong("s") == f.length()) nuevas[f.path] = o
            else hilos.execute { etiquetas(f)?.let { nuevas[f.path] = it } }
        }
        hilos.shutdown()
        hilos.awaitTermination(10, TimeUnit.MINUTES)
        val todas = archivos.mapNotNull { nuevas[it.path] }
        runCatching {
            val tmp = File(indice.path + ".tmp")
            tmp.writeText(JSONArray(todas).toString())
            reemplazar(tmp, indice)
        }
        val minimo = (Op.duracionMin.v * 1000).toLong()
        return todas.map { cancion(it, raiz) }.filter { it.duracion >= minimo }.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.titulo })
    }

    /** La portada que lleva dentro el archivo. */
    fun portada(f: File): ByteArray? = runCatching { AudioFileIO.read(f).tag?.firstArtwork?.binaryData }.getOrNull()

    private fun etiquetas(f: File): JSONObject? {
        val o = JSONObject().put("r", f.path).put("m", f.lastModified()).put("s", f.length())
        val leida = runCatching {
            val a = AudioFileIO.read(f)
            val t = a.tag
            val h = a.audioHeader
            o.put("t", t?.getFirst(FieldKey.TITLE).orEmpty())
                .put("a", t?.getFirst(FieldKey.ARTIST).orEmpty().ifBlank { t?.getFirst(FieldKey.ALBUM_ARTIST).orEmpty() })
                .put("al", t?.getFirst(FieldKey.ALBUM).orEmpty())
                .put("p", t?.getFirst(FieldKey.TRACK).orEmpty().substringBefore('/').trim().toIntOrNull() ?: 0)
                .put("d", (h.preciseTrackLength * 1000).toLong())
                .put("k", h.bitRateAsNumber.toInt())
            true
        }.getOrDefault(false)
        if (!leida || o.optLong("d") <= 0) ffprobe(f, o)
        return o
    }

    /** Para lo que jaudiotagger no lee (opus, webm…): ffprobe dice lo que dura y sus etiquetas. */
    private fun ffprobe(f: File, o: JSONObject) {
        val exe = Motor.ffprobe() ?: return
        runCatching {
            val p = ProcessBuilder(exe, "-v", "quiet", "-print_format", "json", "-show_format", f.path).redirectErrorStream(true).start()
            val j = JSONObject(p.inputStream.bufferedReader().readText())
            p.waitFor(20, TimeUnit.SECONDS)
            val fmt = j.getJSONObject("format")
            val tags = fmt.optJSONObject("tags") ?: JSONObject()
            fun tag(n: String) = tags.keys().asSequence().firstOrNull { it.equals(n, true) }?.let { tags.optString(it) }.orEmpty()
            o.put("d", (fmt.optString("duration").toDoubleOrNull() ?: 0.0).times(1000).toLong())
            o.put("k", (fmt.optString("bit_rate").toLongOrNull() ?: 0L) / 1000)
            if (o.optString("t").isBlank()) o.put("t", tag("title"))
            if (o.optString("a").isBlank()) o.put("a", tag("artist"))
            if (o.optString("al").isBlank()) o.put("al", tag("album"))
            if (o.optInt("p") == 0) o.put("p", tag("track").substringBefore('/').toIntOrNull() ?: 0)
        }
    }

    private fun cancion(o: JSONObject, raiz: File): Cancion {
        val f = File(o.getString("r"))
        val artista = o.optString("a").ifBlank { "Artista desconocido" }
        val album = o.optString("al").ifBlank { "Sin álbum" }
        val ext = f.extension.lowercase()
        return Cancion(
            id = idDe(f.path),
            titulo = o.optString("t").ifBlank { f.nameWithoutExtension },
            artista = artista,
            album = album,
            albumId = idDe("álbum|${Biblioteca.normal(album)}|${Biblioteca.normal(Biblioteca.principal(artista))}"),
            duracion = o.optLong("d"),
            carpeta = f.parentFile?.relativeTo(raiz)?.path?.replace('\\', '/')?.ifBlank { raiz.name } ?: raiz.name,
            anadida = o.optLong("m"),
            pista = o.optInt("p") % 1000,
            tipo = when (ext) {
                "mp3" -> "audio/mpeg"; "flac" -> "audio/flac"; "m4a", "aac" -> "audio/mp4"; "ogg", "oga" -> "audio/ogg"
                "opus" -> "audio/opus"; "wav" -> "audio/wav"; "webm", "mka" -> "audio/webm"; else -> "audio/$ext"
            },
            kbps = o.optInt("k"),
            ruta = f.path,
        )
    }

    /** Un número fijo y positivo para cada archivo (las de internet son negativas). */
    private fun idDe(s: String): Long {
        var h = 1125899906842597L
        for (ch in s.lowercase()) h = 31 * h + ch.code
        return (h and Long.MAX_VALUE) % 1_000_000_000_000_000L + 1
    }
}
