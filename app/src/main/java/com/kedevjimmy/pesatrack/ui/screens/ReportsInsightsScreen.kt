package com.kedevjimmy.pesatrack.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.kedevjimmy.pesatrack.R
import com.kedevjimmy.pesatrack.domain.model.KesMoneyFormat
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kedevjimmy.pesatrack.data.local.LedgerUpdateBus
import com.kedevjimmy.pesatrack.ui.components.IconBubble
import com.kedevjimmy.pesatrack.ui.components.PesaCard
import com.kedevjimmy.pesatrack.ui.components.SmallStatusPill
import com.kedevjimmy.pesatrack.ui.theme.PesaDesignTokens
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Date
import java.util.Locale
import java.text.SimpleDateFormat
import kotlin.math.max
import kotlin.math.ceil

/** Approved Reports & Insights Design 2; data stays owned by the existing Activity ledger. */
@Composable
fun ReportsInsightsScreen(
    scaffoldPadding: PaddingValues,
    onBack: () -> Unit,
    onReviewClick: () -> Unit = {},
    onPaycheckClick: () -> Unit = {},
    onTransactionClick: (Long) -> Unit = {},
    onStory: (ofYear: Boolean, atMs: Long) -> Unit = { _, _ -> }
) {
    val context = LocalContext.current
    val errorMessage = stringResource(R.string.rpt_error)
    val revision by LedgerUpdateBus.state.collectAsState()
    val scope = rememberCoroutineScope()
    var period by rememberSaveable { mutableStateOf(ReportPeriod.MONTH) }
    var selectedEpochMs by rememberSaveable { mutableLongStateOf(System.currentTimeMillis()) }
    // Where a month was opened from, so going back returns to that list.
    var openedFrom by rememberSaveable { mutableStateOf<ReportPeriod?>(null) }
    var openedFromMs by rememberSaveable { mutableLongStateOf(0L) }
    var notSorted by rememberSaveable { mutableStateOf(false) }
    var queue by remember { mutableStateOf<SortQueue?>(null) }
    var sorting by remember { mutableStateOf(false) }
    var sortMessage by remember { mutableStateOf<String?>(null) }
    var data by remember { mutableStateOf<ReportsInsightData?>(null) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var retry by remember { mutableIntStateOf(0) }
    var reviewType by remember { mutableStateOf<ReportReviewType?>(null) }
    var expandedCategories by remember { mutableStateOf(false) }
    var receiptMonth by rememberSaveable { mutableStateOf<Long?>(null) }

    val overviewScroll = rememberLazyListState()
    val detailScroll = rememberLazyListState()
    BackHandler(enabled = expandedCategories && reviewType == null) { expandedCategories = false }

    val reportAnchor = remember(period, selectedEpochMs) { reportPeriodRange(period, selectedEpochMs).startEpochMs }
    val reader = remember(context) { ReportsInsightsReader(context.applicationContext) }
    LaunchedEffect(revision.revision, period, reportAnchor, retry) {
        val requestedRevision = revision.revision
        data = null
        loadError = null
        try {
            val loaded = withContext(Dispatchers.IO) { reader.load(period, selectedEpochMs) }
            if (LedgerUpdateBus.state.value.revision == requestedRevision) data = loaded
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            android.util.Log.e("PesaTrackReports", "Could not load reports")
            loadError = errorMessage
        }
    }

    val amountsHidden = balanceMaskState().value
    val current = data
    val largest = remember(current) { reportLargestExpenses(current?.reviewCandidates.orEmpty()) }
    val unsorted = remember(current) { current?.let { unsortedPayees(it.reviewCandidates) } }
    val broad = remember(current) { reportBroadCategoryExpenses(current?.reviewCandidates.orEmpty()) }
    if (reviewType != null) {
        ReportExpenseReviewSheet(
            type = reviewType ?: return,
            rows = when (reviewType) {
                ReportReviewType.LARGEST -> largest
                else -> broad
            },
            periodLabel = current?.range?.label.orEmpty(),
            onDismiss = { reviewType = null },
            onTransactionClick = { id -> reviewType = null; onTransactionClick(id) }
        )
    }
    if (receiptMonth != null) {
        MonthReceiptPage(scaffoldPadding, { receiptMonth = null }, receiptMonth ?: return)
        return
    }
    fun choose(next: ReportPeriod) { period = next; openedFrom = null }
    val rowOfMonths = period == ReportPeriod.SIX_MONTHS || period == ReportPeriod.YEAR
    val choices = @Composable {
        WaveChoices(listOf(ReportPeriod.MONTH to stringResource(R.string.stm_month), ReportPeriod.SIX_MONTHS to stringResource(R.string.stm_six),
            ReportPeriod.YEAR to stringResource(R.string.stm_year)), period, ::choose)
    }
    val sorter = queue
    if (sorter != null) {
        val failed = stringResource(R.string.rpt_sort_failed)
        val forgotten = stringResource(R.string.rpt_not_remembered)
        fun next(message: String?) {
            sortMessage = message
            queue = if (sorter.at < sorter.payees.lastIndex) sorter.copy(at = sorter.at + 1) else null
        }
        SortPayeePage(sorter, sorting, sortMessage, scaffoldPadding, { queue = null; sortMessage = null }, { next(null) }, onTransactionClick) { payee, group, remember ->
            sorting = true
            scope.launch {
                try {
                    val remembered = withContext(Dispatchers.IO) { TransactionCategoryDecisions(context.applicationContext).classifyTogether(payee.payments.map { it.id }, group, remember) }
                    next(forgotten.takeIf { remember && !remembered })
                } catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled }
                catch (_: Exception) { sortMessage = failed }
                finally { sorting = false }
            }
        }
        return
    }
    val range = remember(period, selectedEpochMs) { reportPeriodRange(period, selectedEpochMs) }
    if (notSorted) {
        NotSortedPage(unsorted, loadError != null, range.label, choices, scaffoldPadding, { notSorted = false }, { retry++ }) { at ->
            sortMessage = null
            queue = SortQueue(unsorted.orEmpty(), current?.spendingGroups.orEmpty(), at)
        }
        return
    }
    val step = { forward: Boolean -> reportStep(period, selectedEpochMs, forward, System.currentTimeMillis()) }
    val goBack = {
        val from = openedFrom
        if (from == null) onBack() else { period = from; selectedEpochMs = openedFromMs; openedFrom = null }
    }
    BackHandler(enabled = openedFrom != null && !expandedCategories && reviewType == null, onBack = goBack)
    val total = current?.totalWithFees
    val label = when {
        expandedCategories -> stringResource(R.string.rpt_spent_in, range.label)
        period == ReportPeriod.SIX_MONTHS -> stringResource(R.string.rpt_spent_six)
        period == ReportPeriod.YEAR -> stringResource(R.string.rpt_spent_year, range.label)
        else -> stringResource(R.string.rpt_spent)
    }
    val head = when {
        current == null -> PlanPageHead("", "", stringResource(if (loadError == null) R.string.rpt_loading else R.string.rpt_error))
        amountsHidden -> PlanPageHead(label, PLAN_MASK, stringResource(R.string.phase2_amounts_hidden))
        else -> PlanPageHead(label, total?.let(KesMoneyFormat::amount) ?: stringResource(R.string.home_unavailable), reportHeadLine(current, period))
    }
    // Beside the title there is no room for arrows when the text is large.
    val arrowsBelow = planLargeText()
    val bars = current?.months.orEmpty().takeIf { rowOfMonths && !amountsHidden && it.any { month -> month.totalMinor != null } }.orEmpty()
    WavePage(stringResource(if (expandedCategories) R.string.rpt_categories else R.string.pro_reports), head, scaffoldPadding,
        { if (expandedCategories) expandedCategories = false else goBack() }, null, {}, "reports-page",
        barActions = {
            if (rowOfMonths && !arrowsBelow && !expandedCategories) {
                HeaderArrow(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, R.string.rpt_earlier) { step(false)?.let { selectedEpochMs = it } }
                HeaderArrow(Icons.AutoMirrored.Rounded.KeyboardArrowRight, R.string.rpt_later, step(true)?.let { { selectedEpochMs = it } })
            }
            HideAmountsButton()
        },
        state = if (expandedCategories) detailScroll else overviewScroll,
        scene = when {
            expandedCategories -> null
            !rowOfMonths || arrowsBelow -> ({
                ReportPeriodArrows(range.label, selectedEpochMs, { step(false)?.let { selectedEpochMs = it } }, step(true)?.let { { selectedEpochMs = it } }) { selectedEpochMs = it }
                if (bars.isNotEmpty()) MonthBars(bars)
            })
            bars.isEmpty() -> null
            else -> ({ MonthBars(bars) })
        }) {
        if (!expandedCategories) item(key = "period") { choices() }
        if (loadError != null) {
            item {
                Column {
                    Text(loadError.orEmpty(), color = MaterialTheme.colorScheme.error)
                    TextButton(onClick = { retry++ }) { Text(stringResource(R.string.rpt_retry)) }
                }
            }
        } else if (current == null) {
            item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
        } else if (amountsHidden) {
            item { ShowAmountsButton() }
        } else if (expandedCategories) {
            item { CategoryBreakdown(current, broad.size) { reviewType = ReportReviewType.BROAD } }
            item { ReportsReviewActions(unsorted.orEmpty().sumOf { it.payments.size },
                { reviewType = ReportReviewType.LARGEST }, { notSorted = true }) }
        } else {
            if (current.current.trustedTransactions.isEmpty()) item {
                PesaCard {
                    Column(Modifier.padding(16.dp)) {
                        Text(stringResource(R.string.rpt_none),
                            style = MaterialTheme.typography.bodyMedium)
                        TextButton(onClick = onReviewClick,
                            modifier = Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.rpt_activity)) }
                    }
                }
            }
            if ((period == ReportPeriod.MONTH || period == ReportPeriod.YEAR) && current.current.trustedTransactions.isNotEmpty()) item(key = "story") {
                val year = period == ReportPeriod.YEAR
                StoryCard(if (year) stringResource(R.string.story_card_year, current.range.label) else stringResource(R.string.story_card_month, planDate(current.range.startEpochMs, "MMMM")),
                    stringResource(if (year) R.string.story_card_year_line else R.string.story_card_month_line)) { onStory(year, current.range.startEpochMs) }
            }
            if (rowOfMonths) item(key = "months") {
                MonthList(current.months) { month ->
                    openedFrom = period; openedFromMs = selectedEpochMs
                    period = ReportPeriod.MONTH; selectedEpochMs = month.startMs
                }
            }
            if (current.spending.any { it.second > 0L }) item { ChapatiChart(current.spending) { expandedCategories = true } }
            else item { CategoryEntry(current.topCategory) { expandedCategories = true } }
            if (current.pdfContent.categoryDifferenceMinor != 0L) item {
                Text(current.pdfContent.categoryNote, style = MaterialTheme.typography.bodySmall)
            }
            item {
                val payments = unsorted.orEmpty().sumOf { it.payments.size }
                val waiting = remember(unsorted) { com.kedevjimmy.pesatrack.domain.model.CheckedMoney.orNull {
                    com.kedevjimmy.pesatrack.domain.model.CheckedMoney.sum(unsorted.orEmpty().asSequence().map { it.totalMinor }) } }
                ProfileRows(*listOfNotNull(
                    if (payments == 0) null else ProfileItem(Icons.Rounded.QuestionMark, stringResource(R.string.rpt_not_sorted_biggest),
                        stringResource(R.string.rpt_in_period, pluralStringResource(R.plurals.stm_payments, payments, payments),
                            waiting?.let(KesMoneyFormat::amount) ?: stringResource(R.string.home_unavailable)), { notSorted = true }),
                    if (rowOfMonths) null else ProfileItem(Icons.Rounded.ReceiptLong, stringResource(R.string.rpt_receipt), stringResource(R.string.rpt_receipt_line),
                        { receiptMonth = selectedEpochMs })
                ).toTypedArray())
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                ReportExportButton(current.pdfContent, current.current.trustedTransactions)
            }
            if (current.merchantPayments.isNotEmpty()) item {
                PlanPageHeading(stringResource(R.string.rpt_top_people))
                Text(stringResource(R.string.phase2_top_payees_note), color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall)
                current.merchantPayments.forEach { (name, amount) -> ReportAmount(name, amount) }
            }
            if (current.pace != null) item { EmeraldReportPaceCard(current.pace) }
            // Months have their own bars; a day and a week keep the line through seven days.
            if (!rowOfMonths && period != ReportPeriod.MONTH) item { ReportsTrendCard(current.trend, current.spending,
                hasReviewCandidates = broad.isNotEmpty(), onReviewCategories = { reviewType = ReportReviewType.BROAD }) }
            item { ReportsTopMetrics(current, onReviewClick) }
            if (period == ReportPeriod.YEAR) {
                item { SharedAccountingReportCard(current.annualAccounting) }
            }
            item {
                ProfileRows(
                    ProfileItem(Icons.Rounded.Today, stringResource(R.string.rpt_one_day), stringResource(R.string.rpt_one_day_line), { choose(ReportPeriod.DAY) }),
                    ProfileItem(Icons.Rounded.DateRange, stringResource(R.string.rpt_one_week), stringResource(R.string.rpt_one_week_line), { choose(ReportPeriod.WEEK) }))
            }
            item { ReportsPaycheckEntry(onPaycheckClick) }
            item {
                Text("From trusted Activity entries. Imported statements remain separate " +
                    "until reviewed; transactions needing review are not silently counted.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/** Under the figure: how the month compares, what a usual month costs, or what fees took. */
@Composable
private fun reportHeadLine(data: ReportsInsightData, period: ReportPeriod): String {
    val usual = usualMonth(data.months)
    val before = data.previous?.takeIf { it.trustedTransactions.isNotEmpty() }?.summary?.let { RecordedOutflowPolicy.available(it.spentMinor, it.feesMinor) }
    val now = data.totalWithFees
    val fees = data.pdfContent.feesMinor
    return when {
        usual != null -> stringResource(R.string.rpt_usual_month, KesMoneyFormat.number(usual))
        period == ReportPeriod.MONTH && before != null && now != null -> {
            val month = reportMonthName(data.range.previousStartEpochMs)
            val sameDays = data.comparisonWindow.partial
            when {
                now == before -> stringResource(if (sameDays) R.string.rpt_same_so_far else R.string.rpt_same_as, month)
                now < before -> stringResource(if (sameDays) R.string.rpt_less_so_far else R.string.rpt_less_than, KesMoneyFormat.number(before - now), month)
                else -> stringResource(if (sameDays) R.string.rpt_more_so_far else R.string.rpt_more_than, KesMoneyFormat.number(now - before), month)
            }
        }
        fees > 0L -> stringResource(R.string.rpt_fees_took, KesMoneyFormat.number(fees))
        else -> stringResource(R.string.rpt_no_fees)
    }
}

@Composable
private fun ReportsTopMetrics(data: ReportsInsightData, openActivity: () -> Unit) {
    var expanded by remember(data) { mutableStateOf(false) }
    val summary = data.current.summary
    val previous = data.previous?.summary?.spentMinor
    val window = data.comparisonWindow
    val locale = androidx.core.os.ConfigurationCompat.getLocales(
        androidx.compose.ui.platform.LocalConfiguration.current
    )[0] ?: Locale.ENGLISH
    val dates = SimpleDateFormat("d MMM yyyy, HH:mm", locale)
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            val label = previous?.let { spendingChangeLabel(data.currentSpent, it) }
            val comparison = when {
                previous == null -> stringResource(R.string.rpt_no_previous)
                label == null -> stringResource(R.string.rpt_no_compare)
                previous == data.currentSpent -> stringResource(R.string.rpt_unchanged)
                else -> "Expenses " + label
            }
            Text(comparison, style = MaterialTheme.typography.titleSmall)
            val day = SimpleDateFormat("d MMM yyyy", locale)
            val priorEnd = window.priorEndExclusive
            if (window.partial) Text("Through " + dates.format(Date(window.endExclusive - 1)),
                style = MaterialTheme.typography.bodySmall)
            if (priorEnd != null && previous != null) {
                val end = (if (window.partial) dates else day).format(Date(priorEnd - 1))
                Text("Compared with " + day.format(Date(data.range.previousStartEpochMs)) +
                    " to " + end + " · " + formatKesAmount(previous) + " before fees",
                    style = MaterialTheme.typography.bodySmall)
            }
            TextButton(onClick = { expanded = !expanded }) {
                Text(if (expanded) stringResource(R.string.rpt_hide) else stringResource(R.string.rpt_reconcile))
                Icon(if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, null)
            }
            if (expanded) {
                ReportHero(data)
                val report = data.pdfContent
                report.reconciliation.forEach { (name, value) -> ReportAmount(name, value) }
                Text(report.explanation, style = MaterialTheme.typography.bodySmall)
                Text("Items needing review · " + summary.needsReviewCount)
                Text("Possible duplicate pairs · " + report.duplicatePairs)
                TextButton(onClick = openActivity) { Text(stringResource(R.string.rpt_activity)) }
            }
        }
    }
}

@Composable
private fun ReportAmount(label: String, minor: Long) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        Text(formatKesAmount(minor), style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun ReportsTrendCard(
    values: List<ReportTrendValue>,
    spending: List<Pair<String, Long>>,
    hasReviewCandidates: Boolean,
    onReviewCategories: () -> Unit
) {
    PesaCard {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconBubble(Icons.Rounded.ShowChart)
                Column(Modifier.padding(start = 12.dp)) {
                    Text(stringResource(R.string.rpt_trend), style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold)
                    Text(stringResource(R.string.rpt_daily), style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            if (values.isEmpty() || values.all { it.spentMinor == 0L }) {
                Text(stringResource(R.string.rpt_no_chart),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                ReportsTrendPlot(values)
            }

            val categoryTotal = spending.fold(java.math.BigDecimal.ZERO) { sum, entry ->
                sum.add(java.math.BigDecimal.valueOf(entry.second.coerceAtLeast(0L)))
            }
            val otherMinor = spending.firstOrNull {
                it.first.equals("Other", ignoreCase = true)
            }?.second?.coerceAtLeast(0L) ?: 0L
            val otherShare = if (otherMinor > 0L && categoryTotal.signum() > 0)
                java.math.BigDecimal.valueOf(otherMinor)
                    .multiply(java.math.BigDecimal.valueOf(100L))
                    .divide(categoryTotal, 0, java.math.RoundingMode.DOWN).toInt()
            else 0

            if (otherShare >= 50 && hasReviewCandidates) {
                Surface(color = MaterialTheme.colorScheme.secondaryContainer,
                    shape = RoundedCornerShape(PesaDesignTokens.innerRadius)) {
                    Column(Modifier.fillMaxWidth().padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Rounded.Label, contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSecondaryContainer)
                            Text("$otherShare% of category spending is labelled Other",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSecondaryContainer)
                        }
                        TextButton(onClick = onReviewCategories,
                            modifier = Modifier.heightIn(min = 48.dp)) {
                            Text(stringResource(R.string.rpt_review_categories))
                            Icon(Icons.Rounded.ChevronRight, contentDescription = null)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ReportsTrendPlot(values: List<ReportTrendValue>) {
    val primary = MaterialTheme.colorScheme.primary
    val rule = MaterialTheme.colorScheme.outlineVariant
    val largestMinor = max(1L, values.maxOf { it.spentMinor.coerceAtLeast(0L) })
    val largestKes = largestMinor.toDouble() / 100.0
    val roundToKes = when {
        largestKes < 1_000.0 -> 100.0
        largestKes < 10_000.0 -> 1_000.0
        largestKes < 1_000_000.0 -> 10_000.0
        largestKes < 10_000_000.0 -> 100_000.0
        else -> 1_000_000.0
    }
    val upperKes = ceil(largestKes / roundToKes) * roundToKes
    val large = androidx.compose.ui.platform.LocalDensity.current.fontScale > 1.35f
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(if (large) stringResource(R.string.emerald_chart_axis_max, reportsTrendAxisLabel(upperKes)) else stringResource(R.string.emerald_chart_currency), style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (!large) Column(Modifier.width(44.dp).height(124.dp),
                verticalArrangement = Arrangement.SpaceBetween,
                horizontalAlignment = Alignment.End) {
                for (tick in 3 downTo 0) {
                    Text(reportsTrendAxisLabel(upperKes * tick / 3.0),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            if (!large) Spacer(Modifier.width(8.dp))
            Canvas(Modifier.weight(1f).height(124.dp).semantics {
                contentDescription = "Spending trend: " +
                    values.joinToString { "${it.label}, ${formatKesAmount(it.spentMinor)}" }
            }) {
                val left = 8.dp.toPx()
                val right = size.width - 8.dp.toPx()
                val top = 8.dp.toPx()
                val bottom = size.height - 8.dp.toPx()
                val step = if (values.size > 1) (right - left) / (values.size - 1) else 0f
                val points = values.mapIndexed { index, value ->
                    androidx.compose.ui.geometry.Offset(
                        left + step * index,
                        bottom - ((value.spentMinor.coerceAtLeast(0L).toDouble() /
                            (upperKes * 100.0)) * (bottom - top)).toFloat()
                    )
                }
                for (tick in 0..3) {
                    val y = bottom - tick * (bottom - top) / 3f
                    drawLine(rule,
                        start = androidx.compose.ui.geometry.Offset(left, y),
                        end = androidx.compose.ui.geometry.Offset(right, y),
                        strokeWidth = 1.dp.toPx())
                }
                val area = Path().apply {
                    moveTo(points.first().x, bottom)
                    points.forEach { lineTo(it.x, it.y) }
                    lineTo(points.last().x, bottom)
                    close()
                }
                drawPath(area, primary.copy(alpha = 0.10f))
                val line = Path().apply {
                    moveTo(points.first().x, points.first().y)
                    points.drop(1).forEach { lineTo(it.x, it.y) }
                }
                drawPath(line, primary, style = Stroke(width = 3.dp.toPx()))
                points.forEach { drawCircle(primary, radius = 4.dp.toPx(), center = it) }
            }
        }
        Row(Modifier.fillMaxWidth()) {
            if (!large) Spacer(Modifier.width(52.dp))
            values.forEachIndexed { index, value ->
                if (large && index != 0 && index != values.lastIndex) return@forEachIndexed
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    if ((large && (index == 0 || index == values.lastIndex)) || (!large && (values.size <= 7 || index % 2 == 0 || index == values.lastIndex))) {
                        Text(value.label, style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                    }
                }
            }
        }
    }
}

internal fun reportsTrendAxisLabel(
    kes: Double,
    locale: Locale = Locale.getDefault()
): String = when {
    kes >= 1_000_000.0 -> String.format(locale, "%.2fM", kes / 1_000_000.0)
    kes >= 1_000.0 -> String.format(locale, "%.2fK", kes / 1_000.0)
    else -> String.format(locale, "%.0f", kes)
}

private enum class ReportReviewType { LARGEST, BROAD }

@Composable
private fun ReportsReviewActions(
    uncategorizedCount: Int,
    onLargest: () -> Unit,
    onUncategorized: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.rpt_transactions), style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ReportsReviewTile(stringResource(R.string.rpt_largest_entries), Icons.Rounded.BarChart,
                Modifier.weight(1f), onLargest)
            ReportsReviewTile(stringResource(R.string.rpt_not_sorted), Icons.Rounded.Label,
                Modifier.weight(1f), onUncategorized, uncategorizedCount)
        }
    }
}

@Composable
private fun ReportsReviewTile(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    modifier: Modifier,
    onClick: () -> Unit,
    count: Int? = null
) {
    PesaCard(modifier.clickable(onClick = onClick)) {
        Column(Modifier.fillMaxWidth().heightIn(min = 68.dp).padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(24.dp))
                Spacer(Modifier.weight(1f))
                if (count != null && count > 0) SmallStatusPill(count.toString(), tone = "amber")
                Icon(Icons.Rounded.ChevronRight, contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(title, style = MaterialTheme.typography.labelLarge, maxLines = 2)
        }
    }
}

@Composable
private fun ReportsPaycheckEntry(onClick: () -> Unit) {
    ProfileRows(ProfileItem(Icons.Rounded.ReceiptLong, stringResource(R.string.rpt_paycheck), stringResource(R.string.rpt_salary), onClick))
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReportExpenseReviewSheet(
    type: ReportReviewType,
    rows: List<ReportReviewCandidate>,
    periodLabel: String,
    onDismiss: () -> Unit,
    onTransactionClick: (Long) -> Unit
) {
    val title = when (type) {
        ReportReviewType.LARGEST -> stringResource(R.string.rpt_largest_entries)
        ReportReviewType.BROAD -> stringResource(R.string.rpt_broad)
    }
    ModalBottomSheet(onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().fillMaxHeight(0.8f).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text(periodLabel, style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(if (type == ReportReviewType.LARGEST)
                stringResource(R.string.rpt_limits)
            else stringResource(R.string.rpt_explain),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (rows.isEmpty()) {
                Text(if (type == ReportReviewType.LARGEST)
                    stringResource(R.string.rpt_no_entries)
                else stringResource(R.string.rpt_all_sorted),
                    style = MaterialTheme.typography.bodyMedium)
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(rows, key = { it.id }) { entry ->
                        PesaCard(Modifier.fillMaxWidth().clickable { onTransactionClick(entry.id) }) {
                            Row(Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(entry.counterparty?.takeIf { it.isNotBlank() }
                                        ?: stringResource(R.string.rpt_unnamed), maxLines = 2,
                                        style = MaterialTheme.typography.bodyMedium)
                                    Text(entry.category.replace('_', ' '),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Text(formatKesAmount(entry.amountMinor),
                                    style = MaterialTheme.typography.labelLarge)
                                Icon(Icons.Rounded.ChevronRight, contentDescription = null)
                            }
                        }
                    }
                }
            }
        }
    }
}
