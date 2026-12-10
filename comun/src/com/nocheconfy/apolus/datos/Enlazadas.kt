// Las canciones que suenan desde otro aparato enlazado (las del móvil que el PC no tiene, y al revés). No se guardan:
// viven mientras suenan. Su «ruta» y su portada son apolus-enlace://<aparato>/audio/<n> y …/portada/<n>, y el Enlace
// las cambia por la dirección de ese aparato en tu Wi-Fi justo al sonar (ver Enlace.http).
package com.nocheconfy.apolus.datos

import com.nocheconfy.apolus.plataforma.Contexto
import java.io.File
import java.util.concurrent.ConcurrentHashMap

object Enlazadas {
    const val ESQUEMA = "apolus-enlace"
    private val canciones = ConcurrentHashMap<Long, Cancion>()

    fun de(id: Long): Cancion? = if (id < 0) canciones[id] else null

    /** Para que se vea (por su número) una de internet que suena en otro aparato. */
    fun poner(c: Cancion) { if (c.id < 0) canciones[c.id] = c }

    fun es(c: Cancion): Boolean = c.ruta?.startsWith("$ESQUEMA://") == true

    /** La canción [clave] del aparato [aparato] (la crea la primera vez). */
    fun de(aparato: String, clave: Long, titulo: String, artista: String, album: String, duracion: Long, tipo: String, kbps: Int): Cancion {
        val id = EnRed.idDe("enlace|$aparato|$clave")
        val c = Cancion(
            id = id, titulo = titulo, artista = artista, album = album, albumId = EnRed.albumIdDe(album, artista),
            duracion = duracion, carpeta = "", anadida = 0, pista = 0, tipo = tipo, kbps = kbps,
            portadaUrl = "$ESQUEMA://$aparato/portada/$clave", ruta = "$ESQUEMA://$aparato/audio/$clave",
        )
        canciones[id] = c
        return c
    }

    /** De qué aparato es y su número allí. */
    fun origen(c: Cancion): Pair<String, Long>? {
        val r = c.ruta?.takeIf { it.startsWith("$ESQUEMA://") } ?: return null
        val resto = r.removePrefix("$ESQUEMA://")
        val aparato = resto.substringBefore('/')
        val clave = resto.substringAfterLast('/').toLongOrNull() ?: return null
        return aparato to clave
    }
}

/** El número de este aparato para el Enlace y para las escuchas (siempre el mismo, se crea la primera vez). */
object EsteAparato {
    @Volatile private var id: String? = null

    @Synchronized
    fun id(ctx: Contexto): String {
        id?.let { return it }
        val f = File(ctx.filesDir, "dispositivo-id.txt")
        val leido = runCatching { f.takeIf { it.exists() }?.readText()?.trim()?.takeIf { it.length >= 8 } }.getOrNull()
        val nuevo = leido ?: java.util.UUID.randomUUID().toString().also { runCatching { f.writeText(it) } }
        id = nuevo
        return nuevo
    }
}
