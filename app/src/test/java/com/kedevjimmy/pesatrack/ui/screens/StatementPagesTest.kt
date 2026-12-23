package com.kedevjimmy.pesatrack.ui.screens

import android.app.Application
import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import com.kedevjimmy.pesatrack.R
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
        compose.onNodeWithText(text(R.string.stm_held)).assertExists()
        assertTrue(compose.onAllNodesWithText(text(R.string.stm_money_out)).fetchSemanticsNodes().isEmpty())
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
        show { StatementStreetPage(shelf, null, 2026, StatementRange.YEAR, {}, "2026-12", PaddingValues(), {}, {}) }
        assertTrue(compose.onAllNodes(androidx.compose.ui.test.hasContentDescription(text(R.string.stm_book_missing, "August 2026"))).fetchSemanticsNodes().isNotEmpty())
        compose.onNodeWithText(text(R.string.stm_dotted)).assertExists()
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
        val approved = androidx.compose.runtime.mutableStateOf(false)
        var saved = 0
        val check = PaperCheck("Sample", "KES 1", "KES 2", false, listOf("One"), listOf("Two"), emptyList())
        show { CheckPaperPage(check, 9, approved.value, { approved.value = it }, "Promise", false, null, 3, PaddingValues(), {}, { saved++ }, null) {} }
        compose.onNodeWithText(text(R.string.stm_save_paper)).assertIsNotEnabled()
        assertTrue("No stamp while something is in doubt", compose.onAllNodesWithText(text(R.string.stm_adds_up)).fetchSemanticsNodes().isEmpty())
        compose.onNode(isToggleable()).performClick()
        compose.onNodeWithText(text(R.string.stm_save_paper)).assertIsEnabled().performClick()
        assertEquals(1, saved)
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
