package com.kedevjimmy.pesatrack.ingestion

import android.content.Context
import android.provider.BaseColumns
import android.provider.Telephony
import com.kedevjimmy.pesatrack.data.local.AccountStore
import com.kedevjimmy.pesatrack.data.local.CanonicalStoreLock
import com.kedevjimmy.pesatrack.data.local.EverydayMoneyStore
import com.kedevjimmy.pesatrack.data.local.PaydaySnapshotStore
import com.kedevjimmy.pesatrack.data.local.PesaTrackDatabase
import com.kedevjimmy.pesatrack.data.local.RuleStore
import com.kedevjimmy.pesatrack.data.local.SmsAccessConsentStore
import com.kedevjimmy.pesatrack.data.local.TransactionStore
import com.kedevjimmy.pesatrack.domain.ingestion.TransactionDateResolver
import com.kedevjimmy.pesatrack.domain.interpretation.*
import com.kedevjimmy.pesatrack.domain.model.MoneyDirection
import com.kedevjimmy.pesatrack.domain.model.MpesaTransactionType
import com.kedevjimmy.pesatrack.domain.model.TransactionCategory
import com.kedevjimmy.pesatrack.domain.rules.*
import kotlin.math.abs

/** A money message nothing could read, or one that was read but could not be saved ([setAside]). The text stays in the phone's inbox and is never saved here. */
data class SkippedMessage(val sender: String, val body: String, val atEpochMs: Long, val balanceMinor: Long?,
    val setAside: Boolean = false) {
    val key: String get() = "msg:$atEpochMs:${body.hashCode()}"
}

/** [messagesRead] is false when the person has not let PesaTrack read messages, [canAdd] while their M-Pesa account is switched off. */
data class MoneyCheck(val gaps: List<BalanceGap>, val skipped: List<SkippedMessage>, val messagesRead: Boolean, val balancesCompared: Int,
    val canAdd: Boolean) {
    /** The unread messages that arrived where the balance stops adding up. */
    fun near(gap: BalanceGap) = skipped.filter { it.atEpochMs in gap.fromEpochMs..gap.toEpochMs + 60_000L }
}

/**
 * Looks for M-Pesa balances that do not follow from the payments saved, and for money messages that were skipped.
 * Looking changes nothing in the ledger; only [add] does.
 */
class MoneyCheckReader(context: Context) {
    private val app = context.applicationContext
    private val hidden = app.getSharedPreferences("money_check", Context.MODE_PRIVATE)

    fun read(nowEpochMs: Long, isCancelled: () -> Boolean = { false }): MoneyCheck {
        val since = nowEpochMs - DAYS * 86_400_000L
        val read = SmsAccessConsentStore.canRead(app)
        val skipped = if (read) skipped(since, isCancelled) else emptyList()
        val (stated, loose, uncertain) = synchronized(CanonicalStoreLock.monitor) { Triple(stated(since), loose(since), uncertain(since)) }
        val balances = stated + skipped.filter { it.atEpochMs >= since }
            .mapNotNull { message -> message.balanceMinor?.let { StatedBalance(message.atEpochMs, it, 0L) } }
        val done = hidden.all.keys
        return MoneyCheck(BalanceChain.gaps(balances, loose, uncertain).filter { it.key !in done }.sortedByDescending { it.toEpochMs },
            skipped.filter { it.key !in done }.sortedByDescending { it.atEpochMs }, read, balances.size,
            EverydayMoneyStore(app).ownedAccounts().any { it.id == MPESA })
    }

    fun hide(key: String) = hidden.edit().putBoolean(key, true).apply()

    /**
     * Saves [gap] as one M-Pesa payment the person named. It sits just before the balance that already includes it.
     * The M-Pesa balance itself only ever comes from M-Pesa's own messages. False when it was added before.
     */
    fun add(gap: BalanceGap, name: String): Boolean = EverydayMoneyStore(app).addEntry(gap.key, MPESA, abs(gap.differenceMinor),
        gap.toEpochMs - 1, name, TransactionCategory.OTHER.name, income = gap.differenceMinor > 0L)

    private fun stated(since: Long): List<StatedBalance> {
        val payments = PesaTrackDatabase.get(app).readableDatabase.rawQuery("""
            SELECT occurred_at_epoch_ms, balance_minor, type, direction, amount_minor, fee_minor,
                   COALESCE(fuliza_financed_minor,0) + COALESCE(fuliza_access_fee_minor,0)
            FROM transactions WHERE account_id=? AND balance_minor IS NOT NULL AND occurred_at_epoch_ms >= CAST(? AS INTEGER)
              AND ${PaydaySnapshotStore.OWN_BALANCE} ORDER BY id
        """.trimIndent(), arrayOf(MPESA, since.toString())).use { row -> buildList {
            while (row.moveToNext()) {
                val move = when {
                    row.getLong(6) > 0L || row.getString(2) == MpesaTransactionType.REVERSAL.name ||
                        row.getString(3) == MoneyDirection.NEUTRAL.name -> null
                    else -> signed(row.getString(3), row.getLong(4), row.getLong(5))
                }
                add(StatedBalance(row.getLong(0), row.getLong(1), move))
            }
        } }
        // A message can also leave its balance alone, for instance when the payment belongs to another account.
        val alone = PesaTrackDatabase.get(app).readableDatabase.rawQuery("""
            SELECT observed_at_epoch_ms, balance_minor FROM account_balance_observations
            WHERE account_id=? AND source_kind!='user_balance_check' AND observed_at_epoch_ms >= CAST(? AS INTEGER) ORDER BY id
        """.trimIndent(), arrayOf(MPESA, since.toString())).use { row -> buildList {
            while (row.moveToNext()) add(StatedBalance(row.getLong(0), row.getLong(1), 0L))
        } }.filter { seen -> payments.none { it.balanceMinor == seen.balanceMinor && it.atEpochMs / 60_000L == seen.atEpochMs / 60_000L } }
        return payments + alone
    }

    /** Payments with no M-Pesa balance of their own, and money another account moved here. */
    private fun loose(since: Long): List<LooseMove> = PesaTrackDatabase.get(app).readableDatabase.rawQuery("""
        SELECT occurred_at_epoch_ms, direction, amount_minor, fee_minor, account_id FROM transactions
        WHERE review_state!='EXCLUDED' AND occurred_at_epoch_ms >= CAST(? AS INTEGER) AND (
          (account_id=? AND balance_minor IS NULL) OR (linked_account_id=? AND account_id!=? AND direction='TRANSFER'))
    """.trimIndent(), arrayOf(since.toString(), MPESA, MPESA, MPESA)).use { row -> buildList {
        while (row.moveToNext()) add(LooseMove(row.getLong(0),
            if (row.getString(4) == MPESA) signed(row.getString(1), row.getLong(2), row.getLong(3)) else row.getLong(2)))
    } }

    /** Fuliza, loans, investments and movements still in question: how much left M-Pesa is not certain there. */
    private fun uncertain(since: Long): List<Long> = PesaTrackDatabase.get(app).readableDatabase.rawQuery("""
        SELECT occurred_at_epoch_ms FROM debt_events WHERE (linked_transaction_id IS NULL OR debt_account_id LIKE 'debt-fuliza%') AND occurred_at_epoch_ms >= CAST(?1 AS INTEGER)
        UNION ALL SELECT occurred_at_epoch_ms FROM investment_events WHERE linked_transaction_id IS NULL AND occurred_at_epoch_ms >= CAST(?1 AS INTEGER)
        UNION ALL SELECT occurred_at_epoch_ms FROM financial_events WHERE linked_transaction_id IS NULL AND occurred_at_epoch_ms >= CAST(?1 AS INTEGER)
          AND 'provider:SAFARICOM_MPESA' IN (source_entity_key, destination_entity_key)
    """.trimIndent(), arrayOf(since.toString())).use { row -> buildList { while (row.moveToNext()) add(row.getLong(0)) } }

    private fun signed(direction: String, amount: Long, fee: Long) =
        if (direction == MoneyDirection.INCOME.name) amount - fee else -(amount + fee)

    private fun skipped(since: Long, isCancelled: () -> Boolean): List<SkippedMessage> {
        val rules = RuleStore.get(app).listRules(enabledOnly = true)
        val accounts = AccountStore.get(app).listAccounts()
        val store = TransactionStore.get(app)
        val kept = SetAsideMessages(app)
        // One that was set aside is shown however old it is.
        val older = kept.ids().take(MAX_MESSAGES).joinToString(",")
        val found = mutableListOf<SkippedMessage>()
        SelectiveSmsInboxReader(app).scan(
            selection = "${Telephony.Sms.DATE} >= ? OR ${BaseColumns._ID} IN ($older)", selectionArgs = arrayOf(since.toString()),
            sortOrder = "${Telephony.Sms.DATE} DESC", isCancelled = isCancelled
        ) { row, _ ->
            val sender = row.sender?.trim().orEmpty()
            val body = row.body?.trim().orEmpty()
            if (sender.isNotEmpty() && body.isNotEmpty() && row.receivedAtEpochMs > 0L &&
                SkippedMessagePolicy.code(body)?.let(store::findByTransactionCode) == null) {
                val setAside = kept.has(row.id, row.receivedAtEpochMs)
                val reading = if (setAside) null else unread(sender, body)
                val skipped = setAside || reading != null && PartnerReceipt.parse(sender, body) == null &&
                    !PartnerReceipt.confirmsWalletPayment(sender, body) && SmartRuleEngine.matchNotification(sender, body, rules) == null &&
                    OwnAccountTransferDetector.matchConfiguredNotification(sender, body, accounts) == null &&
                    reading.transactionCode?.let(store::findByTransactionCode) == null
                if (skipped) found += SkippedMessage(sender, body, TransactionDateResolver.resolve(reading?.occurredAtText, row.receivedAtEpochMs),
                    SkippedMessagePolicy.mpesaBalance(sender, body), setAside)
            }
            found.size < MAX_MESSAGES
        }
        return found
    }

    /** One message that breaks the reader must not hide the others. If it was never saved, the importer has set it aside. */
    private fun unread(sender: String, body: String) = try { SkippedMessagePolicy.unread(sender, body) } catch (failure: Exception) {
        if (!SetAsideMessages.isAboutOneMessage(failure)) throw failure
        null
    }

    companion object {
        const val DAYS = 30
        private const val MAX_MESSAGES = 30
        private const val MPESA = AccountStore.DEFAULT_MPESA_ID
    }
}
