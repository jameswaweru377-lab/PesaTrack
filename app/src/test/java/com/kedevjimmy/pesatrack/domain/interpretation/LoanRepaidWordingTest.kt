package com.kedevjimmy.pesatrack.domain.interpretation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Invented messages. One rule must read any lender; no lender has its own case here. */
class LoanRepaidWordingTest {
    private fun read(title: String, body: String) = FinancialMessageInterpreter.interpret(title = title, body = body)
    private fun repayment(title: String, body: String) = read(title, body).events.single() as DebtRepaymentEventFact

    private val overpaid = "TST45LRP01 Confirmed. Loan of Ksh1,500.00 repaid from your M-PESA account on 3/12/26. " +
        "M-PESA balance is Ksh820.00. Your loan is repaid in full, and the overpayment has been moved to your " +
        "Savings Account. New M-Shwari balance is Ksh45.00. Transaction cost Ksh0.00"

    @Test fun overpaidLoanIsDebtRepaidAndNothingIsOwed() {
        val result = read("MPESA", overpaid)
        val event = result.events.single() as DebtRepaymentEventFact
        assertEquals("NCBA_MSHWARI_LOAN", event.liability.providerKey)
        assertEquals("SAFARICOM_MPESA", event.fundingAccount?.providerKey)
        assertEquals(150_000L, event.amountMinor)
        assertEquals(DebtCompletion.FULL, event.completion)
        assertEquals(0L, event.outstandingAfterMinor)
        assertEquals(FinancialSemanticIntent.LOAN_REPAYMENT, result.semanticAssessment?.primaryIntent)
        assertEquals("TST45LRP01", result.transactionCode)
    }

    @Test fun walletAndSavingsBalancesStayApart() {
        val result = read("MPESA", overpaid)
        assertEquals(
            mapOf("SAFARICOM_MPESA" to 82_000L, "NCBA_MSHWARI_SAVINGS" to 4_500L),
            result.balances.associate { it.account.providerKey to it.balanceMinor }
        )
        assertEquals(82_000L, (result.events.single() as DebtRepaymentEventFact).walletBalanceAfterMinor)
    }

    @Test fun aLenderTheAppHasNeverSeenIsReadTheSameWay() {
        val named = repayment("MPESA", "TST45LRP02 Confirmed. Your Nova Credit loan of KES 600.00 has been fully repaid " +
            "from your M-PESA account on 3/12/26. M-PESA balance is KES 70.00.")
        assertEquals("Nova Credit Loan", named.liability.displayName)
        assertNull(named.liability.providerKey)
        assertEquals(FinancialAccountNature.LIABILITY, named.liability.nature)
        assertEquals(DebtCompletion.FULL, named.completion)

        val fromSender = repayment("NOVA", "You have repaid KES 250.00 towards your loan. Your loan balance is KES 350.00.")
        assertEquals("NOVA Loan", fromSender.liability.displayName)
        assertEquals(25_000L, fromSender.amountMinor)
        assertEquals(DebtCompletion.PARTIAL, fromSender.completion)
        assertEquals(35_000L, fromSender.outstandingAfterMinor)
    }

    @Test fun amountBeforeTheLoanIsRead() {
        val event = repayment("MPESA", "TST45LRP03 Confirmed. KES 400.00 has been repaid towards your Nova loan from M-PESA on 3/12/26.")
        assertEquals("Nova Loan", event.liability.displayName)
        assertEquals("SAFARICOM_MPESA", event.fundingAccount?.providerKey)
        assertEquals(DebtCompletion.UNKNOWN, event.completion)
        assertNull(event.outstandingAfterMinor)
    }

    @Test fun mpesaIsNeverTakenAsTheLenderSoThePersonIsAsked() {
        val result = read("MPESA", "TST45LRP04 Confirmed. Loan of Ksh300.00 repaid from your M-PESA account on 3/12/26. " +
            "M-PESA balance is Ksh90.00.")
        assertEquals(30_000L, (result.events.single() as UnresolvedFinancialEventFact).amountMinor)
        assertEquals(FinancialSemanticIntent.LOAN_REPAYMENT, result.semanticAssessment?.primaryIntent)
    }

    @Test fun theSizeOfALoanIsNotAPayment() {
        assertTrue(read("NOVA", "Your loan of KES 5,000.00 has been fully repaid. Thank you.").events.isEmpty())
    }

    @Test fun promisesAndRemindersAreNotRepayments() {
        listOf(
            "Loan of KES 500.00 to be repaid from your M-PESA account on 3/12/26.",
            "Loan of KES 500.00 will be repaid from your M-PESA account on 3/12/26.",
            "Once your loan of KES 500.00 is repaid from your M-PESA account, your limit grows.",
            "If you have repaid KES 500.00 towards your loan, ignore this message.",
            "Your loan of KES 500.00 has not been repaid from your M-PESA account."
        ).forEach { body ->
            assertTrue(body, read("NOVA", body).events.none { it is DebtRepaymentEventFact })
        }
    }

    @Test fun aPromiseOfClearingTheLoanDoesNotCloseIt() {
        val event = repayment("NOVA", "You have repaid KES 250.00 towards your loan. Once your loan is repaid in full your limit grows.")
        assertEquals(DebtCompletion.UNKNOWN, event.completion)
        assertNull(event.outstandingAfterMinor)
    }
}
