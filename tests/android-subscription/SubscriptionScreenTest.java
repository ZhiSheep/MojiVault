package test.moji.subscription;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.database.sqlite.SQLiteDatabase;
import android.os.Bundle;
import android.os.ParcelFileDescriptor;
import android.view.accessibility.AccessibilityNodeInfo;
import java.io.FileInputStream;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;

/** A disposable emulator exercises the real database and Compose screens. */
public final class SubscriptionScreenTest extends Instrumentation {
    @Override public void onCreate(Bundle b){super.onCreate(b);start();}
    private static void check(boolean b,String why){if(!b)throw new AssertionError(why);}
    private static Method method(Class<?> c,String name,Class<?>...args)throws Exception{Method m=c.getDeclaredMethod(name,args);m.setAccessible(true);return m;}
    private static Object value(Object o,String name)throws Exception{Field f=o.getClass().getDeclaredField(name);f.setAccessible(true);return f.get(o);}
    private AccessibilityNodeInfo node(String text){return find(getUiAutomation().getRootInActiveWindow(),text,0);}
    private static AccessibilityNodeInfo find(AccessibilityNodeInfo n,String text,int depth){if(n==null||depth>80)return null;if(n.getText()!=null&&n.getText().toString().contains(text))return n;if(n.getContentDescription()!=null&&n.getContentDescription().toString().contains(text))return n;for(int i=0;i<n.getChildCount();i++){AccessibilityNodeInfo found=find(n.getChild(i),text,depth+1);if(found!=null)return found;}return null;}
    private boolean waitFor(String s,long ms)throws Exception{long until=android.os.SystemClock.elapsedRealtime()+ms;do{if(node(s)!=null)return true;Thread.sleep(500);}while(android.os.SystemClock.elapsedRealtime()<until);return node(s)!=null;}
    private void click(String text)throws Exception{AccessibilityNodeInfo n=node(text);check(n!=null,"missing control "+text);for(int i=0;i<7&&n!=null;i++,n=n.getParent())if(n.isClickable()&&n.performAction(AccessibilityNodeInfo.ACTION_CLICK))return;throw new AssertionError("cannot click "+text);}
    private static void editables(AccessibilityNodeInfo n,List<AccessibilityNodeInfo> out){if(n==null)return;if(n.isEditable())out.add(n);for(int i=0;i<n.getChildCount();i++)editables(n.getChild(i),out);}
    private void setText(int index,String text){List<AccessibilityNodeInfo> fields=new ArrayList<>();editables(getUiAutomation().getRootInActiveWindow(),fields);check(fields.size()>index,"missing editable field "+index);Bundle b=new Bundle();b.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE,text);check(fields.get(index).performAction(AccessibilityNodeInfo.ACTION_SET_TEXT,b),"could not enter text");}
    private static AccessibilityNodeInfo exactTab(AccessibilityNodeInfo n,String text){if(n==null)return null;if(n.isVisibleToUser()&&((n.getContentDescription()!=null&&n.getContentDescription().toString().equals(text))||(n.getText()!=null&&n.getText().toString().equals(text))))return n;for(int i=0;i<n.getChildCount();i++){AccessibilityNodeInfo found=exactTab(n.getChild(i),text);if(found!=null)return found;}return null;}
    private void clickTab(String label){AccessibilityNodeInfo n=exactTab(getUiAutomation().getRootInActiveWindow(),label);for(int i=0;i<5&&n!=null;i++,n=n.getParent())if(n.isClickable()&&n.performAction(AccessibilityNodeInfo.ACTION_CLICK))return;throw new AssertionError("cannot open tab "+label);}
    private static boolean scrollSheet(AccessibilityNodeInfo n){if(n==null)return false;android.graphics.Rect bounds=new android.graphics.Rect();n.getBoundsInScreen(bounds);if(n.isScrollable()&&bounds.height()>300&&n.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD))return true;for(int i=0;i<n.getChildCount();i++)if(scrollSheet(n.getChild(i)))return true;return false;}
    private int[] screenSize(){android.graphics.Bitmap b=getUiAutomation().takeScreenshot();if(b==null)return new int[]{390,844};int[] size={b.getWidth(),b.getHeight()};b.recycle();return size;}
    private void swipe()throws Exception{int[] s=screenSize();String command="input swipe "+s[0]/2+" "+(s[1]*82/100)+" "+s[0]/2+" "+(s[1]*37/100)+" 450";try(ParcelFileDescriptor fd=getUiAutomation().executeShellCommand(command);FileInputStream in=new FileInputStream(fd.getFileDescriptor())){byte[] b=new byte[64];while(in.read(b)!=-1){}}}
    private void tapPrimary(int percent)throws Exception{int[] s=screenSize();String command="input tap "+s[0]/2+" "+s[1]*percent/100;try(ParcelFileDescriptor fd=getUiAutomation().executeShellCommand(command);FileInputStream in=new FileInputStream(fd.getFileDescriptor())){byte[] b=new byte[64];while(in.read(b)!=-1){}}}
    private boolean waitForWalletCard(long ms)throws Exception{long until=android.os.SystemClock.elapsedRealtime()+ms;do{android.graphics.Bitmap b=getUiAutomation().takeScreenshot();if(b!=null){int pixel=b.getPixel(b.getWidth()/2,b.getHeight()/5);b.recycle();if(android.graphics.Color.blue(pixel)>android.graphics.Color.red(pixel)+35&&android.graphics.Color.blue(pixel)>android.graphics.Color.green(pixel)+35)return true;}Thread.sleep(500);}while(android.os.SystemClock.elapsedRealtime()<until);return false;}
    private void screenshot(String name)throws Exception{try(ParcelFileDescriptor fd=getUiAutomation().executeShellCommand("screencap -p /sdcard/Download/"+name);FileInputStream in=new FileInputStream(fd.getFileDescriptor())){byte[] b=new byte[128];while(in.read(b)!=-1){}}}
    private static void describe(AccessibilityNodeInfo n,StringBuilder out,int depth){if(n==null||depth>80||out.length()>3000)return;if(n.getText()!=null)out.append('[').append(n.getText()).append(']');if(n.getContentDescription()!=null)out.append('{').append(n.getContentDescription()).append('}');if(n.isClickable())out.append('*');for(int i=0;i<n.getChildCount();i++)describe(n.getChild(i),out,depth+1);}
    @Override public void onStart(){
        Context ctx=getTargetContext();SharedPreferences privacy=ctx.getSharedPreferences("privacy",0);boolean had=privacy.contains("secure-window"),previous=privacy.getBoolean("secure-window",true);
        Activity screen=null;Object store=null;Method deletePlan=null,deleteWallet=null;List<Long> plans=new ArrayList<>();long wallet=0;Bundle result=new Bundle();int code=0;
        try{
            privacy.edit().putBoolean("secure-window",false).commit();
            boolean legacy=!ctx.getDatabasePath("subscriptions.db").exists();
            if(legacy){
                SQLiteDatabase db=ctx.openOrCreateDatabase("subscriptions.db",0,null);
                db.execSQL("CREATE TABLE wallet (id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT NOT NULL, currency TEXT NOT NULL, balance INTEGER NOT NULL, cny INTEGER, brand TEXT NOT NULL, dark INTEGER NOT NULL)");
                db.execSQL("CREATE TABLE plan (id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT NOT NULL, brand TEXT NOT NULL, amount INTEGER NOT NULL, currency TEXT NOT NULL, cny INTEGER, first_day TEXT NOT NULL, cycle TEXT NOT NULL, wallet_id INTEGER REFERENCES wallet(id) ON DELETE SET NULL, end_day TEXT, note TEXT NOT NULL)");
                db.execSQL("CREATE TABLE payment (plan_id INTEGER NOT NULL REFERENCES plan(id) ON DELETE CASCADE, due_day TEXT NOT NULL, amount INTEGER NOT NULL, currency TEXT NOT NULL, cny INTEGER, PRIMARY KEY(plan_id,due_day))");
                db.execSQL("CREATE INDEX payment_day ON payment(due_day)");
                db.execSQL("INSERT INTO plan(id,name,brand,amount,currency,cny,first_day,cycle,note) VALUES(990001,'迁移测试','wave',999,'CNY',999,'2020-01-01','MONTHLY','')");
                db.setVersion(1);db.close();
            }
            ClassLoader l=ctx.getClassLoader();Class<?> storeType=l.loadClass("app.moji.vault.SubscriptionStore"),planType=l.loadClass("app.moji.vault.SubscriptionMath$Plan"),walletType=l.loadClass("app.moji.vault.SubscriptionMath$Wallet"),cycleType=l.loadClass("app.moji.vault.SubscriptionMath$Cycle");
            store=method(storeType,"get",Context.class).invoke(null,ctx);Method savePlan=method(storeType,"savePlan",planType),saveWallet=method(storeType,"saveWallet",walletType),load=method(storeType,"load",YearMonth.class,LocalDate.class);deletePlan=method(storeType,"deletePlan",long.class);deleteWallet=method(storeType,"deleteWallet",long.class);
            if(legacy){Object migrated=load.invoke(store,YearMonth.now(),LocalDate.now());boolean found=false;for(Object p:(List<?>)value(migrated,"plans"))if(((Long)value(p,"id"))==990001L)found=true;check(found,"upgrade preserves existing plans");deletePlan.invoke(store,990001L);}
            Constructor<?> walletCtor=walletType.getDeclaredConstructors()[0];walletCtor.setAccessible(true);
            wallet=(Long)saveWallet.invoke(store,walletCtor.newInstance(0L,"测试钱包","USD",-1234L,null,"appstore",true));
            Constructor<?> planCtor=planType.getDeclaredConstructors()[0];planCtor.setAccessible(true);
            @SuppressWarnings({"rawtypes","unchecked"}) Object cycle=Enum.valueOf((Class)cycleType,"MONTHLY");
            LocalDate today=LocalDate.now();String[] names={"Claude Max 5x","X 订阅","Google Gemini","iCloud","YouTube","Spotify","GitHub","Cloudflare"};String[] brands={"claude","x","gemini","icloud","youtube","spotify","github","cloudflare"};
            for(int i=0;i<names.length;i++){
                LocalDate date=today.withDayOfMonth(Math.min(today.lengthOfMonth(),Math.max(1,today.getDayOfMonth()+i)));
                Object p=planCtor.newInstance(0L,names[i],brands[i],(long)(1000+i*500),"USD",i==0?null:Long.valueOf(7000+i*3500),date,cycle,Long.valueOf(wallet),null,"");
                plans.add((Long)savePlan.invoke(store,p));
            }
            Object snapshot=load.invoke(store,YearMonth.from(today),today);List<?> loaded=(List<?>)value(snapshot,"plans");check(loaded.size()>=8,"stored subscriptions");
            Method setPaid=method(storeType,"setPaid",long.class,LocalDate.class,boolean.class);
            setPaid.invoke(store,plans.get(0),today,true);
            Object edited=planCtor.newInstance(plans.get(0),names[0],brands[0],9000L,"USD",Long.valueOf(60000),today,cycle,Long.valueOf(wallet),null,"");savePlan.invoke(store,edited);
            List<?> payments=(List<?>)value(load.invoke(store,YearMonth.from(today),today),"payments");Object first=null;for(Object p:payments)if(((Long)value(p,"planId")).equals(plans.get(0)))first=p;
            check(first!=null&&((Long)value(first,"amountMinor"))==1000L&&value(first,"cnyMinor")==null,"confirmed snapshot and missing conversion survive edit");
            setPaid.invoke(store,plans.get(0),today,false);
            LocalDate original=today.minusMonths(4),stopped=today.minusMonths(2);
            savePlan.invoke(store,planCtor.newInstance(plans.get(1),names[1],brands[1],1500L,"USD",10000L,original,cycle,Long.valueOf(wallet),stopped,""));
            savePlan.invoke(store,planCtor.newInstance(plans.get(1),names[1],brands[1],1500L,"USD",10000L,original,cycle,Long.valueOf(wallet),null,""));
            Object resumed=null;for(Object p:(List<?>)value(load.invoke(store,YearMonth.from(today),today),"plans"))if(((Long)value(p,"id")).equals(plans.get(1)))resumed=p;
            check(resumed!=null&&((List<?>)value(resumed,"pauses")).size()==1,"reactivating persists the paused interval");
            Intent intent=new Intent().setClassName(ctx,"app.moji.vault.ShowcaseActivity").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);screen=startActivitySync(intent);
            check(waitFor("Claude Max 5x",90000),"ticket deck rendered");screenshot("moji-subscription-overview.png");
            click("添加订阅");check(waitFor("首次扣费日期",30000),"subscription editor rendered");screenshot("moji-subscription-editor.png");
            setText(0,"界面新增测试");setText(1,"19.90");
            for(int i=0;i<3;i++){if(!scrollSheet(getUiAutomation().getRootInActiveWindow()))swipe();Thread.sleep(700);}tapPrimary(88);
            long created=0,creationUntil=android.os.SystemClock.elapsedRealtime()+30000;
            do{for(Object p:(List<?>)value(load.invoke(store,YearMonth.from(today),today),"plans"))if("界面新增测试".equals(value(p,"name")))created=(Long)value(p,"id");if(created==0)Thread.sleep(400);}while(created==0&&android.os.SystemClock.elapsedRealtime()<creationUntil);
            check(created!=0,"editor persists new subscription");plans.add(created);check(waitFor("日历",30000),"editor dismissed");
            click("日历");check(waitFor("上个月",60000),"calendar rendered");check(waitFor("Claude Max 5x",30000),"calendar receipt rendered");screenshot("moji-subscription-calendar.png");
            click("Claude Max 5x");check(waitFor("标记已确认",30000),"detail actions rendered");click("标记已确认");
            long until=android.os.SystemClock.elapsedRealtime()+30000;boolean found=false;do{for(Object p:(List<?>)value(load.invoke(store,YearMonth.from(today),today),"payments"))if(((Long)value(p,"planId")).equals(plans.get(0)))found=true;if(!found)Thread.sleep(400);}while(!found&&android.os.SystemClock.elapsedRealtime()<until);
            check(found,"explicit confirmation persisted");
            check(waitFor("上个月",30000),"confirmation sheet dismissed");
            clickTab("钱包");check(waitForWalletCard(90000),"wallet card rendered");
            tapPrimary(20);check(waitFor("负余额",90000),"negative-balance control rendered");
            for(int i=0;i<3;i++){if(!scrollSheet(getUiAutomation().getRootInActiveWindow()))swipe();Thread.sleep(700);}tapPrimary(81);
            check(waitForWalletCard(90000),"wallet editor saved");
            Object savedWallet=null;for(Object w:(List<?>)value(load.invoke(store,YearMonth.from(today),today),"wallets"))if(((Long)value(w,"id")).equals(wallet))savedWallet=w;
            check(savedWallet!=null&&((Long)value(savedWallet,"balanceMinor"))==-1234L,"negative balance survives editing");
            deleteWallet.invoke(store,wallet);wallet=0;
            Object changed=null;for(Object p:(List<?>)value(load.invoke(store,YearMonth.from(today),today),"plans"))if(((Long)value(p,"id")).equals(plans.get(0)))changed=p;
            check(changed!=null&&value(changed,"walletId")==null,"deleting wallet keeps plans");
            result.putString("result","PASS: local storage, currencies, confirmation snapshots, wallet unlinking and subscription screens");
        }catch(Throwable e){code=1;StringBuilder tree=new StringBuilder();try{screenshot("moji-subscription-failure.png");describe(getUiAutomation().getRootInActiveWindow(),tree,0);}catch(Throwable ignored){}result.putString("error",e.toString()+" "+tree);}
        finally{if(screen!=null){Activity a=screen;runOnMainSync(a::finish);}if(store!=null)try{for(Long id:plans)deletePlan.invoke(store,id);if(wallet!=0)deleteWallet.invoke(store,wallet);}catch(Exception ignored){}if(had)privacy.edit().putBoolean("secure-window",previous).commit();else privacy.edit().remove("secure-window").commit();}
        finish(code,result);
    }
}
