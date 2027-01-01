package com.kedevjimmy.pesatrack.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kedevjimmy.pesatrack.R
import com.kedevjimmy.pesatrack.ui.theme.PesaDesignTokens

/**
 * A small icon on a navy header that holds what would otherwise be a paragraph there. A [warning] is a yellow
 * triangle: something makes the figure beside it less certain. Otherwise it is an information circle.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun NoteButton(title: String, lines: List<String>, warning: Boolean, modifier: Modifier = Modifier,
    tint: Color = PesaDesignTokens.waveOnHeaderMuted, label: String? = null) {
    var open by remember { mutableStateOf(false) }
    val icon = if (warning) Icons.Rounded.Warning else Icons.Outlined.Info
    if (label != null) Box(modifier.heightIn(min = PesaDesignTokens.minimumTouchTarget)
        .clickable(onClickLabel = title, role = Role.Button) { open = true }, contentAlignment = Alignment.Center) {
        Row(Modifier.background(PesaDesignTokens.waveTrack, CircleShape).padding(horizontal = 12.dp, vertical = 6.dp),
            Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
            Icon(icon, null, Modifier.size(16.dp), tint = PesaDesignTokens.waveSun)
            Text(label, color = PesaDesignTokens.waveSun, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
        }
    } else IconButton({ open = true }, modifier.size(PesaDesignTokens.minimumTouchTarget)) {
        Icon(icon, title, Modifier.size(20.dp), tint = if (warning) PesaDesignTokens.waveSun else tint)
    }
    if (open) ModalBottomSheet(onDismissRequest = { open = false }) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).navigationBarsPadding()
            .padding(horizontal = 24.dp).padding(bottom = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(icon, null, Modifier.size(40.dp), tint = if (warning) PesaDesignTokens.waveSun else MaterialTheme.colorScheme.primary)
            Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.ExtraBold)
            lines.forEach { Text(it, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            Button({ open = false }, Modifier.fillMaxWidth().heightIn(min = PesaDesignTokens.minimumTouchTarget)) {
                Text(stringResource(R.string.plan_got_it))
            }
        }
    }
}
