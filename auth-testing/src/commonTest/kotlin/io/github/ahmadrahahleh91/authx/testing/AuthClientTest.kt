package io.github.ahmadrahahleh91.authx.testing

import io.github.ahmadrahahleh91.authx.*
import kotlinx.coroutines.*
import kotlinx.coroutines.test.runTest
import kotlin.test.*

class AuthClientTest {
    private val config = AuthConfig("https://example.invalid", "test-client", "io.github.authx.test:/callback")
    @Test fun lifecycle() = runTest {
        val engine = FakeAuthEngine()
        val client = AuthClient(config, engine)
        assertEquals(AuthPhase.SIGNED_OUT, client.state.value.phase)
        client.signIn()
        assertEquals(AuthPhase.SIGNED_IN, client.state.value.phase)
        assertTrue(client.getFreshAccessToken().startsWith("sandbox-only-token-"))
        assertFalse(client.state.value.toString().contains("sandbox-only-token"))
        client.signOut()
        assertFalse(client.state.value.hasSession)
        assertFailsWith<AuthException> { client.getFreshAccessToken() }
    }
    @Test fun repeatedSignInSerialized() = runTest {
        val engine = FakeAuthEngine()
        val client = AuthClient(config, engine)
        coroutineScope { repeat(12) { launch { client.signIn() } } }
        assertEquals(1, engine.authorizationCount)
    }
    @Test fun cancellationAndErrors() = runTest {
        val engine = FakeAuthEngine()
        val client = AuthClient(config, engine)
        engine.nextError = AuthErrorCode.CANCELLED
        assertFailsWith<AuthException> { client.signIn() }
        assertEquals(AuthPhase.SIGNED_OUT, client.state.value.phase)
        assertEquals(AuthErrorCode.CANCELLED, client.state.value.error)
        client.signIn()
        engine.nextError = AuthErrorCode.TOKEN_FAILED
        assertFailsWith<AuthException> { client.getFreshAccessToken() }
        assertTrue(client.state.value.hasSession)
        client.getFreshAccessToken()
        assertEquals(AuthPhase.SIGNED_IN, client.state.value.phase)
        engine.nextError = AuthErrorCode.SESSION_EXPIRED
        assertFailsWith<AuthException> { client.getFreshAccessToken() }
        assertFalse(client.state.value.hasSession)
    }
    @Test fun restoreAfterRestartAndRejectOtherProvider() = runTest {
        val store = FakeSessionStore()
        AuthClient(config, FakeAuthEngine(store)).signIn()
        val engine = FakeAuthEngine(store)
        val client = AuthClient(config, engine)
        assertEquals(config, engine.savedConfiguration())
        assertTrue(client.restoreSession())
        assertEquals(0, engine.authorizationCount)
        assertTrue(client.state.value.sessionInfo.persistent)
        assertFailsWith<AuthException> { AuthClient(config.copy(clientId = "wrong"), FakeAuthEngine(store)).restoreSession() }
        assertEquals(config, engine.savedConfiguration())
        client.signOut()
        assertNull(engine.savedConfiguration())
    }
    @Test fun remoteLogoutAndRevocation() = runTest {
        val engine = FakeAuthEngine(FakeSessionStore())
        val client = AuthClient(config, engine)
        client.signIn()
        engine.nextError = AuthErrorCode.CANCELLED
        assertFailsWith<AuthException> { client.signOutRemotely() }
        assertTrue(client.state.value.hasSession)
        client.signOutRemotely()
        assertFalse(client.state.value.hasSession)
        assertEquals(1, engine.logoutCount)
        client.signIn()
        assertTrue(client.forceRefresh().isNotBlank())
        assertEquals(200, client.protectedGet("https://example.invalid/api"))
        engine.nextError = AuthErrorCode.REVOCATION_FAILED
        assertFailsWith<AuthException> { client.revokeSession() }
        assertFalse(client.state.value.hasSession)
        assertNull(engine.savedConfiguration())
    }
    @Test fun invalidConfigurationAndMessages() {
        assertFailsWith<IllegalArgumentException> { config.copy(issuer = "http://example.invalid") }
        assertFailsWith<IllegalArgumentException> { config.copy(redirectUri = "https://example.invalid/callback") }
        assertEquals("Custom", AuthErrorCode.NO_SESSION.userMessage(AuthErrorMessageResolver { "Custom" }))
        assertTrue(AuthErrorCode.NO_SESSION.userMessage(AuthErrorMessageResolver { null }).isNotBlank())
    }
}
