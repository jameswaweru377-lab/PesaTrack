package com.kedevjimmy.pesatrack.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kedevjimmy.pesatrack.ui.theme.PesaDesignTokens
import com.kedevjimmy.pesatrack.ui.theme.PremiumVisualTokens

/** v2 welcome: near-black canvas, three lime rings, the message and one button. No photo. */
@Composable
internal fun PesaTrackWelcomePage(onGetStarted: () -> Unit) {
    Box(Modifier.fillMaxSize().background(PremiumVisualTokens.darkCanvas)) {
        WelcomeRings(Modifier.align(Alignment.TopCenter).padding(top = 72.dp).size(240.dp))
        Column(
            Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 28.dp, vertical = 34.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(Modifier.weight(1f))
            Text("YOUR MONEY.\nYOUR PLANS.", color = PremiumVisualTokens.darkText, fontSize = 40.sp,
                lineHeight = 43.sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center)
            Text("Understand M-PESA, banks and transfers — privately.",
                Modifier.padding(top = 12.dp, bottom = 25.dp), color = PremiumVisualTokens.darkMuted,
                fontSize = 16.sp, textAlign = TextAlign.Center)
            Button(onClick = onGetStarted,
                modifier = Modifier.fillMaxWidth().heightIn(min = 58.dp),
                shape = RoundedCornerShape(PesaDesignTokens.cardRadius),
                colors = ButtonDefaults.buttonColors(containerColor = PremiumVisualTokens.darkCoffee,
                    contentColor = PremiumVisualTokens.darkCanvas)) {
                Text("Get started", fontWeight = FontWeight.Bold, fontSize = 17.sp)
            }
        }
    }
}

/** Decorative only: three open rings of decreasing size, drawn from tokens. */
@Composable
private fun WelcomeRings(modifier: Modifier) {
    Canvas(modifier) {
        val stroke = 14.dp.toPx()
        listOf(1f to 0.80f, 0.72f to 0.55f, 0.44f to 0.32f).forEachIndexed { index, (scale, share) ->
            val d = size.width * scale
            val topLeft = Offset((size.width - d) / 2f + stroke / 2f, (size.height - d) / 2f + stroke / 2f)
            val arc = Size(d - stroke, d - stroke)
            drawArc(PremiumVisualTokens.darkSurface, -90f, 360f, false, topLeft, arc, style = Stroke(stroke))
            drawArc(PremiumVisualTokens.darkCoffee.copy(alpha = 1f - index * 0.25f), -90f, 360f * share,
                false, topLeft, arc, style = Stroke(stroke, cap = StrokeCap.Round))
        }
    }
}
