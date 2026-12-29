package com.ivor.ivormusic.data

/**
 * YouTube's own dismissal tokens for one feed item, when it carried any.
 *
 * These only exist on a signed-in InnerTube response - there is no account to
 * record a preference against otherwise - so every field is null for RSS,
 * NewPipe and signed-out items, and telling the account is skipped rather than
 * failed. Tokens are single-use and tied to the response that carried them,
 * which is why they ride along on the item instead of being fetched later.
 *
 * The undo tokens are pre-baked by YouTube into the same response, so taking
 * back a dismissal costs no extra round trip either. Verified August 2026.
 */
data class DismissalTokens(
    /** Hides this one video from the account's recommendations. */
    val notInterested: String? = null,
    val notInterestedUndo: String? = null,
    /** Stops the account being recommended this video's channel at all. */
    val blockChannel: String? = null,
    val blockChannelUndo: String? = null
)

/**
 * What keeps a video from playing for everyone. Not stored; reorder freely.
 *
 * [MEMBERS_ONLY]: a channel-membership upload. Marked by a `badgeViewModel`
 * with `badgeStyle: BADGE_MEMBERS_ONLY` in a lockup's metadata rows, verified
 * November 2026 on an anonymous channel Videos tab; it never appeared in
 * anonymous search. [PAID]: a film YouTube sells or rents, which search sends
 * as a `movieRenderer` with a "Buy or rent" offer button (same probe).
 */
enum class VideoAccess { MEMBERS_ONLY, PAID }

/**
 * Represents a YouTube video item for Video Mode.
 * This is distinct from Song as it contains video-specific metadata.
 */
data class VideoItem(
    val videoId: String,
    val title: String,
    val channelName: String,
    val channelId: String? = null,
    val channelIconUrl: String? = null,
    val thumbnailUrl: String?,
    val duration: Long, // Duration in seconds
    val viewCount: String, // Formatted view count like "1.2M views"
    val uploadedDate: String? = null, // e.g., "2 days ago"
    val isLive: Boolean = false,
    val description: String? = null,
    val subscriberCount: String? = null,
    // Clickable spans inside [description] (links, hashtags, timestamps), as
    // marked by YouTube. Empty when the description is plain text or when the
    // item came from a feed rather than a watch-next response.
    val descriptionLinks: List<RichLink> = emptyList(),
    /**
     * Exact upload time in epoch millis, when the source knew it.
     *
     * InnerTube only ever gives [uploadedDate] as prose ("3 days ago"), which
     * is useless for ordering: merging fifteen channels' uploads into one
     * chronological feed needs a real timestamp, and "1 day ago" covers a
     * 24-hour spread that would shuffle the top of the list arbitrarily. The
     * channel RSS feed carries a proper ISO timestamp, so the local
     * subscriptions feed is built from that and sorts on this field.
     */
    val publishedAtMs: Long? = null,
    /**
     * YouTube's dismissal tokens for this item, when the response carried
     * them. Null everywhere except signed-in InnerTube feeds.
     */
    val dismissal: DismissalTokens? = null,
    /**
     * Every channel credited on a collab upload, uploader first, when the
     * response named them. Empty for an ordinary single-channel video, which
     * is why size > 1 is the test for "this is a collab" rather than isEmpty.
     *
     * A collab names no single owner, so [channelId] alone cannot describe one:
     * it holds the uploader so that tapping through still lands somewhere
     * sensible, and this holds the rest so a surface can offer the choice.
     */
    val collaborators: List<VideoCollaborator> = emptyList(),
    /** Last playback position as a fraction; null means no progress was supplied. */
    val watchedProgress: Float? = null,
    /** Snapshot time used to choose between local playback and refreshed account history. */
    val watchProgressUpdatedAtMs: Long = 0L,
    /**
     * True when the source said this is a Short: a `/shorts/` link in a
     * channel's Atom feed, or a lockup whose tap opens the Shorts player. Lets
     * feeds that mix Shorts in with videos honour "Fully block Shorts".
     */
    val isShort: Boolean = false,
    /**
     * Whether anyone can watch it: null for an ordinary video, or what stands
     * in the way. Read from the card's own badge or shape, never guessed (#379).
     */
    val access: VideoAccess? = null,
    /**
     * When this entry went into watch history, so a history search can say
     * when each result was watched. Koda's own store sets it on every watch;
     * an account history page gives only the day it filed the video under
     * ([watchedAtDayOnly]). Null where neither is known, which is every
     * surface other than history.
     */
    val watchedAtMs: Long? = null,
    /** True when [watchedAtMs] names a day (midday of it) rather than a moment. */
    val watchedAtDayOnly: Boolean = false,
) {
    /**
     * Destination understood by the channel screen.
     *
     * Modern feed lockups sometimes omit their creator browse endpoint even
     * though they still include an avatar. In that case the video id lets the
     * channel screen resolve the owner from watch metadata without starting or
     * changing playback.
     */
    val channelNavigationReference: String
        get() = channelId?.takeIf { it.isNotBlank() }
            ?: collaborators.firstOrNull()?.channelId
            ?: "$CHANNEL_REFERENCE_VIDEO_PREFIX$videoId"

    /**
     * High-resolution thumbnail URL.
     */
    val highResThumbnailUrl: String?
        get() = thumbnailUrl?.let { url ->
            when {
                url.contains("ytimg.com") || url.contains("youtube.com") -> {
                    url.replace("mqdefault", "maxresdefault")
                       .replace("hqdefault", "maxresdefault")
                       .replace("sddefault", "maxresdefault")
                }
                else -> url
            }
        }
    

    /**
     * Formatted duration string (e.g., "3:45" or "1:23:45").
     */
    val formattedDuration: String
        get() {
            if (isLive) return "LIVE"
            if (duration <= 0) return ""
            val hours = duration / 3600
            val minutes = (duration % 3600) / 60
            val seconds = duration % 60
            return if (hours > 0) {
                String.format("%d:%02d:%02d", hours, minutes, seconds)
            } else {
                String.format("%d:%02d", minutes, seconds)
            }
        }

    companion object {
        const val CHANNEL_REFERENCE_VIDEO_PREFIX = "video:"

        /**
         * Creates a VideoItem from NewPipe StreamInfoItem data.
         */
        fun fromStreamInfoItem(
            videoId: String,
            title: String,
            channelName: String,
            channelId: String? = null,
            channelIconUrl: String? = null,
            thumbnailUrl: String?,
            durationSeconds: Long,
            viewCount: Long?,
            uploadedDate: String? = null,
            isLive: Boolean = false,
            description: String? = null,
            subscriberCount: String? = null
        ): VideoItem = VideoItem(
            videoId = videoId,
            title = title,
            channelName = channelName,
            channelId = channelId,
            channelIconUrl = channelIconUrl,
            thumbnailUrl = thumbnailUrl,
            duration = durationSeconds,
            viewCount = formatViewCount(viewCount),
            uploadedDate = uploadedDate,
            isLive = isLive,
            description = description,
            subscriberCount = subscriberCount
        )

        /**
         * "3 days ago" from an absolute timestamp, matching the phrasing
         * InnerTube uses so RSS-sourced cards read the same as feed cards.
         */
        fun formatRelativeTime(publishedAtMs: Long, nowMs: Long = System.currentTimeMillis()): String {
            val seconds = ((nowMs - publishedAtMs) / 1000).coerceAtLeast(0)
            val units = listOf(
                31_536_000L to "year",
                2_592_000L to "month",
                604_800L to "week",
                86_400L to "day",
                3_600L to "hour",
                60L to "minute"
            )
            for ((size, label) in units) {
                if (seconds >= size) {
                    val value = seconds / size
                    return "$value $label${if (value == 1L) "" else "s"} ago"
                }
            }
            return "just now"
        }

        /**
         * The inverse of [formatRelativeTime], for ordering feed items whose
         * source only gave prose. Deliberately coarse - "3 weeks ago" covers a
         * seven-day spread - so it is only ever used as a fallback when no
         * exact timestamp is available.
         */
        fun parseRelativeTime(text: String?, nowMs: Long = System.currentTimeMillis()): Long? {
            if (text.isNullOrBlank()) return null
            val match = RELATIVE_TIME.find(text) ?: return null
            val value = match.groupValues[1].toLongOrNull() ?: return null
            val unitSeconds = when (match.groupValues[2].lowercase()) {
                "second" -> 1L
                "minute" -> 60L
                "hour" -> 3_600L
                "day" -> 86_400L
                "week" -> 604_800L
                "month" -> 2_592_000L
                "year" -> 31_536_000L
                else -> return null
            }
            return nowMs - value * unitSeconds * 1000
        }

        /**
         * Publish times for one channel's list, read from its prose dates, in
         * the order the channel served them (newest first).
         *
         * [parseRelativeTime] puts every "1 week ago" at the same instant, so a
         * sort on it alone ties a week of uploads together and leaves them in
         * whatever order they were fetched: across channels the feed reads as
         * shuffled, and "Oldest first" keeps each tie newest first. YouTube
         * rounds down ("1 week ago" is 7 to 13 days), so a run of entries
         * sharing one phrase is spread evenly across that span in the order
         * served. One channel's list then sorts exactly as served, and lists
         * from different channels interleave on a reasonable guess rather than
         * clumping. A run only covers equal neighbours, so a pinned old entry
         * at the top does not drag the rest down with it.
         */
        fun estimatePublishTimes(texts: List<String?>, nowMs: Long = System.currentTimeMillis()): List<Long?> {
            val parsed = texts.map { parseRelativeSpan(it) }
            val out = arrayOfNulls<Long>(texts.size)
            var start = 0
            while (start < parsed.size) {
                val span = parsed[start]
                var end = start + 1
                while (end < parsed.size && span != null && parsed[end] == span) end++
                if (span != null) {
                    val runLength = end - start
                    val unitMs = span.second * 1000
                    for (i in start until end) {
                        val within = ((i - start) + 0.5) / runLength
                        out[i] = nowMs - span.first * unitMs - (within * unitMs).toLong()
                    }
                }
                start = end
            }
            return out.toList()
        }

        /** (value, unit seconds) of a prose date, or null when it has none. */
        private fun parseRelativeSpan(text: String?): Pair<Long, Long>? {
            if (text.isNullOrBlank()) return null
            val match = RELATIVE_TIME.find(text) ?: return null
            val value = match.groupValues[1].toLongOrNull() ?: return null
            val unitSeconds = when (match.groupValues[2].lowercase()) {
                "second" -> 1L
                "minute" -> 60L
                "hour" -> 3_600L
                "day" -> 86_400L
                "week" -> 604_800L
                "month" -> 2_592_000L
                "year" -> 31_536_000L
                else -> return null
            }
            return value to unitSeconds
        }

        private val RELATIVE_TIME =
            Regex("""(\d+)\s+(second|minute|hour|day|week|month|year)s?\s+ago""", RegexOption.IGNORE_CASE)

        /**
         * Formats view count to human-readable format.
         */
        fun formatViewCount(count: Long?): String {
            if (count == null || count < 0) return ""
            return when {
                count >= 1_000_000_000 -> String.format("%.1fB views", count / 1_000_000_000.0)
                count >= 1_000_000 -> String.format("%.1fM views", count / 1_000_000.0)
                count >= 1_000 -> String.format("%.1fK views", count / 1_000.0)
                else -> "$count views"
            }
        }
    }
}

/**
 * Dynamic range carried by one video rendition.
 *
 * Not persisted anywhere - it is derived at parse time from the issuing player
 * response for YouTube streams, and from the decoded track's color info for
 * device files - so this list can grow without resetting anything a user
 * chose. DOLBY_VISION only ever comes from a device file: YouTube does not
 * serve it, but phone cameras record it constantly (an iPhone's HDR capture is
 * Dolby Vision profile 8.4), so a gallery of them would otherwise all read SDR.
 */
enum class VideoDynamicRange {
    SDR,
    HDR10,
    HLG,
    DOLBY_VISION,
}

/**
 * Represents a video stream quality option.
 */
data class VideoQuality(
    val resolution: String, // e.g. "1080p", "720p"
    val url: String,
    val format: String? = null, // e.g. "mp4", "webm"
    val isDASH: Boolean = false,
    val audioUrl: String? = null, // For non-DASH adaptive streams
    /**
     * Set on entries resolved from a live broadcast. Live streams only ever
     * play through the adaptive manifest - their progressive URLs are segment
     * endpoints, not byte-addressable files - so this doubles as the player's
     * "this video is live" signal.
     */
    val isLive: Boolean = false,
    /**
     * Width over height of the source frame, read off the stream dimensions at
     * parse time. Null when no format declared both dimensions.
     *
     * The player also learns this from ExoPlayer's onVideoSizeChanged, but only
     * once the first frame has decoded - too late for any layout that sizes
     * itself from the shape of the video, which would otherwise compose as a
     * 16:9 box and visibly snap a moment after playback starts. That is the
     * vertical live player, and it is also the watch page, whose video box
     * follows the source aspect ratio rather than assuming 16:9.
     *
     * The exact ratio matters and a portrait flag is not enough: "vertical"
     * covers 9:16, 4:5 and 1:1, and a box sized for one of those is wrong for
     * the other two.
     */
    val sourceAspectRatio: Float? = null,
    /** Codec reported by the stream provider, for example avc1, vp9 or av01. */
    val codec: String? = null,
    /** SDR, HDR10/PQ or HLG as declared by the issuing player response. */
    val dynamicRange: VideoDynamicRange = VideoDynamicRange.SDR,
    /** Encoded dimensions and frame rate. */
    val width: Int = 0,
    val height: Int = 0,
    val frameRate: Int = 0,
    /**
     * Set only on a finished video's "Auto" entry: the renditions the player
     * moves between as the connection changes. See [autoVideoQualities].
     */
    val renditions: List<VideoRendition> = emptyList(),
) {
    val isHdr: Boolean get() = dynamicRange != VideoDynamicRange.SDR

    /** The quality sheet keeps the resolution compact while making HDR explicit. */
    val displayLabel: String
        get() = when (dynamicRange) {
            VideoDynamicRange.SDR -> resolution
            // Dolby Vision is named rather than folded into "HDR" because it is
            // the one dynamic range whose playback can differ per device, so a
            // viewer looking at a washed-out frame needs to see which it is.
            VideoDynamicRange.DOLBY_VISION -> "$resolution Dolby Vision"
            else -> "$resolution HDR"
        }

    /**
     * How this entry reaches a player. This is derived rather than supplied by
     * every resolver so the meaning of the older isDASH/audioUrl fields stays
     * consistent across NewPipe, InnerTube, downloads and restored sessions.
     */
    val delivery: VideoStreamDelivery
        get() = when {
            isDASH -> VideoStreamDelivery.ADAPTIVE_MANIFEST
            audioUrl != null -> VideoStreamDelivery.SPLIT_VIDEO_AUDIO
            else -> VideoStreamDelivery.MUXED_PROGRESSIVE
        }

    /** Taller than it is wide. Unknown dimensions read as landscape. */
    val isPortrait: Boolean get() = sourceAspectRatio?.let { it > 0f && it < 1f } ?: false

    /** NewPipe calls this container MPEG_4 while InnerTube calls it mp4. */
    val isMp4Container: Boolean
        get() = format?.let {
            it.equals("mp4", ignoreCase = true) ||
                it.equals("mpeg_4", ignoreCase = true) ||
                it.equals("video/mp4", ignoreCase = true)
        } == true

    /**
     * Android's MP4 muxer accepts AVC and HEVC video, but not the VP9/AV1
     * variants YouTube may also place in an MP4 container.
     *
     * A missing codec remains eligible for older providers that never exposed
     * it; all current NewPipe and direct InnerTube entries populate it.
     */
    val isMp4DownloadCompatible: Boolean
        get() {
            if (!isMp4Container) return false
            val normalizedCodec = codec?.lowercase().orEmpty()
            return normalizedCodec.isBlank() ||
                normalizedCodec.contains("avc1") ||
                normalizedCodec.contains("avc3") ||
                normalizedCodec.contains("h264") ||
                normalizedCodec.contains("hev1") ||
                normalizedCodec.contains("hvc1") ||
                normalizedCodec.contains("hevc")
        }
}

/**
 * What parsers wrote into [VideoItem.channelName] before October 2026 when a
 * response named no channel. Watch history, the subscriptions cache, saved
 * playlists and downloads written by older builds still hold it.
 */
private const val LEGACY_UNKNOWN_CHANNEL = "Unknown Channel"

/**
 * Whether [name] names no channel.
 *
 * A parser leaves the name blank when the response carries none and never
 * invents one, so blank is the whole test for anything parsed now; the old
 * placeholder is recognised for what was stored before. An exact match on
 * purpose: a channel may really be called "Unknown".
 */
fun isMissingChannelName(name: String?): Boolean =
    name.isNullOrBlank() || name.trim().equals(LEGACY_UNKNOWN_CHANNEL, ignoreCase = true)

/** [raw] as a channel name: blank when it is missing or the old placeholder. */
fun cleanChannelName(raw: String?): String = raw?.takeUnless(::isMissingChannelName).orEmpty()

/**
 * One channel's videos, in the order it served them, with
 * [VideoItem.publishedAtMs] filled in from the prose dates where it is missing
 * ([VideoItem.estimatePublishTimes]). An exact time already present is kept.
 */
fun withEstimatedPublishTimes(
    videos: List<VideoItem>,
    nowMs: Long = System.currentTimeMillis()
): List<VideoItem> {
    val estimates = VideoItem.estimatePublishTimes(videos.map { it.uploadedDate }, nowMs)
    return videos.mapIndexed { index, video ->
        if (video.publishedAtMs != null) video else video.copy(publishedAtMs = estimates[index])
    }
}

/**
 * A single chapter marker in a video, parsed from the watch-next player bar
 * (multiMarkersPlayerBarRenderer -> markersMap -> chapterRenderer).
 */
data class VideoChapter(
    val title: String,
    val startMs: Long,
    val thumbnailUrl: String? = null
)

/**
 * A frame source used while scrubbing the video timeline.
 *
 * Online playback uses YouTube storyboard pages returned by NewPipe as part of
 * stream extraction. Downloaded playback instead supplies [localVideoUri], so
 * the UI can decode a bounded frame directly from the offline MP4 without a
 * network request. Exactly one source is expected to be usable.
 */
data class VideoSeekPreview(
    val pageUrls: List<String>,
    val frameWidthPx: Int,
    val frameHeightPx: Int,
    val framesPerPageX: Int,
    val framesPerPageY: Int,
    val totalFrameCount: Int,
    val durationPerFrameMs: Int,
    val localVideoUri: String? = null,
) {
    val isLocal: Boolean
        get() = !localVideoUri.isNullOrBlank()

    val isUsable: Boolean
        get() = isLocal || isStoryboardUsable

    private val isStoryboardUsable: Boolean
        get() = pageUrls.isNotEmpty() &&
            frameWidthPx > 0 && frameHeightPx > 0 &&
            framesPerPageX > 0 && framesPerPageY > 0 &&
            totalFrameCount > 0 && durationPerFrameMs > 0

    fun frameAt(positionMs: Long): VideoSeekPreviewFrame? {
        if (!isStoryboardUsable) return null
        val frameIndex = (positionMs.coerceAtLeast(0L) / durationPerFrameMs)
            .coerceAtMost((totalFrameCount - 1).toLong())
            .toInt()
        val framesPerPage = framesPerPageX * framesPerPageY
        val pageIndex = frameIndex / framesPerPage
        val indexOnPage = frameIndex % framesPerPage
        return pageUrls.getOrNull(pageIndex)?.let { url ->
            VideoSeekPreviewFrame(
                pageUrl = url,
                column = indexOnPage % framesPerPageX,
                row = indexOnPage / framesPerPageX,
            )
        }
    }

    companion object {
        fun local(uri: String): VideoSeekPreview = VideoSeekPreview(
            pageUrls = emptyList(),
            frameWidthPx = 0,
            frameHeightPx = 0,
            framesPerPageX = 0,
            framesPerPageY = 0,
            totalFrameCount = 0,
            durationPerFrameMs = 0,
            localVideoUri = uri,
        )
    }
}

data class VideoSeekPreviewFrame(
    val pageUrl: String,
    val column: Int,
    val row: Int,
)

/**
 * The atomic result of resolving a video's playback streams.
 *
 * The storyboard belongs to the same NewPipe extraction as [qualities]. Keeping
 * them in one value prevents a second video resolution from overwriting a
 * repository-level "last preview" between the two reads.
 */
data class VideoStreamResult(
    val qualities: List<VideoQuality>,
    val seekPreview: VideoSeekPreview? = null,
    /**
     * The soundtracks a viewer can switch between: the original plus YouTube's
     * dubs. Empty when there is only one, which is most videos. Every quality
     * above still carries the original in [VideoQuality.audioUrl]; a chosen
     * dub replaces that URL when the source is built, so the ladder and the
     * soundtrack stay independent choices.
     */
    val audioTracks: List<YouTubeAudioTrack> = emptyList(),
    /**
     * The "Auto" entries, HDR first, for the one surface that can adapt: the
     * video player. Kept out of [qualities] because Shorts, card previews and
     * downloads read that list too, and each needs one file it can name.
     */
    val autoQualities: List<VideoQuality> = emptyList(),
)

/** What YouTube says a soundtrack is, from the `acont` entry of its xtags. */
enum class YouTubeAudioTrackKind {
    ORIGINAL,
    DUBBED,
    /** YouTube's machine dub ("dubbed-auto"), labelled so it is not mistaken for a studio one. */
    AUTO_DUBBED,
    DESCRIPTIVE,
    SECONDARY,
    UNKNOWN,
}

/**
 * One language of a video's soundtrack, resolved to the single best audio
 * file for it.
 *
 * [verified September 2026, `.probe/dub_probe.py`] visionOS `/player` lists
 * every dub as its own set of adaptive audio formats (the same itags as the
 * original), each tagged `audioTrack {id: "de.3", displayName, audioIsDefault}`
 * and `xtags` {acont: dubbed, lang: de}. The URLs are plain and ranged reads are
 * served to the end of the file; the original stays `audioIsDefault` whatever
 * `hl` says, so which track plays is entirely Koda's choice.
 */
data class YouTubeAudioTrack(
    /** YouTube's track id, e.g. "de.3" or "en-US.4"; stable across URL refreshes. */
    val id: String,
    /** YouTube's own name for it, already in the request's interface language. */
    val displayName: String,
    val languageTag: String?,
    val kind: YouTubeAudioTrackKind,
    val url: String,
) {
    val isOriginal: Boolean get() = kind == YouTubeAudioTrackKind.ORIGINAL

    /**
     * Whether this file is AAC in an MP4 container, judged by the `mime`
     * parameter googlevideo puts on every media URL. Downloads need it: the MP4
     * muxer and the `.m4a` a music download is saved as both take AAC only. The
     * best-format rule already prefers AAC, so this is only false for a track
     * YouTube served as WebM alone. A URL that names no MIME type is let
     * through, the way a missing codec is for the video ladder.
     */
    val isMp4Audio: Boolean
        get() {
            val raw = MIME_PARAM.find(url)?.groupValues?.get(1) ?: return true
            val mime = runCatching { java.net.URLDecoder.decode(raw, "UTF-8") }.getOrDefault(raw)
            return mime.startsWith("audio/mp4", ignoreCase = true)
        }

    private companion object {
        val MIME_PARAM = Regex("""[?&]mime=([^&]*)""")
    }
}

/**
 * Everything the video player needs from a single watch-next (/next) call:
 * engagement state, enriched metadata, related videos and chapters.
 */
data class WatchNextData(
    val engagement: VideoEngagement?,
    val updatedVideoItem: VideoItem?,
    val relatedVideos: List<VideoItem>,
    val chapters: List<VideoChapter> = emptyList(),
    /**
     * Live chat start token, when the video is a broadcast with chat enabled.
     * It rides this response so opening the chat panel costs no extra /next -
     * the watch-next tree is a multi-megabyte parse and re-fetching it was the
     * single biggest cost of opening chat.
     */
    val liveChatContinuation: String? = null
)

/**
 * A caption/subtitle track for a video, parsed from the /player response
 * (captions.playerCaptionsTracklistRenderer.captionTracks). [baseUrl] is the
 * timedtext endpoint, which serves whichever format its "fmt" parameter asks
 * for; [vttUrl] pins it to WebVTT.
 */
data class CaptionTrack(
    val languageCode: String,
    val name: String,
    val baseUrl: String,
    val isAutoGenerated: Boolean = false,
    /** YouTube's word on whether this track can be machine translated. */
    val isTranslatable: Boolean = true,
    /**
     * The language this track is being shown in through automatic translation,
     * or null for the track as it is. A translated track is never in a video's
     * track list: it exists only while it is the one selected.
     */
    val translatedTo: String? = null,
) {
    /** Off for a file's own subtitles and saved captions, which have no URL to ask again. */
    val canTranslate: Boolean
        get() = isTranslatable && baseUrl.startsWith("https://")

    /**
     * WebVTT variant of [baseUrl], which ExoPlayer can parse directly.
     *
     * The existing "fmt" must be *replaced*, not appended to: the ANDROID_VR
     * client hands back baseUrls that already carry "&fmt=srv3", and timedtext
     * honors the first occurrence, so appending "&fmt=vtt" silently returns
     * srv3 XML under a text/vtt MIME type and the subtitle load fails. Same
     * normalization NewPipe's YoutubeStreamExtractor applies (it also drops
     * "&tlang=", which would otherwise force a machine translation).
     */
    val vttUrl: String
        get() = withFormat("vtt")

    /** SubRip variant, which lists each auto-generated line once instead of scrolling it. */
    val srtUrl: String
        get() = withFormat("srt")

    private fun withFormat(format: String): String = baseUrl
        .replace(FMT_PARAM, "")
        .replace(TLANG_PARAM, "") + "&fmt=$format"

    private companion object {
        val FMT_PARAM = Regex("&fmt=[^&]*")
        val TLANG_PARAM = Regex("&tlang=[^&]*")
    }
}

/**
 * One page of the video home feed. [continuation] is the InnerTube token for
 * the next page (browse continuation), or null when the source can't page
 * that way (taste-based and cold-start feeds page by seed offset instead).
 */
data class VideoFeedPage(
    val videos: List<VideoItem>,
    val continuation: String? = null,
    /** History pages only: where each unfinished video was stopped, by id. */
    val startSeconds: Map<String, Long> = emptyMap()
)

/**
 * A YouTube playlist shown in the video Library tab. Watch Later ("WL") and
 * Liked videos ("LL") are pinned entries built locally, not parsed.
 */
data class VideoPlaylist(
    val playlistId: String,
    val title: String,
    val thumbnailUrl: String? = null,
    val videoCountText: String? = null, // e.g. "28 videos"
    val subtitle: String? = null // e.g. "Private"
)

/**
 * The rendition to play for [preferred], the user's default video quality.
 *
 * **Ranked on the `resolution` label, never on [VideoQuality.height].** The
 * height field is only filled in when the resolver declared both dimensions,
 * and for a good number of entries it is simply 0 - so ordering by it silently
 * treats "unknown" as "smallest" and hands back whatever happened to come
 * first. That is how a card preview asking for the smallest rendition got a
 * 2560x1440 VP9 stream and a decoder that refused to initialise.
 *
 * Ladders arrive highest-first, so the first entry at or below the target is
 * the best one that fits.
 *
 * [maxHeight] caps the pick at what the device can display - pass
 * [android.content.Context.deviceVideoHeightCap]. Both Auto and an explicit
 * preference above the cap resolve to the best rung at or below it, which is
 * what stopped 4K playback from being offered on 720p phones.
 */
fun List<VideoQuality>.defaultForPreference(preferred: String, maxHeight: Int = Int.MAX_VALUE): VideoQuality? {
    fun height(label: String): Int = label.takeWhile { it.isDigit() }.toIntOrNull() ?: 0
    if (isEmpty()) return null
    if (preferred == ThemePreferences.VIDEO_QUALITY_AUTO) {
        return firstOrNull { height(it.resolution) in 1..maxHeight } ?: first()
    }
    val target = minOf(height(preferred), maxHeight).takeIf { it > 0 } ?: maxHeight
    return firstOrNull { height(it.resolution) in 1..target }
        ?: lastOrNull { height(it.resolution) in 1..maxHeight }
        ?: first()
}

/**
 * Long edge of the screen in px: the tallest picture this device can show.
 *
 * `maximumWindowMetrics` (API 30; the display's real size below it) is,
 * unlike the current window bounds, unaffected by split-screen or portrait - a cap
 * has to describe the panel, not the moment. Compared against rendition
 * labels, which name the short edge by YouTube convention: a 720x1280 phone
 * caps at 1280, so 1080p still plays and 1440p/4K never start.
 */
fun android.content.Context.deviceVideoHeightCap(): Int = runCatching {
    val manager = getSystemService(android.content.Context.WINDOW_SERVICE) as android.view.WindowManager
    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
        val bounds = manager.maximumWindowMetrics.bounds
        maxOf(bounds.width(), bounds.height())
    } else {
        val size = android.graphics.Point()
        @Suppress("DEPRECATION")
        manager.defaultDisplay.getRealSize(size)
        maxOf(size.x, size.y)
    }
}.getOrDefault(0).takeIf { it > 0 } ?: 1080

/**
 * Drop every rung taller than [maxHeight], keeping entries with no parseable
 * height (the live "Auto" entry) unconditionally. Never returns empty: a
 * video whose whole ladder sits above the cap still has to play something,
 * so that case falls back to its single lowest rung.
 */
fun List<VideoQuality>.cappedAtHeight(maxHeight: Int): List<VideoQuality> {
    fun height(label: String): Int = label.takeWhile { it.isDigit() }.toIntOrNull() ?: 0
    val kept = filter { height(it.resolution) in 0..maxHeight }
    if (kept.isNotEmpty()) return kept
    return minByOrNull { height(it.resolution).takeIf { h -> h > 0 } ?: Int.MAX_VALUE }
        ?.let { listOf(it) } ?: this
}
