package com.kedevjimmy.pesatrack.ui.screens

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeWeekUpcomingLayoutContractTest {
    @Test
    fun weekAndUpcomingReadInOrderAtFullWidth() {
        val path = "src/main/java/com/kedevjimmy/pesatrack/ui/screens/HomeV2.kt"
        val source = sequenceOf(File(path), File("app/$path")).first { it.isFile }.readText()
        val cards = source.substringAfter("internal fun HomeWeekAndUpcoming(")
        val week = cards.indexOf("if (showWeek) Surface(Modifier.fillMaxWidth()")
        val comingUp = cards.indexOf("Surface(Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onPlan)")
        assertTrue(cards.contains("Column(Modifier.fillMaxWidth(), verticalArrangement"))
        assertTrue(week >= 0 && comingUp > week)
        assertFalse(cards.contains("height(IntrinsicSize.Max)"))
        assertTrue(cards.contains("if (hidden) R.string.home_week_hidden_desc"))
    }
}
