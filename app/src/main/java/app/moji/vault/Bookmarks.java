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

/** Single source of truth shared by the native bookmark manager and isolated reader. */
final class Bookmarks extends SQLiteOpenHelper {
    private static final String FILE = "web-bookmarks.db";
    private static final String[] COLUMNS = {"id", "url", "title", "folder", "tags", "note", "revision", "modified"};
    private static Bookmarks instance;

    static synchronized Bookmarks get(Context context) {
        if (instance == null) instance = new Bookmarks(context.getApplicationContext());
        return instance;
    }

    private Bookmarks(Context context) {
        super(context, FILE, null, 1);
        setWriteAheadLoggingEnabled(true);
    }

    @Override public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE bookmark (id INTEGER PRIMARY KEY AUTOINCREMENT, url TEXT NOT NULL UNIQUE, "
                + "title TEXT NOT NULL, folder TEXT NOT NULL, tags TEXT NOT NULL, note TEXT NOT NULL, "
                + "modified INTEGER NOT NULL, revision TEXT NOT NULL)");
        db.execSQL("CREATE INDEX bookmark_recent ON bookmark(modified DESC,id DESC)");
    }

    @Override public void onUpgrade(SQLiteDatabase db, int previous, int next) {
        throw new IllegalStateException("Unsupported bookmark database version");
    }

    static final class Row {
        final long id, modified;
        final String url, title, folder, tags, note, revision;

        Row(Cursor c) {
            id = c.getLong(0);
            url = c.getString(1);
            title = c.getString(2);
            folder = c.getString(3);
            tags = c.getString(4);
            note = c.getString(5);
            revision = c.getString(6);
            modified = c.getLong(7);
        }
    }

    int count() {
        try (Cursor c = getReadableDatabase().rawQuery("SELECT count(*) FROM bookmark", null)) {
            return c.moveToFirst() ? c.getInt(0) : 0;
        }
    }

    static int count(Context context) {
        return context.getDatabasePath(FILE).exists() ? get(context).count() : 0;
    }

    List<String> folders() {
        List<String> result=new ArrayList<>();
        try(Cursor c=getReadableDatabase().rawQuery("SELECT DISTINCT folder FROM bookmark ORDER BY folder COLLATE NOCASE",null)){
            while(c.moveToNext())result.add(c.getString(0));
        }
        return result;
    }

    List<Row> rows(String query,int limit){ return rows(query,"",limit); }

    List<Row> rows(String query, String folder, int limit) {
        return rows(query,folder,limit,java.util.Collections.emptySet());
    }
    List<Row> rows(String query,String folder,int limit,java.util.Set<Long> pins){
        String order="modified DESC,id DESC";
        if(!pins.isEmpty()){
            StringBuilder ids=new StringBuilder();
            for(long id:pins){if(ids.length()>0)ids.append(',');ids.append(id);}
            order="CASE WHEN id IN ("+ids+") THEN 0 ELSE 1 END,"+order;
        }

        String selection = null;
        String[] args = null;
        if (!query.trim().isEmpty()) {
            String term = "%" + query.trim().replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%";
            selection = "(title LIKE ? ESCAPE '\\' OR url LIKE ? ESCAPE '\\' OR folder LIKE ? ESCAPE '\\'"
                    + " OR tags LIKE ? ESCAPE '\\' OR note LIKE ? ESCAPE '\\')";
            args = new String[]{term, term, term, term, term};
        }
        if(!folder.isEmpty()){
            selection=selection==null?"folder=?":selection+" AND folder=?";
            args=args==null?new String[]{folder}:java.util.Arrays.copyOf(args,args.length+1);
            args[args.length-1]=folder;
        }
        List<Row> found = new ArrayList<>();
        try (Cursor c = getReadableDatabase().query("bookmark", COLUMNS, selection, args, null, null,
                order, limit > 0 ? String.valueOf(limit) : null)) {
            while (c.moveToNext()) found.add(new Row(c));
        }
        return found;
    }

    Row find(long id) {
        try (Cursor c = getReadableDatabase().query("bookmark", COLUMNS, "id=?", new String[]{String.valueOf(id)},
                null, null, null)) {
            return c.moveToFirst() ? new Row(c) : null;
        }
    }

    Row forUrl(String url) {
        try (Cursor c = getReadableDatabase().query("bookmark", COLUMNS, "url=?", new String[]{url}, null, null, null)) {
            return c.moveToFirst() ? new Row(c) : null;
        }
    }

    void quickSave(String rawUrl, String pageTitle) {
        String url = WebAddress.absolute(rawUrl);
        if (url == null) throw new IllegalArgumentException("网页地址无效");
        String clean = pageTitle == null ? "" : pageTitle.replaceAll("[\\p{Cntrl}\\p{Cf}]", " ").trim();
        if (clean.length() > 160) clean = clean.substring(0, Character.isHighSurrogate(clean.charAt(159)) ? 159 : 160);
        ContentValues values = values(url,clean,"常用网页","","");
        try {
            getWritableDatabase().insertOrThrow("bookmark", null, values);
        } catch (SQLiteConstraintException duplicate) {
            if (forUrl(url) == null) throw duplicate;
        }
    }

    void save(long id, String expectedRevision, String rawUrl, String title, String folder, String tags, String note) {
        String url = WebAddress.input(rawUrl);
        if (url == null) throw new IllegalArgumentException("请输入有效的网址");
        ContentValues values = values(url, title.trim(), folder.trim(), tags.trim(), note);
        try {
            SQLiteDatabase db = getWritableDatabase();
            if (id == 0) db.insertOrThrow("bookmark", null, values);
            else if (db.update("bookmark", values, "id=? AND revision=?", new String[]{String.valueOf(id), expectedRevision}) != 1)
                throw new IllegalStateException("收藏已变更，请返回后重新打开");
        } catch (SQLiteConstraintException clash) {
            if (forUrl(url) != null) throw new IllegalArgumentException("此网址已收藏，可编辑原收藏");
            throw clash;
        }
    }

    private static ContentValues values(String url, String title, String folder, String tags, String note) {
        if (title.length() > 160 || folder.length() > 80 || tags.length() > 240 || note.length() > 14000)
            throw new IllegalArgumentException("收藏内容过长");
        ContentValues row = new ContentValues();
        row.put("url",url);
        row.put("title",title.isEmpty() ? WebAddress.origin(url) : title);
        row.put("folder",folder.isEmpty() ? "常用网页" : folder);
        row.put("tags",tags);
        row.put("note",note);
        row.put("modified",System.currentTimeMillis());
        row.put("revision",UUID.randomUUID().toString());
        return row;
    }

    boolean remove(long id, String expectedRevision) {
        return getWritableDatabase().delete("bookmark", "id=? AND revision=?", new String[]{String.valueOf(id), expectedRevision}) == 1;
    }
}
