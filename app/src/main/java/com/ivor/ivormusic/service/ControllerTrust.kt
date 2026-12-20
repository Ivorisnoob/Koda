package com.ivor.ivormusic.service

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Process
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaSession
import com.ivor.ivormusic.util.KLog
import java.util.concurrent.ConcurrentHashMap

/**
 * Decides how much of [MusicService] a connecting controller may reach.
 *
 * The service has to stay exported: Android Auto, Assistant, the system's
 * media controls, Wear and widget makers all find Koda through it. Before
 * December 2026 every one of them was accepted with every command, so any
 * installed app holding no permission could read Liked songs, Recently
 * played, Playlists, Downloads and the device library through the browse
 * tree, and send Koda's own commands (like, sleep timer, restore, handoff).
 *
 * A trusted caller gets everything. Anyone else gets the transport controls
 * a media notification already offers (play, pause, skip, seek, the current
 * song) and nothing that reads the library or the queue or changes Koda's
 * state: no library commands, no custom commands, no timeline, no setting or
 * adding items (which would let it play a search and read the result back).
 *
 * Trusted, in order:
 * - Koda itself (the app's ViewModels, widgets, the quick settings tile).
 * - Whatever Media3 already trusts: the system, holders of
 *   MEDIA_CONTENT_CONTROL, and enabled notification listeners, which is how
 *   System UI, Wear and most smartwatch companions arrive.
 * - Preinstalled system apps (Android Automotive's media centre, OEM
 *   launchers, a preinstalled Assistant or Auto). A user-installed app
 *   cannot be one.
 * - The Google apps that browse media ([GOOGLE_MEDIA_CALLERS]), only when
 *   signed with the same certificate as Google Play services, so a
 *   side-loaded app reusing the package name is not.
 *
 * Verdicts are cached per uid and package for the life of the service.
 */
@UnstableApi
internal class ControllerTrust(private val context: Context) {

    private val verdicts = ConcurrentHashMap<String, Boolean>()

    fun isTrusted(controller: MediaSession.ControllerInfo): Boolean {
        if (controller.uid == Process.myUid()) return true
        if (controller.isTrusted) return true
        val key = "${controller.uid}:${controller.packageName}"
        return verdicts.getOrPut(key) {
            val trusted = decide(controller.uid, controller.packageName)
            if (!trusted) KLog.i(TAG, "Limited controls for ${controller.packageName} (uid ${controller.uid})")
            trusted
        }
    }

    private fun decide(uid: Int, packageName: String): Boolean = try {
        val pm = context.packageManager
        // The package name a controller reports is only believed when the
        // uid that made the call actually owns it.
        val owned = pm.getPackagesForUid(uid)?.toSet().orEmpty()
        when {
            owned.isEmpty() -> false
            owned.any { isSystemApp(pm, it) } -> true
            packageName in owned && packageName in GOOGLE_MEDIA_CALLERS ->
                signedLikePlayServices(pm, uid)
            else -> false
        }
    } catch (e: Exception) {
        KLog.w(TAG, "Could not check controller $packageName", e)
        false
    }

    private fun isSystemApp(pm: PackageManager, pkg: String): Boolean = try {
        val flags = pm.getApplicationInfo(pkg, 0).flags
        flags and (ApplicationInfo.FLAG_SYSTEM or ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0
    } catch (_: PackageManager.NameNotFoundException) {
        false
    }

    private fun signedLikePlayServices(pm: PackageManager, uid: Int): Boolean = try {
        val gmsUid = pm.getApplicationInfo(PLAY_SERVICES, 0).uid
        pm.checkSignatures(uid, gmsUid) == PackageManager.SIGNATURE_MATCH
    } catch (_: PackageManager.NameNotFoundException) {
        false
    }

    companion object {
        private const val TAG = "ControllerTrust"
        private const val PLAY_SERVICES = "com.google.android.gms"

        /** Google apps that browse a media app's library on the user's behalf. */
        private val GOOGLE_MEDIA_CALLERS = setOf(
            "com.google.android.projection.gearhead", // Android Auto
            "com.google.android.googlequicksearchbox", // Assistant
            "com.google.android.apps.googleassistant",
            "com.google.android.wearable.app", // Wear OS companion
            "com.google.android.apps.wear.companion",
            "com.google.android.apps.automotive.templates.host",
            "com.google.android.carassistant",
        )

        /**
         * Commands an untrusted controller is given: the transport a media
         * notification already exposes, without the queue or anything that
         * replaces it.
         */
        fun limitedPlayerCommands(full: Player.Commands): Player.Commands =
            full.buildUpon()
                .removeAll(
                    Player.COMMAND_GET_TIMELINE,
                    Player.COMMAND_SET_MEDIA_ITEM,
                    Player.COMMAND_CHANGE_MEDIA_ITEMS,
                )
                .build()
    }
}
