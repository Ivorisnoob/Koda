package com.ivor.ivormusic.cloud

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import com.ivor.ivormusic.data.KodaAvatar
import com.ivor.ivormusic.data.KodaProfileStore
import com.ivor.ivormusic.data.ProfileManager
import com.ivor.ivormusic.ui.profile.drawKodaFace
import com.ivor.ivormusic.util.KLog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream

/**
 * Makes the Koda profile the card friends see: its drawn face and its name.
 *
 * The face is a [FacePicture], so no photo has to be kept anywhere for it. It
 * goes both ways, because the profile's face is otherwise this device's alone:
 * one changed on another device is taken here. A card that carries a photo is
 * left as it is until the listener asks for the face ([useFace]), and a photo
 * on the profile itself is never sent: it was picked for this device.
 *
 * The name goes one way, from the profile to the card. Koda Cloud already
 * carries the profile's name between devices, and a name typed on the card
 * renames the profile too (`ui/friends/MyCardScreen`).
 *
 * What was last the same on both sides is kept per account, which is how a
 * change here is told from one made elsewhere.
 */
object CloudCard {
    private const val TAG = "CloudCard"
    private const val PREFS = "cloud_card"
    private const val SIDE = 192

    /** Trying on faces is one change. */
    private const val SETTLE_MS = 2_500L
    private const val NAME_LENGTH = 60

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var started = false
    private lateinit var app: Context

    /** What the last change was worked out from. */
    private var tried: Look? = null

    private data class Look(
        val account: String,
        val profile: String,
        val cardName: String,
        val picture: String?,
        val name: String,
        /** Null while nobody has chosen one: the profile wears the one its id gives it. */
        val chosen: KodaAvatar?,
    )

    /** Once, from the application, after [CloudFriends]. */
    fun start(context: Context) {
        if (started) return
        started = true
        app = context.applicationContext
        scope.launch {
            combine(
                CloudFriends.state, KodaCloud.state, ProfileManager(app).profiles, KodaProfileStore(app).cards,
            ) { friends, cloud, profiles, cards ->
                val me = friends.friends.me
                // Before the first sync the card may only not have arrived yet.
                if (!friends.isOpen || !friends.friends.ready || cloud.lastSyncedMs == null) return@combine null
                if (me.accountId.isEmpty() || "set_profile" in friends.friends.busy) return@combine null
                val profile = profiles.firstOrNull { it.id == CloudFriends.profileId } ?: return@combine null
                Look(me.accountId, profile.id, me.name, me.picture, profile.name, cards[profile.id]?.avatar)
            }.distinctUntilChanged().collectLatest { look ->
                if (look == null) return@collectLatest
                delay(SETTLE_MS)
                // What is sent shows up in the state it is worked out from, and
                // must not cut itself short. The same look isn't tried twice:
                // a refusal would come round for ever.
                if (look != tried) withContext(NonCancellable) { bringTogether(look) }
            }
        }
    }

    /** Puts the profile's face on the card in place of the photo there. */
    suspend fun useFace(): CloudFriends.Outcome? {
        val account = CloudFriends.state.value.friends.me.accountId.ifEmpty { return null }
        val profile = CloudFriends.profileId ?: return null
        val face = faceOf(profile)
        val outcome = CloudFriends.finish("set_profile", "picture" to picture(face))
        if (outcome !is CloudFriends.Outcome.Refused) keep(faceKey(account), face.encode())
        return outcome
    }

    /** The face in a card's picture, or null when it is a photo. */
    fun faceIn(picture: String?): KodaAvatar? {
        if (picture == null) return null
        // The comment is in the first few dozen bytes; the rest isn't decoded for it.
        return runCatching { FacePicture.read(CloudCore.unb64(picture.take(256))) }.getOrNull()
    }

    private fun faceOf(profile: String): KodaAvatar =
        KodaProfileStore(app).cardFor(profile).avatar ?: KodaAvatar.forSeed(profile)

    private suspend fun bringTogether(look: Look) {
        val changes = ArrayList<Pair<String, Any?>>()
        val here = look.chosen ?: KodaAvatar.forSeed(look.profile)
        val there = faceIn(look.picture)
        val lastFace = kept(faceKey(look.account))
        when {
            // A photo, or a picture taken off on purpose, stays that way.
            there == null && look.picture != null -> Unit
            there == null -> if (here.encode() != lastFace) changes += "picture" to picture(here)
            there == here -> keep(faceKey(look.account), here.encode())
            // Changed on another device, or this device has only just joined.
            lastFace == null || lastFace == here.encode() -> {
                keep(faceKey(look.account), there.encode())
                KodaProfileStore(app).takeAvatar(look.profile, there)
            }
            else -> changes += "picture" to picture(here)
        }

        val name = look.name.trim().take(NAME_LENGTH)
        val isNamed = name.isNotEmpty() && name != ProfileManager.DEFAULT_LOCAL_NAME
        val lastName = kept(nameKey(look.account))
        when {
            !isNamed -> Unit
            name == look.cardName -> keep(nameKey(look.account), name)
            look.cardName.isBlank() || (lastName != null && lastName != name) -> changes += "name" to name
            // A card named something else before the two were one keeps its name.
            else -> keep(nameKey(look.account), name)
        }

        if (changes.isEmpty()) return
        tried = look
        val outcome = CloudFriends.finish("set_profile", *changes.toTypedArray())
        if (outcome is CloudFriends.Outcome.Refused) {
            KLog.i(TAG, "The card wasn't changed: ${outcome.event.text("code")}")
            return
        }
        for ((what, _) in changes) {
            if (what == "picture") keep(faceKey(look.account), here.encode()) else keep(nameKey(look.account), name)
        }
    }

    private fun picture(face: KodaAvatar): String {
        val image = ImageBitmap(SIDE, SIDE)
        CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(image), Size(SIDE.toFloat(), SIDE.toFloat())) {
            drawKodaFace(face)
        }
        val out = ByteArrayOutputStream()
        image.asAndroidBitmap().compress(Bitmap.CompressFormat.JPEG, 88, out)
        return CloudCore.b64(FacePicture.write(out.toByteArray(), face))
    }

    private fun faceKey(account: String) = "face_$account"
    private fun nameKey(account: String) = "name_$account"
    private fun prefs() = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private fun kept(key: String): String? = prefs().getString(key, null)
    private fun keep(key: String, value: String) {
        if (kept(key) != value) prefs().edit().putString(key, value).apply()
    }
}
