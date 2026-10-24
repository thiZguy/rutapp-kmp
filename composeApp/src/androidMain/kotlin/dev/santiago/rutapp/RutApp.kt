package dev.santiago.rutapp

import android.app.Application
import dev.santiago.rutapp.di.initKoin
import dev.santiago.rutapp.sync.SyncWorker
import org.koin.android.ext.koin.androidContext

class RutApp : Application() {
    override fun onCreate() {
        super.onCreate()
        initKoin { androidContext(this@RutApp) }
        SyncWorker.schedule(this)
    }
}
