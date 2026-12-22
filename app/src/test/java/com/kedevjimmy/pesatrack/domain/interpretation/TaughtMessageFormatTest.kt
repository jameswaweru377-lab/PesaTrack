package com.kedevjimmy.pesatrack.domain.interpretation

import com.kedevjimmy.pesatrack.domain.interpretation.TaughtMessageField.AMOUNT
import com.kedevjimmy.pesatrack.domain.interpretation.TaughtMessageField.BALANCE
import com.kedevjimmy.pesatrack.domain.interpretation.TaughtMessageField.FEE
import com.kedevjimmy.pesatrack.domain.interpretation.TaughtMessageField.PARTY
import com.kedevjimmy.pesatrack.domain.interpretation.TaughtMessageField.REFERENCE
import com.kedevjimmy.pesatrack.domain.model.AccountType
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Every message, name and amount here is invented. */
class TaughtMessageFormatTest {
    private val sender = "ZURIWALLET"
    private val example = "Dear Alex, KES 1,250.00 has left your wallet to GREENSPOON KENYA on 20/12/26 8:20 AM. " +
        "Ref DEMO77X. Fee KES 5.00. Balance is KES 640.00"
    private val labels = listOf(
        AMOUNT to "1,250.00", PARTY to "GREENSPOON KENYA", REFERENCE to "DEMO77X", FEE to "5.00", BALANCE to "640.00"
    )

    @After fun clear() { TaughtMessages.source = { emptyList() } }

    private fun teach(
        body: String = example,
        fields: List<Pair<TaughtMessageField, String>> = labels,
        kind: TaughtMessageKind = TaughtMessageKind.MONEY_OUT,
        from: String = sender,
        account: AccountType = AccountType.MOBILE_WALLET
    ): TeachResult = TaughtMessages.teach(
        from, body, kind, account,
        fields.map { (field, text) ->
            val at = body.indexOf(text)
            TaughtFieldSpan(field, at, at + text.length)
        }
    )

    private fun learn(vararg results: TeachResult) {
        val formats = results.map { (it as TeachResult.Ready).format }
        TaughtMessages.source = { formats }
    }

    private fun read(body: String, from: String = sender) = FinancialMessageInterpreter.interpret(from, body)

    private fun refusal(result: TeachResult) = (result as TeachResult.Refused).reason

    @Test fun oneExampleReadsNewAmountsShopsAndTimes() {
        learn(teach())
        val read = read(
            "Dear Alex, KES 85.50 has left your wallet to CAKES ON WHEELS LTD on 02/01/27 6:41 PM. " +
                "Ref QX81Z9A. Fee KES 0.00. Balance is KES 1,000,554.50"
        )
        val payment = read.events.single() as PaymentEventFact
        assertEquals(8_550L, payment.amountMinor)
        assertEquals("CAKES ON WHEELS LTD", payment.counterparty)
        assertEquals(0L, payment.feeMinor)
        assertEquals("QX81Z9A", read.transactionCode)
        assertEquals(AccountOwnershipHint.USER_OWNED, payment.source.ownershipHint)
        assertEquals(AccountType.MOBILE_WALLET, payment.source.accountTypeHint)
        // One balance on the right account: no phantom "Ref ..." account.
        assertEquals(listOf(100_055_450L), read.balances.map { it.balanceMinor })
        assertEquals(payment.source.entityKey, read.balances.single().account.entityKey)
        assertEquals(listOf("QX81Z9A"), read.semanticAssessment!!.references.map { it.value })
    }

    @Test fun previewShowsWhatWillBeRecorded() {
        val reading = (teach() as TeachResult.Ready).reading
        assertEquals(TaughtReading(125_000L, "GREENSPOON KENYA", 64_000L, 500L, "DEMO77X"), reading)
    }

    @Test fun untaughtMessageStaysUnrecorded() = assertTrue(read(example).events.isEmpty())

    @Test fun lookalikesAreNotRecorded() {
        learn(teach())
        listOf(
            example.replace("has left", "has not left"),
            example.replace("has left your wallet to", "has entered your wallet from"),
            example.replace("KES 1,250.00", "USD 1,250.00"),
            example.replace("KES 1,250.00", "KES 0.00"),
            example.replace("GREENSPOON KENYA", "SHOP was declined"),
            "$example. Reversed.",
            "Win big! $example"
        ).forEach { assertTrue(it, read(it).events.isEmpty()) }
        assertTrue(read(example, from = "SOMEONE").events.isEmpty())
    }

    @Test fun moneyInBecomesAReceipt() {
        learn(teach(
            body = "Umepokea KES 900.00 kutoka JANE DEMO. Salio lako ni KES 1,540.00",
            fields = listOf(AMOUNT to "900.00", PARTY to "JANE DEMO", BALANCE to "1,540.00"),
            kind = TaughtMessageKind.MONEY_IN
        ))
        val receipt = read("Umepokea KES 75.00 kutoka SAM MFANO. Salio lako ni KES 1,615.00").events.single() as ReceiptEventFact
        assertEquals(7_500L, receipt.amountMinor)
        assertEquals("SAM MFANO", receipt.counterparty)
        assertNull(read("Umepokea KES 75.00 kutoka SAM MFANO. Salio lako ni KES 1,615.00").transactionCode)
    }

    @Test fun rewordedMpesaUsesTheKnownMpesaAccount() {
        learn(teach(
            from = "MPESA",
            body = "TLK4DEMO14: You have spent Ksh450.00 at JAVA HOUSE on 21/12/26 8:20 AM. Your M-PESA balance is now Ksh4,300.00.",
            fields = listOf(REFERENCE to "TLK4DEMO14", AMOUNT to "450.00", PARTY to "JAVA HOUSE", BALANCE to "4,300.00")
        ))
        val read = read(
            "TLK9DEMO77: You have spent Ksh2,310.00 at NAIVAS WESTLANDS on 1/1/27 6:41 PM. Your M-PESA balance is now Ksh1,990.00.",
            from = "MPESA"
        )
        val payment = read.events.single() as PaymentEventFact
        assertEquals(231_000L, payment.amountMinor)
        assertEquals("SAFARICOM_MPESA", payment.source.providerKey)
        assertEquals("TLK9DEMO77", read.transactionCode)
    }

    @Test fun formatKeepsNoNumbersOrCodesFromTheExample() {
        val saved = TaughtMessageFormatCodec.encode(listOf((teach(body = "$example. Call 0712345678 quote AB12CD34") as TeachResult.Ready).format))
        listOf("1,250", "GREENSPOON", "DEMO77X", "640", "0712345678", "AB12CD34", "20/12/26").forEach {
            assertFalse(it, saved.contains(it))
        }
    }

    @Test fun savedFormatsSurviveARoundTripAndDamageIsIgnored() {
        val format = (teach() as TeachResult.Ready).format
        assertEquals(listOf(format), TaughtMessageFormatCodec.decode(TaughtMessageFormatCodec.encode(listOf(format))))
        assertTrue(TaughtMessageFormatCodec.decode("not json").isEmpty())
        assertTrue(TaughtMessageFormatCodec.decode("""[{"sender":"X"},7,null,{"sender":"X","kind":"NOPE","account":"BANK","parts":[]}]""").isEmpty())
    }

    @Test fun monthNamesMayChange() {
        val body = "Paid KES 100.00 to DEMO SHOP on 21 Dec 2026 thank you"
        learn(teach(body, listOf(AMOUNT to "100.00", PARTY to "DEMO SHOP")))
        assertEquals(1, read(body.replace("21 Dec 2026", "3 Jan 2027")).events.size)
    }

    @Test fun twoFormatsThatDisagreeRecordNothing() {
        val out = teach() as TeachResult.Ready
        learn(out, TeachResult.Ready(out.format.copy(kind = TaughtMessageKind.MONEY_IN), out.reading))
        assertTrue(read(example).events.isEmpty())
    }

    @Test fun unsafeLessonsAreRefused() {
        assertEquals(TeachRefusal.AMOUNT_NEEDED, refusal(teach(fields = labels.drop(1))))
        assertEquals(TeachRefusal.PARTY_NEEDED, refusal(teach(fields = labels.filter { it.first != PARTY })))
        assertEquals(TeachRefusal.FIELD_NOT_CLEAR, refusal(teach(fields = listOf(AMOUNT to "250.00", PARTY to "GREENSPOON KENYA"))))
        assertEquals(TeachRefusal.FIELD_NOT_CLEAR, refusal(teach(fields = listOf(AMOUNT to "Dear Alex", PARTY to "GREENSPOON KENYA"))))
        assertEquals(TeachRefusal.FIELD_NOT_CLEAR, refusal(teach(fields = labels + (PARTY to "wallet"))))
        assertEquals(TeachRefusal.OTHER_CURRENCY, refusal(teach(body = example.replace("KES 1,250.00", "USD 1,250.00"))))
        assertEquals(TeachRefusal.OTHER_CURRENCY, refusal(teach(body = example.replace("KES 640.00", "\$640.00"))))
        assertEquals(TeachRefusal.TOO_FEW_WORDS, refusal(teach("KES 5.00 to DEMO", listOf(AMOUNT to "5.00", PARTY to "DEMO"))))
        assertEquals(TeachRefusal.ACCOUNT_NEEDED, refusal(teach(account = AccountType.OTHER)))
        assertEquals(TeachRefusal.ACCOUNT_NEEDED, refusal(teach(from = "TALA")))
        assertEquals(TeachRefusal.ACCOUNT_NEEDED, refusal(teach(from = "BRANCH")))
        assertEquals(TeachRefusal.SENDER_NEEDED, refusal(teach(from = " ")))
    }

    @Test fun failedReversedAndLoanMessagesCannotBeTaughtAsPayments() {
        listOf("Payment failed. ", "Payment reversed. ", "Loan disbursed. ", "You were refunded. ").forEach {
            assertEquals(it, TeachRefusal.NOT_A_SIMPLE_PAYMENT, refusal(teach(body = it + example)))
        }
    }

    @Test fun hostileOrHugeMessagesAreHandledQuickly() {
        learn(teach())
        val started = System.nanoTime()
        listOf("KES ".repeat(5_000), "Dear Alex, KES 1" + ",1".repeat(400), example.replace("GREENSPOON KENYA", "A to B on ".repeat(80)))
            .forEach { assertTrue(read(it).events.isEmpty()) }
        assertTrue((System.nanoTime() - started) / 1_000_000 < 3_000)
    }

    @Test fun everySenderAndAccountKindGetsItsOwnAccount() {
        val bank = TaughtMessages.account("ZURIWALLET", AccountType.BANK)!!
        assertEquals(AccountType.BANK, bank.accountTypeHint)
        // A known provider keeps its real type whatever was picked.
        assertEquals(AccountType.MOBILE_WALLET, TaughtMessages.account("MPESA", AccountType.BANK)!!.accountTypeHint)
    }

    @Test fun messagesTheEngineAlreadyRecordsAreLeftAlone() {
        val known = "TLK4DEMO14 Confirmed. Ksh450.00 paid to JAVA HOUSE. on 21/12/26 at 8:20 AM.New M-PESA balance is Ksh4,300.00. Transaction cost, Ksh0.00."
        val fields = listOf(AMOUNT to "450.00", PARTY to "JAVA HOUSE")
        assertEquals(TeachRefusal.ALREADY_UNDERSTOOD, refusal(teach(known, fields, from = "MPESA")))
        learn(teach())
        assertEquals(TeachRefusal.ALREADY_UNDERSTOOD, refusal(teach()))
    }
}
