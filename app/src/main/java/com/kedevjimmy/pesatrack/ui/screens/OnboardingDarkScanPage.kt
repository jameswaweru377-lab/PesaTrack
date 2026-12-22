package com.kedevjimmy.pesatrack.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.kedevjimmy.pesatrack.R
import com.kedevjimmy.pesatrack.ui.theme.PesaDesignTokens

/** The import view; the actual work determines when it ends, so no percentage is shown. */
@Composable
internal fun OnboardingDarkScanPage(importing: Boolean, phase: String) {
    val scheme = MaterialTheme.colorScheme
    OnboardingWavePage(stringResource(R.string.onboarding_scan_title),
        stringResource(if (importing) R.string.onboarding_scan_messages else R.string.onboarding_scan_saved), step = 3,
        footer = { SwahiliSaying(R.string.saying_patience, R.string.saying_patience_meaning) }) {
        Column(Modifier.fillMaxWidth().padding(vertical = PesaDesignTokens.cardContentPadding),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(PesaDesignTokens.cardContentPadding)) {
            Box(Modifier.size(136.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(Modifier.fillMaxSize(), color = scheme.primary, strokeWidth = 6.dp,
                    trackColor = scheme.surfaceVariant)
                Icon(Icons.Rounded.ReceiptLong, null, Modifier.size(52.dp), tint = scheme.primary)
            }
            Text(phase, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, color = scheme.onBackground,
                style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        }
    }
}
