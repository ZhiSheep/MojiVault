package app.moji.vault;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Local date records, independent of the encrypted password vault. */
final class DateRecords extends SQLiteOpenHelper {
    private static DateRecords instance;
    private static final String[] COLUMNS={"id","name","anchor","cycle","note","revision","time_minute","icon","image_uri"};

    static synchronized DateRecords get(Context c){
        if(instance==null)instance=new DateRecords(c.getApplicationContext());
        return instance;
    }
    private DateRecords(Context c){super(c,"date-records.db",null,3);setWriteAheadLoggingEnabled(true);}
    @Override public void onCreate(SQLiteDatabase db){
        db.execSQL("CREATE TABLE date_record (id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT NOT NULL, "
                +"anchor INTEGER NOT NULL, cycle INTEGER NOT NULL, note TEXT NOT NULL, revision TEXT NOT NULL, "
                +"time_minute INTEGER NOT NULL DEFAULT -1, icon TEXT NOT NULL DEFAULT 'clock', image_uri TEXT NOT NULL DEFAULT '')");
    }
    @Override public void onUpgrade(SQLiteDatabase db,int oldVersion,int newVersion){
        if(oldVersion<2)db.execSQL("ALTER TABLE date_record ADD COLUMN time_minute INTEGER NOT NULL DEFAULT -1");
        if(oldVersion<3){db.execSQL("ALTER TABLE date_record ADD COLUMN icon TEXT NOT NULL DEFAULT 'clock'");
            db.execSQL("ALTER TABLE date_record ADD COLUMN image_uri TEXT NOT NULL DEFAULT ''");}
    }
    static final class Row {
        final long id;
        final String name,note,revision,icon,imageUri;
        final LocalDate anchor;
        final int cycle,timeMinute;
        Row(Cursor c){
            id=c.getLong(0);name=c.getString(1);anchor=LocalDate.ofEpochDay(c.getLong(2));
            cycle=c.getInt(3);note=c.getString(4);revision=c.getString(5);timeMinute=c.getInt(6);icon=c.getString(7);imageUri=c.getString(8);
        }
        LocalDate due(LocalDate today){return DateMath.next(anchor,cycle,today);}
    }
    List<Row> all(LocalDate today){
        List<Row> result=new ArrayList<>();
        try(Cursor c=getReadableDatabase().query("date_record",COLUMNS,null,null,null,null,null)){
            while(c.moveToNext())result.add(new Row(c));
        }
        result.sort((a,b)->{
            LocalDate x=a.due(today),y=b.due(today);
            boolean pastX=x.isBefore(today),pastY=y.isBefore(today);
            if(pastX!=pastY)return pastX?1:-1;
            int order=pastX?y.compareTo(x):x.compareTo(y);
            return order!=0?order:Long.compare(a.id,b.id);
        });
        return result;
    }
    Row find(long id){
        try(Cursor c=getReadableDatabase().query("date_record",COLUMNS,"id=?",new String[]{String.valueOf(id)},null,null,null)){
            return c.moveToFirst()?new Row(c):null;
        }
    }
    long save(long id,String revision,String name,LocalDate anchor,int timeMinute,int cycle,String note,String icon,String imageUri){
        String clean=name==null?"":name.trim();
        String memo=note==null?"":note.trim();
        if(clean.isEmpty())throw new IllegalArgumentException("请填写名称");
        if(clean.length()>80||memo.length()>1000)throw new IllegalArgumentException("内容过长");
        if(anchor==null||anchor.getYear()<1900||anchor.getYear()>2100)throw new IllegalArgumentException("请选择 1900 至 2100 年的日期");
        if(cycle<DateMath.ONCE||cycle>DateMath.YEARLY)throw new IllegalArgumentException("请选择重复方式");
        if(timeMinute< -1||timeMinute>=24*60)throw new IllegalArgumentException("请输入有效的时间");
        if(!TimeVisuals.validIcon(icon))throw new IllegalArgumentException("请选择有效图标");
        if(imageUri==null||(!imageUri.isEmpty()&&!imageUri.startsWith("content://")))throw new IllegalArgumentException("图片地址无效");
        ContentValues values=new ContentValues();values.put("name",clean);values.put("anchor",anchor.toEpochDay());
        values.put("time_minute",timeMinute);values.put("cycle",cycle);values.put("note",memo);values.put("icon",icon);values.put("image_uri",imageUri);values.put("revision",UUID.randomUUID().toString());
        SQLiteDatabase db=getWritableDatabase();
        if(id==0)return db.insertOrThrow("date_record",null,values);
        if(db.update("date_record",values,"id=? AND revision=?",new String[]{String.valueOf(id),revision})!=1)
            throw new IllegalStateException("记录已变更，请返回后重新打开");
        return id;
    }
    boolean remove(long id,String revision){
        return getWritableDatabase().delete("date_record","id=? AND revision=?",new String[]{String.valueOf(id),revision})==1;
    }
    boolean usesImage(String uri){
        try(Cursor c=getReadableDatabase().query("date_record",new String[]{"id"},"image_uri=?",new String[]{uri},null,null,null,"1")){return c.moveToFirst();}
    }
}
