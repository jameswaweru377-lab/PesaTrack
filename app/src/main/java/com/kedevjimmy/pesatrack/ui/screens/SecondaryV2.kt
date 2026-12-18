package com.kedevjimmy.pesatrack.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kedevjimmy.pesatrack.ui.theme.PesaDesignTokens
import com.kedevjimmy.pesatrack.ui.theme.PremiumVisualTokens

/** The adjacent text supplies the accessible label. Tints are visual only. */
@Composable
internal fun SecondaryTile(icon: ImageVector, tint: Color = MaterialTheme.colorScheme.primary) {
    Surface(
        modifier = Modifier.size(PesaDesignTokens.regularWordmarkLogoSize),
        color = CategoryIconVisual(icon, tint).container,
        shape = RoundedCornerShape(PesaDesignTokens.iconRadius)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = PremiumVisualTokens.darkCanvas, modifier = Modifier.size(24.dp))
        }
    }
}

@Composable
internal fun SecondaryHeading(title: String, icon: ImageVector, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth().semantics(mergeDescendants = true) { heading() },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(PesaDesignTokens.sectionGap)) {
        SecondaryTile(icon)
        Text(title, modifier = Modifier.weight(1f), style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.ExtraBold)
    }
}

@Composable
internal fun SecondaryEditorTheme(content: @Composable () -> Unit) {
    val shape = RoundedCornerShape(PesaDesignTokens.controlRadius)
    MaterialTheme(shapes = MaterialTheme.shapes.copy(extraSmall = shape, small = shape),
        content = content)
}
