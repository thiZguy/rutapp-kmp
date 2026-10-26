package dev.santiago.rutapp.data.remote

import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.plugins.api.createClientPlugin
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.content.TextContent
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.json.Json

const val BASE_URL = "https://api.rutapp.fake"

val appJson = Json { ignoreUnknownKeys = true }

/** [accessToken] se pide en cada request, así nunca viaja un token vencido. */
fun createHttpClient(engine: HttpClientEngine, accessToken: suspend () -> String?) = HttpClient(engine) {
    expectSuccess = true // 4xx/5xx lanzan excepción -> el SyncEngine decide si reintentar
    install(ContentNegotiation) { json(appJson) }
    install(createClientPlugin("BearerToken") {
        onRequest { request, _ -> accessToken()?.let { request.bearerAuth(it) } }
    })
}

class TripsApi(private val client: HttpClient) {

    suspend fun fetchTrips(): List<TripDto> = client.get("$BASE_URL/trips").body()

    /**
     * El payload viaja tal como quedó en el outbox. El header Idempotency-Key
     * permite reintentar sin crear entregas duplicadas en el servidor.
     */
    suspend fun confirmDelivery(payloadJson: String, idempotencyKey: String) {
        client.post("$BASE_URL/deliveries/confirm") {
            header("Idempotency-Key", idempotencyKey)
            setBody(TextContent(payloadJson, ContentType.Application.Json))
        }
    }
}
