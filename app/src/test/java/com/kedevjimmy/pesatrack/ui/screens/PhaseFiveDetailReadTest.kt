package com.kedevjimmy.pesatrack.ui.screens

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class PhaseFiveDetailReadTest {
    @Test fun missingAndFailureAreNeverInterchangeable() = runBlocking {
        assertEquals(DetailRead.Missing, readDetail<Int> { null })
        assertEquals(DetailRead.Failure, readDetail<Int> { error("synthetic read failure") })
        assertEquals(DetailRead.Ready(42), readDetail { 42 })
    }

    @Test fun queriesRunOffCallingThreadAndCancellationPropagates() = runBlocking {
        val caller = Thread.currentThread()
        val result = readDetail { Thread.currentThread() }
        assertTrue(result is DetailRead.Ready)
        assertNotSame(caller, (result as DetailRead.Ready).value)
        try {
            readDetail<Int> { throw CancellationException("cancel") }
            fail("Cancellation must propagate")
        } catch (_: CancellationException) {
            // Never interpret cancellation as failed or missing evidence.
        }
    }
}
