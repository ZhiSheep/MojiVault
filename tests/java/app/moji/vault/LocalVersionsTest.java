package app.moji.vault;
import android.content.Context;
import android.content.SharedPreferences;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public final class LocalVersionsTest {
    private static void check(boolean ok, String message) { if (!ok) throw new AssertionError(message); }
    private static final class Prefs implements SharedPreferences, SharedPreferences.Editor {
        final Map<String,Object> data = new HashMap<>();
        public boolean getBoolean(String k, boolean d) { return (boolean) data.getOrDefault(k, d); }
        public String getString(String k, String d) { return (String) data.getOrDefault(k, d); }
        public Editor edit() { return this; }
        public Editor putBoolean(String k, boolean v) { data.put(k,v); return this; }
        public boolean commit() { return true; }
    }
    public static void main(String[] args) throws Exception {
        Path root=Files.createTempDirectory("moji-retention-");
        Map<String,Prefs> prefs=new HashMap<>();
        Context context=new Context() {
            public File getNoBackupFilesDir() { return root.toFile(); }
            public SharedPreferences getSharedPreferences(String name, int mode) { return prefs.computeIfAbsent(name, k->new Prefs()); }
        };
        try {
            LocalVersions versions=LocalVersions.INSTANCE;
            File dir=VpsLink.INSTANCE.personalDir(context);
            File queued=null;
            for(int n=0;n<12;n++)for(String extension:new String[]{"mojibak","mojirss"}) {
                File f=new File(dir,(1700000000000L+n)+"-"+UUID.randomUUID()+"."+extension);
                Files.write(f.toPath(),new byte[]{1});
                if(n==0 && extension.equals("mojibak"))queued=f;
            }
            File part=new File(dir,"saving.part"),other=new File(dir,"other.mojibak");
            Files.write(part.toPath(),new byte[]{1});Files.write(other.toPath(),new byte[]{1});
            Path outside=Files.write(root.resolve("external"),new byte[]{1});
            Path link=dir.toPath().resolve("1700000000999-"+UUID.randomUUID()+".mojibak");
            Files.createSymbolicLink(link,outside);
            check(!versions.enabled(context),"retention must be opt-in");
            versions.trimIfEnabled(context);
            check(versions.list(context).size()==24,"disabled retention must preserve files");
            VpsLink.INSTANCE.paired=true;
            ((Prefs) context.getSharedPreferences("upload",0)).data.put("outgoing",queued.getName());
            versions.setEnabled(context,true);
            Prefs failed=(Prefs)context.getSharedPreferences("archive-delivery",0);
            File retry=versions.list(context).stream().filter(f->f.getName().startsWith("1700000000001-") && f.getName().endsWith("mojibak")).findFirst().get();
            failed.data.put(retry.getName()+".1","failed");
            check(versions.trim(context)==2 && retry.exists(),"WebDAV retry must survive trimming");
            failed.data.clear();
            check(versions.trim(context)==1,"both types should be trimmed separately");
            check(versions.list(context).size()==21 && queued.exists(),"pending upload should be protected");
            check(part.exists() && other.exists() && Files.exists(link) && Files.exists(outside),"unrelated and symlink files must be preserved");
            try { versions.delete(context,queued.getName()); throw new AssertionError("deleted pending upload"); } catch(Exception expected) { check(expected instanceof IOException,"wrong delete error"); }
            File newest=versions.list(context).get(0); versions.delete(context,newest.getName());
            check(!newest.exists(),"selected version was not deleted");
            int before=versions.list(context).size();VpsLink.INSTANCE.broken=true;
            try { versions.trim(context); throw new AssertionError("unknown pending state must block cleanup"); } catch(Exception expected) { check(expected instanceof IOException,"wrong cleanup error"); }
            check(versions.list(context).size()==before,"cleanup after unreadable pairing deleted data");
            System.out.println("PASS: local retention, pending protection, isolation and deletion");
        } finally {
            try(var paths=Files.walk(root)) { paths.sorted(java.util.Comparator.reverseOrder()).forEach(p->{try{Files.deleteIfExists(p);}catch(IOException e){throw new RuntimeException(e);}}); }
        }
    }
}
