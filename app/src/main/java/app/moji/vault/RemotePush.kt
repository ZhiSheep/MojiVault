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

/** Firebase registration and opt-in are separate from pairing with a personal VPS. */
internal object RemotePush {
    const val PREFS = "remote_push"
    const val ENABLED = "enabled"
    const val STOPPING = "stopping"
    const val IDENTIFIER = "registration_token"
    const val CHANNEL = "moji_remote_push"
    const val SUBSCRIPTIONS = "moji_subscriptions"

    fun preferences(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    @JvmStatic fun enabled(context: Context): Boolean = preferences(context).getBoolean(ENABLED, false)

    @JvmStatic fun ensureChannel(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val channel = NotificationChannel(CHANNEL, "远程推送", NotificationManager.IMPORTANCE_HIGH).apply {
            description = "来自已启用的远程推送服务的通知"
            lockscreenVisibility = Notification.VISIBILITY_PRIVATE
        }
        manager.createNotificationChannel(channel)
        manager.createNotificationChannel(NotificationChannel(SUBSCRIPTIONS,"订阅到期提醒",NotificationManager.IMPORTANCE_HIGH).apply {
            lockscreenVisibility=Notification.VISIBILITY_PRIVATE
        })
    }

    fun registered(context: Context, identifier: String) {
        if (!enabled(context) || identifier.isBlank() || identifier.length > 8192) return
        preferences(context).edit().putString(IDENTIFIER, identifier).apply()
        VpsLink.kick(context)
    }

    fun unregistered(context: Context) {
        val prefs = preferences(context)
        if (!prefs.getBoolean(ENABLED, false)) {
            prefs.edit().putBoolean(STOPPING, false).remove(IDENTIFIER).apply()
        }
    }

    @JvmStatic fun refreshRegistration(context: Context) {
        val prefs=preferences(context)
        if(!enabled(context) || prefs.contains(IDENTIFIER))return
        runCatching { com.google.firebase.messaging.FirebaseMessaging.getInstance().token.addOnSuccessListener {
            registered(context,it)
        } }
    }

    /** Legacy FCM notification messages reach this callback in the foreground; data messages may reach it in either state. */
    fun post(context: Context, message: RemoteMessage) {
        if (!enabled(context)) return
        val subscription = message.data["kind"]=="subscription_reminder"
        val event = message.data["event_id"]
        if(subscription && (!VpsLink.allowsReminders(context) || VpsLink.event(event)==null))return
        if(subscription && context.getSharedPreferences("subscription-alerts",0).getInt("lead-"+VpsLink.event(event)?.first,0)<0)return
        val channel = if(subscription) SUBSCRIPTIONS else CHANNEL
        val notification = message.notification
        val title = (notification?.title ?: message.data["title"]).orEmpty().trim().take(160)
        val body = (notification?.body ?: message.data["body"]).orEmpty().trim().take(4000)
        if (!subscription && title.isEmpty() && body.isEmpty()) return
        if (Build.VERSION.SDK_INT >= 33 && context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        if (!manager.areNotificationsEnabled()) return
        ensureChannel(context)
        val launch = Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        if(subscription) launch.setAction("app.moji.vault.OPEN_SUBSCRIPTION."+event).putExtra("kind","subscription_reminder").putExtra("event_id",event)
        val target = PendingIntent.getActivity(context, 0, launch, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val publicVersion = Notification.Builder(context, channel).setSmallIcon(R.drawable.ic_stat_moji)
            .setContentTitle("墨记提醒").setContentText("收到一条远程通知").setVisibility(Notification.VISIBILITY_PUBLIC).build()
        val displayBody=if(subscription) "打开墨记查看对应订阅" else body
        val result = Notification.Builder(context, channel).setSmallIcon(R.drawable.ic_stat_moji)
            .setContentTitle(if(subscription)"订阅到期提醒" else title.ifEmpty { "墨记提醒" }).setContentText(displayBody)
            .setStyle(Notification.BigTextStyle().bigText(displayBody)).setContentIntent(target)
            .setAutoCancel(true).setVisibility(Notification.VISIBILITY_PRIVATE).setPublicVersion(publicVersion).build()
        val id = message.messageId?.hashCode() ?: SystemClock.uptimeMillis().toInt()
        try { manager.notify(if(subscription) event else "moji-fcm", if(subscription) 0 else id, result) } catch (_: SecurityException) { /* Permission can change during delivery. */ }
    }
}

internal class RemotePushService : FirebaseMessagingService() {
    override fun onNewToken(token: String) { RemotePush.registered(this, token) }
    override fun onMessageReceived(message: RemoteMessage) { RemotePush.post(this, message) }
}
