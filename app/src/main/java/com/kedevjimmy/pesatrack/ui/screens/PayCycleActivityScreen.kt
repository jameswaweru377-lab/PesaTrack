package com.kedevjimmy.pesatrack.ui.screens

import com.kedevjimmy.pesatrack.ui.theme.PremiumVisualTokens
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.NorthEast
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material.icons.rounded.SouthWest
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kedevjimmy.pesatrack.data.local.*
import com.kedevjimmy.pesatrack.domain.model.CheckedMoney
import com.kedevjimmy.pesatrack.domain.model.checkedMoneySumOf
import com.kedevjimmy.pesatrack.ui.components.ConceptEmeraldHero
import com.kedevjimmy.pesatrack.ui.components.ConceptMetricTile
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Locale

@Composable
internal fun SpendingPeriodSelector(payCycle: Boolean, onCalendar: () -> Unit, onPayCycle: () -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(selected = !payCycle, onClick = onCalendar, label = { Text("Calendar month") }, modifier = Modifier.weight(1f))
        FilterChip(selected = payCycle, onClick = onPayCycle, label = { Text("Pay cycle") }, modifier = Modifier.weight(1f))
    }
}

@Composable
internal fun PayCycleActivityScreen(scaffoldPadding: PaddingValues, onCalendar: () -> Unit,
    onSalaryClick: () -> Unit, onTransactionClick: (Long) -> Unit) {
    val context = LocalContext.current
    var accountTypes by remember { mutableStateOf<Map<String, com.kedevjimmy.pesatrack.domain.model.AccountType>>(emptyMap()) }
    val revision by LedgerUpdateBus.state.collectAsState()
    var cycles by remember { mutableStateOf(emptyList<PayCycle>()) }
    var selectedStartId by rememberSaveable { mutableStateOf<Long?>(null) }
    var snapshot by remember { mutableStateOf<ActivityLedgerSnapshot?>(null) }
    var previous by remember { mutableStateOf<ActivityLedgerSnapshot?>(null) }
    var planningSnapshot by remember { mutableStateOf<PayCycleSnapshot?>(null) }
    var categoryLabels by remember { mutableStateOf(emptyMap<String, String>()) }
    var error by remember { mutableStateOf<String?>(null) }
    var retry by remember { mutableIntStateOf(0) }
    var loading by remember { mutableStateOf(true) }
    var filter by rememberSaveable { mutableStateOf("All") }
    var showHelp by remember { mutableStateOf(false) }
    var showCycleBreakdown by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(revision.revision, selectedStartId, retry) {
        loading = true; error = null
        try {
            val loadedAccountTypes = withContext(Dispatchers.IO) {
                AccountStore.get(context).listAccounts(false).associate { it.id to it.type }
            }
            val data = withContext(Dispatchers.IO) {
                val all = PayCycleStore.get(context).listCycles()
                val store = TransactionStore.get(context)
                val selected = all.firstOrNull { it.startTransactionId == selectedStartId } ?: all.firstOrNull()
                val prior = all.getOrNull(all.indexOf(selected) + 1)
                val now = System.currentTimeMillis()
                CyclePageData(
                    all,
                    selected?.let {
                        store.activitySnapshotBetween(
                            it.startEpochMs,
                            it.endEpochMs ?: (now + 1)
                        )
                    },
                    prior?.let {
                        store.activitySnapshotBetween(
                            it.startEpochMs,
                            it.endEpochMs ?: (now + 1),
                            performMaintenance = false
                        )
                    },
                    CategoryStore.get(context).all().associate {
                        it.id to it.label
                    },
                    PayCycleStore.get(context).snapshot(now)
                )
            }
            cycles = data.cycles; snapshot = data.snapshot; previous = data.previous; categoryLabels = data.labels
            planningSnapshot = data.planning
            accountTypes = loadedAccountTypes
        } catch (cancelled: CancellationException) { throw cancelled
        } catch (exception: Exception) {
            android.util.Log.e("PesaTrackActivity", "Could not load salary cycle")
            error = "Couldn't load this pay cycle. Please retry."
        } finally { loading = false }
    }
    val selected = cycles.firstOrNull { it.startTransactionId == selectedStartId } ?: cycles.firstOrNull()
    val index = cycles.indexOf(selected)
    val currentPlanning = planningSnapshot?.takeIf {
        it.cycle?.startTransactionId == selected?.startTransactionId
    }
    LazyColumn(Modifier.fillMaxSize().padding(scaffoldPadding), contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onCalendar) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back to Plan")
                }
                Column(Modifier.weight(1f)) {
                    Text("Pay cycle", style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                    if (selected != null) Text(
                        salaryDisplayDate(selected.startEpochMs) + " – " +
                            (selected.endEpochMs?.let(::salaryDisplayDate) ?: "Now"),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                IconButton(onClick = { showHelp = true }) { Icon(Icons.Rounded.Info, "How pay cycles work") }
            }
        }
        if (loading) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
        error?.let { item { Text(it); Button(onClick = { retry++ }) { Text("Try again") } } }
        if (!loading && error == null && selected == null) item {
            SalarySection("Start your first pay cycle") {
                Text("Add a salary you've received. Future matching messages can start the next cycle automatically.")
                Button(onClick = onSalaryClick) { Text("Add salary") }
            }
        }
        if (selected != null && !loading && error == null) {
            item { SelectedPayCycleTimeline(selected,
                currentPlanning?.estimatedDaysRemaining) }
            snapshot?.let { ledger ->
                item {
                    val transfers = ledger.trustedTransactions.filter {
                        it.direction == "TRANSFER" && it.relationType != TransactionStore.RELATION_REFUND
                    }
                    val savedMinor = CheckedMoney.orNull { transfers.checkedMoneySumOf { ConceptLedgerPolicy.savingsDelta(it, accountTypes) } }
                    val investedMinor = CheckedMoney.orNull { transfers.filter { it.category == "INVESTMENT" }.checkedMoneySumOf { it.amountMinor } }
                    val debtMinor = CheckedMoney.orNull { transfers.filter { it.category == "DEBT_LOAN" }.checkedMoneySumOf { it.amountMinor } }
                    val surplus = if (savedMinor == null || investedMinor == null || debtMinor == null) null
                        else CheckedMoney.orNull { CheckedMoney.total(ledger.summary.netMinor,
                            CheckedMoney.negate(savedMinor), CheckedMoney.negate(investedMinor), CheckedMoney.negate(debtMinor)) }

                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        val setAside = currentPlanning?.let {
                            CheckedMoney.orNull { CheckedMoney.total(it.savingsMinor,
                                it.remainingCommitmentsMinor, it.userProtectedMinor) }
                        } ?: savedMinor
                        SelectedPayCycleSnapshot(
                            income = salaryMoney(ledger.summary.incomeMinor),
                            expenses = salaryMoney(ledger.summary.spentMinor),
                            setAside = setAside?.let(::salaryMoney) ?: "Unavailable",
                            available = currentPlanning?.availableToLiveMinor?.let(::salaryMoney),
                            footnote = if (currentPlanning != null)
                                "Planning amount after fees, commitments and recorded adjustments; not an account balance."
                            else "Historical cycle: no verified available-to-plan snapshot."
                        )
                        Row(Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                enabled = index + 1 < cycles.size,
                                onClick = {
                                    selectedStartId = cycles[index + 1].startTransactionId
                                    filter = "All"
                                }, modifier = Modifier.weight(1f)) { Text("Previous cycles") }
                            OutlinedButton(onClick = onSalaryClick,
                                modifier = Modifier.weight(1f)) { Text("Edit payday") }
                        }
                        if (ledger.summary.needsReviewCount > 0) {
                            Text("${ledger.summary.needsReviewCount} pending reviews are excluded from totals",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Surface(
                            modifier = Modifier.fillMaxWidth().clickable {
                                showCycleBreakdown = !showCycleBreakdown
                            },
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = androidx.compose.foundation.BorderStroke(
                                1.dp, MaterialTheme.colorScheme.outlineVariant
                            )
                        ) {
                            Row(
                                Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Rounded.Info, contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(21.dp))
                                Column(
                                    Modifier.weight(1f).padding(start = 10.dp)
                                ) {
                                    Text("Cycle breakdown", fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface)
                                    Text("Carryover, transfers, fees and accounting",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Icon(
                                    if (showCycleBreakdown) Icons.Rounded.ExpandLess
                                    else Icons.Rounded.ExpandMore,
                                    contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        if (showCycleBreakdown) {
                            VibrantPlanSurface {
                                Text(
                                    "Invested " +
                                        (investedMinor?.let(::salaryMoney) ?: "Unavailable") +
                                        "  •  Debt repayments " +
                                        (debtMinor?.let(::salaryMoney) ?: "Unavailable"),
                                    style = MaterialTheme.typography.bodySmall
                                )
                                Text(
                                    "Fees " + salaryMoney(ledger.summary.feesMinor) +
                                        "  •  Transfers " + salaryMoney(ledger.summary.transferMinor),
                                    style = MaterialTheme.typography.bodySmall
                                )
                                Text("Earlier carryover: " + salaryMoney(selected.carryoverMinor),
                                    style = MaterialTheme.typography.bodySmall)
                                val withCarryover = surplus?.let { value ->
                                    CheckedMoney.orNull {
                                        CheckedMoney.add(selected.carryoverMinor, value)
                                    }
                                }
                                Text(
                                    "With recorded carryover: " +
                                        (withCarryover?.let(::salaryMoney) ?: "Amount unavailable"),
                                    style = MaterialTheme.typography.bodySmall
                                )
                                Text("A planning figure, not an account balance.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                                previous?.let { prior ->
                                    Text(
                                        "Previous cycle spent " + salaryMoney(prior.summary.spentMinor),
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                            }
                        }
                    }
                }
                item { VibrantPlanSectionTitle("Cycle activity") }
                item {
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("All", "Spending", "Income", "Transfers").forEach { choice ->
                            FilterChip(selected = filter == choice, onClick = { filter = choice }, label = { Text(choice) },
                                colors = FilterChipDefaults.filterChipColors(selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer))
                        }
                    }
                }
                val verifiedIncomeIds = activityTrustedIncomeIds(ledger)
                val rows = ledger.transactions.filter {
                    filter == "All" || filter == "Spending" && it.direction == "EXPENSE" ||
                        filter == "Income" && it.id in verifiedIncomeIds || filter == "Transfers" && it.direction == "TRANSFER"
                }
                if (rows.isEmpty()) item { Text("No transactions in this view.", style = MaterialTheme.typography.bodyMedium) }
                rows.groupBy { salaryDisplayDate(it.occurredAtEpochMs) }.forEach { (date, transactions) ->
                    item(key = "date-$date") { Text(date, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    items(transactions, key = { it.id }) { transaction ->
                        CycleTransactionRow(transaction, categoryLabels[transaction.category] ?: transaction.category.lowercase().replace('_', ' ').replaceFirstChar { it.uppercase() }) {
                            onTransactionClick(transaction.id)
                        }
                    }
                }
            }
            item { TextButton(onClick = onSalaryClick) { Text("Salary entries & reminders") } }
        }
    }
    if (showHelp) AlertDialog(onDismissRequest = { showHelp = false }, title = { Text("How pay cycles work") },
        text = { Text("A cycle starts when salary is received and ends when the next salary arrives. Spending includes all your accounts and savings you used. Transfers between your own accounts are separate from spending. Fees are shown separately. Recorded receipt times determine each boundary; manual entries start at the beginning of the chosen day.") },
        confirmButton = { TextButton(onClick = { showHelp = false }) { Text("Got it") } })
}

private data class CyclePageData(val cycles: List<PayCycle>, val snapshot: ActivityLedgerSnapshot?,
    val previous: ActivityLedgerSnapshot?, val labels: Map<String, String>,
    val planning: PayCycleSnapshot)

@Composable
private fun CycleMetric(label: String, minor: Long, modifier: Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(label, style = MaterialTheme.typography.labelSmall)
        Text(salaryMoney(minor), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun CycleTransactionRow(
    transaction: StoredTransaction, category: String, onClick: () -> Unit
) {
    val locale = LocalConfiguration.current.locales[0] ?: Locale.US
    val income = transaction.direction == "INCOME"
    val transfer = transaction.direction == "TRANSFER"
    val label = transaction.counterparty?.takeIf {
        it.isNotBlank() && it != transaction.category
    } ?: category
    val amount = (if(income) "+" else if(transfer) "" else "−") +
        salaryMoney(transaction.amountMinor)
    val detail = category + " · " + SimpleDateFormat("d MMM yyyy",locale)
        .format(transaction.occurredAtEpochMs) +
        if(transaction.reviewState == "EXCLUDED") " · Excluded"
        else if (transaction.reviewState == "NEEDS_REVIEW" ||
            transaction.cycleCandidateReason != null) " · Needs review" else ""
    VibrantPlanSurface {
        VibrantPlanListRow(
            if(income) Icons.Rounded.SouthWest
                else if(transfer) Icons.Rounded.SwapHoriz
                else Icons.Rounded.NorthEast,
            if(income) "mint" else if(transfer) "violet" else "pink",
            label, detail, amount, onClick
        )
    }
}

@Composable
private fun VibrantCycleHero(
    salary: String, spent: String, saved: String, surplus: String,
    salaryMinor: Long, spentMinor: Long, savedMinor: Long?,
    cycleActive: Boolean,
    onSalaryClick: () -> Unit
) {
    val base = salaryMinor.takeIf { it > 0L }?.toDouble()
    val rawSpending = if (base == null) 0.0 else spentMinor.coerceAtLeast(0L) / base
    val rawSavings = if (base == null || savedMinor == null) 0.0
        else savedMinor.coerceAtLeast(0L) / base
    val spending = rawSpending.coerceIn(0.0, 1.0).toFloat()
    val savingWidth = rawSavings.coerceIn(0.0, 1.0 - spending).toFloat()
    Surface(
        shape = RoundedCornerShape(22.dp),
        modifier = Modifier.fillMaxWidth(),
        color = PlanVibrant.violet
    ) {
        Column(
            Modifier.fillMaxWidth().background(Brush.linearGradient(
                listOf(PremiumVisualTokens.forestMid, PlanVibrant.violet, PremiumVisualTokens.coffee)
            )).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(13.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("CONFIRMED SALARY", color = Color.White.copy(alpha = .90f),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold)
                    Text(salary, color = Color.White, fontSize = 27.sp,
                        lineHeight = 33.sp, fontWeight = FontWeight.ExtraBold)
                }
                Column(
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    Surface(
                        color = Color.White.copy(alpha = .17f),
                        shape = RoundedCornerShape(50.dp),
                        border = androidx.compose.foundation.BorderStroke(
                            1.dp, Color.White.copy(alpha = .40f)
                        )
                    ) {
                        Text(
                            if (cycleActive) "Cycle active" else "Completed cycle",
                            Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                            color = Color.White, style = MaterialTheme.typography.labelSmall
                        )
                    }
                    OutlinedButton(
                        onClick = onSalaryClick,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 5.dp),
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = Color.White
                        ),
                        border = androidx.compose.foundation.BorderStroke(
                            1.dp, Color.White.copy(alpha = .68f)
                        )
                    ) {
                        Text("Manage salary", fontSize = 11.sp)
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                CycleSummaryMetric("Spent", spent, Color.White, Modifier.weight(1f))
                CycleSummaryMetric("Saved", saved, Color.White, Modifier.weight(1f))
                CycleSummaryMetric("Cycle surplus", surplus,
                    if (surplus.startsWith(com.kedevjimmy.pesatrack.domain.model.KesMoneyFormat.MINUS) ||
                        surplus.startsWith("-")) Color(0xFFFFBBD0)
                    else Color.White, Modifier.weight(1f))
            }
            Box(
                Modifier.fillMaxWidth().height(9.dp).background(
                    Color.White.copy(alpha = .20f), RoundedCornerShape(50.dp)
                )
            ) {
                Row(Modifier.fillMaxSize()) {
                    if (spending > 0f) Box(
                        Modifier.fillMaxHeight().fillMaxWidth(spending)
                            .background(Color(0xFFFF668B), RoundedCornerShape(50.dp))
                    )
                    if (savingWidth > 0f) Box(
                        Modifier.fillMaxHeight().fillMaxWidth(
                            (savingWidth / (1f - spending)).coerceIn(0f, 1f)
                        ).background(Color(0xFF39DDA5), RoundedCornerShape(50.dp))
                    )
                }
            }
            Text(
                if (base == null) "No confirmed salary base for percentages."
                else "Spent " + (rawSpending * 100).coerceIn(0.0, 9999.0).toInt() +
                    "% of confirmed salary  •  Saved " +
                    (rawSavings * 100).coerceIn(0.0, 9999.0).toInt() + "%",
                color = Color.White.copy(alpha = .90f),
                style = MaterialTheme.typography.labelSmall
            )
            Text(
                "Planning figure, not account balance.",
                color = Color.White.copy(alpha = .84f),
                style = MaterialTheme.typography.labelSmall
            )
        }
    }
}

@Composable
private fun CycleSummaryMetric(label: String, amount: String, amountColor: Color, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, color = Color.White.copy(alpha = .81f), style = MaterialTheme.typography.labelSmall, maxLines = 1)
        Text(amount, color = amountColor, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, maxLines = 2)
    }
}
