package com.kedevjimmy.pesatrack.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Message
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.ui.graphics.vector.ImageVector
import android.content.Context
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import com.kedevjimmy.pesatrack.R
import com.kedevjimmy.pesatrack.data.local.SmsAccessConsentStore
import com.kedevjimmy.pesatrack.domain.rules.OwnAccountTransferDetector
import com.kedevjimmy.pesatrack.security.AppLockManager
import com.kedevjimmy.pesatrack.ui.components.IconBubble
import com.kedevjimmy.pesatrack.ui.theme.PesaDesignTokens

/** Local-only setup. Identity hints must never automatically confirm account ownership. */
@Composable
internal fun OnboardingLocalProfilePage(onBack: () -> Unit = {}, onProceed: (requestSms: Boolean) -> Unit) {
    val context = LocalContext.current
    var fullName by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var pin by remember { mutableStateOf("") }
    var confirmPin by remember { mutableStateOf("") }
    var accepted by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<Int?>(null) }
    var showConsent by remember { mutableStateOf(false) }
    BackHandler { if (showConsent) { showConsent = false; error = null } else onBack() }

    fun profileError(): Int? = when {
        fullName.trim().split(Regex("\\s+")).size < 2 -> R.string.profile_setup_error_name
        OwnAccountTransferDetector.normalizeKenyanPhone(phone) == null -> R.string.profile_setup_error_phone
        pin.length !in 6..8 -> R.string.profile_setup_error_pin
        pin != confirmPin -> R.string.profile_setup_error_confirmation
        else -> null
    }

    fun saveProfile(requestSms: Boolean) {
        val normalized = OwnAccountTransferDetector.normalizeKenyanPhone(phone)
        error = profileError() ?: when {
            requestSms && !accepted -> R.string.profile_setup_error_consent
            else -> null
        }
        if (error == null && normalized != null) {
            val saved = runCatching {
                val preferences = context.getSharedPreferences("pesatrack_preferences", Context.MODE_PRIVATE)
                check(preferences.edit()
                    .putString("profile_name", fullName.trim().replace(Regex("\\s+"), " "))
                    .putString("profile_mpesa_phone", normalized).commit())
                AppLockManager(context).setPin(pin)
                check(SmsAccessConsentStore.setAccepted(context, requestSms))
            }
            if (saved.isSuccess) onProceed(requestSms)
            else error = R.string.profile_setup_error_save
        }
    }

    if (showConsent) {
        EmeraldSmsConsent(accepted, { accepted = it; error = null }, error,
            onBack = { showConsent = false; error = null },
            allow = { saveProfile(requestSms = true) }, manual = { saveProfile(requestSms = false) })
        return
    }

    OnboardingWavePage(stringResource(R.string.profile_setup_title), stringResource(R.string.profile_setup_local),
        step = 1, onBack = onBack, footer = {
            SetupError(error)
            OnboardingButton(stringResource(R.string.emerald_profile_next)) {
                error = profileError()
                if (error == null) showConsent = true
            }
        }) {
        DarkSetupField(stringResource(R.string.profile_setup_full_name), fullName,
            { fullName = it.take(90); error = null }, KeyboardType.Text)
        DarkSetupField(stringResource(R.string.profile_setup_mpesa_phone), phone,
            { phone = it.filter { c -> c.isDigit() || c == '+' }.take(14); error = null }, KeyboardType.Phone,
            hint = stringResource(R.string.profile_setup_phone_hint))
        DarkSetupField(stringResource(R.string.profile_setup_pin), pin,
            { pin = it.filter(Char::isDigit).take(8); error = null },
            KeyboardType.NumberPassword, secret = true,
            hint = stringResource(R.string.profile_setup_pin_hint))
        DarkSetupField(stringResource(R.string.profile_setup_confirm_pin), confirmPin,
            { confirmPin = it.filter(Char::isDigit).take(8); error = null },
            KeyboardType.NumberPassword, secret = true)
    }
}

/** Sits beside the button that raised it, so it is on screen when it appears. */
@Composable
private fun SetupError(messageId: Int?) {
    val errorMessageId = messageId ?: return
    Text(stringResource(errorMessageId), Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
        color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
}

@Composable
private fun DarkSetupField(
    title: String, value: String, onChange: (String) -> Unit, keyboardType: KeyboardType,
    secret: Boolean = false, hint: String? = null
) {
    OutlinedTextField(
        value = value, onValueChange = onChange,
        modifier = Modifier.fillMaxWidth().heightIn(min = PesaDesignTokens.minimumTouchTarget),
        label = { Text(title) }, singleLine = true,
        supportingText = hint?.let { supporting -> { Text(supporting) } },
        visualTransformation = if (secret) PasswordVisualTransformation() else VisualTransformation.None,
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
        shape = RoundedCornerShape(PesaDesignTokens.innerRadius),
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = MaterialTheme.colorScheme.surface,
            unfocusedContainerColor = MaterialTheme.colorScheme.surface,
            focusedTextColor = MaterialTheme.colorScheme.onSurface,
            unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
            focusedLabelColor = MaterialTheme.colorScheme.secondary,
            unfocusedLabelColor = MaterialTheme.colorScheme.onSurfaceVariant,
            focusedSupportingTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
            unfocusedSupportingTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
            cursorColor = MaterialTheme.colorScheme.secondary,
            focusedBorderColor = MaterialTheme.colorScheme.secondary,
            unfocusedBorderColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.56f)
        )
    )
}


/** Optional consent shown after valid profile/PIN; underlying native permission path is unchanged. */
@Composable
internal fun EmeraldSmsConsent(accepted: Boolean, onAccepted: (Boolean) -> Unit, error: Int?,
    onBack: () -> Unit, allow: () -> Unit, manual: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    OnboardingWavePage(stringResource(R.string.emerald_sms_title), stringResource(R.string.onboarding_messages_why),
        step = 2, onBack = onBack, footer = {
            Row(Modifier.fillMaxWidth().heightIn(min = PesaDesignTokens.minimumTouchTarget)
                .toggleable(value = accepted, role = Role.Checkbox, onValueChange = onAccepted),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(PesaDesignTokens.sectionGap)) {
                Checkbox(checked = accepted, onCheckedChange = null)
                Text(stringResource(R.string.profile_setup_consent_check), color = scheme.onBackground,
                    style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
            }
            SetupError(error)
            OnboardingButton(stringResource(R.string.profile_setup_start_scan), onClick = allow)
            TextButton(onClick = manual, modifier = Modifier.fillMaxWidth().heightIn(min = PesaDesignTokens.minimumTouchTarget)) {
                Text(stringResource(R.string.profile_setup_continue_without_sms), fontWeight = FontWeight.Bold)
            }
        }) {
        ConsentBenefit(Icons.AutoMirrored.Rounded.Message, R.string.onboarding_messages_senders, R.string.profile_setup_consent_scope)
        ConsentBenefit(Icons.Rounded.Lock, R.string.emerald_sms_privacy, R.string.emerald_sms_privacy_body)
        ConsentBenefit(Icons.Rounded.Check, R.string.onboarding_messages_control, R.string.profile_setup_manage_access)
        Text(stringResource(R.string.phase4_sms_history) + " " + stringResource(R.string.phase4_live_listener),
            color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun ConsentBenefit(icon: ImageVector, title: Int, body: Int) {
    val scheme = MaterialTheme.colorScheme
    Row(horizontalArrangement = Arrangement.spacedBy(PesaDesignTokens.sectionGap), verticalAlignment = Alignment.Top) {
        IconBubble(icon, tint = scheme.onSecondaryContainer, background = scheme.secondaryContainer)
        Column(Modifier.weight(1f)) {
            Text(stringResource(title), fontWeight = FontWeight.Bold, color = scheme.onBackground, style = MaterialTheme.typography.titleSmall)
            Text(stringResource(body), color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
        }
    }
}
