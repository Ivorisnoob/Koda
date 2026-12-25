package com.ivor.ivormusic.cloud

import org.json.JSONArray
import org.json.JSONObject

/**
 * What the client's `friends.state` answers (koda-cloud `client/README.md`,
 * "The state"), as the screens draw it. Read tolerantly: a field a later
 * version adds is ignored, a missing one takes its default, and an entry
 * without its id is dropped rather than shown broken.
 */
data class FriendsState(
    /** False until the first loop has ended: draw a loading state, not an empty one. */
    val ready: Boolean = false,
    val me: Me = Me(),
    val friends: List<Friend> = emptyList(),
    val incoming: List<Incoming> = emptyList(),
    val outgoing: List<Outgoing> = emptyList(),
    val blocked: List<Blocked> = emptyList(),
    val invites: List<Invite> = emptyList(),
    val received: List<Received> = emptyList(),
    val roomInvites: List<RoomInvite> = emptyList(),
    val room: Room? = null,
    val playlistInvites: List<PlaylistInvite> = emptyList(),
    val playlists: List<SharedPlaylist> = emptyList(),
    val blendInvites: List<BlendInvite> = emptyList(),
    val blends: List<Blend> = emptyList(),
    /** The actions still on their way to the server, by name. */
    val busy: Set<String> = emptySet(),
) {
    /** This account's own card. */
    data class Me(
        val accountId: String = "",
        val username: String? = null,
        val name: String = "",
        val bio: String = "",
        val favourite: CloudLive.SendItem? = null,
        /** A square JPEG, as base64. */
        val picture: String? = null,
        /** Hidden from every friend, whatever each one's own switch says. */
        val hidden: Boolean = false,
        /** Someone gets this account's activity now. */
        val sharing: Boolean = false,
    )

    data class Friend(
        val accountId: String,
        val name: String,
        val username: String?,
        val bio: String,
        val favourite: CloudLive.SendItem?,
        val picture: String?,
        val sinceMs: Long,
        /** Added by a link, which proves who it is; by @name it does not until codes are compared. */
        val byInvite: Boolean,
        val isVerified: Boolean,
        /** Their devices changed in a way they must not: nothing is sent to them. */
        val isForked: Boolean,
        /** This account shows them what it plays. */
        val sharing: Boolean,
        /** They show this account what they play. */
        val sharesWithMe: Boolean,
        val activity: Activity?,
    ) {
        /** What they are playing at this moment, when they share it. */
        val now: Now? get() = activity?.now?.takeIf { activity.isLive && it.item != null }

        /** Known by a link or by a compared safety code. */
        val isKnown: Boolean get() = isVerified || byInvite
    }

    data class Activity(val now: Now?, val isLive: Boolean, val atMs: Long, val recent: List<Play>)

    data class Play(val item: CloudLive.SendItem, val playedMs: Long)

    /** A friend's presence: a song or video, and where they are in it on the server's clock. */
    data class Now(
        val item: CloudLive.SendItem?,
        val isVideo: Boolean,
        val positionMs: Long,
        val atServerMs: Long,
        val isPlaying: Boolean,
        val ratePermille: Int,
    ) {
        fun positionAt(serverNowMs: Long): Long = runForward(positionMs, atServerMs, isPlaying, ratePermille, item?.durationMs ?: 0, serverNowMs)
    }

    data class Incoming(
        val requestId: String,
        val username: String?,
        val name: String,
        val picture: String?,
        val note: String,
        val createdMs: Long,
        /** False while the client can't open it yet: it can still be declined. */
        val isReadable: Boolean,
    )

    data class Outgoing(val requestId: String, val username: String?, val createdMs: Long, val isSending: Boolean)

    data class Blocked(val accountId: String, val name: String)

    /** An invite link of this account's; [link] is null until this device has it. */
    data class Invite(val inviteId: String, val link: String?, val expiresMs: Long, val usesLeft: Int)

    data class Received(
        val letterId: String,
        val from: String,
        /** Who sent it, kept when they are no longer a friend. */
        val name: String,
        val item: CloudLive.SendItem,
        val note: String,
        val sentMs: Long,
        val isSeen: Boolean,
    )

    data class RoomInvite(val room: String, val from: String, val title: String, val item: CloudLive.SendItem?, val sentMs: Long)

    data class Room(
        val room: String,
        val title: String,
        /** False until the host let this device in. */
        val isJoined: Boolean,
        val host: String,
        val isHosting: Boolean,
        val openControl: Boolean,
        val members: List<Member>,
        val invited: List<String>,
        val state: Playing?,
        val chat: List<Message>,
        val canControl: Boolean,
    ) {
        val isVideo: Boolean get() = state?.current?.item?.kind == "video"
        fun member(accountId: String?): Member? = members.firstOrNull { it.accountId == accountId }
        val hostName: String get() = member(host)?.name.orEmpty()
    }

    data class Member(val accountId: String, val name: String, val picture: String?, val isMe: Boolean)

    data class Message(val from: String, val text: String, val atMs: Long)

    /** What the room is playing: the host's own player, as it last said. */
    data class Playing(
        val version: Long,
        val current: Entry?,
        val positionMs: Long,
        val atServerMs: Long,
        val isPlaying: Boolean,
        val ratePermille: Int,
        /** What comes next. */
        val queue: List<Entry>,
    ) {
        fun positionAt(serverNowMs: Long): Long =
            runForward(positionMs, atServerMs, isPlaying, ratePermille, current?.item?.durationMs ?: 0, serverNowMs)
    }

    /** One entry of a room's queue. */
    data class Entry(val occurrenceId: String, val item: CloudLive.SendItem, val addedBy: String?)

    data class PlaylistInvite(val playlist: String, val from: String, val name: String, val songs: Int, val sentMs: Long)

    data class SharedPlaylist(
        val playlist: String,
        val name: String,
        val summary: String,
        val owner: String,
        val isMine: Boolean,
        val members: List<String>,
        val invited: List<String>,
        /** Every member's name by account id, friends or not. */
        val names: Map<String, String>,
        val songs: Int,
        val changedMs: Long,
    )

    data class BlendInvite(val blend: String, val from: String, val sentMs: Long)

    data class Blend(
        val blend: String,
        val with: String,
        val isReady: Boolean,
        val week: Long,
        val songs: List<BlendSong>,
        val matchPercent: Int,
        val needsSample: Boolean,
    )

    enum class Whose { BOTH, ME, THEM }

    data class BlendSong(val item: CloudLive.SendItem, val whose: Whose)

    fun friend(accountId: String?): Friend? = friends.firstOrNull { it.accountId == accountId }

    /** The friends playing something now, the ones heard from last first. */
    val listeningNow: List<Friend>
        get() = friends.filter { it.now?.isPlaying == true }.sortedByDescending { it.activity?.atMs ?: 0 }

    val unseen: List<Received> get() = received.filter { !it.isSeen }

    /** Everything that waits for an answer or a look: the number on the badge. */
    val waiting: Int
        get() = incoming.size + unseen.size + roomInvites.size + playlistInvites.size + blendInvites.size

    companion object {
        fun from(o: JSONObject): FriendsState = FriendsState(
            ready = o.optBoolean("ready"),
            me = o.optJSONObject("me").let { m ->
                Me(
                    accountId = m.text("account_id").orEmpty(),
                    username = m.text("username"),
                    name = m.text("name").orEmpty(),
                    bio = m.text("bio").orEmpty(),
                    favourite = CloudLive.SendItem.from(m?.optJSONObject("favourite")),
                    picture = m.text("picture"),
                    hidden = m?.optBoolean("hidden") == true,
                    sharing = m?.optBoolean("sharing") == true,
                )
            },
            friends = o.listOnce("friends", { it.accountId }) { f ->
                Friend(
                    accountId = f.text("account_id") ?: return@listOnce null,
                    name = f.text("name") ?: f.text("username").orEmpty(),
                    username = f.text("username"),
                    bio = f.text("bio").orEmpty(),
                    favourite = CloudLive.SendItem.from(f.optJSONObject("favourite")),
                    picture = f.text("picture"),
                    sinceMs = f.optLong("since_ms"),
                    byInvite = f.optString("by") == "invite",
                    isVerified = f.optBoolean("verified"),
                    isForked = f.text("warning") == "forked",
                    sharing = f.optBoolean("sharing"),
                    sharesWithMe = f.optBoolean("shares_with_me"),
                    activity = activity(f.optJSONObject("activity")),
                )
            },
            incoming = o.listOnce("incoming", { it.requestId }) { r ->
                Incoming(
                    requestId = r.text("request_id") ?: return@listOnce null,
                    username = r.text("username"),
                    name = r.text("name") ?: r.text("username").orEmpty(),
                    picture = r.text("picture"),
                    note = r.text("note").orEmpty(),
                    createdMs = r.optLong("created_ms"),
                    isReadable = r.optBoolean("readable", true),
                )
            },
            outgoing = o.listOnce("outgoing", { it.requestId }) { r ->
                Outgoing(r.text("request_id") ?: return@listOnce null, r.text("username"), r.optLong("created_ms"), r.optBoolean("sending"))
            },
            blocked = o.listOnce("blocked", { it.accountId }) { b -> Blocked(b.text("account_id") ?: return@listOnce null, b.text("name").orEmpty()) },
            invites = o.listOnce("invites", { it.inviteId }) { i ->
                Invite(
                    i.text("invite_id") ?: return@listOnce null, i.text("link"),
                    i.optLong("expires_ms"), i.optInt("uses_left", 1),
                )
            },
            received = o.listOnce("received", { it.letterId }) { r ->
                Received(
                    letterId = r.text("letter_id") ?: return@listOnce null,
                    from = r.text("from").orEmpty(),
                    name = r.text("name").orEmpty(),
                    item = CloudLive.SendItem.from(r.optJSONObject("item")) ?: return@listOnce null,
                    note = r.text("note").orEmpty(),
                    sentMs = r.optLong("sent_ms"),
                    isSeen = r.optBoolean("seen"),
                )
            },
            roomInvites = o.listOnce("room_invites", { it.room }) { r ->
                RoomInvite(
                    r.text("room") ?: return@listOnce null, r.text("from").orEmpty(), r.text("title").orEmpty(),
                    CloudLive.SendItem.from(r.optJSONObject("item")), r.optLong("sent_ms"),
                )
            },
            room = o.optJSONObject("room")?.let(::room),
            playlistInvites = o.listOnce("playlist_invites", { it.playlist }) { p ->
                PlaylistInvite(
                    p.text("playlist") ?: return@listOnce null, p.text("from").orEmpty(), p.text("name").orEmpty(),
                    p.optInt("songs"), p.optLong("sent_ms"),
                )
            },
            playlists = o.listOnce("playlists", { it.playlist }) { p ->
                SharedPlaylist(
                    playlist = p.text("playlist") ?: return@listOnce null,
                    name = p.text("name").orEmpty(),
                    summary = p.text("summary").orEmpty(),
                    owner = p.text("owner").orEmpty(),
                    isMine = p.optBoolean("mine"),
                    members = p.strings("members"),
                    invited = p.strings("invited"),
                    names = p.optJSONObject("names")?.let { n ->
                        n.keys().asSequence().mapNotNull { id -> n.text(id)?.let { id to it } }.toMap()
                    }.orEmpty(),
                    songs = p.optInt("songs"),
                    changedMs = p.optLong("changed_ms"),
                )
            },
            blendInvites = o.listOnce("blend_invites", { it.blend }) { b ->
                BlendInvite(b.text("blend") ?: return@listOnce null, b.text("from").orEmpty(), b.optLong("sent_ms"))
            },
            blends = o.listOnce("blends", { it.blend }) { b ->
                Blend(
                    blend = b.text("blend") ?: return@listOnce null,
                    with = b.text("with").orEmpty(),
                    isReady = b.optString("status") == "ready",
                    week = b.optLong("week"),
                    songs = b.list("songs") { s ->
                        BlendSong(
                            CloudLive.SendItem.from(s.optJSONObject("item")) ?: return@list null,
                            when (s.optString("from")) {
                                "me" -> Whose.ME
                                "them" -> Whose.THEM
                                else -> Whose.BOTH
                            },
                        )
                    },
                    matchPercent = b.optInt("match_percent").coerceIn(0, 100),
                    needsSample = b.optBoolean("needs_sample"),
                )
            },
            busy = o.strings("busy").toSet(),
        )

        private fun activity(o: JSONObject?): Activity? = o?.let {
            Activity(
                now = o.optJSONObject("now")?.let(::now),
                isLive = o.optBoolean("live"),
                atMs = o.optLong("at_ms"),
                recent = o.list("recent") { r ->
                    Play(CloudLive.SendItem.from(r.optJSONObject("item")) ?: return@list null, r.optLong("played_ms"))
                },
            )
        }

        private fun now(o: JSONObject): Now = Now(
            item = CloudLive.SendItem.from(o.optJSONObject("item")),
            isVideo = o.optString("mode") == "video",
            positionMs = o.optLong("position_ms"),
            atServerMs = o.optLong("at_server_ms"),
            isPlaying = o.optBoolean("playing") && o.optString("mode") != "idle",
            ratePermille = o.optInt("rate_permille", 1000),
        )

        private fun room(o: JSONObject): Room? {
            return Room(
                room = o.text("room") ?: return null,
                title = o.text("title").orEmpty(),
                isJoined = o.optBoolean("joined", true),
                host = o.text("host").orEmpty(),
                isHosting = o.optBoolean("hosting"),
                openControl = o.optBoolean("open_control"),
                members = o.listOnce("members", { it.accountId }) { m ->
                    Member(m.text("account_id") ?: return@listOnce null, m.text("name").orEmpty(), m.text("picture"), m.optBoolean("me"))
                },
                invited = o.strings("invited"),
                state = o.optJSONObject("state")?.let { s ->
                    Playing(
                        version = s.optLong("version"),
                        current = s.optJSONObject("current")?.let(::entry),
                        positionMs = s.optLong("position_ms"),
                        atServerMs = s.optLong("at_server_ms"),
                        isPlaying = s.optBoolean("playing"),
                        ratePermille = s.optInt("rate_permille", 1000),
                        queue = s.list("queue", ::entry),
                    )
                },
                chat = o.list("chat") { c -> Message(c.text("from").orEmpty(), c.text("text") ?: return@list null, c.optLong("at_ms")) },
                canControl = o.optBoolean("can_control"),
            )
        }

        private fun entry(o: JSONObject): Entry? = Entry(
            occurrenceId = o.text("occurrence_id") ?: return null,
            item = CloudLive.SendItem.from(o.optJSONObject("item")) ?: return null,
            addedBy = o.text("added_by"),
        )

        /** A position said at [atMs], where it is at [nowMs]: run on while playing, held inside the item. */
        internal fun runForward(positionMs: Long, atMs: Long, playing: Boolean, ratePermille: Int, durationMs: Long, nowMs: Long): Long {
            val elapsed = if (playing) (nowMs - atMs).coerceAtLeast(0) * ratePermille.coerceAtLeast(0) / 1000 else 0L
            val position = (positionMs + elapsed).coerceAtLeast(0)
            return if (durationMs > 0) position.coerceAtMost(durationMs) else position
        }

        private fun JSONObject?.text(key: String): String? =
            if (this == null || isNull(key)) null else optString(key).takeIf { it.isNotEmpty() }

        private fun JSONObject.strings(key: String): List<String> {
            val array = optJSONArray(key) ?: return emptyList()
            return (0 until array.length()).mapNotNull { array.optString(it).takeIf(String::isNotEmpty) }.distinct()
        }

        /** [list] of things that each have an [id]: one said twice counts once, for the lists that key their rows by it. */
        private inline fun <T : Any> JSONObject.listOnce(key: String, crossinline id: (T) -> String, read: (JSONObject) -> T?): List<T> =
            list(key, read).distinctBy { id(it) }

        private inline fun <T : Any> JSONObject.list(key: String, read: (JSONObject) -> T?): List<T> {
            val array: JSONArray = optJSONArray(key) ?: return emptyList()
            val out = ArrayList<T>(array.length())
            for (i in 0 until array.length()) array.optJSONObject(i)?.let { read(it) }?.let(out::add)
            return out
        }
    }
}

/** A shared playlist opened: its songs, each with who added it (`playlist_get`). */
data class SharedPlaylistPage(val name: String, val summary: String, val songs: List<SharedSong>)

/** One song of a shared playlist: [json] as it travels, so an edit gives back every field it had. */
data class SharedSong(val song: com.ivor.ivormusic.data.Song, val addedBy: String?, val json: JSONObject)

/** Something the client says happened (koda-cloud `client/README.md`, "Events"). */
data class FriendEvent(val type: String, val fields: JSONObject) {
    fun text(key: String): String? = if (fields.isNull(key)) null else fields.optString(key).takeIf { it.isNotEmpty() }
    val item: CloudLive.SendItem? get() = CloudLive.SendItem.from(fields.optJSONObject("item"))
}
