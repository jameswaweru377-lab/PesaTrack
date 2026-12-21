package com.kedevjimmy.pesatrack.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.kedevjimmy.pesatrack.R
import com.kedevjimmy.pesatrack.ui.theme.PesaDesignTokens

/** Optional links after local profile, PIN and ownership confirmation; never requests access. */
@Composable
internal fun PhaseFourQuickSetup(
    salary: () -> Unit,
    payCycle: () -> Unit,
    budget: () -> Unit,
    done: () -> Unit
) {
    EverydayPage(stringResource(R.string.phase4_quick_setup), WindowInsets.safeDrawing.asPaddingValues(), done) {
        item {
            Text(stringResource(R.string.phase4_quick_intro), style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        item { EverydayRow(Icons.Rounded.Payments, stringResource(R.string.phase4_salary), stringResource(R.string.phase4_salary_hint), onClick = salary) }
        item { EverydayRow(Icons.Rounded.CalendarMonth, stringResource(R.string.phase4_pay_cycle), stringResource(R.string.phase4_cycle_hint), onClick = payCycle) }
        item { EverydayRow(Icons.Rounded.AccountBalanceWallet, stringResource(R.string.phase4_budget), stringResource(R.string.phase4_budget_hint), onClick = budget) }
        item {
            Button(onClick = done, modifier = Modifier.fillMaxWidth().heightIn(min = PesaDesignTokens.minimumTouchTarget)) {
                Text(stringResource(R.string.phase4_go_home))
            }
        }
    }
}
