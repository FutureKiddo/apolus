// El reproductor «de mentira» que pone el Servicio en su sesión cuando mandas otro aparato (el PC, la tablet): no suena
// nada aquí, enseña lo que suena allí (para la app, la notificación, la pantalla de bloqueo, el reloj y el coche) y lo
// que le pidas lo manda allí por el Enlace. Como dice que es un aparato «remoto», Android le da también los botones de
// volumen: suben y bajan el volumen del otro aparato, como en Spotify Connect.
package com.nocheconfy.apolus.musica

import android.os.Handler
import android.os.Looper
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.DeviceInfo
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.SimpleBasePlayer
import androidx.media3.common.util.UnstableApi
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.SettableFuture
import com.nocheconfy.apolus.datos.Biblioteca
import com.nocheconfy.apolus.enlace.Enlace
import kotlin.math.roundToInt

@OptIn(UnstableApi::class)
class RemotoPlayer(val aparato: String) : SimpleBasePlayer(Looper.getMainLooper()) {
    private val hilo = Handler(Looper.getMainLooper())
    private val esperando = mutableListOf<SettableFuture<Any>>()
    private var indices = IntArray(0)
    private var aleatorioPedido: Boolean? = null

    private val dejar = Enlace.escucharEstados { id ->
        if (id != aparato) return@escucharEstados
        hilo.post {
            val l = esperando.toList()
            esperando.clear()
            for (f in l) f.set(Unit)
            invalidateState()
        }
    }

    private val comandos = Player.Commands.Builder().addAll(
        Player.COMMAND_PLAY_PAUSE, Player.COMMAND_PREPARE, Player.COMMAND_STOP, Player.COMMAND_SEEK_TO_DEFAULT_POSITION,
        Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM, Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM, Player.COMMAND_SEEK_TO_PREVIOUS,
        Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM, Player.COMMAND_SEEK_TO_NEXT, Player.COMMAND_SEEK_TO_MEDIA_ITEM,
        Player.COMMAND_SET_SHUFFLE_MODE, Player.COMMAND_SET_REPEAT_MODE, Player.COMMAND_GET_CURRENT_MEDIA_ITEM,
        Player.COMMAND_GET_TIMELINE, Player.COMMAND_GET_METADATA, Player.COMMAND_SET_MEDIA_ITEM, Player.COMMAND_CHANGE_MEDIA_ITEMS,
        Player.COMMAND_RELEASE, Player.COMMAND_GET_DEVICE_VOLUME, Player.COMMAND_SET_DEVICE_VOLUME_WITH_FLAGS,
        Player.COMMAND_ADJUST_DEVICE_VOLUME_WITH_FLAGS,
    ).build()

    private val aparatoInfo = DeviceInfo.Builder(DeviceInfo.PLAYBACK_TYPE_REMOTE).setMinVolume(0).setMaxVolume(PASOS).build()

    override fun getState(): State {
        val r = if (Enlace.controlando.value == aparato) Enlace.remoto() else null
        val b = State.Builder().setAvailableCommands(comandos).setDeviceInfo(aparatoInfo)
            .setDeviceVolume(((r?.volumen ?: 1f) * PASOS).roundToInt().coerceIn(0, PASOS))
        val c = r?.cancion
        if (r == null || c == null) {
            indices = IntArray(0)
            return b.setPlaylist(emptyList()).setPlaybackState(Player.STATE_IDLE).setPlayWhenReady(false, Player.PLAY_WHEN_READY_CHANGE_REASON_REMOTE).build()
        }
        val lista = mutableListOf(MediaItemData.Builder("0|${c.id}").setMediaItem(c.item()).setIsSeekable(true)
            .setDurationUs(if (r.duracion > 0) r.duracion * 1000 else C.TIME_UNSET).build())
        val idx = IntArray(r.cola.size + 1) { -1 }
        for ((k, par) in r.cola.withIndex()) {
            val (i, s) = par
            idx[k + 1] = i
            lista += MediaItemData.Builder("${k + 1}|${s.id}").setMediaItem(s.item()).setIsSeekable(true)
                .setDurationUs(if (s.duracion > 0) s.duracion * 1000 else C.TIME_UNSET).build()
        }
        indices = idx
        return b.setPlaylist(lista).setCurrentMediaItemIndex(0)
            .setPlaybackState(Player.STATE_READY)
            .setPlayWhenReady(r.sonando, Player.PLAY_WHEN_READY_CHANGE_REASON_REMOTE)
            .setContentPositionMs(PositionSupplier.getExtrapolating(r.posicion(), if (r.sonando) 1f else 0f))
            .setShuffleModeEnabled(r.aleatorio).setRepeatMode(r.repetir)
            .build()
    }

    /** Hasta que el otro aparato conteste (o un momento, si no contesta), la sesión enseña lo que has pedido. */
    private fun espera(): ListenableFuture<*> {
        val f = SettableFuture.create<Any>()
        esperando += f
        hilo.postDelayed({ if (esperando.remove(f)) { f.set(Unit); invalidateState() } }, 1500)
        return f
    }

    private fun orden(o: String, datos: org.json.JSONObject.() -> Unit = {}): ListenableFuture<*> {
        val f = espera()
        Enlace.mandar(o, datos)
        return f
    }

    private fun remotoDe(k: Int): Int = indices.getOrElse(k) { -1 }

    override fun handleSetPlayWhenReady(playWhenReady: Boolean) = orden(if (playWhenReady) "seguir" else "pausar")

    override fun handlePrepare(): ListenableFuture<*> = Futures.immediateVoidFuture()

    override fun handleStop() = orden("pausar")

    override fun handleRelease(): ListenableFuture<*> {
        dejar()
        return Futures.immediateVoidFuture()
    }

    override fun handleSeek(mediaItemIndex: Int, positionMs: Long, seekCommand: Int): ListenableFuture<*> = when (seekCommand) {
        Player.COMMAND_SEEK_TO_NEXT, Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM -> orden("siguiente")
        Player.COMMAND_SEEK_TO_PREVIOUS, Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM -> orden("anterior")
        else -> {
            val ms = if (positionMs == C.TIME_UNSET) 0 else positionMs.coerceAtLeast(0)
            val i = remotoDe(mediaItemIndex)
            if (mediaItemIndex <= 0 || i < 0) orden("saltar") { put("ms", ms) } else orden("irA") { put("i", i) }
        }
    }

    override fun handleSetShuffleModeEnabled(shuffleModeEnabled: Boolean): ListenableFuture<*> {
        aleatorioPedido = shuffleModeEnabled
        return orden("aleatorio") { put("si", shuffleModeEnabled) }
    }

    override fun handleSetRepeatMode(repeatMode: Int) = orden("repetir") { put("modo", repeatMode) }

    override fun handleSetDeviceVolume(deviceVolume: Int, flags: Int) = orden("vol") { put("v", deviceVolume.toDouble() / PASOS) }

    override fun handleIncreaseDeviceVolume(flags: Int) = handleSetDeviceVolume((deviceVolume + 1).coerceAtMost(PASOS), flags)

    override fun handleDecreaseDeviceVolume(flags: Int) = handleSetDeviceVolume((deviceVolume - 1).coerceAtLeast(0), flags)

    /** Tocas una lista en el móvil mientras mandas el PC: suena en el PC. */
    override fun handleSetMediaItems(mediaItems: MutableList<MediaItem>, startIndex: Int, startPositionMs: Long): ListenableFuture<*> {
        val lista = mediaItems.mapNotNull { m -> m.mediaId.toLongOrNull()?.let { Biblioteca.cancion(it) } }
        if (lista.isEmpty()) return Futures.immediateVoidFuture()
        val f = espera()
        val inicio = if (startIndex == C.INDEX_UNSET) 0 else startIndex.coerceIn(lista.indices)
        Enlace.ponerEnOtro(lista, inicio, aleatorioPedido ?: shuffleModeEnabled, Mando.desdeActual())
        aleatorioPedido = null
        return f
    }

    override fun handleAddMediaItems(index: Int, mediaItems: MutableList<MediaItem>): ListenableFuture<*> {
        val f = espera()
        for (m in mediaItems) {
            val c = m.mediaId.toLongOrNull()?.let { Biblioteca.cancion(it) } ?: continue
            Enlace.mandar(if (index == 1) "despues" else "alFinal") { put("c", Enlace.ident(c)) }
        }
        return f
    }

    override fun handleRemoveMediaItems(fromIndex: Int, toIndex: Int): ListenableFuture<*> {
        val i = remotoDe(fromIndex)
        if (i < 0) return Futures.immediateVoidFuture()
        return orden("quitar") { put("i", i) }
    }

    override fun handleMoveMediaItems(fromIndex: Int, toIndex: Int, newIndex: Int): ListenableFuture<*> {
        val de = remotoDe(fromIndex)
        val a = remotoDe(newIndex)
        if (de < 0 || a < 0) return Futures.immediateVoidFuture()
        return orden("mover") { put("de", de); put("a", a) }
    }

    companion object {
        /** los pasos del volumen del otro aparato (como los del móvil) */
        const val PASOS = 20
    }
}
