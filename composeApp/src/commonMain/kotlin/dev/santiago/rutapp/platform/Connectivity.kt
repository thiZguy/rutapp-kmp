package dev.santiago.rutapp.platform

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged

/** Implementado por plataforma: ConnectivityManager (Android) / NWPathMonitor (iOS). */
interface ConnectivityMonitor {
    val isOnline: StateFlow<Boolean>
}

/** Switch de la demo para simular "sin señal" sin activar modo avión. */
class NetworkSimulator {
    val forcedOffline = MutableStateFlow(false)
}

/** Conectividad efectiva = red real Y no simulando offline. */
class NetworkStatus(
    private val platform: ConnectivityMonitor,
    private val simulator: NetworkSimulator,
) {
    val isOnline: Flow<Boolean> =
        combine(platform.isOnline, simulator.forcedOffline) { real, forcedOff -> real && !forcedOff }
            .distinctUntilChanged()

    fun isOnlineNow(): Boolean = platform.isOnline.value && !simulator.forcedOffline.value
}
