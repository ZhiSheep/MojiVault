package app.moji.vault;

import android.app.Instrumentation;
import android.content.ContextWrapper;
import android.content.SharedPreferences;
import java.security.KeyStore;
import java.security.cert.CertificateFactory;
import javax.net.ssl.*;
import java.util.concurrent.TimeUnit;
import android.content.Context;
import android.os.Bundle;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.*;
import java.util.*;
import okhttp3.*;
import org.json.*;

public final class VpsContractTest extends Instrumentation {
    private String host,certificate;
    private boolean networkOnly;
    private static final String TOKEN="fixture-device-token";
    private static final char[] PASS="disposable-archive-pass".toCharArray(), MASTER="disposable-vault-pass".toCharArray();
    private static void check(boolean value,String error){if(!value)throw new AssertionError(error);}
    private static void phase(String value){android.util.Log.i("MojiVpsTest",value);}
    interface Task {void run() throws Exception;}
    private static void fails(Task task,Class<?> type) throws Exception {
        try { task.run(); } catch(Exception e){check(type.isInstance(e),"wrong exception "+e);return;}
        throw new AssertionError("expected failure "+type);
    }
    private static boolean contains(byte[] data,String needle){return new String(data,StandardCharsets.ISO_8859_1).contains(needle);}
    @Override public void onCreate(Bundle args){
        super.onCreate(args);host=args.getString("fixtureHost");certificate=args.getString("fixtureCertificate");
        networkOnly="network".equals(args.getString("suite"));start();
    }
    @Override public void onStart(){
        Bundle result=new Bundle();
        try{
            check(android.os.Process.myUid()/100000>0,"disposable emulator profile required");
            OkHttpClient http=fixtureTransport(certificate);
            phase("Checking loopback TLS and one-time pairing");
            VpsClient api=new VpsClient(host,TOKEN,http);
            fails(()->new VpsClient(host,TOKEN,new OkHttpClient.Builder().proxy(java.net.Proxy.NO_PROXY).build()).snapshots(),SSLException.class);
            fails(()->new VpsClient("http://moji.test","",http),IllegalArgumentException.class);
            fails(()->new VpsClient("https://a@moji.test/path","",http),IllegalArgumentException.class);
            check(new VpsClient(host,"",http).pair("fixture-code").equals(TOKEN),"pair response");
            fails(()->new VpsClient(host,"",http).pair("fixture-code"),VpsHttpError.class);
            phase("Checking local version retention and upload protection");
            checkLocalVersions(new IsolatedContext(getTargetContext()));
            phase("Checking legacy vault import on a fresh device");
            checkLegacyVault(new IsolatedContext(getTargetContext()),new IsolatedContext(getTargetContext()));
            phase("Seeding isolated current-format app data");
            Context c=new IsolatedContext(getTargetContext());resetStores();seed(c,!networkOnly);
            File dir=new File(c.getCacheDir(),"vps-test-"+UUID.randomUUID());check(dir.mkdir(),"temp");
            File archive=new File(dir,"app.mojibak");PersonalArchive a=PersonalArchive.INSTANCE;
            a.export(c,archive,PASS,MASTER);
            byte[] cipher=Files.readAllBytes(archive.toPath());
            byte[] changed=cipher.clone();changed[changed.length-1]^=1;
            if(!networkOnly) checkLocal(c,dir,archive,cipher,changed);
            phase("Checking snapshot history, offline retry and conflicts");
            SubscriptionStore store=SubscriptionStore.get(c);
            SubscriptionStore.Snapshot s=store.load(YearMonth.now(),LocalDate.now());
            DavConnection link=new DavConnection(host,UUID.randomUUID().toString(),TOKEN); link.persist(c,"vps-pair");
            check(!c.getSharedPreferences("vps-pair",0).getString("cipher","").contains(TOKEN) && VpsLink.INSTANCE.connection(c).secret.equals(TOKEN),"device-encrypted credential");
            String offlineOrigin="https://127.0.0.1:1";
            SharedPreferences sync=VpsLink.INSTANCE.prefs(c,link);
            VpsDeviceState device=new VpsDeviceState(sync,api);
            VpsDeviceState offline=new VpsDeviceState(sync,new VpsClient(offlineOrigin,TOKEN,http));
            fails(()->offline.upload(archive),IOException.class);
            check(!sync.contains("base") && archive.getName().equals(sync.getString("outgoing","")),"offline write retained");
            File otherPending=new File(dir,"other-pending");Files.write(otherPending.toPath(),new byte[]{1});
            fails(()->device.upload(otherPending),IOException.class);
            check(archive.getName().equals(sync.getString("outgoing","")),"new upload must not replace unresolved retry");
            VpsClient bad=new VpsClient(host,TOKEN,http.newBuilder().addInterceptor(chain->chain.proceed(chain.request().newBuilder().header("X-Fixture-Fault","hash").build())).build());
            String id=api.upload(archive,"none");check(api.upload(archive,"none").equals(id),"idempotent upload");
            SnapshotVersion item=api.snapshots().get(0);
            check(!VpsLink.INSTANCE.prefs(c,link).contains("base"),"list must not advance write baseline");
            File copy=new File(dir,"download");api.download(item,copy);check(Arrays.equals(cipher,Files.readAllBytes(copy.toPath())),"download exact bytes");
            fails(()->bad.download(item,copy),IllegalArgumentException.class);
            File newer=new File(dir,"changed");Files.write(newer.toPath(),changed);
            fails(()->api.upload(newer,"none"),VpsConflict.class);
            check(api.snapshots().get(0).getId().equals(id),"stale write preserved head");
            device.upload(archive);check(id.equals(sync.getString("base","")) && !sync.contains("outgoing"),"acknowledged retry");
            String another=api.upload(newer,id);
            fails(()->device.upload(archive),VpsConflict.class);
            check(api.snapshots().get(0).getId().equals(another) && sync.getString("base","").equals(id) && sync.contains("outgoing"),"listing and conflict preserve baseline and server");
            api.push("complete-fcm-token");api.push(null);
            phase("Checking reminder scheduling, notification card and opt-out");
            Instant now=Instant.now();ZoneId zone=ZoneId.systemDefault();JSONArray events=VpsLink.INSTANCE.events(c,now,zone);
            check(events.length()>0&&events.length()<=256,"upcoming capacity");
            JSONObject first=events.getJSONObject(0);
            localNotification(c,sync,first.getString("id"));
            check(first.length()==2 && first.getString("id").matches("[A-Za-z0-9._-]{1,128}") && first.getLong("due_at")>now.getEpochSecond(),"wire privacy");
            String paidId="sub."+s.plans.get(0).id+"."+s.payments.get(0).date;
            check(!events.toString().contains(paidId+"\""),"paid occurrence omitted");
            api.reminders(7,events);api.reminders(7,events);
            try {api.reminders(6,events);throw new AssertionError("stale reminder");}catch(Exception e){check(e instanceof VpsConflict && ((VpsConflict)e).getRevision()==7,"revision conflict");}
            fails(()->api.reminders(7,new JSONArray()),VpsConflict.class);
            fails(()->offline.reminders("fixture-fcm",events),IOException.class);
            device.reminders("fixture-fcm",events);check(sync.getLong("revision",0)==8,"recover local revision from server 409");
            store.deletePlan(s.plans.get(0).id);JSONArray none=VpsLink.INSTANCE.events(c,now,zone);
            check(none.length()==0,"removed plan no longer pushed");device.reminders(null,none);check(sync.getLong("revision",0)==9,"delete replaces reminders");
            File rss=new File(dir,"rss.mojirss");api.fetchRss(rss,PASS);check(!contains(Files.readAllBytes(rss.toPath()),"fixture-only-feed"),"rss encrypted");
            phase("Checking RSS staging and full WebDAV restores");
            fails(()->api.stageRss(rss,"wrong-pass".toCharArray()),IOException.class);
            api.stageRss(rss,PASS);
            fails(()->bad.fetchRss(new File(dir,"invalid-rss"),PASS),IllegalArgumentException.class);
            check(!new File(dir,"invalid-rss").exists(),"bad RSS must be discarded");
            for(boolean isRss:new boolean[]{false,true}){
                String ext=isRss?"mojirss":"mojibak";File input=isRss?rss:archive;
                WebDavClient web=new WebDavClient(host+"/dav/","fixture","pass",isRss?BackupCipher.RSS_WIRE_LIMIT:BackupCipher.APP_LIMIT,ext,http);
                String version=web.uploadFile(input);check(web.list().size()==1 && web.list().contains(version),"WebDAV version/filter");
                File fetched=new File(dir,"from-dav."+ext);web.downloadFile(version,fetched);
                check(VpsClient.Companion.fileHash(input).equals(VpsClient.Companion.fileHash(fetched)),"WebDAV byte round trip");
                if(isRss)api.stageRss(fetched,PASS);else {
                    a.restore(c,fetched,PASS,MASTER,false);
                    check(NotesStore.count(c)==1 && store.load(YearMonth.now(),LocalDate.now()).plans.size()==1,"WebDAV full restore");
                }
            }
            // Start with new private directories and no password vault. The backup passphrase is sufficient.
            Context fresh=new IsolatedContext(getTargetContext());
            phase("Restoring historical VPS version into new private storage");
            resetStores();
            SharedPreferences freshPrefs=fresh.getSharedPreferences("new-device",0);
            new VpsDeviceState(freshPrefs,api).restore(fresh,item,copy,PASS,new char[0]);
            check(id.equals(freshPrefs.getString("base","")) && !freshPrefs.contains("outgoing"),"explicit historical restore baseline");
            check(DateRecords.get(fresh).all(LocalDate.now()).size()==1 && Bookmarks.count(fresh)==1 && NotesStore.count(fresh)==1,"VPS full restore on fresh device data");
            try(VaultStore.Session vault=VaultStore.openAuto(fresh)){
                VaultStore.Account account=VaultStore.list(fresh,vault).get(0);
                check(account.versions.size()==2,"portable vault without source credentials");
                check("https://accounts.example.org/".equals(account.website),"website survives portable restore");
            }
            result.putString("result","PASS: "+(networkOnly ? "" : "local archive, tamper, rollback and replay; ")+"TLS, pairing, offline, conflicts, reminders, WebDAV and VPS full restores, RSS stage");
            finish(-1,result);
        } catch(Throwable e){ result.putString("failure",android.util.Log.getStackTraceString(e));finish(0,result); }
    }
    private static void checkLocal(Context c,File dir,File archive,byte[] cipher,byte[] changed)throws Exception {
        try(VaultStore.Session v=VaultStore.unlock(c,MASTER)){
            VaultStore.Account account=VaultStore.list(c,v).get(0);
            check(account.versions.size()==2,"website-only edit must not add password history");
            check("https://accounts.example.org/".equals(account.website),"saved website");
            check(VaultSearch.identity("accounts.example.org",account)>0,"website search");
        }
        phase("Checking archive integrity, restore and rollback");
        PersonalArchive a=PersonalArchive.INSTANCE;
        for(String sensitive:Arrays.asList("body-vps-fixture","private-web-memo","second-password","private-subscription","accounts.example.org"))
            check(!contains(cipher,sensitive),"plaintext in archive");
        NotesStore.get(c).save(0,null,"new note","later","工作","","second-note");
        fails(()->a.restore(c,archive,"wrong-key-123".toCharArray(),MASTER,false),IOException.class);
        fails(()->a.restore(c,archive,PASS,"wrong-key-123".toCharArray(),false),Exception.class);
        File corrupted=new File(dir,"broken");Files.write(corrupted.toPath(),changed);
        fails(()->a.restore(c,corrupted,PASS,MASTER,false),IOException.class);
        check(NotesStore.count(c)==2 && a.rollbacks(c).isEmpty(),"failure must not mutate data or start restore");
        a.restore(c,archive,PASS,MASTER,false);
        check(NotesStore.count(c)==1 && Bookmarks.count(c)==1 && DateRecords.get(c).all(LocalDate.now()).size()==1,"restored personal rows");
        SubscriptionStore.Snapshot s=SubscriptionStore.get(c).load(YearMonth.now(),LocalDate.now());
        check(s.plans.size()==1 && s.wallets.size()==1 && s.payments.size()==1,"full linked subscription data");
        check("private-note".equals(s.plans.get(0).note),"plan fields");
        try(VaultStore.Session v=VaultStore.unlock(c,MASTER)){
            VaultStore.Account account=VaultStore.list(c,v).get(0);
            check(account.versions.get(0).password.equals("second-password"),"restore preserved master and history");
            check("https://accounts.example.org/".equals(account.website),"restored account website");
        }
        File prior=a.rollbacks(c).get(0);
        a.restore(c,prior,new char[0],MASTER,true);
        check(NotesStore.count(c)==2,"rollback");
        // Crash journal replay uses authenticated, device-bound data; a second startup is a no-op.
        File journal=new File(prior.getParentFile(),"restore.pending");
        Files.copy(prior.toPath(),journal.toPath()); PersonalArchive.recover(c); PersonalArchive.recover(c);
        check(!journal.exists() && NotesStore.count(c)==2,"restart recovery");
        Files.write(journal.toPath(),new byte[]{0});
        Files.write(new File(prior.getParentFile(),"restore.previous").toPath(),prior.getName().getBytes(StandardCharsets.UTF_8));
        a.recoverPrevious(c);check(!journal.exists() && NotesStore.count(c)==2,"recover from damaged intent with retained complete version");
    }
    private void checkLocalVersions(Context c)throws Exception {
        File dir=VpsLink.INSTANCE.personalDir(c);
        File pending=null;
        for(int i=0;i<12;i++)for(String ext:Arrays.asList("mojibak","mojirss")){
            File f=new File(dir,(1700000000000L+i)+"-"+UUID.randomUUID()+"."+ext);
            Files.write(f.toPath(),new byte[]{1});
            if(i==0 && ext.equals("mojibak"))pending=f;
        }
        File part=new File(dir,"saving-test.part"), other=new File(dir,"other.mojibak");
        Files.write(part.toPath(),new byte[]{1});Files.write(other.toPath(),new byte[]{1});
        File rollback=new File(c.getNoBackupFilesDir(),"personal-versions/before-protected.local");
        check(rollback.getParentFile().mkdirs(),"rollback directory");Files.write(rollback.toPath(),new byte[]{1});
        DavConnection link=new DavConnection(host,UUID.randomUUID().toString(),TOKEN);link.persist(c,"vps-pair");
        VpsLink.INSTANCE.prefs(c,link).edit().putString("outgoing",pending.getName()).commit();
        LocalVersions versions=LocalVersions.INSTANCE;
        check(!versions.enabled(c),"retention is opt-in");
        versions.setEnabled(c,true);
        check(versions.trim(c)==3,"trim both types while protecting queued upload");
        check(versions.list(c).size()==21 && pending.exists(),"10 per type plus protected upload");
        check(part.exists() && other.exists() && rollback.exists(),"unrelated files must not be removed");
        final File queued=pending;
        fails(()->versions.delete(c,queued.getName()),IOException.class);
        File newest=versions.list(c).get(0);versions.delete(c,newest.getName());
        check(!newest.exists(),"delete selected local archive");
        c.getSharedPreferences("vps-pair",0).edit().putString("cipher","invalid").commit();
        int before=versions.list(c).size();
        fails(()->versions.trim(c),Exception.class);
        check(versions.list(c).size()==before,"unknown upload status must prevent cleanup");
    }
    private static void checkLegacyVault(Context source,Context fresh)throws Exception {
        try(VaultStore.Session old=VaultStore.create(source,MASTER)) {
            String id=VaultStore.save(source,old,null,"Legacy","account","first-password","","manual");
            VaultStore.save(source,old,id,"Legacy","account","second-password","","manual");
        }
        byte[] portable=VaultStore.localEnvelope(source);
        check(VaultStore.restoreLegacy(fresh,portable,MASTER,new char[0])==2,"import legacy vault into a new device");
        try(VaultStore.Session now=VaultStore.openAuto(fresh)) {
            VaultStore.Account account=VaultStore.list(fresh,now).get(0);
            check(account.versions.size()==2 && account.versions.get(0).password.equals("second-password"),"legacy passwords on new device");
        }
        check(VaultStore.restoreLegacy(fresh,portable,MASTER,new char[0])==0,"legacy import should be repeatable");
    }
    private static void resetStores()throws Exception{
        for(Class<?> type:new Class<?>[]{SubscriptionStore.class,NotesStore.class,DateRecords.class,Bookmarks.class}){
            java.lang.reflect.Field instance=type.getDeclaredField("instance");
            instance.setAccessible(true);
            android.database.sqlite.SQLiteOpenHelper helper=(android.database.sqlite.SQLiteOpenHelper)instance.get(null);
            if(helper!=null)helper.close();
            instance.set(null,null);
        }
    }
    private static void localNotification(Context c,SharedPreferences sync,String event)throws Exception{
        android.app.NotificationManager manager=c.getSystemService(android.app.NotificationManager.class);
        SharedPreferences push=RemotePush.INSTANCE.preferences(c);
        Class<?> message=Class.forName("com.google.firebase.messaging.RemoteMessage");
        Class<?> builder=Class.forName(message.getName()+"$Builder");
        Object data=builder.getConstructor(String.class).newInstance("disposable-test-device");
        java.lang.reflect.Method field=builder.getMethod("addData",String.class,String.class);
        field.invoke(data,"kind","subscription_reminder");field.invoke(data,"event_id",event);
        field.invoke(data,"title","private-subscription");field.invoke(data,"body","private-value");
        Object example=builder.getMethod("build").invoke(data);
        java.lang.reflect.Method post=RemotePush.class.getDeclaredMethod("post",Context.class,message);
        push.edit().putBoolean("enabled",true).commit();
        try {
            post.invoke(RemotePush.INSTANCE,c,example);
            check(Arrays.stream(manager.getActiveNotifications()).noneMatch(n->event.equals(n.getTag())),"subscription reminders require separate opt-in");
            sync.edit().putBoolean("send",true).commit();
            post.invoke(RemotePush.INSTANCE,c,example);post.invoke(RemotePush.INSTANCE,c,example);
            android.service.notification.StatusBarNotification[] active=manager.getActiveNotifications();
            long deadline=android.os.SystemClock.elapsedRealtime()+10000;
            while(Arrays.stream(active).noneMatch(n->event.equals(n.getTag())) && android.os.SystemClock.elapsedRealtime()<deadline){
                android.os.SystemClock.sleep(100);active=manager.getActiveNotifications();
            }
            check(Arrays.stream(active).filter(n->event.equals(n.getTag())).count()==1,"one card per occurrence");
            android.app.Notification n=Arrays.stream(active).filter(item->event.equals(item.getTag())).findFirst().get().getNotification();
            check("moji_subscriptions".equals(n.getChannelId()) && n.contentIntent!=null && "订阅到期提醒".contentEquals(n.extras.getCharSequence(android.app.Notification.EXTRA_TITLE)),"subscription channel, generic title and navigation");
        } finally {manager.cancel(event,0);sync.edit().remove("send").commit();push.edit().clear().commit();}
    }
    private static OkHttpClient fixtureTransport(String cert)throws Exception{
        KeyStore trust=KeyStore.getInstance(KeyStore.getDefaultType());trust.load(null);
        byte[] der=android.util.Base64.decode(cert,android.util.Base64.DEFAULT);
        trust.setCertificateEntry("fixture",CertificateFactory.getInstance("X.509").generateCertificate(new ByteArrayInputStream(der)));
        TrustManagerFactory tm=TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());tm.init(trust);
        X509TrustManager manager=(X509TrustManager)tm.getTrustManagers()[0];
        SSLContext tls=SSLContext.getInstance("TLS");tls.init(null,new TrustManager[]{manager},null);
        return new OkHttpClient.Builder().proxy(java.net.Proxy.NO_PROXY).sslSocketFactory(tls.getSocketFactory(),manager)
            .followRedirects(false).retryOnConnectionFailure(false).connectTimeout(5,TimeUnit.SECONDS).build();
    }
    private static void seed(Context c,boolean manualVault)throws Exception{
        NotesStore.get(c).save(0,null,"fixture note","body-vps-fixture","工作","标签","first-note");
        Bookmarks.get(c).save(0,null,"https://example.org/fixture","收藏","资料","标签","private-web-memo");
        DateRecords.get(c).save(0,null,"纪念日",LocalDate.of(2027,3,1),-1,0,"备注","clock","",1,UUID.randomUUID().toString(),2);
        SubscriptionStore store=SubscriptionStore.get(c);
        long wallet=store.saveWallet(new SubscriptionMath.Wallet(0,"fixture-wallet","CNY",6000,6000L,"wallet",false));
        long plan=store.savePlan(new SubscriptionMath.Plan(0,"private-subscription","card",999,"CNY",999L,LocalDate.now().plusDays(2),SubscriptionMath.Cycle.MONTHLY,wallet,null,"private-note"));
        store.setPaid(plan,LocalDate.now().plusDays(2),true);
        try(VaultStore.Session v=manualVault ? VaultStore.create(c,MASTER) : VaultStore.openAuto(c)){
            String id=VaultStore.save(c,v,null,"fixture-service","local-user","first-password","","fixture");
            VaultStore.save(c,v,id,"fixture-service","local-user","second-password","example.org","fixture");
            VaultStore.save(c,v,id,"fixture-service","local-user","second-password","accounts.example.org","fixture");
        }
    }
    private static final class IsolatedContext extends ContextWrapper {
        final File dir;
        IsolatedContext(Context base){super(base);dir=new File(base.getCacheDir(),"vps-fixture-"+UUID.randomUUID());check(dir.mkdir(),"sandbox");}
        public Context getApplicationContext(){return this;}
        public File getDatabasePath(String name){return new File(dir,name);}
        public File getNoBackupFilesDir(){return dir;}
        public File getCacheDir(){return dir;}
        public SharedPreferences getSharedPreferences(String n,int m){return super.getSharedPreferences(dir.getName()+"-"+n,m);}
    }
}
