package com.kedevjimmy.pesatrack.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kedevjimmy.pesatrack.R
import com.kedevjimmy.pesatrack.domain.interpretation.TaughtMessageField
import com.kedevjimmy.pesatrack.domain.interpretation.TaughtMessageFormat
import com.kedevjimmy.pesatrack.domain.interpretation.TaughtMessageKind
import com.kedevjimmy.pesatrack.domain.interpretation.TaughtMessages
import com.kedevjimmy.pesatrack.domain.interpretation.TeachMarks
import com.kedevjimmy.pesatrack.domain.interpretation.TeachRefusal
import com.kedevjimmy.pesatrack.domain.interpretation.TeachResult
import com.kedevjimmy.pesatrack.domain.model.AccountType
import com.kedevjimmy.pesatrack.ingestion.UnreadMessage
import com.kedevjimmy.pesatrack.ui.theme.PesaDesignTokens

@Composable
internal fun teachFieldNames(): Map<TaughtMessageField, String> = mapOf(
    TaughtMessageField.AMOUNT to stringResource(R.string.teach_field_amount),
    TaughtMessageField.PARTY to stringResource(R.string.teach_field_party),
    TaughtMessageField.BALANCE to stringResource(R.string.teach_field_balance),
    TaughtMessageField.FEE to stringResource(R.string.teach_field_fee),
    TaughtMessageField.REFERENCE to stringResource(R.string.teach_field_code)
)

/** One message: tap what each word means, say whose account it is, check the reading, then save it. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TeachLesson(message: UnreadMessage, busy: Boolean, error: String?, onSave: (TaughtMessageFormat) -> Unit) {
    val body = message.body
    val words = remember(body) { TeachMarks.words(body) }
    var marks by remember(message) { mutableStateOf(TeachMarks.guess(message.sender, body)) }
    var field by remember(message) { mutableStateOf(
        if (TaughtMessageField.AMOUNT in marks.values) TaughtMessageField.PARTY else TaughtMessageField.AMOUNT) }
    var kind by remember(message) { mutableStateOf<TaughtMessageKind?>(null) }
    // A known bank or wallet already has its type; any other sender is asked about.
    val knownType = remember(message) {
        TaughtMessages.account(message.sender, AccountType.BANK)?.takeIf { it.providerKey != null }?.accountTypeHint
    }
    var type by remember(message) { mutableStateOf<AccountType?>(null) }
    val names = teachFieldNames()
    val spans = remember(body, marks) { TeachMarks.spans(body, marks) }
    val result = remember(message, spans, kind, type) {
        val chosenKind = kind
        val chosenType = type
        when {
            spans == null -> TeachResult.Refused(TeachRefusal.FIELD_NOT_CLEAR)
            spans.none { it.field == TaughtMessageField.AMOUNT } -> TeachResult.Refused(TeachRefusal.AMOUNT_NEEDED)
            spans.none { it.field == TaughtMessageField.PARTY } -> TeachResult.Refused(TeachRefusal.PARTY_NEEDED)
            chosenKind == null || chosenType == null -> null
            else -> TaughtMessages.teach(message.sender, body, chosenKind, chosenType, spans)
        }
    }

    Column(Modifier.fillMaxWidth().padding(top = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.teach_mark_note), style = MaterialTheme.typography.bodyLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            names.forEach { (value, name) ->
                FilterChip(field == value, { field = value }, { Text(name) }, enabled = !busy)
            }
        }
        FlowRow(Modifier.fillMaxWidth().clip(RoundedCornerShape(PesaDesignTokens.chipRadius))
            .background(MaterialTheme.colorScheme.surfaceVariant).padding(8.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            words.forEachIndexed { index, at ->
                val mark = marks[index]
                val current = mark != null && mark == field
                val ink = when {
                    current -> PesaDesignTokens.kangaInk
                    mark != null -> MaterialTheme.colorScheme.onSecondaryContainer
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                }
                Column(Modifier.clip(RoundedCornerShape(PesaDesignTokens.chipRadius))
                    .background(when {
                        current -> PesaDesignTokens.kangaSun
                        mark != null -> MaterialTheme.colorScheme.secondaryContainer
                        else -> Color.Transparent
                    })
                    .toggleable(current, enabled = !busy, role = Role.Checkbox) { on ->
                        marks = if (on) marks + (index to field) else marks - index
                    }
                    .sizeIn(minWidth = PesaDesignTokens.minimumTouchTarget, minHeight = PesaDesignTokens.minimumTouchTarget)
                    .padding(horizontal = 6.dp, vertical = 2.dp),
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                    Text(body.substring(at.first, at.last + 1), color = ink, style = MaterialTheme.typography.bodyLarge)
                    mark?.let { Text(names.getValue(it), color = ink, style = MaterialTheme.typography.labelMedium) }
                }
            }
        }

        Question(stringResource(R.string.teach_kind))
        Choices(listOf(TaughtMessageKind.MONEY_OUT to R.string.teach_kind_out, TaughtMessageKind.MONEY_IN to R.string.teach_kind_in),
            kind, busy) { kind = it }
        Question(stringResource(R.string.teach_account, message.sender))
        Text(stringResource(R.string.teach_account_note), style = MaterialTheme.typography.bodyMedium)
        Choices(listOf(AccountType.BANK to R.string.teach_account_bank, AccountType.MOBILE_WALLET to R.string.teach_account_wallet,
            AccountType.SAVINGS to R.string.teach_account_savings).filter { knownType == null || it.first == knownType },
            type, busy) { type = it }

        Question(stringResource(R.string.teach_understood))
        val reading = (result as? TeachResult.Ready)?.reading
        names.forEach { (value, name) ->
            val said = spans?.find { it.field == value }?.let { body.substring(it.start, it.endExclusive) }
            // Balance, fee and code may be missing, so they are shown only when marked.
            if (said != null || value == TaughtMessageField.AMOUNT || value == TaughtMessageField.PARTY) {
                val understood = if (said == null) null else when (value) {
                    TaughtMessageField.AMOUNT -> reading?.amountMinor
                    TaughtMessageField.BALANCE -> reading?.balanceMinor
                    TaughtMessageField.FEE -> reading?.feeMinor
                    else -> null
                }?.let(::formatKesAmount)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(name, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                    Text(understood ?: said ?: stringResource(R.string.teach_not_marked), Modifier.weight(2f),
                        style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                }
            }
        }
        when (result) {
            null -> R.string.teach_answer_both
            is TeachResult.Refused -> refusalText(result.reason)
            is TeachResult.Ready -> null
        }?.let { Text(stringResource(it), style = MaterialTheme.typography.bodyMedium) }
        error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium) }
        Button({ (result as? TeachResult.Ready)?.let { onSave(it.format) } }, Modifier.fillMaxWidth().padding(top = 8.dp)
            .heightIn(min = PesaDesignTokens.minimumTouchTarget), enabled = result is TeachResult.Ready && !busy) {
            Text(stringResource(R.string.teach_remember))
        }
    }
}

@Composable
private fun Question(text: String) = Text(text, Modifier.padding(top = 12.dp).semantics { heading() },
    style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun <T> Choices(options: List<Pair<T, Int>>, chosen: T?, busy: Boolean, onChoose: (T) -> Unit) =
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { (value, label) ->
            FilterChip(chosen == value, { onChoose(value) }, { Text(stringResource(label)) }, enabled = !busy)
        }
    }

private fun refusalText(reason: TeachRefusal): Int = when (reason) {
    TeachRefusal.SENDER_NEEDED -> R.string.teach_sender_needed
    TeachRefusal.ACCOUNT_NEEDED -> R.string.teach_refused_account
    TeachRefusal.AMOUNT_NEEDED -> R.string.teach_refused_amount
    TeachRefusal.PARTY_NEEDED -> R.string.teach_refused_party
    TeachRefusal.FIELD_NOT_CLEAR -> R.string.teach_refused_unclear
    TeachRefusal.OTHER_CURRENCY -> R.string.teach_refused_currency
    TeachRefusal.TOO_FEW_WORDS -> R.string.teach_refused_short
    TeachRefusal.NOT_A_SIMPLE_PAYMENT -> R.string.teach_refused_not_payment
    TeachRefusal.ALREADY_UNDERSTOOD -> R.string.teach_refused_known
}
