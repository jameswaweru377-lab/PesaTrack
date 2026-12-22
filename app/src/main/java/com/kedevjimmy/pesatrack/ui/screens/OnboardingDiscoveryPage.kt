package com.kedevjimmy.pesatrack.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.kedevjimmy.pesatrack.R
import com.kedevjimmy.pesatrack.domain.interpretation.FinancialAccountReference
import com.kedevjimmy.pesatrack.domain.model.AccountType
import com.kedevjimmy.pesatrack.domain.model.FinancialInstitutionDirectory
import com.kedevjimmy.pesatrack.domain.rules.OwnAccountTransferDetector
import com.kedevjimmy.pesatrack.ui.theme.PesaDesignTokens

private class AccountChoice(
    val reference: FinancialAccountReference, val name: String, val payments: Int?, val onChecked: (Boolean) -> Unit
)

/** Where the person ticks what is theirs. Nothing is ticked for them, and ranking uses real payments only. */
@Composable
internal fun ReviewDiscoveryPage(
    sources: List<DetectedSetupSource>,
    selectedOwnedKeys: Set<String>,
    error: String? = null,
    onToggleAccount: (String, Boolean) -> Unit,
    onSelectInstitution: (FinancialAccountReference, Boolean) -> Unit,
    onContinue: () -> Unit,
    mpesaPhone: String = "",
    onMpesaPhone: (String) -> Unit = {}
) {
    val scheme = MaterialTheme.colorScheme
    var query by rememberSaveable { mutableStateOf("") }
    var searching by rememberSaveable { mutableStateOf(sources.isEmpty()) }
    val top = remember(sources) { OnboardingInstitutionPresentationPolicy.topFive(sources) }
    val detected = sources.map { source ->
        AccountChoice(source.reference, source.name, source.messageCount) {
            onToggleAccount(source.reference.entityKey, it)
        }
    }
    val sourceKeys = sources.mapTo(mutableSetOf()) { it.reference.entityKey }
    fun choice(reference: FinancialAccountReference) =
        AccountChoice(reference, reference.displayName, null) { onSelectInstitution(reference, it) }
    val others = FinancialInstitutionDirectory.options.map { it.reference }
        .distinctBy { it.entityKey }.filterNot { it.entityKey in sourceKeys }
    // A ticked account always stays in sight, however it was found.
    val listed = top.mapNotNull { shown -> detected.find { it.reference.entityKey == shown.reference.entityKey } } +
        detected.filter { row -> row.reference.entityKey in selectedOwnedKeys &&
            top.none { it.reference.entityKey == row.reference.entityKey } } +
        others.filter { it.entityKey in selectedOwnedKeys }.map(::choice)
    val listedKeys = listed.mapTo(mutableSetOf()) { it.reference.entityKey }
    val found = if (query.isBlank()) emptyList() else {
        detected.filter { it.name.contains(query, ignoreCase = true) } +
            FinancialInstitutionDirectory.search(query).map { it.reference }
                .filterNot { it.entityKey in sourceKeys ||
                    OnboardingInstitutionPresentationPolicy.isSafaricomProduct(it.providerKey) }
                .distinctBy { it.entityKey }.map(::choice)
    }.filterNot { it.reference.entityKey in listedKeys }.take(10)

    OnboardingWavePage(stringResource(R.string.onboarding_accounts_title),
        stringResource(if (sources.isEmpty()) R.string.onboarding_accounts_choose else R.string.onboarding_accounts_found),
        step = 4, footer = {
            error?.let { Text(it, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, color = scheme.error,
                style = MaterialTheme.typography.bodyMedium) }
            val count = selectedOwnedKeys.size
            OnboardingButton(if (count == 0) stringResource(R.string.onboarding_accounts_none)
                else pluralStringResource(R.plurals.onboarding_accounts_continue, count, count),
                enabled = count > 0, onClick = onContinue)
        }) {
        if (listed.isNotEmpty()) AccountList(listed, selectedOwnedKeys, mpesaPhone, onMpesaPhone)
        if (searching) {
            TextField(
                value = query, onValueChange = { query = it.take(60) },
                modifier = Modifier.fillMaxWidth().heightIn(min = 58.dp).testTag("onboarding-institution-search"),
                leadingIcon = { Icon(Icons.Rounded.Search, null) },
                placeholder = { Text(stringResource(R.string.onboarding_accounts_search)) },
                singleLine = true, shape = MaterialTheme.shapes.small,
                colors = TextFieldDefaults.colors(focusedContainerColor = scheme.surfaceVariant,
                    unfocusedContainerColor = scheme.surfaceVariant,
                    focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent)
            )
            if (found.isNotEmpty()) AccountList(found, selectedOwnedKeys)
            else if (query.isNotBlank()) Text(stringResource(R.string.onboarding_accounts_no_match),
                color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
        } else {
            TextButton({ searching = true }, Modifier.heightIn(min = PesaDesignTokens.minimumTouchTarget)) {
                Icon(Icons.Rounded.Add, null)
                Text(stringResource(R.string.onboarding_accounts_add),
                    Modifier.padding(start = PesaDesignTokens.compactGap), fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun AccountList(
    rows: List<AccountChoice>, selected: Set<String>,
    mpesaPhone: String? = null, onMpesaPhone: (String) -> Unit = {}
) {
    val scheme = MaterialTheme.colorScheme
    Surface(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.small, color = scheme.background,
        border = BorderStroke(PesaDesignTokens.cardOutlineWidth, scheme.outlineVariant)) {
        Column(Modifier.padding(horizontal = PesaDesignTokens.cardContentPadding)) {
            rows.forEachIndexed { index, row ->
                val key = row.reference.entityKey
                if (index > 0) HorizontalDivider(color = scheme.outlineVariant)
                DetectedAccountCheckRow(key, row.name, when (row.reference.accountTypeHint) {
                    AccountType.BANK -> stringResource(R.string.onboarding_accounts_bank)
                    AccountType.MOBILE_WALLET -> stringResource(R.string.onboarding_accounts_wallet)
                    else -> stringResource(R.string.onboarding_accounts_savings)
                }, key in selected, messageCount = row.payments, onChecked = row.onChecked)
                if (mpesaPhone != null && key in selected && row.reference.providerKey == "SAFARICOM_MPESA") {
                    MpesaNumber(mpesaPhone, onMpesaPhone)
                }
            }
        }
    }
}

/** The number stays inside the M-Pesa row. An unreadable one opens for correction by itself. */
@Composable
private fun MpesaNumber(phone: String, onPhone: (String) -> Unit) {
    var editing by rememberSaveable { mutableStateOf(false) }
    val readable = OwnAccountTransferDetector.normalizeKenyanPhone(phone) != null
    if (editing || (phone.isNotBlank() && !readable)) {
        Box(Modifier.padding(bottom = PesaDesignTokens.sectionGap)) {
            OnboardingTextField(stringResource(R.string.profile_setup_mpesa_phone), phone, { typed ->
                editing = true
                onPhone(typed.filter { it.isDigit() || it == '+' }.take(14))
            }, KeyboardType.Phone, hint = stringResource(R.string.profile_setup_phone_hint))
        }
        return
    }
    Row(Modifier.fillMaxWidth().padding(bottom = PesaDesignTokens.compactGap),
        verticalAlignment = Alignment.CenterVertically) {
        Text(if (readable) phone else stringResource(R.string.onboarding_accounts_no_number), Modifier.weight(1f),
            color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
        TextButton({ editing = true }, Modifier.heightIn(min = PesaDesignTokens.minimumTouchTarget)) {
            Text(stringResource(if (readable) R.string.onboarding_accounts_change_number
                else R.string.onboarding_accounts_add_number), fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
internal fun DetectedAccountCheckRow(
    key: String, name: String, type: String, checked: Boolean, enabled: Boolean = true,
    messageCount: Int? = null, onChecked: (Boolean) -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    val tint = if (checked) scheme.primary else scheme.onSurfaceVariant
    Row(
        Modifier.fillMaxWidth().heightIn(min = 68.dp)
            .toggleable(value = checked, enabled = enabled, role = Role.Checkbox, onValueChange = onChecked)
            .testTag("detected-account-$key")
            .padding(vertical = PesaDesignTokens.compactGap),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(PesaDesignTokens.sectionGap)
    ) {
        Icon(if (type == stringResource(R.string.onboarding_accounts_bank)) Icons.Rounded.AccountBalance
            else Icons.Rounded.PhoneAndroid, null, tint = tint)
        Column(Modifier.weight(1f)) {
            Text(onboardingShortBankName(name), color = scheme.onBackground,
                style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text(messageCount?.let { pluralStringResource(R.plurals.onboarding_accounts_payments, it, it) } ?: type,
                color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
        }
        Checkbox(checked = checked, onCheckedChange = null, enabled = enabled)
    }
}

private fun onboardingShortBankName(name: String): String =
    name.removeSuffix(" Bank Kenya").let { shortened ->
        if (shortened != name) "$shortened Bank"
        else name.removeSuffix(" of Kenya").removeSuffix(" Kenya")
    }
