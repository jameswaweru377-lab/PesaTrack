package com.kedevjimmy.pesatrack.ui.screens

import com.kedevjimmy.pesatrack.ui.theme.sageAppBackground
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.ui.res.stringResource
import com.kedevjimmy.pesatrack.R
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.rounded.Add
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import com.kedevjimmy.pesatrack.data.local.ObservedInvestmentEvent
import com.kedevjimmy.pesatrack.data.local.ObservedInvestmentPosition
import com.kedevjimmy.pesatrack.data.local.StoredTransaction
import com.kedevjimmy.pesatrack.data.local.TransactionStore
import com.kedevjimmy.pesatrack.data.local.DebtAccountSnapshot
import com.kedevjimmy.pesatrack.data.local.DebtBalanceQuality
import com.kedevjimmy.pesatrack.data.local.DebtStore
import com.kedevjimmy.pesatrack.data.local.FinancialUnderstandingStore
import com.kedevjimmy.pesatrack.data.local.LedgerUpdateBus
import com.kedevjimmy.pesatrack.data.local.PaydayAccountSnapshot
import com.kedevjimmy.pesatrack.data.local.PaydayBalanceQuality
import com.kedevjimmy.pesatrack.data.local.PaydaySnapshotStore
import com.kedevjimmy.pesatrack.domain.model.AccountType
import com.kedevjimmy.pesatrack.domain.model.MoneyAccount
import com.kedevjimmy.pesatrack.domain.model.CheckedMoney
import com.kedevjimmy.pesatrack.domain.model.checkedMoneySumOf
import com.kedevjimmy.pesatrack.domain.rules.AccountDisplayPolicy
import com.kedevjimmy.pesatrack.domain.rules.AccountIdentityPresentation
import com.kedevjimmy.pesatrack.domain.rules.TrackedAccountGroup
import com.kedevjimmy.pesatrack.ui.components.IconBubble
import com.kedevjimmy.pesatrack.ui.components.PesaCard
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.ui.graphics.Color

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
    internal var revision: Long = -1L
}

/** Last completed liabilities snapshot, retained across navigation; never a ledger source. */
class DebtsScreenCache {
    internal var active: List<DebtAccountSnapshot> = emptyList()
    internal var settled: List<DebtAccountSnapshot> = emptyList()
    internal var revision: Long = -1L
    internal val receivables = PersonalReceivablesScreenCache()
}

@Composable
fun AccountsScreen(
    scaffoldPadding: PaddingValues,
    onBack: (() -> Unit)? = null,
    onDebtsClick: (() -> Unit)? = null,
    onAccountClick: ((String) -> Unit)? = null,
    onManageInstitutions: (() -> Unit)? = null,
    stateCache: AccountsScreenCache? = null,
    debtStateCache: DebtsScreenCache? = null,
    onDiscoverReceivables: (() -> Unit)? = null
) {
    var amountsHidden by balanceMaskState()
    var breakdown by remember { mutableStateOf(false) }
    var balanceDialogAccountId by rememberSaveable { mutableStateOf<String?>(null) }
    var showInvestmentPositions by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val accountStore =
        remember {
            AccountStore.get(context)
        }
    val understandingStore =
        remember {
            FinancialUnderstandingStore
                .get(context)
        }
    val balanceStore =
        remember {
            PaydaySnapshotStore.get(context)
        }
    val investmentStore = remember { InvestmentStore.get(context) }
    val transactionStore = remember { TransactionStore.get(context) }
    var observedInvestments by remember { mutableStateOf<List<ObservedInvestmentPosition>>(emptyList()) }
    var investmentEvents by remember { mutableStateOf<List<ObservedInvestmentEvent>>(emptyList()) }
    var submittedInvestmentOrders by remember { mutableStateOf(0) }
    var recentAccountActivity by remember { mutableStateOf<List<StoredTransaction>>(emptyList()) }
    val ledgerUpdateState by
        LedgerUpdateBus.state.collectAsState()

    val revision =
        ledgerUpdateState.revision
    LaunchedEffect(revision) {
        // This section is read-only; never infer transfer ownership from a payee name.
        try {
            val fresh = withContext(Dispatchers.IO) {
                val owned = understandingStore.confirmedAccountIds()
                val positions = investmentStore.observedPositions()
                val events = investmentStore.recentEvents()
                val orderCount = investmentStore.submittedOrderCount()
                val movements = transactionStore.recent(250).filter { tx ->
                    tx.reviewState !in setOf("EXCLUDED", "NEEDS_REVIEW") && (
                        (tx.direction == "TRANSFER" && tx.accountId != null && owned.contains(tx.accountId) &&
                            tx.linkedAccountId != null && owned.contains(tx.linkedAccountId)) ||
                        (tx.direction == "INCOME" && tx.accountId != null && owned.contains(tx.accountId) &&
                            (tx.category.equals("Salary", true) || tx.type.contains("SALARY", true)))
                    )
                }.take(3)
                Triple(positions, movements, events to orderCount)
            }
            observedInvestments = fresh.first
            recentAccountActivity = fresh.second
            investmentEvents = fresh.third.first
            submittedInvestmentOrders = fresh.third.second
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            android.util.Log.e("PesaTrackAccounts", "Recent accounts evidence unavailable")
        }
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
    if (!accountsLoaded) {
        if (accountsLoading && !accountsError) Box(Modifier.padding(scaffoldPadding)) { OverviewPlaceholder("Loading accounts") }
        else FinancialReadStatus(scaffoldPadding, "Accounts", accountsLoading, accountsError) { accountsRetry++ }
        return
    }
    if (showInvestmentPositions) {
        ApprovedInvestmentsPage(scaffoldPadding, observedInvestments, investmentEvents, submittedInvestmentOrders) {
            showInvestmentPositions = false
        }
        return
    }

    val visible = presentations
    val everyday = visible.filterNot {
        it.group.type == AccountType.SAVINGS || it.group.displayName.contains("M-Shwari", true)
    }
    val savings = visible.filter {
        it.group.type == AccountType.SAVINGS || it.group.displayName.contains("M-Shwari", true)
    }
    val accountNames = remember(presentations, archivedAccounts) {
        (presentations.flatMap { it.group.accounts } + archivedAccounts).associate { it.id to it.name }
    }
    LazyColumn(modifier = Modifier.padding(scaffoldPadding).sageAppBackground(phaseTwoCanvasColor()),
        contentPadding = PaddingValues(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // An already-visible balance list must not jump down for an
        // intermittent loading banner on every background refresh.
        if (accountsError) item {
            Box(Modifier.padding(horizontal = 16.dp)) {
                FinancialReadBanner("Accounts", false, true) { accountsRetry++ }
            }
        }
        item {
            Box(Modifier.padding(horizontal = 16.dp)) {
                ApprovedBalanceHero(balanceSummary, amountsHidden, { breakdown = true }) {
                    amountsHidden = !amountsHidden
                }
            }
        }
        if (visible.isEmpty()) item {
            Box(Modifier.padding(horizontal = 16.dp)) { PesaCard { Column(Modifier.padding(16.dp)) {
                Text("No confirmed accounts here yet", style = MaterialTheme.typography.titleMedium)
                Text("Accounts appear after their ownership is confirmed. Missing balances are never guessed.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } } }
        }
        item {
            Box(Modifier.padding(horizontal = 16.dp)) {
                ApprovedAccountsList(accountDisplayLines(everyday), accountDisplayLines(savings),
                    amountsHidden, onAccountClick, onManageInstitutions,
                    onBalanceClick = { balanceDialogAccountId = it })
            }
        }
        if (visible.isNotEmpty() || archivedAccounts.isNotEmpty()) item(key = "balance-visibility-controls") {
            Box(Modifier.padding(horizontal = 16.dp)) {
                BalanceVisibilityManager(visible.flatMap { it.group.accounts }, archivedAccounts)
            }
        }
        item { Box(Modifier.padding(horizontal = 16.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ApprovedInvestmentEntry(observedInvestments) { showInvestmentPositions = true }
                AccountsDebtLink(onDebtsClick)
            }
        } }
        item { Box(Modifier.padding(horizontal = 16.dp)) {
            ApprovedAccountActivity(recentAccountActivity, accountNames, amountsHidden)
        } }
    }
    if (breakdown) BalanceOverview(balanceSummary, evidence, archivedAccounts.map { it.name }, amountsHidden) { breakdown = false }
    balanceDialogAccountId?.let { accountId ->
        AccountBalanceCheckSheet(accountId) { balanceDialogAccountId = null }
    }
}

@Composable
private fun AccountsNavigation(selected: Int, onSelected: (Int) -> Unit,
    onBack: (() -> Unit)?, onManage: (() -> Unit)?,
    amountsHidden: Boolean = false, onToggleAmounts: (() -> Unit)? = null) {
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (onBack != null) IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
            }
            if (selected == 3) Text("My debts", Modifier.weight(1f),
                style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            else Spacer(Modifier.weight(1f))
            if (onToggleAmounts != null && selected != 3) {
                IconButton(onClick = onToggleAmounts) {
                    Icon(if (amountsHidden) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                        contentDescription = if (amountsHidden) "Show balances" else "Hide balances")
                }
            }
            if (onManage != null && selected != 3) {
                OutlinedButton(onClick = onManage, contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                    border = androidx.compose.foundation.BorderStroke(1.dp, AccountBlack)) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Add", color = AccountBlack)
                }
            }
        }
        if (selected == 3) Text("Your recorded borrowing and repayments",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(bottom = 10.dp))
        Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
            Row(Modifier.fillMaxWidth().padding(4.dp)) {
                listOf(0 to "Accounts", 3 to "Debts").forEach { (index, label) ->
                    val selectedPage = if (selected == 3) 3 else 0
                    Surface(onClick = { onSelected(index) }, modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                        color = when {
                            selectedPage == index && index == 3 -> AccountBlack
                            selectedPage == index -> MaterialTheme.colorScheme.surface
                            else -> MaterialTheme.colorScheme.surfaceVariant
                        },
                        shadowElevation = if (selectedPage == index) 1.dp else 0.dp) {
                        Text(label, Modifier.padding(vertical = 10.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                            style = MaterialTheme.typography.labelLarge,
                            color = when {
                                selectedPage == index && index == 3 -> Color.White
                                selectedPage == index -> MaterialTheme.colorScheme.onSurface
                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                            })
                    }
                }
            }
        }
    }
}

@Composable
fun DebtsScreen(
    scaffoldPadding: PaddingValues,
    onBack: () -> Unit,
    stateCache: DebtsScreenCache? = null
) {
    var showOwedToMe by rememberSaveable { mutableStateOf(false) }
    if (showOwedToMe) {
        PersonalReceivablesScreen(
            scaffoldPadding,
            onLiabilities = { showOwedToMe = false },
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

@Composable
internal fun DetailPageHeader(
    title: String,
    subtitle: String,
    onBack: (() -> Unit)?
) {
    Row(
        modifier =
            Modifier.fillMaxWidth(),
        verticalAlignment =
            Alignment.CenterVertically
    ) {
        if (onBack != null) {
            IconButton(
                onClick = onBack
            ) {
                Icon(
                    Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Back"
                )
            }
        }
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(
                    start =
                        if (onBack != null) {
                            4.dp
                        } else {
                            0.dp
                        }
                )
        ) {
            Text(
                title,
                style =
                    MaterialTheme.typography
                        .headlineSmall,
                fontWeight =
                    FontWeight.Bold
            )
            Text(
                subtitle,
                modifier =
                    Modifier.padding(top = 2.dp),
                style =
                    MaterialTheme.typography
                        .bodySmall,
                color =
                    MaterialTheme.colorScheme
                        .onSurfaceVariant
            )
        }
    }
}

@Composable
private fun AccountBalanceCard(
    presentation:
        AccountBalancePresentation,
    onClick: (() -> Unit)? = null
) {
    val group =
        presentation.group
    val accent = MaterialTheme.colorScheme.primary

    Surface(
        modifier =
            Modifier
                .fillMaxWidth()
                .then(
                    if (onClick != null) {
                        Modifier.clickable(onClick = onClick)
                    } else {
                        Modifier
                    }
                ),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier =
                Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment =
                Alignment.CenterVertically
        ) {
            IconBubble(
                icon =
                    when (group.type) {
                        AccountType.MOBILE_WALLET ->
                            Icons.Rounded
                                .AccountBalanceWallet
                        AccountType.BANK ->
                            Icons.Rounded
                                .AccountBalance
                        else ->
                            Icons.Rounded.Savings
                    },
                size = 38.dp,
                background = MaterialTheme.colorScheme.primaryContainer,
                tint = accent
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 12.dp)
            ) {
                Text(
                    AccountIdentityPresentation
                        .title(group),
                    style =
                        MaterialTheme.typography
                            .titleSmall,
                    fontWeight =
                        FontWeight.SemiBold
                )
                Text(
                    buildString {
                        append(
                            when (group.type) {
                                AccountType.MOBILE_WALLET ->
                                    "Wallet"
                                AccountType.BANK ->
                                    "Bank"
                                AccountType.SAVINGS ->
                                    "Savings"
                                else ->
                                    "Account"
                            }
                        )
                        if (
                            group.displayName ==
                                "M-Shwari" &&
                            presentation
                                .components
                                .size > 1
                        ) {
                            append(
                                " • regular + lock savings"
                            )
                        }
                    },
                    modifier =
                        Modifier.padding(top = 2.dp),
                    style =
                        MaterialTheme.typography
                            .bodySmall,
                    color =
                        MaterialTheme.colorScheme
                            .onSurfaceVariant
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(presentation.balanceMinor?.let(::formatDetailMoney) ?: "—",
                    style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(when (presentation.quality) {
                    PaydayBalanceQuality.OBSERVED -> "Updated"
                    PaydayBalanceQuality.RECONSTRUCTED -> "Estimated"
                    PaydayBalanceQuality.USER_ENTERED -> "Entered"
                    else -> "Unavailable"
                }, modifier = Modifier.padding(top = 3.dp),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(presentation.observedAtEpochMs?.let(::formatDetailDateTime) ?: "No balance record",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (onClick != null) {
                Icon(Icons.Rounded.ChevronRight, contentDescription = "Account details",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 5.dp).size(18.dp))
            }
        }

        if (
            group.displayName ==
                "M-Shwari" &&
            presentation.components.size > 1
        ) {
            Column(
                modifier =
                    Modifier.padding(
                        start = 71.dp,
                        end = 15.dp,
                        bottom = 14.dp
                    ),
                verticalArrangement =
                    Arrangement.spacedBy(6.dp)
            ) {
                presentation.components
                    .forEach { component ->
                        Row(
                            modifier =
                                Modifier.fillMaxWidth(),
                            verticalAlignment =
                                Alignment.CenterVertically
                        ) {
                            Text(
                                component.label,
                                modifier =
                                    Modifier.weight(1f),
                                style =
                                    MaterialTheme.typography
                                        .bodySmall,
                                color =
                                    MaterialTheme.colorScheme
                                        .onSurfaceVariant
                            )
                            Column(
                                horizontalAlignment =
                                    Alignment.End
                            ) {
                                Text(
                                    component.balanceMinor
                                        ?.let(
                                            ::formatDetailMoney
                                        )
                                        ?: "—",
                                    style =
                                        MaterialTheme.typography
                                            .bodySmall,
                                    fontWeight =
                                        FontWeight.SemiBold
                                )
                                if (
                                    component.quality ==
                                        PaydayBalanceQuality
                                            .RECONSTRUCTED
                                ) {
                                    Text(
                                        "from activity",
                                        style =
                                            MaterialTheme.typography
                                                .labelSmall,
                                        color =
                                            MaterialTheme.colorScheme
                                                .onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
            }
        }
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

private fun formatDetailMoney(minor: Long?): String =
    minor?.let(::formatKesAmount) ?: "Balance unavailable"

@Composable
private fun FinancialReadStatus(padding: PaddingValues, label: String, loading: Boolean,
    error: Boolean, retry: () -> Unit) {
    Column(Modifier.padding(padding).padding(16.dp)) {
        FinancialReadBanner(label, loading, error, retry)
    }
}

@Composable
private fun FinancialReadBanner(label: String, loading: Boolean, error: Boolean, retry: () -> Unit) {
    if (loading) {
        Text("Loading ${label.lowercase()}…")
        LinearProgressIndicator(Modifier.fillMaxWidth())
    }
    if (error) {
        Text("$label could not load")
        Text("Your saved data is unchanged. Any amounts below are from the last successful load.")
        TextButton(onClick = retry) { Text("Try again") }
    }
}

private fun formatDetailDateTime(
    epochMs: Long
): String =
    SimpleDateFormat(
        "d MMM, h:mm a",
        Locale.getDefault()
    ).format(
        Date(epochMs)
    )
