package com.kedevjimmy.pesatrack.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kedevjimmy.pesatrack.R
import com.kedevjimmy.pesatrack.ui.theme.PesaDesignTokens

private const val BOARD_WIDTH = 390f
private const val BOARD_HEIGHT = 256f

/**
 * "Where did my money go?" and the app finds it. The words are part of the picture, so they grow with it and not with
 * the text size; a screen reader hears one description instead.
 */
@Composable
internal fun OnboardingMoneyFoundPicture(modifier: Modifier = Modifier) {
    val picture = painterResource(R.drawable.onboarding_money_found)
    val description = stringResource(R.string.welcome_picture_description)
    val question = stringResource(R.string.welcome_picture_question)
    val answer = stringResource(R.string.welcome_picture_answer)
    val places = listOf(R.string.welcome_picture_boda, R.string.welcome_picture_nyama, R.string.welcome_picture_bundles)
        .map { stringResource(it) }
    val measurer = rememberTextMeasurer()
    val words = MaterialTheme.typography.bodyMedium.copy(color = PesaDesignTokens.waveHeader, fontSize = 14.5.sp,
        lineHeight = 19.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
    // One unit of the board is one pixel here; the canvas scales the whole board.
    val board = Density(1f, 1f)
    Canvas(modifier.widthIn(max = 480.dp).fillMaxWidth().aspectRatio(BOARD_WIDTH / BOARD_HEIGHT)
        .semantics { contentDescription = description }) {
        with(picture) { draw(size) }
        scale(size.width / BOARD_WIDTH, pivot = Offset.Zero) {
            listOf(question to Offset(95f, 31f), answer to Offset(302f, 27f)).forEach { (text, centre) ->
                val line = measurer.measure(text, words, density = board)
                drawText(line, topLeft = centre - Offset(line.size.width / 2f, line.size.height / 2f))
            }
            rotate(4f, pivot = Offset(300f, 140f)) {
                places.forEachIndexed { index, place ->
                    val line = measurer.measure(place, words.copy(fontSize = 13.sp), density = board)
                    drawText(line, topLeft = Offset(286f, 133f + 30f * index - line.size.height / 2f))
                }
            }
        }
    }
}
