package io.github.ahmadrahahleh91.authx.catalog.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.ahmadrahahleh91.authx.*
import io.github.ahmadrahahleh91.authx.material3.*
import kotlinx.coroutines.launch
import kotlinx.serialization.modules.polymorphic
import kotlinx.serialization.modules.subclass

import io.github.ahmadrahahleh91.authx.catalog.theme.CatalogDesign

@Composable internal fun Page(title: String, back: (() -> Unit)?, backEnabled: Boolean = true, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxSize().safeDrawingPadding().imePadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            if (back != null) TextButton(onClick = back, enabled = backEnabled) { Text("‹ Back") }
            Text(title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(CatalogDesign.pagePadding), horizontalAlignment = Alignment.CenterHorizontally) {
            Column(Modifier.widthIn(max = CatalogDesign.readableWidth).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(CatalogDesign.sectionGap), content = content)
        }
    }
}

@Composable internal fun EntryCard(number: String, title: String, description: String, onClick: () -> Unit) {
    OutlinedCard(onClick = onClick, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(CatalogDesign.cardRadius)) {
        Row(Modifier.padding(CatalogDesign.cardPadding), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.secondaryContainer) { Text(number, Modifier.padding(12.dp), fontWeight = FontWeight.Bold) }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text("›", style = MaterialTheme.typography.headlineSmall)
        }
    }
}
@Composable internal fun Section(title: String, description: String, content: @Composable ColumnScope.() -> Unit) {
    OutlinedCard(Modifier.fillMaxWidth(), shape = RoundedCornerShape(CatalogDesign.cardRadius)) {
        Column(Modifier.padding(CatalogDesign.cardPadding), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text(description, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            content()
        }
    }
}
