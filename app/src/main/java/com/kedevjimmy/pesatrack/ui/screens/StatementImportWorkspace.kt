package com.kedevjimmy.pesatrack.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PriorityHigh
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.foundation.layout.size
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.compose.ui.window.SecureFlagPolicy
import androidx.core.view.WindowCompat
import com.kedevjimmy.pesatrack.R
import com.kedevjimmy.pesatrack.ui.theme.PesaDesignTokens

/** The full-screen frame for bringing in a paper. It cannot be closed while a paper is being read or saved. */
@Composable
internal fun StatementImportWorkspace(busy: Boolean, onDismiss: () -> Unit, typingPassword: Boolean = false, content: @Composable (PaddingValues) -> Unit) {
    val capture = rememberCaptureAwareDialogPolicy()
    // A password is never captured, whatever the person chose for the rest of the app.
    val securePolicy = if (typingPassword) SecureFlagPolicy.SecureOn else capture
    Dialog(onDismissRequest = { if (!busy) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false, securePolicy = securePolicy)) {
        val view = LocalView.current
        SideEffect { (view.parent as? DialogWindowProvider)?.window?.let { WindowCompat.getInsetsController(it, view).isAppearanceLightStatusBars = false } }
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) { content(WindowInsets.systemBars.asPaddingValues()) }
    }
}

@Composable
internal fun ReadingPaper() = Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    LinearProgressIndicator(Modifier.fillMaxWidth())
    QuietText(stringResource(R.string.stm_reading))
}

/** What a paper says about itself before it is saved. [limited] papers can only be kept apart. */
internal data class PaperCheck(val account: String, val lines: Int, val dates: String, val moneyIn: String, val moneyOut: String, val stamped: Boolean, val limited: Boolean,
    val warnings: List<String>, val notes: List<String>)

/** What adding the paper's payments to Activity would do. */
internal data class ActivityCheck(val there: Int, val maybe: Int, val missing: Int)

/**
 * What was read, what is new, and what Activity still misses. Nothing is saved before a button is pressed.
 * [activity] is null when this paper's payments cannot go to Activity.
 */
@Composable
internal fun CheckPaperPage(check: PaperCheck, repeats: Int, activity: ActivityCheck?, busy: Boolean, message: String?, padding: PaddingValues, onCancel: () -> Unit,
    onSave: () -> Unit, onSaveAndAdd: () -> Unit, onChoose: () -> Unit, line: @Composable (Int) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val adds = activity != null && activity.missing + activity.maybe > 0
    WavePage(stringResource(R.string.stm_check_title), PlanPageHead("", "", ""), padding, { if (!busy) onCancel() }, when {
        check.limited -> stringResource(R.string.stm_keep_apart)
        !adds -> stringResource(R.string.stm_save_paper)
        activity.missing > 0 -> stringResource(R.string.stm_save_add, activity.missing)
        else -> stringResource(R.string.stm_save_look, activity.maybe)
    }, if (adds) onSaveAndAdd else onSave, "statement-check", actionEnabled = !busy, other = if (adds) stringResource(R.string.stm_save_only) to { if (!busy) onSave() } else null,
        beside = { AccountProviderMark(check.account) }, above = {
            Text(stringResource(R.string.stm_paper_line, shortAccountName(check.account), pluralStringResource(R.plurals.stm_lines, check.lines, check.lines)), color = PesaDesignTokens.waveOnHeader,
                style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text(check.dates, color = PesaDesignTokens.waveOnHeaderMuted, style = MaterialTheme.typography.bodyMedium)
        }) {
        if (message != null) item(key = "message") { ProfileHint(message, Icons.Rounded.PriorityHigh) }
        if (busy) item(key = "busy") { ReadingPaper() }
        item(key = "totals") { MoneyInOut(check.moneyIn, check.moneyOut) }
        item(key = "ticks") {
            val new = check.lines - repeats
            RowsCard(listOfNotNull(
                checkRow(if (check.stamped) Icons.Rounded.Check else Icons.Rounded.PriorityHigh, stringResource(if (check.stamped) R.string.stm_adds_up else R.string.stm_adds_up_gap),
                    stringResource(if (check.stamped) R.string.stm_every_line else R.string.stm_every_line_gap)),
                if (check.limited) null else checkRow(Icons.Rounded.Add, pluralStringResource(R.plurals.stm_new_lines, new, new), stringResource(R.string.stm_new_lines_line)),
                checkRow(Icons.Rounded.ContentCopy, pluralStringResource(R.plurals.stm_repeats, repeats, repeats), stringResource(R.string.stm_repeats_line)).takeIf { repeats > 0 }))
        }
        check.warnings.forEachIndexed { index, text -> item(key = "warning:$index") { SoftCard { WarnMark(); Text(text, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium) } } }
        if (activity != null) item(key = "activity") {
            Column {
                PlanPageHeading(stringResource(R.string.stm_activity_add))
                if (activity.there + activity.maybe + activity.missing == 0) QuietText(stringResource(R.string.add_nothing_here))
                else RowsCard(listOfNotNull(
                    checkRow(Icons.Rounded.Check, pluralStringResource(R.plurals.stm_there, activity.there, activity.there), stringResource(R.string.stm_there_line)).takeIf { activity.there > 0 },
                    checkRow(Icons.Rounded.PriorityHigh, pluralStringResource(R.plurals.stm_maybe, activity.maybe, activity.maybe), stringResource(R.string.stm_maybe_line)).takeIf { activity.maybe > 0 },
                    checkRow(Icons.Rounded.Add, pluralStringResource(R.plurals.stm_missing, activity.missing, activity.missing), stringResource(R.string.stm_missing_line), onChoose.takeIf { !busy })
                        .takeIf { activity.missing > 0 }))
            }
        }
        item(key = "promise") { QuietText(stringResource(if (check.limited) R.string.stm_looked_limited else R.string.stm_looked_line)) }
        if (check.notes.isNotEmpty()) item(key = "notes") { Column(verticalArrangement = Arrangement.spacedBy(6.dp)) { check.notes.forEach { QuietText(it) } } }
        item(key = "open") { SoftButton(if (open) stringResource(R.string.stm_hide_lines) else pluralStringResource(R.plurals.stm_see_lines, check.lines, check.lines), Modifier.fillMaxWidth()) { open = !open } }
        if (open) items(check.lines, key = { "line:$it" }) { line(it) }
    }
}

/** A row of the check: what was found, and below it what that means. */
private fun checkRow(icon: ImageVector, title: String, line: String, onClick: (() -> Unit)? = null): @Composable () -> Unit =
    { MoneyRow(title, "", onClick, line) { Icon(icon, null, Modifier.size(22.dp), tint = MaterialTheme.colorScheme.primary) } }

/** One line of a paper as it was read, before anything is saved. */
@Composable
internal fun StatementImportEvidenceRow(title: String, metadata: String, movement: String, balance: String) = Column {
    PlanFactRow(title, movement, last = true)
    QuietText("$metadata, $balance")
}

/** Asks for the paper's own password. Nothing typed here is kept. */
@Composable
internal fun LockedPaperPage(file: String, password: String, wrong: Boolean, onPassword: (String) -> Unit, padding: PaddingValues, onBack: () -> Unit, onOpen: () -> Unit) {
    var shown by remember { mutableStateOf(false) }
    WavePage(stringResource(R.string.stm_add), PlanPageHead(stringResource(R.string.stm_locked), stringResource(R.string.stm_needs_key), file), padding, onBack,
        stringResource(R.string.stm_open_it), onOpen, "statement-locked", actionEnabled = password.isNotEmpty(), scene = { WaveScene(R.drawable.statements_locked) }) {
        item(key = "password") {
            OutlinedTextField(password, { onPassword(it.take(256)) }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.stm_password)) }, singleLine = true, shape = MaterialTheme.shapes.medium,
                visualTransformation = if (shown) VisualTransformation.None else PasswordVisualTransformation(), isError = wrong,
                supportingText = if (wrong) ({ Text(stringResource(R.string.stm_wrong_password)) }) else null,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false),
                trailingIcon = { IconButton({ shown = !shown }) { Icon(if (shown) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility, stringResource(if (shown) R.string.stm_hide_password else R.string.stm_show_password)) } })
        }
        item(key = "once") { ProfileHint(stringResource(R.string.stm_password_once), Icons.Rounded.Lock) }
        item(key = "help") { SoftCard { CardWords(stringResource(R.string.stm_not_open), stringResource(R.string.stm_not_open_line)) } }
    }
}
