package com.kedevjimmy.pesatrack.ui.screens

import android.content.Context
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import com.kedevjimmy.pesatrack.R
import com.kedevjimmy.pesatrack.data.local.PersonalReceivableStore
import com.kedevjimmy.pesatrack.data.local.ReceivablePerson
import com.kedevjimmy.pesatrack.data.local.StoredTransaction
import com.kedevjimmy.pesatrack.domain.model.KesMoneyFormat
import com.kedevjimmy.pesatrack.domain.model.KesMoneyInput
import com.kedevjimmy.pesatrack.ui.theme.PesaDesignTokens
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** People who owe money, read off the main thread; null while loading, empty on failure. */
@Composable
private fun rememberRepaymentPeople(context: Context, senderPhone: String?): List<ReceivablePerson>? {
    var people by remember { mutableStateOf<List<ReceivablePerson>?>(null) }
    LaunchedEffect(senderPhone) {
        people = try {
            withContext(Dispatchers.IO) { repaymentPeople(PersonalReceivableStore(context).people(), senderPhone) }
        } catch (cancelled: CancellationException) { throw cancelled
        } catch (_: Exception) { emptyList() }
    }
    return people
}

/**
 * "Paying me back": choose who is repaying and how much, then, for a partial repayment, what
 * the rest of the payment is. Saving happens only on the last button.
 */
@Composable
internal fun ReviewRepaymentDialog(
    transaction: StoredTransaction, busy: Boolean, error: String?,
    onDismiss: () -> Unit, onSave: (ReceivablePerson, Long, MoneyInAnswer?) -> Unit
) {
    val people = rememberRepaymentPeople(LocalContext.current, transaction.counterpartyPhone)
    var selected by remember(people) { mutableStateOf(people?.firstOrNull()) }
    var amountText by remember(selected) {
        mutableStateOf(selected?.let {
            KesMoneyFormat.number(suggestedRepaymentMinor(transaction.amountMinor, it.outstandingMinor ?: 0L))
        }.orEmpty())
    }
    var askLeftover by remember { mutableStateOf(false) }
    val person = selected
    val amount = KesMoneyInput.parse(amountText)
    val problem = person?.let { repaymentProblem(amount, transaction.amountMinor, it.outstandingMinor ?: 0L) }
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text(stringResource(if (askLeftover) R.string.review_repay_leftover_title else R.string.review_repay_title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(PesaDesignTokens.compactGap)) {
                when {
                    people == null -> CircularProgressIndicator()
                    people.isEmpty() -> Text(stringResource(R.string.review_repay_nobody))
                    askLeftover && person != null && amount != null -> RepaymentLeftover(
                        repaymentLeftoverMinor(transaction.amountMinor, amount), busy) { onSave(person, amount, it) }
                    else -> RepaymentChoice(people, person, amountText, problem, busy,
                        onPerson = { selected = it }, onAmount = { amountText = it })
                }
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        dismissButton = {
            TextButton(enabled = !busy, onClick = { if (askLeftover) askLeftover = false else onDismiss() }) {
                Text(stringResource(if (askLeftover) R.string.review_back else R.string.review_cancel))
            }
        },
        confirmButton = {
            if (!askLeftover && person != null && amount != null && problem == null) {
                val leftover = repaymentLeftoverMinor(transaction.amountMinor, amount)
                Button(enabled = !busy, onClick = {
                    if (leftover > 0L) askLeftover = true else onSave(person, amount, null)
                }) { Text(stringResource(if (leftover > 0L) R.string.review_repay_next else R.string.review_repay_save)) }
            }
        }
    )
}

@Composable
private fun RepaymentChoice(
    people: List<ReceivablePerson>, selected: ReceivablePerson?, amountText: String,
    problem: RepaymentProblem?, busy: Boolean,
    onPerson: (ReceivablePerson) -> Unit, onAmount: (String) -> Unit
) {
    people.forEach { person ->
        Row(Modifier.fillMaxWidth().heightIn(min = PesaDesignTokens.minimumTouchTarget)
            .clickable(enabled = !busy, role = Role.RadioButton) { onPerson(person) },
            verticalAlignment = Alignment.CenterVertically) {
            RadioButton(selected = person.id == selected?.id, onClick = null)
            Text(stringResource(R.string.review_repay_owes, person.name,
                formatKesAmount(person.outstandingMinor ?: 0L)))
        }
    }
    OutlinedTextField(amountText, onAmount, Modifier.fillMaxWidth(), enabled = !busy, singleLine = true,
        label = { Text(stringResource(R.string.review_repay_amount)) },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        isError = problem != null && amountText.isNotBlank(),
        supportingText = if (problem != null && amountText.isNotBlank()) {
            { Text(repaymentProblemText(problem, selected?.name.orEmpty())) }
        } else null)
}

@Composable
private fun repaymentProblemText(problem: RepaymentProblem, name: String): String = when (problem) {
    RepaymentProblem.NOT_AN_AMOUNT -> KesMoneyInput.FORMAT_MESSAGE
    RepaymentProblem.NOT_ABOVE_ZERO -> stringResource(R.string.review_repay_zero)
    RepaymentProblem.MORE_THAN_PAYMENT -> stringResource(R.string.review_repay_more_than_payment)
    RepaymentProblem.MORE_THAN_OWED -> stringResource(R.string.review_repay_more_than_owed, name)
}

/** "What is the other KES 2,000?" with Income or Loan to me; either answer saves. */
@Composable
private fun RepaymentLeftover(leftoverMinor: Long, busy: Boolean, onAnswer: (MoneyInAnswer) -> Unit) {
    Text(stringResource(R.string.review_repay_leftover, formatKesAmount(leftoverMinor)),
        style = MaterialTheme.typography.titleMedium)
    repaymentLeftoverAnswers.forEach { answer ->
        Button(onClick = { onAnswer(answer) }, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(if (answer == MoneyInAnswer.INCOME) R.string.review_answer_income
                else R.string.review_answer_loan))
        }
    }
}
