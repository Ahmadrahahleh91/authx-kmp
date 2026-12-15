package io.github.ahmadrahahleh91.authx.catalog.embedded

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class EmbeddedDemoFixtureTest {
    @Test fun onlyPublicTestCredentialsAreAccepted() {
        assertTrue(EmbeddedDemoFixture.accepts("alice", "alice"))
        assertFalse(EmbeddedDemoFixture.accepts("alice", "wrong"))
        assertFalse(EmbeddedDemoFixture.accepts("other", "alice"))
    }
    @Test fun publicDemoConfigurationIsFixed() {
        assertEquals("https://demo.duendesoftware.com", EmbeddedDemoFixture.origin)
        assertEquals("interactive.public", EmbeddedDemoFixture.clientId)
        assertEquals("openid profile api", EmbeddedDemoFixture.scopes)
        assertEquals("http://127.0.0.1:7890/", EmbeddedDemoFixture.redirectUri)
        assertTrue("__RequestVerificationToken" in EmbeddedDemoFixture.script)
    }
}
