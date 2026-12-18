package com.ivor.ivormusic.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.ivor.ivormusic.R
import com.ivor.ivormusic.data.HistoryQuery
import com.ivor.ivormusic.data.HistoryWhen
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Date
import java.util.Locale

// The pieces music and video history share while searching, so the two modes
// read as one feature: the same "when" headings, the same highlight, the same
// way of saying nothing matched.

/**
 * [text] with whatever [query] matched set on a soft primary wash.
 *
 * Bold alone is lost in a SemiBold title and colour alone fails people who
 * cannot tell the two apart, so the match gets a container behind it, drawn
 * with the container's own content colour so it holds in light and dark.
 */
@Composable
fun rememberHistoryHighlight(text: String, query: HistoryQuery): AnnotatedString {
    val wash = MaterialTheme.colorScheme.primaryContainer
    val onWash = MaterialTheme.colorScheme.onPrimaryContainer
    return remember(text, query.terms, wash, onWash) {
        val ranges = query.highlights(text)
        if (ranges.isEmpty()) {
            AnnotatedString(text)
        } else {
            buildAnnotatedString {
                append(text)
                val style = SpanStyle(color = onWash, background = wash, fontWeight = FontWeight.ExtraBold)
                ranges.forEach { addStyle(style, it.first, it.last + 1) }
            }
        }
    }
}

/** The heading for a [HistoryWhen] step: "Today", "Last week", "November", "March 2025". */
@Composable
fun historyWhenLabel(whenAt: HistoryWhen): String = when (whenAt) {
    HistoryWhen.Today -> stringResource(R.string.sc_today)
    HistoryWhen.Yesterday -> stringResource(R.string.lh_yesterday)
    HistoryWhen.EarlierThisWeek -> stringResource(R.string.hs_earlier_this_week)
    HistoryWhen.LastWeek -> stringResource(R.string.hs_last_week)
    HistoryWhen.EarlierThisMonth -> stringResource(R.string.hs_earlier_this_month)
    HistoryWhen.Unknown -> stringResource(R.string.hs_date_unknown)
    is HistoryWhen.InMonth -> remember(whenAt) {
        val locale = Locale.getDefault()
        // Standalone month names ("LLLL"): several languages decline the
        // month inside a date and would otherwise read wrong as a heading.
        val pattern = if (whenAt.year == LocalDate.now().year) "LLLL" else "LLLL yyyy"
        LocalDate.of(whenAt.year, whenAt.month, 1)
            .format(DateTimeFormatter.ofPattern(pattern, locale))
            .replaceFirstChar { if (it.isLowerCase()) it.titlecase(locale) else it.toString() }
    }
}

/**
 * When one result happened, at the precision its heading leaves open: the time
 * under Today, the weekday and time within the last two weeks, the date
 * further back. [dayOnly] drops the time for entries that only know their day.
 */
@Composable
fun historyResultTime(epochMs: Long?, dayOnly: Boolean, whenAt: HistoryWhen): String? {
    if (epochMs == null) return null
    val context = LocalContext.current
    return remember(epochMs, dayOnly, whenAt, context) {
        val locale = Locale.getDefault()
        val date = Date(epochMs)
        val time = android.text.format.DateFormat.getTimeFormat(context).format(date)
        fun pattern(skeleton: String) = DateTimeFormatter.ofPattern(
            android.text.format.DateFormat.getBestDateTimePattern(locale, skeleton),
            locale
        )
        val day = Instant.ofEpochMilli(epochMs).atZone(ZoneId.systemDefault())
        when (whenAt) {
            HistoryWhen.Today, HistoryWhen.Yesterday -> if (dayOnly) null else time
            HistoryWhen.EarlierThisWeek, HistoryWhen.LastWeek -> {
                val weekday = day.format(pattern("EEE"))
                if (dayOnly) weekday else "$weekday $time"
            }
            HistoryWhen.EarlierThisMonth -> day.format(pattern("EEEdMMM"))
            is HistoryWhen.InMonth -> day.format(pattern("dMMM"))
            HistoryWhen.Unknown -> null
        }
    }
}

/**
 * A sticky heading over one "when" step of search results. Opaque, like the
 * day headers, so rows never show through it while they scroll underneath.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun HistoryWhenHeader(
    label: String,
    count: Int,
    modifier: Modifier = Modifier,
    /** For lists with no side padding of their own, so the surface still spans the width. */
    horizontalPadding: androidx.compose.ui.unit.Dp = 0.dp
) {
    Surface(color = MaterialTheme.colorScheme.background, modifier = modifier) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = horizontalPadding)
                .padding(top = 14.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    shape = MaterialShapes.Cookie9Sided.toShape(),
                    color = MaterialTheme.colorScheme.tertiary,
                    modifier = Modifier.size(10.dp)
                ) {}
                Spacer(Modifier.width(10.dp))
                Text(
                    label,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.semantics { heading() }
                )
            }
            Surface(
                shape = RoundedCornerShape(50),
                color = MaterialTheme.colorScheme.surfaceContainerHigh
            ) {
                Text(
                    "$count",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
        }
    }
}

/** The one line above search results saying how many there are and where they came from. */
@Composable
fun HistorySearchSummary(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
    )
}

/** Nothing matched: say so with the query in it, and offer the way out. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun HistoryNoMatches(
    query: String,
    body: String,
    onClear: () -> Unit,
    modifier: Modifier = Modifier,
    extraAction: (@Composable () -> Unit)? = null
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 40.dp, bottom = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Surface(
            shape = MaterialShapes.Clover4Leaf.toShape(),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier.size(96.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    Icons.Rounded.SearchOff,
                    contentDescription = null,
                    modifier = Modifier.size(40.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Spacer(Modifier.height(20.dp))
        Text(
            stringResource(R.string.hs_no_matches_title, query.trim()),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 24.dp)
        )
        Spacer(Modifier.height(8.dp))
        Text(
            body,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 24.dp)
        )
        Spacer(Modifier.height(20.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            extraAction?.invoke()
            FilledTonalButton(onClick = onClear) {
                Text(stringResource(R.string.cd_clear_search))
            }
        }
    }
}
