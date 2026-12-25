package com.ivor.ivormusic.ui.standby

import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.BatteryFull
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.ivor.ivormusic.R
import com.ivor.ivormusic.ui.components.SongArtwork
import com.ivor.ivormusic.ui.theme.InterFamily
import java.text.SimpleDateFormat
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.TextStyle as JavaTextStyle
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/** The Dial face's numerals. Persisted by [id]: frozen, append only. */
internal enum class DialStyle(val id: String, @StringRes val titleRes: Int) {
    TICKS("ticks", R.string.standby_dial_ticks),
    QUARTERS("quarters", R.string.standby_dial_quarters),
    HOURS("hours", R.string.standby_dial_hours),
    ROMAN("roman", R.string.standby_dial_roman);

    companion object {
        fun fromId(id: String?): DialStyle = entries.firstOrNull { it.id == id } ?: TICKS
    }
}

/** Where the Cover face puts the time. Persisted by [id]: frozen, append only. */
internal enum class CoverStyle(val id: String, @StringRes val titleRes: Int) {
    CORNER("corner", R.string.standby_cover_corner),
    CENTRE("centre", R.string.standby_cover_centre);

    companion object {
        fun fromId(id: String?): CoverStyle = entries.firstOrNull { it.id == id } ?: CORNER
    }
}

/** The small thing a painted face shows beside the time. Persisted by [id]: frozen, append only. */
internal enum class StandbyExtra(val id: String, @StringRes val titleRes: Int) {
    SONG("song", R.string.standby_extra_song),
    BATTERY("battery", R.string.standby_extra_battery),
    MOON("moon", R.string.standby_widget_moon),
    NONE("none", R.string.standby_extra_none);

    companion object {
        fun fromId(id: String?): StandbyExtra? = entries.firstOrNull { it.id == id }
    }
}

// ---------------------------------------------------------------------------
// Shared pieces
// ---------------------------------------------------------------------------

/** "THU 17", the way a watch face writes the date. */
internal fun shortDate(epochMs: Long): String =
    SimpleDateFormat("EEE d", Locale.getDefault()).format(Date(epochMs)).uppercase(Locale.getDefault())

private val detailStyle = TextStyle(
    fontFamily = InterFamily,
    fontWeight = FontWeight.SemiBold,
    fontFeatureSettings = "tnum",
    letterSpacing = (-0.01).em,
)

/** The chosen small detail, in one line or two, sized by [size]. */
@Composable
private fun Extra(
    extra: StandbyExtra,
    state: StandbyState,
    size: Dp,
    color: Color,
    page: Color,
    onPlayPause: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val font = with(LocalDensity.current) { size.toSp() }
    val style = detailStyle.copy(fontSize = font, color = color)
    when (extra) {
        StandbyExtra.NONE -> Unit
        StandbyExtra.SONG -> Row(
            modifier
                .clip(RoundedCornerShape(14.dp))
                .clickable(onClick = onPlayPause)
                .padding(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                if (state.isPaused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                contentDescription = stringResource(if (state.isPaused) R.string.cd_play else R.string.cd_pause),
                tint = color,
                modifier = Modifier.size(size * 1.6f),
            )
            Spacer(Modifier.width(size * 0.3f))
            Column(Modifier.weight(1f, fill = false)) {
                Text(state.song.title, style = style, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (state.song.artist.isNotBlank()) {
                    Text(
                        state.song.artist,
                        style = style.copy(fontSize = font * 0.8f, fontWeight = FontWeight.Medium),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        StandbyExtra.BATTERY -> {
            val battery by rememberBatteryInfo()
            battery?.let { info ->
                Row(modifier, verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        if (info.charging) Icons.Rounded.BatteryChargingFull else Icons.Rounded.BatteryFull,
                        contentDescription = null,
                        tint = color,
                        modifier = Modifier.size(size * 1.25f),
                    )
                    Spacer(Modifier.width(size * 0.15f))
                    Text(stringResource(R.string.standby_battery_percent, info.percent), style = style, maxLines = 1)
                }
            }
        }
        StandbyExtra.MOON -> {
            val phase = rememberMoonPhase()
            Row(modifier, verticalAlignment = Alignment.CenterVertically) {
                MoonDisc(phase, page, color, Modifier.size(size * 1.1f))
                Spacer(Modifier.width(size * 0.4f))
                Text(stringResource(moonName(phase)), style = style, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Digital
// ---------------------------------------------------------------------------

/** Drawn figures as large as the screen; held upright, the hours stand on the minutes. */
@Composable
internal fun DigitalFace(
    paint: StandbyPaint,
    style: DigitStyle,
    extra: StandbyExtra,
    state: StandbyState,
    onPlayPause: () -> Unit,
) {
    val context = LocalContext.current
    val now by rememberMinuteClock()
    val time = remember(now) { clockText(context, now) }
    val date = remember(now) { shortDate(now) }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        if (maxWidth > maxHeight) {
            val aside = maxWidth * 0.23f
            val pad = maxWidth * 0.055f
            val figures = min((maxWidth - aside - pad * 2.6f).value / blockTimeAspect(time), maxHeight.value * 0.72f).dp
            val detail = maxHeight * 0.072f
            Row(
                Modifier.fillMaxSize().padding(horizontal = pad),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    BlockTime(time, figures, style, paint.headline)
                }
                Spacer(Modifier.width(pad * 0.6f))
                Column(
                    Modifier.width(aside).height(figures),
                    verticalArrangement = Arrangement.SpaceBetween,
                ) {
                    DateLabel(date, detail, paint.headline)
                    Extra(extra, state, detail * 0.68f, paint.ink, paint.page, onPlayPause)
                }
            }
        } else {
            val hour = time.substringBefore(':')
            val minute = time.substringAfter(':')
            val figures = min(maxWidth.value * 0.76f / blockTimeAspect("00"), maxHeight.value * 0.31f).dp
            val detail = maxWidth * 0.06f
            Column(
                Modifier.fillMaxSize().padding(vertical = maxHeight * 0.07f, horizontal = maxWidth * 0.08f),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                DateLabel(date, detail, paint.headline)
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    BlockTime(hour, figures, style, paint.headline)
                    Spacer(Modifier.height(figures * 0.12f))
                    BlockTime(minute, figures, style, paint.headline)
                }
                Box(Modifier.height(detail * 2.6f), contentAlignment = Alignment.Center) {
                    Extra(extra, state, detail * 0.8f, paint.ink, paint.page, onPlayPause)
                }
            }
        }
    }
}

@Composable
private fun DateLabel(text: String, size: Dp, color: Color) {
    Text(
        text,
        style = detailStyle.copy(fontSize = with(LocalDensity.current) { size.toSp() }, color = color),
        maxLines = 1,
        softWrap = false,
    )
}

// ---------------------------------------------------------------------------
// Dial
// ---------------------------------------------------------------------------

/**
 * Where the ray at [minute] (0 to 60, twelve at the top) leaves a box of
 * half-size [halfW] by [halfH] around the origin: a dial as wide as the
 * screen, not a circle in the middle of it.
 */
internal fun dialEdge(minute: Float, halfW: Float, halfH: Float): Offset {
    val angle = Math.toRadians(minute * 6.0)
    val dx = sin(angle).toFloat()
    val dy = -cos(angle).toFloat()
    val reach = min(
        if (abs(dx) < 1e-4f) Float.MAX_VALUE else halfW / abs(dx),
        if (abs(dy) < 1e-4f) Float.MAX_VALUE else halfH / abs(dy),
    )
    return Offset(dx * reach, dy * reach)
}

/** The hours that get a numeral. A wide dial has no room for the four beside twelve and six. */
internal fun dialNumerals(style: DialStyle, wide: Boolean): List<Int> = when (style) {
    DialStyle.TICKS -> emptyList()
    DialStyle.QUARTERS, DialStyle.ROMAN -> listOf(12, 3, 6, 9)
    DialStyle.HOURS -> (1..12).filterNot { wide && it in setOf(1, 5, 7, 11) }
}

private fun roman(hour: Int): String = when (hour) {
    12 -> "XII"
    3 -> "III"
    6 -> "VI"
    else -> "IX"
}

/** An analog clock whose dial is the whole screen, its marks running out to the edges. */
@Composable
internal fun DialFace(
    paint: StandbyPaint,
    style: DialStyle,
    extra: StandbyExtra,
    state: StandbyState,
    onPlayPause: () -> Unit,
) {
    val now by rememberMinuteClock()
    val measurer = rememberTextMeasurer()
    val base = MaterialTheme.typography.displayLarge.copy(
        fontWeight = FontWeight.SemiBold,
        letterSpacing = (-0.03).em,
        lineHeight = 1.em,
        color = paint.ink,
    )
    BoxWithConstraints(Modifier.fillMaxSize().padding(14.dp)) {
        val wide = maxWidth > maxHeight
        val short = if (wide) maxHeight else maxWidth
        val fontSize = with(LocalDensity.current) {
            (short * if (style == DialStyle.HOURS) 0.15f else 0.165f).toSp()
        }
        Canvas(Modifier.fillMaxSize()) {
            val c = Offset(size.width / 2f, size.height / 2f)
            val hw = size.width / 2f
            val hh = size.height / 2f
            val unit = min(hw, hh)
            val numerals = dialNumerals(style, wide)
            for (i in 0 until 60) {
                val hour = i % 5 == 0
                val number = (i / 5).let { if (it == 0) 12 else it }
                val numeral = hour && number in numerals
                if (!hour && style == DialStyle.HOURS) continue
                val edge = dialEdge(i.toFloat(), hw, hh)
                val direction = edge / edge.getDistance()
                if (numeral) {
                    val text = if (style == DialStyle.ROMAN) roman(number) else number.toString()
                    val laid = measurer.measure(text, base.copy(fontSize = fontSize))
                    val w = laid.size.width.toFloat()
                    val h = laid.size.height * 0.8f
                    val at = c + dialEdge(i.toFloat(), hw - w / 2f, hh - h / 2f)
                    drawText(laid, topLeft = Offset(at.x - w / 2f, at.y - laid.size.height / 2f))
                    if (style == DialStyle.HOURS) {
                        // A short mark on the inner side, pointing home.
                        val clear = at - direction * (unit * 0.24f + abs(direction.x) * w * 0.32f)
                        drawLine(paint.ink, clear, clear - direction * unit * 0.12f, unit * 0.012f, StrokeCap.Round)
                    }
                    continue
                }
                // Next to a numeral the small marks step aside for it.
                val beside = numerals.any { n ->
                    val m = (n % 12) * 5
                    val far = dialEdge(i.toFloat(), hw, hh) - dialEdge(m.toFloat(), hw, hh)
                    far.getDistance() < unit * if (n % 6 == 0) 0.3f else 0.2f
                }
                if (beside) continue
                drawLine(
                    color = if (hour) paint.ink else paint.ink.copy(alpha = 0.55f),
                    start = c + edge,
                    end = c + edge - direction * unit * (if (hour) 0.3f else 0.12f),
                    strokeWidth = unit * (if (hour) 0.018f else 0.009f),
                )
            }
        }
        // The two details sit on the dial, level with the hands' centre.
        val detail = short * 0.052f
        val date = remember(now) { shortDate(now) }
        val away = if (wide) maxWidth * 0.28f else maxHeight * 0.29f
        val room = if (wide) maxWidth * 0.2f else maxWidth * 0.5f
        Box(
            Modifier.align(Alignment.Center).offset(x = if (wide) away else 0.dp, y = if (wide) 0.dp else away).widthIn(max = room),
        ) { DateLabel(date, detail, paint.ink) }
        Box(
            Modifier.align(Alignment.Center).offset(x = if (wide) -away else 0.dp, y = if (wide) 0.dp else -away).widthIn(max = room),
            contentAlignment = Alignment.Center,
        ) { Extra(extra, state, detail, paint.ink, paint.page, onPlayPause) }
        DialHands(paint.hand, paint.pop, paint.page, Modifier.fillMaxSize())
    }
}

@Composable
internal fun DialHands(hand: Color, pop: Color, page: Color, modifier: Modifier) {
    val seconds by rememberTwelveHourSeconds()
    val second: State<Float> = animateFloatAsState(
        seconds * 6f, spring(dampingRatio = 0.5f, stiffness = Spring.StiffnessMedium), label = "dialSecond",
    )
    Canvas(modifier) {
        val c = Offset(size.width / 2f, size.height / 2f)
        val r = min(size.width, size.height) / 2f
        fun blade(angle: Float, length: Float, width: Float) = rotate(angle % 360f, c) {
            // A thin stem carrying a broad blade, so the centre stays open.
            drawLine(hand, c, Offset(c.x, c.y - r * 0.2f), r * 0.03f, StrokeCap.Round)
            drawLine(hand, Offset(c.x, c.y - r * 0.2f), Offset(c.x, c.y - r * length), r * width, StrokeCap.Round)
        }
        blade(second.value / 720f, 0.52f, 0.085f)
        blade(second.value / 60f, 0.84f, 0.085f)
        rotate(second.value, c) {
            drawLine(pop, Offset(c.x, c.y + r * 0.18f), Offset(c.x, c.y - r * 0.92f), r * 0.014f, StrokeCap.Round)
        }
        drawCircle(pop, r * 0.042f, c)
        drawCircle(page, r * 0.018f, c)
    }
}

// ---------------------------------------------------------------------------
// Month
// ---------------------------------------------------------------------------

/** Six weeks covering [today]'s month, starting on [firstDay], neighbours' days included. */
internal fun monthGrid(today: LocalDate, firstDay: DayOfWeek): List<LocalDate> {
    val first = today.withDayOfMonth(1)
    val lead = (first.dayOfWeek.value - firstDay.value + 7) % 7
    return List(42) { first.plusDays((it - lead).toLong()) }
}

/** The month as the whole page, with today's date standing behind it, the height of the calendar. */
@Composable
internal fun MonthFace(
    paint: StandbyPaint,
    extra: StandbyExtra,
    state: StandbyState,
    onPlayPause: () -> Unit,
) {
    val context = LocalContext.current
    val now by rememberMinuteClock()
    val time = remember(now) { clockText(context, now) }
    val month = remember(now) {
        val pattern = android.text.format.DateFormat.getBestDateTimePattern(Locale.getDefault(), "MMMMyyyy")
        SimpleDateFormat(pattern, Locale.getDefault()).format(Date(now))
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val gap = maxWidth * 0.02f
        val gridHeight = maxHeight * 0.52f
        if (maxWidth > maxHeight) {
            val detail = maxHeight * 0.068f
            Row(Modifier.fillMaxSize().padding(horizontal = maxWidth * 0.045f, vertical = maxHeight * 0.075f)) {
                Column(Modifier.weight(0.36f).fillMaxHeight(), verticalArrangement = Arrangement.SpaceBetween) {
                    Column {
                        DateLabel(month, detail, paint.pop)
                        DateLabel(time, detail, paint.pop)
                    }
                    Extra(extra, state, detail * 0.72f, paint.ink, paint.page, onPlayPause)
                }
                Spacer(Modifier.width(gap))
                MonthGrid(paint, now, Modifier.weight(0.64f).fillMaxHeight())
            }
        } else {
            val detail = maxWidth * 0.07f
            Column(Modifier.fillMaxSize().padding(horizontal = maxWidth * 0.06f, vertical = maxHeight * 0.08f)) {
                DateLabel(month, detail, paint.pop)
                DateLabel(time, detail, paint.pop)
                Spacer(Modifier.weight(1f))
                MonthGrid(paint, now, Modifier.fillMaxWidth().height(gridHeight))
                Spacer(Modifier.weight(1f))
                Extra(extra, state, detail * 0.68f, paint.ink, paint.page, onPlayPause)
            }
        }
    }
}

@Composable
private fun MonthGrid(paint: StandbyPaint, now: Long, modifier: Modifier) {
    val today = remember(now / 60_000L) { LocalDate.now() }
    val locale = Locale.getDefault()
    val firstDay = remember(locale) { java.time.temporal.WeekFields.of(locale).firstDayOfWeek }
    val days = remember(today, firstDay) { monthGrid(today, firstDay) }
    val measurer = rememberTextMeasurer()
    BoxWithConstraints(modifier) {
        val cellH = maxHeight / 7
        val font = with(LocalDensity.current) { (min(cellH.value, (maxWidth / 7).value) * 0.5f).dp.toSp() }
        val number = today.dayOfMonth.toString()
        Canvas(Modifier.fillMaxSize()) {
            // Figures are about 0.73 of the em, so this fills the grid's height;
            // a wide pair is held to the grid's width instead.
            val base = detailStyle.copy(fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.05).em, color = paint.figure)
            val probe = measurer.measure(number, base.copy(fontSize = 100.sp))
            val byHeight = 100f * size.height / (100.sp.toPx() * 0.73f)
            val byWidth = 100f * size.width * 0.8f / probe.size.width.coerceAtLeast(1)
            val laid = measurer.measure(number, base.copy(fontSize = min(byHeight, byWidth).sp), softWrap = false)
            drawText(laid, topLeft = Offset((size.width - laid.size.width) / 2f, (size.height - laid.size.height) / 2f))
        }
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.fillMaxWidth().height(cellH), verticalAlignment = Alignment.CenterVertically) {
                (0 until 7).forEach { i ->
                    MonthCell(firstDay.plus(i.toLong()).getDisplayName(JavaTextStyle.NARROW, locale), font, paint.ink, Modifier.weight(1f))
                }
            }
            days.chunked(7).forEach { week ->
                Row(Modifier.fillMaxWidth().height(cellH), verticalAlignment = Alignment.CenterVertically) {
                    week.forEach { day ->
                        Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.Center) {
                            if (day == today) {
                                Box(Modifier.size(cellH * 0.92f).clip(CircleShape).background(paint.ink))
                            }
                            MonthCell(
                                day.dayOfMonth.toString(),
                                font,
                                when {
                                    day == today -> paint.onInk
                                    day.month == today.month -> paint.ink
                                    else -> paint.ink.copy(alpha = 0.3f)
                                },
                                Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MonthCell(text: String, font: androidx.compose.ui.unit.TextUnit, color: Color, modifier: Modifier) {
    Text(
        text,
        style = detailStyle.copy(fontSize = font, color = color),
        textAlign = TextAlign.Center,
        maxLines = 1,
        softWrap = false,
        modifier = modifier,
    )
}

// ---------------------------------------------------------------------------
// Cover
// ---------------------------------------------------------------------------

/** The cover edge to edge, behind [CoverFace]: a picture frame that follows the music. */
@Composable
internal fun CoverPage(state: StandbyState) {
    val scrim = MaterialTheme.colorScheme.scrim
    val swiped = LocalStandbySwipedSkip.current
    AnimatedContent(
        targetState = state.song,
        contentKey = { it.id },
        transitionSpec = {
            val d = state.direction
            if (swiped) {
                // Swiped to: the whole picture turns over like a page, up or down.
                slideInVertically(appleSpring(0.6f)) { it * d } togetherWith
                    (slideOutVertically(appleSpring(0.6f)) { -it * d / 3 } + fadeOut(tween(500)))
            } else {
                fadeIn(tween(900)) togetherWith fadeOut(tween(900))
            }
        },
        label = "StandbyCoverPage",
    ) { shown ->
        SongArtwork(song = shown, contentDescription = null, modifier = Modifier.fillMaxSize())
    }
    // Enough shade under the words for a white cover, little enough to keep the picture.
    Box(
        Modifier.fillMaxSize().background(
            Brush.verticalGradient(
                0f to scrim.copy(alpha = 0.22f),
                0.4f to scrim.copy(alpha = 0.12f),
                1f to scrim.copy(alpha = 0.68f),
            )
        )
    )
}

/** The time over [CoverPage]. */
@Composable
internal fun CoverFace(
    ink: Color,
    style: CoverStyle,
    extra: StandbyExtra,
    state: StandbyState,
    onPlayPause: () -> Unit,
) {
    val context = LocalContext.current
    val now by rememberMinuteClock()
    val time = remember(now) { clockText(context, now) }
    val date = remember(now) { shortDate(now) }
    val scrim = MaterialTheme.colorScheme.scrim
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth > maxHeight
        val short = if (wide) maxHeight else maxWidth
        val detail = short * 0.06f
        val pad = short * 0.085f
        val centred = style == CoverStyle.CENTRE
        val figures = (if (wide) maxHeight * (if (centred) 0.4f else 0.34f) else maxWidth * (if (centred) 0.36f else 0.29f))
        if (centred) {
            Column(
                Modifier.align(Alignment.Center),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(detail),
            ) {
                DateLabel(date, detail, ink)
                BlockTime(time, figures, DigitStyle.BLOCK, ink)
            }
            Box(Modifier.align(Alignment.BottomCenter).padding(pad)) {
                Extra(extra, state, detail * 0.85f, ink, scrim, onPlayPause)
            }
        } else if (wide) {
            Row(
                Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(pad),
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(detail * 0.8f)) {
                    DateLabel(date, detail, ink)
                    BlockTime(time, figures, DigitStyle.BLOCK, ink)
                }
                Box(Modifier.widthIn(max = this@BoxWithConstraints.maxWidth * 0.36f)) {
                    Extra(extra, state, detail * 0.85f, ink, scrim, onPlayPause)
                }
            }
        } else {
            Column(
                Modifier.align(Alignment.BottomStart).padding(pad),
                verticalArrangement = Arrangement.spacedBy(detail),
            ) {
                DateLabel(date, detail, ink)
                BlockTime(time, figures, DigitStyle.BLOCK, ink)
                Extra(extra, state, detail * 0.85f, ink, scrim, onPlayPause)
            }
        }
    }
}

/** The painted face [face], in the choices of [look]. Its page is drawn by the caller, edge to edge. */
@Composable
internal fun PaintedFace(
    face: StandbyFace,
    look: StandbyFaceLook,
    paint: StandbyPaint,
    state: StandbyState,
    onPlayPause: () -> Unit,
) {
    when (face) {
        StandbyFace.DIGITAL -> DigitalFace(paint, DigitStyle.fromId(look.style), look.extra, state, onPlayPause)
        StandbyFace.DIAL -> DialFace(paint, DialStyle.fromId(look.style), look.extra, state, onPlayPause)
        StandbyFace.MONTH -> MonthFace(paint, look.extra, state, onPlayPause)
        StandbyFace.COVER -> CoverFace(paint.ink, CoverStyle.fromId(look.style), look.extra, state, onPlayPause)
        else -> Unit
    }
}
