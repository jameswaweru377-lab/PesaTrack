package com.kedevjimmy.pesatrack.ingestion

import com.kedevjimmy.pesatrack.domain.interpretation.TaughtMessageField
import com.kedevjimmy.pesatrack.domain.interpretation.TaughtMessageFormat
import com.kedevjimmy.pesatrack.domain.interpretation.TaughtMessageKind
import com.kedevjimmy.pesatrack.domain.interpretation.TaughtMessages
import com.kedevjimmy.pesatrack.domain.interpretation.TaughtPart
import com.kedevjimmy.pesatrack.domain.model.AccountType
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FinancialNotificationCapturePolicyTest {
    @After fun clear() { TaughtMessages.source = { emptyList() } }

    @Test
    fun aTaughtMessageIsAcceptedInWordsTheGateDoesNotKnow() {
        fun accepted(body: String, approved: Boolean = true) = FinancialNotificationCapturePolicy.assess(
            title = "ZURIWALLET", body = body, sourcePackage = "ke.example.sms",
            selfPackage = "com.kedevjimmy.pesatrack", sourceApproved = approved
        ).shouldIngest
        val next = "Umepokea KES 75.00 kutoka SAM MFANO. Salio lako ni KES 1,615.00"
        assertFalse(accepted(next))
        TaughtMessages.source = {
            listOf(TaughtMessageFormat("ZURIWALLET", TaughtMessageKind.MONEY_IN, AccountType.MOBILE_WALLET, listOf(
                TaughtPart.Words("Umepokea KES "), TaughtPart.Field(TaughtMessageField.AMOUNT),
                TaughtPart.Words(" kutoka "), TaughtPart.Field(TaughtMessageField.PARTY),
                TaughtPart.Words(". Salio lako ni KES "), TaughtPart.Field(TaughtMessageField.BALANCE)
            )))
        }
        assertTrue(accepted(next))
        assertFalse(accepted("Habari ya asubuhi"))
        assertFalse(accepted(next, approved = false))
    }

    @Test
    fun financialContentFromUnapprovedForwarderIsRejected() {
        assertFalse(FinancialNotificationCapturePolicy.assess(
            title = "M-PESA",
            body = "KES 2,500.00 was debited from account 1234 for a card purchase.",
            sourcePackage = "ke.example.forwarder",
            selfPackage = "com.kedevjimmy.pesatrack"
        ).shouldIngest)
    }
    @Test
    fun transactionAlertWithFinancialBodyIsAccepted() {
        val result =
            FinancialNotificationCapturePolicy
                .assess(
                    title =
                        "Transaction alert",
                    body =
                        "KES 2,500.00 was debited from account 1234 for a card purchase.",
                    sourcePackage =
                        "ke.example.bank",
                    selfPackage =
                        "com.kedevjimmy.pesatrack",
                    sourceApproved = true
                )

        assertTrue(
            result.shouldIngest
        )
    }

    @Test
    fun financialActionInTitleCanSupportShortNotificationBody() {
        val result =
            FinancialNotificationCapturePolicy
                .assess(
                    title =
                        "Money received",
                    body =
                        "KES 500.00",
                    sourcePackage =
                        "ke.example.bank",
                    selfPackage =
                        "com.kedevjimmy.pesatrack",
                    sourceApproved = true
                )

        assertTrue(
            result.shouldIngest
        )
    }

    @Test
    fun otpNotificationIsRejected() {
        val result =
            FinancialNotificationCapturePolicy
                .assess(
                    title =
                        "Security code",
                    body =
                        "Your OTP is 123456. Do not share this code.",
                    sourcePackage =
                        "ke.example.bank",
                    selfPackage =
                        "com.kedevjimmy.pesatrack",
                    sourceApproved = true
                )

        assertFalse(
            result.shouldIngest
        )
    }

    @Test
    fun loanPromotionIsRejected() {
        val result =
            FinancialNotificationCapturePolicy
                .assess(
                    title =
                        "Loan offer",
                    body =
                        "You qualify for KES 10,000. Apply now.",
                    sourcePackage =
                        "ke.example.lender",
                    selfPackage =
                        "com.kedevjimmy.pesatrack",
                    sourceApproved = true
                )

        assertFalse(
            result.shouldIngest
        )
    }

    @Test
    fun ownAppNotificationIsNeverIngested() {
        val result =
            FinancialNotificationCapturePolicy
                .assess(
                    title =
                        "Transaction alert",
                    body =
                        "KES 2,500.00 was debited from account 1234.",
                    sourcePackage =
                        "com.kedevjimmy.pesatrack",
                    selfPackage =
                        "com.kedevjimmy.pesatrack",
                    sourceApproved = true
                )

        assertFalse(
            result.shouldIngest
        )
    }

    @Test
    fun genericNotificationTitleUsesAppLabelForInterpretation() {
        assertEquals(
            "Example Bank",
            FinancialNotificationCapturePolicy
                .interpretationTitle(
                    notificationTitle =
                        "Transaction alert",
                    appLabel =
                        "Example Bank"
                )
        )
    }

    @Test
    fun meaningfulNotificationTitleIsPreserved() {
        assertEquals(
            "Money received",
            FinancialNotificationCapturePolicy
                .interpretationTitle(
                    notificationTitle =
                        "Money received",
                    appLabel =
                        "Example Bank"
                )
        )
    }
}
