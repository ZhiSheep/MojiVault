package app.moji.vault

import android.Manifest
import android.app.NotificationManager
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale
import java.util.function.IntConsumer

/** This screen shares the notification security setting. No notification payload is exported. */
internal class SelectiveRemindersActivity : MojiActivity() {
    var permissionRevision by mutableIntStateOf(0)
        private set
    private val requestPost = registerForActivityResult(ActivityResultContracts.RequestPermission()) { permissionRevision++ }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        SecurityWindow.apply(this, window)
        val root=ComposeView(this).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setContent { val a=rememberMojiAppearance(); MojiTheme(a.style,a.theme) { ReminderFlow(this@SelectiveRemindersActivity) } }
        }
        val frame=FrameLayout(this).apply { addView(root,FrameLayout.LayoutParams(-1,-1)) }
        Ui.window(this,frame)
    }
    override fun onResume(){super.onResume();SecurityWindow.apply(this,window);permissionRevision++}
    fun access(){
        val intent=Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS)
            .putExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME,ComponentName(this,InboxListener::class.java).flattenToString())
        try { startActivity(intent) } catch (_: ActivityNotFoundException) {
            try { startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) } catch (_: ActivityNotFoundException) { toast("请在系统设置中允许通知访问") }
        }
    }
    fun appSettings(pkg:String){
        try { startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE,pkg)) }
        catch (_: ActivityNotFoundException) { toast("请在系统设置中打开该应用的通知设置") }
    }
    fun ownSettings(){
        SelectiveReminder.createChannel(this)
        try { startActivity(Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE,packageName).putExtra(Settings.EXTRA_CHANNEL_ID,SelectiveReminder.CHANNEL)) }
        catch (_: ActivityNotFoundException) { appSettings(packageName) }
    }
    fun recordingSettings(pkg:String){
        startActivity(Intent(this,NotificationsActivity::class.java).putExtra("startAction","source").putExtra("sourcePackage",pkg))
    }
    fun canActivate():Boolean {
        if(!InboxListener.authorized(this)){access();return false}
        SelectiveReminder.createChannel(this)
        if(Build.VERSION.SDK_INT>=33&&checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED){
            requestPost.launch(Manifest.permission.POST_NOTIFICATIONS);return false
        }
        if(!SelectiveReminder.allowed(this)){ownSettings();toast("请允许墨记的选择性提醒弹出");return false}
        return true
    }
    fun toast(message:String){Toast.makeText(this,message,Toast.LENGTH_SHORT).show()}
}

private data class ReminderApp(val pkg:String,val label:String,val enabled:Boolean)
private data class PreviewLine(val title:String,val body:String,val matched:Boolean)
private fun encodeRule(r:SelectiveRules.Rule)=if(r.kind==SelectiveRules.KEYWORD)"k:${r.value}" else "n:${r.value}"
private fun decodeRule(s:String)=SelectiveRules.Rule(if(s.startsWith("k:"))SelectiveRules.KEYWORD else SelectiveRules.NAME,s.drop(2))
private fun isPrivateTitle(s:String)=s.isBlank()||s=="敏感通知"||s=="内容暂时无法读取"

@Composable private fun ReminderFlow(owner:SelectiveRemindersActivity){
    val initial=owner.intent.getStringExtra("package")?.takeIf { NotificationRules.isPackage(it)&&it!=owner.packageName } ?: ""
    var pkg by rememberSaveable { mutableStateOf(initial) }
    val openedDirect by rememberSaveable { mutableStateOf(initial.isNotEmpty()) }
    var preview by rememberSaveable { mutableStateOf(false) }
    var revision by remember { mutableIntStateOf(0) }
    BackHandler(enabled=preview||pkg.isNotEmpty()) {
        if(preview)preview=false else if(openedDirect)owner.finish() else { pkg="";revision++ }
    }
    if(pkg.isEmpty()) ReminderApps(owner,revision) { pkg=it;preview=false }
    else ReminderEditor(owner,pkg,preview,{preview=it})
}

@Composable private fun ReminderApps(owner:SelectiveRemindersActivity,revision:Int,onSelect:(String)->Unit){
    val c=MojiTheme.colors
    var query by rememberSaveable { mutableStateOf("") }
    val rows by produceState<List<ReminderApp>?>(null,revision){
        value=withContext(Dispatchers.IO){
            val pm=owner.packageManager
            val labels=linkedMapOf<String,String>()
            val intent=Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            pm.queryIntentActivities(intent,0).forEach { info ->
                val p=info.activityInfo?.packageName
                if(!p.isNullOrEmpty()&&p!=owner.packageName)labels[p]=info.loadLabel(pm).toString()
            }
            val packages=try { NotificationStore.get(owner).knownPackages() } catch (_:RuntimeException){ mutableSetOf() }
            packages.addAll(SelectiveRules.packages(owner))
            packages.addAll(NotificationRules.packages(owner))
            packages.filter { it!=owner.packageName }.forEach { p ->
                if(!labels.containsKey(p))labels[p]=try { pm.getApplicationLabel(pm.getApplicationInfo(p,0)).toString() } catch (_:PackageManager.NameNotFoundException){p}
            }
            labels.map { ReminderApp(it.key,it.value,SelectiveRules.get(owner,it.key).enabled) }
                .sortedWith(compareByDescending<ReminderApp>{it.enabled}.thenBy { it.label.lowercase(Locale.ROOT) })
        }
    }
    val filtered=remember(rows,query){
        val q=query.trim().lowercase(Locale.ROOT)
        val found=(rows?:emptyList()).filter { it.label.lowercase(Locale.ROOT).contains(q)||it.pkg.lowercase(Locale.ROOT).contains(q) }.toMutableList()
        if(NotificationRules.isPackage(query.trim())&&query.trim()!=owner.packageName&&found.none{it.pkg==query.trim()})found.add(ReminderApp(query.trim(),query.trim(),false))
        found
    }
    Column(Modifier.fillMaxSize().padding(horizontal=18.dp)){
        NText("选择性提醒",25,true,modifier=Modifier.padding(top=17.dp).semantics { heading() })
        NText("选择应用，为重要消息单独设置提醒。",13,color=c.muted,modifier=Modifier.padding(top=7.dp,bottom=16.dp))
        ReminderField(query,{query=it},"搜索应用",Modifier.fillMaxWidth())
        Spacer(Modifier.height(12.dp))
        if(rows==null)NText("正在读取应用…",13,color=c.muted)
        else if(filtered.isEmpty())NText("没有找到应用，可输入完整包名。",13,color=c.muted,modifier=Modifier.padding(top=12.dp))
        else LazyColumn(Modifier.weight(1f),contentPadding=PaddingValues(bottom=24.dp),verticalArrangement=Arrangement.spacedBy(2.dp)) {
            items(filtered,key={it.pkg}) { app ->
                Row(Modifier.fillMaxWidth().clickable { onSelect(app.pkg) }.padding(vertical=12.dp,horizontal=4.dp),verticalAlignment=Alignment.CenterVertically){
                    NAppIcon(app.pkg); Spacer(Modifier.width(13.dp));Column(Modifier.weight(1f)){
                        NText(app.label,16,true,max=1)
                        NText(if(app.enabled)"提醒已开启" else "未开启",12,color=c.muted,modifier=Modifier.padding(top=3.dp))
                    }
                }
                NDivider()
            }
        }
    }
}

@Composable private fun ReminderEditor(owner:SelectiveRemindersActivity,pkg:String,preview:Boolean,onPreview:(Boolean)->Unit){
    val c=MojiTheme.colors
    val original=remember(pkg){SelectiveRules.get(owner,pkg)}
    var enabled by rememberSaveable(pkg){mutableStateOf(original.enabled)}
    var rules by rememberSaveable(pkg){
        val list=ArrayList(original.rules.map(::encodeRule))
        val title=owner.intent.getStringExtra("title")
        if(owner.intent.getStringExtra("package")==pkg&&title!=null&&!isPrivateTitle(title)&&title.length<=SelectiveRules.MAX_LENGTH&&list.none{it=="n:$title"})list.add("n:$title")
        mutableStateOf(list)
    }
    // Test payloads are ephemeral: they are not included in Android saved state.
    var testTitle by remember(pkg){mutableStateOf("")}
    var testBody by remember(pkg){mutableStateOf("")}
    LaunchedEffect(pkg){if(owner.intent.getStringExtra("package")==pkg)owner.intent.removeExtra("title")}
    val parsed=remember(rules){rules.map(::decodeRule)}
    val valid=parsed.isNotEmpty()&&parsed.size<=SelectiveRules.MAX_RULES&&parsed.all { SelectiveRules.validRule(it) }
    val label=remember(pkg){try{owner.packageManager.getApplicationLabel(owner.packageManager.getApplicationInfo(pkg,0)).toString()}catch(_:Exception){pkg}}
    val permissionRevision=owner.permissionRevision
    val listener=remember(permissionRevision){InboxListener.authorized(owner)}
    val manager=owner.getSystemService(NotificationManager::class.java)
    val canNotify=remember(permissionRevision){
        val channel=manager?.getNotificationChannel(SelectiveReminder.CHANNEL)
        manager?.areNotificationsEnabled()==true&&(Build.VERSION.SDK_INT<33||owner.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)==PackageManager.PERMISSION_GRANTED)&&
            (channel==null||channel.importance>=NotificationManager.IMPORTANCE_HIGH)
    }
    val history by produceState<List<NotificationStore.Item>?>(null,pkg,preview){
        if(preview)value=withContext(Dispatchers.IO){
            try{NotificationStore.get(owner).items(0,System.currentTimeMillis()+60_000,pkg,"",60)}catch(_:RuntimeException){emptyList()}
        }
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal=18.dp)){
        NText(if(preview)"预览提醒" else "提醒条件",25,true,modifier=Modifier.padding(top=17.dp).semantics { heading() })
        Row(Modifier.fillMaxWidth().padding(top=18.dp,bottom=14.dp),verticalAlignment=Alignment.CenterVertically){
            NAppIcon(pkg);Spacer(Modifier.width(12.dp));Column(Modifier.weight(1f)) { NText(label,18,true,max=1);NText(if(enabled)"提醒已开启" else "提醒未开启",12,color=c.muted) }
            if(!preview)Switch(checked=enabled,onCheckedChange={turnOn->
                if(turnOn){if(valid)onPreview(true) else owner.toast("请先添加提醒条件")}
                else try{SelectiveRules.disable(owner,pkg);enabled=false;owner.toast("已关闭提醒") }catch(_:RuntimeException){owner.toast("设置未能保存")}
            },modifier=Modifier.semantics { contentDescription=if(enabled)"关闭提醒" else "开启提醒" })
        }
        if(!preview){
            NCard {
                NText("提醒这些消息",16,true)
                NText("任一条件符合时提醒。姓名或会话名须与通知显示的一致。",12,color=c.muted,modifier=Modifier.padding(top=5.dp,bottom=8.dp))
                rules.forEachIndexed { index,encoded ->
                    if(index>0){Spacer(Modifier.height(8.dp));NDivider();Spacer(Modifier.height(8.dp))}
                    val rule=decodeRule(encoded)
                    Segments(arrayOf("发送人或会话", "关键词"),if(rule.kind==SelectiveRules.KEYWORD)1 else 0,IntConsumer { which ->
                        val next=ArrayList(rules);next[index]=(if(which==1)"k:" else "n:")+rule.value;rules=next
                    })
                    Row(Modifier.fillMaxWidth().padding(top=7.dp),verticalAlignment=Alignment.CenterVertically){
                        ReminderField(rule.value,{new -> val next=ArrayList(rules);next[index]=encoded.take(2)+new.take(SelectiveRules.MAX_LENGTH);rules=next},
                            if(rule.kind==SelectiveRules.NAME)"例如：小明" else "例如：会议",Modifier.weight(1f))
                        Spacer(Modifier.width(7.dp));NText("删除",14,color=c.muted,modifier=Modifier.clickable { val next=ArrayList(rules);next.removeAt(index);rules=next }.padding(10.dp))
                    }
                }
                if(rules.size<SelectiveRules.MAX_RULES)NLink("添加条件") { val next=ArrayList(rules);next.add("n:");rules=next }
            }
            Spacer(Modifier.height(12.dp));NCard {
                ReminderRow("通知访问",if(listener)"已授权" else "前往授权") { owner.access() }
                NDivider();ReminderRow("墨记通知",if(canNotify)"已允许 · 管理提醒类别" else "前往设置") { owner.ownSettings() }
                NDivider();ReminderRow("${label}的通知", "将对应通知类别设为静默，请勿关闭通知") { owner.appSettings(pkg) }
            }
            NText("静默后，原通知仍保留在通知栏。墨记只为匹配的消息弹出提醒。不同应用显示的姓名可能是群名或昵称。",12,color=c.muted,modifier=Modifier.padding(top=11.dp))
            NLink("设置该应用的通知记录") { owner.recordingSettings(pkg) }
            NText("提醒和通知记录分别设置。",12,color=c.muted)
            NLink("导入或导出规则") { owner.startActivity(Intent(owner,ConfigActivity::class.java)) }
            Spacer(Modifier.height(17.dp));ReminderButton("预览并应用",valid){onPreview(true)}
            if(enabled)NText("修改会先作为草稿；预览并应用前，当前规则继续生效。",12,color=c.muted,modifier=Modifier.padding(top=10.dp))
            Spacer(Modifier.height(26.dp))
        }else{
            NCard {
                NText("用一条消息试试",16,true)
                Spacer(Modifier.height(9.dp));ReminderField(testTitle,{testTitle=it.take(480)},"通知标题 / 发送人",Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp));ReminderField(testBody,{testBody=it.take(1200)},"通知内容",Modifier.fillMaxWidth())
                if(testTitle.isNotBlank()||testBody.isNotBlank())NText(if(SelectiveRules.matches(parsed,testTitle,"",testBody))"符合条件 · 会提醒" else "不符合条件 · 保持静默",14,true,modifier=Modifier.padding(top=10.dp))
            }
            NText("最近通知",18,true,modifier=Modifier.padding(top=18.dp,bottom=8.dp))
            when {
                history==null -> NText("正在读取…",13,color=c.muted)
                history!!.isEmpty() -> NText("没有可预览的正文。可在上面输入测试内容；仅计数或不记录时也能使用提醒。",13,color=c.muted)
                else -> {
                    val lines=history!!.map { item -> PreviewLine(item.last.title,item.last.body,SelectiveRules.matches(parsed,item.last.title,"",item.last.body)) }
                    NText("最近 ${lines.size} 条 · ${lines.count{it.matched}} 条符合",12,color=c.muted,modifier=Modifier.padding(bottom=8.dp))
                    NCard {
                        lines.take(10).forEachIndexed { index,line ->
                            if(index>0)NDivider()
                            Row(Modifier.fillMaxWidth().padding(vertical=9.dp),verticalAlignment=Alignment.CenterVertically){
                                Column(Modifier.weight(1f)) { NText(line.title.ifBlank { "通知" },15,true,max=1);NText(line.body,12,color=c.muted,max=1) }
                                Spacer(Modifier.width(8.dp));NText(if(line.matched)"提醒" else "静默",12,color=if(line.matched)c.accent else c.muted)
                            }
                        }
                    }
                    NText("预览基于已保存正文；实际以应用发送的通知为准。",12,color=c.muted,modifier=Modifier.padding(top=8.dp))
                }
            }
            Spacer(Modifier.height(20.dp));ReminderButton(if(enabled)"应用并开启提醒" else "开启提醒",valid){
                if(owner.canActivate())try{
                    SelectiveRules.save(owner,pkg,true,parsed);enabled=true;owner.toast("提醒已开启");onPreview(false)
                }catch(_:RuntimeException){owner.toast("条件未能保存")}
            }
            NLink("返回修改") { onPreview(false) }
            Spacer(Modifier.height(26.dp))
        }
    }
}

@Composable private fun ReminderField(value:String,onValue:(String)->Unit,hint:String,modifier:Modifier=Modifier){
    val c=MojiTheme.colors
    TextField(value=value,onValueChange=onValue,modifier=modifier,singleLine=true,placeholder={Text(hint,fontSize=14.sp)},
        colors=TextFieldDefaults.colors(focusedContainerColor=c.raised,unfocusedContainerColor=c.raised,
            focusedIndicatorColor=Color.Transparent,unfocusedIndicatorColor=Color.Transparent,
            focusedTextColor=c.foreground,unfocusedTextColor=c.foreground),
        shape=RoundedCornerShape(MojiTheme.corner(15)))
}
@Composable private fun ReminderRow(title:String,hint:String,action:()->Unit){
    val c=MojiTheme.colors
    Column(Modifier.fillMaxWidth().heightIn(min=58.dp).clickable(onClick=action).padding(vertical=9.dp),verticalArrangement=Arrangement.Center){
        NText(title,15,true);NText(hint,12,color=c.muted,modifier=Modifier.padding(top=3.dp))
    }
}
@Composable private fun ReminderButton(title:String,enabled:Boolean,action:()->Unit){
    val c=MojiTheme.colors
    Button(onClick=action,enabled=enabled,modifier=Modifier.fillMaxWidth().heightIn(min=50.dp),shape=RoundedCornerShape(MojiTheme.corner(15)),
        colors=ButtonDefaults.buttonColors(containerColor=c.action,contentColor=c.onAction)) { Text(title,fontSize=15.sp,fontWeight=FontWeight.SemiBold) }
}
