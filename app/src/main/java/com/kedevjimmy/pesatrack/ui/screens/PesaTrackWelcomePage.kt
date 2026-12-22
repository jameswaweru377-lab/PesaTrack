package com.kedevjimmy.pesatrack.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.kedevjimmy.pesatrack.R
import com.kedevjimmy.pesatrack.domain.model.KesMoneyFormat
import com.kedevjimmy.pesatrack.ui.components.PesaLogoMark
import com.kedevjimmy.pesatrack.ui.theme.PesaDesignTokens as D
import com.kedevjimmy.pesatrack.ui.theme.PremiumVisualTokens

/** The only action advances to required local profile and PIN setup. */
@Composable
internal fun PesaTrackWelcomePage(onGetStarted: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)
        .windowInsetsPadding(WindowInsets.safeDrawing).padding(D.screenHorizontalPadding),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(D.sectionGap)) {
        Column(Modifier.widthIn(max = 432.dp).fillMaxWidth().weight(1f)
            .verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(D.sectionGap)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Row(horizontalArrangement = Arrangement.spacedBy(D.compactGap), modifier = Modifier.clearAndSetSemantics {}) {
                    Spacer(Modifier.size(24.dp, 4.dp).background(D.emeraldHero, CircleShape))
                    repeat(2) { Spacer(Modifier.size(8.dp, 4.dp).background(scheme.outline, CircleShape)) }
                }
                Text(stringResource(R.string.phase4_step_one), style = MaterialTheme.typography.labelMedium)
            }
            val large = androidx.compose.ui.platform.LocalDensity.current.fontScale > 1.35f
            Spacer(Modifier.height(D.compactGap))
            if (!large) WelcomeExampleHero()
            Text(stringResource(R.string.emerald_welcome_kicker), style = MaterialTheme.typography.labelMedium, color = scheme.secondary)
            Text(stringResource(R.string.welcome_safe_spend_title), style = MaterialTheme.typography.displaySmall,
                color = scheme.onBackground, fontWeight = FontWeight.ExtraBold)
            Text(stringResource(R.string.welcome_safe_spend_description), style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
            if (large) WelcomeExampleHero()
            if (androidx.compose.ui.platform.LocalDensity.current.fontScale > 1.35f) {
                WelcomeBenefit(Icons.Rounded.Lock, R.string.emerald_welcome_privacy, Modifier.fillMaxWidth())
                WelcomeBenefit(Icons.Rounded.AccountBalance, R.string.emerald_welcome_providers, Modifier.fillMaxWidth())
                WelcomeBenefit(Icons.Rounded.Bolt, R.string.emerald_welcome_tracking, Modifier.fillMaxWidth())
            } else Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(D.compactGap)) {
                WelcomeBenefit(Icons.Rounded.Lock, R.string.emerald_welcome_privacy, Modifier.weight(1f))
                WelcomeBenefit(Icons.Rounded.AccountBalance, R.string.emerald_welcome_providers, Modifier.weight(1f))
                WelcomeBenefit(Icons.Rounded.Bolt, R.string.emerald_welcome_tracking, Modifier.weight(1f))
            }
        }
        Button(onClick = onGetStarted, modifier = Modifier.widthIn(max = 432.dp).fillMaxWidth().heightIn(min = D.minimumTouchTarget),
            shape = MaterialTheme.shapes.small, colors = ButtonDefaults.buttonColors(containerColor = D.emeraldHero,
                contentColor = PremiumVisualTokens.darkCanvas)) {
            Text(stringResource(R.string.welcome_safe_spend_get_started), fontWeight = FontWeight.Bold)
        }
        Text(stringResource(R.string.emerald_welcome_local), style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
    }
}

/** Clearly marked illustrative SMS and resulting transaction; no personal records. */
@Composable
private fun WelcomeExampleHero() {
    val scheme = MaterialTheme.colorScheme
    Surface(Modifier.fillMaxWidth().clearAndSetSemantics {}, shape = MaterialTheme.shapes.large, color = scheme.secondaryContainer) {
        Box(Modifier.fillMaxWidth()) {
            Canvas(Modifier.matchParentSize()) {
                for (ratio in listOf(.18f, .29f, .40f, .53f)) drawCircle(scheme.secondary.copy(alpha = .13f),
                    radius = size.width * ratio, center = center.copy(y = size.height * .42f), style = Stroke(width = 1.dp.toPx()))
            }
            Column(Modifier.fillMaxWidth().padding(D.cardContentPadding), horizontalAlignment = Alignment.CenterHorizontally) {
                PesaLogoMark(size = D.regularWordmarkLogoSize)
                Spacer(Modifier.height(D.sectionGap))
                WelcomeExampleCard(Icons.Rounded.Smartphone, R.string.emerald_welcome_message, R.string.emerald_welcome_message_example, true)
                Icon(Icons.Rounded.ArrowDownward, null, tint = scheme.secondary, modifier = Modifier.padding(D.compactGap).size(24.dp))
                WelcomeExampleCard(Icons.Rounded.ShoppingCart, R.string.emerald_welcome_merchant, R.string.emerald_welcome_category, false)
            }
        }
    }
}

@Composable
private fun WelcomeExampleCard(icon: ImageVector, title: Int, subtitle: Int, message: Boolean) {
    val scheme = MaterialTheme.colorScheme
    Surface(shape = MaterialTheme.shapes.medium, color = scheme.surface, modifier = Modifier.fillMaxWidth()) {
        val large = androidx.compose.ui.platform.LocalDensity.current.fontScale > 1.35f
        if (large) Column(Modifier.padding(D.cardContentPadding), verticalArrangement = Arrangement.spacedBy(D.compactGap)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(D.compactGap)) {
                WelcomeIcon(icon)
                Text(stringResource(title), Modifier.weight(1f), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleSmall)
            }
            Text(stringResource(subtitle), style = MaterialTheme.typography.bodySmall)
            if (message) Text(stringResource(R.string.welcome_example_label), color = scheme.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
            else Text(KesMoneyFormat.signed(-485000L), color = scheme.error, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
        } else Row(Modifier.padding(D.cardContentPadding), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(D.compactGap)) {
            WelcomeIcon(icon)
            Column(Modifier.weight(1f)) {
                Text(stringResource(title), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleSmall)
                Text(stringResource(subtitle), style = MaterialTheme.typography.bodySmall)
                if (message) Text(stringResource(R.string.welcome_example_label), color = scheme.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
            }
            if (!message) Text(KesMoneyFormat.signed(-485000L), color = scheme.error, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
        }
    }
}

@Composable
private fun WelcomeIcon(icon: ImageVector) {
    Surface(shape = MaterialTheme.shapes.small, color = MaterialTheme.colorScheme.secondaryContainer) {
        Box(Modifier.size(D.iconBubble), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = MaterialTheme.colorScheme.onSecondaryContainer)
        }
    }
}

@Composable
private fun WelcomeBenefit(icon: ImageVector, label: Int, modifier: Modifier) {
    OutlinedCard(modifier.heightIn(min = 104.dp), shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.outlinedCardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(Modifier.fillMaxWidth().padding(D.compactGap), horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(D.compactGap)) {
            WelcomeIcon(icon)
            Text(stringResource(label), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
        }
    }
}
