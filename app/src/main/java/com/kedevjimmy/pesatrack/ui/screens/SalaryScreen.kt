package com.kedevjimmy.pesatrack.ui.screens

import com.kedevjimmy.pesatrack.ui.theme.PesaDesignTokens
import androidx.compose.material.icons.rounded.Work
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.foundation.shape.RoundedCornerShape

import com.kedevjimmy.pesatrack.ui.theme.pesaSwitchColors
import com.kedevjimmy.pesatrack.R
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.kedevjimmy.pesatrack.data.local.*
import com.kedevjimmy.pesatrack.domain.model.*
import com.kedevjimmy.pesatrack.salary.SalaryReminders
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

internal fun salaryDate(epoch: Long): String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(epoch)
internal fun salaryMoney(minor: Long): String = com.kedevjimmy.pesatrack.domain.model.KesMoneyFormat.amount(minor)
internal fun parseSalaryDate(text: String): Long? = runCatching {
    require(text.matches(Regex("\\d{4}-\\d{2}-\\d{2}")))
    val format = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { isLenient = false }
    format.parse(text)?.time?.takeIf { format.format(it) == text }
}.getOrNull()
internal fun parseSalaryAmount(text: String): Long? = com.kedevjimmy.pesatrack.domain.model.KesMoneyInput.parse(text)?.takeIf { it > 0 }

@Composable
fun SalaryScreen(scaffoldPadding: PaddingValues, onBack: () -> Unit = {}, onPaycheckClick: (() -> Unit)? = null) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val repository = remember { SalaryReceiptRepository(context) }
    var rule by remember { mutableStateOf<SmartRule?>(null) }
    var accounts by remember { mutableStateOf(emptyList<MoneyAccount>()) }
    var receipts by remember { mutableStateOf(emptyList<SalaryReceipt>()) }
    var candidates by remember { mutableStateOf(emptyList<SalaryHistoryCandidate>()) }
    var payer by rememberSaveable { mutableStateOf("") }
    var accountId by rememberSaveable { mutableStateOf("") }
    var startDay by rememberSaveable { mutableStateOf("24") }
    var endDay by rememberSaveable { mutableStateOf("28") }
    var amount by rememberSaveable { mutableStateOf("") }
    var receiptDate by rememberSaveable { mutableStateOf(salaryDate(System.currentTimeMillis())) }
    var tab by rememberSaveable { mutableStateOf("Overview") }
    var editPayday by rememberSaveable { mutableStateOf(false) }
    var showCandidates by rememberSaveable { mutableStateOf(false) }
    var visibleReceipts by rememberSaveable { mutableIntStateOf(3) }
    var ready by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var failure by remember { mutableStateOf(false) }
    var removal by remember { mutableStateOf<SalaryReceipt?>(null) }
    var showPayroll by rememberSaveable { mutableStateOf(false) }
    var reminders by remember { mutableStateOf(SalaryReminders.preferences(context).getBoolean("salary_reminders_enabled", false)) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        reminders = granted
        SalaryReminders.setEnabled(context, granted)
        if (!granted) { message = "Notifications are off. You can still record salary here."; failure = true }
    }
    suspend fun loadReceipts(active: SmartRule?) {
        val data = withContext(Dispatchers.IO) {
            if (active == null) emptyList<SalaryReceipt>() to emptyList<SalaryHistoryCandidate>() else {
                val saved = repository.receipts(active.id)
                val hidden = saved.map { it.transactionId }.toSet() + repository.removedReceiptIds()
                saved to TransactionStore.get(context).salaryHistoryCandidates(
                    payerQuery = active.counterpartyExact.ifBlank { active.counterpartyContains.ifBlank { active.displayLabel ?: active.name } },
                    sinceEpochMs = Calendar.getInstance().apply { add(Calendar.MONTH, -3) }.timeInMillis,
                    accountId = active.accountId, limit = 100).filterNot { it.transactionId in hidden }
            }
        }
        receipts = data.first; candidates = data.second
    }
    LaunchedEffect(Unit) {
        try {
            val data = withContext(Dispatchers.IO) {
                val active = RuleStore.get(context).listRules(true).firstOrNull { it.startsPayCycle }
                val owned = FinancialUnderstandingStore.get(context).confirmedAccountIds() + listOfNotNull(active?.accountId)
                active to AccountStore.get(context).listAccounts().filter {
                    com.kedevjimmy.pesatrack.domain.rules.AccountDisplayPolicy.isConfirmedOwned(it, owned, includeCash = true)
                }
            }
            rule = data.first; accounts = data.second
            rule?.let {
                payer = it.displayLabel ?: it.counterpartyExact.ifBlank { it.counterpartyContains.ifBlank { it.name } }
                accountId = it.accountId.orEmpty()
                startDay = (it.payWindowStartDay ?: 24).toString(); endDay = (it.payWindowEndDay ?: 28).toString()
            }
            if (accountId.isBlank()) accountId = accounts.firstOrNull()?.id.orEmpty()
            if (rule == null) tab = "Source"
            loadReceipts(rule)
        } catch (cancelled: CancellationException) { throw cancelled
        } catch (error: Exception) {
            android.util.Log.e("PesaTrackSalary", "Could not load salary")
            message = "Couldn't load salary. Reopen this page to retry."; failure = true
        } finally { ready = true }
    }
    fun perform(action: suspend () -> Unit) {
        if (busy) return
        busy = true; message = null; failure = false
        scope.launch {
            try { action()
            } catch (cancelled: CancellationException) { throw cancelled
            } catch (error: IllegalArgumentException) { message = com.kedevjimmy.pesatrack.domain.model.UserFacingError.message(error, "Please check your entry."); failure = true
            } catch (error: Exception) {
                android.util.Log.e("PesaTrackSalary", "Could not update salary")
                message = "Couldn't save this change. Please try again."; failure = true
            } finally { busy = false }
        }
    }
    fun confirm(candidate: SalaryHistoryCandidate) = perform {
        val active = rule ?: return@perform
        withContext(Dispatchers.IO) {
            require(TransactionStore.get(context).applyRuleToTransaction(candidate.transactionId, active)) { "This receipt could not be updated." }
            PayCycleStore.get(context).confirmNewCycle(candidate.transactionId)
        }
        SalaryReminders.receiptRecorded(context); loadReceipts(active)
        message = "Salary recorded from the existing payment."
    }
    fun openAdd() { tab = if (rule == null) "Source" else "Add salary"; message = null }
    val latest = receipts.firstOrNull()
    if (tab == "Overview") PlanSubPage(R.string.plan_salary, salaryHead(latest, ready), scaffoldPadding, onBack,
        when { !ready -> null; rule == null -> R.string.salary_set_up; else -> R.string.salary_add_received }, { if (!busy) openAdd() }, "salary-page") {
        if (!ready || busy) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
        message?.let { status -> item { SalaryMessage(status, failure) } }
        if (ready) {
            if (latest == null) item {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(stringResource(R.string.salary_none_yet), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(stringResource(R.string.salary_none_line), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            } else item { SalaryMonthBars(salaryMonths(receipts, System.currentTimeMillis())) }
            rule?.let { active -> item {
                val edit = { if (!busy) { tab = "Source"; message = null } }
                PlanFactRow(stringResource(R.string.salary_from), active.displayLabel ?: active.name, Modifier.testTag("salary-source"), onClick = edit)
                PlanFactRow(stringResource(R.string.salary_goes_to), accounts.firstOrNull { it.id == active.accountId }?.name
                    ?: stringResource(R.string.salary_no_account), onClick = edit)
                val from = active.payWindowStartDay ?: 24; val through = active.payWindowEndDay ?: 28
                PlanFactRow(stringResource(R.string.salary_usually), if (from == through) ordinalDay(from)
                    else stringResource(R.string.salary_window, ordinalDay(from), ordinalDay(through)), onClick = edit)
                Row(Modifier.fillMaxWidth().toggleable(value = reminders, enabled = !busy, role = Role.Switch) { enabled ->
                    if (enabled && Build.VERSION.SDK_INT >= 33) permission.launch(Manifest.permission.POST_NOTIFICATIONS)
                    else { reminders = enabled; SalaryReminders.setEnabled(context, enabled) }
                }.heightIn(min = PesaDesignTokens.minimumTouchTarget).padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.salary_tell_late), Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Switch(reminders, onCheckedChange = null, enabled = !busy, colors = pesaSwitchColors())
                }
            } }
            item { PlanLinkRow(stringResource(R.string.salary_payslip), stringResource(R.string.salary_payslip_line)) {
                if (!busy) { if (onPaycheckClick != null) onPaycheckClick() else showPayroll = true }
            } }
            if (candidates.isNotEmpty()) {
                item { PlanLinkRow(pluralStringResource(R.plurals.salary_matching, candidates.size, candidates.size),
                    stringResource(R.string.salary_matching_line)) { showCandidates = !showCandidates } }
                if (showCandidates) items(candidates.take(5), key = { "candidate-${it.transactionId}" }) { candidate ->
                    SalarySection(salaryMoney(candidate.amountMinor)) {
                        Text((candidate.counterparty ?: stringResource(R.string.salary_payment)) + ", " + planDate(candidate.occurredAtEpochMs, "EEE d MMMM"),
                            style = MaterialTheme.typography.bodySmall)
                        TextButton(onClick = { confirm(candidate) }, enabled = !busy) { Text(stringResource(R.string.salary_use)) }
                    }
                }
            }
            if (receipts.isNotEmpty()) {
                item { PlanPageHeading(stringResource(R.string.salary_all)) }
                items(receipts.take(visibleReceipts), key = { it.transactionId }) { receipt ->
                    SalaryReceiptRow(receipt, accounts.firstOrNull { it.id == receipt.accountId }?.name,
                        enabled = !busy, onRemove = { removal = receipt })
                }
                if (receipts.size > visibleReceipts) item {
                    TextButton(onClick = { visibleReceipts += 5 }) { Text(stringResource(R.string.salary_show_more)) }
                }
            }
        }
    } else PlanFormPage(if (tab == "Source") R.string.salary_source_title else R.string.salary_add_title,
        stringResource(if (tab == "Source") R.string.salary_source_line else R.string.salary_add_line), scaffoldPadding,
        { if (!busy) { if (rule == null) onBack() else { tab = "Overview"; message = null } } }, "salary-page") {
        if (!ready || busy) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
        message?.let { status -> item { SalaryMessage(status, failure) } }
        if (ready && tab == "Source") {
            item {
                SalarySection(stringResource(R.string.secondary_salary_source), icon = Icons.Rounded.Work) {
                    OutlinedTextField(payer, { payer = it }, label = { Text("Employer") },
                        supportingText = { Text("Use the name shown in your payment message.") }, singleLine = true,
                        modifier = Modifier.fillMaxWidth(), enabled = !busy)
                    if (accounts.isNotEmpty()) SalaryAccountSelector(accounts, accountId, !busy) { accountId = it }
                    if (accounts.isEmpty()) Text("Add a receiving account in Accounts first.")
                }
            }
            item {
                SalarySection(stringResource(R.string.secondary_salary_payday), icon = Icons.Rounded.CalendarMonth) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Expected payday", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("Days $startDay–$endDay each month", style = MaterialTheme.typography.bodyLarge)
                        }
                        TextButton(onClick = { editPayday = !editPayday }, enabled = !busy) { Text(if (editPayday) "Done" else "Change") }
                    }
                    if (editPayday) {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedTextField(startDay, { startDay = it.filter(Char::isDigit).take(2) }, label = { Text("From day") }, singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f), enabled = !busy)
                            OutlinedTextField(endDay, { endDay = it.filter(Char::isDigit).take(2) }, label = { Text("Through day") }, singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f), enabled = !busy)
                        }
                        Text("Use 28–28 for one payday, or 28–2 across two months.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            item {
                Button(enabled = !busy && accounts.isNotEmpty(), modifier = Modifier.fillMaxWidth(), onClick = {
                    val from = startDay.toIntOrNull(); val through = endDay.toIntOrNull()
                    if (payer.isBlank() || accountId.isBlank() || from !in 1..31 || through !in 1..31) {
                        message = "Enter your employer, receiving account and payday days from 1 to 31."; failure = true
                    } else perform {
                        val saved = withContext(Dispatchers.IO) {
                            val old = rule
                            val unchangedSource = old != null && payer.trim() == (old.displayLabel ?: old.counterpartyExact.ifBlank { old.counterpartyContains.ifBlank { old.name } })
                            val savedRule = RuleStore.get(context).save(name = old?.name ?: "Salary",
                                counterpartyContains = if (unchangedSource) old!!.counterpartyContains else "",
                                counterpartyExact = if (unchangedSource) old!!.counterpartyExact else payer.trim(),
                                counterpartyPhoneEquals = if (unchangedSource) old!!.counterpartyPhoneEquals else "",
                                notificationTitleContains = if (unchangedSource) old!!.notificationTitleContains else "",
                                messageContains = if (unchangedSource) old!!.messageContains else "",
                                maximumAmountMinor = old?.maximumAmountMinor, plannedAmountMinor = old?.plannedAmountMinor,
                                planningMonthOffset = old?.planningMonthOffset ?: 0,
                                category = TransactionCategory.INCOME, direction = MoneyDirection.INCOME,
                                preset = RulePreset.SALARY, startsPayCycle = true, displayLabel = payer.trim(), accountId = accountId,
                                payWindowStartDay = from, payWindowEndDay = through, id = old?.id ?: java.util.UUID.randomUUID().toString())
                            PayCycleStore.get(context).rebuild(); LedgerUpdateBus.notifyChanged()
                            savedRule
                        }
                        rule = saved; loadReceipts(saved); SalaryReminders.checkSoon(context)
                        tab = "Add salary"; editPayday = false; message = "Salary source saved. Record the salary you actually received."
                    }
                }) { Text(stringResource(R.string.plan_continue)) }
            }
        }
        if (ready && tab == "Add salary") {
            val active = rule
            item {
                SalarySection(stringResource(R.string.secondary_salary_receipt), icon = Icons.Rounded.AccountBalanceWallet) {
                    if (active == null) {
                        Text("Set your salary source once to get started.")
                        Button(onClick = { tab = "Source" }) { Text("Set up salary source") }
                    } else {
                        Text((active.displayLabel ?: active.name) + " · " + (accounts.firstOrNull { it.id == active.accountId }?.name ?: "Receiving account"), style = MaterialTheme.typography.labelLarge)
                        Text("Record only money that arrived in this account. You do not need an SMS, statement or payslip. An expected payday or payslip net pay alone is not received salary.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        OutlinedTextField(amount, { amount = it }, label = { Text("Amount") }, prefix = { Text("KES ") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            visualTransformation = MoneyGroupingVisualTransformation, singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("salary-amount"), enabled = !busy)
                        SalaryReceiptDateButton(parseSalaryDate(receiptDate) ?: System.currentTimeMillis(), !busy) { receiptDate = salaryDate(it) }
                        Button(enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = PesaDesignTokens.minimumTouchTarget).testTag("salary-record"), onClick = {
                            val minor = parseSalaryAmount(amount); val date = parseSalaryDate(receiptDate)
                            if (minor == null || date == null || date > System.currentTimeMillis()) {
                                message = "Enter a positive amount and select its receipt date."; failure = true
                            } else perform {
                                val inserted = withContext(Dispatchers.IO) {
                                    repository.recordManualSalary(minor, date, active)
                                }
                                require(inserted) { "This salary is already recorded." }
                                SalaryReminders.receiptRecorded(context); loadReceipts(active); amount = ""; tab = "Overview"
                                message = "Salary recorded. Your pay cycle is updated."
                            }
                        }) { Text(if (busy) "Saving…" else "Record received salary") }
                        TextButton(enabled = !busy, onClick = { SalaryReminders.defer(context); message = "We'll check again in three days." }) { Text("Not yet received") }
                    }
                }
            }
        }
    }
    if (showPayroll) PayrollJournalSheet(onDismiss = { showPayroll = false })
    removal?.let { receipt ->
        AlertDialog(onDismissRequest = { if (!busy) removal = null },
            shape = RoundedCornerShape(PesaDesignTokens.heroRadius),
            title = { Text("Remove salary?") },
            text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(salaryMoney(receipt.amountMinor) + " · " + salaryDisplayDate(receipt.receivedAtEpochMs), fontWeight = FontWeight.SemiBold)
                Text(if (receipt.manualOnly) "This entry will be removed from your totals. Your pay cycle will be recalculated."
                    else "This payment will stay in Activity as ordinary income. It will no longer start a salary cycle.")
                Text("Your saved employer will still detect future matching messages.", style = MaterialTheme.typography.bodySmall)
                if (failure) message?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            } },
            dismissButton = { TextButton(enabled = !busy, onClick = { removal = null }) { Text("Cancel") } },
            confirmButton = { TextButton(enabled = !busy, modifier = Modifier.testTag("salary-remove-confirm"), onClick = { perform {
                val active = rule ?: return@perform
                require(withContext(Dispatchers.IO) { repository.removeSalary(receipt.transactionId, active.id) }) { "This salary has already changed. Reopen the page to refresh it." }
                removal = null; loadReceipts(active); SalaryReminders.checkSoon(context)
                message = "Salary removed. Your pay cycle is updated."
            } }) { Text(if (busy) "Removing…" else "Remove", color = MaterialTheme.colorScheme.error) } }
        )
    }
}

@Composable
private fun salaryHead(latest: SalaryReceipt?, ready: Boolean): PlanPageHead {
    val label = stringResource(R.string.salary_last)
    return when {
        !ready -> PlanPageHead(label, stringResource(R.string.payday_loading), "")
        latest == null -> PlanPageHead(label, stringResource(R.string.salary_none_short), stringResource(R.string.salary_none_head))
        else -> PlanPageHead(label, salaryMoney(latest.amountMinor),
            stringResource(R.string.salary_came_in, planDate(latest.receivedAtEpochMs, "EEE d MMMM")))
    }
}

@Composable
private fun SalaryMessage(status: String, failure: Boolean) {
    val scheme = MaterialTheme.colorScheme
    Surface(color = if (failure) scheme.errorContainer else scheme.primaryContainer, shape = MaterialTheme.shapes.medium, modifier = Modifier.fillMaxWidth()) {
        Text(status, Modifier.padding(12.dp), color = if (failure) scheme.onErrorContainer else scheme.onPrimaryContainer)
    }
}

@Composable
private fun SalaryReceiptRow(receipt: SalaryReceipt, accountName: String?, enabled: Boolean, onRemove: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().heightIn(min = PesaDesignTokens.minimumTouchTarget), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(planDate(receipt.receivedAtEpochMs, "EEE d MMMM yyyy"), color = scheme.onSurface, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            Text(listOfNotNull(accountName, stringResource(if (receipt.manualOnly) R.string.salary_you_added else R.string.salary_from_message))
                .joinToString(". "), color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
        }
        Text(salaryMoney(receipt.amountMinor), color = scheme.onSurface, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        IconButton(enabled = enabled, onClick = onRemove, modifier = Modifier.testTag("salary-remove-${receipt.transactionId}")) {
            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Remove salary entry", tint = scheme.onSurfaceVariant)
        }
    }
}
