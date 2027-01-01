package com.kedevjimmy.pesatrack.ui.screens

import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.Animatable
import com.kedevjimmy.pesatrack.ui.theme.lockHeaderHeight
import com.kedevjimmy.pesatrack.ui.theme.lockWaves
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.draw.drawBehind
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Backspace
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import com.kedevjimmy.pesatrack.ui.theme.PesaDesignTokens
import com.kedevjimmy.pesatrack.ui.theme.WaveCurveEdge
import com.kedevjimmy.pesatrack.ui.theme.isWaveDark
import com.kedevjimmy.pesatrack.ui.theme.waveHeader

private const val ARRIVE_MS = 300

/** Daily unlock surface; the existing PIN and biometric policies remain in AppLockScreen. */
@Composable
internal fun AppLockKeypadSurface(
    pinText: String,
    enteredDigits: Int,
    expectedDigits: Int,
    checking: Boolean,
    error: String?,
    legacyHint: Boolean,
    biometricAvailable: Boolean,
    recoveryAvailable: Boolean,
    keyboardMode: Boolean,
    onDigit: (Char) -> Unit,
    onKeyboardPinChange: (String) -> Unit,
    onToggleKeyboard: () -> Unit,
    onDelete: () -> Unit,
    onFingerprint: () -> Unit,
    onRecover: () -> Unit
) {
    val blockerInteraction = remember { MutableInteractionSource() }
    // The opening ends on this page's header and page colour; only what it did not show fades in.
    val shown = remember { Animatable(0f) }
    LaunchedEffect(Unit) { shown.animateTo(1f, tween(ARRIVE_MS)) }
    val arrive = Modifier.graphicsLayer { alpha = shown.value }
    LockWindowBars()
    BoxWithConstraints(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)
        .clickable(interactionSource = blockerInteraction, indication = null) {}
        .navigationBarsPadding().imePadding()) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).heightIn(min = maxHeight),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.SpaceBetween) {
            LockBrandHeader(arrive)
            Box(arrive) { LockPinPrompt(enteredDigits, expectedDigits, checking, error, legacyHint) }
            Box(arrive.widthIn(max = 420.dp).padding(horizontal = 24.dp)) {
                if (keyboardMode) LockAlternatePinField(pinText, onKeyboardPinChange)
                else LockNumberPad(biometricAvailable, onDigit, onDelete, onFingerprint)
            }
            Box(arrive) { LockRecoveryFooter(recoveryAvailable, keyboardMode, onRecover, onToggleKeyboard) }
        }
    }
}

/** The lock has its own window. Its bars sit on the navy behind it, so nothing may darken that navy. */
@Composable
internal fun LockWindowBars() {
    val view = LocalView.current
    val dark = isWaveDark()
    SideEffect {
        val window = (view.parent as? DialogWindowProvider)?.window ?: return@SideEffect
        window.setDimAmount(0f)
        // The system's own grow-in would move the header the opening has just settled.
        window.setWindowAnimations(0)
        WindowCompat.getInsetsController(window, view).run { isAppearanceLightStatusBars = false; isAppearanceLightNavigationBars = !dark }
    }
}

@Composable
private fun LockAlternatePinField(pin: String, onPinChange: (String) -> Unit) {
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        OutlinedTextField(
            value = pin, onValueChange = onPinChange, modifier = Modifier.fillMaxWidth(),
            singleLine = true, label = { Text("PIN") },
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = MaterialTheme.colorScheme.onBackground,
                unfocusedTextColor = MaterialTheme.colorScheme.onBackground,
                focusedLabelColor = MaterialTheme.colorScheme.primary,
                unfocusedLabelColor = MaterialTheme.colorScheme.onSurfaceVariant,
                focusedBorderColor = MaterialTheme.colorScheme.primary,
                unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                cursorColor = MaterialTheme.colorScheme.primary
            )
        )
        Text("Use the same numerals as when you created your PIN.",
            modifier = Modifier.padding(top = 8.dp), fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
    }
}

@Composable
private fun LockBrandHeader(arrive: Modifier) {
    val drawWaves = LocalDensity.current.fontScale <= 1.35f
    val strength = if (isWaveDark()) 0.62f else 1f
    val navy = if (isWaveDark()) PesaDesignTokens.waveHeaderDark else PesaDesignTokens.waveHeader
    Column(Modifier.fillMaxWidth().heightIn(min = lockHeaderHeight()).waveHeader()
        .drawBehind { if (drawWaves) lockWaves(0f, size.height, navy, strength) },
        verticalArrangement = Arrangement.SpaceBetween) {
        Row(Modifier.padding(horizontal = PesaDesignTokens.screenHorizontalPadding).padding(top = 12.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            WaveMark(PesaDesignTokens.compactWordmarkLogoSize)
            Text("PesaTrack", color = PesaDesignTokens.waveOnHeader, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        }
        Column {
            Column(Modifier.padding(horizontal = PesaDesignTokens.screenHorizontalPadding).padding(top = 28.dp)) {
                Text("Welcome back", arrive.semantics { heading() }, color = PesaDesignTokens.waveOnHeader,
                    style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold)
                Text("Enter your PIN to continue", arrive, color = PesaDesignTokens.waveOnHeaderMuted, style = MaterialTheme.typography.bodyMedium)
            }
            WaveCurveEdge()
        }
    }
}

@Composable
private fun LockPinPrompt(
    enteredDigits: Int, expectedDigits: Int, checking: Boolean,
    error: String?, legacyHint: Boolean
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        LockPinIndicators(enteredDigits, expectedDigits)
        Box(Modifier.fillMaxWidth().heightIn(min = 48.dp), contentAlignment = Alignment.Center) {
            when {
                checking -> CircularProgressIndicator(modifier = Modifier.size(16.dp),
                    color = MaterialTheme.colorScheme.primary, strokeWidth = 2.dp)
                error != null -> Text(error, color = MaterialTheme.colorScheme.error,
                    fontSize = 12.sp, textAlign = TextAlign.Center)
                legacyHint -> Text("Longer PIN? Keep entering digits.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
            }
        }
    }
}

@Composable
private fun LockPinIndicators(enteredDigits: Int, expectedDigits: Int) {
    Row(Modifier.padding(top = 8.dp).semantics {
        contentDescription = lockPinProgressDescription(enteredDigits)
    }, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        repeat(expectedDigits) { index ->
            Box(Modifier.size(14.dp).background(
                if (index < enteredDigits) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.outlineVariant,
                androidx.compose.foundation.shape.CircleShape))
        }
    }
}

@Composable
private fun LockNumberPad(
    biometricAvailable: Boolean,
    onDigit: (Char) -> Unit, onDelete: () -> Unit, onFingerprint: () -> Unit
) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf("123", "456", "789").forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                row.forEach { digit -> LockDigitKey(digit) { onDigit(digit) } }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                if (biometricAvailable) IconButton(onClick = onFingerprint,
                    modifier = Modifier.size(PesaDesignTokens.lockKeypadKeySize)) {
                    Icon(Icons.Rounded.Fingerprint, contentDescription = "Unlock with fingerprint",
                        tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(24.dp))
                }
            }
            LockDigitKey('0') { onDigit('0') }
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                IconButton(onClick = onDelete, modifier = Modifier.size(PesaDesignTokens.lockKeypadKeySize)) {
                    Icon(Icons.Rounded.Backspace, contentDescription = "Delete last PIN digit",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(24.dp))
                }
            }
        }
    }
}

@Composable
private fun RowScope.LockDigitKey(
    digit: Char, onClick: () -> Unit
) {
    Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
        Box(Modifier.size(PesaDesignTokens.lockKeypadKeySize)
            .clip(androidx.compose.foundation.shape.CircleShape)
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .clickable(role = Role.Button,
            onClickLabel = "Enter $digit", onClick = onClick), contentAlignment = Alignment.Center) {
            Text(digit.toString(), fontSize = 24.sp, fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onBackground)
        }
    }
}

@Composable
private fun LockRecoveryFooter(
    recoveryAvailable: Boolean, keyboardMode: Boolean,
    onRecover: () -> Unit, onToggleKeyboard: () -> Unit
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.heightIn(min = PesaDesignTokens.minimumTouchTarget)
            .then(if (recoveryAvailable) Modifier.clickable(onClickLabel =
                "Recover PIN using phone lock", onClick = onRecover) else Modifier)
            .padding(horizontal = 16.dp), contentAlignment = Alignment.Center) {
            Text("Forgot PIN?", fontSize = 14.sp,
                color = if (recoveryAvailable) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = .65f))
        }
        Box(Modifier.heightIn(min = PesaDesignTokens.minimumTouchTarget)
            .clickable(onClickLabel = if (keyboardMode) "Use numeric keypad"
                else "Use phone keyboard for other numeral scripts", onClick = onToggleKeyboard)
            .padding(horizontal = 16.dp), contentAlignment = Alignment.Center) {
            Text(if (keyboardMode) "Use keypad" else "Use phone keyboard",
                fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.height(8.dp))
        Text("Your financial data stays on this phone.",
            fontSize = 11.sp, textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Progress for screen readers without the total, so the PIN length is not announced. */
internal fun lockPinProgressDescription(enteredDigits: Int): String = when (enteredDigits) {
    0 -> "No PIN digits entered"
    1 -> "1 PIN digit entered"
    else -> "$enteredDigits PIN digits entered"
}
