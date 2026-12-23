package com.kedevjimmy.pesatrack.ui.screens

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.PhotoCamera
import com.kedevjimmy.pesatrack.R
import androidx.compose.ui.res.stringResource
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.kedevjimmy.pesatrack.data.local.StoredTransaction
import com.kedevjimmy.pesatrack.data.local.TransactionAnnotation
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

internal fun transactionPreviewName(item: StoredTransaction): String =
    item.paymentDisplayName()?.takeIf { it.isNotBlank() }
        ?: item.evidenceLabel?.takeIf { it.isNotBlank() } ?: "Transaction"

private fun previewDate(item: StoredTransaction): String =
    SimpleDateFormat("d MMM yyyy · h:mm a", Locale.getDefault()).format(Date(item.occurredAtEpochMs))

/** Which payment a page is about. */
@Composable
internal fun PreviewBillSummary(item: StoredTransaction, modifier: Modifier = Modifier) = SoftCard(modifier) {
    RoundMark(Icons.AutoMirrored.Rounded.ReceiptLong)
    CardWords(transactionPreviewName(item), previewDate(item))
    Text(formatTransactionDetailMoney(item.amountMinor), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
}

@Composable
internal fun TransactionReceiptPreview(
    item: StoredTransaction, annotation: TransactionAnnotation,
    onDismiss: () -> Unit, onSaveNote: (String) -> Unit,
    onAttachReceipt: () -> Unit, onRemoveReceipt: () -> Unit
) {
    val context = LocalContext.current
    var note by rememberSaveable(item.id, annotation.note) { mutableStateOf(annotation.note) }
    var openError by remember { mutableStateOf(false) }
    val attached = annotation.receiptUri
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false, securePolicy = rememberCaptureAwareDialogPolicy())) {
        Surface(Modifier.fillMaxSize().testTag("transaction-receipt-preview")) {
            WavePage(stringResource(R.string.det_receipt_title), PlanPageHead(transactionPreviewName(item), formatTransactionDetailMoney(item.amountMinor), previewDate(item)),
                PaddingValues(), onDismiss, stringResource(R.string.det_note_save), { onSaveNote(note) }, "receipt-page") {
                item {
                    SoftCard {
                        RoundMark(Icons.Rounded.PhotoCamera, good = attached != null)
                        CardWords(stringResource(if (attached != null) R.string.det_receipt_here else R.string.det_receipt_keep), stringResource(R.string.det_receipt_line))
                    }
                }
                if (attached == null) item { SoftButton(stringResource(R.string.det_receipt_add), Modifier.fillMaxWidth(), onClick = onAttachReceipt) }
                else item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SoftButton(stringResource(R.string.det_open), Modifier.fillMaxWidth()) {
                            openError = try {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(attached)).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
                                false
                            } catch (_: Exception) { true }
                        }
                        SoftButtons(stringResource(R.string.det_receipt_replace) to onAttachReceipt, stringResource(R.string.det_receipt_remove) to onRemoveReceipt)
                        if (openError) Text(stringResource(R.string.det_receipt_failed), color = MaterialTheme.colorScheme.error)
                    }
                }
                item { OutlinedTextField(note, { note = it }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.det_note)) }, minLines = 3, maxLines = 5) }
            }
        }
    }
}
