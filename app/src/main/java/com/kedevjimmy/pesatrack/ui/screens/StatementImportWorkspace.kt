package com.kedevjimmy.pesatrack.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.compose.ui.window.SecureFlagPolicy
import androidx.core.view.WindowCompat
import com.kedevjimmy.pesatrack.R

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

/** What was checked on a paper before it is saved. [stamped] only when nothing about its totals is in doubt. */
internal data class PaperCheck(val title: String, val moneyIn: String, val moneyOut: String, val stamped: Boolean, val ticks: List<String>, val warnings: List<String>, val notes: List<String>)

@Composable
internal fun CheckPaperPage(check: PaperCheck, repeats: Int, approved: Boolean, onApproved: (Boolean) -> Unit, promise: String, busy: Boolean, message: String?, lines: Int,
    padding: PaddingValues, onCancel: () -> Unit, onSave: () -> Unit, onActivity: (() -> Unit)?, line: @Composable (Int) -> Unit) {
    var open by remember { mutableStateOf(false) }
    WavePage(stringResource(R.string.stm_check_title), PlanPageHead(check.title, stringResource(if (check.stamped) R.string.stm_adds_up else R.string.stm_adds_up_gap), stringResource(R.string.stm_not_saved_yet)),
        padding, { if (!busy) onCancel() }, stringResource(R.string.stm_save_paper), onSave, "statement-check", actionEnabled = approved && !busy,
        other = stringResource(R.string.stm_cancel) to { if (!busy) onCancel() },
        scene = { WaveScene(R.drawable.statements_checked) { if (check.stamped) PaperStamp() } }) {
        if (message != null) item(key = "message") { ProfileHint(message, Icons.Rounded.PriorityHigh) }
        if (busy) item(key = "busy") { ReadingPaper() }
        item(key = "totals") { MoneyInOut(check.moneyIn, check.moneyOut) }
        item(key = "ticks") { Column(verticalArrangement = Arrangement.spacedBy(12.dp)) { check.ticks.forEach { TickLine(it) } } }
        check.warnings.forEachIndexed { index, text -> item(key = "warning:$index") { SoftCard { WarnMark(); Text(text, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium) } } }
        if (repeats > 0) item(key = "repeats") { SoftCard { CardWords(pluralStringResource(R.plurals.stm_repeats, repeats, repeats), stringResource(R.string.stm_repeats_line)) } }
        item(key = "looked") {
            ProfileRows(*listOfNotNull(
                ProfileItem(null, stringResource(R.string.stm_looked), promise, checked = approved, enabled = !busy, onToggle = onApproved),
                onActivity?.let { ProfileItem(null, stringResource(R.string.stm_to_activity), stringResource(R.string.stm_to_activity_line), it, enabled = !busy) }).toTypedArray())
        }
        if (check.notes.isNotEmpty()) item(key = "notes") { Column(verticalArrangement = Arrangement.spacedBy(6.dp)) { check.notes.forEach { QuietText(it) } } }
        item(key = "open") { SoftButton(if (open) stringResource(R.string.stm_hide_lines) else pluralStringResource(R.plurals.stm_see_lines, lines, lines), Modifier.fillMaxWidth()) { open = !open } }
        if (open) items(lines, key = { "line:$it" }) { line(it) }
    }
}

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
