package app.moji.vault;

import android.content.Context;
import android.content.SharedPreferences;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;

/** Remove credentials and the isolated WebView data left by the retired music feature. */
final class LegacyMusicCleanup {
    private LegacyMusicCleanup() {}

    static void schedule(Context context) {
        SharedPreferences prefs=context.getSharedPreferences("content-connections",Context.MODE_PRIVATE);
        File directory=new File(context.getApplicationInfo().dataDir,"app_webview_netease_auth");
        if(!prefs.contains("netease")&&!prefs.contains("music")&&!directory.exists())return;
        new Thread(() -> clean(prefs,directory),"legacy-music-cleanup").start();
    }

    static void clean(SharedPreferences prefs,File directory) {
        // Keep the shared Keystore key and all other connection settings intact.
        prefs.edit().remove("netease").remove("music").commit();
        try {
            if(!directory.exists())return;
            Files.walkFileTree(directory.toPath(),new SimpleFileVisitor<Path>() {
                @Override public java.nio.file.FileVisitResult visitFile(Path file,BasicFileAttributes attrs) throws IOException {
                    Files.deleteIfExists(file);return java.nio.file.FileVisitResult.CONTINUE;
                }
                @Override public java.nio.file.FileVisitResult postVisitDirectory(Path dir,IOException error) throws IOException {
                    if(error!=null)throw error;
                    Files.deleteIfExists(dir);return java.nio.file.FileVisitResult.CONTINUE;
                }
            });
        } catch(IOException|SecurityException ignored) {
            // The next app launch retries any remaining files.
        }
    }
}
