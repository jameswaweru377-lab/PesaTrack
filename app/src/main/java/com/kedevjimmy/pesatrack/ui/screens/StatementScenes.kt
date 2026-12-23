package com.kedevjimmy.pesatrack.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.kedevjimmy.pesatrack.R
import com.kedevjimmy.pesatrack.domain.everyday.StatementShelfPolicy
import com.kedevjimmy.pesatrack.ui.theme.PesaDesignTokens
import java.util.Calendar

private val BOOK_HEIGHTS = listOf(62, 58, 64, 60, 66, 58, 62, 66, 60, 64, 58, 62)

@Composable
internal fun monthName(key: String, pattern: String = "MMMM"): String {
    val (year, month) = StatementShelfPolicy.parts(key)
    return planDate(Calendar.getInstance(com.kedevjimmy.pesatrack.domain.rules.LedgerClock.zone)
        .apply { clear(); set(year, month - 1, 15, 12, 0) }.timeInMillis, pattern)
}

/** One exercise book for each month of [year]. A month without a statement is a gap, never an empty book. */
@Composable
internal fun BookShelf(year: Int, onFile: Set<Int>, now: String, onOpen: (String) -> Unit) = BoxWithConstraints(Modifier.fillMaxWidth()) {
    val scale = (maxWidth / 390.dp).coerceAtMost(1f)
    Box(Modifier.align(Alignment.TopCenter).size(390.dp * scale, 126.dp * scale)) {
        Image(painterResource(R.drawable.statements_shelf), null, Modifier.fillMaxWidth().height(126.dp * scale))
        (1..12).forEach { month ->
            val key = StatementShelfPolicy.key(year, month)
            val height = BOOK_HEIGHTS[month - 1].dp * scale
            Book(key, month, month in onFile, key >= now, scale, height,
                Modifier.offset(x = (27 + (month - 1) * 28).dp * scale, y = 100.dp * scale - height)) { onOpen(key) }
        }
    }
}

@Composable
private fun Book(key: String, month: Int, there: Boolean, waiting: Boolean, scale: Float, height: Dp, modifier: Modifier, onOpen: () -> Unit) {
    val cover = PesaDesignTokens.bookCovers[(month - 1) % PesaDesignTokens.bookCovers.size]
    val shape = RoundedCornerShape(3.dp)
    val name = monthName(key)
    val described = stringResource(if (there) R.string.stm_book_open else if (waiting) R.string.stm_book_waiting else R.string.stm_book_missing, name)
    Box(modifier.size(25.dp * scale, height).then(if (there) Modifier.background(cover, shape).clickable(onClick = onOpen) else Modifier.drawBehind { gapOutline() })
        .clearAndSetSemantics { contentDescription = described; if (there) { role = Role.Button; onClick { onOpen(); true } } }) {
        if (there) {
            val band = Modifier.fillMaxWidth().height(2.dp).background(PesaDesignTokens.receiptInk.copy(alpha = .28f))
            Box(Modifier.align(Alignment.TopCenter).padding(top = 8.dp * scale).then(band))
            Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 8.dp * scale).then(band))
            Box(Modifier.align(Alignment.TopCenter).offset(y = 15.dp * scale).size(19.dp * scale, 31.dp * scale)
                .background(PesaDesignTokens.receiptPaper, RoundedCornerShape(2.dp)), Alignment.Center) { SpineText(key, scale, true) }
        } else {
            Box(Modifier.align(Alignment.TopCenter).offset(y = 5.dp * scale).size(19.dp * scale, 31.dp * scale), Alignment.Center) { SpineText(key, scale, false) }
            ArtText(if (waiting) "…" else "?", 13.dp * scale, PesaDesignTokens.waveSun, Modifier.align(Alignment.BottomCenter).padding(bottom = 3.dp * scale))
        }
    }
}

@Composable
private fun SpineText(key: String, scale: Float, there: Boolean) = ArtText(monthName(key, "MMM"), 11.dp * scale,
    if (there) PesaDesignTokens.waveHeader else PesaDesignTokens.waveBar, Modifier.requiredWidth(31.dp * scale).rotate(-90f), TextAlign.Center)

internal fun DrawScope.gapOutline() = drawRoundRect(PesaDesignTokens.waveBar, Offset(1.dp.toPx(), 1.dp.toPx()),
    Size(size.width - 2.dp.toPx(), size.height - 2.dp.toPx()), CornerRadius(3.dp.toPx()),
    Stroke(2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx()))))

/** The words under a scene, on the header. */
@Composable
internal fun SceneCaption(text: String) = Text(text, Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(top = 6.dp, bottom = 14.dp),
    color = PesaDesignTokens.waveOnHeader, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)

/** One stack of coins for each of the five biggest names. Decoration: the list below says the same. */
@Composable
internal fun CoinStacks(totals: List<Long>) = BoxWithConstraints(Modifier.fillMaxWidth().clearAndSetSemantics {}) {
    val scale = (maxWidth / 390.dp).coerceAtMost(1f)
    val largest = totals.maxOrNull()?.takeIf { it > 0L } ?: return@BoxWithConstraints
    val coins = totals.map { (it.toDouble() / largest * 8).toInt().coerceIn(1, 8) }
    Box(Modifier.fillMaxWidth().height(126.dp * scale).drawBehind {
        drawRect(PesaDesignTokens.streetKerb, Offset(0f, 114.dp.toPx() * scale), Size(size.width, 6.dp.toPx() * scale))
        drawRect(PesaDesignTokens.streetGround, Offset(0f, 120.dp.toPx() * scale), Size(size.width, 6.dp.toPx() * scale))
    }) {
        Box(Modifier.align(Alignment.TopCenter).size(390.dp * scale, 126.dp * scale)) {
            coins.forEachIndexed { index, count ->
                val x = 37 + index * 68
                val top = 114 - 9 * count
                Canvas(Modifier.offset(x.dp * scale, top.dp * scale).size(38.dp * scale, 9.dp * scale * count)) {
                    val tall = size.height / count
                    repeat(count) { coin ->
                        val at = Offset(1f, coin * tall + 1f)
                        val each = Size(size.width - 2f, tall - 1f)
                        drawRoundRect(PesaDesignTokens.waveSun, at, each, CornerRadius(tall / 2))
                        drawRoundRect(PesaDesignTokens.waveCoinEdge, at, each, CornerRadius(tall / 2), Stroke(1.5.dp.toPx() * scale))
                    }
                }
                if (index == 0) Image(painterResource(R.drawable.payment_shilling_happy), null,
                    Modifier.offset((x + 1).dp * scale, (top - 32).dp * scale).size(36.dp * scale, 33.dp * scale))
                else ArtText("${index + 1}", 15.dp * scale, PesaDesignTokens.waveSun, Modifier.offset(x.dp * scale, (top - 22).dp * scale).width(38.dp * scale), TextAlign.Center)
            }
        }
    }
}

/** The month's two totals on the open pages. Decoration: read out as one line. */
@Composable
internal fun OpenBook(moneyIn: String, moneyOut: String) {
    val described = stringResource(R.string.stm_book_said, moneyIn, moneyOut)
    Box(Modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = described }) {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val scale = (maxWidth / 390.dp).coerceAtMost(1f)
            Box(Modifier.align(Alignment.TopCenter).size(390.dp * scale, 126.dp * scale)) {
                Image(painterResource(R.drawable.statements_book), null, Modifier.fillMaxWidth().height(126.dp * scale))
                BookSide(R.string.stm_imeingia, moneyIn, R.string.stm_in_small, PesaDesignTokens.bookIn, 92, scale)
                BookSide(R.string.stm_imetoka, moneyOut, R.string.stm_out_small, PesaDesignTokens.bookOut, 226, scale)
            }
        }
    }
}

@Composable
private fun BookSide(title: Int, amount: String, line: Int, tint: androidx.compose.ui.graphics.Color, x: Int, scale: Float) =
    Column(Modifier.offset(x.dp * scale, 33.dp * scale).width(100.dp * scale)) {
        ArtText(stringResource(title), 13.dp * scale, tint, Modifier)
        // A long amount gets smaller so it stays on its own page.
        val size = (170f / amount.length.coerceAtLeast(1)).coerceIn(9f, 22f)
        ArtText(amount, size.dp * scale, tint, Modifier.padding(top = 5.dp * scale, bottom = 6.dp * scale))
        ArtText(stringResource(line), 11.dp * scale, PesaDesignTokens.receiptMuted, Modifier)
    }

/** One building on the street of months. A null amount is a plot with no statement. */
internal data class MonthPlot(val label: String, val said: String, val amountMinor: Long?, val waiting: Boolean, val onOpen: (() -> Unit)?)

@Composable
internal fun MonthStreet(plots: List<MonthPlot>, hidden: Boolean) {
    val highest = plots.mapNotNull { it.amountMinor }.maxOrNull()?.coerceAtLeast(1L) ?: 1L
    val top = plots.indexOfLast { it.amountMinor == highest }
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp).height(134.dp), verticalAlignment = Alignment.Bottom) {
            plots.forEachIndexed { index, plot ->
                val described = plot.said
                Box(Modifier.weight(1f).height(134.dp).then(if (plot.onOpen != null) Modifier.clickable(onClick = plot.onOpen) else Modifier)
                    .clearAndSetSemantics { contentDescription = described; plot.onOpen?.let { open -> role = Role.Button; onClick { open(); true } } },
                    Alignment.BottomCenter) {
                    val amount = plot.amountMinor
                    if (amount == null) Box(Modifier.fillMaxWidth().padding(horizontal = 2.dp).height(31.dp).drawBehind { gapOutline() }, Alignment.Center) {
                        ArtText(if (plot.waiting) "…" else "?", 13.dp, PesaDesignTokens.waveSun, Modifier)
                    } else Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        if (index == top && !hidden) ArtText(shortSalary(amount), 12.dp, PesaDesignTokens.waveSun, Modifier.requiredWidth(60.dp).padding(bottom = 3.dp), TextAlign.Center)
                        val tall = (amount.toDouble() / highest * 110).toFloat().coerceAtLeast(6f).dp
                        Box(Modifier.fillMaxWidth().padding(horizontal = 2.dp).height(tall).background(
                            if (index == top) PesaDesignTokens.waveSun else if (index % 2 == 0) PesaDesignTokens.towerDeep else PesaDesignTokens.towerLight,
                            RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp)).drawBehind {
                            val wide = 5.dp.toPx(); val high = 6.dp.toPx()
                            var y = 8.dp.toPx()
                            while (y + high < size.height - 4.dp.toPx()) {
                                listOf(size.width * .32f, size.width * .68f).forEach { x ->
                                    drawRect(if (index == top) PesaDesignTokens.shambaFurrow else PesaDesignTokens.towerWindow, Offset(x - wide / 2, y), Size(wide, high))
                                }
                                y += 15.dp.toPx()
                            }
                        })
                    }
                }
            }
        }
        Spacer(Modifier.fillMaxWidth().height(6.dp).background(PesaDesignTokens.streetKerb))
        Row(Modifier.fillMaxWidth().background(PesaDesignTokens.streetGround).padding(horizontal = 14.dp).padding(top = 8.dp, bottom = 12.dp).clearAndSetSemantics {}) {
            plots.forEachIndexed { index, plot ->
                Box(Modifier.weight(1f), Alignment.Center) { ArtText(plot.label, 11.dp, if (index == top) PesaDesignTokens.waveSun
                    else if (plot.amountMinor == null) PesaDesignTokens.waveBar else PesaDesignTokens.waveOnHeader, Modifier) }
            }
        }
    }
}

/** The stamp goes on only when every total on the paper adds up. */
@Composable
internal fun BoxScope.PaperStamp(scale: Float = 1f) {
    val ink = PesaDesignTokens.bookIn
    Box(Modifier.align(Alignment.TopCenter).offset(x = (-64).dp * scale, y = 28.dp * scale).size(116.dp * scale, 44.dp * scale).rotate(-10f)
        .drawBehind { drawRoundRect(ink, cornerRadius = CornerRadius(8.dp.toPx() * scale), style = Stroke(3.5.dp.toPx() * scale)) }, Alignment.Center) {
        ArtText(stringResource(R.string.stm_stamp), 16.dp * scale, ink, Modifier)
    }
}

/** Two shillings that may be the same one. */
@Composable
internal fun TwinShillings(left: Pair<String, String>, right: Pair<String, String>) = Column(Modifier.clearAndSetSemantics {}) {
    Box(Modifier.fillMaxWidth().height(96.dp).drawBehind {
        drawRect(PesaDesignTokens.streetKerb, Offset(0f, size.height - 6.dp.toPx()), Size(size.width, 6.dp.toPx()))
    }) {
        val coin = Modifier.align(Alignment.BottomCenter).size(76.dp, 70.dp)
        Image(painterResource(R.drawable.payment_shilling_happy), null, coin.offset(x = (-62).dp, y = (-4).dp))
        Image(painterResource(R.drawable.payment_shilling_happy), null, coin.offset(x = 62.dp, y = (-4).dp))
        ArtText("=?", 28.dp, PesaDesignTokens.waveSun, Modifier.align(Alignment.Center))
    }
    Row(Modifier.fillMaxWidth().background(PesaDesignTokens.streetGround).padding(top = 8.dp, bottom = 12.dp)) {
        listOf(left, right).forEachIndexed { index, (name, amount) ->
            Column(Modifier.weight(1f).padding(start = if (index == 0) 48.dp else 4.dp, end = if (index == 0) 4.dp else 48.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(name, color = PesaDesignTokens.waveOnHeader, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                Text(amount, color = PesaDesignTokens.waveBar, style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center)
            }
        }
    }
}
