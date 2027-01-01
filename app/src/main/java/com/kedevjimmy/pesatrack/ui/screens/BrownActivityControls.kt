package com.kedevjimmy.pesatrack.ui.screens

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.fillMaxWidth
import com.kedevjimmy.pesatrack.ui.theme.PesaDesignTokens
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.dp
import com.kedevjimmy.pesatrack.data.local.ActivityLedgerSnapshot

/** The supplementary filters stay reachable without filling the first Activity viewport. */
internal val brownActivitySecondaryFilters = listOf(
    BrownActivityFilter("M-Pesa", "M-Pesa"),
    BrownActivityFilter("Fees", "Fees"),
    BrownActivityFilter("Money in to sort", "Unresolved Credits"),
    BrownActivityFilter("Owed to me", "Owed to me"),
    BrownActivityFilter("Repayments", "Repayments")
)

/** Activity owns financial state; this view model holds only presentation inputs. */
internal data class BrownActivityControlView(
    val periodLabel: String,
    val payCycleMode: Boolean,
    val snapshot: ActivityLedgerSnapshot,
    val extraFiltersOpen: Boolean,
    val selectedFilter: String,
    val pendingReviewCount: Int,
    val period: ReportPeriod,
    val periodReady: Boolean,
    val range: ActivityV2Data?,
    val categoryFilters: List<BrownActivityFilter>
)

/** Callbacks deliberately delegate to the existing ledger/review owner, ActivityScreen. */
internal data class BrownActivityControlActions(
    val onSelectPeriod: (ReportPeriod) -> Unit,
    val onRetryPeriod: () -> Unit,
    val onChooseMonth: () -> Unit,
    /** Null when there is nothing further that way. */
    val onEarlier: (() -> Unit)?,
    val onLater: (() -> Unit)?,
    val onCycle: () -> Unit,
    val onFiltersHeightChanged: (Int) -> Unit,
    val onShowAll: () -> Unit,
    val onShowUnresolved: () -> Unit,
    val onShowReview: () -> Unit,
    val onSelectFilter: (String) -> Unit,
    val onToolsChanged: () -> Unit,
    val onPaycheckClick: () -> Unit,
    val onStatementsClick: (() -> Unit)?
)

/** A focused LazyList section preserves separate keys and the review scroll index. */
@OptIn(ExperimentalFoundationApi::class)
internal fun LazyListScope.brownActivityControlItems(
    view: BrownActivityControlView,
    actions: BrownActivityControlActions
) {
    item(key = "activity-ledger-header") {
        Box(Modifier.edgeToEdge(PesaDesignTokens.screenHorizontalPadding)) {
            BrownActivityPeriod(view.periodLabel, view.payCycleMode, view.period,
                actions.onSelectPeriod, actions.onChooseMonth, actions.onCycle, actions.onEarlier, actions.onLater)
        }
    }
    item(key = "activity-period-overview") {
        Box(Modifier.edgeToEdge(PesaDesignTokens.screenHorizontalPadding)) {
            ActivityV2Hero(view.snapshot, view.payCycleMode, view.periodReady, view.range, actions.onRetryPeriod)
        }
    }
    stickyHeader(key = "premium-filters") {
        val side = PesaDesignTokens.screenHorizontalPadding
        Box(Modifier.edgeToEdge(side).background(phaseTwoCanvasColor())
            .onSizeChanged { actions.onFiltersHeightChanged(it.height) }.padding(horizontal = side).padding(bottom = 4.dp)) {
            val unsorted = view.snapshot.summary.unresolvedCreditsMinor
            BrownActivitySegmentedFilters(view.selectedFilter, activityReviewBadge(unsorted, view.pendingReviewCount)) { filter ->
                when {
                    filter != "Needs Review" -> actions.onSelectFilter(filter)
                    view.pendingReviewCount == 0 && unsorted > 0L -> actions.onShowUnresolved()
                    else -> actions.onShowReview()
                }
            }
        }
    }
    if (view.extraFiltersOpen) item(key = "additional-filters") {
        LazyRow(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            brownActivitySecondaryFilters.forEach { filter ->
                item(key = filter.key) {
                    FilterChip(
                        selected = view.selectedFilter == filter.key,
                        onClick = { actions.onSelectFilter(filter.key) },
                        label = { Text(filter.label) }
                    )
                }
            }
        }
    }
    if (view.extraFiltersOpen && view.categoryFilters.isNotEmpty()) item(key = "category-filters") {
        LazyRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(PesaDesignTokens.compactGap)
        ) {
            view.categoryFilters.forEach { filter ->
                item(key = filter.key) {
                    FilterChip(selected = view.selectedFilter == filter.key,
                        onClick = { actions.onSelectFilter(if (view.selectedFilter == filter.key) "All" else filter.key) },
                        modifier = Modifier.heightIn(min = PesaDesignTokens.minimumTouchTarget),
                        label = { Text(filter.label) })
                }
            }
        }
    }
    if (view.selectedFilter == "Unresolved Credits") item(key = "unresolved-credits-title") {
        androidx.compose.material3.TextButton(onClick = actions.onShowAll) {
            Text("‹  Unresolved credits · Back to activity")
        }
    }
    if (view.extraFiltersOpen) item(key = "activity-flow-ticker") {
        BrownActivityFlowTicker()
    }
    if (view.extraFiltersOpen) item(key = "activity-tools") {
        ActivityToolsDisclosure(
            onChanged = actions.onToolsChanged,
            onPaycheckClick = actions.onPaycheckClick,
            onStatementsClick = actions.onStatementsClick
        )
    }
}
