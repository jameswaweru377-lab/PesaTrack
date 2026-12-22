package com.kedevjimmy.pesatrack.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import com.kedevjimmy.pesatrack.R
import com.kedevjimmy.pesatrack.ui.components.IconBubble
import com.kedevjimmy.pesatrack.ui.theme.PesaDesignTokens as D

/** Optional setup after the existing required PIN and ownership gates. */
@Composable
internal fun PhaseFourQuickSetup(salary: () -> Unit, payCycle: () -> Unit, budget: () -> Unit, done: () -> Unit) =
    OnboardingWavePage(stringResource(R.string.emerald_quick_title), stringResource(R.string.phase4_quick_intro),
        footer = { OnboardingButton(stringResource(R.string.phase4_go_home), onClick = done) }) {
        Column {
            QuickSetupField(Icons.Rounded.CalendarMonth, R.string.phase4_pay_cycle, R.string.phase4_cycle_hint, payCycle)
            QuickSetupField(Icons.Rounded.Payments, R.string.phase4_salary, R.string.phase4_salary_hint, salary)
            QuickSetupField(Icons.Rounded.AccountBalanceWallet, R.string.phase4_budget, R.string.phase4_budget_hint, budget)
        }
    }

@Composable
private fun QuickSetupField(icon: ImageVector, label: Int, hint: Int, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).padding(vertical = D.sectionGap),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(D.sectionGap)) {
        IconBubble(icon, tint = scheme.onSecondaryContainer, background = scheme.secondaryContainer)
        Column(Modifier.weight(1f)) {
            Text(stringResource(label), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(stringResource(hint), style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
        }
        Icon(Icons.Rounded.ChevronRight, null, tint = scheme.onSurfaceVariant)
    }
}
