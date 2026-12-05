package test.moji.reconnect;

import android.app.Instrumentation;
import android.app.Activity;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.database.DatabaseUtils;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import android.os.Bundle;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;

/** Exercises the system binding and recording path on a disposable Android emulator. */
public final class ListenerTest extends Instrumentation {
    private static final String TEST_PKG="test.moji.reconnect";
    private static Method method(Class<?> c,String n,Class<?>... p)throws Exception{Method m=c.getDeclaredMethod(n,p);m.setAccessible(true);return m;}
    private static Field field(Class<?> c,String n)throws Exception{Field f=c.getDeclaredField(n);f.setAccessible(true);return f;}
    private static void require(boolean v,String message){if(!v)throw new AssertionError(message);}
    private static long count(SQLiteDatabase db,String table){return DatabaseUtils.longForQuery(db,"SELECT count(*) FROM "+table+" WHERE pkg=?",new String[]{TEST_PKG});}
    private void publish(Context target,String action,String body){
        Intent i=new Intent("test.moji.reconnect."+action).setComponent(new ComponentName(TEST_PKG,TEST_PKG+".Publisher"));
        if(body!=null)i.putExtra("body",body);target.sendBroadcast(i);
    }
    private static boolean waitFor(java.util.concurrent.Callable<Boolean> condition,long timeout)throws Exception{
        long end=android.os.SystemClock.elapsedRealtime()+timeout;
        do{if(condition.call())return true;Thread.sleep(200);}while(android.os.SystemClock.elapsedRealtime()<end);
        return condition.call();
    }
    @Override public void onCreate(Bundle args){super.onCreate(args);start();}
    @Override public void onStart(){
        Bundle out=new Bundle();int result=0;Context ctx=getTargetContext();SQLiteDatabase db=null;
        Method setApp=null;String previousMode=null;boolean previousAd=false,safeToClean=false;Activity screen=null;
        try{
            ClassLoader loader=ctx.getClassLoader();
            Class<?> listener=loader.loadClass("app.moji.vault.InboxListener");
            Field connected=field(listener,"connected"),lastRebind=field(listener,"lastRebind");
            Method authorized=method(listener,"authorized",Context.class),auto=method(listener,"reconnect",Context.class),manual=method(listener,"reconnectManually",Context.class);
            require((Boolean)authorized.invoke(null,ctx),"notification access must be granted for this test");
            if(!waitFor(()->connected.getBoolean(null),20_000)){
                runOnMainSync(()->{try{manual.invoke(null,ctx);}catch(Exception e){throw new RuntimeException(e);}});
                require(waitFor(()->connected.getBoolean(null),20_000),"initial listener connection unavailable");
            }
            Class<?> storeType=loader.loadClass("app.moji.vault.NotificationStore");
            Object store=method(storeType,"get",Context.class).invoke(null,ctx);
            db=((SQLiteOpenHelper)store).getWritableDatabase();
            require(count(db,"records")==0&&count(db,"buckets")==0&&count(db,"active")==0,"test package has existing records; refusing to overwrite them");
            safeToClean=true;
            Class<?> rules=loader.loadClass("app.moji.vault.NotificationRules");
            Object options=method(rules,"options",Context.class,String.class).invoke(null,ctx,TEST_PKG);
            previousMode=(String)field(options.getClass(),"mode").get(options);
            previousAd=(Boolean)method(rules,"adSelected",Context.class,String.class).invoke(null,ctx,TEST_PKG);
            setApp=method(rules,"setApp",Context.class,String.class,String.class,boolean.class);

            // Simulate a stale app-side status while Android still considers the service bound.
            Intent open=new Intent().setClassName(ctx,"app.moji.vault.NotificationsActivity")
                    .putExtra("startAction","settings").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            screen=startActivitySync(open);
            Method retry=method(screen.getClass(),"notificationReconnect");
            Field retrying=field(screen.getClass(),"reconnecting");
            final Activity activeScreen=screen;
            runOnMainSync(()->{try{connected.setBoolean(null,false);lastRebind.setLong(null,0);auto.invoke(null,ctx);}catch(Exception e){throw new RuntimeException(e);}});
            Thread.sleep(1200);
            require(!connected.getBoolean(null),"the stale-binding scenario did not reproduce");
            runOnMainSync(()->{try{retry.invoke(activeScreen);}catch(Exception e){throw new RuntimeException(e);}});
            require(waitFor(()->connected.getBoolean(null),20_000),"manual retry failed to reconnect the stale binding");
            require(waitFor(()->!retrying.getBoolean(activeScreen),10_000),"retry feedback did not finish after reconnecting");
            require((Boolean)authorized.invoke(null,ctx),"manual retry changed notification access");

            setApp.invoke(null,ctx,TEST_PKG,"full",false);
            long from=System.currentTimeMillis()-5000;
            Method items=method(storeType,"items",long.class,long.class,String.class,String.class,int.class);
            publish(ctx,"POST","first message");
            require(waitFor(()->!((List<?>)items.invoke(store,from,System.currentTimeMillis()+1000,TEST_PKG,"",10)).isEmpty(),20_000),"posted notification was not recorded");
            List<?> first=(List<?>)items.invoke(store,from,System.currentTimeMillis()+1000,TEST_PKG,"",10);
            Object version=field(first.get(0).getClass(),"last").get(first.get(0));
            require("first message".equals(field(version.getClass(),"body").get(version)),"recorded notification content does not match");
            final SQLiteDatabase testDb=db;
            long initial=DatabaseUtils.longForQuery(testDb,"SELECT COALESCE(sum(added),0) FROM buckets WHERE pkg=?",new String[]{TEST_PKG});

            runOnMainSync(()->{try{connected.setBoolean(null,false);manual.invoke(null,ctx);}catch(Exception e){throw new RuntimeException(e);}});
            require(waitFor(()->connected.getBoolean(null),20_000),"listener failed to reconnect a second time");
            Thread.sleep(1400);
            require(DatabaseUtils.longForQuery(testDb,"SELECT COALESCE(sum(added),0) FROM buckets WHERE pkg=?",new String[]{TEST_PKG})==initial,"reconnecting counted an active notification twice");

            if(android.os.Build.VERSION.SDK_INT>=34){
                // Exercise the same automatic stale-binding reset without pressing the retry button.
                Class<?> recovery=loader.loadClass("app.moji.vault.ListenerRecovery");
                Method job=method(recovery,"jobNow",Context.class,int.class,BooleanSupplier.class);
                int retryId=field(recovery,"RETRY_FIRST").getInt(null);
                ExecutorService recoveryIo=(ExecutorService)field(recovery,"IO").get(null);
                recoveryIo.submit(()->{
                    try{connected.setBoolean(null,false);lastRebind.setLong(null,0);job.invoke(null,ctx,retryId,(BooleanSupplier)()->true);}
                    catch(Exception e){throw new RuntimeException(e);}
                }).get(10,TimeUnit.SECONDS);
                require(waitFor(()->connected.getBoolean(null),20_000),"automatic stale-binding recovery did not reconnect");
                Thread.sleep(1400);
                require(DatabaseUtils.longForQuery(testDb,"SELECT COALESCE(sum(added),0) FROM buckets WHERE pkg=?",new String[]{TEST_PKG})==initial,"automatic recovery counted an active notification twice");
            }

            Thread.sleep(1100);publish(ctx,"POST","second message");
            require(waitFor(()->{
                List<?> rows=(List<?>)items.invoke(store,from,System.currentTimeMillis()+1000,TEST_PKG,"",10);
                if(rows.isEmpty())return false;Object last=field(rows.get(0).getClass(),"last").get(rows.get(0));
                return "second message".equals(field(last.getClass(),"body").get(last));
            },20_000),"notification updates were not recorded after reconnecting");
            require((Boolean)authorized.invoke(null,ctx),"access did not survive reconnecting");
            out.putString("result","PASS: stale binding, automatic and manual recovery, permission preservation, real notifications and updates");
        }catch(Throwable e){
            result=1;Throwable cause=e instanceof InvocationTargetException&&e.getCause()!=null?e.getCause():e;
            out.putString("error",cause.toString());
        }finally{
            try{
                if(screen!=null){final Activity active=screen;runOnMainSync(active::finish);}
                publish(ctx,"CANCEL",null);Thread.sleep(1000);
                Class<?> l=ctx.getClassLoader().loadClass("app.moji.vault.InboxListener");
                ((ExecutorService)field(l,"WRITER").get(null)).submit(()->{}).get(10,TimeUnit.SECONDS);
                if(setApp!=null&&previousMode!=null)setApp.invoke(null,ctx,TEST_PKG,previousMode,previousAd);
                if(safeToClean&&db!=null){db.beginTransaction();try{
                    db.delete("active","pkg=?",new String[]{TEST_PKG});
                    db.delete("records","pkg=?",new String[]{TEST_PKG});
                    db.delete("buckets","pkg=?",new String[]{TEST_PKG});db.setTransactionSuccessful();
                }finally{db.endTransaction();}}
            }catch(Throwable e){result=1;out.putString("cleanup_error",e.toString());}
        }
        finish(result,out);
    }
}
