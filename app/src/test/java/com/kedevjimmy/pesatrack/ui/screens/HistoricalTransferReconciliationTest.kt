package com.kedevjimmy.pesatrack.ui.screens

import android.app.Application
import com.kedevjimmy.pesatrack.data.local.AccountOwnershipConsentStore
import com.kedevjimmy.pesatrack.data.local.AccountStore
import com.kedevjimmy.pesatrack.data.local.PesaTrackDatabase
import com.kedevjimmy.pesatrack.data.local.TransactionStore
import com.kedevjimmy.pesatrack.domain.model.AccountType
import com.kedevjimmy.pesatrack.domain.model.MoneyDirection
import com.kedevjimmy.pesatrack.domain.model.MpesaTransactionType
import com.kedevjimmy.pesatrack.domain.model.ParsedMpesaTransaction
import com.kedevjimmy.pesatrack.domain.model.ReviewState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, manifest = Config.NONE, sdk = [28])
class HistoricalTransferReconciliationTest {
    @Test fun ownershipReplayMovesOneExpenseOnceAndHonorsTheUsersOtherDecision() {
        val context = RuntimeEnvironment.getApplication()
        PesaTrackDatabase.resetForTests()
        context.deleteDatabase("pesatrack.db")
        try {
            val consent = AccountOwnershipConsentStore(context)
            val bank = consent.createOwnedAccount("Sample Bank", AccountType.BANK)
            val wallet = consent.createOwnedAccount("Sample Wallet", AccountType.MOBILE_WALLET)
            val store = TransactionStore.get(context)
            val at = 1_700_000_000_000L
            fun replay(code: String, amount: Long) {
                store.insertIfNew(
                    parsed = ParsedMpesaTransaction(transactionCode = code,
                        type = MpesaTransactionType.SENT_MONEY, amountMinor = amount,
                        counterparty = null, counterpartyPhone = "0711111111", feeMinor = 50,
                        balanceMinor = null, occurredAtText = null, rawMessage = "invented payment"),
                    sourcePackage = null, sourceKind = "interpreted_synthetic", receivedAtEpochMs = at,
                    accountIdOverride = bank.id, directionOverride = MoneyDirection.EXPENSE,
                    reviewStateOverride = ReviewState.AUTO_CLASSIFIED, rebuildPayCycles = false,
                    runRelationshipReconciliation = false, runMirrorCorrelation = false
                )
            }
            fun read() = store.activitySnapshotBetween(at, at + 1000, performMaintenance = false)
            replay("SAMPLE0001", 10000)
            replay("SAMPLE0002", 20000)
            assertEquals(30000L, read().summary.spentMinor)
            PesaTrackDatabase.get(context).writableDatabase.execSQL(
                "UPDATE transactions SET review_state='USER_CLASSIFIED' WHERE transaction_code='SAMPLE0002'")
            AccountStore.get(context).updateIdentifier(wallet.id, "0711111111")
            repeat(2) {
                replay("SAMPLE0001", 10000)
                replay("SAMPLE0002", 20000)
                val snapshot = read()
                assertEquals(2, snapshot.transactions.size)
                assertEquals(10000L, snapshot.summary.transferMinor)
                assertEquals(20000L, snapshot.summary.spentMinor)
                assertEquals(100L, snapshot.summary.feesMinor)
                assertEquals(-20100L, snapshot.summary.netMinor)
                assertEquals(wallet.id, snapshot.transactions.single { it.amountMinor == 10000L }.linkedAccountId)
                assertNull(snapshot.transactions.single { it.amountMinor == 20000L }.linkedAccountId)
            }
        } finally {
            PesaTrackDatabase.resetForTests()
            context.deleteDatabase("pesatrack.db")
        }
    }
}
