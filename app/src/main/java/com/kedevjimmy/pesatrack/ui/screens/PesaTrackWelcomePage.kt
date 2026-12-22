package com.kedevjimmy.pesatrack.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Sms
import androidx.compose.material.icons.rounded.SouthWest
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Density
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kedevjimmy.pesatrack.R
import com.kedevjimmy.pesatrack.domain.model.KesMoneyFormat
import com.kedevjimmy.pesatrack.ui.theme.PesaDesignTokens
import com.kedevjimmy.pesatrack.ui.theme.PremiumVisualTokens

/** Existing first-run entry; artwork is illustrative and Get started only advances to setup. */
@Composable
internal fun PesaTrackWelcomePage(onGetStarted: () -> Unit) {
    Column(
        Modifier.fillMaxSize()
            .background(PremiumVisualTokens.darkCanvas)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(
                horizontal = PesaDesignTokens.screenHorizontalPadding,
                vertical = PesaDesignTokens.screenVerticalPadding
            ),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            Modifier.widthIn(max = 432.dp).fillMaxWidth().weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(bottom = PesaDesignTokens.sectionGap)
        ) {
            Text(stringResource(R.string.phase4_step_one), color = PesaDesignTokens.emeraldHero,
                fontWeight = FontWeight.Bold, fontSize = 13.sp)
            WelcomeExampleHero()
            Row(
                Modifier.padding(bottom = PesaDesignTokens.sectionGap).clearAndSetSemantics {},
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Spacer(Modifier.size(22.dp, 5.dp).background(PesaDesignTokens.emeraldHero, CircleShape))
                repeat(2) {
                    Spacer(Modifier.size(6.dp, 5.dp).background(PremiumVisualTokens.darkBorder, CircleShape))
                }
            }
            Text(
                stringResource(R.string.welcome_safe_spend_title),
                color = PremiumVisualTokens.darkText,
                fontSize = 32.sp,
                lineHeight = 35.sp,
                fontWeight = FontWeight.ExtraBold
            )
            Text(
                stringResource(R.string.welcome_safe_spend_description),
                modifier = Modifier.padding(top = PesaDesignTokens.sectionGap),
                color = PremiumVisualTokens.darkMuted,
                fontSize = 15.sp,
                lineHeight = 21.sp
            )
        }
        Button(
            onClick = onGetStarted,
            modifier = Modifier.widthIn(max = 432.dp).fillMaxWidth().heightIn(min = 52.dp),
            shape = CircleShape,
            colors = ButtonDefaults.buttonColors(
                containerColor = PesaDesignTokens.emeraldHero,
                contentColor = PremiumVisualTokens.darkCanvas
            )
        ) {
            Text(stringResource(R.string.welcome_safe_spend_get_started), fontWeight = FontWeight.Bold, fontSize = 16.sp)
        }
    }
}

/** Decorative sample, never computed from or announced as a user's balance. */
@Composable
private fun WelcomeExampleHero() {
    val screenDensity = LocalDensity.current
    CompositionLocalProvider(LocalDensity provides Density(screenDensity.density, 1f)) {
        BoxWithConstraints(Modifier.fillMaxWidth().clearAndSetSemantics {}) {
            val artHeight = (maxWidth * 0.98f).coerceIn(234.dp, 332.dp)
            Box(Modifier.fillMaxWidth().height(artHeight)) {
                Column(
                    Modifier.align(Alignment.TopCenter).padding(top = artHeight * 0.20f)
                        .fillMaxWidth(0.84f).height(artHeight * 0.52f).rotate(-5f)
                        .background(PesaDesignTokens.emeraldHero, RoundedCornerShape(PesaDesignTokens.heroRadius))
                        .padding(PesaDesignTokens.cardContentPadding)
                ) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(PesaDesignTokens.compactGap),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(stringResource(R.string.welcome_example_safe_to_spend),
                            Modifier.weight(1f), color = PremiumVisualTokens.darkCanvas,
                            fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        Text(stringResource(R.string.welcome_example_label),
                            color = PremiumVisualTokens.darkCanvas, fontSize = 12.sp)
                    }
                    Text(KesMoneyFormat.amount(486_000L), color = PremiumVisualTokens.darkCanvas,
                        fontSize = 36.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, softWrap = false)
                    Spacer(Modifier.height(PesaDesignTokens.compactGap))
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        repeat(10) { segment ->
                            Spacer(Modifier.weight(1f).height(7.dp).background(
                                PremiumVisualTokens.darkCanvas.copy(alpha = if (segment == 0) 1f else 0.24f), CircleShape
                            ))
                        }
                    }
                }
                WelcomeExampleChip(
                    Modifier.align(Alignment.TopEnd).padding(top = artHeight * 0.06f).rotate(5f),
                    Icons.Rounded.SouthWest, PremiumVisualTokens.darkMoneyIn,
                    stringResource(R.string.welcome_example_salary), KesMoneyFormat.signed(6_800_000L)
                )
                WelcomeExampleChip(
                    Modifier.align(Alignment.BottomStart).padding(bottom = artHeight * 0.11f).rotate(4f),
                    Icons.Rounded.Home, PremiumVisualTokens.darkMoneyOut,
                    stringResource(R.string.welcome_example_rent), KesMoneyFormat.signed(-1_500_000L)
                )
                WelcomeExampleChip(
                    Modifier.align(Alignment.BottomEnd).padding(end = PesaDesignTokens.compactGap,
                        bottom = PesaDesignTokens.compactGap).rotate(-5f),
                    Icons.Rounded.Sms, PremiumVisualTokens.darkTransfer,
                    stringResource(R.string.welcome_example_from_sms)
                )
            }
        }
    }
}

@Composable
private fun WelcomeExampleChip(
    modifier: Modifier,
    icon: ImageVector,
    tint: Color,
    label: String,
    amount: String? = null
) {
    val shape = RoundedCornerShape(PesaDesignTokens.innerRadius)
    Row(
        modifier.background(PremiumVisualTokens.darkCard, shape)
            .border(PesaDesignTokens.cardOutlineWidth, PremiumVisualTokens.darkSurface, shape)
            .padding(PesaDesignTokens.compactGap),
        horizontalArrangement = Arrangement.spacedBy(PesaDesignTokens.compactGap),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier.size(30.dp).background(tint, RoundedCornerShape(PesaDesignTokens.chipRadius)),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = PremiumVisualTokens.darkCanvas, modifier = Modifier.size(17.dp))
        }
        Column {
            Text(label, color = PremiumVisualTokens.darkText, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            amount?.let { Text(it, color = PremiumVisualTokens.darkText, fontSize = 13.sp, fontWeight = FontWeight.Bold) }
        }
    }
}
