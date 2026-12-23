package com.kedevjimmy.pesatrack.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.PriorityHigh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.kedevjimmy.pesatrack.R
import com.kedevjimmy.pesatrack.data.local.FingerprintConflictReviewItem
import com.kedevjimmy.pesatrack.data.local.FingerprintConflictReviewReader
import com.kedevjimmy.pesatrack.data.local.LedgerUpdateBus
import com.kedevjimmy.pesatrack.data.local.StatementMatchDecisionStore
import com.kedevjimmy.pesatrack.data.local.TransferReconciliationStore
import com.kedevjimmy.pesatrack.domain.model.KesMoneyFormat
import com.kedevjimmy.pesatrack.domain.statements.StatementEvidenceCorrelationPolicy
import com.kedevjimmy.pesatrack.domain.statements.TransferDecisionPolicy
import com.kedevjimmy.pesatrack.domain.statements.TransferReconciliationPolicy
import kotlin.math.abs
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private typealias Seen = StatementEvidenceCorrelationPolicy.Observation

/** Two records that may be one payment, or the two ends of a move between the person's own accounts. */
internal data class TwinQuestion(
    val key: String, val move: Boolean, val rows: List<Seen>, val answer: Boolean?, val sameCode: Boolean, val named: Boolean,
    val needsCheck: Boolean, val blocked: Boolean, val fromTransfers: Boolean
) {
    val first: Seen get() = rows.first()
    val second: Seen get() = rows.last()
}

/** One queue from both reviews. A pair both reviews found is asked once. */
internal fun twinQuestions(matches: StatementMatchDecisionStore.Snapshot?, moves: TransferReconciliationStore.Snapshot?): List<TwinQuestion> {
    val candidates = matches?.candidates.orEmpty()
    val answered = candidates.filter { it.hash in matches?.decisions.orEmpty() }.map { it.rows.map(Seen::id).toSet() }
    val pairs = moves?.reconciliation?.pairs.orEmpty().filterNot { pair ->
        moves?.decisions?.get(pair.fingerprint) == null && pair.rows.map(Seen::id).toSet() in answered
    }.map { pair ->
        TwinQuestion(pair.fingerprint, true, pair.outgoing + pair.incoming, moves?.decisions?.get(pair.fingerprint)?.let { it == TransferDecisionPolicy.Decision.CONFIRMED },
            pair.basis != TransferReconciliationPolicy.Basis.ACCOUNT_ROUTE, pair.basis != TransferReconciliationPolicy.Basis.SHARED_REFERENCE,
            needsCheck = true, blocked = pair.rows.any { it.id in moves?.legacyConfirmedIds.orEmpty() }, fromTransfers = true)
    }
    val asked = pairs.map { it.rows.map(Seen::id).toSet() }
    return candidates.filterNot { it.hash !in matches?.decisions.orEmpty() && it.rows.map(Seen::id).toSet() in asked }.map { each ->
        TwinQuestion(each.hash, each.kind == StatementMatchDecisionStore.Kind.TRANSFER, each.rows,
            matches?.decisions?.get(each.hash)?.let { it == StatementMatchDecisionStore.Decision.CONFIRMED }, sameCode = true, named = false,
            needsCheck = each.needsAccountAttestation, blocked = false, fromTransfers = false)
    } + pairs
}

/** Loads the two reviews and saves an answer. Answers never change a payment, a balance or a total. */
@Composable
internal fun StatementTwinsPage(year: Int, accounts: Map<String, String>, padding: PaddingValues, onBack: () -> Unit, onOpenActivity: (Long) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val matchStore = remember(context) { StatementMatchDecisionStore(context) }
    val moveStore = remember(context) { TransferReconciliationStore(context) }
    val clashReader = remember(context) { FingerprintConflictReviewReader(context) }
    val revision by LedgerUpdateBus.state.collectAsState()
    var matches by remember(year) { mutableStateOf<StatementMatchDecisionStore.Snapshot?>(null) }
    var moves by remember(year) { mutableStateOf<TransferReconciliationStore.Snapshot?>(null) }
    var clashes by remember(year) { mutableStateOf<List<FingerprintConflictReviewItem>>(emptyList()) }
    var older by remember(year) { mutableStateOf<Long?>(null) }
    var ready by remember(year) { mutableStateOf(false) }
    var failed by remember(year) { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var problem by remember { mutableStateOf<Int?>(null) }
    var attempt by remember { mutableIntStateOf(0) }
    LaunchedEffect(year, attempt, revision.revision) {
        failed = false
        suspend fun <T> load(read: () -> T): T? = try { withContext(Dispatchers.IO) { read() } }
            catch (e: CancellationException) { throw e } catch (_: Exception) { failed = true; null }
        matches = load { matchStore.read(year) }
        moves = load { moveStore.read(year) }
        load { clashReader.readPage(year) }.let { clashes = it?.items.orEmpty(); older = it?.nextBeforeId }
        ready = true
    }
    fun answer(question: TwinQuestion, same: Boolean?, checked: Boolean) {
        if (busy) return
        busy = true; problem = null
        scope.launch {
            try {
                problem = withContext(Dispatchers.IO) {
                    if (question.fromTransfers) when (moveStore.decide(year, question.key, moves?.decisions?.get(question.key),
                        same?.let { if (it) TransferDecisionPolicy.Decision.CONFIRMED else TransferDecisionPolicy.Decision.NOT_SAME }, checked)) {
                        TransferDecisionPolicy.Result.SAVED -> null
                        TransferDecisionPolicy.Result.STALE -> R.string.stm_twin_changed
                        TransferDecisionPolicy.Result.CONFLICT -> R.string.stm_twin_used
                        TransferDecisionPolicy.Result.ACCOUNT_CHECK_REQUIRED -> R.string.stm_twin_check_first
                    } else when (matchStore.decide(year, question.key, if (question.move) StatementMatchDecisionStore.Kind.TRANSFER else StatementMatchDecisionStore.Kind.SAME_MOVEMENT,
                        matches?.decisions?.get(question.key), same?.let { if (it) StatementMatchDecisionStore.Decision.CONFIRMED else StatementMatchDecisionStore.Decision.NOT_SAME }, checked)) {
                        StatementMatchDecisionStore.Result.SAVED -> null
                        StatementMatchDecisionStore.Result.STALE -> R.string.stm_twin_changed
                        StatementMatchDecisionStore.Result.CONFLICT -> R.string.stm_twin_used
                        StatementMatchDecisionStore.Result.ACCOUNT_CHECK_REQUIRED -> R.string.stm_twin_check_first
                    }
                }
                attempt++
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) { problem = R.string.stm_twin_not_saved }
            finally { busy = false }
        }
    }
    StatementTwinsContent(year, accounts, if (ready) twinQuestions(matches, moves) else null, matches, moves, clashes, failed, busy, problem?.let { stringResource(it) },
        padding, onBack, onOpenActivity, { attempt++ }, older?.let { before -> {
            scope.launch {
                try { withContext(Dispatchers.IO) { clashReader.readPage(year, before) }.let { clashes = (clashes + it.items).distinctBy { each -> each.conflictId }; older = it.nextBeforeId } }
                catch (e: CancellationException) { throw e } catch (_: Exception) { failed = true }
            }
        } }, ::answer)
}

@Composable
internal fun StatementTwinsContent(year: Int, accounts: Map<String, String>, questions: List<TwinQuestion>?, matches: StatementMatchDecisionStore.Snapshot?,
    moves: TransferReconciliationStore.Snapshot?, clashes: List<FingerprintConflictReviewItem>, failed: Boolean, busy: Boolean, problem: String?,
    padding: PaddingValues, onBack: () -> Unit, onOpenActivity: (Long) -> Unit, onRetry: () -> Unit, onOlder: (() -> Unit)?, onAnswer: (TwinQuestion, Boolean?, Boolean) -> Unit) {
    val hidden by balanceMaskState()
    val waiting = questions.orEmpty().filter { it.answer == null }
    var skipped by remember(year) { mutableIntStateOf(0) }
    val now = waiting.getOrNull(skipped.coerceAtMost(waiting.lastIndex).coerceAtLeast(0))
    var checked by remember(now?.key) { mutableStateOf(false) }
    val money: @Composable (Seen) -> String = { if (hidden) PLAN_MASK else seenMoney(it) }
    WavePage(stringResource(if (now?.move == true) R.string.stm_move_title else R.string.stm_twins),
        if (now == null) PlanPageHead("$year", if (questions == null) stringResource(R.string.stm_checking) else stringResource(R.string.stm_no_twins), stringResource(R.string.stm_no_twins_line))
        else PlanPageHead(stringResource(R.string.stm_twin_of, waiting.indexOf(now) + 1, waiting.size), stringResource(if (now.move) R.string.stm_move_head else R.string.stm_pacha),
            stringResource(if (now.move) R.string.stm_move_line else R.string.stm_pacha_line)),
        padding, onBack, now?.let { stringResource(if (it.move) R.string.stm_move_yes else R.string.stm_same_payment) }, { now?.let { onAnswer(it, true, checked) } }, "statement-match-review",
        actionEnabled = now != null && !busy && !now.blocked && (!now.needsCheck || checked), barActions = { HideAmountsButton() },
        other = now?.let { stringResource(R.string.stm_two_different) to { if (!busy) onAnswer(it, false, false) } },
        scene = now?.let { { TwinShillings(seenSource(it.first) to money(it.first), seenSource(it.second) to money(it.second)) } }) {
        if (problem != null) item(key = "problem") { ProfileHint(problem, Icons.Rounded.PriorityHigh) }
        if (failed) item(key = "failed") {
            SoftCard { WarnMark(); CardWords(stringResource(R.string.stm_twins_failed), stringResource(R.string.stm_twins_failed_line)); TextButton(onRetry) { Text(stringResource(R.string.stm_try_again)) } }
        }
        if (questions == null) item(key = "loading") { CircularProgressIndicator() }
        if (now != null) {
            item(key = "two") { Column { now.rows.forEach { SeenRow(it, accounts, money(it), onOpenActivity) } } }
            item(key = "why") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    PlanPageHeading(stringResource(R.string.stm_why))
                    if (now.sameCode) TickLine(stringResource(R.string.stm_why_code))
                    TickLine(stringResource(if (now.move) R.string.stm_why_opposite else R.string.stm_why_amount))
                    if (now.named) TickLine(stringResource(R.string.stm_why_named))
                }
            }
            if (now.needsCheck && !now.blocked) item(key = "check") {
                ProfileRows(ProfileItem(null, stringResource(R.string.stm_twin_mine), stringResource(R.string.stm_twin_mine_line), checked = checked, enabled = !busy, onToggle = { checked = it }))
            }
            if (now.blocked) item(key = "blocked") { ProfileHint(stringResource(R.string.stm_twin_used), Icons.Rounded.PriorityHigh) }
            item(key = "answer-only") { QuietText(stringResource(R.string.stm_answer_only)) }
            if (waiting.size > 1) item(key = "later") { TextButton({ skipped = (waiting.indexOf(now) + 1) % waiting.size }) { Text(stringResource(R.string.stm_twin_later)) } }
        }
        if (matches?.missingOwnershipConsent == true) item(key = "consent") {
            SoftCard { Column { Text(stringResource(R.string.stm_twin_consent), style = MaterialTheme.typography.titleSmall); TransferOwnershipConsentAction() } }
        }
        val done = questions.orEmpty().filter { it.answer != null }
        if (done.isNotEmpty()) {
            item(key = "done") { PlanPageHeading(stringResource(R.string.stm_answered)) }
            items(done, key = { "done:${it.fromTransfers}:${it.key}" }) { each ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CardWords(money(each.first), stringResource(R.string.stm_date_group, planDate(each.first.occurredAt, "d MMM yyyy"),
                        stringResource(if (each.answer == false) R.string.stm_two_different else if (each.move) R.string.stm_move_yes else R.string.stm_same_payment)))
                    TextButton({ onAnswer(each, null, false) }, enabled = !busy) { Text(stringResource(R.string.stm_undo)) }
                }
            }
        }
        // Weaker hints. Each says what was seen and leaves the deciding to the person.
        val hints = matches?.possibleTransfers.orEmpty().map { R.string.stm_hint_move to listOf(it.outgoing, it.incoming) } +
            matches?.possibleCopies.orEmpty().map { R.string.stm_hint_copy to it.rows } +
            matches?.accountMentions.orEmpty().map { R.string.stm_hint_named to listOf(it.row) } +
            moves?.reconciliation?.unmatchedRoutes.orEmpty().map { R.string.stm_hint_route to listOf(it.row) }
        if (hints.isNotEmpty() || clashes.isNotEmpty()) item(key = "hints") { PlanPageHeading(stringResource(R.string.stm_worth_look)); QuietText(stringResource(R.string.stm_worth_look_line)) }
        items(hints.size) { index ->
            val (why, rows) = hints[index]
            Column { QuietText(stringResource(why)); rows.forEach { SeenRow(it, accounts, money(it), onOpenActivity, code = why != R.string.stm_hint_named) } }
        }
        items(clashes, key = { "clash:${it.conflictId}:${it.existingTransactionId}" }) { clash ->
            ProfileRows(ProfileItem(Icons.Rounded.PriorityHigh, stringResource(R.string.stm_clash, clash.transactionCode),
                if (hidden) stringResource(R.string.stm_clash_hidden) else stringResource(R.string.stm_clash_line, KesMoneyFormat.amount(clash.originalAmountMinor), KesMoneyFormat.amount(clash.incomingAmountMinor)),
                { onOpenActivity(clash.existingTransactionId) }))
        }
        if (onOlder != null) item(key = "older") { SoftButton(stringResource(R.string.stm_older), onClick = onOlder) }
        val unsure = (matches?.review?.ambiguousCount ?: 0) + (moves?.reconciliation?.ambiguousObservationCount ?: 0)
        if (unsure > 0) item(key = "unsure") { QuietText(pluralStringResource(R.plurals.stm_unsure, unsure, unsure)) }
        if ((matches?.excludedBankSourceCount ?: 0) > 0) item(key = "left-out") { QuietText(stringResource(R.string.stm_twins_left_out)) }
        if (questions != null) item(key = "limits") { QuietText(stringResource(R.string.stm_twins_limits)) }
    }
}

@Composable
internal fun TickLine(text: String) = Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
    Icon(Icons.Rounded.Check, null, Modifier.size(20.dp), tint = planGood())
    Text(text, Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.bodyLarge)
}

@Composable
private fun seenSource(row: Seen): String = stringResource(when (row.source) {
    StatementEvidenceCorrelationPolicy.Source.ACTIVITY -> R.string.stm_from_message
    StatementEvidenceCorrelationPolicy.Source.MPESA_STATEMENT -> R.string.stm_from_mpesa
    StatementEvidenceCorrelationPolicy.Source.BANK_STATEMENT -> R.string.stm_from_bank
})

private fun seenMoney(row: Seen): String = abs(row.movementMinor).let {
    if (row.currency.equals("KES", true)) KesMoneyFormat.amount(it) else "${row.currency.uppercase()} ${KesMoneyFormat.number(it)}"
}

/** Statements do not all print a time, so only a message shows one. */
@Composable
private fun SeenRow(row: Seen, accounts: Map<String, String>, amount: String, onOpenActivity: (Long) -> Unit, code: Boolean = true) {
    val message = row.source == StatementEvidenceCorrelationPolicy.Source.ACTIVITY
    val id = if (message) row.id.removePrefix("activity:").toLongOrNull()?.takeIf { it > 0L } else null
    val place = stringResource(if (row.movementMinor < 0L) R.string.stm_out_of_account else R.string.stm_into_account, amount, shortAccountName(accounts[row.accountId].orEmpty()))
    val printed = row.reference?.takeIf { code && it.isNotBlank() }?.let { stringResource(R.string.stm_with_code, it) }.orEmpty()
    ProfileRows(ProfileItem(null, place, stringResource(R.string.stm_date_group, seenSource(row), planDate(row.occurredAt, if (message) "d MMM yyyy, h:mm a" else "d MMM yyyy")) + printed,
        id?.let { { onOpenActivity(it) } }))
}
