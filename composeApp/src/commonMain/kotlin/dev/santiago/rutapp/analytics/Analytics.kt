package dev.santiago.rutapp.analytics

/**
 * Abstracción para Firebase Analytics + Crashlytics. En producción:
 * Android -> FirebaseAnalytics/FirebaseCrashlytics, iOS -> SDK de Firebase vía
 * interfaz inyectada (o GitLive firebase-kotlin-sdk). CrashKiOS para símbolos Kotlin.
 */
interface Analytics {
    fun log(event: String, params: Map<String, Any> = emptyMap())
    fun recordError(throwable: Throwable)
}

class ConsoleAnalytics : Analytics {
    override fun log(event: String, params: Map<String, Any>) = println("[analytics] $event $params")
    override fun recordError(throwable: Throwable) = println("[crashlytics] ${throwable::class.simpleName}: ${throwable.message}")
}
