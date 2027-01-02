package com.kedevjimmy.pesatrack.ui.screens

import android.app.Application
import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import com.kedevjimmy.pesatrack.R
import com.kedevjimmy.pesatrack.data.local.EverydayMoneyStore
import com.kedevjimmy.pesatrack.data.local.StatementArchiveDb
import com.kedevjimmy.pesatrack.data.local.FingerprintConflictReviewItem
import com.kedevjimmy.pesatrack.data.local.PaperState
import com.kedevjimmy.pesatrack.data.local.PesaTrackDatabase
import com.kedevjimmy.pesatrack.data.local.StatementMatchDecisionStore
import com.kedevjimmy.pesatrack.data.local.StatementShelf
import com.kedevjimmy.pesatrack.data.local.StatementShelfReader
import com.kedevjimmy.pesatrack.data.local.TransferReconciliationStore
import com.kedevjimmy.pesatrack.domain.everyday.StatementMark
import com.kedevjimmy.pesatrack.domain.everyday.StatementRange
import com.kedevjimmy.pesatrack.domain.everyday.StatementShelfPolicy
import com.kedevjimmy.pesatrack.domain.statements.StatementAccountMentionPolicy
import com.kedevjimmy.pesatrack.domain.statements.StatementEvidenceCorrelationPolicy.Observation
import com.kedevjimmy.pesatrack.domain.statements.StatementEvidenceCorrelationPolicy.Source
import com.kedevjimmy.pesatrack.domain.statements.StatementMatchReviewPolicy
import com.kedevjimmy.pesatrack.domain.statements.TransferReconciliationPolicy
import com.kedevjimmy.pesatrack.ui.StatementSamples
import com.kedevjimmy.pesatrack.ui.theme.PesaTrackTheme
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** What the statement pages add up, ask and refuse. Invented records only. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [33], qualifiers = "w411dp-h1400dp-mdpi")
class StatementPagesTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val context: Context = ApplicationProvider.getApplicationContext()
    private lateinit var samples: StatementSamples

    @Before fun setUp() { wipe(); samples = StatementSamples(context) }
    @After fun wipe() {
        com.kedevjimmy.pesatrack.ingestion.resetIngestionStores()
        context.deleteDatabase("pesatrack.db"); context.deleteDatabase("pesatrack_statement_activity.db")
    }

    private fun shelf(): StatementShelf = StatementShelfReader(context).read()
    private fun show(page: @Composable () -> Unit) = compose.setContent { PesaTrackTheme { Surface { page() } } }
    private fun text(id: Int, vararg values: Any) = context.getString(id, *values)
    private fun activityRows() = PesaTrackDatabase.get(context).readableDatabase.compileStatement("SELECT COUNT(*) FROM transactions").simpleQueryForLong()

    @Test fun overlappingPapersCountEachPaymentOnce() {
        samples.saveMpesa(6..8)
        samples.saveMpesa(8..9)
        val shelf = shelf()
        assertEquals(listOf("2026-09", "2026-08", "2026-07", "2026-06"), shelf.months.map { it.key })
        assertTrue(shelf.months.none { it.check })
        assertEquals(2, shelf.months.first { it.key == "2026-08" }.papers)
        assertEquals("A repeated month is not doubled", samples.month(8).filter { it.shillings < 0 }.sumOf { -it.shillings } * 100,
            shelf.lines.filter { it.month == "2026-08" }.sumOf { it.outMinor })
        assertEquals(2, shelf.papers.size)
    }

    @Test fun aPaperWhoseTotalsWereNotProvedHoldsTheTotalsBack() {
        samples.saveMpesa(listOf(9), proved = false)
        val shelf = shelf()
        assertTrue(shelf.months.single().check)
        show { StatementShelfPage(shelf, 2026, {}, StatementRange.MONTH, {}, "2026-12", false, PaddingValues(), {}, {}, {}) }
        compose.onAllNodesWithText(text(R.string.stm_held)).onFirst().assertExists()
        assertTrue(compose.onAllNodesWithText("KES", substring = true).fetchSemanticsNodes().isEmpty())
        assertTrue(compose.onAllNodesWithText(text(R.string.stm_where)).fetchSemanticsNodes().isEmpty())
    }

    private fun tap(words: String) = compose.onAllNodes(hasText(words) and hasClickAction()).onFirst().performClick()
    private fun wait(words: String) = compose.waitUntil(20_000) { compose.onAllNodesWithText(words, substring = true).fetchSemanticsNodes().isNotEmpty() }
    private fun saved(count: Int, group: String) = context.resources.getQuantityString(R.plurals.stm_saved_as, count, count, shelf().labels.getValue(group))
    private fun tapGroup(group: String) {
        val name = shelf().labels.getValue(group)
        if (compose.onAllNodes(hasText(name) and hasClickAction()).fetchSemanticsNodes().isEmpty()) tap(text(R.string.det_more))
        tap(name)
    }
    private fun homes() = shelf().lines.filter { "SAMPLE HOMES" in it.description }

    @Test fun oneTapOnAGroupSavesItAndUndoPutsItBack() {
        samples.saveMpesa(6..9)
        val rules = com.kedevjimmy.pesatrack.data.local.StatementActivityStore(context)
        show { StatementIntelligenceDashboard({}, PaddingValues()) }
        wait(text(R.string.stm_sort))
        tap(text(R.string.stm_sort))
        wait("Sample Homes")
        tapGroup("RENT")
        wait(saved(4, "RENT"))
        assertTrue(homes().size == 4 && homes().all { it.mark == StatementMark.SORTED && it.categoryId == "RENT" })
        assertEquals(setOf("RENT"), rules.categoryRules().values.toSet())
        tap(text(R.string.slide_undo))
        compose.waitUntil(20_000) { homes().all { it.mark == StatementMark.UNSORTED } }
        assertTrue("The name is forgotten again", rules.categoryRules().isEmpty())
        assertEquals(0L, activityRows())
    }

    @Test fun aTapSaysItIsSortingUntilItIsSaved() {
        samples.saveMpesa(6..9)
        val count = homes().size
        val labels = shelf().labels
        val rent = labels.getValue("RENT")
        val done = saved(count, "RENT")
        show { StatementIntelligenceDashboard({}, PaddingValues()) }
        wait(text(R.string.stm_sort))
        tap(text(R.string.stm_sort))
        wait("Sample Homes")
        if (compose.onAllNodes(hasText(rent) and hasClickAction()).fetchSemanticsNodes().isEmpty()) tap(text(R.string.det_more))
        // Another writer holds the file, as a slow phone would.
        val other = StatementArchiveDb(context)
        other.writableDatabase.beginTransaction()
        try {
            tap(rent)
            compose.onNodeWithTag("working-note").assertExists()
            compose.onNodeWithText(context.resources.getQuantityString(R.plurals.stm_sorting, count, count, rent)).assertExists()
            compose.onAllNodes(hasText(rent) and hasClickAction()).onFirst().assertIsSelected().assertIsNotEnabled()
            compose.onAllNodes(hasText(labels.getValue("GROCERIES")) and hasClickAction()).onFirst().assertIsNotEnabled()
            assertTrue("Nothing is called saved early", compose.onAllNodesWithText(done).fetchSemanticsNodes().isEmpty())
        } finally { other.writableDatabase.endTransaction(); other.close() }
        wait(done)
        compose.onNodeWithTag("working-note").assertDoesNotExist()
    }

    @Test fun aSecondTapCorrectsTheSamePaymentsAndNoOthers() {
        samples.saveMpesa(6..9)
        val reader = StatementShelfReader(context)
        reader.sort(homes().filter { it.month == "2026-06" }, "GROCERIES", remember = false)
        val page = androidx.compose.runtime.mutableStateOf(shelf())
        val answers = mutableListOf<SortAnswer>()
        show { StatementNamePage(page.value, "SAMPLE HOMES", null, false, false, { _, _ -> null }, PaddingValues(), {}, null, {}) { answers += it } }
        tapGroup("RENT")
        assertEquals(setOf("2026-07", "2026-08", "2026-09"), answers.single().lines.map { it.month }.toSet())
        reader.sort(answers.single().lines, "RENT", remember = false)
        compose.runOnIdle { page.value = shelf() }
        tapGroup("GROCERIES")
        assertEquals(3, answers.last().lines.size)
        reader.sort(answers.last().lines, "GROCERIES", remember = false)
        assertEquals(setOf("GROCERIES"), homes().map { it.categoryId }.toSet())
    }

    @Test fun anAnswerThatCannotAllBeSavedChangesNothing() {
        samples.saveMpesa(listOf(9)); samples.saveBank()
        val reader = StatementShelfReader(context)
        val lines = homes() + shelf().lines.first { it.bank && it.inMinor > 0L }
        assertTrue(runCatching { reader.sort(lines, "RENT", remember = true) }.isFailure)
        assertTrue(homes().all { it.mark == StatementMark.UNSORTED })
        assertTrue(com.kedevjimmy.pesatrack.data.local.StatementActivityStore(context).categoryRules().isEmpty())
    }

    @Test fun aBankLineCanBeThePersonsOwnMoveAndBeTakenBack() {
        samples.saveBank()
        val reader = StatementShelfReader(context)
        val school = shelf().lines.first { "SCHOOL" in it.description }
        val before = reader.sort(listOf(school), "TRANSFER", remember = false)
        assertEquals(StatementMark.OWN_ACCOUNT, shelf().lines.first { it.key == school.key }.mark)
        assertTrue(StatementShelfPolicy.left(shelf().lines).none { it.key == school.key })
        reader.undo(before)
        assertEquals(StatementMark.UNSORTED, shelf().lines.first { it.key == school.key }.mark)
    }

    @Test fun sortingANameSavesEveryLineAndLeavesActivityAlone() {
        samples.saveMpesa(6..9)
        samples.saveBank()
        val reader = StatementShelfReader(context)
        val names = StatementShelfPolicy.biggestFirst(reader.read().lines)
        val homes = names.first { it.name == "SAMPLE HOMES" }
        assertEquals(names.sortedByDescending { it.totalMinor }, names)
        assertEquals(4, homes.lines.size)
        reader.sort(homes.lines, "RENT", remember = true)
        val school = names.first { it.name == "SAMPLE SCHOOL" }
        assertTrue(school.lines.single().bank)
        reader.sort(school.lines, "SCHOOL_FEES".takeIf { it in shelf().labels } ?: "RENT", remember = true)
        val after = shelf()
        assertTrue(after.lines.filter { StatementShelfPolicy.nameOf(it.description) == "SAMPLE HOMES" }.all { it.mark == StatementMark.SORTED && it.categoryId == "RENT" })
        assertEquals(StatementMark.SORTED, after.lines.single { it.key == school.lines.single().key }.mark)
        assertEquals("The totals do not move", names.sumOf { it.totalMinor } - homes.totalMinor - school.totalMinor, StatementShelfPolicy.biggestFirst(after.lines).sumOf { it.totalMinor })
        assertEquals(0L, activityRows())
    }

    @Test fun aKeptApartPaperIsReadableAndNeverAddedUp() {
        samples.saveBank(limited = true)
        val shelf = shelf()
        assertEquals(PaperState.KEPT_APART, shelf.papers.single().state)
        assertTrue(shelf.lines.isEmpty() && shelf.months.isEmpty())
        val paper = shelf.papers.single().source!!
        show { KeptApartPage(paper.copy(moneyOutMinor = paper.moneyOutMinor + 1), "Sample Equity", PaddingValues()) {} }
        compose.waitUntil(10_000) { compose.onAllNodesWithText(text(R.string.stm_apart_held)).fetchSemanticsNodes().isNotEmpty() }
        assertTrue(compose.onAllNodesWithText(text(R.string.stm_money_out)).fetchSemanticsNodes().isEmpty())
    }

    @Test fun aMissingMonthIsNeverShownAsNothingSpent() {
        samples.saveMpesa(listOf(6, 7, 9))
        val shelf = shelf()
        show { StatementShelfPage(shelf, 2026, {}, StatementRange.SIX_MONTHS, {}, "2026-12", false, PaddingValues(), {}, {}, {}) }
        assertTrue(compose.onAllNodes(androidx.compose.ui.test.hasContentDescription(text(R.string.stm_book_missing, "August 2026"))).fetchSemanticsNodes().isNotEmpty())
    }

    @Test fun onlyTheProvedActivityLinkIsOffered() {
        samples.saveMpesa(listOf(9))
        val shelf = shelf()
        val line = shelf.lines.first { it.outMinor > 0L }
        val id = androidx.compose.runtime.mutableStateOf<Long?>(null)
        var opened: Long? = null
        show { StatementLinePage(shelf, line, id.value, PaddingValues(), {}, { opened = it }, {}) }
        assertTrue(compose.onAllNodesWithText(text(R.string.stm_in_activity)).fetchSemanticsNodes().isEmpty())
        assertTrue("The full code stays off the page", compose.onAllNodesWithText(line.reference).fetchSemanticsNodes().isEmpty())
        compose.runOnIdle { id.value = 42L }
        compose.onNodeWithText(text(R.string.stm_in_activity)).performClick()
        assertEquals(42L, opened)
    }

    private fun seen(id: String, account: String, movement: Long, source: Source = Source.BANK_STATEMENT, code: String? = "SAMPLE0001") =
        Observation(id, source, id, account, "KES", 1_790_000_000_000L, movement, code, true, sourceTotalsVerified = true)
    private val none = StatementMatchReviewPolicy.Review(emptyList(), emptyList(), 0)
    private fun ask(questions: List<TwinQuestion>, matches: StatementMatchDecisionStore.Snapshot? = null, clashes: List<FingerprintConflictReviewItem> = emptyList(),
        onOpen: (Long) -> Unit = {}, onAnswer: (TwinQuestion, Boolean?, Boolean) -> Unit = { _, _, _ -> }) = show {
        StatementTwinsContent(2026, mapOf("wallet" to "Sample wallet", "bank" to "Sample bank"), questions, matches, null, clashes, false, false, null, PaddingValues(), {}, onOpen, {}, null, onAnswer)
    }

    @Test fun aPairFoundByBothReviewsIsAskedOnce() {
        val out = seen("a", "bank", -500); val back = seen("b", "wallet", 500, Source.MPESA_STATEMENT)
        val candidate = StatementMatchDecisionStore.Candidate(StatementMatchDecisionStore.Kind.TRANSFER, listOf(out, back), "a".repeat(64))
        val pair = TransferReconciliationPolicy.Pair(listOf(out), listOf(back), TransferReconciliationPolicy.Basis.SHARED_REFERENCE, "b".repeat(64))
        val moves = TransferReconciliationStore.Snapshot(TransferReconciliationPolicy.Result(listOf(pair), emptyList(), 0, 0), emptyMap(), emptySet(), 0)
        fun matches(decisions: Map<String, StatementMatchDecisionStore.Decision>) = StatementMatchDecisionStore.Snapshot(none, listOf(candidate), decisions, false)
        val question = twinQuestions(matches(emptyMap()), moves).single()
        assertTrue(question.move && question.needsCheck && question.fromTransfers)
        val answered = twinQuestions(matches(mapOf(candidate.hash to StatementMatchDecisionStore.Decision.NOT_SAME)), moves).single()
        assertEquals("An answer already given is kept, so it can be undone", false, answered.answer)
    }

    @Test fun aMoveNeedsTheOwnAccountCheckBeforeYes() {
        val question = TwinQuestion("k", true, listOf(seen("a", "bank", -500), seen("b", "wallet", 500, Source.MPESA_STATEMENT)), null, true, false, true, false, true)
        var answer: Pair<Boolean?, Boolean>? = null
        ask(listOf(question)) { _, same, checked -> answer = same to checked }
        compose.onNodeWithText(text(R.string.stm_move_yes)).assertIsNotEnabled()
        compose.onNodeWithText(text(R.string.stm_answer_only)).assertExists()
        compose.onNode(isToggleable()).performClick()
        compose.onNodeWithText(text(R.string.stm_move_yes)).assertIsEnabled().performClick()
        assertEquals(true to true, answer)
    }

    @Test fun aRecordAlreadyUsedInAnotherAnswerCannotBeConfirmed() {
        ask(listOf(TwinQuestion("k", true, listOf(seen("a", "bank", -500), seen("b", "wallet", 500)), null, true, false, true, true, true)))
        compose.onNodeWithText(text(R.string.stm_move_yes)).assertIsNotEnabled()
        compose.onNodeWithText(text(R.string.stm_twin_used)).assertExists()
    }

    @Test fun weakHintsAskNothingAndHideTheNumberTheyMention() {
        val hint = StatementAccountMentionPolicy.Hint(seen("bank", "bank", -500, code = "0700000000"), "wallet")
        var opened: Long? = null
        ask(emptyList(), StatementMatchDecisionStore.Snapshot(none, emptyList(), emptyMap(), false, accountMentions = listOf(hint)),
            listOf(FingerprintConflictReviewItem(42, "SAMPLE0002", 10_000, 12_000, "statement", 1)), { opened = it })
        compose.onNodeWithTag("statement-match-review").performScrollToNode(hasText(text(R.string.stm_hint_named)))
        assertTrue(compose.onAllNodesWithText("0700000000", substring = true).fetchSemanticsNodes().isEmpty())
        assertTrue(compose.onAllNodesWithText(text(R.string.stm_same_payment)).fetchSemanticsNodes().isEmpty())
        compose.onNodeWithText(text(R.string.stm_clash, "SAMPLE0002")).performClick()
        assertEquals(42L, opened)
    }

    @Test fun nothingIsSavedUntilThePersonSaysSo() {
        val pressed = mutableListOf<String>()
        val activity = androidx.compose.runtime.mutableStateOf<ActivityCheck?>(ActivityCheck(5, 1, 3))
        val check = PaperCheck("Sample M-Pesa", 9, "1 to 2 May 2026", "1", "2", false, false, listOf("Two"), emptyList())
        show { CheckPaperPage(check, 2, activity.value, false, null, PaddingValues(), {}, { pressed += "only" }, { pressed += "add" }, { pressed += "choose" }) {} }
        assertTrue("It never says it adds up while something is in doubt", compose.onAllNodesWithText(text(R.string.stm_adds_up)).fetchSemanticsNodes().isEmpty())
        compose.onNodeWithText(context.resources.getQuantityString(R.plurals.stm_new_lines, 7, 7)).assertExists()
        assertTrue(pressed.isEmpty())
        tap(text(R.string.stm_save_only)); tap(text(R.string.stm_save_add, 3)); tap(context.resources.getQuantityString(R.plurals.stm_missing, 3, 3))
        assertEquals(listOf("only", "add", "choose"), pressed)
        compose.runOnIdle { activity.value = ActivityCheck(9, 0, 0) }
        assertTrue(compose.onAllNodesWithText(text(R.string.stm_save_only)).fetchSemanticsNodes().isEmpty())
        tap(text(R.string.stm_save_paper))
        assertEquals("only", pressed.last())
    }

    @Test fun onlyNewPaymentsAreTickedAndOnesInActivityStayLocked() {
        fun each(key: String, duplicate: Boolean = false, maybe: Boolean = false) = ToAdd(key, EverydayMoneyStore.Preview(com.kedevjimmy.pesatrack.domain.everyday.StatementRow(samples.at(9, 4), "SAMPLE SHOP $key", -100_00, null), duplicate, maybe))
        val rows = listOf(each("a"), each("b"), each("maybe", maybe = true), each("there", duplicate = true))
        val ticked = androidx.compose.runtime.mutableStateOf(rows.fresh())
        show { AddToActivityPage(rows, ticked.value, { ticked.value = it }, false, null, PaddingValues(), {}, {}, { emptyList() }) }
        assertEquals(setOf("a", "b"), ticked.value)
        compose.onNodeWithTag("add-there").assertIsNotEnabled()
        compose.onNodeWithTag("add-all").performClick()
        assertTrue(ticked.value.isEmpty())
        compose.onNodeWithTag("add-b").performClick()
        assertEquals("One alone can still be added", setOf("b"), ticked.value)
        tap(text(R.string.add_compare)); tap(text(R.string.add_different))
        assertEquals(setOf("b", "maybe"), ticked.value)
        compose.onNodeWithText("KES 200").assertExists()
    }

    @Test fun aLockedPaperNeedsItsPassword() {
        show { LockedPaperPage("sample.pdf", "", true, {}, PaddingValues(), {}, {}) }
        compose.onNodeWithText(text(R.string.stm_open_it)).assertIsNotEnabled()
        compose.onNodeWithText(text(R.string.stm_wrong_password)).assertExists()
        compose.onNodeWithText(text(R.string.stm_password_once)).assertExists()
    }

    @Test fun printedNamesReadNormally() {
        assertEquals("Sample Homes", statementName("SAMPLE HOMES"))
        assertEquals("KPLC Prepaid", statementName("KPLC PREPAID"))
        assertEquals("Already Fine", statementName("Already Fine"))
        assertNull(shelf().months.firstOrNull())
        assertFalse(activityRows() > 0L)
    }
}
