package com.kedevjimmy.pesatrack.ui.screens

import com.kedevjimmy.pesatrack.ui.theme.sageAppBackground
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.kedevjimmy.pesatrack.R
import com.kedevjimmy.pesatrack.data.local.BudgetStore
import com.kedevjimmy.pesatrack.data.local.DebtStore
import com.kedevjimmy.pesatrack.data.local.SalaryReceipt
import com.kedevjimmy.pesatrack.data.local.SalaryReceiptRepository
import com.kedevjimmy.pesatrack.ui.theme.PesaDesignTokens
import com.kedevjimmy.pesatrack.ui.theme.WaveStatusBar
import com.kedevjimmy.pesatrack.ui.theme.waveHeader
import com.kedevjimmy.pesatrack.data.local.FinancialProgress
import com.kedevjimmy.pesatrack.data.local.FinancialProgressRepository
import com.kedevjimmy.pesatrack.data.local.LedgerUpdateBus
import com.kedevjimmy.pesatrack.data.local.MonthlyBudget
import com.kedevjimmy.pesatrack.data.local.PayCycleSnapshot
import com.kedevjimmy.pesatrack.data.local.PayCycleStore
import com.kedevjimmy.pesatrack.data.local.RecurringPatternStore
import com.kedevjimmy.pesatrack.data.local.RuleStore
import com.kedevjimmy.pesatrack.domain.model.SmartRule
import com.kedevjimmy.pesatrack.domain.model.TransactionCategory
import com.kedevjimmy.pesatrack.domain.recurring.RecurringPatternCandidate
import com.kedevjimmy.pesatrack.data.local.SalaryForecastRepository
import com.kedevjimmy.pesatrack.domain.rules.MoneyLeftCommitments
import com.kedevjimmy.pesatrack.domain.rules.MoneyLeftPolicy
import com.kedevjimmy.pesatrack.domain.rules.PlanningAvailabilityPolicy
import com.kedevjimmy.pesatrack.domain.rules.PlanSpendableAccount
import com.kedevjimmy.pesatrack.domain.rules.SalaryStage
import com.kedevjimmy.pesatrack.planning.BillSchedules
import com.kedevjimmy.pesatrack.planning.ScheduledBill
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal data class PlanReferenceData(
    val snapshot: PayCycleSnapshot,
    val recurring: List<RecurringPatternCandidate>,
    val budgets: List<MonthlyBudget>,
    val goals: List<SmartRule>,
    val bills: List<ScheduledBill>,
    val financialProgress: FinancialProgress? = null,
    val debts: PlanDebts? = null,
    val salaries: List<SalaryReceipt>? = null,
    val hasBills: Boolean = false,
    val accountBalances: List<PlanSpendableAccount> = emptyList(),
    val moneyLeftCommitments: MoneyLeftCommitments = MoneyLeftCommitments()
)

private enum class PlanPage { OVERVIEW, DETAILS, PAYDAY }

class PlanScreenCache {
    internal var data: PlanReferenceData? = null
    internal var revision: Long = -1L
}

@Composable
fun PlanScreen(
    scaffoldPadding: PaddingValues,
    onBudgetClick: (() -> Unit)? = null,
    onGoalsClick: (() -> Unit)? = null,
    onSalaryClick: (() -> Unit)? = null,
    onBillsClick: (() -> Unit)? = null,
    onPayCycleClick: (() -> Unit)? = null,
    onInsightsClick: (() -> Unit)? = null,
    stateCache: PlanScreenCache? = null,
    onDebtsClick: (() -> Unit)? = null,
    onAddBill: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val store = remember {
        PayCycleStore.get(context)
    }
    val recurringStore = remember {
        RecurringPatternStore.get(context)
    }
    val budgetStore = remember { BudgetStore.get(context) }
    val ruleStore = remember { RuleStore.get(context) }
    val billSchedules = remember { BillSchedules(context) }
    val planScope =
        rememberCoroutineScope()
    val ledgerUpdateState by
        LedgerUpdateBus.state.collectAsState()
    val initialData = remember {
        stateCache?.takeIf { it.revision == ledgerUpdateState.revision }?.data
    }
    var snapshot by remember {
        mutableStateOf(
            initialData?.snapshot ?: emptyPlanSnapshot()
        )
    }
    var accountBalances by remember {
        mutableStateOf(initialData?.accountBalances.orEmpty())
    }
    var moneyLeftCommitments by remember {
        mutableStateOf(initialData?.moneyLeftCommitments ?: MoneyLeftCommitments())
    }
    var recurringSuggestions by remember {
        mutableStateOf<
            List<RecurringPatternCandidate>
        >(initialData?.recurring ?: emptyList())
    }
    var localRefresh by remember {
        mutableStateOf(0)
    }
    // Plan and Bills must use the same confirmed schedule creation flow.
    // Accepting only a recurring Smart Rule does not put a bill on the calendar.
    var billSetupCandidate by remember {
        mutableStateOf<RecurringPatternCandidate?>(null)
    }
    var monthlyBudgets by remember {
        mutableStateOf<List<MonthlyBudget>>(initialData?.budgets ?: emptyList())
    }
    var savingsGoals by remember {
        mutableStateOf<List<SmartRule>>(initialData?.goals ?: emptyList())
    }
    var upcomingBills by remember {
        mutableStateOf<List<ScheduledBill>>(initialData?.bills ?: emptyList())
    }
    var financialProgress by remember {
        mutableStateOf(initialData?.financialProgress)
    }
    var debts by remember { mutableStateOf(initialData?.debts) }
    var salaries by remember { mutableStateOf(initialData?.salaries) }
    var hasBills by remember { mutableStateOf(initialData?.hasBills == true) }
    var page by rememberSaveable { mutableStateOf(PlanPage.OVERVIEW) }
    val amountsHidden by balanceMaskState()
    WaveStatusBar.LightIcons()
    var hasLoaded by remember { mutableStateOf(initialData != null) }
    var loadError by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(
        ledgerUpdateState.revision,
        localRefresh
    ) {
        // Reopening Plan on the same financial revision needs no SQL work.
        // An explicit action or new revision still forces a fresh snapshot.
        if (hasLoaded && !ScreenRefreshPolicy.needsRead(
                stateCache?.revision, ledgerUpdateState.revision, localRefresh
            )) {
            return@LaunchedEffect
        }
        if (hasLoaded) delay(180) // batch closely spaced import notifications
        loadError = null
        val refreshStarted = android.os.SystemClock.elapsedRealtime()
        try {
        val loaded =
            withContext(Dispatchers.IO) {
                // Pay cycles are rebuilt when ledger data changes. Reading Plan
                // should not rebuild the whole cycle graph every time the tab opens.
                val cycle = traceFinancialRead("plan.payCycle") { store.snapshot() }
                val recurring = traceFinancialRead("plan.recurringPatterns") {
                    recurringStore.suggestions(limit = 3)
                }
                val budgets = traceFinancialRead("plan.budgetList") { budgetStore.list() }
                val goals =
                    ruleStore.listRules(enabledOnly = true)
                        .filter {
                            it.category == TransactionCategory.SAVINGS &&
                                (it.plannedAmountMinor ?: 0L) > 0L
                        }
                val progress = try {
                    traceFinancialRead("plan.progress") {
                        FinancialProgressRepository(context).read()
                    }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    null
                }
                val scheduledBills = traceFinancialRead("plan.scheduledBills") {
                    billSchedules.list()
                }
                val accountBalances = try {
                    traceFinancialRead("plan.accountBalances") {
                        readPlanSpendableAccounts(context)
                    }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    android.util.Log.w("PesaTrackPlan", "Account balance read unavailable")
                    emptyList()
                }
                val debts = try {
                    traceFinancialRead("plan.debts") { planDebts(DebtStore.get(context).accounts()) }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    android.util.Log.w("PesaTrackPlan", "Debt read unavailable")
                    null
                }
                val salaries = try {
                    traceFinancialRead("plan.salaries") {
                        val receipts = SalaryReceiptRepository(context)
                        ruleStore.listRules(enabledOnly = true).filter { it.startsPayCycle }
                            .flatMap { receipts.receipts(it.id) }.sortedByDescending { it.receivedAtEpochMs }.take(6)
                    }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    android.util.Log.w("PesaTrackPlan", "Salary read unavailable")
                    null
                }
                PlanReferenceData(
                    snapshot = cycle,
                    recurring = recurring,
                    budgets = budgets,
                    goals = goals,
                    bills = scheduledBills.filter { it.dueThisMonth && it.remainingMinor > 0L },
                    financialProgress = progress,
                    accountBalances = accountBalances,
                    moneyLeftCommitments = SalaryForecastRepository(context)
                        .moneyLeftCommitments(cycle, scheduledBills),
                    debts = debts,
                    salaries = salaries,
                    hasBills = scheduledBills.isNotEmpty()
                )
            }
        snapshot = loaded.snapshot
        accountBalances = loaded.accountBalances
        moneyLeftCommitments = loaded.moneyLeftCommitments
        recurringSuggestions = loaded.recurring
        monthlyBudgets = loaded.budgets
        savingsGoals = loaded.goals
        upcomingBills = loaded.bills
        financialProgress = loaded.financialProgress
        debts = loaded.debts
        salaries = loaded.salaries
        hasBills = loaded.hasBills
        hasLoaded = true
        stateCache?.data = loaded
        stateCache?.revision = ledgerUpdateState.revision
        val elapsed = android.os.SystemClock.elapsedRealtime() - refreshStarted
        if (elapsed > 400L) android.util.Log.i("PesaTrackPerf", "Plan refresh took ${elapsed}ms")
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            loadError = "Could not load your plan. Try again."
        }
    }
    if (!hasLoaded) {
        Column(Modifier.fillMaxSize().waveHeader().padding(scaffoldPadding)) {
            PlanWaveBar(stringResource(R.string.nav_plan))
            Box(Modifier.fillMaxSize().sageAppBackground(phaseTwoCanvasColor())) {
                if (loadError == null) OverviewPlaceholder("Loading Plan")
                if (loadError != null) {
                    Column(Modifier.align(Alignment.Center).padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(loadError.orEmpty())
                        TextButton(onClick = { localRefresh += 1 }) { Text("Retry") }
                    }
                }
            }
        }
        return
    }

    val planningAvailability =
        PlanningAvailabilityPolicy
            .from(
                snapshot
                    .availableToLiveMinor
            )
    BackHandler(enabled = page != PlanPage.OVERVIEW) { page = PlanPage.OVERVIEW }
    val journeyBillRows = upcomingBills.sortedWith(compareBy<ScheduledBill> {
        it.nextDueEpochMs ?: Long.MAX_VALUE
    }.thenBy { it.rule.displayLabel ?: it.rule.name }).map { bill ->
        PlanJourneyBill(
            label = planBillFriendlyName(bill.rule.displayLabel ?: bill.rule.name),
            dueLabel = planBillDueLabel(bill.nextDueEpochMs),
            amount = formatPlanMoney(bill.remainingMinor),
            dueEpochMs = bill.nextDueEpochMs
        )
    }
    val locale = androidx.compose.ui.platform.LocalConfiguration.current.locales[0]
    val now = System.currentTimeMillis()
    val week = planCalendarJourneyWeek(
        todayEpochMs = now,
        dueEpochMs = journeyBillRows.mapNotNull(PlanJourneyBill::dueEpochMs),
        locale = locale,
        timeZone = TimeZone.getDefault()
    )
    val budgetRows = financialProgress?.budgets.orEmpty().filter { it.isCalendarMonthBudget }
    val goalRows = financialProgress?.goals.orEmpty()
    val budgetCalendar = java.util.Calendar.getInstance().apply { timeInMillis = now }
    val monthDays = budgetCalendar.getActualMaximum(java.util.Calendar.DAY_OF_MONTH)
    val budgetPace = planBudgetPace(budgetRows.map { it.saved }, budgetRows.map { it.target }, monthDays)
    val goalSaved = if (goalRows.isEmpty()) null else com.kedevjimmy.pesatrack.domain.model.CheckedMoney.orNull {
        com.kedevjimmy.pesatrack.domain.model.CheckedMoney.sum(goalRows.asSequence().map { it.saved })
    }
    val goalLimit = if (goalRows.isEmpty()) null else com.kedevjimmy.pesatrack.domain.model.CheckedMoney.orNull {
        com.kedevjimmy.pesatrack.domain.model.CheckedMoney.sum(goalRows.asSequence().map { it.target })
    }
    val moneyLeft = MoneyLeftPolicy.calculate(accountBalances, moneyLeftCommitments, now)
    val journey = PlanJourneyView(
        month = SimpleDateFormat("MMMM yyyy", locale).format(Date(now)),
        period = formatPlanPeriod(snapshot),
        available = formatPlanMoney(planningAvailability.availableMinor),
        spendable = moneyLeft.leftMinor?.let(::formatPlanMoney),
        everyday = moneyLeft.everydayMinor?.let(::formatPlanMoney),
        leftBills = moneyLeft.billsMinor?.let(::formatPlanMoney),
        setAside = formatPlanMoney(moneyLeft.setAsideMinor),
        shortfall = moneyLeft.statedShortfallMinor?.let(::formatPlanMoney),
        spendablePartialShort = moneyLeft.partialShort,
        paydayConfirmed = moneyLeft.payday != null,
        spendablePartial = moneyLeft.partial,
        starting = formatPlanMoney(snapshot.startingFundsMinor),
        committed = formatPlanMoney(snapshot.remainingCommitmentsMinor),
        saved = formatPlanMoney(snapshot.savingsMinor),
        received = formatPlanMoney(snapshot.additionalIncomeMinor),
        spent = formatPlanMoney(snapshot.spentMinor),
        fees = formatPlanMoney(snapshot.feesMinor),
        safeToday = moneyLeft.perDayMinor?.let(::formatPlanMoney),
        displayedShares = if (snapshot.cycle != null) planJourneyDisplayedShares(
            snapshot.remainingCommitmentsMinor, snapshot.savingsMinor,
            planningAvailability.availableMinor
        ) else null,
        bills = journeyBillRows,
        week = week
    )

    val payday = moneyLeft.payday?.endEpochMs
    val byMonth = moneyLeft.daysLeftInMonth != null
    // By month the road runs from the 1st to the last day, and stands still on payday.
    val cycleStart = if (byMonth) monthEdge(now, last = false) else moneyLeftCommitments.cycleStartEpochMs
    val roadEnd = if (byMonth) monthEdge(now, last = true) else payday
    val road = remember(roadEnd, cycleStart, moneyLeft.dueBills, planDay(now)) {
        planRoad(now, cycleStart, roadEnd, moneyLeft.dueBills)
    }
    val tiles = PlanTiles(
        budget = budgetPace,
        budgetSpent = budgetRows.map { it.saved },
        hasBudgets = monthlyBudgets.isNotEmpty(),
        goalSaved = goalSaved,
        goalTarget = goalLimit,
        hasGoals = savingsGoals.isNotEmpty() || goalRows.isNotEmpty(),
        debts = debts,
        salaries = salaries
    )
    val overviewList = rememberLazyListState()
    Column(Modifier.fillMaxSize().waveHeader().padding(scaffoldPadding).sageAppBackground(phaseTwoCanvasColor())) {
        PlanWaveBar(
            title = stringResource(when (page) {
                PlanPage.OVERVIEW -> R.string.nav_plan
                PlanPage.DETAILS -> R.string.plan_breakdown
                PlanPage.PAYDAY -> R.string.plan_change_payday
            }),
            slim = if (page != PlanPage.OVERVIEW) null else rememberSlimFigure(overviewList, "plan-hero", stringResource(R.string.home_safe_title),
                moneyLeft.leftMinor?.let { if (amountsHidden) PLAN_MASK else formatPlanMoney(it) }),
            onBack = if (page == PlanPage.OVERVIEW) null else ({ page = PlanPage.OVERVIEW }),
            onPayday = if (page != PlanPage.OVERVIEW) null else ({
                if (payday != null && snapshot.cycle != null && onPayCycleClick != null) onPayCycleClick() else page = PlanPage.PAYDAY
            })
        )
        // Each page keeps its own place in the list.
        key(page) {
            LazyColumn(
                state = if (page == PlanPage.OVERVIEW) overviewList else rememberLazyListState(),
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(
                    start = PesaDesignTokens.screenHorizontalPadding, end = PesaDesignTokens.screenHorizontalPadding,
                    top = if (page == PlanPage.OVERVIEW) 0.dp else 16.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(PesaDesignTokens.cardContentPadding)
            ) {
                if (loadError != null) item(key = "plan-error") {
                    Column {
                        Text("Showing your last loaded plan. ${loadError.orEmpty()}")
                        TextButton(onClick = { localRefresh += 1 }) { Text("Retry") }
                    }
                }
                when (page) {
                    PlanPage.OVERVIEW -> {
                        item(key = "plan-hero") {
                            Box(Modifier.edgeToEdge(PesaDesignTokens.screenHorizontalPadding)) {
                                PlanWaveHero(moneyLeft, road, cycleStart.takeIf { roadEnd != null }, roadEnd, amountsHidden,
                                    late = payday == null && moneyLeftCommitments.salary?.stage == SalaryStage.LATE,
                                    onDetails = { page = PlanPage.DETAILS }, onPayday = { page = PlanPage.PAYDAY })
                            }
                        }
                        item(key = "plan-parts") {
                            PlanWaveParts(moneyLeft, amountsHidden) { page = PlanPage.DETAILS }
                        }
                        item(key = "plan-tiles") {
                            PlanWaveTiles(tiles, amountsHidden,
                                onBudgets = { onBudgetClick?.invoke() }, onGoals = { onGoalsClick?.invoke() },
                                onDebts = { onDebtsClick?.invoke() }, onSalary = { onSalaryClick?.invoke() })
                        }
                        item(key = "plan-bills") {
                            PlanWaveBills(moneyLeft.dueBills, payday != null, hasBills, now, amountsHidden,
                                onBills = { onBillsClick?.invoke() }, onAddBill = { (onAddBill ?: onBillsClick)?.invoke() })
                        }
                        val unexplained = snapshot.unexplainedFundingGapMinor
                        if (recurringSuggestions.isNotEmpty() || unexplained > 0L) item(key = "plan-questions") {
                            PlanWaveQuestions(recurringSuggestions, unexplained, amountsHidden,
                                // Nothing is written until the person confirms amount, cadence and date in the bill sheet.
                                onAdd = { billSetupCandidate = it },
                                onDismiss = { candidate ->
                                    planScope.launch {
                                        withContext(Dispatchers.IO) { recurringStore.dismiss(candidate) }
                                        localRefresh += 1
                                    }
                                })
                        }
                        item(key = "plan-saying") { SwahiliSaying(R.string.saying_plan, R.string.saying_plan_meaning) }
                    }
                    PlanPage.DETAILS -> {
                        item(key = "calendar-journey-details") {
                            PlanJourneyDetails(
                                data = journey,
                                onOtherMonths = { onInsightsClick?.invoke() },
                                onBills = { onBillsClick?.invoke() },
                                onPayCycle = { onPayCycleClick?.invoke() }
                            )
                        }
                        if (snapshot.cycle != null) item(key = "plan-ledger-breakdown") {
                            VibrantPlanMoneyBreakdown(
                                expanded = true,
                                onToggle = {},
                                startingFunds = formatSignedPlanMoney(snapshot.startingFundsMinor),
                                received = formatSignedPlanMoney(snapshot.additionalIncomeMinor),
                                cashPaid = formatSignedPlanMoney(-snapshot.spentMinor),
                                fees = formatSignedPlanMoney(-snapshot.feesMinor),
                                saved = formatSignedPlanMoney(-snapshot.savingsMinor),
                                committed = formatSignedPlanMoney(-snapshot.remainingCommitmentsMinor),
                                available = formatPlanMoney(planningAvailability.availableMinor)
                            )
                        }
                    }
                    PlanPage.PAYDAY -> item(key = "plan-payday") {
                        PlanPaydayPage(snapshot, onSaved = { page = PlanPage.OVERVIEW },
                            onPayCycles = { onPayCycleClick?.invoke() })
                    }
                }
            }
        }
    }

    billSetupCandidate?.let { candidate ->
        SuggestedBillSheet(candidate, onDismiss = {
            billSetupCandidate = null
            // Re-read the explicit bill schedule, even when save updates only
            // local prefs. Closing an unmodified sheet is harmless.
            localRefresh += 1
        })
    }
}

private fun formatPlanPeriod(snapshot: PayCycleSnapshot): String {
    val cycle = snapshot.cycle ?: return "Current pay cycle"
    val endMs = cycle.endEpochMs
    val estimated = if (endMs == null && snapshot.estimatedDaysRemaining != null) {
        java.util.Calendar.getInstance().apply {
            add(java.util.Calendar.DAY_OF_YEAR,
                snapshot.estimatedDaysRemaining!!.coerceIn(0, 120))
        }.timeInMillis
    } else null
    val end = endMs ?: estimated
    return if (end != null) {
        val start = SimpleDateFormat("d MMM", Locale.getDefault()).format(Date(cycle.startEpochMs))
        val finish = SimpleDateFormat("d MMM yyyy", Locale.getDefault()).format(Date(end))
        "$start – $finish" + if (estimated != null) " est." else ""
    } else {
        SimpleDateFormat("d MMM yyyy", Locale.getDefault()).format(Date(cycle.startEpochMs)) +
            " – next payday"
    }
}


/** Compact payee label; the Bills destination retains the full source identity. */
internal fun planBillFriendlyName(label: String): String =
    label.replace(Regex("\\s+for\\s+account\\b.*$", RegexOption.IGNORE_CASE), "")
        .trim().ifBlank { label }

private fun planBillDueLabel(
    dueEpochMs: Long?
): String {
    if (dueEpochMs == null) {
        return "Due this month"
    }

    val today =
        java.util.Calendar
            .getInstance()
            .apply {
                set(
                    java.util.Calendar.HOUR_OF_DAY,
                    0
                )
                set(
                    java.util.Calendar.MINUTE,
                    0
                )
                set(
                    java.util.Calendar.SECOND,
                    0
                )
                set(
                    java.util.Calendar.MILLISECOND,
                    0
                )
            }
    val due =
        java.util.Calendar
            .getInstance()
            .apply {
                timeInMillis =
                    dueEpochMs
                set(
                    java.util.Calendar.HOUR_OF_DAY,
                    0
                )
                set(
                    java.util.Calendar.MINUTE,
                    0
                )
                set(
                    java.util.Calendar.SECOND,
                    0
                )
                set(
                    java.util.Calendar.MILLISECOND,
                    0
                )
            }

    val label = SimpleDateFormat("d MMM yyyy", Locale.getDefault()).format(Date(dueEpochMs))
    val days = java.util.concurrent.TimeUnit.MILLISECONDS.toDays(
        due.timeInMillis - today.timeInMillis
    )
    return when {
        days < 0L -> "Overdue • $label"
        days == 0L -> "Due today • $label"
        days == 1L -> "Due in 1 day • $label"
        else -> "Due in $days days • $label"
    }
}

private fun formatPlanMoney(minor: Long): String = com.kedevjimmy.pesatrack.domain.model.KesMoneyFormat.amount(minor)

private fun formatSignedPlanMoney(minor: Long): String =
    if (minor == 0L) "+" + com.kedevjimmy.pesatrack.domain.model.KesMoneyFormat.amount(0L) else com.kedevjimmy.pesatrack.domain.model.KesMoneyFormat.signed(minor)

private fun emptyPlanSnapshot(): PayCycleSnapshot =
    PayCycleSnapshot(
        cycle = null,
        startingFundsMinor = 0L,
        additionalIncomeMinor = 0L,
        spentMinor = 0L,
        feesMinor = 0L,
        savingsMinor = 0L,
        remainingCommitmentsMinor = 0L,
        availableToLiveMinor = 0L,
        safeTodayMinor = null,
        estimatedDaysRemaining = null,
        commitments = emptyList(),
        pendingSalary = null
    )
