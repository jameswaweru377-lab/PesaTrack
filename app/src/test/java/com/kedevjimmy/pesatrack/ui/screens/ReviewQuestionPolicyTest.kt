package com.kedevjimmy.pesatrack.ui.screens

import com.kedevjimmy.pesatrack.data.local.IncomeRecognitionPolicy
import com.kedevjimmy.pesatrack.data.local.IncomeRecognitionProjection
import com.kedevjimmy.pesatrack.data.local.ReceivablePerson
import com.kedevjimmy.pesatrack.data.local.IncomeRecognitionReason
import com.kedevjimmy.pesatrack.data.local.IncomeRecognitionStatus
import com.kedevjimmy.pesatrack.data.local.ReviewGroup
import com.kedevjimmy.pesatrack.data.local.StoredTransaction
import com.kedevjimmy.pesatrack.domain.model.MoneyDirection
import com.kedevjimmy.pesatrack.domain.model.ReviewState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReviewQuestionPolicyTest {
    @Test
    fun moneyInGetsTheMoneyQuestionAndSpendingGetsCategories() {
        assertEquals(ReviewQuestionKind.MONEY_IN, reviewQuestionKind(MoneyDirection.INCOME.name))
        assertEquals(ReviewQuestionKind.MONEY_OUT, reviewQuestionKind(MoneyDirection.EXPENSE.name))
        assertEquals(ReviewQuestionKind.OTHER, reviewQuestionKind(MoneyDirection.TRANSFER.name))
        assertEquals(ReviewQuestionKind.OTHER, reviewQuestionKind("SOMETHING_NEW"))
    }

    @Test
    fun moneyInAnswersUseExistingCategoriesAndNeverGuessIncome() {
        assertEquals("INCOME", MoneyInAnswer.INCOME.categoryId)
        assertEquals("DEBT_LOAN", MoneyInAnswer.LOAN_TO_ME.categoryId)
        assertNull(MoneyInAnswer.OWN_MONEY.categoryId)
        assertNull(MoneyInAnswer.PAYING_ME_BACK.categoryId)
        assertEquals(listOf(MoneyInAnswer.INCOME, MoneyInAnswer.LOAN_TO_ME, MoneyInAnswer.PAYING_ME_BACK,
            MoneyInAnswer.OWN_MONEY, MoneyInAnswer.SAVINGS, MoneyInAnswer.OTHER), MoneyInAnswer.values().toList())
        // "Other" money in must never turn into spending.
        assertEquals("OTHER", MoneyInAnswer.OTHER.categoryId)
        assertEquals(MoneyDirection.INCOME, MoneyInAnswer.OTHER.direction)
    }

    @Test
    fun loanToMeStaysMoneyInLikeLenderLoansAndIsNeverIncome() {
        assertEquals(MoneyDirection.INCOME, MoneyInAnswer.LOAN_TO_ME.direction)
        assertNull(MoneyInAnswer.INCOME.direction)
        assertNull(MoneyInAnswer.OWN_MONEY.direction)
        val answer = MoneyInAnswer.LOAN_TO_ME
        val saved = row(MoneyDirection.INCOME.name, "OTHER", ReviewState.NEEDS_REVIEW.name, "Kamau")
            .copy(category = answer.categoryId!!, direction = answer.direction!!.name,
                reviewState = ReviewState.USER_CLASSIFIED.name)
        val decision = IncomeRecognitionPolicy.classify(saved, emptySet())
        assertEquals(IncomeRecognitionStatus.NOT_INCOME, decision.status)
        assertEquals(IncomeRecognitionReason.LOAN_PRINCIPAL, decision.reason)
    }

    @Test
    fun learnedCategoryComesFirstAndUnavailableOnesAreDropped() {
        val available = listOf("RENT", "GROCERIES", "TRANSPORT", "FAMILY", "SHOPPING", "EATING_OUT")
        assertEquals(listOf("RENT", "GROCERIES", "EATING_OUT", "TRANSPORT", "FAMILY"),
            spendingTileIds("RENT", available))
        assertEquals(listOf("GROCERIES", "TRANSPORT"),
            spendingTileIds("NOT_A_CATEGORY", listOf("GROCERIES", "TRANSPORT")))
        assertTrue(spendingTileIds(null, emptyList()).isEmpty())
    }

    @Test
    fun skippedGroupsWaitAndProgressKeepsItsTotal() {
        val groups = listOf(group("a"), group("b"), group("c"))
        assertEquals("a", nextReviewGroup(groups, emptySet())?.key)
        assertEquals("c", nextReviewGroup(groups, setOf("a", "b"))?.key)
        assertNull(nextReviewGroup(groups, setOf("a", "b", "c")))
        assertEquals(ReviewProgress(1, 3), reviewProgress(0, groups, emptySet()))
        assertEquals(ReviewProgress(3, 4), reviewProgress(1, groups, setOf("a")))
        assertEquals(ReviewProgress(1, 1), reviewProgress(0, emptyList(), emptySet()))
    }

    @Test
    fun avatarUsesTheFirstLetterOrAQuestionMark() {
        assertEquals("W", reviewInitial("  wanjiku M"))
        assertEquals("0", reviewInitial("0712 000 000"))
        assertEquals("?", reviewInitial("  "))
    }

    @Test
    fun categoryMemoryIsOfferedOnlyForUnsortedSpendingFromAKnownSender() {
        val unsorted = row(MoneyDirection.EXPENSE.name, "UNCATEGORIZED", ReviewState.NEEDS_REVIEW.name, "Mama Mboga")
        assertTrue(offersCategoryMemory(unsorted, "GROCERIES", MoneyDirection.EXPENSE))
        assertFalse(offersCategoryMemory(unsorted.copy(counterparty = null), "GROCERIES", MoneyDirection.EXPENSE))
        assertFalse(offersCategoryMemory(unsorted.copy(direction = MoneyDirection.INCOME.name), "INCOME", MoneyDirection.INCOME))
        assertFalse(offersCategoryMemory(unsorted.copy(category = "RENT"), "GROCERIES", MoneyDirection.EXPENSE))
        assertFalse(offersCategoryMemory(unsorted.copy(reviewState = ReviewState.USER_CLASSIFIED.name), "GROCERIES", MoneyDirection.EXPENSE))
        assertFalse(offersCategoryMemory(unsorted.copy(relationType = "REFUND"), "GROCERIES", MoneyDirection.EXPENSE))
    }

    @Test
    fun ownMoneyIsOfferedOnlyWhenTheMovementIsStillOpen() {
        val credit = row(MoneyDirection.INCOME.name, "OTHER", ReviewState.NEEDS_REVIEW.name, "Kamau")
        assertTrue(canMarkOwnTransfer(credit))
        assertFalse(canMarkOwnTransfer(credit.copy(direction = MoneyDirection.TRANSFER.name)))
        assertFalse(canMarkOwnTransfer(credit.copy(reviewState = ReviewState.EXCLUDED.name)))
        assertFalse(canMarkOwnTransfer(credit.copy(relationType = "REFUND")))
    }

    private fun group(key: String) = ReviewGroup(key, key, 1L, 1, 100_00, 1_700_000_000_000)

    private fun row(direction: String, category: String, review: String, name: String?) = StoredTransaction(
        id = 7L, transactionCode = "FAKE7", fingerprint = "synthetic-7",
        type = "SYNTHETIC", amountMinor = 1_250_00, feeMinor = 0,
        balanceMinor = null, counterparty = name, counterpartyPhone = null,
        occurredAtText = null, occurredAtEpochMs = 1_700_000_000_000,
        receivedAtEpochMs = 1_700_000_000_000,
        sourcePackage = null, sourceKind = "TEST", direction = direction,
        category = category, reviewState = review, ruleId = null,
        planningMonth = null, reversalOfCode = null, accountId = null,
        linkedAccountId = null, payCycleId = null, cycleCandidateReason = null,
        cycleOverride = null, relationType = null
    )

    @Test
    fun repaymentOffersOnlyPeopleWhoOweWithTheSenderFirst() {
        val people = listOf(
            ReceivablePerson("a", "Achieng", "0700 000 001", 1_000_00, null),
            ReceivablePerson("b", "Baraka", null, 0L, null),
            ReceivablePerson("c", "Chebet", "+254 700 000 002", 500_00, null),
            ReceivablePerson("d", "Daudi", null, null, null)
        )
        assertEquals(listOf("c", "a"), repaymentPeople(people, "0700000002").map { it.id })
        assertEquals(listOf("a", "c"), repaymentPeople(people, null).map { it.id })
    }

    @Test
    fun repaymentAmountMustFitThePaymentAndWhatIsOwed() {
        assertEquals(3_000_00L, suggestedRepaymentMinor(5_000_00, 3_000_00))
        assertEquals(5_000_00L, suggestedRepaymentMinor(5_000_00, 9_000_00))
        assertNull(repaymentProblem(3_000_00, 5_000_00, 3_000_00))
        assertEquals(RepaymentProblem.NOT_AN_AMOUNT, repaymentProblem(null, 5_000_00, 3_000_00))
        assertEquals(RepaymentProblem.NOT_ABOVE_ZERO, repaymentProblem(0, 5_000_00, 3_000_00))
        assertEquals(RepaymentProblem.MORE_THAN_PAYMENT, repaymentProblem(6_000_00, 5_000_00, 9_000_00))
        assertEquals(RepaymentProblem.MORE_THAN_OWED, repaymentProblem(4_000_00, 5_000_00, 3_000_00))
        assertEquals(2_000_00L, repaymentLeftoverMinor(5_000_00, 3_000_00))
    }

    @Test
    fun repaidShareIsNeverIncomeAndTheLeftoverCountsOnlyWhenCalledIncome() {
        // KES 5,000 arrives; KES 3,000 of it repays a loan.
        val payment = 5_000_00L
        val repaid = 3_000_00L
        fun incomeFor(leftover: MoneyInAnswer?, repaidMinor: Long): Long {
            val (category, direction) = repaymentSaveCategory(leftover)
            val saved = row(direction.name, category, ReviewState.USER_CLASSIFIED.name, "Wanjiku")
                .copy(amountMinor = payment)
            return IncomeRecognitionProjection.confirmedAmountMinor(saved, emptySet(), repaidMinor)
        }
        assertEquals(0L, incomeFor(null, payment))
        assertEquals(2_000_00L, incomeFor(MoneyInAnswer.INCOME, repaid))
        assertEquals(0L, incomeFor(MoneyInAnswer.LOAN_TO_ME, repaid))
        assertEquals(listOf(MoneyInAnswer.INCOME, MoneyInAnswer.LOAN_TO_ME), repaymentLeftoverAnswers)
        assertTrue(runCatching { repaymentSaveCategory(MoneyInAnswer.OWN_MONEY) }.isFailure)
    }
}
