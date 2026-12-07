package com.ivor.ivormusic.data.lossless

import java.util.concurrent.ConcurrentHashMap

/** Where a lossless song being played was resolved from. */
enum class LosslessOrigin { SERVER, KEPT }

/**
 * Where one song came from, and which server handed it out when one did.
 * [serverName] is the name at the time, so the sheet still says it after the
 * server is renamed or removed; a kept song read back from disk names none.
 */
data class LosslessOriginInfo(
    val origin: LosslessOrigin,
    val serverId: String? = null,
    val serverName: String? = null,
)

/**
 * The last lossless resolution of each song, for the quality sheet's Source
 * line and for resting the server whose stream failed: the service resolves,
 * the sheet reads.
 *
 * Transport in the sense invariant 6 draws, like `VisualizerBus`: bounded,
 * never persisted, nothing a listener entered, and wrong only in the
 * harmless direction (an answer one resolution old).
 */
object LosslessOrigins {
    private const val MAX = 256
    private val origins = ConcurrentHashMap<String, LosslessOriginInfo>()

    fun record(songId: String, origin: LosslessOrigin, server: LosslessServer? = null) {
        if (origins.size > MAX) origins.clear()
        // A kept song read back from disk does not know its server; this
        // process may still remember which one it was played from.
        val earlier = origins[songId]?.takeIf { server == null }
        origins[songId] = LosslessOriginInfo(
            origin,
            server?.id ?: earlier?.serverId,
            server?.displayName ?: earlier?.serverName
        )
    }

    fun of(songId: String): LosslessOrigin? = origins[songId]?.origin

    fun info(songId: String): LosslessOriginInfo? = origins[songId]
}
