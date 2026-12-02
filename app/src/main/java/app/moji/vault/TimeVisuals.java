package app.moji.vault;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.UriPermission;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.ImageDecoder;
import android.graphics.Paint;
import android.graphics.Rect;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;

import java.io.IOException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Small local event illustrations; photos stay in the user's document provider. */
final class TimeVisuals {
    static final String[] ICONS={"art-gift","art-heart","art-work","art-travel","art-read","art-life","clock","calendar-days","heart","gift","star","briefcase","credit-card","globe","music-2","coffee","plane"};
    static final String[] LABELS={"生日","纪念","工作","旅行","学习","生活","时间","日期","纪念","礼物","重要","工作","会员","旅行","音乐","生活","出行"};
    private static final String[] MINIMAL={"gift","heart","briefcase","plane","book-open","coffee"};
    private static final String OWNED="time-photo-grants";
    private static final ExecutorService IMAGES=Executors.newFixedThreadPool(2);
    private static final Handler MAIN=new Handler(Looper.getMainLooper());
    private static final LruCache<String,Bitmap> CACHE=new LruCache<String,Bitmap>(8*1024*1024){
        @Override protected int sizeOf(String key,Bitmap bitmap){return bitmap.getAllocationByteCount();}
    };
    private static Bitmap illustrations;
    private TimeVisuals(){}
    static boolean validIcon(String name){for(String icon:ICONS)if(icon.equals(name))return true;return false;}
    static String label(String icon){for(int i=0;i<ICONS.length;i++)if(ICONS[i].equals(icon))return LABELS[i];return LABELS[0];}
    private static int illustration(String icon){for(int i=0;i<6;i++)if(ICONS[i].equals(icon))return i;return -1;}
    private static synchronized Bitmap sheet(Context context){
        if(illustrations==null){BitmapFactory.Options options=new BitmapFactory.Options();options.inSampleSize=2;illustrations=BitmapFactory.decodeResource(context.getResources(),R.drawable.time_art_sheet,options);}
        return illustrations;
    }
    private static final class Illustration extends View {
        private final int index;private Bitmap sheet;private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
        private final Rect src=new Rect(),dst=new Rect();
        Illustration(Activity activity,int index){
            super(activity);this.index=index;Context app=activity.getApplicationContext();
            IMAGES.execute(()->{Bitmap decoded=sheet(app);MAIN.post(()->{sheet=decoded;invalidate();});});
        }
        @Override protected void onDraw(Canvas canvas){
            if(sheet==null)return;int w=sheet.getWidth()/3,h=sheet.getHeight()/2,x=(index%3)*w,y=(index/3)*h;
            src.set(x+1,y+1,x+w-1,y+h-1);dst.set(0,0,getWidth(),getHeight());canvas.drawBitmap(sheet,src,dst,paint);
        }
    }
    static View badge(Activity activity,String icon,String image,int size){
        boolean minimal=Ui.style(activity)==1;FrameLayout box=new FrameLayout(activity);
        box.setBackground(Ui.shape(activity,minimal&&(image==null||image.isEmpty())?android.graphics.Color.TRANSPARENT:Ui.raised(activity),15));box.setClipToOutline(true);
        box.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        int category=illustration(icon);View fallback=category>=0&&!minimal?new Illustration(activity,category):
                new ToolIcon(activity,category>=0?MINIMAL[category]:validIcon(icon)?icon:"clock",Ui.fg(activity),Math.round(size*.48f));
        box.addView(fallback,new FrameLayout.LayoutParams(-1,-1));
        if(image==null||image.isEmpty())return box;
        ImageView picture=new ImageView(activity);picture.setScaleType(ImageView.ScaleType.CENTER_CROP);box.addView(picture,new FrameLayout.LayoutParams(-1,-1));
        Bitmap existing=CACHE.get(image);if(existing!=null){picture.setImageBitmap(existing);fallback.setVisibility(View.INVISIBLE);return box;}
        Context app=activity.getApplicationContext();int target=Ui.dp(activity,128);
        IMAGES.execute(()->{try{
            ImageDecoder.Source source=ImageDecoder.createSource(app.getContentResolver(),Uri.parse(image));
            Bitmap bitmap=ImageDecoder.decodeBitmap(source,(decoder,info,src)->{
                int width=info.getSize().getWidth(),height=info.getSize().getHeight();float scale=Math.min(1f,(float)target/Math.max(width,height));
                decoder.setTargetSize(Math.max(1,Math.round(width*scale)),Math.max(1,Math.round(height*scale)));decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
            });
            CACHE.put(image,bitmap);MAIN.post(()->{picture.setImageBitmap(bitmap);fallback.setVisibility(View.INVISIBLE);});
        }catch(IOException|RuntimeException ignored){/* The original document may have been moved or access revoked. */}});
        return box;
    }
    static void persist(Context context,String value){
        if(value.isEmpty())return;Uri uri=Uri.parse(value);boolean existing=false;
        for(UriPermission permission:context.getContentResolver().getPersistedUriPermissions())if(permission.isReadPermission()&&permission.getUri().equals(uri)){existing=true;break;}
        context.getContentResolver().takePersistableUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION);
        if(!existing)context.getSharedPreferences(OWNED,0).edit().putBoolean(value,true).apply();
    }
    static void releaseIfUnused(Context context,String value){
        try{
            if(value==null||value.isEmpty()||!context.getSharedPreferences(OWNED,0).getBoolean(value,false)||DateRecords.get(context).usesImage(value))return;
            context.getContentResolver().releasePersistableUriPermission(Uri.parse(value),Intent.FLAG_GRANT_READ_URI_PERMISSION);
            context.getSharedPreferences(OWNED,0).edit().remove(value).apply();CACHE.remove(value);
        }catch(RuntimeException ignored){/* A revoked provider or a failed cleanup must not undo a saved record. */}
    }
}
