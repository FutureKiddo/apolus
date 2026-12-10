// Lo del PC que necesita el Enlace: cómo se llama, abrir una canción para pasarla por la Wi-Fi, su portada y el
// volumen de Apolus.
package com.nocheconfy.apolus.plataforma

import com.nocheconfy.apolus.datos.Cancion
import com.nocheconfy.apolus.datos.Descargas
import com.nocheconfy.apolus.datos.Enlazadas
import com.nocheconfy.apolus.datos.Op
import java.io.File
import java.io.RandomAccessFile
import java.nio.channels.FileChannel

/** Una canción abierta para leerla por trozos (para otro aparato). */
class AudioAbierto(val canal: FileChannel, val tam: Long, val tipo: String, val cerrar: () -> Unit)

object EnlaceAparato {
    fun nombre(ctx: Contexto): String = "PC"

    fun tipo(ctx: Contexto): String = "pc"

    private fun archivo(ctx: Contexto, c: Cancion): File? {
        if (Enlazadas.es(c)) return null
        val ruta = c.archivo ?: c.ruta ?: c.red?.let { Descargas.archivoDe(ctx, it)?.path } ?: return null
        return File(ruta).takeIf { it.exists() }
    }

    fun abrirAudio(ctx: Contexto, c: Cancion): AudioAbierto? {
        val f = archivo(ctx, c) ?: return null
        val r = RandomAccessFile(f, "r")
        val tipo = c.tipo.takeIf { it.contains('/') } ?: when (f.extension.lowercase()) {
            "mp3" -> "audio/mpeg"; "flac" -> "audio/flac"; "m4a", "mp4", "aac" -> "audio/mp4"; "ogg", "opus" -> "audio/ogg"
            "wav" -> "audio/wav"; "webm" -> "audio/webm"; else -> "application/octet-stream"
        }
        return AudioAbierto(r.channel, r.length(), tipo, { r.close() })
    }

    fun portada(ctx: Contexto, c: Cancion): ByteArray? {
        c.red?.let { v -> Descargas.portadaDe(ctx, v).takeIf { it.exists() }?.let { return it.readBytes() } }
        val f = archivo(ctx, c) ?: return null
        com.nocheconfy.apolus.datos.Escaner.portada(f)?.let { return it }
        val dir = f.parentFile ?: return null
        return listOf("cover.jpg", "folder.jpg", "front.jpg", "AlbumArtSmall.jpg").map { File(dir, it) }.firstOrNull { it.exists() }?.readBytes()
    }

    fun volumen(ctx: Contexto): Float = Op.volumen.v

    fun ponerVolumen(ctx: Contexto, v: Float) = Op.volumen.poner(v)

    fun oirLaRed(ctx: Contexto, si: Boolean) = Unit
}
