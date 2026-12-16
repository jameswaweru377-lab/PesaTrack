package com.kedevjimmy.pesatrack.ui.screens

import android.util.Log
import com.kedevjimmy.pesatrack.R
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.Surface
import androidx.compose.material3.Icon
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import com.kedevjimmy.pesatrack.data.local.LedgerUpdateBus
import com.kedevjimmy.pesatrack.data.local.PayCycleSnapshot
import com.kedevjimmy.pesatrack.data.local.SalaryForecastRead
import com.kedevjimmy.pesatrack.data.local.SalaryForecastRepository
import com.kedevjimmy.pesatrack.domain.rules.SalaryForecastStatus
import java.math.BigDecimal
import java.util.Date
import java.text.SimpleDateFormat
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Compact local-only Plan status. Full evidence and confirmation remain on demand. */
@Composable
internal fun MoneyUntilSalaryCard(snapshot: PayCycleSnapshot) {
    val context = LocalContext.current
    val ctx = androidx.compose.ui.platform.LocalResources.current
    val repository = remember { SalaryForecastRepository(context) }
    val revision by LedgerUpdateBus.state.collectAsState()
    var current by remember { mutableStateOf<SalaryForecastRead?>(null) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf(false) }
    var expanded by remember { mutableStateOf(false) }
    var refresh by remember { mutableIntStateOf(0) }

    LaunchedEffect(snapshot.cycle?.startTransactionId, revision.revision, refresh) {
        loading = current == null
        error = false
        try {
            current = withContext(Dispatchers.IO) { repository.read(snapshot) }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            Log.e("PesaTrackForecast", "Could not read local forecast evidence")
            error = true
        } finally {
            loading = false
        }
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceVariant
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    .clickable { expanded = !expanded },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Rounded.CalendarMonth, null,
                    modifier = Modifier.size(24.dp), tint = MaterialTheme.colorScheme.primary)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        ctx.getString(R.string.planning_status), color = MaterialTheme.colorScheme.onSurface,
                        fontSize = 14.sp, fontWeight = FontWeight.Bold
                    )
                    Text(
                        when {
                            loading -> ctx.getString(R.string.planning_checking)
                            error -> ctx.getString(R.string.planning_retry)
                            current == null -> ctx.getString(R.string.planning_unavailable)
                            current?.result?.lowMinor != null &&
                                current?.result?.highMinor != null ->
                                ctx.getString(R.string.planning_available)
                            else -> ctx.getString(R.string.planning_confirm)
                        },
                        color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp
                    )
                }
                Icon(if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = if (expanded) ctx.getString(R.string.planning_collapse) else ctx.getString(R.string.planning_expand),
                    tint = MaterialTheme.colorScheme.primary)
            }
            if (expanded) {
            when {
                loading -> CircularProgressIndicator(
                    modifier = Modifier.size(24.dp),
                    color = MaterialTheme.colorScheme.primary, strokeWidth = 2.dp
                )
                error -> TextButton(onClick = { refresh++ }) { Text(ctx.getString(R.string.planning_again)) }
                current != null -> current?.let { read ->
                    PlanningActions(read, repository, snapshot.cycle?.startTransactionId) { refresh++ }
                }
                else -> TextButton(onClick = { refresh++ }) { Text(ctx.getString(R.string.planning_refresh)) }
            }
            }
        }
    }
}

internal enum class PlanningAction {
    Payday, Balance, Toggle;

    fun opensEditor(open: Boolean): Boolean = this != Toggle || !open
}

@Composable
private fun PlanningActions(
    read: SalaryForecastRead, repository: SalaryForecastRepository, cycleStartId: Long?, saved: () -> Unit
) {
    val ctx = androidx.compose.ui.platform.LocalResources.current
    var editing by remember(cycleStartId) { mutableStateOf(false) }
    var showEvidence by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            ForecastEvidenceChip(
                text = if (read.confirmedPaydayIsCurrent) ctx.getString(R.string.planning_confirmed) else ctx.getString(R.string.planning_payday),
                complete = read.confirmedPaydayIsCurrent,
                onClick = { editing = PlanningAction.Payday.opensEditor(editing) },
                modifier = Modifier.weight(1f)
            )
            ForecastEvidenceChip(
                text = if (read.hasFreshSpendableBalance) ctx.getString(R.string.planning_current) else ctx.getString(R.string.planning_balance),
                complete = read.hasFreshSpendableBalance,
                onClick = { editing = PlanningAction.Balance.opensEditor(editing) },
                modifier = Modifier.weight(1f)
            )
        }
        if (read.confirmation != null && !read.confirmedPaydayIsCurrent) {
            Text(
                ctx.getString(R.string.planning_expired),
                color = MaterialTheme.colorScheme.error, fontSize = 12.sp, lineHeight = 15.sp
            )
        }
        Button(onClick = { editing = PlanningAction.Toggle.opensEditor(editing) }, modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)) {
            Text(if (editing) ctx.getString(R.string.planning_close) else if (read.confirmedPaydayIsCurrent && read.hasFreshSpendableBalance)
                ctx.getString(R.string.planning_review) else ctx.getString(R.string.planning_editor))
        }
        if (editing) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            ForecastConfirmationForm(
                repository = repository,
                read = read,
                cycleStartId = cycleStartId
            ) {
                editing = false
                saved()
            }
        }
        TextButton(
            onClick = { showEvidence = !showEvidence },
            modifier = Modifier.align(Alignment.End),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(
                horizontal = 2.dp, vertical = 0.dp
            )
        ) {
            Text(
                if (showEvidence) ctx.getString(R.string.planning_hide)
                else if (read.result.lowMinor != null && read.result.highMinor != null)
                    ctx.getString(R.string.planning_show)
                else ctx.getString(R.string.planning_why),
                color = MaterialTheme.colorScheme.primary, fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold
            )
            Icon(
                if (showEvidence) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                contentDescription = null, modifier = Modifier.size(16.dp),
                tint = MaterialTheme.colorScheme.primary
            )
        }
        if (showEvidence) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            ForecastDetails(read)
        }
    }
}

@Composable
private fun ForecastEvidenceChip(
    text: String, complete: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        modifier = modifier.heightIn(min = 48.dp),
        shape = MaterialTheme.shapes.large,
        color = if (complete) MaterialTheme.colorScheme.background else MaterialTheme.colorScheme.primaryContainer
    ) {
        Row(
            Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(if (complete) "✓" else "○",
                color = MaterialTheme.colorScheme.primary,
                fontSize = 13.sp, fontWeight = FontWeight.Bold)
            Text(text, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface, lineHeight = 16.sp)
        }
    }
}

@Composable
private fun ForecastConfirmationForm(
    repository: SalaryForecastRepository,
    read: SalaryForecastRead,
    cycleStartId: Long?,
    onSaved: () -> Unit
) {
    val ctx = androidx.compose.ui.platform.LocalResources.current
    val scope = rememberCoroutineScope()
    var date by remember { mutableStateOf(read.confirmation?.dateEpochMs
        ?: read.result.paydayStartEpochMs ?: System.currentTimeMillis()) }
    var expected by remember { mutableStateOf(read.confirmation?.amountMinor?.let(::forecastInputMoney).orEmpty()) }
    var balance by remember { mutableStateOf("") }
    var debtDue by remember { mutableStateOf(read.confirmedDebtDueMinor?.let(::forecastInputMoney).orEmpty()) }
    var busy by remember { mutableStateOf(false) }
    var formError by remember { mutableStateOf<String?>(null) }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(ctx.getString(R.string.planning_expectations),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        SalaryReceiptDateButton(date, !busy, ctx.getString(R.string.planning_date), true) { date = it }
        OutlinedTextField(value = expected, onValueChange = { expected = it },
            label = { Text(ctx.getString(R.string.planning_salary)) }, singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            visualTransformation = MoneyGroupingVisualTransformation,
            modifier = Modifier.fillMaxWidth(), enabled = !busy)
        OutlinedTextField(value = balance, onValueChange = { balance = it },
            label = { Text(ctx.getString(R.string.planning_amount)) }, singleLine = true,
            supportingText = {
                Text(ctx.getString(R.string.planning_hint))
            }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            visualTransformation = MoneyGroupingVisualTransformation,
            modifier = Modifier.fillMaxWidth(), enabled = !busy)
        if (read.hasActiveDebt) {
            OutlinedTextField(value = debtDue, onValueChange = { debtDue = it },
                label = { Text(ctx.getString(R.string.planning_loan)) }, singleLine = true,
                supportingText = { Text(ctx.getString(R.string.planning_repayment)) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                visualTransformation = MoneyGroupingVisualTransformation,
                modifier = Modifier.fillMaxWidth(), enabled = !busy)
        }
        formError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        Button(enabled = !busy, modifier = Modifier.fillMaxWidth(), onClick = {
            val amount = parseSalaryAmount(expected)
            val cash = if (balance.isBlank()) null else parseForecastBalance(balance)
            val debt = if (read.hasActiveDebt) parseForecastBalance(debtDue) else null
            formError = when {
                amount == null -> ctx.getString(R.string.planning_invalid_salary)
                balance.isNotBlank() && cash == null -> ctx.getString(R.string.planning_invalid_balance)
                cash == null && !read.allowsBlankBalance -> ctx.getString(R.string.planning_missing_balance)
                read.hasActiveDebt && (debt == null || debt < 0L) -> ctx.getString(R.string.planning_invalid_loan)
                else -> null
            }
            if (formError == null && amount != null) {
                busy = true
                scope.launch {
                    try {
                        withContext(Dispatchers.IO) { repository.confirm(date, amount, cash, debt, cycleStartId) }
                        onSaved()
                    } catch (cancelled: CancellationException) { throw cancelled
                    } catch (invalid: IllegalArgumentException) {
                        formError = com.kedevjimmy.pesatrack.domain.model.UserFacingError.message(invalid, ctx.getString(R.string.planning_invalid_date))
                    } catch (_: Exception) {
                        Log.e("PesaTrackForecast", "Could not save local forecast inputs")
                        formError = ctx.getString(R.string.planning_failed)
                    } finally { busy = false }
                }
            }
        }) { Text(if (busy) ctx.getString(R.string.planning_saving) else ctx.getString(R.string.planning_save)) }
    }
}

@Composable
private fun ForecastDetails(read: SalaryForecastRead) {
    val ctx = androidx.compose.ui.platform.LocalResources.current
    val result = read.result
    val period = result.paydayStartEpochMs?.let(::forecastDate)
    val end = result.paydayEndEpochMs?.let(::forecastDate)
    when (result.status) {
        SalaryForecastStatus.CONFIRMED -> Text(ctx.getString(R.string.planning_confirmed_date, period.orEmpty()),
            style = MaterialTheme.typography.bodyMedium)
        SalaryForecastStatus.ESTIMATED -> Text(ctx.getString(R.string.planning_estimated_date, period.orEmpty(), end.orEmpty()),
            style = MaterialTheme.typography.bodyMedium)
        SalaryForecastStatus.NEEDS_DATA -> {
            Text(ctx.getString(R.string.planning_missing),
                style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
            if (period != null && end != null) Text(ctx.getString(R.string.planning_clue, period.orEmpty(), end.orEmpty()),
                style = MaterialTheme.typography.bodySmall)
        }
    }
    if (result.lowMinor != null && result.highMinor != null) {
        Text(ctx.getString(R.string.planning_range, forecastMoney(result.lowMinor), forecastMoney(result.highMinor)),
            style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Text(ctx.getString(R.string.planning_explanation),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (result.lowMinor < 0L) Text(ctx.getString(R.string.planning_shortfall),
            color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelLarge)
    }
    Text(read.balanceSource, style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant)
    read.confirmation?.let {
        Text(ctx.getString(R.string.planning_expected, forecastMoney(it.amountMinor)),
            style = MaterialTheme.typography.bodySmall)
    }
    if (result.missing.isNotEmpty()) {
        Text(ctx.getString(R.string.planning_needed), style = MaterialTheme.typography.labelLarge)
        result.missing.forEach { Text("• $it", style = MaterialTheme.typography.bodySmall) }
    }
    Text(ctx.getString(R.string.planning_included), style = MaterialTheme.typography.labelLarge)
    (result.included.ifEmpty { listOf(ctx.getString(R.string.planning_waiting)) })
        .forEach { Text("• $it", style = MaterialTheme.typography.bodySmall) }
    Text(ctx.getString(R.string.planning_excluded), style = MaterialTheme.typography.labelLarge)
    result.excluded.forEach { Text("• $it", style = MaterialTheme.typography.bodySmall) }
}

/** A spendable balance may be overdrawn, so a leading minus is allowed here. */
private fun parseForecastBalance(input: String): Long? = com.kedevjimmy.pesatrack.domain.model.KesMoneyInput.parseSigned(input)

private fun forecastInputMoney(minor: Long): String =
    BigDecimal.valueOf(minor, 2).toPlainString()

private fun forecastMoney(minor: Long): String = com.kedevjimmy.pesatrack.domain.model.KesMoneyFormat.amount(minor)

private fun forecastDate(epochMs: Long): String =
    SimpleDateFormat("d MMM yyyy", Locale.getDefault()).format(Date(epochMs))
