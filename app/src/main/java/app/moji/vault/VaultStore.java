package app.moji.vault;

import android.content.Context;
import android.util.AtomicFile;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import javax.crypto.AEADBadTagException;
import javax.crypto.Cipher;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.PBEKeySpec;
import javax.crypto.spec.SecretKeySpec;

/** Authenticated vault storage. Device-bound and portable envelopes share the account schema. */
final class VaultStore {
    static final int MAX_BYTES = 16 * 1024 * 1024;
    static final int MAX_PASSWORD = 16384;
    private static final byte[] MAGIC = "MOJIVLT1".getBytes(StandardCharsets.US_ASCII);
    private static final byte[] AUTO_MAGIC = "MOJIAUT1".getBytes(StandardCharsets.US_ASCII);
    private static final int SALT = 16, NONCE = 12, TAG = 16, HEADER = MAGIC.length + SALT + NONCE;
    private static final int ITERATIONS = 600000;
    private static final SecureRandom RANDOM = new SecureRandom();

    static final class Version {
        final String id, password, source;
        final long at;
        Version(String id, String password, long at, String source) {
            this.id=id; this.password=password; this.at=at; this.source=source;
        }
    }

    static final class Account {
        final String id, service, user;
        String website = "";
        final List<Version> versions = new ArrayList<>();
        boolean favorite;
        Account(String id, String service, String user) {
            this.id=id; this.service=service; this.user=user;
        }
    }

    static final class Session implements AutoCloseable {
        private final byte[] salt;
        private final byte[] key;
        final boolean auto;
        private final byte[] sealed;
        private boolean closed;
        private Session(byte[] salt, byte[] key, byte[] sealed) {
            this.salt=salt; this.key=key; this.sealed=sealed; this.auto=sealed!=null;
        }
        private synchronized SecretKeySpec cipherKey() throws IOException {
            if(closed)throw new IOException("请重新解锁密码库");
            return new SecretKeySpec(key,"AES");
        }
        @Override public synchronized void close() { Arrays.fill(key,(byte)0); closed=true; }
    }

    private static AtomicFile file(Context c) {
        return new AtomicFile(new File(c.getNoBackupFilesDir(),"vault-v1.moji"));
    }

    static boolean exists(Context c) {
        File base=file(c).getBaseFile();
        return base.exists()||new File(base.getPath()+".bak").exists();
    }

    /** Read just the mode marker. Do not acquire the store lock on the UI thread during PBKDF2. */
    static boolean isAuto(Context c) {
        File base = file(c).getBaseFile();
        File recovery = new File(base.getPath()+".bak");
        File active = recovery.exists() ? recovery : base;
        if (!active.exists()) return true;
        try (java.io.DataInputStream in = new java.io.DataInputStream(new FileInputStream(active))) {
            byte[] marker = new byte[MAGIC.length];
            in.readFully(marker);
            return Arrays.equals(marker, AUTO_MAGIC);
        } catch (IOException e) { return false; }
    }

    private static byte[] read(Context c) throws IOException {
        AtomicFile source=file(c);
        if(!exists(c)) throw new IOException("本机还没有密码库");
        try(FileInputStream in=source.openRead()) {
            long size=in.getChannel().size();
            if(size<HEADER+TAG || size>MAX_BYTES)throw new IOException("密码库文件大小无效");
            byte[] data=new byte[(int)size];
            int position=0;
            while(position<data.length) {
                int n=in.read(data,position,data.length-position);
                if(n<0)throw new IOException("密码库文件不完整");
                position+=n;
            }
            check(data);return data;
        }
    }

    private static void check(byte[] data) throws IOException {
        if(data==null || data.length<HEADER+TAG || data.length>MAX_BYTES)
            throw new IOException("文件不是可用的墨记密码库");
        byte[] marker=Arrays.copyOf(data,MAGIC.length);
        if (Arrays.equals(marker,AUTO_MAGIC)) {
            if (data.length < HEADER+DeviceVaultKey.SEALED_SIZE+TAG) throw new IOException("密码库文件不完整");
        } else if (!Arrays.equals(marker,MAGIC)) throw new IOException("不支持的墨记备份格式");
    }

    private static byte[] random(int n) {byte[] r=new byte[n];RANDOM.nextBytes(r);return r;}

    private static Session derive(char[] password,byte[] salt) throws GeneralSecurityException {
        if(password==null || password.length==0 || password.length>1024)
            throw new GeneralSecurityException("请输入有效的主密码");
        PBEKeySpec spec=new PBEKeySpec(password,salt,ITERATIONS,256);
        try{return new Session(salt,SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded(),null);}
        finally{spec.clearPassword();}
    }

    static synchronized Session create(Context c,char[] password) throws Exception {
        if(exists(c))throw new IOException("本机已经有密码库，请使用主密码解锁");
        if(password==null || password.length<8)throw new IOException("主密码请至少使用 8 个字符");
        Session session=derive(password,random(SALT));
        try{persist(c,session,new ArrayList<>());return session;}
        catch(Exception ex){session.close();throw ex;}
    }

    private static boolean deviceFormat(byte[] data) {
        return Arrays.equals(Arrays.copyOf(data,MAGIC.length),AUTO_MAGIC);
    }

    private static Session newDevice() throws Exception {
        byte[] salt=random(SALT);
        byte[] key=random(32);
        try {
            return new Session(salt,key,DeviceVaultKey.seal(key,salt));
        } catch(Exception e) { Arrays.fill(key,(byte)0); throw e; }
    }

    private static Session access(byte[] data,char[] password) throws Exception {
        byte[] salt=Arrays.copyOfRange(data,MAGIC.length,MAGIC.length+SALT);
        if(!deviceFormat(data)) return derive(password,salt);
        byte[] sealed=Arrays.copyOfRange(data,HEADER,HEADER+DeviceVaultKey.SEALED_SIZE);
        return new Session(salt,DeviceVaultKey.open(sealed,salt),sealed);
    }

    static synchronized Session openAuto(Context c) throws Exception {
        if(!exists(c)) {
            Session fresh=newDevice();
            try { persist(c,fresh,new ArrayList<>()); return fresh; }
            catch(Exception e) { fresh.close(); throw e; }
        }
        byte[] data=read(c);
        if(!deviceFormat(data))throw new IOException("请输入主密码解锁");
        Session local=access(data,null);
        try { decrypt(data,local); return local; }
        catch(Exception e) { local.close(); throw e; }
    }

    static synchronized Session unlock(Context c,char[] password) throws Exception {
        byte[] data=read(c);
        if(deviceFormat(data))throw new IOException("访问方式已变更，请重新打开密码库");
        Session session=access(data,password);
        try{decrypt(data,session);return session;}
        catch(Exception ex){session.close();throw ex;}
    }

    /** Atomic commit switches both the encryption mode and its credentials in one file. */
    static synchronized void setPassword(Context c,char[] current,char[] next) throws Exception {
        if(next==null||next.length<8)throw new IOException("主密码请至少使用 8 个字符");
        if(!exists(c)) { try(Session created=create(c,next)) { return; } }
        byte[] data=read(c);
        try(Session old=access(data,current)) {
            List<Account> rows=decrypt(data,old);
            try(Session replacement=derive(next,random(SALT))) { persist(c,replacement,rows); }
        }
    }

    static synchronized void removePassword(Context c,char[] current) throws Exception {
        if(!exists(c)) { try(Session created=openAuto(c)) { return; } }
        byte[] data=read(c);
        try(Session old=access(data,current)) {
            List<Account> rows=decrypt(data,old);
            if(old.auto)return;
            try(Session replacement=newDevice()) { persist(c,replacement,rows); }
        }
    }

    static synchronized List<Account> list(Context c,Session session) throws Exception {
        return decrypt(read(c),session);
    }

    private static List<Account> decrypt(byte[] data,Session session) throws Exception {
        check(data);
        if(session==null)throw new IOException("请重新解锁密码库");
        if(session.auto!=deviceFormat(data)||!Arrays.equals(session.salt,Arrays.copyOfRange(data,MAGIC.length,MAGIC.length+SALT)))
            throw new IOException("密码库已变更，请重新解锁");
        Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.DECRYPT_MODE,session.cipherKey(),
                new GCMParameterSpec(128,data,MAGIC.length+SALT,NONCE));
        int headerSize=session.auto?HEADER+DeviceVaultKey.SEALED_SIZE:HEADER;
        cipher.updateAAD(data,0,headerSize);
        byte[] plain;
        try{plain=cipher.doFinal(data,headerSize,data.length-headerSize);}
        catch(AEADBadTagException invalid){throw new GeneralSecurityException("主密码不匹配，或密文已损坏");}
        try{return decode(plain);}
        finally{Arrays.fill(plain,(byte)0);}
    }

    private static byte[] encrypt(Session session,List<Account> accounts) throws Exception {
        byte[] header=new byte[session.auto?HEADER+DeviceVaultKey.SEALED_SIZE:HEADER];
        byte[] iv=random(NONCE);
        System.arraycopy(session.auto?AUTO_MAGIC:MAGIC,0,header,0,MAGIC.length);
        if(session.auto)System.arraycopy(session.sealed,0,header,HEADER,session.sealed.length);
        System.arraycopy(session.salt,0,header,MAGIC.length,SALT);
        System.arraycopy(iv,0,header,MAGIC.length+SALT,NONCE);
        Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE,session.cipherKey(),new GCMParameterSpec(128,iv));
        cipher.updateAAD(header);
        byte[] plain=encode(accounts), encrypted;
        try {
            if(plain.length>MAX_BYTES-header.length-TAG)throw new IOException("密码库已达到本机文件大小上限");
            encrypted=cipher.doFinal(plain);
        } finally {Arrays.fill(plain,(byte)0);}
        byte[] data=Arrays.copyOf(header,header.length+encrypted.length);
        System.arraycopy(encrypted,0,data,header.length,encrypted.length);
        return data;
    }

    private static void persist(Context c,Session session,List<Account> accounts) throws Exception {
        byte[] data=encrypt(session,accounts);
        writeEnvelope(c, data);
    }

    /** Plain account data is only passed to the authenticated personal archive in memory. */
    static synchronized byte[] archiveAccounts(Context c,char[] localPass) throws Exception {
        if(!exists(c))return null;
        byte[] data=read(c);
        try(Session local=access(data,localPass)){return encode(decrypt(data,local));}
    }

    static synchronized byte[] prepareArchiveRestore(Context c,byte[] accounts,char[] localPass) throws Exception {
        byte[] previous=exists(c)?read(c):null;
        if(accounts==null){
            if(previous!=null)try(Session local=access(previous,localPass)){decrypt(previous,local);}
            return previous;
        }
        List<Account> rows=decode(accounts);
        try(Session local=previous==null?newDevice():access(previous,localPass)){
            if(previous!=null)decrypt(previous,local);
            return encrypt(local,rows);
        }
    }

    static int archiveCount(byte[] plain) throws IOException { return decode(plain).size(); }
    static int previewLegacy(byte[] encrypted,char[] pass) throws Exception {
        check(encrypted);
        if(deviceFormat(encrypted))throw new IOException("设备专用文件无法作为旧版备份导入");
        byte[] salt=Arrays.copyOfRange(encrypted,MAGIC.length,MAGIC.length+SALT);
        try(Session source=derive(pass,salt)){return decrypt(encrypted,source).size();}
    }

    /** Import the old portable vault format without replacing the current password or unrelated app data. */
    static synchronized int restoreLegacy(Context c,byte[] encrypted,char[] sourcePass,char[] localPass) throws Exception {
        check(encrypted);
        if(deviceFormat(encrypted))throw new IOException("此文件是设备专用密码库，请选择带备份口令的旧版文件");
        byte[] salt=Arrays.copyOfRange(encrypted,MAGIC.length,MAGIC.length+SALT);
        try(Session source=derive(sourcePass,salt)) {
            List<Account> incoming=decrypt(encrypted,source);
            if(!exists(c)) {
                try(Session fresh=newDevice()){persist(c,fresh,incoming);}
                int count=0;for(Account a:incoming)count+=a.versions.size();return count;
            }
            byte[] previous=read(c);
            try(Session local=access(previous,localPass)) {
                List<Account> rows=decrypt(previous,local);
                HashMap<String,Account> identities=new HashMap<>();Set<String> ids=new HashSet<>();
                for(Account a:rows){identities.put(identity(a.service,a.user),a);ids.add(a.id);}
                int changes=0;
                for(Account old:incoming) {
                    Account current=identities.get(identity(old.service,old.user));
                    if(current==null) {
                        String id=ids.contains(old.id)?UUID.randomUUID().toString():old.id;
                        current=new Account(id,old.service,old.user);current.favorite=old.favorite;current.website=old.website;
                        ids.add(id);rows.add(current);identities.put(identity(current.service,current.user),current);
                    }
                    Set<String> versions=new HashSet<>();for(Version v:current.versions)versions.add(v.id);
                    for(Version v:old.versions)if(versions.add(v.id)){current.versions.add(v);changes++;}
                    if(current.versions.size()>2)current.versions.subList(1,current.versions.size()).sort((x,y)->Long.compare(y.at,x.at));
                }
                if(changes>0)persist(c,local,rows);
                return changes;
            }
        }
    }

    static synchronized byte[] localEnvelope(Context c) throws IOException { return exists(c)?read(c):null; }

    static synchronized void writeEnvelope(Context c,byte[] data) throws IOException {
        AtomicFile target=file(c);
        if(data==null){target.delete();if(exists(c))throw new IOException("未能恢复密码库状态");return;}
        check(data);
        FileOutputStream out=target.startWrite();
        try {
            out.write(data);out.getFD().sync();
            target.finishWrite(out);
        } catch(IOException | RuntimeException ex) {target.failWrite(out);throw ex;}
        // AtomicFile.finishWrite logs some commit failures internally; verify the committed bytes
        // before confirming a save or offering to remove its original screenshot.
        try(FileInputStream committed=target.openRead()){
            byte[] checkBuffer=new byte[8192];
            int position=0;
            while(position<data.length){
                int n=committed.read(checkBuffer,0,Math.min(checkBuffer.length,data.length-position));
                if(n<=0)throw new IOException("未能确认密码库已保存");
                for(int i=0;i<n;i++)if(checkBuffer[i]!=data[position+i])throw new IOException("未能确认密码库已保存");
                position+=n;
            }
            if(committed.read()!=-1)throw new IOException("未能确认密码库已保存");
        }
    }

    static String identity(String service,String user) {
        return Normalizer.normalize(service.trim(),Normalizer.Form.NFKC).toLowerCase(Locale.ROOT)+"\u0000"+user.trim();
    }

    /** Matching service + user adds a version to the existing account. */
    static synchronized String save(Context c,Session session,String id,String service,String user,
                                    String password,String website,String source) throws Exception {
        service=service.trim();user=user.trim();
        if(service.isEmpty()||service.length()>240||user.length()>500||service.indexOf('\0')>=0||user.indexOf('\0')>=0)
            throw new IOException("请填写有效的服务名与账号");
        if(password.isEmpty()||password.length()>MAX_PASSWORD)throw new IOException("密码长度应为 1 至 16384 个字符");
        String address=website==null?"":website.trim();
        if(!address.isEmpty()) {
            address=WebAddress.input(address);
            if(address==null)throw new IOException("请输入有效的网址");
        }
        List<Account> rows=list(c,session);Account account=null;
        String match=identity(service,user);
        for(Account a:rows) {
            if(id!=null && a.id.equals(id) || id==null && identity(a.service,a.user).equals(match))account=a;
        }
        if(account==null) {
            if(id!=null)throw new IOException("账号已移除，请返回列表");
            account=new Account(UUID.randomUUID().toString(),service,user);rows.add(account);
        }
        boolean serviceChanged=id!=null && !account.service.equals(service);
        if(serviceChanged) {
            String renamed=identity(service,account.user);
            for(Account other:rows)if(other!=account && identity(other.service,other.user).equals(renamed))
                throw new IOException("已存在相同名称和账号，请使用其他名称");
            // Keep the stable ID, favorites and complete password history when renaming.
            Account updated=new Account(account.id,service,account.user);
            updated.website=account.website;updated.favorite=account.favorite;updated.versions.addAll(account.versions);
            rows.set(rows.indexOf(account),updated);account=updated;
        }
        // A duplicate imported without a URL must not erase the existing account's URL.
        boolean websiteChanged=(id!=null || !address.isEmpty()) && !account.website.equals(address);
        if(websiteChanged)account.website=address;
        boolean passwordChanged=account.versions.isEmpty() || !account.versions.get(0).password.equals(password);
        if(passwordChanged)account.versions.add(0,new Version(UUID.randomUUID().toString(),password,System.currentTimeMillis(),source));
        if(passwordChanged || websiteChanged || serviceChanged)persist(c,session,rows);
        return account.id;
    }

    static synchronized void favorite(Context c,Session session,String id,boolean on) throws Exception {
        List<Account> rows=list(c,session);
        for(Account a:rows)if(a.id.equals(id)){a.favorite=on;persist(c,session,rows);return;}
        throw new IOException("账号已移除");
    }

    static synchronized void remove(Context c,Session session,String id) throws Exception {
        List<Account> rows=list(c,session);
        if(rows.removeIf(a->a.id.equals(id)))persist(c,session,rows);
    }

    private static byte[] encode(List<Account> rows) throws JSONException {
        JSONArray accounts=new JSONArray();
        for(Account a:rows) {
            JSONArray versions=new JSONArray();
            for(Version v:a.versions)versions.put(new JSONObject().put("id",v.id).put("at",v.at).put("source",v.source).put("password",v.password));
            accounts.put(new JSONObject().put("id",a.id).put("service",a.service).put("user",a.user).put("website",a.website).put("star",a.favorite).put("versions",versions));
        }
        return new JSONObject().put("schema",1).put("accounts",accounts).toString().getBytes(StandardCharsets.UTF_8);
    }

    private static String text(JSONObject o,String field,int max,boolean allowEmpty) throws JSONException {
        Object value=o.get(field);
        if(!(value instanceof String))throw new JSONException("字段类型错误");
        String s=(String)value;
        if(s.length()>max||(!allowEmpty&&s.isEmpty()))throw new JSONException("字段长度错误");
        return s;
    }

    private static List<Account> decode(byte[] plain) throws IOException {
        try {
            JSONObject root=new JSONObject(new String(plain,StandardCharsets.UTF_8));
            if(root.getInt("schema")!=1)throw new JSONException("版本错误");
            JSONArray data=root.getJSONArray("accounts");List<Account> rows=new ArrayList<>();
            Set<String> ids=new HashSet<>(),names=new HashSet<>();
            for(int i=0;i<data.length();i++) {
                JSONObject row=data.getJSONObject(i);
                Account a=new Account(text(row,"id",128,false),text(row,"service",240,false),text(row,"user",500,true));
                a.website=row.has("website")?text(row,"website",8192,true):"";
                if(!a.website.isEmpty() && WebAddress.absolute(a.website)==null)throw new JSONException("无效网址");
                if(a.service.trim().isEmpty()||a.service.indexOf('\0')>=0||a.user.indexOf('\0')>=0||
                        !ids.add(a.id)||!names.add(identity(a.service,a.user)))throw new JSONException("无效账号");
                a.favorite=row.getBoolean("star");
                JSONArray vs=row.getJSONArray("versions");
                if(vs.length()==0)throw new JSONException("缺少密码版本");
                Set<String> versions=new HashSet<>();
                for(int k=0;k<vs.length();k++) {
                    JSONObject v=vs.getJSONObject(k);
                    String id=text(v,"id",128,false);long at=v.getLong("at");
                    if(at<0||!versions.add(id))throw new JSONException("无效版本");
                    a.versions.add(new Version(id,text(v,"password",MAX_PASSWORD,false),at,text(v,"source",80,false)));
                }
                rows.add(a);
            }
            return rows;
        } catch(JSONException malformed){throw new IOException("密码库内容格式无效，原文件已保留");}
    }

    private VaultStore() {}
}
