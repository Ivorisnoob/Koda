package com.ivor.ivormusic.ui.video
import com.ivor.ivormusic.ui.components.AdaptiveModalSheet
import androidx.compose.ui.res.stringResource
import com.ivor.ivormusic.R

import com.ivor.ivormusic.util.KLog

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material3.Button
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import com.ivor.ivormusic.data.CaptionTrack
import com.ivor.ivormusic.data.DownloadRepository
import com.ivor.ivormusic.data.DownloadedCaptionStore
import com.ivor.ivormusic.data.DownloadStatus
import com.ivor.ivormusic.data.Song
import com.ivor.ivormusic.data.ThemePreferences
import com.ivor.ivormusic.data.VideoItem
import com.ivor.ivormusic.data.VideoQuality
import com.ivor.ivormusic.data.YouTubeAudioTrack
import com.ivor.ivormusic.data.YouTubeAudioTrackKind
import com.ivor.ivormusic.data.YouTubeRepository
import com.ivor.ivormusic.ui.downloads.formatDownloadSize
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Bottom sheet for downloading a video: shows the downloadable quality
 * ladder as selectable pills, an optional "remember this quality" switch
 * that stores the pick as the default download quality, and a download
 * button that queues the transfer and dismisses itself.
 *
 * Qualities are fetched on open (one /player call, same resolution the
 * player itself does) and filtered to what the download pipeline can
 * actually produce: MP4 adaptive pairs the muxer accepts, with the muxed
 * progressive stream as the last resort. DASH and webm/HDR entries are
 * excluded on purpose — see DownloadRepository.attemptVideoDownload.
 *
 * A video with dubs or an audio description gets an audio track row, opening
 * on [preferredAudioTrackId] (the dub the player is on) or else the original;
 * the pick replaces the pair's audio half, like the player's own switch. The
 * "Audio only" format saves just the chosen soundtrack as a song download.
 * Neither choice is remembered: a language is a per-video decision.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)
@Composable
fun VideoDownloadSheet(
    video: VideoItem,
    onDismiss: () -> Unit,
    preferredAudioTrackId: String? = null,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val themePreferences = remember(context) { ThemePreferences(context) }
    val youtubeRepository = remember(context) { YouTubeRepository(context) }
    val downloadRepository = remember(context) { DownloadRepository.getInstance(context) }

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var options by remember(video.videoId) { mutableStateOf<List<VideoQuality>?>(null) }
    var loadFailed by remember(video.videoId) { mutableStateOf(false) }
    var selectedLabel by remember(video.videoId) { mutableStateOf<String?>(null) }
    var rememberQuality by remember { mutableStateOf(false) }
    var queued by remember(video.videoId) { mutableStateOf(false) }
    var estimatedBytes by remember(video.videoId) { mutableStateOf<Long?>(null) }
    var sizeLoading by remember(video.videoId) { mutableStateOf(false) }
    var sizeResolved by remember(video.videoId) { mutableStateOf(false) }

    // Captions to keep with the download. Null while unknown; the section only
    // appears once there is something to choose, so a video without captions
    // shows nothing rather than an empty heading.
    var captionTracks by remember(video.videoId) { mutableStateOf<List<CaptionTrack>?>(null) }
    var selectedCaptions by remember(video.videoId) { mutableStateOf<Set<String>>(emptySet()) }
    var showAllCaptions by remember(video.videoId) { mutableStateOf(false) }

    // Soundtracks to choose from: empty unless there are at least two, which
    // is when the row appears. A dub served only as WebM is left out, since
    // neither an MP4 nor an .m4a can hold it.
    var audioTracks by remember(video.videoId) { mutableStateOf<List<YouTubeAudioTrack>>(emptyList()) }
    var selectedTrackId by remember(video.videoId) { mutableStateOf<String?>(null) }
    // Opens on the kind already queued or paused for this video, so the sheet
    // shows that download's state instead of offering a second one.
    var audioOnly by remember(video.videoId) {
        mutableStateOf(
            downloadRepository.downloadProgress.value[video.videoId]?.request?.isVideo == false
        )
    }
    val selectedTrack = audioTracks.firstOrNull { it.id == selectedTrackId }
    // The original travels with the ladder already, so only another track is
    // named on the request.
    val requestedTrackId = selectedTrack?.takeUnless { it.isOriginal }?.id

    val downloadedVideos by downloadRepository.downloadedVideos.collectAsState()
    val downloadedSongs by downloadRepository.downloadedSongs.collectAsState()
    val progressMap by downloadRepository.downloadProgress.collectAsState()
    // Audio only is saved as a song, so it is already there when the music
    // library holds this video's id.
    val alreadyDownloaded = if (audioOnly) {
        downloadedSongs.any { it.id == video.videoId }
    } else {
        downloadedVideos.any { it.id == video.videoId }
    }
    // Video and audio-only downloads share the video id, so the queue holds at
    // most one of them. Only an entry of the kind picked here drives this
    // sheet's progress and resume; one of the other kind blocks a new request.
    val entryForId = progressMap[video.videoId]
    val entryHeld = entryForId?.status.let {
        it == DownloadStatus.DOWNLOADING || it == DownloadStatus.QUEUED || it == DownloadStatus.PAUSED
    }
    val otherKindBusy = entryHeld && entryForId?.request?.isVideo == audioOnly
    val activeEntry = entryForId?.takeUnless { otherKindBusy }
    val inFlight = activeEntry?.status.let {
        it == DownloadStatus.DOWNLOADING || it == DownloadStatus.QUEUED
    }
    // A paused download is still held by the queue, which refuses a second
    // request for it. Offered as a fresh download, the button said "Added" and
    // nothing happened.
    val paused = activeEntry?.status == DownloadStatus.PAUSED

    fun height(label: String): Int = label.takeWhile { it.isDigit() }.toIntOrNull() ?: 0

    LaunchedEffect(video.videoId) {
        try {
            val streams = youtubeRepository.getVideoStreamResult(video.videoId)
            val qualities = streams.qualities
            val tracks = streams.audioTracks
                .filter { it.isOriginal || it.isMp4Audio }
                .takeIf { it.size > 1 }
                .orEmpty()
            audioTracks = tracks
            selectedTrackId = (
                tracks.firstOrNull { it.id == preferredAudioTrackId }
                    ?: tracks.firstOrNull { it.isOriginal }
                    ?: tracks.firstOrNull()
                )?.id
            // Same eligibility rules as the download worker: MP4 adaptive
            // pairs first, else the muxed progressive stream (typically 360p).
            val mp4Adaptive = qualities.filter {
                !it.isDASH && it.audioUrl != null && it.isMp4DownloadCompatible
            }
            val downloadable = mp4Adaptive.ifEmpty {
                qualities.filter { !it.isDASH && it.audioUrl == null && it.isMp4Container }
            }.distinctBy { it.resolution }
            options = downloadable
            loadFailed = downloadable.isEmpty() && qualities.isEmpty()

            // Preselect the stored default: best label at or below its height,
            // "auto" (or no match below) meaning the best available.
            val preferred = themePreferences.getDownloadVideoQuality()
            val targetHeight = height(preferred)
            selectedLabel = when {
                downloadable.isEmpty() -> null
                preferred == ThemePreferences.VIDEO_QUALITY_AUTO || targetHeight == 0 ->
                    downloadable.first().resolution
                else -> downloadable.firstOrNull { height(it.resolution) in 1..targetHeight }?.resolution
                    ?: downloadable.first().resolution
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            KLog.w("VideoDownloadSheet", "Failed to load qualities", e)
            options = emptyList()
            loadFailed = true
        }
    }

    // After the qualities: that resolution reads the same /player response the
    // caption list comes from, so this is normally answered from memory.
    LaunchedEffect(video.videoId, options != null) {
        if (options == null) return@LaunchedEffect
        val tracks = youtubeRepository.getCaptionTracks(video.videoId)
        val locales = context.resources.configuration.locales
        selectedCaptions = DownloadedCaptionStore.preferredTracks(
            available = tracks,
            savedLanguage = themePreferences.getCaptionLanguageCode(),
            deviceLanguages = (0 until locales.size()).map { locales[it].language },
        ).mapTo(HashSet()) { DownloadedCaptionStore.keyOf(it) }
        captionTracks = tracks
    }

    LaunchedEffect(selectedLabel, options, audioOnly, selectedTrackId) {
        val dub = selectedTrack?.takeUnless { it.isOriginal }
        if (audioOnly) {
            if (options == null || loadFailed) {
                estimatedBytes = null
                sizeLoading = false
                sizeResolved = false
                return@LaunchedEffect
            }
            estimatedBytes = null
            sizeResolved = false
            sizeLoading = true
            estimatedBytes = if (dub != null) {
                downloadRepository.estimateMediaBytes(dub.url)
            } else {
                downloadRepository.estimateSongDownloadBytes(
                    Song.fromYouTube(
                        videoId = video.videoId,
                        title = video.title,
                        artist = video.channelName,
                        album = "",
                        duration = video.duration * 1000,
                        thumbnailUrl = video.thumbnailUrl
                    )
                )
            }
            sizeLoading = false
            sizeResolved = true
            return@LaunchedEffect
        }
        val selected = options.orEmpty().firstOrNull { it.resolution == selectedLabel }
            ?.let { quality ->
                // Size the file that will be written: the dub replaces the
                // audio half, and a progressive stream has none to replace.
                if (dub != null && quality.audioUrl != null) quality.copy(audioUrl = dub.url)
                else quality
            }
        if (selected == null) {
            estimatedBytes = null
            sizeLoading = false
            sizeResolved = false
            return@LaunchedEffect
        }
        estimatedBytes = null
        sizeResolved = false
        sizeLoading = true
        estimatedBytes = downloadRepository.estimateVideoDownloadBytes(selected)
        sizeLoading = false
        sizeResolved = true
    }

    // Linger on the queued state for a beat, then close (same rhythm as the
    // save sheet's post-save dismissal)
    LaunchedEffect(queued) {
        if (queued) {
            delay(900)
            onDismiss()
        }
    }

    AdaptiveModalSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        contentColor = MaterialTheme.colorScheme.onSurface
    ) {
        Column(
            modifier = Modifier
                // Qualities, captions and the rest run past a short or
                // landscape window; unscrolled, the Download button was the
                // part that got clipped away.
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 32.dp)
        ) {
            Text(
                text = stringResource(R.string.vd_title),
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface
            )

            Spacer(modifier = Modifier.height(14.dp))

            Row(verticalAlignment = Alignment.CenterVertically) {
                if (!video.thumbnailUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = video.thumbnailUrl,
                        contentDescription = null,
                        modifier = Modifier
                            .width(96.dp)
                            .height(54.dp)
                            .clip(RoundedCornerShape(12.dp)),
                        contentScale = ContentScale.Crop
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = video.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = video.channelName,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            // Video or just its sound. Offered once the streams are in, since
            // a failed load has neither to give.
            if (options != null && !loadFailed && !video.isLive) {
                Text(
                    text = stringResource(R.string.vd_download_as),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(10.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    QualityPill(
                        label = stringResource(R.string.vd_format_video),
                        selected = !audioOnly,
                        onClick = { audioOnly = false }
                    )
                    QualityPill(
                        label = stringResource(R.string.vd_format_audio_only),
                        selected = audioOnly,
                        onClick = { audioOnly = true }
                    )
                }
                Spacer(modifier = Modifier.height(20.dp))
            }

            if (!audioOnly) {
                Text(
                    text = stringResource(R.string.sp_video_quality),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(10.dp))

                when {
                    options == null -> Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 20.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        ContainedLoadingIndicator()
                    }
                    options.orEmpty().isEmpty() -> Row(
                        modifier = Modifier.padding(vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ErrorOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (loadFailed) stringResource(R.string.vd_load_failed)
                                else stringResource(R.string.vd_no_stream),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    else -> FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        options.orEmpty().forEach { quality ->
                            QualityPill(
                                label = quality.resolution,
                                selected = quality.resolution == selectedLabel,
                                onClick = { selectedLabel = quality.resolution }
                            )
                        }
                    }
                }
            }

            // The soundtrack: original, dubs, audio description. Hidden for
            // the single-track videos that are most of them.
            if (audioTracks.size > 1 && (audioOnly || selectedLabel != null)) {
                if (!audioOnly) Spacer(modifier = Modifier.height(20.dp))
                Text(
                    text = stringResource(R.string.vpc_audio_track),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(10.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    audioTracks.forEach { track ->
                        // YouTube's name says the language and marks the
                        // original; a machine dub and an audio description
                        // are said in so neither is picked by mistake.
                        val kind = when (track.kind) {
                            YouTubeAudioTrackKind.AUTO_DUBBED ->
                                stringResource(R.string.vpc_audio_track_auto_dubbed)
                            YouTubeAudioTrackKind.DESCRIPTIVE ->
                                stringResource(R.string.vpc_audio_track_descriptive)
                            else -> null
                        }
                        QualityPill(
                            label = kind?.let {
                                stringResource(R.string.vd_audio_track_labelled, track.displayName, it)
                            } ?: track.displayName,
                            selected = track.id == selectedTrackId,
                            onClick = { selectedTrackId = track.id }
                        )
                    }
                }
            }

            // Captions to keep offline. Only for a video that can be downloaded
            // and has some: tap to add or drop a language, none is allowed.
            val tracks = captionTracks.orEmpty()
            if (!audioOnly && selectedLabel != null && tracks.isNotEmpty()) {
                Spacer(modifier = Modifier.height(20.dp))
                Text(
                    text = stringResource(R.string.vp_captions),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(10.dp))
                // Some videos list a hundred translations. The ticked ones and
                // the first few lead; the rest wait behind one pill.
                val collapsed = remember(tracks, showAllCaptions) {
                    if (showAllCaptions || tracks.size <= CAPTION_PILLS_COLLAPSED) tracks
                    else {
                        val ticked = tracks.filter { DownloadedCaptionStore.keyOf(it) in selectedCaptions }
                        (ticked + tracks.filterNot { it in ticked })
                            .take(maxOf(CAPTION_PILLS_COLLAPSED, ticked.size))
                    }
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    collapsed.forEach { track ->
                        val key = DownloadedCaptionStore.keyOf(track)
                        QualityPill(
                            label = if (track.isAutoGenerated) "${track.name} (auto)" else track.name,
                            selected = key in selectedCaptions,
                            onClick = {
                                selectedCaptions =
                                    if (key in selectedCaptions) selectedCaptions - key
                                    else selectedCaptions + key
                            }
                        )
                    }
                    val hidden = tracks.size - collapsed.size
                    if (hidden > 0) {
                        QualityPill(
                            label = stringResource(R.string.vd_captions_more, hidden),
                            selected = false,
                            onClick = { showAllCaptions = true }
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            if (audioOnly || selectedLabel != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Storage,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.vd_estimated),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = when {
                                sizeLoading -> stringResource(R.string.vd_calculating)
                                estimatedBytes != null -> formatDownloadSize(estimatedBytes!!)
                                sizeResolved -> stringResource(R.string.vd_size_unavailable)
                                else -> ""
                            },
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (estimatedBytes == null && sizeResolved) {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            }
                        )
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
            }

            // Remember-as-default switch: persisted only when the download
            // actually starts, so browsing pills never rewrites the default.
            // A video quality, so not offered for audio only.
            if (!audioOnly) Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.vd_remember_quality),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = stringResource(R.string.vd_remember_sub),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = rememberQuality,
                    onCheckedChange = { rememberQuality = it },
                    enabled = selectedLabel != null
                )
            }

            Spacer(modifier = Modifier.height(20.dp))

            Button(
                onClick = {
                    if (paused) {
                        downloadRepository.resumeDownload(video.videoId)
                        queued = true
                        return@Button
                    }
                    if (audioOnly) {
                        val trackId = requestedTrackId
                        scope.launch { downloadRepository.downloadVideoAudio(video, trackId) }
                        queued = true
                        return@Button
                    }
                    val label = selectedLabel ?: return@Button
                    if (rememberQuality) themePreferences.setDownloadVideoQuality(label)
                    // Null while the caption list has not arrived: the
                    // download then keeps the likely ones rather than none.
                    val captions = selectedCaptions.takeIf { captionTracks != null }
                    val trackId = requestedTrackId
                    scope.launch {
                        downloadRepository.downloadVideo(video, label, captions, trackId)
                    }
                    queued = true
                },
                // Resuming needs neither the quality ladder nor the size: the
                // paused request already carries its choice.
                enabled = !queued && !alreadyDownloaded && !inFlight && !otherKindBusy &&
                    (paused || (
                        (if (audioOnly) options != null && !loadFailed else selectedLabel != null) &&
                            !sizeLoading && sizeResolved
                        )),
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
            ) {
                when {
                    alreadyDownloaded -> {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = null,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(text = stringResource(R.string.vd_already), fontWeight = FontWeight.SemiBold)
                    }
                    queued || inFlight -> {
                        LoadingIndicator(modifier = Modifier.size(22.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        // What the download is really doing. This read
                        // "Preparing" for a video waiting its turn and for one
                        // most of the way through alike.
                        Text(
                            text = when {
                                queued -> stringResource(R.string.vd_added)
                                activeEntry?.status == DownloadStatus.QUEUED ->
                                    stringResource(R.string.dl_waiting)
                                activeEntry?.finishing == true ->
                                    stringResource(R.string.dl_finishing)
                                (activeEntry?.totalBytes ?: 0L) > 0L ->
                                    "${((activeEntry?.progress ?: 0f) * 100).toInt()}%"
                                else -> stringResource(R.string.dl_preparing)
                            },
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    otherKindBusy -> {
                        Text(
                            text = stringResource(R.string.vd_other_kind_busy),
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    paused -> {
                        Icon(
                            imageVector = Icons.Rounded.Download,
                            contentDescription = null,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(text = stringResource(R.string.dl_resume), fontWeight = FontWeight.SemiBold)
                    }
                    else -> {
                        Icon(
                            imageVector = Icons.Rounded.Download,
                            contentDescription = null,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = estimatedBytes?.let {
                                "Download • ${formatDownloadSize(it)}"
                            } ?: stringResource(R.string.song_options_download),
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    }
}

/** Caption pills shown before the rest fold behind a "more" pill. */
private const val CAPTION_PILLS_COLLAPSED = 6

/**
 * One selectable quality label: a tonal pill that fills with
 * primaryContainer and gains a leading check when selected, with the house
 * press-scale spring.
 */
@Composable
private fun QualityPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.94f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
        label = "qualityPillScale"
    )
    val containerColor by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.primaryContainer
            else MaterialTheme.colorScheme.surfaceContainerHigh,
        label = "qualityPillColor"
    )
    val contentColor = if (selected) MaterialTheme.colorScheme.onPrimaryContainer
        else MaterialTheme.colorScheme.onSurface

    Surface(
        modifier = Modifier
            .scale(scale)
            .clip(RoundedCornerShape(14.dp))
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            ),
        shape = RoundedCornerShape(14.dp),
        color = containerColor
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (selected) {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = contentColor
            )
        }
    }
}
