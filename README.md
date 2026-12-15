<div align="center">

<img src=".github/readme-mark.svg" alt="AuthX project mark" width="88" height="88" />

# AuthX KMP

**OAuth 2.0 and OpenID Connect sessions for Kotlin Multiplatform.**

<p>
  <a href="https://gitlab.com/api/v4/projects/89599810/packages/maven/io/github/ahmadrahahleh91/authx-core/0.1.0-alpha02/authx-core-0.1.0-alpha02.pom"><img alt="GitLab Maven: 0.1.0-alpha02" src="https://img.shields.io/badge/GitLab-0.1.0--alpha02-6244B5?style=for-the-badge&amp;labelColor=27303F&amp;logo=gitlab&amp;logoColor=white"></a>
  <img alt="Kotlin: 2.4.10" src="https://img.shields.io/badge/Kotlin-2.4.10-6244B5?style=for-the-badge&amp;labelColor=27303F&amp;logo=kotlin&amp;logoColor=white">
  <img alt="Compose Multiplatform: 1.10.3" src="https://img.shields.io/badge/Compose-1.10.3-6244B5?style=for-the-badge&amp;labelColor=27303F&amp;logo=jetpackcompose&amp;logoColor=white">
  <img alt="Targets: Android / iOS / JVM" src="https://img.shields.io/badge/Targets-Android%20%2F%20iOS%20%2F%20JVM-475569?style=for-the-badge&amp;labelColor=27303F">
</p>

<p>
  <img alt="Engine: AppAuth" src="https://img.shields.io/badge/Engine-AppAuth-475569?style=flat-square&amp;labelColor=27303F">
  <img alt="Flow: Code + PKCE" src="https://img.shields.io/badge/Flow-Code%20%2B%20PKCE-475569?style=flat-square&amp;labelColor=27303F">
  <img alt="State: Compose" src="https://img.shields.io/badge/State-Compose-475569?style=flat-square&amp;labelColor=27303F">
  <a href="LICENSE"><img alt="License: Apache 2.0" src="https://img.shields.io/badge/License-Apache%202.0-475569?style=flat-square&amp;labelColor=27303F"></a>
</p>

[✨ Features](#features) · [📦 Install](#installation) · [🚀 Quick start](#quick-start) · [🧱 Architecture](#architecture)

[🔐 Session lifecycle](#session-lifecycle) · [🧩 Modules](#modules) · [🧪 Testing](#testing) · [▶️ Sample app](#catalog) · [📚 Project links](#license-and-releases)

</div>

---

<a name="about-authx"></a>

## 🔐 About AuthX

Share sign-in state and session operations in Kotlin. Use the native AppAuth browser flow on Android and iOS, then add Compose bindings or Material 3 controls where your app needs them.

> **0.1.0-alpha02** is an alpha release. Native login uses AppAuth. The JVM target is useful for shared logic and tests with an injected engine.

<a name="features"></a>

## ✨ Features

| Capability | What you can build |
| --- | --- |
| 🔑 **Native sign-in** | Open the system browser for OIDC discovery and Authorization Code with PKCE on Android and iOS. |
| 🔄 **Session lifecycle** | Restore a completed native session, refresh tokens on demand, and clear credentials locally. |
| 🚪 **Provider logout and revocation** | Offer end-session and token-revocation actions when supported by the provider. |
| 🎛️ **Compose UI** | Observe sign-in state, present a sign-in button, and show recoverable errors. |
| 🧪 **Tests and previews** | Simulate authentication, cancellation, expired sessions and restart behavior with a fake engine. |

<a name="installation"></a>

## 📦 Installation

Add the GitLab Maven repository to `settings.gradle.kts`. The published packages support anonymous downloads.

```kotlin
dependencyResolutionManagement {
    repositories {
        google()
        mavenCentral()
        maven {
            url = uri("https://gitlab.com/api/v4/projects/89599810/packages/maven")
            content { includeGroup("io.github.ahmadrahahleh91") }
        }
    }
}
```

Add the core to `commonMain` and the Android engine to `androidMain` in your shared module's `build.gradle.kts`.

```kotlin
kotlin {
    sourceSets {
        commonMain.dependencies {
            implementation("io.github.ahmadrahahleh91:authx-core:0.1.0-alpha02")
        }
        androidMain.dependencies {
            implementation("io.github.ahmadrahahleh91:authx-appauth:0.1.0-alpha02")
        }
    }
}
```

For an iOS host, expose `authx-core` and `authx-appauth` as dependencies with `api(...)` in the framework source sets and export them from the framework. Add the [Swift bridge](auth-appauth/ios-host/AppAuthBridge.swift) and the AppAuth product via Swift Package Manager. Follow the [native integration guide](docs/guides/native-integration.md) for the export, redirect and presenter setup.

<a name="quick-start"></a>

## 🚀 Quick start

Register a public native OIDC client with Authorization Code and PKCE. Register the callback URI with the identity provider and use that same URI in your app.

| Host | Configuration |
| --- | --- |
| Android | Add Internet permission, set the `appAuthRedirectScheme` manifest placeholder to your callback scheme, and construct `AndroidAppAuthEngine(activity)` in `ComponentActivity.onCreate` before the activity reaches `STARTED`. |
| iOS | Register the URL scheme in Info.plist, retain the Swift bridge, give it the visible view controller, and forward open-URL callbacks. Construct `IosAppAuthEngine(bridge)` with that bridge. |
| JVM | Inject an `AuthEngine`. Use `FakeAuthEngine` for shared logic tests. |

Pass the host's engine to the same Kotlin factory.

```kotlin
import io.github.ahmadrahahleh91.authx.AuthClient
import io.github.ahmadrahahleh91.authx.AuthConfig
import io.github.ahmadrahahleh91.authx.AuthEngine

fun createAuthClient(engine: AuthEngine): AuthClient = AuthClient(
    config = AuthConfig(
        issuer = "https://id.example.com/realms/mobile",
        clientId = "mobile",
        redirectUri = "com.example.mobile:/oauth2redirect",
        scopes = setOf("openid", "profile"),
    ),
    engine = engine,
)
```

From a coroutine, call `restoreSession()` at startup and `signIn()` when the user chooses to sign in. Handle `AuthException` and call `getFreshAccessToken()` just before accessing your API. Use one engine per client. `signOut()` clears local session state. Provider logout and token revocation depend on the IdP. See the [session lifecycle guide](docs/guides/session-lifecycle.md).

<a name="bind-a-sign-in-action-to-compose"></a>

### 🎛️ Bind a sign-in action to Compose

Add `authx-material3` to `commonMain` for the button and error message. The example also uses Compose Foundation for its layout, so declare that dependency if the app does not already have it.

```kotlin
implementation("io.github.ahmadrahahleh91:authx-material3:0.1.0-alpha02")
implementation("org.jetbrains.compose.foundation:foundation:1.10.3")
```

Pass the platform-configured client into the screen. The client reports safe status information through `collectAuthState()`.

```kotlin
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import io.github.ahmadrahahleh91.authx.AuthClient
import io.github.ahmadrahahleh91.authx.AuthException
import io.github.ahmadrahahleh91.authx.compose.collectAuthState
import io.github.ahmadrahahleh91.authx.material3.AuthErrorText
import io.github.ahmadrahahleh91.authx.material3.AuthSignInButton
import kotlinx.coroutines.launch

@Composable
fun SignInPanel(client: AuthClient) {
    val state by client.collectAuthState()
    val scope = rememberCoroutineScope()

    Column {
        AuthSignInButton(state, onClick = {
            scope.launch {
                try {
                    client.signIn()
                } catch (_: AuthException) {
                    // The client already exposes the failure through its UI state.
                }
            }
        })
        AuthErrorText(state)
    }
}
```

For a protected request, get a fresh token just before calling the API and handle a failed refresh as a session state change. Keep token values out of logs and UI.

<a name="session-lifecycle"></a>

## 🔐 Session lifecycle

| When | Client call | What the app should handle |
| --- | --- | --- |
| App launch | `restoreSession()` | Use the same issuer, client ID, redirect URI and scopes. Proceed to sign-in if no session is restored. |
| User chooses sign in | `signIn()` | Observe `state` and handle `AuthException` for cancellation or failure. |
| Call a protected endpoint | `getFreshAccessToken()` | Give the token only to its intended HTTPS API. Handle refresh failure before attempting the request. |
| User signs out on this device | `signOut()` | Return to signed-out UI once local credentials are cleared. Browser SSO may still be active. |
| User ends or revokes a provider session | `signOutRemotely()` or `revokeSession()` | Check `sessionInfo.canEndSession` or `sessionInfo.canRevoke` and handle provider errors. |

Native sessions are persisted with Android Keystore-backed encryption or iOS Keychain storage. This alpha supports one active identity per app. Use the [session lifecycle guide](docs/guides/session-lifecycle.md) for storage options, refresh and provider-specific behavior.

<a name="architecture"></a>

## 🧱 Architecture

Pass a native engine to the shared client in your app and a fake engine in shared tests. The Compose layers observe the same client state.

```mermaid
flowchart TD
    m3["authx-material3<br/>Sign-in UI"] --> compose["authx-compose<br/>State bindings"]
    compose --> core["authx-core<br/>Client and session contracts"]
    native["authx-appauth<br/>Android and iOS engines"] --> core
    testing["authx-testing<br/>Fake engine"] --> core
    classDef focal fill:#6244B5,color:#FFFFFF,stroke:#6244B5
    class core focal
```

<details>
<summary>🧭 How do I test sign-in without an identity provider?</summary>

Start the catalog in **Sandbox** or inject `FakeAuthEngine` into your own test. Use a registered test OIDC client separately to verify browser callbacks on Android and iOS.

</details>

**Explore further**

[Native setup](docs/guides/native-integration.md) · [Session lifecycle](docs/guides/session-lifecycle.md) · [Catalog sandbox](#catalog)

<a name="modules"></a>

## 🧩 Modules

| Artifact | Use it for | Targets |
| --- | --- | --- |
| [`authx-core`](https://gitlab.com/api/v4/projects/89599810/packages/maven/io/github/ahmadrahahleh91/authx-core/0.1.0-alpha02/authx-core-0.1.0-alpha02.pom) | Client, engine contracts and session state | Android, iOS, JVM |
| [`authx-appauth`](https://gitlab.com/api/v4/projects/89599810/packages/maven/io/github/ahmadrahahleh91/authx-appauth/0.1.0-alpha02/authx-appauth-0.1.0-alpha02.pom) | Native engines and the iOS bridge contract | Android, iOS |
| [`authx-compose`](https://gitlab.com/api/v4/projects/89599810/packages/maven/io/github/ahmadrahahleh91/authx-compose/0.1.0-alpha02/authx-compose-0.1.0-alpha02.pom) | Collect session state with Compose | Android, iOS, JVM |
| [`authx-material3`](https://gitlab.com/api/v4/projects/89599810/packages/maven/io/github/ahmadrahahleh91/authx-material3/0.1.0-alpha02/authx-material3-0.1.0-alpha02.pom) | Sign-in, errors and session controls | Android, iOS, JVM |
| [`authx-testing`](https://gitlab.com/api/v4/projects/89599810/packages/maven/io/github/ahmadrahahleh91/authx-testing/0.1.0-alpha02/authx-testing-0.1.0-alpha02.pom) | Deterministic fake engine and session fixtures | Android, iOS, JVM |
| [`authx-compose-testing`](https://gitlab.com/api/v4/projects/89599810/packages/maven/io/github/ahmadrahahleh91/authx-compose-testing/0.1.0-alpha02/authx-compose-testing-0.1.0-alpha02.pom) | Compose test and preview fixtures | Android, iOS, JVM |

<a name="testing"></a>

## 🧪 Testing

Add `authx-testing` to `commonTest` alongside Kotlin test and kotlinx-coroutines-test. Inject a `FakeAuthEngine` so the test can drive the same `AuthClient` used by the app.

```kotlin
import io.github.ahmadrahahleh91.authx.AuthClient
import io.github.ahmadrahahleh91.authx.AuthConfig
import io.github.ahmadrahahleh91.authx.testing.FakeAuthEngine
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SignInTest {
    @Test
    fun signsInAndClearsTheSession() = runTest {
        val config = AuthConfig(
            issuer = "https://example.invalid",
            clientId = "test-client",
            redirectUri = "com.example.test:/oauth2redirect",
        )
        val client = AuthClient(config, FakeAuthEngine())

        client.signIn()
        assertTrue(client.state.value.hasSession)

        client.signOut()
        assertFalse(client.state.value.hasSession)
    }
}
```

Use [the session tests](auth-testing/src/commonTest/kotlin/io/github/ahmadrahahleh91/authx/testing/AuthClientTest.kt) for restore, cancellation and token refresh examples. Use the native catalog to exercise redirect handling with a test OIDC provider.

<a name="catalog"></a>

## ▶️ Catalog

Use JDK 21 and Android SDK 36. For iOS, use macOS with Xcode and an Apple Silicon simulator or a signed device. The iOS catalog targets iOS 16+.

```bash
./gradlew :authx-testing:jvmTest :samples:catalog:assembleDebug
```

Open [AuthXCatalog.xcodeproj](samples/catalog/iosApp/AuthXCatalog.xcodeproj) for iOS. Start in **Sandbox** for deterministic sign-in without a provider. To try live sign-in, use a registered public client with the catalog redirect URI `io.github.ahmadrahahleh91.authx.catalog:/oauth2redirect`. Use the [device testing guide](docs/device-testing.md) to check live redirects and session behavior.

<a name="license-and-releases"></a>

## 📚 License and releases

[Native setup](docs/guides/native-integration.md) · [Session lifecycle](docs/guides/session-lifecycle.md) · [Device testing](docs/device-testing.md)

[Apache-2.0](LICENSE) · [Publishing guide](PUBLISHING.md) · [Changelog](CHANGELOG.md)

AuthX uses [AppAuth for Android](https://github.com/openid/AppAuth-Android) and [AppAuth for iOS](https://github.com/openid/AppAuth-iOS). This alpha supports one active identity per app and custom URI schemes. Review [the integration limits](docs/guides/native-integration.md) before using real accounts.
