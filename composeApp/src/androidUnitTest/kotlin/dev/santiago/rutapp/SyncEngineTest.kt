package dev.santiago.rutapp

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import dev.santiago.rutapp.analytics.ConsoleAnalytics
import dev.santiago.rutapp.auth.AuthService
import dev.santiago.rutapp.auth.Session
import dev.santiago.rutapp.data.TripRepository
import dev.santiago.rutapp.data.remote.FakeBackend
import dev.santiago.rutapp.data.remote.TripsApi
import dev.santiago.rutapp.data.remote.createHttpClient
import dev.santiago.rutapp.db.DriverDatabase
import dev.santiago.rutapp.domain.SyncState
import dev.santiago.rutapp.platform.ConnectivityMonitor
import dev.santiago.rutapp.platform.NetworkSimulator
import dev.santiago.rutapp.platform.NetworkStatus
import dev.santiago.rutapp.sync.SyncEngine
import io.ktor.client.plugins.ClientRequestException
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SyncEngineTest {

    private class TestAuth : AuthService {
        override val session = MutableStateFlow<Session?>(Session("oid-test", "Test", "test@rutapp.cl", "test-token"))
        override suspend fun signIn() = Result.success(session.value!!)
        override fun signOut() { session.value = null }
    }

    private class Env(failureRate: Int) {
        val db = DriverDatabase(JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY).also { DriverDatabase.Schema.create(it) })
        val simulator = NetworkSimulator()
        val connectivity = object : ConnectivityMonitor { override val isOnline = MutableStateFlow(true) }
        var now = 1_000_000L
        val auth = TestAuth()
        val backend = FakeBackend(simulator, failureRatePercent = failureRate, latencyMs = 0)
        val api = TripsApi(createHttpClient(backend.engine) { auth.session.value?.accessToken })
        val repo = TripRepository(db, api) { now }
        val engine = SyncEngine(db, api, repo, NetworkStatus(connectivity, simulator), ConsoleAnalytics(), auth) { now }
        val q get() = db.driverQueries
        fun delivery(id: String) = q.selectDeliveryById(id).executeAsOne()
    }

    @Test
    fun `entrega registrada sin senal queda en outbox y sube al volver la red`() = runBlocking {
        val env = Env(failureRate = 0)
        env.engine.sync()                               // descarga viajes

        env.simulator.forcedOffline.value = true
        env.repo.confirmDelivery("D-1", "<svg/>")
        assertFalse(env.engine.sync())                  // sin red: no hace nada
        assertEquals(1L, env.q.countOutbox().executeAsOne())
        assertEquals(SyncState.PENDING.name, env.delivery("D-1").syncState)

        env.simulator.forcedOffline.value = false
        assertTrue(env.engine.sync())
        assertEquals(0L, env.q.countOutbox().executeAsOne())
        assertEquals(SyncState.SYNCED.name, env.delivery("D-1").syncState)
        assertEquals("DELIVERED", env.delivery("D-1").status)  // el pull no la pisó
    }

    @Test
    fun `error del servidor aplica backoff y mantiene la operacion`() = runBlocking {
        val env = Env(failureRate = 100)
        env.engine.sync()
        env.repo.confirmDelivery("D-2", "<svg/>")

        assertFalse(env.engine.sync(pullFromServer = false))
        val op = env.q.selectAllOutbox().executeAsList().single()
        assertEquals(1L, op.attempts)
        assertEquals(env.now + SyncEngine.backoffMs(1), op.nextAttemptAt)

        // Antes de que venza el backoff no se reintenta.
        env.engine.sync(pullFromServer = false)
        assertEquals(1L, env.q.selectAllOutbox().executeAsList().single().attempts)
    }

    @Test
    fun `pull no pisa una entrega local pendiente de subir`() = runBlocking {
        val env = Env(failureRate = 100)
        env.engine.sync()
        env.repo.confirmDelivery("D-3", "<svg/>")

        env.repo.refreshFromServer()                    // servidor aún la tiene PENDING
        assertEquals("DELIVERED", env.delivery("D-3").status)
        assertEquals(SyncState.PENDING.name, env.delivery("D-3").syncState)
    }

    @Test
    fun `sin sesion no sincroniza y la entrega sigue en el outbox`() = runBlocking {
        val env = Env(failureRate = 0)
        env.engine.sync()
        env.repo.confirmDelivery("D-4", "<svg/>")

        env.auth.signOut()
        assertFalse(env.engine.sync())
        assertEquals(1L, env.q.countOutbox().executeAsOne())
    }

    @Test
    fun `backend responde 401 si la request no lleva token`() = runBlocking {
        val env = Env(failureRate = 0)
        val noTokenApi = TripsApi(createHttpClient(env.backend.engine) { null })
        val e = assertFailsWith<ClientRequestException> { noTokenApi.fetchTrips() }
        assertEquals(HttpStatusCode.Unauthorized, e.response.status)
    }

    @Test
    fun `backoff exponencial con tope`() {
        assertEquals(5_000L, SyncEngine.backoffMs(1))
        assertEquals(10_000L, SyncEngine.backoffMs(2))
        assertEquals(40_000L, SyncEngine.backoffMs(4))
        assertEquals(300_000L, SyncEngine.backoffMs(20))
    }
}
