package com.kedevjimmy.pesatrack.ingestion

import android.app.Application
import android.content.Context
import com.kedevjimmy.pesatrack.data.local.*
import com.kedevjimmy.pesatrack.domain.model.MoneyDirection
import com.kedevjimmy.pesatrack.domain.model.TransactionCategory
import com.kedevjimmy.pesatrack.ui.screens.paymentDisplayName
import com.kedevjimmy.pesatrack.ui.screens.transactionFactsKind
import java.time.Instant
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** What the money was really for, when M-Pesa names only the way it was paid. Every message here is invented. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, manifest = Config.NONE, sdk = [28])
class TruePayeeTest {
    private lateinit var context: Context
    private val at = Instant.parse("2026-09-03T05:15:00Z").toEpochMilli()
    private val store get() = TransactionStore.get(context)

    @Before fun setup() {
        context = RuntimeEnvironment.getApplication()
        resetIngestionStores()
        context.deleteDatabase("pesatrack.db")
    }

    @After fun cleanup() {
        resetIngestionStores()
        context.deleteDatabase("pesatrack.db")
    }

    private fun receive(body: String, sender: String = "MPESA") = FinancialMessageIngestionCoordinator.get(context).ingest(
        title = sender, body = body, sourcePackage = null, sourceKind = HistoricalSmsImporter.SOURCE_HISTORICAL_FINANCIAL_MESSAGE,
        receivedAtEpochMs = at, rebuildPayCycles = false)

    private fun rows() = store.transactionsBetween(0L, Long.MAX_VALUE)
    private fun row() = rows().single()
    private fun update(id: Long, vararg values: Pair<String, String?>) = PesaTrackDatabase.get(context).writableDatabase.execSQL(
        "UPDATE transactions SET ${values.joinToString { "${it.first} = ?" }} WHERE id = $id", values.map { it.second }.toTypedArray())

    // Paid with the wallet's own card.
    private fun card(merchant: String, rail: String = "M-PESA CARD", verb: String = "sent") =
        "TST77CRD01 Confirmed. Ksh2,600.00 $verb to $rail for account $merchant on 3/9/26 at 8:15 AM New M-PESA balance is Ksh1,720.00. " +
            "Transaction cost, Ksh0.00.Amount you can transact within the day is 497,400.00."
    private val app = "Google Notebuddy by Samp 555-0100000  US"

    @Test fun aCardPaymentIsNamedAfterTheShop() {
        listOf(app to "Notebuddy", "SAMPLEFLIX.COM 866-555-0100 US" to "SAMPLEFLIX.COM", "PAYPAL *SAMPLETUNES  SE" to "SAMPLETUNES",
            "Sample Cloud Ltd Dublin IE" to "Sample Cloud Ltd Dublin").forEach { (message, shop) ->
            setup()
            receive(card(message))
            row().let {
                assertEquals(shop, it.counterparty)
                assertEquals("EXPENSE", it.direction); assertEquals("BUY_GOODS", it.type)
                assertEquals(260_000L, it.amountMinor); assertEquals(172_000L, it.balanceMinor)
            }
        }
    }

    @Test fun everyNameForTheWalletsCardIsRead() {
        listOf("M-PESA CARD" to "paid", "MPESA GLOBALPAY" to "sent", "M-PESA GLOBAL PAY VISA CARD" to "paid").forEach { (rail, verb) ->
            setup()
            receive(card(app, rail, verb))
            assertEquals(rail, "Notebuddy", row().counterparty)
        }
    }

    @Test fun anotherBillIsNotACardPayment() {
        receive(card("0011223", "SAMPLE POWER"))
        assertTrue(row().counterparty.orEmpty().startsWith("SAMPLE POWER"))
    }

    @Test fun theCardsOwnNoticeIsNotASecondPayment() {
        listOf("2600.00" to "91.00", "Ksh. 2,600.00" to "Ksh. 91.00").forEach { (amount, forex) ->
            setup()
            val notice = "Dear SAMPLE, a transaction of $amount (inclusive of $forex forex charge) done at Google Notebuddy by Samp 555-0100000 US has been approved by your card 4000***0000."
            receive(notice, "GLOBALPAY"); receive(card(app)); receive(notice, "GLOBALPAY")
            assertEquals(260_000L, row().amountMinor)
        }
    }

    @Test fun aSavedCardPaymentGetsItsNameWhenReadAgain() {
        receive(card(app))
        update(row().id, "type" to "SENT_MONEY", "counterparty" to "M-PESA CARD for account $app")
        repeat(2) { receive(card(app)) }
        assertEquals("Notebuddy", row().counterparty); assertEquals("BUY_GOODS", row().type)
        PesaTrackDatabase.get(context).readableDatabase.rawQuery("SELECT COUNT(*) FROM fingerprint_conflicts", null)
            .use { it.moveToFirst(); assertEquals("Nothing to ask about", 0, it.getInt(0)) }
    }

    @Test fun yourGroupIsKeptWhenTheNameIsCorrected() {
        receive(card(app))
        update(row().id, "type" to "SENT_MONEY", "counterparty" to "M-PESA CARD for account $app")
        store.classifyManually(row().id, TransactionCategory.ENTERTAINMENT, MoneyDirection.EXPENSE, markTransfer = false)
        receive(card(app))
        assertEquals("ENTERTAINMENT", row().category); assertEquals("USER_CLASSIFIED", row().reviewState); assertEquals("Notebuddy", row().counterparty)
    }

    // Shares.
    private fun proceeds(code: String = "TST77SHR01", amount: String = "1,500.00") = "$code Confirmed.You have received Ksh$amount from ZIIDI TRADER  on 3/9/26 8:15 AM. " +
        "New M-PESA balance is Ksh3,220.00. Separate personal and business funds through Pochi la Biashara on *334#."
    private fun sold(code: String = "TST77SHR01", amount: String = "1500.00", what: String = "20 EQTY") =
        "You have successfully sold $what shares valued at KES $amount via transaction code $code."
    private fun notEarned() = store.activitySnapshot(at).summary.let { assertEquals(0L, it.incomeMinor + it.cashReceiptsMinor) }

    /** M-Pesa ends "paid to NAME." with a full stop, and the saved name keeps it. */
    @Test fun sharesPaidForAreAnInvestmentNewOrReadAgain() {
        val bought = "TST77SHB01 Confirmed. Ksh800.00 paid to ZIIDI TRADER. on 3/9/26 at 8:15 AM New M-PESA balance is Ksh1,720.00. " +
            "Transaction cost, Ksh0.00."
        fun invested() = row().let { assertEquals("INVESTMENT", it.category); assertEquals("TRANSFER", it.direction) }
        receive(bought); invested()
        update(row().id, "category" to "UNCATEGORIZED", "direction" to "EXPENSE")
        receive(bought); invested()
    }

    @Test fun sharesSoldAreAnInvestmentInEitherOrder() {
        listOf(listOf(proceeds() to "MPESA", sold() to "ZIIDI"), listOf(sold() to "ZIIDI", proceeds() to "MPESA")).forEach { order ->
            setup()
            repeat(2) { order.forEach { (body, sender) -> receive(body, sender) } }
            row().let {
                assertEquals("Ziidi Trader - Equity shares sold", it.paymentDisplayName())
                assertEquals("INVESTMENT", it.category); assertEquals("INVESTMENT_SELL", it.relationType)
                assertEquals("Shares sold", transactionFactsKind(it.type, it.relationType))
            }
            notEarned()
            assertEquals(20_000_000L, InvestmentStore.get(context).recentEvents().single().quantityMicrounits)
            assertTrue("Selling shares bought before the app does not leave you holding fewer than none", InvestmentStore.get(context).observedPositions().isEmpty())
        }
    }

    @Test fun severalSalesInADayEachKeepTheirOwnShare() {
        receive(proceeds()); receive(proceeds("TST77SHR02", "700.00"))
        receive(sold(), "ZIIDI"); receive(sold("TST77SHR02", "700.00", "10 KCB"), "ZIIDI")
        assertEquals(setOf("Ziidi Trader - Equity shares sold", "Ziidi Trader - KCB Group shares sold"), rows().map { it.paymentDisplayName() }.toSet())
    }

    @Test fun moneyFromTheShareServiceAloneIsStillNotEarned() {
        receive(proceeds())
        update(row().id, "direction" to "INCOME", "category" to "UNCATEGORIZED")
        receive(proceeds())
        row().let { assertEquals("TRANSFER", it.direction); assertEquals("INVESTMENT", it.category); assertNull(it.relationType) }
        notEarned()
        receive(sold(), "ZIIDI")
        assertEquals("INVESTMENT_SELL", row().relationType)
    }

    @Test fun aSaleOfAnotherAmountOrAPersonIsNotJoined() {
        receive(proceeds()); receive(sold(amount = "1600.00"), "ZIIDI")
        assertNull(row().relationType)
        setup()
        receive(proceeds().replace("ZIIDI TRADER ", "ZIIDI TRADERS SHOP 0712000001"))
        assertEquals("INCOME", row().direction)
    }

    // Loans.
    private fun repaid(balance: String = "1,200.00", code: String = "TST77LON01") =
        "$code Confirmed. Loan of Ksh800.00 repaid from M-PESA on 3/9/26 at 8:15 AM. Loan balance is Ksh$balance.  Transaction cost Kshs 0.00"
    private fun loan(key: String) = DebtStore.get(context).accounts().singleOrNull { it.providerKey == key }
    private fun history(key: String) = loan(key)?.let { DebtStore.get(context).recentEvents(it.id) }.orEmpty()

    @Test fun aLoanRepaymentIsInTheLoansHistoryOnce() {
        repeat(2) { receive(repaid()) }
        assertEquals(80_000L, history("NCBA_MSHWARI_LOAN").single().amountMinor)
        assertEquals(120_000L, loan("NCBA_MSHWARI_LOAN")?.outstandingMinor)
        shownAsOneRepayment()
    }

    private fun shownAsOneRepayment() {
        row().let {
            assertEquals("DEBT_REPAYMENT", it.relationType); assertEquals("TRANSFER", it.direction); assertEquals("AUTO_CLASSIFIED", it.reviewState)
            assertEquals("M-Shwari Loan repayment", it.paymentDisplayName()); assertEquals(80_000L, it.amountMinor)
        }
        assertEquals(0L, store.activitySnapshot(at).summary.spentMinor)
    }

    /** Version 0.1.2899 kept a repayment in the loan's history only. */
    @Test fun aRepaymentKeptOnlyInTheLoansHistoryAppearsInActivityWhenReadAgain() {
        receive(repaid())
        PesaTrackDatabase.get(context).writableDatabase.run {
            execSQL("UPDATE debt_events SET linked_transaction_id = NULL"); execSQL("DELETE FROM transactions")
        }
        repeat(2) { receive(repaid()) }
        shownAsOneRepayment()
        assertEquals(1, history("NCBA_MSHWARI_LOAN").size)
    }

    @Test fun aRepaymentFromABankOrFulizaAddsNoActivityRow() {
        receive("You have paid KES 1,000.00 towards your loan. Loan balance: KES 4,400.00.", "EQUITYBANK")
        receive("TST77FLZ01 Confirmed. Ksh 100.00 from your M-PESA has been used to partially pay your outstanding Fuliza M-PESA. " +
            "Your available Fuliza M-PESA limit is Ksh 900.00. M-PESA balance is Ksh0.00.")
        assertTrue(rows().isEmpty())
    }

    @Test fun payingALenderAndItsThankYouMessageAreOneRepayment() {
        val thanks = "We have received your payment of KES 900.00. Your loan balance is KES 300.00."
        listOf(listOf(paid("TALA") to "MPESA", thanks to "TALA"), listOf(thanks to "TALA", paid("TALA") to "MPESA")).forEach { order ->
            setup()
            repeat(2) { order.forEach { (body, sender) -> receive(body, sender) } }
            assertEquals(1, history("TALA_LOAN").size)
            assertEquals(30_000L, loan("TALA_LOAN")?.outstandingMinor)
            assertEquals("DEBT_REPAYMENT", row().relationType)
        }
    }

    /** Version 0.1.2899 saved the payment and the thank-you as two. */
    @Test fun aRepaymentAlreadySavedTwiceBecomesOneWhenReadAgain() {
        val thanks = "We have received your payment of KES 900.00. Your loan balance is KES 300.00."
        receive(thanks, "TALA")
        val db = PesaTrackDatabase.get(context).writableDatabase
        db.execSQL("UPDATE debt_events SET occurred_at_epoch_ms = occurred_at_epoch_ms - 172800000")
        receive(paid("TALA"))
        db.execSQL("UPDATE debt_events SET occurred_at_epoch_ms = $at")
        assertEquals(2, history("TALA_LOAN").size)
        repeat(2) { receive(paid("TALA")); receive(thanks, "TALA") }
        assertEquals(1, history("TALA_LOAN").size); assertEquals(30_000L, loan("TALA_LOAN")?.outstandingMinor)
        assertEquals("DEBT_REPAYMENT", row().relationType)
    }

    @Test fun twoEqualPaymentsToALenderStayTwo() {
        receive(paid("TALA")); receive(paid("TALA").replace("TST77LEN01", "TST77LEN02"))
        receive("We have received your payment of KES 900.00. Your loan balance is KES 300.00.", "TALA")
        assertEquals(2, history("TALA_LOAN").size); assertEquals(2, rows().size)
    }

    @Test fun aShortScanDoesNotShortenWhatIsReadAgainAfterAnUpdate() {
        val day = 86_400_000L
        AutomaticHistoryRepair.recordImport(context, at - 90 * day); AutomaticHistoryRepair.recordImport(context, at - 7 * day)
        assertEquals(at - 90 * day, AutomaticHistoryRepair.startEpochMs(context, at))
        AutomaticHistoryRepair.recordImport(context, 0L)
        assertEquals("All, up to the limit", at - 200 * day, AutomaticHistoryRepair.startEpochMs(context, at))
    }

    @Test fun aLoanSentToMpesaIsNotEarned() {
        val loan = "Your loan of KES 5,000.00 has been sent to your M-Pesa account. Repay KES 5,400.00 by 30/01/27."
        val arrival = "TST77GOT01 Confirmed.You have received Ksh5,000.00 from TALA on 3/9/26 at 8:15 AM New M-PESA balance is Ksh5,820.00."
        listOf(listOf(loan to "TALA", arrival to "MPESA"), listOf(arrival to "MPESA", loan to "TALA")).forEach { order ->
            setup()
            repeat(2) { order.forEach { (body, sender) -> receive(body, sender) } }
            assertEquals(500_000L, history("TALA_LOAN").single().amountMinor)
            assertEquals("DEBT_LOAN", row().category)
            store.activitySnapshot(at).summary.let { assertEquals(0L, it.incomeMinor); assertEquals(0L, it.unresolvedCreditsMinor) }
        }
    }

    /** The way versions before this one saved the same message. */
    private fun heldRepayment() {
        store.insertInterpretedMoneyMovementIfNew(
            kind = com.kedevjimmy.pesatrack.domain.interpretation.CanonicalFinancialRecordKind.UNRESOLVED_MOVEMENT, transactionCode = "TST77LON01",
            amountMinor = 80_000L, counterparty = null, counterpartyPhone = null, feeMinor = 0L, balanceMinor = null, occurredAtText = null,
            rawMessage = repaid(), sourcePackage = null, sourceKind = "interpreted_historical_financial_message", receivedAtEpochMs = at,
            accountIdOverride = AccountStore.DEFAULT_MPESA_ID, directionOverride = MoneyDirection.EXPENSE,
            categoryOverride = TransactionCategory.UNCATEGORIZED, reviewStateOverride = com.kedevjimmy.pesatrack.domain.model.ReviewState.NEEDS_REVIEW,
            externalReferences = setOf("TST77LON01"))
    }

    @Test fun aRepaymentSavedAsAPaymentBecomesOneRepayment() {
        heldRepayment()
        repeat(2) { receive(repaid()) }
        assertEquals(1, history("NCBA_MSHWARI_LOAN").size)
        row().let {
            assertEquals("DEBT_REPAYMENT", it.relationType); assertEquals("TRANSFER", it.direction); assertEquals("AUTO_CLASSIFIED", it.reviewState)
            assertEquals("M-Shwari Loan repayment", it.paymentDisplayName())
        }
        assertEquals(0L, store.activitySnapshot(at).summary.spentMinor)
    }

    @Test fun yourOwnAnswerAboutARepaymentIsKept() {
        heldRepayment()
        store.classifyManually(row().id, TransactionCategory.OTHER, MoneyDirection.EXPENSE, markTransfer = false)
        receive(repaid())
        assertEquals("OTHER", row().category); assertEquals("USER_CLASSIFIED", row().reviewState)
        assertEquals(1, history("NCBA_MSHWARI_LOAN").size)
    }

    private fun paid(name: String, amount: String = "900.00") = "TST77LEN01 Confirmed. Ksh$amount paid to $name for account 0712000001 on 3/9/26 at 9:00 AM. " +
        "New M-PESA balance is Ksh820.00. Transaction cost, Ksh0.00."

    @Test fun payingACompanyThatOnlyLendsIsARepaymentEvenWithoutTheLoanMessage() {
        listOf("TALA" to "TALA_LOAN", "ZENKA" to "ZENKA_LOAN", "OKASH" to "OKASH_LOAN").forEach { (name, key) ->
            setup()
            repeat(2) { receive(paid(name)) }
            assertEquals(name, 90_000L, history(key).single().amountMinor)
            assertEquals("DEBT_REPAYMENT", row().relationType)
            assertEquals("No balance is made up", com.kedevjimmy.pesatrack.data.local.DebtBalanceQuality.UNKNOWN, loan(key)?.balanceQuality)
        }
    }

    /** The usual Paybill wording is "sent to", and the account is often the person's own phone number. */
    private fun sentToPaybill(name: String, account: String) =
        paid(name).replace(" paid to ", " sent to ").replace("0712000001", account)

    @Test fun aPaybillPaymentToALenderIsARepaymentWhateverTheAccountNumber() {
        listOf("0712000001", "254712000001", "1234567", "LN-00012").forEach { account ->
            setup()
            repeat(2) { receive(sentToPaybill("TALA", account)) }
            assertEquals(account, 90_000L, history("TALA_LOAN").single().amountMinor)
            row().let { assertEquals("DEBT_REPAYMENT", it.relationType); assertEquals("TRANSFER", it.direction) }
            assertEquals(0L, store.activitySnapshot(at).summary.spentMinor)
        }
    }

    @Test fun aPaybillPaymentToABankOrUnprovenLenderIsNotARepayment() {
        listOf("KCB", "TALA HARDWARE", "BRANCH INTERNATIONAL", "EXAMPLE CREDIT LIMITED").forEach { name ->
            setup()
            receive(sentToPaybill(name, "0712000001"))
            assertNull(name, row().relationType); assertEquals("EXPENSE", row().direction)
        }
    }

    @Test fun aPaymentThePersonSortedStaysAsTheyLeftItWhenReadAgain() {
        receive(sentToPaybill("KCB", "0712000001"))
        update(row().id, "counterparty" to "TALA for account")
        store.classifyManually(row().id, com.kedevjimmy.pesatrack.domain.model.TransactionCategory.OTHER,
            com.kedevjimmy.pesatrack.domain.model.MoneyDirection.EXPENSE)
        receive(sentToPaybill("TALA", "0712000001"))
        assertNull(row().relationType); assertEquals("EXPENSE", row().direction)
    }

    @Test fun aPersonOrABankWithALendersNameIsNotARepayment() {
        listOf("TST77LEN01 Confirmed. Ksh900.00 sent to TALA 0712000001 on 3/9/26 at 9:00 AM. New M-PESA balance is Ksh820.00. Transaction cost, Ksh0.00.",
            paid("KCB"), paid("TALA HARDWARE")).forEach {
            setup()
            receive(it)
            assertNull(it, row().relationType); assertEquals("EXPENSE", row().direction)
        }
    }
}
