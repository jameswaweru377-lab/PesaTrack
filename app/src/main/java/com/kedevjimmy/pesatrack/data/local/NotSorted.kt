package com.kedevjimmy.pesatrack.data.local

import com.kedevjimmy.pesatrack.domain.model.ReviewState
import com.kedevjimmy.pesatrack.domain.model.TransactionCategory

/**
 * Spending nobody has named yet: no category, or "Other" that the app picked by itself. It still counts
 * as spending. "Other" picked by the person is an answer.
 */
internal fun StoredTransaction.isNotSorted(): Boolean =
    isLivingExpense() && relationType == null && ruleId == null && type != "REVERSAL" &&
        (category == TransactionCategory.UNCATEGORIZED.name || category == TransactionCategory.OTHER.name) &&
        reviewState != ReviewState.USER_CLASSIFIED.name && reviewState != ReviewState.EXCLUDED.name
