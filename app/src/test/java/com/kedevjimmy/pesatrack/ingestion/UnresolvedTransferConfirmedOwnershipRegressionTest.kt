package com.kedevjimmy.pesatrack.ingestion

import android.app.Application
import android.content.Context
import com.kedevjimmy.pesatrack.data.local.FinancialUnderstandingStore
import com.kedevjimmy.pesatrack.data.local.PesaTrackDatabase
import com.kedevjimmy.pesatrack.domain.interpretation.FinancialMessageInterpreter
import com.kedevjimmy.pesatrack.domain.interpretation.TransferEventFact
import com.kedevjimmy.pesatrack.domain.interpretation.UnresolvedFinancialEventFact
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * Regression for a review finding on the "wording alone cannot confirm
 * ownership" fix (see FinancialRelationshipResolver
 * .unresolvedOwnershipFallback): the domain layer only sees the static
 * provider registry, so a destination it cannot confirm there stays an
 * uncertain movement. But the user may have already confirmed that very
 * account as their own through the app's normal "this account is mine"
 * flow (FinancialUnderstandingStore.confirmEntityOwned), which only the
 * ingestion layer knows about. FinancialTransferRecipientRouting.route
 * must then recognize it and promote the event back to a real transfer,
 * instead of letting it keep counting as spending. Synthetic Kenyan SMS,
 * isolated local store; no instrumentation or real messages.
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, manifest = Config.NONE, sdk = [28])
class UnresolvedTransferConfirmedOwnershipRegressionTest {
    private lateinit var context: Context
    private val sender = "MPESA"
    private val message = "TST12SAVE9 Confirmed. Ksh3,000.00 transferred to Nova Lock Savings on 4/8/26 at 9:00 AM. M-PESA balance is Ksh900.00. Your Lock Savings balance is Ksh9,500.00."
    private val receivedAt = 1_794_100_000_000L

    @Before fun setup() {
        context = RuntimeEnvironment.getApplication()
        PesaTrackDatabase.resetForTests()
        context.deleteDatabase("pesatrack.db")
    }

    @After fun cleanup() {
        PesaTrackDatabase.resetForTests()
        context.deleteDatabase("pesatrack.db")
    }

    @Test
    fun confirmingDiscoveredDestinationPromotesUnresolvedEventToTransfer() {
        val event = FinancialMessageInterpreter.interpret(
            title = sender,
            body = message
        ).events.filterIsInstance<UnresolvedFinancialEventFact>().single()
        val destination = event.candidateAccount!!
        val routing = FinancialTransferRecipientRouting(context)
        val understanding = FinancialUnderstandingStore.get(context)

        // Not yet confirmed anywhere: must stay the uncertain movement,
        // exactly like the KCB-ACCOUNT case this fix targets.
        assertTrue(routing.route(event, receivedAt) is UnresolvedFinancialEventFact)

        // The user later confirms "Nova Lock Savings" as their own account,
        // the same way any other discovered account gets confirmed.
        understanding.observeEntity(destination, receivedAt)
        val ownedAccountId = understanding.confirmEntityOwned(destination.entityKey)
        assertNotNull(ownedAccountId)

        val promoted = routing.route(event, receivedAt)
        val transfer = promoted as TransferEventFact
        assertEquals(300_000L, transfer.amountMinor)
        assertEquals("SAFARICOM_MPESA", event.observedAccount!!.providerKey)
        assertEquals(destination.entityKey, transfer.destination.entityKey)
        assertEquals(event.observedAccount!!.entityKey, transfer.source.entityKey)
    }
}
