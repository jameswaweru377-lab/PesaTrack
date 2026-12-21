package com.kedevjimmy.pesatrack.ingestion

import com.google.gson.JsonParser
import com.kedevjimmy.pesatrack.domain.interpretation.FinancialMessageInterpreter
import com.kedevjimmy.pesatrack.domain.interpretation.FinancialSemanticIntent
import com.kedevjimmy.pesatrack.domain.interpretation.FinancialSemanticRole
import com.kedevjimmy.pesatrack.domain.interpretation.PaymentEventFact
import com.kedevjimmy.pesatrack.domain.interpretation.PaymentRouteHint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class DirectedWalletPaymentEvidenceTest {
    @Test
    fun completedArchivedEquityShapeCarriesDirectionPhoneAndAmountButDoesNotGrantOwnership() {
        val result = fixture()
        val payment = result.events.single() as PaymentEventFact
        val proof = DirectedWalletPaymentEvidence.candidate(payment, result)
        val semantic = result.semanticAssessment
        val provenance = result.parseProvenance
        assertNotNull(
            "Shape proof missing: semantic=" + listOf(semantic?.primaryIntent, semantic?.role, semantic?.intents) +
                "; provenance=" + listOf(provenance.route, provenance.eventKind, provenance.productIdentity,
                    provenance.extractedFields.map { it.field }) +
                "; evidence=" + payment.evidence.map { it.ruleId } + "; route=" + payment.routeHint +
                "; code is structural ref=" + provenance.extractedFields.any { it.value == result.transactionCode } +
                "; reference labels=" + semantic?.references?.map { it.label },
            proof
        )
        requireNotNull(proof)
        assertEquals(payment.amountMinor, proof.transfer.amountMinor)
        assertEquals(payment.counterpartyPhone, proof.transfer.recipientPhone)
        assertEquals("SAFARICOM_MPESA", proof.transfer.destination.providerKey)
        assertEquals(2, proof.references.size)
    }

    @Test
    fun normalizedProtectedInterpretationsWithoutFullDirectedProofStayOutsideTheNewLane() {
        val result = fixture()
        val payment = result.events.single() as PaymentEventFact
        for (unsupported in listOf(
            payment.copy(counterpartyPhone = "***0001"),
            payment.copy(counterpartyPhone = null),
            payment.copy(routeHint = PaymentRouteHint.BILL),
            payment.copy(evidence = emptyList())
        )) {
            assertNull(DirectedWalletPaymentEvidence.candidate(unsupported, result.copy(events = listOf(unsupported))))
        }
        val semantic = checkNotNull(result.semanticAssessment)
        assertNull(DirectedWalletPaymentEvidence.candidate(payment, result.copy(
            semanticAssessment = semantic.copy(role = FinancialSemanticRole.PENDING_ACTION)
        )))
        assertNull(DirectedWalletPaymentEvidence.candidate(payment, result.copy(
            semanticAssessment = semantic.copy(intents = semantic.intents + FinancialSemanticIntent.LOAN_DISBURSEMENT)
        )))
        assertNull(DirectedWalletPaymentEvidence.candidate(payment, result.copy(
            semanticAssessment = semantic.copy(intents = semantic.intents + FinancialSemanticIntent.REFUND)
        )))
        assertNull(DirectedWalletPaymentEvidence.candidate(payment, result.copy(
            semanticAssessment = semantic.copy(references = semantic.references.map { it.copy(label = "bank ref") })
        )))
    }

    @Test
    fun explicitFeeAndPrincipalRemainSeparateInTheTransferFact() {
        // Add a normalized fee, not a fabricated provider message.
        val result = fixture()
        val accounted = (result.events.single() as PaymentEventFact).copy(feeMinor = 1_200L)
        val proof = requireNotNull(DirectedWalletPaymentEvidence.candidate(accounted, result.copy(events = listOf(accounted))))
        assertEquals(2_000_000L, proof.transfer.amountMinor)
        assertEquals(1_200L, proof.transfer.feeMinor)
    }

    private fun fixture() = checkNotNull(javaClass.getResourceAsStream("/message-packs/ke/fixtures-v3.json"))
        .bufferedReader().use { reader ->
            val archived = JsonParser.parseReader(reader).asJsonArray.map { it.asJsonObject }
                .single { it["id"].asString == "equity_transfer_mpesa_reference" }
            FinancialMessageInterpreter.interpret(
                title = archived["title"].asString,
                body = archived["body"].asString,
                sourceKind = HistoricalSmsImporter.SOURCE_HISTORICAL_FINANCIAL_MESSAGE
            )
        }
}
