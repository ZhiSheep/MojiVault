package app.moji.vault;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import android.os.Handler;
import android.os.Looper;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyStore;
import java.security.MessageDigest;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import org.json.JSONArray;
import org.json.JSONException;

public final class NotificationStore extends SQLiteOpenHelper {
    private static NotificationStore shared;
    private static final String ALIAS="moji.notifications.content.v1";
    private static final String RETENTION_PREF="notification-storage",RETENTION_DAYS="retention-days";
    private final Context context;
    private SecretKey contentKey;
    private long nextPrune;
    private static final Handler MAIN=new Handler(Looper.getMainLooper());
    private static final Set<Runnable> observers=new java.util.concurrent.CopyOnWriteArraySet<>();
    private static final java.util.concurrent.atomic.AtomicBoolean queued=new java.util.concurrent.atomic.AtomicBoolean();

    static synchronized NotificationStore get(Context c){
        if(shared==null)shared=new NotificationStore(c.getApplicationContext());
        return shared;
    }

    private NotificationStore(Context context){
        super(context,"notifications-v1.db",null,1);this.context=context;
        setWriteAheadLoggingEnabled(true);
    }
    /** 0 means no expiry. The default preserves the original seven-day policy. */
    static int retentionDays(Context c){
        int days=c.getSharedPreferences(RETENTION_PREF,0).getInt(RETENTION_DAYS,NotificationRetention.DEFAULT_DAYS);
        return NotificationRetention.normalize(days);
    }
    /** Call off the UI thread: shortening the period removes old content immediately. */
    static void setRetentionDays(Context c,int days){
        if(!NotificationRetention.supported(days))throw new IllegalArgumentException("不支持的保存时间");
        if(!c.getSharedPreferences(RETENTION_PREF,0).edit().putInt(RETENTION_DAYS,days).commit())
            throw new IllegalStateException("无法保存通知存储设置");
        NotificationStore store=get(c);SQLiteDatabase db=store.getWritableDatabase();db.beginTransaction();
        try{store.nextPrune=0;store.trim(db,System.currentTimeMillis());db.setTransactionSuccessful();}
        finally{db.endTransaction();}
        changed();
    }
    private long retentionCutoff(long now){
        return NotificationRetention.cutoff(now,retentionDays(context));
    }
    @Override public void onConfigure(SQLiteDatabase db){db.setForeignKeyConstraintsEnabled(true);}
    @Override public void onUpgrade(SQLiteDatabase db,int old,int next){throw new IllegalStateException("未知的通知数据库版本");}
    @Override public void onCreate(SQLiteDatabase db){
        db.execSQL("CREATE TABLE buckets(pkg TEXT NOT NULL, moment INTEGER NOT NULL, added INTEGER NOT NULL, summaries INTEGER NOT NULL, PRIMARY KEY(pkg,moment))");
        db.execSQL("CREATE INDEX bucket_time ON buckets(moment)");
        db.execSQL("CREATE TABLE records(id INTEGER PRIMARY KEY AUTOINCREMENT,pkg TEXT NOT NULL,at INTEGER NOT NULL,removed INTEGER,ad INTEGER NOT NULL DEFAULT 0)");
        db.execSQL("CREATE INDEX record_time ON records(at)");
        db.execSQL("CREATE TABLE versions(id INTEGER PRIMARY KEY,rid INTEGER NOT NULL REFERENCES records(id) ON DELETE CASCADE,at INTEGER NOT NULL,payload BLOB NOT NULL)");
        db.execSQL("CREATE INDEX version_record ON versions(rid,id)");
        db.execSQL("CREATE INDEX version_time ON versions(at,rid,id)");
        db.execSQL("CREATE TABLE active(k TEXT PRIMARY KEY,pkg TEXT NOT NULL,rid INTEGER REFERENCES records(id) ON DELETE SET NULL)");
        db.execSQL("CREATE INDEX active_record ON active(rid)");
    }

    static void watch(Runnable callback){observers.add(callback);}
    static void unwatch(Runnable callback){observers.remove(callback);}
    private static final Runnable DISPATCH=()->{queued.set(false);for(Runnable callback:observers)callback.run();};
    static void changed(){if(!observers.isEmpty()&&queued.compareAndSet(false,true))MAIN.postDelayed(DISPATCH,360);}

    private synchronized SecretKey key() throws GeneralSecurityException {
        if(contentKey!=null)return contentKey;
        try {
            KeyStore keys=KeyStore.getInstance("AndroidKeyStore");keys.load(null);
            SecretKey existing=(SecretKey)keys.getKey(ALIAS,null);
            if(existing==null){
                KeyGenerator gen=KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore");
                gen.init(new KeyGenParameterSpec.Builder(ALIAS,KeyProperties.PURPOSE_ENCRYPT|KeyProperties.PURPOSE_DECRYPT)
                        .setKeySize(256).setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                        .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build());existing=gen.generateKey();
            }
            contentKey=existing;return existing;
        }catch(java.io.IOException e){throw new GeneralSecurityException(e);}
    }
    static String identity(String systemKey){
        try{
            byte[] hash=MessageDigest.getInstance("SHA-256").digest(systemKey.getBytes(StandardCharsets.UTF_8));
            return android.util.Base64.encodeToString(hash,android.util.Base64.NO_WRAP);
        }catch(GeneralSecurityException impossible){throw new IllegalStateException(impossible);}
    }
    private static byte[] aad(long rid,long at,String pkg){return (rid+"/"+at+"/"+pkg).getBytes(StandardCharsets.UTF_8);}
    private byte[] encrypt(String value,byte[] binding) throws GeneralSecurityException{
        Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");cipher.init(Cipher.ENCRYPT_MODE,key());cipher.updateAAD(binding);
        byte[] iv=cipher.getIV();if(iv.length!=12)throw new GeneralSecurityException("不支持的随机数长度");
        byte[] encrypted=cipher.doFinal(value.getBytes(StandardCharsets.UTF_8));byte[] result=Arrays.copyOf(iv,12+encrypted.length);
        System.arraycopy(encrypted,0,result,12,encrypted.length);return result;
    }
    private String decrypt(byte[] sealed,byte[] binding) throws GeneralSecurityException{
        if(sealed==null||sealed.length<28)throw new GeneralSecurityException("密文无效");
        Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.DECRYPT_MODE,key(),new GCMParameterSpec(128,sealed,0,12));cipher.updateAAD(binding);
        return new String(cipher.doFinal(sealed,12,sealed.length-12),StandardCharsets.UTF_8);
    }
    String decryptForExport(long rid,String pkg,long at,byte[] payload) throws GeneralSecurityException{
        return decrypt(payload,aad(rid,at,pkg));
    }
    static final class Sample {
        final String k,pkg,mode,title,body; final long at; final boolean summary,ad,newEvent;
        Sample(String k,String pkg,String mode,String title,String body,long at,boolean summary,boolean ad,boolean newEvent){
            this.k=k;this.pkg=pkg;this.mode=mode;this.title=title;this.body=body;this.at=at;this.summary=summary;this.ad=ad;this.newEvent=newEvent;
        }
    }
    private void trim(SQLiteDatabase db,long now){
        if(now<nextPrune && nextPrune-now<3_600_001)return;
        // Existing databases acquire this small index on the background cleanup path,
        // rather than blocking whichever thread first opens the database.
        db.execSQL("CREATE INDEX IF NOT EXISTS active_record ON active(rid)");
        db.execSQL("CREATE INDEX IF NOT EXISTS version_time ON versions(at,rid,id)");
        long cutoff=retentionCutoff(now);
        if(cutoff!=Long.MIN_VALUE){
            db.delete("versions","at<?",new String[]{Long.toString(cutoff)});
            db.execSQL("DELETE FROM records WHERE at<? AND NOT EXISTS (SELECT 1 FROM versions WHERE versions.rid=records.id)",new Object[]{cutoff});
        }
        nextPrune=now>Long.MAX_VALUE-3_600_000?Long.MAX_VALUE:now+3_600_000;
    }
    private static void track(SQLiteDatabase db,String k,String pkg,Long rid){
        ContentValues v=new ContentValues();v.put("k",k);v.put("pkg",pkg);if(rid!=null)v.put("rid",rid);
        db.insertOrThrow("active",null,v);
    }
    private void append(SQLiteDatabase db,long rid,Sample n,String content) throws GeneralSecurityException{
        ContentValues v=new ContentValues();v.put("rid",rid);v.put("at",n.at);v.put("payload",encrypt(content,aad(rid,n.at,n.pkg)));
        db.insertOrThrow("versions",null,v);
    }
    private long createRecord(SQLiteDatabase db,Sample n,String content){
        ContentValues v=new ContentValues();v.put("pkg",n.pkg);v.put("at",n.at);v.put("ad",n.ad?1:0);
        long rid=db.insertOrThrow("records",null,v);
        try{append(db,rid,n,content);return rid;}
        catch(GeneralSecurityException e){db.delete("records","id=?",new String[]{Long.toString(rid)});failure();return 0;}
    }
    void posted(Sample n){
        if(NotificationRules.OFF.equals(n.mode))return;
        SQLiteDatabase db=getWritableDatabase();db.beginTransaction();
        try{
            trim(db,n.at);
            boolean known;long rid;
            try(Cursor c=db.rawQuery("SELECT rid FROM active WHERE k=?",new String[]{n.k})){
                known=c.moveToFirst();rid=known&&!c.isNull(0)?c.getLong(0):0;
            }
            boolean full=NotificationRules.FULL.equals(n.mode)&&!n.summary;
            String content=full?new JSONArray().put(n.title).put(n.body).toString():"";
            if(!known||n.newEvent){
                long minute=n.at/60_000*60_000;
                db.execSQL("INSERT OR IGNORE INTO buckets VALUES(?,?,0,0)",new Object[]{n.pkg,minute});
                db.execSQL("UPDATE buckets SET added=added+?,summaries=summaries+? WHERE pkg=? AND moment=?",
                        new Object[]{n.summary?0:1,n.summary?1:0,n.pkg,minute});
            }
            if(!known){
                if(full)rid=createRecord(db,n,content);
                track(db,n.k,n.pkg,rid>0?rid:null);
            }else if(rid==0&&full&&n.newEvent){
                rid=createRecord(db,n,content);
                if(rid>0){ContentValues active=new ContentValues();active.put("rid",rid);db.update("active",active,"k=?",new String[]{n.k});}
            }else if(rid>0){
                if(full)try{
                    // A new post is an event even when the sender repeats identical text.
                    // Duplicate callbacks are compared with the previous content instead.
                    if(n.newEvent)append(db,rid,n,content);
                    else try(Cursor c=db.rawQuery("SELECT at,payload FROM versions WHERE rid=? ORDER BY id DESC LIMIT 1",new String[]{""+rid})){
                        if(!c.moveToFirst()||!content.equals(decrypt(c.getBlob(1),aad(rid,c.getLong(0),n.pkg))))append(db,rid,n,content);
                    }
                }catch(GeneralSecurityException e){failure();}
                if(n.ad)db.execSQL("UPDATE records SET ad=1 WHERE id=? AND ad=0",new Object[]{rid});
            }
            db.setTransactionSuccessful();
        }finally{db.endTransaction();}
        changed();
    }
    void failure(){context.getSharedPreferences("notification-health",0).edit().putLong("errorTime",System.currentTimeMillis()).apply();changed();}
    void ended(String k,long at,boolean byListener){
        SQLiteDatabase db=getWritableDatabase();db.beginTransaction();
        try{
            db.execSQL("UPDATE records SET removed=?, ad=CASE WHEN ad=1 AND ?=1 THEN 2 ELSE ad END WHERE id=(SELECT rid FROM active WHERE k=?)",
                    new Object[]{at,byListener?1:0,k});
            db.delete("active","k=?",new String[]{k});db.setTransactionSuccessful();
        }finally{db.endTransaction();}
        changed();
    }
    // Baseline notices already present when reconnecting. Their arrival time was not observed.
    void reconcile(Map<String,String> current){
        SQLiteDatabase db=getWritableDatabase();db.beginTransaction();
        try{
            Set<String> known=new HashSet<>();
            try(Cursor c=db.rawQuery("SELECT k FROM active",null)){while(c.moveToNext())known.add(c.getString(0));}
            for(String old:known)if(!current.containsKey(old))db.delete("active","k=?",new String[]{old});
            for(Map.Entry<String,String> e:current.entrySet())if(!known.contains(e.getKey()))track(db,e.getKey(),e.getValue(),null);
            trim(db,System.currentTimeMillis());db.setTransactionSuccessful();
        }finally{db.endTransaction();}
        changed();
    }

    static final class Stats{
        int total,summaries;final int[] hours=new int[24];final Map<String,Integer> apps=new LinkedHashMap<>();
    }
    static long start(LocalDate day){return day.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli();}
    Stats stats(LocalDate day){return stats(day,"");}
    Stats stats(LocalDate day,String selectedPkg){
        Stats s=new Stats();
        boolean filtered=selectedPkg!=null&&!selectedPkg.isEmpty();
        String sql="SELECT pkg,moment,added,summaries FROM buckets WHERE moment>=? AND moment<?"+(filtered?" AND pkg=?":"")+" ORDER BY moment";
        String[] args=filtered?new String[]{""+start(day),""+start(day.plusDays(1)),selectedPkg}:new String[]{""+start(day),""+start(day.plusDays(1))};
        try(Cursor c=getReadableDatabase().rawQuery(sql,args)){
            ZoneId zone=ZoneId.systemDefault();
            while(c.moveToNext()){
                int added=c.getInt(2);s.total+=added;s.summaries+=c.getInt(3);
                if(added>0){s.hours[Instant.ofEpochMilli(c.getLong(1)).atZone(zone).getHour()]+=added;
                    String pkg=c.getString(0);s.apps.put(pkg,s.apps.getOrDefault(pkg,0)+added);}
            }
        }return s;
    }
    public static int[] todayHours(Context c){return get(c).stats(LocalDate.now()).hours;}
    public static int todayCount(Context c){return get(c).stats(LocalDate.now()).total;}
    public static int todaySources(Context c){return get(c).stats(LocalDate.now()).apps.size();}
    static final class Version{
        final long at;final String title,body;
        Version(long at,String title,String body){this.at=at;this.title=title;this.body=body;}
    }
    static final class Item{
        final long id,at,removed;final int ad;final String pkg;final Version last;
        Item(long id,String pkg,long at,long removed,int ad,Version last){this.id=id;this.pkg=pkg;this.at=at;this.removed=removed;this.ad=ad;this.last=last;}
    }
    private Version version(long rid,String pkg,long at,byte[] bytes){
        try{JSONArray a=new JSONArray(decrypt(bytes,aad(rid,at,pkg)));return new Version(at,a.getString(0),a.getString(1));}
        catch(GeneralSecurityException|JSONException e){return new Version(at,"内容暂时无法读取","");}
    }
    List<Item> items(LocalDate day,String pkg,String query,int limit){
        return items(start(day), start(day.plusDays(1)), pkg, query, limit);
    }
    List<Item> items(long from,long until,String pkg,String query,int limit){
        String low=query.trim().toLowerCase(Locale.ROOT);
        List<Item> out=new ArrayList<>();
        if(limit<=0)return out;
        long first=Math.max(from,retentionCutoff(System.currentTimeMillis()));if(first>=until)return out;
        ArrayList<String> args=new ArrayList<>();args.add(""+first);args.add(""+until);args.add(""+first);args.add(""+until);
        String where="v.at>=? AND v.at<? AND NOT EXISTS (SELECT 1 FROM versions latest WHERE latest.rid=v.rid AND latest.at>=? AND latest.at<? AND latest.id>v.id)";
        if(pkg!=null&&!pkg.isEmpty()){where+=" AND r.pkg=?";args.add(pkg);}
        String sql="SELECT r.id,r.pkg,r.at,r.removed,r.ad,v.at,v.payload FROM versions v JOIN records r ON r.id=v.rid WHERE "+where+" ORDER BY v.at DESC,v.id DESC";
        if(low.isEmpty()){sql+=" LIMIT ?";args.add(Integer.toString(limit));}
        try(Cursor c=getReadableDatabase().rawQuery(sql,args.toArray(new String[0]))){
            while(c.moveToNext()&&out.size()<limit){
                if(Thread.currentThread().isInterrupted())break;
                long id=c.getLong(0);String source=c.getString(1);
                Version last=version(id,source,c.getLong(5),c.getBlob(6));
                if(!low.isEmpty()&&!source.toLowerCase(Locale.ROOT).contains(low)&&!(last.title+" "+last.body).toLowerCase(Locale.ROOT).contains(low)
                        &&!earlierMatch(id,source,low,first,until))continue;
                out.add(new Item(id,source,c.getLong(2),c.getLong(3),c.getInt(4),last));
            }
        }return out;
    }
    private boolean earlierMatch(long id,String pkg,String term,long from,long until){
        try(Cursor v=getReadableDatabase().rawQuery("SELECT at,payload FROM versions WHERE rid=? AND at>=? AND at<? ORDER BY id DESC",new String[]{Long.toString(id),Long.toString(from),Long.toString(until)})){
            while(v.moveToNext()&&!Thread.currentThread().isInterrupted()){
                Version prior=version(id,pkg,v.getLong(0),v.getBlob(1));
                if((prior.title+" "+prior.body).toLowerCase(Locale.ROOT).contains(term))return true;
            }
        }
        return false;
    }
    static final class HistoryPage {
        final List<Version> lines=new ArrayList<>();
        long newestId;
        int offset;
        boolean hasOlder;
    }
    HistoryPage history(Item item,int offset,long newestId){
        HistoryPage page=new HistoryPage();page.offset=offset;page.newestId=newestId;
        String cutoff=Long.toString(retentionCutoff(System.currentTimeMillis()));
        if(newestId==0)try(Cursor c=getReadableDatabase().rawQuery("SELECT MAX(id) FROM versions WHERE rid=? AND at>=?",new String[]{""+item.id,cutoff})){
            if(c.moveToFirst())page.newestId=c.getLong(0);
        }
        try(Cursor c=getReadableDatabase().rawQuery("SELECT at,payload FROM versions WHERE rid=? AND id<=? AND at>=? ORDER BY id DESC LIMIT 41 OFFSET ?",
                new String[]{""+item.id,""+page.newestId,cutoff,""+offset})){
            while(c.moveToNext()){
                if(page.lines.size()==40){page.hasOlder=true;break;}
                page.lines.add(version(item.id,item.pkg,c.getLong(0),c.getBlob(1)));
            }
        }
        java.util.Collections.reverse(page.lines);return page;
    }
    Set<String> knownPackages(){
        Set<String> pkgs=new HashSet<>();
        try(Cursor c=getReadableDatabase().rawQuery("SELECT DISTINCT pkg FROM buckets",null)){while(c.moveToNext())pkgs.add(c.getString(0));}
        return pkgs;
    }
    void clearSource(String pkg){
        SQLiteDatabase db=getWritableDatabase();db.beginTransaction();
        try{String[] a={pkg};db.delete("records","pkg=?",a);db.delete("buckets","pkg=?",a);db.setTransactionSuccessful();}
        finally{db.endTransaction();}
        changed();
    }
    void prune(){SQLiteDatabase db=getWritableDatabase();db.beginTransaction();try{trim(db,System.currentTimeMillis());db.setTransactionSuccessful();}finally{db.endTransaction();}}
}
