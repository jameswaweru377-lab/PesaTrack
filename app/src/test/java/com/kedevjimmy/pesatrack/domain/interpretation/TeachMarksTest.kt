package com.kedevjimmy.pesatrack.domain.interpretation

import com.kedevjimmy.pesatrack.domain.interpretation.TaughtMessageField.AMOUNT
import com.kedevjimmy.pesatrack.domain.interpretation.TaughtMessageField.BALANCE
import com.kedevjimmy.pesatrack.domain.interpretation.TaughtMessageField.PARTY
import com.kedevjimmy.pesatrack.domain.interpretation.TaughtMessageField.REFERENCE
import com.kedevjimmy.pesatrack.domain.model.AccountType
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Invented messages only. */
class TeachMarksTest {
    private val body = "Dear Alex, KES 1,250.00 has left your wallet to GREENSPOON KENYA on 20/12/26. Ref DEMO77X. Balance is KES 640.00."

    @After fun cleanup() { TaughtMessages.source = { emptyList() } }

    private fun mark(text: String, vararg marks: Pair<String, TaughtMessageField>): Map<Int, TaughtMessageField> {
        val words = TeachMarks.words(text).map { text.substring(it.first, it.last + 1) }
        return marks.associate { (word, field) -> words.indexOf(word).also { assertTrue(word, it >= 0) } to field }
    }

    private fun said(text: String, marks: Map<Int, TaughtMessageField>) =
        TeachMarks.spans(text, marks)?.associate { it.field to text.substring(it.start, it.endExclusive) }

    @Test fun tappedWordsBecomeTheExactFieldWithoutCurrencyOrFullStops() {
        val marks = mark(body, "KES" to AMOUNT, "1,250.00" to AMOUNT, "GREENSPOON" to PARTY, "KENYA" to PARTY,
            "DEMO77X." to REFERENCE, "640.00." to BALANCE)
        assertEquals(mapOf(AMOUNT to "1,250.00", PARTY to "GREENSPOON KENYA", REFERENCE to "DEMO77X", BALANCE to "640.00"),
            said(body, marks))
        val ready = TaughtMessages.teach("ZURIWALLET", body, TaughtMessageKind.MONEY_OUT, AccountType.BANK,
            TeachMarks.spans(body, marks)!!) as TeachResult.Ready
        assertEquals(125_000L, ready.reading.amountMinor)
        assertEquals(64_000L, ready.reading.balanceMinor)
    }

    @Test fun currencyJoinedToTheFigureStillGivesTheFigure() {
        val text = "Ksh1,250, paid to MAMA DEMO SHOP. Asante sana"
        assertEquals("1,250", said(text, mark(text, "Ksh1,250," to AMOUNT))!![AMOUNT])
    }

    @Test fun wordsThatAreApartOrHoldNoFigureAreNotClear() {
        assertNull(TeachMarks.spans(body, mark(body, "GREENSPOON" to PARTY, "Balance" to PARTY)))
        assertNull(TeachMarks.spans(body, mark(body, "wallet" to AMOUNT)))
        // Two figures in one field: the app must not pick one.
        val text = "Paid KES 500.00 600.00 to DEMO SHOP"
        assertNull(TeachMarks.spans(text, mark(text, "500.00" to AMOUNT, "600.00" to AMOUNT)))
        assertEquals(emptyMap<TaughtMessageField, String>(), said(body, emptyMap()))
    }

    @Test fun amountAndBalanceAreSuggestedButNeverTheName() {
        assertEquals(mapOf(AMOUNT to "1,250.00", BALANCE to "640.00"), said(body, TeachMarks.guess("ZURIWALLET", body)))
    }

    @Test fun equalFiguresAreNotGuessed() {
        val text = "KES 500.00 has left your wallet to DEMO SHOP. Balance is KES 500.00"
        assertTrue(TeachMarks.guess("ZURIWALLET", text).isEmpty())
    }

    @Test fun onlyUnreadMoneyMessagesAreOffered() {
        assertTrue(TaughtMessages.isUnread("ZURIWALLET", body))
        assertFalse("No money", TaughtMessages.isUnread("ZURIWALLET", "Dear Alex, our offices close early on Friday."))
        assertFalse("Failed payment", TaughtMessages.isUnread("ZURIWALLET", "KES 1,250.00 to GREENSPOON KENYA failed."))
        assertFalse("No sender", TaughtMessages.isUnread(null, body))
        val format = (TaughtMessages.teach("ZURIWALLET", body, TaughtMessageKind.MONEY_OUT, AccountType.BANK,
            TeachMarks.spans(body, mark(body, "1,250.00" to AMOUNT, "GREENSPOON" to PARTY, "KENYA" to PARTY))!!) as TeachResult.Ready).format
        TaughtMessages.source = { listOf(format) }
        assertFalse("Already taught", TaughtMessages.isUnread("ZURIWALLET", body))
    }
}
