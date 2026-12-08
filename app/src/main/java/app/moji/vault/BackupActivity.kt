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
    private var paired by mutableStateOf("")
    private var pushStatus by mutableStateOf("")
    private var sending by mutableStateOf(false)
    private var outgoing by mutableStateOf<File?>(null)
    private var pendingName by mutableStateOf<String?>(null)
    private var local by mutableStateOf<List<File>>(emptyList())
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
        tab=savedInstanceState?.getInt("tab",0)?:0
        val view=ComposeView(this).apply {
            isSaveFromParentEnabled=false
            setContent { val a=rememberMojiAppearance();MojiTheme(a.style,a.theme) { Screen() } }
        }
        Ui.window(this,FrameLayout(this).apply { addView(view) })
    }
    override fun onResume(){super.onResume();refresh()}
    override fun onSaveInstanceState(out:Bundle){super.onSaveInstanceState(out);out.putString("export",exportName);out.putBoolean("rss",selectingRss);out.putInt("tab",tab)}
    override fun onDestroy(){super.onDestroy();io.shutdown();if(isFinishing)importFile?.delete()}
    private fun refresh() {
        io.execute {
            val files=LocalVersions.list(this)
            val retention=LocalVersions.enabled(this)
            val rollbacks=PersonalArchive.rollbacks(this)
            val result=runCatching { if(VpsLink.paired(this)) VpsLink.connection(this) else null }
            val webdav=runCatching { DavConnection.read(this) }.getOrNull()
            val webdavFolder=webdav?.let { runCatching { WebDavClient.destinationUrl(it.url) }.getOrDefault(it.url) }.orEmpty()
            val link=result.getOrNull();val p=link?.let { VpsLink.prefs(this,it) }
            val pending=p?.getString("outgoing",null)
            val saved=pending?.let { name -> files.find { it.name==name } }
            val status=p?.getString("status",null).orEmpty()
            val on=p?.getBoolean("send",false)==true
            runOnUiThread { if(!isDestroyed){local=files;keepTen=retention;undo=rollbacks;paired=link?.url.orEmpty();sending=on;pushStatus=status;outgoing=saved;pendingName=pending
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
                else -> e.localizedMessage?.take(180) ?: "操作未完成，请检查备份文件和设备空间"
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
        prompt(if(rss)"暂存 RSS 到 VPS" else "恢复本机数据",
            if(rss)"解密并上传选中的 RSS 数据库，切换生效由服务器管理员确认。" else restoreHint()+" 旧版 .mvault 只合并密码库账号和历史，不生成恢复前版本；其口令可能是当时的主密码。",true,!rss) { pass,master ->
            val file=File.createTempFile("moji-import-",".tmp",cacheDir);importFile=file
            try {
                requireNotNull(contentResolver.openInputStream(uri)).use { input->file.outputStream().use { copyBounded(input,it,if(rss)BackupCipher.RSS_WIRE_LIMIT else BackupCipher.APP_LIMIT) } }
                if(rss){remoteClient().stageRss(file,pass);"RSS 文件已暂存，等待管理员确认"}
                else if(isLegacyVault(file)) {
                    require(file.length()<=VaultStore.MAX_BYTES) { "旧版密码库文件过大" }
                    val encrypted=file.readBytes()
                    val count=try { VaultStore.restoreLegacy(this,encrypted,pass,master) } finally { encrypted.fill(0) }
                    if(count==0)"旧版密码库已是最新" else "已合并旧版密码库的 $count 个密码版本"
                }
                else{PersonalArchive.restore(this,file,pass,master);VpsLink.kick(this);"已恢复，并保留了恢复前版本"}
            } finally {file.delete();importFile=null}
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
    private fun make(dest:Int) = prompt("创建加密备份","备份口令与本机主密码分别设置。请妥善保管备份口令，丢失后无法恢复这份备份。",true,true,true){pass,master->
        val file=VpsLink.saveVersion(this,false){PersonalArchive.export(this,it,pass,master)}
        val result=try { when(dest){1->{davClient(false).uploadFile(file);"已保存本机版本并备份至 WebDAV"}
            2->{VpsLink.upload(this,file);"已保存本机版本并上传 VPS"}
            else->"本机版本已保存，可在下方导出文件"} }
        catch(e:Exception){
            runCatching { LocalVersions.trimIfEnabled(this) }
            val reason=when(e) {
                is java.net.UnknownHostException,is java.net.ConnectException,is java.net.SocketTimeoutException -> "请检查网络后重试"
                else -> e.localizedMessage?.take(100) ?: "请检查连接后重试"
            }
            throw IOException("本机版本已保存，但上传未完成：$reason",e)
        }
        result+trimStatus()
    }
    private fun trimStatus():String = try { LocalVersions.trimIfEnabled(this);"" }
        catch(_:Exception) { "；旧版本清理未完成，可稍后重试" }
    private fun restoreLocal(file:File,rollback:Boolean=false)=prompt(if(rollback)"回退到恢复前" else "恢复此版本",
        if(rollback)"恢复操作前的本机数据，包括密码库当时的访问方式和主密码。本机会先保存当前版本。" else restoreHint(),!rollback,true){pass,master->
        PersonalArchive.restore(this,file,pass,master,rollback); VpsLink.kick(this);"恢复完成"
    }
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
        val scroll=key(tab){rememberScrollState()}
        Column(Modifier.fillMaxSize().background(c.background).verticalScroll(scroll).padding(horizontal=20.dp,vertical=16.dp),verticalArrangement=Arrangement.spacedBy(10.dp)) {
            TextButton(onClick={finish()},contentPadding=PaddingValues(0.dp)) { Text("‹  返回",color=c.accent,fontSize=15.sp) }
            Text("备份与恢复",color=c.foreground,fontSize=28.sp,fontWeight=FontWeight.Bold)
            Text("管理本机版本、网盘与个人服务器",color=c.muted,fontSize=14.sp)
            Row(Modifier.fillMaxWidth().padding(top=8.dp).clip(RoundedCornerShape(MojiTheme.corner(12))).background(c.raised).padding(3.dp)) {
                listOf("数据备份","个人 VPS","RSS").forEachIndexed { i,label->
                    Box(Modifier.weight(1f).heightIn(min=44.dp).clip(RoundedCornerShape(MojiTheme.corner(10)))
                        .background(if(tab==i)c.surface else androidx.compose.ui.graphics.Color.Transparent)
                        .clickable(enabled=!busy){if(tab!=i){tab=i;dav=emptyList();message=""}},contentAlignment=Alignment.Center) {
                        Text(label,color=if(tab==i)c.foreground else c.muted,fontSize=14.sp,fontWeight=if(tab==i)FontWeight.SemiBold else FontWeight.Normal)
                    }
                }
            }
            if(busy) LinearProgressIndicator(Modifier.fillMaxWidth(),color=c.accent)
            if(message.isNotBlank()) Text(message,color=c.foreground,fontSize=14.sp)
            when(tab) {
                0 -> {
                    Group("创建加密备份") {
                        Caption("手动创建当前数据的完整快照，不会自动同步。包含订阅与钱包、缴费历史、网页收藏、文字笔记、时间记录和密码库。")
                        Caption("不包含通知及其规则、小票、照片、网页登录状态、连接凭据和应用设置。")
                        Action("保存本机版本"){make(0)};Action("备份到 WebDAV"){make(1)}
                        if(paired.isNotEmpty())Action("备份到 VPS"){make(2)}
                    }
                    Group("恢复数据") { Caption("应用备份会整体替换已包含的数据；旧版 .mvault 密码库文件会合并账号和历史。")
                        Caption("旧版网盘备份请先下载到手机，再从文件导入。")
                        Action("从文件恢复"){chooseFile(false)} }
                    Group("WebDAV 网盘"){
                        Caption("手动上传加密快照；连接成功只表示目录可读取，上传时才验证写入权限。")
                        if(davEndpoint.isNotEmpty())Caption(davEndpoint)
                        Action(if(davEndpoint.isEmpty())"连接 WebDAV" else "连接设置"){editDav=true}
                        if(davEndpoint.isNotEmpty())Action("查看网盘数据备份"){listDav(false)}
                        History(dav) { name -> Action(WebDavClient.displayTime(name)+" · 恢复") {
                            prompt("恢复网盘版本",restoreHint(),true,true){pass,master->
                                val file=File.createTempFile("moji-dav-",".tmp",cacheDir)
                                try{davClient(false).downloadFile(name,file);PersonalArchive.restore(this@BackupActivity,file,pass,master);VpsLink.kick(this@BackupActivity);"恢复完成"}finally{file.delete()}
                            }
                        } }
                    }
                    Retention()
                    LocalHistory(false)
                    if(undo.isNotEmpty())Group("恢复前版本"){History(undo){ f->Action(time(f.lastModified())+" · 回退"){restoreLocal(f,true)} }}
                }
                1 -> Server()
                2 -> {
                    Group("RSS 数据库") {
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
        dialog?.let { value -> key(value) { PromptDialog(value) } }
        if(editDav)DavDialog()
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
    @Composable private fun Server(){
        if(paired.isEmpty())Group("配对设备"){
            var origin by remember { mutableStateOf("") };val code=remember { TextFieldState() }
            Field("HTTPS 源站",origin,{origin=it});SecureIme { SecretField(code,"工作台一次性配对码") }
            Action("配对"){val o=origin;val k=code.text.toString();erase(code);run("正在配对…"){VpsLink.bind(this@BackupActivity,o,k);"此设备已配对"}}
        } else {
            Group("已配对"){Caption(paired);Caption("加密备份需要手动上传；订阅提醒单独同步。")
                Action("上传新的加密备份"){make(2)}
                outgoing?.let { f->Action("重试上次上传"){run("上传中…"){VpsLink.upload(this@BackupActivity,f);"已上传"+trimStatus()}} }
                if(pendingName!=null && outgoing==null)Caption("待重试的本机文件已找不到。请查看 VPS 历史版本；恢复云端版本会取消待重试状态。")
                Action("查看 VPS 历史版本"){listRemote()}
                History(remote){ row-> Action(time(row.created*1000)+" · "+row.id.take(8)+" · 恢复"){
                    val detail=restoreHint() + if(pendingName!=null) " 恢复后将取消待重试的上传，本机文件不会因此删除。" else ""
                    prompt("恢复 VPS 版本",detail,true,true){pass,master->
                        val f=File.createTempFile("moji-vps-",".tmp",cacheDir)
                        try{VpsLink.restoreRemote(this@BackupActivity,row,f,pass,master);"已恢复选中的云端版本"}finally{f.delete()}
                    }
                }}
            }
            Group("订阅到期提醒"){
                Caption("通过 VPS 与 Google 推送，在到期日当地时间 09:00 提醒。最多同步最近 256 期，仅发送事件编号和时间。此功能使用服务器单一提醒渠道。")
                if(pushStatus.isNotBlank())Caption(pushStatus)
                Action("设置 Google 推送"){startActivity(Intent(this@BackupActivity,RemotePushActivity::class.java))}
                Action(if(sending)"关闭订阅提醒" else "启用订阅提醒"){run("保存中…"){VpsLink.configure(this@BackupActivity,!sending);"已保存，联网后同步"}}
                Action("立即同步提醒"){run("同步中…"){VpsLink.synchronize(this@BackupActivity);"同步检查完成"}}
            }
            Action("解除配对"){prompt("解除配对","清除这台手机的配对凭据。已上传的备份由服务器保留。",false){_,_->
                VpsLink.unbind(this@BackupActivity);runOnUiThread { remote=emptyList() };"已解除配对"
            }}
            Action("旧服务器已不可用"){prompt("仅移除本机配对","用于服务器损坏或迁移。旧服务器尚能运行时，需要在其工作台撤销设备提醒。",false){_,_->
                VpsLink.unbind(this@BackupActivity,true);runOnUiThread { remote=emptyList() };"本机配对已移除"
            }}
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
                    if(!rss)SmallAction("恢复"){restoreLocal(file)}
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
    @Composable private fun PromptDialog(p:Prompt){
        val password=remember {TextFieldState()};val repeated=remember {TextFieldState()};val master=remember {TextFieldState()}
        var mismatch by remember { mutableStateOf(false) }
        DisposableEffect(p){onDispose{erase(password);erase(repeated);erase(master)}}
        AlertDialog(onDismissRequest={dialog=null},containerColor=MojiTheme.colors.surface,title={Text(p.title,color=MojiTheme.colors.foreground)},
            text={SecureIme { Column(Modifier.verticalScroll(rememberScrollState())) {
                Caption(p.detail)
                if(p.secret)SecretField(password,"备份口令（至少 8 个字符）")
                if(p.confirmSecret)SecretField(repeated,"再次输入备份口令")
                if(mismatch)Text("两次输入的备份口令不同",Modifier.padding(top=8.dp),color=MojiTheme.colors.danger,fontSize=13.sp)
                if(p.vault)SecretField(master,"本机密码库主密码")
            } }},
            confirmButton={TextButton(enabled=(!p.secret || password.text.length in 8..1024) &&
                (!p.confirmSecret || repeated.text.length in 8..1024) && (!p.vault || master.text.isNotEmpty()),
                onClick={
                    val a=copyChars(password);val check=copyChars(repeated)
                    val same=!p.confirmSecret || java.util.Arrays.equals(a,check)
                    check.fill('\u0000')
                    if(!same){a.fill('\u0000');mismatch=true}
                    else {val b=copyChars(master);dialog=null;p.act(a,b)}
                }){Text("确认",color=MojiTheme.colors.accent)}},
            dismissButton={TextButton(onClick={dialog=null}){Text("取消",color=MojiTheme.colors.muted)}})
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
