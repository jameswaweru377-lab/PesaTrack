package com.kedevjimmy.pesatrack.ui.screens

import com.kedevjimmy.pesatrack.R
import androidx.compose.ui.res.stringResource
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kedevjimmy.pesatrack.ui.components.IconBubble
import com.kedevjimmy.pesatrack.ui.components.PesaCard
import com.kedevjimmy.pesatrack.ui.theme.ProfileVisualColors as C
import com.kedevjimmy.pesatrack.ui.theme.PesaDesignTokens

import com.kedevjimmy.pesatrack.ui.theme.ThemeMode

@Composable
fun SettingsScreen(scaffoldPadding: PaddingValues, themeMode: ThemeMode, onThemeModeChange: (ThemeMode) -> Unit,
    onBack: () -> Unit, onProfileClick: () -> Unit, onMpesaConnectionClick: () -> Unit,
    onSmartRulesClick: () -> Unit, onHistoricalImportClick: () -> Unit, onTeachMessageClick: () -> Unit, onAdvancedClick: () -> Unit = {},
    onPayCycleClick: () -> Unit = onProfileClick, onReportsClick: () -> Unit = onProfileClick) {
    var page by rememberSaveable { mutableStateOf("settings") }
    var accessReturnPage by rememberSaveable { mutableStateOf("settings") }
    var privacyReturnPage by rememberSaveable { mutableStateOf("settings") }
    var legalReturnPage by rememberSaveable { mutableStateOf("settings") }
    var lock by remember { mutableStateOf(false) }
    var backup by rememberSaveable { mutableStateOf(false) }
    val back = { page = "settings" }
    BackHandler(enabled = page != "settings", onBack = {
        page = when (page) {
            "archive_files" -> "privacy"
            "privacy" -> privacyReturnPage
            "access" -> accessReturnPage
            "terms", "legal_privacy", "financial_notice" -> legalReturnPage
            else -> "settings"
        }
    })
    if (lock) AppLockSettingsSheet(onDismiss = { lock = false }, onChanged = {})
    if (backup) BackupRestoreSheet(onDismiss = { backup = false })
    when (page) {
        "privacy" -> PrivacyPage(scaffoldPadding, { page = privacyReturnPage },
            { accessReturnPage = "privacy"; page = "access" }, { page = "archive_files" })
        "archive_files" -> StatementArchivePrivacyPage(scaffoldPadding, { page = "privacy" })
        "terms" -> LegalInformationPage(scaffoldPadding, { page = legalReturnPage }, LegalNotice.TERMS)
        "legal_privacy" -> LegalInformationPage(scaffoldPadding, { page = legalReturnPage }, LegalNotice.PRIVACY)
        "financial_notice" -> LegalInformationPage(scaffoldPadding, { page = legalReturnPage }, LegalNotice.FINANCIAL)
        "access" -> MoneyAccessPage(scaffoldPadding, { page = accessReturnPage }, onHistoricalImportClick)
        "reminders" -> RemindersPage(scaffoldPadding, back)
        "appearance" -> ProfileAppearancePage(scaffoldPadding, back, themeMode, onThemeModeChange)
        "help" -> HelpPage(scaffoldPadding, back, onAdvancedClick,
            onMoneyAccess = { accessReturnPage = "help"; page = "access" },
            onPrivacy = { privacyReturnPage = "help"; page = "privacy" })
        "about" -> ProfileAboutPage(scaffoldPadding, back,
            privacyPolicy = { legalReturnPage = "about"; page = "legal_privacy" },
            terms = { legalReturnPage = "about"; page = "terms" },
            financialNotice = { legalReturnPage = "about"; page = "financial_notice" })
        else -> EverydayPage("Settings", scaffoldPadding, onBack) {
            item { Text(stringResource(R.string.emerald_settings_money), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold) }
            item {
                SettingsGroup {
                    SettingsCompactRow(Icons.Rounded.Message, "Historical SMS import", "Read older financial messages with permission", onClick = onHistoricalImportClick)
                    SettingsCompactRow(Icons.Rounded.School, stringResource(R.string.teach_settings),
                        stringResource(R.string.teach_settings_hint), onClick = onTeachMessageClick)
                    SettingsCompactRow(Icons.Rounded.Notifications, "Live notification access", "Manage Android access and approved sources") { accessReturnPage = "settings"; page = "access" }
                    SettingsCompactRow(Icons.Rounded.CalendarMonth, "Pay cycle and KES", "Manage salary schedule", onClick = onPayCycleClick)
                }
            }
            item { Text(stringResource(R.string.emerald_settings_display), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold) }
            item {
                SettingsGroup {
                    SettingsCompactRow(Icons.Rounded.Palette, "App theme", "Light or dark appearance") { page = "appearance" }
                    SettingsCompactRow(Icons.Rounded.Lock, "PIN and biometrics", "Manage app lock") { lock = true }
                }
            }
            item {
                val mask = balanceMaskState()
                ChoiceSwitch("Hide balances", "Hide amounts on supported money screens", mask.value) { mask.value = it }
            }
            item { Text(stringResource(R.string.emerald_settings_security), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold) }
            item {
                SettingsGroup {
                    SettingsCompactRow(Icons.Rounded.BarChart, "PDF and CSV reports", "Open local reporting and export", onClick = onReportsClick)
                    SettingsCompactRow(Icons.Rounded.Backup, "Encrypted backup", "Save or restore a private copy") { backup = true }
                }
            }
            item { Text("Automation", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold) }
            item {
                SettingsGroup {
                    SettingsCompactRow(Icons.Rounded.Tune, stringResource(R.string.profile_rules),
                        stringResource(R.string.profile_rules_hint), tone = "violet", onClick = onSmartRulesClick)
                    SettingsCompactRow(Icons.Rounded.Message, stringResource(R.string.profile_access),
                        stringResource(R.string.profile_access_hint), tone = "blue") {
                        accessReturnPage = "settings"
                        page = "access"
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsGroup(content: @Composable () -> Unit) {
    PesaCard(Modifier.fillMaxWidth()) { Column { content() } }
}

@Composable
private fun SettingsCompactRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    description: String,
    tone: String = "violet",
    onClick: () -> Unit
) {
    val night = MaterialTheme.colorScheme.background == com.kedevjimmy.pesatrack.ui.theme.PremiumVisualTokens.darkCanvas
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick)
        .heightIn(min = PesaDesignTokens.minimumTouchTarget)
        .padding(horizontal = PesaDesignTokens.cardContentPadding, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically) {
        IconBubble(icon,
            tint = MaterialTheme.colorScheme.onSecondaryContainer,
            background = MaterialTheme.colorScheme.secondaryContainer)
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Text(description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Icon(Icons.Rounded.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
