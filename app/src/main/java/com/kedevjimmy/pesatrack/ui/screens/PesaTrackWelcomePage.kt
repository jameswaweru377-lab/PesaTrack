package com.kedevjimmy.pesatrack.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.unit.dp
import com.kedevjimmy.pesatrack.R
import com.kedevjimmy.pesatrack.ui.components.PesaLogoMark
import com.kedevjimmy.pesatrack.ui.theme.PesaDesignTokens
import com.kedevjimmy.pesatrack.ui.theme.WaveCurveEdge
import com.kedevjimmy.pesatrack.ui.theme.waveHeader

/** The only action advances to required local profile and PIN setup. */
@Composable
internal fun PesaTrackWelcomePage(onGetStarted: () -> Unit) = OnboardingWaveFrame(
    header = { WelcomeHeader() },
    footer = { OnboardingButton(stringResource(R.string.welcome_safe_spend_get_started), onClick = onGetStarted) }
) {
    Text(stringResource(R.string.welcome_safe_spend_description), color = MaterialTheme.colorScheme.onSurfaceVariant,
        style = MaterialTheme.typography.bodyLarge)
    Text(stringResource(R.string.welcome_private), color = MaterialTheme.colorScheme.onBackground,
        style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
}

@Composable
private fun WelcomeHeader() = Column(Modifier.fillMaxWidth().waveHeader()) {
    Row(Modifier.padding(horizontal = 24.dp, vertical = PesaDesignTokens.cardContentPadding),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PesaDesignTokens.wordmarkGap)) {
        // The mark repeats the name beside it, so a screen reader hears the name once.
        Surface(Modifier.clearAndSetSemantics {}, shape = MaterialTheme.shapes.extraSmall, color = PesaDesignTokens.waveOnHeader) {
            PesaLogoMark(Modifier.padding(4.dp), size = PesaDesignTokens.compactWordmarkLogoSize)
        }
        Text(stringResource(R.string.app_name), color = PesaDesignTokens.waveOnHeader,
            style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
    }
    // Large text needs the picture's space more.
    if (LocalDensity.current.fontScale <= 1.35f)
        Box(Modifier.fillMaxWidth().waveHeader(ribbons = true, fadeFrom = 0f), contentAlignment = Alignment.Center) {
            OnboardingMoneyFoundPicture()
        }
    Column(Modifier.padding(horizontal = 24.dp).padding(top = PesaDesignTokens.sectionGap)) {
        Text(stringResource(R.string.welcome_greeting), color = PesaDesignTokens.waveOnHeaderMuted,
            style = MaterialTheme.typography.titleMedium)
        Text(stringResource(R.string.welcome_safe_spend_title), Modifier.semantics { heading() },
            color = PesaDesignTokens.waveOnHeader, style = MaterialTheme.typography.displaySmall.copy(lineBreak = LineBreak.Heading), fontWeight = FontWeight.Bold)
    }
    Spacer(Modifier.height(PesaDesignTokens.cardContentPadding))
    WaveCurveEdge()
}
