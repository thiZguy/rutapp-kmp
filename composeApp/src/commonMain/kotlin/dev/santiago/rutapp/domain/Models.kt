package dev.santiago.rutapp.domain

enum class DeliveryStatus { PENDING, DELIVERED }

/** Estado de sincronización de un cambio local. */
enum class SyncState { SYNCED, PENDING, FAILED }

data class Delivery(
    val id: String,
    val tripId: String,
    val recipient: String,
    val address: String,
    val status: DeliveryStatus,
    val signatureSvg: String?,
    val deliveredAt: Long?,
    val syncState: SyncState,
)

data class Trip(
    val id: String,
    val code: String,
    val origin: String,
    val destination: String,
    val scheduledAt: Long,
    val deliveries: List<Delivery>,
) {
    val deliveredCount: Int get() = deliveries.count { it.status == DeliveryStatus.DELIVERED }
    val isCompleted: Boolean get() = deliveries.isNotEmpty() && deliveredCount == deliveries.size
    val hasPendingSync: Boolean get() = deliveries.any { it.syncState == SyncState.PENDING }
}

data class SyncStatus(
    val isOnline: Boolean = true,
    val isSyncing: Boolean = false,
    val pendingCount: Long = 0,
    val lastSyncAt: Long? = null,
    val lastError: String? = null,
)
