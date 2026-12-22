package com.kedevjimmy.pesatrack.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.kedevjimmy.pesatrack.data.local.StoredTransaction
import com.kedevjimmy.pesatrack.data.local.TransactionAnnotation
import com.kedevjimmy.pesatrack.domain.model.MoneyDirection
import com.kedevjimmy.pesatrack.domain.model.ReviewState
import com.kedevjimmy.pesatrack.ui.theme.PremiumVisualTokens
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Screen-scoped palette for the owner-requested transaction preview. */
internal data class TransactionPreviewColors(
    val canvas: Color, val sage: Color, val gold: Color, val paper: Color,
    val ink: Color, val muted: Color, val action: Color, val onAction: Color
)

@Composable
internal fun transactionPreviewColors(): TransactionPreviewColors {
    val dark = homeColors().canvas == PremiumVisualTokens.darkCanvas
    return if (dark) TransactionPreviewColors(
        Color(0xFF171E19), Color(0xFF263B31), Color(0xFF3D3927), Color(0xFF222923),
        Color(0xFFF2F3EB), Color(0xFFC5CEC3), Color(0xFFD1E8C5), Color(0xFF192719)
    ) else TransactionPreviewColors(
        Color(0xFFF5F6EF), Color(0xFFDCECD8), Color(0xFFF8E9B9), Color(0xFFFFFFFF),
        Color(0xFF20352A), Color(0xFF5B695E), Color(0xFF284733), Color(0xFFFFFFFF)
    )
}

internal fun transactionPreviewName(item: StoredTransaction): String =
    item.paymentDisplayName()?.takeIf { it.isNotBlank() }
        ?: item.evidenceLabel?.takeIf { it.isNotBlank() } ?: "Transaction"

private fun previewDate(item: StoredTransaction): String =
    SimpleDateFormat("d MMM yyyy · h:mm a", Locale.getDefault()).format(Date(item.occurredAtEpochMs))

@Composable
internal fun PreviewBillSummary(item: StoredTransaction, modifier: Modifier = Modifier) {
    val p = transactionPreviewColors()
    Surface(modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), color = p.paper) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Surface(shape = CircleShape, color = p.sage) {
                Icon(Icons.Rounded.ReceiptLong, null, Modifier.padding(12.dp).size(24.dp), tint = p.ink)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(transactionPreviewName(item), fontWeight = FontWeight.SemiBold, color = p.ink)
                Text(previewDate(item), fontSize = 12.sp, color = p.muted)
                Text(formatTransactionDetailMoney(item.amountMinor), fontWeight = FontWeight.Bold,
                    fontSize = 20.sp, color = p.ink)
            }
        }
    }
}

@Composable
internal fun PreviewFact(label: String, value: String) {
    val p = transactionPreviewColors()
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), fontSize = 13.sp, color = p.muted)
        Text(value, Modifier.weight(1.1f), fontSize = 14.sp, fontWeight = FontWeight.Medium,
            color = p.ink, textAlign = TextAlign.End)
    }
}

@Composable
internal fun PreviewPrimaryButton(label: String, onClick: () -> Unit, modifier: Modifier = Modifier,
    enabled: Boolean = true) {
    val p = transactionPreviewColors()
    Button(onClick = onClick, enabled = enabled, modifier = modifier.heightIn(min = 48.dp),
        shape = RoundedCornerShape(16.dp),
        colors = ButtonDefaults.buttonColors(containerColor = p.action, contentColor = p.onAction)) {
        Text(label, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
    }
}

@Composable
internal fun TransactionReceiptPreview(
    item: StoredTransaction, annotation: TransactionAnnotation,
    onDismiss: () -> Unit, onSaveNote: (String) -> Unit,
    onAttachReceipt: () -> Unit, onRemoveReceipt: () -> Unit
) {
    val p = transactionPreviewColors()
    val context = LocalContext.current
    var note by rememberSaveable(item.id, annotation.note) { mutableStateOf(annotation.note) }
    var openError by remember { mutableStateOf(false) }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize().testTag("transaction-receipt-preview"), color = p.canvas) {
            Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                PreviewReceiptTopBar(onDismiss)
                LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    item { PreviewBillSummary(item) }
                    item { PreviewReceiptPaper(item, annotation.receiptUri != null) }
                    item {
                        OutlinedTextField(value = note, onValueChange = { note = it },
                            label = { Text("Personal note") }, modifier = Modifier.fillMaxWidth(),
                            minLines = 3, maxLines = 5)
                    }
                    item {
                        ReceiptAttachmentActions(annotation, onAttachReceipt, onRemoveReceipt) {
                            val uri = annotation.receiptUri ?: return@ReceiptAttachmentActions
                            try {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(uri)).apply {
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                })
                                openError = false
                            } catch (failure: Exception) {
                                android.util.Log.w("PesaTrackReceipt", "Receipt could not be opened.")
                                openError = true
                            }
                        }
                        if (openError) Text("Could not open the attached file.", color = MaterialTheme.colorScheme.error)
                    }
                }
                PreviewPrimaryButton("Save", { onSaveNote(note) }, Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
private fun PreviewReceiptTopBar(onDismiss: () -> Unit) {
    val p = transactionPreviewColors()
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onDismiss) {
            Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back", tint = p.ink)
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text("Receipt", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = p.ink)
            Text("Local transaction evidence", style = MaterialTheme.typography.labelMedium, color = p.muted)
        }
        Surface(shape = MaterialTheme.shapes.medium, color = p.sage) {
            Icon(Icons.Rounded.ReceiptLong, null, tint = p.ink, modifier = Modifier.padding(10.dp).size(24.dp))
        }
    }
}

@Composable
private fun PreviewReceiptPaper(item: StoredTransaction, attached: Boolean) {
    val p = transactionPreviewColors()
    Surface(Modifier.fillMaxWidth(), color = p.paper, shape = RoundedCornerShape(16.dp)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("Transaction record", color = p.ink, fontWeight = FontWeight.SemiBold)
            Text("Recorded details, not an itemized merchant receipt.", color = p.muted, fontSize = 12.sp)
            HorizontalDivider(color = p.muted.copy(alpha = .2f))
            PreviewFact("Reference", item.transactionCode?.takeIf { it.isNotBlank() } ?: "Not provided")
            PreviewFact("Source", item.sourceKind.replace('_', ' ').lowercase().ifBlank { "Unknown" })
            PreviewFact("Recorded amount", formatTransactionDetailMoney(item.amountMinor))
            HorizontalDivider(color = p.muted.copy(alpha = .2f))
            PreviewFact("Receipt attachment", if (attached) "Attached" else "Not attached")
        }
    }
}

@Composable
private fun ReceiptAttachmentActions(annotation: TransactionAnnotation, onAttach: () -> Unit,
    onRemove: () -> Unit, onOpen: () -> Unit) {
    val p = transactionPreviewColors()
    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), color = p.sage) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(if (annotation.receiptUri != null) "Receipt attached" else "Keep your receipt",
                fontWeight = FontWeight.SemiBold, color = p.ink)
            Text("Your notes and receipt links stay on this device.", color = p.muted, fontSize = 12.sp)
            if (annotation.receiptUri != null) {
                Row {
                    TextButton(onClick = onOpen) { Text("Open", color = p.ink) }
                    TextButton(onClick = onRemove) { Text("Remove", color = p.ink) }
                }
            }
            OutlinedButton(onClick = onAttach, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                Text(if (annotation.receiptUri != null) "Replace receipt" else "Attach receipt", color = p.ink)
            }
        }
    }
}
