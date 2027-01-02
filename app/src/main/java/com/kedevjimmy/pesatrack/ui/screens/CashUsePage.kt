package com.kedevjimmy.pesatrack.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.kedevjimmy.pesatrack.R
import com.kedevjimmy.pesatrack.data.local.AccountStore
import com.kedevjimmy.pesatrack.data.local.CashUseStore
import com.kedevjimmy.pesatrack.data.local.EverydayMoneyStore
import com.kedevjimmy.pesatrack.data.local.StoredTransaction
import com.kedevjimmy.pesatrack.data.local.WithdrawnCash
import com.kedevjimmy.pesatrack.domain.model.CheckedMoney
import com.kedevjimmy.pesatrack.domain.model.KesMoneyFormat
import com.kedevjimmy.pesatrack.domain.model.KesMoneyInput
import com.kedevjimmy.pesatrack.domain.model.TransactionCategory
import com.kedevjimmy.pesatrack.domain.model.UserFacingError
import com.kedevjimmy.pesatrack.ui.theme.PesaDesignTokens
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

/** What the cash from one withdrawal paid for, and how much is still cash. */
@Composable
internal fun WithdrawnCashCard(cash: WithdrawnCash, groups: List<Pair<String, String>>, onAdd: (String?) -> Unit, onUse: (Long) -> Unit) =
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        val left = KesMoneyFormat.amount(cash.leftMinor)
        SoftCard {
            Column(Modifier.weight(1f), Arrangement.spacedBy(8.dp)) {
                Column {
                    Text(if (cash.leftMinor > 0L) stringResource(R.string.cash_left, left) else stringResource(R.string.cash_all_used),
                        color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Text(if (cash.uses.isEmpty()) stringResource(R.string.cash_left_line) else stringResource(R.string.cash_used, KesMoneyFormat.amount(cash.usedMinor)),
                        color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                }
                if (cash.uses.isNotEmpty()) MonthBar(listOf(cash.usedMinor to MaterialTheme.colorScheme.primary,
                    cash.leftMinor to MaterialTheme.colorScheme.outlineVariant).filter { it.first > 0L })
            }
        }
        if (cash.uses.isEmpty()) CashGroups(groups, null, true) { onAdd(it) }
        else {
            PaymentBox {
                cash.uses.forEach { use ->
                    val group = groups.firstOrNull { it.first == use.category }?.second ?: use.category
                    val name = use.counterparty?.takeIf(String::isNotBlank) ?: group
                    CashRow(name, listOfNotNull(group.takeIf { it != name }, planDate(use.occurredAtEpochMs, "d MMM")).joinToString(" · "),
                        KesMoneyFormat.amount(use.amountMinor), Modifier.clickable(role = Role.Button) { onUse(use.id) }) { CategoryMark(categoryIconVisual(group)) }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }
                CashRow(stringResource(R.string.cash_still), "", left, Modifier.semantics(mergeDescendants = true) {})
            }
            if (cash.leftMinor > 0L) Button({ onAdd(null) }, Modifier.fillMaxWidth().heightIn(min = 52.dp), shape = MaterialTheme.shapes.medium) {
                Text(stringResource(R.string.cash_add), fontWeight = FontWeight.Bold)
            }
        }
    }

/** Large text puts the amount under the name, so neither is squeezed. */
@Composable
private fun CashRow(name: String, line: String, amount: String, modifier: Modifier, mark: (@Composable () -> Unit)? = null) =
    Row(modifier.fillMaxWidth().heightIn(min = PesaDesignTokens.bottomBarHeight).padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PesaDesignTokens.sectionGap)) {
        val below = planLargeText()
        val money = @Composable { Text(amount, color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold) }
        mark?.invoke()
        Column(Modifier.weight(1f)) {
            Text(name, color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            if (line.isNotEmpty()) Text(line, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
            if (below) money()
        }
        if (!below) money()
    }

/** The likeliest groups, with the rest behind More. */
@Composable
private fun CashGroups(groups: List<Pair<String, String>>, chosen: String?, enabled: Boolean, onChoose: (String) -> Unit) {
    var all by remember { mutableStateOf(false) }
    // Airtime is rarely bought with cash, so shopping takes its place.
    val short = spendingTileIds(null, groups.map { it.first } - TransactionCategory.PHONE_AND_DATA.name).mapNotNull { id -> groups.firstOrNull { it.first == id } }
    PlanPageHeading(stringResource(R.string.cash_question))
    CashTiles(short, chosen, enabled, { all = true }, onChoose)
    if (all) HomeSheet(stringResource(R.string.cash_question), { all = false }) { CashTiles(groups, chosen, enabled, null) { all = false; onChoose(it) } }
}

@Composable
private fun CashTiles(groups: List<Pair<String, String>>, chosen: String?, enabled: Boolean, onMore: (() -> Unit)?, onChoose: (String) -> Unit) =
    ReviewTileGrid(groups.size + if (onMore == null) 0 else 1, if (planLargeText()) 2 else 3) { index, tile ->
        val group = groups.getOrNull(index)
        if (group != null) GroupTile(group.second, categoryIconVisual(group.second).icon, categoryTint(group.second), group.first == chosen, enabled, tile, 68.dp) { onChoose(group.first) }
        else onMore?.let { GroupTile(stringResource(R.string.det_more), Icons.Rounded.Add, MaterialTheme.colorScheme.primary, false, enabled, tile, 68.dp, onChoose = it) }
    }

/** A day is picked without a time, so on the day of the withdrawal it can look earlier than the cash itself. */
internal fun cashDayTime(picked: Long, withdrawnAt: Long): Long =
    if (toolDate(picked) == toolDate(withdrawnAt)) maxOf(picked, withdrawnAt) else picked

private enum class CashDay { WITHDRAWN, TODAY, OTHER }

/** One thing the cash paid for. [use] is null for a new one. Nothing is saved before Save. */
@Composable
internal fun CashUsePage(cash: WithdrawnCash, use: StoredTransaction?, startGroup: String?, groups: List<Pair<String, String>>, padding: PaddingValues, onClose: (Boolean) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val token = rememberSaveable { UUID.randomUUID().toString() }
    var group by rememberSaveable { mutableStateOf(use?.category ?: startGroup) }
    var typed by rememberSaveable { mutableStateOf(use?.let { amountText(it.amountMinor) }.orEmpty()) }
    val labelOf = { id: String? -> groups.firstOrNull { it.first == id }?.second }
    var what by rememberSaveable { mutableStateOf(use?.counterparty?.takeIf { it != labelOf(use.category) }.orEmpty()) }
    val withdrawnAt = cash.withdrawal.occurredAtEpochMs
    val sameDay = planDate(withdrawnAt, "yyyyMMdd") == planDate(System.currentTimeMillis(), "yyyyMMdd")
    var day by rememberSaveable { mutableStateOf(if (use == null || use.occurredAtEpochMs == withdrawnAt) CashDay.WITHDRAWN else CashDay.OTHER) }
    var otherAt by rememberSaveable { mutableLongStateOf(use?.occurredAtEpochMs ?: withdrawnAt) }
    var busy by remember { mutableStateOf(false) }
    var error by rememberSaveable { mutableStateOf<String?>(null) }
    var removing by remember { mutableStateOf(false) }
    BackHandler { if (!busy) onClose(false) }

    val available = CheckedMoney.add(cash.leftMinor, use?.amountMinor ?: 0L)
    val amount = KesMoneyInput.parse(typed)
    val tooMuch = amount != null && amount > available
    val failed = stringResource(R.string.cash_failed)
    fun save(action: () -> Unit) {
        if (busy) return
        busy = true; error = null
        scope.launch {
            try { withContext(Dispatchers.IO) { action() }; onClose(true) }
            catch (cancelled: CancellationException) { throw cancelled }
            catch (problem: Exception) { error = UserFacingError.message(problem, failed) }
            finally { busy = false }
        }
    }
    val at = when (day) {
        CashDay.WITHDRAWN -> withdrawnAt
        CashDay.TODAY -> System.currentTimeMillis()
        CashDay.OTHER -> cashDayTime(otherAt, withdrawnAt)
    }
    val ready = !busy && labelOf(group) != null && amount != null && amount > 0L && !tooMuch
    WavePage(stringResource(R.string.cash_page), PlanPageHead("", "", ""), padding, { if (!busy) onClose(false) }, stringResource(R.string.cash_save), {
        val chosen = group; val minor = amount
        if (chosen != null && minor != null) save {
            val store = EverydayMoneyStore(context)
            val name = what.trim().ifEmpty { labelOf(chosen).orEmpty() }
            if (use == null) check(store.addEntry(token, AccountStore.DEFAULT_CASH_ID, minor, at, name, chosen, false, cash.withdrawal.id))
            else store.changeCashUse(use.id, minor, at, name, chosen)
        }
    }, "cash-use-page", actionEnabled = ready,
        above = { PaymentHead(KesMoneyFormat.amount(amount ?: 0L), stringResource(R.string.cash_of, KesMoneyFormat.amount(available)), "") }) {
        error?.let { item(key = "error") { ProfileHint(it, Icons.Rounded.Close) } }
        item(key = "group") {
            val label = labelOf(group)
            if (label == null) Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { CashGroups(groups, null, !busy) { group = it } }
            else PaymentBox { PaymentGroupRow(label, "", !busy, Modifier.padding(vertical = 10.dp)) { group = null } }
        }
        item(key = "amount") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(typed, { typed = it; error = null }, Modifier.fillMaxWidth().testTag("cash-amount"), enabled = !busy, singleLine = true,
                    label = { Text(stringResource(R.string.cash_how_much)) }, shape = MaterialTheme.shapes.medium, visualTransformation = MoneyGroupingVisualTransformation,
                    isError = tooMuch || typed.isNotBlank() && amount == null, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    supportingText = when {
                        tooMuch -> { { Text(stringResource(R.string.cash_too_much, KesMoneyFormat.amount(available))) } }
                        typed.isNotBlank() && amount == null -> { { Text(KesMoneyInput.FORMAT_MESSAGE) } }
                        else -> null
                    })
                SoftButton(stringResource(R.string.cash_all, KesMoneyFormat.amount(available)), Modifier.fillMaxWidth(), !busy) { typed = amountText(available); error = null }
            }
        }
        item(key = "what") {
            OutlinedTextField(what, { what = it.take(200) }, Modifier.fillMaxWidth().testTag("cash-what"), enabled = !busy, singleLine = true,
                label = { Text(stringResource(R.string.cash_what)) }, shape = MaterialTheme.shapes.medium)
        }
        if (!sameDay) item(key = "when") {
            Column {
                PlanPageHeading(stringResource(R.string.cash_when))
                WaveChips(listOf(CashDay.WITHDRAWN to stringResource(R.string.cash_that_day), CashDay.TODAY to stringResource(R.string.pro_today),
                    CashDay.OTHER to if (day == CashDay.OTHER) planDate(otherAt, "EEE d MMM") else stringResource(R.string.cash_other_day)), day) { choice ->
                    if (choice == CashDay.OTHER) chooseDate(context, otherAt) { otherAt = it; day = CashDay.OTHER } else day = choice
                }
            }
        }
        if (use != null) item(key = "remove") { SoftButton(stringResource(R.string.cash_remove), Modifier.fillMaxWidth(), !busy) { removing = true } }
    }
    if (removing && use != null) AlertDialog(onDismissRequest = { removing = false }, title = { Text(stringResource(R.string.cash_remove_title)) },
        text = { Text(stringResource(R.string.cash_remove_line, KesMoneyFormat.amount(use.amountMinor))) },
        confirmButton = { TextButton({ removing = false; save { CashUseStore(context).remove(use.id) } }) { Text(stringResource(R.string.plan_remove)) } },
        dismissButton = { TextButton({ removing = false }) { Text(stringResource(R.string.cash_keep)) } })
}

/** What is still cash of each withdrawal that was started on. Empty while it is read, or if it cannot be. */
@Composable
internal fun rememberCashLeft(revision: Long): Map<Long, Long> {
    val context = LocalContext.current
    var left by remember { mutableStateOf(emptyMap<Long, Long>()) }
    LaunchedEffect(revision) { left = (readDetail { CashUseStore(context).leftByWithdrawal() } as? DetailRead.Ready)?.value.orEmpty() }
    return left
}

/** Which withdrawal a cash payment came from. Nothing is chosen for the person. */
@Composable
internal fun WhichCash(chosen: Long?, enabled: Boolean, onChoose: (WithdrawnCash?) -> Unit) {
    val context = LocalContext.current
    var open by remember { mutableStateOf(emptyList<WithdrawnCash>()) }
    LaunchedEffect(Unit) { open = (readDetail { CashUseStore(context).withCashLeft() } as? DetailRead.Ready)?.value.orEmpty() }
    if (open.isEmpty()) return
    val hidden = balanceMaskState().value
    val none = stringResource(R.string.cash_which_none)
    val rows = open.map { cash ->
        "${cash.withdrawal.id}" to stringResource(R.string.cash_which_row, planDate(cash.withdrawal.occurredAtEpochMs, "d MMM"),
            if (hidden) PLAN_MASK else KesMoneyFormat.amount(cash.leftMinor))
    }
    ChoiceField(stringResource(R.string.cash_which), rows.firstOrNull { it.first == "$chosen" }?.second ?: none, listOf("" to none) + rows, enabled) { id ->
        onChoose(open.firstOrNull { "${it.withdrawal.id}" == id })
    }
}
