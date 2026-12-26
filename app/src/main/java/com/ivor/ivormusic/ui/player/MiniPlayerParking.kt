package com.ivor.ivormusic.ui.player

/**
 * Whether the music mini player steps aside for the video one.
 *
 * A mode switch pauses the other player rather than closing it (see
 * `changePlaybackMode` in `MainActivity`), so both mini players used to sit on
 * Home together: in video mode a paused music pill, or its bubble, beside the
 * video bar, which read as clutter. In video mode the video bar is now the
 * only one shown, and the music player stays where it is - queue, position
 * and all - and comes back on the switch to music mode or when the video
 * player closes.
 *
 * Music that means to play (`playWhenReady`, so a song still loading counts)
 * is never hidden: those are the controls for what is coming out of the
 * speaker. Music mode keeps both, as before.
 *
 * It stays away while the video page is open too, though that covers it anyway:
 * parked only once the video was minimised, it came back unseen behind the
 * page, and each minimise showed it leaving again.
 *
 * One rule for both places that need it: `HomeScreen`, which draws the pill
 * and reserves room for it, and `MainActivity`, which stacks the video bar
 * above it. If the two disagreed the video bar would float over a gap.
 */
fun isMusicMiniParked(
    videoMode: Boolean,
    hasVideoPlayer: Boolean,
    musicPlayWhenReady: Boolean,
): Boolean = videoMode && hasVideoPlayer && !musicPlayWhenReady
