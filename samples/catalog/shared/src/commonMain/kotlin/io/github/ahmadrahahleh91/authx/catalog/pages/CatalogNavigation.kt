package io.github.ahmadrahahleh91.authx.catalog.pages

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.ui.NavDisplay
import androidx.savedstate.serialization.SavedStateConfiguration
import io.github.ahmadrahahleh91.authx.*
import io.github.ahmadrahahleh91.authx.material3.*
import io.github.ahmadrahahleh91.authx.testing.FakeAuthEngine
import io.github.ahmadrahahleh91.authx.testing.FakeSessionStore
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.modules.SerializersModule
import kotlinx.serialization.modules.polymorphic
import kotlinx.serialization.modules.subclass

import io.github.ahmadrahahleh91.authx.catalog.theme.CatalogTheme
import io.github.ahmadrahahleh91.authx.catalog.embedded.EmbeddedDemoRunner
import io.github.ahmadrahahleh91.authx.catalog.embedded.EmbeddedDemoScreen
import io.github.ahmadrahahleh91.authx.catalog.screens.*

private const val Redirect = "io.github.ahmadrahahleh91.authx.catalog:/oauth2redirect"
@Serializable private data object Home : NavKey
@Serializable private data object Configuration : NavKey
@Serializable private data object Sandbox : NavKey
@Serializable private data object Live : NavKey
@Serializable private data object Guide : NavKey
@Serializable private data object EmbeddedDemo : NavKey
private val navConfiguration = SavedStateConfiguration {
    serializersModule = SerializersModule {
        polymorphic(NavKey::class) {
            subclass(Home::class, Home.serializer())
            subclass(Configuration::class, Configuration.serializer())
            subclass(Sandbox::class, Sandbox.serializer())
            subclass(Live::class, Live.serializer())
            subclass(Guide::class, Guide.serializer())
            subclass(EmbeddedDemo::class, EmbeddedDemo.serializer())
        }
    }
}
/** One shared screen tree and Navigation 3 graph for Android and iOS. */
@Composable
internal fun CatalogNavigation(nativeEngine: AuthEngine, embeddedDemoRunner: EmbeddedDemoRunner?) {
    val back = rememberNavBackStack(navConfiguration, Home)
    var issuer by rememberSaveable { mutableStateOf("") }
    var clientId by rememberSaveable { mutableStateOf("") }
    var scopes by rememberSaveable { mutableStateOf("openid profile email") }
    var liveClient by remember(nativeEngine) { mutableStateOf<AuthClient?>(null) }
    var startupBusy by remember(nativeEngine) { mutableStateOf(true) }
    var storageError by remember(nativeEngine) { mutableStateOf<AuthErrorCode?>(null) }
    LaunchedEffect(nativeEngine) {
        try {
            val saved = nativeEngine.savedConfiguration()
            if (saved != null) {
                issuer = saved.issuer; clientId = saved.clientId; scopes = saved.scopes.sorted().joinToString(" ")
                val client = AuthX.create(saved, nativeEngine)
                liveClient = client
                client.restoreSession()
            }
        } catch (e: kotlinx.coroutines.CancellationException) { throw e }
        catch (e: AuthException) { storageError = e.code }
        finally { startupBusy = false }
    }
    val sandboxStore = remember { FakeSessionStore() }
    var fake by remember { mutableStateOf(FakeAuthEngine(sandboxStore)) }
    val sandbox = remember(fake) { AuthClient(AuthConfig("https://example.invalid", "sandbox", Redirect), fake) }
    LaunchedEffect(sandbox) { runAction { sandbox.restoreSession() } }
    val scope = rememberCoroutineScope()
    val liveState = liveClient?.state?.collectAsState()?.value
    val liveBusy = startupBusy || liveState?.phase in setOf(AuthPhase.RESTORING, AuthPhase.SIGNING_IN, AuthPhase.REFRESHING, AuthPhase.SIGNING_OUT)
    // Keep a native client stable between destinations. Do not allow replacing an active session.
    val goBack: () -> Unit = { if (back.size > 1 && !liveBusy) back.removeAt(back.lastIndex) }
    CatalogTheme {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            NavDisplay(backStack = back, onBack = goBack, entryProvider = entryProvider {
                entry<Home> { Page("AuthX", null) {
                    Surface(shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.primaryContainer) {
                        Column(Modifier.fillMaxWidth().padding(22.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("KOTLIN MULTIPLATFORM  /  ALPHA", style = MaterialTheme.typography.labelMedium)
                            Text("One API.\nNative authentication.", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                            Text("Explore OAuth 2.0 and OpenID Connect on Android and iOS, using the official AppAuth libraries.", style = MaterialTheme.typography.bodyMedium)
                            HorizontalDivider(color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = .2f))
                            Text("Authorization code  ·  PKCE  ·  AppAuth", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                    Text("Explore the library", style = MaterialTheme.typography.titleLarge)
                    EntryCard("01", "Sandbox", "Try session, refresh and error states without a server.") { back.add(Sandbox) }
                    EntryCard("02", "Identity provider", "Configure an issuer, public client ID and scopes.") { back.add(Configuration) }
                    EntryCard("03", "Live sign-in & session lab", "Sign in, restore, refresh, test an API and end the session.") { back.add(Live) }
                    EntryCard("04", "Embedded sign-in", "Test the public Duende account with a native WebView and real PKCE token exchange.") { back.add(EmbeddedDemo) }
                    EntryCard("05", "Integration guide", "Understand redirect registration and the alpha scope.") { back.add(Guide) }
                    Text("0.1.0-alpha02 · Android + iOS", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } }
                entry<Configuration> { Page("Identity provider", goBack) {
                    Section("Quick start · Duende demo", "Use the published public-client configuration. No secret is needed. The provider must accept the app callback.") {
                        val locked = liveBusy || liveState?.hasSession == true || storageError != null
                        OutlinedButton(onClick = { issuer = DuendeDemo.ISSUER; clientId = DuendeDemo.CLIENT; scopes = "openid profile api" }, enabled = !locked, modifier = Modifier.fillMaxWidth()) { Text("Duende · basic sign-in") }
                        OutlinedButton(onClick = { issuer = DuendeDemo.ISSUER; clientId = DuendeDemo.SHORT_CLIENT; scopes = "openid profile api offline_access" }, enabled = !locked, modifier = Modifier.fillMaxWidth()) { Text("Duende · refresh test (75 sec)") }
                        Text("Demo users only. If the server rejects the callback, register a public client with your own provider instead.", style = MaterialTheme.typography.bodySmall)
                    }
                    Section("Public native client", "Register a native application with your identity provider before using live mode.") {
                        val configLocked = liveBusy || liveState?.hasSession == true || storageError != null
                        OutlinedTextField(issuer, { issuer = it }, label = { Text("Issuer URL") }, placeholder = { Text("https://identity.example.com/realms/demo") }, modifier = Modifier.fillMaxWidth(), singleLine = true, enabled = !configLocked)
                        OutlinedTextField(clientId, { clientId = it }, label = { Text("Client ID") }, modifier = Modifier.fillMaxWidth(), singleLine = true, enabled = !configLocked)
                        OutlinedTextField(scopes, { scopes = it }, label = { Text("Scopes (space separated)") }, modifier = Modifier.fillMaxWidth(), enabled = !configLocked)
                        Text("Registered callback", style = MaterialTheme.typography.labelLarge)
                        Text(Redirect, style = MaterialTheme.typography.bodyMedium)
                        Text("No client secret. HTTPS issuer. Register the exact callback above. Enable authorization code + PKCE.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        val candidate = remember(issuer, clientId, scopes) {
                            runCatching { AuthConfig(issuer.trim(), clientId.trim(), Redirect, scopes.trim().split(Regex("\\s+")).filter { it.isNotBlank() }.toSet()) }.getOrNull()
                        }
                        val invalidScopes = candidate?.let(DuendeDemo::invalidScopes).orEmpty()
                        if (invalidScopes.isNotEmpty()) Text("Unsupported Duende scopes: ${invalidScopes.joinToString()}", color = MaterialTheme.colorScheme.error)
                        if (candidate == null && scopes.any { it == ',' || it == ';' }) Text("Separate scopes with spaces, not commas or semicolons.", color = MaterialTheme.colorScheme.error)
                        Button(onClick = {
                            candidate?.let {
                                val client = AuthClient(it, nativeEngine)
                                liveClient = client; back.add(Live)
                                scope.launch { runAction { client.restoreSession() } }
                            }
                        }, modifier = Modifier.fillMaxWidth(), enabled = candidate != null && invalidScopes.isEmpty() && !configLocked) { Text("Use provider") }
                        if (configLocked) Text("Sign out of the current session before changing providers.")
                    }
                    Section("Provider compatibility", "Use your own Keycloak, Auth0, Okta, Microsoft Entra or other compatible OIDC configuration. Provider-specific redirect requirements still apply.") {}
                } }
                entry<Sandbox> { Page("Sandbox", goBack) {
                    Text("LOCAL SIMULATION · No real credentials or requests", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelMedium)
                    val sandboxState by sandbox.state.collectAsState()
                    val sandboxBusy = sandboxState.phase in setOf(AuthPhase.RESTORING, AuthPhase.SIGNING_IN, AuthPhase.REFRESHING, AuthPhase.SIGNING_OUT)
                    SessionPanel(sandbox, "Sandbox session", apiUrl = "https://example.invalid/test", simulated = true)
                    Section("Restart simulation", "Replace the fake engine while retaining its in-memory session store. This does not use device secure storage.") {
                        OutlinedButton(onClick = { fake = FakeAuthEngine(sandboxStore) }, enabled = !sandboxBusy, modifier = Modifier.fillMaxWidth()) { Text("Simulate engine restart") }
                    }
                    Section("Error laboratory", "Inject a failure into the next operation. The error is resolved into a friendly message.") {
                        listOf(AuthErrorCode.CANCELLED, AuthErrorCode.DISCOVERY_FAILED, AuthErrorCode.TOKEN_FAILED).forEach { code ->
                            OutlinedButton(onClick = {
                                scope.launch {
                                    if (sandbox.state.value.hasSession) runAction { sandbox.signOut() }
                                    fake.nextError = code
                                    runAction { sandbox.signIn() }
                                }
                            }, enabled = !sandboxBusy, modifier = Modifier.fillMaxWidth()) { Text(code.userMessage()) }
                        }
                    }
                } }
                entry<Live> { Page("Live sign-in", goBack, backEnabled = !liveBusy) {
                    Text("REAL PROVIDER · System browser", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                    val client = liveClient
                    if (startupBusy) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    storageError?.let { error ->
                        Section("Secure storage", error.userMessage()) {
                            OutlinedButton(onClick = { scope.launch {
                                try { nativeEngine.clearSession(); liveClient = null; storageError = null }
                                catch (e: kotlinx.coroutines.CancellationException) { throw e }
                                catch (_: AuthException) { storageError = AuthErrorCode.STORAGE_FAILED }
                            } }, modifier = Modifier.fillMaxWidth()) { Text("Delete saved credentials") }
                        }
                    }
                    if (client == null) {
                        Section("Configure your provider", "Choose a Duende test preset or register your own public OAuth client.") {
                            Button(onClick = { back.add(Configuration) }, modifier = Modifier.fillMaxWidth()) { Text("Set up identity provider") }
                        }
                    } else {
                        Section("Identity provider", client.config.issuer) { Text("Client: ${client.config.clientId}", style = MaterialTheme.typography.bodyMedium) }
                        SessionPanel(client, "Authentication session", apiUrl = DuendeDemo.API.takeIf {
                            client.config.issuer == DuendeDemo.ISSUER && client.config.clientId in setOf(DuendeDemo.CLIENT, DuendeDemo.SHORT_CLIENT) && "api" in client.config.scopes
                        })
                    }
                } }
                entry<EmbeddedDemo> { EmbeddedDemoScreen(embeddedDemoRunner, goBack) }
                entry<Guide> { Page("Integration guide", goBack) {
                    Section("1. Register a native client", "Register the catalog redirect URI in an identity provider, enable the authorization code flow with PKCE, and do not require a client secret.") { Text(Redirect) }
                    Section("2. Configure the catalog", "Enter the HTTPS issuer exactly as returned in its OIDC discovery document, the public client ID and your scopes.") {}
                    Section("3. Test secure sessions", "Sign in, close and reopen the app, and return to Live sign-in. AuthX restores the matching session. Try the short-lived demo client, wait 75 seconds and request a fresh token.") {}
                    Section("4. End the session", "Local logout clears device credentials. Provider logout requires an end-session endpoint and a registered post-logout callback. Revocation requires a supported public-client revocation endpoint.") {}
                    Section("Alpha boundaries", "Private-use callbacks only; interrupted browser transactions are not resumed. Provider-specific behavior, device storage, and native compilation still require verification before production.") {}
                } }
            })
        }
    }
}

