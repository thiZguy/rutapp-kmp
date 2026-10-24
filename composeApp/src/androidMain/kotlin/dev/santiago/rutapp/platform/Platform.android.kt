package dev.santiago.rutapp.platform

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.driver.android.AndroidSqliteDriver
import dev.santiago.rutapp.BuildConfig
import dev.santiago.rutapp.analytics.Analytics
import dev.santiago.rutapp.analytics.AndroidFirebaseAnalytics
import dev.santiago.rutapp.db.DriverDatabase
import org.koin.android.ext.koin.androidContext
import org.koin.core.module.Module
import org.koin.dsl.module

actual val platformModule: Module = module {
    single<SqlDriver> { AndroidSqliteDriver(DriverDatabase.Schema, androidContext(), "rutapp.db") }
    single<ConnectivityMonitor> { AndroidConnectivityMonitor(androidContext()) }
    single<Analytics> { AndroidFirebaseAnalytics(androidContext()) }
}

actual val isDebugBuild: Boolean = BuildConfig.DEBUG

@Composable
actual fun PlatformBackHandler(enabled: Boolean, onBack: () -> Unit) {
    BackHandler(enabled = enabled, onBack = onBack)
}
