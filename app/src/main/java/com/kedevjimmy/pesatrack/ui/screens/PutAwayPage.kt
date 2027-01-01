package com.kedevjimmy.pesatrack.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kedevjimmy.pesatrack.R
import com.kedevjimmy.pesatrack.data.local.*
import com.kedevjimmy.pesatrack.domain.model.AccountType
import com.kedevjimmy.pesatrack.domain.model.MoneyAccount
import com.kedevjimmy.pesatrack.ui.theme.PesaDesignTokens
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private data class PutAwayData(val away: List<Pair<MoneyAccount, PaydayAccountSnapshot?>>, val inUse: List<MoneyAccount>)

private fun readPutAway(context: android.content.Context): PutAwayData {
    val archived = BalanceAccountVisibility(context).archivedAccountIds()
    val (away, inUse) = VerifiedAccountBalancePolicy.eligibleAccounts(AccountStore.get(context).listAccounts(enabledOnly = true),
        FinancialUnderstandingStore.get(context).confirmedAccountIds()).partition { it.id in archived }
    val balances = PaydaySnapshotStore.get(context).currentAccountSnapshots(accounts = away, nowEpochMs = System.currentTimeMillis())
        .associateBy { it.accountId }
    return PutAwayData(away.map { it to balances[it.id] }, inUse.filter { it.type != AccountType.CASH })
}

/** Accounts the person stopped using. They leave the totals and nothing is deleted. */
@Composable
fun PutAwayScreen(scaffoldPadding: PaddingValues, onBack: () -> Unit) {
    val context = LocalContext.current
    val revision by LedgerUpdateBus.state.collectAsState()
    var data by remember { mutableStateOf<PutAwayData?>(null) }
    var error by remember { mutableStateOf(false) }
    var retry by remember { mutableIntStateOf(0) }
    var choosing by rememberSaveable { mutableStateOf(false) }
    var movingId by rememberSaveable { mutableStateOf<String?>(null) }
    val hidden = balanceMaskState().value
    LaunchedEffect(revision.revision, retry) {
        error = false
        try { data = withContext(Dispatchers.IO) { readPutAway(context) } }
        catch (cancelled: CancellationException) { throw cancelled }
        catch (_: Exception) { error = true }
    }
    val away = data?.away.orEmpty()
    val inUse = data?.inUse.orEmpty()
    WavePage(stringResource(R.string.acc_put_away), PlanPageHead("", "", stringResource(R.string.acc_put_away_head)), scaffoldPadding, onBack,
        if (inUse.isEmpty()) null else stringResource(R.string.acc_put_one_away), { choosing = true }, "put-away-list",
        scene = { Cupboard(away.map { shortAccountName(it.first.name) }) }) {
        if (error) item {
            Column {
                Text(stringResource(R.string.acc_failed), color = MaterialTheme.colorScheme.error)
                TextButton({ retry++ }) { Text(stringResource(R.string.planning_again)) }
            }
        }
        if (data != null && away.isEmpty()) item {
            Text(stringResource(R.string.acc_put_away_empty), style = MaterialTheme.typography.titleMedium)
        }
        itemsIndexed(away, key = { _, row -> row.first.id }) { index, (account, balance) ->
            AccountRow(compactAccountLabel(account.name), balance?.balanceMinor?.let { stringResource(R.string.acc_last_balance, shownMoney(it, hidden)) }
                ?: stringResource(R.string.acc_no_messages), "", account.name, index == away.lastIndex,
                action = stringResource(R.string.acc_bring_back) to { movingId = account.id }, onOpen = null)
        }
        item { Text(stringResource(R.string.acc_put_away_note), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium) }
    }
    if (choosing) AlertDialog({ choosing = false }, confirmButton = {},
        dismissButton = { TextButton({ choosing = false }) { Text(stringResource(R.string.acc_cancel)) } },
        title = { Text(stringResource(R.string.acc_put_which)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                inUse.forEach { account ->
                    Row(Modifier.fillMaxWidth().clickable(role = Role.Button) { choosing = false; movingId = account.id }
                        .heightIn(min = PesaDesignTokens.bottomBarHeight), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(PesaDesignTokens.sectionGap)) {
                        AccountProviderMark(account.name)
                        Text(compactAccountLabel(account.name), color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.titleSmall)
                    }
                }
            }
        })
    val leaving = inUse.firstOrNull { it.id == movingId }
    (leaving ?: away.firstOrNull { it.first.id == movingId }?.first)?.let { PutAwayDialog(it, putAway = leaving != null) { movingId = null } }
}

/** Boxes on the shelves. Decoration: the same accounts are listed below. */
@Composable
private fun Cupboard(names: List<String>) = BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = 24.dp).clearAndSetSemantics {}) {
    val unit = maxWidth / 342
    Image(painterResource(R.drawable.accounts_cupboard), null, Modifier.fillMaxWidth().aspectRatio(342f / 170f), contentScale = ContentScale.Fit)
    val art = with(LocalDensity.current) { (unit * 10).toSp() }
    names.take(5).forEachIndexed { index, name ->
        val shelf = index / 3
        Box(Modifier.offset(unit * (68 + 62 * (index % 3)), unit * (if (shelf == 0) 44 else 110)).size(unit * 56, unit * 34)
            .background(PesaDesignTokens.putAwayBox, MaterialTheme.shapes.extraSmall), contentAlignment = Alignment.Center) {
            Text(name, Modifier.padding(horizontal = 2.dp), color = Color.White, fontSize = art, lineHeight = art, fontWeight = FontWeight.Bold,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** What holding an account offers: two buttons of one size. Archiving is asked about before it happens. */
@Composable
internal fun HeldAccountSheet(account: MoneyAccount, onOpen: () -> Unit, onDismiss: () -> Unit) {
    var archiving by rememberSaveable(account.id) { mutableStateOf(false) }
    // Archiving takes the account off the page under it, which would otherwise leave this waiting for it to come back.
    DisposableEffect(account.id) { onDispose(onDismiss) }
    if (archiving) return PutAwayDialog(account, putAway = true, onDismiss)
    HomeSheet(cardAccountNames(listOf(account.name)).single(), onDismiss) {
        val open = { onDismiss(); onOpen() }
        // Cash is counted by hand, so there is nothing to archive.
        if (account.type == AccountType.CASH) SoftButton(stringResource(R.string.acc_open), Modifier.fillMaxWidth(), onClick = open)
        else SoftButtons(stringResource(R.string.acc_open) to open, stringResource(R.string.acc_archive) to { archiving = true })
    }
}

/** Says what putting away, or bringing back, does to the totals before it happens. */
@Composable
internal fun PutAwayDialog(account: MoneyAccount, putAway: Boolean, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val name = compactAccountLabel(account.name)
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf(false) }
    AlertDialog({ if (!busy) onDismiss() },
        title = { Text(stringResource(if (putAway) R.string.acc_put_away_title else R.string.acc_bring_back_title, name)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(if (putAway) R.string.acc_put_away_body else R.string.acc_bring_back_body))
                if (error) Text(stringResource(R.string.acc_change_failed), color = MaterialTheme.colorScheme.error)
            }
        },
        confirmButton = {
            TextButton({
                busy = true
                error = false
                scope.launch {
                    try {
                        withContext(Dispatchers.IO) { BalanceAccountVisibility(context).setArchived(account.id, putAway) }
                        onDismiss()
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: IllegalStateException) {
                        error = true
                    } finally {
                        busy = false
                    }
                }
            }, enabled = !busy) { Text(stringResource(if (putAway) R.string.acc_archive else R.string.acc_bring_back)) }
        },
        dismissButton = { TextButton(onDismiss, enabled = !busy) { Text(stringResource(R.string.acc_cancel)) } })
}
