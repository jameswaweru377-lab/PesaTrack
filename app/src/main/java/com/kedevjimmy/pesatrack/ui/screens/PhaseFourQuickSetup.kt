package com.kedevjimmy.pesatrack.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import com.kedevjimmy.pesatrack.R
import com.kedevjimmy.pesatrack.ui.components.PesaCard
import com.kedevjimmy.pesatrack.ui.components.IconBubble
import com.kedevjimmy.pesatrack.ui.theme.PesaDesignTokens as D

/** Optional setup after the existing required PIN and ownership gates. */
@Composable
internal fun PhaseFourQuickSetup(salary: () -> Unit, payCycle: () -> Unit, budget: () -> Unit, done: () -> Unit) {
    EverydayPage(stringResource(R.string.phase4_quick_setup), WindowInsets.safeDrawing.asPaddingValues(), done) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(D.compactGap)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.emerald_step_three), style = MaterialTheme.typography.labelMedium)
                    TextButton(onClick = done) { Text(stringResource(R.string.emerald_quick_skip)) }
                }
                LinearProgressIndicator(progress = { 1f }, modifier = Modifier.fillMaxWidth())
                Text(stringResource(R.string.emerald_quick_kicker), color = MaterialTheme.colorScheme.secondary, style = MaterialTheme.typography.labelMedium)
                Text(stringResource(R.string.emerald_quick_title), style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.ExtraBold)
                Text(stringResource(R.string.phase4_quick_intro), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        item { QuickSetupField(Icons.Rounded.Lock, R.string.emerald_quick_currency, R.string.emerald_quick_kes) }
        item { QuickSetupField(Icons.Rounded.CalendarMonth, R.string.phase4_pay_cycle, R.string.phase4_cycle_hint, onClick = payCycle) }
        item { QuickSetupField(Icons.Rounded.Payments, R.string.phase4_salary, R.string.phase4_salary_hint, onClick = salary) }
        item { QuickSetupField(Icons.Rounded.AccountBalanceWallet, R.string.phase4_budget, R.string.phase4_budget_hint, onClick = budget) }
        item {
            Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.secondaryContainer) {
                Text(stringResource(R.string.emerald_quick_optional), Modifier.padding(D.cardContentPadding),
                    color = MaterialTheme.colorScheme.onSecondaryContainer, style = MaterialTheme.typography.bodySmall)
            }
        }
        item {
            Button(onClick = done, modifier = Modifier.fillMaxWidth().heightIn(min = D.minimumTouchTarget),
                shape = MaterialTheme.shapes.small) { Text(stringResource(R.string.phase4_go_home), fontWeight = FontWeight.Bold) }
        }
    }
}

@Composable
private fun QuickSetupField(icon: ImageVector, label: Int, desc: Int, onClick: (() -> Unit)? = null) {
    val scheme = MaterialTheme.colorScheme
    PesaCard(Modifier.fillMaxWidth().then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)) {
        Row(Modifier.padding(D.cardContentPadding).heightIn(min = D.minimumTouchTarget), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(D.compactGap)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(D.compactGap)) {
                Text(stringResource(label), style = MaterialTheme.typography.labelLarge, color = scheme.onSurfaceVariant)
                Text(stringResource(desc), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
            IconBubble(icon, tint = scheme.onSecondaryContainer, background = scheme.secondaryContainer)
            if (onClick != null) Icon(Icons.Rounded.ChevronRight, null, tint = scheme.onSurfaceVariant)
        }
    }
}
