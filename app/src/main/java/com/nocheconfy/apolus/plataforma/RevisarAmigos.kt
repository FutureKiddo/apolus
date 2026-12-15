// Con Apolus cerrado: cada cuarto de hora (cuando Android quiera, con internet) mira si alguien te ha pedido amistad
// o ha aceptado la tuya, y avisa (Amigos.revisar). Solo mientras tengas perfil de amigos.
package com.nocheconfy.apolus.plataforma

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.nocheconfy.apolus.amigos.Amigos
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.util.concurrent.TimeUnit

class RevisarAmigos(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        runCatching { Amigos.revisar(applicationContext) }
        return Result.success()
    }

    companion object {
        private const val NOMBRE = "amigos"
        @Volatile private var siguiendo = false

        /** Programa la revisión mientras haya perfil (y la quita si lo borras). */
        fun seguir(ctx: Context) {
            if (!Amigos.disponible || siguiendo) return
            siguiendo = true
            val app = ctx.applicationContext
            CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
                Amigos.perfil.map { it != null }.distinctUntilChanged().collect { hay ->
                    runCatching {
                        val wm = WorkManager.getInstance(app)
                        if (hay) {
                            val pedir = PeriodicWorkRequestBuilder<RevisarAmigos>(15, TimeUnit.MINUTES)
                                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                                .build()
                            wm.enqueueUniquePeriodicWork(NOMBRE, ExistingPeriodicWorkPolicy.KEEP, pedir)
                        } else if (Amigos.sabido.value) {
                            wm.cancelUniqueWork(NOMBRE)
                        }
                    }
                }
            }
        }
    }
}
