package com.kedevjimmy.pesatrack.ui.screens

import kotlinx.coroutines.launch
import com.kedevjimmy.pesatrack.R
import androidx.compose.ui.res.stringResource

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.kedevjimmy.pesatrack.data.local.LedgerUpdateBus
import com.kedevjimmy.pesatrack.data.local.PayCycleStore
import com.kedevjimmy.pesatrack.data.local.SalaryForecastRepository
import com.kedevjimmy.pesatrack.domain.model.KesMoneyFormat
import com.kedevjimmy.pesatrack.domain.rules.MoneyLeftPolicy
import com.kedevjimmy.pesatrack.domain.rules.SalaryForecastCommitment
import com.kedevjimmy.pesatrack.domain.model.SmartRule
import com.kedevjimmy.pesatrack.domain.planning.VoicePlanKind
import com.kedevjimmy.pesatrack.planning.BillSchedules
import com.kedevjimmy.pesatrack.planning.ScheduledBill
import com.kedevjimmy.pesatrack.ui.components.ConceptLoadError
import com.kedevjimmy.pesatrack.ui.components.PesaCard
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Calendar

private fun billMonth(offset: Int): Calendar =
    Calendar.getInstance().apply {
        set(Calendar.DAY_OF_MONTH, 1)
        set(Calendar.HOUR_OF_DAY, 12)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
        add(Calendar.MONTH, offset)
    }

private enum class BillSort(val label: String) {
    DUE_DATE("Due Date"),
    AMOUNT("Amount"),
    NAME("Name")
}

@Composable
private fun BillReminderCard(
    schedules: BillSchedules
) {
    val context = LocalContext.current
    var leadDays by remember {
        mutableIntStateOf(schedules.globalReminderLeadDays())
    }
    var expanded by remember { mutableStateOf(false) }
    var pendingDays by remember { mutableIntStateOf(leadDays) }

    val permission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            leadDays = pendingDays
            schedules.setGlobalReminderLeadDays(
                days = pendingDays,
                enable = true
            )
        }
    }

    fun setDays(days: Int) {
        pendingDays = days
        if (
            Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            permission.launch(
                Manifest.permission.POST_NOTIFICATIONS
            )
        } else {
            leadDays = days
            schedules.setGlobalReminderLeadDays(
                days = days,
                enable = true
            )
        }
    }

    PesaCard {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                modifier = Modifier.size(48.dp),
                shape = RoundedCornerShape(15.dp),
                color = MaterialTheme.colorScheme.primaryContainer
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        Icons.Rounded.NotificationsActive,
                        null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }
            Column(
                modifier = Modifier.weight(1f).padding(start = 11.dp)
            ) {
                Text(
                    "Bill Reminders",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    "Get notified " + leadDays + " " +
                        if (leadDays == 1) {
                            "day before due date"
                        } else {
                            "days before due date"
                        },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Box {
                OutlinedButton(
                    onClick = { expanded = true },
                    shape = RoundedCornerShape(16.dp),
                    contentPadding = PaddingValues(
                        horizontal = 11.dp,
                        vertical = 8.dp
                    )
                ) {
                    Text(
                        leadDays.toString() + " " +
                            if (leadDays == 1) {
                                "day before"
                            } else {
                                "days before"
                            }
                    )
                    Icon(
                        Icons.Rounded.KeyboardArrowDown,
                        contentDescription = null
                    )
                }
                DropdownMenu(
                    expanded = expanded,
                    onDismissRequest = { expanded = false }
                ) {
                    listOf(1, 2, 3, 5, 7).forEach { days ->
                        DropdownMenuItem(
                            text = {
                                Text(
                                    days.toString() + " " +
                                        if (days == 1) {
                                            "day before"
                                        } else {
                                            "days before"
                                        }
                                )
                            },
                            onClick = {
                                setDays(days)
                                expanded = false
                            }
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BillsRemindersScreen(
    startAdding: Boolean = false,
    scaffoldPadding: PaddingValues,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val revision by LedgerUpdateBus.state.collectAsState()
    val schedules = remember { BillSchedules(context) }

    var monthOffset by remember { mutableIntStateOf(0) }
    var bills by remember {
        mutableStateOf<List<ScheduledBill>>(emptyList())
    }
    var dueBills by remember { mutableStateOf<List<SalaryForecastCommitment>>(emptyList()) }
    var beforePayday by remember { mutableStateOf(false) }
    var loaded by remember { mutableStateOf(false) }
    var incompleteBills by remember { mutableStateOf<List<SmartRule>>(emptyList()) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var retryLoad by remember { mutableIntStateOf(0) }
    var pendingAdd by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(startAdding) }
    var billEditor by remember { mutableStateOf(pendingAdd) }
    LaunchedEffect(Unit) { pendingAdd = false }
    var editingBill by remember { mutableStateOf<SmartRule?>(null) }
    var sort by remember { mutableStateOf(BillSort.DUE_DATE) }
    var sortExpanded by remember { mutableStateOf(false) }
    var voiceAdd by remember { mutableStateOf(false) }
    var marking by remember { mutableStateOf<Pair<String, Boolean>?>(null) }
    val markScope = androidx.compose.runtime.rememberCoroutineScope()

    LaunchedEffect(revision.revision, monthOffset, retryLoad) {
        loadError = null
        try {
            withContext(Dispatchers.IO) {
                val month = schedules.list(billMonth(monthOffset).timeInMillis)
                val left = if (monthOffset != 0) null else MoneyLeftPolicy.calculate(emptyList(),
                    SalaryForecastRepository(context).moneyLeftCommitments(PayCycleStore.get(context).snapshot(), month),
                    System.currentTimeMillis())
                Triple(month, schedules.unconfiguredRecurringRules(), left)
            }.let { (month, incomplete, left) ->
                bills = month
                incompleteBills = incomplete
                dueBills = left?.dueBills.orEmpty()
                beforePayday = left?.daysToPayday != null
                loaded = true
            }
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            android.util.Log.e("PesaTrackScreens", "Could not load bills")
            loadError = "Couldn't load this page. Your saved data is unchanged."
        }
    }

    val todayMs = System.currentTimeMillis()
    val months = (0..5).map { billMonth(it).timeInMillis }
    val toPay = billsToPay(dueBills.takeIf { monthOffset == 0 }, bills, beforePayday)
    val upcomingBills = when (sort) {
        BillSort.DUE_DATE -> toPay.lines.sortedBy { it.dueMs ?: Long.MAX_VALUE }
        BillSort.AMOUNT -> toPay.lines.sortedByDescending { it.amountMinor }
        BillSort.NAME -> toPay.lines.sortedBy { it.name }
    }
    val settledBills = bills.filter { it.dueThisMonth && it.remainingMinor <= 0L }
    fun openBill(ruleId: String) {
        editingBill = bills.firstOrNull { it.rule.id == ruleId }?.rule ?: return
        billEditor = true
    }

    marking?.let { (ruleId, paid) ->
        val bill = bills.firstOrNull { it.rule.id == ruleId } ?: return@let
        val due = toPay.lines.firstOrNull { it.ruleId == ruleId }
        BillMarkSheet(planBillFriendlyName(bill.rule.displayLabel ?: bill.rule.name),
            if (paid) stringResource(R.string.bill_paid_detail, KesMoneyFormat.amount(bill.expectedMinor))
            else KesMoneyFormat.amount(due?.amountMinor ?: bill.remainingMinor),
            paid, {
                markScope.launch(Dispatchers.IO) {
                    if (paid) schedules.markNotPaid(bill) else schedules.markPaid(ruleId)
                }
            }, stringResource(R.string.bill_edit), { openBill(ruleId) }, { marking = null })
    }

    if (voiceAdd) {
        VoicePlanningAssistantSheet(
            kind = VoicePlanKind.BILL,
            onDismiss = {
                voiceAdd = false
            },
            onSaved = {
                retryLoad++
            }
        )
    }

    if (billEditor) {
        SavingGoalEditor(
            rule = editingBill,
            bill = true
        ) {
            billEditor = false
            editingBill = null
        }
    }

    PlanSubPage(R.string.phase3_bills, billsHead(toPay, settledBills.size, months[monthOffset], loaded), scaffoldPadding, onBack,
        R.string.bills_add, { editingBill = null; billEditor = true }, "bills-list") {
        if (loadError != null) item { ConceptLoadError(loadError) { retryLoad++ } }
        item { BillsMonth(months, monthOffset, todayMs, bills) { monthOffset = it } }
        if (incompleteBills.isNotEmpty()) item {
            PesaCard {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Finish setting up a bill", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "A recurring payment was saved before its due date was confirmed. Choose the schedule so it appears on your calendar.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    incompleteBills.forEach { rule ->
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(rule.displayLabel ?: rule.name, modifier = Modifier.weight(1f))
                            TextButton(onClick = {
                                editingBill = rule
                                billEditor = true
                            }) { Text("Set due date") }
                        }
                    }
                }
            }
        }
        if (loaded) item {
            Column {
                PlanPageHeading(stringResource(R.string.plan_coming_up)) {
                    if (upcomingBills.size > 1) Box {
                        TextButton(onClick = { sortExpanded = true }) {
                            Text("Sort by: " + sort.label, style = MaterialTheme.typography.labelMedium)
                            Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = null)
                        }
                        DropdownMenu(expanded = sortExpanded, onDismissRequest = { sortExpanded = false }) {
                            BillSort.entries.forEach { choice ->
                                DropdownMenuItem(text = { Text(choice.label) }, onClick = {
                                    sort = choice
                                    sortExpanded = false
                                })
                            }
                        }
                    }
                }
                if (upcomingBills.isEmpty()) Text(stringResource(if (bills.isEmpty()) R.string.plan_empty_help else R.string.plan_paid),
                    color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                upcomingBills.forEachIndexed { index, line ->
                    if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    PlanBillRow(planBillFriendlyName(line.name), line.dueMs, KesMoneyFormat.number(line.amountMinor), todayMs) {
                        if (monthOffset == 0) marking = line.ruleId to false else openBill(line.ruleId)
                    }
                }
            }
        }
        if (settledBills.isNotEmpty()) item {
            Column {
                PlanPageHeading(stringResource(R.string.plan_bill_paid))
                settledBills.forEachIndexed { index, bill ->
                    if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    PlanBillRow(planBillFriendlyName(bill.rule.displayLabel ?: bill.rule.name), null,
                        KesMoneyFormat.number(bill.expectedMinor), todayMs, paid = true) {
                        if (monthOffset == 0) marking = bill.rule.id to true else openBill(bill.rule.id)
                    }
                }
            }
        }
        if (bills.isNotEmpty()) item { BillReminderCard(schedules) }
        item { SuggestedBillsPanel() }
        item { TextButton(onClick = { voiceAdd = true }) {
            Icon(Icons.Rounded.Mic, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("Add bill by voice")
        } }
    }
}
