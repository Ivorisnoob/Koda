package com.ivor.ivormusic.ui.standby

import androidx.annotation.StringRes
import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import com.ivor.ivormusic.R
import com.ivor.ivormusic.ui.theme.InterFamily
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.TextStyle as JavaTextStyle
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.roundToInt

private val tileText = TextStyle(fontFamily = InterFamily, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.02).em)

/** A tile's text at a size taken from the card, not from the font scale: it is a dial, not a paragraph. */
@Composable
private fun TileText(text: String, size: Dp, color: Color, modifier: Modifier = Modifier, weight: FontWeight = FontWeight.SemiBold) {
    val font = with(LocalDensity.current) { size.toSp() }
    Text(
        text,
        style = tileText.copy(fontSize = font, lineHeight = font * 1.05f, fontWeight = weight, color = color),
        maxLines = 1,
        softWrap = false,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier,
    )
}

// ---------------------------------------------------------------------------
// Date and digital
// ---------------------------------------------------------------------------

/** "Thu Nov" over a date the size of the card. */
@Composable
internal fun DateTile() {
    val now by rememberMinuteClock()
    val today = remember(now) { LocalDate.now() }
    val locale = Locale.getDefault()
    val scheme = MaterialTheme.colorScheme
    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        val unit = minOf(maxWidth, maxHeight)
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Row(horizontalArrangement = Arrangement.spacedBy(unit * 0.045f)) {
                TileText(today.dayOfWeek.getDisplayName(JavaTextStyle.SHORT, locale), unit * 0.15f, scheme.tertiary)
                TileText(today.month.getDisplayName(JavaTextStyle.SHORT, locale), unit * 0.15f, scheme.onSurfaceVariant)
            }
            TileText(today.dayOfMonth.toString(), unit * 0.66f, scheme.onSurface, weight = FontWeight.Bold)
        }
    }
}

/** The Digital face's figures, stacked to fill a card. */
@Composable
internal fun BlockClockTile() {
    val context = LocalContext.current
    val now by rememberMinuteClock()
    val time = remember(now) { clockText(context, now) }
    val scheme = MaterialTheme.colorScheme
    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        if (maxWidth > maxHeight * 1.5f) {
            BlockTime(time, min(maxWidth.value * 0.94f / blockTimeAspect(time), maxHeight.value * 0.8f).dp, DigitStyle.BLOCK, scheme.primary)
        } else {
            val figures = min(maxWidth.value * 0.8f / blockTimeAspect("00"), maxHeight.value * 0.44f).dp
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(figures * 0.14f)) {
                BlockTime(time.substringBefore(':'), figures, DigitStyle.BLOCK, scheme.primary)
                BlockTime(time.substringAfter(':'), figures, DigitStyle.BLOCK, scheme.onSurface)
            }
        }
    }
}

// ---------------------------------------------------------------------------
// World clock
// ---------------------------------------------------------------------------

/** One city per part of the world, the listener's own never repeated. */
private val WORLD_ZONES = listOf(
    "America/Los_Angeles", "America/New_York", "Europe/London", "Asia/Tokyo", "Australia/Sydney", "Asia/Dubai",
)

/** The four [WORLD_ZONES] shown: those whose time differs from [home]'s at [now]. */
internal fun worldZones(home: ZoneId, now: Instant): List<ZoneId> {
    val here = home.rules.getOffset(now)
    return WORLD_ZONES.map(ZoneId::of).filter { it.rules.getOffset(now) != here }.take(4)
}

/**
 * Up to four small dials, light by day and dark by night, each with its city.
 * Tapping one opens [WorldCityEditor] on it.
 */
@Composable
internal fun WorldClockTile() {
    val now by rememberMinuteClock()
    val instant = Instant.ofEpochMilli(now)
    val look = LocalStandbyLook.current
    val cities = look?.worldCities(instant)
        ?: remember(now) { worldZones(ZoneId.systemDefault(), instant).map { WorldCity(it) } }
    val locale = Locale.getDefault()
    val names = remember(cities, locale) { cities.map { it.label(locale) } }
    val scheme = MaterialTheme.colorScheme
    val change = stringResource(R.string.standby_cities_change)
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val label = min(maxHeight.value * 0.075f, maxWidth.value * 0.06f).dp
        // Two clocks lie along the card's longer side.
        val perRow = if (cities.size == 1 || (cities.size == 2 && maxHeight > maxWidth)) 1 else 2
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(label * 0.6f)) {
            cities.indices.chunked(perRow).forEach { line ->
                Row(Modifier.weight(1f).fillMaxWidth()) {
                    line.forEach { i ->
                        Column(
                            Modifier.weight(1f).fillMaxHeight().pressScale { interaction ->
                                Modifier.clickable(interaction, indication = null, enabled = look != null, onClickLabel = change) {
                                    look?.editCity(i)
                                }
                            },
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            SmallDial(instant.atZone(cities[i].zone), Modifier.weight(1f).fillMaxWidth())
                            Spacer(Modifier.height(label * 0.35f))
                            TileText(names[i], label, scheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
}

/** Whether a clock there is drawn light. */
internal val ZonedDateTime.isDaytime: Boolean get() = hour in 6..17

@Composable
internal fun SmallDial(time: ZonedDateTime, modifier: Modifier) {
    val scheme = MaterialTheme.colorScheme
    val day = time.isDaytime
    val face = if (day) scheme.onSurface else scheme.surfaceContainerHighest
    val ink = if (day) scheme.surface else scheme.onSurface
    Canvas(modifier) {
        val r = size.minDimension / 2f
        val c = Offset(size.width / 2f, size.height / 2f)
        drawCircle(face, r, c)
        for (h in 0 until 12) rotate(h * 30f, c) {
            drawLine(
                ink.copy(alpha = if (h % 3 == 0) 0.9f else 0.4f),
                Offset(c.x, c.y - r * 0.9f), Offset(c.x, c.y - r * 0.78f), r * 0.045f, StrokeCap.Round,
            )
        }
        rotate((time.hour % 12) * 30f + time.minute * 0.5f, c) {
            drawLine(ink, c, Offset(c.x, c.y - r * 0.44f), r * 0.1f, StrokeCap.Round)
        }
        rotate(time.minute * 6f, c) {
            drawLine(ink, c, Offset(c.x, c.y - r * 0.68f), r * 0.07f, StrokeCap.Round)
        }
        drawCircle(scheme.tertiary, r * 0.07f, c)
    }
}

// ---------------------------------------------------------------------------
// Moon
// ---------------------------------------------------------------------------

private const val SYNODIC_DAYS = 29.530588853
/** A known new moon: 6 January 2000, 18:14 UTC. */
private const val NEW_MOON_EPOCH_MS = 947_182_440_000.0

/** How far through its cycle the moon is, 0 (new) through 0.5 (full) to 1. Good to a few hours. */
internal fun moonPhase(epochMs: Long): Float {
    val cycles = (epochMs - NEW_MOON_EPOCH_MS) / 86_400_000.0 / SYNODIC_DAYS
    return (cycles - kotlin.math.floor(cycles)).toFloat()
}

@StringRes
internal fun moonName(phase: Float): Int = when ((phase * 8f).roundToInt() % 8) {
    0 -> R.string.standby_moon_new
    1 -> R.string.standby_moon_waxing_crescent
    2 -> R.string.standby_moon_first_quarter
    3 -> R.string.standby_moon_waxing_gibbous
    4 -> R.string.standby_moon_full
    5 -> R.string.standby_moon_waning_gibbous
    6 -> R.string.standby_moon_last_quarter
    else -> R.string.standby_moon_waning_crescent
}

@Composable
internal fun rememberMoonPhase(): Float {
    val now by rememberMinuteClock()
    return remember(now / 3_600_000L) { moonPhase(now) }
}

/** The moon as it stands tonight, seen from the north: the lit side is right while it grows. */
@Composable
internal fun MoonDisc(phase: Float, page: Color, ink: Color, modifier: Modifier = Modifier) {
    // The lit side is always the lighter of the two, on a pale page as on black.
    val onDark = ink.luminance() > page.luminance()
    val lit = if (onDark) ink else page
    val dark = if (onDark) ink.copy(alpha = 0.16f) else ink
    Canvas(modifier) {
        val r = size.minDimension / 2f
        val c = Offset(size.width / 2f, size.height / 2f)
        drawCircle(dark, r, c)
        // The edge between light and dark is half an ellipse, as wide as the
        // cosine of the phase: bulging into the light before the half moon,
        // out of it after.
        val width = cos(2.0 * PI * phase).toFloat()
        val path = Path().apply {
            arcTo(Rect(c, r), -90f, 180f, forceMoveTo = true)
            val x = r * kotlin.math.abs(width)
            arcTo(Rect(c.x - x, c.y - r, c.x + x, c.y + r), 90f, if (width > 0f) -180f else 180f, forceMoveTo = false)
            close()
        }
        scale(if (phase <= 0.5f) 1f else -1f, 1f, c) { drawPath(path, lit) }
        // Without a rim a full moon on a pale page would not be there at all.
        if (!onDark) drawCircle(ink, r * 0.96f, c, style = Stroke(r * 0.08f))
    }
}

@Composable
internal fun MoonTile() {
    val phase = rememberMoonPhase()
    val scheme = MaterialTheme.colorScheme
    val lit = ((1.0 - cos(2.0 * PI * phase)) * 50.0).roundToInt()
    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        val unit = minOf(maxWidth, maxHeight)
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            MoonDisc(phase, scheme.surface, scheme.onSurface, Modifier.size(unit * 0.62f))
            Spacer(Modifier.height(unit * 0.07f))
            TileText(stringResource(moonName(phase)), unit * 0.09f, scheme.onSurface)
            Spacer(Modifier.height(unit * 0.015f))
            TileText(stringResource(R.string.standby_moon_lit, lit), unit * 0.07f, scheme.onSurfaceVariant)
        }
    }
}

// ---------------------------------------------------------------------------
// Battery
// ---------------------------------------------------------------------------

/** The charge as a ring closing round its number. */
@Composable
internal fun BatteryTile() {
    val battery by rememberBatteryInfo()
    val info = battery ?: return
    val scheme = MaterialTheme.colorScheme
    val level by animateFloatAsState(info.percent / 100f, appleSpring(0.9f), label = "batteryRing")
    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        val unit = minOf(maxWidth, maxHeight) * 0.9f
        Box(Modifier.size(unit), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                val w = size.minDimension * 0.1f
                val stroke = Stroke(w, cap = StrokeCap.Round)
                val box = Size(size.width - w, size.height - w)
                val at = Offset(w / 2f, w / 2f)
                drawArc(scheme.onSurface.copy(alpha = 0.14f), 0f, 360f, false, at, box, style = stroke)
                drawArc(scheme.primary, -90f, 360f * level.coerceIn(0f, 1f), false, at, box, style = stroke)
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                if (info.charging) {
                    Icon(Icons.Rounded.Bolt, contentDescription = null, tint = scheme.tertiary, modifier = Modifier.size(unit * 0.16f))
                }
                TileText(stringResource(R.string.standby_battery_percent, info.percent), unit * 0.23f, scheme.onSurface, weight = FontWeight.Bold)
                if (info.charging) {
                    TileText(stringResource(R.string.standby_charging), unit * 0.075f, scheme.onSurfaceVariant)
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Clocks and the calendar
// ---------------------------------------------------------------------------

/** The time with the week under it, today filled in. */
@Composable
internal fun ClockTile() {
    val context = LocalContext.current
    val now by rememberMinuteClock()
    val today = remember(now) { LocalDate.now() }
    val locale = Locale.getDefault()
    val firstDay = remember(locale) { java.time.temporal.WeekFields.of(locale).firstDayOfWeek }
    val scheme = MaterialTheme.colorScheme
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val unit = minOf(maxWidth, maxHeight)
        val style = rememberFittedClockStyle(
            base = MaterialTheme.typography.displayLarge.copy(
                lineHeight = 1.em,
                fontWeight = FontWeight.Medium,
                letterSpacing = (-0.04).em,
                fontFeatureSettings = "tnum, lnum",
                color = scheme.onSurface,
            ),
            roomW = constraints.maxWidth,
            roomH = constraints.maxHeight,
            // Room for the downloadable font arriving wider than its fallback.
            widthFraction = 0.86f,
            heightFraction = 0.44f,
        )
        Column(
            Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            TileText(remember(now) { dateText(now) }, unit * 0.09f, scheme.primary)
            StandbyClock(timeText = remember(now) { clockText(context, now) }, style = style)
            Row(Modifier.fillMaxWidth()) {
                val lead = (today.dayOfWeek.value - firstDay.value + 7) % 7
                repeat(7) { i ->
                    val day = today.plusDays((i - lead).toLong())
                    val isToday = i == lead
                    Column(
                        Modifier
                            .weight(1f)
                            .padding(horizontal = 2.dp)
                            .then(
                                if (isToday) Modifier.background(scheme.primary, androidx.compose.foundation.shape.RoundedCornerShape(unit * 0.07f))
                                else Modifier
                            )
                            .padding(vertical = unit * 0.022f),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        val ink = when {
                            isToday -> scheme.onPrimary
                            i < lead -> scheme.onSurface.copy(alpha = 0.45f)
                            else -> scheme.onSurface
                        }
                        TileText(day.dayOfWeek.getDisplayName(JavaTextStyle.NARROW, locale), unit * 0.052f, ink.copy(alpha = ink.alpha * 0.8f))
                        TileText(day.dayOfMonth.toString(), unit * 0.072f, ink, weight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

/** A numbered dial with the date on it, and the Dial face's hands. */
@Composable
internal fun AnalogTile() {
    val now by rememberMinuteClock()
    val scheme = MaterialTheme.colorScheme
    val measurer = androidx.compose.ui.text.rememberTextMeasurer()
    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        val unit = minOf(maxWidth, maxHeight)
        val font = with(LocalDensity.current) { (unit * 0.085f).toSp() }
        Box(Modifier.size(unit), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                val r = size.minDimension / 2f
                drawCircle(scheme.onSurface.copy(alpha = 0.07f), r, center)
                for (i in 0 until 60) rotate(i * 6f, center) {
                    val hour = i % 5 == 0
                    drawLine(
                        scheme.onSurface.copy(alpha = if (hour) 1f else 0.4f),
                        Offset(center.x, center.y - r * 0.95f),
                        Offset(center.x, center.y - r * (if (hour) 0.875f else 0.905f)),
                        r * (if (hour) 0.022f else 0.01f),
                        StrokeCap.Round,
                    )
                }
                for (h in 1..12) {
                    val at = h * PI / 6.0
                    val laid = measurer.measure(
                        h.toString(),
                        tileText.copy(fontSize = font, fontWeight = FontWeight.SemiBold, color = scheme.onSurface),
                    )
                    drawText(
                        laid,
                        topLeft = Offset(
                            center.x + (kotlin.math.sin(at) * r * 0.74f).toFloat() - laid.size.width / 2f,
                            center.y - (cos(at) * r * 0.74f).toFloat() - laid.size.height / 2f,
                        ),
                    )
                }
            }
            TileText(
                remember(now) { shortDate(now) },
                unit * 0.055f,
                scheme.tertiary,
                Modifier.align(Alignment.Center).padding(top = unit * 0.36f),
            )
            DialHands(hand = scheme.onSurface, pop = scheme.tertiary, page = scheme.surface, modifier = Modifier.fillMaxSize(0.94f))
        }
    }
}

/** The month: its name and week large, the days gone by faded, today filled in. */
@Composable
internal fun CalendarTile() {
    val now by rememberMinuteClock()
    val today = remember(now) { LocalDate.now() }
    val locale = Locale.getDefault()
    val fields = remember(locale) { java.time.temporal.WeekFields.of(locale) }
    val days = remember(today, fields) {
        val grid = monthGrid(today, fields.firstDayOfWeek)
        // Only the weeks this month is in: a card has no room for a spare row.
        grid.chunked(7).filter { week -> week.any { it.month == today.month } }
    }
    val scheme = MaterialTheme.colorScheme
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val header = maxHeight * 0.13f
        val cellH = (maxHeight - header * 1.15f) / (days.size + 1)
        val cell = minOf(cellH, maxWidth / 7)
        Column(Modifier.fillMaxSize()) {
            Row(
                Modifier.fillMaxWidth().height(header * 1.15f).padding(horizontal = cell * 0.2f),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                TileText(
                    today.month.getDisplayName(JavaTextStyle.FULL_STANDALONE, locale).replaceFirstChar { it.titlecase(locale) },
                    header * 0.72f, scheme.onSurface, weight = FontWeight.Bold,
                )
                TileText(today.year.toString(), header * 0.72f, scheme.tertiary, weight = FontWeight.Medium)
            }
            Row(Modifier.fillMaxWidth().height(cellH), verticalAlignment = Alignment.CenterVertically) {
                days.first().forEach { day ->
                    Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                        TileText(day.dayOfWeek.getDisplayName(JavaTextStyle.NARROW, locale), cell * 0.38f, scheme.onSurfaceVariant)
                    }
                }
            }
            days.forEach { week ->
                Row(Modifier.fillMaxWidth().height(cellH)) {
                    week.forEach { day ->
                        Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.Center) {
                            if (day.month != today.month) return@Box
                            if (day == today) {
                                Canvas(Modifier.size(cell * 0.94f)) { drawCircle(scheme.primary) }
                            }
                            TileText(
                                day.dayOfMonth.toString(),
                                cell * 0.44f,
                                when {
                                    day == today -> scheme.onPrimary
                                    day < today -> scheme.onSurface.copy(alpha = 0.42f)
                                    else -> scheme.onSurface
                                },
                                weight = if (day == today) FontWeight.Bold else FontWeight.SemiBold,
                            )
                        }
                    }
                }
            }
        }
    }
}
