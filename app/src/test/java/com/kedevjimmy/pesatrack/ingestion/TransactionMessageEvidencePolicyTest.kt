package com.kedevjimmy.pesatrack.ingestion

import org.junit.Assert.*
import org.junit.Test

class TransactionMessageEvidencePolicyTest {
    private fun message(code: String = "UJ9ABC4H", amount: Long = 200000, body: String = "Original payment") =
        TransactionMessageEvidence("M-PESA", body, 1000, code, listOf(amount))

    @Test fun selectsOnlyExactReferenceAndAmount() {
        val original = message()
        assertEquals(original, matchingTransactionMessage("UJ9ABC4H", 200000, listOf(message("XUJ9ABC4H"), message(amount = 5000), original)))
    }

    @Test fun missingReferenceOrMessageIsExplicitlyUnavailable() {
        assertNull(matchingTransactionMessage(null, 200000, listOf(message())))
        assertNull(matchingTransactionMessage("UJ9ABC4H", 200000, emptyList()))
    }

    @Test fun ambiguousEvidenceIsNotGuessed() {
        assertNull(matchingTransactionMessage("UJ9ABC4H", 200000, listOf(message(), message(body = "Different evidence"))))
    }

    @Test fun identicalSmsCopiesDoNotCreateFalseAmbiguity() {
        val original = message()
        assertEquals(original, matchingTransactionMessage("uj9abc4h", 200000, listOf(original, original.copy(receivedAtEpochMs = 2000))))
    }

    private fun bank(body: String, at: Long = 1000, reference: Boolean = false) =
        TransactionMessageEvidence("KCB", body, at, null, listOf(200000), reference)

    @Test fun aBankReferenceMustBeAWholeWord() {
        val right = bank("Ref. EQA12345. MPESA Ref. TST7T114J7 on")
        assertEquals(right, closestMessage(setOf("TST7T114J7"), 200000, 1000, listOf(bank("MPESA Ref. XTST7T114J7"), right)))
        assertNull(closestMessage(setOf("TST7T114J7"), 5000, 1000, listOf(right)))
        assertNull("A reversal is not the payment", closestMessage(setOf("TST7T114J7"), 200000, 1000, listOf(right.copy(transactionCode = "TST8AAA111"))))
    }

    @Test fun aNumberThatCouldBeAnAccountNeedsTheSameDay() {
        val later = bank("sent to account 0110222333", at = 1000 + 3 * 86_400_000L)
        assertTrue(messagesWithReference(setOf("0110222333"), 200000, 1000, listOf(later)).isEmpty())
        assertEquals(1, messagesWithReference(setOf("0110222333"), 200000, 1000, listOf(later.copy(receivedAtEpochMs = 5000))).size)
    }

    @Test fun twoMessagesThatFitTheTimeAreNotGuessedBetween() {
        assertNull(messageByTime(200000, 1000, listOf(bank("one", 2000), bank("two", 3000))))
        assertEquals("one", messageByTime(200000, 1000, listOf(bank("one"), bank("two", 3000)))?.body)
        assertNull("It has its own reference", messageByTime(200000, 1000, listOf(bank("one", 2000, reference = true))))
        assertNull("Too long after", messageByTime(200000, 1000, listOf(bank("one", 400_000))))
    }

    @Test fun anAmountIsSearchedTheWaysABankWritesIt() {
        assertEquals(setOf("1,800", "1800"), amountTexts(180_050))
        assertEquals(setOf("950"), amountTexts(95_000))
    }
}
