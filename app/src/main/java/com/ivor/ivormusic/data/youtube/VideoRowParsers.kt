package com.ivor.ivormusic.data.youtube

import com.ivor.ivormusic.data.ShortsItem
import com.ivor.ivormusic.data.VideoFeedPage
import com.ivor.ivormusic.data.VideoItem
import com.ivor.ivormusic.data.continuationItemsOrNull
import com.ivor.ivormusic.data.parseShortsEndpoint
import com.ivor.ivormusic.data.videoListContinuationToken
import com.ivor.ivormusic.util.KLog
import org.json.JSONArray
import org.json.JSONObject

// Lists of videos on www.youtube.com: the feed and search pages, the legacy
// videoRenderer rows that still appear beside lockups, and Shorts shelves.
// Pure.

/**
 * Parse video items from YouTube homepage JSON response.
 * Use optimized path traversal instead of recursive findAllObjects.
 */
internal fun parseVideosFromYouTubeJson(
    json: String,
    limit: Int = 30,
    /** The same response already parsed, so a caller that needs the tree does not pay for it twice. */
    parsedRoot: JSONObject? = null
): List<VideoItem> {
    val videos = mutableListOf<VideoItem>()
    try {
        val root = parsedRoot ?: JSONObject(json)

        // Locate content array
        // Normal Home: contents -> singleColumnBrowseResultsRenderer -> tabs[0] -> tabRenderer -> content -> richGridRenderer -> contents
        // Or sectionListRenderer -> contents

        var contents: JSONArray? = null

        // Desktop WEB responses (FEwhat_to_watch) use twoColumnBrowseResultsRenderer;
        // singleColumn is the mobile/YTM shape. Check both.
        val browseContents = root.optJSONObject("contents")
        val tabs = browseContents
            ?.optJSONObject("twoColumnBrowseResultsRenderer")
            ?.optJSONArray("tabs")
            ?: browseContents
                ?.optJSONObject("singleColumnBrowseResultsRenderer")
                ?.optJSONArray("tabs")

        if (tabs != null && tabs.length() > 0) {
             val contentObj = tabs.optJSONObject(0)?.optJSONObject("tabRenderer")?.optJSONObject("content")

             // Try RichGrid (modern Home)
             contents = contentObj?.optJSONObject("richGridRenderer")?.optJSONArray("contents")

             // Try SectionList (old Home or other views)
             if (contents == null) {
                 contents = contentObj?.optJSONObject("sectionListRenderer")?.optJSONArray("contents")
             }
        }

        // History continuation pages retain the same date-grouped rows.
        if (contents == null) contents = continuationItemsOrNull(root)

        // If we found contents, iterate them
        if (contents != null) {
            for (i in 0 until contents.length()) {
                val item = contents.optJSONObject(i) ?: continue

                // 1. RichItemRenderer (Home Grid)
                val richItem = item.optJSONObject("richItemRenderer")
                if (richItem != null) {
                    val content = richItem.optJSONObject("content")

                    // Handler for VideoRenderer (Old UI)
                    content?.optJSONObject("videoRenderer")?.let { 
                        parseVideoRenderer(it)?.let { v -> videos.add(v) } 
                    }

                    // Handler for LockupViewModel (New UI)
                    content?.optJSONObject("lockupViewModel")?.let {
                        parseLockupViewModel(it)?.let { v -> videos.add(v) }
                    }
                }

                // 2. ItemSectionRenderer (flat lists, e.g. FEhistory's date-grouped sections)
                val itemSection = item.optJSONObject("itemSectionRenderer")?.optJSONArray("contents")
                if (itemSection != null) {
                    for (j in 0 until itemSection.length()) {
                        val sectionItem = itemSection.optJSONObject(j) ?: continue
                        sectionItem.optJSONObject("videoRenderer")?.let {
                            parseVideoRenderer(it)?.let { v -> videos.add(v) }
                        }
                        sectionItem.optJSONObject("lockupViewModel")?.let {
                            parseLockupViewModel(it)?.let { v -> videos.add(v) }
                        }
                    }
                }

                // 3. RichSectionRenderer (Shelves within Grid)
                val richSection = item.optJSONObject("richSectionRenderer")?.optJSONObject("content")
                if (richSection != null) {
                    val shelfItems = parseItemsFromShelf(richSection)
                    shelfItems.forEach { shelfItem ->
                         // Check for LockupViewModel in shelf
                         if (shelfItem.has("lockupViewModel")) {
                              parseLockupViewModel(shelfItem.optJSONObject("lockupViewModel"))?.let { v -> videos.add(v) }
                         } else if (shelfItem.has("videoRenderer")) {
                              parseVideoRenderer(shelfItem.optJSONObject("videoRenderer"))?.let { v -> videos.add(v) }
                         } else if (shelfItem.has("gridVideoRenderer")) { // Search results often use this
                              parseVideoRenderer(shelfItem.optJSONObject("gridVideoRenderer"))?.let { v -> videos.add(v) }
                         }
                    }
                }
            }
        }

    } catch (e: Exception) {
        KLog.e(YOUTUBE_TAG, "Could not parse watch history", e)
    }
    return videos.distinctBy { it.videoId }.take(limit)
}

/**
 * Verified September 2026: sorted pages retain a list-scoped search token.
 * [dropShorts] is "Fully block Shorts".
 */
internal fun parseVideoSearchPage(response: String, dropShorts: Boolean = false): VideoFeedPage {
    val root = JSONObject(response)
    check(!root.has("error")) { "Search returned an error body" }
    val renderers = mutableListOf<JSONObject>()
    findObjectsByKey(root, "videoRenderer", renderers)
    findObjectsByKey(root, "lockupViewModel", renderers)
    val movies = mutableListOf<JSONObject>()
    findObjectsByKey(root, "movieRenderer", movies)
    val videos = (renderers.mapNotNull { renderer ->
        when {
            !renderer.has("videoId") -> parseLockupViewModel(renderer)
            dropShorts && isShortVideoRenderer(renderer) -> null
            else -> parseVideoSearchRow(renderer)
        }
    } + movies.mapNotNull(::parseMovieRenderer)).distinctBy { it.videoId }
    return VideoFeedPage(videos, videoListContinuationToken(root, search = true))
}

internal fun parseVideoRenderer(videoRenderer: JSONObject?): VideoItem? {
    if (videoRenderer == null) return null
    try {
        val videoId = videoRenderer.optString("videoId")
            .takeIf { it.isNotBlank() }
            ?: videoRenderer.optString("contentId")

        if (videoId.isNullOrBlank()) {
            return null
        }

        // Extract title
        val titleObj = videoRenderer.optJSONObject("title")
        val title = titleObj?.optJSONArray("runs")?.optJSONObject(0)?.optString("text")
            ?: titleObj?.optString("simpleText")
            ?: titleObj?.optJSONObject("accessibility")?.optJSONObject("accessibilityData")?.optString("label")
            ?: ""

        // Extract channel name
        val channelObj = videoRenderer.optJSONObject("ownerText")
            ?: videoRenderer.optJSONObject("shortBylineText")
            ?: videoRenderer.optJSONObject("longBylineText")
        val channelName = channelObj?.optJSONArray("runs")?.optJSONObject(0)?.optString("text")
            ?: ""

        // Extract view count
        val viewCountText = videoRenderer.optJSONObject("viewCountText")?.optString("simpleText")
            ?: videoRenderer.optJSONObject("shortViewCountText")?.optString("simpleText")
            ?: videoRenderer.optJSONObject("shortViewCountText")?.optJSONArray("runs")?.optJSONObject(0)?.optString("text")
            ?: ""

        // Extract duration
        val durationText = videoRenderer.optJSONObject("lengthText")?.optString("simpleText") 
            ?: videoRenderer.optJSONObject("lengthText")?.optJSONObject("accessibility")?.optJSONObject("accessibilityData")?.optString("label")?.let { 
                // Convert "3 minutes, 45 seconds" to "3:45"
                val mins = Regex("(\\d+) minute").find(it)?.groupValues?.get(1)?.toIntOrNull() ?: 0
                val secs = Regex("(\\d+) second").find(it)?.groupValues?.get(1)?.toIntOrNull() ?: 0
                String.format("%d:%02d", mins, secs)
            }
            ?: "0:00"
        val durationSeconds = parseDurationToSeconds(durationText)

        // Extract thumbnail
        val thumbnails = videoRenderer.optJSONObject("thumbnail")?.optJSONArray("thumbnails")
        val thumbnailUrl = thumbnails?.let {
            // Get highest quality thumbnail
            var bestUrl: String? = null
            var maxWidth = 0
            for (i in 0 until it.length()) {
                val thumb = it.optJSONObject(i)
                val width = thumb?.optInt("width", 0) ?: 0
                if (width >= maxWidth) {
                    maxWidth = width
                    bestUrl = thumb?.optString("url")
                }
            }
            bestUrl ?: it.optJSONObject(it.length() - 1)?.optString("url")
        }

        // Extract channel icon
        var channelId: String? = null

        // 1. Try directly from channelThumbnailSupportedRenderers
        val channelThumbnails = videoRenderer.optJSONObject("channelThumbnailSupportedRenderers")
            ?.optJSONObject("channelThumbnailWithLinkRenderer")
            ?.optJSONObject("thumbnail")
            ?.optJSONArray("thumbnails")
            // A gridVideoRenderer (the Hype page) keeps it here instead.
            ?: videoRenderer.optJSONObject("channelThumbnail")?.optJSONArray("thumbnails")

        var channelIconUrl = channelThumbnails?.let {
            it.optJSONObject(it.length() - 1)?.optString("url")
        }

        // 2. Try to extract channelId and icon from channelObj navigationEndpoint
        try {
            val runs = channelObj?.optJSONArray("runs")
            if (runs != null && runs.length() > 0) {
                val browseEndpoint = runs.optJSONObject(0)?.optJSONObject("navigationEndpoint")?.optJSONObject("browseEndpoint")
                channelId = browseEndpoint?.optString("browseId")
            }
        } catch (e: Exception) {}

        // 3. Fallback search for avatar in the whole renderer if missing
        if (channelIconUrl == null) {
            // We use the light-weight finder here since we are inside a single renderer, so recursion is shallow
            val avatarList = mutableListOf<JSONObject>()
            findAllObjects(videoRenderer, "avatar", avatarList, 0)
            for (avatar in avatarList) {
                val thumbs = avatar.optJSONArray("thumbnails")
                if (thumbs != null && thumbs.length() > 0) {
                    channelIconUrl = thumbs.optJSONObject(thumbs.length() - 1)?.optString("url")
                    break
                }
            }
        }
        // Extract upload date
        val publishedText = videoRenderer.optJSONObject("publishedTimeText")?.optString("simpleText")

        return VideoItem(
            videoId = videoId,
            title = title,
            channelName = channelName,
            channelId = channelId,
            channelIconUrl = channelIconUrl,
            thumbnailUrl = thumbnailUrl,
            duration = durationSeconds,
            viewCount = viewCountText,
            uploadedDate = publishedText,
            isLive = durationSeconds <= 0L
        )
    } catch (e: Exception) {
         return null
    }
}

/**
 * Continuation token of a FEwhat_to_watch rich-grid browse response:
 * tabs[0].tabRenderer.content.richGridRenderer.contents holds a trailing
 * continuationItemRenderer whose continuationEndpoint.continuationCommand
 * carries the token for the next /browse page. Verified July 2026.
 */
internal fun extractRichGridContinuation(root: JSONObject): String? {
    val tabs = root.optJSONObject("contents")
        ?.optJSONObject("twoColumnBrowseResultsRenderer")
        ?.optJSONArray("tabs")
        ?: root.optJSONObject("contents")
            ?.optJSONObject("singleColumnBrowseResultsRenderer")
            ?.optJSONArray("tabs")
    val contents = tabs?.optJSONObject(0)
        ?.optJSONObject("tabRenderer")
        ?.optJSONObject("content")
        ?.optJSONObject("richGridRenderer")
        ?.optJSONArray("contents")
        ?: return null
    for (i in 0 until contents.length()) {
        val token = contents.optJSONObject(i)
            ?.optJSONObject("continuationItemRenderer")
            ?.optJSONObject("continuationEndpoint")
            ?.optJSONObject("continuationCommand")
            ?.optString("token")
            ?.takeIf { it.isNotBlank() }
        if (token != null) return token
    }
    return null
}

/** All shortsLockupViewModels of a response, deduped, in shelf order. */
internal fun parseShortsLockups(root: JSONObject): List<ShortsItem> {
    val lockups = mutableListOf<JSONObject>()
    findObjectsByKey(root, "shortsLockupViewModel", lockups)
    return lockups.mapNotNull { parseShortsLockup(it) }
        .distinctBy { it.videoId }
        .take(30)
}

/**
 * shortsLockupViewModel: videoId + sequenceParams live in
 * onTap.innertubeCommand.reelWatchEndpoint, title/views in
 * overlayMetadata.primaryText/secondaryText, portrait thumbnail in the
 * reelWatchEndpoint (1080x1920 frame0).
 */
internal fun parseShortsLockup(lockup: JSONObject): ShortsItem? {
    return try {
        val reel = lockup.optJSONObject("onTap")
            ?.optJSONObject("innertubeCommand")
            ?.optJSONObject("reelWatchEndpoint") ?: return null
        val base = parseReelWatchEndpoint(reel) ?: return null

        val overlay = lockup.optJSONObject("overlayMetadata")
        val title = overlay?.optJSONObject("primaryText")?.optString("content")
            ?.takeIf { it.isNotBlank() } ?: ""
        val viewCount = overlay?.optJSONObject("secondaryText")?.optString("content")
            ?.takeIf { it.isNotBlank() } ?: ""

        // Prefer the lockup's own thumbnailViewModel (sized variants) over
        // the reel endpoint's single 1080x1920 frame
        val sources = lockup.optJSONObject("thumbnailViewModel")
            ?.optJSONObject("image")?.optJSONArray("sources")
        val lockupThumb = sources?.optJSONObject(sources.length() - 1)
            ?.optString("url")?.takeIf { it.isNotBlank() }

        base.copy(
            title = title,
            viewCount = viewCount,
            thumbnailUrl = lockupThumb ?: base.thumbnailUrl
        )
    } catch (e: Exception) {
        KLog.w(YOUTUBE_TAG, "parseShortsLockup failed", e)
        null
    }
}

/** reelWatchEndpoint: videoId, portrait thumbnail and sequence seed. */
private fun parseReelWatchEndpoint(reel: JSONObject): ShortsItem? =
    parseShortsEndpoint(reel)

/**
 * Every video on an Explore page ([com.ivor.ivormusic.data.ExploreTopic]), in
 * the order the page lists them, each once.
 *
 * The pages mix four card shapes, so this walks the whole response rather
 * than a known path. A `videoCardRenderer` (Gaming) names its channel under
 * `bylineText`, which [parseVideoRenderer] does not read, so it is lent as
 * `shortBylineText`; a lockup that is not a video (a playlist, a channel)
 * parses to nothing. Shorts shelves (`reelItemRenderer`) are left out.
 */
internal fun parseExploreVideos(root: JSONObject): List<VideoItem> {
    val videos = LinkedHashMap<String, VideoItem>()
    fun visit(node: Any?) {
        when (node) {
            is JSONObject -> {
                val iterator = node.keys()
                while (iterator.hasNext()) {
                    val key = iterator.next()
                    val value = node.opt(key)
                    val parsed = when (key) {
                        "videoRenderer", "gridVideoRenderer" -> parseVideoRenderer(value as? JSONObject)
                        "videoCardRenderer" -> (value as? JSONObject)?.let { card ->
                            if (!card.has("shortBylineText")) {
                                card.optJSONObject("bylineText")?.let { card.put("shortBylineText", it) }
                            }
                            parseVideoRenderer(card)
                        }
                        "lockupViewModel" -> parseLockupViewModel(value as? JSONObject)
                        else -> null
                    }
                    if (parsed != null) {
                        videos.putIfAbsent(parsed.videoId, parsed)
                    } else if (key != "reelItemRenderer" && key != "shortsLockupViewModel") {
                        visit(value)
                    }
                }
            }
            is JSONArray -> for (i in 0 until node.length()) visit(node.opt(i))
        }
    }
    visit(root)
    return videos.values.toList()
}

/**
 * A film in search (`movieRenderer`, verified November 2026: title, length,
 * "YouTube Movies & TV" byline, and `offerButtons` reading "Buy or rent").
 * Search used to skip these entirely; they now come through marked paid so
 * they can be badged or hidden (#379). A film whose offer says it is free
 * stays unmarked.
 */
internal fun parseMovieRenderer(renderer: JSONObject): VideoItem? {
    val video = parseVideoRenderer(renderer) ?: return null
    val offers = mutableListOf<JSONObject>()
    findObjectsByKey(renderer.optJSONArray("offerButtons") ?: return video, "buttonRenderer", offers)
    val offerText = offers.joinToString(" ") { getRunText(it.optJSONObject("text")).orEmpty() }
    val free = offerText.contains("free", ignoreCase = true)
    return if (offers.isEmpty() || free) video else video.copy(access = com.ivor.ivormusic.data.VideoAccess.PAID)
}

/**
 * The day each video in a watch-history page was filed under, from the
 * headings of FEhistory's date-grouped sections, keyed by video id.
 *
 * [judgement] The heading's own shape has not been probed (the pinned history
 * fixtures carry `"header": {}`), so this does not assume one: it reads every
 * piece of text under the section's `header` and keeps the first that
 * [com.ivor.ivormusic.data.youTubeHistoryHeadingDay] recognises as a day. A
 * section whose heading says anything else leaves its videos undated, which a
 * history search files under "date unknown" rather than under a guess.
 */
internal fun parseHistorySectionDays(
    root: JSONObject,
    today: java.time.LocalDate
): Map<String, java.time.LocalDate> {
    val sections = mutableListOf<JSONObject>()
    findObjectsByKey(root, "itemSectionRenderer", sections)
    val days = LinkedHashMap<String, java.time.LocalDate>()
    for (section in sections) {
        val header = section.optJSONObject("header") ?: continue
        val day = headingTexts(header).firstNotNullOfOrNull {
            com.ivor.ivormusic.data.youTubeHistoryHeadingDay(it, today)
        } ?: continue
        val contents = section.optJSONArray("contents") ?: continue
        for (i in 0 until contents.length()) {
            val item = contents.optJSONObject(i) ?: continue
            val videoId = item.optJSONObject("videoRenderer")?.optString("videoId")?.takeIf { it.isNotBlank() }
                ?: item.optJSONObject("lockupViewModel")?.optString("contentId")?.takeIf { it.isNotBlank() }
                ?: continue
            days.putIfAbsent(videoId, day)
        }
    }
    return days
}

/** Every string under [node] held by a `text`, `simpleText` or `content` key, in document order. */
private fun headingTexts(node: Any?, out: MutableList<String> = mutableListOf()): List<String> {
    when (node) {
        is JSONObject -> node.keys().forEach { key ->
            val value = node.opt(key)
            if (value is String && key in HEADING_TEXT_KEYS) out += value else headingTexts(value, out)
        }
        is org.json.JSONArray -> for (i in 0 until node.length()) headingTexts(node.opt(i), out)
    }
    return out
}

private val HEADING_TEXT_KEYS = setOf("text", "simpleText", "content")
