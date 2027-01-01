package com.kedevjimmy.pesatrack.data.local

import android.app.Application
import android.content.ContentValues
import com.kedevjimmy.pesatrack.ingestion.resetIngestionStores
import com.kedevjimmy.pesatrack.ui.screens.TransactionCategoryDecisions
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

/** Every name and amount is invented. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, manifest = Config.NONE, sdk = [28])
class LearntNamesTest {
    private val context get() = RuntimeEnvironment.getApplication()
    private val db get() = PesaTrackDatabase.get(context).writableDatabase
    private val names get() = LearntNames(context)
    private val decisions get() = TransactionCategoryDecisions(context)
    private var count = 0

    @Before fun clean() { resetIngestionStores(); context.deleteDatabase("pesatrack.db"); context.deleteDatabase("pesatrack_statement_activity.db") }
    @After fun close() = clean()

    private fun pay(name: String, phone: String? = null): Long {
        count++
        return db.insertOrThrow("transactions", null, ContentValues().apply {
            put("transaction_code", "SAMPLE00$count"); put("fingerprint", "synthetic-learnt-$count"); put("type", "BUY_GOODS")
            put("amount_minor", 1000L * count); put("fee_minor", 0L); put("counterparty", name); put("counterparty_phone", phone)
            listOf("occurred_at_epoch_ms", "received_at_epoch_ms", "created_at_epoch_ms").forEach { put(it, 1_700_000_000_000L + count) }
            put("source_kind", "manual_entry"); put("direction", "EXPENSE"); put("category", "UNCATEGORIZED"); put("review_state", "NEEDS_REVIEW")
        })
    }
    private fun groupOf(id: Long) = TransactionStore.get(context).getById(id)!!.category
    private fun table(name: String) = db.rawQuery("SELECT * FROM $name", null).use { c ->
        buildList { while (c.moveToNext()) add((0 until c.columnCount).map { c.getString(it) }) } }
    private fun everything() = listOf("transactions", "transaction_allocations", "personal_learning_applications", "identity_category_preferences").map(::table)
    private fun arrives(name: String): Long = pay(name).also { PersonalLearningStore.get(context).applyHighConfidenceTo(listOf(TransactionStore.get(context).getById(it)!!)) }

    /** One sorted by hand, two sorted because of it. */
    private fun teach(name: String, group: String): List<Long> {
        val ids = List(3) { pay(name) }
        decisions.sortOne(ids.first(), group, remember = true)!!
        return ids
    }

    @Test fun listsEachNameWithThePaymentsItSorted() {
        val cafe = teach("Sample Cafe", "EATING_OUT"); teach("Another Shop", "GROCERIES"); pay("Never Taught")
        val before = everything()
        val found = names.read()
        assertEquals(listOf("Another Shop" to "GROCERIES", "Sample Cafe" to "EATING_OUT"), found.map { it.name to it.groupId })
        assertEquals("Newest first, without the one sorted by hand", listOf(cafe[2], cafe[1]), found.last().payments.map { it.id })
        assertEquals("Looking changes nothing", before, everything())
    }

    @Test fun aNewGroupLeavesOldPaymentsAlone() {
        val ids = teach("Sample Cafe", "EATING_OUT")
        val before = everything()
        val undo = names.change(names.read().single().id, "FAMILY", oldToo = false)!!
        assertEquals(List(3) { "EATING_OUT" }, ids.map(::groupOf))
        assertEquals("FAMILY", groupOf(arrives("Sample Cafe")))
        assertEquals("FAMILY", names.read().single().groupId)
        db.delete("transactions", "id > ?", arrayOf(ids.last().toString())); db.delete("personal_learning_applications", "transaction_id > ?", arrayOf(ids.last().toString()))
        assertTrue(undo.undo(context))
        assertEquals(before, everything())
    }

    @Test fun oldPaymentsMoveOnlyWhenAskedAndNeverTheOnesSortedByHand() {
        val ids = teach("Sample Cafe", "EATING_OUT"); val byHand = arrives("Sample Cafe"); val split = arrives("Sample Cafe"); val other = teach("Another Shop", "EATING_OUT")
        TransactionCategoryDecisions(context).classifyOnly(TransactionStore.get(context).getById(byHand)!!, "EATING_OUT")
        db.execSQL("INSERT INTO transaction_allocations VALUES ($split, 0, 'RENT', 400), ($split, 1, 'GROCERIES', 600)")
        val name = names.read().single { it.name == "Sample Cafe" }
        assertEquals(setOf(ids[1], ids[2]), name.payments.filter { it.canMove }.map { it.id }.toSet())
        val before = everything()
        val undo = names.change(name.id, "FAMILY", oldToo = true)!!
        assertEquals(listOf("EATING_OUT", "FAMILY", "FAMILY", "EATING_OUT", "EATING_OUT"), (ids + byHand + split).map(::groupOf))
        assertEquals(List(3) { "EATING_OUT" }, other.map(::groupOf))
        assertTrue(undo.undo(context))
        assertEquals(before, everything())
    }

    @Test fun forgettingChangesNoPaymentAndCanBeUndone() {
        val ids = teach("Sample Cafe", "EATING_OUT")
        val before = everything()
        val undo = names.forget(names.read().single().id)!!
        assertTrue(names.read().isEmpty())
        assertEquals(List(3) { "EATING_OUT" }, ids.map(::groupOf))
        assertTrue(undo.undo(context))
        assertEquals(before, everything())
        names.forget(names.read().single().id)
        assertEquals("A forgotten name is asked about again", "UNCATEGORIZED", groupOf(arrives("Sample Cafe")))
    }

    @Test fun refusesWhatCannotBeRemembered() {
        teach("Sample Cafe", "EATING_OUT")
        val id = names.read().single().id
        val before = everything()
        listOf("INCOME", "SAVINGS", "DEBT_LOAN", "TRANSFER", "OTHER", "NO_SUCH_GROUP").forEach { assertNull(it, names.change(id, it, oldToo = true)) }
        assertNull("A name that is gone is not brought back", names.change("gone", "FAMILY", oldToo = true))
        assertNull(names.forget("gone"))
        assertEquals(before, everything())
        assertFalse(names.statementsFollow())
    }

    @Test fun twoPeopleWithOneNameShowTheirNumbers() {
        listOf("0700000001", "0700000002").forEach { decisions.sortOne(pay("Mary Example", it), "FAMILY", remember = true)!! }
        pay("Mary Example")
        assertEquals(setOf("0700000001", "0700000002"), names.read().map { it.phone!!.replace("254", "0").trimStart('+') }.toSet())
    }
}
