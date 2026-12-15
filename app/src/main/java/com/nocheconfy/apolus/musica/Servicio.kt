// El reproductor de Apolus: ExoPlayer dentro de un servicio con su sesión, para que suene con la pantalla apagada,
// salga en la notificación (con sus botones), se pare al quitar los cascos y lo vean el coche, el reloj y Elysium
// (por la app de Vaitor). Cuenta lo escuchado para «Eco», «Olimpo» y el tiempo de «Tú».
//
// Lo que hace según Ajustes: fundido al pausar y seguir, recordar la última canción (cola y posición) al cerrar,
// reanudar al volver a conectar los auriculares, pausar al quitar el volumen, saltar la canción que no se puede
// tocar, omitir silencios y los efectos del Audio Lab (ecualizador, graves, 3D, volumen, velocidad y tono).
//
// Las canciones de internet (versión personal) llegan como «apolus-red://yt/<id>» y FuenteRed las cambia, al
// cargarlas, por su archivo guardado o por su audio de YouTube.
package com.nocheconfy.apolus.musica

import android.app.PendingIntent
import android.content.Context
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.audio.TeeAudioProcessor
import android.content.BroadcastReceiver
import android.content.Intent
import android.content.IntentFilter
import android.database.ContentObserver
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.util.Log
import android.view.KeyEvent
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.datasource.HttpDataSource
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.SettableFuture
import com.nocheconfy.apolus.MainActivity
import com.nocheconfy.apolus.datos.Biblioteca
import com.nocheconfy.apolus.datos.Escuchas
import com.nocheconfy.apolus.datos.Op
import com.nocheconfy.apolus.datos.Opciones
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

class Servicio : MediaSessionService() {
    private var sesion: MediaSession? = null
    private lateinit var exo: ExoPlayer
    /** el de siempre (ExoPlayer con fundido) */
    private lateinit var local: Player
    /** el que manda otro aparato por el Enlace (ver RemotoPlayer) */
    private var remoto: RemotoPlayer? = null
    private val reloj = Handler(Looper.getMainLooper())
    private val alcance = MainScope()
    private var dejarDeEscuchar: (() -> Unit)? = null
    private var audio: AudioManager? = null
    /** el widget de la pantalla de inicio (lo repinta al cambiar lo que suena) */
    private var widget: WidgetApolus.Puente? = null
    /** la batería de los cascos ha cambiado: se repinta el widget «Cascos» */
    private val bateriaCascos = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) = WidgetCascos.avisoBateria(context, intent)
    }
    private var oyendoCascos = false
    /** la próxima pausa viene del widget: fundido corto, que se note que ha hecho caso */
    private var fundidoCorto = false
    /** la cola que se dejó al cerrar, ya leída (null si no hay): para retomarla desde el widget o los cascos */
    private val restaurado = CompletableDeferred<MediaSession.MediaItemsWithStartPosition?>()

    // lo que lleva sonando la canción de ahora
    private var desde = 0L
    private var actualId = NINGUNA
    private var acumulado = 0L
    private var contada = false

    // para reanudar al volver a conectar los auriculares
    private var pausaPorAuriculares = 0L
    private var fallosSeguidos = 0
    private var reintentada = false

    override fun onCreate() {
        super.onCreate()
        Opciones.cargar(this)
        Escuchas.cargar(this)
        com.nocheconfy.apolus.datos.EnRed.cargar(this)
        com.nocheconfy.apolus.sonido.Laboratorio.cargar(this)
        // tus amigos ven lo que suena (si lo compartes): se avisa en cada cambio, abajo en el oyente
        com.nocheconfy.apolus.amigos.Amigos.iniciar(applicationContext)
        // el sonido pasa también por el analizador (Espectro), para el visualizador y los fondos que bailan
        val conAnalizador = object : DefaultRenderersFactory(this) {
            override fun buildAudioSink(context: Context, enableFloatOutput: Boolean, enableAudioTrackPlaybackParams: Boolean): AudioSink =
                DefaultAudioSink.Builder(context)
                    .setEnableFloatOutput(enableFloatOutput)
                    .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
                    // primero el Laboratorio (ecualizador, escenario, 8D…) y luego el analizador, que ya ve lo que suena
                    .setAudioProcessors(arrayOf(ProcesadorLab(), TeeAudioProcessor(SumideroEspectro)))
                    .build()
        }
        exo = ExoPlayer.Builder(this, conAnalizador)
            .setMediaSourceFactory(DefaultMediaSourceFactory(FuenteRed.fabrica(this)))
            .setAudioAttributes(
                AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build(),
                true,  // pide el foco del audio: se para si entra una llamada o suena otra app
            )
            .setHandleAudioBecomingNoisy(true)  // quitar los cascos para la música
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .build()
        exo.skipSilenceEnabled = Op.omitirSilencios.v
        Efectos.ritmo(exo)
        Efectos.conectar(exo.audioSessionId)
        exo.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                if (isPlaying) Espectro.reanudado() else Espectro.pausado()
                if (isPlaying) {
                    desde = SystemClock.elapsedRealtime()
                    reloj.removeCallbacks(tic)
                    reloj.postDelayed(tic, 15_000)
                    fallosSeguidos = 0
                } else {
                    cerrarTramo(exo)
                    reloj.removeCallbacks(tic)
                    guardarEstado()
                }
                avisarAmigos(exo)
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                val nueva = mediaItem?.mediaId?.toLongOrNull() ?: NINGUNA
                // la misma canción con otra dirección (se ha vuelto a pedir tras un fallo): no es un cambio de canción,
                // y si se contara, el reintento se repetiría sin fin
                if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_PLAYLIST_CHANGED && nueva == actualId && nueva != NINGUNA) return
                cerrarTramo(exo)
                actualId = nueva
                reintentada = false
                acumulado = 0
                contada = false
                if (exo.isPlaying) desde = SystemClock.elapsedRealtime()
                guardarEstado()
                avisarAmigos(exo)
            }

            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                if (!playWhenReady && reason == Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_BECOMING_NOISY) {
                    pausaPorAuriculares = SystemClock.elapsedRealtime()
                } else if (playWhenReady) pausaPorAuriculares = 0
            }

            override fun onAudioSessionIdChanged(audioSessionId: Int) = Efectos.conectar(audioSessionId)

            // una canción que no se puede tocar (archivo roto o borrado): se pasa a la siguiente
            override fun onPlayerError(error: PlaybackException) {
                // una de internet cuya dirección ha caducado (YouTube dice 403): se pide otra y sigue donde iba
                val video = FuenteRed.videoDe(exo.currentMediaItem?.localConfiguration?.uri)
                val http = generateSequence(error.cause) { it.cause }.filterIsInstance<HttpDataSource.InvalidResponseCodeException>().firstOrNull()
                if (video != null && !reintentada && (http?.responseCode == 403 || http?.responseCode == 410)) {
                    reintentada = true
                    com.nocheconfy.apolus.red.Red.olvidarAudio(video)
                    exo.prepare()
                    exo.play()
                    return
                }
                // una que llega de otro aparato (tablet ↔ móvil ↔ PC) y ha fallado una vez (un corte de la Wi‑Fi, la
                // dirección de antes): se vuelve a pedir con la dirección de ahora, desde donde iba
                val c = exo.currentMediaItem?.mediaId?.toLongOrNull()?.let { Biblioteca.cancion(it) }
                if (c != null && !reintentada && com.nocheconfy.apolus.datos.Enlazadas.es(c)) {
                    reintentada = true
                    val i = exo.currentMediaItemIndex
                    val pos = exo.currentPosition
                    exo.replaceMediaItem(i, c.item())
                    exo.seekTo(i, pos)
                    exo.prepare()
                    exo.play()
                    return
                }
                // antes se saltaba sin decir nada y parecía que «siguiente» pasaba dos canciones: ahora se avisa del porqué
                val salta = Op.saltarSiFalla.v && fallosSeguidos < 5 && exo.hasNextMediaItem()
                avisarFallo(error, http?.responseCode, video != null, salta)
                if (!salta) return
                fallosSeguidos++
                exo.seekToNextMediaItem()
                exo.prepare()
                exo.play()
            }
        })
        dejarDeEscuchar = Opciones.escuchar { clave ->
            when (clave) {
                Op.omitirSilencios.clave -> exo.skipSilenceEnabled = Op.omitirSilencios.v
                Op.velocidad.clave, Op.tono.clave -> Efectos.ritmo(exo)
                Op.graves.clave, Op.gravesFuerza.clave, Op.sonido3d.clave, Op.sonido3dFuerza.clave,
                Op.volumenExtra.clave, Op.volumenExtraMb.clave, Op.eq.clave -> Efectos.aplicar()
            }
        }
        val abrir = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        local = ConFundido(exo)
        sesion = MediaSession.Builder(this, local)
            .setSessionActivity(abrir)
            .setCallback(object : MediaSession.Callback {
                // lo que llega del mando trae la dirección del archivo en requestMetadata (Media3 quita la otra)
                override fun onAddMediaItems(
                    mediaSession: MediaSession,
                    controller: MediaSession.ControllerInfo,
                    mediaItems: MutableList<MediaItem>,
                ): ListenableFuture<MutableList<MediaItem>> = Futures.immediateFuture(
                    mediaItems.map { m ->
                        val uri = m.requestMetadata.mediaUri ?: m.localConfiguration?.uri
                        if (uri != null) m.buildUpon().setUri(uri).build() else m
                    }.toMutableList()
                )

                // «reproducir» con la cola vacía (el widget o los cascos con la app cerrada): la que se dejó al cerrar
                override fun onPlaybackResumption(
                    mediaSession: MediaSession,
                    controller: MediaSession.ControllerInfo,
                    isForPlayback: Boolean,
                ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> {
                    val f = SettableFuture.create<MediaSession.MediaItemsWithStartPosition>()
                    alcance.launch {
                        val r = restaurado.await()
                        if (r != null) f.set(r) else f.setException(UnsupportedOperationException("no hay cola que retomar"))
                    }
                    return f
                }
            })
            .build()

        audio = getSystemService(AUDIO_SERVICE) as AudioManager
        audio?.registerAudioDeviceCallback(auriculares, reloj)
        contentResolver.registerContentObserver(Settings.System.CONTENT_URI, true, volumen)
        restaurarEstado()
        widget = WidgetApolus.Puente(this, alcance)
        if (WidgetCascos.permiso(this)) oyendoCascos = runCatching {
            androidx.core.content.ContextCompat.registerReceiver(
                this, bateriaCascos, IntentFilter(WidgetCascos.AVISO_BATERIA), androidx.core.content.ContextCompat.RECEIVER_EXPORTED,
            )
        }.isSuccess
        instancia = this
        com.nocheconfy.apolus.enlace.Enlace.iniciar(this)
        cambiarJugador(com.nocheconfy.apolus.enlace.Enlace.controlando.value)
    }

    // ------------------------------------------------------------ mandar otro aparato (Enlace)

    /** Con [aparato], la sesión enseña y manda lo que suena allí (y aquí se pausa); con null, vuelve a lo de aquí. */
    fun cambiarJugador(aparato: String?) {
        val s = sesion ?: return
        if (aparato != null) {
            if (exo.playWhenReady) exo.pause()
            cerrarTramo(exo)
            guardarEstado()
            val r = remoto?.takeIf { it.aparato == aparato } ?: RemotoPlayer(aparato).also { remoto?.release(); remoto = it }
            if (s.player !== r) s.player = r
        } else {
            if (s.player !== local) s.player = local
            remoto?.release()
            remoto = null
        }
        widget?.seguir(s.player)
    }

    /** El widget pide pintarse (lo han puesto o Android lo refresca): con lo que suena ahora. */
    fun refrescarWidget() {
        widget?.pintarTodo()
    }

    // ------------------------------------------------------------ fundido al pausar y seguir

    /** El reproductor que ve la sesión: igual que ExoPlayer, pero al pausar baja el volumen poco a poco (y al seguir lo sube). */
    private inner class ConFundido(private val p: ExoPlayer) : ForwardingPlayer(p) {
        private var rampa: Runnable? = null

        private fun parar() {
            rampa?.let { reloj.removeCallbacks(it) }
            rampa = null
        }

        private fun animar(de: Float, a: Float, ms: Long, fin: () -> Unit) {
            parar()
            val t0 = SystemClock.uptimeMillis()
            val r = object : Runnable {
                override fun run() {
                    val f = ((SystemClock.uptimeMillis() - t0).toFloat() / ms).coerceIn(0f, 1f)
                    p.volume = de + (a - de) * f
                    if (f < 1f) reloj.postDelayed(this, 16) else { rampa = null; fin() }
                }
            }
            rampa = r
            reloj.post(r)
        }

        override fun play() {
            val ms = Op.fundidoMs.v.toLong()
            if (!Op.fundido.v || ms <= 0) {
                parar(); p.volume = 1f; super.play(); return
            }
            val inicio = if (rampa != null) p.volume else 0f
            p.volume = inicio
            super.play()
            animar(inicio, 1f, ms) {}
        }

        override fun pause() {
            val ms = Op.fundidoMs.v.toLong().let { if (fundidoCorto) minOf(it, 150L) else it }
            fundidoCorto = false
            if (!Op.fundido.v || ms <= 0 || !p.isPlaying) {
                parar(); super.pause(); p.volume = 1f; return
            }
            animar(p.volume, 0f, ms) { p.pause(); p.volume = 1f }
        }
    }

    // ------------------------------------------------------------ auriculares y volumen

    private val auriculares = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>) {
            if (!Op.reanudarAuriculares.v || pausaPorAuriculares == 0L) return
            if (SystemClock.elapsedRealtime() - pausaPorAuriculares > 30 * 60_000) return
            if (addedDevices.none { it.isSink && it.type in TIPOS_AURICULARES }) return
            pausaPorAuriculares = 0
            // un momento para que Android pase el sonido a los auriculares
            reloj.postDelayed({ if (!exo.isPlaying && exo.mediaItemCount > 0 && sesion?.player === local) local.play() }, 900)
        }
    }

    private val volumen = object : ContentObserver(reloj) {
        override fun onChange(selfChange: Boolean) {
            if (!Op.pausarSinVolumen.v || !exo.isPlaying) return
            if ((audio?.getStreamVolume(AudioManager.STREAM_MUSIC) ?: 1) == 0) exo.pause()
        }
    }

    // ------------------------------------------------------------ cuando una canción no se puede poner

    /** Dice qué canción no se ha podido poner y por qué (y si se pasa a la siguiente). */
    private fun avisarFallo(error: PlaybackException, codigo: Int?, deInternet: Boolean, salta: Boolean) {
        val id = exo.currentMediaItem?.mediaId?.toLongOrNull()
        val c = id?.let { com.nocheconfy.apolus.datos.Biblioteca.cancion(it) }
        val titulo = c?.titulo ?: exo.currentMediaItem?.mediaMetadata?.title?.toString() ?: "esta canción"
        val otro = c?.let { com.nocheconfy.apolus.datos.Enlazadas.origen(it)?.first }
            ?.let { com.nocheconfy.apolus.enlace.Enlace.nombreDe(it) }
        val causas = generateSequence(error.cause) { it.cause }.toList()
        val sinRed = causas.any { it is java.net.SocketTimeoutException || it is java.net.ConnectException || it is java.net.UnknownHostException }
        val motivo = when {
            otro != null && sinRed -> "«$otro» no responde por la Wi‑Fi"
            otro != null && codigo == 404 -> "«$otro» no la encuentra"
            otro != null && codigo != null -> "«$otro» dice $codigo"
            sinRed -> if (deInternet) "no hay conexión" else "no llega"
            codigo != null -> "${if (deInternet) "internet" else "el servidor"} dice $codigo"
            error.errorCode == PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND -> "el archivo ya no está"
            error.errorCode in 3000..3999 || error.errorCode in 4000..4999 -> "no se puede leer el formato"
            else -> error.errorCodeName
        }
        com.nocheconfy.apolus.ui.Avisos.decir("No se pudo poner «$titulo» ($motivo)" + if (salta) ". Paso a la siguiente." else ".")
    }

    // ------------------------------------------------------------ recordar la última canción

    private val archivoEstado get() = File(filesDir, "estado.json")

    private fun guardarEstado() {
        if (!Op.recordar.v) return
        val n = exo.mediaItemCount
        if (n == 0) return
        val ids = JSONArray()
        for (i in 0 until n) exo.getMediaItemAt(i).mediaId.toLongOrNull()?.let { ids.put(it) }
        val j = JSONObject()
            .put("ids", ids)
            .put("indice", exo.currentMediaItemIndex)
            .put("pos", exo.currentPosition)
            .put("aleatorio", exo.shuffleModeEnabled)
            .put("repetir", exo.repeatMode)
            .put("desde", Mando.desdeActual())
        runCatching {
            val tmp = File(filesDir, "estado.json.tmp")
            tmp.writeText(j.toString())
            tmp.renameTo(archivoEstado)
        }
    }

    /** Al abrir: deja puesta (en pausa) la cola donde se quedó. */
    private fun restaurarEstado() {
        if (!Op.recordar.v || !archivoEstado.exists()) {
            restaurado.complete(null)
            return
        }
        alcance.launch {
            try {
                val j = runCatching { JSONObject(archivoEstado.readText()) }.getOrNull() ?: return@launch
                if (!Biblioteca.cargada.value) Biblioteca.cargar(this@Servicio)
                val ids = j.optJSONArray("ids") ?: return@launch
                val canciones = (0 until ids.length()).mapNotNull { Biblioteca.cancion(ids.optLong(it)) }
                if (canciones.isEmpty()) return@launch
                val buscada = ids.optLong(j.optInt("indice"))
                val indice = canciones.indexOfFirst { it.id == buscada }.coerceAtLeast(0)
                val pos = if (canciones[indice].id == buscada) j.optLong("pos") else 0
                val items = canciones.map { it.item() }
                restaurado.complete(MediaSession.MediaItemsWithStartPosition(items, indice, pos))
                if (exo.mediaItemCount > 0) return@launch  // ya has puesto algo mientras tanto
                Mando.ponerDesde(j.optString("desde"))
                exo.shuffleModeEnabled = j.optBoolean("aleatorio")
                exo.repeatMode = j.optInt("repetir", Player.REPEAT_MODE_OFF)
                exo.setMediaItems(items, indice, pos)
                exo.prepare()
            } finally {
                restaurado.complete(null)  // si no se pudo (no hace nada si ya está)
            }
        }
    }

    // ------------------------------------------------------------ lo escuchado

    private val tic = object : Runnable {
        override fun run() {
            cerrarTramo(exo)
            guardarEstado()
            if (exo.isPlaying) reloj.postDelayed(this, 15_000)
        }
    }

    /** Lo que suena, para tus amigos (Amigos espera un poco y publica solo lo último). */
    private fun avisarAmigos(p: Player) {
        val c = if (actualId == NINGUNA) null else Biblioteca.cancion(actualId)
        com.nocheconfy.apolus.amigos.Amigos.alSonar(c, p.isPlaying, p.currentPosition)
    }

    /** Apunta lo escuchado desde [desde]; a los 30 s de una canción, cuenta una escucha. */
    private fun cerrarTramo(p: Player) {
        if (desde <= 0 || actualId == NINGUNA) {
            desde = if (p.isPlaying) SystemClock.elapsedRealtime() else 0
            return
        }
        val ahora = SystemClock.elapsedRealtime()
        val ms = ahora - desde
        desde = if (p.isPlaying) ahora else 0
        if (ms <= 0) return
        acumulado += ms
        val contar = !contada && acumulado >= 30_000
        if (contar) contada = true
        Escuchas.sumar(actualId, ms, contar)
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = sesion

    // las teclas del widget: se pinta el toque al momento (el reproductor tarda lo que dure el fundido) y luego
    // Media3 las manda a la sesión como cualquier tecla multimedia
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.getBooleanExtra(WidgetApolus.DESDE_WIDGET, false) == true) {
            @Suppress("DEPRECATION")
            val codigo = intent.getParcelableExtra<KeyEvent>(Intent.EXTRA_KEY_EVENT)?.keyCode
            Log.d("ApolusWidget", "tecla $codigo")
            if (codigo == KeyEvent.KEYCODE_MEDIA_PAUSE && exo.isPlaying) fundidoCorto = true
            codigo?.let { widget?.alTocar(it) }
        }
        return super.onStartCommand(intent, flags, startId)
    }

    // al quitar la app de recientes: sigue en segundo plano (sonando, o en pausa con su notificación para seguir, y
    // enlazado con tus otros aparatos) salvo que hayas quitado «Seguir en segundo plano»; sin nada en la cola, se cierra
    override fun onTaskRemoved(rootIntent: Intent?) {
        guardarEstado()
        if (!Op.seguirAlCerrar.v) {
            exo.pause()
            stopSelf()
        } else if (exo.mediaItemCount == 0) stopSelf()
    }

    override fun onDestroy() {
        if (instancia === this) instancia = null
        widget?.soltar()  // queda lo último, en pausa
        if (oyendoCascos) runCatching { unregisterReceiver(bateriaCascos) }
        widget = null
        remoto?.release()
        remoto = null
        reloj.removeCallbacks(tic)
        guardarEstado()
        dejarDeEscuchar?.invoke()
        audio?.unregisterAudioDeviceCallback(auriculares)
        contentResolver.unregisterContentObserver(volumen)
        alcance.cancel()
        Efectos.soltar()
        sesion?.run {
            cerrarTramo(exo)
            exo.release()
            release()
        }
        sesion = null
        // lo que se está escribiendo en segundo plano (escuchas, diario)
        com.nocheconfy.apolus.datos.Guardado.esperar(1500)
        super.onDestroy()
    }

    companion object {
        /** el servicio en marcha (para que el Enlace le cambie el reproductor) */
        var instancia: Servicio? = null
            private set

        /** ninguna canción (las de internet tienen números negativos, así que no vale -1) */
        private const val NINGUNA = Long.MIN_VALUE

        private val TIPOS_AURICULARES = buildSet {
            add(AudioDeviceInfo.TYPE_WIRED_HEADSET)
            add(AudioDeviceInfo.TYPE_WIRED_HEADPHONES)
            add(AudioDeviceInfo.TYPE_BLUETOOTH_A2DP)
            add(AudioDeviceInfo.TYPE_USB_HEADSET)
            if (Build.VERSION.SDK_INT >= 31) add(AudioDeviceInfo.TYPE_BLE_HEADSET)
        }
    }
}
