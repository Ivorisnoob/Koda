package com.ivor.ivormusic.cloud

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Whether new friends see what this account plays. The switch starts on (Harsh, December 2026),
 * and Koda never acts on that unseen: until it has been on screen once ([shown]) nobody is shown
 * anything they weren't given by hand. Every place that makes friends has it in view.
 *
 * Koda Cloud itself keeps sharing off for each friend until a device turns it on, so this device
 * does, for the friends that were made from it ([SharingWatch]). Friends from before keep what they have.
 *
 * Kept by account and only on this device: a backup carries no account, so there is nothing to restore.
 */
object FriendsSharing {
    /** [on] is what the switch says; [isDecided] is false until it was seen. */
    data class Choice(val on: Boolean = true, val isDecided: Boolean = false)

    private val _choice = MutableStateFlow(Choice())
    val choice: StateFlow<Choice> = _choice.asStateFlow()

    private lateinit var prefs: SharedPreferences
    private var account = ""
    private var watch = SharingWatch()

    internal fun start(context: Context) {
        prefs = context.getSharedPreferences("friends_sharing", Context.MODE_PRIVATE)
    }

    /** The switch was tapped. */
    fun choose(on: Boolean) = save(on)

    /** The switch has been on screen, as it stands. */
    fun shown() {
        if (!_choice.value.isDecided) save(_choice.value.on)
    }

    @Synchronized
    private fun save(on: Boolean) {
        if (account.isEmpty()) return
        prefs.edit().putBoolean("new_$account", on).apply()
        _choice.value = Choice(on, isDecided = true)
    }

    /** The friends as they now are. Read before the events that came with them. */
    @Synchronized
    internal fun published(friends: FriendsState) {
        val now = friends.me.accountId
        if (now.isEmpty()) return
        if (now != account) {
            account = now
            watch = SharingWatch(prefs.getStringSet("asked_$now", null).orEmpty())
            val key = "new_$now"
            _choice.value = if (prefs.contains(key)) Choice(prefs.getBoolean(key, true), isDecided = true) else Choice()
        }
        watch.invites(friends.invites, System.currentTimeMillis())
    }

    @Synchronized
    internal fun closed() {
        account = ""
        _choice.value = Choice()
    }

    /** [username] is being asked from here, or with [stands] false it came to nothing. */
    @Synchronized
    fun asked(username: String, stands: Boolean = true) {
        val now = _choice.value
        watch.asked(username, stands && now.isDecided && now.on)
        saveAsked()
    }

    /** Someone's link is being used here, with [share] answered beside it. */
    @Synchronized
    fun usingLink(share: Boolean) = watch.usingLink(share)

    /** The link of the last [usingLink] brought nobody. */
    @Synchronized
    fun linkFailed() = watch.linkFailed()

    @Synchronized
    internal fun withdrew(inviteId: String) = watch.withdrew(inviteId)

    /** Whether [friend], who was just added, is to be shown what is played. */
    @Synchronized
    internal fun shares(friend: FriendsState.Friend): Boolean {
        val now = _choice.value
        return watch.added(friend, now.isDecided && now.on).also { saveAsked() }
    }

    private fun saveAsked() {
        if (account.isNotEmpty()) prefs.edit().putStringSet("asked_$account", watch.waiting.toSet()).apply()
    }
}

/**
 * Tells the friends made from this device from those another device of the account made, who come
 * with the same event. What was answered over there has to stand, a no above all.
 */
internal class SharingWatch(asked: Set<String> = emptySet()) {
    /** The @names asked while the switch was on. */
    val waiting: MutableSet<String> = asked.toMutableSet()

    private var links: Map<String, FriendsState.Invite> = emptyMap()

    /** Uses of this account's own links that no new friend has been matched to yet. */
    private var used = 0

    /** The answers given beside someone else's link, oldest first. */
    private val answers = ArrayDeque<Boolean>()

    /** A link with one use fewer, or whose last one is gone, has brought someone. */
    fun invites(now: List<FriendsState.Invite>, nowMs: Long) {
        val next = now.associateBy { it.inviteId }
        for ((id, before) in links) {
            val after = next[id]
            if (after != null) used += (before.usesLeft - after.usesLeft).coerceAtLeast(0)
            else if (before.usesLeft == 1 && before.expiresMs > nowMs) used++
        }
        links = next
    }

    fun withdrew(inviteId: String) {
        links = links - inviteId
    }

    fun asked(username: String, share: Boolean) {
        if (share) waiting += username.lowercase() else waiting -= username.lowercase()
    }

    fun usingLink(share: Boolean) {
        answers.addLast(share)
    }

    fun linkFailed() {
        answers.removeLastOrNull()
    }

    fun added(friend: FriendsState.Friend, isOn: Boolean): Boolean {
        val wasAsked = friend.username?.lowercase()?.let(waiting::remove) == true
        val share = when {
            // An answer about this very link goes before the switch.
            friend.byInvite && answers.isNotEmpty() -> answers.removeFirst()
            friend.byInvite && used > 0 -> {
                used--
                isOn
            }
            else -> wasAsked && isOn
        }
        return share && !friend.sharing
    }
}
