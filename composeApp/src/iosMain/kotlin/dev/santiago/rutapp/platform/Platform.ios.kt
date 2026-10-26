package dev.santiago.rutapp.platform

import androidx.compose.runtime.Composable
import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.driver.native.NativeSqliteDriver
import dev.santiago.rutapp.analytics.Analytics
import dev.santiago.rutapp.analytics.ConsoleAnalytics
import dev.santiago.rutapp.auth.AuthService
import dev.santiago.rutapp.auth.FakeMsalAuthService
import dev.santiago.rutapp.db.DriverDatabase
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.koin.core.module.Module
import org.koin.dsl.module
import platform.Network.nw_path_get_status
import platform.Network.nw_path_monitor_create
import platform.Network.nw_path_monitor_set_queue
import platform.Network.nw_path_monitor_set_update_handler
import platform.Network.nw_path_monitor_start
import platform.Network.nw_path_status_satisfied
import platform.darwin.dispatch_get_main_queue

actual val platformModule: Module = module {
    single<SqlDriver> { NativeSqliteDriver(DriverDatabase.Schema, "rutapp.db") }
    single<ConnectivityMonitor> { IosConnectivityMonitor() }
    single<Analytics> { ConsoleAnalytics() }
    single<AuthService> { FakeMsalAuthService() } // MSAL iOS: pendiente (ver README)
}

actual val isDebugBuild: Boolean = false

@Composable
actual fun PlatformBackHandler(enabled: Boolean, onBack: () -> Unit) = Unit

class IosConnectivityMonitor : ConnectivityMonitor {
    private val _isOnline = MutableStateFlow(true)
    override val isOnline: StateFlow<Boolean> = _isOnline.asStateFlow()
    private val monitor = nw_path_monitor_create()

    init {
        nw_path_monitor_set_update_handler(monitor) { path ->
            _isOnline.value = nw_path_get_status(path) == nw_path_status_satisfied
        }
        nw_path_monitor_set_queue(monitor, dispatch_get_main_queue())
        nw_path_monitor_start(monitor)
    }
}
