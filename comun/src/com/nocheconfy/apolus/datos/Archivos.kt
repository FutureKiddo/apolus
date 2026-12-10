// Guardar un archivo sin que se quede a medias: se escribe en «x.tmp» y luego se pone en su sitio. En Android, renameTo
// reemplaza el que había; en Windows NO (falla si ya existe), así que aquí se usa Files.move con REPLACE_EXISTING, que
// hace lo mismo en los dos.
package com.nocheconfy.apolus.datos

import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/** Pone [tmp] en el sitio de [destino] (reemplazándolo). */
fun reemplazar(tmp: File, destino: File): Boolean = try {
    Files.move(tmp.toPath(), destino.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
    true
} catch (e: Exception) {
    try {
        Files.move(tmp.toPath(), destino.toPath(), StandardCopyOption.REPLACE_EXISTING)
        true
    } catch (e2: Exception) {
        false
    }
}
