package dev.santiago.rutapp.data.remote

import dev.santiago.rutapp.platform.NetworkSimulator
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.respondError
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.TextContent
import io.ktor.http.headersOf
import kotlinx.coroutines.delay
import kotlinx.datetime.Clock
import kotlin.random.Random

class NetworkUnavailableException : Exception("Sin conexión")

/**
 * Backend en memoria para la demo (Ktor MockEngine). En producción se reemplaza
 * por OkHttp (Android) / Darwin (iOS) sin tocar TripsApi ni el SyncEngine.
 *
 * - Falla aleatoriamente un % de los POST (503) para ejercitar reintentos.
 * - Respeta Idempotency-Key: un reintento duplicado responde 200 sin duplicar.
 * - Exige `Authorization: Bearer`: sin token responde 401. No valida la firma del token
 *   (un backend real lo validaría contra las claves públicas de Entra ID).
 */
class FakeBackend(
    private val simulator: NetworkSimulator,
    private val failureRatePercent: Int = 20,
    private val latencyMs: Long = 600,
) {
    /** Simula que el servidor rechaza el token (revocado o expirado) aunque la app lo crea vigente. */
    var rejectTokens = false

    private val processedKeys = mutableSetOf<String>()
    private val deliveredAt = mutableMapOf<String, Long>()
    private val now = Clock.System.now().toEpochMilliseconds()
    private val hour = 3_600_000L

    private val trips = listOf(
        TripDto(
            "T-1001", "VJ-1001", "CD Huechuraba", "Providencia", now + hour,
            listOf(
                DeliveryDto("D-1", "Farmacia Central", "Av. Providencia 1208", "PENDING"),
                DeliveryDto("D-2", "Ferretería Los Leones", "Los Leones 455", "PENDING"),
                DeliveryDto("D-3", "Oficina Norte SpA", "Nueva de Lyon 72, of. 501", "PENDING"),
            ),
        ),
        TripDto(
            "T-1002", "VJ-1002", "CD Huechuraba", "Las Condes", now + 3 * hour,
            listOf(
                DeliveryDto("D-4", "Clínica Andes", "Av. Apoquindo 4500", "PENDING"),
                DeliveryDto("D-5", "Minimarket Don Pepe", "Rosario Norte 615", "PENDING"),
            ),
        ),
        TripDto(
            "T-1003", "VJ-1003", "CD Huechuraba", "Quilicura", now + 5 * hour,
            listOf(
                DeliveryDto("D-6", "Bodega Industrial Sur", "Av. Presidente Frei 9800", "PENDING"),
            ),
        ),
    )

    val engine = MockEngine { request ->
        if (simulator.forcedOffline.value) throw NetworkUnavailableException()
        delay(latencyMs)
        val path = request.url.encodedPath
        val hasToken = request.headers[HttpHeaders.Authorization]?.startsWith("Bearer ") == true
        when {
            !hasToken || rejectTokens -> respondError(HttpStatusCode.Unauthorized)

            request.method == HttpMethod.Get && path == "/trips" -> {
                val body = appJson.encodeToString(
                    kotlinx.serialization.builtins.ListSerializer(TripDto.serializer()),
                    trips.map { t ->
                        t.copy(deliveries = t.deliveries.map { d ->
                            deliveredAt[d.id]?.let { d.copy(status = "DELIVERED", deliveredAt = it) } ?: d
                        })
                    },
                )
                respond(body, HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json"))
            }

            request.method == HttpMethod.Post && path == "/deliveries/confirm" -> {
                if (Random.nextInt(100) < failureRatePercent) {
                    respondError(HttpStatusCode.ServiceUnavailable)
                } else {
                    val key = request.headers["Idempotency-Key"].orEmpty()
                    val payload = appJson.decodeFromString(
                        ConfirmDeliveryRequest.serializer(),
                        (request.body as TextContent).text,
                    )
                    // Idempotencia: la misma key procesada dos veces no duplica la entrega.
                    if (processedKeys.add(key)) deliveredAt[payload.deliveryId] = payload.deliveredAt
                    respond("""{"ok":true}""", HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json"))
                }
            }

            else -> respondError(HttpStatusCode.NotFound)
        }
    }
}
