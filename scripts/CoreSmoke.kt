import io.github.ahmadrahahleh91.authx.*
import io.github.ahmadrahahleh91.authx.testing.*
import kotlinx.coroutines.*
import io.github.ahmadrahahleh91.authx.catalog.pages.DuendeDemo

fun main() = runBlocking {
    val config = AuthConfig("https://example.invalid", "native-app", "io.github.authx.test:/callback")
    val engine = FakeAuthEngine()
    val client = AuthClient(config, engine)
    check(client.state.value.phase == AuthPhase.SIGNED_OUT)
    coroutineScope { repeat(40) { launch(Dispatchers.Default) { client.signIn() } } }
    check(engine.authorizationCount == 1)
    check(client.state.value.hasSession)
    check(client.getFreshAccessToken().startsWith("sandbox-only-token"))
    check(!client.state.value.toString().contains("sandbox-only-token"))
    engine.nextError = AuthErrorCode.TOKEN_FAILED
    check(runCatching { client.getFreshAccessToken() }.exceptionOrNull() is AuthException)
    check(client.state.value.hasSession)
    check(client.getFreshAccessToken().isNotBlank())
    engine.nextError = AuthErrorCode.SESSION_EXPIRED
    check(runCatching { client.getFreshAccessToken() }.exceptionOrNull() is AuthException)
    check(!client.state.value.hasSession)
    engine.nextError = AuthErrorCode.CANCELLED
    check(runCatching { client.signIn() }.exceptionOrNull() is AuthException)
    check(client.state.value.phase == AuthPhase.SIGNED_OUT)
    client.signIn(); client.signOut()
    check(client.state.value == AuthState())
    check(runCatching { client.getFreshAccessToken() }.exceptionOrNull() is AuthException)
    check(runCatching { config.copy(issuer = "http://example.invalid") }.isFailure)
    check(runCatching { config.copy(redirectUri = "https://example.invalid/callback") }.isFailure)
    check(AuthErrorCode.CANCELLED.userMessage(AuthErrorMessageResolver { "Custom" }) == "Custom")
    check(AuthErrorCode.entries.all { it.userMessage().isNotBlank() })
    val store = FakeSessionStore()
    val first = AuthClient(config, FakeAuthEngine(store))
    first.signIn()
    val restoredEngine = FakeAuthEngine(store)
    check(restoredEngine.savedConfiguration() == config)
    val restored = AuthClient(config, restoredEngine)
    check(restored.restoreSession())
    check(restoredEngine.authorizationCount == 0)
    check(restored.state.value.sessionInfo.persistent)
    check(restored.state.value.sessionInfo.hasRefreshToken)
    check(restored.forceRefresh().isNotBlank())
    check(restored.protectedGet("https://example.invalid/api") == 200)
    check(runCatching { restored.protectedGet("http://example.invalid/api") }.isFailure)
    check(runCatching { restored.protectedGet("https://evil@example.invalid/api") }.isFailure)
    val wrong = AuthClient(config.copy(clientId = "wrong"), FakeAuthEngine(store))
    check(runCatching { wrong.restoreSession() }.exceptionOrNull() is AuthException)
    check(restoredEngine.savedConfiguration() == config)
    restoredEngine.nextError = AuthErrorCode.CANCELLED
    check(runCatching { restored.signOutRemotely() }.isFailure)
    check(restored.state.value.hasSession)
    restored.signOutRemotely()
    check(restoredEngine.logoutCount == 1 && restoredEngine.savedConfiguration() == null)
    restored.signIn(); restored.revokeSession()
    check(restoredEngine.revocationCount == 1 && !restored.state.value.hasSession)
    restored.signIn(); restoredEngine.nextError = AuthErrorCode.REVOCATION_FAILED
    check(runCatching { restored.revokeSession() }.isFailure)
    check(!restored.state.value.hasSession && restoredEngine.savedConfiguration() == null)
    check(authConfigFromSessionDescriptor(config.sessionDescriptor()) == config)
    check(DuendeDemo.invalidScopes(DuendeDemo.config(config.redirectUri, true)).isEmpty())
    check(DuendeDemo.invalidScopes(DuendeDemo.config(config.redirectUri).copy(scopes = setOf("openid", "api1"))) == setOf("api1"))
    println("PASS: phase 2 restoration, config binding, forced refresh, protected API, remote logout cancellation, revocation success/failure and Duende scopes")
    println("PASS: lifecycle, serialized sign-in, redaction, transient refresh error, expiry, cancellation, local logout, validation and custom messages")
}
