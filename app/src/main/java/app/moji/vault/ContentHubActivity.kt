package app.moji.vault

import android.content.ActivityNotFoundException
import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.FrameLayout
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import org.json.JSONObject
import java.util.concurrent.Executors
import java.util.concurrent.Future
import java.util.UUID

/** Foreground-only reading and music connections. No background sync or service is started. */
internal class ContentHubActivity:MojiActivity() {
    private val io=Executors.newSingleThreadExecutor()
    @Volatile private var revision=0
    private var active:Future<*>?=null
    private var musicClient:McpMusicClient?=null
    private var musicPage=0
    private var musicQuery=""
    private var musicMode=""
    private var musicRetry="connect"
    private var musicRetryQuery=""
    internal var musicSource by mutableStateOf("direct");private set
    internal var page by mutableStateOf("hub");private set
    internal var readLinked by mutableStateOf(false);private set
    internal var musicLinked by mutableStateOf(false);private set
    internal var directMusicLinked by mutableStateOf(false);private set
    internal var musicReady by mutableStateOf(false);private set
    internal var loading by mutableStateOf(false);private set
    internal var error by mutableStateOf("");private set
    internal var shelf by mutableStateOf<ReadingShelf?>(null);private set
    internal var chosen by mutableStateOf<ReadingBook?>(null);private set
    internal var details by mutableStateOf<ReadingDetails?>(null);private set
    internal var music by mutableStateOf<List<MusicEntry>>(emptyList());private set
    internal var musicTitle by mutableStateOf("");private set
    internal var musicMore by mutableStateOf(false);private set
    internal var musicTools by mutableStateOf<Set<String>>(emptySet());private set
    internal var showReadSettings by mutableStateOf(false)
    internal var showMusicSettings by mutableStateOf(false)
    internal var showNeteaseLogin by mutableStateOf(false)
    internal var showNeteaseAccount by mutableStateOf(false)

    private val musicLogin=registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if(result.resultCode==Activity.RESULT_OK) {
            val session=NeteaseCookies.filter(result.data?.getStringExtra(NeteaseLoginActivity.EXTRA_COOKIE).orEmpty())
            if(session.isNotEmpty())connectDirectMusic(session) else error="登录信息无效，请重新登录"
        }
    }

    override fun onCreate(savedInstanceState:Bundle?) {
        super.onCreate(savedInstanceState);SecurityWindow.apply(this,window)
        val prefs=getSharedPreferences("content-connections",0)
        readLinked=prefs.contains("weread");musicLinked=prefs.contains("music");directMusicLinked=prefs.contains("netease")
        val root=FrameLayout(this)
        root.addView(ComposeView(this).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
            setContent { MojiTheme(Ui.style(this@ContentHubActivity),Ui.theme(this@ContentHubActivity)) { ContentHubScreen(this@ContentHubActivity) } }
        },FrameLayout.LayoutParams(-1,-1))
        Ui.window(this,root)
    }
    override fun onStart(){SecurityWindow.apply(this,window);super.onStart()}
    override fun onDestroy(){revision++;active?.cancel(true);io.shutdownNow();super.onDestroy()}
    @Deprecated("Deprecated in Java") override fun onBackPressed(){if(page!="hub")back() else super.onBackPressed()}
    internal fun back(){
        revision++;active?.cancel(true);loading=false;error=""
        page=if(page=="detail")"reading" else "hub"
    }
    internal fun openReading(){readLinked=getSharedPreferences("content-connections",0).contains("weread");page="reading";error="";if(readLinked&&shelf==null)refreshReading()}
    internal fun openMusic(){
        val prefs=getSharedPreferences("content-connections",0);musicLinked=prefs.contains("music");directMusicLinked=prefs.contains("netease")
        if(musicSource!="direct"){music=emptyList();musicTitle="";musicMore=false}
        page="music";error="";musicSource="direct";musicReady=true;musicTools=setOf("music_search","get_user_library")
    }
    private fun <T> run(work:()->T,done:(Result<T>)->Unit){
        val ticket=++revision;active?.cancel(true);loading=true;error=""
        active=io.submit {
            val result=runCatching(work)
            runOnUiThread { if(ticket==revision&&!isFinishing&&!isDestroyed){loading=false;done(result)} }
        }
    }
    private fun message(error:Throwable):String = if(error is ContentFailure)error.message ?: "连接暂时不可用" else "连接暂时不可用，请检查网络后重试"
    internal fun connectReading(raw:String){
        val key=raw.trim()
        if(!key.startsWith("wrk-")||key.length !in 8..512||key.any { it.isWhitespace() }){error="请输入微信读书的有效 Key";return}
        run({ val result=WeReadClient().shelf(key);if(Thread.currentThread().isInterrupted)throw java.io.InterruptedIOException();ContentSecrets.write(applicationContext,"weread",JSONObject().put("key",key));result }) { result ->
            result.onSuccess { readLinked=true;shelf=it;showReadSettings=false }.onFailure { error=message(it) }
        }
    }
    internal fun refreshReading(){
        run({ val key=ContentSecrets.read(applicationContext,"weread")?.optString("key").orEmpty()
            if(key.isEmpty())throw ContentFailure("请先连接微信读书")
            WeReadClient().shelf(key) }) { result -> result.onSuccess { shelf=it }.onFailure { error=message(it) } }
    }
    internal fun disconnectReading(){
        run({ ContentSecrets.clear(applicationContext,"weread") }) { result -> result.onSuccess {
            readLinked=false;shelf=null;details=null;chosen=null;showReadSettings=false
        }.onFailure { error=message(it) } }
    }
    internal fun selectBook(book:ReadingBook){
        chosen=book;details=null;page="detail";error=""
        if(book.audio)return
        run({ val key=ContentSecrets.read(applicationContext,"weread")?.optString("key").orEmpty()
            if(key.isEmpty())throw ContentFailure("请先连接微信读书")
            WeReadClient().detail(key,book.id) }) { result -> result.onSuccess { details=it }.onFailure { error=message(it) } }
    }
    internal fun retryBook(){chosen?.let { selectBook(it) }}
    internal fun saveReadingNote(){
        val book=chosen ?: return;val entries=details?.excerpts ?: return;if(entries.isEmpty())return
        val content=buildString {
            append("来自微信读书：").append(book.title).append('\n')
            entries.forEach { excerpt ->
                append('\n');if(excerpt.chapter.isNotBlank())append(excerpt.chapter).append('\n')
                if(excerpt.original.isNotBlank())append("原文：").append(excerpt.original).append('\n')
                append(if(excerpt.thought)"想法：" else "划线：").append(excerpt.text).append('\n')
            }
        }
        val body=if(content.length>49_900) {
            val end=if(Character.isHighSurrogate(content[49_898]))49_898 else 49_899
            content.take(end)+"…"
        } else content
        run({ NotesStore.get(applicationContext).save(0,"",book.title.take(150),body,"微信读书","阅读",UUID.randomUUID().toString()) }) { result ->
            result.onSuccess { Toast.makeText(this,"已保存到知识库",Toast.LENGTH_SHORT).show() }.onFailure { error="保存失败，请重试" }
        }
    }
    internal fun connectMusic(address:String,rawToken:String){
        val url=address.trim();val token=rawToken.trim()
        if(url.length>2048||token.length>2048){error="连接信息过长";return}
        run({ val client=McpMusicClient(url,token);val tools=client.connect();if(Thread.currentThread().isInterrupted)throw java.io.InterruptedIOException()
            ContentSecrets.write(applicationContext,"music",JSONObject().put("url",url).put("token",token));client to tools }) { result ->
            result.onSuccess { (client,tools)->musicClient=client;musicTools=tools;musicLinked=true;musicReady=true;musicSource="mcp";showMusicSettings=false;music=emptyList();musicTitle="";musicMore=false }
                .onFailure { error=message(it) }
        }
    }
    private fun restoreMusic(){
        musicRetry="connect"
        run({ val saved=ContentSecrets.read(applicationContext,"music") ?: throw ContentFailure("请先连接音乐服务")
            val client=McpMusicClient(saved.optString("url"),saved.optString("token"));client to client.connect() }) { result ->
            result.onSuccess { (client,tools)->musicClient=client;musicTools=tools;musicReady=true;musicSource="mcp";showMusicSettings=false;music=emptyList();musicTitle="";musicMore=false }
                .onFailure { if(musicSource=="mcp")musicReady=false;error=message(it) }
        }
    }
    internal fun useSavedMusic(){if(musicLinked)restoreMusic()}
    internal fun disconnectMusic(){
        run({ ContentSecrets.clear(applicationContext,"music") }) { result -> result.onSuccess {
            musicClient=null;musicLinked=false;musicSource="direct";musicReady=true;musicTools=setOf("music_search","get_user_library");music=emptyList();musicTitle="";musicMore=false;showMusicSettings=false
        }.onFailure { error=message(it) } }
    }
    internal fun startNeteaseLogin(){
        showNeteaseLogin=false
        try { musicLogin.launch(Intent(this,NeteaseLoginActivity::class.java)) }
        catch(_:ActivityNotFoundException){error="暂时无法打开登录页面"}
    }
    private fun connectDirectMusic(cookie:String){
        run({
            val account=NeteaseDirect(cookie).account();if(Thread.currentThread().isInterrupted)throw java.io.InterruptedIOException()
            ContentSecrets.write(applicationContext,"netease",JSONObject().put("cookie",cookie).put("uid",account.id).put("name",account.name));account
        }) { result -> result.onSuccess {
            directMusicLinked=true;musicSource="direct";musicReady=true;musicTools=setOf("music_search","get_user_library")
            music=emptyList();musicTitle="";musicMore=false;Toast.makeText(this,"已连接网易云音乐",Toast.LENGTH_SHORT).show()
        }.onFailure { error=message(it) } }
    }
    internal fun disconnectDirectMusic(){
        run({ ContentSecrets.clear(applicationContext,"netease") }) { result -> result.onSuccess {
            directMusicLinked=false;music=emptyList();musicTitle="";musicMore=false;showNeteaseAccount=false
        }.onFailure { error=message(it) } }
    }
    internal fun useDirectMusic(){
        musicSource="direct";musicReady=true;musicTools=setOf("music_search","get_user_library");music=emptyList();musicTitle="";musicMore=false
        showMusicSettings=false;showNeteaseAccount=false;error=""
    }
    private fun directSession():JSONObject? = ContentSecrets.read(applicationContext,"netease")
    internal fun searchMusic(query:String){
        val value=query.trim().take(120);if(value.isEmpty())return
        val source=musicSource;val client=musicClient
        if(source=="mcp"&&client==null){error="请先连接音乐服务";return}
        musicRetry="search";musicRetryQuery=value
        run({ if(source=="mcp")client!!.search(value,1) else NeteaseDirect(directSession()?.optString("cookie").orEmpty()).search(value,1) }) { result ->
            result.onSuccess { music=it.entries;musicMore=it.hasMore;musicPage=1;musicMode="search";musicQuery=value;musicTitle="搜索结果" }.onFailure { error=message(it) }
        }
    }
    internal fun loadPlaylists(){
        val source=musicSource;val client=musicClient
        if(source=="direct"&&!directMusicLinked){showNeteaseLogin=true;return}
        if(source=="mcp"&&client==null){error="请先连接音乐服务";return}
        musicRetry="library"
        run({ if(source=="mcp")client!!.library(1) else {
            val session=directSession() ?: throw ContentFailure("请先登录网易云音乐")
            NeteaseDirect(session.optString("cookie")).library(session.optLong("uid"),1)
        } }) { result -> result.onSuccess { music=it.entries;musicMore=it.hasMore;musicPage=1;musicMode="library";musicTitle="我的歌单" }.onFailure { error=message(it) } }
    }
    internal fun moreMusic(){
        val source=musicSource;val client=musicClient;val next=musicPage+1;val mode=musicMode;val query=musicQuery
        if(source=="mcp"&&client==null)return
        musicRetry="more"
        run({ if(source=="mcp") { if(mode=="search")client!!.search(query,next) else client!!.library(next) } else {
            val session=directSession();val direct=NeteaseDirect(session?.optString("cookie").orEmpty())
            if(mode=="search")direct.search(query,next) else direct.library(session?.optLong("uid") ?: 0,next)
        } }) { result -> result.onSuccess {
            music=(music+it.entries).distinctBy { item->item.id };musicPage=next;musicMore=it.hasMore&&it.entries.isNotEmpty()
        }.onFailure { error=message(it) } }
    }
    internal fun retryMusic(){
        if(musicSource=="mcp"&&!musicReady){if(musicLinked)restoreMusic();return}
        when(musicRetry){"search"->searchMusic(musicRetryQuery);"library"->loadPlaylists();"more"->moreMusic();else->if(musicSource=="mcp")restoreMusic()}
    }
    internal fun openLink(value:String){
        val uri=runCatching { Uri.parse(value) }.getOrNull() ?: return
        val host=uri.host.orEmpty().lowercase()
        val allowed=(uri.scheme=="https"&&(host=="weread.qq.com"||host.endsWith(".weread.qq.com")||host=="music.163.com")) || uri.scheme=="weread"
        if(!allowed){Toast.makeText(this,"没有可用的官方链接",Toast.LENGTH_SHORT).show();return}
        try { startActivity(Intent(Intent.ACTION_VIEW,uri).addCategory(Intent.CATEGORY_BROWSABLE)) }
        catch(_:ActivityNotFoundException){Toast.makeText(this,"没有可打开此链接的应用",Toast.LENGTH_SHORT).show()}
    }
    internal fun openWeReadKeyPage(){openLink("https://weread.qq.com/r/weread-skills")}
    internal fun openMusicGuide(){
        try { startActivity(Intent(Intent.ACTION_VIEW,Uri.parse("https://github.com/YuanYeYouTao/netease-music-mcp")).addCategory(Intent.CATEGORY_BROWSABLE)) }
        catch(_:ActivityNotFoundException){Toast.makeText(this,"没有可用的浏览器",Toast.LENGTH_SHORT).show()}
    }
}
