// El reproductor de Apolus: ExoPlayer dentro de un servicio con su sesión, para que suene con la pantalla apagada,
// salga en la notificación (con sus botones), se pare al quitar los cascos y lo vean el coche, el reloj y Elysium
// (por la app de Vaitor). Cuenta lo escuchado para «Eco», «Olimpo» y el tiempo de «Tú».
//
// Lo que hace según Ajustes: fundido al pausar y seguir, recordar la última canción (cola y posición) al cerrar,
// reanudar al volver a conectar los auriculares, pausar al quitar el volumen, saltar la canción que no se puede
// tocar, omitir silencios y los efectos del Audio Lab (ecualizador, graves, 3D, volumen, velocidad y tono).
//
// La mezcla entre canciones (Ajustes → Transición) necesita que suenen dos a la vez, así que hay dos ExoPlayer. Uno es
// el que suena (el que ve la sesión, con toda la cola); el otro prepara la siguiente un poco antes y, cuando la de
// ahora empieza a apagarse, la siguiente arranca en él y pasa a ser el que suena (se queda con la cola, el aleatorio y
// la repetición) mientras el de antes acaba su canción bajando hasta callarse. Así cada canción suena entera en un
// solo reproductor, sin cortes. Sin mezcla (o entre dos seguidas de un disco), ExoPlayer las pone una detrás de otra
// sin hueco, como siempre.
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
import java.nio.ByteBuffer
import kotlin.math.cos
import kotlin.math.sin

class Servicio : MediaSessionService() {
    private var sesion: MediaSession? = null
    /** el reproductor que suena (y el que ve la sesión) */
    private lateinit var suena: Pieza
    /** el otro: prepara la siguiente para mezclarla, o acaba la de antes mientras entra la nueva */
    private lateinit var repuesto: Pieza
    private val exo: ExoPlayer get() = suena.exo
    /** el de siempre (ExoPlayer con fundido) */
    private val local: Player get() = suena.fundido
    /** el que manda otro aparato por el Enlace (ver RemotoPlayer) */
    private var remoto: RemotoPlayer? = null
    private val reloj = Handler(Looper.getMainLooper())
    private val alcance = MainScope()
    private var dejarDeEscuchar: (() -> Unit)? = null
    private var audio: AudioManager? = null
    /** el widget de la pantalla de inicio (lo repinta al cambiar lo que suena) */
    private var widget: WidgetApolus.Puente? = null
    /** Elysium (sus widgets): se le cuenta lo que suena al cambiar algo (ver Elysium.kt) */
    private var elysium: Elysium.Puente? = null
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

    // la mezcla con la siguiente
    /** el repuesto tiene lista la siguiente (para la pareja [Preparada.clave]) */
    private var preparada: Preparada? = null
    /** la mezcla en marcha: el repuesto acaba la de antes mientras sube la nueva */
    private var mezcla: Mezcla? = null
    /** la pareja (esta → siguiente) que no llegó a tiempo de mezclarse: esa vez van seguidas */
    private var sinMezcla: String? = null

    // «Reproducción automática» (ver Continuar)
    /** buscando ya las que seguirán a esta cola (para no pedirlas dos veces) */
    private var buscandoMas: kotlinx.coroutines.Job? = null
    /** la cola se ha acabado mientras se buscaban: en cuanto lleguen, suenan */
    private var esperandoMas = false

    override fun onCreate() {
        super.onCreate()
        Opciones.cargar(this)
        Escuchas.cargar(this)
        com.nocheconfy.apolus.datos.EnRed.cargar(this)
        com.nocheconfy.apolus.sonido.Laboratorio.cargar(this)
        // tus gustos: la reproducción automática sigue por la escena de lo que suena
        com.nocheconfy.apolus.datos.Gustos.cargar(this)
        // tus amigos ven lo que suena (si lo compartes): se avisa en cada cambio, abajo en el oyente
        com.nocheconfy.apolus.amigos.Amigos.iniciar(applicationContext)
        suena = Pieza()
        repuesto = Pieza()
        mandar(suena, true)
        suena.sumidero.abrir()
        for (p in listOf(suena, repuesto)) {
            p.exo.skipSilenceEnabled = Op.omitirSilencios.v
            Efectos.ritmo(p.exo)
            p.exo.addListener(oyente(p))
        }
        Efectos.conectar(exo.audioSessionId)
        dejarDeEscuchar = Opciones.escuchar { clave ->
            when (clave) {
                Op.omitirSilencios.clave -> for (p in listOf(suena, repuesto)) p.exo.skipSilenceEnabled = Op.omitirSilencios.v
                Op.velocidad.clave, Op.tono.clave -> for (p in listOf(suena, repuesto)) Efectos.ritmo(p.exo)
                Op.graves.clave, Op.gravesFuerza.clave, Op.sonido3d.clave, Op.sonido3dFuerza.clave,
                Op.volumenExtra.clave, Op.volumenExtraMb.clave, Op.eq.clave -> Efectos.aplicar()
                Op.cruce.clave, Op.cruceMs.clave, Op.cruceDiscos.clave -> vigilar()
            }
        }
        val abrir = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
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
        elysium = Elysium.Puente(this, alcance)
        if (WidgetCascos.permiso(this)) oyendoCascos = runCatching {
            androidx.core.content.ContextCompat.registerReceiver(
                this, bateriaCascos, IntentFilter(WidgetCascos.AVISO_BATERIA), androidx.core.content.ContextCompat.RECEIVER_EXPORTED,
            )
        }.isSuccess
        instancia = this
        com.nocheconfy.apolus.enlace.Enlace.iniciar(this)
        cambiarJugador(com.nocheconfy.apolus.enlace.Enlace.controlando.value)
    }

    // ------------------------------------------------------------ los dos reproductores

    /** Uno de los dos reproductores: su ExoPlayer, cómo lo ve la sesión (con fundido) y su paso al analizador. */
    private inner class Pieza {
        val sumidero = Sumidero()
        val exo: ExoPlayer = nuevoExo(sumidero)
        val fundido = ConFundido(exo)
    }

    private fun nuevoExo(sumidero: TeeAudioProcessor.AudioBufferSink): ExoPlayer {
        // el sonido pasa también por el analizador (Espectro), para el visualizador y los fondos que bailan
        val conAnalizador = object : DefaultRenderersFactory(this) {
            override fun buildAudioSink(context: Context, enableFloatOutput: Boolean, enableAudioTrackPlaybackParams: Boolean): AudioSink =
                DefaultAudioSink.Builder(context)
                    .setEnableFloatOutput(enableFloatOutput)
                    .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
                    // primero el Laboratorio (ecualizador, escenario, 8D…) y luego el analizador, que ya ve lo que suena
                    .setAudioProcessors(arrayOf(ProcesadorLab(), TeeAudioProcessor(sumidero)))
                    .build()
        }
        return ExoPlayer.Builder(this, conAnalizador)
            .setMediaSourceFactory(DefaultMediaSourceFactory(FuenteRed.fabrica(this)).setLoadErrorHandlingPolicy(FuenteRed.Reintentos()))
            .setAudioAttributes(ATRIBUTOS, false)  // el foco del audio lo pide solo el que suena (ver mandar)
            .setHandleAudioBecomingNoisy(false)
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .build()
    }

    /** Solo el que suena pide el foco del audio (se para si entra una llamada o suena otra app) y se para al quitar
     *  los cascos: el otro, mientras acaba su canción, no se entera, y lo corta la pausa del que suena. */
    private fun mandar(p: Pieza, si: Boolean) {
        p.exo.setAudioAttributes(ATRIBUTOS, si)
        p.exo.setHandleAudioBecomingNoisy(si)
    }

    /** El paso de un reproductor al analizador (Espectro): solo deja pasar el que suena (con dos a la vez se liaría). */
    private class Sumidero : TeeAudioProcessor.AudioBufferSink {
        @Volatile private var abierto = false
        @Volatile private var formato: IntArray? = null

        override fun flush(sampleRateHz: Int, channelCount: Int, encoding: Int) {
            formato = intArrayOf(sampleRateHz, channelCount, encoding)
            if (abierto) SumideroEspectro.flush(sampleRateHz, channelCount, encoding)
        }

        override fun handleBuffer(buffer: ByteBuffer) {
            if (abierto) SumideroEspectro.handleBuffer(buffer)
        }

        fun abrir() {
            formato?.let { SumideroEspectro.flush(it[0], it[1], it[2]) }
            abierto = true
        }

        fun cerrar() {
            abierto = false
        }
    }

    /** Lo que pasa en el reproductor [pieza]. Solo cuenta el que suena: el otro prepara o acaba una canción por su
     *  cuenta, sin que lo vea la sesión. */
    private fun oyente(pieza: Pieza) = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            if (pieza !== suena) return
            if (isPlaying) Espectro.reanudado() else Espectro.pausado()
            if (isPlaying) {
                desde = SystemClock.elapsedRealtime()
                reloj.removeCallbacks(tic)
                reloj.postDelayed(tic, 15_000)
                fallosSeguidos = 0
                seguirSiAcaba()
            } else {
                cerrarTramo(exo)
                reloj.removeCallbacks(tic)
                guardarEstado()
                // en pausa (o se ha ido el foco, o has quitado los cascos): la que estaba acabando se calla ya
                cortarMezcla(subir = false)
            }
            avisarAmigos(exo)
            vigilar()
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            if (pieza !== suena) return
            val nueva = mediaItem?.mediaId?.toLongOrNull() ?: NINGUNA
            // la misma canción con otra dirección (se ha vuelto a pedir tras un fallo): no es un cambio de canción,
            // y si se contara, el reintento se repetiría sin fin
            if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_PLAYLIST_CHANGED && nueva == actualId && nueva != NINGUNA) return
            // otra canción (la has cambiado tú, o ha acabado la de antes sin mezcla): fuera la mezcla y lo preparado
            cortarMezcla(subir = true)
            soltarPreparada()
            sinMezcla = null
            cerrarTramo(exo)
            actualId = nueva
            reintentada = false
            acumulado = 0
            contada = false
            if (exo.isPlaying) desde = SystemClock.elapsedRealtime()
            guardarEstado()
            avisarAmigos(exo)
            vigilar()
            seguirSiAcaba()
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            if (pieza !== suena) return
            // se ha acabado la cola: si aún se buscan las que siguen (o ni se empezó), suenan en cuanto lleguen
            if (playbackState == Player.STATE_ENDED && Op.seguirSonando.v && sesion?.player === local) {
                esperandoMas = true
                seguirSiAcaba()
            }
        }

        override fun onPositionDiscontinuity(oldPosition: Player.PositionInfo, newPosition: Player.PositionInfo, reason: Int) {
            if (pieza !== suena) return
            // has movido la barra: la de antes, si aún sonaba, se calla
            if (reason == Player.DISCONTINUITY_REASON_SEEK || reason == Player.DISCONTINUITY_REASON_SEEK_ADJUSTMENT) {
                cortarMezcla(subir = true)
                vigilar()
            }
        }

        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
            if (pieza !== suena) return
            if (!playWhenReady && reason == Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_BECOMING_NOISY) {
                pausaPorAuriculares = SystemClock.elapsedRealtime()
            } else if (playWhenReady) pausaPorAuriculares = 0
        }

        override fun onAudioSessionIdChanged(audioSessionId: Int) {
            if (pieza === suena) Efectos.conectar(audioSessionId)
        }

        // una canción que no se puede tocar (archivo roto o borrado): se pasa a la siguiente
        override fun onPlayerError(error: PlaybackException) {
            if (pieza !== suena) {
                falloDelRepuesto(error)
                return
            }
            // YouTube ha dado el principio y niega el resto: ya ha sonado lo que dio; se avisa y se pasa a la siguiente
            // (o se queda en pausa, lista para volver a darle), en vez de reintentarlo en bucle con la canción parada
            if (FuenteRed.esCorte(error)) {
                cortada()
                return
            }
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
    }

    // ------------------------------------------------------------ la mezcla con la siguiente

    /** Cómo se mezclará la que suena con la siguiente ([indice] en la cola): la mezcla empieza en [entraEn] (ms de la
     *  que suena) y dura [largo], hasta [fin], donde se calla; la siguiente entra desde [inicio], donde empieza a oírse. */
    private class Plan(val indice: Int, val item: MediaItem, val clave: String, val fin: Long, val entraEn: Long, val largo: Long, val inicio: Long)

    private class Preparada(val clave: String, val inicio: Long) {
        var fallo = false
    }

    /** La que acaba (en el repuesto) baja de [saleDesde] a [fin]; la nueva sube de [entraDesde] durante [largo]. */
    private class Mezcla(val fin: Long, val saleDesde: Long, val entraDesde: Long, val largo: Long, val volumen: Float) {
        /** se ha cortado (pausa, salto…): la de antes se apaga deprisa */
        var cortadaEn = 0L
        var alCortar = 1f
    }

    private val vigia = Runnable { mirarYSeguir() }

    /** Vuelve a mirar la mezcla enseguida (no dentro del aviso de un reproductor, que aún está cambiando). */
    private fun vigilar() {
        reloj.removeCallbacks(vigia)
        reloj.post(vigia)
    }

    private fun mirarYSeguir() {
        reloj.removeCallbacks(vigia)
        val espera = try {
            mirar()
        } catch (e: Exception) {
            Log.w(TRAZA, "mezcla", e)
            1000L
        }
        if (espera > 0) reloj.postDelayed(vigia, espera)
    }

    /** Si toca preparar la siguiente, empezar la mezcla o seguir con ella. Da cuándo volver a mirar (0: hasta que
     *  pase algo, como darle a reproducir). */
    private fun mirar(): Long {
        mezcla?.let { return seguirMezcla(it) }
        if (!Op.cruce.v || sesion?.player !== local) {
            soltarPreparada()
            return 0
        }
        val p = exo
        if (!p.playWhenReady || p.playbackState == Player.STATE_IDLE || p.playbackState == Player.STATE_ENDED) return 0
        val plan = planear() ?: run {
            soltarPreparada()
            return 1000
        }
        if (plan.clave == sinMezcla) return 1000
        val pos = p.currentPosition
        val pr = preparada
        // el repuesto, con la siguiente lista un rato antes (las de internet tardan en llegar); si al prepararla aún no
        // se sabía dónde empieza a oírse y ahora sí, se vuelve a poner desde ahí (si da tiempo)
        if (pos >= plan.entraEn - PREPARAR_MS) {
            if (pr == null || pr.clave != plan.clave || (pr.inicio != plan.inicio && plan.entraEn - pos > 3_000)) preparar(plan)
        } else if (pr != null && pos < plan.entraEn - PREPARAR_MS - 10_000) soltarPreparada()  // has vuelto atrás
        if (pos >= plan.entraEn) {
            val lista = preparada
            if (lista != null && lista.clave == plan.clave && !lista.fallo && repuesto.exo.playbackState == Player.STATE_READY) {
                empezarMezcla(plan)
                return PASO_MEZCLA
            }
            if (pos >= plan.fin - 1000) {
                // la siguiente no ha llegado a tiempo (internet lento, o no se puede poner): esta vez van seguidas
                Log.d(TRAZA, "la siguiente no ha llegado a tiempo: sin mezcla")
                sinMezcla = plan.clave
                soltarPreparada()
                return 1000
            }
        }
        val falta = plan.entraEn - pos
        return when {
            falta > PREPARAR_MS + 3_000 -> 1000
            falta > 1_000 -> 200
            else -> 20
        }
    }

    /** Cómo sería la mezcla de la que suena con la siguiente, o null si no se mezclan (no hay siguiente, son seguidas
     *  de un disco, son muy cortas…). */
    private fun planear(): Plan? {
        val p = exo
        val dura = p.duration.takeIf { it != C.TIME_UNSET && it > 0 } ?: return null
        val actual = p.currentMediaItem ?: return null
        // con «repetir una», la siguiente es ella misma
        val indice = if (p.repeatMode == Player.REPEAT_MODE_ONE) p.currentMediaItemIndex else p.nextMediaItemIndex
        if (indice == C.INDEX_UNSET || indice >= p.mediaItemCount) return null
        val item = p.getMediaItemAt(indice)
        val a = actual.mediaId.toLongOrNull()?.let { Biblioteca.cancion(it) }
        val b = item.mediaId.toLongOrNull()?.let { Biblioteca.cancion(it) }
        // dónde se callan y empiezan a oírse (se mide una vez por canción, en segundo plano)
        a?.let { Silencios.medir(this, it) }
        b?.let { Silencios.medir(this, it) }
        if (Op.cruceDiscos.v && a != null && b != null && a.seguidaEnDisco(b)) return null
        val bordes = a?.let { Silencios.de(it.id) }
        val fin = (bordes?.finMs?.takeIf { it > 0 } ?: dura).coerceAtMost(dura)
        val seOye = fin - (bordes?.inicioMs ?: 0)
        val inicio = b?.let { Silencios.de(it.id) }?.inicioMs ?: 0
        var largo = minOf(Op.cruceMs.v.toLong().coerceIn(1000, 10_000), seOye / 3)
        b?.duracion?.takeIf { it > 0 }?.let { largo = minOf(largo, (it - inicio) / 3) }
        if (largo < 1000) return null
        val clave = "${actual.mediaId}>$indice:${item.mediaId}:${item.localConfiguration?.uri}"
        return Plan(indice, item, clave, fin, fin - largo, largo, inicio)
    }

    /** Pone la siguiente en el repuesto, en pausa y callada, desde donde empieza a oírse. */
    private fun preparar(plan: Plan) {
        val b = repuesto.exo
        b.playWhenReady = false
        b.volume = 0f
        b.repeatMode = Player.REPEAT_MODE_OFF
        b.shuffleModeEnabled = false
        b.setMediaItem(plan.item, plan.inicio)
        b.prepare()
        preparada = Preparada(plan.clave, plan.inicio)
        Log.d(TRAZA, "preparo «${plan.item.mediaMetadata.title}» desde ${plan.inicio} ms; entra a los ${plan.entraEn} de ${plan.fin} ms")
    }

    private fun soltarPreparada() {
        if (preparada == null) return
        preparada = null
        if (mezcla == null) {
            repuesto.exo.stop()
            repuesto.exo.clearMediaItems()
        }
    }

    private fun falloDelRepuesto(error: PlaybackException) {
        Log.w(TRAZA, "el repuesto falla: ${error.errorCodeName}")
        if (mezcla != null) cortarMezcla(subir = true)  // la de antes no puede acabar: la nueva, ya a su volumen
        else preparada?.fallo = true  // sin mezcla: al acabar, ExoPlayer pasa a ella y avisa del fallo como siempre
    }

    /** La siguiente arranca en el repuesto, que pasa a ser el que suena (con toda la cola); el de antes acaba su
     *  canción bajando. */
    private fun empezarMezcla(plan: Plan) {
        val sale = suena
        val entra = repuesto
        val a = sale.exo
        val b = entra.exo
        preparada = null
        // la nueva se queda con toda la cola, con el mismo orden aleatorio y la misma repetición
        copiarCola(a, b, plan.indice)
        // lo escuchado de la que acaba (lo que le queda ya no cuenta)
        cerrarTramo(a)
        // la de antes deja de mandar: el foco del audio y los cascos pasan a la nueva
        sale.fundido.parar()
        mandar(sale, false)
        sale.sumidero.cerrar()
        suena = entra
        repuesto = sale
        entra.sumidero.abrir()
        mandar(entra, true)
        actualId = b.currentMediaItem?.mediaId?.toLongOrNull() ?: NINGUNA
        reintentada = false
        acumulado = 0
        contada = false
        desde = 0
        sinMezcla = null
        b.volume = 0f
        b.play()
        Efectos.conectar(b.audioSessionId)
        sesion?.let { s -> if (s.player !== local) s.player = local }
        widget?.seguir(local)
        elysium?.seguir(local)
        // la de antes: solo su canción y sin repetir, bajando hasta callarse
        soloLaActual(a)
        val posA = a.currentPosition
        mezcla = Mezcla(plan.fin, posA, b.currentPosition, (plan.fin - posA).coerceIn(500, plan.largo), a.volume)
        guardarEstado()
        avisarAmigos(b)
        Log.d(TRAZA, "mezcla: entra «${plan.item.mediaMetadata.title}» a los $posA ms de la anterior (se calla a los ${plan.fin})")
        seguirSiAcaba()
    }

    /**
     * «Reproducción automática»: si la que suena es la última de la cola (y no se repite nada), se buscan ya canciones
     * parecidas y se añaden detrás, para que al acabar esta siga sonando (con su mezcla, como las demás). Si la cola ya
     * se había acabado, la primera de las nuevas suena en cuanto llegan.
     */
    private fun seguirSiAcaba() {
        if (sesion?.player !== local) return  // mandas otro aparato: allí decide él
        val p = exo
        val n = p.mediaItemCount
        if (n == 0 || (!p.playWhenReady && !esperandoMas)) return
        if (!com.nocheconfy.apolus.datos.Continuar.toca(p.repeatMode == Player.REPEAT_MODE_OFF, p.nextMediaItemIndex == C.INDEX_UNSET)) {
            esperandoMas = false
            return
        }
        if (buscandoMas?.isActive == true) return
        val ids = (0 until n).map { p.getMediaItemAt(it).mediaId }
        // lo que ha sonado, con la de ahora la última (es la que más cuenta)
        val base = ids.mapNotNull { it.toLongOrNull()?.let(Biblioteca::cancion) }.toMutableList()
        p.currentMediaItem?.mediaId?.toLongOrNull()?.let(Biblioteca::cancion)?.let { base.remove(it); base += it }
        buscandoMas = alcance.launch {
            val mas = runCatching { com.nocheconfy.apolus.datos.Continuar.parecidas(base) }.getOrDefault(emptyList())
            val q = exo
            // mientras tanto has puesto otra cola (o mandas otro aparato): nada que hacer
            val ahora = (0 until q.mediaItemCount).map { q.getMediaItemAt(it).mediaId }
            if (mas.isEmpty() || ahora != ids || sesion?.player !== local) { esperandoMas = false; return@launch }
            val acabada = esperandoMas || q.playbackState == Player.STATE_ENDED
            esperandoMas = false
            q.addMediaItems(mas.map { it.item() })
            if (acabada) {
                q.seekTo(n, 0)
                q.prepare()
                q.play()
            }
            guardarEstado()
            vigilar()
        }
    }

    /** [b], que ya tiene puesta la canción [indice] de la cola de [a], se queda con toda la cola de [a]. */
    private fun copiarCola(a: ExoPlayer, b: ExoPlayer, indice: Int) {
        val n = a.mediaItemCount
        if (indice > 0) b.addMediaItems(0, (0 until indice).map { a.getMediaItemAt(it) })
        if (indice + 1 < n) b.addMediaItems((indice + 1 until n).map { a.getMediaItemAt(it) })
        // el mismo orden aleatorio (si no, la cola se barajaría otra vez al cambiar de canción)
        val orden = a.shuffleOrder
        if (orden.length == b.mediaItemCount) b.setShuffleOrder(orden)
        b.shuffleModeEnabled = a.shuffleModeEnabled
        b.repeatMode = a.repeatMode
    }

    /** [a] se queda solo con la canción que suena y sin repetir: al acabarla, se para. */
    private fun soloLaActual(a: ExoPlayer) {
        val i = a.currentMediaItemIndex
        if (i + 1 < a.mediaItemCount) a.removeMediaItems(i + 1, a.mediaItemCount)
        if (i > 0) a.removeMediaItems(0, i)
        a.repeatMode = Player.REPEAT_MODE_OFF
        a.shuffleModeEnabled = false
    }

    private fun seguirMezcla(m: Mezcla): Long {
        val a = repuesto.exo
        val b = exo
        if (m.cortadaEn > 0) {
            val f = ((SystemClock.uptimeMillis() - m.cortadaEn) / CORTE_MS.toFloat()).coerceIn(0f, 1f)
            a.volume = m.alCortar * (1f - f)
            if (f < 1f) return PASO_MEZCLA
            acabarMezcla()
            return 50
        }
        val estado = a.playbackState
        val posA = a.currentPosition
        if (estado == Player.STATE_ENDED || estado == Player.STATE_IDLE || posA >= m.fin) {
            acabarMezcla()
            return 50
        }
        // la de antes baja por su reloj y la nueva sube por el suyo (por si tardó un poco en arrancar); con coseno y
        // seno, la suma suena igual de fuerte toda la mezcla
        val ta = ((posA - m.saleDesde).toFloat() / (m.fin - m.saleDesde).coerceAtLeast(1)).coerceIn(0f, 1f)
        val tb = ((b.currentPosition - m.entraDesde).toFloat() / m.largo).coerceIn(0f, 1f)
        a.volume = m.volumen * cos(ta * MEDIO_PI)
        b.volume = sin(tb * MEDIO_PI)
        return PASO_MEZCLA
    }

    /** La de antes se calla deprisa (pausa, salto, otra cola…). Con [subir], la nueva pasa ya a su volumen; si no, lo
     *  lleva el fundido de la pausa (y en pausa queda a su volumen, para cuando siga). */
    private fun cortarMezcla(subir: Boolean) {
        val m = mezcla ?: return
        if (subir || !exo.isPlaying) exo.volume = 1f
        if (m.cortadaEn > 0) return
        m.cortadaEn = SystemClock.uptimeMillis()
        m.alCortar = repuesto.exo.volume
        Log.d(TRAZA, "mezcla cortada")
        vigilar()
    }

    private fun acabarMezcla() {
        val m = mezcla ?: return
        mezcla = null
        val a = repuesto.exo
        a.volume = 0f
        a.stop()
        a.clearMediaItems()
        if (m.cortadaEn == 0L) exo.volume = 1f
        Log.d(TRAZA, "mezcla acabada")
    }

    // ------------------------------------------------------------ mandar otro aparato (Enlace)

    /** Con [aparato], la sesión enseña y manda lo que suena allí (y aquí se pausa); con null, vuelve a lo de aquí. */
    fun cambiarJugador(aparato: String?) {
        val s = sesion ?: return
        if (aparato != null) {
            cortarMezcla(subir = false)
            soltarPreparada()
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
        elysium?.seguir(s.player)
    }

    /** El widget pide pintarse (lo han puesto o Android lo refresca): con lo que suena ahora. */
    fun refrescarWidget() {
        widget?.pintarTodo()
    }

    /** Elysium pide lo de ahora (al poner su widget, al encender el móvil…). */
    fun enviarAElysium() {
        elysium?.enviarAhora()
    }

    /** Una orden de un widget de Elysium: como los botones (el Puente le cuenta luego cómo ha quedado). */
    fun ordenDeElysium(orden: String) {
        val p = sesion?.player ?: return
        when (orden) {
            "play_pausa" -> when {
                p.isPlaying || (p.playWhenReady && p.playbackState == Player.STATE_BUFFERING) -> {
                    if (exo.isPlaying) fundidoCorto = true
                    p.pause()
                }
                // la cola vacía (se cerró y el servicio sigue): la que se dejó al cerrar, como «reproducir» en el widget
                p.mediaItemCount == 0 -> alcance.launch {
                    val r = restaurado.await() ?: return@launch
                    p.setMediaItems(r.mediaItems, r.startIndex, r.startPositionMs)
                    p.prepare()
                    p.play()
                }
                else -> {
                    if (p.playbackState == Player.STATE_IDLE) p.prepare()
                    p.play()
                }
            }
            "siguiente" -> p.seekToNext()
            "anterior" -> p.seekToPrevious()
        }
    }

    // ------------------------------------------------------------ fundido al pausar y seguir

    /** El reproductor que ve la sesión: igual que ExoPlayer, pero al pausar baja el volumen poco a poco (y al seguir lo sube). */
    private inner class ConFundido(private val p: ExoPlayer) : ForwardingPlayer(p) {
        private var rampa: Runnable? = null

        fun parar() {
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
            // si la de antes aún sonaba (mezcla), se calla con ella
            if (p === exo) cortarMezcla(subir = false)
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

    /** Una de internet que YouTube ha cortado (ver [FuenteRed.CorteYoutube]). */
    private fun cortada() {
        val id = exo.currentMediaItem?.mediaId?.toLongOrNull()
        val titulo = id?.let { com.nocheconfy.apolus.datos.Biblioteca.cancion(it)?.titulo }
            ?: exo.currentMediaItem?.mediaMetadata?.title?.toString() ?: "esta canción"
        val en = exo.currentPosition.coerceAtLeast(0) / 1000
        val salta = Op.saltarSiFalla.v && fallosSeguidos < 5 && exo.hasNextMediaItem()
        com.nocheconfy.apolus.ui.Avisos.decir(
            "YouTube ha cortado «$titulo» en el ${en / 60}:${"%02d".format(en % 60)}: ahora no deja escucharla entera" +
                if (salta) ". Paso a la siguiente." else "."
        )
        if (salta) {
            fallosSeguidos++
            exo.seekToNextMediaItem()
            exo.prepare()
            exo.play()
        } else {
            // que no se quede colgada: preparada desde el principio y en pausa (darle al play vuelve a funcionar)
            exo.seekTo(0)
            exo.pause()
            exo.prepare()
        }
    }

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
        elysium?.soltar()
        if (oyendoCascos) runCatching { unregisterReceiver(bateriaCascos) }
        widget = null
        elysium = null
        remoto?.release()
        remoto = null
        reloj.removeCallbacks(tic)
        reloj.removeCallbacks(vigia)
        guardarEstado()
        dejarDeEscuchar?.invoke()
        audio?.unregisterAudioDeviceCallback(auriculares)
        contentResolver.unregisterContentObserver(volumen)
        alcance.cancel()
        Efectos.soltar()
        sesion?.run {
            cerrarTramo(exo)
            suena.exo.release()
            repuesto.exo.release()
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

        private const val TRAZA = "ApolusCruce"
        /** con cuánto tiempo se prepara la siguiente antes de que empiece la mezcla */
        private const val PREPARAR_MS = 15_000L
        /** cada cuánto se ajustan los volúmenes durante la mezcla */
        private const val PASO_MEZCLA = 16L
        /** lo que tarda en callarse la de antes si se corta la mezcla */
        private const val CORTE_MS = 150L
        private const val MEDIO_PI = (Math.PI / 2).toFloat()

        private val ATRIBUTOS = AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build()

        private val TIPOS_AURICULARES = buildSet {
            add(AudioDeviceInfo.TYPE_WIRED_HEADSET)
            add(AudioDeviceInfo.TYPE_WIRED_HEADPHONES)
            add(AudioDeviceInfo.TYPE_BLUETOOTH_A2DP)
            add(AudioDeviceInfo.TYPE_USB_HEADSET)
            if (Build.VERSION.SDK_INT >= 31) add(AudioDeviceInfo.TYPE_BLE_HEADSET)
        }
    }
}
