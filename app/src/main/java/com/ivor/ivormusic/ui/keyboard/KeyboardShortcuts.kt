package com.ivor.ivormusic.ui.keyboard

import android.content.Context
import android.view.KeyEvent
import android.view.KeyboardShortcutGroup
import android.view.KeyboardShortcutInfo
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.staticCompositionLocalOf
import com.ivor.ivormusic.R

/**
 * One key press, reduced to what a shortcut decision reads: the key and which
 * modifiers were held. [repeat] is true for the presses a held key generates.
 */
data class KeyPress(
    val keyCode: Int,
    val ctrl: Boolean = false,
    val shift: Boolean = false,
    val alt: Boolean = false,
    val meta: Boolean = false,
    val repeat: Boolean = false,
) {
    val plain: Boolean get() = !ctrl && !shift && !alt && !meta
    val ctrlOnly: Boolean get() = ctrl && !shift && !alt && !meta
    val shiftOnly: Boolean get() = shift && !ctrl && !alt && !meta

    companion object {
        fun of(event: KeyEvent) = KeyPress(
            keyCode = event.keyCode,
            ctrl = event.isCtrlPressed,
            shift = event.isShiftPressed,
            alt = event.isAltPressed,
            meta = event.isMetaPressed,
            repeat = event.repeatCount > 0,
        )
    }
}

/** What a shortcut asks for, before anything decides which player it reaches. */
sealed interface Shortcut {
    /** Whether holding the key down repeats it. Toggles must not: a held Space would flicker. */
    val repeats: Boolean get() = false

    data object PlayPause : Shortcut
    data object Next : Shortcut
    data object Previous : Shortcut
    data class Seek(val deltaMs: Long) : Shortcut { override val repeats get() = true }
    data class Volume(val up: Boolean) : Shortcut { override val repeats get() = true }
    data object Search : Shortcut

    // The video page's own keys, YouTube's layout so they are already known.
    data object Fullscreen : Shortcut
    data object Captions : Shortcut
    data object Mute : Shortcut
    data class JumpToPercent(val percent: Int) : Shortcut
}

/**
 * Keys that work anywhere in the app. Modified (Ctrl, Shift) wherever a plain
 * key already means something else: a bare arrow moves keyboard focus, and the
 * video page gives bare arrows to seeking.
 */
fun appShortcutFor(press: KeyPress): Shortcut? = when {
    press.plain && press.keyCode == KeyEvent.KEYCODE_SPACE -> Shortcut.PlayPause
    press.ctrlOnly -> when (press.keyCode) {
        KeyEvent.KEYCODE_DPAD_RIGHT -> Shortcut.Next
        KeyEvent.KEYCODE_DPAD_LEFT -> Shortcut.Previous
        KeyEvent.KEYCODE_DPAD_UP -> Shortcut.Volume(up = true)
        KeyEvent.KEYCODE_DPAD_DOWN -> Shortcut.Volume(up = false)
        KeyEvent.KEYCODE_F -> Shortcut.Search
        else -> null
    }
    press.shiftOnly -> when (press.keyCode) {
        KeyEvent.KEYCODE_DPAD_RIGHT -> Shortcut.Seek(APP_SEEK_MS)
        KeyEvent.KEYCODE_DPAD_LEFT -> Shortcut.Seek(-APP_SEEK_MS)
        else -> null
    }
    else -> null
}

/**
 * Keys that work while the video page is open, on top of [appShortcutFor]:
 * YouTube's, so someone who watches there already knows them. K and Space
 * play or pause, J and L jump ten seconds, the bare arrows five, and a digit
 * jumps to that tenth of the video.
 */
fun videoShortcutFor(press: KeyPress): Shortcut? {
    if (!press.plain) return null
    return when (press.keyCode) {
        KeyEvent.KEYCODE_K -> Shortcut.PlayPause
        KeyEvent.KEYCODE_J -> Shortcut.Seek(-VIDEO_JUMP_MS)
        KeyEvent.KEYCODE_L -> Shortcut.Seek(VIDEO_JUMP_MS)
        KeyEvent.KEYCODE_DPAD_LEFT -> Shortcut.Seek(-VIDEO_ARROW_SEEK_MS)
        KeyEvent.KEYCODE_DPAD_RIGHT -> Shortcut.Seek(VIDEO_ARROW_SEEK_MS)
        KeyEvent.KEYCODE_F -> Shortcut.Fullscreen
        KeyEvent.KEYCODE_C -> Shortcut.Captions
        KeyEvent.KEYCODE_M -> Shortcut.Mute
        in KeyEvent.KEYCODE_0..KeyEvent.KEYCODE_9 ->
            Shortcut.JumpToPercent((press.keyCode - KeyEvent.KEYCODE_0) * 10)
        in KeyEvent.KEYCODE_NUMPAD_0..KeyEvent.KEYCODE_NUMPAD_9 ->
            Shortcut.JumpToPercent((press.keyCode - KeyEvent.KEYCODE_NUMPAD_0) * 10)
        else -> null
    }
}

/**
 * The shortcuts as the system lists them for Meta + /. Written out beside the
 * functions above: a key added there and not here works but cannot be found.
 */
fun keyboardShortcutGroups(context: Context): List<KeyboardShortcutGroup> {
    fun info(label: Int, keyCode: Int, modifiers: Int = 0) =
        KeyboardShortcutInfo(context.getString(label), keyCode, modifiers)
    val ctrl = KeyEvent.META_CTRL_ON
    val shift = KeyEvent.META_SHIFT_ON
    val playback = KeyboardShortcutGroup(
        context.getString(R.string.keyboard_group_playback),
        listOf(
            info(R.string.keyboard_play_pause, KeyEvent.KEYCODE_SPACE),
            info(R.string.keyboard_next, KeyEvent.KEYCODE_DPAD_RIGHT, ctrl),
            info(R.string.keyboard_previous, KeyEvent.KEYCODE_DPAD_LEFT, ctrl),
            info(R.string.keyboard_forward_10, KeyEvent.KEYCODE_DPAD_RIGHT, shift),
            info(R.string.keyboard_back_10, KeyEvent.KEYCODE_DPAD_LEFT, shift),
            info(R.string.keyboard_volume_up, KeyEvent.KEYCODE_DPAD_UP, ctrl),
            info(R.string.keyboard_volume_down, KeyEvent.KEYCODE_DPAD_DOWN, ctrl),
            info(R.string.keyboard_search, KeyEvent.KEYCODE_F, ctrl),
        )
    )
    val video = KeyboardShortcutGroup(
        context.getString(R.string.keyboard_group_video),
        listOf(
            info(R.string.keyboard_play_pause, KeyEvent.KEYCODE_K),
            info(R.string.keyboard_back_10, KeyEvent.KEYCODE_J),
            info(R.string.keyboard_forward_10, KeyEvent.KEYCODE_L),
            info(R.string.keyboard_back_5, KeyEvent.KEYCODE_DPAD_LEFT),
            info(R.string.keyboard_forward_5, KeyEvent.KEYCODE_DPAD_RIGHT),
            info(R.string.keyboard_fullscreen, KeyEvent.KEYCODE_F),
            info(R.string.keyboard_captions, KeyEvent.KEYCODE_C),
            info(R.string.keyboard_mute, KeyEvent.KEYCODE_M),
            info(R.string.keyboard_jump, KeyEvent.KEYCODE_0),
        )
    )
    return listOf(playback, video)
}

const val APP_SEEK_MS = 10_000L
const val VIDEO_JUMP_MS = 10_000L
const val VIDEO_ARROW_SEEK_MS = 5_000L

/**
 * Who answers a key press. The activity owns one and offers every press to it
 * before the views see it; screens add a handler while they are on screen.
 *
 * A handler answers true when it acted. Handlers are asked highest [priority]
 * first, and among equals the most recently added first, so the open video
 * page is asked before the app-wide playback keys.
 *
 * **Why the activity and not `onKeyEvent`.** Compose sends a key only to the
 * focused node, and with a mouse nothing is focused, so a key handler on the
 * root never hears a press. And left to Compose, a bare arrow moves focus
 * instead of seeking.
 */
class KeyboardShortcutRegistry {
    private class Entry(val priority: Int, val handle: (KeyPress) -> Boolean)

    private val entries = mutableListOf<Entry>()

    /** Key codes whose press a handler took, so their release is kept from the views too. */
    private val taken = mutableSetOf<Int>()

    internal fun add(priority: Int, handle: (KeyPress) -> Boolean): () -> Unit {
        val entry = Entry(priority, handle)
        entries += entry
        return { entries -= entry }
    }

    /**
     * Offer [event] to the handlers. True means it was used and the views must
     * not see it. A release follows its press: a key whose press was taken has
     * its release taken too, so a focused button never sees half a Space.
     */
    fun dispatch(event: KeyEvent): Boolean {
        when (event.action) {
            KeyEvent.ACTION_UP -> return taken.remove(event.keyCode)
            KeyEvent.ACTION_DOWN -> Unit
            else -> return false
        }
        val press = KeyPress.of(event)
        val ordered = entries.withIndex()
            .sortedWith(compareByDescending<IndexedValue<Entry>> { it.value.priority }.thenByDescending { it.index })
        for ((_, entry) in ordered) {
            if (entry.handle(press)) {
                taken += event.keyCode
                return true
            }
        }
        return false
    }
}

val LocalKeyboardShortcuts = staticCompositionLocalOf<KeyboardShortcutRegistry?> { null }

/** Handler priority for the open video page, asked before the app-wide keys. */
const val VIDEO_PAGE_PRIORITY = 10

/**
 * Answer key presses while this is composed and [enabled]. [onShortcut]
 * receives the press and returns whether it acted; a press it does not act on
 * goes on to the next handler, then to the views.
 */
@Composable
fun KeyboardShortcutHandler(
    enabled: Boolean = true,
    priority: Int = 0,
    onShortcut: (KeyPress) -> Boolean,
) {
    val registry = LocalKeyboardShortcuts.current ?: return
    val isEnabled by rememberUpdatedState(enabled)
    val handle by rememberUpdatedState(onShortcut)
    DisposableEffect(registry, priority) {
        val remove = registry.add(priority) { press -> isEnabled && handle(press) }
        onDispose(remove)
    }
}
