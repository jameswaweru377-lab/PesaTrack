package com.kedevjimmy.pesatrack.ui.screens

import com.kedevjimmy.pesatrack.data.local.PaydayAccountSnapshot
import com.kedevjimmy.pesatrack.data.local.PaydayBalanceQuality
import com.kedevjimmy.pesatrack.data.local.PaydaySpendability
import com.kedevjimmy.pesatrack.domain.model.AccountType
import com.kedevjimmy.pesatrack.domain.model.MoneyAccount
import com.kedevjimmy.pesatrack.domain.rules.TrackedAccountGroup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BrownHomeAccountBalanceTest {
    private val group = TrackedAccountGroup("wallet", "M-PESA", AccountType.MOBILE_WALLET,
        listOf(MoneyAccount("main", "M-PESA", AccountType.MOBILE_WALLET)))

    @Test fun onlyCompleteConfirmedSnapshotsShowMoney() {
        assertEquals(425000L, VerifiedAccountBalancePolicy.groupTotal(group.accountIds, listOf(snapshot(425000L))))
        assertNull(VerifiedAccountBalancePolicy.groupTotal(group.accountIds, emptyList()))
        assertNull(VerifiedAccountBalancePolicy.groupTotal(group.accountIds, listOf(snapshot(null))))
        assertNull(VerifiedAccountBalancePolicy.groupTotal(group.accountIds, listOf(snapshot(425000L, PaydayBalanceQuality.UNKNOWN))))
    }

    @Test fun unrelatedAccountDoesNotBecomeDisplayedMoney() {
        assertNull(VerifiedAccountBalancePolicy.groupTotal(group.accountIds, listOf(snapshot(999000L).copy(accountId = "different"))))
    }

    @Test fun reconstructedLedgerDeltaCannotPassForObservedProviderBalance() {
        assertNull(VerifiedAccountBalancePolicy.groupTotal(group.accountIds,
            listOf(snapshot(735400L, PaydayBalanceQuality.RECONSTRUCTED))))
    }

    private fun snapshot(balance: Long?, quality: PaydayBalanceQuality = PaydayBalanceQuality.OBSERVED) =
        PaydayAccountSnapshot("main", "M-PESA", AccountType.MOBILE_WALLET,
            balance, quality, null, PaydaySpendability.SPENDABLE)
}
