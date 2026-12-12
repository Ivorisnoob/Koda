package com.ivor.ivormusic.service

import com.ivor.ivormusic.data.Song
import kotlinx.coroutines.flow.MutableStateFlow

/** Only the audible overlap. Preparation, manual crossfades and fallback are silent here. */
internal class LiveMix(val fromId: String, val target: Song, val style: TransitionStyle) {
    val repeating = fromId == target.id

    // Separate so a gain step invalidates drawing alone.
    val progress = MutableStateFlow(0f)
    val beatPhase = MutableStateFlow(1f)
}

internal val liveAutoMix = MutableStateFlow<LiveMix?>(null)
