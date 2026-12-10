// Lo que viene de internet, igual en las dos versiones de la app. La de verdad (red/Red.kt) solo está en la versión
// personal; en la de la tienda, Red dice que no hay internet y todo esto no se usa.
package com.nocheconfy.apolus.red

import com.nocheconfy.apolus.datos.Cancion

enum class TipoRed(val nombre: String) { Canciones("Canciones"), Videos("Vídeos"), Albumes("Álbumes") }

/** Un álbum de YouTube Music (es una lista suya: OLAK5uy_…). */
data class AlbumRed(val url: String, val titulo: String, val artista: String, val portada: String?)

/** Un canal de YouTube con sus vídeos disponibles para escuchar en Apolus. */
data class CanalRed(val url: String, val nombre: String, val portada: String?, val canciones: List<Cancion>)

data class ResultadosRed(val canciones: List<Cancion> = emptyList(), val albumes: List<AlbumRed> = emptyList())

/** El audio de una canción, listo para sonar o bajarse (la dirección caduca a las pocas horas). */
data class AudioRed(
    val url: String,
    /** el «navegador» con el que hay que pedirlo (YouTube solo lo da al mismo que lo pidió) */
    val agente: String,
    val mime: String,
    val kbps: Int,
    val tam: Long,
    /** el álbum, sacado de la descripción automática de YouTube («Provided to YouTube by…») */
    val album: String?,
    val caduca: Long,
)

/** Algo que no se puede escuchar (sin conexión, YouTube no responde, la canción no está en tu país…). */
class FalloRed(mensaje: String, causa: Throwable? = null) : java.io.IOException(mensaje, causa)
