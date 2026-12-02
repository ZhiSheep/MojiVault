package app.moji.vault;

import android.content.Context;
import android.view.Window;
import android.view.WindowManager;

/** User-controlled screenshot protection for windows that may contain private data. */
final class SecurityWindow {
    private static final String PREFS="privacy", KEY="secure-window";
    private SecurityWindow() {}

    static boolean enabled(Context context){return context.getSharedPreferences(PREFS,0).getBoolean(KEY,true);}
    static void enabled(Context context,boolean value){context.getSharedPreferences(PREFS,0).edit().putBoolean(KEY,value).apply();}
    static void apply(Context context,Window window){
        if(window==null)return;
        if(enabled(context))window.addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE);
    }
}
