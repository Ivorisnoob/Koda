package com.ivor.ivormusic.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * The one place that decides what a tap on a song's heart means.
 *
 * Liking and unliking both write to this device and, for a profile with a
 * YouTube account, to the account. Unliking has to: the heart is filled by
 * either ([LikedSongsRepository.likedSongIds]), so a song left liked on
 * YouTube would fill it again.
 *
 * The device's half is immediate. The account's is remembered with it
 * ([AccountLikes]) and sent in the background, so a tap made offline is sent
 * the next time a heart is tapped or the Library loads. Likes from before this
 * existed stay on the device; only a tap sends one.
 *
 * Koda Cloud writes to [LikedSongsRepository] itself: a like that arrives from
 * another device was that device's to send.
 */
class LikeActions(context: Context) {
    private val appContext = context.applicationContext
    private val likes = LikedSongsRepository(appContext)
    private val youtube by lazy { YouTubeRepository(appContext) }

    /** @return true when the song is now liked. */
    fun toggle(song: Song): Boolean {
        val liked = !likes.isLiked(song.id)
        set(song, liked)
        return liked
    }

    fun set(song: Song, liked: Boolean) {
        val tellYouTube = AccountLikes.knows(song) && likes.changeAccountLike(song.id, liked)
        if (liked) likes.likeSong(song) else likes.unlikeSong(song.id)
        if (tellYouTube) send()
    }

    /** Send the account what it has not been told yet. */
    fun send() {
        scope.launch {
            sending.withLock {
                val profileId = ModeAccounts.musicProfileId(appContext)
                for ((id, liked) in likes.waitingForAccount(profileId)) {
                    if (!canReachYouTube()) return@withLock
                    // Null: that profile has no login to send it with now.
                    val accepted = youtube.rateSong(profileId, id, liked) ?: return@withLock
                    // A connection lost on the way is not YouTube refusing.
                    if (!accepted && !canReachYouTube()) return@withLock
                    likes.accountAnswered(profileId, id, liked, accepted)
                }
            }
        }
    }

    private fun canReachYouTube(): Boolean {
        if (ThemePreferences.isLocalOnly(appContext) || YouTubeRateLimit.isHeld()) return false
        val connectivity = appContext.getSystemService(ConnectivityManager::class.java) ?: return true
        return connectivity.getNetworkCapabilities(connectivity.activeNetwork)
            ?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true
    }

    private companion object {
        // Outlives the screen or service the heart was tapped on. One sender
        // at a time, so a like and the unlike after it arrive in that order.
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        private val sending = Mutex()
    }
}
