// El widget de Apolus en la pantalla de inicio (4×2, estilo «Mercurio»: cristal oscuro, filo de plata, glifos
// cromados): la carátula, qué suena, el avance y anterior / reproducir-pausa / siguiente.
//
// No se refresca solo: lo pinta el reproductor (Puente, dentro de Servicio) cada vez que cambia algo, y deja
// guardado lo último que sonó para pintarlo igual aunque la app esté cerrada. Los botones mandan teclas multimedia al
// servicio, como la notificación de Media3: con la app cerrada, «reproducir» arranca el servicio en primer plano y
// éste retoma la cola donde se quedó (onPlaybackResumption); si no hay nada que retomar, abre la app.
package com.nocheconfy.apolus.musica

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Rect
import android.graphics.RectF
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.view.KeyEvent
import android.view.View
import android.widget.RemoteViews
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.media3.common.Player
import com.nocheconfy.apolus.MainActivity
import com.nocheconfy.apolus.R
import com.nocheconfy.apolus.datos.Biblioteca
import com.nocheconfy.apolus.datos.Op
import com.nocheconfy.apolus.datos.Opciones
import com.nocheconfy.apolus.datos.Portadas
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

class WidgetApolus : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        // con el reproductor en marcha, que lo pinte él (con lo que suena ahora); si no, lo último guardado
        Servicio.instancia?.let { it.refrescarWidget(); return }
        pintar(context, Foto.leer(context), portadaGuardada(context), vivo = false)
    }

    /** Lo que enseña el widget. */
    data class Foto(val titulo: String, val artista: String, val sonando: Boolean, val pos: Long, val dur: Long) {
        val avance get() = if (dur > 0) (pos * 1000 / dur).toInt().coerceIn(0, 1000) else 0

        fun guardar(ctx: Context) = prefs(ctx).edit()
            .putString("titulo", titulo).putString("artista", artista).putLong("pos", pos).putLong("dur", dur)
            .apply()

        companion object {
            val NADA = Foto("", "", false, 0, 0)

            fun de(p: Player): Foto {
                val m = p.mediaMetadata
                val titulo = (m.title ?: m.displayTitle)?.toString().orEmpty()
                if (p.mediaItemCount == 0 || titulo.isEmpty()) return NADA
                val dur = p.duration.takeIf { it > 0 } ?: 0
                return Foto(titulo, m.artist?.toString().orEmpty(), p.isPlaying || (p.playWhenReady && p.playbackState == Player.STATE_BUFFERING), p.currentPosition.coerceAtLeast(0), dur)
            }

            /** Lo último que sonó (en pausa: con la app cerrada no suena nada). */
            fun leer(ctx: Context): Foto {
                val p = prefs(ctx)
                return Foto(p.getString("titulo", "").orEmpty(), p.getString("artista", "").orEmpty(), false, p.getLong("pos", 0), p.getLong("dur", 0))
            }
        }
    }

    /** Escucha al reproductor de la sesión (el de aquí o el de otro aparato, con el Enlace) y repinta el widget. */
    class Puente(private val ctx: Context, private val alcance: CoroutineScope) : Player.Listener {
        private var p: Player? = null
        // la última carátula guardada, para no enseñar la vacía mientras se restaura la cola al arrancar
        private var portada: Bitmap? = portadaGuardada(ctx)
        // lo que se acaba de tocar en el widget (⏯), pintado ya sin esperar al fundido; hasta que suene así o 3 s
        private var forzado: Boolean? = null
        private var forzadoHasta = 0L
        private var portadaDe: String? = null
        private val reloj = Handler(Looper.getMainLooper())
        private val pantalla = ctx.getSystemService(Context.POWER_SERVICE) as PowerManager

        // el avance, cada 2 s mientras suena (solo con la pantalla encendida y si hay algún widget)
        private val avance = object : Runnable {
            override fun run() {
                val q = p ?: return
                if (!q.isPlaying) return
                if (pantalla.isInteractive) {
                    val ids = ids(ctx)
                    if (ids.isEmpty()) return
                    val v = RemoteViews(ctx.packageName, R.layout.widget_apolus)
                    v.setProgressBar(R.id.w_progreso, 1000, Foto.de(q).avance, false)
                    AppWidgetManager.getInstance(ctx).partiallyUpdateAppWidget(ids, v)
                }
                reloj.postDelayed(this, 2_000)
            }
        }

        fun seguir(nuevo: Player) {
            if (p === nuevo) return
            p?.removeListener(this)
            p = nuevo
            nuevo.addListener(this)
            pintarTodo()
        }

        /** El servicio se cierra: queda lo último, en pausa, y los botones pasan a «retomar» / abrir la app. */
        fun soltar() {
            reloj.removeCallbacks(avance)
            val q = p ?: return
            q.removeListener(this)
            p = null
            val f = Foto.de(q)
            if (f !== Foto.NADA) f.guardar(ctx)
            if (ids(ctx).isNotEmpty()) pintar(ctx, Foto.leer(ctx), portada ?: portadaGuardada(ctx), vivo = false)
        }

        /** Al tocar ⏯ en el widget: el botón y «En pausa / Reproduciendo» cambian ya, sin esperar al reproductor. */
        fun alTocar(codigo: Int) {
            val sonara = when (codigo) {
                KeyEvent.KEYCODE_MEDIA_PAUSE -> false
                KeyEvent.KEYCODE_MEDIA_PLAY -> true
                else -> return
            }
            val q = p ?: return
            val ids = ids(ctx)
            if (ids.isEmpty()) return
            forzado = sonara
            forzadoHasta = SystemClock.uptimeMillis() + 3_000
            if (!sonara) reloj.removeCallbacks(avance)
            val f = (Foto.de(q).takeIf { it !== Foto.NADA } ?: Foto.leer(ctx)).copy(sonando = sonara)
            val v = RemoteViews(ctx.packageName, R.layout.widget_apolus)
            ponerBoton(ctx, v, f, vivo = true)
            AppWidgetManager.getInstance(ctx).partiallyUpdateAppWidget(ids, v)
        }

        override fun onEvents(player: Player, events: Player.Events) {
            if (forzado != null && player.isPlaying == forzado) forzado = null
            if (events.containsAny(
                    Player.EVENT_IS_PLAYING_CHANGED, Player.EVENT_MEDIA_ITEM_TRANSITION, Player.EVENT_MEDIA_METADATA_CHANGED,
                    Player.EVENT_PLAYBACK_STATE_CHANGED, Player.EVENT_TIMELINE_CHANGED, Player.EVENT_POSITION_DISCONTINUITY,
                )
            ) pintarTodo()
        }

        fun pintarTodo() {
            val q = p ?: return
            if (ids(ctx).isEmpty()) {
                reloj.removeCallbacks(avance)
                return
            }
            val real = Foto.de(q)
            if (real !== Foto.NADA) real.guardar(ctx)
            // con la cola aún vacía (se está restaurando al arrancar) se queda lo último que sonó
            var f = if (real !== Foto.NADA) real else Foto.leer(ctx)
            forzado?.let { if (SystemClock.uptimeMillis() < forzadoHasta) f = f.copy(sonando = it) else forzado = null }
            val id = q.currentMediaItem?.mediaId
            if (id != null && id != portadaDe) {
                portadaDe = id
                cargarPortada(q, id)
            }
            pintar(ctx, f, portada, vivo = true)
            reloj.removeCallbacks(avance)
            if (q.isPlaying && f.sonando) reloj.postDelayed(avance, 2_000)
        }

        private fun cargarPortada(q: Player, id: String?) {
            val datos = q.mediaMetadata.artworkData
            alcance.launch {
                val c = id?.toLongOrNull()?.let { Biblioteca.cancion(it) }
                val img = c?.let { runCatching { Portadas.cargar(ctx, it, LADO) }.getOrNull() }?.asAndroidBitmap()
                    ?: datos?.let { runCatching { BitmapFactory.decodeByteArray(it, 0, it.size) }.getOrNull() }
                if (portadaDe != id) return@launch  // ya suena otra
                portada = img?.let { redondear(it) }
                withContext(Dispatchers.IO) { guardarPortada(ctx, portada) }
                pintarTodo()
            }
        }
    }

    companion object {
        private const val LADO = 320

        /** va en las teclas del widget: Servicio pinta el toque al momento y pausa con un fundido corto */
        const val DESDE_WIDGET = "com.nocheconfy.apolus.widget"

        private fun prefs(ctx: Context) = ctx.getSharedPreferences("widget", Context.MODE_PRIVATE)

        private fun ids(ctx: Context): IntArray =
            AppWidgetManager.getInstance(ctx).getAppWidgetIds(ComponentName(ctx, WidgetApolus::class.java))

        private fun archivoPortada(ctx: Context) = File(ctx.filesDir, "widget_portada.png")

        private fun guardarPortada(ctx: Context, b: Bitmap?) {
            val f = archivoPortada(ctx)
            if (b == null) { f.delete(); return }
            runCatching { f.outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) } }
        }

        private fun portadaGuardada(ctx: Context): Bitmap? =
            archivoPortada(ctx).takeIf { it.exists() }?.let { runCatching { BitmapFactory.decodeFile(it.path) }.getOrNull() }

        /** La carátula cuadrada (recortada al centro) con las esquinas redondas, como las de la app. */
        private fun redondear(origen: Bitmap): Bitmap {
            val b = if (origen.config == Bitmap.Config.HARDWARE) origen.copy(Bitmap.Config.ARGB_8888, false) else origen
            val out = Bitmap.createBitmap(LADO, LADO, Bitmap.Config.ARGB_8888)
            val c = Canvas(out)
            val pincel = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            val caja = RectF(0f, 0f, LADO.toFloat(), LADO.toFloat())
            val r = LADO * 0.12f
            c.drawRoundRect(caja, r, r, pincel)
            pincel.xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN)
            val s = minOf(b.width, b.height)
            val x = (b.width - s) / 2
            val y = (b.height - s) / 2
            c.drawBitmap(b, Rect(x, y, x + s, y + s), caja, pincel)
            return out
        }

        private fun abrirApp(ctx: Context): PendingIntent = PendingIntent.getActivity(
            ctx, 70, Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        /** Una tecla multimedia para el servicio (Media3 la recibe en onStartCommand y la manda a la sesión). */
        private fun tecla(ctx: Context, codigo: Int, primerPlano: Boolean): PendingIntent {
            val i = Intent(Intent.ACTION_MEDIA_BUTTON)
                .setComponent(ComponentName(ctx, Servicio::class.java))
                .putExtra(Intent.EXTRA_KEY_EVENT, KeyEvent(KeyEvent.ACTION_DOWN, codigo))
                .putExtra(DESDE_WIDGET, true)
            val banderas = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            return if (primerPlano) PendingIntent.getForegroundService(ctx, 7000 + codigo, i, banderas)
            else PendingIntent.getService(ctx, 7100 + codigo, i, banderas)
        }

        /** ¿Hay una cola guardada que el servicio pueda retomar con la app cerrada? */
        private fun hayQueRetomar(ctx: Context): Boolean {
            Opciones.cargar(ctx)
            return Op.recordar.v && File(ctx.filesDir, "estado.json").exists()
        }

        /** «Reproduciendo / En pausa» y el botón ⏯ (su icono y lo que hace al tocarlo). */
        private fun ponerBoton(ctx: Context, v: RemoteViews, f: Foto, vivo: Boolean) {
            val hay = f.titulo.isNotEmpty()
            v.setTextViewText(R.id.w_estado, if (!hay) "Apolus" else if (f.sonando) "Reproduciendo" else "En pausa")
            v.setImageViewResource(R.id.w_boton, if (f.sonando) R.drawable.w_pausa else R.drawable.w_play)
            v.setOnClickPendingIntent(
                R.id.w_boton,
                when {
                    f.sonando -> tecla(ctx, KeyEvent.KEYCODE_MEDIA_PAUSE, false)
                    vivo && hay || hay && hayQueRetomar(ctx) -> tecla(ctx, KeyEvent.KEYCODE_MEDIA_PLAY, true)
                    else -> abrirApp(ctx)
                },
            )
        }

        /** [vivo]: el servicio está en marcha (los botones van directos); si no, «reproducir» lo arranca y retoma. */
        private fun pintar(ctx: Context, f: Foto, portada: Bitmap?, vivo: Boolean) {
            val ids = ids(ctx)
            if (ids.isEmpty()) return
            val v = RemoteViews(ctx.packageName, R.layout.widget_apolus)
            val hay = f.titulo.isNotEmpty()
            v.setTextViewText(R.id.w_titulo, if (hay) f.titulo else "Nada sonando")
            v.setTextViewText(R.id.w_artista, if (hay) f.artista else "Toca para abrir Apolus")
            v.setProgressBar(R.id.w_progreso, 1000, f.avance, false)
            if (portada != null) v.setImageViewBitmap(R.id.w_portada, portada)
            else v.setImageViewResource(R.id.w_portada, R.drawable.w_sin_portada)
            v.setViewVisibility(R.id.w_marca, if (portada != null) View.VISIBLE else View.GONE)
            ponerBoton(ctx, v, f, vivo)

            val abrir = abrirApp(ctx)
            v.setOnClickPendingIntent(R.id.w_abrir, abrir)
            v.setOnClickPendingIntent(R.id.w_textos, abrir)
            if (vivo && hay) {
                v.setOnClickPendingIntent(R.id.w_ant, tecla(ctx, KeyEvent.KEYCODE_MEDIA_PREVIOUS, false))
                v.setOnClickPendingIntent(R.id.w_sig, tecla(ctx, KeyEvent.KEYCODE_MEDIA_NEXT, false))
            } else {
                v.setOnClickPendingIntent(R.id.w_ant, abrir)
                v.setOnClickPendingIntent(R.id.w_sig, abrir)
            }
            AppWidgetManager.getInstance(ctx).updateAppWidget(ids, v)
        }
    }
}
