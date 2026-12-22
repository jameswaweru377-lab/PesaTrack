package com.kedevjimmy.pesatrack.ingestion

import android.app.Application
import android.content.ContentValues
import android.content.Context
import com.kedevjimmy.pesatrack.data.local.AccountOwnershipConsentStore
import com.kedevjimmy.pesatrack.data.local.AccountStore
import com.kedevjimmy.pesatrack.data.local.EverydayMoneyStore
import com.kedevjimmy.pesatrack.data.local.OwnedTransferReviewStore
import com.kedevjimmy.pesatrack.data.local.PaydaySnapshotStore
import com.kedevjimmy.pesatrack.data.local.PesaTrackDatabase
import com.kedevjimmy.pesatrack.data.local.TransactionStore
import com.kedevjimmy.pesatrack.data.local.UnseenMoneyStore
import com.kedevjimmy.pesatrack.domain.model.AccountType
import com.kedevjimmy.pesatrack.domain.model.MoneyDirection
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** A bank that never reports money coming in. Invented amounts in an isolated database. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, manifest = Config.NONE, sdk = [28])
class UnseenMoneyLedgerTest {
    private lateinit var context: Context
    private lateinit var bank: String
    private val mpesa = AccountStore.DEFAULT_MPESA_ID
    private val hour = 3_600_000L
    private val now = System.currentTimeMillis()
    private val movedAt = now - hour

    @Before fun setup() {
        context = RuntimeEnvironment.getApplication()
        resetIngestionStores()
        context.deleteDatabase("pesatrack.db")
        bank = AccountStore.get(context).save("Sample Bank", AccountType.BANK).id
        // A saved account number is what lets the person type a balance for it.
        db().execSQL("UPDATE money_accounts SET identifier='000111' WHERE id=?", arrayOf(bank))
        listOf(bank, mpesa).forEach { AccountOwnershipConsentStore(context).recordConsent(it, true) }
    }

    @After fun cleanup() {
        resetIngestionStores()
        context.deleteDatabase("pesatrack.db")
    }

    private fun db() = PesaTrackDatabase.get(context).writableDatabase
    private fun store() = TransactionStore.get(context)
    private fun unseen() = UnseenMoneyStore(context)
    private fun gaps() = store().transactionsBetween(0L, Long.MAX_VALUE).filter { it.sourceKind == UnseenMoneyStore.SOURCE_KIND }
    private fun balance(id: String = bank) = PaydaySnapshotStore.get(context)
        .currentAccountSnapshot(AccountStore.get(context).listAccounts().single { it.id == id }, System.currentTimeMillis()).balanceMinor

    private fun typedBalance(amount: Long, at: Long = now - 48 * hour, account: String = bank) =
        db().insertOrThrow("account_balance_observations", null, ContentValues().apply {
            put("observation_key", "typed-$account-$at"); put("entity_key", "user-account:$account"); put("account_id", account)
            put("balance_minor", amount); put("confidence", "HIGH"); put("observed_at_epoch_ms", at)
            put("source_kind", "user_balance_check"); put("created_at_epoch_ms", at)
        })

    private fun row(id: Long, account: String, direction: String, amount: Long, at: Long, linked: String? = null,
        balance: Long? = null, review: String = "AUTO_CLASSIFIED") =
        db().insertOrThrow("transactions", null, ContentValues().apply {
            put("id", id); put("fingerprint", "unseen-test-$id"); put("type", "OTHER"); put("amount_minor", amount); put("fee_minor", 0L)
            put("counterparty", "SAMPLE NAME"); put("occurred_at_epoch_ms", at); put("received_at_epoch_ms", at)
            put("created_at_epoch_ms", at); put("source_kind", "sms"); put("direction", direction)
            put("category", if (direction == "TRANSFER") "TRANSFER" else "UNCATEGORIZED"); put("review_state", review)
            put("account_id", account); if (linked != null) put("linked_account_id", linked); if (balance != null) put("balance_minor", balance)
        })

    private fun moveToMpesa(id: Long, amount: Long, at: Long = movedAt) = row(id, bank, "TRANSFER", amount, at, linked = mpesa)

    @Test fun theGapIsRecordedOnceAndShownAsNotYetClassified() {
        typedBalance(200_000L)
        moveToMpesa(1, 500_000L)
        val summary = store().activitySnapshotBetween(0L, now + hour).summary
        assertEquals(300_000L, gaps().single().amountMinor)
        assertEquals("Never income before you say so", 0L, summary.incomeMinor)
        assertEquals(300_000L, summary.unresolvedCreditsMinor)
        assertEquals("Net agrees with what is shown", 300_000L, summary.netMinor)
        assertEquals("The bank never goes below zero", 0L, balance())
        val question = store().activityReviewOverview(performMaintenance = false).reviewGroups.single()
        assertEquals(gaps().single().id, question.representativeTransactionId)
        repeat(2) { assertTrue(!unseen().reconcile()) }
        assertEquals(1, gaps().size)
    }

    @Test fun anUnknownBalanceIsNotZero() {
        moveToMpesa(1, 500_000L)
        assertTrue(!unseen().reconcile())
        assertTrue(gaps().isEmpty())
        assertNull(balance())
    }

    @Test fun anAccountYouHaveNotConfirmedIsLeftAlone() {
        val other = AccountStore.get(context).save("Other Bank", AccountType.BANK).id
        typedBalance(0L, account = other)
        row(1, other, "TRANSFER", 500_000L, movedAt, linked = mpesa)
        unseen().reconcile()
        assertTrue(gaps().isEmpty())
    }

    @Test fun moneyWaitingForReviewIsNotCountedAgain() {
        typedBalance(0L)
        row(2, bank, "INCOME", 500_000L, movedAt - hour, review = "NEEDS_REVIEW")
        moveToMpesa(1, 500_000L)
        unseen().reconcile()
        assertTrue(gaps().isEmpty())
    }

    @Test fun aLateMessageReplacesTheGapEvenAfterAnAnswer() {
        typedBalance(0L)
        moveToMpesa(1, 500_000L)
        unseen().reconcile()
        store().classifyManually(gaps().single().id, "INCOME", MoneyDirection.INCOME)
        assertTrue("Your answer stays", !unseen().reconcile())
        assertEquals("USER_CLASSIFIED", gaps().single().reviewState)
        row(12, bank, "INCOME", 200_000L, movedAt - hour)
        unseen().reconcile()
        assertEquals("Only what is still unexplained", 300_000L, gaps().single().amountMinor)
        assertEquals("A new amount is asked again", "UNCATEGORIZED", gaps().single().category)
        row(13, bank, "INCOME", 300_000L, movedAt - hour)
        unseen().reconcile()
        assertTrue(gaps().isEmpty())
        assertEquals(0L, balance())
    }

    @Test fun aHigherBalanceTypedLaterIsAskedAbout() {
        typedBalance(1_000_000L)
        moveToMpesa(1, 500_000L)
        unseen().reconcile()
        assertTrue("The numbers add up", gaps().isEmpty())
        EverydayMoneyStore(context).saveObservedBalance(bank, 900_000L, 500_000L)
        assertEquals(400_000L, gaps().single().amountMinor)
        assertEquals("The balance is the one you typed", 900_000L, balance())
        EverydayMoneyStore(context).saveObservedBalance(bank, 950_000L, 900_000L)
        assertEquals("Correcting a typing mistake is not new money", 1, gaps().size)
    }

    @Test fun aWalletBalanceIsNeverReadAsTheBanks() {
        typedBalance(700_000L)
        row(1, bank, "TRANSFER", 500_000L, movedAt, linked = mpesa, balance = 550_000L)
        unseen().reconcile()
        assertTrue(gaps().isEmpty())
        assertEquals(200_000L, balance())
    }

    @Test fun sayingWhichAccountItCameFromFindsTheGapAndCanBeUndone() {
        typedBalance(100_000L)
        row(1, mpesa, "INCOME", 500_000L, movedAt, balance = 550_000L)
        assertTrue(store().markReceivedOwnMoney(1, bank))
        val moved = store().getById(1)!!
        assertEquals(listOf(bank, mpesa, "TRANSFER"), listOf(moved.accountId, moved.linkedAccountId, moved.direction))
        assertEquals(400_000L, gaps().single().amountMinor)
        assertEquals("M-Pesa keeps the balance its message gave", 550_000L, balance(mpesa))
        store().classifyManually(1, "INCOME", MoneyDirection.INCOME)
        val back = store().getById(1)!!
        assertEquals(mpesa, back.accountId)
        assertNull(back.linkedAccountId)
        unseen().reconcile()
        assertTrue("No transfer, no gap", gaps().isEmpty())
        assertEquals(100_000L, balance())
    }

    @Test fun ownMoneyFromAnUntrackedAccountStillArrives() {
        typedBalance(0L)
        moveToMpesa(1, 500_000L)
        unseen().reconcile()
        assertTrue(store().markReceivedOwnMoney(gaps().single().id, null))
        assertEquals("Money in, not out", 0L, balance())
        assertTrue(!unseen().reconcile())
    }

    @Test fun aGapIsNeverOfferedAsTheOtherHalfOfATransfer() {
        typedBalance(0L)
        moveToMpesa(1, 500_000L)
        row(2, mpesa, "EXPENSE", 500_000L, movedAt - 60_000L)
        unseen().reconcile()
        assertEquals(1, gaps().size)
        assertTrue(OwnedTransferReviewStore(context).pendingCandidates().isEmpty())
    }
}
