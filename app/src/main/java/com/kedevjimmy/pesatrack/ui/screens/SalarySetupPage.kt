package com.kedevjimmy.pesatrack.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.kedevjimmy.pesatrack.R
import com.kedevjimmy.pesatrack.domain.model.MoneyAccount
import com.kedevjimmy.pesatrack.domain.payroll.PayrollJournalPolicy
import com.kedevjimmy.pesatrack.domain.rules.ExpectedPayWindow
import com.kedevjimmy.pesatrack.ui.theme.PesaDesignTokens

/** What the person tells once about their salary. */
internal data class SalarySetup(val payer: String, val accountId: String, val usualMinor: Long, val startDay: Int, val endDay: Int, val byMonth: Boolean)

/** The days picked so far. [open] means the next tap is the last day. An end before the start runs into the next month. */
internal data class PaydayPick(val start: Int? = null, val end: Int? = null, val open: Boolean = false) {
    fun tap(day: Int) = if (open && start != null) PaydayPick(start, day) else PaydayPick(day, day, open = true)
    operator fun contains(day: Int): Boolean = start != null && end != null &&
        if (start <= end) day in start..end else day >= start || day <= end
}

/** "25 to 28 January", or one day. */
@Composable
internal fun paydayRange(window: ExpectedPayWindow, short: Boolean = false): String {
    val month = if (short) "MMM" else "MMMM"
    val last = planDate(window.endEpochMs, "d $month")
    return when {
        planDay(window.startEpochMs) == planDay(window.endEpochMs) -> last
        planDate(window.startEpochMs, "M") == planDate(window.endEpochMs, "M") ->
            stringResource(R.string.salary_window, planDate(window.startEpochMs, "d"), last)
        else -> stringResource(R.string.salary_window, planDate(window.startEpochMs, "d $month"), last)
    }
}

@Composable
internal fun SalarySetupPage(
    setup: SalarySetup?, payer: String, usualMinor: Long?, accounts: List<MoneyAccount>, accountId: String, byMonth: Boolean,
    busy: Boolean, error: String?, padding: PaddingValues, onBack: () -> Unit, onSkip: (() -> Unit)? = null,
    onSave: (SalarySetup) -> Unit
) {
    var name by rememberSaveable { mutableStateOf(payer) }
    var account by rememberSaveable { mutableStateOf(accountId) }
    var usual by rememberSaveable { mutableStateOf(usualMinor?.let(PayrollJournalPolicy::money)?.removeSuffix(".00").orEmpty()) }
    var start by rememberSaveable { mutableStateOf(setup?.startDay) }
    var end by rememberSaveable { mutableStateOf(setup?.endDay) }
    var open by rememberSaveable { mutableStateOf(false) }
    var month by rememberSaveable { mutableStateOf(byMonth) }
    var problem by remember { mutableStateOf<Int?>(null) }
    val pick = PaydayPick(start, end, open)
    PlanFormPage(R.string.salary_source_title, stringResource(R.string.salary_source_line), padding, onBack, "salary-page") {
        if (busy) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SoftField(name, { name = it }, stringResource(R.string.salary_who), Modifier.testTag("salary-payer"), !busy,
                    hint = stringResource(R.string.salary_who_line))
                if (accounts.isEmpty()) Text(stringResource(R.string.salary_need_account), color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium)
                else AccountPick(accounts, account, !busy) { account = it }
                SoftField(usual, { usual = it }, stringResource(R.string.salary_usual_field), Modifier.testTag("salary-usual"), !busy, money = true)
            }
        }
        item {
            SetupQuestion(R.string.salary_when, R.string.salary_when_line)
            PaydayGrid(pick, !busy) { day -> pick.tap(day).let { start = it.start; end = it.end; open = it.open } }
            val from = start; val through = end
            if (from != null && through != null) Text(when {
                from == through -> stringResource(R.string.salary_on_day, ordinalDay(from))
                from < through -> stringResource(R.string.salary_between, ordinalDay(from), ordinalDay(through))
                else -> stringResource(R.string.salary_across, ordinalDay(from), ordinalDay(through))
            }, Modifier.padding(top = 8.dp), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
        }
        item {
            SetupQuestion(R.string.count_title, R.string.count_line)
            MoneyPeriodChoice(month, !busy) { month = it }
        }
        item {
            (problem?.let { stringResource(it) } ?: error)?.let {
                Text(it, Modifier.padding(bottom = 8.dp), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
            }
            Button({
                val minor = parseSalaryAmount(usual); val from = start; val through = end
                problem = when {
                    name.isBlank() -> R.string.salary_need_payer
                    accounts.none { it.id == account } -> R.string.salary_need_pick
                    minor == null -> R.string.salary_need_usual
                    from == null || through == null -> R.string.salary_need_days
                    else -> null
                }
                if (problem == null && minor != null && from != null && through != null)
                    onSave(SalarySetup(name.trim(), account, minor, from, through, month))
            }, Modifier.fillMaxWidth().heightIn(min = 54.dp).testTag("salary-save"), !busy, MaterialTheme.shapes.medium) {
                Text(stringResource(R.string.salary_save), fontWeight = FontWeight.Bold)
            }
            if (onSkip != null) TextButton(onSkip, Modifier.fillMaxWidth().heightIn(min = PesaDesignTokens.minimumTouchTarget), !busy) {
                Text(stringResource(R.string.salary_skip))
            }
        }
    }
}

@Composable
private fun SetupQuestion(title: Int, line: Int) = Column(Modifier.padding(bottom = 10.dp)) {
    Text(stringResource(title), Modifier.semantics { heading() }, color = MaterialTheme.colorScheme.onSurface,
        style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
    Text(stringResource(line), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
}

/** A filled field on the sheet. [money] groups the thousands and shows KES. */
@Composable
internal fun SoftField(value: String, onValue: (String) -> Unit, label: String, modifier: Modifier = Modifier, enabled: Boolean = true,
    money: Boolean = false, hint: String? = null) {
    val scheme = MaterialTheme.colorScheme
    TextField(value, onValue, modifier.fillMaxWidth(), enabled, label = { Text(label) }, singleLine = true,
        textStyle = MaterialTheme.typography.titleMedium, shape = MaterialTheme.shapes.large,
        prefix = if (money) ({ Text("KES ") }) else null, supportingText = hint?.let { { Text(it) } },
        keyboardOptions = if (money) KeyboardOptions(keyboardType = KeyboardType.Decimal) else KeyboardOptions.Default,
        visualTransformation = if (money) MoneyGroupingVisualTransformation else androidx.compose.ui.text.input.VisualTransformation.None,
        colors = TextFieldDefaults.colors(focusedContainerColor = scheme.surfaceVariant, unfocusedContainerColor = scheme.surfaceVariant,
            disabledContainerColor = scheme.surfaceVariant, focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent, disabledIndicatorColor = Color.Transparent))
}

/** A soft box that opens something: a small label, and what is chosen now. */
@Composable
internal fun SoftPick(label: String, value: String, modifier: Modifier = Modifier, enabled: Boolean = true,
    icon: androidx.compose.ui.graphics.vector.ImageVector? = null, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Surface(onClick, modifier, enabled, MaterialTheme.shapes.large, scheme.surfaceVariant) {
        Row(Modifier.heightIn(min = 64.dp).padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (icon != null) Icon(icon, null, tint = scheme.primary)
            Column(Modifier.weight(1f)) {
                Text(label, color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                Text(value, color = scheme.onSurface, style = MaterialTheme.typography.titleMedium)
            }
            if (icon == null) Icon(Icons.Rounded.ChevronRight, null, tint = scheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun AccountPick(accounts: List<MoneyAccount>, selected: String, enabled: Boolean, onPick: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        SoftPick(stringResource(R.string.salary_which_account), accounts.firstOrNull { it.id == selected }?.name
            ?: stringResource(R.string.salary_choose), Modifier.fillMaxWidth().testTag("salary-account"), enabled) { open = true }
        DropdownMenu(open, { open = false }) {
            accounts.forEach { account ->
                DropdownMenuItem({ Text(account.name) }, { onPick(account.id); open = false }, Modifier.testTag("salary-account-${account.id}"))
            }
        }
    }
}

/** The days of a month, seven to a row. */
@Composable
private fun PaydayGrid(pick: PaydayPick, enabled: Boolean, onTap: (Int) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val corner = PesaDesignTokens.chipRadius
    Surface(color = scheme.surfaceVariant, shape = MaterialTheme.shapes.large) {
        Column(Modifier.padding(horizontal = 4.dp, vertical = 6.dp)) {
            (1..31).chunked(7).forEach { week ->
                Row {
                    week.forEach { day ->
                        val on = day in pick
                        // The picked days read as one bar, rounded only where it begins and ends.
                        val left = if (!on || day == pick.start || day == week.first()) corner else 0.dp
                        val right = if (!on || day == pick.end || day == week.last()) corner else 0.dp
                        Box(Modifier.weight(1f).heightIn(min = PesaDesignTokens.minimumTouchTarget).padding(vertical = 2.dp)
                            .background(if (on) scheme.primary else Color.Transparent, RoundedCornerShape(left, right, right, left))
                            .selectable(on, enabled, Role.Button) { onTap(day) }.testTag("salary-day-$day"), contentAlignment = Alignment.Center) {
                            Text("$day", color = if (on) scheme.onPrimary else scheme.onSurface, style = MaterialTheme.typography.bodyLarge,
                                fontWeight = if (on) FontWeight.Bold else FontWeight.Medium)
                        }
                    }
                    repeat(7 - week.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

/** Payday to payday, or by month. The same two boxes in setup, on the Salary page and in Profile. */
@Composable
internal fun MoneyPeriodChoice(byMonth: Boolean, enabled: Boolean = true, onChoose: (Boolean) -> Unit) {
    val boxes = @Composable { modifier: Modifier ->
        PeriodBox(R.string.count_payday, R.string.count_payday_line, !byMonth, enabled, modifier.testTag("count-payday")) { onChoose(false) }
        PeriodBox(R.string.count_month, R.string.count_month_line, byMonth, enabled, modifier.testTag("count-month")) { onChoose(true) }
    }
    if (planLargeText()) Column(verticalArrangement = Arrangement.spacedBy(10.dp)) { boxes(Modifier.fillMaxWidth()) }
    else Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(10.dp)) { boxes(Modifier.weight(1f).fillMaxHeight()) }
}

@Composable
private fun PeriodBox(title: Int, line: Int, chosen: Boolean, enabled: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Surface(modifier.selectable(chosen, enabled, Role.RadioButton, onClick = onClick), MaterialTheme.shapes.large, scheme.surfaceVariant,
        border = BorderStroke(2.dp, if (chosen) scheme.primary else Color.Transparent)) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(title), Modifier.weight(1f), color = scheme.onSurface, style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold)
                Icon(if (chosen) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked, null,
                    tint = if (chosen) scheme.primary else scheme.onSurfaceVariant)
            }
            Text(stringResource(line), color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
        }
    }
}
