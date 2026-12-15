package io.github.ahmadrahahleh91.authx.material3

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.ahmadrahahleh91.authx.*

@Composable
public fun AuthSignInButton(state: AuthState, onClick: () -> Unit, modifier: Modifier = Modifier, label: String = "Continue with sign in") {
    val busy = state.phase in setOf(AuthPhase.RESTORING, AuthPhase.SIGNING_IN, AuthPhase.REFRESHING, AuthPhase.SIGNING_OUT)
    Button(onClick, modifier.heightIn(min = 48.dp), enabled = !busy && !state.hasSession) {
        Text(if (state.phase == AuthPhase.SIGNING_IN) "Signing in…" else label)
    }
}

@Composable
public fun AuthErrorText(state: AuthState, modifier: Modifier = Modifier, resolver: AuthErrorMessageResolver? = null) {
    state.error?.let { Text(it.userMessage(resolver), modifier, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium) }
}

@Composable
public fun AuthSessionSummary(state: AuthState, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(if (state.hasSession) "Local session available" else "Signed out", style = MaterialTheme.typography.titleMedium)
        Text(when (state.phase) {
            AuthPhase.RESTORING -> "Restoring secure session"
            AuthPhase.SIGNING_IN -> "Waiting for authorization"
            AuthPhase.REFRESHING -> "Checking access token"
            AuthPhase.SIGNING_OUT -> "Clearing session"
            AuthPhase.ERROR -> "Action failed"
            else -> "Credentials are never shown here."
        }, style = MaterialTheme.typography.bodyMedium)
    }
}
