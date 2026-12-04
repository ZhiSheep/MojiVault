package test.moji.sky;

import android.app.Instrumentation;
import android.content.Context;
import android.content.ContextWrapper;
import android.content.SharedPreferences;
import android.database.DatabaseErrorHandler;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import android.os.Bundle;
import java.io.File;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.time.LocalDate;
import java.util.UUID;

/** Uses a uniquely named test database; never opens the user's date-records database. */
public final class SkyTest extends Instrumentation {
    private static final class IsolatedContext extends ContextWrapper {
        final String db,prefs;
        IsolatedContext(Context base,String suffix){super(base);db="qa-time-"+suffix+".db";prefs="qa-time-prefs-"+suffix;}
        @Override public Context getApplicationContext(){return this;}
        @Override public File getDatabasePath(String ignored){return super.getDatabasePath(db);}
        @Override public SQLiteDatabase openOrCreateDatabase(String ignored,int mode,SQLiteDatabase.CursorFactory factory){return super.openOrCreateDatabase(db,mode,factory);}
        @Override public SQLiteDatabase openOrCreateDatabase(String ignored,int mode,SQLiteDatabase.CursorFactory factory,DatabaseErrorHandler handler){return super.openOrCreateDatabase(db,mode,factory,handler);}
        @Override public SharedPreferences getSharedPreferences(String ignored,int mode){return super.getSharedPreferences(prefs,mode);}
    }
    @Override public void onCreate(Bundle args){super.onCreate(args);start();}
    private static void expect(boolean value,String message){if(!value)throw new AssertionError(message);}
    private static Method method(Class<?> cls,String name,Class<?>...args)throws Exception{Method m=cls.getDeclaredMethod(name,args);m.setAccessible(true);return m;}
    private static Field field(Class<?> cls,String name)throws Exception{Field f=cls.getDeclaredField(name);f.setAccessible(true);return f;}
    @Override public void onStart(){
        Bundle out=new Bundle();int result=0;Context base=getTargetContext();
        IsolatedContext context=new IsolatedContext(base,UUID.randomUUID().toString());SQLiteOpenHelper store=null;
        try{
            expect(!context.getDatabasePath("ignored").exists(),"test database already exists");
            Class<?> cls=base.getClassLoader().loadClass("app.moji.vault.DateRecords");
            Constructor<?> constructor=cls.getDeclaredConstructor(Context.class);constructor.setAccessible(true);
            Method save=method(cls,"save",long.class,String.class,String.class,LocalDate.class,int.class,int.class,String.class,String.class,String.class,int.class,String.class,int.class);
            Method find=method(cls,"find",long.class),setMode=method(cls,"setDisplayMode",long.class,String.class,int.class),valid=method(cls,"validDisplay",int.class);
            expect((boolean)valid.invoke(null,3)&&!(boolean)valid.invoke(null,4),"sky must be a valid independent mode");
            store=(SQLiteOpenHelper)constructor.newInstance(context);
            LocalDate due=LocalDate.of(2030,1,1);
            long sky=(long)save.invoke(store,0L,"","sky test",due,-1,0,"","clock","",0,null,3);
            long plain=(long)save.invoke(store,0L,"","plain test",due,-1,0,"","clock","",0,null,0);
            Object row=find.invoke(store,sky),other=find.invoke(store,plain);
            Field display=field(row.getClass(),"displayMode"),revision=field(row.getClass(),"revision");
            expect(display.getInt(row)==3&&display.getInt(other)==0,"each record retains its own display");
            String oldRevision=(String)revision.get(row);
            expect((boolean)setMode.invoke(store,sky,oldRevision,2),"change sky record to grid");
            expect(!(boolean)setMode.invoke(store,sky,oldRevision,3),"stale revision cannot overwrite a newer change");
            row=find.invoke(store,sky);expect(display.getInt(row)==2,"grid change persisted");
            expect((boolean)setMode.invoke(store,sky,(String)revision.get(row),3),"change back to sky");
            try{save.invoke(store,0L,"","bad mode",due,-1,0,"","clock","",0,null,4);throw new AssertionError("invalid display accepted");}
            catch(InvocationTargetException expected){expect(expected.getCause() instanceof IllegalArgumentException,"invalid display rejected");}
            store.close();store=(SQLiteOpenHelper)constructor.newInstance(context);
            expect(display.getInt(find.invoke(store,sky))==3&&display.getInt(find.invoke(store,plain))==0,"modes survive reopening without changing other rows");
            Class<?> clipboard=base.getClassLoader().loadClass("app.moji.vault.PrivateClipboard");
            android.content.ClipData clip=(android.content.ClipData)method(clipboard,"sensitive",String.class,String.class).invoke(null,"password","synthetic test");
            expect("synthetic test".contentEquals(clip.getItemAt(0).getText()),"copy keeps the intended value");
            if(android.os.Build.VERSION.SDK_INT>=33)expect(clip.getDescription().getExtras()!=null&&
                    clip.getDescription().getExtras().getBoolean(android.content.ClipDescription.EXTRA_IS_SENSITIVE),"credential copy must hide its system preview");
            out.putString("result","PASS: per-record display, persistence, revision conflict and sensitive clipboard");
        }catch(Throwable error){result=1;out.putString("result","FAIL: "+error);}
        finally{if(store!=null)store.close();base.deleteDatabase(context.db);base.deleteSharedPreferences(context.prefs);}
        finish(result,out);
    }
}
