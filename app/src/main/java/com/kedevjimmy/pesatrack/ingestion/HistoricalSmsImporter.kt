package com.kedevjimmy.pesatrack.ingestion

import android.content.Context
import android.provider.BaseColumns
import android.provider.Telephony
import com.kedevjimmy.pesatrack.data.local.SmsAccessConsentStore
import com.kedevjimmy.pesatrack.data.local.AccountStore
import com.kedevjimmy.pesatrack.data.local.PayCycleStore
import com.kedevjimmy.pesatrack.data.local.RuleStore
import com.kedevjimmy.pesatrack.data.local.TransactionStore
import com.kedevjimmy.pesatrack.domain.ingestion.MpesaMessageDetector
import com.kedevjimmy.pesatrack.domain.rules.RuleBackedFinancialResolver
import com.kedevjimmy.pesatrack.domain.rules.OwnAccountTransferDetector
import com.kedevjimmy.pesatrack.domain.rules.SmartRuleEngine

enum class HistoricalImportMode {
    IMPORT,
    REPROCESS
}

data class HistoricalImportProgress(
    val scanned: Int,
    val total: Int,
    val matched: Int,
    val inserted: Int,
    val duplicates: Int,
    val ignored: Int,
    val resumed: Boolean = false
)

data class HistoricalImportResult(
    val scanned: Int,
    val matched: Int,
    val inserted: Int,
    val duplicates: Int,
    val ignored: Int,
    val understood: Int = 0,
    val stateRefreshed: Int = 0,
    val pendingReview: Int = 0,
    val cancelled: Boolean = false,
    val resumed: Boolean = false,
    val ledgerTransactionsAdded: Int = 0,
    val otherFinancialRecordsAdded: Int = 0,
    /** Messages that could not be saved. The rest were still read. */
    val setAside: Int = 0
)

class HistoricalSmsImporter(
    private val context: Context
) {
    fun importSince(
        sinceEpochMs: Long,
        rebuildPayCycles: Boolean = true,
        mode:
            HistoricalImportMode =
            HistoricalImportMode.IMPORT,
        onProgress:
            ((HistoricalImportProgress) -> Unit)? =
            null,
        isCancelled: () -> Boolean = { false },
        resumeKey: String? = null,
        untilEpochMsExclusive: Long? = null
    ): HistoricalImportResult {
        require(untilEpochMsExclusive == null || untilEpochMsExclusive > sinceEpochMs) {
            "The import end must be after its start."
        }
        // Only completed consented imports may arm smart alerts. This wrapper does
        // not change parsing, checkpoints, financial writes or replay identity.
        SmsAccessConsentStore.requireRead(context)
        val notificationState = com.kedevjimmy.pesatrack.planning.SmartNoticePreferences(context)
        notificationState.importStarted()
        com.kedevjimmy.pesatrack.data.local.LedgerUpdateBus.processingStarted()
        var success = false
        var changed = false
        try {
            val result = performImport(
                sinceEpochMs,
                rebuildPayCycles,
                mode,
                onProgress,
                isCancelled,
                resumeKey,
                untilEpochMsExclusive
            )
            success = !result.cancelled
            changed = success && (result.inserted > 0 || result.stateRefreshed > 0 || result.pendingReview > 0)
            return result
        } finally {
            try { notificationState.importFinished(success) }
            finally { com.kedevjimmy.pesatrack.data.local.LedgerUpdateBus.processingFinished(changed) }
        }
    }

    private fun performImport(
        sinceEpochMs: Long,
        rebuildPayCycles: Boolean,
        mode: HistoricalImportMode,
        onProgress: ((HistoricalImportProgress) -> Unit)?,
        isCancelled: () -> Boolean,
        resumeKey: String?,
        untilEpochMsExclusive: Long?
    ): HistoricalImportResult {
        SmsAccessConsentStore.requireRead(context)
        val rules = RuleStore.get(context).listRules(enabledOnly = true)
        val accounts = AccountStore.get(context).listAccounts()
        val store = TransactionStore.get(context)
        val checkpointStore =
            HistoricalImportCheckpointStore(
                context
            )
        val senderApprovalStore =
            com.kedevjimmy.pesatrack.data.local.FinancialSmsSenderApprovalStore(context)
        val approvalRevision = senderApprovalStore.revision()
        val normalizedResumeKey =
            resumeKey
                ?.trim()
                ?.takeIf { it.isNotEmpty() }
        val checkpoint =
            if (
                mode ==
                    HistoricalImportMode.IMPORT &&
                normalizedResumeKey != null
            ) {
                checkpointStore.load(
                    resumeKey = normalizedResumeKey,
                    expectedSinceEpochMs = sinceEpochMs,
                    expectedApprovalRevision = approvalRevision
                )
            } else {
                null
            }
        val resumed = checkpoint != null
        val effectiveSinceEpochMs =
            checkpoint?.sinceEpochMs
                ?: sinceEpochMs

        var scanned = 0
        var matched = 0
        var recordTotals = HistoricalImportRecordTotals()
        var duplicates = 0
        var ignored = 0
        var understood = 0
        var stateRefreshed = 0
        var pendingReview = 0
        var cancelled = false
        val setAsideMessages = SetAsideMessages(context)
        var setAside = 0
        var failedInARow = 0

        val selection: String
        val selectionArgs: Array<String>

        if (checkpoint != null) {
            val afterCheckpoint =
                "(" +
                    Telephony.Sms.DATE +
                    " > ?) OR (" +
                    Telephony.Sms.DATE +
                    " = ? AND " +
                    BaseColumns._ID +
                    " > ?)"
            val checkpointArgs = arrayOf(
                checkpoint.lastSmsDateEpochMs.toString(),
                checkpoint.lastSmsDateEpochMs.toString(),
                checkpoint.lastSmsId.toString()
            )
            if (untilEpochMsExclusive == null) {
                selection = afterCheckpoint
                selectionArgs = checkpointArgs
            } else {
                selection = "($afterCheckpoint) AND ${Telephony.Sms.DATE} < ?"
                selectionArgs = checkpointArgs + untilEpochMsExclusive.toString()
            }
        } else if (untilEpochMsExclusive != null) {
            selection = "${Telephony.Sms.DATE} >= ? AND ${Telephony.Sms.DATE} < ?"
            selectionArgs = arrayOf(
                effectiveSinceEpochMs.toString(),
                untilEpochMsExclusive.toString()
            )
        } else {
            selection =
                Telephony.Sms.DATE +
                    " >= ?"
            selectionArgs =
                arrayOf(
                    effectiveSinceEpochMs
                        .toString()
                )
        }

        var lastProcessedSmsDate = 0L
        var lastProcessedSmsId = -1L
        var totalRows = 0

        fun publishProgress(force: Boolean = false) {
            if (
                onProgress == null ||
                (!force && scanned != 1 && scanned % PROGRESS_INTERVAL != 0 && scanned != totalRows)
            ) return
            onProgress.invoke(
                HistoricalImportProgress(
                    scanned = scanned,
                    total = totalRows,
                    matched = matched,
                    inserted = recordTotals.allRecords,
                    duplicates = duplicates,
                    ignored = ignored,
                    resumed = resumed
                )
            )
        }

        val finishedReading = SelectiveSmsInboxReader(context).scan(
            selection = selection,
            selectionArgs = selectionArgs,
            sortOrder = Telephony.Sms.DATE +
                " ASC, " +
                BaseColumns._ID + " ASC",
            requireCompleteBatch = true,
            isCancelled = { isCancelled() || senderApprovalStore.revision() != approvalRevision }
        ) { row, total ->
                totalRows = total
                SmsAccessConsentStore.requireConsent(context)
                if (isCancelled() || senderApprovalStore.revision() != approvalRevision) {
                    cancelled = true
                    return@scan false
                }

                scanned += 1

                val smsId = row.id
                val address = row.sender?.trim()
                val body = row.body?.trim()
                val smsDate = row.receivedAtEpochMs

                var processingFailed = false
                try {

                if (body.isNullOrBlank() || smsDate <= 0L) {
                    ignored += 1
                    return@scan true
                }

                val interpreted =
                    FinancialMessageIngestionCoordinator
                        .get(context)
                        .ingest(
                            title = address,
                            body = body,
                            sourcePackage = null,
                            sourceKind =
                                SOURCE_HISTORICAL_FINANCIAL_MESSAGE,
                            receivedAtEpochMs = smsDate,
                            rebuildPayCycles = false,
                            diagnosticMode =
                                if (
                                    mode ==
                                    HistoricalImportMode
                                        .REPROCESS
                                ) {
                                    FinancialDiagnosticMode
                                        .RECONCILE_ONLY
                                } else {
                                    FinancialDiagnosticMode
                                        .RECORD
                                }
                        )

                val understoodByCurrentBrain =
                    interpreted.recognized ||
                        interpreted
                            .semanticallyUnderstood ||
                        interpreted
                            .consumesLegacyTransactionParsing ||
                        interpreted
                            .handledWithoutLedgerMovement

                if (understoodByCurrentBrain) {
                    understood += 1
                }

                pendingReview +=
                    interpreted.pendingReviewEvents

                if (
                    interpreted.changed &&
                    interpreted.insertedTransactions == 0 &&
                    interpreted.insertedFinancialEvents == 0
                ) {
                    stateRefreshed += 1
                }

                if (
                    interpreted
                        .consumesLegacyTransactionParsing
                ) {
                    matched += 1
                    recordTotals = recordTotals.plus(
                        interpreted.insertedTransactions,
                        interpreted.insertedFinancialEvents
                    )
                    if (
                        interpreted.insertedTransactions == 0 &&
                        interpreted.insertedFinancialEvents == 0 &&
                        interpreted.pendingReviewEvents == 0 &&
                        !interpreted
                            .handledWithoutLedgerMovement
                    ) {
                        duplicates += 1
                    }
                    return@scan true
                }

                if (
                    interpreted.recognized ||
                    interpreted
                        .semanticallyUnderstood ||
                    interpreted
                        .handledWithoutLedgerMovement
                ) {
                    matched += 1
                    recordTotals = recordTotals.plus(
                        interpreted.insertedTransactions,
                        interpreted.insertedFinancialEvents
                    )
                    return@scan true
                }

                if (
                    MpesaMessageDetector.isLikelyMpesa(
                        address,
                        body
                    )
                ) {
                    // Generic interpretation is authoritative
                    // for M-PESA semantics. Unknown wording is
                    // ignored rather than converted into an
                    // arbitrary OTHER transaction.
                    ignored += 1
                    return@scan true
                }

                val configuredRule =
                    OwnAccountTransferDetector.matchConfiguredNotification(
                        title = address,
                        body = body,
                        accounts = accounts
                    )?.asSmartRule()
                        ?: SmartRuleEngine.matchNotification(
                            title = address,
                            body = body,
                            rules = rules
                        )

                if (configuredRule == null) {
                    ignored += 1
                    return@scan true
                }

                val parsed = RuleBackedFinancialResolver.resolve(
                    title = address,
                    body = body,
                    rule = configuredRule
                )

                if (parsed == null) {
                    ignored += 1
                    return@scan true
                }

                val didInsert = store.insertIfNew(
                    parsed = parsed,
                    sourcePackage = null,
                    sourceKind = SOURCE_HISTORICAL_SMS,
                    receivedAtEpochMs = smsDate,
                    occurredAtEpochMs = smsDate,
                    matchedRule = configuredRule,
                    rebuildPayCycles = false
                )

                    matched += 1
                    understood += 1
                    if (didInsert) {
                        recordTotals = recordTotals.plus(ledgerTransactions = 1, otherFinancialRecords = 0)
                    } else {
                        duplicates += 1
                    }
                } catch (failure: Throwable) {
                    processingFailed = true
                    failedInARow += 1
                    if (!SetAsideMessages.isAboutOneMessage(failure) || failedInARow >= SetAsideMessages.MOST_IN_A_ROW) throw failure
                    setAsideMessages.add(smsId, smsDate)
                    setAside += 1
                } finally {
                    if (!processingFailed && !body.isNullOrBlank()) {
                        failedInARow = 0
                        setAsideMessages.remove(smsId)
                    }
                    // Until a message is saved again, the failures may not be about one message. The checkpoint
                    // waits before them, so a restart reads them again.
                    if (failedInARow == 0) {
                        lastProcessedSmsDate = smsDate
                        lastProcessedSmsId = smsId
                    }
                    if (
                        failedInARow == 0 &&
                        mode ==
                            HistoricalImportMode
                                .IMPORT &&
                        normalizedResumeKey !=
                            null &&
                        (
                            scanned %
                                CHECKPOINT_INTERVAL ==
                                0 ||
                            scanned == total
                        )
                    ) {
                        checkpointStore.save(
                            resumeKey =
                                normalizedResumeKey,
                            sinceEpochMs =
                                effectiveSinceEpochMs,
                            lastSmsDateEpochMs =
                                smsDate,
                            lastSmsId =
                                smsId,
                            approvalRevision = approvalRevision
                        )
                    }
                    publishProgress()
                }
                true
        }

        if (!finishedReading || isCancelled() || senderApprovalStore.revision() != approvalRevision) {
            cancelled = true
        }

        if (cancelled) {
                if (
                    mode ==
                        HistoricalImportMode
                            .IMPORT &&
                    normalizedResumeKey != null &&
                    lastProcessedSmsDate > 0L &&
                    lastProcessedSmsId >= 0L
                ) {
                    checkpointStore.save(
                        resumeKey =
                            normalizedResumeKey,
                        sinceEpochMs =
                            effectiveSinceEpochMs,
                        lastSmsDateEpochMs =
                            lastProcessedSmsDate,
                        lastSmsId =
                            lastProcessedSmsId,
                        approvalRevision = approvalRevision
                    )
                }
                publishProgress(force = true)
        }

        if (
            mode == HistoricalImportMode.IMPORT &&
            !cancelled
        ) {
            if (normalizedResumeKey != null) {
                checkpointStore.clear()
            }
            AutomaticHistoryRepair.recordImport(
                context,
                effectiveSinceEpochMs
            )
        }

        if (rebuildPayCycles) {
            PayCycleStore.get(context).rebuild()
        }

        return HistoricalImportResult(
            scanned = scanned,
            matched = matched,
            inserted = recordTotals.allRecords,
            duplicates = duplicates,
            ignored = ignored,
            understood = understood,
            stateRefreshed =
                stateRefreshed,
            pendingReview =
                pendingReview,
            cancelled = cancelled,
            resumed = resumed,
            ledgerTransactionsAdded = recordTotals.ledgerTransactions,
            otherFinancialRecordsAdded = recordTotals.otherFinancialRecords,
            setAside = setAside
        )
    }

    companion object {
        private const val PROGRESS_INTERVAL = 25
        private const val CHECKPOINT_INTERVAL = 25
        const val SOURCE_HISTORICAL_SMS = "historical_sms"
        const val SOURCE_HISTORICAL_FINANCIAL_MESSAGE =
            "historical_financial_message"
    }
}

