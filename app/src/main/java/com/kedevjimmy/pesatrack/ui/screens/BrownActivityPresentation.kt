package com.kedevjimmy.pesatrack.ui.screens

import com.kedevjimmy.pesatrack.ui.theme.sageHeaderBackground
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ExpandMore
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
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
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

internal val brownActivityPhase2Filters = listOf(
    brownActivityPrimaryFilters.first(), BrownActivityFilter("M-Pesa", "M-Pesa"),
    brownActivityPrimaryFilters[1], brownActivityPrimaryFilters[2], BrownActivityFilter("Fees", "Fees")
)

internal fun brownActivityFilterKey(label: String): String? =
    brownActivityFilters.firstOrNull { it.label == label }?.key

internal fun brownActivityPeriodCaption(payCycleMode: Boolean): String =
    if (payCycleMode) "THIS PAY CYCLE" else "THIS MONTH"

internal fun brownActivityHeroFooterLabels(partialBalance: Boolean): List<String> =
    listOf("Money in", if (partialBalance) "Partial balance" else "Balance")

/** Compact Activity title and period controls; search and advanced tools open on demand. */
@Composable
internal fun BrownActivityHeader(
    month: String,
    payCycleMode: Boolean,
    searchOpen: Boolean,
    searchQuery: String,
    filtersActive: Boolean,
    period: ReportPeriod,
    onSelectPeriod: (ReportPeriod) -> Unit,
    onChooseMonth: () -> Unit,
    onCycle: () -> Unit,
    onToggleSearch: () -> Unit,
    onQuery: (String) -> Unit,
    onToggleFilters: () -> Unit,
    onHeaderHeightChanged: (Int) -> Unit,
    onProfile: () -> Unit
) {
    val p = homeColors()
    Column(Modifier.fillMaxWidth().sageHeaderBackground(p.canvas)
        .onSizeChanged { onHeaderHeightChanged(it.height) }
        .padding(horizontal = 8.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        val large = androidx.compose.ui.platform.LocalDensity.current.fontScale > 1.35f
        if (large) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PesaDesignTokens.compactGap)) {
                com.kedevjimmy.pesatrack.ui.components.PesaLogoMark(size = PesaDesignTokens.compactWordmarkLogoSize)
                Text(stringResource(R.string.activity_v2_title), Modifier.weight(1f), style = MaterialTheme.typography.headlineSmall,
                    color = p.ink, fontWeight = FontWeight.SemiBold)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                ActivityHeaderActions(searchOpen, filtersActive, onToggleSearch, onToggleFilters, onProfile)
            }
        } else Row(Modifier.fillMaxWidth().heightIn(min = PesaDesignTokens.minimumTouchTarget), verticalAlignment = Alignment.CenterVertically) {
            com.kedevjimmy.pesatrack.ui.components.PesaLogoMark(size = PesaDesignTokens.compactWordmarkLogoSize)
            Spacer(Modifier.width(PesaDesignTokens.compactGap))
            Text(stringResource(R.string.activity_v2_title), Modifier.weight(1f), style = MaterialTheme.typography.headlineSmall,
                color = p.ink, fontWeight = FontWeight.SemiBold)
            ActivityHeaderActions(searchOpen, filtersActive, onToggleSearch, onToggleFilters, onProfile)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(PesaDesignTokens.compactGap)) {
            activityV2Periods.forEach { option ->
                BrownActivityPeriodPill(
                    stringResource(when (option) {
                        ReportPeriod.WEEK -> R.string.activity_v2_week
                        ReportPeriod.YEAR -> R.string.activity_v2_year
                        else -> R.string.activity_v2_month
                    }), selected = !payCycleMode && period == option,
                    onClick = { onSelectPeriod(option) }, modifier = Modifier.weight(1f))
            }
        }
        if (large) {
            ActivityDateSelector(month, onChooseMonth, Modifier.fillMaxWidth())
            BrownActivityPeriodPill(stringResource(R.string.activity_v2_pay_cycle), selected = payCycleMode, onClick = onCycle, modifier = Modifier.fillMaxWidth())
        } else Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(PesaDesignTokens.compactGap)) {
            ActivityDateSelector(month, onChooseMonth, Modifier.weight(1f))
            BrownActivityPeriodPill(stringResource(R.string.activity_v2_pay_cycle), selected = payCycleMode, onClick = onCycle, modifier = Modifier.weight(1f))
        }
        if (searchOpen) BrownActivityInlineSearch(searchQuery, onQuery)
    }
}

@Composable
private fun ActivityHeaderActions(searchOpen: Boolean, filtersActive: Boolean,
    onToggleSearch: () -> Unit, onToggleFilters: () -> Unit, onProfile: () -> Unit) {
    val p = homeColors()
    IconButton(onClick = onToggleSearch, modifier = Modifier.size(PesaDesignTokens.minimumTouchTarget)) {
        Icon(if (searchOpen) Icons.Rounded.Close else Icons.Rounded.Search,
            if (searchOpen) "Close search" else "Search transactions", Modifier.size(24.dp), tint = p.ink)
    }
    IconButton(onClick = onToggleFilters, modifier = Modifier.size(PesaDesignTokens.minimumTouchTarget)) {
        Icon(Icons.Rounded.Tune, "Advanced filters and tools", Modifier.size(24.dp), tint = if (filtersActive) p.coffee else p.ink)
    }
    ProfileAvatarButton(onProfile)
}

@Composable
private fun ActivityDateSelector(month: String, onChooseMonth: () -> Unit, modifier: Modifier) {
    val p = homeColors()
    val chooseDescription = stringResource(R.string.activity_v2_choose_period, month)
    Surface(onClick = onChooseMonth, color = Color.Transparent,
        modifier = modifier.heightIn(min = PesaDesignTokens.minimumTouchTarget).semantics { contentDescription = chooseDescription }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(month, color = p.ink, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            Icon(Icons.Rounded.ExpandMore, null, Modifier.size(24.dp), tint = p.ink)
        }
    }
}

@Composable
private fun BrownActivityPeriodPill(label: String, selected: Boolean, onClick: () -> Unit,
    modifier: Modifier = Modifier) {
    val p = homeColors()
    Surface(onClick = onClick,
        modifier = modifier.heightIn(min = PesaDesignTokens.minimumTouchTarget)
            .semantics { this.selected = selected },
        color = p.canvas) {
        Box(Modifier.padding(vertical = 4.dp), contentAlignment = Alignment.Center) {
            Surface(shape = RoundedCornerShape(PesaDesignTokens.iconRadius),
                color = if (selected) p.coffee else p.white) {
                Box(Modifier.fillMaxWidth().heightIn(min = PesaDesignTokens.minimumTouchTarget).padding(horizontal = 8.dp),
                    contentAlignment = Alignment.Center) {
                    Text(label, color = if (selected) MaterialTheme.colorScheme.onPrimary else p.muted,
                        fontSize = 13.sp,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium)
                }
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
internal fun BrownActivitySegmentedFilters(selected: String, onSelect: (String) -> Unit) {
    val p = homeColors()
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        brownActivityPhase2Filters.forEach { tab ->
            val active = selected == tab.key
            Box(Modifier.widthIn(min = PesaDesignTokens.minimumTouchTarget).heightIn(min = PesaDesignTokens.minimumTouchTarget)
                .clickable { onSelect(tab.key) }, contentAlignment = Alignment.Center) {
                Surface(color = if (active) p.coffee else p.white,
                    shape = RoundedCornerShape(percent = 50),
                    border = if (active) null else BorderStroke(1.dp, p.outline)) {
                    Box(Modifier.heightIn(min = 32.dp).padding(horizontal = 12.dp, vertical = 4.dp),
                        contentAlignment = Alignment.Center) {
                        Text(tab.label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                            color = if (active) MaterialTheme.colorScheme.onPrimary else p.ink)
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
