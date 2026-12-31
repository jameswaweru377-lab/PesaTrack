package com.kedevjimmy.pesatrack.domain.interpretation

import com.kedevjimmy.pesatrack.domain.model.AccountType
import com.kedevjimmy.pesatrack.domain.model.KenyanBankDirectory

enum class DebtFundingBehavior {
    TRANSACTION_SHORTFALL,
    CASH_DISBURSEMENT,
    UNKNOWN
}

data class DebtProductBehavior(
    val fundingBehavior: DebtFundingBehavior,
    val fundingAccountProviderKey: String? = null,
    val preserveLegacyTransactionMetadata: Boolean = false,
    val eventNamespace: String? = null,
    val stableDebtAccountId: String? = null
)

data class FinancialProviderAccountKnowledge(
    val providerKey: String,
    val canonicalName: String,
    val accountType: AccountType,
    val ownershipHint: AccountOwnershipHint,
    val nature: FinancialAccountNature,
    val aliases: Set<String>,
    val debtBehavior: DebtProductBehavior? = null,
    val mobileMoney: Boolean = accountType == AccountType.MOBILE_WALLET,
    /** Names a company that only lends is paid under. A bank or an app that also saves has none: paying it can mean anything. */
    val lenderPayees: Set<String> = emptySet()
)

data class FinancialMessageSourceProfile(
    val profileKey: String,
    val titleAliases: Set<String>,
    val defaultObservedAccountProviderKey: String
)

object FinancialProviderRegistry {
    fun isMobileMoneyAccount(rawLabel: String, accountType: AccountType): Boolean =
        accountType == AccountType.MOBILE_WALLET || known.firstOrNull {
            it.providerKey == resolveAccount(rawLabel).providerKey
        }?.mobileMoney == true
    private val known = listOf(
        // Specific products must come before broader family names.
        FinancialProviderAccountKnowledge(
            providerKey = "NCBA_MSHWARI_LOCK_SAVINGS",
            canonicalName = "M-Shwari Lock Savings",
            accountType = AccountType.SAVINGS,
            mobileMoney = true,
            ownershipHint = AccountOwnershipHint.USER_OWNED,
            nature = FinancialAccountNature.ASSET,
            aliases = setOf(
                "M SHWARI LOCK SAVINGS",
                "MSHWARI LOCK SAVINGS"
            )
        ),
        FinancialProviderAccountKnowledge(
            providerKey = "NCBA_MSHWARI_LOAN",
            canonicalName = "M-Shwari Loan",
            accountType = AccountType.OTHER,
            ownershipHint = AccountOwnershipHint.UNKNOWN,
            nature = FinancialAccountNature.LIABILITY,
            aliases = setOf(
                "M SHWARI LOAN",
                "MSHWARI LOAN"
            ),
            debtBehavior = DebtProductBehavior(
                fundingBehavior =
                    DebtFundingBehavior.CASH_DISBURSEMENT,
                fundingAccountProviderKey =
                    "SAFARICOM_MPESA"
            )
        ),
        FinancialProviderAccountKnowledge(
            providerKey = "ABSA_TIMIZA_LOAN",
            canonicalName = "Timiza Loan",
            accountType = AccountType.OTHER,
            ownershipHint = AccountOwnershipHint.UNKNOWN,
            nature = FinancialAccountNature.LIABILITY,
            aliases = setOf(
                "TIMIZA LOAN"
            ),
            debtBehavior = DebtProductBehavior(
                fundingBehavior =
                    DebtFundingBehavior.CASH_DISBURSEMENT,
                fundingAccountProviderKey =
                    "ABSA_TIMIZA_ACCOUNT"
            )
        ),
        FinancialProviderAccountKnowledge(
            providerKey = "TALA_LOAN",
            canonicalName = "Tala Loan",
            accountType = AccountType.OTHER,
            ownershipHint = AccountOwnershipHint.UNKNOWN,
            lenderPayees = setOf("TALA", "INVENTURE MOBILE"),
            nature = FinancialAccountNature.LIABILITY,
            aliases = setOf(
                "TALA LOAN"
            ),
            debtBehavior = DebtProductBehavior(
                fundingBehavior =
                    DebtFundingBehavior.CASH_DISBURSEMENT,
                fundingAccountProviderKey =
                    "SAFARICOM_MPESA"
            )
        ),
        FinancialProviderAccountKnowledge(
            providerKey = "BRANCH_LOAN",
            canonicalName = "Branch Loan",
            accountType = AccountType.OTHER,
            ownershipHint = AccountOwnershipHint.UNKNOWN,
            nature = FinancialAccountNature.LIABILITY,
            aliases = setOf(
                "BRANCH LOAN"
            ),
            debtBehavior = DebtProductBehavior(
                fundingBehavior =
                    DebtFundingBehavior.CASH_DISBURSEMENT,
                fundingAccountProviderKey =
                    "SAFARICOM_MPESA"
            )
        ),
        FinancialProviderAccountKnowledge(
            providerKey = "ZENKA_LOAN",
            canonicalName = "Zenka Loan",
            accountType = AccountType.OTHER,
            ownershipHint = AccountOwnershipHint.UNKNOWN,
            lenderPayees = setOf("ZENKA", "ZENKA DIGITAL"),
            nature = FinancialAccountNature.LIABILITY,
            aliases = setOf(
                "ZENKA LOAN"
            ),
            debtBehavior = DebtProductBehavior(
                fundingBehavior =
                    DebtFundingBehavior.CASH_DISBURSEMENT,
                fundingAccountProviderKey =
                    "SAFARICOM_MPESA"
            )
        ),
        FinancialProviderAccountKnowledge(
            providerKey = "OKASH_LOAN",
            canonicalName = "OKash Loan",
            accountType = AccountType.OTHER,
            ownershipHint = AccountOwnershipHint.UNKNOWN,
            lenderPayees = setOf("OKASH"),
            nature = FinancialAccountNature.LIABILITY,
            aliases = setOf(
                "OKASH LOAN",
                "O KASH LOAN"
            ),
            debtBehavior = DebtProductBehavior(
                fundingBehavior =
                    DebtFundingBehavior.CASH_DISBURSEMENT
            )
        ),
        FinancialProviderAccountKnowledge(
            providerKey = "HUSTLER_FUND_LOAN",
            canonicalName = "Hustler Fund Loan",
            accountType = AccountType.OTHER,
            ownershipHint = AccountOwnershipHint.UNKNOWN,
            nature = FinancialAccountNature.LIABILITY,
            aliases = setOf(
                "HUSTLER FUND LOAN"
            ),
            debtBehavior = DebtProductBehavior(
                fundingBehavior =
                    DebtFundingBehavior.CASH_DISBURSEMENT
            )
        ),
        FinancialProviderAccountKnowledge(
            providerKey = "ABSA_TIMIZA_ACCOUNT",
            canonicalName = "Timiza",
            accountType = AccountType.MOBILE_WALLET,
            ownershipHint = AccountOwnershipHint.USER_OWNED,
            nature = FinancialAccountNature.ASSET,
            aliases = setOf(
                "TIMIZA",
                "TIMIZA ACCOUNT"
            )
        ),
        FinancialProviderAccountKnowledge(
            providerKey = "KCB_MPESA_LOAN",
            canonicalName = "KCB M-PESA Loan",
            accountType = AccountType.OTHER,
            ownershipHint = AccountOwnershipHint.UNKNOWN,
            nature = FinancialAccountNature.LIABILITY,
            aliases = setOf(
                "KCB M PESA LOAN",
                "KCB MPESA LOAN"
            ),
            debtBehavior = DebtProductBehavior(
                fundingBehavior =
                    DebtFundingBehavior.CASH_DISBURSEMENT,
                fundingAccountProviderKey =
                    "KCB_MPESA_SAVINGS"
            )
        ),
        FinancialProviderAccountKnowledge(
            providerKey = "KCB_MPESA_SAVINGS",
            canonicalName = "KCB M-PESA",
            accountType = AccountType.SAVINGS,
            mobileMoney = true,
            ownershipHint = AccountOwnershipHint.USER_OWNED,
            nature = FinancialAccountNature.ASSET,
            aliases = setOf(
                "KCB M PESA",
                "KCB MPESA"
            )
        ),
        FinancialProviderAccountKnowledge(
            providerKey = "SAFARICOM_FULIZA",
            canonicalName = "Fuliza M-PESA",
            accountType = AccountType.OTHER,
            ownershipHint = AccountOwnershipHint.UNKNOWN,
            nature = FinancialAccountNature.LIABILITY,
            aliases = setOf(
                "FULIZA M PESA",
                "FULIZA MPESA",
                "FULIZA"
            ),
            debtBehavior = DebtProductBehavior(
                fundingBehavior =
                    DebtFundingBehavior.TRANSACTION_SHORTFALL,
                fundingAccountProviderKey =
                    "SAFARICOM_MPESA",
                preserveLegacyTransactionMetadata = true,
                eventNamespace = "fuliza",
                stableDebtAccountId = "debt-fuliza-mpesa"
            )
        ),
        FinancialProviderAccountKnowledge(
            providerKey = "SAFARICOM_MPESA",
            canonicalName = "M-Pesa",
            accountType = AccountType.MOBILE_WALLET,
            ownershipHint = AccountOwnershipHint.USER_OWNED,
            nature = FinancialAccountNature.ASSET,
            aliases = setOf(
                "M PESA",
                "MPESA"
            )
        ),
        FinancialProviderAccountKnowledge(
            providerKey = "NCBA_MSHWARI_SAVINGS",
            canonicalName = "M-Shwari",
            accountType = AccountType.SAVINGS,
            mobileMoney = true,
            ownershipHint = AccountOwnershipHint.USER_OWNED,
            nature = FinancialAccountNature.ASSET,
            aliases = setOf(
                "M SHWARI",
                "MSHWARI"
            )
        ),
        // Added by the person under M-Pesa. No aliases: an alias also matches longer names. Messages find these
        // by their whole name, through savingsProductNamed.
        FinancialProviderAccountKnowledge(
            providerKey = "SAFARICOM_ZIIDI",
            canonicalName = "Ziidi",
            accountType = AccountType.SAVINGS,
            ownershipHint = AccountOwnershipHint.UNKNOWN,
            nature = FinancialAccountNature.ASSET,
            aliases = emptySet()
        ),
        FinancialProviderAccountKnowledge(
            providerKey = "SAFARICOM_ZIIDI_SHARIAH",
            canonicalName = "Ziidi Shariah",
            accountType = AccountType.SAVINGS,
            ownershipHint = AccountOwnershipHint.UNKNOWN,
            nature = FinancialAccountNature.ASSET,
            aliases = emptySet()
        ),
        FinancialProviderAccountKnowledge(
            providerKey = "SAFARICOM_MALI",
            canonicalName = "Mali",
            accountType = AccountType.SAVINGS,
            ownershipHint = AccountOwnershipHint.UNKNOWN,
            nature = FinancialAccountNature.ASSET,
            aliases = emptySet()
        ),
        FinancialProviderAccountKnowledge(
            providerKey = "SAFARICOM_POCHI",
            canonicalName = "Pochi la Biashara",
            accountType = AccountType.SAVINGS,
            ownershipHint = AccountOwnershipHint.UNKNOWN,
            nature = FinancialAccountNature.ASSET,
            aliases = emptySet()
        ),
        FinancialProviderAccountKnowledge(
            providerKey = "SAFARICOM_FARAJA",
            canonicalName = "Faraja",
            accountType = AccountType.OTHER,
            ownershipHint = AccountOwnershipHint.UNKNOWN,
            nature = FinancialAccountNature.LIABILITY,
            aliases = emptySet()
        )
    )

    private val messageSources = listOf(
        FinancialMessageSourceProfile(
            profileKey = "KCB_MPESA_MESSAGES",
            titleAliases = setOf(
                "KCB M PESA",
                "KCB MPESA"
            ),
            defaultObservedAccountProviderKey =
                "KCB_MPESA_SAVINGS"
        ),
        FinancialMessageSourceProfile(
            profileKey = "SAFARICOM_MPESA_MESSAGES",
            titleAliases = setOf(
                "M PESA",
                "MPESA"
            ),
            defaultObservedAccountProviderKey =
                "SAFARICOM_MPESA"
        )
    )

    fun resolveAccount(rawLabel: String): FinancialAccountReference {
        val cleaned = cleanAccountLabel(rawLabel)
        val normalized = normalize(cleaned)

        val match = known.firstOrNull { provider ->
            provider.aliases.any { alias ->
                normalized == alias ||
                    normalized.startsWith("$alias ")
            }
        }

        if (match != null) {
            return FinancialAccountReference(
                entityKey = "provider:" + match.providerKey,
                displayName = match.canonicalName,
                providerKey = match.providerKey,
                accountTypeHint = match.accountType,
                ownershipHint = match.ownershipHint,
                nature = match.nature
            )
        }

        return FinancialAccountReference(
            entityKey = "discovered:" + slug(normalized),
            displayName = cleaned,
            providerKey = null,
            accountTypeHint =
                inferAccountType(
                    normalize(rawLabel)
                ),
            ownershipHint = AccountOwnershipHint.UNKNOWN,
            nature = inferAccountNature(normalized)
        )
    }

    fun resolveAccountInContext(
        rawLabel: String,
        title: String?,
        body: String
    ): FinancialAccountReference {
        val cleaned =
            cleanAccountLabel(rawLabel)
        val normalized =
            normalize(cleaned)
        val context =
            normalize(
                title.orEmpty() +
                    " " +
                    body
            )

        if (
            normalized in
                setOf(
                    "LOCK SAVING",
                    "LOCK SAVINGS"
                ) &&
            "M SHWARI" in context
        ) {
            return referenceForProviderKey(
                "NCBA_MSHWARI_LOCK_SAVINGS"
            ) ?: resolveAccount(
                "M-Shwari Lock Savings"
            )
        }

        return resolveAccount(rawLabel)
    }

    /**
     * Resolve a debt/liability label using the words that are actually
     * present in the message rather than assuming the SMS sender is the
     * lender. This matters for embedded products such as a loan whose
     * notifications arrive in a wallet provider's message thread.
     */
    fun resolveLiabilityInContext(
        rawLabel: String,
        title: String?,
        body: String
    ): FinancialAccountReference {
        val direct = resolveAccount(rawLabel)
        if (
            direct.nature ==
                FinancialAccountNature.LIABILITY &&
            direct.providerKey != null
        ) {
            return direct
        }

        knownLiabilityInContext(
            rawLabel = rawLabel,
            title = title,
            body = body
        )?.let {
            return it
        }

        return direct.copy(
            ownershipHint =
                AccountOwnershipHint.USER_OWNED,
            nature =
                FinancialAccountNature.LIABILITY
        )
    }

    fun knownLiabilityInContext(
        rawLabel: String,
        title: String?,
        body: String
    ): FinancialAccountReference? {
        val normalizedLabel =
            normalize(
                cleanAccountLabel(rawLabel)
            )
        val normalizedTitle =
            normalize(title.orEmpty())
        val context =
            normalize(
                title.orEmpty() +
                    " " +
                    body
            )

        val liabilityProviders =
            known.filter {
                it.nature ==
                    FinancialAccountNature.LIABILITY
            }

        val explicit =
            liabilityProviders
                .sortedByDescending { provider ->
                    provider.aliases
                        .maxOfOrNull {
                            it.length
                        } ?: 0
                }
                .firstOrNull { provider ->
                    provider.aliases.any { alias ->
                        containsNormalizedPhrase(
                            context,
                            alias
                        )
                    }
                }

        if (explicit != null) {
            return referenceForProviderKey(
                explicit.providerKey
            )
        }

        val familyMatch =
            liabilityProviders
                .firstOrNull { provider ->
                    provider.aliases.any { alias ->
                        val family =
                            debtFamilyAlias(alias)
                        family.isNotBlank() &&
                            (
                                normalizedLabel ==
                                    family ||
                                    normalizedTitle ==
                                        family
                                )
                    }
                }

        return familyMatch?.let {
            referenceForProviderKey(
                it.providerKey
            )
        }
    }

    fun resolveObservedAccount(
        title: String?,
        balances: List<BalanceObservationFact>
    ): FinancialAccountReference? {
        val distinctAccounts =
            balances.map { it.account }
                .distinctBy { it.entityKey }

        val sourceProfile =
            messageSourceProfileFor(title)
        if (sourceProfile != null) {
            val preferred =
                referenceForProviderKey(
                    sourceProfile
                        .defaultObservedAccountProviderKey
                )
            if (preferred != null) {
                return distinctAccounts
                    .firstOrNull {
                        it.providerKey ==
                            preferred.providerKey
                    }
                    ?: preferred
            }
        }

        val ownedAssets =
            distinctAccounts.filter {
                it.ownershipHint ==
                    AccountOwnershipHint.USER_OWNED &&
                    it.nature ==
                        FinancialAccountNature.ASSET
            }

        return ownedAssets.singleOrNull()
    }

    fun resolveMessageSourceAccount(
        title: String?,
        bankLike: Boolean = false
    ): FinancialAccountReference? {
        val sourceTitle = title
            ?.trim()
            ?.takeIf { it.isNotBlank() }
            ?: return null

        val profile =
            messageSourceProfileFor(sourceTitle)
        if (profile != null) {
            return referenceForProviderKey(
                profile.defaultObservedAccountProviderKey
            )
        }

        KenyanBankDirectory
            .matchSender(sourceTitle)
            ?.let { bank ->
                return FinancialAccountReference(
                    entityKey =
                        "provider:KENYAN_BANK_" +
                            bank.id.uppercase()
                                .replace("-", "_"),
                    displayName = bank.name,
                    providerKey =
                        "KENYAN_BANK_" +
                            bank.id.uppercase()
                                .replace("-", "_"),
                    accountTypeHint =
                        AccountType.BANK,
                    ownershipHint =
                        AccountOwnershipHint.UNKNOWN,
                    nature =
                        FinancialAccountNature.ASSET
                )
            }

        val cleanedSourceTitle =
            cleanMessageSourceTitle(sourceTitle)
        val resolved =
            resolveAccount(cleanedSourceTitle)
        val sourceResolved =
            if (resolved.providerKey == null) {
                resolved.copy(
                    displayName =
                        cleanedSourceTitle
                )
            } else {
                resolved
            }

        val strongUnknownBank =
            bankLike &&
                STRONG_BANK_TITLE_REGEX
                    .containsMatchIn(
                        sourceTitle
                    )

        val typedSource =
            if (
                strongUnknownBank &&
                sourceResolved.providerKey ==
                    null
            ) {
                sourceResolved.copy(
                    accountTypeHint =
                        AccountType.BANK
                )
            } else {
                sourceResolved
            }

        return if (
            typedSource.nature ==
                FinancialAccountNature.UNKNOWN
        ) {
            typedSource.copy(
                nature =
                    FinancialAccountNature.ASSET
            )
        } else {
            typedSource
        }
    }

    fun resolveOwnedMessageSourceAccount(
        title: String?,
        bankLike: Boolean = false
    ): FinancialAccountReference? {
        val source =
            resolveMessageSourceAccount(
                title = title,
                bankLike = bankLike
            ) ?: return null

        val strongIdentity =
            source.providerKey != null ||
                (
                    title != null &&
                        (
                            (
                                bankLike &&
                                    STRONG_BANK_TITLE_REGEX
                                        .containsMatchIn(
                                            title
                                        )
                                ) ||
                                (
                                    source.accountTypeHint in
                                        setOf(
                                            AccountType.MOBILE_WALLET,
                                            AccountType.SAVINGS
                                        ) &&
                                        STRONG_NON_BANK_ACCOUNT_TITLE_REGEX
                                            .containsMatchIn(
                                                title
                                            )
                                    )
                            )
                    )

        if (
            !strongIdentity ||
            source.nature ==
                FinancialAccountNature.LIABILITY
        ) {
            return null
        }

        return source.copy(
            ownershipHint =
                AccountOwnershipHint.USER_OWNED,
            nature =
                FinancialAccountNature.ASSET
        )
    }

    fun messageSourceDisplayName(
        title: String?,
        bankLike: Boolean = false
    ): String? =
        resolveMessageSourceAccount(
            title = title,
            bankLike = bankLike
        )?.displayName

    private fun messageSourceProfileFor(
        title: String?
    ): FinancialMessageSourceProfile? {
        val normalizedTitle =
            title?.let(::normalize)
                ?.takeIf { it.isNotBlank() }
                ?: return null

        return messageSources.firstOrNull { profile ->
            profile.titleAliases.any { alias ->
                normalizedTitle == alias ||
                    normalizedTitle.startsWith(
                        "$alias "
                    )
            }
        }
    }

    fun mpesaAccount(): FinancialAccountReference =
        resolveAccount("M-Pesa")

    fun cashAccount(): FinancialAccountReference =
        FinancialAccountReference(
            entityKey = "system:cash",
            displayName = "Cash",
            providerKey = null,
            accountTypeHint = AccountType.CASH,
            ownershipHint = AccountOwnershipHint.USER_OWNED,
            nature = FinancialAccountNature.ASSET
        )


    fun debtBehaviorFor(
        reference: FinancialAccountReference
    ): DebtProductBehavior? =
        reference.providerKey?.let { providerKey ->
            known.firstOrNull {
                it.providerKey == providerKey
            }?.debtBehavior
        }

    /**
     * The savings product [rawLabel] is the whole name of, if any. "Ziidi" is one; "Ziidi Trader" is a different
     * product and a longer name can be a person or a shop, so neither counts.
     */
    fun savingsProductNamed(rawLabel: String): FinancialAccountReference? {
        val name = normalize(cleanAccountLabel(rawLabel))
        return known.firstOrNull { it.accountType == AccountType.SAVINGS && (normalize(it.canonicalName) == name || name in it.aliases) }
            ?.let { referenceForProviderKey(it.providerKey) }
    }

    fun lenderPayees(providerKey: String?): Set<String> = known.firstOrNull { it.providerKey == providerKey }?.lenderPayees.orEmpty()

    fun isLenderPayee(name: String?): Boolean = name != null && known.any { lender -> lender.lenderPayees.any { it.equals(name.trim(), true) } }

    /** The loans of every company that only lends. */
    val lendersOnly: List<FinancialAccountReference>
        get() = known.filter { it.lenderPayees.isNotEmpty() }.mapNotNull { referenceForProviderKey(it.providerKey) }

    fun referenceForProviderKey(
        providerKey: String
    ): FinancialAccountReference? =
        known.firstOrNull {
            it.providerKey == providerKey
        }?.let { provider ->
            FinancialAccountReference(
                entityKey =
                    "provider:" +
                        provider.providerKey,
                displayName =
                    provider.canonicalName,
                providerKey =
                    provider.providerKey,
                accountTypeHint =
                    provider.accountType,
                ownershipHint =
                    provider.ownershipHint,
                nature =
                    provider.nature
            )
        }


    fun looksLikeNonFinancialBalanceLabel(rawLabel: String): Boolean {
        val normalized = normalize(rawLabel)
        return NON_FINANCIAL_BALANCE_WORDS.any { word ->
            normalized.contains(word)
        }
    }

    private fun cleanAccountLabel(raw: String): String =
        raw.trim()
            .replace(
                Regex(
                    """^(?:NEW|YOUR|CURRENT)\s+""",
                    RegexOption.IGNORE_CASE
                ),
                ""
            )
            .replace(
                Regex(
                    """\s+(?:ACCOUNT|WALLET)\s*$""",
                    RegexOption.IGNORE_CASE
                ),
                ""
            )
            .replace(Regex("""\s+"""), " ")
            .trim()
            .ifBlank { "Unknown account" }

    private fun cleanMessageSourceTitle(
        raw: String
    ): String =
        raw.trim()
            .replace(
                MESSAGE_CHANNEL_SUFFIX_REGEX,
                ""
            )
            .replace(Regex("""\s+"""), " ")
            .trim()
            .ifBlank { raw.trim() }
            .let(::friendlyMessageSourceName)

    private fun friendlyMessageSourceName(
        raw: String
    ): String {
        val letters = raw.filter(Char::isLetter)
        if (
            letters.length <= 3 ||
            letters.any(Char::isLowerCase)
        ) {
            return raw
        }

        return raw.lowercase()
            .split(" ")
            .joinToString(" ") { token ->
                if (
                    token.count(Char::isLetter) <= 3
                ) {
                    token.uppercase()
                } else {
                    token.replaceFirstChar {
                        it.titlecase()
                    }
                }
            }
    }

    private fun inferAccountType(normalized: String): AccountType =
        when {
            "BANK" in normalized ||
                "CURRENT" in normalized ||
                "SALARY" in normalized ->
                AccountType.BANK
            "SAVING" in normalized ->
                AccountType.SAVINGS
            "WALLET" in normalized ||
                "MOBILE" in normalized ->
                AccountType.MOBILE_WALLET
            else -> AccountType.OTHER
        }

    private fun inferAccountNature(
        normalized: String
    ): FinancialAccountNature =
        when {
            normalized == "LOAN" ||
                normalized.endsWith(" LOAN") ||
                " LOAN " in normalized ||
                normalized == "OVERDRAFT" ||
                normalized.endsWith(" OVERDRAFT") ||
                " OVERDRAFT " in normalized ->
                FinancialAccountNature.LIABILITY
            else -> FinancialAccountNature.UNKNOWN
        }

    private fun containsNormalizedPhrase(
        context: String,
        phrase: String
    ): Boolean =
        context == phrase ||
            context.startsWith("$phrase ") ||
            context.endsWith(" $phrase") ||
            " $phrase " in context

    private fun debtFamilyAlias(
        alias: String
    ): String =
        alias.removeSuffix(" LOAN")
            .removeSuffix(" OVERDRAFT")
            .trim()

    private fun normalize(value: String): String =
        value.uppercase()
            .replace(Regex("""[^A-Z0-9]+"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()

    private fun slug(value: String): String =
        value.lowercase()
            .replace(Regex("""[^a-z0-9]+"""), "-")
            .trim('-')
            .ifBlank { "unknown" }
            .take(64)

    private val MESSAGE_CHANNEL_SUFFIX_REGEX =
        Regex(
            """\s+(?:BULK(?:\s+SMS)?|ALERTS?|SMS|NOTIFICATIONS?)\s*$""",
            RegexOption.IGNORE_CASE
        )

    private val STRONG_BANK_TITLE_REGEX =
        Regex(
            """\b(?:BANK|SACCO|MICROFINANCE|MFB)\b""",
            RegexOption.IGNORE_CASE
        )

    private val STRONG_NON_BANK_ACCOUNT_TITLE_REGEX =
        Regex(
            """\b(?:WALLET|SAVING|SAVINGS)\b""",
            RegexOption.IGNORE_CASE
        )

    private val NON_FINANCIAL_BALANCE_WORDS = setOf(
        "AIRTIME",
        "DATA",
        "BUNDLE",
        "MINUTE",
        "SMS BALANCE",
        "POINT"
    )
}
