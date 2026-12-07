package app.moji.vault

import android.content.ActivityNotFoundException
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.provider.Settings
import android.widget.FrameLayout
import android.widget.Toast
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.util.UUID
import java.util.concurrent.Executors

/** A local receipt machine. Source collection, encryption and export run off the UI thread. */
internal class ReceiptMachineActivity : MojiActivity() {
    private val io=Executors.newSingleThreadExecutor()
    private var revision=0
    private var lastUsagePermission=false
    private var pendingExportId:String?=null
    private var historyLimit=40
    internal var day by mutableStateOf(LocalDate.now()); private set
    internal var paper by mutableStateOf(0); private set
    internal var includeUsage by mutableStateOf(false); private set
    internal var includeNotices by mutableStateOf(false); private set
    internal var usageGranted by mutableStateOf(false); private set
    internal var loading by mutableStateOf(false); private set
    internal var working by mutableStateOf(false); private set
    internal var limited by mutableStateOf(false); private set
    internal var error by mutableStateOf(""); private set
    internal var items by mutableStateOf<List<ReceiptItem>>(emptyList()); private set
    internal var photos by mutableStateOf<List<ReceiptItem>>(emptyList()); private set
    internal val selected=mutableStateListOf<String>()
    internal var document by mutableStateOf<ReceiptDocument?>(null); private set
    internal var animatePrint by mutableStateOf(false); private set
    internal var selectOpen by mutableStateOf(false)
    internal var historyOpen by mutableStateOf(false)
    internal var previewOpen by mutableStateOf(false)
    internal var history by mutableStateOf<List<ReceiptSummary>>(emptyList()); private set
    internal var historyMore by mutableStateOf(false); private set
    internal var recentReceipts by mutableStateOf<List<ReceiptSummary>>(emptyList()); private set

    private val photoPicker=registerForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(ReceiptSources.MAX_PHOTOS)) { uris ->
        if(uris.isNotEmpty()) {
            working=true
            io.execute {
                val loaded=ReceiptSources.photos(applicationContext,uris)
                runOnUiThread {
                    if(isFinishing||isDestroyed)return@runOnUiThread
                    working=false
                    selected.removeAll(photos.map { it.key }.toSet())
                    photos=loaded;selected.addAll(loaded.map { it.key })
                    if(loaded.size<uris.take(ReceiptSources.MAX_PHOTOS).size) toast("部分图片无法读取")
                }
            }
        }
    }
    private val saveImage=registerForActivityResult(ActivityResultContracts.CreateDocument("image/png")) { uri ->
        val id=pendingExportId;pendingExportId=null
        if(uri!=null && id!=null) {
            working=true
            io.execute {
                val result=runCatching {
                    val saved=ReceiptStore.get(applicationContext).read(id) ?: throw IllegalStateException("小票不存在")
                    ReceiptRenderer.savePng(applicationContext,uri,saved)
                }
                runOnUiThread {
                    if(isFinishing||isDestroyed)return@runOnUiThread
                    working=false;toast(if(result.isSuccess) "小票已保存" else "保存失败，请检查目标文件")
                }
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        SecurityWindow.apply(this,window)
        day=runCatching { LocalDate.parse(savedInstanceState?.getString("day")) }.getOrDefault(LocalDate.now())
        paper=savedInstanceState?.getInt("paper",0)?.coerceIn(0,1) ?: 0
        includeUsage=savedInstanceState?.getBoolean("usage",false) ?: false
        includeNotices=savedInstanceState?.getBoolean("notices",false) ?: false
        pendingExportId=savedInstanceState?.getString("export")
        selected.addAll(savedInstanceState?.getStringArrayList("selected") ?: emptyList())
        photos=decodeDraftPhotos(savedInstanceState?.getString("photos"))
        val root=FrameLayout(this)
        root.addView(ComposeView(this).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
            setContent {
                val workspace = Ui.style(this@ReceiptMachineActivity) == 3
                MojiTheme(if(workspace)3 else 1, if(workspace)Ui.theme(this@ReceiptMachineActivity) else 1) { ReceiptMachineScreen(this@ReceiptMachineActivity) }
            }
        },FrameLayout.LayoutParams(-1,-1))
        Ui.window(this,root)
        // Edge-to-edge system bars are transparent on recent Android releases.
        val chrome = if(Ui.style(this)==3) Ui.bg(this) else Color.rgb(250,250,250)
        root.setBackgroundColor(chrome)
        window.statusBarColor=chrome;window.navigationBarColor=chrome
        Ui.systemBarAppearance(root,chrome)
        usageGranted=ReceiptSources.usageGranted(this);lastUsagePermission=usageGranted
        load(reset=savedInstanceState==null,restore=savedInstanceState!=null)
        loadBox()
        savedInstanceState?.getString("document")?.let { openDocument(it,false) }
    }
    override fun onStart(){SecurityWindow.apply(this,window);super.onStart()}
    override fun onResume(){
        super.onResume()
        usageGranted=ReceiptSources.usageGranted(this)
        if(usageGranted!=lastUsagePermission){lastUsagePermission=usageGranted;if(includeUsage)load(false)}
    }
    override fun onSaveInstanceState(out:Bundle){
        out.putString("day",day.toString());out.putInt("paper",paper);out.putBoolean("usage",includeUsage)
        out.putBoolean("notices",includeNotices);out.putStringArrayList("selected",ArrayList(selected))
        out.putString("photos",encodeDraftPhotos(photos));out.putString("document",document?.id);out.putString("export",pendingExportId)
        super.onSaveInstanceState(out)
    }
    override fun onDestroy(){revision++;GlassCalendar.dismiss(this);io.shutdown();super.onDestroy()}
    @Deprecated("Deprecated in Java") override fun onBackPressed(){if(!GlassCalendar.dismiss(this))super.onBackPressed()}

    internal fun chooseDate(){
        val onSelected: (LocalDate) -> Unit = { value ->
            if(value!=day){day=value;photos=emptyList();selected.clear();document=null;load(true)}
        }
        if(Ui.style(this)==3) GlassCalendar.show(this,null,day,LocalDate.of(1900,1,1),LocalDate.of(2100,12,31),onSelected)
        else GlassCalendar.showLight(this,day,LocalDate.of(1900,1,1),LocalDate.of(2100,12,31),onSelected)
    }
    internal fun setPaper(value:Int){paper=value.coerceIn(0,1)}
    internal fun toggleNotices(){includeNotices=!includeNotices;load(false)}
    internal fun toggleUsage(){
        if(includeUsage&&usageGranted){includeUsage=false;load(false);return}
        includeUsage=true;usageGranted=ReceiptSources.usageGranted(this);lastUsagePermission=usageGranted
        if(usageGranted)load(false) else {
            try { startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) }
            catch(_:ActivityNotFoundException){includeUsage=false;toast("此设备无法打开使用情况访问设置")}
        }
    }
    internal fun pickPhotos(){
        try { photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
        catch(_:ActivityNotFoundException){toast("此设备没有可用的照片选择器")}
    }
    private fun load(reset:Boolean,restore:Boolean=false) {
        val ticket=++revision;val requestedDay=day;val notices=includeNotices;val usage=includeUsage&&usageGranted
        val previous=items.map { it.key }.toSet();loading=true;error=""
        io.execute {
            val result=runCatching { ReceiptSources.load(applicationContext,requestedDay,notices,usage) }
            runOnUiThread {
                if(ticket!=revision||isFinishing||isDestroyed)return@runOnUiThread
                loading=false
                result.onSuccess { fresh ->
                    val newKeys=fresh.items.map { it.key }.toSet()
                    selected.removeAll(previous.filter { it !in newKeys }.toSet())
                    if(reset) { selected.clear();selected.addAll(photos.map { it.key }) }
                    if(restore)selected.removeAll(selected.filter { it !in newKeys && photos.none { photo -> photo.key==it } }.toSet())
                    val additions=if(restore) emptyList() else fresh.items.filter {
                        it.kind!=ReceiptKind.NOTICE && it.kind!=ReceiptKind.USAGE && (reset || it.key !in previous)
                    }.map { it.key }
                    selected.addAll(additions.filter { it !in selected })
                    items=fresh.items;limited=fresh.limited
                }.onFailure { error="记录暂时无法读取，请重试" }
            }
        }
    }
    internal fun retry(){load(false)}
    internal fun setSelected(item:ReceiptItem,checked:Boolean){
        if(checked){if(item.key !in selected)selected.add(item.key)}else selected.remove(item.key)
    }
    internal fun selectAll(){selected.clear();selected.addAll((items+photos).map { it.key })}
    internal fun clearSelection(){selected.clear()}
    internal fun printReceipt(){
        val chosen=(items+photos).filter { it.key in selected }
        if(chosen.isEmpty()||chosen.size>ReceiptStore.MAX_ITEMS||working)return
        val snapshot=ReceiptDocument(UUID.randomUUID().toString(),day,System.currentTimeMillis(),paper,chosen)
        working=true
        io.execute {
            val result=runCatching { ReceiptStore.get(applicationContext).save(snapshot) }
            runOnUiThread {
                if(isFinishing||isDestroyed)return@runOnUiThread
                working=false
                if(result.isSuccess){
                    document=snapshot;animatePrint=true;selectOpen=false
                    recentReceipts=(listOf(ReceiptSummary(snapshot.id,snapshot.day,snapshot.created,snapshot.items.size,snapshot.paper))+recentReceipts).take(3)
                }
                else toast("小票未能保存，请重试")
            }
        }
    }
    internal fun openHistory(){
        historyOpen=true;historyLimit=40;loadHistory()
    }
    internal fun moreHistory(){historyLimit+=40;loadHistory()}
    private fun loadHistory(){
        val limit=historyLimit;working=true
        io.execute {
            val result=runCatching { ReceiptStore.get(applicationContext).list(limit+1) }
            runOnUiThread {
                if(isFinishing||isDestroyed)return@runOnUiThread
                working=false;result.onSuccess { historyMore=it.size>limit;history=it.take(limit);recentReceipts=it.take(3) }.onFailure { toast("小票箱暂时无法读取") }
            }
        }
    }
    internal fun openDocument(id:String,showPreview:Boolean=true){
        working=true
        io.execute {
            val result=runCatching { ReceiptStore.get(applicationContext).read(id) }
            runOnUiThread {
                if(isFinishing||isDestroyed)return@runOnUiThread
                working=false
                val found=result.getOrNull()
                if(found==null)toast("小票暂时无法读取") else {
                    document=found;paper=found.paper;animatePrint=false;historyOpen=false;previewOpen=showPreview
                }
            }
        }
    }
    internal fun deleteDocument(id:String){
        working=true
        io.execute {
            val result=runCatching { ReceiptStore.get(applicationContext).delete(id) }
            runOnUiThread {
                if(isFinishing||isDestroyed)return@runOnUiThread
                working=false
                if(result.getOrDefault(false)) {
                    history=history.filterNot { it.id==id }
                    recentReceipts=recentReceipts.filterNot { it.id==id }
                    if(document?.id==id){document=null;previewOpen=false}
                } else toast("删除失败，请重试")
            }
        }
    }
    internal fun export(){
        val current=document ?: return
        pendingExportId=current.id
        try { saveImage.launch("墨记小票-${current.day}.png") }
        catch(_:ActivityNotFoundException){pendingExportId=null;toast("此设备无法打开文件保存窗口")}
    }
    private fun loadBox(){
        io.execute {
            val result=runCatching { ReceiptStore.get(applicationContext).list(3) }
            runOnUiThread { if(!isFinishing&&!isDestroyed)result.onSuccess { recentReceipts=it } }
        }
    }
    private fun toast(value:String)=Toast.makeText(this,value,Toast.LENGTH_SHORT).show()
    private fun encodeDraftPhotos(items:List<ReceiptItem>):String=JSONArray().apply {
        items.take(ReceiptSources.MAX_PHOTOS).forEach { put(JSONObject().put("key",it.key).put("title",it.title).put("photo",it.thumbnail)) }
    }.toString()
    private fun decodeDraftPhotos(raw:String?):List<ReceiptItem> = try {
        if(raw.isNullOrEmpty())emptyList() else JSONArray(raw).let { a ->
            (0 until minOf(ReceiptSources.MAX_PHOTOS,a.length())).map { i -> a.getJSONObject(i).let { o ->
                ReceiptItem(o.getString("key"),ReceiptKind.PHOTO,null,o.getString("title"),thumbnail=o.getString("photo"))
            } }
        }
    } catch(_:Exception){emptyList()}
}
