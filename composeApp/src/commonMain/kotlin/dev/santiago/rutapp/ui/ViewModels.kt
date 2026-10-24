package dev.santiago.rutapp.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.santiago.rutapp.analytics.Analytics
import dev.santiago.rutapp.auth.AuthService
import dev.santiago.rutapp.data.TripRepository
import dev.santiago.rutapp.domain.SyncStatus
import dev.santiago.rutapp.domain.Trip
import dev.santiago.rutapp.platform.NetworkSimulator
import dev.santiago.rutapp.sync.SyncEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class LoginViewModel(
    private val auth: AuthService,
    private val analytics: Analytics,
) : ViewModel() {
    private val _loading = MutableStateFlow(false)
    val loading: StateFlow<Boolean> = _loading.asStateFlow()

    fun signIn() {
        viewModelScope.launch {
            _loading.value = true
            auth.signIn()
                .onSuccess {
                    analytics.setUserId(it.oid)
                    analytics.log("login", mapOf("method" to "entra_id"))
                }
                .onFailure { analytics.recordError(it) }
            _loading.value = false
        }
    }
}

class TripsViewModel(
    private val repository: TripRepository,
    private val syncEngine: SyncEngine,
    private val simulator: NetworkSimulator,
    private val auth: AuthService,
    private val analytics: Analytics,
) : ViewModel() {

    val trips: StateFlow<List<Trip>> = repository.observeTrips()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val syncStatus: StateFlow<SyncStatus> = syncEngine.status
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SyncStatus())

    val simulateOffline: StateFlow<Boolean> = simulator.forcedOffline.asStateFlow()

    fun setSimulateOffline(value: Boolean) {
        simulator.forcedOffline.value = value
        analytics.log("simulate_offline", mapOf("enabled" to value))
    }

    fun syncNow() {
        viewModelScope.launch { syncEngine.sync() }
    }

    /** Guarda local + outbox. Funciona sin señal; el SyncEngine la sube después. */
    fun confirmDelivery(deliveryId: String, signatureSvg: String) {
        viewModelScope.launch(Dispatchers.Default) {
            repository.confirmDelivery(deliveryId, signatureSvg)
            analytics.log("delivery_confirmed", mapOf("online" to syncStatus.value.isOnline))
        }
    }

    fun signOut() {
        analytics.setUserId(null)
        auth.signOut()
    }
}
