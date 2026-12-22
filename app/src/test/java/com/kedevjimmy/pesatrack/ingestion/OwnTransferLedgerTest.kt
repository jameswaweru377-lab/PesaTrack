package com.kedevjimmy.pesatrack.ingestion

import android.app.Application
import android.content.ContentValues
import android.content.Context
import com.kedevjimmy.pesatrack.data.local.AccountOwnershipConsentStore
import com.kedevjimmy.pesatrack.data.local.AccountStore
import com.kedevjimmy.pesatrack.data.local.FinancialUnderstandingStore
import com.kedevjimmy.pesatrack.data.local.OwnedTransferReviewStore
import com.kedevjimmy.pesatrack.data.local.PaydaySnapshotStore
import com.kedevjimmy.pesatrack.data.local.PesaTrackDatabase
import com.kedevjimmy.pesatrack.data.local.TransactionStore
import com.kedevjimmy.pesatrack.domain.evidence.TransferClue
import com.kedevjimmy.pesatrack.domain.evidence.TransferDecisionResult
import com.kedevjimmy.pesatrack.domain.evidence.TransferPairDecision
import com.kedevjimmy.pesatrack.domain.model.AccountType
import java.time.Instant
import java.util.TimeZone
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** Invented messages from the inbox to the ledger, in an isolated database. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, manifest = Config.NONE, sdk = [28])
class OwnTransferLedgerTest {
    private lateinit var context: Context
    private val zone = TimeZone.getDefault()
    private val sentAt = Instant.parse("2026-09-28T18:54:00Z").toEpochMilli()
    private val sent = Triple("MPESA", sentAt, "TST12ABC45 Confirmed. Ksh4,000.00 sent to KCB Paybill AC for account 1234567890 on 28/9/26 at 9:54 PM New M-PESA balance is Ksh2,500.00. Transaction cost, Ksh34.00.")
    private val arrived = Triple("KCB", sentAt + 240_000L, "KES 4,000.00 received from AMINA OTIENO on 28/09/2026 at 09:58 PM.")

    @Before fun setup() {
        TimeZone.setDefault(TimeZone.getTimeZone("Africa/Nairobi"))
        context = RuntimeEnvironment.getApplication()
        resetIngestionStores()
        context.deleteDatabase("pesatrack.db")
        settings().edit().clear().putString("profile_name", "Amina Wanjiru Otieno").commit()
    }

    @After fun cleanup() {
        settings().edit().clear().commit()
        resetIngestionStores()
        context.deleteDatabase("pesatrack.db")
        TimeZone.setDefault(zone)
    }

    private fun settings() = context.getSharedPreferences("pesatrack_preferences", Context.MODE_PRIVATE)
    private fun ledger() = TransactionStore.get(context).transactionsBetween(0L, Long.MAX_VALUE)
    private fun own(vararg ids: String) = ids.forEach { AccountOwnershipConsentStore(context).recordConsent(it, true) }

    private fun receive(vararg messages: Triple<String, Long, String>) = messages.forEach { (sender, at, body) ->
        FinancialMessageIngestionCoordinator.get(context).ingest(title = sender, body = body, sourcePackage = null,
            sourceKind = HistoricalSmsImporter.SOURCE_HISTORICAL_FINANCIAL_MESSAGE, receivedAtEpochMs = at, rebuildPayCycles = false)
    }

    private fun countsOnce(vararg messages: Triple<String, Long, String>) {
        val store = OwnedTransferReviewStore(context)
        receive(*messages)
        assertTrue("Never asked before both accounts are confirmed", store.pendingCandidates().isEmpty())
        // Setup confirms the accounts it saw, then the messages are read again.
        listOf("provider:SAFARICOM_MPESA", "provider:KENYAN_BANK_KCB").forEach {
            assertNotNull(it, FinancialUnderstandingStore.get(context).confirmEntityOwned(it))
        }
        receive(*messages)
        assertEquals("Two messages, two rows", listOf("EXPENSE", "INCOME"), ledger().map { it.direction }.sorted())
        val before = TransactionStore.get(context).activitySnapshot(sentAt).summary
        assertEquals("A bank credit is money in, but not proven income", 0L, before.incomeMinor)
        assertEquals("Only the fee left your accounts", -3_400L, before.netMinor)
        val question = store.pendingCandidates().single()
        assertEquals(setOf(TransferClue.ACCOUNT_NAMED, TransferClue.OWN_NAME), question.clues)
        assertEquals(TransferDecisionResult.APPLIED, store.decide(question, TransferPairDecision.CONFIRMED))

        val summary = TransactionStore.get(context).activitySnapshot(sentAt).summary
        assertEquals(0L, summary.incomeMinor)
        assertEquals(0L, summary.spentMinor)
        assertEquals(400_000L, summary.transferMinor)
        assertEquals(3_400L, summary.feesMinor)
        assertEquals(-3_400L, summary.netMinor)
        receive(sent, arrived)
        assertEquals("Reading the same messages again adds nothing", 2, ledger().size)
        assertTrue(store.pendingCandidates().isEmpty())

        assertTrue(store.undoConfirmedPair(question.source.id))
        assertEquals(listOf("EXPENSE", "INCOME"), ledger().map { it.direction }.sorted())
        assertTrue("An undone match is not suggested again", store.pendingCandidates().isEmpty())
    }

    @Test fun mpesaToBankCountsOnceWhenMpesaArrivesFirst() = countsOnce(sent, arrived)
    @Test fun mpesaToBankCountsOnceWhenTheBankArrivesFirst() = countsOnce(arrived, sent)

    private fun confirmBank() {
        assertNotNull(FinancialUnderstandingStore.get(context).confirmEntityOwned("provider:KENYAN_BANK_KCB"))
    }

    private fun alert(at: Long, body: String) {
        FinancialMessageIngestionCoordinator.get(context).ingest(title = "KCB", body = body, sourcePackage = "com.sample.bank",
            sourceKind = MpesaNotificationListenerService.SOURCE_FINANCIAL_NOTIFICATION, receivedAtEpochMs = at, rebuildPayCycles = false)
    }

    private fun moneyIn() = ledger().filter { it.direction == "INCOME" && it.reviewState != "EXCLUDED" }.sumOf { it.amountMinor }

    @Test fun oneReceiptSeenByMessageAndByAppAlertCountsOnce() {
        receive(arrived)
        confirmBank()
        receive(arrived)
        val alertBody = "You have received KES 4,000.00 from AMINA W OTIENO."
        repeat(2) { alert(arrived.second + 30_000L, alertBody); receive(arrived) }
        assertEquals("Both copies are kept", 2, ledger().size)
        assertEquals(400_000L, moneyIn())

        val store = TransactionStore.get(context)
        val open = store.activitySnapshot(sentAt)
        assertEquals("Activity counts it once while the question is open", 400_000L, open.summary.cashReceiptsMinor)
        assertEquals(400_000L, open.trustedTransactions.single().amountMinor)
        assertEquals(1, open.possibleDuplicates.size)
        val question = store.activityReviewOverview(performMaintenance = false).possibleDuplicates.single()
        assertTrue(store.resolvePossibleDuplicate(question.key, true, question.first, question.second))
        assertEquals("The counted copy is the one kept", 400_000L, moneyIn())
        alert(arrived.second + 30_000L, alertBody)
        assertEquals(400_000L, moneyIn())
    }

    @Test fun twoPeopleSendingTheSameAmountBothCount() {
        receive(arrived)
        confirmBank()
        receive(arrived)
        alert(arrived.second + 30_000L, "You have received KES 4,000.00 from JOHN KAMAU.")
        assertEquals(800_000L, moneyIn())
    }

    @Test fun readingAgainCorrectsAnOldNeutralReceiptButNotYourOwnDecision() {
        receive(arrived)
        confirmBank()
        receive(arrived)
        val db = PesaTrackDatabase.get(context).writableDatabase
        // How the last version saved it.
        db.execSQL("UPDATE transactions SET direction='NEUTRAL', review_state='AUTO_CLASSIFIED'")
        repeat(2) { receive(arrived) }
        assertEquals("INCOME", ledger().single().direction)
        for (state in listOf("USER_CLASSIFIED", "EXCLUDED")) {
            db.execSQL("UPDATE transactions SET direction='NEUTRAL', review_state=?", arrayOf(state))
            receive(arrived)
            assertEquals(state, "NEUTRAL", ledger().single().direction)
            assertEquals(state, ledger().single().reviewState)
        }
    }

    private fun row(id: Long, account: String, direction: String, at: Long, name: String?, code: String? = null, quotes: String? = null) {
        val db = PesaTrackDatabase.get(context).writableDatabase
        db.insertOrThrow("transactions", null, ContentValues().apply {
            put("id", id); put("fingerprint", "own-transfer-$id"); put("transaction_code", code); put("type", "OTHER")
            put("amount_minor", 10_000L); put("fee_minor", if (direction == "EXPENSE") 100L else 0L); put("counterparty", name)
            put("occurred_at_epoch_ms", at); put("received_at_epoch_ms", at); put("created_at_epoch_ms", at)
            put("source_kind", "sms"); put("direction", direction); put("category", "UNCATEGORIZED")
            put("review_state", "NEEDS_REVIEW"); put("account_id", account)
        })
        if (quotes != null) db.insertOrThrow("transaction_external_references", null, ContentValues().apply {
            put("transaction_id", id); put("reference_value", quotes); put("source_kind", "sms"); put("observed_at_epoch_ms", at)
        })
    }

    @Test fun moneyReachesTheSecondBankOnlyWhenItsOwnMessageSaysSo() {
        val accounts = AccountStore.get(context)
        val one = accounts.save("Sample One", AccountType.BANK)
        val two = accounts.save("Sample Two", AccountType.BANK)
        listOf(one.id to 50_000L, two.id to 7_000L).forEach { (id, balance) ->
            PesaTrackDatabase.get(context).writableDatabase.insertOrThrow("account_balance_observations", null, ContentValues().apply {
                put("observation_key", "start-$id"); put("entity_key", "account:$id"); put("account_id", id); put("balance_minor", balance)
                put("confidence", "HIGH"); put("observed_at_epoch_ms", 500L); put("source_kind", "sms"); put("created_at_epoch_ms", 500L)
            })
        }
        row(1, one.id, "EXPENSE", 1_000L, "AMINA OTIENO")
        row(2, two.id, "INCOME", 5_000L, "AMINA WANJIRU OTIENO")
        own(one.id, two.id)
        val store = OwnedTransferReviewStore(context)
        assertEquals(TransferDecisionResult.APPLIED, store.decide(store.pendingCandidates().single(), TransferPairDecision.CONFIRMED))

        fun balance(id: String, at: Long) = PaydaySnapshotStore.get(context)
            .currentAccountSnapshot(accounts.listAccounts().single { it.id == id }, at).balanceMinor
        assertEquals(39_900L, balance(one.id, 2_000L))
        assertEquals("Still on its way", 7_000L, balance(two.id, 2_000L))
        assertEquals(17_000L, balance(two.id, 5_000L))
        assertEquals(17_000L, balance(two.id, 9_000L))
        assertEquals(39_900L, balance(one.id, 9_000L))
    }

    @Test fun aConfirmedNameIsRecognisedNextTimeAndForgottenWhenUndone() {
        val accounts = AccountStore.get(context)
        val one = accounts.save("Sample One", AccountType.BANK).id
        val two = accounts.save("Sample Two", AccountType.BANK).id
        own(one, two)
        val store = OwnedTransferReviewStore(context)
        val month = 2_592_000_000L
        row(1, one, "EXPENSE", 1_000L, "COLLECTIONS HUB 4471", code = "ONECODE001")
        row(2, two, "INCOME", 2_000L, null, quotes = "ONECODE001")
        row(3, one, "EXPENSE", month, "COLLECTIONS HUB 4471", code = "ONECODE777")
        row(4, two, "INCOME", month + 60_000L, null)

        val first = store.pendingCandidates().single()
        assertEquals("1:2", first.pairKey)
        store.decide(first, TransferPairDecision.CONFIRMED)
        val next = store.pendingCandidates().single()
        assertEquals("3:4", next.pairKey)
        assertEquals(setOf(TransferClue.LEARNED), next.clues)
        assertTrue(store.undoConfirmedPair(1))
        assertTrue(store.pendingCandidates().isEmpty())
    }
}
