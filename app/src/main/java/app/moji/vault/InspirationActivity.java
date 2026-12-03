package app.moji.vault;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.BitmapDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Html;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import okhttp3.Call;
import okhttp3.HttpUrl;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;

/** A foreground-only image and poetry page, with bounded downloads and source attribution. */
public final class InspirationActivity extends MojiActivity {
    private static final String USER_AGENT="MojiVault/1.4 (https://github.com/ZhiSheep/MojiVault)";
    private static final String[] CATEGORIES={"Featured pictures of landscapes","Featured pictures of mountains","Featured pictures of forests","Featured pictures of sunsets","Featured pictures of architecture","Featured pictures of astronomy"};
    private final Handler main=new Handler(Looper.getMainLooper());
    private final ExecutorService io=Executors.newFixedThreadPool(2);
    private final ExecutorService cacheIO=Executors.newSingleThreadExecutor();
    private final ExecutorService backgroundWriter=Executors.newSingleThreadExecutor();
    private final OkHttpClient http=new OkHttpClient.Builder().connectTimeout(5,TimeUnit.SECONDS).readTimeout(8,TimeUnit.SECONDS).callTimeout(12,TimeUnit.SECONDS).followRedirects(false).followSslRedirects(false).build();
    private volatile Call photoCall,quoteCall;
    private volatile int generation;
    private int onlineTicket=-1,failedTicket=-1,cacheRequestedTicket=-1,cacheCount,offlineFailures;
    private long retryAfter;
    private boolean foreground,playing=true,loaded,photoLoading,lastPhotoOk,backgroundBusy;
    private InspirationScreen screen;
    private String creditUrl="https://images.nasa.gov/details/as08-14-2383",quoteUrl;
    private final Runnable next=()->advance(false);
    private static final class Photo {String thumb,link,credit;}
    private static final class Sentence {String text,source;}
    @Override protected void onCreate(Bundle state){
        super.onCreate(state);if(state!=null)playing=state.getBoolean("playing",true);
        FrameLayout root=new FrameLayout(this);
        screen=new InspirationScreen(this,()->open(creditUrl),()->{if(quoteUrl!=null)open(quoteUrl);},
                ()->changeBackground(false),()->changeBackground(true),this::load,
                ()->{playing=!playing;updatePlay();if(playing)schedule();else main.removeCallbacks(next);},
                TimeBackdrop.exists(this),playing);
        root.addView(screen.getView(),new FrameLayout.LayoutParams(-1,-1));
        Ui.window(this,root);updatePlay();
    }
    private void changeBackground(boolean clear){
        if(backgroundBusy)return;
        Bitmap bitmap=null;
        if(!clear){bitmap=screen.getCurrentBitmap();if(bitmap==null)bitmap=BitmapFactory.decodeResource(getResources(),R.drawable.web_earthrise);
            if(bitmap==null||bitmap.isRecycled()){Toast.makeText(this,"图片暂时不可用",Toast.LENGTH_SHORT).show();return;}}
        final Bitmap chosen=bitmap;final String author=screen.getCredit(),source=creditUrl;
        backgroundBusy=true;screen.setBackgroundBusy(true);
        backgroundWriter.execute(()->{String problem=null;try{if(clear)TimeBackdrop.clear(getApplicationContext());else TimeBackdrop.save(getApplicationContext(),chosen,author,source);}
            catch(IOException|RuntimeException failure){problem="图片暂时无法保存，请重试";}final String error=problem;
            main.post(()->{if(isDestroyed()||isFinishing())return;backgroundBusy=false;screen.setBackgroundBusy(false);
                screen.setCanClear(TimeBackdrop.exists(this));Toast.makeText(this,error==null?(clear?"已恢复默认背景":"已设为首页时间卡片背景"):error,Toast.LENGTH_SHORT).show();});
        });
    }
    private void updatePlay(){if(screen!=null)screen.setPlaying(playing);updateStatus();}
    private void updateStatus(){
        if(screen==null)return;
        if(photoLoading)screen.setStatus("正在更新…");
        else if(lastPhotoOk)screen.setStatus(playing?"已更新 · 自动播放":"已更新 · 已暂停");
        else screen.setStatus(cacheCount>0?"暂无法更新 · 缓存 "+cacheCount+" 张":loaded?"暂无法更新 · 保留当前图片":"暂无法更新 · 默认图片");
    }
    private void schedule(){main.removeCallbacks(next);if(foreground&&playing&&!photoLoading)main.postDelayed(next,30_000);}
    private void cancelCalls(){Call p=photoCall,q=quoteCall;if(p!=null)p.cancel();if(q!=null)q.cancel();}
    private void load(){advance(true);}
    private void advance(boolean forceNetwork){
        if(!foreground||io.isShutdown())return;main.removeCallbacks(next);int ticket=++generation;cancelCalls();photoLoading=true;updateStatus();
        if(!loaded||!lastPhotoOk)showCached(ticket,creditUrl);
        else main.postDelayed(()->{if(foreground&&!isDestroyed()&&ticket==generation&&onlineTicket!=ticket&&cacheRequestedTicket!=ticket)showCached(ticket,creditUrl);},800);
        if(!forceNetwork&&!lastPhotoOk&&android.os.SystemClock.elapsedRealtime()<retryAfter){photoLoading=false;updateStatus();schedule();return;}
        io.execute(()->loadPhoto(ticket));io.execute(()->loadSentence(ticket));
    }
    private void displayPhoto(Bitmap bitmap,String source,String label){
        creditUrl=source;screen.setPhoto(bitmap,label);loaded=true;
    }
    private void showCached(int ticket,String previous){
        if(cacheIO.isShutdown())return;cacheRequestedTicket=ticket;android.content.Context app=getApplicationContext();
        cacheIO.execute(()->{
            List<MomentCache.Entry> entries=MomentCache.list(app);int size=entries.size(),start=0;
            for(int i=0;i<size;i++)if(entries.get(i).source.equals(previous)){start=(i+1)%size;break;}
            MomentCache.Picture found=null;for(int n=0;n<size;n++){found=MomentCache.load(app,entries.get((start+n)%size));if(found!=null)break;}
            MomentCache.Picture result=found;int remaining=MomentCache.list(app).size();
            main.post(()->{
                if(!foreground||ticket!=generation||isDestroyed()||isFinishing()||onlineTicket==ticket){if(result!=null)result.bitmap.recycle();return;}
                cacheCount=result!=null?remaining:0;if(result!=null)displayPhoto(result.bitmap,result.source,result.credit);
                if(failedTicket==ticket)lastPhotoOk=false;updateStatus();
            });
        });
    }
    private void rememberPhoto(byte[] bytes,String label,String source){
        if(cacheIO.isShutdown())return;android.content.Context app=getApplicationContext();
        cacheIO.execute(()->{try{MomentCache.remember(app,bytes,label,source);int count=MomentCache.list(app).size();
                main.post(()->{if(!isDestroyed()){cacheCount=count;updateStatus();}});
            }catch(IOException|RuntimeException ignored){/* A full or unavailable cache must not hide the displayed image. */}});
    }
    private boolean active(int ticket){return ticket==generation&&!Thread.currentThread().isInterrupted();}
    private Request request(String url){return new Request.Builder().url(url).header("User-Agent",USER_AGENT).header("Accept","*/*").build();}
    private byte[] fetch(String url,int max,int ticket,boolean image) throws IOException {
        if(!active(ticket))throw new IOException("Cancelled");Call call=http.newCall(request(url));if(image)photoCall=call;else quoteCall=call;
        if(!active(ticket)){call.cancel();throw new IOException("Cancelled");}
        try(Response response=call.execute()){
            if(!response.isSuccessful())throw new IOException("HTTP "+response.code());ResponseBody b=response.body();if(b==null||b.contentLength()>max)throw new IOException("Response too large");
            try(InputStream in=b.byteStream();ByteArrayOutputStream out=new ByteArrayOutputStream()){byte[] buf=new byte[8192];int read,total=0;while((read=in.read(buf))!=-1){total+=read;if(total>max||!active(ticket))throw new IOException("Response too large or cancelled");out.write(buf,0,read);}return out.toByteArray();}
        }
    }
    private void loadPhoto(int ticket){
        try{
            String category=CATEGORIES[new Random().nextInt(CATEGORIES.length)];
            HttpUrl url=new HttpUrl.Builder().scheme("https").host("commons.wikimedia.org").addPathSegment("w").addPathSegment("api.php")
                .addQueryParameter("action","query").addQueryParameter("generator","categorymembers").addQueryParameter("gcmtitle","Category:"+category)
                .addQueryParameter("gcmtype","file").addQueryParameter("gcmlimit","60").addQueryParameter("prop","imageinfo").addQueryParameter("iiprop","url|extmetadata|size")
                .addQueryParameter("iiurlwidth","1200").addQueryParameter("format","json").addQueryParameter("formatversion","2").build();
            JSONObject json=new JSONObject(new String(fetch(url.toString(),1024*1024,ticket,true),java.nio.charset.StandardCharsets.UTF_8));
            JSONArray pages=json.getJSONObject("query").getJSONArray("pages");List<Photo> candidates=new ArrayList<>();
            for(int i=0;i<pages.length();i++){
                JSONObject page=pages.optJSONObject(i);if(page==null)continue;String name=page.optString("title","").toLowerCase(Locale.ROOT);
                if(!(name.endsWith(".jpg")||name.endsWith(".jpeg")||name.endsWith(".png")||name.endsWith(".webp")))continue;
                JSONArray infos=page.optJSONArray("imageinfo");if(infos==null||infos.length()==0)continue;JSONObject info=infos.optJSONObject(0);if(info==null)continue;
                int width=info.optInt("width"),height=info.optInt("height");if(width<600||height<400||width/(double)height<.7||width/(double)height>2.7)continue;
                String thumb=info.optString("thumburl",""),link=info.optString("descriptionurl","");if(!allowed(thumb,"upload.wikimedia.org","thumb.wikimedia.org")||!allowed(link,"commons.wikimedia.org"))continue;
                JSONObject meta=info.optJSONObject("extmetadata");if(meta==null)continue;String license=metadata(meta,"LicenseShortName"),author=metadata(meta,"Artist");if(license.isEmpty()||license.length()>80||author.isEmpty()||author.length()>140)continue;
                Photo photo=new Photo();photo.thumb=thumb;photo.link=link;photo.credit=author+" · "+license+" · 已缩放/裁剪";candidates.add(photo);
            }
            if(candidates.isEmpty())throw new IOException("No suitable images");Collections.shuffle(candidates);
            IOException failed=null;
            for(Photo photo:candidates.subList(0,Math.min(4,candidates.size()))){
                try{
                    byte[] data=fetch(photo.thumb,5*1024*1024,ticket,true);BitmapFactory.Options options=new BitmapFactory.Options();options.inJustDecodeBounds=true;BitmapFactory.decodeByteArray(data,0,data.length,options);
                    if(options.outWidth<1||options.outHeight<1)throw new IOException("Invalid image");int sample=1;while(options.outWidth/sample>1500||options.outHeight/sample>1800)sample*=2;
                    options.inJustDecodeBounds=false;options.inSampleSize=sample;Bitmap bitmap=BitmapFactory.decodeByteArray(data,0,data.length,options);if(bitmap==null)throw new IOException("Invalid image");
                    main.post(()->{if(!foreground||ticket!=generation||isDestroyed()){bitmap.recycle();return;}
                        onlineTicket=ticket;displayPhoto(bitmap,photo.link,photo.credit);rememberPhoto(data,photo.credit,photo.link);
                        lastPhotoOk=true;offlineFailures=0;retryAfter=0;photoLoading=false;updateStatus();schedule();});return;
                }catch(IOException ex){failed=ex;if(!active(ticket))return;}
            }
            throw failed==null?new IOException("No images"):failed;
        }catch(Exception failure){main.post(()->{if(!foreground||ticket!=generation||isDestroyed())return;
            failedTicket=ticket;lastPhotoOk=false;photoLoading=false;offlineFailures=Math.min(offlineFailures+1,4);
            retryAfter=android.os.SystemClock.elapsedRealtime()+Math.min(300_000L,30_000L*(1L<<offlineFailures));
            if(cacheRequestedTicket!=ticket)showCached(ticket,creditUrl);
            updateStatus();schedule();});}
    }
    private void loadSentence(int ticket){
        try{
            JSONObject data=new JSONObject(new String(fetch("https://v1.hitokoto.cn/?encode=json&c=i",65536,ticket,false),java.nio.charset.StandardCharsets.UTF_8));
            Sentence s=new Sentence();s.text=data.optString("hitokoto","").trim();String who=data.optString("from_who","").trim(),from=data.optString("from","").trim();
            if(s.text.isEmpty()||s.text.length()>220)throw new IOException("Invalid quote");
            String author=who.isEmpty()||who.equals("null")?"":who,work=from.isEmpty()||from.equals("null")?"":from;
            String origin=author.isEmpty()?work:work.isEmpty()?author:author+" · "+work;s.source=origin.isEmpty()?"来自一言":origin+" · 一言";
            main.post(()->{if(!foreground||ticket!=generation||isDestroyed())return;quoteUrl="https://hitokoto.cn/";screen.setQuote(s.text,s.source,true);});
        }catch(Exception failure){main.post(()->{if(!foreground||ticket!=generation||isDestroyed()||quoteUrl!=null)return;
            screen.setQuote("留一点空白，给新的发现。","墨记 · 离线短句",false);});}
    }
    private static boolean allowed(String address,String... hosts){try{URI uri=URI.create(address);if(!"https".equalsIgnoreCase(uri.getScheme())||uri.getUserInfo()!=null||uri.getPort()!=-1)return false;for(String host:hosts)if(host.equalsIgnoreCase(uri.getHost()))return true;}catch(RuntimeException ignored){}return false;}
    private static String metadata(JSONObject meta,String key){JSONObject entry=meta.optJSONObject(key);if(entry==null)return "";return Html.fromHtml(entry.optString("value",""),Html.FROM_HTML_MODE_LEGACY).toString().replaceAll("\\s+"," ").trim();}
    private void open(String address){WebOpener.open(this,address);}
    @Override protected void onResume(){super.onResume();foreground=true;if(!loaded)load();else{updateStatus();schedule();}}
    @Override protected void onPause(){foreground=false;photoLoading=false;generation++;main.removeCallbacks(next);cancelCalls();super.onPause();}
    @Override protected void onSaveInstanceState(Bundle state){state.putBoolean("playing",playing);super.onSaveInstanceState(state);}
    @Override protected void onDestroy(){generation++;main.removeCallbacks(next);cancelCalls();io.shutdownNow();cacheIO.shutdown();backgroundWriter.shutdown();super.onDestroy();}
}
