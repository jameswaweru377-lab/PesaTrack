package com.kedevjimmy.pesatrack.data.local

import android.content.Context
import com.kedevjimmy.pesatrack.domain.model.AccountType
import com.kedevjimmy.pesatrack.domain.model.CheckedMoney
import com.kedevjimmy.pesatrack.domain.model.MoneyAccount
import com.kedevjimmy.pesatrack.domain.rules.BalancePresentationPolicy

/** A balance the person read from their bank. [hadMinor] is what PesaTrack had just before it, or null when it had nothing. */
data class BalanceCheckRecord(val atMs: Long, val balanceMinor: Long, val hadMinor: Long?) {
    /** Below zero when the bank had less than PesaTrack. Null when there is nothing to compare. */
    val differenceMinor: Long? = hadMinor?.let { had -> CheckedMoney.orNull { CheckedMoney.subtract(balanceMinor, had) } }
}

/**
 * The balances a person has confirmed or corrected. What PesaTrack had is worked out from the ledger each time, so
 * a payment that is added or read late explains its part of an older difference.
 */
class BalanceChecks(context: Context) {
    private val app = context.applicationContext
    private val database = PesaTrackDatabase.get(app)

    /** When each account was last checked. An account that never was is missing. */
    fun lastChecked(): Map<String, Long> = synchronized(CanonicalStoreLock.monitor) {
        database.readableDatabase.rawQuery("""
            SELECT account_id, MAX(observed_at_epoch_ms) FROM account_balance_observations
            WHERE source_kind='user_balance_check' AND account_id IS NOT NULL GROUP BY account_id
        """.trimIndent(), null).use { cursor -> buildMap { while (cursor.moveToNext()) put(cursor.getString(0), cursor.getLong(1)) } }
    }

    /** Newest first. A balance typed again within minutes replaces the one before it: that was a typing mistake. */
    fun history(account: MoneyAccount): List<BalanceCheckRecord> = synchronized(CanonicalStoreLock.monitor) {
        val typed = database.readableDatabase.rawQuery("""
            SELECT observed_at_epoch_ms, balance_minor FROM account_balance_observations
            WHERE account_id=? AND source_kind='user_balance_check' ORDER BY observed_at_epoch_ms DESC, id DESC LIMIT $LIMIT
        """.trimIndent(), arrayOf(account.id)).use { cursor -> buildList {
            while (cursor.moveToNext()) add(cursor.getLong(0) to cursor.getLong(1))
        } }.asReversed()
        val checks = mutableListOf<BalanceCheckRecord>()
        typed.forEach { (at, balance) ->
            val mistaken = checks.lastOrNull()?.takeIf { at - it.atMs <= UnseenMoneyStore.CORRECTION_MS }
            val before = hadBefore(account, at)
            // The mistaken balance was never true, so its own starting point is kept and only what moved since is added.
            val had = if (mistaken == null || before?.fromMs != mistaken.atMs) before?.minor else mistaken.hadMinor?.let { start ->
                CheckedMoney.orNull { CheckedMoney.add(start, CheckedMoney.subtract(before.minor, mistaken.balanceMinor)) }
            }
            if (mistaken != null) checks.removeAt(checks.lastIndex)
            checks += BalanceCheckRecord(at, balance, had)
        }
        checks.asReversed()
    }

    private class Before(val minor: Long, val fromMs: Long)

    private fun hadBefore(account: MoneyAccount, atMs: Long): Before? {
        val snapshot = PaydaySnapshotStore.get(app).currentAccountSnapshot(account, atMs - 1)
        // A balance worked backwards from a later one is not what PesaTrack had at the time.
        val from = snapshot.referenceEpochMs?.takeIf { it < atMs } ?: return null
        val shown = BalancePresentationPolicy.savingsBalance(snapshot.balanceMinor, account.type == AccountType.SAVINGS,
            snapshot.quality == PaydayBalanceQuality.RECONSTRUCTED) ?: return null
        val minor = if (account.id != AccountStore.DEFAULT_MPESA_ID) shown
            else CheckedMoney.orNull { CheckedMoney.subtract(shown, addedAfterwards(account.id, from, atMs)) } ?: return null
        return Before(minor, from)
    }

    /** M-Pesa's balance is the one in its messages, so a payment the person adds to explain a check is taken off here. */
    private fun addedAfterwards(accountId: String, fromMs: Long, checkMs: Long): Long = database.readableDatabase.rawQuery("""
        SELECT amount_minor FROM transactions WHERE account_id=? AND source_kind='manual_entry' AND direction='EXPENSE'
          AND review_state!='EXCLUDED' AND occurred_at_epoch_ms > CAST(? AS INTEGER) AND occurred_at_epoch_ms < CAST(? AS INTEGER)
          AND created_at_epoch_ms >= CAST(? AS INTEGER)
    """.trimIndent(), arrayOf(accountId, fromMs.toString(), checkMs.toString(), checkMs.toString())).use { cursor ->
        var total = 0L
        while (cursor.moveToNext()) total = CheckedMoney.add(total, cursor.getLong(0))
        total
    }

    private companion object {
        // shortcut: the newest 60 checks are listed, page them if anyone ever passes that
        const val LIMIT = 60
    }
}
