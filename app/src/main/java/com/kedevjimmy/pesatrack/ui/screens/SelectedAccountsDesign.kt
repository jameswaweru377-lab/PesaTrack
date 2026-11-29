package com.kedevjimmy.pesatrack.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PageSize
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.zIndex
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.ArrowDownward
import com.kedevjimmy.pesatrack.R
import com.kedevjimmy.pesatrack.data.local.ObservedInvestmentPosition
import com.kedevjimmy.pesatrack.data.local.StoredTransaction
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kedevjimmy.pesatrack.data.local.DebtAccountSnapshot
import com.kedevjimmy.pesatrack.domain.model.CheckedMoney
import com.kedevjimmy.pesatrack.domain.model.checkedMoneySumOf
import kotlinx.coroutines.launch
import com.kedevjimmy.pesatrack.ui.theme.PremiumVisualTokens

/** The selected Accounts concept uses black controls, with mint only as a quiet background. */
internal val AccountBlack = PremiumVisualTokens.ink
internal val AccountMint = Color(0xFFE7EFD9)
internal val AccountCream get() = PremiumVisualTokens.cream
private val AccountLine get() = PremiumVisualTokens.sandBorder

@Composable
internal fun SelectedAccountsCompass(
    accounts: List<AccountDisplayLine>, hidden: Boolean, onToggleHidden: () -> Unit
) {
    val available = accounts.filter { it.balanceMinor != null }
    val total = CheckedMoney.orNull { available.checkedMoneySumOf { requireNotNull(it.balanceMinor) } }
    val complete = available.size == accounts.size && total != null
    val cards = listOf<AccountDisplayLine?>(null) + accounts
    val pager = rememberPagerState(pageCount = { cards.size })
    val scope = rememberCoroutineScope()
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Column(Modifier.padding(horizontal = 4.dp)) {
            Text(if (complete) "TOTAL ACROSS ACCOUNTS" else "KNOWN RECORDED BALANCES",
                style = MaterialTheme.typography.labelMedium,
                letterSpacing = androidx.compose.ui.unit.TextUnit.Unspecified,
                color = PremiumVisualTokens.forestDeep)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(if (hidden) "••••••" else total?.let(::formatKesAmount) ?: "Unavailable",
                    modifier = Modifier.weight(1f, fill = false),
                    style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold,
                    color = PremiumVisualTokens.ink, maxLines = 1)
                IconButton(onClick = onToggleHidden) {
                    Icon(if (hidden) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                        contentDescription = if (hidden) "Show balances" else "Hide balances",
                        tint = PremiumVisualTokens.forestDeep)
                }
            }
            Text("Balances from ${accounts.count { it.balanceMinor != null }} recorded accounts",
                style = MaterialTheme.typography.bodySmall, color = PremiumVisualTokens.muted)
        }
        BoxWithConstraints(Modifier.fillMaxWidth().height(224.dp)) {
            val width = maxWidth - 58.dp
            HorizontalPager(state = pager, pageSize = PageSize.Fixed(width),
                contentPadding = PaddingValues(end = 58.dp), pageSpacing = 0.dp,
                modifier = Modifier.fillMaxSize()) { page ->
                val line = cards[page]
                val offset = (pager.currentPage - page) + pager.currentPageOffsetFraction
                val distance = kotlin.math.abs(offset).coerceAtMost(1f)
                Box(Modifier.fillMaxSize()
                    .zIndex(1f - distance)
                    .graphicsLayer {
                        rotationY = -offset * 21f
                        scaleX = 1f - distance * .10f
                        scaleY = 1f - distance * .15f
                        translationX = offset * 18.dp.toPx()
                        cameraDistance = 16f * density
                    }) {
                    HeritageAccountCard(
                        title = line?.name ?: "All Accounts",
                        amount = if (hidden) "••••••" else (line?.balanceMinor ?: if (page == 0) total else null)
                            ?.let(::formatKesAmount) ?: "Balance unavailable",
                        subtitle = if (page == 0) "YOUR ACCOUNTS" else
                            when (line?.quality) {
                                com.kedevjimmy.pesatrack.data.local.PaydayBalanceQuality.OBSERVED -> "OBSERVED BALANCE"
                                com.kedevjimmy.pesatrack.data.local.PaydayBalanceQuality.USER_ENTERED -> "ENTERED BY YOU"
                                com.kedevjimmy.pesatrack.data.local.PaydayBalanceQuality.RECONSTRUCTED -> "RECONSTRUCTED BALANCE"
                                else -> "BALANCE NOT CONFIRMED"
                            },
                        names = if (page == 0) accounts.take(3).map { it.name } else listOfNotNull(line?.name),
                        index = page
                    )
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = { scope.launch { pager.animateScrollToPage((pager.currentPage - 1).coerceAtLeast(0)) } },
                enabled = pager.currentPage > 0) { Text("‹", style = MaterialTheme.typography.headlineSmall) }
            cards.indices.forEach { index ->
                Box(Modifier.padding(horizontal = 4.dp).size(if (index == pager.currentPage) 9.dp else 7.dp)
                    .background(if (index == pager.currentPage) PremiumVisualTokens.coffee else PremiumVisualTokens.sandBorder,
                        RoundedCornerShape(50)))
            }
            TextButton(onClick = { scope.launch { pager.animateScrollToPage((pager.currentPage + 1).coerceAtMost(cards.lastIndex)) } },
                enabled = pager.currentPage < cards.lastIndex) { Text("›", style = MaterialTheme.typography.headlineSmall) }
        }
        Text("Swipe to explore", modifier = Modifier.fillMaxWidth(),
            style = MaterialTheme.typography.bodySmall, color = PremiumVisualTokens.muted,
            textAlign = TextAlign.Center)
        if (!complete) Text("${accounts.size - available.size} balance(s) unavailable; missing values are excluded.",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text("Recorded or reconstructed on this phone · Not live bank balances",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
    }
}

/** The foreground amount is real ledger data; the artwork is strictly decorative. */
@Composable
private fun HeritageAccountCard(title: String, amount: String, subtitle: String,
    names: List<String>, index: Int) {
    val art = when (index % 3) {
        0 -> R.drawable.accounts_card_elephant
        1 -> R.drawable.accounts_card_cinnamon
        else -> R.drawable.accounts_card_emerald
    }
    val dark = index % 3 != 0
    val ink = if (dark) Color.White else PremiumVisualTokens.ink
    Box(Modifier.fillMaxWidth().padding(start = 2.dp, end = 4.dp, top = 4.dp, bottom = 12.dp)
        .shadow(17.dp, RoundedCornerShape(27.dp), clip = false)
        .clip(RoundedCornerShape(27.dp)).background(PremiumVisualTokens.sand)) {
        Image(painterResource(art), contentDescription = null,
            contentScale = ContentScale.FillBounds, modifier = Modifier.fillMaxSize())
        Column(Modifier.fillMaxSize().padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(subtitle, color = ink.copy(alpha = .78f),
                    style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
                Text(title, color = ink, style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(amount, color = ink, style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.ExtraBold, maxLines = 1,
                    overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.weight(1f))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    names.forEach { name ->
                        Box(Modifier.size(36.dp).background(Color(0xDFFFFFF2), RoundedCornerShape(10.dp)),
                            contentAlignment = Alignment.Center) {
                            AccountProviderMark(name, Modifier.size(30.dp))
                        }
                    }
                }
        }
    }
}

@Composable
internal fun HeritageAccountList(lines: List<AccountDisplayLine>, savings: List<AccountDisplayLine>,
    hidden: Boolean, onAccountClick: ((String) -> Unit)?, onAdd: (() -> Unit)?) {
    var expanded by remember { mutableStateOf(true) }
    val hasMobile = lines.any { it.name.contains("M-Pesa", true) }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Your accounts", Modifier.weight(1f), style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold, color = PremiumVisualTokens.ink)
            if (onAdd != null) OutlinedButton(onClick = onAdd,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                border = BorderStroke(1.dp, PremiumVisualTokens.forestMid)) {
                Text("Add account", color = PremiumVisualTokens.coffee)
                Spacer(Modifier.width(4.dp))
                Icon(Icons.Rounded.Add, null, Modifier.size(17.dp), tint = PremiumVisualTokens.coffee)
            }
        }
        Surface(shape = RoundedCornerShape(23.dp), color = Color.White,
            border = BorderStroke(1.dp, PremiumVisualTokens.sandBorder)) {
            Column(Modifier.padding(horizontal = 14.dp, vertical = 4.dp)) {
                lines.forEachIndexed { index, line ->
                    if (index > 0) HorizontalDivider(color = PremiumVisualTokens.sandBorder)
                    Row(Modifier.fillMaxWidth().heightIn(min = 76.dp)
                        .clickable {
                            if (line.name.contains("M-Pesa", true) && savings.isNotEmpty()) expanded = !expanded
                            else line.accountId?.let { onAccountClick?.invoke(it) }
                        }, verticalAlignment = Alignment.CenterVertically) {
                        AccountProviderMark(line.name, Modifier.size(49.dp))
                        Text(line.name, Modifier.weight(1f).padding(start = 12.dp),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold, maxLines = 1,
                            overflow = TextOverflow.Ellipsis)
                        Text(if (hidden) "••••" else line.balanceMinor?.let(::formatKesAmount) ?: "Unknown",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold, maxLines = 1)
                        Icon(if (line.name.contains("M-Pesa", true) && savings.isNotEmpty())
                                Icons.Rounded.ExpandMore else Icons.Rounded.ChevronRight,
                            null, Modifier.padding(start = 5.dp).size(22.dp),
                            tint = PremiumVisualTokens.coffee)
                    }
                    if (line.name.contains("M-Pesa", true) && savings.isNotEmpty() && expanded) {
                        savings.forEach { child ->
                            Row(Modifier.fillMaxWidth().padding(start = 38.dp, bottom = 3.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(PremiumVisualTokens.sand)
                                .clickable { child.accountId?.let { onAccountClick?.invoke(it) } }
                                .padding(horizontal = 12.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.Savings, null, Modifier.size(18.dp),
                                    tint = PremiumVisualTokens.forestMid)
                                Text(child.name, Modifier.weight(1f).padding(start = 8.dp),
                                    style = MaterialTheme.typography.bodyMedium,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(if (hidden) "••••" else child.balanceMinor?.let(::formatKesAmount) ?: "Unknown",
                                    style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                }
                if (!hasMobile) savings.forEach { child ->
                    HorizontalDivider(color = PremiumVisualTokens.sandBorder)
                    Row(Modifier.fillMaxWidth().clickable { child.accountId?.let { onAccountClick?.invoke(it) } }
                        .padding(vertical = 13.dp), verticalAlignment = Alignment.CenterVertically) {
                        AccountProviderMark(child.name)
                        Text(child.name, Modifier.weight(1f).padding(start = 12.dp))
                        Text(if (hidden) "••••" else child.balanceMinor?.let(::formatKesAmount) ?: "Unknown")
                    }
                }
            }
        }
    }
}

@Composable
internal fun HeritageInvestments(positions: List<ObservedInvestmentPosition>, onOpen: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
        Text("Investments", style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold, color = PremiumVisualTokens.ink)
        Surface(onClick = onOpen, shape = RoundedCornerShape(19.dp), color = Color.White,
            border = BorderStroke(1.dp, PremiumVisualTokens.sandBorder)) {
            Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.TrendingUp, null, Modifier.size(31.dp), tint = PremiumVisualTokens.forestMid)
                Column(Modifier.weight(1f).padding(start = 14.dp)) {
                    Text(if (positions.isEmpty()) "Shares & investments" else
                        "${positions.size} observed investment position(s)",
                        fontWeight = FontWeight.SemiBold)
                    Text("Recorded units · No assumed market value",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Text("View", color = PremiumVisualTokens.forestMid, style = MaterialTheme.typography.labelMedium)
                Icon(Icons.Rounded.ChevronRight, null, tint = PremiumVisualTokens.forestMid)
            }
        }
    }
}

@Composable
internal fun HeritageRecentAccountActivity(rows: List<StoredTransaction>, hidden: Boolean) {
    val locale = LocalConfiguration.current.locales[0]
    Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
        Text("Recent account activity", style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold, color = PremiumVisualTokens.ink)
        Surface(shape = RoundedCornerShape(20.dp), color = Color.White,
            border = BorderStroke(1.dp, PremiumVisualTokens.sandBorder)) {
            Column(Modifier.padding(horizontal = 15.dp, vertical = 9.dp)) {
                if (rows.isEmpty()) Text("No confirmed own-account transfers or salary receipts yet.",
                    modifier = Modifier.padding(vertical = 14.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall)
                rows.take(3).forEachIndexed { index, item ->
                    if (index > 0) HorizontalDivider(color = PremiumVisualTokens.sandBorder)
                    val salary = item.direction == "INCOME"
                    Row(Modifier.fillMaxWidth().padding(vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Icon(if (salary) Icons.Rounded.ArrowDownward else Icons.Rounded.SwapHoriz,
                            contentDescription = null, modifier = Modifier.size(31.dp),
                            tint = if (salary) Color(0xFF395B20) else PremiumVisualTokens.forestMid)
                        Column(Modifier.weight(1f).padding(start = 14.dp)) {
                            Text(if (salary) "Salary received" else "Own-account transfer",
                                fontWeight = FontWeight.SemiBold)
                            Text((item.counterparty?.takeIf { it.isNotBlank() } ?: item.category) +
                                " · " + java.text.SimpleDateFormat("d MMM yyyy", locale)
                                    .format(java.util.Date(item.occurredAtEpochMs)),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Text(if (hidden) "••••" else formatKesAmount(item.amountMinor),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

@Composable
internal fun SelectedAccountTiles(
    lines: List<AccountDisplayLine>, hidden: Boolean, onAccountClick: ((String) -> Unit)?
) {
    lines.chunked(2).forEach { pair ->
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
            pair.forEach { line ->
                Surface(modifier = Modifier.weight(1f).heightIn(min = 140.dp),
                    onClick = { line.accountId?.let { onAccountClick?.invoke(it) } },
                    enabled = line.accountId != null && onAccountClick != null,
                    shape = RoundedCornerShape(20.dp),
                    border = BorderStroke(1.dp, AccountLine), color = Color.White) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        AccountProviderMark(line.name)
                        Text(line.name, style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(if (hidden) "••••••" else line.balanceMinor?.let(::formatKesAmount)
                            ?: "Balance unavailable", fontWeight = FontWeight.SemiBold,
                            style = MaterialTheme.typography.bodyMedium, maxLines = 1)
                        Text(when (line.quality) {
                            com.kedevjimmy.pesatrack.data.local.PaydayBalanceQuality.OBSERVED -> "Observed"
                            com.kedevjimmy.pesatrack.data.local.PaydayBalanceQuality.RECONSTRUCTED -> "Estimated"
                            com.kedevjimmy.pesatrack.data.local.PaydayBalanceQuality.USER_ENTERED -> "Entered by you"
                            else -> "Needs balance evidence"
                        }, style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            if (pair.size == 1) Spacer(Modifier.weight(1f))
        }
    }
}

@Composable
internal fun SelectedDebtsHero(
    debts: List<DebtAccountSnapshot>, known: Long?, unknownCount: Int, isCurrent: Boolean
) {
    val dark = MaterialTheme.colorScheme.background == PremiumVisualTokens.darkCanvas
    Surface(shape = RoundedCornerShape(24.dp),
        color = if (dark) MaterialTheme.colorScheme.surface else AccountBlack) {
        Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("R E P A Y M E N T   H O R I Z O N", style = MaterialTheme.typography.labelSmall,
                color = if (dark) MaterialTheme.colorScheme.primary else Color(0xFFBBD9C2))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(58.dp).background(
                    if (dark) MaterialTheme.colorScheme.surfaceVariant else Color(0xFF343C38),
                    RoundedCornerShape(16.dp)),
                    contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.Layers, null, tint = Color.White)
                }
                Spacer(Modifier.width(14.dp))
                Column {
                    Text(if (isCurrent) "TOTAL RECORDED DEBT" else "LAST VERIFIED DEBT",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (dark) MaterialTheme.colorScheme.onSurfaceVariant else Color(0xFFD7E4D9))
                    Text(known?.let(::formatKesAmount) ?: "Unavailable",
                        style = MaterialTheme.typography.headlineLarge,
                        fontWeight = FontWeight.Bold,
                        color = if (dark) MaterialTheme.colorScheme.onSurface else Color.White)
                }
            }
            Text("${debts.size} borrowing source(s) · $unknownCount unconfirmed balance(s)",
                color = if (dark) MaterialTheme.colorScheme.onSurface else Color.White,
                style = MaterialTheme.typography.bodyMedium)
        }
    }
    if (unknownCount > 0) Surface(shape = RoundedCornerShape(14.dp),
        color = if (dark) MaterialTheme.colorScheme.surfaceVariant else AccountMint) {
        Row(Modifier.fillMaxWidth().padding(13.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Info, null,
                tint = if (dark) MaterialTheme.colorScheme.primary else AccountBlack)
            Text("Unknown balances excluded from total", Modifier.padding(start = 10.dp),
                style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
internal fun SelectedDebtLenders(
    debts: List<DebtAccountSnapshot>, onOpen: (DebtAccountSnapshot) -> Unit
) {
    val dark = MaterialTheme.colorScheme.background == PremiumVisualTokens.darkCanvas
    Text("Your lenders", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
    debts.chunked(2).forEach { pair ->
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            pair.forEach { debt ->
                Surface(modifier = Modifier.weight(1f), shape = RoundedCornerShape(20.dp),
                    color = if (dark) MaterialTheme.colorScheme.surface else AccountMint) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        AccountProviderMark(debt.name)
                        Text(debt.name, style = MaterialTheme.typography.titleMedium,
                            maxLines = 1, fontWeight = FontWeight.Bold,
                            color = if (dark) MaterialTheme.colorScheme.onSurface else AccountBlack)
                        Text(if (hasUnknownDebtBalance(debt)) "Confirm balance"
                            else formatKesAmount(debt.outstandingMinor), fontWeight = FontWeight.SemiBold,
                            color = if (dark) MaterialTheme.colorScheme.primary else AccountBlack)
                        OutlinedButton(onClick = { onOpen(debt) }, modifier = Modifier.fillMaxWidth(),
                            border = BorderStroke(1.dp,
                                if (dark) MaterialTheme.colorScheme.outline else AccountBlack)) {
                            Text("View", color = if (dark) MaterialTheme.colorScheme.onSurface else AccountBlack)
                        }
                    }
                }
            }
            if (pair.size == 1) Spacer(Modifier.weight(1f))
        }
    }
}

@Composable
internal fun SelectedAccountDebtsLink(onClick: () -> Unit) {
    val dark = MaterialTheme.colorScheme.background == PremiumVisualTokens.darkCanvas
    Surface(onClick = onClick, shape = RoundedCornerShape(18.dp),
        color = if (dark) MaterialTheme.colorScheme.surface else Color.White) {
        Row(Modifier.fillMaxWidth().padding(vertical = 15.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(52.dp).background(
                if (dark) MaterialTheme.colorScheme.surfaceVariant else AccountMint,
                RoundedCornerShape(16.dp)),
                contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.Layers, null,
                    tint = if (dark) MaterialTheme.colorScheme.primary else AccountBlack)
            }
            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                Text("Borrowing & debts", fontWeight = FontWeight.Bold)
                Text("View balances and repayments", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Icon(Icons.Rounded.ChevronRight, null,
                tint = if (dark) MaterialTheme.colorScheme.onSurfaceVariant else AccountBlack)
        }
    }
}
