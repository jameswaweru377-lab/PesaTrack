package com.kedevjimmy.pesatrack.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.CallMade
import androidx.compose.material.icons.automirrored.rounded.CallReceived
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.CardGiftcard
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kedevjimmy.pesatrack.R
import com.kedevjimmy.pesatrack.data.local.*
import com.kedevjimmy.pesatrack.domain.everyday.EverydayMoneyPolicy
import com.kedevjimmy.pesatrack.domain.model.CheckedMoney
import com.kedevjimmy.pesatrack.domain.model.KesMoneyFormat
import com.kedevjimmy.pesatrack.domain.receivables.BatchTotals
import com.kedevjimmy.pesatrack.domain.receivables.LoanPerson
import com.kedevjimmy.pesatrack.ingestion.TransactionMessageEvidenceResult
import com.kedevjimmy.pesatrack.ui.theme.CategoryIconPalette
import com.kedevjimmy.pesatrack.ui.theme.PesaDesignTokens

/** Somebody to pick, with what is known about them in [line] and what they owe, if anything. */
internal data class LoanFace(val key: String, val name: String, val line: String, val owedMinor: Long?, val onOpen: () -> Unit)

@Composable
internal fun loanDay(atMs: Long): String =
    planDate(atMs, if (planDate(atMs, "yyyy") == planDate(System.currentTimeMillis(), "yyyy")) "d MMMM" else "d MMMM yyyy")

/** The search that sits on the navy top of a page. */
@Composable
internal fun HeaderSearch(query: String, onQuery: (String) -> Unit, hint: String, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val focus = LocalFocusManager.current
    OutlinedTextField(query, onQuery, modifier.fillMaxWidth(), singleLine = true, shape = MaterialTheme.shapes.medium,
        placeholder = { Text(hint) }, leadingIcon = { Icon(Icons.Rounded.Search, null) },
        trailingIcon = if (query.isEmpty()) null else { { IconButton({ onQuery("") }) { Icon(Icons.Rounded.Close, stringResource(R.string.find_clear)) } } },
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = KeyboardActions { focus.clearFocus() },
        colors = OutlinedTextFieldDefaults.colors(focusedContainerColor = scheme.background, unfocusedContainerColor = scheme.background,
            unfocusedBorderColor = Color.Transparent))
}

/** Who borrowed? A search, and before one the people it is most likely to be. */
@Composable
internal fun FindLoansPeople(
    query: String, onQuery: (String) -> Unit, loading: Boolean, error: String?, owing: List<LoanFace>, often: List<LoanFace>, found: List<LoanFace>,
    onBack: () -> Unit, statements: LazyListScope.() -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    val searching = query.trim().length >= 2
    WavePage(stringResource(R.string.find_title), PlanPageHead("", "", ""), PaddingValues(), onBack, null, {}, "find-loans-people", above = {
        Column(Modifier.padding(top = 4.dp, bottom = 8.dp), Arrangement.spacedBy(14.dp)) {
            Text(stringResource(R.string.find_who), Modifier.semantics { heading() }, PesaDesignTokens.waveOnHeader,
                style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.ExtraBold)
            HeaderSearch(query, onQuery, stringResource(R.string.find_hint), Modifier.testTag("history-query"))
        }
    }) {
        if (error != null) item(key = "error") { Text(error, color = scheme.error) }
        if (loading) item(key = "loading") { Text(stringResource(R.string.find_loading), color = scheme.onSurfaceVariant) }
        else if (searching) {
            if (found.isNotEmpty()) item(key = "found") { LoanFaces(found) }
            else item(key = "none") { Text(stringResource(R.string.find_none, query.trim()), color = scheme.onSurfaceVariant) }
            statements()
        } else {
            if (owing.isNotEmpty()) { item(key = "owing-title") { PlanPageHeading(stringResource(R.string.find_owing)) }; item(key = "owing") { LoanFaces(owing) } }
            if (often.isNotEmpty()) { item(key = "often-title") { PlanPageHeading(stringResource(R.string.find_often)) }; item(key = "often") { LoanFaces(often) } }
            if (owing.isEmpty() && often.isEmpty()) item(key = "nothing") { Text(stringResource(R.string.find_nothing), color = scheme.onSurfaceVariant) }
        }
    }
}

@Composable
private fun LoanFaces(faces: List<LoanFace>) {
    val scheme = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    Surface(Modifier.fillMaxWidth(), MaterialTheme.shapes.large, scheme.surfaceVariant) {
        Column {
            faces.forEachIndexed { index, face ->
                Row(Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = face.onOpen).heightIn(min = 66.dp).padding(horizontal = 16.dp, vertical = 8.dp),
                    Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                    LoanInitial(face.name)
                    FlowRow(Modifier.weight(1f), Arrangement.SpaceBetween, itemVerticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.padding(end = 8.dp)) {
                            Text(face.name, color = scheme.onSurface, style = type.titleSmall, fontWeight = FontWeight.Bold)
                            Text(face.line, color = scheme.onSurfaceVariant, style = type.bodySmall)
                        }
                        face.owedMinor?.let { Text(KesMoneyFormat.number(it), color = scheme.onSurface, style = type.titleSmall, fontWeight = FontWeight.Bold) }
                    }
                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = scheme.onSurfaceVariant)
                }
                if (index != faces.lastIndex) HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = scheme.outlineVariant)
            }
        }
    }
}

@Composable
private fun LoanInitial(name: String) {
    val tints = listOf(CategoryIconPalette.savings, CategoryIconPalette.internet, CategoryIconPalette.income, CategoryIconPalette.electricity, CategoryIconPalette.personalCare)
    Box(Modifier.size(40.dp).background(tints[Math.floorMod(name.hashCode(), tints.size)].copy(alpha = .28f), CircleShape).clearAndSetSemantics {}, Alignment.Center) {
        Text(name.firstOrNull { it.isLetterOrDigit() }?.uppercase() ?: "?", color = MaterialTheme.colorScheme.onSurface,
            style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold)
    }
}

/** One side of the money with one person, [sent] or received. Each payment is ticked against its own message. */
@Composable
internal fun FindLoansChoose(
    name: String, sent: Boolean, rows: List<ReceivableHistoryCandidate>, counts: Pair<Int, Int>, choices: LoanChoices, unsureIds: Set<Long>,
    loading: Boolean, error: String?, capped: Boolean, messagesOff: Boolean, messages: Map<Long, TransactionMessageEvidenceResult>,
    state: LazyListState, next: String, nextEnabled: Boolean, onSide: (Boolean) -> Unit, onChoices: (LoanChoices) -> Unit, onSeen: suspend (StoredTransaction) -> Unit,
    onOpen: (ReceivableHistoryCandidate) -> Unit, onFilter: () -> Unit, onNext: () -> Unit, onBack: () -> Unit, statements: LazyListScope.() -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    val label = stringResource(if (sent) R.string.owed_you_lent else R.string.owed_paid_you)
    val figure = choices.sum(rows)?.let(KesMoneyFormat::amount) ?: stringResource(R.string.money_left_unknown)
    val ticked = rows.count { it.row.id in choices.picked }
    val waiting = choices.waiting(rows, unsureIds)
    WavePage(name, PlanPageHead(label, figure, if (loading) "" else stringResource(R.string.find_ticked, ticked, rows.size)), PaddingValues(), onBack,
        next, onNext, "receivable-history-list", actionEnabled = nextEnabled, state = state,
        barActions = { IconButton(onFilter) { Icon(Icons.Rounded.Tune, stringResource(R.string.find_filter), tint = PesaDesignTokens.waveOnHeader) } },
        scene = { LoanSides(sent, counts, onSide) }, slim = rememberSlimFigure(state, "plan-page-head", label, figure)) {
        item(key = "ask") {
            FlowRow(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, itemVerticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.padding(end = 8.dp)) {
                    Text(stringResource(if (sent) R.string.find_which_loans else R.string.find_which_back), Modifier.semantics { heading() }, scheme.onSurface,
                        style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(stringResource(R.string.find_untick), color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                }
                if (waiting.isNotEmpty() || ticked > 0) TextButton({
                    onChoices(if (waiting.isNotEmpty()) choices.tickAll(rows, unsureIds) else choices.untickAll(rows))
                }, Modifier.testTag("select-page-loans")) {
                    Text(stringResource(if (waiting.isNotEmpty()) R.string.find_tick_all else R.string.find_untick_all), fontWeight = FontWeight.Bold)
                }
            }
        }
        if (error != null) item(key = "error") { Text(error, color = scheme.error) }
        if (loading) item(key = "loading") { Text(stringResource(R.string.find_loading), color = scheme.onSurfaceVariant) }
        else if (rows.isEmpty()) item(key = "none") { Text(stringResource(if (sent) R.string.find_no_sent else R.string.find_no_back), color = scheme.onSurfaceVariant) }
        if (messagesOff && rows.any { it.fromMessage }) item(key = "off") { Text(stringResource(R.string.find_messages_off), color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall) }
        items(rows, key = { it.row.id }) { candidate ->
            LaunchedEffect(candidate.row) { if (!messagesOff && candidate.fromMessage) onSeen(candidate.row) }
            LoanPaymentCard(candidate, choices, messages[candidate.row.id], messagesOff, { onChoices(choices.toggle(candidate)) }) { onOpen(candidate) }
        }
        if (capped) item(key = "capped") { Text(stringResource(R.string.find_capped, MAX_LOAN_ROWS), color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall) }
        statements()
    }
}

/** More than this cannot be saved at once. */
internal const val MAX_LOAN_ROWS = 500

@Composable
private fun LoanSides(sent: Boolean, counts: Pair<Int, Int>, onSide: (Boolean) -> Unit) = Row(
    Modifier.padding(horizontal = PesaDesignTokens.screenHorizontalPadding).padding(bottom = 16.dp).fillMaxWidth()
        .background(PesaDesignTokens.waveTrack, MaterialTheme.shapes.medium).padding(4.dp).height(IntrinsicSize.Min)) {
    listOf(true to stringResource(R.string.find_you_sent, counts.first), false to stringResource(R.string.find_they_sent, counts.second)).forEach { (side, text) ->
        val on = side == sent
        Box(Modifier.weight(1f).fillMaxHeight().heightIn(min = PesaDesignTokens.minimumTouchTarget).clip(RoundedCornerShape(PesaDesignTokens.chipRadius))
            .background(if (on) PesaDesignTokens.waveOnHeader else Color.Transparent).selectable(on, role = Role.Tab) { onSide(side) }
            .testTag(if (side) "history-sent" else "history-repayments").padding(horizontal = 4.dp), Alignment.Center) {
            Text(text, color = if (on) PesaDesignTokens.waveHeader else PesaDesignTokens.waveOnHeaderMuted, style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        }
    }
}

@Composable
private fun LoanPaymentCard(candidate: ReceivableHistoryCandidate, choices: LoanChoices, message: TransactionMessageEvidenceResult?, messagesOff: Boolean,
    onTick: () -> Unit, onOpen: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    val row = candidate.row
    val amount = choices.picked[row.id]
    val gift = row.id in choices.gifts || (candidate.giftExcluded && amount == null)
    val day = loanDay(row.occurredAtEpochMs)
    Surface(Modifier.fillMaxWidth(), MaterialTheme.shapes.large, scheme.surfaceVariant) {
        Row(Modifier.padding(end = 14.dp, top = 4.dp, bottom = 12.dp)) {
            if (candidate.problem == null) {
                val says = "$day, ${KesMoneyFormat.amount(row.amountMinor)}"
                Box(Modifier.size(PesaDesignTokens.minimumTouchTarget).toggleable(amount != null, role = Role.Checkbox) { onTick() }
                    .semantics { contentDescription = says }.testTag("loan-choice-" + row.id), Alignment.Center) { LoanTick(amount != null) }
            } else Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f).clickable(role = Role.Button, onClickLabel = stringResource(R.string.find_open), onClick = onOpen)) {
                FlowRow(Modifier.fillMaxWidth().padding(vertical = 11.dp), Arrangement.SpaceBetween, itemVerticalAlignment = Alignment.CenterVertically) {
                    Text(day, Modifier.padding(end = 8.dp), scheme.onSurface, style = type.titleSmall, fontWeight = FontWeight.Bold)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (gift) Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.CardGiftcard, null, Modifier.size(16.dp), tint = scheme.onSurfaceVariant)
                            Text(stringResource(R.string.find_gift), color = scheme.onSurfaceVariant, style = type.labelLarge)
                        }
                        Text(if (amount != null && amount != row.amountMinor) stringResource(R.string.find_part, KesMoneyFormat.number(amount), KesMoneyFormat.number(row.amountMinor))
                            else KesMoneyFormat.number(row.amountMinor), color = if (gift) scheme.onSurfaceVariant else scheme.onSurface,
                            style = type.titleMedium, fontWeight = FontWeight.ExtraBold)
                    }
                }
                if (candidate.problem != null) Text(candidate.problem, color = scheme.onSurfaceVariant, style = type.bodySmall)
                loanWords(candidate, message, messagesOff)?.let { words ->
                    Text(words, Modifier.fillMaxWidth().background(scheme.background, RoundedCornerShape(PesaDesignTokens.chipRadius))
                        .padding(horizontal = 11.dp, vertical = 8.dp), scheme.onSurfaceVariant, style = type.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

/** The payment's own words: its message, or its line in a statement. */
@Composable
private fun loanWords(candidate: ReceivableHistoryCandidate, message: TransactionMessageEvidenceResult?, messagesOff: Boolean): String? = when {
    message?.message != null -> message.message.body
    !candidate.fromMessage && candidate.fromStatement -> candidate.row.counterparty?.let { stringResource(R.string.find_statement_line, it) }
    messagesOff || !candidate.fromMessage -> null
    message == null -> stringResource(R.string.det_message_loading)
    else -> stringResource(R.string.det_message_none)
}

@Composable
internal fun LoanTick(on: Boolean) {
    val scheme = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(PesaDesignTokens.boxRadius)
    Box(Modifier.size(26.dp).then(if (on) Modifier.background(scheme.primary, shape) else Modifier.background(scheme.onSurfaceVariant, shape).padding(2.dp)
        .background(scheme.surfaceVariant, RoundedCornerShape(PesaDesignTokens.barRadius))), Alignment.Center) {
        if (on) Icon(Icons.Rounded.Check, null, Modifier.size(20.dp), tint = scheme.onPrimary)
    }
}

/** The whole message, and what the payment was. */
@Composable
internal fun LoanPaymentSheet(candidate: ReceivableHistoryCandidate, choices: LoanChoices, message: TransactionMessageEvidenceResult?, messagesOff: Boolean,
    onRetry: () -> Unit, onChoices: (LoanChoices) -> Unit, onDismiss: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val row = candidate.row
    val sent = row.direction == "EXPENSE"
    val amount = choices.picked[row.id]
    var kind by remember { mutableStateOf(when {
        amount != null -> if (amount == row.amountMinor) ALL else PART
        row.id in choices.gifts || candidate.giftExcluded -> GIFT
        else -> ""
    }) }
    var part by remember { mutableStateOf(amount?.takeIf { it != row.amountMinor }?.let { KesMoneyFormat.number(it).replace(",", "") }.orEmpty()) }
    val partMinor = EverydayMoneyPolicy.money(part)?.takeIf { it in 1 until row.amountMinor }
    HomeSheet(KesMoneyFormat.amount(row.amountMinor), onDismiss) {
        Text(stringResource(if (sent) R.string.find_sent_on else R.string.find_got_on, loanDay(row.occurredAtEpochMs), salaryTime(row.occurredAtEpochMs)),
            color = scheme.onSurfaceVariant)
        Spacer(Modifier.height(12.dp))
        val line = row.counterparty.orEmpty()
        if (candidate.fromMessage && !messagesOff) MessageBubble(message, message?.message?.let { stringResource(R.string.det_sms_from, if (it.sender.replace("-", "").equals("MPESA", true)) "M-Pesa" else it.sender, planDate(it.receivedAtEpochMs, "d MMM, h:mm a")) }.orEmpty(), onRetry)
        else if (candidate.fromStatement && line.isNotBlank()) Surface(Modifier.fillMaxWidth(), MaterialTheme.shapes.large, scheme.surfaceVariant) {
            Text(stringResource(R.string.find_statement_line, line), Modifier.padding(PesaDesignTokens.cardContentPadding), scheme.onSurface)
        } else if (messagesOff) Text(stringResource(R.string.find_messages_off), color = scheme.onSurfaceVariant)
        if (candidate.problem != null) {
            Text(candidate.problem, Modifier.padding(vertical = 14.dp), scheme.onSurface, fontWeight = FontWeight.Bold)
            return@HomeSheet
        }
        Spacer(Modifier.height(12.dp))
        LoanOption(stringResource(if (sent) R.string.find_all_loan else R.string.find_all_back),
            if (sent) stringResource(R.string.find_all_loan_line, KesMoneyFormat.number(row.amountMinor)) else null, kind == ALL) { kind = ALL }
        LoanOption(stringResource(R.string.find_only_part), stringResource(if (sent) R.string.find_part_loan_line else R.string.find_part_back_line), kind == PART) { kind = PART }
        if (kind == PART) OutlinedTextField(part, { part = it }, Modifier.fillMaxWidth().padding(vertical = 6.dp).testTag("history-amount"), singleLine = true,
            label = { Text(stringResource(if (sent) R.string.find_part_loan else R.string.find_part_back)) }, isError = part.isNotBlank() && partMinor == null,
            supportingText = if (part.isNotBlank() && partMinor == null) { { Text(stringResource(R.string.find_part_wrong, KesMoneyFormat.number(row.amountMinor))) } } else null,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
        LoanOption(stringResource(R.string.find_was_gift), stringResource(R.string.find_was_gift_line), kind == GIFT) { kind = GIFT }
        Button({
            onChoices(when (kind) {
                ALL -> choices.pick(row.id, row.amountMinor)
                PART -> choices.pick(row.id, partMinor ?: return@Button)
                else -> choices.gift(row.id)
            })
            onDismiss()
        }, Modifier.fillMaxWidth().padding(top = 14.dp).heightIn(min = 54.dp), enabled = kind.isNotEmpty() && (kind != PART || partMinor != null),
            shape = MaterialTheme.shapes.medium) { Text(stringResource(R.string.find_done), fontWeight = FontWeight.Bold) }
    }
}

private const val ALL = "all"
private const val PART = "part"
private const val GIFT = "gift"

@Composable
private fun LoanOption(title: String, line: String?, on: Boolean, onPick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().selectable(on, role = Role.RadioButton, onClick = onPick).heightIn(min = 56.dp).padding(vertical = 6.dp),
        Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, color = scheme.onSurface, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            if (line != null) Text(line, color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
        }
        RadioButton(on, null)
    }
    HorizontalDivider(color = scheme.outlineVariant)
}

/** Dates and where the payment was read from. */
@Composable
internal fun LoanFilterSheet(source: ReceivableHistorySourceFilter, from: Long?, through: Long?, onSource: (ReceivableHistorySourceFilter) -> Unit,
    onDate: (Boolean) -> Unit, onClear: () -> Unit, onDismiss: () -> Unit) = HomeSheet(stringResource(R.string.find_filter), onDismiss) {
    listOf(ReceivableHistorySourceFilter.ALL to R.string.find_source_all, ReceivableHistorySourceFilter.MESSAGES to R.string.find_source_messages,
        ReceivableHistorySourceFilter.STATEMENTS to R.string.find_source_statements).forEach { (value, text) ->
        LoanOption(stringResource(text), null, source == value) { onSource(value) }
    }
    Spacer(Modifier.height(14.dp))
    SoftButtons(stringResource(R.string.find_from, from?.let { planDate(it, "d MMM yyyy") } ?: stringResource(R.string.find_any_day)) to { onDate(true) },
        stringResource(R.string.find_to, through?.let { planDate(it, "d MMM yyyy") } ?: stringResource(R.string.find_any_day)) to { onDate(false) })
    if (from != null || through != null) TextButton(onClear) { Text(stringResource(R.string.find_clear_dates)) }
}

/** The last look before anything is saved. [saved] is who it is added to, when they are on the list already. */
@Composable
internal fun FindLoansCheck(
    name: String, saved: ReceivablePerson?, onSomeoneElse: (() -> Unit)?, askName: Boolean, onName: (String) -> Unit, totals: BatchTotals,
    picked: List<Pair<StoredTransaction, Long>>, gifts: List<StoredTransaction>, busy: Boolean, error: String?, canSave: Boolean, onChange: () -> Unit, onSave: () -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    val first = firstName(name).ifBlank { stringResource(R.string.det_friend) }
    WavePage(stringResource(R.string.find_check), PlanPageHead(stringResource(if (totals.outstandingMinor == 0L) R.string.owed_person_done else R.string.find_still_owes, first),
        KesMoneyFormat.amount(totals.outstandingMinor), stringResource(R.string.find_nothing_saved)), PaddingValues(), onChange,
        stringResource(if (busy) R.string.find_saving else R.string.find_save), onSave, "find-loans-check", actionEnabled = canSave && !busy,
        other = stringResource(R.string.plan_back) to onChange) {
        if (error != null) item(key = "error") { Text(error, color = scheme.error) }
        if (askName) item(key = "name") {
            OutlinedTextField(name, onName, Modifier.fillMaxWidth().testTag("history-name"), singleLine = true, label = { Text(stringResource(R.string.find_name)) })
        }
        item(key = "totals") {
            Surface(Modifier.fillMaxWidth(), MaterialTheme.shapes.large, scheme.surfaceVariant) {
                Column(Modifier.padding(16.dp), Arrangement.spacedBy(12.dp)) {
                    LoanSum(stringResource(R.string.owed_you_lent), totals.lentMinor, scheme.onSurface)
                    LinearProgressIndicator({ LoanSums(totals.lentMinor, totals.repaidMinor).share }, Modifier.fillMaxWidth().height(12.dp).clip(CircleShape).clearAndSetSemantics {},
                        color = planGood(), trackColor = scheme.outlineVariant, gapSize = 0.dp, drawStopIndicator = {})
                    LoanSum(stringResource(R.string.owed_back), totals.repaidMinor, planGood())
                    if (saved != null) Text(stringResource(R.string.find_added_to, saved.name), color = scheme.onSurfaceVariant, style = type.bodySmall)
                    if (saved != null && onSomeoneElse != null) TextButton(onSomeoneElse, contentPadding = PaddingValues(0.dp)) { Text(stringResource(R.string.find_someone_else)) }
                }
            }
        }
        if (picked.isNotEmpty()) {
            item(key = "picked-title") { PlanPageHeading(stringResource(R.string.find_picked)) }
            items(picked, key = { it.first.id }) { (row, amount) ->
                val sent = row.direction == "EXPENSE"
                Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                    CategoryMark(CategoryIconVisual(if (sent) Icons.AutoMirrored.Rounded.CallMade else Icons.AutoMirrored.Rounded.CallReceived,
                        if (sent) CategoryIconPalette.internet else CategoryIconPalette.income))
                    FlowRow(Modifier.weight(1f), Arrangement.SpaceBetween, itemVerticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.padding(end = 8.dp)) {
                            Text(loanDay(row.occurredAtEpochMs), color = scheme.onSurface, style = type.titleSmall, fontWeight = FontWeight.Bold)
                            Text(stringResource(if (sent) R.string.owed_you_lent else R.string.owed_paid_you), color = scheme.onSurfaceVariant, style = type.bodySmall)
                        }
                        Text((if (sent) "" else "+") + KesMoneyFormat.number(amount), color = if (sent) scheme.onSurface else planGood(), style = type.titleSmall, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
        if (gifts.isNotEmpty()) item(key = "gifts") {
            Surface(onChange, Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large, color = scheme.surfaceVariant) {
                Row(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                    CategoryMark(CategoryIconVisual(Icons.Rounded.CardGiftcard, CategoryIconPalette.electricity))
                    Column(Modifier.weight(1f)) {
                        Text(pluralStringResource(R.plurals.find_gifts_out, gifts.size, gifts.size), color = scheme.onSurface, style = type.titleSmall, fontWeight = FontWeight.Bold)
                        Text(giftSums(gifts), color = scheme.onSurfaceVariant, style = type.bodySmall)
                    }
                    Text(stringResource(R.string.find_change), color = scheme.primary, style = type.labelLarge, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun giftSums(gifts: List<StoredTransaction>): String {
    val (sent, got) = gifts.partition { it.direction == "EXPENSE" }
    return listOf(R.string.find_gifts_sent to sent, R.string.find_gifts_got to got).mapNotNull { (words, rows) ->
        if (rows.isEmpty()) null else stringResource(words, CheckedMoney.orNull { CheckedMoney.sum(rows.asSequence().map { it.amountMinor }) }
            ?.let(KesMoneyFormat::number) ?: stringResource(R.string.money_left_unknown))
    }.joinToString(", ")
}

@Composable
private fun LoanSum(label: String, minor: Long, color: Color) = FlowRow(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
    Text(label, color = color, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
    Text(KesMoneyFormat.number(minor), color = color, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
}
