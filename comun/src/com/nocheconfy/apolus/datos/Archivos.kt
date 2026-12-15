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

/**
 * Escribir en segundo plano, de uno en uno y en el orden pedido. Lo que se guarda solo mientras suena la música (lo
 * escuchado cada 15 s, la cola, el diario) se escribía en el hilo de la ventana, y en Windows, con el antivirus mirando
 * cada archivo nuevo, eso daba tirones al bajar con la rueda.
 */
object Guardado {
    private val hilo = java.util.concurrent.Executors.newSingleThreadExecutor { r ->
        Thread(r, "Apolus-guardar").apply { isDaemon = true }
    }
    private val esperando = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()

    /**
     * Hace [trabajo] en segundo plano. Con [clave], si ya hay uno igual esperando no se pone otro: por eso [trabajo] debe
     * leer lo que guarda al empezar, no al pedirlo (así el que espera escribe lo último).
     */
    fun hacer(clave: String? = null, trabajo: () -> Unit) {
        if (clave != null && !esperando.add(clave)) return
        hilo.execute {
            if (clave != null) esperando.remove(clave)
            try { trabajo() } catch (e: Throwable) { }
        }
    }

    /** Espera (como mucho [ms]) a que se escriba lo pendiente: al cerrar Apolus. */
    fun esperar(ms: Long = 3000) {
        try { hilo.submit {}.get(ms, java.util.concurrent.TimeUnit.MILLISECONDS) } catch (e: Exception) { }
    }
}
