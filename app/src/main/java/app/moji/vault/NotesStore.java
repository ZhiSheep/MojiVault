package app.moji.vault;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteConstraintException;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Local text notes; existing web bookmarks remain in their original database. */
final class NotesStore extends SQLiteOpenHelper {
    private static final String FILE="knowledge-notes.db";
    private static final String[] COLUMNS={"id","title","body","folder","tags","modified","revision"};
    private static NotesStore instance;
    static synchronized NotesStore get(Context context){
        if(instance==null)instance=new NotesStore(context.getApplicationContext());return instance;
    }
    private NotesStore(Context context){super(context,FILE,null,2);setWriteAheadLoggingEnabled(true);}
    @Override public void onCreate(SQLiteDatabase db){
        db.execSQL("CREATE TABLE note (id INTEGER PRIMARY KEY AUTOINCREMENT, title TEXT NOT NULL, body TEXT NOT NULL, folder TEXT NOT NULL, tags TEXT NOT NULL, modified INTEGER NOT NULL, revision TEXT NOT NULL, creation_token TEXT)");
        db.execSQL("CREATE INDEX note_recent ON note(modified DESC,id DESC)");
        db.execSQL("CREATE UNIQUE INDEX note_creation_token ON note(creation_token)");
    }
    @Override public void onUpgrade(SQLiteDatabase db,int oldVersion,int newVersion){
        if(oldVersion==1&&newVersion==2){
            db.execSQL("ALTER TABLE note ADD COLUMN creation_token TEXT");
            db.execSQL("CREATE UNIQUE INDEX note_creation_token ON note(creation_token)");
            return;
        }
        throw new IllegalStateException("Unsupported notes database version");
    }
    static final class Row {
        final long id,modified; final String title,body,folder,tags,revision;
        Row(Cursor c){id=c.getLong(0);title=c.getString(1);body=c.getString(2);folder=c.getString(3);tags=c.getString(4);modified=c.getLong(5);revision=c.getString(6);}
    }
    static int count(Context c){
        if(!c.getDatabasePath(FILE).exists())return 0;
        try(Cursor cur=get(c).getReadableDatabase().rawQuery("SELECT count(*) FROM note",null)){return cur.moveToFirst()?cur.getInt(0):0;}
    }
    List<String> folders(){
        List<String> all=new ArrayList<>();
        try(Cursor c=getReadableDatabase().rawQuery("SELECT DISTINCT folder FROM note ORDER BY folder COLLATE NOCASE",null)){while(c.moveToNext())all.add(c.getString(0));}
        return all;
    }
    List<Row> rows(String query,String folder,int limit){
        return rows(query,folder,limit,java.util.Collections.emptySet());
    }
    List<Row> rows(String query,String folder,int limit,java.util.Set<Long> pins){
        String order="modified DESC,id DESC";
        if(!pins.isEmpty()){
            StringBuilder ids=new StringBuilder();
            for(long id:pins){if(ids.length()>0)ids.append(',');ids.append(id);}
            order="CASE WHEN id IN ("+ids+") THEN 0 ELSE 1 END,"+order;
        }

        String selection=null;String[] args=null;
        if(!query.trim().isEmpty()){
            String term="%"+query.trim().replace("\\","\\\\").replace("%","\\%").replace("_","\\_")+"%";
            selection="(title LIKE ? ESCAPE '\\' OR body LIKE ? ESCAPE '\\' OR folder LIKE ? ESCAPE '\\' OR tags LIKE ? ESCAPE '\\')";
            args=new String[]{term,term,term,term};
        }
        if(!folder.isEmpty()){
            selection=selection==null?"folder=?":selection+" AND folder=?";
            args=args==null?new String[]{folder}:java.util.Arrays.copyOf(args,args.length+1);args[args.length-1]=folder;
        }
        List<Row> all=new ArrayList<>();
        try(Cursor c=getReadableDatabase().query("note",COLUMNS,selection,args,null,null,order,limit>0?String.valueOf(limit):null)){while(c.moveToNext())all.add(new Row(c));}
        return all;
    }
    Row created(String token){
        try(Cursor c=getReadableDatabase().query("note",COLUMNS,"creation_token=?",new String[]{token},null,null,null)){return c.moveToFirst()?new Row(c):null;}
    }
    Row find(long id){
        try(Cursor c=getReadableDatabase().query("note",COLUMNS,"id=?",new String[]{String.valueOf(id)},null,null,null)){return c.moveToFirst()?new Row(c):null;}
    }
    void save(long id,String expected,String title,String body,String folder,String tags,String creationToken){
        title=title.trim();folder=folder.trim();tags=tags.trim();
        if(title.isEmpty()&&body.trim().isEmpty())throw new IllegalArgumentException("请填写标题或正文");
        if(title.length()>160||body.length()>50000||folder.length()>80||tags.length()>240)throw new IllegalArgumentException("笔记内容过长");
        if(title.isEmpty()){
            title=body.trim().split("\\r?\\n",2)[0].trim();
            if(title.length()>80)title=title.substring(0,Character.isHighSurrogate(title.charAt(79))?79:80);
        }
        ContentValues v=new ContentValues();v.put("title",title);v.put("body",body);v.put("folder",folder.isEmpty()?"未分类":folder);v.put("tags",tags);v.put("modified",System.currentTimeMillis());v.put("revision",UUID.randomUUID().toString());
        if(id==0){
            if(creationToken==null||creationToken.isEmpty()||creationToken.length()>64)throw new IllegalArgumentException("无法保存笔记，请重新打开编辑页");
            v.put("creation_token",creationToken);SQLiteDatabase db=getWritableDatabase();
            try{db.insertOrThrow("note",null,v);}
            catch(SQLiteConstraintException duplicate){
                // The same draft may be submitted again after the Activity is recreated.
                try(Cursor c=db.query("note",new String[]{"title","body","folder","tags"},"creation_token=?",new String[]{creationToken},null,null,null)){
                    if(!c.moveToFirst())throw duplicate;
                    if(!c.getString(0).equals(v.getAsString("title"))||!c.getString(1).equals(v.getAsString("body"))||
                            !c.getString(2).equals(v.getAsString("folder"))||!c.getString(3).equals(v.getAsString("tags")))
                        throw new IllegalStateException("这条笔记已经保存，内容有变化，请返回后重新打开");
                }
            }
        }else if(getWritableDatabase().update("note",v,"id=? AND revision=?",new String[]{String.valueOf(id),expected})!=1)throw new IllegalStateException("笔记已变更，请返回后重新打开");
    }
    boolean remove(long id,String expected){return getWritableDatabase().delete("note","id=? AND revision=?",new String[]{String.valueOf(id),expected})==1;}
}
