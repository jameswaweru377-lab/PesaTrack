package com.kedevjimmy.pesatrack.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kedevjimmy.pesatrack.R
import com.kedevjimmy.pesatrack.data.local.*
import com.kedevjimmy.pesatrack.domain.model.AccountType
import com.kedevjimmy.pesatrack.domain.model.CheckedMoney
import com.kedevjimmy.pesatrack.domain.model.KesMoneyFormat
import com.kedevjimmy.pesatrack.domain.model.checkedMoneySumOf
import com.kedevjimmy.pesatrack.domain.rules.MoneyLeftPolicy
import com.kedevjimmy.pesatrack.domain.rules.SalaryForecastCommitment
import com.kedevjimmy.pesatrack.planning.BillSchedules
import com.kedevjimmy.pesatrack.ui.theme.PesaDesignTokens
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private data class CyclePageData(
    val cycles: List<PayCycle>, val snapshot: ActivityLedgerSnapshot?, val previous: ActivityLedgerSnapshot?,
    val labels: Map<String, String>, val accountTypes: Map<String, AccountType>, val planning: PayCycleSnapshot,
    val paydayMs: Long?, val daysToPayday: Int?, val dueBills: List<SalaryForecastCommitment>, val nowMs: Long
)

private enum class CycleFilter(val label: Int) {
    ALL(R.string.cycle_filter_all), SPENDING(R.string.cycle_filter_spending),
    INCOME(R.string.cycle_filter_income), TRANSFERS(R.string.cycle_filter_transfers)
}

/** Payday: the days to go, where this salary went, and every earlier pay cycle. */
@Composable
internal fun PayCycleActivityScreen(scaffoldPadding: PaddingValues, onCalendar: () -> Unit,
    onSalaryClick: () -> Unit, onTransactionClick: (Long) -> Unit) {
    val context = LocalContext.current
    val revision by LedgerUpdateBus.state.collectAsState()
    var selectedStartId by rememberSaveable { mutableStateOf<Long?>(null) }
    var data by remember { mutableStateOf<CyclePageData?>(null) }
    var failed by remember { mutableStateOf(false) }
    var retry by remember { mutableIntStateOf(0) }
    var filter by rememberSaveable { mutableStateOf(CycleFilter.ALL) }
    var showHelp by remember { mutableStateOf(false) }
    var showPast by rememberSaveable { mutableStateOf(false) }
    var showMore by rememberSaveable { mutableStateOf(false) }
    var changing by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(revision.revision, selectedStartId, retry) {
        failed = false
        try {
            data = withContext(Dispatchers.IO) {
                val cycles = PayCycleStore.get(context)
                val all = cycles.listCycles()
                val store = TransactionStore.get(context)
                val chosen = all.firstOrNull { it.startTransactionId == selectedStartId } ?: all.firstOrNull()
                val prior = all.getOrNull(all.indexOf(chosen) + 1)
                val now = System.currentTimeMillis()
                val ledger = chosen?.let { store.activitySnapshotBetween(it.startEpochMs, it.endEpochMs ?: (now + 1)) }
                val planning = cycles.snapshot(now)
                val commitments = SalaryForecastRepository(context)
                    .moneyLeftCommitments(planning, BillSchedules(context).list(now))
                val left = MoneyLeftPolicy.calculate(emptyList(), commitments, now)
                CyclePageData(all, ledger,
                    prior?.let { store.activitySnapshotBetween(it.startEpochMs, it.endEpochMs ?: (now + 1), performMaintenance = false) },
                    CategoryStore.get(context).all().associate { it.id to it.label },
                    AccountStore.get(context).listAccounts(false).associate { it.id to it.type }, planning,
                    commitments.confirmedPaydayEpochMs.takeIf { left.daysToPayday != null }, left.daysToPayday, left.dueBills, now)
            }
        } catch (cancelled: CancellationException) { throw cancelled
        } catch (exception: Exception) {
            android.util.Log.e("PesaTrackActivity", "Could not load salary cycle")
            failed = true
        }
    }
    val page = data
    val planning = page?.planning
    if (changing && planning != null) {
        PlanFormPage(R.string.plan_change_payday, null, scaffoldPadding, { changing = false }) {
            item { PlanPaydayPage(planning, onSaved = { changing = false }, onPayCycles = { changing = false; showPast = true }) }
        }
        return
    }
    val selected = page?.cycles?.let { all -> all.firstOrNull { it.startTransactionId == selectedStartId } ?: all.firstOrNull() }
    val past = selected?.endEpochMs != null
    val action = when {
        page == null -> null
        past && page.cycles.first().endEpochMs == null -> R.string.payday_back_to_current
        page.daysToPayday == null -> R.string.plan_tell_payday
        else -> R.string.plan_change_payday
    }
    PlanSubPage(R.string.payday_title, paydayHead(page, selected), scaffoldPadding, onCalendar, action, {
        if (action == R.string.payday_back_to_current) { selectedStartId = null; filter = CycleFilter.ALL } else changing = true
    }, "payday-list") {
        if (failed) item {
            Column {
                Text(stringResource(R.string.payday_failed), color = MaterialTheme.colorScheme.error)
                TextButton(onClick = { retry++ }) { Text(stringResource(R.string.planning_again)) }
            }
        }
        if (page == null) {
            if (!failed) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
            return@PlanSubPage
        }
        val dots = if (past) null else paydayDots(selected?.startEpochMs, page.nowMs, page.paydayMs, page.dueBills)
        if (dots != null) item { PaydayDotGrid(dots) }
        val ledger = page.snapshot
        if (selected == null || ledger == null) item {
            Surface(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceVariant) {
                Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(stringResource(R.string.payday_first_title), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(stringResource(R.string.payday_first_line), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Button(onSalaryClick, Modifier.heightIn(min = PesaDesignTokens.minimumTouchTarget)) { Text(stringResource(R.string.payday_add_salary)) }
                }
            }
        } else {
            val transfers = ledger.trustedTransactions.filter { it.direction == "TRANSFER" && it.relationType != TransactionStore.RELATION_REFUND }
            val savedMinor = CheckedMoney.orNull { transfers.checkedMoneySumOf { ConceptLedgerPolicy.savingsDelta(it, page.accountTypes) } }
            val investedMinor = CheckedMoney.orNull { transfers.filter { it.category == "INVESTMENT" }.checkedMoneySumOf { it.amountMinor } }
            val debtMinor = CheckedMoney.orNull { transfers.filter { it.category == "DEBT_LOAN" }.checkedMoneySumOf { it.amountMinor } }
            val money = if (savedMinor == null || investedMinor == null || debtMinor == null) null else cycleMoney(
                ledger.summary.incomeMinor, ledger.summary.spentMinor, ledger.summary.feesMinor, savedMinor, investedMinor,
                debtMinor, ledger.summary.lentMinor)
            item {
                if (money != null) CycleMoneyBlock(money)
                else Text(stringResource(R.string.cycle_no_total), color = MaterialTheme.colorScheme.onSurfaceVariant)
                val waiting = ledger.summary.needsReviewCount
                if (waiting > 0) Text(pluralStringResource(R.plurals.cycle_reviews_left_out, waiting, waiting), Modifier.padding(top = 6.dp),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            item {
                PlanLinkRow(stringResource(R.string.cycle_more), stringResource(R.string.cycle_more_line)) { showMore = !showMore }
                if (showMore) {
                    PlanFactRow(stringResource(R.string.cycle_between_accounts), KesMoneyFormat.number(ledger.summary.transferMinor))
                    PlanFactRow(stringResource(R.string.cycle_carried), KesMoneyFormat.number(selected.carryoverMinor))
                    val withCarried = if (savedMinor == null || investedMinor == null || debtMinor == null) null else CheckedMoney.orNull {
                        CheckedMoney.total(selected.carryoverMinor, ledger.summary.netMinor, CheckedMoney.negate(savedMinor),
                            CheckedMoney.negate(investedMinor), CheckedMoney.negate(debtMinor))
                    }
                    PlanFactRow(stringResource(R.string.cycle_with_carried), withCarried?.let(KesMoneyFormat::number)
                        ?: stringResource(R.string.cycle_unknown), last = page.previous == null)
                    page.previous?.let { PlanFactRow(stringResource(R.string.cycle_spent_before), KesMoneyFormat.number(it.summary.spentMinor), last = true) }
                    TextButton(onClick = { showHelp = true }) { Text(stringResource(R.string.cycle_how)) }
                }
            }
        }
        val others = page.cycles.filter { it.startTransactionId != selected?.startTransactionId }
        if (others.isNotEmpty()) item {
            PlanLinkRow(stringResource(R.string.plan_past_cycles), stringResource(R.string.payday_past_line)) { showPast = !showPast }
        }
        if (showPast) items(others, key = { "cycle-${it.startTransactionId}" }) { cycle ->
            PlanFactRow(cycleDates(cycle), stringResource(R.string.cycle_show)) {
                selectedStartId = cycle.startTransactionId; filter = CycleFilter.ALL; showPast = false
            }
        }
        item { PlanLinkRow(stringResource(R.string.plan_salary), stringResource(R.string.payday_salary_line), onSalaryClick) }
        if (selected != null && ledger != null) {
            item { PlanPageHeading(stringResource(R.string.cycle_activity)) }
            item { CycleFilters(filter) { filter = it } }
            val incomeIds = activityTrustedIncomeIds(ledger)
            val rows = ledger.transactions.filter {
                when (filter) {
                    CycleFilter.ALL -> true
                    CycleFilter.SPENDING -> it.direction == "EXPENSE"
                    CycleFilter.INCOME -> it.id in incomeIds
                    CycleFilter.TRANSFERS -> it.direction == "TRANSFER"
                }
            }
            if (rows.isEmpty()) item { Text(stringResource(R.string.cycle_nothing_here), color = MaterialTheme.colorScheme.onSurfaceVariant) }
            rows.groupBy { planDay(it.occurredAtEpochMs) }.forEach { (day, transactions) ->
                item(key = "date-$day") {
                    Text(planDate(transactions.first().occurredAtEpochMs, "EEE d MMMM"), Modifier.semantics { heading() },
                        style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                items(transactions, key = { it.id }) { transaction ->
                    CycleTransactionRow(transaction, page.labels[transaction.category]
                        ?: transaction.category.lowercase().replace('_', ' ').replaceFirstChar { it.uppercase() }) { onTransactionClick(transaction.id) }
                }
            }
        }
    }
    if (showHelp) AlertDialog(onDismissRequest = { showHelp = false }, title = { Text(stringResource(R.string.cycle_how)) },
        text = { Text(stringResource(R.string.cycle_how_text)) },
        confirmButton = { TextButton(onClick = { showHelp = false }) { Text(stringResource(R.string.cycle_got_it)) } })
}

@Composable
private fun cycleDates(cycle: PayCycle): String = stringResource(R.string.cycle_dates, planDate(cycle.startEpochMs, "d MMM"),
    cycle.endEpochMs?.let { planDate(it - 1L, "d MMM yyyy") } ?: stringResource(R.string.plan_road_today))

@Composable
private fun paydayHead(page: CyclePageData?, selected: PayCycle?): PlanPageHead {
    val until = stringResource(R.string.payday_until)
    if (page == null) return PlanPageHead(until, stringResource(R.string.payday_loading), "")
    val ended = selected?.endEpochMs
    if (ended != null) {
        val days = (planDay(ended) - planDay(selected.startEpochMs)).toInt().coerceAtLeast(1)
        return PlanPageHead(stringResource(R.string.payday_past_cycle), pluralStringResource(R.plurals.payday_days, days, days), cycleDates(selected))
    }
    val left = page.daysToPayday
    val at = page.paydayMs
    if (left == null || at == null) return PlanPageHead(until, stringResource(R.string.payday_no_date), stringResource(R.string.payday_no_date_line))
    return PlanPageHead(until, if (left == 0) stringResource(R.string.payday_today) else pluralStringResource(R.plurals.payday_days, left, left),
        planDate(at, "EEE d MMMM"))
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CycleFilters(chosen: CycleFilter, onChoose: (CycleFilter) -> Unit) =
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        CycleFilter.entries.forEach { choice ->
            FilterChip(selected = chosen == choice, onClick = { onChoose(choice) }, label = { Text(stringResource(choice.label)) },
                colors = FilterChipDefaults.filterChipColors(selectedContainerColor = MaterialTheme.colorScheme.primary,
                    selectedLabelColor = MaterialTheme.colorScheme.onPrimary))
        }
    }

@Composable
private fun CycleTransactionRow(transaction: StoredTransaction, category: String, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    val income = transaction.direction == "INCOME"
    val name = transaction.counterparty?.takeIf { it.isNotBlank() && it != transaction.category } ?: category
    val state = when {
        transaction.reviewState == "EXCLUDED" -> stringResource(R.string.cycle_excluded)
        transaction.reviewState == "NEEDS_REVIEW" || transaction.cycleCandidateReason != null -> stringResource(R.string.cycle_needs_review)
        else -> null
    }
    Row(Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).heightIn(min = PesaDesignTokens.bottomBarHeight),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PesaDesignTokens.sectionGap)) {
        CategoryMark(categoryIconVisual(category))
        Column(Modifier.weight(1f)) {
            Text(name, color = scheme.onSurface, style = type.titleSmall, fontWeight = FontWeight.Bold)
            Text(listOfNotNull(category, state).joinToString(". "), color = scheme.onSurfaceVariant, style = type.bodySmall)
        }
        Text((if (income) "+" else if (transaction.direction == "TRANSFER") "" else KesMoneyFormat.MINUS) + KesMoneyFormat.number(transaction.amountMinor),
            color = if (income) planGood() else scheme.onSurface, style = type.titleSmall, fontWeight = FontWeight.Bold)
    }
}
