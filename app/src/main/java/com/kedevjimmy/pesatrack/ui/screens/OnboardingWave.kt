package com.kedevjimmy.pesatrack.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kedevjimmy.pesatrack.R
import com.kedevjimmy.pesatrack.ui.theme.PesaDesignTokens
import com.kedevjimmy.pesatrack.ui.theme.WaveCurveEdge
import com.kedevjimmy.pesatrack.ui.theme.WaveStatusBar
import com.kedevjimmy.pesatrack.ui.theme.waveHeader

private const val SETUP_STEPS = 4
private val contentMaxWidth = 432.dp
private val sidePadding = 24.dp

/** Navy top, page and buttons shared by first-run pages. The buttons sit at the bottom, or after longer content. */
@Composable
internal fun OnboardingWaveFrame(
    header: @Composable ColumnScope.() -> Unit,
    footer: @Composable ColumnScope.() -> Unit,
    body: @Composable ColumnScope.() -> Unit
) {
    WaveStatusBar.LightIcons()
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).imePadding()) {
        // Stays navy while the page scrolls, so the white status bar icons can always be read.
        Spacer(Modifier.fillMaxWidth().waveHeader().windowInsetsTopHeight(WindowInsets.statusBars))
        BoxWithConstraints(Modifier.fillMaxWidth().weight(1f)) {
            Column(
                Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).heightIn(min = maxHeight),
                verticalArrangement = Arrangement.SpaceBetween,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    header()
                    Column(Modifier.widthIn(max = contentMaxWidth).fillMaxWidth().padding(horizontal = sidePadding)
                        .padding(top = PesaDesignTokens.compactGap),
                        verticalArrangement = Arrangement.spacedBy(PesaDesignTokens.cardContentPadding), content = body)
                }
                Column(Modifier.widthIn(max = contentMaxWidth).fillMaxWidth().navigationBarsPadding()
                    .padding(horizontal = sidePadding, vertical = PesaDesignTokens.cardContentPadding),
                    verticalArrangement = Arrangement.spacedBy(PesaDesignTokens.compactGap), content = footer)
            }
        }
    }
}

/** One setup page: Back on the navy top, then where the person is, what is asked and why. */
@Composable
internal fun OnboardingWavePage(
    title: String,
    subtitle: String,
    step: Int? = null,
    onBack: (() -> Unit)? = null,
    footer: @Composable ColumnScope.() -> Unit = {},
    content: @Composable ColumnScope.() -> Unit
) = OnboardingWaveFrame(
    header = {
        Column(Modifier.fillMaxWidth().waveHeader(ribbons = true)) {
            Box(Modifier.fillMaxWidth().height(PesaDesignTokens.waveBandHeight)
                .padding(horizontal = PesaDesignTokens.screenHorizontalPadding, vertical = PesaDesignTokens.compactGap)) {
                if (onBack != null) IconButton(onBack, Modifier.size(PesaDesignTokens.minimumTouchTarget),
                    colors = IconButtonDefaults.iconButtonColors(containerColor = PesaDesignTokens.waveOnHeader,
                        contentColor = PesaDesignTokens.waveHeader)) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.onboarding_back))
                }
            }
            WaveCurveEdge()
        }
    },
    footer = footer
) {
    if (step != null) OnboardingSteps(step)
    Column(verticalArrangement = Arrangement.spacedBy(PesaDesignTokens.compactGap)) {
        Text(title, Modifier.semantics { heading() }, color = MaterialTheme.colorScheme.onBackground,
            style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        Text(subtitle, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
    }
    content()
}

@Composable
private fun OnboardingSteps(step: Int) {
    val label = stringResource(R.string.onboarding_step, step, SETUP_STEPS)
    Row(Modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = label },
        horizontalArrangement = Arrangement.spacedBy(PesaDesignTokens.compactGap)) {
        repeat(SETUP_STEPS) { index ->
            Spacer(Modifier.weight(1f).height(5.dp).background(
                if (index < step) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant, CircleShape))
        }
    }
}

@Composable
internal fun OnboardingButton(text: String, enabled: Boolean = true, onClick: () -> Unit) =
    Button(onClick, Modifier.fillMaxWidth().heightIn(min = PesaDesignTokens.homeActionSize), enabled = enabled,
        shape = MaterialTheme.shapes.small) { Text(text, fontWeight = FontWeight.Bold) }
