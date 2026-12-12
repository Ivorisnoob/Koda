package com.ivor.ivormusic.video.cast

import android.content.Context
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.MediaStore
import java.net.Inet4Address
import java.net.InetAddress
import java.nio.ByteBuffer

/** Only device media is eligible for local file serving. Online candidates never enter this path. */
internal fun castCandidate(local: Boolean, scheme: String?, authority: String?) =
    local && scheme == "content" && authority == MediaStore.AUTHORITY

/** Conservative common denominator for the Default Media Receiver. */
internal fun supportedAvc(
    profile: Int, level: Int, width: Int, height: Int, fps: Int, audioObjectType: Int, channels: Int,
): Boolean = profile in setOf(66, 77, 100) && level in 10..41 &&
    width in 1..1920 && height in 1..1080 && fps in 1..30 &&
    audioObjectType == 2 && channels in 1..2

/** Validate the descriptor we actually serve. The local quality label always says MP4. */
internal fun openCastFile(context: Context, uri: Uri): ParcelFileDescriptor.AutoCloseInputStream {
    require(castCandidate(true, uri.scheme, uri.authority))
    val descriptor = requireNotNull(context.contentResolver.openFileDescriptor(uri, "r"))
    val file = ParcelFileDescriptor.AutoCloseInputStream(descriptor)
    try {
        require(descriptor.statSize > 0)
        val metadata = MediaMetadataRetriever()
        try {
            metadata.setDataSource(file.fd)
            require(metadata.extractMetadata(MediaMetadataRetriever.METADATA_KEY_MIMETYPE) == "video/mp4")
        } finally {
            metadata.release()
        }
        val extractor = MediaExtractor()
        try {
            extractor.setDataSource(file.fd)
            require(extractor.drmInitData == null && extractor.trackCount == 2)
            val tracks = (0 until 2).map(extractor::getTrackFormat)
            val video = tracks.single { it.getString(MediaFormat.KEY_MIME) == MediaFormat.MIMETYPE_VIDEO_AVC }
            val audio = tracks.single { it.getString(MediaFormat.KEY_MIME) == MediaFormat.MIMETYPE_AUDIO_AAC }
            // MediaExtractor returns Annex B SPS (start code, NAL, profile, flags, level)
            // and AudioSpecificConfig (first five bits are the AAC object type).
            val sps = requireNotNull(video.getByteBuffer("csd-0"))
            val aac = requireNotNull(audio.getByteBuffer("csd-0"))
            require(sps.order(java.nio.ByteOrder.BIG_ENDIAN).getInt(0) == 1 && sps.get(4).toInt() and 31 == 7)
            require(supportedAvc(
                sps.get(5).toInt(), sps.get(7).toInt(),
                video.getInteger(MediaFormat.KEY_WIDTH), video.getInteger(MediaFormat.KEY_HEIGHT),
                video.getInteger(MediaFormat.KEY_FRAME_RATE), aac.get(0).toInt() ushr 3 and 31,
                audio.getInteger(MediaFormat.KEY_CHANNEL_COUNT),
            ))
        } finally {
            extractor.release()
        }
        return file
    } catch (error: Exception) {
        file.close()
        throw error
    }
}

/** Only bind a private, directly connected Wi-Fi/Ethernet interface. Never VPN or cellular. */
internal fun localAddress(context: Context, peer: InetAddress): InetAddress {
    require(peer is Inet4Address && peer.isSiteLocalAddress)
    val manager = requireNotNull(context.getSystemService(ConnectivityManager::class.java))
    val network = requireNotNull(manager.activeNetwork)
    val caps = requireNotNull(manager.getNetworkCapabilities(network))
    require(caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN))
    require(caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
        caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET))
    return requireNotNull(manager.getLinkProperties(network)).linkAddresses.first {
        sameLan(it.address, peer, it.prefixLength)
    }.address
}

// IpPrefix(InetAddress, Int) is only public from API 33.
internal fun sameLan(local: InetAddress, peer: InetAddress, prefix: Int): Boolean {
    if (local !is Inet4Address || peer !is Inet4Address || prefix !in 1..32 ||
        !local.isSiteLocalAddress || !peer.isSiteLocalAddress || local == peer
    ) return false
    val difference = ByteBuffer.wrap(local.address).int xor ByteBuffer.wrap(peer.address).int
    return difference.countLeadingZeroBits() >= prefix
}
