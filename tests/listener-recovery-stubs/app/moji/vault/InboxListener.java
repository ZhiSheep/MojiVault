package app.moji.vault;
import android.content.Context;
final class InboxListener {
    static boolean connected,allowed;static int binds,resets;
    static boolean authorized(Context context){return allowed;}
    static boolean reconnect(Context context){binds++;return true;}
    static boolean reconnectAutomatically(Context context){if(allowed&&!connected){resets++;return true;}return false;}
}
