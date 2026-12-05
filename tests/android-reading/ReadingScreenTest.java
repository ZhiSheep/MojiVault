package test.moji.reading;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.media.ExifInterface;
import android.net.Uri;
import android.os.Bundle;
import android.os.ParcelFileDescriptor;
import android.util.LruCache;
import android.view.accessibility.AccessibilityNodeInfo;
import java.io.FileInputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Disposable-device UI fixtures; no sample reading data is included in the app. */
public final class ReadingScreenTest extends Instrumentation {
    @Override public void onCreate(Bundle args){super.onCreate(args);start();}
    private static void expect(boolean ok,String reason){if(!ok)throw new AssertionError(reason);}
    private static Field field(Class<?> type,String name)throws Exception{Field f=type.getDeclaredField(name);f.setAccessible(true);return f;}
    private static void state(ClassLoader loader,Object target,String name,Object value)throws Exception{
        Object state=field(target.getClass(),name+"$delegate").get(target);
        loader.loadClass("androidx.compose.runtime.MutableState").getMethod("setValue",Object.class).invoke(state,value);
    }
    private AccessibilityNodeInfo node(String text){
        return find(getUiAutomation().getRootInActiveWindow(),text,0);
    }
    private static AccessibilityNodeInfo find(AccessibilityNodeInfo node,String text,int depth){
        if(node==null||depth>30)return null;
        if(node.getText()!=null&&node.getText().toString().contains(text))return node;
        if(node.getContentDescription()!=null&&node.getContentDescription().toString().contains(text))return node;
        for(int i=0;i<node.getChildCount();i++){AccessibilityNodeInfo result=find(node.getChild(i),text,depth+1);if(result!=null)return result;}
        return null;
    }
    private boolean waitFor(String text,long ms)throws Exception{
        long until=android.os.SystemClock.elapsedRealtime()+ms;
        do{if(node(text)!=null)return true;Thread.sleep(500);}while(android.os.SystemClock.elapsedRealtime()<until);
        return node(text)!=null;
    }
    private void click(String text)throws Exception{
        AccessibilityNodeInfo item=node(text);expect(item!=null,"missing control: "+text);
        for(int i=0;i<5&&item!=null;i++,item=item.getParent())if(item.isClickable()&&item.performAction(AccessibilityNodeInfo.ACTION_CLICK))return;
        throw new AssertionError("cannot click: "+text);
    }
    private void screenshot(String filename)throws Exception{
        try(ParcelFileDescriptor pipe=getUiAutomation().executeShellCommand("screencap -p /sdcard/Download/"+filename);
            FileInputStream stream=new FileInputStream(pipe.getFileDescriptor())){byte[] bytes=new byte[256];while(stream.read(bytes)!=-1){}}
    }
    private static void describe(AccessibilityNodeInfo node,StringBuilder text,int depth){
        if(node==null||depth>30||text.length()>3000)return;
        if(node.getText()!=null)text.append('[').append(node.getText()).append(']');
        if(node.getContentDescription()!=null)text.append('{').append(node.getContentDescription()).append('}');
        for(int i=0;i<node.getChildCount();i++)describe(node.getChild(i),text,depth+1);
    }
    @Override public void onStart(){
        Context context=getTargetContext();SharedPreferences privacy=context.getSharedPreferences("privacy",0);
        boolean had=privacy.contains("secure-window"),previous=privacy.getBoolean("secure-window",true);
        Activity screen=null;Bundle result=new Bundle();int code=0;
        try {
            privacy.edit().putBoolean("secure-window",false).commit();
            Intent intent=new Intent().setClassName(context,"app.moji.vault.ContentHubActivity").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            screen=startActivitySync(intent);final Activity view=screen;ClassLoader loader=context.getClassLoader();
            Class<?> bookType=loader.loadClass("app.moji.vault.ReadingBook");
            Constructor<?> bookCtor=bookType.getConstructor(String.class,String.class,String.class,String.class,String.class,boolean.class,boolean.class,long.class);
            List<Object> books=new ArrayList<>();
            for(int i=0;i<5;i++)books.add(bookCtor.newInstance("fixture-"+i,"示例书籍 "+(i+1),"作者","https://img.qq.com/fixture-"+i,"",false,false,0L));
            Class<?> covers=loader.loadClass("app.moji.vault.ContentCovers");
            @SuppressWarnings("unchecked") LruCache<String,Bitmap> cache=(LruCache<String,Bitmap>)field(covers,"cache").get(null);
            int[] colors={0xffba9c72,0xff4b6882,0xffbd7459,0xff788c74,0xffd3be8b};
            for(int i=0;i<5;i++){
                Bitmap image=Bitmap.createBitmap(160,230,Bitmap.Config.ARGB_8888);Canvas canvas=new Canvas(image);canvas.drawColor(colors[i]);
                Paint paint=new Paint(3);paint.setColor(Color.WHITE);paint.setAlpha(180);canvas.drawRect(15,22,145,26,paint);
                paint.setTextSize(27);canvas.drawText("BOOK",22,85,paint);paint.setTextSize(38);canvas.drawText(String.valueOf(i+1),22,145,paint);
                cache.put("https://img.qq.com/fixture-"+i,image);
            }
            Class<?> shelfType=loader.loadClass("app.moji.vault.ReadingShelf");Object shelf=shelfType.getConstructor(List.class,boolean.class,boolean.class).newInstance(books,false,false);
            Map<String,String> stats=new LinkedHashMap<>();stats.put("读过","18本");stats.put("读完","16本");stats.put("阅读","213天");stats.put("笔记","259条");
            Map<LocalDate,Long> days=new LinkedHashMap<>();int year=LocalDate.now().getYear();
            for(int i=1;i<=Math.min(320,LocalDate.now().getDayOfYear());i++)days.put(LocalDate.ofYearDay(year,i),(i%7==0)?0L:(long)((i*471)%12000));
            Class<?> reportType=loader.loadClass("app.moji.vault.ReadingYearbook");
            Object report=reportType.getConstructor(int.class,Map.class,Long.class,Map.class,List.class).newInstance(year,stats,197400L,days,books.subList(0,3));
            Method formatTime=loader.loadClass("app.moji.vault.ReadingYearbookScreenKt").getMethod("formatYearTime",long.class);
            expect("不到 1 分钟".equals(formatTime.invoke(null,59L))&&"0 分钟".equals(formatTime.invoke(null,0L)),"short sessions must not be shown as zero");
            Method cancel=view.getClass().getDeclaredMethod("cancelPending");cancel.setAccessible(true);
            runOnMainSync(()->{try{cancel.invoke(view);state(loader,view,"readLinked",true);state(loader,view,"shelf",shelf);state(loader,view,"yearbook",report);state(loader,view,"page","reading");}catch(Exception e){throw new RuntimeException(e);}});
            expect(waitFor("年鉴",60000)&&waitFor("拼图",15000),"reading entry actions did not render");
            screenshot("moji-reading-shelf.png");
            runOnMainSync(()->{try{state(loader,view,"page","yearbook");}catch(Exception e){throw new RuntimeException(e);}});
            if(!waitFor("我的阅读手记",60000)){
                screenshot("moji-reading-yearbook-failure.png");StringBuilder tree=new StringBuilder();describe(getUiAutomation().getRootInActiveWindow(),tree,0);
                throw new AssertionError("yearbook did not render: "+tree);
            }
            screenshot("moji-reading-yearbook.png");

            Class<?> excerptType=loader.loadClass("app.moji.vault.ReadingExcerpt");
            Object excerpt=excerptType.getConstructor(String.class,String.class,long.class,boolean.class,String.class,String.class,String.class)
                .newInstance("一条示例阅读笔记","第一章",1767312000L,false,"","","");
            Class<?> detailsType=loader.loadClass("app.moji.vault.ReadingDetails");
            Object details=detailsType.getConstructor(Integer.class,List.class,boolean.class,Long.class,String.class,String.class)
                .newInstance(68,java.util.Collections.singletonList(excerpt),false,7200L,"这是用于验证界面的书籍简介。","文学");
            runOnMainSync(()->{try{state(loader,view,"chosen",books.get(0));state(loader,view,"details",details);state(loader,view,"page","detail");}catch(Exception e){throw new RuntimeException(e);}});
            expect(waitFor("下一步",30000),"book workspace tabs did not render");click("认知");expect(waitFor("配置模型",10000),"cognition configuration missing");
            runOnMainSync(()->{try{state(loader,view,"page","mosaic");}catch(Exception e){throw new RuntimeException(e);}});
            expect(waitFor("用 5 张书封",30000),"local cover mosaic did not render");screenshot("moji-reading-mosaic.png");
            File photo=new File(context.getCacheDir(),"reading-exif-fixture.jpg");
            try {
                Bitmap raw=Bitmap.createBitmap(80,40,Bitmap.Config.ARGB_8888);
                try(FileOutputStream output=new FileOutputStream(photo)){expect(raw.compress(Bitmap.CompressFormat.JPEG,90,output),"fixture JPEG");}
                raw.recycle();ExifInterface exif=new ExifInterface(photo.getAbsolutePath());
                exif.setAttribute(ExifInterface.TAG_ORIENTATION,Integer.toString(ExifInterface.ORIENTATION_ROTATE_90));exif.saveAttributes();
                Method decode=loader.loadClass("app.moji.vault.ReadingMosaicScreenKt").getDeclaredMethod("readSelectedImage",Context.class,Uri.class);decode.setAccessible(true);
                Bitmap rotated=(Bitmap)decode.invoke(null,context,Uri.fromFile(photo));
                expect(rotated!=null&&rotated.getWidth()==40&&rotated.getHeight()==80,"selected photos must respect EXIF orientation");rotated.recycle();
            } finally {photo.delete();}
            result.putString("result","PASS: yearbook, book workspace and cover mosaic");
        } catch(Throwable error){code=1;result.putString("error",error.toString());}
        finally {
            if(screen!=null){Activity current=screen;runOnMainSync(current::finish);}
            if(had)privacy.edit().putBoolean("secure-window",previous).commit();else privacy.edit().remove("secure-window").commit();
        }
        finish(code,result);
    }
}
