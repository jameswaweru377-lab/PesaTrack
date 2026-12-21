package com.kedevjimmy.pesatrack.ui.screens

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

    fun saveProfile(requestSms: Boolean) {
        val normalized = OwnAccountTransferDetector.normalizeKenyanPhone(phone)
        error = when {
            fullName.trim().split(Regex("\\s+")).size < 2 -> R.string.profile_setup_error_name
            normalized == null -> R.string.profile_setup_error_phone
            pin.length !in 6..8 -> R.string.profile_setup_error_pin
            pin != confirmPin -> R.string.profile_setup_error_confirmation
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

    Column(
        Modifier.fillMaxSize().background(PremiumVisualTokens.darkCanvas)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .imePadding().verticalScroll(rememberScrollState())
            .padding(horizontal = PesaDesignTokens.screenHorizontalPadding, vertical = PesaDesignTokens.screenVerticalPadding),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(Modifier.widthIn(max = 432.dp).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(PesaDesignTokens.sectionGap)) {
            ProfileSetupHeading(stringResource(R.string.profile_setup_kicker))
            Text(stringResource(R.string.profile_setup_title), modifier = Modifier.semantics { heading() },
                color = PremiumVisualTokens.darkText, style = MaterialTheme.typography.headlineLarge,
                fontWeight = FontWeight.ExtraBold)
            Text(stringResource(R.string.profile_setup_local), color = PremiumVisualTokens.darkMuted,
                style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.height(PesaDesignTokens.compactGap))
            ProfileSetupHeading(stringResource(R.string.profile_setup_about_you))
            DarkSetupField(stringResource(R.string.profile_setup_full_name), fullName,
                { fullName = it.take(90); error = null }, KeyboardType.Text)
            DarkSetupField(stringResource(R.string.profile_setup_mpesa_phone), phone,
                { phone = it.filter { c -> c.isDigit() || c == '+' }.take(14); error = null }, KeyboardType.Phone)
            Text(stringResource(R.string.profile_setup_phone_hint), color = PremiumVisualTokens.darkMuted,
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

            Spacer(Modifier.height(PesaDesignTokens.compactGap))
            val cardShape = RoundedCornerShape(PesaDesignTokens.cardRadius)
            Column(Modifier.fillMaxWidth().background(PremiumVisualTokens.darkCard, cardShape)
                .border(PesaDesignTokens.cardOutlineWidth, PremiumVisualTokens.darkBorder, cardShape)
                .padding(PesaDesignTokens.cardContentPadding),
                verticalArrangement = Arrangement.spacedBy(PesaDesignTokens.compactGap)) {
                ProfileSetupHeading(stringResource(R.string.profile_setup_financial_sms))
                Text(stringResource(R.string.phase4_sms_history), color = PremiumVisualTokens.darkText,
                    style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Text(stringResource(R.string.profile_setup_consent_scope), color = PremiumVisualTokens.darkMuted,
                    style = MaterialTheme.typography.bodyMedium)
                Row(Modifier.fillMaxWidth().heightIn(min = PesaDesignTokens.minimumTouchTarget)
                    .toggleable(value = accepted, role = Role.Checkbox,
                        onValueChange = { accepted = it; error = null }),
                    horizontalArrangement = Arrangement.spacedBy(PesaDesignTokens.compactGap),
                    verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = accepted, onCheckedChange = null, colors = CheckboxDefaults.colors(
                        checkedColor = PesaDesignTokens.emeraldHero, uncheckedColor = PremiumVisualTokens.darkMuted,
                        checkmarkColor = PremiumVisualTokens.darkCanvas))
                    Text(stringResource(R.string.profile_setup_consent_check), color = PremiumVisualTokens.darkText,
                        style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                }
                Text(stringResource(R.string.phase4_live_listener), color = PremiumVisualTokens.darkText,
                    style = MaterialTheme.typography.bodyMedium)
                Text(stringResource(R.string.profile_setup_manage_access), color = PremiumVisualTokens.darkMuted,
                    style = MaterialTheme.typography.bodySmall)
            }
            error?.let { errorMessageId ->
                Text(stringResource(errorMessageId), Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
                    color = PremiumVisualTokens.darkMoneyOut, style = MaterialTheme.typography.bodyMedium)
            }
            Button(
                onClick = { saveProfile(requestSms = true) },
                modifier = Modifier.fillMaxWidth().heightIn(min = 58.dp),
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = PesaDesignTokens.emeraldHero,
                    contentColor = PremiumVisualTokens.darkCanvas
                )
            ) { Text(stringResource(R.string.profile_setup_start_scan), fontSize = 17.sp, fontWeight = FontWeight.SemiBold) }
            Text(stringResource(R.string.profile_setup_android_prompt), color = PremiumVisualTokens.darkMuted,
                style = MaterialTheme.typography.bodySmall, modifier = Modifier.align(Alignment.CenterHorizontally))
            TextButton(
                onClick = { saveProfile(requestSms = false) },
                modifier = Modifier.fillMaxWidth().heightIn(min = PesaDesignTokens.minimumTouchTarget)
            ) {
                Text(stringResource(R.string.profile_setup_continue_without_sms), color = PremiumVisualTokens.darkText)
            }
        }
    }
}

@Composable
private fun ProfileSetupHeading(title: String) {
    Text(title, color = PesaDesignTokens.emeraldHero, modifier = Modifier.semantics { heading() },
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
            focusedContainerColor = PremiumVisualTokens.darkCard,
            unfocusedContainerColor = PremiumVisualTokens.darkCard,
            focusedTextColor = PremiumVisualTokens.darkText,
            unfocusedTextColor = PremiumVisualTokens.darkText,
            focusedLabelColor = PesaDesignTokens.emeraldHero,
            unfocusedLabelColor = PremiumVisualTokens.darkMuted,
            focusedSupportingTextColor = PremiumVisualTokens.darkMuted,
            unfocusedSupportingTextColor = PremiumVisualTokens.darkMuted,
            cursorColor = PesaDesignTokens.emeraldHero,
            focusedBorderColor = PesaDesignTokens.emeraldHero,
            unfocusedBorderColor = PremiumVisualTokens.darkMuted.copy(alpha = 0.56f)
        )
    )
}
