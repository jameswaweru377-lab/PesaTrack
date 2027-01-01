package com.kedevjimmy.pesatrack.ui.screens

import android.content.Context
import com.kedevjimmy.pesatrack.data.local.CanonicalStoreLock
import com.kedevjimmy.pesatrack.data.local.CategoryStore
import com.kedevjimmy.pesatrack.data.local.LedgerUpdateBus
import com.kedevjimmy.pesatrack.data.local.PersonalLearningStore
import com.kedevjimmy.pesatrack.data.local.PersonalReceivableStore
import com.kedevjimmy.pesatrack.data.local.PesaTrackDatabase
import com.kedevjimmy.pesatrack.data.local.ReceivablePerson
import com.kedevjimmy.pesatrack.data.local.RememberCategoryRepository
import com.kedevjimmy.pesatrack.data.local.SortUndo
import com.kedevjimmy.pesatrack.data.local.StoredTransaction
import com.kedevjimmy.pesatrack.data.local.TransactionStore
import com.kedevjimmy.pesatrack.domain.learning.PersonalLearningCorrectionAction
import com.kedevjimmy.pesatrack.domain.learning.PersonalLearningPolicy
import com.kedevjimmy.pesatrack.domain.learning.RememberedCategoryMatchPolicy
import com.kedevjimmy.pesatrack.domain.model.MoneyDirection
import com.kedevjimmy.pesatrack.domain.model.ReviewState
import com.kedevjimmy.pesatrack.domain.model.TransactionCategory

/** A sender PesaTrack can learn from: a phone number, or a name of at least two characters. */
internal fun canLearnIdentity(item: StoredTransaction): Boolean {
    if (!item.counterpartyPhone.isNullOrBlank()) return true
    return item.counterparty?.trim().orEmpty().length >= 2
}

/**
 * Whether choosing [canonicalId] should first offer to remember the category for matching
 * payments. Shared by Transaction Details and Review so both ask in exactly the same cases.
 */
internal fun offersCategoryMemory(
    item: StoredTransaction, canonicalId: String, direction: MoneyDirection
): Boolean =
    item.ruleId == null && item.relationType == null &&
        // "Equity Paybill Account" is how many different people get paid, so it cannot be remembered.
        com.kedevjimmy.pesatrack.ingestion.PartnerReceipt.bankOf(item.counterparty.orEmpty()) == null &&
        item.direction == MoneyDirection.EXPENSE.name &&
        item.category in setOf(TransactionCategory.OTHER.name, TransactionCategory.UNCATEGORIZED.name) &&
        item.reviewState in setOf(ReviewState.NEEDS_REVIEW.name, ReviewState.AUTO_CLASSIFIED.name) &&
        PersonalLearningPolicy.isLearnableCategory(canonicalId, direction) &&
        canLearnIdentity(item)

/** Whether a movement can still be marked as money moving between the owner's own accounts. */
internal fun canMarkOwnTransfer(item: StoredTransaction): Boolean =
    item.relationType == null &&
        item.direction != MoneyDirection.TRANSFER.name &&
        item.reviewState != ReviewState.EXCLUDED.name

/** Ordinary spending that sliding may sort. Money in, own transfers, loans, savings and refunds are asked about on their own page. */
internal fun canSlideToSort(item: StoredTransaction): Boolean =
    item.direction == MoneyDirection.EXPENSE.name && item.relationType == null && item.ruleId == null &&
        item.type != "REVERSAL" && item.reversalOfCode == null && item.reviewState != ReviewState.EXCLUDED.name &&
        item.category !in setOf("DEBT_LOAN", "SAVINGS", "INVESTMENT", "TRANSFER", "INCOME", "CASH")

/** Whether "My own money" can also say which account it came from. */
internal val StoredTransaction.canNameSource: Boolean
    get() = direction == MoneyDirection.INCOME.name && accountId != null && linkedAccountId == null

/**
 * The existing category writes, moved out of Transaction Details unchanged so Review uses the
 * same code. Call from a background thread.
 */
internal class TransactionCategoryDecisions(private val context: Context) {
    private val store = TransactionStore.get(context)
    private val categoryStore = CategoryStore.get(context)
    private val learning = PersonalLearningStore.get(context)
    private val receivables = PersonalReceivableStore(context)

    /**
     * Saves [categoryId] for this one transaction. When a learned category had been applied,
     * it is corrected first, and the kind of correction is returned for the screen's message.
     * The direction is normally worked out from the category; Review passes [directionOverride]
     * only to keep a loan received as money in, the way lender loans are saved. Savings that came in
     * stay money in wherever they are sorted, so they are never added to what was put aside.
     */
    fun classifyOnly(
        current: StoredTransaction, categoryId: String, directionOverride: MoneyDirection? = null
    ): PersonalLearningCorrectionAction? {
        val existingDirection = runCatching { MoneyDirection.valueOf(current.direction) }
            .getOrDefault(MoneyDirection.NEUTRAL)
        val canonicalId = categoryStore.canonicalId(categoryId)
        val direction = directionOverride
            ?: existingDirection.takeIf { it == MoneyDirection.INCOME && canonicalId == TransactionCategory.SAVINGS.name }
            ?: categoryStore.directionFor(
                categoryId = canonicalId,
                existingDirection = existingDirection
            ).let {
                // A group for spending does not turn money that arrived into money sent.
                if (it == MoneyDirection.EXPENSE && current.type in setOf("RECEIVED", "DEPOSIT")) MoneyDirection.INCOME else it
            }
        val hadLearningApplication = learning.applicationFor(current.id) != null
        val correctionAction = if (hadLearningApplication) {
            PersonalLearningPolicy.correctionAction(categoryId = canonicalId, direction = direction)
        } else null
        if (hadLearningApplication) {
            learning.correctLearnedPreference(
                transaction = current,
                categoryId = canonicalId,
                direction = direction
            )
        }
        store.classifyManually(
            id = current.id,
            categoryId = canonicalId,
            direction = direction,
            markTransfer = canonicalId == TransactionCategory.TRANSFER.name
        )
        return correctionAction
    }

    /**
     * One answer for several payments to the same payee. Payments that were sorted since the list was drawn
     * keep the answer they have. Returns true when the payee is remembered for later payments too.
     */
    fun classifyTogether(ids: List<Long>, categoryId: String, remember: Boolean): Boolean = synchronized(CanonicalStoreLock.monitor) {
        val canonicalId = categoryStore.canonicalId(categoryId)
        val direction = categoryStore.directionFor(canonicalId, MoneyDirection.EXPENSE)
        val unsorted = { id: Long -> store.getById(id)?.takeIf {
            it.direction == MoneyDirection.EXPENSE.name && it.relationType == null && it.reviewState != ReviewState.EXCLUDED.name &&
                (categoryStore.canonicalId(it.category) == TransactionCategory.UNCATEGORIZED.name ||
                    // "Other" the app picked by itself is still nobody's answer.
                    it.category == TransactionCategory.OTHER.name && it.reviewState != ReviewState.USER_CLASSIFIED.name)
        } }
        val teacher = if (remember) ids.firstNotNullOfOrNull { id -> unsorted(id)?.takeIf { offersCategoryMemory(it, canonicalId, direction) } } else null
        // Before the transaction below: a refusal here must not undo the answers themselves.
        val remembered = teacher != null && try {
            RememberCategoryRepository(context).remember(teacher.id, canonicalId); true
        } catch (_: IllegalArgumentException) { false }
        val db = PesaTrackDatabase.get(context).writableDatabase
        db.beginTransaction()
        try {
            ids.forEach { id -> unsorted(id)?.let { classifyOnly(it, canonicalId) } }
            db.setTransactionSuccessful()
        } finally { db.endTransaction() }
        LedgerUpdateBus.notifyChanged()
        remembered
    }

    class SortedOne(val undo: SortUndo, val onlyThis: Boolean)

    /** [classifyTogether] for the sort-by-name list, keeping what everything said before so one tap can be undone. */
    fun sortTogether(ids: List<Long>, categoryId: String, remember: Boolean): SortedOne = synchronized(CanonicalStoreLock.monitor) {
        val first = ids.firstNotNullOfOrNull { store.getById(it) }
        // Remembering also sorts this name's payments that were not on the list, so Undo covers those too.
        val also = if (!remember || first == null) emptyList() else store.categoryLearningCandidates().filter {
            RememberedCategoryMatchPolicy.matches(first.counterparty, first.counterpartyPhone, it.counterparty, it.counterpartyPhone)
        }.map { it.id }
        var remembered = false
        val undo = SortUndo.around(context, ids + also) { remembered = classifyTogether(ids, categoryId, remember) }
        SortedOne(undo, onlyThis = remember && !remembered)
    }

    /**
     * One tap after sliding. With [remember] the other unsorted payments to that name get the same group.
     * Null when this payment cannot be sorted this way any more; then nothing was changed.
     */
    fun sortOne(id: Long, categoryId: String, remember: Boolean): SortedOne? = synchronized(CanonicalStoreLock.monitor) {
        val item = store.getById(id)?.takeIf(::canSlideToSort) ?: return@synchronized null
        val db = PesaTrackDatabase.get(context).writableDatabase
        val repays = db.rawQuery("SELECT 1 FROM debt_events WHERE linked_transaction_id = ? LIMIT 1", arrayOf(id.toString())).use { it.moveToFirst() }
        if (repays) return@synchronized null
        val canonicalId = categoryStore.canonicalId(categoryId)
        val direction = categoryStore.directionFor(canonicalId, MoneyDirection.EXPENSE)
        val teach = remember && offersCategoryMemory(item, canonicalId, direction)
        val same = if (!teach) emptyList() else store.categoryLearningCandidates().filter {
            RememberedCategoryMatchPolicy.matches(item.counterparty, item.counterpartyPhone, it.counterparty, it.counterpartyPhone)
        }.map { it.id }
        var remembered = false
        val undo = SortUndo.around(context, same + id) {
            // Before the transaction below: a refusal here must not undo the answer itself.
            if (teach) try { RememberCategoryRepository(context).remember(id, canonicalId); remembered = true } catch (_: IllegalArgumentException) {}
            if (!remembered) {
                db.beginTransaction()
                try { classifyOnly(item, canonicalId); db.setTransactionSuccessful() } finally { db.endTransaction() }
            }
        }
        LedgerUpdateBus.notifyChanged()
        SortedOne(undo, onlyThis = remember && !remembered)
    }

    /**
     * Review's "Paying me back": saves the payment as money in with [repaymentSaveCategory] and
     * links [amountMinor] to [person] as a repayment, all or nothing.
     */
    fun recordReviewRepayment(
        current: StoredTransaction, person: ReceivablePerson, amountMinor: Long, leftover: MoneyInAnswer?
    ): Long {
        val (categoryId, direction) = repaymentSaveCategory(leftover)
        return receivables.recordReviewRepayment(person.id, person.name, person.phone, amountMinor, current) {
            classifyOnly(current, categoryId, direction)
        }
    }

    /**
     * Marks the latest saved copy as an own-account transfer; false when it no longer can be.
     * [fromAccountId] is the account the person says received money came from, when they follow it here.
     */
    fun markOwnTransfer(transactionId: Long, fromAccountId: String? = null): Boolean {
        val latest = store.getById(transactionId) ?: return false
        if (!canMarkOwnTransfer(latest)) return false
        if (latest.canNameSource) return store.markReceivedOwnMoney(latest.id, fromAccountId)
        store.classifyManually(
            id = latest.id,
            category = TransactionCategory.TRANSFER,
            direction = MoneyDirection.TRANSFER,
            markTransfer = true
        )
        return true
    }
}
