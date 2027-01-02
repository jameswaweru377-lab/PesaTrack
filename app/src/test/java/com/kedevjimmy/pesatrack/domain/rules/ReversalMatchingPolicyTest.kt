package com.kedevjimmy.pesatrack.domain.rules

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ReversalMatchingPolicyTest {
    private val original = ReversalOriginal(1L, "ABC123", 10_000L, "wallet-1", 1_000L)

    @Test fun uniqueFullReversalSuppressesOnlyItsOriginal() {
        assertEquals(1L, ReversalMatchingPolicy.match(
            ReversalEvidence(" abc123 ", 10_000L, "wallet-1", 2_000L), listOf(original)
        ))
    }

    @Test fun partialReversalCannotEraseFullOriginalExpense() {
        assertNull(ReversalMatchingPolicy.match(
            ReversalEvidence("ABC123", 4_000L, "wallet-1", 2_000L), listOf(original)
        ))
    }

    @Test fun identicalCodesAcrossAccountsAreNotGloballyExcluded() {
        val another = original.copy(id = 2L, accountId = "wallet-2")
        assertEquals(1L, ReversalMatchingPolicy.match(
            ReversalEvidence("ABC123", 10_000L, "wallet-1", 2_000L), listOf(original, another)
        ))
        assertNull(ReversalMatchingPolicy.match(
            ReversalEvidence("ABC123", 10_000L, null, 2_000L), listOf(original, another)
        ))
    }

    @Test fun wrongAmountDateOrAccountCannotExcludeAnOriginal() {
        assertNull(ReversalMatchingPolicy.match(
            ReversalEvidence("ABC123", 10_000L, "wallet-2", 2_000L), listOf(original)
        ))
        assertNull(ReversalMatchingPolicy.match(
            ReversalEvidence("ABC123", 10_000L, "wallet-1", 500L), listOf(original)
        ))
    }

    private fun all(vararg reversals: ReversalEvidence, originals: List<ReversalOriginal> = listOf(original)) =
        ReversalMatchingPolicy.matchAll(reversals.toList()) { originals }
    private fun back(id: Long, amount: Long, at: Long = 2_000L, account: String? = "wallet-1") =
        ReversalEvidence("ABC123", amount, account, at, id)

    @Test fun smallerReversalsBelongToTheirPaymentUntilItIsUsedUp() {
        assertEquals(ReversalMatches(partly = mapOf(7L to 1L)), all(back(7, 4_000L)))
        assertEquals(ReversalMatches(partly = mapOf(7L to 1L, 8L to 1L)), all(back(8, 6_000L, 3_000L), back(7, 4_000L)))
        assertEquals("The third is more than was left", ReversalMatches(partly = mapOf(7L to 1L, 8L to 1L), unplaced = setOf(9L)),
            all(back(7, 4_000L), back(8, 5_000L), back(9, 1_001L)))
    }

    @Test fun aReversalThatFitsNothingIsSetAside() {
        for (stray in listOf(back(7, 14_000L), back(7, 4_000L, at = 500L), back(7, 4_000L, account = "wallet-2")))
            assertEquals(ReversalMatches(unplaced = setOf(7L)), all(stray))
        assertEquals("Money that came in", ReversalMatches(unplaced = setOf(7L)),
            all(back(7, 4_000L), originals = listOf(original.copy(isSpending = false))))
        assertEquals("Two payments fit", ReversalMatches(unplaced = setOf(7L)),
            all(back(7, 4_000L), originals = listOf(original, original.copy(id = 2L))))
    }

    @Test fun aFullReversalIsNeverCountedTwice() {
        assertEquals(ReversalMatches(reversed = setOf(1L)), all(back(7, 10_000L), back(8, 10_000L)))
        assertEquals(ReversalMatches(reversed = setOf(1L), unplaced = setOf(8L)), all(back(7, 10_000L), back(8, 4_000L)))
    }
}
