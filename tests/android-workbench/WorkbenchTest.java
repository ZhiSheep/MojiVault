package test.moji.workbench;

import android.app.Activity;
import android.app.Instrumentation;
import android.app.UiAutomation;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.database.sqlite.SQLiteDatabase;
import android.graphics.Bitmap;
import android.graphics.Rect;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityNodeInfo;
import java.io.File;
import java.io.FileOutputStream;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.time.LocalDate;
import java.util.ArrayDeque;
import java.util.UUID;

/** Real UI and local-store coverage, restricted by the runner to a disposable emulator. */
public final class WorkbenchTest extends Instrumentation {
    interface Condition { boolean ready() throws Exception; }
    private UiAutomation ui;
    private boolean layoutOnly;
    private boolean probeOnly;
    @Override public void onCreate(Bundle args) { super.onCreate(args);layoutOnly="true".equals(args.getString("layout_only"));probeOnly="true".equals(args.getString("probe_only"));start(); }
    private static void expect(boolean ok,String why){if(!ok)throw new AssertionError(why);}
    private static Method method(Class<?> owner,String name,Class<?>... args)throws Exception{
        Method m=owner.getDeclaredMethod(name,args);m.setAccessible(true);return m;
    }
    private static Field field(Class<?> owner,String name)throws Exception{Field f=owner.getDeclaredField(name);f.setAccessible(true);return f;}
    private void until(Condition check,String reason)throws Exception{
        long end=SystemClock.uptimeMillis()+90000;
        while(SystemClock.uptimeMillis()<end){if(check.ready())return;Thread.sleep(180);}
        throw new AssertionError(reason);
    }
    private AccessibilityNodeInfo find(String text,boolean exact){
        AccessibilityNodeInfo root=ui.getRootInActiveWindow();if(root==null)return null;
        ArrayDeque<AccessibilityNodeInfo> queue=new ArrayDeque<>();queue.add(root);
        while(!queue.isEmpty()){
            AccessibilityNodeInfo n=queue.removeFirst();
            String d=n.getContentDescription()==null?"":n.getContentDescription().toString();
            String t=n.getText()==null?"":n.getText().toString();
            if(n.isVisibleToUser()&&(exact?(text.equals(d)||text.equals(t)):(d.contains(text)||t.contains(text))))return n;
            for(int i=0;i<n.getChildCount();i++){AccessibilityNodeInfo child=n.getChild(i);if(child!=null)queue.add(child);}
        }
        return null;
    }
    private boolean visible(String text){return find(text,false)!=null;}
    private AccessibilityNodeInfo topmost(String text){
        AccessibilityNodeInfo root=ui.getRootInActiveWindow(),best=null;
        if(root==null)return null;
        ArrayDeque<AccessibilityNodeInfo> queue=new ArrayDeque<>();queue.add(root);
        Rect bounds=new Rect(),bestBounds=new Rect();
        while(!queue.isEmpty()){
            AccessibilityNodeInfo node=queue.removeFirst();
            CharSequence description=node.getContentDescription();
            if(node.isVisibleToUser()&&description!=null&&description.toString().contains(text)){
                node.getBoundsInScreen(bounds);
                if(best==null||bounds.top<bestBounds.top){best=node;bestBounds.set(bounds);}
            }
            for(int i=0;i<node.getChildCount();i++){AccessibilityNodeInfo child=node.getChild(i);if(child!=null)queue.add(child);}
        }
        return best;
    }
    private void click(String text)throws Exception{
        long end=SystemClock.uptimeMillis()+90000;int scrolls=0;
        while(find(text,true)==null&&SystemClock.uptimeMillis()<end){
            AccessibilityNodeInfo root=ui.getRootInActiveWindow();ArrayDeque<AccessibilityNodeInfo> queue=new ArrayDeque<>();
            if(root!=null)queue.add(root);
            while(!queue.isEmpty()&&scrolls<4){
                AccessibilityNodeInfo node=queue.removeFirst();
                if(node.isScrollable()&&node.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD)){scrolls++;break;}
                for(int i=0;i<node.getChildCount();i++){AccessibilityNodeInfo child=node.getChild(i);if(child!=null)queue.add(child);}
            }
            Thread.sleep(250);
        }
        expect(find(text,true)!=null,"control not found: "+text);
        AccessibilityNodeInfo node=find(text,true);while(node!=null&&!node.isClickable())node=node.getParent();
        expect(node!=null&&node.performAction(AccessibilityNodeInfo.ACTION_CLICK),"could not click: "+text);
    }
    private void close(Activity a){runOnMainSync(a::finish);}
    private Activity open(Context context,String name,String action)throws Exception{
        Class<?> type=context.getClassLoader().loadClass("app.moji.vault."+name);
        Intent intent=new Intent(context,type).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        if(action!=null)intent.putExtra("startAction",action);
        return startActivitySync(intent);
    }
    private void capture(Context context,String name)throws Exception{
        Thread.sleep(600);
        Bitmap image=null;
        for(int attempt=0;attempt<6&&image==null;attempt++){image=ui.takeScreenshot();if(image==null)Thread.sleep(1200);}
        expect(image!=null,"could not capture "+name);
        File directory=context.getExternalFilesDir(null);expect(directory!=null,"external files unavailable");
        try(FileOutputStream out=new FileOutputStream(new File(directory,name))){expect(image.compress(Bitmap.CompressFormat.PNG,100,out),"capture failed");}
        finally{image.recycle();}
    }
    private void checkRenderedPalette(Context context,String name){
        File directory=context.getExternalFilesDir(null);
        Bitmap image=android.graphics.BitmapFactory.decodeFile(new File(directory,name).getAbsolutePath());
        expect(image!=null,"home screenshot unavailable");
        int background=0,cards=0;
        for(int y=0;y<image.getHeight();y++)for(int x=0;x<image.getWidth();x++){
            int pixel=image.getPixel(x,y);
            if(pixel==0xff19191b)background++;
            if(pixel==0xff222224)cards++;
        }
        image.recycle();
        expect(background>5000&&cards>5000,"rendered workspace colors did not match");
    }
    private static void restore(SharedPreferences p,String key,boolean present,Object value){
        SharedPreferences.Editor edit=p.edit();
        if(!present)edit.remove(key);else if(value instanceof Integer)edit.putInt(key,(Integer)value);else edit.putBoolean(key,(Boolean)value);
        edit.commit();
    }
    @Override public void onStart(){
        Bundle result=new Bundle();boolean success=false;Activity current=null;
        Context context=getTargetContext();SharedPreferences appearance=context.getSharedPreferences("appearance",0),privacy=context.getSharedPreferences("privacy",0);
        boolean hadStyle=appearance.contains("style"),hadTheme=appearance.contains("theme"),hadSecure=privacy.contains("secure-window");
        int oldStyle=appearance.getInt("style",0),oldTheme=appearance.getInt("theme",0);boolean oldSecure=privacy.getBoolean("secure-window",true);
        String token="workspace"+UUID.randomUUID().toString().replace("-","").substring(0,12),pkg="test.moji."+token;
        Object notes=null,dates=null,notifications=null;long dateId=0;
        try{
            ui=getUiAutomation();ClassLoader loader=context.getClassLoader();
            Class<?> theme=loader.loadClass("app.moji.vault.Ui");
            Method palette=method(theme,"palette",int.class,int.class,int.class),line=method(theme,"lineFor",int.class,int.class),corner=method(theme,"cornerRadius",int.class,int.class);
            Method title=method(theme,"titleFor",int.class,int.class),number=method(theme,"numberFor",int.class,int.class);
            int[] expected={0xff19191b,0xff222224,0xff28282c,0xffceced0,0xffa1a1a5,0xff52c889,0xffdbdbd9,0xff19191b};
            for(int i=0;i<expected.length;i++)expect((int)palette.invoke(null,3,0,i)==expected[i],"workspace color role "+i);
            expect((int)line.invoke(null,3,0)==0xff303033,"workspace divider color");
            expect((int)title.invoke(null,3,0)==0xffd9d9db&&(int)number.invoke(null,3,0)==0xffdedee0,"workspace typography colors");
            for(int style=0;style<4;style++)for(int mode=0;mode<2;mode++)if(style!=3||mode!=0){
                int existingInk=(int)palette.invoke(null,style,mode,3);
                expect((int)title.invoke(null,style,mode)==existingInk&&(int)number.invoke(null,style,mode)==existingInk,"other-theme typography changed");
            }
            expect((int)corner.invoke(null,3,23)==12,"workspace card radius");
            expect((int)palette.invoke(null,1,0,0)==0xff090909&&(int)palette.invoke(null,2,0,0)==0xff000000,"existing styles changed");
            Class<?> noteClass=loader.loadClass("app.moji.vault.NotesStore"),dateClass=loader.loadClass("app.moji.vault.DateRecords"),noticeClass=loader.loadClass("app.moji.vault.NotificationStore");
            notes=method(noteClass,"get",Context.class).invoke(null,context);
            dates=method(dateClass,"get",Context.class).invoke(null,context);
            notifications=method(noticeClass,"get",Context.class).invoke(null,context);
            method(noteClass,"save",long.class,String.class,String.class,String.class,String.class,String.class,String.class)
                .invoke(notes,0L,"","界面灵感","从细节开始记录","灵感",token,UUID.randomUUID().toString());
            dateId=(long)method(dateClass,"save",long.class,String.class,String.class,LocalDate.class,int.class,int.class,String.class,String.class,String.class,int.class,String.class,int.class)
                .invoke(dates,0L,"","下次出发",LocalDate.now().plusDays(12),-1,0,"","clock","",0,UUID.randomUUID().toString(),0);
            Class<?> sample=loader.loadClass("app.moji.vault.NotificationStore$Sample");
            Constructor<?> make=sample.getDeclaredConstructor(String.class,String.class,String.class,String.class,String.class,long.class,boolean.class,boolean.class,boolean.class);make.setAccessible(true);
            Method posted=method(noticeClass,"posted",sample);
            long start=LocalDate.now().atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli(),now=System.currentTimeMillis();
            for(int i=0;i<6;i++){
                long at=start+(now-start)*i/6;
                posted.invoke(notifications,make.newInstance(token+i,pkg,"full","示例提醒","用于主题预览",at,false,false,true));
            }
            appearance.edit().putInt("style",layoutOnly||probeOnly?3:1).putInt("theme",0).commit();privacy.edit().putBoolean("secure-window",true).commit();
            current=open(context,"MainActivity",null);Activity main=current;
            until(()->main.hasWindowFocus()&&visible("首页"),"main page did not load");
            if(probeOnly){
                Thread.sleep(2500);
                capture(context,"workbench-refined-probe.png");checkRenderedPalette(context,"workbench-refined-probe.png");
                AccessibilityNodeInfo quick=find("快捷操作",true);
                expect(quick!=null,"quick action not accessible");
                Rect bounds=new Rect();quick.getBoundsInScreen(bounds);
                float minimum=48*main.getResources().getDisplayMetrics().density;
                expect(bounds.width()>=minimum&&bounds.height()>=minimum,"quick action target below 48dp");
                close(main);current=null;
                current=open(context,"NotificationsActivity",null);Activity protectedPage=current;
                until(protectedPage::hasWindowFocus,"notification page failed");
                expect((protectedPage.getWindow().getAttributes().flags&WindowManager.LayoutParams.FLAG_SECURE)!=0,"protected window lost FLAG_SECURE");
                close(protectedPage);current=null;
                // Only the disposable emulator is made capturable for this independent design.
                privacy.edit().putBoolean("secure-window",false).commit();
                current=open(context,"ShowcaseActivity",null);Activity showcase=current;
                until(()->showcase.hasWindowFocus()&&visible("订阅日历"),"subscription screen did not load");
                capture(context,"workbench-refined-subscriptions.png");close(showcase);current=null;
                success=true;result.putString("result","PASS: rendered palette, quick action target, secure window, subscription screen");return;
            }
            if(layoutOnly){
                expect(main.getResources().getConfiguration().fontScale>=1.3f,"large font setting was not applied");
                until(()->visible("下次出发")&&visible("通知概览，6 条通知")&&visible("知识库，1 条"),"large-font overview did not load");
                Rect a=new Rect(),b=new Rect(),c=new Rect();
                topmost("通知概览").getBoundsInScreen(a);topmost("知识库，").getBoundsInScreen(b);topmost("时间记录，下次出发").getBoundsInScreen(c);
                int screen=main.getResources().getDisplayMetrics().widthPixels;
                expect(a.width()>=48&&b.width()>=48&&c.width()>=48&&a.left>=0&&a.right<=screen&&b.right<=screen&&c.right<=screen,"large-font targets were clipped");
                capture(context,"workbench-large-font.png");
                expect(a.bottom<=b.top&&b.bottom<=c.top,"large-font metrics overlapped: "+a+" / "+b+" / "+c);
                success=true;result.putString("result","PASS: large-font overview layout and touch targets");return;
            }
            click("设置");until(()->visible("主题外观"),"settings did not open");capture(context,"workbench-settings-before.png");
            click("主题外观");until(()->visible("炭黑工作台"),"workspace style is missing");
            click("炭黑工作台");until(()->appearance.getInt("style",-1)==3&&visible("炭黑工作台"),"workspace style was not saved");
            capture(context,"workbench-appearance.png");
            click("黑白极简");until(()->appearance.getInt("style",-1)==1,"switching to the original style failed");
            click("炭黑工作台");until(()->appearance.getInt("style",-1)==3,"switching back to workspace failed");
            click("浅色");until(()->appearance.getInt("theme",-1)==1,"light mode was not saved");
            click("深色");until(()->appearance.getInt("theme",-1)==0,"dark mode was not restored");
            Throwable[] legacyFailure={null};runOnMainSync(()->{try{
                int status=main.getWindow().getStatusBarColor(),navigation=main.getWindow().getNavigationBarColor();
                expect((status==0xff19191b||status==0)&&(navigation==0xff19191b||navigation==0),"system bar color");
                android.widget.LinearLayout card=(android.widget.LinearLayout)method(theme,"card",Context.class).invoke(null,context);
                android.graphics.drawable.GradientDrawable bg=(android.graphics.drawable.GradientDrawable)card.getBackground();
                expect(bg.getColor().getDefaultColor()==0xff222224,"legacy View card color");
                android.widget.Button button=(android.widget.Button)method(theme,"button",Context.class,String.class,boolean.class,Runnable.class)
                    .invoke(null,context,"确认",true,(Runnable)()->{});
                expect(button.getCurrentTextColor()==0xff19191b,"legacy primary button ink");
                android.graphics.drawable.RippleDrawable ripple=(android.graphics.drawable.RippleDrawable)button.getBackground();
                android.graphics.drawable.GradientDrawable fill=(android.graphics.drawable.GradientDrawable)ripple.getDrawable(0);
                expect(fill.getColor().getDefaultColor()==0xffdbdbd9,"legacy primary button fill");
            }catch(Throwable e){legacyFailure[0]=e;}});
            if(legacyFailure[0]!=null)throw new Exception(legacyFailure[0]);
            // Use a real Back key and wait for a settings-only label: the appearance
            // page also contains "主题外观" and may still be exiting asynchronously.
            sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_BACK);until(()->visible("外观与配置"),"did not return to settings");
            capture(context,"workbench-settings.png");click("首页");
            until(()->visible("快捷操作")&&visible("下次出发"),"workspace home did not load");
            Rect quickBounds=new Rect();find("快捷操作",true).getBoundsInScreen(quickBounds);
            float minimumTarget=48*main.getResources().getDisplayMetrics().density;
            expect(quickBounds.width()>=minimumTarget&&quickBounds.height()>=minimumTarget,"quick action target below 48dp");
            capture(context,"workbench-home.png");
            checkRenderedPalette(context,"workbench-home.png");
            click("快捷操作");until(()->visible("添加日期")&&visible("从截图保存账号"),"quick actions were not retained");
            capture(context,"workbench-quick-actions.png");sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_BACK);
            click("设置");until(()->visible("主题外观"),"settings did not reopen");
            click("主题外观");click("曜黑章节");
            until(()->appearance.getInt("style",-1)==4,"Onyx selection did not persist");
            sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_BACK);
            until(()->visible("外观与配置"),"Onyx settings did not return");
            click("首页");until(()->visible("今日概览")&&visible("常用入口"),"Onyx overview did not load");
            AccessibilityNodeInfo vaultLink=topmost("打开密码库");
            // The entry may need scrolling on short phones; click() handles that.
            if(vaultLink!=null){
                Rect vaultTarget=new Rect();vaultLink.getBoundsInScreen(vaultTarget);
                if(vaultTarget.bottom<main.getResources().getDisplayMetrics().heightPixels-100*main.getResources().getDisplayMetrics().density)
                    expect(vaultTarget.height()>=minimumTarget,"vault entry below 48dp");
            }
            click("打开密码库");
            until(()->!main.hasWindowFocus(),"vault entry did not navigate");
            sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_BACK);
            until(()->main.hasWindowFocus()&&visible("今日概览"),"return from vault did not restore home");
            click("设置");click("主题外观");click("炭黑工作台");
            until(()->appearance.getInt("style",-1)==3,"workspace style was not restored");
            close(main);current=null;

            current=open(context,"KnowledgeActivity",null);Activity knowledge=current;
            until(()->knowledge.hasWindowFocus()&&visible("界面灵感")&&visible("内容类型：全部"),"knowledge list failed");
            capture(context,"workbench-knowledge.png");
            click("文件夹筛选，当前全部文件夹");until(()->visible("灵感"),"folder menu failed");capture(context,"workbench-menu.png");
            click("灵感");until(()->visible("界面灵感"),"folder filtering failed");
            click("新建记录");click("写笔记");until(()->visible("开始记录"),"note editor failed");
            capture(context,"workbench-note-form.png");close(knowledge);current=null;
            current=open(context,"TimeActivity",null);Activity time=current;
            until(()->time.hasWindowFocus()&&visible("下次出发"),"time list failed");capture(context,"workbench-time.png");close(time);current=null;
            current=open(context,"TimeActivity","add");Activity form=current;
            until(()->form.hasWindowFocus()&&visible("添加时间记录"),"time form failed");capture(context,"workbench-form.png");close(form);current=null;
            current=open(context,"NotificationsActivity",null);Activity protectedPage=current;
            until(protectedPage::hasWindowFocus,"notification page failed");
            expect((protectedPage.getWindow().getAttributes().flags&WindowManager.LayoutParams.FLAG_SECURE)!=0,"protected window lost FLAG_SECURE");
            close(protectedPage);current=null;
            // Only this disposable emulator is made capturable; the app's protection is restored below.
            privacy.edit().putBoolean("secure-window",false).commit();
            current=open(context,"NotificationsActivity",null);Activity notice=current;
            until(()->notice.hasWindowFocus()&&visible("通知助手"),"notification screen did not load");
            capture(context,"workbench-notifications.png");close(notice);current=null;
            current=open(context,"ReceiptMachineActivity",null);Activity receipt=current;
            until(()->receipt.hasWindowFocus()&&visible("小票机"),"receipt screen did not load");
            capture(context,"workbench-receipt.png");close(receipt);current=null;
            current=open(context,"ConfigActivity",null);Activity config=current;
            until(()->config.hasWindowFocus()&&visible("配置"),"config screen did not load");
            capture(context,"workbench-config.png");close(config);current=null;
            current=open(context,"ContentHubActivity",null);Activity reading=current;
            until(()->reading.hasWindowFocus()&&visible("微信读书"),"reading screen did not load");
            capture(context,"workbench-reading.png");close(reading);current=null;
            current=open(context,"InspirationActivity",null);Activity moment=current;
            until(()->moment.hasWindowFocus()&&visible("片刻"),"moment screen did not load");
            capture(context,"workbench-moment.png");close(moment);current=null;
            current=open(context,"ShowcaseActivity",null);Activity showcase=current;
            until(()->showcase.hasWindowFocus()&&visible("订阅日历"),"subscription screen did not load");
            capture(context,"workbench-subscriptions.png");close(showcase);current=null;
            success=true;result.putString("result","PASS: style selection, persistence, both color modes, local data, screens and secure window");
        }catch(Throwable error){java.io.StringWriter text=new java.io.StringWriter();error.printStackTrace(new java.io.PrintWriter(text));result.putString("result","FAIL: "+text);}
        finally{
            if(current!=null)close(current);
            try{
                if(notes!=null){
                    @SuppressWarnings("unchecked") java.util.List<Object> rows=(java.util.List<Object>)method(notes.getClass(),"rows",String.class,String.class,int.class).invoke(notes,token,"",20);
                    for(Object row:rows)if(token.equals(field(row.getClass(),"tags").get(row)))
                        method(notes.getClass(),"remove",long.class,String.class).invoke(notes,field(row.getClass(),"id").getLong(row),(String)field(row.getClass(),"revision").get(row));
                }
                if(dates!=null&&dateId!=0){Object row=method(dates.getClass(),"find",long.class).invoke(dates,dateId);
                    if(row!=null)method(dates.getClass(),"remove",long.class,String.class).invoke(dates,dateId,(String)field(row.getClass(),"revision").get(row));}
                if(notifications!=null){SQLiteDatabase db=((android.database.sqlite.SQLiteOpenHelper)notifications).getWritableDatabase();
                    db.delete("active","pkg=?",new String[]{pkg});db.delete("records","pkg=?",new String[]{pkg});db.delete("buckets","pkg=?",new String[]{pkg});}
            }catch(Exception ignored){}
            restore(appearance,"style",hadStyle,oldStyle);restore(appearance,"theme",hadTheme,oldTheme);restore(privacy,"secure-window",hadSecure,oldSecure);
            finish(success?0:1,result);
        }
    }
}
