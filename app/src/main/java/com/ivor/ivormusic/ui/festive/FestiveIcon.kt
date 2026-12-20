package com.ivor.ivormusic.ui.festive

import android.content.Context
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import com.ivor.ivormusic.R
import com.ivor.ivormusic.data.AppIconStyleStore
import com.ivor.ivormusic.data.ThemePreferences
import com.ivor.ivormusic.ui.settings.AppIcon
import com.ivor.ivormusic.ui.settings.AppIconManager
import com.ivor.ivormusic.ui.settings.nearestPreset
import com.ivor.ivormusic.ui.settings.toIconStyle
import com.ivor.ivormusic.util.KLog
import java.time.LocalDate
import java.time.Month
import kotlin.concurrent.thread

/** What the launcher is showing, as far as the season's icon cares. */
internal enum class LauncherLook { CLASSIC, CHRISTMAS, OTHER }

/** What [festiveIconStep] decides to do the next time Koda leaves the screen. */
internal enum class FestiveIconStep {
    /** Nothing to do, now or later this season. */
    NOTHING,

    /** Settle this season without touching the icon: the listener's own choice stands. */
    SETTLE,

    /** Put the Christmas icon on, and settle the season. */
    DRESS,

    /** The season is over and Koda dressed itself: put the icon back. */
    UNDRESS,

    /** Something is playing; a launcher can close a task it swaps, so try again later. */
    WAIT,
}

/**
 * The festive icon's one decision, kept free of Android so it can be checked
 * off a device (`FestiveIconTest`).
 *
 * In season, Koda puts its Christmas icon on by itself once: only over the
 * Classic icon (a preset or style somebody picked is their choice, not a
 * default to decorate), only with snow on (someone who turned the snow off has
 * said what they think of the season), and not on a fresh install, where the
 * launcher has only just placed the icon. Whatever the answer, the season is
 * then settled, so a listener who switches the hat off is never argued with.
 * After the season, only an icon Koda put on itself is taken off again.
 */
internal fun festiveIconStep(
    date: LocalDate,
    settledSeason: Int,
    freshInstall: Boolean,
    snowOn: Boolean,
    look: LauncherLook,
    dressedByKoda: Boolean,
    audioPlaying: Boolean,
): FestiveIconStep {
    val season = festiveSeasonOf(date)
    if (season == null) {
        if (!dressedByKoda || look != LauncherLook.CHRISTMAS) return FestiveIconStep.NOTHING
        return if (audioPlaying) FestiveIconStep.WAIT else FestiveIconStep.UNDRESS
    }
    if (settledSeason == season) return FestiveIconStep.NOTHING
    if (freshInstall || !snowOn || look != LauncherLook.CLASSIC) return FestiveIconStep.SETTLE
    return if (audioPlaying) FestiveIconStep.WAIT else FestiveIconStep.DRESS
}

/**
 * The year a festive season began, or null outside one. The sixth of January
 * belongs to the December before it, so the hat put on in December 2026 is not
 * offered again on the second of January 2027.
 */
internal fun festiveSeasonOf(date: LocalDate): Int? = when {
    !FestiveSeason.isOn(date) -> null
    date.month == Month.JANUARY -> date.year - 1
    else -> date.year
}

/**
 * The Christmas launcher icon: put on by hand from Settings, and by Koda
 * itself once a season after an update.
 *
 * **Swapped only while Koda is off screen and silent.** The icon is an
 * `<activity-alias>`, and on some launchers disabling the alias a task was
 * started from closes that task, despite `DONT_KILL_APP`. Done while the
 * listener is in Koda, that is the app vanishing under their thumb; done while
 * music plays in the background, it can be the music stopping. So the swap
 * waits for the last activity to stop (not for a rotation) and for nothing to
 * be playing, and otherwise tries again the next time Koda is left.
 *
 * **What a launcher does with the old icon is its own business.** Most move
 * the home screen icon to the new alias; some drop it, leaving Koda in the app
 * drawer only. That is why this happens once a season, never more, and why the
 * next launch says what changed and where to undo it.
 */
internal object FestiveIcon {
    private const val TAG = "FestiveIcon"

    @Volatile
    private var busy = false

    /** Koda has just left the screen: the moment an icon may change. */
    fun onBackground(context: Context) {
        if (busy) return
        busy = true
        val app = context.applicationContext
        // PackageManager and the preference reads are binder calls and disk;
        // none of it belongs on the thread drawing the last frame.
        thread(name = "FestiveIcon", isDaemon = true) {
            try {
                step(app)
            } catch (error: Exception) {
                KLog.w(TAG, "Festive icon step failed: ${error.message}")
            } finally {
                busy = false
            }
        }
    }

    /** Koda is back on screen: say so once if it dressed itself while away. */
    fun onForeground(context: Context) {
        val app = context.applicationContext
        // ThemePreferences reads a whole file to build itself; off the main
        // thread, since this runs on every return to Koda.
        thread(name = "FestiveIconNotice", isDaemon = true) {
            if (!ThemePreferences(app).takeFestiveIconNotice()) return@thread
            Handler(Looper.getMainLooper()).post {
                Toast.makeText(app, R.string.festive_icon_auto_notice, Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun step(context: Context) {
        val prefs = ThemePreferences(context)
        val styles = AppIconStyleStore(context)
        // What the launcher really shows, not the preference: a restored
        // backup can carry a preference the launcher never saw.
        val active = AppIconManager.getSystemActiveIcon(context)
        val look = when {
            active == AppIcon.CHRISTMAS -> LauncherLook.CHRISTMAS
            active == AppIcon.DEFAULT && styles.activeStyleId.value == null -> LauncherLook.CLASSIC
            else -> LauncherLook.OTHER
        }
        val today = LocalDate.now()
        val action = festiveIconStep(
            date = today,
            settledSeason = prefs.getFestiveIconSeason(),
            freshInstall = isFreshInstall(context),
            snowOn = prefs.festiveSnow.value,
            look = look,
            dressedByKoda = prefs.isFestiveIconAuto(),
            audioPlaying = isAudioPlaying(context),
        )
        when (action) {
            FestiveIconStep.NOTHING, FestiveIconStep.WAIT -> Unit
            FestiveIconStep.SETTLE -> festiveSeasonOf(today)?.let(prefs::setFestiveIconSeason)
            FestiveIconStep.DRESS -> {
                // Settled first and either way: a launcher that refuses the
                // swap once would refuse it on every later attempt too. The
                // flag and notice go down with it, durably, before the swap.
                festiveSeasonOf(today)?.let(prefs::beginFestiveIconDress)
                if (set(context, prefs, on = true) != true) {
                    prefs.setFestiveIconAuto(false)
                    prefs.takeFestiveIconNotice()
                }
            }
            FestiveIconStep.UNDRESS -> {
                if (set(context, prefs, on = false) == true) prefs.setFestiveIconAuto(false)
            }
        }
        KLog.d(TAG, "Season step: $action (launcher $look)")
    }

    /**
     * Puts the Christmas icon on the launcher, or takes it off again. Returns
     * whether PackageManager took the change, or null when there was nothing
     * to do.
     *
     * Turning it on remembers what it replaced - the preset, and the saved
     * style standing in for the mark if there was one - and turning it off
     * puts exactly that back, the saved style through its nearest preset as
     * the App icon page applies it. Someone who picked Crimson in October gets
     * Crimson back in January, not Classic. The App icon page remembers the
     * same way when Christmas is chosen there, and forgets when anything else
     * is. Nothing is written unless PackageManager took the change, the rule
     * `AppIconManager.applyIcon` exists to enforce.
     */
    fun set(context: Context, prefs: ThemePreferences, on: Boolean): Boolean? {
        val styles = AppIconStyleStore(context)
        // What the launcher really shows, not the preference, which a process
        // closed straight after an earlier swap may never have written.
        val current = AppIconManager.getSystemActiveIcon(context)
        return if (on) {
            if (current == AppIcon.CHRISTMAS) return null
            AppIconManager.applyIcon(context, AppIcon.CHRISTMAS).also { ok ->
                if (ok) {
                    prefs.setIconBeforeChristmas(current.id, styles.activeStyleId.value)
                    prefs.setAppIcon(AppIcon.CHRISTMAS.id)
                    styles.setActive(null)
                }
            }
        } else {
            if (current != AppIcon.CHRISTMAS) return null
            val (presetId, styleId) = prefs.getIconBeforeChristmas()
            // A style deleted since is skipped rather than resurrected.
            val style = styles.styles.value.firstOrNull { it.id == styleId }
            val back = style?.toIconStyle()?.nearestPreset()
                ?: AppIcon.fromId(presetId).takeUnless { it == AppIcon.CHRISTMAS }
                ?: AppIcon.DEFAULT
            AppIconManager.applyIcon(context, back).also { ok ->
                if (ok) {
                    prefs.setAppIcon(back.id)
                    styles.setActive(style?.id)
                    prefs.setIconBeforeChristmas(null, null)
                }
            }
        }
    }

    /** Installed and never updated: the launcher has only just placed the icon. */
    private fun isFreshInstall(context: Context): Boolean = try {
        val info = context.packageManager.getPackageInfo(context.packageName, 0)
        info.firstInstallTime == info.lastUpdateTime
    } catch (error: Exception) {
        // Unknown counts as fresh: leaving the icon alone is the safe answer.
        true
    }

    /**
     * Anything playing on the phone, Koda or not. Koda's own state would be
     * the exact question, but it lives in the playback service; a swap that
     * waits for another app's music is a swap made a little later, nothing worse.
     */
    private fun isAudioPlaying(context: Context): Boolean =
        (context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager)?.isMusicActive == true
}
