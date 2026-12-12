package com.ivor.ivormusic.video.cast

import android.content.Context
import android.net.Uri
import android.widget.Toast
import androidx.media3.common.Player
import com.google.android.gms.cast.CastDevice
import com.google.android.gms.cast.MediaError
import com.google.android.gms.cast.MediaInfo
import com.google.android.gms.cast.MediaLoadRequestData
import com.google.android.gms.cast.MediaMetadata
import com.google.android.gms.cast.MediaSeekOptions
import com.google.android.gms.cast.MediaStatus
import com.google.android.gms.cast.framework.CastContext
import com.google.android.gms.cast.framework.CastSession
import com.google.android.gms.cast.framework.SessionManager
import com.google.android.gms.cast.framework.SessionManagerListener
import com.google.android.gms.cast.framework.media.RemoteMediaClient
import com.ivor.ivormusic.R
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.asExecutor
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal enum class CastPhase { PHONE, CONFIRM, LOADING, REMOTE, RECONNECTING }

internal enum class ReceiverUpdate { WAIT, BUFFERING, PLAYING, PAUSED, FINISHED, FAILED, DETACH }

/**
 * Before our load completes the SDK can still report the receiver's previous
 * item. Once the receiver has accepted our URL, a replacement revokes access.
 * A resumed client can also be empty until requestStatus returns.
 */
internal fun receiverUpdate(
    phase: CastPhase,
    ownsMedia: Boolean,
    playerState: Int?,
    idleReason: Int?,
): ReceiverUpdate {
    if (phase == CastPhase.PHONE || phase == CastPhase.CONFIRM) return ReceiverUpdate.WAIT
    if (playerState == null && phase == CastPhase.RECONNECTING) return ReceiverUpdate.WAIT
    if (!ownsMedia || playerState == null) {
        return if (phase == CastPhase.LOADING) ReceiverUpdate.WAIT else ReceiverUpdate.DETACH
    }
    return when (playerState) {
        MediaStatus.PLAYER_STATE_PLAYING -> ReceiverUpdate.PLAYING
        MediaStatus.PLAYER_STATE_PAUSED -> ReceiverUpdate.PAUSED
        MediaStatus.PLAYER_STATE_BUFFERING -> ReceiverUpdate.BUFFERING
        MediaStatus.PLAYER_STATE_IDLE -> when (idleReason) {
            MediaStatus.IDLE_REASON_ERROR -> ReceiverUpdate.FAILED
            MediaStatus.IDLE_REASON_FINISHED -> ReceiverUpdate.FINISHED
            MediaStatus.IDLE_REASON_CANCELED, MediaStatus.IDLE_REASON_INTERRUPTED -> ReceiverUpdate.DETACH
            else -> if (phase == CastPhase.LOADING) ReceiverUpdate.WAIT else ReceiverUpdate.DETACH
        }
        else -> ReceiverUpdate.WAIT
    }
}

internal data class VideoCastState(
    val phase: CastPhase = CastPhase.PHONE,
    val device: String = "",
    val unavailable: Int? = R.string.video_cast_online,
    val playing: Boolean = false,
    val buffering: Boolean = false,
) {
    val remote get() = phase != CastPhase.PHONE && phase != CastPhase.CONFIRM
}

/** Main-thread, single-item sender. The ViewModel keeps its ExoPlayer throughout. */
internal class VideoCastController(
    private val context: Context,
    private val scope: CoroutineScope,
    private val player: () -> Player?,
    private val onTransfer: (remote: Boolean) -> Unit,
) : SessionManagerListener<CastSession> {
    private val mutable = MutableStateFlow(VideoCastState())
    val state = mutable.asStateFlow()
    private var manager: SessionManager? = null
    private var session: CastSession? = null
    private var client: RemoteMediaClient? = null
    private var source: Uri? = null
    private var server: CastFileServer? = null
    private var prepareJob: Job? = null
    private var timeout: Job? = null
    private var generation = 0
    private var resume = false
    private var accepted = false
    var position = 0L
        private set

    fun select(uri: Uri?) {
        reset()
        if (uri == null) return
        mutable.value = VideoCastState(unavailable = R.string.video_cast_format)
        if (!castCandidate(true, uri.scheme, uri.authority)) return
        val token = generation
        mutable.value = VideoCastState(unavailable = R.string.video_cast_checking)
        prepareJob = scope.launch {
            val compatible = withContext(Dispatchers.IO) {
                runCatching { openCastFile(context, uri).close() }.isSuccess
            }
            if (!compatible) {
                mutable.value = VideoCastState(unavailable = R.string.video_cast_format)
                return@launch
            }
            // Don't initialize Play services for online videos or music. A missing
            // Cast module (including on a de-Googled device) must never block play.
            runCatching {
                CastContext.getSharedInstance(context, Dispatchers.IO.asExecutor())
                    .addOnCompleteListener { task ->
                        if (generation != token) return@addOnCompleteListener
                        runCatching {
                            manager = task.result.sessionManager.also {
                                it.addSessionManagerListener(this@VideoCastController, CastSession::class.java)
                            }
                            source = uri
                            mutable.value = VideoCastState(unavailable = null)
                            // Never replay a file on a restored route without consent.
                            manager?.currentCastSession?.takeIf { it.isConnected }?.let(::confirm)
                        }.onFailure { unavailable() }
                    }
            }.onFailure { unavailable() }
        }
    }

    private fun unavailable() {
        mutable.value = VideoCastState(unavailable = R.string.video_cast_services)
    }

    private fun confirm(route: CastSession) {
        if (source == null || session != null) return
        session = route
        val device = route.castDevice
        if (device?.hasCapability(CastDevice.CAPABILITY_VIDEO_OUT) != true) {
            message(R.string.video_cast_network)
            end()
            return
        }
        mutable.value = VideoCastState(CastPhase.CONFIRM, device.friendlyName, null)
    }

    fun start() {
        if (state.value.phase != CastPhase.CONFIRM) return
        val route = session ?: return
        val uri = source ?: return
        val peer = route.castDevice?.inetAddress
        val remote = route.remoteMediaClient
        val local = player()
        if (peer == null || remote == null || local == null || !route.isConnected ||
            local.playbackState != Player.STATE_READY || local.duration <= 0L ||
            local.currentMediaItem?.localConfiguration?.uri != uri
        ) {
            message(R.string.video_cast_network)
            end()
            return
        }
        position = local.currentPosition.coerceAtLeast(0)
        resume = local.playWhenReady
        local.pause()
        mutable.value = state.value.copy(phase = CastPhase.LOADING)
        onTransfer(true)
        armTimeout()
        prepareJob = scope.launch {
            var pending: CastFileServer? = null
            try {
                withContext(Dispatchers.IO) {
                    val address = localAddress(context, peer)
                    val file = openCastFile(context, uri)
                    try {
                        pending = CastFileServer(file, address, peer)
                    } catch (error: Exception) {
                        file.close()
                        throw error
                    }
                }
                val stream = checkNotNull(pending)
                server = stream
                pending = null
                attach(remote)
                val media = MediaInfo.Builder(stream.url)
                    .setContentType("video/mp4")
                    .setStreamType(MediaInfo.STREAM_TYPE_BUFFERED)
                    .setStreamDuration(local.duration)
                    .setMetadata(MediaMetadata(MediaMetadata.MEDIA_TYPE_MOVIE).apply {
                        // File names, folders and provider URIs can contain private data.
                        putString(MediaMetadata.KEY_TITLE, context.getString(R.string.video_cast_title))
                    }).build()
                val request = MediaLoadRequestData.Builder()
                    .setMediaInfo(media).setAutoplay(resume).setCurrentTime(position).build()
                remote.load(request).setResultCallback { result ->
                    if (server !== stream || client !== remote || accepted) return@setResultCallback
                    if (!result.status.isSuccess) fail() else update()
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                fail()
            } finally {
                pending?.close()
            }
        }
    }

    private val callback = object : RemoteMediaClient.Callback() {
        override fun onStatusUpdated() = update()
        override fun onMediaError(error: MediaError) {
            if (client != null) fail()
        }
    }

    private fun attach(remote: RemoteMediaClient?) {
        client?.unregisterCallback(callback)
        client = remote
        remote?.registerCallback(callback)
    }

    private fun ownsMedia() = server != null && client?.mediaInfo?.contentId == server?.url

    private fun update() {
        val remote = client ?: return
        val status = remote.mediaStatus
        val event = receiverUpdate(state.value.phase, ownsMedia(), status?.playerState, status?.idleReason)
        when (event) {
            ReceiverUpdate.WAIT -> Unit
            ReceiverUpdate.DETACH -> end(stop = false)
            ReceiverUpdate.FAILED -> fail()
            ReceiverUpdate.FINISHED -> {
                position = 0
                end()
            }
            ReceiverUpdate.BUFFERING -> mutable.value = state.value.copy(buffering = true)
            ReceiverUpdate.PLAYING, ReceiverUpdate.PAUSED -> {
                timeout?.cancel()
                accepted = true
                resume = event == ReceiverUpdate.PLAYING
                mutable.value = state.value.copy(phase = CastPhase.REMOTE, playing = resume, buffering = false)
                sample()
            }
        }
    }

    fun sample(): Long {
        if (accepted && ownsMedia() && state.value.phase == CastPhase.REMOTE) {
            client?.approximateStreamPosition?.takeIf { it >= 0 }?.let { position = it }
        }
        return position
    }

    fun setPlaying(play: Boolean) {
        if (state.value.phase != CastPhase.REMOTE) {
            if (!play) end()
            return
        }
        if (!ownsMedia()) return
        val remote = client ?: return
        if (play) remote.play() else remote.pause()
    }

    fun seek(ms: Long) {
        if (state.value.phase != CastPhase.REMOTE || !ownsMedia()) return
        val target = ms.coerceIn(0L, (player()?.duration ?: 0L).coerceAtLeast(0))
        client?.seek(MediaSeekOptions.Builder().setPosition(target).build())
    }

    private fun message(id: Int) = Toast.makeText(context, id, Toast.LENGTH_LONG).show()

    private fun armTimeout() {
        timeout?.cancel()
        timeout = scope.launch {
            delay(30_000)
            fail()
        }
    }

    private fun fail() {
        message(R.string.video_cast_failed)
        end(playHere = !accepted && resume)
    }

    /** Explicit handback continues only if the receiver was playing. Disconnect stays paused. */
    fun playHere() {
        sample()
        end(playHere = resume)
    }

    fun end(playHere: Boolean = false, stop: Boolean = true, restore: Boolean = true) {
        val route = session ?: return
        val wasRemote = state.value.remote
        session = null
        timeout?.cancel()
        prepareJob?.cancel()
        val owned = ownsMedia()
        val remote = client
        attach(null)
        if (stop && owned) runCatching { remote?.stop() }
        server?.close()
        server = null
        accepted = false
        mutable.value = VideoCastState(unavailable = null)
        // A receiver takeover also leaves this sender free to cast again.
        // Disconnect without stopping another sender's content.
        if (manager?.currentCastSession === route && route.isConnected) {
            manager?.endCurrentSession(false)
        }
        if (wasRemote && restore) {
            player()?.seekTo(position)
            onTransfer(false)
            if (playHere) player()?.play()
        }
    }

    fun reset() {
        generation++
        prepareJob?.cancel()
        end(restore = false)
        manager?.removeSessionManagerListener(this, CastSession::class.java)
        manager = null
        source = null
        mutable.value = VideoCastState()
    }

    override fun onSessionStarted(session: CastSession, id: String) = confirm(session)
    override fun onSessionStartFailed(session: CastSession, error: Int) = message(R.string.video_cast_network)
    override fun onSessionStarting(session: CastSession) = Unit
    override fun onSessionEnding(session: CastSession) {
        if (session === this.session) sample()
    }

    override fun onSessionEnded(session: CastSession, error: Int) {
        if (session !== this.session) return
        if (state.value.phase == CastPhase.LOADING && error != 0) fail() else end(stop = false)
    }

    override fun onSessionSuspended(session: CastSession, reason: Int) {
        if (session !== this.session) return
        if (!accepted) {
            if (state.value.phase == CastPhase.LOADING) fail() else end(stop = false)
            return
        }
        sample()
        attach(null)
        mutable.value = state.value.copy(phase = CastPhase.RECONNECTING, playing = false)
        armTimeout()
    }

    override fun onSessionResuming(session: CastSession, id: String) = Unit
    override fun onSessionResumeFailed(session: CastSession, error: Int) {
        if (state.value.phase == CastPhase.RECONNECTING) fail()
    }

    override fun onSessionResumed(session: CastSession, suspended: Boolean) {
        if (this.session == null) return confirm(session)
        if (!accepted || state.value.phase != CastPhase.RECONNECTING) return
        if (session.castDevice?.deviceId != this.session?.castDevice?.deviceId) return end(stop = false)
        this.session = session
        attach(session.remoteMediaClient)
        client?.requestStatus()
        update()
    }
}
