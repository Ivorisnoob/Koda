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
import com.ivor.ivormusic.data.ThemePreferences
import com.ivor.ivormusic.data.VideoItem
import com.ivor.ivormusic.data.VideoQuality
import com.ivor.ivormusic.data.VideoStreamResult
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

internal enum class CastPhase { PHONE, CONFIRM, LOADING, STARTING, REMOTE, RECONNECTING, RETURNING }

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
    val online: Boolean = false,
) {
    val remote get() = when (phase) {
        CastPhase.PHONE, CastPhase.CONFIRM, CastPhase.LOADING -> false
        else -> true
    }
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
    private var callback: RemoteMediaClient.Callback? = null
    private var source: Uri? = null
    private var online: VideoQuality? = null
    private var videoId: String? = null
    private var server: CastFileServer? = null
    private var prepareJob: Job? = null
    private var timeout: Job? = null
    private var generation = 0
    private var attempt: CastHandoff? = null
    private var receiverId: String? = null

    fun selectOnline(item: VideoItem, streams: VideoStreamResult) {
        if (state.value.remote) return
        reset()
        online = directCastCandidate(item, streams, System.currentTimeMillis() / 1000) ?: return
        videoId = item.videoId
        initialize()
    }

    fun select(uri: Uri) {
        reset()
        if (!castCandidate(true, uri.scheme, uri.authority)) {
            mutable.value = VideoCastState(unavailable = R.string.video_cast_format)
            return
        }
        source = uri
        initialize()
    }

    private fun initialize() {
        val token = generation
        val uri = source
        mutable.value = VideoCastState(unavailable = R.string.video_cast_checking)
        prepareJob = scope.launch {
            if (uri != null && !withContext(Dispatchers.IO) {
                    runCatching { openCastFile(context, uri).close() }.isSuccess
                }
            ) {
                mutable.value = VideoCastState(unavailable = R.string.video_cast_format)
                return@launch
            }
            runCatching {
                CastContext.getSharedInstance(context, Dispatchers.IO.asExecutor())
                    .addOnCompleteListener { task ->
                        if (generation != token) return@addOnCompleteListener
                        runCatching {
                            manager = task.result.sessionManager.also {
                                it.addSessionManagerListener(this@VideoCastController, CastSession::class.java)
                            }
                            mutable.value = VideoCastState(unavailable = null)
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
        if (manager?.currentCastSession !== route || session != null || !route.isConnected) return
        session = route
        val device = route.castDevice
        if (device?.hasCapability(CastDevice.CAPABILITY_VIDEO_OUT) != true) {
            message(R.string.video_cast_network)
            end()
            return
        }
        receiverId = device.deviceId
        mutable.value = VideoCastState(CastPhase.CONFIRM, device.friendlyName, null, online = online != null)
    }

    private fun readyPlayer(): Player? = player()?.takeIf {
        val item = it.currentMediaItem
        it.playbackState == Player.STATE_READY && it.duration > 0 && item != null &&
            if (online != null) item.mediaId == videoId else item.localConfiguration?.uri == source
    }

    fun start() {
        if (state.value.phase != CastPhase.CONFIRM) return
        val route = session ?: return
        val peer = route.castDevice?.inetAddress
        val remote = route.remoteMediaClient
        val direct = online
        val uri = source
        if (remote == null || !route.isConnected || readyPlayer() == null ||
            (direct == null && (peer == null || uri == null))
        ) {
            message(R.string.video_cast_network)
            end()
            return
        }
        val load = CastHandoff()
        attempt = load
        mutable.value = state.value.copy(phase = CastPhase.LOADING)
        armTimeout(load)
        prepareJob = scope.launch {
            var pending: CastFileServer? = null
            try {
                val url = withContext(Dispatchers.IO) {
                    if (direct != null) {
                        check(!ThemePreferences.isLocalOnly(context) && probeDirectCast(direct.url))
                        direct.url
                    } else {
                        val address = localAddress(context, requireNotNull(peer))
                        val file = openCastFile(context, requireNotNull(uri))
                        try {
                            CastFileServer(file, address, peer).also { pending = it }.url
                        } catch (error: Exception) {
                            file.close()
                            throw error
                        }
                    }
                }
                if (attempt !== load) return@launch
                val local = checkNotNull(readyPlayer())
                check(route.isConnected && route === session && route.remoteMediaClient === remote)
                server = pending
                pending = null
                attach(remote)
                val media = MediaInfo.Builder(load.id)
                    .setContentUrl(url)
                    .setContentType("video/mp4")
                    .setStreamType(MediaInfo.STREAM_TYPE_BUFFERED)
                    .setStreamDuration(local.duration)
                    .setMetadata(MediaMetadata(MediaMetadata.MEDIA_TYPE_MOVIE).apply {
                        putString(MediaMetadata.KEY_TITLE, context.getString(R.string.video_cast_title))
                    }).build()
                // A cancelled or superseded LOAD can arrive late. It must never start audio.
                val request = MediaLoadRequestData.Builder().setMediaInfo(media)
                    .setAutoplay(false).setCurrentTime(local.currentPosition.coerceAtLeast(0)).build()
                remote.load(request).setResultCallback { result ->
                    if (attempt !== load || client !== remote) return@setResultCallback
                    if (!result.status.isSuccess) return@setResultCallback fail()
                    load.acknowledge()
                    update()
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                if (attempt === load) fail()
            } finally {
                pending?.close()
            }
        }
    }

    private fun attach(remote: RemoteMediaClient?) {
        callback?.let { client?.unregisterCallback(it) }
        client = remote
        callback = null
        if (remote == null) return
        val listener = object : RemoteMediaClient.Callback() {
            override fun onStatusUpdated() {
                if (callback === this) update()
            }
            override fun onMediaError(error: MediaError) {
                if (callback === this && ownsMedia()) fail()
            }
        }
        callback = listener
        remote.registerCallback(listener)
    }

    private fun ownsMedia() = attempt?.owns(client?.mediaInfo?.contentId) == true

    private fun update() {
        val remote = client ?: return
        val load = attempt ?: return
        val phase = state.value.phase
        if (phase == CastPhase.RETURNING) return
        val status = remote.mediaStatus
        val event = receiverUpdate(phase, ownsMedia(), status?.playerState, status?.idleReason)
        load.observe(remote.mediaInfo?.contentId, event)
        when (event) {
            ReceiverUpdate.WAIT -> Unit
            ReceiverUpdate.DETACH -> end(stop = false)
            ReceiverUpdate.FAILED -> fail()
            ReceiverUpdate.FINISHED -> end(stop = false, completed = true)
            ReceiverUpdate.BUFFERING -> mutable.value = state.value.copy(buffering = true)
            ReceiverUpdate.PLAYING, ReceiverUpdate.PAUSED -> {
                if (!load.committed) {
                    // Even a PLAYING event is unexpected before our paused load completes.
                    if (event == ReceiverUpdate.PLAYING) return fail()
                    val local = readyPlayer() ?: return end()
                    if (!load.commit(PlaybackPoint(local.currentPosition.coerceAtLeast(0), local.playWhenReady))) return
                    local.pause()
                    onTransfer(true)
                    mutable.value = state.value.copy(phase = CastPhase.STARTING, buffering = true)
                    val seek = MediaSeekOptions.Builder().setPosition(load.point.positionMs)
                        .setResumeState(if (load.point.play) MediaSeekOptions.RESUME_STATE_PLAY else MediaSeekOptions.RESUME_STATE_PAUSE)
                        .build()
                    runCatching {
                        remote.seek(seek).setResultCallback { result ->
                            if (attempt !== load || client !== remote || state.value.phase != CastPhase.STARTING) {
                                return@setResultCallback
                            }
                            if (!result.status.isSuccess || !ownsMedia()) return@setResultCallback fail()
                            mutable.value = state.value.copy(phase = CastPhase.REMOTE)
                            update()
                        }
                    }.onFailure { fail() }
                    return
                }
                if (phase == CastPhase.STARTING) return
                timeout?.cancel()
                val playing = event == ReceiverUpdate.PLAYING
                load.sample(remote.mediaInfo?.contentId, remote.approximateStreamPosition, playing)
                mutable.value = state.value.copy(phase = CastPhase.REMOTE, playing = playing, buffering = false)
            }
        }
    }

    fun sample(): Long {
        val load = attempt ?: return 0L
        val remote = client
        if (remote != null && state.value.phase == CastPhase.REMOTE) {
            load.sample(remote.mediaInfo?.contentId, remote.approximateStreamPosition)
        }
        return load.point.positionMs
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

    private fun armTimeout(load: CastHandoff, millis: Long = 30_000) {
        timeout?.cancel()
        timeout = scope.launch {
            delay(millis)
            if (attempt === load) fail()
        }
    }

    private fun fail() {
        val direct = online != null
        message(if (direct) R.string.video_cast_online_failed else R.string.video_cast_failed)
        end()
        if (direct) mutable.value = VideoCastState()
    }

    /** Resume locally only after STOP succeeds for this exact transfer. */
    fun playHere() {
        val remote = client ?: return
        val load = attempt ?: return
        if (state.value.phase != CastPhase.REMOTE) return
        sample()
        if (!load.beginReturn(remote.mediaInfo?.contentId)) return
        mutable.value = state.value.copy(phase = CastPhase.RETURNING, playing = false)
        armTimeout(load, 8_000)
        runCatching {
            remote.stop().setResultCallback { result ->
                if (attempt !== load || client !== remote) return@setResultCallback
                end(stop = false, stopped = result.status.isSuccess)
            }
        }.onFailure { end(stop = false) }
    }

    fun end(stop: Boolean = true, restore: Boolean = true, stopped: Boolean = false, completed: Boolean = false) {
        val route = session ?: return
        session = null
        timeout?.cancel()
        prepareJob?.cancel()
        val owned = ownsMedia()
        val remote = client
        val point = attempt?.finish(stopped, completed)
        attempt = null
        attach(null)
        if (stop && owned) runCatching { remote?.stop() }
        server?.close()
        server = null
        mutable.value = VideoCastState(unavailable = null)
        if (manager?.currentCastSession === route && (route.isConnected || route.isSuspended)) {
            manager?.endCurrentSession(false)
        }
        if (point != null && restore) {
            player()?.seekTo(point.positionMs)
            onTransfer(false)
            if (point.play) player()?.play()
        }
    }

    fun reset() {
        generation++
        prepareJob?.cancel()
        end(restore = false)
        manager?.removeSessionManagerListener(this, CastSession::class.java)
        manager = null
        source = null
        online = null
        videoId = null
        receiverId = null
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
        val load = attempt
        if (load == null || state.value.phase != CastPhase.REMOTE) {
            if (state.value.phase == CastPhase.LOADING) fail() else end(stop = false)
            return
        }
        sample()
        attach(null)
        mutable.value = state.value.copy(phase = CastPhase.RECONNECTING, playing = false)
        armTimeout(load)
    }

    override fun onSessionResuming(session: CastSession, id: String) = Unit
    override fun onSessionResumeFailed(session: CastSession, error: Int) {
        if (state.value.phase == CastPhase.RECONNECTING && session.castDevice?.deviceId == receiverId) fail()
    }

    override fun onSessionResumed(session: CastSession, suspended: Boolean) {
        if (manager?.currentCastSession !== session) return
        if (this.session == null) return confirm(session)
        if (state.value.phase != CastPhase.RECONNECTING) return
        if (session.castDevice?.deviceId != receiverId) return end(stop = false)
        this.session = session
        attach(session.remoteMediaClient)
        client?.requestStatus()
        update()
    }
}
