package com.kedevjimmy.pesatrack.domain.interpretation

import com.kedevjimmy.pesatrack.domain.model.AccountType

sealed interface ResolvedFinancialRelationship {
    val amountMinor: Long
    val feeMinor: Long
    val confidence: InterpretationConfidence
    val evidence: List<FieldEvidence>
}

data class ResolvedTransferRelationship(
    override val amountMinor: Long,
    val source: FinancialAccountReference,
    val destination: FinancialAccountReference,
    override val feeMinor: Long,
    override val confidence: InterpretationConfidence,
    override val evidence: List<FieldEvidence>,
    val recipientPhone: String? = null,
    val recipientName: String? = null
) : ResolvedFinancialRelationship

data class ResolvedPaymentRelationship(
    override val amountMinor: Long,
    val source: FinancialAccountReference,
    val counterparty: String,
    val counterpartyPhone: String?,
    val routeHint: PaymentRouteHint,
    val accountReference: String?,
    override val feeMinor: Long,
    override val confidence: InterpretationConfidence,
    override val evidence: List<FieldEvidence>
) : ResolvedFinancialRelationship

data class ResolvedReceiptRelationship(
    override val amountMinor: Long,
    val destination: FinancialAccountReference,
    val counterparty: String,
    val counterpartyPhone: String?,
    override val feeMinor: Long,
    override val confidence: InterpretationConfidence,
    override val evidence: List<FieldEvidence>
) : ResolvedFinancialRelationship

data class ResolvedCashWithdrawalRelationship(
    override val amountMinor: Long,
    val source: FinancialAccountReference,
    val cashDestination: FinancialAccountReference,
    val counterparty: String?,
    override val feeMinor: Long,
    override val confidence: InterpretationConfidence,
    override val evidence: List<FieldEvidence>
) : ResolvedFinancialRelationship

data class ResolvedCashDepositRelationship(
    override val amountMinor: Long,
    val cashSource: FinancialAccountReference,
    val destination: FinancialAccountReference,
    val counterparty: String?,
    override val feeMinor: Long,
    override val confidence: InterpretationConfidence,
    override val evidence: List<FieldEvidence>
) : ResolvedFinancialRelationship

data class ResolvedUnresolvedMovementRelationship(
    override val amountMinor: Long,
    val observedAccount: FinancialAccountReference?,
    override val feeMinor: Long,
    val directionHint:
        FinancialMovementDirectionHint? = null,
    override val confidence: InterpretationConfidence,
    override val evidence: List<FieldEvidence>,
    // The account whose wording-based ownership could not be confirmed
    // here (see unresolvedOwnershipFallback). Kept so the ingestion layer
    // can still recognize it as an own-account transfer if the user has
    // separately confirmed it there, instead of losing that information.
    val candidateAccount: FinancialAccountReference? = null
) : ResolvedFinancialRelationship

data class ResolvedFeeRelationship(
    override val amountMinor: Long,
    val chargedTo: FinancialAccountReference,
    override val feeMinor: Long = 0L,
    override val confidence: InterpretationConfidence,
    override val evidence: List<FieldEvidence>
) : ResolvedFinancialRelationship

data class ResolvedReversalRelationship(
    override val amountMinor: Long,
    val referencedTransactionCode: String,
    val observedAccount: FinancialAccountReference?,
    override val feeMinor: Long = 0L,
    override val confidence: InterpretationConfidence,
    override val evidence: List<FieldEvidence>
) : ResolvedFinancialRelationship

data class ResolvedDebtDrawdownRelationship(
    override val amountMinor: Long,
    val liability: FinancialAccountReference,
    val proceedsAccount: FinancialAccountReference?,
    val amountIsNetProceeds: Boolean,
    override val feeMinor: Long,
    val outstandingAfterMinor: Long?,
    val availableCreditAfterMinor: Long?,
    override val confidence: InterpretationConfidence,
    override val evidence: List<FieldEvidence>
) : ResolvedFinancialRelationship

data class ResolvedDebtRepaymentRelationship(
    override val amountMinor: Long,
    val liability: FinancialAccountReference,
    val fundingAccount: FinancialAccountReference?,
    override val feeMinor: Long,
    val completion: DebtCompletion,
    val outstandingAfterMinor: Long?,
    val availableCreditAfterMinor: Long?,
    val walletBalanceAfterMinor: Long?,
    override val confidence: InterpretationConfidence,
    override val evidence: List<FieldEvidence>
) : ResolvedFinancialRelationship

data class ResolvedFinancialMessage(
    val transactionCode: TextValueCandidate?,
    val occurredAt: TextValueCandidate?,
    val balances: List<BalanceObservationFact>,
    val relationship: ResolvedFinancialRelationship?
)

object FinancialRelationshipResolver {
    fun resolve(
        message: NormalizedFinancialMessage,
        candidates: FinancialMessageCandidates
    ): ResolvedFinancialMessage {
        val balances = candidates.balances
            .mapNotNull { candidate ->
                resolveBalance(
                    candidate = candidate,
                    actions = candidates.actions,
                    message = message
                )
            }
            .distinctBy {
                it.account.entityKey to
                    it.balanceMinor
            }

        val observedAccount =
            FinancialProviderRegistry
                .resolveObservedAccount(
                    title = message.title,
                    balances = balances
                )

        val debtRelationship =
            resolveDebt(
                candidates = candidates,
                balances = balances,
                message = message
            )
        val reversalRelationship =
            resolveReversal(
                candidate = candidates.reversal,
                observedAccount = observedAccount
            )
        val cashRelationship =
            resolveCashMovement(
                candidate =
                    candidates.cashMovements
                        .firstOrNull(),
                fee = candidates.fee,
                message = message
            )

        val prioritized = candidates.actions
            .sortedBy(::priority)

        val knownRelationship =
            debtRelationship
                ?: reversalRelationship
                ?: cashRelationship
                ?: prioritized.firstNotNullOfOrNull { action ->
                    resolveAction(
                        action = action,
                        observedAccount = observedAccount,
                        message = message,
                        fee = candidates.fee,
                        balances = balances
                    )
                }

        val relationship =
            knownRelationship
                ?: resolveStandaloneFee(
                    candidate =
                        candidates.standaloneFee,
                    candidates =
                        candidates,
                    observedAccount =
                        observedAccount,
                    message =
                        message
                )
                ?: resolveExplicitAccountDebit(
                    candidate =
                        candidates.accountDebit,
                    observedAccount =
                        observedAccount,
                    message = message,
                    fee = candidates.fee
                )
                ?: resolveExplicitAccountCredit(
                    candidate =
                        candidates.accountCredit,
                    observedAccount =
                        observedAccount,
                    message = message,
                    fee = candidates.fee
                )
                ?: resolveUnresolvedMovement(
                    candidates = candidates,
                    observedAccount = observedAccount
                )

        return ResolvedFinancialMessage(
            transactionCode = candidates.transactionCode,
            occurredAt = candidates.occurredAt,
            balances = balances,
            relationship = relationship
        )
    }

    private fun resolveExplicitAccountDebit(
        candidate: AccountDebitCandidate?,
        observedAccount:
            FinancialAccountReference?,
        message: NormalizedFinancialMessage,
        fee: FeeCandidate?
    ): ResolvedFinancialRelationship? {
        candidate ?: return null

        val source =
            observedAccount ?:
                FinancialProviderRegistry
                    .resolveOwnedMessageSourceAccount(
                        title = message.title,
                        bankLike = true
                    )
                ?: return null

        if (
            source.ownershipHint !=
            AccountOwnershipHint.USER_OWNED
        ) {
            return null
        }

        return ResolvedUnresolvedMovementRelationship(
            amountMinor =
                candidate.amountMinor,
            observedAccount = source,
            feeMinor =
                fee?.amountMinor ?: 0L,
            directionHint =
                FinancialMovementDirectionHint
                    .OUTGOING,
            confidence =
                InterpretationConfidence.MEDIUM,
            evidence = buildList {
                add(
                    evidence(
                        field =
                            FinancialField.AMOUNT,
                        origin =
                            EvidenceOrigin.MESSAGE_TEXT,
                        ruleId =
                            candidate.ruleId +
                                ".amount",
                        span =
                            candidate.amountSpan,
                        confidence =
                            InterpretationConfidence.MEDIUM
                    )
                )
                add(
                    evidence(
                        field =
                            FinancialField.SOURCE_ACCOUNT,
                        origin =
                            EvidenceOrigin.PROVIDER_PROFILE,
                        ruleId =
                            candidate.ruleId +
                                ".observed_account",
                        span = null,
                        confidence =
                            InterpretationConfidence.MEDIUM
                    )
                )
                if (
                    !candidate
                        .accountReference
                        .isNullOrBlank()
                ) {
                    add(
                        evidence(
                            field =
                                FinancialField
                                    .ACCOUNT_REFERENCE,
                            origin =
                                EvidenceOrigin.MESSAGE_TEXT,
                            ruleId =
                                candidate.ruleId +
                                    ".account_reference",
                            span =
                                candidate
                                    .accountReferenceSpan,
                            confidence =
                                InterpretationConfidence.MEDIUM
                        )
                    )
                }
                fee?.let {
                    add(
                        evidence(
                            field =
                                FinancialField.FEE,
                            origin =
                                EvidenceOrigin.MESSAGE_TEXT,
                            ruleId = it.ruleId,
                            span =
                                it.amountSpan,
                            confidence =
                                InterpretationConfidence.HIGH
                        )
                    )
                }
            }
        )
    }

    private fun resolveExplicitAccountCredit(
        candidate: AccountCreditCandidate?,
        observedAccount:
            FinancialAccountReference?,
        message: NormalizedFinancialMessage,
        fee: FeeCandidate?
    ): ResolvedFinancialRelationship? {
        candidate ?: return null

        val destination =
            observedAccount ?:
                FinancialProviderRegistry
                    .resolveOwnedMessageSourceAccount(
                        title = message.title,
                        bankLike = true
                    )
                ?: return null

        if (
            destination.ownershipHint !=
            AccountOwnershipHint.USER_OWNED
        ) {
            return null
        }

        return ResolvedUnresolvedMovementRelationship(
            amountMinor =
                candidate.amountMinor,
            observedAccount =
                destination,
            feeMinor =
                fee?.amountMinor ?: 0L,
            directionHint =
                FinancialMovementDirectionHint
                    .INCOMING,
            confidence =
                InterpretationConfidence.MEDIUM,
            evidence = buildList {
                add(
                    evidence(
                        field =
                            FinancialField.AMOUNT,
                        origin =
                            EvidenceOrigin.MESSAGE_TEXT,
                        ruleId =
                            candidate.ruleId +
                                ".amount",
                        span =
                            candidate.amountSpan,
                        confidence =
                            InterpretationConfidence.MEDIUM
                    )
                )
                add(
                    evidence(
                        field =
                            FinancialField
                                .DESTINATION_ACCOUNT,
                        origin =
                            EvidenceOrigin.PROVIDER_PROFILE,
                        ruleId =
                            candidate.ruleId +
                                ".observed_account",
                        span = null,
                        confidence =
                            InterpretationConfidence.MEDIUM
                    )
                )
                if (
                    !candidate
                        .accountReference
                        .isNullOrBlank()
                ) {
                    add(
                        evidence(
                            field =
                                FinancialField
                                    .ACCOUNT_REFERENCE,
                            origin =
                                EvidenceOrigin.MESSAGE_TEXT,
                            ruleId =
                                candidate.ruleId +
                                    ".account_reference",
                            span =
                                candidate
                                    .accountReferenceSpan,
                            confidence =
                                InterpretationConfidence.MEDIUM
                        )
                    )
                }
                fee?.let {
                    add(
                        evidence(
                            field =
                                FinancialField.FEE,
                            origin =
                                EvidenceOrigin.MESSAGE_TEXT,
                            ruleId = it.ruleId,
                            span =
                                it.amountSpan,
                            confidence =
                                InterpretationConfidence.HIGH
                        )
                    )
                }
            }
        )
    }

    private fun resolveStandaloneFee(
        candidate: FeeCandidate?,
        candidates:
            FinancialMessageCandidates,
        observedAccount:
            FinancialAccountReference?,
        message:
            NormalizedFinancialMessage
    ): ResolvedFinancialRelationship? {
        candidate ?: return null

        // A fee-only posting must not steal an amount from another
        // movement that the parser has not yet explained.
        if (
            FinancialAmountRoleResolver
                .unexplainedMoney(
                    candidates
                )
                .isNotEmpty()
        ) {
            return null
        }

        val chargedTo =
            observedAccount
                ?: FinancialProviderRegistry
                    .resolveOwnedMessageSourceAccount(
                        title =
                            message.title,
                        bankLike = true
                    )
                ?: return null

        if (
            chargedTo.ownershipHint !=
            AccountOwnershipHint.USER_OWNED
        ) {
            return null
        }

        return ResolvedFeeRelationship(
            amountMinor =
                candidate.amountMinor,
            chargedTo =
                chargedTo,
            confidence =
                InterpretationConfidence.HIGH,
            evidence = listOf(
                evidence(
                    field =
                        FinancialField.FEE,
                    origin =
                        EvidenceOrigin.MESSAGE_TEXT,
                    ruleId =
                        candidate.ruleId,
                    span =
                        candidate.amountSpan,
                    confidence =
                        InterpretationConfidence.HIGH
                ),
                evidence(
                    field =
                        FinancialField.SOURCE_ACCOUNT,
                    origin =
                        EvidenceOrigin.PROVIDER_PROFILE,
                    ruleId =
                        candidate.ruleId +
                            ".charged_to",
                    span = null,
                    confidence =
                        InterpretationConfidence.MEDIUM
                )
            )
        )
    }

    private fun resolveUnresolvedMovement(
        candidates: FinancialMessageCandidates,
        observedAccount: FinancialAccountReference?
    ): ResolvedFinancialRelationship? {
        // A transaction reference is our minimum safety signal:
        // do not turn arbitrary currency text into a ledger row.
        if (candidates.transactionCode == null) {
            return null
        }

        val unexplained =
            FinancialAmountRoleResolver
                .unexplainedMoney(candidates)

        if (unexplained.size != 1) {
            return null
        }

        val amount = unexplained.single()
        val fee = candidates.fee?.amountMinor ?: 0L

        return ResolvedUnresolvedMovementRelationship(
            amountMinor = amount.amountMinor,
            observedAccount = observedAccount,
            feeMinor = fee,
            confidence = InterpretationConfidence.LOW,
            evidence = buildList {
                add(
                    evidence(
                        field = FinancialField.AMOUNT,
                        origin = EvidenceOrigin.MESSAGE_TEXT,
                        ruleId =
                            "unresolved.unique_amount",
                        span = amount.span,
                        confidence =
                            InterpretationConfidence.LOW
                    )
                )
                if (observedAccount != null) {
                    add(
                        evidence(
                            field = FinancialField.ACCOUNT,
                            origin =
                                EvidenceOrigin.PROVIDER_PROFILE,
                            ruleId =
                                "unresolved.observed_account",
                            span = null,
                            confidence =
                                InterpretationConfidence.LOW
                        )
                    )
                }
                candidates.fee?.let {
                    add(
                        evidence(
                            field = FinancialField.FEE,
                            origin =
                                EvidenceOrigin.MESSAGE_TEXT,
                            ruleId = it.ruleId,
                            span = it.amountSpan,
                            confidence =
                                InterpretationConfidence.HIGH
                        )
                    )
                }
            }
        )
    }

    private fun resolveBalance(
        candidate: BalanceCandidate,
        actions: List<FinancialActionCandidate>,
        message: NormalizedFinancialMessage
    ): BalanceObservationFact? {
        if (
            FinancialProviderRegistry
                .looksLikeNonFinancialBalanceLabel(
                    candidate.rawAccountLabel
                )
        ) {
            return null
        }

        val direct =
            if (
                candidate.ruleId ==
                    "balance.message_source_available"
            ) {
                FinancialProviderRegistry
                    .resolveOwnedMessageSourceAccount(
                        title = message.title,
                        bankLike = true
                    )
                    ?: FinancialProviderRegistry
                        .resolveAccount(
                            candidate.rawAccountLabel
                        )
            } else {
                FinancialProviderRegistry
                    .resolveAccount(
                        candidate.rawAccountLabel
                    )
            }
        val contextual =
            if (direct.providerKey != null) {
                null
            } else {
                actions.asSequence()
                    .filter {
                        it.kind ==
                            FinancialActionCandidateKind
                                .TRANSFER_FROM_ACCOUNT ||
                            it.kind ==
                            FinancialActionCandidateKind
                                .TRANSFER_TO_ACCOUNT
                    }
                    .map { it.partyLabel }
                    .filter {
                        labelsReferToSameAccount(
                            candidate.rawAccountLabel,
                            it
                        )
                    }
                    .maxByOrNull { it.length }
                    ?.let(
                        FinancialProviderRegistry::
                            resolveAccount
                    )
            }
        val account = contextual ?: direct

        return BalanceObservationFact(
            account = account,
            balanceMinor = candidate.amountMinor,
            confidence = InterpretationConfidence.HIGH,
            evidence = listOf(
                evidence(
                    field = FinancialField.ACCOUNT,
                    origin = EvidenceOrigin.MESSAGE_TEXT,
                    ruleId =
                        candidate.ruleId +
                            ".account",
                    span = candidate.accountSpan,
                    confidence =
                        InterpretationConfidence.HIGH
                ),
                evidence(
                    field = FinancialField.BALANCE,
                    origin = EvidenceOrigin.MESSAGE_TEXT,
                    ruleId =
                        candidate.ruleId +
                            ".amount",
                    span = candidate.amountSpan,
                    confidence =
                        InterpretationConfidence.HIGH
                )
            )
        )
    }

    private fun labelsReferToSameAccount(
        first: String,
        second: String
    ): Boolean {
        val left = normalizeAccountWords(first)
        val right = normalizeAccountWords(second)
        if (left.isBlank() || right.isBlank()) {
            return false
        }
        if (left == right) {
            return true
        }

        val shorter =
            if (left.length <= right.length) {
                left
            } else {
                right
            }
        val longer =
            if (left.length > right.length) {
                left
            } else {
                right
            }
        val meaningfulWords =
            shorter.split(" ")
                .filter { it.isNotBlank() }

        return meaningfulWords.size >= 2 &&
            longer.endsWith(" $shorter")
    }

    private fun normalizeAccountWords(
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
            .removeSuffix(" ACCOUNT")
            .removeSuffix(" WALLET")
            .trim()

    private fun resolveCashMovement(
        candidate: CashMovementCandidate?,
        fee: FeeCandidate?,
        message:
            NormalizedFinancialMessage
    ): ResolvedFinancialRelationship? {
        candidate ?: return null
        val directAccount =
            FinancialProviderRegistry.resolveAccount(
                candidate.accountLabel
            )
        val account =
            if (
                candidate.ruleId in
                setOf(
                    "cash.atm_withdrawal",
                    "cash.bank_deposit"
                )
            ) {
                FinancialProviderRegistry
                    .resolveOwnedMessageSourceAccount(
                        title = message.title,
                        bankLike = true
                    )
                    ?: directAccount
            } else {
                directAccount
            }
        val cash =
            FinancialProviderRegistry.cashAccount()
        val confidence =
            if (
                account.ownershipHint ==
                    AccountOwnershipHint.USER_OWNED
            ) {
                InterpretationConfidence.HIGH
            } else {
                InterpretationConfidence.MEDIUM
            }

        val evidence = buildList {
            add(
                evidence(
                    field = FinancialField.AMOUNT,
                    origin = EvidenceOrigin.MESSAGE_TEXT,
                    ruleId =
                        candidate.ruleId + ".amount",
                    span = candidate.amountSpan,
                    confidence = confidence
                )
            )
            add(
                evidence(
                    field =
                        if (
                            candidate.kind ==
                                CashMovementCandidateKind.WITHDRAWAL
                        ) {
                            FinancialField.SOURCE_ACCOUNT
                        } else {
                            FinancialField.DESTINATION_ACCOUNT
                        },
                    origin = EvidenceOrigin.MESSAGE_TEXT,
                    ruleId =
                        candidate.ruleId + ".account",
                    span = candidate.accountSpan,
                    confidence = confidence
                )
            )
            add(
                evidence(
                    field =
                        if (
                            candidate.kind ==
                                CashMovementCandidateKind.WITHDRAWAL
                        ) {
                            FinancialField.DESTINATION_ACCOUNT
                        } else {
                            FinancialField.SOURCE_ACCOUNT
                        },
                    origin =
                        EvidenceOrigin.FINANCIAL_GRAMMAR,
                    ruleId =
                        candidate.ruleId + ".cash",
                    span = null,
                    confidence = confidence
                )
            )
            candidate.counterpartySpan?.let {
                add(
                    evidence(
                        field =
                            FinancialField.COUNTERPARTY,
                        origin =
                            EvidenceOrigin.MESSAGE_TEXT,
                        ruleId =
                            candidate.ruleId +
                                ".counterparty",
                        span = it,
                        confidence = confidence
                    )
                )
            }
            fee?.let {
                add(
                    evidence(
                        field = FinancialField.FEE,
                        origin =
                            EvidenceOrigin.MESSAGE_TEXT,
                        ruleId = it.ruleId,
                        span = it.amountSpan,
                        confidence =
                            InterpretationConfidence.HIGH
                    )
                )
            }
        }

        return when (candidate.kind) {
            CashMovementCandidateKind.WITHDRAWAL ->
                ResolvedCashWithdrawalRelationship(
                    amountMinor = candidate.amountMinor,
                    source = account,
                    cashDestination = cash,
                    counterparty =
                        candidate.counterpartyLabel,
                    feeMinor = fee?.amountMinor ?: 0L,
                    confidence = confidence,
                    evidence = evidence
                )
            CashMovementCandidateKind.DEPOSIT ->
                ResolvedCashDepositRelationship(
                    amountMinor = candidate.amountMinor,
                    cashSource = cash,
                    destination = account,
                    counterparty =
                        candidate.counterpartyLabel,
                    feeMinor = fee?.amountMinor ?: 0L,
                    confidence = confidence,
                    evidence = evidence
                )
        }
    }

    private fun resolveReversal(
        candidate: ReversalCandidate?,
        observedAccount: FinancialAccountReference?
    ): ResolvedFinancialRelationship? {
        candidate ?: return null
        val confidence =
            if (observedAccount != null) {
                InterpretationConfidence.HIGH
            } else {
                InterpretationConfidence.MEDIUM
            }

        return ResolvedReversalRelationship(
            amountMinor = candidate.amountMinor,
            referencedTransactionCode =
                candidate.referencedTransactionCode,
            observedAccount = observedAccount,
            confidence = confidence,
            evidence = buildList {
                add(
                    evidence(
                        field = FinancialField.AMOUNT,
                        origin = EvidenceOrigin.MESSAGE_TEXT,
                        ruleId =
                            candidate.ruleId + ".amount",
                        span = candidate.amountSpan,
                        confidence = confidence
                    )
                )
                add(
                    evidence(
                        field =
                            FinancialField
                                .RELATED_TRANSACTION_CODE,
                        origin = EvidenceOrigin.MESSAGE_TEXT,
                        ruleId =
                            candidate.ruleId +
                                ".referenced_transaction",
                        span =
                            candidate.referencedCodeSpan,
                        confidence = confidence
                    )
                )
                if (observedAccount != null) {
                    add(
                        evidence(
                            field = FinancialField.ACCOUNT,
                            origin =
                                EvidenceOrigin.PROVIDER_PROFILE,
                            ruleId =
                                candidate.ruleId +
                                    ".observed_account",
                            span = null,
                            confidence = confidence
                        )
                    )
                }
            }
        )
    }

    private fun resolveDebt(
        candidates: FinancialMessageCandidates,
        balances: List<BalanceObservationFact>,
        message: NormalizedFinancialMessage
    ): ResolvedFinancialRelationship? {
        candidates.debt.repayment?.let { repayment ->
            val liability =
                resolveLiability(
                    rawLabel =
                        repayment.liabilityLabel,
                    message = message
                )
            val funding =
                repayment.fundingAccountLabel
                    ?.let(
                        FinancialProviderRegistry::
                            resolveAccount
                    )
            val walletBalance =
                funding?.let { fundingAccount ->
                    balances.firstOrNull {
                        it.account.entityKey ==
                            fundingAccount.entityKey
                    }?.balanceMinor
                }

            val evidence = buildList {
                add(
                    evidence(
                        field = FinancialField.AMOUNT,
                        origin = EvidenceOrigin.MESSAGE_TEXT,
                        ruleId =
                            repayment.ruleId + ".amount",
                        span = repayment.amountSpan,
                        confidence =
                            InterpretationConfidence.HIGH
                    )
                )
                if (funding != null) {
                    add(
                        evidence(
                            field =
                                FinancialField.SOURCE_ACCOUNT,
                            origin =
                                EvidenceOrigin.MESSAGE_TEXT,
                            ruleId =
                                repayment.ruleId +
                                    ".funding_account",
                            span =
                                repayment.fundingAccountSpan,
                            confidence =
                                InterpretationConfidence.HIGH
                        )
                    )
                }
                add(
                    evidence(
                        field = FinancialField.LIABILITY,
                        origin =
                            EvidenceOrigin.MESSAGE_TEXT,
                        ruleId =
                            repayment.ruleId +
                                ".liability",
                        span = repayment.liabilitySpan,
                        confidence =
                            InterpretationConfidence.HIGH
                    )
                )
                add(
                    evidence(
                        field =
                            FinancialField.COMPLETION,
                        origin =
                            EvidenceOrigin.MESSAGE_TEXT,
                        ruleId =
                            repayment.ruleId +
                                ".completion",
                        span = null,
                        confidence =
                            InterpretationConfidence.HIGH
                    )
                )
                repayment.outstandingSpan?.let {
                    add(
                        evidence(
                            field =
                                FinancialField
                                    .OUTSTANDING_BALANCE,
                            origin =
                                EvidenceOrigin.MESSAGE_TEXT,
                            ruleId =
                                repayment.ruleId +
                                    ".outstanding",
                            span = it,
                            confidence =
                                InterpretationConfidence.HIGH
                        )
                    )
                }
                repayment.availableCreditSpan?.let {
                    add(
                        evidence(
                            field =
                                FinancialField
                                    .AVAILABLE_CREDIT,
                            origin =
                                EvidenceOrigin.MESSAGE_TEXT,
                            ruleId =
                                repayment.ruleId +
                                    ".available_credit",
                            span = it,
                            confidence =
                                InterpretationConfidence.HIGH
                        )
                    )
                }
            }

            return ResolvedDebtRepaymentRelationship(
                amountMinor =
                    repayment.amountMinor,
                liability = liability,
                fundingAccount = funding,
                feeMinor = 0L,
                completion =
                    repayment.completion,
                outstandingAfterMinor =
                    repayment.outstandingAfterMinor
                        ?: if (
                            repayment.completion ==
                                DebtCompletion.FULL
                        ) {
                            0L
                        } else {
                            null
                        },
                availableCreditAfterMinor =
                    repayment
                        .availableCreditAfterMinor,
                walletBalanceAfterMinor =
                    walletBalance,
                confidence =
                    InterpretationConfidence.HIGH,
                evidence = evidence
            )
        }

        candidates.debt.drawdown?.let { drawdown ->
            val liability =
                resolveLiability(
                    rawLabel =
                        drawdown.liabilityLabel,
                    message = message
                )
            val proceedsAccount =
                drawdown.proceedsAccountLabel
                    ?.let(
                        FinancialProviderRegistry::
                            resolveAccount
                    )
            val fee =
                candidates.fee?.amountMinor
                    ?: 0L

            val evidence = buildList {
                add(
                    evidence(
                        field = FinancialField.AMOUNT,
                        origin =
                            EvidenceOrigin.MESSAGE_TEXT,
                        ruleId =
                            drawdown.ruleId + ".amount",
                        span = drawdown.amountSpan,
                        confidence =
                            InterpretationConfidence.HIGH
                    )
                )
                add(
                    evidence(
                        field = FinancialField.LIABILITY,
                        origin =
                            EvidenceOrigin.MESSAGE_TEXT,
                        ruleId =
                            drawdown.ruleId +
                                ".liability",
                        span = drawdown.liabilitySpan,
                        confidence =
                            InterpretationConfidence.HIGH
                    )
                )
                if (
                    proceedsAccount != null &&
                    drawdown.proceedsAccountSpan != null
                ) {
                    add(
                        evidence(
                            field =
                                FinancialField.DESTINATION_ACCOUNT,
                            origin =
                                EvidenceOrigin.MESSAGE_TEXT,
                            ruleId =
                                drawdown.ruleId +
                                    ".proceeds_account",
                            span =
                                drawdown.proceedsAccountSpan,
                            confidence =
                                InterpretationConfidence.HIGH
                        )
                    )
                }
                drawdown.outstandingSpan?.let {
                    add(
                        evidence(
                            field =
                                FinancialField
                                    .OUTSTANDING_BALANCE,
                            origin =
                                EvidenceOrigin.MESSAGE_TEXT,
                            ruleId =
                                drawdown.ruleId +
                                    ".outstanding",
                            span = it,
                            confidence =
                                InterpretationConfidence.HIGH
                        )
                    )
                }
                drawdown.availableCreditSpan?.let {
                    add(
                        evidence(
                            field =
                                FinancialField
                                    .AVAILABLE_CREDIT,
                            origin =
                                EvidenceOrigin.MESSAGE_TEXT,
                            ruleId =
                                drawdown.ruleId +
                                    ".available_credit",
                            span = it,
                            confidence =
                                InterpretationConfidence.HIGH
                        )
                    )
                }
                candidates.fee?.let {
                    add(
                        evidence(
                            field = FinancialField.FEE,
                            origin =
                                EvidenceOrigin.MESSAGE_TEXT,
                            ruleId = it.ruleId,
                            span = it.amountSpan,
                            confidence =
                                InterpretationConfidence.HIGH
                        )
                    )
                }
            }

            return ResolvedDebtDrawdownRelationship(
                amountMinor =
                    drawdown.amountMinor,
                liability = liability,
                proceedsAccount =
                    proceedsAccount,
                amountIsNetProceeds =
                    drawdown.amountIsNetProceeds,
                feeMinor = fee,
                outstandingAfterMinor =
                    drawdown
                        .outstandingAfterMinor,
                availableCreditAfterMinor =
                    drawdown
                        .availableCreditAfterMinor,
                confidence =
                    InterpretationConfidence.HIGH,
                evidence = evidence
            )
        }

        return null
    }

    private fun resolveLiability(
        rawLabel: String,
        message: NormalizedFinancialMessage
    ): FinancialAccountReference =
        FinancialProviderRegistry
            .resolveLiabilityInContext(
                rawLabel = rawLabel,
                title = message.title,
                body = message.body
            )

    private fun resolveAction(
        action: FinancialActionCandidate,
        observedAccount: FinancialAccountReference?,
        message: NormalizedFinancialMessage,
        fee: FeeCandidate?,
        balances: List<BalanceObservationFact>
    ): ResolvedFinancialRelationship? {
        val bankLikeSource =
            BANK_SOURCE_LANGUAGE_REGEX
                .containsMatchIn(message.body)
        val ownedMessageSource =
            observedAccount ?:
                FinancialProviderRegistry
                    .resolveOwnedMessageSourceAccount(
                        title = message.title,
                        bankLike = bankLikeSource
                    )

        return when (action.kind) {
            FinancialActionCandidateKind
                .TRANSFER_FROM_ACCOUNT ->
                resolveTransferFrom(
                    action = action,
                    observedAccount =
                        ownedMessageSource,
                    message = message,
                    fee = fee,
                    balances = balances
                )
            FinancialActionCandidateKind
                .TRANSFER_TO_ACCOUNT,
            FinancialActionCandidateKind
                .TRANSACTION_CREDITED_TO ->
                resolveTransferTo(
                    action = action,
                    observedAccount =
                        ownedMessageSource,
                    message = message,
                    fee = fee
                )
            FinancialActionCandidateKind
                .PAYMENT_SENT_TO ->
                resolvePayment(
                    action,
                    ownedMessageSource,
                    fee,
                    PaymentRouteHint.PERSON_TO_PERSON
                )
            FinancialActionCandidateKind
                .PAYMENT_PAID_TO ->
                resolvePayment(
                    action,
                    ownedMessageSource,
                    fee,
                    if (
                        action.accountReference
                            .isNullOrBlank()
                    ) {
                        PaymentRouteHint.MERCHANT
                    } else {
                        PaymentRouteHint.BILL
                    }
                )
            FinancialActionCandidateKind
                .ACCOUNT_DEBIT_TO ->
                resolvePayment(
                    action,
                    ownedMessageSource,
                    fee,
                    PaymentRouteHint.PERSON_TO_PERSON
                )
            FinancialActionCandidateKind
                .AIRTIME_PURCHASE ->
                resolvePayment(
                    action,
                    ownedMessageSource,
                    fee,
                    PaymentRouteHint.AIRTIME
                )
            FinancialActionCandidateKind
                .RECEIPT_FROM,
            FinancialActionCandidateKind
                .RECEIPT_CREDITED_FROM ->
                resolveReceipt(
                    action,
                    ownedMessageSource,
                    fee
                )
        }
    }

    private fun resolveTransferFrom(
        action: FinancialActionCandidate,
        observedAccount: FinancialAccountReference?,
        message: NormalizedFinancialMessage,
        fee: FeeCandidate?,
        balances: List<BalanceObservationFact>
    ): ResolvedFinancialRelationship? {
        val source =
            FinancialProviderRegistry
                .resolveAccountInContext(
                    rawLabel =
                        action.partyLabel,
                    title = message.title,
                    body = message.body
                )
        val destination =
            when {
                observedAccount != null &&
                    observedAccount.entityKey !=
                        source.entityKey ->
                    observedAccount

                else ->
                    balances
                        .map {
                            it.account
                        }
                        .distinctBy {
                            it.entityKey
                        }
                        .filter {
                            it.entityKey !=
                                source.entityKey &&
                                it.nature ==
                                    FinancialAccountNature.ASSET
                        }
                        .singleOrNull()
            }
                ?: return null
        if (
            !isLikelyFinancialAccount(
                source,
                action
            )
        ) {
            return resolveReceipt(
                action = action,
                observedAccount = destination,
                fee = fee
            )
        }
        // Note: unlike resolveTransferTo below, this does not additionally
        // gate on source.ownershipHint. An unconfirmed source here is money
        // arriving into the message's own known/observed account either way
        // (see FinancialMessageInterpreterTest.
        // unknownInstitutionIsUnderstoodWithoutPretendingOwnership), so
        // accountRelationshipConfidence already downgrades it to MEDIUM
        // instead of guessing a confident classification.
        val confidence =
            accountRelationshipConfidence(
                source,
                destination
            )
        return ResolvedTransferRelationship(
            amountMinor = action.amountMinor,
            source = source,
            destination = destination,
            feeMinor = fee?.amountMinor ?: 0L,
            confidence = confidence,
            evidence = relationshipEvidence(
                action = action,
                accountField = FinancialField.SOURCE_ACCOUNT,
                confidence = confidence,
                observedField = FinancialField.DESTINATION_ACCOUNT,
                fee = fee
            )
        )
    }

    private fun resolveTransferTo(
        action: FinancialActionCandidate,
        observedAccount: FinancialAccountReference?,
        message: NormalizedFinancialMessage,
        fee: FeeCandidate?
    ): ResolvedFinancialRelationship? {
        val source =
            observedAccount ?: return null
        val destination =
            FinancialProviderRegistry
                .resolveAccountInContext(
                    rawLabel =
                        action.partyLabel,
                    title = message.title,
                    body = message.body
                )
        if (source.entityKey == destination.entityKey) {
            return null
        }
        if (
            !isLikelyFinancialAccount(
                destination,
                action
            )
        ) {
            return resolvePayment(
                action = action,
                observedAccount = source,
                fee = fee,
                routeHint =
                    PaymentRouteHint.PERSON_TO_PERSON
            )
        }
        unresolvedOwnershipFallback(
            candidateAccount = destination,
            observedAccount = source,
            action = action,
            fee = fee,
            directionHint = FinancialMovementDirectionHint.OUTGOING,
            accountField = FinancialField.DESTINATION_ACCOUNT,
            observedField = FinancialField.SOURCE_ACCOUNT
        )?.let { return it }
        val confidence =
            accountRelationshipConfidence(
                source,
                destination
            )
        return ResolvedTransferRelationship(
            amountMinor = action.amountMinor,
            source = source,
            destination = destination,
            feeMinor = fee?.amountMinor ?: 0L,
            confidence = confidence,
            evidence = relationshipEvidence(
                action = action,
                accountField =
                    FinancialField.DESTINATION_ACCOUNT,
                confidence = confidence,
                observedField =
                    FinancialField.SOURCE_ACCOUNT,
                fee = fee
            ),
            recipientPhone = action.partyPhone,
            recipientName = action.recipientName
        )
    }

    private fun resolvePayment(
        action: FinancialActionCandidate,
        observedAccount: FinancialAccountReference?,
        fee: FeeCandidate?,
        routeHint: PaymentRouteHint
    ): ResolvedFinancialRelationship? {
        val source = observedAccount ?: return null
        return ResolvedPaymentRelationship(
            amountMinor = action.amountMinor,
            source = source,
            counterparty = action.partyLabel,
            counterpartyPhone = action.partyPhone,
            routeHint = routeHint,
            accountReference =
                action.accountReference,
            feeMinor = fee?.amountMinor ?: 0L,
            confidence = InterpretationConfidence.HIGH,
            evidence = counterpartyEvidence(
                action = action,
                observedField =
                    FinancialField.SOURCE_ACCOUNT,
                fee = fee
            )
        )
    }

    private fun resolveReceipt(
        action: FinancialActionCandidate,
        observedAccount: FinancialAccountReference?,
        fee: FeeCandidate?
    ): ResolvedFinancialRelationship? {
        val destination = observedAccount ?: return null

        // Explicit "from X account" is an account transfer, not
        // a generic receipt. Transfer candidates have higher
        // priority, so this guard protects unusual overlaps too.
        if (
            action.partyLabel.trim()
                .endsWith(
                    " account",
                    ignoreCase = true
                )
        ) {
            return null
        }

        val confidence =
            if (
                destination.ownershipHint ==
                    AccountOwnershipHint.USER_OWNED
            ) {
                InterpretationConfidence.HIGH
            } else {
                InterpretationConfidence.MEDIUM
            }

        return ResolvedReceiptRelationship(
            amountMinor = action.amountMinor,
            destination = destination,
            counterparty = action.partyLabel,
            counterpartyPhone = action.partyPhone,
            feeMinor = fee?.amountMinor ?: 0L,
            confidence = confidence,
            evidence = counterpartyEvidence(
                action = action,
                observedField =
                    FinancialField.DESTINATION_ACCOUNT,
                fee = fee,
                confidence = confidence
            )
        )
    }

    private fun relationshipEvidence(
        action: FinancialActionCandidate,
        accountField: FinancialField,
        confidence: InterpretationConfidence,
        observedField: FinancialField,
        fee: FeeCandidate?
    ): List<FieldEvidence> =
        buildList {
            add(
                evidence(
                    field = FinancialField.AMOUNT,
                    origin = EvidenceOrigin.MESSAGE_TEXT,
                    ruleId =
                        action.ruleId + ".amount",
                    span = action.amountSpan,
                    confidence = confidence
                )
            )
            add(
                evidence(
                    field = accountField,
                    origin = EvidenceOrigin.MESSAGE_TEXT,
                    ruleId =
                        action.ruleId + ".account",
                    span = action.partySpan,
                    confidence = confidence
                )
            )
            add(
                evidence(
                    field = observedField,
                    origin =
                        EvidenceOrigin.PROVIDER_PROFILE,
                    ruleId =
                        action.ruleId +
                            ".observed_wallet",
                    span = null,
                    confidence = confidence
                )
            )
            fee?.let {
                add(
                    evidence(
                        field = FinancialField.FEE,
                        origin =
                            EvidenceOrigin.MESSAGE_TEXT,
                        ruleId = it.ruleId,
                        span = it.amountSpan,
                        confidence =
                            InterpretationConfidence.HIGH
                    )
                )
            }
        }

    private fun counterpartyEvidence(
        action: FinancialActionCandidate,
        observedField: FinancialField,
        fee: FeeCandidate?,
        confidence: InterpretationConfidence =
            InterpretationConfidence.HIGH
    ): List<FieldEvidence> =
        buildList {
            add(
                evidence(
                    field = FinancialField.AMOUNT,
                    origin = EvidenceOrigin.MESSAGE_TEXT,
                    ruleId =
                        action.ruleId + ".amount",
                    span = action.amountSpan,
                    confidence = confidence
                )
            )
            add(
                evidence(
                    field = FinancialField.COUNTERPARTY,
                    origin = EvidenceOrigin.MESSAGE_TEXT,
                    ruleId =
                        action.ruleId +
                            ".counterparty",
                    span = action.partySpan,
                    confidence = confidence
                )
            )
            add(
                evidence(
                    field = observedField,
                    origin =
                        EvidenceOrigin.PROVIDER_PROFILE,
                    ruleId =
                        action.ruleId +
                            ".observed_wallet",
                    span = null,
                    confidence = confidence
                )
            )
            if (
                !action.accountReference.isNullOrBlank()
            ) {
                add(
                    evidence(
                        field =
                            FinancialField.ACCOUNT_REFERENCE,
                        origin =
                            EvidenceOrigin.MESSAGE_TEXT,
                        ruleId =
                            action.ruleId +
                                ".account_reference",
                        span =
                            action.accountReferenceSpan,
                        confidence =
                            InterpretationConfidence.HIGH
                    )
                )
            }
            fee?.let {
                add(
                    evidence(
                        field = FinancialField.FEE,
                        origin =
                            EvidenceOrigin.MESSAGE_TEXT,
                        ruleId = it.ruleId,
                        span = it.amountSpan,
                        confidence =
                            InterpretationConfidence.HIGH
                    )
                )
            }
        }

    private fun isLikelyFinancialAccount(
        reference: FinancialAccountReference,
        action: FinancialActionCandidate
    ): Boolean =
        action.ruleId.endsWith(
            ".explicit_account"
        ) ||
            reference.providerKey != null ||
            reference.accountTypeHint != AccountType.OTHER ||
            ACCOUNT_LABEL_HINT_REGEX
                .containsMatchIn(action.partyLabel)

    private fun accountRelationshipConfidence(
        source: FinancialAccountReference,
        destination: FinancialAccountReference
    ): InterpretationConfidence =
        if (
            source.ownershipHint ==
                AccountOwnershipHint.USER_OWNED &&
            destination.ownershipHint ==
                AccountOwnershipHint.USER_OWNED
        ) {
            InterpretationConfidence.HIGH
        } else {
            InterpretationConfidence.MEDIUM
        }

    /**
     * Wording that merely *looks* account-shaped ("...transferred to
     * account X") is not proof that X is an account the user owns. Used by
     * [resolveTransferTo]: when money is *leaving* the user's known account
     * for an unconfirmed destination, treating that as a neutral TRANSFER
     * (or silently as a confident PAYMENT) would guess at evidence that is
     * still ambiguous, which AGENTS.md forbids — a real third-party expense
     * must not be hidden this way. Returns the existing uncertain/unresolved-
     * movement relationship when ownership of [candidateAccount] is not
     * confirmed, or null when the caller should proceed with its normal
     * TRANSFER path. The unresolved relationship still carries
     * [candidateAccount] itself: the registry only knows static,
     * provider-level ownership, so the ingestion layer — which also has
     * the user's own persisted confirmations — gets a chance to recognize
     * this as a real own-account transfer after all, instead of that
     * evidence being lost here.
     */
    private fun unresolvedOwnershipFallback(
        candidateAccount: FinancialAccountReference,
        observedAccount: FinancialAccountReference,
        action: FinancialActionCandidate,
        fee: FeeCandidate?,
        directionHint: FinancialMovementDirectionHint,
        accountField: FinancialField,
        observedField: FinancialField
    ): ResolvedFinancialRelationship? {
        if (candidateAccount.ownershipHint == AccountOwnershipHint.USER_OWNED) {
            return null
        }
        return ResolvedUnresolvedMovementRelationship(
            amountMinor = action.amountMinor,
            observedAccount = observedAccount,
            feeMinor = fee?.amountMinor ?: 0L,
            directionHint = directionHint,
            confidence = InterpretationConfidence.LOW,
            evidence = relationshipEvidence(
                action = action,
                accountField = accountField,
                confidence = InterpretationConfidence.LOW,
                observedField = observedField,
                fee = fee
            ),
            candidateAccount = candidateAccount
        )
    }

    private val BANK_SOURCE_LANGUAGE_REGEX =
        Regex(
            """\b(?:a/?c|acct|account|debited|credited|available\s+balance|book\s+balance|bank\s+balance|bank\s+to\s+(?:m-?pesa|mobile\s+wallet)|card|pos|atm|cash\s+withdrawal)\b""",
            RegexOption.IGNORE_CASE
        )

    private val ACCOUNT_LABEL_HINT_REGEX =
        Regex(
            """\b(?:a/?c|account|bank|wallet|saving|savings|sacco)\b""",
            RegexOption.IGNORE_CASE
        )

    private fun priority(
        action: FinancialActionCandidate
    ): Int =
        when (action.kind) {
            FinancialActionCandidateKind
                .TRANSFER_FROM_ACCOUNT -> 0
            FinancialActionCandidateKind
                .TRANSFER_TO_ACCOUNT,
            FinancialActionCandidateKind
                .TRANSACTION_CREDITED_TO -> 1
            FinancialActionCandidateKind
                .PAYMENT_SENT_TO -> 2
            FinancialActionCandidateKind
                .PAYMENT_PAID_TO -> 2
            FinancialActionCandidateKind
                .ACCOUNT_DEBIT_TO -> 2
            FinancialActionCandidateKind
                .AIRTIME_PURCHASE -> 2
            FinancialActionCandidateKind
                .RECEIPT_FROM,
            FinancialActionCandidateKind
                .RECEIPT_CREDITED_FROM -> 3
        }

    private fun evidence(
        field: FinancialField,
        origin: EvidenceOrigin,
        ruleId: String,
        span: MessageSpan?,
        confidence: InterpretationConfidence
    ): FieldEvidence =
        FieldEvidence(
            field = field,
            origin = origin,
            ruleId = ruleId,
            span = span,
            confidence = confidence
        )
}
