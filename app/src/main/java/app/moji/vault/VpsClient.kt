package app.moji.vault

import okhttp3.*
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okio.BufferedSink
import org.json.JSONArray
import org.json.JSONObject
import java.io.*
import java.net.URI
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

internal data class SnapshotVersion(val id: String,val created: Long,val size: Long)
internal class VpsConflict(val revision: Long?) : IOException("远端版本已变化。请保留本机数据并查看服务器版本。")
internal class VpsHttpError @JvmOverloads constructor(val status: Int,reason:String=""): IOException(when(status) {
    401,403 -> "配对码或设备凭据无效，请检查服务器授权"
    404 -> "服务器未提供该接口或版本不存在（HTTP 404）"
    507 -> when(reason){
        "snapshot_quota_exceeded"->"快照配额已满，请整理服务器快照"
        "storage_full"->"服务器磁盘空间不足"
        "restore_staging_full"->"恢复暂存区空间不足"
        "clip_full"->"加密剪贴板空间已满"
        "kb_full"->"云端资料库空间已满"
        else->"服务器存储空间或快照配额不足"
    }+"（HTTP 507）"
    413 -> "服务器拒绝了超出上限的文件"
    else -> "服务器请求未完成（HTTP "+status+"）"
})
internal class VpsClient(origin: String, private val token: String="", private val http: OkHttpClient=transport) {
    companion object {
        private val hash=Regex("[0-9a-f]{64}")
        val binary="application/octet-stream".toMediaType()
        private val json="application/json; charset=utf-8".toMediaType()
        private val transport=OkHttpClient.Builder().followRedirects(false).followSslRedirects(false)
            .retryOnConnectionFailure(false).connectTimeout(15,TimeUnit.SECONDS).readTimeout(60,TimeUnit.SECONDS)
            .writeTimeout(60,TimeUnit.SECONDS).callTimeout(10,TimeUnit.MINUTES).build()
        fun origin(text:String):String {
            val uri=URI(text.trim())
            require(uri.scheme.equals("https",true) && uri.host!=null && uri.rawUserInfo==null && uri.rawQuery==null &&
                uri.rawFragment==null && uri.rawPath.orEmpty() in setOf("","/")) { "请填写 HTTPS 源站地址，例如 https://example.com" }
            return uri.toASCIIString().toHttpUrl().toString().trimEnd('/')
        }
        fun fileHash(f:File):String = f.inputStream().buffered().use { input ->
            val digest=MessageDigest.getInstance("SHA-256")
            val buf=ByteArray(65536)
            while(true){val n=input.read(buf);if(n<0)break;digest.update(buf,0,n)}
            BackupCipher.hex(digest.digest())
        }
    }
    private val base=origin(origin)+"/home/moji/v1"
    internal fun mediaCall(request:Request):Call = http.newBuilder().readTimeout(100,TimeUnit.SECONDS).callTimeout(100,TimeUnit.SECONDS).build().newCall(request)
    internal fun request(path:String,auth:Boolean=true):Request.Builder {
        val r=Request.Builder().url(base+path).header("Cache-Control","no-store")
        if(auth){require(token.isNotBlank());r.header("Authorization","Bearer "+token)}
        return r
    }
    internal fun <T> call(req:Request, vararg codes:Int, block:(Response)->T):T =
        http.newCall(req).execute().use { r ->
            if(r.code==409) {
                val value=runCatching { objectBody(r).optLong("revision",-1) }.getOrDefault(-1)
                throw VpsConflict(value.takeIf { it>=0 })
            }
            if(r.code==507)throw VpsHttpError(507,runCatching{objectBody(r).optString("error")}.getOrDefault(""))
            if(r.code !in codes)throw VpsHttpError(r.code)
            block(r)
        }
    private fun objectBody(r:Response):JSONObject = JSONObject(WebDavClient.readLimited(requireNotNull(r.body).byteStream(),2*1024*1024).toString(Charsets.UTF_8))
    private fun JSONObject.body()=toString().toRequestBody(json)
    fun pair(code:String):String = call(request("/pair",false).post(JSONObject().put("code",code.trim()).body()).build(),200,201) {
        objectBody(it).getString("token").also { v -> require(v.length in 1..8192 && v.all { ch -> ch.code in 33..126 }) { "配对回执无效" } }
    }
    fun status():ServerReport = call(request("/status").get().build(),200) { ServerReport(objectBody(it)) }
    fun snapshots():List<SnapshotVersion> = call(request("/snapshots").get().build(),200) { r ->
        val rows=objectBody(r).getJSONArray("snapshots")
        (0 until rows.length()).map { i -> val o=rows.getJSONObject(i)
            SnapshotVersion(o.getString("id"),o.getLong("created_at"),o.getLong("size")).also {
                require(hash.matches(it.id) && it.created>=0 && it.size in 1..BackupCipher.APP_LIMIT)
            }
        }.sortedByDescending { it.created }
    }
    fun upload(file:File,parent:String):String {
        require((parent=="none" || hash.matches(parent)) && file.length() in 1..BackupCipher.APP_LIMIT)
        val expected=fileHash(file)
        return call(request("/snapshots").header("X-Snapshot-Parent",parent).post(file.asRequestBody(binary)).build(),200,201) {
            objectBody(it).getString("id").also { id-> require(id==expected) { "服务器回执与本机文件摘要不一致" } }
        }
    }
    fun download(row:SnapshotVersion,file:File) {
        require(hash.matches(row.id))
        call(request("/snapshots/"+row.id).get().build(),200){ r ->
            val body=requireNotNull(r.body)
            try {
                require(body.contentLength()<=BackupCipher.APP_LIMIT)
                file.outputStream().use { out -> copyBounded(body.byteStream(),out,BackupCipher.APP_LIMIT) }
                require(file.length()==row.size && fileHash(file)==row.id) { "云端备份摘要或长度不符" }
            } catch(e:Throwable){file.delete();throw e}
        }
    }
    fun push(identifier:String?) {
        call(request("/push").put(JSONObject().put("token",identifier ?: JSONObject.NULL).body()).build(),204){}
    }
    fun reminders(revision:Long,events:JSONArray) {
        require(revision>=0 && events.length()<=256)
        call(request("/reminders").put(JSONObject().put("revision",revision).put("events",events).body()).build(),200) {
            require(objectBody(it).getLong("revision")==revision) { "提醒版本回执不一致" }
        }
    }
    fun fetchRss(target:File,pass:CharArray) {
        call(request("/rss/backup").get().build(),200){ r ->
            val digest=r.header("X-Content-SHA256").orEmpty().trim().lowercase(java.util.Locale.ROOT)
            require(hash.matches(digest)) { "缺少有效的 RSS 摘要" }
            val body=requireNotNull(r.body);require(body.contentLength()<=BackupCipher.RSS_LIMIT)
            BackupCipher.write(target,BackupCipher.RSS,pass) { out ->
                val actual=rssBytes(body.byteStream(),out)
                require(actual.second==digest) { "RSS 文件摘要不一致" }
            }
        }
    }
    fun stageRss(file:File,pass:CharArray) {
        val info=BackupCipher.read(file,BackupCipher.RSS,pass) { rssBytes(it,null) }
        val body=object: RequestBody() {
            override fun contentType()=binary
            override fun contentLength()=info.first
            override fun writeTo(sink:BufferedSink) {
                BackupCipher.read(file,BackupCipher.RSS,pass) { require(rssBytes(it,sink.outputStream())==info) { "RSS 文件在上传前已变更" } }
            }
        }
        call(request("/rss/restore").header("X-Content-SHA256",info.second).post(body).build(),200,201){}
    }
    private fun rssBytes(input:InputStream,out:OutputStream?):Pair<Long,String> {
        val digest=MessageDigest.getInstance("SHA-256")
        val head=ByteArray(100); DataInputStream(input).readFully(head)
        require(head.copyOf(16).contentEquals("SQLite format 3\u0000".toByteArray(Charsets.US_ASCII))) { "文件不是 SQLite 数据库" }
        val encoded=(head[16].toInt() and 255)*256+(head[17].toInt() and 255)
        val page=if(encoded==1) 65536 else encoded
        require(page in 512..65536 && page and (page-1)==0)
        digest.update(head);out?.write(head)
        val buf=ByteArray(65536);var length=100L
        while(true) { val n=input.read(buf);if(n<0)break
            length+=n; require(length<=BackupCipher.RSS_LIMIT) { "RSS 数据库超过 128 MiB" }
            digest.update(buf,0,n);out?.write(buf,0,n)
        }
        require(length%page==0L) { "RSS 数据库页不完整" }
        return length to BackupCipher.hex(digest.digest())
    }
}
internal fun copyBounded(input:InputStream,output:OutputStream,limit:Int):Long {
    val b=ByteArray(65536);var size=0L
    while(true){val n=input.read(b);if(n<0)break;size+=n;require(size<=limit){"文件超过允许大小"};output.write(b,0,n)}
    require(size>0){"文件是空的"};return size
}
