package app.moji.vault

import android.view.View
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.function.IntConsumer

/** Sensitive notification content remains only in memory; the owning dialog applies FLAG_SECURE. */
internal class NotificationDetailCompose(private val owner: NotificationsActivity, private val item: NotificationStore.Item,
    initial: NotificationStore.HistoryPage, private val dismiss: Runnable, private val expand: Runnable) {
    private var slice by mutableStateOf(initial)
    private var loading by mutableStateOf(false)
    private val latest = item.last
    val view: View = ComposeView(owner).apply {
        setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
        setContent { val a=rememberMojiAppearance(); MojiTheme(a.style,a.theme) {
            DetailContent(owner,item,latest,slice,loading,dismiss,expand) { offset ->
                if(!loading){loading=true;owner.notificationLoadHistory(item,offset,initial.newestId,this@NotificationDetailCompose)}
            }
        } }
    }
    fun update(value: NotificationStore.HistoryPage) { slice=value; loading=false }
    fun failed() { loading=false }
}
private val detailTime=DateTimeFormatter.ofPattern("HH:mm:ss")
private val detailClock=DateTimeFormatter.ofPattern("HH:mm")
private val detailDate=DateTimeFormatter.ofPattern("M月d日")
private val detailStamp=DateTimeFormatter.ofPattern("M月d日 HH:mm:ss")
private fun dt(t: Long, fmt: DateTimeFormatter)=fmt.format(Instant.ofEpochMilli(t).atZone(ZoneId.systemDefault()))

@Composable private fun DetailContent(owner: NotificationsActivity,item:NotificationStore.Item,latest:NotificationStore.Version,slice:NotificationStore.HistoryPage,
    loading:Boolean,dismiss:Runnable,expand:Runnable,history:(Int)->Unit) {
    val c=MojiTheme.colors
    var selected by remember { mutableIntStateOf(0) }
    var menu by remember { mutableStateOf(false) }
    var drag by remember { mutableFloatStateOf(0f) }
    BackHandler(enabled=menu) { menu=false }
    Box(Modifier.fillMaxSize()) {
      Column(Modifier.fillMaxSize().clip(RoundedCornerShape(topStart=MojiTheme.corner(29),topEnd=MojiTheme.corner(29)))
        .background(c.surface).windowInsetsPadding(WindowInsets.navigationBars).padding(start=18.dp,end=18.dp,bottom=12.dp)
        .semantics { if(menu) hideFromAccessibility() }) {
        Box(Modifier.fillMaxWidth().height(24.dp).semantics { contentDescription="展开或收起通知详情" }
            .pointerInput(Unit) { detectVerticalDragGestures(onDragEnd={
                if(drag>70.dp.toPx())dismiss.run() else if(drag < -36.dp.toPx())expand.run();drag=0f
            },onDragCancel={drag=0f},onVerticalDrag={ change, amount -> change.consume();drag+=amount }) }
            .clickable { expand.run() },Alignment.Center) {
            Box(Modifier.width(35.dp).height(4.dp).clip(RoundedCornerShape(3.dp)).background(c.muted.copy(alpha=.55f)))
        }
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
            DetailControl("close","关闭通知详情") { dismiss.run() }
            NText("通知详情",19,true,modifier=Modifier.weight(1f).wrapContentWidth().semantics { heading() })
            DetailControl("more","更多通知操作") { menu=true }
        }
        Row(Modifier.fillMaxWidth().padding(top=12.dp),verticalAlignment=Alignment.CenterVertically) {
            NAppIcon(item.pkg); Spacer(Modifier.width(12.dp)); Column(Modifier.weight(1f)) {
                NText(latest.title.ifEmpty { "通知" },21,true,max=2)
                NText("${owner.notificationName(item.pkg)} · ${dt(latest.at,detailClock)}",12,color=c.muted,modifier=Modifier.padding(top=1.dp))
            }
        }
        Spacer(Modifier.height(13.dp)); Segments(arrayOf("内容","时间线"),selected,IntConsumer { selected=it })
        Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState())) {
            if(selected==0) {
                Column(Modifier.fillMaxWidth().padding(top=12.dp).clip(RoundedCornerShape(MojiTheme.corner(18))).background(c.raised).padding(14.dp)) {
                    NText("通知正文",12,color=c.muted)
                    SelectionContainer { NText(latest.body.ifEmpty { "应用没有提供正文。" },16,modifier=Modifier.padding(top=6.dp)) }
                }
                DetailFact("首次收到",dt(item.at,detailStamp))
                if(latest.at!=item.at)DetailFact("所选更新",dt(latest.at,detailStamp))
                if(item.removed!=0L)DetailFact("离开通知栏",dt(item.removed,detailStamp))
                if(item.ad>0)DetailFact("推广筛选",if(item.ad==2) "已从通知栏移除" else "已请求系统移除")
            } else {
                NText("全部已保留更新",12,color=c.muted,modifier=Modifier.padding(top=12.dp))
                if(slice.hasOlder)NLink(if(loading) "正在读取…" else "查看更早的更新") { if(!loading)history(slice.offset+40) }
                var lastDate=""
                slice.lines.forEachIndexed { index,v ->
                    val stamp=dt(v.at,detailDate)
                    if(stamp!=lastDate){ NText("$stamp · 本地时间",12,color=c.muted,modifier=Modifier.padding(top=13.dp));lastDate=stamp }
                    val label=if(index==0&&!slice.hasOlder&&v.at==item.at)"首次收到" else "通知更新"
                    val message=if(v.title.isEmpty())v.body else if(v.body.isEmpty())v.title else v.title+"\n"+v.body
                    DetailEvent(label,dt(v.at,detailTime),message,false)
                }
                if(slice.offset>0)NLink(if(loading) "正在读取…" else "查看较新的更新") { if(!loading)history((slice.offset-40).coerceAtLeast(0)) }
                if(slice.offset==0&&item.removed>0){val stamp=dt(item.removed,detailDate);if(stamp!=lastDate)NText("$stamp · 本地时间",12,color=c.muted,modifier=Modifier.padding(top=10.dp));DetailEvent("通知已移除",dt(item.removed,detailTime),"",true)}
            }
        }
      }
      if(menu) {
          // This overlay lives in the protected dialog window.  It never captures
          // or blurs notification content; the opaque material is intentional.
          Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha=.20f))
              .clickable(onClickLabel="关闭菜单") { menu=false })
          val shape=RoundedCornerShape(MojiTheme.corner(20))
          val light=android.graphics.Color.luminance(Ui.surface(owner))>.42f
          val top=lerp(c.raised,Color.White,if(light) .30f else .08f)
          val bottom=lerp(c.surface,if(light) Color.White else Color.Black,if(light) .08f else .05f)
          Column(Modifier.align(Alignment.TopEnd).padding(top=72.dp,end=18.dp).widthIn(min=190.dp,max=250.dp)
              .clip(shape).background(Brush.verticalGradient(listOf(top,bottom)))
              .border(1.dp,lerp(c.surface,c.foreground,if(light) .16f else .22f),shape)
              .padding(vertical=5.dp).semantics { paneTitle="通知操作" }) {
              DetailMenuItem("查看该应用记录") { menu=false;dismiss.run();owner.notificationDrillApp(item.pkg) }
              Spacer(Modifier.fillMaxWidth().padding(horizontal=14.dp).height(1.dp).background(c.line))
              DetailMenuItem("创建提醒条件") { menu=false;dismiss.run();owner.notificationReminderFromRecord(item,latest.title) }
              Spacer(Modifier.fillMaxWidth().padding(horizontal=14.dp).height(1.dp).background(c.line))
              DetailMenuItem("通知设置") { menu=false;dismiss.run();owner.notificationOpenSettings() }
          }
      }
    }
}
@Composable private fun DetailMenuItem(label:String,action:()->Unit) {
    val c=MojiTheme.colors
    Box(Modifier.fillMaxWidth().heightIn(min=48.dp).clickable(onClick=action).padding(horizontal=16.dp,vertical=12.dp),
        contentAlignment=Alignment.CenterStart) {
        Text(label,color=c.foreground,fontSize=15.sp,maxLines=2)
    }
}
@Composable private fun DetailControl(type:String,description:String,action:()->Unit) {
    val c=MojiTheme.colors
    val icon=if(type=="more") { if(MojiTheme.referenceIcons)R.drawable.phosphor_dots_three else R.drawable.lucide_ellipsis }
             else { if(MojiTheme.referenceIcons)R.drawable.phosphor_x else R.drawable.koboyo_x }
    Box(Modifier.size(48.dp).clip(RoundedCornerShape(MojiTheme.corner(24))).background(c.raised)
        .semantics { contentDescription=description }.clickable(onClick=action),Alignment.Center) {
        Image(painterResource(icon),null,Modifier.size(20.dp),colorFilter=ColorFilter.tint(c.foreground))
    }
}
@Composable private fun DetailFact(label:String,value:String) {
    val c=MojiTheme.colors
    Row(Modifier.fillMaxWidth().padding(horizontal=2.dp,vertical=10.dp),horizontalArrangement=Arrangement.SpaceBetween) {
        NText(label,12,color=c.muted);NText(value,14)
    }
    NDivider()
}
@Composable private fun DetailEvent(label:String,time:String,message:String,end:Boolean) {
    val c=MojiTheme.colors
    Row(Modifier.fillMaxWidth().padding(top=3.dp),verticalAlignment=Alignment.Top) {
        Box(Modifier.width(16.dp).padding(top=7.dp),Alignment.TopCenter) { Box(Modifier.size(8.dp).clip(RoundedCornerShape(5.dp)).background(if(end)c.muted else c.accent)) }
        Spacer(Modifier.width(7.dp));Column(Modifier.weight(1f).padding(bottom=13.dp)) {
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) { NText(label,15,true);NText(time,12,color=c.muted) }
            if(message.isNotEmpty()) SelectionContainer { NText(message,14,color=c.muted,modifier=Modifier.padding(top=4.dp)) }
        }
    }
}
