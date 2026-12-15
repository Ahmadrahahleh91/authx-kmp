package io.github.ahmadrahahleh91.authx

/** One client per engine; operations are serialized by AuthClient. */
public interface AuthEngine {
    public suspend fun authorize(config: AuthConfig)
    public suspend fun freshAccessToken(): String
    public suspend fun clearSession()

    /** Optional persistence. Returns only non-secret configuration, never tokens. */
    public suspend fun savedConfiguration(): AuthConfig? = null
    /** Load a matching session. An expired access token can be recovered with a refresh token. */
    public suspend fun restoreSession(config: AuthConfig): Boolean = false
    /** Force a refresh even if the cached access token is still valid. */
    public suspend fun forceRefresh(): String = throw AuthException(AuthErrorCode.UNSUPPORTED_OPERATION)
    /** Complete provider logout; AuthClient clears the local session after confirmation. */
    public suspend fun endSession(config: AuthConfig): Unit = throw AuthException(AuthErrorCode.UNSUPPORTED_OPERATION)
    /** Revoke available refresh and access tokens. AuthClient then clears local credentials. */
    public suspend fun revokeTokens(config: AuthConfig): Unit = throw AuthException(AuthErrorCode.UNSUPPORTED_OPERATION)
    /** HTTPS GET with a fresh bearer token. No redirects or response bodies exposed. */
    public suspend fun protectedGet(url: String): Int = throw AuthException(AuthErrorCode.UNSUPPORTED_OPERATION)
    public suspend fun sessionInfo(): AuthSessionInfo = AuthSessionInfo()
}

/** Redacted metadata only; safe to render in a developer catalog. */
public data class AuthSessionInfo(
    public val persistent: Boolean = false,
    public val hasRefreshToken: Boolean = false,
    public val expiresAtEpochMillis: Long? = null,
    public val canEndSession: Boolean = false,
    public val canRevoke: Boolean = false,
)
