package app.moji.vault;

import android.app.Application;
import android.webkit.WebView;

public final class MojiApplication extends Application {
    private static boolean readerPrepared;
    private static boolean musicLoginPrepared;

    @Override public void onCreate(){
        super.onCreate();
        if(getPackageName().equals(Application.getProcessName()))RuleLink.install(this);
    }

    /** Called before constructing the first WebView, exclusively in the reader process. */
    static synchronized void prepareReader() {
        if (readerPrepared) return;
        if (!Application.getProcessName().endsWith(":reader")) {
            throw new IllegalStateException("Web content requires the reader process");
        }
        WebView.setDataDirectorySuffix("external_reader");
        readerPrepared = true;
    }

    /** Keep the sign-in WebView's cookies separate from the reader and system browser. */
    static synchronized void prepareMusicLogin() {
        if(musicLoginPrepared)return;
        if(!Application.getProcessName().endsWith(":netease_auth"))throw new IllegalStateException("Music login requires its own process");
        WebView.setDataDirectorySuffix("netease_auth");
        musicLoginPrepared=true;
    }
}
