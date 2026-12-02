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
import android.text.TextUtils;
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
public final class InspirationActivity extends Activity {
    private static final String USER_AGENT="MojiVault/1.4 (https://github.com/ZhiSheep/MojiVault)";
    private static final String[] CATEGORIES={"Featured pictures of landscapes","Featured pictures of mountains","Featured pictures of forests","Featured pictures of sunsets","Featured pictures of architecture","Featured pictures of astronomy"};
    private final Handler main=new Handler(Looper.getMainLooper());
    private final ExecutorService io=Executors.newFixedThreadPool(2);
    private final ExecutorService backgroundWriter=Executors.newSingleThreadExecutor();
    private final OkHttpClient http=new OkHttpClient.Builder().connectTimeout(12,TimeUnit.SECONDS).readTimeout(18,TimeUnit.SECONDS).callTimeout(30,TimeUnit.SECONDS).followRedirects(false).followSslRedirects(false).build();
    private volatile Call photoCall,quoteCall;
    private volatile int generation;
    private boolean foreground,playing=true,loaded,photoLoading,lastPhotoOk,backgroundBusy;
    private ImageView picture;private TextView credit,quote,quoteFrom,status,play,backgroundButton,clearBackground;
    private String creditUrl="https://images.nasa.gov/details/as08-14-2383",quoteUrl;
    private final Runnable next=this::load;
    private static final class Photo {String thumb,link,credit;}
    private static final class Sentence {String text,source;}
    @Override protected void onCreate(Bundle state){
        super.onCreate(state);if(state!=null)playing=state.getBoolean("playing",true);
        LinearLayout root=Ui.column(this);LinearLayout bar=Ui.row(this);Ui.pad(bar,14,6,16,6);bar.setMinimumHeight(dp(60));
        ToolIcon back=new ToolIcon(this,"back",Ui.fg(this),19);back.setBackground(Glass.control(this,Ui.surface(this),24));back.setContentDescription("返回");back.setFocusable(true);back.setOnClickListener(v->finish());bar.addView(back,new LinearLayout.LayoutParams(dp(44),dp(44)));
        TextView title=Ui.label(this,"片刻",22,true);Ui.pad(title,12,0,0,0);title.setAccessibilityHeading(true);bar.addView(title,new LinearLayout.LayoutParams(0,-2,1));root.addView(bar);
        LinearLayout content=Ui.contentScroll(this,root);
        TextView eyebrow=Ui.muted(this,"给自己一点留白");eyebrow.setTextSize(14);Ui.add(content,eyebrow,4);
        FrameLayout photo=new FrameLayout(this);photo.setBackground(Ui.shape(this,Ui.raised(this),26));photo.setClipToOutline(true);
        picture=new ImageView(this);picture.setScaleType(ImageView.ScaleType.CENTER_CROP);picture.setImageResource(R.drawable.web_earthrise);picture.setContentDescription("精选图片");photo.addView(picture,new FrameLayout.LayoutParams(-1,-1));
        View shade=new View(this);shade.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,new int[]{0x00000000,0x12000000,0xb5000000}));photo.addView(shade,new FrameLayout.LayoutParams(-1,-1));
        credit=Ui.label(this,"NASA · 查看图片来源",12,true);credit.setTextColor(Color.WHITE);credit.setMaxLines(3);credit.setEllipsize(TextUtils.TruncateAt.END);Ui.pad(credit,16,20,16,14);credit.setFocusable(true);credit.setOnClickListener(v->open(creditUrl));
        FrameLayout.LayoutParams cp=new FrameLayout.LayoutParams(-1,-2,Gravity.BOTTOM);photo.addView(credit,cp);
        int screen=getResources().getConfiguration().screenWidthDp;int height=Math.max(270,Math.min(430,Math.round((screen-36)*1.04f)));
        LinearLayout.LayoutParams pp=new LinearLayout.LayoutParams(-1,dp(height));pp.topMargin=dp(18);content.addView(photo,pp);
        status=Ui.muted(this,"正在寻找图片和短句…");status.setTextSize(12);Ui.add(content,status,10);
        LinearLayout backgroundControls=Ui.row(this);
        backgroundButton=Ui.button(this,"设为时间卡片背景",false,()->changeBackground(false));backgroundControls.addView(backgroundButton,new LinearLayout.LayoutParams(0,dp(48),1));
        clearBackground=Ui.button(this,"恢复默认",false,()->changeBackground(true));LinearLayout.LayoutParams resetSize=new LinearLayout.LayoutParams(-2,dp(48));resetSize.leftMargin=dp(8);backgroundControls.addView(clearBackground,resetSize);
        clearBackground.setVisibility(TimeBackdrop.exists(this)?View.VISIBLE:View.GONE);Ui.add(content,backgroundControls,14);
        LinearLayout words=Ui.column(this);Ui.pad(words,3,8,3,5);
        TextView mark=Ui.muted(this,"一句话");mark.setTextSize(12);words.addView(mark);
        quote=Ui.label(this,"留一点空白，给新的发现。",22,true);quote.setLineSpacing(dp(6),1.08f);Ui.add(words,quote,12);
        quoteFrom=Ui.muted(this,"墨记 · 离线短句");quoteFrom.setTextSize(13);quoteFrom.setOnClickListener(v->{if(quoteUrl!=null)open(quoteUrl);});quoteFrom.setClickable(false);quoteFrom.setFocusable(false);Ui.add(words,quoteFrom,15);Ui.add(content,words,17);
        LinearLayout controls=Ui.row(this);controls.addView(Ui.button(this,"换一组",true,this::load),new LinearLayout.LayoutParams(0,dp(48),1));
        play=Ui.button(this,"",false,()->{playing=!playing;updatePlay();if(playing)schedule();else main.removeCallbacks(next);});LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,dp(48),1);p.leftMargin=dp(9);controls.addView(play,p);Ui.add(content,controls,23);updatePlay();
        TextView attribution=Ui.muted(this,"图片来自 Wikimedia Commons，短句来自一言。进入此页时联网；点击来源可查看详情。\n网络不可用时显示离线内容。");attribution.setTextSize(12);attribution.setLineSpacing(dp(3),1f);Ui.add(content,attribution,17);
        Ui.window(this,root);
    }
    private void changeBackground(boolean clear){
        if(backgroundBusy)return;
        Bitmap bitmap=null;
        if(!clear){if(!(picture.getDrawable() instanceof BitmapDrawable)){Toast.makeText(this,"图片暂时不可用",Toast.LENGTH_SHORT).show();return;}bitmap=((BitmapDrawable)picture.getDrawable()).getBitmap();}
        final Bitmap chosen=bitmap;final String author=credit.getText().toString(),source=creditUrl;
        backgroundBusy=true;backgroundButton.setEnabled(false);clearBackground.setEnabled(false);
        backgroundWriter.execute(()->{String problem=null;try{if(clear)TimeBackdrop.clear(getApplicationContext());else TimeBackdrop.save(getApplicationContext(),chosen,author,source);}
            catch(IOException|RuntimeException failure){problem="图片暂时无法保存，请重试";}final String error=problem;
            main.post(()->{if(isDestroyed()||isFinishing())return;backgroundBusy=false;backgroundButton.setEnabled(true);clearBackground.setEnabled(true);
                clearBackground.setVisibility(TimeBackdrop.exists(this)?View.VISIBLE:View.GONE);Toast.makeText(this,error==null?(clear?"已恢复默认背景":"已设为首页时间卡片背景"):error,Toast.LENGTH_SHORT).show();});
        });
    }
    private int dp(int n){return Ui.dp(this,n);}
    private void updatePlay(){if(play!=null)play.setText(playing?"暂停播放":"继续播放");if(status!=null&&lastPhotoOk&&!photoLoading)status.setText(playing?"每 30 秒更新 · 点击图片署名查看来源":"播放已暂停 · 点击图片署名查看来源");}
    private void schedule(){main.removeCallbacks(next);if(foreground&&playing&&!photoLoading)main.postDelayed(next,30_000);}
    private void cancelCalls(){Call p=photoCall,q=quoteCall;if(p!=null)p.cancel();if(q!=null)q.cancel();}
    private void load(){
        if(!foreground||io.isShutdown())return;main.removeCallbacks(next);int ticket=++generation;cancelCalls();photoLoading=true;status.setText("正在寻找图片和短句…");
        io.execute(()->loadPhoto(ticket));io.execute(()->loadSentence(ticket));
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
                JSONObject meta=info.optJSONObject("extmetadata");if(meta==null)continue;String license=metadata(meta,"LicenseShortName"),author=metadata(meta,"Artist");if(license.isEmpty())continue;
                Photo photo=new Photo();photo.thumb=thumb;photo.link=link;photo.credit=(author.isEmpty()?"Wikimedia Commons":author)+" · "+license+"  ↗";candidates.add(photo);
            }
            if(candidates.isEmpty())throw new IOException("No suitable images");Collections.shuffle(candidates);
            IOException failed=null;
            for(Photo photo:candidates.subList(0,Math.min(4,candidates.size()))){
                try{
                    byte[] data=fetch(photo.thumb,5*1024*1024,ticket,true);BitmapFactory.Options options=new BitmapFactory.Options();options.inJustDecodeBounds=true;BitmapFactory.decodeByteArray(data,0,data.length,options);
                    if(options.outWidth<1||options.outHeight<1)throw new IOException("Invalid image");int sample=1;while(options.outWidth/sample>1500||options.outHeight/sample>1800)sample*=2;
                    options.inJustDecodeBounds=false;options.inSampleSize=sample;Bitmap bitmap=BitmapFactory.decodeByteArray(data,0,data.length,options);if(bitmap==null)throw new IOException("Invalid image");
                    main.post(()->{if(!foreground||ticket!=generation||isDestroyed()){bitmap.recycle();return;}picture.setImageBitmap(bitmap);if(ValueAnimator.areAnimatorsEnabled()){picture.setAlpha(.45f);picture.animate().alpha(1f).setDuration(450).start();}creditUrl=photo.link;credit.setText(photo.credit);credit.setContentDescription("查看图片作者和授权："+photo.credit);status.setText(playing?"每 30 秒更新 · 点击图片署名查看来源":"播放已暂停 · 点击图片署名查看来源");loaded=true;lastPhotoOk=true;photoLoading=false;schedule();});return;
                }catch(IOException ex){failed=ex;if(!active(ticket))return;}
            }
            throw failed==null?new IOException("No images"):failed;
        }catch(Exception failure){main.post(()->{if(!foreground||ticket!=generation||isDestroyed())return;if(!loaded){picture.setImageResource(R.drawable.web_earthrise);creditUrl="https://images.nasa.gov/details/as08-14-2383";credit.setText("NASA · 查看图片来源  ↗");}status.setText(loaded?"图片暂时无法更新，稍后可重试":"图片暂时无法加载，已显示离线画面");lastPhotoOk=false;photoLoading=false;schedule();});}
    }
    private void loadSentence(int ticket){
        try{
            JSONObject data=new JSONObject(new String(fetch("https://v1.hitokoto.cn/?encode=json&c=i",65536,ticket,false),java.nio.charset.StandardCharsets.UTF_8));
            Sentence s=new Sentence();s.text=data.optString("hitokoto","").trim();String who=data.optString("from_who","").trim(),from=data.optString("from","").trim();
            if(s.text.isEmpty()||s.text.length()>220)throw new IOException("Invalid quote");s.source=(who.isEmpty()||who.equals("null")?"":who)+(from.isEmpty()||from.equals("null")?"":" · "+from)+"  /  一言 ↗";if(s.source.startsWith(" · "))s.source=s.source.substring(3);
            main.post(()->{if(!foreground||ticket!=generation||isDestroyed())return;quote.setText(s.text);quoteFrom.setText(s.source);quoteUrl="https://hitokoto.cn/";quoteFrom.setClickable(true);quoteFrom.setFocusable(true);});
        }catch(Exception failure){main.post(()->{if(!foreground||ticket!=generation||isDestroyed())return;quote.setText("留一点空白，给新的发现。");quoteFrom.setText("墨记 · 离线短句");quoteUrl=null;quoteFrom.setClickable(false);quoteFrom.setFocusable(false);});}
    }
    private static boolean allowed(String address,String... hosts){try{URI uri=URI.create(address);if(!"https".equalsIgnoreCase(uri.getScheme())||uri.getUserInfo()!=null||uri.getPort()!=-1)return false;for(String host:hosts)if(host.equalsIgnoreCase(uri.getHost()))return true;}catch(RuntimeException ignored){}return false;}
    private static String metadata(JSONObject meta,String key){JSONObject entry=meta.optJSONObject(key);if(entry==null)return "";String value=Html.fromHtml(entry.optString("value",""),Html.FROM_HTML_MODE_LEGACY).toString().replaceAll("\\s+"," ").trim();return value.length()>90?value.substring(0,90)+"…":value;}
    private void open(String address){if(WebAddress.absolute(address)!=null)startActivity(new Intent(this,ReaderActivity.class).putExtra(ReaderActivity.EXTRA_URL,address).putExtra(ReaderActivity.EXTRA_COLOR,Ui.bg(this)).putExtra(ReaderActivity.EXTRA_PALETTE,new int[]{Ui.surface(this),Ui.fg(this),Ui.mutedColor(this),Ui.accent(this)}).putExtra(ReaderActivity.EXTRA_STYLE,Ui.style(this)));}
    @Override protected void onResume(){super.onResume();foreground=true;if(!loaded)load();else schedule();}
    @Override protected void onPause(){foreground=false;photoLoading=false;generation++;main.removeCallbacks(next);cancelCalls();super.onPause();}
    @Override protected void onSaveInstanceState(Bundle state){state.putBoolean("playing",playing);super.onSaveInstanceState(state);}
    @Override protected void onDestroy(){generation++;main.removeCallbacks(next);cancelCalls();io.shutdownNow();backgroundWriter.shutdown();super.onDestroy();}
}
