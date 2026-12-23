package com.kedevjimmy.pesatrack.ui.screens

import android.app.DatePickerDialog
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.PriorityHigh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.kedevjimmy.pesatrack.R
import com.kedevjimmy.pesatrack.domain.model.KesMoneyFormat
import com.kedevjimmy.pesatrack.ui.theme.PesaDesignTokens
import com.kedevjimmy.pesatrack.ui.theme.isWaveDark
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/** Report months start in the phone's own time zone, so their names are read in it too. */
internal fun reportMonthName(startMs: Long, now: Long = System.currentTimeMillis()): String {
    val year = { at: Long -> Calendar.getInstance().apply { timeInMillis = at }.get(Calendar.YEAR) }
    return SimpleDateFormat(if (year(startMs) == year(now)) "MMMM" else "MMMM yyyy", Locale.getDefault()).format(Date(startMs))
}

@Composable
private fun kesOrMask(minor: Long, hidden: Boolean) = if (hidden) PLAN_MASK else KesMoneyFormat.amount(minor)

/** Earlier, the day, week or month itself, later. Pressing the middle opens the calendar. */
@Composable
internal fun ReportPeriodArrows(label: String, selectedEpochMs: Long, earlier: () -> Unit, later: (() -> Unit)?, onDate: (Long) -> Unit) {
    val context = LocalContext.current
    val round = Modifier.background(PesaDesignTokens.streetKerb, CircleShape)
    Row(Modifier.fillMaxWidth().padding(horizontal = PesaDesignTokens.screenHorizontalPadding).padding(bottom = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(round) { HeaderArrow(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, R.string.rpt_earlier, earlier) }
        Box(Modifier.weight(1f).heightIn(min = PesaDesignTokens.minimumTouchTarget).clickable(onClickLabel = stringResource(R.string.rpt_period), role = Role.Button) {
            val day = Calendar.getInstance().apply { timeInMillis = selectedEpochMs }
            DatePickerDialog(context, { _, year, month, date ->
                onDate(Calendar.getInstance().apply { clear(); set(year, month, date) }.timeInMillis)
            }, day.get(Calendar.YEAR), day.get(Calendar.MONTH), day.get(Calendar.DAY_OF_MONTH))
                .apply { datePicker.maxDate = System.currentTimeMillis() }.show()
        }, Alignment.Center) {
            Text(label, color = PesaDesignTokens.waveOnHeader, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        }
        Box(round) { HeaderArrow(Icons.AutoMirrored.Rounded.KeyboardArrowRight, R.string.rpt_later, later) }
    }
}

/** One bar a month. The highest is yellow and the month still running is blue. Decoration: the list below says the same. */
@Composable
internal fun MonthBars(months: List<ReportMonth>) {
    val highest = months.mapNotNull { it.totalMinor }.maxOrNull()?.coerceAtLeast(1L) ?: return
    val top = months.indexOfLast { it.totalMinor == highest }
    val gap = if (months.size > 6) 2.dp else 7.dp
    Column(Modifier.fillMaxWidth().clearAndSetSemantics {}) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 17.dp).height(134.dp), verticalAlignment = Alignment.Bottom) {
            months.forEachIndexed { index, month ->
                val total = month.totalMinor
                val tint = if (index == top) PesaDesignTokens.waveSun else if (month.finished) PesaDesignTokens.towerLight else PesaDesignTokens.monthRunning
                Column(Modifier.weight(1f).padding(horizontal = gap), horizontalAlignment = Alignment.CenterHorizontally) {
                    if (total == null) Box(Modifier.fillMaxWidth().height(31.dp).drawBehind { gapOutline() }, Alignment.Center) { ArtText("?", 13.dp, PesaDesignTokens.waveSun, Modifier) }
                    else {
                        if (months.size <= 6 || index == top) ArtText(shortSalary(total), 12.dp, if (index == top) PesaDesignTokens.waveSun else PesaDesignTokens.waveBar,
                            Modifier.requiredWidth(60.dp).padding(bottom = 4.dp), TextAlign.Center)
                        Box(Modifier.fillMaxWidth().height((total.toDouble() / highest * 108).toFloat().coerceAtLeast(6f).dp).background(tint, RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp)))
                    }
                }
            }
        }
        Spacer(Modifier.fillMaxWidth().height(5.dp).background(PesaDesignTokens.streetKerb))
        Row(Modifier.fillMaxWidth().padding(horizontal = 17.dp).padding(top = 7.dp, bottom = 12.dp)) {
            months.forEach { Box(Modifier.weight(1f), Alignment.Center) { ArtText(it.label, 11.dp, if (it.totalMinor == null) PesaDesignTokens.waveBar else PesaDesignTokens.waveOnHeader, Modifier) } }
        }
    }
}

/** Every month, newest first, beside the one before it. Pressing one opens it. */
@Composable
internal fun MonthList(months: List<ReportMonth>, onOpen: (ReportMonth) -> Unit) = Column {
    val scheme = MaterialTheme.colorScheme
    months.indices.reversed().forEach { index ->
        val month = months[index]
        val change = monthChange(months, index)
        val name = reportMonthName(month.startMs)
        val beside = when {
            month.totalMinor == null -> null
            !month.finished -> { val days = Calendar.getInstance().get(Calendar.DAY_OF_MONTH); pluralStringResource(R.plurals.rpt_days, days, days) }
            change == null -> null
            change == 0L -> stringResource(R.string.rpt_same)
            else -> stringResource(if (change < 0L) R.string.rpt_less else R.string.rpt_more, KesMoneyFormat.number(if (change < 0L) -change else change))
        }
        val tint = if (change == null || change <= 0L) planGood() else if (isWaveDark()) PesaDesignTokens.spentMoreDark else PesaDesignTokens.spentMore
        val words = @Composable { modifier: Modifier -> Column(modifier) {
            Text(if (month.finished) name else stringResource(R.string.rpt_so_far, name), color = scheme.onSurface, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            QuietText(if (month.totalMinor == null) stringResource(R.string.rpt_no_records) else month.biggest?.let { stringResource(R.string.rpt_is_biggest, groupName(it)) } ?: stringResource(R.string.rpt_nothing_spent))
        } }
        val figures = @Composable { align: Alignment.Horizontal -> Column(horizontalAlignment = align) {
            month.totalMinor?.let { Text(KesMoneyFormat.number(it), color = scheme.onSurface, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold) }
            beside?.let { Text(it, color = tint, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold) }
        } }
        Row(Modifier.fillMaxWidth().clickable(role = Role.Button) { onOpen(month) }.heightIn(min = PesaDesignTokens.bottomBarHeight).padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (planLargeText()) Column(Modifier.weight(1f)) { words(Modifier); figures(Alignment.Start) }
            else { words(Modifier.weight(1f)); figures(Alignment.End) }
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = scheme.onSurfaceVariant)
        }
        if (index != 0) HorizontalDivider(color = scheme.outlineVariant)
    }
}

/** The names being sorted, as they were when the person started. */
internal data class SortQueue(val payees: List<UnsortedPayee>, val groups: List<Pair<String, String>>, val at: Int)

@Composable
private fun payeeName(payee: UnsortedPayee) = payee.name ?: stringResource(R.string.rpt_no_name)

/** Everything without a group in this period, from the biggest name down. */
@Composable
internal fun NotSortedPage(payees: List<UnsortedPayee>?, failed: Boolean, periodLabel: String, choices: @Composable () -> Unit, padding: PaddingValues,
    onBack: () -> Unit, onRetry: () -> Unit, onOpen: (Int) -> Unit) {
    val hidden by balanceMaskState()
    BackHandler(onBack = onBack)
    val payments = payees.orEmpty().sumOf { it.payments.size }
    val total = remember(payees) { com.kedevjimmy.pesatrack.domain.model.CheckedMoney.orNull { com.kedevjimmy.pesatrack.domain.model.CheckedMoney.sum(payees.orEmpty().asSequence().map { it.totalMinor }) } }
    WavePage(stringResource(R.string.rpt_not_sorted), when {
        payees == null -> PlanPageHead("", "", stringResource(if (failed) R.string.rpt_error else R.string.rpt_loading))
        payees.isEmpty() -> PlanPageHead("", "", stringResource(R.string.rpt_in_period, stringResource(R.string.stm_all_sorted), periodLabel))
        else -> PlanPageHead(stringResource(R.string.stm_biggest), total?.let { kesOrMask(it, hidden) } ?: stringResource(R.string.home_unavailable),
            stringResource(R.string.rpt_in_period, stringResource(R.string.stm_payments_to, pluralStringResource(R.plurals.stm_payments, payments, payments),
                pluralStringResource(R.plurals.stm_names, payees.size, payees.size)), periodLabel))
    }, padding, onBack, if (payees.isNullOrEmpty()) null else stringResource(R.string.stm_start_one), { onOpen(0) }, "reports-not-sorted", barActions = { HideAmountsButton() }) {
        item(key = "period") { choices() }
        when {
            failed -> item(key = "failed") { TextButton(onRetry) { Text(stringResource(R.string.rpt_retry)) } }
            payees == null -> item(key = "loading") { LinearProgressIndicator(Modifier.fillMaxWidth()) }
            payees.isEmpty() -> item(key = "done") { SoftCard { Icon(Icons.Rounded.Check, null, tint = planGood()); CardWords(stringResource(R.string.stm_all_sorted), stringResource(R.string.stm_all_sorted_line)) } }
            else -> {
                itemsIndexed(payees, key = { _, payee -> payee.key }) { index, payee ->
                    val count = pluralStringResource(R.plurals.stm_payments, payee.payments.size, payee.payments.size)
                    val way = when (payee.type) {
                        "PAY_BILL", "PAYBILL" -> R.string.rpt_way_paybill
                        "BUY_GOODS" -> R.string.rpt_way_till
                        "SENT_MONEY", "SEND_MONEY" -> R.string.rpt_way_sent
                        "WITHDRAW", "WITHDRAWAL" -> R.string.rpt_way_cash
                        else -> null
                    }
                    RankedName(index, payeeName(payee), payee.totalMinor, payees.first().totalMinor, if (way == null) count else stringResource(R.string.rpt_in_period, count, stringResource(way)),
                        hidden, index == payees.lastIndex) { onOpen(index) }
                }
                item(key = "note") { QuietText(stringResource(R.string.rpt_answer_once)) }
            }
        }
    }
}

/** One name, its payments and one question. */
@Composable
internal fun SortPayeePage(queue: SortQueue, busy: Boolean, error: String?, padding: PaddingValues, onBack: () -> Unit, onSkip: () -> Unit,
    onPayment: (Long) -> Unit, onSave: (UnsortedPayee, String, Boolean) -> Unit) {
    val hidden by balanceMaskState()
    BackHandler(enabled = !busy, onBack = onBack)
    val payee = queue.payees[queue.at]
    val labels = queue.groups.toMap()
    var chosen by remember(payee.key) { mutableStateOf<String?>(null) }
    var all by remember(payee.key) { mutableStateOf(false) }
    var keep by remember(payee.key) { mutableStateOf(true) }
    val name = payeeName(payee)
    val shown = if (all) queue.groups.sortedBy { it.second } else spendingTileIds(null, labels.keys.toList()).map { it to labels.getValue(it) }
    WavePage(stringResource(R.string.rpt_not_sorted), PlanPageHead(name, kesOrMask(payee.totalMinor, hidden), pluralStringResource(R.plurals.stm_payments, payee.payments.size, payee.payments.size)),
        padding, { if (!busy) onBack() }, chosen?.let { stringResource(R.string.det_save_as, labels.getValue(it)) } ?: stringResource(R.string.det_pick_one),
        { chosen?.let { onSave(payee, it, keep && payee.canRemember) } }, "reports-sort", actionEnabled = chosen != null && !busy, barActions = { HideAmountsButton() },
        scene = { QueueDashes(queue.at, queue.payees.size) }, other = stringResource(R.string.stm_skip) to { if (!busy) onSkip() }) {
        if (error != null) item(key = "error") { ProfileHint(error, Icons.Rounded.PriorityHigh) }
        item(key = "question") { GroupQuestion(shown, null, chosen, !busy, { chosen = it }, if (all || shown.size == labels.size) null else ({ all = true })) }
        if (payee.canRemember) item(key = "remember") {
            ProfileRows(ProfileItem(null, stringResource(R.string.det_remember, name), stringResource(R.string.rpt_remember_line), checked = keep, enabled = !busy, onToggle = { keep = it }))
        }
        item(key = "payments") {
            Column { payee.payments.sortedByDescending { it.atMs }.let { rows -> rows.forEachIndexed { index, row ->
                PlanFactRow(planDate(row.atMs, "d MMMM yyyy"), kesOrMask(row.amountMinor, hidden), last = index == rows.lastIndex) { if (!busy) onPayment(row.id) }
            } } }
        }
        item(key = "note") { QuietText(stringResource(R.string.rpt_sort_note)) }
    }
}

/** Opens a month or a year told page by page. The same colours in light and dark. */
@Composable
internal fun StoryCard(title: String, line: String, open: () -> Unit) = Row(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.large)
    .background(androidx.compose.ui.graphics.Brush.horizontalGradient(PesaDesignTokens.storyCard)).clickable(onClickLabel = line, onClick = open)
    .padding(horizontal = 16.dp, vertical = 14.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
    Column(Modifier.weight(1f)) {
        Text(title, color = PesaDesignTokens.waveOnHeader, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold)
        Text(line, color = PesaDesignTokens.waveOnHeader, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
    }
    androidx.compose.foundation.Image(androidx.compose.ui.res.painterResource(R.drawable.payment_shilling_happy), null, Modifier.size(58.dp))
}
