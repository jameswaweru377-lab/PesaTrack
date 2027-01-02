package com.kedevjimmy.pesatrack.ui.screens

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kedevjimmy.pesatrack.R
import com.kedevjimmy.pesatrack.data.local.BudgetSpendingProjection
import com.kedevjimmy.pesatrack.data.local.CanonicalStoreLock
import com.kedevjimmy.pesatrack.data.local.CategoryStore
import com.kedevjimmy.pesatrack.data.local.EverydayMoneyStore
import com.kedevjimmy.pesatrack.data.local.PersonalReceivableStore
import com.kedevjimmy.pesatrack.domain.model.ReviewState
import com.kedevjimmy.pesatrack.data.local.StoredTransaction
import com.kedevjimmy.pesatrack.domain.rules.LedgerClock
import com.kedevjimmy.pesatrack.data.local.TransactionStore
import com.kedevjimmy.pesatrack.data.local.isKeptFee
import com.kedevjimmy.pesatrack.domain.model.CheckedMoney
import com.kedevjimmy.pesatrack.domain.model.KesMoneyFormat
import com.kedevjimmy.pesatrack.domain.rules.MoneyLeft
import com.kedevjimmy.pesatrack.ui.theme.PesaDesignTokens
import com.kedevjimmy.pesatrack.ui.theme.isWaveDark

/** Groups named on Home before the rest are added together. */
private const val NAMED_GROUPS = 4

/** Rows on the card before the person asks for the rest. */
private const val SHORT_ROWS = 3

/** Payments in these groups still wait for the person to sort them. */
internal val UNSORTED_GROUPS = setOf("OTHER", "UNCATEGORIZED")

/** Where one month's money went. The rows, fees and [adjustmentMinor] always add up to [totalMinor]. */
internal data class HomeMonth(
    val totalMinor: Long, val groups: List<Pair<String, Long>>, val restMinor: Long,
    val unsortedMinor: Long, val feesMinor: Long, val adjustmentMinor: Long
)

/** [spending] is group id to amount after refunds. Null when the figures cannot be added up. */
internal fun homeMonth(
    spending: Map<String, Long>, label: (String) -> String, totalMinor: Long?, feesMinor: Long
): HomeMonth? {
    if (totalMinor == null) return null
    return try {
        val positive = spending.filterValues { it > 0L }
        val named = positive.filterKeys { it !in UNSORTED_GROUPS }.map { (id, amount) -> label(id) to amount }
            .sortedWith(compareByDescending<Pair<String, Long>> { it.second }.thenBy { it.first })
        val unsorted = CheckedMoney.sum(positive.filterKeys { it in UNSORTED_GROUPS }.values.asSequence())
        // One group left over is named rather than called "other".
        val shown = if (named.size <= NAMED_GROUPS + 1) named else named.take(NAMED_GROUPS)
        val rest = CheckedMoney.sum(named.drop(shown.size).asSequence().map { it.second })
        val listed = CheckedMoney.sum((shown.map { it.second } + listOf(rest, unsorted, feesMinor)).asSequence())
        HomeMonth(totalMinor, shown, rest, unsorted, feesMinor, CheckedMoney.subtract(totalMinor, listed))
    } catch (_: ArithmeticException) {
        null
    }
}

internal data class HomeWeek(val month: HomeMonth?, val previousMinor: Long?, val latest: List<StoredTransaction>)

/** How far back Home looks for the latest payments. */
private const val LATEST_DAYS = 90
private const val DAY_MS = 86_400_000L

/** What sits behind [days]: where it went, the seven days before, and the latest payments whatever the month. */
internal fun readHomeWeek(context: Context, days: List<HomeDay>, held: Set<Long>, nowMs: Long = System.currentTimeMillis()): HomeWeek {
    val previous = homeWeekSpent(readHomeDays(context, nowMs - HOME_DAYS * DAY_MS))
    return synchronized(CanonicalStoreLock.monitor) {
        val store = TransactionStore.get(context)
        val categories = CategoryStore.get(context)
        val shares = PersonalReceivableStore(context).linkedShares()
        val allocations = EverydayMoneyStore(context).allAllocations()
        val labels = categories.all().associate { it.id to it.label }
        val rows = days.flatMap { it.rows }
        val fees = CheckedMoney.orNull { CheckedMoney.sum(days.asSequence().map { it.feesMinor }) }
        val month = fees?.let {
            homeMonth(
                BudgetSpendingProjection.calculate(
                    rows.map { it.copy(feeMinor = 0L) },
                    store::trustedRefundOriginal,
                    categories::canonicalId,
                    receivableLent = { shares[it]?.lentMinor ?: 0L },
                    allocations = { allocations[it].orEmpty() }
                ),
                { id -> labels[id] ?: id.replace('_', ' ') },
                homeWeekSpent(days),
                it
            )
        }
        val starts = homeDayStarts(nowMs)
        val latest = store.activitySnapshotBetween(starts.last() - LATEST_DAYS * DAY_MS, starts.last(), nowMs,
            LedgerClock.zone, performMaintenance = false).trustedTransactions
            .filter { it.reviewState != ReviewState.EXCLUDED.name && it.id !in held && !it.isKeptFee }
            .sortedByDescending { it.occurredAtEpochMs }.take(3)
        HomeWeek(month, previous, latest)
    }
}

/** The last seven days: the total, a bar a day, and where it went. */
@Composable
internal fun HomeWeekCard(days: List<HomeDay>?, week: HomeWeek?, hidden: Boolean, onReports: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    var all by rememberSaveable { mutableStateOf(false) }
    val total = days?.let(::homeWeekSpent)
    Column {
    PlanPageHeading(stringResource(R.string.home_week_title)) { TextButton(onReports) { Text(stringResource(R.string.home_action_insights)) } }
    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(PesaDesignTokens.cardRadius), color = scheme.surfaceVariant) {
    Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
        if (hidden) {
            Text(stringResource(R.string.phase2_amounts_hidden), color = scheme.onSurfaceVariant, style = type.bodyMedium)
            return@Column
        }
        Text(total?.let(KesMoneyFormat::amount) ?: stringResource(R.string.money_left_unknown), color = scheme.onSurface,
            style = type.headlineSmall, fontWeight = FontWeight.ExtraBold)
        val before = week?.previousMinor
        if (total != null && before != null && before > 0L) {
            val change = CheckedMoney.orNull { CheckedMoney.subtract(total, before) }
            if (change != null) Text(when {
                change == 0L -> stringResource(R.string.home_week_same)
                change < 0L -> stringResource(R.string.home_week_less, KesMoneyFormat.amount(CheckedMoney.negate(change)))
                else -> stringResource(R.string.home_week_more, KesMoneyFormat.amount(change))
            }, color = scheme.onSurfaceVariant, style = type.bodySmall)
        }
        if (total == 0L) Text(stringResource(R.string.home_week_nothing), color = scheme.onSurfaceVariant, style = type.bodyMedium)
        else if (days != null) DayBars(days)
        val month = week?.month
        if (month == null || month.totalMinor != total || total == 0L) return@Column
        val colors = listOf(scheme.primary) + (if (isWaveDark()) PesaDesignTokens.wavePartsDark else PesaDesignTokens.waveParts) +
            PesaDesignTokens.homeFifthPart
        val groups = month.groups.mapIndexed { index, (name, amount) -> Triple(name, amount, colors[index % colors.size]) }
        val other = listOfNotNull(Triple(stringResource(R.string.phase2_other_categories), month.restMinor, PesaDesignTokens.homeFifthPart)
            .takeIf { month.restMinor > 0L })
        val unsorted = listOfNotNull(Triple(stringResource(R.string.home_not_sorted), month.unsortedMinor, scheme.onSurfaceVariant)
            .takeIf { month.unsortedMinor > 0L })
        val parts = groups + other + unsorted
        if (parts.isNotEmpty()) MonthBar(parts.map { it.second to it.third })
        Column(Modifier.padding(top = 8.dp)) {
            val short = groups.take(SHORT_ROWS) + unsorted
            val more = parts.size > short.size || month.feesMinor != 0L || month.adjustmentMinor != 0L
            (if (all) parts else short).forEach { (name, amount, color) -> MonthRow(name, KesMoneyFormat.number(amount), color) }
            if (all && month.feesMinor != 0L) MonthRow(stringResource(R.string.home_fees), KesMoneyFormat.number(month.feesMinor), null)
            if (all && month.adjustmentMinor != 0L) MonthRow(stringResource(R.string.home_month_adjustment),
                KesMoneyFormat.number(month.adjustmentMinor), null)
            if (more) TextButton({ all = !all }, Modifier.heightIn(min = PesaDesignTokens.minimumTouchTarget)) {
                Text(stringResource(if (all) R.string.home_month_less else R.string.home_month_all))
            }
        }
    }
    }
    }
}

/** One bar a day, ending today. Each is read out with its amount. */
@Composable
private fun DayBars(days: List<HomeDay>) {
    val scheme = MaterialTheme.colorScheme
    val locale = LocalConfiguration.current.locales[0]
    val most = days.maxOfOrNull { it.spentMinor ?: 0L }?.coerceAtLeast(1L) ?: return
    Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.Bottom) {
        days.forEachIndexed { index, day ->
            val today = index == days.lastIndex
            val spoken = homeDayName(day.startMs, locale) + ", " +
                (day.spentMinor?.let(KesMoneyFormat::amount) ?: stringResource(R.string.money_left_unknown))
            Column(Modifier.weight(1f).clearAndSetSemantics { contentDescription = spoken },
                horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.fillMaxWidth().height((4 + ((day.spentMinor ?: 0L).toDouble() / most * 72).toInt()).dp)
                    .clip(MaterialTheme.shapes.small)
                    .background(if (today) scheme.primary else if (isWaveDark()) PesaDesignTokens.waveBarDark else PesaDesignTokens.waveBar))
                Text(if (today) stringResource(R.string.home_bar_today) else homeDayName(day.startMs, locale, "EEE").take(1), color = if (today) scheme.primary else scheme.onSurfaceVariant,
                    style = MaterialTheme.typography.labelSmall, fontWeight = if (today) FontWeight.Bold else null, maxLines = 1)
            }
        }
    }
}

/** Decoration: every amount is written under it. */
@Composable
internal fun MonthBar(parts: List<Pair<Long, Color>>) {
    val total = parts.sumOf { it.first.toDouble() }
    Row(Modifier.fillMaxWidth().height(12.dp).clip(MaterialTheme.shapes.medium), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        parts.forEach { (amount, color) ->
            Box(Modifier.weight((amount / total).toFloat().coerceAtLeast(.015f)).fillMaxHeight().background(color))
        }
    }
}

@Composable
private fun MonthRow(name: String, amount: String, color: Color?) =
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp).semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        val ink = if (color == null) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface
        Box(Modifier.size(12.dp).background(color ?: Color.Transparent, MaterialTheme.shapes.extraSmall))
        Text(name, Modifier.weight(1f), ink, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
        Text(amount, color = ink, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
    }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun HomeSheet(title: String, onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) = ModalBottomSheet(
    onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
    Column(Modifier.fillMaxWidth().navigationBarsPadding().verticalScroll(rememberScrollState())
        .padding(horizontal = PesaDesignTokens.screenHorizontalPadding).padding(bottom = 16.dp)) {
        Text(title, Modifier.padding(bottom = 8.dp).semantics { heading() }, MaterialTheme.colorScheme.onSurface,
            style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        content()
    }
}

/** How the money left was worked out. The rows are the same figures the hero uses. */
@Composable
internal fun HomeMoneyLeftSheet(
    money: MoneyLeft, hidden: Boolean, onSetAside: (() -> Unit)?, onAccounts: () -> Unit, onDismiss: () -> Unit
) = HomeSheet(stringResource(R.string.home_how), onDismiss) {
    val unknown = stringResource(R.string.money_left_unknown)
    val shown = { minor: Long?, minus: Boolean ->
        if (minor == null) unknown else if (hidden) HOME_MASK else KesMoneyFormat.amount(if (minus) CheckedMoney.negate(minor) else minor)
    }
    HomeAmountRow(stringResource(R.string.money_left_everyday), shown(money.everydayMinor, false))
    HomeAmountRow(stringResource(if (money.payday == null) R.string.money_left_bills_month else R.string.home_safe_bills), shown(money.billsMinor, true))
    HomeAmountRow(stringResource(R.string.money_left_set_aside), shown(money.setAsideMinor, true))
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    val short = money.statedShortfallMinor
    // With a balance missing the exact gap is not known, so it is said in words instead.
    if (!money.partialShort) HomeAmountRow(stringResource(if (short != null) R.string.home_short_by else R.string.home_safe_title),
        shown(short ?: money.leftMinor, false))
    if (money.partial || money.everydayMinor == null) Text(
        stringResource(if (money.partialShort) R.string.money_left_partial_short else R.string.money_left_partial),
        color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
    if (onSetAside != null) TextButton(onSetAside, Modifier.heightIn(min = PesaDesignTokens.minimumTouchTarget)) {
        Text(stringResource(R.string.money_left_set_aside_change))
    }
    TextButton(onAccounts, Modifier.heightIn(min = PesaDesignTokens.minimumTouchTarget)) { Text(stringResource(R.string.home_see_accounts)) }
}

@Composable
private fun HomeAmountRow(label: String, value: String) =
    Row(Modifier.fillMaxWidth().heightIn(min = PesaDesignTokens.minimumTouchTarget).semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PesaDesignTokens.sectionGap)) {
        Text(label, Modifier.weight(1f), MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
        Text(value, color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
    }
