package com.kedevjimmy.pesatrack.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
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
import androidx.compose.ui.unit.dp
import com.kedevjimmy.pesatrack.R
import com.kedevjimmy.pesatrack.domain.everyday.StatementShelfPolicy
import com.kedevjimmy.pesatrack.ui.theme.PesaDesignTokens
import java.util.Calendar

@Composable
internal fun monthName(key: String, pattern: String = "MMMM"): String {
    val (year, month) = StatementShelfPolicy.parts(key)
    return planDate(Calendar.getInstance(com.kedevjimmy.pesatrack.domain.rules.LedgerClock.zone)
        .apply { clear(); set(year, month - 1, 15, 12, 0) }.timeInMillis, pattern)
}

internal fun DrawScope.gapOutline() = drawRoundRect(PesaDesignTokens.waveBar, Offset(1.dp.toPx(), 1.dp.toPx()),
    Size(size.width - 2.dp.toPx(), size.height - 2.dp.toPx()), CornerRadius(3.dp.toPx()),
    Stroke(2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx()))))

/**
 * One month, or one year, on the bars. A null [outMinor] has no total to draw: no statement, or one that needs a look.
 * [now] is the newest one shown.
 */
internal data class MonthBar(val label: String, val said: String, val outMinor: Long?, val inMinor: Long? = null, val now: Boolean = false,
    val sign: String = "", val onOpen: (() -> Unit)? = null)

/** Money out for each month, beside money in when [legend] is on. Every bar says its own amounts. */
@Composable
internal fun MonthBars(bars: List<MonthBar>, legend: Boolean = false) = Column(Modifier.fillMaxWidth().padding(horizontal = PesaDesignTokens.screenHorizontalPadding).padding(bottom = 14.dp)) {
    val highest = bars.maxOfOrNull { maxOf(it.outMinor ?: 0L, it.inMinor ?: 0L) }?.coerceAtLeast(1L) ?: 1L
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
        bars.forEach { bar ->
            Column(Modifier.weight(1f).then(if (bar.now) Modifier.background(PesaDesignTokens.waveTrack, MaterialTheme.shapes.small) else Modifier)
                .then(if (bar.onOpen != null) Modifier.clickable(onClick = bar.onOpen) else Modifier)
                .clearAndSetSemantics { contentDescription = bar.said; bar.onOpen?.let { open -> role = Role.Button; onClick { open(); true } } }
                .padding(top = 6.dp, bottom = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                val wide = if (bars.size > 7) 9.dp else if (legend) 15.dp else 24.dp
                Row(Modifier.height(BAR_HEIGHT), Arrangement.spacedBy(3.dp), Alignment.Bottom) {
                    if (bar.outMinor == null) Box(Modifier.size(if (bars.size > 7) 20.dp else 30.dp, 34.dp).drawBehind { gapOutline() }, Alignment.Center) { ArtText(bar.sign, 13.dp, PesaDesignTokens.waveSun, Modifier) }
                    else listOfNotNull(bar.outMinor to PesaDesignTokens.waveSun, bar.inMinor?.to(PesaDesignTokens.waveIn)).forEach { (amount, tint) ->
                        // Nothing that month stays flat, so it never looks like a small payment.
                        val tall = if (amount <= 0L) 2.dp else BAR_HEIGHT * (amount.toDouble() / highest).toFloat().coerceIn(.05f, 1f)
                        Box(Modifier.size(wide, tall).background(tint, MaterialTheme.shapes.extraSmall))
                    }
                }
                ArtText(bar.label, 12.dp, if (bar.now) PesaDesignTokens.waveOnHeader else PesaDesignTokens.waveOnHeaderMuted, Modifier.padding(top = 8.dp))
            }
        }
    }
    if (legend) FlowRow(Modifier.padding(top = 8.dp), Arrangement.spacedBy(16.dp)) {
        listOf(PesaDesignTokens.waveSun to R.string.stm_money_out, PesaDesignTokens.waveIn to R.string.stm_money_in).forEach { (tint, label) ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(Modifier.size(10.dp).background(tint, MaterialTheme.shapes.extraSmall))
                Text(stringResource(label), color = PesaDesignTokens.waveOnHeader, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
            }
        }
    }
}

private val BAR_HEIGHT = 84.dp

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
