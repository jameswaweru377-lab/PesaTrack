package com.kedevjimmy.pesatrack.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kedevjimmy.pesatrack.R
import com.kedevjimmy.pesatrack.data.local.BalanceCheckRecord
import com.kedevjimmy.pesatrack.data.local.EverydayMoneyStore
import com.kedevjimmy.pesatrack.domain.model.AccountType
import com.kedevjimmy.pesatrack.domain.model.CheckedMoney
import com.kedevjimmy.pesatrack.domain.model.KesMoneyFormat
import com.kedevjimmy.pesatrack.domain.model.KesMoneyInput
import com.kedevjimmy.pesatrack.domain.model.MoneyAccount
import com.kedevjimmy.pesatrack.domain.model.UserFacingError
import com.kedevjimmy.pesatrack.ui.theme.NightAmberText
import com.kedevjimmy.pesatrack.ui.theme.PesaDesignTokens
import com.kedevjimmy.pesatrack.ui.theme.ProfileVisualColors
import com.kedevjimmy.pesatrack.ui.theme.isWaveDark
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal const val CHECK_FRESH_DAYS = 30L
private const val PAST_CHECKS_SHOWN = 3

internal enum class CheckAge { NEVER, FRESH, OLD }

internal fun checkAge(atMs: Long?, nowMs: Long): CheckAge = when {
    atMs == null -> CheckAge.NEVER
    planDay(nowMs) - planDay(atMs) <= CHECK_FRESH_DAYS -> CheckAge.FRESH
    else -> CheckAge.OLD
}

/** "3 December", with the year once the same date could be two different years. */
@Composable
internal fun checkDate(atMs: Long, nowMs: Long): String =
    planDate(atMs, if (planDay(nowMs) - planDay(atMs) > 300L) "d MMMM yyyy" else "d MMMM")

internal data class CheckLine(val text: String, val icon: ImageVector?, val color: Color)

@Composable
internal fun checkLine(atMs: Long?): CheckLine {
    val now = System.currentTimeMillis()
    val text = if (atMs == null) stringResource(R.string.chk_never) else when (planDay(now) - planDay(atMs)) {
        0L -> stringResource(R.string.chk_today)
        1L -> stringResource(R.string.chk_yesterday)
        else -> stringResource(R.string.chk_on, checkDate(atMs, now))
    }
    return when (checkAge(atMs, now)) {
        CheckAge.NEVER -> CheckLine(text, null, MaterialTheme.colorScheme.onSurfaceVariant)
        CheckAge.FRESH -> CheckLine(text, Icons.Rounded.Check, planGood())
        CheckAge.OLD -> CheckLine(text, Icons.Rounded.CalendarToday, attentionText())
    }
}

@Composable
private fun attentionText(): Color = if (isWaveDark()) NightAmberText else ProfileVisualColors.orange

/** The line under the balance on the account's own page. */
@Composable
internal fun checkedHeadLine(atMs: Long?): String {
    val now = System.currentTimeMillis()
    return when {
        atMs == null -> stringResource(R.string.chk_never)
        planDay(now) == planDay(atMs) -> stringResource(R.string.chk_today_at, planDate(atMs, "h:mm a").lowercase())
        else -> stringResource(R.string.chk_last, checkDate(atMs, now))
    }
}

/** Who shows the balance: "your bank", "M-Pesa", or nobody for cash. */
@Composable
private fun shower(account: MoneyAccount): String? = when (account.type) {
    AccountType.CASH -> null
    AccountType.BANK -> stringResource(R.string.chk_your_bank)
    else -> shortAccountName(account.name)
}

@Composable
private fun CheckCard(content: @Composable ColumnScope.() -> Unit) = Surface(Modifier.fillMaxWidth(),
    shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceVariant) {
    Column(Modifier.padding(PesaDesignTokens.cardContentPadding), Arrangement.spacedBy(PesaDesignTokens.sectionGap), content = content)
}

@Composable
private fun CheckWords(title: String, line: String) = Column {
    Text(title, Modifier.semantics { heading() }, MaterialTheme.colorScheme.onSurface,
        style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
    Text(line, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
}

/**
 * Asks whether the real balance is the same, once a day at most. [shownMinor] is the figure on the page, null when none is known.
 * Nothing can be confirmed while amounts are hidden, because the person could not see what they are agreeing to.
 */
@Composable
internal fun BalanceQuestion(account: MoneyAccount, shownMinor: Long?, last: BalanceCheckRecord?, hidden: Boolean,
    onShow: () -> Unit, onWrong: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val who = shower(account)
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    if (last != null && planDay(last.atMs) == planDay(System.currentTimeMillis())) return CheckCard {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PesaDesignTokens.sectionGap)) {
            Box(Modifier.size(PesaDesignTokens.iconBubble).background(planGood(), CircleShape), Alignment.Center) {
                Icon(Icons.Rounded.Check, null, tint = MaterialTheme.colorScheme.background)
            }
            val amount = shownMoney(last.balanceMinor, hidden)
            CheckWords(stringResource(R.string.chk_today), if (who == null) stringResource(R.string.chk_said_cash, amount)
                else stringResource(R.string.chk_said, who, amount))
        }
    }
    CheckCard {
        val where = when {
            who == null -> stringResource(R.string.chk_look_cash)
            account.type == AccountType.BANK -> stringResource(R.string.chk_look_bank)
            else -> stringResource(R.string.chk_look, who)
        }
        when {
            shownMinor == null -> {
                CheckWords(askWhat(who), stringResource(R.string.chk_not_known))
                QuietButton(stringResource(R.string.acc_add_balance), Modifier.fillMaxWidth(), onClick = onWrong)
            }
            hidden -> {
                CheckWords(stringResource(R.string.chk_hidden), stringResource(R.string.chk_hidden_line))
                QuietButton(stringResource(R.string.plan_show_amounts), Modifier.fillMaxWidth(), onClick = onShow)
            }
            else -> {
                val amount = KesMoneyFormat.number(shownMinor)
                CheckWords(if (who == null) stringResource(R.string.chk_ask_cash, amount) else stringResource(R.string.chk_ask, who, amount), where)
                TwoButtons({ QuietButton(stringResource(R.string.chk_no), it, !busy, onWrong) }) {
                    Button({
                        busy = true
                        error = null
                        scope.launch {
                            error = saveCheck(context, account.id, shownMinor, shownMinor)
                            busy = false
                        }
                    }, it.heightIn(min = PesaDesignTokens.minimumTouchTarget), !busy, MaterialTheme.shapes.medium) {
                        Text(stringResource(if (who == null) R.string.chk_yes_cash else R.string.chk_yes), fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
        ToolError(error)
    }
}

@Composable
private fun askWhat(who: String?) = if (who == null) stringResource(R.string.chk_what_cash) else stringResource(R.string.chk_what, who)

@Composable
private fun TwoButtons(first: @Composable (Modifier) -> Unit, second: @Composable (Modifier) -> Unit) =
    if (planLargeText()) Column(verticalArrangement = Arrangement.spacedBy(PesaDesignTokens.compactGap)) {
        second(Modifier.fillMaxWidth()); first(Modifier.fillMaxWidth())
    } else Row(horizontalArrangement = Arrangement.spacedBy(PesaDesignTokens.sectionGap)) { first(Modifier.weight(1f)); second(Modifier.weight(1f)) }

/** Null when saved, otherwise what to tell the person. */
private suspend fun saveCheck(context: android.content.Context, accountId: String, balanceMinor: Long, expectedMinor: Long?): String? = try {
    withContext(Dispatchers.IO) { EverydayMoneyStore(context).saveObservedBalance(accountId, balanceMinor, expectedMinor) }
    null
} catch (cancelled: CancellationException) {
    throw cancelled
} catch (failure: Exception) {
    UserFacingError.message(failure, context.getString(R.string.chk_failed))
}

/** Money the last check could not account for. It is never recorded unless the person adds it. */
@Composable
internal fun UnexplainedMoney(last: BalanceCheckRecord?, hidden: Boolean, onAdd: () -> Unit) {
    val missing = last?.missingMinor ?: return
    Surface(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceVariant) {
        FlowRow(Modifier.padding(horizontal = PesaDesignTokens.cardContentPadding, vertical = PesaDesignTokens.compactGap),
            horizontalArrangement = Arrangement.SpaceBetween, itemVerticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.chk_unexplained, shownMoney(missing, hidden)), color = MaterialTheme.colorScheme.onSurface,
                    style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Text(stringResource(R.string.chk_unexplained_line), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
            }
            TextButton(onAdd, Modifier.heightIn(min = PesaDesignTokens.minimumTouchTarget)) {
                Text(stringResource(R.string.chk_add_it), fontWeight = FontWeight.Bold)
            }
        }
    }
}

/** What the bank was short of, or null when nothing is missing. */
internal val BalanceCheckRecord.missingMinor: Long?
    get() = differenceMinor?.takeIf { it < 0L }?.let { CheckedMoney.orNull { CheckedMoney.negate(it) } }

@Composable
internal fun PastChecks(checks: List<BalanceCheckRecord>, hidden: Boolean) {
    var all by rememberSaveable { mutableStateOf(false) }
    val shown = if (all) checks else checks.take(PAST_CHECKS_SHOWN)
    val now = System.currentTimeMillis()
    val scheme = MaterialTheme.colorScheme
    Column {
        PlanPageHeading(stringResource(R.string.chk_past)) {
            if (checks.size > PAST_CHECKS_SHOWN) TextButton({ all = !all }) {
                Text(stringResource(if (all) R.string.acc_see_less else R.string.acc_see_all), fontWeight = FontWeight.Bold)
            }
        }
        Surface(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large, color = scheme.surfaceVariant) {
            Column(Modifier.padding(horizontal = PesaDesignTokens.cardContentPadding)) {
                shown.forEachIndexed { index, check ->
                    Row(Modifier.fillMaxWidth().padding(vertical = PesaDesignTokens.sectionGap).semantics(mergeDescendants = true) {},
                        Arrangement.spacedBy(PesaDesignTokens.sectionGap), Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(if (planDay(check.atMs) == planDay(now)) stringResource(R.string.chk_day_today) else checkDate(check.atMs, now),
                                color = scheme.onSurface, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            Text(differenceLine(check.differenceMinor, hidden, past = true), color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                        }
                        Text(shownMoney(check.balanceMinor, hidden), color = scheme.onSurface, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    }
                    if (index != shown.lastIndex) HorizontalDivider(color = scheme.outlineVariant)
                }
            }
        }
    }
}

@Composable
private fun differenceLine(difference: Long?, hidden: Boolean, past: Boolean): String {
    val amount = difference?.let { CheckedMoney.orNull { if (it < 0L) CheckedMoney.negate(it) else it } }
    return when {
        amount == null -> stringResource(R.string.chk_first)
        amount == 0L -> stringResource(if (past) R.string.chk_right else R.string.chk_same)
        difference < 0L -> stringResource(if (past) R.string.chk_less_had else R.string.chk_less, shownMoney(amount, hidden))
        else -> stringResource(if (past) R.string.chk_more_had else R.string.chk_more, shownMoney(amount, hidden))
    }
}

/** Takes the real balance, and says the difference before anything is saved. [expectedMinor] is the balance the store will compare with. */
@Composable
internal fun RealBalanceSheet(account: MoneyAccount, shownMinor: Long?, expectedMinor: Long?, hidden: Boolean, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val scheme = MaterialTheme.colorScheme
    var typed by rememberSaveable { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val value = KesMoneyInput.parseSigned(typed)
    HomeSheet(askWhat(shower(account)), { if (!busy) onDismiss() }) {
        Column(verticalArrangement = Arrangement.spacedBy(PesaDesignTokens.sectionGap)) {
            Text(if (shownMinor == null) stringResource(R.string.chk_not_known) else stringResource(R.string.chk_has, shownMoney(shownMinor, hidden)),
                color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
            MoneyAmount(typed, stringResource(R.string.chk_field), !busy) { typed = it; error = null }
            val difference = if (value == null || shownMinor == null) null else CheckedMoney.orNull { CheckedMoney.subtract(value, shownMinor) }
            if (difference != null) Surface(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large, color = scheme.surfaceVariant) {
                Row(Modifier.padding(PesaDesignTokens.cardContentPadding), Arrangement.spacedBy(PesaDesignTokens.sectionGap)) {
                    if (difference == 0L) Icon(Icons.Rounded.Check, null, tint = planGood())
                    else Icon(Icons.Rounded.WarningAmber, null, tint = attentionText())
                    Column {
                        Text(differenceLine(difference, hidden, past = false), color = scheme.onSurface,
                            style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        if (difference != 0L) Text(stringResource(if (difference < 0L) R.string.chk_less_line else R.string.chk_more_line),
                            color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
            ToolError(error)
            TwoButtons({ SoftButton(stringResource(R.string.acc_cancel), it, !busy, onDismiss) }) {
                Button({
                    if (value == null) error = KesMoneyInput.FORMAT_MESSAGE else {
                        busy = true
                        scope.launch {
                            error = saveCheck(context, account.id, value, expectedMinor)
                            busy = false
                            if (error == null) onDismiss()
                        }
                    }
                }, it.heightIn(min = 52.dp), !busy, MaterialTheme.shapes.medium) { Text(stringResource(R.string.chk_save), fontWeight = FontWeight.Bold) }
            }
        }
    }
}
