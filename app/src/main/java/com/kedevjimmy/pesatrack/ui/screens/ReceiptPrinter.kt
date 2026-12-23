package com.kedevjimmy.pesatrack.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.dp
import com.kedevjimmy.pesatrack.ui.theme.PesaDesignTokens
import kotlin.math.floor
import kotlin.math.roundToInt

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
