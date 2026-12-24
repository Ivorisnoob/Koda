package com.ivor.ivormusic.data

import org.json.JSONObject

/**
 * One file of a video that the player can enter part-way: where its header and
 * its segment index sit, and how much connection it needs.
 */
data class VideoRendition(
    /** What the menu calls it, e.g. "1080p60". */
    val label: String,
    val url: String,
    /** e.g. "video/mp4". */
    val containerMimeType: String,
    val codecs: String,
    /** Peak, in bits per second. */
    val bitrate: Int,
    val width: Int,
    val height: Int,
    val frameRate: Int,
    /** Inclusive byte ranges, as YouTube declares them. */
    val header: LongRange,
    val index: LongRange,
    val durationMs: Long,
    val contentLength: Long,
) {
    /** The decoder family: renditions of one family can follow each other without a new decoder. */
    val codecFamily: String get() = codecs.substringBefore('.').lowercase()
}

/**
 * The "Auto" entries for a finished video: one per dynamic range that has at
 * least two renditions to move between, HDR first.
 *
 * YouTube's own adaptive manifest is not needed. Every file in a native player
 * response names its header and index ranges, which is all an adaptive source
 * asks for, so Auto plays the same URLs as the fixed qualities: same cache
 * entries, same soundtrack choice, no extra request.
 *
 * AV1 is offered only where nothing else is. It is the order the fixed ladder
 * uses too, and it keeps Auto on decoders the app already runs on.
 *
 * Empty for a live stream, whose own manifest does this job.
 */
internal fun autoVideoQualities(
    streamingData: JSONObject,
    qualities: List<VideoQuality>,
    includeHdr: Boolean,
): List<VideoQuality> {
    if (qualities.any(VideoQuality::isLive)) return emptyList()
    // Any split entry will do: they all carry the one original soundtrack.
    val split = qualities.firstOrNull { it.delivery == VideoStreamDelivery.SPLIT_VIDEO_AUDIO }
        ?: return emptyList()
    val formats = streamingData.optJSONArray("adaptiveFormats") ?: return emptyList()

    return (0 until formats.length())
        .mapNotNull(formats::optJSONObject)
        .mapNotNull { format ->
            format.toRendition()?.let { rendition ->
                youtubeVideoDynamicRange(
                    qualityLabel = format.optString("qualityLabel"),
                    transferCharacteristics = format.optJSONObject("colorInfo")
                        ?.optString("transferCharacteristics"),
                ) to rendition
            }
        }
        .groupBy({ it.first }, { it.second })
        .filterKeys { includeHdr || it == VideoDynamicRange.SDR }
        .mapNotNull { (range, all) ->
            val families = all.groupBy { it.codecFamily }.filterValues { it.size > 1 }
            val usable = families.filterKeys { it != AV1_FAMILY }.ifEmpty { families }
                .values.flatten()
                .sortedByDescending { it.bitrate }
            val top = usable.firstOrNull() ?: return@mapNotNull null
            VideoQuality(
                resolution = "Auto",
                url = top.url,
                audioUrl = split.audioUrl,
                sourceAspectRatio = split.sourceAspectRatio,
                dynamicRange = range,
                renditions = usable,
            )
        }
        .sortedByDescending { it.isHdr }
}

private const val AV1_FAMILY = "av01"

private fun JSONObject.toRendition(): VideoRendition? {
    val mimeType = optString("mimeType")
    if (!mimeType.startsWith("video/")) return null
    val duration = optString("approxDurationMs").toLongOrNull() ?: return null
    return VideoRendition(
        label = normalizedVideoQualityLabel(optString("qualityLabel")),
        url = optString("url"),
        containerMimeType = mimeType.substringBefore(';').trim(),
        codecs = mimeType.substringAfter("codecs=\"", "").substringBefore('"'),
        bitrate = optInt("bitrate"),
        width = optInt("width"),
        height = optInt("height"),
        frameRate = optInt("fps"),
        header = byteRange("initRange") ?: return null,
        index = byteRange("indexRange") ?: return null,
        durationMs = duration,
        contentLength = optString("contentLength").toLongOrNull() ?: -1L,
    ).takeIf {
        it.url.isNotEmpty() && it.label.isNotEmpty() && it.codecs.isNotEmpty() &&
            it.bitrate > 0 && it.durationMs > 0 && it.width > 0 && it.height > 0
    }
}

private fun JSONObject.byteRange(key: String): LongRange? {
    val range = optJSONObject(key) ?: return null
    val start = range.optString("start").toLongOrNull() ?: return null
    val end = range.optString("end").toLongOrNull() ?: return null
    return (start..end).takeUnless(LongRange::isEmpty)
}
