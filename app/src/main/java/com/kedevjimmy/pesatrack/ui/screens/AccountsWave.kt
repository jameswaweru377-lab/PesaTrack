package com.kedevjimmy.pesatrack.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bedtime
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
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

/** Every account as a building. Decoration: the same accounts and amounts are listed below it. */
@Composable
internal fun AccountStreet(stops: List<StreetStop>, hidden: Boolean, onOpen: (String) -> Unit) {
    val large = planLargeText()
    val scrolls = large || stops.size > 4
    val noBalance = stringResource(R.string.acc_no_balance)
    val notAll = stringResource(R.string.acc_not_sure)
    Box(Modifier.fillMaxWidth().clearAndSetSemantics {}.drawBehind {
        val ground = STREET_HEIGHT.dp.toPx()
        drawRect(PesaDesignTokens.streetGround, Offset(0f, ground), Size(size.width, size.height - ground))
        drawRect(PesaDesignTokens.streetKerb, Offset(0f, ground), Size(size.width, 6.dp.toPx()))
    }) {
        Row((if (scrolls) Modifier.horizontalScroll(rememberScrollState()) else Modifier.fillMaxWidth())
            .padding(horizontal = PesaDesignTokens.compactGap)) {
            stops.forEach { stop ->
                Column((if (scrolls) Modifier.width(if (large) 128.dp else 92.dp) else Modifier.weight(1f))
                    .clickable(enabled = stop.accountId != null) { stop.accountId?.let(onOpen) },
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.fillMaxWidth().height(STREET_HEIGHT.dp)) {
                        Image(painterResource(when {
                            stop.kind == StreetKind.KIOSK -> R.drawable.accounts_kiosk
                            stop.kind == StreetKind.JAR -> R.drawable.accounts_jar
                            stop.asleep -> R.drawable.accounts_house_asleep
                            stop.kind == StreetKind.TOWER -> R.drawable.accounts_tower
                            else -> R.drawable.accounts_house
                        }), null, Modifier.fillMaxSize(), Alignment.BottomCenter, ContentScale.Fit)
                        // Drawn at one size, like the art it sits on.
                        val art = with(LocalDensity.current) { 10.dp.toSp() }
                        if (stop.kind == StreetKind.KIOSK) Text("M-PESA", Modifier.align(Alignment.TopCenter).padding(top = 24.dp),
                            color = Color.White, fontSize = art, lineHeight = art, fontWeight = FontWeight.ExtraBold)
                        if (stop.asleep) Text("z Z", Modifier.align(Alignment.TopEnd).padding(top = 20.dp, end = 6.dp),
                            color = PesaDesignTokens.waveBar, fontSize = art * 1.5f, lineHeight = art * 1.5f, fontWeight = FontWeight.ExtraBold)
                    }
                    Text(stop.name, Modifier.padding(top = 12.dp, start = 2.dp, end = 2.dp), color = PesaDesignTokens.waveOnHeader,
                        style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(stop.balanceMinor?.let { shownMoney(it, hidden) } ?: if (stop.kind == StreetKind.JAR && stop.accountId == null) notAll else noBalance, Modifier.padding(bottom = 10.dp),
                        color = PesaDesignTokens.waveBar, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

private const val STREET_HEIGHT = 106

/** One card tucked into the M-Pesa wallet. */
internal data class WalletCard(val name: String, val value: String, val onOpen: () -> Unit)

@Composable
internal fun MpesaWallet(line: AccountDisplayLine, cards: List<WalletCard>, hidden: Boolean, onOpen: () -> Unit, onAddBalance: () -> Unit) {
    val type = MaterialTheme.typography
    val radius = PesaDesignTokens.innerRadius
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(-radius)) {
        cards.forEachIndexed { index, card ->
            Surface(card.onOpen, Modifier.fillMaxWidth().padding(horizontal = 14.dp), color = PesaDesignTokens.walletCards[index % 4],
                contentColor = Color.White, shape = RoundedCornerShape(topStart = radius, topEnd = radius)) {
                Row(Modifier.padding(horizontal = 14.dp).padding(bottom = radius).heightIn(min = PesaDesignTokens.minimumTouchTarget),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PesaDesignTokens.sectionGap)) {
                    Text(card.name, Modifier.weight(1f), style = type.titleSmall, fontWeight = FontWeight.Bold)
                    Text(card.value, style = type.titleSmall, fontWeight = FontWeight.Bold)
                }
            }
        }
        Surface(onOpen, Modifier.fillMaxWidth(), color = PesaDesignTokens.walletFront, contentColor = Color.White,
            shape = MaterialTheme.shapes.large) {
            Column(Modifier.drawBehind {
                val inset = 8.dp.toPx()
                drawRoundRect(PesaDesignTokens.walletStitch.copy(alpha = .45f), Offset(inset, inset),
                    Size(size.width - 2 * inset, size.height - 2 * inset), CornerRadius(12.dp.toPx()),
                    Stroke(1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 5.dp.toPx()))))
                val clasp = Offset(size.width - 52.dp.toPx(), size.height / 2 - 17.dp.toPx())
                drawRoundRect(PesaDesignTokens.walletClasp, clasp, Size(80.dp.toPx(), 34.dp.toPx()), CornerRadius(17.dp.toPx()))
                drawCircle(PesaDesignTokens.waveSun, 6.dp.toPx(), clasp + Offset(18.dp.toPx(), 17.dp.toPx()))
            }.padding(start = 18.dp, top = 18.dp, bottom = 18.dp, end = 64.dp)) {
                Text(shortAccountName(line.name), color = PesaDesignTokens.walletMuted, style = type.titleSmall)
                Text(when {
                    line.balanceMinor == null -> stringResource(R.string.acc_unknown)
                    hidden -> PLAN_MASK
                    else -> KesMoneyFormat.amount(line.balanceMinor)
                }, style = type.headlineMedium, fontWeight = FontWeight.Bold)
                Text(balanceSource(line.balanceMinor, line.quality, line.observedAt), color = PesaDesignTokens.walletMuted, style = type.bodySmall)
                if (line.balanceMinor == null) TextButton(onAddBalance, contentPadding = PaddingValues(0.dp)) {
                    Text(stringResource(R.string.acc_add_balance), color = Color.White, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

/** A row with a mark, a name with a line under it, and a figure. */
@Composable
internal fun AccountRow(name: String, detail: String, value: String, mark: String = name, last: Boolean = false,
    valueColor: Color = MaterialTheme.colorScheme.onSurface, action: Pair<String, () -> Unit>? = null, onOpen: (() -> Unit)?) {
    val scheme = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    // Beside a name in the largest text there is no room, so the figure goes under it.
    val below = planLargeText()
    val figure = @Composable {
        if (action != null) TextButton(action.second) { Text(action.first, fontWeight = FontWeight.Bold) }
        else if (value.isNotEmpty()) Text(value, color = valueColor, style = type.titleSmall, fontWeight = FontWeight.Bold, textAlign = TextAlign.End)
    }
    Column {
        Row((if (onOpen != null) Modifier.clickable(role = Role.Button, onClick = onOpen) else Modifier).fillMaxWidth()
            .heightIn(min = PesaDesignTokens.bottomBarHeight).padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PesaDesignTokens.sectionGap)) {
            AccountProviderMark(mark)
            Column(Modifier.weight(1f)) {
                Text(name, color = scheme.onSurface, style = type.titleSmall, fontWeight = FontWeight.Bold)
                Text(detail, color = scheme.onSurfaceVariant, style = type.bodySmall)
                if (below) figure()
            }
            if (!below) figure()
        }
        if (!last) HorizontalDivider(color = scheme.outlineVariant)
    }
}

/** What the person owes against what they are owed. Each side opens its own list. */
@Composable
internal fun DebtScale(owe: DebtTotals?, owed: OwedTotals?, hidden: Boolean, onOwe: () -> Unit, onOwed: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val oweMinor = owe?.knownMinor ?: 0L
    val owedMinor = owed?.knownMinor ?: 0L
    // The scale only leans when both sides are fully known.
    val sure = owe != null && owed != null && owe.unsure == 0 && owed.unsure == 0
    val tilt = if (sure) debtTilt(oweMinor, owedMinor) else 0f
    val oweColor = scheme.error
    val owedColor = planGood()
    val pole = scheme.onSurfaceVariant
    @Composable fun figure(known: Long?, unsure: Int, read: Boolean, any: Boolean): String = when {
        !read -> stringResource(R.string.acc_unknown)
        !any -> stringResource(R.string.acc_none_found)
        known == null -> stringResource(R.string.acc_not_sure)
        hidden -> PLAN_MASK
        unsure > 0 -> stringResource(R.string.acc_or_more, KesMoneyFormat.amount(known))
        else -> KesMoneyFormat.amount(known)
    }
    val oweText = figure(owe?.knownMinor, owe?.unsure ?: 0, owe != null, owe != null && owe.lenders + owe.unsure > 0)
    val owedText = figure(owed?.knownMinor, owed?.unsure ?: 0, owed != null, owed != null && owed.people + owed.unsure > 0)
    Surface(Modifier.fillMaxWidth(), color = scheme.surfaceVariant, shape = MaterialTheme.shapes.large) {
        Column {
            Canvas(Modifier.fillMaxWidth().padding(top = 16.dp).aspectRatio(342f / 118f)) {
                val unit = size.width / 342f
                fun at(x: Float, y: Float) = Offset(x * unit, y * unit)
                fun pan(x: Float, y: Float, color: Color, coins: Int) {
                    listOf(-32f, 32f).forEach { drawLine(pole, at(x, y), at(x + it, y + 36), 1.5f * unit) }
                    repeat(coins) { index ->
                        val centre = at(x + if (coins < 3 || index % 2 == 0) (if (coins < 3) 0f else 13f) else -13f,
                            y + 32 - (if (coins < 3) index else index / 2) * 7f)
                        val topLeft = centre - Offset(11 * unit, 5 * unit)
                        drawOval(PesaDesignTokens.waveSun, topLeft, Size(22 * unit, 10 * unit))
                        drawOval(PesaDesignTokens.waveCoinEdge, topLeft, Size(22 * unit, 10 * unit), style = Stroke(unit))
                    }
                    drawArc(color, 0f, 180f, true, at(x - 40, y + 12), Size(80 * unit, 48 * unit))
                }
                drawLine(pole, at(171f, 27f), at(171f, 104f), 4 * unit, StrokeCap.Round)
                drawLine(pole, at(146f, 106f), at(196f, 106f), 4 * unit, StrokeCap.Round)
                val left = 27 + 13 * tilt
                val right = 27 - 13 * tilt
                drawLine(pole, at(70f, left), at(272f, right), 4 * unit, StrokeCap.Round)
                pan(70f, left, oweColor, if (sure) debtCoins(oweMinor, owedMinor) else 0)
                pan(272f, right, owedColor, if (sure) debtCoins(owedMinor, oweMinor) else 0)
                drawCircle(PesaDesignTokens.waveSun, 7 * unit, at(171f, 27f))
            }
            FlowRow(Modifier.fillMaxWidth().padding(horizontal = 10.dp).padding(bottom = 8.dp), maxItemsInEachRow = if (planLargeText()) 1 else 2) {
                listOf(Triple(R.string.acc_owe, oweText, onOwe) to R.string.acc_scale_open_owe,
                    Triple(R.string.acc_owed, owedText, onOwed) to R.string.acc_scale_open_owed).forEach { (side, label) ->
                    Column(Modifier.weight(1f).clickable(onClickLabel = stringResource(label), role = Role.Button, onClick = side.third)
                        .heightIn(min = PesaDesignTokens.minimumTouchTarget).padding(horizontal = 12.dp, vertical = 8.dp)) {
                        Text(stringResource(side.first), color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                        Text(side.second, color = scheme.onSurface, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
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
