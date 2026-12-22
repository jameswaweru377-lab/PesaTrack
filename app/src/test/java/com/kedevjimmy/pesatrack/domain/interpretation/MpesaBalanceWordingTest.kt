package com.kedevjimmy.pesatrack.domain.interpretation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Wording as M-Pesa sends it, with invented names, codes, numbers and amounts. */
class MpesaBalanceWordingTest {
    private fun balances(body: String, sender: String = "MPESA") =
        FinancialMessageInterpreter.interpret(sender, body).balances.map { it.account.entityKey to it.balanceMinor }

    private val mpesa = "provider:SAFARICOM_MPESA"

    @Test fun balanceRightAfterTheTimeIsReadOnMoneyFromABank() {
        assertEquals(listOf(mpesa to 910_010L), balances("DEMO11AAA1 Confirmed.You have received Ksh7,000.00 from " +
            "Demo Bulk Account 111222 on 2/1/27 at 6:31 PM New M-PESA balance is Ksh9,100.10.  See all your balances now"))
    }

    @Test fun balanceRightAfterTheTimeIsReadOnAPaymentToAnAccount() {
        assertEquals(listOf(mpesa to 880_010L), balances("DEMO11AAA2 Confirmed. Ksh300.00 sent to DEMO TRADERS LIMITED " +
            "for account DEMO0001 on 2/1/27 at 5:43 PM New M-PESA balance is Ksh8,800.10. Transaction cost, Ksh5.00."))
    }

    @Test fun balanceAfterAFullStopIsStillReadOnce() {
        assertEquals(listOf(mpesa to 870_010L), balances("DEMO11AAA3 Confirmed. Ksh100.00 sent to Jane Demo " +
            "on 2/1/27 at 6:23 PM. New M-PESA balance is Ksh8,700.10. Transaction cost, Ksh7.00."))
    }

    @Test fun theDailyLimitAndAShopCalledNewAreNotBalances() {
        assertTrue(balances("DEMO11AAA4 Confirmed. Ksh100.00 sent to Jane Demo on 2/1/27 at 6:23 PM. " +
            "Amount you can transact within the day is 499,000.00.").isEmpty())
        assertTrue(balances("You paid KES 100 New Demo Shop balance is 50", "DEMOPAY").isEmpty())
    }
}
