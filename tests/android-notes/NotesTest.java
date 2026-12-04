package test.moji.notes;

import android.app.Activity;
import android.app.Application;
import android.app.Instrumentation;
import android.content.ContentValues;
import android.content.Context;
import android.content.ContextWrapper;
import android.content.Intent;
import android.database.DatabaseErrorHandler;
import android.database.DatabaseUtils;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import android.os.Bundle;
import java.io.File;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

/** Checks the old notes schema and a save interrupted by Activity recreation. */
public final class NotesTest extends Instrumentation {
    private static final String DB="qa-notes-migration-test.db";
    private static final class IsolatedContext extends ContextWrapper {
        IsolatedContext(Context base){super(base);}
        @Override public Context getApplicationContext(){return this;}
        @Override public File getDatabasePath(String name){return super.getDatabasePath(DB);}
        @Override public SQLiteDatabase openOrCreateDatabase(String name,int mode,SQLiteDatabase.CursorFactory factory){return super.openOrCreateDatabase(DB,mode,factory);}
        @Override public SQLiteDatabase openOrCreateDatabase(String name,int mode,SQLiteDatabase.CursorFactory factory,DatabaseErrorHandler handler){return super.openOrCreateDatabase(DB,mode,factory,handler);}
    }
    private static Method method(Class<?> c,String n,Class<?>... p)throws Exception{Method m=c.getDeclaredMethod(n,p);m.setAccessible(true);return m;}
    private static Field field(Class<?> c,String n)throws Exception{Field f=c.getDeclaredField(n);f.setAccessible(true);return f;}
    private static void require(boolean value,String message){if(!value)throw new AssertionError(message);}
    private static long count(SQLiteDatabase db,String title){return DatabaseUtils.longForQuery(db,"SELECT count(*) FROM note WHERE title=?",new String[]{title});}
    private static boolean waitFor(java.util.concurrent.Callable<Boolean> condition,long timeout)throws Exception{
        long end=android.os.SystemClock.elapsedRealtime()+timeout;
        do{if(condition.call())return true;Thread.sleep(200);}while(android.os.SystemClock.elapsedRealtime()<end);
        return condition.call();
    }
    @Override public void onCreate(Bundle args){super.onCreate(args);start();}
    @Override public void onStart(){
        Bundle out=new Bundle();int result=0;Context base=getTargetContext();Context isolated=new IsolatedContext(base);
        SQLiteOpenHelper helper=null;Field singleton=null;Object previous=null;boolean created=false;
        Activity first=null;AtomicReference<Activity> restored=new AtomicReference<>();CountDownLatch release=new CountDownLatch(1);
        Application app=(Application)base.getApplicationContext();
        CountDownLatch resumed=new CountDownLatch(1);
        Application.ActivityLifecycleCallbacks callbacks=new Application.ActivityLifecycleCallbacks(){
            @Override public void onActivityCreated(Activity a,Bundle b){}
            @Override public void onActivityStarted(Activity a){}
            @Override public void onActivityResumed(Activity a){
                if(!a.getClass().getName().equals("app.moji.vault.KnowledgeActivity"))return;
                Activity initial=firstScreen.get();
                if(initial==null)firstScreen.compareAndSet(null,a);
                else if(a!=initial){restored.set(a);resumed.countDown();}
            }
            @Override public void onActivityPaused(Activity a){}
            @Override public void onActivityStopped(Activity a){}
            @Override public void onActivitySaveInstanceState(Activity a,Bundle b){}
            @Override public void onActivityDestroyed(Activity a){}
        };
        try{
            File file=base.getDatabasePath(DB);require(!file.exists(),"isolated test database already exists");
            SQLiteDatabase legacy=SQLiteDatabase.openOrCreateDatabase(file,null);created=true;
            legacy.execSQL("CREATE TABLE note (id INTEGER PRIMARY KEY AUTOINCREMENT, title TEXT NOT NULL, body TEXT NOT NULL, folder TEXT NOT NULL, tags TEXT NOT NULL, modified INTEGER NOT NULL, revision TEXT NOT NULL)");
            legacy.execSQL("CREATE INDEX note_recent ON note(modified DESC,id DESC)");
            ContentValues old=new ContentValues();old.put("title","Old note");old.put("body","Old body");old.put("folder","Old folder");old.put("tags","tag");old.put("modified",1234L);old.put("revision","legacy-revision");
            legacy.insertOrThrow("note",null,old);legacy.setVersion(1);legacy.close();

            Class<?> notes=base.getClassLoader().loadClass("app.moji.vault.NotesStore");
            Constructor<?> constructor=notes.getDeclaredConstructor(Context.class);constructor.setAccessible(true);
            helper=(SQLiteOpenHelper)constructor.newInstance(isolated);SQLiteDatabase db=helper.getWritableDatabase();
            require(db.getVersion()==2,"notes database was not upgraded");
            require(DatabaseUtils.longForQuery(db,"SELECT count(*) FROM note WHERE title='Old note' AND body='Old body' AND revision='legacy-revision'",null)==1,"migration changed an existing note");
            Method save=method(notes,"save",long.class,String.class,String.class,String.class,String.class,String.class,String.class);
            String token=UUID.randomUUID().toString();
            save.invoke(helper,0L,"","Draft","Body","","",token);
            save.invoke(helper,0L,"","Draft","Body","","",token);
            require(count(db,"Draft")==1,"retrying a draft created duplicates");
            boolean conflict=false;
            try{save.invoke(helper,0L,"","Changed draft","Body","","",token);}catch(InvocationTargetException expected){conflict=expected.getCause() instanceof IllegalStateException;}
            require(conflict&&count(db,"Draft")==1&&count(db,"Changed draft")==0,"changed drafts must not silently overwrite saved data");
            long draftId=DatabaseUtils.longForQuery(db,"SELECT id FROM note WHERE creation_token=?",new String[]{token});
            String draftRevision=DatabaseUtils.stringForQuery(db,"SELECT revision FROM note WHERE id=?",new String[]{Long.toString(draftId)});
            save.invoke(helper,draftId,draftRevision,"Edited draft","Body","","","");
            boolean staleConflict=false;
            try{save.invoke(helper,0L,"","Draft","Body","","",token);}catch(InvocationTargetException expected){staleConflict=expected.getCause() instanceof IllegalStateException;}
            require(staleConflict&&count(db,"Edited draft")==1&&count(db,"Draft")==0,"a stale retry must not undo an edited note");

            final SQLiteOpenHelper isolatedHelper=helper;String concurrentToken=UUID.randomUUID().toString();
            ExecutorService writers=Executors.newFixedThreadPool(2);CountDownLatch start=new CountDownLatch(1);
            Future<?> one=writers.submit(()->{start.await();save.invoke(isolatedHelper,0L,"","Concurrent","Body","","",concurrentToken);return null;});
            Future<?> two=writers.submit(()->{start.await();save.invoke(isolatedHelper,0L,"","Concurrent","Body","","",concurrentToken);return null;});
            start.countDown();one.get(20,TimeUnit.SECONDS);two.get(20,TimeUnit.SECONDS);writers.shutdown();
            require(count(db,"Concurrent")==1,"concurrent retries created duplicates");

            singleton=field(notes,"instance");previous=singleton.get(null);singleton.set(null,helper);
            app.registerActivityLifecycleCallbacks(callbacks);
            Intent open=new Intent().setClassName(base,"app.moji.vault.KnowledgeActivity").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            first=startActivitySync(open);firstScreen.set(first);
            Class<?> activityType=first.getClass();Method edit=method(activityType,"edit",String.class,long.class,String.class,String[].class);
            Method persist=method(activityType,"persist",boolean.class);Field ioField=field(activityType,"io"),tokenField=field(activityType,"creationToken");
            Activity original=first;
            runOnMainSync(()->{try{edit.invoke(original,"note",0L,"",new String[]{"Rotation draft","","Rotation body","",""});}catch(Exception e){throw new RuntimeException(e);}});
            String originalToken=(String)tokenField.get(original);require(!originalToken.isEmpty(),"new draft has no stable token");
            ExecutorService io=(ExecutorService)ioField.get(original);CountDownLatch blocked=new CountDownLatch(1);
            io.execute(()->{blocked.countDown();try{release.await(30,TimeUnit.SECONDS);}catch(InterruptedException e){Thread.currentThread().interrupt();}});
            require(blocked.await(20,TimeUnit.SECONDS),"could not pause the first save");
            runOnMainSync(()->{try{persist.invoke(original,false);original.recreate();}catch(Exception e){throw new RuntimeException(e);}});
            require(resumed.await(30,TimeUnit.SECONDS),"editor was not restored after recreation");
            Activity second=restored.get();require(originalToken.equals(tokenField.get(second)),"draft token was not restored");
            runOnMainSync(()->{try{persist.invoke(second,false);}catch(Exception e){throw new RuntimeException(e);}});
            require(waitFor(()->count(db,"Rotation draft")==1,20_000),"restored editor did not save");
            release.countDown();require(io.awaitTermination(20,TimeUnit.SECONDS),"original save did not finish");
            require(count(db,"Rotation draft")==1,"rotating while saving created duplicate notes");
            out.putString("result","PASS: old database migration, idempotent retries, concurrent saves and Activity recreation");
        }catch(Throwable e){result=1;Throwable cause=e instanceof InvocationTargetException&&e.getCause()!=null?e.getCause():e;out.putString("error",cause.toString());}
        finally{
            release.countDown();app.unregisterActivityLifecycleCallbacks(callbacks);
            try{
                Activity second=restored.get();if(second!=null){
                    ExecutorService secondIo=(ExecutorService)field(second.getClass(),"io").get(second);
                    runOnMainSync(second::finish);
                    waitFor(secondIo::isShutdown,10_000);secondIo.awaitTermination(20,TimeUnit.SECONDS);
                }
                if(first!=null&&!first.isFinishing()){Activity old=first;runOnMainSync(old::finish);}
                if(singleton!=null)singleton.set(null,previous);
                if(helper!=null)helper.close();if(created)base.deleteDatabase(DB);
            }catch(Throwable e){result=1;out.putString("cleanup_error",e.toString());}
        }
        finish(result,out);
    }
    private final AtomicReference<Activity> firstScreen=new AtomicReference<>();
}
