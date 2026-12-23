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
import com.kedevjimmy.pesatrack.data.local.StoredTransaction
import com.kedevjimmy.pesatrack.domain.model.MoneyDirection
import java.text.SimpleDateFormat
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

private fun homeReadableMovementColor(direction: MoneyDirection, dark: Boolean): Color =
    if (!dark) moneyMovementColor(direction) else when (direction) {
        MoneyDirection.INCOME -> PremiumVisualTokens.darkMoneyIn
        MoneyDirection.EXPENSE -> PremiumVisualTokens.darkMoneyOut
        MoneyDirection.TRANSFER -> PremiumVisualTokens.darkTransfer
        else -> PremiumVisualTokens.darkMuted
    }

@Composable
internal fun BrownHomeRecent(rows: List<StoredTransaction>, onOpen: (Long) -> Unit, onSeeAll: () -> Unit, hidden: Boolean) = Column {
    PlanPageHeading(stringResource(R.string.home_recent_title)) { TextButton(onSeeAll) { Text(stringResource(R.string.rpt_see_all)) } }
    if (rows.isEmpty()) Text(stringResource(R.string.home_recent_empty), color = MaterialTheme.colorScheme.onSurfaceVariant,
        style = MaterialTheme.typography.bodyMedium)
    HomePayments(rows.take(3), onOpen, hidden)
}

@Composable
internal fun HomePayments(rows: List<StoredTransaction>, onOpen: (Long) -> Unit, hidden: Boolean) {
    val p = homeColors()
    val locale = LocalConfiguration.current.locales[0]
    val context = LocalContext.current
    val categories = remember(context) { CategoryStore.get(context) }
    val timeFormat = remember(locale) { SimpleDateFormat("d MMM · h:mm a", locale) }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        rows.forEachIndexed { index, row ->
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
                else (if (income) "+" else if (expense) "−" else "") + com.kedevjimmy.pesatrack.domain.model.KesMoneyFormat.amount(row.amountMinor)
            val amountColor = if (expense) p.ink else homeReadableMovementColor(runCatching { MoneyDirection.valueOf(row.direction) }
                .getOrDefault(MoneyDirection.NEUTRAL), p.canvas == PremiumVisualTokens.darkCanvas)
            Row(Modifier.fillMaxWidth().heightIn(min = 54.dp).clickable(onClick = { onOpen(row.id) }),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                CategoryMark(visual)
                Column(Modifier.weight(1f)) {
                    Text(title, color = p.ink, style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold, maxLines = if (large) 3 else 1, overflow = TextOverflow.Ellipsis)
                    Text("${categories.labelFor(row.category)} · ${timeFormat.format(Date(row.occurredAtEpochMs))}",
                        color = p.muted, style = MaterialTheme.typography.bodySmall, maxLines = if (large) 3 else 1)
                    if (large) Text(amount, color = amountColor, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                }
                if (!large) Text(amount, color = amountColor, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
            }
            if (index != rows.lastIndex) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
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
