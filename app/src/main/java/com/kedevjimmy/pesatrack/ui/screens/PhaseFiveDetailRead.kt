package com.kedevjimmy.pesatrack.ui.screens

import com.kedevjimmy.pesatrack.domain.model.MoneyAccount
import com.kedevjimmy.pesatrack.data.local.CategoryKind
import android.content.Context
import com.kedevjimmy.pesatrack.data.local.*
import com.kedevjimmy.pesatrack.domain.learning.PersonalLearningSuggestion
import com.kedevjimmy.pesatrack.domain.model.SmartRule
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal sealed interface DetailRead<out T> {
    data object Loading : DetailRead<Nothing>
    data object Missing : DetailRead<Nothing>
    data object Failure : DetailRead<Nothing>
    data class Ready<T>(val value: T) : DetailRead<T>
}

/** Missing rows are not read failures; cancellation never becomes either. */
internal suspend fun <T : Any> readDetail(query: () -> T?): DetailRead<T> = try {
    withContext(Dispatchers.IO) { query()?.let { DetailRead.Ready(it) } ?: DetailRead.Missing }
} catch (cancelled: CancellationException) {
    throw cancelled
} catch (_: Exception) {
    DetailRead.Failure
}

internal data class TransactionDetailSnapshot(
    val row: StoredTransaction,
    val annotation: TransactionAnnotation,
    val confirmedTransfer: Boolean,
    /** Read with the rest: a Split button that came later would move the others under a finger. */
    val canSplit: Boolean,
    val suggestion: PersonalLearningSuggestion?,
    val hasLearningPreference: Boolean,
    val appliedRule: SmartRule?,
    val linkedRefund: StoredTransaction?,
    val sources: List<EvidenceSourceSummary>,
    /** Null when no message or answer has said which account this was. */
    val account: MoneyAccount?,
    val linkedAccount: MoneyAccount?,
    val ownAccounts: List<MoneyAccount>,
    val canChooseAccount: Boolean,
    val hasChosenAccount: Boolean,
    val spendingGroups: List<String>,
    val categoryLabels: Map<String, String>,
    val people: List<ReceivablePerson>,
    val receivableLinks: Map<Long, ReceivableActivityLink>,
    /** Set when this is money that became cash. */
    val cash: WithdrawnCash?,
    /** Set when this was paid with cash from a withdrawal. */
    val cashFrom: StoredTransaction?,
    val cashGroups: List<Pair<String, String>>,
    /** The money went back to where it came from. */
    val returned: Boolean
) {
    fun categoryLabel(id: String): String =
        categoryLabels[if (id == "LUNCH") "EATING_OUT" else id]
            ?: id.lowercase().replace('_', ' ').replaceFirstChar { it.uppercase() }
}

/** Read-only projection of existing stores. Call only through readDetail. */
internal fun transactionDetailSnapshot(context: Context, id: Long): TransactionDetailSnapshot? = synchronized(CanonicalStoreLock.monitor) {
    val store = TransactionStore.get(context)
    val row = store.getById(id) ?: return@synchronized null
    val learning = PersonalLearningStore.get(context)
    val reversals = ReversalAccountingReader.read(PesaTrackDatabase.get(context).readableDatabase)
    val accounts = AccountStore.get(context).listAccounts(enabledOnly = false)
    val confirmedTransfer = OwnedTransferReviewStore(context).isConfirmedPair(id)
    val cash = if (confirmedTransfer) null else CashUseStore(context).cashFrom(id)
    TransactionDetailSnapshot(
        row = row,
        annotation = TransactionAnnotationStore.get(context).get(id),
        confirmedTransfer = confirmedTransfer,
        canSplit = !confirmedTransfer && canMakePersonalDebtLink(row) &&
            EverydayMoneyStore(context).allocations(id).isEmpty() && PersonalReceivableStore(context).eventForTransaction(id) == null,
        suggestion = learning.suggestionFor(row),
        hasLearningPreference = learning.preferenceFor(row) != null,
        appliedRule = row.ruleId?.let(RuleStore.get(context)::getById),
        linkedRefund = row.takeIf { it.relationType == TransactionStore.RELATION_REFUND }
            ?.relatedTransactionId?.let(store::getById) ?: reversals.partly[id]?.let(store::getById),
        sources = EvidenceJournalStore.sourcesFor(context, id),
        account = accounts.firstOrNull { it.id == row.accountId },
        linkedAccount = accounts.firstOrNull { it.id == row.linkedAccountId },
        ownAccounts = if (store.canChooseAccount(row)) UnseenMoneyStore(context).ownAccounts() else emptyList(),
        canChooseAccount = store.canChooseAccount(row),
        hasChosenAccount = store.hasChosenAccount(row),
        spendingGroups = CategoryStore.get(context).activityCategories().filter { it.kind == CategoryKind.EXPENSE }.map { it.id },
        categoryLabels = CategoryStore.get(context).all().associate { it.id to it.label },
        people = PersonalReceivableStore(context).people(),
        receivableLinks = loadReceivableActivityLinks(context),
        cash = cash,
        cashFrom = CashUseStore(context).withdrawalOf(id)?.let(store::getById),
        cashGroups = if (cash == null) emptyList() else CategoryStore.get(context).budgetCategories().map { it.id to it.label },
        returned = id in reversals.reversed
    )
}
