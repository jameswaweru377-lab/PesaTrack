package com.kedevjimmy.pesatrack.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.kedevjimmy.pesatrack.R
import com.kedevjimmy.pesatrack.domain.model.KesMoneyFormat
import com.kedevjimmy.pesatrack.domain.recurring.RecurringPatternCandidate
import com.kedevjimmy.pesatrack.domain.rules.MoneyLeft
import com.kedevjimmy.pesatrack.domain.rules.SalaryForecastCommitment
import com.kedevjimmy.pesatrack.ui.components.FundingGapCard
import com.kedevjimmy.pesatrack.ui.theme.PesaDesignTokens
import com.kedevjimmy.pesatrack.ui.theme.WaveSheetEdge
import com.kedevjimmy.pesatrack.ui.theme.waveHeader

internal const val PLAN_MASK = "••••••"

/** Text this large needs a whole line, so side-by-side parts stack. */
@Composable
internal fun planLargeText(): Boolean = LocalDensity.current.fontScale > 1.35f

@Composable
internal fun planDate(atMs: Long, pattern: String): String =
    homeDayName(atMs, LocalConfiguration.current.locales[0], pattern)

/** The navy top of Plan. It stays on screen while the page scrolls. */
@Composable
internal fun PlanWaveBar(title: String, onBack: (() -> Unit)? = null, onPayday: (() -> Unit)? = null,
    slim: SlimFigure? = null, mark: (@Composable () -> Unit)? = null, actions: @Composable RowScope.() -> Unit = {}) {
    val ink = PesaDesignTokens.waveOnHeader
    var hidden by balanceMaskState()
    val button = if (slim == null) Modifier else Modifier.slimButton(slim.progress)
    Row(Modifier.fillMaxWidth().waveHeader().then(if (slim == null) Modifier else Modifier.slimBar(slim.progress))
        .padding(horizontal = PesaDesignTokens.screenHorizontalPadding, vertical = 8.dp)
        .heightIn(min = PesaDesignTokens.minimumTouchTarget), verticalAlignment = Alignment.CenterVertically) {
        if (onBack != null) FilledIconButton(onClick = onBack, modifier = Modifier.size(PesaDesignTokens.minimumTouchTarget),
            colors = IconButtonDefaults.filledIconButtonColors(containerColor = ink, contentColor = PesaDesignTokens.waveHeader)) {
            Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.plan_back))
        }
        mark?.let { Box(Modifier.padding(start = 12.dp)) { it() } }
        val name = @Composable { modifier: Modifier ->
            Text(title, modifier.semantics { heading() }, color = ink, style = if (slim == null && planLargeText()) MaterialTheme.typography.titleMedium else MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        }
        if (slim != null && onBack != null) Spacer(Modifier.width(12.dp))
        if (slim != null) SlimTitle(slim.progress, slim.label, slim.figure, slim.onTop) { name(Modifier) }
        else name(Modifier.weight(1f).padding(start = if (onBack != null) 12.dp else 0.dp))
        if (onPayday != null) {
            IconButton(onClick = { hidden = !hidden }, modifier = button) {
                Icon(if (hidden) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                    stringResource(if (hidden) R.string.plan_show_amounts else R.string.plan_hide_amounts), tint = ink)
            }
            IconButton(onClick = onPayday, modifier = button) {
                Icon(Icons.Rounded.CalendarMonth, stringResource(R.string.plan_change_payday), tint = ink)
            }
        }
        actions()
    }
}

/** What is left, and the road to payday. The amount opens the full breakdown. */
@Composable
internal fun PlanWaveHero(
    left: MoneyLeft, road: PlanRoad, startMs: Long?, paydayMs: Long?, hidden: Boolean,
    onDetails: () -> Unit, onPayday: () -> Unit, late: Boolean = false
) {
    val ink = PesaDesignTokens.waveOnHeader
    val pale = PesaDesignTokens.waveOnHeaderMuted
    val type = MaterialTheme.typography
    val money = { minor: Long -> if (hidden) PLAN_MASK else KesMoneyFormat.amount(minor) }
    Column(Modifier.fillMaxWidth().waveHeader()) {
        Column(Modifier.fillMaxWidth().waveHeader(ribbons = true)
            .clickable(role = Role.Button, onClickLabel = stringResource(R.string.plan_open_breakdown), onClick = onDetails)
            .padding(horizontal = PesaDesignTokens.screenHorizontalPadding).padding(top = 4.dp, bottom = 12.dp)) {
            val partial = left.partial || left.everydayMinor == null
            val notes = listOfNotNull(
                if (partial) stringResource(if (left.partialShort) R.string.money_left_partial_short else R.string.money_left_partial) else null,
                if (!road.hasPayday && !late) stringResource(R.string.plan_when_payday) else null)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.home_safe_title), color = pale, style = type.titleSmall)
                if (notes.isNotEmpty()) NoteButton(stringResource(if (partial) R.string.note_partial_title else R.string.note_payday_title),
                    notes, warning = partial)
            }
            Text(left.leftMinor?.let(money) ?: stringResource(R.string.money_left_unknown), color = ink, style = type.displayLarge)
            val beside = Modifier.fillMaxWidth(if (planLargeText()) 1f else 0.8f).padding(top = 4.dp)
            val short = left.statedShortfallMinor
            val days = left.daysToPayday
            val window = left.payday
            val line = when {
                short != null -> stringResource(R.string.money_left_short, money(short))
                late -> stringResource(R.string.salary_late)
                left.daysLeftInMonth != null -> {
                    val until = pluralStringResource(R.plurals.home_days_left_month, left.daysLeftInMonth, left.daysLeftInMonth)
                    left.perDayMinor?.let { stringResource(R.string.home_per_day, money(it), until) } ?: until
                }
                window != null && planDay(window.startEpochMs) != planDay(window.endEpochMs) -> {
                    val until = stringResource(R.string.home_pill_payday, paydayRange(window))
                    left.perDayMinor?.let { stringResource(R.string.plan_about_per_day, money(it), until) } ?: until
                }
                days == null -> null
                else -> {
                    val payday = when (days) {
                        0 -> stringResource(R.string.money_left_payday_today)
                        1 -> stringResource(R.string.home_safe_one_day)
                        else -> stringResource(R.string.home_safe_days, days)
                    }
                    left.perDayMinor?.let { stringResource(R.string.home_per_day, money(it), payday) } ?: payday
                }
            }
            line?.let { Text(it, beside, color = pale, style = type.bodyMedium) }
        }
        PlanRoadScene(road, if (left.daysLeftInMonth != null) R.string.plan_road_month_end else R.string.plan_road_sign)
        Row(Modifier.fillMaxWidth().padding(horizontal = PesaDesignTokens.screenHorizontalPadding, vertical = 6.dp)) {
            Text(startMs?.let { planDate(it, "d MMM") } ?: stringResource(R.string.plan_road_today), Modifier.weight(1f),
                color = pale, style = type.labelMedium)
            Text(paydayMs?.let { planDate(it, "d MMM") } ?: stringResource(R.string.plan_road_unknown),
                color = pale, style = type.labelMedium)
        }
        if (!road.hasPayday && !late) Button(onPayday, Modifier.fillMaxWidth()
            .padding(horizontal = PesaDesignTokens.screenHorizontalPadding).padding(top = 4.dp, bottom = 12.dp)
            .heightIn(min = PesaDesignTokens.minimumTouchTarget), shape = MaterialTheme.shapes.small,
            colors = ButtonDefaults.buttonColors(containerColor = ink, contentColor = PesaDesignTokens.waveHeader)) {
            Text(stringResource(R.string.plan_tell_payday), fontWeight = FontWeight.Bold)
        }
        WaveSheetEdge()
    }
}

/** A section title with an optional link beside it. */
@Composable
private fun PlanHeading(title: Int, link: Int? = null, onLink: () -> Unit = {}) {
    Row(Modifier.fillMaxWidth().heightIn(min = PesaDesignTokens.minimumTouchTarget), verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(title), Modifier.weight(1f).semantics { heading() }, color = MaterialTheme.colorScheme.onSurface,
            style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        if (link != null) TextButton(onLink, contentPadding = PaddingValues(start = 8.dp)) {
            Text(stringResource(link), fontWeight = FontWeight.Bold)
        }
    }
}

/** In accounts, minus bills, minus set aside: the same parts the money-left rule used. */
@Composable
internal fun PlanWaveParts(left: MoneyLeft, hidden: Boolean, onDetails: () -> Unit) {
    var about by remember { mutableStateOf(false) }
    val unknown = stringResource(R.string.money_left_unknown)
    val value = { minor: Long?, taken: Boolean ->
        when {
            minor == null -> unknown
            hidden -> PLAN_MASK
            taken && minor > 0L -> KesMoneyFormat.MINUS + KesMoneyFormat.number(minor)
            else -> KesMoneyFormat.number(minor)
        }
    }
    val parts = listOf(
        R.string.plan_in_accounts to value(left.everydayMinor, false),
        (if (left.payday == null) R.string.plan_unpaid_bills else R.string.phase3_bills) to value(left.billsMinor, true),
        R.string.money_left_set_aside to value(left.setAsideMinor, true)
    )
    Column(Modifier.fillMaxWidth()) {
        PlanHeading(R.string.plan_how, R.string.plan_what_is_this) { about = true }
        if (planLargeText()) parts.forEach { (label, amount) ->
            PlanPart(label, amount, Modifier.fillMaxWidth().padding(vertical = 4.dp))
        } else Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
            parts.forEachIndexed { index, (label, amount) ->
                if (index > 0) VerticalDivider(Modifier.padding(end = 12.dp), color = MaterialTheme.colorScheme.outlineVariant)
                PlanPart(label, amount, Modifier.weight(1f))
            }
        }
    }
    if (about) AlertDialog(onDismissRequest = { about = false },
        title = { Text(stringResource(R.string.money_left_about)) },
        text = { Text(stringResource(R.string.money_left_about_body)) },
        confirmButton = { TextButton(onClick = { about = false }) { Text(stringResource(R.string.plan_got_it)) } },
        dismissButton = {
            TextButton(onClick = { about = false; onDetails() }) { Text(stringResource(R.string.plan_open_breakdown)) }
        })
}

@Composable
private fun PlanPart(label: Int, amount: String, modifier: Modifier) = Column(modifier.semantics(mergeDescendants = true) {}) {
    Text(stringResource(label), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
    Text(amount, color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
}

/** The bills taken off money left, soonest first. */
@Composable
internal fun PlanWaveBills(
    bills: List<SalaryForecastCommitment>, hasPayday: Boolean, hasBills: Boolean, todayMs: Long, hidden: Boolean,
    onBills: () -> Unit, onAddBill: () -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    Column(Modifier.fillMaxWidth()) {
        PlanHeading(R.string.plan_coming_up, if (hasBills) R.string.plan_see_bills else null, onBills)
        if (bills.isEmpty()) Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(PesaDesignTokens.compactGap)) {
            Text(stringResource(when {
                !hasBills -> R.string.plan_no_bills
                hasPayday -> R.string.plan_no_bills_payday
                else -> R.string.plan_no_bills_month
            }), Modifier.weight(1f), color = scheme.onSurfaceVariant, style = type.bodyMedium)
            FilledTonalButton(onAddBill, Modifier.heightIn(min = PesaDesignTokens.minimumTouchTarget), shape = MaterialTheme.shapes.small) {
                Icon(Icons.Rounded.Add, null, Modifier.size(18.dp))
                Text(stringResource(R.string.plan_add_bill), Modifier.padding(start = 6.dp), fontWeight = FontWeight.Bold)
            }
        }
        bills.take(3).forEachIndexed { index, bill ->
            if (index > 0) HorizontalDivider(color = scheme.outlineVariant)
            PlanBillRow(planBillFriendlyName(bill.label), bill.dueEpochMs,
                if (hidden) PLAN_MASK else KesMoneyFormat.number(bill.amountMinor), todayMs, onClick = onBills)
        }
    }
}

/** Possible monthly bills first, then spending whose source is unknown. Its explanation opens in place. */
@Composable
internal fun PlanWaveQuestions(
    candidates: List<RecurringPatternCandidate>, unexplainedMinor: Long, hidden: Boolean,
    onAdd: (RecurringPatternCandidate) -> Unit, onDismiss: (RecurringPatternCandidate) -> Unit
) {
    var open by remember { mutableStateOf(false) }
    val scheme = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    Column(verticalArrangement = Arrangement.spacedBy(PesaDesignTokens.compactGap)) {
        PlanHeading(R.string.plan_worth_a_look)
        candidates.forEach { candidate ->
            PlanBillQuestion(candidate, hidden, { onAdd(candidate) }, { onDismiss(candidate) })
        }
        if (unexplainedMinor > 0L) {
            Row(Modifier.fillMaxWidth().clickable(role = Role.Button) { open = !open }
                .heightIn(min = PesaDesignTokens.bottomBarHeight), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(PesaDesignTokens.sectionGap)) {
                PlanMark(Icons.AutoMirrored.Rounded.HelpOutline)
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.plan_no_source, if (hidden) PLAN_MASK else KesMoneyFormat.amount(unexplainedMinor)),
                        color = scheme.onSurface, style = type.titleSmall, fontWeight = FontWeight.Bold)
                    Text(stringResource(R.string.plan_no_source_body), color = scheme.onSurfaceVariant, style = type.bodySmall)
                }
                Icon(if (open) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    stringResource(if (open) R.string.plan_hide_reason else R.string.plan_show_reason), tint = scheme.onSurfaceVariant)
            }
            // The explanation states the amount, so it waits until amounts are shown.
            if (open && !hidden) FundingGapCard(unexplainedMinor)
        }
    }
}

/** Nothing is added until the person confirms the bill on the next sheet. */
@Composable
private fun PlanBillQuestion(candidate: RecurringPatternCandidate, hidden: Boolean, onAdd: () -> Unit, onDismiss: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    Surface(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.medium, color = scheme.background,
        border = BorderStroke(PesaDesignTokens.cardOutlineWidth, scheme.outlineVariant)) {
        Column(Modifier.padding(PesaDesignTokens.cardContentPadding), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(PesaDesignTokens.sectionGap)) {
                PlanMark(Icons.Rounded.Repeat)
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.plan_bill_question, planBillFriendlyName(candidate.label)), color = scheme.onSurface,
                        style = type.titleMedium, fontWeight = FontWeight.Bold)
                    Text(pluralStringResource(R.plurals.plan_bill_question_body, candidate.occurrenceCount,
                        if (hidden) PLAN_MASK else KesMoneyFormat.amount(candidate.typicalAmountMinor), candidate.occurrenceCount,
                        candidate.medianIntervalDays), color = scheme.onSurfaceVariant, style = type.bodyMedium)
                }
            }
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(PesaDesignTokens.sectionGap)) {
                listOf(R.string.plan_not_bill to onDismiss, R.string.plan_yes_bill to onAdd).forEach { (label, action) ->
                    FilledTonalButton(action, Modifier.weight(1f).fillMaxHeight().heightIn(min = PesaDesignTokens.minimumTouchTarget),
                        shape = MaterialTheme.shapes.small) {
                        Text(stringResource(label), fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                    }
                }
            }
        }
    }
}

@Composable
private fun PlanMark(icon: ImageVector) = Box(Modifier.size(PesaDesignTokens.iconBubble)
    .background(MaterialTheme.colorScheme.surfaceVariant, CircleShape), contentAlignment = Alignment.Center) {
    Icon(icon, null, Modifier.size(21.dp), tint = MaterialTheme.colorScheme.primary)
}
