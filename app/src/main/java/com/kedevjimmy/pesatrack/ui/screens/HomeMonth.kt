package com.kedevjimmy.pesatrack.ui.screens

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ExpandMore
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kedevjimmy.pesatrack.R
import com.kedevjimmy.pesatrack.data.local.ActivityLedgerSnapshot
import com.kedevjimmy.pesatrack.data.local.BudgetSpendingProjection
import com.kedevjimmy.pesatrack.data.local.CanonicalStoreLock
import com.kedevjimmy.pesatrack.data.local.CategoryStore
import com.kedevjimmy.pesatrack.data.local.EverydayMoneyStore
import com.kedevjimmy.pesatrack.data.local.PersonalReceivableStore
import com.kedevjimmy.pesatrack.data.local.TransactionStore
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

internal fun readHomeMonth(context: Context, snapshot: ActivityLedgerSnapshot): HomeMonth? =
    synchronized(CanonicalStoreLock.monitor) {
        val store = TransactionStore.get(context)
        val categories = CategoryStore.get(context)
        val shares = PersonalReceivableStore(context).linkedShares()
        val allocations = EverydayMoneyStore(context).allAllocations()
        val labels = categories.all().associate { it.id to it.label }
        homeMonth(
            BudgetSpendingProjection.calculate(
                snapshot.trustedTransactions.map { it.copy(feeMinor = 0L) },
                store::trustedRefundOriginal,
                categories::canonicalId,
                receivableLent = { shares[it]?.lentMinor ?: 0L },
                allocations = { allocations[it].orEmpty() }
            ),
            { id -> labels[id] ?: id.replace('_', ' ') },
            RecordedOutflowPolicy.available(snapshot.summary.spentMinor, snapshot.summary.feesMinor),
            snapshot.summary.feesMinor
        )
    }

/** "Where December went": the total, one bar, and a row for each part. The title changes the month. */
@Composable
internal fun HomeMonthSection(monthName: String, totalMinor: Long?, month: HomeMonth?, hidden: Boolean, onMonth: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    var all by rememberSaveable(monthName) { mutableStateOf(false) }
    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(PesaDesignTokens.cardRadius), color = scheme.surfaceVariant) {
    Column(Modifier.padding(horizontal = 14.dp, vertical = 6.dp)) {
        PlanPageHeadingRow(stringResource(R.string.home_month_where, monthName), onMonth) {
            Text(when {
                totalMinor == null -> stringResource(R.string.money_left_unknown)
                hidden -> HOME_MASK
                else -> KesMoneyFormat.amount(totalMinor)
            }, color = scheme.primary, style = type.titleSmall, fontWeight = FontWeight.Bold)
        }
        if (hidden) {
            Text(stringResource(R.string.phase2_amounts_hidden), color = scheme.onSurfaceVariant, style = type.bodyMedium)
            return@Column
        }
        if (totalMinor == 0L && month != null && month.groups.isEmpty()) Text(stringResource(R.string.home_month_nothing),
            color = scheme.onSurfaceVariant, style = type.bodyMedium)
        if (month == null || month.totalMinor != totalMinor) return@Column
        val colors = listOf(scheme.primary) + (if (isWaveDark()) PesaDesignTokens.wavePartsDark else PesaDesignTokens.waveParts) +
            PesaDesignTokens.homeFifthPart
        val parts = month.groups.mapIndexed { index, (name, amount) -> Triple(name, amount, colors[index % colors.size]) } +
            listOfNotNull(
                Triple(stringResource(R.string.phase2_other_categories), month.restMinor, PesaDesignTokens.homeFifthPart).takeIf { month.restMinor > 0L },
                Triple(stringResource(R.string.home_not_sorted), month.unsortedMinor, scheme.onSurfaceVariant).takeIf { month.unsortedMinor > 0L })
        if (parts.isNotEmpty()) MonthBar(parts.map { it.second to it.third })
        Column(Modifier.padding(top = 8.dp)) {
            val more = parts.size > SHORT_ROWS || month.feesMinor != 0L || month.adjustmentMinor != 0L
            (if (all) parts else parts.take(SHORT_ROWS)).forEach { (name, amount, color) -> MonthRow(name, KesMoneyFormat.number(amount), color) }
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

/** Decoration: every amount is written under it. */
@Composable
private fun MonthBar(parts: List<Pair<Long, Color>>) {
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

/** A section title that opens a choice. What sits beside it moves under it when the text is large. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PlanPageHeadingRow(title: String, onOpen: () -> Unit, beside: @Composable () -> Unit) =
    FlowRow(Modifier.fillMaxWidth().clickable(role = Role.Button, onClickLabel = stringResource(R.string.home_change_month), onClick = onOpen)
        .heightIn(min = PesaDesignTokens.minimumTouchTarget), horizontalArrangement = Arrangement.SpaceBetween,
        itemVerticalAlignment = Alignment.CenterVertically) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, Modifier.weight(1f, fill = false).semantics { heading() }, MaterialTheme.colorScheme.onSurface,
                style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Icon(Icons.Rounded.ExpandMore, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        beside()
    }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HomeSheet(title: String, onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) = ModalBottomSheet(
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
    HomeAmountRow(stringResource(if (money.daysToPayday == null) R.string.money_left_bills_month else R.string.home_safe_bills), shown(money.billsMinor, true))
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

/** One jar's payments. */
@Composable
internal fun HomeDaySheet(day: HomeDay, hidden: Boolean, onOpen: (Long) -> Unit, onDismiss: () -> Unit) =
    HomeSheet(homeDayName(day.startMs, LocalConfiguration.current.locales[0], "EEEE d MMMM"), onDismiss) {
        val quiet = MaterialTheme.colorScheme.onSurfaceVariant
        val small = MaterialTheme.typography.bodySmall
        HomeAmountRow(stringResource(R.string.home_spent), when {
            day.spentMinor == null -> stringResource(R.string.money_left_unknown)
            hidden -> HOME_MASK
            else -> KesMoneyFormat.amount(day.spentMinor)
        })
        if (!hidden && day.spentMinor != null && day.feesMinor > 0L)
            Text(stringResource(R.string.home_day_fees, KesMoneyFormat.amount(day.feesMinor)), color = quiet, style = small)
        if (day.rows.isEmpty()) Text(stringResource(R.string.home_day_none), color = quiet, style = MaterialTheme.typography.bodyMedium)
        else HomePayments(day.rows, onOpen, hidden)
        if (day.rows.isNotEmpty() && !day.allCounted) Text(stringResource(R.string.home_day_uncounted), Modifier.padding(top = 8.dp), quiet, style = small)
    }

@Composable
private fun HomeAmountRow(label: String, value: String) =
    Row(Modifier.fillMaxWidth().heightIn(min = PesaDesignTokens.minimumTouchTarget).semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PesaDesignTokens.sectionGap)) {
        Text(label, Modifier.weight(1f), MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
        Text(value, color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
    }
