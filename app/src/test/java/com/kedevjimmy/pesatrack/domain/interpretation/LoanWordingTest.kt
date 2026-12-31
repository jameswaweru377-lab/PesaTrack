package com.kedevjimmy.pesatrack.domain.interpretation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Invented messages. The same words mean the same thing from any lender, so each is read from several. */
class LoanWordingTest {
    private val lenders = listOf("TALA", "BRANCH", "EQUITYBANK", "KCB", "NOVA")
    private fun events(sender: String, body: String) = FinancialMessageInterpreter.interpret(title = sender, body = body).events
    private fun everyLender(messages: List<String>, check: (String, List<FinancialEventFact>) -> Unit) =
        lenders.forEach { sender -> messages.forEach { check("$sender: $it", events(sender, it)) } }

    @Test fun aLoanYouReceivedIsRead() = everyLender(listOf(
        "Dear SAMPLE, you have received a loan of KES 5,000.00. Repay by 30/01/27.",
        "Your loan of KES 5,000.00 has been sent to your M-Pesa account. Repay KES 5,400.00 by 30/01/27.",
        "Your loan of KES 5,000 has been credited to your account 0110XXXX1234 on 03/12/26.",
        "KES 5,000.00 loan has been credited to your account. Total due KES 5,400.00.",
        "Your loan has been approved. KES 5,000.00 has been sent to your M-Pesa.",
        "Your loan application of KES 5,000 has been approved and disbursed to your account.",
        "We have disbursed KES 5,000.00 to your M-Pesa. Your loan is due on 30/01/27.",
        "You have borrowed KES 5,000.00. Your outstanding loan balance is KES 5,400.00.",
        "Confirmed. Your Eazzy Loan of KES 5,000.00 has been deposited to your account.")) { message, events ->
        assertEquals(message, 500_000L, (events.singleOrNull() as? DebtDrawdownEventFact)?.amountMinor)
    }

    @Test fun aLoanYouPaidIsRead() = everyLender(listOf(
        "We have received your payment of KES 1,000.00. Your loan balance is KES 4,400.00.",
        "Your loan repayment of KES 1,000.00 has been received. Outstanding balance KES 4,400.00.",
        "Payment of KES 1,000.00 received. Your outstanding loan balance is KES 4,400.00. Thank you.",
        "You have paid KES 1,000.00 towards your loan. Loan balance: KES 4,400.00.",
        "You have paid KES 1,000.00 for your loan. Loan balance is KES 4,400.00.",
        "KES 1,000.00 has been deducted from your account for loan repayment. Loan balance KES 4,400.00.",
        "KES 1,000.00 has been recovered from your account towards your loan. Loan balance KES 4,400.00",
        "Your debt repayment of KES 1,000.00 has been received. Your debt balance is KES 4,400.00.",
        "You have repaid KES 1,000.00 of your debt. Debt balance is KES 4,400.00.")) { message, events ->
        val paid = events.singleOrNull() as? DebtRepaymentEventFact
        assertEquals(message, 100_000L, paid?.amountMinor)
        assertEquals(message, 440_000L, paid?.outstandingAfterMinor)
    }

    @Test fun aFinishedLoanOwesNothing() = everyLender(listOf(
        "Thank you for repaying KES 1,000.00. Your loan is now fully paid.",
        "Loan repayment of KES 1,000.00 was successful. Your loan balance is KES 0.00.",
        "Your loan payment of KES 1,000.00 has been received. Loan fully paid.")) { message, events ->
        assertEquals(message, DebtCompletion.FULL, (events.singleOrNull() as? DebtRepaymentEventFact)?.completion)
    }

    /** The word loan alone proves nothing: no money moved in any of these. */
    @Test fun loanTalkIsNotALoan() = everyLender(listOf(
        "You qualify for a loan of KES 5,000. Apply now.",
        "Get a loan of up to KES 50,000 today.",
        "Your loan limit is now KES 5,000.00.",
        "Your loan payment of KES 1,000.00 is due on 30/01/27.",
        "Your loan of KES 5,000.00 is overdue. Pay now.",
        "Your loan application of KES 5,000.00 has been declined.",
        "Your loan application of KES 5,000.00 has been received.",
        "Your loan of KES 5,000 will be sent to your M-Pesa once approved.",
        "Your loan repayment of KES 1,000.00 has failed due to insufficient funds.",
        "Congratulations! Your loan limit has been approved up to KES 5,000. Borrow now.",
        "If you have paid KES 1,000.00 towards your loan, ignore this message.",
        "We have not received your loan payment of KES 1,000.00.",
        "Your loan of KES 5,000.00 has been approved. Accept the terms to receive it.",
        "Your loan of KES 5,000.00 has been fully paid.",
        "Reminder: KES 1,000.00 loan repayment will be deducted from your account tomorrow.",
        "Repay your loan of KES 5,000.00 today and borrow KES 8,000.00.")) { message, events ->
        assertTrue(message + events, events.none { it is DebtDrawdownEventFact || it is DebtRepaymentEventFact })
    }

    @Test fun aProductIsNamedAndTwoAmountsAreNotGuessed() {
        assertEquals("Eazzy Loan", (events("EQUITYBANK", "Your Eazzy Loan of KES 5,000.00 has been deposited to your account.")
            .single() as DebtDrawdownEventFact).liability.displayName)
        assertTrue(events("NOVA", "You have paid KES 1,000.00 and KES 50.00 towards your loan.").none { it is DebtRepaymentEventFact })
        assertTrue("A shop can have loan in its name", events("KCB", "KES 1,000.00 paid to Loan Masters Ltd from your account.").none { it is DebtRepaymentEventFact })
    }
}
