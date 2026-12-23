package com.kedevjimmy.pesatrack.ui.screens

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kedevjimmy.pesatrack.R
import com.kedevjimmy.pesatrack.data.local.LedgerUpdateBus
import com.kedevjimmy.pesatrack.domain.model.KesMoneyFormat
import com.kedevjimmy.pesatrack.ui.theme.PesaDesignTokens
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The month on one slip. It is saved as a picture only where the person chooses; nothing is shared. */
@Composable
internal fun MonthReceiptPage(padding: PaddingValues, back: () -> Unit, startMs: Long) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val revision by LedgerUpdateBus.state.collectAsState()
    var month by rememberSaveable { mutableLongStateOf(startMs) }
    var hide by rememberSaveable { mutableStateOf<Boolean?>(null) }
    val hidden = hide ?: balanceMaskState().value
    var choosing by remember { mutableStateOf(false) }
    var failed by remember(month, revision.revision) { mutableStateOf(false) }
    var receipt by remember(month, revision.revision) { mutableStateOf<MonthReceipt?>(null) }
    var message by remember { mutableStateOf<Int?>(null) }
    var picture by remember { mutableStateOf<Bitmap?>(null) }
    var printed by remember { mutableStateOf<Pair<Long, Int>?>(null) }
    val layer = rememberGraphicsLayer()
    val printing = remember { Animatable(0f) }
    var prints by remember { mutableIntStateOf(0) }
    val ready = receipt != null
    // A new message only changes the figures; it does not print the slip again.
    LaunchedEffect(month, prints, ready) {
        printing.snapTo(0f)
        if (!ready) return@LaunchedEffect
        if (printed == month to prints) printing.snapTo(1f) else {
            printed = month to prints
            printing.animateTo(1f, tween(RECEIPT_PRINT_MS, easing = LinearEasing))
        }
    }
    val other = stringResource(R.string.rpt_ring_other)
    val refunds = stringResource(R.string.rcp_refunds)
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("image/png")) { uri ->
        val slip = picture
        picture = null
        if (uri != null && slip != null) scope.launch {
            message = if (withContext(Dispatchers.IO) { writeReceiptPicture(context, uri, slip) }) R.string.rcp_saved else R.string.rcp_not_saved
        }
    }
    LaunchedEffect(month, revision.revision) {
        try {
            receipt = withContext(Dispatchers.IO) { readMonthReceipt(context.applicationContext, month, other, refunds) }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            android.util.Log.e("PesaTrackReceipt", "Could not prepare the month receipt")
            failed = true
        }
    }
    BackHandler(onBack = back)
    val months = remember { monthsForReceipts(System.currentTimeMillis()) }
    if (choosing) AlertDialog(onDismissRequest = { choosing = false }, title = { Text(stringResource(R.string.rcp_which)) },
        text = {
            LazyColumn {
                items(months) { start ->
                    Text(planDate(start, "MMMM yyyy"), Modifier.fillMaxWidth().clickable(role = Role.Button) {
                        month = start; message = null; choosing = false
                    }.heightIn(min = 48.dp).padding(vertical = 12.dp), style = MaterialTheme.typography.bodyLarge)
                }
            }
        }, confirmButton = { TextButton({ choosing = false }) { Text(stringResource(R.string.pro_close)) } })
    val shown = receipt
    val fileName = "PesaTrack-receipt-" + planDate(month, "yyyy-MM") + ".png"
    ProfilePage(stringResource(R.string.rcp_title, planDate(month, "MMMM")), padding, back,
        PlanPageHead("", "", stringResource(R.string.rcp_line)), stringResource(R.string.rcp_save), {
            scope.launch {
                picture = layer.toImageBitmap().asAndroidBitmap()
                save.launch(fileName)
            }
        }, actionEnabled = shown != null && !printing.isRunning && printing.value == 1f) {
        item {
            when {
                failed -> Text(stringResource(R.string.rpt_error), color = MaterialTheme.colorScheme.error)
                shown == null -> LinearProgressIndicator(Modifier.fillMaxWidth())
                else -> Box(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.primaryContainer, MaterialTheme.shapes.large)
                    .padding(horizontal = 14.dp, vertical = 18.dp), contentAlignment = Alignment.TopCenter) {
                    Box(Modifier.widthIn(max = 376.dp)) {
                        ReceiptPrinter({ printing.value }) {
                            Box(Modifier.drawWithContent {
                                layer.record { this@drawWithContent.drawContent() }
                                drawLayer(layer)
                            }) { ReceiptSlip(shown, hidden) { stampLanded(printing.value) } }
                        }
                    }
                }
            }
        }
        if (shown != null) item {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton({ hide = !hidden }) { Text(stringResource(if (hidden) R.string.plan_show_amounts else R.string.plan_hide_amounts)) }
                TextButton({ prints++ }, enabled = !printing.isRunning) { Text(stringResource(R.string.rcp_again)) }
                TextButton({ choosing = true }) { Text(stringResource(R.string.rcp_other_month)) }
            }
        }
        message?.let { item { Text(stringResource(it), color = MaterialTheme.colorScheme.onSurface) } }
        item { Text(stringResource(R.string.rcp_note), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall) }
    }
}

private fun writeReceiptPicture(context: Context, uri: Uri, picture: Bitmap): Boolean = try {
    context.contentResolver.openOutputStream(uri)?.use { picture.compress(Bitmap.CompressFormat.PNG, 100, it) } ?: false
} catch (_: Exception) {
    android.util.Log.e("PesaTrackReceipt", "Could not save the receipt picture")
    false
}

/** Torn along the bottom, like paper from a shop till. */
private val TORN = GenericShape { size, _ ->
    val teeth = 24
    val step = size.width / teeth
    val depth = step * 0.7f
    moveTo(0f, 0f); lineTo(size.width, 0f); lineTo(size.width, size.height - depth)
    for (i in teeth * 2 - 1 downTo 0) lineTo(i * step / 2f, if (i % 2 == 1) size.height else size.height - depth)
    close()
}

@Composable
internal fun ReceiptSlip(receipt: MonthReceipt, hidden: Boolean, stamp: () -> Float = { 1f }) {
    val money = { minor: Long -> if (hidden) PLAN_MASK else KesMoneyFormat.number(minor) }
    val unknown = stringResource(R.string.home_unavailable)
    // Shadowless, so the saved picture is the paper and nothing else.
    Column(Modifier.fillMaxWidth().background(PesaDesignTokens.receiptPaper, TORN).padding(start = 20.dp, end = 20.dp, top = 18.dp, bottom = 26.dp)) {
        Text("PESATRACK", Modifier.fillMaxWidth(), PesaDesignTokens.receiptInk, style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.ExtraBold, letterSpacing = 2.sp, textAlign = TextAlign.Center)
        ReceiptNote(stringResource(R.string.rcp_heading, swahiliMonth(receipt.monthMs), planDate(receipt.monthMs, "yyyy")))
        if (!receipt.finished) ReceiptNote(stringResource(R.string.rcp_so_far, planDate(System.currentTimeMillis(), "d MMMM")))
        ReceiptRule()
        ReceiptLine(stringResource(R.string.rcp_in), money(receipt.incomeMinor))
        ReceiptRule()
        receipt.lines.forEach { (name, minor) -> ReceiptLine(name, money(minor)) }
        ReceiptLine(stringResource(R.string.rpt_fees), money(receipt.feesMinor))
        ReceiptRule()
        ReceiptLine(stringResource(R.string.rcp_out), receipt.outMinor?.let(money) ?: unknown, bold = true)
        val left = receipt.leftMinor
        if (left != null && left < 0L) ReceiptLine(stringResource(R.string.rcp_short), if (hidden) PLAN_MASK else KesMoneyFormat.number(left).removePrefix(KesMoneyFormat.MINUS), bold = true)
        else ReceiptLine(stringResource(R.string.rcp_left), left?.let(money) ?: unknown, bold = true)
        if (receipt.biggestDayMs != null || receipt.oftenName != null) ReceiptRule()
        receipt.biggestDayMs?.let { ReceiptNote(stringResource(R.string.rcp_biggest, planDate(it, "EEE d MMMM"))) }
        receipt.oftenName?.let { ReceiptNote(pluralStringResource(R.plurals.rcp_often, receipt.oftenCount, it, receipt.oftenCount)) }
        ReceiptStamp(stringResource(if (receipt.finished) R.string.rcp_stamp_done else R.string.rcp_stamp_open), stamp)
        Text(if (receipt.finished) stringResource(R.string.rcp_bye, swahiliMonth(receipt.monthMs, 1)) else stringResource(R.string.rcp_thanks),
            Modifier.fillMaxWidth().padding(top = 12.dp), PesaDesignTokens.receiptAccent, style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
    }
}

/** Has its own line, so it never covers a figure. It starts large and lands. */
@Composable
private fun ReceiptStamp(word: String, landed: () -> Float) = Box(Modifier.fillMaxWidth().padding(top = 16.dp), contentAlignment = Alignment.Center) {
    Text(word, Modifier.graphicsLayer {
        val now = landed()
        alpha = if (now > 0f) 1f else 0f
        // Never half faded: that would cut the large stamp off at the size of its text.
        scaleX = 2f - now; scaleY = 2f - now
        rotationZ = -7f
    }.border(3.dp, PesaDesignTokens.receiptStamp, MaterialTheme.shapes.small).padding(horizontal = 14.dp, vertical = 6.dp),
        PesaDesignTokens.receiptStamp, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold, letterSpacing = 2.sp,
        textAlign = TextAlign.Center)
}

@Composable
private fun ReceiptLine(name: String, value: String, bold: Boolean = false) = Row(Modifier.fillMaxWidth().padding(vertical = 3.dp),
    horizontalArrangement = Arrangement.spacedBy(12.dp)) {
    val weight = if (bold) FontWeight.ExtraBold else FontWeight.SemiBold
    Text(name, Modifier.weight(1f), PesaDesignTokens.receiptInk, style = MaterialTheme.typography.bodyMedium, fontWeight = weight)
    Text(value, color = PesaDesignTokens.receiptInk, style = MaterialTheme.typography.bodyMedium, fontWeight = weight)
}

@Composable
private fun ReceiptNote(text: String) = Text(text, Modifier.fillMaxWidth(), PesaDesignTokens.receiptMuted,
    style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)

@Composable
private fun ReceiptRule() = Canvas(Modifier.fillMaxWidth().padding(vertical = 9.dp).height(2.dp)) {
    drawLine(PesaDesignTokens.receiptLine, Offset(0f, 1f), Offset(size.width, 1f), 2.dp.toPx(),
        pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx())))
}
