// Tu música del móvil: lo que Android tiene apuntado (MediaStore), sin copiar nada.
package com.nocheconfy.apolus.datos

import android.os.Build
import android.provider.MediaStore
import com.nocheconfy.apolus.plataforma.Contexto

object Escaner {
    fun leer(ctx: Contexto): List<Cancion> {
        val columnas = buildList {
            add(MediaStore.Audio.Media._ID)
            add(MediaStore.Audio.Media.TITLE)
            add(MediaStore.Audio.Media.ARTIST)
            add(MediaStore.Audio.Media.ALBUM)
            add(MediaStore.Audio.Media.ALBUM_ID)
            add(MediaStore.Audio.Media.DURATION)
            add(MediaStore.Audio.Media.RELATIVE_PATH)
            add(MediaStore.Audio.Media.DATE_ADDED)
            add(MediaStore.Audio.Media.TRACK)
            add(MediaStore.Audio.Media.MIME_TYPE)
            if (Build.VERSION.SDK_INT >= 30) add(MediaStore.Audio.Media.BITRATE)
        }.toTypedArray()
        val lista = mutableListOf<Cancion>()
        try {
            ctx.contentResolver.query(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, columnas,
                // solo música de verdad: ni tonos, ni notas de voz, ni sonidos de menos de 30 s
                "${MediaStore.Audio.Media.IS_MUSIC} != 0 AND ${MediaStore.Audio.Media.DURATION} >= ${(Op.duracionMin.v * 1000).toLong()}",
                null, "${MediaStore.Audio.Media.TITLE} COLLATE NOCASE",
            )?.use { c ->
                val iId = c.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                val iTit = c.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
                val iArt = c.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
                val iAlb = c.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
                val iAlbId = c.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID)
                val iDur = c.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
                val iRuta = c.getColumnIndexOrThrow(MediaStore.Audio.Media.RELATIVE_PATH)
                val iFecha = c.getColumnIndexOrThrow(MediaStore.Audio.Media.DATE_ADDED)
                val iPista = c.getColumnIndexOrThrow(MediaStore.Audio.Media.TRACK)
                val iTipo = c.getColumnIndexOrThrow(MediaStore.Audio.Media.MIME_TYPE)
                val iKbps = if (Build.VERSION.SDK_INT >= 30) c.getColumnIndex(MediaStore.Audio.Media.BITRATE) else -1
                while (c.moveToNext()) {
                    val artista = c.getString(iArt).orEmpty().let { if (it == "<unknown>") "" else it }
                    lista += Cancion(
                        id = c.getLong(iId),
                        titulo = c.getString(iTit).orEmpty().ifBlank { "Sin título" },
                        artista = artista.ifBlank { "Artista desconocido" },
                        album = c.getString(iAlb).orEmpty().ifBlank { "Sin álbum" },
                        albumId = c.getLong(iAlbId),
                        duracion = c.getLong(iDur),
                        carpeta = c.getString(iRuta).orEmpty().trimEnd('/'),
                        anadida = c.getLong(iFecha) * 1000,
                        pista = c.getInt(iPista) % 1000,
                        tipo = c.getString(iTipo).orEmpty(),
                        kbps = if (iKbps >= 0) (c.getLong(iKbps) / 1000).toInt() else 0,
                    )
                }
            }
        } catch (e: SecurityException) {
            // sin permiso todavía: la lista se queda vacía y la app lo pide
        }
        return lista
    }
}
