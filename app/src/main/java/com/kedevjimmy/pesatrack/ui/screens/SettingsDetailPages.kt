package com.kedevjimmy.pesatrack.ui.screens

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Message
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import com.kedevjimmy.pesatrack.R
import com.kedevjimmy.pesatrack.data.local.LedgerUpdateBus
import com.kedevjimmy.pesatrack.data.local.MessagePayments
import com.kedevjimmy.pesatrack.data.local.SmsAccessConsentStore
import com.kedevjimmy.pesatrack.data.local.readMessagePayments
import com.kedevjimmy.pesatrack.domain.rules.PhoneAlertPolicy
import com.kedevjimmy.pesatrack.domain.rules.PhoneAlertType
import com.kedevjimmy.pesatrack.domain.rules.ReviewReminderPolicy
import com.kedevjimmy.pesatrack.domain.rules.SmartNoticeKind
import com.kedevjimmy.pesatrack.ingestion.NotificationSourceTrustStore
import com.kedevjimmy.pesatrack.planning.BackupReminders
import com.kedevjimmy.pesatrack.planning.BillSchedules
import com.kedevjimmy.pesatrack.planning.HomeBalanceReviewNotification
import com.kedevjimmy.pesatrack.planning.PhoneNotificationPreview
import com.kedevjimmy.pesatrack.planning.PlanningReminders
import com.kedevjimmy.pesatrack.planning.ReviewAttentionReminders
import com.kedevjimmy.pesatrack.planning.SmartNoticeCoordinator
import com.kedevjimmy.pesatrack.planning.SmartNoticePreferences
import com.kedevjimmy.pesatrack.salary.SalaryReminders
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** A plain page inside Profile: a title and a list. */
@Composable
internal fun EverydayPage(title: String, padding: PaddingValues, onBack: () -> Unit, content: LazyListScope.() -> Unit) =
    ProfilePage(title, padding, onBack, content = content)

internal fun appInfoIntent(context: Context): Intent =
    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + context.packageName))

/** Some phones refuse a settings page; say so instead of closing the app. */
internal fun openPhoneSetting(context: Context, intent: Intent): Boolean = try {
    context.startActivity(intent)
    true
} catch (_: ActivityNotFoundException) {
    false
} catch (_: SecurityException) {
    false
}

/** What stays on this phone. The app goes online only to fetch its own updates from GitHub. */
@Composable
internal fun PrivacyPage(padding: PaddingValues, back: () -> Unit, open: (String) -> Unit) {
    val context = LocalContext.current
    var details by rememberSaveable { mutableStateOf(false) }
    var refused by remember { mutableStateOf(false) }
    ProfilePage(stringResource(R.string.pro_privacy), padding, back,
        PlanPageHead(stringResource(R.string.prv_leaves), stringResource(R.string.prv_nothing), stringResource(R.string.prv_line)),
        scene = { WaveScene(R.drawable.profile_pot) }) {
        item {
            ProfileRows(
                ProfileItem(Icons.AutoMirrored.Rounded.Message, stringResource(R.string.prv_messages), stringResource(R.string.prv_messages_line), { open("access") }),
                ProfileItem(Icons.Rounded.Description, stringResource(R.string.prv_statements), stringResource(R.string.prv_statements_line), { open("archive") }),
                ProfileItem(Icons.Rounded.PhoneAndroid, stringResource(R.string.prv_permissions), stringResource(R.string.prv_permissions_line),
                    { refused = !openPhoneSetting(context, appInfoIntent(context)) }),
                ProfileItem(Icons.Rounded.SaveAlt, stringResource(R.string.prv_files), stringResource(R.string.prv_files_line), { open("backup") })
            )
            if (refused) Text(stringResource(R.string.pro_setting_refused), color = MaterialTheme.colorScheme.error)
        }
        item { SwahiliSaying(R.string.saying_secret, R.string.saying_secret_meaning) }
        item {
            ProfileRows(
                ProfileItem(null, stringResource(R.string.prv_policy), "", { open("policy") }),
                ProfileItem(null, stringResource(R.string.prv_terms), "", { open("terms") }),
                ProfileItem(null, stringResource(if (details) R.string.prv_less else R.string.prv_more), "", { details = !details })
            )
        }
        if (details) item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(R.string.prv_detail_choice, R.string.prv_detail_lookup, R.string.prv_detail_voice, R.string.prv_detail_backup).forEach {
                    Text(stringResource(it), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}

/** What PesaTrack reads, and how to stop it. */
@Composable
internal fun MoneyAccessPage(padding: PaddingValues, back: () -> Unit, history: () -> Unit, check: () -> Unit, learnt: () -> Unit) {
    val context = LocalContext.current
    val revision by LedgerUpdateBus.state.collectAsState()
    val returns = returnsToPage()
    var changed by remember { mutableIntStateOf(0) }
    var sources by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<Int?>(null) }
    var details by rememberSaveable { mutableStateOf(false) }
    val sms = remember(changed, returns) { SmsAccessConsentStore.canRead(context) }
    val alerts = remember(changed, returns) { bankAlertsAllowed(context) }
    val approved = remember(changed, returns) {
        val trust = NotificationSourceTrustStore(context)
        trust.observedSources().count { trust.isApproved(it.packageName) }
    }
    var brought by remember { mutableStateOf<MessagePayments?>(null) }
    LaunchedEffect(revision.revision) {
        brought = try {
            withContext(Dispatchers.IO) { readMessagePayments(context) }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            null
        }
    }
    if (sources) NotificationSourceApprovalSheet { sources = false; changed++ }
    val count = brought?.count ?: 0
    val head = if (count == 0) PlanPageHead("", "", stringResource(R.string.msg_none))
        else PlanPageHead(stringResource(R.string.msg_brought), pluralStringResource(R.plurals.msg_payments, count, count),
            brought?.latestMs?.let { stringResource(R.string.msg_last, planDate(it, "d MMMM, h:mm a")) }.orEmpty())
    ProfilePage(stringResource(R.string.pro_messages), padding, back, head, scene = { WaveScene(R.drawable.profile_messenger) }) {
        item {
            PlanPageHeading(stringResource(R.string.msg_reads))
            val on = stringResource(R.string.pro_on)
            val off = stringResource(R.string.pro_off)
            ProfileRows(
                ProfileItem(Icons.AutoMirrored.Rounded.Message, stringResource(R.string.msg_older), stringResource(R.string.msg_older_line), history,
                    if (sms) on else off, good = sms),
                ProfileItem(Icons.Rounded.Check, stringResource(R.string.check_title), stringResource(R.string.check_row_line), check),
                ProfileItem(Icons.Rounded.School, stringResource(R.string.learnt_title), stringResource(R.string.learnt_row_line), learnt),
                ProfileItem(Icons.Rounded.Notifications, stringResource(R.string.msg_alerts), stringResource(R.string.msg_alerts_line),
                    { if (!openPhoneSetting(context, smartNotificationAccessIntent(context))) message = R.string.pro_setting_refused }, if (alerts) on else off, good = alerts),
                ProfileItem(Icons.Rounded.Apps, stringResource(R.string.msg_senders), if (approved == 0) stringResource(R.string.msg_senders_none)
                    else pluralStringResource(R.plurals.approved_money_apps, approved, approved), { sources = true })
            )
        }
        item {
            SoftCard {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    listOf(R.string.msg_tick_money, R.string.msg_tick_chats, R.string.msg_tick_phone).forEach {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Check, null, Modifier.size(20.dp), tint = planGood())
                            Text(stringResource(it), color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }
        item { SwahiliSaying(R.string.saying_messenger, R.string.saying_messenger_meaning) }
        item {
            message?.let { Text(stringResource(it), color = MaterialTheme.colorScheme.onSurface) }
            TextButton({
                val smsSaved = SmsAccessConsentStore.setAccepted(context, false)
                val appsSaved = NotificationSourceTrustStore(context).revokeAll()
                changed++
                message = if (smsSaved && appsSaved) R.string.msg_stopped else R.string.msg_not_stopped
            }, Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text(stringResource(R.string.msg_stop), color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold) }
        }
        item {
            ProfileRows(
                ProfileItem(null, stringResource(R.string.msg_android), "", { if (!openPhoneSetting(context, appInfoIntent(context))) message = R.string.pro_setting_refused }),
                ProfileItem(null, stringResource(if (details) R.string.prv_less else R.string.msg_blocked), "", { details = !details })
            )
            if (details) Text(stringResource(R.string.msg_blocked_help), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

private data class NextBill(val name: String, val dueMs: Long)

/** The jogoo crows for each reminder that is on. Every choice stays saved when phone alerts are off. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun RemindersPage(padding: PaddingValues, back: () -> Unit) {
    val context = LocalContext.current
    val returns = returnsToPage()
    var changed by remember { mutableIntStateOf(0) }
    val bills = remember { BillSchedules(context) }
    val smart = remember { SmartNoticePreferences(context) }
    val allowed = remember(changed, returns) { NotificationManagerCompat.from(context).areNotificationsEnabled() }
    val ask = rememberAlertPermission { changed++ }
    val lead = remember(changed) { bills.globalReminderLeadDays() }
    val billOn = remember(changed) { bills.remindersEnabled() }
    val mode = remember(changed) { smart.mode() }
    val resting = remember(changed) { smart.snoozeUntil() > System.currentTimeMillis() }
    val count = remember(changed) { remindersOn(context) }
    var testing by rememberSaveable { mutableStateOf(false) }
    var message by remember { mutableStateOf<Int?>(null) }
    var next by remember { mutableStateOf<NextBill?>(null) }
    LaunchedEffect(billOn) {
        next = if (!billOn) null else try {
            withContext(Dispatchers.IO) {
                bills.upcomingThisMonth().filter { it.reminders && (it.nextDueEpochMs ?: 0L) >= System.currentTimeMillis() }
                    .minByOrNull { it.nextDueEpochMs ?: Long.MAX_VALUE }?.let { NextBill(it.rule.name.ifBlank { it.rule.counterpartyContains }, it.nextDueEpochMs ?: 0L) }
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            null
        }
    }
    val notificationSettings = {
        openPhoneSetting(context, Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName))
    }
    fun item(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, line: String, on: Boolean, asks: Boolean = true, save: (Boolean) -> Unit) =
        ProfileItem(icon, title, line, checked = on, onToggle = { save(it); changed++; if (it && asks) ask() })
    val upcoming = next
    val head = PlanPageHead(stringResource(R.string.rem_crows), if (count == 0) stringResource(R.string.rem_nothing) else pluralStringResource(R.plurals.rem_things, count, count),
        when {
            !allowed -> stringResource(R.string.rem_blocked_head)
            upcoming != null -> stringResource(R.string.rem_next, upcoming.name, planDate(upcoming.dueMs, "EEE d MMMM"))
            else -> stringResource(R.string.rem_line)
        })
    ProfilePage(stringResource(R.string.pro_reminders_title), padding, back, head,
        scene = { WaveScene(R.drawable.profile_dawn, wide = true) { if (count > 0 && allowed) JogooSays() } }) {
        if (!allowed) item {
            SoftCard(onClick = { notificationSettings() }) {
                Icon(Icons.Rounded.NotificationsOff, null, tint = MaterialTheme.colorScheme.primary)
                CardWords(stringResource(R.string.rem_blocked), stringResource(R.string.rem_blocked_line))
                Icon(Icons.Rounded.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        item {
            PlanPageHeading(stringResource(R.string.rem_wake))
            ProfileRows(
                item(Icons.Rounded.Description, stringResource(R.string.rem_bills), pluralStringResource(R.plurals.rem_bills_line, lead, lead), billOn) {
                    bills.setGlobalReminderLeadDays(lead, it) },
                item(Icons.Rounded.Payments, stringResource(R.string.rem_salary), stringResource(R.string.rem_salary_line), remember(changed) { salaryChecksOn(context) }) {
                    SalaryReminders.setEnabled(context, it) },
                item(Icons.Rounded.PieChart, stringResource(R.string.rem_budgets), stringResource(R.string.rem_budgets_line), remember(changed) { PlanningReminders.enabled(context, "budgets") }) {
                    PlanningReminders.setEnabled(context, "budgets", it) },
                item(Icons.Rounded.Savings, stringResource(R.string.rem_goals), stringResource(R.string.rem_goals_line), remember(changed) { PlanningReminders.enabled(context, "goals") }) {
                    PlanningReminders.setEnabled(context, "goals", it) },
                item(Icons.Rounded.CloudUpload, stringResource(R.string.pro_backup), stringResource(R.string.rem_backup_line), remember(changed) { BackupReminders.enabled(context) }) {
                    BackupReminders.setEnabled(context, it) }
            )
        }
        item {
            PlanPageHeading(stringResource(R.string.rem_questions))
            ProfileRows(
                item(Icons.Rounded.RateReview, stringResource(R.string.rem_review), stringResource(R.string.rem_review_line), remember(changed) { ReviewAttentionReminders.enabled(context) }) {
                    ReviewAttentionReminders.setEnabled(context, it) },
                item(Icons.Rounded.Groups, stringResource(R.string.rem_owe), stringResource(R.string.rem_owe_line), remember(changed) { smart.enabled(SmartNoticeKind.PAYMENT) }) {
                    SmartNoticeCoordinator.setEnabled(context, SmartNoticeKind.PAYMENT, it) },
                item(Icons.Rounded.AccountBalanceWallet, stringResource(R.string.rem_accounts), stringResource(R.string.rem_accounts_line), remember(changed) { smart.enabled(SmartNoticeKind.ACCOUNT) }) {
                    SmartNoticeCoordinator.setEnabled(context, SmartNoticeKind.ACCOUNT, it) },
                item(Icons.Rounded.TipsAndUpdates, stringResource(R.string.rem_tips), stringResource(R.string.rem_tips_line), remember(changed) { smart.enabled(SmartNoticeKind.DISCOVERY) }, asks = false) {
                    SmartNoticeCoordinator.setEnabled(context, SmartNoticeKind.DISCOVERY, it) }
            )
        }
        item {
            SoftCard {
                Icon(Icons.Rounded.Bedtime, null, tint = MaterialTheme.colorScheme.primary)
                CardWords(stringResource(R.string.rem_quiet), stringResource(R.string.rem_quiet_line))
            }
        }
        item {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalButton({ testing = !testing }) { Text(stringResource(R.string.rem_try)) }
                FilledTonalButton({
                    smart.snooze(if (resting) 0 else System.currentTimeMillis() + ReviewReminderPolicy.DAY_MS)
                    SmartNoticeCoordinator.cancel(context)
                    if (!resting) HomeBalanceReviewNotification.cancel(context)
                    message = if (resting) R.string.rem_awake else R.string.rem_resting
                    changed++
                }) { Text(stringResource(if (resting) R.string.rem_wake_up else R.string.rem_rest)) }
            }
            message?.let { Text(stringResource(it), color = MaterialTheme.colorScheme.onSurface) }
        }
        if (testing) item { TestAlert(allowed, ask, { notificationSettings() }) }
        item {
            val colors = MaterialTheme.colorScheme
            PlanPageHeading(stringResource(R.string.rem_when))
            Text(stringResource(R.string.rem_before_bill), Modifier.padding(bottom = 6.dp), color = colors.onSurface, style = MaterialTheme.typography.titleSmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(1, 3, 7).forEach { days ->
                    FilterChip(lead == days, { bills.setGlobalReminderLeadDays(days, billOn); changed++ },
                        { Text(pluralStringResource(R.plurals.bill_reminder_days, days, days)) }, Modifier.heightIn(min = 48.dp), enabled = billOn)
                }
            }
            Text(stringResource(R.string.rem_how), Modifier.padding(top = 12.dp, bottom = 6.dp), color = colors.onSurface, style = MaterialTheme.typography.titleSmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("banner" to R.string.rem_banner, "quiet" to R.string.rem_summary, "off" to R.string.pro_off).forEach { (value, label) ->
                    FilterChip(mode == value, {
                        smart.setMode(value)
                        SmartNoticeCoordinator.cancel(context)
                        if (value == "off") HomeBalanceReviewNotification.cancel(context)
                        ReviewAttentionReminders.schedule(context)
                        changed++
                    }, { Text(stringResource(label)) }, Modifier.heightIn(min = 48.dp))
                }
            }
            Text(stringResource(R.string.rem_how_line), color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
            TextButton({ smart.resetDiscovery(); message = R.string.rem_tip_again_done }) { Text(stringResource(R.string.rem_tip_again)) }
        }
    }
}

/** A sample alert, now or later. It never touches money records. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TestAlert(allowed: Boolean, ask: () -> Unit, openSettings: () -> Unit) {
    val context = LocalContext.current
    var type by remember { mutableStateOf(PhoneAlertType.BILL) }
    var delay by remember { mutableIntStateOf(PhoneAlertPolicy.defaultPreviewDelayMinutes) }
    var status by remember { mutableStateOf<Int?>(null) }
    val scheme = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.rem_test_line), color = scheme.onSurfaceVariant)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PhoneAlertType.entries.forEach { FilterChip(type == it, { type = it }, { Text(it.label) }, Modifier.heightIn(min = 48.dp)) }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PhoneAlertPolicy.previewDelaysMinutes.sorted().forEach { minutes ->
                FilterChip(delay == minutes, { delay = minutes }, { Text(if (minutes == 0) stringResource(R.string.rem_now) else stringResource(R.string.rem_minutes, minutes)) },
                    Modifier.heightIn(min = 48.dp))
            }
        }
        Button({
            status = if (!allowed) {
                ask()
                R.string.rem_test_allow
            } else if (!PhoneNotificationPreview.send(context, type, delay)) R.string.rem_test_failed
            else if (delay == 0) R.string.rem_test_sent else R.string.rem_test_later
        }, Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text(stringResource(R.string.rem_test_send)) }
        status?.let { Text(stringResource(it), color = scheme.onSurface) }
        Text(stringResource(R.string.rem_test_redmi), color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
        TextButton(openSettings) { Text(stringResource(R.string.rem_open_settings)) }
    }
}
