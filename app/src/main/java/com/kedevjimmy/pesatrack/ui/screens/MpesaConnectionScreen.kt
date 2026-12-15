package com.kedevjimmy.pesatrack.ui.screens

import com.kedevjimmy.pesatrack.ui.theme.sageAppBackground
import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Paid
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.res.stringResource
import com.kedevjimmy.pesatrack.R
import com.kedevjimmy.pesatrack.domain.model.UserFacingError
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import com.kedevjimmy.pesatrack.data.local.LedgerSnapshot
import com.kedevjimmy.pesatrack.data.local.SmsAccessConsentStore
import com.kedevjimmy.pesatrack.data.local.TransactionStore
import com.kedevjimmy.pesatrack.ingestion.ListenerHealthPolicy
import com.kedevjimmy.pesatrack.ingestion.ListenerHealthStore
import com.kedevjimmy.pesatrack.ui.components.IconBubble
import com.kedevjimmy.pesatrack.ui.components.PesaCard
import com.kedevjimmy.pesatrack.ui.components.SectionHeader
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun MpesaConnectionScreen(
    scaffoldPadding: PaddingValues,
    onBack: () -> Unit,
    onImportHistoryClick: () -> Unit = {}
) {
    val context = LocalContext.current
    var accessGranted by remember { mutableStateOf(hasNotificationAccess(context)) }
    var snapshot by remember { mutableStateOf<LedgerSnapshot?>(null) }
    var gapWarning by remember { mutableStateOf(ListenerHealthPolicy.GapWarning.NONE) }
    var revision by remember { mutableStateOf(0) }
    var errorText by remember { mutableStateOf<String?>(null) }
    fun refresh() { revision++ }

    val unavailable = stringResource(R.string.capture_unavailable)
    LaunchedEffect(context, revision, unavailable) {
        accessGranted = hasNotificationAccess(context)
        errorText = null
        try {
            gapWarning = withContext(Dispatchers.IO) { currentGapWarning(context) }
            snapshot = withContext(Dispatchers.IO) { TransactionStore.get(context).snapshot() }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            snapshot = null
            errorText = UserFacingError.message(failure, unavailable)
        }
    }

    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        refresh()
    }

    LazyColumn(
        modifier = Modifier
            .padding(scaffoldPadding)
            .sageAppBackground(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.capture_back))
            }
            Column {
            Text(stringResource(R.string.capture_title), style = MaterialTheme.typography.headlineMedium)
            Text(
            stringResource(R.string.capture_subtitle),
            color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            }
            }
        }

        item {
            ConnectionStatusCard(accessGranted)
        }

        if (gapWarning != ListenerHealthPolicy.GapWarning.NONE) {
            item {
                ListenerGapWarningCard(
                    warning = gapWarning,
                    onImportHistoryClick = onImportHistoryClick
                )
            }
        }

        item {
            if (!accessGranted) {
            Button(
            onClick = {
            launcher.launch(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
            },
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp)
            ) {
            Icon(Icons.Rounded.Notifications, contentDescription = null)
            Text(
            stringResource(R.string.capture_grant),
            modifier = Modifier.padding(start = 8.dp)
            )
            }
            } else {
            OutlinedButton(
            onClick = {
            launcher.launch(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
            },
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp)
            ) {
            Icon(Icons.Rounded.Notifications, contentDescription = null)
            Text(
            stringResource(R.string.capture_manage),
            modifier = Modifier.padding(start = 8.dp)
            )
            }
            }
        }

        item {
            SectionHeader(stringResource(R.string.capture_diagnostics))
            snapshot?.let { LedgerDiagnostics(it) }
            errorText?.let { Text(it) }
        }

        item {
            OutlinedButton(
            onClick = { refresh() },
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp)
            ) {
            Icon(Icons.Rounded.Refresh, contentDescription = null)
            Text(stringResource(R.string.capture_refresh), modifier = Modifier.padding(start = 8.dp))
            }
        }

        item {
            Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.primaryContainer
            ) {
            Row(
            Modifier.padding(16.dp),
            verticalAlignment = Alignment.Top
            ) {
            Icon(
            Icons.Rounded.Lock,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onPrimaryContainer
            )
            Column(Modifier.padding(start = 10.dp)) {
            Text(
            stringResource(R.string.capture_privacy),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onPrimaryContainer
            )
            Text(
            stringResource(R.string.capture_local),
            modifier = Modifier.padding(top = 4.dp),
            color = MaterialTheme.colorScheme.onPrimaryContainer
            )
            }
            }
            }
        }
    }
}

@Composable
private fun ConnectionStatusCard(granted: Boolean) {
    PesaCard {
        Row(
            Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconBubble(
                if (granted) Icons.Rounded.CheckCircle else Icons.Rounded.Notifications,
                size = 48.dp
            )
            Column(
                Modifier
                    .weight(1f)
                    .padding(start = 12.dp)
            ) {
                Text(
                    if (granted) stringResource(R.string.capture_enabled) else stringResource(R.string.capture_required),
                    style = MaterialTheme.typography.titleMedium
                )
                Text(
                    if (granted) {
                        stringResource(R.string.capture_enabled_help)
                    } else {
                        stringResource(R.string.capture_grant_help)
                    },
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun LedgerDiagnostics(snapshot: LedgerSnapshot) {
    PesaCard {
        Column(Modifier.padding(16.dp)) {
            DiagnosticRow(
                icon = Icons.AutoMirrored.Rounded.ReceiptLong,
                label = stringResource(R.string.capture_count),
                value = snapshot.transactionCount.toString()
            )

            Spacer(Modifier.height(12.dp))

            DiagnosticRow(
                icon = Icons.Rounded.Paid,
                label = stringResource(R.string.capture_balance),
                value = snapshot.latestBalanceMinor?.let(::formatMoney) ?: stringResource(R.string.capture_unknown)
            )

            if (snapshot.latestBalanceObservedAtEpochMs != null) {
                Text(
                    stringResource(R.string.capture_observed, formatTimestamp(snapshot.latestBalanceObservedAtEpochMs)),
                    modifier = Modifier.padding(start = 54.dp, top = 2.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            snapshot.latestTransaction?.let { latest ->
                Spacer(Modifier.height(14.dp))
                Text(
                    stringResource(R.string.capture_latest),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    latest.counterparty ?: latest.type.replace('_', ' '),
                    modifier = Modifier.padding(top = 4.dp),
                    style = MaterialTheme.typography.titleMedium
                )
                Text(
                    stringResource(R.string.capture_amount, formatMoney(latest.amountMinor), latest.type.replace('_', ' ')),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun DiagnosticRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    value: String
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        IconBubble(icon, size = 42.dp)
        Column(
            Modifier
                .weight(1f)
                .padding(start = 12.dp)
        ) {
            Text(
                label,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(value, style = MaterialTheme.typography.titleMedium)
        }
    }
}

private fun hasNotificationAccess(context: Context): Boolean =
    NotificationManagerCompat.getEnabledListenerPackages(context)
        .contains(context.packageName)

private fun currentGapWarning(context: Context): ListenerHealthPolicy.GapWarning {
    if (ListenerHealthStore.hasUnscannedHistory(context)) {
        return ListenerHealthPolicy.GapWarning.OUTAGE_BEYOND_LOOKBACK
    }
    val coverage = ListenerHealthStore.scanCoverage(context)
    return ListenerHealthPolicy.gapWarning(
        now = System.currentTimeMillis(),
        lastCatchUpSuccessAtEpochMs = coverage?.through,
        lastCatchUpCoveredSinceEpochMs = coverage?.since,
        lastListenerConnectedAtEpochMs = ListenerHealthStore.lastConnectedAtEpochMs(context),
        lastListenerDisconnectedAtEpochMs = ListenerHealthStore.lastDisconnectedAtEpochMs(context),
        hasSmsCatchUpAccess = SmsAccessConsentStore.canRead(context)
    )
}

@Composable
private fun ListenerGapWarningCard(
    warning: ListenerHealthPolicy.GapWarning,
    onImportHistoryClick: () -> Unit
) {
    val (title, body) = when (warning) {
        ListenerHealthPolicy.GapWarning.OUTAGE_BEYOND_LOOKBACK -> stringResource(R.string.capture_gap) to
            stringResource(R.string.capture_gap_help)
        ListenerHealthPolicy.GapWarning.ACCESS_MISSING_DURING_OUTAGE -> stringResource(R.string.capture_access) to
            stringResource(R.string.capture_access_help)
        ListenerHealthPolicy.GapWarning.NONE -> return
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.tertiaryContainer
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                Icon(
                    Icons.Rounded.WarningAmber,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onTertiaryContainer
                )
                Column(Modifier.padding(start = 12.dp)) {
                    Text(
                        title,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onTertiaryContainer
                    )
                    Text(
                        body,
                        modifier = Modifier.padding(top = 4.dp),
                        color = MaterialTheme.colorScheme.onTertiaryContainer
                    )
                }
            }
            TextButton(
                onClick = onImportHistoryClick,
                modifier = Modifier.padding(top = 4.dp)
            ) {
                Text(stringResource(R.string.capture_import_history))
            }
        }
    }
}

private fun formatMoney(minor: Long): String = com.kedevjimmy.pesatrack.domain.model.KesMoneyFormat.amount(minor)

private fun formatTimestamp(epochMs: Long): String =
    SimpleDateFormat("d MMM yyyy, h:mm a", Locale.getDefault()).format(Date(epochMs))
