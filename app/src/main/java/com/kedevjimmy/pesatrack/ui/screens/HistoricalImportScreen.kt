package com.kedevjimmy.pesatrack.ui.screens

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Handler
import android.os.Looper
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import com.kedevjimmy.pesatrack.R
import com.kedevjimmy.pesatrack.data.local.SmsAccessConsentStore
import com.kedevjimmy.pesatrack.domain.rules.LedgerClock
import com.kedevjimmy.pesatrack.domain.rules.MessageScanRange
import com.kedevjimmy.pesatrack.ingestion.HistoricalImportProgress
import com.kedevjimmy.pesatrack.ingestion.HistoricalImportResult
import com.kedevjimmy.pesatrack.ingestion.HistoricalSmsImporter
import com.kedevjimmy.pesatrack.ingestion.ListenerHealthStore
import com.kedevjimmy.pesatrack.ui.theme.PesaDesignTokens
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/** Reads older money messages when the person asks. What is already saved is recognised, never added twice. */
@Composable
fun HistoricalImportScreen(
    scaffoldPadding: PaddingValues,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val notSaved = stringResource(R.string.scan_not_saved)
    val blocked = stringResource(R.string.scan_blocked)
    val failed = stringResource(R.string.scan_failed)
    var consentAccepted by rememberSaveable { mutableStateOf(SmsAccessConsentStore.hasConsent(context)) }
    var permissionGranted by remember {
        mutableStateOf(hasSmsPermission(context))
    }
    var permissionDenied by remember { mutableStateOf(false) }
    var range by rememberSaveable { mutableStateOf(MessageScanRange.THREE_MONTHS) }
    var importing by remember { mutableStateOf(false) }
    var stopping by remember { mutableStateOf(false) }
    var progress by remember {
        mutableStateOf<HistoricalImportProgress?>(null)
    }
    var result by remember { mutableStateOf<HistoricalImportResult?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    val cancelRequested = remember {
        AtomicBoolean(false)
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        permissionGranted = granted
        permissionDenied = !granted
    }

    fun runImport() {
        if (!permissionGranted || importing || !consentAccepted) return
        if (!SmsAccessConsentStore.setAccepted(context, true)) {
            error = notSaved
            return
        }
        importing = true
        stopping = false
        cancelRequested.set(false)
        progress = null
        error = null
        result = null

        val since = range.startEpochMs(System.currentTimeMillis(), LedgerClock.zone)
        val mainHandler = Handler(Looper.getMainLooper())
        val executor = Executors.newSingleThreadExecutor()

        executor.execute {
            val outcome = runCatching {
                val scanStartedAt = System.currentTimeMillis()
                HistoricalSmsImporter(
                    context.applicationContext
                ).importSince(
                    sinceEpochMs = since,
                    onProgress = { update ->
                        mainHandler.post {
                            progress = update
                        }
                    },
                    isCancelled = {
                        cancelRequested.get()
                    },
                    resumeKey =
                        range.name
                ).also { imported ->
                    if (!imported.cancelled) {
                        ListenerHealthStore.recordImportCoverage(
                            context.applicationContext, since, scanStartedAt
                        )
                    }
                }
            }

            mainHandler.post {
                importing = false
                stopping = false
                outcome.onSuccess {
                    result = it
                }.onFailure {
                    error = when (it) {
                        is SecurityException ->
                            blocked
                        else ->
                            com.kedevjimmy.pesatrack.domain.model.UserFacingError.message(it, failed)
                    }
                }
                executor.shutdown()
            }
        }
    }

    val scheme = MaterialTheme.colorScheme
    val ready = permissionGranted && consentAccepted
    ProfilePage(stringResource(R.string.scan_title), scaffoldPadding, onBack, PlanPageHead("", "", stringResource(R.string.scan_line))) {
        if (!ready) item {
            SoftCard {
                Column(verticalArrangement = Arrangement.spacedBy(PesaDesignTokens.compactGap)) {
                    Text(stringResource(R.string.scan_before), style = MaterialTheme.typography.bodyMedium, color = scheme.onSurface)
                    Row(Modifier.fillMaxWidth().toggleable(consentAccepted, role = Role.Checkbox) { accepted ->
                        if (accepted || SmsAccessConsentStore.setAccepted(context, false)) consentAccepted = accepted
                        else error = notSaved
                    }.heightIn(min = PesaDesignTokens.minimumTouchTarget), verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(consentAccepted, onCheckedChange = null)
                        Text(stringResource(R.string.scan_agree), Modifier.padding(start = PesaDesignTokens.compactGap), color = scheme.onSurface,
                            style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                    }
                    if (!permissionGranted) SoftButton(stringResource(R.string.scan_allow), Modifier.fillMaxWidth(), enabled = consentAccepted) {
                        permissionDenied = false
                        if (SmsAccessConsentStore.setAccepted(context, true)) permissionLauncher.launch(Manifest.permission.READ_SMS)
                        else error = notSaved
                    }
                    if (permissionDenied) Text(stringResource(R.string.scan_denied), color = scheme.error, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
        item {
            PlanPageHeading(stringResource(R.string.scan_how_far))
            // A scan under way keeps the time it started with.
            Column(verticalArrangement = Arrangement.spacedBy(PesaDesignTokens.compactGap)) {
                WaveChips(listOf(true to stringResource(R.string.scan_all), false to stringResource(R.string.scan_custom)), range == MessageScanRange.ALL) { all ->
                    if (!importing) range = if (all) MessageScanRange.ALL else MessageScanRange.THREE_MONTHS
                }
                if (range != MessageScanRange.ALL) WaveChips(scanChoices.map { (choice, label) -> choice to stringResource(label) }, range) { if (!importing) range = it }
                Text(stringResource(if (range == MessageScanRange.ALL) R.string.scan_all_line else R.string.scan_custom_line),
                    color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
            }
        }
        item {
            if (importing) SoftCard {
                Column(verticalArrangement = Arrangement.spacedBy(PesaDesignTokens.compactGap)) {
                    val now = progress
                    Text(if (now == null) stringResource(R.string.scan_starting) else stringResource(R.string.scan_progress, now.scanned, now.total),
                        Modifier.semantics { liveRegion = LiveRegionMode.Polite }, color = scheme.onSurface, style = MaterialTheme.typography.titleMedium)
                    if (now == null || now.total <= 0) LinearProgressIndicator(Modifier.fillMaxWidth())
                    else LinearProgressIndicator({ now.scanned.toFloat() / now.total }, Modifier.fillMaxWidth())
                    Text(stringResource(R.string.scan_stop_line), color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                    SoftButton(stringResource(if (stopping) R.string.scan_stopping else R.string.scan_stop), Modifier.fillMaxWidth(), enabled = !stopping) {
                        stopping = true
                        cancelRequested.set(true)
                    }
                }
            } else Button(::runImport, Modifier.fillMaxWidth().heightIn(min = PesaDesignTokens.minimumTouchTarget), enabled = ready) {
                Text(stringResource(R.string.scan_start), fontWeight = FontWeight.Bold)
            }
        }
        error?.let { item { ProfileHint(it, Icons.Rounded.Close) } }
        result?.let { done ->
            item {
                PlanPageHeading(stringResource(if (done.cancelled) R.string.scan_stopped else R.string.scan_done))
                PlanFactRow(stringResource(R.string.scan_new), done.ledgerTransactionsAdded.toString())
                PlanFactRow(stringResource(R.string.scan_new_other), done.otherFinancialRecordsAdded.toString())
                PlanFactRow(stringResource(R.string.scan_read), done.matched.toString())
                PlanFactRow(stringResource(R.string.scan_skipped), done.ignored.toString(), last = true)
                if (done.setAside > 0) Text(pluralStringResource(R.plurals.check_not_saved, done.setAside, done.setAside) + ". " + stringResource(R.string.scan_not_saved_line),
                    color = scheme.onSurface, style = MaterialTheme.typography.bodyMedium)
                if (done.ledgerTransactionsAdded == 0 && !done.cancelled) Text(
                    stringResource(if (done.matched > 0) R.string.scan_nothing_new else R.string.scan_nothing_found),
                    color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
            }
        }
        item {
            PlanPageHeading(stringResource(R.string.scan_which))
            Text(stringResource(R.string.scan_which_line), color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
        }
        item { FinancialSmsSenderApprovalSection(importing = importing) }
    }
}

private val scanChoices = listOf(MessageScanRange.WEEK to R.string.scan_week, MessageScanRange.TWO_WEEKS to R.string.scan_two_weeks,
    MessageScanRange.MONTH to R.string.scan_month, MessageScanRange.TWO_MONTHS to R.string.scan_two_months,
    MessageScanRange.THREE_MONTHS to R.string.scan_three_months, MessageScanRange.SIX_MONTHS to R.string.scan_six_months,
    MessageScanRange.YEAR to R.string.scan_year)

private fun hasSmsPermission(context: Context): Boolean =
    context.checkSelfPermission(Manifest.permission.READ_SMS) == PackageManager.PERMISSION_GRANTED
