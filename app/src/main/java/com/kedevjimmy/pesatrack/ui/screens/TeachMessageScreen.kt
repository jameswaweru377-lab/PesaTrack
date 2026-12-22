package com.kedevjimmy.pesatrack.ui.screens

import android.text.format.DateUtils
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kedevjimmy.pesatrack.R
import com.kedevjimmy.pesatrack.data.local.FinancialSmsSenderApprovalStore
import com.kedevjimmy.pesatrack.data.local.TaughtMessageStore
import com.kedevjimmy.pesatrack.data.local.TaughtSaveResult
import com.kedevjimmy.pesatrack.domain.ingestion.FinancialSmsSenderPolicy
import com.kedevjimmy.pesatrack.domain.interpretation.TaughtMessageFormat
import com.kedevjimmy.pesatrack.domain.interpretation.TaughtPart
import com.kedevjimmy.pesatrack.ingestion.UnreadMessage
import com.kedevjimmy.pesatrack.ingestion.UnreadMessageInbox
import com.kedevjimmy.pesatrack.ui.theme.PesaDesignTokens
import com.kedevjimmy.pesatrack.ui.theme.PremiumVisualTokens
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private sealed interface Inbox {
    data object Loading : Inbox
    data object NoAccess : Inbox
    data object Failed : Inbox
    data class Ready(val messages: List<UnreadMessage>) : Inbox
}

/** What the person is told after a lesson is saved. */
private data class Taught(val format: TaughtMessageFormat, val senderApproved: Boolean)

/** Choose a message PesaTrack could not read, show it once what the words mean, and it reads the rest. */
@Composable
fun TeachMessageScreen(scaffoldPadding: PaddingValues, onBack: () -> Unit, onSmsAccess: () -> Unit) {
    val context = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    val store = remember { TaughtMessageStore(context) }
    // Kept in memory only: a saved screen state would write the message to storage.
    var chosen by remember { mutableStateOf<UnreadMessage?>(null) }
    var taught by remember { mutableStateOf<Taught?>(null) }
    var inbox by remember { mutableStateOf<Inbox>(Inbox.Loading) }
    var lessons by remember { mutableStateOf<List<TaughtMessageFormat>>(emptyList()) }
    var reload by remember { mutableIntStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<Int?>(null) }
    val list = rememberLazyListState()

    LaunchedEffect(reload) {
        inbox = Inbox.Loading
        lessons = withContext(Dispatchers.IO) { store.list() }
        inbox = withContext(Dispatchers.IO) {
            try {
                Inbox.Ready(UnreadMessageInbox(context).recent(System.currentTimeMillis()) { !isActive })
            } catch (cancelled: CancellationException) { throw cancelled
            } catch (_: SecurityException) { Inbox.NoAccess
            } catch (_: Exception) { Inbox.Failed }
        }
    }
    LaunchedEffect(chosen, taught) { list.scrollToItem(0) }

    /** Runs [work] away from the screen; a failure is said and never closes the page. */
    fun act(work: suspend () -> Unit) {
        if (busy) return
        busy = true
        error = null
        scope.launch {
            try { work() } catch (cancelled: CancellationException) { throw cancelled
            } catch (_: Exception) { error = R.string.teach_save_failed
            } finally { busy = false }
        }
    }
    val leave: () -> Unit = {
        when {
            busy -> Unit
            chosen != null -> { chosen = null; error = null }
            taught != null -> { taught = null; error = null; reload++ }
            else -> onBack()
        }
    }
    BackHandler(enabled = busy || chosen != null || taught != null, onBack = leave)

    LazyColumn(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).padding(scaffoldPadding).imePadding(),
        state = list, contentPadding = PaddingValues(bottom = 32.dp)) {
        val message = chosen
        val done = taught
        item(key = "cloth") { TeachCloth(done != null, leave) }
        when {
            message != null -> item(key = "lesson") {
                Box(Modifier.padding(horizontal = 20.dp)) {
                    TeachLesson(message, busy, error?.let { stringResource(it) }) { format ->
                        act {
                            when (withContext(Dispatchers.IO) { store.save(format) }) {
                                TaughtSaveResult.SAVED -> { chosen = null; taught = Taught(format, true) }
                                TaughtSaveResult.SAVED_SENDER_NOT_APPROVED -> { chosen = null; taught = Taught(format, false) }
                                TaughtSaveResult.ACCOUNT_DIFFERS -> error = R.string.teach_account_differs
                                TaughtSaveResult.NOT_SAVED -> error = R.string.teach_save_failed
                            }
                        }
                    }
                }
            }
            done != null -> item(key = "taught") {
                TaughtResult(done, busy, error, onApprove = {
                    act {
                        val approved = withContext(Dispatchers.IO) {
                            FinancialSmsSenderApprovalStore(context).approve(done.format.sender)
                        }
                        if (approved) taught = done.copy(senderApproved = true) else error = R.string.teach_save_failed
                    }
                }, onAddPast = { result ->
                    act {
                        try {
                            result(withContext(Dispatchers.IO) {
                                UnreadMessageInbox(context).addPast(done.format, System.currentTimeMillis())
                            })
                        } catch (_: SecurityException) { error = R.string.teach_no_access }
                    }
                }, onDone = leave)
            }
            else -> {
                unread(inbox, onRetry = { reload++ }, onSmsAccess) { chosen = it }
                item(key = "paste") { PasteMessage { chosen = it } }
                if (lessons.isNotEmpty()) {
                    item(key = "learned") { TeachHeading(R.string.teach_learned) }
                    items(lessons, key = { it.id }) { lesson ->
                        LearnedRow(lesson, busy) {
                            act {
                                if (withContext(Dispatchers.IO) { store.forget(lesson.id) }) reload++
                                else error = R.string.teach_save_failed
                            }
                        }
                    }
                    error?.let {
                        item(key = "error") {
                            Text(stringResource(it), Modifier.padding(horizontal = 20.dp),
                                color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TeachCloth(done: Boolean, onBack: () -> Unit) {
    val dark = MaterialTheme.colorScheme.background == PremiumVisualTokens.darkCanvas
    val sun = if (dark) PesaDesignTokens.kangaSunDark else PesaDesignTokens.kangaSun
    val ink = PesaDesignTokens.kangaOnCloth
    Column(Modifier.fillMaxWidth().background(if (dark) PesaDesignTokens.kangaClothDark else PesaDesignTokens.kangaCloth)) {
        KangaBorder(sun, dark)
        IconButton(onClick = onBack, Modifier.padding(start = 8.dp)) {
            Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.review_back), tint = ink)
        }
        Column(Modifier.padding(start = 20.dp, end = 20.dp, bottom = 18.dp)) {
            Text(stringResource(if (done) R.string.teach_done_title else R.string.teach_title), Modifier.semantics { heading() },
                color = ink, style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.ExtraBold)
            Text(stringResource(if (done) R.string.teach_done_intro else R.string.teach_intro), color = ink,
                style = MaterialTheme.typography.bodyMedium)
        }
        KangaBorder(sun, dark)
    }
}

private fun LazyListScope.unread(
    inbox: Inbox, onRetry: () -> Unit, onSmsAccess: () -> Unit, onChoose: (UnreadMessage) -> Unit
) {
    item(key = "unread") { TeachHeading(R.string.teach_unread) }
    when (inbox) {
        Inbox.Loading -> item(key = "loading") { CircularProgressIndicator(Modifier.padding(20.dp)) }
        Inbox.NoAccess -> item(key = "access") {
            TeachNote(R.string.teach_no_access)
            TextButton(onSmsAccess, Modifier.padding(horizontal = 8.dp)) { Text(stringResource(R.string.teach_open_access)) }
        }
        Inbox.Failed -> item(key = "failed") {
            TeachNote(R.string.teach_read_failed)
            TextButton(onRetry, Modifier.padding(horizontal = 8.dp)) { Text(stringResource(R.string.teach_retry)) }
        }
        is Inbox.Ready -> {
            if (inbox.messages.isEmpty()) item(key = "none") { TeachNote(R.string.teach_none) }
            items(inbox.messages) { message -> UnreadRow(message) { onChoose(message) } }
        }
    }
}

@Composable
private fun UnreadRow(message: UnreadMessage, onChoose: () -> Unit) {
    val hidden = balanceMaskState().value
    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(message.sender, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(DateUtils.formatDateTime(LocalContext.current, message.receivedAtEpochMs,
                DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_ABBREV_MONTH), style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text(if (hidden) message.body.replace(Regex("[0-9]"), "•") else message.body, maxLines = 3,
            overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
        OutlinedButton(onChoose, Modifier.padding(top = 4.dp)) { Text(stringResource(R.string.teach_choose)) }
        HorizontalDivider(Modifier.padding(top = 8.dp))
    }
}

/** For an app alert, or a sender PesaTrack is not allowed to open. */
@Composable
internal fun PasteMessage(onChoose: (UnreadMessage) -> Unit) {
    var sender by remember { mutableStateOf("") }
    var body by remember { mutableStateOf("") }
    Column {
        TeachHeading(R.string.teach_paste)
        Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.teach_paste_note), style = MaterialTheme.typography.bodyMedium)
            OutlinedTextField(sender, { sender = it }, Modifier.fillMaxWidth(), singleLine = true,
                label = { Text(stringResource(R.string.teach_sender)) })
            OutlinedTextField(body, { body = it }, Modifier.fillMaxWidth(), minLines = 3,
                label = { Text(stringResource(R.string.teach_message)) })
            val known = FinancialSmsSenderPolicy.normalize(sender).isNotEmpty()
            val tooLong = body.trim().length > TaughtMessageFormat.MAX_BODY
            val problem = when {
                sender.isNotBlank() && !known -> R.string.teach_sender_needed
                tooLong -> R.string.teach_too_long
                else -> null
            }
            problem?.let {
                Text(stringResource(it), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }
            Button({ onChoose(UnreadMessage(sender.trim(), body.trim(), System.currentTimeMillis())) },
                enabled = known && !tooLong && body.isNotBlank()) { Text(stringResource(R.string.teach_use)) }
        }
    }
}

@Composable
private fun LearnedRow(lesson: TaughtMessageFormat, busy: Boolean, onForget: () -> Unit) {
    var asking by remember { mutableStateOf(false) }
    val names = teachFieldNames()
    val shape = lesson.parts.joinToString("") {
        when (it) {
            is TaughtPart.Words -> it.text
            is TaughtPart.Field -> "[${names.getValue(it.field)}]"
        }
    }
    Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(lesson.sender, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(shape, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        TextButton({ asking = true }, enabled = !busy) { Text(stringResource(R.string.teach_forget)) }
    }
    if (asking) AlertDialog(
        onDismissRequest = { asking = false },
        title = { Text(stringResource(R.string.teach_forget_title)) },
        text = { Text(stringResource(R.string.teach_forget_note)) },
        confirmButton = { Button({ asking = false; onForget() }) { Text(stringResource(R.string.teach_forget)) } },
        dismissButton = { TextButton({ asking = false }) { Text(stringResource(R.string.teach_keep)) } }
    )
}

@Composable
private fun TaughtResult(taught: Taught, busy: Boolean, error: Int?, onApprove: () -> Unit,
    onAddPast: ((Int) -> Unit) -> Unit, onDone: () -> Unit) {
    var added by remember(taught.format.id) { mutableStateOf<Int?>(null) }
    Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (!taught.senderApproved) {
            Text(stringResource(R.string.teach_approve_note, taught.format.sender), style = MaterialTheme.typography.bodyLarge)
            if (FinancialSmsSenderPolicy.canApprove(taught.format.sender)) {
                Button(onApprove, enabled = !busy) { Text(stringResource(R.string.teach_approve, taught.format.sender)) }
            }
        } else {
            val count = added
            if (count == null) {
                Text(stringResource(R.string.teach_past_note, UnreadMessageInbox.DAYS), style = MaterialTheme.typography.bodyLarge)
                Button({ onAddPast { added = it } }, enabled = !busy) { Text(stringResource(R.string.teach_past)) }
            } else Text(if (count == 0) stringResource(R.string.teach_past_none)
                else pluralStringResource(R.plurals.teach_past_added, count, count), style = MaterialTheme.typography.bodyLarge)
        }
        if (busy) CircularProgressIndicator()
        error?.let { Text(stringResource(it), color = MaterialTheme.colorScheme.error) }
        OutlinedButton(onDone, enabled = !busy) { Text(stringResource(R.string.teach_finish)) }
    }
}

@Composable
private fun TeachHeading(text: Int) = Text(stringResource(text),
    Modifier.padding(start = 20.dp, end = 20.dp, top = 24.dp, bottom = 8.dp).semantics { heading() },
    style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)

@Composable
private fun TeachNote(text: Int) =
    Text(stringResource(text), Modifier.padding(horizontal = 20.dp), style = MaterialTheme.typography.bodyMedium)
