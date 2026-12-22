package com.kedevjimmy.pesatrack.ui.screens

import com.kedevjimmy.pesatrack.R
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kedevjimmy.pesatrack.ui.theme.PesaDesignTokens

internal data class PhaseFourProfileActions(
    val habits: ProfileMoneyHabitsPresentation?,
    val accounts: (() -> Unit)?,
    val onHabits: () -> Unit
)

internal val LocalPhaseFourProfile = compositionLocalOf<PhaseFourProfileActions?> { null }

@Composable
internal fun ProfileMoneyWorkspace(
    statements: () -> Unit, imports: () -> Unit,
    reports: () -> Unit, payCycle: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        LocalPhaseFourProfile.current?.let { actions ->
            actions.habits?.let { ProfileNairobiWellnessFeature(it, actions.onHabits) }
                ?: Text(stringResource(R.string.phase4_habits_loading), style = MaterialTheme.typography.bodyMedium)
        }
        Text("Money tools", style = MaterialTheme.typography.titleLarge,
            color = colors.onBackground, fontWeight = FontWeight.Bold)
        Surface(
            color = colors.surface, shape = RoundedCornerShape(PesaDesignTokens.innerRadius)
        ) {
            Column {
                ProfileWorkspaceRow("Statements", "Your imported statements",
                    Icons.Outlined.Description, statements)
                HorizontalDivider(color = colors.outlineVariant.copy(alpha = PesaDesignTokens.faintDividerAlpha))
                ProfileWorkspaceRow("Import statements", "PDF, CSV and financial records",
                    Icons.Outlined.FileDownload, imports)
                HorizontalDivider(color = colors.outlineVariant.copy(alpha = PesaDesignTokens.faintDividerAlpha))
                LocalPhaseFourProfile.current?.accounts?.let { accounts ->
                    ProfileWorkspaceRow("Accounts", "Recorded wallets and balances", Icons.Outlined.AccountBalanceWallet, accounts)
                    HorizontalDivider(color = colors.outlineVariant.copy(alpha = PesaDesignTokens.faintDividerAlpha))
                }
                ProfileWorkspaceRow("Reports", "Spending and money insights",
                    Icons.Outlined.BarChart, reports)
                HorizontalDivider(color = colors.outlineVariant.copy(alpha = PesaDesignTokens.faintDividerAlpha))
                ProfileWorkspaceRow("Pay cycle", "Salary dates and pay history",
                    Icons.Outlined.CalendarMonth, payCycle)
            }
        }
    }
}

@Composable
internal fun ProfileSettingsEntry(onSettings: () -> Unit, security: () -> Unit,
    backup: () -> Unit, appearance: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val lastBackup = com.kedevjimmy.pesatrack.planning.BackupReminders.lastVerifiedAt(context)
    val lock = androidx.compose.runtime.remember(context) {
        com.kedevjimmy.pesatrack.security.AppLockManager(context).isEnabled()
    }
    val colors = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Preferences", style = MaterialTheme.typography.titleLarge,
            color = colors.onBackground, fontWeight = FontWeight.Bold)
        Surface(
            color = colors.surface, shape = RoundedCornerShape(PesaDesignTokens.innerRadius)
        ) {
            Column {
                ProfileWorkspaceRow("App lock & security", if (lock) "Enabled" else "Off",
                    Icons.Outlined.Lock, security)
                HorizontalDivider(color = colors.outlineVariant, modifier = Modifier.padding(start = 64.dp))
                ProfileWorkspaceRow("Backup & restore",
                    evidenceTime(lastBackup)?.let { "Last verified · " + it } ?: "No verified backup recorded",
                    Icons.Outlined.SettingsBackupRestore, backup)
                HorizontalDivider(color = colors.outlineVariant, modifier = Modifier.padding(start = 64.dp))
                ProfileWorkspaceRow("Appearance", if (colors.background == com.kedevjimmy.pesatrack.ui.theme.PremiumVisualTokens.darkCanvas) "Dark" else com.kedevjimmy.pesatrack.ui.theme.AppColorThemes.selected.label,
                    Icons.Outlined.Palette, appearance)
                HorizontalDivider(color = colors.outlineVariant, modifier = Modifier.padding(start = 64.dp))
                ProfileWorkspaceRow(stringResource(R.string.profile_more), stringResource(R.string.profile_more_hint), Icons.Outlined.Settings, onSettings)
            }
        }
    }
}

@Composable
private fun ProfileWorkspaceRow(
    name: String, subtitle: String, icon: ImageVector, onClick: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick)
            .heightIn(min = PesaDesignTokens.minimumTouchTarget)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        SecondaryTile(icon)
        Column(Modifier.weight(1f)) {
            Text(name, color = colors.onSurface, style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold)
            if (subtitle.isNotBlank()) Text(subtitle, color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
        }
        Icon(Icons.Rounded.ChevronRight, contentDescription = null,
            tint = colors.primary, modifier = Modifier.size(20.dp))
    }
}

private data class SettingsDestination(
    val name: String, val hint: String, val icon: ImageVector, val route: String
)

@Composable
internal fun ProfileSettingsHub(
    padding: PaddingValues, back: () -> Unit, onDestination: (String) -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val moneyAccess = listOf(
        SettingsDestination("Historical SMS and live updates", "Separate Android permissions and approved sources", Icons.Rounded.Message, "access"),
        SettingsDestination("Notifications", "Bills, budgets and reminders", Icons.Rounded.NotificationsNone, "notifications"),
        SettingsDestination(stringResource(R.string.profile_sort), "Message rules and access", Icons.Rounded.Tune, "legacy")
    )
    val protection = listOf(
        SettingsDestination("PIN and biometrics", "Manage app lock", Icons.Rounded.Lock, "security"),
        SettingsDestination("Encrypted backup", "Save or restore a private copy", Icons.Rounded.Backup, "backup"),
        SettingsDestination("Reports and exports", "Local PDF and CSV reports", Icons.Rounded.BarChart, "reports"),
        SettingsDestination("Privacy & data", "Permissions and data control", Icons.Rounded.Shield, "privacy")
    )
    val preferences = listOf(
        SettingsDestination("Pay cycle", "Salary schedule and currency (KES)", Icons.Rounded.CalendarMonth, "pay-cycle"),
        SettingsDestination("App theme", "Light or dark appearance", Icons.Rounded.Palette, "appearance")
    )
    val tools = listOf(
        SettingsDestination("Help & support", "Find answers",
            Icons.Rounded.HelpOutline, "support"),
        SettingsDestination("Advanced troubleshooting", "App diagnostics",
            Icons.Rounded.Build, "advanced"),
        SettingsDestination("Terms of service", "Your agreement",
            Icons.Rounded.Description, "terms"),
        SettingsDestination("About PesaTrack", "App information",
            Icons.Rounded.Info, "about")
    )
    LazyColumn(
        Modifier.fillMaxSize().padding(padding),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(PesaDesignTokens.sectionGap)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = back) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                }
                Text("Settings", style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold, color = colors.onBackground)
            }
        }
        item { SettingsSection(stringResource(R.string.emerald_settings_money), moneyAccess, onDestination) }
        item { SettingsSection(stringResource(R.string.emerald_settings_display), preferences, onDestination) }
        item { SettingsSection(stringResource(R.string.emerald_settings_security), protection, onDestination) }
        item {
            val mask = balanceMaskState()
            ChoiceSwitch("Hide balances", "Hide amounts on supported money screens", mask.value) { mask.value = it }
        }
        item { SettingsSection("Support & tools", tools, onDestination) }
        item { Surface(shape = MaterialTheme.shapes.medium, color = colors.secondaryContainer) {
            Text(stringResource(R.string.emerald_settings_local), Modifier.padding(PesaDesignTokens.cardContentPadding), color = colors.onSecondaryContainer)
        } }
    }
}

@Composable
private fun SettingsSection(
    title: String, entries: List<SettingsDestination>, onDestination: (String) -> Unit
) {
    val colors = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(title, style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.ExtraBold, color = colors.onSurface)
        Surface(
            shape = RoundedCornerShape(PesaDesignTokens.cardRadius),
            color = colors.surface, border = androidx.compose.foundation.BorderStroke(PesaDesignTokens.cardOutlineWidth, colors.outlineVariant)
        ) {
            Column {
                entries.forEachIndexed { index, item ->
                    if (index > 0) HorizontalDivider(
                        color = colors.outlineVariant.copy(alpha = PesaDesignTokens.faintDividerAlpha)
                    )
                    ProfileWorkspaceRow(item.name, item.hint, item.icon) {
                        onDestination(item.route)
                    }
                }
            }
        }
    }
}
