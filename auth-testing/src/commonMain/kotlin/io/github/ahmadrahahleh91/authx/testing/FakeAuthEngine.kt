package io.github.ahmadrahahleh91.authx.testing

import io.github.ahmadrahahleh91.authx.*

/** In-memory persistence fixture, shared between fake engine instances to simulate restart. */
public class FakeSessionStore {
    internal var config: AuthConfig? = null
}

/** Deterministic sandbox. Fake tokens are never usable with a real provider. */
public class FakeAuthEngine(private val store: FakeSessionStore? = null) : AuthEngine {
    public var nextError: AuthErrorCode? = null
    public var authorizationCount: Int = 0
        private set
    public var refreshCount: Int = 0
        private set
    public var logoutCount: Int = 0
        private set
    public var revocationCount: Int = 0
        private set
    private var authorized = false
    private var config: AuthConfig? = null
    private fun checkError() { nextError?.let { nextError = null; if (it == AuthErrorCode.SESSION_EXPIRED) { authorized = false; store?.config = null }; throw AuthException(it) } }
    override suspend fun authorize(config: AuthConfig) { authorizationCount++; checkError(); authorized = true; this.config = config; store?.config = config }
    override suspend fun savedConfiguration(): AuthConfig? = store?.config
    override suspend fun restoreSession(config: AuthConfig): Boolean {
        val saved = store?.config ?: return false
        if (saved != config) throw AuthException(AuthErrorCode.INVALID_CONFIGURATION)
        this.config = config; authorized = true; return true
    }
    override suspend fun freshAccessToken(): String { checkError(); if (!authorized) throw AuthException(AuthErrorCode.NO_SESSION); refreshCount++; return "sandbox-only-token-$refreshCount" }
    override suspend fun forceRefresh(): String = freshAccessToken()
    override suspend fun clearSession() { authorized = false; config = null; store?.config = null; nextError = null }
    override suspend fun sessionInfo(): AuthSessionInfo = if (authorized) AuthSessionInfo(store != null, true, null, true, true) else AuthSessionInfo()
    override suspend fun endSession(config: AuthConfig) { checkError(); if (!authorized) throw AuthException(AuthErrorCode.NO_SESSION); logoutCount++ }
    override suspend fun revokeTokens(config: AuthConfig) { checkError(); if (!authorized) throw AuthException(AuthErrorCode.NO_SESSION); revocationCount++ }
    override suspend fun protectedGet(url: String): Int { freshAccessToken(); return 200 }
}
