package com.ivor.ivormusic.cloud

import android.content.Context
import com.ivor.ivormusic.data.IncognitoMode
import com.ivor.ivormusic.data.SongSource
import com.ivor.ivormusic.data.StatsRepository
import com.ivor.ivormusic.data.ThemePreferences
import com.ivor.ivormusic.util.KLog
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Friends of the account [KodaCloud] has open: who they are, what they play,
 * rooms, shared playlists and blends (koda-cloud `client/README.md`,
 * "Friends"). The Rust client holds every rule of it; this carries out the
 * requests it asks for, passes live frames, keeps its sealed store, and
 * publishes the state the screens draw.
 *
 * A loop: ask `friends.next` for a request, carry it out, hand back whatever
 * came, until there is none, then save. It runs when the account opens, when
 * the live connection is welcomed or brings a hint, when the device chain
 * moved, after everything the listener does ([act]), and every 15 minutes.
 * Offline it stops and tries again after half a minute or when the connection
 * is back.
 *
 * Nothing of friends exists without a client that has them and a server whose
 * status says it does: [State.access] stays [Access.NONE] and no screen shows
 * a trace of it.
 *
 * **Process-wide state**, as [KodaCloud] is and for the same reason: two loops
 * on one account would answer the same mail twice, and the screens, the
 * players and the live connection all act on one state. Everything mutable is
 * touched only on [confined].
 */
@OptIn(ExperimentalCoroutinesApi::class)
object CloudFriends {
    enum class Access {
        /** The client or the server has no friends: show nothing at all. */
        NONE,

        /** Friends would work, but this profile has no Koda Cloud account yet. */
        NO_ACCOUNT,

        /** An account with friends; [State.friends] is what it holds. */
        OPEN,
    }

    data class State(
        val access: Access = Access.NONE,
        val friends: FriendsState = FriendsState(),
        /** The last loop couldn't reach the server: what is shown is what was last known. */
        val isOffline: Boolean = false,
    ) {
        val isOpen: Boolean get() = access == Access.OPEN
    }

    private const val TAG = "CloudFriends"
    private const val TIMER_MS = 15L * 60 * 1000
    private const val RETRY_MS = 30_000L
    private const val HEARTBEAT_MS = 30_000L
    private const val SAMPLE_DAYS_MS = 90L * 24 * 60 * 60 * 1000
    private const val SAMPLE_SONGS = 150
    private const val RECENT_PLAYS = 10

    /** What passes between friends by the second is written this long after, once for a run of it. */
    private const val SAVE_SOON_MS = 30_000L

    /**
     * This many messages at most go out between two saves. The client allows
     * for the last sixteen to be forgotten when the app is killed (koda-cloud
     * `client/README.md`, "The loop").
     */
    private const val UNSAVED_FRAMES = 8

    /** Said to whoever is there now, every few seconds in a room, and kept by nobody. */
    private val PASSING = setOf("room_state", "room_command", "room_react", "activity")

    private val confined = Dispatchers.IO.limitedParallelism(1)
    private val scope = CoroutineScope(SupervisorJob() + confined)

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()

    private val _events = MutableSharedFlow<FriendEvent>(extraBufferCapacity = 64, onBufferOverflow = BufferOverflow.DROP_OLDEST)

    /** What happened, as it happens. A screen that must not miss one reads [state]. */
    val events: SharedFlow<FriendEvent> = _events.asSharedFlow()

    /** An invite link opened from outside, until the app's screens have dealt with it. */
    private val _invite = MutableStateFlow<String?>(null)
    val invite: StateFlow<String?> = _invite.asStateFlow()

    /** Where a tapped notification leads, until the app went there: a route of `ui/friends`. */
    private val _destination = MutableStateFlow<String?>(null)
    val destination: StateFlow<String?> = _destination.asStateFlow()

    private lateinit var app: Context
    private var started = false

    /** The client this build carries has friends at all. */
    private var clientHasThem = false
    private val checked = CompletableDeferred<Boolean>()

    /**
     * The account open in the client, its profile and its store. Written on
     * [confined] or under [storeLock] by [accountClosing], which KodaCloud
     * calls on its own thread; read under the lock where the file is touched.
     */
    private class Opened(val account: Long, val profile: String, val file: File)
    @Volatile private var opened: Opened? = null
    private val storeLock = Any()

    /** The profile whose account is open, which for a moment after a switch isn't the active one. */
    internal val profileId: String? get() = opened?.profile

    private var loop: Job? = null
    private var again = false
    private var retry: Job? = null

    /** The next loop the client asked for itself (`wait_ms`). */
    private var later: Job? = null
    private var heartbeat: Job? = null

    /** The store as it is, waiting to be written. */
    private var saving: Job? = null
    private var unsavedFrames = 0

    /** The state's version the screens have. */
    private var shownVersion = -1L
    private val redraw = Channel<Unit>(Channel.CONFLATED)
    private var foreground = false
    private var lastLoopMs = 0L

    /** Who hears what plays here, so somebody new does at once and not with the next song. */
    private var listeners = emptySet<String>()

    /** The blends already given this week's sample, so a slow answer isn't given it twice. */
    private val sampled = HashSet<String>()

    // MARK: Starting

    /** Once, from the application, after [KodaCloud] and [CloudLive]. */
    fun start(context: Context) {
        if (started) return
        started = true
        app = context.applicationContext
        FriendsSharing.start(app)
        scope.launch {
            clientHasThem = CloudCore.isAvailable && hasFriends()
            checked.complete(clientHasThem)
            if (!clientHasThem) return@launch
            launch { for (ignored in redraw) { publish(); delay(200) } }
            launch {
                KodaCloud.state
                    .map { Triple(it.account?.takeIf { _ -> it.hasAccount && !it.isRemoved }, it.serverHasFriends, it.hasAccount) }
                    .distinctUntilChanged()
                    .collect { (account, friends, hasAccount) -> follow(account, friends, hasAccount) }
            }
            launch { IncognitoMode.enabled(app).collect { playerChanged() } }
            while (true) {
                delay(TIMER_MS)
                if (foreground || CloudLive.state.value.isPlayingHere) wake("timer")
            }
        }
    }

    /** Whether the client linked in knows friends: an older one refuses the method by name. */
    private fun hasFriends(): Boolean = try {
        CloudCore.call("friends.state", "account" to 0, "now_ms" to CloudCore.nowMs)
        true
    } catch (e: CloudCore.Failure) {
        !e.message.orEmpty().contains("unknown method")
    } catch (e: Exception) {
        false
    }

    fun foregroundChanged(isForeground: Boolean) {
        if (!started) return
        scope.launch {
            foreground = isForeground
            if (!isForeground && saving != null) saveNow()
            if (isForeground && opened != null && System.currentTimeMillis() - lastLoopMs > 60_000) wake("start")
        }
    }

    /** Whether the app is on screen, so an event is shown there and not in a notification. */
    internal val isOnScreen: Boolean get() = foreground

    private suspend fun follow(account: Long?, serverHasFriends: Boolean, hasAccount: Boolean) {
        val now = opened
        if (now != null && (now.account != account || !serverHasFriends)) close()
        if (account == null) {
            _state.value = State(access = if (hasAccount) Access.NONE else Access.NO_ACCOUNT)
            return
        }
        if (!serverHasFriends) {
            _state.value = State()
            return
        }
        if (opened == null) open(account)
    }

    private suspend fun open(account: Long) {
        // Asked on KodaCloud's own thread, so the account and its folder belong together.
        val target = KodaCloud.friendsStore(account) ?: return
        val stored = runCatching { target.second.takeIf { it.exists() }?.readText() }.getOrNull()
        try {
            openStore(account, stored)
        } catch (e: CloudCore.Failure) {
            if (stored == null) {
                KLog.w(TAG, "Friends didn't open: ${e.kind}")
                return
            }
            // A store this client can't read again: set aside rather than lost,
            // and begun anew. Friends themselves come back with the sync.
            KLog.w(TAG, "The friends store didn't open: ${e.kind}")
            runCatching { target.second.renameTo(File(target.second.parentFile, target.second.name + ".old")) }
            try {
                openStore(account, null)
            } catch (again: CloudCore.Failure) {
                KLog.w(TAG, "Friends didn't open: ${again.kind}")
                return
            }
        }
        synchronized(storeLock) { opened = Opened(account, target.first, target.second) }
        sampled.clear()
        listeners = emptySet()
        _state.value = State(access = Access.OPEN)
        publish()
        run(null)
    }

    /**
     * For a sync: waits until [account]'s friends are open, so the ops it pulls
     * reach them. False at once where there are no friends to open.
     */
    internal suspend fun awaitOpen(account: Long): Boolean {
        if (!started || !checked.await() || !KodaCloud.state.value.serverHasFriends) return false
        return withTimeoutOrNull(5_000) { state.first { it.isOpen && opened?.account == account } } != null
    }

    private fun openStore(account: Long, store: String?) {
        CloudCore.call("friends.open", "account" to account, "store" to store, "now_ms" to CloudCore.nowMs)
    }

    private fun close() {
        loop?.cancel()
        loop = null
        retry?.cancel()
        later?.cancel()
        heartbeat?.cancel()
        heartbeat = null
        saving?.cancel()
        saving = null
        unsavedFrames = 0
        shownVersion = -1L
        synchronized(storeLock) {
            save()
            opened = null
        }
        _state.value = State()
        FriendsSharing.closed()
        CloudRoom.roomChanged(null)
    }

    /**
     * [KodaCloud] is about to close [account] in the client: the store is
     * written while the client still has it. [forget] deletes it instead, for
     * an account this device leaves or that is gone.
     */
    internal fun accountClosing(account: Long, forget: Boolean) {
        synchronized(storeLock) {
            val now = opened?.takeIf { it.account == account }
            if (now != null) {
                if (!forget) save()
                opened = null
            }
            if (forget) now?.file?.let { file ->
                file.delete()
                File(file.parentFile, file.name + ".old").delete()
            }
        }
    }

    /**
     * [save] a little later, once for a run of messages: the whole store is
     * written each time, pictures and all, and a room says something every few
     * seconds. On [confined].
     */
    private fun saveSoon() {
        if (saving != null) return
        saving = scope.launch {
            delay(SAVE_SOON_MS)
            saving = null
            unsavedFrames = 0
            save()
        }
    }

    /** [save] on [confined], in place of one that was waiting. */
    private fun saveNow() {
        saving?.cancel()
        saving = null
        unsavedFrames = 0
        save()
    }

    /** Writes the client's sealed store beside the account's other files, whole or not at all. */
    private fun save() {
        synchronized(storeLock) {
            val now = opened ?: return
            try {
                val store = CloudCore.call("friends.save", "account" to now.account).optString("store")
                if (store.isEmpty()) return
                now.file.parentFile?.mkdirs()
                val temp = File(now.file.parentFile, now.file.name + ".tmp")
                temp.writeText(store)
                if (!temp.renameTo(now.file)) {
                    now.file.delete()
                    temp.renameTo(now.file)
                }
            } catch (e: Exception) {
                KLog.w(TAG, "The friends store wasn't written: ${e.message}")
            }
        }
    }

    // MARK: The loop

    /** There may be something to fetch, for [reason] (`start`, `mail`, `friends`, `timer`, `chain`). */
    fun wake(reason: String) {
        if (!started) return
        scope.launch { run(reason) }
    }

    /** Runs the loop, or has the one running go round once more. On [confined]. */
    private fun run(reason: String?) {
        val account = opened?.account ?: return
        if (reason != null) {
            runCatching { CloudCore.call("friends.wake", "account" to account, "reason" to reason, "now_ms" to CloudCore.nowMs) }
        }
        if (ThemePreferences.isLocalOnly(app)) return
        again = true
        if (loop?.isActive == true) return
        retry?.cancel()
        later?.cancel()
        loop = scope.launch {
            while (again) {
                again = false
                if (!pass(account)) break
            }
            loop = null
        }
    }

    /** One run through the client's requests. False when the server couldn't be reached. */
    private suspend fun pass(account: Long): Boolean {
        val origin = KodaCloud.origin ?: return false
        val http = CloudHttp(origin)
        lastLoopMs = System.currentTimeMillis()
        var didSomething = false
        try {
            while (opened?.account == account) {
                val next = CloudCore.call("friends.next", "account" to account, "now_ms" to CloudCore.nowMs)
                if (take(next)) didSomething = true
                val request = next.optJSONObject("request")
                if (request == null) {
                    if (!next.isNull("wait_ms")) goOnIn(next.optLong("wait_ms"))
                    break
                }
                didSomething = true
                val id = request.opt("id")
                val (status, body) = try {
                    carryOut(http, origin, request)
                } catch (e: CloudHttp.Failure) {
                    KLog.i(TAG, "The friends loop stopped: ${e.code.ifEmpty { "no answer" }}")
                    if (opened?.account == account) {
                        CloudCore.call("friends.failed", "account" to account, "id" to id, "now_ms" to CloudCore.nowMs)
                        saveNow()
                    }
                    _state.update { it.copy(isOffline = true) }
                    retryLater()
                    return false
                }
                if (opened?.account != account) return false
                take(
                    CloudCore.call(
                        "friends.done", "account" to account, "id" to id, "status" to status,
                        "body" to CloudCore.b64(body), "now_ms" to CloudCore.nowMs,
                    ),
                )
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            // The account closed under the loop, or a refusal nothing here can mend.
            KLog.w(TAG, "The friends loop ended early: ${e.message}")
        }
        if (opened?.account != account) return false
        // Most runs find nothing to do: in a room someone says something every few seconds.
        if (didSomething) saveNow() else saveSoon()
        _state.update { it.copy(isOffline = false) }
        if (didSomething) redraw.trySend(Unit)
        // The friends collection writes its own ops into the account: push them.
        KodaCloud.pushSoonIfPending()
        return true
    }

    /** One request, signed in; signed in again once when the server no longer knows the session. */
    private suspend fun carryOut(http: CloudHttp, origin: String, request: JSONObject): Pair<Int, ByteArray> {
        val method = request.optString("method", "GET")
        val path = request.optString("path")
        val body = CloudCore.bytes(request, "body")
        val token = KodaCloud.liveSession(origin)
        val answer = http.exchange(method, path, body, token)
        if (answer.first != 401) return answer
        return http.exchange(method, path, body, KodaCloud.freshSession(origin, token))
    }

    /** Something the client holds back can be tried [waitMs] from now; it needs no wake. */
    private fun goOnIn(waitMs: Long) {
        later?.cancel()
        later = scope.launch {
            delay(waitMs.coerceAtLeast(250))
            later = null
            run(null)
        }
    }

    private fun retryLater() {
        retry?.cancel()
        retry = scope.launch {
            delay(RETRY_MS)
            run(null)
        }
    }

    /**
     * Takes what an answer of the client carries: its frames onto the live
     * connection, its events to whoever they are for. [persist] writes the
     * store before a frame leaves, so what was sent is never forgotten;
     * without it only the last few messages can be ([UNSAVED_FRAMES]), and the
     * client skips past those once it has been saved after a group's first
     * (`save`).
     * Answers whether it carried anything.
     */
    private suspend fun take(answer: JSONObject, persist: Boolean = false): Boolean {
        val frames = CloudCore.strings(answer.optJSONArray("frames")).filter { it.isNotEmpty() }
        unsavedFrames += frames.size
        if (persist || answer.optBoolean("save") || unsavedFrames >= UNSAVED_FRAMES) saveNow()
        if (frames.isNotEmpty()) CloudLive.sendFrames(frames.map(CloudCore::unb64))
        val events = answer.optJSONArray("events")
        if (events == null || events.length() == 0) return frames.isNotEmpty()
        // The state first: whoever hears an event reads it at once.
        publish()
        for (i in 0 until events.length()) {
            val fields = events.optJSONObject(i) ?: continue
            val event = FriendEvent(fields.optString("type"), fields)
            when (event.type) {
                "error" -> KLog.i(TAG, "A friends action failed: ${event.text("action")} ${event.text("code")}")
                "friend_added" -> _state.value.friends.friend(event.text("account_id"))?.takeIf(FriendsSharing::shares)?.let {
                    send("set_sharing", "account_id" to it.accountId, "share" to true)
                }
                "security_warning" -> KLog.w(TAG, "A friend's devices changed in a way they must not")
            }
            CloudRoom.happened(event)
            if (!foreground) CloudFriendsNotices.show(app, event, _state.value.friends)
            _events.emit(event)
        }
        return true
    }

    /** Reads the state again and gives it to the screens. On [confined]. */
    private suspend fun publish() {
        val account = opened?.account ?: return
        val version: Long
        val friends = try {
            val answer = CloudCore.call("friends.state", "account" to account, "now_ms" to CloudCore.nowMs)
            version = answer.optLong("version", -1L)
            FriendsState.from(answer)
        } catch (e: Exception) {
            KLog.w(TAG, "The friends state wasn't read: ${e.message}")
            return
        }
        if (opened?.account != account) return
        shownVersion = version
        FriendsSharing.published(friends)
        _state.update { it.copy(access = Access.OPEN, friends = friends) }
        CloudRoom.roomChanged(friends.room)
        giveSamples(friends)
        val hear = if (!friends.ready || friends.me.hidden) emptySet() else friends.friends.filter { it.sharing }.mapTo(HashSet()) { it.accountId }
        if ((hear - listeners).isNotEmpty()) playerChanged()
        listeners = hear
    }

    // MARK: The live connection and the sync

    /** `live.read` answered `friends`: a friend's message that needed no request. */
    internal fun heard(answer: JSONObject) {
        scope.launch {
            if (opened == null) return@launch
            // The player first: a pause is heard when it is carried out, not when it is written down.
            take(answer)
            saveSoon()
            if (answer.optLong("state_version", -1L) != shownVersion) redraw.trySend(Unit)
            run(null)
        }
    }

    /** Pulled ops, given whole: the client takes the `friends` collection's and skips the rest. */
    internal fun apply(account: Long, changes: JSONArray) {
        taken(account) { CloudCore.call("friends.apply", "account" to account, "changes" to changes, "now_ms" to CloudCore.nowMs) }
    }

    /**
     * Has the client take synced friends, on the sync's own thread, and saves
     * them before the sync notes the ops as read. Their events and the loop follow.
     */
    private fun taken(account: Long, call: () -> JSONObject) {
        val answer = runCatching(call).onFailure { KLog.w(TAG, "Synced friends weren't taken: ${it.message}") }.getOrNull()
        save()
        scope.launch {
            if (opened?.account != account) return@launch
            answer?.let { take(it) }
            redraw.trySend(Unit)
            run(null)
        }
    }

    internal fun applySnapshot(account: Long, body: ByteArray) {
        taken(account) {
            CloudCore.call("friends.apply_snapshot", "account" to account, "body" to CloudCore.b64(body), "now_ms" to CloudCore.nowMs)
        }
    }

    /** The body of a `friends` snapshot, for KodaCloud to write; null when there is nothing in one. */
    internal fun snapshot(account: Long): ByteArray? =
        runCatching { CloudCore.bytes(CloudCore.call("friends.snapshot", "account" to account), "body") }.getOrNull()

    // MARK: Doing things

    /**
     * Has the client do [action] (`friends.act`) and answers what it says.
     * Throws [CloudCore.Failure] when it is refused on the spot; anything the
     * server says about it comes later as an event.
     */
    suspend fun act(action: String, vararg params: Pair<String, Any?>): JSONObject = withContext(confined) {
        val account = opened?.account ?: throw CloudCore.Failure("closed", "No account")
        if (action == "withdraw_invite") params.firstOrNull { it.first == "invite_id" }?.let { FriendsSharing.withdrew(it.second.toString()) }
        val answer = call(account, action, *params)
        val isPassing = action in PASSING
        take(answer, persist = !isPassing)
        if (isPassing) saveSoon()
        redraw.trySend(Unit)
        run(null)
        answer
    }

    /** [act] for something that only asks and changes nothing: no save, no loop. */
    suspend fun ask(action: String, vararg params: Pair<String, Any?>): JSONObject = withContext(confined) {
        val account = opened?.account ?: throw CloudCore.Failure("closed", "No account")
        val answer = call(account, action, *params)
        // Rare here, but whatever the client gives is never dropped.
        if ((answer.optJSONArray("frames")?.length() ?: 0) + (answer.optJSONArray("events")?.length() ?: 0) > 0) {
            take(answer, persist = true)
            run(null)
        }
        answer
    }

    /**
     * [block] in one turn with the client: from an [ask] in it to the [act]
     * that follows, nothing from friends arrives.
     */
    internal suspend fun <T> inOneTurn(block: suspend () -> T): T = withContext(confined) { block() }

    /**
     * What keeps a room member's player with the host (`room_follow`).
     * [positionMs] was read at [atMs] on `SystemClock.elapsedRealtime`; it is
     * run forward to the moment the client is asked, which may be a little later.
     */
    internal suspend fun follow(positionMs: Long, atMs: Long, playing: Boolean, itemId: String?): JSONObject =
        withContext(confined) {
            val waited = if (playing) (android.os.SystemClock.elapsedRealtime() - atMs).coerceAtLeast(0) else 0
            ask("room_follow", "position_ms" to positionMs + waited, "playing" to playing, "item_id" to itemId, "leads" to true)
        }

    /** [act] from a button: a refusal is logged and shown as an `error` event like the server's own. */
    fun send(action: String, vararg params: Pair<String, Any?>) {
        if (!started) return
        scope.launch {
            try {
                act(action, *params)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                KLog.i(TAG, "$action was refused: ${e.message}")
                _events.emit(refusal(action, e))
            }
        }
    }

    private fun refusal(action: String, e: Exception) = FriendEvent(
        "error",
        JSONObject().put("type", "error").put("action", action).put("code", (e as? CloudCore.Failure)?.kind ?: "other"),
    )

    /**
     * [act], then how it ended: the first event [ends] accepts, or the `error`
     * that names it. Null when nothing came within [timeoutMs]: offline, where
     * the client goes on with it by itself once it can.
     */
    suspend fun settle(
        action: String,
        vararg params: Pair<String, Any?>,
        timeoutMs: Long = 25_000,
        ends: (FriendEvent) -> Boolean,
    ): FriendEvent? = withTimeoutOrNull(timeoutMs) {
        coroutineScope {
            // Listening before it is asked, so an answer given at once isn't missed.
            val ended = async(start = CoroutineStart.UNDISPATCHED) {
                events.first { (it.type == "error" && it.text("action") == action) || ends(it) }
            }
            try {
                act(action, *params)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                ended.cancel()
                return@coroutineScope refusal(action, e)
            }
            ended.await()
        }
    }

    /**
     * [act] for an action no event ends: done once the state no longer lists
     * it as on its way. Answers the `error`, or null when it went through.
     */
    suspend fun finish(action: String, vararg params: Pair<String, Any?>, timeoutMs: Long = 25_000): Outcome = coroutineScope {
        val refused = async(start = CoroutineStart.UNDISPATCHED) {
            events.first { it.type == "error" && it.text("action") == action }
        }
        try {
            act(action, *params)
            withContext(confined) { publish() }
            val done = withTimeoutOrNull(timeoutMs) { state.first { action !in it.friends.busy } } != null
            // The state drops the action just before its error is told.
            val error = withTimeoutOrNull(400) { refused.await() }
            when {
                error != null -> Outcome.Refused(error)
                done -> Outcome.Done
                else -> Outcome.Waiting
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            Outcome.Refused(refusal(action, e))
        } finally {
            refused.cancel()
        }
    }

    sealed interface Outcome {
        data object Done : Outcome

        /** Still on its way: offline, or the server is slow. */
        data object Waiting : Outcome
        data class Refused(val event: FriendEvent) : Outcome
    }

    private fun call(account: Long, action: String, vararg params: Pair<String, Any?>): JSONObject =
        CloudCore.call(
            "friends.act",
            JSONObject().put("account", account).put("action", action).put("now_ms", CloudCore.nowMs)
                .apply { for ((key, value) in params) put(key, value ?: JSONObject.NULL) },
        )

    // MARK: What this device plays, for friends

    /** The player here changed: friends this account shares with see it. From any thread. */
    fun playerChanged() {
        if (!started) return
        scope.launch {
            if (opened == null) return@launch
            heartbeat?.cancel()
            heartbeat = scope.launch {
                // A scrub or a run of skips is one change.
                delay(600)
                while (shareActivity()) delay(HEARTBEAT_MS)
            }
        }
    }

    /**
     * Tells the client what plays here. It decides who hears it: each friend's
     * switch and the one that hides from everyone live there. Answers whether
     * something is playing, so it is said again half a minute from now.
     */
    private suspend fun shareActivity(): Boolean {
        val profile = opened?.profile ?: return false
        val friends = _state.value.friends
        if (!friends.ready || friends.me.hidden || friends.friends.none { it.sharing }) return false
        val incognito = IncognitoMode.isEnabled(app)
        val presence = if (incognito) null else withContext(Dispatchers.Main.immediate) { CloudRoom.presence() ?: CloudLive.friendsPresence() }
        val recent = if (incognito) emptyList() else history(profile).take(RECENT_PLAYS)
        try {
            act(
                "activity",
                "presence" to presence,
                "recent" to JSONArray().apply {
                    for (play in recent) put(JSONObject().put("item", play.first.toJson()).put("played_ms", play.second))
                },
                "incognito" to incognito,
            )
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            KLog.i(TAG, "Activity wasn't said: ${e.message}")
        }
        return presence?.optBoolean("playing") == true
    }

    /** This profile's plays another device can play, newest first, with when each began. */
    private suspend fun history(profile: String): List<Pair<CloudLive.SendItem, Long>> =
        StatsRepository(app, profile).loadHistory()
            .asSequence()
            .filter { it.source == SongSource.YOUTUBE && it.songId.isNotBlank() }
            .map { CloudLive.SendItem("song", it.songId, it.title, it.artist, it.thumbnailUrl, it.duration) to it.timestamp }
            .toList()

    // MARK: Blends

    /** Gives the client this profile's most played songs when a blend waits for them. */
    private fun giveSamples(friends: FriendsState) {
        val waiting = friends.blends.filter { it.needsSample }.map { "${it.blend}:${it.week}" }.filter { it !in sampled }
        val profile = opened?.profile
        if (waiting.isEmpty() || profile == null) return
        sampled += waiting
        scope.launch {
            try {
                val since = System.currentTimeMillis() - SAMPLE_DAYS_MS
                val songs = history(profile)
                    .filter { it.second >= since }
                    .groupBy { it.first.youtubeId }
                    .values
                    .sortedByDescending { it.size }
                    .take(SAMPLE_SONGS)
                act(
                    "blend_sample",
                    "songs" to JSONArray().apply {
                        for (plays in songs) put(JSONObject().put("item", plays.first().first.toJson()).put("plays", plays.size))
                    },
                )
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                // Asked for again with the next state.
                sampled -= waiting.toSet()
                KLog.i(TAG, "A blend's songs weren't given: ${e.message}")
            }
        }
    }

    // MARK: Coming from outside

    /** Whether [text] is a link that invites to be friends. */
    fun isInvite(text: String?): Boolean = text?.trim()?.startsWith("koda-cloud://invite?") == true

    /** The invite link somewhere in [text], a message shared or pasted whole; null when there is none. */
    fun inviteIn(text: String?): String? = text?.let { INVITE.find(it)?.value }?.trimEnd('.', ',', ')', '>', '"', '\'', '”')

    private val INVITE = Regex("koda-cloud://invite\\?\\S+")

    /** An invite link opened outside Koda, or scanned: the app's screens take it from here. */
    fun openInvite(link: String) {
        _invite.value = link.trim()
    }

    fun inviteTaken() {
        _invite.value = null
    }

    fun openPlace(route: String) {
        _destination.value = route
    }

    fun placeOpened() {
        _destination.value = null
    }
}
