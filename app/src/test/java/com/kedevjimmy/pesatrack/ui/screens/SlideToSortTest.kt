package com.kedevjimmy.pesatrack.ui.screens

import android.app.Application
import android.content.ContentValues
import com.kedevjimmy.pesatrack.data.local.PersonalLearningStore
import com.kedevjimmy.pesatrack.data.local.PesaTrackDatabase
import com.kedevjimmy.pesatrack.data.local.TransactionStore
import com.kedevjimmy.pesatrack.ingestion.resetIngestionStores
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, manifest = Config.NONE, sdk = [28])
class SlideToSortTest {
    private val context get() = RuntimeEnvironment.getApplication()
    private val db get() = PesaTrackDatabase.get(context).writableDatabase
    private val decisions get() = TransactionCategoryDecisions(context)
    private var count = 0

    @Before fun clean() { resetIngestionStores(); context.deleteDatabase("pesatrack.db") }
    @After fun close() = clean()

    private fun post(name: String, category: String = "UNCATEGORIZED", state: String = "AUTO_CLASSIFIED", more: ContentValues.() -> Unit = {}): Long {
        count++
        return db.insertOrThrow("transactions", null, ContentValues().apply {
            put("transaction_code", "SAMPLE00$count"); put("fingerprint", "synthetic-slide-$count"); put("type", "BUY_GOODS")
            put("amount_minor", 1000L * count); put("fee_minor", 0L); put("counterparty", name)
            listOf("occurred_at_epoch_ms", "received_at_epoch_ms", "created_at_epoch_ms").forEach { put(it, 1_700_000_000_000L + count) }
            put("source_kind", "manual_entry"); put("direction", "EXPENSE"); put("category", category); put("review_state", state); more()
        })
    }
    private fun row(id: Long) = TransactionStore.get(context).getById(id)!!
    private fun groupOf(id: Long) = row(id).category
    private fun table(name: String) = db.rawQuery("SELECT * FROM $name", null).use { c ->
        buildList { while (c.moveToNext()) add((0 until c.columnCount).map { c.getString(it) }) } }
    private fun everything() = listOf("transactions", "transaction_allocations", "personal_learning_applications", "identity_category_preferences").map(::table)

    @Test fun undoPutsBackThePaymentAndEveryRememberedOne() {
        val slid = post("Sample Shop", state = "NEEDS_REVIEW"); val same = List(2) { post("Sample Shop") }; val other = post("Another Shop")
        val before = everything()
        val saved = decisions.sortOne(slid, "GROCERIES", remember = true)!!
        assertEquals(3, saved.undo.changed)
        assertFalse(saved.onlyThis)
        assertEquals(listOf("GROCERIES", "GROCERIES", "GROCERIES", "UNCATEGORIZED"), (listOf(slid) + same + other).map(::groupOf))
        assertTrue(saved.undo.undo(context))
        assertEquals("Nothing may differ from before the slide", before, everything())
        assertNull(PersonalLearningStore.get(context).preferenceFor(row(slid)))
    }

    @Test fun withoutRememberOnlyThatPaymentChanges() {
        val slid = post("Sample Shop"); val same = post("Sample Shop")
        assertEquals(1, decisions.sortOne(slid, "RENT", remember = false)!!.undo.changed)
        assertEquals(listOf("RENT", "UNCATEGORIZED"), listOf(slid, same).map(::groupOf))
        assertTrue(table("identity_category_preferences").isEmpty())
    }

    @Test fun undoBringsBackAnOlderRememberedAnswerAndASplit() {
        val first = post("Sample Shop")
        decisions.sortOne(first, "GROCERIES", remember = true)
        val learned = post("Sample Shop")
        PersonalLearningStore.get(context).applyHighConfidenceTo(listOf(row(learned)))
        db.execSQL("INSERT INTO transaction_allocations VALUES ($learned, 0, 'RENT', 400), ($learned, 1, 'GROCERIES', 1600)")
        val before = everything()
        val saved = decisions.sortOne(learned, "RENT", remember = true)!!
        assertEquals("RENT", groupOf(learned))
        assertTrue(saved.undo.undo(context))
        assertEquals(before, everything())
    }

    @Test fun undoKeepsANewerAnswer() {
        val slid = post("Sample Shop"); val same = post("Sample Shop")
        val saved = decisions.sortOne(slid, "GROCERIES", remember = true)!!
        TransactionCategoryDecisions(context).classifyOnly(row(same), "RENT")
        assertTrue(saved.undo.undo(context))
        assertEquals("UNCATEGORIZED", groupOf(slid))
        assertEquals("The person changed this one again", "RENT", groupOf(same))
        assertFalse("A second Undo has nothing left to do", saved.undo.undo(context))
    }

    @Test fun myAccountIsATransferAndCanBeUndone() {
        val slid = post("Sample Shop")
        val before = everything()
        val saved = decisions.sortOne(slid, "TRANSFER", remember = true)!!
        assertEquals("TRANSFER", row(slid).direction)
        assertTrue(table("identity_category_preferences").isEmpty())
        assertTrue(saved.undo.undo(context))
        assertEquals(before, everything())
    }

    @Test fun onlyOrdinarySpendingSlides() {
        assertTrue(canSlideToSort(row(post("Sample Shop"))))
        assertTrue("One already sorted can get another group", canSlideToSort(row(post("Sample Shop", "GROCERIES", "USER_CLASSIFIED"))))
        val never = listOf(post("In") { put("direction", "INCOME") }, post("Own", "TRANSFER") { put("direction", "TRANSFER") }, post("Loan", "DEBT_LOAN"),
            post("Left out", state = "EXCLUDED"), post("Refund") { put("relation_type", "REFUND") }, post("Back") { put("type", "REVERSAL") })
        val before = everything()
        never.forEach { assertFalse(canSlideToSort(row(it))); assertNull(decisions.sortOne(it, "RENT", remember = true)) }
        assertNull("A payment that is gone", decisions.sortOne(9_999, "RENT", remember = true))
        assertEquals(before, everything())
    }

    @Test fun theLearnedGroupComesFirstAndThePresentOneIsLeftOut() {
        val all = listOf("SHOPPING", "GROCERIES", "EATING_OUT", "TRANSPORT", "FAMILY", "RENT", "ELECTRICITY", "PHONE_AND_DATA", "HEALTH")
        assertEquals(listOf("HEALTH", "SHOPPING", "GROCERIES", "EATING_OUT", "TRANSPORT", "FAMILY", "RENT"), slideTileIds("HEALTH", "UNCATEGORIZED", all))
        assertEquals(listOf("GROCERIES", "RENT"), slideTileIds("GONE", "SHOPPING", listOf("SHOPPING", "GROCERIES", "RENT")))
    }
}
