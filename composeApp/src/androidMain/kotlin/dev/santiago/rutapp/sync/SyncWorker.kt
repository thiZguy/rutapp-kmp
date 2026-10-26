package dev.santiago.rutapp.sync

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import dev.santiago.rutapp.auth.AuthService
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject
import java.util.concurrent.TimeUnit

/**
 * Sincroniza aunque la app esté cerrada. WorkManager solo lo ejecuta con red
 * (constraint CONNECTED) y aplica su propio backoff si devolvemos retry().
 * Equivalente iOS: BGTaskScheduler (BGAppRefreshTask) llamando a SyncEngine.sync().
 */
class SyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params), KoinComponent {

    private val syncEngine: SyncEngine by inject()
    private val auth: AuthService by inject()

    override suspend fun doWork(): Result = when {
        auth.accessToken() == null -> Result.success() // sin sesión: lo pendiente sube al volver a entrar
        syncEngine.sync() -> Result.success()
        else -> Result.retry()
    }

    companion object {
        fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<SyncWorker>(15, TimeUnit.MINUTES)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
                .build()
            WorkManager.getInstance(context)
                .enqueueUniquePeriodicWork("rutapp-sync", ExistingPeriodicWorkPolicy.KEEP, request)
        }
    }
}
