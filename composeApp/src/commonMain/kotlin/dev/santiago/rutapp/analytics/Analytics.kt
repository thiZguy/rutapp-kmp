package dev.santiago.rutapp.analytics

/**
 * Abstracción para Firebase Analytics + Crashlytics. La lógica (ViewModels, SyncEngine) solo
 * conoce esta interfaz; la implementación la elige cada plataforma en su `platformModule`.
 * Android -> [AndroidFirebaseAnalytics]. iOS -> [ConsoleAnalytics] por ahora; en producción,
 * SDK de Firebase en Swift detrás de esta interfaz + CrashKiOS para símbolos Kotlin.
 */
interface Analytics {
    fun log(event: String, params: Map<String, Any> = emptyMap())
    fun recordError(throwable: Throwable)

    /** ID opaco del usuario (oid de Entra ID). Nunca email ni nombre: es PII. */
    fun setUserId(id: String?)
}

class ConsoleAnalytics : Analytics {
    override fun log(event: String, params: Map<String, Any>) = println("[analytics] $event $params")
    override fun recordError(throwable: Throwable) = println("[crashlytics] ${throwable::class.simpleName}: ${throwable.message}")
    override fun setUserId(id: String?) = println("[analytics] userId=$id")
}
