package io.github.ahmadrahahleh91.authx.catalog.embedded

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import io.github.ahmadrahahleh91.authx.catalog.screens.Page
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

private enum class Outcome { Accepted, Denied, Failed, Timeout, ProviderPage, Redirect, Token, Api, Scope }

private suspend fun EmbeddedDemoRunner.authenticate(username: String, password: String): Outcome {
    return try {
        withTimeoutOrNull(60_000L) {
            suspendCancellableCoroutine<Outcome> { continuation ->
                start(username, password, object : EmbeddedDemoCallback {
                    override fun complete(result: String) {
                        if (continuation.isActive) continuation.resume(when (result) {
                            "accepted" -> Outcome.Accepted
                            "denied" -> Outcome.Denied
                            "provider_page" -> Outcome.ProviderPage
                            "invalid_redirect" -> Outcome.Redirect
                            "invalid_scope" -> Outcome.Scope
                            "token_failed" -> Outcome.Token
                            "api_failed" -> Outcome.Api
                            else -> Outcome.Failed
                        })
                    }
                })
            }
        } ?: Outcome.Timeout
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        Outcome.Failed
    } finally {
        cancel()
    }
}

/** The login and home screens use a transient verified API access, isolated from live AppAuth. */
@Composable
internal fun EmbeddedDemoScreen(runner: EmbeddedDemoRunner?, onBack: () -> Unit) {
    var username by remember { mutableStateOf(EmbeddedDemoFixture.username) }
    var password by remember { mutableStateOf("") }
    var signedIn by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    DisposableEffect(runner) { onDispose { runner?.cancel() } }

    if (signedIn) {
        Page("Home", onBack) {
            Surface(shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.primaryContainer) {
                Column(Modifier.fillMaxWidth().padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("SIGNED IN · LIVE DUENDE DEMO", style = MaterialTheme.typography.labelMedium)
                    Text("Welcome, Alice!", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                    Text("Duende returned an authorization code, the PKCE token exchange succeeded, and the protected API returned HTTP 200.")
                }
            }
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Session overview", style = MaterialTheme.typography.titleMedium)
                    Text("Test account: alice")
                    Text("Authentication: Duende public demo")
                    Text("Storage: none · access token discarded after API test")
                    Text("Protected API: HTTP 200")
                }
            }
            OutlinedButton(onClick = { runner?.cancel(); signedIn = false; username = EmbeddedDemoFixture.username; password = ""; error = null }, modifier = Modifier.fillMaxWidth()) { Text("Sign out") }
        }
    } else {
        Page("Embedded sign-in", onBack) {
            Surface(shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.primaryContainer) {
                Column(Modifier.fillMaxWidth().padding(22.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("AUTHX  /  EMBEDDED LOGIN", style = MaterialTheme.typography.labelMedium)
                    Text("Welcome back", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                    Text("A shared Compose login screen backed by the real Duende public demo, using an internal WebView and authorization code + PKCE.")
                }
            }
            Text("Sign in to your demo account", style = MaterialTheme.typography.titleLarge)
            Text("Only the published alice/alice test account is accepted. The demo sends that account to Duende over HTTPS. Never enter a real password.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            OutlinedTextField(username, { username = it.take(128); error = null }, label = { Text("Username") }, modifier = Modifier.fillMaxWidth(), singleLine = true, enabled = !busy, isError = error != null)
            OutlinedTextField(password, { password = it.take(128); error = null }, label = { Text("Password") }, modifier = Modifier.fillMaxWidth(), singleLine = true, visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password), enabled = !busy, isError = error != null)
            error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium) }
            Button(
                onClick = {
                    val host = runner ?: return@Button
                    val submittedUsername = username
                    val submittedPassword = password
                    password = ""
                    error = null
                    busy = true
                    scope.launch {
                        try {
                            when (host.authenticate(submittedUsername, submittedPassword)) {
                                Outcome.Accepted -> signedIn = true
                                Outcome.Denied -> error = "The demo username or password is incorrect."
                                Outcome.Failed -> error = "The internal WebView could not finish the live test. Try again."
                                Outcome.Timeout -> error = "The provider timed out. Try again."
                                Outcome.ProviderPage -> error = "Duende returned an unexpected page or requires interaction. Try Live sign-in."
                                Outcome.Redirect -> error = "The provider callback was rejected (redirect or state mismatch)."
                                Outcome.Scope -> error = "Duende rejected the requested scopes."
                                Outcome.Token -> error = "The authorization code exchange failed."
                                Outcome.Api -> error = "The protected API did not return HTTP 200."
                            }
                        } finally { busy = false }
                    }
                },
                enabled = runner != null && !busy && username.isNotBlank() && password.isNotEmpty(),
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            ) {
                if (busy) {
                    CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                    Spacer(Modifier.width(10.dp))
                    Text("Signing in…")
                } else Text("Sign in")
            }
            if (runner == null) Text("The platform WebView host is not configured.", color = MaterialTheme.colorScheme.error)
            OutlinedCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Public demo configuration", style = MaterialTheme.typography.titleMedium)
                    Text("Issuer: ${EmbeddedDemoFixture.origin}")
                    Text("Client ID: ${EmbeddedDemoFixture.clientId}")
                    Text("Scopes: ${EmbeddedDemoFixture.scopes}")
                    Text("PKCE: S256")
                    Text("Redirect: ${EmbeddedDemoFixture.redirectUri}")
                    Text("Username: ${EmbeddedDemoFixture.username}")
                    Text("Password: ${EmbeddedDemoFixture.password}")
                    OutlinedButton(onClick = { username = EmbeddedDemoFixture.username; password = EmbeddedDemoFixture.password; error = null }, enabled = !busy, modifier = Modifier.fillMaxWidth()) { Text("Fill demo credentials") }
                }
            }
            HorizontalDivider()
            Text("Experimental public-demo-only OAuth test, not a supported AppAuth WebView transport or production OIDC session. The access token is used only for the protected API test and then discarded. Use Live sign-in for real accounts, consent or MFA. Sign out resets this screen, not the provider cookie session.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
