package com.kedevjimmy.pesatrack.ui

import android.app.Application
import android.content.ContentValues
import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import com.kedevjimmy.pesatrack.R
import com.kedevjimmy.pesatrack.data.local.*
import com.kedevjimmy.pesatrack.ui.screens.ReceivableHistoryReview
import com.kedevjimmy.pesatrack.ui.theme.PesaTrackTheme
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Finding loans from search to save, against a real database. Every name, number and amount is invented. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = Application::class, sdk = [35], qualifiers = "w390dp-h1600dp-xhdpi")
class FindLoansJourneyTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private lateinit var context: Context
    private val db get() = PesaTrackDatabase.get(context).writableDatabase
    private var savedId: String? = null
    private val store get() = PersonalReceivableStore(context)
    @Before fun setup() {
        context = RuntimeEnvironment.getApplication()
        PesaTrackDatabase.resetForTests(); context.deleteDatabase("pesatrack.db"); context.deleteDatabase("pesatrack_statement_activity.db")
    }
    @After fun cleanup() { PesaTrackDatabase.resetForTests(); context.deleteDatabase("pesatrack.db") }

    private fun row(index: Int, sent: Boolean, amount: Long, name: String = "Sample Borrower", phone: String? = null, state: String = "USER_CLASSIFIED"): Long {
        val time = System.currentTimeMillis() - 600_000 + index
        return db.insertOrThrow("transactions", null, ContentValues().apply {
            put("fingerprint", "find-loans-$index"); put("transaction_code", "FINDLOAN$index")
            put("type", if (sent) "SENT_MONEY" else "RECEIVED")
            put("amount_minor", amount); put("fee_minor", 0L); put("counterparty", name)
            put("counterparty_phone", phone); put("occurred_at_epoch_ms", time)
            put("received_at_epoch_ms", time); put("created_at_epoch_ms", time)
            put("source_kind", "synthetic_test"); put("direction", if (sent) "EXPENSE" else "INCOME")
            put("category", "EATING_OUT"); put("review_state", state)
            put("account_id", AccountStore.DEFAULT_MPESA_ID)
        })
    }
    private fun text(id: Int, vararg values: Any) = context.getString(id, *values)
    private fun wait(text: String) = compose.waitUntil(20_000) { compose.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty() }
    private fun press(text: String) = compose.onNode(hasText(text) and hasClickAction()).performClick()
    private fun tick(id: Long) = compose.onNodeWithTag("loan-choice-$id")
    private fun open(name: String = "Sample Borrower", phone: String? = null) {
        compose.setContent { PesaTrackTheme { ReceivableHistoryReview(null, name, phone, {}, { savedId = it }, null) } }
        compose.waitForIdle()
    }
    private fun waitFor(tag: String) = compose.waitUntil(20_000) { compose.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty() }
    private fun start() { open(); waitFor("select-page-loans") }

    @Test fun nothingStartsTickedAndNothingIsSavedEarly() {
        val loan = row(1, true, 10_000)
        start()
        tick(loan).assertIsOff()
        compose.onNode(hasText(text(R.string.find_next)) and hasClickAction()).assertIsNotEnabled()
        assertTrue(store.people().isEmpty())
    }

    @Test fun tickAllThenUntickTheGiftsOnBothSides() {
        val loan = row(1, true, 160_000)
        val gift = row(2, true, 10_000)
        val paid = row(3, false, 30_000)
        val present = row(4, false, 5_000)
        start()
        compose.onNodeWithTag("select-page-loans").performClick()
        tick(loan).assertIsOn()
        tick(gift).assertIsOn().performClick().assertIsOff()
        compose.onNodeWithText("KES 1,600").assertExists()
        press(text(R.string.find_next_back))
        wait(text(R.string.find_which_back))
        tick(paid).assertIsOff()
        compose.onNodeWithTag("select-page-loans").performClick()
        tick(present).performClick()
        press(text(R.string.find_next))
        wait("KES 1,300")
        compose.onNodeWithText(context.resources.getQuantityString(R.plurals.find_gifts_out, 2, 2)).assertExists()
        assertTrue("Nothing is saved before Save", store.people().isEmpty())
        press(text(R.string.find_save))
        compose.waitUntil(10_000) { savedId != null }
        assertEquals(130_000L, store.people().single().outstandingMinor)
        assertEquals("A gift either way is remembered", setOf(gift, present), ReceivableHistoryRepository(context).exclusions(savedId!!))
        assertEquals(160_000L, TransactionStore.get(context).getById(loan)!!.amountMinor)
        assertEquals(paid, store.events(savedId!!).single { it.kind == PersonalReceivableStore.REPAID }.transactionId)
    }

    @Test fun onlyPartOfAPaymentCanBeALoan() {
        row(1, true, 160_000)
        start()
        press("1,600")
        wait(text(R.string.find_only_part))
        press(text(R.string.find_only_part))
        compose.onNodeWithTag("history-amount").performTextInput("1600")
        compose.onNode(hasText(text(R.string.find_done)) and hasClickAction()).assertIsNotEnabled()
        compose.onNodeWithTag("history-amount").performTextReplacement("800")
        press(text(R.string.find_done))
        press(text(R.string.find_next))
        wait(text(R.string.find_nothing_saved))
        press(text(R.string.find_save))
        compose.waitUntil(10_000) { savedId != null }
        assertEquals(80_000L, store.people().single().outstandingMinor)
    }

    @Test fun peopleWithOneNameAndTwoNumbersArePickedApart() {
        val mine = row(1, true, 10_000, phone = "0700000001")
        val other = row(2, true, 20_000, phone = "0700000002")
        open()
        wait("0700000001")
        press("0700000001, " + context.resources.getQuantityString(R.plurals.find_payments, 1, 1))
        waitFor("loan-choice-$mine")
        tick(other).assertDoesNotExist()
    }

    @Test fun unsortedPaymentsCannotBeTicked() {
        val waiting = row(1, true, 10_000, state = "NEEDS_REVIEW")
        val loan = row(2, true, 20_000)
        start()
        compose.onNodeWithTag("select-page-loans").performClick()
        tick(loan).assertIsOn()
        tick(waiting).assertDoesNotExist()
        compose.onNodeWithText("Sort it in Review first.").assertExists()
    }

    @Test fun payingBackMoreThanWasLentIsExplained() {
        row(1, true, 10_000)
        val paid = row(2, false, 30_000)
        start()
        compose.onNodeWithTag("select-page-loans").performClick()
        press(text(R.string.find_next_back))
        wait(text(R.string.find_which_back))
        tick(paid).performClick()
        press(text(R.string.find_next))
        wait("They paid back more than you had lent by that day")
        assertTrue(store.people().isEmpty())
    }

    @Test fun aGiftThatChangedSinceItWasShownIsRefused() {
        val loan = row(1, true, 10_000); val gift = row(2, false, 5_000)
        val rows = TransactionStore.get(context)
        val stale = rows.getById(gift)!!
        db.execSQL("UPDATE transactions SET amount_minor = 6000 WHERE id = $gift")
        assertThrows(IllegalArgumentException::class.java) {
            store.confirmHistory(null, "Sample Borrower", null, listOf(ReceivableHistorySelection(rows.getById(loan)!!, PersonalReceivableStore.LENT, 10_000)), listOf(stale))
        }
        assertTrue("Nothing is half saved", store.people().isEmpty())
    }

    @Test fun untickingOneTickedByHandDoesNotCallItAGift() {
        val loan = row(1, true, 10_000)
        start()
        tick(loan).performClick().assertIsOn().performClick().assertIsOff()
        compose.onNodeWithText(text(R.string.find_gift)).assertDoesNotExist()
    }

    @Test fun aPaymentOnlyInAStatementIsAddedOnceAndIsNotALoanYet() {
        StatementSamples(context).saveMpesa(listOf(9))
        open("")
        wait(text(R.string.find_who))
        compose.onNodeWithTag("history-query").performTextInput("Asha Sample")
        wait(text(R.string.find_statements))
        press(text(R.string.find_statements))
        wait("Asha Sample")
        compose.onNodeWithTag("add-all").assertIsOn()
        press(context.resources.getQuantityString(R.plurals.stm_rows_add, 1, 1))
        wait(text(R.string.find_added))
        db.rawQuery("SELECT amount_minor, direction, review_state FROM transactions", null).use {
            assertEquals(1, it.count); it.moveToFirst()
            assertEquals(listOf("470000", "EXPENSE", "NEEDS_REVIEW"), (0..2).map(it::getString))
        }
        assertTrue(store.people().isEmpty())
        // The second time it is there, and there is nothing to add.
        wait(text(R.string.find_statements))
        press(text(R.string.find_statements))
        wait(text(R.string.add_there))
        compose.onNode(hasText(context.resources.getQuantityString(R.plurals.stm_rows_add, 0, 0)) and hasClickAction()).assertIsNotEnabled()
    }

    @Test fun anotherPersonWithTheNameCanBeKeptApart() {
        store.record(null, "Sample Borrower", null, PersonalReceivableStore.LENT, 50_000, System.currentTimeMillis() - 86_400_000)
        row(1, true, 10_000)
        start()
        compose.onNodeWithTag("select-page-loans").performClick()
        press(text(R.string.find_next))
        wait("KES 600")
        press(text(R.string.find_someone_else))
        wait("KES 100")
        press(text(R.string.find_save))
        compose.waitUntil(10_000) { savedId != null }
        assertEquals(setOf(50_000L, 10_000L), store.people().map { it.outstandingMinor }.toSet())
    }
}
