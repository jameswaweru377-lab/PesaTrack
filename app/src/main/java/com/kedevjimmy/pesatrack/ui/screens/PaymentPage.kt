package com.kedevjimmy.pesatrack.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.kedevjimmy.pesatrack.R
import com.kedevjimmy.pesatrack.data.local.StoredTransaction
import com.kedevjimmy.pesatrack.domain.model.AccountType
import com.kedevjimmy.pesatrack.domain.model.KesMoneyFormat
import com.kedevjimmy.pesatrack.domain.model.MoneyAccount
import com.kedevjimmy.pesatrack.domain.model.MoneyDirection
import com.kedevjimmy.pesatrack.domain.model.MpesaTransactionType
import com.kedevjimmy.pesatrack.domain.model.ReviewState
import com.kedevjimmy.pesatrack.domain.model.TransactionCategory
import com.kedevjimmy.pesatrack.ingestion.TransactionMessageEvidenceResult
import com.kedevjimmy.pesatrack.ui.theme.PesaDesignTokens
import com.kedevjimmy.pesatrack.ui.theme.isWaveDark

/** What the page is about. [OTHER] is a record that is neither paid, received nor moved. */
internal enum class PaymentKind { OUT, IN, MOVED, OTHER }

internal fun paymentKind(row: StoredTransaction, confirmedTransfer: Boolean): PaymentKind = when {
    confirmedTransfer || row.direction == MoneyDirection.TRANSFER.name -> PaymentKind.MOVED
    row.direction == MoneyDirection.INCOME.name || transactionDetailIsIncoming(row.type, row.relationType) -> PaymentKind.IN
    row.direction == MoneyDirection.EXPENSE.name -> PaymentKind.OUT
    else -> PaymentKind.OTHER
}

/** True when the person still has to say what a payment was for. A payment already explained another way is not asked about. */
internal fun needsGroup(row: StoredTransaction, kind: PaymentKind, explained: Boolean): Boolean =
    kind == PaymentKind.OUT && !explained && row.relationType == null && row.reversalOfCode == null &&
        (row.reviewState == ReviewState.NEEDS_REVIEW.name ||
            row.reviewState != ReviewState.EXCLUDED.name && row.category == TransactionCategory.UNCATEGORIZED.name)

internal enum class PaymentPlace { KIOSK, BANK, JAR, SHOP, PERSON, UNKNOWN }

internal fun accountPlace(account: MoneyAccount?): PaymentPlace = when {
    account == null -> PaymentPlace.UNKNOWN
    isMpesaWallet(account.name, account.type) -> PaymentPlace.KIOSK
    account.type == AccountType.SAVINGS -> PaymentPlace.JAR
    else -> PaymentPlace.BANK
}

/** A person for money sent to or by someone; a shop for everything else, so no person is made up. */
internal fun otherPlace(type: String): PaymentPlace =
    if (type == MpesaTransactionType.SENT_MONEY.name || type == MpesaTransactionType.RECEIVED.name) PaymentPlace.PERSON else PaymentPlace.SHOP

/** One end of the road: a building or person, its name and one short line under it. */
internal data class PaymentStop(val place: PaymentPlace, val name: String, val line: String)

internal enum class ShillingMood { GOING, HAPPY, UNSURE }

/** The shilling walking from [from] to [to]. Decoration: the page says the same in words. */
@Composable
internal fun PaymentScene(from: PaymentStop, to: PaymentStop, mood: ShillingMood, borrowed: Boolean, asking: Boolean) =
    Column(Modifier.clearAndSetSemantics {}) {
        WaveScene(R.drawable.payment_street, groundFrom = 118, wide = true) {
            BoxWithConstraints(Modifier.fillMaxSize()) {
                val scale = maxHeight / 126.dp
                PaymentBuilding(from.place, scale, false, Modifier.offset(x = 34.dp * scale, y = 6.dp * scale))
                PaymentBuilding(to.place, scale, asking, Modifier.align(Alignment.TopEnd).offset(x = (-34).dp * scale, y = 6.dp * scale))
                val coin = Modifier.size(56.dp * scale, 52.dp * scale)
                Image(painterResource(when (mood) {
                    ShillingMood.GOING -> R.drawable.payment_shilling
                    ShillingMood.HAPPY -> R.drawable.payment_shilling_happy
                    ShillingMood.UNSURE -> R.drawable.payment_shilling_unsure
                }), null, Modifier.align(Alignment.TopCenter).offset(x = (if (borrowed) -24 else 0).dp * scale, y = 63.dp * scale).then(coin))
                if (borrowed) Image(painterResource(R.drawable.payment_shilling_borrowed), null,
                    Modifier.align(Alignment.TopCenter).offset(x = 24.dp * scale, y = 63.dp * scale).then(coin))
                if (mood == ShillingMood.UNSURE) ArtText("?", 26.dp * scale, PesaDesignTokens.waveSun,
                    Modifier.align(Alignment.TopCenter).offset(x = 34.dp * scale, y = 34.dp * scale))
            }
        }
        Row(Modifier.fillMaxWidth().background(PesaDesignTokens.streetGround).padding(bottom = 12.dp)) {
            // Each name sits under its own building.
            PaymentStopName(from, Modifier.weight(.39f))
            Spacer(Modifier.weight(.22f))
            PaymentStopName(to, Modifier.weight(.39f))
        }
    }

@Composable
private fun PaymentBuilding(place: PaymentPlace, scale: Float, asking: Boolean, modifier: Modifier) =
    Box(modifier.size(84.dp * scale, 106.dp * scale)) {
        Image(painterResource(when (place) {
            PaymentPlace.KIOSK -> R.drawable.accounts_kiosk
            PaymentPlace.BANK -> R.drawable.accounts_tower
            PaymentPlace.JAR -> R.drawable.accounts_jar
            PaymentPlace.SHOP -> R.drawable.payment_shop
            PaymentPlace.PERSON -> R.drawable.payment_person
            PaymentPlace.UNKNOWN -> R.drawable.payment_unknown
        }), null, Modifier.fillMaxSize())
        if (place == PaymentPlace.KIOSK) ArtText("M-PESA", 10.dp * scale, Color.White, Modifier.align(Alignment.TopCenter).padding(top = 25.dp * scale))
        if (place == PaymentPlace.SHOP) ArtText(if (asking) "?" else "DUKA", 10.dp * scale, Color.White, Modifier.align(Alignment.TopCenter).padding(top = 39.dp * scale))
    }

/** Words that belong to a picture keep the picture's size. */
@Composable
internal fun ArtText(text: String, size: Dp, color: Color, modifier: Modifier, align: TextAlign? = null) {
    val art = with(LocalDensity.current) { size.toSp() }
    Text(text, modifier, color = color, fontSize = art, lineHeight = art, fontWeight = FontWeight.ExtraBold, textAlign = align, maxLines = 1, softWrap = false)
}

@Composable
private fun PaymentStopName(stop: PaymentStop, modifier: Modifier) = Column(modifier.padding(horizontal = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
    val style = MaterialTheme.typography.labelMedium
    Text(stop.name, color = PesaDesignTokens.waveOnHeader, style = style, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
        maxLines = 2, overflow = TextOverflow.Ellipsis)
    if (stop.line.isNotEmpty()) Text(stop.line, color = PesaDesignTokens.waveBar, style = style, textAlign = TextAlign.Center)
}

/** The group this payment counts in, how that group is doing, and a way to change it. */
@Composable
internal fun PaymentGroupRow(label: String, line: String, enabled: Boolean, modifier: Modifier = Modifier, onChange: () -> Unit) {
    val change = @Composable { TextButton(onChange, enabled = enabled) { Text(stringResource(R.string.det_change), fontWeight = FontWeight.Bold) } }
    val below = planLargeText()
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PesaDesignTokens.sectionGap)) {
        CategoryMark(categoryIconVisual(label))
        Column(Modifier.weight(1f)) {
            Text(label, color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            if (line.isNotEmpty()) Text(line, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
            if (below) change()
        }
        if (!below) change()
    }
}

/** What went on a payment's group this month, and by the same day last month when there is one. */
internal data class GroupSpending(val currentMinor: Long, val previousMinor: Long?)

@Composable
internal fun groupSpendingLine(spending: GroupSpending?): String = spending?.let {
    val now = KesMoneyFormat.number(it.currentMinor)
    val before = it.previousMinor
    stringResource(when {
        before == null || before == 0L -> R.string.det_month
        it.currentMinor < before -> R.string.det_month_less
        it.currentMinor > before -> R.string.det_month_more
        else -> R.string.det_month_same
    }, now)
}.orEmpty()

/** One answer in a grid of groups. */
@Composable
internal fun GroupTile(label: String, icon: ImageVector, tint: Color, chosen: Boolean, enabled: Boolean, modifier: Modifier = Modifier, onChoose: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Surface(modifier.selectable(chosen, enabled = enabled, role = Role.RadioButton, onClick = onChoose), shape = MaterialTheme.shapes.medium,
        color = scheme.surfaceVariant, border = if (chosen) BorderStroke(2.dp, scheme.primary) else null) {
        Column(Modifier.fillMaxWidth().heightIn(min = 80.dp).padding(horizontal = 6.dp, vertical = 12.dp), Arrangement.spacedBy(8.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
            Icon(icon, null, Modifier.size(24.dp), tint = tint)
            Text(label, color = scheme.onSurface, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** "What was it for?" with the likeliest groups first. The page's main button saves the choice. */
@Composable
internal fun GroupQuestion(groups: List<Pair<String, String>>, suggested: String?, chosenId: String?, enabled: Boolean, onChoose: (String) -> Unit, onMore: (() -> Unit)?) =
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        PlanPageHeading(stringResource(R.string.det_what_for))
        if (suggested != null) Text(stringResource(R.string.det_chose_before, suggested), color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodyMedium)
        Box(Modifier.selectableGroup()) {
            ReviewTileGrid(groups.size + if (onMore == null) 0 else 1, if (planLargeText()) 2 else 3) { index, tile ->
                val group = groups.getOrNull(index)
                if (group == null) onMore?.let { GroupTile(stringResource(R.string.det_more), Icons.Rounded.Add, MaterialTheme.colorScheme.primary, false, enabled, tile, it) }
                else GroupTile(group.second, categoryIconVisual(group.second).icon, categoryTint(group.second), group.first == chosenId, enabled, tile) { onChoose(group.first) }
            }
        }
    }

@Composable
internal fun categoryTint(label: String): Color = categoryIconVisual(label).let { if (isWaveDark()) it.container else it.tint }

/** Asks which of the person's own accounts was used. Nothing is chosen for them. */
@Composable
internal fun AccountQuestion(accounts: List<MoneyAccount>, into: Boolean, hasBalance: Boolean, busy: Boolean, onSave: (String) -> Unit, onUnsure: () -> Unit) {
    var chosen by remember { mutableStateOf<String?>(null) }
    val scheme = MaterialTheme.colorScheme
    Column(Modifier.selectableGroup()) {
        PlanPageHeading(stringResource(if (into) R.string.det_which_in else R.string.det_which_out))
        @Composable fun choice(id: String, name: String, line: String?, mark: @Composable () -> Unit) =
            Row(Modifier.fillMaxWidth().selectable(chosen == id, enabled = !busy, role = Role.RadioButton) { chosen = id }
                .heightIn(min = PesaDesignTokens.bottomBarHeight).padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(PesaDesignTokens.sectionGap)) {
                mark()
                CardWords(name, line)
                RadioButton(chosen == id, onClick = null)
            }
        accounts.forEach { account -> choice(account.id, shortAccountName(account.name), null) { AccountProviderMark(account.name) } }
        choice("", stringResource(R.string.det_unsure), stringResource(R.string.det_unsure_line)) {
            Box(Modifier.size(46.dp).background(scheme.surfaceVariant, MaterialTheme.shapes.medium), contentAlignment = Alignment.Center) {
                Text("?", Modifier.clearAndSetSemantics {}, color = scheme.primary, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold)
            }
        }
        Text(stringResource(if (hasBalance) R.string.det_account_balance_note else R.string.det_account_note), Modifier.padding(vertical = 8.dp),
            color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
        SoftButton(stringResource(R.string.det_save_account), Modifier.fillMaxWidth(), enabled = chosen != null && !busy) {
            chosen?.let { if (it.isEmpty()) onUnsure() else onSave(it) }
        }
    }
}

/** The quiet button that sits straight on the page. */
@Composable
internal fun SoftButton(label: String, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) =
    Button(onClick, modifier.heightIn(min = 52.dp), enabled, MaterialTheme.shapes.medium,
        ButtonDefaults.buttonColors(MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.colorScheme.primary)) {
        Text(label, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
    }

/** One or two quiet buttons, side by side while the words fit. */
@Composable
internal fun SoftButtons(vararg buttons: Pair<String, () -> Unit>) =
    if (planLargeText()) Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { buttons.forEach { SoftButton(it.first, Modifier.fillMaxWidth(), onClick = it.second) } }
    else Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { buttons.forEach { SoftButton(it.first, Modifier.weight(1f), onClick = it.second) } }

/** The person's own money and the Fuliza part. Null portions mean the two amounts in the message do not add up. */
@Composable
internal fun FulizaPockets(portions: Pair<Long, Long>?) {
    val scheme = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    if (portions == null) { ProfileHint(stringResource(R.string.det_fuliza_check)); return }
    val (own, borrowed) = portions
    Column {
        PlanPageHeading(stringResource(R.string.det_two_pockets))
        Row(Modifier.fillMaxWidth().height(18.dp).clearAndSetSemantics {}, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            if (own > 0L) Box(Modifier.weight(own.toFloat()).fillMaxSize().background(planGood(), MaterialTheme.shapes.extraSmall))
            Box(Modifier.weight(borrowed.toFloat()).fillMaxSize().background(PesaDesignTokens.waveSun, MaterialTheme.shapes.extraSmall))
        }
        Row(Modifier.fillMaxWidth().padding(top = 8.dp)) {
            listOf(R.string.det_own_part to own, R.string.det_fuliza_part to borrowed).forEachIndexed { index, (label, amount) ->
                Column(Modifier.weight(1f), horizontalAlignment = if (index == 0) Alignment.Start else Alignment.End) {
                    Text(stringResource(label), color = scheme.onSurfaceVariant, style = type.bodySmall)
                    Text(KesMoneyFormat.amount(amount), color = scheme.onSurface, style = type.titleSmall, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

/** The words PesaTrack read, exactly as they came. */
@Composable
internal fun MessageBubble(read: TransactionMessageEvidenceResult?, caption: String, onRetry: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    Surface(Modifier.fillMaxWidth(), color = scheme.surfaceVariant, shape = MaterialTheme.shapes.large) {
        Column(Modifier.padding(PesaDesignTokens.cardContentPadding), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val body = read?.message?.body
            when {
                read == null -> Text(stringResource(R.string.det_message_loading), color = scheme.onSurfaceVariant, style = type.bodyMedium)
                body != null -> {
                    SelectionContainer { Text(body, color = scheme.onSurface, style = type.bodyMedium) }
                    Text(caption, color = scheme.onSurfaceVariant, style = type.bodySmall, fontWeight = FontWeight.SemiBold)
                }
                else -> {
                    Text(read.unavailableReason ?: stringResource(R.string.det_message_none), color = scheme.onSurfaceVariant, style = type.bodyMedium)
                    TextButton(onRetry) { Text(stringResource(R.string.det_retry)) }
                }
            }
        }
    }
}
