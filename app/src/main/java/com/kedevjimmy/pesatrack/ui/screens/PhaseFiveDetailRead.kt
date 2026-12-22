package com.kedevjimmy.pesatrack.ui.screens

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
    val suggestion: PersonalLearningSuggestion?,
    val hasLearningPreference: Boolean,
    val appliedRule: SmartRule?,
    val linkedRefund: StoredTransaction?,
    val sources: List<EvidenceSourceSummary>,
    val accountLabel: String,
    val categoryLabels: Map<String, String>,
    val people: List<ReceivablePerson>,
    val receivableLinks: Map<Long, ReceivableActivityLink>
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
    TransactionDetailSnapshot(
        row = row,
        annotation = TransactionAnnotationStore.get(context).get(id),
        confirmedTransfer = OwnedTransferReviewStore(context).isConfirmedPair(id),
        suggestion = learning.suggestionFor(row),
        hasLearningPreference = learning.preferenceFor(row) != null,
        appliedRule = row.ruleId?.let(RuleStore.get(context)::getById),
        linkedRefund = row.takeIf { it.relationType == TransactionStore.RELATION_REFUND }
            ?.relatedTransactionId?.let(store::getById),
        sources = EvidenceJournalStore.sourcesFor(context, id),
        accountLabel = AccountStore.get(context).listAccounts(enabledOnly = false)
            .firstOrNull { it.id == row.accountId }?.name ?: "Not identified",
        categoryLabels = CategoryStore.get(context).all().associate { it.id to it.label },
        people = PersonalReceivableStore(context).people(),
        receivableLinks = loadReceivableActivityLinks(context)
    )
}
