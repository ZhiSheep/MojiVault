package app.moji.vault

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.SystemClock
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage

/** Local opt-in state. The installation identifier is never written to logs or sent to Moji servers. */
internal object RemotePush {
    const val PREFS = "remote_push"
    const val ENABLED = "enabled"
    const val STOPPING = "stopping"
    const val IDENTIFIER = "installation_id"
    const val CHANNEL = "moji_remote_push"

    fun preferences(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    @JvmStatic fun enabled(context: Context): Boolean = preferences(context).getBoolean(ENABLED, false)

    @JvmStatic fun ensureChannel(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val channel = NotificationChannel(CHANNEL, "远程推送", NotificationManager.IMPORTANCE_HIGH).apply {
            description = "来自已启用的远程推送服务的通知"
            lockscreenVisibility = Notification.VISIBILITY_PRIVATE
        }
        manager.createNotificationChannel(channel)
    }

    fun registered(context: Context, identifier: String) {
        if (!enabled(context) || identifier.isBlank() || identifier.length > 256) return
        preferences(context).edit().putString(IDENTIFIER, identifier).apply()
    }

    fun unregistered(context: Context) {
        val prefs = preferences(context)
        if (!prefs.getBoolean(ENABLED, false)) {
            prefs.edit().putBoolean(STOPPING, false).remove(IDENTIFIER).apply()
        }
    }

    /** Legacy FCM notification messages reach this callback in the foreground; data messages may reach it in either state. */
    fun post(context: Context, message: RemoteMessage) {
        if (!enabled(context)) return
        val notification = message.notification
        val title = (notification?.title ?: message.data["title"]).orEmpty().trim().take(160)
        val body = (notification?.body ?: message.data["body"]).orEmpty().trim().take(4000)
        if (title.isEmpty() && body.isEmpty()) return
        if (Build.VERSION.SDK_INT >= 33 && context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        if (!manager.areNotificationsEnabled()) return
        ensureChannel(context)
        val launch = Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        val target = PendingIntent.getActivity(context, 0, launch, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val publicVersion = Notification.Builder(context, CHANNEL).setSmallIcon(R.drawable.ic_stat_moji)
            .setContentTitle("墨记提醒").setContentText("收到一条远程通知").setVisibility(Notification.VISIBILITY_PUBLIC).build()
        val result = Notification.Builder(context, CHANNEL).setSmallIcon(R.drawable.ic_stat_moji)
            .setContentTitle(title.ifEmpty { "墨记提醒" }).setContentText(body)
            .setStyle(Notification.BigTextStyle().bigText(body)).setContentIntent(target)
            .setAutoCancel(true).setVisibility(Notification.VISIBILITY_PRIVATE).setPublicVersion(publicVersion).build()
        val id = message.messageId?.hashCode() ?: SystemClock.uptimeMillis().toInt()
        try { manager.notify("moji-fcm", id, result) } catch (_: SecurityException) { /* The user may revoke access during delivery. */ }
    }
}

internal class RemotePushService : FirebaseMessagingService() {
    override fun onRegistered(installationId: String) { RemotePush.registered(this, installationId) }
    override fun onUnregistered(installationId: String) { RemotePush.unregistered(this) }
    override fun onMessageReceived(message: RemoteMessage) { RemotePush.post(this, message) }
}
