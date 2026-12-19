package com.kedevjimmy.pesatrack.ui.screens

import com.kedevjimmy.pesatrack.data.local.ReviewGroup
import com.kedevjimmy.pesatrack.domain.model.MoneyDirection
import com.kedevjimmy.pesatrack.domain.model.TransactionCategory

/** Which question Review asks: money in, money out, or anything else (category list only). */
internal enum class ReviewQuestionKind { MONEY_IN, MONEY_OUT, OTHER }

internal fun reviewQuestionKind(direction: String): ReviewQuestionKind = when (direction) {
    MoneyDirection.INCOME.name -> ReviewQuestionKind.MONEY_IN
    MoneyDirection.EXPENSE.name -> ReviewQuestionKind.MONEY_OUT
    else -> ReviewQuestionKind.OTHER
}

/**
 * Money-in answers. Each one uses a save step the app already has: a category for
 * [INCOME] and [LOAN_TO_ME], and the own-account transfer correction for [OWN_MONEY].
 * [direction] is set only where the category alone would change it: a loan received stays
 * money in (shown as "Loan", never income), as lender loans are saved (owner decision,
 * 19 December 2026). "Paying me back" needs a new save step and is added separately.
 */
internal enum class MoneyInAnswer(val categoryId: String?, val direction: MoneyDirection? = null) {
    INCOME(TransactionCategory.INCOME.name),
    LOAN_TO_ME(TransactionCategory.DEBT_LOAN.name, MoneyDirection.INCOME),
    OWN_MONEY(null)
}

private val commonSpendingCategories = listOf(
    TransactionCategory.GROCERIES, TransactionCategory.EATING_OUT, TransactionCategory.TRANSPORT,
    TransactionCategory.PHONE_AND_DATA, TransactionCategory.FAMILY, TransactionCategory.SHOPPING
).map { it.name }

/**
 * Category tiles for a spending question: the category PesaTrack learned for this sender
 * first, then common everyday categories, keeping only ids the person can choose.
 */
internal fun spendingTileIds(suggestedId: String?, availableIds: List<String>, limit: Int = 5): List<String> =
    (listOfNotNull(suggestedId) + commonSpendingCategories)
        .distinct()
        .filter { it in availableIds }
        .take(limit)

/** The next group to ask about, leaving out the ones put aside with "ask me later". */
internal fun nextReviewGroup(groups: List<ReviewGroup>, skippedKeys: Set<String>): ReviewGroup? =
    groups.firstOrNull { it.key !in skippedKeys }

internal data class ReviewProgress(val position: Int, val total: Int)

/**
 * "[position] of [total]" for this session. [waitingGroups] still includes groups put aside,
 * so the total never shrinks when the person skips one.
 */
internal fun reviewProgress(answered: Int, waitingGroups: List<ReviewGroup>, skippedKeys: Set<String>): ReviewProgress {
    val total = (answered + waitingGroups.size).coerceAtLeast(1)
    val skippedStillWaiting = waitingGroups.count { it.key in skippedKeys }
    val position = (answered + skippedStillWaiting + 1).coerceAtMost(total)
    return ReviewProgress(position = position, total = total)
}

/** First letter of the name for the round avatar, or "?" when there is no name. */
internal fun reviewInitial(label: String): String =
    label.trim().firstOrNull { it.isLetterOrDigit() }?.uppercaseChar()?.toString() ?: "?"
