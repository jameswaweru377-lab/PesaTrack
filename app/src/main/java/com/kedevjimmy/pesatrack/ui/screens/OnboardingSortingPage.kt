package com.kedevjimmy.pesatrack.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.kedevjimmy.pesatrack.R
import com.kedevjimmy.pesatrack.ingestion.HistoricalImportProgress
import com.kedevjimmy.pesatrack.ui.theme.PesaDesignTokens

/** Work in progress is never shown as a problem. [savedAccounts] is null until the choices are stored. */
@Composable
internal fun OnboardingSortingPage(progress: HistoricalImportProgress?, savedAccounts: Int?) {
    val scheme = MaterialTheme.colorScheme
    val title = stringResource(R.string.onboarding_sorting_title)
    OnboardingWavePage(title, stringResource(R.string.onboarding_sorting_body), step = 4,
        footer = { SwahiliSaying(R.string.saying_little, R.string.saying_little_meaning) }) {
        Column(Modifier.fillMaxWidth().semantics { paneTitle = title },
            verticalArrangement = Arrangement.spacedBy(PesaDesignTokens.cardContentPadding)) {
            MessageRing(progress, scheme.primary)
            if (savedAccounts != null) Surface(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.small,
                color = scheme.surfaceVariant) {
                Row(Modifier.padding(PesaDesignTokens.cardContentPadding), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(PesaDesignTokens.sectionGap)) {
                    Icon(Icons.Rounded.Check, null, tint = scheme.primary)
                    Text(pluralStringResource(R.plurals.onboarding_sorting_saved, savedAccounts, savedAccounts),
                        color = scheme.onBackground, style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

/** Only for an import that really ended early, or was cut off when the app closed. */
@Composable
internal fun OnboardingStoppedPage(progress: HistoricalImportProgress?, onRetry: () -> Unit, onOpenAnyway: () -> Unit) {
    val title = stringResource(R.string.onboarding_stopped_title)
    OnboardingWavePage(title, stringResource(R.string.onboarding_stopped_body), step = 4, footer = {
        OnboardingButton(stringResource(R.string.onboarding_stopped_retry), onClick = onRetry)
        TextButton(onOpenAnyway, Modifier.fillMaxWidth().heightIn(min = PesaDesignTokens.minimumTouchTarget)) {
            Text(stringResource(R.string.onboarding_stopped_open), fontWeight = FontWeight.Bold)
        }
    }) {
        Column(Modifier.fillMaxWidth().semantics { paneTitle = title },
            verticalArrangement = Arrangement.spacedBy(PesaDesignTokens.cardContentPadding)) {
            if (progress != null) MessageRing(progress, MaterialTheme.colorScheme.onSurfaceVariant)
            Text(stringResource(R.string.onboarding_stopped_later), color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun MessageRing(progress: HistoricalImportProgress?, color: Color) {
    val scheme = MaterialTheme.colorScheme
    val counted = progress?.takeIf { it.total > 0 }
    // Large text would not fit inside the ring.
    val inside = LocalDensity.current.fontScale <= 1.3f
    val caption: @Composable () -> Unit = {
        if (counted != null) Text(stringResource(R.string.onboarding_sorting_total, counted.total),
            color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
    }
    Column(Modifier.fillMaxWidth().padding(vertical = PesaDesignTokens.cardContentPadding),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(PesaDesignTokens.compactGap)) {
        Box(Modifier.size(200.dp), contentAlignment = Alignment.Center) {
            if (counted == null) CircularProgressIndicator(Modifier.fillMaxSize(), color = color, strokeWidth = 14.dp,
                trackColor = scheme.surfaceVariant)
            else CircularProgressIndicator({ counted.scanned.toFloat() / counted.total }, Modifier.fillMaxSize(),
                color = color, strokeWidth = 14.dp, trackColor = scheme.surfaceVariant)
            if (counted != null) Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(stringResource(R.string.onboarding_sorting_count, counted.scanned), color = scheme.onBackground,
                    style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold)
                if (inside) caption()
            }
        }
        if (!inside) caption()
    }
}
