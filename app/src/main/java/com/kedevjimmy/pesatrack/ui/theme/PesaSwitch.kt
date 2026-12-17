package com.kedevjimmy.pesatrack.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SwitchColors
import androidx.compose.material3.SwitchDefaults
import androidx.compose.runtime.Composable

/** One switch look everywhere: a visible thumb and a clear track in both off and on states. */
@Composable
fun pesaSwitchColors(): SwitchColors {
    val c = MaterialTheme.colorScheme
    return SwitchDefaults.colors(
        checkedThumbColor = c.onPrimary,
        checkedTrackColor = c.primary,
        checkedBorderColor = c.primary,
        uncheckedThumbColor = c.onSurfaceVariant,
        uncheckedTrackColor = c.surfaceVariant,
        uncheckedBorderColor = c.outline,
        disabledCheckedTrackColor = c.primary.copy(alpha = .38f),
        disabledUncheckedTrackColor = c.surfaceVariant.copy(alpha = .6f),
        disabledUncheckedBorderColor = c.outline.copy(alpha = .5f)
    )
}
