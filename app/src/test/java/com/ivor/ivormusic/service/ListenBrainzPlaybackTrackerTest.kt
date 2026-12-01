package com.ivor.ivormusic.service

import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import com.ivor.ivormusic.data.ListenBrainzRepository
import com.ivor.ivormusic.data.ListenBrainzState
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Test
import org.mockito.Mockito.*

class ListenBrainzPlaybackTrackerTest {
    private val repository = mock(ListenBrainzRepository::class.java)
    private val player = mock(Player::class.java)
    private var time = 0L
    private val tracker = ListenBrainzPlaybackTracker(repository, { time }, { 1_700_000_000 + time / 1000 })

    private fun setup(allowed: Boolean = true, artist: String = "Artist", duration: Long = 60_000) {
        `when`(repository.state).thenReturn(MutableStateFlow(ListenBrainzState(enabled = allowed, connected = true, user = "listener")))
        `when`(repository.canScrobble()).thenReturn(allowed)
        `when`(player.currentMediaItem).thenReturn(MediaItem.Builder().setMediaId("dQw4w9WgXcQ")
            .setMediaMetadata(MediaMetadata.Builder().setTitle("Song").setArtist(artist).setAlbumTitle("Album").build()).build())
        `when`(player.duration).thenReturn(duration)
        `when`(player.isPlaying).thenReturn(true)
    }

    private fun ticks(count: Int) { repeat(count) { tracker.sample(player); time += 1000 } }

    @Test fun disabledIntegrationNeverTouchesPlayerOrSendsAnything() {
        setup(allowed = false)
        clearInvocations(player)
        ticks(40)
        verifyNoInteractions(player)
        verify(repository, never()).nowPlaying(anyString(), anyString(), anyString(), anyLong(), anyString(), anyBoolean())
        verify(repository, never()).enqueue(anyString(), anyString(), anyString(), anyLong(), anyString(), anyBoolean(), anyLong())
    }

    @Test fun eligiblePlayIsAnnouncedOnceAndQueuedAtHalfWithItsStartTime() {
        setup()
        ticks(29)
        verify(repository, never()).enqueue(anyString(), anyString(), anyString(), anyLong(), anyString(), anyBoolean(), anyLong())
        ticks(36)
        verify(repository, times(1)).nowPlaying("Artist", "Song", "Album", 60_000, "dQw4w9WgXcQ", true)
        verify(repository, times(1)).enqueue("Artist", "Song", "Album", 60_000, "dQw4w9WgXcQ", true, 1_700_000_000)
    }

    @Test fun longSongCountsAfterFourMinutes() {
        setup(duration = 600_000)
        ticks(240)
        verify(repository, never()).enqueue(anyString(), anyString(), anyString(), anyLong(), anyString(), anyBoolean(), anyLong())
        ticks(2)
        verify(repository, times(1)).enqueue("Artist", "Song", "Album", 600_000, "dQw4w9WgXcQ", true, 1_700_000_000)
    }

    @Test fun missingArtistAndLiveMediaNeverSubmit() {
        setup(artist = "")
        ticks(40)
        setup()
        `when`(player.isCurrentMediaItemLive).thenReturn(true)
        ticks(40)
        verify(repository, never()).enqueue(anyString(), anyString(), anyString(), anyLong(), anyString(), anyBoolean(), anyLong())
        verify(repository, never()).nowPlaying(anyString(), anyString(), anyString(), anyLong(), anyString(), anyBoolean())
    }

    @Test fun repeatStartsASeparateListen() {
        setup()
        ticks(31)
        tracker.reset()
        ticks(31)
        verify(repository).enqueue("Artist", "Song", "Album", 60_000, "dQw4w9WgXcQ", true, 1_700_000_000)
        verify(repository).enqueue("Artist", "Song", "Album", 60_000, "dQw4w9WgXcQ", true, 1_700_000_031)
    }
}
