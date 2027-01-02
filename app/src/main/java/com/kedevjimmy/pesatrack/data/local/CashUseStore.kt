package com.kedevjimmy.pesatrack.data.local

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import com.kedevjimmy.pesatrack.domain.model.CheckedMoney
import com.kedevjimmy.pesatrack.domain.model.MoneyDirection
import com.kedevjimmy.pesatrack.domain.model.ReviewState
import com.kedevjimmy.pesatrack.domain.model.checkedMoneySumOf

/** A withdrawal and the cash spending the person said it paid for. The rest is still theirs. */
internal data class WithdrawnCash(val withdrawal: StoredTransaction, val uses: List<StoredTransaction>) {
    val usedMinor: Long = uses.checkedMoneySumOf { it.amountMinor }
    val leftMinor: Long = CheckedMoney.subtract(withdrawal.amountMinor, usedMinor).coerceAtLeast(0L)
}

/**
 * Ties cash spending to the withdrawal it came from. The withdrawal stays a move between the person's own accounts; only
 * the spending rows count, so nothing is counted twice. The amounts live on those rows and are never copied here.
 */
class CashUseStore(context: Context) {
    private val app = context.applicationContext
    private val database = PesaTrackDatabase.get(app)
    private val transactions = TransactionStore.get(app)

    /** Null when this is not money that became cash. */
    internal fun cashFrom(withdrawalId: Long): WithdrawnCash? = synchronized(CanonicalStoreLock.monitor) {
        val row = transactions.getById(withdrawalId)?.takeIf(::isWithdrawal) ?: return@synchronized null
        if (withdrawalId in ReversalAccountingReader.reversedTransactionIds(database.readableDatabase)) return@synchronized null
        WithdrawnCash(row, ids("SELECT c.spending_id FROM cash_uses c JOIN transactions s ON s.id = c.spending_id " +
            "WHERE c.withdrawal_id = ? AND $COUNTED ORDER BY s.occurred_at_epoch_ms, s.id", withdrawalId).mapNotNull(transactions::getById))
    }

    /** The withdrawal a cash payment came from, or null when nobody said. */
    fun withdrawalOf(spendingId: Long): Long? = synchronized(CanonicalStoreLock.monitor) {
        ids("SELECT withdrawal_id FROM cash_uses WHERE spending_id = ?", spendingId).firstOrNull()
    }

    /** What is left of every withdrawal the person has started to explain. */
    fun leftByWithdrawal(): Map<Long, Long> = synchronized(CanonicalStoreLock.monitor) {
        ids("SELECT DISTINCT c.withdrawal_id FROM cash_uses c JOIN transactions s ON s.id = c.spending_id WHERE $COUNTED")
            .mapNotNull { id -> cashFrom(id)?.let { id to it.leftMinor } }.toMap()
    }

    /** The newest withdrawals that still have cash left to explain. */
    internal fun withCashLeft(): List<WithdrawnCash> = synchronized(CanonicalStoreLock.monitor) {
        ids("SELECT id FROM transactions WHERE linked_account_id = '${AccountStore.DEFAULT_CASH_ID}' AND direction = 'TRANSFER' " +
            "ORDER BY occurred_at_epoch_ms DESC, id DESC LIMIT 20").mapNotNull(::cashFrom).filter { it.leftMinor > 0L }
    }

    /** Takes one use away. The cash is the person's again. */
    fun remove(spendingId: Long): Unit = synchronized(CanonicalStoreLock.monitor) {
        requireNotNull(withdrawalOf(spendingId)) { "This is not cash you recorded here." }
        requireFree(spendingId)
        database.writableDatabase.delete("transactions", "id = ?", arrayOf(spendingId.toString()))
        TransactionAnnotationStore.get(app).apply { saveNote(spendingId, ""); saveReceipt(spendingId, null) }
        LedgerUpdateBus.notifyChanged()
    }

    /** Runs inside the writer's own transaction, after the spending row is written, so a refusal saves nothing. */
    internal fun tie(db: SQLiteDatabase, spendingId: Long, withdrawalId: Long) {
        val spending = requireNotNull(transactions.getById(spendingId))
        db.insertWithOnConflict("cash_uses", null, ContentValues().apply {
            put("spending_id", spendingId); put("withdrawal_id", withdrawalId)
        }, SQLiteDatabase.CONFLICT_REPLACE)
        val cash = requireNotNull(cashFrom(withdrawalId)) { "Choose a withdrawal that reached your cash." }
        require(spending.accountId == AccountStore.DEFAULT_CASH_ID && cash.uses.any { it.id == spendingId }) { "Only cash spending can come from a withdrawal." }
        require(spending.occurredAtEpochMs >= cash.withdrawal.occurredAtEpochMs) { "Choose the day you withdrew the cash, or a later day." }
        require(cash.usedMinor <= cash.withdrawal.amountMinor) { "That is more than the cash left from this withdrawal." }
    }

    /** A loan, a split or a refund built on this payment would be left without its amount. */
    internal fun requireFree(spendingId: Long) = require(PersonalReceivableStore(app).eventForTransaction(spendingId) == null &&
        ids("SELECT transaction_id FROM transaction_allocations WHERE transaction_id = ?", spendingId).isEmpty() &&
        ids("SELECT id FROM transactions WHERE related_transaction_id = ?", spendingId).isEmpty()) {
        "This payment was split, lent or refunded. Undo that on its own page first."
    }

    private fun isWithdrawal(row: StoredTransaction) = row.direction == MoneyDirection.TRANSFER.name &&
        row.linkedAccountId == AccountStore.DEFAULT_CASH_ID && row.accountId != AccountStore.DEFAULT_CASH_ID &&
        row.reviewState != ReviewState.NEEDS_REVIEW.name && row.reviewState != ReviewState.EXCLUDED.name

    private fun ids(sql: String, vararg args: Long): List<Long> =
        database.readableDatabase.rawQuery(sql, args.map(Long::toString).toTypedArray()).use { c -> buildList { while (c.moveToNext()) add(c.getLong(0)) } }

    private companion object {
        /** A payment left out of the totals, or no longer spending, has not used any cash. */
        const val COUNTED = "s.direction = 'EXPENSE' AND s.review_state != 'EXCLUDED'"
    }
}
