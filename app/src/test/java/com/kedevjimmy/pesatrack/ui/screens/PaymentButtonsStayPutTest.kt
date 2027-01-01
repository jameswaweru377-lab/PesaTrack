package com.kedevjimmy.pesatrack.ui.screens

import android.app.Application
import android.content.ContentValues
import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import com.kedevjimmy.pesatrack.R
import com.kedevjimmy.pesatrack.data.local.EverydayMoneyStore
import com.kedevjimmy.pesatrack.data.local.PesaTrackDatabase
import com.kedevjimmy.pesatrack.domain.everyday.MoneyPart
import com.kedevjimmy.pesatrack.ingestion.resetIngestionStores
import com.kedevjimmy.pesatrack.ui.theme.PesaTrackTheme
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** A button that arrives late moves the others, so a tap can land on the wrong one. Every payment here is made up. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [33], qualifiers = "w390dp-h844dp-mdpi")
class PaymentButtonsStayPutTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val context: Context get() = RuntimeEnvironment.getApplication()

    @Before fun fresh() { resetIngestionStores(); context.deleteDatabase("pesatrack.db") }
    @After fun clean() = resetIngestionStores()

    private fun payment(): Long {
        val at = System.currentTimeMillis() - 60_000
        return PesaTrackDatabase.get(context).writableDatabase.insertOrThrow("transactions", null, ContentValues().apply {
            put("fingerprint", "buttons"); put("transaction_code", "SAMPLEBTN"); put("type", "BUY_GOODS")
            put("amount_minor", 124_000L); put("fee_minor", 0L); put("counterparty", "Sample Mart")
            put("occurred_at_epoch_ms", at); put("received_at_epoch_ms", at); put("created_at_epoch_ms", at)
            put("source_kind", "live_sms"); put("direction", "EXPENSE"); put("category", "SHOPPING"); put("review_state", "USER_CLASSIFIED")
        })
    }
    private fun shown(text: Int) =
        compose.onAllNodes(hasText(context.getString(text)) and hasClickAction()).fetchSemanticsNodes().isNotEmpty()

    /** Whether Split is there on the very first frame that has the other buttons, and once everything has loaded. */
    private fun splitAtFirstAndInTheEnd(id: Long): Pair<Boolean, Boolean> {
        compose.mainClock.autoAdvance = false
        compose.setContent { PesaTrackTheme { TransactionDetailScreen(PaddingValues(), id, {}) } }
        val giveUp = System.nanoTime() + 20_000_000_000L
        while (!shown(R.string.det_action_slip) && System.nanoTime() < giveUp) { Thread.sleep(5); compose.mainClock.advanceTimeByFrame() }
        check(shown(R.string.det_action_slip)) { "The buttons never appeared" }
        val first = shown(R.string.det_action_split)
        repeat(40) { Thread.sleep(5); compose.mainClock.advanceTimeByFrame() }
        return first to shown(R.string.det_action_split)
    }

    @Test fun splitIsThereAsSoonAsTheOtherButtons() = assertEquals(true to true, splitAtFirstAndInTheEnd(payment()))

    @Test fun aPaymentAlreadySplitNeverOffersSplit() {
        val id = payment()
        EverydayMoneyStore(context).split(id, listOf(MoneyPart("SHOPPING", 100_000L), MoneyPart("GROCERIES", 24_000L)))
        assertEquals(false to false, splitAtFirstAndInTheEnd(id))
    }
}
