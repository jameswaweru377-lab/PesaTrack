package com.kedevjimmy.pesatrack.domain.interpretation

import java.math.RoundingMode

data class DebtDrawdownCandidate(
    val amountMinor: Long,
    val amountSpan: MessageSpan,
    val liabilityLabel: String,
    val liabilitySpan: MessageSpan,
    val outstandingAfterMinor: Long?,
    val outstandingSpan: MessageSpan?,
    val availableCreditAfterMinor: Long?,
    val availableCreditSpan: MessageSpan?,
    val proceedsAccountLabel: String? = null,
    val proceedsAccountSpan: MessageSpan? = null,
    val amountIsNetProceeds: Boolean = false,
    val ruleId: String
)

data class DebtRepaymentCandidate(
    val amountMinor: Long,
    val amountSpan: MessageSpan,
    val fundingAccountLabel: String?,
    val fundingAccountSpan: MessageSpan?,
    val liabilityLabel: String,
    val liabilitySpan: MessageSpan?,
    val completion: DebtCompletion,
    val outstandingAfterMinor: Long? = null,
    val outstandingSpan: MessageSpan? = null,
    val availableCreditAfterMinor: Long?,
    val availableCreditSpan: MessageSpan?,
    val ruleId: String
)

data class DebtMessageCandidates(
    val drawdown: DebtDrawdownCandidate?,
    val repayment: DebtRepaymentCandidate?
)

object DebtCandidateExtractor {
    private val productAmountRegex = Regex(
        """(?:^|[.!?]\s+)([A-Za-z][A-Za-z0-9&'’-]*(?:\s+[A-Za-z0-9&'’-]+){0,5})\s+amount\s*(?:is\s*)?(?:Ksh|KES)\s*([0-9,]+(?:\.\d{1,2})?)""",
        setOf(
            RegexOption.IGNORE_CASE,
            RegexOption.MULTILINE
        )
    )

    private val outstandingRegex = Regex(
        """(?:^|[.!?]\s+)(?:Total\s+)?([A-Za-z][A-Za-z0-9&'’-]*(?:\s+[A-Za-z0-9&'’-]+){0,5})\s+outstanding\s+(?:amount|balance)\s*(?:is\s*)?(?:Ksh|KES)\s*([0-9,]+(?:\.\d{1,2})?)""",
        setOf(
            RegexOption.IGNORE_CASE,
            RegexOption.MULTILINE
        )
    )

    private val availableCreditRegex = Regex(
        """(?:^|[.!?]\s+)(?:Your\s+)?available\s+([A-Za-z][A-Za-z0-9&'’-]*(?:\s+[A-Za-z0-9&'’-]+){0,5})\s+(?:balance\s+)?(?:limit|credit\s+limit)\s*(?:is\s*)?(?:Ksh|KES)\s*([0-9,]+(?:\.\d{1,2})?)""",
        setOf(
            RegexOption.IGNORE_CASE,
            RegexOption.MULTILINE
        )
    )

    private val repaymentRegex = Regex(
        """(?:Ksh|KES)\s*([0-9,]+(?:\.\d{1,2})?)\s+from\s+your\s+([A-Za-z][A-Za-z0-9&'’-]*(?:\s+[A-Za-z0-9&'’-]+){0,5})\s+has\s+been\s+used\s+to\s+(?:(partially|fully)\s+)?pay\s+your\s+outstanding\s+([A-Za-z][A-Za-z0-9&'’-]*(?:\s+[A-Za-z0-9&'’-]+){0,5})(?=\.|$)""",
        setOf(
            RegexOption.IGNORE_CASE,
            RegexOption.MULTILINE
        )
    )

    private val genericLoanPaymentReceivedRegexes =
        listOf(
            Regex(
                """(?:we\s+have\s+)?received\s+(?:your\s+)?(?:loan\s+)?(?:payment|repayment)(?:\s+of)?\s+(?:Ksh|KES)\s*([0-9,]+(?:\.\d{1,2})?)\b""",
                RegexOption.IGNORE_CASE
            ),
            Regex(
                """(?:loan\s+)?(?:payment|repayment)(?:\s+of)?\s+(?:Ksh|KES)\s*([0-9,]+(?:\.\d{1,2})?)\s+(?:has\s+been\s+)?received\b""",
                RegexOption.IGNORE_CASE
            )
        )

    private val genericLoanRepaymentRegexes = listOf(
        Regex(
            """(?:loan\s+)?repayment(?:\s+of)?\s+(?:Ksh|KES)\s*([0-9,]+(?:\.\d{1,2})?)\s+(?:has\s+been\s+)?(?:received|successful|processed|paid)\b""",
            RegexOption.IGNORE_CASE
        ),
        Regex(
            """(?:Ksh|KES)\s*([0-9,]+(?:\.\d{1,2})?)\s+(?:loan\s+)?repayment\s+(?:has\s+been\s+)?(?:received|successful|processed|paid)\b""",
            RegexOption.IGNORE_CASE
        )
    )

    private val genericLoanBalanceRegex = Regex(
        """(?:^|[.!?]\s+)(?:Your\s+)?(?!(?:your|total|new|current|remaining|outstanding)\s)([A-Za-z][A-Za-z0-9&'’-]*(?:\s+[A-Za-z0-9&'’-]+){0,5}\s+loan)\s+(?:outstanding\s+)?balance\s*(?:is|:)?\s*(?:Ksh|KES)\s*([0-9,]+(?:\.\d{1,2})?)""",
        setOf(
            RegexOption.IGNORE_CASE,
            RegexOption.MULTILINE
        )
    )

    private val senderScopedLoanBalanceRegex =
        Regex(
            """(?:^|[.!?]\s+)(?:Your\s+)?(?:(?:total|new|current|remaining|outstanding)\s+)?loan\s+(?:outstanding\s+)?balance\s*(?:is|:)?\s*(?:Ksh|KES)\s*([0-9,]+(?:\.\d{1,2})?)""",
            setOf(
                RegexOption.IGNORE_CASE,
                RegexOption.MULTILINE
            )
        )

    private val senderScopedLoanDisbursementRegex = Regex(
        """\b(?:Your\s+)?(loan)(?:\s+of)?\s+(?:Ksh|KES)\s*([0-9,]+(?:\.\d{1,2})?)\s+(?:has\s+been\s+)?(?:approved|disbursed)\b(?:.{0,120}?\b(?:to|into)\s+(?:your\s+)?([A-Za-z][A-Za-z0-9&'’.-]*(?:\s+[A-Za-z0-9&'’.-]+){0,4}?)(?:\s+account)?(?=[.!?]|$))?""",
        setOf(
            RegexOption.IGNORE_CASE,
            RegexOption.DOT_MATCHES_ALL
        )
    )

    private val approvedLoanRegex = Regex(
        """(?:^|[.!?]\s+)(?:Your\s+)?([A-Za-z][A-Za-z0-9&'’-]*(?:\s+[A-Za-z0-9&'’-]+){0,5}\s+loan)\s+has\s+been\s+(?:approved|disbursed)\b""",
        setOf(
            RegexOption.IGNORE_CASE,
            RegexOption.MULTILINE
        )
    )

    private val loanProceedsRegex = Regex(
        """(?:Ksh|KES)\s*([0-9,]+(?:\.\d{1,2})?)(?:\s+less\s+[^.!?]{1,80})?\s+has\s+been\s+(?:deposited|credited|disbursed)\s+(?:into|to)\s+(?:your\s+)?(.+?)(?=\s+account\b|[.!?]|$)""",
        setOf(
            RegexOption.IGNORE_CASE,
            RegexOption.DOT_MATCHES_ALL
        )
    )

    /*
     * A repayment told in any lender's words. The amount counts only where the wording says it was
     * paid: "loan of KES 500 has been repaid" may be naming the size of the loan instead.
     */
    private const val LOAN_NAME =
        """(?!(?:your|the|a|this|new|outstanding|current|existing|previous|active|mobile|personal)\s)([A-Za-z][A-Za-z0-9&'’-]*(?:\s+(?!(?:your|the)\s)[A-Za-z0-9&'’-]+){0,3})\s+"""
    private const val PAID_FROM =
        """from\s+(?:your\s+)?([A-Za-z][A-Za-z0-9&'’-]*(?:\s+[A-Za-z0-9&'’-]+){0,4}?)(?=\s+(?:account|wallet)\b|\s+on\s+\d|[.,;]|$)"""

    /** Group 1 is the lender, group 2 the amount. */
    private val loanRepaidRegexes = listOf(
        Regex(
            """(?:(?:[.!?]\s+|\byour\s+)$LOAN_NAME)?\bloan\s+of\s+KES\s*([0-9,]+(?:\.\d{1,2})?)\s+(?:(?:has\s+been|was|is)\s+)?(?:(?:successfully|fully|partially)\s+)?repaid\s+(?:in\s+full\s+)?(?=from\s)""",
            RegexOption.IGNORE_CASE
        ),
        Regex(
            """()\bKES\s*([0-9,]+(?:\.\d{1,2})?)\s+(?:(?:has\s+been|was)\s+)?(?:successfully\s+)?repaid\s+(?=(?:to|towards|for|on)\s+your\s)""",
            RegexOption.IGNORE_CASE
        ),
        Regex(
            """()\byou\s+(?:have\s+)?(?:successfully\s+)?repaid\s+KES\s*([0-9,]+(?:\.\d{1,2})?)\s+(?=(?:to|towards|for|on|of)\s+your\s)""",
            RegexOption.IGNORE_CASE
        )
    )
    private val repaidTowardsLoanRegex = Regex(
        """^(?:to|towards|for|on|of)\s+your\s+(?:(?:outstanding|current|existing)\s+)?(?:$LOAN_NAME)?loan\b""",
        RegexOption.IGNORE_CASE
    )
    private val paidFromRegex = Regex(PAID_FROM, RegexOption.IGNORE_CASE)
    private val loanSettledRegex = Regex(
        """\bloan\s+(?:(?:is|was|has\s+been)\s+)?(?:now\s+)?(?:(?:fully|completely)\s+(?:repaid|paid|settled|cleared)|(?:repaid|paid|settled)\s+in\s+full|cleared)\b""",
        RegexOption.IGNORE_CASE
    )
    private val conditionRegex = Regex(
        """\b(?:if|once|when|unless|until|before|after)\b""",
        RegexOption.IGNORE_CASE
    )
    private val sentenceEndRegex = Regex("""[.!?]\s""")
    private val otherBalanceRegex = Regex(
        """(?:^|[.!?]\s+)(?:New\s+|Your\s+)?([A-Za-z][A-Za-z0-9&'’-]*(?:\s+[A-Za-z0-9&'’-]+){0,3})\s+balance\s+(?:is|of)\b""",
        RegexOption.IGNORE_CASE
    )

    /** "Once your loan is repaid in full" is a promise, not something that happened. */
    private fun isConditional(body: String, start: Int): Boolean {
        val before = body.substring(0, start)
        val sentenceStart = sentenceEndRegex.findAll(before).lastOrNull()?.range?.last ?: 0
        return conditionRegex.containsMatchIn(before.substring(sentenceStart))
    }

    private fun loanRepaidMatch(body: String): MatchResult? =
        loanRepaidRegexes.asSequence()
            .flatMap { it.findAll(body) }
            .firstOrNull { match ->
                val rest = body.substring(match.range.last + 1)
                (rest.startsWith("from", ignoreCase = true) || repaidTowardsLoanRegex.containsMatchIn(rest)) &&
                    !isConditional(body, match.range.first)
            }

    internal fun statesLoanRepayment(body: String): Boolean = loanRepaidMatch(body) != null || LoanWording.repaid(body) != null

    private fun paidInAnyWords(message: NormalizedFinancialMessage): DebtRepaymentCandidate? {
        val body = message.body
        val stated = LoanWording.repaid(body) ?: return null
        // M-Pesa's own messages name someone else's loan or none at all.
        val lender = stated.name?.value?.trim() ?: lenderFromSender(message.title) ?: return null
        val owed = LoanWording.owed(body)
        val owedMinor = owed?.value?.let(::amountToMinor)
        return DebtRepaymentCandidate(
            amountMinor = amountToMinor(stated.amount.value), amountSpan = stated.amount.range.toSpan(),
            fundingAccountLabel = null, fundingAccountSpan = null,
            liabilityLabel = lender, liabilitySpan = stated.name?.range?.toSpan(),
            completion = when {
                owedMinor == 0L -> DebtCompletion.FULL
                owedMinor != null -> DebtCompletion.PARTIAL
                loanSettledRegex.findAll(body).any { !isConditional(body, it.range.first) } -> DebtCompletion.FULL
                else -> DebtCompletion.UNKNOWN
            },
            outstandingAfterMinor = owedMinor, outstandingSpan = owed?.range?.toSpan(),
            availableCreditAfterMinor = null, availableCreditSpan = null, ruleId = "debt.repayment.any_words"
        )
    }

    private fun receivedInAnyWords(message: NormalizedFinancialMessage): DebtDrawdownCandidate? {
        val stated = LoanWording.received(message.body) ?: return null
        val lender = stated.name?.value?.trim() ?: lenderFromSender(message.title) ?: return null
        val owed = LoanWording.owed(message.body)
        return DebtDrawdownCandidate(
            amountMinor = amountToMinor(stated.amount.value), amountSpan = stated.amount.range.toSpan(),
            liabilityLabel = lender, liabilitySpan = (stated.name ?: stated.amount).range.toSpan(),
            outstandingAfterMinor = owed?.value?.let(::amountToMinor), outstandingSpan = owed?.range?.toSpan(),
            availableCreditAfterMinor = null, availableCreditSpan = null,
            // Fees may already be taken off, so what is owed is not worked out from this.
            amountIsNetProceeds = true, ruleId = "debt.drawdown.any_words"
        )
    }

    private fun loanRepaid(message: NormalizedFinancialMessage): DebtRepaymentCandidate? {
        val body = message.body
        val match = loanRepaidMatch(body) ?: return null
        val amount = match.groups[2] ?: return null
        val restStart = match.range.last + 1
        val rest = body.substring(restStart)
        val sentence = rest.substring(0, sentenceEndRegex.find(rest)?.let { it.range.first + 1 } ?: rest.length)
        val name = (match.groups[1]?.takeIf { it.value.isNotBlank() }
            ?: repaidTowardsLoanRegex.find(rest)?.groups?.get(1))?.value?.trim()
        val balance = genericLoanBalanceRegex.find(body)
        val liability = name?.let { "$it Loan" }
            ?: balance?.groups?.get(1)?.value?.trim()
            ?: lenderFromSender(message.title)
            ?: lenderFromOtherBalance(body)
            // No lender is named, so no debt can be said to be paid.
            ?: return null
        val outstanding = balance?.takeIf { sameFinancialLabel(liability, it.groups[1]?.value) }?.groups?.get(2)
            ?: senderScopedLoanBalanceRegex.find(body)?.groups?.get(1)
        val outstandingMinor = outstanding?.value?.let(::amountToMinor)
        val funding = paidFromRegex.find(sentence)?.groups?.get(1)
            ?.takeIf { FinancialProviderRegistry.resolveAccount(it.value).providerKey != null }
        val settled = loanSettledRegex.findAll(body).any { !isConditional(body, it.range.first) } ||
            Regex("""\b(?:fully\s+repaid|repaid\s+in\s+full)\b""", RegexOption.IGNORE_CASE).containsMatchIn(match.value)
        return DebtRepaymentCandidate(
            amountMinor = amountToMinor(amount.value),
            amountSpan = amount.range.toSpan(),
            fundingAccountLabel = funding?.value?.trim(),
            fundingAccountSpan = funding?.range?.let {
                MessageSpan(restStart + it.first, restStart + it.last + 1)
            },
            liabilityLabel = liability,
            liabilitySpan = null,
            completion = when {
                outstandingMinor == 0L -> DebtCompletion.FULL
                outstandingMinor != null -> DebtCompletion.PARTIAL
                settled -> DebtCompletion.FULL
                match.value.contains("partially", ignoreCase = true) -> DebtCompletion.PARTIAL
                else -> DebtCompletion.UNKNOWN
            },
            outstandingAfterMinor = outstandingMinor,
            outstandingSpan = outstanding?.range?.toSpan(),
            availableCreditAfterMinor = null,
            availableCreditSpan = null,
            ruleId = "debt.repayment.loan_repaid"
        )
    }

    /** M-Pesa carries other lenders' messages, so it is never taken as the lender. */
    private fun lenderFromSender(title: String?): String? =
        title?.trim()?.takeIf {
            it.isNotBlank() && FinancialProviderRegistry.resolveAccount(it).providerKey !=
                FinancialProviderRegistry.mpesaAccount().providerKey
        }?.let { if (it.endsWith("loan", ignoreCase = true)) it else "$it Loan" }

    /** "New M-Shwari balance is" names the product when exactly one known lender is mentioned that way. */
    private fun lenderFromOtherBalance(body: String): String? =
        otherBalanceRegex.findAll(body)
            .mapNotNull { FinancialProviderRegistry.knownLiabilityInContext(it.groupValues[1], title = null, body = "") }
            .distinctBy { it.providerKey }
            .toList()
            .singleOrNull()
            ?.displayName

    fun extract(
        message: NormalizedFinancialMessage
    ): DebtMessageCandidates {
        if (!message.hasCurrencyHint) {
            return DebtMessageCandidates(
                drawdown = null,
                repayment = null
            )
        }

        val body = message.body
        val available =
            availableCreditRegex.find(body)
        val outstandingForRepayment =
            outstandingRegex.find(body)
        val repayment =
            repaymentRegex.find(body)
                ?.let { match ->
                    val amount =
                        match.groups[1]
                            ?: return@let null
                    val funding =
                        match.groups[2]
                            ?: return@let null
                    val completionText =
                        match.groups[3]?.value
                    val liability =
                        match.groups[4]
                            ?: return@let null
                    val availableMatch =
                        available?.takeIf {
                            sameFinancialLabel(
                                liability.value,
                                it.groups[1]?.value
                            )
                        }
                    val outstandingMatch =
                        outstandingForRepayment?.takeIf {
                            sameFinancialLabel(
                                liability.value,
                                it.groups[1]?.value
                            )
                        }
                    DebtRepaymentCandidate(
                        amountMinor =
                            amountToMinor(
                                amount.value
                            ),
                        amountSpan =
                            amount.range.toSpan(),
                        fundingAccountLabel =
                            funding.value.trim(),
                        fundingAccountSpan =
                            funding.range.toSpan(),
                        liabilityLabel =
                            liability.value.trim(),
                        liabilitySpan =
                            liability.range.toSpan(),
                        completion = when (
                            completionText
                                ?.lowercase()
                        ) {
                            "partially" ->
                                DebtCompletion.PARTIAL
                            "fully" ->
                                DebtCompletion.FULL
                            else ->
                                DebtCompletion.UNKNOWN
                        },
                        outstandingAfterMinor =
                            outstandingMatch
                                ?.groups
                                ?.get(2)
                                ?.value
                                ?.let(::amountToMinor),
                        outstandingSpan =
                            outstandingMatch
                                ?.groups
                                ?.get(2)
                                ?.range
                                ?.toSpan(),
                        availableCreditAfterMinor =
                            availableMatch
                                ?.groups
                                ?.get(2)
                                ?.value
                                ?.let(::amountToMinor),
                        availableCreditSpan =
                            availableMatch
                                ?.groups
                                ?.get(2)
                                ?.range
                                ?.toSpan(),
                        ruleId =
                            "debt.repayment.outstanding"
                    )
                }

        if (repayment != null) {
            return DebtMessageCandidates(
                drawdown = null,
                repayment = repayment
            )
        }

        val namedLoanBalanceMatch =
            genericLoanBalanceRegex.find(body)
        val senderScopedBalanceMatch =
            senderScopedLoanBalanceRegex.find(body)
        val genericRepaymentMatch =
            (genericLoanRepaymentRegexes
                .asSequence()
                .mapNotNull { it.find(body) }
                .firstOrNull()
                ?: genericLoanPaymentReceivedRegexes
                    .asSequence()
                    .mapNotNull { it.find(body) }
                    .firstOrNull()
                    ?.takeIf {
                        namedLoanBalanceMatch != null ||
                            senderScopedBalanceMatch != null ||
                            body.contains(
                                "loan",
                                ignoreCase = true
                            )
                    })
                    ?.takeUnless { LoanWording.isNotDone(body, it.range.first) }

        if (genericRepaymentMatch != null) {
            val amount =
                genericRepaymentMatch.groups[1]
            val outstandingGroup =
                namedLoanBalanceMatch
                    ?.groups
                    ?.get(2)
                    ?: senderScopedBalanceMatch
                        ?.groups
                        ?.get(1)
                    ?: LoanWording.owed(body)
            val outstandingMinor =
                outstandingGroup
                    ?.value
                    ?.let(::amountToMinor)
            val liability =
                namedLoanBalanceMatch
                    ?.groups
                    ?.get(1)
                    ?.value
                    ?.trim()
                    ?: message.title
                        ?.trim()
                        ?.takeIf {
                            it.isNotBlank()
                        }
                        ?.let {
                            if (
                                it.endsWith(
                                    "loan",
                                    ignoreCase = true
                                )
                            ) {
                                it
                            } else {
                                "$it Loan"
                            }
                        }

            if (
                amount != null &&
                liability != null
            ) {
                return DebtMessageCandidates(
                    drawdown = null,
                    repayment =
                        DebtRepaymentCandidate(
                            amountMinor =
                                amountToMinor(
                                    amount.value
                                ),
                            amountSpan =
                                amount.range.toSpan(),
                            fundingAccountLabel =
                                null,
                            fundingAccountSpan =
                                null,
                            liabilityLabel =
                                liability,
                            liabilitySpan =
                                namedLoanBalanceMatch
                                    ?.groups
                                    ?.get(1)
                                    ?.range
                                    ?.toSpan(),
                            completion =
                                when {
                                    outstandingMinor ==
                                        0L ->
                                        DebtCompletion.FULL

                                    outstandingMinor !=
                                        null ->
                                        DebtCompletion.PARTIAL

                                    body.contains(
                                        "fully paid",
                                        ignoreCase = true
                                    ) ||
                                        body.contains(
                                            "loan cleared",
                                            ignoreCase = true
                                        ) ->
                                        DebtCompletion.FULL

                                    else ->
                                        DebtCompletion.UNKNOWN
                                },
                            outstandingAfterMinor =
                                outstandingMinor,
                            outstandingSpan =
                                outstandingGroup
                                    ?.range
                                    ?.toSpan(),
                            availableCreditAfterMinor =
                                null,
                            availableCreditSpan =
                                null,
                            ruleId =
                                "debt.repayment.generic"
                        )
                )
            }
        }

        loanRepaid(message)?.let {
            return DebtMessageCandidates(drawdown = null, repayment = it)
        }
        paidInAnyWords(message)?.let { return DebtMessageCandidates(drawdown = null, repayment = it) }

        // Approved is not yet received.
        val senderScopedDisbursement =
            senderScopedLoanDisbursementRegex.find(body)?.takeIf { LoanWording.saysHandedOver(body) }
        if (senderScopedDisbursement != null) {
            val loanWord =
                senderScopedDisbursement.groups[1]
            val amount =
                senderScopedDisbursement.groups[2]
            val destination =
                senderScopedDisbursement.groups[3]

            if (loanWord != null && amount != null) {
                val liabilityLabel =
                    message.title
                        ?.trim()
                        ?.takeIf { it.isNotBlank() }
                        ?.let { title ->
                            if (
                                title.endsWith(
                                    "loan",
                                    ignoreCase = true
                                )
                            ) {
                                title
                            } else {
                                "$title Loan"
                            }
                        }
                        ?: "Loan"

                return DebtMessageCandidates(
                    drawdown =
                        DebtDrawdownCandidate(
                            amountMinor =
                                amountToMinor(
                                    amount.value
                                ),
                            amountSpan =
                                amount.range.toSpan(),
                            liabilityLabel =
                                liabilityLabel,
                            liabilitySpan =
                                loanWord.range.toSpan(),
                            outstandingAfterMinor =
                                null,
                            outstandingSpan = null,
                            availableCreditAfterMinor =
                                null,
                            availableCreditSpan = null,
                            proceedsAccountLabel =
                                destination
                                    ?.value
                                    ?.trim(),
                            proceedsAccountSpan =
                                destination
                                    ?.range
                                    ?.toSpan(),
                            // A lender's "disbursed" amount can be
                            // net cash after fees/taxes. Without an
                            // explicit principal/outstanding figure,
                            // do not manufacture the debt balance.
                            amountIsNetProceeds =
                                true,
                            ruleId =
                                "debt.drawdown.sender_scoped"
                        ),
                    repayment = null
                )
            }
        }

        val approvedLoan =
            approvedLoanRegex.find(body)
        val loanProceeds =
            loanProceedsRegex.find(body)

        if (
            approvedLoan != null &&
            loanProceeds != null
        ) {
            val liability =
                approvedLoan.groups[1]
                    ?: return DebtMessageCandidates(
                        null,
                        null
                    )
            val amount =
                loanProceeds.groups[1]
                    ?: return DebtMessageCandidates(
                        null,
                        null
                    )
            val destination =
                loanProceeds.groups[2]
                    ?: return DebtMessageCandidates(
                        null,
                        null
                    )

            return DebtMessageCandidates(
                drawdown =
                    DebtDrawdownCandidate(
                        amountMinor =
                            amountToMinor(amount.value),
                        amountSpan =
                            amount.range.toSpan(),
                        liabilityLabel =
                            liability.value.trim(),
                        liabilitySpan =
                            liability.range.toSpan(),
                        outstandingAfterMinor = null,
                        outstandingSpan = null,
                        availableCreditAfterMinor =
                            available
                                ?.groups
                                ?.get(2)
                                ?.value
                                ?.let(::amountToMinor),
                        availableCreditSpan =
                            available
                                ?.groups
                                ?.get(2)
                                ?.range
                                ?.toSpan(),
                        proceedsAccountLabel =
                            destination.value.trim(),
                        proceedsAccountSpan =
                            destination.range.toSpan(),
                        amountIsNetProceeds = true,
                        ruleId =
                            "debt.drawdown.approved_disbursement"
                    ),
                repayment = null
            )
        }

        val outstanding =
            outstandingRegex.find(body)
        val primary = productAmountRegex
            .findAll(body)
            .firstOrNull { match ->
                val label =
                    match.groups[1]
                        ?.value
                        .orEmpty()
                !label.contains(
                    "outstanding",
                    ignoreCase = true
                ) &&
                    !label.contains(
                        "balance",
                        ignoreCase = true
                    ) &&
                    !label.contains(
                        "limit",
                        ignoreCase = true
                    )
            }

        val drawdown = if (
            primary != null &&
            outstanding != null &&
            sameFinancialLabel(
                primary.groups[1]?.value,
                outstanding.groups[1]?.value
            )
        ) {
            val liability =
                primary.groups[1]
                    ?: return DebtMessageCandidates(
                        null,
                        null
                    )
            val amount =
                primary.groups[2]
                    ?: return DebtMessageCandidates(
                        null,
                        null
                    )
            val outstandingAmount =
                outstanding.groups[2]
            val availableMatch =
                available?.takeIf {
                    sameFinancialLabel(
                        liability.value,
                        it.groups[1]?.value
                    )
                }

            DebtDrawdownCandidate(
                amountMinor =
                    amountToMinor(amount.value),
                amountSpan = amount.range.toSpan(),
                liabilityLabel =
                    liability.value.trim(),
                liabilitySpan =
                    liability.range.toSpan(),
                outstandingAfterMinor =
                    outstandingAmount
                        ?.value
                        ?.let(::amountToMinor),
                outstandingSpan =
                    outstandingAmount
                        ?.range
                        ?.toSpan(),
                availableCreditAfterMinor =
                    availableMatch
                        ?.groups
                        ?.get(2)
                        ?.value
                        ?.let(::amountToMinor),
                availableCreditSpan =
                    availableMatch
                        ?.groups
                        ?.get(2)
                        ?.range
                        ?.toSpan(),
                ruleId =
                    "debt.drawdown.outstanding"
            )
        } else {
            receivedInAnyWords(message)
        }

        return DebtMessageCandidates(
            drawdown = drawdown,
            repayment = null
        )
    }

    private fun sameFinancialLabel(
        first: String?,
        second: String?
    ): Boolean {
        if (
            first.isNullOrBlank() ||
            second.isNullOrBlank()
        ) {
            return false
        }
        val left = normalizeLabel(first)
        val right = normalizeLabel(second)
        return left == right ||
            left.startsWith("$right ") ||
            right.startsWith("$left ")
    }

    private fun normalizeLabel(
        raw: String
    ): String =
        raw.uppercase()
            .replace(
                Regex("""[^A-Z0-9]+"""),
                " "
            )
            .replace(
                Regex("""\s+"""),
                " "
            )
            .trim()
            .removeSuffix(" BALANCE")
            .trim()

    private fun IntRange.toSpan(): MessageSpan =
        MessageSpan(
            startOffset = first,
            endOffsetExclusive = last + 1
        )

    private fun amountToMinor(
        raw: String
    ): Long =
        raw.replace(",", "")
            .toBigDecimal()
            .movePointRight(2)
            .setScale(
                0,
                RoundingMode.HALF_UP
            )
            .longValueExact()
}
