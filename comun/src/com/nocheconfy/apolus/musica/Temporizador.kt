// «Parar la música en…»: pone en pausa lo que suena cuando pasa un rato o cuando acaba la canción (para dormirte
// escuchando música). Vive mientras vive Apolus (en el móvil, el servicio de la música lo mantiene).
package com.nocheconfy.apolus.musica

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

object Temporizador {
    /** Cuándo se para (hora del reloj, en ms), o null. */
    var hasta by mutableStateOf<Long?>(null)
        private set

    /** Se para al acabar la canción que suena. */
    var alAcabar by mutableStateOf(false)
        private set

    val puesto: Boolean get() = hasta != null || alAcabar

    private var trabajo: Job? = null
    private val alcance = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    /** Para dentro de [minutos]. */
    fun poner(minutos: Int) {
        quitar()
        val fin = System.currentTimeMillis() + minutos * 60_000L
        hasta = fin
        trabajo = alcance.launch {
            while (true) {
                val falta = fin - System.currentTimeMillis()
                if (falta <= 0) break
                delay(falta.coerceAtMost(1000))
            }
            parar()
        }
    }

    /** Para justo al acabar la canción que suene (si la cambias, la nueva). */
    fun alAcabarLaCancion() {
        quitar()
        alAcabar = true
        trabajo = alcance.launch {
            var antes: Long? = null
            var faltaba = Long.MAX_VALUE
            while (true) {
                val e = Mando.estado.value
                val id = e.cancion?.id
                val falta = if (e.duracion > 0) e.duracion - Mando.posicion() else Long.MAX_VALUE
                // a punto de acabar; o ya ha saltado a la siguiente (se nos ha escapado el final por unos ms)
                if (e.sonando && falta < 350) break
                if (antes != null && id != antes && faltaba < 1500) break
                antes = id
                faltaba = falta
                delay(150)
            }
            parar()
        }
    }

    fun quitar() {
        trabajo?.cancel()
        trabajo = null
        hasta = null
        alAcabar = false
    }

    private fun parar() {
        trabajo = null
        hasta = null
        alAcabar = false
        if (Mando.estado.value.sonando) Mando.alternar()
    }
}
