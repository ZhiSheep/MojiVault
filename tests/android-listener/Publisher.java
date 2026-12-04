package test.moji.reconnect;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Separate app/UID so delivery goes through Android's real notification listener. */
public final class Publisher extends BroadcastReceiver {
    @Override public void onReceive(Context context, Intent intent) {
        NotificationManager manager=context.getSystemService(NotificationManager.class);
        if ("test.moji.reconnect.CANCEL".equals(intent.getAction())) {
            manager.cancel("moji-listener-test", 8431); return;
        }
        if (!"test.moji.reconnect.POST".equals(intent.getAction())) return;
        String channel="moji-listener-test";
        manager.createNotificationChannel(new NotificationChannel(channel,"Moji listener test",NotificationManager.IMPORTANCE_DEFAULT));
        Notification n=new Notification.Builder(context,channel).setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentTitle("Moji listener test").setContentText(intent.getStringExtra("body")).build();
        manager.notify("moji-listener-test",8431,n);
    }
}
