package com.ivor.ivormusic.data.recap

import android.content.Context

/**
 * Which years' splashes are done with. Its own file, left out of Koda's own
 * backups: whether a year was announced belongs to this install. A restore
 * onto a new phone lands on a fresh install, which never gets the splash.
 */
class RecapSplashStore(context: Context) {

    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun isDone(year: Int): Boolean = prefs.getBoolean(key(year), false)

    fun markDone(year: Int) {
        prefs.edit().putBoolean(key(year), true).apply()
    }

    /**
     * Whether this is a brand new install rather than an update. A new install
     * has no year of listening to announce, so it never gets the splash, even
     * once it has built up enough plays later in the season.
     */
    fun isFreshInstall(): Boolean = try {
        val info = appContext.packageManager.getPackageInfo(appContext.packageName, 0)
        info.firstInstallTime == info.lastUpdateTime
    } catch (e: Exception) {
        // Unknown reads as an update: the splash still waits for enough plays.
        false
    }

    private fun key(year: Int) = "seen_$year"

    private companion object {
        const val PREFS = "recap_splash"
    }
}
