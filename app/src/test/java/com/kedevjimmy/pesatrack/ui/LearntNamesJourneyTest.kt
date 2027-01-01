package com.kedevjimmy.pesatrack.ui

import android.app.Application
import android.content.ContentValues
import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import com.kedevjimmy.pesatrack.R
import com.kedevjimmy.pesatrack.data.local.*
import com.kedevjimmy.pesatrack.ingestion.resetIngestionStores
import com.kedevjimmy.pesatrack.ui.screens.LearntNamesScreen
import com.kedevjimmy.pesatrack.ui.screens.LocalBalanceMask
import com.kedevjimmy.pesatrack.ui.screens.TransactionCategoryDecisions
import com.kedevjimmy.pesatrack.ui.screens.matches
import com.kedevjimmy.pesatrack.ui.theme.PesaTrackTheme
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Finding a remembered name and putting it right, against a real database. Every name and amount is invented. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = Application::class, sdk = [35], qualifiers = "w390dp-h1600dp-xhdpi")
class LearntNamesJourneyTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val context: Context get() = RuntimeEnvironment.getApplication()
    private val db get() = PesaTrackDatabase.get(context).writableDatabase
    private var sorting = false

    @Before fun clean() { resetIngestionStores(); context.deleteDatabase("pesatrack.db"); context.deleteDatabase("pesatrack_statement_activity.db") }
    @After fun close() = clean()

    private fun teach(name: String, group: String): List<Long> {
        val ids = List(5) { index -> db.insertOrThrow("transactions", null, ContentValues().apply {
            put("transaction_code", "$name$index"); put("fingerprint", "journey-$name-$index"); put("type", "BUY_GOODS")
            put("amount_minor", 100_000L + index); put("fee_minor", 0L); put("counterparty", name)
            listOf("occurred_at_epoch_ms", "received_at_epoch_ms", "created_at_epoch_ms").forEach { put(it, 1_700_000_000_000L + index) }
            put("source_kind", "synthetic_test"); put("direction", "EXPENSE"); put("category", "UNCATEGORIZED"); put("review_state", "NEEDS_REVIEW")
        }) }
        TransactionCategoryDecisions(context).sortOne(ids.first(), group, remember = true)!!
        return ids
    }
    private fun groups(ids: List<Long>) = ids.map { TransactionStore.get(context).getById(it)!!.category }
    private fun text(id: Int, vararg values: Any) = context.getString(id, *values)
    private fun names(count: Int) = context.resources.getQuantityString(R.plurals.learnt_names, count, count)
    private fun waitFor(what: SemanticsMatcher) = compose.waitUntil(20_000) { compose.onAllNodes(what).fetchSemanticsNodes().isNotEmpty() }
    private fun press(words: String) { val it = hasText(words) and hasClickAction() and isEnabled(); waitFor(it); compose.onNode(it).performClick() }
    private fun start(hidden: Boolean = false) {
        compose.setContent { CompositionLocalProvider(LocalBalanceMask provides remember { mutableStateOf(hidden) }) {
            PesaTrackTheme { LearntNamesScreen(PaddingValues(), {}) { sorting = true } } } }
        compose.waitForIdle()
    }

    @Test fun changeThenUndo() {
        val ids = teach("Sample Cafe", "EATING_OUT"); teach("Example Shop", "GROCERIES")
        start()
        waitFor(hasText(names(2)))
        press("Sample Cafe"); press(text(R.string.learnt_change))
        waitFor(hasText(text(R.string.check_save)))
        compose.onNode(hasText(text(R.string.check_save)) and hasClickAction()).assertIsNotEnabled()
        compose.onNodeWithText(text(R.string.learnt_statements)).assertDoesNotExist()
        compose.onNode(hasText("Transport") and isSelectable()).performClick()
        press(context.resources.getQuantityString(R.plurals.learnt_old_too, 4, 4))
        press(text(R.string.check_save))
        waitFor(hasText(text(R.string.learnt_changed, "Sample Cafe", "Transport")))
        compose.onNodeWithText(context.resources.getQuantityString(R.plurals.learnt_moved, 4, 4)).assertExists()
        assertEquals("The one sorted by hand stays", listOf("EATING_OUT") + List(4) { "TRANSPORT" }, groups(ids))
        press(text(R.string.slide_undo))
        compose.waitUntil(20_000) { groups(ids) == List(5) { "EATING_OUT" } }
    }

    @Test fun forgetThenUndo() {
        val ids = teach("Sample Cafe", "EATING_OUT"); teach("Example Shop", "GROCERIES")
        start()
        press("Sample Cafe"); press(text(R.string.learnt_forget))
        waitFor(hasText(names(1)) and hasNoClickAction()); waitFor(hasText(text(R.string.learnt_forgotten, "Sample Cafe")))
        assertEquals(List(5) { "EATING_OUT" }, groups(ids))
        press(text(R.string.slide_undo))
        waitFor(hasText(names(2)))
    }

    @Test fun searchAndNothingLearnt() {
        teach("Sample Cafe", "EATING_OUT"); teach("Example Shop", "GROCERIES")
        start()
        waitFor(hasText(names(2)))
        compose.onNodeWithTag("learnt-query").performTextInput("cafe")
        compose.onNodeWithText("Sample Cafe").assertExists(); compose.onNodeWithText("Example Shop").assertDoesNotExist()
        compose.onNodeWithTag("learnt-query").performTextReplacement("nobody")
        compose.onNodeWithText(text(R.string.find_none, "nobody")).assertExists()
        LearntNames(context).run { read().forEach { forget(it.id) } }
        press(text(R.string.learnt_sort))
        assertTrue(sorting)
    }

    @Test fun amountsStayHiddenWhenTheEyeIsClosed() {
        teach("Sample Cafe", "EATING_OUT")
        start(hidden = true); press("Sample Cafe"); waitFor(hasText(text(R.string.learnt_payments)))
        compose.onAllNodesWithText("1,000", substring = true).assertCountEquals(0)
    }

    @Test fun aNumberMatchesWithOrWithoutItsCountryCode() {
        val name = LearntName("a", "Mary Example", "254700000001", "FAMILY", "Family", emptyList())
        listOf("", "mary", "0700000001", "+254 700 000 001", "000001").forEach { assertTrue(it, name.matches(it)) }
        listOf("john", "0711", "07").forEach { assertFalse(it, name.matches(it)) }
    }
}
