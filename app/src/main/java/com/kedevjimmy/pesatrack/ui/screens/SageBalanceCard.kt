package com.kedevjimmy.pesatrack.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kedevjimmy.pesatrack.R
import com.kedevjimmy.pesatrack.ui.theme.PesaDesignTokens
import com.kedevjimmy.pesatrack.ui.theme.PremiumVisualTokens

/** v2 hero colours: lime with near-black text in dark mode, near-black with a lime amount in light mode. */
internal data class HeroColors(
    val container: androidx.compose.ui.graphics.Color,
    val content: androidx.compose.ui.graphics.Color,
    val amount: androidx.compose.ui.graphics.Color,
    val chip: androidx.compose.ui.graphics.Color
)

internal fun heroColors(dark: Boolean): HeroColors = if (com.kedevjimmy.pesatrack.ui.theme.AppColorThemes.selected == com.kedevjimmy.pesatrack.ui.theme.AppColorTheme.EMERALD) {
    val ink = if (dark) PremiumVisualTokens.card else PesaDesignTokens.emeraldHeroInk
    HeroColors(if (dark) PesaDesignTokens.emeraldHeroDark else PesaDesignTokens.emeraldHero, ink, ink, ink.copy(alpha = .12f))
} else if (dark) HeroColors(
    container = PremiumVisualTokens.leaf, content = PremiumVisualTokens.darkCanvas,
    amount = PremiumVisualTokens.darkCanvas, chip = PremiumVisualTokens.darkCanvas.copy(alpha = .09f)
) else HeroColors(
    container = PremiumVisualTokens.forestDeep, content = PremiumVisualTokens.card,
    amount = PremiumVisualTokens.leaf, chip = PremiumVisualTokens.card.copy(alpha = .10f)
)

/** One ledger-backed figure, large, with its caption and a privacy toggle. */
@Composable
internal fun SageBalanceCard(
    title: String, amount: String, caption: String,
    hidden: Boolean, onToggle: () -> Unit, onBreakdown: (() -> Unit)? = null
) {
    val dark = MaterialTheme.colorScheme.background == PremiumVisualTokens.darkCanvas
    val c = heroColors(dark)
    Surface(shape = RoundedCornerShape(PesaDesignTokens.heroRadius), color = c.container, contentColor = c.content) {
        Column(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 8.dp, bottom = 16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold)
                IconButton(onClick = onToggle) {
                    Icon(if (hidden) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                        stringResource(if (hidden) R.string.hero_show_balances else R.string.hero_hide_balances))
                }
            }
            Text(if (hidden) "••••••" else amount, Modifier.padding(end = 12.dp), color = c.amount,
                style = MaterialTheme.typography.displayMedium)
            if (androidx.compose.ui.platform.LocalDensity.current.fontScale > 1.35f) {
                Column(Modifier.fillMaxWidth().padding(end = PesaDesignTokens.compactGap),
                    verticalArrangement = Arrangement.spacedBy(PesaDesignTokens.compactGap)) {
                    Text(caption, style = MaterialTheme.typography.labelLarge)
                    if (onBreakdown != null) TextButton(onClick = onBreakdown) {
                        Text(stringResource(R.string.hero_breakdown), color = c.content)
                    }
                }
            } else Row(Modifier.padding(top = 12.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Surface(Modifier.weight(1f, fill = false), shape = RoundedCornerShape(PesaDesignTokens.chipRadius),
                    color = c.chip, contentColor = c.content) {
                    Text(caption, Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        style = MaterialTheme.typography.labelLarge)
                }
                if (onBreakdown != null) {
                    val label = stringResource(R.string.hero_breakdown)
                    Row(Modifier.heightIn(min = PesaDesignTokens.minimumTouchTarget).clip(RoundedCornerShape(PesaDesignTokens.chipRadius))
                        .clickable(onClickLabel = label, role = Role.Button, onClick = onBreakdown)
                        .padding(start = 8.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Text(label, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.ExtraBold)
                        Icon(Icons.Rounded.ChevronRight, null, Modifier.size(20.dp))
                    }
                }
            }
        }
    }
}
