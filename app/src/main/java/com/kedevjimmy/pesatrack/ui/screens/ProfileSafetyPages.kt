package com.kedevjimmy.pesatrack.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Message
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.kedevjimmy.pesatrack.R
import com.kedevjimmy.pesatrack.planning.BackupReminders
import com.kedevjimmy.pesatrack.security.AppLockManager
import com.kedevjimmy.pesatrack.security.StrongBiometrics

private val LOCK_AGAIN = listOf(0L to R.string.pro_lock_now, 30_000L to R.string.pro_lock_30, 60_000L to R.string.pro_lock_60)

/** The askari stands guard while the lock is on, and sleeps while it is off. */
@Composable
internal fun AppLockPage(padding: PaddingValues, back: () -> Unit, open: (String) -> Unit) {
    val context = LocalContext.current
    val manager = remember(context) { AppLockManager(context) }
    var changed by remember { mutableIntStateOf(0) }
    val enabled = remember(changed) { manager.isEnabled() }
    var fingerprint by remember(changed) { mutableStateOf(manager.isBiometricUnlockEnabled()) }
    var grace by remember(changed) { mutableLongStateOf(manager.backgroundLockGraceMs()) }
    val available = remember(context) { StrongBiometrics.available(context) }
    var hidden by balanceMaskState()
    var editing by remember { mutableStateOf(false) }
    var timing by rememberSaveable { mutableStateOf(false) }
    if (editing) AppLockSettingsSheet(onDismiss = { editing = false; changed++ }, onChanged = { editing = false; changed++ })
    if (timing) AlertDialog(
        onDismissRequest = { timing = false },
        title = { Text(stringResource(R.string.pro_lock_again)) },
        text = {
            Column {
                LOCK_AGAIN.forEach { (value, label) ->
                    Row(Modifier.fillMaxWidth().clickable(role = Role.RadioButton) {
                        grace = value; manager.setBackgroundLockGraceMs(value); timing = false
                    }.heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(grace == value, onClick = null)
                        Text(stringResource(label), modifier = Modifier.padding(start = 8.dp))
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { timing = false }) { Text(stringResource(R.string.pro_close)) } }
    )
    val head = if (enabled) PlanPageHead(stringResource(R.string.pro_askari_is), stringResource(R.string.pro_on_duty),
            stringResource(if (fingerprint && available) R.string.pro_lock_both_on else R.string.pro_lock_pin_on))
        else PlanPageHead(stringResource(R.string.pro_askari_is), stringResource(R.string.pro_asleep), stringResource(R.string.pro_lock_wake))
    ProfilePage(stringResource(R.string.pro_lock), padding, back, head,
        action = if (enabled) null else stringResource(R.string.pro_set_pin), onAction = { editing = true },
        scene = { WaveScene(if (enabled) R.drawable.profile_gate else R.drawable.profile_gate_asleep, groundFrom = 106) }) {
        item {
            ProfileRows(
                ProfileItem(Icons.Rounded.Dialpad, stringResource(R.string.pro_pin), stringResource(R.string.pro_pin_line), { editing = true },
                    stringResource(if (enabled) R.string.pro_change else R.string.pro_set)),
                ProfileItem(Icons.Rounded.Fingerprint, stringResource(R.string.pro_fingerprint), stringResource(when {
                    !enabled -> R.string.pro_fingerprint_needs_pin
                    !available -> R.string.pro_fingerprint_missing
                    else -> R.string.pro_fingerprint_line
                }), checked = fingerprint && enabled && available, enabled = enabled && available,
                    onToggle = { fingerprint = it; manager.setBiometricUnlockEnabled(it) }),
                ProfileItem(Icons.Rounded.LockClock, stringResource(R.string.pro_lock_again), stringResource(R.string.pro_lock_again_line),
                    { timing = true }, stringResource(LOCK_AGAIN.firstOrNull { it.first == grace }?.second ?: R.string.pro_lock_60), enabled = enabled),
                ProfileItem(Icons.Rounded.VisibilityOff, stringResource(R.string.pro_hide), stringResource(R.string.pro_hide_line),
                    checked = hidden, onToggle = { hidden = it })
            )
        }
        if (enabled) item {
            SoftCard {
                Image(painterResource(R.drawable.profile_askari_asleep), null, Modifier.size(84.dp, 72.dp), contentScale = ContentScale.Fit)
                CardWords(stringResource(R.string.pro_if_off), stringResource(R.string.pro_if_off_line))
            }
        }
        item {
            ProfileRows(
                ProfileItem(Icons.Rounded.CloudUpload, stringResource(R.string.pro_backup), stringResource(R.string.pro_backup_own_password), { open("backup") }),
                ProfileItem(Icons.AutoMirrored.Rounded.Message, stringResource(R.string.pro_messages), stringResource(R.string.pro_messages_choose), { open("access") }),
                ProfileItem(Icons.Rounded.VerifiedUser, stringResource(R.string.pro_privacy), stringResource(R.string.pro_privacy_line), { open("privacy") })
            )
        }
    }
}

/** The granary: a saved copy is grain put away. The saving and restoring steps are unchanged. */
@Composable
internal fun BackupHomePage(padding: PaddingValues, back: () -> Unit) {
    val context = LocalContext.current
    var changed by remember { mutableIntStateOf(0) }
    val savedAt = remember(changed) { BackupReminders.lastVerifiedAt(context) }
    var monthly by remember { mutableStateOf(BackupReminders.enabled(context)) }
    var start by rememberSaveable { mutableStateOf<BackupPage?>(null) }
    start?.let { BackupRestoreSheet(onDismiss = { start = null; changed++ }, start = it) }
    val ask = rememberAlertPermission()
    val days = savedAt?.let { (planDay(System.currentTimeMillis()) - planDay(it)).toInt().coerceAtLeast(0) }
    val head = if (savedAt == null || days == null) PlanPageHead(stringResource(R.string.pro_granary_is), stringResource(R.string.pro_empty),
            stringResource(R.string.pro_granary_empty_line))
        else PlanPageHead(stringResource(R.string.pro_last_stored), planDate(savedAt, "d MMMM"), stringResource(R.string.pro_stored_line,
            if (days == 0) stringResource(R.string.pro_today) else pluralStringResource(R.plurals.pro_days_ago, days, days)))
    ProfilePage(stringResource(R.string.pro_backup), padding, back, head, stringResource(R.string.pro_fill_granary), { start = BackupPage.CREATE },
        scene = { WaveScene(if (savedAt == null) R.drawable.profile_store_empty else R.drawable.profile_store) }) {
        item {
            ProfileRows(
                ProfileItem(Icons.Rounded.CloudUpload, stringResource(R.string.pro_save_copy), stringResource(R.string.pro_save_copy_line), { start = BackupPage.CREATE }),
                ProfileItem(Icons.Rounded.SettingsBackupRestore, stringResource(R.string.pro_bring_back), stringResource(R.string.pro_bring_back_line), { start = BackupPage.RESTORE }),
                ProfileItem(Icons.Rounded.Notifications, stringResource(R.string.pro_monthly), stringResource(R.string.pro_monthly_line),
                    checked = monthly, onToggle = { monthly = it; BackupReminders.setEnabled(context, it); if (it) ask() })
            )
        }
        item { ProfileHint(stringResource(R.string.pro_password_care)) }
        item { SwahiliSaying(R.string.saying_backup, R.string.saying_backup_meaning) }
    }
}
