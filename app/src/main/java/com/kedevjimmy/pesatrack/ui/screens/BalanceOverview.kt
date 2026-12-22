package com.kedevjimmy.pesatrack.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.kedevjimmy.pesatrack.data.local.PaydayAccountSnapshot
import com.kedevjimmy.pesatrack.data.local.PaydayBalanceQuality
import com.kedevjimmy.pesatrack.data.local.PaydaySpendability
import java.text.DateFormat
import java.util.Date

internal val LocalBalanceMask = compositionLocalOf<MutableState<Boolean>?> { null }

@Composable
internal fun balanceMaskState(): MutableState<Boolean> =
    LocalBalanceMask.current ?: rememberSaveable { mutableStateOf(false) }

internal fun evidenceTime(at: Long?): String? = at?.takeIf { it > 0 }?.let {
    DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(it))
}

@Composable
internal fun BalanceOverview(
    summary: VerifiedAccountBalanceSummary,
    evidence: List<PaydayAccountSnapshot>,
    archived: List<String>,
    hidden: Boolean,
    dismiss: () -> Unit
) {
    AlertDialog(onDismissRequest = dismiss, title = { Text("Balance breakdown") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Recorded balances include protected money. Money left also takes off bills due before payday and money you set aside, and skips missing or old balances.")
                evidence.forEach { row ->
                    val trusted = VerifiedAccountBalancePolicy.trustedAmount(row)
                    val reason = when {
                        row.quality == PaydayBalanceQuality.RECONSTRUCTED -> "Estimate excluded"
                        trusted == null -> "No recorded balance"
                        row.spendability == PaydaySpendability.PROTECTED -> "Included · Protected"
                        else -> "Included"
                    }
                    HorizontalDivider()
                    Text(compactAccountLabel(row.accountName), style = MaterialTheme.typography.titleSmall)
                    Text(reason + if (trusted != null && !hidden) " · " + formatKesAmount(trusted) else "")
                    evidenceTime(row.referenceEpochMs)?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                }
                archived.forEach { Text(compactAccountLabel(it) + " · Archived, excluded") }
                HorizontalDivider()
                Text(if (hidden) "Total hidden" else summary.totalMinor?.let { "Recorded total " + formatKesAmount(it) }
                    ?: "Total unavailable", style = MaterialTheme.typography.titleMedium)
            }
        },
        confirmButton = { TextButton(onClick = dismiss) { Text("Done") } })
}
