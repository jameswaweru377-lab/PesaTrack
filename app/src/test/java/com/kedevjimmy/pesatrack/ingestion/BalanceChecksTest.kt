package com.kedevjimmy.pesatrack.ingestion

import android.app.Application
import android.content.ContentValues
import android.content.Context
import com.kedevjimmy.pesatrack.data.local.AccountOwnershipConsentStore
import com.kedevjimmy.pesatrack.data.local.AccountStore
import com.kedevjimmy.pesatrack.data.local.BalanceCheckRecord
import com.kedevjimmy.pesatrack.data.local.BalanceChecks
import com.kedevjimmy.pesatrack.data.local.EverydayMoneyStore
import com.kedevjimmy.pesatrack.data.local.PaydaySnapshotStore
import com.kedevjimmy.pesatrack.data.local.PesaTrackDatabase
import com.kedevjimmy.pesatrack.data.local.TransactionStore
import com.kedevjimmy.pesatrack.domain.model.AccountType
import com.kedevjimmy.pesatrack.domain.model.TransactionCategory
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** What a person's own balance checks say. Invented amounts in an isolated database. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, manifest = Config.NONE, sdk = [28])
class BalanceChecksTest {
    private lateinit var context: Context
    private lateinit var bank: String
    private val mpesa = AccountStore.DEFAULT_MPESA_ID
    private val minute = 60_000L
    private val day = 86_400_000L
    private val now = System.currentTimeMillis()

    @Before fun setup() {
        context = RuntimeEnvironment.getApplication()
        resetIngestionStores()
        context.deleteDatabase("pesatrack.db")
        bank = AccountStore.get(context).save("Sample Bank", AccountType.BANK).id
        PesaTrackDatabase.get(context).writableDatabase.execSQL("UPDATE money_accounts SET identifier='000111' || id WHERE id IN (?,?)", arrayOf(bank, mpesa))
        listOf(bank, mpesa).forEach { AccountOwnershipConsentStore(context).recordConsent(it, true) }
    }

    @After fun cleanup() {
        resetIngestionStores()
        context.deleteDatabase("pesatrack.db")
    }

    private fun seen(balance: Long, at: Long, account: String = bank, kind: String = "user_balance_check") =
        PesaTrackDatabase.get(context).writableDatabase.insertOrThrow("account_balance_observations", null, ContentValues().apply {
            put("observation_key", "$kind-$account-$at"); put("entity_key", "user-account:$account"); put("account_id", account)
            put("balance_minor", balance); put("confidence", "HIGH"); put("observed_at_epoch_ms", at)
            put("source_kind", kind); put("created_at_epoch_ms", at)
        })
    private fun account(id: String) = AccountStore.get(context).listAccounts().single { it.id == id }
    private fun history(id: String = bank) = BalanceChecks(context).history(account(id))
    private fun balance(id: String = bank) = PaydaySnapshotStore.get(context).currentAccountSnapshot(account(id)).balanceMinor
    private fun spend(amount: Long, at: Long, id: String = bank) = assertTrue(EverydayMoneyStore(context)
        .addEntry("token-$amount-$at", id, amount, at, "Sample shop", TransactionCategory.GROCERIES.name, false))
    private fun BalanceCheckRecord.figures() = balanceMinor to differenceMinor

    @Test fun aCheckThatIsRightSaysSoAndOneThatIsNotGivesTheDifference() {
        seen(5_000_000L, now - 10 * day)
        spend(180_000L, now - 8 * day)
        val store = EverydayMoneyStore(context)
        // 50,000 less the 1,800 spent is 48,200.
        store.saveObservedBalance(bank, 4_820_000L, 4_820_000L)
        assertEquals(listOf(4_820_000L to 0L, 5_000_000L to null), history().map { it.figures() })
        assertEquals(setOf(bank), BalanceChecks(context).lastChecked().keys)
        assertThrows(IllegalArgumentException::class.java) { store.saveObservedBalance(bank, 1L, 5_000_000L) }
        assertEquals("A refused save leaves no check", 2, history().size)
    }

    @Test fun aMissingAmountIsNeverSpentUntilItIsAddedAndThenTheBalanceStays() {
        seen(4_820_000L, now - 10 * day)
        seen(4_760_000L, now - 5 * minute)
        assertEquals(-60_000L, history().first().differenceMinor)
        assertEquals("Nothing is recorded by itself", 0L, TransactionStore.get(context).activitySnapshot().summary.spentMinor)
        spend(40_000L, history().first().atMs - 1)
        assertEquals("200 is still not explained", -20_000L, history().first().differenceMinor)
        spend(20_000L, history().first().atMs - 1)
        assertEquals(0L, history().first().differenceMinor)
        assertEquals("The balance is the one the person read", 4_760_000L, balance())
        assertEquals(60_000L, TransactionStore.get(context).activitySnapshot().summary.spentMinor)
    }

    @Test fun fixingATypingMistakeIsNotMissingMoney() {
        seen(4_820_000L, now - 10 * day)
        seen(47_600_000L, now - 5 * minute)
        seen(4_760_000L, now - 2 * minute)
        assertEquals(listOf(4_760_000L to -60_000L, 4_820_000L to null), history().map { it.figures() })
    }

    @Test fun aLaterCheckOnTheSameDayIsItsOwn() {
        seen(4_820_000L, now - 10 * day)
        seen(4_760_000L, now - 90 * minute)
        seen(4_750_000L, now - 30 * minute)
        assertEquals(listOf(-10_000L, -60_000L, null), history().map { it.differenceMinor })
    }

    @Test fun mpesaIsComparedWithItsOwnMessagesAndAnAddedPaymentExplainsIt() {
        seen(1_245_000L, now - 2 * day, mpesa, "sms")
        seen(1_215_000L, now - 5 * minute, mpesa)
        assertEquals(-30_000L, history(mpesa).single().differenceMinor)
        spend(30_000L, history(mpesa).single().atMs - 1, mpesa)
        assertEquals(0L, history(mpesa).single().differenceMinor)
        assertEquals(1_215_000L, balance(mpesa))
    }

    @Test fun balancesFromMessagesAreNotChecksAndAnUnknownStartIsNotGuessed() {
        seen(900_000L, now - day, bank, "sms")
        assertTrue(history().isEmpty())
        assertTrue(BalanceChecks(context).lastChecked().isEmpty())
        seen(100_000L, now - 3 * day)
        assertNull("The later balance is not read backwards", history().single().differenceMinor)
    }
}
