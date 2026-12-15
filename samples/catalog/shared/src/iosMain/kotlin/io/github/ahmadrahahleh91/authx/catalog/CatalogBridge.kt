package io.github.ahmadrahahleh91.authx.catalog

import androidx.compose.ui.window.ComposeUIViewController
import io.github.ahmadrahahleh91.authx.appauth.IosAppAuthEngine
import io.github.ahmadrahahleh91.authx.appauth.NativeAppAuthBridge
import platform.UIKit.UIViewController
import io.github.ahmadrahahleh91.authx.catalog.embedded.EmbeddedDemoRunner

public fun createAuthXCatalogViewController(bridge: NativeAppAuthBridge, embeddedDemoRunner: EmbeddedDemoRunner): UIViewController {
    val engine = IosAppAuthEngine(bridge)
    return ComposeUIViewController { AuthXCatalogApp(engine, embeddedDemoRunner) }
}
