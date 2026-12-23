// El mando de la interfaz: habla con el servicio (MediaController) y deja a la vista lo que suena, la cola y si va
// en pausa. La posición se pide al momento (para la barra y la letra), no se guarda.
package com.nocheconfy.apolus.musica

import android.content.ComponentName
import android.content.ContentUris
import android.content.Context
import android.net.Uri
import androidx.core.content.ContextCompat
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.nocheconfy.apolus.datos.Biblioteca
import com.nocheconfy.apolus.datos.Cancion
import com.nocheconfy.apolus.datos.uri
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

object Mando {
    private val _estado = MutableStateFlow(EstadoMusica())
    val estado: StateFlow<EstadoMusica> = _estado.asStateFlow()
    private var controlador: MediaController? = null
    private var pendiente: (() -> Unit)? = null
    private var desde = ""

    /** De dónde suena lo de ahora («Eco», un álbum…), para guardarlo al cerrar. */
    fun desdeActual() = desde

    fun ponerDesde(n: String) {
        desde = n
        refrescar()
    }

    fun conectar(ctx: Context) {
        if (controlador != null) return
        val app = ctx.applicationContext
        val token = SessionToken(app, ComponentName(app, Servicio::class.java))
        val futuro = MediaController.Builder(app, token).buildAsync()
        futuro.addListener({
            val c = try { futuro.get() } catch (e: Exception) { return@addListener }
            controlador = c
            c.addListener(object : Player.Listener {
                override fun onEvents(player: Player, events: Player.Events) = refrescar()
            })
            refrescar()
            pendiente?.invoke()
            pendiente = null
        }, ContextCompat.getMainExecutor(app))
    }

    fun soltar() {
        controlador?.release()
        controlador = null
    }

    /** Dónde va la canción ahora mismo (ms). */
    fun posicion(): Long = controlador?.currentPosition ?: 0

    fun refrescar() {
        val c = controlador ?: return
        val actual = c.currentMediaItem?.mediaId?.toLongOrNull()?.let { Biblioteca.cancion(it) }
        val siguientes = mutableListOf<Pair<Int, Cancion>>()
        val linea = c.currentTimeline
        if (!linea.isEmpty) {
            var i = c.currentMediaItemIndex
            var vueltas = 0
            while (siguientes.size < 200 && vueltas < 2000) {
                vueltas++
                i = linea.getNextWindowIndex(i, Player.REPEAT_MODE_OFF, c.shuffleModeEnabled)
                if (i == C.INDEX_UNSET) break
                val id = c.getMediaItemAt(i).mediaId.toLongOrNull() ?: continue
                Biblioteca.cancion(id)?.let { siguientes += i to it }
            }
        }
        _estado.value = EstadoMusica(
            cancion = actual,
            sonando = c.isPlaying || (c.playWhenReady && c.playbackState == Player.STATE_BUFFERING),
            duracion = c.duration.takeIf { it > 0 } ?: actual?.duracion ?: 0,
            siguientes = siguientes,
            aleatorio = c.shuffleModeEnabled,
            repetir = c.repeatMode,
            desde = desde,
        )
    }

    /** Pone [lista] empezando por [inicio] (o en aleatorio). [nombre]: de dónde suena («Eco», un álbum…). */
    fun tocar(lista: List<Cancion>, inicio: Int = 0, aleatorio: Boolean = false, nombre: String = "") {
        if (lista.isEmpty()) return
        val c = controlador ?: run {
            pendiente = { tocar(lista, inicio, aleatorio, nombre) }
            return
        }
        desde = nombre
        com.nocheconfy.apolus.datos.EnRed.recordar(lista)
        // «Mantener el aleatorio»: si ya iba en aleatorio, sigue así aunque toques una canción concreta
        val mezclar = aleatorio || (com.nocheconfy.apolus.datos.Op.mantenerAleatorio.v && c.shuffleModeEnabled)
        c.shuffleModeEnabled = mezclar
        val primera = if (aleatorio) lista.indices.random() else inicio.coerceIn(lista.indices)
        c.setMediaItems(lista.map { it.item() }, primera, 0)
        c.prepare()
        c.play()
    }

    /** Lo que te pasa otro aparato (Enlace): la cola tal cual, desde el punto [ms], sonando o en pausa. */
    fun recibir(lista: List<Cancion>, inicio: Int, nombre: String, ms: Long, sonar: Boolean) {
        if (lista.isEmpty()) return
        val c = controlador ?: run {
            pendiente = { recibir(lista, inicio, nombre, ms, sonar) }
            return
        }
        desde = nombre
        com.nocheconfy.apolus.datos.EnRed.recordar(lista)
        c.shuffleModeEnabled = false
        c.setMediaItems(lista.map { it.item() }, inicio.coerceIn(lista.indices), ms.coerceAtLeast(0))
        c.prepare()
        if (sonar) c.play() else c.pause()
    }

    /** El Enlace avisa de que mandas otro aparato (o de que vuelves a este): el servicio cambia de reproductor. */
    fun alCambiarEnlace(aparato: String?) {
        Servicio.instancia?.cambiarJugador(aparato)
    }

    fun alternar() {
        val c = controlador ?: return
        if (c.isPlaying) c.pause() else {
            if (c.playbackState == Player.STATE_ENDED) c.seekToDefaultPosition()
            c.play()
        }
    }

    fun siguiente() = controlador?.seekToNext() ?: Unit
    fun anterior() = controlador?.seekToPrevious() ?: Unit

    /** La canción de antes, aunque esta vaya ya por la mitad (al deslizar el reproductor a pantalla completa). */
    fun cancionAnterior() {
        val enlace = com.nocheconfy.apolus.enlace.Enlace
        if (enlace.controlando.value != null) { enlace.mandar("antes"); return }
        val k = controlador ?: return
        if (k.hasPreviousMediaItem()) k.seekToPreviousMediaItem() else k.seekTo(0)
    }
    fun saltar(ms: Long) = controlador?.seekTo(ms.coerceAtLeast(0)) ?: Unit
    fun irA(indice: Int) = controlador?.let { it.seekToDefaultPosition(indice); it.play() } ?: Unit
    fun quitar(indice: Int) = controlador?.removeMediaItem(indice) ?: Unit

    /** Mueve la canción de la posición [desde] a [hasta] en la cola. */
    fun mover(desde: Int, hasta: Int) = controlador?.moveMediaItem(desde, hasta) ?: Unit

    /** Añade [c] al final de la cola. */
    fun alFinal(c: Cancion) {
        com.nocheconfy.apolus.datos.EnRed.recordar(listOf(c))
        val k = controlador ?: return
        if (k.mediaItemCount == 0) return tocar(listOf(c))
        k.addMediaItem(c.item())
    }

    /**
     * «Reproducir ahora» (el menú de una canción): [c] suena ya, sin perder la cola (entra justo después de la que
     * sonaba y salta a ella, también en aleatorio). Si mandas otro aparato, suena allí.
     */
    fun ahora(c: Cancion) {
        val enlace = com.nocheconfy.apolus.enlace.Enlace
        if (enlace.controlando.value != null) { enlace.mandar("ahora") { put("c", enlace.ident(c)) }; return }
        com.nocheconfy.apolus.datos.EnRed.recordar(listOf(c))
        val k = controlador ?: return
        if (k.mediaItemCount == 0) return tocar(listOf(c))
        val i = k.currentMediaItemIndex + 1
        k.addMediaItem(i, c.item())
        k.seekToDefaultPosition(i)
        k.play()
    }

    /** Añade [c] justo después de la que suena. */
    fun despues(c: Cancion) {
        com.nocheconfy.apolus.datos.EnRed.recordar(listOf(c))
        val k = controlador ?: return
        if (k.mediaItemCount == 0) return tocar(listOf(c))
        k.addMediaItem(k.currentMediaItemIndex + 1, c.item())
    }

    fun aleatorio() = controlador?.let { it.shuffleModeEnabled = !it.shuffleModeEnabled } ?: Unit

    fun repetir() = controlador?.let {
        it.repeatMode = when (it.repeatMode) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        }
    } ?: Unit
}

fun Cancion.item(): MediaItem = MediaItem.Builder()
    .setMediaId(id.toString())
    .setUri(uri)
    .setRequestMetadata(MediaItem.RequestMetadata.Builder().setMediaUri(uri).build())
    .setMediaMetadata(
        MediaMetadata.Builder()
            .setTitle(titulo)
            .setArtist(artista)
            .setAlbumTitle(album)
            .setArtworkUri(
                // las de internet: su portada de YouTube Music (la notificación y el coche la bajan solos)
                if (red != null) portadaUrl?.let { Uri.parse(it.replace(Regex("""=w\d+-h\d+"""), "=w544-h544")) }
                // las de otro aparato: la suya, por la Wi-Fi
                else if (com.nocheconfy.apolus.datos.Enlazadas.es(this)) portadaUrl?.let { com.nocheconfy.apolus.enlace.Enlace.http(it) }?.let(Uri::parse)
                else ContentUris.withAppendedId(Uri.parse("content://media/external/audio/albumart"), albumId)
            )
            .build()
    )
    .build()
