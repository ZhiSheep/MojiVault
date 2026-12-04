package app.moji.vault;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import java.time.LocalDate;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Local date records, independent of the encrypted password vault. */
final class DateRecords extends SQLiteOpenHelper {
    static final int COUNTDOWN=0,ANNIVERSARY=1;
    static final int DISPLAY_SIMPLE=0,DISPLAY_PROGRESS=1,DISPLAY_BLOCKS=2,DISPLAY_SKY=3;
    private static DateRecords instance;
    private static final String[] COLUMNS={"id","name","anchor","cycle","note","revision","time_minute","icon","image_uri","kind","created_at","display_mode"};
    private final int legacyDisplayMode;

    static synchronized DateRecords get(Context c){
        if(instance==null)instance=new DateRecords(c.getApplicationContext());
        return instance;
    }
    private DateRecords(Context c){
        super(c,"date-records.db",null,6);
        int mode=c.getSharedPreferences("time-display",0).getInt("mode",DISPLAY_SIMPLE);
        legacyDisplayMode=validDisplay(mode)?mode:DISPLAY_SIMPLE;
        setWriteAheadLoggingEnabled(true);
    }
    @Override public void onCreate(SQLiteDatabase db){
        db.execSQL("CREATE TABLE date_record (id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT NOT NULL, "
                +"anchor INTEGER NOT NULL, cycle INTEGER NOT NULL, note TEXT NOT NULL, revision TEXT NOT NULL, "
                +"time_minute INTEGER NOT NULL DEFAULT -1, icon TEXT NOT NULL DEFAULT 'clock', image_uri TEXT NOT NULL DEFAULT '', "
                +"kind INTEGER NOT NULL DEFAULT 0, created_at INTEGER NOT NULL DEFAULT 0, creation_token TEXT, display_mode INTEGER NOT NULL DEFAULT 0)");
        db.execSQL("CREATE UNIQUE INDEX date_creation_token ON date_record(creation_token)");
    }
    @Override public void onUpgrade(SQLiteDatabase db,int oldVersion,int newVersion){
        if(oldVersion<2)db.execSQL("ALTER TABLE date_record ADD COLUMN time_minute INTEGER NOT NULL DEFAULT -1");
        if(oldVersion<3){db.execSQL("ALTER TABLE date_record ADD COLUMN icon TEXT NOT NULL DEFAULT 'clock'");
            db.execSQL("ALTER TABLE date_record ADD COLUMN image_uri TEXT NOT NULL DEFAULT ''");}
        if(oldVersion<4){db.execSQL("ALTER TABLE date_record ADD COLUMN kind INTEGER NOT NULL DEFAULT 0");
            db.execSQL("ALTER TABLE date_record ADD COLUMN created_at INTEGER NOT NULL DEFAULT 0");}
        if(oldVersion<5){db.execSQL("ALTER TABLE date_record ADD COLUMN creation_token TEXT");
            db.execSQL("CREATE UNIQUE INDEX date_creation_token ON date_record(creation_token)");}
        if(oldVersion<6){db.execSQL("ALTER TABLE date_record ADD COLUMN display_mode INTEGER NOT NULL DEFAULT 0");
            if(legacyDisplayMode!=DISPLAY_SIMPLE)db.execSQL("UPDATE date_record SET display_mode=?",new Object[]{legacyDisplayMode});}
    }
    static boolean validDisplay(int mode){return mode>=DISPLAY_SIMPLE&&mode<=DISPLAY_SKY;}
    static final class Row {
        final long id,createdAt;
        final String name,note,revision,icon,imageUri;
        final LocalDate anchor;
        final int cycle,timeMinute,kind,displayMode;
        Row(Cursor c){
            id=c.getLong(0);name=c.getString(1);anchor=LocalDate.ofEpochDay(c.getLong(2));
            cycle=c.getInt(3);note=c.getString(4);revision=c.getString(5);timeMinute=c.getInt(6);icon=c.getString(7);imageUri=c.getString(8);
            kind=c.getInt(9);createdAt=c.getLong(10);int display=c.getInt(11);displayMode=validDisplay(display)?display:DISPLAY_SIMPLE;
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
        return saveInternal(id,revision,name,anchor,timeMinute,cycle,note,icon,imageUri,null,null,null);
    }
    long save(long id,String revision,String name,LocalDate anchor,int timeMinute,int cycle,String note,String icon,String imageUri,int kind){
        return saveInternal(id,revision,name,anchor,timeMinute,cycle,note,icon,imageUri,kind,null,null);
    }
    long save(long id,String revision,String name,LocalDate anchor,int timeMinute,int cycle,String note,String icon,String imageUri,int kind,String creationToken){
        return saveInternal(id,revision,name,anchor,timeMinute,cycle,note,icon,imageUri,kind,creationToken,null);
    }
    long save(long id,String revision,String name,LocalDate anchor,int timeMinute,int cycle,String note,String icon,String imageUri,int kind,String creationToken,int displayMode){
        return saveInternal(id,revision,name,anchor,timeMinute,cycle,note,icon,imageUri,kind,creationToken,displayMode);
    }
    private long saveInternal(long id,String revision,String name,LocalDate anchor,int timeMinute,int cycle,String note,String icon,String imageUri,Integer kind,String creationToken,Integer displayMode){
        String clean=name==null?"":name.trim();
        String memo=note==null?"":note.trim();
        if(clean.isEmpty())throw new IllegalArgumentException("请填写名称");
        if(clean.length()>80||memo.length()>1000)throw new IllegalArgumentException("内容过长");
        if(anchor==null||anchor.getYear()<1900||anchor.getYear()>2100)throw new IllegalArgumentException("请选择 1900 至 2100 年的日期");
        if(cycle<DateMath.ONCE||cycle>DateMath.YEARLY)throw new IllegalArgumentException("请选择重复方式");
        if(timeMinute< -1||timeMinute>=24*60)throw new IllegalArgumentException("请输入有效的时间");
        if(!TimeVisuals.validIcon(icon))throw new IllegalArgumentException("请选择有效图标");
        if(imageUri==null||(!imageUri.isEmpty()&&!TimeImageChoice.isNone(imageUri)&&!imageUri.startsWith("content://")&&!TimeRandomPhoto.owns(imageUri)))throw new IllegalArgumentException("图片地址无效");
        if(kind!=null&&kind!=COUNTDOWN&&kind!=ANNIVERSARY)throw new IllegalArgumentException("请选择有效的记录类型");
        if(displayMode!=null&&!validDisplay(displayMode))throw new IllegalArgumentException("请选择有效的展示方式");
        if(id==0&&creationToken!=null){
            try{if(!UUID.fromString(creationToken).toString().equals(creationToken))throw new IllegalArgumentException();}
            catch(IllegalArgumentException invalid){throw new IllegalArgumentException("创建标识无效",invalid);}
        }
        ContentValues values=new ContentValues();values.put("name",clean);values.put("anchor",anchor.toEpochDay());
        values.put("time_minute",timeMinute);values.put("cycle",cycle);values.put("note",memo);values.put("icon",icon);values.put("image_uri",imageUri);values.put("revision",UUID.randomUUID().toString());
        if(kind!=null)values.put("kind",kind);
        if(displayMode!=null)values.put("display_mode",displayMode);
        SQLiteDatabase db=getWritableDatabase();
        if(id==0){
            values.put("created_at",System.currentTimeMillis());
            if(creationToken==null)return db.insertOrThrow("date_record",null,values);
            db.beginTransaction();
            try{
                try(Cursor cursor=db.query("date_record",COLUMNS,"creation_token=?",new String[]{creationToken},null,null,null,"1")){
                    if(cursor.moveToFirst()){
                        Row existing=new Row(cursor);
                        boolean same=existing.name.equals(clean)&&existing.anchor.equals(anchor)&&existing.timeMinute==timeMinute
                                &&existing.cycle==cycle&&existing.note.equals(memo)&&existing.icon.equals(icon)
                                &&existing.imageUri.equals(imageUri)&&existing.kind==(kind==null?COUNTDOWN:kind)
                                &&(displayMode==null||existing.displayMode==displayMode);
                        if(!same)throw new IllegalStateException("这条记录已保存，但内容已变化，请返回列表查看");
                        db.setTransactionSuccessful();return existing.id;
                    }
                }
                values.put("creation_token",creationToken);
                long inserted=db.insertOrThrow("date_record",null,values);
                db.setTransactionSuccessful();return inserted;
            }finally{db.endTransaction();}
        }
        if(db.update("date_record",values,"id=? AND revision=?",new String[]{String.valueOf(id),revision})!=1)
            throw new IllegalStateException("记录已变更，请返回后重新打开");
        return id;
    }
    boolean remove(long id,String revision){
        return getWritableDatabase().delete("date_record","id=? AND revision=?",new String[]{String.valueOf(id),revision})==1;
    }
    boolean setDisplayMode(long id,String revision,int mode){
        if(revision==null||!validDisplay(mode))return false;
        ContentValues values=new ContentValues();values.put("display_mode",mode);values.put("revision",UUID.randomUUID().toString());
        return getWritableDatabase().update("date_record",values,"id=? AND revision=?",new String[]{Long.toString(id),revision})==1;
    }
    /** Set an explicit progress start for an old countdown without overwriting concurrent edits. */
    boolean setProgressStart(long id,String revision,LocalDate expectedOccurrence){
        if(revision==null||expectedOccurrence==null)return false;
        SQLiteDatabase db=getWritableDatabase();db.beginTransaction();
        try{
            Row row=find(id);Instant now=Instant.now();ZoneId zone=ZoneId.systemDefault();
            if(row==null||!revision.equals(row.revision)||row.kind!=COUNTDOWN||row.createdAt!=0)return false;
            LocalDate upcoming=DateMath.upcoming(row.anchor,row.cycle,row.timeMinute,now,zone);
            if(!expectedOccurrence.equals(upcoming)||DateMath.completed(upcoming,row.timeMinute,now,zone))return false;
            ContentValues values=new ContentValues();values.put("created_at",now.toEpochMilli());values.put("revision",UUID.randomUUID().toString());
            boolean changed=db.update("date_record",values,"id=? AND revision=? AND created_at=0 AND kind=?",
                    new String[]{Long.toString(id),revision,Integer.toString(COUNTDOWN)})==1;
            if(changed)db.setTransactionSuccessful();return changed;
        }finally{db.endTransaction();}
    }
    boolean usesImage(String uri){
        try(Cursor c=getReadableDatabase().query("date_record",new String[]{"id"},"image_uri=?",new String[]{uri},null,null,null,"1")){return c.moveToFirst();}
    }
}
