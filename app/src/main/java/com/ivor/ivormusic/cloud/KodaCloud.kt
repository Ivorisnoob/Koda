package com.ivor.ivormusic.cloud

import android.content.Context
import android.os.Build
import android.provider.Settings
import com.ivor.ivormusic.data.AccountChoice
import com.ivor.ivormusic.data.AccountSwitcher
import com.ivor.ivormusic.data.HistorySync
import com.ivor.ivormusic.data.LikedSongsRepository
import com.ivor.ivormusic.data.OfflineKeeper
import com.ivor.ivormusic.data.PlaylistRepository
import com.ivor.ivormusic.data.ProfileManager
import com.ivor.ivormusic.data.SavedPlaylistsRepository
import com.ivor.ivormusic.data.StatsRepository
import com.ivor.ivormusic.data.ThemePreferences
import com.ivor.ivormusic.util.KLog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.URI
import java.net.URLEncoder

/**
 * Koda Cloud for the active profile: its account on this device, and keeping
 * the library in step with the profile's other devices (koda-cloud). The
 * account's keys are sealed by a Keystore key ([CloudKeyStore]); the server
 * only ever holds ciphertext.
 *
 * A sync: sign in if the session is gone, read new chain links and the key
 * updates they bring, restore snapshots on a device's first sync, turn what
 * changed in the library into ops, push them, pull and merge other devices'
 * ops, acknowledge them, and write a snapshot of any collection that is due
 * one. It runs on start, coming to the foreground, a few seconds after the
 * library changes (half a minute after a play), every five minutes, and from
 * Sync now. Local Only mode holds every sync.
 *
 * **Process-wide state**, the seventeenth: the settings page, the pairing sheet
 * and the app's start and foreground hooks act on one account, and two copies
 * of it would each write the same ops. Everything mutable is touched only on
 * [confined], one coroutine at a time, as Koda for iPhone keeps its service on
 * the main actor.
 */
@OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
object KodaCloud {
    /** A device the account lists. */
    data class Device(
        val id: String,
        /** The name it gave itself, sealed in the chain; null until it names itself. */
        val name: String?,
        /** `android`, `ios`, `macos` or `windows`, as it said. */
        val platform: String?,
        val addedMs: Long?,
        val isActive: Boolean,
        val isThisDevice: Boolean,
    )

    /**
     * What the server says the account's plan allows and what it uses
     * (`GET /v1/account`, read through the client's `usage.read`). Limits live
     * on the server; the app only shows them (koda-cloud invariant 5).
     */
    data class Plan(
        /** The plan's name in the server's configuration, such as `free`. */
        val name: String,
        val devices: Int,
        val deviceLimit: Int,
        /** The encrypted library on the server: ops and snapshots, with their restore points. */
        val syncBytes: Long,
        val syncLimit: Long,
        val restoreDays: Int,
        /** This device is past the device limit: it receives changes but can't send them. */
        val isReadOnly: Boolean,
        /** When the server last saw each active device sign in, by device id; 0 for never. */
        val devicesSeen: Map<String, Long> = emptyMap(),
    ) {
        val storageFraction: Float
            get() = if (syncLimit > 0) (syncBytes.toDouble() / syncLimit).coerceIn(0.0, 1.0).toFloat() else 0f

        fun toJson(): String = JSONObject()
            .put("plan", name).put("read_only", isReadOnly)
            .put("limits", JSONObject().put("devices", deviceLimit).put("sync_bytes", syncLimit).put("restore_days", restoreDays))
            .put("usage", JSONObject().put("devices", devices).put("sync_bytes", syncBytes))
            .put("devices_seen", org.json.JSONArray().apply {
                for ((id, ms) in devicesSeen) put(JSONObject().put("device_id", id).put("last_seen_ms", ms))
            })
            .toString()

        companion object {
            /** The client's answer, which is also the shape kept in `plan.json`. */
            fun from(answer: JSONObject): Plan {
                val limits = answer.optJSONObject("limits") ?: JSONObject()
                val usage = answer.optJSONObject("usage") ?: JSONObject()
                val seen = answer.optJSONArray("devices_seen")
                val devicesSeen = LinkedHashMap<String, Long>()
                if (seen != null) for (i in 0 until seen.length()) {
                    val d = seen.optJSONObject(i) ?: continue
                    val id = d.optString("device_id").takeIf { it.isNotEmpty() } ?: continue
                    devicesSeen[id] = d.optLong("last_seen_ms").coerceAtLeast(0)
                }
                return Plan(
                    name = answer.optString("plan"),
                    devices = usage.optInt("devices"),
                    deviceLimit = limits.optInt("devices"),
                    syncBytes = usage.optLong("sync_bytes"),
                    syncLimit = limits.optLong("sync_bytes"),
                    restoreDays = limits.optInt("restore_days"),
                    isReadOnly = answer.optBoolean("read_only"),
                    devicesSeen = devicesSeen,
                )
            }
        }
    }

    data class State(
        val isAvailable: Boolean = false,
        /** The linked client reads the plan (`usage.read`); without it the plan is never shown. */
        val readsPlan: Boolean = false,
        val hasAccount: Boolean = false,
        val server: String = "",
        val devices: List<Device> = emptyList(),
        val isSyncing: Boolean = false,
        val lastSyncedMs: Long? = null,
        val lastError: String? = null,
        val pendingCount: Int = 0,
        /** The server says this device was removed, or the account is gone: it can only leave now. */
        val isRemoved: Boolean = false,
        /** Set once this device recovers an account, until the person has looked at its devices. */
        val justRecovered: Boolean = false,
        /**
         * The profile that has a Google account as well as this one. The Koda
         * Cloud account stays closed until the listener has chosen
         * ([com.ivor.ivormusic.data.AccountChoice]); null when there is nothing to choose.
         */
        val needsChoice: String? = null,
        /** The client's handle of the account open now, so the live connection follows a profile switch. */
        val account: Long? = null,
        /** The account's plan as the server last said, kept in `plan.json`; null until the first answer. */
        val plan: Plan? = null,
        /** The collections the server accepts (`GET /v1/status`); null until it has said. */
        val collections: Set<String>? = null,
        /** The server runs friends (`features.friends` of `GET /v1/status`); see [CloudFriends]. */
        val serverHasFriends: Boolean = false,
    )

    const val PLATFORM = "android"

    private val confined = Dispatchers.Default.limitedParallelism(1)
    private val scope = CoroutineScope(SupervisorJob() + confined)

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()

    private lateinit var app: Context
    private var started = false
    private var handle: Long? = null
    private var token: Pair<String, Long>? = null
    private var mirror = CloudMirror()
    private var history = CloudHistory()
    private var historyChanged = false
    private var profile: String? = null
    private var scheduled: Job? = null
    private var scheduledFor = 0L
    private var again = false
    private var isChangingChain = false
    private var readsPlan = false

    private val log = "KodaCloud"

    // MARK: Starting

    /** Once, from the application: opens the active profile's account and starts watching the library. */
    fun start(context: Context) {
        if (started) return
        started = true
        app = context.applicationContext
        scope.launch {
            // Loads the native library: off the main thread, once.
            val available = CloudCore.isAvailable
            readsPlan = available && runCatching { CloudCore.call("usage.read", "body" to "") }.isSuccess
            _state.update { it.copy(isAvailable = available, readsPlan = readsPlan) }
            if (!available) return@launch
            openActiveProfile()
            launch { LikedSongsRepository(app).likedSongs.drop(1).debounce(500).collect { libraryChanged() } }
            launch { PlaylistRepository(app).userPlaylists.drop(1).debounce(500).collect { libraryChanged() } }
            launch { SavedPlaylistsRepository(app).savedPlaylists.drop(1).debounce(500).collect { libraryChanged() } }
            launch { OfflineKeeper.marks.drop(1).debounce(500).collect { libraryChanged() } }
            launch { HistorySync.played.collect { if (handle != null) syncSoon(30_000) } }
            launch {
                // A profile renamed here goes to the account's other devices.
                ProfileManager(app).profiles
                    .map { list -> list.firstOrNull { it.id == profile }?.name }
                    .distinctUntilChanged()
                    .drop(1)
                    .collect { withContext(confined) { if (profileNameChange() != null) syncSoon(3_000) } }
            }
            launch { HistorySync.removals.collect { historyRemoved(it) } }
            // A switch opens the other profile's account soon after, once it
            // has settled: changing mode can be a switch too (ModeAccounts).
            launch {
                merge(ProfileManager(app).activeProfileId.drop(1), AccountSwitcher.signedOutInPlace).debounce(2_000).collect {
                    withContext(confined) { settleOnActiveProfile() }
                }
            }
            launch {
                while (true) {
                    delay(300_000)
                    sync()
                }
            }
        }
    }

    /** The app came to the foreground. */
    fun becameActive() {
        if (!started) return
        scope.launch { if (_state.value.isAvailable) syncSoon(500) }
    }

    /** Koda's own server: the address filled in until the person types another. */
    const val DEFAULT_SERVER = "koda-cloud.onrender.com"

    /** The server new accounts go to: the last one typed, or [DEFAULT_SERVER] when none was. */
    var serverDraft: String
        get() = prefs().getString("server", null)?.takeIf { it.isNotBlank() } ?: DEFAULT_SERVER
        set(value) = prefs().edit().putString("server", value).apply()

    private fun prefs() = app.getSharedPreferences("koda_cloud", Context.MODE_PRIVATE)

    private val folder: File? get() = profile?.let { CloudFiles.folder(app, it) }
    private val keyStore: CloudKeyStore? get() = profile?.let { CloudKeyStore(app, it) }
    private val stateFile: File? get() = folder?.let { File(it, "state.json") }
    private val mirrorFile: File? get() = folder?.let { File(it, "mirror.json") }
    private val historyFile: File? get() = folder?.let { File(it, "history.json") }
    private val planFile: File? get() = folder?.let { File(it, "plan.json") }

    /** What [CloudFriends] keeps: sealed by the client, and unreadable without this device's keys. */
    private val friendsFile: File? get() = folder?.let { File(it, "friends.sealed") }

    /** Set while a recovered account still owes its epoch rotation (recovery.md). */
    private val rotationKey: String? get() = profile?.let { "rotate_$it" }

    /** Takes the active profile's account, if it has one, when the profile changed (or on start). */
    internal fun openActiveProfile() {
        val active = ProfileManager.activeProfileId(app)
        if (active.isEmpty()) return
        val hasBoth = AccountChoice.usesCloud(app, active) && AccountChoice.usesGoogle(app, active)
        if (active == profile && hasBoth == (_state.value.needsChoice != null)) return
        // A sync under way finishes with the account it began with, or half of
        // one account's changes would be put into the other's library. The
        // next one, asked for here, opens the new profile.
        if (isBusy) { again = true; return }
        save()
        close()
        profile = active
        if (hasBoth) {
            _state.update { it.copy(needsChoice = active) }
            return
        }
        val keys = keyStore?.read() ?: return
        val saved = stateFile?.takeIf { it.exists() }?.readText().orEmpty()
        try {
            val opened = CloudCore.call("account.open", "keys" to keys, "state" to saved)
            handle = opened.optLong("account").takeIf { opened.has("account") }
            mirror = CloudMirror.from(mirrorFile?.takeIf { it.exists() }?.readText())
            history = CloudHistory.from(historyFile?.takeIf { it.exists() }?.readText())
            val plan = runCatching { planFile?.takeIf { it.exists() }?.readText()?.let { Plan.from(JSONObject(it)) } }.getOrNull()
            _state.update {
                it.copy(
                    hasAccount = handle != null, account = handle, plan = plan,
                    collections = savedCollections(origin), serverHasFriends = savedFriends(origin),
                )
            }
            refreshInfo()
            syncSoon(1_000)
        } catch (e: Exception) {
            KLog.e(log, "Koda Cloud account didn't open", e)
            _state.update { it.copy(lastError = e.message) }
        }
    }

    private val isBusy: Boolean get() = _state.value.isSyncing || isChangingChain

    /** [openActiveProfile], first waiting for a sync of another profile's account to end. */
    internal suspend fun settleOnActiveProfile() {
        while (isBusy && ProfileManager.activeProfileId(app) != profile) delay(100)
        openActiveProfile()
    }

    private fun close() {
        scheduled?.cancel()
        scheduledFor = 0
        handle?.let {
            CloudFriends.accountClosing(it, forget = false)
            runCatching { CloudCore.call("account.close", "account" to it) }
        }
        handle = null
        closeLists()
        token = null
        mirror = CloudMirror()
        history = CloudHistory()
        _state.value = State(isAvailable = CloudCore.isAvailable, readsPlan = readsPlan)
    }

    /** Adopts an account this device just made, joined or recovered, and syncs it. */
    private fun adopt(account: Long) {
        handle = account
        friendsFile?.delete()
        friendsFedKey?.let { prefs().edit().remove(it).apply() }
        resetLists()
        mirror = CloudMirror()
        history = CloudHistory()
        historyChanged = true
        _state.update { it.copy(hasAccount = true, isRemoved = false, account = account, plan = null) }
        save()
        refreshInfo()
        syncSoon(100)
    }

    /** [leave], for the account of [profileId] and no other. */
    suspend fun leave(profileId: String) = withContext(confined) {
        settleOnActiveProfile()
        if (profile == profileId) leave()
    }

    /** Forgets the account on this device. The account and the other devices carry on. */
    suspend fun leave() = withContext(confined) {
        scheduled?.cancel()
        scheduledFor = 0
        handle?.let {
            CloudFriends.accountClosing(it, forget = true)
            runCatching { CloudCore.call("account.close", "account" to it) }
        }
        keyStore?.delete()
        listOfNotNull(stateFile, mirrorFile, historyFile, planFile, friendsFile).forEach { it.delete() }
        rotationKey?.let { prefs().edit().remove(it).apply() }
        friendsFedKey?.let { prefs().edit().remove(it).apply() }
        resetLists()
        handle = null
        token = null
        mirror = CloudMirror()
        history = CloudHistory()
        _state.value = State(isAvailable = CloudCore.isAvailable, readsPlan = readsPlan)
    }

    /** Writes the account, the mirror and the history it knows; the keys only sealed. */
    private fun save() {
        val account = handle ?: return
        val files = runCatching { CloudCore.call("account.files", "account" to account) }.getOrNull() ?: return
        folder?.mkdirs()
        files.optString("keys").takeIf { it.isNotEmpty() }?.let { keyStore?.save(it) }
        files.optString("state").takeIf { files.has("state") }?.let { text -> stateFile?.let { writeAtomically(it, text) } }
        mirrorFile?.let { writeAtomically(it, mirror.toJson()) }
        lists?.let { lists ->
            runCatching { CloudCore.call("playlists.save", "playlists" to lists).optString("state") }.getOrNull()
                ?.takeIf { it.isNotEmpty() }?.let { text -> listsFile?.let { writeAtomically(it, text) } }
        }
        if (historyChanged) {
            historyChanged = false
            historyFile?.let { writeAtomically(it, history.toJson()) }
        }
    }

    private fun writeAtomically(file: File, text: String) {
        try {
            val temp = File(file.parentFile, file.name + ".tmp")
            temp.writeText(text)
            if (!temp.renameTo(file)) {
                file.delete()
                temp.renameTo(file)
            }
        } catch (e: Exception) {
            KLog.e(log, "Koda Cloud couldn't write ${file.name}", e)
        }
    }

    // MARK: Making an account

    /** A profile has a Google account or a Koda Cloud one ([AccountChoice]). Screens ask first; this is what holds. */
    internal fun requireNoGoogle() {
        if (profile?.let { AccountChoice.usesGoogle(app, it) } == true) {
            throw CloudCore.Failure("google", app.getString(com.ivor.ivormusic.R.string.choice_cloud_refused))
        }
    }

    /** The canonical origin of what was typed, or a reason it isn't one. */
    fun origin(text: String): String {
        var typed = text.trim()
        if (!typed.contains("://")) typed = "https://$typed"
        val canonical = CloudCore.call("origin", "url" to typed).optString("origin")
        val uri = try { URI(canonical) } catch (e: Exception) { null }
            ?: throw CloudCore.Failure("malformed", "That server address isn't valid.")
        // Plain HTTP only to this device, for a local test server (protocol.md, "Transport").
        if (uri.scheme == "http" && uri.host != "localhost" && uri.host != "127.0.0.1") {
            throw CloudCore.Failure("malformed", "Koda Cloud servers need an https:// address.")
        }
        return canonical
    }

    /** Creates an account with this device as its first. Returns the 24 recovery words, shown once. */
    suspend fun createAccount(server: String): String = withContext(confined) {
        settleOnActiveProfile()
        requireNoGoogle()
        val origin = origin(server)
        val created = CloudCore.call(
            "account.create", "origin" to origin, "now_ms" to CloudCore.nowMs,
            "name" to deviceName(), "platform" to PLATFORM,
        )
        val account = created.optLong("account")
        val body = CloudCore.bytes(created, "body")
        val words = created.optString("words")
        if (!created.has("account") || body == null || words.isEmpty()) {
            throw CloudCore.Failure("internal", "Koda Cloud couldn't make the account.")
        }
        try {
            CloudHttp(origin).send("POST", "/v1/accounts", body)
        } catch (e: Exception) {
            runCatching { CloudCore.call("account.close", "account" to account) }
            throw e
        }
        // The device that makes the account names it after its profile.
        setNameRole(NAME_WRITES)
        adopt(account)
        words
    }

    // MARK: This device's name

    /** What this device calls itself in the account's device list: the name set in Android's settings, or its model. */
    fun deviceName(): String {
        val named = runCatching { Settings.Global.getString(app.contentResolver, Settings.Global.DEVICE_NAME) }
            .getOrNull()?.trim().orEmpty()
        val model = Build.MODEL.orEmpty().trim().ifEmpty { "Android" }
        return clipped(named.ifEmpty { model })
    }

    /** [name] cut to whole characters within 64 UTF-8 bytes. */
    fun clipped(name: String): String {
        val out = StringBuilder()
        var i = 0
        while (i < name.length) {
            val end = name.offsetByCodePoints(i, 1)
            val piece = name.substring(i, end)
            if (out.toString().toByteArray().size + piece.toByteArray().size > 64) break
            out.append(piece)
            i = end
        }
        return out.toString()
    }

    // MARK: Signing in

    internal val origin: String?
        get() = handle?.let { runCatching { CloudCore.call("account.info", "account" to it).optString("origin") }.getOrNull() }
            ?.takeIf { it.isNotEmpty() }

    internal val accountHandle: Long? get() = handle

    /** A session token, signing in again when the last is near its end. */
    internal suspend fun session(origin: String, account: Long? = null): String {
        val target = account ?: handle ?: throw CloudCore.Failure("malformed", "No account")
        if (account == null) token?.let { (value, expires) -> if (expires - CloudCore.nowMs > 60_000) return value }
        val http = CloudHttp(origin)
        val challenge = http.send("POST", "/v1/auth/challenge",
            CloudCore.bytes(CloudCore.call("account.challenge", "account" to target), "body"))
        val request = CloudCore.call("account.session", "account" to target, "challenge" to CloudCore.b64(challenge))
        val answer = try {
            http.send("POST", "/v1/auth/session", CloudCore.bytes(request, "body"))
        } catch (e: CloudHttp.Failure) {
            // A valid signature is refused with this only when the device was removed (auth.md).
            if (account == null && e.code == "device_removed") _state.update { it.copy(isRemoved = true) }
            throw e
        }
        val session = CloudCore.call("session.read", "body" to CloudCore.b64(answer))
        val value = session.optString("token").takeIf { it.isNotEmpty() }
            ?: throw CloudCore.Failure("malformed", "No session")
        if (account == null) token = value to session.optLong("expires_ms")
        return value
    }

    /** Reads the chain links after this device's head, then the key updates they bring (keys.md). */
    internal suspend fun fetchChain(account: Long, origin: String, token: String) {
        val before = chainHead(account)
        try {
            readChain(account, origin, token)
        } finally {
            // Friends' groups follow the account's devices: new links and new
            // keys are theirs to act on, whether or not all of it arrived.
            if (account == handle && chainHead(account) != before) CloudFriends.wake("chain")
        }
    }

    /** How far this device has read the chain and the key updates, to tell whether a fetch moved them. */
    private fun chainHead(account: Long): String = runCatching {
        CloudCore.call("account.chain_after", "account" to account).opt("after").toString() + "/" +
            CloudCore.call("account.key_updates_after", "account" to account).opt("after").toString()
    }.getOrDefault("")

    private suspend fun readChain(account: Long, origin: String, token: String) {
        val http = CloudHttp(origin)
        while (true) {
            val after = CloudCore.call("account.chain_after", "account" to account)
            val path = if (after.isNull("after") || !after.has("after")) "/v1/chain" else "/v1/chain?after=${after.optLong("after")}"
            val page = http.send("GET", path, token = token)
            val read = CloudCore.call("account.chain_page", "account" to account, "body" to CloudCore.b64(page))
            if (!read.optBoolean("has_more")) break
        }
        val info = CloudCore.call("account.info", "account" to account)
        if (info.optString("keys") == "current") return
        while (true) {
            val after = CloudCore.call("account.key_updates_after", "account" to account).optLong("after")
            val page = http.send("GET", "/v1/key-updates?after=$after", token = token)
            val read = CloudCore.call("account.key_updates_page", "account" to account, "body" to CloudCore.b64(page))
            if (!read.optBoolean("has_more")) break
        }
        val keys = CloudCore.call("account.apply_key_updates", "account" to account).optString("keys")
        if (keys == "missing") {
            throw CloudCore.Failure("missing", "This device is waiting for the account's new keys. Try again in a moment.")
        }
    }

    // MARK: Syncing

    private fun libraryChanged() {
        if (handle == null || _state.value.isSyncing) return
        scope.launch {
            if (changes().isNotEmpty() || ownPlaylists()?.let { listEdits(it).isNotEmpty() } == true) syncSoon(3_000)
        }
    }

    /** Syncs after [delayMs], or sooner if one is already due sooner. Called on [confined]. */
    private fun syncSoon(delayMs: Long) {
        if (handle == null) return
        val whenMs = System.currentTimeMillis() + delayMs
        if (scheduledFor != 0L && scheduledFor <= whenMs) return
        scheduled?.cancel()
        scheduledFor = whenMs
        scheduled = scope.launch {
            delay(delayMs)
            scheduledFor = 0
            sync()
        }
    }

    /** Settings opened: follow a profile switch since the last sync, and show the newest device list. */
    fun refresh() {
        if (started) scope.launch {
            if (!_state.value.isAvailable) return@launch
            openActiveProfile()
            refreshInfo()
        }
    }

    /** Sync now, from Settings. */
    fun syncNow() {
        if (started) scope.launch { sync() }
    }

    /**
     * Sync now and wait for it, for a pull to refresh: [limitMs] at most, and
     * the sync itself goes on after that. Nothing to wait for without an account.
     */
    suspend fun syncAndWait(limitMs: Long) {
        if (!started || !_state.value.hasAccount) return
        val syncing = scope.launch { sync() }
        withTimeoutOrNull(limitMs) {
            syncing.join()
            state.first { !it.isSyncing }
        }
    }

    private suspend fun sync() {
        openActiveProfile()
        val account = handle ?: return
        val origin = origin ?: return
        if (_state.value.isRemoved || ThemePreferences.isLocalOnly(app)) return
        if (_state.value.isSyncing || isChangingChain) { again = true; return }
        _state.update { it.copy(isSyncing = true) }
        try {
            val token = session(origin)
            val http = CloudHttp(origin)
            fetchChain(account, origin, token)
            readStatus(origin)
            // Open before the pull: friends' ops are the client's to take as they arrive.
            val friendsOpen = CloudFriends.awaitOpen(account)
            if (rotationKey?.let { prefs().getBoolean(it, false) } == true) rotateEpoch(account, http, token)
            if (CloudCore.call("account.cursor", "account" to account).optString("cursor").isEmpty()) {
                // A device's first sync: restore what snapshots hold before reading ops.
                restoreSnapshots(account, http, token)
            } else if (friendsOpen && friendsFedKey?.let { prefs().getBoolean(it, false) } == false) {
                // Friends came to this server or this app after the device's first sync.
                restoreSnapshot(account, http, token, FRIENDS)
            }
            if (friendsOpen) friendsFedKey?.let { prefs().edit().putBoolean(it, true).apply() }
            ownPlaylists()?.let { lists -> startOwnPlaylists(account, http, token, lists) }
            writeChanges(account)
            push(account, http, token, origin)
            pull(account, http, token, origin)
            // Both playlist collections pulled to the end: convert, then this device's edits.
            ownPlaylists()?.let { lists -> if (afterPull(account, lists)) push(account, http, token, origin) }
            CloudCore.bytes(CloudCore.call("account.ack", "account" to account), "body")?.let { ack ->
                http.send("POST", "/v1/sync/ack", ack, token)
                CloudCore.call("account.acked", "account" to account)
            }
            writeSnapshots(account, http, token)
            _state.update { it.copy(lastSyncedMs = System.currentTimeMillis(), lastError = null) }
        } catch (e: CloudHttp.Failure) {
            if (e.code == "session_expired") {
                // The token outlived its session: the next sync signs in again.
                token = null
                again = true
                _state.update { it.copy(lastError = null) }
            } else {
                KLog.w(log, "Koda Cloud sync failed: ${e.code}")
                _state.update { it.copy(lastError = e.friendly) }
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            KLog.w(log, "Koda Cloud sync failed", e)
            _state.update { it.copy(lastError = e.message) }
        } finally {
            // Also after a refusal: a limit reached is exactly when the plan is worth seeing.
            if (currentCoroutineContext().isActive) readPlan(origin)
            _state.update { it.copy(isSyncing = false) }
            save()
            refreshInfo()
            if (again) { again = false; syncSoon(200) }
        }
    }

    /**
     * Asks the server for the account's plan and usage. Quietly keeps the last
     * answer when it can't: the plan is shown, never needed.
     */
    private suspend fun readPlan(origin: String) {
        if (!readsPlan || token == null) return
        try {
            val body = CloudHttp(origin).send("GET", "/v1/account", token = session(origin))
            val read = Plan.from(CloudCore.call("usage.read", "body" to CloudCore.b64(body)))
            if (read == _state.value.plan) return
            _state.update { it.copy(plan = read) }
            planFile?.let { writeAtomically(it, read.toJson()) }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            KLog.w(log, "Koda Cloud couldn't read the plan", e)
        }
    }

    /** One register change waiting to be written. */
    private data class Pending(val collection: String, val key: String, val value: String?)

    /** Keys this app writes: followed artists in `likes` (saved on iPhone or Mac) are kept, never touched. */
    private fun owns(collection: String, key: String) =
        collection != "likes" || key.startsWith("song:") || CloudLibrary.isSavedKey(key)

    private const val KEEP_OFFLINE = "keep_offline"

    /** The register collections this device writes: `keep_offline` only to a server that lists it. */
    private fun registerCollections(): List<String> =
        CloudLibrary.registers + listOfNotNull(KEEP_OFFLINE.takeIf { serverKeeps(it) })

    /**
     * Whether this device can read [value] as it would write it: an item it
     * can't (an album from a newer app, say) is left alone, never removed.
     */
    private fun readable(collection: String, key: String, value: String): Boolean = when {
        collection == KEEP_OFFLINE -> CloudLibrary.keepReadable(key, value)
        collection == "likes" && CloudLibrary.isSavedKey(key) -> CloudLibrary.savedFrom(key, value) != null
        else -> true
    }

    /** Every difference between the library and the mirror. */
    private fun changes(): List<Pending> {
        val now = libraryState()
        val out = ArrayList<Pending>()
        // With own_playlists, playlists are written through the client and `playlists` no more.
        val merged = ownPlaylists() != null
        for (collection in registerCollections()) {
            if (merged && collection == "playlists") continue
            val current = now[collection].orEmpty()
            val synced = mirror.values(collection).filter { (key, value) -> owns(collection, key) && readable(collection, key, value) }
            for ((key, value) in current.toSortedMap()) if (synced[key] != value) out += Pending(collection, key, value)
            for (key in synced.keys.sorted()) if (key !in current) out += Pending(collection, key, null)
        }
        return out
    }

    private fun libraryState(): Map<String, Map<String, String>> {
        val likes = mirror.values("likes")
        return CloudLibrary.state(
            LikedSongsRepository(app, profile).likedSongs.value,
            PlaylistRepository(app, profile).userPlaylists.value,
            SavedPlaylistsRepository(app, profile).savedPlaylists.value,
            OfflineKeeper.marks.value,
        ) { likes[it] }
    }

    private val savedFedKey: String? get() = profile?.let { "saved_fed_$it" }

    /**
     * Once, the first sync after saved albums and playlists began to sync
     * here: those another device saved, which this device kept unshown until
     * now, are saved here, so they meet this device's as the union rather than
     * being written as removed.
     */
    private fun feedSaved() {
        val key = savedFedKey ?: return
        if (prefs().getBoolean(key, false)) return
        val saved = SavedPlaylistsRepository(app, profile)
        for ((k, value) in mirror.values("likes")) {
            if (!CloudLibrary.isSavedKey(k)) continue
            val item = CloudLibrary.savedFrom(k, value) ?: continue
            if (saved.savedPlaylists.value.none { OfflineKeeper.savedKey(it) == k }) saved.save(item)
        }
        // Kept as this device writes them, so they aren't all written back for
        // differing only in how the JSON is spelled.
        val now = libraryState()["likes"].orEmpty()
        for (k in mirror.values("likes").keys.filter { CloudLibrary.isSavedKey(it) }) {
            val version = mirror.version("likes", k) ?: continue
            now[k]?.let { mirror.set("likes", k, version, it) }
        }
        prefs().edit().putBoolean(key, true).apply()
    }

    private suspend fun writeChanges(account: Long) {
        feedSaved()
        for (change in changes()) {
            val version = write(account, change.collection, change.key, change.value) ?: continue
            mirror.set(change.collection, change.key, version, change.value)
        }
        ownPlaylists()?.let { lists -> editLists(account, lists) }
        if (ProfileManager.activeProfileId(app) == profile) writeProfileName(account)
        val plays = StatsRepository(app, profile).loadHistory()
        for ((key, value) in history.unsent(plays)) {
            val version = write(account, "history", key, value) ?: continue
            history.apply(key, value, version)
            historyChanged = true
        }
    }

    /** Writes one change as an op; its clock, or null if the client refused it. */
    private fun write(account: Long, collection: String, key: String, value: String?): CloudLibrary.Version? = try {
        val written = CloudCore.call(
            "account.write", "account" to account, "collection" to collection,
            "change" to CloudCore.b64(CloudLibrary.change(key, value)), "now_ms" to CloudCore.nowMs,
        )
        CloudLibrary.Version.ofOp(written)
    } catch (e: Exception) {
        KLog.w(log, "Koda Cloud refused a change to $collection")
        null
    }

    /** Plays the listener removed here become clears, so they go on every device. */
    private suspend fun historyRemoved(removal: HistorySync.Removal) {
        if (removal.profileId != profile) settleOnActiveProfile()
        if (removal.profileId != profile) return
        val account = handle ?: return
        if (_state.value.isRemoved) return
        val key = CloudHistory.clearKey(removal.from, removal.to, removal.songId)
        val item = CloudHistory.clearItem(removal.from, removal.to, removal.songId)
        val version = write(account, "history", key, item) ?: return
        history.apply(key, item, version)
        historyChanged = true
        save()
        syncSoon(3_000)
    }

    /**
     * Pushes everything waiting. A push refused with `stale_epoch` means the
     * epoch moved while the ops waited: with the new chain and keys fetched,
     * the client writes them again under it (keys.md), and the push goes again.
     */
    private suspend fun push(account: Long, http: CloudHttp, token: String, origin: String) {
        var staleTries = 0
        while (true) {
            val push = CloudCore.call("account.push", "account" to account)
            val body = CloudCore.bytes(push, "body") ?: break
            try {
                http.send("POST", "/v1/sync/push", body, token)
            } catch (e: CloudHttp.Failure) {
                if (e.code == "stale_epoch" && staleTries < 3) {
                    staleTries++
                    fetchChain(account, origin, token)
                    CloudCore.call("account.push_stale", "account" to account)
                    continue
                }
                throw e
            }
            CloudCore.call("account.pushed", "account" to account, "count" to push.optInt("count"))
            save()
        }
    }

    private suspend fun pull(account: Long, http: CloudHttp, token: String, origin: String) {
        while (true) {
            val cursor = CloudCore.call("account.cursor", "account" to account).optString("cursor")
            val path = if (cursor.isEmpty()) "/v1/sync/pull" else "/v1/sync/pull?cursor=${URLEncoder.encode(cursor, "UTF-8")}"
            val page = http.send("GET", path, token = token)
            val pulled = CloudCore.call("account.pull", "account" to account, "body" to CloudCore.b64(page), "now_ms" to CloudCore.nowMs)
            merge(pulled)
            if (pulled.optBoolean("need_chain")) {
                fetchChain(account, origin, token)
                merge(CloudCore.call("account.retry", "account" to account, "now_ms" to CloudCore.nowMs))
            }
            save()
            if (!pulled.optBoolean("has_more")) break
        }
    }

    private suspend fun merge(answer: JSONObject) {
        val changes = answer.optJSONArray("changes") ?: return
        ownPlaylists()?.let { lists ->
            // Both playlist collections go to the client as they came, each in
            // order. Only what own_playlists changed is shown here: a playlist
            // changed only in `playlists` and not converted yet reads as absent
            // (`playlists.get` reads own_playlists), and showing that would
            // delete it here, cover and device files with it, until the
            // conversion after the pull brought it back.
            for (collection in listOf(OWN_PLAYLISTS, "playlists")) {
                val pulled = JSONArray()
                for (i in 0 until changes.length()) {
                    val change = changes.optJSONObject(i) ?: continue
                    if (change.optString("collection") == collection) pulled.put(change)
                }
                if (pulled.length() == 0) continue
                try {
                    val changed = CloudCore.call("playlists.apply", "playlists" to lists, "changes" to pulled)
                    if (collection == OWN_PLAYLISTS) applyLists(lists, CloudCore.strings(changed.optJSONArray("changed")))
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (e: Exception) {
                    KLog.w(log, "Koda Cloud's client couldn't merge playlists")
                }
            }
        }
        val friends = JSONArray()
        for (i in 0 until changes.length()) {
            changes.optJSONObject(i)?.takeIf { it.optString("collection") == FRIENDS }?.let(friends::put)
        }
        if (friends.length() > 0) handle?.let { CloudFriends.apply(it, friends) }
        val items = LinkedHashMap<String, MutableList<CloudLibrary.Item>>()
        for (i in 0 until changes.length()) {
            val change = changes.optJSONObject(i) ?: continue
            // Friends are the client's to merge, above.
            val collection = change.optString("collection").takeIf { it.isNotEmpty() && it != FRIENDS } ?: continue
            val bytes = change.optString("change").takeIf { it.isNotEmpty() }?.let { CloudCore.unb64(it) } ?: continue
            val (key, value) = CloudLibrary.read(bytes) ?: continue
            items.getOrPut(collection) { ArrayList() } += CloudLibrary.Item(key, value, CloudLibrary.Version.ofOp(change))
        }
        // Saves before marks: a mark counts only while its album or playlist is saved.
        for ((collection, list) in items.entries.sortedBy { if (it.key == "likes") 0 else 1 }) apply(list, collection)
    }

    /** Applies changes, from ops or a snapshot, to one collection. */
    private suspend fun apply(items: List<CloudLibrary.Item>, collection: String) {
        if (collection == "history") return applyHistory(items)
        if (collection == "inbox") return applyInbox(items)
        if (collection == "profile") return applyProfile(items)
        if (collection == KEEP_OFFLINE) return applyKeepOffline(items)
        if (collection !in CloudLibrary.registers) return
        if (collection == "playlists" && ownPlaylists() != null) {
            // Shown from own_playlists now; kept so snapshots written here still hold it.
            for (item in items) {
                val known = mirror.version(collection, item.key)
                if (known == null || item.version > known) mirror.set(collection, item.key, item.version, item.value)
            }
            return
        }
        val applied = ArrayList<String>()
        for (item in items) {
            val known = mirror.version(collection, item.key)
            if (known != null && known >= item.version) continue
            if (!owns(collection, item.key)) {
                // Not this app's to show, but kept, so snapshots written here still hold it.
                mirror.set(collection, item.key, item.version, item.value)
                continue
            }
            if (!applyRegister(collection, item.key, item.value)) {
                // A saved album or playlist this version can't read: left alone,
                // but kept, so snapshots written here still hold it.
                if (collection == "likes" && CloudLibrary.isSavedKey(item.key)) mirror.set(collection, item.key, item.version, item.value)
                continue
            }
            mirror.set(collection, item.key, item.version, item.value)
            applied += item.key
        }
        if (applied.isEmpty()) return
        // The mirror keeps each item as this device now writes it, so it isn't written back.
        val now = libraryState()[collection].orEmpty()
        for (key in applied) mirror.version(collection, key)?.let { mirror.set(collection, key, it, now[key]) }
    }

    /** Puts one item into the library, or takes it out; false for a change this version doesn't understand. */
    private suspend fun applyRegister(collection: String, key: String, value: String?): Boolean {
        when (collection) {
            "likes" -> {
                if (CloudLibrary.isSavedKey(key)) return applySaved(key, value)
                if (!key.startsWith("song:")) return false
                val id = key.removePrefix("song:")
                val liked = LikedSongsRepository(app, profile)
                if (value == null) {
                    if (liked.isLikedInKoda(id)) liked.unlikeSong(id)
                } else {
                    val song = CloudLibrary.songFrom(runCatching { JSONObject(value) }.getOrNull()) ?: return false
                    if (song.id != id) return false
                    if (!liked.isLikedInKoda(id)) liked.likeSong(song)
                }
            }
            "playlists" -> {
                val playlists = PlaylistRepository(app, profile)
                val existing = playlists.userPlaylists.value.find { CloudLibrary.canonicalUuid(it.id) == key }
                if (value == null) {
                    existing?.let { playlists.deletePlaylist(it.id) }
                    return true
                }
                if (CloudLibrary.canonicalUuid(key) != key) return false
                val o = runCatching { JSONObject(value) }.getOrNull() ?: return false
                val name = o.optString("name").takeIf { o.has("name") } ?: return false
                val songs = o.optJSONArray("songs")
                val list = buildList {
                    if (songs != null) for (i in 0 until songs.length()) CloudLibrary.songFrom(songs.optJSONObject(i))?.let { add(it) }
                }
                val created = if (o.has("created")) ((o.optDouble("created") + CloudLibrary.REFERENCE_DATE_SECONDS) * 1000).toLong()
                else System.currentTimeMillis()
                playlists.applySyncedPlaylist(
                    id = existing?.id ?: key.lowercase(), name = name,
                    description = o.optString("summary").takeIf { o.has("summary") && !o.isNull("summary") && it.isNotBlank() },
                    createdAt = created, songs = list, travels = CloudLibrary::travels,
                )
            }
            else -> return false
        }
        return true
    }

    /** A saved album or YouTube playlist from another device, or its removal. */
    private fun applySaved(key: String, value: String?): Boolean {
        val saved = SavedPlaylistsRepository(app, profile)
        val existing = saved.savedPlaylists.value.firstOrNull { OfflineKeeper.savedKey(it) == key }
        if (value == null) {
            existing?.let { saved.remove(it.id) }
            return true
        }
        val item = CloudLibrary.savedFrom(key, value) ?: return false
        // One saved here keeps its own id and address; only what it says is refreshed.
        saved.save(if (existing != null) item.copy(id = existing.id, url = existing.url, isAlbum = existing.isAlbum) else item)
        return true
    }

    /**
     * Keep offline everywhere for saved albums and playlists (collections.md,
     * `keep_offline`). A mark counts only while the item is saved: one for an
     * item not saved here is kept in the mirror, and the next sync, coming
     * after this pull, writes its removal, as every device does.
     */
    private fun applyKeepOffline(items: List<CloudLibrary.Item>) {
        val saved = SavedPlaylistsRepository(app, profile).savedPlaylists.value.mapNotNullTo(HashSet()) { OfflineKeeper.savedKey(it) }
        for (item in items) {
            val known = mirror.version(KEEP_OFFLINE, item.key)
            if (known != null && known >= item.version) continue
            val value = item.value
            if (value == null) {
                mirror.set(KEEP_OFFLINE, item.key, item.version, null)
                OfflineKeeper.setSynced(item.key, false)
                continue
            }
            if (!CloudLibrary.keepReadable(item.key, value)) {
                // Left alone: kept for snapshots, never acted on or removed.
                mirror.set(KEEP_OFFLINE, item.key, item.version, value)
                continue
            }
            mirror.set(KEEP_OFFLINE, item.key, item.version, CloudLibrary.KEEP_ITEM)
            if (item.key in saved) OfflineKeeper.setSynced(item.key, true)
        }
    }

    /** History in one go: clears first, then the plays still shown once every change is in. */
    private suspend fun applyHistory(items: List<CloudLibrary.Item>) {
        val plays = ArrayList<CloudHistory.Play>()
        val clears = ArrayList<CloudHistory.Clear>()
        for (item in items) {
            when (val applied = history.apply(item.key, item.value, item.version)) {
                is CloudHistory.Applied.NewPlay -> plays += applied.play
                is CloudHistory.Applied.NewClear -> clears += applied.clear
                else -> {}
            }
        }
        if (plays.isEmpty() && clears.isEmpty()) return
        historyChanged = true
        val stats = StatsRepository(app, profile)
        for (clear in clears) stats.applySyncedClear(clear.from, clear.to, clear.song)
        stats.mergeSynced(plays.filter { history.isShown(it.songId, it.at) }.mapNotNull { it.toEntry() })
    }

    // MARK: What the server keeps

    private var statusReadMs = 0L

    /**
     * The collections the server accepts (`GET /v1/status`), read at most every
     * 15 minutes and kept per server, so a sync without an answer goes by the
     * last one. A collection added after v1's first ten is written only to a
     * server that lists it: a push naming one it doesn't know is refused whole.
     */
    private suspend fun readStatus(origin: String) {
        if (_state.value.collections != null && System.currentTimeMillis() - statusReadMs < 15 * 60_000L) return
        try {
            val status = JSONObject(String(CloudHttp(origin).send("GET", "/v1/status")))
            val listed = CloudCore.strings(status.optJSONArray("collections")).filter { it.isNotEmpty() }.toSet()
            val friends = status.optJSONObject("features")?.optBoolean("friends") == true
            statusReadMs = System.currentTimeMillis()
            prefs().edit()
                .putString("collections_$origin", org.json.JSONArray(listed.toList()).toString())
                .putBoolean("friends_$origin", friends)
                .apply()
            _state.update { it.copy(collections = listed, serverHasFriends = friends) }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            KLog.w(log, "Koda Cloud couldn't read the server's status")
            if (_state.value.collections == null) _state.update { it.copy(collections = savedCollections(origin)) }
        }
    }

    private fun savedCollections(origin: String?): Set<String>? {
        val text = origin?.let { prefs().getString("collections_$it", null) } ?: return null
        return runCatching { CloudCore.strings(org.json.JSONArray(text)).toSet() }.getOrNull()
    }

    /** What the server last said about running friends, so they are there at once after a restart. */
    private fun savedFriends(origin: String?): Boolean = origin?.let { prefs().getBoolean("friends_$it", false) } == true

    private const val FRIENDS = "friends"

    /** Set once this device asked for the `friends` snapshot, which an earlier version never did. */
    private val friendsFedKey: String? get() = profile?.let { "friends_fed_$it" }

    /** Whether the server lists [collection] in `GET /v1/status`. */
    internal fun serverKeeps(collection: String): Boolean = _state.value.collections?.contains(collection) == true

    /** Every collection this device restores and writes snapshots of. */
    private fun snapshotCollections(): List<String> =
        CloudLibrary.registers + "history" + "profile" +
            listOfNotNull(
                OWN_PLAYLISTS.takeIf { serverKeeps(it) }, "inbox".takeIf { serverKeeps(it) },
                KEEP_OFFLINE.takeIf { serverKeeps(it) },
                FRIENDS.takeIf { serverKeeps(it) && CloudFriends.state.value.isOpen },
            )

    // MARK: Send to device

    /** A `play_item` sent more than this long ago is opened instead: music starting by itself much later would surprise. */
    private const val INBOX_PLAY_MS = 10L * 60 * 1000

    /** An inbox item older than this is removed without being carried out. */
    private const val INBOX_DROP_MS = 30L * 24 * 60 * 60 * 1000

    /**
     * Writes a `play_item` or `open_item` for a device that isn't connected
     * to the `inbox` collection (collections.md, "`inbox`"); it carries it out
     * when it next syncs. False when it can't be sent: no account, Local Only
     * mode, or a server that doesn't list `inbox`.
     */
    internal suspend fun sendToInbox(to: String, action: String, item: JSONObject): Boolean = withContext(confined) {
        settleOnActiveProfile()
        val account = handle ?: return@withContext false
        val origin = origin ?: return@withContext false
        if (_state.value.isRemoved || ThemePreferences.isLocalOnly(app)) return@withContext false
        if (_state.value.collections == null) readStatus(origin)
        if (!serverKeeps("inbox")) return@withContext false
        val id = ByteArray(16).also { java.security.SecureRandom().nextBytes(it) }.joinToString("") { "%02x".format(it) }
        val key = "send:$id"
        val value = JSONObject()
            .put("action", action)
            .put("item", item)
            .put("sent_ms", System.currentTimeMillis())
            .put("to", to)
            .toString()
        val version = write(account, "inbox", key, value) ?: return@withContext false
        mirror.set("inbox", key, version, value)
        save()
        syncSoon(300)
        true
    }

    /**
     * Inbox items: each is kept as a register, and one addressed to this device
     * is taken: removed first (written and saved), then carried out, so it is
     * carried out at most once (collections.md, "`inbox`").
     */
    private suspend fun applyInbox(items: List<CloudLibrary.Item>) {
        val account = handle ?: return
        val me = runCatching { CloudCore.call("account.info", "account" to account).optString("device_id") }
            .getOrNull()?.takeIf { it.isNotEmpty() } ?: return
        var took = false
        for (item in items) {
            val known = mirror.version("inbox", item.key)
            if (known != null && known >= item.version) continue
            mirror.set("inbox", item.key, item.version, item.value)
            if (!item.key.startsWith("send:")) continue
            val o = item.value?.let { runCatching { JSONObject(it) }.getOrNull() } ?: continue
            if (o.optString("to") != me) continue
            val action = o.optString("action").takeIf { it == "play_item" || it == "open_item" } ?: continue
            val sent = CloudLive.SendItem.from(o.optJSONObject("item")) ?: continue
            val sentMs = (o.opt("sent_ms") as? Number)?.toLong() ?: continue
            val removed = write(account, "inbox", item.key, null) ?: continue
            mirror.set("inbox", item.key, removed, null)
            save()
            took = true
            val age = System.currentTimeMillis() - sentMs
            if (age > INBOX_DROP_MS) continue
            val carried = if (action == "play_item" && age > INBOX_PLAY_MS) "open_item" else action
            val from = _state.value.devices.firstOrNull { it.id == item.version.device }?.name
            CloudLive.carryOutSent(carried, sent, from)
        }
        if (took) syncSoon(1_000)
    }

    // MARK: Snapshots

    /** On a device's first sync, each collection's current snapshot (collections.md, "Snapshots"). */
    private suspend fun restoreSnapshots(account: Long, http: CloudHttp, token: String) {
        for (collection in snapshotCollections()) restoreSnapshot(account, http, token, collection)
    }

    /** Restores the newest snapshot of [collection], when the client says one is worth taking. */
    private suspend fun restoreSnapshot(account: Long, http: CloudHttp, token: String, collection: String) {
        try {
            val list = http.send("GET", "/v1/sync/snapshots?collection=$collection", token = token)
            val pick = CloudCore.call("account.snapshot_pick", "account" to account, "body" to CloudCore.b64(list), "collection" to collection)
            val id = pick.optString("snapshot_id").takeIf { pick.has("snapshot_id") && !pick.isNull("snapshot_id") } ?: return
            val parts = pick.optInt("parts")
            if (parts <= 0) return
            for (n in 1..parts) {
                val part = http.send("GET", "/v1/sync/snapshots/$id/parts/$n", token = token)
                CloudCore.call("account.snapshot_take_part", "account" to account, "n" to n, "body" to CloudCore.b64(part))
            }
            val restored = CloudCore.call("account.snapshot_restore", "account" to account)
            val body = CloudCore.bytes(restored, "body")
            if (body != null && collection in LIST_COLLECTIONS) {
                ownPlaylists()?.let { lists ->
                    val changed = CloudCore.call(
                        "playlists.apply_snapshot", "playlists" to lists, "collection" to collection, "body" to CloudCore.b64(body),
                    )
                    // A `playlists` snapshot shows nothing until converted (see merge).
                    if (collection == OWN_PLAYLISTS) applyLists(lists, CloudCore.strings(changed.optJSONArray("changed")))
                }
            }
            if (collection == FRIENDS) body?.let { CloudFriends.applySnapshot(account, it) }
            else if (collection != OWN_PLAYLISTS) body?.let { CloudLibrary.readSnapshot(it) }?.let { apply(it, collection) }
            save()
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            KLog.w(log, "Koda Cloud snapshot of $collection wasn't restored")
        }
    }

    /** A snapshot of each collection the client says is due, from everything this device knows of it. */
    private suspend fun writeSnapshots(account: Long, http: CloudHttp, token: String) {
        val due = runCatching {
            CloudCore.strings(CloudCore.call("account.snapshot_due", "account" to account, "now_ms" to CloudCore.nowMs).optJSONArray("collections"))
        }.getOrNull() ?: return
        for (collection in due) {
            val items = when (collection) {
                "history" -> history.snapshotItems()
                in CloudLibrary.registers, "inbox", "profile", KEEP_OFFLINE -> mirror.snapshotItems(collection)
                else -> emptyList()
            }
            // Merged playlists are the client's to write, converted items marked.
            val body = if (collection == OWN_PLAYLISTS) {
                ownPlaylists()?.let { lists ->
                    runCatching { CloudCore.bytes(CloudCore.call("playlists.snapshot", "playlists" to lists, "collection" to collection), "body") }.getOrNull()
                }?.takeIf { CloudLibrary.readSnapshot(it)?.isNotEmpty() == true }
            } else if (collection == FRIENDS) {
                CloudFriends.snapshot(account).takeIf { serverKeeps(FRIENDS) }
            } else {
                items.takeIf { it.isNotEmpty() }?.let { CloudLibrary.snapshot(it) }
            }
            if (body == null) continue
            try {
                val made = CloudCore.call(
                    "account.snapshot", "account" to account, "collection" to collection,
                    "body" to CloudCore.b64(body), "now_ms" to CloudCore.nowMs,
                )
                val created = http.send("POST", "/v1/sync/snapshots", CloudCore.bytes(made, "body"), token)
                val id = CloudCore.call("snapshot.created", "body" to CloudCore.b64(created)).optString("snapshot_id")
                if (id.isEmpty()) continue
                for (n in 1..maxOf(made.optInt("parts"), 1)) {
                    val part = CloudCore.call("account.snapshot_part", "account" to account, "n" to n)
                    http.send("PUT", "/v1/sync/snapshots/$id/parts/$n", CloudCore.bytes(part, "body"), token)
                }
                CloudCore.call("account.snapshot_uploaded", "account" to account)
                save()
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                KLog.w(log, "Koda Cloud snapshot of $collection wasn't written")
            }
        }
    }

    // MARK: Changing the chain

    /** Runs [body] with syncs held off, after any sync already running. */
    private suspend fun <T> changingChain(body: suspend () -> T): T = withContext(confined) {
        while (_state.value.isSyncing || isChangingChain) delay(150)
        isChangingChain = true
        try {
            body()
        } finally {
            isChangingChain = false
            if (again) { again = false; syncSoon(200) }
        }
    }

    /**
     * Appends a link the client wrote: sent again once if the answer was lost,
     * since an identical retry changes nothing (chain.md); on a refusal the
     * client forgets it. A `chain_conflict` means another device wrote first:
     * the chain is fetched and the link written again on top, once.
     */
    private suspend fun appendLink(method: String, params: Map<String, Any?>, account: Long, http: CloudHttp, token: String) {
        for (attempt in 0 until 2) {
            fetchChain(account, http.origin, token)
            val call = JSONObject().apply {
                for ((k, v) in params) put(k, v)
                put("account", account)
                put("now_ms", CloudCore.nowMs)
            }
            val body = CloudCore.bytes(CloudCore.call(method, call), "body")
            try {
                try {
                    http.send("POST", "/v1/chain", body, token)
                } catch (e: CloudHttp.Failure) {
                    if (e.status != 0) throw e
                    http.send("POST", "/v1/chain", body, token)
                }
                CloudCore.call("account.chain_written", "account" to account)
                save()
                refreshInfo()
                return
            } catch (e: CloudHttp.Failure) {
                runCatching { CloudCore.call("account.chain_refused", "account" to account) }
                if (e.code == "chain_conflict" && attempt == 0) continue
                throw e
            }
        }
    }

    /**
     * Removes another device: it can't read anything written from now on (a
     * new epoch and account key, sealed to every device that stays), and its
     * session ends. What it already has stays on it.
     */
    suspend fun removeDevice(id: String) {
        changingChain {
            val account = handle ?: throw CloudCore.Failure("malformed", "No account")
            val origin = origin ?: throw CloudCore.Failure("malformed", "No account")
            appendLink("account.remove_device", mapOf("device_id" to id), account, CloudHttp(origin), session(origin))
        }
        withContext(confined) { syncSoon(300) }
    }

    /** Names a device of the account (this one, or another the person recognises). */
    suspend fun rename(device: Device, to: String) {
        val name = clipped(to.trim())
        if (name.isEmpty()) return
        val platform = if (device.isThisDevice) PLATFORM else device.platform.orEmpty()
        changingChain {
            val account = handle ?: throw CloudCore.Failure("malformed", "No account")
            val origin = origin ?: throw CloudCore.Failure("malformed", "No account")
            appendLink(
                "account.rename", mapOf("device_id" to device.id, "name" to name, "platform" to platform),
                account, CloudHttp(origin), session(origin)
            )
        }
    }

    /** Names this device the first time it holds the account's keys, after joining by pairing. */
    internal suspend fun nameThisDevice() {
        val id = withContext(confined) {
            handle?.let { runCatching { CloudCore.call("account.info", "account" to it).optString("device_id") }.getOrNull() }
        }?.takeIf { it.isNotEmpty() } ?: return
        try {
            rename(Device(id, null, PLATFORM, null, isActive = true, isThisDevice = true), deviceName())
        } catch (e: Exception) {
            KLog.w(log, "Koda Cloud couldn't name this device")
        }
    }

    /** A new epoch: after a recovery, so a lost device's keys open nothing new (recovery.md). */
    private suspend fun rotateEpoch(account: Long, http: CloudHttp, token: String) {
        val wasChanging = isChangingChain
        isChangingChain = true
        try {
            appendLink("account.rotate_epoch", emptyMap(), account, http, token)
            rotationKey?.let { prefs().edit().remove(it).apply() }
        } finally {
            isChangingChain = wasChanging
        }
    }

    // MARK: Recovery and the account

    /** The client's BIP-39 word list, for checking recovery words as they are typed. */
    val wordList: List<String> by lazy {
        runCatching { CloudCore.strings(CloudCore.call("recovery.word_list").optJSONArray("words")) }.getOrDefault(emptyList())
    }

    /**
     * Recovers the account the 24 words open, on [server], with this device as
     * a new one in it, then moves the account to a new epoch so any device lost
     * with the old keys reads nothing from now on.
     */
    suspend fun recover(server: String, words: String) = withContext(confined) {
        settleOnActiveProfile()
        requireNoGoogle()
        val origin = origin(server)
        val http = CloudHttp(origin)
        val started = CloudCore.call("recovery.start", "origin" to origin, "words" to words)
        if (!started.has("recovery")) throw CloudCore.Failure("internal", "Koda Cloud couldn't start the recovery.")
        val recovery = started.optLong("recovery")
        var finished = false
        try {
            val grant = try {
                val challenge = http.send("POST", "/v1/recovery/challenge",
                    CloudCore.bytes(CloudCore.call("recovery.challenge", "recovery" to recovery), "body"))
                val request = CloudCore.call("recovery.bundle", "recovery" to recovery, "challenge" to CloudCore.b64(challenge))
                val bundle = http.send("POST", "/v1/recovery/bundle", CloudCore.bytes(request, "body"))
                CloudCore.call("recovery.take_bundle", "recovery" to recovery, "body" to CloudCore.b64(bundle)).optString("token")
            } catch (e: CloudHttp.Failure) {
                if (e.status in 400..499 && e.code != "rate_limited") {
                    throw CloudCore.Failure("refused", "These words don't open an account on this server. Check each word, and that the server is the one the account was made on.")
                }
                throw e
            }
            while (true) {
                val after = CloudCore.call("recovery.chain_after", "recovery" to recovery)
                val path = if (!after.has("after") || after.isNull("after")) "/v1/recovery/chain" else "/v1/recovery/chain?after=${after.optLong("after")}"
                val page = http.send("GET", path, token = grant)
                if (!CloudCore.call("recovery.chain_page", "recovery" to recovery, "body" to CloudCore.b64(page)).optBoolean("has_more")) break
            }
            val add = CloudCore.call(
                "recovery.add_device", "recovery" to recovery, "name" to deviceName(),
                "platform" to PLATFORM, "now_ms" to CloudCore.nowMs,
            )
            http.send("POST", "/v1/recovery/device", CloudCore.bytes(add, "body"), grant)
            val done = CloudCore.call("recovery.done", "recovery" to recovery)
            if (!done.has("account")) throw CloudCore.Failure("internal", "Koda Cloud couldn't finish the recovery.")
            finished = true
            val account = done.optLong("account")
            // Kept before anything else can fail: the device is in the account now.
            setNameRole(NAME_WAITS)
            handle = account
            resetLists()
            mirror = CloudMirror()
            history = CloudHistory()
            historyChanged = true
            rotationKey?.let { prefs().edit().putBoolean(it, true).apply() }
            _state.update { it.copy(hasAccount = true, isRemoved = false, justRecovered = true, account = account) }
            save()
            refreshInfo()
            try {
                rotateEpoch(account, http, session(origin))
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                // The next sync rotates it.
                KLog.w(log, "Koda Cloud recovery's new epoch waits")
            }
            save()
            refreshInfo()
            syncSoon(200)
        } finally {
            if (!finished) runCatching { CloudCore.call("recovery.close", "recovery" to recovery) }
        }
    }

    fun seenRecoveredDevices() {
        _state.update { it.copy(justRecovered = false) }
    }

    // MARK: Playlists that merge

    private const val OWN_PLAYLISTS = "own_playlists"

    /** The collections the client's playlists merge: `own_playlists`, and `playlists` to convert from. */
    private val LIST_COLLECTIONS = setOf(OWN_PLAYLISTS, "playlists")

    /** The client's playlists (`playlists.*`), open while the server keeps `own_playlists`. */
    private var lists: Long? = null
    private val listsFile: File? get() = folder?.let { File(it, "playlists.json") }
    private val listsFedKey: String? get() = profile?.let { "own_fed_$it" }
    private val listsKnownKey: String? get() = profile?.let { "own_known_$it" }

    /**
     * The client's playlists when playlists sync as `own_playlists` (the
     * server lists it in `GET /v1/status`), opened from `playlists.json` the
     * first time; null with a server that doesn't, which keeps to `playlists`.
     */
    private fun ownPlaylists(): Long? {
        if (handle == null || !serverKeeps(OWN_PLAYLISTS)) return null
        lists?.let { return it }
        val saved = listsFile?.takeIf { it.exists() }?.readText().orEmpty()
        lists = try {
            CloudCore.call("playlists.open", "state" to saved).optLong("playlists")
        } catch (e: Exception) {
            if (saved.isEmpty()) {
                KLog.w(log, "Koda Cloud's client doesn't merge playlists")
                return null
            }
            // Unreadable: begin again from what the mirror and the account hold.
            KLog.w(log, "Koda Cloud's saved playlists couldn't be read")
            listsFedKey?.let { prefs().edit().remove(it).apply() }
            runCatching { CloudCore.call("playlists.open", "state" to "").optLong("playlists") }.getOrNull()
        }
        return lists
    }

    private fun closeLists() {
        lists?.let { runCatching { CloudCore.call("playlists.close", "playlists" to it) } }
        lists = null
    }

    /** A new account, or none: the merged playlists start again. */
    private fun resetLists() {
        closeLists()
        listsFile?.delete()
        prefs().edit().apply {
            listsFedKey?.let { remove(it) }
            listsKnownKey?.let { remove(it) }
        }.apply()
    }

    /**
     * The first sync with `own_playlists`: the client gets the `playlists`
     * items this device has (its mirror) to convert from, and the newest
     * snapshot of `own_playlists` when this device has none of its ops yet.
     */
    private suspend fun startOwnPlaylists(account: Long, http: CloudHttp, token: String, lists: Long) {
        val key = listsFedKey ?: return
        if (prefs().getBoolean(key, false)) return
        val items = mirror.snapshotItems("playlists")
        if (items.isNotEmpty()) {
            try {
                CloudCore.call(
                    "playlists.apply_snapshot", "playlists" to lists, "collection" to "playlists",
                    "body" to CloudCore.b64(CloudLibrary.snapshot(items)),
                )
            } catch (e: Exception) {
                KLog.w(log, "Koda Cloud's client didn't take the synced playlists")
                return
            }
        }
        restoreSnapshot(account, http, token, OWN_PLAYLISTS)
        prefs().edit().putBoolean(key, true).apply()
        save()
    }

    /** After a full pull: converts `playlists`, then writes this device's edits. Whether it wrote anything. */
    private suspend fun afterPull(account: Long, lists: Long): Boolean {
        var wrote = false
        try {
            val converted = CloudCore.call("playlists.convert", "playlists" to lists, "account" to account, "now_ms" to CloudCore.nowMs)
            if (converted.optInt("ops") > 0) wrote = true
            // A converted playlist has no `offline` of its own yet: this device's mark stays.
            applyLists(lists, CloudCore.strings(converted.optJSONArray("converted")), takeOffline = false)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            KLog.w(log, "Koda Cloud's client couldn't convert playlists")
        }
        if (editLists(account, lists)) wrote = true
        // What this device has now: a playlist missing from here later was deleted here.
        val here = PlaylistRepository(app, profile).userPlaylists.value.mapNotNull { CloudLibrary.canonicalUuid(it.id) }.toSet()
        listsKnownKey?.let { prefs().edit().putStringSet(it, here).apply() }
        save()
        return wrote
    }

    /** Shows the merged playlists [ids] here as the client reads them: changed, added or deleted. */
    private suspend fun applyLists(lists: Long, ids: List<String>, takeOffline: Boolean = true) {
        if (ids.isEmpty()) return
        val repo = PlaylistRepository(app, profile)
        for (id in ids) {
            val existing = repo.userPlaylists.value.find { CloudLibrary.canonicalUuid(it.id) == id }
            val shown = runCatching { CloudCore.call("playlists.get", "playlists" to lists, "id" to id).optJSONObject("playlist") }
                .getOrElse { continue }
            if (shown == null) {
                existing?.let { repo.deletePlaylist(it.id) }
                continue
            }
            val songs = shown.optJSONArray("songs")
            val list = buildList {
                if (songs != null) for (i in 0 until songs.length()) CloudLibrary.songFrom(songs.optJSONObject(i))?.let { add(it) }
            }
            val created = shown.optLong("created_ms").takeIf { it > 0 } ?: existing?.createdAt ?: System.currentTimeMillis()
            val localId = existing?.id ?: id.lowercase()
            repo.applySyncedPlaylist(
                id = localId, name = shown.optString("name"),
                description = shown.optString("summary").takeIf { !shown.isNull("summary") && it.isNotBlank() },
                createdAt = created, songs = list, travels = CloudLibrary::travels,
            )
            // After the playlist is here, so the keeper finds it.
            if (takeOffline) OfflineKeeper.setSynced(OfflineKeeper.ownKey(localId), shown.optBoolean("offline"))
        }
    }

    /**
     * The edits that make the client's playlists read as this device's: each
     * playlist that differs in name, summary or songs, and each one deleted
     * here since the last sync (null), and each one kept offline here, or no
     * longer, since.
     */
    private fun listEdits(lists: Long): List<Pair<String, JSONObject?>> {
        val shown = HashMap<String, JSONObject>()
        val all = runCatching { CloudCore.call("playlists.list", "playlists" to lists).optJSONArray("playlists") }.getOrNull()
            ?: return emptyList()
        for (i in 0 until all.length()) all.optJSONObject(i)?.let { shown[it.optString("id")] = it }
        val out = ArrayList<Pair<String, JSONObject?>>()
        val here = HashSet<String>()
        for (p in PlaylistRepository(app, profile).userPlaylists.value) {
            val id = CloudLibrary.canonicalUuid(p.id) ?: continue
            here += id
            val current = shown[id]
            val draft = draftOf(p, current)
            if (current == null || !sameList(draft, current)) out += id to draft
        }
        val known = listsKnownKey?.let { prefs().getStringSet(it, null) }.orEmpty()
        for (id in shown.keys.sorted()) if (id !in here && id in known) out += id to null
        return out
    }

    /** [p] as a draft for `playlists.edit`, keeping the client's copy of each song that stays. */
    private fun draftOf(p: com.ivor.ivormusic.data.UserPlaylist, current: JSONObject?): JSONObject {
        val theirs = HashMap<String, ArrayDeque<JSONObject>>()
        current?.optJSONArray("songs")?.let { a ->
            for (i in 0 until a.length()) a.optJSONObject(i)?.let { s -> theirs.getOrPut(s.optString("id")) { ArrayDeque() }.addLast(s) }
        }
        val songs = JSONArray()
        for (s in p.songs) if (CloudLibrary.travels(s)) songs.put(theirs[s.id]?.removeFirstOrNull() ?: CloudLibrary.songJson(s))
        val created = current?.takeIf { it.has("created_ms") && !it.isNull("created_ms") }?.optLong("created_ms") ?: p.createdAt
        return JSONObject()
            .put("created_ms", created)
            .put("name", p.name)
            .put("summary", p.description?.takeIf { it.isNotBlank() } ?: JSONObject.NULL)
            .put("offline", OfflineKeeper.isKept(OfflineKeeper.ownKey(p.id)))
            .put("songs", songs)
    }

    private fun sameList(draft: JSONObject, current: JSONObject): Boolean {
        fun summary(o: JSONObject) = if (o.isNull("summary")) "" else o.optString("summary").trim()
        fun ids(o: JSONObject) = o.optJSONArray("songs")?.let { a -> List(a.length()) { a.optJSONObject(it)?.optString("id") } }.orEmpty()
        return draft.optString("name") == current.optString("name") && summary(draft) == summary(current) &&
            ids(draft) == ids(current) && draft.optBoolean("offline") == current.optBoolean("offline")
    }

    private val ownOfflineFedKey: String? get() = profile?.let { "own_offline_fed_$it" }

    /**
     * Once, before this device first writes `offline`: playlists another
     * device kept offline are kept offline here, rather than written back as
     * not kept.
     */
    private fun feedOwnOffline(lists: Long) {
        val key = ownOfflineFedKey ?: return
        if (prefs().getBoolean(key, false)) return
        val all = runCatching { CloudCore.call("playlists.list", "playlists" to lists).optJSONArray("playlists") }.getOrNull() ?: return
        val here = PlaylistRepository(app, profile).userPlaylists.value
        for (i in 0 until all.length()) {
            val p = all.optJSONObject(i) ?: continue
            if (!p.optBoolean("offline")) continue
            val local = here.firstOrNull { CloudLibrary.canonicalUuid(it.id) == p.optString("id") } ?: continue
            OfflineKeeper.setSynced(OfflineKeeper.ownKey(local.id), true)
        }
        prefs().edit().putBoolean(key, true).apply()
    }

    /** Writes each of this device's playlist edits through the client, which writes the ops. Whether any were written. */
    private fun editLists(account: Long, lists: Long): Boolean {
        feedOwnOffline(lists)
        var wrote = false
        for ((id, draft) in listEdits(lists)) {
            try {
                val edited = CloudCore.call(
                    "playlists.edit", "playlists" to lists, "account" to account, "id" to id,
                    "playlist" to (draft ?: JSONObject.NULL), "now_ms" to CloudCore.nowMs,
                )
                if (edited.optInt("ops") > 0) wrote = true
            } catch (e: Exception) {
                KLog.w(log, "Koda Cloud refused a playlist edit")
            }
        }
        return wrote
    }

    // MARK: The profile's name

    /** This device writes the profile's name (it made the account, or has taken the account's). */
    private const val NAME_WRITES = "writes"

    /** This device joined the account and writes no name until it has applied the account's. */
    private const val NAME_WAITS = "waits"

    private val nameRoleKey: String? get() = profile?.let { "profile_name_$it" }

    private fun setNameRole(role: String) {
        nameRoleKey?.let { prefs().edit().putString(it, role).apply() }
    }

    /**
     * Whether this device writes the profile's name (collections.md, `profile`).
     * An account from before the collection has no role kept: the device that
     * made it, the first in its chain, writes it and the others wait.
     */
    private fun nameRole(): String? {
        val key = nameRoleKey ?: return null
        prefs().getString(key, null)?.let { return it }
        val devices = _state.value.devices.filter { it.addedMs != null }
        if (devices.isEmpty()) return null
        val role = if (devices.minBy { it.addedMs!! }.isThisDevice) NAME_WRITES else NAME_WAITS
        setNameRole(role)
        return role
    }

    /** The `name` item for [name]: cut to 64 bytes, or null when nothing is left. */
    private fun profileNameItem(name: String): String? {
        val cut = clipped(name.trim())
        if (cut.isEmpty()) return null
        return JSONObject().put("name", cut).toString()
    }

    /** The `name` item this device would write now, or null when it writes none or has nothing new. */
    private fun profileNameChange(): String? {
        if (handle == null || nameRole() != NAME_WRITES) return null
        val id = profile ?: return null
        val item = profileNameItem(ProfileManager(app).get(id)?.name.orEmpty()) ?: return null
        return item.takeIf { mirror.values("profile")["name"] != it }
    }

    private fun writeProfileName(account: Long) {
        val item = profileNameChange() ?: return
        val version = write(account, "profile", "name", item) ?: return
        mirror.set("profile", "name", version, item)
    }

    /** The account's profile name becomes this profile's, and from then this device keeps it current. */
    private fun applyProfile(items: List<CloudLibrary.Item>) {
        for (item in items) {
            val known = mirror.version("profile", item.key)
            if (known != null && known >= item.version) continue
            mirror.set("profile", item.key, item.version, item.value)
            if (item.key != "name") continue
            val o = item.value?.let { runCatching { JSONObject(it) }.getOrNull() } ?: continue
            val name = o.opt("name") as? String ?: continue
            // A name outside 1 to 64 bytes is left alone.
            if (name.toByteArray(Charsets.UTF_8).size !in 1..64 || name.isBlank()) continue
            val id = profile ?: continue
            ProfileManager(app).updateIdentity(id, name = name)
            setNameRole(NAME_WRITES)
            // Kept as this device would write it, so it isn't written back.
            profileNameItem(name)?.let { mirror.set("profile", "name", item.version, it) }
        }
    }

    // MARK: Old devices

    /** A device the server hasn't seen sign in for this long is offered for removal. */
    const val STALE_AFTER_MS = 90L * 24 * 60 * 60 * 1000

    /**
     * When the server last saw [device] sign in: from the plan's `devices_seen`,
     * 0 when it never has, null when the server didn't say (an older server, or
     * no plan read yet).
     */
    fun lastSeen(state: State, device: Device): Long? = state.plan?.devicesSeen?.get(device.id)

    /**
     * The account's other devices not seen for [STALE_AFTER_MS] (one never seen
     * counts from when it was added), less any the person said to keep since.
     */
    fun staleDevices(state: State, nowMs: Long = System.currentTimeMillis()): List<Device> {
        if (!started) return emptyList()
        return state.devices.filter { device ->
            if (!device.isActive || device.isThisDevice) return@filter false
            val seen = lastSeen(state, device) ?: return@filter false
            val since = if (seen > 0) seen else device.addedMs ?: return@filter false
            nowMs - since > STALE_AFTER_MS && prefs().getLong("stale_kept_${device.id}", -1L) != since
        }
    }

    /** "Not now" on an old device: not offered again until it is seen and then goes quiet again. */
    fun keepStaleDevice(state: State, device: Device) {
        val seen = lastSeen(state, device) ?: return
        val since = if (seen > 0) seen else device.addedMs ?: return
        prefs().edit().putLong("stale_kept_${device.id}", since).apply()
    }

    /** New recovery words; the old ones stop working once the server has the new bundle. Shown once. */
    suspend fun replaceRecoveryWords(): String = changingChain {
        val account = handle ?: throw CloudCore.Failure("malformed", "No account")
        val origin = origin ?: throw CloudCore.Failure("malformed", "No account")
        val token = session(origin)
        fetchChain(account, origin, token)
        val replaced = CloudCore.call("account.replace_recovery", "account" to account)
        val words = replaced.optString("words").takeIf { it.isNotEmpty() }
            ?: throw CloudCore.Failure("internal", "Koda Cloud couldn't make new words.")
        CloudHttp(origin).send("PUT", "/v1/recovery/bundle", CloudCore.bytes(replaced, "body"), token)
        CloudCore.call("account.recovery_replaced", "account" to account)
        save()
        words
    }

    /** Deletes the account from the server, for every device, then leaves it here. Libraries stay. */
    suspend fun deleteAccount() {
        changingChain {
            val account = handle ?: throw CloudCore.Failure("malformed", "No account")
            val origin = origin ?: throw CloudCore.Failure("malformed", "No account")
            val token = session(origin)
            val http = CloudHttp(origin)
            val challenge = http.send("POST", "/v1/account/delete-challenge", token = token)
            val request = CloudCore.call("account.delete", "account" to account, "challenge" to CloudCore.b64(challenge))
            http.send("DELETE", "/v1/account", CloudCore.bytes(request, "body"), token)
        }
        leave()
    }

    // MARK: Pairing's side

    /** Runs [body] on the service's own thread, for pairing. */
    internal suspend fun <T> onService(body: suspend () -> T): T = withContext(confined) { body() }

    internal fun adoptPaired(account: Long) {
        // Joining an account takes its profile's name rather than giving it one.
        setNameRole(NAME_WAITS)
        adopt(account)
    }

    internal fun saveNow() = save()

    internal fun syncSoonFromPairing() = syncSoon(1_000)

    // MARK: The live connection's side (CloudLive)

    /** Whether the live connection may run now: an account, and not held by Local Only mode. */
    internal fun liveAllowed(): Boolean =
        started && _state.value.let { it.isAvailable && it.hasAccount && !it.isRemoved } && !ThemePreferences.isLocalOnly(app)

    /** A session token for the live connection's hello, signing in when the last is near its end. */
    internal suspend fun liveSession(origin: String): String = withContext(confined) { session(origin) }

    /** A new session in place of [stale], which the server refused; the one already made since, if there is one. */
    internal suspend fun freshSession(origin: String, stale: String): String = withContext(confined) {
        if (token?.first == stale) token = null
        session(origin)
    }

    /**
     * The profile whose [account] is open and the file its friends live in;
     * null when it closed meanwhile.
     */
    internal suspend fun friendsStore(account: Long): Pair<String, File>? = withContext(confined) {
        val owner = profile?.takeIf { handle == account } ?: return@withContext null
        friendsFile?.let { owner to it }
    }

    /** The friends loop may have written ops of its own: sync them soon. */
    internal fun pushSoonIfPending() {
        scope.launch {
            val account = handle ?: return@launch
            val pending = runCatching { CloudCore.call("account.info", "account" to account).optInt("pending") }.getOrDefault(0)
            if (pending > 0 && !_state.value.isSyncing) syncSoon(1_000)
        }
    }

    /** The server ended the session early (the live connection's `bye`): sign in afresh next time. */
    internal fun dropSession() {
        scope.launch { token = null }
    }

    /** Another device pushed, or the chain moved: sync after [delayMs]. */
    internal fun syncSoonFromLive(delayMs: Long) {
        scope.launch { syncSoon(delayMs) }
    }

    /**
     * Writes the client's state file alone: what the live connection changes
     * (the counters of the messages it sent and carried out), with no Keystore
     * write. [now] waits for it, for a command that is about to be carried out.
     */
    internal suspend fun saveLiveState(now: Boolean) {
        val write = {
            val account = handle
            val file = stateFile
            if (account != null && file != null) {
                runCatching { CloudCore.call("account.files", "account" to account) }.getOrNull()
                    ?.takeIf { it.has("state") }?.optString("state")
                    ?.let { folder?.mkdirs(); writeAtomically(file, it) }
            }
        }
        if (now) withContext(confined) { write() } else scope.launch { write() }
    }

    fun refreshInfo() {
        val account = handle ?: return
        val info = runCatching { CloudCore.call("account.info", "account" to account) }.getOrNull() ?: return
        val host = runCatching { URI(info.optString("origin")).host }.getOrNull().orEmpty()
        val list = info.optJSONArray("devices")
        val devices = buildList {
            if (list != null) for (i in 0 until list.length()) {
                val d = list.optJSONObject(i) ?: continue
                val id = d.optString("device_id").takeIf { it.isNotEmpty() } ?: continue
                add(
                    Device(
                        id = id,
                        name = d.optString("name").takeIf { d.has("name") && !d.isNull("name") && it.isNotEmpty() },
                        platform = d.optString("platform").takeIf { d.has("platform") && !d.isNull("platform") && it.isNotEmpty() },
                        addedMs = d.optLong("added_ms").takeIf { it > 0 },
                        isActive = d.optBoolean("active"),
                        isThisDevice = d.optBoolean("this_device"),
                    )
                )
            }
        }
        _state.update { it.copy(server = host, pendingCount = info.optInt("pending"), devices = devices) }
    }
}
