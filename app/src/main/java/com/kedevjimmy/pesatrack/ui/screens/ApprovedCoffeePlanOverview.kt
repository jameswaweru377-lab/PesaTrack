package com.kedevjimmy.pesatrack.ui.screens

import com.kedevjimmy.pesatrack.ui.theme.PremiumVisualTokens
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Wallet
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.res.stringResource
import com.kedevjimmy.pesatrack.R
import com.kedevjimmy.pesatrack.ui.theme.PesaDesignTokens
import java.text.SimpleDateFormat
import java.util.Date

/** Approved phone-sized Plan surface. All money and events are sourced by PlanScreen. */
@Composable
internal fun ApprovedCoffeePlanOverview(
    data: PlanJourneyView,
    onBudget: () -> Unit,
    onGoals: () -> Unit,
    onBills: () -> Unit,
    onDetails: () -> Unit,
    onSalary: () -> Unit,
    onPayday: () -> Unit,
    onAddBill: () -> Unit = onBills
) {
    val p = homeColors()
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(PesaDesignTokens.compactGap)) {
            listOf(R.string.phase3_budget to onBudget, R.string.phase3_savings to onGoals,
                R.string.phase3_bills to onBills, R.string.phase3_payday to onPayday).forEach { (label, action) ->
                FilterChip(selected = label == R.string.phase3_budget, onClick = action, modifier = Modifier.heightIn(min = PesaDesignTokens.minimumTouchTarget),
                    label = { Text(stringResource(label)) })
            }
        }
        if (data.budgetLimit != null) PhaseThreeBudgetCard(data, onBudget) else ApprovedPlanMoneyCard(data, onDetails)
        Text(stringResource(R.string.emerald_plan_goals), color = p.ink, fontWeight = FontWeight.Bold, fontSize = 18.sp)
        if (data.goalRows.isEmpty()) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PlanRingCard(stringResource(R.string.phase3_budget), data.budgetPercent, Icons.Rounded.Wallet, onBudget, Modifier.weight(1f))
                PlanRingCard(stringResource(R.string.phase3_savings), data.goalPercent, Icons.Rounded.Flag, onGoals, Modifier.weight(1f))
            }
        } else {
            data.goalRows.take(2).chunked(2).forEach { pair ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    pair.forEach { goal ->
                        PlanRingCard(goal.name, goal.percent, Icons.Rounded.Flag, onGoals,
                            Modifier.weight(1f), goal.amount, goal.target)
                    }
                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                }
            }
            TextButton(onClick = onGoals, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.emerald_plan_view_goals))
            }
        }
        val days = data.week
        var selected by remember(days) { mutableStateOf<Long?>(null) }
        val date = selected
        val due = if (date == null) data.bills.take(2) else billsOnPlanDate(data.bills, date)
        ApprovedPlanComingUp(due, onBills, onAddBill, date)
        Surface(shape = RoundedCornerShape(PesaDesignTokens.cardRadius), color = MaterialTheme.colorScheme.secondaryContainer) {
            Column(Modifier.fillMaxWidth().padding(PesaDesignTokens.cardContentPadding)) {
                Text(stringResource(R.string.phase3_payday), style = MaterialTheme.typography.titleMedium)
                Text(if (data.hasCycle) data.period else stringResource(R.string.phase3_payday_unset))
                TextButton(onClick = onSalary) { Text(stringResource(R.string.phase3_salary_settings)) }
            }
        }
        ApprovedPlanWeek(days, selected) { selected = if (selected == it) null else it }
        if (data.budgetLimit != null) ApprovedPlanMoneyCard(data, onDetails)
    }
}

/** v2 plan tile: a progress ring (red past the limit) with the plan's name; opens that plan. */
@Composable
private fun PlanRingCard(title: String, percent: Int?,
    icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit, modifier: Modifier, amount: String? = null, target: String? = null) {
    val colors = MaterialTheme.colorScheme
    val over = ringOverLimit(percent)
    val label = percent?.let { "$it%" } ?: stringResource(R.string.plan_ring_set_up)
    val overText = stringResource(R.string.plan_ring_over_limit)
    Surface(modifier.heightIn(min = 148.dp).clickable(role = Role.Button, onClick = onClick),
        shape = RoundedCornerShape(PesaDesignTokens.cardRadius), color = colors.surface) {
        Column(Modifier.fillMaxWidth().padding(14.dp), horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (balanceMaskState().value) Text(stringResource(R.string.phase2_amounts_hidden))
            else ProgressRing(ringFraction(percent), if (over) colors.error else colors.primary,
                colors.surfaceVariant, "$title $label" + if (over) ", $overText" else "") {
                Text(label, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold,
                    color = if (over) colors.error else colors.onSurface)
            }
            Row(verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(icon, null, Modifier.size(18.dp), tint = colors.onSurfaceVariant)
                Text(title, style = MaterialTheme.typography.labelLarge)
            }
            if (!balanceMaskState().value && amount != null && target != null) {
                Text(stringResource(R.string.phase3_budget_progress, amount, target),
                    style = MaterialTheme.typography.bodySmall, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            }
        }
    }
}

@Composable
private fun ApprovedPlanWeek(days: List<PlanCalendarDay>, selected: Long?, onChoose: (Long) -> Unit) {
    val p = homeColors()
    val chosen = selected ?: days.firstOrNull { it.isToday }?.startEpochMs
    Surface(color = p.cream.copy(alpha = 0.55f),
        shape = RoundedCornerShape(PesaDesignTokens.cardRadius)) {
        Row(Modifier.fillMaxWidth().padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            days.forEach { day ->
                val active = chosen == day.startEpochMs
                Column(Modifier.weight(1f).heightIn(min = 56.dp)
                    .clip(RoundedCornerShape(PesaDesignTokens.innerRadius))
                    .background(if (active) p.coffee else Color.Transparent)
                    .semantics { stateDescription = listOfNotNull(
                        if (active) "Selected" else null, if (day.hasBill) "Bill due" else null
                    ).joinToString() }
                    .clickable(role = Role.Button) { onChoose(day.startEpochMs) }
                    .padding(vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(day.weekday, fontSize = 11.sp,
                        color = if (active) MaterialTheme.colorScheme.onPrimary else p.ink, maxLines = 1)
                    Text(day.dayOfMonth, fontSize = 16.sp, fontWeight = FontWeight.Bold,
                        color = if (active) MaterialTheme.colorScheme.onPrimary else p.ink)
                    Box(Modifier.size(4.dp).background(
                        if (!day.hasBill) Color.Transparent else if (active) p.white else p.coffee,
                        androidx.compose.foundation.shape.CircleShape))
                }
            }
        }
    }
}

@Composable
private fun ApprovedPlanMoneyCard(data: PlanJourneyView, onDetails: () -> Unit) {
    val p = homeColors()
    var info by remember { mutableStateOf(false) }
    var masked by balanceMaskState()
    Surface(shape = RoundedCornerShape(PesaDesignTokens.cardRadius), color = p.cream) {
        Box(Modifier.fillMaxWidth()) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Spendable money", color = p.ink, fontWeight = FontWeight.SemiBold)
                    IconButton(onClick = { masked = !masked }) {
                        Icon(if (masked) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                            if (masked) "Show balances" else "Hide balances", tint = p.coffee)
                    }
                    IconButton(onClick = { info = true }) {
                        Icon(if (data.spendableNeedsReview) Icons.Rounded.WarningAmber else Icons.Rounded.Info,
                            "How is spendable calculated?", tint = if (data.spendableNeedsReview) p.attention else p.coffee)
                    }
                }
                Row(Modifier.fillMaxWidth().heightIn(min = PesaDesignTokens.minimumTouchTarget).clickable(
                    role = Role.Button, onClickLabel = "View Plan breakdown", onClick = onDetails),
                    verticalAlignment = Alignment.CenterVertically) {
                    Text(if (masked) "••••••" else data.spendable ?: "Unavailable",
                        modifier = Modifier.weight(1f), color = p.ink,
                        fontWeight = FontWeight.Bold, style = MaterialTheme.typography.headlineLarge)
                    Icon(Icons.Rounded.ChevronRight, null, tint = p.coffee)
                }
                if (data.spendablePartial) Text("Some balances are excluded", color = p.coffee,
                    style = MaterialTheme.typography.bodySmall)
            }
        }
    }
    if (info) AlertDialog(onDismissRequest = { info = false },
        title = { Text("About spendable money") },
        text = { Text("Spendable uses recorded balances from your accounts, excludes protected " +
            "savings and reserves unpaid bills for this month. It is an estimate, not a live " +
            "bank balance. PesaTrack refreshes its local view when the app reopens after an " +
            "update or a longer break. A partial amount uses the current recorded balances " +
            "available to PesaTrack. Add or update missing or old balances in Accounts.") },
        confirmButton = { TextButton(onClick = { info = false }) { Text("Got it") } })
}

@Composable
private fun PlanBillEmpty(onAddBill: () -> Unit) {
    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(PesaDesignTokens.innerRadius)) {
        Row(Modifier.padding(horizontal = 12.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("No bills due", Modifier.weight(1f), color = homeColors().muted)
            FilledTonalButton(onClick = onAddBill) { Text("+ Add bill") }
        }
    }
}

@Composable
private fun ApprovedPlanProgress(title: String, percent: Int?,
    icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit,
    action: String = "Set up") {
    val p = homeColors()
    Surface(modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)
        .clickable(role = Role.Button, onClick = onClick),
        shape = RoundedCornerShape(PesaDesignTokens.innerRadius),
        color = MaterialTheme.colorScheme.surface) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(icon, null, tint = p.coffee, modifier = Modifier.size(20.dp))
                Text(title, color = p.ink, fontWeight = FontWeight.SemiBold,
                    fontSize = 14.sp, modifier = Modifier.weight(1f))
                Text(percent?.let { "$it%" } ?: action, color = p.ink,
                    fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                Icon(Icons.Rounded.ChevronRight, null, tint = p.coffee)
            }
            if (percent != null) LinearProgressIndicator(progress = { percent.coerceIn(0, 100) / 100f },
                modifier = Modifier.fillMaxWidth().height(6.dp), color = p.coffee,
                trackColor = p.cream)
        }
    }
}

@Composable
internal fun ApprovedPlanLink(title: String, detail: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit) {
    val p = homeColors()
    Surface(shape = RoundedCornerShape(PesaDesignTokens.innerRadius),
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier.fillMaxWidth().heightIn(min = 60.dp)
            .clickable(role = Role.Button, onClick = onClick)) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Surface(shape = RoundedCornerShape(PesaDesignTokens.iconRadius), color = p.cream) {
                Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) {
                    Icon(icon, null, tint = p.coffee)
                }
            }
            Column(Modifier.weight(1f)) {
                Text(title, color = p.ink, fontWeight = FontWeight.SemiBold)
                Text(detail, color = p.muted, fontSize = 12.sp)
            }
            Icon(Icons.Rounded.ChevronRight, null, tint = p.ink)
        }
    }
}

@Composable
internal fun ApprovedPlanComingUp(bills: List<PlanJourneyBill>, onBills: () -> Unit, onAddBill: () -> Unit, date: Long?) {
    val p = homeColors()
    val locale = LocalConfiguration.current.locales[0]
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(if (date == null) "Upcoming bills" else "Bills · " + SimpleDateFormat("d MMM", locale).format(Date(date)), Modifier.weight(1f), color = p.ink,
                fontSize = 20.sp, fontWeight = FontWeight.Bold)
            TextButton(onClick = onBills) { Text("View all") }
        }
        if (bills.isEmpty()) PlanBillEmpty(onAddBill)
        else bills.forEach { bill ->
            val visual = categoryIconVisual(bill.label)
            Surface(shape = RoundedCornerShape(PesaDesignTokens.cardRadius),
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier.fillMaxWidth().heightIn(min = 64.dp)
                    .clickable(role = Role.Button, onClick = onBills)) {
                Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(Modifier.size(PesaDesignTokens.iconBubble)
                        .clip(RoundedCornerShape(PesaDesignTokens.iconRadius))
                        .background(visual.container), contentAlignment = Alignment.Center) {
                        Icon(visual.icon, null, Modifier.size(21.dp), tint = PremiumVisualTokens.darkCanvas)
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        val due = bill.dueEpochMs?.let {
                            SimpleDateFormat("EEE · d MMM", locale).format(Date(it))
                        } ?: stringResource(R.string.plan_bill_upcoming)
                        Text(bill.label, color = p.ink, fontWeight = FontWeight.SemiBold,
                            fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(due, color = p.muted, fontSize = 12.sp, maxLines = 1)
                        Text(stringResource(bill.paymentState), color = p.muted, style = MaterialTheme.typography.labelMedium)
                    }
                    Text(if (balanceMaskState().value) stringResource(R.string.phase2_amounts_hidden)
                        else bill.amount, color = p.ink, fontWeight = FontWeight.Bold,
                        fontSize = 14.sp, maxLines = 1)
                }
            }
        }
    }
}

@Composable
private fun PhaseThreeBudgetCard(data: PlanJourneyView, onBudget: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(shape = RoundedCornerShape(PesaDesignTokens.cardRadius), color = colors.surface,
        border = androidx.compose.foundation.BorderStroke(PesaDesignTokens.cardOutlineWidth, colors.outlineVariant)) {
        Column(Modifier.fillMaxWidth().padding(PesaDesignTokens.cardContentPadding),
            verticalArrangement = Arrangement.spacedBy(PesaDesignTokens.compactGap)) {
            Text(stringResource(R.string.phase3_monthly_budget), style = MaterialTheme.typography.titleMedium)
            if (balanceMaskState().value) {
                Text(stringResource(R.string.phase2_amounts_hidden))
            } else {
                Text(stringResource(R.string.phase3_budget_progress, data.budgetUsed.orEmpty(), data.budgetLimit.orEmpty()), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                ringFraction(data.budgetPercent)?.let { progress ->
                    LinearProgressIndicator(progress = { progress },
                        modifier = Modifier.fillMaxWidth(),
                        color = if (data.monthlyBudgetOverLimit) colors.error else colors.primary)
                }
                if (data.monthlyBudgetOverLimit) Text(stringResource(R.string.plan_ring_over_limit), color = colors.error)
                data.monthlyDailyPace?.let { Text(stringResource(R.string.phase3_daily_budget_pace, it)) }
                ringFraction(data.monthlyPacePercent)?.let { progress ->
                    Text(stringResource(R.string.phase3_elapsed_pace), style = MaterialTheme.typography.labelMedium)
                    LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth(),
                        color = colors.tertiary)
                }
                Text(stringResource(R.string.phase3_daily_budget_note), style = MaterialTheme.typography.bodySmall)
                data.budgetRows.take(3).forEach { budget ->
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(budget.name, style = MaterialTheme.typography.labelLarge)
                        Text(stringResource(R.string.phase3_budget_progress, budget.amount, budget.target),
                            style = MaterialTheme.typography.bodySmall)
                        ringFraction(budget.percent)?.let { progress ->
                            LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth(),
                                color = if (ringOverLimit(budget.percent)) colors.error else colors.primary)
                        }
                    }
                }
            }
            TextButton(onClick = onBudget, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.emerald_plan_view_budgets))
            }
        }
    }
}
