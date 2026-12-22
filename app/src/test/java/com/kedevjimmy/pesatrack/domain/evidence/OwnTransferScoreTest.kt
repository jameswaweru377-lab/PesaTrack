package com.kedevjimmy.pesatrack.domain.evidence

import org.junit.Assert.assertEquals
import org.junit.Test

/** The engine's score on the invented messages. A drop here means it finds fewer transfers or invents one. */
class OwnTransferScoreTest {
    @Test fun findsEveryRealTransfer() {
        val missed = OwnTransferCorpus.transfers.filter { OwnTransferCorpus.found(it) != it.pairs }
        assertEquals("missed: " + missed.map { "${it.name} -> ${OwnTransferCorpus.found(it)}" }, 0, missed.size)
        assertEquals(19, OwnTransferCorpus.transfers.size)
    }

    /** When one of these starts passing, move it up to the transfers the engine must find. */
    @Test fun knownGapsAreStillGaps() {
        assertEquals(listOf("wallet to wallet"), OwnTransferCorpus.notReadYet.filter { OwnTransferCorpus.found(it).isEmpty() }.map { it.name })
    }

    @Test fun neverInventsATransfer() {
        val invented = OwnTransferCorpus.notTransfers.filter { OwnTransferCorpus.found(it).isNotEmpty() }
        assertEquals("invented: " + invented.map { it.name }, 0, invented.size)
        assertEquals(14, OwnTransferCorpus.notTransfers.size)
    }

    @Test fun arrivalOrderDoesNotChangeTheAnswer() {
        (OwnTransferCorpus.transfers + OwnTransferCorpus.notTransfers).forEach { story ->
            assertEquals(story.name, OwnTransferCorpus.found(story), OwnTransferCorpus.found(story, reversed = true))
        }
    }
}
