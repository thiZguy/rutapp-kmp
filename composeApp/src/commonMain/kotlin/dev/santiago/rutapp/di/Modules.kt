package dev.santiago.rutapp.di

import dev.santiago.rutapp.analytics.Analytics
import dev.santiago.rutapp.analytics.ConsoleAnalytics
import dev.santiago.rutapp.auth.AuthService
import dev.santiago.rutapp.auth.FakeMsalAuthService
import dev.santiago.rutapp.data.TripRepository
import dev.santiago.rutapp.data.remote.FakeBackend
import dev.santiago.rutapp.data.remote.TripsApi
import dev.santiago.rutapp.data.remote.createHttpClient
import dev.santiago.rutapp.db.DriverDatabase
import dev.santiago.rutapp.platform.NetworkSimulator
import dev.santiago.rutapp.platform.NetworkStatus
import dev.santiago.rutapp.platform.platformModule
import dev.santiago.rutapp.sync.SyncEngine
import dev.santiago.rutapp.ui.LoginViewModel
import dev.santiago.rutapp.ui.TripsViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.koin.core.context.startKoin
import org.koin.core.module.dsl.viewModelOf
import org.koin.dsl.KoinAppDeclaration
import org.koin.dsl.module

/** Scope de vida de la app (sobrevive a pantallas y ViewModels). */
class AppScope(val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default))

val appModule = module {
    single { AppScope() }
    single { NetworkSimulator() }
    single { NetworkStatus(get(), get()) }
    single { FakeBackend(get()) }
    single { createHttpClient(get<FakeBackend>().engine) }
    single { TripsApi(get()) }
    single { DriverDatabase(get()) }
    single { TripRepository(get(), get()) }
    single<Analytics> { ConsoleAnalytics() }
    single<AuthService> { FakeMsalAuthService() }
    single { SyncEngine(get(), get(), get(), get(), get()) }
    viewModelOf(::LoginViewModel)
    viewModelOf(::TripsViewModel)
}

fun initKoin(config: KoinAppDeclaration = {}) {
    val koin = startKoin {
        config()
        modules(appModule, platformModule)
    }.koin
    koin.get<SyncEngine>().start(koin.get<AppScope>().scope)
}
