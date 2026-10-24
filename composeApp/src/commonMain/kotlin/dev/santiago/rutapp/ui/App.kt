package dev.santiago.rutapp.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import dev.santiago.rutapp.analytics.Analytics
import dev.santiago.rutapp.auth.AuthService
import dev.santiago.rutapp.platform.PlatformBackHandler
import org.koin.compose.KoinContext
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel

/** Navegación mínima por estado: suficiente para 3 pantallas y fácil de explicar. */
sealed interface Screen {
    data object Trips : Screen
    data class TripDetail(val tripId: String) : Screen
    data class Signature(val tripId: String, val deliveryId: String) : Screen
}

private val RutColors = lightColorScheme(
    primary = Color(0xFF0B5FFF),
    secondary = Color(0xFF00A86B),
    error = Color(0xFFD93025),
)

@Composable
fun App() {
    MaterialTheme(colorScheme = RutColors) {
        KoinContext {
            val auth = koinInject<AuthService>()
            val analytics = koinInject<Analytics>()
            val session by auth.session.collectAsState()
            if (session == null) LaunchedEffect(Unit) { analytics.logScreen("login") }
            if (session == null) {
                LoginScreen(koinViewModel())
            } else {
                MainFlow(koinViewModel(), driverName = session!!.displayName)
            }
        }
    }
}

@Composable
private fun MainFlow(vm: TripsViewModel, driverName: String) {
    var screen by remember { mutableStateOf<Screen>(Screen.Trips) }
    val trips by vm.trips.collectAsState()
    val sync by vm.syncStatus.collectAsState()
    val simulateOffline by vm.simulateOffline.collectAsState()
    val analytics = koinInject<Analytics>()

    // Una sola Activity: sin esto Firebase vería toda la app como una única pantalla.
    LaunchedEffect(screen) {
        analytics.logScreen(
            when (screen) {
                Screen.Trips -> "trips"
                is Screen.TripDetail -> "trip_detail"
                is Screen.Signature -> "signature"
            }
        )
    }

    PlatformBackHandler(enabled = screen != Screen.Trips) {
        screen = when (val s = screen) {
            is Screen.Signature -> Screen.TripDetail(s.tripId)
            else -> Screen.Trips
        }
    }

    when (val s = screen) {
        Screen.Trips -> TripsScreen(
            driverName = driverName,
            trips = trips,
            sync = sync,
            simulateOffline = simulateOffline,
            onSimulateOffline = vm::setSimulateOffline,
            onSyncNow = vm::syncNow,
            onSignOut = vm::signOut,
            onTripClick = { screen = Screen.TripDetail(it) },
        )

        is Screen.TripDetail -> {
            val trip = trips.firstOrNull { it.id == s.tripId }
            if (trip != null) TripDetailScreen(
                trip = trip,
                sync = sync,
                onBack = { screen = Screen.Trips },
                onRegisterDelivery = { screen = Screen.Signature(trip.id, it) },
            )
        }

        is Screen.Signature -> {
            val delivery = trips.firstOrNull { it.id == s.tripId }?.deliveries?.firstOrNull { it.id == s.deliveryId }
            if (delivery != null) SignatureScreen(
                delivery = delivery,
                isOnline = sync.isOnline,
                onBack = { screen = Screen.TripDetail(s.tripId) },
                onConfirm = { svg ->
                    vm.confirmDelivery(delivery.id, svg)
                    screen = Screen.TripDetail(s.tripId)
                },
            )
        }
    }
}

private fun Analytics.logScreen(name: String) = log("screen_view", mapOf("screen_name" to name))
