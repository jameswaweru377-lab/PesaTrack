package com.kedevjimmy.pesatrack.ui.screens

import android.util.Log
import com.kedevjimmy.pesatrack.R
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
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
import androidx.compose.ui.res.stringResource
import androidx.compose.runtime.key
import com.kedevjimmy.pesatrack.ui.theme.PesaDesignTokens
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import com.kedevjimmy.pesatrack.data.local.LedgerUpdateBus
import com.kedevjimmy.pesatrack.data.local.PayCycleSnapshot
import com.kedevjimmy.pesatrack.data.local.RuleStore
import com.kedevjimmy.pesatrack.data.local.SalaryForecastRead
import com.kedevjimmy.pesatrack.data.local.SalaryForecastRepository
import com.kedevjimmy.pesatrack.domain.model.SmartRule
import com.kedevjimmy.pesatrack.domain.rules.SalaryForecastStatus
import java.math.BigDecimal
import java.util.Date
import java.text.SimpleDateFormat
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The expected payday, kept on this phone. It records no salary and changes no balance. */
@Composable
internal fun PlanPaydayPage(snapshot: PayCycleSnapshot, onSaved: () -> Unit, onPayCycles: () -> Unit) {
    val context = LocalContext.current
    val repository = remember { SalaryForecastRepository(context) }
    val revision by LedgerUpdateBus.state.collectAsState()
    val cycleStartId = snapshot.cycle?.startTransactionId
    var current by remember { mutableStateOf<SalaryForecastRead?>(null) }
    var salaryRule by remember { mutableStateOf<SmartRule?>(null) }
    var error by remember { mutableStateOf(false) }
    var retry by remember { mutableIntStateOf(0) }
    var showEvidence by remember { mutableStateOf(false) }

    LaunchedEffect(cycleStartId, revision.revision, retry) {
        error = false
        try {
            val (rule, read) = withContext(Dispatchers.IO) {
                RuleStore.get(context).listRules(true).firstOrNull { it.startsPayCycle } to repository.read(snapshot)
            }
            salaryRule = rule
            current = read
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            Log.e("PesaTrackForecast", "Could not read local forecast evidence")
            error = true
        }
    }

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (error) {
            Text(stringResource(R.string.planning_unavailable))
            TextButton(onClick = { retry++ }) { Text(stringResource(R.string.planning_again)) }
        }
        val read = current
        if (read == null) {
            if (!error) Text(stringResource(R.string.planning_checking), color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            if (read.confirmation != null && !read.confirmedPaydayIsCurrent) Text(
                stringResource(R.string.planning_expired), color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodyMedium)
            // Opening it for another pay cycle starts the form again.
            key(cycleStartId) { ForecastConfirmationForm(repository, read, cycleStartId, salaryRule, onSaved) }
            TextButton(onClick = { showEvidence = !showEvidence }) {
                Text(stringResource(when {
                    showEvidence -> R.string.planning_hide
                    read.result.lowMinor != null && read.result.highMinor != null -> R.string.planning_show
                    else -> R.string.planning_why
                }))
            }
            if (showEvidence) ForecastDetails(read)
        }
        TextButton(onClick = onPayCycles) { Text(stringResource(R.string.plan_past_cycles)) }
    }
}

@Composable
private fun ForecastConfirmationForm(
    repository: SalaryForecastRepository,
    read: SalaryForecastRead,
    cycleStartId: Long?,
    salaryRule: SmartRule?,
    onSaved: () -> Unit
) {
    val context = LocalContext.current
    val ctx = androidx.compose.ui.platform.LocalResources.current
    val scope = rememberCoroutineScope()
    var date by remember { mutableStateOf(read.confirmation?.dateEpochMs
        ?: read.result.paydayStartEpochMs ?: System.currentTimeMillis()) }
    var expected by remember { mutableStateOf((read.confirmation?.amountMinor ?: salaryRule?.plannedAmountMinor)?.let(::forecastInputMoney).orEmpty()) }
    var balance by remember { mutableStateOf("") }
    var debtDue by remember { mutableStateOf(read.confirmedDebtDueMinor?.let(::forecastInputMoney).orEmpty()) }
    var busy by remember { mutableStateOf(false) }
    var formError by remember { mutableStateOf<String?>(null) }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SalaryReceiptDateButton(date, !busy, ctx.getString(R.string.planning_date), true) { date = it }
        OutlinedTextField(value = expected, onValueChange = { expected = it },
            label = { Text(ctx.getString(R.string.planning_salary)) }, singleLine = true,
            supportingText = { Text(ctx.getString(R.string.planning_not_counted)) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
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
        OutlinedTextField(value = balance, onValueChange = { balance = it },
            label = { Text(ctx.getString(R.string.planning_amount)) }, singleLine = true,
            supportingText = {
                Text(ctx.getString(R.string.planning_hint))
            }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            visualTransformation = MoneyGroupingVisualTransformation,
            modifier = Modifier.fillMaxWidth(), enabled = !busy)
        formError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        Button(enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = PesaDesignTokens.homeActionSize),
            shape = MaterialTheme.shapes.small, onClick = {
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
                        withContext(Dispatchers.IO) {
                            repository.confirm(date, amount, cash, debt, cycleStartId)
                            // The first amount given becomes the usual one. Later ones are for that payday only.
                            salaryRule?.takeIf { it.plannedAmountMinor == null }?.let { RuleStore.get(context).setUsualAmount(it.id, amount) }
                        }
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
