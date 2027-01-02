package com.kedevjimmy.pesatrack.data.local

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import com.kedevjimmy.pesatrack.domain.model.AccountType
import com.kedevjimmy.pesatrack.domain.model.MoneyAccount
import com.kedevjimmy.pesatrack.domain.model.MoneyDirection
import com.kedevjimmy.pesatrack.domain.model.MpesaTransactionType
import com.kedevjimmy.pesatrack.domain.model.ReviewState
import com.kedevjimmy.pesatrack.domain.model.TransactionCategory
import com.kedevjimmy.pesatrack.domain.rules.AccountMovement
import com.kedevjimmy.pesatrack.domain.rules.BalanceCheck
import com.kedevjimmy.pesatrack.domain.rules.PlanningPeriodResolver
import com.kedevjimmy.pesatrack.domain.rules.UnseenMoneyPolicy

/**
 * Records money that reached one of the person's accounts without a message as one ledger row per gap
 * ([UnseenMoneyPolicy]). The row is money in that is not yet classified until Review gets an answer.
 * Gaps are worked out again whenever the ledger changes, so a late message replaces one instead of adding to it.
 */
class UnseenMoneyStore(context: Context) {
    private val app = context.applicationContext
    private val database = PesaTrackDatabase.get(app)

    private class Anchor(val key: String, val atEpochMs: Long, val balanceMinor: Long, val typed: Boolean)
    /** [kept] rows carry a loan or repayment link, so they are never changed here and count as known money. */
    private class Gap(val id: Long, val key: String, val atEpochMs: Long, val amountMinor: Long, val kept: Boolean)

    /** Accounts whose gaps can be found or that own money can come from. */
    fun ownAccounts(): List<MoneyAccount> = synchronized(CanonicalStoreLock.monitor) {
        val confirmed = HistoricalIncomeOwnershipReader(app).confirmedAccountIds()
        AccountStore.get(app).listAccounts(enabledOnly = true).filter {
            it.id in confirmed && it.type in setOf(AccountType.BANK, AccountType.MOBILE_WALLET, AccountType.SAVINGS)
        }
    }

    /** True when a row was added, changed or removed. [newCheckKey] is a balance the person has just typed. */
    fun reconcile(newCheckKey: String? = null): Boolean = synchronized(CanonicalStoreLock.monitor) {
        val db = database.writableDatabase
        var changed = false
        db.beginTransaction()
        try {
            // M-Pesa states its balance in every message, so nothing has to be worked out for it.
            ownAccounts().filter { it.id != AccountStore.DEFAULT_MPESA_ID }.forEach { account ->
                changed = try { reconcile(db, account, newCheckKey) } catch (_: ArithmeticException) { false } || changed
            }
            db.setTransactionSuccessful()
        } finally { db.endTransaction() }
        changed
    }

    private fun reconcile(db: SQLiteDatabase, account: MoneyAccount, newCheckKey: String?): Boolean {
        val anchors = anchors(db, account)
        val gaps = gaps(db, account.id)
        var changed = false
        anchors.forEachIndexed { index, anchor ->
            val next = anchors.getOrNull(index + 1)
            val until = next?.atEpochMs ?: System.currentTimeMillis()
            val saved = gaps.filter { it.atEpochMs > anchor.atEpochMs && it.atEpochMs <= until }
            // Older periods are only looked at again where a gap was already found, so history raises no new questions.
            if (next != null && next.key != newCheckKey && saved.isEmpty()) return@forEachIndexed
            val movements = movements(db, account.id, anchor.atEpochMs, until)
            val known = saved.filter { it.kept }.map { AccountMovement("kept:${it.id}", it.atEpochMs, inMinor = it.amountMinor) }
            val check = next?.takeIf { closing ->
                closing.typed && (closing.key == newCheckKey || saved.any { it.key == closing.key }) && !corrects(anchor, closing)
            }?.let { BalanceCheck(it.key, it.balanceMinor) }
            val found = UnseenMoneyPolicy.gaps(anchor.balanceMinor, movements + known, check)
            saved.filter { !it.kept && it.key !in found }.forEach {
                changed = db.delete("transactions", "id=?", arrayOf(it.id.toString())) > 0 || changed
            }
            found.forEach { (key, amount) ->
                val existing = saved.firstOrNull { it.key == key }
                if (existing != null && (existing.kept || existing.amountMinor == amount)) return@forEach
                val at = if (key == check?.key) until else movements.first { it.key == key }.atEpochMs
                save(db, account.id, key, amount, at, existing?.id)
                changed = true
            }
        }
        return changed
    }

    /** Typing the balance again soon after is fixing a mistake, not new money. */
    private fun corrects(first: Anchor, second: Anchor) =
        first.typed && second.atEpochMs - first.atEpochMs <= CORRECTION_MS

    private fun save(db: SQLiteDatabase, accountId: String, key: String, amount: Long, at: Long, id: Long?) {
        val values = ContentValues().apply {
            put("type", MpesaTransactionType.OTHER.name); put("amount_minor", amount); put("fee_minor", 0L)
            put("counterparty", LABEL); put("occurred_at_epoch_ms", at); put("received_at_epoch_ms", at)
            put("direction", MoneyDirection.INCOME.name); put("category", TransactionCategory.UNCATEGORIZED.name)
            put("review_state", ReviewState.AUTO_CLASSIFIED.name); put("account_id", accountId)
            put("planning_month", PlanningPeriodResolver.resolve(at, 0))
            putNull("linked_account_id"); putNull("evidence_source"); putNull("cycle_candidate_reason")
        }
        if (id != null) check(db.update("transactions", values, "id=?", arrayOf(id.toString())) == 1)
        else db.insertOrThrow("transactions", null, values.apply {
            put("fingerprint", prefix(accountId) + key); put("source_kind", SOURCE_KIND)
            put("created_at_epoch_ms", System.currentTimeMillis())
        })
    }

    /** Every known balance, oldest first; the opening balance only counts where nothing earlier is known. */
    private fun anchors(db: SQLiteDatabase, account: MoneyAccount): List<Anchor> {
        val known = db.rawQuery("""
            SELECT observation_key AS anchor_key, observed_at_epoch_ms AS at, balance_minor, source_kind='user_balance_check' AS typed, 0 AS priority
            FROM account_balance_observations WHERE account_id=?
            UNION ALL
            SELECT 'tx:' || id, occurred_at_epoch_ms, balance_minor, 0, 1
            FROM transactions WHERE account_id=? AND balance_minor IS NOT NULL AND review_state!='EXCLUDED'
              AND ${PaydaySnapshotStore.OWN_BALANCE}
            ORDER BY at, priority
        """.trimIndent(), arrayOf(account.id, account.id)).use { cursor -> buildList {
            while (cursor.moveToNext()) add(Anchor(cursor.getString(0), cursor.getLong(1), cursor.getLong(2), cursor.getInt(3) == 1))
        } }.distinctBy { it.atEpochMs }
        val opening = account.openingBalanceMinor
        val openedAt = account.openingBalanceAsOfEpochMs
        return if (opening == null || openedAt == null || known.any { it.atEpochMs <= openedAt }) known
            else listOf(Anchor("opening", openedAt, opening, typed = true)) + known
    }

    private fun gaps(db: SQLiteDatabase, accountId: String): List<Gap> = db.rawQuery("""
        SELECT t.id, t.fingerprint, t.occurred_at_epoch_ms, t.amount_minor,
          (EXISTS(SELECT 1 FROM debt_events d WHERE d.linked_transaction_id=t.id)
           OR EXISTS(SELECT 1 FROM investment_events i WHERE i.linked_transaction_id=t.id)
           OR EXISTS(SELECT 1 FROM personal_receivable_events p WHERE p.linked_transaction_id=t.id))
        FROM transactions t WHERE t.source_kind=?
    """.trimIndent(), arrayOf(SOURCE_KIND)).use { cursor -> buildList {
        while (cursor.moveToNext()) {
            val fingerprint = cursor.getString(1)
            if (fingerprint.startsWith(prefix(accountId))) add(Gap(cursor.getLong(0), fingerprint.removePrefix(prefix(accountId)),
                cursor.getLong(2), cursor.getLong(3), cursor.getInt(4) == 1))
        }
    } }

    /**
     * What is already known to have moved. Anything that may be money in counts, even while it waits for review,
     * and money out counts only once it is certain: an open question must never prove a gap.
     */
    private fun movements(db: SQLiteDatabase, accountId: String, after: Long, until: Long): List<AccountMovement> = db.rawQuery("""
        SELECT id, type, direction, review_state, amount_minor, fee_minor, account_id, linked_account_id, occurred_at_epoch_ms,
               ${PaydaySnapshotStore.ARRIVED_AT}
        FROM transactions
        WHERE review_state!='EXCLUDED' AND NOT (source_kind=? AND substr(fingerprint,1,length(?))=?)
          AND ((account_id=? AND occurred_at_epoch_ms > CAST(? AS INTEGER) AND occurred_at_epoch_ms <= CAST(? AS INTEGER))
            OR (linked_account_id=? AND direction='TRANSFER' AND ${PaydaySnapshotStore.ARRIVED_AT} > CAST(? AS INTEGER)
                AND ${PaydaySnapshotStore.ARRIVED_AT} <= CAST(? AS INTEGER)))
    """.trimIndent(), arrayOf(SOURCE_KIND, prefix(accountId), prefix(accountId), accountId, after.toString(), until.toString(),
        accountId, after.toString(), until.toString())).use { cursor -> buildList {
        while (cursor.moveToNext()) {
            val key = "tx:${cursor.getLong(0)}"
            val direction = cursor.getString(2)
            val waiting = cursor.getString(3) == ReviewState.NEEDS_REVIEW.name
            val amount = cursor.getLong(4)
            val fee = cursor.getLong(5)
            val from = cursor.getString(6)
            val to = cursor.getString(7)
            val at = cursor.getLong(8)
            when {
                from != accountId -> add(AccountMovement(key, cursor.getLong(9), inMinor = amount))
                cursor.getString(1) == MpesaTransactionType.REVERSAL.name || direction == MoneyDirection.NEUTRAL.name ||
                    direction == MoneyDirection.INCOME.name -> add(AccountMovement(key, at, inMinor = amount))
                !waiting -> add(AccountMovement(key, at,
                    outMinor = if (direction == MoneyDirection.TRANSFER.name && to == accountId) fee else Math.addExact(amount, fee)))
            }
        }
    } }

    companion object {
        const val SOURCE_KIND = "unseen_money"
        const val LABEL = "Arrived without a message"
        internal const val CORRECTION_MS = 30L * 60_000L
        private fun prefix(accountId: String) = "$SOURCE_KIND|$accountId|"
    }
}

/** A gap nobody has named yet: it already counts as money in, and Review asks what it was. */
internal val StoredTransaction.isUnansweredGap: Boolean
    get() = sourceKind == UnseenMoneyStore.SOURCE_KIND && reviewState == ReviewState.AUTO_CLASSIFIED.name &&
        direction == MoneyDirection.INCOME.name && category == TransactionCategory.UNCATEGORIZED.name
