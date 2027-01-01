package com.kedevjimmy.pesatrack.ui

import android.view.View
import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ClipboardManager
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.kedevjimmy.pesatrack.data.local.*
import com.kedevjimmy.pesatrack.domain.model.*
import com.kedevjimmy.pesatrack.ingestion.TransactionMessageEvidence
import com.kedevjimmy.pesatrack.ingestion.TransactionMessageEvidenceResult
import com.kedevjimmy.pesatrack.ui.screens.*
import com.kedevjimmy.pesatrack.ui.theme.PesaTrackTheme
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class TransactionDetailJourneyTest {
    @get:Rule val compose = createComposeRule()
    private lateinit var context: Context

    @Before fun setup() {
        context = ApplicationProvider.getApplicationContext()
        PesaTrackDatabase.resetForTests()
        context.deleteDatabase("pesatrack.db")
        context.getSharedPreferences("transaction_annotations", Context.MODE_PRIVATE).edit().clear().commit()
    }

    @After fun cleanup() {
        compose.runOnIdle { }
        PesaTrackDatabase.resetForTests()
        context.deleteDatabase("pesatrack.db")
        context.getSharedPreferences("transaction_annotations", Context.MODE_PRIVATE).edit().clear().commit()
    }

    private fun waitForDetails() {
        compose.waitUntil(10_000) {
            compose.onAllNodesWithTag("payment-group").fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun payment(): StoredTransaction {
        val store = TransactionStore.get(context)
        val now = System.currentTimeMillis()
        store.insertIfNew(
            ParsedMpesaTransaction("UITEST0001", MpesaTransactionType.BUY_GOODS, 200000L,
                "Invented grocer", null, 2300L, null, null, "Invented UI test payment"),
            sourcePackage = null, sourceKind = "test", receivedAtEpochMs = now,
            rebuildPayCycles = false, runRelationshipReconciliation = false, runMirrorCorrelation = false,
            directionOverride = MoneyDirection.EXPENSE, categoryOverride = TransactionCategory.GROCERIES,
            reviewStateOverride = ReviewState.USER_CLASSIFIED
        )
        return store.snapshot().latestTransaction!!
    }

    @Test fun categoryPickerScrollsAndNoteActionPersistsWithoutChangingMoney() {
        val payment = payment()
        compose.setContent { PesaTrackTheme { TransactionDetailScreen(PaddingValues(), payment.id, {}) } }
        waitForDetails()
        val list = compose.onNodeWithTag("transaction-details-list")
        list.performScrollToNode(hasText("Fee"))
        compose.onNodeWithText("KES 23").assertIsDisplayed()
        list.performScrollToNode(hasTestTag("payment-group"))
        compose.onNodeWithText("Change").performClick()
        val groups = compose.onNodeWithTag("category-selection-list")
        compose.waitUntil(10_000) {
            compose.onAllNodesWithText("Transport").fetchSemanticsNodes().isNotEmpty()
        }
        groups.performScrollToNode(hasText("Add a group"))
        compose.onNodeWithText("Add a group").assertIsDisplayed()
        groups.performScrollToNode(hasText("Transport"))
        compose.onNodeWithText("Transport").performClick()
        compose.onNodeWithText("Save as Transport").performClick()
        compose.waitUntil(5000) {
            TransactionStore.get(context).getById(payment.id)?.category ==
                CategoryStore.get(context).canonicalId(TransactionCategory.TRANSPORT.name)
        }
        waitForDetails()
        list.performScrollToNode(hasText("Note"))
        compose.onNodeWithText("Note").performClick()
        compose.onNode(hasText("Note") and hasSetTextAction()).performTextInput("Weekly shopping")
        compose.onNodeWithText("Save note").performClick()
        compose.waitUntil(5000) { TransactionAnnotationStore.get(context).get(payment.id).note == "Weekly shopping" }
        assertEquals(200000L, TransactionStore.get(context).getById(payment.id)!!.amountMinor)
        assertEquals(2300L, TransactionStore.get(context).getById(payment.id)!!.feeMinor)
    }

    private fun selectSpecialTreatment(label: String) {
        waitForDetails()
        val list = compose.onNodeWithTag("transaction-details-list")
        list.performScrollToNode(hasText("Fix"))
        compose.onNodeWithText("Fix").performClick()
        compose.waitUntil(5_000) { compose.onAllNodesWithText(label).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText(label).performScrollTo().performClick()
    }

    @Test fun transferCorrectionRequiresConfirmationAndDoesNotAlterAmount() {
        val payment = payment()
        val store = TransactionStore.get(context)
        compose.setContent { PesaTrackTheme {
            TransactionDetailScreen(PaddingValues(), payment.id, {})
        } }
        selectSpecialTreatment("It went to my own account")
        compose.onNodeWithText("Mark as own-account transfer?").assertIsDisplayed()
        assertEquals(MoneyDirection.EXPENSE.name, store.getById(payment.id)!!.direction)
        compose.onNodeWithText("Cancel").performClick()
        assertEquals(MoneyDirection.EXPENSE.name, store.getById(payment.id)!!.direction)

        selectSpecialTreatment("It went to my own account")
        compose.onNodeWithText("Mark as transfer").performClick()
        compose.waitUntil(5_000L) {
            store.getById(payment.id)?.direction == MoneyDirection.TRANSFER.name
        }
        val updated = store.getById(payment.id)!!
        assertEquals(TransactionCategory.TRANSFER.name, updated.category)
        assertEquals(200_000L, updated.amountMinor)
        assertEquals(2_300L, updated.feeMinor)
    }

    @Test fun exclusionWarningExplainsActivityImpactAndCancelIsSafe() {
        val payment = payment()
        val store = TransactionStore.get(context)
        compose.setContent { PesaTrackTheme {
            TransactionDetailScreen(PaddingValues(), payment.id, {})
        } }
        selectSpecialTreatment("It is not spending")
        compose.onNodeWithText("Exclude from tracked activity?").assertIsDisplayed()
        compose.onNodeWithText(
            "This is more than excluding a budget category.", substring = true
        ).assertIsDisplayed()
        compose.onNodeWithText("Cancel").performClick()
        assertEquals(ReviewState.USER_CLASSIFIED.name, store.getById(payment.id)!!.reviewState)

        selectSpecialTreatment("It is not spending")
        compose.onNodeWithText("Exclude entry").performClick()
        compose.waitUntil(5_000L) {
            store.getById(payment.id)?.reviewState == ReviewState.EXCLUDED.name
        }
        assertEquals(200_000L, store.getById(payment.id)!!.amountMinor)
    }

    @Test fun aFirstPaymentShowsNoEarlierOnesAndCanStillBeRemembered() {
        val payment = payment()
        compose.setContent { PesaTrackTheme {
            TransactionDetailScreen(PaddingValues(), payment.id, {})
        } }
        waitForDetails()
        val list = compose.onNodeWithTag("transaction-details-list")
        list.performScrollToNode(hasText("Fix"))
        compose.onNodeWithText("Paid before").assertDoesNotExist()
        compose.onNodeWithText("Fix").performClick()
        compose.waitUntil(5_000) { compose.onAllNodesWithText("Always use Groceries for Invented grocer").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("record-money-lent").assertDoesNotExist()
    }

    @Test fun previewReceiptAndSplitRemainLocalAndDoNotChangeMoneyOnCancel() {
        val payment = payment()
        compose.setContent { PesaTrackTheme { TransactionDetailScreen(PaddingValues(), payment.id, {}) } }
        waitForDetails()
        val list = compose.onNodeWithTag("transaction-details-list")
        list.performScrollToNode(hasText("Note"))
        compose.onNodeWithText("Note").performClick()
        compose.onNodeWithTag("transaction-receipt-preview").assertExists()
        compose.onNode(hasContentDescription("Back") and hasAnyAncestor(hasTestTag("transaction-receipt-preview"))).performClick()
        compose.waitUntil(10_000) {
            compose.onAllNodesWithText("Split").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("Split").performClick()
        compose.waitUntil(10_000) {
            compose.onAllNodesWithTag("split-bill-page").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("Save the split").assertIsNotEnabled()
        compose.onAllNodesWithContentDescription("Back").onLast().performClick()
        assertEquals(payment.amountMinor, TransactionStore.get(context).getById(payment.id)!!.amountMinor)
        assertNull(PersonalReceivableStore(context).eventForTransaction(payment.id))
    }

    @Test fun missingTransactionIsNotAnErrorOrAZeroBalance() {
        compose.setContent { PesaTrackTheme { TransactionDetailScreen(PaddingValues(), Long.MAX_VALUE, {}) } }
        compose.waitUntil(10_000) {
            compose.onAllNodesWithText("This payment is no longer here.").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag("payment-group").assertDoesNotExist()
        compose.onNodeWithText("Try again").assertDoesNotExist()
    }

    @Test fun hiddenDetailDoesNotExposeAmountsOrOriginalEvidence() {
        val payment = payment()
        compose.setContent {
            PesaTrackTheme {
                CompositionLocalProvider(LocalBalanceMask provides remember { mutableStateOf(true) }) {
                    TransactionDetailScreen(PaddingValues(), payment.id, {})
                }
            }
        }
        compose.onNodeWithText("The amount, names and message on this page are hidden.").assertIsDisplayed()
        compose.onNodeWithText("Invented grocer").assertDoesNotExist()
        compose.onNodeWithTag("payment-group").assertDoesNotExist()
        compose.onNodeWithContentDescription("Show amounts").performClick()
        waitForDetails()
    }

    @Test fun theMessageIsShownAndTheCodeIsCopiedInDarkTheme() {
        val payment = payment()
        val body = "UITEST0001 Confirmed. Ksh2,000.00 paid to Invented grocer."
        val evidence = TransactionMessageEvidenceResult(TransactionMessageEvidence("M-PESA", body,
            payment.receivedAtEpochMs, payment.transactionCode, listOf(payment.amountMinor)))
        lateinit var screenClipboard: ClipboardManager
        lateinit var screenView: View
        compose.setContent {
            screenClipboard = LocalClipboardManager.current
            screenView = LocalView.current
            PesaTrackTheme(darkTheme = true) {
                Column {
                    MessageBubble(evidence, "From the message") {}
                    Box(Modifier.weight(1f)) { TransactionDetailScreen(PaddingValues(), payment.id, {}) }
                }
            }
        }
        compose.onNodeWithText(body).assertIsDisplayed()
        waitForDetails()
        val list = compose.onNodeWithTag("transaction-details-list")
        list.performScrollToNode(hasText("Details"))
        compose.onNodeWithText("UITEST0001").assertDoesNotExist()
        compose.onNodeWithText("Details").performClick()
        compose.waitUntil(5_000) { compose.onAllNodesWithText("UITEST0001").fetchSemanticsNodes().isNotEmpty() }
        // View and clipboard state must be read on the main thread, including polling.
        compose.waitUntil(5_000) { compose.runOnIdle { screenView.rootView.hasWindowFocus() } }
        compose.runOnIdle { screenClipboard.setText(AnnotatedString("")) }
        compose.onNodeWithContentDescription("Copy payment code").performClick()
        compose.waitUntil(5_000) { compose.runOnIdle { screenClipboard.getText()?.text == payment.transactionCode } }
    }
}
