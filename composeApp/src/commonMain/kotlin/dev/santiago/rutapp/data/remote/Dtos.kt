package dev.santiago.rutapp.data.remote

import kotlinx.serialization.Serializable

@Serializable
data class TripDto(
    val id: String,
    val code: String,
    val origin: String,
    val destination: String,
    val scheduledAt: Long,
    val deliveries: List<DeliveryDto>,
)

@Serializable
data class DeliveryDto(
    val id: String,
    val recipient: String,
    val address: String,
    val status: String,
    val deliveredAt: Long? = null,
)

/** Payload que se guarda en el outbox y se envía tal cual al servidor. */
@Serializable
data class ConfirmDeliveryRequest(
    val deliveryId: String,
    val signatureSvg: String,
    val deliveredAt: Long,
)
