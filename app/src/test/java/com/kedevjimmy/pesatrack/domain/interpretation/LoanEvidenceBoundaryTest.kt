package com.kedevjimmy.pesatrack.domain.interpretation

import org.junit.Assert.*
import org.junit.Test

/** Synthetic variants of the existing Kenya corpus. No real accounts or messages. */
class LoanEvidenceBoundaryTest {
    private fun mpesa(body: String) = FinancialMessageInterpreter.interpret(title = "MPESA", body = body)

    @Test fun fulizaAccessFeeAndOutstandingAreDifferentFacts() {
        val draw = mpesa(
            "TST45ABC06 Confirmed. Fuliza M-PESA amount is KSh 300.00. Access Fee charged KSh 3.00. " +
                "Total Fuliza M-PESA outstanding amount is KSh 423.00 due on 18/10/26."
        ).events.single() as DebtDrawdownEventFact
        assertEquals("SAFARICOM_FULIZA", draw.liability.providerKey)
        assertEquals(FinancialAccountNature.LIABILITY, draw.liability.nature)
        assertEquals(30_000L, draw.amountMinor)
        assertEquals(300L, draw.feeMinor)
        assertEquals(42_300L, draw.outstandingAfterMinor)
    }

    @Test fun partialPaymentDoesNotTreatAvailableLimitAsDebtOrCash() {
        val payment = mpesa(
            "TST45ABC07 Confirmed. Ksh 120.00 from your M-PESA has been used to partially pay your " +
                "outstanding Fuliza M-PESA. Your available Fuliza M-PESA limit is Ksh 909.00. " +
                "Your M-PESA balance is Ksh 0.00."
        ).events.single() as DebtRepaymentEventFact
        assertEquals("SAFARICOM_FULIZA", payment.liability.providerKey)
        assertEquals(DebtCompletion.PARTIAL, payment.completion)
        assertEquals(12_000L, payment.amountMinor)
        assertEquals(90_900L, payment.availableCreditAfterMinor)
        assertNull(payment.outstandingAfterMinor)
        assertEquals(0L, payment.walletBalanceAfterMinor)
    }

    @Test fun fullRepaymentClosesFulizaWithoutConsumingTheRemainingWalletBalance() {
        val payment = mpesa(
            "TST45ABC08 Confirmed. Ksh 303.00 from your M-PESA has been used to fully pay your " +
                "outstanding Fuliza M-PESA. Available Fuliza balance limit is Ksh 1,212.00. " +
                "Your M-PESA balance is Ksh 90.00."
        ).events.single() as DebtRepaymentEventFact
        assertEquals(DebtCompletion.FULL, payment.completion)
        assertEquals(0L, payment.outstandingAfterMinor)
        assertEquals(30_300L, payment.amountMinor)
        assertEquals(9_000L, payment.walletBalanceAfterMinor)
    }

    @Test fun netDepositDoesNotEstablishGrossDebt() {
        val result = mpesa(
            "TST45LOAN1 Confirmed. Your M-Shwari loan has been approved on 23/9/26 5:27 PM and " +
                "Ksh788.00 less excise duty has been deposited to your M-PESA account. " +
                "New M-PESA balance is Ksh900.00."
        )
        val draw = result.events.single() as DebtDrawdownEventFact
        assertTrue(draw.amountIsNetProceeds)
        assertEquals(78_800L, draw.amountMinor)
        assertNull(draw.outstandingAfterMinor)
        assertEquals(90_000L, result.balances.single().balanceMinor)
        assertTrue(result.toCanonicalDraft().records.filterIsInstance<DebtMovementDraft>().single().amountIsNetProceeds)
    }

    @Test fun branchAsRecipientDoesNotProveLoanRepayment() {
        val result = mpesa(
            "TST45ABC04 Confirmed. Ksh 650.00 sent to BRANCH MICROFINANCE BANK LIMITED 0712000000 " +
                "on 28/9/26 at 7:10 PM. New M-PESA balance is Ksh 950.00. Transaction cost, Ksh 7.00."
        )
        assertEquals(65_000L, (result.events.single() as PaymentEventFact).amountMinor)
        assertTrue(result.toCanonicalDraft().records.none { it is DebtMovementDraft })
    }

    @Test fun explicitBranchLoanDistinguishesProceedsFromTotalDue() {
        val result = FinancialMessageInterpreter.interpret(
            title = "Branch",
            body = "Branch: KES 3,000.00 has been transferred to your M-Pesa account. " +
                "Repay KES 3,450.00 by 31 Oct 2026 to grow your limit."
        )
        val draw = result.events.single() as DebtDrawdownEventFact
        assertEquals("BRANCH_LOAN", draw.liability.providerKey)
        assertEquals(300_000L, draw.amountMinor)
        assertEquals(345_000L, draw.outstandingAfterMinor)
    }
}
