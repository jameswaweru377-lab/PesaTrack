package com.kedevjimmy.pesatrack.domain.model

import org.junit.Assert.assertEquals
import org.junit.Test

class UserFacingErrorTest {
    private val fallback = "Could not save. Please try again."

    @Test fun messagesWrittenForPeopleAreKept() {
        assertEquals("Enter a budget amount above zero.",
            UserFacingError.message(IllegalArgumentException("Enter a budget amount above zero."), fallback))
        assertEquals("This payroll record changed. Reopen it before editing or deleting.",
            UserFacingError.message(IllegalStateException("This payroll record changed. Reopen it before editing or deleting."), fallback))
        assertEquals("Row 3: columns do not match.",
            UserFacingError.message(IllegalArgumentException("Row 3: columns do not match."), fallback))
        assertEquals("This backup is missing its ledger tables.",
            UserFacingError.message(IllegalArgumentException("This backup is missing its ledger tables."), fallback))
    }

    @Test fun databaseAndRuntimeDetailsAreNeverShown() {
        for (internal in listOf(
            RuntimeException("UNIQUE constraint failed: transactions.transaction_code (code 2067 SQLITE_CONSTRAINT_UNIQUE)"),
            IllegalStateException("Cannot perform this operation because the connection pool has been closed."),
            IllegalArgumentException("near \")\": syntax error (code 1 SQLITE_ERROR): , while compiling: SELECT * FROM debts"),
            IllegalArgumentException("column index out of range"),
            IllegalStateException("table debts has no column named amount_minor"),
            IllegalStateException("java.io.IOException: read failed"),
            NumberFormatException("For input string: \"12a\""),
            IllegalArgumentException("Failed requirement."),
            IllegalStateException("Check failed."),
            NullPointerException("Attempt to invoke virtual method on a null object reference"),
            IllegalArgumentException(""),
            IllegalArgumentException(null as String?),
            IllegalArgumentException("x".repeat(241))
        )) {
            assertEquals(internal.toString(), fallback, UserFacingError.message(internal, fallback))
        }
    }

    @Test fun reasonFromAWrappedAuthoredCauseIsNotDugOut() {
        val wrapped = RuntimeException("wrapper", IllegalArgumentException("Enter a valid date."))
        assertEquals(fallback, UserFacingError.message(wrapped, fallback))
    }
}
