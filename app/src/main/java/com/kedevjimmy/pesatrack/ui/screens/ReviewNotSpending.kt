package com.kedevjimmy.pesatrack.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.VolunteerActivism
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import com.kedevjimmy.pesatrack.R
import com.kedevjimmy.pesatrack.data.local.StoredTransaction
import com.kedevjimmy.pesatrack.data.local.TransactionStore
import com.kedevjimmy.pesatrack.data.local.isLivingExpense
import com.kedevjimmy.pesatrack.domain.model.TransactionCategory
import com.kedevjimmy.pesatrack.ingestion.TransactionMessageEvidence
import com.kedevjimmy.pesatrack.ui.theme.PesaDesignTokens

/** Answers that take a payment out of spending. [categoryId] is null where the answer has its own step. */
internal enum class NotSpendingAnswer(val categoryId: String?, val label: Int) {
    OWN_MONEY(null, R.string.review_answer_own_money),
    SAVINGS(TransactionCategory.SAVINGS.name, R.string.review_answer_savings),
    INVESTMENT(TransactionCategory.INVESTMENT.name, R.string.review_answer_investment),
    LOAN(TransactionCategory.DEBT_LOAN.name, R.string.review_answer_paying_loan),
    LENT(null, R.string.review_answer_lent)
}

/** The month's Spent & fees now, and after this payment stops being spending. */
internal data class SpentChange(val beforeMinor: Long, val afterMinor: Long, val atEpochMs: Long)

internal fun readSpentChange(store: TransactionStore, payment: StoredTransaction): SpentChange? {
    val snapshot = store.activitySnapshot(nowEpochMs = payment.occurredAtEpochMs)
    val before = RecordedOutflowPolicy.available(snapshot.summary.spentMinor, snapshot.summary.feesMinor) ?: return null
    val counted = snapshot.trustedTransactions.any { it.id == payment.id && it.isLivingExpense() }
    return SpentChange(before, if (counted) maxOf(0L, before - payment.amountMinor) else before, payment.occurredAtEpochMs)
}

@Composable
internal fun ReviewMessageCard(message: TransactionMessageEvidence) {
    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(PesaDesignTokens.cardRadius),
        color = MaterialTheme.colorScheme.surfaceVariant) {
        Column(Modifier.padding(PesaDesignTokens.cardContentPadding), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(stringResource(R.string.review_message, message.sender), color = MaterialTheme.colorScheme.primary,
                style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
            Text(message.body, color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
internal fun ReviewGroupHeading(text: Int) = Text(stringResource(text), Modifier.semantics { heading() },
    style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)

@Composable
internal fun ReviewNotSpendingAnswers(answers: List<NotSpendingAnswer>, enabled: Boolean, onAnswer: (NotSpendingAnswer) -> Unit) {
    ReviewTileGrid(answers.size, columns = 3) { index, modifier ->
        val answer = answers[index]
        val visual = when (answer) {
            NotSpendingAnswer.OWN_MONEY -> categoryIconVisual("Transfer")
            NotSpendingAnswer.SAVINGS -> categoryIconVisual("Savings")
            NotSpendingAnswer.INVESTMENT -> categoryIconVisual("Investments")
            NotSpendingAnswer.LOAN -> categoryIconVisual("Loan")
            NotSpendingAnswer.LENT -> CategoryIconVisual(Icons.Rounded.VolunteerActivism, categoryIconVisual("Family").tint)
        }
        ReviewAnswerTile(stringResource(answer.label), visual.icon, visual.tint, enabled, modifier) { onAnswer(answer) }
    }
}

@Composable
internal fun SpentChangeLines(change: SpentChange) {
    val month = stringResource(R.string.review_spent_month, planDate(change.atEpochMs, "MMMM"))
    Column {
        Text(month, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
        Text(if (change.afterMinor == change.beforeMinor) stringResource(R.string.review_spent_same, formatKesAmount(change.beforeMinor))
            else stringResource(R.string.review_spent_change, formatKesAmount(change.beforeMinor), formatKesAmount(change.afterMinor)),
            style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.ExtraBold)
    }
}

/** Shown before a payment leaves spending, so a total never moves without warning. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun NotSpendingSheet(
    answer: NotSpendingAnswer, change: SpentChange, rememberFor: String?, busy: Boolean, error: String?,
    onDismiss: () -> Unit, onSave: (remember: Boolean) -> Unit
) {
    var remember by rememberSaveable { mutableStateOf(false) }
    ModalBottomSheet(onDismissRequest = { if (!busy) onDismiss() }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
            .padding(horizontal = PesaDesignTokens.screenHorizontalPadding).padding(bottom = PesaDesignTokens.sectionGap),
            verticalArrangement = Arrangement.spacedBy(PesaDesignTokens.compactGap)) {
            Text(stringResource(R.string.review_save_as, stringResource(answer.label)), Modifier.semantics { heading() },
                style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text(stringResource(R.string.review_not_spending_line), color = MaterialTheme.colorScheme.onSurfaceVariant)
            SpentChangeLines(change)
            rememberFor?.let { name ->
                Row(Modifier.fillMaxWidth().toggleable(remember, role = Role.Checkbox) { remember = it }
                    .heightIn(min = PesaDesignTokens.minimumTouchTarget), verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(remember, onCheckedChange = null)
                    Text(stringResource(R.string.review_same_next_time, name), Modifier.padding(start = PesaDesignTokens.compactGap))
                }
            }
            error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            Button({ onSave(remember) }, Modifier.fillMaxWidth().heightIn(min = PesaDesignTokens.minimumTouchTarget), enabled = !busy) {
                Text(stringResource(R.string.review_repay_save), fontWeight = FontWeight.Bold)
            }
            TextButton(onDismiss, Modifier.fillMaxWidth(), enabled = !busy) { Text(stringResource(R.string.review_cancel)) }
        }
    }
}
