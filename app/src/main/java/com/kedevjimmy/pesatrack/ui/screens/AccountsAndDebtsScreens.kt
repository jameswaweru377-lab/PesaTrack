package com.kedevjimmy.pesatrack.ui.screens

import kotlinx.coroutines.launch
import com.kedevjimmy.pesatrack.ui.theme.PesaDesignTokens
import com.kedevjimmy.pesatrack.domain.model.KesMoneyFormat
import com.kedevjimmy.pesatrack.data.local.PersonalReceivableStore
import com.kedevjimmy.pesatrack.data.local.PaydaySpendability
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.material3.Surface
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Button
import androidx.compose.foundation.layout.RowScope
import androidx.activity.compose.BackHandler
import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.ui.res.stringResource
import com.kedevjimmy.pesatrack.R
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.rounded.Add
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.rounded.Calculate
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kedevjimmy.pesatrack.data.local.AccountStore
import com.kedevjimmy.pesatrack.data.local.BalanceAccountVisibility
import com.kedevjimmy.pesatrack.data.local.InvestmentStore
import com.kedevjimmy.pesatrack.data.local.ObservedInvestmentPosition
import com.kedevjimmy.pesatrack.data.local.TransactionStore
import com.kedevjimmy.pesatrack.data.local.DebtAccountSnapshot
import com.kedevjimmy.pesatrack.data.local.DebtBalanceQuality
import com.kedevjimmy.pesatrack.data.local.BalanceChecks
import com.kedevjimmy.pesatrack.data.local.DebtStore
import com.kedevjimmy.pesatrack.data.local.FinancialUnderstandingStore
import com.kedevjimmy.pesatrack.data.local.LedgerUpdateBus
import com.kedevjimmy.pesatrack.data.local.PaydayAccountSnapshot
import com.kedevjimmy.pesatrack.data.local.PaydayBalanceQuality
import com.kedevjimmy.pesatrack.data.local.PaydaySnapshotStore
import com.kedevjimmy.pesatrack.domain.model.AccountType
import com.kedevjimmy.pesatrack.domain.model.MoneyAccount
import com.kedevjimmy.pesatrack.domain.model.CheckedMoney
import com.kedevjimmy.pesatrack.domain.model.MpesaService
import com.kedevjimmy.pesatrack.domain.model.checkedMoneySumOf
import com.kedevjimmy.pesatrack.domain.rules.AccountDisplayPolicy
import com.kedevjimmy.pesatrack.domain.rules.TrackedAccountGroup
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width

internal data class AccountComponentPresentation(
    val label: String,
    val balanceMinor: Long?,
    val observedAtEpochMs: Long?,
    val quality: PaydayBalanceQuality
)

internal data class AccountBalancePresentation(
    val group: TrackedAccountGroup,
    val balanceMinor: Long?,
    val observedAtEpochMs: Long?,
    val quality: PaydayBalanceQuality?,
    val components:
        List<AccountComponentPresentation>
)

class AccountsScreenCache {
    internal var presentations: List<AccountBalancePresentation> = emptyList()
    internal var archivedAccounts: List<MoneyAccount> = emptyList()
    internal var evidence = emptyList<com.kedevjimmy.pesatrack.data.local.PaydayAccountSnapshot>()
    internal var balanceSummary = VerifiedAccountBalanceSummary(null, 0, 0)
    internal var debts: List<DebtAccountSnapshot> = emptyList()
    internal var extras: AccountsExtras? = null
    internal var revision: Long = -1L
}

/** Last completed liabilities snapshot, retained across navigation; never a ledger source. */
class DebtsScreenCache {
    internal var active: List<DebtAccountSnapshot> = emptyList()
    internal var settled: List<DebtAccountSnapshot> = emptyList()
    internal var revision: Long = -1L
    internal val receivables = PersonalReceivablesScreenCache()
}

/** What Accounts shows beside the balances. A null part could not be read. */
internal data class AccountsExtras(val positions: List<ObservedInvestmentPosition> = emptyList(), val movedMinor: Long? = null,
    val owe: DebtTotals? = null, val owed: OwedTotals? = null,
    val lastMoved: Map<String, Long> = emptyMap(), val stillUsed: Map<String, Long> = emptyMap(),
    val checked: Map<String, Long>? = null)

private fun readAccountsExtras(context: Context): AccountsExtras {
    fun <T> part(read: () -> T): T? = try { read() } catch (cancelled: CancellationException) { throw cancelled } catch (failure: Exception) {
        android.util.Log.e("PesaTrackAccounts", "Part of Accounts could not load"); null
    }
    val lastMoved = part { TransactionStore.get(context).lastMovedAt() }.orEmpty()
    return AccountsExtras(part { InvestmentStore.get(context).observedPositions() }.orEmpty(),
        part {
            // This month only, from the same trusted records as the page this line opens, so the two figures match.
            val now = System.currentTimeMillis()
            movedThisMonth(accountMoves(TransactionStore.get(context).activitySnapshotBetween(nairobiMonthStart(now), now + 1, performMaintenance = false)
                .trustedTransactions, FinancialUnderstandingStore.get(context).confirmedAccountIds()), now)
        },
        part { debtTotals(DebtStore.get(context).accounts().filter { it.isActive }) },
        part { owedTotals(PersonalReceivableStore(context).people()) }, lastMoved,
        BalanceAccountVisibility(context).stillUsed(lastMoved.keys),
        part { BalanceChecks(context).lastChecked() })
}

@Composable
fun AccountsScreen(
    scaffoldPadding: PaddingValues,
    onDebtsClick: () -> Unit = {},
    onOwedClick: () -> Unit = {},
    onAccountClick: (String) -> Unit = {},
    onAddAccount: () -> Unit = {},
    onInvestments: () -> Unit = {},
    onPutAway: () -> Unit = {},
    onActivity: () -> Unit = {},
    onServices: () -> Unit = {},
    stateCache: AccountsScreenCache? = null
) {
    var amountsHidden by balanceMaskState()
    var breakdown by remember { mutableStateOf(false) }
    var balanceDialogAccountId by rememberSaveable { mutableStateOf<String?>(null) }
    var putAwayId by rememberSaveable { mutableStateOf<String?>(null) }
    var heldId by rememberSaveable { mutableStateOf<String?>(null) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val accountStore = remember { AccountStore.get(context) }
    val understandingStore = remember { FinancialUnderstandingStore.get(context) }
    val balanceStore = remember { PaydaySnapshotStore.get(context) }
    val ledgerUpdateState by LedgerUpdateBus.state.collectAsState()
    val revision = ledgerUpdateState.revision
    var extras by remember { mutableStateOf(stateCache?.extras ?: AccountsExtras()) }
    LaunchedEffect(revision) {
        extras = withContext(Dispatchers.IO) { readAccountsExtras(context) }
        stateCache?.extras = extras
    }
    val initialCache = remember { stateCache?.takeIf { it.revision == revision } }

    var presentations:
        List<AccountBalancePresentation> by
        remember {
            mutableStateOf(initialCache?.presentations ?: emptyList())
        }

    var archivedAccounts by remember { mutableStateOf(initialCache?.archivedAccounts.orEmpty()) }
    var evidence by remember { mutableStateOf(initialCache?.evidence.orEmpty()) }
    var balanceSummary by remember {
        mutableStateOf(initialCache?.balanceSummary ?: VerifiedAccountBalanceSummary(null, 0, 0))
    }

    var accountsLoading by remember { mutableStateOf(initialCache == null) }
    var accountsLoaded by remember { mutableStateOf(initialCache != null) }
    var accountsError by remember { mutableStateOf(false) }
    var accountsRetry by remember { mutableStateOf(0) }
    LaunchedEffect(revision, accountsRetry) {
        // Re-entering Accounts with an unchanged, complete snapshot must be instant.
        // Do not rescan accounts/balances merely because the NavHost recreated
        // this destination. The revision gate still refreshes actual ledger edits.
        if (accountsLoaded && !ScreenRefreshPolicy.needsRead(
                stateCache?.revision, revision, accountsRetry
            )) {
            accountsLoading = false
            return@LaunchedEffect
        }
        if (accountsLoaded) delay(180) // coalesce rapid import updates
        accountsLoading = true
        accountsError = false
        val refreshStarted = android.os.SystemClock.elapsedRealtime()
        try {
        val (loadedPresentations, loadedArchived, loadedBalances) =
            withContext(Dispatchers.IO) {
                val accounts = traceFinancialRead("accounts.accountList") {
                    accountStore.listAccounts(enabledOnly = true)
                }
                val confirmedAccountIds = traceFinancialRead("accounts.ownership") {
                    understandingStore.confirmedAccountIds()
                }
                val archived = BalanceAccountVisibility(context).archivedAccountIds()
                val hidden = VerifiedAccountBalancePolicy.eligibleAccounts(accounts, confirmedAccountIds)
                    .filter { it.id in archived }
                val groups = AccountDisplayPolicy.groups(
                    accounts.filterNot { it.id in archived }, includeCash = true
                )
                    .mapNotNull { group ->
                        val ownedMembers = group.accounts.filter {
                            AccountDisplayPolicy.isConfirmedOwned(it, confirmedAccountIds, includeCash = true)
                        }
                        if (ownedMembers.isEmpty()) null else group.copy(accounts = ownedMembers)
                    }
                val referenceEpochMs =
                    System.currentTimeMillis()
                val allSnapshots = traceFinancialRead("accounts.balanceReconstruction") {
                    balanceStore.currentAccountSnapshots(
                        accounts = groups.flatMap { it.accounts },
                        nowEpochMs = referenceEpochMs
                    ).associateBy { it.accountId }
                }
                val accountPresentations = groups.map { group ->
                    accountBalancePresentation(
                        group = group,
                        snapshots =
                            group.accounts
                                .mapNotNull {
                                    account ->
                                    allSnapshots[
                                        account.id
                                    ]
                                }
                    )
                }
                Triple(accountPresentations, hidden, accountVerifiedBalanceSummary(allSnapshots.values) to allSnapshots.values.toList())
            }
        val (loadedSummary, loadedEvidence) = loadedBalances
        evidence = loadedEvidence
        stateCache?.evidence = loadedEvidence
        presentations = loadedPresentations
        archivedAccounts = loadedArchived
        balanceSummary = loadedSummary
        accountsLoaded = true
        stateCache?.presentations = loadedPresentations
        stateCache?.archivedAccounts = loadedArchived
        stateCache?.balanceSummary = loadedSummary
        stateCache?.revision = revision
        val elapsed = android.os.SystemClock.elapsedRealtime() - refreshStarted
        if (elapsed > 400L) android.util.Log.i("PesaTrackPerf", "Accounts refresh took ${elapsed}ms")
        } catch (cancelled: CancellationException) { throw cancelled
        } catch (failure: Exception) {
            android.util.Log.e("PesaTrackAccounts", "Accounts could not load")
            accountsError = true
        } finally { accountsLoading = false }
    }
    val title = stringResource(R.string.nav_accounts)
    val list = rememberLazyListState()
    val slim = rememberSlimFigure(list, "plan-page-head", stringResource(R.string.acc_all),
        if (!accountsLoaded) null else balanceSummary.totalMinor?.let { if (amountsHidden) PLAN_MASK else KesMoneyFormat.amount(it) })
    val actions: @Composable RowScope.() -> Unit = {
        IconButton(onClick = { amountsHidden = !amountsHidden }, modifier = Modifier.slimButton(slim.progress)) {
            Icon(if (amountsHidden) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                stringResource(if (amountsHidden) R.string.plan_show_amounts else R.string.plan_hide_amounts), tint = PesaDesignTokens.waveOnHeader)
        }
        IconButton(onClick = onAddAccount, modifier = Modifier.slimButton(slim.progress)) { Icon(Icons.Rounded.Add, stringResource(R.string.acc_add), tint = PesaDesignTokens.waveOnHeader) }
    }
    val lines = accountDisplayLines(presentations)
    val sleepers = remember(presentations, evidence, extras) {
        sleepingAccounts(presentations.flatMap { it.group.accounts }.distinctBy { it.id }, extras.lastMoved,
            evidence.filter { it.quality == PaydayBalanceQuality.OBSERVED || it.quality == PaydayBalanceQuality.USER_ENTERED }
                .mapNotNull { row -> row.referenceEpochMs?.let { row.accountId to it } }.toMap(), extras.stillUsed, System.currentTimeMillis())
    }
    val split = if (accountsLoaded && !amountsHidden) accountsSplit(balanceSummary, evidence) else null
    WavePage(title, accountsHead(balanceSummary, split, accountsLoaded), scaffoldPadding, null, null, {}, "accounts-page",
        barActions = actions, scene = split?.let { { BalanceSplitBar(it) } }, state = list, slim = slim) {
        if (accountsError) item {
            Column {
                Text(stringResource(R.string.acc_failed), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.titleSmall)
                Text(stringResource(R.string.acc_failed_line), color = MaterialTheme.colorScheme.onSurfaceVariant)
                TextButton(onClick = { accountsRetry++ }) { Text(stringResource(R.string.planning_again)) }
            }
        }
        if (!accountsLoaded) {
            if (!accountsError) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
            return@WavePage
        }
        if (lines.isEmpty()) item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.acc_none), style = MaterialTheme.typography.titleMedium)
                Text(stringResource(R.string.acc_none_line), color = MaterialTheme.colorScheme.onSurfaceVariant)
                Button(onAddAccount) { Text(stringResource(R.string.acc_add)) }
            }
        }
        val mpesa = lines.firstOrNull { isMpesaWallet(it.name, it.type) }
        val inside = if (mpesa == null) emptyList() else lines.filter { isInsideMpesa(it.name) }
        val addBalance = { line: AccountDisplayLine -> balanceDialogAccountId = line.accountId }
        // Where the balance came from is shown until the checks are read, and where there is no balance to check.
        val checked = @Composable { line: AccountDisplayLine ->
            extras.checked?.takeIf { line.balanceMinor != null }?.let { checkLine(it[line.accountId]) }
        }
        val open = { line: AccountDisplayLine -> line.accountId?.let(onAccountClick); Unit }
        if (mpesa != null) item(key = "accounts-wallet") {
            val invested = stringResource(R.string.acc_invested)
            val noBalance = stringResource(R.string.acc_no_balance)
            val fund = extras.positions.filter { investmentTicker(it.label) == "ZIIDI" && inside.none { line -> line.name == MpesaService.ZIIDI.title } }.map { WalletCard("Ziidi", invested, onInvestments) }
            MpesaWallet(mpesa, checked(mpesa), fund + inside.map { line ->
                WalletCard(insideMpesaName(line.name), line.balanceMinor?.let { shownMoney(it, amountsHidden) } ?: noBalance) { open(line) }
            }, amountsHidden, { open(mpesa) }, { addBalance(mpesa) }, onServices) { heldId = mpesa.accountId }
        }
        val rest = lines - inside.toSet() - setOfNotNull(mpesa)
        val (banks, others) = rest.partition { it.type == AccountType.BANK || it.type == AccountType.CASH }
        val repeated = rest.groupingBy { shortAccountName(it.name) }.eachCount().filterValues { it > 1 }.keys
        listOf(R.string.acc_banks to banks, R.string.acc_others to others).forEach { (heading, rows) ->
            if (rows.isNotEmpty() || (heading == R.string.acc_banks && lines.isNotEmpty())) item(key = "accounts-$heading") {
                Column {
                    PlanPageHeading(stringResource(heading)) {
                        if (heading == R.string.acc_banks) TextButton(onAddAccount) { Text(stringResource(R.string.acc_add_bank), fontWeight = FontWeight.Bold) }
                    }
                    val checks = extras.checked
                    val known = rows.filter { it.balanceMinor != null }
                    if (heading == R.string.acc_banks && known.isNotEmpty() && checks != null) Text(stringResource(R.string.chk_count,
                        known.count { checkAge(checks[it.accountId], System.currentTimeMillis()) == CheckAge.FRESH }, known.size),
                        Modifier.padding(bottom = 8.dp), MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                    if (rows.isNotEmpty()) Surface(Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.surfaceVariant, shape = MaterialTheme.shapes.large) {
                        Column(Modifier.padding(horizontal = 14.dp)) {
                            rows.forEachIndexed { index, line ->
                                val quiet = sleepers.firstOrNull { it.account.id == line.accountId }
                                AccountRow(shortAccountName(line.name).takeIf { it !in repeated } ?: compactAccountLabel(line.name),
                                    if (quiet != null) stringResource(R.string.acc_quiet_since, planDate(quiet.sinceMs, "MMMM"))
                                    else balanceSource(line.balanceMinor, line.quality, line.observedAt),
                                    line.balanceMinor?.let { shownMoney(it, amountsHidden) }.orEmpty(), line.name, index == rows.lastIndex,
                                    action = if (line.balanceMinor == null) stringResource(R.string.svc_add_short) to { addBalance(line) } else null,
                                    actionSays = stringResource(R.string.acc_add_balance),
                                    checked = if (quiet == null) checked(line) else null, onHold = { heldId = line.accountId }) { open(line) }
                            }
                        }
                    }
                }
            }
        }
        if (archivedAccounts.isNotEmpty()) item(key = "accounts-archived") { ArchivedAccountsCard(archivedAccounts.map { it.name }, onPutAway) }
        item(key = "accounts-debts") {
            Column {
                PlanPageHeading(stringResource(R.string.acc_debts))
                DebtTiles(extras.owe, extras.owed, amountsHidden, onDebtsClick, onOwedClick)
            }
        }
        item(key = "accounts-links") {
            RowBox(
                ProfileItem(Icons.AutoMirrored.Rounded.TrendingUp, stringResource(R.string.acc_investments), "", onInvestments,
                    extras.positions.map { investmentCompanyName(it.label).removeSuffix(" Money Market Fund").removeSuffix(" Group") }.distinct()
                        .let { names -> if (names.size > 1) pluralStringResource(R.plurals.inv_count, names.size, names.size) else names.firstOrNull() }
                        ?: stringResource(R.string.acc_investments_empty)),
                ProfileItem(Icons.Rounded.SwapHoriz, stringResource(R.string.acc_moved_short), "", onActivity,
                    extras.movedMinor?.let { stringResource(R.string.acc_this_month, shownMoney(it, amountsHidden)) }),
                ProfileItem(Icons.Rounded.Calculate, stringResource(R.string.acc_adds_up), "", { breakdown = true }))
        }
        items(sleepers, key = { "asleep-${it.account.id}" }) { sleeper ->
            SleepingAccountCard(sleeper, lines.firstOrNull { it.accountId == sleeper.account.id }?.balanceMinor, amountsHidden,
                onStillUse = { scope.launch { withContext(Dispatchers.IO) {
                    runCatching { BalanceAccountVisibility(context).markStillUsed(sleeper.account.id, System.currentTimeMillis()) } } } },
                onPutAway = { putAwayId = sleeper.account.id })
        }
    }
    if (breakdown) BalanceOverview(balanceSummary, evidence, archivedAccounts.map { it.name }, amountsHidden) { breakdown = false }
    balanceDialogAccountId?.let { accountId -> AccountBalanceCheckSheet(accountId) { balanceDialogAccountId = null } }
    presentations.flatMap { it.group.accounts }.firstOrNull { it.id == heldId }?.let { HeldAccountSheet(it, { onAccountClick(it.id) }) { heldId = null } }
    sleepers.firstOrNull { it.account.id == putAwayId }?.let { PutAwayDialog(it.account, putAway = true) { putAwayId = null } }
}

/** Savings that are not everyday money, taken out of the same known total that the page shows. */
private fun accountsSplit(summary: VerifiedAccountBalanceSummary, evidence: List<PaydayAccountSnapshot>): BalanceSplit? = summary.totalMinor?.let { total ->
    balanceSplit(total, CheckedMoney.orNull { CheckedMoney.sum(evidence.asSequence().filter { it.spendability == PaydaySpendability.PROTECTED }
        .mapNotNull(VerifiedAccountBalancePolicy::trustedAmount)) })
}

@Composable
private fun accountsHead(summary: VerifiedAccountBalanceSummary, split: BalanceSplit?, loaded: Boolean): PlanPageHead {
    val label = stringResource(R.string.acc_all)
    if (!loaded) return PlanPageHead(label, stringResource(R.string.debts_not_read), "")
    val total = summary.totalMinor ?: return PlanPageHead(label, stringResource(R.string.acc_unknown), stringResource(R.string.acc_none_line))
    return PlanPageHead(label, if (balanceMaskState().value) PLAN_MASK else KesMoneyFormat.amount(total),
        if (summary.complete && split == null) stringResource(R.string.acc_every_balance) else "",
        warning = if (summary.complete) null else stringResource(R.string.acc_some_balances, summary.recordedCount, summary.accountCount),
        warningLabel = if (summary.complete) null else stringResource(R.string.acc_known_count, summary.recordedCount, summary.accountCount))
}

@Composable
fun DebtsScreen(
    scaffoldPadding: PaddingValues,
    onBack: () -> Unit,
    stateCache: DebtsScreenCache? = null,
    startOwedToMe: Boolean = false
) {
    var showOwedToMe by rememberSaveable { mutableStateOf(startOwedToMe) }
    if (showOwedToMe) {
        PersonalReceivablesScreen(
            scaffoldPadding,
            onLiabilities = { showOwedToMe = false },
            onBack = onBack,
            stateCache = stateCache?.receivables
        )
        return
    }
    val context = LocalContext.current
    val debtStore =
        remember {
            DebtStore.get(context)
        }
    val ledgerUpdateState by
        LedgerUpdateBus.state.collectAsState()
    val revision =
        ledgerUpdateState.revision

    val cached = remember(stateCache) {
        stateCache?.takeIf { it.revision >= 0L }
    }
    var settledDebts by remember { mutableStateOf(cached?.settled ?: emptyList()) }
    var detailDebtId by rememberSaveable { mutableStateOf<String?>(null) }
    var confirmBalanceOpen by remember { mutableStateOf(false) }
    var activeDebts by remember { mutableStateOf(cached?.active ?: emptyList()) }
    var loadedRevision by remember { mutableStateOf(cached?.revision ?: -1L) }
    var debtsLoaded by remember { mutableStateOf(cached != null) }
    var debtsLoading by remember { mutableStateOf(cached == null) }
    var debtsError by remember { mutableStateOf(false) }
    var debtsRetry by remember { mutableStateOf(0) }

    LaunchedEffect(revision, debtsRetry) {
        // The same canonical ledger revision cannot change liability balances.
        // Navigating between Accounts and Debts therefore reuses last verified
        // records without another expensive debt scan.
        if (debtsLoaded && loadedRevision == revision && debtsRetry == 0) {
            debtsLoading = false
            return@LaunchedEffect
        }
        debtsLoading = true
        debtsError = false
        try {
            val loaded = withContext(Dispatchers.IO) {
                traceFinancialRead("debts.accounts") { debtStore.accounts() }
            }
            val nextActive = loaded.filter { it.isActive }.sortedWith(
                compareByDescending<DebtAccountSnapshot> { it.outstandingMinor }
                    .thenBy { it.name.lowercase() }
            )
            val nextSettled = loaded.filter { it.isSettled }
            // Publish the pair together. An empty successful read is also a
            // complete snapshot and must be cached, not treated as loading.
            settledDebts = nextSettled
            activeDebts = nextActive
            loadedRevision = revision
            debtsLoaded = true
            stateCache?.apply {
                active = nextActive
                settled = nextSettled
                this.revision = revision
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            android.util.Log.e("PesaTrackDebts", "Debt could not load")
            debtsError = true
        } finally {
            debtsLoading = false
        }
    }

    activeDebts.plus(settledDebts).firstOrNull { it.id == detailDebtId }?.let { selectedDebt ->
        BackHandler { detailDebtId = null }
        SelectedDebtDetailScreen(scaffoldPadding, selectedDebt, debtStore,
            onBack = { detailDebtId = null }, onConfirmBalance = { confirmBalanceOpen = true })
        if (confirmBalanceOpen) DebtBalanceConfirmationDialog(activeDebts) {
            confirmBalanceOpen = false
        }
        return
    }

    val stale = debtsLoaded && loadedRevision != revision
    PlanSubPage(R.string.plan_debts, debtsHead(activeDebts, settledDebts.isNotEmpty(), debtsLoaded), scaffoldPadding, onBack,
        if (activeDebts.isEmpty()) null else R.string.debts_correct, { confirmBalanceOpen = true }, "debts-list") {
        item { DebtDirectionSelector(owedToMe = false, onIowe = {}, onOwedToMe = { showOwedToMe = true }) }
        // Only a genuine first load needs a progress indicator. Once rows exist, refreshes stay silent.
        if (!debtsLoaded && debtsLoading) item {
            Row(Modifier.fillMaxWidth().padding(vertical = 18.dp), horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                Spacer(Modifier.width(12.dp))
                Text(stringResource(R.string.debts_loading), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (debtsError) item {
            Column {
                Text(stringResource(if (debtsLoaded) R.string.debts_refresh_failed else R.string.debts_load_failed), color = MaterialTheme.colorScheme.error)
                Text(stringResource(if (debtsLoaded) R.string.debts_showing_last else R.string.debts_unchanged),
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                TextButton(onClick = { debtsRetry += 1 }) { Text(stringResource(R.string.planning_again)) }
            }
        }
        if (debtsLoaded && activeDebts.isEmpty()) item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(stringResource(if (stale) R.string.debts_none_last_time else R.string.debts_none), style = MaterialTheme.typography.titleMedium)
                Text(stringResource(R.string.debts_none_help), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (activeDebts.isNotEmpty()) {
            item { PlanPageHeading(stringResource(R.string.debts_still_paying)) }
            items(activeDebts, key = { it.id }) { debt -> DebtLenderRow(debt) { detailDebtId = debt.id } }
        }
        if (settledDebts.isNotEmpty()) {
            item { PlanPageHeading(stringResource(R.string.debts_finished)) }
            items(settledDebts, key = { it.id }) { debt -> FinishedDebtCard(debt) { detailDebtId = debt.id } }
        }
        item {
            Text(stringResource(R.string.debts_note), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
        }
        item { SwahiliSaying(R.string.saying_debt, R.string.saying_debt_meaning) }
    }
    if (confirmBalanceOpen) DebtBalanceConfirmationDialog(activeDebts) {
        confirmBalanceOpen = false
    }
}

internal fun hasUnknownDebtBalance(
    debt: DebtAccountSnapshot
): Boolean =
    debt.balanceQuality == DebtBalanceQuality.UNKNOWN ||
    (debt.hasUnresolvedDrawdown &&
        debt.outstandingMinor == 0L &&
        debt.balanceQuality ==
            DebtBalanceQuality.ESTIMATED)

private fun accountBalancePresentation(
    group: TrackedAccountGroup,
    snapshots:
        List<PaydayAccountSnapshot>
): AccountBalancePresentation {
    val byAccountId =
        snapshots.associateBy {
            it.accountId
        }

    val components =
        group.accounts
            .map { account ->
                val snapshot =
                    byAccountId[
                        account.id
                    ]
                AccountComponentPresentation(
                    label =
                        mshwariComponentLabel(
                            account.name
                        ),
                    balanceMinor =
                        com.kedevjimmy.pesatrack.domain.rules.BalancePresentationPolicy.savingsBalance(snapshot?.balanceMinor, account.type == AccountType.SAVINGS, snapshot?.quality == PaydayBalanceQuality.RECONSTRUCTED),
                    observedAtEpochMs =
                        snapshot
                            ?.referenceEpochMs,
                    quality =
                        snapshot?.quality
                            ?: PaydayBalanceQuality
                                .UNKNOWN
                )
            }
            .distinctBy {
                it.label
            }
            .sortedBy {
                when (it.label) {
                    "M-Shwari" -> 0
                    "M-Shwari Lock Savings" -> 1
                    else -> 2
                }
            }

    val knownComponents =
        components.filter {
            it.balanceMinor != null
        }
    val allKnown =
        components.isNotEmpty() &&
            knownComponents.size ==
                components.size

    val totalBalance =
        when {
            components.size == 1 ->
                components.single()
                    .balanceMinor
            allKnown ->
                CheckedMoney.orNull { knownComponents.checkedMoneySumOf {
                    it.balanceMinor ?: 0L
                } }
            else -> null
        }

    val newest =
        components
            .filter {
                it.observedAtEpochMs !=
                    null
            }
            .maxByOrNull {
                it.observedAtEpochMs
                    ?: Long.MIN_VALUE
            }

    val overallQuality =
        when {
            totalBalance == null -> PaydayBalanceQuality.UNKNOWN
            components.any {
                it.quality ==
                    PaydayBalanceQuality
                        .RECONSTRUCTED
            } ->
                PaydayBalanceQuality
                    .RECONSTRUCTED
            components.any {
                it.quality ==
                    PaydayBalanceQuality
                        .USER_ENTERED
            } ->
                PaydayBalanceQuality
                    .USER_ENTERED
            components.any {
                it.quality ==
                    PaydayBalanceQuality
                        .OBSERVED
            } ->
                PaydayBalanceQuality
                    .OBSERVED
            else -> null
        }

    return AccountBalancePresentation(
        group = group,
        balanceMinor = totalBalance,
        observedAtEpochMs =
            newest?.observedAtEpochMs,
        quality = overallQuality,
        components = components
    )
}

private fun mshwariComponentLabel(
    raw: String
): String {
    val normalized =
        raw.uppercase()
            .replace(
                Regex("""[^A-Z0-9]+"""),
                " "
            )
            .replace(
                Regex("""\s+"""),
                " "
            )
            .trim()

    return when {
        "LOCK SAVING" in
            normalized ->
            "M-Shwari Lock Savings"

        "M SHWARI" in
            normalized ->
            "M-Shwari"

        else -> raw
    }
}
