package com.kedevjimmy.pesatrack.data.local

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.kedevjimmy.pesatrack.security.BackupRestoreJournal

internal class PesaTrackDatabase(context: Context) : SQLiteOpenHelper(
    context.applicationContext,
    DATABASE_NAME,
    null,
    DATABASE_VERSION
) {
    private val appContext = context.applicationContext

    override fun onOpen(db: SQLiteDatabase) {
        super.onOpen(db)
        BackupRestoreJournal(appContext).recover(db)
    }

    override fun onCreate(db: SQLiteDatabase) {
        createTransactionsTable(db)
        createRulesTable(db)
        createAccountsTable(db)
        createPayCyclesTable(db)
        createDuplicateResolutionsTable(db)
        createCategoryBudgetsTable(db)
        createCustomCategoriesTable(db)
        createDebtTables(db)
        createFinancialUnderstandingTables(db)
        createIdentityGraphTables(db)
        createIdentityReviewDecisionsTable(db)
        createPersonalLearningTables(db)
        createRecurringPatternTables(db)
        createTransactionExternalReferencesTable(db)
        createLiabilityPaymentDecisionsTable(db)
        createInvestmentTables(db)
        createEntityEnrichmentCacheTable(db)
        createPaydaySnapshotTables(db)
        createCycleProtectionTable(db)
        createSavingGoalMetadataTable(db)
        createEverydayMoneyTables(db)
        createPersonalReceivableTables(db)
        createReceivableReviewTables(db)
        createOwnedTransferReviewTables(db)
        PayrollJournalSchema.statements.forEach { db.execSQL(it) }
        EvidenceJournalSchema.create(db)
        createFingerprintConflictsTable(db)
        createCashUsesTable(db)
        seedDefaultAccounts(db)
        createIndexes(db)
        createTriggers(db)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            db.execSQL("ALTER TABLE transactions ADD COLUMN direction TEXT NOT NULL DEFAULT 'NEUTRAL'")
            db.execSQL("ALTER TABLE transactions ADD COLUMN category TEXT NOT NULL DEFAULT 'UNCATEGORIZED'")
            db.execSQL("ALTER TABLE transactions ADD COLUMN review_state TEXT NOT NULL DEFAULT 'NEEDS_REVIEW'")
            db.execSQL("ALTER TABLE transactions ADD COLUMN rule_id TEXT")
            db.execSQL("ALTER TABLE transactions ADD COLUMN planning_month TEXT")
            db.execSQL("ALTER TABLE transactions ADD COLUMN reversal_of_code TEXT")
            createRulesTable(db)
        }

        if (oldVersion < 3) {
            db.execSQL(
                "ALTER TABLE transactions ADD COLUMN occurred_at_epoch_ms INTEGER NOT NULL DEFAULT 0"
            )
            db.execSQL(
                "UPDATE transactions SET occurred_at_epoch_ms = received_at_epoch_ms WHERE occurred_at_epoch_ms = 0"
            )
        }

        if (oldVersion < 4) {
            createAccountsTable(db)
            createPayCyclesTable(db)
            seedDefaultAccounts(db)

            db.execSQL("ALTER TABLE transactions ADD COLUMN account_id TEXT")
            db.execSQL("ALTER TABLE transactions ADD COLUMN linked_account_id TEXT")
            db.execSQL("ALTER TABLE transactions ADD COLUMN pay_cycle_id TEXT")
            db.execSQL("ALTER TABLE transactions ADD COLUMN cycle_candidate_reason TEXT")
            db.execSQL("ALTER TABLE transactions ADD COLUMN cycle_override TEXT")

            addColumnIfMissing(
                db,
                "smart_rules",
                "preset",
                "TEXT NOT NULL DEFAULT 'CUSTOM'"
            )
            addColumnIfMissing(
                db,
                "smart_rules",
                "planned_amount_minor",
                "INTEGER"
            )
            addColumnIfMissing(
                db,
                "smart_rules",
                "starts_pay_cycle",
                "INTEGER NOT NULL DEFAULT 0"
            )
            addColumnIfMissing(
                db,
                "smart_rules",
                "account_id",
                "TEXT"
            )
            addColumnIfMissing(
                db,
                "smart_rules",
                "linked_account_id",
                "TEXT"
            )
            addColumnIfMissing(
                db,
                "smart_rules",
                "pay_window_start_day",
                "INTEGER"
            )
            addColumnIfMissing(
                db,
                "smart_rules",
                "pay_window_end_day",
                "INTEGER"
            )
            db.execSQL(
                """
                UPDATE transactions
                SET account_id = 'account-mpesa'
                WHERE account_id IS NULL
                  AND type != 'OTHER'
                """.trimIndent()
            )
            db.execSQL(
                """
                UPDATE transactions
                SET linked_account_id = 'account-cash'
                WHERE type = 'WITHDRAWAL'
                  AND linked_account_id IS NULL
                """.trimIndent()
            )
            db.execSQL(
                """
                UPDATE smart_rules
                SET preset = 'SALARY',
                    starts_pay_cycle = 1,
                    planning_month_offset = 0
                WHERE category = 'INCOME'
                  AND direction = 'INCOME'
                """.trimIndent()
            )
        }

        if (oldVersion < 5) {
            db.execSQL("ALTER TABLE transactions ADD COLUMN counterparty_phone TEXT")
            addColumnIfMissing(
                db,
                "smart_rules",
                "counterparty_exact",
                "TEXT NOT NULL DEFAULT ''"
            )
            addColumnIfMissing(
                db,
                "smart_rules",
                "counterparty_phone_equals",
                "TEXT NOT NULL DEFAULT ''"
            )
        }

        if (oldVersion < 6) {
            db.execSQL("ALTER TABLE transactions ADD COLUMN fuliza_financed_minor INTEGER NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE transactions ADD COLUMN fuliza_access_fee_minor INTEGER NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE transactions ADD COLUMN fuliza_outstanding_minor INTEGER")
            db.execSQL("ALTER TABLE transactions ADD COLUMN fuliza_event_code TEXT")
            createFulizaEventsTable(db)
        }

        if (oldVersion < 7) {
            addColumnIfMissing(
                db,
                "money_accounts",
                "identifier",
                "TEXT"
            )
            addColumnIfMissing(
                db,
                "money_accounts",
                "opening_balance_minor",
                "INTEGER"
            )
            addColumnIfMissing(
                db,
                "money_accounts",
                "opening_balance_as_of_epoch_ms",
                "INTEGER"
            )
        }

        if (oldVersion < 8) {
            db.execSQL("ALTER TABLE transactions ADD COLUMN evidence_label TEXT")
            db.execSQL("ALTER TABLE transactions ADD COLUMN evidence_source TEXT")
            db.execSQL("ALTER TABLE transactions ADD COLUMN evidence_confidence TEXT")
            db.execSQL("ALTER TABLE transactions ADD COLUMN evidence_time_delta_ms INTEGER")
        }

        if (oldVersion < 9) {
            createDuplicateResolutionsTable(db)
        }

        if (oldVersion < 10) {
            createCategoryBudgetsTable(db)
        }

        if (oldVersion < 11) {
            createCustomCategoriesTable(db)
            db.execSQL(
                "UPDATE transactions SET category = 'EATING_OUT' WHERE category = 'LUNCH'"
            )
            db.execSQL(
                "UPDATE smart_rules SET category = 'EATING_OUT' WHERE category = 'LUNCH'"
            )
            db.execSQL(
                "UPDATE category_budgets SET category = 'EATING_OUT' WHERE category = 'LUNCH'"
            )
        }

        if (oldVersion < 12) {
            db.execSQL(
                "ALTER TABLE transactions ADD COLUMN relation_type TEXT"
            )
            db.execSQL(
                "ALTER TABLE transactions ADD COLUMN related_transaction_id INTEGER"
            )
            createDebtTables(db)
            migrateFulizaEventsToDebtLedger(db)
            db.execSQL(
                """
                UPDATE transactions
                SET direction = 'TRANSFER'
                WHERE category = 'DEBT_LOAN'
                  AND direction = 'EXPENSE'
                """.trimIndent()
            )
        }

        if (oldVersion < 13) {
            createFinancialUnderstandingTables(db)
        }

        if (oldVersion < 14) {
            addColumnIfMissing(
                db,
                "debt_accounts",
                "available_credit_minor",
                "INTEGER"
            )
            addColumnIfMissing(
                db,
                "debt_accounts",
                "available_credit_observed_at_epoch_ms",
                "INTEGER"
            )
            addColumnIfMissing(
                db,
                "debt_events",
                "available_credit_after_minor",
                "INTEGER"
            )
            addColumnIfMissing(
                db,
                "debt_events",
                "repayment_completion",
                "TEXT"
            )
            addColumnIfMissing(
                db,
                "debt_events",
                "funding_link_confidence",
                "TEXT"
            )
            addColumnIfMissing(
                db,
                "debt_events",
                "funding_link_reason",
                "TEXT"
            )
        }

        if (oldVersion < 15) {
            addColumnIfMissing(
                db,
                "debt_events",
                "funding_account_key",
                "TEXT"
            )
        }

        if (oldVersion < 16) {
            // Legacy Fuliza rows were migrated into the generic
            // debt ledger in schema v12. The provider-specific
            // staging table is no longer used at runtime.
            db.execSQL(
                "DROP TABLE IF EXISTS fuliza_events"
            )
        }

        if (oldVersion < 17) {
            addColumnIfMissing(
                db,
                "debt_events",
                "related_debt_event_id",
                "INTEGER"
            )
        }

        if (oldVersion < 18) {
            createEntityEnrichmentCacheTable(db)
        }

        if (oldVersion < 19) {
            createTransactionExternalReferencesTable(db)
            db.execSQL(
                """
                INSERT OR IGNORE INTO
                    transaction_external_references(
                        transaction_id,
                        reference_value,
                        reference_label,
                        source_kind,
                        observed_at_epoch_ms
                    )
                SELECT
                    id,
                    UPPER(transaction_code),
                    'transaction_code',
                    source_kind,
                    received_at_epoch_ms
                FROM transactions
                WHERE transaction_code IS NOT NULL
                  AND TRIM(transaction_code) != ''
                """.trimIndent()
            )
        }

        if (oldVersion < 20) {
            addColumnIfMissing(
                db,
                "debt_events",
                "funding_account_id",
                "TEXT"
            )
            addColumnIfMissing(
                db,
                "debt_events",
                "resulting_balance_observation_id",
                "INTEGER"
            )
            addColumnIfMissing(
                db,
                "debt_events",
                "balance_link_confidence",
                "TEXT"
            )
            addColumnIfMissing(
                db,
                "debt_events",
                "balance_link_reason",
                "TEXT"
            )
            db.execSQL(
                """
                UPDATE debt_events
                SET funding_account_id = (
                    SELECT confirmed_account_id
                    FROM financial_entities
                    WHERE entity_key =
                        debt_events.funding_account_key
                    LIMIT 1
                )
                WHERE funding_account_id IS NULL
                  AND funding_account_key IS NOT NULL
                """.trimIndent()
            )
        }

        if (oldVersion < 21) {
            addColumnIfMissing(
                db,
                "debt_events",
                "funding_link_user_decision",
                "TEXT"
            )
            addColumnIfMissing(
                db,
                "debt_events",
                "balance_link_user_decision",
                "TEXT"
            )
        }

        if (oldVersion < 22) {
            createLiabilityPaymentDecisionsTable(db)
        }

        if (oldVersion < 23) {
            createInvestmentTables(db)
        }

        if (oldVersion < 24) {
            addColumnIfMissing(
                db,
                "investment_events",
                "settlement_user_decision",
                "TEXT"
            )
            addColumnIfMissing(
                db,
                "investment_events",
                "settlement_confidence",
                "TEXT"
            )
            addColumnIfMissing(
                db,
                "investment_events",
                "settlement_reason",
                "TEXT"
            )
        }

        if (oldVersion < 25) {
            createPaydaySnapshotTables(db)
            db.execSQL(
                """
                UPDATE financial_entities
                SET ownership_hint = 'UNKNOWN'
                WHERE confirmed_account_id IS NULL
                  AND nature_hint != 'LIABILITY'
                """.trimIndent()
            )
            db.execSQL(
                """
                UPDATE financial_entities
                SET ownership_hint = 'UNKNOWN',
                    confirmed_account_id = NULL
                WHERE account_type_hint = 'BANK'
                  AND nature_hint != 'LIABILITY'
                """.trimIndent()
            )
            db.execSQL(
                """
                UPDATE financial_entities
                SET ownership_hint = 'UNKNOWN',
                    confirmed_account_id = NULL
                WHERE provider_key IN (
                        'SAFARICOM_MPESA',
                        'NCBA_MSHWARI_SAVINGS',
                        'NCBA_MSHWARI_LOCK_SAVINGS'
                      )
                  AND NOT EXISTS (
                        SELECT 1
                        FROM money_accounts
                        WHERE id = 'account-mpesa'
                          AND identifier IS NOT NULL
                          AND TRIM(identifier) != ''
                      )
                """.trimIndent()
            )
        }

        if (oldVersion < 26) {
            createCycleProtectionTable(db)
        }

        if (oldVersion < 27) {
            migrateMshwariLockSavingsAliases(
                db
            )
        }

        if (oldVersion < 28) {
            createIdentityGraphTables(db)
        }

        if (oldVersion < 29) {
            createIdentityReviewDecisionsTable(db)
        }

        if (oldVersion < 30) {
            createPersonalLearningTables(db)
        }

        if (oldVersion < 31) {
            createRecurringPatternTables(db)
        }

        if (oldVersion < 32) {
            createSavingGoalMetadataTable(db)
        }

        if (oldVersion < 35) createEverydayMoneyTables(db)

        if (oldVersion < 34) {
            // NULL means legacy provenance was not recorded; never assume
            // that net cash received was the principal owed.
            addColumnIfMissing(db, "debt_events", "amount_is_net_proceeds", "INTEGER")
        }

        if (oldVersion < 36) createPersonalReceivableTables(db)
        if (oldVersion < 37) createReceivableReviewTables(db)
        if (oldVersion < 38) createOwnedTransferReviewTables(db)
        if (oldVersion < 39) PayrollJournalSchema.statements.forEach { db.execSQL(it) }
        if (oldVersion < 40) EvidenceJournalSchema.create(db)
        if (oldVersion < 41) createFingerprintConflictsTable(db)
        if (oldVersion < 42) createCashUsesTable(db)

        createIndexes(db)
        createTriggers(db)
    }

    private fun migrateMshwariLockSavingsAliases(
        db: SQLiteDatabase
    ) {
        val canonicalName =
            "M-Shwari Lock Savings"
        val canonicalId =
            db.rawQuery(
                """
                SELECT id
                FROM money_accounts
                WHERE type = 'SAVINGS'
                  AND LOWER(name) =
                      LOWER(?)
                LIMIT 1
                """.trimIndent(),
                arrayOf(canonicalName)
            ).use { cursor ->
                if (
                    cursor.moveToFirst()
                ) {
                    cursor.getString(0)
                } else {
                    null
                }
            }

        val legacyIds =
            db.rawQuery(
                """
                SELECT id
                FROM money_accounts
                WHERE type = 'SAVINGS'
                  AND LOWER(TRIM(name)) IN (
                      'lock savings',
                      'lock saving'
                  )
                ORDER BY created_at_epoch_ms ASC
                """.trimIndent(),
                null
            ).use { cursor ->
                buildList {
                    while (
                        cursor.moveToNext()
                    ) {
                        add(
                            cursor.getString(0)
                        )
                    }
                }
            }

        if (
            canonicalId == null &&
            legacyIds.isEmpty()
        ) {
            return
        }

        val targetId =
            canonicalId
                ?: legacyIds.first()

        db.execSQL(
            """
            UPDATE money_accounts
            SET name = ?,
                enabled = 1,
                updated_at_epoch_ms = ?
            WHERE id = ?
            """.trimIndent(),
            arrayOf<Any>(
                canonicalName,
                System.currentTimeMillis(),
                targetId
            )
        )

        legacyIds
            .filterNot {
                it == targetId
            }
            .forEach { legacyId ->
                db.execSQL(
                    """
                    UPDATE money_accounts
                    SET opening_balance_minor =
                        COALESCE(
                            opening_balance_minor,
                            (
                                SELECT opening_balance_minor
                                FROM money_accounts
                                WHERE id = ?
                            )
                        ),
                        opening_balance_as_of_epoch_ms =
                        COALESCE(
                            opening_balance_as_of_epoch_ms,
                            (
                                SELECT opening_balance_as_of_epoch_ms
                                FROM money_accounts
                                WHERE id = ?
                            )
                        )
                    WHERE id = ?
                    """.trimIndent(),
                    arrayOf(
                        legacyId,
                        legacyId,
                        targetId
                    )
                )

                listOf(
                    "transactions" to
                        "account_id",
                    "transactions" to
                        "linked_account_id",
                    "smart_rules" to
                        "account_id",
                    "smart_rules" to
                        "linked_account_id",
                    "debt_events" to
                        "funding_account_id",
                    "financial_entities" to
                        "confirmed_account_id",
                    "account_balance_observations" to
                        "account_id",
                    "payday_snapshots" to
                        "salary_account_id"
                ).forEach {
                        (table, column) ->
                    db.execSQL(
                        """
                        UPDATE $table
                        SET $column = ?
                        WHERE $column = ?
                        """.trimIndent(),
                        arrayOf(
                            targetId,
                            legacyId
                        )
                    )
                }

                db.execSQL(
                    """
                    INSERT OR IGNORE INTO
                        payday_snapshot_accounts(
                            snapshot_id,
                            account_id,
                            account_name,
                            account_type,
                            balance_minor,
                            balance_quality,
                            reference_epoch_ms,
                            spendability
                        )
                    SELECT
                        snapshot_id,
                        ?,
                        ?,
                        account_type,
                        balance_minor,
                        balance_quality,
                        reference_epoch_ms,
                        spendability
                    FROM payday_snapshot_accounts
                    WHERE account_id = ?
                    """.trimIndent(),
                    arrayOf(
                        targetId,
                        canonicalName,
                        legacyId
                    )
                )
                db.execSQL(
                    """
                    DELETE FROM
                        payday_snapshot_accounts
                    WHERE account_id = ?
                    """.trimIndent(),
                    arrayOf(legacyId)
                )
                db.execSQL(
                    """
                    UPDATE money_accounts
                    SET enabled = 0,
                        updated_at_epoch_ms = ?
                    WHERE id = ?
                    """.trimIndent(),
                    arrayOf<Any>(
                        System.currentTimeMillis(),
                        legacyId
                    )
                )
            }

        db.execSQL(
            """
            UPDATE financial_entities
            SET display_name = ?,
                provider_key =
                    COALESCE(
                        provider_key,
                        'NCBA_MSHWARI_LOCK_SAVINGS'
                    ),
                account_type_hint = 'SAVINGS',
                confirmed_account_id =
                    CASE
                        WHEN confirmed_account_id
                            IS NOT NULL
                        THEN ?
                        ELSE confirmed_account_id
                    END
            WHERE UPPER(
                    REPLACE(
                        REPLACE(
                            display_name,
                            '-',
                            ' '
                        ),
                        '_',
                        ' '
                    )
                  ) IN (
                    'LOCK SAVINGS',
                    'LOCK SAVING',
                    'M SHWARI LOCK SAVINGS'
                  )
            """.trimIndent(),
            arrayOf(
                canonicalName,
                targetId
            )
        )
    }

    private fun addColumnIfMissing(
        db: SQLiteDatabase,
        table: String,
        column: String,
        definition: String
    ) {
        val exists = db.rawQuery(
            "PRAGMA table_info($table)",
            null
        ).use { cursor ->
            val nameIndex =
                cursor.getColumnIndexOrThrow("name")
            var found = false
            while (cursor.moveToNext()) {
                if (cursor.getString(nameIndex) == column) {
                    found = true
                    break
                }
            }
            found
        }

        if (!exists) {
            db.execSQL(
                "ALTER TABLE $table ADD COLUMN " +
                    "$column $definition"
            )
        }
    }

    private fun createTransactionsTable(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE transactions (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                transaction_code TEXT,
                fingerprint TEXT NOT NULL UNIQUE,
                type TEXT NOT NULL,
                amount_minor INTEGER NOT NULL,
                fee_minor INTEGER NOT NULL,
                balance_minor INTEGER,
                counterparty TEXT,
                counterparty_phone TEXT,
                occurred_at_text TEXT,
                occurred_at_epoch_ms INTEGER NOT NULL,
                received_at_epoch_ms INTEGER NOT NULL,
                source_package TEXT,
                source_kind TEXT NOT NULL,
                created_at_epoch_ms INTEGER NOT NULL,
                direction TEXT NOT NULL DEFAULT 'NEUTRAL',
                category TEXT NOT NULL DEFAULT 'UNCATEGORIZED',
                review_state TEXT NOT NULL DEFAULT 'NEEDS_REVIEW',
                rule_id TEXT,
                planning_month TEXT,
                reversal_of_code TEXT,
                account_id TEXT,
                linked_account_id TEXT,
                pay_cycle_id TEXT,
                cycle_candidate_reason TEXT,
                cycle_override TEXT,
                fuliza_financed_minor INTEGER NOT NULL DEFAULT 0,
                fuliza_access_fee_minor INTEGER NOT NULL DEFAULT 0,
                fuliza_outstanding_minor INTEGER,
                fuliza_event_code TEXT,
                evidence_label TEXT,
                evidence_source TEXT,
                evidence_confidence TEXT,
                evidence_time_delta_ms INTEGER,
                relation_type TEXT,
                related_transaction_id INTEGER
            )
            """.trimIndent()
        )
    }

    /** Which withdrawal a cash payment came from. The payment holds the amount, so it is never kept twice. */
    private fun createCashUsesTable(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE IF NOT EXISTS cash_uses (spending_id INTEGER PRIMARY KEY, withdrawal_id INTEGER NOT NULL, " +
            "FOREIGN KEY(spending_id) REFERENCES transactions(id) ON DELETE CASCADE DEFERRABLE INITIALLY DEFERRED, " +
            "FOREIGN KEY(withdrawal_id) REFERENCES transactions(id) ON DELETE CASCADE DEFERRABLE INITIALLY DEFERRED)")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_cash_uses_withdrawal ON cash_uses(withdrawal_id)")
        db.execSQL("CREATE TRIGGER IF NOT EXISTS trg_delete_cash_uses AFTER DELETE ON transactions " +
            "BEGIN DELETE FROM cash_uses WHERE spending_id = OLD.id OR withdrawal_id = OLD.id; END")
    }

    private fun createFingerprintConflictsTable(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS fingerprint_conflicts (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                existing_transaction_id INTEGER NOT NULL,
                evidence_digest TEXT NOT NULL UNIQUE,
                source_kind TEXT NOT NULL,
                transaction_code TEXT NOT NULL,
                type TEXT NOT NULL,
                amount_minor INTEGER NOT NULL,
                fee_minor INTEGER NOT NULL,
                occurred_at_epoch_ms INTEGER NOT NULL,
                review_state TEXT NOT NULL DEFAULT 'PENDING',
                FOREIGN KEY(existing_transaction_id) REFERENCES transactions(id)
                    ON DELETE RESTRICT DEFERRABLE INITIALLY DEFERRED
            )
            """.trimIndent()
        )
    }

    private fun createRulesTable(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS smart_rules (
                id TEXT PRIMARY KEY,
                name TEXT NOT NULL,
                counterparty_contains TEXT NOT NULL DEFAULT '',
                notification_title_contains TEXT NOT NULL DEFAULT '',
                message_contains TEXT NOT NULL DEFAULT '',
                category TEXT NOT NULL,
                direction TEXT NOT NULL,
                maximum_amount_minor INTEGER,
                planning_month_offset INTEGER NOT NULL DEFAULT 0,
                display_label TEXT,
                enabled INTEGER NOT NULL DEFAULT 1,
                preset TEXT NOT NULL DEFAULT 'CUSTOM',
                planned_amount_minor INTEGER,
                starts_pay_cycle INTEGER NOT NULL DEFAULT 0,
                account_id TEXT,
                linked_account_id TEXT,
                pay_window_start_day INTEGER,
                pay_window_end_day INTEGER,
                counterparty_exact TEXT NOT NULL DEFAULT '',
                counterparty_phone_equals TEXT NOT NULL DEFAULT '',
                created_at_epoch_ms INTEGER NOT NULL,
                updated_at_epoch_ms INTEGER NOT NULL
            )
            """.trimIndent()
        )
    }

    private fun createAccountsTable(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS money_accounts (
                id TEXT PRIMARY KEY,
                name TEXT NOT NULL,
                type TEXT NOT NULL,
                enabled INTEGER NOT NULL DEFAULT 1,
                identifier TEXT,
                opening_balance_minor INTEGER,
                opening_balance_as_of_epoch_ms INTEGER,
                created_at_epoch_ms INTEGER NOT NULL,
                updated_at_epoch_ms INTEGER NOT NULL
            )
            """.trimIndent()
        )
    }

    private fun createPayCyclesTable(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS pay_cycles (
                id TEXT PRIMARY KEY,
                start_transaction_id INTEGER NOT NULL UNIQUE,
                start_epoch_ms INTEGER NOT NULL,
                end_epoch_ms INTEGER,
                opening_income_minor INTEGER NOT NULL,
                carryover_minor INTEGER NOT NULL DEFAULT 0,
                ending_tracked_minor INTEGER,
                state TEXT NOT NULL,
                created_at_epoch_ms INTEGER NOT NULL,
                updated_at_epoch_ms INTEGER NOT NULL
            )
            """.trimIndent()
        )
    }

    private fun createFulizaEventsTable(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS fuliza_events (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                event_key TEXT NOT NULL UNIQUE,
                transaction_code TEXT,
                financed_amount_minor INTEGER NOT NULL,
                access_fee_minor INTEGER NOT NULL,
                outstanding_amount_minor INTEGER,
                available_limit_minor INTEGER,
                occurred_at_epoch_ms INTEGER NOT NULL,
                source_package TEXT,
                source_kind TEXT NOT NULL,
                linked_transaction_id INTEGER,
                created_at_epoch_ms INTEGER NOT NULL
            )
            """.trimIndent()
        )
    }

    private fun createDuplicateResolutionsTable(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS duplicate_resolutions (
                pair_key TEXT PRIMARY KEY,
                first_transaction_id INTEGER NOT NULL,
                second_transaction_id INTEGER NOT NULL,
                decision TEXT NOT NULL,
                created_at_epoch_ms INTEGER NOT NULL,
                updated_at_epoch_ms INTEGER NOT NULL
            )
            """.trimIndent()
        )
    }

    private fun createCategoryBudgetsTable(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS category_budgets (
                category TEXT PRIMARY KEY,
                limit_minor INTEGER NOT NULL,
                created_at_epoch_ms INTEGER NOT NULL,
                updated_at_epoch_ms INTEGER NOT NULL
            )
            """.trimIndent()
        )
    }

    private fun createCustomCategoriesTable(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS custom_categories (
                id TEXT PRIMARY KEY,
                label TEXT NOT NULL UNIQUE COLLATE NOCASE,
                kind TEXT NOT NULL DEFAULT 'EXPENSE',
                created_at_epoch_ms INTEGER NOT NULL,
                updated_at_epoch_ms INTEGER NOT NULL
            )
            """.trimIndent()
        )
    }

    private fun createDebtTables(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS debt_accounts (
                id TEXT PRIMARY KEY,
                provider_key TEXT NOT NULL UNIQUE,
                name TEXT NOT NULL,
                outstanding_minor INTEGER NOT NULL DEFAULT 0,
                balance_quality TEXT NOT NULL DEFAULT 'ESTIMATED',
                last_observed_at_epoch_ms INTEGER,
                available_credit_minor INTEGER,
                available_credit_observed_at_epoch_ms INTEGER,
                created_at_epoch_ms INTEGER NOT NULL,
                updated_at_epoch_ms INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS debt_events (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                event_key TEXT NOT NULL UNIQUE,
                debt_account_id TEXT NOT NULL,
                event_type TEXT NOT NULL,
                amount_minor INTEGER NOT NULL,
                fee_minor INTEGER NOT NULL DEFAULT 0,
                outstanding_after_minor INTEGER,
                amount_is_net_proceeds INTEGER,
                linked_transaction_id INTEGER,
                related_debt_event_id INTEGER,
                wallet_balance_after_minor INTEGER,
                funding_account_key TEXT,
                funding_account_id TEXT,
                resulting_balance_observation_id INTEGER,
                balance_link_confidence TEXT,
                balance_link_reason TEXT,
                available_credit_after_minor INTEGER,
                repayment_completion TEXT,
                funding_link_confidence TEXT,
                funding_link_reason TEXT,
                funding_link_user_decision TEXT,
                balance_link_user_decision TEXT,
                source_package TEXT,
                source_kind TEXT NOT NULL,
                occurred_at_epoch_ms INTEGER NOT NULL,
                created_at_epoch_ms INTEGER NOT NULL
            )
            """.trimIndent()
        )

        val now = System.currentTimeMillis()
        db.execSQL(
            """
            INSERT OR IGNORE INTO debt_accounts(
                id, provider_key, name, outstanding_minor,
                balance_quality, created_at_epoch_ms,
                updated_at_epoch_ms
            ) VALUES(
                'debt-fuliza-mpesa',
                'SAFARICOM_FULIZA',
                'Fuliza M-PESA',
                0,
                'ESTIMATED',
                $now,
                $now
            )
            """.trimIndent()
        )
    }

    private fun migrateFulizaEventsToDebtLedger(
        db: SQLiteDatabase
    ) {
        val now = System.currentTimeMillis()

        db.execSQL(
            """
            INSERT OR IGNORE INTO debt_events(
                event_key,
                debt_account_id,
                event_type,
                amount_minor,
                fee_minor,
                outstanding_after_minor,
                linked_transaction_id,
                wallet_balance_after_minor,
                source_package,
                source_kind,
                occurred_at_epoch_ms,
                created_at_epoch_ms
            )
            SELECT
                'fuliza-drawdown:' || event_key,
                'debt-fuliza-mpesa',
                'DRAWDOWN',
                financed_amount_minor,
                access_fee_minor,
                outstanding_amount_minor,
                linked_transaction_id,
                NULL,
                source_package,
                source_kind,
                occurred_at_epoch_ms,
                $now
            FROM fuliza_events
            """.trimIndent()
        )

        db.execSQL(
            """
            UPDATE debt_accounts
            SET outstanding_minor = COALESCE(
                    (
                        SELECT outstanding_amount_minor
                        FROM fuliza_events
                        WHERE outstanding_amount_minor IS NOT NULL
                        ORDER BY occurred_at_epoch_ms DESC, id DESC
                        LIMIT 1
                    ),
                    outstanding_minor
                ),
                balance_quality = CASE
                    WHEN EXISTS(
                        SELECT 1
                        FROM fuliza_events
                        WHERE outstanding_amount_minor IS NOT NULL
                    ) THEN 'OBSERVED'
                    ELSE balance_quality
                END,
                last_observed_at_epoch_ms = (
                    SELECT occurred_at_epoch_ms
                    FROM fuliza_events
                    WHERE outstanding_amount_minor IS NOT NULL
                    ORDER BY occurred_at_epoch_ms DESC, id DESC
                    LIMIT 1
                ),
                updated_at_epoch_ms = $now
            WHERE id = 'debt-fuliza-mpesa'
            """.trimIndent()
        )
    }

    private fun createIdentityGraphTables(
        db: SQLiteDatabase
    ) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS identity_nodes (
                identity_id TEXT PRIMARY KEY,
                kind TEXT NOT NULL,
                canonical_name TEXT NOT NULL,
                ownership TEXT NOT NULL,
                confidence TEXT NOT NULL,
                user_confirmed INTEGER NOT NULL DEFAULT 0,
                first_seen_epoch_ms INTEGER NOT NULL,
                last_seen_epoch_ms INTEGER NOT NULL,
                updated_at_epoch_ms INTEGER NOT NULL
            )
            """.trimIndent()
        )

        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS identity_aliases (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                identity_id TEXT NOT NULL,
                alias_type TEXT NOT NULL,
                normalized_value TEXT NOT NULL,
                display_value TEXT NOT NULL,
                source TEXT NOT NULL,
                confidence TEXT NOT NULL,
                user_confirmed INTEGER NOT NULL DEFAULT 0,
                first_seen_epoch_ms INTEGER NOT NULL,
                last_seen_epoch_ms INTEGER NOT NULL,
                occurrence_count INTEGER NOT NULL DEFAULT 1,
                UNIQUE(
                    identity_id,
                    alias_type,
                    normalized_value
                )
            )
            """.trimIndent()
        )

        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS identity_links (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                source_identity_id TEXT NOT NULL,
                target_identity_id TEXT NOT NULL,
                relation_type TEXT NOT NULL,
                source TEXT NOT NULL,
                confidence TEXT NOT NULL,
                user_confirmed INTEGER NOT NULL DEFAULT 0,
                first_seen_epoch_ms INTEGER NOT NULL,
                last_seen_epoch_ms INTEGER NOT NULL,
                occurrence_count INTEGER NOT NULL DEFAULT 1,
                UNIQUE(
                    source_identity_id,
                    target_identity_id,
                    relation_type
                )
            )
            """.trimIndent()
        )

        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS identity_observations (
                transaction_id INTEGER PRIMARY KEY,
                identity_id TEXT NOT NULL,
                account_id TEXT,
                linked_account_id TEXT,
                direction TEXT NOT NULL,
                observed_name TEXT,
                observed_phone TEXT,
                own_transfer_candidate INTEGER NOT NULL DEFAULT 0,
                occurred_at_epoch_ms INTEGER NOT NULL
            )
            """.trimIndent()
        )
    }

    private fun createIdentityReviewDecisionsTable(
        db: SQLiteDatabase
    ) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS identity_review_decisions (
                prompt_type TEXT NOT NULL,
                identity_id TEXT NOT NULL,
                decision TEXT NOT NULL,
                evidence_count INTEGER NOT NULL DEFAULT 0,
                updated_at_epoch_ms INTEGER NOT NULL,
                PRIMARY KEY(prompt_type, identity_id)
            )
            """.trimIndent()
        )
    }

    private fun createPersonalLearningTables(
        db: SQLiteDatabase
    ) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS identity_category_preferences (
                identity_id TEXT PRIMARY KEY,
                category_id TEXT NOT NULL,
                direction TEXT NOT NULL,
                confirmation_count INTEGER NOT NULL DEFAULT 1,
                source_transaction_id INTEGER NOT NULL,
                created_at_epoch_ms INTEGER NOT NULL,
                updated_at_epoch_ms INTEGER NOT NULL
            )
            """.trimIndent()
        )

        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS personal_learning_applications (
                transaction_id INTEGER PRIMARY KEY,
                identity_id TEXT NOT NULL,
                category_id TEXT NOT NULL,
                direction TEXT NOT NULL,
                confidence TEXT NOT NULL,
                confirmation_count INTEGER NOT NULL DEFAULT 1,
                applied_at_epoch_ms INTEGER NOT NULL
            )
            """.trimIndent()
        )
    }

    private fun createRecurringPatternTables(
        db: SQLiteDatabase
    ) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS recurring_pattern_decisions (
                pattern_key TEXT PRIMARY KEY,
                decision TEXT NOT NULL,
                evidence_count INTEGER NOT NULL DEFAULT 0,
                updated_at_epoch_ms INTEGER NOT NULL
            )
            """.trimIndent()
        )
    }

    private fun createFinancialUnderstandingTables(
        db: SQLiteDatabase
    ) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS financial_entities (
                entity_key TEXT PRIMARY KEY,
                display_name TEXT NOT NULL,
                provider_key TEXT,
                account_type_hint TEXT NOT NULL,
                ownership_hint TEXT NOT NULL,
                nature_hint TEXT NOT NULL,
                confirmed_account_id TEXT,
                first_seen_epoch_ms INTEGER NOT NULL,
                last_seen_epoch_ms INTEGER NOT NULL
            )
            """.trimIndent()
        )

        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS account_balance_observations (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                observation_key TEXT NOT NULL UNIQUE,
                entity_key TEXT NOT NULL,
                account_id TEXT,
                balance_minor INTEGER NOT NULL,
                confidence TEXT NOT NULL,
                observed_at_epoch_ms INTEGER NOT NULL,
                source_package TEXT,
                source_kind TEXT NOT NULL,
                created_at_epoch_ms INTEGER NOT NULL
            )
            """.trimIndent()
        )

        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS financial_events (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                event_key TEXT NOT NULL UNIQUE,
                event_type TEXT NOT NULL,
                amount_minor INTEGER NOT NULL,
                fee_minor INTEGER NOT NULL DEFAULT 0,
                source_entity_key TEXT,
                destination_entity_key TEXT,
                confidence TEXT NOT NULL,
                status TEXT NOT NULL,
                linked_transaction_id INTEGER,
                occurred_at_epoch_ms INTEGER NOT NULL,
                source_package TEXT,
                source_kind TEXT NOT NULL,
                created_at_epoch_ms INTEGER NOT NULL
            )
            """.trimIndent()
        )
    }

    private fun createTransactionExternalReferencesTable(
        db: SQLiteDatabase
    ) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS transaction_external_references (
                transaction_id INTEGER NOT NULL,
                reference_value TEXT NOT NULL,
                reference_label TEXT,
                source_kind TEXT,
                observed_at_epoch_ms INTEGER NOT NULL,
                PRIMARY KEY(transaction_id, reference_value)
            )
            """.trimIndent()
        )
    }

    private fun createLiabilityPaymentDecisionsTable(
        db: SQLiteDatabase
    ) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS
                liability_payment_decisions (
                    transaction_id INTEGER PRIMARY KEY,
                    decision TEXT NOT NULL,
                    debt_account_id TEXT,
                    created_at_epoch_ms INTEGER NOT NULL
                )
            """.trimIndent()
        )
    }

    private fun createInvestmentTables(
        db: SQLiteDatabase
    ) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS investment_events (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                event_key TEXT NOT NULL UNIQUE,
                event_type TEXT NOT NULL,
                instrument_key TEXT NOT NULL,
                instrument_label TEXT NOT NULL,
                quantity_microunits INTEGER NOT NULL,
                value_minor INTEGER,
                linked_transaction_id INTEGER,
                settlement_user_decision TEXT,
                settlement_confidence TEXT,
                settlement_reason TEXT,
                primary_reference TEXT,
                source_package TEXT,
                source_kind TEXT NOT NULL,
                occurred_at_epoch_ms INTEGER NOT NULL,
                created_at_epoch_ms INTEGER NOT NULL
            )
            """.trimIndent()
        )

        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS investment_event_references (
                investment_event_id INTEGER NOT NULL,
                reference_value TEXT NOT NULL,
                PRIMARY KEY(
                    investment_event_id,
                    reference_value
                )
            )
            """.trimIndent()
        )

        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS investment_positions (
                instrument_key TEXT PRIMARY KEY,
                instrument_label TEXT NOT NULL,
                net_observed_quantity_microunits INTEGER NOT NULL DEFAULT 0,
                quality TEXT NOT NULL DEFAULT 'OBSERVED_EVENTS_ONLY',
                updated_at_epoch_ms INTEGER NOT NULL
            )
            """.trimIndent()
        )
    }

    private fun createOwnedTransferReviewTables(db: SQLiteDatabase) {
        db.execSQL("""
            CREATE TABLE IF NOT EXISTS account_ownership_consents (
                account_id TEXT PRIMARY KEY,
                decision TEXT NOT NULL CHECK(decision IN ('CONFIRMED','REJECTED')),
                revision INTEGER NOT NULL CHECK(revision > 0),
                updated_at_epoch_ms INTEGER NOT NULL,
                FOREIGN KEY(account_id) REFERENCES money_accounts(id) ON DELETE CASCADE DEFERRABLE INITIALLY DEFERRED
            )
        """.trimIndent())
        db.execSQL("""
            CREATE TABLE IF NOT EXISTS owned_transfer_review_decisions (
                pair_key TEXT PRIMARY KEY,
                source_transaction_id INTEGER NOT NULL,
                destination_transaction_id INTEGER NOT NULL,
                source_snapshot_hash TEXT NOT NULL,
                destination_snapshot_hash TEXT NOT NULL,
                source_ownership_revision INTEGER NOT NULL CHECK(source_ownership_revision > 0),
                destination_ownership_revision INTEGER NOT NULL CHECK(destination_ownership_revision > 0),
                decision TEXT NOT NULL CHECK(decision IN ('CONFIRMED','REJECTED','DEFERRED')),
                source_before TEXT,
                destination_before TEXT,
                updated_at_epoch_ms INTEGER NOT NULL,
                CHECK(source_transaction_id != destination_transaction_id),
                FOREIGN KEY(source_transaction_id) REFERENCES transactions(id) ON DELETE CASCADE DEFERRABLE INITIALLY DEFERRED,
                FOREIGN KEY(destination_transaction_id) REFERENCES transactions(id) ON DELETE CASCADE DEFERRABLE INITIALLY DEFERRED
            )
        """.trimIndent())
        db.execSQL("""
            CREATE TRIGGER IF NOT EXISTS trg_b2_delete_account_consent AFTER DELETE ON money_accounts
            BEGIN DELETE FROM account_ownership_consents WHERE account_id=OLD.id; END
        """.trimIndent())
        db.execSQL("""
            CREATE TRIGGER IF NOT EXISTS trg_b2_delete_transfer_review AFTER DELETE ON transactions
            BEGIN DELETE FROM owned_transfer_review_decisions
                WHERE source_transaction_id=OLD.id OR destination_transaction_id=OLD.id; END
        """.trimIndent())
        val financialFields = listOf("id", "type", "direction", "category", "review_state", "account_id", "linked_account_id",
            "amount_minor", "fee_minor", "balance_minor", "occurred_at_epoch_ms", "rule_id", "planning_month",
            "relation_type", "related_transaction_id", "cycle_override", "cycle_candidate_reason",
            "fuliza_financed_minor", "fuliza_access_fee_minor", "fuliza_outstanding_minor", "fuliza_event_code", "evidence_source")
        val changed = financialFields.joinToString(" OR ") { "NEW.$it IS NOT OLD.$it" }
        // The paired undo first changes the decision inside its own atomic transaction.
        // This boundary also protects callers in other stores and future edit surfaces.
        // pay_cycle_id is derived by broad salary rebuilds and may change without editing money.
        db.execSQL("""
            CREATE TRIGGER IF NOT EXISTS trg_b2_guard_pair_update BEFORE UPDATE ON transactions
            WHEN ($changed) AND EXISTS (SELECT 1 FROM owned_transfer_review_decisions
              WHERE decision='CONFIRMED' AND (source_transaction_id=OLD.id OR destination_transaction_id=OLD.id))
            BEGIN SELECT RAISE(ABORT, 'Undo the transfer match before editing this entry.'); END
        """.trimIndent())
        db.execSQL("""
            CREATE TRIGGER IF NOT EXISTS trg_b2_guard_pair_delete BEFORE DELETE ON transactions
            WHEN EXISTS (SELECT 1 FROM owned_transfer_review_decisions WHERE decision='CONFIRMED'
              AND (source_transaction_id=OLD.id OR destination_transaction_id=OLD.id))
            BEGIN SELECT RAISE(ABORT, 'Undo the transfer match before deleting this entry.'); END
        """.trimIndent())
    }

    private fun createReceivableReviewTables(db: SQLiteDatabase) {
        db.execSQL("""
            CREATE TABLE IF NOT EXISTS personal_receivable_review_exclusions (
                person_id TEXT NOT NULL,
                transaction_id INTEGER NOT NULL,
                created_at_epoch_ms INTEGER NOT NULL,
                PRIMARY KEY(person_id, transaction_id),
                FOREIGN KEY(person_id) REFERENCES personal_receivable_people(id),
                FOREIGN KEY(transaction_id) REFERENCES transactions(id) ON DELETE CASCADE
            )
        """.trimIndent())
        db.execSQL("CREATE TRIGGER IF NOT EXISTS trg_delete_receivable_review AFTER DELETE ON transactions BEGIN DELETE FROM personal_receivable_review_exclusions WHERE transaction_id = OLD.id; END")
    }

    private fun createPersonalReceivableTables(db: SQLiteDatabase) {
        db.execSQL("""
            CREATE TABLE IF NOT EXISTS personal_receivable_people (
                id TEXT PRIMARY KEY,
                display_name TEXT NOT NULL,
                phone TEXT,
                created_at_epoch_ms INTEGER NOT NULL
            )
        """.trimIndent())
        db.execSQL("""
            CREATE TABLE IF NOT EXISTS personal_receivable_events (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                event_key TEXT NOT NULL UNIQUE,
                person_id TEXT NOT NULL,
                kind TEXT NOT NULL CHECK (kind IN ('LENT', 'REPAID')),
                amount_minor INTEGER NOT NULL CHECK (amount_minor > 0),
                occurred_at_epoch_ms INTEGER NOT NULL,
                linked_transaction_id INTEGER,
                memo TEXT,
                created_at_epoch_ms INTEGER NOT NULL,
                FOREIGN KEY(person_id) REFERENCES personal_receivable_people(id)
            )
        """.trimIndent())
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_receivable_events_person ON personal_receivable_events(person_id, occurred_at_epoch_ms)")
        // NULL allows multiple explicitly recorded non-cash manual events.
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS idx_receivable_linked_transaction ON personal_receivable_events(linked_transaction_id) WHERE linked_transaction_id IS NOT NULL")
    }

    private fun createEverydayMoneyTables(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE IF NOT EXISTS transaction_allocations (transaction_id INTEGER NOT NULL, position INTEGER NOT NULL, category TEXT NOT NULL, amount_minor INTEGER NOT NULL CHECK(amount_minor > 0), PRIMARY KEY(transaction_id, position), FOREIGN KEY(transaction_id) REFERENCES transactions(id) ON DELETE CASCADE DEFERRABLE INITIALLY DEFERRED)")
        db.execSQL("CREATE TABLE IF NOT EXISTS flexible_budget_options (category TEXT PRIMARY KEY, cadence TEXT NOT NULL, anchor INTEGER NOT NULL, carry_unused INTEGER NOT NULL, starts_at_epoch_ms INTEGER NOT NULL)")
        db.execSQL("CREATE TABLE IF NOT EXISTS statement_import_entries (import_key TEXT PRIMARY KEY, account_id TEXT NOT NULL)")
        db.execSQL("CREATE TRIGGER IF NOT EXISTS trg_delete_transaction_allocations AFTER DELETE ON transactions BEGIN DELETE FROM transaction_allocations WHERE transaction_id = OLD.id; END")
    }

    private fun createSavingGoalMetadataTable(
        db: SQLiteDatabase
    ) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS saving_goal_metadata (
                rule_id TEXT PRIMARY KEY,
                total_target_minor INTEGER,
                target_date_epoch_ms INTEGER,
                created_at_epoch_ms INTEGER NOT NULL,
                updated_at_epoch_ms INTEGER NOT NULL
            )
            """.trimIndent()
        )
    }

    private fun createCycleProtectionTable(
        db: SQLiteDatabase
    ) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS cycle_protections (
                cycle_start_transaction_id INTEGER PRIMARY KEY,
                amount_minor INTEGER NOT NULL DEFAULT 0,
                label TEXT NOT NULL DEFAULT 'Protected money',
                created_at_epoch_ms INTEGER NOT NULL,
                updated_at_epoch_ms INTEGER NOT NULL
            )
            """.trimIndent()
        )
    }

    private fun createPaydaySnapshotTables(
        db: SQLiteDatabase
    ) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS payday_snapshots (
                id TEXT PRIMARY KEY,
                salary_transaction_id INTEGER NOT NULL UNIQUE,
                salary_epoch_ms INTEGER NOT NULL,
                salary_account_id TEXT,
                salary_amount_minor INTEGER NOT NULL,
                liquid_carryover_minor INTEGER NOT NULL DEFAULT 0,
                protected_savings_minor INTEGER NOT NULL DEFAULT 0,
                debt_outstanding_minor INTEGER NOT NULL DEFAULT 0,
                unknown_liquid_account_count INTEGER NOT NULL DEFAULT 0,
                known_liquid_account_count INTEGER NOT NULL DEFAULT 0,
                created_at_epoch_ms INTEGER NOT NULL,
                updated_at_epoch_ms INTEGER NOT NULL
            )
            """.trimIndent()
        )

        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS payday_snapshot_accounts (
                snapshot_id TEXT NOT NULL,
                account_id TEXT NOT NULL,
                account_name TEXT NOT NULL,
                account_type TEXT NOT NULL,
                balance_minor INTEGER,
                balance_quality TEXT NOT NULL,
                reference_epoch_ms INTEGER,
                spendability TEXT NOT NULL,
                PRIMARY KEY(snapshot_id, account_id)
            )
            """.trimIndent()
        )
    }

    private fun createEntityEnrichmentCacheTable(
        db: SQLiteDatabase
    ) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS entity_enrichment_cache (
                descriptor_key TEXT PRIMARY KEY,
                canonical_name TEXT NOT NULL,
                domain TEXT,
                logo_url TEXT,
                category_hint TEXT,
                confidence TEXT NOT NULL,
                source TEXT NOT NULL,
                fetched_at_epoch_ms INTEGER NOT NULL,
                expires_at_epoch_ms INTEGER NOT NULL
            )
            """.trimIndent()
        )
    }

    private fun seedDefaultAccounts(db: SQLiteDatabase) {
        val now = System.currentTimeMillis()
        db.execSQL(
            """
            INSERT OR IGNORE INTO money_accounts(
                id, name, type, enabled, created_at_epoch_ms, updated_at_epoch_ms
            ) VALUES('account-mpesa', 'M-Pesa', 'MOBILE_WALLET', 1, $now, $now)
            """.trimIndent()
        )
        db.execSQL(
            """
            INSERT OR IGNORE INTO money_accounts(
                id, name, type, enabled, created_at_epoch_ms, updated_at_epoch_ms
            ) VALUES('account-cash', 'Cash', 'CASH', 1, $now, $now)
            """.trimIndent()
        )
    }

    private fun createIndexes(db: SQLiteDatabase) {
        db.execSQL(
            "CREATE UNIQUE INDEX IF NOT EXISTS idx_transactions_code ON transactions(transaction_code) WHERE transaction_code IS NOT NULL"
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS idx_transactions_received_at ON transactions(received_at_epoch_ms DESC)"
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS idx_transactions_occurred_at ON transactions(occurred_at_epoch_ms DESC)"
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS idx_transactions_balance ON transactions(balance_minor) WHERE balance_minor IS NOT NULL"
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS idx_transactions_planning_month ON transactions(planning_month)"
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS idx_transactions_review_state ON transactions(review_state)"
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS idx_transactions_pay_cycle ON transactions(pay_cycle_id)"
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS idx_transactions_review_occurred ON transactions(review_state, occurred_at_epoch_ms DESC)"
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS idx_transactions_account_occurred ON transactions(account_id, occurred_at_epoch_ms DESC)"
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS idx_transactions_linked_account_occurred ON transactions(linked_account_id, occurred_at_epoch_ms DESC)"
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS idx_transactions_fingerprint_occurred ON transactions(fingerprint, occurred_at_epoch_ms)"
        )
        db.execSQL(
            "CREATE UNIQUE INDEX IF NOT EXISTS idx_money_accounts_identifier ON money_accounts(identifier) WHERE identifier IS NOT NULL AND identifier != ''"
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS idx_pay_cycles_start ON pay_cycles(start_epoch_ms DESC)"
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS idx_duplicate_resolution_first ON duplicate_resolutions(first_transaction_id)"
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS idx_duplicate_resolution_second ON duplicate_resolutions(second_transaction_id)"
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS idx_transactions_related ON transactions(related_transaction_id)"
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS idx_debt_events_account_time ON debt_events(debt_account_id, occurred_at_epoch_ms DESC)"
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS idx_debt_events_linked_transaction ON debt_events(linked_transaction_id)"
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS idx_debt_events_funding_account ON debt_events(funding_account_id, occurred_at_epoch_ms DESC)"
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS idx_debt_events_result_balance ON debt_events(resulting_balance_observation_id)"
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS idx_financial_entities_provider ON financial_entities(provider_key)"
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS idx_balance_observations_account_time ON account_balance_observations(account_id, observed_at_epoch_ms DESC)"
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS idx_balance_observations_entity_time ON account_balance_observations(entity_key, observed_at_epoch_ms DESC)"
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS idx_financial_events_status_time ON financial_events(status, occurred_at_epoch_ms DESC)"
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS idx_financial_events_linked_transaction ON financial_events(linked_transaction_id)"
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS idx_entity_enrichment_expiry ON entity_enrichment_cache(expires_at_epoch_ms)"
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS idx_transaction_external_reference_value ON transaction_external_references(reference_value)"
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS idx_transaction_external_reference_transaction ON transaction_external_references(transaction_id)"
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS idx_liability_payment_decision_debt ON liability_payment_decisions(debt_account_id)"
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS idx_investment_events_instrument_time ON investment_events(instrument_key, occurred_at_epoch_ms DESC)"
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS idx_investment_events_linked_transaction ON investment_events(linked_transaction_id)"
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS idx_investment_event_reference_value ON investment_event_references(reference_value)"
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS idx_payday_snapshots_salary_time ON payday_snapshots(salary_epoch_ms DESC)"
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS idx_payday_snapshot_accounts_snapshot ON payday_snapshot_accounts(snapshot_id)"
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS idx_cycle_protections_updated ON cycle_protections(updated_at_epoch_ms DESC)"
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS idx_identity_alias_lookup ON identity_aliases(alias_type, normalized_value)"
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS idx_identity_alias_identity ON identity_aliases(identity_id)"
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS idx_identity_links_source ON identity_links(source_identity_id, relation_type)"
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS idx_identity_links_target ON identity_links(target_identity_id, relation_type)"
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS idx_identity_observations_identity ON identity_observations(identity_id, occurred_at_epoch_ms DESC)"
        )
    }

    private fun createTriggers(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TRIGGER IF NOT EXISTS trg_sync_refund_category
            AFTER UPDATE OF category ON transactions
            WHEN NEW.category != OLD.category
            BEGIN
                UPDATE transactions
                SET category = NEW.category
                WHERE relation_type = 'REFUND'
                  AND related_transaction_id = NEW.id;
            END
            """.trimIndent()
        )
    }

    companion object {
        @Volatile
        private var instance: PesaTrackDatabase? = null

        fun get(context: Context): PesaTrackDatabase =
            instance
                ?: synchronized(this) {
                    instance
                        ?: PesaTrackDatabase(
                            context.applicationContext
                        ).also { created ->
                            instance = created
                        }
                }

        /**
         * Instrumentation-test lifecycle hook. Production code owns the
         * app-scoped helper for the process lifetime and must not call this.
         */
        internal fun resetForTests() {
            synchronized(this) {
                instance?.close()
                instance = null
            }
            // A cached store must not reopen the retired helper while another
            // connection holds a migration/restore transaction in a test.
            TransactionStore.resetForTests()
            AccountStore.resetForTests()
        }

        private const val DATABASE_NAME = "pesatrack.db"
        /** Raising this requires an entry in BackupSchemaCompatibility.tablesAddedInSchema. */
        internal const val DATABASE_VERSION = 42
    }
}
