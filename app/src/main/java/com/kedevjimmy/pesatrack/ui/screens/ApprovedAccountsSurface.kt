package com.kedevjimmy.pesatrack.ui.screens

import androidx.compose.material3.MaterialTheme

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.kedevjimmy.pesatrack.R
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.zIndex
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kedevjimmy.pesatrack.ui.theme.PremiumVisualTokens
import com.kedevjimmy.pesatrack.ui.theme.PesaDesignTokens
import com.kedevjimmy.pesatrack.data.local.ObservedInvestmentPosition
import com.kedevjimmy.pesatrack.data.local.ObservedInvestmentEvent
import com.kedevjimmy.pesatrack.data.local.StoredTransaction
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val mutedCoffee = PremiumVisualTokens.muted
private val ivory = PremiumVisualTokens.card

/** Short screen label only; the full identifier is never shown in this list. */
internal fun compactAccountLabel(raw: String): String = raw
    .replace(Regex("(?i)\\s+Kenya(?=\\s*(?:\\(|$))"), "")
    .replace(Regex("\\(\\s*•+\\s*([^)]*)\\)")) { match ->
        val suffix = match.groupValues[1].trim()
        if (suffix.matches(Regex("[A-Za-z0-9]{1,4}"))) "··· ${suffix.takeLast(3)}"
        else ""
    }.trimEnd()

@Composable
internal fun ApprovedBalanceHero(
    summary: VerifiedAccountBalanceSummary, hidden: Boolean, onBreakdown: () -> Unit, onToggleHidden: () -> Unit
) {
    val canvas = PesaDesignTokens.emeraldAccountHero
    val caption = if (summary.complete) "Balances from ${summary.accountCount} accounts"
        else "${summary.recordedCount} of ${summary.accountCount} balances recorded · estimates excluded"
    Surface(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large, color = canvas, contentColor = PremiumVisualTokens.card) {
        Column(Modifier.fillMaxWidth().padding(PesaDesignTokens.cardContentPadding), verticalArrangement = Arrangement.spacedBy(PesaDesignTokens.compactGap)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(if (summary.complete) "Total across accounts" else "Recorded balances", Modifier.weight(1f),
                    style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                IconButton(onClick = onToggleHidden) {
                    Icon(if (hidden) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                        stringResource(if (hidden) R.string.hero_show_balances else R.string.hero_hide_balances), tint = PremiumVisualTokens.card)
                }
            }
            Text(if (hidden) stringResource(R.string.phase2_amounts_hidden) else summary.totalMinor?.let(::formatKesAmount) ?: "Unavailable",
                style = MaterialTheme.typography.displayMedium, fontWeight = FontWeight.ExtraBold)
            if (LocalConfiguration.current.fontScale > 1.35f) {
                Text(caption, style = MaterialTheme.typography.bodySmall)
                TextButton(onClick = onBreakdown) { Text(stringResource(R.string.hero_breakdown), color = PremiumVisualTokens.card) }
            } else Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(caption, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                TextButton(onClick = onBreakdown) { Text(stringResource(R.string.hero_breakdown), color = PremiumVisualTokens.card) }
            }
        }
    }
}

@Composable
internal fun ApprovedAccountsList(lines: List<AccountDisplayLine>, savings: List<AccountDisplayLine>,
    hidden: Boolean, onAccountClick: ((String) -> Unit)?, onAdd: (() -> Unit)?,
    onBalanceClick: ((String) -> Unit)?) {
    Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            AccountHeading("Your accounts", Modifier.weight(1f))
            if (onAdd != null) OutlinedButton(onClick = onAdd,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                shape = RoundedCornerShape(8.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary)) {
                Text("Add account", color = MaterialTheme.colorScheme.primary)
                Icon(Icons.Rounded.Add, null, Modifier.padding(start = 4.dp).size(18.dp), tint = MaterialTheme.colorScheme.primary)
            }
        }
        lines.forEachIndexed { index, line ->
            WalletCard(line, index, hidden, true, Modifier,
                onBalanceClick = line.accountId?.let { id -> onBalanceClick?.let { cb -> { cb(id) } } },
                onClick = { line.accountId?.let { onAccountClick?.invoke(it) } })
        }
        if (savings.isNotEmpty()) {
            AccountHeading(stringResource(R.string.emerald_accounts_protected))
            savings.forEachIndexed { index, line ->
                WalletCard(line, index, hidden, true, Modifier,
                    onBalanceClick = line.accountId?.let { id -> onBalanceClick?.let { cb -> { cb(id) } } },
                    onClick = { line.accountId?.let { onAccountClick?.invoke(it) } })
            }
        }
    }
}

/** Independent full-width wallet card; no information is hidden by a stacked deck. */
@Composable
private fun WalletCard(
    line: AccountDisplayLine, index: Int, hidden: Boolean, isFront: Boolean, modifier: Modifier,
    onBalanceClick: (() -> Unit)?, onClick: () -> Unit
) {
    val pastel = when {
        line.name.contains("M-Pesa", true) -> PremiumVisualTokens.leaf
        line.name.contains("I&M", true) || line.name.contains("bank", true) ->
            androidx.compose.ui.graphics.lerp(PremiumVisualTokens.transfer, Color.White, .6f)
        line.name.contains("Shwari", true) || line.name.contains("lock", true) -> PremiumVisualTokens.gold
        else -> listOf(PremiumVisualTokens.leaf, PremiumVisualTokens.gold)[index % 2]
    }
    val ink = MaterialTheme.colorScheme.onSurface
    val evidence = walletEvidence(line.balanceMinor, line.quality, line.observedAt, System.currentTimeMillis())
    val amount = when {
        hidden -> stringResource(R.string.phase2_amounts_hidden)
        evidence == WalletEvidence.UNKNOWN -> stringResource(R.string.phase3_balance_unknown)
        else -> line.balanceMinor?.let(::formatKesAmount) ?: stringResource(R.string.phase3_balance_unknown)
    }
    val label = compactAccountLabel(line.name)
    Surface(modifier.fillMaxWidth().heightIn(min = PesaDesignTokens.minimumTouchTarget)
        .clickable(onClickLabel = if (isFront) null else "Bring $label to front", role = Role.Button, onClick = onClick),
        shape = RoundedCornerShape(PesaDesignTokens.cardRadius), color = MaterialTheme.colorScheme.surface, contentColor = ink,
        border = BorderStroke(PesaDesignTokens.cardOutlineWidth, MaterialTheme.colorScheme.outlineVariant)) {
        val large = androidx.compose.ui.platform.LocalDensity.current.fontScale > 1.35f
        Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Surface(shape=MaterialTheme.shapes.small,color=pastel) { AccountProviderMark(line.name, Modifier.size(40.dp).padding(4.dp)) }
                Text(label, Modifier.weight(1f).padding(start = 10.dp), maxLines = if (large) 4 else 2, overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.ExtraBold)
                if (!large) Text(amount, maxLines = 1, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold)
            }
            if (large) Text(amount, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold)
            Spacer(Modifier.height(PesaDesignTokens.compactGap))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                val meta = if (!hidden) evidenceTime(line.observedAt) else null
                val status = if (hidden) "" else stringResource(evidence.label)
                Text(listOfNotNull(status.takeIf { it.isNotBlank() }, meta).joinToString(" · "),
                    Modifier.weight(1f), maxLines = if (large) 4 else 2, overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodySmall, color = ink.copy(alpha = .72f))
                if (!hidden && line.balanceMinor == null && onBalanceClick != null && isFront)
                    TextButton(onClick = onBalanceClick) { Text("Add balance", color = ink, fontWeight = FontWeight.ExtraBold) }
            }
        }
    }
}

/** v2 wallet card: each account sits on its own rounded surface instead of one divided list. */
@Composable
private fun AccountCard(content: @Composable ColumnScope.() -> Unit) {
    Surface(shape = RoundedCornerShape(PesaDesignTokens.cardRadius),
        color = MaterialTheme.colorScheme.surface) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 4.dp), content = content)
    }
}

@Composable
private fun AccountMainRow(line: AccountDisplayLine, hidden: Boolean, expandable: Boolean, expanded: Boolean,
    onBalanceClick: (() -> Unit)?, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 64.dp).clickable(onClick = onClick),
        verticalAlignment = Alignment.CenterVertically) {
        AccountProviderMark(line.name, Modifier.size(40.dp))
        Column(Modifier.weight(1f).padding(horizontal = 8.dp, vertical = 8.dp)) {
            Text(compactAccountLabel(line.name), style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
            if (!hidden) evidenceTime(line.observedAt)?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (!hidden && line.balanceMinor == null && onBalanceClick != null) {
            TextButton(onClick = onBalanceClick) { Text("Add balance") }
        } else {
            val amount = if (hidden) "••••" else line.balanceMinor?.let {
                if (line.quality == com.kedevjimmy.pesatrack.data.local.PaydayBalanceQuality.RECONSTRUCTED)
                    "Est. "+formatKesAmount(it) else formatKesAmount(it)
            } ?: "Unavailable"
            Text(amount, Modifier.weight(1f, fill = false), textAlign = androidx.compose.ui.text.style.TextAlign.End,
                style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
        }
        Icon(if (expandable) {
            if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore
        } else Icons.Rounded.ChevronRight,
            if (expandable) if (expanded) "Collapse M-Pesa accounts" else "Expand M-Pesa accounts" else null,
            Modifier.padding(start = 4.dp).size(22.dp),
            tint = if (MaterialTheme.colorScheme.background == PremiumVisualTokens.darkCanvas)
                MaterialTheme.colorScheme.onSurfaceVariant else mutedCoffee)
    }
}

@Composable
private fun AccountSavingsBranches(savings: List<AccountDisplayLine>, hidden: Boolean,
    onAccountClick: ((String) -> Unit)?) {
    val branchColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = PesaDesignTokens.faintDividerAlpha)
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Canvas(Modifier.width(32.dp).height((savings.size * 57).dp)) {
            val x = 15.dp.toPx()
            val start = 0f
            val lastY = size.height - 28.dp.toPx()
            drawLine(branchColor, Offset(x, start), Offset(x, lastY), 1.7.dp.toPx())
            savings.indices.forEach { i ->
                val y = (i * 57 + 28).dp.toPx()
                drawLine(branchColor, Offset(x, y), Offset(size.width, y), 1.7.dp.toPx())
            }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            savings.forEach { child ->
                Row(Modifier.fillMaxWidth().heightIn(min = 53.dp)
                    .clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surface)
                    .clickable { child.accountId?.let { onAccountClick?.invoke(it) } }
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Icon(if (child.name.contains("lock", true)) Icons.Rounded.Lock else Icons.Rounded.Savings,
                        null, Modifier.size(21.dp), tint = PremiumVisualTokens.forestMid)
                    Text(child.name, Modifier.weight(1f).padding(start = 10.dp),
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(if (hidden) "••••" else child.balanceMinor?.let { amount ->
                        if (child.quality == com.kedevjimmy.pesatrack.data.local.PaydayBalanceQuality.RECONSTRUCTED)
                            "Est. "+formatKesAmount(amount) else formatKesAmount(amount)
                    } ?: "Unavailable",
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
                }
            }
        }
    }
}

@Composable
internal fun ApprovedInvestmentEntry(positions: List<ObservedInvestmentPosition>, onOpen: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
        AccountHeading("Investments")
        Surface(onClick = onOpen, shape = RoundedCornerShape(19.dp), color = MaterialTheme.colorScheme.surface) {
            Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(43.dp).background(Color(0xFFE3E8E9), RoundedCornerShape(7.dp)),
                    contentAlignment = Alignment.Center) {
                    Text("NSE", color = Color(0xFF30444E), fontWeight = FontWeight.ExtraBold)
                }
                Box(Modifier.padding(horizontal = 12.dp).width(1.dp).height(30.dp)
                    .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = PesaDesignTokens.faintDividerAlpha)))
                Text(if (positions.isEmpty()) "Shares & investments" else "Investment portfolio",
                    modifier = Modifier.weight(1f), color = MaterialTheme.colorScheme.primary,
                    style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Icon(Icons.Rounded.ChevronRight, null, Modifier.size(22.dp), tint = MaterialTheme.colorScheme.primary)
            }
        }
    }
}

@Composable
internal fun ApprovedAccountActivity(rows: List<StoredTransaction>, accountNames: Map<String, String>,
    hidden: Boolean) {
    val locale = LocalConfiguration.current.locales[0]
    Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
        AccountHeading("Recent account activity")
        Surface(shape = RoundedCornerShape(19.dp), color = MaterialTheme.colorScheme.surface) {
            Column(Modifier.padding(horizontal = 14.dp, vertical = 5.dp)) {
                if (rows.isEmpty()) Text("No account transfers or salary receipts yet",
                    Modifier.padding(vertical = 14.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                rows.take(3).forEachIndexed { index, transaction ->
                    if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant
                        .copy(alpha = PesaDesignTokens.faintDividerAlpha))
                    val salary = transaction.direction == "INCOME"
                    val origin = transaction.accountId?.let(accountNames::get) ?: "Account"
                    val destination = transaction.linkedAccountId?.let(accountNames::get) ?: "Account"
                    val label = if (salary) stringResource(R.string.phase3_recorded_in, origin) else "$origin to $destination"
                    Row(Modifier.fillMaxWidth().heightIn(min = 67.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(43.dp).background(
                            if (salary) PremiumVisualTokens.moneyIn.copy(alpha = .13f)
                            else PremiumVisualTokens.transfer.copy(alpha = .13f), CircleShape),
                            contentAlignment = Alignment.Center) {
                            Icon(if (salary) Icons.Rounded.ArrowDownward else Icons.Rounded.SwapHoriz,
                                null, tint = if (salary) PremiumVisualTokens.moneyIn
                                    else PremiumVisualTokens.transfer)
                        }
                        Column(Modifier.weight(1f).padding(start = 12.dp)) {
                            Text(label, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold,
                                maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text((if (salary) "Money in" else "Transfer") + " · " +
                                SimpleDateFormat("d MMM yyyy", locale).format(Date(transaction.occurredAtEpochMs)),
                                color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                        }
                        Text(if (hidden) "••••" else formatKesAmount(transaction.amountMinor),
                            color = if (salary) PremiumVisualTokens.moneyIn
                                else PremiumVisualTokens.transfer,
                            fontWeight = FontWeight.SemiBold,
                            style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
    }
}

@Composable
internal fun ApprovedInvestmentsPage(padding: PaddingValues,
    positions: List<ObservedInvestmentPosition>, events: List<ObservedInvestmentEvent>,
    submittedOrders: Int, onBack: () -> Unit) {
    InvestmentPortfolioContent(padding, positions, events, submittedOrders, onBack)
}

internal fun investmentCompanyName(label: String): String = when {
    label.equals("SCOM", true) || label.contains("Safaricom", true) -> "Safaricom"
    label.equals("KPLC", true) || label.contains("Kenya Power", true) -> "Kenya Power"
    label.equals("ZIIDI", true) || label.contains("Ziidi", true) -> "Ziidi Money Market Fund"
    label.equals("KCB", true) || label.contains("KCB Group", true) -> "KCB Group"
    else -> label
}

internal fun investmentTicker(label: String): String = when {
    label.equals("SCOM", true) || label.contains("Safaricom", true) -> "SCOM"
    label.equals("KPLC", true) || label.contains("Kenya Power", true) -> "KPLC"
    label.equals("ZIIDI", true) || label.contains("Ziidi", true) -> "ZIIDI"
    label.equals("KCB", true) || label.contains("KCB Group", true) -> "KCB"
    else -> "INV"
}

@Composable
private fun AccountHeading(title: String, modifier: Modifier = Modifier) {
    Text(title, modifier = modifier, fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary,
        style = MaterialTheme.typography.headlineSmall)
}
