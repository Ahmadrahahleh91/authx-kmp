package io.github.ahmadrahahleh91.authx.catalog.pages

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.ahmadrahahleh91.authx.*
import io.github.ahmadrahahleh91.authx.compose.collectAuthState
import io.github.ahmadrahahleh91.authx.material3.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import io.github.ahmadrahahleh91.authx.catalog.screens.Section

@Composable internal fun SessionPanel(client: AuthClient, title: String, apiUrl: String? = null, simulated: Boolean = false) {
    val state by client.collectAuthState()
    val scope = rememberCoroutineScope()
    val busy = state.phase in setOf(AuthPhase.RESTORING, AuthPhase.SIGNING_IN, AuthPhase.REFRESHING, AuthPhase.SIGNING_OUT)
    var message by remember(client) { mutableStateOf<String?>(null) }
    var confirmRevoke by remember(client) { mutableStateOf(false) }
    val info = state.sessionInfo
    fun action(block: suspend () -> Unit) { scope.launch { message = null; runAction(block) } }
    Section(title, "Inspect the current session without exposing token values.") {
        AuthSessionSummary(state)
        AuthErrorText(state)
        AuthSignInButton(state, onClick = { action { client.signIn() } }, modifier = Modifier.fillMaxWidth())
        if (!state.hasSession) {
            OutlinedButton(onClick = { action { message = if (client.restoreSession()) "Session restored." else "No saved session." } }, enabled = !busy, modifier = Modifier.fillMaxWidth()) { Text("Restore saved session") }
            if (state.error == AuthErrorCode.STORAGE_FAILED || state.error == AuthErrorCode.INVALID_CONFIGURATION) {
                OutlinedButton(onClick = { action { client.signOut(); message = "Saved credentials cleared." } }, enabled = !busy, modifier = Modifier.fillMaxWidth()) { Text("Clear saved credentials") }
            }
        }
        message?.let { Text(it, color = MaterialTheme.colorScheme.primary) }
    }
    Section("Token lifecycle", "AppAuth refreshes expired access tokens on demand. Force refresh requires a refresh token.") {
        Text("Refresh token: ${if (info.hasRefreshToken) "Available" else "Not available"}")
        Text("Expires at (epoch ms): ${info.expiresAtEpochMillis ?: "Not reported"}", style = MaterialTheme.typography.bodySmall)
        OutlinedButton(onClick = { action { client.getFreshAccessToken(); message = "Fresh access token available. Value hidden." } }, enabled = state.hasSession && !busy, modifier = Modifier.fillMaxWidth()) { Text("Get fresh access token") }
        OutlinedButton(onClick = { action { client.forceRefresh(); message = "Refresh completed. Token values hidden." } }, enabled = state.hasSession && info.hasRefreshToken && !busy, modifier = Modifier.fillMaxWidth()) { Text("Force token refresh") }
    }
    if (apiUrl != null) Section("Protected API", if (simulated) "Simulated response. No network request is sent." else "Call the published Duende test API. Only HTTP status is displayed; credentials and response contents remain hidden.") {
        Text(apiUrl, style = MaterialTheme.typography.bodySmall)
        Button(onClick = { action { val status = client.protectedGet(apiUrl); message = "${if (simulated) "Simulated" else "Protected API"}: HTTP $status" } }, enabled = state.hasSession && !busy, modifier = Modifier.fillMaxWidth()) { Text("Call protected API") }
    }
    Section("Secure storage", if (simulated) "The fake store survives a simulated engine restart, not an app restart." else "Close and reopen the catalog, then return to Live sign-in. The last persisted configuration is restored automatically.") {
        Text(if (info.persistent) if (simulated) "Simulated saved session available" else "Persistent session available" else "No persisted active session")
    }
    Section("Sign out & revocation", "Provider logout, revocation and local logout are distinct operations. Provider support and registration are required.") {
        OutlinedButton(onClick = { action { client.signOut(); message = "Signed out locally." } }, enabled = state.hasSession && !busy, modifier = Modifier.fillMaxWidth()) { Text("Sign out locally") }
        OutlinedButton(onClick = { action { client.signOutRemotely(); message = "Provider logout confirmed; local session cleared." } }, enabled = state.hasSession && info.canEndSession && !busy, modifier = Modifier.fillMaxWidth()) { Text("Sign out at provider") }
        if (state.hasSession && !info.canEndSession) Text("No supported end-session endpoint or ID token.", style = MaterialTheme.typography.bodySmall)
        OutlinedButton(onClick = { confirmRevoke = true }, enabled = state.hasSession && info.canRevoke && !busy, modifier = Modifier.fillMaxWidth()) { Text("Revoke tokens & clear session") }
        if (state.hasSession && !info.canRevoke) Text("The provider did not advertise a revocation endpoint.", style = MaterialTheme.typography.bodySmall)
    }
    Section("State inspector", "Redacted metadata only.") {
        Text("phase = ${state.phase.name}")
        Text("hasSession = ${state.hasSession}")
        Text("error = ${state.error?.name ?: "none"}")
        message?.let { Text(it, color = MaterialTheme.colorScheme.primary) }
    }
    if (confirmRevoke) AlertDialog(onDismissRequest = { confirmRevoke = false }, title = { Text("Revoke tokens?") }, text = { Text("AuthX will request revocation of the refresh and access tokens, then clear local credentials even if the server cannot confirm every revocation.") }, confirmButton = {
        TextButton(onClick = { confirmRevoke = false; action { client.revokeSession(); message = "Revocation requests accepted; local session cleared." } }) { Text("Revoke") }
    }, dismissButton = { TextButton(onClick = { confirmRevoke = false }) { Text("Cancel") } })
}
internal suspend fun runAction(action: suspend () -> Unit) {
    try { action() } catch (e: CancellationException) { throw e } catch (_: AuthException) { /* AuthClient exposes sanitized errors. */ }
}
