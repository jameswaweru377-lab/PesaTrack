package com.kedevjimmy.pesatrack.ui.screens

import android.content.Context
import com.kedevjimmy.pesatrack.data.local.verifiedPayee
import com.kedevjimmy.pesatrack.domain.ingestion.FinancialSmsSenderPolicy
import com.kedevjimmy.pesatrack.ingestion.cameFromMessage
import com.kedevjimmy.pesatrack.ingestion.readAll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import com.kedevjimmy.pesatrack.R
import com.kedevjimmy.pesatrack.data.local.AccountStore
import com.kedevjimmy.pesatrack.data.local.CategoryKind
import com.kedevjimmy.pesatrack.data.local.CategoryStore
import com.kedevjimmy.pesatrack.data.local.EverydayMoneyStore
import com.kedevjimmy.pesatrack.data.local.PersonalReceivableStore
import com.kedevjimmy.pesatrack.data.local.LedgerUpdateBus
import com.kedevjimmy.pesatrack.data.local.OwnedTransferReviewStore
import com.kedevjimmy.pesatrack.data.local.PesaCategory
import com.kedevjimmy.pesatrack.data.local.ReceivablePerson
import com.kedevjimmy.pesatrack.data.local.PersonalLearningStore
import com.kedevjimmy.pesatrack.data.local.RememberCategoryRepository
import com.kedevjimmy.pesatrack.data.local.ReviewGroup
import com.kedevjimmy.pesatrack.data.local.StoredTransaction
import com.kedevjimmy.pesatrack.data.local.TransactionStore
import com.kedevjimmy.pesatrack.data.local.isUnansweredGap
import com.kedevjimmy.pesatrack.domain.model.MoneyDirection
import com.kedevjimmy.pesatrack.domain.model.MpesaTransactionType
import com.kedevjimmy.pesatrack.domain.model.TransactionCategory
import com.kedevjimmy.pesatrack.domain.model.UserFacingError
import com.kedevjimmy.pesatrack.ingestion.TransactionMessageEvidence
import com.kedevjimmy.pesatrack.ingestion.TransactionMessageEvidenceReader
import com.kedevjimmy.pesatrack.ui.theme.PesaDesignTokens
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Groups waiting for an answer; [failed] means the list could not be read. */
private data class ReviewQueue(val groups: List<ReviewGroup> = emptyList(), val loaded: Boolean = false,
    val failed: Boolean = false)

/** The transaction shown for the current group, with what the answers need to know about it. */
private val accountPaid = Regex("""for\s+account\s+([A-Z0-9]{3,32})""", RegexOption.IGNORE_CASE)

private data class ReviewItem(val transaction: StoredTransaction, val suggestedCategoryId: String?,
    val confirmedTransfer: Boolean, val accountName: String?)

/** Waiting for "only this one" or "remember for matches" on a spending category. */
private data class PendingMemory(val item: StoredTransaction, val categoryId: String,
    val preview: RememberCategoryRepository.MatchingPreview)

/**
 * Review, one question at a time (approved v2 brief, page 4). Every answer uses an existing save
 * step: categories and learning go through [TransactionCategoryDecisions] and the same memory
 * dialog as Transaction Details; "My own money" uses the existing own-transfer correction.
 * "Not sure, ask me later" saves nothing.
 */
@Composable
fun ReviewQuestionScreen(
    scaffoldPadding: PaddingValues,
    onBack: () -> Unit,
    onTransactionClick: (Long) -> Unit,
    onOtherChecks: () -> Unit,
    readMessages: (Context, StoredTransaction) -> List<TransactionMessageEvidence> =
        { from, payment -> TransactionMessageEvidenceReader(from).readAll(payment) },
    startKey: String? = null
) {
    val context = LocalContext.current
    val store = remember { TransactionStore.get(context) }
    val ledger by LedgerUpdateBus.state.collectAsState()
    var reload by remember { mutableIntStateOf(0) }
    var queue by remember { mutableStateOf(ReviewQueue()) }
    var skipped by remember { mutableStateOf(emptySet<String>()) }
    var answered by remember { mutableIntStateOf(0) }
    var item by remember { mutableStateOf<ReviewItem?>(null) }

    LaunchedEffect(ledger.revision, reload) {
        queue = try {
            ReviewQueue(withContext(Dispatchers.IO) {
                store.reviewQuestions()
            }, loaded = true)
        } catch (cancelled: CancellationException) { throw cancelled
        } catch (_: Exception) { ReviewQueue(loaded = true, failed = true) }
    }
    // The name tapped on the list is asked about first.
    val group = queue.groups.firstOrNull { it.key == startKey && it.key !in skipped } ?: nextReviewGroup(queue.groups, skipped)
    LaunchedEffect(group?.representativeTransactionId, ledger.revision, reload) {
        val id = group?.representativeTransactionId
        if (item?.transaction?.id != id) item = null
        if (id == null) return@LaunchedEffect
        item = try { withContext(Dispatchers.IO) { loadReviewItem(context, store, id) } }
        catch (cancelled: CancellationException) { throw cancelled }
        catch (_: Exception) { null }
    }
    // The question shows at once. Reading the inbox can take a while, so it is tied to the
    // payment alone: a ledger change must not start it again.
    var found by remember { mutableStateOf<Pair<Long, List<TransactionMessageEvidence>>?>(null) }
    LaunchedEffect(item?.transaction?.id) {
        val shown = item?.transaction ?: return@LaunchedEffect
        found = shown.id to try { withContext(Dispatchers.IO) { readMessages(context, shown) } }
        catch (cancelled: CancellationException) { throw cancelled }
        catch (_: Exception) { emptyList() }
    }
    val progress = if (queue.loaded && !queue.failed && group != null)
        reviewProgress(answered, queue.groups, skipped) else null

    Column(Modifier.fillMaxSize().padding(scaffoldPadding)
        .padding(horizontal = PesaDesignTokens.screenHorizontalPadding)
        .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(PesaDesignTokens.compactGap)) {
        ReviewTopBar(progress, onBack)
        progress?.let { ReviewProgressSegments(it) }
        val current = item
        when {
            !queue.loaded -> ReviewLoading()
            queue.failed -> ReviewLoadFailed { reload++ }
            group == null -> ReviewAllDone(skipped.size, onAskAgain = { skipped = emptySet() },
                onOtherChecks = onOtherChecks, onBack = onBack)
            current == null || current.transaction.id != group.representativeTransactionId -> ReviewLoading()
            else -> ReviewQuestion(current, found?.takeIf { it.first == current.transaction.id }?.second, group,
                onSaved = { answered++; reload++ },
                onAskLater = { skipped = skipped + group.key },
                onOpenDetails = { onTransactionClick(current.transaction.id) })
        }
    }
}

private fun loadReviewItem(context: Context, store: TransactionStore, id: Long): ReviewItem? {
    val transaction = store.getById(id) ?: return null
    val suggestion = runCatching { PersonalLearningStore.get(context).suggestionFor(transaction) }.getOrNull()
    val confirmed = OwnedTransferReviewStore(context).isConfirmedPair(id)
    val account = AccountStore.get(context).listAccounts().firstOrNull { it.id == transaction.accountId }?.name
    return ReviewItem(transaction, suggestion?.categoryId, confirmed, account)
}

/**
 * Answer state for one transaction. Every save runs off the main thread through the existing
 * write paths, and nothing is written for "ask me later".
 */
private class ReviewAnswerActions(
    private val scope: CoroutineScope,
    private val categoryStore: CategoryStore,
    private val decisions: TransactionCategoryDecisions,
    private val learning: RememberCategoryRepository,
    val transaction: StoredTransaction,
    private val saveError: String,
    private val onSaved: () -> Unit
) {
    var busy by mutableStateOf(false)
    var error by mutableStateOf<String?>(null)
    var pendingMemory by mutableStateOf<PendingMemory?>(null)
    var confirmOwnMoney by mutableStateOf(false)
    var chooserOpen by mutableStateOf(false)
    var repaymentOpen by mutableStateOf(false)
    var notSpending by mutableStateOf<Pair<NotSpendingAnswer, SpentChange>?>(null)
    var lending by mutableStateOf<List<ReceivablePerson>?>(null)

    fun save(work: suspend () -> Unit) {
        if (busy) return
        busy = true; error = null
        scope.launch {
            try { work(); onSaved() }
            catch (cancelled: CancellationException) { throw cancelled }
            catch (failure: Exception) { error = UserFacingError.message(failure, saveError) }
            finally { busy = false }
        }
    }

    fun classify(categoryId: String, direction: MoneyDirection? = null) = save {
        withContext(Dispatchers.IO) { decisions.classifyOnly(transaction, categoryId, direction) }
    }

    /** Same rule as Transaction Details: offer category memory first when it applies. */
    fun chooseCategory(categoryId: String) {
        val canonicalId = categoryStore.canonicalId(categoryId)
        val direction = categoryStore.directionFor(canonicalId, MoneyDirection.EXPENSE)
        if (!offersCategoryMemory(transaction, canonicalId, direction)) { classify(canonicalId); return }
        if (busy) return
        busy = true; error = null
        scope.launch {
            try {
                val preview = withContext(Dispatchers.IO) { learning.matchingPreview(transaction, canonicalId) }
                pendingMemory = PendingMemory(transaction, canonicalId, preview)
            } catch (cancelled: CancellationException) { throw cancelled
            } catch (failure: Exception) { error = UserFacingError.message(failure, saveError)
            } finally { busy = false }
        }
    }

    fun answerMoneyIn(answer: MoneyInAnswer) {
        val categoryId = answer.categoryId
        when {
            categoryId != null -> classify(categoryId, answer.direction)
            answer == MoneyInAnswer.PAYING_ME_BACK -> repaymentOpen = true
            else -> confirmOwnMoney = true
        }
    }

    private fun prepare(work: suspend () -> Unit) {
        if (busy) return
        busy = true; error = null
        scope.launch {
            try { work() }
            catch (cancelled: CancellationException) { throw cancelled }
            catch (failure: Exception) { error = UserFacingError.message(failure, saveError) }
            finally { busy = false }
        }
    }

    fun answerNotSpending(answer: NotSpendingAnswer, store: TransactionStore, context: Context, cannotLend: String) {
        when (answer) {
            NotSpendingAnswer.OWN_MONEY -> confirmOwnMoney = true
            NotSpendingAnswer.LENT -> prepare {
                // The same checks as Transaction Details: one payment holds one split or one loan.
                lending = withContext(Dispatchers.IO) {
                    val records = PersonalReceivableStore(context)
                    check(canMakePersonalDebtLink(transaction) && EverydayMoneyStore(context).allocations(transaction.id).isEmpty() &&
                        records.eventForTransaction(transaction.id) == null) { cannotLend }
                    records.people()
                }
            }
            else -> prepare {
                notSpending = answer to checkNotNull(withContext(Dispatchers.IO) { readSpentChange(store, transaction) })
            }
        }
    }

    fun saveNotSpending(answer: NotSpendingAnswer, remember: Boolean) = save {
        val categoryId = checkNotNull(answer.categoryId)
        withContext(Dispatchers.IO) {
            if (remember) learning.remember(transaction.id, categoryId) else decisions.classifyOnly(transaction, categoryId)
        }
        notSpending = null
    }

    fun onlyThis(pending: PendingMemory) = save {
        withContext(Dispatchers.IO) { decisions.classifyOnly(pending.item, pending.categoryId) }
        pendingMemory = null
    }

    fun rememberBoth(pending: PendingMemory) = save {
        withContext(Dispatchers.IO) { learning.remember(pending.item.id, pending.categoryId) }
        pendingMemory = null
    }

    fun recordRepayment(person: ReceivablePerson, amountMinor: Long, leftover: MoneyInAnswer?) = save {
        withContext(Dispatchers.IO) { decisions.recordReviewRepayment(transaction, person, amountMinor, leftover) }
        repaymentOpen = false
    }

    fun markOwnMoney(fromAccountId: String?) = save {
        val applied = withContext(Dispatchers.IO) { decisions.markOwnTransfer(transaction.id, fromAccountId) }
        confirmOwnMoney = false
        if (!applied) throw IllegalStateException("Own-account transfer was not applied")
    }
}

/** One question with its answers, and the dialogs those answers can open. */
@Composable
private fun ReviewQuestion(
    current: ReviewItem, messages: List<TransactionMessageEvidence>?, group: ReviewGroup,
    onSaved: () -> Unit, onAskLater: () -> Unit, onOpenDetails: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val categoryStore = remember { CategoryStore.get(context) }
    val saveError = stringResource(R.string.review_save_error)
    val actions = remember(current.transaction.id) {
        ReviewAnswerActions(scope, categoryStore, TransactionCategoryDecisions(context),
            RememberCategoryRepository(context), current.transaction, saveError, onSaved)
    }
    val cannotLend = stringResource(R.string.review_cannot_lend)
    ReviewQuestionBody(current, messages, group, categoryStore, actions.busy, actions.error,
        onMoneyIn = actions::answerMoneyIn,
        onCategory = { actions.chooseCategory(it.id) },
        onMore = { actions.chooserOpen = true },
        onNotSpending = { actions.answerNotSpending(it, TransactionStore.get(context), context, cannotLend) },
        onLeaveOut = { actions.classify(TransactionCategory.OTHER.name, MoneyDirection.NEUTRAL) },
        onAskLater = onAskLater, onOpenDetails = onOpenDetails)
    ReviewAnswerDialogs(actions, categoryStore, current.confirmedTransfer)
}

@Composable
private fun ReviewAnswerDialogs(actions: ReviewAnswerActions, categoryStore: CategoryStore, confirmedTransfer: Boolean) {
    val transaction = actions.transaction
    actions.notSpending?.let { (answer, change) ->
        val categoryId = answer.categoryId.orEmpty()
        NotSpendingSheet(answer, change,
            rememberFor = (transaction.counterparty ?: transaction.counterpartyPhone)?.takeIf {
                offersCategoryMemory(transaction, categoryId, categoryStore.directionFor(categoryId, MoneyDirection.EXPENSE))
            },
            busy = actions.busy, error = actions.error,
            onDismiss = { actions.notSpending = null },
            onSave = { remember -> actions.saveNotSpending(answer, remember) })
    }
    actions.lending?.let { people ->
        ReceivableEntryDialog(people = people, initialPersonId = null, kind = PersonalReceivableStore.LENT,
            linkedTransaction = transaction, onDismiss = { actions.lending = null },
            onSaved = { actions.lending = null; actions.save { LedgerUpdateBus.notifyChanged() } })
    }
    actions.pendingMemory?.let { pending ->
        CategoryMemoryDialog(
            preview = pending.preview,
            category = categoryStore.labelFor(pending.categoryId),
            recipient = pending.item.counterparty ?: pending.item.counterpartyPhone.orEmpty(),
            error = actions.error, busy = actions.busy,
            onDismiss = { actions.pendingMemory = null },
            onOnlyThis = { actions.onlyThis(pending) },
            onRememberBoth = { actions.rememberBoth(pending) }
        )
    }
    if (actions.repaymentOpen) ReviewRepaymentDialog(transaction, actions.busy, actions.error,
        onDismiss = { actions.repaymentOpen = false },
        onSave = { person, amount, leftover -> actions.recordRepayment(person, amount, leftover) })
    if (actions.confirmOwnMoney) OwnMoneyConfirmDialog(transaction, actions.busy, actions.error,
        onDismiss = { actions.confirmOwnMoney = false },
        onConfirm = { actions.markOwnMoney(it) })
    if (actions.chooserOpen) TransactionCategoryChooser(
        item = transaction,
        initialCategoryId = categoryStore.canonicalId(transaction.category),
        busy = actions.busy,
        onDismiss = { actions.chooserOpen = false },
        onSave = { id, rememberSimilar ->
            actions.chooserOpen = false
            if (rememberSimilar) actions.chooseCategory(id) else actions.classify(id)
        },
        onMoneyLent = {},
        onSharedBill = {},
        onCorrection = { action ->
            actions.chooserOpen = false
            if (action == TransactionCorrectionAction.MARK_OWN_TRANSFER) actions.confirmOwnMoney = true
        },
        allowCorrections = !confirmedTransfer,
        allowSpecial = false
    )
}

/** Card, question, answers and the two quiet actions under them. */
@Composable
private fun ReviewQuestionBody(
    current: ReviewItem, messages: List<TransactionMessageEvidence>?, group: ReviewGroup, categoryStore: CategoryStore, busy: Boolean, error: String?,
    onMoneyIn: (MoneyInAnswer) -> Unit, onCategory: (PesaCategory) -> Unit, onMore: () -> Unit,
    onNotSpending: (NotSpendingAnswer) -> Unit, onLeaveOut: () -> Unit, onAskLater: () -> Unit, onOpenDetails: () -> Unit
) {
    val transaction = current.transaction
    val kind = reviewQuestionKind(transaction.direction)
    val unseen = transaction.isUnansweredGap && current.accountName != null
    val reversal = transaction.type == MpesaTransactionType.REVERSAL.name
    val question = if (reversal) stringResource(R.string.review_question_reversal, formatKesAmount(transaction.amountMinor))
    else if (unseen) stringResource(R.string.review_question_unseen, formatKesAmount(transaction.amountMinor), current.accountName!!)
    else stringResource(when (kind) {
        ReviewQuestionKind.MONEY_IN -> R.string.review_question_money_in
        ReviewQuestionKind.MONEY_OUT -> R.string.review_question_money_out
        ReviewQuestionKind.OTHER -> R.string.review_question_other
    })
    // Without a message there is no name to show; the question says what happened.
    val name = transaction.paymentDisplayName() ?: group.label
    val paidAccount = messages?.firstNotNullOfOrNull { accountPaid.find(it.body)?.groupValues?.get(1) }
    val bankMessage = messages?.firstOrNull { FinancialSmsSenderPolicy.normalize(it.sender) != "MPESA" }
    ReviewTransactionCard(transaction, name, if (unseen) null else name, question,
        group.transactionCount, reversal || kind == ReviewQuestionKind.MONEY_IN,
        detail = paidAccount?.let { stringResource(R.string.review_paid_account, it) },
        source = bankMessage?.takeIf { transaction.verifiedPayee != null }
            ?.let { stringResource(R.string.review_name_from, it.sender) })
    when {
        messages == null -> ReviewMessageNote(R.string.det_message_loading)
        messages.isEmpty() -> if (!transaction.transactionCode.isNullOrBlank() || cameFromMessage(transaction.sourceKind)) ReviewMessageNote(R.string.review_message_missing)
        else -> messages.forEach { message ->
            ReviewMessageCard(message, listOfNotNull(transaction.transactionCode, paidAccount, transaction.verifiedPayee))
        }
    }
    if (reversal) Button(onClick = onLeaveOut, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.review_reversal_leave))
    } else when (kind) {
        ReviewQuestionKind.MONEY_IN -> ReviewMoneyInAnswers(
            ownMoneyAllowed = canMarkOwnTransfer(transaction) && !current.confirmedTransfer,
            enabled = !busy, onAnswer = onMoneyIn)
        ReviewQuestionKind.MONEY_OUT -> {
            val categories = remember(current.suggestedCategoryId) {
                val spending = categoryStore.activityCategories().filter { it.kind == CategoryKind.EXPENSE }
                val ids = spendingTileIds(current.suggestedCategoryId, spending.map { it.id })
                ids.mapNotNull { id -> spending.firstOrNull { it.id == id } }
            }
            ReviewGroupHeading(R.string.review_spending)
            ReviewSpendingAnswers(categories, enabled = !busy, onCategory = onCategory, onMore = onMore)
            ReviewGroupHeading(R.string.review_not_spending)
            ReviewNotSpendingAnswers(NotSpendingAnswer.values().filter {
                it != NotSpendingAnswer.OWN_MONEY || (canMarkOwnTransfer(transaction) && !current.confirmedTransfer)
            }, enabled = !busy, onAnswer = onNotSpending)
        }
        ReviewQuestionKind.OTHER -> Button(onClick = onMore, enabled = !busy,
            modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.review_choose_category)) }
    }
    error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        TextButton(onClick = onAskLater, enabled = !busy) { Text(stringResource(R.string.review_ask_later)) }
        TextButton(onClick = onOpenDetails, enabled = !busy) { Text(stringResource(R.string.review_open_details)) }
    }
}

@Composable
private fun OwnMoneyConfirmDialog(transaction: StoredTransaction, busy: Boolean, error: String?, onDismiss: () -> Unit, onConfirm: (String?) -> Unit) {
    val context = LocalContext.current
    var change by remember { mutableStateOf<SpentChange?>(null) }
    LaunchedEffect(transaction.id) {
        if (transaction.direction != MoneyDirection.EXPENSE.name) return@LaunchedEffect
        change = try { withContext(Dispatchers.IO) { readSpentChange(TransactionStore.get(context), transaction) } }
        catch (cancelled: CancellationException) { throw cancelled }
        catch (_: Exception) { null }
    }
    val source = rememberOwnMoneySource(transaction)
    val prompt = transactionCorrectionPrompt(TransactionCorrectionAction.MARK_OWN_TRANSFER)
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text(prompt.title) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(prompt.explanation)
                change?.let { SpentChangeLines(it) }
                OwnMoneySourceChoice(source, busy)
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        dismissButton = { TextButton(enabled = !busy, onClick = onDismiss) { Text(stringResource(R.string.review_cancel)) } },
        confirmButton = { Button(enabled = !busy && source.ready, onClick = { onConfirm(source.accountId) }) { Text(prompt.confirmLabel) } }
    )
}

@Composable
private fun ReviewLoading() {
    Column(Modifier.fillMaxWidth().padding(vertical = PesaDesignTokens.sectionGap),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(PesaDesignTokens.compactGap)) {
        CircularProgressIndicator()
        Text(stringResource(R.string.review_loading), color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun ReviewLoadFailed(onRetry: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(PesaDesignTokens.compactGap)) {
        Text(stringResource(R.string.review_load_error))
        Button(onClick = onRetry) { Text(stringResource(R.string.review_retry)) }
    }
}

/** Empty state: nothing waiting, with what can still be done next. */
@Composable
private fun ReviewAllDone(skippedCount: Int, onAskAgain: () -> Unit, onOtherChecks: () -> Unit, onBack: () -> Unit) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(PesaDesignTokens.compactGap)) {
        Text(stringResource(R.string.review_done_title), Modifier.semantics { heading() },
            style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.ExtraBold)
        Text(if (skippedCount > 0) stringResource(R.string.review_done_skipped, skippedCount)
            else stringResource(R.string.review_done_body), color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (skippedCount > 0) Button(onClick = onAskAgain, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.review_show_skipped))
        }
        TextButton(onClick = onOtherChecks) { Text(stringResource(R.string.review_other_checks)) }
        TextButton(onClick = onBack) { Text(stringResource(R.string.review_done)) }
    }
}
