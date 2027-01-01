package com.kedevjimmy.pesatrack.data.local

import android.app.Application
import android.content.ContentValues
import android.content.Context
import com.kedevjimmy.pesatrack.domain.learning.nameClue
import com.kedevjimmy.pesatrack.domain.model.TransactionCategory
import com.kedevjimmy.pesatrack.ingestion.resetIngestionStores
import com.kedevjimmy.pesatrack.ui.screens.TransactionCategoryDecisions
import com.kedevjimmy.pesatrack.ui.screens.readSortNames
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** One answer for every payment to a name. All names and amounts are invented. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, manifest = Config.NONE, sdk = [28])
class SortByNameTest {
    private lateinit var context: Context
    private var next = 0

    @Before fun setup() { context = RuntimeEnvironment.getApplication(); clear() }

    @After fun clear() { resetIngestionStores(); context.deleteDatabase("pesatrack.db") }

    private fun add(name: String, direction: String = "EXPENSE", category: String = "UNCATEGORIZED"): Long {
        val at = 1_700_000_000_000L + ++next
        return PesaTrackDatabase.get(context).writableDatabase.insertOrThrow("transactions", null, ContentValues().apply {
            put("transaction_code", "SYNSORT$next"); put("fingerprint", "synthetic-sort-$next")
            put("type", if (direction == "INCOME") "RECEIVED" else "BUY_GOODS"); put("amount_minor", 100_00L); put("fee_minor", 0L)
            put("counterparty", name); put("occurred_at_epoch_ms", at); put("received_at_epoch_ms", at); put("created_at_epoch_ms", at)
            put("source_kind", "sms"); put("direction", direction); put("category", category); put("review_state", "AUTO_CLASSIFIED")
        })
    }

    private fun row(id: Long) = TransactionStore.get(context).getById(id)!!

    @Test fun namesWithTheMostPaymentsComeFirstAndOneAnswerFilesThemAllWithUndo() {
        add("Sample Petrol Station")
        val foods = listOf(add("Sample Foods"), add("Sample Foods", category = "OTHER"), add("Sample Foods"))

        val names = readSortNames(context)
        assertEquals(listOf("Sample Foods", "Sample Petrol Station"), names.map { it.group.label })
        assertEquals(TransactionCategory.EATING_OUT.name, names.first().guess)
        assertTrue(names.first().canRemember)

        val done = TransactionCategoryDecisions(context).sortTogether(names.first().group.ids, TransactionCategory.EATING_OUT.name, true)
        assertTrue(foods.all { row(it).category == TransactionCategory.EATING_OUT.name })
        assertEquals(listOf("Sample Petrol Station"), readSortNames(context).map { it.group.label })

        assertTrue(done.undo.undo(context))
        assertEquals(listOf("UNCATEGORIZED", "OTHER", "UNCATEGORIZED"), foods.map { row(it).category })
    }

    @Test fun onlyABusinessWordGivesAGuess() {
        assertEquals(TransactionCategory.HEALTH, nameClue("SAMPLE PHARMACY LTD"))
        assertEquals(TransactionCategory.GROCERIES, nameClue("Sample Butchery"))
        assertNull(nameClue("Sample Person"))
        assertNull(nameClue("Spanner Works"))
    }
}
