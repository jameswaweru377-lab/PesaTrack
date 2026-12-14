package com.kedevjimmy.pesatrack.ui.screens

import com.kedevjimmy.pesatrack.ui.theme.SageHeroArtwork
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kedevjimmy.pesatrack.R
import com.kedevjimmy.pesatrack.ui.theme.PremiumVisualTokens
import com.kedevjimmy.pesatrack.data.local.PaydayAccountSnapshot
import com.kedevjimmy.pesatrack.data.local.StoredTransaction
import com.kedevjimmy.pesatrack.domain.model.MoneyDirection
import com.kedevjimmy.pesatrack.domain.rules.TrackedAccountGroup
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date

/** Reference photography is decorative; all displayed financial figures remain ledger-backed. */
internal fun brownHomeBalanceSubtitle(partial: Boolean): String =
    if (partial) "After unpaid bills (some balances missing)" else "After unpaid bills"

/** Single ledger-backed Home balance hero; no pager or second promotional slide. */
@Composable
internal fun BrownHomeHero(available: String, onAccounts: () -> Unit, partial: Boolean,
    hidden: Boolean, onToggle: () -> Unit) {
    SageBalanceCard("Available money", available, brownHomeBalanceSubtitle(partial),
        R.drawable.ivory_skyline, hidden, onToggle, onAccounts)
}

private data class BrownShortcut(val label: String, val icon: ImageVector)

@Composable
internal fun BrownHomeShortcuts(
    onAdd: () -> Unit, onBudgets: () -> Unit, onGoals: () -> Unit, onReports: () -> Unit
) {
    val p = homeColors()
    val shortcuts = listOf(
        BrownShortcut("Add", Icons.Outlined.Add),
        BrownShortcut("Budgets", Icons.Outlined.PieChart),
        BrownShortcut("Goals", Icons.Outlined.TrackChanges),
        BrownShortcut("Reports", Icons.Outlined.Assessment)
    )
    val actions = listOf(onAdd, onBudgets, onGoals, onReports)
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
        shortcuts.forEachIndexed { index, shortcut ->
            Column(Modifier.weight(1f).clickable(onClick = actions[index]),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Surface(Modifier.size(48.dp), shape = CircleShape,
                    color = if (p.canvas == PremiumVisualTokens.darkCanvas) p.cream else PremiumVisualTokens.sage.copy(alpha = .75f)) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(shortcut.icon, null, Modifier.size(24.dp), tint = p.coffee)
                    }
                }
                Text(shortcut.label, color = p.ink, fontSize = 12.sp)
            }
        }
    }
}

@Composable
internal fun BrownHomeSectionTitle(title: String, action: String, onAction: () -> Unit) {
    val p = homeColors()
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f), color = p.ink, fontSize = 18.sp,
            fontWeight = FontWeight.Bold, letterSpacing = (-.5).sp)
        Row(Modifier.heightIn(min = 48.dp).clickable(onClick = onAction),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(action, color = p.coffee, fontSize = 12.sp)
            Icon(Icons.Rounded.ArrowForward, null, Modifier.size(18.dp), tint = p.coffee)
        }
    }
}

/** Absence, unknown quality and incomplete account groups must never become a fake balance. */
internal fun trustedBrownHomeBalance(
    group: TrackedAccountGroup, snapshots: List<PaydayAccountSnapshot>
): Long? = VerifiedAccountBalancePolicy.groupTotal(group.accountIds, snapshots)

@Composable
internal fun BrownHomeAccounts(
    groups: List<TrackedAccountGroup>, balances: List<PaydayAccountSnapshot>,
    money: (Long) -> String, onAccounts: () -> Unit, hidden: Boolean, onAddBalance: (String) -> Unit
) {
    val p = homeColors()
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        BrownHomeSectionTitle("Your accounts", "View all", onAccounts)
        if (groups.isEmpty()) {
            Text("Connect or confirm your accounts", Modifier.fillMaxWidth()
                .clickable(onClick = onAccounts).padding(vertical = 12.dp),
                color = p.muted, fontSize = 13.sp)
        } else {
            Surface(shape = RoundedCornerShape(16.dp), color = p.white) {
                Column {
                    groups.take(2).forEachIndexed { index, group ->
                        if (index > 0) HorizontalDivider(color = p.outline.copy(alpha = .5f))
                        val amount = trustedBrownHomeBalance(group, balances)
                        val id = group.accountIds.singleOrNull()
                        val add = !hidden && id != null && amount == null
                        BrownAccountTile(group.displayName,
                            if (hidden) "••••••" else amount?.let(money) ?: if (add) "Add balance" else "Review balances",
                            Modifier.fillMaxWidth()) {
                            if (add && id != null) onAddBalance(id) else onAccounts()
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BrownAccountTile(name: String, balance: String,
    modifier: Modifier, onClick: () -> Unit
) {
    val p = homeColors()
    Row(modifier.heightIn(min = 48.dp).clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        AccountProviderMark(name, Modifier.size(32.dp))
        Text(name, Modifier.weight(1f), color = p.ink, fontWeight = FontWeight.Medium)
        Text(balance, Modifier.weight(1f), color = p.ink, fontSize = 13.sp,
            textAlign = androidx.compose.ui.text.style.TextAlign.End, fontWeight = FontWeight.SemiBold)
        Icon(Icons.Rounded.ChevronRight, null, tint = p.coffee)
    }
}

@Composable
internal fun BrownHomeUpcoming(
    items: List<ReferenceUpcomingEntry>, onPlan: () -> Unit,
    onBills: () -> Unit, onSalary: () -> Unit
) {
    val p = homeColors()
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        BrownHomeSectionTitle("Coming up", "View plan", onPlan)
        Surface(color = p.cream, shape = RoundedCornerShape(16.dp)) {
            Row(Modifier.fillMaxWidth().padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(Modifier.size(48.dp).clip(RoundedCornerShape(12.dp))
                    .background(PremiumVisualTokens.sand), contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.CalendarMonth, null, Modifier.size(27.dp), tint = p.coffee)
                }
                Column(Modifier.weight(1f)) {
                    if (items.isEmpty()) {
                        Text("Nothing scheduled yet", Modifier.padding(vertical = 10.dp),
                            color = p.muted, fontSize = 13.sp)
                    }
                    items.take(2).forEachIndexed { index, item ->
                        if (index > 0) HorizontalDivider(color = p.outline.copy(alpha = .65f))
                        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp)
                            .clickable(onClick = if (item.isSalary) onSalary else onBills),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                            Column(Modifier.weight(1f)) {
                                Text(item.title, color = p.ink, fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold, maxLines = 1)
                                Text(item.whenText, color = p.coffee, fontSize = 10.sp)
                            }
                            Text(item.amount, color = p.ink, fontWeight = FontWeight.Bold,
                                fontSize = 11.sp, maxLines = 1)
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun BrownHomeMonthlySnapshot(
    month: String, spending: String, onReports: () -> Unit, onMonth: () -> Unit
) {
    val p = homeColors()
    Box(Modifier.fillMaxWidth().heightIn(min = 124.dp).clip(RoundedCornerShape(20.dp))) {
        SageHeroArtwork(R.drawable.transaction_hero_fees)
        Column(Modifier.align(Alignment.CenterStart).padding(start = 16.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text("MONTHLY SNAPSHOT", color = p.coffee, fontSize = 10.sp,
                fontWeight = FontWeight.Bold, letterSpacing = .4.sp)
            Text("${month.substringBefore(' ')} spending", color = p.ink,
                fontFamily = FontFamily.SansSerif, fontSize = 22.sp,
                fontWeight = FontWeight.SemiBold, maxLines = 1)
            Text("$spending including fees", color = p.ink, fontSize = 12.sp,
                fontWeight = FontWeight.Medium)
            Box(Modifier.heightIn(min = 48.dp).clickable(onClick = onReports),
                contentAlignment = Alignment.CenterStart) {
                Row(Modifier.height(40.dp).clip(CircleShape).background(if (p.canvas == Color(0xFF080706)) BrownHomePalette.coffee else p.coffee)
                    .padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("VIEW REPORT", color = Color.White, fontSize = 10.sp,
                        fontWeight = FontWeight.Bold)
                    Icon(Icons.Rounded.ArrowForward, null, Modifier.size(17.dp), tint = Color.White)
                }
            }
        }
        Box(Modifier.align(Alignment.TopEnd).padding(4.dp).size(48.dp)
            .clickable(onClick = onMonth), contentAlignment = Alignment.Center) {
            Box(Modifier.size(40.dp).clip(CircleShape).background(if (p.canvas == Color(0xFF080706)) BrownHomePalette.coffee else p.coffee),
                contentAlignment = Alignment.Center) {
                Text(month.take(3).uppercase(), fontSize = 12.sp,
                    fontWeight = FontWeight.Bold, color = Color.White)
            }
        }
    }
}

private fun homeReadableMovementColor(direction: MoneyDirection, dark: Boolean): Color =
    if (!dark) moneyMovementColor(direction) else when (direction) {
        MoneyDirection.INCOME -> PremiumVisualTokens.darkMoneyIn
        MoneyDirection.EXPENSE -> PremiumVisualTokens.darkMoneyOut
        MoneyDirection.TRANSFER -> PremiumVisualTokens.darkTransfer
        else -> Color(0xFFD5C8C0)
    }

@Composable
internal fun BrownHomeRecent(
    rows: List<StoredTransaction>, money: (Long) -> String,
    onOpen: (Long) -> Unit, onSeeAll: () -> Unit
) {
    val p = homeColors()
    val locale = LocalConfiguration.current.locales[0]
    val timeFormat = remember(locale) { SimpleDateFormat("d MMM · h:mm a", locale) }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        BrownHomeSectionTitle("Recent activity", "View all", onSeeAll)
        if (rows.isEmpty()) {
            Text("No recorded activity this month", Modifier.clickable(onClick = onSeeAll)
                .padding(vertical = 10.dp), color = p.muted, fontSize = 13.sp)
        }
        rows.take(4).forEach { row ->
            val income = row.direction == MoneyDirection.INCOME.name
            val expense = row.direction == MoneyDirection.EXPENSE.name
            val title = row.counterparty?.takeIf(String::isNotBlank)
                ?: if (income) "Income" else if (expense) "Expense" else "Transfer"
            val icon = when {
                income -> Icons.Rounded.SouthWest
                expense -> categoryIconVisual(row.category).icon
                else -> Icons.Rounded.SwapHoriz
            }
            Row(Modifier.fillMaxWidth().heightIn(min = 54.dp)
                .clickable(onClick = { onOpen(row.id) }),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.size(40.dp).clip(RoundedCornerShape(12.dp))
                    .background(p.cream), contentAlignment = Alignment.Center) {
                    Icon(icon, null, Modifier.size(21.dp),
                        tint = homeReadableMovementColor(
                            runCatching { MoneyDirection.valueOf(row.direction) }
                                .getOrDefault(MoneyDirection.NEUTRAL),
                            p.canvas == Color(0xFF080706)
                        ))
                }
                Column(Modifier.weight(1f)) {
                    Text(title, fontSize = 13.sp, color = p.ink,
                        fontWeight = FontWeight.SemiBold, maxLines = 1,
                        overflow = TextOverflow.Ellipsis)
                    Text("${row.category} · ${timeFormat.format(Date(row.occurredAtEpochMs))}",
                        color = p.muted, fontSize = 11.sp, maxLines = 1)
                }
                Text((if (income) "+" else if (expense) "−" else "") + money(row.amountMinor),
                    color = homeReadableMovementColor(
                        runCatching { MoneyDirection.valueOf(row.direction) }
                            .getOrDefault(MoneyDirection.NEUTRAL),
                        p.canvas == Color(0xFF080706)
                    ), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }
            HorizontalDivider(color = p.outline.copy(alpha = .35f))
        }
    }
}

@Composable
internal fun BrownHomeReviewStatus(pending: Int?, onReview: () -> Unit) {
    val p = homeColors()
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp)
        .clip(RoundedCornerShape(12.dp)).background(if ((pending ?: 0) > 0) if (p.canvas == PremiumVisualTokens.darkCanvas) p.attention.copy(alpha = .18f) else PremiumVisualTokens.gold.copy(alpha = .65f) else p.cream)
        .clickable(onClick = onReview).padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Icon(if (pending != null && pending > 0) Icons.Outlined.FactCheck
             else Icons.Rounded.CheckCircleOutline, null, Modifier.size(21.dp), tint = p.coffee)
        Text(homeQuickReviewTitle(pending), Modifier.weight(1f),
            color = p.ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        Icon(Icons.Rounded.ChevronRight, "Review", Modifier.size(19.dp), tint = p.coffee)
    }
}

@Composable
internal fun BrownHomeFinancialInsight(
    guidance: List<HomeGuidanceAction>,
    trustedRowCount: Int,
    onOpenReports: () -> Unit
) {
    val p = homeColors()
    val (headline, description) = homeInsightCardText(guidance, trustedRowCount)
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
        .background(p.cream).clickable(onClick = onOpenReports)
        .padding(horizontal = 12.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Icon(Icons.Rounded.Insights, null, Modifier.size(21.dp), tint = p.coffee)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text("Financial Insights", color = p.ink, fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold)
            Text(headline, color = p.ink, fontSize = 11.sp,
                fontWeight = FontWeight.Medium)
            Text(description, color = p.muted, fontSize = 10.sp,
                maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        Icon(Icons.Rounded.ChevronRight, "Open reports", Modifier.size(19.dp), tint = p.coffee)
    }
}
