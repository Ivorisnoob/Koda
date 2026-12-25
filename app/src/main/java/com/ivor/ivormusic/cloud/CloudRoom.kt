package com.ivor.ivormusic.cloud

import android.os.SystemClock
import com.ivor.ivormusic.util.KLog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

/** One row of a room's queue, as a player here holds it: [occurrence] is the queue row's own id. */
data class RoomEntry(val occurrence: String, val item: CloudLive.SendItem)

/**
 * A player a room can run on: MusicService's for songs, the video player's for
 * videos. Each registers itself while it lives ([CloudRoom.attach]); every call
 * is on the main thread, which is both players' application thread.
 */
interface RoomPlayer {
    val isVideo: Boolean

    data class Now(
        val entry: RoomEntry,
        val positionMs: Long,
        /** It means to play, whether or not sound is coming out yet. */
        val isPlaying: Boolean,
        val isBuffering: Boolean,
    )

    /** What is on now; null for nothing, or for a file only this phone has. */
    fun now(): Now?

    /** What plays after it, only what another phone could play too. */
    fun upcoming(limit: Int): List<RoomEntry>

    /** The room began, changed hands or ended for this device; [CloudRoom.Role.NONE] puts everything back. */
    fun roleChanged(role: CloudRoom.Role)

    // Following: what the client says to do.

    /** Puts [entry] on at [positionMs], with [next] after it. */
    fun load(entry: RoomEntry, next: List<RoomEntry>, positionMs: Long, playing: Boolean)

    /** The shared queue changed; what is on stays on. */
    fun arrange(next: List<RoomEntry>)
    fun setPlaying(playing: Boolean)

    /** Stops and empties it, for a listener who put the player away. */
    fun clear()
    fun seekTo(positionMs: Long)

    /** A slightly different speed for a moment, to drift back into step. 1000 is normal. */
    fun setRate(permille: Int)

    // Hosting: what someone in the room asked for.

    fun skip(forward: Boolean)

    /** Adds [item] and answers its row's id. */
    fun add(item: CloudLive.SendItem, playNext: Boolean): String?

    /** Puts [item] on now, keeping the queue after it. */
    fun playNow(item: CloudLive.SendItem): String?
    fun move(occurrence: String, upcomingIndex: Int)
    fun remove(occurrence: String)
}

/**
 * The room this device is in, and keeping its player in step with it
 * (koda-cloud `spec/v1/friends.md`, "Rooms").
 *
 * Whoever hosts plays as ever, and says what plays on every change and every
 * ten seconds. Everyone else asks the client every second what to do to stay
 * with the host ([CloudFriends.follow]) and does it. Their own play, pause,
 * skip and queue buttons then go to the host instead of the player here
 * ([takes]), when the host lets them.
 *
 * A member's player can stop following without leaving: a phone call, pulled
 * headphones, or a pause of their own holds it ([State.held]) until they play
 * again, and then it goes to where the room is by now.
 *
 * It lives beside the players rather than in a screen, so a room goes on with
 * the app in the background. **Process-wide state**, as [CloudFriends] is: both
 * players, the notification's buttons and every screen act on one room. It
 * changes only on the main thread.
 */
object CloudRoom {
    enum class Role { NONE, HOST, MEMBER }

    /** Why this device's player is out of step on purpose. */
    enum class Held {
        /** Paused here, by a button or by something else that played. */
        PAUSED,

        /** Another app took the sound, such as a call. */
        INTERRUPTED,

        /** The headphones came out. */
        HEADPHONES,

        /** The room is watching a video and no video player is there to show it. */
        NO_PLAYER,
    }

    data class State(
        val role: Role = Role.NONE,
        val held: Held? = null,
        /** The YouTube id of what is on in the room but wouldn't play here. */
        val unplayable: String? = null,
        /** The host's: a file only this phone has is on, so the others hear nothing. */
        val isOnlyHere: Boolean = false,
    ) {
        val isIn: Boolean get() = role != Role.NONE
    }

    data class Reaction(val id: Long, val from: String, val emoji: String, val isMine: Boolean)

    /** Something to say in passing. */
    sealed interface Note {
        /** A button that is only the host's was pressed. */
        data class HostOnly(val host: String) : Note
        data class Ended(val title: String, val lost: Boolean) : Note
        /** This device asked to come in, and there is no space. */
        data object Full : Note
        /** To the host: someone else did. */
        data class TurnedAway(val name: String) : Note
        data class NowHosting(val title: String) : Note
        data class Added(val title: String) : Note
    }

    /** Something to play that isn't the room's: it waits for the listener to say they leave. */
    class WayOut(val title: String, val go: () -> Unit)

    /** What a listener's button asks of the player. */
    sealed interface Ask {
        data object Toggle : Ask
        data object Play : Ask
        data object Pause : Ask
        data object Next : Ask
        data object Previous : Ask
        data class Seek(val positionMs: Long) : Ask
        data class Add(val items: List<CloudLive.SendItem>, val playNext: Boolean) : Ask
        data class Move(val occurrence: String, val upcomingIndex: Int) : Ask
        data class Remove(val occurrence: String) : Ask
        data class SkipTo(val occurrence: String) : Ask

        /** Something else altogether; [go] plays it once out of the room. */
        data class PlayThis(val items: List<CloudLive.SendItem>, val title: String, val go: () -> Unit) : Ask
    }

    private const val TAG = "CloudRoom"
    private const val STEP_MS = 1_000L
    private const val STATE_EVERY_MS = 10_000L
    private const val QUEUE_SENT = 50

    /** A list played for everyone brings this many songs after the first. */
    private const val PLAY_BRINGS = 10

    /** Answers of `room_follow` that leave playing or paused as it is. */
    private val KEEPS_PLAYING = setOf("none", "rate", "seek")

    /** A song starting, or loading after a jump, is given this long before being asked whether it is in step. */
    private const val SETTLE_MS = 12_000L

    /** Going on to the next song by itself, how long the host's word for it may take. */
    private const val AHEAD_MS = 4_000L

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()

    private val _reactions = MutableSharedFlow<Reaction>(extraBufferCapacity = 32, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    val reactions: SharedFlow<Reaction> = _reactions.asSharedFlow()
    private var reactionIds = 0L

    private val _notes = MutableSharedFlow<Note>(extraBufferCapacity = 8, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    val notes: SharedFlow<Note> = _notes.asSharedFlow()

    private val _wayOut = MutableStateFlow<WayOut?>(null)
    val wayOut: StateFlow<WayOut?> = _wayOut.asStateFlow()

    private var room: FriendsState.Room? = null

    /** The room this device just left, while the state still names it. */
    private var left: String? = null
    private val players = ArrayList<RoomPlayer>(2)

    /** The player the room is on: the one last loaded, or for a host the one that last played. */
    private var active: RoomPlayer? = null
    private var running: Job? = null
    private var stating: Job? = null
    private var stepping = false

    /** When the last load was, and of what, so its first seconds aren't judged. */
    private var loadedAtMs = 0L

    /**
     * Set when the player here is ahead of the host's last word on purpose: it
     * went on to the next song by itself, or did at once what the listener just
     * asked the host for. Nothing is corrected until the host has spoken again.
     */
    private var aheadSinceMs = 0L
    private var aheadOf: Long = -1

    /** Whether the room plays once the host hears what was asked here last; null when that was something else. */
    private var aheadPlays: Boolean? = null

    /** Whether the client last told the player here to play; a pause it didn't ask for is a [Held]. */
    private var toldToPlay = false

    /** Who added each row of the host's queue, by row id. */
    private val addedBy = HashMap<String, String>()

    /** Everyone may control: the host's word, sent with every state. */
    private var openControl = false

    // MARK: The players

    fun attach(player: RoomPlayer) {
        if (player !in players) players += player
        player.roleChanged(_state.value.role)
        if (_state.value.held == Held.NO_PLAYER) release()
    }

    fun detach(player: RoomPlayer) {
        players -= player
        if (active === player) {
            active = null
            if (_state.value.role == Role.MEMBER && player.isVideo) hold(Held.NO_PLAYER)
        }
    }

    private fun player(video: Boolean): RoomPlayer? = players.firstOrNull { it.isVideo == video }

    /** Whether this device follows a room on its [video] or music player: that player's buttons are the room's. */
    fun isFollowing(video: Boolean): Boolean =
        _state.value.role == Role.MEMBER && (active?.isVideo ?: roomIsVideo()) == video && _state.value.held != Held.NO_PLAYER

    /** In a room on either side: no crossfade, no AutoMix, no other speed. */
    val isInRoom: Boolean get() = _state.value.role != Role.NONE

    private fun roomIsVideo(): Boolean = room?.isVideo == true

    /** What a video playing here says to friends; null while no video is on, and music answers instead. */
    internal fun presence(): JSONObject? {
        val now = player(video = true)?.now()?.takeIf { it.isPlaying } ?: return null
        return JSONObject()
            .put("kind", "presence")
            .put("mode", "video")
            .put("item", now.entry.item.toJson())
            .put("position_ms", now.positionMs)
            .put("at_server_ms", CloudLive.serverMs(System.currentTimeMillis()))
            .put("playing", true)
            .put("rate_permille", 1000)
            .put("queue_length", 0)
            .put("volume_percent", 0)
    }

    /** Something changed in a player here: play, pause, a seek, the song, the queue. */
    fun playerChanged(player: RoomPlayer) {
        if (_state.value.role != Role.HOST) return
        val now = player.now()
        // The one that plays is the room's; a paused one only while nothing else took over.
        if (now?.isPlaying == true || active == null) active = player
        if (active === player) stateSoon()
    }

    /** A member's player went on to its next song by itself, a moment before the host's word for it. */
    fun wentOn(player: RoomPlayer) {
        if (!isFollowing(player.isVideo)) return
        val expected = room?.state?.queue?.firstOrNull()?.item?.youtubeId ?: return
        if (player.now()?.entry?.item?.youtubeId == expected) goAhead()
    }

    private fun goAhead(plays: Boolean? = null) {
        aheadPlays = plays ?: aheadPlays.takeIf { isAhead() }
        aheadSinceMs = SystemClock.elapsedRealtime()
        aheadOf = room?.state?.version ?: -1
    }

    /** The host hasn't answered what was asked here last. */
    private fun isAhead(): Boolean =
        aheadSinceMs > 0 && room?.state?.version == aheadOf && SystemClock.elapsedRealtime() - aheadSinceMs < AHEAD_MS

    /**
     * A member's player started or stopped meaning to play. When that isn't
     * what the room told it, the listener or the phone did it: it stays paused,
     * or comes back into step.
     */
    fun playWhenReadyChanged(player: RoomPlayer, plays: Boolean, why: Held) {
        if (_state.value.role != Role.MEMBER || active !== player) return
        if (!plays && toldToPlay && _state.value.held == null) hold(why)
        if (plays && _state.value.held != null) release()
    }

    /**
     * What is on wouldn't play here. True when a room is on: its place is kept
     * and the next song joins in again, rather than this player skipping ahead
     * of everyone.
     */
    fun couldNotPlay(player: RoomPlayer, youtubeId: String): Boolean {
        if (!isFollowing(player.isVideo)) return false
        _state.update { it.copy(unplayable = youtubeId) }
        toldToPlay = false
        return true
    }

    private fun hold(why: Held) {
        _state.update { it.copy(held = why) }
        KLog.i(TAG, "Out of step with the room: $why")
    }

    /** Back into step: the room's song, where it is by now. */
    fun release() {
        scope.launch {
            if (_state.value.held == null) return@launch
            _state.update { it.copy(held = null) }
            toldToPlay = false
            step()
        }
    }

    /** Pauses this device alone, whoever may control. */
    fun pauseHere() {
        scope.launch {
            if (_state.value.role != Role.MEMBER) return@launch
            hold(Held.PAUSED)
            toldToPlay = false
            active?.setPlaying(false)
        }
    }

    /** The listener closed the player: out of step, with nothing on, until they join in again. */
    fun putAway() {
        if (_state.value.role != Role.MEMBER) return
        hold(Held.PAUSED)
        toldToPlay = false
        active?.clear()
    }

    // MARK: The room

    /** The state's room, whenever the state is read. From any thread. */
    internal fun roomChanged(given: FriendsState.Room?) {
        scope.launch {
            // A room just left stays in the state until the server has heard: it is over here already.
            if (given == null || given.room != left) left = null
            // Not in it until the host let this device in: the players stay the listener's own till then.
            val now = given?.takeIf { left == null && it.isJoined }
            val before = room
            room = now
            val role = when {
                now == null -> Role.NONE
                now.isHosting -> Role.HOST
                else -> Role.MEMBER
            }
            if (role != _state.value.role || (now != null && before?.room != now.room)) {
                enter(role)
            } else if (role == Role.MEMBER && now != null) {
                val was = before?.state
                val state = now.state
                if (state?.current?.item?.youtubeId != was?.current?.item?.youtubeId) _state.update { it.copy(unplayable = null) }
                if (state != null && state.queue != was?.queue && active?.now()?.entry?.item?.youtubeId == state.current?.item?.youtubeId) {
                    active?.arrange(state.queue.map(::entry))
                }
            }
        }
    }

    private fun enter(role: Role) {
        val was = _state.value.role
        running?.cancel()
        stating?.cancel()
        stating = null
        addedBy.clear()
        aheadSinceMs = 0
        toldToPlay = false
        if (role != Role.HOST || was == Role.NONE) active = null
        _state.value = State(role = role)
        players.toList().forEach { it.roleChanged(role) }
        CloudLive.roomChanged()
        when (role) {
            Role.NONE -> running = null
            Role.HOST -> {
                openControl = room?.openControl == true
                active = players.firstOrNull { it.now()?.isPlaying == true } ?: active ?: players.firstOrNull { it.now() != null }
                running = scope.launch {
                    while (true) {
                        sayState()
                        delay(STATE_EVERY_MS)
                    }
                }
            }
            Role.MEMBER -> running = scope.launch {
                while (true) {
                    step()
                    delay(STEP_MS)
                }
            }
        }
    }

    /** What happened, from the client. From any thread; the state was already read. */
    internal fun happened(event: FriendEvent) {
        scope.launch {
            when (event.type) {
                "room_joined" -> left = null
                "room_changed" -> if (_state.value.role == Role.MEMBER) step()
                "room_command" -> carryOut(event)
                "room_reaction" -> _reactions.emit(
                    Reaction(++reactionIds, event.text("from").orEmpty(), event.text("emoji") ?: return@launch, isMine = false),
                )
                "room_host" -> if (event.fields.optBoolean("hosting")) _notes.emit(Note.NowHosting(room?.title.orEmpty()))
                "room_ended" -> when (val reason = event.text("reason")) {
                    "left" -> Unit
                    "full" -> _notes.emit(Note.Full)
                    else -> _notes.emit(Note.Ended(lastTitle, lost = reason == "lost"))
                }
                "room_full" -> _notes.emit(Note.TurnedAway(event.text("name").orEmpty()))
            }
            room?.title?.takeIf { it.isNotBlank() }?.let { lastTitle = it }
        }
    }

    private var lastTitle = ""

    // MARK: Following

    /** Asks the client what keeps this player with the host, and does it. */
    private suspend fun step() {
        if (stepping || _state.value.role != Role.MEMBER || _state.value.held != null) return
        stepping = true
        try {
            val room = room ?: return
            val current = room.state?.current
            if (current != null && current.item.youtubeId == _state.value.unplayable) return
            val here = active ?: player(roomIsVideo())
            val now = here?.now()
            val clock = SystemClock.elapsedRealtime()
            // Still starting: its position says nothing yet, and correcting it would only start it again.
            if (now?.isBuffering == true && clock - loadedAtMs < SETTLE_MS) return
            // Ahead of the host's last word, whose next one is on its way.
            if (aheadSinceMs > 0) {
                if (room.state?.version == aheadOf && clock - aheadSinceMs < AHEAD_MS) return
                aheadSinceMs = 0
            }
            val answer = CloudFriends.follow(
                positionMs = now?.positionMs ?: 0,
                atMs = clock,
                playing = now?.isPlaying == true,
                itemId = now?.entry?.item?.youtubeId,
            )
            // Left, or paused here, while it was asked.
            if (_state.value.role != Role.MEMBER || _state.value.held != null || this.room?.room != room.room) return
            if (active == null && now != null) active = here
            if (answer.optString("do", "none") in KEEPS_PLAYING) toldToPlay = now?.isPlaying == true
            obey(answer, here, clock)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            KLog.i(TAG, "The room wasn't followed: ${e.message}")
        } finally {
            stepping = false
        }
    }

    private fun obey(answer: JSONObject, here: RoomPlayer?, askedAtMs: Long) {
        // The answer is for the moment it was asked.
        val late = SystemClock.elapsedRealtime() - askedAtMs
        when (answer.optString("do")) {
            "rate" -> here?.setRate(answer.optInt("rate_permille", 1000))
            "seek" -> {
                // It loads again there: judged meanwhile, it would only be told to jump once more.
                loadedAtMs = SystemClock.elapsedRealtime()
                here?.seekTo(answer.optLong("position_ms") + late)
            }
            "play" -> {
                toldToPlay = true
                here?.setPlaying(true)
            }
            "pause" -> {
                toldToPlay = false
                here?.setPlaying(false)
            }
            "stop" -> {
                toldToPlay = false
                here?.setPlaying(false)
            }
            "load" -> {
                val item = CloudLive.SendItem.from(answer.optJSONObject("item")) ?: return
                val playing = answer.optBoolean("playing")
                val target = player(item.kind == "video")
                if (target == null) {
                    hold(Held.NO_PLAYER)
                    return
                }
                if (active !== target) active?.setPlaying(false)
                active = target
                val state = room?.state
                val current = state?.current?.takeIf { it.item.youtubeId == item.youtubeId }
                    ?: state?.queue?.firstOrNull { it.item.youtubeId == item.youtubeId }
                val at = state?.queue?.indexOfFirst { it.occurrenceId == current?.occurrenceId } ?: -1
                toldToPlay = playing
                loadedAtMs = SystemClock.elapsedRealtime()
                target.load(
                    entry = current?.let(::entry) ?: RoomEntry(java.util.UUID.randomUUID().toString(), item),
                    next = state?.queue.orEmpty().drop(at + 1).map(::entry),
                    positionMs = answer.optLong("position_ms") + if (playing) late else 0,
                    playing = playing,
                )
            }
        }
    }

    private fun entry(e: FriendsState.Entry) = RoomEntry(CloudLive.uuid(e.occurrenceId) ?: e.occurrenceId, e.item)

    // MARK: A listener's buttons

    /**
     * Takes what a button asks when the player here belongs to someone else's
     * room: it goes to the host, or is only the host's to press. False when the
     * player should simply do it, which is always so outside a room and for a host.
     */
    fun takes(ask: Ask, video: Boolean): Boolean {
        // Something else to play is for the room whichever player it is on: a
        // video put on while everyone listens has them all watch it.
        val isTheirs = if (ask is Ask.PlayThis) _state.value.role == Role.MEMBER else isFollowing(video)
        if (!isTheirs) return false
        val room = room ?: return false
        val held = _state.value.held != null
        // Pressed again before the host answered: what was asked last counts, not what the room still says.
        val plays = aheadPlays?.takeIf { isAhead() } ?: (room.state?.isPlaying == true)
        when (ask) {
            Ask.Toggle -> return takes(if (held || !plays) Ask.Play else Ask.Pause, video)
            Ask.Play -> when {
                held -> release()
                !room.canControl -> if (!plays) hostOnly()
                !plays -> {
                    command("play")
                    goAhead(plays = true)
                    toldToPlay = true
                    active?.setPlaying(true)
                }
            }
            Ask.Pause -> when {
                held -> Unit
                !room.canControl -> pauseHere()
                else -> {
                    command("pause")
                    goAhead(plays = false)
                    toldToPlay = false
                    active?.setPlaying(false)
                }
            }
            Ask.Next -> control(room) { command("next") }
            Ask.Previous -> control(room) { command("previous") }
            is Ask.Seek -> control(room) {
                command("seek", "position_ms" to ask.positionMs.coerceAtLeast(0))
                goAhead()
                active?.seekTo(ask.positionMs.coerceAtLeast(0))
            }
            is Ask.Add -> control(room) {
                // Play next goes in backwards, so several land in their order.
                val items = if (ask.playNext) ask.items.asReversed() else ask.items
                for (item in items.take(QUEUE_SENT)) command("queue_add", "item" to item.toJson(), "play_next" to ask.playNext)
                ask.items.firstOrNull()?.let { _notes.tryEmit(Note.Added(it.title)) }
            }
            is Ask.Move, is Ask.Remove -> change(ask)
            is Ask.SkipTo -> control(room) {
                val entry = room.state?.queue?.firstOrNull { CloudLive.uuid(it.occurrenceId) == ask.occurrence }
                if (entry != null) {
                    command("queue_move", "occurrence_id" to entry.occurrenceId, "to_index" to 0)
                    command("next")
                }
            }
            is Ask.PlayThis -> {
                val first = ask.items.firstOrNull()
                if (room.canControl && first != null) {
                    // Paused here before: what they pick themselves they mean to hear.
                    if (held) {
                        _state.update { it.copy(held = null) }
                        toldToPlay = false
                        goAhead()
                    }
                    command("play_item", "item" to first.toJson())
                    ask.items.drop(1).take(PLAY_BRINGS).asReversed().forEach {
                        command("queue_add", "item" to it.toJson(), "play_next" to true)
                    }
                } else {
                    _wayOut.value = WayOut(ask.title, ask.go)
                }
            }
        }
        return true
    }

    /** Moves or takes out a row of the room's queue, from either side of the room. */
    fun change(ask: Ask) {
        val room = room ?: return
        if (_state.value.role == Role.HOST) {
            when (ask) {
                is Ask.Move -> active?.move(ask.occurrence, ask.upcomingIndex.coerceAtLeast(0))
                is Ask.Remove -> active?.remove(ask.occurrence)
                else -> return
            }
            stateSoon()
        } else control(room) {
            when (ask) {
                is Ask.Move ->
                    command("queue_move", "occurrence_id" to CloudLive.hexOfUuid(ask.occurrence), "to_index" to ask.upcomingIndex.coerceAtLeast(0))
                is Ask.Remove -> command("queue_remove", "occurrence_id" to CloudLive.hexOfUuid(ask.occurrence))
                else -> Unit
            }
        }
    }

    /** A seek from a control that can't say where to: true, with a word why, when only the host may. */
    fun refusesSeek(): Boolean {
        if (_state.value.role != Role.MEMBER || room?.canControl == true) return false
        hostOnly()
        return true
    }

    private inline fun control(room: FriendsState.Room, body: () -> Unit) = if (room.canControl) body() else hostOnly()

    private fun hostOnly() {
        _notes.tryEmit(Note.HostOnly(room?.hostName.orEmpty()))
    }

    private fun command(name: String, vararg fields: Pair<String, Any?>) {
        val all = linkedMapOf<String, Any?>(
            "command" to name, "position_ms" to 0L, "item" to null, "occurrence_id" to null, "to_index" to 0, "play_next" to false,
        )
        for ((key, value) in fields) all[key] = value
        CloudFriends.send("room_command", *all.toList().toTypedArray())
    }

    /** The listener leaves the room for [WayOut.title], or stays. */
    fun answerWayOut(leave: Boolean) {
        val out = _wayOut.value ?: return
        _wayOut.value = null
        if (!leave) return
        scope.launch {
            leaveNow()
            out.go()
        }
    }

    /** Something else was put on from outside the app (Android Auto, a voice request): that is leaving. */
    fun playedSomethingElse() {
        if (_state.value.role == Role.MEMBER) leave()
    }

    /** Tries what wouldn't play here once more. */
    fun tryAgain() {
        scope.launch {
            _state.update { it.copy(unplayable = null) }
            step()
        }
    }

    // MARK: Hosting

    /** Says the state after a short pause, once for a burst of changes. */
    private fun stateSoon() {
        stating?.cancel()
        stating = scope.launch {
            delay(200)
            sayState()
        }
    }

    /** What plays here, for everyone in the room (`room_state`). */
    private suspend fun sayState() {
        if (_state.value.role != Role.HOST) return
        val player = active
        val now = player?.now()
        val next = if (now == null) emptyList() else player.upcoming(QUEUE_SENT)
        val only = player != null && now == null && player.hasSomethingOn()
        if (_state.value.isOnlyHere != only) _state.update { it.copy(isOnlyHere = only) }
        try {
            CloudFriends.act(
                "room_state",
                "current" to now?.let { row(it.entry) },
                "queue" to JSONArray().apply { next.forEach { put(row(it)) } },
                "position_ms" to (now?.positionMs ?: 0L),
                // Everyone waits while it loads here, and then starts together.
                "playing" to (now?.isPlaying == true && !now.isBuffering),
                "rate_permille" to 1000,
                "open_control" to openControl,
            )
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            KLog.i(TAG, "The room's state wasn't said: ${e.message}")
        }
    }

    private fun RoomPlayer.hasSomethingOn(): Boolean = this is HasOwnFiles && isPlayingOwnFile()

    private fun row(entry: RoomEntry): JSONObject = JSONObject()
        .put("occurrence_id", CloudLive.hexOfUuid(entry.occurrence) ?: JSONObject.NULL)
        .put("item", entry.item.toJson())
        .put("added_by", addedBy[entry.occurrence] ?: JSONObject.NULL)

    /** Someone in the room pressed a button: do it here, where it plays for everyone. */
    private fun carryOut(event: FriendEvent) {
        if (_state.value.role != Role.HOST) return
        val asked = event.item
        val player = (if (event.text("command") == "play_item") asked?.let { player(it.kind == "video") } else null)
            ?: active ?: players.firstOrNull { !it.isVideo } ?: return
        val from = event.text("from")
        val occurrence = event.text("occurrence_id")?.let(CloudLive::uuid)
        fun added(row: String?) {
            if (row != null && from != null) addedBy[row] = from
        }
        when (event.text("command")) {
            "play" -> player.setPlaying(true)
            "pause" -> player.setPlaying(false)
            "next" -> player.skip(forward = true)
            "previous" -> player.skip(forward = false)
            "seek" -> player.seekTo(event.fields.optLong("position_ms").coerceAtLeast(0))
            "queue_add" -> event.item?.takeIf { it.isSong }?.let { added(player.add(it, event.fields.optBoolean("play_next"))) }
            "play_item" -> event.item?.takeIf { it.isSong }?.let { added(player.playNow(it)) }
            "queue_move" -> occurrence?.let { player.move(it, event.fields.optInt("to_index").coerceAtLeast(0)) }
            "queue_remove" -> occurrence?.let(player::remove)
        }
        stateSoon()
    }

    /** Whether everyone in the room may control it; the host's to say. */
    fun setOpenControl(open: Boolean) {
        scope.launch {
            openControl = open
            sayState()
        }
    }

    // MARK: Being in one

    fun react(emoji: String) {
        scope.launch { _reactions.emit(Reaction(++reactionIds, "", emoji, isMine = true)) }
        CloudFriends.send("room_react", "emoji" to emoji)
    }

    /** Leaves the room, or ends it for everyone when [end] and this device hosts it. */
    fun leave(end: Boolean = false) {
        scope.launch { leaveNow(end) }
    }

    private fun leaveNow(end: Boolean = false) {
        val leaving = room ?: CloudFriends.state.value.friends.room ?: return
        // Out here at once, whatever the server hears and when. What plays
        // plays on: leaving a room is no reason for silence.
        left = leaving.room
        room = null
        enter(Role.NONE)
        CloudFriends.send(if (end) "room_end" else "room_leave")
    }
}

/** A [RoomPlayer] that can also play files only this phone has. */
interface HasOwnFiles {
    fun isPlayingOwnFile(): Boolean
}
