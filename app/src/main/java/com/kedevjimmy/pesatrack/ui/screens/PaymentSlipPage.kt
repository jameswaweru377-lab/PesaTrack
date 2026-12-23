package com.kedevjimmy.pesatrack.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kedevjimmy.pesatrack.R
import com.kedevjimmy.pesatrack.data.local.StoredTransaction
import com.kedevjimmy.pesatrack.domain.model.KesMoneyFormat
import com.kedevjimmy.pesatrack.domain.model.ReviewState
import com.kedevjimmy.pesatrack.ui.theme.PesaDesignTokens

/** One payment as it is written on its slip. [facts] are label and value, in order. The message code is never on it. */
internal data class PaymentSlip(val id: Long, val amountMinor: Long, val atMs: Long, val stamp: Int, val facts: List<Pair<Int, String>>, val feeMinor: Long?)

/** The word stamped on the slip, or null for a record that is not yet sure enough to be stamped. Money that went back is never stamped as paid. */
internal fun slipStamp(row: StoredTransaction, kind: PaymentKind, returned: Boolean): Int? = when {
    kind == PaymentKind.OTHER || row.reviewState == ReviewState.NEEDS_REVIEW.name -> null
    returned || row.type == "REVERSAL" -> R.string.slip_returned
    kind == PaymentKind.OUT -> R.string.slip_paid
    kind == PaymentKind.IN -> R.string.slip_received
    else -> R.string.slip_moved
}

/** The payment prints like the month receipt does. It is the person's own copy, and is saved only where they choose. */
@Composable
internal fun PaymentSlipPage(slip: PaymentSlip, padding: PaddingValues, back: () -> Unit) {
    BackHandler(onBack = back)
    var hidden by rememberSaveable(slip.id) { mutableStateOf(false) }
    val printer = rememberSlipPrinter(slip.id, true)
    val fileName = "PesaTrack-slip-" + planDate(slip.atMs, "yyyy-MM-dd-HHmm") + ".png"
    ProfilePage(stringResource(R.string.slip_title), padding, back, PlanPageHead("", "", stringResource(R.string.slip_line)),
        stringResource(R.string.rcp_save), { printer.save(fileName) }, actionEnabled = printer.done) {
        item { PrintedSlip(printer) { stamp -> PaymentPaper(slip, hidden, stamp) } }
        item {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton({ hidden = !hidden }) { Text(stringResource(if (hidden) R.string.plan_show_amounts else R.string.plan_hide_amounts)) }
                TextButton(printer::again, enabled = printer.done) { Text(stringResource(R.string.rcp_again)) }
            }
        }
        printer.message?.let { item { Text(stringResource(it), color = MaterialTheme.colorScheme.onSurface) } }
        item { Text(stringResource(R.string.slip_note), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium) }
    }
}

@Composable
private fun PaymentPaper(slip: PaymentSlip, hidden: Boolean, stamp: () -> Float) =
    Column(Modifier.fillMaxWidth().background(PesaDesignTokens.receiptPaper, TORN).padding(start = 20.dp, end = 20.dp, top = 18.dp, bottom = 28.dp)) {
        Text("PESATRACK", Modifier.fillMaxWidth(), PesaDesignTokens.receiptInk, style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.ExtraBold, letterSpacing = 2.sp, textAlign = TextAlign.Center)
        ReceiptNote(stringResource(R.string.slip_heading))
        Text(if (hidden) PLAN_MASK else KesMoneyFormat.amount(slip.amountMinor), Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 4.dp), PesaDesignTokens.receiptInk,
            style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center)
        slip.facts.forEach { (label, value) -> SlipFact(stringResource(label), value) }
        slip.feeMinor?.let { SlipFact(stringResource(R.string.slip_fee), if (hidden) PLAN_MASK else KesMoneyFormat.number(it)) }
        ReceiptStamp(stringResource(slip.stamp), stamp)
    }

/** A long shop name wraps on its own side and never pushes the label off the paper. */
@Composable
private fun SlipFact(label: String, value: String) = Column {
    ReceiptRule()
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(label, color = PesaDesignTokens.receiptMuted, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
        Text(value, Modifier.weight(1f), PesaDesignTokens.receiptInk, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, textAlign = TextAlign.End)
    }
}
