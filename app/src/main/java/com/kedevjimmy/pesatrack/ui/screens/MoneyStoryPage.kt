package com.kedevjimmy.pesatrack.ui.screens

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.kedevjimmy.pesatrack.R
import com.kedevjimmy.pesatrack.data.local.LedgerUpdateBus
import com.kedevjimmy.pesatrack.domain.model.KesMoneyFormat
import com.kedevjimmy.pesatrack.ui.theme.PesaDesignTokens
import com.kedevjimmy.pesatrack.ui.theme.WaveStatusBar
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** A month or a year, one fact on each full page. Tap the right side to go on and the left side to go back. */
@Composable
internal fun MoneyStoryPage(ofYear: Boolean, atMs: Long, close: () -> Unit) {
    val context = LocalContext.current
    val revision by LedgerUpdateBus.state.collectAsState()
    var story by remember { mutableStateOf<MoneyStory?>(null) }
    var failed by remember { mutableStateOf(false) }
    var retry by remember { mutableIntStateOf(0) }
    LaunchedEffect(ofYear, atMs, revision.revision, retry) {
        failed = false
        try { story = withContext(Dispatchers.IO) { readMoneyStory(context, ofYear, atMs) } }
        catch (cancelled: CancellationException) { throw cancelled }
        catch (_: Exception) { android.util.Log.e("PesaTrackStory", "Could not read the story"); failed = story == null }
    }
    BackHandler(onBack = close)
    val shown = story
    if (shown == null) {
        WaveStatusBar.LightIcons()
        Column(Modifier.fillMaxSize().background(PesaDesignTokens.waveHeader).safeDrawingPadding().padding(24.dp)) {
            IconButton(close, Modifier.align(Alignment.End)) { Icon(Icons.Rounded.Close, stringResource(R.string.story_close), tint = PesaDesignTokens.waveOnHeader) }
            if (failed) {
                Text(stringResource(R.string.rpt_error), color = PesaDesignTokens.waveOnHeader)
                TextButton({ retry++ }) { Text(stringResource(R.string.rpt_retry), color = PesaDesignTokens.waveOnHeader) }
            } else LinearProgressIndicator(Modifier.fillMaxWidth(), color = PesaDesignTokens.waveOnHeader)
        }
    } else StoryPages(shown, close)
}

private fun colorsOf(page: StoryPage) = when (page) {
    StoryPage.COVER -> PesaDesignTokens.storyCover
    StoryPage.MONEY_IN -> PesaDesignTokens.storyIn
    StoryPage.MONEY_OUT -> PesaDesignTokens.storyOut
    StoryPage.BIGGEST -> PesaDesignTokens.storyBiggest
    StoryPage.CHAPATI -> PesaDesignTokens.storyChapati
    StoryPage.BUSY_DAY -> PesaDesignTokens.storyBusy
    StoryPage.FEES -> PesaDesignTokens.storyFees
    StoryPage.SLIP -> PesaDesignTokens.storySlip
}

@Composable
private fun StoryPages(story: MoneyStory, close: () -> Unit) {
    var hidden by balanceMaskState()
    val pages = story.pages
    var chosen by rememberSaveable { mutableIntStateOf(0) }
    val at = chosen.coerceIn(pages.indices)
    val page = pages[at]
    val colors = colorsOf(page)
    val next = { chosen = (at + 1).coerceAtMost(pages.lastIndex) }
    val before = { chosen = (at - 1).coerceAtLeast(0) }
    key(colors.ink) { if (colors.ink == PesaDesignTokens.waveOnHeader) WaveStatusBar.LightIcons() else WaveStatusBar.DarkIcons() }
    val nextWords = stringResource(R.string.story_next)
    val beforeWords = stringResource(R.string.story_before)
    val place = stringResource(R.string.story_place, at + 1, pages.size)
    Column(Modifier.fillMaxSize().background(colors.sky).pointerInput(pages.size) {
        detectTapGestures { tap -> if (tap.x < size.width / 3f) chosen = (chosen - 1).coerceAtLeast(0) else chosen = (chosen + 1).coerceAtMost(pages.lastIndex) }
    }.testTag("money-story")) {
        Column(Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))) {
            // The whole row is one control for a screen reader; a tap anywhere on the page does the same.
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp).semantics(mergeDescendants = true) {
                contentDescription = place
                liveRegion = LiveRegionMode.Polite
                onClick(nextWords) { next(); true }
                customActions = listOf(CustomAccessibilityAction(beforeWords) { before(); true })
            }.padding(vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                pages.indices.forEach { index ->
                    Box(Modifier.weight(1f).height(4.dp).background(colors.ink.copy(alpha = if (index <= at) 1f else .28f), CircleShape))
                }
            }
            Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(planDate(story.startMs, if (story.ofYear) "yyyy" else "MMMM yyyy"), Modifier.weight(1f), colors.ink, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                IconButton({ hidden = !hidden }) { Icon(if (hidden) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                    stringResource(if (hidden) R.string.plan_show_amounts else R.string.plan_hide_amounts), tint = colors.ink) }
                IconButton(close) { Icon(Icons.Rounded.Close, stringResource(R.string.story_close), tint = colors.ink) }
            }
        }
        key(page) { StoryBody(story, page, colors, pages.size, hidden) }
    }
}

private class StoryWords(val label: String, val figure: String, val line: String?, val joke: String, val meaning: String)

@Composable
private fun wordsOf(story: MoneyStory, page: StoryPage, count: Int, hidden: Boolean): StoryWords {
    val money = { minor: Long -> if (hidden) PLAN_MASK else KesMoneyFormat.amount(minor) }
    val month = @Composable { ms: Long -> planDate(ms, "MMMM") }
    val year = planDate(story.startMs, "yyyy")
    return when (page) {
        StoryPage.COVER -> StoryWords(stringResource(if (story.ofYear) R.string.story_year_title else R.string.story_month_title), if (story.ofYear) year else month(story.startMs),
            stringResource(if (story.ofYear) R.string.story_year_line else R.string.story_month_line, count), stringResource(R.string.story_start), listOfNotNull(
                stringResource(R.string.story_start_mean),
                if (story.finished) null else stringResource(R.string.story_so_far, planDate(System.currentTimeMillis(), "d MMMM")),
                story.recordsFromMs?.let { stringResource(R.string.story_from, month(it)) },
                story.missingMs.takeIf { it.isNotEmpty() }?.let { pluralStringResource(R.plurals.story_missing, it.size, it.map { at -> month(at) }.joinToString()) }
            ).joinToString(" "))
        StoryPage.MONEY_IN -> StoryWords(stringResource(R.string.rcp_in), money(story.incomeMinor), listOfNotNull(
            story.incomePlaces.takeIf { it > 0 }?.let { pluralStringResource(R.plurals.story_places, it, it) },
            story.bestMonth?.let { (at, minor) -> if (hidden) stringResource(R.string.story_best_hidden, month(at)) else stringResource(R.string.story_best, month(at), KesMoneyFormat.number(minor)) }
        ).joinToString(" "), stringResource(R.string.story_in_joke), stringResource(R.string.story_in_mean))
        StoryPage.MONEY_OUT -> {
            val out = story.outMinor ?: 0L
            val share = perHundred(out, story.incomeMinor)
            StoryWords(stringResource(R.string.story_out), money(out), when {
                hidden || share == null -> null
                out > story.incomeMinor -> stringResource(R.string.story_out_more)
                else -> stringResource(R.string.story_out_share, share)
            }, stringResource(R.string.story_out_joke), stringResource(R.string.story_out_mean))
        }
        StoryPage.BIGGEST -> {
            val biggest = story.biggest
            val day = planDate(biggest?.atMs ?: story.startMs, "d MMMM")
            StoryWords(stringResource(R.string.story_biggest), money(biggest?.amountMinor ?: 0L), biggest?.name?.let { stringResource(R.string.story_biggest_to, it, day) } ?: stringResource(R.string.story_biggest_on, day),
                stringResource(R.string.story_biggest_joke), stringResource(R.string.story_biggest_mean))
        }
        StoryPage.CHAPATI -> {
            val (name, minor) = story.groups.maxBy { it.second }
            val share = story.outMinor?.let { perHundred(minor, it) }?.takeIf { it <= 100 }
            val rent = name == "Rent"
            StoryWords(stringResource(R.string.rpt_chapati), groupName(name), if (hidden || share == null) null else stringResource(R.string.story_chapati_share, share),
                stringResource(if (rent) R.string.story_rent_joke else R.string.story_chapati_joke), stringResource(if (rent) R.string.story_rent_mean else R.string.story_chapati_mean))
        }
        StoryPage.BUSY_DAY -> {
            val days = story.weekdays.orEmpty()
            val top = days.indices.maxBy { days[it] }
            val name = weekdayName(top)
            StoryWords(stringResource(R.string.story_busy), name, if (hidden) null else stringResource(R.string.story_busy_line, KesMoneyFormat.amount(days[top]), name),
                stringResource(if (top == FRIDAY) R.string.story_friday_joke else R.string.story_busy_joke), stringResource(if (top == FRIDAY) R.string.story_friday_mean else R.string.story_busy_mean))
        }
        StoryPage.FEES -> StoryWords(stringResource(R.string.story_fees), money(story.feesMinor), story.feeCount?.let { times ->
            // Whole shillings, rounded: "about" is on the page.
            val each = (story.feesMinor / times + 50L).let { it - it % 100L }
            if (hidden || each <= 0L) pluralStringResource(R.plurals.story_charges, times, times) else pluralStringResource(R.plurals.story_charges_each, times, times, KesMoneyFormat.number(each))
        }, stringResource(R.string.story_fees_joke), stringResource(R.string.story_fees_mean))
        StoryPage.SLIP -> {
            val after = java.util.Calendar.getInstance(com.kedevjimmy.pesatrack.domain.rules.LedgerClock.zone).apply { timeInMillis = story.startMs; add(java.util.Calendar.YEAR, 1) }.timeInMillis
            StoryWords(stringResource(if (story.ofYear) R.string.story_slip_year else R.string.story_slip_month), stringResource(R.string.story_thanks, if (story.ofYear) year else swahiliMonth(story.startMs)), null,
                when {
                    !story.finished -> stringResource(R.string.story_not_over)
                    story.ofYear -> stringResource(R.string.story_bye, planDate(after, "yyyy"))
                    else -> stringResource(R.string.story_bye, swahiliMonth(story.startMs, 1))
                }, when {
                    !story.finished -> stringResource(if (story.ofYear) R.string.story_year_runs else R.string.story_month_runs)
                    story.ofYear -> stringResource(R.string.story_bye_mean, planDate(after, "yyyy"))
                    else -> stringResource(R.string.story_bye_mean, planDate(nextMonth(story.startMs), "MMMM"))
                })
        }
    }
}

private const val FRIDAY = 4
private const val SHARE_FRAMES = 60

// 5 January 1970 was a Monday; noon keeps it on the same day in every zone.
@Composable
private fun weekdayName(day: Int, pattern: String = "EEEE") = planDate((4L + day) * 86_400_000L + 43_200_000L, pattern)
private fun nextMonth(atMs: Long) = java.util.Calendar.getInstance(com.kedevjimmy.pesatrack.domain.rules.LedgerClock.zone).apply { timeInMillis = atMs; add(java.util.Calendar.MONTH, 1) }.timeInMillis

@Composable
private fun ColumnScope.StoryBody(story: MoneyStory, page: StoryPage, colors: PesaDesignTokens.StoryColors, count: Int, hidden: Boolean) {
    val words = wordsOf(story, page, count, hidden)
    val large = planLargeText()
    val bottom = Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
    // Pages always fit at normal text; larger text scrolls instead of squeezing the picture away.
    Column(Modifier.weight(1f).then(if (large || page == StoryPage.SLIP) Modifier.background(colors.ground).verticalScroll(rememberScrollState()) else Modifier)) {
        Column(Modifier.fillMaxWidth().background(colors.sky).padding(start = 24.dp, end = 24.dp, top = 14.dp)) {
            Text(words.label, color = colors.ink, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text(words.figure, Modifier.semantics { heading() }, colors.ink, autoSize = TextAutoSize.StepBased(24.sp, when (page) { StoryPage.COVER -> if (story.ofYear) 96.sp else 60.sp; StoryPage.SLIP -> 42.sp; else -> 54.sp }),
                fontWeight = FontWeight.ExtraBold, letterSpacing = (-1.5).sp, maxLines = 1, lineHeight = 1.1.em)
            words.line?.takeIf(String::isNotBlank)?.let { Text(it, Modifier.padding(top = 8.dp), colors.ink, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold) }
        }
        if (page == StoryPage.SLIP) StorySlip(story, words, colors, hidden, bottom)
        else {
            val art = if (large) Modifier.height(260.dp) else Modifier.weight(1f)
            when (page) {
                StoryPage.CHAPATI -> StoryChapati(story.groups, colors, hidden, if (large) Modifier else Modifier.weight(1f))
                StoryPage.BUSY_DAY -> StoryWeek(story.weekdays.orEmpty(), colors, hidden, art)
                else -> StoryArt(page, colors, art.fillMaxWidth().background(colors.sky))
            }
            StoryJoke(words, colors, bottom.padding(bottom = 32.dp))
        }
    }
}

@Composable
private fun StoryJoke(words: StoryWords, colors: PesaDesignTokens.StoryColors, modifier: Modifier) =
    Box(Modifier.fillMaxWidth().background(colors.ground)) {
        Column(modifier.padding(start = 24.dp, end = 24.dp, top = 20.dp)) {
            Text(words.joke, color = colors.ink, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.ExtraBold)
            Text(words.meaning, Modifier.padding(top = 4.dp), colors.ink, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
        }
    }

/** One shilling standing at [x], [foot], on a picture 390 wide. */
private fun DrawScope.shilling(painter: Painter, x: Float, foot: Float, size: Float, flip: Boolean = false) = translate(x - 26f * size, foot - 51f * size) {
    scale(if (flip) -1f else 1f, 1f, Offset(26f * size, 0f)) { with(painter) { draw(Size(56f * size, 52f * size)) } }
}

/** Decoration only: every fact is in the words. */
@Composable
private fun StoryArt(page: StoryPage, colors: PesaDesignTokens.StoryColors, modifier: Modifier) {
    val happy = painterResource(R.drawable.payment_shilling_happy)
    val going = painterResource(R.drawable.payment_shilling)
    Canvas(modifier.clearAndSetSemantics {}) {
        // Drawn on a page 390 wide, and made smaller when the page is short so nothing is cut off.
        val need = when (page) { StoryPage.BIGGEST -> 290f; StoryPage.FEES -> 300f; StoryPage.COVER -> 330f; else -> 170f }
        val unit = minOf(size.width / 390f, size.height / need)
        val wide = size.width / unit
        val high = size.height / unit
        val side = (wide - 390f) / 2f
        val floor = if (page == StoryPage.COVER) high else maxOf(need - 20f, high * .56f)
        scale(unit, unit, Offset.Zero) {
            if (page != StoryPage.COVER) {
                drawRect(colors.ground, Offset(0f, floor), Size(wide, high - floor + 1f))
                drawRect(colors.edge, Offset(0f, floor - 3f), Size(wide, 6f))
            }
            translate(side, 0f) { when (page) {
                StoryPage.COVER -> {
                    val sways = listOf(PesaDesignTokens.waveRibbons[0].first, PesaDesignTokens.waveRibbons[0].second, PesaDesignTokens.waveRibbons[1].second, PesaDesignTokens.waveRibbons[2].second)
                    val top = (high - 330f) / 2f
                    sways.forEachIndexed { index, color ->
                        val y = top + index * 50f
                        drawPath(Path().apply {
                            moveTo(-side - 10f, y + 60f); cubicTo(90f, y - 10f, 170f, y + 90f, 260f, y + 20f); cubicTo(310f, y - 20f, 360f, y - 45f, wide - side + 10f, y - 40f)
                            lineTo(wide - side + 10f, y + 20f); cubicTo(330f, y + 20f, 290f, y + 90f, 200f, y + 110f); cubicTo(120f, y + 125f, 60f, y + 70f, -side - 10f, y + 130f); close()
                        }, color)
                    }
                    shilling(happy, 195f, top + 215f, 2.6f)
                }
                StoryPage.MONEY_IN -> { shilling(happy, 70f, floor, 1.5f); shilling(happy, 195f, floor, 2f); shilling(happy, 320f, floor, 1.5f, true) }
                StoryPage.MONEY_OUT -> {
                    drawRoundRect(PesaDesignTokens.waveOpening, Offset(6f, floor - 146f), Size(92f, 146f), CornerRadius(6f))
                    drawRoundRect(PesaDesignTokens.waveHeader, Offset(16f, floor - 134f), Size(72f, 134f), CornerRadius(3f))
                    drawCircle(PesaDesignTokens.waveSun, 4f, Offset(78f, floor - 64f))
                    listOf(150f to 1.1f, 222f to 1.35f, 312f to 1.7f).forEach { (x, size) -> shilling(going, x, floor, size) }
                    listOf(122f to 80f, 190f to 92f, 274f to 102f).forEach { (x, up) -> drawLine(colors.ink, Offset(x, floor - up), Offset(x - 22f, floor - up), 3f, alpha = .5f) }
                }
                StoryPage.BIGGEST -> {
                    listOf(listOf(80f, 58f, 13f, 3f), listOf(195f, 92f, 13f, 14f), listOf(312f, 58f, 13f, 5f)).forEach { (x, w, h, many) ->
                        repeat(many.toInt()) { row ->
                            val corner = Offset(x - w / 2, floor - 3f - h * (row + 1))
                            drawRoundRect(PesaDesignTokens.receiptPaper, corner, Size(w, h), CornerRadius(h / 2))
                            drawRoundRect(colors.ink, corner, Size(w, h), CornerRadius(h / 2), Stroke(2f))
                        }
                    }
                    shilling(happy, 195f, floor - 3f - 13f * 14f, 1.4f)
                }
                else -> {
                    val top = floor - 226f
                    fun coin(x: Float, y: Float) { drawOval(PesaDesignTokens.waveSun, Offset(x - 15f, y - 9f), Size(30f, 18f)); drawOval(PesaDesignTokens.waveCoinEdge, Offset(x - 15f, y - 9f), Size(30f, 18f), style = Stroke(1.5f)) }
                    drawRect(colors.ink, Offset(120f, top + 14f), Size(150f, 40f), alpha = .16f)
                    drawRoundRect(colors.ink, Offset(94f, top + 54f), Size(202f, 168f), CornerRadius(34f), alpha = .16f)
                    repeat(42) { coin(118f + (it * 37) % 152, floor - 18f - (it / 6) * 17f) }
                    drawRoundRect(PesaDesignTokens.waveRibbons[2].second, Offset(112f, top), Size(166f, 18f), CornerRadius(7f))
                    coin(196f, top - 24f); coin(206f, top - 48f)
                }
            } }
        }
    }
}

@Composable
private fun StoryChapati(groups: List<Pair<String, Long>>, colors: PesaDesignTokens.StoryColors, hidden: Boolean, modifier: Modifier) {
    val other = stringResource(R.string.rpt_ring_other)
    val slices = remember(groups, other) { ringSlices(groups, other) }
    val named = listOf(PesaDesignTokens.waveOpening) + PesaDesignTokens.waveParts
    val shades = slices.mapIndexed { index, slice -> if (slice.label == other) PesaDesignTokens.receiptMuted else named[index % named.size] }
    Column(modifier.fillMaxWidth().padding(horizontal = 40.dp, vertical = 12.dp), Arrangement.SpaceEvenly, Alignment.CenterHorizontally) {
        Chapati(slices.map { it.fraction }, shades, 204.dp)
        Column { slices.forEachIndexed { index, slice ->
            Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
                Box(Modifier.size(12.dp).background(shades[index], MaterialTheme.shapes.extraSmall))
                Text(groupName(slice.label), Modifier.weight(1f), colors.ink, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Bold)
                Text(if (hidden) PLAN_MASK else KesMoneyFormat.number(slice.amountMinor), color = colors.ink, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.ExtraBold)
            }
        } }
    }
}

/** Each building is as tall as what went out on that day of the week. Hidden amounts make them all the same. */
@Composable
private fun StoryWeek(days: List<Long>, colors: PesaDesignTokens.StoryColors, hidden: Boolean, modifier: Modifier) {
    val happy = painterResource(R.drawable.payment_shilling_happy)
    val top = days.indices.maxBy { days[it] }
    Column(modifier.padding(horizontal = 20.dp).clearAndSetSemantics {}, Arrangement.Center) {
        Canvas(Modifier.fillMaxWidth().weight(1f, false).heightIn(max = 280.dp).fillMaxHeight()) {
            val slot = size.width / days.size
            val width = slot * .76f
            val stand = 26.dp.toPx()
            val tallest = size.height - 52.dp.toPx() * 1.15f - 6.dp.toPx()
            days.forEachIndexed { index, minor ->
                val share = if (hidden) .5f else (minor.toDouble() / days[top]).toFloat()
                val high = if (minor <= 0L && !hidden) 0f else maxOf(tallest * share, stand)
                val left = slot * index + (slot - width) / 2
                val roof = size.height - high
                drawRoundRect(if (index == top) PesaDesignTokens.waveSun else PesaDesignTokens.storyBuilding, Offset(left, roof), Size(width, high), CornerRadius(6.dp.toPx()))
                var floor = roof + 10.dp.toPx()
                while (floor + 9.dp.toPx() < size.height - 6.dp.toPx()) {
                    listOf(.2f, .58f).forEach { drawRoundRect(if (index == top) PesaDesignTokens.storyWindow else PesaDesignTokens.waveHeader, Offset(left + width * it, floor), Size(width * .22f, 9.dp.toPx()), CornerRadius(2.dp.toPx()), alpha = .55f) }
                    floor += 20.dp.toPx()
                }
                if (index == top) shilling(happy, left + width / 2, roof, 1.15f.dp.toPx())
            }
        }
        Box(Modifier.fillMaxWidth().height(6.dp).background(colors.edge))
        Row(Modifier.fillMaxWidth().padding(top = 8.dp)) {
            days.indices.forEach { Text(weekdayName(it, "EEE").take(if (planLargeText()) 1 else 3), Modifier.weight(1f), if (it == top) PesaDesignTokens.waveSun else colors.ink, autoSize = TextAutoSize.StepBased(10.sp, 14.sp),
                fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, maxLines = 1) }
        }
    }
}

/** The end of the story. What is shared hides its amounts unless the person asks for them. */
@Composable
private fun StorySlip(story: MoneyStory, words: StoryWords, colors: PesaDesignTokens.StoryColors, hidden: Boolean, bottom: Modifier) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val printer = rememberSlipPrinter(story.startMs, true)
    var withAmounts by rememberSaveable { mutableStateOf(false) }
    var taking by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    // Whether the paper last drawn had its amounts covered. Written while drawing, so it is not state.
    val drawn = remember { arrayOfNulls<Boolean>(1) }
    val title = stringResource(R.string.story_share_title)
    Column(bottom.padding(start = 24.dp, end = 24.dp, bottom = 24.dp), Arrangement.spacedBy(18.dp)) {
        Box(Modifier.fillMaxWidth().padding(top = 18.dp), Alignment.TopCenter) {
            val covered = hidden || taking && !withAmounts
            PrinterAndPaper(printer) { stamp -> Box(Modifier.drawWithContent { drawContent(); drawn[0] = covered }) { StoryPaper(story, covered, stamp) } }
        }
        Column {
            Text(words.joke, color = colors.ink, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.ExtraBold)
            Text(words.meaning, Modifier.padding(top = 4.dp), colors.ink, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
        }
        if (failed) Text(stringResource(R.string.story_not_shared), color = colors.ink, fontWeight = FontWeight.Bold)
        val ready = printer.done && !taking
        FlowRow(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp), Arrangement.spacedBy(10.dp)) {
            val button = Modifier.weight(1f).heightIn(min = 54.dp)
            Button(printer::again, button, ready, MaterialTheme.shapes.medium, storyButton(PesaDesignTokens.waveHeader, PesaDesignTokens.waveOnHeader)) { Text(stringResource(R.string.rcp_again), fontWeight = FontWeight.Bold, textAlign = TextAlign.Center) }
            Button({
                val cover = hidden || !withAmounts
                failed = false; taking = true; drawn[0] = null
                scope.launch {
                    try {
                        // The picture is taken only once the paper is drawn the way it was asked for; otherwise nothing is sent.
                        var frames = 0
                        while (drawn[0] != cover && frames++ < SHARE_FRAMES) withFrameNanos {}
                        failed = drawn[0] != cover || !sharePicture(context, printer::takePicture, title)
                    } finally { taking = false }
                }
            }, button, ready, MaterialTheme.shapes.medium, storyButton(PesaDesignTokens.waveOnHeader, PesaDesignTokens.waveHeader)) {
                Text(stringResource(if (withAmounts && !hidden) R.string.story_share_amounts else R.string.story_share), fontWeight = FontWeight.Bold, textAlign = TextAlign.Center) }
        }
        if (!hidden) TextButton({ withAmounts = !withAmounts }, enabled = ready) {
            Text(stringResource(if (withAmounts) R.string.story_leave_out else R.string.story_put_in), color = colors.ink, fontWeight = FontWeight.Bold) }
    }
}

@Composable
private fun storyButton(back: androidx.compose.ui.graphics.Color, ink: androidx.compose.ui.graphics.Color) =
    ButtonDefaults.buttonColors(back, ink, back.copy(alpha = .6f), ink.copy(alpha = .8f))

@Composable
private fun StoryPaper(story: MoneyStory, hidden: Boolean, stamp: () -> Float) =
    Column(Modifier.fillMaxWidth().background(PesaDesignTokens.receiptPaper, TORN).padding(start = 20.dp, end = 20.dp, top = 18.dp, bottom = 28.dp)) {
        val money = { minor: Long -> if (hidden) PLAN_MASK else KesMoneyFormat.number(minor) }
        val unknown = stringResource(R.string.home_unavailable)
        val year = planDate(story.startMs, "yyyy")
        Text("PESATRACK", Modifier.fillMaxWidth(), PesaDesignTokens.receiptInk, style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.ExtraBold, letterSpacing = 2.sp, textAlign = TextAlign.Center)
        ReceiptNote(if (story.ofYear) stringResource(R.string.story_slip_heading, year) else stringResource(R.string.rcp_heading, swahiliMonth(story.startMs), year))
        if (!story.finished) ReceiptNote(stringResource(R.string.rcp_so_far, planDate(System.currentTimeMillis(), "d MMMM")))
        ReceiptRule()
        ReceiptLine(stringResource(R.string.rcp_in), money(story.incomeMinor))
        ReceiptRule()
        ReceiptLine(stringResource(R.string.story_out), story.outMinor?.let(money) ?: unknown)
        ReceiptRule()
        ReceiptLine(stringResource(R.string.story_slip_fees), money(story.feesMinor))
        ReceiptRule()
        val left = story.leftMinor
        // Said the same way with the amounts hidden: a shared slip must not tell who spent more than came in.
        if (left != null && left < 0L && !hidden) ReceiptLine(stringResource(R.string.rcp_short), KesMoneyFormat.number(left).removePrefix(KesMoneyFormat.MINUS), bold = true)
        else ReceiptLine(stringResource(R.string.story_slip_left), left?.let(money) ?: unknown, bold = true)
        ReceiptStamp(stringResource(when { !story.finished -> R.string.rcp_stamp_open; story.ofYear -> R.string.story_stamp_year; else -> R.string.rcp_stamp_done }), stamp)
    }

/** One picture at a time in the app's own cache, readable only by the app the person picks. */
private suspend fun sharePicture(context: Context, take: suspend () -> Bitmap, title: String): Boolean = try {
    val picture = take()
    val file = withContext(Dispatchers.IO) {
        File(File(context.cacheDir, "shared").apply { mkdirs() }, "PesaTrack.png").apply { outputStream().use { check(picture.compress(Bitmap.CompressFormat.PNG, 100, it)) } }
    }
    val uri = FileProvider.getUriForFile(context, context.packageName + ".shared", file)
    val send = Intent(Intent.ACTION_SEND).setType("image/png").putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    send.clipData = ClipData.newRawUri(null, uri)
    context.startActivity(Intent.createChooser(send, title))
    true
} catch (cancelled: CancellationException) { throw cancelled } catch (_: Exception) {
    android.util.Log.e("PesaTrackStory", "Could not share the slip")
    false
}
