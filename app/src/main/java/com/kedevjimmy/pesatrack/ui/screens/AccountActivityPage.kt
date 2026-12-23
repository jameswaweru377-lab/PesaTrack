package com.kedevjimmy.pesatrack.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.kedevjimmy.pesatrack.R
import com.kedevjimmy.pesatrack.data.local.*
import com.kedevjimmy.pesatrack.domain.model.CheckedMoney
import com.kedevjimmy.pesatrack.domain.model.KesMoneyFormat
import com.kedevjimmy.pesatrack.domain.rules.LedgerClock
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.YearMonth

internal enum class MoveFilter(val label: Int) { ALL(R.string.acc_filter_all), MINE(R.string.acc_filter_mine), SALARY(R.string.acc_filter_salary) }

/** Moved between the person's own accounts in the month of [nowMs]. Salary is left out. */
internal fun movedThisMonth(moves: List<AccountMove>, nowMs: Long): Long? {
    fun month(atMs: Long) = YearMonth.from(Instant.ofEpochMilli(atMs).atZone(LedgerClock.zone.toZoneId()))
    return CheckedMoney.orNull { CheckedMoney.sum(moves.asSequence().filter { !it.salary && month(it.atMs) == month(nowMs) }.map { it.amountMinor }) }
}

@Composable
fun AccountActivityScreen(scaffoldPadding: PaddingValues, onBack: () -> Unit, onTransactionClick: (Long) -> Unit) {
    val context = LocalContext.current
    val revision by LedgerUpdateBus.state.collectAsState()
    var moves by remember { mutableStateOf<List<AccountMove>?>(null) }
    var names by remember { mutableStateOf(emptyMap<String, String>()) }
    var error by remember { mutableStateOf(false) }
    var retry by remember { mutableIntStateOf(0) }
    var filter by rememberSaveable { mutableStateOf(MoveFilter.ALL) }
    val hidden = balanceMaskState().value
    LaunchedEffect(revision.revision, retry) {
        error = false
        try {
            val (rows, accounts) = withContext(Dispatchers.IO) {
                accountMoves(TransactionStore.get(context).activitySnapshot().trustedTransactions,
                    FinancialUnderstandingStore.get(context).confirmedAccountIds()) to AccountStore.get(context).listAccounts(false)
            }
            names = accounts.associate { it.id to shortAccountName(it.name) }
            moves = rows
        } catch (cancelled: CancellationException) { throw cancelled }
        catch (_: Exception) { error = true }
    }
    val now = System.currentTimeMillis()
    val moved = remember(moves) { moves?.let { movedThisMonth(it, now) } }
    WavePage(stringResource(R.string.acc_activity), PlanPageHead(stringResource(R.string.acc_moved), when {
        moves == null -> stringResource(R.string.debts_not_read)
        moved == null -> stringResource(R.string.acc_unknown)
        hidden -> PLAN_MASK
        else -> KesMoneyFormat.amount(moved)
    }, stringResource(R.string.acc_activity_line, planDate(now, "MMMM"))), scaffoldPadding, onBack, null, {}, "account-activity") {
        if (error) item {
            Column {
                Text(stringResource(R.string.acc_failed), color = MaterialTheme.colorScheme.error)
                TextButton({ retry++ }) { Text(stringResource(R.string.planning_again)) }
            }
        }
        if (moves == null && !error) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
        val kept = moves.orEmpty().filter { filter == MoveFilter.ALL || it.salary == (filter == MoveFilter.SALARY) }
        if (moves != null) item { WaveChips(MoveFilter.entries.map { it to stringResource(it.label) }, filter) { filter = it } }
        if (moves != null && kept.isEmpty()) item { Text(stringResource(R.string.acc_activity_none), color = MaterialTheme.colorScheme.onSurfaceVariant) }
        kept.groupBy { planDay(it.atMs) }.forEach { (day, rows) ->
            item(key = "day-$day") {
                Column {
                    PlanPageHeading(planDate(rows.first().atMs, "EEEE d MMMM"))
                    rows.forEachIndexed { index, move ->
                        val time = planDate(move.atMs, "h:mm a").lowercase()
                        val detail = if (move.feeMinor > 0L) time + ". " + stringResource(R.string.acc_fee, KesMoneyFormat.amountWithCents(move.feeMinor)) else time
                        AccountMoveRow(move, names, detail, hidden, index == rows.lastIndex) { onTransactionClick(move.id) }
                    }
                }
            }
        }
        item { SwahiliSaying(R.string.saying_pocket, R.string.saying_pocket_meaning) }
    }
}
