package com.kedevjimmy.pesatrack.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.Sms
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.kedevjimmy.pesatrack.R
import com.kedevjimmy.pesatrack.data.local.StoredTransaction
import com.kedevjimmy.pesatrack.domain.model.CheckedMoney
import com.kedevjimmy.pesatrack.domain.model.KesMoneyFormat
import com.kedevjimmy.pesatrack.domain.model.MoneyAccount
import com.kedevjimmy.pesatrack.domain.model.MoneyDirection
import com.kedevjimmy.pesatrack.domain.model.checkedMoneySumOf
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

/** Earlier records with the same person or shop. A phone number decides when both have one. */
internal fun sameMerchant(first: StoredTransaction, second: StoredTransaction): Boolean {
    val firstPhone = first.counterpartyPhone?.filter(Char::isDigit).orEmpty()
    val secondPhone = second.counterpartyPhone?.filter(Char::isDigit).orEmpty()
    if (firstPhone.isNotBlank() && secondPhone.isNotBlank()) return firstPhone == secondPhone
    val name = first.counterparty?.trim()?.lowercase().orEmpty()
    return name.isNotBlank() && name == second.counterparty?.trim()?.lowercase()
}

/** What can open from the bottom of the page. */
internal enum class PaymentPanel { DETAILS, BEFORE, ACCOUNT, FIX }

/** The amount, who it went to or came from, and when. */
@Composable
internal fun PaymentHead(amount: String, who: String, line: String) = Column(Modifier.padding(bottom = 8.dp)) {
    Text(amount, color = PesaDesignTokens.waveOnHeader, style = MaterialTheme.typography.displayLarge)
    Text(who, color = PesaDesignTokens.waveOnHeader, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
    Text(line, color = PesaDesignTokens.waveOnHeaderMuted, style = MaterialTheme.typography.bodyMedium)
}

@Composable
internal fun PaymentBox(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) =
    Surface(modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.surfaceVariant, shape = MaterialTheme.shapes.large) {
        Column(Modifier.padding(horizontal = PesaDesignTokens.cardContentPadding, vertical = 2.dp), content = content)
    }

internal data class PaymentFact(val label: String, val value: String, val onClick: (() -> Unit)? = null)

/** Facts in one box. The payment code comes last, with a way to copy it. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PaymentFacts(facts: List<PaymentFact>, code: String? = null, onCopy: () -> Unit = {}) {
    if (facts.isEmpty() && code == null) return
    PaymentBox {
        facts.forEachIndexed { index, fact -> PlanFactRow(fact.label, fact.value, last = index == facts.lastIndex && code == null, onClick = fact.onClick) }
        if (code != null) FlowRow(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, itemVerticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.det_code), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyLarge)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(code, color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                val copy = stringResource(R.string.det_copy)
                TextButton(onCopy, Modifier.semantics { contentDescription = copy }) { Text(stringResource(R.string.det_copy_short), fontWeight = FontWeight.Bold) }
            }
        }
    }
}

internal data class PaymentLink(val icon: ImageVector, val tint: Color, val title: String, val line: String, val onClick: () -> Unit)

/** Rows in one box, each opening more. */
@Composable
internal fun PaymentLinks(links: List<PaymentLink>, modifier: Modifier = Modifier, enabled: Boolean = true) = PaymentBox(modifier) {
    links.forEachIndexed { index, link ->
        Row(Modifier.fillMaxWidth().clickable(enabled = enabled, role = Role.Button, onClick = link.onClick)
            .heightIn(min = PesaDesignTokens.bottomBarHeight).padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PesaDesignTokens.sectionGap)) {
            CategoryMark(CategoryIconVisual(link.icon, link.tint))
            Column(Modifier.weight(1f)) {
                Text(link.title, color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                if (link.line.isNotEmpty()) Text(link.line, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall,
                    maxLines = 3, overflow = TextOverflow.Ellipsis)
            }
            Icon(Icons.Rounded.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (index != links.lastIndex) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
}

internal data class PaymentAction(val icon: ImageVector, val label: String, val onClick: () -> Unit)

/** Small buttons in one row, or two to a row when the text is large. */
@Composable
internal fun PaymentActions(actions: List<PaymentAction>) = Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    actions.chunked(if (planLargeText()) 2 else 4).forEach { line ->
        Row(Modifier.fillMaxWidth()) {
            line.forEach { action ->
                Column(Modifier.weight(1f).clip(MaterialTheme.shapes.small).clickable(role = Role.Button, onClick = action.onClick).padding(vertical = 2.dp),
                    Arrangement.spacedBy(6.dp), Alignment.CenterHorizontally) {
                    Box(Modifier.size(50.dp).background(MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.shapes.small), Alignment.Center) {
                        Icon(action.icon, null, Modifier.size(22.dp), tint = MaterialTheme.colorScheme.primary)
                    }
                    Text(action.label, color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

/** How often and how much in all, or only how often when the total cannot be worked out. */
@Composable
internal fun paidBeforeLine(rows: List<StoredTransaction>): String {
    val times = pluralStringResource(R.plurals.det_times, rows.size, rows.size)
    return CheckedMoney.orNull { rows.checkedMoneySumOf { it.amountMinor } }
        ?.let { stringResource(R.string.det_times_total, times, KesMoneyFormat.amount(it)) } ?: times
}

/** Words that belong to a picture keep the picture's size. */
@Composable
internal fun ArtText(text: String, size: Dp, color: Color, modifier: Modifier, align: TextAlign? = null) {
    val art = with(LocalDensity.current) { size.toSp() }
    Text(text, modifier, color = color, fontSize = art, lineHeight = art, fontWeight = FontWeight.ExtraBold, textAlign = align, maxLines = 1, softWrap = false)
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

/** One answer in a grid of groups. */
@Composable
internal fun GroupTile(label: String, icon: ImageVector, tint: Color, chosen: Boolean, enabled: Boolean, modifier: Modifier = Modifier, minHeight: Dp = 80.dp, working: Boolean = false, onChoose: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Surface(modifier.selectable(chosen, enabled = enabled, role = Role.RadioButton, onClick = onChoose), shape = MaterialTheme.shapes.medium,
        color = scheme.surfaceVariant, border = if (chosen) BorderStroke(2.dp, scheme.primary) else null) {
        Column(Modifier.fillMaxWidth().heightIn(min = minHeight).padding(horizontal = 6.dp, vertical = if (minHeight < 80.dp) 8.dp else 12.dp), Arrangement.spacedBy(if (minHeight < 80.dp) 5.dp else 8.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
            if (working) CircularProgressIndicator(Modifier.size(24.dp), color = scheme.primary, strokeWidth = 3.dp) else Icon(icon, null, Modifier.size(24.dp), tint = tint)
            Text(label, color = scheme.onSurface, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** "What was it for?" with the likeliest groups first. The page's main button saves the choice. */
@Composable
internal fun GroupQuestion(groups: List<Pair<String, String>>, suggested: String?, chosenId: String?, enabled: Boolean, onChoose: (String) -> Unit, onMore: (() -> Unit)?, tileHeight: Dp = 80.dp, hint: String? = null, ownMove: String? = null, working: Boolean = false) =
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        PlanPageHeading(stringResource(R.string.det_what_for))
        if (hint != null) QuietText(hint)
        if (suggested != null) Text(stringResource(R.string.det_chose_before, suggested), color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodyMedium)
        Box(Modifier.selectableGroup()) {
            ReviewTileGrid(groups.size + if (onMore == null) 0 else 1, if (planLargeText()) 2 else 3) { index, tile ->
                val group = groups.getOrNull(index)
                if (group == null) onMore?.let { GroupTile(stringResource(R.string.det_more), Icons.Rounded.Add, MaterialTheme.colorScheme.primary, false, enabled, tile, tileHeight, onChoose = it) }
                else GroupTile(ownMove?.takeIf { group.first == "TRANSFER" } ?: group.second, categoryIconVisual(group.second).icon, categoryTint(group.second), group.first == chosenId, enabled, tile, tileHeight, working && group.first == chosenId) { onChoose(group.first) }
            }
        }
    }

@Composable
internal fun categoryTint(label: String): Color = categoryIconVisual(label).let { if (isWaveDark()) it.container else it.tint }

/** Asks which of the person's own accounts was used. Nothing is chosen for them. */
@Composable
internal fun AccountQuestion(accounts: List<MoneyAccount>, hasBalance: Boolean, busy: Boolean, onSave: (String) -> Unit, onUnsure: () -> Unit) {
    var chosen by remember { mutableStateOf<String?>(null) }
    val scheme = MaterialTheme.colorScheme
    Column(Modifier.selectableGroup()) {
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

internal fun sourceIcon(sourceKind: String): ImageVector = when (transactionSourceLabel(sourceKind)) {
    "Statement" -> Icons.Rounded.Description
    "Manual entry" -> Icons.Rounded.Keyboard
    else -> Icons.Rounded.Sms
}

/** The purchase a refund belongs to, and what that does to the totals. */
@Composable
internal fun RefundLinkCard(original: StoredTransaction?, group: String) = SoftCard {
    Icon(Icons.Rounded.SwapHoriz, null, tint = MaterialTheme.colorScheme.primary)
    Column(Modifier.weight(1f)) {
        val trusted = original != null && original.reviewState != ReviewState.NEEDS_REVIEW.name && original.reviewState != ReviewState.EXCLUDED.name
        Text(stringResource(R.string.det_refund), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        Text(if (trusted) stringResource(R.string.det_refund_line, group) else stringResource(R.string.det_refund_check),
            color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
        original?.let { Text(stringResource(R.string.det_refund_first, it.counterparty ?: stringResource(R.string.det_the_shop), KesMoneyFormat.amount(it.amountMinor)),
            color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium) }
    }
}
