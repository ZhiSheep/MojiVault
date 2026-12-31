package app.moji.vault

import android.app.Activity
import android.content.*
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import android.os.PersistableBundle
import android.view.WindowManager
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.text.input.*
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.*
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private fun reminderInfo(row:JSONObject):String {
    val sec=row.optLong("remind_at")
    return listOf(if(sec in 1L..253402300799L)"提醒 "+date(sec) else "",row.optString("remind_repeat"),row.optString("watch_status"))
        .filter{it.isNotBlank() && it!="none"}.joinToString(" · ")
}
private fun nowSec()=System.currentTimeMillis()/1000
private fun date(sec:Long)=Instant.ofEpochSecond(sec.coerceIn(0,253402300799L)).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("MM-dd HH:mm"))
private fun JSONObject.expired()=optLong("expires_at") in 1..nowSec()
private fun JSONObject.labels()=optJSONArray("tags")?.let { a->(0 until a.length()).joinToString(", "){a.getString(it)} }.orEmpty()

private class Draft(val row:JSONObject,val value:JSONObject) {
    val kind=value.getString("kind")
    var ticket=cloudId(false)
    var id= row.getString("id")
    var rev=row.optString("rev")
    var ttl by mutableLongStateOf(-1)
    var burn by mutableStateOf(row.optBoolean("burn_after_read"))
    var dirty by mutableStateOf(rev.isEmpty())
    val fields=mutableStateMapOf<String,String>().apply {
        for(k in listOf("title","url","content","summary","text","username","password","notes")) put(k,value.optString(k))
        put("tags",value.labels())
    }
    fun payload():JSONObject {
        val out=JSONObject()
        for(k in value.keys()) out.put(k,value.get(k))
        val keys=when(kind){
            "image"->listOf("title")
            "login"->listOf("title","url","username","password","notes")
            "text"->listOf("title","text")
            else->listOf("title","url","content","summary")
        }
        for(k in keys) out.put(k,fields[k])
        if(kind=="note" || kind=="bookmark") {
            if(fields["tags"]!=value.labels() || !value.has("tags"))
                out.put("tags",JSONArray(fields["tags"].orEmpty().split(',', '，').map{it.trim()}.filter{it.isNotEmpty()}))
        }
        return out
    }
}

internal class CloudActivity:MojiActivity() {
    companion object {
        @JvmStatic fun library(a:Activity,query:String) {
            a.startActivity(Intent(a,CloudActivity::class.java).putExtra("query",query))
        }
        @JvmStatic fun launch(a:Activity,clip:Boolean) {
            a.startActivity(Intent(a,CloudActivity::class.java).putExtra("clip",clip))
        }
        @JvmStatic fun send(a:Activity,title:String,url:String,body:String,note:Long,revision:String,tags:String) {
            android.app.AlertDialog.Builder(a).setTitle("仅同步这条记录")
                .setItems(arrayOf("云端资料库","加密剪贴板")) { _,option->
                    a.startActivity(Intent(a,CloudActivity::class.java).putExtra("clip",option==1)
                        .putExtra("title",title).putExtra("url",url).putExtra("body",body)
                        .putExtra("note",note).putExtra("revision",revision).putExtra("tags",tags))
                }.show()
        }
    }
    private val clip by lazy { intent.getBooleanExtra("clip",false) }
    private val scope=CoroutineScope(SupervisorJob()+Dispatchers.Main.immediate)
    private lateinit var panel:ComposeView
    private var active=false
    private var needsPairing by mutableStateOf(false)
    private var busy by mutableStateOf(false)
    private var paired by mutableStateOf(false)
    private var auth by mutableStateOf(false)
    private var code by mutableStateOf("")
    private var password by mutableStateOf("")
    private var error by mutableStateOf("")
    private var initialized by mutableStateOf(false)
    private var ready by mutableStateOf(false)
    private var meta=JSONObject()
    private var dek by mutableStateOf<ByteArray?>(null)
    private var rows by mutableStateOf<List<JSONObject>>(emptyList())
    private var draft by mutableStateOf<Draft?>(null)
    private var confirm by mutableStateOf("")
    private var conflict by mutableStateOf(false)
    private var device=""
    private var originLink:DavConnection?=null
    private lateinit var cache:LibraryCache
    private var pending by mutableStateOf<List<JSONObject>>(emptyList())
    private var offline by mutableStateOf(false)
    private var refreshing by mutableStateOf(false)
    private var filterText=""


    private var localId=0L
    private var localRev=""
    private var secretDraft:Deferred<JSONObject>?=null
    private var pendingUri:Uri?=null
    private var session=0
    private var job:Job?=null
    private var clock by mutableLongStateOf(nowSec())
    private var nextExpiry=Long.MAX_VALUE
    private val picker=registerForActivityResult(ActivityResultContracts.GetContent()){ uri->
        pendingUri=uri
        if(active && dek!=null && !busy) runTask { acceptImage() }
    }
    override fun previewRootOnBack()=draft==null
    override fun onCreate(savedInstanceState:Bundle?) {
        super.onCreate(savedInstanceState)
        filterText=intent.getStringExtra("query").orEmpty()
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        window.decorView.importantForContentCapture=android.view.View.IMPORTANT_FOR_CONTENT_CAPTURE_NO_EXCLUDE_DESCENDANTS
        window.decorView.importantForAutofill=android.view.View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS
        panel=ComposeView(this).apply {
            isSaveEnabled=false
            visibility=android.view.View.INVISIBLE
        }
        Ui.window(this,FrameLayout(this).apply{addView(panel)})
        scope.launch {
            while(isActive) {
                delay(1000)
                if(!active)continue
                if(clip && nowSec()>=nextExpiry){
                    clock=nowSec()
                    nextExpiry=rows.map{it.optLong("expires_at")}.filter{it>clock}.minOrNull()?:Long.MAX_VALUE
                }
                if(clip && draft?.row?.expired()==true) { job?.cancel();close(); error="条目已过期" }
            }
        }
        scope.launch {
            while(isActive) {
                delay(60000)
                if(active && paired && !busy && draft==null && !auth && (!clip || dek!=null)) sync()
            }
        }
    }
    // Never serialize Compose inputs, decrypted records or credentials into saved state.
    override fun onSaveInstanceState(outState:Bundle) { super.onSaveInstanceState(outState); outState.clear() }
    override fun onResume(){
        super.onResume()
        active=true
        paired=VpsLink.paired(this)
        panel.setContent {
            val a=rememberMojiAppearance()
            MojiTheme(a.style,a.theme){ Screen() }
        }
        panel.visibility=android.view.View.VISIBLE
        if(paired && !busy && !auth && !needsPairing) {
            if(pendingUri!=null && dek!=null)runTask{acceptImage()} else sync()
        }
    }
    override fun onPause(){
        panel.visibility=android.view.View.INVISIBLE
        panel.disposeComposition()
        active=false
        session++
        job?.cancel()
        busy=false
        code=""
        if(clip) lock()
        refreshing=false
        ready=false
        super.onPause()
    }
    override fun onDestroy(){ scope.cancel(); dek?.fill(0); super.onDestroy() }
    private fun lock(){
        password=""
        val d=draft
        val key=dek
        if(d!=null && key!=null && d.dirty) {
            // Only the encrypted draft survives backgrounding, in process memory.
            val snapshotKey=key.copyOf()
            val state=JSONObject().put("v",2).put("kind","text").put("row",d.row)
                    .put("data",d.value).put("fields",JSONObject(d.fields.toMap()))
                    .put("ttl",d.ttl).put("burn",d.burn).put("id",d.id).put("rev",d.rev)
            secretDraft=scope.async(Dispatchers.Default) {
                try { ClipCipher.seal(snapshotKey,state,local=true) } finally { snapshotKey.fill(0) }
            }
        }
        key?.fill(0)
        dek=null
        close()
    }
    private fun close(){ draft=null; conflict=false; confirm=""; localId=0; localRev="" }
    private fun back(){
        if(busy){ job?.cancel();error="操作已中断，请同步确认云端状态";return }
        when {
            confirm.isNotEmpty()->confirm=""
            draft?.dirty==true || secretDraft!=null->confirm="放弃草稿"
            draft!=null->close()
            else->finish()
        }
    }
    private fun runTask(action:suspend (CloudSync)->Unit) {
        if(busy || !active)return
        busy=true
        error=""
        val epoch=session
        job=scope.launch {
            try {
                val link=withContext(Dispatchers.IO){VpsLink.connection(this@CloudActivity)}
                if(device.isNotEmpty() && device!=link.user) { invalidateAccess(); finish(); return@launch }
                originLink=link
                device=link.user
                action(client(link,clip))
            } catch(e:CancellationException){ throw e }
            catch(e:Exception){
                if(epoch!=session || !active || !isActive)return@launch
                if(e is VpsHttpError && e.status in listOf(401,403))invalidateAccess()
                error=when(e){
                    is VpsConflict->{conflict=draft!=null;if(localId!=0L)links().edit().putString("state$localId","冲突").apply(); "云端已修改或删除。未覆盖，请重新同步或将草稿另存。"}
                    is VpsHttpError->when(e.status){
                        403->{auth=true; "此设备尚未开启同步，或授权码无效"}
                        401->{auth=false;needsPairing=true;"设备凭据失效，请在我的服务器重新配对"}
                        404->"服务器未升级或条目已不存在"
                        else->e.message.orEmpty()
                    }
                    is java.io.IOException->{offline=true;if(!clip && ready)"离线 · 可编辑已缓存内容，稍后重试" else "网络不可用，请稍后重试"}
                    is java.security.GeneralSecurityException->"口令错误或密文校验失败"
                    is IllegalArgumentException->"请检查网址、格式和大小，密文上限 24 MiB"
                    else->"操作未完成，请检查网络或数据格式后重试"
                }
            } finally { if(session==epoch){ busy=false;refreshing=false } }
        }
    }
    private fun client(link:DavConnection,encrypted:Boolean)=CloudSync(VpsLink.client(link),encrypted) {
        // Even a late response after cancellation must invalidate persisted access.
        LibraryDevice.clear(applicationContext,link)
        runOnUiThread {
            if(active && device==link.user){invalidateAccess();auth=true}
        }
    }
    private fun invalidateAccess(){
        if(clip) lock() else if(draft?.dirty!=true)close()
        meta=JSONObject()
        initialized=false
        rows=emptyList()
        pending=emptyList()
        ready=false
        code=""
    }
    private fun sync(grant:String?=null)=runTask { api->
        if(grant!=null) { withContext(Dispatchers.IO){api.authorize(grant)}; auth=false; code="" }
        val link=requireNotNull(originLink)
        val name=if(clip)"clip" else "kb"
        val storage=withContext(Dispatchers.IO){LibraryDevice.open(applicationContext,link)}
        cache=storage
        val cached=withContext(Dispatchers.IO){storage.read(name)}
        if(!clip && !auth && grant==null && cached!=null){
            pending=withContext(Dispatchers.IO){storage.drafts()}
            showIndex(cached)
            if(getSystemService(android.net.ConnectivityManager::class.java)?.activeNetwork==null){
                offline=true
                return@runTask
            }
            refreshing=true
        }
        val cursor=LibraryIndex.cursor(cached)
        val index=withContext(Dispatchers.IO){
            val reply=api.list(cursor)
            ensureActive()
            storage.update(clip,cursor,reply)
        }
        offline=false
        if(!clip)pending=withContext(Dispatchers.IO){
            val drafts=storage.drafts()
            LibraryDevice.states(links(),index,drafts)
            drafts
        }
        showIndex(index)
    }
    private fun showIndex(index:JSONObject){
        val sorted=LibraryIndex.rows(index).sortedWith(
            compareByDescending<JSONObject>{it.optBoolean("pinned")}.thenByDescending{it.optLong("updated_at",it.optLong("created_at"))})
        auth=false
        code=""
        rows=sorted
        nextExpiry=sorted.map{it.optLong("expires_at")}.filter{it>nowSec()}.minOrNull()?:Long.MAX_VALUE
        ready=true
        if(clip){
            initialized=index.optBoolean("initialized")
            val next=index.optJSONObject("meta")?:JSONObject()
            if(dek!=null && next.optString("wrapped_dek_ct")!=meta.optString("wrapped_dek_ct")) lock()
            meta=next
        }
        if(draft==null && (!clip || dek!=null)) incoming()
    }
    private fun unlock()=runTask {
        val pass=password
        password=""
        val info=meta
        val key=withContext(Dispatchers.Default){ ClipCipher.unlock(info,pass) }
        dek=key
        val saved=secretDraft
        if(saved!=null){
            val obj=try { withContext(Dispatchers.Default){ ClipCipher.open(key,saved.await(),local=true) } }
                catch(e:CancellationException){throw e}
                catch(e:Exception){lock();throw e}
            val d=Draft(obj.getJSONObject("row"),obj.getJSONObject("data"))
            if(d.row.expired()){ secretDraft=null;error="草稿对应的条目已过期";return@runTask }
            val fields=obj.getJSONObject("fields")
            for(k in fields.keys()) d.fields[k]=fields.getString(k)
            d.id=obj.getString("id"); d.rev=obj.getString("rev")
            d.ttl=obj.getLong("ttl"); d.burn=obj.getBoolean("burn"); d.dirty=true
            secretDraft=null
            draft=d
        } else if(pendingUri!=null) acceptImage() else incoming()
    }
    private fun newDraft(kind:String):Draft {
        val row=JSONObject().put("id",cloudId(clip)).put("rev","")
        val data=JSONObject().put("kind",kind)
        if(clip)data.put("v",2).put("created_at",nowSec())
        if(kind=="login")data.put("password_history",JSONArray())
        return Draft(row,data)
    }
    private fun incoming(){
        val title=intent.getStringExtra("title")?:return
        val url=intent.getStringExtra("url").orEmpty()
        val body=intent.getStringExtra("body").orEmpty()
        val d=newDraft(if(clip)"text" else if(url.isBlank())"note" else "bookmark")
        d.fields["title"]=title
        if(clip)d.fields["text"]=listOf(url,body).filter{it.isNotBlank()}.joinToString("\n")
        else {
            d.fields["content"]=body; d.fields["url"]=url; d.fields["tags"]=intent.getStringExtra("tags").orEmpty()
            localId=intent.getLongExtra("note",0)
            localRev=intent.getStringExtra("revision").orEmpty()
            if(localId!=0L){
                val parts=links().getString("note$localId",null)?.split(":")
                if(parts?.size==2){d.id=parts[0]; d.rev=parts[1]}
            }
        }
        draft=d
        for(k in listOf("title","body","tags","url","revision","note")) intent.removeExtra(k)
    }
    private fun links()=getSharedPreferences("cloud-links-$device",0)
    private fun linkNote(id:Long,rev:String,row:JSONObject){
        links().edit().remove("state$id").putString("note$id",row.getString("id")+":"+row.getString("rev"))
            .putString(row.getString("id"),"$id:$rev").apply()
    }
    private suspend fun readImage(uri:Uri) {
        val value=withContext(Dispatchers.IO){
            val bytes=requireNotNull(contentResolver.openInputStream(uri)).use { WebDavClient.readLimited(it,17*1024*1024) }
            val opts=BitmapFactory.Options().apply { inJustDecodeBounds=true }
            BitmapFactory.decodeByteArray(bytes,0,bytes.size,opts)
            require(opts.outWidth>0 && opts.outHeight>0)
            JSONObject().put("kind","image").put("v",2).put("data_b64",bytes.encode64())
                .put("name","image").put("mime",opts.outMimeType).put("width",opts.outWidth).put("height",opts.outHeight)
        }
        draft=Draft(JSONObject().put("id",cloudId(true)),value)
    }
    private suspend fun acceptImage(){
        val uri=pendingUri?:return
        pendingUri=null
        readImage(uri)
    }
    private fun paste()=runTask {
        val item=getSystemService(ClipboardManager::class.java).primaryClip?.getItemAt(0)
        if(item?.uri!=null && item.uri.scheme=="content")readImage(item.uri)
        else if(item?.text!=null) draft=newDraft("text").apply {fields["text"]=item.text.toString()}
        else error="剪贴板中没有文本或图片"
    }
    private fun open(row:JSONObject)=runTask { api->
        val key=dek
        val d=withContext(Dispatchers.IO){
            val cached=if(!clip)cache.detail(row) else null
            val detail=cached ?: api.detail(row.getString("id"))
            ensureActive()
            require(!detail.expired())
            if(clip) {
                val data=ClipCipher.open(requireNotNull(key),detail)
                detail.remove("ct_b64")
                Draft(detail,data)
            } else {
                if(cached==null)cache.write("body-"+detail.getString("id"),detail)
                Draft(detail,detail)
            }
        }
        draft=d
    }
    private fun resumeDraft(entry:JSONObject){
        val data=entry.getJSONObject("data")
        val d=Draft(entry,data)
        d.ticket=entry.getString("ticket")
        localId=entry.optLong("local")
        localRev=entry.optString("localRev")
        d.dirty=true
        draft=d
        conflict=LibraryIndex.pendingState(entry,rows.find{it.getString("id")==d.id})=="冲突"
        if(conflict)error="云端已更改或删除，请另存为新条目"
    }
    private suspend fun stage(d:Draft,data:JSONObject){
        val item=JSONObject().put("id",d.id).put("rev",d.rev).put("ticket",d.ticket)
            .put("local",localId).put("localRev",localRev).put("data",data)
        withContext(Dispatchers.IO){cache.write("draft-"+d.ticket,item)}
        if(localId!=0L)links().edit().putString("state$localId",if(conflict)"冲突" else "待同步").apply()
        pending=listOf(item)+pending.filterNot{it.getString("ticket")==d.ticket}
    }
    private suspend fun forget(d:Draft){
        withContext(Dispatchers.IO){cache.remove("draft-"+d.ticket)}
        if(localId!=0L)links().edit().remove("state$localId").apply()
        pending=pending.filterNot{it.getString("ticket")==d.ticket}
    }
    private fun replace(row:JSONObject){
        if(row.optLong("expires_at")>0)nextExpiry=minOf(nextExpiry,row.getLong("expires_at"))
        rows=(listOf(row)+rows.filterNot{it.getString("id")==row.getString("id")})
            .sortedByDescending{it.optBoolean("pinned")}
    }
    private fun pin(row:JSONObject)=runTask { api->
        val next=withContext(Dispatchers.IO){
            api.save(row.getString("id"),row.getString("rev"),JSONObject().put("pinned",!row.optBoolean("pinned")))
        }
        withContext(Dispatchers.IO){cache.changed(clip,next)}
        replace(next)
    }
    private fun save(d:Draft)=runTask { api->
        val key=dek
        val data=d.payload()
        if(!clip)stage(d,data)
        val next=withContext(Dispatchers.IO) {
            require(!d.row.expired())
            val fields=if(clip){
                data.put("updated_at",nowSec())
                if(d.kind=="login" && d.value.optString("password").isNotEmpty() && d.value.optString("password")!=data.optString("password")){
                    val history=JSONArray(d.value.optJSONArray("password_history")?.toString()?:"[]")
                    history.put(JSONObject().put("password",d.value.getString("password")).put("updated_at",d.value.optLong("updated_at")))
                    data.put("password_history",history)
                }
                ClipCipher.seal(requireNotNull(key),data).apply {
                    put("burn_after_read",d.burn)
                    if(d.ttl>=0 || d.rev.isEmpty())put("ttl_secs",d.ttl.coerceAtLeast(0))
                }
            } else JSONObject().apply {
                for(k in listOf("kind","title","content","url","tags","summary"))
                    if(data.has(k) && (k!="summary" || d.value.has(k) || data.optString(k).isNotEmpty()))put(k,data.get(k))
            }
            ensureActive()
            api.save(d.id,d.rev,fields)
        }
        withContext(Dispatchers.IO){cache.changed(clip,next)}
        if(!clip)forget(d)
        if(localId!=0L) linkNote(localId,localRev,next)
        replace(next)
        close()
        error="已保存到云端"
    }
    private fun pull(d:Draft,copy:Boolean)=runTask {
        val mapping=links().getString(d.id,null)?.split(":")?.takeIf{!copy}
        if(mapping!=null && links().getString("note"+mapping.first(),null)?.substringBefore(":")!=d.id){
            confirm="另存本机副本"
            return@runTask
        }
        val id=mapping?.first()?.toLongOrNull()?:0L
        if(d.kind=="bookmark"){
            val saved=withContext(Dispatchers.IO){
                val db=Bookmarks.get(this@CloudActivity)
                val url=requireNotNull(WebAddress.input(d.value.getString("url")))
                val tx=db.writableDatabase
                tx.beginTransaction()
                try {
                    val old=if(id<0)db.find(-id) else null
                    val clash=db.forUrl(url)
                    if((id!=0L && (old==null || old.revision!=mapping?.last())) || (clash!=null && clash.id != -id))null
                    else {
                        db.save(-id,old?.revision.orEmpty(),url,d.value.optString("title"),old?.folder?:"云端资料库",
                            d.value.labels(),d.value.optString("content"))
                        val result=db.forUrl(url)
                        tx.setTransactionSuccessful()
                        result
                    }
                } finally {tx.endTransaction()}
            }
            if(saved==null)error="网址已收藏或本机版本有变化，未覆盖"
            else {linkNote(-saved.id,saved.revision,d.row);error="已同步到本机收藏"}
            return@runTask
        }
        if(id<0){error="关联类型已变更，请另存本机副本";confirm="另存本机副本";return@runTask}
        val saved=withContext(Dispatchers.IO){
            val db=NotesStore.get(this@CloudActivity)
            val token=java.util.UUID.randomUUID().toString()
            val dbFile=db.writableDatabase
            dbFile.beginTransaction()
            try {
                val old=if(id>0) db.find(id) else null
                if(id>0 && (old==null || old.revision!=mapping?.last())) null
                else {
                    db.save(id,old?.revision.orEmpty(),d.value.optString("title"),d.value.optString("content"),
                        old?.folder?:"云端资料库",d.value.labels(),token)
                    val row=if(id>0)db.find(id) else db.created(token)
                    dbFile.setTransactionSuccessful()
                    row
                }
            } finally {dbFile.endTransaction()}
        }
        if(saved==null){error="本机笔记已变更，未覆盖。可以另存一份。";confirm="另存本机副本"}
        else {linkNote(saved.id,saved.revision,d.row);error="已同步到本机知识库"}
    }
    private suspend fun remove(api:CloudSync,d:Draft){
        withContext(Dispatchers.IO){api.delete(d.id,d.rev);cache.changed(clip,d.row,true)}
        rows=rows.filterNot{it.getString("id")==d.id}
        close()
    }
    private fun copy(d:Draft,field:String)=runTask { api->
        if(d.kind!="image" && d.fields[field].isNullOrEmpty()){error="该字段为空";return@runTask}
        val item=if(d.kind=="image"){
            val bytes=withContext(Dispatchers.Default){d.value.getString("data_b64").decode64()}
            val uri=ClipImageProvider.offer(applicationContext,d.value.getString("mime"),bytes)
            ClipData.newUri(contentResolver,"墨记",uri)
        }else ClipData.newPlainText("墨记",d.fields[field].orEmpty())
        item.description.extras=PersistableBundle().apply{putBoolean("android.content.extra.IS_SENSITIVE",true)}
        require(!d.row.expired())
        getSystemService(ClipboardManager::class.java).setPrimaryClip(item)
        if(d.row.optBoolean("burn_after_read")){
            try { remove(api,d); error="已复制并销毁云端条目" }
            catch(e:Exception){if(e is CancellationException || e is VpsHttpError && e.status in listOf(401,403))throw e
                error="已复制，云端销毁未确认。请同步检查后手动删除。"}
        } else error=if(d.kind=="image")"已复制，图片链接两分钟内有效" else "已复制"
    }
    @Composable private fun Action(text:String,enabled:Boolean=true,danger:Boolean=false,click:()->Unit){
        val c=MojiTheme.colors
        TextButton(onClick=click,enabled=enabled && !busy){
            Text(text,color=if(!enabled || busy)c.muted else if(danger)c.danger else c.accent)
        }
    }
    @Composable private fun Field(label:String,value:String,secret:Boolean=false,multi:Boolean=false,edit:(String)->Unit){
        OutlinedTextField(value,edit,Modifier.fillMaxWidth(),enabled=!busy,label={Text(label)},
            singleLine=!multi,minLines=if(multi)4 else 1,maxLines=if(multi)12 else 1,
            visualTransformation=if(secret)PasswordVisualTransformation() else VisualTransformation.None,
            keyboardOptions=KeyboardOptions(autoCorrectEnabled=false,keyboardType=if(secret)KeyboardType.Password else KeyboardType.Text),
            shape=androidx.compose.foundation.shape.RoundedCornerShape(MojiTheme.corner(14)))
    }
    @Composable private fun Screen(){
        BackHandler { back() }
        val c=MojiTheme.colors
        val d=draft
        Column(Modifier.fillMaxSize().background(c.background).padding(horizontal=DesignTokens.HORIZONTAL_MARGIN_DP.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
            SectionHeader(if(clip)"加密剪贴板" else if(d==null)"知识库" else "云端资料", { back() }) {
                if(clip && dek!=null)Action("锁定"){lock()}
                if(paired && !auth && d==null)Action("同步"){sync()}
            }
            if(!clip && d==null)KnowledgeRules.locations(true){
                if(intent.hasExtra("query"))finish() else startActivity(Intent(this@CloudActivity,KnowledgeActivity::class.java).putExtra("fromCloud",filterText))
            }
            if(busy)LinearProgressIndicator(Modifier.fillMaxWidth(),color=c.accent)
            if(ready && !clip && (offline || refreshing)){
                Row(verticalAlignment=Alignment.CenterVertically){
                    Text(if(refreshing)"正在检查云端更新" else "离线 · 本机加密缓存",Modifier.weight(1f),color=c.muted,fontSize=13.sp)
                    if(refreshing)TextButton(onClick={job?.cancel();offline=true}){Text("先用缓存")}
                }
            }
            if(error.isNotEmpty())Text(error,color=c.muted,fontSize=14.sp)
            when {
                !paired || needsPairing->{
                    Text("请先配对我的服务器",color=c.foreground)
                    Action("去配对"){needsPairing=false;startActivity(Intent(this@CloudActivity,BackupActivity::class.java).putExtra("startAction","server"))}
                }
                auth->{
                    Text("在工作台设备页（/home/mobile）点本设备旁的「开启同步」，再回这里重试。",color=c.foreground)
                    Action("已开启，重试"){sync()}
                    Text("也可在设备页获取新的一次性配对码，无需重新绑定。",color=c.muted)
                    Field("32 位授权码",code,true){code=it.trim()}
                    Action("授权同步",code.length==32){sync(code)}
                }
                !ready->if(!busy)Action("重试"){sync()}
                clip && !initialized->Text("此服务器尚未初始化剪贴板，请先在工作台创建。",color=c.foreground)
                clip && dek==null->{
                    Text("使用原口令在本机解密，离开应用后自动锁定。",color=c.muted)
                    Field("剪贴板口令",password,true){password=it}
                    Action("解锁",password.isNotEmpty()){unlock()}
                }
                d!=null->key(d){Editor(d)}
                else->Library()
            }
        }
        if(confirm.isNotEmpty() && (ready || confirm=="放弃草稿"))AlertDialog(onDismissRequest={confirm=""},title={Text(confirm+"？")},
            text={Text(when(confirm){
                "删除云端条目"->"网页和其他设备同步后也会移除。本机知识库副本保留。"
                "同步到本机"->"将标题、正文和标签写入知识库。已关联且未修改的笔记将更新。"
                "另存本机副本"->"保留原笔记，新建一份笔记并关联云端。"
                else->"尚未保存的内容将丢失。"
            })},confirmButton={TextButton(onClick={
                val choice=confirm; confirm=""
                when(choice){
                    "放弃草稿"->{secretDraft=null;close()}
                    "删除本机草稿"->if(d!=null)runTask {forget(d);close()}
                    "删除云端条目"->if(d!=null)runTask { remove(it,d) }
                    else->if(d!=null)pull(d,choice=="另存本机副本")
                }
            }){Text("确认")}},dismissButton={TextButton(onClick={confirm=""}){Text("取消")}})
    }
    @Composable private fun Library(){
        val c=MojiTheme.colors
        var query by remember{mutableStateOf(filterText)}
        var topic by remember{mutableStateOf("")}
        val topics=remember(rows){rows.map{it.optString("topic")}.filter{it.isNotBlank()}.distinct().sorted()}
        if(!clip){
            Field("标题、已读正文、标签或网址",query){query=it;filterText=it}
            if(topics.isNotEmpty())androidx.compose.foundation.lazy.LazyRow{
                items(listOf("")+topics){t->Action((if(t==topic)"✓ " else "")+t.ifBlank{"全部专题"}){topic=t}}
            }
        }
        Row(Modifier.horizontalScroll(rememberScrollState())){
            if(clip){
                Action("＋ 文本"){draft=newDraft("text")}
                Action("登录"){draft=newDraft("login")}
                Action("图片"){picker.launch("image/*")}
                Action("粘贴"){paste()}
            } else {
                Action("＋ 笔记"){draft=newDraft("note")}
                Action("＋ 网页"){draft=newDraft("bookmark")}
            }
        }
        var bodyHits by remember{mutableStateOf(emptySet<String>())}
        LaunchedEffect(rows,query){
            bodyHits=emptySet()
            if(!clip && query.isNotBlank()){
                val term=query
                val snapshot=rows
                delay(320)
                bodyHits=withContext(Dispatchers.IO){
                    val matches=hashSetOf<String>()
                    for(row in snapshot){
                        ensureActive()
                        val hit=runCatching{cache.detail(row)?.optString("content")?.contains(term,true)==true}.getOrDefault(false)
                        if(hit)matches.add(row.getString("id"))
                    }
                    matches
                }
            }
        }
        val filtered=remember(rows,query,topic,bodyHits){rows.filter { (topic.isEmpty() || topic==it.optString("topic")) &&
            (query.isBlank() || it.getString("id") in bodyHits || listOf("title","url","topic","summary").any { k->it.optString(k).contains(query,true) } || it.labels().contains(query,true))}}
        val byId=remember(rows){rows.associateBy{it.getString("id")}}
        val draftRows=remember(pending,query,topic){
            pending.filter { entry->
                val data=entry.getJSONObject("data")
                (topic.isEmpty() || data.optString("topic")==topic) && (query.isBlank() ||
                    listOf("title","url","content","summary","topic","tags").any{data.optString(it).contains(query,true)})
            }
        }
        val second=if(clip)clock else 0L
        val visible=remember(filtered,second){if(clip)filtered.filterNot{it.expired()} else filtered}
        if(visible.isEmpty() && draftRows.isEmpty())Text("暂无条目",color=c.muted)
        LazyColumn(verticalArrangement=Arrangement.spacedBy(8.dp),contentPadding=PaddingValues(bottom=24.dp)){
            items(draftRows,key={"draft-"+it.getString("ticket")}){item->
                val data=item.getJSONObject("data")
                val state=LibraryIndex.pendingState(item,byId[item.getString("id")])
                Column(Modifier.fillMaxWidth().background(c.surface,MaterialTheme.shapes.large)
                    .clickable(enabled=!busy){resumeDraft(item)}.padding(16.dp)){
                    Text(data.optString("title").ifBlank{"未命名草稿"},color=c.foreground,maxLines=2)
                    Text("$state · 本机加密草稿",color=if(state=="冲突")c.danger else c.accent,fontSize=13.sp)
                }
            }
            items(visible,key={it.getString("id")}){row->
                Row(Modifier.fillMaxWidth().background(c.surface,androidx.compose.foundation.shape.RoundedCornerShape(MojiTheme.corner(18))).clickable(enabled=!busy){open(row)}.padding(14.dp),
                    verticalAlignment=Alignment.CenterVertically){
                    Column(Modifier.weight(1f)){
                        Text(if(clip)"加密条目 · "+date(row.optLong("created_at")) else row.optString("title").ifBlank{"未命名"},
                            color=c.foreground,maxLines=2,overflow=TextOverflow.Ellipsis,fontWeight=MojiTheme.titleWeight)
                        val expiry=row.optLong("expires_at")
                        val sub=if(clip)(if(expiry>0)date(expiry)+" 到期" else "永久")+
                            (if(row.optBoolean("burn_after_read"))" · 复制后销毁" else "")+" · "+row.optLong("size_bytes")+" B"
                        else listOf(row.optString("topic"),row.optString("url").ifBlank{"笔记"},row.labels(),date(row.optLong("updated_at"))).filter{it.isNotBlank()}.joinToString(" · ")
                        if(!clip){
                            val info=reminderInfo(row)
                            if(info.isNotEmpty())Text(info,color=c.accent,fontSize=13.sp)
                        }
                        Text(sub,color=c.muted,fontSize=13.sp,maxLines=2,overflow=TextOverflow.Ellipsis)
                    }
                    Action(if(row.optBoolean("pinned"))"取消置顶" else "置顶"){pin(row)}
                }
            }
        }
    }
    @Composable private fun Editor(d:Draft){
        val c=MojiTheme.colors
        Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom=32.dp),verticalArrangement=Arrangement.spacedBy(10.dp)){
            if(d.kind=="image" || (!offline && d.row.optBoolean("has_image"))){
                var photo by remember{mutableStateOf<androidx.compose.ui.graphics.ImageBitmap?>(null)}
                LaunchedEffect(d){
                    photo=withContext(Dispatchers.IO){
                        runCatching {
                            val bytes=if(clip)d.value.getString("data_b64").decode64() else {
                                val link=VpsLink.connection(this@CloudActivity)
                                require(link.user==device)
                                client(link,false).image(d.id)
                            }
                            val opts=BitmapFactory.Options().apply {inJustDecodeBounds=true}
                            BitmapFactory.decodeByteArray(bytes,0,bytes.size,opts)
                            opts.inJustDecodeBounds=false
                            opts.inSampleSize=1
                            while(maxOf(opts.outHeight,opts.outWidth)/opts.inSampleSize>1536)opts.inSampleSize*=2
                            requireNotNull(BitmapFactory.decodeByteArray(bytes,0,bytes.size,opts)).asImageBitmap()
                        }.getOrNull()
                    }
                }
                photo?.let{Image(it,"图片",Modifier.fillMaxWidth().heightIn(max=320.dp))}
                    ?:Text("图片尚未载入",color=c.muted)
            }
            if(clip && d.row.optBoolean("burn_after_read"))Text("复制任一字段后将销毁整个云端条目",color=c.danger)
            val names=when(d.kind){
                "image"->mapOf("title" to "标题")
                "login"->mapOf("title" to "名称","url" to "网址","username" to "账号","password" to "密码","notes" to "备注")
                "text"->mapOf("title" to "标题","text" to "文本")
                else->mapOf("title" to "标题","url" to "网址","content" to "正文","summary" to "摘要","tags" to "标签，用逗号分隔")
            }
            for((k,label) in names){
                if(k=="url" && d.kind=="note" && d.value.optString("url").isEmpty())continue
                Field(label,d.fields[k].orEmpty(),k=="password",k in listOf("text","content","notes","summary")){
                    d.fields[k]=it; d.dirty=true
                }
            }
            if(clip){
                if(d.kind=="login"){
                    var show by remember{mutableStateOf(false)}
                    Action(if(show)"隐藏密码" else "查看密码"){show=!show}
                    if(show)Text(d.fields["password"].orEmpty(),color=c.foreground)
                }
                if(d.rev.isNotEmpty()){
                    Row(Modifier.horizontalScroll(rememberScrollState())){
                        when(d.kind){
                            "image"->Action("复制图片",!d.dirty){copy(d,"")}
                            "login"->{
                                Action("复制账号",!d.dirty){copy(d,"username")}
                                Action("复制密码",!d.dirty){copy(d,"password")}
                            }
                            else->Action("复制文本",!d.dirty){copy(d,"text")}
                        }
                    }
                }
                Row(verticalAlignment=Alignment.CenterVertically){
                    Text("复制后销毁",Modifier.weight(1f),color=c.foreground)
                    Switch(d.burn,{d.burn=it;d.dirty=true},enabled=!busy)
                }
                Text("有效期",color=c.muted)
                Row(Modifier.horizontalScroll(rememberScrollState())){
                    for((ttl,name) in mapOf(-1L to "保持原样",0L to "永久",3600L to "1 小时",86400L to "1 天",604800L to "7 天")){
                        if(ttl<0 && d.rev.isEmpty())continue
                        Action((if(d.ttl==ttl || d.rev.isEmpty() && d.ttl<0 && ttl==0L)"✓ " else "")+name){d.ttl=ttl;d.dirty=true}
                    }
                }
            } else {
                for(k in listOf("topic","watch_note","image_text"))d.value.optString(k).takeIf{it.isNotBlank()}?.let{Text(it,color=c.muted)}
                if(!d.dirty)Action("同步到本机知识库"){confirm="同步到本机"}
                if(d.kind=="bookmark" && !d.dirty)Action("打开原文"){WebOpener.open(this@CloudActivity,d.fields["url"].orEmpty())}
            }
            if(!clip){
                val info=reminderInfo(d.value)
                if(info.isNotEmpty())Text(info,color=c.accent)
                if(d.dirty)Action("仅暂存到本机"){runTask{stage(d,d.payload());close();error="草稿已加密保存，点开后可继续同步"}}
                if(pending.any{it.getString("ticket")==d.ticket})Action("删除本机草稿",danger=true){confirm="删除本机草稿"}
            }
            Button(onClick={save(d)},enabled=!busy && d.dirty && !conflict,modifier=Modifier.fillMaxWidth()){
                Text(if(!clip && pending.any{it.getString("ticket")==d.ticket})"重试同步" else if(d.rev.isBlank())"保存到云端" else "更新云端")
            }
            if(conflict || d.rev.isNotBlank() && d.dirty)Action("另存为新条目"){
                d.id=cloudId(clip);d.rev="";d.dirty=true;conflict=false;error=""
                localId=0
                save(d)
            }
            if(d.rev.isNotEmpty())Action("删除云端条目",!d.dirty,true){confirm="删除云端条目"}
        }
    }
}
