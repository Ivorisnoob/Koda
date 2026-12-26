package com.ivor.ivormusic.cloud

import android.content.Context
import android.media.AudioManager
import androidx.media3.common.Player
import com.ivor.ivormusic.R
import com.ivor.ivormusic.data.LikeActions
import com.ivor.ivormusic.data.LikedSongsRepository
import com.ivor.ivormusic.data.MusicQueueItem
import com.ivor.ivormusic.data.Song
import com.ivor.ivormusic.data.SongSource
import com.ivor.ivormusic.data.YouTubeRepository
import com.ivor.ivormusic.service.EXTRA_QUEUE_ITEM_ID
import com.ivor.ivormusic.service.toPlaybackMediaItem
import com.ivor.ivormusic.service.toQueueSong
import com.ivor.ivormusic.util.KLog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString
import okio.ByteString.Companion.toByteString
import org.json.JSONArray
import org.json.JSONObject
import java.security.SecureRandom
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt
import kotlin.math.roundToLong
import com.ivor.ivormusic.data.proxy.buildThroughProxy

/**
 * What the live connection needs of the music player. MusicService answers it
 * while it runs; every call is on the main thread.
 */
interface LivePlayback {
    /** The session's player now: the crossfade engine moves it between two. */
    val player: Player

    /** The playback rate the service applies, which the player's own parameters don't show. */
    val rate: Float

    /** Next or previous as the listener's own skip: through the crossfade. */
    fun skip(forward: Boolean)

    /** The queue's occurrence ids in their order before shuffle; null while unshuffled. */
    fun unshuffledOrder(): List<String>?

    /**
     * Play here: another device takes the current play (live.md, "The play
     * carries on"). Its start, heard time and whether it was scrobbled; from now
     * it is neither counted nor scrobbled here. Null when nothing is counted.
     */
    fun handOverPlay(): CloudLive.HandedPlay?

    /** The hand-over didn't happen and this device plays on: count and scrobble the play again. */
    fun keepPlay()

    /** A play another device handed over: recorded under its start, counted on from its heard time. */
    fun carryOnPlay(play: CloudLive.CarriedPlay)
}

/**
 * Queue edits from another device, made through the screen that shows the
 * queue so its list stays the one shown. PlayerViewModel answers while it
 * lives; without it the edits go straight to the player.
 */
interface LiveQueueHost {
    fun liveAddToQueue(song: Song, playNext: Boolean)
    fun liveMoveQueueItem(occurrenceId: String, upcomingIndex: Int)
    fun liveRemoveQueueItem(occurrenceId: String)
    fun livePlaySong(song: Song)

    /** Plays an album, playlist or artist another device sent, from its first song. */
    fun livePlayQueue(songs: List<Song>)

    /** Plays a queue another device handed over; false when the player can't take it yet. */
    fun liveTake(handed: CloudLive.HandedQueue): Boolean
}

/**
 * Koda Cloud's live connection (koda-cloud `spec/v1/live.md`): which of the
 * profile's other devices are on now, what each is playing, and playing across
 * them. This device says what it plays whenever that changes; another device
 * can then control it, or take its queue over and carry on from the same
 * moment ("Play here"). Every message is sealed for the account's devices by
 * the Rust client; the server only passes them along.
 *
 * The connection is a WebSocket kept open while the profile has an account and
 * Koda is on screen or playing, as Koda for iPhone keeps it. It signs in again
 * before the session's hour ends, and comes back after a drop with jittered
 * backoff from one second to a minute.
 *
 * **Process-wide state**, as [KodaCloud] is: the settings page, the mini
 * player, the remote sheet and MusicService all act on one connection. Its
 * state changes only on the main thread.
 */
object CloudLive {
    /** What another device last said it was playing. */
    data class Presence(
        val song: Song?,
        val isPlaying: Boolean,
        /** Where it was, at [atServerMs] on the server's clock. */
        val positionMs: Long,
        val atServerMs: Long,
        val rate: Double,
        val upcomingCount: Int,
        val volumePercent: Int,
        /** When this device heard it, for the 90 seconds after which a silent device counts as idle. */
        val heardMs: Long,
    ) {
        /** The position at [serverNowMs], run forward while it plays and held inside the song. */
        fun positionAt(serverNowMs: Long): Long {
            val elapsed = if (isPlaying) ((serverNowMs - atServerMs).coerceAtLeast(0) * rate).toLong() else 0L
            val position = positionMs + elapsed
            val duration = song?.duration ?: 0L
            return if (duration > 0) position.coerceAtMost(duration) else position
        }
    }

    /** Another device of the account, connected now. */
    data class Peer(
        val id: String,
        val name: String,
        /** `android`, `ios`, `macos` or `windows`, as it said. */
        val platform: String?,
        val presence: Presence?,
    ) {
        val isPlaying: Boolean get() = presence?.isPlaying == true && presence.song != null
    }

    enum class Status { OFF, CONNECTING, CONNECTED, ELSEWHERE }

    data class State(
        val status: Status = Status.OFF,
        val peers: List<Peer> = emptyList(),
        /** The device a Play here is waiting on, while it hands its queue over. */
        val takingFrom: String? = null,
        /** Why the last Play here didn't happen, shown once. */
        val handoffFailure: Failure? = null,
        /** Whether this device's own player means to play. */
        val isPlayingHere: Boolean = false,
        /** A command given to each device, by id, until its presence says it was carried out. */
        val pending: Map<String, PendingCommand> = emptyMap(),
    ) {
        /**
         * The device this one shows and controls: one that is playing while
         * this one isn't, the one heard from last if there are several.
         */
        val remote: Peer?
            get() = if (isPlayingHere) null
            else peers.filter { it.isPlaying }.maxByOrNull { it.presence?.heardMs ?: 0L }
    }

    /** A command sent, or held to send, to another device: shown as pending, never as done. */
    data class PendingCommand(
        val id: Long,
        val action: String,
        val positionMs: Long,
        val volumePercent: Int,
        /** On its way; the device's next presence settles it. */
        val sent: Boolean = false,
    )

    /** Why a Play here failed; the screens word it. */
    sealed interface Failure {
        data class NoAnswer(val name: String) : Failure
        data class Unreachable(val name: String) : Failure
        data object NothingPlaying : Failure
        data object NotReady : Failure
    }

    /** A queue another device handed over, ready for the player. */
    data class HandedQueue(
        val items: List<MusicQueueItem>,
        val startIndex: Int,
        val positionMs: Long,
        val shuffled: Boolean,
        /** The occurrence ids in their order before shuffle; empty while unshuffled. */
        val unshuffledOrder: List<String>,
        /** A `Player.REPEAT_MODE_*` constant. */
        val repeatMode: Int,
    )

    /**
     * Something one device sends another (live.md, "Items"): a song or video,
     * or an album, playlist or artist, which travel only to be played or opened.
     */
    data class SendItem(
        /** `song`, `video`, `album`, `playlist` or `artist`. */
        val kind: String,
        /** The video id, the album's browse id, the playlist's id without `VL`, or the artist's channel id. */
        val youtubeId: String,
        val title: String,
        val artist: String,
        val artworkUrl: String?,
        val durationMs: Long = 0,
    ) {
        val isSong: Boolean get() = kind == "song" || kind == "video"

        /** The item as the client writes it, for a command and for the inbox alike. */
        fun toJson(): JSONObject = JSONObject()
            .put("kind", kind)
            .put("youtube_id", youtubeId)
            .put("title", title.take(300))
            .put("artist", artist.take(300))
            .put("artwork_url", artworkUrl.orEmpty())
            .put("duration_ms", durationMs.coerceAtLeast(0))

        /** A song or video as the player takes it; null for the other kinds. */
        fun toSong(): Song? = if (!isSong) null else Song(
            id = youtubeId,
            title = title,
            artist = artist,
            album = "",
            duration = durationMs,
            thumbnailUrl = artworkUrl,
            source = SongSource.YOUTUBE,
            isUpload = kind == "video",
        )

        companion object {
            val KINDS = setOf("song", "video", "album", "playlist", "artist")

            /** A song from this device's player or lists; null for a file, which no other device can play. */
            fun of(song: Song): SendItem? = if (!CloudLibrary.travels(song)) null else SendItem(
                kind = if (song.isUpload) "video" else "song",
                youtubeId = song.id,
                title = song.title,
                artist = song.artist,
                artworkUrl = song.highResThumbnailUrl ?: song.thumbnailUrl,
                durationMs = song.duration,
            )

            /** An item another device sent; null for a kind this version doesn't know. */
            fun from(json: JSONObject?): SendItem? {
                val kind = json?.optString("kind")?.takeIf { it in KINDS } ?: return null
                val id = json.optString("youtube_id").takeIf { it.isNotEmpty() } ?: return null
                return SendItem(
                    kind = kind,
                    youtubeId = id,
                    title = json.optString("title"),
                    artist = json.optString("artist"),
                    artworkUrl = json.optString("artwork_url").takeIf { it.isNotEmpty() },
                    durationMs = json.optLong("duration_ms").coerceAtLeast(0),
                )
            }
        }
    }

    /** The play this device hands over with its queue (`handoff_play`). */
    data class HandedPlay(val startedMs: Long, val heardMs: Long, val scrobbled: Boolean)

    /** A play another device handed over, for the queue occurrence that carries it on here. */
    data class CarriedPlay(val occurrence: String, val startedMs: Long, val heardMs: Long, val scrobbled: Boolean)

    /** How a send went: straight to the device, into the inbox for later, or nowhere. */
    enum class SendOutcome { SENT, WAITING, UNREACHABLE }

    /** An item another device asked this one to open, with who sent it when known. */
    data class Opened(val item: SendItem, val from: String?, val token: Long)

    private const val TAG = "CloudLive"

    /** How long a command waits for the connection, and then for the device to say it was done. */
    private const val COMMAND_HOLD_MS = 10_000L
    private var commandIds = 0L

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()

    /** An album, playlist or artist to open, until the app's screens take it ([consumeOpened]). */
    private val _opened = MutableStateFlow<Opened?>(null)
    val opened: StateFlow<Opened?> = _opened.asStateFlow()

    /** A song or video sent to open: the app offers to play it. */
    private val _sentSongs = kotlinx.coroutines.flow.MutableSharedFlow<Opened>(extraBufferCapacity = 4)
    val sentSongs: kotlinx.coroutines.flow.SharedFlow<Opened> = _sentSongs
    private var openedTokens = 0L

    private lateinit var app: Context
    private var started = false

    private var playback: LivePlayback? = null
    private var host: LiveQueueHost? = null
    private var foreground = false

    private var socket: WebSocket? = null
    private var runner: Job? = null
    private var wanted = false
    private var backoffMs = 1_000L
    private var retryAfterMs = 0L
    private var renewal: Job? = null
    private var heartbeat: Job? = null
    private var clock: Job? = null
    private var presenceSoon: Job? = null
    private var forgetting: Job? = null

    /** The Play here this device asked for: its nonce and the device it asked. */
    private var asked: Pair<String, String>? = null
    private var askedTimeout: Job? = null

    /** A queue this device handed over, until the other device says it plays. */
    private data class Handing(val nonce: String, val to: String, val untilMs: Long)
    private var handing: Handing? = null
    private var handingTimeout: Job? = null

    /** The `handoff_play` that came with the Play here this device asked for: its nonce and the play. */
    private var handedPlay: Pair<String, HandedPlay>? = null

    /** A carried play waiting for the player to attach. */
    private var carryPending: CarriedPlay? = null

    /** The server's clock minus this device's, for views that tick a position. */
    @Volatile private var offsetMs = 0L

    /**
     * Which run of the connection is the current one. A run that was stopped
     * can still be unwinding while the next one connects: everything it does
     * afterwards checks this, so it never touches the socket, status or peers
     * of the run that replaced it.
     */
    private var generation = 0

    /** The account the current run connects for. */
    private var connectedAccount: Long? = null

    private val http: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(0, TimeUnit.SECONDS)
            // A connection that died quietly (a network change) is found
            // within a minute rather than at the next send.
            .pingInterval(30, TimeUnit.SECONDS)
            .buildThroughProxy()
    }

    // MARK: Starting

    /** Once, from the application. */
    fun start(context: Context) {
        if (started) return
        started = true
        app = context.applicationContext
        scope.launch {
            KodaCloud.state
                .map { if (it.hasAccount && !it.isRemoved) it.account else null }
                .distinctUntilChanged()
                .collect { account -> accountChanged(account) }
        }
        scope.launch {
            // A device renamed itself: show its new name.
            KodaCloud.state.map { it.devices }.distinctUntilChanged().collect { refreshNames() }
        }
        // The media volume is part of presence, and isn't a player event.
        runCatching {
            androidx.core.content.ContextCompat.registerReceiver(
                app,
                object : android.content.BroadcastReceiver() {
                    override fun onReceive(context: Context, intent: android.content.Intent) {
                        val stream = intent.getIntExtra("android.media.EXTRA_VOLUME_STREAM_TYPE", -1)
                        if (stream == AudioManager.STREAM_MUSIC) scope.launch { publishSoon() }
                    }
                },
                android.content.IntentFilter("android.media.VOLUME_CHANGED_ACTION"),
                androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED,
            )
        }
    }

    /** Koda came to the screen, or left it. */
    fun foregroundChanged(isForeground: Boolean) {
        if (!started) return
        scope.launch {
            // Coming back to the screen is the one thing that asks a device
            // another copy of it pushed off the connection to try again.
            if (isForeground && !foreground && _state.value.status == Status.ELSEWHERE) {
                _state.update { it.copy(status = Status.OFF) }
            }
            foreground = isForeground
            reconsider()
        }
    }

    /** MusicService started: presence follows its player from now. */
    fun attach(playback: LivePlayback) {
        this.playback = playback
        carryPending?.let {
            playback.carryOnPlay(it)
            carryPending = null
        }
        if (started) playerChanged()
    }

    fun detach(playback: LivePlayback) {
        if (this.playback !== playback) return
        this.playback = null
        if (started) playerChanged()
    }

    /** The screen that shows the queue, while it lives. */
    fun setHost(host: LiveQueueHost?) {
        this.host = host
    }

    fun clearHost(host: LiveQueueHost) {
        if (this.host === host) this.host = null
    }

    /** Something the other devices see changed in the player here: play, pause, a seek, the song, the queue. */
    fun playerChanged() {
        if (!started) return
        scope.launch {
            val playing = isPlayingHere()
            if (_state.value.isPlayingHere != playing) _state.update { it.copy(isPlayingHere = playing) }
            reconsider()
            publishSoon()
            startHeartbeat()
            // Friends hear it their own way, those this account shares with.
            CloudFriends.playerChanged()
        }
    }

    /** A room began or ended: its connection stays up with Koda off the screen and paused. */
    internal fun roomChanged() {
        if (started) scope.launch { reconsider() }
    }

    /** Frames the client made for friends, onto the connection as they are; dropped when it is down, as it asks. */
    internal fun sendFrames(frames: List<ByteArray>) {
        scope.launch {
            val ws = socket?.takeIf { _state.value.status == Status.CONNECTED } ?: return@launch
            for (frame in frames) ws.send(frame.toByteString())
        }
    }

    /** What plays on this device, for friends: presence without the queue's length and the volume; null when idle. */
    internal fun friendsPresence(): JSONObject? =
        if (!started) null else presence().takeIf { !it.isNull("item") }?.put("queue_length", 0)?.put("volume_percent", 0)

    private fun isPlayingHere(): Boolean {
        val player = playback?.player ?: return false
        return player.playWhenReady && player.mediaItemCount > 0 &&
            player.playbackState != Player.STATE_ENDED && player.playbackState != Player.STATE_IDLE
    }

    /** Connects or disconnects as the screen, the player and the account say. */
    private fun reconsider() {
        val want = (foreground || _state.value.isPlayingHere || CloudRoom.isInRoom) && KodaCloud.liveAllowed()
        if (want) connect() else disconnect()
    }

    private fun accountChanged(account: Long?) {
        if (account == connectedAccount && (account == null || runner != null)) return
        disconnect()
        connectedAccount = null
        if (_state.value.status == Status.ELSEWHERE) _state.update { it.copy(status = Status.OFF) }
        reconsider()
    }

    /** Keeps the connection open. */
    private fun connect() {
        if (!CloudCore.isAvailable) return
        // Another copy of this device took the connection: it waits until asked again.
        if (_state.value.status == Status.ELSEWHERE) return
        wanted = true
        if (runner != null) return
        backoffMs = 1_000
        generation++
        val run = generation
        runner = scope.launch {
            run(run)
            if (generation == run) runner = null
        }
    }

    private fun disconnect() {
        wanted = false
        generation++
        runner?.cancel()
        runner = null
        socket?.let { close(it) }
        if (_state.value.status != Status.ELSEWHERE) _state.update { it.copy(status = Status.OFF) }
    }

    private suspend fun run(run: Int) {
        while (wanted && generation == run) {
            val account = KodaCloud.accountHandle
            val origin = KodaCloud.origin
            if (account == null || origin == null || !KodaCloud.liveAllowed()) {
                _state.update { it.copy(status = Status.OFF) }
                return
            }
            connectedAccount = account
            _state.update { it.copy(status = Status.CONNECTING) }
            val began = System.currentTimeMillis()
            try {
                connectOnce(run, account, origin)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                if (generation == run) KLog.i(TAG, "Koda Cloud live connection ended: ${e.message}")
            }
            if (generation != run) return
            socket?.let { close(it) }
            if (!wanted || _state.value.status == Status.ELSEWHERE) break
            _state.update { it.copy(status = Status.CONNECTING) }
            if (System.currentTimeMillis() - began > 60_000) backoffMs = 1_000
            val wait = maxOf(retryAfterMs, (backoffMs * (0.5 + Math.random() * 0.5)).toLong())
            retryAfterMs = 0
            backoffMs = (backoffMs * 2).coerceAtMost(60_000)
            delay(wait)
        }
        if (generation == run && _state.value.status != Status.ELSEWHERE) _state.update { it.copy(status = Status.OFF) }
    }

    private sealed interface SocketEvent {
        class Frame(val bytes: ByteArray) : SocketEvent
        class Closed(val error: Throwable?) : SocketEvent
    }

    /** One connection, from the upgrade to its end. */
    private suspend fun connectOnce(run: Int, account: Long, origin: String) {
        val token = KodaCloud.liveSession(origin)
        if (generation != run) return
        val url = when {
            origin.startsWith("https://") -> "wss://" + origin.removePrefix("https://")
            else -> "ws://" + origin.removePrefix("http://")
        }.trimEnd('/') + "/v1/live"
        val events = Channel<SocketEvent>(Channel.UNLIMITED)
        val ws = http.newWebSocket(Request.Builder().url(url).build(), object : WebSocketListener() {
            override fun onMessage(webSocket: WebSocket, bytes: ByteString) {
                events.trySend(SocketEvent.Frame(bytes.toByteArray()))
            }

            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                webSocket.close(1000, null)
                events.trySend(SocketEvent.Closed(null))
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                events.trySend(SocketEvent.Closed(null))
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                events.trySend(SocketEvent.Closed(t))
            }
        })
        socket = ws
        try {
            // Queued by OkHttp until the upgrade is done: the hello is always first.
            ws.send(frame("live.hello", JSONObject().put("token", token)).toByteString())
            for (event in events) {
                if (generation != run) break
                when (event) {
                    is SocketEvent.Frame -> read(event.bytes, account, ws)
                    is SocketEvent.Closed -> {
                        event.error?.let { throw it }
                        break
                    }
                }
            }
        } finally {
            events.close()
        }
    }

    /**
     * The proxy setting changed: the open connection still runs over the old
     * route, so it is ended and the usual reconnect opens a new one.
     */
    fun routeChanged() {
        socket?.let { close(it) }
    }

    /** Ends [ws] and, when it is the current one, what goes with it. */
    private fun close(ws: WebSocket) {
        ws.close(1000, null)
        if (socket !== ws) return
        socket = null
        renewal?.cancel()
        heartbeat?.cancel()
        clock?.cancel()
        presenceSoon?.cancel()
        if (_state.value.peers.isNotEmpty()) _state.update { it.copy(peers = emptyList()) }
    }

    // MARK: Frames

    private fun frame(method: String, params: JSONObject): ByteArray =
        CloudCore.bytes(CloudCore.call(method, params), "frame")
            ?: throw CloudCore.Failure("malformed", "No frame")

    private val nowMs: Long get() = System.currentTimeMillis()

    /** The server's clock as this device estimates it. */
    fun serverNow(): Long {
        val account = KodaCloud.accountHandle ?: return nowMs
        return runCatching {
            CloudCore.call("live.server_now", "account" to account, "now_ms" to nowMs).optLong("server_ms", nowMs)
        }.getOrDefault(nowMs)
    }

    /** The server's clock at [atMs] on this device's, for a peer's position in a view. */
    fun serverMs(atMs: Long): Long = atMs + offsetMs

    /** [peer]'s position at [atMs] on this device's clock. */
    fun positionOf(peer: Peer, atMs: Long = System.currentTimeMillis()): Long =
        peer.presence?.positionAt(serverMs(atMs)) ?: 0L

    private suspend fun read(bytes: ByteArray, account: Long, ws: WebSocket) {
        val frame = try {
            CloudCore.call("live.read", "account" to account, "frame" to CloudCore.b64(bytes), "now_ms" to nowMs)
        } catch (e: CloudCore.Failure) {
            KLog.w(TAG, "A live frame wasn't read: ${e.kind}")
            return
        }
        when (frame.optString("type")) {
            "welcome" -> {
                offsetMs = serverNow() - nowMs
                if (_state.value.status != Status.CONNECTED) KLog.i(TAG, "Koda Cloud live connection open")
                _state.update { it.copy(status = Status.CONNECTED) }
                setOnline(CloudCore.strings(frame.optJSONArray("online")))
                scheduleRenewal(frame.optLong("session_expires_ms"))
                publishSoon(0)
                startHeartbeat()
                startClock(ws)
                CloudFriends.wake("start")
                CloudFriends.playerChanged()
            }
            "clock" -> offsetMs = serverNow() - nowMs
            "mail_hint" -> CloudFriends.wake("mail")
            "friends_hint" -> CloudFriends.wake("friends")
            "friends" -> CloudFriends.heard(frame)
            "peers" -> {
                val before = _state.value.peers.map { it.id }.toSet()
                setOnline(CloudCore.strings(frame.optJSONArray("online")))
                // A device that just came on hears what this one plays at once, not at the next change.
                if ((_state.value.peers.map { it.id }.toSet() - before).isNotEmpty()) publishSoon(200)
            }
            "sync_hint" -> KodaCloud.syncSoonFromLive(500)
            "chain_hint" -> if (frame.optBoolean("need_chain")) KodaCloud.syncSoonFromLive(200)
            "self" -> {
                val from = frame.optString("from")
                val refused = frame.optJSONObject("refused")
                if (refused != null) {
                    KLog.i(TAG, "A live message was refused at step ${refused.optInt("step")}")
                    if (frame.optBoolean("need_chain")) KodaCloud.syncSoonFromLive(200)
                } else {
                    frame.optJSONObject("message")?.let { received(it, from) }
                }
            }
            "error" -> {
                val code = frame.optString("code")
                KLog.i(TAG, "The live connection refused a frame: $code")
                if (code == "maintenance" || code == "rate_limited") retryAfterMs = frame.optLong("retry_after_ms")
            }
            "bye" -> {
                val reason = frame.optString("reason")
                KLog.i(TAG, "The live connection was closed by the server: $reason")
                when (reason) {
                    "superseded" -> {
                        _state.update { it.copy(status = Status.ELSEWHERE) }
                        wanted = false
                    }
                    "session_expired" -> {
                        KodaCloud.dropSession()
                        backoffMs = 1_000
                    }
                    "device_removed" -> {
                        wanted = false
                        KodaCloud.syncSoonFromLive(100)
                    }
                }
                ws.close(1000, null)
            }
        }
    }

    /**
     * Asks for the server's clock a few times in a row and then every minute;
     * the client keeps the answer that was quickest. The welcome's is late by
     * its way here, and in a room that is how far apart two phones would play.
     */
    private fun startClock(ws: WebSocket) {
        clock?.cancel()
        clock = scope.launch {
            var asked = 0
            while (true) {
                runCatching { ws.send(frame("live.clock", JSONObject().put("now_ms", nowMs)).toByteString()) }
                delay(if (++asked < 5) 400 else 60_000)
            }
        }
    }

    /**
     * Signs in again a little before the session ends and says hello with the
     * new token; the server answers with a new welcome, which schedules the next.
     */
    private fun scheduleRenewal(expiresMs: Long) {
        renewal?.cancel()
        if (expiresMs <= 0) return
        val waitMs = ((expiresMs - serverNow()) - 45_000).coerceAtLeast(5_000)
        renewal = scope.launch {
            delay(waitMs)
            val origin = KodaCloud.origin ?: return@launch
            try {
                val token = KodaCloud.liveSession(origin)
                socket?.send(frame("live.hello", JSONObject().put("token", token)).toByteString())
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                KLog.i(TAG, "The live session wasn't renewed: ${e.message}")
            }
        }
    }

    private fun setOnline(ids: List<String>) {
        val known = _state.value.peers.associateBy { it.id }
        val devices = KodaCloud.state.value.devices.associateBy { it.id }
        val peers = ids.distinct().map { id ->
            val device = devices[id]
            val peer = known[id] ?: Peer(id, "", null, null)
            val platform = device?.platform ?: peer.platform
            peer.copy(platform = platform, name = device?.name ?: fallbackName(platform))
        }
        _state.update { it.copy(peers = peers) }
    }

    private fun refreshNames() {
        if (_state.value.peers.isNotEmpty()) setOnline(_state.value.peers.map { it.id })
    }

    // MARK: Sending

    /** Seals [message] for [to] (every other device when empty) and sends it. */
    private suspend fun send(message: JSONObject, to: List<String> = emptyList()) {
        val ws = socket ?: return
        val account = KodaCloud.accountHandle ?: return
        val answer = CloudCore.call(
            "live.send", JSONObject()
                .put("account", account)
                .put("message", message)
                .put("to", JSONArray(to))
                .put("now_ms", nowMs)
        )
        val bytes = CloudCore.bytes(answer, "frame") ?: return
        ws.send(bytes.toByteString())
        // The counter of the last message lives in the state file. Counters
        // follow the clock, so losing the last few to a crash only matters if
        // the clock went back: a few seconds' delay saves writing the file for
        // every message.
        saveCounterSoon()
    }

    private var stateSave: Job? = null
    private fun saveCounterSoon() {
        if (stateSave != null) return
        stateSave = scope.launch {
            delay(5_000)
            KodaCloud.saveLiveState(now = false)
            stateSave = null
        }
    }

    // MARK: This device's presence

    /** Sends presence after [delayMs], once for a burst of changes (a scrub, a run of skips). */
    private fun publishSoon(delayMs: Long = 400) {
        if (_state.value.status != Status.CONNECTED || _state.value.peers.isEmpty()) return
        presenceSoon?.cancel()
        presenceSoon = scope.launch {
            if (delayMs > 0) delay(delayMs)
            try {
                send(presence())
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                KLog.i(TAG, "Presence wasn't sent: ${e.message}")
            }
        }
    }

    /** Every 30 seconds while playing, so a device that missed a change still sees the truth. */
    private fun startHeartbeat() {
        heartbeat?.cancel()
        if (_state.value.status != Status.CONNECTED || !_state.value.isPlayingHere) return
        heartbeat = scope.launch {
            while (true) {
                delay(30_000)
                publishSoon(0)
            }
        }
    }

    private fun presence(): JSONObject {
        val playback = playback
        val player = playback?.player
        val song = player?.currentMediaItem?.toQueueSong()?.takeIf(::travels)
        val playing = isPlayingHere()
        val upcoming = player?.let { (it.mediaItemCount - it.currentMediaItemIndex - 1).coerceAtLeast(0) } ?: 0
        return JSONObject()
            .put("kind", "presence")
            // A file on this device can't be played anywhere else: the others see it as idle.
            .put("mode", if (song == null) "idle" else "music")
            .put("item", song?.let(::item) ?: JSONObject.NULL)
            .put("position_ms", player?.currentPosition?.coerceAtLeast(0) ?: 0L)
            .put("at_server_ms", serverNow())
            .put("playing", playing && song != null)
            .put("rate_permille", ((playback?.rate ?: 1f) * 1000).roundToInt())
            .put("queue_length", upcoming)
            .put("volume_percent", volumePercent())
    }

    private fun audio(): AudioManager? = app.getSystemService(Context.AUDIO_SERVICE) as? AudioManager

    /** The phone's media volume, which is what Koda's sound follows here. */
    private fun volumePercent(): Int {
        val audio = audio() ?: return 100
        val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        return (audio.getStreamVolume(AudioManager.STREAM_MUSIC) * 100f / max).roundToInt().coerceIn(0, 100)
    }

    private fun setVolumePercent(percent: Int) {
        val audio = audio() ?: return
        val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        runCatching {
            audio.setStreamVolume(AudioManager.STREAM_MUSIC, (percent.coerceIn(0, 100) * max / 100f).roundToInt(), 0)
        }
    }

    // MARK: Receiving

    private suspend fun received(message: JSONObject, from: String) {
        when (message.optString("kind")) {
            "presence" -> {
                val peers = _state.value.peers
                if (peers.none { it.id == from }) return
                val presence = Presence(
                    song = song(message.optJSONObject("item")),
                    isPlaying = message.optBoolean("playing") && message.optString("mode") != "idle",
                    positionMs = message.optLong("position_ms"),
                    atServerMs = message.optLong("at_server_ms"),
                    rate = (message.optLong("rate_permille") / 1000.0).coerceAtLeast(0.0),
                    upcomingCount = message.optInt("queue_length"),
                    volumePercent = message.optInt("volume_percent"),
                    heardMs = nowMs,
                )
                _state.update { state ->
                    state.copy(
                        peers = state.peers.map { if (it.id == from) it.copy(presence = presence) else it },
                        // A command sent to it is done now: its presence says what it did.
                        pending = if (state.pending[from]?.sent == true) state.pending - from else state.pending,
                    )
                }
                forgetSilentLater()
            }
            "handoff_request" -> handOver(message.optString("nonce"), from)
            "handoff_play" -> {
                // Kept for the Play here this device asked for; its state comes next.
                val asked = asked
                if (asked != null && asked.first == message.optString("nonce") && asked.second == from) {
                    handedPlay = asked.first to HandedPlay(
                        startedMs = message.optLong("started_ms"),
                        heardMs = message.optLong("heard_ms").coerceAtLeast(0),
                        scrobbled = message.optBoolean("scrobbled"),
                    )
                }
            }
            "handoff_state" -> takeOver(message, from)
            "handoff_done" -> {
                val handing = handing
                if (handing != null && handing.nonce == message.optString("nonce") && handing.to == from) {
                    this.handing = null
                    handingTimeout?.cancel()
                    if (handing.untilMs > nowMs) playback?.player?.pause()
                }
            }
            "command" -> {
                // The counter it came with is written before it is carried out,
                // so a restart can't carry it out twice.
                KodaCloud.saveLiveState(now = true)
                carryOut(message, _state.value.peers.firstOrNull { it.id == from }?.name)
                publishSoon(300)
            }
        }
    }

    /** Presence 90 seconds old counts as idle (live.md): the device's app may have gone away. */
    private fun forgetSilentLater() {
        if (forgetting != null) return
        forgetting = scope.launch {
            while (true) {
                delay(15_000)
                val limit = nowMs - 90_000
                _state.update { state ->
                    state.copy(peers = state.peers.map { peer ->
                        if ((peer.presence?.heardMs ?: Long.MAX_VALUE) < limit) peer.copy(presence = null) else peer
                    })
                }
                if (_state.value.peers.none { it.presence != null }) break
            }
            forgetting = null
        }
    }

    private fun carryOut(command: JSONObject, from: String?) {
        val song = song(command.optJSONObject("item"))
        val player = playback?.player
        val host = host
        when (command.optString("action")) {
            "play" -> player?.play()
            "pause" -> player?.pause()
            "next" -> playback?.skip(forward = true)
            "previous" -> playback?.skip(forward = false)
            "seek" -> player?.seekTo(command.optLong("position_ms").coerceAtLeast(0))
            "set_volume" -> setVolumePercent(command.optInt("volume_percent"))
            "like" -> if (song != null) scope.launch(Dispatchers.IO) {
                if (!LikedSongsRepository(app).isLiked(song.id)) LikeActions(app).set(song, liked = true)
            }
            "queue_add" -> if (song != null) {
                val playNext = command.optBoolean("play_next")
                when {
                    host != null -> host.liveAddToQueue(song, playNext)
                    player != null && player.mediaItemCount > 0 -> {
                        val at = if (playNext) player.currentMediaItemIndex + 1 else player.mediaItemCount
                        player.addMediaItem(at.coerceIn(0, player.mediaItemCount), MusicQueueItem(song = song).toPlaybackMediaItem())
                    }
                    player != null -> play(player, song)
                }
            }
            "queue_move" -> {
                val id = uuid(command.optString("occurrence_id")) ?: return
                val to = command.optInt("to_index")
                if (host != null) host.liveMoveQueueItem(id, to)
                else if (player != null) {
                    val from = indexOf(player, id) ?: return
                    val target = (player.currentMediaItemIndex + 1 + to).coerceIn(0, player.mediaItemCount - 1)
                    if (from != target) player.moveMediaItem(from, target)
                }
            }
            "queue_remove" -> {
                val id = uuid(command.optString("occurrence_id")) ?: return
                if (host != null) host.liveRemoveQueueItem(id)
                else if (player != null && player.mediaItemCount > 1) indexOf(player, id)?.let(player::removeMediaItem)
            }
            "play_item", "open_item" -> SendItem.from(command.optJSONObject("item"))?.let { sent ->
                carryOutSent(command.optString("action"), sent, from)
            }
            else -> {}
        }
    }

    // MARK: Send to device

    /**
     * Carries out a `play_item` or `open_item` that came as a command or from
     * the inbox (live.md, "Send to device"). [from] names the sender, when known.
     */
    internal fun carryOutSent(action: String, item: SendItem, from: String?) {
        scope.launch {
            if (action == "play_item" && playSent(item)) return@launch
            open(item, from)
        }
    }

    /** Plays [item] here; false when there is no player to play it on, so it opens instead. */
    private suspend fun playSent(item: SendItem): Boolean {
        val host = host
        val player = playback?.player
        if (host == null && player == null) return false
        val single = item.toSong()
        if (single != null) {
            if (host != null) host.livePlaySong(single) else if (player != null) play(player, single)
            return true
        }
        val songs = songsOf(item)
        if (songs.isEmpty()) return false
        val now = this.host
        val nowPlayer = playback?.player
        when {
            now != null -> now.livePlayQueue(songs)
            nowPlayer != null -> {
                nowPlayer.setMediaItems(songs.map { MusicQueueItem(song = it).toPlaybackMediaItem() }, 0, 0L)
                nowPlayer.prepare()
                nowPlayer.play()
            }
            else -> return false
        }
        return true
    }

    /** The songs an album, playlist or artist plays, from YouTube Music; empty when they can't be had. */
    private suspend fun songsOf(item: SendItem): List<Song> = kotlinx.coroutines.withContext(Dispatchers.IO) {
        val youtube = YouTubeRepository(app)
        try {
            when (item.kind) {
                "album" -> youtube.getAlbumSongs(item.youtubeId)
                "playlist" -> youtube.getPlaylist(item.youtubeId)
                "artist" -> youtube.getArtistDetails(item.youtubeId).first
                else -> emptyList()
            }.filter(::travels)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            KLog.i(TAG, "A sent item's songs weren't found: ${e.message}")
            emptyList()
        }
    }

    /**
     * Opens [item] without playing it: its page for an album, playlist or
     * artist, an offer to play for a song. With Koda off the screen it waits in
     * a notification instead, since an app in the background can't open a page.
     */
    private fun open(item: SendItem, from: String?) {
        val opened = Opened(item, from, ++openedTokens)
        if (!foreground) {
            if (CloudSentNotice.show(app, opened)) return
            // No notifications allowed: a page waits for the app to come back.
        }
        if (item.isSong) {
            // The app offers to play it while it is on screen to say so.
            if (_sentSongs.subscriptionCount.value == 0 || !_sentSongs.tryEmit(opened)) CloudSentNotice.show(app, opened)
        } else {
            _opened.value = opened
        }
    }

    /** The app's screens opened [opened]. */
    fun consumeOpened(opened: Opened) {
        _opened.compareAndSet(opened, null)
    }

    /** A notification of a sent item was tapped: open it now, or play a song. */
    fun openFromNotice(item: SendItem, from: String?) {
        if (!started) return
        scope.launch {
            if (item.isSong) {
                if (!playSent(item)) _sentSongs.tryEmit(Opened(item, from, ++openedTokens))
            } else {
                _opened.value = Opened(item, from, ++openedTokens)
            }
        }
    }

    /** Whether [deviceId] is connected now, so a send reaches it at once. */
    fun isOnline(deviceId: String): Boolean =
        _state.value.status == Status.CONNECTED && _state.value.peers.any { it.id == deviceId }

    /**
     * Sends [item] to another of the account's devices to play or open
     * ([action] `play_item` or `open_item`): as a command when it is connected,
     * otherwise into the inbox, which it takes when it next syncs, as long as
     * the server keeps an inbox (collections.md, "`inbox`").
     */
    suspend fun sendItem(deviceId: String, action: String, item: SendItem): SendOutcome {
        if (isOnline(deviceId) && socket != null) {
            try {
                send(command(action, deviceId).put("item", item.toJson()), listOf(deviceId))
                return SendOutcome.SENT
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                KLog.i(TAG, "A sent item went to the inbox instead: ${e.message}")
            }
        }
        return if (KodaCloud.sendToInbox(deviceId, action, item.toJson())) SendOutcome.WAITING else SendOutcome.UNREACHABLE
    }

    /** A command's fields, every one present as the client reads them. */
    private fun command(action: String, target: String): JSONObject = JSONObject()
        .put("kind", "command")
        .put("target_device_id", target)
        .put("action", action)
        .put("position_ms", 0)
        .put("volume_percent", 0)
        .put("item", JSONObject.NULL)
        .put("occurrence_id", JSONObject.NULL)
        .put("to_index", 0)
        .put("play_next", false)

    private fun play(player: Player, song: Song) {
        player.setMediaItems(listOf(MusicQueueItem(song = song).toPlaybackMediaItem()), 0, 0L)
        player.prepare()
        player.play()
    }

    private fun indexOf(player: Player, occurrenceId: String): Int? =
        (0 until player.mediaItemCount).firstOrNull {
            player.getMediaItemAt(it).mediaMetadata.extras?.getString(EXTRA_QUEUE_ITEM_ID) == occurrenceId
        }

    // MARK: Controlling another device

    private fun markSent(peer: String, id: Long, sent: Boolean) {
        _state.update { state ->
            val pending = state.pending[peer]
            if (pending?.id == id) state.copy(pending = state.pending + (peer to pending.copy(sent = sent))) else state
        }
    }

    /**
     * Sends [action] to [peer]. While the connection is down or coming back
     * it is held for up to [COMMAND_HOLD_MS] and sent once it is back. It is
     * shown as pending ([State.pending]) and never as done until the device's
     * own presence says so; one that can't be sent, or that no presence
     * follows in time, rolls back and says the device couldn't be reached.
     */
    fun command(action: String, peer: Peer, positionMs: Long = 0, volumePercent: Int = 0) {
        scope.launch {
            val id = ++commandIds
            _state.update { it.copy(pending = it.pending + (peer.id to PendingCommand(id, action, positionMs, volumePercent))) }
            val message = command(action, peer.id)
                .put("position_ms", positionMs)
                .put("volume_percent", volumePercent)
            val sent = kotlinx.coroutines.withTimeoutOrNull(COMMAND_HOLD_MS) {
                var done = false
                while (!done) {
                    _state.first { state -> state.status == Status.CONNECTED && state.peers.any { it.id == peer.id } }
                    if (socket != null) {
                        // Marked on its way first, so a presence that answers
                        // it at once still settles it.
                        markSent(peer.id, id, true)
                        try {
                            send(message, listOf(peer.id))
                            done = true
                        } catch (e: kotlinx.coroutines.CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            markSent(peer.id, id, false)
                            KLog.i(TAG, "A command wasn't sent yet: ${e.message}")
                        }
                    }
                    if (!done) delay(500)
                }
                true
            } == true
            if (sent) {
                // Done once the device's next presence arrives (it publishes one after a command).
                val heard = kotlinx.coroutines.withTimeoutOrNull(COMMAND_HOLD_MS) {
                    _state.first { it.pending[peer.id]?.id != id }
                } != null
                if (heard) return@launch
            } else {
                KLog.i(TAG, "A command waited for the connection and wasn't sent")
            }
            val stillPending = _state.value.pending[peer.id]?.id == id
            if (stillPending) {
                _state.update { it.copy(pending = it.pending - peer.id) }
                android.widget.Toast.makeText(
                    app, app.getString(R.string.cloud_live_failed_unreachable, peer.name), android.widget.Toast.LENGTH_SHORT,
                ).show()
            }
        }
    }

    // MARK: Play here

    /** Asks [peer] for its queue, to carry on here from where it is (live.md, Handoff). */
    fun playHere(peer: Peer) {
        scope.launch {
            val nonce = hex(randomBytes(16))
            asked = nonce to peer.id
            handedPlay = null
            _state.update { it.copy(takingFrom = peer.id, handoffFailure = null) }
            askedTimeout?.cancel()
            askedTimeout = scope.launch {
                delay(10_000)
                if (asked?.first != nonce) return@launch
                asked = null
                _state.update { it.copy(takingFrom = null, handoffFailure = Failure.NoAnswer(peer.name)) }
            }
            try {
                send(
                    JSONObject().put("kind", "handoff_request").put("nonce", nonce).put("source_device_id", peer.id),
                    listOf(peer.id),
                )
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                askedTimeout?.cancel()
                asked = null
                _state.update { it.copy(takingFrom = null, handoffFailure = Failure.Unreachable(peer.name)) }
            }
        }
    }

    /** The failure was shown. */
    fun clearHandoffFailure() {
        scope.launch { _state.update { it.copy(handoffFailure = null) } }
    }

    /**
     * Another device asked for this one's queue: send it, and keep playing
     * until it says it plays (or 10 seconds pass), so the music never stops if
     * it fails.
     */
    private suspend fun handOver(nonce: String, to: String) {
        val player = playback?.player ?: return
        if (nonce.isEmpty() || player.currentMediaItem?.toQueueSong()?.let(::travels) != true) return
        // The play goes first, as its own message, so a target from before it
        // refuses only that and still takes the queue. From here this device
        // neither counts nor scrobbles it, unless the hand-over doesn't happen.
        val play = playback?.handOverPlay()
        if (play != null) {
            try {
                send(
                    JSONObject()
                        .put("kind", "handoff_play")
                        .put("nonce", nonce)
                        .put("target_device_id", to)
                        .put("started_ms", play.startedMs)
                        .put("heard_ms", play.heardMs)
                        .put("scrobbled", play.scrobbled),
                    listOf(to),
                )
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                KLog.i(TAG, "The play wasn't handed over: ${e.message}")
            }
        }
        var window = 600
        while (window >= 25) {
            try {
                send(handoffState(player, nonce, to, window), listOf(to))
                handing = Handing(nonce, to, nowMs + 10_000)
                handingTimeout?.cancel()
                handingTimeout = scope.launch {
                    delay(10_000)
                    // No word that it plays there: this device plays on, and the play is its own again.
                    if (handing?.nonce == nonce) playback?.keepPlay()
                }
                return
            } catch (e: CloudCore.Failure) {
                // Long titles made it too big for one message: a smaller window around the song.
                if (e.kind != "limit_reached") {
                    KLog.i(TAG, "The queue wasn't handed over: ${e.kind}")
                    playback?.keepPlay()
                    return
                }
                window /= 2
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                KLog.i(TAG, "The queue wasn't handed over: ${e.message}")
                playback?.keepPlay()
                return
            }
        }
        playback?.keepPlay()
    }

    private fun handoffState(player: Player, nonce: String, to: String, window: Int): JSONObject {
        val count = player.mediaItemCount
        val current = player.currentMediaItemIndex.coerceIn(0, (count - 1).coerceAtLeast(0))
        val start = (current - minOf(50, window / 10)).coerceAtLeast(0)
        val end = minOf(count, start + window)
        // Occurrence ids on the wire are 16 bytes; a row without one (from an
        // outside controller) gets one for this message.
        val wireIds = HashMap<String, String>()
        val queue = JSONArray()
        var currentWire: String? = null
        var currentSong: Song? = null
        for (index in start until end) {
            val item = player.getMediaItemAt(index)
            val song = item.toQueueSong() ?: continue
            if (!travels(song)) continue
            val key = item.mediaMetadata.extras?.getString(EXTRA_QUEUE_ITEM_ID)
            val wire = key?.let(::hexOfUuid) ?: hex(randomBytes(16))
            if (key != null) wireIds[key] = wire
            if (index == current) {
                currentWire = wire
                currentSong = song
            }
            queue.put(
                JSONObject()
                    .put("occurrence_id", wire)
                    .put("kind", if (song.isUpload) "video" else "song")
                    .put("youtube_id", song.id)
                    .put("hand_queued", false)
            )
        }
        val order = playback?.unshuffledOrder()
        val shuffled = player.shuffleModeEnabled && order != null
        return JSONObject()
            .put("kind", "handoff_state")
            .put("nonce", nonce)
            .put("target_device_id", to)
            .put("queue", queue)
            .put("current_occurrence_id", currentWire ?: JSONObject.NULL)
            .put("current", currentSong?.let(::item) ?: JSONObject.NULL)
            .put("position_ms", player.currentPosition.coerceAtLeast(0))
            .put("at_server_ms", serverNow())
            .put("playing", player.playWhenReady)
            .put("rate_permille", ((playback?.rate ?: 1f) * 1000).roundToInt())
            .put("shuffle", shuffled)
            .put("unshuffled_order", JSONArray(if (shuffled) order.orEmpty().mapNotNull { wireIds[it] } else emptyList()))
            .put(
                "repeat", when (player.repeatMode) {
                    Player.REPEAT_MODE_ALL -> "all"
                    Player.REPEAT_MODE_ONE -> "one"
                    else -> "off"
                }
            )
            .put("radio_seed", "")
    }

    /**
     * The queue this device asked for arrived: look up its songs, play it from
     * where the other device is now, then tell it so it can stop.
     */
    private suspend fun takeOver(state: JSONObject, from: String) {
        val asked = asked ?: return
        if (asked.first != state.optString("nonce") || asked.second != from) return
        this.asked = null
        askedTimeout?.cancel()
        try {
            val entries = ArrayList<Pair<String, String>>()
            state.optJSONArray("queue")?.let { queue ->
                for (i in 0 until queue.length()) {
                    val entry = queue.optJSONObject(i) ?: continue
                    val id = uuid(entry.optString("occurrence_id")) ?: continue
                    val video = entry.optString("youtube_id").takeIf { it.isNotEmpty() } ?: continue
                    entries += id to video
                }
            }
            val currentId = uuid(state.optString("current_occurrence_id"))
            val currentSong = song(state.optJSONObject("current"))
            if (currentSong == null) {
                _state.update { it.copy(handoffFailure = Failure.NothingPlaying) }
                return
            }
            val songs = resolve(entries.map { it.second }, entries.indexOfFirst { it.first == currentId }, currentSong)
            val items = ArrayList<MusicQueueItem>()
            for ((id, video) in entries) {
                if (id == currentId) items += MusicQueueItem(id = id, song = currentSong)
                else songs[video]?.let { items += MusicQueueItem(id = id, song = it) }
            }
            if (items.none { it.id == currentId }) items.add(0, MusicQueueItem(id = currentId ?: UUID.randomUUID().toString(), song = currentSong))
            val startIndex = items.indexOfFirst { it.id == currentId }.coerceAtLeast(0)
            val kept = items.map { it.id }.toSet()
            val order = CloudCore.strings(state.optJSONArray("unshuffled_order")).mapNotNull(::uuid).filter { it in kept }
            // An order that doesn't name exactly these entries leaves the queue unshuffled.
            val shuffled = state.optBoolean("shuffle") && order.size == items.size && order.toSet() == kept
            val rate = (state.optLong("rate_permille") / 1000.0).coerceAtLeast(0.0)
            val elapsed = if (state.optBoolean("playing")) ((serverNow() - state.optLong("at_server_ms")).coerceAtLeast(0) * rate).roundToLong() else 0L
            val handed = HandedQueue(
                items = items,
                startIndex = startIndex,
                positionMs = state.optLong("position_ms") + elapsed,
                shuffled = shuffled,
                unshuffledOrder = if (shuffled) order else emptyList(),
                repeatMode = when (state.optString("repeat")) {
                    "all" -> Player.REPEAT_MODE_ALL
                    "one" -> Player.REPEAT_MODE_ONE
                    else -> Player.REPEAT_MODE_OFF
                },
            )
            if (host?.liveTake(handed) != true) {
                _state.update { it.copy(handoffFailure = Failure.NotReady) }
                return
            }
            // The play carries on here under its history key (live.md, "The play carries on").
            handedPlay?.takeIf { it.first == asked.first }?.second?.let { play ->
                val carried = CarriedPlay(items[startIndex].id, play.startedMs, play.heardMs, play.scrobbled)
                val attached = playback
                if (attached != null) attached.carryOnPlay(carried) else carryPending = carried
            }
            try {
                send(
                    JSONObject().put("kind", "handoff_done").put("nonce", asked.first).put("source_device_id", from),
                    listOf(from),
                )
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                KLog.i(TAG, "Play here wasn't confirmed: ${e.message}")
            }
        } finally {
            handedPlay = null
            _state.update { it.copy(takingFrom = null) }
        }
    }

    /**
     * Full songs for the ids a handed-over queue names: from this device's own
     * queue and likes where it knows them, the rest from YouTube Music, in a
     * window around the current song (what plays next matters most; far
     * history is dropped).
     */
    private suspend fun resolve(ids: List<String>, around: Int, current: Song): Map<String, Song> {
        val known = HashMap<String, Song>()
        known[current.id] = current
        playback?.player?.let { player ->
            for (i in 0 until player.mediaItemCount) player.getMediaItemAt(i).toQueueSong()?.takeIf(::travels)?.let { known.putIfAbsent(it.id, it) }
        }
        LikedSongsRepository(app).likedSongs.value.forEach { if (travels(it)) known.putIfAbsent(it.id, it) }
        val center = around.coerceAtLeast(0)
        val missing = ids.withIndex()
            .filter { it.index in (center - 30)..(center + 300) && it.value !in known }
            .map { it.value }
            .distinct()
        val youtube = YouTubeRepository(app)
        for (chunk in missing.chunked(50)) {
            youtube.getSongsByIds(chunk).forEach { known.putIfAbsent(it.id, it) }
        }
        return known
    }

    // MARK: Wire forms

    /** Only YouTube songs travel: a file on this device has nothing another can play. */
    private fun travels(song: Song): Boolean = CloudLibrary.travels(song)

    private fun item(song: Song): JSONObject = JSONObject()
        .put("kind", if (song.isUpload) "video" else "song")
        .put("youtube_id", song.id)
        .put("title", song.title.take(300))
        .put("artist", song.artist.take(300))
        .put("artwork_url", song.highResThumbnailUrl ?: song.thumbnailUrl ?: "")
        .put("duration_ms", song.duration.coerceAtLeast(0))

    private fun song(item: JSONObject?): Song? {
        val id = item?.optString("youtube_id")?.takeIf { it.isNotEmpty() } ?: return null
        return Song(
            id = id,
            title = item.optString("title"),
            artist = item.optString("artist"),
            album = "",
            duration = item.optLong("duration_ms").coerceAtLeast(0),
            thumbnailUrl = item.optString("artwork_url").takeIf { it.isNotEmpty() },
            source = SongSource.YOUTUBE,
            isUpload = item.optString("kind") == "video",
        )
    }

    private val random = SecureRandom()
    private fun randomBytes(count: Int): ByteArray = ByteArray(count).also(random::nextBytes)

    private fun hex(bytes: ByteArray): String = bytes.joinToString("") { "%02x".format(it) }

    /** A queue occurrence id (a UUID) as 16 bytes of hex; null for anything else. */
    internal fun hexOfUuid(id: String): String? =
        runCatching { UUID.fromString(id) }.getOrNull()?.toString()?.replace("-", "")

    /** 16 bytes of hex as the UUID a queue occurrence is known by here. */
    internal fun uuid(hex: String?): String? {
        if (hex == null || hex.length != 32 || !hex.all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }) return null
        val h = hex.lowercase()
        return "${h.substring(0, 8)}-${h.substring(8, 12)}-${h.substring(12, 16)}-${h.substring(16, 20)}-${h.substring(20)}"
    }

    /** What a device that hasn't named itself is called. */
    private fun fallbackName(platform: String?): String = app.getString(
        when (platform) {
            "macos" -> R.string.cloud_live_device_mac
            "ios" -> R.string.cloud_live_device_iphone
            "android" -> R.string.cloud_live_device_android
            "windows" -> R.string.cloud_live_device_windows
            else -> R.string.cloud_live_device_other
        }
    )
}
