package test.moji.store;

import android.app.Instrumentation;
import android.content.Context;
import android.content.ContextWrapper;
import android.content.SharedPreferences;
import android.database.DatabaseErrorHandler;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import android.os.Bundle;
import org.json.JSONObject;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.lang.reflect.*;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.Instant;
import java.util.List;

public class StoreTest extends Instrumentation {
 private static final String DB="qa-notifications-isolated.db", PREFIX="qa-notification-test-";
 private static final class IsolatedContext extends ContextWrapper {
  IsolatedContext(Context base){super(base);}
  @Override public Context getApplicationContext(){return this;}
  @Override public File getDatabasePath(String name){return super.getDatabasePath(DB);}
  @Override public SQLiteDatabase openOrCreateDatabase(String name,int mode,SQLiteDatabase.CursorFactory f){return super.openOrCreateDatabase(DB,mode,f);}
  @Override public SQLiteDatabase openOrCreateDatabase(String name,int mode,SQLiteDatabase.CursorFactory f,DatabaseErrorHandler e){return super.openOrCreateDatabase(DB,mode,f,e);}
  @Override public SharedPreferences getSharedPreferences(String name,int mode){return super.getSharedPreferences(PREFIX+name,mode);}
 }
 @Override public void onCreate(Bundle args){super.onCreate(args);start();}
 private static void expect(boolean ok,String msg){if(!ok)throw new AssertionError(msg);}
 private static Method method(Class<?> type,String name,Class<?>... args)throws Exception{Method m=type.getDeclaredMethod(name,args);m.setAccessible(true);return m;}
 private static Field field(Class<?> type,String name)throws Exception{Field f=type.getDeclaredField(name);f.setAccessible(true);return f;}
 @Override public void onStart(){
  Bundle output=new Bundle();int result=0;Context base=getTargetContext();Context ctx=new IsolatedContext(base);Object store=null,oldShared=null;Field shared=null;
  try{
   base.deleteDatabase(DB);
   base.deleteSharedPreferences(PREFIX+"notification-storage");
   base.deleteSharedPreferences(PREFIX+"notification-health");
   base.deleteSharedPreferences(PREFIX+"notification-rules");
   ClassLoader cl=base.getClassLoader();Class<?> storeType=cl.loadClass("app.moji.vault.NotificationStore"),sampleType=cl.loadClass("app.moji.vault.NotificationStore$Sample");
   Constructor<?> constructor=storeType.getDeclaredConstructor(Context.class);constructor.setAccessible(true);store=constructor.newInstance(ctx);
   Constructor<?> sample=sampleType.getDeclaredConstructor(String.class,String.class,String.class,String.class,String.class,long.class,boolean.class,boolean.class,boolean.class);sample.setAccessible(true);
   Method posted=method(storeType,"posted",sampleType),items=method(storeType,"items",long.class,long.class,String.class,String.class,int.class),trim=method(storeType,"trim",SQLiteDatabase.class,long.class),stats=method(storeType,"stats",LocalDate.class,String.class);
   SQLiteDatabase db=((SQLiteOpenHelper)store).getWritableDatabase();
   ctx.getSharedPreferences("notification-storage",0).edit().putInt("retention-days",0).commit();
   long now=System.currentTimeMillis(),yesterday=now-86_400_000L,old=now-9L*86_400_000L;
   String pkg="qa.moji.storage",key="baseline-regression";
   db.execSQL("INSERT INTO active(k,pkg,rid) VALUES(?,?,NULL)",new Object[]{key,pkg});
   posted.invoke(store,sample.newInstance(key,pkg,"full","Tester","yesterday",yesterday,false,false,true));
   posted.invoke(store,sample.newInstance(key,pkg,"full","Tester","today",now,false,false,true));
   posted.invoke(store,sample.newInstance(key,pkg,"full","Tester","today",now,false,false,false));
   List<?> previous=(List<?>)items.invoke(store,yesterday-1000,yesterday+1000,pkg,"",20);
   List<?> today=(List<?>)items.invoke(store,now-1000,now+1000,pkg,"",20);
   expect(previous.size()==1&&today.size()==1,"updates must appear in both selected time ranges");
   Object previousLast=field(previous.get(0).getClass(),"last").get(previous.get(0));
   expect("yesterday".equals(field(previousLast.getClass(),"body").get(previousLast)),"past selection must retain its own content");
   Object last=field(today.get(0).getClass(),"last").get(today.get(0));
   expect("today".equals(field(last.getClass(),"body").get(last)),"latest content should match selected range");
   Object todayStats=stats.invoke(store,Instant.ofEpochMilli(now).atZone(ZoneId.systemDefault()).toLocalDate(),pkg);
   expect(field(todayStats.getClass(),"total").getInt(todayStats)==1,"duplicate event must not increment statistics");
   String samePkg="qa.moji.repeated",sameKey="repeated-content";
   posted.invoke(store,sample.newInstance(sameKey,samePkg,"full","Sender","same text",yesterday,false,false,true));
   posted.invoke(store,sample.newInstance(sameKey,samePkg,"full","Sender","same text",now,false,false,true));
   posted.invoke(store,sample.newInstance(sameKey,samePkg,"full","Sender","same text",now,false,false,false));
   List<?> repeatPrevious=(List<?>)items.invoke(store,yesterday-1000,yesterday+1000,samePkg,"",20);
   List<?> repeatToday=(List<?>)items.invoke(store,now-1000,now+1000,samePkg,"",20);
   expect(repeatPrevious.size()==1&&repeatToday.size()==1,"identical new notifications must appear in both ranges");
   Object repeatHistory=method(storeType,"history",repeatToday.get(0).getClass(),int.class,long.class).invoke(store,repeatToday.get(0),0,0L);
   List<?> repeats=(List<?>)field(repeatHistory.getClass(),"lines").get(repeatHistory);
   expect(repeats.size()==2,"a genuine repeated event is recorded, but a duplicate callback is not");
   String searchPkg="qa.moji.range",searchKey="range-search";
   posted.invoke(store,sample.newInstance(searchKey,searchPkg,"full","Sender","first-yesterday",yesterday,false,false,true));
   posted.invoke(store,sample.newInstance(searchKey,searchPkg,"full","Sender","second-yesterday",yesterday+100,false,false,true));
   posted.invoke(store,sample.newInstance(searchKey,searchPkg,"full","Sender","today-only",now,false,false,true));
   expect(((List<?>)items.invoke(store,yesterday-1000,yesterday+1000,searchPkg,"today-only",20)).isEmpty(),"search must not use later dates");
   expect(((List<?>)items.invoke(store,now-1000,now+1000,searchPkg,"first-yesterday",20)).isEmpty(),"search must not use earlier dates");
   expect(((List<?>)items.invoke(store,yesterday-1000,yesterday+1000,searchPkg,"first-yesterday",20)).size()==1,"search must still find earlier versions within the selected range");
   String countKey="count-to-full";
   posted.invoke(store,sample.newInstance(countKey,pkg,"count","","",now,false,false,true));
   int recordsBefore;
   try(android.database.Cursor c=db.rawQuery("SELECT count(*) FROM records WHERE pkg=?",new String[]{pkg})){c.moveToFirst();recordsBefore=c.getInt(0);}
   posted.invoke(store,sample.newInstance(countKey,pkg,"full","Tester","now-recorded",now+10,false,false,true));
   try(android.database.Cursor c=db.rawQuery("SELECT count(*) FROM records WHERE pkg=?",new String[]{pkg})){c.moveToFirst();expect(c.getInt(0)==recordsBefore+1,"switching from count to full must start recording");}
   String retentionKey="retention-recent-update";
   posted.invoke(store,sample.newInstance(retentionKey,pkg,"full","Retention","expired",old,false,false,true));
   posted.invoke(store,sample.newInstance(retentionKey,pkg,"full","Retention","recent",now-2000,false,false,true));
   String sameRetentionPkg="qa.moji.retention",sameRetentionKey="same-content-retention";
   posted.invoke(store,sample.newInstance(sameRetentionKey,sameRetentionPkg,"full","Retention","same content",old,false,false,true));
   posted.invoke(store,sample.newInstance(sameRetentionKey,sameRetentionPkg,"full","Retention","same content",now-2000,false,false,true));
   ctx.getSharedPreferences("notification-storage",0).edit().putInt("retention-days",7).commit();
   field(storeType,"nextPrune").setLong(store,0L);
   db.beginTransaction();try{trim.invoke(store,db,now);db.setTransactionSuccessful();}finally{db.endTransaction();}
   List<?> recent=(List<?>)items.invoke(store,now-3000,now-1000,pkg,"",20);
   expect(recent.size()==1,"recent update of older notification must survive retention");
   Object lastRecent=field(recent.get(0).getClass(),"last").get(recent.get(0));
   expect("recent".equals(field(lastRecent.getClass(),"body").get(lastRecent)),"recent version should be readable");
   Class<?> itemType=cl.loadClass("app.moji.vault.NotificationStore$Item");
   Object history=method(storeType,"history",itemType,int.class,long.class).invoke(store,recent.get(0),0,0L);
   List<?> lines=(List<?>)field(history.getClass(),"lines").get(history);
   expect(lines.size()==1&&"recent".equals(field(lines.get(0).getClass(),"body").get(lines.get(0))),"history must discard only expired versions");
   List<?> retainedRepeat=(List<?>)items.invoke(store,now-3000,now-1000,sameRetentionPkg,"",20);
   expect(retainedRepeat.size()==1,"a recent identical notification must survive expiry of the older version");
   Object repeatRetainedHistory=method(storeType,"history",itemType,int.class,long.class).invoke(store,retainedRepeat.get(0),0,0L);
   expect(((List<?>)field(repeatRetainedHistory.getClass(),"lines").get(repeatRetainedHistory)).size()==1,"only the recent repeated version remains after expiry");
   shared=field(storeType,"shared");oldShared=shared.get(null);shared.set(null,store);
   ByteArrayOutputStream out=new ByteArrayOutputStream();Class<?> exporter=cl.loadClass("app.moji.vault.NotificationExport");
   method(exporter,"write",Context.class,java.io.OutputStream.class).invoke(null,ctx,out);
   boolean recentExported=false,expiredExported=false;
   for(String line:out.toString(StandardCharsets.UTF_8).split("\\n")){
    JSONObject value=new JSONObject(line);if("notification_version".equals(value.optString("type"))){
     recentExported|="recent".equals(value.optString("body"));expiredExported|="expired".equals(value.optString("body"));
    }
   }
   expect(recentExported&&!expiredExported,"export must include recent updates, not expired content");
   output.putString("result","PASS: baseline, repeated notifications, duplicate callbacks, range search, count-to-full, retention and export");
  }catch(Throwable error){result=1;Throwable cause=error instanceof InvocationTargetException&&error.getCause()!=null?error.getCause():error;output.putString("error",cause.toString());}
  finally{
   try{if(shared!=null)shared.set(null,oldShared);if(store!=null)((SQLiteOpenHelper)store).close();base.deleteDatabase(DB);
    base.deleteSharedPreferences(PREFIX+"notification-storage");base.deleteSharedPreferences(PREFIX+"notification-health");base.deleteSharedPreferences(PREFIX+"notification-rules");}
   catch(Throwable ignored){}
  }
  finish(result,output);
 }
}
