package com.kedevjimmy.pesatrack.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Backspace
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kedevjimmy.pesatrack.R
import com.kedevjimmy.pesatrack.security.LockKeypadEntryPolicy
import com.kedevjimmy.pesatrack.ui.theme.PesaDesignTokens

internal const val MIN_PIN_LENGTH = 6

/** Choosing or repeating the PIN. [fingerprint] is null when this phone cannot offer it. */
@Composable
internal fun OnboardingPinPage(
    title: Int, subtitle: Int, pin: String, onPin: (String) -> Unit, error: Int?, action: Int, onBack: () -> Unit,
    fingerprint: Boolean? = null, onFingerprint: (Boolean) -> Unit = {}, onNext: () -> Unit
) = OnboardingWavePage(stringResource(title), stringResource(subtitle), step = 2, onBack = onBack, footer = {
    SetupError(error)
    OnboardingButton(stringResource(action), onClick = onNext)
}) {
    PinDots(pin.length)
    Column(verticalArrangement = Arrangement.spacedBy(PesaDesignTokens.compactGap)) {
        listOf("123", "456", "789").forEach { row ->
            KeyRow { row.forEach { digit -> DigitKey(digit) { onPin(LockKeypadEntryPolicy.appendDigit(pin, digit, null)) } } }
        }
        KeyRow {
            Spacer(Modifier.weight(1f))
            DigitKey('0') { onPin(LockKeypadEntryPolicy.appendDigit(pin, '0', null)) }
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                IconButton({ onPin(LockKeypadEntryPolicy.removeLast(pin)) }, Modifier.size(PesaDesignTokens.lockKeypadKeySize)) {
                    Icon(Icons.Rounded.Backspace, stringResource(R.string.profile_setup_pin_delete),
                        tint = MaterialTheme.colorScheme.onBackground)
                }
            }
        }
    }
    if (fingerprint != null) Row(Modifier.fillMaxWidth().heightIn(min = PesaDesignTokens.minimumTouchTarget)
        .toggleable(value = fingerprint, role = Role.Switch, onValueChange = onFingerprint),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(PesaDesignTokens.sectionGap)) {
        Icon(Icons.Rounded.Fingerprint, null, tint = MaterialTheme.colorScheme.primary)
        Text(stringResource(R.string.profile_setup_fingerprint), Modifier.weight(1f),
            color = MaterialTheme.colorScheme.onBackground, style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold)
        Switch(checked = fingerprint, onCheckedChange = null)
    }
}

@Composable
private fun PinDots(entered: Int) {
    val progress = lockPinProgressDescription(entered)
    Row(Modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = progress; liveRegion = LiveRegionMode.Polite },
        horizontalArrangement = Arrangement.spacedBy(PesaDesignTokens.sectionGap, Alignment.CenterHorizontally)) {
        repeat(maxOf(MIN_PIN_LENGTH, entered)) { index ->
            Box(Modifier.size(16.dp).then(
                if (index < entered) Modifier.background(MaterialTheme.colorScheme.primary, CircleShape)
                else Modifier.border(2.dp, MaterialTheme.colorScheme.onSurfaceVariant, CircleShape)))
        }
    }
}

@Composable
private fun KeyRow(keys: @Composable RowScope.() -> Unit) = Row(Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.spacedBy(PesaDesignTokens.sectionGap),
    verticalAlignment = Alignment.CenterVertically, content = keys)

@Composable
private fun RowScope.DigitKey(digit: Char, onClick: () -> Unit) = Surface(onClick,
    Modifier.weight(1f).heightIn(min = PesaDesignTokens.lockKeypadKeySize), shape = MaterialTheme.shapes.small,
    color = MaterialTheme.colorScheme.surfaceVariant, contentColor = MaterialTheme.colorScheme.onBackground) {
    Box(contentAlignment = Alignment.Center) {
        Text(digit.toString(), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
    }
}
