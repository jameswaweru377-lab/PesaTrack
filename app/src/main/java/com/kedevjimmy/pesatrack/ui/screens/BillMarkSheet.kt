package com.kedevjimmy.pesatrack.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kedevjimmy.pesatrack.R
import com.kedevjimmy.pesatrack.ui.theme.PesaDesignTokens

private val tall = Modifier.fillMaxWidth().heightIn(min = PesaDesignTokens.minimumTouchTarget)

/** The theme's own outline is too faint on a card to read as a button. */
@Composable
private fun outline() = BorderStroke(1.dp, MaterialTheme.colorScheme.primary)

/** Says whether one bill is paid. It never adds or removes a payment. [onOpen] leads to the bill itself. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun BillMarkSheet(
    name: String, detail: String, paid: Boolean, onMark: () -> Unit, openLabel: String, onOpen: () -> Unit,
    onDismiss: () -> Unit
) = ModalBottomSheet(onDismissRequest = onDismiss) {
    BillMarkContent(name, detail, paid, onMark, openLabel, onOpen, onDismiss)
}

@Composable
internal fun BillMarkContent(
    name: String, detail: String, paid: Boolean, onMark: () -> Unit, openLabel: String, onOpen: () -> Unit,
    onDismiss: () -> Unit
) {
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).navigationBarsPadding()
        .padding(horizontal = 24.dp).padding(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(name, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.ExtraBold)
        Text(detail, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (paid) OutlinedButton({ onDismiss(); onMark() }, tall, border = outline()) { Text(stringResource(R.string.bill_not_paid)) }
        else Button({ onDismiss(); onMark() }, tall) { Text(stringResource(R.string.bill_already_paid)) }
        Text(stringResource(R.string.bill_mark_money), style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        TextButton({ onDismiss(); onOpen() }, tall) { Text(openLabel) }
    }
}

/** A payment that may be a bill under a name the app does not know yet. [amount] and [payee] are ready to show. */
@Composable
internal fun BillQuestionCard(billName: String, amount: String, payee: String, onYes: () -> Unit, onNo: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(PesaDesignTokens.cardRadius), color = scheme.surfaceVariant) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.bill_ask_sent, amount, payee), color = scheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium)
            Text(stringResource(R.string.bill_ask_title, billName), Modifier.semantics { heading() }, color = scheme.onSurface,
                style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Button(onYes, tall) { Text(stringResource(R.string.bill_ask_yes, billName)) }
            OutlinedButton(onNo, tall, border = outline()) { Text(stringResource(R.string.bill_ask_no)) }
            Text(stringResource(R.string.bill_ask_remember), color = scheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall)
        }
    }
}
