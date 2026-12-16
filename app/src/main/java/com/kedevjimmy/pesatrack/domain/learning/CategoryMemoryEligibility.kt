package com.kedevjimmy.pesatrack.domain.learning

import com.kedevjimmy.pesatrack.domain.identity.IdentityNodeKind

/** Same resolved identity boundary at preview and at the final write. */
internal fun canRememberCategoryFor(kind: IdentityNodeKind?): Boolean =
    kind != null && kind != IdentityNodeKind.SELF && kind != IdentityNodeKind.FINANCIAL_ACCOUNT
