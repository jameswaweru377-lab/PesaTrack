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
import org.junit.Assert.assertThrows
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** Saying which account paid, when no message did. Invented amounts in an isolated database. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, manifest = Config.NONE, sdk = [28])
class ChosenAccountTest {
    private lateinit var context: Context
    private lateinit var bank: String
    private val at = System.currentTimeMillis() - 3_600_000L

    @Before fun setup() {
        context = RuntimeEnvironment.getApplication()
        resetIngestionStores()
        context.deleteDatabase("pesatrack.db")
        bank = AccountStore.get(context).save("Sample Bank", AccountType.BANK).id
        AccountOwnershipConsentStore(context).recordConsent(bank, true)
    }

    @After fun cleanup() {
        resetIngestionStores()
        context.deleteDatabase("pesatrack.db")
    }

    private fun store() = TransactionStore.get(context)
    private fun row(id: Long, account: String? = null, review: String = "USER_CLASSIFIED", evidence: String? = null, linked: String? = null) =
        PesaTrackDatabase.get(context).writableDatabase.insertOrThrow("transactions", null, ContentValues().apply {
            put("id", id); put("fingerprint", "chosen-$id"); put("type", "OTHER"); put("amount_minor", 124_000L); put("fee_minor", 0L)
            put("counterparty", "SAMPLE MART"); put("occurred_at_epoch_ms", at); put("received_at_epoch_ms", at); put("created_at_epoch_ms", at)
            put("source_kind", "sms"); put("direction", "EXPENSE"); put("category", "SHOPPING"); put("review_state", review)
            put("balance_minor", 815_000L); put("account_id", account); put("linked_account_id", linked); put("evidence_source", evidence)
        })
    private fun balance() = PaydaySnapshotStore.get(context)
        .currentAccountSnapshot(AccountStore.get(context).listAccounts().single { it.id == bank }, System.currentTimeMillis()).balanceMinor

    @Test fun theChoiceFillsOnlyTheAccountAndCanBeTakenBack() {
        row(1)
        val before = store().getById(1)!!
        val spent = store().activitySnapshotBetween(0L, Long.MAX_VALUE).summary.spentMinor
        assertTrue(store().canChooseAccount(before))
        assertTrue(store().chooseAccount(1, bank))
        val after = store().getById(1)!!
        assertEquals(before.copy(accountId = bank, evidenceSource = after.evidenceSource, payCycleId = after.payCycleId), after)
        assertEquals("The balance in the message is now this account's", 815_000L, balance())
        assertEquals(spent, store().activitySnapshotBetween(0L, Long.MAX_VALUE).summary.spentMinor)
        assertTrue(store().hasChosenAccount(after))
        assertTrue(store().chooseAccount(1, null))
        assertEquals(null, store().getById(1)!!.accountId)
        assertNull(balance())
        assertTrue(store().canChooseAccount(store().getById(1)!!))
    }

    @Test fun anAccountKnownAnotherWayIsNeverChanged() {
        row(1, account = AccountStore.DEFAULT_MPESA_ID)
        row(2, review = "EXCLUDED")
        row(3, evidence = "refund_match")
        row(4, linked = bank)
        (1L..4L).forEach { id ->
            val before = store().getById(id)
            assertTrue(!store().chooseAccount(id, bank))
            assertTrue(!store().chooseAccount(id, null))
            assertEquals(before, store().getById(id))
        }
        assertTrue(!store().chooseAccount(99, bank))
    }

    @Test fun onlyYourOwnAccountsCanBeChosen() {
        row(1)
        val notMine = AccountStore.get(context).save("Other Bank", AccountType.BANK).id
        listOf(notMine, "missing").forEach { assertThrows(IllegalArgumentException::class.java) { store().chooseAccount(1, it) } }
        assertNull(store().getById(1)!!.accountId)
    }
}
