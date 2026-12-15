package io.github.ahmadrahahleh91.authx.appauth

import android.content.Intent
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import io.github.ahmadrahahleh91.authx.*
import kotlinx.coroutines.*
import net.openid.appauth.AuthState as NativeState
import net.openid.appauth.AuthorizationException
import net.openid.appauth.AuthorizationRequest
import net.openid.appauth.AuthorizationResponse
import net.openid.appauth.AuthorizationService
import net.openid.appauth.AuthorizationServiceConfiguration
import net.openid.appauth.EndSessionRequest
import net.openid.appauth.EndSessionResponse
import net.openid.appauth.ResponseTypeValues
import java.net.URL
import java.net.URLEncoder
import javax.net.ssl.HttpsURLConnection

/** Construct once in Activity.onCreate. One active stored identity per app; opt out for ephemeral sessions. */
public class AndroidAppAuthEngine(activity: ComponentActivity, private val persistSession: Boolean = true) : AuthEngine, DefaultLifecycleObserver {
    private val service = AuthorizationService(activity.applicationContext)
    private val vault = AndroidSessionVault(activity.applicationContext)
    private var state: NativeState? = null
    private var binding: AuthConfig? = null
    private var pending: CompletableDeferred<Intent?>? = null
    private var destroyed = false
    private val launcher = activity.registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val request = pending
        pending = null
        // AppAuth may return an OAuth error in a non-OK activity result.
        request?.complete(result.data)
    }
    init { activity.lifecycle.addObserver(this) }
    override fun onDestroy(owner: LifecycleOwner) {
        destroyed = true
        pending?.cancel(); pending = null
        state = null; binding = null
        launcher.unregister(); service.dispose(); owner.lifecycle.removeObserver(this)
    }
    private fun checkHost() { if (destroyed) throw AuthException(AuthErrorCode.HOST_UNAVAILABLE) }
    private suspend fun <T> storage(block: () -> T): T = withContext(Dispatchers.IO) { block() }
    private fun validConfiguration(config: AuthConfig, native: AuthorizationServiceConfiguration?): Boolean =
        native != null && native.discoveryDoc?.issuer == config.issuer && secureUri(native.authorizationEndpoint) && secureUri(native.tokenEndpoint)
    private fun secureUri(uri: Uri?): Boolean = uri != null && uri.scheme == "https" && !uri.host.isNullOrBlank() && uri.userInfo == null && uri.fragment == null
    private fun errorCode(error: AuthorizationException?, fallback: AuthErrorCode): AuthErrorCode = when {
        error?.error == "invalid_scope" -> AuthErrorCode.INVALID_SCOPE
        error?.error == "invalid_redirect_uri" -> AuthErrorCode.INVALID_REDIRECT
        error != null && error.type == AuthorizationException.GeneralErrors.USER_CANCELED_AUTH_FLOW.type && error.code == AuthorizationException.GeneralErrors.USER_CANCELED_AUTH_FLOW.code -> AuthErrorCode.CANCELLED
        else -> fallback
    }
    private suspend fun browser(intent: Intent): Intent? {
        checkHost()
        if (pending != null) throw AuthException(AuthErrorCode.HOST_UNAVAILABLE)
        val result = CompletableDeferred<Intent?>()
        pending = result
        try { launcher.launch(intent) }
        catch (_: Exception) { pending = null; throw AuthException(AuthErrorCode.HOST_UNAVAILABLE) }
        // Keep pending registered after caller cancellation until the old Activity result arrives.
        return result.await()
    }
    override suspend fun savedConfiguration(): AuthConfig? = withContext(Dispatchers.Main.immediate) {
        if (!persistSession) return@withContext null
        val record = storage { vault.read() } ?: return@withContext null
        try { authConfigFromSessionDescriptor(record.descriptor) } catch (_: Exception) { throw AuthException(AuthErrorCode.STORAGE_FAILED) }
    }
    override suspend fun restoreSession(config: AuthConfig): Boolean = withContext(Dispatchers.Main.immediate) {
        checkHost()
        if (state != null) {
            if (binding == config) return@withContext true
            throw AuthException(AuthErrorCode.INVALID_CONFIGURATION)
        }
        if (!persistSession) { binding = config; return@withContext false }
        val record = storage { vault.read() } ?: run { binding = config; return@withContext false }
        if (record.descriptor != config.sessionDescriptor()) throw AuthException(AuthErrorCode.INVALID_CONFIGURATION)
        binding = config
        val restored = try { NativeState.jsonDeserialize(record.state) } catch (_: Exception) { throw AuthException(AuthErrorCode.STORAGE_FAILED) }
        val request = restored.lastAuthorizationResponse?.request ?: throw AuthException(AuthErrorCode.STORAGE_FAILED)
        if (!validConfiguration(config, restored.authorizationServiceConfiguration) || request.clientId != config.clientId || request.redirectUri.toString() != config.redirectUri) throw AuthException(AuthErrorCode.STORAGE_FAILED)
        val usable = restored.isAuthorized && (!restored.accessToken.isNullOrBlank() || !restored.refreshToken.isNullOrBlank())
        val expired = restored.accessTokenExpirationTime?.let { it <= System.currentTimeMillis() } == true
        if (!usable || (expired && restored.refreshToken.isNullOrBlank())) { storage { vault.clear() }; return@withContext false }
        state = restored
        true
    }
    private suspend fun save(active: NativeState, config: AuthConfig) {
        if (!persistSession) return
        try { val json = active.jsonSerializeString(); storage { vault.write(config.sessionDescriptor(), json) } }
        catch (e: CancellationException) { throw e }
        catch (_: Exception) {
            state = null
            // Best effort invalidate previous rotated-token snapshot; storage errors are surfaced.
            runCatching { storage { vault.clear() } }
            throw AuthException(AuthErrorCode.STORAGE_FAILED)
        }
    }
    override suspend fun authorize(config: AuthConfig): Unit = withContext(Dispatchers.Main.immediate) {
        checkHost()
        if (pending != null) throw AuthException(AuthErrorCode.HOST_UNAVAILABLE)
        binding = config
        val discovery = CompletableDeferred<AuthorizationServiceConfiguration>()
        AuthorizationServiceConfiguration.fetchFromIssuer(Uri.parse(config.issuer)) { configuration, _ ->
            if (configuration == null) discovery.completeExceptionally(AuthException(AuthErrorCode.DISCOVERY_FAILED)) else discovery.complete(configuration)
        }
        val configuration = discovery.await(); checkHost()
        if (!validConfiguration(config, configuration)) throw AuthException(AuthErrorCode.DISCOVERY_FAILED)
        val request = AuthorizationRequest.Builder(configuration, config.clientId, ResponseTypeValues.CODE, Uri.parse(config.redirectUri))
            .setScopes(config.scopes.sorted()).build()
        val intent = browser(service.getAuthorizationRequestIntent(request)) ?: throw AuthException(AuthErrorCode.CANCELLED)
        val response = AuthorizationResponse.fromIntent(intent)
        val error = AuthorizationException.fromIntent(intent)
        if (response == null || error != null || response.state != request.state) throw AuthException(errorCode(error, AuthErrorCode.AUTHORIZATION_FAILED))
        val candidate = NativeState(response, null)
        val exchanged = CompletableDeferred<Unit>()
        service.performTokenRequest(response.createTokenExchangeRequest()) { tokens, exception ->
            if (tokens == null || exception != null || tokens.accessToken.isNullOrBlank()) exchanged.completeExceptionally(AuthException(errorCode(exception, AuthErrorCode.TOKEN_FAILED)))
            else { candidate.update(tokens, null); exchanged.complete(Unit) }
        }
        exchanged.await(); checkHost()
        withContext(NonCancellable) { save(candidate, config); state = candidate }
    }
    override suspend fun freshAccessToken(): String = refresh(false)
    override suspend fun forceRefresh(): String = refresh(true)
    private suspend fun refresh(force: Boolean): String = withContext(Dispatchers.Main.immediate) {
        checkHost()
        val active = state ?: throw AuthException(AuthErrorCode.NO_SESSION)
        val config = binding ?: throw AuthException(AuthErrorCode.NO_SESSION)
        if (force) {
            if (active.refreshToken.isNullOrBlank()) throw AuthException(AuthErrorCode.UNSUPPORTED_OPERATION)
            active.setNeedsTokenRefresh(true)
        }
        val result = CompletableDeferred<String>()
        active.performActionWithFreshTokens(service) { token, _, error ->
            if (error != null || token.isNullOrBlank()) {
                val expired = error?.error == "invalid_grant" || !active.isAuthorized || active.refreshToken.isNullOrBlank() && active.accessTokenExpirationTime?.let { it <= System.currentTimeMillis() } == true
                result.completeExceptionally(AuthException(if (expired) AuthErrorCode.SESSION_EXPIRED else errorCode(error, AuthErrorCode.TOKEN_FAILED)))
            } else result.complete(token)
        }
        try { val token = result.await(); save(active, config); token }
        catch (e: AuthException) { if (e.code == AuthErrorCode.SESSION_EXPIRED) clearSession(); throw e }
    }
    private fun revocationEndpoint(active: NativeState): Uri? = active.authorizationServiceConfiguration?.discoveryDoc?.docJson?.optString("revocation_endpoint")?.takeIf { it.isNotBlank() }?.let(Uri::parse)?.takeIf(::secureUri)
    override suspend fun sessionInfo(): AuthSessionInfo = withContext(Dispatchers.Main.immediate) {
        val active = state ?: return@withContext AuthSessionInfo()
        AuthSessionInfo(persistSession, !active.refreshToken.isNullOrBlank(), active.accessTokenExpirationTime,
            secureUri(active.authorizationServiceConfiguration?.endSessionEndpoint) && !active.idToken.isNullOrBlank(), revocationEndpoint(active) != null)
    }
    override suspend fun endSession(config: AuthConfig): Unit = withContext(Dispatchers.Main.immediate) {
        val active = state ?: throw AuthException(AuthErrorCode.NO_SESSION)
        val configuration = active.authorizationServiceConfiguration ?: throw AuthException(AuthErrorCode.UNSUPPORTED_OPERATION)
        val idToken = active.idToken ?: throw AuthException(AuthErrorCode.UNSUPPORTED_OPERATION)
        if (!secureUri(configuration.endSessionEndpoint) || config != binding) throw AuthException(AuthErrorCode.UNSUPPORTED_OPERATION)
        val request = EndSessionRequest.Builder(configuration).setIdTokenHint(idToken).setPostLogoutRedirectUri(Uri.parse(config.redirectUri)).build()
        val result = browser(service.getEndSessionRequestIntent(request)) ?: throw AuthException(AuthErrorCode.CANCELLED)
        val error = AuthorizationException.fromIntent(result)
        val response = EndSessionResponse.fromIntent(result)
        if (error != null || response == null || response.state != request.state) throw AuthException(errorCode(error, AuthErrorCode.LOGOUT_FAILED))
    }
    override suspend fun revokeTokens(config: AuthConfig): Unit = withContext(Dispatchers.Main.immediate) {
        val active = state ?: throw AuthException(AuthErrorCode.NO_SESSION)
        if (config != binding) throw AuthException(AuthErrorCode.INVALID_CONFIGURATION)
        val endpoint = revocationEndpoint(active) ?: throw AuthException(AuthErrorCode.UNSUPPORTED_OPERATION)
        val tokens = listOfNotNull(active.refreshToken?.let { it to "refresh_token" }, active.accessToken?.let { it to "access_token" })
        if (tokens.isEmpty()) throw AuthException(AuthErrorCode.NO_SESSION)
        var failed = false
        for ((token, hint) in tokens) {
            val body = listOf("token" to token, "token_type_hint" to hint, "client_id" to config.clientId).joinToString("&") { (k,v) -> "$k=${URLEncoder.encode(v, "UTF-8")}" }
            val status = try { http(endpoint.toString(), body = body) } catch (_: Exception) { -1 }
            if (status != 200) failed = true
        }
        if (failed) throw AuthException(AuthErrorCode.REVOCATION_FAILED)
    }
    override suspend fun protectedGet(url: String): Int {
        if (!secureUri(Uri.parse(url))) throw AuthException(AuthErrorCode.INVALID_CONFIGURATION)
        return http(url, bearer = freshAccessToken())
    }
    private suspend fun http(url: String, body: String? = null, bearer: String? = null): Int = withContext(Dispatchers.IO) {
        try {
            val connection = URL(url).openConnection() as HttpsURLConnection
            try {
                connection.instanceFollowRedirects = false; connection.connectTimeout = 15_000; connection.readTimeout = 15_000; connection.useCaches = false
                connection.requestMethod = if (body == null) "GET" else "POST"
                bearer?.let { connection.setRequestProperty("Authorization", "Bearer $it") }
                if (body != null) { connection.doOutput = true; connection.setRequestProperty("Content-Type", "application/x-www-form-urlencoded"); connection.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) } }
                connection.responseCode
            } finally { connection.disconnect() }
        } catch (_: Exception) { throw AuthException(AuthErrorCode.API_FAILED) }
    }
    override suspend fun clearSession(): Unit = withContext(Dispatchers.Main.immediate) {
        state = null; binding = null
        if (persistSession) storage { vault.clear() }
    }
}
