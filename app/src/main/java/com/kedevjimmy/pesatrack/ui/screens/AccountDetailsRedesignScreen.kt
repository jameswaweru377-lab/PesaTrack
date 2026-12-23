package com.kedevjimmy.pesatrack.ui.screens

import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.os.PersistableBundle
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kedevjimmy.pesatrack.R
import com.kedevjimmy.pesatrack.data.local.*
import com.kedevjimmy.pesatrack.domain.model.AccountType
import com.kedevjimmy.pesatrack.domain.model.KesMoneyFormat
import com.kedevjimmy.pesatrack.domain.model.MoneyAccount
import com.kedevjimmy.pesatrack.domain.model.MoneyDirection
import com.kedevjimmy.pesatrack.domain.rules.AccountDisplayPolicy
import com.kedevjimmy.pesatrack.domain.rules.BalancePresentationPolicy
import com.kedevjimmy.pesatrack.domain.rules.LedgerClock
import com.kedevjimmy.pesatrack.ui.theme.PesaDesignTokens
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Instant

private data class AccountPageData(
    val account: MoneyAccount?, val balance: PaydayAccountSnapshot?, val rows: List<StoredTransaction>,
    val inside: List<Pair<MoneyAccount, PaydayAccountSnapshot?>>, val hasZiidi: Boolean, val fuliza: DebtAccountSnapshot?, val putAway: Boolean
)

internal enum class AccountFilter(val label: Int) {
    ALL(R.string.acc_filter_all), IN(R.string.acc_money_in), OUT(R.string.acc_filter_out), MOVED(R.string.acc_filter_moved);

    fun keeps(row: StoredTransaction, accountId: String): Boolean = when (this) {
        ALL -> true
        IN -> row.direction == MoneyDirection.INCOME.name || cameIn(row, accountId)
        OUT -> row.direction == MoneyDirection.EXPENSE.name
        MOVED -> row.direction == MoneyDirection.TRANSFER.name
    }
}

/** A move arriving here from another account. */
internal fun cameIn(row: StoredTransaction, accountId: String): Boolean =
    row.direction == MoneyDirection.TRANSFER.name && row.linkedAccountId == accountId && row.accountId != accountId

@Composable
fun AccountDetailsRedesignScreen(
    scaffoldPadding: PaddingValues,
    accountId: String,
    onBack: () -> Unit,
    onTransactionClick: (Long) -> Unit,
    onAccountClick: (String) -> Unit,
    onImportStatement: () -> Unit,
    onAddAccount: () -> Unit = {},
    onInvestments: () -> Unit = {},
    onDebts: () -> Unit = {}
) {
    val context = LocalContext.current
    val revision by LedgerUpdateBus.state.collectAsState()
    var data by remember(accountId) { mutableStateOf<AccountPageData?>(null) }
    var error by remember { mutableStateOf(false) }
    var retry by remember { mutableIntStateOf(0) }
    var filter by rememberSaveable { mutableStateOf(AccountFilter.ALL) }
    var showAll by rememberSaveable { mutableStateOf(false) }
    var correcting by rememberSaveable { mutableStateOf(false) }
    var movingAway by rememberSaveable { mutableStateOf(false) }
    var hidden by balanceMaskState()

    LaunchedEffect(accountId, revision.revision, retry) {
        error = false
        try {
            data = withContext(Dispatchers.IO) { readAccountPage(context, accountId) }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            error = true
        }
    }
    val account = data?.account
    val balance = data?.balance
    val saving = account?.type == AccountType.SAVINGS
    val amount = BalancePresentationPolicy.savingsBalance(balance?.balanceMinor, saving, balance?.quality == PaydayBalanceQuality.RECONSTRUCTED)
    val name = account?.name?.let(::shortAccountName) ?: stringResource(R.string.acc_other_kind)
    WavePage(name, PlanPageHead(stringResource(if (saving) R.string.acc_saved else R.string.acc_have), when {
        data == null -> stringResource(R.string.debts_not_read)
        amount == null -> stringResource(R.string.acc_unknown)
        hidden -> PLAN_MASK
        else -> KesMoneyFormat.amount(amount)
    }, if (data == null) "" else balanceSource(amount, balance?.quality, balance?.referenceEpochMs)), scaffoldPadding, onBack, null, {}, "account-page",
        barActions = { IconButton({ hidden = !hidden }) {
            Icon(if (hidden) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                stringResource(if (hidden) R.string.plan_show_amounts else R.string.plan_hide_amounts), tint = PesaDesignTokens.waveOnHeader)
        } }, beside = if (account == null) null else { -> AccountProviderMark(account.name) }) {
        if (error) item {
            Column {
                Text(stringResource(R.string.acc_details_failed), color = MaterialTheme.colorScheme.error)
                TextButton({ retry++ }) { Text(stringResource(R.string.planning_again)) }
            }
        }
        val page = data
        if (page == null) {
            if (!error) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
            return@WavePage
        }
        if (account == null) return@WavePage
        item(key = "facts") {
            Column {
                if (account.type != AccountType.CASH) AccountNumberRow(account, hidden, onAddAccount)
                PlanFactRow(stringResource(R.string.acc_kind), accountKind(account.type), last = true)
            }
        }
        if (page.inside.isNotEmpty() || page.hasZiidi || page.fuliza != null || accountId == AccountStore.DEFAULT_MPESA_ID) item(key = "inside") {
            Column {
                PlanPageHeading(stringResource(R.string.acc_inside)) {
                    TextButton(onAddAccount) { Text(stringResource(R.string.acc_add_one), fontWeight = FontWeight.Bold) }
                }
                val lastSaving = !page.hasZiidi && page.fuliza == null
                page.inside.forEachIndexed { index, (child, snapshot) ->
                    val saved = BalancePresentationPolicy.savingsBalance(snapshot?.balanceMinor, true, snapshot?.quality == PaydayBalanceQuality.RECONSTRUCTED)
                    AccountRow(shortAccountName(child.name), balanceSource(saved, snapshot?.quality, snapshot?.referenceEpochMs),
                        saved?.let { shownMoney(it, hidden) } ?: stringResource(R.string.acc_no_balance), child.name,
                        lastSaving && index == page.inside.lastIndex) { onAccountClick(child.id) }
                }
                if (page.hasZiidi) AccountRow("Ziidi", stringResource(R.string.acc_fund), stringResource(R.string.acc_invested),
                    last = page.fuliza == null, onOpen = onInvestments)
                page.fuliza?.let { debt ->
                    val unsure = hasUnknownDebtBalance(debt) || debt.outstandingMinor <= 0L
                    AccountRow("Fuliza", stringResource(R.string.acc_to_pay_back),
                        if (unsure) stringResource(R.string.debts_check) else shownMoney(debt.outstandingMinor, hidden), "loan", true,
                        MaterialTheme.colorScheme.error, onOpen = onDebts)
                }
            }
        }
        item(key = "month") {
            val now = System.currentTimeMillis()
            val monthStart = Instant.ofEpochMilli(now).atZone(LedgerClock.zone.toZoneId()).toLocalDate().withDayOfMonth(1)
                .atStartOfDay(LedgerClock.zone.toZoneId()).toInstant().toEpochMilli()
            val flow = remember(page.rows, monthStart) { accountFlow(page.rows, accountId, monthStart, now + 1) }
            Column {
                PlanPageHeading(planDate(now, "MMMM"))
                PlanFactRow(stringResource(R.string.acc_money_in), flow?.let { shownMoney(it.inMinor, hidden) } ?: stringResource(R.string.acc_unknown))
                PlanFactRow(stringResource(R.string.acc_money_out), flow?.let { shownMoney(it.outMinor, hidden) } ?: stringResource(R.string.acc_unknown), last = true)
            }
        }
        val kept = page.rows.filter { filter.keeps(it, accountId) }
        item(key = "latest") {
            Column {
                PlanPageHeading(stringResource(R.string.acc_latest)) {
                    if (kept.size > LATEST_ROWS) TextButton({ showAll = !showAll }) {
                        Text(stringResource(if (showAll) R.string.acc_see_less else R.string.acc_see_all), fontWeight = FontWeight.Bold)
                    }
                }
                WaveChips(AccountFilter.entries.map { it to stringResource(it.label) }, filter) { filter = it }
                if (kept.isEmpty()) Text(stringResource(R.string.acc_latest_none), Modifier.padding(top = 12.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        items(if (showAll) kept else kept.take(LATEST_ROWS), key = { "row-${it.id}" }) { row -> AccountMoneyRow(row, accountId, hidden) { onTransactionClick(row.id) } }
        item(key = "links") {
            Column {
                PlanLinkRow(stringResource(R.string.acc_correct), stringResource(R.string.acc_correct_line)) { correcting = true }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                PlanLinkRow(stringResource(R.string.acc_statement), stringResource(R.string.acc_statement_line), onImportStatement)
                if (account.type != AccountType.CASH) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    PlanLinkRow(stringResource(if (page.putAway) R.string.acc_bring_back else R.string.acc_put_this_away),
                        stringResource(if (page.putAway) R.string.acc_bring_back_body else R.string.acc_put_this_away_line)) { movingAway = true }
                }
            }
        }
        item { Text(stringResource(R.string.acc_not_live), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium) }
    }
    if (correcting) AccountBalanceCheckSheet(accountId) { correcting = false }
    if (movingAway && account != null) PutAwayDialog(account, putAway = data?.putAway == false) { movingAway = false }
}

private const val LATEST_ROWS = 5

private fun readAccountPage(context: Context, accountId: String): AccountPageData {
    val store = AccountStore.get(context)
    val balances = PaydaySnapshotStore.get(context)
    val account = store.listAccounts(false).firstOrNull { it.id == accountId }
    val main = accountId == AccountStore.DEFAULT_MPESA_ID
    val ids = if (main) FinancialUnderstandingStore.get(context).confirmedAccountIds() else emptySet()
    val archived = BalanceAccountVisibility(context).archivedAccountIds()
    return AccountPageData(account, account?.let { balances.currentAccountSnapshot(it) },
        TransactionStore.get(context).activitySnapshot().trustedTransactions
            .filter { it.accountId == accountId || it.linkedAccountId == accountId }.sortedByDescending { it.occurredAtEpochMs },
        if (!main) emptyList() else store.listAccounts(true).filter {
            isInsideMpesa(it.name) && it.id !in archived && AccountDisplayPolicy.isConfirmedOwned(it, ids)
        }.map { it to balances.currentAccountSnapshot(it) },
        main && InvestmentStore.get(context).observedPositions().any { investmentTicker(it.label) == "ZIIDI" },
        if (!main) null else DebtStore.get(context).accounts().firstOrNull { it.isActive && it.name.contains("Fuliza", true) },
        accountId in archived)
}

@Composable
private fun AccountNumberRow(account: MoneyAccount, hidden: Boolean, onAdd: () -> Unit) {
    val context = LocalContext.current
    val number = account.identifier?.takeIf { it.isNotBlank() }
    val label = stringResource(if (isMpesaWallet(account.name, account.type)) R.string.acc_phone else R.string.acc_number)
    if (number == null) return PlanFactRow(label, stringResource(R.string.acc_number_missing), onClick = onAdd)
    Row(verticalAlignment = Alignment.CenterVertically) {
        PlanFactRow(label, if (hidden) PLAN_MASK else number, Modifier.weight(1f))
        IconButton({
            // Marked sensitive so the phone does not show it in the copied-text preview.
            val clip = ClipData.newPlainText(label, number).apply {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU)
                    description.extras = PersistableBundle().apply { putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true) }
            }
            context.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(clip)
        }) { Icon(Icons.Rounded.ContentCopy, stringResource(R.string.acc_copy), Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary) }
    }
}

/** One payment as this account saw it: a move that arrived here is money in. */
@Composable
private fun AccountMoneyRow(row: StoredTransaction, accountId: String, hidden: Boolean, onOpen: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    val into = row.direction == MoneyDirection.INCOME.name || cameIn(row, accountId)
    val category = row.category.replace('_', ' ').lowercase().replaceFirstChar { it.uppercase() }
    Row(Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onOpen).heightIn(min = PesaDesignTokens.bottomBarHeight),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PesaDesignTokens.sectionGap)) {
        CategoryMark(categoryIconVisual(row.category))
        Column(Modifier.weight(1f)) {
            Text(row.counterparty?.takeIf { it.isNotBlank() } ?: category, color = scheme.onSurface, style = type.titleSmall, fontWeight = FontWeight.Bold)
            Text(accountWhen(row.occurredAtEpochMs).replaceFirstChar { it.uppercase() }, color = scheme.onSurfaceVariant, style = type.bodySmall)
        }
        Text(if (hidden) PLAN_MASK else (if (into) "+" else "−") + KesMoneyFormat.number(row.amountMinor),
            color = if (into) planGood() else scheme.onSurface, style = type.titleSmall, fontWeight = FontWeight.Bold)
    }
}

/** A wrapping row of choices. */
@Composable
internal fun <T> WaveChips(choices: List<Pair<T, String>>, chosen: T, onChoose: (T) -> Unit) =
    FlowRow(horizontalArrangement = Arrangement.spacedBy(PesaDesignTokens.compactGap)) {
        choices.forEach { (choice, label) -> FilterChip(choice == chosen, { onChoose(choice) }, { Text(label) }) }
    }
