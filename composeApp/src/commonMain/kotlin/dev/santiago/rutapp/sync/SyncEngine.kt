package dev.santiago.rutapp.sync

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToOne
import dev.santiago.rutapp.analytics.Analytics
import dev.santiago.rutapp.auth.AuthService
import dev.santiago.rutapp.data.TripRepository
import dev.santiago.rutapp.data.remote.TripsApi
import dev.santiago.rutapp.db.DriverDatabase
import dev.santiago.rutapp.domain.SyncState
import dev.santiago.rutapp.domain.SyncStatus
import dev.santiago.rutapp.platform.NetworkStatus
import io.ktor.client.plugins.ClientRequestException
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.datetime.Clock
import kotlin.coroutines.cancellation.CancellationException

/**
 * Sincronización offline-first:
 *  1. PUSH: vacía el outbox en orden. Éxito -> borra la op y marca SYNCED.
 *     Error 4xx -> FAILED (no tiene sentido reintentar). 401 u otro error -> backoff exponencial
 *     (un 401 es un problema de sesión, no del dato: se reintenta con un token nuevo).
 *  2. PULL: trae viajes del servidor sin pisar cambios locales pendientes.
 *
 * Se dispara al iniciar sesión, al recuperar señal, al encolar algo nuevo, por un tick periódico
 * (backoff) y desde WorkManager en Android (aunque la app esté cerrada).
 * Un Mutex garantiza una sola sincronización a la vez. Sin token no sincroniza.
 * Al cerrar sesión borra los datos locales (dispositivo compartido entre conductores).
 */
class SyncEngine(
    private val db: DriverDatabase,
    private val api: TripsApi,
    private val repository: TripRepository,
    private val network: NetworkStatus,
    private val analytics: Analytics,
    private val auth: AuthService,
    private val clock: () -> Long = { Clock.System.now().toEpochMilliseconds() },
) {
    private val q get() = db.driverQueries
    private val mutex = Mutex()
    private val isSyncing = MutableStateFlow(false)
    private val lastSyncAt = MutableStateFlow<Long?>(null)
    private val lastError = MutableStateFlow<String?>(null)

    val pendingCount: Flow<Long> = q.countOutbox().asFlow().mapToOne(Dispatchers.Default)

    val status: Flow<SyncStatus> = combine(
        network.isOnline, isSyncing, pendingCount, lastSyncAt, lastError,
    ) { online, syncing, pending, last, error ->
        SyncStatus(online, syncing, pending, last, error)
    }

    fun start(scope: CoroutineScope) {
        // Login (o sesión restaurada) -> sync completo. Logout -> borrar datos locales.
        scope.launch {
            var wasSignedIn = false
            auth.session.map { it != null }.distinctUntilChanged().collect { signedIn ->
                if (signedIn) sync() else if (wasSignedIn) clearLocalData()
                wasSignedIn = signedIn
            }
        }
        // Volvió la señal -> sync completo.
        scope.launch { network.isOnline.collect { online -> if (online) sync() } }
        // Se encoló algo nuevo -> intentar push inmediato.
        scope.launch {
            pendingCount.distinctUntilChanged().collect { pending ->
                if (pending > 0 && network.isOnlineNow()) sync(pullFromServer = false)
            }
        }
        // Tick para reintentar ops que estaban en backoff.
        scope.launch {
            while (isActive) {
                delay(RETRY_TICK_MS)
                if (network.isOnlineNow()) sync(pullFromServer = false)
            }
        }
    }

    /** @return true si no quedaron errores en esta pasada. */
    suspend fun sync(pullFromServer: Boolean = true): Boolean = mutex.withLock {
        if (!network.isOnlineNow() || auth.accessToken() == null) return@withLock false
        isSyncing.value = true
        try {
            val pushedAll = pushOutbox()
            if (pullFromServer) repository.refreshFromServer()
            lastSyncAt.value = clock()
            if (pushedAll) lastError.value = null
            pushedAll
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            lastError.value = e.message ?: "Error de red"
            analytics.recordError(e)
            false
        } finally {
            isSyncing.value = false
        }
    }

    /** Espera a que termine un sync en curso para que no vuelva a escribir datos borrados. */
    suspend fun clearLocalData() = mutex.withLock {
        repository.clearLocalData()
        lastSyncAt.value = null
        lastError.value = null
    }

    private suspend fun pushOutbox(): Boolean {
        var allOk = true
        for (op in q.selectDueOutbox(clock()).executeAsList()) {
            try {
                api.confirmDelivery(op.payload, op.idempotencyKey)
                db.transaction {
                    q.deleteOutbox(op.id)
                    q.setSyncState(SyncState.SYNCED.name, op.entityId)
                }
                analytics.log("delivery_synced", mapOf("attempts" to op.attempts + 1))
            } catch (e: ClientRequestException) {
                if (e.response.status == HttpStatusCode.Unauthorized) {
                    scheduleRetry(op.id, op.attempts, e)
                    allOk = false
                    continue
                }
                // Otro 4xx: el servidor rechazó el dato; reintentar no lo arregla.
                db.transaction {
                    q.deleteOutbox(op.id)
                    q.setSyncState(SyncState.FAILED.name, op.entityId)
                }
                analytics.recordError(e)
                allOk = false
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                scheduleRetry(op.id, op.attempts, e)
                allOk = false
            }
        }
        return allOk
    }

    private fun scheduleRetry(opId: Long, attempts: Long, e: Exception) {
        val attempt = attempts + 1
        q.markOutboxFailure(clock() + backoffMs(attempt), e.message, opId)
        lastError.value = "Reintentando (${attempt}): ${e.message ?: "error"}"
    }

    companion object {
        const val RETRY_TICK_MS = 10_000L
        private const val BASE_BACKOFF_MS = 5_000L
        private const val MAX_BACKOFF_MS = 5 * 60_000L

        /** 5s, 10s, 20s, 40s... hasta 5 min. */
        fun backoffMs(attempt: Long): Long {
            val shift = (attempt - 1).coerceIn(0, 10).toInt()
            return (BASE_BACKOFF_MS shl shift).coerceAtMost(MAX_BACKOFF_MS)
        }
    }
}
