package com.kedevjimmy.pesatrack.ui.screens

import com.kedevjimmy.pesatrack.ui.theme.sageAppBackground
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kedevjimmy.pesatrack.data.local.BudgetStore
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
import com.kedevjimmy.pesatrack.domain.recurring.RecurringPatternConfidence
import com.kedevjimmy.pesatrack.data.local.SalaryForecastRepository
import com.kedevjimmy.pesatrack.domain.rules.MoneyLeftCommitments
import com.kedevjimmy.pesatrack.domain.rules.MoneyLeftPolicy
import com.kedevjimmy.pesatrack.domain.rules.PlanningAvailabilityPolicy
import com.kedevjimmy.pesatrack.domain.rules.PlanSpendableAccount
import com.kedevjimmy.pesatrack.planning.BillSchedules
import com.kedevjimmy.pesatrack.planning.ScheduledBill
import com.kedevjimmy.pesatrack.ui.components.IconBubble
import com.kedevjimmy.pesatrack.ui.components.FundingGapCard
import com.kedevjimmy.pesatrack.ui.components.PesaCard
import com.kedevjimmy.pesatrack.ui.components.SectionHeader
import com.kedevjimmy.pesatrack.ui.components.SmallStatusPill
import com.kedevjimmy.pesatrack.ui.components.pesaToneContainer
import com.kedevjimmy.pesatrack.ui.components.pesaToneContent
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal data class PlanBillProgress(
    val paidMinor: Long,
    val expectedMinor: Long
)

internal data class PlanReferenceData(
    val snapshot: PayCycleSnapshot,
    val recurring: List<RecurringPatternCandidate>,
    val budgets: List<MonthlyBudget>,
    val goals: List<SmartRule>,
    val bills: List<ScheduledBill>,
    val financialProgress: FinancialProgress? = null,
    val billProgress: PlanBillProgress? = null,
    val accountBalances: List<PlanSpendableAccount> = emptyList(),
    val moneyLeftCommitments: MoneyLeftCommitments = MoneyLeftCommitments()
)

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
    var billProgress by remember {
        mutableStateOf(initialData?.billProgress)
    }
    var showPlanDetails by remember {
        mutableStateOf(false)
    }
    var showFundingEvidence by remember { mutableStateOf(false) }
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
                // One canonical schedule read provides both upcoming items and real
                // payment progress. An unknown due date is never assumed paid.
                val monthBills = scheduledBills.filter {
                    it.dueThisMonth && it.expectedMinor > 0L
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
                    billProgress = monthBills.takeIf { it.isNotEmpty() }?.let { items ->
                        PlanBillProgress(
                            paidMinor = items.sumOf {
                                it.paidMinor.coerceIn(0L, it.expectedMinor)
                            },
                            expectedMinor = items.sumOf { it.expectedMinor }
                        )
                    }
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
        billProgress = loaded.billProgress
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
        Box(Modifier.fillMaxSize().padding(scaffoldPadding)
            .sageAppBackground(phaseTwoCanvasColor())) {
            if (loadError == null) OverviewPlaceholder("Loading Plan")
            if (loadError != null) {
                Column(Modifier.align(Alignment.Center).padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(loadError.orEmpty())
                    TextButton(onClick = { localRefresh += 1 }) { Text("Retry") }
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
    BackHandler(enabled = showPlanDetails) { showPlanDetails = false }
    val journeyBillRows = upcomingBills.sortedWith(compareBy<ScheduledBill> {
        it.nextDueEpochMs ?: Long.MAX_VALUE
    }.thenBy { it.rule.displayLabel ?: it.rule.name }).map { bill ->
        PlanJourneyBill(
            label = planBillFriendlyName(bill.rule.displayLabel ?: bill.rule.name),
            dueLabel = planBillDueLabel(bill.nextDueEpochMs),
            amount = formatPlanMoney(bill.remainingMinor),
            dueEpochMs = bill.nextDueEpochMs,
            paymentState = when {
                bill.expectedMinor > 0L && bill.remainingMinor <= 0L -> com.kedevjimmy.pesatrack.R.string.phase3_bill_matched
                bill.paidMinor > 0L -> com.kedevjimmy.pesatrack.R.string.phase3_bill_partial
                else -> com.kedevjimmy.pesatrack.R.string.phase3_bill_pending
            }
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
    val monthDay = budgetCalendar.get(java.util.Calendar.DAY_OF_MONTH)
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
        hasCycle = snapshot.cycle != null,
        available = formatPlanMoney(planningAvailability.availableMinor),
        spendable = moneyLeft.leftMinor?.let(::formatPlanMoney),
        everyday = moneyLeft.everydayMinor?.let(::formatPlanMoney),
        leftBills = moneyLeft.billsMinor?.let(::formatPlanMoney),
        setAside = formatPlanMoney(moneyLeft.setAsideMinor),
        shortfall = moneyLeft.statedShortfallMinor?.let(::formatPlanMoney),
        spendablePartialShort = moneyLeft.partialShort,
        paydayConfirmed = moneyLeft.daysToPayday != null,
        liquid = moneyLeft.accounts.liquidMinor?.let(::formatPlanMoney),
        totalAccounts = moneyLeft.accounts.totalAccountsMinor?.let(::formatPlanMoney),
        protectedSavings = moneyLeft.accounts.protectedMinor?.let(::formatPlanMoney),
        spendableNeedsReview = moneyLeft.needsReview,
        spendablePartial = moneyLeft.partial,
        starting = formatPlanMoney(snapshot.startingFundsMinor),
        committed = formatPlanMoney(snapshot.remainingCommitmentsMinor),
        billsTotal = planUpcomingBillsTotalMinor(upcomingBills.map { it.remainingMinor })
            ?.let(::formatPlanMoney),
        saved = formatPlanMoney(snapshot.savingsMinor),
        received = formatPlanMoney(snapshot.additionalIncomeMinor),
        spent = formatPlanMoney(snapshot.spentMinor),
        fees = formatPlanMoney(snapshot.feesMinor),
        safeToday = moneyLeft.perDayMinor?.let(::formatPlanMoney),
        billsPaidPercent = billProgress?.let {
            planProgressPercent(it.paidMinor, it.expectedMinor)
        },
        budgetUsed = budgetPace?.spent?.let(::formatPlanMoney),
        budgetLimit = budgetPace?.limit?.let(::formatPlanMoney),
        budgetPercent = budgetPace?.let { planProgressPercent(it.spent, it.limit) },
        monthlyDailyPace = budgetPace?.plannedPerDay?.let(::formatPlanMoney),
        monthlyBudgetOverLimit = budgetPace?.overLimit == true,
        monthlyPacePercent = budgetPace?.let { planProgressPercent(monthDay.toLong(), monthDays.toLong()) },
        goalSaved = goalSaved?.let(::formatPlanMoney),
        goalTarget = goalLimit?.let(::formatPlanMoney),
        goalPercent = if (goalSaved != null && goalLimit != null)
            planProgressPercent(goalSaved, goalLimit) else null,
        displayedShares = if (snapshot.cycle != null) planJourneyDisplayedShares(
            snapshot.remainingCommitmentsMinor, snapshot.savingsMinor,
            planningAvailability.availableMinor
        ) else null,
        bills = journeyBillRows,
        week = week,
        budgetRows = budgetRows.map {
            PlanJourneyProgressRow(it.name, formatPlanMoney(it.saved), formatPlanMoney(it.target),
                planProgressPercent(it.saved, it.target))
        },
        goalRows = goalRows.map {
            PlanJourneyProgressRow(it.name, formatPlanMoney(it.saved), formatPlanMoney(it.target),
                planProgressPercent(it.saved, it.target))
        }
    )

    LazyColumn(
        modifier = Modifier
            .padding(scaffoldPadding)
            .sageAppBackground(phaseTwoCanvasColor()),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (loadError != null) item {
            Column {
                Text("Showing your last loaded plan. ${loadError.orEmpty()}")
                TextButton(onClick = { localRefresh += 1 }) { Text("Retry") }
            }
        }
        if (showPlanDetails) {
            item(key = "calendar-journey-details") {
                PlanJourneyDetails(
                    data = journey,
                    onBack = { showPlanDetails = false },
                    onOtherMonths = { onInsightsClick?.invoke() },
                    onBills = { onBillsClick?.invoke() },
                    onPayCycle = { onPayCycleClick?.invoke() }
                )
            }
        } else {
            item(key = "calendar-journey-overview") {
                PlanJourneyOverview(
                    onAddBill = onAddBill ?: onBillsClick ?: {},
                    data = journey,
                    onBudget = { onBudgetClick?.invoke() },
                    onGoals = { onGoalsClick?.invoke() },
                    onBills = { onBillsClick?.invoke() },
                    onDetails = { showPlanDetails = true },
                    onSalary = { onSalaryClick?.invoke() },
                    onPayday = { (onPayCycleClick ?: onSalaryClick)?.invoke() }
                )
            }
        }
        if (!showPlanDetails) {
        // Preserve the existing forecasting, recurring-bill confirmation and
        // funding-gap review flows below the new Plan overview.
        item {
            // This card also provides the forecast/payday confirmation flow
            // for people who have not yet recorded a confirmed salary cycle.
            MoneyUntilSalaryCard(snapshot)
        }
        if (
            recurringSuggestions
                .isNotEmpty()
        ) {
            item {
                SectionHeader(
                    "Possible recurring payments"
                )
                Text(
                    "PesaTrack noticed a monthly pattern. Nothing is added to your plan until you confirm it.",
                    modifier =
                        Modifier.padding(
                            top = 4.dp
                        ),
                    style =
                        MaterialTheme
                            .typography
                            .bodySmall,
                    color =
                        MaterialTheme
                            .colorScheme
                            .onSurfaceVariant
                )
            }

            items(
                recurringSuggestions.size
            ) { index ->
                val candidate =
                    recurringSuggestions[
                        index
                    ]
                RecurringSuggestionCard(
                    candidate =
                        candidate,
                    onAdd = {
                        // Defer all writes until the user confirms the amount,
                        // cadence and due date in the existing bill setup sheet.
                        billSetupCandidate = candidate
                    },
                    onDismiss = {
                        planScope.launch {
                            withContext(
                                Dispatchers.IO
                            ) {
                                recurringStore
                                    .dismiss(
                                        candidate
                                    )
                            }
                            localRefresh += 1
                        }
                    }
                )
            }
        }

        val unexplained = snapshot.unexplainedFundingGapMinor
        val shortfall = moneyLeft.statedShortfallMinor ?: 0L
        if (unexplained > 0L || shortfall > 0L) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    VibrantPlanSourceWarning(
                        title = if (unexplained > 0L)
                            "Some spending still needs a source"
                        else "Planned commitments need attention",
                        message = when {
                            unexplained > 0L && shortfall > 0L ->
                                "Review unexplained spending and the calculated planning gap."
                            unexplained > 0L ->
                                "Review unexplained spending to improve your plan."
                            else -> "Your planned commitments exceed recorded available funds."
                        },
                        onClick = { showFundingEvidence = !showFundingEvidence },
                        expanded = showFundingEvidence
                    )
                    if (showFundingEvidence) {
                        if (shortfall > 0L) {
                            VibrantPlanSurface {
                                Text(
                                    "Commitment shortfall: " + formatPlanMoney(shortfall),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    "This is a planning gap, not an account balance.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        if (unexplained > 0L) FundingGapCard(unexplained)
                    }
                }
            }
        }

        } else if (snapshot.cycle != null) {
            item {
                // Keep the complete ledger-derived breakdown under Plan Details.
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

@Composable
private fun RecurringSuggestionCard(
    candidate:
        RecurringPatternCandidate,
    onAdd: () -> Unit,
    onDismiss: () -> Unit
) {
    PesaCard {
        Column(
            modifier =
                Modifier.padding(15.dp),
            verticalArrangement =
                Arrangement.spacedBy(
                    10.dp
                )
        ) {
            Row(
                verticalAlignment =
                    Alignment.CenterVertically
            ) {
                IconBubble(
                    Icons.Rounded.Repeat,
                    size = 42.dp,
                    background =
                        pesaToneContainer(
                            "blue"
                        ),
                    tint =
                        pesaToneContent(
                            "blue"
                        )
                )
                Column(
                    modifier =
                        Modifier
                            .weight(1f)
                            .padding(
                                start = 11.dp
                            )
                ) {
                    Text(
                        candidate.label,
                        style =
                            MaterialTheme
                                .typography
                                .titleMedium
                    )
                    Text(
                        candidate
                            .occurrenceCount
                            .toString() +
                            " payments • about every " +
                            candidate
                                .medianIntervalDays +
                            " days",
                        style =
                            MaterialTheme
                                .typography
                                .bodySmall,
                        color =
                            MaterialTheme
                                .colorScheme
                                .onSurfaceVariant
                    )
                }
                SmallStatusPill(
                    if (
                        candidate.confidence ==
                        RecurringPatternConfidence
                            .HIGH
                    ) {
                        "Strong pattern"
                    } else {
                        "Possible"
                    },
                    if (
                        candidate.confidence ==
                        RecurringPatternConfidence
                            .HIGH
                    ) {
                        "green"
                    } else {
                        "amber"
                    }
                )
            }

            Row(
                modifier =
                    Modifier.fillMaxWidth(),
                verticalAlignment =
                    Alignment.CenterVertically
            ) {
                Column(
                    modifier =
                        Modifier.weight(1f)
                ) {
                    Text(
                        "Typical amount",
                        style =
                            MaterialTheme
                                .typography
                                .labelSmall,
                        color =
                            MaterialTheme
                                .colorScheme
                                .onSurfaceVariant
                    )
                    Text(
                        formatPlanMoney(
                            candidate
                                .typicalAmountMinor
                        ),
                        style =
                            MaterialTheme
                                .typography
                                .titleMedium,
                        fontWeight =
                            FontWeight.Bold
                    )
                }
                Column(
                    horizontalAlignment =
                        Alignment.End
                ) {
                    Text(
                        "Next around",
                        style =
                            MaterialTheme
                                .typography
                                .labelSmall,
                        color =
                            MaterialTheme
                                .colorScheme
                                .onSurfaceVariant
                    )
                    Text(
                        formatPlanDate(
                            candidate
                                .nextExpectedAtEpochMs
                        ),
                        style =
                            MaterialTheme
                                .typography
                                .labelLarge
                    )
                }
            }

            Row(
                modifier =
                    Modifier.fillMaxWidth(),
                horizontalArrangement =
                    Arrangement.End,
                verticalAlignment =
                    Alignment.CenterVertically
            ) {
                TextButton(
                    onClick = onDismiss
                ) {
                    Text("Not recurring")
                }
                Button(
                    onClick = onAdd
                ) {
                    Text("Set up bill")
                }
            }
        }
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
private fun planBillFriendlyName(label: String): String =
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

private fun formatPlanDate(epochMs: Long): String =
    SimpleDateFormat("d MMM yyyy", Locale.getDefault()).format(Date(epochMs))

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
