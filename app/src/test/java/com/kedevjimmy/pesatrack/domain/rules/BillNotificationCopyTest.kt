package com.kedevjimmy.pesatrack.domain.rules

import com.kedevjimmy.pesatrack.domain.model.TransactionCategory
import org.junit.Assert.assertEquals
import java.util.Calendar
import org.junit.Test

class BillNotificationCopyTest {
    @Test fun rentUsesItsSavedCategoryNotTheMerchantsName() {
        assertEquals("RENT", BillNotificationCopy.badge(TransactionCategory.RENT))
        assertEquals("Rent due soon", BillNotificationCopy.headline(TransactionCategory.RENT))
        assertEquals("Your scheduled rent is coming up.", BillNotificationCopy.description(TransactionCategory.RENT))
        assertEquals("BILL", BillNotificationCopy.badge(TransactionCategory.OTHER))
        assertEquals("Your scheduled bill is coming up.", BillNotificationCopy.description(TransactionCategory.OTHER))
    }

    @Test fun dueLabelUsesCalendarDaysRatherThanHoursUntilDue() {
        val now = Calendar.getInstance(LedgerClock.zone).apply {
            set(2026, Calendar.NOVEMBER, 13, 23, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val tomorrow = (now.clone() as Calendar).apply {
            add(Calendar.DAY_OF_MONTH, 1)
            set(Calendar.HOUR_OF_DAY, 8)
        }
        assertEquals("Due tomorrow", BillNotificationCopy.dueLabel(now.timeInMillis, tomorrow.timeInMillis))
        tomorrow.add(Calendar.DAY_OF_MONTH, 2)
        assertEquals("Due in 3 days", BillNotificationCopy.dueLabel(now.timeInMillis, tomorrow.timeInMillis))
    }

    @Test fun aMissedBillSaysSoWithoutClaimingItWasNotPaid() {
        val now = java.time.Instant.parse("2027-01-02T06:00:00Z").toEpochMilli()
        assertEquals("Was due yesterday", BillNotificationCopy.dueLabel(now, java.time.Instant.parse("2027-01-01T20:59:00Z").toEpochMilli()))
        assertEquals("Was due 2 days ago", BillNotificationCopy.dueLabel(now, java.time.Instant.parse("2026-12-31T20:59:00Z").toEpochMilli()))
        assertEquals("Rent not paid yet?", BillNotificationCopy.headline(TransactionCategory.RENT, late = true))
        assertEquals("No payment seen yet. If you paid another way, mark it as paid.",
            BillNotificationCopy.description(TransactionCategory.RENT, late = true))
    }

    @Test fun merchantIsReadableAndDoesNotExposeTheAccountSuffix() {
        assertEquals("Harbor Property Services", BillNotificationCopy.merchant(null, "HARBOR PROPERTY SERVICES for account 1234"))
        assertEquals("Harbor Properties", BillNotificationCopy.merchant("Harbor Properties", "other saved name"))
        assertEquals("Scheduled bill", BillNotificationCopy.merchant(null, "for account 1234"))
    }
}
