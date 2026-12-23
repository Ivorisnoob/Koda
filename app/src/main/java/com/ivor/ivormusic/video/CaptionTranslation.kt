package com.ivor.ivormusic.video

import com.ivor.ivormusic.data.CaptionTrack
import com.ivor.ivormusic.data.CaptionTranslationPlan
import com.ivor.ivormusic.data.VttCue
import com.ivor.ivormusic.data.YouTubeRateLimit
import com.ivor.ivormusic.data.YouTubeRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withContext

/** What the Auto-translate row says beside its language. */
enum class CaptionTranslationState { IDLE, WORKING, FAILED }

/** YouTube would not translate the captions. */
class CaptionTranslationException : Exception("YouTube did not translate the captions")

/**
 * Translated cues for one track, kept a little ahead of playback.
 *
 * YouTube's own translation of the track is used whole when it gives one.
 * Otherwise the flow emits again each time another passage is ready, and only
 * asks for the ones the viewer is about to reach (see [CaptionTranslationPlan]).
 */
class CaptionTranslation(private val repository: YouTubeRepository) {

    /**
     * Cues of [track] in [language], more of them with each emission. Ends when
     * the track is done and throws [CaptionTranslationException] when YouTube
     * won't. [positionMs] is read on the collector's thread, which has to be
     * the player's.
     */
    fun cues(track: CaptionTrack, language: String, positionMs: () -> Long): Flow<List<VttCue>> = flow {
        repository.getTranslatedCaptionCues(track, language)?.let {
            emit(it)
            return@flow
        }
        val original = repository.getOriginalCaptionCues(track)
        val plan = withContext(Dispatchers.Default) { CaptionTranslationPlan(original) }
        if (plan.isEmpty) throw CaptionTranslationException()
        var failures = 0
        var started = false
        while (!plan.isComplete) {
            val passage = plan.nextPassage(positionMs(), LOOK_AHEAD_MS)
            if (passage == null) {
                // Nothing is said for the next minute: that is an answer too,
                // not something still being worked on.
                if (!started) emit(plan.cues)
                started = true
                delay(POSITION_POLL_MS)
                continue
            }
            val translation = repository.translateCaptionText(plan.textOf(passage), language)
            if (translation == null) {
                failures++
                // One passage YouTube refuses is not the end of the video. If
                // the one after it goes through, the first stays as it was said.
                val after = plan.passageAfter(passage)
                    ?.takeIf { started && failures >= MAX_FAILURES && !YouTubeRateLimit.isHeld() }
                val next = after?.let { repository.translateCaptionText(plan.textOf(it), language) }
                if (after != null && next != null) {
                    plan.keepOriginal(passage)
                    plan.fill(after, next, language)
                    failures = 0
                    emit(plan.cues)
                    continue
                }
                // A dropped connection is not the end of it while the words
                // being said are still covered; only running dry is.
                val runDry = !started || plan.nextPassage(positionMs(), 0) != null
                if (failures >= MAX_FAILURES && runDry) throw CaptionTranslationException()
                delay((RETRY_DELAY_MS * failures).coerceAtMost(MAX_RETRY_DELAY_MS))
                continue
            }
            failures = 0
            started = true
            plan.fill(passage, translation, language)
            emit(plan.cues)
        }
    }

    private companion object {
        /** A minute: one passage in hand while the current one is being said. */
        const val LOOK_AHEAD_MS = 60_000L
        const val POSITION_POLL_MS = 500L
        const val MAX_FAILURES = 3
        const val RETRY_DELAY_MS = 1_500L
        const val MAX_RETRY_DELAY_MS = 10_000L
    }
}
