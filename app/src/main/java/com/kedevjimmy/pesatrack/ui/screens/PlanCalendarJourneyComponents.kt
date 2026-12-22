package com.kedevjimmy.pesatrack.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material.icons.rounded.Spa
import androidx.compose.material.icons.rounded.Wallet
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kedevjimmy.pesatrack.R
import com.kedevjimmy.pesatrack.ui.theme.PesaDesignTokens

internal data class PlanJourneyBill(
    val label: String,
    val dueLabel: String,
    val amount: String,
    val dueEpochMs: Long?,
    val paymentState: Int = com.kedevjimmy.pesatrack.R.string.phase3_bill_pending
)

internal data class PlanJourneyProgressRow(
    val name: String,
    val amount: String,
    val target: String,
    val percent: Int?
)

internal data class PlanJourneyView(
    val month: String,
    val period: String,
    val hasCycle: Boolean,
    val available: String,
    val starting: String,
    val committed: String,
    val billsTotal: String?,
    val saved: String,
    val received: String,
    val spent: String,
    val fees: String,
    val safeToday: String?,
    val billsPaidPercent: Int?,
    val budgetUsed: String?,
    val budgetLimit: String?,
    val budgetPercent: Int?,
    val goalSaved: String?,
    val goalTarget: String?,
    val goalPercent: Int?,
    val displayedShares: List<Int>?,
    val bills: List<PlanJourneyBill>,
    val week: List<PlanCalendarDay>,
    val spendable: String? = null,
    val everyday: String? = null,
    val leftBills: String? = null,
    val setAside: String? = null,
    val shortfall: String? = null,
    val paydayConfirmed: Boolean = false,
    val liquid: String? = null,
    val totalAccounts: String? = null,
    val protectedSavings: String? = null,
    val spendableNeedsReview: Boolean = true,
    val spendablePartial: Boolean = false,
    val monthlyDailyPace: String? = null,
    val monthlyBudgetOverLimit: Boolean = false,
    val monthlyPacePercent: Int? = null,
    val budgetRows: List<PlanJourneyProgressRow> = emptyList(),
    val goalRows: List<PlanJourneyProgressRow> = emptyList()
)

@Composable
internal fun PlanJourneyOverview(
    data: PlanJourneyView,
    onBudget: () -> Unit,
    onGoals: () -> Unit,
    onBills: () -> Unit,
    onDetails: () -> Unit,
    onSalary: () -> Unit,
    onPayday: () -> Unit = onSalary,
    onAddBill: () -> Unit = onBills
) {
    ApprovedCoffeePlanOverview(data, onBudget, onGoals, onBills, onDetails, onSalary, onPayday, onAddBill)
}

@Composable
internal fun PlanJourneyDetails(
    data: PlanJourneyView,
    onBack: () -> Unit,
    onOtherMonths: () -> Unit,
    onBills: () -> Unit,
    onPayCycle: () -> Unit
) {
    val p = homeColors()
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp),
            verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back to Plan", tint = p.ink)
            }
            Text("Plan details", modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold,
                color = p.ink)
        }
        PlanJourneyMonthMenu(data.month, onOtherMonths)
        PlanJourneyWeek(data.week)
        PlanJourneyBreakdown(data)
        PlanJourneyAllocations(data)
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(data.period, modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.bodySmall,
                color = p.muted)
            TextButton(onClick = onPayCycle) { Text("Manage pay cycle") }
        }
        PlanJourneyBillSection("Bills for this plan", data.bills, onBills)
    }
}

@Composable
private fun PlanJourneyMonthMenu(month: String, onOtherMonths: () -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        Surface(shape = RoundedCornerShape(PesaDesignTokens.controlRadius),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.heightIn(min = 48.dp)
                .clickable(role = Role.Button) { expanded = true }) {
            Row(Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Text(month, color = MaterialTheme.colorScheme.onSurface)
                Icon(Icons.Rounded.KeyboardArrowDown, null,
                    tint = MaterialTheme.colorScheme.onSurface)
            }
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            DropdownMenuItem(text = { Text("$month · current month") },
                onClick = { expanded = false })
            DropdownMenuItem(text = { Text("View other months in Reports") },
                onClick = { expanded = false; onOtherMonths() })
        }
    }
}

@Composable
private fun PlanJourneyWeek(days: List<PlanCalendarDay>) {
    var chosen by remember(days) { mutableStateOf(days.firstOrNull { it.isToday }?.startEpochMs) }
    val p = homeColors()
    Surface(shape = RoundedCornerShape(PesaDesignTokens.cardRadius), color = p.cream) {
        Row(Modifier.fillMaxWidth().padding(8.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            days.forEach { day ->
                val selected = chosen == day.startEpochMs
                Surface(modifier = Modifier.weight(1f)
                    .heightIn(min = 56.dp)
                    .clickable(role = Role.Button) { chosen = day.startEpochMs },
                    color = if (selected) p.coffee else Color.Transparent,
                    shape = RoundedCornerShape(PesaDesignTokens.innerRadius)) {
                    Column(Modifier.padding(vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        val textColor = if (selected) MaterialTheme.colorScheme.onPrimary else p.ink
                        Text(day.weekday, style = MaterialTheme.typography.labelSmall,
                            color = textColor, maxLines = 1)
                        Text(day.dayOfMonth, style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold, color = textColor)
                        if (day.hasBill) {
                            Box(Modifier.size(8.dp).background(
                                if (selected) MaterialTheme.colorScheme.onPrimary else p.coffee,
                                RoundedCornerShape(PesaDesignTokens.controlRadius)))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PlanJourneyAvailableCard(data: PlanJourneyView, onDetails: () -> Unit) {
    val p = homeMonochromeColors()
    Surface(shape = RoundedCornerShape(PesaDesignTokens.cardRadius), color = p.softGreen,
        modifier = Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onDetails)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Icon(Icons.Rounded.Spa, null, Modifier.size(32.dp), tint = p.green)
                Column {
                    Text(stringResource(R.string.home_safe_title),
                        color = p.ink,
                        style = MaterialTheme.typography.bodyMedium)
                    Text(data.spendable ?: "Unavailable", color = p.green,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold)
                }
            }
            PlanMoneyLeftParts(data)
            HorizontalDivider(color = p.line)
            Text("Current total account balance: ${data.totalAccounts ?: "Unavailable"}",
                style = MaterialTheme.typography.bodySmall, color = p.ink)
            Text("Pay-cycle breakdown", style = MaterialTheme.typography.labelSmall,
                color = p.muted)
            Row(Modifier.fillMaxWidth()) {
                PlanJourneyMiniFact("Starting fund", data.starting, Modifier.weight(1f))
                PlanJourneyMiniFact("Committed", data.committed, Modifier.weight(1f))
                PlanJourneyMiniFact("Saved", data.saved, Modifier.weight(1f))
            }
        }
    }
}

/** The parts of money left, so the figures on this card add up. */
@Composable
private fun PlanMoneyLeftParts(data: PlanJourneyView) {
    val unknown = stringResource(R.string.money_left_unknown)
    PlanJourneyMoneyRow(stringResource(R.string.money_left_everyday), data.everyday ?: unknown)
    PlanJourneyMoneyRow(stringResource(if (data.paydayConfirmed) R.string.home_safe_bills
        else R.string.money_left_bills_month), data.leftBills ?: unknown)
    PlanJourneyMoneyRow(stringResource(R.string.money_left_set_aside), data.setAside ?: unknown)
    if (data.safeToday != null) PlanJourneyMoneyRow(
        stringResource(R.string.money_left_per_day), data.safeToday)
    PlanMoneyLeftNotes(data, masked = false)
}

@Composable
internal fun PlanMoneyLeftNotes(data: PlanJourneyView, masked: Boolean) {
    val notes = listOfNotNull(
        data.shortfall?.let {
            stringResource(R.string.money_left_short, if (masked) "••••••" else it)
        },
        if (data.spendablePartial) stringResource(R.string.money_left_partial) else null,
        if (!data.paydayConfirmed) stringResource(R.string.money_left_confirm_payday) else null
    )
    notes.forEach {
        Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun PlanJourneyMiniFact(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier.padding(horizontal = 4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(value, style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.SemiBold,
            maxLines = 2)
        Text(label, style = MaterialTheme.typography.labelSmall,
            color = HomeMonochromePalette.muted)
    }
}

@Composable
private fun PlanJourneyProgressTile(
    title: String, used: String?, limit: String?, percent: Int?,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit, modifier: Modifier
) {
    val p = homeMonochromeColors()
    Surface(modifier = modifier.heightIn(min = PesaDesignTokens.bottomBarHeight + 48.dp)
        .clickable(role = Role.Button, onClick = onClick),
        color = p.surface, shape = RoundedCornerShape(PesaDesignTokens.innerRadius)) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(icon, null, Modifier.size(24.dp), tint = p.green)
                Text(title, fontWeight = FontWeight.Bold, color = p.ink,
                    style = MaterialTheme.typography.bodyMedium)
            }
            Text(if (used != null && limit != null) "$used / $limit" else "No progress yet",
                style = MaterialTheme.typography.labelSmall, color = p.muted,
                maxLines = 2, overflow = TextOverflow.Ellipsis)
            LinearProgressIndicator(progress = { (percent ?: 0).coerceIn(0, 100) / 100f },
                modifier = Modifier.fillMaxWidth().height(8.dp), color = p.green,
                trackColor = p.softGreen)
            Text(if (percent == null) "Set up" else "${percent.coerceAtLeast(0)}%",
                modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.End,
                style = MaterialTheme.typography.labelSmall, color = p.ink)
        }
    }
}

@Composable
private fun PlanJourneyBillsButton(
    bills: List<PlanJourneyBill>, paidPercent: Int?, onClick: () -> Unit
) {
    Surface(shape = RoundedCornerShape(PesaDesignTokens.innerRadius),
        color = HomeMonochromePalette.surface,
        modifier = Modifier.fillMaxWidth().heightIn(min = PesaDesignTokens.bottomBarHeight)
            .clickable(role = Role.Button, onClick = onClick)) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(Icons.Rounded.CalendarMonth, null, tint = HomeMonochromePalette.green)
            Column(Modifier.weight(1f)) {
                Text("Bills", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                Text(if (bills.isEmpty()) "No upcoming payments"
                    else "${bills.size} upcoming payment${if (bills.size == 1) "" else "s"}",
                    style = MaterialTheme.typography.bodySmall,
                    color = HomeMonochromePalette.muted)
                if (paidPercent != null) {
                    Text("${paidPercent.coerceIn(0, 100)}% of this month's scheduled bills paid",
                        style = MaterialTheme.typography.labelSmall,
                        color = HomeMonochromePalette.muted)
                }
            }
            Icon(Icons.Rounded.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurface)
        }
    }
}

@Composable
private fun PlanJourneyBillSection(
    title: String, bills: List<PlanJourneyBill>, onClick: () -> Unit
) {
    val p = homeColors()
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, style = MaterialTheme.typography.titleMedium,
            color = p.ink, fontWeight = FontWeight.Bold)
        if (bills.isEmpty()) {
            Text("No upcoming bills. You're all clear for now.",
                style = MaterialTheme.typography.bodyMedium, color = p.muted)
        } else bills.forEachIndexed { index, bill ->
            Row(Modifier.fillMaxWidth().heightIn(min = PesaDesignTokens.bottomBarHeight)
                .clickable(role = Role.Button, onClick = onClick),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Surface(color = p.cream,
                    shape = RoundedCornerShape(PesaDesignTokens.iconRadius)) {
                    Box(Modifier.size(PesaDesignTokens.minimumTouchTarget),
                        contentAlignment = Alignment.Center) {
                        Icon(if (bill.label.contains("rent", ignoreCase = true))
                            Icons.Rounded.Home else Icons.Rounded.ReceiptLong,
                            null, tint = p.coffee)
                    }
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(bill.label, color = p.ink, fontWeight = FontWeight.SemiBold,
                        style = MaterialTheme.typography.bodyMedium, maxLines = 1,
                        overflow = TextOverflow.Ellipsis)
                    Text(bill.dueLabel, color = p.muted,
                        style = MaterialTheme.typography.bodySmall, maxLines = 2)
                }
                Text(bill.amount, color = p.ink, fontWeight = FontWeight.SemiBold,
                    style = MaterialTheme.typography.bodyMedium, maxLines = 2)
                Icon(Icons.Rounded.ChevronRight, null, tint = p.ink)
            }
            if (index != bills.lastIndex) HorizontalDivider(
                color = p.outline.copy(alpha = PesaDesignTokens.faintDividerAlpha))
        }
    }
}

@Composable
private fun PlanJourneyBreakdown(data: PlanJourneyView) {
    val p = homeColors()
    Surface(shape = RoundedCornerShape(PesaDesignTokens.innerRadius),
        color = p.white) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (LocalConfiguration.current.fontScale > 1.15f) {
                listOf(
                    "Starting fund" to data.starting, "Committed" to data.committed,
                    "Saved" to data.saved, "Cycle remaining" to data.available
                ).chunked(2).forEach { pair ->
                    Row(Modifier.fillMaxWidth()) {
                        pair.forEach { (label, amount) ->
                            PlanJourneyDetailMetric(label, amount, Modifier.weight(1f))
                        }
                    }
                }
            } else {
                Row(Modifier.fillMaxWidth()) {
                    listOf(
                        "Starting fund" to data.starting, "Committed" to data.committed,
                        "Saved" to data.saved, "Cycle remaining" to data.available
                    ).forEach { (label, amount) ->
                        PlanJourneyDetailMetric(label, amount, Modifier.weight(1f))
                    }
                }
            }
            Text("Other money movements and allocations are below.",
                style = MaterialTheme.typography.labelSmall, color = p.muted)
        }
    }
}

@Composable
private fun PlanJourneyDetailMetric(label: String, value: String, modifier: Modifier) {
    Column(modifier.padding(horizontal = 4.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(when (label) {
            "Starting fund" -> Icons.Rounded.Wallet
            "Committed" -> Icons.Rounded.CalendarMonth
            "Saved" -> Icons.Rounded.Savings
            else -> Icons.Rounded.Spa
        }, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(24.dp))
        Text(label, style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurface, maxLines = 2)
        Text(value, fontWeight = FontWeight.Bold,
            style = MaterialTheme.typography.labelSmall,
            color = if (label == "Cycle remaining") MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.onSurface, maxLines = 3)
    }
}

@Composable
private fun PlanJourneyAllocations(data: PlanJourneyView) {
    val p = homeColors()
    Surface(shape = RoundedCornerShape(PesaDesignTokens.cardRadius), color = p.white) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Your allocations", style = MaterialTheme.typography.titleMedium,
                color = p.ink, fontWeight = FontWeight.Bold)
            Text("Current pay-cycle amounts", style = MaterialTheme.typography.bodySmall,
                color = p.muted)
            val labels = listOf("Committed" to data.committed, "Saved" to data.saved,
                "Cycle remaining" to data.available)
            val tints = listOf(p.coffee, p.outline, p.cream)
            if (data.displayedShares != null) {
                Row(Modifier.fillMaxWidth().height(16.dp)
                    .clip(RoundedCornerShape(PesaDesignTokens.controlRadius))) {
                    data.displayedShares.forEachIndexed { index, share ->
                        if (share > 0) Box(Modifier.weight(share.toFloat())
                            .fillMaxHeight().background(tints[index]))
                    }
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                labels.forEachIndexed { index, (label, amount) ->
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(label, style = MaterialTheme.typography.labelSmall, color = p.muted)
                        Text(amount, style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold, color = p.ink, maxLines = 2)
                        data.displayedShares?.get(index)?.let { share ->
                            Text("$share%", style = MaterialTheme.typography.labelSmall,
                                color = p.muted)
                        }
                    }
                }
            }
            Text("Percentages compare these three amounts only; other money movements are below.",
                style = MaterialTheme.typography.labelSmall, color = p.muted)
            HorizontalDivider(color = p.outline)
            PlanJourneyMoneyRow("Income received", data.received)
            PlanJourneyMoneyRow("Spent", data.spent)
            PlanJourneyMoneyRow("Fees", data.fees)
        }
    }
}

@Composable
private fun PlanJourneyMoneyRow(label: String, amount: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(amount, style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
    }
}
