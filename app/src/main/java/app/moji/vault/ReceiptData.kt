package app.moji.vault

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import org.json.JSONArray
import org.json.JSONObject
import java.nio.charset.StandardCharsets
import java.security.KeyStore
import java.time.LocalDate
import java.time.ZoneId
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

internal enum class ReceiptKind(val label: String) {
    NOTE("笔记"), WEB("网页"), DATE("时间记录"), NOTICE("通知"), USAGE("手机使用"), PHOTO("照片")
}

internal data class ReceiptItem(
    val key: String, val kind: ReceiptKind, val at: Long?, val title: String,
    val detail: String = "", val durationMs: Long = 0, val thumbnail: String = "",
)

internal data class ReceiptDocument(
    val id: String, val day: LocalDate, val created: Long, val paper: Int, val items: List<ReceiptItem>,
    val zoneId: String = ZoneId.systemDefault().id,
)
internal data class ReceiptSummary(val id: String, val day: LocalDate, val created: Long, val count: Int, val paper: Int)

/** Local immutable snapshots. Text, usage history and selected photo thumbnails are encrypted. */
internal class ReceiptStore private constructor(context: Context) : SQLiteOpenHelper(context, "receipt-box.db", null, 1) {
    init { setWriteAheadLoggingEnabled(true) }
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE receipt(id TEXT PRIMARY KEY, day TEXT NOT NULL, created INTEGER NOT NULL, item_count INTEGER NOT NULL, paper INTEGER NOT NULL, payload BLOB NOT NULL)")
        db.execSQL("CREATE INDEX receipt_recent ON receipt(created DESC,id DESC)")
    }
    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        throw IllegalStateException("不支持的小票数据库版本")
    }
    @Synchronized fun save(doc: ReceiptDocument) {
        require(doc.items.isNotEmpty() && doc.items.size <= MAX_ITEMS && doc.paper in 0..1)
        val plain = JSONObject().put("version", 1).put("zone",doc.zoneId).put("items", JSONArray().apply {
            doc.items.forEach { item -> put(JSONObject().put("key", item.key).put("kind", item.kind.name)
                .put("at", item.at ?: JSONObject.NULL).put("title", item.title).put("detail", item.detail)
                .put("duration", item.durationMs).put("photo", item.thumbnail)) }
        }).toString().toByteArray(StandardCharsets.UTF_8)
        require(plain.size <= MAX_BYTES) { "小票内容过大" }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key())
        require(cipher.iv.size==12) { "不支持的随机数长度" }
        cipher.updateAAD(aad(doc.id, doc.day, doc.created, doc.items.size, doc.paper))
        val sealed = cipher.iv + cipher.doFinal(plain)
        val values = ContentValues().apply {
            put("id", doc.id); put("day", doc.day.toString()); put("created", doc.created)
            put("item_count", doc.items.size); put("paper", doc.paper); put("payload", sealed)
        }
        writableDatabase.insertOrThrow("receipt", null, values)
    }
    @Synchronized fun list(limit:Int): List<ReceiptSummary> {
        val out = ArrayList<ReceiptSummary>()
        readableDatabase.query("receipt", arrayOf("id", "day", "created", "item_count", "paper"),
            null, null, null, null, "created DESC,id DESC", limit.coerceAtLeast(1).toString()).use { c ->
            while (c.moveToNext()) out.add(ReceiptSummary(c.getString(0), LocalDate.parse(c.getString(1)), c.getLong(2), c.getInt(3), c.getInt(4)))
        }
        return out
    }
    @Synchronized fun read(id: String): ReceiptDocument? {
        readableDatabase.query("receipt", arrayOf("day", "created", "item_count", "paper", "payload"), "id=?",
            arrayOf(id), null, null, null).use { c ->
            if (!c.moveToFirst()) return null
            val day=LocalDate.parse(c.getString(0)); val created=c.getLong(1); val count=c.getInt(2); val paper=c.getInt(3)
            require(count in 1..MAX_ITEMS && paper in 0..1)
            val bytes=c.getBlob(4); require(bytes.size in 29..(MAX_BYTES+28))
            val cipher=Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE,key(),GCMParameterSpec(128,bytes.copyOfRange(0,12)))
            cipher.updateAAD(aad(id,day,created,count,paper))
            val payload=JSONObject(String(cipher.doFinal(bytes,12,bytes.size-12),StandardCharsets.UTF_8))
            require(payload.getInt("version")==1)
            val array=payload.getJSONArray("items");require(array.length()==count)
            val items=ArrayList<ReceiptItem>(count)
            for(i in 0 until count){
                val item=array.getJSONObject(i);val at=if(item.isNull("at")) null else item.getLong("at")
                items.add(ReceiptItem(item.getString("key"),ReceiptKind.valueOf(item.getString("kind")),at,
                    item.getString("title"),item.optString("detail",""),item.optLong("duration",0),item.optString("photo","")))
            }
            return ReceiptDocument(id,day,created,paper,items,payload.optString("zone",ZoneId.systemDefault().id))
        }
    }
    @Synchronized fun delete(id: String): Boolean = writableDatabase.delete("receipt","id=?",arrayOf(id))==1

    private fun aad(id:String,day:LocalDate,created:Long,count:Int,paper:Int) =
        "moji.receipt.v1/$id/$day/$created/$count/$paper".toByteArray(StandardCharsets.UTF_8)
    private fun key(): SecretKey {
        val store=KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(KEY_ALIAS,null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore").apply {
            init(KeyGenParameterSpec.Builder(KEY_ALIAS,KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256).build())
        }.generateKey()
    }
    companion object {
        const val MAX_ITEMS=40
        private const val MAX_BYTES=1_000_000
        private const val KEY_ALIAS="moji.receipt.snapshot.v1"
        @Volatile private var instance: ReceiptStore?=null
        fun get(context: Context): ReceiptStore = instance ?: synchronized(this) {
            instance ?: ReceiptStore(context.applicationContext).also { instance=it }
        }
    }
}
