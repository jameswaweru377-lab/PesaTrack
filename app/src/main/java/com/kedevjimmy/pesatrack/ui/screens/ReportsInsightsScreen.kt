package com.kedevjimmy.pesatrack.ui.screens

import com.kedevjimmy.pesatrack.ui.theme.sageAppBackground
import android.app.DatePickerDialog
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.res.stringResource
import com.kedevjimmy.pesatrack.R
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.kedevjimmy.pesatrack.data.local.LedgerUpdateBus
import com.kedevjimmy.pesatrack.ui.components.IconBubble
import com.kedevjimmy.pesatrack.ui.components.PesaCard
import com.kedevjimmy.pesatrack.ui.components.SmallStatusPill
import com.kedevjimmy.pesatrack.ui.theme.PesaDesignTokens
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.text.SimpleDateFormat
import kotlin.math.max
import kotlin.math.ceil
import kotlin.math.roundToInt
import androidx.compose.foundation.shape.CircleShape

/** Approved Reports & Insights Design 2; data stays owned by the existing Activity ledger. */
@Composable
fun ReportsInsightsScreen(
    scaffoldPadding: PaddingValues,
    onBack: () -> Unit,
    onReviewClick: () -> Unit = {},
    onPaycheckClick: () -> Unit = {},
    onTransactionClick: (Long) -> Unit = {}
) {
    val context = LocalContext.current
    val errorMessage = stringResource(R.string.rpt_error)
    val revision by LedgerUpdateBus.state.collectAsState()
    var period by remember { mutableStateOf(ReportPeriod.MONTH) }
    var selectedEpochMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var data by remember { mutableStateOf<ReportsInsightData?>(null) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var retry by remember { mutableIntStateOf(0) }
    var reviewType by remember { mutableStateOf<ReportReviewType?>(null) }
    var expandedCategories by remember { mutableStateOf(false) }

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
    val uncategorized = remember(current) { reportUncategorizedExpenses(current?.reviewCandidates.orEmpty()) }
    val broad = remember(current) { reportBroadCategoryExpenses(current?.reviewCandidates.orEmpty()) }
    if (reviewType != null) {
        ReportExpenseReviewSheet(
            type = reviewType ?: return,
            rows = when (reviewType) {
                ReportReviewType.LARGEST -> largest
                ReportReviewType.UNCATEGORIZED -> uncategorized
                else -> broad
            },
            periodLabel = current?.range?.label.orEmpty(),
            onDismiss = { reviewType = null },
            onTransactionClick = { id -> reviewType = null; onTransactionClick(id) }
        )
    }
    LazyColumn(
        state = if (expandedCategories) detailScroll else overviewScroll,
        modifier = Modifier.padding(scaffoldPadding).sageAppBackground(phaseTwoCanvasColor()),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item { ReportsPageTitle(expandedCategories,
            export = {
                if (!expandedCategories && !amountsHidden && current != null)
                    ReportExportButton(current.pdfContent, current.current.trustedTransactions, compact = true)
            }) { if (expandedCategories) expandedCategories = false else onBack() } }
        item {
            ReportsPeriodSelector(period, current?.range?.label, selectedEpochMs,
                onPeriod = { period = it },
                onDate = { selectedEpochMs = it })
        }
        if (loadError != null) {
            item {
                PesaCard { Column(Modifier.padding(16.dp)) {
                    Text(loadError.orEmpty(), color = MaterialTheme.colorScheme.error)
                    TextButton(onClick = { retry++ }) { Text(stringResource(R.string.rpt_retry)) }
                } }
            }
        } else if (current == null) {
            item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
            item { Text(stringResource(R.string.rpt_loading),
                style = MaterialTheme.typography.bodySmall) }
        } else if (amountsHidden) {
            item { Text(stringResource(R.string.phase2_amounts_hidden)) }
        } else if (expandedCategories) {
            item { CategoryBreakdown(current, broad.size) { reviewType = ReportReviewType.BROAD } }
            item { ReportsReviewActions(uncategorized.size,
                { reviewType = ReportReviewType.LARGEST }, { reviewType = ReportReviewType.UNCATEGORIZED }) }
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
            if (current.pace != null) item { EmeraldReportPaceCard(current.pace) }
            else item { ReportsTrendCard(current.trend, period, current.spending,
                hasReviewCandidates = broad.isNotEmpty(),
                onReviewCategories = { reviewType = ReportReviewType.BROAD }) }
            item { ReportsTopMetrics(current, onReviewClick) }
            item { EmeraldReportFeeCard(current.pdfContent.feesMinor) }
            if (current.merchantPayments.isNotEmpty()) item {
                PesaCard {
                    Column(Modifier.padding(PesaDesignTokens.cardContentPadding),
                        verticalArrangement = Arrangement.spacedBy(PesaDesignTokens.compactGap)) {
                        Text(stringResource(R.string.phase2_top_payees), style = MaterialTheme.typography.titleMedium)
                        Text(stringResource(R.string.phase2_top_payees_note), style = MaterialTheme.typography.bodySmall)
                        current.merchantPayments.forEach { (name, amount) ->
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(name, Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis)
                                Text(activityKesLabel(amount))
                            }
                        }
                    }
                }
            }

            if (current.pdfContent.categoryDifferenceMinor != 0L) item {
                Text(current.pdfContent.categoryNote, style = MaterialTheme.typography.bodySmall)
            }
            if (current.spending.any { it.second > 0L }) item {
                SpendingRingCard(current.spending, current.currentSpent)
            }
            item {
                CategoryEntry(current.topCategory) { expandedCategories = true }
            }
            if (period == ReportPeriod.YEAR) {
                item { SharedAccountingReportCard(current.annualAccounting) }
            }
            if (current.pace != null) item { ReportsTrendCard(current.trend, period, current.spending,
                hasReviewCandidates = broad.isNotEmpty(), onReviewCategories = { reviewType = ReportReviewType.BROAD }) }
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

@Composable
private fun EmeraldReportFeeCard(feesMinor: Long) {
    val scheme = MaterialTheme.colorScheme
    Surface(shape = MaterialTheme.shapes.medium, color = scheme.tertiaryContainer,
        border = androidx.compose.foundation.BorderStroke(PesaDesignTokens.cardOutlineWidth, scheme.outlineVariant)) {
        Column(Modifier.fillMaxWidth().padding(PesaDesignTokens.cardContentPadding),
            verticalArrangement = Arrangement.spacedBy(PesaDesignTokens.compactGap)) {
            Text(stringResource(R.string.emerald_report_fees), style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold, color = scheme.onTertiaryContainer)
            Text(formatKesAmount(feesMinor), style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.ExtraBold, color = scheme.onTertiaryContainer)
            Text(stringResource(R.string.emerald_report_fees_note), style = MaterialTheme.typography.bodySmall,
                color = scheme.onTertiaryContainer)
        }
    }
}

@Composable
private fun ReportsPageTitle(categories: Boolean, export: @Composable () -> Unit = {}, onBack: () -> Unit) {
    val large = androidx.compose.ui.platform.LocalDensity.current.fontScale > 1.35f
    if (large) {
        Column(Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) { Icon(Icons.Rounded.ChevronLeft, contentDescription = stringResource(R.string.rpt_back)) }
                Text(if (categories) stringResource(R.string.rpt_categories) else stringResource(R.string.rpt_title),
                    modifier = Modifier.weight(1f), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) { export() }
        }
    } else Row(Modifier.fillMaxWidth().heightIn(min = PesaDesignTokens.minimumTouchTarget), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onBack) { Icon(Icons.Rounded.ChevronLeft, contentDescription = stringResource(R.string.rpt_back)) }
        Text(if (categories) stringResource(R.string.rpt_categories) else stringResource(R.string.rpt_title),
            modifier = Modifier.weight(1f), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        export()
    }
}

@Composable
private fun ReportsPeriodSelector(
    selected: ReportPeriod,
    label: String?,
    selectedEpochMs: Long,
    onPeriod: (ReportPeriod) -> Unit,
    onDate: (Long) -> Unit
) {
    val context = LocalContext.current
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable {
                val cal = Calendar.getInstance().apply { timeInMillis = selectedEpochMs }
                DatePickerDialog(context, { _, year, month, day ->
                    onDate(Calendar.getInstance().apply {
                        clear()
                        set(year, month, day)
                    }.timeInMillis)
                }, cal.get(Calendar.YEAR), cal.get(Calendar.MONTH), cal.get(Calendar.DAY_OF_MONTH))
                    .apply { datePicker.maxDate = System.currentTimeMillis() }.show()
            }.padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(Icons.Rounded.CalendarMonth, contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(24.dp))
            Text(label ?: stringResource(R.string.rpt_period),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface)
            Icon(Icons.Rounded.ExpandMore, contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(PesaDesignTokens.compactGap)) {
            ReportPeriod.entries.forEach { candidate ->
                FilterChip(selected = candidate == selected, onClick = { onPeriod(candidate) },
                    label = { Text(if (candidate == ReportPeriod.DAY) stringResource(R.string.phase2_day)
                        else candidate.label) }, modifier = Modifier.heightIn(min = 48.dp))
            }
        }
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
        Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surface,
            border = androidx.compose.foundation.BorderStroke(PesaDesignTokens.cardOutlineWidth, MaterialTheme.colorScheme.outlineVariant)) {
            Column(Modifier.fillMaxWidth().padding(PesaDesignTokens.compactGap)) {
                Text(stringResource(R.string.rpt_total), style = MaterialTheme.typography.labelMedium)
                Text(data.totalWithFees?.let(::formatKesAmount) ?: stringResource(R.string.home_unavailable),
                    style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            }
        }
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

/** v2 ring: the top categories as arcs, with the period's recorded spending in the centre. */
@Composable
private fun SpendingRingCard(spending: List<Pair<String, Long>>, spentMinor: Long) {
    val other = stringResource(R.string.rpt_ring_other)
    val slices = remember(spending, other) { ringSlices(spending, other) }
    if (slices.isEmpty()) return
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val colors = ringColors(slices.map { it.label }, other, muted)
    PesaCard {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text(stringResource(R.string.rpt_ring_title), style = MaterialTheme.typography.titleMedium)
            Row(verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                SpendingRing(slices, colors, 160.dp,
                    description = slices.joinToString { "${it.label}, ${formatKesAmount(it.amountMinor)}" }
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(stringResource(R.string.rpt_ring_spent),
                            style = MaterialTheme.typography.labelSmall, color = muted)
                        Text(formatKesAmount(spentMinor), style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.ExtraBold, maxLines = 1)
                    }
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    slices.forEachIndexed { index, slice ->
                        Row(verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Box(Modifier.size(10.dp).background(colors[index], CircleShape))
                            Text(slice.label, Modifier.weight(1f), maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.bodySmall)
                            Text("${(slice.fraction * 100f).roundToInt()}%",
                                style = MaterialTheme.typography.labelMedium, color = muted)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ReportsTrendCard(
    values: List<ReportTrendValue>,
    period: ReportPeriod,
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
                    Text(when (period) {
                        ReportPeriod.DAY, ReportPeriod.WEEK -> stringResource(R.string.rpt_daily)
                        ReportPeriod.YEAR -> stringResource(R.string.rpt_monthly)
                        else -> stringResource(R.string.rpt_months)
                    }, style = MaterialTheme.typography.bodySmall,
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

private enum class ReportReviewType { LARGEST, UNCATEGORIZED, BROAD }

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
            ReportsReviewTile(stringResource(R.string.rpt_uncategorized), Icons.Rounded.Label,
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
    PesaCard(Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Row(Modifier.fillMaxWidth().heightIn(min = 72.dp).padding(16.dp),
            verticalAlignment = Alignment.CenterVertically) {
            IconBubble(Icons.Rounded.ReceiptLong)
            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                Text(stringResource(R.string.rpt_paycheck), style = MaterialTheme.typography.titleMedium)
                Text(stringResource(R.string.rpt_salary),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Icon(Icons.Rounded.ChevronRight, contentDescription = null)
        }
    }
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
        ReportReviewType.UNCATEGORIZED -> stringResource(R.string.rpt_uncategorized_entries)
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
