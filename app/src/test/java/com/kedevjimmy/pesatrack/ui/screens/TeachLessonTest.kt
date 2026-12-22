package com.kedevjimmy.pesatrack.ui.screens

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.Density
import com.kedevjimmy.pesatrack.domain.interpretation.TaughtMessageFormat
import com.kedevjimmy.pesatrack.domain.interpretation.TaughtMessageKind
import com.kedevjimmy.pesatrack.domain.model.AccountType
import com.kedevjimmy.pesatrack.ingestion.UnreadMessage
import com.kedevjimmy.pesatrack.ui.theme.PesaTrackTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Invented messages only. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [33], qualifiers = "w360dp-h800dp-mdpi")
class TeachLessonTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val body = "Dear Alex, KES 1,250.00 has left your wallet to GREENSPOON KENYA today. Balance is KES 640.00"
    private var saved: TaughtMessageFormat? = null

    private fun show(fontScale: Float = 1f) = compose.setContent {
        CompositionLocalProvider(LocalDensity provides Density(1f, fontScale)) {
            PesaTrackTheme {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    TeachLesson(UnreadMessage("ZURIWALLET", body, 0L), false, null) { saved = it }
                }
            }
        }
    }

    private fun tap(text: String) =
        compose.onNode(hasText(text) and hasClickAction()).performScrollTo().performClick()

    private fun save() = compose.onNodeWithText("That's right, remember it").performScrollTo()

    @Test fun markingTheNameAndAnsweringBothQuestionsTeachesTheMessage() {
        show()
        compose.onNodeWithText("Mark who was paid, or who sent the money.").assertExists()
        tap("GREENSPOON")
        tap("KENYA")
        save().assertIsNotEnabled()
        tap("It left my account")
        save().assertIsNotEnabled()
        tap("My mobile wallet")

        compose.onNodeWithText("KES 1,250").assertExists()
        compose.onNodeWithText("KES 640").assertExists()
        compose.onNodeWithText("GREENSPOON KENYA").assertExists()
        save().assertIsEnabled().performClick()
        val format = saved!!
        assertEquals(TaughtMessageKind.MONEY_OUT to AccountType.MOBILE_WALLET, format.kind to format.accountType)
        assertEquals(8_550L, format.read("ZURIWALLET",
            "Dear Alex, KES 85.50 has left your wallet to MAMA DEMO SHOP today. Balance is KES 554.50")!!.amountMinor)
    }

    @Test fun wordsThatAreApartCannotBeSaved() {
        show()
        tap("GREENSPOON")
        tap("today.")
        tap("It left my account")
        tap("My mobile wallet")
        compose.onNodeWithText("One of the marked parts is not clear.", substring = true).assertExists()
        save().assertIsNotEnabled().performClick()
        assertNull(saved)
    }

    @Test fun everythingIsReachableWithTheLargestText() {
        show(fontScale = 2f)
        listOf("GREENSPOON", "KENYA", "It left my account", "My savings account").forEach(::tap)
        save().assertIsEnabled()
    }

    @Test fun aPhoneNumberIsNotASender() {
        var chosen: UnreadMessage? = null
        compose.setContent { PesaTrackTheme { PasteMessage { chosen = it } } }
        compose.onNodeWithText("Message").performTextInput(body)
        compose.onNodeWithText("Sender name, exactly as it shows").performTextInput("+254700000000")
        compose.onNodeWithText("Use this message").assertIsNotEnabled()
        compose.onNodeWithText("Enter the sender name shown on the message, not a phone number.").assertExists()
        assertNull(chosen)
    }
}
