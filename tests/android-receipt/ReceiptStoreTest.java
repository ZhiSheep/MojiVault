package test.moji.receipt;

import android.app.Instrumentation;
import android.content.Context;
import android.content.ContextWrapper;
import android.database.DatabaseErrorHandler;
import android.database.sqlite.SQLiteDatabase;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.os.Bundle;
import android.util.Base64;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;

/** Runs against an isolated database on a disposable emulator, without touching the real receipt box. */
public final class ReceiptStoreTest extends Instrumentation {
    private static final String DB="qa-receipt-isolated.db",ALIAS="moji.receipt.snapshot.v1";
    private static final class Isolated extends ContextWrapper {
        Isolated(Context base){super(base);}
        @Override public Context getApplicationContext(){return this;}
        @Override public File getDatabasePath(String name){return super.getDatabasePath(DB);}
        @Override public SQLiteDatabase openOrCreateDatabase(String n,int m,SQLiteDatabase.CursorFactory f){return super.openOrCreateDatabase(DB,m,f);}
        @Override public SQLiteDatabase openOrCreateDatabase(String n,int m,SQLiteDatabase.CursorFactory f,DatabaseErrorHandler e){return super.openOrCreateDatabase(DB,m,f,e);}
    }
    @Override public void onCreate(Bundle args){super.onCreate(args);start();}
    private static void expect(boolean ok,String msg){if(!ok)throw new AssertionError(msg);}
    @Override public void onStart(){
        Bundle out=new Bundle();Context base=getTargetContext();SQLiteDatabase db=null;Object store=null;boolean existed=true,success=false;
        try{
            base.deleteDatabase(DB);
            KeyStore keys=KeyStore.getInstance("AndroidKeyStore");keys.load(null);existed=keys.containsAlias(ALIAS);
            ClassLoader cl=base.getClassLoader();Class<?> storeType=cl.loadClass("app.moji.vault.ReceiptStore");
            Constructor<?> storeCtor=storeType.getDeclaredConstructor(Context.class);storeCtor.setAccessible(true);store=storeCtor.newInstance(new Isolated(base));
            db=(SQLiteDatabase)storeType.getMethod("getWritableDatabase").invoke(store);
            Class<?> kind=cl.loadClass("app.moji.vault.ReceiptKind");Class<?> item=cl.loadClass("app.moji.vault.ReceiptItem");
            Object note=Enum.valueOf((Class)kind,"NOTE"),photo=Enum.valueOf((Class)kind,"PHOTO");
            Constructor<?> itemCtor=item.getConstructor(String.class,kind,Long.class,String.class,String.class,long.class,String.class);
            Object a=itemCtor.newInstance("note:1",note,1000L,"PRIVATE-RECEIPT-TITLE","secret detail",0L,"");
            Object b=itemCtor.newInstance("photo:1",photo,null,"照片 1","",0L,"c2FtcGxlLXRodW1ibmFpbA==");
            Class<?> docType=cl.loadClass("app.moji.vault.ReceiptDocument");
            Constructor<?> docCtor=docType.getConstructor(String.class,LocalDate.class,long.class,int.class,List.class,String.class);
            Object first=docCtor.newInstance("qa-one",LocalDate.of(2026,12,4),12345L,0,Arrays.asList(a,b),"Asia/Shanghai");
            Object second=docCtor.newInstance("qa-two",LocalDate.of(2026,12,5),12346L,1,Arrays.asList(a),"UTC");
            Method save=storeType.getMethod("save",docType),read=storeType.getMethod("read",String.class);
            save.invoke(store,first);save.invoke(store,second);
            expect(first.equals(read.invoke(store,"qa-one")),"encrypted receipt did not round-trip");
            byte[] sealed;try(Cursor c=db.rawQuery("SELECT payload FROM receipt WHERE id=?",new String[]{"qa-one"})){expect(c.moveToFirst(),"missing row");sealed=c.getBlob(0);}
            String raw=new String(sealed,StandardCharsets.ISO_8859_1);
            expect(!raw.contains("PRIVATE-RECEIPT-TITLE")&&!raw.contains("secret detail"),"private content was stored in plaintext");
            db.execSQL("UPDATE receipt SET day=? WHERE id=?",new Object[]{"2026-12-06","qa-one"});
            boolean rejected=false;try{read.invoke(store,"qa-one");}catch(java.lang.reflect.InvocationTargetException expected){rejected=true;}
            expect(rejected,"tampered metadata must fail authentication");
            db.execSQL("UPDATE receipt SET day=? WHERE id=?",new Object[]{"2026-12-04","qa-one"});
            expect(first.equals(read.invoke(store,"qa-one")),"valid data should remain readable after restoring metadata");
            List<?> one=(List<?>)storeType.getMethod("list",int.class).invoke(store,1);expect(one.size()==1,"history limit");
            expect((Boolean)storeType.getMethod("delete",String.class).invoke(store,"qa-one"),"delete failed");
            expect(read.invoke(store,"qa-one")==null && second.equals(read.invoke(store,"qa-two")),"delete affected another receipt");
            Class<?> renderer=cl.loadClass("app.moji.vault.ReceiptRenderer");Object instance=renderer.getField("INSTANCE").get(null);
            Bitmap bitmap=(Bitmap)renderer.getMethod("render",docType).invoke(instance,second);
            expect(bitmap.getWidth()==720&&bitmap.getHeight()>300&&bitmap.getHeight()<=7600,"receipt image dimensions");bitmap.recycle();
            Bitmap sample=Bitmap.createBitmap(6,8,Bitmap.Config.ARGB_8888);sample.eraseColor(Color.rgb(210,40,35));
            ByteArrayOutputStream encoded=new ByteArrayOutputStream();sample.compress(Bitmap.CompressFormat.JPEG,85,encoded);sample.recycle();
            Object picture=itemCtor.newInstance("photo:valid",photo,null,"照片 1","",0L,Base64.encodeToString(encoded.toByteArray(),Base64.NO_WRAP));
            Object photoDoc=docCtor.newInstance("qa-photo",LocalDate.of(2026,12,4),12347L,0,Arrays.asList(picture),"UTC");
            Bitmap stamp=(Bitmap)renderer.getMethod("render",docType).invoke(instance,photoDoc);
            expect(stamp.getWidth()==720&&stamp.getHeight()<=7600,"photo receipt dimensions");
            expect(Color.alpha(stamp.getPixel(0,18))==0,"photo paper perforations must be transparent");
            int imagePixel=stamp.getPixel(360,200);
            expect(Color.red(imagePixel)>150&&Color.green(imagePixel)<100,"selected photo is missing from photo receipt");stamp.recycle();
            success=true;out.putString("result","PASS: encrypted snapshots, tamper detection, deletion, receipt and photo-paper rendering");
        }catch(Throwable failure){out.putString("result","FAIL: "+failure);}
        finally{
            try{if(store!=null)((android.database.sqlite.SQLiteOpenHelper)store).close();}catch(Exception ignored){}
            base.deleteDatabase(DB);
            if(!existed)try{KeyStore keys=KeyStore.getInstance("AndroidKeyStore");keys.load(null);keys.deleteEntry(ALIAS);}catch(Exception ignored){}
            finish(success?0:1,out);
        }
    }
}
