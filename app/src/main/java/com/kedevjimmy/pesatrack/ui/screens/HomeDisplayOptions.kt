package com.kedevjimmy.pesatrack.ui.screens

import com.kedevjimmy.pesatrack.ui.theme.pesaSwitchColors
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.kedevjimmy.pesatrack.ui.theme.PesaDesignTokens

internal enum class HomeSection(val label: String) {
    ACCOUNTS("Account preview"), RECENT("Recent activity"), UPCOMING("Coming up"),
    MONTH("Monthly snapshot"), INSIGHTS("Financial insights"), WELLNESS("Money wellness")
}

@Composable
internal fun hiddenHomeSections(): Set<String> {
    val context = LocalContext.current
    val prefs = remember(context) { context.getSharedPreferences("pesatrack_appearance", Context.MODE_PRIVATE) }
    var hidden by remember(prefs) { mutableStateOf(prefs.getStringSet("hidden_sections", null).orEmpty().toSet()) }
    DisposableEffect(prefs) {
        val listener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { store, key ->
            if (key == "hidden_sections" || key == null) {
                hidden = store.getStringSet("hidden_sections", null).orEmpty().toSet()
            }
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    return hidden
}

@Composable
internal fun HomeSectionPicker() {
    val prefs = LocalContext.current.getSharedPreferences("pesatrack_appearance", Context.MODE_PRIVATE)
    val hidden = hiddenHomeSections()
    Column {
        HomeSection.entries.forEach { section ->
            AppearanceSwitch(section.label, section.name !in hidden) { visible ->
                val current = prefs.getStringSet("hidden_sections", null).orEmpty()
                val updated = if (visible) current - section.name else current + section.name
                prefs.edit().putStringSet("hidden_sections", updated).apply()
            }
        }
    }
}

@Composable
internal fun AppearanceSwitch(label: String, active: Boolean, change: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = PesaDesignTokens.minimumTouchTarget)
        .toggleable(value = active, role = Role.Switch, onValueChange = change).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), color = MaterialTheme.colorScheme.onBackground)
        Switch(colors = pesaSwitchColors(), checked = active, onCheckedChange = null)
    }
}

@Composable
internal fun OverviewPlaceholder(label: String) {
    val shape = RoundedCornerShape(PesaDesignTokens.cardRadius)
    val tint = MaterialTheme.colorScheme.onSurface.copy(alpha = .07f)
    Column(Modifier.fillMaxWidth().padding(16.dp).semantics { contentDescription = label },
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.fillMaxWidth().height(128.dp).background(tint, shape))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            repeat(4) { Box(Modifier.size(48.dp).background(tint, androidx.compose.foundation.shape.CircleShape)) }
        }
        repeat(3) { Box(Modifier.fillMaxWidth().height(48.dp).background(tint, shape)) }
    }
}
