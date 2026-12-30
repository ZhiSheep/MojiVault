package app.moji.vault

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.system.Os
import android.system.OsConstants
import java.io.*
import java.time.LocalDate
import java.util.UUID

/** Only these versioned columns may cross devices. Database SQL and device credentials never come from a backup. */
internal object PersonalArchive {
    private data class Table(val store: Int, val name: String, val columns: List<String>, val numbers: Set<String>, val nullable: Set<String>)
    private fun table(store: Int, name: String, fields: String): Table {
        val tokens = fields.split(' ')
        return Table(store,name,tokens.map { it.trimEnd('#','?') },
            tokens.filter { '#' in it }.map { it.trimEnd('#','?') }.toSet(),
            tokens.filter { '?' in it }.map { it.trimEnd('#','?') }.toSet())
    }
    private val tables = listOf(
        table(0,"wallet","id# name currency balance# cny#? brand dark#"),
        table(0,"plan","id# name brand amount# currency cny#? first_day cycle wallet_id#? end_day? note"),
        table(0,"payment","plan_id# due_day amount# currency cny#?"),
        table(0,"plan_pause","plan_id# start_day end_day"),
        table(1,"note","id# title body folder tags modified# revision creation_token?"),
        table(2,"date_record","id# name anchor# cycle# note revision time_minute# icon image_uri kind# created_at# creation_token? display_mode#"),
        table(3,"bookmark","id# url title folder tags note modified# revision")
    )
    private val currencies = setOf("CNY","USD","EUR","GBP","HKD","TRY","JPY")
    private fun helpers(c: Context): List<SQLiteOpenHelper> = listOf(SubscriptionStore.get(c),NotesStore.get(c),DateRecords.get(c),Bookmarks.get(c))
    private val noPass = charArrayOf()
    private class Stage(val db: SQLiteDatabase, val vault: ByteArray?, val id: String) : AutoCloseable {
        override fun close() { vault?.fill(0); db.close() }
    }
    private fun directory(c: Context): File = File(c.noBackupFilesDir,"personal-versions").also { check(it.isDirectory || it.mkdir()) }
    fun rollbacks(c: Context): List<File> = directory(c).listFiles { f -> f.name.matches(Regex("before-[0-9]+-[a-f0-9-]+\\.local")) }?.sortedByDescending { it.name }.orEmpty()
    private fun pending(c: Context) = File(directory(c),"restore.pending")
    @JvmStatic fun hasPending(c:Context)=File(c.noBackupFilesDir,"personal-versions/restore.pending").exists()
    private fun previous(c:Context)=File(directory(c),"restore.previous")
    private fun durableRename(source: File, dest: File) {
        Os.rename(source.path,dest.path)
        syncDirectory(dest.parentFile!!)
    }
    private fun syncDirectory(dir: File) {
        val fd = Os.open(dir.path,OsConstants.O_RDONLY,0)
        try { Os.fsync(fd) } finally { Os.close(fd) }
    }
    private fun bytes(out: DataOutputStream, data: ByteArray?) { out.writeInt(data?.size ?: -1); if (data != null) out.write(data) }
    private fun bytes(input: DataInputStream, limit: Int, nullable: Boolean = false): ByteArray? {
        val n = input.readInt()
        if (n == -1 && nullable) return null
        require(n in 0..limit) { "备份字段长度无效" }
        return ByteArray(n).also(input::readFully)
    }
    private fun sequence(db: SQLiteDatabase, name: String): Long =
        db.rawQuery("SELECT seq FROM sqlite_sequence WHERE name=?", arrayOf(name)).use { if(it.moveToFirst()) it.getLong(0) else 0 }
    private fun restoreSequence(db: SQLiteDatabase, t: Table, value: Long) {
        if ("id" !in t.columns) return
        require(value in 0 until Long.MAX_VALUE)
        // Retain unused identity space on both sides, so an old pending reminder cannot open a newly inserted plan.
        if (sequence(db,t.name) < value) {
            db.execSQL("DELETE FROM sqlite_sequence WHERE name=?", arrayOf(t.name))
            db.execSQL("INSERT INTO sqlite_sequence(name,seq) VALUES (?,?)",arrayOf<Any>(t.name,value))
        }
    }
    private fun encode(out: DataOutputStream, db: (Int)->SQLiteDatabase, vault: ByteArray?, id: String, portable: Boolean) {
        out.writeUTF(id); bytes(out,vault)
        for(t in tables) {
            out.writeUTF(t.name)
            val source = db(t.store)
            out.writeLong(if ("id" in t.columns) sequence(source,t.name) else 0)
            source.query(t.name,t.columns.toTypedArray(),null,null,null,null,"rowid").use { rows ->
                while (rows.moveToNext()) {
                    out.writeBoolean(true)
                    t.columns.forEachIndexed { i,key ->
                        val present = !rows.isNull(i)
                        if (key in t.nullable) out.writeBoolean(present) else check(present)
                        if (present) {
                            if(key in t.numbers) { check(rows.getType(i)==Cursor.FIELD_TYPE_INTEGER); out.writeLong(rows.getLong(i)) }
                            else {
                                var value = rows.getString(i)
                                if (portable && key=="image_uri" && (value.startsWith("content:") || value.startsWith("moji-photo://local/"))) value=TimeImageChoice.NONE
                                bytes(out,value.toByteArray(Charsets.UTF_8))
                            }
                        }
                    }
                }
            }
            out.writeBoolean(false)
        }
    }
    private fun validate(t: Table,v: ContentValues) {
        fun text(key: String) = v.getAsString(key)
        fun n(key: String) = v.getAsLong(key)
        for (column in listOf("id","plan_id","wallet_id")) if (v.get(column)!=null) require(n(column) in 1 until Long.MAX_VALUE)
        if (v.containsKey("currency")) require(text("currency") in currencies)
        if (v.containsKey("amount")) require(n("amount")>0)
        if (v.containsKey("revision")) require(text("revision").isNotBlank() && text("revision").length<=128)
        if (v.get("creation_token")!=null) require(text("creation_token").length in 1..64)
        if (v.containsKey("folder")) require(text("folder").length<=80 && text("tags").length<=240)
        if (v.containsKey("modified")) require(n("modified")>=0)
        for (key in listOf("first_day","end_day","due_day","start_day")) if(v.get(key)!=null) LocalDate.parse(text(key))
        when(t.name) {
            "plan" -> { SubscriptionMath.Cycle.valueOf(text("cycle")); require(LocalDate.parse(text("first_day")).year in 1900..2100 &&
                text("name").isNotBlank() && text("name").length<=100 && text("note").length<=1000 && (v.get("cny")==null || n("cny")>=0)) }
            "wallet" -> require(n("dark") in 0..1 && text("name").isNotBlank() && text("name").length<=100)
            "plan_pause" -> require(LocalDate.parse(text("start_day"))<=LocalDate.parse(text("end_day")))
            "bookmark" -> require(WebAddress.absolute(text("url"))!=null && text("note").length<=14000)
            "note" -> require(text("title").length<=160 && text("body").length<=50000 && (text("title").isNotBlank() || text("body").isNotBlank()))
            "date_record" -> {
                require(LocalDate.ofEpochDay(n("anchor")).year in 1900..2100 && n("kind") in 0..1 &&
                    n("time_minute") in -1..1439 && n("cycle") in DateMath.ONCE.toLong()..DateMath.YEARLY.toLong() &&
                    n("display_mode") in DateRecords.DISPLAY_SIMPLE.toLong()..DateRecords.DISPLAY_SKY.toLong() &&
                    text("name").isNotBlank() && text("name").length<=80 && text("note").length<=1000)
                val image=text("image_uri")
                require(image.isEmpty() || TimeImageChoice.isNone(image) || TimeRandomPhoto.owns(image) || image.startsWith("content://"))
            }
        }
    }
    private fun stage(c: Context, file: File, kind: String, pass: CharArray): Stage {
        val db = SQLiteDatabase.create(null)
        var vault: ByteArray? = null
        try {
            db.setForeignKeyConstraintsEnabled(true)
            helpers(c).forEach { it.onCreate(db) }
            val id = BackupCipher.read(file,kind,pass) { input ->
                val archiveId=UUID.fromString(input.readUTF()).toString()
                vault=bytes(input,VaultStore.MAX_BYTES,true)
                db.beginTransaction()
                try {
                    for (t in tables) {
                        require(input.readUTF()==t.name) { "备份表缺失" }
                        val seq=input.readLong()
                        while(input.readBoolean()) {
                            val v=ContentValues()
                            for(key in t.columns) {
                                if(key in t.nullable && !input.readBoolean()) v.putNull(key)
                                else if(key in t.numbers) v.put(key,input.readLong())
                                else v.put(key,bytes(input,256*1024)!!.toString(Charsets.UTF_8))
                            }
                            validate(t,v)
                            if(kind==BackupCipher.APP && t.name=="date_record"){
                                val uri=v.getAsString("image_uri")
                                require(!uri.startsWith("content:") && !uri.startsWith("moji-photo://local/")) { "备份中包含设备专用图片引用" }
                            }
                            db.insertOrThrow(t.name,null,v)
                        }
                        restoreSequence(db,t,seq)
                    }
                    db.setTransactionSuccessful()
                } finally { db.endTransaction() }
                archiveId
            }
            return Stage(db,vault,id)
        } catch (e: Throwable) { vault?.fill(0); db.close(); throw e }
    }
    @Synchronized fun preview(c:Context,file:File,pass:CharArray,rollback:Boolean):String {
        if(rollback) require(file in rollbacks(c))
        return stage(c,file,if(rollback) BackupCipher.DEVICE else BackupCipher.APP,pass).use { data ->
            val counts = listOf("plan" to "订阅","wallet" to "钱包","payment" to "缴费",
                "note" to "笔记","bookmark" to "网页","date_record" to "时间记录").joinToString(" · ") { (table,label) ->
                "$label ${android.database.DatabaseUtils.queryNumEntries(data.db,table)}"
            }
            val vault = when {
                rollback -> "密码库将回到当时状态（含访问方式）"
                data.vault==null -> "未包含密码库，保留本机账号"
                else -> "密码库 ${VaultStore.archiveCount(data.vault)} 个账号，将替换本机账号和历史"
            }
            "$counts\n$vault"
        }
    }
    @Synchronized fun verify(c:Context,file:File,pass:CharArray) {
        stage(c,file,BackupCipher.APP,pass).use { }
    }
    private fun locked(c: Context, body: (List<SQLiteDatabase>)->Unit) {
        val dbs=helpers(c).map { it.writableDatabase }
        fun lock(i:Int) {
            if(i==dbs.size) { body(dbs); return }
            val db=dbs[i]; db.beginTransaction()
            try { lock(i+1); db.setTransactionSuccessful() } finally { db.endTransaction() }
        }
        lock(0)
    }
    @Synchronized fun export(c: Context,file: File,pass: CharArray,localPass: CharArray) {
        recover(c)
        synchronized(VaultStore::class.java) {
            val vault=VaultStore.archiveAccounts(c,localPass)
            try { locked(c) { dbs -> BackupCipher.write(file,BackupCipher.APP,pass) { encode(it,dbs::get,vault,UUID.randomUUID().toString(),true) } } }
            finally { vault?.fill(0) }
        }
    }
    private fun replace(db: SQLiteDatabase, data: Stage, store: Int) {
        db.execSQL("CREATE TABLE IF NOT EXISTS moji_restore_marker(operation TEXT NOT NULL)")
        val applied=db.rawQuery("SELECT operation FROM moji_restore_marker LIMIT 1",null).use { it.moveToFirst() && it.getString(0)==data.id }
        if(applied) return
        val targets=tables.filter { it.store==store }
        targets.asReversed().forEach { db.delete(it.name,null,null) }
        for(t in targets) {
            data.db.query(t.name,t.columns.toTypedArray(),null,null,null,null,"rowid").use { cursor ->
                while(cursor.moveToNext()) {
                    val v=ContentValues()
                    t.columns.forEachIndexed { i,key -> when { cursor.isNull(i)->v.putNull(key); key in t.numbers->v.put(key,cursor.getLong(i)); else->v.put(key,cursor.getString(i)) } }
                    db.insertOrThrow(t.name,null,v)
                }
            }
            restoreSequence(db,t,sequence(data.db,t.name))
        }
        db.delete("moji_restore_marker",null,null)
        db.execSQL("INSERT INTO moji_restore_marker VALUES(?)", arrayOf(data.id))
    }
    private fun apply(dbs: List<SQLiteDatabase>, data: Stage, c: Context) {
        for ((i,db) in dbs.withIndex()) replace(db,data,i)
        VaultStore.writeEnvelope(c,data.vault)
    }
    /** The encrypted intent survives a process death between independent SQLite commits. */
    @JvmStatic @Synchronized fun recover(c: Context) {
        val journal=File(c.noBackupFilesDir,"personal-versions/restore.pending")
        if (!journal.exists()) return
        synchronized(VaultStore::class.java) {
            stage(c,journal,BackupCipher.DEVICE,noPass).use { ready -> locked(c){ apply(it,ready,c) } }
            check(journal.delete()); syncDirectory(journal.parentFile!!);previous(c).delete()
        }
    }
    @Synchronized fun recoverPrevious(c:Context) {
        check(hasPending(c)) { "没有中断的恢复操作" }
        val name=previous(c).readText()
        val source=rollbacks(c).firstOrNull{it.name==name} ?: throw IOException("未找到上次完整版本")
        // Validate the alternate intent before replacing the original one.
        stage(c,source,BackupCipher.DEVICE,noPass).close()
        val temp=File.createTempFile("rollback-",".tmp",directory(c))
        try{
            source.inputStream().use{input->FileOutputStream(temp).use{out->input.copyTo(out);out.fd.sync()}}
            durableRename(temp,pending(c));recover(c)
        } finally {temp.delete()}
    }
    @Synchronized fun restore(c: Context,file: File,pass: CharArray,localPass: CharArray,rollback: Boolean=false) {
        recover(c)
        if(rollback) require(rollbacks(c).contains(file))
        val kind=if(rollback) BackupCipher.DEVICE else BackupCipher.APP
        stage(c,file,kind,pass).use { incoming ->
            synchronized(VaultStore::class.java) {
                // Manual undo must authenticate access to any currently password-protected vault too.
                val raw=if(rollback) {
                    if(VaultStore.exists(c) && !VaultStore.isAuto(c)) VaultStore.unlock(c,localPass).close()
                    incoming.vault
                } else VaultStore.prepareArchiveRestore(c,incoming.vault,localPass)
                val id=UUID.randomUUID().toString()
                val dir=directory(c)
                val journal=pending(c)
                val temp=File.createTempFile("preparing-",".tmp",dir)
                try {
                    locked(c) { dbs ->
                        val previous=File(dir,"before-"+System.currentTimeMillis()+"-"+id+".local")
                        BackupCipher.write(temp,BackupCipher.DEVICE,noPass) { encode(it,dbs::get,VaultStore.localEnvelope(c),UUID.randomUUID().toString(),false) }
                        durableRename(temp,previous)
                        FileOutputStream(temp).use { out->out.write(previous.name.toByteArray());out.fd.sync() }
                        durableRename(temp,previous(c))
                        BackupCipher.write(temp,BackupCipher.DEVICE,noPass) { encode(it,{incoming.db},raw,id,false) }
                        durableRename(temp,journal)
                        apply(dbs,Stage(incoming.db,raw,id),c)
                    }
                    check(journal.delete());syncDirectory(dir);previous(c).delete()
                } finally { temp.delete(); if(raw!==incoming.vault) raw?.fill(0) }
            }
        }
    }
}
