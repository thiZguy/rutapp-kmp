package dev.santiago.rutapp.analytics

import android.content.Context
import android.os.Bundle
import com.google.firebase.analytics.FirebaseAnalytics
import com.google.firebase.crashlytics.FirebaseCrashlytics

class AndroidFirebaseAnalytics(context: Context) : Analytics {
    private val analytics = FirebaseAnalytics.getInstance(context)
    private val crashlytics = FirebaseCrashlytics.getInstance()

    override fun log(event: String, params: Map<String, Any>) {
        analytics.logEvent(event, params.toBundle())
        // Breadcrumb: si después hay un crash, el reporte muestra qué hizo el conductor antes.
        crashlytics.log("$event $params")
    }

    override fun recordError(throwable: Throwable) = crashlytics.recordException(throwable)

    override fun setUserId(id: String?) {
        analytics.setUserId(id)
        crashlytics.setUserId(id.orEmpty())
    }

    /** Firebase solo acepta String, Long y Double; los Boolean van como "true"/"false". */
    private fun Map<String, Any>.toBundle() = Bundle().apply {
        forEach { (key, value) ->
            when (value) {
                is Int -> putLong(key, value.toLong())
                is Long -> putLong(key, value)
                is Float -> putDouble(key, value.toDouble())
                is Double -> putDouble(key, value)
                else -> putString(key, value.toString())
            }
        }
    }
}
