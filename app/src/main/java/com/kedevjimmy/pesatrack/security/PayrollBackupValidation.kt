package com.kedevjimmy.pesatrack.security

import com.google.gson.JsonObject
import com.kedevjimmy.pesatrack.domain.payroll.*

/** Semantic validation before the restore journal stages or deletes any existing history. */
internal object PayrollBackupValidation {
    fun validate(tables: JsonObject) {
        val records=tables.getAsJsonArray("payroll_records")
        val lines=tables.getAsJsonArray("payroll_lines")
        fun text(row: JsonObject,key: String): String {
            val cell=row.getAsJsonObject(key)
            require(cell.get("type").asString=="string" && cell.get("value").asJsonPrimitive.isString)
            return cell.get("value").asString
        }
        fun number(row: JsonObject,key: String): Long {
            val cell=row.getAsJsonObject(key)
            require(cell.get("type").asString=="integer" && cell.get("value").asJsonPrimitive.isNumber)
            return requireNotNull(cell.get("value").asString.toLongOrNull()) { "Invalid payroll number in backup." }
        }
        val grouped=lines.map {it.asJsonObject}.groupBy {text(it,"payroll_id")}
        val ids=mutableSetOf<String>();val periods=mutableSetOf<String>()
        records.forEach {element ->
            val row=element.asJsonObject;val id=text(row,"id")
            require(id.length in 1..64 && ids.add(id)) { "Duplicate payroll record in backup." }
            require(number(row,"revision")>0 && number(row,"reviewed")==1L &&
                number(row,"created_at_epoch_ms")>0 && number(row,"updated_at_epoch_ms")>0)
            val ordered=grouped[id].orEmpty().sortedBy {number(it,"position")}
            val deductions=ordered.mapIndexed {position,line ->
                require(number(line,"position")==position.toLong()) { "Payroll lines are incomplete or duplicated." }
                PayrollLine(text(line,"source_label"),PayrollLineType.valueOf(text(line,"semantic_type")),
                    PayrollLineRole.valueOf(text(line,"role")),number(line,"amount_minor"))
            }
            val draft=PayrollDraft(text(row,"employer"),text(row,"payroll_month"),number(row,"gross_minor"),
                number(row,"net_minor"),PayrollSource.valueOf(text(row,"source")),deductions)
            PayrollJournalPolicy.validate(draft)
            val key=PayrollJournalPolicy.periodKey(draft)
            require(key==text(row,"period_key") && periods.add(key) && PayrollJournalPolicy.contentKey(draft)==text(row,"content_key")) {
                "Payroll identity or content is inconsistent in this backup."
            }
        }
        require(grouped.keys.all {it in ids}) { "Payroll lines have no record in this backup." }
    }
}

/**
 * Which older backups can be restored into the current database, and what they lack.
 *
 * Each schema version after [OLDEST_RESTORABLE_SCHEMA] records the tables it added.
 * A backup from an older version restores with those tables empty.
 * When PesaTrackDatabase.DATABASE_VERSION goes up, add an entry here, even an empty
 * list when only nullable columns were added. BackupSchemaCompatibilityTest fails
 * until you do, so old backups can never silently become unrestorable.
 */
internal object BackupSchemaCompatibility {
    const val OLDEST_RESTORABLE_SCHEMA = 34

    val tablesAddedInSchema: Map<Int, List<String>> = linkedMapOf(
        35 to listOf("transaction_allocations", "flexible_budget_options", "statement_import_entries"),
        36 to listOf("personal_receivable_people", "personal_receivable_events"),
        37 to listOf("personal_receivable_review_exclusions"),
        38 to listOf("account_ownership_consents", "owned_transfer_review_decisions"),
        39 to listOf("payroll_records", "payroll_lines"),
        40 to listOf("evidence_observations", "evidence_links", "evidence_link_audit"),
        41 to listOf("fingerprint_conflicts"),
        42 to listOf("cash_uses")
    )

    val newestDescribedSchema: Int get() = tablesAddedInSchema.keys.max()

    /** True only when every version between the backup and the current schema is described. */
    fun canUpgrade(backupVersion: Int, currentVersion: Int): Boolean =
        backupVersion in OLDEST_RESTORABLE_SCHEMA until currentVersion &&
            ((backupVersion + 1)..currentVersion).all { it in tablesAddedInSchema }

    fun emptyTables(
        version: Int,
        currentVersion: Int = com.kedevjimmy.pesatrack.data.local.PesaTrackDatabase.DATABASE_VERSION
    ): List<String> {
        require(canUpgrade(version, currentVersion)) { "Unsupported backup schema." }
        return ((version + 1)..currentVersion).flatMap { tablesAddedInSchema.getValue(it) }
    }
}
