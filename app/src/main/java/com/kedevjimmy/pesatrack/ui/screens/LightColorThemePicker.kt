package com.kedevjimmy.pesatrack.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.kedevjimmy.pesatrack.ui.theme.AppColorTheme
import com.kedevjimmy.pesatrack.ui.theme.AppColorThemes

/** Shared by both Appearance routes. Selection is immediate and persists locally. */
@Composable
internal fun LightColorThemePicker() {
    val context = LocalContext.current
    val selected = AppColorThemes.selected
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(androidx.compose.ui.res.stringResource(com.kedevjimmy.pesatrack.R.string.appearance_pick), style = MaterialTheme.typography.titleMedium)
        Text(androidx.compose.ui.res.stringResource(com.kedevjimmy.pesatrack.R.string.appearance_palette_hint),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        Surface(shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.surface) {
            Column(Modifier.fillMaxWidth().selectableGroup().padding(horizontal = 8.dp)) {
                AppColorTheme.entries.forEachIndexed { index, theme ->
                    if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    LightColorThemeRow(theme, selected == theme) {
                        AppColorThemes.choose(context, theme)
                    }
                }
            }
        }
        Text(androidx.compose.ui.res.stringResource(com.kedevjimmy.pesatrack.R.string.appearance_reset),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun LightColorThemeRow(theme: AppColorTheme, selected: Boolean, onSelect: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 80.dp)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onSelect)
            .padding(horizontal = 8.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Surface(shape = MaterialTheme.shapes.medium, color = theme.palette.soft) {
            Row(Modifier.padding(8.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                listOf(theme.palette.primary, theme.palette.highlight, theme.palette.glow).forEach {
                    Box(Modifier.size(16.dp).background(it, CircleShape))
                }
            }
        }
        Column(Modifier.weight(1f)) {
            Text(theme.label, style = MaterialTheme.typography.titleSmall)
            Text(theme.description, style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        RadioButton(selected = selected, onClick = null)
    }
}
