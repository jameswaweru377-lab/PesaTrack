package com.kedevjimmy.pesatrack.ui.screens

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Eco
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.kedevjimmy.pesatrack.R
import com.kedevjimmy.pesatrack.data.local.DebtAccountSnapshot
import com.kedevjimmy.pesatrack.data.local.DebtStore
import com.kedevjimmy.pesatrack.data.local.FinancialUnderstandingStore
import com.kedevjimmy.pesatrack.data.local.LedgerUpdateBus
import com.kedevjimmy.pesatrack.data.local.MpesaServiceChoices
import com.kedevjimmy.pesatrack.data.local.StoredTransaction
import com.kedevjimmy.pesatrack.domain.everyday.EverydayMoneyPolicy
import com.kedevjimmy.pesatrack.domain.interpretation.FinancialProviderRegistry
import com.kedevjimmy.pesatrack.domain.model.MpesaService
import com.kedevjimmy.pesatrack.domain.model.MpesaServiceKind
import com.kedevjimmy.pesatrack.domain.model.UserFacingError
import com.kedevjimmy.pesatrack.ingestion.OwnedInstitutionActivityRefresher
import com.kedevjimmy.pesatrack.ui.theme.PesaDesignTokens
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Which services the person has: an account for those that hold money, a debt, or only a choice they made. */
internal data class MpesaServicesState(val accounts: Map<MpesaService, String> = emptyMap(),
    val debts: Map<MpesaService, DebtAccountSnapshot> = emptyMap(), val chosen: Set<MpesaService> = emptySet(), val notMine: Set<MpesaService> = emptySet()) {
    val added: Set<MpesaService> get() = accounts.keys + debts.keys + chosen
}

internal fun readMpesaServices(context: Context): MpesaServicesState {
    val owned = FinancialUnderstandingStore.get(context).ownedInstitutionSelections()
    val debts = DebtStore.get(context).accounts().filter { it.isActive }
    val choices = MpesaServiceChoices(context)
    fun <T : Any> each(kind: MpesaServiceKind, find: (MpesaService) -> T?) =
        MpesaService.entries.filter { it.kind == kind }.mapNotNull { service -> find(service)?.let { service to it } }.toMap()
    return MpesaServicesState(
        each(MpesaServiceKind.MONEY) { service -> service.providerKeys.firstNotNullOfOrNull { key -> owned.firstOrNull { it.providerKey == key }?.accountId } },
        each(MpesaServiceKind.DEBT) { service -> debts.firstOrNull { it.providerKey in service.providerKeys || it.name.contains(service.title, true) } },
        // Only an account says that a person has a service that holds money.
        choices.chosen().filterTo(linkedSetOf()) { it.kind != MpesaServiceKind.MONEY }, choices.notMine())
}

/** The service named most often in payments that the person has not answered about, with how many payments name it. */
internal fun mpesaServiceToAsk(rows: List<StoredTransaction>, state: MpesaServicesState): Pair<MpesaService, Int>? =
    rows.mapNotNull { MpesaService.namedIn(it.counterparty) }.filter { it !in state.added && it !in state.notMine }
        .groupingBy { it }.eachCount().maxByOrNull { it.value }?.toPair()

internal fun mpesaServiceLine(service: MpesaService): Int = when (service) {
    MpesaService.ZIIDI -> R.string.acc_fund
    MpesaService.ZIIDI_SHARIAH -> R.string.svc_shariah
    MpesaService.MSHWARI -> R.string.svc_mshwari
    MpesaService.KCB_MPESA -> R.string.acc_savings
    MpesaService.POCHI -> R.string.svc_pochi
    MpesaService.MALI -> R.string.svc_mali
    MpesaService.ZIIDI_TRADER -> R.string.svc_trader
    MpesaService.FULIZA -> R.string.svc_fuliza
    MpesaService.FARAJA -> R.string.svc_faraja
    MpesaService.RATIBA -> R.string.svc_ratiba
    MpesaService.SHIRIKI_PAY -> R.string.svc_shiriki
    MpesaService.MPESA_GO -> R.string.svc_go
    MpesaService.TUNZA_MAPATO -> R.string.svc_tunza
}

private fun kindHeading(kind: MpesaServiceKind): Int = when (kind) {
    MpesaServiceKind.MONEY -> R.string.svc_holds_money
    MpesaServiceKind.SHARES -> R.string.svc_holds_shares
    MpesaServiceKind.DEBT -> R.string.svc_pay_back
    MpesaServiceKind.HELPER -> R.string.svc_helpers
}

/** Every M-Pesa service in one market, and the page that adds one. [startId] opens one straight away. */
@Composable
fun MpesaServicesScreen(padding: PaddingValues, startId: String?, onBack: () -> Unit, onAccount: (String) -> Unit, onDebts: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val revision by LedgerUpdateBus.state.collectAsState()
    var state by remember { mutableStateOf<MpesaServicesState?>(null) }
    var picked by rememberSaveable { mutableStateOf(startId) }
    var amount by rememberSaveable { mutableStateOf("") }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val loadFailed = stringResource(R.string.acc_load_failed)
    LaunchedEffect(revision.revision) {
        try { state = withContext(Dispatchers.IO) { readMpesaServices(context) } }
        catch (cancelled: CancellationException) { throw cancelled }
        catch (_: Exception) { error = loadFailed }
    }
    val service = MpesaService.byId(picked)
    val leave = { if (startId != null || service == null) onBack() else { picked = null; amount = ""; error = null } }
    if (service == null) {
        ServiceMarket(padding, state, error, onBack) { chosen ->
            val account = state?.accounts?.get(chosen)
            when {
                account != null -> onAccount(account)
                state?.debts?.containsKey(chosen) == true -> onDebts()
                else -> { picked = chosen.id; amount = ""; error = null }
            }
        }
        return
    }
    BackHandler { if (!saving) leave() }
    val typed = amount.takeIf { it.isNotBlank() }?.let(EverydayMoneyPolicy::money)
    val saveFailed = stringResource(R.string.acc_save_failed, service.title)
    val balanceFailed = stringResource(R.string.acc_balance_failed, service.title)
    fun save(uses: Boolean) {
        if (saving) return
        saving = true
        error = null
        scope.launch {
            try {
                if (withContext(Dispatchers.IO) { saveMpesaService(context, service, uses, typed) }) leave() else error = balanceFailed
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                error = UserFacingError.message(failure, saveFailed)
            } finally {
                saving = false
            }
        }
    }
    ServiceForm(service, state?.let { service in it.added }, amount, amount.isNotBlank() && (typed == null || typed < 0L), saving, error, padding,
        { if (!saving) leave() }, { amount = it; error = null }, ::save)
}

/** False when the service was added but its amount could not be saved. */
internal suspend fun saveMpesaService(context: Context, service: MpesaService, uses: Boolean, amountMinor: Long?): Boolean {
    val reference = service.providerKeys.firstOrNull()?.let(FinancialProviderRegistry::referenceForProviderKey)
    var amountSaved = true
    if (uses && service.kind == MpesaServiceKind.MONEY) {
        val accountId = checkNotNull(FinancialUnderstandingStore.get(context).setInstitutionOwned(checkNotNull(reference)))
        if (amountMinor != null) amountSaved = saveOpeningBalance(context, accountId, amountMinor)
        // Past messages are read again only for a service whose messages can already be told apart.
        if (FinancialProviderRegistry.resolveAccount(service.title).providerKey == reference.providerKey)
            OwnedInstitutionActivityRefresher(context).refresh(setOf(reference.entityKey))
    }
    if (uses && service.kind == MpesaServiceKind.DEBT && amountMinor != null) {
        DebtStore.get(context).recordObservedOutstanding(checkNotNull(reference), amountMinor, System.currentTimeMillis())
        LedgerUpdateBus.notifyChanged()
    }
    if (!uses && service.kind == MpesaServiceKind.MONEY) FinancialUnderstandingStore.get(context).run {
        service.providerKeys.mapNotNull(FinancialProviderRegistry::referenceForProviderKey).forEach { markEntityExternal(it.entityKey) }
    }
    MpesaServiceChoices(context).set(service, uses)
    return amountSaved
}

@Composable
private fun ServiceMarket(padding: PaddingValues, state: MpesaServicesState?, error: String?, onBack: () -> Unit, onOpen: (MpesaService) -> Unit) =
    WavePage(stringResource(R.string.svc_add), PlanPageHead("", "", stringResource(R.string.svc_which)), padding, onBack, null, {}, "mpesa-services",
        scene = { MarketScene() }) {
        if (error != null) item(key = "error") { Text(error, color = MaterialTheme.colorScheme.error) }
        if (state == null) {
            if (error == null) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
            return@WavePage
        }
        MpesaServiceKind.entries.forEach { kind -> item(key = kind.name) {
            Column {
                PlanPageHeading(stringResource(kindHeading(kind)))
                if (kind == MpesaServiceKind.HELPER) Text(stringResource(R.string.svc_helpers_line), color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium)
                val services = MpesaService.entries.filter { it.kind == kind }
                services.forEachIndexed { index, service ->
                    val open = { onOpen(service) }
                    AccountRow(service.title, stringResource(mpesaServiceLine(service)),
                        if (service in state.added) stringResource(R.string.svc_added) else "", last = index == services.lastIndex, valueColor = planGood(),
                        action = if (service in state.added) null else stringResource(R.string.svc_add_short) to open, onOpen = open)
                }
            }
        } }
        item(key = "other") { Text(stringResource(R.string.svc_other), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium) }
    }

/** Four stalls with the kind of service each one sells. Decoration: the same kinds are the headings below. */
@Composable
private fun MarketScene() = Column(Modifier.clearAndSetSemantics {}) {
    WaveScene(R.drawable.services_market, groundFrom = 106, wide = true)
    Row(Modifier.fillMaxWidth().background(PesaDesignTokens.streetGround).padding(bottom = 12.dp)) {
        listOf(R.string.acc_savings, R.string.svc_shares, R.string.acc_to_pay_back, R.string.svc_helpers).forEach {
            ArtText(stringResource(it), 12.dp, PesaDesignTokens.waveOnHeader, Modifier.weight(1f), TextAlign.Center)
        }
    }
}

@Composable
private fun ServiceForm(service: MpesaService, added: Boolean?, amount: String, badAmount: Boolean, saving: Boolean, error: String?, padding: PaddingValues,
    onBack: () -> Unit, onAmount: (String) -> Unit, onSave: (Boolean) -> Unit) {
    val name = service.title
    val holds = service.kind == MpesaServiceKind.MONEY || service.kind == MpesaServiceKind.DEBT
    WavePage(if (added == true) name else stringResource(R.string.acc_add_named, name), PlanPageHead("", "", stringResource(mpesaServiceLine(service))), padding, onBack,
        if (added == false) stringResource(R.string.acc_add_named, name) else null, { onSave(true) }, "mpesa-service", actionEnabled = !saving && !badAmount,
        scene = { when (service.kind) {
            MpesaServiceKind.MONEY -> WaveScene(R.drawable.services_jar)
            MpesaServiceKind.HELPER -> WaveScene(R.drawable.services_clock)
            else -> WaveScene(R.drawable.services_market, groundFrom = 106, wide = true)
        } }) {
        if (saving || added == null && error == null) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
        if (error != null) item(key = "error") { Text(error, color = MaterialTheme.colorScheme.error) }
        if (added == false && holds) item(key = "amount") {
            OutlinedTextField(amount, onAmount, Modifier.fillMaxWidth().testTag("service-amount"), enabled = !saving, singleLine = true,
                shape = MaterialTheme.shapes.medium, isError = badAmount, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                label = { Text(stringResource(if (service.kind == MpesaServiceKind.DEBT) R.string.svc_owe_now else R.string.acc_balance_now)) },
                supportingText = { Text(if (badAmount) stringResource(R.string.acc_balance_invalid) else stringResource(R.string.svc_amount_help, name)) })
        }
        if (service.kind == MpesaServiceKind.HELPER) item(key = "none") {
            SoftCard {
                Icon(Icons.Rounded.Check, null, tint = MaterialTheme.colorScheme.primary)
                CardWords(stringResource(R.string.svc_no_balance), stringResource(R.string.svc_no_balance_line, name))
            }
        }
        item(key = "changes") {
            Column {
                PlanPageHeading(stringResource(R.string.svc_changes))
                val changes = serviceChanges(service)
                changes.forEachIndexed { index, (icon, text) -> ChangeRow(icon, stringResource(text, name), index == changes.lastIndex) }
            }
        }
        if (added == true && service.kind != MpesaServiceKind.MONEY) item(key = "stop") {
            SoftButton(stringResource(R.string.svc_not_used), Modifier.fillMaxWidth(), enabled = !saving) { onSave(false) }
        }
    }
}

/** What adding a service does today. Nothing here may promise more than the app can do. */
private fun serviceChanges(service: MpesaService): List<Pair<ImageVector, Int>> = when (service.kind) {
    MpesaServiceKind.MONEY -> listOf(Icons.Rounded.SwapHoriz to R.string.svc_money_out, Icons.Rounded.SwapHoriz to R.string.svc_money_back) +
        // M-Shwari and KCB M-Pesa messages are already told apart.
        if (FinancialProviderRegistry.resolveAccount(service.title).providerKey in service.providerKeys) emptyList()
        else listOf(Icons.Rounded.Eco to R.string.svc_money_earned, Icons.Rounded.Info to R.string.svc_money_by_hand)
    MpesaServiceKind.SHARES -> listOf(Icons.Rounded.SwapHoriz to R.string.svc_shares_bought, Icons.Rounded.Eco to R.string.svc_shares_price)
    MpesaServiceKind.DEBT -> listOf(Icons.Rounded.SwapHoriz to R.string.svc_debt_borrowed, Icons.Rounded.Check to R.string.svc_debt_listed)
    MpesaServiceKind.HELPER -> listOf(Icons.Rounded.Check to R.string.svc_helper_spending, Icons.Rounded.Info to R.string.svc_helper_listed)
}

@Composable
private fun ChangeRow(icon: ImageVector, text: String, last: Boolean) = Column {
    Row(Modifier.fillMaxWidth().heightIn(min = PesaDesignTokens.bottomBarHeight).padding(vertical = 8.dp), Arrangement.spacedBy(PesaDesignTokens.sectionGap),
        Alignment.CenterVertically) {
        RoundMark(icon)
        Text(text, Modifier.weight(1f), MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.bodyLarge)
    }
    if (!last) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
}

/** The dashed way in, under what is already inside M-Pesa. */
@Composable
internal fun AddServicesButton(onClick: () -> Unit) {
    val colour = MaterialTheme.colorScheme.primary
    TextButton(onClick, Modifier.fillMaxWidth().padding(top = 6.dp).heightIn(min = 60.dp).drawBehind {
        drawRoundRect(colour, cornerRadius = CornerRadius(18.dp.toPx()), style = Stroke(2.dp.toPx(),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 5.dp.toPx()))))
    }, shape = MaterialTheme.shapes.medium) {
        Icon(Icons.Rounded.Add, null)
        Text(stringResource(R.string.svc_add), Modifier.padding(start = 8.dp), fontWeight = FontWeight.Bold)
    }
}

/** Asks about a service that payments name. Nothing is added until the person says yes. */
@Composable
internal fun ServiceQuestion(service: MpesaService, payments: Int, onNo: () -> Unit, onYes: () -> Unit) = SoftCard {
    Column(Modifier.weight(1f), Arrangement.spacedBy(14.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(PesaDesignTokens.sectionGap), verticalAlignment = Alignment.CenterVertically) {
            AccountProviderMark(service.title)
            CardWords(stringResource(R.string.svc_yours, service.title), pluralStringResource(R.plurals.svc_found, payments, payments))
        }
        Button(onYes, Modifier.fillMaxWidth().heightIn(min = 48.dp), shape = MaterialTheme.shapes.medium) { Text(stringResource(R.string.svc_yes), fontWeight = FontWeight.Bold) }
        TextButton(onNo, Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text(stringResource(R.string.svc_no), fontWeight = FontWeight.Bold) }
    }
}

/** What went in and out of a service this month. Only moves count: what it earned is money in, not money put in. */
@Composable
internal fun PutInTookOut(flow: AccountFlow?, hidden: Boolean) {
    val most = maxOf(flow?.inMinor ?: 0L, flow?.outMinor ?: 0L)
    @Composable fun tile(label: Int, minor: Long?, modifier: Modifier) = Surface(modifier, color = MaterialTheme.colorScheme.surfaceVariant, shape = MaterialTheme.shapes.large) {
        Column(Modifier.padding(PesaDesignTokens.cardContentPadding), Arrangement.spacedBy(4.dp)) {
            Text(stringResource(label), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
            Text(minor?.let { shownMoney(it, hidden) } ?: stringResource(R.string.acc_unknown), color = MaterialTheme.colorScheme.onSurface,
                style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            // The bar would give away a hidden amount.
            if (!hidden) LinearProgressIndicator({ if (most == 0L) 0f else (minor ?: 0L).toFloat() / most },
                Modifier.fillMaxWidth().padding(top = 4.dp).clearAndSetSemantics {}, drawStopIndicator = {})
        }
    }
    if (planLargeText()) Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        tile(R.string.svc_put_in, flow?.inMinor, Modifier.fillMaxWidth()); tile(R.string.svc_took_out, flow?.outMinor, Modifier.fillMaxWidth())
    } else Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        tile(R.string.svc_put_in, flow?.inMinor, Modifier.weight(1f)); tile(R.string.svc_took_out, flow?.outMinor, Modifier.weight(1f))
    }
}
