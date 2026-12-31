package com.ivor.ivormusic.ui.settings

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Animation
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ivor.ivormusic.R
import com.ivor.ivormusic.data.CacheChoices
import com.ivor.ivormusic.data.CacheManager
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** One kind of cached thing: what it is called, its colour in the bar, and what it takes. */
private class CacheShare(
    val kind: CacheManager.Kind,
    val icon: ImageVector,
    val title: String,
    val subtitle: String,
    val bytes: Long,
    val color: Color,
    val onColor: Color,
)

/**
 * What Koda keeps so it does not have to fetch it twice: how much there is of
 * each kind, and which of it stays.
 *
 * The sizes are counted from the disk while the page is open, not added up
 * from what Koda remembers writing.
 */
@Composable
internal fun StorageSettingsPage(
    cacheEnabled: Boolean,
    onCacheEnabledToggle: (Boolean) -> Unit,
    videoCacheEnabled: Boolean,
    onVideoCacheEnabledToggle: (Boolean) -> Unit,
    shortsCacheEnabled: Boolean,
    onShortsCacheEnabledToggle: (Boolean) -> Unit,
    playbackPreloadEnabled: Boolean,
    onPlaybackPreloadEnabledToggle: (Boolean) -> Unit,
    maxCacheSizeMb: Long,
    onMaxCacheSizeMbChange: (Long) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var choices by remember { mutableStateOf(CacheChoices.read(context)) }
    val choose: (CacheChoices) -> Unit = {
        choices = it
        it.write(context)
        CacheManager.choicesChanged(context)
    }

    var usage by remember { mutableStateOf<CacheManager.Usage?>(null) }
    var recount by remember { mutableIntStateOf(0) }
    LaunchedEffect(recount) {
        while (isActive) {
            usage = withContext(Dispatchers.IO) { CacheManager.usage(context) }
            delay(4_000)
        }
    }
    var clearing by remember { mutableStateOf<CacheShare?>(null) }

    val videos = LocalVideosOn.current
    SettingsDetailScaffold(title = stringResource(R.string.sp_cache), onBack = onBack) {
        item {
            val shares = usage?.let { cacheShares(it) }.orEmpty()
            SettingsCard {
                CacheTotal(total = usage?.total, shares = shares)
                shares.forEach { share ->
                    CacheShareRow(share) { if (share.bytes > 0) clearing = share }
                }
            }
            Spacer(Modifier.height(8.dp))
            SettingsFootnote(icon = Icons.Rounded.Info, text = stringResource(R.string.ca_clear_hint))
        }

        item {
            SettingsSection(title = stringResource(R.string.ca_section_songs)) {
                SettingsCard {
                    SettingsToggleRow(
                        icon = Icons.Rounded.MusicNote,
                        title = stringResource(R.string.sp_cache_music),
                        subtitle = stringResource(R.string.sp_cache_music_sub),
                        enabled = cacheEnabled,
                        onToggle = onCacheEnabledToggle,
                        explanation = stringResource(R.string.si_cache_music)
                    )
                    if (cacheEnabled) {
                        SettingsChoiceRow(
                            icon = Icons.Rounded.Favorite,
                            title = stringResource(R.string.ca_which),
                            subtitle = stringResource(R.string.ca_which_sub),
                            labels = listOf(
                                stringResource(R.string.ca_which_every), stringResource(R.string.ca_which_liked)
                            ),
                            selectedIndex = if (choices.likedOnly) 1 else 0,
                            onSelect = { choose(choices.copy(likedOnly = it == 1)) },
                            explanation = stringResource(R.string.ca_which_info)
                        )
                        val lengths = listOf(0, 10, 30, 60)
                        SettingsChoiceRow(
                            icon = Icons.Rounded.Timer,
                            title = stringResource(R.string.ca_long),
                            subtitle = stringResource(R.string.ca_long_sub),
                            labels = listOf(
                                stringResource(R.string.ca_long_any),
                                stringResource(R.string.ca_minutes, 10),
                                stringResource(R.string.ca_minutes, 30),
                                stringResource(R.string.ca_hour)
                            ),
                            selectedIndex = lengths.indexOf(choices.longestMinutes),
                            onSelect = { choose(choices.copy(longestMinutes = lengths[it])) }
                        )
                        SettingsToggleRow(
                            icon = Icons.Rounded.Tune,
                            title = stringResource(R.string.ca_unfinished),
                            subtitle = stringResource(R.string.ca_unfinished_sub),
                            enabled = choices.keepUnfinished,
                            onToggle = { choose(choices.copy(keepUnfinished = it)) },
                            explanation = stringResource(R.string.ca_unfinished_info)
                        )
                        SettingsToggleRow(
                            icon = Icons.Rounded.Favorite,
                            title = stringResource(R.string.ca_liked_last),
                            subtitle = stringResource(R.string.ca_liked_last_sub),
                            enabled = choices.likedLast,
                            onToggle = { choose(choices.copy(likedLast = it)) }
                        )
                    }
                    MaxCacheSizeSlider(
                        maxCacheSizeMb = maxCacheSizeMb,
                        onMaxCacheSizeMbChange = onMaxCacheSizeMbChange
                    )
                }
            }
        }

        item {
            SettingsSection(title = stringResource(R.string.ca_section_ahead)) {
                SettingsCard {
                    SettingsToggleRow(
                        icon = Icons.Rounded.SkipNext,
                        title = stringResource(R.string.sp_playback_preload),
                        subtitle = stringResource(R.string.sp_playback_preload_sub),
                        enabled = playbackPreloadEnabled,
                        onToggle = onPlaybackPreloadEnabledToggle,
                        explanation = stringResource(R.string.si_preload)
                    )
                    if (playbackPreloadEnabled) {
                        val counts = listOf(1, 3, 5)
                        SettingsChoiceRow(
                            icon = Icons.Rounded.MusicNote,
                            title = stringResource(R.string.ca_ahead_count),
                            subtitle = stringResource(R.string.ca_ahead_count_sub),
                            labels = counts.map { it.toString() },
                            selectedIndex = counts.indexOf(choices.preloadSongs),
                            onSelect = { choose(choices.copy(preloadSongs = counts[it])) }
                        )
                        SettingsChoiceRow(
                            icon = Icons.Rounded.Tune,
                            title = stringResource(R.string.ca_ahead_much),
                            subtitle = stringResource(R.string.ca_ahead_much_sub),
                            labels = listOf(
                                stringResource(R.string.ca_ahead_start), stringResource(R.string.ca_ahead_whole)
                            ),
                            selectedIndex = if (choices.preloadWhole) 1 else 0,
                            onSelect = { choose(choices.copy(preloadWhole = it == 1)) }
                        )
                    }
                    if (videos) SettingsToggleRow(
                        icon = Icons.Rounded.Bolt,
                        title = stringResource(R.string.ca_ahead_shorts),
                        subtitle = stringResource(R.string.ca_ahead_shorts_sub),
                        enabled = choices.preloadShorts,
                        onToggle = { choose(choices.copy(preloadShorts = it)) }
                    )
                    SettingsToggleRow(
                        icon = Icons.Rounded.Wifi,
                        title = stringResource(R.string.ca_ahead_wifi),
                        subtitle = stringResource(R.string.ca_ahead_wifi_sub),
                        enabled = choices.preloadWifiOnly,
                        onToggle = { choose(choices.copy(preloadWifiOnly = it)) },
                        available = playbackPreloadEnabled || choices.preloadShorts
                    )
                }
                SettingsFootnote(icon = Icons.Rounded.Info, text = stringResource(R.string.ca_ahead_note))
            }
        }

        if (videos) item {
            SettingsSection(title = stringResource(R.string.ca_section_videos)) {
                SettingsCard {
                    SettingsToggleRow(
                        icon = Icons.Rounded.Videocam,
                        title = stringResource(R.string.sp_cache_videos),
                        subtitle = stringResource(R.string.sp_cache_videos_sub),
                        enabled = videoCacheEnabled,
                        onToggle = onVideoCacheEnabledToggle,
                        explanation = stringResource(R.string.si_cache_videos)
                    )
                    SettingsToggleRow(
                        icon = Icons.Rounded.Bolt,
                        title = stringResource(R.string.sp_cache_shorts),
                        subtitle = stringResource(R.string.sp_cache_shorts_sub),
                        enabled = shortsCacheEnabled,
                        onToggle = onShortsCacheEnabledToggle,
                        explanation = stringResource(R.string.si_cache_shorts)
                    )
                    if (videoCacheEnabled || shortsCacheEnabled) {
                        val stays = listOf(CacheChoices.VIDEO_KEEP_SHORTEST, 24 * 60, 7 * 24 * 60)
                        SettingsChoiceRow(
                            icon = Icons.Rounded.Timer,
                            title = stringResource(R.string.ca_keep_for),
                            subtitle = stringResource(R.string.ca_keep_for_sub),
                            labels = listOf(
                                stringResource(R.string.ca_minutes, CacheChoices.VIDEO_KEEP_SHORTEST),
                                stringResource(R.string.ca_day),
                                stringResource(R.string.ca_week)
                            ),
                            selectedIndex = stays.indexOf(choices.videoKeepMinutes),
                            onSelect = { choose(choices.copy(videoKeepMinutes = stays[it])) }
                        )
                        val rooms = listOf(1024, 2048, 5120, 0)
                        SettingsChoiceRow(
                            icon = Icons.Rounded.Folder,
                            title = stringResource(R.string.ca_video_room),
                            subtitle = stringResource(R.string.ca_video_room_sub),
                            labels = rooms.map {
                                if (it == 0) stringResource(R.string.ca_no_limit) else cacheStopLabel(it.toLong())
                            },
                            selectedIndex = rooms.indexOf(choices.videoLimitMb),
                            onSelect = { choose(choices.copy(videoLimitMb = rooms[it])) }
                        )
                    }
                }
            }
        }

        item {
            SettingsSection(title = stringResource(R.string.ca_section_pictures)) {
                SettingsCard {
                    val rooms = listOf(100, CacheChoices.DEFAULT_PICTURE_LIMIT_MB, 500, 1024)
                    SettingsChoiceRow(
                        icon = Icons.Rounded.Image,
                        title = stringResource(R.string.ca_picture_room),
                        subtitle = stringResource(R.string.ca_picture_room_sub),
                        labels = rooms.map { cacheStopLabel(it.toLong()) },
                        selectedIndex = rooms.indexOf(choices.pictureLimitMb),
                        onSelect = { choose(choices.copy(pictureLimitMb = rooms[it])) }
                    )
                }
            }
        }
    }

    clearing?.let { share ->
        AlertDialog(
            onDismissRequest = { clearing = null },
            shape = RoundedCornerShape(32.dp),
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            icon = { Icon(Icons.Rounded.DeleteSweep, contentDescription = null) },
            title = { Text(stringResource(R.string.ca_clear_title, share.title.replaceFirstChar { it.lowercase() })) },
            text = {
                Text(
                    stringResource(
                        if (share.kind == CacheManager.Kind.SONGS) R.string.ca_clear_body_songs
                        else R.string.ca_clear_body,
                        CacheManager.formatSize(share.bytes)
                    )
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        clearing = null
                        scope.launch {
                            withContext(Dispatchers.IO) { CacheManager.clear(context, share.kind) }
                            recount++
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    )
                ) { Text(stringResource(R.string.ca_clear)) }
            },
            dismissButton = {
                TextButton(onClick = { clearing = null }) { Text(stringResource(android.R.string.cancel)) }
            }
        )
    }
}

/** Every kind worth a row. Lossless songs and moving covers only once there are some. */
@Composable
private fun cacheShares(usage: CacheManager.Usage): List<CacheShare> {
    val videos = LocalVideosOn.current
    val scheme = MaterialTheme.colorScheme
    val nothing = stringResource(R.string.ca_nothing)
    return buildList {
        add(
            CacheShare(
                CacheManager.Kind.SONGS, Icons.Rounded.MusicNote, stringResource(R.string.ca_songs),
                when {
                    usage.wholeSongs + usage.unfinishedSongs == 0 -> nothing
                    usage.unfinishedSongs == 0 -> stringResource(R.string.ca_songs_whole, usage.wholeSongs)
                    else -> stringResource(R.string.ca_songs_split, usage.wholeSongs, usage.unfinishedSongs)
                },
                usage.songs, scheme.primary, scheme.onPrimary
            )
        )
        if (usage.lossless > 0) add(
            CacheShare(
                CacheManager.Kind.LOSSLESS, Icons.Rounded.HighQuality, stringResource(R.string.ca_lossless),
                stringResource(R.string.ca_lossless_sub), usage.lossless,
                scheme.primaryContainer, scheme.onPrimaryContainer
            )
        )
        // Off, they are listed only while there is something left to clear.
        if (videos || usage.videos > 0) add(
            CacheShare(
                CacheManager.Kind.VIDEOS, Icons.Rounded.Videocam, stringResource(R.string.ca_videos),
                "", usage.videos, scheme.tertiary, scheme.onTertiary
            )
        )
        if (videos || usage.shorts > 0) add(
            CacheShare(
                CacheManager.Kind.SHORTS, Icons.Rounded.Bolt, stringResource(R.string.ca_shorts),
                "", usage.shorts, scheme.tertiaryContainer, scheme.onTertiaryContainer
            )
        )
        add(
            CacheShare(
                CacheManager.Kind.PICTURES, Icons.Rounded.Image, stringResource(R.string.ca_pictures),
                stringResource(R.string.ca_pictures_sub), usage.pictures, scheme.secondary, scheme.onSecondary
            )
        )
        if (usage.covers > 0) add(
            CacheShare(
                CacheManager.Kind.COVERS, Icons.Rounded.Animation, stringResource(R.string.ca_covers),
                stringResource(R.string.ca_covers_sub), usage.covers,
                scheme.secondaryContainer, scheme.onSecondaryContainer
            )
        )
    }
}

/** Everything together, over a bar split into the colours the rows below wear. */
@Composable
private fun CacheTotal(total: Long?, shares: List<CacheShare>) {
    val scheme = MaterialTheme.colorScheme
    Column(Modifier.padding(horizontal = 16.dp, vertical = 20.dp)) {
        Text(
            text = stringResource(R.string.ca_total),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = scheme.onSurfaceVariant
        )
        Text(
            text = total?.let(CacheManager::formatSize) ?: " ",
            style = MaterialTheme.typography.displaySmall,
            fontWeight = FontWeight.Bold,
            color = scheme.primary
        )
        Spacer(Modifier.height(14.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(16.dp)
                .clip(CircleShape)
                .background(scheme.surfaceContainerHighest),
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            val shown = shares.filter { it.bytes > 0 }
            val sum = shown.sumOf { it.bytes }.coerceAtLeast(1)
            shown.forEach { share ->
                // Never thinner than can be seen, however small beside the rest.
                val part by animateFloatAsState(
                    (share.bytes.toFloat() / sum).coerceAtLeast(0.015f), label = "cacheShare"
                )
                Box(Modifier.weight(part).fillMaxHeight().background(share.color))
            }
        }
    }
}

@Composable
private fun CacheShareRow(share: CacheShare, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .settingsJumpTarget(share.title)
            .clickable(enabled = share.bytes > 0, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier.size(40.dp).clip(CircleShape).background(share.color),
            contentAlignment = Alignment.Center
        ) {
            Icon(share.icon, contentDescription = null, tint = share.onColor, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = share.title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = scheme.onSurface
            )
            if (share.subtitle.isNotEmpty()) Text(
                text = share.subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant
            )
        }
        Spacer(Modifier.width(12.dp))
        Text(
            text = CacheManager.formatSize(share.bytes),
            style = MaterialTheme.typography.titleSmall,
            color = scheme.onSurfaceVariant
        )
        Spacer(Modifier.width(12.dp))
        Icon(
            imageVector = Icons.Rounded.DeleteOutline,
            contentDescription = stringResource(R.string.ca_clear),
            tint = if (share.bytes > 0) scheme.onSurfaceVariant else scheme.onSurfaceVariant.copy(alpha = 0.3f),
            modifier = Modifier.size(22.dp)
        )
    }
}

/**
 * The cache ceiling, as one continuous choice rather than four preset buttons.
 *
 * Four connected buttons could only ever offer four sizes, and the top one was
 * 2 GB - which is a whole rotation of songs for someone who listens offline on
 * a commute and nothing at all for someone with a 512 GB phone. A slider spans
 * 256 MB to 10 GB in steps people actually think in, and says the cost of the
 * choice out loud rather than refusing it: past [CacheManager.LARGE_CACHE_WARNING_MB]
 * it explains that the space is real, and it names the device's free space when
 * the chosen ceiling is more than the volume can give.
 *
 * The value is previewed while dragging and written on release, for the reason
 * the display-size slider does the same: a commit per step reaches
 * [CacheManager.setMaxCacheSize], which trims spans off a live cache, so
 * dragging from 10 GB to 256 MB would evict on the way past every stop.
 */
@Composable
private fun MaxCacheSizeSlider(
    maxCacheSizeMb: Long,
    onMaxCacheSizeMbChange: (Long) -> Unit
) {
    val context = LocalContext.current
    // Stops people think in: two below a gigabyte, then whole gigabytes. A raw
    // continuous range would let someone land on 3,417 MB, which is a number
    // nobody chose.
    val stops = remember {
        listOf(256L, 512L) + (1..10).map { it * 1024L }
    }
    val storedIndex = remember(maxCacheSizeMb, stops) {
        stops.indices.minByOrNull { kotlin.math.abs(stops[it] - maxCacheSizeMb) } ?: 1
    }
    // Keyed on the stored value so an external change (a restore, a reset)
    // moves the thumb instead of leaving it on a stale preview.
    var sliderIndex by remember(storedIndex) { mutableStateOf(storedIndex.toFloat()) }
    val selectedMb = stops[sliderIndex.roundToInt().coerceIn(stops.indices)]

    val freeBytes = remember { CacheManager.availableSpaceBytes(context) }
    val selectedBytes = selectedMb * 1024L * 1024L
    val exceedsFreeSpace = freeBytes in 0 until selectedBytes

    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.sp_max_cache_size),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = cacheStopLabel(selectedMb),
                color = MaterialTheme.colorScheme.primary,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold
            )
        }

        Slider(
            value = sliderIndex,
            onValueChange = { sliderIndex = it },
            onValueChangeFinished = {
                onMaxCacheSizeMbChange(stops[sliderIndex.roundToInt().coerceIn(stops.indices)])
            },
            valueRange = 0f..(stops.lastIndex).toFloat(),
            steps = stops.size - 2,
            colors = SliderDefaults.colors(
                thumbColor = MaterialTheme.colorScheme.primary,
                activeTrackColor = MaterialTheme.colorScheme.primary
            )
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = cacheStopLabel(stops.first()),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.labelSmall
            )
            Text(
                text = cacheStopLabel(stops.last()),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.labelSmall
            )
        }

        // Two different things to say, and the space one wins: being told the
        // device cannot hold what was just chosen matters more than being told
        // a large cache is large.
        val warning = when {
            exceedsFreeSpace -> stringResource(
                R.string.sp_cache_size_low_space,
                CacheManager.formatSize(freeBytes)
            )
            selectedMb >= CacheManager.LARGE_CACHE_WARNING_MB -> stringResource(
                R.string.sp_cache_size_large_warning,
                cacheStopLabel(selectedMb)
            )
            else -> null
        }
        // Held across the exit animation: reading the null straight through
        // would blank the line for the frames the row spends collapsing.
        var lastWarning by remember { mutableStateOf("") }
        LaunchedEffect(warning) { if (warning != null) lastWarning = warning }

        AnimatedVisibility(
            visible = warning != null,
            enter = fadeIn(tween(180)) + expandVertically(
                animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy)
            ),
            exit = fadeOut(tween(140)) + shrinkVertically()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp),
                verticalAlignment = Alignment.Top
            ) {
                Icon(
                    imageVector = Icons.Rounded.WarningAmber,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = warning ?: lastWarning,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                    lineHeight = 17.sp
                )
            }
        }
    }
}

/** Whole gigabytes read as gigabytes; the two sub-gigabyte stops as megabytes. */
private fun cacheStopLabel(sizeMb: Long): String =
    if (sizeMb >= 1024L && sizeMb % 1024L == 0L) "${sizeMb / 1024L} GB" else "$sizeMb MB"
