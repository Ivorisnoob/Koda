package com.ivor.ivormusic.ui.video

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.util.TypedValue
import android.view.ContextThemeWrapper
import android.widget.Toast
import androidx.mediarouter.app.MediaRouteButton
import com.google.android.gms.cast.framework.CastButtonFactory
import com.ivor.ivormusic.R
import com.ivor.ivormusic.util.KLog

/**
 * The Cast button, made so that a theme problem costs the button and never the
 * app.
 *
 * **Why the theme matters.** MediaRouter picks a light or dark look for its
 * button and its device picker by measuring AppCompat's `colorPrimary` against
 * white (`MediaRouterThemeHelper.getControllerColor`), and
 * `ColorUtils.calculateContrast` throws on any colour that is not opaque. An
 * attribute the theme does not define reads as 0, transparent. The button is
 * built on an AppCompat context, so it measured fine; the picker, though, is a
 * DialogFragment built from the activity itself, whose theme is a plain
 * Material one for Compose. [scar, December 2026] Tapping Cast in 5.4 on a
 * Xiaomi (Android 16) crashed the app with "background can not be translucent:
 * #0" while the picker opened. The activity theme now carries the colours
 * (`res/values/cast_route_theme.xml`), and [GuardedMediaRouteButton] checks
 * them before every tap, so a theme that loses them again shows a message
 * rather than crashing.
 */
internal fun createCastRouteButton(context: Context): MediaRouteButton? = try {
    GuardedMediaRouteButton(
        ContextThemeWrapper(context, androidx.appcompat.R.style.Theme_AppCompat_NoActionBar),
        context,
    ).also { CastButtonFactory.setUpMediaRouteButton(context.applicationContext, it) }
} catch (e: RuntimeException) {
    // The same contrast check runs in the button's constructor.
    KLog.e(TAG, "Could not create the Cast button", e)
    null
}

/** Opens the device picker only when the activity's theme can draw it. */
private class GuardedMediaRouteButton(
    themed: Context,
    private val host: Context,
) : MediaRouteButton(themed) {
    override fun showDialog(): Boolean {
        val activity = host.findActivity()
        if (activity == null || !canDrawRoutePicker(activity)) {
            KLog.w(TAG, "The activity theme has no opaque colorPrimary; not opening the Cast picker")
            Toast.makeText(host, R.string.video_cast_picker_unavailable, Toast.LENGTH_LONG).show()
            return false
        }
        return super.showDialog()
    }
}

/**
 * Whether MediaRouter can measure [context]'s theme: its AppCompat
 * `colorPrimary` resolves, read the way `MediaRouterThemeHelper.getThemeColor`
 * reads it, to an opaque colour.
 */
internal fun canDrawRoutePicker(context: Context): Boolean {
    val value = TypedValue()
    val resolved = context.theme.resolveAttribute(androidx.appcompat.R.attr.colorPrimary, value, true)
    val color = when {
        !resolved -> 0
        value.resourceId != 0 -> runCatching { context.getColor(value.resourceId) }.getOrDefault(0)
        else -> value.data
    }
    return isOpaqueThemeColor(resolved, color)
}

/** [color] is a resolved, fully opaque ARGB colour, which is all `calculateContrast` accepts as a background. */
internal fun isOpaqueThemeColor(resolved: Boolean, color: Int): Boolean =
    resolved && (color ushr 24) == 0xFF

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

private const val TAG = "VideoCast"
