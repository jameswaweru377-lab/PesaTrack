package com.kedevjimmy.pesatrack.domain.learning

import com.kedevjimmy.pesatrack.domain.identity.IdentityNodeKind
import org.junit.Assert.*
import org.junit.Test

class CategoryMemoryEligibilityTest {
    @Test fun aNameMatchAloneIsInsufficient() {
        assertFalse(canRememberCategoryFor(null))
        assertFalse(canRememberCategoryFor(IdentityNodeKind.SELF))
        assertFalse(canRememberCategoryFor(IdentityNodeKind.FINANCIAL_ACCOUNT))
    }

    @Test fun resolvedRecipientsRetainTheExistingChoice() {
        assertTrue(canRememberCategoryFor(IdentityNodeKind.BUSINESS))
        assertTrue(canRememberCategoryFor(IdentityNodeKind.BILLER))
        assertTrue(canRememberCategoryFor(IdentityNodeKind.PERSON))
    }
}
