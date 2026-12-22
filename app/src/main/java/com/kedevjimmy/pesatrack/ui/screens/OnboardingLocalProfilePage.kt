package com.kedevjimmy.pesatrack.ui.screens

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Message
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Password
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.kedevjimmy.pesatrack.R
import com.kedevjimmy.pesatrack.data.local.SmsAccessConsentStore
import com.kedevjimmy.pesatrack.security.AppLockManager
import com.kedevjimmy.pesatrack.security.StrongBiometrics
import com.kedevjimmy.pesatrack.ui.theme.PesaDesignTokens

private enum class ProfileStep { NAME, PIN, REPEAT_PIN, MESSAGES }

/** Local-only setup, one question at a time. Nothing is saved until the person answers the messages page. */
@Composable
internal fun OnboardingLocalProfilePage(onBack: () -> Unit = {}, onProceed: (requestSms: Boolean) -> Unit) {
    val context = LocalContext.current
    var fullName by remember { mutableStateOf("") }
    var pin by remember { mutableStateOf("") }
    var repeatedPin by remember { mutableStateOf("") }
    var fingerprint by remember { mutableStateOf(true) }
    val fingerprintAvailable = remember { StrongBiometrics.available(context) }
    var error by remember { mutableStateOf<Int?>(null) }
    var step by remember { mutableStateOf(ProfileStep.NAME) }

    fun goBack() {
        error = null
        repeatedPin = ""
        when (step) {
            ProfileStep.NAME -> onBack()
            ProfileStep.PIN -> step = ProfileStep.NAME
            // The PIN cannot be seen, so going back starts it again.
            ProfileStep.REPEAT_PIN, ProfileStep.MESSAGES -> { pin = ""; step = ProfileStep.PIN }
        }
    }
    BackHandler { goBack() }

    fun saveProfile(requestSms: Boolean) {
        val saved = runCatching {
            val preferences = context.getSharedPreferences("pesatrack_preferences", Context.MODE_PRIVATE)
            check(preferences.edit().putString("profile_name", fullName.trim().replace(Regex("\\s+"), " ")).commit())
            AppLockManager(context).run {
                setPin(pin)
                if (fingerprintAvailable) setBiometricUnlockEnabled(fingerprint)
            }
            check(SmsAccessConsentStore.setAccepted(context, requestSms))
        }
        if (saved.isSuccess) onProceed(requestSms)
        else error = R.string.profile_setup_error_save
    }

    when (step) {
        ProfileStep.NAME -> OnboardingWavePage(stringResource(R.string.profile_setup_title),
            stringResource(R.string.profile_setup_local), step = 1, onBack = ::goBack, footer = {
                SetupError(error)
                OnboardingButton(stringResource(R.string.emerald_profile_next)) {
                    if (fullName.trim().split(Regex("\\s+")).size < 2) error = R.string.profile_setup_error_name
                    else { error = null; step = ProfileStep.PIN }
                }
            }) {
            OnboardingTextField(stringResource(R.string.profile_setup_full_name), fullName,
                { fullName = it.take(90); error = null }, KeyboardType.Text)
            WhyWeAsk()
        }
        ProfileStep.PIN -> OnboardingPinPage(R.string.profile_setup_pin, R.string.profile_setup_pin_hint, pin,
            { pin = it; error = null }, error, R.string.profile_setup_pin_next, onBack = ::goBack,
            fingerprint = fingerprint.takeIf { fingerprintAvailable }, onFingerprint = { fingerprint = it }) {
            if (pin.length < MIN_PIN_LENGTH) error = R.string.profile_setup_error_pin
            else step = ProfileStep.REPEAT_PIN
        }
        ProfileStep.REPEAT_PIN -> OnboardingPinPage(R.string.profile_setup_confirm_pin,
            R.string.profile_setup_confirm_pin_hint, repeatedPin, { repeatedPin = it; error = null }, error,
            R.string.emerald_profile_next, onBack = ::goBack) {
            if (repeatedPin == pin) step = ProfileStep.MESSAGES
            else { error = R.string.profile_setup_error_confirmation; repeatedPin = "" }
        }
        ProfileStep.MESSAGES -> OnboardingMessagesPage(error, onBack = ::goBack,
            allow = { saveProfile(requestSms = true) }, manual = { saveProfile(requestSms = false) })
    }
}

@Composable
private fun WhyWeAsk() = Surface(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.small,
    color = MaterialTheme.colorScheme.surfaceVariant) {
    Row(Modifier.padding(PesaDesignTokens.cardContentPadding),
        horizontalArrangement = Arrangement.spacedBy(PesaDesignTokens.sectionGap)) {
        Icon(Icons.Rounded.SwapHoriz, null, tint = MaterialTheme.colorScheme.primary)
        Column(Modifier.weight(1f)) {
            Text(stringResource(R.string.profile_setup_name_why_title), color = MaterialTheme.colorScheme.onBackground,
                style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            Text(stringResource(R.string.profile_setup_name_why), color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium)
        }
    }
}

/** Sits beside the button that raised it, so it is on screen when it appears. */
@Composable
internal fun SetupError(messageId: Int?) {
    val errorMessageId = messageId ?: return
    Text(stringResource(errorMessageId), Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
        color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
}

@Composable
internal fun OnboardingTextField(
    title: String, value: String, onChange: (String) -> Unit, keyboardType: KeyboardType,
    hint: String? = null, enabled: Boolean = true
) {
    OutlinedTextField(
        value = value, onValueChange = onChange, enabled = enabled,
        modifier = Modifier.fillMaxWidth().heightIn(min = PesaDesignTokens.minimumTouchTarget),
        label = { Text(title) }, singleLine = true,
        supportingText = hint?.let { supporting -> { Text(supporting) } },
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType,
            capitalization = if (keyboardType == KeyboardType.Text) KeyboardCapitalization.Words else KeyboardCapitalization.None),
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

/** What is read and what is not. Agreeing here is the consent; Android then asks for its own permission. */
@Composable
internal fun OnboardingMessagesPage(error: Int?, onBack: () -> Unit, allow: () -> Unit, manual: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    OnboardingWavePage(stringResource(R.string.emerald_sms_title), stringResource(R.string.onboarding_messages_why),
        step = 3, onBack = onBack, footer = {
            SetupError(error)
            OnboardingButton(stringResource(R.string.profile_setup_start_scan), onClick = allow)
            TextButton(onClick = manual, modifier = Modifier.fillMaxWidth().heightIn(min = PesaDesignTokens.minimumTouchTarget)) {
                Text(stringResource(R.string.profile_setup_continue_without_sms), fontWeight = FontWeight.Bold)
            }
        }) {
        MessageList(R.string.onboarding_messages_read, read = true,
            Icons.AutoMirrored.Rounded.Message to R.string.onboarding_messages_mpesa,
            Icons.Rounded.AccountBalance to R.string.onboarding_messages_banks,
            Icons.Rounded.Person to R.string.onboarding_messages_approved)
        MessageList(R.string.onboarding_messages_unused, read = false,
            Icons.Rounded.Forum to R.string.onboarding_messages_chats,
            Icons.Rounded.Password to R.string.onboarding_messages_codes)
        Row(horizontalArrangement = Arrangement.spacedBy(PesaDesignTokens.sectionGap)) {
            Icon(Icons.Rounded.Lock, null, tint = scheme.primary)
            Text(stringResource(R.string.emerald_sms_privacy_body), Modifier.weight(1f), color = scheme.onBackground,
                style = MaterialTheme.typography.bodyMedium)
        }
        Text(stringResource(R.string.profile_setup_consent_scope) + " " + stringResource(R.string.phase4_live_listener),
            color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun MessageList(title: Int, read: Boolean, vararg rows: Pair<ImageVector, Int>) {
    val scheme = MaterialTheme.colorScheme
    Surface(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.small,
        color = if (read) scheme.surfaceVariant else scheme.background,
        border = if (read) null else BorderStroke(1.dp, scheme.outlineVariant)) {
        Column(Modifier.padding(PesaDesignTokens.cardContentPadding),
            verticalArrangement = Arrangement.spacedBy(PesaDesignTokens.sectionGap)) {
            Text(stringResource(title), Modifier.semantics { heading() }, color = scheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
            rows.forEach { (icon, label) ->
                Row(verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(PesaDesignTokens.sectionGap)) {
                    Icon(icon, null, tint = if (read) scheme.primary else scheme.onSurfaceVariant)
                    Text(stringResource(label), Modifier.weight(1f), color = scheme.onBackground,
                        style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                    // The list's title already says this for a screen reader.
                    Icon(if (read) Icons.Rounded.Check else Icons.Rounded.Close, null,
                        tint = if (read) scheme.primary else scheme.onSurfaceVariant)
                }
            }
        }
    }
}
