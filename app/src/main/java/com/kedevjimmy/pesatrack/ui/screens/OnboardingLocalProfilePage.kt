package com.kedevjimmy.pesatrack.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.ui.graphics.vector.ImageVector
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kedevjimmy.pesatrack.R
import com.kedevjimmy.pesatrack.data.local.SmsAccessConsentStore
import com.kedevjimmy.pesatrack.domain.rules.OwnAccountTransferDetector
import com.kedevjimmy.pesatrack.security.AppLockManager
import com.kedevjimmy.pesatrack.ui.theme.PesaDesignTokens
import com.kedevjimmy.pesatrack.ui.theme.PremiumVisualTokens

/** Local-only setup. Identity hints must never automatically confirm account ownership. */
@Composable
internal fun OnboardingLocalProfilePage(onProceed: (requestSms: Boolean) -> Unit) {
    val context = LocalContext.current
    var fullName by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var pin by remember { mutableStateOf("") }
    var confirmPin by remember { mutableStateOf("") }
    var accepted by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<Int?>(null) }
    var showConsent by remember { mutableStateOf(false) }
    BackHandler(enabled = showConsent) { showConsent = false; error = null }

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

    Column(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .imePadding().verticalScroll(rememberScrollState())
            .padding(horizontal = PesaDesignTokens.screenHorizontalPadding, vertical = PesaDesignTokens.screenVerticalPadding),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(Modifier.widthIn(max = 432.dp).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(PesaDesignTokens.sectionGap)) {
            ProfileSetupHeading(stringResource(R.string.profile_setup_kicker))
            Text(stringResource(R.string.profile_setup_title), modifier = Modifier.semantics { heading() },
                color = MaterialTheme.colorScheme.onBackground, style = MaterialTheme.typography.headlineLarge,
                fontWeight = FontWeight.ExtraBold)
            Text(stringResource(R.string.profile_setup_local), color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.height(PesaDesignTokens.compactGap))
            ProfileSetupHeading(stringResource(R.string.profile_setup_about_you))
            DarkSetupField(stringResource(R.string.profile_setup_full_name), fullName,
                { fullName = it.take(90); error = null }, KeyboardType.Text)
            DarkSetupField(stringResource(R.string.profile_setup_mpesa_phone), phone,
                { phone = it.filter { c -> c.isDigit() || c == '+' }.take(14); error = null }, KeyboardType.Phone)
            Text(stringResource(R.string.profile_setup_phone_hint), color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall)

            Spacer(Modifier.height(PesaDesignTokens.compactGap))
            ProfileSetupHeading(stringResource(R.string.profile_setup_app_lock))
            DarkSetupField(stringResource(R.string.profile_setup_pin), pin,
                { pin = it.filter(Char::isDigit).take(8); error = null },
                KeyboardType.NumberPassword, secret = true,
                hint = stringResource(R.string.profile_setup_pin_hint))
            DarkSetupField(stringResource(R.string.profile_setup_confirm_pin), confirmPin,
                { confirmPin = it.filter(Char::isDigit).take(8); error = null },
                KeyboardType.NumberPassword, secret = true)

            error?.let { errorMessageId ->
                Text(stringResource(errorMessageId), Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
                    color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
            }
            Button(onClick = { error = profileError(); if (error == null) showConsent = true },
                modifier = Modifier.fillMaxWidth().heightIn(min = PesaDesignTokens.minimumTouchTarget),
                shape = MaterialTheme.shapes.small) {
                Text(stringResource(R.string.emerald_profile_next), fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun ProfileSetupHeading(title: String) {
    Text(title, color = MaterialTheme.colorScheme.secondary, modifier = Modifier.semantics { heading() },
        style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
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
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).windowInsetsPadding(WindowInsets.safeDrawing)
        .verticalScroll(rememberScrollState()).padding(PesaDesignTokens.screenHorizontalPadding),
        verticalArrangement = Arrangement.spacedBy(PesaDesignTokens.sectionGap)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.emerald_sms_back)) }
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.emerald_step_two), style = MaterialTheme.typography.labelMedium)
                LinearProgressIndicator(progress = { 2f / 3f }, modifier = Modifier.fillMaxWidth())
            }
            TextButton(onClick = manual) { Text(stringResource(R.string.emerald_quick_skip)) }
        }
        Surface(shape = MaterialTheme.shapes.small, color = scheme.secondaryContainer) {
            Box(Modifier.size(PesaDesignTokens.iconBubble), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.Shield, null, tint = scheme.onSecondaryContainer)
            }
        }
        Text(stringResource(R.string.emerald_sms_title), style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.ExtraBold)
        Text(stringResource(R.string.profile_setup_financial_sms), style = MaterialTheme.typography.labelMedium, color = scheme.secondary)
        Row(horizontalArrangement = Arrangement.spacedBy(PesaDesignTokens.compactGap)) {
            listOf(R.string.emerald_sms_mpesa, R.string.emerald_sms_banks).forEach { label ->
                Surface(shape = CircleShape, color = scheme.surface) {
                    Text(stringResource(label), Modifier.padding(PesaDesignTokens.compactGap),
                        style = MaterialTheme.typography.labelMedium, color = scheme.secondary)
                }
            }
        }
        Surface(shape = MaterialTheme.shapes.medium, color = scheme.secondaryContainer) {
            Column(Modifier.fillMaxWidth().padding(PesaDesignTokens.cardContentPadding),
                verticalArrangement = Arrangement.spacedBy(PesaDesignTokens.compactGap)) {
                Text(stringResource(R.string.phase4_sms_history), color = scheme.onSecondaryContainer,
                    style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(stringResource(R.string.profile_setup_consent_scope), color = scheme.onSecondaryContainer, style = MaterialTheme.typography.bodyMedium)
                HorizontalDivider()
                ConsentBenefit(Icons.Rounded.Lock, R.string.emerald_sms_privacy, R.string.emerald_sms_privacy_body)
                HorizontalDivider()
                ConsentBenefit(Icons.Rounded.Block, R.string.emerald_sms_chats, R.string.emerald_sms_chats_body)
                HorizontalDivider()
                ConsentBenefit(Icons.Rounded.Notifications, R.string.emerald_sms_notifications, R.string.phase4_live_listener)
                Row(Modifier.fillMaxWidth().heightIn(min = PesaDesignTokens.minimumTouchTarget)
                    .toggleable(value = accepted, role = Role.Checkbox, onValueChange = onAccepted),
                    verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = accepted, onCheckedChange = null)
                    Text(stringResource(R.string.profile_setup_consent_check), color = scheme.onSecondaryContainer,
                        style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                }
            }
        }
        error?.let { errorMessageId ->
            Text(stringResource(errorMessageId), Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                color = scheme.error, style = MaterialTheme.typography.bodyMedium)
        }
        Button(onClick = allow, modifier = Modifier.fillMaxWidth().heightIn(min = PesaDesignTokens.minimumTouchTarget),
            shape = MaterialTheme.shapes.small) { Text(stringResource(R.string.profile_setup_start_scan)) }
        OutlinedButton(onClick = manual, modifier = Modifier.fillMaxWidth().heightIn(min = PesaDesignTokens.minimumTouchTarget),
            shape = MaterialTheme.shapes.small) { Text(stringResource(R.string.profile_setup_continue_without_sms)) }
        Text(stringResource(R.string.emerald_sms_manual), style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
        Text(stringResource(R.string.profile_setup_manage_access), style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
    }
}

@Composable
private fun ConsentBenefit(icon: ImageVector, title: Int, body: Int) {
    Row(horizontalArrangement = Arrangement.spacedBy(PesaDesignTokens.compactGap), verticalAlignment = Alignment.Top) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.onSecondaryContainer)
        Column(Modifier.weight(1f)) {
            Text(stringResource(title), fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSecondaryContainer, style = MaterialTheme.typography.titleSmall)
            Text(stringResource(body), color = MaterialTheme.colorScheme.onSecondaryContainer, style = MaterialTheme.typography.bodySmall)
        }
    }
}
