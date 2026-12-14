package com.kedevjimmy.pesatrack.ui.screens

import com.kedevjimmy.pesatrack.ui.theme.sageAppBackground
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CompareArrows
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kedevjimmy.pesatrack.data.local.LedgerUpdateBus
import com.kedevjimmy.pesatrack.data.local.StatementMatchDecisionStore
import com.kedevjimmy.pesatrack.data.local.FingerprintConflictReviewItem
import com.kedevjimmy.pesatrack.data.local.FingerprintConflictReviewReader
import com.kedevjimmy.pesatrack.domain.statements.StatementEvidenceCorrelationPolicy
import com.kedevjimmy.pesatrack.domain.statements.StatementMatchReviewPolicy
import com.kedevjimmy.pesatrack.domain.statements.CrossSourceTotalsPreviewPolicy
import com.kedevjimmy.pesatrack.domain.statements.StatementReconciliationPreviewPolicy
import com.kedevjimmy.pesatrack.domain.statements.StatementUnifiedOverviewPolicy
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch
import java.util.Locale

@Composable
internal fun StatementMatchReviewPage(year: Int, labels: Map<String, String>,
                                      onOpenActivity: (Long) -> Unit = {}, onBack: () -> Unit) {
    val context = LocalContext.current
    val store = remember(context) { StatementMatchDecisionStore(context) }
    val conflictReader = remember(context) { FingerprintConflictReviewReader(context) }
    val scope = rememberCoroutineScope()
    var snapshot by remember(year) { mutableStateOf<StatementMatchDecisionStore.Snapshot?>(null) }
    var failed by remember(year) { mutableStateOf(false) }
    var conflicts by remember(year) { mutableStateOf<List<FingerprintConflictReviewItem>>(emptyList()) }
    var nextConflictId by remember(year) { mutableStateOf<Long?>(null) }
    var conflictLoading by remember(year) { mutableStateOf(false) }
    var conflictPageAttempt by remember(year) { mutableIntStateOf(0) }
    var conflictFailed by remember(year) { mutableStateOf(false) }
    var attempt by remember(year) { mutableIntStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    var actionError by remember { mutableStateOf<String?>(null) }
    val ledgerRevision by LedgerUpdateBus.state.collectAsState()
    LaunchedEffect(year, attempt, ledgerRevision.revision) {
        failed = false
        snapshot = null
        try {
            snapshot = withContext(Dispatchers.IO) { store.read(year) }
        } catch (e: CancellationException) { throw e }
        catch (_: Exception) { failed = true }
    }
    LaunchedEffect(year, attempt, ledgerRevision.revision) {
        conflictFailed = false
        conflicts = emptyList()
        nextConflictId = null
        conflictPageAttempt = 0
        try {
            val page = withContext(Dispatchers.IO) { conflictReader.readPage(year) }
            conflicts = page.items
            nextConflictId = page.nextBeforeId
        } catch (e: CancellationException) { throw e }
        catch (_: Exception) { conflictFailed = true }
    }
    LaunchedEffect(year, conflictPageAttempt) {
        if (conflictPageAttempt == 0) return@LaunchedEffect
        val cursor = nextConflictId ?: return@LaunchedEffect
        conflictLoading = true
        try {
            val page = withContext(Dispatchers.IO) { conflictReader.readPage(year, cursor) }
            conflicts = (conflicts + page.items).distinctBy { it.conflictId }
            nextConflictId = page.nextBeforeId
        } catch (e: CancellationException) { throw e }
        catch (_: Exception) { conflictFailed = true }
        finally { conflictLoading = false }
    }
    StatementMatchReviewContent(year, labels, snapshot?.review, failed, onBack, { attempt++ },
        snapshot = snapshot, busy = busy, actionError = actionError, onOpenActivity = onOpenActivity,
        conflicts = conflicts, conflictFailed = conflictFailed, conflictHasMore = nextConflictId != null,
        conflictLoading = conflictLoading, onLoadOlderConflicts = { if (!conflictLoading) conflictPageAttempt++ }) { candidate, expected, decision, attested ->
        if (!busy) {
            busy = true; actionError = null
            scope.launch {
                try {
                    when (withContext(Dispatchers.IO) { store.decide(year, candidate.hash, candidate.kind, expected, decision, attested) }) {
                        StatementMatchDecisionStore.Result.SAVED -> Unit
                        StatementMatchDecisionStore.Result.STALE -> actionError = "These records changed. Review the refreshed suggestion."
                        StatementMatchDecisionStore.Result.CONFLICT -> actionError = "One record is already confirmed in another match. Undo that decision first."
                        StatementMatchDecisionStore.Result.ACCOUNT_CHECK_REQUIRED -> actionError = "Check that the original records belong to the accounts shown."
                    }
                    attempt++
                } catch (e: CancellationException) { throw e }
                catch (_: Exception) { actionError = "Could not save your review choice. Try again." }
                finally { busy = false }
            }
        }
    }
}

@Composable
internal fun StatementMatchReviewContent(
    year: Int, labels: Map<String, String>, review: StatementMatchReviewPolicy.Review?,
    failed: Boolean, onBack: () -> Unit, onRetry: () -> Unit,
    snapshot: StatementMatchDecisionStore.Snapshot? = null, busy: Boolean = false,
    actionError: String? = null,
    onOpenActivity: (Long) -> Unit = {},
    conflicts: List<FingerprintConflictReviewItem> = emptyList(),
    conflictFailed: Boolean = false,
    conflictHasMore: Boolean = false, conflictLoading: Boolean = false,
    onLoadOlderConflicts: () -> Unit = {},
    onDecision: (StatementMatchDecisionStore.Candidate, StatementMatchDecisionStore.Decision?, StatementMatchDecisionStore.Decision?, Boolean) -> Unit = { _, _, _, _ -> }
) {
    val p = homeReferenceColors()
    var confirming by remember { mutableStateOf<StatementMatchDecisionStore.Candidate?>(null) }
    confirming?.let { candidate ->
        var accountChecked by remember(candidate.hash) { mutableStateOf(false) }
        AlertDialog(onDismissRequest = { confirming = null },
            title = { Text("Confirm this match?") },
            text = { Column {
                Text("This saves your review choice. It does not yet change Activity, balances, categories or report totals.")
                if (candidate.needsAccountAttestation) {
                    Spacer(Modifier.height(12.dp))
                    Text("Older messages and M-Pesa statements may not identify their original account number. Check the originals in Activity or Statements first.")
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = accountChecked, onCheckedChange = { accountChecked = it })
                        Text("I checked that these records belong to the accounts shown.")
                    }
                }
            } },
            confirmButton = { TextButton(enabled = !candidate.needsAccountAttestation || accountChecked,
                onClick = { confirming = null; onDecision(candidate, null, StatementMatchDecisionStore.Decision.CONFIRMED, accountChecked) }) { Text("Confirm match") } },
            dismissButton = { TextButton(onClick = { confirming = null }) { Text("Cancel") } })
    }
    LazyColumn(Modifier.fillMaxSize().sageAppBackground(p.canvas).testTag("statement-match-review"),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") }
                Column {
                    Text("Review possible matches", style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold, color = p.ink)
                    Text("Statements and messages · $year", color = p.muted,
                        style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
        item {
            StatementInsightCard {
                Text("Your records stay unchanged", color = p.ink, fontWeight = FontWeight.SemiBold)
                Text("Review these suggestions before confirming. Your choices do not yet change Activity, balances, categories or report totals.",
                    color = p.muted, style = MaterialTheme.typography.bodyMedium)
                Text("Only confirmed accounts are compared. Statements used in suggestions must be verified; limited statements are not included.",
                    color = p.muted, style = MaterialTheme.typography.bodySmall)
                Text("Older messages and M-Pesa statements may not identify your account number. Check the originals in Activity or Statements.",
                    color = p.muted, style = MaterialTheme.typography.bodySmall)
            }
        }
        snapshot?.sharedAccounting?.let { comparison ->
            item {
                StatementInsightCard {
                    Text("Activity and Statements · separate totals", fontWeight = FontWeight.SemiBold, color = p.ink)
                    Text("Activity categorizes money earned and spent. Statements count gross account cash legs, including transfers between your own accounts.",
                        style = MaterialTheme.typography.bodySmall, color = p.muted)
                    Text("Activity money in: ${comparison.activityIncomeMinor?.let { matchReviewMoney(it, "KES") } ?: "Unavailable"}")
                    Text("Activity spending: ${comparison.activitySpendingMinor?.let { matchReviewMoney(it, "KES") } ?: "Unavailable"}")
                    Text("Verified statement cash in: ${comparison.statementGrossInMinor?.let { matchReviewMoney(it, "KES") } ?: "Withheld / unavailable"}")
                    Text("Verified statement cash out: ${comparison.statementGrossOutMinor?.let { matchReviewMoney(it, "KES") } ?: "Withheld / unavailable"}")
                    Text("These totals cover different scopes and cannot be subtracted or added to produce a reconciled balance.",
                        style = MaterialTheme.typography.bodySmall, color = p.muted)
                }
            }
        }
        snapshot?.reconciliationPreview?.let { proposal ->
            item {
                StatementInsightCard {
                    Text("Reconciliation preview · not applied", fontWeight = FontWeight.SemiBold, color = p.ink)
                    Text("${proposal.confirmedCopies} reviewed possible copies · ${proposal.confirmedTransfers} reviewed possible transfers")
                    Text("${proposal.pendingSuggestions} awaiting a decision · ${proposal.unresolvedEvidenceCount} ambiguous records")
                    Text("Confirm, reject or undo to change this preview only. No transaction, balance or report total is changed.",
                        style = MaterialTheme.typography.bodySmall, color = p.muted)
                }
            }
        }
        snapshot?.sharedAccounting?.let { projection ->
            if (projection.confirmedInternalTransfers > 0 || projection.confirmedSameLegGroups > 0) item {
                StatementInsightCard {
                    Text("Shared accounting view · review only", fontWeight = FontWeight.SemiBold, color = p.ink)
                    Text("${projection.confirmedUniqueCashLegs} distinct cash legs in confirmed groups.")
                    Text("${projection.confirmedSameLegGroups} reviewed same-leg groups · ${projection.confirmedInternalTransfers} reviewed own-account transfers")
                    Text("Internal-transfer preview: ${matchReviewMoney(projection.reviewedInternalTransfersMinor, "KES")}")
                    Text("Internal transfers contribute no new income or external spending. This projection does not yet change Home, Activity, Statements or Reports totals.",
                        style = MaterialTheme.typography.bodySmall, color = p.muted)
                }
            }
        }
        if (actionError != null) item { Text(actionError, color = MaterialTheme.colorScheme.error) }
        if (conflictFailed) item {
            StatementInsightCard {
                Text("Could not read conflicting evidence. Try again; your records are unchanged.")
                TextButton(onClick = onRetry) { Text("Retry") }
            }
        }
        if (conflicts.isNotEmpty()) item {
            Text("Conflicting transaction evidence", color = p.ink,
                style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text("The same code has contradictory details. These observations remain separate and have not changed totals.",
                color = p.muted, style = MaterialTheme.typography.bodySmall)
        }
        items(conflicts) { conflict ->
            FingerprintConflictReviewCard(conflict, onOpenActivity)
        }
        if (conflictHasMore) item {
            TextButton(onClick = onLoadOlderConflicts, enabled = !conflictLoading,
                modifier = Modifier.testTag("load-older-fingerprint-conflicts")) {
                Text(if (conflictLoading) "Loading older conflicts…" else "Load older conflicts")
            }
        }
        if ((snapshot?.excludedBankSourceCount ?: 0) > 0) item {
            StatementInsightCard {
                Text("Some bank statements were not compared", color = p.ink, fontWeight = FontWeight.SemiBold)
                Text("The current account number could not be matched to the number checked at import. Your saved records are unchanged.",
                    color = p.muted, style = MaterialTheme.typography.bodyMedium)
            }
        }
        if (snapshot?.missingOwnershipConsent == true) item {
            StatementInsightCard {
                Text("Confirm which accounts are yours", fontWeight = FontWeight.SemiBold, color = p.ink)
                Text("Account ownership must be confirmed before saving a match decision.", color = p.muted)
                TransferOwnershipConsentAction()
            }
        }
        if (failed) item {
            StatementInsightCard {
                Text("Could not check matches", color = p.ink, fontWeight = FontWeight.SemiBold)
                Text("Try again or choose a different year in Statements. Your saved records are unchanged.", color = p.muted)
                TextButton(onClick = onRetry) { Text("Try again") }
            }
        } else if (review == null) item {
            Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
                Spacer(Modifier.width(12.dp))
                Text("Checking saved evidence…", color = p.muted)
            }
        } else {
            if (review.transfers.isEmpty() && review.sameMovements.isEmpty()) item {
                StatementInsightCard {
                    Text("No strong matches found", color = p.ink, fontWeight = FontWeight.SemiBold)
                    Text("Some movements may have different references or missing evidence. This does not mean they are unrelated.",
                        color = p.muted, style = MaterialTheme.typography.bodyMedium)
                }
            }
            if (review.ambiguousCount > 0) item {
                StatementInsightCard {
                    Text("More evidence needed", color = p.ink, fontWeight = FontWeight.SemiBold)
                    Text("${review.ambiguousCount} records have conflicting or multiple possible matches. They have not been linked.",
                        color = p.muted, style = MaterialTheme.typography.bodyMedium)
                }
            }
            if (review.transfers.isNotEmpty()) item {
                Text("Possible transfers between your accounts", color = p.ink,
                    style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
            items(review.transfers) { transfer ->
                val outgoing = transfer.outgoing.first()
                val incoming = transfer.incoming.first()
                StatementInsightCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.CompareArrows, null, tint = p.purple)
                        Spacer(Modifier.width(10.dp))
                        Text(matchReviewMoney(-outgoing.movementMinor, outgoing.currency), color = p.ink,
                            style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    }
                    Text("${labels[outgoing.accountId] ?: "Account"} → ${labels[incoming.accountId] ?: "Account"}",
                        color = p.ink, fontWeight = FontWeight.SemiBold)
                    Text("Same reference and amount; money out on one account and in on the other.",
                        color = p.muted, style = MaterialTheme.typography.bodySmall)
                    MatchEvidenceLines(transfer.outgoing + transfer.incoming, labels, onOpenActivity = onOpenActivity)
                    MatchDecisionActions(snapshot, StatementMatchDecisionStore.Kind.TRANSFER,
                        transfer.outgoing + transfer.incoming, busy, onConfirm = { confirming = it }, onDecision = onDecision)
                }
            }
            if (review.sameMovements.isNotEmpty()) item {
                Text("Possible copies of one movement", color = p.ink,
                    style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
            items(review.sameMovements) { rows ->
                val row = rows.first()
                StatementInsightCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Link, null, tint = p.purple)
                        Spacer(Modifier.width(10.dp))
                        Text(matchReviewMoney(kotlin.math.abs(row.movementMinor), row.currency), color = p.ink,
                            style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    }
                    Text(labels[row.accountId] ?: "Account", color = p.ink, fontWeight = FontWeight.SemiBold)
                    Text("Same reference, account, direction and amount across these records.",
                        color = p.muted, style = MaterialTheme.typography.bodySmall)
                    MatchEvidenceLines(rows, labels, onOpenActivity = onOpenActivity)
                    MatchDecisionActions(snapshot, StatementMatchDecisionStore.Kind.SAME_MOVEMENT,
                        rows, busy, onConfirm = { confirming = it }, onDecision = onDecision)
                }
            }
            val possibleTransfers = snapshot?.possibleTransfers.orEmpty()
            if (possibleTransfers.isNotEmpty()) item {
                Text("Other movements to check", color = p.ink,
                    style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text("These are weaker suggestions and may be unrelated. Check the originals before deciding.",
                    color = p.muted, style = MaterialTheme.typography.bodyMedium)
            }
            items(possibleTransfers) { possible ->
                StatementInsightCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.CompareArrows, null, tint = p.purple)
                        Spacer(Modifier.width(10.dp))
                        Text(matchReviewMoney(-possible.outgoing.movementMinor, possible.outgoing.currency),
                            color = p.ink, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    }
                    Text("${labels[possible.outgoing.accountId] ?: "Account"} → ${labels[possible.incoming.accountId] ?: "Account"}",
                        color = p.ink, fontWeight = FontWeight.SemiBold)
                    Text("Same amount and nearby dates. This alone does not prove a transfer.",
                        color = p.muted, style = MaterialTheme.typography.bodySmall)
                    MatchEvidenceLines(listOf(possible.outgoing, possible.incoming), labels, onOpenActivity = onOpenActivity)
                }
            }
            val possibleCopies = snapshot?.possibleCopies.orEmpty()
            if (possibleCopies.isNotEmpty()) item {
                Text("Other possible copies to check", color = p.ink,
                    style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text("These records are currently assigned to the same account and have the same amount and nearby dates. Check that the originals belong to this account; they may still be separate movements.",
                    color = p.muted, style = MaterialTheme.typography.bodyMedium)
            }
            items(possibleCopies) { possible ->
                val row = possible.rows.first()
                StatementInsightCard {
                    Text(matchReviewMoney(kotlin.math.abs(row.movementMinor), row.currency),
                        color = p.ink, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Text(labels[row.accountId] ?: "Account", color = p.ink, fontWeight = FontWeight.SemiBold)
                    Text("Separate records, same direction. Check the originals before deciding.",
                        color = p.muted, style = MaterialTheme.typography.bodySmall)
                    MatchEvidenceLines(possible.rows, labels, onOpenActivity = onOpenActivity)
                }
            }
            val mentions = snapshot?.accountMentions.orEmpty()
            if (mentions.isNotEmpty()) item {
                Text("Account mentions to check", color = p.ink,
                    style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text("A statement includes another saved account number. Check the original before drawing a conclusion.",
                    color = p.muted, style = MaterialTheme.typography.bodyMedium)
            }
            items(mentions) { hint ->
                StatementInsightCard {
                    Text(matchReviewMoney(kotlin.math.abs(hint.row.movementMinor), hint.row.currency),
                        color = p.ink, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Text("Mentions ${labels[hint.mentionedAccountId] ?: "another account"}",
                        color = p.ink, fontWeight = FontWeight.SemiBold)
                    Text("A number alone does not identify the recipient or prove a transfer.",
                        color = p.muted, style = MaterialTheme.typography.bodySmall)
                    MatchEvidenceLines(listOf(hint.row), labels, includeReferences = false)
                }
            }
        }
    }
}

@Composable
private fun MatchDecisionActions(
    snapshot: StatementMatchDecisionStore.Snapshot?, kind: StatementMatchDecisionStore.Kind,
    rows: List<StatementEvidenceCorrelationPolicy.Observation>, busy: Boolean,
    onConfirm: (StatementMatchDecisionStore.Candidate) -> Unit,
    onDecision: (StatementMatchDecisionStore.Candidate, StatementMatchDecisionStore.Decision?, StatementMatchDecisionStore.Decision?, Boolean) -> Unit
) {
    val ids = rows.map { it.id }.toSet()
    val candidate = snapshot?.candidates?.singleOrNull { it.kind == kind && it.rows.map { row -> row.id }.toSet() == ids }
        ?: return
    if (candidate.needsAccountAttestation) Text("Check the original message or M-Pesa statement belongs to the account shown.",
        color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
    when (snapshot.decisions[candidate.hash]) {
        StatementMatchDecisionStore.Decision.CONFIRMED -> {
            Text("You confirmed this match", fontWeight = FontWeight.SemiBold)
            TextButton(enabled = !busy, onClick = { onDecision(candidate, StatementMatchDecisionStore.Decision.CONFIRMED, null, false) }) { Text("Undo") }
        }
        StatementMatchDecisionStore.Decision.NOT_SAME -> {
            Text("You marked these as different", fontWeight = FontWeight.SemiBold)
            TextButton(enabled = !busy, onClick = { onDecision(candidate, StatementMatchDecisionStore.Decision.NOT_SAME, null, false) }) { Text("Undo") }
        }
        null -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(enabled = !busy, onClick = { onConfirm(candidate) }) { Text("Confirm") }
            OutlinedButton(enabled = !busy, onClick = { onDecision(candidate, null, StatementMatchDecisionStore.Decision.NOT_SAME, false) }) { Text("Not the same") }
        }
    }
}

private fun matchReviewMoney(minor: Long, currency: String): String {
    val code = currency.uppercase(Locale.ROOT)
    if (code == "KES") return com.kedevjimmy.pesatrack.domain.model.KesMoneyFormat.amount(minor)
    val number = com.kedevjimmy.pesatrack.domain.model.KesMoneyFormat.number(minor)
    val minus = com.kedevjimmy.pesatrack.domain.model.KesMoneyFormat.MINUS
    return if (minor < 0L) "$minus$code " + number.removePrefix(minus) else "$code $number"
}

@Composable
private fun MatchEvidenceLines(rows: List<StatementEvidenceCorrelationPolicy.Observation>, labels: Map<String, String>,
                               includeReferences: Boolean = true, onOpenActivity: (Long) -> Unit = {}) {
    val p = homeReferenceColors()
    fun activityId(row: StatementEvidenceCorrelationPolicy.Observation): Long? =
        if (row.source == StatementEvidenceCorrelationPolicy.Source.ACTIVITY && row.id.startsWith("activity:"))
            row.id.removePrefix("activity:").toLongOrNull()?.takeIf { it > 0L } else null
    val activityCount = rows.count { activityId(it) != null }
    var activityNumber = 0
    rows.forEach { row ->
        val source = when (row.source) {
            StatementEvidenceCorrelationPolicy.Source.ACTIVITY -> "Activity message"
            StatementEvidenceCorrelationPolicy.Source.MPESA_STATEMENT -> "M-Pesa statement"
            StatementEvidenceCorrelationPolicy.Source.BANK_STATEMENT -> "Bank statement"
        }
        val direction = if (row.movementMinor < 0) "Money out" else "Money in"
        val reference = row.reference?.takeIf { includeReferences && it.isNotBlank() }?.let { " · Ref $it" }.orEmpty()
        Text("$source · ${labels[row.accountId] ?: "Account"} · $direction · ${statementDate(row.occurredAt)}$reference", color = p.muted,
            style = MaterialTheme.typography.bodySmall)
        val id = activityId(row)
        if (id != null) {
            activityNumber++
            val label = if (activityCount > 1) "Open Activity record $activityNumber" else "Open Activity record"
            TextButton(onClick = { onOpenActivity(id) }) { Text(label) }
        }
    }
}
