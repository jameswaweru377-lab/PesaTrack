package com.kedevjimmy.pesatrack.ui.screens

import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.kedevjimmy.pesatrack.R
import com.kedevjimmy.pesatrack.data.local.CategoryKind
import com.kedevjimmy.pesatrack.data.local.CategoryStore
import com.kedevjimmy.pesatrack.data.local.LearntName
import com.kedevjimmy.pesatrack.data.local.LearntNames
import com.kedevjimmy.pesatrack.data.local.LearntPayment
import com.kedevjimmy.pesatrack.data.local.SortUndo
import com.kedevjimmy.pesatrack.domain.learning.PersonalLearningPolicy
import com.kedevjimmy.pesatrack.domain.model.KesMoneyFormat
import com.kedevjimmy.pesatrack.domain.model.MoneyDirection
import com.kedevjimmy.pesatrack.ui.theme.PesaDesignTokens
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The groups a name can go to, and whether saved statements will follow. */
internal data class LearntChoices(val groups: List<Pair<String, String>>, val statementsFollow: Boolean)

internal fun readLearntChoices(context: Context) = LearntChoices(
    CategoryStore.get(context).all().filter { it.kind == CategoryKind.EXPENSE && PersonalLearningPolicy.isLearnableCategory(it.id, MoneyDirection.EXPENSE) }
        .map { it.id to it.label },
    LearntNames(context).statementsFollow())

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LearntNameSheet(name: LearntName, onDismiss: () -> Unit, onDone: (LearntDone) -> Unit) {
    val context = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    val hidden by balanceMaskState()
    var choices by remember { mutableStateOf<LearntChoices?>(null) }
    var changing by remember(name.id) { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        try { choices = withContext(Dispatchers.IO) { readLearntChoices(context) } }
        catch (cancelled: CancellationException) { throw cancelled } catch (_: Exception) { failed = true }
    }
    fun run(title: String, line: (SortUndo) -> String, work: () -> SortUndo?) {
        if (busy) return
        busy = true; failed = false
        scope.launch {
            val undo = try { withContext(Dispatchers.IO) { work() } }
                catch (cancelled: CancellationException) { throw cancelled } catch (_: Exception) { null }
            busy = false
            if (undo == null) failed = true else onDone(LearntDone(title, line(undo), undo))
        }
    }
    val forgotten = stringResource(R.string.learnt_forgotten, name.name)
    val unchanged = stringResource(R.string.learnt_unchanged)
    val changedTitle = stringResource(R.string.learnt_changed)
    val resources = LocalContext.current.resources
    ModalBottomSheet(onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = MaterialTheme.colorScheme.background) {
        val ready = choices
        if (changing && ready != null) LearntChange(name, ready, busy, failed, { changing = false; failed = false }) { id, label, oldToo ->
            run(changedTitle.format(name.name, label), { undo -> if (undo.changed == 0) unchanged else resources.getQuantityString(R.plurals.learnt_moved, undo.changed, undo.changed) }) { LearntNames(context).change(name.id, id, oldToo) }
        } else LearntDetails(name, hidden, ready != null && !busy, failed, { run(forgotten, { unchanged }) { LearntNames(context).forget(name.id) } }) { changing = true }
    }
}

@Composable
private fun SheetColumn(content: @Composable ColumnScope.() -> Unit) = Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
    .padding(horizontal = PesaDesignTokens.screenHorizontalPadding).padding(bottom = 24.dp), Arrangement.spacedBy(16.dp), content = content)

@Composable
private fun LearntHead(name: LearntName, line: String) = Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
    CategoryMark(categoryIconVisual(name.group))
    Column(Modifier.weight(1f)) {
        Text(name.name, Modifier.semantics { heading() }, MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.ExtraBold)
        Text(line, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
    }
}

/** What a name has sorted, and the two ways to put it right. */
@Composable
internal fun LearntDetails(name: LearntName, hidden: Boolean, enabled: Boolean, failed: Boolean, onForget: () -> Unit, onChange: () -> Unit) = SheetColumn {
    val scheme = MaterialTheme.colorScheme
    var all by remember(name.id) { mutableStateOf(false) }
    val goes = stringResource(R.string.learnt_goes, name.group)
    LearntHead(name, if (name.phone == null || name.phone == name.name) goes else stringResource(R.string.learnt_with_phone, goes, name.phone))
    if (name.payments.isEmpty()) Text(stringResource(R.string.learnt_sorted_none), color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
    else {
        PlanPageHeading(stringResource(R.string.learnt_payments)) {
            if (!all && name.payments.size > FEW) TextButton({ all = true }) { Text(stringResource(R.string.learnt_all, name.payments.size), fontWeight = FontWeight.Bold) }
        }
        Surface(Modifier.fillMaxWidth(), MaterialTheme.shapes.large, scheme.surfaceVariant) {
            Column(Modifier.padding(horizontal = 16.dp)) {
                val shown = if (all) name.payments else name.payments.take(FEW)
                shown.forEachIndexed { index, payment ->
                    LearntPaymentLine(payment, hidden)
                    if (index != shown.lastIndex) HorizontalDivider(color = scheme.outlineVariant)
                }
            }
        }
    }
    if (failed) Text(stringResource(R.string.learnt_not_saved), color = scheme.error)
    LearntButtons(stringResource(R.string.learnt_forget), enabled, onForget, stringResource(R.string.learnt_change), enabled, onChange)
}

private const val FEW = 3

@Composable
private fun LearntPaymentLine(payment: LearntPayment, hidden: Boolean) = FlowRow(Modifier.fillMaxWidth().padding(vertical = 12.dp), Arrangement.SpaceBetween) {
    val scheme = MaterialTheme.colorScheme
    Text(loanDay(payment.atEpochMs), Modifier.padding(end = 8.dp), scheme.onSurface, style = MaterialTheme.typography.bodyLarge)
    Text(if (hidden) PLAN_MASK else KesMoneyFormat.number(payment.amountMinor), color = scheme.onSurface, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
}

/** Picks another group. Old payments stay where they are unless the person asks for them too. */
@Composable
internal fun LearntChange(name: LearntName, choices: LearntChoices, busy: Boolean, failed: Boolean, onCancel: () -> Unit, onSave: (String, String, Boolean) -> Unit) = SheetColumn {
    val scheme = MaterialTheme.colorScheme
    var chosen by remember(name.id) { mutableStateOf<String?>(null) }
    var all by remember(name.id) { mutableStateOf(false) }
    var oldToo by remember(name.id) { mutableStateOf(false) }
    val labels = choices.groups.toMap()
    val quick = slideTileIds(null, name.groupId, choices.groups.map { it.first }).take(5)
    val others = choices.groups.filter { it.first != name.groupId }
    LearntHead(name, stringResource(R.string.learnt_where, name.group))
    FlowRow(Modifier.fillMaxWidth().selectableGroup(), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp)) {
        (if (all) others.map { it.first } else quick).forEach { id ->
            val label = labels.getValue(id)
            LearntGroup(label, categoryIconVisual(label).icon, categoryTint(label), id == chosen, !busy) { chosen = id }
        }
        if (!all && others.size > quick.size) TextButton({ all = true }, Modifier.heightIn(min = PesaDesignTokens.minimumTouchTarget), enabled = !busy) {
            Icon(Icons.Rounded.Add, null, Modifier.size(20.dp)); Spacer(Modifier.width(8.dp)); Text(stringResource(R.string.det_more), fontWeight = FontWeight.Bold)
        }
    }
    val old = name.payments.count { it.canMove }
    if (old > 0) Surface(Modifier.fillMaxWidth(), MaterialTheme.shapes.large, scheme.surfaceVariant) {
        Column(Modifier.selectableGroup()) {
            LearntOption(stringResource(R.string.learnt_only_new), stringResource(R.string.learnt_only_new_line), !oldToo, !busy) { oldToo = false }
            HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = scheme.outlineVariant)
            LearntOption(pluralStringResource(R.plurals.learnt_old_too, old, old), stringResource(R.string.learnt_old_too_line), oldToo, !busy) { oldToo = true }
        }
    }
    if (choices.statementsFollow) Text(stringResource(R.string.learnt_statements), color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
    if (failed) Text(stringResource(R.string.learnt_not_saved), color = scheme.error)
    LearntButtons(stringResource(R.string.acc_cancel), !busy, onCancel, stringResource(R.string.check_save), chosen != null && !busy) {
        chosen?.let { onSave(it, labels.getValue(it), oldToo) }
    }
}

@Composable
private fun LearntGroup(label: String, icon: ImageVector, tint: Color, chosen: Boolean, enabled: Boolean, onChoose: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Surface(Modifier.selectable(chosen, enabled = enabled, role = Role.RadioButton, onClick = onChoose), MaterialTheme.shapes.medium,
        if (chosen) scheme.primary else scheme.surfaceVariant) {
        Row(Modifier.heightIn(min = PesaDesignTokens.minimumTouchTarget).padding(horizontal = 12.dp, vertical = 8.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
            Icon(icon, null, Modifier.size(20.dp), tint = if (chosen) scheme.onPrimary else tint)
            Text(label, color = if (chosen) scheme.onPrimary else scheme.onSurface, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun LearntOption(title: String, line: String, chosen: Boolean, enabled: Boolean, onChoose: () -> Unit) =
    Row(Modifier.fillMaxWidth().selectable(chosen, enabled = enabled, role = Role.RadioButton, onClick = onChoose)
        .heightIn(min = 62.dp).padding(horizontal = 16.dp, vertical = 8.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        CardWords(title, line)
        RadioButton(chosen, onClick = null, enabled = enabled)
    }

@Composable
private fun LearntButtons(quiet: String, quietEnabled: Boolean, onQuiet: () -> Unit, main: String, mainEnabled: Boolean, onMain: () -> Unit) {
    val button = @Composable { modifier: Modifier ->
        Button(onMain, modifier.heightIn(min = 54.dp), mainEnabled, MaterialTheme.shapes.medium) { Text(main, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center) }
    }
    if (planLargeText()) Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { button(Modifier.fillMaxWidth()); SoftButton(quiet, Modifier.fillMaxWidth(), quietEnabled, onQuiet) }
    else Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { SoftButton(quiet, Modifier.weight(1f), quietEnabled, onQuiet); button(Modifier.weight(1f)) }
}
