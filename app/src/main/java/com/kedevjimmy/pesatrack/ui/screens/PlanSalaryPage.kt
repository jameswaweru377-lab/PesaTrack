package com.kedevjimmy.pesatrack.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.kedevjimmy.pesatrack.data.local.SalaryReceipt
import com.kedevjimmy.pesatrack.domain.model.CheckedMoney
import com.kedevjimmy.pesatrack.domain.model.KesMoneyFormat
import com.kedevjimmy.pesatrack.R
import com.kedevjimmy.pesatrack.domain.payroll.PayslipMatchPolicy
import com.kedevjimmy.pesatrack.domain.rules.LedgerClock
import com.kedevjimmy.pesatrack.ui.theme.PesaDesignTokens
import com.kedevjimmy.pesatrack.ui.theme.isWaveDark
import java.util.Calendar

/** Salary for one month. [extraMinor] is the part of it that was extra. Null when the total cannot be worked out. */
internal data class SalaryMonth(val startMs: Long, val amountMinor: Long?, val extraMinor: Long = 0L)

/**
 * Six months, oldest first. A salary counts for the month its payday range starts in, so one that came on the 1st
 * stays with the month before. A month without salary stays in as zero, unless it is this one and it has not come yet.
 */
internal fun salaryMonths(receipts: List<SalaryReceipt>, nowMs: Long, startDay: Int? = null, endDay: Int? = null): List<SalaryMonth> {
    val byMonth = receipts.groupBy { PayslipMatchPolicy.salaryMonth(it.receivedAtEpochMs, startDay, endDay) }
    val waiting = if (PayslipMatchPolicy.salaryMonth(nowMs, null, null) in byMonth.keys) 0 else 1
    return (5 downTo 0).map { back ->
        val start = Calendar.getInstance(LedgerClock.zone).apply {
            timeInMillis = nowMs
            set(Calendar.DAY_OF_MONTH, 1); set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
            add(Calendar.MONTH, -back - waiting)
        }.timeInMillis
        val own = byMonth[PayslipMatchPolicy.salaryMonth(start, null, null)].orEmpty()
        SalaryMonth(start, CheckedMoney.orNull { CheckedMoney.sum(own.asSequence().map { it.amountMinor }) },
            CheckedMoney.orNull { CheckedMoney.sum(own.asSequence().map { it.extra?.amountMinor ?: 0L }) } ?: 0L)
    }
}

/** 65k, 62.5k or 1.2M, cut short and never rounded up. */
internal fun shortSalary(minor: Long): String {
    fun cut(value: Long, unit: Long, sign: String): String {
        val tenths = value / (unit / 10L)
        return if (tenths % 10L == 0L) "${tenths / 10L}$sign" else "${tenths / 10L}.${tenths % 10L}$sign"
    }
    return when {
        minor >= 100_000_000L -> cut(minor, 100_000_000L, "M")
        minor >= 100_000L -> cut(minor, 100_000L, "k")
        else -> KesMoneyFormat.number(minor)
    }
}

/** 1st, 2nd, 3rd, 11th. */
internal fun ordinalDay(day: Int): String = "$day" + when {
    day % 100 in 11..13 -> "th"
    day % 10 == 1 -> "st"
    day % 10 == 2 -> "nd"
    day % 10 == 3 -> "rd"
    else -> "th"
}

@Composable
internal fun SalaryMonthBars(months: List<SalaryMonth>) {
    val scheme = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    val largest = months.maxOfOrNull { it.amountMinor ?: 0L }?.takeIf { it > 0L } ?: return
    val latest = months.indexOfLast { (it.amountMinor ?: 0L) > 0L }
    val before = if (isWaveDark()) PesaDesignTokens.waveBarDark else PesaDesignTokens.waveBar
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(if (planLargeText()) 4.dp else 12.dp),
        verticalAlignment = Alignment.Bottom) {
        months.forEachIndexed { index, month ->
            val amount = month.amountMinor ?: 0L
            val now = index == latest
            val name = planDate(month.startMs, "MMM")
            val described = "$name, ${KesMoneyFormat.amount(amount)}"
            Column(Modifier.weight(1f).clearAndSetSemantics { contentDescription = described },
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(if (amount > 0L) shortSalary(amount) else "", color = if (now) scheme.onSurface else scheme.onSurfaceVariant,
                    style = type.labelMedium, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    if (month.extraMinor > 0L) Box(Modifier.fillMaxWidth().height((BAR_HEIGHT * month.extraMinor / largest).coerceAtLeast(6f).dp)
                        .background(planGood(), RoundedCornerShape(topStart = PesaDesignTokens.controlRadius, topEnd = PesaDesignTokens.controlRadius)))
                    Box(Modifier.fillMaxWidth().height((BAR_HEIGHT * (amount - month.extraMinor) / largest).coerceAtLeast(6f).dp)
                        .background(if (now) scheme.primary else before, RoundedCornerShape(PesaDesignTokens.controlRadius)))
                }
                Text(name, color = if (now) scheme.primary else scheme.onSurfaceVariant, style = type.labelMedium,
                    fontWeight = if (now) FontWeight.Bold else FontWeight.Medium, maxLines = 1, softWrap = false)
            }
        }
    }
    if (months.any { it.extraMinor > 0L }) Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        BarKey(scheme.primary, R.string.plan_salary)
        BarKey(planGood(), R.string.salary_extra_key)
    }
}

private const val BAR_HEIGHT = 110f

@Composable
private fun BarKey(color: androidx.compose.ui.graphics.Color, label: Int) = Row(verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(6.dp)) {
    Box(Modifier.size(10.dp).background(color, MaterialTheme.shapes.extraSmall))
    Text(stringResource(label), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelMedium)
}

/** A plain fact with its answer at the end. Opens the place to change it when [onClick] is given. */
@Composable
internal fun PlanFactRow(label: String, value: String, modifier: Modifier = Modifier, last: Boolean = false, onClick: (() -> Unit)? = null) {
    val scheme = MaterialTheme.colorScheme
    Column(modifier.then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)) {
        Row(Modifier.fillMaxWidth().heightIn(min = PesaDesignTokens.minimumTouchTarget).padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(label, Modifier.weight(1f), color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodyLarge)
            Text(value, Modifier.weight(1.3f), color = scheme.onSurface, style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold, textAlign = TextAlign.End)
        }
        if (!last) HorizontalDivider(color = scheme.outlineVariant)
    }
}
