package com.kedevjimmy.pesatrack.ui.screens

import androidx.compose.ui.res.stringResource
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
import com.kedevjimmy.pesatrack.ui.theme.PesaDesignTokens
import com.kedevjimmy.pesatrack.data.local.CategoryStore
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
    SageBalanceCard(stringResource(R.string.home_safe_title), available, brownHomeBalanceSubtitle(partial),
        hidden, onToggle, onAccounts)
}

/** Eight midnight boundaries (device time zone) covering today and the six days before it. */
internal fun homeWeekDayStarts(nowMs: Long = System.currentTimeMillis()): List<Long> {
    val cal = Calendar.getInstance().apply {
        timeInMillis = nowMs
        set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        add(Calendar.DAY_OF_YEAR, -6)
    }
    return List(8) { cal.timeInMillis.also { cal.add(Calendar.DAY_OF_YEAR, 1) } }
}

/** v2 week strip: recorded spending per day for the last seven days, today highlighted. */
@Composable
internal fun HomeWeekCard(values: List<Long>, dayStarts: List<Long>, hidden: Boolean,
    format: (Long) -> String) {
    val colors = MaterialTheme.colorScheme
    val locale = LocalConfiguration.current.locales[0]
    val labels = remember(dayStarts, locale) {
        val dayFormat = SimpleDateFormat("EEEEE", locale)
        dayStarts.dropLast(1).map { dayFormat.format(Date(it)) }
    }
    val total = values.sum()
    Surface(shape = MaterialTheme.shapes.large, color = colors.surface) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Column {
                Text(stringResource(R.string.home_week_title), style = MaterialTheme.typography.labelLarge,
                    color = colors.onSurfaceVariant)
                Text(if (hidden) "••••••" else format(total),
                    style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.ExtraBold)
            }
            WeekBars(values, labels, values.lastIndex,
                stringResource(if (hidden) R.string.home_week_hidden_desc else R.string.home_week_desc),
                hidden)
        }
    }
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
                Surface(Modifier.size(56.dp), shape = RoundedCornerShape(PesaDesignTokens.iconRadius),
                    color = p.cream) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(shortcut.icon, null, Modifier.size(24.dp), tint = p.coffee)
                    }
                }
                Text(shortcut.label, color = p.ink, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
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
        Surface(color = p.cream, shape = RoundedCornerShape(PesaDesignTokens.cardRadius)) {
            Row(Modifier.fillMaxWidth().padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(Modifier.size(48.dp).clip(RoundedCornerShape(PesaDesignTokens.iconRadius))
                    .background(p.white), contentAlignment = Alignment.Center) {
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
internal fun HomeMonthCard(
    month: String, spending: String?, showMonth: Boolean, tip: HomeGuidanceAction?,
    onMonth: () -> Unit, onGuidance: () -> Unit, onTotalsInfo: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    Surface(shape = MaterialTheme.shapes.large, color = colors.surfaceVariant) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
            if (showMonth) {
                Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(onClick = onMonth),
                    verticalAlignment = Alignment.CenterVertically) {
                    Text(month, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                    Icon(Icons.Rounded.ExpandMore, null, tint = colors.primary)
                }
                Text(spending ?: stringResource(R.string.home_unavailable),
                    style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                Text(stringResource(R.string.home_month_cost), color = colors.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(bottom = 8.dp))
                TextButton(onClick = onTotalsInfo,
                    modifier = Modifier.heightIn(min = PesaDesignTokens.minimumTouchTarget)) {
                    Text(stringResource(R.string.home_cash_flow_link))
                }
            }
            if (tip != null) {
                if (showMonth) HorizontalDivider(color = colors.outlineVariant)
                Row(Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    .clickable(onClickLabel = stringResource(R.string.home_guidance), onClick = onGuidance)
                    .padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(Icons.Rounded.Insights, null, tint = colors.primary)
                    Text(tip.title, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                    Icon(Icons.Rounded.ChevronRight, null, tint = colors.primary)
                }
            }
        }
    }
}

private fun homeReadableMovementColor(direction: MoneyDirection, dark: Boolean): Color =
    if (!dark) moneyMovementColor(direction) else when (direction) {
        MoneyDirection.INCOME -> PremiumVisualTokens.darkMoneyIn
        MoneyDirection.EXPENSE -> PremiumVisualTokens.darkMoneyOut
        MoneyDirection.TRANSFER -> PremiumVisualTokens.darkTransfer
        else -> PremiumVisualTokens.darkMuted
    }

@Composable
internal fun BrownHomeRecent(
    rows: List<StoredTransaction>, money: (Long) -> String,
    onOpen: (Long) -> Unit, onSeeAll: () -> Unit, hidden: Boolean = false, mpesaOnly: Boolean = false
) {
    val p = homeColors()
    val locale = LocalConfiguration.current.locales[0]
    val context = LocalContext.current
    val categories = remember(context) { CategoryStore.get(context) }
    val timeFormat = remember(locale) { SimpleDateFormat("d MMM · h:mm a", locale) }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        BrownHomeSectionTitle(stringResource(if (mpesaOnly) R.string.phase2_recent_mpesa else R.string.home_recent_title),
            "See all", onSeeAll)
        if (rows.isEmpty()) {
            Text("No recorded activity this month", Modifier.clickable(onClick = onSeeAll)
                .padding(vertical = 10.dp), color = p.muted, fontSize = 13.sp)
        }
        rows.take(3).forEach { row ->
            val income = row.direction == MoneyDirection.INCOME.name
            val expense = row.direction == MoneyDirection.EXPENSE.name
            val title = row.paymentDisplayName()?.takeIf(String::isNotBlank)
                ?: if (income) "Income" else if (expense) "Expense" else "Transfer"
            val visual = when {
                income -> categoryIconVisual("Income")
                expense -> categoryIconVisual(row.category)
                else -> categoryIconVisual("Transfer")
            }
            val large = androidx.compose.ui.platform.LocalDensity.current.fontScale > 1.35f
            val amount = if (hidden) stringResource(R.string.phase2_amounts_hidden)
                else (if (income) "+" else if (expense) "−" else "") + money(row.amountMinor)
            val amountColor = homeReadableMovementColor(runCatching { MoneyDirection.valueOf(row.direction) }
                .getOrDefault(MoneyDirection.NEUTRAL), p.canvas == PremiumVisualTokens.darkCanvas)
            Row(Modifier.fillMaxWidth().heightIn(min = 54.dp).clickable(onClick = { onOpen(row.id) }),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.size(PesaDesignTokens.iconBubble).clip(RoundedCornerShape(PesaDesignTokens.iconRadius))
                    .background(visual.container), contentAlignment = Alignment.Center) {
                    Icon(visual.icon, null, Modifier.size(21.dp), tint = PremiumVisualTokens.darkCanvas)
                }
                Column(Modifier.weight(1f)) {
                    Text(title, color = p.ink, style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold, maxLines = if (large) 3 else 1, overflow = TextOverflow.Ellipsis)
                    Text("${categories.labelFor(row.category)} · ${timeFormat.format(Date(row.occurredAtEpochMs))}",
                        color = p.muted, style = MaterialTheme.typography.bodySmall, maxLines = if (large) 3 else 1)
                    if (large) Text(amount, color = amountColor, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                }
                if (!large) Text(amount, color = amountColor, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
            }
            HorizontalDivider(color = p.outline.copy(alpha = .35f))
        }
    }
}

@Composable
internal fun BrownHomeReviewStatus(pending: Int?, onReview: () -> Unit) {
    val p = homeColors()
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp)
        .clip(RoundedCornerShape(PesaDesignTokens.cardRadius)).background(if ((pending ?: 0) > 0) p.attention.copy(alpha = .16f) else p.cream)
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
