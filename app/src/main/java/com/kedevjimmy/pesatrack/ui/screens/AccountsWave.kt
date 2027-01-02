package com.kedevjimmy.pesatrack.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.CallMade
import androidx.compose.material.icons.automirrored.rounded.CallReceived
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kedevjimmy.pesatrack.R
import com.kedevjimmy.pesatrack.data.local.PaydayBalanceQuality
import com.kedevjimmy.pesatrack.domain.model.AccountType
import com.kedevjimmy.pesatrack.domain.model.KesMoneyFormat
import com.kedevjimmy.pesatrack.ui.theme.PesaDesignTokens

/** "today, 9:12 am", "yesterday, 6:40 pm" or "14 August". */
@Composable
internal fun accountWhen(atMs: Long): String {
    val daysAgo = planDay(System.currentTimeMillis()) - planDay(atMs)
    val time = planDate(atMs, "h:mm a").lowercase()
    return when (daysAgo) {
        0L -> stringResource(R.string.acc_today_at, time)
        1L -> stringResource(R.string.acc_yesterday_at, time)
        else -> planDate(atMs, "d MMMM")
    }
}

/** Where a balance came from. An estimate and an old balance always say so. */
@Composable
internal fun balanceSource(balanceMinor: Long?, quality: PaydayBalanceQuality?, atMs: Long?): String =
    when (walletEvidence(balanceMinor, quality, atMs, System.currentTimeMillis())) {
        WalletEvidence.UNKNOWN -> stringResource(R.string.acc_no_messages)
        WalletEvidence.ESTIMATED -> stringResource(R.string.acc_worked_out)
        WalletEvidence.OLDER -> if (atMs == null || atMs <= 0L) stringResource(R.string.phase3_balance_older)
            else stringResource(R.string.acc_last_known, planDate(atMs, "d MMMM yyyy"))
        WalletEvidence.RECORDED -> stringResource(if (quality == PaydayBalanceQuality.USER_ENTERED) R.string.acc_you_entered
            else R.string.acc_updated, accountWhen(atMs ?: 0L))
    }

@Composable
internal fun accountKind(type: AccountType): String = stringResource(when (type) {
    AccountType.BANK -> R.string.acc_bank
    AccountType.MOBILE_WALLET -> R.string.acc_wallet
    AccountType.SAVINGS -> R.string.acc_savings
    AccountType.CASH -> R.string.acc_cash
    else -> R.string.acc_other_kind
})

internal fun shownMoney(minor: Long, hidden: Boolean): String = if (hidden) PLAN_MASK else KesMoneyFormat.number(minor)

/** One service shown inside the M-Pesa card. */
internal data class WalletCard(val name: String, val value: String, val onOpen: () -> Unit)

/** M-Pesa with its balance, and what it holds elsewhere inside the same card. */
@Composable
internal fun MpesaWallet(line: AccountDisplayLine, checked: CheckLine?, cards: List<WalletCard>, hidden: Boolean, onOpen: () -> Unit, onAddBalance: () -> Unit,
    onServices: () -> Unit, onHold: () -> Unit = {}) {
    val type = MaterialTheme.typography
    Surface(Modifier.fillMaxWidth(), color = Color.Transparent, contentColor = Color.White, shape = MaterialTheme.shapes.large) {
        Column(Modifier.combinedClickable(role = Role.Button, onLongClickLabel = stringResource(R.string.acc_hold), onLongClick = onHold, onClick = onOpen)
            .background(Brush.linearGradient(listOf(PesaDesignTokens.walletClasp, PesaDesignTokens.walletFront)))
            .padding(PesaDesignTokens.cardContentPadding)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PesaDesignTokens.sectionGap)) {
                AccountProviderMark(line.name)
                Column(Modifier.weight(1f)) {
                    Text(shortAccountName(line.name), style = type.titleSmall, fontWeight = FontWeight.Bold)
                    if (checked == null) Text(balanceSource(line.balanceMinor, line.quality, line.observedAt), color = PesaDesignTokens.walletMuted, style = type.bodySmall)
                    else CheckText(checked.copy(color = PesaDesignTokens.walletMuted))
                }
                Icon(Icons.Rounded.ChevronRight, null, tint = PesaDesignTokens.walletMuted)
            }
            Text(when {
                line.balanceMinor == null -> stringResource(R.string.acc_unknown)
                hidden -> PLAN_MASK
                else -> KesMoneyFormat.amount(line.balanceMinor)
            }, Modifier.padding(top = 12.dp), style = type.headlineMedium, fontWeight = FontWeight.Bold)
            if (line.balanceMinor == null) TextButton(onAddBalance, contentPadding = PaddingValues(0.dp)) {
                Text(stringResource(R.string.acc_add_balance), color = Color.White, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.height(14.dp))
            val rows = cards.chunked(if (planLargeText()) 1 else 2)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                rows.forEachIndexed { index, row ->
                    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), Arrangement.spacedBy(8.dp)) {
                        row.forEach { card ->
                            Surface(card.onOpen, Modifier.weight(1f).fillMaxHeight().heightIn(min = 56.dp), shape = MaterialTheme.shapes.medium,
                                color = Color.White.copy(alpha = .12f), contentColor = Color.White) {
                                Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), Arrangement.Center) {
                                    Text(card.name, color = PesaDesignTokens.walletMuted, style = type.bodySmall)
                                    Text(card.value, style = type.titleSmall, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                        if (index == rows.lastIndex) AddServiceTile(Modifier.width(48.dp).fillMaxHeight(), named = false, onServices)
                    }
                }
                if (rows.isEmpty()) AddServiceTile(Modifier.fillMaxWidth(), named = true, onServices)
            }
        }
    }
}

@Composable
private fun AddServiceTile(modifier: Modifier, named: Boolean, onClick: () -> Unit) {
    val label = stringResource(R.string.svc_add)
    Surface(onClick, modifier.heightIn(min = 48.dp).drawBehind {
        drawRoundRect(PesaDesignTokens.walletStitch, cornerRadius = CornerRadius(16.dp.toPx()),
            style = Stroke(1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 5.dp.toPx()))))
    }, shape = MaterialTheme.shapes.medium, color = Color.Transparent, contentColor = Color.White) {
        Row(Modifier.padding(horizontal = 8.dp), Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), Alignment.CenterVertically) {
            Icon(Icons.Rounded.Add, if (named) null else label, Modifier.size(22.dp))
            if (named) Text(label, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        }
    }
}

/** What can be used and what is saved, as one bar with its two figures. */
@Composable
internal fun BalanceSplitBar(split: BalanceSplit) = Column(Modifier.fillMaxWidth()
    .padding(horizontal = PesaDesignTokens.screenHorizontalPadding).padding(bottom = 12.dp)) {
    val share = (split.useMinor.toDouble() / (split.useMinor.toDouble() + split.savedMinor)).toFloat().coerceIn(.02f, .98f)
    Row(Modifier.fillMaxWidth().height(10.dp), Arrangement.spacedBy(3.dp)) {
        Box(Modifier.weight(share).fillMaxHeight().background(PesaDesignTokens.waveHeaderBarNow, CircleShape))
        Box(Modifier.weight(1f - share).fillMaxHeight().background(PesaDesignTokens.towerLight, CircleShape))
    }
    FlowRow(Modifier.padding(top = 8.dp), Arrangement.spacedBy(18.dp), Arrangement.spacedBy(4.dp)) {
        listOf(Triple(R.string.acc_split_use, split.useMinor, PesaDesignTokens.waveHeaderBarNow),
            Triple(R.string.acc_split_saved, split.savedMinor, PesaDesignTokens.towerLight)).forEach { (label, minor, color) ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                Box(Modifier.size(9.dp).background(color, CircleShape))
                Text(stringResource(label, KesMoneyFormat.number(minor)), color = PesaDesignTokens.waveOnHeader,
                    style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

/** A row with a mark, a name with a line under it, and a figure. */
@Composable
internal fun AccountRow(name: String, detail: String, value: String, mark: String = name, last: Boolean = false,
    valueColor: Color = MaterialTheme.colorScheme.onSurface, action: Pair<String, () -> Unit>? = null, actionSays: String? = null, checked: CheckLine? = null,
    onHold: (() -> Unit)? = null, onOpen: (() -> Unit)?) {
    val scheme = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    // Beside a name in the largest text there is no room, so the figure goes under it.
    val below = planLargeText()
    val figure = @Composable {
        if (action != null) Button(action.second, Modifier.heightIn(min = PesaDesignTokens.minimumTouchTarget).padding(vertical = 5.dp),
            shape = CircleShape, contentPadding = PaddingValues(horizontal = 16.dp),
            colors = ButtonDefaults.buttonColors(scheme.background, scheme.primary)) {
            Text(action.first, Modifier.semantics { if (actionSays != null) contentDescription = actionSays }, fontWeight = FontWeight.Bold)
        }
        else if (value.isNotEmpty()) Text(value, color = valueColor, style = type.titleSmall, fontWeight = FontWeight.Bold, textAlign = TextAlign.End)
    }
    Column {
        Row((if (onOpen != null) Modifier.combinedClickable(role = Role.Button, onLongClickLabel = onHold?.let { stringResource(R.string.acc_hold) },
            onLongClick = onHold, onClick = onOpen) else Modifier).fillMaxWidth()
            .heightIn(min = PesaDesignTokens.bottomBarHeight).padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PesaDesignTokens.sectionGap)) {
            AccountProviderMark(mark)
            Column(Modifier.weight(1f)) {
                Text(name, color = scheme.onSurface, style = type.titleSmall, fontWeight = FontWeight.Bold)
                if (checked == null) Text(detail, color = scheme.onSurfaceVariant, style = type.bodySmall) else CheckText(checked)
                if (below) figure()
            }
            if (!below) figure()
        }
        if (!last) HorizontalDivider(color = scheme.outlineVariant)
    }
}

@Composable
private fun CheckText(line: CheckLine) = Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
    if (line.icon != null) Icon(line.icon, null, Modifier.size(14.dp), tint = line.color)
    Text(line.text, color = line.color, style = MaterialTheme.typography.bodySmall)
}

/** The accounts put away, with their logos tucked behind one another. Opens the page that brings them back. */
@Composable
internal fun ArchivedAccountsCard(names: List<String>, onOpen: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Surface(onOpen, Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large, color = scheme.surfaceVariant) {
        Row(Modifier.heightIn(min = PesaDesignTokens.bottomBarHeight).padding(14.dp), Arrangement.spacedBy(PesaDesignTokens.sectionGap), Alignment.CenterVertically) {
            Row(horizontalArrangement = Arrangement.spacedBy((-10).dp)) {
                names.take(3).forEach { name ->
                    Box(Modifier.background(scheme.surfaceVariant, CircleShape).padding(2.dp)) { AccountProviderMark(name, Modifier.size(34.dp), small = true) }
                }
            }
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.acc_put_away), color = scheme.onSurface, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Text(cardAccountNames(names).joinToString(", "), color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall,
                    maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            Icon(Icons.Rounded.ChevronRight, null, tint = scheme.onSurfaceVariant)
        }
    }
}

/** What the person owes, and what they are owed. Each opens its own list. */
@Composable
internal fun DebtTiles(owe: DebtTotals?, owed: OwedTotals?, hidden: Boolean, onOwe: () -> Unit, onOwed: () -> Unit) {
    @Composable fun figure(known: Long?, unsure: Int, read: Boolean, any: Boolean): String = when {
        !read -> stringResource(R.string.acc_unknown)
        !any -> stringResource(R.string.acc_none_found)
        known == null -> stringResource(R.string.acc_not_sure)
        hidden -> PLAN_MASK
        unsure > 0 -> stringResource(R.string.acc_or_more, KesMoneyFormat.number(known))
        else -> KesMoneyFormat.number(known)
    }
    val oweText = figure(owe?.knownMinor, owe?.unsure ?: 0, owe != null, owe != null && owe.lenders + owe.unsure > 0)
    val owedText = figure(owed?.knownMinor, owed?.unsure ?: 0, owed != null, owed != null && owed.people + owed.unsure > 0)
    if (planLargeText()) Column(verticalArrangement = Arrangement.spacedBy(PesaDesignTokens.sectionGap)) {
        DebtTile(R.string.acc_owe, oweText, false, R.string.acc_scale_open_owe, Modifier.fillMaxWidth(), onOwe)
        DebtTile(R.string.acc_owed, owedText, true, R.string.acc_scale_open_owed, Modifier.fillMaxWidth(), onOwed)
    } else Row(Modifier.height(IntrinsicSize.Min), Arrangement.spacedBy(PesaDesignTokens.sectionGap)) {
        DebtTile(R.string.acc_owe, oweText, false, R.string.acc_scale_open_owe, Modifier.weight(1f).fillMaxHeight(), onOwe)
        DebtTile(R.string.acc_owed, owedText, true, R.string.acc_scale_open_owed, Modifier.weight(1f).fillMaxHeight(), onOwed)
    }
}

@Composable
private fun DebtTile(label: Int, value: String, coming: Boolean, opens: Int, modifier: Modifier, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Column(modifier.clip(MaterialTheme.shapes.large).background(scheme.surfaceVariant)
        .clickable(onClickLabel = stringResource(opens), role = Role.Button, onClick = onClick).padding(PesaDesignTokens.cardContentPadding)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(label), Modifier.weight(1f), color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
            Icon(if (coming) Icons.AutoMirrored.Rounded.CallReceived else Icons.AutoMirrored.Rounded.CallMade, null, Modifier.size(18.dp),
                tint = if (coming) planGood() else scheme.error)
        }
        Text(value, Modifier.padding(top = 4.dp), color = scheme.onSurface, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
    }
}

/** Two of the person's accounts, one tucked behind the other, and what moved between them. */
@Composable
internal fun AccountMoveRow(move: AccountMove, names: Map<String, String>, detail: String, hidden: Boolean, last: Boolean, onOpen: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    val unknown = stringResource(R.string.acc_other_kind)
    val to = names[move.toId] ?: unknown
    val from = if (move.salary) move.payer?.takeIf { it.isNotBlank() } ?: stringResource(R.string.acc_filter_salary) else names[move.fromId] ?: unknown
    Column {
        Row(Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onOpen).heightIn(min = PesaDesignTokens.bottomBarHeight)
            .padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(PesaDesignTokens.sectionGap)) {
            if (move.salary) Box(Modifier.width(58.dp)) { CategoryMark(categoryIconVisual("Salary")) } else Box(Modifier.size(width = 58.dp, height = 42.dp)) {
                AccountProviderMark(from, Modifier.size(32.dp))
                Box(Modifier.align(Alignment.BottomEnd).background(scheme.background, MaterialTheme.shapes.small).padding(2.dp)) {
                    AccountProviderMark(to, Modifier.size(32.dp))
                }
            }
            Column(Modifier.weight(1f)) {
                Text(if (move.salary) stringResource(R.string.acc_salary_into, to) else stringResource(R.string.acc_from_to, from, to),
                    color = scheme.onSurface, style = type.titleSmall, fontWeight = FontWeight.Bold)
                Text(detail, color = scheme.onSurfaceVariant, style = type.bodySmall)
            }
            Text(shownMoney(move.amountMinor, hidden), color = if (move.salary) planGood() else scheme.onSurface,
                style = type.titleSmall, fontWeight = FontWeight.Bold)
        }
        if (!last) HorizontalDivider(color = scheme.outlineVariant)
    }
}

/** An account gone quiet. The person decides; nothing is put away for them. */
@Composable
internal fun SleepingAccountCard(sleeper: SleepingAccount, balanceMinor: Long?, hidden: Boolean, onStillUse: () -> Unit, onPutAway: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val name = shortAccountName(sleeper.account.name)
    Surface(Modifier.fillMaxWidth(), color = scheme.surfaceVariant, shape = MaterialTheme.shapes.large) {
        Column(Modifier.padding(PesaDesignTokens.cardContentPadding), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(PesaDesignTokens.sectionGap)) {
                Box(Modifier.size(PesaDesignTokens.iconBubble).background(scheme.primaryContainer, CircleShape), contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.Bedtime, null, Modifier.size(20.dp), tint = scheme.onPrimaryContainer)
                }
                Column(Modifier.weight(1f)) {
                    Text(if (balanceMinor == null || balanceMinor <= 0L || hidden) stringResource(R.string.acc_asleep_no_amount, name)
                        else stringResource(R.string.acc_asleep, KesMoneyFormat.amount(balanceMinor), name),
                        color = scheme.onSurface, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(stringResource(R.string.acc_asleep_line, planDate(sleeper.sinceMs, "d MMMM yyyy")),
                        color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                }
            }
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
                maxItemsInEachRow = if (planLargeText()) 1 else 2) {
                QuietButton(stringResource(R.string.acc_still_use), Modifier.weight(1f), onClick = onStillUse)
                QuietButton(stringResource(R.string.acc_put_it_away), Modifier.weight(1f), onClick = onPutAway)
            }
        }
    }
}

/** A second-choice button on a soft card. */
@Composable
internal fun QuietButton(label: String, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) =
    Button(onClick, modifier.heightIn(min = PesaDesignTokens.minimumTouchTarget), enabled, MaterialTheme.shapes.medium,
        ButtonDefaults.buttonColors(MaterialTheme.colorScheme.background, MaterialTheme.colorScheme.primary)) {
        Text(label, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
    }
