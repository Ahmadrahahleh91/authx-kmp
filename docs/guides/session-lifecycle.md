# Session lifecycle

## Duende quick start

Official demo: https://demo.duendesoftware.com/. Published public clients use authorization code + PKCE, no secret; allowed scopes are `openid profile email api offline_access`. The `interactive.public.short` client has a 75-second access-token lifetime. The demo API is `https://demo.duendesoftware.com/api/test`.

In Catalog > Identity provider, choose **Duende · basic sign-in** (`interactive.public`, `openid profile api`) or **Duende · refresh test (75 sec)** (`interactive.public.short`, `openid profile api offline_access`). Choose Use provider, then Continue with sign in. Use only a public test identity. The presets check known allowed scope names before browser launch; they cannot verify server-side registration or guarantee that the sample private-use callback is accepted. If invalid_scope persists, try `openid profile` alone, check the exact issuer/client, and then register your own test public client (e.g. Keycloak or Auth0). Never use a client secret in a native app. Do not assume the demo will issue refresh tokens solely because offline_access is requested.

## API

```kotlin
val client = AuthX.create(config, engine)
val restored = client.restoreSession() // local restored state, not a proof of active server authorization
if (!restored) client.signIn()
val accessToken = client.getFreshAccessToken() // AppAuth renews as needed
// Never log or display the bearer token.
client.forceRefresh() // if state.value.sessionInfo.hasRefreshToken
val status = client.protectedGet("https://your-trusted-api.example/test")
```

Separate operations:

- `signOut()` clears device credentials, including secure persistence. Browser SSO and issued tokens may still be active.
- `signOutRemotely()` sends an AppAuth end-session request with ID token hint and state; local credentials are cleared after a successful callback. A cancelled/failed provider logout keeps the local session; provider state may have changed. Register the same private-use callback as both login and post-logout redirect for this alpha.
- `revokeSession()` posts available refresh/access tokens to the discovered HTTPS revocation endpoint using public client_id and token_type_hint, then clears device credentials even if a supported endpoint returns an error. An HTTP 200 does not prove every token has become unusable (RFC 7009, particularly self-contained JWTs); browser cookies are not affected. Check `canRevoke`/`canEndSession` first. These capabilities indicate metadata, not proof of server support.
- `protectedGet()` is a deliberately small API testing helper. Use only a developer-selected, trusted HTTPS resource with the appropriate audience/scopes. Do not pass arbitrary user-supplied URLs. The demo passes a fixed URL only. Redirects are disabled, no response bodies are returned, and HTTP status alone is exposed. No automatic retry of protected requests on 401 is implemented.

## Storage and lifecycle

- Android: non-exportable AES-256 key in Android Keystore, authenticated encryption (AES-GCM with random IV), versioned `AtomicFile` in `noBackupFilesDir`; no plaintext session file. Key and file deleted on local logout. No claim of hardware-backed key support on all devices.
- iOS: `OIDAuthState` archived with secure coding and stored in Keychain as a single non-synchronizing, `AfterFirstUnlockThisDeviceOnly` item. No tokens in UserDefaults. The Keychain item may survive app uninstall/reinstall depending on OS behavior; explicitly sign out/clear it when needed.
- Store the entire native AppAuth state, including rotated refresh tokens, in one encrypted record, scoped to the exact issuer, public client ID, redirect URI and requested scopes. The Catalog loads the last saved configuration on startup, then restores that session. Different configuration is rejected while a saved session exists. One engine/client/identity per app; do not use competing engines or processes. Restoration returns a local session; API access still requires a fresh valid token. Access token renewal occurs on demand, not via an always-running background task. A process death during an in-flight authorization/refresh is not recoverable in every case; reauthenticate if necessary.
- In-memory mode: opt out with `AndroidAppAuthEngine(activity, persistSession = false)` or `AppAuthBridge(persistSession: false)`. This ignores, rather than deletes, a prior saved persistent session. Use persistent mode to explicitly clear old credentials.
- A storage error is surfaced instead of silently falling back to plaintext. Catalog offers explicit deletion. An OS storage error can prevent deletion; don't treat a failed clear as successful logout.

## Integration limits

This is integration-alpha code, not a security-certified product. AppAuth handles OAuth protocol mechanics. No independent ID-token signature/audience/nonce policy beyond upstream SDK behavior, no verified app links, no multi-process/multi-account storage, no browser transaction resurrection. Review native dependency logging and device storage before production. Never send production credentials to the public demo. No external calls from Sandbox.

References: https://demo.duendesoftware.com/ ; https://github.com/openid/AppAuth-Android ; https://github.com/openid/AppAuth-iOS ; https://datatracker.ietf.org/doc/html/rfc7009 ; https://openid.net/specs/openid-connect-rpinitiated-1_0.html
