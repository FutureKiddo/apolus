// Elysium (com.nocheconfy.elysium) dibuja los widgets de la familia: Apolus le pasa lo que suena (contrato v1, en
// elysium-movil\docs\widgets-contrato.md) y obedece sus órdenes.
//
//  · DATOS (de aquí a Elysium): {"titulo","artista","album","sonando","pos","dur","cuando"} (ms; «cuando» = el epoch en
//    que se leyó pos) o {} sin nada cargado, más la portada en JPEG de 320 px (≤ 150 KB). Se manda al cambiar de
//    canción, al dar a play o pausa y al moverse por la canción (nunca cada segundo), y al pedirlo Elysium.
//    También van las teclas de Apolus («tecla_play», «tecla_pausa», «tecla_siguiente», «tecla_anterior»): las mismas
//    PendingIntent que usa nuestro widget. Puestas en los botones del widget de Elysium, «reproducir» arranca Apolus y
//    retoma la cola aunque esté cerrado (una orden por difusión no puede arrancar el servicio en primer plano desde
//    Android 12; un toque en un widget, sí).
//  · PEDIR / ORDEN (de Elysium aquí): ReceptorElysium. Solo si lo manda Elysium (el creador de «quien»).
//
// Con el servicio en marcha manda el Puente (escucha al reproductor de la sesión); con Apolus cerrado se contesta con
// lo último que sonó, en pausa.
package com.nocheconfy.apolus.musica

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.KeyEvent
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.core.content.ContextCompat
import androidx.media3.common.Player
import com.nocheconfy.apolus.datos.Biblioteca
import com.nocheconfy.apolus.datos.Op
import com.nocheconfy.apolus.datos.Opciones
import com.nocheconfy.apolus.datos.Portadas
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File

object Elysium {
    const val PAQUETE = "com.nocheconfy.elysium"
    private const val LADO = 320
    private const val MAX_PORTADA = 150_000

    /** Le manda a Elysium lo último para sus widgets. Si Elysium no está, no pasa nada. (Contrato v1, apartado 1.) */
    fun enviar(ctx: Context, datos: JSONObject, imagen: ByteArray? = null) {
        // Elysium mira quién manda por el creador de este PendingIntent (no se puede falsear).
        val quien = PendingIntent.getBroadcast(
            ctx, 0, Intent("com.nocheconfy.elysium.QUIEN").setPackage(ctx.packageName),
            PendingIntent.FLAG_IMMUTABLE,
        )
        val i = Intent("com.nocheconfy.elysium.DATOS")
            .setPackage(PAQUETE)
            .addFlags(Intent.FLAG_INCLUDE_STOPPED_PACKAGES)
            .putExtra("version", 1)
            .putExtra("quien", quien)
            .putExtra("datos", datos.toString())   // como mucho 100 KB
        if (imagen != null) i.putExtra("imagen", imagen) // solo Apolus: JPEG, 320 px, como mucho 150 KB
        // las teclas de Apolus, para los botones del widget de Elysium (ver arriba)
        i.putExtra("tecla_play", tecla(ctx, KeyEvent.KEYCODE_MEDIA_PLAY, primerPlano = true))
            .putExtra("tecla_pausa", tecla(ctx, KeyEvent.KEYCODE_MEDIA_PAUSE, primerPlano = false))
            .putExtra("tecla_siguiente", tecla(ctx, KeyEvent.KEYCODE_MEDIA_NEXT, primerPlano = false))
            .putExtra("tecla_anterior", tecla(ctx, KeyEvent.KEYCODE_MEDIA_PREVIOUS, primerPlano = false))
        runCatching { ctx.sendBroadcast(i) }.onFailure { Log.w("ApolusElysium", "no se pudo mandar: ${it.message}") }
    }

    /** Lo que suena en [p], para Elysium ({} si no hay nada). */
    fun datosDe(p: Player): JSONObject {
        val m = p.mediaMetadata
        val titulo = (m.title ?: m.displayTitle)?.toString().orEmpty()
        if (p.mediaItemCount == 0 || titulo.isEmpty()) return JSONObject()
        return JSONObject()
            .put("titulo", titulo)
            .put("artista", m.artist?.toString().orEmpty())
            .put("album", m.albumTitle?.toString().orEmpty())
            .put("sonando", p.isPlaying || (p.playWhenReady && p.playbackState == Player.STATE_BUFFERING))
            .put("pos", p.currentPosition.coerceAtLeast(0))
            .put("dur", p.duration.takeIf { it > 0 } ?: 0)
            .put("cuando", System.currentTimeMillis())
    }

    // ---------------------------------------------------------------- lo último, para cuando Apolus está cerrado

    private fun prefs(ctx: Context) = ctx.getSharedPreferences("elysium", Context.MODE_PRIVATE)
    private fun archivoPortada(ctx: Context) = File(ctx.filesDir, "elysium_portada.jpg")

    private fun guardar(ctx: Context, datos: JSONObject, portada: ByteArray?) {
        prefs(ctx).edit().putString("datos", datos.toString()).apply()
        val f = archivoPortada(ctx)
        runCatching { if (portada == null) f.delete() else f.writeBytes(portada) }
    }

    /** Lo último que sonó, en pausa (con Apolus cerrado no suena nada), con su portada. */
    fun enviarGuardado(ctx: Context) {
        val datos = runCatching { JSONObject(prefs(ctx).getString("datos", null) ?: "{}") }.getOrDefault(JSONObject())
        if (datos.has("titulo")) datos.put("sonando", false).put("cuando", System.currentTimeMillis())
        val portada = archivoPortada(ctx).takeIf { it.exists() }?.let { runCatching { it.readBytes() }.getOrNull() }
        enviar(ctx, datos, portada)
    }

    // ---------------------------------------------------------------- portada

    /** La portada cuadrada (el centro), de [LADO] px, en JPEG de como mucho [MAX_PORTADA] bytes. */
    fun jpeg(origen: Bitmap): ByteArray? = runCatching {
        val b = if (origen.config == Bitmap.Config.HARDWARE) origen.copy(Bitmap.Config.ARGB_8888, false) else origen
        val out = Bitmap.createBitmap(LADO, LADO, Bitmap.Config.ARGB_8888)
        val s = minOf(b.width, b.height)
        val x = (b.width - s) / 2
        val y = (b.height - s) / 2
        Canvas(out).drawBitmap(b, Rect(x, y, x + s, y + s), Rect(0, 0, LADO, LADO), Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
        var calidad = 88
        var bytes: ByteArray
        do {
            bytes = ByteArrayOutputStream().use { o -> out.compress(Bitmap.CompressFormat.JPEG, calidad, o); o.toByteArray() }
            calidad -= 12
        } while (bytes.size > MAX_PORTADA && calidad >= 40)
        bytes.takeIf { it.size <= MAX_PORTADA }
    }.getOrNull()

    // ---------------------------------------------------------------- teclas

    /** Una tecla multimedia para el servicio, como las del widget (Media3 la recibe en onStartCommand). */
    private fun tecla(ctx: Context, codigo: Int, primerPlano: Boolean): PendingIntent {
        val i = Intent(Intent.ACTION_MEDIA_BUTTON)
            .setComponent(ComponentName(ctx, Servicio::class.java))
            .putExtra(Intent.EXTRA_KEY_EVENT, KeyEvent(KeyEvent.ACTION_DOWN, codigo))
            .putExtra(WidgetApolus.DESDE_WIDGET, true)
        val banderas = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        // otros códigos que los del widget (7000/7100 + tecla): cada PendingIntent, el suyo
        return if (primerPlano) PendingIntent.getForegroundService(ctx, 7200 + codigo, i, banderas)
        else PendingIntent.getService(ctx, 7300 + codigo, i, banderas)
    }

    /** ¿Hay una cola guardada que el servicio pueda retomar con la app cerrada? */
    fun hayQueRetomar(ctx: Context): Boolean {
        Opciones.cargar(ctx)
        return Op.recordar.v && File(ctx.filesDir, "estado.json").exists()
    }

    /**
     * «reproducir» con Apolus cerrado: arranca el servicio con la tecla, que retoma la cola que se dejó. Desde
     * Android 12 Android no deja hacerlo por una difusión (sí desde un toque en un widget: «tecla_play»).
     */
    fun arrancarSonando(ctx: Context) {
        if (!hayQueRetomar(ctx)) return
        val i = Intent(Intent.ACTION_MEDIA_BUTTON)
            .setComponent(ComponentName(ctx, Servicio::class.java))
            .putExtra(Intent.EXTRA_KEY_EVENT, KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_MEDIA_PLAY))
        runCatching { ContextCompat.startForegroundService(ctx, i) }
            .onFailure { Log.w("ApolusElysium", "Android no deja arrancar Apolus desde aquí: ${it.message}") }
    }

    // ---------------------------------------------------------------- el puente (dentro de Servicio)

    /** Escucha al reproductor de la sesión (el de aquí o el de otro aparato, con el Enlace) y se lo cuenta a Elysium. */
    class Puente(private val ctx: Context, private val alcance: CoroutineScope) : Player.Listener {
        private var p: Player? = null
        private var portada: ByteArray? = archivoPortada(ctx).takeIf { it.exists() }?.let { runCatching { it.readBytes() }.getOrNull() }
        private var portadaDe: String? = null
        private val reloj = Handler(Looper.getMainLooper())
        // varios cambios seguidos (cambio de canción = transición + metadatos + estado) van en un solo envío
        private val enviarYa = Runnable { enviarAhora() }

        fun seguir(nuevo: Player) {
            if (p === nuevo) return
            p?.removeListener(this)
            p = nuevo
            nuevo.addListener(this)
            pronto()
        }

        /** El servicio se cierra: queda lo último, en pausa. */
        fun soltar() {
            reloj.removeCallbacks(enviarYa)
            val q = p ?: return
            q.removeListener(this)
            p = null
            val d = datosDe(q)
            if (d.has("titulo")) d.put("sonando", false)
            guardar(ctx, d, portada)
            enviar(ctx, d, portada)
        }

        override fun onEvents(player: Player, events: Player.Events) {
            if (events.containsAny(
                    Player.EVENT_IS_PLAYING_CHANGED, Player.EVENT_MEDIA_ITEM_TRANSITION, Player.EVENT_MEDIA_METADATA_CHANGED,
                    Player.EVENT_POSITION_DISCONTINUITY, Player.EVENT_TIMELINE_CHANGED,
                )
            ) pronto()
        }

        private fun pronto() {
            reloj.removeCallbacks(enviarYa)
            reloj.postDelayed(enviarYa, 250)
        }

        /** Lo de ahora (al pedirlo Elysium o tras un cambio). */
        fun enviarAhora() {
            val q = p ?: return
            val d = datosDe(q)
            val id = q.currentMediaItem?.mediaId
            if (!d.has("titulo")) {
                guardar(ctx, d, null)
                enviar(ctx, d, null)
                return
            }
            if (id != null && id != portadaDe) {
                // otra canción: primero sin la portada vieja; cuando esté la nueva, otra vez con ella
                portadaDe = id
                portada = null
                cargarPortada(q, id)
            }
            guardar(ctx, d, portada)
            enviar(ctx, d, portada)
        }

        private fun cargarPortada(q: Player, id: String) {
            val incrustada = q.mediaMetadata.artworkData
            alcance.launch {
                val bytes = withContext(Dispatchers.IO) {
                    val c = id.toLongOrNull()?.let { Biblioteca.cancion(it) }
                    val img = c?.let { runCatching { Portadas.cargar(ctx, it, LADO) }.getOrNull() }?.asAndroidBitmap()
                        ?: incrustada?.let { runCatching { BitmapFactory.decodeByteArray(it, 0, it.size) }.getOrNull() }
                    img?.let { jpeg(it) }
                }
                if (portadaDe != id || bytes == null) return@launch  // ya suena otra, o no lleva
                portada = bytes
                enviarAhora()
            }
        }
    }
}

/** Lo que pide Elysium: «PEDIR» (que le mandemos lo de ahora) y «ORDEN» (play_pausa, siguiente, anterior). */
class ReceptorElysium : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        val quien = if (Build.VERSION.SDK_INT >= 33) intent.getParcelableExtra("quien", PendingIntent::class.java)
        else @Suppress("DEPRECATION") intent.getParcelableExtra<PendingIntent>("quien")
        if (quien?.creatorPackage != Elysium.PAQUETE) return  // solo Elysium
        val s = Servicio.instancia
        when (intent.action) {
            "com.nocheconfy.elysium.PEDIR" -> if (s != null) s.enviarAElysium() else Elysium.enviarGuardado(ctx)
            "com.nocheconfy.elysium.ORDEN" -> {
                val orden = intent.getStringExtra("orden") ?: return
                // en marcha: como sus botones (el Puente le cuenta el cambio a Elysium); cerrado, solo «reproducir»
                if (s != null) s.ordenDeElysium(orden)
                else if (orden == "play_pausa") Elysium.arrancarSonando(ctx)
            }
        }
    }
}
