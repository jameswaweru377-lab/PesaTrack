package com.kedevjimmy.pesatrack.data.local

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import com.kedevjimmy.pesatrack.domain.interpretation.AccountOwnershipHint
import com.kedevjimmy.pesatrack.domain.interpretation.BalanceObservationFact
import com.kedevjimmy.pesatrack.domain.interpretation.FinancialAccountReference
import com.kedevjimmy.pesatrack.domain.interpretation.FinancialAccountNature
import com.kedevjimmy.pesatrack.domain.interpretation.FinancialEventKind
import com.kedevjimmy.pesatrack.domain.interpretation.FinancialProviderRegistry
import com.kedevjimmy.pesatrack.domain.interpretation.InterpretationConfidence
import com.kedevjimmy.pesatrack.domain.interpretation.TransferEventFact
import com.kedevjimmy.pesatrack.domain.rules.AutomaticAccountPolicy
import com.kedevjimmy.pesatrack.domain.model.AccountType
import java.security.MessageDigest

enum class FinancialEventStatus {
    APPLIED,
    PENDING_REVIEW
}

data class DiscoveredFinancialEntity(
    val entityKey: String,
    val displayName: String,
    val providerKey: String?,
    val accountTypeHint: String,
    val ownershipHint: AccountOwnershipHint,
    val natureHint: FinancialAccountNature,
    val confirmedAccountId: String?,
    val firstSeenEpochMs: Long,
    val lastSeenEpochMs: Long
)

data class ObservedAccountBalance(
    val entityKey: String,
    val displayName: String,
    val accountId: String?,
    val balanceMinor: Long,
    val confidence: InterpretationConfidence,
    val observedAtEpochMs: Long
)

data class OwnedFinancialInstitutionSelection(
    val providerKey: String,
    val entityKey: String,
    val accountId: String,
    val displayName: String,
    val accountType: AccountType,
    val identifier: String?
)

data class PendingFinancialTransfer(
    val eventKey: String,
    val amountMinor: Long,
    val feeMinor: Long,
    val sourceEntityKey: String,
    val destinationEntityKey: String,
    val confidence: InterpretationConfidence,
    val occurredAtEpochMs: Long,
    val sourcePackage: String?,
    val sourceKind: String
)

class FinancialUnderstandingStore private constructor(
    context: Context
) {
    private val appContext = context.applicationContext
    private val database = PesaTrackDatabase.get(appContext)
    private val accountStore = AccountStore.get(appContext)
    private val stableOwnedAccountIds = mapOf(
        "system:cash" to
            AccountStore.DEFAULT_CASH_ID,
        "provider:SAFARICOM_MPESA" to
            AccountStore.DEFAULT_MPESA_ID
    )

    fun observeEntity(
        reference: FinancialAccountReference,
        observedAtEpochMs: Long
    ): String? {
        synchronized(CanonicalStoreLock.monitor) {
        val accountId = resolveOwnedAccount(reference)
        val now = System.currentTimeMillis()

        val values = ContentValues().apply {
            put("entity_key", reference.entityKey)
            put("display_name", reference.displayName)
            if (reference.providerKey != null) {
                put("provider_key", reference.providerKey)
            } else {
                putNull("provider_key")
            }
            put(
                "account_type_hint",
                reference.accountTypeHint.name
            )
            put(
                "ownership_hint",
                if (accountId != null) {
                    AccountOwnershipHint
                        .USER_OWNED.name
                } else if (
                    reference.nature ==
                    FinancialAccountNature.LIABILITY
                ) {
                    reference.ownershipHint.name
                } else {
                    AccountOwnershipHint.UNKNOWN.name
                }
            )
            put("nature_hint", reference.nature.name)
            if (accountId != null) {
                put("confirmed_account_id", accountId)
            } else {
                putNull("confirmed_account_id")
            }
            put("first_seen_epoch_ms", observedAtEpochMs)
            put("last_seen_epoch_ms", observedAtEpochMs)
        }

        database.writableDatabase.insertWithOnConflict(
            "financial_entities",
            null,
            values,
            SQLiteDatabase.CONFLICT_IGNORE
        )

        val update = ContentValues().apply {
            put("display_name", reference.displayName)
            if (reference.providerKey != null) {
                put("provider_key", reference.providerKey)
            }
            put(
                "account_type_hint",
                reference.accountTypeHint.name
            )
            if (accountId != null) {
                put(
                    "ownership_hint",
                    AccountOwnershipHint
                        .USER_OWNED.name
                )
            } else if (
                reference.nature ==
                    FinancialAccountNature.LIABILITY &&
                reference.ownershipHint !=
                    AccountOwnershipHint.UNKNOWN
            ) {
                put(
                    "ownership_hint",
                    reference.ownershipHint.name
                )
            }
            if (
                reference.nature !=
                FinancialAccountNature.UNKNOWN
            ) {
                put("nature_hint", reference.nature.name)
            }
            if (accountId != null) {
                put("confirmed_account_id", accountId)
            }
            put(
                "last_seen_epoch_ms",
                observedAtEpochMs
            )
        }
        database.writableDatabase.update(
            "financial_entities",
            update,
            "entity_key = ?",
            arrayOf(reference.entityKey)
        )

        return accountId
    }
    }

    fun recordBalance(
        fact: BalanceObservationFact,
        messageFingerprint: String,
        observedAtEpochMs: Long,
        sourcePackage: String?,
        sourceKind: String
    ): Boolean {
        synchronized(CanonicalStoreLock.monitor) {
        val accountId = observeEntity(
            fact.account,
            observedAtEpochMs
        )
        val observationKey = hash(
            "balance|" +
                messageFingerprint +
                "|" +
                fact.account.entityKey +
                "|" +
                fact.balanceMinor
        )

        val values = ContentValues().apply {
            put("observation_key", observationKey)
            put("entity_key", fact.account.entityKey)
            if (accountId != null) {
                put("account_id", accountId)
            } else {
                putNull("account_id")
            }
            put("balance_minor", fact.balanceMinor)
            put("confidence", fact.confidence.name)
            put("observed_at_epoch_ms", observedAtEpochMs)
            if (sourcePackage != null) {
                put("source_package", sourcePackage)
            } else {
                putNull("source_package")
            }
            put("source_kind", sourceKind)
            put(
                "created_at_epoch_ms",
                System.currentTimeMillis()
            )
        }

        val inserted = database.writableDatabase
            .insertWithOnConflict(
                "account_balance_observations",
                null,
                values,
                SQLiteDatabase.CONFLICT_IGNORE
            ) != -1L

        val attached = if (accountId != null) {
            database.writableDatabase.update(
                "account_balance_observations",
                ContentValues().apply { put("account_id", accountId) },
                "entity_key = ? AND account_id IS NULL",
                arrayOf(fact.account.entityKey)
            ) > 0
        } else false

        if (
            fact.account.nature ==
                FinancialAccountNature.LIABILITY
        ) {
            DebtStore.get(appContext)
                .recordObservedOutstanding(
                    reference = fact.account,
                    outstandingMinor =
                        fact.balanceMinor,
                    observedAtEpochMs =
                        observedAtEpochMs
                )
        } else if (
            (inserted || attached) &&
            accountId != null
        ) {
            DebtStore.get(appContext)
                .reconcilePendingRepaymentBalancesAround(
                    accountId = accountId,
                    entityKey =
                        fact.account.entityKey,
                    observedAtEpochMs =
                        observedAtEpochMs
                )
        }

        if (inserted || attached) {
            LedgerUpdateBus.notifyChanged()
        }
        return inserted || attached
    }
    }

    fun recordTransfer(
        event: TransferEventFact,
        messageFingerprint: String,
        occurredAtEpochMs: Long,
        sourcePackage: String?,
        sourceKind: String,
        status: FinancialEventStatus,
        linkedTransactionId: Long? = null,
        preserveExistingStatus: Boolean = false
    ): String {
        synchronized(CanonicalStoreLock.monitor) {
        observeEntity(event.source, occurredAtEpochMs)
        observeEntity(event.destination, occurredAtEpochMs)

        val eventKey = hash(
            "event|" +
                messageFingerprint +
                "|" +
                event.kind.name +
                "|" +
                event.source.entityKey +
                "|" +
                event.destination.entityKey +
                "|" +
                event.amountMinor
        )

        val values = ContentValues().apply {
            put("event_key", eventKey)
            put(
                "event_type",
                FinancialEventKind.TRANSFER.name
            )
            put("amount_minor", event.amountMinor)
            put("fee_minor", event.feeMinor)
            put(
                "source_entity_key",
                event.source.entityKey
            )
            put(
                "destination_entity_key",
                event.destination.entityKey
            )
            put("confidence", event.confidence.name)
            put("status", status.name)
            if (linkedTransactionId != null) {
                put(
                    "linked_transaction_id",
                    linkedTransactionId
                )
            } else {
                putNull("linked_transaction_id")
            }
            put(
                "occurred_at_epoch_ms",
                occurredAtEpochMs
            )
            if (sourcePackage != null) {
                put("source_package", sourcePackage)
            } else {
                putNull("source_package")
            }
            put("source_kind", sourceKind)
            put(
                "created_at_epoch_ms",
                System.currentTimeMillis()
            )
        }

        database.writableDatabase.insertWithOnConflict(
            "financial_events",
            null,
            values,
            SQLiteDatabase.CONFLICT_IGNORE
        )

        if (preserveExistingStatus) return eventKey

        // A later pass can resolve a previously unknown institution.
        val update = ContentValues().apply {
            put("status", status.name)
            if (linkedTransactionId != null) {
                put(
                    "linked_transaction_id",
                    linkedTransactionId
                )
            }
        }
        database.writableDatabase.update(
            "financial_events",
            update,
            "event_key = ?",
            arrayOf(eventKey)
        )

        return eventKey
    }
    }

    fun pendingEntities(): List<DiscoveredFinancialEntity> = synchronized(CanonicalStoreLock.monitor) {
        database.readableDatabase.rawQuery(
            """
            SELECT entity_key, display_name, provider_key,
                   account_type_hint, ownership_hint,
                   nature_hint, confirmed_account_id,
                   first_seen_epoch_ms, last_seen_epoch_ms
            FROM financial_entities
            WHERE confirmed_account_id IS NULL
              AND ownership_hint = ?
              AND nature_hint != ?
            ORDER BY last_seen_epoch_ms DESC
            """.trimIndent(),
            arrayOf(
                AccountOwnershipHint.UNKNOWN.name,
                FinancialAccountNature.LIABILITY.name
            )
        ).use { cursor ->
            buildList {
                while (cursor.moveToNext()) {
                    add(
                        DiscoveredFinancialEntity(
                            entityKey = cursor.getString(0),
                            displayName = cursor.getString(1),
                            providerKey =
                                if (cursor.isNull(2)) {
                                    null
                                } else {
                                    cursor.getString(2)
                                },
                            accountTypeHint = cursor.getString(3),
                            ownershipHint =
                                AccountOwnershipHint.valueOf(
                                    cursor.getString(4)
                                ),
                            natureHint =
                                FinancialAccountNature.valueOf(
                                    cursor.getString(5)
                                ),
                            confirmedAccountId =
                                if (cursor.isNull(6)) {
                                    null
                                } else {
                                    cursor.getString(6)
                                },
                            firstSeenEpochMs = cursor.getLong(7),
                            lastSeenEpochMs = cursor.getLong(8)
                        )
                    )
                }
            }
        }
    }

    fun confirmedAccountIds(): Set<String> = synchronized(CanonicalStoreLock.monitor) {
        database.readableDatabase
            .rawQuery(
                """
                SELECT DISTINCT confirmed_account_id
                FROM financial_entities
                WHERE confirmed_account_id IS NOT NULL
                  AND ownership_hint = ?
                """.trimIndent(),
                arrayOf(
                    AccountOwnershipHint
                        .USER_OWNED.name
                )
            ).use { cursor ->
                buildSet {
                    while (
                        cursor.moveToNext()
                    ) {
                        add(
                            cursor.getString(0)
                        )
                    }
                }
            }
    }

    // Presentation only: these observations allow a question, never establish ownership.
    fun ownershipReviewEvidence(): Map<String, com.kedevjimmy.pesatrack.domain.identity.OwnershipReviewEvidence> =
        synchronized(CanonicalStoreLock.monitor) {
            val balances = latestBalances().filter { it.confidence == InterpretationConfidence.HIGH }
                .map { it.entityKey }.toSet()
            pendingEntities().associate { entity ->
                entity.entityKey to com.kedevjimmy.pesatrack.domain.identity.OwnershipReviewEvidence(
                    hasBalance = entity.entityKey in balances,
                    transferCount = pendingTransfersForEntity(entity.entityKey)
                        .filter { it.confidence == InterpretationConfidence.HIGH }
                        .distinctBy { it.eventKey }.size
                )
            }
        }

    fun latestBalances(): List<ObservedAccountBalance> = synchronized(CanonicalStoreLock.monitor) {
        database.readableDatabase.rawQuery(
            """
            SELECT o.entity_key,
                   e.display_name,
                   COALESCE(
                       o.account_id,
                       e.confirmed_account_id
                   ),
                   o.balance_minor,
                   o.confidence,
                   o.observed_at_epoch_ms
            FROM account_balance_observations o
            JOIN financial_entities e
              ON e.entity_key = o.entity_key
            WHERE o.id IN (
                SELECT latest.id
                FROM account_balance_observations latest
                WHERE latest.id = (
                    SELECT newest.id
                    FROM account_balance_observations newest
                    WHERE newest.entity_key = latest.entity_key
                    ORDER BY newest.observed_at_epoch_ms DESC,
                             newest.id DESC
                    LIMIT 1
                )
            )
            ORDER BY o.observed_at_epoch_ms DESC
            """.trimIndent(),
            null
        ).use { cursor ->
            buildList {
                while (cursor.moveToNext()) {
                    add(
                        ObservedAccountBalance(
                            entityKey = cursor.getString(0),
                            displayName = cursor.getString(1),
                            accountId =
                                if (cursor.isNull(2)) {
                                    null
                                } else {
                                    cursor.getString(2)
                                },
                            balanceMinor = cursor.getLong(3),
                            confidence =
                                InterpretationConfidence.valueOf(
                                    cursor.getString(4)
                                ),
                            observedAtEpochMs = cursor.getLong(5)
                        )
                    )
                }
            }
        }
    }

    fun ownedInstitutionSelections():
        List<OwnedFinancialInstitutionSelection> =
        synchronized(CanonicalStoreLock.monitor) {
            database.readableDatabase.rawQuery(
                """
                SELECT e.provider_key,
                       e.entity_key,
                       e.confirmed_account_id,
                       a.name,
                       a.type,
                       a.identifier
                FROM financial_entities e
                JOIN money_accounts a
                  ON a.id = e.confirmed_account_id
                WHERE e.provider_key IS NOT NULL
                  AND e.confirmed_account_id IS NOT NULL
                  AND e.ownership_hint = ?
                  AND a.enabled = 1
                ORDER BY a.name COLLATE NOCASE
                """.trimIndent(),
                arrayOf(
                    AccountOwnershipHint
                        .USER_OWNED.name
                )
            ).use { cursor ->
                buildList {
                    while (cursor.moveToNext()) {
                        add(
                            OwnedFinancialInstitutionSelection(
                                providerKey =
                                    cursor.getString(0),
                                entityKey =
                                    cursor.getString(1),
                                accountId =
                                    cursor.getString(2),
                                displayName =
                                    cursor.getString(3),
                                accountType =
                                    AccountType.valueOf(
                                        cursor.getString(4)
                                    ),
                                identifier =
                                    if (
                                        cursor.isNull(5)
                                    ) {
                                        null
                                    } else {
                                        cursor.getString(5)
                                    }
                            )
                        )
                    }
                }
            }
        }

    fun setInstitutionOwned(
        reference: FinancialAccountReference,
        identifier: String? = null
    ): String? {
        synchronized(CanonicalStoreLock.monitor) {
            val now =
                System.currentTimeMillis()
            val values =
                ContentValues().apply {
                    put(
                        "entity_key",
                        reference.entityKey
                    )
                    put(
                        "display_name",
                        reference.displayName
                    )
                    reference.providerKey
                        ?.let {
                            put(
                                "provider_key",
                                it
                            )
                        }
                    put(
                        "account_type_hint",
                        reference
                            .accountTypeHint
                            .name
                    )
                    put(
                        "ownership_hint",
                        AccountOwnershipHint
                            .UNKNOWN.name
                    )
                    put(
                        "nature_hint",
                        reference.nature.name
                    )
                    put(
                        "first_seen_epoch_ms",
                        now
                    )
                    put(
                        "last_seen_epoch_ms",
                        now
                    )
                }
            database.writableDatabase
                .insertWithOnConflict(
                    "financial_entities",
                    null,
                    values,
                    SQLiteDatabase
                        .CONFLICT_IGNORE
                )

            database.writableDatabase.update(
                "financial_entities",
                ContentValues().apply {
                    put(
                        "display_name",
                        reference.displayName
                    )
                    reference.providerKey
                        ?.let {
                            put(
                                "provider_key",
                                it
                            )
                        }
                    put(
                        "account_type_hint",
                        reference
                            .accountTypeHint
                            .name
                    )
                    put(
                        "nature_hint",
                        reference.nature.name
                    )
                    put(
                        "last_seen_epoch_ms",
                        now
                    )
                },
                "entity_key = ?",
                arrayOf(reference.entityKey)
            )

            val accountId =
                confirmEntityOwned(
                    reference.entityKey
                ) ?: return null

            accountStore.setEnabled(
                accountId,
                true
            )
            if (
                identifier != null
            ) {
                accountStore.updateIdentifier(
                    accountId,
                    identifier
                )
            }

            LedgerUpdateBus.notifyChanged()
            return accountId
        }
    }

    fun confirmEntityOwned(
        entityKey: String
    ): String? {
        synchronized(CanonicalStoreLock.monitor) {
        val consentDb = database.writableDatabase
        consentDb.beginTransaction()
        try {
            val result = run {
        val entity =
            entityByKey(entityKey)
                ?: return@run null
        require(
            entity.natureHint !=
                FinancialAccountNature
                    .LIABILITY
        ) {
            "Debt products cannot be added as cash or savings accounts."
        }

        val canonical =
            canonicalOwnedReference(
                entity
            )
        val accountType =
            canonical?.accountTypeHint
                ?: runCatching {
                    com.kedevjimmy
                        .pesatrack
                        .domain.model
                        .AccountType
                        .valueOf(
                            entity
                                .accountTypeHint
                        )
                }.getOrDefault(
                    com.kedevjimmy
                        .pesatrack
                        .domain.model
                        .AccountType
                        .OTHER
                )
        val accountName =
            canonical?.displayName
                ?: entity.displayName
        val account =
            accountStore.findOrCreate(
                name = accountName,
                type = accountType
            )

        val values =
            ContentValues().apply {
                put(
                    "ownership_hint",
                    AccountOwnershipHint
                        .USER_OWNED.name
                )
                put(
                    "confirmed_account_id",
                    account.id
                )
                put(
                    "display_name",
                    accountName
                )
                canonical?.providerKey
                    ?.let {
                        put(
                            "provider_key",
                            it
                        )
                    }
                put(
                    "account_type_hint",
                    accountType.name
                )
                put(
                    "last_seen_epoch_ms",
                    maxOf(
                        entity
                            .lastSeenEpochMs,
                        System
                            .currentTimeMillis()
                    )
                )
            }
        database.writableDatabase
            .update(
                "financial_entities",
                values,
                "entity_key = ?",
                arrayOf(entityKey)
            )

        val observationValues =
            ContentValues().apply {
                put(
                    "account_id",
                    account.id
                )
            }
        database.writableDatabase
            .update(
                "account_balance_observations",
                observationValues,
                "entity_key = ? AND account_id IS NULL",
                arrayOf(entityKey)
            )

        if (
            canonical?.providerKey != null
        ) {
            val siblingValues =
                ContentValues().apply {
                    put(
                        "ownership_hint",
                        AccountOwnershipHint
                            .USER_OWNED.name
                    )
                    put(
                        "confirmed_account_id",
                        account.id
                    )
                    put(
                        "display_name",
                        canonical.displayName
                    )
                    put(
                        "account_type_hint",
                        canonical
                            .accountTypeHint
                            .name
                    )
                }
            database.writableDatabase
                .update(
                    "financial_entities",
                    siblingValues,
                    "provider_key = ?",
                    arrayOf(
                        canonical.providerKey
                    )
                )
            database.writableDatabase
                .execSQL(
                    """
                    UPDATE account_balance_observations
                    SET account_id = ?
                    WHERE entity_key IN (
                        SELECT entity_key
                        FROM financial_entities
                        WHERE provider_key = ?
                    )
                      AND account_id IS NULL
                    """.trimIndent(),
                    arrayOf(
                        account.id,
                        canonical.providerKey
                    )
                )
        }

        DebtStore.get(appContext)
            .reconcilePendingChainsForFundingAccount(
                accountId = account.id,
                entityKey = entityKey
            )

        LedgerUpdateBus.notifyChanged()
        AccountOwnershipConsentStore.record(consentDb, account.id, true)
        return@run account.id
            }
            consentDb.setTransactionSuccessful()
            return result
        } finally { consentDb.endTransaction() }
    }
    }

    private fun canonicalOwnedReference(
        entity: DiscoveredFinancialEntity
    ): FinancialAccountReference? {
        entity.providerKey
            ?.let {
                FinancialProviderRegistry
                    .referenceForProviderKey(
                        it
                    )
            }
            ?.let {
                return it
            }

        FinancialProviderRegistry
            .resolveAccount(
                entity.displayName
            )
            .takeIf {
                it.providerKey != null
            }
            ?.let {
                return it
            }

        val normalized =
            entity.displayName
                .uppercase()
                .replace(
                    Regex(
                        """[^A-Z0-9]+"""
                    ),
                    " "
                )
                .replace(
                    Regex("""\s+"""),
                    " "
                )
                .trim()

        if (
            normalized in
                setOf(
                    "LOCK SAVING",
                    "LOCK SAVINGS"
                ) &&
            hasMshwariEvidence()
        ) {
            return FinancialProviderRegistry
                .referenceForProviderKey(
                    "NCBA_MSHWARI_LOCK_SAVINGS"
                )
        }

        return null
    }

    private fun hasMshwariEvidence():
        Boolean =
        database.readableDatabase
            .rawQuery(
                """
                SELECT 1
                FROM financial_entities
                WHERE provider_key IN (
                    'NCBA_MSHWARI_SAVINGS',
                    'NCBA_MSHWARI_LOCK_SAVINGS'
                )
                   OR UPPER(display_name)
                        LIKE '%M-SHWARI%'
                LIMIT 1
                """.trimIndent(),
                null
            ).use {
                it.moveToFirst()
            }

    fun confirmProviderOwned(
        providerKey: String,
        accountId: String? = null
    ): String? {
        synchronized(CanonicalStoreLock.monitor) {
        val consentDb = database.writableDatabase
        consentDb.beginTransaction()
        try {
            val result = run {
        val providerReference =
            FinancialProviderRegistry
                .referenceForProviderKey(
                    providerKey
                )

        val matchingEntities =
            database.readableDatabase
                .rawQuery(
                    """
                    SELECT entity_key,
                           display_name,
                           account_type_hint,
                           provider_key
                    FROM financial_entities
                    """.trimIndent(),
                    null
                ).use { cursor ->
                    buildList {
                        while (
                            cursor.moveToNext()
                        ) {
                            val entityProvider =
                                if (
                                    cursor.isNull(3)
                                ) {
                                    null
                                } else {
                                    cursor.getString(3)
                                }
                            val displayName =
                                cursor.getString(1)
                            val resolvedProvider =
                                FinancialProviderRegistry
                                    .resolveAccount(
                                        displayName
                                    )
                                    .providerKey

                            if (
                                entityProvider ==
                                    providerKey ||
                                resolvedProvider ==
                                    providerKey
                            ) {
                                add(
                                    Triple(
                                        cursor.getString(0),
                                        displayName,
                                        cursor.getString(2)
                                    )
                                )
                            }
                        }
                    }
                }

        if (
            matchingEntities.isEmpty()
        ) {
            accountId?.let { AccountOwnershipConsentStore.record(consentDb, it, true) }
            return@run accountId
        }

        val resolvedAccountId =
            accountId
                ?: providerReference
                    ?.let { reference ->
                        accountStore.findOrCreate(
                            name =
                                reference.displayName,
                            type =
                                reference
                                    .accountTypeHint
                        ).id
                    }
                ?: matchingEntities
                    .firstOrNull()
                    ?.let { entity ->
                        accountStore.findOrCreate(
                            name =
                                entity.second,
                            type =
                                runCatching {
                                    com.kedevjimmy
                                        .pesatrack
                                        .domain
                                        .model
                                        .AccountType
                                        .valueOf(
                                            entity.third
                                        )
                                }.getOrDefault(
                                    com.kedevjimmy
                                        .pesatrack
                                        .domain
                                        .model
                                        .AccountType
                                        .OTHER
                                )
                        ).id
                    }
                ?: return@run null

        val canonicalName =
            providerReference?.displayName
        val canonicalType =
            providerReference
                ?.accountTypeHint
                ?.name

        matchingEntities.forEach {
                entity ->
            val values =
                ContentValues().apply {
                    put(
                        "ownership_hint",
                        AccountOwnershipHint
                            .USER_OWNED.name
                    )
                    put(
                        "confirmed_account_id",
                        resolvedAccountId
                    )
                    put(
                        "provider_key",
                        providerKey
                    )
                    if (
                        canonicalName != null
                    ) {
                        put(
                            "display_name",
                            canonicalName
                        )
                    }
                    if (
                        canonicalType != null
                    ) {
                        put(
                            "account_type_hint",
                            canonicalType
                        )
                    }
                }
            database.writableDatabase
                .update(
                    "financial_entities",
                    values,
                    "entity_key = ?",
                    arrayOf(entity.first)
                )

            ContentValues().apply {
                put(
                    "account_id",
                    resolvedAccountId
                )
            }.also {
                    observationValues ->
                database.writableDatabase
                    .update(
                        "account_balance_observations",
                        observationValues,
                        "entity_key = ? AND account_id IS NULL",
                        arrayOf(
                            entity.first
                        )
                    )
            }
        }

        LedgerUpdateBus.notifyChanged()
        AccountOwnershipConsentStore.record(consentDb, resolvedAccountId, true)
        return@run resolvedAccountId
            }
            consentDb.setTransactionSuccessful()
            return result
        } finally { consentDb.endTransaction() }
    }
    }

    fun markEntityExternal(
        entityKey: String
    ): Boolean {
        synchronized(CanonicalStoreLock.monitor) {
        val consentDb = database.writableDatabase
        consentDb.beginTransaction()
        try {
            val result = run {
        val previousAccountId =
            database.readableDatabase.rawQuery(
                """
                SELECT confirmed_account_id
                FROM financial_entities
                WHERE entity_key = ?
                LIMIT 1
                """.trimIndent(),
                arrayOf(entityKey)
            ).use { cursor ->
                if (
                    cursor.moveToFirst() &&
                    !cursor.isNull(0)
                ) {
                    cursor.getString(0)
                } else {
                    null
                }
            }

        val values = ContentValues().apply {
            put(
                "ownership_hint",
                AccountOwnershipHint.EXTERNAL.name
            )
            putNull("confirmed_account_id")
        }
        val changed = database.writableDatabase.update(
            "financial_entities",
            values,
            "entity_key = ?",
            arrayOf(entityKey)
        ) > 0

        if (changed) {
            // A withdrawal must fail closed for this new matching path.
            // Sibling USER_OWNED flags can come from automatic provider mapping;
            // they are not fresh explicit consent after this conflicting choice.
            // Accounts lets the user explicitly reconfirm matching consent.
            previousAccountId?.let { AccountOwnershipConsentStore.record(consentDb, it, false) }
            database.writableDatabase.update(
                "account_balance_observations",
                ContentValues().apply {
                    putNull("account_id")
                },
                "entity_key = ?",
                arrayOf(entityKey)
            )

            previousAccountId
                ?.takeUnless {
                    it ==
                        AccountStore
                            .DEFAULT_MPESA_ID ||
                        it ==
                        AccountStore
                            .DEFAULT_CASH_ID
                }
                ?.let { accountId ->
                    val stillOwned =
                        database.readableDatabase
                            .rawQuery(
                                """
                                SELECT 1
                                FROM financial_entities
                                WHERE confirmed_account_id = ?
                                  AND ownership_hint = ?
                                LIMIT 1
                                """.trimIndent(),
                                arrayOf(
                                    accountId,
                                    AccountOwnershipHint
                                        .USER_OWNED.name
                                )
                            ).use {
                                it.moveToFirst()
                            }
                    if (!stillOwned) {
                        accountStore.setEnabled(
                            accountId,
                            false
                        )
                    }
                }

            LedgerUpdateBus.notifyChanged()
        }
        return@run changed
            }
            consentDb.setTransactionSuccessful()
            return result
        } finally { consentDb.endTransaction() }
    }
    }

    fun isUserOwned(
        entityKey: String
    ): Boolean = synchronized(CanonicalStoreLock.monitor) {
        database.readableDatabase.rawQuery(
            """
            SELECT ownership_hint, confirmed_account_id
            FROM financial_entities
            WHERE entity_key = ?
            LIMIT 1
            """.trimIndent(),
            arrayOf(entityKey)
        ).use { cursor ->
            cursor.moveToFirst() &&
                cursor.getString(0) ==
                    AccountOwnershipHint.USER_OWNED.name &&
                !cursor.isNull(1)
        }
    }

    fun entityByKey(
        entityKey: String
    ): DiscoveredFinancialEntity? = synchronized(CanonicalStoreLock.monitor) {
        database.readableDatabase.rawQuery(
            """
            SELECT entity_key, display_name, provider_key,
                   account_type_hint, ownership_hint,
                   nature_hint, confirmed_account_id,
                   first_seen_epoch_ms, last_seen_epoch_ms
            FROM financial_entities
            WHERE entity_key = ?
            LIMIT 1
            """.trimIndent(),
            arrayOf(entityKey)
        ).use { cursor ->
            if (!cursor.moveToFirst()) {
                null
            } else {
                DiscoveredFinancialEntity(
                    entityKey = cursor.getString(0),
                    displayName = cursor.getString(1),
                    providerKey =
                        if (cursor.isNull(2)) null
                        else cursor.getString(2),
                    accountTypeHint = cursor.getString(3),
                    ownershipHint =
                        AccountOwnershipHint.valueOf(
                            cursor.getString(4)
                        ),
                    natureHint =
                        FinancialAccountNature.valueOf(
                            cursor.getString(5)
                        ),
                    confirmedAccountId =
                        if (cursor.isNull(6)) null
                        else cursor.getString(6),
                    firstSeenEpochMs = cursor.getLong(7),
                    lastSeenEpochMs = cursor.getLong(8)
                )
            }
        }
    }

    fun pendingTransfersForEntity(
        entityKey: String
    ): List<PendingFinancialTransfer> = synchronized(CanonicalStoreLock.monitor) {
        database.readableDatabase.rawQuery(
            """
            SELECT event_key, amount_minor, fee_minor,
                   source_entity_key,
                   destination_entity_key,
                   confidence, occurred_at_epoch_ms,
                   source_package, source_kind
            FROM financial_events
            WHERE status = ?
              AND event_type = ?
              AND (
                    source_entity_key = ?
                    OR destination_entity_key = ?
                  )
            ORDER BY occurred_at_epoch_ms ASC, id ASC
            """.trimIndent(),
            arrayOf(
                FinancialEventStatus.PENDING_REVIEW.name,
                FinancialEventKind.TRANSFER.name,
                entityKey,
                entityKey
            )
        ).use { cursor ->
            buildList {
                while (cursor.moveToNext()) {
                    add(
                        PendingFinancialTransfer(
                            eventKey = cursor.getString(0),
                            amountMinor = cursor.getLong(1),
                            feeMinor = cursor.getLong(2),
                            sourceEntityKey =
                                cursor.getString(3),
                            destinationEntityKey =
                                cursor.getString(4),
                            confidence =
                                InterpretationConfidence
                                    .valueOf(
                                        cursor.getString(5)
                                    ),
                            occurredAtEpochMs =
                                cursor.getLong(6),
                            sourcePackage =
                                if (cursor.isNull(7)) null
                                else cursor.getString(7),
                            sourceKind = cursor.getString(8)
                        )
                    )
                }
            }
        }
    }

    fun markEventApplied(
        eventKey: String,
        linkedTransactionId: Long?
    ) {
        synchronized(CanonicalStoreLock.monitor) {
        val values = ContentValues().apply {
            put(
                "status",
                FinancialEventStatus.APPLIED.name
            )
            if (linkedTransactionId != null) {
                put(
                    "linked_transaction_id",
                    linkedTransactionId
                )
            }
        }
        database.writableDatabase.update(
            "financial_events",
            values,
            "event_key = ?",
            arrayOf(eventKey)
        )
        LedgerUpdateBus.notifyChanged()
    }
    }

    fun accountIdFor(
        reference: FinancialAccountReference
    ): String? {
        synchronized(CanonicalStoreLock.monitor) {
        val stored = database.readableDatabase.rawQuery(
            """
            SELECT confirmed_account_id
            FROM financial_entities
            WHERE entity_key = ?
            LIMIT 1
            """.trimIndent(),
            arrayOf(reference.entityKey)
        ).use { cursor ->
            if (
                cursor.moveToFirst() &&
                !cursor.isNull(0)
            ) {
                cursor.getString(0)
            } else {
                null
            }
        }
        return stored ?: resolveOwnedAccount(reference)
    }
    }

    private fun resolveOwnedAccount(
        reference: FinancialAccountReference
    ): String? {
        val existing = database.readableDatabase.rawQuery(
            "SELECT ownership_hint, confirmed_account_id FROM financial_entities WHERE entity_key = ? LIMIT 1",
            arrayOf(reference.entityKey)
        ).use { cursor ->
            if (!cursor.moveToFirst()) null
            else cursor.getString(0) to if (cursor.isNull(1)) null else cursor.getString(1)
        }
        if (existing?.first == AccountOwnershipHint.EXTERNAL.name) return null
        existing?.second?.let { return it }
        if (
            !AutomaticAccountPolicy.canResolve(
                reference,
                explicitlyExternal = false
            )
        ) {
            return null
        }

        // A bank name in a message is not proof that the bank account belongs
        // to the user. Bank accounts are created only after the user confirms
        // the institution in account setup. This prevents recipients' banks
        // from becoming phantom "my accounts".
        if (
            reference.accountTypeHint ==
                AccountType.BANK
        ) {
            return null
        }

        return stableOwnedAccountIds[reference.entityKey]
            ?: accountStore.findOrCreate(
                name = reference.displayName,
                type = reference.accountTypeHint
            ).id
    }

    companion object {
        fun fingerprint(
            title: String?,
            body: String
        ): String {
            val canonical = buildString {
                append(
                    title.orEmpty()
                        .replace(Regex("""\s+"""), " ")
                        .trim()
                        .uppercase()
                )
                append("|")
                append(
                    body.replace(Regex("""\s+"""), " ")
                        .trim()
                        .uppercase()
                )
            }
            return hash(canonical)
        }

        private fun hash(value: String): String {
            val digest = MessageDigest
                .getInstance("SHA-256")
                .digest(
                    value.toByteArray(
                        Charsets.UTF_8
                    )
                )
            return digest.joinToString("") { byte ->
                "%02x".format(byte)
            }
        }

        @Volatile
        private var instance:
            FinancialUnderstandingStore? = null

        fun get(
            context: Context
        ): FinancialUnderstandingStore =
            instance ?: synchronized(this) {
                instance ?: FinancialUnderstandingStore(
                    context.applicationContext
                ).also {
                    instance = it
                }
            }
    }
}

