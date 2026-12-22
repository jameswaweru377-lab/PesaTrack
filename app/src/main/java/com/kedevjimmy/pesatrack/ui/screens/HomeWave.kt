package com.kedevjimmy.pesatrack.ui.screens

import android.content.Context
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.kedevjimmy.pesatrack.R
import com.kedevjimmy.pesatrack.data.local.CanonicalStoreLock
import com.kedevjimmy.pesatrack.data.local.DebtStore
import com.kedevjimmy.pesatrack.data.local.PersonalReceivableStore
import com.kedevjimmy.pesatrack.data.local.TransactionStore
import com.kedevjimmy.pesatrack.domain.model.KesMoneyFormat
import com.kedevjimmy.pesatrack.domain.rules.LedgerClock
import com.kedevjimmy.pesatrack.ui.theme.PesaDesignTokens
import com.kedevjimmy.pesatrack.ui.theme.WaveSheetEdge
import com.kedevjimmy.pesatrack.ui.theme.isWaveDark
import com.kedevjimmy.pesatrack.ui.theme.waveHeader
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Reads its own fourteen days, so the first days of a month still show the end of the last one. */
internal fun readHomeDays(context: Context, nowMs: Long = System.currentTimeMillis()): List<HomeDay> {
    val starts = homeDayStarts(nowMs)
    return synchronized(CanonicalStoreLock.monitor) {
        val store = TransactionStore.get(context)
        val debts = DebtStore.get(context)
        val shares = PersonalReceivableStore(context).linkedShares()
        val rows = store.activitySnapshotBetween(
            starts.first(), starts.last(), nowMs, LedgerClock.zone, performMaintenance = false
        ).trustedTransactions
        homeDays(rows, starts, store::trustedRefundOriginal, { shares[it]?.lentMinor ?: 0L }, debts::sumFeesBetween)
    }
}

internal fun homeDayName(startMs: Long, locale: Locale, pattern: String = "EEEE d MMM"): String =
    SimpleDateFormat(pattern, locale).apply { timeZone = LedgerClock.zone }.format(Date(startMs))

/** Every figure here comes from MoneyLeftPolicy; nothing is calculated for display. Null is unknown. */
internal data class HomeSafeHeroData(
    val moneyLeft: String?, val daysToPayday: Int?, val perDay: String?, val bills: String?,
    val setAside: String, val shortfall: String?, val partial: Boolean,
    val partialShort: Boolean
)

private const val MASK = "••••••"

/** What is left, per day, and anything that makes the figure less certain. Opens Accounts. */
@Composable
internal fun HomeMoneyHero(data: HomeSafeHeroData, hidden: Boolean, onOpen: () -> Unit) {
    val ink = PesaDesignTokens.waveOnHeader
    val pale = PesaDesignTokens.waveOnHeaderMuted
    val type = MaterialTheme.typography
    // Small text stops before the brightest part of the ribbons.
    val beside = Modifier.fillMaxWidth(if (LocalDensity.current.fontScale > 1.35f) 1f else 0.8f)
    Column(Modifier.fillMaxWidth().waveHeader(ribbons = true)) {
        Column(Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onOpen)
            .padding(horizontal = PesaDesignTokens.screenHorizontalPadding).padding(top = 14.dp, bottom = 20.dp)) {
            Text(stringResource(R.string.home_safe_title), color = pale, style = type.titleSmall)
            Text(when {
                data.moneyLeft == null -> stringResource(R.string.money_left_unknown)
                hidden -> MASK
                else -> data.moneyLeft
            }, color = ink, style = type.displayLarge)
            val payday = when (data.daysToPayday) {
                null -> stringResource(R.string.money_left_payday_unknown)
                0 -> stringResource(R.string.money_left_payday_today)
                1 -> stringResource(R.string.home_safe_one_day)
                else -> stringResource(R.string.home_safe_days, data.daysToPayday)
            }
            Text(data.perDay?.let { stringResource(R.string.home_per_day, if (hidden) MASK else it, payday) } ?: payday,
                beside.padding(top = 4.dp), color = pale, style = type.bodyMedium)
            listOfNotNull(
                data.shortfall?.let { stringResource(R.string.money_left_short, if (hidden) MASK else it) },
                if (data.partial) stringResource(if (data.partialShort) R.string.money_left_partial_short
                    else R.string.money_left_partial) else null,
                if (data.daysToPayday == null) stringResource(R.string.money_left_confirm_payday) else null
            ).forEach { Text(it, beside.padding(top = 6.dp), color = ink, style = type.bodySmall) }
        }
        WaveSheetEdge()
    }
}

/** The saying and its meaning that fit the moment: money short, payday close, or an ordinary day. */
internal fun homeSaying(data: HomeSafeHeroData): Pair<Int, Int> = when {
    data.shortfall != null || data.partialShort -> R.string.saying_hurry to R.string.saying_hurry_meaning
    data.daysToPayday in 1..3 -> R.string.saying_patience to R.string.saying_patience_meaning
    else -> R.string.saying_little to R.string.saying_little_meaning
}

/** A Swahili saying with its meaning under it. One per page, never beside a warning. */
@Composable
internal fun SwahiliSaying(saying: Int, meaning: Int, modifier: Modifier = Modifier) {
    Surface(modifier.fillMaxWidth(), shape = MaterialTheme.shapes.small, color = MaterialTheme.colorScheme.surfaceVariant) {
        Column(Modifier.padding(PesaDesignTokens.cardContentPadding)) {
            Text(stringResource(saying), color = MaterialTheme.colorScheme.primary,
                style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(stringResource(meaning), Modifier.padding(top = 2.dp), color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall)
        }
    }
}

/** The last seven days, day by day, then what is kept back from the money left. */
@Composable
internal fun HomeSpending(
    data: HomeSafeHeroData, days: List<HomeDay>?, daysFailed: Boolean, chosen: HomeDay?, hidden: Boolean,
    onDay: (HomeDay) -> Unit, onSetAside: (() -> Unit)?
) {
    val scheme = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    val week = days?.let(::homeWeekSpent)
    Column(Modifier.fillMaxWidth()) {
        HomeAmountRow(stringResource(R.string.home_week_spent), when {
            days == null && !daysFailed -> ""
            week == null -> stringResource(R.string.money_left_unknown)
            hidden -> MASK
            else -> KesMoneyFormat.amount(week)
        }, Modifier.fillMaxWidth())
        if (daysFailed) Text(stringResource(R.string.home_days_unavailable), color = scheme.onSurfaceVariant,
            style = type.bodyMedium)
        else HomeDayStrip(days, chosen, hidden, onDay)
        if (chosen != null) {
            val locale = LocalConfiguration.current.locales[0]
            HomeAmountRow(if (chosen.startMs == days?.lastOrNull()?.startMs) stringResource(R.string.home_day_today_spent)
                else stringResource(R.string.home_day_spent, homeDayName(chosen.startMs, locale)), when {
                chosen.spentMinor == null -> stringResource(R.string.money_left_unknown)
                hidden -> MASK
                else -> KesMoneyFormat.amount(chosen.spentMinor)
            }, Modifier.fillMaxWidth())
            if (!hidden && chosen.spentMinor != null && chosen.feesMinor > 0L) Text(
                stringResource(R.string.home_day_fees, KesMoneyFormat.amount(chosen.feesMinor)),
                color = scheme.onSurfaceVariant, style = type.bodySmall)
        }
        HorizontalDivider(Modifier.padding(top = 8.dp), color = scheme.outlineVariant)
        HomeAmountRow(stringResource(if (data.daysToPayday == null) R.string.money_left_bills_month else R.string.home_safe_bills),
            if (data.bills == null) stringResource(R.string.money_left_unknown) else if (hidden) MASK else data.bills,
            Modifier.fillMaxWidth())
        HomeAmountRow(stringResource(R.string.money_left_set_aside), if (hidden) MASK else data.setAside,
            if (onSetAside == null) Modifier.fillMaxWidth() else Modifier.fillMaxWidth().clickable(role = Role.Button,
                onClickLabel = stringResource(R.string.money_left_set_aside_change), onClick = onSetAside))
        val (saying, meaning) = homeSaying(data)
        SwahiliSaying(saying, meaning, Modifier.padding(top = PesaDesignTokens.compactGap))
    }
}

@Composable
private fun HomeAmountRow(label: String, value: String, modifier: Modifier) {
    Row(modifier.heightIn(min = PesaDesignTokens.minimumTouchTarget), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(PesaDesignTokens.sectionGap)) {
        Text(label, Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodyMedium)
        Text(value, color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold)
    }
}

private val barHeight = 88.dp

/** Slide back through two weeks and tap a day. It opens on today. */
@Composable
private fun HomeDayStrip(days: List<HomeDay>?, chosen: HomeDay?, hidden: Boolean, onDay: (HomeDay) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val scale = LocalDensity.current.fontScale.coerceAtLeast(1f)
    val dayWidth = PesaDesignTokens.minimumTouchTarget * scale
    if (days == null) {
        Spacer(Modifier.height(barHeight + dayWidth))
        return
    }
    val locale = LocalConfiguration.current.locales[0]
    val quiet = if (isWaveDark()) PesaDesignTokens.waveBarDark else PesaDesignTokens.waveBar
    val bars = remember(days, hidden) { homeDayBars(days.map { it.spentMinor }, hidden) }
    // A start past the end is pulled back to the end, so today is on screen first.
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState(Int.MAX_VALUE))) {
        days.forEachIndexed { index, day ->
            val selected = day.startMs == chosen?.startMs
            val name = homeDayName(day.startMs, locale)
            val description = when {
                day.spentMinor == null -> stringResource(R.string.home_day_unknown_desc, name)
                hidden -> stringResource(R.string.home_day_hidden_desc, name)
                else -> stringResource(R.string.home_day_desc, name, KesMoneyFormat.amount(day.spentMinor))
            }
            Column(Modifier.width(dayWidth)
                .selectable(selected, role = Role.Tab, onClick = { onDay(day) })
                .semantics { contentDescription = description }.padding(bottom = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally) {
                DayBar(bars[index], if (selected) scheme.primary else quiet)
                val text = if (selected) scheme.primary else scheme.onSurfaceVariant
                Text(homeDayName(day.startMs, locale, "EEE"), Modifier.padding(top = 6.dp), color = text, maxLines = 1,
                    style = MaterialTheme.typography.labelMedium)
                Text(homeDayName(day.startMs, locale, "d"), color = text, maxLines = 1,
                    style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            }
        }
    }
}

/** A day with spending always shows; a torn top says the day was bigger than the strip. */
@Composable
private fun DayBar(bar: HomeDayBar, color: Color) {
    Canvas(Modifier.fillMaxWidth().padding(horizontal = 6.dp).height(barHeight)) {
        // A day without spending keeps a thin line, so the strip has no holes.
        val top = size.height - (size.height * bar.share).coerceAtLeast(4.dp.toPx())
        if (bar.torn) drawPath(Path().apply {
            moveTo(0f, size.height)
            lineTo(0f, top)
            val teeth = 6
            for (i in 1..teeth) lineTo(size.width * i / teeth, if (i % 2 == 1) top + 8.dp.toPx() else top)
            lineTo(size.width, size.height)
            close()
        }, color)
        else drawRoundRect(color, Offset(0f, top), Size(size.width, size.height - top),
            CornerRadius(PesaDesignTokens.barRadius.toPx()))
    }
}

/** Lets one list item reach both screen edges past the list's [side] padding. */
internal fun Modifier.edgeToEdge(side: Dp): Modifier = layout { measurable, constraints ->
    val extra = side.roundToPx()
    val width = constraints.maxWidth + 2 * extra
    val placeable = measurable.measure(constraints.copy(minWidth = width, maxWidth = width))
    layout(constraints.maxWidth, placeable.height) { placeable.place(-extra, 0) }
}
