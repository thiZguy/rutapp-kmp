package dev.santiago.rutapp.auth

import android.app.Activity
import android.content.Context
import com.microsoft.identity.client.AcquireTokenParameters
import com.microsoft.identity.client.AcquireTokenSilentParameters
import com.microsoft.identity.client.AuthenticationCallback
import com.microsoft.identity.client.IAccount
import com.microsoft.identity.client.IAuthenticationResult
import com.microsoft.identity.client.IPublicClientApplication
import com.microsoft.identity.client.ISingleAccountPublicClientApplication
import com.microsoft.identity.client.PublicClientApplication
import com.microsoft.identity.client.SilentAuthenticationCallback
import com.microsoft.identity.client.exception.MsalException
import dev.santiago.rutapp.R
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.lang.ref.WeakReference
import java.net.HttpURLConnection
import java.net.URL
import kotlin.coroutines.resume

class LoginCancelledException : Exception("Login cancelado por el usuario")

/**
 * Login real con MSAL Android (modo una sola cuenta). Los callbacks de MSAL se envuelven
 * en corrutinas para que el resto de la app siga usando la interfaz común [AuthService].
 *
 * El login interactivo necesita una Activity: MainActivity se registra con [attach]/[detach].
 * Se guarda como WeakReference para no retenerla si Android la destruye.
 */
class MsalAuthService(context: Context, private val scope: CoroutineScope) : AuthService {
    private val _session = MutableStateFlow<Session?>(null)
    override val session: StateFlow<Session?> = _session.asStateFlow()

    private val app = CompletableDeferred<ISingleAccountPublicClientApplication>()
    private var activity = WeakReference<Activity>(null)

    init {
        PublicClientApplication.createSingleAccountPublicClientApplication(
            context.applicationContext,
            R.raw.auth_config,
            object : IPublicClientApplication.ISingleAccountApplicationCreatedListener {
                override fun onCreated(application: ISingleAccountPublicClientApplication) {
                    app.complete(application)
                }

                override fun onError(exception: MsalException) {
                    app.completeExceptionally(exception)
                }
            },
        )
        // Si quedó una cuenta de una sesión anterior, entra sin pedir login (token silencioso).
        scope.launch { runCatching { restoreSession() } }
    }

    fun attach(activity: Activity) {
        this.activity = WeakReference(activity)
    }

    fun detach(activity: Activity) {
        if (this.activity.get() === activity) this.activity = WeakReference(null)
    }

    override suspend fun signIn(): Result<Session> = runCatching {
        val activity = checkNotNull(activity.get()) { "No hay una Activity para mostrar el login" }
        val app = app.await()
        val result = suspendCancellableCoroutine { cont ->
            val params = AcquireTokenParameters.Builder()
                .startAuthorizationFromActivity(activity)
                .withScopes(SCOPES)
                .withCallback(object : AuthenticationCallback {
                    override fun onSuccess(result: IAuthenticationResult) = cont.resume(Result.success(result))
                    override fun onError(exception: MsalException) = cont.resume(Result.failure(exception))
                    override fun onCancel() = cont.resume(Result.failure(LoginCancelledException()))
                })
                .build()
            app.acquireToken(params)
        }.getOrThrow()
        toSession(result).also { _session.value = it }
    }

    override fun signOut() {
        _session.value = null
        scope.launch { runCatching { app.await().signOut() } }
    }

    override suspend fun accessToken(): String? = runCatching {
        val app = app.await()
        val account = withContext(Dispatchers.IO) { app.currentAccount.currentAccount } ?: return null
        acquireTokenSilent(app, account).accessToken
    }.getOrNull() // p. ej. MsalUiRequiredException: hay que volver a hacer login interactivo

    private suspend fun restoreSession() {
        val app = app.await()
        val account = withContext(Dispatchers.IO) { app.currentAccount.currentAccount } ?: return
        val result = acquireTokenSilent(app, account)
        _session.value = toSession(result)
    }

    private suspend fun acquireTokenSilent(
        app: ISingleAccountPublicClientApplication,
        account: IAccount,
    ): IAuthenticationResult = suspendCancellableCoroutine { cont ->
        val params = AcquireTokenSilentParameters.Builder()
            .forAccount(account)
            .fromAuthority(account.authority)
            .withScopes(SCOPES)
            .withCallback(object : SilentAuthenticationCallback {
                override fun onSuccess(result: IAuthenticationResult) = cont.resume(result)
                override fun onError(exception: MsalException) = cont.resumeWith(Result.failure(exception))
            })
            .build()
        app.acquireTokenSilentAsync(params)
    }

    /** El nombre viene de Microsoft Graph /me: prueba que el access token sirve contra una API real. */
    private suspend fun toSession(result: IAuthenticationResult): Session {
        val account = result.account
        val name = fetchGraphDisplayName(result.accessToken)
            ?: account.claims?.get("name") as? String
            ?: account.username
        return Session(oid = account.id, displayName = name, email = account.username)
    }

    private suspend fun fetchGraphDisplayName(token: String): String? = withContext(Dispatchers.IO) {
        runCatching {
            val conn = URL("https://graph.microsoft.com/v1.0/me").openConnection() as HttpURLConnection
            conn.setRequestProperty("Authorization", "Bearer $token")
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            Json.parseToJsonElement(body).jsonObject["displayName"]?.jsonPrimitive?.content
        }.getOrNull()
    }

    private companion object {
        val SCOPES = listOf("User.Read")
    }
}
