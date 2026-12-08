package com.ivor.ivormusic.service

import android.os.SystemClock
import androidx.media3.common.Player
import com.ivor.ivormusic.data.SongSource
import com.ivor.ivormusic.data.ThemePreferences
import com.ivor.ivormusic.data.YouTubeRepository
import com.ivor.ivormusic.service.core.AccountPlayCounter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * Sends songs that were heard to the signed-in account's YouTube history.
 *
 * It lived in `PlayerViewModel`, which only exists while the app's screen
 * does, as the on-device history once did (see [ListeningRecorder]): music
 * started from a headset, Android Auto or the notification after the app was
 * swiped away never reached YouTube. Here it is sampled with the audible
 * player beside the listening history and the scrobblers, so every route into
 * playback is covered and only time actually heard counts.
 *
 * [sample] runs on the main thread. The report itself (signed `/player`, then
 * the tracking ping) runs on [scope] and checks sign-in and incognito as it
 * goes, as it always has.
 */
internal class AccountPlayReporter(
    private val preferences: ThemePreferences,
    private val scope: CoroutineScope,
    private val youtube: () -> YouTubeRepository,
    private val monotonicMillis: () -> Long = SystemClock::elapsedRealtime,
) {
    private val counter = AccountPlayCounter()

    fun sample(player: Player) {
        val item = player.currentMediaItem
        // A live stream is not a play of a song; a device file has nothing on YouTube to file.
        val occurrence = item
            ?.takeIf { it.mediaId.isNotBlank() && !player.isCurrentMediaItemLive }
            ?.let { it.queueItemId ?: it.mediaId }
        val duration = player.duration.takeIf { it > 0 } ?: item?.mediaMetadata?.durationMs
        // Fresh read: the setting is written from Settings through its own instance.
        val threshold = preferences.getYouTubeSyncThresholdMs()
        if (!counter.sample(occurrence, player.isPlaying, monotonicMillis(), threshold, duration)) return
        val song = item?.toQueueSong() ?: return
        if (song.source == SongSource.LOCAL) return
        scope.launch { youtube().reportPlayback(song.id) }
    }

    /** Repeat-one came round: the same occurrence is a new play from here. */
    fun restart() {
        counter.restart()
    }
}
