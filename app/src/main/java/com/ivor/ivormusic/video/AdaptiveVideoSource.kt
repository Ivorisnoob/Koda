package com.ivor.ivormusic.video

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.exoplayer.dash.DashMediaSource
import androidx.media3.exoplayer.dash.manifest.AdaptationSet
import androidx.media3.exoplayer.dash.manifest.BaseUrl
import androidx.media3.exoplayer.dash.manifest.DashManifest
import androidx.media3.exoplayer.dash.manifest.Period
import androidx.media3.exoplayer.dash.manifest.RangedUri
import androidx.media3.exoplayer.dash.manifest.Representation
import androidx.media3.exoplayer.dash.manifest.SegmentBase
import androidx.media3.exoplayer.source.MediaSource
import com.ivor.ivormusic.data.VideoRendition

/**
 * The picture half of an "Auto" quality: a DASH source over files the resolver
 * already found, described in memory rather than fetched as a manifest.
 *
 * Each codec family is a set of its own, so the player picks the family this
 * phone decodes best and then moves only within it.
 */
@OptIn(UnstableApi::class)
internal fun adaptiveVideoSource(
    renditions: List<VideoRendition>,
    mediaItem: MediaItem,
    dataSourceFactory: DataSource.Factory,
    /** The key a rendition's bytes are cached under, shared with the fixed quality of the same file. */
    cacheKey: (VideoRendition) -> String?,
): MediaSource {
    val sets = renditions.groupBy { it.codecFamily }.values.mapIndexed { index, family ->
        AdaptationSet(
            index.toLong(),
            C.TRACK_TYPE_VIDEO,
            family.map { it.toRepresentation(cacheKey(it)) },
            emptyList(),
            emptyList(),
            emptyList(),
        )
    }
    val manifest = DashManifest(
        C.TIME_UNSET,
        renditions.maxOf { it.durationMs },
        C.TIME_UNSET,
        false,
        C.TIME_UNSET,
        C.TIME_UNSET,
        C.TIME_UNSET,
        C.TIME_UNSET,
        null,
        null,
        null,
        listOf(Period(null, 0L, sets)),
        emptyList(),
    )
    return DashMediaSource.Factory(dataSourceFactory).createMediaSource(manifest, mediaItem)
}

@OptIn(UnstableApi::class)
private fun VideoRendition.toRepresentation(cacheKey: String?): Representation {
    val format = Format.Builder()
        .setId(label + "-" + codecFamily)
        .setContainerMimeType(containerMimeType)
        .setSampleMimeType(androidx.media3.common.MimeTypes.getMediaMimeType(codecs))
        .setCodecs(codecs)
        .setPeakBitrate(bitrate)
        .setWidth(width)
        .setHeight(height)
        .setFrameRate(if (frameRate > 0) frameRate.toFloat() else Format.NO_VALUE.toFloat())
        .build()
    return Representation.SingleSegmentRepresentation(
        0L,
        format,
        listOf(BaseUrl(url)),
        SegmentBase.SingleSegmentBase(
            RangedUri(null, header.first, header.length),
            1L,
            0L,
            index.first,
            index.length,
        ),
        null,
        emptyList(),
        emptyList(),
        cacheKey,
        contentLength,
    )
}

private val LongRange.length: Long get() = last - first + 1
