package app.moji.vault

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.FrameLayout
import android.widget.Toast
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import org.json.JSONObject
import java.util.concurrent.Executors
import java.util.concurrent.Future
import java.util.UUID

/** Foreground-only reading connection. No background sync or service is started. */
internal class ContentHubActivity:MojiActivity() {
    private val io=Executors.newSingleThreadExecutor()
    @Volatile private var revision=0
    @Volatile private var modelTransport:ContentHttpTransport?=null
    private var modelInProgress=false
    private var active:Future<*>?=null
    internal var page by mutableStateOf("reading");private set
    internal var readLinked by mutableStateOf(false);private set
    internal var loading by mutableStateOf(false);private set
    internal var error by mutableStateOf("");private set
    internal var shelf by mutableStateOf<ReadingShelf?>(null);private set
    internal var libraryTab by mutableStateOf("shelf");private set
    internal var notebooks by mutableStateOf<List<ReadingNotebook>?>(null);private set
    internal var notebookTotal by mutableStateOf<Int?>(null);private set
    internal var notebookCursor by mutableStateOf<Long?>(null);private set
    internal var notebookIncomplete by mutableStateOf(false);private set
    private var notebookRetryMore=false
    internal var chosen by mutableStateOf<ReadingBook?>(null);private set
    internal var details by mutableStateOf<ReadingDetails?>(null);private set
    internal var showReadSettings by mutableStateOf(false)
    internal var yearbook by mutableStateOf<ReadingYearbook?>(null);private set
    internal var year by mutableStateOf(java.time.LocalDate.now().year);private set
    internal var insights by mutableStateOf<ReadingInsights?>(null);private set
    internal var showModelSettings by mutableStateOf(false)
    internal var modelConfigured by mutableStateOf(false);private set
    internal var modelKeyAvailable by mutableStateOf(false);private set
    internal var modelBase by mutableStateOf("");private set
    internal var modelName by mutableStateOf("");private set
    internal var modelHost by mutableStateOf("");private set

    override fun onCreate(savedInstanceState:Bundle?) {
        super.onCreate(savedInstanceState);SecurityWindow.apply(this,window)
        val prefs=getSharedPreferences("content-connections",0)
        readLinked=prefs.contains("weread")
        modelConfigured=prefs.contains("reading-model")
        modelHost=prefs.getString("reading-model-host","").orEmpty()
        val root=FrameLayout(this)
        root.addView(ComposeView(this).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
            setContent { MojiTheme(Ui.style(this@ContentHubActivity),Ui.theme(this@ContentHubActivity)) { ContentHubScreen(this@ContentHubActivity) } }
        },FrameLayout.LayoutParams(-1,-1))
        Ui.window(this,root)
        if(readLinked)refreshReading()
    }
    override fun onStart(){SecurityWindow.apply(this,window);super.onStart()}
    override fun onStop(){
        if(modelInProgress){cancelPending();error="生成已暂停，返回后可重试"}
        super.onStop()
    }
    override fun onDestroy(){cancelPending();io.shutdownNow();super.onDestroy()}
    override fun previewRootOnBack():Boolean = page=="reading"
    @Deprecated("Deprecated in Java") override fun onBackPressed(){if(page!="reading")back() else super.onBackPressed()}
    internal fun back(){
        cancelPending()
        page="reading"
    }
    private fun cancelPending(){revision++;active?.cancel(true);modelTransport?.cancel();modelTransport=null;modelInProgress=false;loading=false;error=""}
    private fun <T> run(work:()->T,done:(Result<T>)->Unit){
        val ticket=++revision;active?.cancel(true);modelTransport?.cancel();modelTransport=null;modelInProgress=false;loading=true;error=""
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
            result.onSuccess {
                readLinked=true;shelf=it;libraryTab="shelf";notebooks=null;notebookCursor=null;notebookTotal=null
                notebookIncomplete=false;showReadSettings=false
            }.onFailure { error=message(it) }
        }
    }
    internal fun refreshReading(){
        run({ val key=ContentSecrets.read(applicationContext,"weread")?.optString("key").orEmpty()
            if(key.isEmpty())throw ContentFailure("请先连接微信读书")
            WeReadClient().shelf(key) }) { result -> result.onSuccess { shelf=it }.onFailure { error=message(it) } }
    }
    internal fun disconnectReading(){
        run({ ContentSecrets.clear(applicationContext,"weread") }) { result -> result.onSuccess {
            readLinked=false;shelf=null;notebooks=null;notebookCursor=null;notebookTotal=null;notebookIncomplete=false
            libraryTab="shelf";details=null;chosen=null;showReadSettings=false
        }.onFailure { error=message(it) } }
    }
    internal fun selectLibraryTab(tab:String){
        if(tab==libraryTab)return
        cancelPending();libraryTab=tab
        if(tab=="notebooks"&&notebooks==null)loadNotebooks(true)
        else if(tab=="shelf"&&shelf==null)refreshReading()
    }
    internal fun refreshLibrary(){if(libraryTab=="notebooks")loadNotebooks(true) else refreshReading()}
    internal fun retryLibrary(){
        if(libraryTab=="notebooks"&&notebookRetryMore&&notebookCursor!=null)loadNotebooks(false) else refreshLibrary()
    }
    internal fun loadNotebooks(reset:Boolean){
        val cursor=if(reset)0L else notebookCursor ?: return
        notebookRetryMore=!reset
        run({ val key=ContentSecrets.read(applicationContext,"weread")?.optString("key").orEmpty()
            if(key.isEmpty())throw ContentFailure("请先连接微信读书")
            WeReadClient().notebooks(key,cursor) }) { result -> result.onSuccess { next ->
                notebooks=(if(reset)emptyList() else notebooks.orEmpty()).plus(next.books).distinctBy { it.book.id }
                notebookTotal=next.totalBooks ?: if(reset)null else notebookTotal
                notebookCursor=next.nextCursor;notebookIncomplete=next.incomplete
            }.onFailure { error=message(it) } }
    }
    internal fun selectBook(book:ReadingBook){
        chosen=book;details=null;insights=null;page="detail";error=""
        if(book.audio){cancelPending();return}
        run({ val key=ContentSecrets.read(applicationContext,"weread")?.optString("key").orEmpty()
            if(key.isEmpty())throw ContentFailure("请先连接微信读书")
            WeReadClient().detail(key,book.id) }) { result -> result.onSuccess { details=it }.onFailure { error=message(it) } }
    }
    internal fun retryBook(){chosen?.let { selectBook(it) }}
    internal fun openYearbook(){
        cancelPending();page="yearbook";year=java.time.LocalDate.now().year;loadYearbook()
    }
    internal fun changeYear(delta:Int){
        val next=(year+delta).coerceIn(1970,java.time.LocalDate.now().year)
        if(next!=year){year=next;loadYearbook()}
    }
    internal fun loadYearbook(){
        val requested=year;yearbook=null
        run({ val key=ContentSecrets.read(applicationContext,"weread")?.optString("key").orEmpty()
            if(key.isEmpty())throw ContentFailure("请先连接微信读书")
            WeReadClient().yearbook(key,requested) }) { result -> result.onSuccess { yearbook=it }.onFailure { error=message(it) } }
    }
    internal fun openMosaic(){cancelPending();page="mosaic"}
    internal fun openModelSettings(){
        run({ try { ContentSecrets.read(applicationContext,"reading-model") } catch(_:Exception){ null } }) { result ->
            result.onSuccess { config ->
                modelBase=config?.optString("base").orEmpty();modelName=config?.optString("model").orEmpty()
                modelKeyAvailable=!config?.optString("key").isNullOrBlank()
                if(modelConfigured&&!modelKeyAvailable)error="保存的模型配置不可用，请重新填写密钥或移除配置"
                showModelSettings=true
            }.onFailure { error=message(it) }
        }
    }
    internal fun saveModel(base:String,model:String,key:String){
        run({ val old=try { ContentSecrets.read(applicationContext,"reading-model") } catch(_:Exception){ null }
            val actual=resolveReadingModelKey(base,key,old)
            val config=ReadingModelSettings(base.trim(),model.trim(),actual);config.endpoint()
            ContentSecrets.write(applicationContext,"reading-model",JSONObject().put("base",config.base).put("model",config.model).put("key",config.key))
            applicationContext.getSharedPreferences("content-connections",0).edit().putString("reading-model-host",config.host()).apply()
            config.host() }) { result -> result.onSuccess { modelHost=it;modelConfigured=true;showModelSettings=false }
            .onFailure { error=message(it) } }
    }
    internal fun removeModel(){
        run({ ContentSecrets.clear(applicationContext,"reading-model")
            applicationContext.getSharedPreferences("content-connections",0).edit().remove("reading-model-host").apply() }) { result ->
            result.onSuccess { modelConfigured=false;modelKeyAvailable=false;modelHost="";modelBase="";modelName="";showModelSettings=false }
                .onFailure { error=message(it) }
        }
    }
    internal fun generateInsights(){
        val book=chosen ?: return;val snapshot=details ?: return
        run({ val config=ContentSecrets.read(applicationContext,"reading-model") ?: throw ContentFailure("请先配置模型服务")
            val transport=ContentHttpTransport();modelTransport=transport
            try {
                if(Thread.currentThread().isInterrupted){transport.cancel();throw java.io.InterruptedIOException()}
                ReadingInsightsClient(transport).generate(ReadingModelSettings(config.optString("base"),config.optString("model"),config.optString("key")),
                    book,snapshot.excerpts,snapshot.incomplete)
            } finally { if(modelTransport===transport)modelTransport=null }
        }) { result -> modelInProgress=false;result.onSuccess { insights=it }.onFailure { error=message(it) } }
        modelInProgress=true
    }
    internal fun saveReadingAction(action:ReadingAction){
        val book=chosen ?: return
        val body=buildString {
            append(action.detail).append("\n\n来自《").append(book.title).append("》的阅读建议\n")
            action.evidence.forEach { append("\n").append(if(it.thought)"想法：" else "划线：").append(it.text).append('\n') }
        }
        run({ NotesStore.get(applicationContext).save(0,"",action.title.take(150),body.take(49_900),"阅读行动","阅读",UUID.randomUUID().toString()) }) { result ->
            result.onSuccess { Toast.makeText(this,"已保存到知识库",Toast.LENGTH_SHORT).show() }.onFailure { error="保存失败，请重试" }
        }
    }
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
    internal fun openLink(value:String){
        val uri=runCatching { Uri.parse(value) }.getOrNull() ?: return
        val host=uri.host.orEmpty().lowercase()
        val allowed=(uri.scheme=="https"&&(host=="weread.qq.com"||host.endsWith(".weread.qq.com"))) || uri.scheme=="weread"
        if(!allowed){Toast.makeText(this,"没有可用的官方链接",Toast.LENGTH_SHORT).show();return}
        try { startActivity(Intent(Intent.ACTION_VIEW,uri).addCategory(Intent.CATEGORY_BROWSABLE)) }
        catch(_:ActivityNotFoundException){Toast.makeText(this,"没有可打开此链接的应用",Toast.LENGTH_SHORT).show()}
    }
    internal fun openWeReadKeyPage(){openLink("https://weread.qq.com/r/weread-skills")}

}
