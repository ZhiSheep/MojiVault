package app.moji.vault;
import android.content.Context;
import android.content.SharedPreferences;
import java.io.File;
import java.io.IOException;
public final class VpsLink {
    public static final VpsLink INSTANCE = new VpsLink();
    public boolean paired, broken;
    public String queued;
    public <T> T withArchiveLock(kotlin.jvm.functions.Function0<? extends T> body) { return body.invoke(); }
    public File personalDir(Context c) { File d = new File(c.getNoBackupFilesDir(), "saved-archives"); d.mkdirs(); return d; }
    public boolean paired(Context c) { return paired; }
    public DavConnection connection(Context c) throws IOException { if (broken) throw new IOException("unreadable connection"); return new DavConnection(); }
    public SharedPreferences prefs(Context c, DavConnection link) { return c.getSharedPreferences("upload", 0); }
}
