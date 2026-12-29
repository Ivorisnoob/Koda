package com.ivor.ivormusic.ui.video

import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import com.ivor.ivormusic.util.KLog

import android.content.Context
import android.net.Uri
import android.os.SystemClock
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.text.CueGroup
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.SeekParameters
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import com.ivor.ivormusic.cloud.CloudFriends
import com.ivor.ivormusic.cloud.CloudRoom
import com.ivor.ivormusic.data.CaptionBackground
import com.ivor.ivormusic.data.CaptionTextColor
import com.ivor.ivormusic.data.CaptionTrack
import com.ivor.ivormusic.data.captionTranslationSource
import com.ivor.ivormusic.video.CaptionTranslationState
import com.ivor.ivormusic.data.CacheManager
import com.ivor.ivormusic.data.DownloadedVideo
import com.ivor.ivormusic.data.LikeStatus
import com.ivor.ivormusic.data.LocalVideo
import com.ivor.ivormusic.data.PlayerTrackOption
import com.ivor.ivormusic.data.VideoDynamicRange
import com.ivor.ivormusic.data.audioTrackDetail
import com.ivor.ivormusic.data.audioTrackLabel
import com.ivor.ivormusic.data.localVideoQualityLabel
import com.ivor.ivormusic.data.textTrackLabel
import com.ivor.ivormusic.data.SegmentAction
import com.ivor.ivormusic.data.SponsorSegment
import com.ivor.ivormusic.data.segmentAt
import com.ivor.ivormusic.data.LocalSubscription
import com.ivor.ivormusic.data.BellLevel
import com.ivor.ivormusic.data.ChannelBellActions
import com.ivor.ivormusic.data.SubscriptionActions
import com.ivor.ivormusic.data.SubscriptionStore
import com.ivor.ivormusic.data.VideoStreamResult
import com.ivor.ivormusic.data.bestSdrFallback
import com.ivor.ivormusic.data.cappedAtHeight
import com.ivor.ivormusic.data.deviceVideoHeightCap
import com.ivor.ivormusic.data.TimedComment
import com.ivor.ivormusic.data.VideoEngagement
import com.ivor.ivormusic.data.VideoItem
import com.ivor.ivormusic.data.VideoQuality
import com.ivor.ivormusic.data.VideoPlaybackCacheStream
import com.ivor.ivormusic.data.VideoSeekPreview
import com.ivor.ivormusic.data.YouTubeAudioTrack
import com.ivor.ivormusic.data.YouTubeAudioTrackKind
import com.ivor.ivormusic.R
import com.ivor.ivormusic.data.VttCue
import com.ivor.ivormusic.data.YouTubeRepository
import com.ivor.ivormusic.data.ThemePreferences
import com.ivor.ivormusic.data.videoPlaybackCacheKey
import com.ivor.ivormusic.video.core.timedCommentsOf
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

internal enum class VideoEndAction {
    STOP,
    NEXT_IN_QUEUE,
    NEXT_RELATED
}

/**
 * Resolves one completed video into exactly one outcome. Keeping this decision
 * free of ExoPlayer makes the precedence explicit and unit-testable: autoplay
 * is the master gate, a user-chosen playlist beats recommendations, and PiP
 * may continue that playlist but never wanders into related videos.
 */
internal fun resolveVideoEndAction(
    autoplayEnabled: Boolean,
    queueHasNext: Boolean,
    isInPipMode: Boolean,
    hasRelatedVideo: Boolean
): VideoEndAction = when {
    !autoplayEnabled -> VideoEndAction.STOP
    queueHasNext -> VideoEndAction.NEXT_IN_QUEUE
    !isInPipMode && hasRelatedVideo -> VideoEndAction.NEXT_RELATED
    else -> VideoEndAction.STOP
}

@UnstableApi
class VideoPlayerViewModel(application: android.app.Application) : AndroidViewModel(application) {

    private val context: Context get() = getApplication()
    private val youtubeRepository = YouTubeRepository(context)
    private val themePreferences = ThemePreferences(context)
    private val videoHistoryRepository = com.ivor.ivormusic.data.VideoHistoryRepository(context)

    /**
     * Tallest rendition this panel can show. Read once: it describes the
     * hardware, not a setting, so it cannot change while the app runs. Every
     * quality list and every default pick below runs through it, which is what
     * keeps a 4K rung off the menu and out of Auto on a 720p phone.
     */
    private val deviceQualityCap: Int = context.deviceVideoHeightCap()

    // Device-held video playlists. Its state is process-wide, so a save taken
    // here shows up in the Library tab's own HomeViewModel without either of
    // them knowing about the other.
    private val localVideoPlaylistsRepository =
        com.ivor.ivormusic.data.LocalVideoPlaylistsRepository(context)

    // Playback session snapshots for resume-on-reopen, the video-mode
    // counterpart of PlayerViewModel's playbackSessionRepository. See
    // restoreVideoSession() / saveVideoPlaybackSession() below.
    private val videoPlaybackSessionRepository =
        com.ivor.ivormusic.data.VideoPlaybackSessionRepository(context)
    private var lastSessionSaveAt = 0L
    private var sessionPersistenceJob: kotlinx.coroutines.Job? = null

    // Player Instance
    private var _exoPlayer: ExoPlayer? = null
    val exoPlayer: ExoPlayer? get() = _exoPlayer

    /**
     * Smooth motion. Whether the current player was built with the effect
     * graph is fixed for its lifetime (see [FrameInterpolationEffect]), so it
     * is remembered here and compared with the setting when the player closes.
     */
    private val frameInterpolation =
        com.ivor.ivormusic.service.FrameInterpolationGovernor(context)

    /** Whether this GPU runs Smooth motion at all (GLES 3.2); fixed for the device. */
    private val frameInterpolationSupported by lazy {
        com.ivor.ivormusic.service.FrameInterpolationSupport.isSupported(context)
    }

    /**
     * Smooth motion as set and as this phone can run it: a setting carried
     * over from another phone (a restored backup) must not install the graph
     * where the engine cannot run.
     */
    private fun frameInterpolationWanted(): Boolean =
        frameInterpolationSupported && themePreferences.isFrameInterpolationEnabled()
    private var playerHasInterpolation = false
    private var graphRedrawJob: Job? = null

    /** Available and switched on in the player's settings panel: whether frames are drawn. */
    private fun frameInterpolationOn(): Boolean =
        frameInterpolationWanted() && themePreferences.isFrameInterpolationPlayerOn()

    /** Whether the player's settings panel offers the Smooth motion switch. */
    val smoothMotionAvailable: StateFlow<Boolean> = themePreferences.frameInterpolation
        .map { it && frameInterpolationSupported }
        .stateIn(viewModelScope, SharingStarted.Eagerly, frameInterpolationWanted())

    /** The player's Smooth motion switch, remembered across videos and launches. */
    val smoothMotionOn: StateFlow<Boolean> = themePreferences.frameInterpolationPlayerOn

    fun setSmoothMotionOn(on: Boolean) {
        themePreferences.setFrameInterpolationPlayerOn(on)
    }

    /** What Smooth motion is doing for the video on screen, for the player's settings panel. */
    val frameInterpolationStatus: StateFlow<com.ivor.ivormusic.service.FrameInterpolationStatus> =
        frameInterpolation.status

    /**
     * Video shaders. Like Smooth motion, the stage joins the effect graph when
     * the player is built and cannot be added to or taken from a running one,
     * so whether this player has it is remembered and compared with the
     * setting when the player closes. What it draws is [videoShaderControl],
     * read per frame.
     */
    private val videoShaderControl = com.ivor.ivormusic.service.VideoShaderControl()

    private fun videoShadersWanted(): Boolean = themePreferences.readVideoShaders().masterEnabled

    private val _playerHasVideoShaders = MutableStateFlow(false)

    /**
     * Whether the player on screen was built with the shader stage. False
     * while the setting is on means it was turned on under an open video, and
     * the panel says so rather than offering presets that would draw nothing.
     */
    val videoShadersInstalled: StateFlow<Boolean> = _playerHasVideoShaders.asStateFlow()

    private val _videoShaders = MutableStateFlow(themePreferences.readVideoShaders())
    val videoShaders: StateFlow<com.ivor.ivormusic.data.VideoShaderCustomization> =
        _videoShaders.asStateFlow()

    /**
     * Put [settings] on the picture without storing them: a slider mid-drag,
     * which is judged by watching and stored once, when the finger lifts.
     */
    fun previewVideoShaders(settings: com.ivor.ivormusic.data.VideoShaderCustomization) {
        if (settings == _videoShaders.value) return
        _videoShaders.value = settings
        videoShaderControl.settings = settings
        // A paused video draws nothing new, so the change would wait for Play.
        if (_playerHasVideoShaders.value) redrawPausedFrameThroughGraph()
    }

    fun setVideoShaders(settings: com.ivor.ivormusic.data.VideoShaderCustomization) {
        previewVideoShaders(settings)
        themePreferences.setVideoShaders(settings)
    }

    /** The player renders through Media3's effect graph, for either feature. */
    private fun playerHasEffectGraph(): Boolean =
        playerHasInterpolation || _playerHasVideoShaders.value

    // State
    private val _currentVideo = MutableStateFlow<VideoItem?>(null)
    val currentVideo: StateFlow<VideoItem?> = _currentVideo

    /**
     * True when ExoPlayer is reading a file on the device rather than YouTube -
     * a completed download, or a video from the device's own gallery.
     *
     * Both sources take exactly the same path from here on, which is the point:
     * everything that must not happen for a local file (a /next call, a history
     * write, a caption fetch, an HDR downgrade aimed at saving bandwidth that
     * is not being spent) is already gated on this one flag.
     */
    private val _isLocalPlayback = MutableStateFlow(false)
    val isLocalPlayback: StateFlow<Boolean> = _isLocalPlayback.asStateFlow()

    /**
     * A file this player can open directly, keyed by the id its [VideoItem]
     * carries.
     *
     * [label] is what the quality row shows before the container has been read.
     * A device file replaces it with the real resolution and dynamic range as
     * soon as the tracks arrive, since MediaStore's own dimensions can be
     * missing and say nothing about HDR either way.
     */
    private data class LocalPlaybackSource(
        val uri: Uri,
        val label: String,
        /** Device gallery files can report their own tracks; downloads cannot. */
        val allowsTrackSelection: Boolean = false,
        /**
         * Width over height, when MediaStore recorded both. Supplied for the
         * same reason the YouTube path derives it at parse time: the player
         * also learns it from onVideoSizeChanged, but only after the first
         * frame decodes, and the watch page would visibly snap out of 16:9 a
         * moment into a portrait recording.
         */
        val aspectRatio: Float? = null,
    )

    private var localSourcesById: Map<String, LocalPlaybackSource> = emptyMap()

    /**
     * Audio tracks the viewer can switch between, when there is more than one.
     *
     * Two sources feed it. A device file's tracks come from the container and
     * switch by track-selection override. A YouTube video's come from the
     * resolver ([youtubeAudioTracks]): each dub is a separate file, so
     * switching rebuilds the split source with that file as its audio half.
     * Empty for most YouTube videos, which have one soundtrack.
     */
    private val _audioTracks = MutableStateFlow<List<PlayerTrackOption>>(emptyList())
    val audioTracks: StateFlow<List<PlayerTrackOption>> = _audioTracks.asStateFlow()

    /** The current YouTube video's soundtracks, from the same resolution as its ladder. */
    private var youtubeAudioTracks: List<YouTubeAudioTrack> = emptyList()

    /**
     * The viewer's soundtrack for the current video, by YouTube's track id, or
     * null for the original. An id rather than a URL so it survives a
     * re-resolution that re-signs every URL, and a quality or HDR switch, all of
     * which rebuild the source through [loadQuality]. Every video opens on the
     * original: a dub is a per-video choice.
     */
    private var selectedAudioTrackId: String? = null

    /**
     * Subtitle tracks carried inside the media itself.
     *
     * Separate from [captionTracks], which are YouTube's timedtext files
     * fetched and drawn by Koda's own overlay. These are decoded by the player,
     * so they are selected through track selection and arrive as cues rather
     * than as a document that can be parsed up front.
     */
    private val _embeddedTextTracks = MutableStateFlow<List<PlayerTrackOption>>(emptyList())
    val embeddedTextTracks: StateFlow<List<PlayerTrackOption>> =
        _embeddedTextTracks.asStateFlow()

    /**
     * The cue currently on screen from an embedded subtitle track.
     *
     * The overlay renders this instead of stepping through [captionCues],
     * because an embedded track has no document to step through: the extractor
     * emits each cue when it is due and withdraws it when it is not.
     */
    private val _embeddedCueText = MutableStateFlow<String?>(null)
    val embeddedCueText: StateFlow<String?> = _embeddedCueText.asStateFlow()

    private val _isExpanded = MutableStateFlow(false)
    val isExpanded: StateFlow<Boolean> = _isExpanded

    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading

    private val _isBuffering = MutableStateFlow(false)
    val isBuffering: StateFlow<Boolean> = _isBuffering

    // Playback progress. Polled rather than pushed, because ExoPlayer has no
    // position callback - something has to tick - but it belongs here with the
    // rest of the player state rather than in a composable. The seek bar, the
    // chapter chip, the timed-comments overlay and the chapter list all read
    // it, and a loop living in one composable meant every other reader either
    // duplicated the poll or did without.
    private val _positionMs = MutableStateFlow(0L)
    val positionMs: StateFlow<Long> = _positionMs

    /**
     * True once the playhead is past the previous-button restart window.
     * Flips only at that boundary, so Picture-in-Picture does not republish
     * its actions on every progress tick.
     */
    private val _previousRestartsVideo = MutableStateFlow(false)
    val previousRestartsVideo: StateFlow<Boolean> = _previousRestartsVideo

    private val _durationMs = MutableStateFlow(0L)
    val durationMs: StateFlow<Long> = _durationMs

    private val _progress = MutableStateFlow(0f)
    val progress: StateFlow<Float> = _progress

    private val _bufferedProgress = MutableStateFlow(0f)
    val bufferedProgress: StateFlow<Float> = _bufferedProgress

    /**
     * The checkpoint a reopened video was resumed to, for the notice over the
     * player. Null whenever playback started where it was asked to.
     *
     * A resume happens without being asked for, so - like a SponsorBlock skip -
     * it needs a visible way back. Without one the only route to the start of a
     * video the viewer meant to rewatch is dragging the seek bar to zero, and
     * they have no way of knowing the jump was Koda's doing rather than a bug.
     */
    private val _resumedFromMs = MutableStateFlow<Long?>(null)
    val resumedFromMs: StateFlow<Long?> = _resumedFromMs.asStateFlow()

    private var progressJob: Job? = null

    /* ---------------- SponsorBlock ---------------- */


    private val _sponsorSegments = MutableStateFlow<List<SponsorSegment>>(emptyList())
    val sponsorSegments: StateFlow<List<SponsorSegment>> = _sponsorSegments.asStateFlow()

    /**
     * The segment currently under the playhead whose category is set to
     * Manual, so the chrome can offer a button. Null whenever the playhead is
     * outside every such segment.
     */
    private val _manualSegment = MutableStateFlow<SponsorSegment?>(null)
    val manualSegment: StateFlow<SponsorSegment?> = _manualSegment.asStateFlow()

    /** Whether segments are drawn on the seek bar, straight off preferences. */
    val sponsorShowOnSeekBar: StateFlow<Boolean> = themePreferences.sponsorBlockShowOnSeekBar

    /** The most recent automatic skip, for the undo chip. Cleared on a timer. */
    private val _skipNotice = MutableStateFlow<SponsorSkipNotice?>(null)
    val skipNotice: StateFlow<SponsorSkipNotice?> = _skipNotice.asStateFlow()

    /**
     * Segments the viewer has undone, or skipped manually, for this video.
     *
     * Keyed by the submission UUID rather than an index or a start time,
     * because a viewer who undoes a skip is left sitting inside the segment
     * and the very next poll would otherwise skip it again - and because they
     * can seek back into it later from anywhere.
     */
    private val ignoredSegmentIds = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()
    private var skipNoticeJob: Job? = null

    /** The network half of opening a video; what comes back lands here. */
    private val videoLoader = com.ivor.ivormusic.video.VideoLoader(
        repository = youtubeRepository,
        themePreferences = themePreferences,
        scope = viewModelScope,
        host = object : com.ivor.ivormusic.video.VideoLoadHost {
            override val currentVideoId get() = _currentVideo.value?.videoId
            override val isLive get() = _isLive.value

            override fun allowsHdr() = themePreferences.isPreferHdrEnabled() &&
                hasHdrDisplay(context) && !effectGraphBlocksHdr()

            override fun clearMedia() {
                _exoPlayer?.stop()
                _exoPlayer?.clearMediaItems()
            }

            override fun onStreamsResolved(
                video: VideoItem,
                result: VideoStreamResult,
                resume: com.ivor.ivormusic.video.VideoResume,
            ) = applyResolvedStreams(video, result, resume)

            override fun onStreamsFailed(error: Exception) {
                _playbackError.value = error
                _isLoading.value = false
            }

            override fun onSponsorSegments(segments: List<SponsorSegment>) {
                _sponsorSegments.value = segments
            }

            override fun onWatchNext(data: com.ivor.ivormusic.data.WatchNextData) =
                applyWatchNext(data)

            override fun onDislikeCount(text: String) {
                _dislikeCount.value = text
            }
        },
    )

    // A cold-process restore initially rebuilds only the visible player state.
    // Keeping the resume point here avoids preparing an ExoPlayer source (and
    // therefore buffering a video) before the user has asked playback to
    // resume. Nullable distinguishes a pending restore at 0 from no restore.
    private var deferredRestorePositionMs: Long? = null

    // Qualities and Related
    private val _availableQualities = MutableStateFlow<List<VideoQuality>>(emptyList())

    /** What the quality menu may offer right now: one entry per visible label. */
    val selectableQualities: StateFlow<List<VideoQuality>> =
        _availableQualities
            .map { localVideoQualityOptions(it).cappedAtHeight(deviceQualityCap) }
            .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val _currentQuality = MutableStateFlow<VideoQuality?>(null)
    val currentQuality: StateFlow<VideoQuality?> = _currentQuality

    /** The frame on screen, which on Auto says which rendition is playing. */
    private val _frameSize = MutableStateFlow(0 to 0)

    /** What Auto has settled on for now, e.g. "720p"; null on a fixed quality. */
    val autoPlayingLabel: StateFlow<String?> =
        combine(_currentQuality, _frameSize) { quality, (width, height) ->
            quality?.renditions?.firstOrNull { it.width == width && it.height == height }?.label
        }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val notInterestedRepository =
        com.ivor.ivormusic.data.NotInterestedRepository(context)

    /**
     * The playlist being watched through, or null when this is a one-off video.
     *
     * See [com.ivor.ivormusic.data.VideoQueue]. Set only by [playQueue]; every
     * other entry point into playback clears it, because leaving the playlist
     * is exactly what tapping a related video or a search result means.
     */
    private val _queue = MutableStateFlow<com.ivor.ivormusic.data.VideoQueue?>(null)
    val queue: StateFlow<com.ivor.ivormusic.data.VideoQueue?> = _queue.asStateFlow()

    private val _relatedVideos = MutableStateFlow<List<VideoItem>>(emptyList())

    /**
     * Up Next, minus what the user asked not to see. Derived rather than
     * written through, so a "not interested" tap removes the row on the next
     * frame and Undo restores it in place - see HomeViewModel.trendingVideos.
     */
    val relatedVideos: StateFlow<List<VideoItem>> =
        combine(
            _relatedVideos,
            notInterestedRepository.hiddenVideos,
            notInterestedRepository.blockedChannels
        ) { videos, _, _ -> notInterestedRepository.filter(videos) }
            .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** Local hide plus best-effort account propagation - see NotInterestedActions. */
    private val notInterestedActions =
        com.ivor.ivormusic.data.NotInterestedActions(notInterestedRepository, youtubeRepository)

    /**
     * Re-read the playing video's account state when the profile changes.
     *
     * Like, dislike, subscribe and the comment list are all the *account's*
     * view of this video, so after a switch they describe somebody else.
     * Playback itself is left running - the stream is already resolved, and
     * stopping it because the user checked another account would be a bad
     * trade - but everything account-shaped around it is refetched.
     *
     * Related videos come back with the engagement refetch, since both are
     * parsed from the same watch-next response.
     */
    private fun observeProfileSwitches() {
        viewModelScope.launch {
            com.ivor.ivormusic.data.ProfileManager(context)
                .activeProfileId
                .drop(1)
                .distinctUntilChanged()
                .collect {
                    youtubeRepository.clearSessionScopedInstanceCaches()
                    _engagement.value = null
                    // Cleared, so the next time comments come into view they
                    // load as the new account.
                    commentThread.clear()
                    val playing = _currentVideo.value ?: return@collect
                    val refreshed = runCatching {
                        youtubeRepository.getWatchNextData(playing.videoId, playing)
                    }.getOrNull() ?: return@collect
                    // The user can have moved on while this was in flight.
                    if (_currentVideo.value?.videoId != playing.videoId) return@collect
                    _engagement.value = refreshed.engagement
                    if (refreshed.relatedVideos.isNotEmpty()) {
                        _relatedVideos.value = refreshed.relatedVideos
                    }
                }
        }
    }

    /** Hide one video from every recommendation feed. */
    fun markNotInterested(video: VideoItem) =
        notInterestedActions.hideVideo(video, viewModelScope)

    /** Stop recommending anything from this video's channel. */
    fun blockChannelFor(video: VideoItem) =
        notInterestedActions.blockChannel(video, viewModelScope)

    // Chapter markers for the current video (empty when the video has none)
    private val _chapters = MutableStateFlow<List<com.ivor.ivormusic.data.VideoChapter>>(emptyList())
    val chapters: StateFlow<List<com.ivor.ivormusic.data.VideoChapter>> = _chapters.asStateFlow()

    // YouTube storyboard sprite harvested during stream extraction, or a local
    // URI whose frames can be decoded directly for downloaded playback. Null
    // for live streams and videos that do not expose either source.
    private val _seekPreview = MutableStateFlow<VideoSeekPreview?>(null)
    val seekPreview: StateFlow<VideoSeekPreview?> = _seekPreview.asStateFlow()

    // Caption/subtitle tracks (loaded lazily when the user opens the CC menu)
    private val _captionTracks = MutableStateFlow<List<CaptionTrack>>(emptyList())
    val captionTracks: StateFlow<List<CaptionTrack>> = _captionTracks.asStateFlow()

    // Currently displayed caption track, or null when captions are off
    private val _selectedCaption = MutableStateFlow<CaptionTrack?>(null)
    val selectedCaption: StateFlow<CaptionTrack?> = _selectedCaption.asStateFlow()

    private val _isCaptionsLoading = MutableStateFlow(false)
    val isCaptionsLoading: StateFlow<Boolean> = _isCaptionsLoading.asStateFlow()

    private var captionsLoadedForVideoId: String? = null

    private val downloadedCaptions = com.ivor.ivormusic.data.DownloadedCaptionStore(context)

    /**
     * Whether a locally played id is one of Koda's own downloads rather than a
     * device file or a file opened from outside: those carry a prefix, a
     * download keeps the YouTube id it was saved under.
     */
    private fun isDownloadedVideoId(videoId: String): Boolean =
        !videoId.startsWith(LocalVideo.ID_PREFIX) && !videoId.startsWith("external:")

    // Cues of the selected track, rendered by the player overlay. Captions are
    // deliberately kept out of the media source - see [setCaptionTrack].
    private val _captionCues = MutableStateFlow<List<VttCue>>(emptyList())
    val captionCues: StateFlow<List<VttCue>> = _captionCues.asStateFlow()

    val captionTextSize: StateFlow<Float> = themePreferences.captionTextSize
    val captionTextColor: StateFlow<CaptionTextColor> = themePreferences.captionTextColor
    val captionBackground: StateFlow<CaptionBackground> = themePreferences.captionBackground
    val captionsEnabled: StateFlow<Boolean> = themePreferences.captionsEnabled

    private var captionCuesJob: Job? = null

    private val captionTranslation = com.ivor.ivormusic.video.CaptionTranslation(youtubeRepository)
    private val _captionTranslationState = MutableStateFlow(CaptionTranslationState.IDLE)
    val captionTranslationState: StateFlow<CaptionTranslationState> = _captionTranslationState.asStateFlow()

    /** The language captions were last auto-translated into, on any video. */
    val lastCaptionTranslationLanguage: String?
        get() = themePreferences.getCaptionTranslationLanguage()

    fun setCaptionTextSize(size: Float) = themePreferences.setCaptionTextSize(size)

    fun setCaptionTextColor(color: CaptionTextColor) = themePreferences.setCaptionTextColor(color)

    fun setCaptionBackground(background: CaptionBackground) =
        themePreferences.setCaptionBackground(background)

    // ---------------- Picture-in-Picture ----------------

    // Width/height of the video being played, so the PiP window and the watch
    // page's video box both take the shape of the video instead of a hardcoded
    // 16:9 that letterboxes everything else.
    //
    // Seeded from the stream dimensions when the quality list arrives and
    // refined by onVideoSizeChanged once a frame has decoded, so it is usually
    // known before the box is laid out. Null only for a source that declared no
    // dimensions, where consumers fall back to 16:9.
    private val _videoAspectRatio = MutableStateFlow<Float?>(null)
    val videoAspectRatio: StateFlow<Float?> = _videoAspectRatio.asStateFlow()

    // Where the video surface sits on screen, in window coordinates. Handed to
    // PictureInPictureParams as the source rect hint so the system animates the
    // PiP window out of the video itself; without it the transition scales down
    // the entire activity window, app chrome and all.
    private val _videoSurfaceBounds = MutableStateFlow<android.graphics.Rect?>(null)
    val videoSurfaceBounds: StateFlow<android.graphics.Rect?> = _videoSurfaceBounds.asStateFlow()

    // Kept separate from the expanded/fullscreen surface bounds. Reusing one
    // rectangle across both layouts briefly leaves the expanded window bounds
    // attached to a collapsed player, which lets Android snapshot the whole UI
    // when Home is pressed during that hand-off.
    private val _miniVideoSurfaceBounds = MutableStateFlow<android.graphics.Rect?>(null)
    val miniVideoSurfaceBounds: StateFlow<android.graphics.Rect?> =
        _miniVideoSurfaceBounds.asStateFlow()

    /**
     * A video was opened with nothing on screen to open it from, and the
     * overlay has not shown it arriving yet. Told apart here because the
     * overlay is also composed afresh, already open, after PiP and a restart
     * of the activity, where the video has not just been opened.
     */
    internal var entrancePending = false

    /**
     * Where the collapsed card was last left, or null while it has not been
     * moved. Here rather than in the overlay, which leaves the composition in
     * PiP and whenever the player closes. Snapshot state and not a flow: the
     * card's drag offset is rewritten in the same step as this, and a flow
     * arriving a frame later drew the card in the wrong place for that frame.
     */
    internal var miniCardSeat by androidx.compose.runtime.mutableStateOf<MiniCardSeat?>(null)

    fun setVideoSurfaceBounds(bounds: android.graphics.Rect?) {
        _videoSurfaceBounds.value = bounds
    }

    fun setMiniVideoSurfaceBounds(bounds: android.graphics.Rect?) {
        _miniVideoSurfaceBounds.value = bounds
    }

    // True while the app is in system Picture-in-Picture. Set by the
    // composition so the STATE_ENDED auto-play can stand down: advancing
    // to the next video while in PiP means the user returns to a video
    // they did not put there.
    private var _isInPipMode = false

    fun setInPipMode(inPip: Boolean) {
        _isInPipMode = inPip
        // The countdown is not drawn in PiP. A playlist goes on at once and a
        // related video does not start there at all, as if it had ended in PiP.
        if (inPip && _ending.value?.countdown != null) {
            if (_queue.value?.hasNext == true) playUpNext() else cancelUpNext()
        }
    }

    // End-of-video behavior sticks across videos and app restarts. Autoplay is
    // the master gate: when it is off, a stored repeat flag is ignored and
    // normalized away during init so the UI and ExoPlayer cannot disagree.
    private val _isAutoplayEnabled =
        MutableStateFlow(themePreferences.isVideoAutoplayEnabled())
    val isAutoplayEnabled: StateFlow<Boolean> = _isAutoplayEnabled.asStateFlow()

    private val _ending = MutableStateFlow<VideoEnding?>(null)

    /** Set while a finished video is on screen; null as soon as anything plays or moves. */
    val ending: StateFlow<VideoEnding?> = _ending.asStateFlow()

    private var countdownJob: kotlinx.coroutines.Job? = null

    private fun startCountdown() {
        // Longer for someone whose accessibility settings ask for more time.
        val lengthMs = if (android.os.Build.VERSION.SDK_INT >= 29) {
            (context.getSystemService(Context.ACCESSIBILITY_SERVICE) as android.view.accessibility.AccessibilityManager)
                .getRecommendedTimeoutMillis(
                    VideoEnding.COUNTDOWN_MS.toInt(),
                    android.view.accessibility.AccessibilityManager.FLAG_CONTENT_CONTROLS or
                        android.view.accessibility.AccessibilityManager.FLAG_CONTENT_TEXT
                ).toLong()
                // "Until dismissed" arrives as a very large number.
                .coerceIn(VideoEnding.COUNTDOWN_MS, 120_000L)
        } else {
            VideoEnding.COUNTDOWN_MS
        }
        _ending.value = VideoEnding(
            VideoEnding.Countdown(SystemClock.elapsedRealtime() + lengthMs, lengthMs)
        )
        countdownJob?.cancel()
        countdownJob = viewModelScope.launch {
            delay(lengthMs)
            // Starting a video clears the ending, which cancels this job.
            countdownJob = null
            playUpNext()
        }
    }

    /** Stop the countdown and leave the finished video up. False when none was running. */
    private fun stopCountdown(): Boolean {
        countdownJob?.cancel()
        countdownJob = null
        if (_ending.value?.countdown == null) return false
        _ending.value = VideoEnding()
        return true
    }

    private fun clearEnding() {
        countdownJob?.cancel()
        countdownJob = null
        _ending.value = null
    }

    /** Cancel on the countdown: the next video does not start by itself. */
    fun cancelUpNext() {
        if (!stopCountdown()) return
        _exoPlayer?.pause()
        CacheManager.setVideoPlaybackActive(VIDEO_CACHE_OWNER, false)
    }

    /** Put the finished screen away and show the video's last frame. */
    fun dismissEnding() {
        if (_ending.value?.countdown == null) clearEnding()
    }

    /**
     * What follows a finished video: the queue's next, or else the first
     * related one. The filtered list: autoplaying something the viewer marked
     * not interested is worse than stopping. Neither opens or collapses the
     * player.
     */
    fun playUpNext() {
        if (_exoPlayer == null) return
        val active = _queue.value
        if (active?.hasNext == true) {
            playQueueIndex(active.index + 1, expand = _isExpanded.value)
            return
        }
        relatedVideos.value.firstOrNull()?.let { playVideo(it, expand = _isExpanded.value) }
    }

    private val _isLooping = MutableStateFlow(
        _isAutoplayEnabled.value && themePreferences.isVideoRepeatEnabled()
    )
    val isLooping: StateFlow<Boolean> = _isLooping.asStateFlow()

    // Sleep timer: a wall-clock deadline, or stop at the end of this video.
    // In-memory like the rest of this ViewModel's playback state (unlike
    // music's, which survives process death inside MusicService): closing the
    // player cancels it, and an explicit close means done with the video.
    private val _sleepTimerEndsAt = MutableStateFlow<Long?>(null)
    val sleepTimerEndsAt: StateFlow<Long?> = _sleepTimerEndsAt.asStateFlow()

    private val _sleepTimerEndOfVideo = MutableStateFlow(false)
    val sleepTimerEndOfVideo: StateFlow<Boolean> = _sleepTimerEndOfVideo.asStateFlow()

    private var sleepTimerJob: kotlinx.coroutines.Job? = null

    /** Arm a duration timer; expiry pauses playback and leaves the player open. */
    fun startSleepTimer(minutes: Int) {
        if (minutes <= 0) {
            startSleepTimerEndOfVideo()
            return
        }
        sleepTimerJob?.cancel()
        _sleepTimerEndOfVideo.value = false
        val endsAt = System.currentTimeMillis() + minutes * 60_000L
        _sleepTimerEndsAt.value = endsAt
        sleepTimerJob = viewModelScope.launch {
            val remaining = endsAt - System.currentTimeMillis()
            if (remaining > 0) kotlinx.coroutines.delay(remaining)
            _sleepTimerEndsAt.value = null
            _exoPlayer?.pause()
        }
    }

    /** Stop when the playing video finishes instead of autoplaying on. */
    fun startSleepTimerEndOfVideo() {
        sleepTimerJob?.cancel()
        sleepTimerJob = null
        _sleepTimerEndsAt.value = null
        _sleepTimerEndOfVideo.value = true
    }

    fun cancelSleepTimer() {
        sleepTimerJob?.cancel()
        sleepTimerJob = null
        _sleepTimerEndsAt.value = null
        _sleepTimerEndOfVideo.value = false
    }

    private val _playbackSpeed = MutableStateFlow(themePreferences.getVideoPlaybackSpeed())
    val playbackSpeed: StateFlow<Float> = _playbackSpeed.asStateFlow()

    private val watchTracker = com.ivor.ivormusic.data.VideoWatchTracker(context, viewModelScope, youtubeRepository)
    private var watchProfileId = com.ivor.ivormusic.data.ProfileManager.activeProfileId(context)

    // Track quality change listener to prevent leaks
    private var qualityChangeListener: Player.Listener? = null

    // Error state
    private val _playbackError = MutableStateFlow<Throwable?>(null)
    val playbackError: StateFlow<Throwable?> = _playbackError.asStateFlow()

    /** What happens when a video breaks; the error overlay reads it directly. */
    val recovery = com.ivor.ivormusic.video.VideoRecovery(
        context = context,
        repository = youtubeRepository,
        scope = viewModelScope,
        playbackError = _playbackError,
        host = object : com.ivor.ivormusic.video.VideoRecoveryHost {
            override val currentVideo get() = _currentVideo.value
            override val queue get() = _queue.value
            override val isLocalPlayback get() = _isLocalPlayback.value
            override val hasPlayer get() = _exoPlayer != null
            override val hasPlayableBytes
                get() = (_exoPlayer?.currentPosition ?: 0L) > 0L ||
                    (_exoPlayer?.bufferedPosition ?: 0L) > 0L

            override fun sdrFallback(): VideoQuality? {
                val failed = _currentQuality.value?.takeIf { it.isHdr } ?: return null
                return bestSdrFallback(localVideoQualityOptions(_availableQualities.value), failed)
            }

            override fun fallBackToSdr(quality: VideoQuality) {
                hdrQualityToRestoreAfterMini = null
                reloadPreservingPosition(quality)
            }

            override fun rePrepare() {
                _exoPlayer?.prepare()
            }

            override fun pause() {
                _exoPlayer?.pause()
            }

            override fun setLoading(loading: Boolean) {
                _isLoading.value = loading
            }

            override fun clearBuffering() {
                _isBuffering.value = false
            }

            override fun playQueueEntry(index: Int) {
                // In a friend's room nobody skips ahead of the others: it waits for the next one.
                if (!noteUnplayable()) playQueueIndex(index)
            }

            override fun restart(video: VideoItem) = startVideo(video, forceRestart = true)

            override suspend fun reresolveAndReload(video: VideoItem) =
                this@VideoPlayerViewModel.reresolveAndReload(video)
        },
    )

    init {
        // The Video shaders page writes through its own ThemePreferences, with
        // a video possibly still open in the mini player. Only what is drawn
        // follows it here: the stage itself waits for the next player, since
        // releasing this one would pull it out from under the media session
        // and the views that hold it.
        videoShaderControl.settings = _videoShaders.value
        viewModelScope.launch {
            themePreferences.videoShaders.collect { previewVideoShaders(it) }
        }
        // The system's previous/next buttons appear and disappear with the
        // queue, which the ExoPlayer never sees.
        viewModelScope.launch {
            combine(_queue, relatedVideos) { _, _ -> Unit }.collect {
                com.ivor.ivormusic.service.VideoPlaybackService.publishQueueCommands()
            }
        }
        // The skip distance is a setting. The notification's seek buttons use
        // the player's increment, so a change has to land on the player that
        // is already built, not only on the next one.
        viewModelScope.launch {
            themePreferences.videoGestures
                .map { it.skipSeconds }
                .distinctUntilChanged()
                .collect { seconds ->
                    val step = seconds
                        .takeIf { it in com.ivor.ivormusic.data.VideoGestureCustomization.SKIP_SECONDS }
                        ?.times(1000L)
                        ?: SEEK_STEP_MS
                    applySeekIncrement(step)
                }
        }
    }

    // Video rendering is suspended while the app is not visible - see onEnterBackground()
    private var isVideoSuspended = false

    private var hdrQualityToRestoreAfterMini: VideoQuality? = null

    // ---------------- Engagement (likes / subscribe / comments) ----------------

    private val _dislikeCount = MutableStateFlow<String?>(null)
    val dislikeCount: StateFlow<String?> = _dislikeCount.asStateFlow()

    private val _engagement = MutableStateFlow<VideoEngagement?>(null)
    val engagement: StateFlow<VideoEngagement?> = _engagement.asStateFlow()

    private val _isLoggedIn = MutableStateFlow(youtubeRepository.isLoggedIn())
    val isLoggedIn: StateFlow<Boolean> = _isLoggedIn.asStateFlow()

    private val subscriptionActions =
        SubscriptionActions(context, youtubeRepository)

    /**
     * Whether the current video's channel is followed at all - by the signed-in
     * account or on this device. The subscribe button binds to this rather than
     * to `engagement.isSubscribed`, which only ever knows about the account and
     * so read "Subscribe" for a channel the user had followed locally.
     */
    val isSubscribedToChannel: StateFlow<Boolean> =
        combine(_engagement, subscriptionActions.subscriptions) { engagement, localSubs ->
            val channelId = engagement?.channelId
            engagement?.isSubscribed == true ||
                (channelId != null && localSubs.any { it.channelId == channelId })
        }.stateIn(viewModelScope, SharingStarted.Eagerly, false)

    /** True when the subscribe button has to send the user to sign in first. */
    fun subscribeNeedsLogin(): Boolean = subscriptionActions.subscribeNeedsLogin()

    private val bellActions = ChannelBellActions(context, youtubeRepository)

    private val _bellWrites = MutableStateFlow<Set<String>>(emptySet())

    /** Channels whose bell write is in flight; their bell is disabled until it lands. */
    val bellWrites: StateFlow<Set<String>> = _bellWrites.asStateFlow()

    /**
     * Move [channelId]'s account bell to [level] (see [ChannelBellActions]).
     * Optimistic, with the old level put back when the write does not land.
     */
    fun setChannelBell(channelId: String, level: BellLevel, channelName: String) {
        val current = _engagement.value ?: return
        val bell = current.bells[channelId] ?: return
        if (channelId in _bellWrites.value) return
        _bellWrites.value = _bellWrites.value + channelId
        _engagement.value = current.copy(bells = current.bells + (channelId to bell.withLevel(level)))
        viewModelScope.launch {
            try {
                val landed = bellActions.change(bell, level, channelName)
                val now = _engagement.value
                if (now?.videoId == current.videoId) {
                    _engagement.value = now.copy(bells = now.bells + (channelId to (landed ?: bell)))
                }
            } finally {
                _bellWrites.value = _bellWrites.value - channelId
            }
        }
    }

    // ---------------- Live broadcast ----------------

    /**
     * Whether the current video is a live broadcast. Resolved in Phase 1 from
     * the quality list: a live stream only ever produces a single adaptive HLS
     * entry (see parseDirectVideoQualities), so the
     * flag rides along with the streams instead of costing a separate call.
     */
    private val _isLive = MutableStateFlow(false)
    val isLive: StateFlow<Boolean> = _isLive.asStateFlow()

    // Down here and not in the first init block: that one runs before _isLive exists.
    init {
        // Followed rather than set at load: the switch works on the video
        // playing, and a video can turn out to be live after it has started.
        viewModelScope.launch {
            combine(themePreferences.videoGestures, _isLive, _currentVideo) { _, _, _ -> skipsSilence() }
                .distinctUntilChanged()
                .collect { _exoPlayer?.skipSilenceEnabled = it }
        }
    }

    /**
     * How far behind the newest media in the window the player deliberately
     * sits, straight off the timeline the source published.
     *
     * A live HLS player is never *at* the end of its playlist. With no
     * `EXT-X-START` and no `HOLD-BACK` in the manifest - which is what YouTube
     * sends - Media3 targets `3 x targetDuration` back from the end [verified
     * September 2026 against 1.11's HlsMediaSource.getTargetLiveOffsetUs], so
     * with YouTube's ~5s segments the live edge is 15-16s short of the window
     * end. [scar] The behind-live readout measured from the window end and
     * called anything past a flat 10s "behind", so a stream sitting exactly
     * where the manifest asks it to sit reported a permanent -0:15 and the
     * chip never said LIVE. Measuring against this instead makes the number
     * mean what a viewer reads it as: how far *they* have scrubbed back.
     *
     * Zero when the timeline is not live or has not arrived, which reduces the
     * arithmetic to the old window-end measurement rather than inventing one.
     */
    private val _liveTargetOffsetMs = MutableStateFlow(0L)
    val liveTargetOffsetMs: StateFlow<Long> = _liveTargetOffsetMs.asStateFlow()

    /** Reused across timeline callbacks; only ever touched on the app thread. */
    private val liveTimelineWindow = Timeline.Window()

    /**
     * Whether the source frame is portrait. Set in Phase 1 off the stream
     * dimensions so the vertical live layout can be composed before the first
     * frame exists, then confirmed by the player's own video size once it does
     * (the NewPipe fallback path can resolve a live manifest without ever
     * listing a dimensioned format).
     *
     * Together with [isLive] this is what selects the full-bleed vertical
     * player: a vertical live stream is an ordinary broadcast with a 9:16
     * encode, so orientation is the only thing distinguishing it.
     */
    private val _isPortraitVideo = MutableStateFlow(false)
    val isPortraitVideo: StateFlow<Boolean> = _isPortraitVideo.asStateFlow()

    /** The open broadcast's viewer count and chat; the screens read it directly. */
    val liveSession = com.ivor.ivormusic.video.LiveSession(
        repository = youtubeRepository,
        scope = viewModelScope,
        signedIn = _isLoggedIn,
        isLive = _isLive,
        currentVideoId = { _currentVideo.value?.videoId },
    )

    /** The open video's comment thread; the comments sheet reads it directly. */
    val commentThread = com.ivor.ivormusic.video.CommentThreadController(
        repository = youtubeRepository,
        scope = viewModelScope,
        viaBrowse = false,
        signedIn = _isLoggedIn,
    )

    /** Comments that mention a playback time, for the timed comments over the video. */
    val timedComments: StateFlow<List<TimedComment>> = commentThread.comments
        .map(::timedCommentsOf)
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    // ---------------- Save to playlist (Watch Later) ----------------

    // The account's own; the device's are merged in by [videoPlaylists] below.
    private val _videoPlaylists = MutableStateFlow<List<com.ivor.ivormusic.data.VideoPlaylist>>(emptyList())

    /**
     * Everything the save sheet can save into, device playlists first. Mirrors
     * `HomeViewModel.videoPlaylists`, because the sheet is opened from both and
     * must offer the same targets either way.
     */
    val videoPlaylists: StateFlow<List<com.ivor.ivormusic.data.VideoPlaylist>> = combine(
        localVideoPlaylistsRepository.playlists,
        _videoPlaylists
    ) { local, account ->
        local.map { it.toVideoPlaylist() } + account
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _isVideoPlaylistsLoading = MutableStateFlow(false)
    val isVideoPlaylistsLoading: StateFlow<Boolean> = _isVideoPlaylistsLoading.asStateFlow()

    /**
     * The device's playlists with their videos attached, for marking the ones a
     * video is already in. Mirrors `HomeViewModel.localVideoPlaylists`; see
     * there for why the account's are not covered.
     */
    val localVideoPlaylists: StateFlow<List<com.ivor.ivormusic.data.LocalVideoPlaylist>> =
        localVideoPlaylistsRepository.playlists

    /**
     * Stream data source factory: CacheDataSource keeps bytes already fetched
     * for VOD seeking/replay, while ChunkedStreamDataSource supplies cache
     * misses as bounded googlevideo ranges (open-ended requests are paced to
     * the media bitrate) with the User-Agent matching the URL's issuing client.
     *
     * Declared before [init] on purpose: the ExoPlayer built there installs it
     * as the player-wide MediaSource factory, so a lazy declared further down
     * the class would still be an uninitialised delegate at that point.
     */
    private val streamDataSourceFactory = run {
        // MusicService used to be the cache's only initializer. Video owns a
        // separate player and can run without that service, so it must make the
        // shared process cache available before constructing its data source.
        CacheManager.createVideoPlaybackDataSourceFactory(context)
    }

    // --- Watching together (cloud/CloudRoom.kt) ---

    /** This player in a room with friends; see [VideoRoomPlayback]. */
    private val roomPlayback = VideoRoomPlayback(object : VideoRoomPlayback.Host {
        override val player get() = _exoPlayer
        override val current get() = _currentVideo
        override val queue get() = _queue
        override val isLive get() = _isLive.value
        override val isLoading get() = _isLoading.value
        override val hasFailed get() = _playbackError.value != null
        override fun start(video: VideoItem, positionMs: Long, playing: Boolean) {
            leaveLocalPlayback()
            _queue.value = null
            lastQueueRemoval = null
            recovery.onQueueMoved()
            startVideo(
                video,
                forceRestart = true,
                resumePositionMs = positionMs.coerceAtLeast(0L),
                resumePaused = !playing,
                // The first one opens the player; the next ones change what is in it.
                expand = _currentVideo.value == null || _isExpanded.value,
            )
        }
        override fun seekExactly(positionMs: Long) {
            _exoPlayer?.let { seekPlayerTo(it, positionMs.coerceAtLeast(0L), precise = true) }
        }
        override fun skip(forward: Boolean) = if (forward) playNextOrRelated(_isExpanded.value) else playPreviousOrRestart()
        override fun enqueue(video: VideoItem, playNext: Boolean) = enqueueVideo(video, playNext)
        override fun moveRow(from: Int, to: Int) = moveQueueItem(from, to)
        override fun removeRow(at: Int) = removeQueueItem(at)
        override fun roomChanged(role: CloudRoom.Role) {
            val inRoom = role != CloudRoom.Role.NONE
            val speed = if (inRoom) 1f else themePreferences.getVideoPlaybackSpeed()
            _playbackSpeed.value = speed
            _exoPlayer?.setPlaybackSpeed(speed)
            _exoPlayer?.skipSilenceEnabled = skipsSilence()
            _exoPlayer?.repeatMode =
                if (_isLooping.value && role != CloudRoom.Role.MEMBER) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
        }
    })

    /** In a friend's room, what a button asks goes to the host; true when the room took it. */
    private fun roomTakes(ask: CloudRoom.Ask): Boolean = CloudRoom.takes(ask, video = true)

    /** Opening [videos] while following a room asks the host for it, or offers to leave first. */
    private fun roomTakesVideos(videos: List<VideoItem>, go: () -> Unit): Boolean {
        val first = videos.firstOrNull() ?: return false
        val shareable = !first.isLive && !LocalVideo.isDeviceVideoId(first.videoId) && !first.videoId.startsWith("external:")
        val items = if (shareable) videos.take(20).filter { !it.isLive }.map { it.toSendItem() } else emptyList()
        return roomTakes(CloudRoom.Ask.PlayThis(items, first.title, go))
    }

    /** This video won't play here while a room does; true when it is a room's. */
    private fun noteUnplayable(): Boolean =
        _currentVideo.value?.let { CloudRoom.couldNotPlay(roomPlayback, it.videoId) } == true

    init {
        CloudRoom.attach(roomPlayback)
        viewModelScope.launch {
            combine(_currentVideo, _queue, _isLoading) { _, _, _ -> Unit }.collect {
                CloudRoom.playerChanged(roomPlayback)
            }
        }
        viewModelScope.launch {
            _playbackError.collect { if (it != null) noteUnplayable() }
        }
        observeProfileSwitches()
        // Live status is declared above this init. Next on the notification
        // withdraws when a broadcast has nowhere to go, so it has to republish
        // when the stream turns out to be live.
        viewModelScope.launch {
            _isLive.collect {
                com.ivor.ivormusic.service.VideoPlaybackService.publishQueueCommands()
            }
        }

        viewModelScope.launch {
            themePreferences.preferHdr.drop(1).distinctUntilChanged().collect { enabled ->
                val current = _currentQuality.value ?: return@collect
                val video = _currentVideo.value ?: return@collect
                if (_isLocalPlayback.value || _isLive.value) return@collect
                if (!enabled && current.isHdr) {
                    val fallback = bestSdrFallback(localVideoQualityOptions(_availableQualities.value), current)
                    if (fallback != null) reloadPreservingPosition(fallback)
                } else if (enabled && !current.isHdr) {
                    val streamResult = videoLoader.resolveStreams(video.videoId)
                    if (_currentVideo.value?.videoId != video.videoId) return@collect
                    _availableQualities.value = streamResult.autoQualities + streamResult.qualities
                    applyYouTubeAudioTracks(streamResult.audioTracks)
                }
            }
        }

        if (!_isAutoplayEnabled.value && themePreferences.isVideoRepeatEnabled()) {
            themePreferences.setVideoRepeatEnabled(false)
        }

        // The codec/player stack is built lazily by ensureLocalPlayer, only
        // when a video is restored or explicitly opened.
        restoreVideoSession()
    }

    private fun ensureLocalPlayer(): ExoPlayer {
        // Restarted here rather than only at construction. [scar] closePlayer()
        // cancels the poll and deliberately keeps the player, so the reuse path
        // below handed back a live player with a dead poll: every video after
        // the first played with a frozen seek bar, no 15s session checkpoint
        // and no SponsorBlock skips, while the video itself ran normally.
        // startProgressUpdates() replaces any run already going, and its loop
        // reads _exoPlayer per tick, so calling it before the build below is
        // safe.
        startProgressUpdates()
        _exoPlayer?.let { return it }

        // The sample queue this sizes IS the app's RAM cache for video: the
        // seek bar's pale segment is exactly `player.bufferedPosition`, so what
        // a scrub lands in - and whether it stalls - is decided here rather
        // than by the disk cache, which only backs the misses.
        //
        // [scar] The previous values made seeking stall by construction. A seek
        // that leaves the buffer counts as a rebuffer, so the 2.5s resume
        // threshold held the first frame back for 2.5s of queued media even
        // when every byte was already in RAM; and a 15s back buffer discarded
        // history well inside the range people scrub back into. Decoded
        // surfaces and codecs still consume memory outside this allocator, so
        // the ceiling stays bounded rather than unbounded.
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                30_000,   // resume loading once the queue drops below this
                120_000,  // forward runway; the byte ceiling below usually binds first
                1_000,    // buffer before first frame
                800       // buffer before resuming after a seek or a rebuffer
            )
            // Shared by the split video and audio sources of an adaptive pair,
            // and by the back buffer below, so it is the real ceiling on how
            // much of a scrub can be served without touching storage.
            .setTargetBufferBytes(96 * 1024 * 1024)
            // Backwards is the common scrub direction; 15s was inside the
            // distance a single drag routinely covers.
            .setBackBuffer(45_000, true)
            .setPrioritizeTimeOverSizeThresholds(false)
            .build()

        // Initialize ExoPlayer.
        // WAKE_MODE_NETWORK holds CPU + WiFi locks while playing: without it,
        // locking the screen lets the device sleep, the network stalls, the
        // buffer drains and playback dies in a stuck-buffering state.
        // Audio focus + becoming-noisy mirror MusicService, so video playback
        // pauses the music player (and vice versa) instead of playing over it.
        // Every media source this player builds must fetch through
        // ChunkedStreamDataSource. loadQuality() passes it explicitly for the
        // progressive/merged paths, but the DASH branch hands the player a bare
        // MediaItem, which would otherwise be served by Media3's stock
        // DefaultDataSource - no per-URL User-Agent, so googlevideo answers 403
        // and the video dead-ends on "Source error". Setting it here covers the
        // manifest, its segments, and any future setMediaItem call.
        return ExoPlayer.Builder(context)
            .setRenderersFactory(com.ivor.ivormusic.service.videoRenderersFactory(context))
            .setMediaSourceFactory(DefaultMediaSourceFactory(streamDataSourceFactory))
            .setLoadControl(loadControl)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .setAudioAttributes(AudioAttributes.DEFAULT, true)
            .setHandleAudioBecomingNoisy(true)
            // The skip setting, matching the on-screen buttons and double-tap.
            // These are what the media notification's seek buttons move by, so
            // they must agree with the in-app gesture rather than with
            // Media3's 5s/15s defaults.
            .setSeekBackIncrementMs(com.ivor.ivormusic.data.ThemePreferences.videoSeekStepMs(context))
            .setSeekForwardIncrementMs(com.ivor.ivormusic.data.ThemePreferences.videoSeekStepMs(context))
            .build().apply {
            playWhenReady = true
            // Repeat is persisted, so a fresh player must adopt the stored
            // mode: otherwise the toolbar shows the repeat icon while the
            // player silently auto-plays the next video instead of looping.
            repeatMode = if (_isLooping.value) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
            attachPlaybackListener(this)
        }.also { player ->
            _exoPlayer = player
            // Speed is persisted the same way as repeat: without this a
            // process restart rebuilds the player at 1x while the sheet
            // still shows the remembered rate.
            player.setPlaybackSpeed(_playbackSpeed.value)
            player.skipSilenceEnabled = skipsSilence()
            installVideoEffects(player)
        }
    }

    /**
     * Before the first prepare or never: the video renderer decides on its
     * first enable whether it renders through the effect graph, and does not
     * revisit it. Everything after this is the per-frame gate the progress
     * poll sets.
     */
    private fun installVideoEffects(player: ExoPlayer) {
        playerHasInterpolation = frameInterpolationWanted()
        val shaders = themePreferences.readVideoShaders()
        _playerHasVideoShaders.value = shaders.masterEnabled
        // The look first, on decoded frames: Smooth motion then draws its
        // in-between frames from pictures that already wear it.
        val effects = buildList {
            if (shaders.masterEnabled) {
                add(com.ivor.ivormusic.service.VideoShaderEffect(videoShaderControl))
            }
            if (playerHasInterpolation) {
                add(com.ivor.ivormusic.service.FrameInterpolationEffect(frameInterpolation.control))
            }
        }
        if (effects.isNotEmpty()) {
            player.setVideoEffects(effects)
        }
    }

    /**
     * HDR stays out of the ladder while Smooth motion or video shaders are on,
     * and while the player still carries the effect graph after they were
     * turned off: an HDR rendition through that graph is tone-mapped or not,
     * depending on the device's GL extensions, which is a worse answer than
     * SDR on purpose.
     */
    private fun effectGraphBlocksHdr(): Boolean =
        playerHasEffectGraph() || frameInterpolationWanted() || videoShadersWanted()

    /**
     * The playback listener the local ExoPlayer carries: buffering spinner,
     * progress poll, retry budgets and end-of-video autoplay.
     */
    private fun attachPlaybackListener(player: Player) {
        player.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                _isPlaying.value = isPlaying
            }

            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                // Paused during the countdown, by a call, the sleep timer,
                // unplugged headphones or the notification: nothing may start.
                if (!playWhenReady) stopCountdown()
                // Opening a video sets this as it goes; that is nobody's button.
                if (_isLoading.value) return
                CloudRoom.playWhenReadyChanged(
                    roomPlayback,
                    playWhenReady,
                    why = when (reason) {
                        Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_FOCUS_LOSS -> CloudRoom.Held.INTERRUPTED
                        Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_BECOMING_NOISY -> CloudRoom.Held.HEADPHONES
                        else -> CloudRoom.Held.PAUSED
                    },
                )
            }

            override fun onEvents(player: Player, events: Player.Events) {
                if (events.containsAny(
                        Player.EVENT_IS_PLAYING_CHANGED,
                        Player.EVENT_PLAY_WHEN_READY_CHANGED,
                        Player.EVENT_PLAYBACK_STATE_CHANGED,
                        Player.EVENT_POSITION_DISCONTINUITY,
                    )
                ) {
                    CloudRoom.playerChanged(roomPlayback)
                    CloudFriends.playerChanged()
                }
            }

            override fun onTracksChanged(tracks: Tracks) {
                publishSelectableTracks(tracks)
            }

            /**
             * The live target offset is a property of the loaded playlist, so
             * it is re-read whenever the source republishes its timeline - an
             * HLS media playlist reload does exactly that as the window slides.
             */
            override fun onTimelineChanged(timeline: Timeline, reason: Int) {
                updateLiveTargetOffset(timeline)
            }

            /**
             * Cues from an embedded subtitle track. Media3 parses subtitles
             * during extraction, so this fires for a device file's own tracks
             * with nothing fetched and nothing merged into the source.
             *
             * Empty groups arrive constantly - between every pair of cues - and
             * are what clears the overlay, so they must not be filtered out.
             */
            override fun onCues(cueGroup: CueGroup) {
                // Local files only. A YouTube stream draws its captions from
                // the fetched-cue overlay instead, and a DASH manifest that
                // happened to carry a text track the selector picked up would
                // otherwise render a second line over the first.
                if (!_isLocalPlayback.value) {
                    _embeddedCueText.value = null
                    return
                }
                _embeddedCueText.value = cueGroup.cues
                    .mapNotNull { it.text?.toString()?.trim()?.takeIf(String::isNotEmpty) }
                    .takeIf { it.isNotEmpty() }
                    ?.joinToString("\n")
            }

            override fun onVideoSizeChanged(videoSize: androidx.media3.common.VideoSize) {
                // Drives the PiP window's shape. Ignore the 0x0 the player
                // reports between media items, which would otherwise
                // collapse the aspect ratio mid-switch.
                if (videoSize.width > 0 && videoSize.height > 0) {
                    val ratio = videoSize.width * videoSize.pixelWidthHeightRatio / videoSize.height
                    _videoAspectRatio.value = ratio
                    _frameSize.value = videoSize.width to videoSize.height
                    // Backstop for the parse-time read: authoritative, but
                    // only available once a frame has decoded.
                    _isPortraitVideo.value = ratio < 1f
                }
            }

            override fun onSurfaceSizeChanged(width: Int, height: Int) {
                if (width > 0 && height > 0) redrawPausedFrameThroughGraph()
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                _isBuffering.value = playbackState == Player.STATE_BUFFERING
                // A replay, a seek back or another video: no longer finished.
                if (playbackState != Player.STATE_ENDED) clearEnding()
                if (playbackState == Player.STATE_READY) {
                    recovery.onReady()
                }
                if (playbackState == Player.STATE_ENDED) {
                    if (watchProfileId == com.ivor.ivormusic.data.ProfileManager.activeProfileId(context) &&
                        themePreferences.isSaveVideoHistoryEnabled() &&
                        !com.ivor.ivormusic.data.IncognitoMode.isEnabled(context)) {
                        _currentVideo.value?.videoId?.let(videoHistoryRepository::clearResumePosition)
                    }
                    // Repeat-one normally prevents STATE_ENDED entirely.
                    // The guard keeps a transient player/state mismatch
                    // from advancing away from a video meant to loop.
                    if (_isLooping.value) return
                    viewModelScope.launch { handlePlaybackEnded() }
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                recovery.onPlayerError(error)
            }
        })
    }

    /**
     * One decision for "the video finished": autoplay is the master gate, a
     * user-chosen playlist beats recommendations, and PiP may continue that
     * playlist but never wanders into related videos.
     */
    private suspend fun handlePlaybackEnded() {
        // An armed end-of-video timer beats autoplay, the queue and related:
        // this video finishes, playback stops, the flag is consumed.
        if (_sleepTimerEndOfVideo.value) {
            _sleepTimerEndOfVideo.value = false
            _exoPlayer?.pause()
            CacheManager.setVideoPlaybackActive(VIDEO_CACHE_OWNER, false)
            if (!_isLive.value) _ending.value = VideoEnding()
            return
        }
        // In a friend's room the next video is the host's word away.
        if (CloudRoom.isFollowing(video = true)) return
        val activeQueue = _queue.value
        val nextRelated = relatedVideos.value.firstOrNull()
        when (
            resolveVideoEndAction(
                autoplayEnabled = _isAutoplayEnabled.value,
                queueHasNext = activeQueue?.hasNext == true,
                isInPipMode = _isInPipMode,
                hasRelatedVideo = nextRelated != null
            )
        ) {
            VideoEndAction.STOP -> {
                // STATE_ENDED is not always exposed as paused by media
                // controls. Clear playWhenReady so the UI, PiP and
                // notification all agree it stopped.
                _exoPlayer?.pause()
                CacheManager.setVideoPlaybackActive(VIDEO_CACHE_OWNER, false)
                if (!_isLive.value) _ending.value = VideoEnding()
            }

            VideoEndAction.NEXT_IN_QUEUE, VideoEndAction.NEXT_RELATED -> {
                val waits = VideoEnding.waitsForCountdown(
                    isExpanded = _isExpanded.value,
                    isInPipMode = _isInPipMode,
                    isInBackground = isVideoSuspended,
                    isLive = _isLive.value,
                )
                if (waits) startCountdown() else playUpNext()
            }
        }
    }

    /**
     * Restore the video (or playlist) that was open when the process died,
     * paused at the position it was left at - the user decides when to jump
     * back in, same as PlayerViewModel.restoreLastSession() does for music.
     *
     * Never fires on a genuinely fresh app open: this only runs from init(),
     * and a ViewModel this early already has nothing playing, so the sole
     * purpose of the guard is protecting against playback starting while the
     * file read below is in flight.
     */
    private fun restoreVideoSession() {
        if (_currentVideo.value != null) return
        viewModelScope.launch {
            val session = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                videoPlaybackSessionRepository.load()
            }
            if (session == null) return@launch
            if (_currentVideo.value != null) return@launch

            val videos = session.videos.map { it.toVideoItem() }
            val target = videos.getOrNull(session.currentIndex) ?: return@launch

            if (videos.size > 1) {
                _queue.value = com.ivor.ivormusic.data.VideoQueue(
                    videos = videos,
                    index = session.currentIndex,
                    title = session.queueTitle
                        ?: com.ivor.ivormusic.data.VideoQueue.AD_HOC_TITLE,
                    playlistId = session.queuePlaylistId
                )
            }

            KLog.d(
                "VideoPlayerVM",
                "Restoring video session: ${videos.size} videos, " +
                    "index=${session.currentIndex}, pos=${session.positionMs}"
            )

            // Collapsed rather than expanded: the user is arriving fresh at
            // whatever screen they left, and popping straight into a
            // fullscreen player would be a jump-scare, not a convenience. The
            // mini player is enough of a "you left this running" cue. Rebuild
            // only its metadata and progress here; the stream is resolved on
            // the first Play action, so a bad prior session cannot create a
            // repeated launch-time memory/network failure.
            startVideo(
                target,
                resumePositionMs = session.positionMs,
                resumePaused = true,
                expand = false,
                deferStreamLoad = true
            )
        }
    }

    private fun VideoItem.toSnapshot() = com.ivor.ivormusic.data.PersistedVideoSnapshot(
        videoId = videoId,
        title = title,
        channelName = channelName,
        channelId = channelId,
        channelIconUrl = channelIconUrl,
        thumbnailUrl = thumbnailUrl,
        duration = duration,
        viewCount = viewCount
    )

    private fun com.ivor.ivormusic.data.PersistedVideoSnapshot.toVideoItem() = VideoItem(
        videoId = videoId,
        title = title,
        channelName = channelName,
        channelId = channelId,
        channelIconUrl = channelIconUrl,
        thumbnailUrl = thumbnailUrl,
        duration = duration,
        viewCount = viewCount
    )

    /**
     * Snapshot the current video (or queue), and position, for resume-on-
     * reopen. Skipped for a live broadcast: there is no "position" to return
     * to, and the manifest a resume would reopen has likely rolled off its
     * DVR window by the time the app is next opened.
     */
    private fun saveVideoPlaybackSession() {
        val video = _currentVideo.value ?: return
        // The persisted snapshot does not carry a durable local URI. Restoring
        // it as an online item would silently turn an offline session into a
        // network request, so downloaded playback deliberately has no resume-
        // after-process-death entry.
        if (_isLocalPlayback.value) return
        // Feed/search items often already know they are live before Phase 1
        // resolves the stream qualities. Checking both signals prevents the
        // progress poll from briefly persisting a broadcast as a resumable
        // VOD. startVideo() clears the prior snapshot once per broadcast.
        if (_isLive.value || video.isLive) return
        val position = deferredRestorePositionMs
            ?: _exoPlayer?.currentPosition?.coerceAtLeast(0L)
            ?: return
        val activeQueue = _queue.value

        val videos: List<com.ivor.ivormusic.data.PersistedVideoSnapshot>
        val index: Int
        val title: String?
        val playlistId: String?
        if (activeQueue != null) {
            videos = activeQueue.videos.map { it.toSnapshot() }
            index = activeQueue.index
            title = activeQueue.title
            playlistId = activeQueue.playlistId
        } else {
            videos = listOf(video.toSnapshot())
            index = 0
            title = null
            playlistId = null
        }

        enqueueSessionPersistence {
            videoPlaybackSessionRepository.save(videos, index, title, playlistId, position)
        }
    }

    /** Save a reusable per-video checkpoint, separate from the one active-session snapshot. */
    private fun saveCurrentVideoResumePosition() {
        if (watchProfileId != com.ivor.ivormusic.data.ProfileManager.activeProfileId(context)) return
        val video = _currentVideo.value ?: return
        if (_isLive.value || video.isLive) return
        if (video.videoId.startsWith("external:")) return
        if (!themePreferences.isSaveVideoHistoryEnabled()) return
        val player = _exoPlayer
        val duration = player?.duration?.takeIf { it > 0L } ?: _durationMs.value
        val position = deferredRestorePositionMs
            ?: player?.currentPosition?.coerceAtLeast(0L)
            ?: _positionMs.value
        videoHistoryRepository.saveResumePosition(video.videoId, position, duration)
    }

    /**
     * Keep snapshot writes and clears ordered. A progress checkpoint can still
     * be writing when the user closes the player or opens a live broadcast;
     * independent IO launches let that older save finish after the clear and
     * bring the supposedly removed session back.
     */
    private fun enqueueSessionPersistence(action: () -> Unit) {
        val previous = sessionPersistenceJob
        sessionPersistenceJob = viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            previous?.join()
            action()
        }
    }

    private fun clearVideoPlaybackSession() {
        enqueueSessionPersistence { videoPlaybackSessionRepository.clear() }
    }

    /**
     * The app is no longer visible (home, recents, screen off, another app on
     * top) and is not in Picture-in-Picture.
     *
     * The window - and with it the PlayerView's Surface - is destroyed shortly
     * after this point, while the player keeps decoding: WAKE_MODE_NETWORK
     * deliberately keeps playback alive so screen-off listening works. A video
     * decoder writing into a surface that is being torn down throws inside
     * MediaCodecVideoRenderer, which used to surface as a permanent error
     * overlay on return even though the format was fully supported.
     *
     * Disabling the video track releases the codec cleanly and leaves audio
     * playing. [onEnterForeground] re-enables it and rendering resumes at the
     * live position once the new surface is attached.
     */
    fun onEnterBackground() {
        val player = _exoPlayer ?: return
        // Backgrounding is the natural checkpoint for a resume snapshot: it is
        // exactly the moment process death becomes possible, and it fires
        // whether or not the track was already suspended, so it belongs above
        // that guard rather than inside it.
        saveVideoPlaybackSession()
        saveCurrentVideoResumePosition()
        if (isVideoSuspended || _currentVideo.value == null) return
        isVideoSuspended = true
        // Nobody can see the countdown now, and the phone may sleep through it.
        if (_ending.value?.countdown != null) playUpNext()
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, true)
            .build()
    }

    /** The app is visible again: restore the video track suspended above. */
    fun onEnterForeground() {
        val player = _exoPlayer ?: return
        if (!isVideoSuspended) return
        isVideoSuspended = false
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, false)
            .build()
        // Through Smooth motion's or the shaders' effect graph, the re-enabled
        // decoder's first frames never reach the graph's input; it waits half a
        // second, declares the stream ended ("Forcing EOS") and draws nothing
        // more, so a phone unlocked mid-video played the sound over a black
        // picture. A seek to where it already is flushes the graph and starts
        // it again. Without the graph the decoder draws straight to the new
        // surface and needs nothing.
        if (playerHasEffectGraph()) {
            player.seekTo(player.currentMediaItemIndex, player.currentPosition)
        }
    }

    /**
     * Starts the position poll, replacing any run already going.
     *
     * Idempotent, so it is safe to call from wherever the player is (re)built.
     * The tick is cheap even while paused: an unchanged position writes the same
     * value to a [MutableStateFlow], which conflates it and emits nothing.
     */
    private fun startProgressUpdates() {
        progressJob?.cancel()
        progressJob = viewModelScope.launch {
            while (isActive) {
                _exoPlayer?.let { player ->
                    if (player.isPlaying) recovery.onPlaying()
                    // Fresh reads: turning the setting off or changing its rate
                    // takes effect within a tick, without rebuilding the
                    // player. The renderer's drop counter is how the governor
                    // learns whether this phone keeps up; it only means
                    // anything with the effect graph installed.
                    val counters = if (playerHasInterpolation) {
                        player.videoDecoderCounters?.also { it.ensureUpdated() }
                    } else null
                    val quality = _currentQuality.value
                    frameInterpolation.update(
                        enabledByUser = frameInterpolationOn(),
                        userMaxFps = themePreferences.getFrameInterpolationMaxFps(),
                        pipelineInstalled = playerHasInterpolation,
                        currentVideoId = _currentVideo.value?.videoId,
                        qualityKey = quality?.let {
                            // Auto names no size of its own, and what a phone
                            // can keep up with depends on the one playing.
                            val size = player.videoFormat?.takeIf { _ -> it.renditions.isNotEmpty() }
                                ?.let { playing -> "${playing.width}x${playing.height}" }
                                ?: "${it.width}x${it.height}"
                            "${it.resolution}|$size@${it.frameRate}|${it.dynamicRange}"
                        },
                        isLive = _isLive.value,
                        isHdr = quality?.isHdr == true,
                        speed = player.playbackParameters.speed,
                        isPlaying = player.isPlaying,
                        positionMs = player.currentPosition,
                        droppedFrames = counters?.droppedBufferCount,
                    )
                    // A non-positive duration means "not known yet" (and is the
                    // normal case for a live stream), so leave the last good
                    // values alone rather than dividing by it.
                    val duration = player.duration
                    if (duration > 0) {
                        val position = player.currentPosition.coerceAtLeast(0L)
                        _durationMs.value = duration
                        _positionMs.value = position
                        notePlayhead(position)
                        _progress.value = (position.toFloat() / duration).coerceIn(0f, 1f)
                        _bufferedProgress.value =
                            (player.bufferedPosition.toFloat() / duration).coerceIn(0f, 1f)

                        // Backstop for the case that never backgrounds: a
                        // process kill while the app is in the foreground
                        // (OOM, a crash elsewhere in the system) still gets a
                        // recent checkpoint rather than relying solely on
                        // onEnterBackground(). Throttled well below the poll
                        // rate - this is a disk write, the seek bar tick is not.
                        val now = SystemClock.elapsedRealtime()
                        if (now - lastSessionSaveAt >= SESSION_SAVE_INTERVAL_MS) {
                            lastSessionSaveAt = now
                            saveVideoPlaybackSession()
                            saveCurrentVideoResumePosition()
                        }

                        // Rides the poll that already exists rather than adding
                        // a second timer. The cost is that a skip can land up
                        // to one tick late; a dedicated listener would be
                        // frame-accurate and is not worth a second loop, since
                        // submitted segments carry padding of their own.
                        applySponsorBlock(player, position)
                    }
                }
                delay(PROGRESS_POLL_MS)
            }
        }
    }

    /** Zeroes the progress state, so a new video does not inherit the old position. */
    private fun resetProgress() {
        _positionMs.value = 0L
        notePlayhead(0L)
        _durationMs.value = 0L
        _progress.value = 0f
        _bufferedProgress.value = 0f
    }

    /**
     * Drops every trace of the previous video's segments.
     *
     * The ignore set has to go with them: it is keyed by submission UUID,
     * which is unique per video, but leaving it to grow across a long queue
     * run would hold a set nothing will ever read again.
     */
    private fun resetSponsorBlock() {
        videoLoader.cancelSponsorBlock()
        skipNoticeJob?.cancel()
        _sponsorSegments.value = emptyList()
        _manualSegment.value = null
        _skipNotice.value = null
        ignoredSegmentIds.clear()
    }

    /**
     * Decides what to do about the segment under the playhead, if any.
     *
     * Runs on every poll tick, so it must stay cheap and must not act while
     * the viewer is dragging the seek bar - skipping out from under a scrub
     * fights the gesture and loses the position they were aiming for.
     */
    private fun applySponsorBlock(player: Player, positionMs: Long) {
        // No scrubbing guard is needed: PlayerSeekBar commits on release, so
        // the player's own position does not move during a drag and this can
        // never fire mid-gesture. Seeking *into* a segment and then being
        // skipped past it is the intended behaviour.
        val segments = _sponsorSegments.value
        if (segments.isEmpty()) {
            if (_manualSegment.value != null) _manualSegment.value = null
            return
        }

        val segment = segmentAt(segments, positionMs, ignoredSegmentIds)
        if (segment == null) {
            if (_manualSegment.value != null) _manualSegment.value = null
            return
        }

        // The host's player skips for everyone.
        if (CloudRoom.isFollowing(video = true)) {
            if (_manualSegment.value != null) _manualSegment.value = null
            return
        }

        val action = themePreferences.sponsorBlockActions.value[segment.category]
        val minDuration = themePreferences.sponsorBlockMinDurationMs.value
        if (segment.durationMs < minDuration) {
            if (_manualSegment.value != null) _manualSegment.value = null
            return
        }

        when (action) {
            SegmentAction.SKIP -> {
                if (_manualSegment.value != null) _manualSegment.value = null
                performSkip(player, segment, automatic = true)
            }

            SegmentAction.MANUAL -> {
                if (_manualSegment.value?.uuid != segment.uuid) {
                    _manualSegment.value = segment
                }
            }

            // IGNORE, or a category this build does not know: leave it alone.
            else -> if (_manualSegment.value != null) _manualSegment.value = null
        }
    }

    /**
     * Seeks past [segment] and, when the skip was automatic, offers an undo.
     *
     * The segment is added to the ignore set either way. Without that, a
     * manual skip that lands the viewer a moment before the end - or an undo
     * they then scrub back through - re-triggers on the next tick.
     */
    private fun performSkip(player: Player, segment: SponsorSegment, automatic: Boolean) {
        val returnTo = player.currentPosition.coerceAtLeast(0L)
        ignoredSegmentIds.add(segment.uuid)
        // Exact: a keyframe-snapped skip can land back inside the segment it
        // just left, which re-triggers on the next tick.
        seekPlayerTo(player, segment.endMs, precise = true)
        _positionMs.value = segment.endMs
        _manualSegment.value = null

        if (!automatic || !themePreferences.sponsorBlockNotice.value) return

        skipNoticeJob?.cancel()
        _skipNotice.value = SponsorSkipNotice(
            segment = segment,
            returnToMs = returnTo,
            id = SystemClock.elapsedRealtime()
        )
        skipNoticeJob = viewModelScope.launch {
            kotlinx.coroutines.delay(SKIP_NOTICE_DURATION_MS)
            _skipNotice.value = null
        }
    }

    /** The Manual-category button in the chrome. */
    fun skipCurrentSegment() {
        val segment = _manualSegment.value ?: return
        val player = _exoPlayer ?: return
        performSkip(player, segment, automatic = false)
    }

    /**
     * Puts the playhead back where the skip took it from.
     *
     * The segment stays in the ignore set, so playing on through it does not
     * immediately skip again - undoing a skip means the viewer wants to watch
     * that segment, not to be asked about it twice.
     */
    fun undoSponsorSkip() {
        val notice = _skipNotice.value ?: return
        skipNoticeJob?.cancel()
        _skipNotice.value = null
        // Exact: an undo returns to the moment the skip took them from.
        _exoPlayer?.let { seekPlayerTo(it, notice.returnToMs, precise = true) }
        _positionMs.value = notice.returnToMs
    }

    /**
     * Re-resolve [video]'s stream URLs and rebuild the media source, keeping
     * the quality the user was watching when it is still on offer.
     *
     * @param playWhenReady whether the rebuilt source should play.
     * @param seekToMs explicit target position. Null means "wherever the
     * player is now".
     *
     * Returns false when resolution yielded nothing usable, so the caller can
     * surface an error; true also covers "the user moved on mid-flight", where
     * there is nothing left to recover.
     */
    private suspend fun reresolveAndReload(
        video: VideoItem,
        playWhenReady: Boolean = true,
        seekToMs: Long? = null
    ): Boolean {
        if (_exoPlayer == null) return false
        youtubeRepository.invalidateVideoStreamResult(video.videoId)
        val streamResult = try {
            videoLoader.resolveStreams(video.videoId)
        } catch (e: kotlinx.coroutines.CancellationException) {
            // playVideo() cancels this job when the user moves on. Swallowing
            // that would let a dead recovery keep writing loading/error state
            // over the video that replaced it.
            throw e
        } catch (e: Exception) {
            KLog.w("VideoPlayerVM", "Re-resolve failed for ${video.videoId}", e)
            VideoStreamResult(emptyList())
        }
        val qualities = streamResult.autoQualities + streamResult.qualities
        if (_currentVideo.value?.videoId != video.videoId) {
            _isLoading.value = false
            return true
        }
        if (qualities.isEmpty()) return false

        _availableQualities.value = qualities
        // The re-signed URLs replace the old ones; a chosen dub is kept by id,
        // so a recovery from an expired URL does not drop the viewer back to
        // the original language.
        applyYouTubeAudioTracks(streamResult.audioTracks)
        val previousLabel = _currentQuality.value?.resolution
        val chosen = localVideoQualityOptions(qualities)
            .firstOrNull { it.resolution == previousLabel }
            ?: pickDefaultQuality(qualities)

        val player = _exoPlayer ?: return false
        val position = seekToMs ?: player.currentPosition

        // Remove any existing quality change listener to prevent leaks
        qualityChangeListener?.let { player.removeListener(it) }

        loadQuality(chosen)

        // Wait for player to be ready before seeking to preserved position
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_READY) {
                    seekPlayerTo(player, position.coerceAtLeast(0L), precise = true)
                    if (playWhenReady) player.play()
                    player.removeListener(this)
                    qualityChangeListener = null
                }
            }
        }
        qualityChangeListener = listener
        player.addListener(listener)

        _playbackError.value = null
        _isLoading.value = false
        return true
    }

    fun setAutoplayEnabled(enabled: Boolean) {
        _isAutoplayEnabled.value = enabled
        themePreferences.setVideoAutoplayEnabled(enabled)
        if (!enabled) {
            setLooping(false)
            cancelUpNext()
        }
    }

    fun toggleLooping() {
        val enableLoop = !_isLooping.value
        // A direct tap on Loop should work, not bounce against a disabled
        // master setting. It opts back into end-of-video behavior explicitly.
        if (enableLoop && !_isAutoplayEnabled.value) {
            setAutoplayEnabled(true)
        }
        setLooping(enableLoop)
    }

    private fun setLooping(enabled: Boolean) {
        // Looping this video and counting down to the next contradict each other.
        if (enabled) cancelUpNext()
        _isLooping.value = enabled
        _exoPlayer?.repeatMode = if (enabled) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
        themePreferences.setVideoRepeatEnabled(enabled)
    }

    /**
     * Set the playback speed for the current video and remember it for the next one.
     *
     * [persist] is false for one frame of a slider drag: the rate still applies,
     * because it is judged by watching, but only the value the finger lifts on
     * is written.
     */
    fun setPlaybackSpeed(speed: Float, persist: Boolean = true) {
        // One speed for everyone while in a room.
        if (CloudRoom.isInRoom) return
        val bounded = speed.coerceIn(0.25f, ThemePreferences.MAX_PLAYBACK_SPEED)
        _playbackSpeed.value = bounded
        _exoPlayer?.setPlaybackSpeed(bounded)
        if (!persist) return
        // A live broadcast always plays at 1x: a manual change there is a
        // momentary adjustment, not the rate the next VOD should reopen at.
        if (_isLive.value || _currentVideo.value?.isLive == true) return
        themePreferences.setVideoPlaybackSpeed(bounded)
    }

    /**
     * A live video is never hurried: skipping eats into the few seconds held
     * behind the live edge, and the player would run dry at every pause.
     */
    private fun skipsSilence(): Boolean =
        !CloudRoom.isInRoom && themePreferences.videoGestures.value.skipSilence &&
            !_isLive.value && _currentVideo.value?.isLive != true

    fun setSkipSilence(enabled: Boolean) {
        themePreferences.setVideoGestures(themePreferences.videoGestures.value.copy(skipSilence = enabled))
    }

    /** Jump to a chapter's start position. */
    fun seekToChapter(chapter: com.ivor.ivormusic.data.VideoChapter) {
        _exoPlayer?.let { seekPlayerTo(it, chapter.startMs, precise = true) }
    }

    /**
     * Play a video on its own, leaving whatever playlist was being watched.
     *
     * Every entry point that is not the queue itself comes through here - a
     * related video, a channel row, a search result, a shared link - and each
     * of them means "I am done with that playlist", so the queue is dropped.
     * Keeping it would leave the "Playing from" card and the next/previous
     * buttons pointing at a list the user has walked away from.
     *
     * @param forceRestart reload even when this video is already current, for
     * the retry path - tapping the same video otherwise only re-expands.
     */
    /**
     * Play [video] from [startPositionMs] - the entry point for taking
     * playback over from the music pipeline ("Watch as video"), rather than
     * opening a video from a feed.
     *
     * `forceRestart` is set because the handover is the point: without it, a
     * video id that happens to be current already would be expanded at
     * whatever position it held instead of at the one being handed over.
     * An explicit position also beats the history checkpoint inside
     * [startVideo] and raises no "resumed from" notice, which is right here -
     * the listener did not come back to this video, they were already inside
     * it.
     */
    /**
     * [playVideoAt] for a handover that brings its list along: the music
     * queue moving to video mode. [queue]'s current video starts at
     * [startPositionMs] and the rest play after it as an ordinary queue.
     */
    fun playQueueAt(queue: com.ivor.ivormusic.data.VideoQueue, startPositionMs: Long) {
        val target = queue.current ?: return
        if (roomTakesVideos(queue.videos.drop(queue.index)) { playQueueAt(queue, startPositionMs) }) return
        if (queue.videos.size < 2) {
            playVideoAt(target, startPositionMs)
            return
        }
        leaveLocalPlayback()
        _queue.value = queue.at(queue.index)
        lastQueueRemoval = null
        recovery.onQueueMoved()
        startVideo(
            target,
            forceRestart = true,
            resumePositionMs = startPositionMs.coerceAtLeast(0L),
        )
    }

    fun playVideoAt(video: VideoItem, startPositionMs: Long) {
        if (roomTakesVideos(listOf(video)) { playVideoAt(video, startPositionMs) }) return
        if (LocalVideo.isDeviceVideoId(video.videoId)) {
            playDeviceVideoItem(video)
            return
        }
        leaveLocalPlayback()
        _queue.value = null
        lastQueueRemoval = null
        startVideo(
            video,
            forceRestart = true,
            resumePositionMs = startPositionMs.coerceAtLeast(0L),
        )
    }

    /**
     * @param expand false keeps a collapsed player collapsed - the mini bar's
     * sideways skip, which changes the video inside the bar and must not
     * throw the viewer into the watch page.
     */
    fun playVideo(video: VideoItem, forceRestart: Boolean = false, expand: Boolean = true) {
        if (CloudRoom.isFollowing(video = true) && _currentVideo.value?.videoId == video.videoId) {
            // Already what the room watches: a tap opens it.
            _isExpanded.value = true
            return
        }
        if (roomTakesVideos(listOf(video)) { playVideo(video, forceRestart, expand) }) return
        // A device video reaching the ordinary entry point is a watch-history
        // row being replayed: history stores VideoItems and nothing else, so a
        // file on this phone comes back through the same door a YouTube video
        // does. Routed here rather than at the surfaces that open a video,
        // because there are several of them and every one would have to
        // remember - the same reason addVideoToPlaylist owns its own routing.
        if (LocalVideo.isDeviceVideoId(video.videoId)) {
            playDeviceVideoItem(video)
            return
        }
        leaveLocalPlayback()
        _queue.value = null
        // The queue this belonged to is gone, so restoring into the next one
        // would drop a video into a list it was never part of.
        lastQueueRemoval = null
        startVideo(video, forceRestart, expand = expand)
    }

    /**
     * Start watching [queue] at the position it carries.
     *
     * The one way a queue is established. Opening the video that is already
     * playing does not restart it - coming to a playlist that contains what is
     * on screen should attach the playlist, not throw away the position.
     */
    fun playQueue(queue: com.ivor.ivormusic.data.VideoQueue) {
        if (queue.videos.isEmpty()) return
        if (roomTakesVideos(queue.videos.drop(queue.index.coerceAtLeast(0))) { playQueue(queue) }) return
        leaveLocalPlayback()
        val normalized = queue.at(queue.index)
        _queue.value = normalized
        lastQueueRemoval = null
        // A new playlist gets the full skip budget: whatever was wrong with the
        // last one has nothing to say about this one.
        recovery.onQueueMoved()
        val target = normalized.current ?: return
        if (_currentVideo.value?.videoId == target.videoId) {
            _isExpanded.value = true
            playFromExternal()
            return
        }
        startVideo(target)
    }

    /**
     * Play completed downloads through Koda's normal video surface. The queue
     * is a snapshot, matching online playlist playback, and every source stays
     * a content/file URI so advancing never performs network resolution.
     */
    fun playDownloadedVideos(videos: List<DownloadedVideo>, selected: DownloadedVideo) {
        val index = videos.indexOfFirst { it.id == selected.id }
        if (index < 0) return
        startLocalQueue(
            items = videos.map { it.toVideoItem() },
            sources = videos.associate { download ->
                download.id to LocalPlaybackSource(
                    uri = download.uri,
                    label = download.quality?.let { "$it • Offline" } ?: "Offline",
                )
            },
            index = index,
            title = "Downloads",
        )
    }

    /**
     * Play the device's own video files through Koda's video player.
     *
     * The whole list becomes the queue, matching how a playlist behaves and how
     * downloads already behave: opening the third clip in a folder and having
     * playback stop at the end of it is not what tapping into a folder means.
     *
     * Track selection is allowed here and not for downloads, because a
     * downloaded file is one video and one audio rendition that Koda muxed
     * itself - there is nothing to choose between - while a file from the
     * gallery can carry any number of audio and subtitle tracks.
     */
    fun playDeviceVideos(videos: List<LocalVideo>, selected: LocalVideo) {
        val index = videos.indexOfFirst { it.id == selected.id }
        if (index < 0) return
        startLocalQueue(
            items = videos.map { it.toVideoItem() },
            sources = videos.associate { video ->
                video.playbackId to LocalPlaybackSource(
                    uri = video.uri,
                    // Stands in only until the container has been read; the
                    // real label, HDR included, replaces it on the first
                    // onTracksChanged.
                    label = video.resolutionLabel ?: "On this device",
                    allowsTrackSelection = true,
                    aspectRatio = video.aspectRatio,
                )
            },
            index = index,
            title = selected.folderName,
        )
    }

    /**
     * Replay one device file addressed only by its playback id.
     *
     * The URI is rebuilt from the id rather than carried on the item, because
     * the item may have come out of watch history, where nothing but a
     * [VideoItem] was ever stored. A row whose file has since been deleted or
     * moved fails at prepare and lands on the player's ordinary error overlay,
     * which is the honest answer - there is no way to know it is gone without
     * asking the provider, and asking costs a query on every tap.
     */
    private fun playDeviceVideoItem(video: VideoItem) {
        val uri = LocalVideo.uriFor(video.videoId) ?: return
        startLocalQueue(
            items = listOf(video),
            sources = mapOf(
                video.videoId to LocalPlaybackSource(
                    uri = uri,
                    // Replaced by the real label, HDR included, on the first
                    // onTracksChanged - the same placeholder the folder path uses.
                    label = "On this device",
                    allowsTrackSelection = true,
                )
            ),
            index = 0,
            title = video.channelName,
        )
    }

    /**
     * Play a video file handed to Koda from outside - an "open with", or a
     * video shared into the app.
     *
     * A URI that resolves back to a MediaStore row is treated as an ordinary
     * device video, id and all, so it lands in history and can be replayed
     * later. Anything else plays under a one-off id: the read grant came with
     * the intent and dies with the task, so remembering it would leave a row
     * that can never be opened again.
     */
    fun playExternalVideo(uri: android.net.Uri, displayTitle: String?) {
        val externalSourceLabel = context.getString(com.ivor.ivormusic.R.string.dv_opened_externally)
        // A URI with no MediaStore row gets an id that is deliberately NOT a
        // device id, so nothing downstream tries to rebuild a file address from
        // it and history leaves it out (see recordLocalWatch).
        val id = LocalVideo.playbackIdFor(uri) ?: "external:${uri.hashCode()}"
        val title = displayTitle?.takeIf { it.isNotBlank() }
            ?: uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() }
            ?: "Video"
        startLocalQueue(
            items = listOf(
                VideoItem(
                    videoId = id,
                    title = title,
                    channelName = externalSourceLabel,
                    thumbnailUrl = null,
                    duration = 0L,
                    viewCount = "",
                )
            ),
            sources = mapOf(
                id to LocalPlaybackSource(
                    uri = uri,
                    label = "On this device",
                    allowsTrackSelection = true,
                )
            ),
            index = 0,
            title = externalSourceLabel,
        )
    }

    private fun startLocalQueue(
        items: List<VideoItem>,
        sources: Map<String, LocalPlaybackSource>,
        index: Int,
        title: String,
    ) {
        val target = items.getOrNull(index) ?: return
        localSourcesById = sources
        _isLocalPlayback.value = true
        _queue.value = com.ivor.ivormusic.data.VideoQueue(
            videos = items,
            index = index,
            title = title,
        )
        lastQueueRemoval = null
        recovery.onQueueMoved()
        startVideo(target, forceRestart = true)
    }

    private fun leaveLocalPlayback() {
        _isLocalPlayback.value = false
        localSourcesById = emptyMap()
        clearSelectableTracks()
    }

    private fun DownloadedVideo.toVideoItem() = VideoItem(
        videoId = id,
        title = title,
        channelName = channelName,
        thumbnailUrl = thumbnailUrl,
        duration = durationMs / 1000L,
        viewCount = ""
    )

    // ---------------- Tracks the media itself carries ----------------

    /**
     * Rebuild the audio and subtitle menus from what the player can actually
     * see, and - for a device file - correct the quality row to the real
     * resolution and dynamic range.
     *
     * Driven by onTracksChanged rather than read on demand because the track
     * list is not known until the extractor has read the container, which is
     * after playback has been asked for. Reading it when the menu opens would
     * be a race with however fast the user was.
     */
    private fun publishSelectableTracks(tracks: Tracks) {
        if (_isLive.value) publishLiveQualityLadder(tracks)
        val local = localSourcesById[_currentVideo.value?.videoId]
        if (local?.allowsTrackSelection != true) {
            // A YouTube source is one audio file chosen by the resolver, so its
            // Tracks never hold a choice; its menu comes from the resolver's
            // list instead. Leaving a previous file's menus standing would
            // offer overrides against a Tracks snapshot that no longer exists.
            _embeddedTextTracks.value = emptyList()
            _embeddedCueText.value = null
            publishYouTubeAudioTracks()
            return
        }

        val audio = mutableListOf<PlayerTrackOption>()
        val text = mutableListOf<PlayerTrackOption>()
        tracks.groups.forEachIndexed { groupIndex, group ->
            for (trackIndex in 0 until group.length) {
                // A track the device cannot decode is not an option: offering
                // a DTS row on a phone with no DTS decoder produces silence and
                // no explanation.
                if (!group.isTrackSupported(trackIndex)) continue
                val format = group.getTrackFormat(trackIndex)
                val id = "$groupIndex:$trackIndex"
                val selected = group.isTrackSelected(trackIndex)
                when (group.type) {
                    C.TRACK_TYPE_AUDIO -> audio += PlayerTrackOption(
                        id = id,
                        label = audioTrackLabel(
                            trackTitle = format.label,
                            language = format.language,
                            index = audio.size,
                            isDefault = format.selectionFlags and C.SELECTION_FLAG_DEFAULT != 0,
                        ),
                        detail = audioTrackDetail(
                            codec = format.sampleMimeType,
                            channelCount = format.channelCount,
                            bitrate = format.bitrate,
                        ),
                        language = format.language,
                        isSelected = selected,
                    )

                    C.TRACK_TYPE_TEXT -> text += PlayerTrackOption(
                        id = id,
                        label = textTrackLabel(
                            trackTitle = format.label,
                            language = format.language,
                            index = text.size,
                            isForced = format.selectionFlags and C.SELECTION_FLAG_FORCED != 0,
                            isHearingImpaired =
                                format.roleFlags and C.ROLE_FLAG_DESCRIBES_MUSIC_AND_SOUND != 0,
                        ),
                        language = format.language,
                        isSelected = selected,
                    )

                    C.TRACK_TYPE_VIDEO -> if (selected) applyLocalVideoFormat(format)
                }
            }
        }

        // One audio track is not a choice, and a row offering it would only
        // ever be tapped to discover that.
        _audioTracks.value = if (audio.size > 1) audio else emptyList()
        _embeddedTextTracks.value = text
        if (text.none { it.isSelected }) _embeddedCueText.value = null
    }

    /**
     * Replace a live stream's quality menu with the rungs its master playlist
     * actually declares. See [liveVideoQualityLadder] for why the resolver's
     * list cannot be trusted to carry them.
     *
     * The first time a real ladder appears over a bare "Auto" entry, the
     * default-quality setting gets the say it could not have at load time;
     * after that the viewer's pick is carried across by label, because a
     * playlist reload can republish tracks mid-broadcast.
     */
    private fun publishLiveQualityLadder(tracks: Tracks) {
        val current = _currentQuality.value?.takeIf { it.isLive } ?: return
        val renditions = tracks.groups
            .filter { it.type == C.TRACK_TYPE_VIDEO }
            .flatMap { group ->
                (0 until group.length)
                    .filter(group::isTrackSupported)
                    .map { group.getTrackFormat(it) }
                    .map { LiveRendition(it.width, it.height, it.frameRate) }
            }
        val ladder = liveVideoQualityLadder(current, renditions).cappedAtHeight(deviceQualityCap)
        if (ladder.size < 2) return
        val previous = _availableQualities.value
        if (previous.map { it.resolution to it.width } == ladder.map { it.resolution to it.width }) return

        val hadLadder = previous.count { it.isLive } > 1
        _availableQualities.value = ladder
        val next = if (!hadLadder && current.resolution.firstOrNull()?.isDigit() != true) {
            pickDefaultQuality(ladder)
        } else {
            ladder.firstOrNull { it.resolution == current.resolution } ?: ladder.first()
        }
        _currentQuality.value = next
        applyLiveQualityCap(next)
    }

    private fun clearSelectableTracks() {
        _audioTracks.value = emptyList()
        _embeddedTextTracks.value = emptyList()
        _embeddedCueText.value = null
    }

    /**
     * Name a device file's quality row after what is really playing.
     *
     * MediaStore records dimensions inconsistently and says nothing about
     * dynamic range, so a 4K Dolby Vision recording and a 4K SDR one are
     * indistinguishable until the decoder reports the track's color info. This
     * is also what makes the HDR badge honest: it reflects the transfer
     * function in the file rather than a filename or a guess.
     */
    private fun applyLocalVideoFormat(format: androidx.media3.common.Format) {
        val existing = _currentQuality.value
        val range = when {
            format.sampleMimeType == MimeTypes.VIDEO_DOLBY_VISION -> VideoDynamicRange.DOLBY_VISION
            else -> when (format.colorInfo?.colorTransfer) {
                C.COLOR_TRANSFER_ST2084 -> VideoDynamicRange.HDR10
                C.COLOR_TRANSFER_HLG -> VideoDynamicRange.HLG
                else -> VideoDynamicRange.SDR
            }
        }
        val quality = VideoQuality(
            resolution = localVideoQualityLabel(
                height = format.height.takeIf { it > 0 } ?: 0,
                frameRate = format.frameRate.takeIf { it > 0f } ?: 0f,
            ),
            url = existing?.url.orEmpty(),
            format = format.containerMimeType ?: existing?.format,
            codec = format.sampleMimeType,
            dynamicRange = range,
            width = format.width.coerceAtLeast(0),
            height = format.height.coerceAtLeast(0),
            frameRate = format.frameRate.takeIf { it > 0f }?.let(Math::round) ?: 0,
            sourceAspectRatio = if (format.width > 0 && format.height > 0) {
                format.width.toFloat() / format.height
            } else null,
        )
        _currentQuality.value = quality
        _availableQualities.value = listOf(quality)
    }

    /**
     * Switch to one of [audioTracks].
     *
     * The override is resolved against the player's live Tracks rather than a
     * remembered group, because a track list belongs to the media item that
     * produced it and this menu can outlive a queue advance by a frame.
     */
    fun setAudioTrack(option: PlayerTrackOption) {
        if (option.id.startsWith(YOUTUBE_AUDIO_OPTION_PREFIX)) {
            selectYouTubeAudioTrack(option.id.removePrefix(YOUTUBE_AUDIO_OPTION_PREFIX))
            return
        }
        applyTrackOverride(option, C.TRACK_TYPE_AUDIO)
    }

    // ---------------- YouTube soundtracks (dubs) ----------------

    /**
     * Take a freshly resolved soundtrack list for the current video, keeping
     * the viewer's pick when the new list still has it, and redraw the menu.
     */
    private fun applyYouTubeAudioTracks(tracks: List<YouTubeAudioTrack>) {
        youtubeAudioTracks = tracks
        if (tracks.none { it.id == selectedAudioTrackId }) selectedAudioTrackId = null
        publishYouTubeAudioTracks()
    }

    private fun clearYouTubeAudioTracks() {
        youtubeAudioTracks = emptyList()
        selectedAudioTrackId = null
    }

    /**
     * The dub playing for [videoId], or null when it is the original or that
     * video is not the one playing. Read by the download sheet so a download
     * started from the player keeps the language being listened to.
     */
    fun playingAudioTrackId(videoId: String): String? =
        selectedDub()?.id?.takeIf { _currentVideo.value?.videoId == videoId }

    /** The dub to play in place of the original, or null for the original. */
    private fun selectedDub(): YouTubeAudioTrack? =
        selectedAudioTrackId
            ?.let { id -> youtubeAudioTracks.firstOrNull { it.id == id } }
            ?.takeUnless { it.isOriginal }

    /**
     * Only a split pair has an audio half to swap, so a muxed, manifest, live
     * or device source shows no YouTube menu even if a list is held.
     */
    private fun youtubeAudioSwitchable(): Boolean {
        val quality = _currentQuality.value ?: return false
        return youtubeAudioTracks.size > 1 && !_isLocalPlayback.value && !_isLive.value &&
            !quality.isLive && !quality.isDASH && quality.audioUrl != null
    }

    private fun publishYouTubeAudioTracks() {
        if (!youtubeAudioSwitchable()) {
            _audioTracks.value = emptyList()
            return
        }
        val selected = selectedDub()
        _audioTracks.value = youtubeAudioTracks.map { track ->
            PlayerTrackOption(
                id = YOUTUBE_AUDIO_OPTION_PREFIX + track.id,
                label = track.displayName,
                detail = when (track.kind) {
                    // YouTube's name for the original already says "original".
                    YouTubeAudioTrackKind.ORIGINAL -> null
                    YouTubeAudioTrackKind.DUBBED -> context.getString(R.string.vpc_audio_track_dubbed)
                    YouTubeAudioTrackKind.AUTO_DUBBED -> context.getString(R.string.vpc_audio_track_auto_dubbed)
                    YouTubeAudioTrackKind.DESCRIPTIVE -> context.getString(R.string.vpc_audio_track_descriptive)
                    YouTubeAudioTrackKind.SECONDARY,
                    YouTubeAudioTrackKind.UNKNOWN -> null
                },
                language = track.languageTag,
                isSelected = if (selected == null) track.isOriginal else track.id == selected.id,
            )
        }.let { options ->
            // A list whose original YouTube left untagged still needs one row
            // marked while the original plays: the first, which is the default.
            if (selected == null && options.none { it.isSelected }) {
                options.mapIndexed { index, option -> option.copy(isSelected = index == 0) }
            } else {
                options
            }
        }
    }

    /**
     * Switch the current video's soundtrack mid-playback.
     *
     * The same route as a quality change - rebuild the source, seek back to
     * the position on READY, play/pause state untouched - so everything that
     * already copes with a quality switch (the minimize transition, PiP,
     * SponsorBlock, the watch tracker) copes with this. The video half is
     * rebuilt too, but its bytes are in the playback cache under a key that
     * does not change, so only the new audio is fetched.
     */
    private fun selectYouTubeAudioTrack(trackId: String) {
        val track = youtubeAudioTracks.firstOrNull { it.id == trackId } ?: return
        if (!youtubeAudioSwitchable()) return
        val newSelection = track.id.takeUnless { track.isOriginal }
        if (newSelection == selectedAudioTrackId) return
        val quality = _currentQuality.value ?: return
        selectedAudioTrackId = newSelection
        publishYouTubeAudioTracks()
        reloadPreservingPosition(quality)
    }

    /**
     * Show one of [embeddedTextTracks], or pass null to turn subtitles off.
     *
     * Disabling the whole track type rather than clearing the override: with
     * only an override removed, the selector is free to re-pick a track flagged
     * default in the container, so subtitles the user just switched off would
     * come straight back.
     */
    /**
     * Subtitle files picked for the video playing now, by their address, read
     * once when picked (#381). Cleared with the video.
     */
    private val externalCaptionCues = mutableMapOf<String, List<com.ivor.ivormusic.data.VttCue>>()

    /**
     * Reads a subtitle file the listener picked (SubRip `.srt` or WebVTT; the
     * reader takes both) and shows it over the video playing now. It joins the
     * captions list as one more track, so it can be switched off and back on.
     * [onResult] hears whether anything readable was in it.
     */
    fun loadSubtitleFile(uri: android.net.Uri, onResult: (Boolean) -> Unit = {}) {
        val videoId = _currentVideo.value?.videoId ?: return
        viewModelScope.launch {
            val loaded = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                try {
                    val name = context.contentResolver.query(
                        uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null
                    )?.use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null }
                    // Subtitle files are small; a large one is not a subtitle file.
                    val text = context.contentResolver.openInputStream(uri)?.use { input ->
                        val bytes = input.readNBytesCompat(MAX_SUBTITLE_FILE_BYTES + 1)
                        if (bytes.size > MAX_SUBTITLE_FILE_BYTES) null else bytes.toString(Charsets.UTF_8)
                    }
                    val cues = text?.removePrefix("\uFEFF")?.let(com.ivor.ivormusic.data.WebVttParser::parse).orEmpty()
                    (name ?: uri.lastPathSegment ?: "Subtitles") to cues
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (e: Exception) {
                    KLog.w("VideoPlayerVM", "Could not read subtitle file: ${e.message}")
                    null
                }
            }
            val (name, cues) = loaded ?: (null to emptyList())
            if (cues.isEmpty() || _currentVideo.value?.videoId != videoId) {
                onResult(false)
                return@launch
            }
            val track = CaptionTrack(
                languageCode = EXTERNAL_CAPTION_LANGUAGE,
                name = name.orEmpty().substringBeforeLast('.').ifBlank { name.orEmpty() },
                baseUrl = uri.toString(),
            )
            externalCaptionCues[track.baseUrl] = cues
            _captionTracks.value = _captionTracks.value.filterNot { it.baseUrl == track.baseUrl } + track
            _selectedCaption.value = null
            setCaptionTrack(track)
            onResult(true)
        }
    }

    private fun java.io.InputStream.readNBytesCompat(limit: Int): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        val buffer = ByteArray(8 * 1024)
        while (out.size() < limit) {
            val read = read(buffer, 0, minOf(buffer.size, limit - out.size()))
            if (read < 0) break
            out.write(buffer, 0, read)
        }
        return out.toByteArray()
    }

    fun setEmbeddedTextTrack(option: PlayerTrackOption?) {
        val player = _exoPlayer ?: return
        if (option != null && _selectedCaption.value?.let { it.baseUrl in externalCaptionCues } == true) {
            _selectedCaption.value = null
            _captionCues.value = emptyList()
        }
        themePreferences.setCaptionsEnabled(option != null)
        if (option == null) {
            player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
                .clearOverridesOfType(C.TRACK_TYPE_TEXT)
                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                .build()
            _embeddedCueText.value = null
            _embeddedTextTracks.value = _embeddedTextTracks.value.map { it.copy(isSelected = false) }
            return
        }
        themePreferences.setCaptionLanguageCode(option.language)
        applyTrackOverride(option, C.TRACK_TYPE_TEXT)
    }

    /**
     * The subtitle state a device file opens in.
     *
     * Off unless captions were left on, which is the same rule the YouTube path
     * follows. Disabling the track type is what makes "off" stick: a container
     * routinely flags one subtitle track as default, and the selector would
     * honour that flag and put subtitles on screen for a file the user opened
     * with captions switched off.
     */
    private fun applyEmbeddedTextDefault() {
        val player = _exoPlayer ?: return
        val wantCaptions = themePreferences.isCaptionsEnabled()
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
            .clearOverridesOfType(C.TRACK_TYPE_TEXT)
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, !wantCaptions)
            .apply {
                // Carries the language across files rather than across formats:
                // with captions on, a folder of dual-language rips keeps
                // landing on the same language instead of on whichever track
                // each file happens to list first.
                if (wantCaptions) {
                    themePreferences.getCaptionLanguageCode()
                        ?.takeIf { it.isNotBlank() }
                        ?.let { setPreferredTextLanguage(it) }
                }
            }
            .build()
    }

    private fun applyTrackOverride(option: PlayerTrackOption, trackType: Int) {
        val player = _exoPlayer ?: return
        val groupIndex = option.id.substringBefore(':').toIntOrNull() ?: return
        val trackIndex = option.id.substringAfter(':').toIntOrNull() ?: return
        val group = player.currentTracks.groups.getOrNull(groupIndex) ?: return
        if (group.type != trackType || trackIndex >= group.length) return

        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
            .setTrackTypeDisabled(trackType, false)
            .setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, trackIndex))
            .build()
        // onTracksChanged republishes the menus with the new selection, but not
        // before the sheet has already redrawn from this tap.
        val mark = { options: List<PlayerTrackOption> ->
            options.map { it.copy(isSelected = it.id == option.id) }
        }
        if (trackType == C.TRACK_TYPE_AUDIO) {
            _audioTracks.value = mark(_audioTracks.value)
        } else {
            _embeddedTextTracks.value = mark(_embeddedTextTracks.value)
        }
    }

    /**
     * Jump to a position in the active queue.
     *
     * Always a forced restart: a playlist can list the same video twice, the
     * index is what addresses the queue, and [startVideo]'s id check would
     * otherwise swallow the jump and leave the queue pointing somewhere the
     * player is not.
     */
    fun playQueueIndex(index: Int, expand: Boolean = true) {
        val active = _queue.value ?: return
        val target = active.videos.getOrNull(index) ?: return
        if (CloudRoom.isFollowing(video = true)) {
            roomPlayback.occurrenceAt(index)?.let { roomTakes(CloudRoom.Ask.SkipTo(it)) }
            return
        }
        _queue.value = active.copy(index = index)
        startVideo(target, forceRestart = true, expand = expand)
    }

    // ---------------- Editing the queue ----------------

    /**
     * Reorder the queue.
     *
     * Nothing is asked of the player: unlike music, video mode holds one media
     * item at a time and reads the next one out of the queue when the current
     * one ends, so the order is only ever consulted at that moment. Moving the
     * playing entry therefore cannot interrupt it.
     */
    /**
     * Keep the playing queue as a local video playlist, the video side of
     * music's "Save queue as playlist". [onSaved] gets the name and how many
     * videos were kept (repeats are dropped; see createWithVideos).
     */
    fun saveQueueAsPlaylist(name: String, onSaved: (savedName: String, count: Int) -> Unit = { _, _ -> }) {
        val videos = _queue.value?.videos.orEmpty()
            .filterNot { com.ivor.ivormusic.data.LocalVideo.isDeviceVideoId(it.videoId) || it.videoId.startsWith("external:") }
        if (videos.isEmpty()) return
        viewModelScope.launch {
            val saved = localVideoPlaylistsRepository.createWithVideos(name, videos) ?: return@launch
            onSaved(name.trim(), saved.second)
        }
    }

    fun moveQueueItem(from: Int, to: Int) {
        val active = _queue.value ?: return
        if (CloudRoom.isFollowing(video = true)) {
            roomPlayback.occurrenceAt(from)?.let { roomTakes(CloudRoom.Ask.Move(it, to - active.index - 1)) }
            return
        }
        _queue.value = active.moved(from, to)
    }

    /**
     * Drop an entry. Refused for the playing entry and for the last one left;
     * see [com.ivor.ivormusic.data.VideoQueue.removedAt].
     */
    fun removeQueueItem(at: Int) {
        val active = _queue.value ?: return
        val video = active.videos.getOrNull(at) ?: return
        if (CloudRoom.isFollowing(video = true)) {
            roomPlayback.occurrenceAt(at)?.let { roomTakes(CloudRoom.Ask.Remove(it)) }
            return
        }
        val next = active.removedAt(at) ?: return
        lastQueueRemoval = QueueRemoval(video, at)
        _queue.value = next
    }

    /** A video just taken out of the queue, kept so the snackbar can put it back. */
    data class QueueRemoval(val video: VideoItem, val at: Int)

    private var lastQueueRemoval: QueueRemoval? = null

    /** Put the last removed video back where it was. */
    fun undoQueueRemoval() {
        val removal = lastQueueRemoval ?: return
        lastQueueRemoval = null
        val active = _queue.value ?: return
        _queue.value = active.withInserted(listOf(removal.video), removal.at)
    }

    /**
     * Add [video] to the queue, either straight after what is playing or at the
     * end.
     *
     * With no queue yet, one is started from the video already playing so the
     * addition has something to be *after* - which is what makes this work from
     * a feed or from search, where there is no playlist in sight. With nothing
     * playing at all there is no "next", so it just plays.
     */
    fun enqueueVideo(video: VideoItem, playNext: Boolean) {
        if (roomTakes(CloudRoom.Ask.Add(listOf(video.toSendItem()), playNext))) return
        val active = _queue.value
        if (active == null) {
            val current = _currentVideo.value
            if (current == null) {
                playVideo(video)
                return
            }
            _queue.value = com.ivor.ivormusic.data.VideoQueue.adHoc(current, listOf(video))
            return
        }
        _queue.value = if (playNext) {
            active.withPlayingNext(listOf(video))
        } else {
            active.withAppended(listOf(video))
        }
    }

    /** Next video in the playlist. No-op at the end of it. */
    fun playNextInQueue() {
        val active = _queue.value ?: return
        if (active.hasNext) playQueueIndex(active.index + 1)
    }

    /**
     * Next for a surface with a single Next button and no room to explain it -
     * the PiP window and the player's previous/next buttons: the playlist's
     * next video, or else the related video autoplay would pick (the filtered
     * list, so nothing marked not interested). A live stream has no up-next.
     * PiP never autoplays into a related video on its own; a tap is a request.
     */
    fun playNextOrRelated(expand: Boolean = true) {
        if (roomTakes(CloudRoom.Ask.Next)) return
        val active = _queue.value
        if (active?.hasNext == true) {
            playQueueIndex(active.index + 1, expand)
            return
        }
        if (_isLive.value) return
        relatedVideos.value.firstOrNull()?.let { playVideo(it, expand = expand) }
    }

    /** Previous video in the playlist. No-op at the start of it. */
    fun playPreviousInQueue(expand: Boolean = true) {
        if (roomTakes(CloudRoom.Ask.Previous)) return
        val active = _queue.value ?: return
        if (active.hasPrevious) playQueueIndex(active.index - 1, expand)
    }

    /**
     * Previous on the player's own buttons. Further than a few seconds into
     * the video, the press restarts it. A second press, already at the start,
     * goes to the previous playlist item when there is one.
     *
     * Restarts with [seekTo], not [playFromBeginning]: that one also forgets
     * the resume point, which is the resume notice's action, not this button's.
     */
    fun playPreviousOrRestart() {
        if (roomTakes(CloudRoom.Ask.Previous)) return
        val position = deferredRestorePositionMs ?: _exoPlayer?.currentPosition ?: _positionMs.value
        if (!_isLive.value &&
            position > com.ivor.ivormusic.data.VideoGestureCustomization.PREVIOUS_RESTART_WINDOW_MS
        ) {
            seekTo(0L)
            return
        }
        playPreviousInQueue(expand = _isExpanded.value)
    }

    /**
     * Previous/next for the system's media controls - the notification, lock
     * screen, headset and Bluetooth buttons. Next matches the PiP window's
     * (the playlist's next, else the related video autoplay would pick);
     * previous is the playlist's only. Neither changes whether the player is
     * open or minimised: a press from the lock screen should not pop the player
     * open behind it, and one from the shade should not collapse it.
     */
    private val sessionQueueControls = object : com.ivor.ivormusic.service.VideoPlaybackService.QueueControls {
        override val canSkipNext: Boolean
            get() = _queue.value?.hasNext == true ||
                (!_isLive.value && relatedVideos.value.isNotEmpty())
        override val canSkipPrevious: Boolean
            get() = _queue.value?.hasPrevious == true
        override fun skipNext() = playNextOrRelated(expand = _isExpanded.value)
        override fun skipPrevious() = playPreviousInQueue(expand = _isExpanded.value)
    }

    /**
     * @param resumePositionMs set by [restoreVideoSession]: seek here once
     * the stream is ready instead of starting from zero.
     * @param resumePaused whether a [resumePositionMs] seek lands paused. True
     * for the cold-process restore - the user decides when to jump back in.
     * @param expand false for a cold-process restore, where popping straight
     * into a fullscreen player would be a jump-scare rather than the "you left
     * this running" cue a mini player gives, and for the mini bar's sideways
     * skip, which changes the video inside the bar and nothing else.
     * @param deferStreamLoad cold-restore-only path which reconstructs player
     * chrome without resolving or preparing media until the user presses Play.
     */
    private fun startVideo(
        video: VideoItem,
        forceRestart: Boolean = false,
        resumePositionMs: Long? = null,
        resumePaused: Boolean = false,
        expand: Boolean = true,
        deferStreamLoad: Boolean = false
    ) {
        CacheManager.setVideoPlaybackActive(VIDEO_CACHE_OWNER, true)
        ensureLocalPlayer()
        if (!forceRestart && _currentVideo.value?.videoId == video.videoId) {
            // A row tap is a play request, not only a navigation request. This
            // matters for a cold-restored session (whose media is deliberately
            // deferred), a paused video, and a video left at the end: merely
            // expanding any of those produces a player that still does not
            // play. playFromExternal handles all three without reloading a
            // source that is already active.
            _isExpanded.value = true
            playFromExternal()
            return
        }
        com.ivor.ivormusic.data.YouTubeRequestLedger.begin("video ${video.videoId}")

        // Capture the outgoing item before any player state is reset. The
        // explicit session restore position wins; ordinary opens use this
        // profile's last meaningful checkpoint for that video.
        saveCurrentVideoResumePosition()
        watchTracker.close()
        watchProfileId = com.ivor.ivormusic.data.ProfileManager.activeProfileId(context)
        val checkpointMs = if (resumePositionMs == null &&
            themePreferences.isSaveVideoHistoryEnabled() && !video.isLive &&
            !video.videoId.startsWith("external:")
        ) {
            videoHistoryRepository.resumePosition(
                video.videoId,
                video.duration.coerceAtLeast(0L) * 1_000L,
            )
        } else {
            null
        }
        val effectiveResumePositionMs = resumePositionMs ?: checkpointMs
        // Only a checkpoint raises the notice. A cold session restore already
        // announces itself by arriving paused in the mini player, and an
        // explicit seek is something the viewer just did.
        _resumedFromMs.value = checkpointMs?.takeIf { it > 0L }

        videoLoader.begin()
        if (!deferStreamLoad) deferredRestorePositionMs = null

        // Decide from the item, not merely from the queue that introduced it.
        // This keeps ad-hoc online items added after an offline download from
        // being mislabeled or having their network features suppressed.
        val localSource = localSourcesById[video.videoId]
        _isLocalPlayback.value = localSource != null

        entrancePending = expand && _currentVideo.value == null
        _currentVideo.value = video
        if (video.isLive) {
            // Live broadcasts have no stable resume position. Clear the VOD
            // watched before this one so it is not resurrected if the process
            // dies while the broadcast is open.
            clearVideoPlaybackSession()
        }
        _isExpanded.value = expand
        _isLoading.value = true
        clearPreviousVideo(video)

        if (deferStreamLoad) {
            showDeferredSession(video, effectiveResumePositionMs)
            return
        }

        // Captions that were on for the last video stay on for this one: the
        // track list is fetched up front rather than waiting for a CC tap.
        // Downloads included; ensureCaptionsLoaded leaves device files alone.
        if (themePreferences.isCaptionsEnabled()) {
            ensureCaptionsLoaded()
        }

        // Publish to the system's media controls. Started here, from a user tap,
        // because a foreground service may not be started from the background;
        // repeat calls once it is up are no-ops.
        _exoPlayer?.let {
            com.ivor.ivormusic.service.VideoPlaybackService.start(context, it, sessionQueueControls)
        }

        if (localSource != null) {
            playLocalSource(video, localSource, effectiveResumePositionMs, resumePaused)
            return
        }

        videoLoader.load(
            video,
            com.ivor.ivormusic.video.VideoResume(effectiveResumePositionMs, resumePaused),
        )
        startWatchTracking()
    }

    /** Nothing of the previous video may survive into this one. */
    private fun clearPreviousVideo(video: VideoItem) {
        clearEnding()
        // Zero the progress for the new video rather than letting the previous
        // one's position sit in the seek bar until the first poll lands.
        resetProgress()
        resetSponsorBlock()
        _availableQualities.value = emptyList()
        _currentQuality.value = null
        _relatedVideos.value = emptyList() // Clear previous related
        _chapters.value = emptyList() // Clear previous chapters
        _seekPreview.value = null // Never show a frame from the previous video
        _captionTracks.value = emptyList() // Clear previous caption tracks
        externalCaptionCues.clear()
        // The previous file's audio and subtitle menus address a Tracks
        // snapshot that is about to be replaced; leaving them up would let a
        // tap apply an override against groups that no longer exist.
        clearSelectableTracks()
        // A dub is chosen per video; the next one opens on its original.
        clearYouTubeAudioTracks()
        _selectedCaption.value = null // Re-applied below when captions are persistently on
        _isCaptionsLoading.value = false
        captionsLoadedForVideoId = null
        captionCuesJob?.cancel()
        _captionCues.value = emptyList()
        _captionTranslationState.value = CaptionTranslationState.IDLE
        _playbackError.value = null // Clear previous error
        hdrQualityToRestoreAfterMini = null
        recovery.onNewVideo()

        // Reset engagement + comments state for the new video
        _engagement.value = null
        _dislikeCount.value = null
        commentThread.clear()
        _isLoggedIn.value = youtubeRepository.isLoggedIn()

        liveSession.reset()
        // Track selection outlives media items, so a height cap picked on a
        // live stream would silently limit the next video too - and on a VOD,
        // where quality is a source swap, that cap is invisible in the UI.
        _exoPlayer?.let { player ->
            player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
                .clearVideoSizeConstraints()
                .setMaxVideoFrameRate(Int.MAX_VALUE)
                .setForceHighestSupportedBitrate(false)
                .build()
        }
        _isLive.value = false
        _liveTargetOffsetMs.value = 0L
        _isPortraitVideo.value = false
        // Carrying the previous video's shape over would size the watch page's
        // box for the wrong video until the first frame of this one decodes -
        // the same snap the parse-time read exists to avoid, just one video
        // late. 16:9 is the right thing to show while the shape is unknown.
        _videoAspectRatio.value = null
        _frameSize.value = 0 to 0

        // Speed carries over like YouTube: the rate the user last picked is
        // re-applied to the next video. Live broadcasts always play at 1x
        // without overwriting the stored VOD rate.
        val rememberedSpeed = if (video.isLive || CloudRoom.isInRoom) {
            1f
        } else {
            themePreferences.getVideoPlaybackSpeed()
        }
        _playbackSpeed.value = rememberedSpeed
        _exoPlayer?.setPlaybackSpeed(rememberedSpeed)
    }

    /** A cold restore's chrome, with no media until the user presses Play. */
    private fun showDeferredSession(video: VideoItem, resumePositionMs: Long?) {
        val position = resumePositionMs?.coerceAtLeast(0L) ?: 0L
        val duration = (video.duration.coerceAtLeast(0L) * 1_000L)
        deferredRestorePositionMs = position
        _positionMs.value = position
        notePlayhead(position)
        _durationMs.value = duration
        _progress.value = if (duration > 0L) {
            (position.toFloat() / duration).coerceIn(0f, 1f)
        } else {
            0f
        }
        _bufferedProgress.value = 0f
        _isPlaying.value = false
        _isBuffering.value = false
        _isLoading.value = false
    }

    /** A device file or download: no network, so it starts here and now. */
    private fun playLocalSource(
        video: VideoItem,
        localSource: LocalPlaybackSource,
        resumePositionMs: Long?,
        resumePaused: Boolean,
    ) {
        watchTracker.close()
        clearVideoPlaybackSession()
        try {
            _exoPlayer?.stop()
            _exoPlayer?.clearMediaItems()
            localSource.aspectRatio?.let { _videoAspectRatio.value = it }
            val localQuality = VideoQuality(
                resolution = localSource.label,
                url = localSource.uri.toString(),
                format = "video/mp4",
                sourceAspectRatio = localSource.aspectRatio,
            )
            _availableQualities.value = listOf(localQuality)
            _currentQuality.value = localQuality
            _seekPreview.value = VideoSeekPreview.local(localSource.uri.toString())
            // Subtitles start off unless the user had captions on, and a
            // container's default-flagged track would otherwise switch them
            // back on by itself the moment the file is read.
            applyEmbeddedTextDefault()
            _exoPlayer?.setMediaItem(nowPlayingMediaItem(localSource.uri.toString()))
            _exoPlayer?.prepare()
            if (resumePositionMs != null && resumePositionMs > 0) {
                _exoPlayer?.let { seekPlayerTo(it, resumePositionMs, precise = true) }
            }
            if (resumePaused) {
                _exoPlayer?.pause()
            } else {
                _exoPlayer?.play()
            }
            _isLoading.value = false
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            _playbackError.value = e
            _isLoading.value = false
        }
        if (isDownloadedVideoId(video.videoId)) {
            viewModelScope.launch {
                val saved = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    downloadedCaptions.chapters(video.videoId)
                }
                if (saved.isNotEmpty() && _currentVideo.value?.videoId == video.videoId &&
                    _chapters.value.isEmpty()
                ) {
                    _chapters.value = saved
                }
            }
        }
        recordLocalWatch(video)
    }

    /** Stream URLs arrived for the video being opened: start it. */
    private fun applyResolvedStreams(
        video: VideoItem,
        result: VideoStreamResult,
        resume: com.ivor.ivormusic.video.VideoResume,
    ) {
        val qualities = result.autoQualities + result.qualities
        _availableQualities.value = qualities
        _seekPreview.value = result.seekPreview
        // Held now, published once a quality is loaded: the menu depends on
        // that quality being a split pair.
        youtubeAudioTracks = result.audioTracks
        _isLive.value = qualities.any { it.isLive }
        if (_isLive.value) {
            // Some entry points do not know a broadcast is live until its
            // stream qualities arrive. Remove any prior snapshot once that
            // verdict is definitive.
            clearVideoPlaybackSession()
        }
        // Before the first frame: the stream dimensions are the only shape
        // signal there is, and both the vertical live layout and the watch
        // page's video box are sized from it.
        qualities.firstNotNullOfOrNull { it.sourceAspectRatio }?.let { ratio ->
            _videoAspectRatio.value = ratio
            if (ratio < 1f) _isPortraitVideo.value = true
        }
        if (_isLive.value) liveSession.startViewerCount(video.videoId)

        if (qualities.isEmpty()) {
            // No second extraction here. The old "legacy stream URL" fallback
            // ran a whole NewPipe fetchPage (about seven requests) again
            // straight after the resolver had failed, so it failed the same
            // way - and it could not add anything when extraction succeeded,
            // because every muxed URL it picked from is already in that ladder.
            _playbackError.value = Exception("Unable to load video stream")
            _isLoading.value = false
            return
        }
        loadQuality(pickDefaultQuality(qualities))
        seekAndResumeAfterLoad(resume.positionMs, resume.paused)
    }

    /** The one `/next` for this video arrived. */
    private fun applyWatchNext(watchNext: com.ivor.ivormusic.data.WatchNextData) {
        _engagement.value = watchNext.engagement
        if (watchNext.updatedVideoItem != null) {
            val wasNameless = _currentVideo.value?.title.isNullOrBlank()
            _currentVideo.value = watchNext.updatedVideoItem
            // A video opened from a shared link starts out nameless - give the
            // lock screen and shade the real title now that there is one.
            // Deliberately only for that case: every other entry point already
            // carries a title, and touching the media item is not worth it just
            // to swap a thumbnail size.
            if (wasNameless) refreshNowPlayingMetadata()
        }
        if (watchNext.relatedVideos.isNotEmpty()) {
            _relatedVideos.value = watchNext.relatedVideos
        }
        // A download played offline may already show its saved chapters; an
        // answer without any does not take them away.
        if (watchNext.chapters.isNotEmpty() || !_isLocalPlayback.value) {
            _chapters.value = watchNext.chapters
        }
        // Opening the chat panel now costs one poll instead of a second
        // watch-next round trip plus its parse.
        liveSession.setChatContinuation(watchNext.liveChatContinuation)
    }

    private fun startWatchTracking() {
        _exoPlayer?.let { player -> watchTracker.start(player, { _currentVideo.value }) }
    }

    private fun recordLocalWatch(video: VideoItem) {
        if (!video.videoId.startsWith("external:")) startWatchTracking()
    }

    /**
     * Seek-and-resume tail shared by every load path.
     */
    private fun seekAndResumeAfterLoad(resumePositionMs: Long?, resumePaused: Boolean) {
        val player = _exoPlayer ?: run {
            _isLoading.value = false
            return
        }
        if (resumePositionMs != null && resumePositionMs > 0) {
            seekPlayerTo(player, resumePositionMs, precise = true)
        }
        if (resumePaused) {
            player.pause()
        } else {
            // Force play: override any previous paused state, matching the
            // local path's behaviour on a fresh open.
            player.play()
        }
        _isLoading.value = false
    }

    /**
     * Pick the starting quality from the Settings preference for the current
     * network (Wi-Fi vs mobile data). Fresh pref read because Settings toggles
     * through its own ThemePreferences instance. Capped before anything else,
     * so Auto and an explicit 4K preference both land on the best rung this
     * panel can show. Never empty, so the pick is always safe.
     */
    private fun pickDefaultQuality(qualities: List<VideoQuality>): VideoQuality =
        com.ivor.ivormusic.video.core.pickStartingVideoQuality(
            capped = localVideoQualityOptions(qualities).cappedAtHeight(deviceQualityCap),
            preferred = themePreferences.getDefaultVideoQuality(),
            isExpanded = _isExpanded.value,
        )

    /**
     * Build the media source for [quality].
     *
     * Captions are not part of it. They used to be sideloaded here as a text
     * track, which made every CC toggle a media-source rebuild: the video and
     * audio were torn down and refetched from the network just to add or drop a
     * subtitle. Koda renders cues itself instead - see [setCaptionTrack] - so
     * this only ever deals with video and audio.
     */
    private fun loadQuality(quality: VideoQuality) {
        _currentQuality.value = quality

        if (quality.isLive) {
            // The whole ladder is one manifest, so the cap has to be applied
            // alongside preparing it - loadQuality is the only entry point that
            // runs for the initial pick.
            applyLiveQualityCap(quality)
        }

        if (quality.isDASH) {
            // Adaptive manifest - hand it to the player and let its MediaSource
            // factory build the DASH/HLS source, no merging needed.
            _exoPlayer?.setMediaItem(
                nowPlayingMediaItem(quality.url)
                    .buildUpon()
                    .setMimeType(adaptiveMimeType(quality))
                    .build()
            )
        } else {
            val dataSourceFactory = streamDataSourceFactory
            // A chosen dub replaces only the audio half. Its URL carries its
            // own xtags, so it caches under its own key beside the original.
            val dub = if (quality.audioUrl != null && !_isLocalPlayback.value) selectedDub() else null
            val audioUrl = dub?.url ?: quality.audioUrl
            val primarySource = if (audioUrl != null) {
                // Non-DASH with separate audio - use MergingMediaSource.
                // adjustPeriodTimeOffsets aligns the two tracks' start offsets,
                // preventing A/V desync when they don't begin at the same time.
                // The merged source reports the *video* item's MediaItem, which
                // is why the metadata rides on that one.
                val videoSource = if (quality.renditions.isNotEmpty()) {
                    val videoId = _currentVideo.value?.videoId
                    com.ivor.ivormusic.video.adaptiveVideoSource(
                        renditions = quality.renditions,
                        mediaItem = nowPlayingMediaItem(quality.url),
                        dataSourceFactory = dataSourceFactory,
                    ) { rendition ->
                        videoId?.let {
                            videoPlaybackCacheKey(
                                videoId = it,
                                stream = VideoPlaybackCacheStream.VIDEO,
                                sourceUrl = rendition.url,
                                fallbackVariant = "${rendition.label}-${rendition.codecs}",
                            )
                        }
                    }
                } else {
                    ProgressiveMediaSource.Factory(dataSourceFactory)
                        .createMediaSource(
                            cachedProgressiveMediaItem(
                                uri = quality.url,
                                stream = VideoPlaybackCacheStream.VIDEO,
                                fallbackVariant = quality.cacheVariant,
                            )
                        )
                }
                val audioSource = ProgressiveMediaSource.Factory(dataSourceFactory)
                    .createMediaSource(
                        cachedProgressiveMediaItem(
                            uri = audioUrl,
                            stream = VideoPlaybackCacheStream.AUDIO,
                            fallbackVariant = dub?.let { "audio-${it.id}" } ?: "original-audio",
                            includeNowPlayingMetadata = false,
                        )
                    )
                MergingMediaSource(true, videoSource, audioSource)
            } else {
                ProgressiveMediaSource.Factory(dataSourceFactory)
                    .createMediaSource(
                        cachedProgressiveMediaItem(
                            uri = quality.url,
                            stream = VideoPlaybackCacheStream.MUXED,
                            fallbackVariant = quality.cacheVariant,
                        )
                    )
            }

            _exoPlayer?.setMediaSource(primarySource)
        }
        _exoPlayer?.prepare()
    }

    /**
     * A [MediaItem] for [uri] carrying the current video's title, channel and
     * thumbnail.
     *
     * Without this the player has no metadata at all, and the lock screen /
     * shade / Bluetooth display that [com.ivor.ivormusic.service.VideoPlaybackService]
     * publishes would be a blank card with transport buttons on it. The artwork
     * URI is loaded by Media3's own bitmap loader, so no bitmap work happens
     * here.
     */
    private fun nowPlayingMediaItem(uri: String): MediaItem {
        val video = _currentVideo.value
        val builder = MediaItem.Builder().setUri(uri)
        if (video != null) {
            builder.setMediaId(video.videoId)
            builder.setMediaMetadata(
                androidx.media3.common.MediaMetadata.Builder()
                    .setTitle(video.title.takeIf { it.isNotBlank() })
                    .setArtist(video.channelName.takeIf { it.isNotBlank() })
                    .setArtworkUri(video.thumbnailUrl?.let { android.net.Uri.parse(it) })
                    .setIsBrowsable(false)
                    .setIsPlayable(true)
                    .build()
            )
        }
        return builder.build()
    }

    /**
     * Progressive item whose cache identity survives googlevideo URL refreshes.
     *
     * Split video/audio sources must never share one key: their byte offsets
     * describe different files. The rendition's itag normally distinguishes
     * qualities; [fallbackVariant] covers the rare provider URL without one.
     */
    private fun cachedProgressiveMediaItem(
        uri: String,
        stream: VideoPlaybackCacheStream,
        fallbackVariant: String,
        includeNowPlayingMetadata: Boolean = true,
    ): MediaItem {
        val item = if (includeNowPlayingMetadata) {
            nowPlayingMediaItem(uri)
        } else {
            MediaItem.fromUri(uri)
        }
        val videoId = _currentVideo.value?.videoId ?: return item
        return item.buildUpon()
            .setCustomCacheKey(
                videoPlaybackCacheKey(
                    videoId = videoId,
                    stream = stream,
                    sourceUrl = uri,
                    fallbackVariant = fallbackVariant,
                )
            )
            .build()
    }

    private val VideoQuality.cacheVariant: String
        get() = listOfNotNull(resolution, format, codec)
            .joinToString("-")

    /**
     * Push freshly-learned title/channel into the already-playing media item.
     *
     * Only matters for the shared-link path, which starts playback from a video
     * id alone and so hands the session a nameless card until watch-next lands.
     * [Player.replaceMediaItem] is metadata-only here - the URI is untouched, so
     * every source type in use reports it can update in place and playback is
     * not interrupted. Guarded anyway: a wrong guess would rebuild the source
     * and cost a rebuffer, which is never worth a caption.
     */
    private fun refreshNowPlayingMetadata() {
        val player = _exoPlayer ?: return
        if (player.mediaItemCount != 1) return
        val current = player.currentMediaItem ?: return
        val uri = current.localConfiguration?.uri?.toString() ?: return
        val metadata = nowPlayingMediaItem(uri).mediaMetadata
        if (metadata == current.mediaMetadata) return
        try {
            // buildUpon rather than a fresh item: the URI, MIME type and cache
            // key all have to stay byte-identical for the update to be seamless.
            player.replaceMediaItem(0, current.buildUpon().setMediaMetadata(metadata).build())
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            KLog.w("VideoPlayerVM", "Could not refresh now-playing metadata", e)
        }
    }

    /**
     * MIME for an adaptive quality. Both DASH and HLS entries arrive with
     * isDASH set and are told apart only by [VideoQuality.format], so pinning
     * MPD unconditionally would make the factory build a DashMediaSource for an
     * m3u8 playlist and fail the load - which is what every live stream gets.
     */
    private fun adaptiveMimeType(quality: VideoQuality): String =
        if (quality.format.equals("HLS", ignoreCase = true)) MimeTypes.APPLICATION_M3U8
        else MimeTypes.APPLICATION_MPD

    fun setQuality(quality: VideoQuality) {
        // Live renditions all live in the manifest that is already playing, so
        // switching is a track-selector cap rather than a new media source: no
        // re-prepare, no rebuffer, and ABR keeps adapting underneath the cap.
        // Rebuilding the source here would also drop the viewer back to the
        // live edge and throw away the DVR buffer.
        if (quality.isLive) {
            _currentQuality.value = quality
            applyLiveQualityCap(quality)
            return
        }
        reloadPreservingPosition(quality)
    }

    /**
     * Constrain the video track to [quality]'s height, or lift the constraint
     * for the "Auto" entry.
     *
     * The height cap alone is only a ceiling - ABR would still be free to sit
     * two rungs below it, so picking "1080p60" could visibly play 480p. Pairing
     * it with forceHighestSupportedBitrate makes an explicit pick behave like a
     * pin (always the best track that fits the cap) while Auto stays adaptive,
     * which is the split users expect from the menu.
     *
     * buildUpon() so this composes with the video-track suspend/restore in
     * [onEnterBackground] / [onEnterForeground] instead of overwriting it.
     */
    /**
     * Read the player's own target live offset out of [timeline].
     *
     * `Timeline.Window.liveConfiguration` is what HlsMediaSource publishes
     * after every playlist load, so this follows a manifest that changes its
     * hold-back mid-broadcast rather than pinning the opening value. A window
     * that is not live, or a source that declares no target, leaves it at zero.
     */
    private fun updateLiveTargetOffset(timeline: Timeline) {
        val index = _exoPlayer?.currentMediaItemIndex ?: 0
        if (timeline.isEmpty || index !in 0 until timeline.windowCount) {
            _liveTargetOffsetMs.value = 0L
            return
        }
        val window = timeline.getWindow(index, liveTimelineWindow)
        val target = window.liveConfiguration?.targetOffsetMs ?: C.TIME_UNSET
        _liveTargetOffsetMs.value =
            if (window.isLive() && target != C.TIME_UNSET) target.coerceAtLeast(0L) else 0L
    }

    private fun applyLiveQualityCap(quality: VideoQuality) {
        val player = _exoPlayer ?: return
        val height = quality.resolution.takeWhile { it.isDigit() }.toIntOrNull() ?: 0
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
            .apply {
                when {
                    // A rung read off the manifest knows its real frame, so a
                    // vertical 720x1280 "720p" caps at that frame rather than at
                    // a 720px height that would drop it two rungs.
                    quality.width > 0 && quality.height > 0 ->
                        setMaxVideoSize(quality.width, quality.height)
                    height > 0 -> setMaxVideoSize(Int.MAX_VALUE, height)
                    else -> clearVideoSizeConstraints()
                }
                // Without this, pinning "1080p" beside a 1080p60 rung would
                // let forceHighestSupportedBitrate pick the 60fps one.
                setMaxVideoFrameRate(
                    if (height > 0 && quality.frameRate > 0) quality.frameRate.coerceAtLeast(30)
                    else Int.MAX_VALUE
                )
                setForceHighestSupportedBitrate(height > 0)
            }
            .build()
    }

    /**
     * Rebuild the media source for a new quality while keeping the current
     * playback position. Only quality switches and caption changes need this -
     * both players take the same route: capture the active position, load,
     * seek back on READY.
     */
    private fun reloadPreservingPosition(quality: VideoQuality) {
        val player = _exoPlayer ?: return
        val position = player.currentPosition

        // Remove any existing quality change listener to prevent leaks
        qualityChangeListener?.let { player.removeListener(it) }

        loadQuality(quality)

        // Wait for player to be ready before seeking to preserved position
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_READY) {
                    seekPlayerTo(player, position, precise = true)
                    player.removeListener(this)
                    qualityChangeListener = null
                }
            }
        }
        qualityChangeListener = listener
        player.addListener(listener)
    }

    /** Load the caption track list for the current video, once, on demand. */
    fun ensureCaptionsLoaded() {
        val video = _currentVideo.value ?: return
        // A device file's subtitles are the tracks inside it, read by the
        // player. A download is a YouTube video played from disk: its captions
        // are the ones saved beside it when it was downloaded.
        val isDownload = _isLocalPlayback.value && isDownloadedVideoId(video.videoId)
        if (_isLocalPlayback.value && !isDownload) return
        if (captionsLoadedForVideoId == video.videoId) return
        // Claimed before the request, so a second call while this one is in
        // flight does not start another; a failure below gives it back.
        captionsLoadedForVideoId = video.videoId
        _isCaptionsLoading.value = true
        viewModelScope.launch {
            try {
                val saved = if (isDownload) {
                    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                        downloadedCaptions.tracks(video.videoId)
                    }
                } else emptyList()
                // Opening a video with captions on asks for them alongside the
                // stream, and the stream's own /player response carries the
                // tracklist. Asked first, the cache was empty and a second
                // /player went out for the same list (seen in YTRequests,
                // September 2026). Bounded, because a deferred session never
                // loads its streams; the request then goes out as before.
                if (saved.isEmpty() && !_isLocalPlayback.value) {
                    kotlinx.coroutines.withTimeoutOrNull(CAPTIONS_STREAM_WAIT_MS) {
                        videoLoader.streamsSettled.first { it == video.videoId }
                    }
                }
                // A download made before captions were kept has none saved;
                // with a connection the live list still works for it.
                val tracks = saved.ifEmpty { youtubeRepository.getCaptionTracks(video.videoId) }
                // Ignore stale results if the user switched videos meanwhile
                if (_currentVideo.value?.videoId == video.videoId) {
                    // A file picked while the list was loading stays on it.
                    _captionTracks.value = tracks +
                        _captionTracks.value.filter { it.baseUrl in externalCaptionCues }
                    if (themePreferences.isCaptionsEnabled() && _selectedCaption.value == null) {
                        restoreSavedCaptionTrack(tracks)
                    }
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                // Allow a retry on the next call instead of permanently
                // marking this video as caption-loaded.
                if (_currentVideo.value?.videoId == video.videoId) {
                    captionsLoadedForVideoId = null
                }
            } finally {
                if (_currentVideo.value?.videoId == video.videoId) {
                    _isCaptionsLoading.value = false
                }
            }
        }
    }

    /**
     * Re-apply the persisted caption choice to a fresh track list: the exact
     * language first, then the same base language in another region ("en" vs
     * "en-US" or an auto-generated track), then whatever the video offers.
     * A video with no tracks simply leaves captions off.
     */
    private fun restoreSavedCaptionTrack(tracks: List<CaptionTrack>) {
        val wanted = themePreferences.getCaptionLanguageCode()
        val match = tracks.firstOrNull { it.languageCode == wanted }
            ?: tracks.firstOrNull {
                wanted != null && it.languageCode.substringBefore('-') == wanted.substringBefore('-')
            }
            ?: tracks.firstOrNull()
        match?.let { setCaptionTrack(it) }
    }

    /**
     * Select a caption track, or null to turn captions off.
     *
     * The choice is persisted: the on/off state and the track's language come
     * back on the next video, so a user who watches subtitled does not tap CC
     * every time. [startVideo] re-applies the saved language once the new
     * video's tracks arrive.
     *
     * The playback pipeline is deliberately untouched here. Captions used to be
     * a text track merged into the media source, so switching them rebuilt that
     * source: playback re-prepared and its active sample buffer was discarded.
     * Cues are fetched and parsed on their own instead, and the overlay draws
     * them over the video surface, which makes the CC toggle instant and free
     * no matter how many times it is pressed, including when disk caching is off.
     */
    fun setCaptionTrack(track: CaptionTrack?) {
        val previous = _selectedCaption.value
        if (previous == track) return
        if (track?.translatedTo != null && previous?.translatedTo == null) {
            captionsBeforeTranslation = previous to _captionCues.value
        }
        _selectedCaption.value = track
        // A file picked for one video is not a language to look for on the
        // next, so it leaves the remembered choice as it was.
        val external = track?.let { externalCaptionCues[it.baseUrl] }
        if (external == null) {
            themePreferences.setCaptionsEnabled(track != null)
            themePreferences.setCaptionLanguageCode(track?.languageCode)
        }

        captionCuesJob?.cancel()
        _captionTranslationState.value = CaptionTranslationState.IDLE
        if (track == null) {
            _captionCues.value = emptyList()
            return
        }
        if (external != null) {
            // Only one subtitle source draws at a time.
            if (_embeddedTextTracks.value.any { it.isSelected }) setEmbeddedTextTrack(null)
            _captionCues.value = external
            return
        }
        if (track.translatedTo != null) {
            captionCuesJob = viewModelScope.launch { showTranslation(track, track.translatedTo) }
            return
        }
        captionCuesJob = viewModelScope.launch {
            // Saved beside a download, or fetched: the store answers null for
            // a track that is not one of its own.
            val cues = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                downloadedCaptions.cues(track)
            }
                ?: youtubeRepository.getCaptionCues(track)
            // Ignore a load the user has already switched away from
            if (_selectedCaption.value == track) {
                _captionCues.value = cues
                if (cues.isEmpty()) {
                    KLog.w(
                        "VideoPlayerVM",
                        "Caption track ${track.languageCode} produced no cues"
                    )
                }
            }
        }
    }

    /**
     * Show this video's captions machine translated into [language].
     *
     * For this video only: [setCaptionTrack] remembers the original track's
     * language, so the next video opens on real captions and nothing is
     * translated that nobody asked for.
     */
    fun translateCaptions(language: String) {
        val source = captionTranslationSource(_captionTracks.value, _selectedCaption.value) ?: return
        themePreferences.setCaptionTranslationLanguage(language)
        setCaptionTrack(source.copy(translatedTo = language))
    }

    /**
     * What was showing when a translation was picked, for when it fails: the
     * track with its cues, or null for captions off.
     */
    private var captionsBeforeTranslation: Pair<CaptionTrack?, List<VttCue>> = null to emptyList()

    /**
     * The captions already on screen stay until the first translated ones
     * arrive, and come back if none do.
     */
    private suspend fun showTranslation(track: CaptionTrack, language: String) {
        _captionTranslationState.value = CaptionTranslationState.WORKING
        try {
            captionTranslation.cues(track, language) { _exoPlayer?.currentPosition ?: 0L }.collect { cues ->
                _captionCues.value = cues
                _captionTranslationState.value = CaptionTranslationState.IDLE
            }
        } catch (e: com.ivor.ivormusic.video.CaptionTranslationException) {
            if (_selectedCaption.value != track) return
            val (before, cues) = captionsBeforeTranslation
            if (before == null || cues.isEmpty()) {
                setCaptionTrack(before)
            } else {
                // Put back as they were rather than fetched again: whatever
                // stopped the translation would stop that too.
                _selectedCaption.value = before
                _captionCues.value = cues
                if (before.baseUrl !in externalCaptionCues) {
                    themePreferences.setCaptionLanguageCode(before.languageCode)
                }
            }
            _captionTranslationState.value = CaptionTranslationState.FAILED
        }
    }

    /** Where the comments were when a commenter's channel was opened from them. */
    data class CommentsReturn(
        val videoId: String,
        val firstVisibleItem: Int,
        val firstVisibleItemOffset: Int,
    )

    private var commentsReturn: CommentsReturn? = null

    val isLeavingComments: Boolean get() = commentsReturn != null

    fun leaveCommentsAt(firstVisibleItem: Int, firstVisibleItemOffset: Int) {
        commentsReturn = _currentVideo.value?.let {
            CommentsReturn(it.videoId, firstVisibleItem, firstVisibleItemOffset)
        }
    }

    /** The place left in the comments of the video playing now, once. */
    fun takeCommentsReturn(): CommentsReturn? {
        val left = commentsReturn
        commentsReturn = null
        return left?.takeIf { it.videoId == _currentVideo.value?.videoId }
    }

    /**
     * Back from a commenter's channel: reopens the player on the comments,
     * unless another video started in the meantime. That one keeps its place.
     */
    fun returnToComments() {
        if (commentsReturn?.videoId == _currentVideo.value?.videoId) {
            setExpanded(true)
        } else {
            commentsReturn = null
        }
    }

    fun setExpanded(expanded: Boolean) {
        if (_isExpanded.value == expanded) return
        _isExpanded.value = expanded
        if (_isLocalPlayback.value || _isLive.value) return

        val current = _currentQuality.value ?: return
        if (!expanded && current.isHdr) {
            val fallback = bestSdrFallback(localVideoQualityOptions(_availableQualities.value), current)
                ?: return
            hdrQualityToRestoreAfterMini = current
            reloadPreservingPosition(fallback)
            return
        }

        if (expanded && !current.isHdr) {
            val remembered = hdrQualityToRestoreAfterMini ?: return
            hdrQualityToRestoreAfterMini = null
            if (!themePreferences.isPreferHdrEnabled()) return
            val restored = localVideoQualityOptions(_availableQualities.value).firstOrNull {
                it.isHdr && it.resolution == remembered.resolution &&
                    it.dynamicRange == remembered.dynamicRange
            } ?: return
            reloadPreservingPosition(restored)
        }
    }

    fun closePlayer() {
        // Put away, not left: the room waits until they join in again.
        if (CloudRoom.isFollowing(video = true)) CloudRoom.putAway()
        clearEnding()
        watchTracker.close()
        cancelSleepTimer()
        saveCurrentVideoResumePosition()
        _resumedFromMs.value = null
        // Remove quality change listener to prevent leaks if player closed before STATE_READY
        qualityChangeListener?.let { _exoPlayer?.removeListener(it) }
        qualityChangeListener = null
        _exoPlayer?.stop()
        progressJob?.cancel()
        progressJob = null
        hdrQualityToRestoreAfterMini = null
        // Track selection outlives media items: a player closed while the video
        // track is suspended would come back audio-only on the next video.
        onEnterForeground()
        liveSession.stop()
        _currentVideo.value = null
        _queue.value = null
        deferredRestorePositionMs = null
        leaveLocalPlayback()
        _isExpanded.value = false
        // Nothing is playing any more, so nothing should be on the lock screen.
        com.ivor.ivormusic.service.VideoPlaybackService.stop(context)
        // Whatever opens next - even this same video - gets a fresh chance.
        frameInterpolation.reset()
        // Smooth motion and video shaders can only be added or removed by
        // building a new player, and this is the one moment nothing holds the
        // old one: the session is gone (just above) and the overlay disposes
        // its views with the video.
        if (_exoPlayer != null && (
            playerHasInterpolation != frameInterpolationWanted() ||
                _playerHasVideoShaders.value != videoShadersWanted()
            )
        ) {
            _exoPlayer?.release()
            _exoPlayer = null
            playerHasInterpolation = false
            _playerHasVideoShaders.value = false
        }
        // An explicit close means "I'm done with this video" - the opposite
        // of what the resume snapshot is for, so it must not reappear next
        // launch.
        clearVideoPlaybackSession()
        CacheManager.setVideoPlaybackActive(VIDEO_CACHE_OWNER, false)
    }

    fun togglePlayPause() {
        if (roomTakes(CloudRoom.Ask.Toggle)) return
        deferredRestorePositionMs?.let { position ->
            val video = _currentVideo.value ?: return
            startVideo(
                video = video,
                forceRestart = true,
                resumePositionMs = position,
                resumePaused = false,
                expand = _isExpanded.value
            )
            return
        }
        val player = _exoPlayer ?: return
        if (_isPlaying.value) {
            player.pause()
        } else {
            CacheManager.setVideoPlaybackActive(VIDEO_CACHE_OWNER, true)
            // After autoplay deliberately stops at the end, Play means replay
            // this video. ExoPlayer does not leave STATE_ENDED on play() alone.
            if (player.playbackState == Player.STATE_ENDED) {
                player.seekToDefaultPosition()
            }
            player.play()
        }
    }

    /**
     * Skip [deltaMs] from the current position, clamped to the media.
     *
     * Lives here rather than in the player UI because the same step is driven
     * from outside the composition too - the Picture-in-Picture window's
     * RemoteActions have no other way to reach the player.
     */
    fun seekBy(deltaMs: Long) {
        _resumedFromMs.value = null
        if (CloudRoom.isFollowing(video = true)) {
            val player = _exoPlayer ?: return
            val end = player.duration.takeIf { it > 0 } ?: Long.MAX_VALUE
            roomTakes(CloudRoom.Ask.Seek((player.currentPosition + deltaMs).coerceIn(0L, end)))
            return
        }
        deferredRestorePositionMs?.let { restoredPosition ->
            val duration = _durationMs.value.takeIf { it > 0L } ?: Long.MAX_VALUE
            val position = (restoredPosition + deltaMs).coerceIn(0L, duration)
            deferredRestorePositionMs = position
            _positionMs.value = position
            notePlayhead(position)
            _progress.value = if (duration != Long.MAX_VALUE) {
                (position.toFloat() / duration).coerceIn(0f, 1f)
            } else {
                0f
            }
            return
        }
        val player = _exoPlayer ?: return
        val duration = player.duration
        val upperBound = if (duration > 0) duration else Long.MAX_VALUE
        seekPlayerTo(player, (player.currentPosition + deltaMs).coerceIn(0L, upperBound), precise = false)
    }

    /**
     * Seek, choosing how exactly the player has to land on [positionMs].
     *
     * ExoPlayer seeks exactly by default: it starts decoding at the sync sample
     * before the target and discards every frame up to it, so a scrub into a
     * 1080p60 stream with a multi-second GOP decodes hundreds of frames nobody
     * ever sees before the first visible one. That cost is paid whether the
     * bytes came from the sample queue, the disk cache or the network, which is
     * why a scrub into already-buffered video could still sit on a spinner.
     * CLOSEST_SYNC renders the nearest keyframe instead.
     *
     * The trade is landing up to half a GOP from the requested millisecond.
     * That is invisible dragging a seek bar and wrong for anything addressing a
     * specific moment - a chapter start, a comment's timestamp, the position a
     * session or a quality switch is being restored to - so those pass
     * [precise] and keep exact seeking.
     */
    /**
     * Draw the paused frame again once a new surface has its size, when the
     * effect graph is installed (Smooth motion, video shaders or both), and
     * when a shader setting changes under a paused video.
     *
     * The graph draws at the output surface's size, and a view taking the
     * surface over (the mini bar handing to the page, fullscreen back to
     * portrait) reaches it before its size does: the paused frame is drawn at
     * the size the last surface had, a small picture in the bottom-left corner
     * (GL's origin), and nothing draws again until playback resumes. Media3's
     * own redraw (`VideoFrameProcessor.REDRAW`) needs a replayable frame cache
     * that playback never builds, and throws without one [verified September
     * 2026 against the 1.11.0 bytecode], so an exact seek to where playback
     * already is renders the frame afresh. Settled briefly, because a
     * hand-off reports sizes in a burst. Playing needs nothing: the next frame
     * is drawn at the new size.
     */
    private fun redrawPausedFrameThroughGraph() {
        // [scar, October 2026] This asked for Smooth motion alone, so a player
        // carrying only the shader stage went fullscreen while paused with its
        // frame still drawn at the portrait surface's size: a small rectangle
        // in one corner until Play.
        if (!playerHasEffectGraph()) return
        graphRedrawJob?.cancel()
        graphRedrawJob = viewModelScope.launch {
            delay(GRAPH_REDRAW_SETTLE_MS)
            val player = _exoPlayer ?: return@launch
            if (player.isPlaying || player.playbackState != Player.STATE_READY ||
                player.isCurrentMediaItemLive
            ) {
                return@launch
            }
            seekPlayerTo(player, player.currentPosition, precise = true)
        }
    }

    private fun seekPlayerTo(player: Player, positionMs: Long, precise: Boolean) {
        (player as? ExoPlayer)?.setSeekParameters(
            if (precise) SeekParameters.EXACT else SeekParameters.CLOSEST_SYNC
        )
        player.seekTo(positionMs)
    }

    /** Absolute seek which also works before a restored session has loaded media. */
    fun seekTo(positionMs: Long, precise: Boolean = false) {
        _resumedFromMs.value = null
        if (roomTakes(CloudRoom.Ask.Seek(positionMs))) return
        deferredRestorePositionMs?.let {
            val duration = _durationMs.value.takeIf { value -> value > 0L } ?: Long.MAX_VALUE
            val position = positionMs.coerceIn(0L, duration)
            deferredRestorePositionMs = position
            _positionMs.value = position
            notePlayhead(position)
            _progress.value = if (duration != Long.MAX_VALUE) {
                (position.toFloat() / duration).coerceIn(0f, 1f)
            } else {
                0f
            }
            return
        }
        val position = positionMs.coerceAtLeast(0L)
        notePlayhead(position)
        _exoPlayer?.let { seekPlayerTo(it, position, precise) }
    }

    /** Land the player's skip increment, and the notification icons, on [stepMs]. */
    private fun applySeekIncrement(stepMs: Long) {
        val player = _exoPlayer ?: return
        player.setSeekBackIncrementMs(stepMs)
        player.setSeekForwardIncrementMs(stepMs)
        com.ivor.ivormusic.service.VideoPlaybackService.refreshSeekButtons()
    }

    /** Remember whether Previous would restart, and only when that answer changes. */
    private fun notePlayhead(positionMs: Long) {
        val restarts = positionMs >
            com.ivor.ivormusic.data.VideoGestureCustomization.PREVIOUS_RESTART_WINDOW_MS
        if (_previousRestartsVideo.value != restarts) _previousRestartsVideo.value = restarts
    }

    /**
     * The last zoom chosen, by video id. Kept here as well as in the history
     * store so minimizing and coming back holds the zoom where nothing may be
     * written: incognito, history off, and one-off external files.
     */
    private var chosenZoom: Pair<String, Boolean>? = null

    /** Whether [videoId] opens zoomed to fill, as it was last watched. */
    fun isZoomedToFill(videoId: String?): Boolean {
        if (videoId == null) return false
        chosenZoom?.let { (id, zoomed) -> if (id == videoId) return zoomed }
        return videoHistoryRepository.isZoomedToFill(videoId)
    }

    fun setZoomedToFill(videoId: String?, zoomed: Boolean) {
        if (videoId == null) return
        chosenZoom = videoId to zoomed
        if (!videoId.startsWith("external:")) {
            videoHistoryRepository.saveZoomedToFill(videoId, zoomed)
        }
    }

    /** The viewer has read the resume notice and wants it gone. */
    fun dismissResumeNotice() {
        _resumedFromMs.value = null
    }

    /**
     * Undo an automatic resume.
     *
     * The stored checkpoint is dropped as well as seeked away from: asking to
     * watch this video from the start and then being dropped back into the
     * middle on the next open would make the notice's only action useless.
     */
    fun playFromBeginning() {
        _currentVideo.value?.videoId?.let(videoHistoryRepository::clearResumePosition)
        // seekTo already dismisses the notice and knows how to move a restored
        // session that has not resolved its media yet.
        seekTo(0L, precise = true)
    }

    /** Pause without closing the player (music or Shorts playback started). */
    fun pause() {
        // Standing down for other playback is this phone's pause, not the room's.
        if (CloudRoom.isFollowing(video = true)) {
            CloudRoom.pauseHere()
            return
        }
        _exoPlayer?.pause()
    }

    /** External play/pause entry points (the system PiP window's buttons). */
    fun playFromExternal() {
        if (roomTakes(CloudRoom.Ask.Play)) return
        deferredRestorePositionMs?.let { position ->
            val video = _currentVideo.value ?: return
            startVideo(
                video = video,
                forceRestart = true,
                resumePositionMs = position,
                resumePaused = false,
                expand = _isExpanded.value
            )
            return
        }
        val player = _exoPlayer ?: return
        if (player.playbackState == Player.STATE_ENDED) player.seekToDefaultPosition()
        player.play()
    }

    // ---------------- Save to playlist / Watch Later ----------------

    /** Load the user's YouTube playlists for the save sheet. Requires login. */
    fun loadVideoPlaylists(force: Boolean = false) {
        if (_isVideoPlaylistsLoading.value) return
        if (_videoPlaylists.value.isNotEmpty() && !force) return
        viewModelScope.launch {
            _isVideoPlaylistsLoading.value = true
            try {
                _videoPlaylists.value = youtubeRepository.getVideoPlaylists()
            } finally {
                _isVideoPlaylistsLoading.value = false
            }
        }
    }

    /**
     * Add a video to a playlist. Reports the outcome on the main thread so the
     * save sheet can show inline feedback.
     *
     * Same three-way routing as `HomeViewModel.addVideoToPlaylist`: a device
     * playlist, the device's Watch Later while signed out, or the account.
     * Duplicated rather than shared because the two ViewModels have no common
     * base and no DI to hand one an instance of the other; the store underneath
     * is process-wide, so both see the same list either way.
     */
    /** Account playlists holding the video a save sheet is open on. */
    private val videoPlaylistMembership =
        com.ivor.ivormusic.data.PlaylistMembership(youtubeRepository, viewModelScope)
    val accountPlaylistsContainingVideo: StateFlow<Set<String>> = videoPlaylistMembership.containing

    /** One account lookup per sheet open. */
    fun loadVideoPlaylistMembership(videoId: String) = videoPlaylistMembership.load(videoId)

    /** Untick a video in the save sheet; the mirror of adding it. */
    fun removeVideoFromPlaylist(playlistId: String, video: VideoItem, onResult: (Boolean) -> Unit) {
        viewModelScope.launch {
            val local = com.ivor.ivormusic.data.LocalVideoPlaylistsRepository
            val ok = when {
                local.isLocal(playlistId) -> {
                    localVideoPlaylistsRepository.removeVideo(playlistId, video.videoId)
                    true
                }
                playlistId == "WL" && !_isLoggedIn.value -> {
                    localVideoPlaylistsRepository.removeVideo(local.WATCH_LATER_ID, video.videoId)
                    true
                }
                else -> youtubeRepository.removeFromYouTubePlaylist(playlistId, video.videoId, music = false)
                    .also { if (it) videoPlaylistMembership.record(playlistId, video.videoId, false) }
            }
            onResult(ok)
        }
    }

    fun addVideoToPlaylist(playlistId: String, video: VideoItem, onResult: (Boolean) -> Unit) {
        viewModelScope.launch {
            val local = com.ivor.ivormusic.data.LocalVideoPlaylistsRepository
            onResult(
                when {
                    local.isLocal(playlistId) ->
                        localVideoPlaylistsRepository.addVideo(playlistId, video)
                    playlistId == "WL" && !_isLoggedIn.value ->
                        localVideoPlaylistsRepository.addVideo(
                            localVideoPlaylistsRepository.ensureWatchLater(),
                            video
                        )
                    else -> youtubeRepository.addToYouTubePlaylist(
                        playlistId,
                        video.videoId,
                        music = false
                    ).also { if (it) videoPlaylistMembership.record(playlistId, video.videoId, true) }
                }
            )
        }
    }

    /** Create a playlist on the device, from the save sheet. */
    fun createLocalVideoPlaylist(name: String, onCreated: (String?) -> Unit) {
        viewModelScope.launch { onCreated(localVideoPlaylistsRepository.create(name)) }
    }

    // ---------------- Channel page ----------------

    // ---------------- Engagement actions ----------------

    /** Re-check login state and refresh engagement (call after a successful sign-in). */
    fun onLoginStateChanged() {
        _isLoggedIn.value = youtubeRepository.isLoggedIn()
        val video = _currentVideo.value ?: return
        viewModelScope.launch {
            _engagement.value = youtubeRepository.getVideoEngagement(video.videoId)
        }
    }

    /** Like the video, or remove the like if already liked. Optimistic with rollback. */
    fun toggleLike() = rate(
        target = { current -> if (current == LikeStatus.LIKE) LikeStatus.INDIFFERENT else LikeStatus.LIKE }
    )

    /** Dislike the video, or remove the dislike if already disliked. */
    fun toggleDislike() = rate(
        target = { current -> if (current == LikeStatus.DISLIKE) LikeStatus.INDIFFERENT else LikeStatus.DISLIKE }
    )

    private fun rate(target: (LikeStatus) -> LikeStatus) {
        val current = _engagement.value ?: return
        val newStatus = target(current.likeStatus)
        _engagement.value = current.copy(likeStatus = newStatus)
        viewModelScope.launch {
            val ok = youtubeRepository.rateVideo(current.videoId, newStatus)
            if (!ok) {
                // Roll back on failure (only if still on the same video)
                if (_engagement.value?.videoId == current.videoId) {
                    _engagement.value = _engagement.value?.copy(likeStatus = current.likeStatus)
                }
            }
        }
    }

    /**
     * Subscribe/unsubscribe to the current video's channel, routed by the
     * subscribe-target setting (see [com.ivor.ivormusic.data.SubscriptionActions]).
     * Optimistic with rollback on a failed remote write.
     */
    fun toggleSubscribe() {
        val current = _engagement.value ?: return
        val channelId = current.channelId ?: return
        val video = _currentVideo.value
        val subscribe = !isSubscribedToChannel.value

        // Only the account half is optimistic here; the local half is a
        // synchronous write whose process-wide flow already drives the button.
        // A local-only subscribe must leave the account flag alone, or the
        // next unsubscribe would fire a pointless network call.
        val writesRemote = subscriptionActions.resolveTarget() != SubscriptionStore.LOCAL
        _engagement.value = current.copy(
            isSubscribed = when {
                !subscribe -> false
                writesRemote -> true
                else -> current.isSubscribed
            }
        )
        // The bell appears with the optimistic subscribe, but its params were
        // served while the account was not subscribed. Hold it disabled until
        // the page has been read again (see refreshBellsAfterSubscribe).
        val refreshesBell = subscribe && writesRemote
        if (refreshesBell) _bellWrites.value = _bellWrites.value + channelId
        viewModelScope.launch {
            try {
                val ok = subscriptionActions.setSubscribed(
                    channel = LocalSubscription(
                        channelId = channelId,
                        name = video?.channelName?.takeIf { it.isNotBlank() } ?: channelId,
                        avatarUrl = video?.channelIconUrl
                    ),
                    subscribe = subscribe,
                    remotelySubscribed = current.isSubscribed
                )
                if (!ok && _engagement.value?.videoId == current.videoId) {
                    _engagement.value = _engagement.value?.copy(isSubscribed = current.isSubscribed)
                }
                if (ok && refreshesBell) refreshBellsAfterSubscribe(current.videoId)
            } finally {
                if (refreshesBell) _bellWrites.value = _bellWrites.value - channelId
            }
        }
    }

    /**
     * Read the watch page again once an account subscribe has landed, and take
     * its bells.
     *
     * The bell params are minted per channel, level and surface, and the ones
     * in hand came from a page read before the subscribe. Every bell write
     * made with them right after subscribing came back HTTP 400 in a 5.4 bug
     * report, while the same write from a page loaded already subscribed is
     * the verified path. Reading the page again also gives the level YouTube
     * actually starts a new subscription on, rather than whatever the
     * unsubscribed page had marked. A failed read keeps the bells there were.
     */
    private suspend fun refreshBellsAfterSubscribe(videoId: String) {
        val fresh = youtubeRepository.getVideoEngagement(videoId) ?: return
        val now = _engagement.value ?: return
        if (now.videoId != videoId || fresh.bells.isEmpty()) return
        _engagement.value = now.copy(bells = now.bells + fresh.bells)
    }

    // ---------------- Comments ----------------

    /**
     * Open this video's comment thread if it is not open already. The token
     * arrives with the watch-next response, so before that there is nothing to
     * open and the next call (the sheet opening, a scroll) tries again.
     */
    fun ensureCommentsLoaded() {
        val video = _currentVideo.value ?: return
        val token = _engagement.value?.commentsToken ?: return
        commentThread.ensureLoaded(video.videoId) { token }
    }

    companion object {
        private const val VIDEO_CACHE_OWNER = "video"

        /** Marks a [PlayerTrackOption] as a YouTube soundtrack rather than a container track. */
        private const val YOUTUBE_AUDIO_OPTION_PREFIX = "yt-audio:"

        /** Speeds offered in the player's speed menu. */
        val PLAYBACK_SPEED_OPTIONS = listOf(0.25f, 0.5f, 0.75f, 1f, 1.25f, 1.5f, 1.75f, 2f, 2.5f, 3f, 4f, 8f)

        /**
         * One skip step, shared by the double-tap gesture on the player, the
         * media notification and the Picture-in-Picture controls.
         */
        const val SEEK_STEP_MS = 10_000L

        /** How long a surface hand-off's size reports are left to settle before a paused redraw. */
        private const val GRAPH_REDRAW_SETTLE_MS = 150L

        /**
         * How often the playhead is sampled for the seek bar.
         *
         * Twice a second: the bar is a thin progress line, so a finer tick buys
         * nothing visible, and the chapter chip only changes at chapter
         * boundaries. The music player ticks once a second, but it is driving a
         * timestamp rather than a scrub bar being watched.
         */
        private const val PROGRESS_POLL_MS = 500L

        /**
         * How long the skip chip stays up. Long enough to read three words and
         * reach the undo, short enough that it is gone before it becomes part
         * of the video's furniture.
         */
        private const val SKIP_NOTICE_DURATION_MS = 5_000L

        /**
         * Floor between two resume-snapshot writes from the progress poll.
         * onEnterBackground() saves immediately on its own; this only guards
         * the foreground-kill backstop above, where every-500ms would be a
         * disk write nobody asked for.
         */
        private const val SESSION_SAVE_INTERVAL_MS = 15_000L

        /**
         * How long an automatic caption load waits for the stream phase
         * before asking for the tracklist itself. Opening a video normally
         * settles well inside it.
         */
        private const val CAPTIONS_STREAM_WAIT_MS = 10_000L
        /** Larger than any subtitle file; guards against picking a video by mistake. */
        private const val MAX_SUBTITLE_FILE_BYTES = 4 * 1024 * 1024
        /** The language of a picked file: not a language at all. */
        const val EXTERNAL_CAPTION_LANGUAGE = "und"
    }

    override fun onCleared() {
        CloudRoom.detach(roomPlayback)
        recovery.close()
        watchTracker.close()
        super.onCleared()
        // Remove quality change listener to prevent leaks
        qualityChangeListener?.let { _exoPlayer?.removeListener(it) }
        qualityChangeListener = null
        videoLoader.close()
        progressJob?.cancel()
        progressJob = null
        liveSession.stop()
        // Before the release below, not after: stop() drops the MediaSession
        // synchronously on this thread, and a session outliving the player it
        // wraps crashes the next time Media3 reads state off it.
        com.ivor.ivormusic.service.VideoPlaybackService.stop(context)
        _exoPlayer?.release()
        _exoPlayer = null
        CacheManager.setVideoPlaybackActive(VIDEO_CACHE_OWNER, false)
    }
}

/**
 * A skip that has just happened and can still be undone.
 *
 * [returnToMs] is where the playhead actually was, not the segment start: a
 * viewer who seeks into the middle of a sponsor read and gets skipped should
 * land back where they were, not at the beginning of a segment they had
 * already partly passed.
 *
 * [id] exists so the chip animates in again for a second skip of the same
 * segment category, where the data would otherwise compare equal.
 */
data class SponsorSkipNotice(
    val segment: com.ivor.ivormusic.data.SponsorSegment,
    val returnToMs: Long,
    val id: Long
)
