package io.github.ahmadrahahleh91.authx.appauth

import io.github.ahmadrahahleh91.authx.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** Objective-C-compatible boundary; no credentials are written to UI state. */
public interface NativeAuthCallback {
    public fun complete(token: String?, errorCode: String?)
}
public interface NativeAppAuthBridge {
    public fun authorize(issuer: String, clientId: String, redirectUri: String, scopes: String, callback: NativeAuthCallback)
    public fun freshAccessToken(callback: NativeAuthCallback)
    public fun forceRefresh(callback: NativeAuthCallback)
    public fun savedConfiguration(callback: NativeAuthCallback)
    public fun restoreSession(descriptor: String, callback: NativeAuthCallback)
    public fun clearSession(callback: NativeAuthCallback)
    public fun cancelOperation()
    public fun endSession(redirectUri: String, callback: NativeAuthCallback)
    public fun revokeTokens(callback: NativeAuthCallback)
    public fun protectedGet(url: String, callback: NativeAuthCallback)
    /** Flags and epoch milliseconds only, not token values. */
    public fun sessionMetadata(): String
}
public class IosAppAuthEngine(private val bridge: NativeAppAuthBridge) : AuthEngine {
    override suspend fun authorize(config: AuthConfig): Unit = withContext(Dispatchers.Main.immediate) {
        awaitResult { bridge.authorize(config.issuer, config.clientId, config.redirectUri, config.scopes.sorted().joinToString(" "), it) }
        Unit
    }
    override suspend fun freshAccessToken(): String = withContext(Dispatchers.Main.immediate) {
        awaitResult(bridge::freshAccessToken) ?: throw AuthException(AuthErrorCode.TOKEN_FAILED)
    }
    override suspend fun forceRefresh(): String = withContext(Dispatchers.Main.immediate) {
        awaitResult(bridge::forceRefresh) ?: throw AuthException(AuthErrorCode.TOKEN_FAILED)
    }
    override suspend fun savedConfiguration(): AuthConfig? = withContext(Dispatchers.Main.immediate) {
        awaitResult(bridge::savedConfiguration)?.let { descriptor ->
            try { authConfigFromSessionDescriptor(descriptor) } catch (_: Exception) { throw AuthException(AuthErrorCode.STORAGE_FAILED) }
        }
    }
    override suspend fun restoreSession(config: AuthConfig): Boolean = withContext(Dispatchers.Main.immediate) {
        awaitResult { bridge.restoreSession(config.sessionDescriptor(), it) } == "true"
    }
    override suspend fun clearSession(): Unit = withContext(Dispatchers.Main.immediate) { awaitResult(bridge::clearSession); Unit }
    override suspend fun endSession(config: AuthConfig): Unit = withContext(Dispatchers.Main.immediate) {
        try { awaitResult { bridge.endSession(config.redirectUri, it) }; Unit }
        catch (e: CancellationException) { withContext(NonCancellable) { bridge.cancelOperation() }; throw e }
    }
    override suspend fun revokeTokens(config: AuthConfig): Unit = withContext(Dispatchers.Main.immediate) { awaitResult(bridge::revokeTokens); Unit }
    override suspend fun protectedGet(url: String): Int = withContext(Dispatchers.Main.immediate) {
        awaitResult { bridge.protectedGet(url, it) }?.toIntOrNull() ?: throw AuthException(AuthErrorCode.API_FAILED)
    }
    override suspend fun sessionInfo(): AuthSessionInfo = withContext(Dispatchers.Main.immediate) {
        val p = bridge.sessionMetadata().split('|')
        if (p.size != 5) AuthSessionInfo() else AuthSessionInfo(p[0] == "1", p[1] == "1", p[2].toLongOrNull(), p[3] == "1", p[4] == "1")
    }
    private suspend fun awaitResult(start: (NativeAuthCallback) -> Unit): String? = suspendCancellableCoroutine { continuation ->
        start(object : NativeAuthCallback {
            override fun complete(token: String?, errorCode: String?) {
                if (!continuation.isActive) return
                if (errorCode == null) continuation.resume(token)
                else continuation.resumeWithException(AuthException(AuthErrorCode.entries.firstOrNull { it.name == errorCode } ?: AuthErrorCode.UNKNOWN))
            }
        })
    }
}
