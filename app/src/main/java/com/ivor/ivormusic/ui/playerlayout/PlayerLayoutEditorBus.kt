package com.ivor.ivormusic.ui.playerlayout

import com.ivor.ivormusic.data.playerlayout.LayoutPreset
import com.ivor.ivormusic.data.playerlayout.PlayerLayout
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** What the layout editor was opened to do. */
sealed interface LayoutEditorRequest {
    /** Whether leaving the editor goes back to the gallery rather than the player. */
    val fromGallery: Boolean get() = false

    /**
     * Change a saved layout in the simple editor. [draft] is unsaved work to
     * pick up again, as Advanced mode hands it back on Cancel.
     */
    data class Edit(
        val layoutId: String,
        override val fromGallery: Boolean = false,
        val draft: PlayerLayout? = null,
    ) : LayoutEditorRequest

    /**
     * Start a new layout from [preset]. [choose] opens the "start from" picker
     * over the editor, with [preset] marked as the one in use.
     */
    data class New(
        val preset: LayoutPreset,
        val choose: Boolean = true,
        override val fromGallery: Boolean = false,
        val draft: PlayerLayout? = null,
    ) : LayoutEditorRequest

    /**
     * The free-placement editor, opened from the simple one on its [draft].
     * [layoutId] is the saved layout it changes, null for a new one; Cancel
     * goes [back] to the simple editor with the draft as it was handed over.
     */
    data class Advanced(
        val layoutId: String?,
        val draft: PlayerLayout,
        val back: LayoutEditorRequest,
        override val fromGallery: Boolean = false,
    ) : LayoutEditorRequest

    /** Every layout as a card to choose, change or add to, opened on [focusId] (the one in use when null). */
    data class Gallery(val focusId: String? = null) : LayoutEditorRequest
}

/**
 * Opens the layout editor, or the gallery of layouts, from wherever the way
 * in is: the player's menu, or a hold on the custom player's background. The editor itself is hosted once, in
 * `MainActivity` above both players, where the player's ViewModel is.
 *
 * A transient UI bus like `VisualizerBus`, not repository state: it holds only
 * whether the editor is open and on what.
 */
object PlayerLayoutEditorBus {
    private val _request = MutableStateFlow<LayoutEditorRequest?>(null)
    val request: StateFlow<LayoutEditorRequest?> = _request.asStateFlow()

    fun open(request: LayoutEditorRequest) {
        _request.value = request
    }

    fun close() {
        _request.value = null
    }
}
