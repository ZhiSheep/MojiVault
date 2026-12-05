package app.moji.vault

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.URI
import java.nio.charset.StandardCharsets
import java.security.KeyStore
import java.util.concurrent.TimeUnit
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Safe-to-display failures; transport and system exceptions must not expose credentials or URLs. */
internal class ContentFailure(message:String):IOException(message)
private fun JSONObject.text(name:String):String = if(isNull(name)) "" else optString(name)

/** Connection configurations are persisted; returned personal content stays in memory. */
internal object ContentSecrets {
    private const val ALIAS="moji.content.connections.v1"
    private fun key(create:Boolean):SecretKey {
        val store=KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(ALIAS,null) as? SecretKey)?.let { return it }
        if(!create)throw ContentFailure("连接凭据已失效，请重新连接")
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore").apply {
            init(KeyGenParameterSpec.Builder(ALIAS,KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).setKeySize(256).build())
        }.generateKey()
    }
    @Synchronized fun read(context:Context,name:String):JSONObject? {
        val stored=context.getSharedPreferences("content-connections",0).getString(name,null) ?: return null
        val bytes=Base64.decode(stored,Base64.NO_WRAP)
        if(bytes.size<29)throw ContentFailure("连接凭据已损坏")
        val cipher=Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE,key(false),GCMParameterSpec(128,bytes,0,12))
        cipher.updateAAD(name.toByteArray(StandardCharsets.UTF_8))
        val plain=cipher.doFinal(bytes,12,bytes.size-12)
        return try { JSONObject(String(plain,StandardCharsets.UTF_8)) } finally { plain.fill(0) }
    }
    @Synchronized fun write(context:Context,name:String,value:JSONObject) {
        val cipher=Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE,key(true));cipher.updateAAD(name.toByteArray(StandardCharsets.UTF_8))
        if(cipher.iv.size!=12)throw ContentFailure("设备不支持此凭据加密方式")
        val plain=value.toString().toByteArray(StandardCharsets.UTF_8)
        val payload=try { cipher.iv+cipher.doFinal(plain) } finally { plain.fill(0) }
        if(!context.getSharedPreferences("content-connections",0).edit().putString(name,Base64.encodeToString(payload,Base64.NO_WRAP)).commit())
            throw ContentFailure("连接凭据未能保存")
    }
    @Synchronized fun clear(context:Context,name:String) {
        if(!context.getSharedPreferences("content-connections",0).edit().remove(name).commit())throw ContentFailure("连接凭据未能清除")
    }
}

internal data class ContentResponse(val status:Int,val body:String,val session:String?=null)
internal interface ContentTransport {
    fun post(url:String,body:JSONObject,headers:Map<String,String>):ContentResponse
}
internal object ContentSse {
    private const val MAX_BYTES=4*1024*1024
    fun read(stream:okio.BufferedSource,wanted:String?):String {
        val data=StringBuilder();var size=0;var found=""
        while(!stream.exhausted()&&size<MAX_BYTES) {
            val line=try { stream.readUtf8LineStrict((MAX_BYTES-size).toLong()) } catch(_:java.io.EOFException){break};size+=line.length+1
            if(line.startsWith("data:"))data.append(line.removePrefix("data:").trimStart()).append('\n')
            else if(line.isEmpty()&&data.isNotEmpty()) {
                val candidate=data.toString().trim();data.setLength(0)
                val message=runCatching { JSONObject(candidate) }.getOrNull()
                if(wanted==null || message?.opt("id")?.toString()==wanted){found=candidate;break}
            }
        }
        if(size>=MAX_BYTES)throw ContentFailure("响应内容过大")
        return found
    }
}
internal class ContentHttpTransport:ContentTransport {
    private val http=OkHttpClient.Builder().connectTimeout(7,TimeUnit.SECONDS).readTimeout(20,TimeUnit.SECONDS)
        .callTimeout(30,TimeUnit.SECONDS).followRedirects(false).followSslRedirects(false).build()
    private val cancelled=java.util.concurrent.atomic.AtomicBoolean(false)
    @Volatile private var active:okhttp3.Call?=null
    fun cancel(){cancelled.set(true);active?.cancel()}
    override fun post(url:String,body:JSONObject,headers:Map<String,String>):ContentResponse {
        if(cancelled.get())throw java.io.InterruptedIOException("Cancelled")
        val builder=Request.Builder().url(url).post(body.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
        headers.forEach { (key,value)->builder.header(key,value) }
        val call=http.newCall(builder.build());active=call;if(cancelled.get())call.cancel()
        try { call.execute().use { response ->
            val stream=response.body?.source()
            val type=response.header("Content-Type").orEmpty()
            val text=if(stream==null)"" else if(type.startsWith("text/event-stream",true)) {
                ContentSse.read(stream,body.opt("id")?.toString())
            } else {
                val buffer=okio.Buffer();var total=0L
                while(true){val n=stream.read(buffer,8192);if(n<0)break;total+=n;if(total>MAX_BYTES)throw ContentFailure("响应内容过大")}
                buffer.readUtf8()
            }
            return ContentResponse(response.code,text,response.header("Mcp-Session-Id"))
        } } finally { if(active===call)active=null }
    }
    companion object { private const val MAX_BYTES=4*1024*1024 }
}

internal data class ReadingBook(val id:String,val title:String,val author:String,val cover:String,val link:String,
                                val finished:Boolean,val audio:Boolean=false,val lastRead:Long=0)
internal data class ReadingShelf(val books:List<ReadingBook>,val articles:Boolean,val truncated:Boolean)
internal data class ReadingExcerpt(val text:String,val chapter:String,val timestamp:Long,val thought:Boolean,val original:String="",
                                   val chapterId:String="",val range:String="")
internal data class ReadingDetails(val progress:Int?,val excerpts:List<ReadingExcerpt>,val incomplete:Boolean,val readSeconds:Long?=null,
                                   val intro:String="",val category:String="")
internal data class ReadingNotebook(val book:ReadingBook,val highlights:Int,val thoughts:Int,val bookmarks:Int,val progress:Int?)
internal data class ReadingNotebookPage(val books:List<ReadingNotebook>,val totalBooks:Int?,val nextCursor:Long?,val incomplete:Boolean)

/** Implements only documented, read-only calls to Tencent's official gateway. */
internal class WeReadClient(private val transport:ContentTransport=ContentHttpTransport()) {
    private fun call(key:String,name:String,parameters:JSONObject=JSONObject()):JSONObject {
        val body=JSONObject(parameters.toString()).put("api_name",name).put("skill_version","1.0.6")
        val response=transport.post("https://i.weread.qq.com/api/agent/gateway",body,
            mapOf("Authorization" to "Bearer $key","Accept" to "application/json"))
        if(response.status==401||response.status==403)throw ContentFailure("Key 无效或已失效，请重新连接")
        if(response.status !in 200..299)throw ContentFailure("微信读书暂时无法连接（${response.status}）")
        val json=try { JSONObject(response.body) } catch(_:Exception){throw ContentFailure("微信读书返回的数据无法读取")}
        if(json.optInt("errcode",0)!=0)throw ContentFailure("微信读书未能完成请求，请检查 Key 或稍后重试")
        return json.optJSONObject("data")?.takeIf { data ->
            listOf("books","albums","mp","updated","reviews","book","intro","title",
                "readStat","readDays","totalReadTime","dailyReadTimes","readLongest").any(data::has)
        } ?: json
    }
    fun yearbook(key:String,year:Int):ReadingYearbook {
        if(year !in 1970..java.time.LocalDate.now().year)throw ContentFailure("无法查看该年份")
        val base=java.time.LocalDate.of(year,7,1).atStartOfDay(java.time.ZoneId.systemDefault()).toEpochSecond()
        return parseReadingYearbook(year,call(key,"/readdata/detail",JSONObject().put("mode","annually").put("baseTime",base)))
    }
    fun shelf(key:String):ReadingShelf {
        val result=call(key,"/shelf/sync");val list=ArrayList<ReadingBook>();var truncated=false
        if(!result.has("books")&&!result.has("albums")&&!result.has("mp"))throw ContentFailure("微信读书未返回书架，请稍后重试")
        val books=result.optJSONArray("books") ?: JSONArray()
        for(i in 0 until books.length()){
            if(list.size>=2000){truncated=true;break}
            val o=books.optJSONObject(i) ?: continue;val id=o.text("bookId");if(id.isEmpty())continue
            list.add(ReadingBook(id,o.text("title").ifBlank { "未命名书籍" },o.text("author"),o.text("cover"),
                o.text("readerLink").ifBlank { o.text("deepLink") },o.optInt("finishReading")==1,lastRead=o.optLong("readUpdateTime")))
        }
        val albums=result.optJSONArray("albums") ?: JSONArray()
        for(i in 0 until albums.length()){
            if(list.size>=2000){truncated=true;break}
            val row=albums.optJSONObject(i) ?: continue;val o=row.optJSONObject("albumInfo") ?: continue
            val id=o.text("albumId");if(id.isEmpty())continue
            list.add(ReadingBook(id,o.text("name").ifBlank { "未命名有声书" },o.text("authorName"),o.text("cover"),
                o.text("readerLink").ifBlank { o.text("deepLink") },false,true,
                row.optJSONObject("albumInfoExtra")?.optLong("lectureReadUpdateTime") ?: 0))
        }
        val mp=result.opt("mp");val articles=when(mp){is JSONObject->mp.length()>0;is JSONArray->mp.length()>0;is String->mp.isNotBlank();else->false}
        return ReadingShelf(list.distinctBy { (if(it.audio)"audio:" else "book:")+it.id },articles,truncated)
    }
    /** A page of books with personal notes. The cursor is the last entry's sort value. */
    fun notebooks(key:String,lastSort:Long=0):ReadingNotebookPage {
        val parameters=JSONObject().put("count",20)
        if(lastSort>0)parameters.put("lastSort",lastSort)
        val result=call(key,"/user/notebooks",parameters)
        val rows=result.optJSONArray("books") ?: throw ContentFailure("笔记本暂时无法读取，请稍后重试")
        val books=ArrayList<ReadingNotebook>(rows.length())
        for(i in 0 until rows.length()) {
            val row=rows.optJSONObject(i) ?: continue
            val info=row.optJSONObject("book") ?: continue
            val id=row.text("bookId").ifBlank { info.text("bookId") };if(id.isBlank())continue
            val book=ReadingBook(id,info.text("title").ifBlank { "未命名书籍" },info.text("author"),info.text("cover"),
                info.text("readerLink").ifBlank { info.text("deepLink") },row.optInt("markedStatus")==1)
            val progress=if(row.has("readingProgress")&&!row.isNull("readingProgress"))row.optInt("readingProgress").coerceIn(0,100) else null
            books.add(ReadingNotebook(book,row.optInt("noteCount").coerceAtLeast(0),row.optInt("reviewCount").coerceAtLeast(0),
                row.optInt("bookmarkCount").coerceAtLeast(0),progress))
        }
        val more=result.optInt("hasMore")==1
        val cursor=if(rows.length()>0)rows.optJSONObject(rows.length()-1)?.optLong("sort") ?: 0L else 0L
        val validCursor=cursor>0 && cursor!=lastSort
        val total=if(result.has("totalBookCount")&&!result.isNull("totalBookCount"))result.optInt("totalBookCount").coerceAtLeast(0) else null
        return ReadingNotebookPage(books.distinctBy { it.book.id },total,if(more&&validCursor)cursor else null,more&&!validCursor)
    }
    fun detail(key:String,id:String):ReadingDetails {
        val highlightResult=runCatching { call(key,"/book/bookmarklist",JSONObject().put("bookId",id)) }
        val highlights=highlightResult.getOrNull() ?: JSONObject()
        val chapters=HashMap<String,String>();val chapterArray=highlights.optJSONArray("chapters") ?: JSONArray()
        for(i in 0 until chapterArray.length()){val c=chapterArray.optJSONObject(i) ?: continue;chapters[c.optString("chapterUid")]=c.optString("title")}
        val out=ArrayList<ReadingExcerpt>();var incomplete=highlightResult.isFailure;var reviewSucceeded=false
        val marks=highlights.optJSONArray("updated") ?: JSONArray()
        for(i in 0 until marks.length()){
            if(out.size>=500){incomplete=true;break}
            val o=marks.optJSONObject(i) ?: continue;val text=o.text("markText");if(text.isBlank())continue
            out.add(ReadingExcerpt(text,chapters[o.optString("chapterUid")].orEmpty(),o.optLong("createTime"),false,
                chapterId=o.text("chapterUid"),range=o.text("range")))
        }
        var cursor=0L;var pages=0
        do {
            val response=runCatching { call(key,"/review/list/mine",JSONObject().put("bookid",id).put("synckey",cursor).put("count",50)) }.getOrNull()
            if(response==null){incomplete=true;break};reviewSucceeded=true
            val reviews=response.optJSONArray("reviews") ?: JSONArray()
            for(i in 0 until reviews.length()){
                if(out.size>=500){incomplete=true;break}
                val r=reviews.optJSONObject(i)?.optJSONObject("review") ?: continue;val text=r.text("content");if(text.isBlank())continue
                val chapterId=r.text("chapterUid")
                out.add(ReadingExcerpt(text,r.text("chapterName").ifBlank { chapters[chapterId].orEmpty() },
                    r.optLong("createTime"),true,r.text("abstract"),chapterId,r.text("range")))
            }
            pages++;val next=response.optLong("synckey",0)
            val more=response.optInt("hasMore",0)==1
            if(!more)break
            if(next<=0||next==cursor||pages>=10||out.size>=500){incomplete=true;break}
            cursor=next
        } while(true)
        if(highlightResult.isFailure&&!reviewSucceeded)throw ContentFailure("划线与想法暂时无法读取，请稍后重试")
        val reading=runCatching { call(key,"/book/getprogress",JSONObject().put("bookId",id)).optJSONObject("book") }.getOrNull()
        val progress=reading?.let { if(it.has("progress")&&!it.isNull("progress"))it.optInt("progress").coerceIn(0,100) else null }
        val seconds=reading?.let { if(it.has("recordReadingTime")&&!it.isNull("recordReadingTime"))it.optLong("recordReadingTime").coerceAtLeast(0) else null }
        val info=runCatching { call(key,"/book/info",JSONObject().put("bookId",id)) }.getOrNull()
        val bookInfo=info?.optJSONObject("book") ?: info
        return ReadingDetails(progress,out.sortedByDescending { it.timestamp },incomplete,seconds,
            bookInfo?.text("intro").orEmpty(),bookInfo?.text("category").orEmpty())
    }
}

/** Reusable Streamable HTTP transport for provider-specific adapters. */
internal class McpHttpClient(private val url:String,private val token:String,private val transport:ContentTransport=ContentHttpTransport()) {
    private var session:String?=null;private var version="2025-11-25";private var nextId=0
    val tools=linkedSetOf<String>()
    init {
        val u=try { URI(url) } catch(_:Exception){throw ContentFailure("服务器地址无效")}
        if(u.scheme!="https"||u.host.isNullOrBlank()||u.userInfo!=null||u.fragment!=null)throw ContentFailure("请输入 HTTPS 服务器地址")
        if(token.any { it=='\n'||it=='\r' })throw ContentFailure("访问令牌格式无效")
    }
    private fun send(method:String,params:JSONObject=JSONObject(),notify:Boolean=false):JSONObject {
        val request=JSONObject().put("jsonrpc","2.0").put("method",method).put("params",params)
        if(!notify)request.put("id",++nextId)
        val headers=mutableMapOf("Accept" to "application/json, text/event-stream")
        if(token.isNotBlank())headers["Authorization"]="Bearer $token"
        if(method!="initialize")headers["MCP-Protocol-Version"]=version
        session?.let { headers["Mcp-Session-Id"]=it }
        val r=transport.post(url,request,headers);if(r.session!=null)session=r.session
        if(r.status==401||r.status==403)throw ContentFailure("服务器未授权，请检查访问令牌")
        if(r.status !in 200..299)throw ContentFailure("MCP 服务器连接失败（${r.status}）")
        if(notify)return JSONObject()
        val envelope=try { JSONObject(r.body) } catch(_:Exception){throw ContentFailure("MCP 服务器返回了无法读取的数据")}
        if(envelope.optString("jsonrpc")!="2.0" || envelope.opt("id")?.toString()!=nextId.toString())
            throw ContentFailure("MCP 服务器响应不匹配")
        if(envelope.has("error"))throw ContentFailure("MCP 请求未完成，请检查服务器状态")
        return envelope.optJSONObject("result") ?: throw ContentFailure("MCP 响应缺少结果")
    }
    fun connect():Set<String> {
        val result=send("initialize",JSONObject().put("protocolVersion",version).put("capabilities",JSONObject())
            .put("clientInfo",JSONObject().put("name","moji-content").put("version","1.0")))
        val negotiated=result.optString("protocolVersion")
        if(negotiated !in setOf("2025-11-25","2025-06-18","2025-03-26"))throw ContentFailure("暂不支持此 MCP 协议版本")
        version=negotiated;send("notifications/initialized",notify=true)
        tools.clear();var cursor="";var pages=0
        do {
            val args=JSONObject();if(cursor.isNotEmpty())args.put("cursor",cursor)
            val page=send("tools/list",args);val list=page.optJSONArray("tools") ?: throw ContentFailure("MCP 服务未返回工具列表")
            for(i in 0 until list.length())list.optJSONObject(i)?.text("name")?.takeIf { it.isNotBlank() }?.let { tools.add(it) }
            val next=page.text("nextCursor");pages++;if(next.isBlank()||next==cursor)break;cursor=next
        } while(pages<8)
        return tools.toSet()
    }
    fun call(name:String,args:JSONObject):JSONObject {
        if(name !in tools)throw ContentFailure("该 MCP 服务没有提供所需功能")
        return send("tools/call",JSONObject().put("name",name).put("arguments",args))
    }
}
