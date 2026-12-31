package app.moji.vault

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.*
import java.time.format.DateTimeFormatter
import java.util.Locale

private val dateLabel = DateTimeFormatter.ofPattern("M月d日  EEEE",Locale.CHINA)
private val shortDate = DateTimeFormatter.ofPattern("M月d日",Locale.CHINA)
private val shortTime = DateTimeFormatter.ofPattern("HH:mm",Locale.CHINA)

@Composable private fun resumeKey():Int {
    val lifecycle=(LocalContext.current as? LifecycleOwner)?.lifecycle
    var revision by remember {mutableIntStateOf(0)}
    DisposableEffect(lifecycle) {
        val observer=LifecycleEventObserver { _,event -> if(event==Lifecycle.Event.ON_RESUME) revision++ }
        lifecycle?.addObserver(observer)
        onDispose {lifecycle?.removeObserver(observer)}
    }
    return revision
}

@Composable internal fun MistHeader(page:String, go:(String)->Unit) {
    val c=MojiTheme.colors
    val home=page=="home"
    val today by produceState(LocalDate.now(),resumeKey(),page) {
        while(home) {
            value=LocalDate.now()
            val midnight=value.plusDays(1).atStartOfDay(ZoneId.systemDefault()).toInstant()
            kotlinx.coroutines.delay((midnight.toEpochMilli()-System.currentTimeMillis()+200).coerceAtLeast(1000))
        }
    }
    Row(Modifier.fillMaxWidth().padding(start=22.dp,end=12.dp,top=16.dp,bottom=4.dp),verticalAlignment=Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            if(home)Text(today.format(dateLabel),color=c.warning,fontSize=13.sp,lineHeight=20.sp,fontWeight=FontWeight.Medium)
            Text(when(page){"home"->"今天";"tools"->"工具";else->"我的"},Modifier.semantics{heading()},
                color=c.foreground,fontSize=32.sp,lineHeight=42.sp,fontWeight=FontWeight.Bold)
        }
        for((key,icon,label) in listOf(Triple("moment","images","片刻"),
            if(home)Triple("tools","grid","全部工具") else Triple("search","search","搜索"))) {
            IconButton(onClick={go(key)},modifier=Modifier.size(48.dp).semantics{contentDescription=label}) {
                MainIcon(icon,c.foreground,Modifier.size(23.dp))
            }
        }
    }
}

@Composable internal fun MistDock(page:String, go:(String)->Unit) {
    val c=MojiTheme.colors
    Box(Modifier.fillMaxSize(),contentAlignment=Alignment.BottomCenter) {
        Row(Modifier.fillMaxWidth().background(c.surface).padding(horizontal=8.dp,vertical=6.dp)
            .semantics { selectableGroup() }, verticalAlignment=Alignment.CenterVertically) {
            for((key,icon,label) in listOf(Triple("home","calendar","今天"),Triple("web","bookmark","收藏"),
                Triple("capture","plus","新建记录"),Triple("rss","book-open-text","阅读"),Triple("settings","settings","我的"))) {
                val active=key==page || (key=="settings" && page=="tools")
                val tint=if(active)c.accent else c.muted
                Column(Modifier.weight(1f).heightIn(min=56.dp).semantics { selected=active;contentDescription=label }
                    .clickable(role=if(key=="capture")Role.Button else Role.Tab){go(key)},
                    horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center) {
                    if(key=="capture") Box(Modifier.size(48.dp).background(c.action,CircleShape),contentAlignment=Alignment.Center){
                        MainIcon(icon,c.onAction,Modifier.size(23.dp))
                    } else {
                        MainIcon(icon,tint,Modifier.size(22.dp))
                        Text(label,Modifier.padding(top=3.dp),color=tint,fontSize=12.sp,lineHeight=17.sp,
                            fontWeight=if(active)FontWeight.Bold else FontWeight.Normal)
                    }
                }
            }
        }
    }
}

@Composable internal fun MistCapture(go:(String)->Unit) {
    val c=MojiTheme.colors
    Row(Modifier.fillMaxWidth().padding(top=18.dp).clip(RoundedCornerShape(18.dp)).background(c.action)
        .heightIn(min=80.dp),verticalAlignment=Alignment.CenterVertically) {
        Row(Modifier.weight(1f).clickable{go("capture")}.padding(horizontal=18.dp,vertical=16.dp)
            .heightIn(min=48.dp),verticalAlignment=Alignment.CenterVertically){
            MainIcon("write",c.onAction,Modifier.size(24.dp))
            Text("快速记录",Modifier.padding(start=12.dp),color=c.onAction,fontSize=19.sp,lineHeight=26.sp,fontWeight=FontWeight.SemiBold)
        }
        Box(Modifier.padding(end=14.dp).size(50.dp).clip(CircleShape).background(c.onAction.copy(alpha=.14f))
            .semantics {contentDescription="语音速记"}.clickable(role=Role.Button){go("voice")},contentAlignment=Alignment.Center){
            Canvas(Modifier.size(24.dp)) {
                val u=size.width/24
                drawRoundRect(c.onAction,Offset(9*u,2*u),Size(6*u,12*u),androidx.compose.ui.geometry.CornerRadius(3*u),style=Stroke(1.8f*u))
                drawArc(c.onAction,0f,180f,false,Offset(5*u,4*u),Size(14*u,14*u),style=Stroke(1.8f*u,cap=StrokeCap.Round))
                drawLine(c.onAction,Offset(12*u,18*u),Offset(12*u,22*u),1.8f*u,StrokeCap.Round)
            }
        }
    }
}

private data class Recent(val id:Long,val kind:String,val title:String,val time:Long)
private fun recent(context:Context):List<Recent> {
    // Restrict the projection to titles. Full note bodies and bookmarked URLs stay in the library.
    fun titles(store:android.database.sqlite.SQLiteOpenHelper,table:String,kind:String) =
        store.readableDatabase.query(table,arrayOf("id","title","modified"),null,null,null,null,
            "modified DESC,id DESC","3").use { cursor ->
            buildList {
                while(cursor.moveToNext()) add(Recent(cursor.getLong(0),kind,cursor.getString(1),cursor.getLong(2)))
            }
        }
    val notes=titles(NotesStore.get(context),"note","note")
    val bookmarks=titles(Bookmarks.get(context),"bookmark","web")
    return (notes+bookmarks).sortedByDescending {it.time}.take(3)
}

@Composable internal fun MistJournal(data:HomeSnapshot,current:Boolean,go:(String)->Unit) {
    val context=LocalContext.current
    val rev=resumeKey()
    if(!context.getSharedPreferences("appearance",0).getBoolean("mistTitles",true)) return
    val records by produceState(emptyList<Recent>(),current,rev) {
        if(current)value=withContext(Dispatchers.IO){runCatching{recent(context)}.getOrDefault(emptyList())}
    }
    val article by produceState<String?>(null,current,rev) {
        if(current)value=withContext(Dispatchers.IO){runCatching{FeedCache.lastArticle(context)?.second}.getOrNull()}
    }
    if(records.isNotEmpty()){
        MistSection("最近记录","全部"){go("web")}
        records.forEach { item ->
            val stamp=Instant.ofEpochMilli(item.time).atZone(ZoneId.systemDefault())
            JournalRow(if(item.kind=="web")"globe" else "write",item.title,
                stamp.format(if(stamp.toLocalDate()==LocalDate.now())shortTime else shortDate)) {
                context.startActivity(Intent(context,KnowledgeActivity::class.java)
                    .putExtra(KnowledgeActivity.EXTRA_OPEN_KIND,item.kind).putExtra(KnowledgeActivity.EXTRA_OPEN_ID,item.id))
            }
        }
    }
    if(data.number.isNotEmpty() && data.unit!="天 · 已过"){
        MistSection("近期安排","查看"){go("time")}
        JournalRow("calendar",data.name,if(data.unit=="就是今天")"今天" else data.number+data.unit,true){go("time")}
    }
    article?.let {
        MistSection("继续阅读","阅读"){go("rss")}
        JournalRow("book-open-text",it,"") {
            context.startActivity(Intent(context,FeedActivity::class.java).putExtra("resumeStory",true))
        }
    }
    if(records.isEmpty() && data.number.isEmpty() && article==null) {
        Spacer(Modifier.height(DesignTokens.MIST_GROUP.dp))
        JournalRow("calendar","添加安排",""){go("timeAdd")}
    }
}

@Composable private fun MistSection(label:String,link:String,open:()->Unit){
    val c=MojiTheme.colors
    Row(Modifier.fillMaxWidth().padding(top=16.dp),verticalAlignment=Alignment.CenterVertically) {
        Text(label,Modifier.weight(1f).semantics{heading()},fontSize=18.sp,lineHeight=26.sp,fontWeight=FontWeight.SemiBold,color=c.foreground)
        TextButton(onClick=open,modifier=Modifier.heightIn(min=48.dp)){Text(link,color=c.accent)}
    }
}

@Composable private fun JournalRow(icon:String,title:String,meta:String,date:Boolean=false,open:()->Unit){
    val c=MojiTheme.colors
    Row(Modifier.fillMaxWidth().clickable(onClick=open).heightIn(min=58.dp).padding(vertical=10.dp),verticalAlignment=Alignment.CenterVertically){
        MainIcon(icon,if(date)c.warning else c.accent,Modifier.size(20.dp))
        Text(title,Modifier.weight(1f).padding(horizontal=12.dp),fontSize=16.sp,lineHeight=23.sp,
            maxLines=2,overflow=TextOverflow.Ellipsis,color=c.foreground)
        if(meta.isNotEmpty())Text(meta,Modifier.widthIn(max=100.dp),fontSize=13.sp,lineHeight=19.sp,color=if(date)c.warning else c.muted)
        else MainIcon("forward",c.muted,Modifier.size(16.dp))
    }
    HorizontalDivider(Modifier.padding(start=32.dp),color=c.line,thickness=.7.dp)
}

@Composable internal fun MistStory(story:Story,source:String,lead:Boolean,enabled:Boolean,open:()->Unit) {
    val c=MojiTheme.colors
    Column(Modifier.fillMaxWidth().clickable(enabled=enabled,onClick=open).heightIn(min=48.dp)) {
        Row(Modifier.padding(top=8.dp),verticalAlignment=Alignment.CenterVertically) {
            if(!story.read) Box(Modifier.padding(end=7.dp).size(7.dp).background(c.accent,CircleShape).semantics{contentDescription="未读"})
            Text(source,Modifier.weight(1f),color=if(story.read)c.muted else c.accent,fontSize=12.sp,lineHeight=18.sp,
                maxLines=1,overflow=TextOverflow.Ellipsis)
            if(story.saved) MainIcon("bookmark",c.accent,Modifier.size(16.dp))
        }
        Text(story.title,Modifier.padding(vertical=5.dp),color=c.foreground,fontSize=if(lead)22.sp else 16.sp,
            lineHeight=if(lead)31.sp else 24.sp,fontWeight=if(lead)FontWeight.Bold else FontWeight.Medium,
            maxLines=if(lead)3 else 2,overflow=TextOverflow.Ellipsis)
        if(lead && story.body.isNotBlank()) Text(remember(story.body){story.body.take(160).replace(Regex("\\s+")," ")},
            color=c.muted,fontSize=15.sp,lineHeight=23.sp,maxLines=3,overflow=TextOverflow.Ellipsis)
        HorizontalDivider(Modifier.padding(top=12.dp),color=c.line,thickness=.7.dp)
    }
}

@Composable internal fun MistField(value:String,change:(String)->Unit,label:String,enabled:Boolean,limit:Int?=null) {
    val c=MojiTheme.colors
    val clear=androidx.compose.ui.graphics.Color.Transparent
    TextField(value,change,Modifier.fillMaxWidth(),enabled=enabled,label={Text(label)},
        singleLine=limit==null,minLines=if(limit==null)1 else 5,maxLines=if(limit==null)1 else 10,
        isError=limit!=null && value.length>limit,
        supportingText=if(limit==null)null else { {Text("${value.length} / $limit")} },
        shape=RoundedCornerShape(14.dp),colors=TextFieldDefaults.colors(
            focusedContainerColor=c.surface,unfocusedContainerColor=c.surface,
            focusedIndicatorColor=clear,unfocusedIndicatorColor=clear,focusedLabelColor=c.accent))
}

@Composable internal fun MistReadingTabs(labels:List<String>,active:Int,select:(Int)->Unit) {
    val c=MojiTheme.colors
    Row(Modifier.fillMaxWidth().semantics{selectableGroup()}) {
        labels.forEachIndexed { index,label ->
            val current=active==index
            Column(Modifier.weight(1f).semantics{selected=current}.clickable(role=Role.Tab){select(index)},
                horizontalAlignment=Alignment.CenterHorizontally) {
                Box(Modifier.heightIn(min=48.dp),contentAlignment=Alignment.Center) {
                    Text(label,fontSize=15.sp,lineHeight=21.sp,color=if(current)c.accent else c.muted,
                        fontWeight=if(current)FontWeight.SemiBold else FontWeight.Normal)
                }
                HorizontalDivider(thickness=if(current)2.dp else 1.dp,color=if(current)c.accent else c.line)
            }
        }
    }
}
