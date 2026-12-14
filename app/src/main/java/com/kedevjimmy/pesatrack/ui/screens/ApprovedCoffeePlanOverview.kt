package com.kedevjimmy.pesatrack.ui.screens

import com.kedevjimmy.pesatrack.ui.theme.SageHeroArtwork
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
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Wallet
import androidx.compose.material3.AlertDialog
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
import com.kedevjimmy.pesatrack.R
import com.kedevjimmy.pesatrack.ui.theme.PesaDesignTokens
import java.text.SimpleDateFormat
import java.util.Date

/** Approved phone-sized Plan surface. All money and events are sourced by PlanScreen. */
@Composable
internal fun ApprovedCoffeePlanOverview(
    data: PlanJourneyView,
    selectedPeriod: String,
    onPeriod: (String) -> Unit,
    onOtherMonths: () -> Unit,
    onBudget: () -> Unit,
    onGoals: () -> Unit,
    onBills: () -> Unit,
    onDetails: () -> Unit,
    onSalary: () -> Unit
) {
    val p = homeColors()
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Plan your money", fontFamily = FontFamily.SansSerif,
                fontWeight = FontWeight.Bold, fontSize = 19.sp, color = p.ink,
                modifier = Modifier.weight(1f), maxLines = 1,
                overflow = TextOverflow.Ellipsis)
            Surface(
                onClick = onOtherMonths,
                color = Color.Transparent,
                modifier = Modifier.heightIn(min = PesaDesignTokens.minimumTouchTarget)
            ) {
                Row(Modifier.padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(data.month, color = p.coffee, fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold)
                    Icon(Icons.Rounded.KeyboardArrowDown,
                        contentDescription = "Choose Plan month", tint = p.coffee)
                }
            }
        }
        ApprovedPlanMoneyCard(data, onDetails)
        ApprovedPlanWeek(data.week)
        ApprovedPlanComingUp(data.bills.take(2), onBills)
        Text("Your plans", color = p.ink, fontWeight = FontWeight.Bold, fontSize = 20.sp)
        Surface(shape = RoundedCornerShape(PesaDesignTokens.cardRadius), color = p.white) {
            Column {
                ApprovedPlanProgress("Budget", data.budgetPercent, Icons.Rounded.Wallet, onBudget)
                HorizontalDivider(color = p.outline)
                ApprovedPlanProgress("Savings goals", data.goalPercent, Icons.Rounded.Flag, onGoals)
                HorizontalDivider(color = p.outline)
                ApprovedPlanProgress("Payday", null, Icons.Rounded.CalendarMonth, onSalary, "View salary")
            }
        }
    }
}

@Composable
private fun ApprovedPlanWeek(days: List<PlanCalendarDay>) {
    val p = homeColors()
    var chosen by remember(days) { mutableStateOf(days.firstOrNull { it.isToday }?.startEpochMs) }
    Surface(color = p.cream.copy(alpha = 0.55f),
        shape = RoundedCornerShape(PesaDesignTokens.cardRadius)) {
        Row(Modifier.fillMaxWidth().padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            days.forEach { day ->
                val active = chosen == day.startEpochMs
                Column(Modifier.weight(1f).heightIn(min = 56.dp)
                    .clip(RoundedCornerShape(PesaDesignTokens.innerRadius))
                    .background(if (active) p.coffee else Color.Transparent)
                    .clickable(role = Role.Button) { chosen = day.startEpochMs }
                    .padding(vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(day.weekday, fontSize = 11.sp,
                        color = if (active) MaterialTheme.colorScheme.onPrimary else p.ink, maxLines = 1)
                    Text(day.dayOfMonth, fontSize = 16.sp, fontWeight = FontWeight.Bold,
                        color = if (active) MaterialTheme.colorScheme.onPrimary else p.ink)
                }
            }
        }
    }
}

@Composable
private fun ApprovedPlanMoneyCard(data: PlanJourneyView, onDetails: () -> Unit) {
    val p = homeColors()
    var info by remember { mutableStateOf(false) }
    Surface(shape = RoundedCornerShape(PesaDesignTokens.cardRadius),
        color = MaterialTheme.colorScheme.surface) {
        Box {
            SageHeroArtwork(R.drawable.transaction_hero_savings)
            Column(Modifier.fillMaxWidth().padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Spendable money", color = p.coffee, fontWeight = FontWeight.SemiBold,
                        fontSize = 16.sp)
                    IconButton(onClick = { info = true }, modifier = Modifier.size(48.dp)) {
                        Icon(if (data.spendableNeedsReview) Icons.Rounded.WarningAmber
                            else Icons.Rounded.Info,
                            if (data.spendableNeedsReview) "Spendable needs balance review"
                            else "How is spendable calculated?",
                            tint = if (data.spendableNeedsReview) p.attention else p.coffee,
                            modifier = Modifier.size(18.dp))
                    }
                }
                Row(Modifier.fillMaxWidth().clickable(
                    role = Role.Button, onClickLabel = "View Plan breakdown", onClick = onDetails),
                    verticalAlignment = Alignment.CenterVertically) {
                    Text(data.spendable ?: "Unavailable", modifier = Modifier.weight(1f),
                        color = p.ink, fontFamily = FontFamily.SansSerif,
                        fontWeight = FontWeight.Bold, fontSize = 29.sp, lineHeight = 32.sp)
                    Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = p.coffee,
                        modifier = Modifier.size(20.dp))
                }
                if (data.spendablePartial) {
                    Text("Some account balances are excluded.", color = p.coffee,
                        style = MaterialTheme.typography.labelMedium)
                }
                HorizontalDivider(color = p.coffee.copy(alpha = 0.33f))
                Row(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface.copy(alpha = .88f),
                    RoundedCornerShape(PesaDesignTokens.innerRadius)).padding(8.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    ApprovedPlanMiniMoney("Total accounts", data.totalAccounts ?: "—", Modifier.weight(1f))
                    ApprovedPlanMiniMoney("Bills", data.billsTotal ?: "—", Modifier.weight(1f))
                    ApprovedPlanMiniMoney("Protected", data.protectedSavings ?: "—", Modifier.weight(1f))
                }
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
private fun ApprovedPlanMiniMoney(label: String, amount: String, modifier: Modifier) {
    val p = homeColors()
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, color = p.coffee, fontSize = 12.sp)
        Text(amount, color = p.ink, fontSize = 12.sp, fontWeight = FontWeight.Bold,
            maxLines = 1, overflow = TextOverflow.Ellipsis)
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
internal fun ApprovedPlanComingUp(bills: List<PlanJourneyBill>, onBills: () -> Unit) {
    val p = homeColors()
    val locale = LocalConfiguration.current.locales[0]
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Upcoming bills", Modifier.weight(1f), color = p.ink,
                fontSize = 20.sp, fontWeight = FontWeight.Bold)
            TextButton(onClick = onBills) { Text("View all") }
        }
        if (bills.isEmpty()) {
            Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(PesaDesignTokens.cardRadius),
                color = p.white) {
                Column(Modifier.padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Icon(Icons.Rounded.CalendarMonth, null, tint = p.coffee)
                    Text("No upcoming payments", color = p.muted)
                    FilledTonalButton(onClick = onBills) { Text("Manage bills") }
                }
            }
        }
        else bills.forEach { bill ->
            Row(Modifier.fillMaxWidth().heightIn(min = 52.dp)
                .clickable(role = Role.Button, onClick = onBills),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Surface(shape = RoundedCornerShape(PesaDesignTokens.controlRadius),
                    color = p.coffee, modifier = Modifier.size(8.dp)) {}
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    val date = bill.dueEpochMs?.let {
                        SimpleDateFormat("EEE · d MMM", locale).format(Date(it))
                    } ?: "UPCOMING"
                    Text(date.uppercase(locale), color = p.coffee,
                        fontWeight = FontWeight.SemiBold, fontSize = 11.sp)
                    Text(bill.label, color = p.ink, fontWeight = FontWeight.SemiBold,
                        fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Text(bill.amount, color = p.ink, fontWeight = FontWeight.SemiBold,
                    fontSize = 13.sp, maxLines = 1)
            }
            if (bill != bills.last()) HorizontalDivider(color = p.outline.copy(alpha = 0.5f))
        }
    }
}
