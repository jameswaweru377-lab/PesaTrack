package com.kedevjimmy.pesatrack.ui.screens

import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kedevjimmy.pesatrack.R
import com.kedevjimmy.pesatrack.data.local.LedgerUpdateBus
import com.kedevjimmy.pesatrack.domain.model.KesMoneyFormat
import com.kedevjimmy.pesatrack.domain.rules.BalanceGap
import com.kedevjimmy.pesatrack.ingestion.MoneyCheck
import com.kedevjimmy.pesatrack.ingestion.MoneyCheckReader
import com.kedevjimmy.pesatrack.ingestion.SkippedMessage
import com.kedevjimmy.pesatrack.ui.theme.PesaDesignTokens
import kotlin.math.abs
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal suspend fun readMoneyCheck(context: Context): MoneyCheck = withContext(Dispatchers.IO) {
    MoneyCheckReader(context).read(System.currentTimeMillis()) { !isActive }.also { ensureActive() }
}

/** What Home warns about, or null when everything adds up or the check could not be made. */
@Composable
internal fun rememberHomeMoneyCheck(revision: Long, ready: Boolean): MoneyCheck? {
    val context = LocalContext.current
    val returns = returnsToPage()
    var check by remember { mutableStateOf<MoneyCheck?>(null) }
    LaunchedEffect(revision, ready, returns) {
        if (!ready) return@LaunchedEffect
        // Messages often come in bursts, and Home itself comes first.
        delay(800)
        check = try { readMoneyCheck(context) } catch (cancelled: CancellationException) { throw cancelled } catch (_: Exception) { null }
    }
    return check?.takeIf { found -> found.gaps.isNotEmpty() || found.skipped.any { it.setAside } }
}

@Composable
internal fun HomeMoneyCheckCard(found: MoneyCheck, hidden: Boolean, onOpen: () -> Unit) = SoftCard(onClick = onOpen) {
    val scheme = MaterialTheme.colorScheme
    val gaps = found.gaps
    val notSaved = found.skipped.count { it.setAside }
    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(if (gaps.isEmpty()) pluralStringResource(R.plurals.check_not_saved, notSaved, notSaved)
            else if (gaps.size == 1) stringResource(R.string.check_home_one, gapAmount(gaps.single(), hidden))
            else pluralStringResource(R.plurals.check_home_many, gaps.size, gaps.size),
            color = scheme.onSurface, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Text(stringResource(R.string.check_home_line), color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
        Text(stringResource(R.string.check_home_open), Modifier.padding(top = 4.dp), color = scheme.primary,
            style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun gapAmount(gap: BalanceGap, hidden: Boolean) = if (hidden) PLAN_MASK else KesMoneyFormat.amount(abs(gap.differenceMinor))

/** Balances that do not add up, and money messages that could not be read. Only "Add it" changes a record. */
@Composable
fun MoneyCheckScreen(padding: PaddingValues, onBack: () -> Unit) {
    val context = LocalContext.current
    val revision by LedgerUpdateBus.state.collectAsState()
    var check by remember { mutableStateOf<MoneyCheck?>(null) }
    var failed by remember { mutableStateOf(false) }
    var again by remember { mutableIntStateOf(0) }
    val hidden = balanceMaskState().value
    var adding by remember { mutableStateOf<BalanceGap?>(null) }
    LaunchedEffect(revision.revision, again) {
        failed = false
        try { check = readMoneyCheck(context) } catch (cancelled: CancellationException) { throw cancelled } catch (_: Exception) { failed = true }
    }
    val hide = { key: String -> MoneyCheckReader(context).hide(key); again++ }
    val found = check
    val near = found?.gaps.orEmpty().associateWith { found!!.near(it) }
    val others = found?.skipped.orEmpty().filter { message -> near.values.none { message in it } }
    WavePage(stringResource(R.string.check_title), PlanPageHead("", "", stringResource(R.string.check_head, MoneyCheckReader.DAYS)), padding, onBack,
        null, {}, "money-check-list") {
        when {
            failed -> item {
                Column {
                    Text(stringResource(R.string.check_failed), color = MaterialTheme.colorScheme.error)
                    TextButton({ again++ }) { Text(stringResource(R.string.planning_again)) }
                }
            }
            found == null -> item { Quiet(stringResource(R.string.check_reading)) }
            near.isEmpty() && others.isEmpty() -> item {
                Text(stringResource(if (found.balancesCompared < 2) R.string.check_too_few else R.string.check_fine),
                    color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.titleMedium)
            }
        }
        if (near.isNotEmpty()) {
            item { PlanPageHeading(stringResource(R.string.check_gaps)) }
            items(near.entries.toList(), key = { it.key.key }) { (gap, messages) ->
                GapCard(gap, messages, hidden, if (found!!.canAdd && messages.none { it.setAside }) ({ adding = gap }) else null) { hide(gap.key); messages.forEach { hide(it.key) } }
            }
        }
        if (others.isNotEmpty()) {
            item { PlanPageHeading(stringResource(R.string.check_skipped)) }
            items(others, key = { it.key }) { message ->
                SoftCard { Column(Modifier.weight(1f)) { MessageWords(message, hidden); Sorted { hide(message.key) } } }
            }
        }
        if (found != null && !found.messagesRead) item { Quiet(stringResource(R.string.check_no_access)) }
        if (near.isNotEmpty() || others.isNotEmpty()) item { Quiet(stringResource(R.string.check_note)) }
    }
    adding?.let { gap -> AddMissing(gap, hidden, { near[gap].orEmpty().forEach { hide(it.key) } }) { adding = null } }
}

/** One question, because the amount, the account and the time are already known. */
@Composable
private fun AddMissing(gap: BalanceGap, hidden: Boolean, onAdded: () -> Unit, onDone: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var name by rememberSaveable { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    AlertDialog({ if (!busy) onDone() }, title = { Text(stringResource(if (gap.differenceMinor < 0L) R.string.check_who_out else R.string.check_who_in)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Quiet(stringResource(R.string.check_add_line, gapAmount(gap, hidden), planDate(gap.toEpochMs, WHEN)))
                OutlinedTextField(name, { name = it.take(80) }, Modifier.fillMaxWidth(), singleLine = true, label = { Text(stringResource(R.string.check_name)) })
                if (failed) Text(stringResource(R.string.check_add_failed), color = MaterialTheme.colorScheme.error)
            }
        },
        confirmButton = {
            TextButton({
                busy = true; failed = false
                scope.launch {
                    try { withContext(Dispatchers.IO) { MoneyCheckReader(context).add(gap, name) }; onAdded(); onDone() }
                    catch (cancelled: CancellationException) { throw cancelled }
                    catch (_: Exception) { failed = true; busy = false }
                }
            }, enabled = name.isNotBlank() && !busy) { Text(stringResource(R.string.check_save)) }
        },
        dismissButton = { TextButton(onDone, enabled = !busy) { Text(stringResource(R.string.acc_cancel)) } })
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GapCard(gap: BalanceGap, messages: List<SkippedMessage>, hidden: Boolean, onAdd: (() -> Unit)?, onSorted: () -> Unit) = SoftCard {
    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(if (gap.differenceMinor < 0L) R.string.check_left else R.string.check_came, gapAmount(gap, hidden)),
            Modifier.semantics { heading() }, color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Quiet(stringResource(R.string.check_between, planDate(gap.fromEpochMs, WHEN), planDate(gap.toEpochMs, WHEN)))
        if (messages.isEmpty()) Quiet(stringResource(R.string.check_no_message))
        messages.forEach { HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant); MessageWords(it, hidden) }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(16.dp), itemVerticalAlignment = Alignment.CenterVertically) {
            if (onAdd != null) Button(onAdd, Modifier.heightIn(min = PesaDesignTokens.minimumTouchTarget)) { Text(stringResource(R.string.check_add)) }
            Sorted(onSorted)
        }
    }
}

/** The words exactly as they came. They hold a balance, so they wait for a tap while amounts are hidden. */
@Composable
private fun MessageWords(message: SkippedMessage, hidden: Boolean) {
    var open by rememberSaveable(message.key, hidden) { mutableStateOf(!hidden) }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(stringResource(R.string.check_message, message.sender, planDate(message.atEpochMs, WHEN)), color = MaterialTheme.colorScheme.onSurface,
            style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        if (message.setAside) Quiet(stringResource(R.string.check_set_aside))
        if (open) SelectionContainer { Text(message.body, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium) }
        else TextButton({ open = true }, Modifier.heightIn(min = PesaDesignTokens.minimumTouchTarget)) { Text(stringResource(R.string.check_show)) }
    }
}

@Composable
private fun Sorted(onClick: () -> Unit) =
    TextButton(onClick, Modifier.heightIn(min = PesaDesignTokens.minimumTouchTarget), contentPadding = PaddingValues(0.dp)) { Text(stringResource(R.string.check_sorted)) }

@Composable
private fun Quiet(text: String) = Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)

private const val WHEN = "d MMM, h:mm a"
