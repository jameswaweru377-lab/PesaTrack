package com.kedevjimmy.pesatrack.ingestion

import android.content.Context
import android.provider.Telephony
import com.kedevjimmy.pesatrack.data.local.AccountStore
import com.kedevjimmy.pesatrack.data.local.LedgerUpdateBus
import com.kedevjimmy.pesatrack.data.local.PayCycleStore
import com.kedevjimmy.pesatrack.data.local.RuleStore
import com.kedevjimmy.pesatrack.domain.interpretation.TaughtMessageFormat
import com.kedevjimmy.pesatrack.domain.interpretation.TaughtMessages
import com.kedevjimmy.pesatrack.domain.interpretation.TaughtWording
import com.kedevjimmy.pesatrack.domain.rules.OwnAccountTransferDetector
import com.kedevjimmy.pesatrack.domain.rules.SmartRuleEngine

data class UnreadMessage(val sender: String, val body: String, val receivedAtEpochMs: Long)

/**
 * Money messages in the phone's inbox that nothing reads yet. Only senders the person already trusts are
 * opened, and the text is never saved here.
 */
class UnreadMessageInbox(context: Context) {
    private val app = context.applicationContext

    /** The newest message of each wording, newest first. Throws SecurityException without SMS consent. */
    fun recent(nowEpochMs: Long, isCancelled: () -> Boolean = { false }): List<UnreadMessage> {
        val rules = RuleStore.get(app).listRules(enabledOnly = true)
        val accounts = AccountStore.get(app).listAccounts()
        val found = LinkedHashMap<String, UnreadMessage>()
        scan(nowEpochMs, "DESC", isCancelled) { sender, body, at ->
            if (TaughtMessages.isUnread(sender, body) && PartnerReceipt.parse(sender, body) == null &&
                SmartRuleEngine.matchNotification(sender, body, rules) == null &&
                OwnAccountTransferDetector.matchConfiguredNotification(sender, body, accounts) == null) {
                found.putIfAbsent("$sender|${TaughtWording.mask(body)}", UnreadMessage(sender, body, at))
            }
            found.size < MAX_MESSAGES
        }
        return found.values.toList()
    }

    /** Adds the recent payments this one lesson reads, and nothing else. Safe to run again. */
    fun addPast(format: TaughtMessageFormat, nowEpochMs: Long): Int {
        var added = 0
        var changed = false
        LedgerUpdateBus.processingStarted()
        try {
            scan(nowEpochMs, "ASC", { false }) { sender, body, at ->
                if (format.read(sender, body) != null) {
                    val result = FinancialMessageIngestionCoordinator.get(app).ingest(
                        title = sender, body = body, sourcePackage = null,
                        sourceKind = HistoricalSmsImporter.SOURCE_HISTORICAL_FINANCIAL_MESSAGE,
                        receivedAtEpochMs = at, rebuildPayCycles = false
                    )
                    added += result.insertedTransactions
                    changed = changed || result.changed
                }
                true
            }
        } finally {
            try { if (changed) PayCycleStore.get(app).rebuild() }
            finally { LedgerUpdateBus.processingFinished(changed) }
        }
        return added
    }

    private fun scan(now: Long, order: String, isCancelled: () -> Boolean, onMessage: (String, String, Long) -> Boolean) {
        SelectiveSmsInboxReader(app).scan(
            selection = "${Telephony.Sms.DATE} >= ?",
            selectionArgs = arrayOf((now - DAYS * 86_400_000L).toString()),
            sortOrder = "${Telephony.Sms.DATE} $order",
            isCancelled = isCancelled
        ) { row, _ ->
            val sender = row.sender?.trim()
            val body = row.body?.trim()
            if (sender.isNullOrEmpty() || body.isNullOrEmpty() || row.receivedAtEpochMs <= 0L) true
            else onMessage(sender, body, row.receivedAtEpochMs)
        }
    }

    companion object {
        const val DAYS = 90
        private const val MAX_MESSAGES = 20
    }
}
