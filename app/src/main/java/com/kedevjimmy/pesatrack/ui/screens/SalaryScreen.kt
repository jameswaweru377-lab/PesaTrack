package com.kedevjimmy.pesatrack.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kedevjimmy.pesatrack.R
import com.kedevjimmy.pesatrack.data.local.*
import com.kedevjimmy.pesatrack.domain.model.*
import com.kedevjimmy.pesatrack.domain.payroll.PayrollRecord
import com.kedevjimmy.pesatrack.domain.payroll.PayslipMatchPolicy
import com.kedevjimmy.pesatrack.domain.rules.SalaryOutlook
import com.kedevjimmy.pesatrack.domain.rules.SalaryReminderPolicy
import com.kedevjimmy.pesatrack.domain.rules.SalaryStage
import com.kedevjimmy.pesatrack.planning.PhoneNotificationChannels
import com.kedevjimmy.pesatrack.salary.SalaryReminders
import com.kedevjimmy.pesatrack.ui.theme.CategoryIconPalette
import com.kedevjimmy.pesatrack.ui.theme.PesaDesignTokens
import com.kedevjimmy.pesatrack.ui.theme.PremiumVisualTokens
import com.kedevjimmy.pesatrack.ui.theme.pesaSwitchColors
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal fun parseSalaryAmount(text: String): Long? = KesMoneyInput.parse(text)?.takeIf { it > 0 }

/** Everything the page shows, read in one go. Null payslips could not be read. */
private data class SalaryPage(
    val rule: SmartRule?, val accounts: List<MoneyAccount>, val receipts: List<SalaryReceipt>,
    val unmarked: List<SalaryHistoryCandidate>, val payslips: List<PayrollRecord>?, val byMonth: Boolean, val nowMs: Long
) {
    val outlook: SalaryOutlook? = rule?.let {
        SalaryReminderPolicy.outlook(receipts.firstOrNull()?.receivedAtEpochMs, it.payWindowStartDay, it.payWindowEndDay, nowMs)
    }
    fun receivedFor(payslip: PayrollRecord): SalaryReceipt? = payslipReceipt(payslip, receipts, rule)
}

internal fun payslipReceipt(payslip: PayrollRecord, receipts: List<SalaryReceipt>, rule: SmartRule?): SalaryReceipt? =
    PayslipMatchPolicy.received(payslip.draft.period, payslip.draft.netMinor, receipts, rule?.payWindowStartDay, rule?.payWindowEndDay,
        { it.receivedAtEpochMs }, { it.amountMinor })

private fun readSalaryPage(context: android.content.Context): SalaryPage {
    val rule = RuleStore.get(context).listRules(true).firstOrNull { it.startsPayCycle }
    val owned = FinancialUnderstandingStore.get(context).confirmedAccountIds() + listOfNotNull(rule?.accountId)
    val receipts = rule?.let { SalaryReceiptRepository(context).receipts(it.id) }.orEmpty()
    return SalaryPage(rule, AccountStore.get(context).listAccounts().filter {
        com.kedevjimmy.pesatrack.domain.rules.AccountDisplayPolicy.isConfirmedOwned(it, owned, includeCash = true)
    }, receipts, rule?.let { unmarkedSalaries(context, it, receipts) }.orEmpty(),
        // A payslip that cannot be read must not hide the salary.
        runCatching { PayrollJournalStore(context).records(6) }.getOrNull(),
        MoneyPeriod.byMonth(context, hasPayday = true), System.currentTimeMillis())
}

@Composable
fun SalaryScreen(scaffoldPadding: PaddingValues, onBack: () -> Unit = {}, onPayslip: (String?) -> Unit = {}) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val repository = remember { SalaryReceiptRepository(context) }
    var page by remember { mutableStateOf<SalaryPage?>(null) }
    var editing by rememberSaveable { mutableStateOf(false) }
    var asking by rememberSaveable { mutableStateOf(false) }
    var showAll by rememberSaveable { mutableStateOf(false) }
    var showUnmarked by rememberSaveable { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<Int?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var removal by remember { mutableStateOf<SalaryReceipt?>(null) }
    var noting by remember { mutableStateOf<SalaryReceipt?>(null) }
    var reminders by remember { mutableStateOf(SalaryReminders.preferences(context).getBoolean("salary_reminders_enabled", false)) }
    val failedLoad = stringResource(R.string.salary_load_failed)
    val failedSave = stringResource(R.string.salary_save_failed)
    val check = stringResource(R.string.salary_check_entry)
    val blocked = stringResource(R.string.salary_alerts_off)
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        reminders = granted
        SalaryReminders.setEnabled(context, granted)
        if (!granted) error = blocked
    }
    suspend fun load() { page = withContext(Dispatchers.IO) { readSalaryPage(context) } }
    fun perform(done: Int?, work: () -> Unit) {
        if (busy) return
        busy = true; message = null; error = null
        scope.launch {
            try {
                withContext(Dispatchers.IO) { work() }
                load()
                message = done; editing = false; removal = null; noting = null
            } catch (cancelled: CancellationException) { throw cancelled
            } catch (invalid: IllegalArgumentException) { error = UserFacingError.message(invalid, check)
            } catch (_: Exception) {
                android.util.Log.e("PesaTrackSalary", "Could not update salary")
                error = failedSave
            } finally { busy = false }
        }
    }
    LaunchedEffect(Unit) {
        try { load() } catch (cancelled: CancellationException) { throw cancelled
        } catch (_: Exception) {
            android.util.Log.e("PesaTrackSalary", "Could not load salary")
            error = failedLoad
        }
    }
    val shown = page
    val rule = shown?.rule
    if (shown != null && (editing || rule == null)) {
        val from = rule?.payWindowStartDay; val through = rule?.payWindowEndDay
        SalarySetupPage(if (rule != null && from != null && through != null)
            SalarySetup("", "", 0L, from, through, shown.byMonth) else null,
            rule?.let { it.displayLabel ?: it.counterpartyExact.ifBlank { it.counterpartyContains.ifBlank { it.name } } }.orEmpty(),
            rule?.plannedAmountMinor, shown.accounts, rule?.accountId ?: shown.accounts.singleOrNull()?.id.orEmpty(), shown.byMonth, busy, error,
            scaffoldPadding, { if (!busy) { error = null; if (rule == null) onBack() else editing = false } }) { setup ->
            perform(R.string.salary_saved) {
                repository.saveSource(rule, setup.payer, setup.accountId, setup.usualMinor, setup.startDay, setup.endDay)
                MoneyPeriod.choose(context, setup.byMonth)
                // The first time, ask on payday without another step when this phone already allows alerts.
                if (rule == null && PhoneNotificationChannels.canPost(context)) {
                    SalaryReminders.setEnabled(context, true); reminders = true
                } else SalaryReminders.checkSoon(context)
            }
        }
        return
    }
    val outlook = shown?.outlook
    val latest = shown?.receipts?.firstOrNull()
    WavePage(stringResource(R.string.plan_salary), salaryHead(shown, error != null), scaffoldPadding, onBack, null, {}, "salary-page",
        barActions = {
            if (rule != null) IconButton({ if (!busy) { editing = true; message = null } }) {
                Icon(Icons.Rounded.Edit, stringResource(R.string.salary_edit), tint = PesaDesignTokens.waveOnHeader)
            }
        },
        scene = if (rule == null) null else ({
            Column(Modifier.padding(horizontal = PesaDesignTokens.screenHorizontalPadding).padding(bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)) {
                if (outlook != null && latest != null) PaydayTrack(latest.receivedAtEpochMs, outlook, shown.nowMs)
                Button({ if (!busy) { asking = true; message = null } }, Modifier.fillMaxWidth().heightIn(min = 52.dp).testTag("salary-paid"),
                    shape = MaterialTheme.shapes.medium, colors = ButtonDefaults.buttonColors(PesaDesignTokens.waveOnHeader, PesaDesignTokens.waveHeader)) {
                    Text(stringResource(R.string.salary_been_paid), fontWeight = FontWeight.Bold)
                }
            }
        })) {
        if (shown == null || busy) item { if (error == null) LinearProgressIndicator(Modifier.fillMaxWidth()) }
        error?.let { text -> item { SalaryMessage(text, true) } }
        message?.let { text -> item { SalaryMessage(stringResource(text), false) } }
        if (shown == null || rule == null) return@WavePage
        if (latest == null) item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(stringResource(R.string.salary_none_yet), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(stringResource(R.string.salary_none_line), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            item {
                val matches = shown.payslips.orEmpty().any { it.draft.netMinor == latest.amountMinor && shown.receivedFor(it) == latest }
                LastSalary(latest, rule.plannedAmountMinor, shown.accounts.firstOrNull { it.id == latest.accountId }?.name, matches) { noting = latest }
            }
            item {
                PlanPageHeading(stringResource(R.string.salary_six_months)) {
                    TextButton({ showAll = !showAll }) { Text(stringResource(if (showAll) R.string.salary_hide_all else R.string.rpt_see_all)) }
                }
                SalaryMonthBars(salaryMonths(shown.receipts, shown.nowMs, rule.payWindowStartDay, rule.payWindowEndDay))
            }
            if (showAll) items(shown.receipts, key = { it.transactionId }) { receipt ->
                SalaryReceiptRow(receipt, shown.accounts.firstOrNull { it.id == receipt.accountId }?.name, !busy) { removal = receipt }
            }
        }
        if (shown.unmarked.isNotEmpty()) {
            item { PlanLinkRow(pluralStringResource(R.plurals.salary_matching, shown.unmarked.size, shown.unmarked.size),
                stringResource(R.string.salary_matching_line)) { showUnmarked = !showUnmarked } }
            if (showUnmarked) items(shown.unmarked.take(5), key = { "candidate-${it.transactionId}" }) { found ->
                FlowRow(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, itemVerticalAlignment = Alignment.CenterVertically) {
                    Column {
                        Text(KesMoneyFormat.amount(found.amountMinor), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text(planDate(found.occurredAtEpochMs, "EEE d MMMM"), color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodySmall)
                    }
                    TextButton({ perform(R.string.salary_recorded) {
                        require(TransactionStore.get(context).applyRuleToTransaction(found.transactionId, rule)) { "This payment could not be updated." }
                        PayCycleStore.get(context).confirmNewCycle(found.transactionId)
                        SalaryReminders.receiptRecorded(context)
                    } }, enabled = !busy) { Text(stringResource(R.string.salary_use)) }
                }
            }
        }
        item {
            PlanPageHeading(stringResource(R.string.salary_source_title)) {
                TextButton({ if (!busy) { editing = true; message = null } }, Modifier.testTag("salary-source")) { Text(stringResource(R.string.plan_change)) }
            }
            SalaryFacts(rule, shown.accounts.firstOrNull { it.id == rule.accountId }?.name, shown.byMonth, reminders, !busy) { wanted ->
                if (wanted && Build.VERSION.SDK_INT >= 33) permission.launch(Manifest.permission.POST_NOTIFICATIONS)
                else { reminders = wanted; SalaryReminders.setEnabled(context, wanted) }
            }
        }
        item {
            PlanPageHeading(stringResource(R.string.salary_payslips)) {
                TextButton({ onPayslip(null) }) { Text(stringResource(R.string.salary_add_payslip)) }
            }
            when {
                shown.payslips == null -> Text(stringResource(R.string.salary_payslips_failed), color = MaterialTheme.colorScheme.onSurfaceVariant)
                shown.payslips.isEmpty() -> Text(stringResource(R.string.salary_payslips_none), color = MaterialTheme.colorScheme.onSurfaceVariant)
                else -> SalaryBox {
                    shown.payslips.forEachIndexed { index, payslip ->
                        if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        PayslipRow(payslip, shown.receivedFor(payslip)) { onPayslip(payslip.id) }
                    }
                }
            }
        }
    }
    if (asking && rule != null) SalaryQuestionSheet(rule) { recorded ->
        asking = false
        if (recorded) perform(R.string.salary_recorded) {}
    }
    noting?.let { receipt -> ExtraDialog(receipt, busy, error, { if (!busy) { noting = null; error = null } }) { extra ->
        perform(R.string.salary_saved) { repository.noteExtra(receipt, extra) }
    } }
    removal?.let { receipt ->
        AlertDialog({ if (!busy) removal = null }, title = { Text(stringResource(R.string.salary_remove_title)) },
            text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(KesMoneyFormat.amount(receipt.amountMinor) + ", " + planDate(receipt.receivedAtEpochMs, "d MMMM yyyy"), fontWeight = FontWeight.Bold)
                Text(stringResource(if (receipt.manualOnly) R.string.salary_remove_manual else R.string.salary_remove_message))
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            } },
            dismissButton = { TextButton({ removal = null }, enabled = !busy) { Text(stringResource(R.string.plan_cancel)) } },
            confirmButton = { TextButton({ rule?.let { active -> perform(R.string.salary_removed) {
                require(repository.removeSalary(receipt.transactionId, active.id)) { "This salary has already changed. Open the page again." }
                SalaryReminders.checkSoon(context)
            } } }, Modifier.testTag("salary-remove-confirm"), !busy) {
                Text(stringResource(R.string.salary_remove), color = MaterialTheme.colorScheme.error)
            } })
    }
}

@Composable
private fun salaryHead(page: SalaryPage?, failed: Boolean): PlanPageHead {
    val next = stringResource(R.string.salary_next)
    if (page == null) return PlanPageHead(next, stringResource(if (failed) R.string.money_left_unknown else R.string.payday_loading), "")
    val outlook = page.outlook ?: return PlanPageHead(next, stringResource(R.string.home_not_set), stringResource(R.string.salary_no_days))
    val days = (planDay(outlook.window.startEpochMs) - planDay(page.nowMs)).toInt()
    val whenText = when (outlook.stage) {
        SalaryStage.WAITING -> pluralStringResource(R.plurals.salary_in_days, days, days)
        SalaryStage.DUE -> stringResource(R.string.salary_any_day)
        SalaryStage.LATE -> stringResource(R.string.salary_late)
    }
    return PlanPageHead(if (outlook.stage == SalaryStage.LATE) stringResource(R.string.home_payday) else next, paydayRange(outlook.window),
        page.rule?.plannedAmountMinor?.takeIf { it > 0L }?.let { stringResource(R.string.salary_usually_amount, whenText, KesMoneyFormat.amount(it)) } ?: whenText)
}

/** From the last salary to the next payday: how far today is, and the days it usually comes in green. */
@Composable
private fun PaydayTrack(lastMs: Long, outlook: SalaryOutlook, nowMs: Long) {
    val window = outlook.window
    val whole = (window.endEpochMs - lastMs).toFloat().coerceAtLeast(1f)
    val gone = ((nowMs - lastMs) / whole).coerceIn(0f, 1f)
    val from = ((window.startEpochMs - lastMs) / whole).coerceIn(0f, 1f)
    val green = PremiumVisualTokens.darkMoneyIn
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        BoxWithConstraints(Modifier.fillMaxWidth().height(12.dp).clip(CircleShape).background(PesaDesignTokens.waveHeaderBar).clearAndSetSemantics {}) {
            Box(Modifier.offset(x = maxWidth * from).width(maxWidth * (1f - from)).fillMaxHeight().background(green, CircleShape))
            Box(Modifier.width(maxWidth * gone).fillMaxHeight().background(PesaDesignTokens.waveHeaderBarNow, CircleShape))
        }
        FlowRow(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
            Text(stringResource(R.string.salary_paid_on, planDate(lastMs, "d MMM")), color = PesaDesignTokens.waveOnHeader, style = MaterialTheme.typography.labelMedium)
            Text(paydayRange(window, short = true), color = green, style = MaterialTheme.typography.labelMedium)
        }
    }
}

@Composable
internal fun SalaryBox(content: @Composable ColumnScope.() -> Unit) = Surface(Modifier.fillMaxWidth(), MaterialTheme.shapes.large,
    MaterialTheme.colorScheme.surfaceVariant) { Column(Modifier.padding(horizontal = 16.dp), content = content) }

@Composable
private fun LastSalary(receipt: SalaryReceipt, usualMinor: Long?, accountName: String?, matches: Boolean, onExtra: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    Surface(Modifier.fillMaxWidth(), MaterialTheme.shapes.large, scheme.surfaceVariant) {
        Column(Modifier.padding(16.dp)) {
            Text(stringResource(R.string.salary_last), color = scheme.onSurfaceVariant, style = type.bodySmall)
            FlowRow(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, itemVerticalAlignment = Alignment.CenterVertically) {
                Text(KesMoneyFormat.amount(receipt.amountMinor), color = scheme.onSurface, style = type.headlineMedium, fontWeight = FontWeight.ExtraBold)
                if (matches) GoodLine(stringResource(R.string.salary_matches))
            }
            // Salaries typed in before the time was asked were all saved at midnight.
            val time = salaryTime(receipt.receivedAtEpochMs).takeIf { it != MIDNIGHT || !receipt.manualOnly }
            Text(listOfNotNull(planDate(receipt.receivedAtEpochMs, "EEE d MMMM"), time, accountName).joinToString(", "),
                color = scheme.onSurfaceVariant, style = type.bodyMedium)
            val extra = receipt.extra
            FlowRow(Modifier.padding(top = 10.dp), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                if (extra == null) TextButton(onExtra, contentPadding = PaddingValues(0.dp)) { Text(stringResource(R.string.salary_was_extra)) }
                else {
                    val base = receipt.amountMinor - extra.amountMinor
                    SalaryChip(stringResource(if (base == usualMinor) R.string.salary_chip_usual else R.string.salary_chip_salary,
                        KesMoneyFormat.number(base)), scheme.onSurface)
                    SalaryChip(stringResource(R.string.salary_chip_extra, KesMoneyFormat.number(extra.amountMinor),
                        stringResource(extra.kind.label()).lowercase()), planGood(), onExtra)
                }
            }
        }
    }
}

private const val MIDNIGHT = "12:00 am"

@Composable
internal fun GoodLine(text: String) = Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
    Icon(Icons.Rounded.Check, null, Modifier.size(18.dp), tint = planGood())
    Text(text, color = planGood(), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
}

@Composable
private fun SalaryChip(text: String, color: androidx.compose.ui.graphics.Color, onClick: (() -> Unit)? = null) {
    val words = @Composable { Text(text, Modifier.padding(horizontal = 12.dp, vertical = 7.dp), color = color, style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.Bold) }
    val shape = RoundedCornerShape(PesaDesignTokens.chipRadius)
    if (onClick == null) Surface(shape = shape, color = MaterialTheme.colorScheme.background) { words() }
    else Surface(onClick, shape = shape, color = MaterialTheme.colorScheme.background) { words() }
}

@Composable
private fun SalaryFacts(rule: SmartRule, accountName: String?, byMonth: Boolean, reminders: Boolean, enabled: Boolean, onReminders: (Boolean) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val unset = stringResource(R.string.home_not_set)
    val from = rule.payWindowStartDay; val through = rule.payWindowEndDay
    SalaryBox {
        SalaryFact(Icons.Rounded.Work, CategoryIconPalette.savings, R.string.salary_from, rule.displayLabel ?: rule.name)
        SalaryFact(Icons.Rounded.AccountBalance, CategoryIconPalette.internet, R.string.salary_goes_to, accountName ?: stringResource(R.string.salary_no_account))
        SalaryFact(Icons.Rounded.Payments, CategoryIconPalette.income, R.string.salary_usual_amount,
            rule.plannedAmountMinor?.takeIf { it > 0L }?.let(KesMoneyFormat::amount) ?: unset)
        SalaryFact(Icons.Rounded.CalendarMonth, CategoryIconPalette.personalCare, R.string.salary_comes, when {
            from == null || through == null -> unset
            from == through -> stringResource(R.string.salary_the_day, ordinalDay(from))
            else -> stringResource(R.string.salary_and, ordinalDay(from), ordinalDay(through))
        })
        SalaryFact(Icons.Rounded.Timelapse, CategoryIconPalette.transport, R.string.count_short,
            stringResource(if (byMonth) R.string.count_month else R.string.count_payday))
        Row(Modifier.fillMaxWidth().toggleable(reminders, enabled, Role.Switch, onValueChange = onReminders).heightIn(min = 60.dp).padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            CategoryMark(CategoryIconVisual(Icons.Rounded.Notifications, CategoryIconPalette.electricity))
            Text(if (from == null) stringResource(R.string.salary_ask_payday) else stringResource(R.string.salary_ask_from, ordinalDay(from)),
                Modifier.weight(1f), color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodyLarge)
            Switch(reminders, onCheckedChange = null, enabled = enabled, colors = pesaSwitchColors()
                .copy(uncheckedTrackColor = scheme.background, uncheckedBorderColor = scheme.onSurfaceVariant))
        }
    }
}

@Composable
private fun SalaryFact(icon: androidx.compose.ui.graphics.vector.ImageVector, tint: androidx.compose.ui.graphics.Color, label: Int, value: String) {
    val scheme = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().heightIn(min = 60.dp).padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        CategoryMark(CategoryIconVisual(icon, tint))
        FlowRow(Modifier.weight(1f), Arrangement.SpaceBetween, itemVerticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(label), Modifier.padding(end = 8.dp), color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodyLarge)
            Text(value, color = scheme.onSurface, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        }
    }
    HorizontalDivider(color = scheme.outlineVariant)
}

/** What a payslip says against what came in. */
@Composable
private fun PayslipRow(payslip: PayrollRecord, received: SalaryReceipt?, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val gap = received?.let { CheckedMoney.orNull { CheckedMoney.subtract(it.amountMinor, payslip.draft.netMinor) } }
    Row(Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).heightIn(min = 64.dp).padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        CategoryMark(CategoryIconVisual(Icons.Rounded.Description, if (gap == 0L) CategoryIconPalette.income else CategoryIconPalette.electricity))
        FlowRow(Modifier.weight(1f), Arrangement.SpaceBetween, itemVerticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.padding(end = 8.dp)) {
                Text(payslipMonth(payslip.draft.period), color = scheme.onSurface, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Text(payslipGap(gap), color = if (gap == 0L) planGood() else scheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
            }
            Text(KesMoneyFormat.number(payslip.draft.netMinor), color = scheme.onSurface, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        }
        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = scheme.onSurfaceVariant)
    }
}

/** [gapMinor] is what came in minus what the payslip says. Null when no salary was found for it. */
@Composable
internal fun payslipGap(gapMinor: Long?): String = when {
    gapMinor == null -> stringResource(R.string.payslip_none_found)
    gapMinor == 0L -> stringResource(R.string.payslip_same)
    gapMinor < 0L -> stringResource(R.string.payslip_less, KesMoneyFormat.number(CheckedMoney.negate(gapMinor)))
    else -> stringResource(R.string.payslip_more, KesMoneyFormat.number(gapMinor))
}

@Composable
internal fun payslipMonth(period: String, pattern: String = "MMMM yyyy"): String =
    PayslipMatchPolicy.monthStart(period)?.let { planDate(it, pattern) } ?: period

@Composable
private fun ExtraDialog(receipt: SalaryReceipt, busy: Boolean, error: String?, onClose: () -> Unit, onSave: (SalaryExtra?) -> Unit) {
    var kind by remember { mutableStateOf(receipt.extra?.kind) }
    var amount by remember { mutableStateOf(receipt.extra?.amountMinor?.let { KesMoneyFormat.number(it).replace(",", "") }.orEmpty()) }
    var problem by remember { mutableStateOf(false) }
    AlertDialog(onClose, title = { Text(stringResource(R.string.salary_extra_title)) },
        text = { Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(stringResource(R.string.salary_extra_line, KesMoneyFormat.amount(receipt.amountMinor)))
            ExtraChoice(kind, { kind = it }, amount, { amount = it }, !busy)
            (if (problem) stringResource(R.string.salary_need_extra) else error)?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        } },
        dismissButton = { TextButton(onClose, enabled = !busy) { Text(stringResource(R.string.plan_cancel)) } },
        confirmButton = { TextButton({
            val chosen = kind; val minor = parseSalaryAmount(amount)
            problem = chosen != null && minor == null
            if (!problem) onSave(if (chosen == null || minor == null) null else SalaryExtra(minor, chosen))
        }, enabled = !busy) { Text(stringResource(R.string.salary_save)) } })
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
        Text(KesMoneyFormat.amount(receipt.amountMinor), color = scheme.onSurface, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        IconButton(enabled = enabled, onClick = onRemove, modifier = Modifier.testTag("salary-remove-${receipt.transactionId}")) {
            Icon(Icons.Rounded.DeleteOutline, stringResource(R.string.salary_remove_entry), tint = scheme.onSurfaceVariant)
        }
    }
}
