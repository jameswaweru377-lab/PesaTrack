package com.kedevjimmy.pesatrack.domain.evidence

import org.junit.Assert.*
import org.junit.Test

class OwnedTransferReviewPolicyTest {
    private val bank = TransferReviewObservation(1, "bank", "BANK", "EXPENSE", 10000, 100,
        "KES", 1000, setOf("SYNTHETIC01"), "James Mwangi Waweru", null, "bank snapshot", primaryReference = "BANKCODE01")
    private val wallet = TransferReviewObservation(2, "account-mpesa", "MOBILE_WALLET", "INCOME", 10000, 0,
        "KES", 1000, setOf("SYNTHETIC01"), "James Waweru", "0712345678", "wallet snapshot", primaryReference = "SYNTHETIC01")
    private val owned = mapOf("bank" to 1L, "account-mpesa" to 2L)
    private val accounts = listOf(OwnAccount("bank", "Sample Bank"), OwnAccount("account-mpesa", "M-Pesa", "0712345678"))
    private fun candidates(rows: List<TransferReviewObservation> = listOf(bank, wallet),
        consent: Map<String, Long> = owned, answers: List<TransferAnswer> = emptyList(), refused: Set<String> = emptySet()) =
        OwnedTransferReviewPolicy.candidates(rows, consent, "James Mwangi Waweru", accounts, answers, refused)
    /** The same pair with nothing but amount and time in common. */
    private val plainBank = bank.copy(references = emptySet(), primaryReference = null, name = null)
    private val plainWallet = wallet.copy(references = emptySet(), primaryReference = null, name = null, phone = null)

    @Test fun aQuotedCodeIsAskedAboutWithItsReasons() {
        val candidate = candidates().single()
        assertEquals("1:2", candidate.pairKey)
        assertEquals(setOf(TransferClue.SHARED_CODE, TransferClue.OWN_NAME, TransferClue.OWN_PHONE), candidate.clues)
        assertEquals(1L, candidate.sourceOwnershipRevision)
        assertEquals(2L, candidate.destinationOwnershipRevision)
    }
    @Test fun missingConsentNeverOffersTransfer() {
        assertTrue(candidates(consent = mapOf("bank" to 1L)).isEmpty())
        assertTrue(candidates(consent = emptyMap()).isEmpty())
    }
    @Test fun amountAndTimeAloneAreNeverEnough() {
        assertTrue(candidates(listOf(plainBank, plainWallet)).isEmpty())
        assertTrue(candidates(listOf(plainBank.copy(name = "Stranger"), plainWallet.copy(name = "Stranger"))).isEmpty())
    }
    @Test fun contradictionsProtectedFactsAndIncomingFeesStayIndependent() {
        val invalid = listOf(wallet.copy(amountMinor = 20000), wallet.copy(amountMinor = 0),
            wallet.copy(currency = "USD"), wallet.copy(epochMs = 172802000L),
            wallet.copy(references = setOf("SYNTHETIC02"), primaryReference = "SYNTHETIC02"),
            wallet.copy(protected = true), wallet.copy(feeMinor = 1), wallet.copy(identityRejected = true),
            wallet.copy(accountId = "bank"), wallet.copy(direction = "TRANSFER"), wallet.copy(accountType = "OTHER"))
        invalid.forEach { assertTrue("Must not pair $it", candidates(listOf(bank, it)).isEmpty()) }
        assertTrue(candidates(listOf(bank.copy(protected = true), wallet)).isEmpty())
    }
    @Test fun ambiguityIncludesTwinsWithoutProfileHints() {
        val twin = wallet.copy(id = 3, name = "Different Person", phone = null)
        assertTrue(candidates(listOf(bank, wallet, twin)).isEmpty())
        assertTrue(candidates(listOf(bank, bank.copy(id = 4, name = "Other Person"), wallet)).isEmpty())
    }
    @Test fun ambiguityWithProtectedTwinDoesNotAuthorizeAConvenientPair() {
        assertTrue(candidates(listOf(bank, wallet, wallet.copy(id = 3, protected = true))).isEmpty())
        assertTrue(candidates(listOf(bank, wallet, wallet.copy(id = 3, epochMs = bank.epochMs + 1))).isEmpty())
    }
    @Test fun timeAndMoneyBoundariesAreConservative() {
        val twoDays = 172_800_000L
        assertEquals(1, candidates(listOf(bank, wallet.copy(epochMs = bank.epochMs + twoDays))).size)
        assertTrue(candidates(listOf(bank, wallet.copy(epochMs = bank.epochMs + twoDays + 1))).isEmpty())
        assertTrue(candidates(listOf(bank.copy(epochMs = -1), wallet)).isEmpty())
        assertTrue(candidates(listOf(bank.copy(feeMinor = -1), wallet)).isEmpty())
        assertTrue(candidates(listOf(bank.copy(amountMinor = Long.MAX_VALUE, feeMinor = 1),
            wallet.copy(amountMinor = Long.MAX_VALUE))).isEmpty())
        // The less the messages say, the closer together they must be.
        val named = plainWallet.copy(name = "James")
        val minute = 60_000L
        assertEquals(1, candidates(listOf(plainBank, named.copy(epochMs = 1000 + 15 * minute))).size)
        assertTrue(candidates(listOf(plainBank, named.copy(epochMs = 1001 + 15 * minute))).isEmpty())
        val full = plainWallet.copy(name = "James Waweru")
        assertEquals(1, candidates(listOf(plainBank, full.copy(epochMs = 1000 + 120 * minute))).size)
        assertTrue(candidates(listOf(plainBank, full.copy(epochMs = 1001 + 120 * minute))).isEmpty())
    }
    @Test fun sharedCustomerNumberIsNotATransactionCode() {
        assertTrue(candidates(listOf(plainBank.copy(references = setOf("CLIENT01"), name = "Stranger"),
            plainWallet.copy(references = setOf("CLIENT01"), primaryReference = "WALLETCODE01", name = "Stranger"))).isEmpty())
    }
    @Test fun anotherPersonsNumberRulesOutAPairWithoutACode() {
        assertEquals(1, candidates(listOf(plainBank, plainWallet.copy(name = "James Waweru"))).size)
        assertTrue(candidates(listOf(plainBank, plainWallet.copy(name = "James Waweru", phone = "0799999999"))).isEmpty())
    }
    @Test fun aYesTeachesTheNameAndANoOrAnUndoUnteachesIt() {
        val next = plainBank.copy(name = "SAMPLE COLLECTIONS 4471", epochMs = 9_000_000L)
        val rows = listOf(next, plainWallet.copy(epochMs = 9_060_000L))
        val yes = TransferAnswer(true, "bank", "Sample Collections 4471", "account-mpesa", null)
        assertTrue(candidates(rows).isEmpty())
        assertEquals(setOf(TransferClue.LEARNED), candidates(rows, answers = listOf(yes)).single().clues)
        assertTrue(candidates(rows, answers = listOf(yes, yes.copy(confirmed = false))).isEmpty())
        assertTrue("Learned for one account only", candidates(rows, answers = listOf(yes.copy(destinationAccountId = "other"))).isEmpty())
    }
    @Test fun oneNoIsAboutOnePairAndASecondStopsTheQuestionUnlessItIsProven() {
        val rows = listOf(plainBank.copy(name = "M-PESA"), plainWallet.copy(name = "James Waweru"))
        val no = TransferAnswer(false, "bank", "M-PESA", "account-mpesa", "James Waweru")
        assertEquals(1, candidates(rows).size)
        assertEquals("One no must not hide the next real transfer", 1, candidates(rows, answers = listOf(no)).size)
        assertTrue(candidates(rows, answers = listOf(no, no)).isEmpty())
        assertEquals("A yes outweighs them", 1, candidates(rows, answers = listOf(no, no, no.copy(confirmed = true))).size)
        val coded = listOf(rows[0].copy(references = setOf("WALLETCODE1")), rows[1].copy(primaryReference = "WALLETCODE1"))
        assertEquals(1, candidates(coded, answers = listOf(no, no)).size)
    }
    @Test fun namesWithAnApostropheAreStillTheirOwnNames() {
        fun asked(profile: String, said: String) = OwnedTransferReviewPolicy.candidates(
            listOf(plainBank, plainWallet.copy(name = said)), owned, profile, accounts).size
        assertEquals(1, asked("Mary Wanjiru Ng'ang'a", "MARY WANJIRU NG'ANG'A"))
        assertEquals("The bank drops it", 1, asked("Mary Wanjiru Ng'ang'a", "MARY NGANGA"))
        assertEquals("A phone types it curly", 1, asked("Peter Ong\u2019era", "PETER ONG'ERA"))
        assertEquals("Somebody else", 0, asked("Mary Wanjiru Ng'ang'a", "PETER NG'ANG'A"))
    }
    @Test fun aRefusedPairLetsTheRealOneBeAsked() {
        val other = wallet.copy(id = 3, epochMs = 2000)
        assertTrue(candidates(listOf(bank, wallet, other)).isEmpty())
        assertEquals("1:3", candidates(listOf(bank, wallet, other), refused = setOf("1:2")).single().pairKey)
    }
}
