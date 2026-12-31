package app.moji.vault

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.FrameLayout
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.BasicSecureTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.File
import java.io.IOException
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.concurrent.Executors

internal class BackupActivity : MojiActivity() {
    private val io=Executors.newSingleThreadExecutor()
    private var busy by mutableStateOf(false)
    private var message by mutableStateOf("")
    private var tab by mutableStateOf(0)
    private var reportData by mutableStateOf<ServerReport?>(null)
    private var cloudDraftCount by mutableIntStateOf(0)
    private var sampled by mutableLongStateOf(0L)
    private var reportError by mutableStateOf("")
    private var pairedId by mutableStateOf("")
    private var lastDelivery by mutableStateOf("")
    private var pendingTransfers by mutableStateOf<List<Triple<File,Int,String>>>(emptyList())
    private var paired by mutableStateOf("")
    private var pushStatus by mutableStateOf("")
    private var sending by mutableStateOf(false)
    private var outgoing by mutableStateOf<File?>(null)
    private var pendingName by mutableStateOf<String?>(null)
    private var local by mutableStateOf<List<File>>(emptyList())
    private var scheduleStatus by mutableStateOf("")
    private var keepTen by mutableStateOf(false)
    private var undo by mutableStateOf<List<File>>(emptyList())
    private var remote by mutableStateOf<List<SnapshotVersion>>(emptyList())
    private var dav by mutableStateOf<List<String>>(emptyList())
    private var davEndpoint by mutableStateOf("")
    private var davUser by mutableStateOf("")
    private var editDav by mutableStateOf(false)
    private var dialog by mutableStateOf<Prompt?>(null)
    private var selectingRss=false
    private var exportName:String?=null
    private var importFile:File?=null
    private data class Prompt(val title:String,val detail:String,val secret:Boolean,val vault:Boolean,val confirmSecret:Boolean,val act:(CharArray,CharArray)->Unit)
    private val saveDoc=registerForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        val name=exportName; exportName=null
        if(uri!=null && name!=null) run("正在导出") {
            val file=File(VpsLink.personalDir(this),name)
            require(file.parentFile==VpsLink.personalDir(this) && file.isFile)
            file.inputStream().use { input -> requireNotNull(contentResolver.openOutputStream(uri,"wt")).use { copyBounded(input,it,BackupCipher.RSS_WIRE_LIMIT) } }
            "加密文件已导出"
        }
    }
    private val openDoc=registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if(uri!=null) importDocument(uri,selectingRss)
    }
    override fun onCreate(savedInstanceState:Bundle?) {
        super.onCreate(savedInstanceState)
        SecurityWindow.apply(this,window)
        exportName=savedInstanceState?.getString("export"); selectingRss=savedInstanceState?.getBoolean("rss")?:false
        tab=savedInstanceState?.getInt("tab",0)?:when(intent.getStringExtra("startAction")){"server"->1;"rss"->2;else->0}
        val view=ComposeView(this).apply {
            isSaveFromParentEnabled=false
            setContent { val a=rememberMojiAppearance();MojiTheme(a.style,a.theme) { Screen() } }
        }
        Ui.window(this,FrameLayout(this).apply { addView(view) })
    }
    override fun onResume(){super.onResume();refresh()}
    override fun onSaveInstanceState(out:Bundle){super.onSaveInstanceState(out);out.putString("export",exportName);out.putBoolean("rss",selectingRss);out.putInt("tab",tab)}
    override fun onDestroy(){super.onDestroy();io.shutdown();if(!busy)importFile?.delete()}
    private fun refresh() {
        io.execute {
            val plan=ArchiveSchedule.prefs(this)
            val last=plan.getLong("run",0)
            val currentPlan=if(plan.contains("cipher"))"每 "+plan.getInt("days",1)+" 天 · "+listOf("本机","本机 + WebDAV","本机 + VPS","本机 + 双远端")[plan.getInt("dest",0)]+
                (if(last>0)" · "+time(last) else "")+" · "+plan.getString("status","") else ""
            val files=LocalVersions.list(this)
            val retention=LocalVersions.enabled(this)
            val rollbacks=PersonalArchive.rollbacks(this)
            val result=runCatching { if(VpsLink.paired(this)) VpsLink.connection(this) else null }
            val webdav=runCatching { DavConnection.read(this) }.getOrNull()
            val webdavFolder=webdav?.let { runCatching { WebDavClient.destinationUrl(it.url) }.getOrDefault(it.url) }.orEmpty()
            val link=result.getOrNull();val p=link?.let { VpsLink.prefs(this,it) }
            val draftCount=link?.let{LibraryDevice.pendingCount(this,it)}?:0
            val pending=p?.getString("outgoing",null)
            val saved=pending?.let { name -> files.find { it.name==name } }
            val delivery=getSharedPreferences(ArchiveDelivery.PROFILE,0)
            val previous=delivery.getLong("at",0)
            val summary=if(previous>0)time(previous)+"\n"+delivery.getString("last","") else ""
            val waiting=files.flatMap { f -> listOf(1,2).mapNotNull { d->
                val reason=delivery.getString(f.name+"."+d,null) ?: if(d==2 && f.name==pending)"等待确认" else null
                reason?.let{Triple(f,d,it)}
            }}
            val status=p?.getString("status",null).orEmpty()
            val on=p?.getBoolean("send",false)==true
            runOnUiThread { if(!isDestroyed){
                if(pairedId!=link?.user.orEmpty()){reportData=null;sampled=0;reportError="";remote=emptyList();pairedId=link?.user.orEmpty()}
                cloudDraftCount=draftCount
                lastDelivery=summary;pendingTransfers=waiting
                scheduleStatus=currentPlan;local=files;keepTen=retention;undo=rollbacks;paired=link?.url.orEmpty();sending=on;pushStatus=status;outgoing=saved;pendingName=pending
                davEndpoint=webdavFolder;davUser=webdav?.user.orEmpty()
                if(result.isFailure)message="无法读取设备配对凭据" } }
        }
    }
    private fun run(progress:String,work:()->String) {
        if(busy)return
        busy=true;message=progress
        io.execute {
            val result=try { work() } catch(e:Exception) { when(e) {
                is java.net.UnknownHostException,is java.net.ConnectException,is java.net.SocketTimeoutException -> "连接未完成，请检查网络后重试"
                is javax.net.ssl.SSLException -> "服务器的 HTTPS 证书验证失败"
                is android.database.SQLException -> "备份数据未通过数据库校验，或设备空间不足"
                is org.json.JSONException -> "服务器回执格式无效"
                is java.net.URISyntaxException -> "地址格式无效，请检查 HTTPS 源站或网盘目录"
                is java.io.EOFException -> "备份文件不完整"
                is IllegalArgumentException -> e.message?.takeIf { it.any { ch -> ch.code in 0x4e00..0x9fff } } ?: "备份格式或字段无效"
                is VpsHttpError -> ArchiveDelivery.failure(e)
                else -> e.message?.takeIf{it.any { ch -> ch.code in 0x4e00..0x9fff } && !it.contains("://") && !it.contains("Bearer") }?.take(150) ?: "操作未完成，请检查口令、连接或设备空间"
            } }
            runOnUiThread { if(!isDestroyed){busy=false;message=result;refresh()
                if(PersonalArchive.hasPending(this)){InterruptedRestoreActivity.checkStartup(this);InterruptedRestoreActivity.guard(this)}
            } }
        }
    }
    private fun prompt(title:String,detail:String,secret:Boolean=true,vault:Boolean=false,confirmSecret:Boolean=false,work:(CharArray,CharArray)->String) {
        dialog=Prompt(title,detail,secret,vault && VaultStore.exists(this) && !VaultStore.isAuto(this),confirmSecret) { pass,master ->
            run(title+"…"){try { work(pass,master) } finally { pass.fill('\u0000');master.fill('\u0000') }}
        }
    }
    private fun exportFile(file:File) {exportName=file.name;saveDoc.launch("墨记-"+file.name)}
    private fun chooseFile(rss:Boolean){selectingRss=rss;openDoc.launch(arrayOf("*/*"))}
    private fun importDocument(uri:Uri,rss:Boolean) {
        if(!rss) {
            preview("所选文件",temporary=true) { f ->
                requireNotNull(contentResolver.openInputStream(uri)).use { input ->
                    f.outputStream().use { copyBounded(input,it,BackupCipher.APP_LIMIT) }
                }
            }
            return
        }
        prompt("暂存 RSS 到 VPS","解密并上传选中的 RSS 数据库，切换生效由服务器管理员确认。"){pass,_->
            val file=File.createTempFile("moji-import-",".tmp",cacheDir)
            try {
                requireNotNull(contentResolver.openInputStream(uri)).use { input->file.outputStream().use { copyBounded(input,it,BackupCipher.RSS_WIRE_LIMIT) } }
                remoteClient().stageRss(file,pass)
                "RSS 文件已暂存，等待管理员确认"
            } finally {file.delete()}
        }
    }

    private fun preview(title:String, original:File?=null, rollback:Boolean=false,
                        remoteRow:SnapshotVersion?=null, temporary:Boolean=false,
                        fetch:(File)->Unit={}) {
        prompt("预览 · $title",if(rollback)"只校验本机保护版本，不更改数据。" else "先解密校验并统计内容。确认前不会覆盖任何数据。",!rollback){pass,_->
            val file=original ?: File.createTempFile("preview-",".tmp",cacheDir)
            try {
                val identity=if(remoteRow!=null)VpsLink.connection(this).user else null
                fetch(file)
                val hash=VpsClient.fileHash(file)
                val legacy=!rollback && isLegacyVault(file)
                val summary=if(legacy) {
                    require(file.length()<=VaultStore.MAX_BYTES)
                    val bytes=file.readBytes()
                    try { "旧版密码库 · "+VaultStore.previewLegacy(bytes,pass)+" 个账号\n只合并账号与密码历史，不替换其他数据，不生成回退版本。" }
                    finally { bytes.fill(0) }
                } else {
                    val risk=when {
                        rollback -> "恢复到当时的本机数据和密码库访问方式。当前版本将留存。"
                        else -> restoreHint()
                    }
                    PersonalArchive.preview(this,file,pass,rollback)+"\n\n"+risk
                }
                runOnUiThread {
                    if(isDestroyed || isFinishing){if(temporary)file.delete();return@runOnUiThread}
                    if(temporary)importFile=file
                    prompt("确认恢复 · $title",summary+if(rollback)"" else "\n请再次输入备份口令以确认。",!rollback,true){key,master->
                        try {
                            VpsLink.withArchiveLock {
                                check(file.isFile && VpsClient.fileHash(file)==hash){"文件已变化，请重新预览"}
                                if(legacy){
                                    val bytes=file.readBytes()
                                    try { "已合并 "+VaultStore.restoreLegacy(this,bytes,key,master)+" 个密码版本" }
                                    finally { bytes.fill(0) }
                                } else {
                                    val link=remoteRow?.let { VpsLink.connection(this).also { check(it.user==identity) } }
                                    PersonalArchive.restore(this,file,key,master,rollback)
                                    if(link!=null && remoteRow!=null){
                                        val p=VpsLink.prefs(this,link)
                                        if(!p.contains("outgoing"))p.edit().putString("base",remoteRow.id).commit()
                                    }
                                    VpsLink.kick(this)
                                    "恢复完成，已保留恢复前版本"
                                }
                            }
                        } finally { if(temporary){file.delete();importFile=null} }
                    }
                }
                "校验通过，等待确认"
            } catch(e:Exception){ if(temporary)file.delete();throw e }
        }
    }
    private fun isLegacyVault(file:File):Boolean {
        if(file.length()<8)return false
        val marker=ByteArray(8)
        file.inputStream().use { java.io.DataInputStream(it).readFully(marker) }
        return marker.contentEquals("MOJIVLT1".toByteArray(Charsets.US_ASCII)) || marker.contentEquals("MOJIAUT1".toByteArray(Charsets.US_ASCII))
    }
    private fun restoreHint():String = "将用所选版本整体替换订阅、笔记、网页和时间记录，不会合并。备份内有密码库时也会替换账号和历史密码。恢复前版本仅保留在本机。" +
        if(!VaultStore.exists(this)) " 本机尚无密码库时，恢复出的密码库默认直接打开，可在设置中开启主密码。" else ""
    private fun remoteClient() = VpsLink.client(VpsLink.connection(this))
    private fun davClient(rss:Boolean):WebDavClient {
        val d=DavConnection.read(this)?:throw IOException("请先设置 HTTPS WebDAV 目录")
        return WebDavClient(d.url,d.user,d.secret,if(rss)BackupCipher.RSS_WIRE_LIMIT else BackupCipher.APP_LIMIT,if(rss)"mojirss" else "mojibak")
    }
    private fun make(mask:Int,keep:Boolean) {
        prompt("立即备份","生成一份加密快照，校验后发送到所选位置。请另行保管口令。上传未完成时保留本机文件。",true,true,true){pass,master->
            val summary=ArchiveDelivery.create(this,mask,keep,pass,master)
            if(summary.contains("409"))runCatching { showConflict() }
            summary
        }
    }
    private fun restoreLocal(file:File,rollback:Boolean=false) =
        preview(if(rollback)"恢复前版本" else "本机版本",file,rollback)

    private fun showConflict() {
        VpsLink.withArchiveLock {
            val link=VpsLink.connection(this)
            val p=VpsLink.prefs(this,link)
            val name=p.getString("outgoing",null) ?: return@withArchiveLock
            val file=LocalVersions.list(this).firstOrNull { it.name==name } ?: return@withArchiveLock
            val hash=VpsClient.fileHash(file)
            val head=VpsLink.client(link).snapshots().firstOrNull() ?: return@withArchiveLock
            val same=head.id==hash
            runOnUiThread {
                if(!isDestroyed && !isFinishing)prompt(if(same)"确认已存在的快照" else "远端已有更新 · 409",
                    "最新版本  "+time(head.created*1000)+"\n"+head.id+"\n本机  "+time(file.lastModified())+
                    if(same)"\n内容一致。确认后将核实远端并标记已上传。" else
                        "\n是否以此版本为父版本追加本机文件？不会覆盖或合并已有快照。再次冲突需要重新确认。",false){_,_->
                    retryWork(file,2,head.id,link.user,hash)
                }
            }
        }
    }
    private fun retryWork(file:File,dest:Int,parent:String?=null,device:String?=null,hash:String?=null):String =
        VpsLink.withArchiveLock {
            check(file in LocalVersions.list(this))
            val result=try {
                if(parent==null)ArchiveDelivery.send(this,file,dest)
                else {
                    val link=VpsLink.connection(this)
                    val p=VpsLink.prefs(this,link)
                    val api=VpsLink.client(link)
                    check(link.user==device && p.getString("outgoing",null)==file.name && VpsClient.fileHash(file)==hash)
                    if(parent==hash){
                        if(api.snapshots().firstOrNull()?.id!=parent)throw VpsConflict(null)
                        check(p.edit().putString("base",parent).remove("outgoing").commit())
                    } else VpsDeviceState(p,api).appendConfirmed(file,parent)
                }
                "成功"
            }catch(e:Exception){
                if(e is VpsConflict)runCatching { showConflict() }
                ArchiveDelivery.failure(e)
            }
            ArchiveDelivery.record(this,file,dest,result)
            val summary=ArchiveDelivery.label(dest)+" 重试 · "+result+"\n原文件 "+time(file.lastModified())
            getSharedPreferences(ArchiveDelivery.PROFILE,0).edit().putLong("at",System.currentTimeMillis()).putString("last",summary).apply()
            summary
        }

    private fun retry(file:File,dest:Int) {
        val target=if(dest==1)davEndpoint else paired
        if(target.isBlank()){message="请先连接目标位置";return}
        prompt("重试 "+ArchiveDelivery.label(dest),"将原加密文件发送到当前连接的 $target，不会重新生成快照。",false){_,_-> retryWork(file,dest) }
    }

    private fun statusRefresh()=run("正在读取服务器状态…") {
        val link=VpsLink.connection(this)
        val report=try { VpsLink.client(link).status() } catch(e:Exception) {
            val error=when(e){
                is VpsHttpError->when(e.status){
                    401,403->"配对凭据失效，请重新配对（HTTP ${e.status}）"
                    404->"服务器尚未提供状态接口（HTTP 404）"
                    else->ArchiveDelivery.failure(e)
                }
                is javax.net.ssl.SSLException->"证书验证失败"
                is org.json.JSONException,is IllegalArgumentException->"服务器状态格式不兼容"
                else->"离线或服务器暂不可用"
            }
            runOnUiThread { reportError=error;reportData=null }
            return@run error
        }
        runOnUiThread { reportError="";reportData=report;sampled=report["sampled_at"]?:0L }
        report.freshness(Instant.now().epochSecond)
    }
    private fun trimStatus():String = try { LocalVersions.trimIfEnabled(this);"" }
        catch(_:Exception) { "；旧版本清理未完成，可稍后重试" }
    private fun listRemote()=run("读取 VPS 版本…") {
        val rows=remoteClient().snapshots(); runOnUiThread{remote=rows}
        if(rows.isEmpty())"服务器还没有备份" else "找到 "+rows.size+" 个版本"
    }
    private fun listDav(rss:Boolean)=run("读取网盘版本…"){
        val rows=davClient(rss).list();runOnUiThread{dav=rows}
        if(rows.isEmpty())"网盘还没有此类备份" else "找到 "+rows.size+" 个网盘版本"
    }
    @Composable private fun Screen() {
        val c=MojiTheme.colors
        Column(Modifier.fillMaxSize().background(c.background)) {
            BackupPages(Modifier.weight(1f))
            BackupStatus()
        }
        dialog?.let { value -> key(value) { PromptDialog(value) } }
        if(editDav)DavDialog()
    }

    @Composable private fun BackupStatus() {
        val c=MojiTheme.colors
        if (message.isNotBlank()) {
            Column(Modifier.fillMaxWidth().background(c.surface)) {
                if (busy) LinearProgressIndicator(Modifier.fillMaxWidth(), color=c.accent)
                Row(Modifier.fillMaxWidth().padding(start=20.dp,end=8.dp), verticalAlignment=Alignment.CenterVertically) {
                    Text(message, Modifier.weight(1f).heightIn(max=144.dp).verticalScroll(key(message) { rememberScrollState() })
                        .padding(vertical=14.dp).semantics { liveRegion=LiveRegionMode.Polite },
                        color=c.foreground,fontSize=14.sp)
                    if (!busy) TextButton(onClick={ message="" }) { Text("关闭",color=c.accent) }
                }
            }
        }
    }

    @Composable private fun BackupPages(modifier: Modifier) {
        val c=MojiTheme.colors
        val scroll=key(tab){rememberScrollState()}
        Column(modifier.verticalScroll(scroll).padding(horizontal=DesignTokens.HORIZONTAL_MARGIN_DP.dp,vertical=6.dp),verticalArrangement=Arrangement.spacedBy(10.dp)) {
            SectionHeader(listOf("备份中心","我的服务器","RSS 维护")[tab], { finish() })
            Segments(arrayOf("备份","服务器","RSS 维护"), tab, java.util.function.IntConsumer {
                tab=it; dav=emptyList(); message=""
            }, enabled = !busy)
            when(tab) {
                0 -> {
                    Group("最近状态") {
                        Caption(lastDelivery.ifEmpty { local.firstOrNull{it.extension=="mojibak"}?.let{"本机版本 · "+time(it.lastModified())} ?: "尚无备份记录" })
                        if(scheduleStatus.isNotEmpty())Caption("自动 · $scheduleStatus")
                        PendingTransfers()
                    }
                    Group("立即备份") {
                        var keep by remember{mutableStateOf(true)}
                        var web by remember{mutableStateOf(false)}
                        var vps by remember{mutableStateOf(false)}
                        Toggle("保留本机版本",keep){keep=it}
                        Toggle("WebDAV",web){if(it && davEndpoint.isEmpty())editDav=true else web=it}
                        Toggle("VPS",vps){if(it && paired.isEmpty()){tab=1;dav=emptyList()} else vps=it}
                        Button(onClick={make((if(web)1 else 0)+(if(vps)2 else 0),keep)},
                            modifier=Modifier.fillMaxWidth().heightIn(min=48.dp),enabled=!busy && (keep||web||vps)) {
                            Text("创建加密备份")
                        }
                    }
                    Group("查看与恢复") {
                        Caption("先校验内容与数量，确认后才写入。旧版 .mvault 仅合并密码库。")
                        Action("从文件预览"){chooseFile(false)}
                        if(paired.isNotEmpty())RemoteVersions()
                        if(davEndpoint.isNotEmpty()) Action("查看 WebDAV 版本"){listDav(false)}
                        History(dav) { name -> Action(WebDavClient.displayTime(name)+" · 预览") {
                            preview("WebDAV",temporary=true){file->davClient(false).downloadFile(name,file)}
                        } }
                    }
                    LocalHistory(false)
                    if(undo.isNotEmpty())Group("恢复前版本"){History(undo){f->Action(time(f.lastModified())+" · 预览回退"){restoreLocal(f,true)}}}
                    SchedulePanel()
                    Retention()
                    Group("位置与范围"){
                        Caption("包含订阅、钱包、缴费历史、网页收藏、文字笔记、时间记录和密码库。")
                        Caption("不包含通知与规则、小票、照片、网页登录状态、连接凭据、应用设置及本机 RSS 缓存。")
                        Caption("云端资料库和加密剪贴板属于服务器灾备范围，不随手机快照恢复。RSS 数据库需单独维护。")
                        Caption(davEndpoint.ifEmpty{"WebDAV 未连接"})
                        Action("WebDAV 连接设置"){editDav=true}
                        Action("我的服务器"){tab=1;dav=emptyList()}
                    }
                }
                1 -> Server()
                2 -> {
                    Group("RSS 数据库") {
                        Caption("仅维护服务器 RSS 数据库，不同步本机阅读进度，也不能代替整机灾备。")
                        Caption("从 VPS 下载 RSS 数据库，校验后加密保存。上传时会解密并通过 HTTPS 发给 VPS；服务器先暂存，需管理员确认后才切换。")
                        if(paired.isEmpty())Action("配对 VPS"){tab=1} else {
                            Action("下载加密 RSS 版本"){prompt("备份 RSS","为本机保存的 RSS 文件设置口令；请妥善保管。",confirmSecret=true){pass,_->
                                VpsLink.saveVersion(this@BackupActivity,true){remoteClient().fetchRss(it,pass)};"RSS 备份已校验并保存"+trimStatus()
                            }}
                            Action("从文件暂存到 VPS"){chooseFile(true)}
                        }
                        Action("查看网盘 RSS 版本"){listDav(true)}
                        History(dav){name-> Action(WebDavClient.displayTime(name)+" · 下载"){
                            prompt("下载网盘 RSS 备份","输入口令，校验后保存到本机。"){pass,_->
                                VpsLink.saveVersion(this@BackupActivity,true){ f->
                                    davClient(true).downloadFile(name,f);BackupCipher.read(f,BackupCipher.RSS,pass){copyBounded(it,DiscardOutput,BackupCipher.RSS_LIMIT)}
                                };"网盘 RSS 版本已加密保存"+trimStatus()
                            }
                        } }
                    }
                    Retention()
                    LocalHistory(true)
                }
            }
            Spacer(Modifier.height(32.dp))
        }
    }
    @Composable private fun DavDialog(){
        var url by remember{mutableStateOf(davEndpoint)};var user by remember{mutableStateOf(davUser)}
        val secret=remember{TextFieldState()};DisposableEffect(secret){onDispose{erase(secret)}}
        AlertDialog(onDismissRequest={editDav=false},containerColor=MojiTheme.colors.surface,
            title={Text("HTTPS WebDAV",color=MojiTheme.colors.foreground)},
            text={Column {Caption("填写网盘目录和应用密码；目录不存在时会尝试创建。坚果云根地址会使用 MojiVault 文件夹。")
                Field("目录地址",url,{url=it});Field("用户名",user,{user=it},KeyboardType.Text)
                SecureIme { SecretField(secret,if(davUser==user && WebDavClient.sameOrigin(davEndpoint,url))"留空沿用当前密码" else "网盘应用密码") }
                if(davEndpoint.isNotEmpty())Action("断开网盘"){editDav=false;prompt("断开 WebDAV","清除本机网盘凭据，已上传的版本将保留。",false){_,_->
                    DavConnection.clear(this@BackupActivity);runOnUiThread { dav=emptyList() };"已断开网盘"
                }}
            }},
            confirmButton={TextButton(onClick={
                val supplied=secret.text.toString();val endpoint=url.trim();val account=user.trim();editDav=false
                run("正在验证网盘…"){
                    val old=DavConnection.read(this@BackupActivity)
                    val password=if(supplied.isEmpty() && old!=null && old.user==account && WebDavClient.sameOrigin(old.url,endpoint))old.secret else supplied
                    val client=WebDavClient(endpoint,account,password,BackupCipher.APP_LIMIT,"mojibak")
                    client.prepareFolder();client.list()
                    DavConnection(WebDavClient.destinationUrl(endpoint),account,password).persist(this@BackupActivity)
                    runOnUiThread { dav=emptyList() };"网盘连接已保存，上传时验证写入权限"
                }
            }){Text("验证并保存")}},dismissButton={TextButton(onClick={editDav=false}){Text("取消")}})
    }
    @Composable private fun SchedulePanel(){
        val p=ArchiveSchedule.prefs(this)
        var expanded by remember{mutableStateOf(false)}
        var days by remember{mutableIntStateOf(p.getInt("days",7))}
        var dest by remember{mutableIntStateOf(p.getInt("dest",0))}
        var charging by remember{mutableStateOf(p.getBoolean("charging",true))}
        var wifi by remember{mutableStateOf(p.getBoolean("unmetered",true))}
        Group("自动备份"){
            Caption(scheduleStatus.ifEmpty{"未开启 · 可按天、周或每 30 天备份"})
            Action(if(expanded)"收起设置" else "设置计划"){expanded=!expanded}
            if(expanded){
                Row{listOf(1,7,30).forEach{n->SmallAction((if(n==days)"✓ " else "")+"每 ${n} 天"){days=n}}}
                Row(Modifier.horizontalScroll(rememberScrollState())){listOf("本机","WebDAV","VPS","双远端").forEachIndexed{i,name->
                    SmallAction((if(dest==i)"✓ " else "")+name){dest=i}
                }}
                Action((if(charging)"✓ " else "")+"仅充电时"){charging=!charging}
                if(dest!=0)Action((if(wifi)"✓ " else "")+"仅不限流量网络"){wifi=!wifi}
                Caption("每次均保留本机副本，双远端同时选择 WebDAV 和 VPS。系统择时执行。只处理应用快照，RSS 另行备份。启用密码库主密码时需要手动备份。")
                Action("保存并启用"){prompt("设置定时备份","备份口令将由 Android Keystore 加密保存在此设备。换机恢复仍需自行保管此口令。",true,false,true){pass,_->
                    ArchiveSchedule.configure(this@BackupActivity,days,dest,charging,wifi,pass)
                    "定时备份已开启"
                }}
            }
            if(scheduleStatus.isNotEmpty()){
                Action("立即执行已保存的计划"){run("正在备份…"){
                    ArchiveSchedule.execute(this@BackupActivity)
                    p.getString("status","").orEmpty()
                }}
                Action("停用并清除已存口令"){run("正在停用…"){ArchiveSchedule.disable(this@BackupActivity);"计划已停用"}}
            }
        }
    }

    @Composable private fun Toggle(label:String,checked:Boolean,change:(Boolean)->Unit){
        Row(Modifier.fillMaxWidth().heightIn(min=48.dp),verticalAlignment=Alignment.CenterVertically){
            Text(label,Modifier.weight(1f),color=MojiTheme.colors.foreground)
            Switch(checked,change,enabled=!busy)
        }
    }
    @Composable private fun RemoteVersions(){
        Action("查看 VPS 版本"){listRemote()}
        History(remote){row->Action(time(row.created*1000)+" · "+row.id.take(8)+" · 预览"){
            preview("VPS "+row.id.take(8),remoteRow=row,temporary=true){file->remoteClient().download(row,file)}
        }}
    }
    @Composable private fun PendingTransfers(){
        History(pendingTransfers){ (file,dest,reason)->
            Caption(time(file.lastModified())+" · "+ArchiveDelivery.label(dest)+" · "+reason)
            Action("重试 "+ArchiveDelivery.label(dest)){retry(file,dest)}
        }
        if(pendingName!=null && outgoing==null)Action("清除已丢失文件的上传标记"){
            prompt("确认文件已丢失","仅清除本机重试标记，不修改服务器快照。",false){_,_->
                VpsLink.withArchiveLock {
                    val p=VpsLink.prefs(this,VpsLink.connection(this))
                    check(p.getString("outgoing",null)==pendingName && LocalVersions.list(this).none{it.name==pendingName})
                    check(p.edit().remove("outgoing").commit())
                }
                "已清除重试标记"
            }
        }
    }
    @Composable private fun Overview(){
        val manager=remember{getSystemService(android.net.ConnectivityManager::class.java)}
        fun connected()=runCatching{manager.activeNetwork!=null}.getOrDefault(false)
        var online by remember{mutableStateOf(connected())}
        var now by remember(reportData){mutableLongStateOf(Instant.now().epochSecond)}
        LaunchedEffect(reportData){while(true){
            online=connected()
            if(!online && reportData!=null){reportData=null;reportError="网络已断开，请联网后刷新"}
            now=Instant.now().epochSecond
            kotlinx.coroutines.delay(5000)
        }}
        val r=reportData.takeIf{online}
        Group("运行状态"){
            Caption(paired)
            Action("刷新状态"){statusRefresh()}
            if(r==null){
                Caption(if(!online)"当前离线" else reportError.ifEmpty{"尚未读取，请手动刷新"})
                if(sampled>0)Caption("上次采集 · "+time(sampled*1000))
            }
            else {

                fun date(key:String)=r[key]?.let{time(it*1000)}?:"未知"
                fun count(key:String)=r[key]?.toString()?:"未知"
                fun bytes(key:String)=ServerReport.bytes(r[key])
                Caption(r.freshness(now)+" · 采集于 "+date("sampled_at"))
                Caption("CPU "+(r.cpu?.let{"$it%"}?:"未知")+" · 出口 "+(r.exit?:"未知"))
                Caption("内存  "+r.usage("memory"))
                Caption("磁盘  "+r.usage("disk"))
                Caption("下行 "+bytes("rx_bps")+"/s   上行 "+bytes("tx_bps")+"/s")
                Caption("运行 "+(r["uptime_seconds"]?.let{"${it/86400} 天 ${it/3600%24} 小时 ${it/60%60} 分钟"}?:"未知"))
                HorizontalDivider(Modifier.padding(vertical=12.dp),color=MojiTheme.colors.line)
                Caption("整机灾备 · 最近任务 "+r.state("backup_ok","成功","失败"))
                Caption("上次成功 "+date("backup_at"))
                Caption("手机快照 "+count("snapshot_count")+" / "+count("snapshot_limit_count")+" 份")
                Caption(bytes("snapshot_bytes")+" / "+bytes("snapshot_limit_bytes")+" · 单份上限 "+bytes("snapshot_max_bytes"))
                Caption("最新手机快照 "+date("latest_snapshot_at"))
                Caption("推送 "+r.state("push_registered","已注册","未注册")+" · 提醒 "+count("reminder_count"))
            }
        }
        if (paired.isNotEmpty()) Group("独立服务") { ServiceLinks(this@BackupActivity,paired) }
        Group("云端工作台"){
            Caption("首次使用可在设备页点「开启同步」，或输入一次性配对码。剪贴板在本机解密。")
            Action("资料库 · "+(r?.get("kb_count")?.toString()?:"未知")){CloudActivity.launch(this@BackupActivity,false)}
            Action("加密剪贴板 · 未过期 "+(r?.get("clip_count")?.toString()?:"未知")){CloudActivity.launch(this@BackupActivity,true)}
            Action("RSS 数据库备份与暂存"){tab=2;dav=emptyList()}
        }
        if(r!=null && r.freshness(now)=="已连接")Group("服务 · 采样时状态"){
            mapOf("rss" to "RSS","reminders" to "提醒","backup_timer" to "灾备计划","proxy" to "代理","cpa" to "CPA","memos" to "Memos","vaultwarden" to "Vaultwarden").forEach{(key,name)->
                Row(Modifier.fillMaxWidth().padding(vertical=6.dp)){
                    Text(name,Modifier.weight(1f),color=MojiTheme.colors.foreground)
                    Caption(r.state(key))
                }
            }
        }
    }
    @Composable private fun Server(){
        val configured=com.google.firebase.FirebaseApp.getApps(this).isNotEmpty()
        if(!configured)Group("Google 推送不可用"){
            Caption("此安装包未配置 Firebase，无法注册 FCM 或接收服务器推送。本地提醒与备份仍可使用。")
        }
        if(paired.isEmpty())Group("配对设备"){
            Caption("配对后可查看状态、进入云端资料库和加密剪贴板。迁移请填写新源站并使用新配对码。")
            Action("可选 · 打开 work.sleepyqing.cv 配对页"){WebOpener.open(this@BackupActivity,"https://work.sleepyqing.cv/home/mobile")}
            Action("设置 Google 推送"){startActivity(Intent(this@BackupActivity,RemotePushActivity::class.java))}
            var origin by remember { mutableStateOf("") };val code=remember { TextFieldState() }
            Field("HTTPS 源站",origin,{origin=it});SecureIme { SecretField(code,"工作台一次性配对码") }
            Action("配对"){val o=origin;val k=code.text.toString();erase(code);run("正在配对…"){VpsLink.bind(this@BackupActivity,o,k);"此设备已配对"}}
        } else {
            Overview()
            Group("手机快照"){
                Action("前往备份中心"){tab=0;dav=emptyList()}
                PendingTransfers()
                RemoteVersions()
            }
            Group("订阅到期提醒"){
                Caption("通过 VPS 与 Google 推送。默认到期日 09:00，可在每笔订阅的详情页调整。最多同步 256 期，仅发送事件编号和时间。")
                if(pushStatus.isNotBlank())Caption(pushStatus)
                Action("设置 Google 推送"){startActivity(Intent(this@BackupActivity,RemotePushActivity::class.java))}
                if(configured || sending)Action(if(sending)"关闭订阅提醒" else "启用订阅提醒"){run("保存中…"){VpsLink.configure(this@BackupActivity,!sending);"已保存，联网后同步"}}
                Action("立即同步提醒"){run("同步中…"){VpsLink.synchronize(this@BackupActivity);"同步检查完成"}}
            }
            val warning=if(cloudDraftCount>0)"当前有 ${cloudDraftCount} 份未同步草稿。取消后可回到云端资料库处理。确认后无法找回。\n" else ""
            Group("迁移服务器"){
                if(cloudDraftCount>0)Action("处理未同步草稿 · $cloudDraftCount"){CloudActivity.launch(this@BackupActivity,false)}
                Caption("先导出加密快照和 RSS 备份。解除旧配对后再绑定新源站，重新设置自动备份。旧凭据不会发送给新服务器。")
            Action("解除配对"){prompt("解除配对",warning+"将清除配对凭据、云端缓存和未同步草稿，请先处理待同步内容。本机知识库及服务器备份保留。",false){_,_->
                VpsLink.unbind(this@BackupActivity);runOnUiThread { remote=emptyList() };"已解除配对"
            }}
            Action("旧服务器已不可用"){prompt("仅移除本机配对",warning+"将清除本机云端缓存和未同步草稿，请先处理待同步内容。旧服务器尚能运行时，需要在其工作台撤销设备提醒。",false){_,_->
                VpsLink.unbind(this@BackupActivity,true);runOnUiThread { remote=emptyList() };"本机配对已移除"
            }}
        }
    }
    }
    @Composable private fun LocalHistory(rss:Boolean) {
        val files=local.filter { (it.extension=="mojirss")==rss }
        Group(if(rss)"本机 RSS 版本" else "本机版本"){
            Caption("只保存在此设备。卸载应用会删除这些版本，请导出文件或备份到其他位置。")
            if(files.isEmpty())Caption("还没有本机版本")
            History(files){file->
                Spacer(Modifier.fillMaxWidth().padding(top=8.dp).height(1.dp).background(MojiTheme.colors.line))
                Text(time(file.lastModified()),Modifier.padding(top=10.dp),color=MojiTheme.colors.foreground,fontSize=15.sp,fontWeight=FontWeight.Medium)
                Caption(android.text.format.Formatter.formatShortFileSize(this@BackupActivity,file.length())+
                    if(file.name==outgoing?.name)" · 等待上传重试" else "")
                Row(Modifier.horizontalScroll(rememberScrollState()),verticalAlignment=Alignment.CenterVertically) {
                    SmallAction("导出"){exportFile(file)}
                    if(!rss){
                        SmallAction("校验"){prompt("验证备份","解密并检查快照结构，不覆盖当前数据。"){pass,_->
                            PersonalArchive.verify(this@BackupActivity,file,pass);"口令与快照结构校验通过"
                        }}
                        SmallAction("预览恢复"){restoreLocal(file)}
                        if(paired.isNotEmpty())SmallAction("传到 VPS"){retry(file,2)}
                        if(davEndpoint.isNotEmpty())SmallAction("传到网盘"){retry(file,1)}
                    }
                    else {SmallAction("存到网盘"){run("上传中…"){davClient(true).uploadFile(file);"已备份至 WebDAV"}}
                        if(paired.isNotEmpty())SmallAction("暂存到 VPS"){prompt("暂存 RSS","将数据库发送至配对服务器，等待管理员确认。"){pass,_->
                            remoteClient().stageRss(file,pass);"已暂存，等待管理员确认"
                        }}
                    }
                    SmallAction("删除",danger=true,enabled=file.name!=outgoing?.name){
                        prompt("删除本机版本？","只删除这份本机加密文件，不影响网盘或 VPS。",false){_,_->
                            LocalVersions.delete(this@BackupActivity,file.name);"本机版本已删除"
                        }
                    }
                }
        }}
    }
    @Composable private fun Retention() {
        Group("本机版本管理") {
            Row(Modifier.fillMaxWidth().padding(top=4.dp),verticalAlignment=Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("自动保留最近 10 份",color=MojiTheme.colors.foreground,fontSize=15.sp,fontWeight=FontWeight.Medium)
                    Caption("数据备份和 RSS 各保留 10 份；恢复前版本与待上传版本不受影响。")
                }
                Switch(checked=keepTen,enabled=!busy,onCheckedChange={ enabled ->
                    if(enabled)prompt("开启自动清理？","将清理本机较早版本，数据备份和 RSS 各保留最近 10 份。网盘、VPS 和恢复前版本不受影响。",false){_,_->
                        LocalVersions.setEnabled(this@BackupActivity,true)
                        val count=LocalVersions.trim(this@BackupActivity)
                        if(count==0)"已开启自动清理" else "已开启自动清理，删除 $count 个旧版本"
                    } else run("保存设置…"){LocalVersions.setEnabled(this@BackupActivity,false);"已关闭自动清理"}
                })
            }
        }
    }
    @Composable private fun <T> History(items:List<T>,row:@Composable (T)->Unit){
        var limit by remember(items){mutableIntStateOf(10)}
        items.take(limit).forEach { row(it) }
        if(items.size>limit)Action("更多版本"){limit+=20}
    }
    @Composable private fun Group(title:String,body:@Composable ColumnScope.()->Unit){
        Column(Modifier.fillMaxWidth().padding(top=7.dp)) {
            Text(title,Modifier.padding(start=2.dp,bottom=7.dp),color=MojiTheme.colors.foreground,fontWeight=FontWeight.SemiBold,fontSize=16.sp)
            Column(Modifier.fillMaxWidth().background(MojiTheme.colors.surface,RoundedCornerShape(MojiTheme.corner(18))).padding(horizontal=16.dp,vertical=12.dp),content=body)
        }
    }
    @Composable private fun Action(label:String,click:()->Unit){
        Row(Modifier.fillMaxWidth().heightIn(min=48.dp).clickable(enabled=!busy,onClick=click),verticalAlignment=Alignment.CenterVertically) {
            Text(label,Modifier.weight(1f),color=MojiTheme.colors.foreground,fontSize=15.sp,fontWeight=FontWeight.Medium)
            Text("›",color=MojiTheme.colors.muted,fontSize=22.sp)
        }
    }
    @Composable private fun SmallAction(label:String,danger:Boolean=false,enabled:Boolean=true,click:()->Unit){
        TextButton(enabled=!busy && enabled,onClick=click,contentPadding=PaddingValues(horizontal=9.dp,vertical=0.dp)) {
            Text(label,color=if(!enabled)MojiTheme.colors.muted else if(danger)MojiTheme.colors.danger else MojiTheme.colors.accent,fontSize=14.sp)
        }
    }
    @Composable private fun Caption(label:String){Text(label,color=MojiTheme.colors.muted,fontSize=14.sp,lineHeight=20.sp)}
    @Composable private fun Field(label:String,value:String,change:(String)->Unit,type:KeyboardType=KeyboardType.Uri){
        val c=MojiTheme.colors
        OutlinedTextField(value,change,singleLine=true,modifier=Modifier.fillMaxWidth().padding(top=4.dp),label={Text(label)},
            keyboardOptions=KeyboardOptions(keyboardType=type,autoCorrectEnabled=false),
            colors=OutlinedTextFieldDefaults.colors(focusedTextColor=c.foreground,unfocusedTextColor=c.foreground,focusedLabelColor=c.accent,unfocusedLabelColor=c.muted,cursorColor=c.accent))
    }
    private fun cancelPrompt(){dialog=null;importFile?.delete();importFile=null}
    @Composable private fun PromptDialog(p:Prompt){
        val password=remember {TextFieldState()};val repeated=remember {TextFieldState()};val master=remember {TextFieldState()}
        var mismatch by remember { mutableStateOf(false) }
        DisposableEffect(p){onDispose{erase(password);erase(repeated);erase(master)}}
        AlertDialog(onDismissRequest={cancelPrompt()},containerColor=MojiTheme.colors.surface,title={Text(p.title,color=MojiTheme.colors.foreground)},
            text={SecureIme { Column(Modifier.verticalScroll(rememberScrollState())) {
                Caption(p.detail)
                if(p.secret)SecretField(password,"备份口令（至少 8 个字符）")
                if(p.confirmSecret)SecretField(repeated,"再次输入备份口令")
                if(mismatch)Text("两次输入的备份口令不同",Modifier.padding(top=8.dp),color=MojiTheme.colors.danger,fontSize=13.sp)
                if(p.vault)SecretField(master,"本机密码库主密码")
            } }},
            confirmButton={TextButton(enabled=!busy && (!p.secret || password.text.length in 8..1024) &&
                (!p.confirmSecret || repeated.text.length in 8..1024) && (!p.vault || master.text.isNotEmpty()),
                onClick={
                    val a=copyChars(password);val check=copyChars(repeated)
                    val same=!p.confirmSecret || java.util.Arrays.equals(a,check)
                    check.fill('\u0000')
                    if(!same){a.fill('\u0000');mismatch=true}
                    else {val b=copyChars(master);dialog=null;p.act(a,b)}
                }){Text("确认",color=MojiTheme.colors.accent)}},
            dismissButton={TextButton(onClick={cancelPrompt()}){Text("取消",color=MojiTheme.colors.muted)}})
    }
    private fun time(millis:Long)=DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss").withZone(ZoneId.systemDefault()).format(Instant.ofEpochMilli(millis))
    private fun copyChars(s:TextFieldState)=CharArray(s.text.length){s.text[it]}
    private fun erase(s:TextFieldState){s.edit { replace(0,length,"") }}
    @Composable private fun SecretField(state:TextFieldState,hint:String){
        val c=MojiTheme.colors
        Text(hint,color=c.muted,fontSize=13.sp,modifier=Modifier.padding(top=8.dp))
        BasicSecureTextField(state,Modifier.fillMaxWidth().heightIn(min=48.dp)
            .background(c.raised,androidx.compose.foundation.shape.RoundedCornerShape(MojiTheme.corner(12))).padding(12.dp),
            textStyle=androidx.compose.ui.text.TextStyle(color=c.foreground,fontSize=16.sp),
            cursorBrush=androidx.compose.ui.graphics.SolidColor(c.accent))
    }
    private object DiscardOutput:java.io.OutputStream(){override fun write(b:Int){};override fun write(b:ByteArray,off:Int,len:Int){}}
}
