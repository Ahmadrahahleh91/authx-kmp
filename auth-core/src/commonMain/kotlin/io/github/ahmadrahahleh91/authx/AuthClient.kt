package io.github.ahmadrahahleh91.authx

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Shared orchestration. One engine per client, no credential values in the state. */
public class AuthClient(public val config: AuthConfig, private val engine: AuthEngine) {
    private val lock = Mutex()
    private val mutableState = MutableStateFlow(AuthState())
    public val state: StateFlow<AuthState> = mutableState.asStateFlow()

    private suspend fun signedIn() { mutableState.value = AuthState(AuthPhase.SIGNED_IN, true, sessionInfo = engine.sessionInfo()) }
    private fun code(e: Exception, fallback: AuthErrorCode): AuthErrorCode = (e as? AuthException)?.code ?: fallback
    private fun fail(error: AuthErrorCode, hasSession: Boolean): Nothing {
        mutableState.value = AuthState(AuthPhase.ERROR, hasSession, error, if (hasSession) mutableState.value.sessionInfo else AuthSessionInfo())
        throw AuthException(error)
    }

    public suspend fun restoreSession(): Boolean = lock.withLock {
        if (mutableState.value.hasSession) return@withLock true
        mutableState.value = AuthState(AuthPhase.RESTORING)
        try {
            withContext(NonCancellable) {
                if (engine.restoreSession(config)) { signedIn(); true }
                else { mutableState.value = AuthState(); false }
            }
        } catch (e: CancellationException) { throw e }
        catch (e: Exception) { fail(code(e, AuthErrorCode.STORAGE_FAILED), false) }
    }

    public suspend fun signIn(): Unit = lock.withLock {
        if (mutableState.value.hasSession) return@withLock
        mutableState.value = AuthState(AuthPhase.SIGNING_IN)
        var startedAuthorization = false
        try {
            // Finish restoration before allowing a new browser transaction. A cancelled
            // restoration must not delete an already saved session.
            val restored = withContext(NonCancellable) {
                val found = engine.restoreSession(config)
                if (found) signedIn()
                found
            }
            if (!restored) {
                startedAuthorization = true
                engine.authorize(config)
                withContext(NonCancellable) { signedIn() }
            }
        } catch (e: CancellationException) {
            if (startedAuthorization && !mutableState.value.hasSession) {
                withContext(NonCancellable) {
                    try { engine.clearSession(); mutableState.value = AuthState() }
                    catch (_: Exception) { mutableState.value = AuthState(AuthPhase.ERROR, error = AuthErrorCode.STORAGE_FAILED) }
                }
            } else if (!mutableState.value.hasSession) mutableState.value = AuthState()
            throw e
        } catch (e: Exception) {
            val error = code(e, AuthErrorCode.UNKNOWN)
            mutableState.value = if (error == AuthErrorCode.CANCELLED) AuthState(error = error) else AuthState(AuthPhase.ERROR, error = error)
            throw AuthException(error)
        }
    }

    public suspend fun getFreshAccessToken(): String = refresh(false)
    public suspend fun forceRefresh(): String = refresh(true)
    private suspend fun refresh(force: Boolean): String = lock.withLock {
        if (!mutableState.value.hasSession) throw AuthException(AuthErrorCode.NO_SESSION)
        mutableState.value = mutableState.value.copy(phase = AuthPhase.REFRESHING, error = null)
        try {
            // Finish rotated-token persistence before another operation may run.
            withContext(NonCancellable) {
                val token = if (force) engine.forceRefresh() else engine.freshAccessToken()
                if (token.isBlank()) throw AuthException(AuthErrorCode.TOKEN_FAILED)
                signedIn()
                token
            }
        } catch (e: CancellationException) { throw e }
        catch (e: Exception) {
            val error = code(e, AuthErrorCode.TOKEN_FAILED)
            fail(error, error !in setOf(AuthErrorCode.SESSION_EXPIRED, AuthErrorCode.NO_SESSION, AuthErrorCode.STORAGE_FAILED))
        }
    }

    public suspend fun signOut(): Unit = lock.withLock {
        mutableState.value = mutableState.value.copy(phase = AuthPhase.SIGNING_OUT, error = null)
        try { withContext(NonCancellable) { engine.clearSession(); mutableState.value = AuthState() } }
        catch (e: CancellationException) { throw e }
        catch (e: Exception) { fail(code(e, AuthErrorCode.STORAGE_FAILED), false) }
    }

    /** Requires registered post-logout redirect (same as login callback in this alpha). */
    public suspend fun signOutRemotely(): Unit = lock.withLock {
        if (!mutableState.value.hasSession) throw AuthException(AuthErrorCode.NO_SESSION)
        mutableState.value = mutableState.value.copy(phase = AuthPhase.SIGNING_OUT, error = null)
        var confirmed = false
        try {
            engine.endSession(config)
            confirmed = true
            withContext(NonCancellable) { engine.clearSession(); mutableState.value = AuthState() }
        } catch (e: CancellationException) {
            if (mutableState.value.phase == AuthPhase.SIGNING_OUT) mutableState.value = mutableState.value.copy(phase = AuthPhase.SIGNED_IN)
            throw e
        } catch (e: Exception) { fail(code(e, AuthErrorCode.LOGOUT_FAILED), !confirmed) }
    }

    /** Revocation is destructive. Clear locally even if the provider only partially succeeds. */
    public suspend fun revokeSession(): Unit = lock.withLock {
        if (!mutableState.value.hasSession) throw AuthException(AuthErrorCode.NO_SESSION)
        if (!mutableState.value.sessionInfo.canRevoke) fail(AuthErrorCode.UNSUPPORTED_OPERATION, true)
        mutableState.value = mutableState.value.copy(phase = AuthPhase.SIGNING_OUT, error = null)
        withContext(NonCancellable) {
            var error: AuthErrorCode? = null
            try { engine.revokeTokens(config) } catch (e: Exception) { error = code(e, AuthErrorCode.REVOCATION_FAILED) }
            try { engine.clearSession() } catch (e: Exception) { error = code(e, AuthErrorCode.STORAGE_FAILED) }
            if (error != null) fail(error, false)
            mutableState.value = AuthState()
        }
    }

    /** Developer-supplied trusted HTTPS endpoint only. Never use arbitrary end-user URLs. */
    public suspend fun protectedGet(trustedUrl: String): Int = lock.withLock {
        if (!mutableState.value.hasSession) throw AuthException(AuthErrorCode.NO_SESSION)
        require(trustedUrl.startsWith("https://") && trustedUrl.none(Char::isWhitespace) && '@' !in trustedUrl.substringAfter("https://").substringBefore('/') && '#' !in trustedUrl)
        mutableState.value = mutableState.value.copy(phase = AuthPhase.REFRESHING, error = null)
        try {
            withContext(NonCancellable) { val status = engine.protectedGet(trustedUrl); signedIn(); status }
        } catch (e: CancellationException) { throw e }
        catch (e: Exception) {
            val error = code(e, AuthErrorCode.API_FAILED)
            fail(error, error !in setOf(AuthErrorCode.SESSION_EXPIRED, AuthErrorCode.NO_SESSION, AuthErrorCode.STORAGE_FAILED))
        }
    }
}
