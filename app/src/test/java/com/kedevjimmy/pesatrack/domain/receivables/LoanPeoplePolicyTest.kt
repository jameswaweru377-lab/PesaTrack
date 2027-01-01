package com.kedevjimmy.pesatrack.domain.receivables

import org.junit.Assert.*
import org.junit.Test

/** Every name and number is invented. */
class LoanPeoplePolicyTest {
    private var next = 0L
    private fun sent(name: String?, phone: String? = null, line: Boolean = false) = (++next).let { LoanPayment(it, name, phone, it, true, line, true) }
    private fun groups(vararg payments: LoanPayment) = LoanPeoplePolicy.people(payments.toList())

    @Test fun oneFullNameWithAndWithoutItsNumberIsOnePerson() {
        val person = groups(sent("Brian Sample", "0700000001"), sent("BRIAN  SAMPLE"), sent("B Sample", "+254700000001")).single()
        assertEquals("254700000001", person.phone)
        assertEquals(3, person.payments.size)
        assertTrue(person.unsureIds.isEmpty())
    }

    @Test fun oneNameWithTwoNumbersStaysApart() {
        val found = groups(sent("Brian Sample", "0700000001"), sent("Brian Sample", "0700000002"), sent("Brian Sample"))
        assertEquals(setOf("254700000001", "254700000002", null), found.map { it.phone }.toSet())
        assertTrue(found.all { it.payments.size == 1 })
    }

    @Test fun aFirstNameAloneAndALongerNameAreNotTheSamePerson() {
        assertEquals(2, groups(sent("Brian", "0700000001"), sent("Brian")).size)
        assertEquals(2, groups(sent("Brian Sample"), sent("Brian Samples")).size)
    }

    @Test fun aStatementLineJoinsTheOneWholeNameInsideIt() {
        val line = sent("Customer transfer to BRIAN SAMPLE", line = true)
        assertTrue(line in groups(sent("Brian Sample", "0700000001"), line).single().payments)
        val longer = sent("Customer transfer to BRIAN SAMPLESON", line = true)
        assertEquals(2, groups(sent("Brian Sample", "0700000001"), longer).size)
        val other = sent("Customer transfer to BRIAN SAMPLE 0700000002", line = true)
        assertFalse("A different number is a different person", groups(sent("Brian Sample", "0700000001"), other).any { it.payments.size == 2 })
        val two = sent("Customer transfer to BRIAN SAMPLE", line = true)
        assertTrue("Two people share the name", groups(sent("Brian Sample", "0700000001"), sent("Brian Sample", "0700000002"), two).all { it.payments.size == 1 })
    }

    @Test fun aNumberInsideAStatementLineIsNotEnoughToTickWithTheRest() {
        val line = sent("Send money to 0700000001", line = true)
        val person = groups(sent("Brian Sample", "0700000001"), line).single()
        assertEquals(setOf(line.id), person.unsureIds)
        assertEquals("Brian Sample", person.name)
    }

    @Test fun searchTakesPartOfANameOrANumber() {
        val found = groups(sent("Brian Sample", "0700000001"), sent("Achieng Example"))
        assertEquals("Brian Sample", LoanPeoplePolicy.search(found, "bri").single().name)
        assertEquals("Brian Sample", LoanPeoplePolicy.search(found, "+254 700 000 001").single().name)
        assertTrue(LoanPeoplePolicy.search(found, "0700000009").isEmpty())
        assertTrue(LoanPeoplePolicy.search(found, "b").isEmpty())
    }

    @Test fun aSavedPersonIsMatchedOnlyWhenCertain() {
        val found = groups(sent("Brian Sample", "0700000001"), sent("Achieng Example"))
        assertEquals("254700000001", LoanPeoplePolicy.forSaved(found, "Bri", "0700000001")?.phone)
        assertEquals("254700000001", LoanPeoplePolicy.forSaved(found, "Brian Sample", null)?.phone)
        assertNull(LoanPeoplePolicy.forSaved(found, "Brian", null))
        assertNull("The saved number says it is someone else", LoanPeoplePolicy.forSaved(found, "Brian Sample", "0700000002"))
        assertFalse(LoanPeoplePolicy.mayBe(found.first { it.phone != null }, "Brian Sample", "0700000002"))
    }
}
