package com.kedevjimmy.pesatrack.ui.screens

import com.kedevjimmy.pesatrack.data.local.CanonicalStoreLock
import org.junit.Assert.*
import org.junit.Test

class HomeLedgerReadTest {
    @Test fun bothReadsShareTheIngestionMonitorAndFeesAreNotReapplied() {
        val (balance, outflow) = readHomeLedger(
            balances = {
                assertTrue(Thread.holdsLock(CanonicalStoreLock.monitor))
                49_500L
            },
            activity = {
                assertTrue(Thread.holdsLock(CanonicalStoreLock.monitor))
                10_500L
            }
        )
        assertEquals(49_500L, balance)
        assertEquals(60_000L, balance + outflow)
    }

    @Test fun obsoleteReadsNeverReplaceNewerEvidence() {
        assertFalse(homeRevisionCurrent(3L, 4L))
        assertTrue(homeRevisionCurrent(4L, 4L))
    }

    @Test fun missingBalanceIsNotInferredFromActivity() {
        val snapshot = readHomeLedger({ null as Long? }, { 10_500L })
        assertNull(snapshot.first)
    }
}
