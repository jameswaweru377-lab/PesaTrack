package com.kedevjimmy.pesatrack.ui.screens

import android.content.Context
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import androidx.compose.ui.text.style.TextAlign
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
import com.kedevjimmy.pesatrack.ui.theme.PremiumVisualTokens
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

/** The kanga: what is left, spending day by day, what is kept back, and a saying. */
@Composable
internal fun HomeCloth(
    data: HomeSafeHeroData, days: List<HomeDay>?, daysFailed: Boolean, chosen: HomeDay?, hidden: Boolean,
    onDay: (HomeDay) -> Unit, onOpen: () -> Unit, onSetAside: (() -> Unit)?
) {
    val dark = MaterialTheme.colorScheme.background == PremiumVisualTokens.darkCanvas
    val cloth = if (dark) PesaDesignTokens.kangaClothDark else PesaDesignTokens.kangaCloth
    val sun = if (dark) PesaDesignTokens.kangaSunDark else PesaDesignTokens.kangaSun
    val ink = PesaDesignTokens.kangaOnCloth
    val type = MaterialTheme.typography
    val inset = Modifier.fillMaxWidth().padding(horizontal = 20.dp)
    val short = data.shortfall != null || data.partialShort
    Column(Modifier.fillMaxWidth().background(cloth)) {
        KangaBorder(sun, dark)
        Column(Modifier.clickable(role = Role.Button, onClick = onOpen).then(inset).padding(top = 14.dp, bottom = 6.dp)) {
            Text(stringResource(R.string.home_safe_title), color = ink, style = type.titleSmall)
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
            Text(data.perDay?.let { stringResource(R.string.home_cloth_per_day, if (hidden) MASK else it, payday) } ?: payday,
                color = ink, style = type.bodyMedium)
        }
        HomeDayStrip(days, chosen, hidden, sun, ink, onDay)
        val locale = LocalConfiguration.current.locales[0]
        Column(inset.padding(top = 8.dp, bottom = 6.dp)) {
            when {
                chosen != null -> {
                    Text(if (chosen.startMs == days?.lastOrNull()?.startMs) stringResource(R.string.home_day_today_spent)
                        else stringResource(R.string.home_day_spent, homeDayName(chosen.startMs, locale)),
                        color = ink, style = type.bodyMedium)
                    Text(when {
                        chosen.spentMinor == null -> stringResource(R.string.money_left_unknown)
                        hidden -> MASK
                        else -> KesMoneyFormat.amount(chosen.spentMinor)
                    }, color = ink, style = type.titleLarge, fontWeight = FontWeight.ExtraBold)
                    if (!hidden && chosen.spentMinor != null && chosen.feesMinor > 0L) Text(
                        stringResource(R.string.home_day_fees, KesMoneyFormat.amount(chosen.feesMinor)),
                        color = ink, style = type.bodySmall)
                }
                daysFailed -> Text(stringResource(R.string.home_days_unavailable), color = ink, style = type.bodyMedium)
            }
        }
        KeptBack(stringResource(if (data.daysToPayday == null) R.string.money_left_bills_month else R.string.home_safe_bills),
            if (data.bills == null) stringResource(R.string.money_left_unknown) else if (hidden) MASK else data.bills,
            ink, inset)
        KeptBack(stringResource(R.string.money_left_set_aside), if (hidden) MASK else data.setAside, ink,
            if (onSetAside == null) inset else Modifier.clickable(role = Role.Button,
                onClickLabel = stringResource(R.string.money_left_set_aside_change), onClick = onSetAside).then(inset))
        listOfNotNull(
            data.shortfall?.let { stringResource(R.string.money_left_short, if (hidden) MASK else it) },
            if (data.partial) stringResource(if (data.partialShort) R.string.money_left_partial_short
                else R.string.money_left_partial) else null,
            if (data.daysToPayday == null) stringResource(R.string.money_left_confirm_payday) else null
        ).forEach { Text(it, inset.padding(top = 6.dp), color = ink, style = type.bodySmall) }
        Column(inset.padding(vertical = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(stringResource(if (short) R.string.home_saying_short else R.string.home_saying_calm), color = sun,
                style = type.titleLarge, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
            Text(stringResource(if (short) R.string.home_saying_short_meaning else R.string.home_saying_calm_meaning),
                color = ink, style = type.bodySmall, textAlign = TextAlign.Center)
        }
        KangaBorder(sun, dark)
    }
}

@Composable
private fun KeptBack(label: String, value: String, ink: Color, modifier: Modifier) {
    Row(modifier.heightIn(min = PesaDesignTokens.minimumTouchTarget), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(PesaDesignTokens.sectionGap)) {
        Text(label, Modifier.weight(1f), color = ink, style = MaterialTheme.typography.bodyMedium)
        Text(value, color = ink, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
    }
}

private val barHeight = 88.dp

/** Slide back through two weeks and tap a day. It opens on today. */
@Composable
private fun HomeDayStrip(days: List<HomeDay>?, chosen: HomeDay?, hidden: Boolean, sun: Color, ink: Color,
    onDay: (HomeDay) -> Unit) {
    val scale = LocalDensity.current.fontScale.coerceAtLeast(1f)
    val dayWidth = PesaDesignTokens.minimumTouchTarget * scale
    if (days == null) {
        Spacer(Modifier.height(barHeight + dayWidth))
        return
    }
    val locale = LocalConfiguration.current.locales[0]
    val bars = remember(days, hidden) { homeDayBars(days.map { it.spentMinor }, hidden) }
    // A start past the end is pulled back to the end, so today is on screen first.
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState(Int.MAX_VALUE)).padding(horizontal = 12.dp)) {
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
                .semantics { contentDescription = description },
                horizontalAlignment = Alignment.CenterHorizontally) {
                DayBar(bars[index], if (selected) sun else ink.copy(alpha = 0.6f))
                Column(Modifier.padding(horizontal = 3.dp, vertical = 4.dp).fillMaxWidth()
                    .clip(RoundedCornerShape(PesaDesignTokens.chipRadius))
                    .background(if (selected) ink else Color.Transparent).padding(vertical = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    val text = if (selected) PesaDesignTokens.kangaInk else ink
                    Text(homeDayName(day.startMs, locale, "EEE"), color = text, maxLines = 1,
                        style = MaterialTheme.typography.labelMedium)
                    Text(homeDayName(day.startMs, locale, "d"), color = text, maxLines = 1,
                        style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

/** A day with spending always shows; a torn top says the day was bigger than the strip. */
@Composable
private fun DayBar(bar: HomeDayBar, color: Color) {
    Canvas(Modifier.fillMaxWidth().padding(horizontal = 5.dp).height(barHeight)) {
        if (bar.share > 0f) {
            val top = size.height - (size.height * bar.share).coerceAtLeast(4.dp.toPx())
            drawPath(Path().apply {
                moveTo(0f, size.height)
                lineTo(0f, top)
                if (bar.torn) {
                    val teeth = 6
                    for (i in 1..teeth) lineTo(size.width * i / teeth, if (i % 2 == 1) top + 8.dp.toPx() else top)
                } else lineTo(size.width, top)
                lineTo(size.width, size.height)
                close()
            }, color)
        }
        drawRect(color, topLeft = androidx.compose.ui.geometry.Offset(0f, size.height - 2.dp.toPx()))
    }
}

/** The pindo, a kanga's border. */
@Composable
internal fun KangaBorder(sun: Color, dark: Boolean) {
    val red = if (dark) PesaDesignTokens.kangaBorderDark else PesaDesignTokens.kangaBorder
    Canvas(Modifier.fillMaxWidth().height(14.dp)) {
        drawRect(red)
        val count = (size.width / 18.dp.toPx()).toInt().coerceAtLeast(1)
        val tooth = size.width / count
        drawPath(Path().apply {
            repeat(count) { i ->
                moveTo(tooth * i, size.height)
                lineTo(tooth * (i + 0.5f), 0f)
                lineTo(tooth * (i + 1), size.height)
                close()
            }
        }, sun)
    }
}

/** Lets one list item reach both screen edges past the list's [side] padding. */
internal fun Modifier.edgeToEdge(side: Dp): Modifier = layout { measurable, constraints ->
    val extra = side.roundToPx()
    val width = constraints.maxWidth + 2 * extra
    val placeable = measurable.measure(constraints.copy(minWidth = width, maxWidth = width))
    layout(constraints.maxWidth, placeable.height) { placeable.place(-extra, 0) }
}
