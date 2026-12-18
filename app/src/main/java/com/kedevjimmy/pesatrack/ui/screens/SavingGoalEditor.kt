package com.kedevjimmy.pesatrack.ui.screens

import com.kedevjimmy.pesatrack.ui.theme.PesaDesignTokens
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.ui.text.font.FontWeight

import com.kedevjimmy.pesatrack.ui.theme.pesaSwitchColors
import androidx.compose.foundation.layout.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.platform.LocalFocusManager
import com.kedevjimmy.pesatrack.R
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.kedevjimmy.pesatrack.data.local.*
import com.kedevjimmy.pesatrack.domain.model.*
import com.kedevjimmy.pesatrack.planning.BillCadence
import com.kedevjimmy.pesatrack.planning.BillSchedules
import java.util.Calendar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SavingGoalEditor(
    rule: SmartRule?,
    bill: Boolean = false,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val schedules = remember { BillSchedules(context) }
    val goalMetadataStore =
        remember {
            SavingGoalMetadataStore.get(context)
        }
    var existingGoalMetadata by remember(rule?.id, bill) { mutableStateOf<SavingGoalMetadata?>(null) }
    if (!bill && rule != null) {
        var ready by remember(rule.id) { mutableStateOf(false) }
        var failed by remember(rule.id) { mutableStateOf(false) }
        LaunchedEffect(rule.id) {
            try {
                existingGoalMetadata = withContext(Dispatchers.IO) { goalMetadataStore.get(rule.id) }
                ready = true
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (_: Exception) { failed = true }
        }
        if (!ready) {
            if (failed) AlertDialog(onDismissRequest = onDismiss,
                text = { Text(stringResource(R.string.plan_error)) },
                confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.plan_dismiss)) } })
            else LinearProgressIndicator(Modifier.fillMaxWidth())
            return
        }
    }
    val required = stringResource(R.string.plan_required)
    val positive = stringResource(R.string.plan_positive)
    val future = stringResource(R.string.plan_future)
    val saveError = stringResource(R.string.plan_save_error)
    val existingSchedule =
        remember(rule?.id, bill) {
            if (bill && rule != null) {
                schedules.config(rule.id)
            } else {
                null
            }
        }

    var name by remember {
        mutableStateOf(
            rule?.displayLabel
                ?: rule?.name.orEmpty()
        )
    }
    var payee by remember {
        mutableStateOf(
            rule?.counterpartyExact
                ?.takeUnless {
                    it.startsWith(
                        "__PESATRACK_VOICE_GOAL__"
                    )
                }
                ?.ifBlank {
                    rule.counterpartyContains
                }
                .orEmpty()
        )
    }
    var target by remember {
        mutableStateOf(
            rule?.plannedAmountMinor
                ?.let {
                    java.math.BigDecimal
                        .valueOf(it, 2)
                        .toPlainString()
                }
                .orEmpty()
        )
    }
    var totalTarget by remember(
        rule?.id,
        bill
    ) {
        mutableStateOf(
            existingGoalMetadata
                ?.totalTargetMinor
                ?.let {
                    java.math.BigDecimal
                        .valueOf(it, 2)
                        .toPlainString()
                }
                .orEmpty()
        )
    }
    var hasTargetDate by remember(
        rule?.id,
        bill
    ) {
        mutableStateOf(
            existingGoalMetadata
                ?.targetDateEpochMs != null
        )
    }
    var targetDateEpochMs by remember(
        rule?.id,
        bill
    ) {
        val calendar =
            Calendar.getInstance().apply {
                add(
                    Calendar.MONTH,
                    6
                )
            }
        mutableLongStateOf(
            existingGoalMetadata
                ?.targetDateEpochMs
                ?: calendar.timeInMillis
        )
    }
    var cadence by remember(rule?.id, bill) {
        mutableStateOf(
            existingSchedule?.cadence
                ?: BillCadence.MONTHLY
        )
    }
    var monthlyDueDate by remember(rule?.id, bill) {
        val calendar =
            Calendar.getInstance()
        val preferredDay =
            existingSchedule?.dueDay
                ?: calendar.get(
                    Calendar.DAY_OF_MONTH
                )
        calendar.set(
            Calendar.DAY_OF_MONTH,
            minOf(
                preferredDay,
                calendar.getActualMaximum(
                    Calendar.DAY_OF_MONTH
                )
            )
        )
        mutableLongStateOf(
            calendar.timeInMillis
        )
    }
    var weeklyDueDay by remember(rule?.id, bill) {
        mutableIntStateOf(
            existingSchedule
                ?.dueDayOfWeek
                ?: Calendar.MONDAY
        )
    }

    var error by remember {
        mutableStateOf<String?>(null)
    }
    var busy by remember {
        mutableStateOf(false)
    }
    var remove by remember {
        mutableStateOf(false)
    }

    fun save(delete: Boolean = false) {
        if (busy) return
        busy = true
        scope.launch {
            try {
                withContext(Dispatchers.IO) {
                    if (
                        delete &&
                        rule != null
                    ) {
                        PlanningRuleRepository(
                            context
                        ).disable(rule.id)
                        if (bill) {
                            schedules.remove(
                                rule.id
                            )
                        } else {
                            goalMetadataStore.delete(
                                rule.id
                            )
                        }
                    } else {
                        require(
                            name.isNotBlank() &&
                                payee.isNotBlank()
                        ) {
                            required
                        }

                        val minor =
                            requireNotNull(
                                parseSalaryAmount(
                                    target
                                )
                            ) {
                                if (KesMoneyInput.parse(target) == null) KesMoneyInput.FORMAT_MESSAGE else positive
                            }

                        val overallTargetMinor =
                            if (!bill) {
                                totalTarget
                                    .trim()
                                    .takeIf {
                                        it.isNotBlank()
                                    }
                                    ?.let {
                                        requireNotNull(
                                            parseSalaryAmount(
                                                it
                                            )
                                        ) {
                                            if (KesMoneyInput.parse(it) == null) KesMoneyInput.FORMAT_MESSAGE else positive
                                        }
                                    }
                            } else {
                                null
                            }

                        val targetDate =
                            if (
                                !bill &&
                                hasTargetDate
                            ) {
                                require(
                                    targetDateEpochMs >
                                        System
                                            .currentTimeMillis()
                                ) {
                                    future
                                }
                                targetDateEpochMs
                            } else {
                                null
                            }

                        val saved =
                            PlanningRuleRepository(
                                context
                            ).save(
                                name,
                                payee,
                                minor,
                                bill,
                                rule
                            )

                        if (!bill) {
                            goalMetadataStore.save(
                                ruleId = saved.id,
                                totalTargetMinor =
                                    overallTargetMinor,
                                targetDateEpochMs =
                                    targetDate
                            )
                        }

                        if (bill) {
                            // Link safe historical matches so a bill already
                            // paid earlier this month does not reappear as due.
                            TransactionStore
                                .get(context)
                                .reapplyRule(
                                    rule = saved,
                                    rebuildPayCycles =
                                        true
                                )

                            val dueDay =
                                Calendar
                                    .getInstance()
                                    .apply {
                                        timeInMillis =
                                            monthlyDueDate
                                    }
                                    .get(
                                        Calendar.DAY_OF_MONTH
                                    )

                            schedules.saveSchedule(
                                ruleId = saved.id,
                                cadence = cadence,
                                dueDay =
                                    if (
                                        cadence ==
                                        BillCadence.MONTHLY
                                    ) {
                                        dueDay
                                    } else {
                                        null
                                    },
                                dueDayOfWeek =
                                    if (
                                        cadence ==
                                        BillCadence.WEEKLY
                                    ) {
                                        weeklyDueDay
                                    } else {
                                        null
                                    },
                                enabled =
                                    existingSchedule
                                        ?.reminders
                                        ?: false
                            )
                        }
                    }
                }
                onDismiss()
            } catch (
                cancelled:
                    kotlinx.coroutines.CancellationException
            ) {
                throw cancelled
            } catch (
                failure: Exception
            ) {
                error =
                    com.kedevjimmy.pesatrack.domain.model.UserFacingError.message(failure, saveError)
            } finally {
                busy = false
            }
        }
    }

    val focus = LocalFocusManager.current
    val scroll = rememberScrollState()
    val colors = MaterialTheme.colorScheme
    val heading = when {
        rule == null && bill -> R.string.plan_new_bill
        rule == null -> R.string.plan_new_goal
        bill -> R.string.plan_edit_bill
        else -> R.string.plan_edit_goal
    }
    ModalBottomSheet(onDismissRequest = { if (!busy) onDismiss() },
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = RoundedCornerShape(topStart = PesaDesignTokens.heroRadius, topEnd = PesaDesignTokens.heroRadius),
        containerColor = colors.surface) {
        Column(Modifier.fillMaxWidth().imePadding().navigationBarsPadding().padding(horizontal = PesaDesignTokens.screenHorizontalPadding)) {
            Column(Modifier.fillMaxWidth().weight(1f, fill = false).verticalScroll(scroll)
                .padding(bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(if (remove) stringResource(R.string.plan_remove_title, name) else stringResource(heading),
                    style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.ExtraBold)
                if (remove) {
                    Text(stringResource(R.string.plan_remove_body))
                } else {
                    PlanLabel(if (bill) R.string.plan_details else R.string.plan_savings)
                    PlanField(name, if (bill) R.string.plan_bill else R.string.plan_goal, !busy) {
                        name = it
                        error = null
                    }
                    PlanField(target, when {
                        !bill -> R.string.plan_target
                        cadence == BillCadence.WEEKLY -> R.string.plan_week
                        else -> R.string.plan_month
                    }, !busy, money = true) { target = it; error = null }
                    if (bill) {
                        PlanLabel(R.string.plan_schedule)
                        BillFrequency(cadence, weeklyDueDay, monthlyDueDate, !busy,
                            { cadence = it }, { weeklyDueDay = it }, { monthlyDueDate = it })
                    } else {
                        PlanField(totalTarget, R.string.plan_total, !busy, money = true,
                            hint = R.string.plan_optional) { totalTarget = it; error = null }
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text(stringResource(R.string.plan_deadline), Modifier.weight(1f))
                            Switch(colors = pesaSwitchColors(), checked = hasTargetDate, enabled = !busy,
                                onCheckedChange = { hasTargetDate = it; error = null })
                        }
                        if (hasTargetDate) SalaryReceiptDateButton(targetDateEpochMs, !busy,
                            stringResource(R.string.plan_deadline), allowFuture = true) {
                            targetDateEpochMs = it
                            error = null
                        }
                    }
                    PlanLabel(if (bill) R.string.plan_match else R.string.plan_transfer)
                    PlanField(payee, if (bill) R.string.plan_payee else R.string.plan_destination, !busy,
                        hint = if (bill) R.string.plan_payee_tip else R.string.plan_destination_tip,
                        done = true) { payee = it; error = null }
                    Text(stringResource(if (bill) R.string.plan_bill_note else R.string.plan_goal_note),
                        style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
                    if (rule != null) TextButton(enabled = !busy, onClick = {
                        focus.clearFocus()
                        error = null
                        remove = true
                    }) {
                        Text(stringResource(if (bill) R.string.plan_remove_bill else R.string.plan_remove_goal),
                            color = colors.error)
                    }
                }
                error?.let { Text(it, color = colors.error) }
            }
            LaunchedEffect(error, remove) {
                if (error != null) scroll.scrollTo(scroll.maxValue)
                else if (remove) scroll.scrollTo(0)
            }
            HorizontalDivider()
            Row(Modifier.fillMaxWidth().padding(vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedButton(onClick = {
                    if (remove) { remove = false; error = null } else onDismiss()
                }, enabled = !busy, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) {
                    Text(stringResource(R.string.plan_cancel))
                }
                Button(enabled = !busy, onClick = { focus.clearFocus(); save(remove) },
                    colors = ButtonDefaults.buttonColors(containerColor = if (remove) colors.error else colors.primary,
                        contentColor = if (remove) colors.onError else colors.onPrimary),
                    modifier = Modifier.weight(1.35f).heightIn(min = 48.dp)) {
                    Text(stringResource(when {
                        remove -> R.string.plan_remove
                        bill -> R.string.plan_save_bill
                        else -> R.string.plan_save_goal
                    }))
                }
            }
        }
    }
}

@Composable
private fun PlanLabel(label: Int) {
    val icon = when (label) {
        R.string.plan_schedule -> Icons.Rounded.CalendarMonth
        R.string.plan_savings -> Icons.Rounded.Savings
        R.string.plan_details -> Icons.Rounded.ReceiptLong
        else -> Icons.Rounded.SyncAlt
    }
    SecondaryHeading(stringResource(label), icon, Modifier.padding(top = PesaDesignTokens.compactGap))
}

@Composable
private fun PlanField(value: String, label: Int, enabled: Boolean, money: Boolean = false,
    hint: Int? = null, done: Boolean = false, change: (String) -> Unit) {
    OutlinedTextField(value = value, onValueChange = change, enabled = enabled, singleLine = true,
        modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(PesaDesignTokens.controlRadius),
        label = { Text(stringResource(label)) },
        supportingText = if (hint == null) null else { { Text(stringResource(hint)) } },
        visualTransformation = if (money) MoneyGroupingVisualTransformation
            else androidx.compose.ui.text.input.VisualTransformation.None,
        keyboardOptions = KeyboardOptions(keyboardType = if (money) KeyboardType.Decimal else KeyboardType.Text,
            imeAction = if (done) ImeAction.Done else ImeAction.Next))
}

@Composable
private fun BillFrequency(cadence: BillCadence, weekday: Int, date: Long, enabled: Boolean,
    setCadence: (BillCadence) -> Unit, setDay: (Int) -> Unit, setDate: (Long) -> Unit) {
    val monthly = cadence == BillCadence.MONTHLY
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(BillCadence.MONTHLY, BillCadence.WEEKLY).forEach { option ->
            val selected = cadence == option
            FilterChip(selected = selected, onClick = { setCadence(option) }, enabled = enabled,
                modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                label = { Text(stringResource(if (option == BillCadence.MONTHLY)
                    R.string.plan_monthly else R.string.plan_weekly)) },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer))
        }
    }
    if (monthly) {
        SalaryReceiptDateButton(date, enabled, stringResource(R.string.plan_due), true, setDate)
        val day = Calendar.getInstance().apply { timeInMillis = date }.get(Calendar.DAY_OF_MONTH)
        Text(stringResource(R.string.plan_repeats, day), style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
    } else {
        val names = java.text.DateFormatSymbols.getInstance().weekdays
        var expanded by remember { mutableStateOf(false) }
        Box {
            OutlinedButton(onClick = { expanded = true }, enabled = enabled,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp), shape = MaterialTheme.shapes.medium) {
                Text(stringResource(R.string.plan_day), Modifier.weight(1f))
                Text(names.getOrNull(weekday)?.takeIf { it.isNotBlank() } ?: stringResource(R.string.plan_change))
            }
            DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                ((Calendar.MONDAY..Calendar.SATURDAY).toList() + Calendar.SUNDAY).forEach { day ->
                    DropdownMenuItem(text = { Text(names[day]) }, onClick = {
                        setDay(day)
                        expanded = false
                    })
                }
            }
        }
    }
}

@Composable
internal fun EmptyPlanCard(title: Int, hint: Int, action: Int, onCreate: () -> Unit) {
    Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surface) {
        Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(stringResource(title), style = MaterialTheme.typography.titleLarge)
            Text(stringResource(hint), style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            Button(onClick = onCreate, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                Text(stringResource(action))
            }
        }
    }
}
