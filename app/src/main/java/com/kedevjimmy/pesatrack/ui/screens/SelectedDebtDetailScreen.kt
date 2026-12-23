package com.kedevjimmy.pesatrack.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.res.stringResource
import com.kedevjimmy.pesatrack.R
import com.kedevjimmy.pesatrack.data.local.DebtAccountSnapshot
import com.kedevjimmy.pesatrack.data.local.DebtBalanceQuality
import com.kedevjimmy.pesatrack.data.local.DebtEventRecord
import com.kedevjimmy.pesatrack.data.local.DebtEventType
import com.kedevjimmy.pesatrack.data.local.DebtStore
import com.kedevjimmy.pesatrack.data.local.LedgerUpdateBus
import com.kedevjimmy.pesatrack.domain.model.CheckedMoney
import com.kedevjimmy.pesatrack.domain.model.KesMoneyFormat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** One lender. An SMS-derived estimate must never be presented as a live lender balance. */
@Composable
internal fun SelectedDebtDetailScreen(
    padding: PaddingValues, debt: DebtAccountSnapshot, store: DebtStore,
    onBack: () -> Unit, onConfirmBalance: () -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    val revision by LedgerUpdateBus.state.collectAsState()
    var history by remember(debt.id) { mutableStateOf<List<DebtEventRecord>?>(null) }
    var error by remember(debt.id) { mutableStateOf(false) }
    var retry by remember(debt.id) { mutableIntStateOf(0) }
    LaunchedEffect(debt.id, revision.revision, retry) {
        try {
            history = withContext(Dispatchers.IO) { store.recentEvents(debt.id, limit = 50) }
            error = false
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            error = true
        }
    }
    val unknown = hasUnknownDebtBalance(debt)
    val seenAt = debt.observedAtEpochMs
    WavePage(debt.name, PlanPageHead(stringResource(R.string.debts_you_owe),
        if (unknown) stringResource(R.string.debts_unsure) else KesMoneyFormat.amount(debt.outstandingMinor), when {
            unknown || debt.hasUnresolvedDrawdown -> stringResource(R.string.debts_unsure_line)
            debt.needsSettlementConfirmation -> stringResource(R.string.debts_maybe_finished)
            debt.balanceQuality == DebtBalanceQuality.ESTIMATED || seenAt == null -> stringResource(R.string.debts_estimated)
            else -> stringResource(R.string.debts_updated, planDate(seenAt, "d MMMM"))
        }), padding, onBack, stringResource(R.string.debts_correct), onConfirmBalance, "debt-page",
        beside = { AccountProviderMark(debt.name) }) {
        if (error) item {
            Column {
                Text(stringResource(R.string.debt_history_failed), color = scheme.error)
                TextButton({ retry++ }) { Text(stringResource(R.string.planning_again)) }
            }
        }
        val events = history ?: return@WavePage
        // With nothing recorded, "KES 0 borrowed" would be a guess.
        if (events.isNotEmpty()) item(key = "totals") {
            Column {
                listOf(R.string.debt_borrowed to DebtEventType.DRAWDOWN, R.string.debt_repaid to DebtEventType.REPAYMENT,
                    R.string.debt_fees to DebtEventType.FEE).forEachIndexed { index, (label, kind) ->
                    PlanFactRow(stringResource(label), sumRecentDebtEvents(events, kind)?.let(KesMoneyFormat::amount) ?: stringResource(R.string.acc_unknown), last = index == 2)
                }
                Text(stringResource(R.string.debt_recent_totals, events.size), color = scheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall)
            }
        }
        item { PlanPageHeading(stringResource(R.string.owed_what_happened)) }
        if (events.isEmpty()) item { Text(stringResource(R.string.debt_history_none), color = scheme.onSurfaceVariant) }
        itemsIndexed(events, key = { _, event -> event.id }) { index, event ->
            AccountRow(stringResource(when (event.type) {
                DebtEventType.DRAWDOWN -> R.string.debt_borrowed
                DebtEventType.REPAYMENT -> R.string.debt_repaid
                DebtEventType.FEE -> R.string.debt_fees
                DebtEventType.ADJUSTMENT -> R.string.debt_adjusted
            }), planDate(event.occurredAtEpochMs, "d MMMM yyyy"), KesMoneyFormat.number(event.amountMinor), debt.name, index == events.lastIndex,
                if (event.type == DebtEventType.REPAYMENT) planGood() else scheme.onSurface, onOpen = null)
        }
        item { Text(stringResource(R.string.debt_history_note), color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium) }
    }
}

private fun sumRecentDebtEvents(history: List<DebtEventRecord>, type: DebtEventType): Long? =
    CheckedMoney.orNull { CheckedMoney.sum(history.asSequence().filter { it.type == type }.map { it.amountMinor }) }
