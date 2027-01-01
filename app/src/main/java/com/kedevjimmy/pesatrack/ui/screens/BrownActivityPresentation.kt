package com.kedevjimmy.pesatrack.ui.screens

import com.kedevjimmy.pesatrack.ui.theme.waveHeader
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kedevjimmy.pesatrack.R
import com.kedevjimmy.pesatrack.data.local.ActivityLedgerSnapshot
import com.kedevjimmy.pesatrack.ui.theme.PesaDesignTokens
import com.kedevjimmy.pesatrack.ui.theme.PremiumVisualTokens

internal data class BrownActivityFilter(val label: String, val key: String)

internal val brownActivityFilters = listOf(
    BrownActivityFilter("All", "All"),
    BrownActivityFilter("Money In", "Money In"),
    BrownActivityFilter("Money Out", "Money Out"),
    BrownActivityFilter("Transfers", "Transfers"),
    BrownActivityFilter("Review", "Needs Review")
)

internal val brownActivityPrimaryFilters = brownActivityFilters.take(3)
internal val brownActivityAdvancedFilters = brownActivityFilters.drop(3)

internal data class ActivityChip(val label: Int, val key: String)

internal val brownActivityWaveFilters = listOf(
    ActivityChip(R.string.activity_chip_all, "All"), ActivityChip(R.string.activity_chip_out, "Money Out"),
    ActivityChip(R.string.activity_chip_in, "Money In"), ActivityChip(R.string.activity_moved, "Transfers"),
    ActivityChip(R.string.activity_chip_review, "Needs Review")
)

/** The mark on Review: how many wait, "!" when only unsorted received money does, or nothing. */
internal fun activityReviewBadge(unresolvedMinor: Long, reviewCount: Int): String? = when {
    reviewCount > 99 -> "99+"
    reviewCount > 0 -> "$reviewCount"
    unresolvedMinor > 0L -> "!"
    else -> null
}

internal fun brownActivityFilterKey(label: String): String? =
    brownActivityFilters.firstOrNull { it.label == label }?.key

internal fun brownActivityPeriodCaption(payCycleMode: Boolean): String =
    if (payCycleMode) "THIS PAY CYCLE" else "THIS MONTH"

internal fun brownActivityHeroFooterLabels(partialBalance: Boolean): List<String> =
    listOf("Money in", if (partialBalance) "Partial balance" else "Balance")

/** The navy bar of Activity. It stays on screen, and shows the total once that has scrolled away. */
@Composable
internal fun BrownActivityBar(
    searchOpen: Boolean, searchQuery: String, filtersActive: Boolean,
    progress: () -> Float, label: String, figure: String?, onTop: () -> Unit,
    onToggleSearch: () -> Unit, onQuery: (String) -> Unit, onToggleFilters: () -> Unit
) {
    val ink = PesaDesignTokens.waveOnHeader
    Column(Modifier.fillMaxWidth().waveHeader().slimBar(progress)
        .padding(horizontal = PesaDesignTokens.screenHorizontalPadding, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(PesaDesignTokens.compactGap)) {
        Row(Modifier.fillMaxWidth().heightIn(min = PesaDesignTokens.minimumTouchTarget), verticalAlignment = Alignment.CenterVertically) {
            SlimTitle(progress, label, figure, onTop) {
                Text(stringResource(R.string.activity_v2_title), style = MaterialTheme.typography.headlineSmall,
                    color = ink, fontWeight = FontWeight.Bold)
            }
            IconButton(onClick = onToggleSearch, modifier = Modifier.size(PesaDesignTokens.minimumTouchTarget).slimButton(progress)) {
                Icon(if (searchOpen) Icons.Rounded.Close else Icons.Rounded.Search,
                    if (searchOpen) "Close search" else "Search transactions", Modifier.size(24.dp), tint = ink)
            }
            IconButton(onClick = onToggleFilters, modifier = Modifier.size(PesaDesignTokens.minimumTouchTarget).slimButton(progress)) {
                Icon(Icons.Rounded.Tune, "Advanced filters and tools", Modifier.size(24.dp),
                    tint = if (filtersActive) PesaDesignTokens.waveHeaderBarNow else ink)
            }
        }
        if (searchOpen) BrownActivityInlineSearch(searchQuery, onQuery)
    }
}

/** Which week, month, year or pay cycle. It scrolls away with the total. */
@Composable
internal fun BrownActivityPeriod(
    month: String, payCycleMode: Boolean, period: ReportPeriod,
    onSelectPeriod: (ReportPeriod) -> Unit, onChooseMonth: () -> Unit, onCycle: () -> Unit,
    onEarlier: (() -> Unit)?, onLater: (() -> Unit)?
) {
    Column(Modifier.fillMaxWidth().waveHeader()
        .padding(horizontal = PesaDesignTokens.screenHorizontalPadding).padding(bottom = 4.dp),
        verticalArrangement = Arrangement.spacedBy(PesaDesignTokens.compactGap)) {
        val large = androidx.compose.ui.platform.LocalDensity.current.fontScale > 1.35f
        Surface(shape = RoundedCornerShape(PesaDesignTokens.controlRadius), color = PesaDesignTokens.waveTrack) {
            Column(Modifier.fillMaxWidth()) {
                val options = activityV2Periods + null // null is the pay cycle
                options.chunked(if (large) 2 else options.size).forEach { line ->
                    Row(Modifier.fillMaxWidth()) {
                        line.forEach { option ->
                            BrownActivityPeriodPill(stringResource(when (option) {
                                null -> R.string.activity_v2_pay_cycle
                                ReportPeriod.WEEK -> R.string.activity_v2_week
                                ReportPeriod.YEAR -> R.string.activity_v2_year
                                else -> R.string.activity_v2_month
                            }), selected = if (option == null) payCycleMode else !payCycleMode && period == option,
                                onClick = { if (option == null) onCycle() else onSelectPeriod(option) },
                                modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            val choose = stringResource(R.string.activity_v2_choose_period, month)
            Box(Modifier.weight(1f).heightIn(min = PesaDesignTokens.minimumTouchTarget)
                .clickable(role = Role.Button, onClick = onChooseMonth).semantics { contentDescription = choose },
                contentAlignment = Alignment.CenterStart) {
                Text(month, color = PesaDesignTokens.waveOnHeader, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
            ActivityPeriodArrow(Icons.Rounded.ChevronLeft, R.string.activity_earlier, onEarlier)
            ActivityPeriodArrow(Icons.Rounded.ChevronRight, R.string.activity_later, onLater)
        }
    }
}

@Composable
private fun ActivityPeriodArrow(icon: androidx.compose.ui.graphics.vector.ImageVector, label: Int, onClick: (() -> Unit)?) =
    IconButton({ onClick?.invoke() }, Modifier.size(PesaDesignTokens.minimumTouchTarget), enabled = onClick != null) {
        Icon(icon, stringResource(label), Modifier.size(24.dp),
            tint = PesaDesignTokens.waveOnHeader.copy(alpha = if (onClick != null) 1f else .4f))
    }

@Composable
private fun BrownActivityPeriodPill(label: String, selected: Boolean, onClick: () -> Unit,
    modifier: Modifier = Modifier) {
    Box(modifier.heightIn(min = PesaDesignTokens.minimumTouchTarget)
        .selectable(selected, role = Role.Tab, onClick = onClick).padding(4.dp),
        contentAlignment = Alignment.Center) {
        Surface(shape = RoundedCornerShape(PesaDesignTokens.chipRadius),
            color = if (selected) PesaDesignTokens.waveOnHeader else Color.Transparent) {
            Box(Modifier.fillMaxWidth().heightIn(min = 40.dp), contentAlignment = Alignment.Center) {
                Text(label, color = if (selected) PesaDesignTokens.waveHeader else PesaDesignTokens.waveOnHeaderMuted,
                    fontSize = 13.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold)
            }
        }
    }
}

/** Decorative photography only. Expenses, income and balance come from the trusted local ledger. */
@Composable
internal fun BrownActivityMonthlyHero(
    snapshot: ActivityLedgerSnapshot,
    payCycleMode: Boolean,
    balance: ActivityRecordedBalance?
) {
    val p = homeColors()
    val totals = remember(snapshot) { activityDesign3Totals(snapshot) }
    val unclassifiedNote = activityUnclassifiedInMinor(snapshot.summary)?.let(::activityUnclassifiedInCaption)
    val fees = snapshot.summary.feesMinor
    val total = totals.expensesMinor?.let { RecordedOutflowPolicy.available(it, fees) }
    val labels = brownActivityHeroFooterLabels(balance?.partial == true)
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(PesaDesignTokens.cardRadius))
        .background(p.cream).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(if (payCycleMode) "Pay cycle total including fees" else "Total including fees",
            color = p.ink, style = MaterialTheme.typography.titleSmall)
        Text(total?.let(::activityKesLabel) ?: "Unavailable", color = p.ink,
            fontWeight = FontWeight.Bold, style = MaterialTheme.typography.headlineMedium)
        if (snapshot.summary.purchasesMinor > 0L) {
            Text("Investment purchases excluded · " + activityKesLabel(snapshot.summary.purchasesMinor),
                color = p.muted, style = MaterialTheme.typography.bodySmall)
        }
        HorizontalDivider(color = p.outline)
        Row {
            BrownActivityMinorMetric("Expenses", totals.expensesMinor, Modifier.weight(1f))
            BrownActivityMinorMetric(stringResource(R.string.activity_v2_fees), fees, Modifier.weight(1f))
        }
        Row {
            BrownActivityMinorMetric(labels[0], totals.incomeMinor, Modifier.weight(1f),
                if (p.canvas == PremiumVisualTokens.darkCanvas)
                    PremiumVisualTokens.darkMoneyIn else PremiumVisualTokens.moneyIn,
                note = unclassifiedNote)
            BrownActivityMinorMetric(labels[1], balance?.amountMinor, Modifier.weight(1f), masked = balanceMaskState().value)
        }
    }
}

@Composable
private fun BrownActivityMinorMetric(
    label: String, minor: Long?, modifier: Modifier,
    valueColor: Color = Color.Unspecified,
    note: String? = null, masked: Boolean = false
) {
    val p = homeColors()
    Column(modifier.padding(horizontal = 4.dp),
        verticalArrangement = Arrangement.spacedBy(1.dp)) {
        Text(label, color = p.ink, fontSize = 11.sp, maxLines = 1)
        Text(if (masked) "••••" else minor?.let(::activityKesLabel) ?: "Unavailable",
            color = if (valueColor == Color.Unspecified) p.ink else valueColor,
            fontWeight = FontWeight.Bold, fontSize = 13.sp)
        note?.let { Text(it, color = p.muted, fontSize = 11.sp) }
    }
}

@Composable
private fun BrownActivityInlineSearch(query: String, onQuery: (String) -> Unit) {
    val p = homeColors()
    Surface(Modifier.fillMaxWidth().heightIn(min = 48.dp),
        shape = RoundedCornerShape(PesaDesignTokens.controlRadius),
        color = p.white, border = BorderStroke(1.dp, p.outline.copy(alpha = .7f))) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Icons.Rounded.Search, null, Modifier.size(20.dp), tint = p.muted)
            BasicTextField(query, onQuery, Modifier.weight(1f), singleLine = true,
                textStyle = MaterialTheme.typography.bodyMedium.copy(color = p.ink),
                cursorBrush = SolidColor(p.coffee), decorationBox = { field ->
                    Box(contentAlignment = Alignment.CenterStart) {
                        if (query.isEmpty()) Text("Search transactions", color = p.muted,
                            style = MaterialTheme.typography.bodyMedium)
                        field()
                    }
                })
        }
    }
}

@Composable
internal fun BrownActivitySegmentedFilters(selected: String, reviewBadge: String?, onSelect: (String) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        brownActivityWaveFilters.forEach { tab ->
            val active = selected == tab.key
            Box(Modifier.widthIn(min = PesaDesignTokens.minimumTouchTarget).heightIn(min = PesaDesignTokens.minimumTouchTarget)
                .selectable(active, role = Role.Tab, onClick = { onSelect(tab.key) }), contentAlignment = Alignment.Center) {
                Row(Modifier.clip(RoundedCornerShape(PesaDesignTokens.boxRadius)).background(if (active) scheme.primary else scheme.surfaceVariant)
                    .widthIn(min = PesaDesignTokens.minimumTouchTarget).heightIn(min = 36.dp).padding(horizontal = 12.dp, vertical = 6.dp),
                    Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally), Alignment.CenterVertically) {
                    Text(stringResource(tab.label), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold,
                        color = if (active) scheme.onPrimary else scheme.onSurface)
                    if (tab.key == "Needs Review" && reviewBadge != null) Box(Modifier.background(PesaDesignTokens.waveSun, RoundedCornerShape(percent = 50))
                        .defaultMinSize(20.dp, 20.dp).padding(horizontal = 5.dp), contentAlignment = Alignment.Center) {
                        Text(reviewBadge, color = PesaDesignTokens.receiptInk, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.ExtraBold)
                    }
                }
            }
        }
    }
}

@Composable
internal fun BrownActivityTransactionsHeading(onShowAll: () -> Unit) {
    val p = homeColors()
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Text("Transactions", Modifier.weight(1f), color = p.ink,
            fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold, fontSize = 22.sp)
        Surface(onClick = onShowAll, color = p.canvas,
            modifier = Modifier.heightIn(min = 48.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("All activity", color = p.coffee, fontSize = 12.sp)
            }
        }
    }
}
