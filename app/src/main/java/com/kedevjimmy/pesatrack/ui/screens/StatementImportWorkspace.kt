package com.kedevjimmy.pesatrack.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.kedevjimmy.pesatrack.R
import com.kedevjimmy.pesatrack.ui.components.PesaCard
import com.kedevjimmy.pesatrack.ui.theme.PesaDesignTokens
import com.kedevjimmy.pesatrack.ui.theme.PremiumVisualTokens

/**
 * Full-screen transaction statement workspace, intentionally separate from the
 * payroll/payslip flows. The caller owns imported rows, confirmation, and writes.
 */
@Composable
internal fun StatementImportWorkspace(
    busy: Boolean,
    onDismiss: () -> Unit,
    content: LazyListScope.() -> Unit
) {
    val securePolicy = rememberCaptureAwareDialogPolicy()
    Dialog(
        onDismissRequest = { if (!busy) onDismiss() },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
            securePolicy = securePolicy
        )
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background
        ) {
            Column(Modifier.fillMaxSize().systemBarsPadding()) {
                Row(
                    Modifier.fillMaxWidth().padding(PesaDesignTokens.compactGap),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onDismiss, enabled = !busy,
                        modifier = Modifier.size(PesaDesignTokens.minimumTouchTarget)) {
                        Icon(Icons.Rounded.ArrowBack, stringResource(R.string.statement_v2_close))
                    }
                    Text(
                        stringResource(R.string.statement_v2_title),
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.ExtraBold
                    )
                    StatementImportIconTile(Icons.Rounded.Description)
                }
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().weight(1f).imePadding(),
                    contentPadding = PaddingValues(PesaDesignTokens.screenHorizontalPadding),
                    verticalArrangement = Arrangement.spacedBy(PesaDesignTokens.sectionGap)
                ) {
                    item(key = "statement-private-review") { StatementImportPrivacyCard() }
                    content()
                    item(key = "statement-confirmation-reminder") {
                        Text(
                            stringResource(R.string.statement_v2_confirmation),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StatementImportPrivacyCard() {
    PesaCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(PesaDesignTokens.cardContentPadding),
            verticalArrangement = Arrangement.spacedBy(PesaDesignTokens.compactGap)) {
            StatementImportSectionHeading(Icons.Rounded.Security,
                stringResource(R.string.statement_v2_private))
            Text(stringResource(R.string.statement_v2_privacy_copy),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** A neutral decorative tile, not an inferred transaction category or assurance status. */
@Composable
internal fun StatementImportIconTile(icon: ImageVector) {
    Surface(shape = RoundedCornerShape(PesaDesignTokens.iconRadius),
        color = categoryIconVisual("Other").container) {
        Box(Modifier.size(PesaDesignTokens.iconBubble), contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = null, tint = PremiumVisualTokens.darkCanvas,
                modifier = Modifier.size(24.dp))
        }
    }
}

@Composable
internal fun StatementImportSectionHeading(icon: ImageVector, title: String) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(PesaDesignTokens.compactGap)) {
        StatementImportIconTile(icon)
        Text(title, modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
    }
}

/** All supplied strings are original source evidence; this component only lays them out. */
@Composable
internal fun StatementImportEvidenceRow(
    title: String, metadata: String, movement: String, balance: String
) {
    PesaCard(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().padding(PesaDesignTokens.cardContentPadding),
            horizontalArrangement = Arrangement.spacedBy(PesaDesignTokens.compactGap),
            verticalAlignment = Alignment.Top) {
            StatementImportIconTile(Icons.Rounded.Description)
            Column(Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(PesaDesignTokens.compactGap)) {
                Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Text(metadata, style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Text(movement, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Text(balance, style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
