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
import org.json.JSONObject

/**
 * Something another device sent to open, while Koda is off the screen: an app
 * in the background can't open a page, so it waits in a notification, and a tap
 * opens it (or plays a song) through [MainActivity].
 */
internal object CloudSentNotice {
    const val ACTION = "com.ivor.ivormusic.action.OPEN_SENT_ITEM"
    private const val EXTRA_ITEM = "koda_cloud_sent_item"
    private const val EXTRA_FROM = "koda_cloud_sent_from"
    private const val CHANNEL = "koda_cloud_sent"
    private const val TAG = "koda_cloud_sent"

    /** Shows [opened]; false when notifications aren't allowed. */
    fun show(context: Context, opened: CloudLive.Opened): Boolean {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return false
        val manager = NotificationManagerCompat.from(context)
        if (!manager.areNotificationsEnabled()) return false
        manager.createNotificationChannel(
            NotificationChannelCompat.Builder(CHANNEL, NotificationManagerCompat.IMPORTANCE_DEFAULT)
                .setName(context.getString(R.string.cloud_sent_channel))
                .build()
        )
        val item = opened.item
        val intent = Intent(context, MainActivity::class.java)
            .setAction(ACTION)
            .putExtra(EXTRA_ITEM, item.toJson().toString())
            .putExtra(EXTRA_FROM, opened.from)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        val tap = PendingIntent.getActivity(
            context, opened.token.toInt(), intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val title = opened.from?.let { context.getString(R.string.cloud_sent_from, it, item.title) }
            ?: context.getString(R.string.cloud_sent_from_unknown, item.title)
        val notification = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_playback_notification)
            .setContentTitle(title)
            .setContentText(context.getString(if (item.isSong) R.string.cloud_sent_tap_play else R.string.cloud_sent_tap_open))
            .setContentIntent(tap)
            .setAutoCancel(true)
            .build()
        return try {
            manager.notify(TAG, opened.token.toInt(), notification)
            true
        } catch (e: SecurityException) {
            false
        }
    }

    /** The item a tapped notification carries, and who sent it. */
    fun read(intent: Intent): Pair<CloudLive.SendItem, String?>? {
        if (intent.action != ACTION) return null
        val item = CloudLive.SendItem.from(
            runCatching { JSONObject(intent.getStringExtra(EXTRA_ITEM).orEmpty()) }.getOrNull()
        ) ?: return null
        return item to intent.getStringExtra(EXTRA_FROM)
    }
}
