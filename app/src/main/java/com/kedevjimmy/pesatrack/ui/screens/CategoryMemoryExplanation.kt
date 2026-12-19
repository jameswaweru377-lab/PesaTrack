package com.kedevjimmy.pesatrack.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.kedevjimmy.pesatrack.R
import com.kedevjimmy.pesatrack.data.local.RememberCategoryRepository.MatchingPreview

@Composable
internal fun CategoryMemoryExplanation(
    preview: MatchingPreview, category: String, recipient: String, error: String?
) {
    var expanded by remember(preview) { mutableStateOf(false) }
    Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(stringResource(R.string.memory_recipient, recipient, category),
            style = MaterialTheme.typography.titleMedium)
        if (!preview.recipientResolved) {
            Text(stringResource(R.string.memory_blocked))
        } else {
            Text(stringResource(R.string.memory_counts, preview.activity, preview.statements))
            Text(stringResource(R.string.memory_explain))
            TextButton(onClick = { expanded = !expanded }) {
                Text(stringResource(if (expanded) R.string.memory_hide else R.string.memory_show))
            }
            if (expanded) {
                Text(stringResource(R.string.memory_details, preview.scannedStatementRows,
                    preview.scannedStatementPdfs, preview.statementIdentityMatches,
                    preview.statementReceiptMatches, preview.reportStatementMatches))
                if (preview.scannedStatementRows > 0 && preview.statements == 0) {
                    Text(stringResource(R.string.memory_none))
                }
            }
        }
        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
    }
}

/** Asks whether a category applies to this payment only, or to matching payments too. */
@Composable
internal fun CategoryMemoryDialog(
    preview: MatchingPreview, category: String, recipient: String, error: String?, busy: Boolean,
    onDismiss: () -> Unit, onOnlyThis: () -> Unit, onRememberBoth: () -> Unit
) {
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text(stringResource(if (preview.recipientResolved)
            R.string.memory_title else R.string.memory_single)) },
        text = { CategoryMemoryExplanation(preview, category, recipient, error) },
        dismissButton = {
            TextButton(enabled = !busy, onClick = onOnlyThis) { Text(stringResource(R.string.memory_only)) }
        },
        confirmButton = {
            if (preview.recipientResolved) Button(enabled = !busy, onClick = onRememberBoth) {
                Text(stringResource(if (busy) R.string.memory_saving else R.string.memory_both))
            }
        }
    )
}
