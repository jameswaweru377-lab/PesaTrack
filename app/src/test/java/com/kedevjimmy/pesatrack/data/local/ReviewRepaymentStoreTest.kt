package com.kedevjimmy.pesatrack.data.local

import android.app.Application
import android.content.ContentValues
import android.content.Context
import com.kedevjimmy.pesatrack.domain.model.MoneyDirection
import com.kedevjimmy.pesatrack.domain.model.ReviewState
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** Review's "Paying me back" on an isolated synthetic ledger: all or nothing. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, manifest = Config.NONE, sdk = [28])
class ReviewRepaymentStoreTest {
    private lateinit var context: Context
    private val at = 1_700_000_000_000L

    @Before fun setup() {
        context = RuntimeEnvironment.getApplication()
        reset()
    }

    @After fun cleanup() = reset()

    private fun reset() {
        PesaTrackDatabase.resetForTests()
        listOf(TransactionStore::class.java, PersonalLearningStore::class.java, CategoryStore::class.java,
            PayCycleStore::class.java, IdentityGraphStore::class.java, RuleStore::class.java).forEach { type ->
            type.declaredFields.firstOrNull { it.name == "instance" }?.apply { isAccessible = true; set(null, null) }
        }
        context.deleteDatabase("pesatrack.db")
    }

    /** KES 5,000 received from a synthetic sender, still waiting for review. */
    private fun receivedCredit(): StoredTransaction {
        val id = PesaTrackDatabase.get(context).writableDatabase.insertOrThrow("transactions", null, ContentValues().apply {
            put("transaction_code", "SAMPLEREPAY1"); put("fingerprint", "synthetic-review-repayment-1")
            put("type", "RECEIVED"); put("amount_minor", 5_000_00L); put("fee_minor", 0L)
            put("counterparty", "Sample Borrower"); put("occurred_at_epoch_ms", at)
            put("received_at_epoch_ms", at); put("created_at_epoch_ms", at)
            put("source_kind", "manual_entry"); put("direction", MoneyDirection.INCOME.name)
            put("category", "OTHER"); put("review_state", ReviewState.NEEDS_REVIEW.name)
        })
        return TransactionStore.get(context).getById(id)!!
    }

    /** KES 3,000 lent earlier to the same synthetic person, as a manual record. */
    private fun lentPerson(receivables: PersonalReceivableStore): ReceivablePerson {
        receivables.record(null, "Sample Borrower", null, PersonalReceivableStore.LENT, 3_000_00L, at - 86_400_000L)
        return receivables.people().single()
    }

    private fun classifyAsIncome(id: Long): () -> Unit = {
        TransactionStore.get(context).classifyManually(id, "INCOME", MoneyDirection.INCOME)
    }

    @Test fun partialRepaymentLinksTheShareAndOnlyTheRestCanBeIncome() {
        val receivables = PersonalReceivableStore(context)
        val credit = receivedCredit()
        val person = lentPerson(receivables)

        receivables.recordReviewRepayment(person.id, person.name, person.phone, 3_000_00L, credit, classifyAsIncome(credit.id))

        val saved = TransactionStore.get(context).getById(credit.id)!!
        assertEquals(ReviewState.USER_CLASSIFIED.name, saved.reviewState)
        assertEquals(MoneyDirection.INCOME.name, saved.direction)
        assertEquals(PersonalReceivableStore.REPAID, receivables.eventForTransaction(credit.id)?.kind)
        assertEquals(0L, receivables.people().single().outstandingMinor)
        val repaid = receivables.linkedShares()[credit.id]?.repaidMinor ?: 0L
        assertEquals(3_000_00L, repaid)
        assertEquals(2_000_00L, IncomeRecognitionProjection.confirmedAmountMinor(saved, emptySet(), repaid))
    }

    @Test fun refusedLinkLeavesThePaymentWaitingForReview() {
        val receivables = PersonalReceivableStore(context)
        val credit = receivedCredit()
        val person = lentPerson(receivables)

        val failure = runCatching {
            receivables.recordReviewRepayment(person.id, person.name, person.phone, 4_000_00L, credit, classifyAsIncome(credit.id))
        }

        assertTrue(failure.isFailure)
        val after = TransactionStore.get(context).getById(credit.id)
        assertNotNull(after)
        assertEquals(ReviewState.NEEDS_REVIEW.name, after!!.reviewState)
        assertEquals("OTHER", after.category)
        assertNull(receivables.eventForTransaction(credit.id))
        assertEquals(3_000_00L, receivables.people().single().outstandingMinor)
    }
}
