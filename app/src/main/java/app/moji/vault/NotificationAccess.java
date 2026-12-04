package app.moji.vault;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.ComponentName;
import android.content.Intent;
import android.os.Build;
import android.provider.Settings;
import android.widget.Toast;
import java.util.Locale;

/** Use the app-specific settings page when available, with an OEM-safe fallback. */
final class NotificationAccess {
    private NotificationAccess(){}
    static boolean xiaomi(){
        String maker=(Build.MANUFACTURER+" "+Build.BRAND).toLowerCase(Locale.ROOT);
        return maker.contains("xiaomi")||maker.contains("redmi")||maker.contains("poco");
    }
    static void open(Activity activity){
        Intent detail=new Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS)
                .putExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME,
                        new ComponentName(activity,InboxListener.class).flattenToString());
        try{activity.startActivity(detail);return;}catch(ActivityNotFoundException|SecurityException unavailable){/* Try the list. */}
        try{activity.startActivity(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS));}
        catch(ActivityNotFoundException|SecurityException unavailable){
            Toast.makeText(activity,"请在系统设置中搜索“通知使用权”",Toast.LENGTH_LONG).show();
        }
    }
}
