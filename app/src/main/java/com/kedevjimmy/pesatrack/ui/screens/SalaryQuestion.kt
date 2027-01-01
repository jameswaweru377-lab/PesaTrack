package com.kedevjimmy.pesatrack.ui.screens

import android.text.format.DateFormat
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kedevjimmy.pesatrack.R
import com.kedevjimmy.pesatrack.data.local.*
import com.kedevjimmy.pesatrack.domain.model.*
import com.kedevjimmy.pesatrack.domain.rules.LedgerClock
import com.kedevjimmy.pesatrack.salary.SalaryReminders
import com.kedevjimmy.pesatrack.ui.theme.PesaDesignTokens
import java.util.Calendar
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Money the person says has come in. [amountMinor] is everything received and already includes [extra]. */
internal data class SalaryAnswer(val amountMinor: Long, val atMs: Long, val extra: SalaryExtra?)

private data class SalaryQuestionFacts(val accountName: String?, val receipts: List<SalaryReceipt>, val found: SalaryHistoryCandidate?)

/** Payments from the employer in the last three months that nobody has marked as salary, newest first. */
internal fun unmarkedSalaries(context: android.content.Context, rule: SmartRule, receipts: List<SalaryReceipt>): List<SalaryHistoryCandidate> {
    val hidden = receipts.map { it.transactionId }.toSet() + SalaryReceiptRepository(context).removedReceiptIds()
    return TransactionStore.get(context).salaryHistoryCandidates(
        payerQuery = rule.counterpartyExact.ifBlank { rule.counterpartyContains.ifBlank { rule.displayLabel ?: rule.name } },
        sinceEpochMs = Calendar.getInstance(LedgerClock.zone).apply { add(Calendar.MONTH, -3) }.timeInMillis,
        accountId = rule.accountId, limit = 100).filterNot { it.transactionId in hidden }
}

/** "Has your salary come?" on Home and on the Salary page. [onClose] says whether a salary was recorded. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SalaryQuestionSheet(rule: SmartRule, onClose: (Boolean) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val repository = remember { SalaryReceiptRepository(context) }
    var facts by remember { mutableStateOf<SalaryQuestionFacts?>(null) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val failed = stringResource(R.string.salary_save_failed)
    val check = stringResource(R.string.salary_check_entry)
    val already = stringResource(R.string.salary_already)
    LaunchedEffect(rule.id) {
        facts = try {
            withContext(Dispatchers.IO) {
                val receipts = repository.receipts(rule.id)
                val recent = System.currentTimeMillis() - TimeUnit.DAYS.toMillis(14)
                SalaryQuestionFacts(AccountStore.get(context).listAccounts().firstOrNull { it.id == rule.accountId }?.name, receipts,
                    unmarkedSalaries(context, rule, receipts).firstOrNull {
                        // Near a salary already recorded it is more likely extra money, and must not start a new pay cycle.
                        it.occurredAtEpochMs >= recent && receipts.near(it.occurredAtEpochMs) == null
                    })
            }
        } catch (cancelled: CancellationException) { throw cancelled
        } catch (_: Exception) { error = failed; SalaryQuestionFacts(null, emptyList(), null) }
    }
    fun save(work: () -> Boolean) {
        if (busy) return
        busy = true; error = null
        scope.launch {
            try {
                if (withContext(Dispatchers.IO) { work() }) {
                    withContext(Dispatchers.IO) { SalaryReminders.receiptRecorded(context) }
                    onClose(true)
                } else error = already
            } catch (cancelled: CancellationException) { throw cancelled
            } catch (invalid: IllegalArgumentException) { error = UserFacingError.message(invalid, check)
            } catch (_: Exception) {
                android.util.Log.e("PesaTrackSalary", "Could not record salary")
                error = failed
            } finally { busy = false }
        }
    }
    ModalBottomSheet({ if (!busy) onClose(false) }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.background) {
        val known = facts
        if (known == null) LinearProgressIndicator(Modifier.fillMaxWidth().padding(24.dp))
        else SalaryQuestion(rule, known.accountName, known.receipts, known.found, busy, error,
            onUse = { found -> save {
                require(TransactionStore.get(context).applyRuleToTransaction(found.transactionId, rule)) { "This payment could not be updated." }
                PayCycleStore.get(context).confirmNewCycle(found.transactionId)
                true
            } },
            onYes = { answer -> save { repository.recordManualSalary(answer.amountMinor, answer.atMs, rule, answer.extra) } },
            onNotYet = { SalaryReminders.defer(context); onClose(false) })
    }
}

@Composable
internal fun SalaryQuestion(
    rule: SmartRule, accountName: String?, receipts: List<SalaryReceipt>, found: SalaryHistoryCandidate?, busy: Boolean, error: String?,
    onUse: (SalaryHistoryCandidate) -> Unit, onYes: (SalaryAnswer) -> Unit, onNotYet: () -> Unit, nowMs: Long = System.currentTimeMillis()
) {
    val scheme = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    val usual = rule.plannedAmountMinor?.takeIf { it > 0L }
    var atMs by rememberSaveable { mutableStateOf(nowMs) }
    var typed by rememberSaveable { mutableStateOf<String?>(null) }
    var kind by rememberSaveable { mutableStateOf<SalaryExtraKind?>(null) }
    var extraText by rememberSaveable { mutableStateOf("") }
    var problem by remember { mutableStateOf<Int?>(null) }
    // This payday already has its salary, so more money near it is extra and starts nothing.
    val paid = receipts.near(atMs)
    val changed = typed
    val base = if (changed != null) parseSalaryAmount(changed) else usual.takeIf { paid == null }
    val extra = if (paid != null || kind == null) 0L else parseSalaryAmount(extraText)
    val total = if (base == null || extra == null) null else CheckedMoney.orNull { CheckedMoney.add(base, extra) }
    Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 24.dp).testTag("salary-question"),
        verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Column {
            Text(stringResource(if (paid == null) R.string.salary_ask else R.string.salary_more_money), Modifier.semantics { heading() },
                color = scheme.onSurface, style = type.headlineSmall, fontWeight = FontWeight.Bold)
            Text(when {
                paid != null -> stringResource(R.string.salary_near, planDate(paid.receivedAtEpochMs, "d MMMM"))
                accountName == null -> rule.displayLabel ?: rule.name
                else -> stringResource(R.string.salary_from_to, rule.displayLabel ?: rule.name, accountName)
            }, Modifier.padding(top = 3.dp), color = scheme.onSurfaceVariant, style = type.bodyMedium)
        }
        if (found != null) Surface(color = scheme.surfaceVariant, shape = MaterialTheme.shapes.large) {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.salary_found, KesMoneyFormat.amount(found.amountMinor), planDate(found.occurredAtEpochMs, "EEE d MMMM")),
                    color = scheme.onSurface, style = type.bodyLarge)
                Button({ onUse(found) }, Modifier.fillMaxWidth().heightIn(min = PesaDesignTokens.minimumTouchTarget), !busy, MaterialTheme.shapes.medium) {
                    Text(stringResource(R.string.salary_found_yes), fontWeight = FontWeight.Bold)
                }
            }
        }
        if (changed == null && usual != null && paid == null) Surface(color = scheme.surfaceVariant, shape = MaterialTheme.shapes.large) {
            Row(Modifier.fillMaxWidth().padding(start = 16.dp, top = 12.dp, bottom = 12.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.salary_your_usual), color = scheme.onSurfaceVariant, style = type.bodySmall)
                    Text(KesMoneyFormat.amount(usual), color = scheme.onSurface, style = type.headlineMedium, fontWeight = FontWeight.ExtraBold)
                }
                TextButton({ typed = "" }, enabled = !busy, modifier = Modifier.testTag("salary-change-amount")) {
                    Text(stringResource(R.string.plan_change), fontWeight = FontWeight.Bold)
                }
            }
        } else SoftField(changed.orEmpty(), { typed = it }, stringResource(R.string.salary_this_time), Modifier.testTag("salary-amount"), !busy, money = true)
        SalaryMoment(atMs, !busy) { atMs = it }
        if (paid == null) Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.salary_extra_ask), color = scheme.onSurface, style = type.titleSmall, fontWeight = FontWeight.Bold)
            ExtraChoice(kind, { kind = it }, extraText, { extraText = it }, !busy)
        } else ElsewhereNote()
        if (total != null && paid == null) {
            HorizontalDivider(color = scheme.outlineVariant)
            FlowRow(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, itemVerticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.salary_total), color = scheme.onSurfaceVariant, style = type.bodyLarge)
                Text(KesMoneyFormat.amount(total), color = scheme.onSurface, style = type.titleLarge, fontWeight = FontWeight.ExtraBold)
            }
        }
        (problem?.let { stringResource(it) } ?: error)?.let { Text(it, color = scheme.error, style = type.bodyMedium) }
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Button({
                problem = when {
                    base == null -> R.string.salary_need_amount
                    extra == null -> R.string.salary_need_extra
                    total == null -> R.string.salary_check_entry
                    atMs > System.currentTimeMillis() -> R.string.salary_future
                    else -> null
                }
                if (problem == null && total != null && extra != null)
                    onYes(SalaryAnswer(total, atMs, kind?.takeIf { extra > 0L }?.let { SalaryExtra(extra, it) }))
            }, Modifier.fillMaxWidth().heightIn(min = 54.dp).testTag("salary-record"), !busy, MaterialTheme.shapes.medium) {
                Text(stringResource(if (paid == null) R.string.salary_yes_came else R.string.salary_add_extra), fontWeight = FontWeight.Bold)
            }
            if (paid == null) SoftButton(stringResource(R.string.salary_not_yet), Modifier.fillMaxWidth(), !busy, onNotYet)
        }
    }
}

/** Only money from the employer belongs with a salary. */
@Composable
private fun ElsewhereNote() = Text(stringResource(R.string.salary_extra_elsewhere), color = MaterialTheme.colorScheme.onSurfaceVariant,
    style = MaterialTheme.typography.bodySmall)

/** No, or what the extra money was, with its amount. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ExtraChoice(kind: SalaryExtraKind?, onKind: (SalaryExtraKind?) -> Unit, amount: String, onAmount: (String) -> Unit, enabled: Boolean,
    canBeNone: Boolean = true) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            (if (canBeNone) listOf(null) else emptyList<SalaryExtraKind?>()).plus(SalaryExtraKind.entries).forEach { choice ->
                FilterChip(kind == choice, { onKind(choice) }, { Text(stringResource(choice?.label() ?: R.string.salary_extra_no)) }, enabled = enabled,
                    colors = FilterChipDefaults.filterChipColors(selectedContainerColor = MaterialTheme.colorScheme.primary,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimary))
            }
        }
        ElsewhereNote()
        if (kind != null) SoftField(amount, onAmount, stringResource(kind.label()), Modifier.testTag("salary-extra"), enabled, money = true)
    }
}

internal fun SalaryExtraKind.label(): Int = when (this) {
    SalaryExtraKind.BONUS -> R.string.salary_extra_bonus
    SalaryExtraKind.OVERTIME -> R.string.salary_extra_overtime
    SalaryExtraKind.OTHER -> R.string.salary_extra_other
}

/** The day and the time it came in, each in its own box. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SalaryMoment(atMs: Long, enabled: Boolean, onChange: (Long) -> Unit) {
    val context = LocalContext.current
    var day by remember { mutableStateOf(false) }
    var time by remember { mutableStateOf(false) }
    val boxes = @Composable { modifier: Modifier ->
        SoftPick(stringResource(R.string.salary_day), planDate(atMs, "EEE d MMM"), modifier.testTag("salary-receipt-date"), enabled,
            Icons.Rounded.CalendarMonth) { day = true }
        SoftPick(stringResource(R.string.salary_time), salaryTime(atMs), modifier.testTag("salary-receipt-time"), enabled,
            Icons.Rounded.Schedule) { time = true }
    }
    if (planLargeText()) Column(verticalArrangement = Arrangement.spacedBy(10.dp)) { boxes(Modifier.fillMaxWidth()) }
    else Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { boxes(Modifier.weight(1f)) }
    val now = remember(atMs) { Calendar.getInstance(LedgerClock.zone).apply { timeInMillis = atMs } }
    fun at(date: Calendar, hour: Int, minute: Int) = (date.clone() as Calendar).apply {
        set(Calendar.HOUR_OF_DAY, hour); set(Calendar.MINUTE, minute); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }.timeInMillis
    if (day) SalaryDateDialog(atMs, false, { day = false }) { picked ->
        onChange(at(Calendar.getInstance(LedgerClock.zone).apply { timeInMillis = picked }, now.get(Calendar.HOUR_OF_DAY), now.get(Calendar.MINUTE)))
    }
    if (time) {
        val state = rememberTimePickerState(now.get(Calendar.HOUR_OF_DAY), now.get(Calendar.MINUTE), DateFormat.is24HourFormat(context))
        AlertDialog({ time = false }, title = { Text(stringResource(R.string.salary_time_ask)) }, text = { TimeInput(state) },
            confirmButton = { TextButton({ onChange(at(now, state.hour, state.minute)); time = false }, Modifier.testTag("salary-time-confirm")) {
                Text(stringResource(R.string.salary_use_time)) } },
            dismissButton = { TextButton({ time = false }) { Text(stringResource(R.string.plan_cancel)) } })
    }
}

@Composable
internal fun salaryTime(atMs: Long): String = planDate(atMs, "h:mm a").lowercase()
