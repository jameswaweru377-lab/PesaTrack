package com.kedevjimmy.pesatrack.ui.screens

import com.kedevjimmy.pesatrack.data.local.ReceivablePerson
import com.kedevjimmy.pesatrack.data.local.ReviewGroup
import com.kedevjimmy.pesatrack.domain.receivables.ReceivableHistoryPolicy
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
    PAYING_ME_BACK(null),
    OWN_MONEY(null),
    /** Savings paid back, such as a Christmas savings plan: money in, never income (owner decision, 1 January 2027). */
    SAVINGS(TransactionCategory.SAVINGS.name, MoneyDirection.INCOME),
    /** Money that arrived and is none of the above. It stays money in, so it counts there. */
    OTHER(TransactionCategory.OTHER.name, MoneyDirection.INCOME)
}

/** Why a typed repayment amount can't be saved. */
internal enum class RepaymentProblem { NOT_AN_AMOUNT, NOT_ABOVE_ZERO, MORE_THAN_PAYMENT, MORE_THAN_OWED }

/** People who can be paying back: someone who still owes money, the sender's number first. */
internal fun repaymentPeople(people: List<ReceivablePerson>, senderPhone: String?): List<ReceivablePerson> {
    val sender = ReceivableHistoryPolicy.normalizedPhone(senderPhone)
    return people.filter { (it.outstandingMinor ?: 0L) > 0L }
        .sortedByDescending { sender != null && ReceivableHistoryPolicy.normalizedPhone(it.phone) == sender }
}

/** The amount to suggest: the whole payment, or what the person owes if that is less. */
internal fun suggestedRepaymentMinor(paymentMinor: Long, owedMinor: Long): Long = minOf(paymentMinor, owedMinor)

internal fun repaymentProblem(amountMinor: Long?, paymentMinor: Long, owedMinor: Long): RepaymentProblem? = when {
    amountMinor == null -> RepaymentProblem.NOT_AN_AMOUNT
    amountMinor <= 0L -> RepaymentProblem.NOT_ABOVE_ZERO
    amountMinor > paymentMinor -> RepaymentProblem.MORE_THAN_PAYMENT
    amountMinor > owedMinor -> RepaymentProblem.MORE_THAN_OWED
    else -> null
}

/** The part of the payment that isn't a repayment; Review asks what it is when above zero. */
internal fun repaymentLeftoverMinor(paymentMinor: Long, amountMinor: Long): Long =
    Math.subtractExact(paymentMinor, amountMinor)

/**
 * Answers for the leftover of a partial repayment (owner decision, 19 December 2026: ask each
 * time). My own money is left out because a repayment link needs the payment to stay money in.
 */
internal val repaymentLeftoverAnswers = listOf(MoneyInAnswer.INCOME, MoneyInAnswer.LOAN_TO_ME)

/**
 * Category saved with a repayment. The payment stays money in so it can carry the link; the
 * repaid share is then never income. A full repayment, or a leftover the person calls income,
 * saves Income (only the leftover counts); a leftover loan saves the loan category.
 */
internal fun repaymentSaveCategory(leftover: MoneyInAnswer?): Pair<String, MoneyDirection> = when (leftover) {
    null, MoneyInAnswer.INCOME -> TransactionCategory.INCOME.name to MoneyDirection.INCOME
    MoneyInAnswer.LOAN_TO_ME -> TransactionCategory.DEBT_LOAN.name to MoneyDirection.INCOME
    MoneyInAnswer.PAYING_ME_BACK, MoneyInAnswer.OWN_MONEY, MoneyInAnswer.SAVINGS, MoneyInAnswer.OTHER ->
        throw IllegalArgumentException("Choose income or a loan for the rest of this payment.")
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
