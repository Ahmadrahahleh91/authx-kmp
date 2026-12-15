package io.github.ahmadrahahleh91.authx.compose

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.CompositionLocalProvider
import io.github.ahmadrahahleh91.authx.AuthClient
import io.github.ahmadrahahleh91.authx.AuthState

public val LocalAuthClient: androidx.compose.runtime.ProvidableCompositionLocal<AuthClient> = staticCompositionLocalOf { error("Install AuthXProvider first") }

@Composable
public fun AuthXProvider(client: AuthClient, content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalAuthClient provides client, content = content)
}

@Composable
public fun AuthClient.collectAuthState(): State<AuthState> = state.collectAsState()
