package io.github.ahmadrahahleh91.authx.catalog.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

internal object CatalogDesign {
    val pagePadding = 20.dp
    val sectionGap = 16.dp
    val cardPadding = 16.dp
    val cardRadius = 18.dp
    val readableWidth = 640.dp
}

private val Light = lightColorScheme(primary = Color(0xFF315C9E), primaryContainer = Color(0xFFDCE7FF), onPrimaryContainer = Color(0xFF122E5A), background = Color(0xFFF7F8FC), surface = Color(0xFFFDFBFF))
private val Dark = darkColorScheme(primary = Color(0xFFAFC6FF), primaryContainer = Color(0xFF214477), onPrimaryContainer = Color(0xFFDCE7FF), background = Color(0xFF111722), surface = Color(0xFF171E2C))

@Composable
internal fun CatalogTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) Dark else Light, content = content)
}
