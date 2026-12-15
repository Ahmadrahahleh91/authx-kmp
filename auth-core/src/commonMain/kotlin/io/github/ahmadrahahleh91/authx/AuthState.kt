package io.github.ahmadrahahleh91.authx

public enum class AuthErrorCode { CANCELLED, DISCOVERY_FAILED, AUTHORIZATION_FAILED, TOKEN_FAILED, NO_SESSION, SESSION_EXPIRED, HOST_UNAVAILABLE, INVALID_CONFIGURATION, INVALID_SCOPE, INVALID_REDIRECT, STORAGE_FAILED, UNSUPPORTED_OPERATION, LOGOUT_FAILED, REVOCATION_FAILED, API_FAILED, UNKNOWN }

/** Deliberately does not include raw provider messages, URLs or credentials. */
public class AuthException(public val code: AuthErrorCode) : Exception(code.name)

public enum class AuthPhase { SIGNED_OUT, RESTORING, SIGNING_IN, SIGNED_IN, REFRESHING, SIGNING_OUT, ERROR }

/** Safe to display in a UI: no token values or raw provider responses. */
public data class AuthState(
    public val phase: AuthPhase = AuthPhase.SIGNED_OUT,
    public val hasSession: Boolean = false,
    public val error: AuthErrorCode? = null,
    public val sessionInfo: AuthSessionInfo = AuthSessionInfo(),
)

public fun interface AuthErrorMessageResolver {
    public fun resolve(code: AuthErrorCode): String?
}

public fun AuthErrorCode.userMessage(resolver: AuthErrorMessageResolver? = null): String =
    resolver?.resolve(this) ?: when (this) {
        AuthErrorCode.CANCELLED -> "Sign-in was cancelled."
        AuthErrorCode.DISCOVERY_FAILED -> "Unable to discover the identity provider. Check the issuer and network."
        AuthErrorCode.AUTHORIZATION_FAILED -> "Authorization failed. Check the provider configuration and try again."
        AuthErrorCode.TOKEN_FAILED -> "Unable to obtain a valid access token. Please try again or sign in again."
        AuthErrorCode.SESSION_EXPIRED -> "Your session has expired. Sign in again."
        AuthErrorCode.NO_SESSION -> "Sign in to continue."
        AuthErrorCode.HOST_UNAVAILABLE -> "The authentication window is not available."
        AuthErrorCode.INVALID_CONFIGURATION -> "Check your authentication settings."
        AuthErrorCode.INVALID_SCOPE -> "The provider rejected the requested scopes. Check the client registration."
        AuthErrorCode.INVALID_REDIRECT -> "Register the exact callback URL with the provider."
        AuthErrorCode.STORAGE_FAILED -> "Secure session storage is unavailable. Unlock the device or clear the session and try again."
        AuthErrorCode.UNSUPPORTED_OPERATION -> "This provider or engine does not support the requested operation."
        AuthErrorCode.LOGOUT_FAILED -> "Provider logout was not confirmed. You can still sign out locally."
        AuthErrorCode.REVOCATION_FAILED -> "Token revocation could not be fully confirmed. Local credentials may have been cleared."
        AuthErrorCode.API_FAILED -> "The protected API request failed. Check your network and permissions."
        AuthErrorCode.UNKNOWN -> "Something went wrong. Please try again."
    }
