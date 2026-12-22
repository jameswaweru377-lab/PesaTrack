package com.kedevjimmy.pesatrack.domain.interpretation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Wording that names "your account" beside the other side of the payment. Every value is invented. */
class OwnAccountWordingTest {
    private fun event(sender: String, body: String) = FinancialMessageInterpreter.interpret(sender, body).events.single()

    @Test fun moneyLeavingYourAccountForAPersonIsAPaymentNotMoneyArriving() {
        val event = event("NCBA", "KES 2,000.00 has been transferred from your account 12**45 to JOHN KAMAU on 28/09/2026.") as PaymentEventFact
        assertEquals(200_000L, event.amountMinor)
        assertEquals("JOHN KAMAU", event.counterparty)
        assertEquals("KENYAN_BANK_NCBA", event.source.providerKey)
    }

    @Test fun moneyLeavingYourAccountForAnotherBankStaysUncertainAndOutgoing() {
        val body = "KES 2,000.00 has been transferred %sto KCB account 123****890 via PESALINK. Ref NCB0099887."
        val named = event("NCBA", body.format("from your account 12**45 ")) as UnresolvedFinancialEventFact
        val plain = event("NCBA", body.format("")) as UnresolvedFinancialEventFact
        assertEquals(FinancialMovementDirectionHint.OUTGOING, named.directionHint)
        assertEquals(plain.candidateAccount?.entityKey, named.candidateAccount?.entityKey)
        assertEquals(plain.observedAccount?.entityKey, named.observedAccount?.entityKey)
    }

    @Test fun aPersonAfterTheNumberIsReadWithoutTheRestOfTheSentence() {
        val event = event("KCB", "KES 3,000.00 sent to 0700000001 AMINA WANJIRU OTIENO from your account. Ref FT26272ABCDE.") as PaymentEventFact
        assertEquals("AMINA WANJIRU OTIENO", event.counterparty)
        assertEquals("+254700000001", event.counterpartyPhone)
    }

    @Test fun anAccountNumberIsNeverAPhoneNumber() {
        val event = event("MPESA", "TST12ABC42 Confirmed. Ksh1,500.00 sent to CO-OPERATIVE BANK for account 0110000000 on 28/9/26 at 9:54 PM New M-PESA balance is Ksh2,500.00.") as PaymentEventFact
        assertNull(event.counterpartyPhone)
    }

    @Test fun aSenderNameStopsBeforeTheChannelAndTheReference() {
        val event = event("KCB", "You have received KES 2,000.00 from AMINA WANJIRU OTIENO NCBA via PESALINK Ref NCB0099887. Balance KES 11,000.00") as ReceiptEventFact
        assertEquals("AMINA WANJIRU OTIENO NCBA", event.counterparty)
    }

    @Test fun anElectronicDepositIsAReceiptFromTheNamedSender() {
        val event = event("CoopBank", "KES 1,500.00 deposited to your account ending 1234 by AMINA W. OTIENO via MPESA Ref TST12ABC42.") as ReceiptEventFact
        assertEquals("AMINA W. OTIENO", event.counterparty)
        assertEquals(150_000L, event.amountMinor)
    }

    @Test fun otherElectronicChannelsAreReceiptsToo() {
        listOf("M-PESA Ref TST12ABC42", "PESALINK", "Mobile Banking", "KCB App", "RTGS").forEach {
            val body = "KES 1,500.00 deposited to your account ending 1234 by AMINA OTIENO via $it."
            assertTrue(body, event("CoopBank", body) is ReceiptEventFact)
        }
    }

    @Test fun aCashDepositIsStillCash() {
        listOf(
            "KES 1,500.00 deposited to your account on 28/09/2026 at SAMPLE AGENT.",
            "KES 1,500.00 deposited to your account ending 1234 by AMINA OTIENO via AGENT on 28/09/2026.",
            "KES 1,500.00 deposited to your account ending 1234 by AMINA OTIENO via Equity Agent on 28/09/2026.",
            "KES 1,500.00 deposited to your account ending 1234 by AMINA OTIENO via KCB Mtaani agent 1234 Ref TST12ABC42.",
            "KES 1,500.00 deposited to your account ending 1234 by AMINA OTIENO via CDM on 28/09/2026.",
            "KES 1,500.00 deposited to your account ending 1234 by AMINA OTIENO via MPESA agent on 28/09/2026.",
            "KES 1,500.00 deposited to your account ending 1234 by AMINA OTIENO via Sample Duka on 28/09/2026.",
            "KES 1,500.00 deposited to your account ending 1234 by AMINA OTIENO on 28/09/2026."
        ).forEach { assertTrue(it, event("CoopBank", it) is CashDepositEventFact) }
    }
}
