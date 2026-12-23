package com.kedevjimmy.pesatrack.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.kedevjimmy.pesatrack.R
import com.kedevjimmy.pesatrack.data.local.EverydayMoneyStore
import com.kedevjimmy.pesatrack.data.local.FinancialUnderstandingStore
import com.kedevjimmy.pesatrack.data.local.PaydaySnapshotStore
import com.kedevjimmy.pesatrack.domain.everyday.EverydayMoneyPolicy
import com.kedevjimmy.pesatrack.domain.model.AccountType
import com.kedevjimmy.pesatrack.domain.model.FinancialInstitutionDirectory
import com.kedevjimmy.pesatrack.domain.model.FinancialInstitutionOption
import com.kedevjimmy.pesatrack.domain.model.UserFacingError
import com.kedevjimmy.pesatrack.ingestion.OwnedInstitutionActivityRefresher
import com.kedevjimmy.pesatrack.ui.theme.PesaDesignTokens
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val PRIMARY_WALLET_KEY = "SAFARICOM_MPESA"
private const val OTHERS = "others"

/** The ones most people have. Everything else is one tap away, behind a search. */
private val COMMON_KEYS = listOf(PRIMARY_WALLET_KEY, "KENYAN_BANK_EQUITY", "KENYAN_BANK_COOPERATIVE", "NCBA_MSHWARI_SAVINGS", "KCB_MPESA_SAVINGS")

@Composable
fun FinancialInstitutionsRedesignScreen(scaffoldPadding: PaddingValues, onBack: () -> Unit) {
    val context = LocalContext.current
    val store = remember { FinancialUnderstandingStore.get(context) }
    val scope = rememberCoroutineScope()
    // The key of the chosen bank or wallet, or OTHERS while searching.
    var picked by rememberSaveable { mutableStateOf<String?>(null) }
    var searching by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var number by rememberSaveable { mutableStateOf("") }
    var balance by rememberSaveable { mutableStateOf("") }
    var owned by remember { mutableStateOf(setOf(PRIMARY_WALLET_KEY)) }
    var identifiers by remember { mutableStateOf(emptyMap<String, String>()) }
    var loading by remember { mutableStateOf(true) }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var removing by rememberSaveable { mutableStateOf(false) }
    val loadFailed = stringResource(R.string.acc_load_failed)

    LaunchedEffect(Unit) {
        try {
            val selections = withContext(Dispatchers.IO) { store.ownedInstitutionSelections() }
            owned = selections.mapNotNull { it.providerKey }.toSet() + PRIMARY_WALLET_KEY
            identifiers = selections.mapNotNull { row -> row.providerKey?.let { it to row.identifier.orEmpty() } }.toMap()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            error = loadFailed
        } finally {
            loading = false
        }
    }
    val byKey = remember { FinancialInstitutionDirectory.options.associateBy { it.reference.providerKey } }
    val option = picked?.let(byKey::get)
    val name = option?.let { shortAccountName(it.reference.displayName) }.orEmpty()
    val mine = picked in owned
    val opening = balance.takeIf { it.isNotBlank() }?.let(EverydayMoneyPolicy::money)
    val badBalance = balance.isNotBlank() && (opening == null || opening < 0L && option?.reference?.accountTypeHint != AccountType.BANK)
    val saveFailed = stringResource(R.string.acc_save_failed, name)
    val refreshFailed = stringResource(R.string.acc_refresh_failed)
    val balanceFailed = stringResource(R.string.acc_balance_failed, name)
    val pick = { key: String? ->
        picked = key
        number = identifiers[key].orEmpty()
        balance = ""
        error = null
    }

    fun persist(target: FinancialInstitutionOption, keep: Boolean) {
        val key = target.reference.providerKey ?: return
        if (saving || loading) return
        saving = true
        error = null
        scope.launch {
            try {
                val typed = number.trim()
                val accountId = withContext(Dispatchers.IO) {
                    if (keep) store.setInstitutionOwned(target.reference, typed.takeIf { it.isNotBlank() })
                    else { store.markEntityExternal(target.reference.entityKey); null }
                }
                // Show the change as soon as the local write succeeds.
                val wasMine = key in owned
                val nextKeys = if (keep) owned + key else owned - key
                owned = nextKeys
                identifiers = if (keep) identifiers + (key to typed) else identifiers - key
                if (keep && !wasMine && opening != null) {
                    if (!saveOpeningBalance(context, accountId, opening)) { error = balanceFailed; return@launch }
                }
                try {
                    withContext(Dispatchers.IO) {
                        OwnedInstitutionActivityRefresher(context).refresh(FinancialInstitutionDirectory.options
                            .filter { it.reference.providerKey in nextKeys }.map { it.reference.entityKey }.toSet())
                    }
                    onBack()
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    error = refreshFailed
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                error = UserFacingError.message(failure, saveFailed)
            } finally {
                saving = false
            }
        }
    }

    WavePage(stringResource(R.string.acc_add), PlanPageHead("", "", stringResource(R.string.acc_add_line)), scaffoldPadding, { if (!saving) onBack() },
        if (option == null) null else if (mine) stringResource(R.string.acc_save) else stringResource(R.string.acc_add_named, name),
        { option?.let { persist(it, true) } }, "add-account", actionEnabled = !loading && !saving && !badBalance) {
        item(key = "tiles") {
            val columns = if (planLargeText()) 2 else 3
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                (COMMON_KEYS.mapNotNull(byKey::get).map { it.reference.providerKey } + OTHERS).chunked(columns).forEach { row ->
                    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        row.forEach { key ->
                            val others = key == OTHERS
                            InstitutionTile(byKey[key], if (others) searching else !searching && picked == key, !saving, Modifier.weight(1f).fillMaxHeight()) {
                                searching = others
                                pick(if (others) null else key)
                            }
                        }
                        repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
        if (loading || saving) item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                LinearProgressIndicator(Modifier.fillMaxWidth())
                if (saving) Text(stringResource(R.string.acc_saving), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        error?.let { message -> item(key = "error") { Text(message, color = MaterialTheme.colorScheme.error) } }
        if (option != null) item(key = "form") {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                if (searching) PlanPageHeading(name) { TextButton({ pick(null) }) { Text(stringResource(R.string.acc_search)) } }
                if (option.requiresIdentifier) OutlinedTextField(number, { number = it; error = null }, Modifier.fillMaxWidth().testTag("account-number"),
                    enabled = !saving, singleLine = true, shape = MaterialTheme.shapes.medium,
                    label = { Text(stringResource(if (picked == PRIMARY_WALLET_KEY) R.string.acc_phone else R.string.acc_number)) },
                    supportingText = { Text(stringResource(R.string.acc_number_why) + " " + stringResource(R.string.acc_number_optional)) })
                if (!mine) OutlinedTextField(balance, { balance = it; error = null }, Modifier.fillMaxWidth().testTag("account-balance"),
                    enabled = !saving, singleLine = true, shape = MaterialTheme.shapes.medium, isError = badBalance,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), label = { Text(stringResource(R.string.acc_balance_now)) },
                    supportingText = { Text(stringResource(if (badBalance) R.string.acc_balance_invalid else R.string.acc_balance_later)) })
                if (mine && picked != PRIMARY_WALLET_KEY) TextButton({ removing = true }, enabled = !saving) {
                    Text(stringResource(R.string.acc_not_mine), color = MaterialTheme.colorScheme.error)
                }
            }
        }
        if (searching && option == null) {
            val found = FinancialInstitutionDirectory.search(query).sortedByDescending { it.reference.providerKey in owned }
            item(key = "search") {
                OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(), singleLine = true, shape = MaterialTheme.shapes.medium,
                    leadingIcon = { Icon(Icons.Rounded.Search, null) }, placeholder = { Text(stringResource(R.string.acc_search)) })
            }
            if (found.isEmpty()) item { Text(stringResource(R.string.acc_search_none), color = MaterialTheme.colorScheme.onSurfaceVariant) }
            itemsIndexed(found, key = { _, row -> row.reference.entityKey }) { index, row ->
                val key = row.reference.providerKey
                AccountRow(compactAccountLabel(row.reference.displayName), if (key in owned) stringResource(R.string.acc_yours)
                    else accountKind(row.reference.accountTypeHint), "", row.reference.displayName, index == found.lastIndex) { if (!saving) pick(key) }
            }
        }
    }
    if (removing && option != null) AlertDialog({ removing = false }, title = { Text(stringResource(R.string.acc_not_mine_title, name)) },
        text = { Text(stringResource(R.string.acc_not_mine_body)) },
        confirmButton = { TextButton({ removing = false; persist(option, false) }) { Text(stringResource(R.string.acc_remove)) } },
        dismissButton = { TextButton({ removing = false }) { Text(stringResource(R.string.acc_cancel)) } })
}

/** The account is already added when this runs, so a failure here must not undo or hide that. */
internal suspend fun saveOpeningBalance(context: android.content.Context, accountId: String?, minor: Long): Boolean = withContext(Dispatchers.IO) {
    try {
        val money = EverydayMoneyStore(context)
        val account = money.ownedAccounts().firstOrNull { it.id == accountId } ?: return@withContext false
        money.saveObservedBalance(account.id, minor, PaydaySnapshotStore.get(context).currentAccountSnapshot(account).balanceMinor)
        true
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        false
    }
}

@Composable
private fun InstitutionTile(option: FinancialInstitutionOption?, chosen: Boolean, enabled: Boolean, modifier: Modifier, onPick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Surface(selected = chosen, onClick = onPick, modifier = modifier, enabled = enabled, shape = MaterialTheme.shapes.medium,
        color = if (chosen) scheme.primaryContainer else scheme.surfaceVariant, contentColor = if (chosen) scheme.onPrimaryContainer else scheme.onSurface,
        border = if (chosen) BorderStroke(2.dp, scheme.primary) else null) {
        Column(Modifier.padding(horizontal = 6.dp, vertical = 14.dp), Arrangement.spacedBy(8.dp), Alignment.CenterHorizontally) {
            if (option == null) Icon(Icons.Rounded.MoreHoriz, null, Modifier.size(46.dp)) else AccountProviderMark(option.reference.displayName)
            Text(option?.let { shortAccountName(it.reference.displayName) } ?: stringResource(R.string.acc_others_tile),
                style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        }
    }
}
