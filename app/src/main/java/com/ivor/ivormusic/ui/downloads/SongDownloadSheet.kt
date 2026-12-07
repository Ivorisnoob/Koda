package com.ivor.ivormusic.ui.downloads
import com.ivor.ivormusic.ui.components.AdaptiveModalSheet
import androidx.compose.ui.res.stringResource
import com.ivor.ivormusic.R

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ivor.ivormusic.data.DownloadAudioFormat
import com.ivor.ivormusic.data.DownloadRepository
import com.ivor.ivormusic.data.MusicDownloadOptions
import com.ivor.ivormusic.data.Song
import com.ivor.ivormusic.data.ThemePreferences
import com.ivor.ivormusic.data.lossless.LosslessServerChain
import com.ivor.ivormusic.data.lossless.answered
import com.ivor.ivormusic.data.lossless.LosslessQuality
import com.ivor.ivormusic.data.lossless.LosslessTrack
import com.ivor.ivormusic.ui.components.SongArtwork
import java.util.Locale

/**
 * The sheet every individual music download goes through: which quality, with
 * the exact size of each on its card, whether to keep the lyrics, and whether
 * those choices become the default.
 *
 * It opens on the stored defaults and changes them only when asked to and only
 * once the download is confirmed, so trying a card never rewrites a setting.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SongDownloadSheet(
    song: Song,
    onConfirm: (MusicDownloadOptions) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val repository = remember(context) { DownloadRepository.getInstance(context) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var quality by remember(song.id) {
        mutableStateOf(ThemePreferences.currentDownloadMusicQuality(context))
    }
    var saveLyrics by remember(song.id) {
        mutableStateOf(ThemePreferences.saveLyricsWithDownloads(context))
    }
    var rememberChoices by remember(song.id) { mutableStateOf(false) }

    // Null while the one request that answers both cards is in flight; empty
    // when it did not answer, and the size is then asked for the chosen
    // quality alone through the download path's own fallbacks.
    var formats by remember(song.id) { mutableStateOf<List<DownloadAudioFormat>?>(null) }
    var fallbackBytes by remember(song.id) { mutableStateOf<Map<String, Long?>>(emptyMap()) }

    // The listener's lossless server, when downloads are offered from it, and
    // whether it has this song. Asked once per sheet so the card can say
    // "Not on your server" before anyone picks it.
    val losslessOffer = rememberLosslessDownloadOffer()
    var losslessLookup by remember(song.id) { mutableStateOf<LosslessLookup>(LosslessLookup.Checking) }
    var qualityTouched by remember(song.id) { mutableStateOf(false) }

    LaunchedEffect(song.id, losslessOffer) {
        val config = losslessOffer ?: return@LaunchedEffect
        if (config.downloadByDefault && !qualityTouched) {
            quality = ThemePreferences.DOWNLOAD_MUSIC_QUALITY_LOSSLESS
        }
        // A server that could not be asked has not said it lacks the song.
        val unanswered = java.util.concurrent.atomic.AtomicBoolean(false)
        losslessLookup = try {
            kotlinx.coroutines.withTimeoutOrNull(LOSSLESS_LOOKUP_TIMEOUT_MS) {
                LosslessServerChain.forSong(
                    context, config, song.title, song.artist, song.duration, config.downloadQuality,
                    onAttempt = { _, attempt -> if (!attempt.answered) unanswered.set(true) }
                ).find()
            }.let { found ->
                when {
                    found != null -> LosslessLookup.Found(found.second, found.first.displayName)
                    unanswered.get() -> LosslessLookup.Unknown
                    else -> LosslessLookup.Missing
                }
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            // Unreachable or refused: the download itself will try again and
            // fall back as the settings say, so the card stays choosable.
            LosslessLookup.Unknown
        }
        if (losslessLookup == LosslessLookup.Missing &&
            quality == ThemePreferences.DOWNLOAD_MUSIC_QUALITY_LOSSLESS
        ) {
            quality = ThemePreferences.DOWNLOAD_MUSIC_QUALITY_HIGH
        }
    }

    LaunchedEffect(song.id) {
        val resolved = repository.songDownloadFormats(song)
        formats = resolved
        // A song with one stream only: do not leave the missing one selected.
        if (quality != ThemePreferences.DOWNLOAD_MUSIC_QUALITY_LOSSLESS &&
            resolved.isNotEmpty() && resolved.none { it.quality == quality }
        ) {
            quality = resolved.first().quality
        }
    }
    LaunchedEffect(song.id, formats, quality) {
        if (quality == ThemePreferences.DOWNLOAD_MUSIC_QUALITY_LOSSLESS) return@LaunchedEffect
        if (formats?.isEmpty() == true && quality !in fallbackBytes) {
            val bytes = repository.estimateSongDownloadBytes(song, quality)
            fallbackBytes = fallbackBytes + (quality to bytes)
        }
    }

    // An estimate only: a FLAC's size depends on the music as much as its length.
    val losslessBytes = losslessOffer?.let { config ->
        song.duration.takeIf { it > 0L }?.let { ms ->
            ms / 1000L * nominalLosslessBitrate(config.downloadQuality) / 8L
        }
    }

    fun bytesFor(option: String): Long? =
        if (option == ThemePreferences.DOWNLOAD_MUSIC_QUALITY_LOSSLESS) losslessBytes
        else formats?.firstOrNull { it.quality == option }?.contentLength ?: fallbackBytes[option]

    val losslessSelected = quality == ThemePreferences.DOWNLOAD_MUSIC_QUALITY_LOSSLESS
    val selectedBytes = bytesFor(quality)
    val sizePending = if (losslessSelected) {
        losslessLookup == LosslessLookup.Checking
    } else {
        formats == null || (formats?.isEmpty() == true && quality !in fallbackBytes)
    }

    AdaptiveModalSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        contentColor = MaterialTheme.colorScheme.onSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                // Two cards, two tiles and a button run past a landscape or
                // large-font window; unscrolled, the button is what is lost.
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 32.dp)
        ) {
            Text(
                text = stringResource(R.string.sd_title),
                style = MaterialTheme.typography.headlineSmall
            )

            Spacer(Modifier.height(16.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                SongArtwork(
                    song = song,
                    contentDescription = null,
                    modifier = Modifier.size(64.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = song.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = song.artist,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(Modifier.height(22.dp))

            Text(
                text = stringResource(R.string.sd_quality),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(10.dp))

            val knownFormats = formats
            val highDetail = qualityDetail(knownFormats, ThemePreferences.DOWNLOAD_MUSIC_QUALITY_HIGH)
            val saverDetail = qualityDetail(knownFormats, ThemePreferences.DOWNLOAD_MUSIC_QUALITY_SAVER)
            val aboutSize = stringResource(R.string.sd_about_size)
            val losslessInfo = losslessOffer?.let { config ->
                val lookup = losslessLookup
                val hiRes = config.downloadQuality == LosslessQuality.HI_RES &&
                    (lookup as? LosslessLookup.Found)?.track?.quality?.let(::losslessTierOf) != false
                MusicQualityCardInfo(
                    detail = when (lookup) {
                        LosslessLookup.Checking -> stringResource(
                            if (config.activeServers.size > 1) R.string.sd_lossless_checking_many
                            else R.string.sd_lossless_checking
                        )
                        is LosslessLookup.Found -> if (config.activeServers.size > 1 && lookup.serverName != null) {
                            stringResource(
                                if (hiRes) R.string.sd_lossless_found_hires_on else R.string.sd_lossless_found_cd_on,
                                lookup.serverName
                            )
                        } else stringResource(
                            if (hiRes) R.string.sd_lossless_found_hires else R.string.sd_lossless_found_cd
                        )
                        else -> stringResource(
                            if (config.downloadQuality == LosslessQuality.HI_RES) R.string.sd_lossless_detail_hires
                            else R.string.sd_lossless_detail_cd
                        )
                    },
                    size = losslessBytes?.takeIf { lookup != LosslessLookup.Checking }
                        ?.let { aboutSize.format(formatDownloadSize(it)) },
                    sizeLoading = lookup == LosslessLookup.Checking,
                    available = lookup != LosslessLookup.Missing,
                    unavailableText = stringResource(
                        if (config.activeServers.size > 1) R.string.sd_lossless_missing_many
                        else R.string.sd_lossless_missing
                    ),
                )
            }
            val losslessHiRes = losslessOffer?.downloadQuality == LosslessQuality.HI_RES &&
                (losslessLookup as? LosslessLookup.Found)?.track?.quality?.let(::losslessTierOf) != false
            MusicQualityPicker(
                selected = quality,
                onSelect = {
                    qualityTouched = true
                    quality = it
                },
                lossless = losslessInfo,
                losslessHiRes = losslessHiRes,
                info = { option ->
                    MusicQualityCardInfo(
                        detail = if (option == ThemePreferences.DOWNLOAD_MUSIC_QUALITY_SAVER) saverDetail
                            else highDetail,
                        size = bytesFor(option)?.let(::formatDownloadSize),
                        sizeLoading = knownFormats == null ||
                            (knownFormats.isEmpty() && option == quality && option !in fallbackBytes),
                        available = knownFormats.isNullOrEmpty() ||
                            knownFormats.any { it.quality == option }
                    )
                }
            )

            Spacer(Modifier.height(12.dp))

            DownloadOptionSwitch(
                icon = Icons.Rounded.Lyrics,
                title = stringResource(R.string.sd_lyrics),
                subtitle = stringResource(R.string.sd_lyrics_sub),
                checked = saveLyrics,
                onCheckedChange = { saveLyrics = it }
            )

            Spacer(Modifier.height(10.dp))

            DownloadOptionSwitch(
                icon = Icons.Rounded.Bookmark,
                title = stringResource(R.string.sd_remember),
                subtitle = stringResource(R.string.sd_remember_sub),
                checked = rememberChoices,
                onCheckedChange = { rememberChoices = it }
            )

            Text(
                text = stringResource(R.string.sd_artwork_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 12.dp)
            )

            Spacer(Modifier.height(20.dp))

            Button(
                onClick = {
                    if (rememberChoices) {
                        rememberMusicDownloadQuality(context, quality, offersLossless = losslessOffer != null)
                        ThemePreferences.setSaveLyricsWithDownloads(context, saveLyrics)
                    }
                    onConfirm(MusicDownloadOptions(quality = quality, saveLyrics = saveLyrics))
                },
                enabled = !sizePending,
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
            ) {
                Icon(Icons.Rounded.Download, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(
                    text = selectedBytes?.let {
                        stringResource(R.string.sd_download_size, formatDownloadSize(it))
                    } ?: stringResource(R.string.song_options_download),
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

/** Whether the lossless server has the song in a download sheet. */
internal sealed interface LosslessLookup {
    data object Checking : LosslessLookup
    /** [serverName] is the server that has it, named when the listener has more than one. */
    data class Found(val track: LosslessTrack, val serverName: String? = null) : LosslessLookup
    data object Missing : LosslessLookup

    /** The server could not be asked; the download will try it itself. */
    data object Unknown : LosslessLookup
}

private const val LOSSLESS_LOOKUP_TIMEOUT_MS = 10_000L

/** The codec line under a quality's name: the real bitrate once known, the nominal one before. */
@Composable
private fun qualityDetail(formats: List<DownloadAudioFormat>?, quality: String): String =
    musicBitrateLabel(
        formats?.firstOrNull { it.quality == quality }?.bitrate?.takeIf { it > 0 }
            ?: nominalMusicBitrate(quality)
    )

internal fun formatDownloadSize(bytes: Long): String {
    val mib = bytes / (1024.0 * 1024.0)
    return if (mib >= 1024.0) {
        String.format(Locale.US, "%.1f GB", mib / 1024.0)
    } else {
        String.format(Locale.US, "%.1f MB", mib)
    }
}
