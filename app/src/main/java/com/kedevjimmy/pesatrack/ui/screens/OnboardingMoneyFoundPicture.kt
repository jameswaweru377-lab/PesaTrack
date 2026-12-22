package com.kedevjimmy.pesatrack.ui.screens

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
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

private enum class Spent(@StringRes val label: Int, @DrawableRes val icon: Int) {
    SMOCHA(R.string.welcome_spent_smocha, R.drawable.onboarding_spent_smocha),
    MUTURA(R.string.welcome_spent_mutura, R.drawable.onboarding_spent_mutura),
    NYAMA(R.string.welcome_spent_nyama, R.drawable.onboarding_spent_nyama),
    BODA(R.string.welcome_spent_boda, R.drawable.onboarding_spent_boda),
    BANDOS(R.string.welcome_spent_bandos, R.drawable.onboarding_spent_bandos),
    FULIZA(R.string.welcome_spent_fuliza, R.drawable.onboarding_spent_fuliza)
}

/** What the person says, what the app answers, and the list on its screen. */
private class MoneyTalk(@StringRes val question: Int, @StringRes val answer: Int, vararg val spent: Spent)

private val moneyTalks = listOf(
    MoneyTalk(R.string.welcome_talk_where, R.string.welcome_talk_where_answer, Spent.BODA, Spent.NYAMA, Spent.BANDOS),
    MoneyTalk(R.string.welcome_talk_yesterday, R.string.welcome_talk_yesterday_answer, Spent.SMOCHA, Spent.FULIZA, Spent.BANDOS),
    MoneyTalk(R.string.welcome_talk_salary, R.string.welcome_talk_salary_answer, Spent.MUTURA, Spent.NYAMA, Spent.BODA),
    // The same thing three times is the joke, so these are counted.
    MoneyTalk(R.string.welcome_talk_nothing, R.string.welcome_talk_nothing_answer, Spent.SMOCHA, Spent.SMOCHA, Spent.SMOCHA),
    MoneyTalk(R.string.welcome_talk_together, R.string.welcome_talk_together_answer, Spent.SMOCHA, Spent.MUTURA, Spent.BANDOS)
)
internal val moneyTalkCount = moneyTalks.size

/**
 * "Where did my money go?" and the app finds it. The words are part of the picture, so they grow with it and not with
 * the text size; a screen reader hears them as one description instead.
 */
@Composable
internal fun OnboardingMoneyFoundPicture(talk: Int, modifier: Modifier = Modifier) {
    val scene = moneyTalks[talk]
    val picture = painterResource(R.drawable.onboarding_money_found)
    val question = stringResource(scene.question)
    val answer = stringResource(scene.answer)
    val description = stringResource(R.string.welcome_picture_description, question, answer).replace('\n', ' ')
    val counted = scene.spent.distinct().size == 1
    val spent = scene.spent.mapIndexed { index, item ->
        val label = stringResource(item.label)
        painterResource(item.icon) to if (counted) "$label ${index + 1}" else label
    }
    val measurer = rememberTextMeasurer()
    val words = MaterialTheme.typography.bodyMedium.copy(color = PesaDesignTokens.waveHeader, fontSize = 14.5.sp,
        lineHeight = 19.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
    // One unit of the board is one pixel here; the canvas scales the whole board.
    val board = Density(1f, 1f)
    Canvas(modifier.widthIn(max = 480.dp).fillMaxWidth().aspectRatio(BOARD_WIDTH / BOARD_HEIGHT)
        .semantics { contentDescription = description }) {
        with(picture) { draw(size) }
        scale(size.width / BOARD_WIDTH, pivot = Offset.Zero) {
            speechBubble(measurer.measure(question, words, density = board), centre = 95f, bottom = 56f, tip = Offset(104f, 72f))
            speechBubble(measurer.measure(answer, words, density = board), centre = 302f, bottom = 46f, tip = Offset(300f, 57f))
            rotate(4f, pivot = Offset(300f, 140f)) {
                spent.forEachIndexed { index, (icon, label) ->
                    val middle = 133f + 30f * index
                    translate(256f, middle - 12f) { with(icon) { draw(Size(24f, 24f)) } }
                    val line = measurer.measure(label, words.copy(fontSize = 13.sp), density = board)
                    drawText(line, topLeft = Offset(286f, middle - line.size.height / 2f))
                }
            }
        }
    }
}

/** As wide and tall as its words, growing upwards from [bottom]. */
private fun DrawScope.speechBubble(words: TextLayoutResult, centre: Float, bottom: Float, tip: Offset) {
    val bubble = Size(words.size.width + 28f, words.size.height + 14f)
    val corner = Offset(centre - bubble.width / 2f, bottom - bubble.height)
    drawPath(Path().apply {
        moveTo(tip.x - 8f, bottom - 4f); lineTo(tip.x, tip.y); lineTo(tip.x + 12f, bottom - 4f); close()
    }, PesaDesignTokens.waveOnHeader)
    drawRoundRect(PesaDesignTokens.waveOnHeader, corner, bubble, CornerRadius(17f))
    drawText(words, topLeft = corner + Offset(14f, 7f))
}
