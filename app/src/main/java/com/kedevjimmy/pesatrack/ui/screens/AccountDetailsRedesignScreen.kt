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
import androidx.compose.material.icons.rounded.MoreVert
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
import com.kedevjimmy.pesatrack.domain.model.MpesaService
import com.kedevjimmy.pesatrack.domain.model.MpesaServiceKind
import com.kedevjimmy.pesatrack.domain.rules.AccountDisplayPolicy
import com.kedevjimmy.pesatrack.domain.rules.BalancePresentationPolicy
import com.kedevjimmy.pesatrack.ui.theme.PesaDesignTokens
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private data class AccountPageData(
    val account: MoneyAccount?, val balance: PaydayAccountSnapshot?, val rows: List<StoredTransaction>,
    val inside: List<Pair<MoneyAccount, PaydayAccountSnapshot?>>, val hasZiidi: Boolean, val services: MpesaServicesState, val putAway: Boolean,
    val checks: List<BalanceCheckRecord>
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
    onServices: (MpesaService?) -> Unit = {},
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
    var adding by rememberSaveable { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    var movingAway by rememberSaveable { mutableStateOf(false) }
    var removing by rememberSaveable { mutableStateOf(false) }
    var hidden by balanceMaskState()
    val scope = rememberCoroutineScope()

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
    val service = account?.takeIf { saving }?.name?.let(MpesaService::holding)
    val name = account?.name?.let(::shortAccountName) ?: stringResource(R.string.acc_other_kind)
    WavePage(name, PlanPageHead(stringResource(if (saving) R.string.acc_saved else R.string.acc_have), when {
        data == null -> stringResource(R.string.debts_not_read)
        amount == null -> stringResource(R.string.acc_unknown)
        hidden -> PLAN_MASK
        else -> KesMoneyFormat.amount(amount)
    }, when {
        data == null -> ""
        amount == null -> balanceSource(null, null, null)
        else -> checkedHeadLine(data?.checks?.firstOrNull()?.atMs)
    }), scaffoldPadding, onBack, null, {}, "account-page",
        barActions = { IconButton({ hidden = !hidden }) {
            Icon(if (hidden) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                stringResource(if (hidden) R.string.plan_show_amounts else R.string.plan_hide_amounts), tint = PesaDesignTokens.waveOnHeader)
        }
            if (account != null) Box {
                IconButton({ menu = true }) { Icon(Icons.Rounded.MoreVert, stringResource(R.string.acc_more), tint = PesaDesignTokens.waveOnHeader) }
                DropdownMenu(menu, { menu = false }) {
                    DropdownMenuItem({ Text(stringResource(R.string.acc_correct)) }, { menu = false; correcting = true })
                    if (account.type != AccountType.CASH) DropdownMenuItem(
                        { Text(stringResource(if (data?.putAway == true) R.string.acc_bring_back else R.string.acc_archive)) },
                        { menu = false; movingAway = true })
                }
            }
        }, beside = if (account == null) null else { -> AccountProviderMark(account.name) },
        scene = if (service == null) null else { -> WaveScene(R.drawable.services_jar) }) {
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
        val lastCheck = page.checks.firstOrNull()
        if (!page.putAway) {
            item(key = "check") { BalanceQuestion(account, amount, lastCheck, hidden, { hidden = false }) { correcting = true } }
            if (lastCheck?.missingMinor != null) item(key = "unexplained") { UnexplainedMoney(lastCheck, hidden) { adding = true } }
        }
        item(key = "facts") {
            Column {
                if (amount != null && balance?.quality != PaydayBalanceQuality.USER_ENTERED) PlanFactRow(stringResource(R.string.chk_from), balanceSource(amount, balance?.quality, balance?.referenceEpochMs))
                if (account.type != AccountType.CASH && service == null) AccountNumberRow(account, hidden, onAddAccount)
                PlanFactRow(stringResource(R.string.acc_kind), service?.let { stringResource(mpesaServiceLine(it)) } ?: accountKind(account.type), last = true)
            }
        }
        if (accountId == AccountStore.DEFAULT_MPESA_ID) {
            item(key = "inside") {
                Column {
                    PlanPageHeading(stringResource(R.string.acc_inside))
                    InsideMpesa(page, hidden, onAccountClick, onInvestments, onDebts, onServices)
                    AddServicesButton { onServices(null) }
                }
            }
            mpesaServiceToAsk(page.rows, page.services)?.let { (found, count) -> item(key = "ask") {
                ServiceQuestion(found, count, { scope.launch { withContext(Dispatchers.IO) { runCatching { MpesaServiceChoices(context).set(found, false) } } } }) { onServices(found) }
            } }
        }
        item(key = "month") {
            val now = System.currentTimeMillis()
            val monthStart = nairobiMonthStart(now)
            val flow = remember(page.rows, monthStart) { accountFlow(page.rows, accountId, monthStart, now + 1) }
            Column {
                PlanPageHeading(planDate(now, "MMMM"))
                if (service != null) return@Column PutInTookOut(accountFlow(page.rows.filter { it.direction == MoneyDirection.TRANSFER.name }, accountId, monthStart, now + 1), hidden)
                PlanFactRow(stringResource(R.string.acc_money_in), flow?.let { shownMoney(it.inMinor, hidden) } ?: stringResource(R.string.acc_unknown))
                PlanFactRow(stringResource(R.string.acc_money_out), flow?.let { shownMoney(it.outMinor, hidden) } ?: stringResource(R.string.acc_unknown), last = true)
            }
        }
        if (page.checks.isNotEmpty()) item(key = "past-checks") { PastChecks(page.checks, hidden) }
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
                if (service == null) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    PlanLinkRow(stringResource(R.string.acc_statement), stringResource(R.string.acc_statement_line), onImportStatement)
                }
                if (account.type != AccountType.CASH) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    PlanLinkRow(stringResource(if (page.putAway) R.string.acc_bring_back else R.string.acc_put_this_away),
                        stringResource(if (page.putAway) R.string.acc_bring_back_body else R.string.acc_put_this_away_line)) { movingAway = true }
                }
                if (service != null) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    PlanLinkRow(stringResource(R.string.svc_not_mine, service.title), stringResource(R.string.svc_not_mine_line)) { removing = true }
                }
            }
        }
        if (service != null) item { SwahiliSaying(R.string.saying_little, R.string.saying_little_meaning) }
        item { Text(stringResource(R.string.acc_not_live), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium) }
    }
    if (correcting && account != null) RealBalanceSheet(account, amount, balance?.balanceMinor, hidden) { correcting = false }
    data?.checks?.firstOrNull()?.takeIf { adding }?.let { check ->
        ManualEntrySheet({ adding = false }, {}, start = check.missingMinor?.let { EntryStart(accountId, it, check.atMs - 1) })
    }
    if (movingAway && account != null) PutAwayDialog(account, putAway = data?.putAway == false) { movingAway = false }
    if (removing && service != null) AlertDialog({ removing = false }, title = { Text(stringResource(R.string.acc_not_mine_title, service.title)) },
        text = { Text(stringResource(R.string.acc_not_mine_body)) },
        confirmButton = { TextButton({
            removing = false
            scope.launch {
                try { withContext(Dispatchers.IO) { saveMpesaService(context, service, false, null) }; onBack() }
                catch (cancelled: CancellationException) { throw cancelled }
                catch (_: Exception) { error = true }
            }
        }) { Text(stringResource(R.string.acc_remove)) } },
        dismissButton = { TextButton({ removing = false }) { Text(stringResource(R.string.acc_cancel)) } })
}

/** Savings, then shares, then what is owed, then the helpers. Only an account or a debt shows an amount. */
@Composable
private fun InsideMpesa(page: AccountPageData, hidden: Boolean, onAccount: (String) -> Unit, onInvestments: () -> Unit, onDebts: () -> Unit, onService: (MpesaService) -> Unit) {
    val rows = mutableListOf<@Composable (Boolean) -> Unit>()
    page.inside.forEach { (child, snapshot) -> rows += { last ->
        val saved = BalancePresentationPolicy.savingsBalance(snapshot?.balanceMinor, true, snapshot?.quality == PaydayBalanceQuality.RECONSTRUCTED)
        AccountRow(shortAccountName(child.name), balanceSource(saved, snapshot?.quality, snapshot?.referenceEpochMs),
            saved?.let { shownMoney(it, hidden) } ?: stringResource(R.string.acc_no_balance), child.name, last) { onAccount(child.id) }
    } }
    if (page.hasZiidi && MpesaService.ZIIDI !in page.services.accounts) rows += { last ->
        AccountRow("Ziidi", stringResource(R.string.acc_fund), stringResource(R.string.acc_invested), last = last, onOpen = onInvestments)
    }
    MpesaService.entries.filter { it.kind != MpesaServiceKind.MONEY }.forEach { service ->
        val debt = page.services.debts[service]
        if (debt != null) rows += { last ->
            val unsure = hasUnknownDebtBalance(debt) || debt.outstandingMinor <= 0L
            AccountRow(service.title, stringResource(R.string.acc_to_pay_back), if (unsure) stringResource(R.string.debts_check) else shownMoney(debt.outstandingMinor, hidden),
                last = last, valueColor = MaterialTheme.colorScheme.error, onOpen = onDebts)
        } else if (service in page.services.chosen) rows += { last ->
            AccountRow(service.title, stringResource(mpesaServiceLine(service)), "", last = last,
                onOpen = { if (service.kind == MpesaServiceKind.SHARES) onInvestments() else onService(service) })
        }
    }
    rows.forEachIndexed { index, row -> row(index == rows.lastIndex) }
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
        if (main) readMpesaServices(context) else MpesaServicesState(),
        accountId in archived, account?.let { BalanceChecks(context).history(it) }.orEmpty())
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
            val other = if (row.linkedAccountId == accountId) row.accountId else row.linkedAccountId
            // A saving's own page names the wallet. On the wallet's page the payment keeps the name it came with.
            Text(if (row.direction == MoneyDirection.TRANSFER.name && other == AccountStore.DEFAULT_MPESA_ID)
                stringResource(if (into) R.string.svc_from_mpesa else R.string.svc_to_mpesa) else row.counterparty?.takeIf { it.isNotBlank() } ?: category, color = scheme.onSurface, style = type.titleSmall, fontWeight = FontWeight.Bold)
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
