package app.moji.vault

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val widgets=listOf(
    ToolItem("clock","时间记录","","time"),ToolItem("bell","今日通知","","inbox"),
    ToolItem("book-open-text","知识库","","web"),ToolItem("calendar","下一笔订阅","","showcase"),
    ToolItem("globe","RSS 阅读","","rss"),ToolItem("vault","密码库","","vault"),
    ToolItem("backup","本机备份","","backup"),ToolItem("receipt","小票机","","receipt"),
    ToolItem("book-open-text","微信读书","","content"),ToolItem("globe","我的服务器","","server")
)

@Composable
internal fun Dashboard(data:HomeSnapshot,go:(String)->Unit,time:Runnable,current:Boolean,original:@Composable ()->Unit){
    val c=MojiTheme.colors
    val context=LocalContext.current
    val pref=remember { context.getSharedPreferences("dashboard",0) }
    var layout by remember { mutableStateOf(pref.getString("layout","").orEmpty()) }
    val cards=remember(layout){layout.split(',').mapNotNull { id->widgets.find{it.key==id.substringBefore(':')} }}
    var editing by remember { mutableStateOf(false) }
    var resume by remember { mutableIntStateOf(0) }
    if(cards.isEmpty()) original() else {
        DisposableEffect(context){
            val observer=androidx.lifecycle.LifecycleEventObserver { _,event->
                if(event==androidx.lifecycle.Lifecycle.Event.ON_RESUME)resume++
            }
            val lifecycle=(context as? androidx.lifecycle.LifecycleOwner)?.lifecycle
            lifecycle?.addObserver(observer)
            onDispose { lifecycle?.removeObserver(observer) }
        }
        val info by produceState<Map<String,String>>(emptyMap(),layout,resume,current){
            if (!current) return@produceState
            if (Motion.enabled() && resume > 1) kotlinx.coroutines.delay(230)
            value=withContext(Dispatchers.IO){
                buildMap {
                    if(cards.any{it.key=="server"})put("server",if(VpsLink.paired(context))"已配对" else "未配对")
                    if(cards.any{it.key=="backup"})put("backup",runCatching {
                        LocalVersions.list(context).firstOrNull{it.extension=="mojibak"}?.let{
                            java.text.SimpleDateFormat("MM/dd HH:mm",java.util.Locale.CHINA).format(java.util.Date(it.lastModified()))
                        }?:"暂无版本"
                    }.getOrDefault("读取失败"))
                    if(cards.any{it.key=="rss"})put("rss",runCatching { FeedCache.unread(context).toString()+" 篇未读" }.getOrDefault("读取失败"))
                    if(cards.any{it.key=="showcase"})put("showcase",runCatching {
                        val today=LocalDate.now()
                        val snap=SubscriptionStore.get(context).load(YearMonth.from(today),today)
                        SubscriptionMath.upcoming(snap.plans,snap.payments,today).firstOrNull()?.let{
                            it.date.format(DateTimeFormatter.ofPattern("M月d日"))+" · "+it.plan.name+" "+SubscriptionMath.amount(it.amountMinor,it.currency)
                        }?:"暂无待付"
                    }.getOrDefault("读取失败"))
                }
            }
        }
        val dimensions = remember(layout) {
            layout.split(',').associate { it.substringBefore(':') to it.substringAfter(':',"1") }
        }
        fun size(item: ToolItem) = dimensions[item.key] ?: "1"
        val rows = remember(layout) {
            val grid = mutableListOf<MutableList<ToolItem>>()
            for (item in cards) {
                if (size(item) != "1" || grid.lastOrNull()?.singleOrNull()?.let { size(it) == "1" } != true)
                    grid.add(mutableListOf())
                grid.last().add(item)
            }
            grid
        }
        for(row in rows) Row(Modifier.fillMaxWidth().padding(top=10.dp),horizontalArrangement=Arrangement.spacedBy(10.dp)){
            for(item in row) Column(Modifier.weight(1f).clip(RoundedCornerShape(MojiTheme.corner(20))).background(c.surface)
                .clickable { if(item.key=="time")time.run() else go(item.key) }.heightIn(min=if(size(item)=="3")200.dp else 98.dp).padding(14.dp),
                verticalArrangement=Arrangement.SpaceBetween){
                Row(verticalAlignment=Alignment.CenterVertically){
                    MainIcon(item.icon,c.accent,Modifier.size(17.dp))
                    Text(item.title,Modifier.padding(start=7.dp),color=c.muted,fontSize=13.sp)
                }
                val line=when(item.key){
                    "time"->data.name+"  "+data.number+data.unit
                    "web"->data.knowledgeCount+" 条"
                    "inbox"->data.count+" 条"
                    "vault"->"查看账号"
                    "receipt"->"生成今日小票"
                    "content"->"打开书架"
                    else->info[item.key]?:"…"
                }
                Text(line,Modifier.padding(top=10.dp),fontSize=if(size(item)=="3")26.sp else 18.sp,color=c.foreground,fontWeight=FontWeight.SemiBold,maxLines=3,overflow=TextOverflow.Ellipsis)
                if(size(item)=="3")Text(when(item.key){"time"->data.caption;"inbox"->data.source;"web"->data.knowledgeCaption;else->"查看详情 ›"},color=c.muted,fontSize=13.sp)
            }
            if(row.size==1 && size(row.first())=="1")Spacer(Modifier.weight(1f))
        }
    }
    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.End){
        TextButton(onClick={editing=true}){ Text("编辑首页",color=c.muted) }
    }
    if(editing)Dialog(onDismissRequest={editing=false}){
        var order by remember { mutableStateOf((cards+widgets).distinctBy{it.key}) }
        var sizes by remember { mutableStateOf(if(layout.isEmpty())mapOf("time" to 2,"web" to 1,"inbox" to 1)
            else layout.split(',').associate{it.substringBefore(':') to (it.substringAfter(':').toIntOrNull()?:0)}) }
        var sorting by remember{mutableStateOf(false)}
        Column(Modifier.fillMaxWidth().background(c.surface,RoundedCornerShape(MojiTheme.corner(20))).padding(16.dp)){
            Row(verticalAlignment=Alignment.CenterVertically){
                Text("编辑首页",Modifier.weight(1f),fontSize=19.sp,color=c.foreground,fontWeight=FontWeight.Bold)
                TextButton(onClick={sorting=!sorting}){Text(if(sorting)"选择尺寸" else "拖动排序",color=c.accent)}
            }
            if(sorting)SortRows(order,Modifier.weight(1f,false)){order=it}
            else Column(Modifier.weight(1f,false).verticalScroll(rememberScrollState())){
                Text("点击右侧切换尺寸或隐藏",color=c.muted,fontSize=13.sp)
                order.forEach{item->
                    val n=sizes[item.key]?:0
                    Row(Modifier.fillMaxWidth().clickable{sizes=sizes+(item.key to ((n+1)%4))}.heightIn(min=48.dp),verticalAlignment=Alignment.CenterVertically){
                        Text(item.title,Modifier.weight(1f),color=c.foreground)
                        Text(listOf("隐藏","1 × 1","2 × 1","2 × 2")[n],color=if(n==0)c.muted else c.accent)
                    }
                }
            }
            fun save(value:String){pref.edit().putString("layout",value).apply();layout=value;editing=false;(context as? MainActivity)?.dashboardChanged()}
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){
                TextButton(onClick={save("")}){Text("恢复默认",color=c.muted)}
                TextButton(onClick={editing=false}){Text("取消",color=c.muted)}
                TextButton(enabled=sizes.values.any{it>0},onClick={save(order.filter{(sizes[it.key]?:0)>0}.joinToString(","){it.key+":"+sizes[it.key]})}){Text("完成",color=c.accent)}
            }
        }
    }
}
