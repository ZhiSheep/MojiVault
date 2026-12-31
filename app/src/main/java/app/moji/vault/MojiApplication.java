package app.moji.vault;

import android.app.Application;
import android.webkit.WebView;

public final class MojiApplication extends Application {
    private static boolean readerPrepared;

    @Override public void onCreate(){
        super.onCreate();
        if(getPackageName().equals(Application.getProcessName())){
            InterruptedRestoreActivity.checkStartup(this);
            VpsLink.kick(this);
            RuleLink.install(this);
            LegacyMusicCleanup.schedule(this);
            ListenerRecovery.kick(this);
            if(RemotePush.enabled(this)){RemotePush.ensureChannel(this);RemotePush.refreshRegistration(this);}
        }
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

}
