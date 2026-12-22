package com.kedevjimmy.pesatrack.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Wallet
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.kedevjimmy.pesatrack.domain.interpretation.FinancialAccountReference
import com.kedevjimmy.pesatrack.domain.model.AccountType
import com.kedevjimmy.pesatrack.domain.model.FinancialInstitutionDirectory
import com.kedevjimmy.pesatrack.R
import com.kedevjimmy.pesatrack.ingestion.HistoricalImportResult
import com.kedevjimmy.pesatrack.ui.components.IconBubble
import com.kedevjimmy.pesatrack.ui.theme.PesaDesignTokens

/** Top five are ranked by actual financial transactions, never by promotional SMS. */
@Composable
internal fun ReviewDiscoveryPage(
    sources: List<DetectedSetupSource>,
    selectedOwnedKeys: Set<String>,
    mpesaIdentifierHint: String?,
    importResult: HistoricalImportResult?,
    applying: Boolean,
    selectionsLocked: Boolean = false,
    error: String? = null,
    onToggleAccount: (String, Boolean) -> Unit,
    onSelectInstitution: (FinancialAccountReference, Boolean) -> Unit,
    onContinue: () -> Unit,
    onContinueWithAccountsOnly: (() -> Unit)? = null,
    mpesaPhone: String = "",
    onMpesaPhone: (String) -> Unit = {}
) {
    val scheme = MaterialTheme.colorScheme
    var query by rememberSaveable { mutableStateOf("") }
    val topFive = remember(sources) { OnboardingInstitutionPresentationPolicy.topFive(sources) }
    val sourceKeys = remember(sources) { sources.mapTo(mutableSetOf()) { it.reference.entityKey } }
    val matchingDetected = remember(query, sources, topFive) {
        if (query.isBlank()) topFive else sources.filter {
            it.name.contains(query, ignoreCase = true)
        }
    }
    val mpesaChosen = remember(sources, selectedOwnedKeys) {
        (sources.map { it.reference } + FinancialInstitutionDirectory.options.map { it.reference })
            .any { it.providerKey == "SAFARICOM_MPESA" && it.entityKey in selectedOwnedKeys }
    }
    val directory = remember(query, sourceKeys) {
        if (query.isBlank()) emptyList() else FinancialInstitutionDirectory.search(query)
            .filterNot { it.reference.entityKey in sourceKeys }
            .filterNot { OnboardingInstitutionPresentationPolicy.isSafaricomProduct(it.reference.providerKey) }
            .distinctBy { it.reference.entityKey }.take(10)
    }
    OnboardingWavePage(stringResource(R.string.onboarding_accounts_title),
        stringResource(if (sources.isEmpty()) R.string.onboarding_accounts_choose else R.string.onboarding_accounts_found),
        step = 4, footer = {
            Text("${selectedOwnedKeys.size} selected",
                Modifier.testTag("onboarding-selected-institution-count"),
                style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
            if (selectionsLocked) {
                Text("Your account choices are saved. Finish importing messages or continue with accounts only.",
                    style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
            }
            error?.let { Text(it, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, color = scheme.error,
                style = MaterialTheme.typography.bodyMedium) }
            OnboardingButton(if (applying) "Saving accounts…" else "Confirm my accounts",
                enabled = !applying && selectedOwnedKeys.isNotEmpty(), onClick = onContinue)
            if (onContinueWithAccountsOnly != null) {
                TextButton(onClick = onContinueWithAccountsOnly, enabled = !applying,
                    modifier = Modifier.fillMaxWidth().heightIn(min = PesaDesignTokens.minimumTouchTarget)) {
                    Text("Continue with accounts only", fontWeight = FontWeight.Bold)
                }
            }
        }) {
        TextField(
            value = query, onValueChange = { query = it.take(60) },
            modifier = Modifier.fillMaxWidth().heightIn(min = 58.dp)
                .testTag("onboarding-institution-search"),
            leadingIcon = { Icon(Icons.Rounded.Search, null) },
            placeholder = { Text("Search banks and money services") },
            singleLine = true, enabled = !applying && !selectionsLocked,
            shape = MaterialTheme.shapes.small,
            colors = TextFieldDefaults.colors(focusedContainerColor = scheme.surfaceVariant,
                unfocusedContainerColor = scheme.surfaceVariant, disabledContainerColor = scheme.surfaceVariant,
                focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
                disabledIndicatorColor = Color.Transparent)
        )
        Column {
            matchingDetected.forEach { source ->
                val mpesa = source.reference.providerKey == "SAFARICOM_MPESA"
                DetectedInstitutionCard(
                    source.name,
                    if (mpesa) "Mobile money" else source.type,
                    source.reference.entityKey,
                    source.messageCount,
                    if (mpesa) OnboardingInstitutionPresentationPolicy.maskIdentifier(mpesaIdentifierHint) else null,
                    source.reference.entityKey in selectedOwnedKeys, !applying && !selectionsLocked
                ) { onToggleAccount(source.reference.entityKey, it) }
            }
            directory.forEach { option ->
                val reference = option.reference
                val type = when (reference.accountTypeHint) {
                    AccountType.BANK -> "Bank"
                    AccountType.MOBILE_WALLET -> "Mobile money"
                    else -> "Savings"
                }
                DetectedInstitutionCard(reference.displayName, type, reference.entityKey,
                    null, null, reference.entityKey in selectedOwnedKeys, !applying && !selectionsLocked) {
                    onSelectInstitution(reference, it)
                }
            }
        }
        if (mpesaChosen) OnboardingTextField(stringResource(R.string.profile_setup_mpesa_phone), mpesaPhone,
            { typed -> onMpesaPhone(typed.filter { it.isDigit() || it == '+' }.take(14)) }, KeyboardType.Phone,
            hint = stringResource(R.string.profile_setup_phone_hint), enabled = !applying && !selectionsLocked)
        if (matchingDetected.isEmpty() && directory.isEmpty()) {
            Text(if (query.isBlank()) "No transaction sources found. Search for the bank or wallet you use."
                else "No matching institution. Try another name.",
                color = scheme.onSurfaceVariant, textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp))
        }
    }
}

@Composable
internal fun DetectedAccountCheckRow(
    key: String, name: String, type: String, checked: Boolean, enabled: Boolean,
    messageCount: Int? = null, identifierHint: String? = null,
    onChecked: (Boolean) -> Unit
) = DetectedInstitutionCard(name, type, key, messageCount, identifierHint, checked, enabled, onChecked)

@Composable
private fun DetectedInstitutionCard(
    name: String, type: String, key: String, messageCount: Int?,
    identifierHint: String?, checked: Boolean, enabled: Boolean,
    onChecked: (Boolean) -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().heightIn(min = 72.dp)
            .toggleable(value = checked, enabled = enabled, role = Role.Checkbox, onValueChange = onChecked)
            .testTag("detected-account-$key")
            .padding(vertical = PesaDesignTokens.compactGap),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(PesaDesignTokens.sectionGap)
    ) {
        IconBubble(if (type.contains("Bank", ignoreCase = true)) Icons.Rounded.AccountBalance else Icons.Rounded.Wallet,
            tint = scheme.onSecondaryContainer, background = scheme.secondaryContainer)
        Column(Modifier.weight(1f)) {
            Text(onboardingShortBankName(name), color = scheme.onBackground,
                style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text(listOfNotNull(type, messageCount?.let { "$it transactions found" }, identifierHint)
                .joinToString(", "), color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
        }
        Checkbox(checked = checked, onCheckedChange = null, enabled = enabled)
    }
}

private fun onboardingShortBankName(name: String): String =
    name.removeSuffix(" Bank Kenya").let { shortened ->
        if (shortened != name) "$shortened Bank"
        else name.removeSuffix(" of Kenya").removeSuffix(" Kenya")
    }
