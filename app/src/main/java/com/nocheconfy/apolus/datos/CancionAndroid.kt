// En el móvil, cada canción se toca por su dirección de Android: la del archivo guardado, la de internet
// (apolus-red://…, la resuelve FuenteRed al sonar) o la de MediaStore.
package com.nocheconfy.apolus.datos

import android.content.ContentUris
import android.net.Uri
import android.provider.MediaStore
import com.nocheconfy.apolus.musica.FuenteRed

val Cancion.uri: Uri
    get() = when {
        archivo != null -> Uri.fromFile(java.io.File(archivo))
        // de otro aparato enlazado: su dirección en tu Wi-Fi
        ruta != null && Enlazadas.es(this) -> Uri.parse(com.nocheconfy.apolus.enlace.Enlace.http(ruta) ?: ruta)
        red != null -> FuenteRed.uri(red)
        else -> ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id)
    }
