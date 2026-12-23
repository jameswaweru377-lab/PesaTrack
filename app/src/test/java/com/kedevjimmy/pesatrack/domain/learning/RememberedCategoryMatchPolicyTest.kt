package com.kedevjimmy.pesatrack.domain.learning

import org.junit.Assert.*
import org.junit.Test

class RememberedCategoryMatchPolicyTest {
    @Test fun exactNamesOnly() {
        assertTrue(RememberedCategoryMatchPolicy.matches("ZD", null, " zd ", null))
        assertFalse(RememberedCategoryMatchPolicy.matches("ZD", null, "ZD OTHER", null))
        assertFalse(RememberedCategoryMatchPolicy.matches("James", null, "James Mwengo", null))
    }
    @Test fun phonesTakePrecedenceAndMissingPhoneDoesNotBroadenRule() {
        assertTrue(RememberedCategoryMatchPolicy.matches("James", "0712345678", "JAMES", "+254712345678"))
        assertFalse(RememberedCategoryMatchPolicy.matches("James", "0712345678", "James", "0798765432"))
        assertFalse(RememberedCategoryMatchPolicy.matches("James", "0712345678", "James", null))
    }
    @Test fun keyIsTheSameExactlyWhenTwoPaymentsMatch() {
        val people = listOf("Sample Shop" to null, " sample  SHOP " to null, "Sample Shop" to "0712345678", "Other" to "+254712345678",
            "Sample Shop" to "07xx", null to null, "" to null)
        people.forEach { (name, phone) -> people.forEach { (other, number) ->
            val key = RememberedCategoryMatchPolicy.key(name, phone)
            assertEquals("$name/$phone and $other/$number", RememberedCategoryMatchPolicy.matches(name, phone, other, number),
                key != null && key == RememberedCategoryMatchPolicy.key(other, number))
        } }
        assertNull(RememberedCategoryMatchPolicy.key("Sample Shop", "07xx"))
        assertNull(RememberedCategoryMatchPolicy.key(" ", null))
    }
}
