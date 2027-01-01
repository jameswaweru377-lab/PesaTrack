package com.kedevjimmy.pesatrack.data.local

import android.app.Application
import android.content.Context
import com.kedevjimmy.pesatrack.domain.everyday.StatementActivityLine
import com.kedevjimmy.pesatrack.domain.everyday.StatementActivityProof
import com.kedevjimmy.pesatrack.ingestion.FinancialMessageIngestionCoordinator
import com.kedevjimmy.pesatrack.ingestion.HistoricalSmsImporter
import com.kedevjimmy.pesatrack.ingestion.resetIngestionStores
import com.kedevjimmy.pesatrack.ui.StatementSamples
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** One payment on a statement and in a message stays one payment. Everything here is invented. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, manifest = Config.NONE, sdk = [28])
class StatementToActivityTest {
    private lateinit var context: Context
    private val samples by lazy { StatementSamples(context) }
    private val code = "TST45DUP01"
    private val at by lazy { samples.at(9, 28, 19) }

    @Before fun setup() {
        reset()
        // The standard wallet exists once a message has been read.
        message("TST45OTH01", 90, samples.at(9, 1, 19), fee = 0)
        AccountOwnershipConsentStore(context).recordConsent(AccountStore.DEFAULT_MPESA_ID, true)
    }
    @After fun reset() {
        context = RuntimeEnvironment.getApplication(); resetIngestionStores()
        context.deleteDatabase("pesatrack.db"); context.deleteDatabase("pesatrack_statement_activity.db")
    }

    private fun message(code: String = this.code, shillings: Int = 650, time: Long = at, fee: Int = 7) =
        FinancialMessageIngestionCoordinator.get(context).ingest("MPESA",
            "$code Confirmed. Ksh $shillings.00 sent to SAMPLE FRIEND 0700000002 on 28/9/26 at 7:00 PM. New M-PESA balance is Ksh 950.00. Transaction cost, Ksh $fee.00.",
            null, HistoricalSmsImporter.SOURCE_HISTORICAL_FINANCIAL_MESSAGE, time, rebuildPayCycles = false)

    private fun line(row: Int, text: String, shillings: Long, code: String = this.code) =
        StatementActivityLine(1, row, code, at, text, maxOf(0, shillings) * 100, maxOf(0, -shillings) * 100, 950_00)
    private val sent get() = line(1, "Customer Transfer to - 0700***002 SAMPLE FRIEND", -650)
    private val charge get() = line(2, "SAMPLE FRIEND Customer Transfer of Funds Charge", -7)

    private fun paper(wallet: String, vararg lines: StatementActivityLine) =
        StatementActivityStore(context).save(wallet, lines.toList(), StatementActivityProof(lines.size, lines.size, true))
    private fun found() = StatementActivityStore(context).searchForReceivables("SAMPLE FRIEND").rows
    private fun add(shillings: Long) = EverydayMoneyStore(context).importStatementLines(listOf(found().first { it.signedMinor == shillings * 100 }))
    private fun payments() = TransactionStore.get(context).transactionsBetween(0, Long.MAX_VALUE).filter { it.transactionCode != "TST45OTH01" }
    private fun only() = payments().single()

    @Test fun aMessageReadAfterTheStatementJoinsThePaymentAlreadyAdded() {
        paper(AccountStore.DEFAULT_MPESA_ID, sent)
        add(-650); val id = only().id
        repeat(2) { message() }
        assertEquals(listOf(id, 650_00L, 7_00L, code), only().let { listOf(it.id, it.amountMinor, it.feeMinor, it.transactionCode) })
        assertEquals("SAMPLE FRIEND", only().counterparty?.uppercase())
        assertEquals(listOf(false), EvidenceJournalStore.sourcesFor(context, id).map { it.needsReview })
    }

    @Test fun anotherWalletStillMeansTheSamePayment() {
        paper(samples.wallet.id, sent)
        message()
        assertThrows(IllegalArgumentException::class.java) { add(-650) }
        assertEquals(code, only().transactionCode)
    }

    @Test fun twoStatementsOfDifferentWalletsAddItOnce() {
        paper(samples.wallet.id, sent); add(-650)
        val other = EverydayMoneyStore(context).preview(AccountStore.DEFAULT_MPESA_ID,
            listOf(com.kedevjimmy.pesatrack.domain.everyday.StatementRow(at, sent.description, -650_00, code)))
        assertEquals(listOf(true), other.map { it.duplicate })
    }

    @Test fun whatThePersonChoseIsKept() {
        paper(AccountStore.DEFAULT_MPESA_ID, sent)
        add(-650)
        PesaTrackDatabase.get(context).writableDatabase.execSQL("UPDATE transactions SET category='RENT', review_state='USER_CLASSIFIED', counterparty='My own name' WHERE id=${only().id}")
        message()
        assertEquals(listOf("RENT", "USER_CLASSIFIED", "My own name", code), only().let { listOf(it.category, it.reviewState, it.counterparty, it.transactionCode) })
    }

    @Test fun aChargeIsCountedOnceInEitherOrder() {
        paper(AccountStore.DEFAULT_MPESA_ID, sent, charge)
        add(-650); add(-7)
        repeat(2) { message() }
        assertEquals(657_00L, payments().sumOf { it.amountMinor + it.feeMinor })
        reset(); setup()
        paper(AccountStore.DEFAULT_MPESA_ID, sent, charge)
        message()
        assertThrows(IllegalArgumentException::class.java) { add(-7) }
        assertEquals(657_00L, payments().sumOf { it.amountMinor + it.feeMinor })
    }

    @Test fun anotherPaymentOfTheSameAmountStaysSeparate() {
        paper(AccountStore.DEFAULT_MPESA_ID, sent)
        add(-650)
        message(code = "TST45DUP02")
        assertEquals(2, payments().size)
    }

    @Test fun theOtherSideOfAMoveIsNeverAddedWithoutAsking() {
        message()
        val store = EverydayMoneyStore(context)
        val check = store.preview(AccountStore.DEFAULT_MPESA_ID, listOf(com.kedevjimmy.pesatrack.domain.everyday.StatementRow(at, "Sample deposit", 650_00, code))).single()
        assertEquals(false to true, check.duplicate to check.possibleMatch)
    }

    @Test fun aTickedListIsAddedWholeOrNotAtAll() {
        val later = line(3, "Customer Transfer to - 0700***002 SAMPLE FRIEND", -300, "TST45DUP03")
        paper(AccountStore.DEFAULT_MPESA_ID, sent, later)
        message()
        val store = EverydayMoneyStore(context)
        assertEquals(listOf(true, false), found().sortedBy { it.signedMinor }.let { lines -> store.previewStatementLines(lines).map { it.duplicate } })
        assertThrows(IllegalArgumentException::class.java) { store.importStatementLines(found()) }
        assertEquals("Nothing is half added", 1, payments().size)
        assertEquals(1, store.importStatementLines(found().filter { it.signedMinor == -300_00L }))
        assertEquals(2, payments().size)
    }

    @Test fun aLikelyMatchIsAddedOnlyAfterThePersonComparedIt() {
        // The same amount on the same day under another code.
        message(code = "TST45DUP02")
        paper(AccountStore.DEFAULT_MPESA_ID, line(1, sent.description, -650, "TST45DUP04"))
        val store = EverydayMoneyStore(context)
        assertEquals(listOf(true), store.previewStatementLines(found()).map { it.possibleMatch })
        assertThrows(IllegalArgumentException::class.java) { store.importStatementLines(found()) }
        assertEquals(listOf("TST45DUP02"), store.lookAlikes(store.previewStatementLines(found()).single().row).map { it.transactionCode })
        assertEquals(1, store.importStatementLines(found(), found().toSet()))
        assertEquals(2, payments().size)
    }

    @Test fun aStatementThatDidNotAddUpIsNeverAdded() {
        StatementActivityStore(context).save(AccountStore.DEFAULT_MPESA_ID, listOf(sent), StatementActivityProof(1, 1, false))
        val store = EverydayMoneyStore(context)
        assertEquals(listOf(true), store.previewStatementLines(found()).map { it.duplicate })
        assertThrows(IllegalArgumentException::class.java) { store.importStatementLines(found(), found().toSet()) }
        assertEquals(0, payments().size)
    }
}
