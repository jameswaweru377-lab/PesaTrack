package com.kedevjimmy.pesatrack.ui.screens

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.kedevjimmy.pesatrack.R
import com.kedevjimmy.pesatrack.ui.theme.PesaDesignTokens
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal const val RECEIPT_PRINT_MS = 1_500
private const val PRINT_LINES = 14

/** Paper comes out for most of the time, line by line; the stamp lands in what is left. */
internal fun paperOut(progress: Float): Float {
    val fed = (progress / 0.82f).coerceIn(0f, 1f) * PRINT_LINES
    val line = floor(fed)
    // Each line moves for the first 60% of its turn, then rests, as a till printer does.
    return ((line + ((fed - line) / 0.6f).coerceAtMost(1f)) / PRINT_LINES).coerceAtMost(1f)
}

internal fun stampLanded(progress: Float): Float = ((progress - 0.86f) / (1f - 0.86f)).coerceIn(0f, 1f)

/** The slot [paper] slides out of, torn end first. */
@Composable
internal fun ReceiptPrinter(progress: () -> Float, paper: @Composable () -> Unit) = Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
    Box(Modifier.fillMaxWidth().background(PesaDesignTokens.waveHeader, CircleShape).padding(horizontal = 14.dp, vertical = 6.dp)) {
        Box(Modifier.fillMaxWidth().height(4.dp).background(PesaDesignTokens.receiptInk, CircleShape))
    }
    Box(Modifier.padding(horizontal = 18.dp).clipToBounds().layout { measurable, constraints ->
        val slip = measurable.measure(constraints)
        val shown = (slip.height * paperOut(progress())).roundToInt()
        layout(slip.width, shown) { slip.place(0, shown - slip.height) }
    }) { paper() }
}

/** Prints one slip and saves its picture only where the person chooses. */
internal class SlipPrinter(internal val layer: GraphicsLayer, private val scope: CoroutineScope) {
    internal val progress = Animatable(0f)
    internal var prints by mutableIntStateOf(0)
    internal var picture: Bitmap? = null
    internal var choosePlace: (String) -> Unit = {}
    var message by mutableStateOf<Int?>(null)
        internal set
    /** The whole slip is out and stamped, so a picture of it is complete. */
    val done: Boolean get() = !progress.isRunning && progress.value == 1f
    fun again() { prints++ }
    suspend fun takePicture(): Bitmap = layer.toImageBitmap().asAndroidBitmap()
    fun save(fileName: String) {
        scope.launch {
            picture = takePicture()
            choosePlace(fileName)
        }
    }
}

/** Prints when [ready], and again for another [slip]. New figures on the same slip do not print it again. */
@Composable
internal fun rememberSlipPrinter(slip: Any, ready: Boolean): SlipPrinter {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val layer = rememberGraphicsLayer()
    val printer = remember(layer) { SlipPrinter(layer, scope) }
    var printed by remember { mutableStateOf<Pair<Any, Int>?>(null) }
    val prints = printer.prints
    LaunchedEffect(slip) { printer.message = null }
    LaunchedEffect(slip, prints, ready) {
        printer.progress.snapTo(0f)
        if (!ready) return@LaunchedEffect
        if (printed == slip to prints) printer.progress.snapTo(1f) else {
            printed = slip to prints
            printer.progress.animateTo(1f, tween(RECEIPT_PRINT_MS, easing = LinearEasing))
        }
    }
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("image/png")) { uri ->
        val picture = printer.picture
        printer.picture = null
        if (uri != null && picture != null) scope.launch {
            printer.message = if (withContext(Dispatchers.IO) { writeReceiptPicture(context, uri, picture) }) R.string.rcp_saved else R.string.rcp_not_saved
        }
    }
    printer.choosePlace = save::launch
    return printer
}

/** The printer on its mat. [paper] is given how far its stamp has landed. */
@Composable
internal fun PrintedSlip(printer: SlipPrinter, paper: @Composable (stamp: () -> Float) -> Unit) =
    Box(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.primaryContainer, MaterialTheme.shapes.large)
        .padding(horizontal = 14.dp, vertical = 18.dp), contentAlignment = Alignment.TopCenter) {
        PrinterAndPaper(printer, paper)
    }

@Composable
internal fun PrinterAndPaper(printer: SlipPrinter, paper: @Composable (stamp: () -> Float) -> Unit) = Box(Modifier.widthIn(max = 376.dp)) {
    ReceiptPrinter({ printer.progress.value }) {
        Box(Modifier.drawWithContent {
            printer.layer.record { this@drawWithContent.drawContent() }
            drawLayer(printer.layer)
        }) { paper { stampLanded(printer.progress.value) } }
    }
}

private fun writeReceiptPicture(context: Context, uri: Uri, picture: Bitmap): Boolean = try {
    context.contentResolver.openOutputStream(uri)?.use { picture.compress(Bitmap.CompressFormat.PNG, 100, it) } ?: false
} catch (_: Exception) {
    android.util.Log.e("PesaTrackReceipt", "Could not save the receipt picture")
    false
}
