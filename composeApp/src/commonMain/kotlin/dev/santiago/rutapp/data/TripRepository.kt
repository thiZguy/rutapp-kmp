package dev.santiago.rutapp.data

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import dev.santiago.rutapp.data.remote.ConfirmDeliveryRequest
import dev.santiago.rutapp.data.remote.TripsApi
import dev.santiago.rutapp.data.remote.appJson
import dev.santiago.rutapp.db.DeliveryEntity
import dev.santiago.rutapp.db.DriverDatabase
import dev.santiago.rutapp.db.TripEntity
import dev.santiago.rutapp.domain.Delivery
import dev.santiago.rutapp.domain.DeliveryStatus
import dev.santiago.rutapp.domain.SyncState
import dev.santiago.rutapp.domain.Trip
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.datetime.Clock
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

const val OP_CONFIRM_DELIVERY = "CONFIRM_DELIVERY"

class TripRepository(
    private val db: DriverDatabase,
    private val api: TripsApi,
    private val clock: () -> Long = { Clock.System.now().toEpochMilliseconds() },
) {
    private val q get() = db.driverQueries

    /** La UI observa la DB: funciona igual con o sin red. */
    fun observeTrips(): Flow<List<Trip>> = combine(
        q.selectAllTrips().asFlow().mapToList(Dispatchers.Default),
        q.selectAllDeliveries().asFlow().mapToList(Dispatchers.Default),
    ) { trips, deliveries ->
        val byTrip = deliveries.map { it.toDomain() }.groupBy { it.tripId }
        trips.map { it.toDomain(byTrip[it.id].orEmpty()) }
    }

    /**
     * Pull del servidor. Resolución de conflictos: un cambio local que aún no
     * se sincroniza (PENDING/FAILED) gana sobre lo que diga el servidor.
     */
    suspend fun refreshFromServer() {
        val remote = api.fetchTrips()
        db.transaction {
            remote.forEach { t ->
                q.upsertTrip(t.id, t.code, t.origin, t.destination, t.scheduledAt)
                t.deliveries.forEach { d ->
                    val local = q.selectDeliveryById(d.id).executeAsOneOrNull()
                    if (local == null || local.syncState == SyncState.SYNCED.name) {
                        q.upsertDelivery(
                            d.id, t.id, d.recipient, d.address, d.status,
                            local?.signatureSvg, d.deliveredAt, SyncState.SYNCED.name,
                        )
                    }
                }
            }
        }
    }

    /**
     * Registrar entrega = escritura local + encolar en outbox, en UNA transacción.
     * No toca la red: el SyncEngine la empuja cuando haya señal.
     */
    @OptIn(ExperimentalUuidApi::class)
    fun confirmDelivery(deliveryId: String, signatureSvg: String) {
        val now = clock()
        val payload = appJson.encodeToString(
            ConfirmDeliveryRequest.serializer(),
            ConfirmDeliveryRequest(deliveryId, signatureSvg, now),
        )
        db.transaction {
            q.markDelivered(signatureSvg, now, deliveryId)
            q.insertOutbox(OP_CONFIRM_DELIVERY, deliveryId, payload, Uuid.random().toString(), now)
        }
    }

    /** Borra todo lo local, incluidas entregas sin subir (la UI avisa antes). */
    fun clearLocalData() {
        db.transaction {
            q.deleteAllOutbox()
            q.deleteAllDeliveries()
            q.deleteAllTrips()
        }
    }
}

private fun TripEntity.toDomain(deliveries: List<Delivery>) =
    Trip(id, code, origin, destination, scheduledAt, deliveries)

private fun DeliveryEntity.toDomain() = Delivery(
    id = id,
    tripId = tripId,
    recipient = recipient,
    address = address,
    status = DeliveryStatus.valueOf(status),
    signatureSvg = signatureSvg,
    deliveredAt = deliveredAt,
    syncState = SyncState.valueOf(syncState),
)
