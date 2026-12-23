package com.kedevjimmy.pesatrack.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kedevjimmy.pesatrack.ui.theme.PesaDesignTokens

@Composable
internal fun SelectedBudgetFilters(selected: String, onSelect: (String) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf("All", "On track", "Over").forEach { filter ->
            val active = filter == selected
            Surface(modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                .clickable { onSelect(filter) },
                shape = RoundedCornerShape(PesaDesignTokens.controlRadius),
                color = if (active) homeColors().coffee else homeColors().cream) {
                Box(Modifier.padding(8.dp), contentAlignment = Alignment.Center) {
                    Text(filter, color = if (active) MaterialTheme.colorScheme.onPrimary else homeColors().ink,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium)
                }
            }
        }
    }
}
