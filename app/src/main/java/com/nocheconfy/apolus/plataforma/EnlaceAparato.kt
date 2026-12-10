// Lo del móvil (o la tablet) que necesita el Enlace: cómo se llama, qué es, abrir una canción para pasarla por la
// Wi-Fi, su portada y el volumen del móvil (el que mueven los botones).
package com.nocheconfy.apolus.plataforma

import android.content.Context
import android.graphics.Bitmap
import android.media.AudioManager
import android.net.wifi.WifiManager
import android.os.Build
import android.provider.Settings
import android.util.Size
import com.nocheconfy.apolus.datos.Cancion
import com.nocheconfy.apolus.datos.Descargas
import com.nocheconfy.apolus.datos.Enlazadas
import com.nocheconfy.apolus.datos.uri
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.RandomAccessFile
import java.nio.channels.FileChannel
import kotlin.math.roundToInt

/** Una canción abierta para leerla por trozos (para otro aparato). */
class AudioAbierto(val canal: FileChannel, val tam: Long, val tipo: String, val cerrar: () -> Unit)

object EnlaceAparato {
    fun nombre(ctx: Contexto): String =
        runCatching { Settings.Global.getString(ctx.contentResolver, Settings.Global.DEVICE_NAME) }.getOrNull()?.takeIf { it.isNotBlank() }
            ?: Build.MODEL?.takeIf { it.isNotBlank() } ?: if (tipo(ctx) == "tablet") "Tablet" else "Móvil"

    fun tipo(ctx: Contexto): String = if (ctx.resources.configuration.smallestScreenWidthDp >= 600) "tablet" else "movil"

    private fun deArchivo(f: File, tipo: String): AudioAbierto? {
        if (!f.exists()) return null
        val r = RandomAccessFile(f, "r")
        return AudioAbierto(r.channel, r.length(), tipo, { r.close() })
    }

    fun abrirAudio(ctx: Contexto, c: Cancion): AudioAbierto? {
        c.archivo?.let { return deArchivo(File(it), c.tipo) }
        c.red?.let { v -> return Descargas.archivoDe(ctx, v)?.let { deArchivo(it, c.tipo) } }
        if (Enlazadas.es(c)) return null
        val d = ctx.contentResolver.openFileDescriptor(c.uri, "r") ?: return null
        val ent = FileInputStream(d.fileDescriptor)
        return AudioAbierto(ent.channel, d.statSize, c.tipo.ifBlank { "audio/mpeg" }, { ent.close(); d.close() })
    }

    fun portada(ctx: Contexto, c: Cancion): ByteArray? {
        c.red?.let { v -> return Descargas.portadaDe(ctx, v).takeIf { it.exists() }?.readBytes() }
        if (Enlazadas.es(c)) return null
        val b = ctx.contentResolver.loadThumbnail(c.uri, Size(640, 640), null)
        return ByteArrayOutputStream().use { o -> b.compress(Bitmap.CompressFormat.JPEG, 88, o); o.toByteArray() }
    }

    private fun audio(ctx: Contexto) = ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    fun volumen(ctx: Contexto): Float = runCatching {
        val a = audio(ctx)
        a.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / a.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
    }.getOrDefault(1f)

    fun ponerVolumen(ctx: Contexto, v: Float) {
        runCatching {
            val a = audio(ctx)
            a.setStreamVolume(AudioManager.STREAM_MUSIC, (v * a.getStreamMaxVolume(AudioManager.STREAM_MUSIC)).roundToInt(), 0)
        }
    }

    private var oido: WifiManager.MulticastLock? = null

    /** Mientras buscas aparatos nuevos: Android deja pasar los avisos de la Wi-Fi (si no, los tira para ahorrar). */
    @Synchronized
    fun oirLaRed(ctx: Contexto, si: Boolean) {
        runCatching {
            if (si && oido?.isHeld != true) {
                oido = (ctx.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager)
                    .createMulticastLock("Apolus-enlace").apply { setReferenceCounted(false); acquire() }
            } else if (!si) {
                oido?.takeIf { it.isHeld }?.release()
                oido = null
            }
        }
    }
}
