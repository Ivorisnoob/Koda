package com.ivor.ivormusic.ui.standby

import android.icu.text.TimeZoneNames
import android.icu.util.TimeZone
import android.icu.util.ULocale
import android.text.format.DateFormat
import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ivor.ivormusic.R
import com.ivor.ivormusic.util.rememberKodaHaptics
import java.text.Normalizer
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.abs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Standby's choices, for a tile deep inside a stack that offers to change one. */
internal val LocalStandbyLook = staticCompositionLocalOf<StandbyLook?> { null }

/** The most clocks one World clock tile holds. */
internal const val MAX_WORLD_CITIES = 4

/**
 * One clock on the World clock tile. [name] is set only for a city that is not
 * the one its time zone is named after (Mumbai, in Asia/Kolkata). Stored as
 * [id], the zone alone or `zone|name`: frozen.
 */
internal data class WorldCity(val zone: ZoneId, val name: String? = null) {
    val id: String get() = if (name == null) zone.id else "${zone.id}|$name"

    fun label(locale: Locale): String = name
        ?: TimeZoneNames.getInstance(ULocale.forLocale(locale)).getExemplarLocationName(zone.id)
        ?: zone.id.substringAfterLast('/').replace('_', ' ')

    companion object {
        /** Null for a zone this phone does not know. */
        fun fromId(id: String): WorldCity? = runCatching {
            WorldCity(ZoneId.of(id.substringBefore('|')), id.substringAfter('|', "").ifBlank { null })
        }.getOrNull()
    }
}

/** A row of the picker, with its text already folded for searching. */
private class CityRow(val city: WorldCity, val label: String, val country: String) {
    val foldedLabel = fold(label)
    val foldedCountry = fold(country)
}

private val MARKS = Regex("\\p{Mn}+")

/** Lower case without accents, so "sao" finds São Paulo. */
private fun fold(text: String): String =
    Normalizer.normalize(text, Normalizer.Form.NFD).replace(MARKS, "").lowercase()

private fun search(rows: List<CityRow>, query: String): List<CityRow> {
    val wanted = fold(query.trim())
    return rows.mapNotNull { row ->
        val rank = when {
            row.foldedLabel.startsWith(wanted) -> 0
            " $wanted" in row.foldedLabel -> 1
            row.foldedCountry.startsWith(wanted) -> 2
            wanted in row.foldedLabel || wanted in row.foldedCountry -> 3
            else -> return@mapNotNull null
        }
        rank to row
    }.sortedBy { it.first }.map { it.second }
}

/** Every time zone's own city, and the large ones that share a zone with another. */
private fun loadCities(locale: Locale): List<CityRow> {
    val own = TimeZone.getAvailableIDs(TimeZone.SystemTimeZoneType.CANONICAL_LOCATION, null, null)
    return (own + SHARED_ZONE_CITIES).mapNotNull(WorldCity::fromId)
        .map { city ->
            val region = runCatching { TimeZone.getRegion(city.zone.id) }.getOrNull().orEmpty()
            CityRow(city, city.label(locale), if (region.length == 2) Locale("", region).getDisplayCountry(locale) else "")
        }
        .distinctBy { it.foldedLabel to it.country }
        .sortedWith(compareBy(java.text.Collator.getInstance(locale)) { it.label })
}

private val POPULAR_CITIES = listOf(
    "America/New_York", "America/Los_Angeles", "Europe/London", "Europe/Paris", "Asia/Dubai",
    "Asia/Kolkata|Mumbai", "Asia/Singapore", "Asia/Tokyo", "Australia/Sydney",
)

private val SHARED_ZONE_CITIES = listOf(
    "Asia/Kolkata|Mumbai", "Asia/Kolkata|New Delhi", "Asia/Kolkata|Bengaluru", "Asia/Kolkata|Chennai",
    "Asia/Kolkata|Hyderabad", "Asia/Kolkata|Ahmedabad", "Asia/Kolkata|Pune", "Asia/Kolkata|Jamnagar",
    "Asia/Karachi|Lahore", "Asia/Karachi|Islamabad", "Asia/Shanghai|Beijing", "Asia/Shanghai|Shenzhen",
    "Asia/Shanghai|Guangzhou", "Asia/Tokyo|Osaka", "Asia/Tokyo|Kyoto", "Asia/Seoul|Busan",
    "Asia/Ho_Chi_Minh|Hanoi", "Asia/Dubai|Abu Dhabi", "Asia/Riyadh|Jeddah", "Asia/Riyadh|Mecca",
    "Europe/Istanbul|Ankara", "Europe/London|Manchester", "Europe/London|Edinburgh", "Europe/Berlin|Munich",
    "Europe/Berlin|Hamburg", "Europe/Berlin|Frankfurt", "Europe/Madrid|Barcelona", "Europe/Rome|Milan",
    "Europe/Zurich|Geneva", "Europe/Paris|Lyon", "Europe/Moscow|Saint Petersburg",
    "America/New_York|Washington, D.C.", "America/New_York|Boston", "America/New_York|Miami",
    "America/New_York|Atlanta", "America/New_York|Philadelphia", "America/Chicago|Houston",
    "America/Chicago|Dallas", "America/Chicago|Austin", "America/Los_Angeles|San Francisco",
    "America/Los_Angeles|Seattle", "America/Los_Angeles|San Diego", "America/Los_Angeles|Las Vegas",
    "America/Toronto|Montreal", "America/Toronto|Ottawa", "America/Edmonton|Calgary",
    "America/Sao_Paulo|Rio de Janeiro", "America/Sao_Paulo|Brasília", "Africa/Lagos|Abuja",
    "Africa/Johannesburg|Cape Town", "Australia/Sydney|Canberra", "Pacific/Auckland|Wellington",
)

/** "9 h ahead", with the day named when it is not today's there. */
@Composable
private fun relationText(here: ZonedDateTime, there: ZonedDateTime): String {
    val minutes = (there.offset.totalSeconds - here.offset.totalSeconds) / 60
    if (minutes == 0) return stringResource(R.string.standby_city_same_time)
    val hours = abs(minutes) / 60
    val rest = abs(minutes) % 60
    val span = when {
        rest == 0 -> stringResource(R.string.standby_city_hours, hours)
        hours == 0 -> stringResource(R.string.standby_city_minutes, rest)
        else -> stringResource(R.string.standby_city_hours_minutes, hours, rest)
    }
    val relation = stringResource(if (minutes > 0) R.string.standby_city_ahead else R.string.standby_city_behind, span)
    val days = ChronoUnit.DAYS.between(here.toLocalDate(), there.toLocalDate()).toInt()
    if (days == 0) return relation
    return stringResource(if (days > 0) R.string.standby_city_tomorrow else R.string.standby_city_yesterday) + ", " + relation
}

/**
 * Where the World clock's cities are chosen: the clocks as they stand, one of
 * them picked, and every city to put on it. Each choice shows on its dial at
 * once and is already saved, so Done only leaves.
 *
 * Choosing a city another clock already has swaps the two, which is also how
 * they are put in order.
 */
@Composable
internal fun WorldCityEditor(look: StandbyLook, onClose: () -> Unit) {
    BackHandler(onBack = onClose)
    val haptics = rememberKodaHaptics()
    val focus = LocalFocusManager.current
    val context = LocalContext.current
    val locale = Locale.getDefault()
    val now by rememberMinuteClock()
    val instant = Instant.ofEpochMilli(now)
    val cities = look.worldCities(instant)
    var slot by remember { mutableIntStateOf(look.editingCity ?: 0) }
    var query by remember { mutableStateOf("") }
    val rows by produceState(emptyList<CityRow>(), locale) {
        value = withContext(Dispatchers.Default) { loadCities(locale) }
    }
    val time = remember(locale, context) {
        val skeleton = if (DateFormat.is24HourFormat(context)) "Hm" else "hm"
        DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, skeleton), locale)
    }

    fun pick(city: WorldCity) {
        haptics.confirm()
        val ids = cities.map { it.id }.toMutableList()
        val taken = ids.indexOf(city.id)
        when {
            taken >= 0 && slot < ids.size -> ids[taken] = ids[slot].also { ids[slot] = city.id }
            taken >= 0 -> slot = taken
            slot < ids.size -> ids[slot] = city.id
            else -> ids += city.id
        }
        look.chooseCities(ids)
        query = ""
        focus.clearFocus()
    }

    val clocks: @Composable (Modifier, Int) -> Unit = { modifier, perRow ->
        val cells = cities.size + if (cities.size < MAX_WORLD_CITIES) 1 else 0
        Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            (0 until cells).chunked(perRow).forEach { line ->
                Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    line.forEach { i ->
                        ClockSlot(cities.getOrNull(i), instant, selected = i == slot, modifier = Modifier.weight(1f).fillMaxHeight()) {
                            haptics.tick()
                            slot = i
                        }
                    }
                    // A short row keeps its clocks the size of the others.
                    repeat(perRow - line.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
    val actions: @Composable (Modifier) -> Unit = { modifier ->
        Row(modifier.heightIn(min = 44.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (slot < cities.size && cities.size > 1) {
                QuietCapsule(stringResource(R.string.remove)) {
                    haptics.tick()
                    look.chooseCities(cities.map { it.id }.filterIndexed { i, _ -> i != slot })
                    slot = slot.coerceAtMost(cities.size - 2)
                }
            }
            if (look.citiesChosen) {
                QuietCapsule(stringResource(R.string.standby_cities_reset)) {
                    haptics.tick()
                    look.chooseCities(null)
                    slot = 0
                }
            }
        }
    }
    val title: @Composable (Modifier) -> Unit = { modifier ->
        Column(modifier) {
            Text(
                stringResource(R.string.standby_widget_world),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                stringResource(R.string.standby_cities_hint),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
    val list: @Composable (Modifier) -> Unit = { modifier ->
        CityList(
            rows = rows,
            query = query,
            chosen = cities.getOrNull(slot)?.id,
            onTile = cities.map { it.id },
            instant = instant,
            time = time,
            onPick = ::pick,
            modifier = modifier.imePadding(),
        )
    }

    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            // Standby's own taps and long press are behind this.
            .pointerInput(Unit) { detectTapGestures { focus.clearFocus() } }
            .background(MaterialTheme.colorScheme.scrim)
            .windowInsetsPadding(WindowInsets.displayCutout),
    ) {
        if (maxWidth > maxHeight) {
            Row(
                Modifier.fillMaxSize().padding(start = 24.dp, end = 24.dp, top = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(28.dp),
            ) {
                Column(Modifier.weight(0.42f).fillMaxHeight().padding(bottom = 16.dp)) {
                    title(Modifier)
                    clocks(Modifier.weight(1f).fillMaxWidth().padding(vertical = 12.dp), 2)
                    actions(Modifier)
                }
                Column(Modifier.weight(0.58f).fillMaxHeight()) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        CitySearchField(query, { query = it }, Modifier.weight(1f))
                        DoneCapsule(onClick = onClose)
                    }
                    list(Modifier.weight(1f).fillMaxWidth())
                }
            }
        } else {
            Column(Modifier.fillMaxSize().padding(start = 20.dp, end = 20.dp, top = 20.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    title(Modifier.weight(1f))
                    DoneCapsule(onClick = onClose)
                }
                clocks(Modifier.fillMaxWidth().height(132.dp).padding(top = 16.dp, bottom = 8.dp), MAX_WORLD_CITIES)
                actions(Modifier)
                Spacer(Modifier.height(8.dp))
                CitySearchField(query, { query = it }, Modifier.fillMaxWidth())
                list(Modifier.weight(1f).fillMaxWidth())
            }
        }
    }
}

/** One of the tile's clocks, ringed while it is the one being changed; without a [city], the place for another. */
@Composable
private fun ClockSlot(city: WorldCity?, instant: Instant, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val locale = Locale.getDefault()
    val ring by animateFloatAsState(if (selected) 1f else 0f, appleSpring(0.35f), label = "citySlotRing")
    val card by animateColorAsState(
        scheme.surfaceContainerHighest.copy(alpha = if (selected) 0.72f else 0f),
        label = "citySlotCard",
    )
    val label = city?.let { remember(it, locale) { it.label(locale) } } ?: stringResource(R.string.standby_cities_add)
    Column(
        modifier
            .pressScale { interaction ->
                Modifier.clickable(interaction, indication = null, onClick = onClick)
            }
            .clip(RoundedCornerShape(22.dp))
            .background(card)
            .semantics(mergeDescendants = true) {
                role = Role.RadioButton
                this.selected = selected
            }
            .padding(6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .drawBehind {
                    val shown = ring.coerceIn(0f, 1f)
                    drawCircle(
                        scheme.primary.copy(alpha = shown),
                        size.minDimension / 2f - 1.5.dp.toPx(),
                        style = Stroke(3.dp.toPx()),
                    )
                }
                .padding(7.dp),
            contentAlignment = Alignment.Center,
        ) {
            if (city != null) {
                SmallDial(instant.atZone(city.zone), Modifier.fillMaxSize())
            } else {
                Icon(Icons.Rounded.Add, contentDescription = null, tint = scheme.onSurfaceVariant, modifier = Modifier.size(28.dp))
            }
        }
        Text(
            label,
            style = MaterialTheme.typography.labelLarge,
            color = if (selected) scheme.onSurface else scheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 4.dp),
        )
    }
}

@Composable
private fun CitySearchField(query: String, onQuery: (String) -> Unit, modifier: Modifier) {
    val scheme = MaterialTheme.colorScheme
    val focus = LocalFocusManager.current
    BasicTextField(
        value = query,
        onValueChange = onQuery,
        singleLine = true,
        textStyle = MaterialTheme.typography.bodyLarge.copy(color = scheme.onSurface),
        cursorBrush = SolidColor(scheme.primary),
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }),
        modifier = modifier,
        decorationBox = { field ->
            Row(
                Modifier
                    .height(48.dp)
                    .clip(CircleShape)
                    .background(scheme.surfaceContainerHighest.copy(alpha = 0.72f))
                    .border(0.5.dp, scheme.onSurface.copy(alpha = 0.12f), CircleShape)
                    .padding(start = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.Search, contentDescription = null, tint = scheme.onSurfaceVariant, modifier = Modifier.size(22.dp))
                Box(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                    if (query.isEmpty()) {
                        Text(
                            stringResource(R.string.standby_cities_search),
                            style = MaterialTheme.typography.bodyLarge,
                            color = scheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    field()
                }
                if (query.isNotEmpty()) {
                    GlyphButton(stringResource(R.string.standby_cities_search_clear), 48.dp, { onQuery("") }) {
                        Icon(Icons.Rounded.Close, contentDescription = null, modifier = Modifier.size(20.dp))
                    }
                }
            }
        },
    )
}

@Composable
private fun CityList(
    rows: List<CityRow>,
    query: String,
    chosen: String?,
    onTile: List<String>,
    instant: Instant,
    time: DateTimeFormatter,
    onPick: (WorldCity) -> Unit,
    modifier: Modifier,
) {
    val scroll = rememberLazyListState()
    val searching = query.isNotBlank()
    val found = remember(rows, query) { if (searching) search(rows, query) else rows }
    val popular = remember(rows) {
        POPULAR_CITIES.mapNotNull { id -> rows.firstOrNull { it.city.id == id } }
    }
    // The best match is the first row, wherever the list was left.
    LaunchedEffect(query) { scroll.scrollToItem(0) }
    val here = instant.atZone(ZoneId.systemDefault())
    val row: @Composable (CityRow) -> Unit = { item ->
        CityListRow(item, here, instant.atZone(item.city.zone), time, item.city.id == chosen, item.city.id in onTile) {
            onPick(item.city)
        }
    }
    LazyColumn(modifier, state = scroll, contentPadding = PaddingValues(top = 8.dp, bottom = 24.dp)) {
        if (!searching && popular.isNotEmpty()) {
            item(key = "popular") { CityHeading(stringResource(R.string.standby_cities_popular)) }
            items(popular, key = { "p_" + it.city.id }) { row(it) }
            item(key = "all") { CityHeading(stringResource(R.string.standby_cities_all)) }
        }
        items(found, key = { it.city.id }) { row(it) }
        if (searching && found.isEmpty() && rows.isNotEmpty()) {
            item(key = "none") {
                Text(
                    stringResource(R.string.standby_cities_none),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 20.dp),
                )
            }
        }
    }
}

@Composable
private fun CityHeading(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 12.dp, top = 12.dp, bottom = 4.dp),
    )
}

@Composable
private fun CityListRow(
    row: CityRow,
    here: ZonedDateTime,
    there: ZonedDateTime,
    time: DateTimeFormatter,
    chosen: Boolean,
    onTile: Boolean,
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val relation = relationText(here, there)
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(scheme.surfaceContainerHighest.copy(alpha = if (chosen) 0.72f else 0f))
            .semantics { selected = chosen }
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 60.dp)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    row.label,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = scheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (onTile) {
                    Spacer(Modifier.width(6.dp))
                    Icon(
                        Icons.Rounded.Check,
                        contentDescription = stringResource(R.string.standby_cities_on_tile),
                        tint = if (chosen) scheme.primary else scheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
            Text(
                if (row.country.isBlank() || row.country == row.label) relation else "${row.country} · $relation",
                style = MaterialTheme.typography.bodyMedium,
                color = scheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(12.dp))
        Icon(
            if (there.isDaytime) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
            contentDescription = null,
            tint = if (there.isDaytime) scheme.tertiary else scheme.onSurfaceVariant,
            modifier = Modifier.size(16.dp),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            time.format(there),
            style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
            color = scheme.onSurface,
            maxLines = 1,
        )
    }
}

/** A second-place action: the options' frosted capsule. */
@Composable
private fun QuietCapsule(label: String, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Box(
        Modifier
            .heightIn(min = 44.dp)
            .clip(CircleShape)
            .background(scheme.surfaceContainerHighest.copy(alpha = 0.72f))
            .border(0.5.dp, scheme.onSurface.copy(alpha = 0.12f), CircleShape)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 20.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = scheme.onSurface)
    }
}

/** Presses in under the finger and springs back, as Standby's other controls do. */
@Composable
internal fun Modifier.pressScale(clickable: (MutableInteractionSource) -> Modifier): Modifier {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        if (pressed) 0.93f else 1f,
        if (pressed) appleSpring(0.16f) else appleSpring(0.38f, 0.6f),
        label = "pressScale",
    )
    return this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .then(clickable(interaction))
}
