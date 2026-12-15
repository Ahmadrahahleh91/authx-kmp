package io.github.ahmadrahahleh91.authx.composetesting

import io.github.ahmadrahahleh91.authx.AuthClient
import io.github.ahmadrahahleh91.authx.AuthConfig
import io.github.ahmadrahahleh91.authx.testing.FakeAuthEngine

/** Use with AuthXProvider in Compose previews and UI tests. */
public fun fakeAuthClient(): AuthClient = AuthClient(AuthConfig("https://example.invalid", "sandbox", "io.github.authx.sandbox:/callback"), FakeAuthEngine())
