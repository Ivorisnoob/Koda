package com.ivor.ivormusic.cloud

import android.Manifest
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.ivor.ivormusic.MainActivity
import com.ivor.ivormusic.R

/**
 * Tells about friends while Koda is off the screen: a request, a new friend, a
 * song someone sent, an invitation. On the screen the same things show there
 * instead ([CloudFriends.events]). A tap opens the place it is about.
 *
 * One notification per matter, by its own id, so a second word about the same
 * request replaces the first.
 */
internal object CloudFriendsNotices {
    const val ACTION = "com.ivor.ivormusic.action.OPEN_FRIENDS"
    private const val EXTRA_ROUTE = "koda_friends_route"
    private const val CHANNEL = "koda_friends"
    private const val TAG = "koda_friends"

    /** What happened, in words, and the place it is about. The app's own banner says the same ones. */
    class Notice(val key: String, val title: String, val text: String?, val route: String)

    fun show(context: Context, event: FriendEvent, state: FriendsState) {
        val notice = notice(context, event, state) ?: return
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        val manager = NotificationManagerCompat.from(context)
        if (!manager.areNotificationsEnabled()) return
        manager.createNotificationChannel(
            NotificationChannelCompat.Builder(CHANNEL, NotificationManagerCompat.IMPORTANCE_DEFAULT)
                .setName(context.getString(R.string.friends_title))
                .setDescription(context.getString(R.string.friends_channel_description))
                .build()
        )
        val intent = Intent(context, MainActivity::class.java)
            .setAction(ACTION)
            .putExtra(EXTRA_ROUTE, notice.route)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        val id = notice.key.hashCode()
        val notification = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_playback_notification)
            .setContentTitle(notice.title)
            .setContentText(notice.text)
            .setCategory(NotificationCompat.CATEGORY_SOCIAL)
            // A lock screen shows that there is something, not who or what.
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setContentIntent(
                PendingIntent.getActivity(context, id, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            )
            .setAutoCancel(true)
            .build()
        try {
            manager.notify(TAG, id, notification)
        } catch (e: SecurityException) {
            // Notifications were switched off in between.
        }
    }

    fun notice(context: Context, event: FriendEvent, state: FriendsState): Notice? {
        fun text(id: Int, vararg args: Any) = context.getString(id, *args)
        fun name(key: String): String =
            event.text(key)?.let { state.friend(it)?.name }?.takeIf { it.isNotBlank() }
                ?: event.text("name")?.takeIf { it.isNotBlank() }
                ?: text(R.string.friends_someone)
        return when (event.type) {
            "request_received" -> {
                // By @name in the clear when the name itself can't be read yet.
                val who = event.text("name")?.takeIf { it.isNotBlank() }
                    ?: event.text("username")?.takeIf { it.isNotBlank() }?.let { "@$it" }
                    ?: text(R.string.friends_someone)
                Notice(
                    "request:${event.text("request_id")}", text(R.string.friends_notice_request, who),
                    text(R.string.friends_notice_request_tap), FriendsRoutes.LIST,
                )
            }
            "friend_added" -> Notice(
                "friend:${event.text("account_id")}", text(R.string.friends_notice_added, name("account_id")),
                text(R.string.friends_notice_added_tap),
                event.text("account_id")?.let(FriendsRoutes::friend) ?: FriendsRoutes.LIST,
            )
            "item_received" -> Notice(
                "item:${event.text("letter_id")}",
                text(R.string.friends_notice_item, name("from"), event.item?.title.orEmpty()),
                event.text("note")?.takeIf { it.isNotBlank() } ?: event.item?.artist?.takeIf { it.isNotBlank() },
                FriendsRoutes.RECEIVED,
            )
            "room_invited" -> Notice(
                "room:${event.text("room")}", text(R.string.friends_notice_room, name("from")),
                event.text("title")?.takeIf { it.isNotBlank() } ?: text(R.string.friends_notice_room_tap),
                FriendsRoutes.LIST,
            )
            "playlist_invited" -> Notice(
                "playlist:${event.text("playlist")}",
                text(R.string.friends_notice_playlist, event.text("by") ?: from(event, state) ?: text(R.string.friends_someone)),
                event.text("name"), FriendsRoutes.LIST,
            )
            "blend_invited" -> Notice(
                "blend:${event.text("blend")}",
                text(R.string.friends_notice_blend, name("from")),
                text(R.string.friends_notice_blend_tap), FriendsRoutes.LIST,
            )
            "security_warning" -> Notice(
                "warning:${event.text("account_id")}", text(R.string.friends_warning_title, name("account_id")),
                text(R.string.friends_notice_warning_tap),
                event.text("account_id")?.let(FriendsRoutes::friend) ?: FriendsRoutes.LIST,
            )
            else -> null
        }
    }

    /** For events whose `name` is the playlist's and not the person's. */
    private fun from(event: FriendEvent, state: FriendsState): String? =
        event.text("from")?.let { state.friend(it)?.name }?.takeIf { it.isNotBlank() }

    /** Where a tapped notification leads; null for any other intent. */
    fun read(intent: Intent): String? =
        if (intent.action != ACTION) null
        // Only this app's own places: the activity is exported, so an intent can come from anywhere.
        else intent.getStringExtra(EXTRA_ROUTE)?.takeIf(FriendsRoutes::isOne)
}

/** The friends screens, by route. Ids in them are the client's own hex. */
object FriendsRoutes {
    const val LIST = "friends"

    /** Koda Cloud's settings by themselves, for someone sent there to make an account. */
    const val CLOUD = "koda_cloud"

    /** What friends are and the way in, once for everyone who updates. Not a place a link may open. */
    const val INTRO = "friends_intro"
    const val ADD = "friends/add"
    const val ME = "friends/me"
    const val RECEIVED = "friends/received"
    const val PRIVACY = "friends/privacy"
    const val FRIEND = "friends/person/{id}"
    const val SAFETY = "friends/safety/{id}"
    const val BLEND = "friends/blend/{id}"
    const val PLAYLIST = "friends/playlist/{id}"

    fun friend(id: String) = "friends/person/$id"
    fun safety(id: String) = "friends/safety/$id"
    fun blend(id: String) = "friends/blend/$id"
    fun playlist(id: String) = "friends/playlist/$id"

    private val PLACE = Regex("friends(/(add|me|received|privacy|(person|safety|blend|playlist)/[A-Za-z0-9_-]{1,128}))?")
    fun isOne(route: String): Boolean = PLACE.matches(route)
}
