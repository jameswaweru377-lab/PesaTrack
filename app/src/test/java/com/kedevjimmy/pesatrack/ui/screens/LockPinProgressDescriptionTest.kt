package com.kedevjimmy.pesatrack.ui.screens

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class LockPinProgressDescriptionTest {
    @Test fun announcesProgressWithoutThePinLength() {
        assertEquals("No PIN digits entered", lockPinProgressDescription(0))
        assertEquals("1 PIN digit entered", lockPinProgressDescription(1))
        assertEquals("3 PIN digits entered", lockPinProgressDescription(3))
        for (entered in 0..8) assertFalse(lockPinProgressDescription(entered).contains(" of "))
    }
}
