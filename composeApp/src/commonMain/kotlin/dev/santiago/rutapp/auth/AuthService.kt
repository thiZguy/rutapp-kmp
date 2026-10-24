package dev.santiago.rutapp.auth

import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** [oid]: Object ID del usuario en Entra ID. Identificador opaco, seguro para Analytics. */
data class Session(val oid: String, val displayName: String, val email: String, val accessToken: String)

/**
 * Login corporativo con Microsoft Entra ID. No existe SDK MSAL para KMP:
 * se implementa con MSAL Android (PublicClientApplication) y MSAL iOS (MSALPublicClientApplication)
 * detrás de esta interfaz. El token se adjunta a Ktor con el plugin Auth (bearer).
 */
interface AuthService {
    val session: StateFlow<Session?>
    suspend fun signIn(): Result<Session>
    fun signOut()
}

class FakeMsalAuthService : AuthService {
    private val _session = MutableStateFlow<Session?>(null)
    override val session: StateFlow<Session?> = _session

    override suspend fun signIn(): Result<Session> {
        delay(800) // simula el flujo interactivo de MSAL
        val s = Session("demo-oid-001", "Conductor Demo", "conductor@empresa.cl", "fake-token")
        _session.value = s
        return Result.success(s)
    }

    override fun signOut() {
        _session.value = null
    }
}
