package app.moji.vault

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.util.AtomicFile
import java.io.File

internal object FeedCache {
    private var revision = 0L
    private var helper: SQLiteOpenHelper? = null
    private const val INSERT = "INSERT INTO articles(feed,title,url,body,seen,saved,published) VALUES(?,?,?,?,?,?,?)"

    // SQLiteOpenHelper wraps onCreate in a transaction. Only retire the JSON after commit.
    private fun database(ctx: Context): SQLiteDatabase {
        if (helper == null) {
            val app = ctx.applicationContext
            val legacy = AtomicFile(File(app.noBackupFilesDir, "reading-feed.json"))
            val candidate = object : SQLiteOpenHelper(app, File(app.noBackupFilesDir, "feeds.db").path, null, 1) {
                override fun onCreate(db: SQLiteDatabase) {
                    db.execSQL("CREATE TABLE articles(feed TEXT NOT NULL,title TEXT NOT NULL,url TEXT NOT NULL,body TEXT NOT NULL,seen INTEGER NOT NULL,saved INTEGER NOT NULL,published INTEGER NOT NULL,PRIMARY KEY(feed,url))")
                    db.execSQL("CREATE INDEX unread ON articles(seen)")
                    if (legacy.baseFile.exists() || File(legacy.baseFile.path + ".bak").exists()) {
                        for (r in FeedLogic.legacy(String(legacy.readFully(), Charsets.UTF_8))) {
                            db.execSQL(INSERT, arrayOf<Any>(r.feed,r.title,r.url,r.body,r.read,r.saved,r.published))
                        }
                    }
                }
                override fun onUpgrade(db: SQLiteDatabase, old: Int, new: Int) = error("Unsupported feed schema")
            }
            candidate.writableDatabase.execSQL("CREATE TABLE IF NOT EXISTS reading_position(id INTEGER PRIMARY KEY, feed TEXT NOT NULL,url TEXT NOT NULL)")
            helper = candidate
            legacy.delete()
        }
        return checkNotNull(helper).writableDatabase
    }

    // Store just one pointer in the same private database. Never copy article text into preferences.
    @Synchronized fun rememberLast(ctx: Context, story: Story) {
        database(ctx).execSQL("INSERT OR REPLACE INTO reading_position(id,feed,url) VALUES(1,?,?)",
            arrayOf(story.feed,story.url))
    }

    @Synchronized fun lastArticle(ctx: Context): Pair<String,String>? =
        database(ctx).rawQuery("SELECT p.feed,p.url,a.title FROM reading_position p JOIN articles a ON a.feed=p.feed AND a.url=p.url WHERE p.id=1",null).use {
            if(it.moveToFirst()) (it.getString(0)+"\n"+it.getString(1)) to it.getString(2) else null
        }

    @Synchronized fun unread(ctx: Context): Long =
        android.database.DatabaseUtils.longForQuery(database(ctx), "SELECT count(*) FROM articles WHERE seen=0", null)

    @Synchronized fun read(ctx: Context): Pair<Long,List<Story>> =
        revision to database(ctx).rawQuery("SELECT feed,title,url,substr(body,1,180),seen,saved,published,length(body)>180 FROM articles ORDER BY rowid", null).use { cursor ->
            buildList {
                while (cursor.moveToNext()) add(Story(cursor.getString(0), cursor.getString(1),
                    cursor.getString(2), cursor.getString(3), cursor.getInt(4) != 0,
                    cursor.getInt(5) != 0, cursor.getLong(6), cursor.getInt(7) != 0))
            }
        }

    @Synchronized fun fullBody(ctx: Context, story: Story): String =
        android.database.DatabaseUtils.stringForQuery(database(ctx),
            "SELECT body FROM articles WHERE feed=? AND url=?", arrayOf(story.feed, story.url))

    // Read long articles one at a time. Never materialize the full library for a search.
    @Synchronized fun bodyMatches(ctx: Context, term: String, source: String, checkActive: () -> Unit): Set<String> {
        val sql = "SELECT feed,url,body FROM articles WHERE length(body)>180" +
            if (source.isEmpty()) "" else " AND feed=?"
        val args = if (source.isEmpty()) null else arrayOf(source)
        return database(ctx).rawQuery(sql, args).use { cursor ->
            buildSet {
                while (cursor.moveToNext()) {
                    checkActive()
                    if (cursor.getString(2).contains(term, ignoreCase = true))
                        add(cursor.getString(0) + "\n" + cursor.getString(1))
                }
            }
        }
    }

    // Compare against the screen snapshot so a second reader cannot overwrite newer edits.
    @Synchronized fun commit(ctx: Context, before: List<Story>, after: List<Story>, expected: Long): Long {
        FeedLogic.checkRevision(revision, expected)
        if (before == after) return revision
        require(after.size <= 1800)
        val old = before.associateBy { it.key }
        val next = after.associateBy { it.key }
        check(next.size == after.size)
        val db = database(ctx)
        db.beginTransaction()
        try {
            for (s in before) if (s.key !in next) {
                db.delete("reading_position","feed=? AND url=?",arrayOf(s.feed,s.url))
                check(db.delete("articles", "feed=? AND url=? AND seen=? AND saved=?",
                    arrayOf(s.feed, s.url, if (s.read) "1" else "0", if (s.saved) "1" else "0")) == 1)
            }
            for (s in after) {
                val prior = old[s.key]
                if (prior == s) continue
                if (prior == null) {
                    db.execSQL(INSERT, arrayOf<Any>(s.feed,s.title,s.url,s.body,s.read,s.saved,s.published))
                } else {
                    val fields = android.content.ContentValues()
                    if (s.read != prior.read) fields.put("seen",s.read)
                    if (s.saved != prior.saved) fields.put("saved",s.saved)
                    if (s.title != prior.title) fields.put("title",s.title)
                    if (!s.previewOnly && (prior.previewOnly || s.body != prior.body)) fields.put("body",s.body)
                    if (s.published != prior.published) fields.put("published",s.published)
                    check(db.update("articles",fields,"feed=? AND url=?",arrayOf(s.feed,s.url)) == 1)
                }
            }
            db.setTransactionSuccessful()
        } finally { db.endTransaction() }
        return ++revision
    }
}
