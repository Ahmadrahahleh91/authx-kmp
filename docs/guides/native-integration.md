# Native AppAuth integration

## Android

- Artifact: `net.openid:appauth:0.11.1` (pinned initial integration target; review current upstream security status before release).
- In the consumer app, set `manifestPlaceholders["appAuthRedirectScheme"]` to the registered reverse-DNS scheme and add INTERNET permission. The official AppAuth AAR supplies its redirect receiver. The sample disables cleartext traffic and backups.
- Construct `AndroidAppAuthEngine(this)` in a ComponentActivity during `onCreate`, before lifecycle STARTED. It registers an Activity Result launcher; the engine owns and disposes AuthorizationService on destruction. Register each engine only once and keep one AuthClient per engine.
- Completed sessions are persisted by default. Call `restoreSession()` using the same configuration after recreation. In-flight browser transactions are not recovered; stale results are ignored. Use one active engine per app and do not start competing engines during an in-flight refresh.

## iOS

- The sample Xcode project pins the full AppAuth product at `3.0.0` through Swift Package Manager. AppAuth's own platform UI and state implementation are used; no embedded WebView.
- `auth-appauth/ios-host/AppAuthBridge.swift` is the reusable host adapter. The sample references this file directly from its Xcode project. For another consumer, add the Swift file to your target, replace `import AuthXCatalogShared` with the name of your exported Kotlin framework, and add the AppAuth product via SwiftPM.
- In the shared framework Gradle build, declare `api(project(":authx-core"))`, `api(project(":authx-appauth"))`, and export both modules. Expose a Kotlin factory or screen entrypoint taking `NativeAppAuthBridge`. Construct `IosAppAuthEngine(bridge)` and inject it into AuthClient.
- Supply the visible UIViewController to `bridge.presenter` and forward `onOpenURL`/application openURL to `bridge.handleRedirect`. Retain the bridge in the app. The adapter is designed for one host and one client. Do not attach the same bridge to multiple sessions.
- Configure CFBundleURLTypes to register your own reverse-DNS scheme. Sample Info.plist also includes Compose's high refresh rate setting and launch screen dictionary.
- This uses a Swift host bridge deliberately rather than experimental direct SwiftPM import into Kotlin. Native framework linkage and Swift/Kotlin generated signatures still require an actual Xcode build. A self-contained iOS binary distribution has not been tested.

## Provider configuration

The alpha uses OIDC discovery (not arbitrary OAuth-only discovery endpoints). The discovered issuer must equal the configured issuer; authorization and token endpoints must use HTTPS. The AppAuth request defaults generate state and PKCE parameters. Authorization uses a public client, no secret. OAuth scopes and provider-specific registration vary. A refresh token is not guaranteed, even with offline_access. Provider-specific integrations for Google, Entra, Auth0, etc. are not certified; some require redirect URIs/app-link configurations outside this alpha. Use a development Keycloak or another registered test OIDC client first.

Local sign-out clears device credentials, not IdP browser cookies. `signOutRemotely()` requires an advertised HTTPS end-session endpoint, an ID token, and the registered post-logout redirect. `revokeSession()` requires a public-client RFC 7009 revocation endpoint. See [Session lifecycle](session-lifecycle.md). No identity claim API is provided. Never expose raw tokens, provider responses, or redirect URLs in logs. Treat access tokens as bearer credentials and send only to the intended API over HTTPS. Do not use the presence of a token as a verified identity or authorization decision. Review upstream validation and implement your application's server-side token verification and authorization policy before production.

Official references: https://github.com/openid/AppAuth-Android and https://github.com/openid/AppAuth-iOS; RFC 8252, RFC 7636, RFC 9700.
