package com.kedevjimmy.pesatrack.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.kedevjimmy.pesatrack.R
import com.kedevjimmy.pesatrack.data.local.StoredTransaction
import com.kedevjimmy.pesatrack.domain.model.KesMoneyFormat
import com.kedevjimmy.pesatrack.domain.receivables.SharedBillPolicy
import com.kedevjimmy.pesatrack.ui.theme.PesaDesignTokens
import com.kedevjimmy.pesatrack.ui.theme.isWaveDark

/**
 * Sharing one payment with one other person: the chapati is cut as soon as their share fits the bill.
 * shortcut: one other person per payment, until the records can hold more than one share for each payment.
 */
@Composable
internal fun SplitBillPage(
    payment: StoredTransaction, theirShare: Long?, name: String, amount: String, note: String, busy: Boolean, canSave: Boolean, error: String?,
    onAmount: (String) -> Unit, onNote: (String) -> Unit, onDismiss: () -> Unit, onSave: () -> Unit, person: @Composable () -> Unit
) = Dialog({ if (!busy) onDismiss() }, DialogProperties(usePlatformDefaultWidth = false, securePolicy = rememberCaptureAwareDialogPolicy())) {
    Surface(Modifier.fillMaxSize()) {
        val scheme = MaterialTheme.colorScheme
        val share = theirShare?.takeIf { SharedBillPolicy.validAmount(payment.amountMinor, it) }
        val own = share?.let { SharedBillPolicy.ownShare(payment.amountMinor, it) }
        WavePage(stringResource(R.string.det_split), PlanPageHead(payment.paymentDisplayName() ?: stringResource(R.string.det_the_shop),
            KesMoneyFormat.amount(payment.amountMinor), stringResource(R.string.det_split_line)), PaddingValues(), { if (!busy) onDismiss() },
            stringResource(R.string.det_split_save), onSave, "split-bill-page", actionEnabled = canSave && !busy) {
            item {
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    val friend = (if (isWaveDark()) PesaDesignTokens.wavePartsDark else PesaDesignTokens.waveParts)[1]
                    if (share == null || own == null) Chapati(listOf(1f), listOf(scheme.primary))
                    else Chapati(listOf(own.toFloat() / payment.amountMinor, share.toFloat() / payment.amountMinor), listOf(scheme.primary, friend))
                }
            }
            item {
                Column {
                    ShareRow(R.drawable.accounts_face_1, stringResource(R.string.det_you), stringResource(R.string.det_your_share), own ?: payment.amountMinor)
                    ShareRow(R.drawable.accounts_face_2, name.ifBlank { stringResource(R.string.det_friend) }, stringResource(R.string.det_owes_you), share)
                }
            }
            item { Column(verticalArrangement = Arrangement.spacedBy(10.dp)) { person() } }
            item {
                OutlinedTextField(amount, onAmount, Modifier.fillMaxWidth().testTag("receivable-entry-amount"), enabled = !busy, singleLine = true,
                    label = { Text(stringResource(R.string.det_split_amount)) }, isError = amount.isNotBlank() && share == null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    supportingText = { Text(stringResource(if (amount.isNotBlank() && share == null) R.string.det_split_wrong else R.string.det_split_fee)) })
            }
            item { OutlinedTextField(note, onNote, Modifier.fillMaxWidth(), enabled = !busy, label = { Text(stringResource(R.string.det_note_optional)) }) }
            if (error != null) item { Text(error, color = scheme.error) }
            item { SwahiliSaying(R.string.saying_split, R.string.saying_split_meaning) }
        }
    }
}

@Composable
private fun ShareRow(face: Int, name: String, line: String, amountMinor: Long?) = Row(Modifier.fillMaxWidth().padding(vertical = 8.dp),
    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PesaDesignTokens.sectionGap)) {
    Image(painterResource(face), null, Modifier.clip(CircleShape))
    CardWords(name, line)
    Text(amountMinor?.let(KesMoneyFormat::amount) ?: "–", color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
}
