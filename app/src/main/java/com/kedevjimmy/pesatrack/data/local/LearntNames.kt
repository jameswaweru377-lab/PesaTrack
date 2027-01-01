package com.kedevjimmy.pesatrack.data.local

import android.content.Context
import com.kedevjimmy.pesatrack.domain.learning.PersonalLearningPolicy
import com.kedevjimmy.pesatrack.domain.model.MoneyDirection

/** A payment that got its group from a remembered name. [canMove] is false once it was split or turned into something else. */
data class LearntPayment(val id: Long, val atEpochMs: Long, val amountMinor: Long, val canMove: Boolean)

/** [phone] is there only when the name was remembered by its number. */
data class LearntName(val id: String, val name: String, val phone: String?, val groupId: String, val group: String, val payments: List<LearntPayment>)

/** The names PesaTrack remembers a spending group for, and the two ways to put one right. Call from a background thread. */
class LearntNames(context: Context) {
    private val app = context.applicationContext
    private val learning = PersonalLearningStore.get(app)
    private val groups = CategoryStore.get(app)

    fun read(): List<LearntName> = synchronized(CanonicalStoreLock.monitor) {
        val db = PesaTrackDatabase.get(app).readableDatabase
        val movable = TransactionStore.get(app).categoryLearningCandidates().map { it.id }.toSet()
        val payments = db.rawQuery(
            "SELECT a.identity_id, t.id, t.occurred_at_epoch_ms, t.amount_minor, " +
                "EXISTS (SELECT 1 FROM transaction_allocations s WHERE s.transaction_id = t.id) " +
                "FROM personal_learning_applications a JOIN transactions t ON t.id = a.transaction_id " +
                "ORDER BY t.occurred_at_epoch_ms DESC, t.id DESC", null
        ).use { row ->
            buildList { while (row.moveToNext()) add(row.getString(0) to
                LearntPayment(row.getLong(1), row.getLong(2), row.getLong(3), row.getInt(4) == 0 && row.getLong(1) in movable)) }
        }.groupBy({ it.first }, { it.second })
        val labels = groups.all().associate { it.id to it.label }
        // A name whose first payment is gone no longer sorts anything, so it is not listed.
        db.rawQuery(
            "SELECT p.identity_id, t.counterparty, t.counterparty_phone, p.category_id " +
                "FROM identity_category_preferences p JOIN transactions t ON t.id = p.source_transaction_id", null
        ).use { row ->
            buildList {
                while (row.moveToNext()) {
                    val phone = row.getString(2)?.takeIf { it.isNotBlank() }
                    val name = row.getString(1)?.takeIf { it.isNotBlank() } ?: phone ?: continue
                    val group = groups.canonicalId(row.getString(3))
                    add(LearntName(row.getString(0), name, phone, group, labels[group] ?: groups.labelFor(group), payments[row.getString(0)].orEmpty()))
                }
            }
        }.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.name })
    }

    /**
     * From now on the name goes to [groupId]. With [oldToo] the payments it sorted move as well, never the ones sorted by hand.
     * Null when it cannot be done; then nothing was changed.
     */
    fun change(id: String, groupId: String, oldToo: Boolean): SortUndo? = synchronized(CanonicalStoreLock.monitor) {
        val group = groups.find(groupId)?.takeIf { it.kind == CategoryKind.EXPENSE }?.id ?: return@synchronized null
        if (!PersonalLearningPolicy.isLearnableCategory(group, MoneyDirection.EXPENSE)) return@synchronized null
        val known = learning.preferenceForIdentity(id) ?: return@synchronized null
        val old = if (oldToo) read().firstOrNull { it.id == id }?.payments.orEmpty().filter { it.canMove }.map { it.id } else emptyList()
        val store = TransactionStore.get(app)
        val db = PesaTrackDatabase.get(app).writableDatabase
        SortUndo.around(app, old) {
            db.beginTransaction()
            try {
                checkNotNull(learning.rememberForIdentity(id, known.sourceTransactionId, group, MoneyDirection.EXPENSE))
                learning.applyHighConfidenceTo(old.mapNotNull(store::getById))
                db.setTransactionSuccessful()
            } finally { db.endTransaction() }
        }.also { LedgerUpdateBus.notifyChanged() }
    }

    /** The next payment to this name is asked about again. Payments already sorted stay where they are. Null when it was not remembered. */
    fun forget(id: String): SortUndo? = synchronized(CanonicalStoreLock.monitor) {
        if (learning.preferenceForIdentity(id) == null) return@synchronized null
        SortUndo.around(app, emptyList()) { learning.forgetPreference(id) }.also { LedgerUpdateBus.notifyChanged() }
    }

    /** Saved statements are grouped by what is remembered now, so a change here shows in them straight away. */
    fun statementsFollow(): Boolean = StatementActivityStore(app).batches().isNotEmpty()
}
