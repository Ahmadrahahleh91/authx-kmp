package io.github.ahmadrahahleh91.authx.catalog

import androidx.compose.runtime.Composable
import io.github.ahmadrahahleh91.authx.AuthEngine
import io.github.ahmadrahahleh91.authx.catalog.pages.CatalogNavigation
import io.github.ahmadrahahleh91.authx.catalog.embedded.EmbeddedDemoRunner

@Composable
public fun AuthXCatalogApp(nativeEngine: AuthEngine, embeddedDemoRunner: EmbeddedDemoRunner? = null) =
    CatalogNavigation(nativeEngine, embeddedDemoRunner)
