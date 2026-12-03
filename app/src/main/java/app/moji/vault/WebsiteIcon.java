package app.moji.vault;

import android.app.Activity;
import android.content.Context;
import android.content.ContextWrapper;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.AtomicFile;
import android.util.LruCache;
import android.widget.ImageView;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.lang.ref.WeakReference;
import java.net.InetAddress;
import java.net.Proxy;
import java.net.UnknownHostException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import okhttp3.Dns;
import okhttp3.HttpUrl;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;

/** Fetch public site icons from their own origins without exposing saved page paths. */
final class WebsiteIcon {
    private static final long EXPIRES=7L*24*60*60*1000,RETRY=5L*60*1000;
    private static final int MAX_IMAGE=256*1024,MAX_HTML=128*1024,MAX_FILES=128;
    private static final Handler MAIN=new Handler(Looper.getMainLooper());
    private static final ThreadPoolExecutor WORK=new ThreadPoolExecutor(3,3,30,TimeUnit.SECONDS,new ArrayBlockingQueue<>(64));
    static {WORK.allowCoreThreadTimeOut(true);}
    private static final Object LOCK=new Object();
    private static final Map<String,List<Binding>> RUNNING=new LinkedHashMap<>();
    private static final LruCache<String,Long> FAILURES=new LruCache<>(128),MEMORY_TIMES=new LruCache<>(128);
    private static final LruCache<String,Bitmap> MEMORY=new LruCache<String,Bitmap>(2*1024*1024){
        @Override protected int sizeOf(String key,Bitmap value){return value.getAllocationByteCount();}
    };
    private static final Pattern LINK=Pattern.compile("(?is)<link\\b[^>]{0,2048}>");
    private static final Pattern ATTR=Pattern.compile("(?i)(?:^|\\s)(rel|href)\\s*=\\s*(?:\"([^\"]*)\"|'([^']*)'|([^\\s>]+))");
    private static final Dns PUBLIC_DNS=host->{
        List<InetAddress> resolved=Dns.SYSTEM.lookup(host),allowed=new ArrayList<>();
        for(InetAddress address:resolved)if(SiteIconAddress.isPublic(address))allowed.add(address);
        if(allowed.isEmpty())throw new UnknownHostException("No public address");return allowed;
    };
    private static final OkHttpClient HTTP=new OkHttpClient.Builder().proxy(Proxy.NO_PROXY).dns(PUBLIC_DNS)
            .followRedirects(false).followSslRedirects(false).connectTimeout(3,TimeUnit.SECONDS)
            .readTimeout(3,TimeUnit.SECONDS).callTimeout(4,TimeUnit.SECONDS).build();
    private WebsiteIcon(){}
    private static final class Token {volatile boolean cancelled;}
    private static final class Binding {
        final WeakReference<ImageView> target;final Token token;final Runnable success;
        Binding(ImageView target,Token token,Runnable success){this.target=new WeakReference<>(target);this.token=token;this.success=success;}
    }

    /** The target initially has no bitmap; invoke success only when a fresh icon is shown. */
    static void bind(ImageView target,String pageUrl,Runnable success){
        cancel(target);Token token=new Token();target.setTag(R.id.website_icon_request,token);target.setImageDrawable(null);target.setBackground(null);target.setPadding(0,0,0,0);
        HttpUrl origin=origin(pageUrl);if(origin==null)return;String key=origin.toString();
        Bitmap cached=MEMORY.get(key);Long cachedAt=MEMORY_TIMES.get(key);
        if(cached!=null&&cachedAt!=null&&SystemClock.elapsedRealtime()<cachedAt){apply(new Binding(target,token,success),cached);return;}
        Binding binding=new Binding(target,token,success);
        synchronized(LOCK){
            Long failed=FAILURES.get(key);if(failed!=null&&SystemClock.elapsedRealtime()-failed<RETRY)return;
            List<Binding> listeners=RUNNING.get(key);if(listeners!=null){listeners.add(binding);return;}
            listeners=new ArrayList<>();listeners.add(binding);RUNNING.put(key,listeners);
            Context app=target.getContext().getApplicationContext();
            try{WORK.execute(()->load(app,origin,key));}catch(java.util.concurrent.RejectedExecutionException full){RUNNING.remove(key);}
        }
    }
    /** Prevent a discarded row or paused page from starting further network requests. */
    static void cancel(ImageView target){
        Object tag=target.getTag(R.id.website_icon_request);if(tag instanceof Token)((Token)tag).cancelled=true;
        target.setTag(R.id.website_icon_request,null);
    }
    private static boolean interested(String key){
        synchronized(LOCK){List<Binding> bindings=RUNNING.get(key);if(bindings==null)return false;
            return active(bindings);}
    }
    private static boolean active(List<Binding> bindings){
        if(bindings!=null)for(Binding binding:bindings)if(!binding.token.cancelled&&binding.target.get()!=null)return true;return false;
    }
    private static HttpUrl origin(String text){
        String normalized=WebAddress.absolute(text);if(normalized==null)return null;
        HttpUrl url=HttpUrl.parse(normalized);if(url==null)return null;String host=url.host().toLowerCase(Locale.ROOT);
        // Do not probe private or numeric hosts, including IPv6 literals.
        if(host.indexOf(':')>=0||host.matches("[0-9.]+")||host.equals("localhost")||host.endsWith(".localhost")
                ||host.endsWith(".local")||host.endsWith(".internal")||host.endsWith(".home.arpa"))return null;
        return url.newBuilder().encodedPath("/").query(null).fragment(null).username("").password("").build();
    }
    private static void load(Context context,HttpUrl origin,String key){
        List<Binding> group;synchronized(LOCK){group=RUNNING.get(key);}if(group==null)return;
        try{
            for(;;){
                List<Binding> batch;synchronized(LOCK){if(RUNNING.get(key)!=group)return;batch=new ArrayList<>(group);}
                Bitmap bitmap=null;boolean stale=false;
                try{if(active(batch)){bitmap=readCached(context,key,false);if(bitmap==null&&interested(key)){Bitmap previous=readCached(context,key,true);
                            if(previous!=null){bitmap=previous;stale=true;deliverCurrent(key,previous);}
                            Bitmap fresh=fetchIcon(origin,key);if(fresh!=null){bitmap=fresh;stale=false;writeCached(context,key,bitmap);}}}}
                catch(RuntimeException ignored){/* Keep the default icon if the site or decoder fails. */}
                Bitmap result=bitmap;boolean old=stale;List<Binding> bindings;
                synchronized(LOCK){
                    if(RUNNING.get(key)!=group)return;
                    // A new row may bind after all rows in this batch were cancelled. Retry it
                    // in the same worker instead of turning cancellation into a cached failure.
                    if(result==null&&!active(batch)&&active(group))continue;
                    bindings=RUNNING.remove(key);
                    if(result==null){if(active(bindings))FAILURES.put(key,SystemClock.elapsedRealtime());}
                    else{FAILURES.remove(key);MEMORY.put(key,result);MEMORY_TIMES.put(key,SystemClock.elapsedRealtime()+(old?RETRY:EXPIRES));}
                }
                if(result!=null&&bindings!=null)MAIN.post(()->{for(Binding binding:bindings)apply(binding,result);});return;
            }
        }finally{synchronized(LOCK){if(RUNNING.get(key)==group)RUNNING.remove(key);}}
    }
    private static void deliverCurrent(String key,Bitmap bitmap){
        List<Binding> bindings;synchronized(LOCK){List<Binding> existing=RUNNING.get(key);bindings=existing==null?null:new ArrayList<>(existing);}
        if(bindings!=null)MAIN.post(()->{for(Binding binding:bindings)apply(binding,bitmap);});
    }
    private static void apply(Binding binding,Bitmap bitmap){
        ImageView view=binding.target.get();if(view==null||binding.token.cancelled||view.getTag(R.id.website_icon_request)!=binding.token||!alive(view.getContext()))return;
        addContrastIfNeeded(view,bitmap);view.setImageBitmap(bitmap);if(binding.success!=null)binding.success.run();
    }
    private static boolean alive(Context context){
        while(context instanceof ContextWrapper&&!(context instanceof Activity))context=((ContextWrapper)context).getBaseContext();
        return !(context instanceof Activity)||!((Activity)context).isDestroyed()&&!((Activity)context).isFinishing();
    }
    private static void addContrastIfNeeded(ImageView view,Bitmap image){
        int w=image.getWidth(),h=image.getHeight(),seen=0,dark=0,bright=0,transparent=0;
        for(int y=0;y<h;y+=Math.max(1,h/16))for(int x=0;x<w;x+=Math.max(1,w/16)){
            int pixel=image.getPixel(x,y);if(Color.alpha(pixel)<80){transparent++;continue;}
            seen++;double l=Color.luminance(pixel);if(l<.20)dark++;if(l>.80)bright++;
        }
        if(seen==0||transparent==0){view.setBackground(null);view.setPadding(0,0,0,0);return;}
        boolean light=Color.luminance(Ui.surface(view.getContext()))>.45;
        int fill=!light&&dark*10>=seen*8?0xfff2f2f2:light&&bright*10>=seen*8?0xff303030:Color.TRANSPARENT;
        if(fill!=Color.TRANSPARENT){view.setBackground(Ui.shape(view.getContext(),fill,6));int p=Ui.dp(view.getContext(),2);view.setPadding(p,p,p,p);}
        else{view.setBackground(null);view.setPadding(0,0,0,0);}
    }
    private static Bitmap fetchIcon(HttpUrl origin,String key){
        long until=SystemClock.elapsedRealtime()+9000;
        for(String path:new String[]{"/favicon.ico","/favicon.png"}){
            Bitmap icon=fetchImage(origin.resolve(path),until,key);if(icon!=null)return icon;
        }
        byte[] root=fetch(origin,MAX_HTML,until,true,key);if(root!=null){
            String html=new String(root,StandardCharsets.UTF_8);Matcher tags=LINK.matcher(html);int candidates=0;HttpUrl manifest=null;
            while(tags.find()&&candidates<3){
                Matcher attrs=ATTR.matcher(tags.group());String rel="",href="";
                while(attrs.find()){String v=attrs.group(2)!=null?attrs.group(2):attrs.group(3)!=null?attrs.group(3):attrs.group(4);
                    if("rel".equalsIgnoreCase(attrs.group(1)))rel=v;else href=v;}
                List<String> relations=Arrays.asList(rel.toLowerCase(Locale.ROOT).trim().split("\\s+"));if(href.isEmpty())continue;
                boolean isIcon=relations.contains("icon")||relations.contains("apple-touch-icon")||relations.contains("apple-touch-icon-precomposed");
                if(isIcon){candidates++;Bitmap inline=inlineIcon(href);if(inline!=null)return inline;
                    HttpUrl candidate=sameOrigin(origin,href);Bitmap icon=fetchImage(candidate,until,key);if(icon!=null)return icon;}
                else if(relations.contains("manifest")&&manifest==null)manifest=sameOrigin(origin,href);
            }
            if(manifest!=null){byte[] json=fetch(manifest,MAX_HTML,until,false,key);if(json!=null)try{
                org.json.JSONArray icons=new org.json.JSONObject(new String(json,StandardCharsets.UTF_8)).optJSONArray("icons");
                if(icons!=null)for(int i=0;i<Math.min(icons.length(),4);i++){
                    org.json.JSONObject entry=icons.optJSONObject(i);if(entry==null)continue;String src=entry.optString("src","");
                    Bitmap inline=inlineIcon(src);if(inline!=null)return inline;Bitmap icon=fetchImage(sameOrigin(origin,src),until,key);if(icon!=null)return icon;
                }
            }catch(org.json.JSONException ignored){}}
        }
        return fetchImage(origin.resolve("/apple-touch-icon.png"),until,key);
    }
    private static HttpUrl sameOrigin(HttpUrl origin,String href){
        HttpUrl candidate=origin.resolve(href.replace("&amp;","&"));
        if(candidate==null||!candidate.scheme().equals(origin.scheme())||!candidate.host().equals(origin.host())||candidate.port()!=origin.port()
                ||!candidate.username().isEmpty()||!candidate.password().isEmpty())return null;
        return candidate.newBuilder().query(null).fragment(null).build();
    }
    private static Bitmap inlineIcon(String source){
        if(source==null||source.length()>24*1024)return null;String prefix="data:image/svg+xml;base64,";
        if(!source.regionMatches(true,0,prefix,0,prefix.length()))return null;
        try{byte[] bytes=android.util.Base64.decode(source.substring(prefix.length()),android.util.Base64.DEFAULT);return SiteIconVisibility.usable(SafeSvgIcon.decode(bytes));}
        catch(IllegalArgumentException invalid){return null;}
    }
    private static Bitmap fetchImage(HttpUrl url,long until,String key){
        byte[] bytes=fetch(url,MAX_IMAGE,until,false,key);if(bytes==null)return null;Bitmap bitmap=SiteIconDecoder.decode(bytes);
        return bitmap==null?SiteIconVisibility.usable(SafeSvgIcon.decode(bytes)):bitmap;
    }
    private static byte[] fetch(HttpUrl url,int limit,long until,boolean prefixOnly,String key){
        if(url==null||!interested(key)||SystemClock.elapsedRealtime()>=until)return null;
        Request request=new Request.Builder().url(url).header("User-Agent","MojiVault/1.5").header("Accept","image/*,text/html;q=0.8,application/manifest+json;q=0.7").build();
        try(Response response=HTTP.newCall(request).execute()){
            if(!response.isSuccessful())return null;ResponseBody body=response.body();if(body==null||!prefixOnly&&body.contentLength()>limit)return null;
            try(InputStream in=body.byteStream();ByteArrayOutputStream out=new ByteArrayOutputStream()){
                byte[] buf=new byte[8192];int n,total=0;while((n=in.read(buf))!=-1){if(!interested(key)||SystemClock.elapsedRealtime()>=until)return null;
                    if(total+n>limit){if(!prefixOnly)return null;out.write(buf,0,limit-total);break;}out.write(buf,0,n);total+=n;if(prefixOnly&&total==limit)break;}return out.toByteArray();}
        }catch(IOException|RuntimeException unavailable){return null;}
    }
    private static File cacheFile(Context context,String key){
        try{byte[] digest=MessageDigest.getInstance("SHA-256").digest(key.getBytes(StandardCharsets.UTF_8));StringBuilder name=new StringBuilder();
            for(byte b:digest)name.append(String.format(Locale.ROOT,"%02x",b&255));return new File(new File(context.getCacheDir(),"website-icons"),name+".png");}
        catch(java.security.NoSuchAlgorithmException impossible){throw new IllegalStateException(impossible);}
    }
    private static Bitmap readCached(Context context,String key,boolean allowExpired){
        File f=cacheFile(context,key);if(!f.isFile()||f.length()>MAX_IMAGE||!allowExpired&&System.currentTimeMillis()-f.lastModified()>EXPIRES)return null;
        try(FileInputStream in=new FileInputStream(f);ByteArrayOutputStream out=new ByteArrayOutputStream()){
            byte[] buffer=new byte[4096];int n,total=0;while((n=in.read(buffer))!=-1){total+=n;if(total>MAX_IMAGE)return null;out.write(buffer,0,n);}
            return SiteIconDecoder.decode(out.toByteArray());
        }catch(IOException|RuntimeException unavailable){return null;}
    }
    private static void writeCached(Context context,String key,Bitmap bitmap){
        File file=cacheFile(context,key),directory=file.getParentFile();if(directory==null||(!directory.isDirectory()&&!directory.mkdirs()))return;
        AtomicFile atomic=new AtomicFile(file);FileOutputStream output=null;
        try{output=atomic.startWrite();if(!bitmap.compress(Bitmap.CompressFormat.PNG,100,output))throw new IOException("Image encode failed");atomic.finishWrite(output);output=null;
            File[] files=directory.listFiles((dir,name)->name.matches("[0-9a-f]{64}\\.png"));if(files!=null&&files.length>MAX_FILES){Arrays.sort(files,Comparator.comparingLong(File::lastModified));
                for(int i=0;i<files.length-MAX_FILES;i++)new AtomicFile(files[i]).delete();}
        }catch(IOException|RuntimeException ignored){if(output!=null)atomic.failWrite(output);}
    }
}
