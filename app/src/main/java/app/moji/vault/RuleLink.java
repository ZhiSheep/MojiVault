package app.moji.vault;

import android.app.Activity;
import android.app.Application;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.OpenableColumns;
import android.database.ContentObserver;
import android.database.Cursor;
import org.json.JSONObject;
import org.json.JSONArray;
import org.json.JSONException;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Watch the user-selected document while an activity or the notification listener is active. */
final class RuleLink implements Application.ActivityLifecycleCallbacks, SharedPreferences.OnSharedPreferenceChangeListener {
    static final ExecutorService IO=Executors.newSingleThreadExecutor();
    static final int MAX=128*1024;
    private static final long FOREGROUND_INTERVAL=20_000, BACKGROUND_INTERVAL=120_000;
    private static RuleLink instance;
    private final Context app;
    private final Handler main=new Handler(Looper.getMainLooper());
    private int active;
    private boolean listenerConnected;
    private boolean reading;
    private boolean changedDuringRead;
    private volatile String wantedUri;
    // Access the provider registration only on IO, alongside document reads.
    private String registeredUri;
    private ContentObserver observer;
    private RuleLink(Application a){app=a;}
    static void install(Application a){
        instance=new RuleLink(a);
        a.registerActivityLifecycleCallbacks(instance);
        state(a).registerOnSharedPreferenceChangeListener(instance);
    }
    static void setListenerConnected(boolean value){
        RuleLink link=instance;
        if(link!=null && link.listenerConnected!=value){
            link.listenerConnected=value;
            if(link.active==0)link.configure(value);
        }
    }
    static SharedPreferences state(Context c){return c.getSharedPreferences("rule-source",0);}

    static final class Doc {
        final JSONObject config;
        final String digest;
        Doc(JSONObject config,String digest){this.config=config;this.digest=digest;}
    }
    static Doc parse(byte[] bytes)throws Exception{
        if(bytes.length>MAX)throw new IOException("配置文件超过 128 KB");
        String text=StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes)).toString();
        if(text.startsWith("\ufeff"))text=text.substring(1);
        JSONObject config=new ConfigJson(text).parse();
        NotificationRules.validateConfig(config);
        String digest=android.util.Base64.encodeToString(MessageDigest.getInstance("SHA-256").digest(bytes),android.util.Base64.NO_WRAP);
        return new Doc(config,digest);
    }
    /** Android's JSONTokener accepts comments, unquoted names and duplicate keys. */
    private static final class ConfigJson {
        private static final java.util.regex.Pattern NUMBER=java.util.regex.Pattern.compile(
                "-?(?:0|[1-9][0-9]*)(?:\\.[0-9]+)?(?:[eE][+-]?[0-9]+)?");
        final String text;
        int pos;
        ConfigJson(String text){this.text=text;}

        JSONObject parse() throws IOException,JSONException {
            skipSpace();
            if(peek()!='{')throw invalid("配置必须是 JSON 对象");
            JSONObject result=(JSONObject)value(0);
            skipSpace();
            if(pos!=text.length())throw invalid("对象之后含有额外内容");
            return result;
        }
        private IOException invalid(String reason){return new IOException(reason+"（字符 "+(pos+1)+"）");}
        private int peek(){return pos==text.length()?-1:text.charAt(pos);}
        private boolean take(char c){if(peek()!=c)return false;pos++;return true;}
        private void skipSpace(){
            while(pos<text.length()){
                char c=text.charAt(pos);
                if(c!=' '&&c!='\t'&&c!='\r'&&c!='\n')break;
                pos++;
            }
        }
        private Object value(int depth) throws IOException,JSONException {
            skipSpace();
            int c=peek();
            if((c=='{'||c=='[')&&depth>=12)throw invalid("配置嵌套超过 12 层");
            if(take('{')){
                JSONObject object=new JSONObject();
                skipSpace();if(take('}'))return object;
                do {
                    skipSpace();String key=string();
                    if(object.has(key))throw invalid("配置包含重复字段");
                    skipSpace();if(!take(':'))throw invalid("字段名后缺少冒号");
                    object.put(key,value(depth+1));
                    skipSpace();if(take('}'))return object;
                }while(take(','));
                throw invalid("对象缺少逗号或结束括号");
            }
            if(take('[')){
                JSONArray array=new JSONArray();
                skipSpace();if(take(']'))return array;
                do {
                    array.put(value(depth+1));
                    skipSpace();if(take(']'))return array;
                }while(take(','));
                throw invalid("数组缺少逗号或结束括号");
            }
            if(c=='"')return string();
            if(text.startsWith("true",pos)){pos+=4;return true;}
            if(text.startsWith("false",pos)){pos+=5;return false;}
            if(text.startsWith("null",pos)){pos+=4;return JSONObject.NULL;}
            java.util.regex.Matcher number=NUMBER.matcher(text).region(pos,text.length());
            if(!number.lookingAt())throw invalid("无效的 JSON 值");
            String token=number.group();pos=number.end();
            // Keeping integral tokens as Integer preserves the exact schema version check.
            if(token.length()>80)throw invalid("配置数值超出支持范围");
            try{
                if(token.indexOf('.')<0&&token.indexOf('E')<0&&token.indexOf('e')<0){
                    try{return Integer.valueOf(token);}catch(NumberFormatException larger){return Long.valueOf(token);}
                }
                double n=Double.parseDouble(token);
                if(Double.isFinite(n))return n;
            }catch(NumberFormatException ignored){}
            throw invalid("配置数值超出支持范围");
        }
        private String string() throws IOException {
            if(!take('"'))throw invalid("字段名称与文本必须使用双引号");
            StringBuilder out=new StringBuilder();
            while(pos<text.length()){
                char c=text.charAt(pos++);
                if(c=='"')return out.toString();
                if(c<0x20)throw invalid("字符串含未转义的控制字符");
                if(c!='\\'){out.append(c);continue;}
                if(pos==text.length())break;
                switch(text.charAt(pos++)){
                    case '"':out.append('"');break;
                    case '\\':out.append('\\');break;
                    case '/':out.append('/');break;
                    case 'b':out.append('\b');break;
                    case 'f':out.append('\f');break;
                    case 'n':out.append('\n');break;
                    case 'r':out.append('\r');break;
                    case 't':out.append('\t');break;
                    case 'u':
                        int code=0;
                        for(int i=0;i<4;i++){
                            if(pos==text.length())throw invalid("Unicode 转义不完整");
                            int digit="0123456789abcdef".indexOf(Character.toLowerCase(text.charAt(pos++)));
                            if(digit<0)throw invalid("Unicode 转义格式无效");
                            code=(code<<4)|digit;
                        }
                        out.append((char)code);break;
                    default:throw invalid("字符串转义格式无效");
                }
            }
            throw invalid("字符串缺少结束引号");
        }
    }
    static Doc read(Context c,Uri uri)throws Exception{
        if(uri==null||!"content".equals(uri.getScheme()))throw new IOException("请通过系统文件选择器选择配置文件");
        try(InputStream in=c.getContentResolver().openInputStream(uri);ByteArrayOutputStream out=new ByteArrayOutputStream()){
            if(in==null)throw new IOException("文件暂时无法读取");
            byte[] buf=new byte[4096];int n;
            while((n=in.read(buf))!=-1){if(out.size()+n>MAX)throw new IOException("配置文件超过 128 KB");out.write(buf,0,n);}
            return parse(out.toByteArray());
        }
    }
    static String name(Context c,Uri uri){
        try(Cursor q=c.getContentResolver().query(uri,new String[]{OpenableColumns.DISPLAY_NAME},null,null,null)){
            if(q!=null&&q.moveToFirst()&&!q.isNull(0))return q.getString(0);
        }catch(RuntimeException ignored){}
        return "已选择的 JSON 文件";
    }
    private static void release(Context c,String old){if(old!=null)try{c.getContentResolver().releasePersistableUriPermission(Uri.parse(old),Intent.FLAG_GRANT_READ_URI_PERMISSION);}catch(RuntimeException ignored){}}
    static void bind(Context c,Uri uri,Doc doc,String name){
        String old=state(c).getString("uri",null);
        c.getContentResolver().takePersistableUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION);
        boolean success=false;
        try{
            NotificationRules.applyConfig(c,doc.config);
            success=state(c).edit().putString("uri",uri.toString()).putString("name",name).putString("hash",doc.digest)
                .putBoolean("enabled",true).putString("status","已应用").putLong("changed",System.currentTimeMillis()).commit();
            if(!success)throw new IllegalStateException("文件绑定未能保存");
        }finally{if(!uri.toString().equals(old)){if(success)release(c,old);else release(c,uri.toString());}}
    }
    static void unbind(Context c){String old=state(c).getString("uri",null);if(state(c).edit().clear().commit())release(c,old);}
    static void check(Context c){
        SharedPreferences p=state(c);
        String uri=p.getString("uri",null);
        if(uri==null||!p.getBoolean("enabled",false))return;
        try{
            Doc doc=read(c,Uri.parse(uri));
            if(!uri.equals(p.getString("uri",null))||!p.getBoolean("enabled",false))return;
            if(doc.digest.equals(p.getString("hash",null))){
                if(!"已应用".equals(p.getString("status","")))p.edit().putString("status","已应用").apply();
                return;
            }
            NotificationRules.applyConfig(c,doc.config);
            p.edit().putString("hash",doc.digest).putString("status","已应用").putLong("changed",System.currentTimeMillis()).apply();
        }catch(Exception ex){
            String err="文件暂不可用或格式不符，保留上次设置";
            if(!err.equals(p.getString("status","")))p.edit().putString("status",err).apply();
        }
    }
    private void updateObserver(){
        String target=wantedUri;
        if(java.util.Objects.equals(registeredUri,target))return;
        if(observer!=null){
            try{app.getContentResolver().unregisterContentObserver(observer);}catch(RuntimeException ignored){}
            observer=null;registeredUri=null;
        }
        if(target==null)return;
        ContentObserver candidate=new ContentObserver(main){
            @Override public void onChange(boolean selfChange){
                if(!target.equals(wantedUri))return;
                if(reading)changedDuringRead=true;
                else schedule(400);
            }
        };
        try{
            app.getContentResolver().registerContentObserver(Uri.parse(target),false,candidate);
            observer=candidate;registeredUri=target;
        }catch(RuntimeException ignored){/* Some SAF providers support reads only. Polling remains active. */}
    }
    private void configure(boolean checkNow){
        SharedPreferences p=state(app);
        String target=(active>0||listenerConnected)&&p.getBoolean("enabled",false)?p.getString("uri",null):null;
        if(!java.util.Objects.equals(wantedUri,target)){
            wantedUri=target;
            IO.execute(this::updateObserver);
        }
        schedule(checkNow?0:interval());
    }
    private long interval(){return active>0?FOREGROUND_INTERVAL:BACKGROUND_INTERVAL;}
    private void schedule(long delay){
        main.removeCallbacks(poll);
        if(wantedUri!=null&&!reading)main.postDelayed(poll,delay);
    }
    private final Runnable poll=this::runCheck;
    private void runCheck(){
        if(reading||wantedUri==null)return;
        reading=true;
        IO.execute(()->{
            try{if(wantedUri!=null)check(app);}
            finally{main.post(()->{
                reading=false;
                schedule(changedDuringRead?400:interval());
                changedDuringRead=false;
            });}
        });
    }
    @Override public void onSharedPreferenceChanged(SharedPreferences p,String key){
        if(key==null||"uri".equals(key)||"enabled".equals(key))configure(false);
    }
    @Override public void onActivityStarted(Activity a){if(++active==1)configure(true);}
    @Override public void onActivityStopped(Activity a){if(--active==0)configure(false);}
    @Override public void onActivityCreated(Activity a,Bundle b){}
    @Override public void onActivityResumed(Activity a){}
    @Override public void onActivityPaused(Activity a){}
    @Override public void onActivityDestroyed(Activity a){}
    @Override public void onActivitySaveInstanceState(Activity a,Bundle b){}
}
