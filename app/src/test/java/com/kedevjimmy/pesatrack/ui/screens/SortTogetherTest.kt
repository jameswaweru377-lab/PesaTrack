package com.kedevjimmy.pesatrack.ui.screens

import android.app.Application
import android.content.ContentValues
import com.kedevjimmy.pesatrack.data.local.PesaTrackDatabase
import com.kedevjimmy.pesatrack.data.local.TransactionStore
import com.kedevjimmy.pesatrack.ingestion.resetIngestionStores
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, manifest = Config.NONE, sdk = [28])
class SortTogetherTest {
    private val context get() = RuntimeEnvironment.getApplication()
    private var count = 0

    @Before fun clean() { resetIngestionStores(); context.deleteDatabase("pesatrack.db") }
    @After fun close() = clean()

    private fun post(name: String, category: String = "UNCATEGORIZED", state: String = "AUTO_CLASSIFIED", direction: String = "EXPENSE"): Long {
        count++
        return PesaTrackDatabase.get(context).writableDatabase.insertOrThrow("transactions", null, ContentValues().apply {
            put("transaction_code", "SAMPLE00$count"); put("fingerprint", "synthetic-sort-$count"); put("type", "BUY_GOODS")
            put("amount_minor", 1000L * count); put("fee_minor", 0L); put("counterparty", name)
            listOf("occurred_at_epoch_ms", "received_at_epoch_ms", "created_at_epoch_ms").forEach { put(it, 1_700_000_000_000L + count) }
            put("source_kind", "manual_entry"); put("direction", direction); put("category", category); put("review_state", state)
        })
    }
    private fun groupOf(id: Long) = TransactionStore.get(context).getById(id)?.category

    @Test fun oneAnswerSortsTheListedPaymentsAndNothingElse() {
        val listed = List(3) { post("Sample Shop") }
        val sortedMeanwhile = post("Sample Shop", "RENT", "USER_CLASSIFIED")
        val left = post("Sample Shop")
        val other = post("Another Shop")
        val remembered = TransactionCategoryDecisions(context).classifyTogether(listed + sortedMeanwhile, "GROCERIES", remember = false)
        assertFalse(remembered)
        assertEquals(listOf("GROCERIES", "GROCERIES", "GROCERIES"), listed.map(::groupOf))
        assertEquals("RENT", groupOf(sortedMeanwhile))
        assertEquals("UNCATEGORIZED", groupOf(left))
        assertEquals("UNCATEGORIZED", groupOf(other))
    }

    @Test fun rememberingReachesEveryUnsortedPaymentToThatNameWithoutTouchingAmounts() {
        val listed = List(2) { post("Sample Shop") }
        val older = post("Sample Shop")
        val other = post("Another Shop")
        val moneyIn = post("Sample Shop", direction = "INCOME")
        val amounts = { TransactionStore.get(context).transactionsBetween(0L, Long.MAX_VALUE).associate { it.id to it.amountMinor } }
        val before = amounts()
        assertTrue(TransactionCategoryDecisions(context).classifyTogether(listed, "GROCERIES", remember = true))
        assertEquals(listOf("GROCERIES", "GROCERIES", "GROCERIES"), (listed + older).map(::groupOf))
        assertEquals("UNCATEGORIZED", groupOf(other))
        assertEquals("UNCATEGORIZED", groupOf(moneyIn))
        assertEquals(before, amounts())
    }

    @Test fun aNameTooShortToRememberIsStillSorted() {
        val ids = List(2) { post("Q") }
        assertFalse(TransactionCategoryDecisions(context).classifyTogether(ids, "GROCERIES", remember = true))
        assertEquals(listOf("GROCERIES", "GROCERIES"), ids.map(::groupOf))
    }
}
