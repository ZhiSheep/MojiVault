package app.moji.vault

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth
import java.util.Locale
import kotlin.math.min

private val white = Color(0xfffbf9f7)
private val dark = Color(0xff1d1d20)
private val muted = Color(0xff78777b)
private val rose = Color(0xffe95b56)
private val blue = Color(0xff087feb)
private val sampleItems = ShowcaseSample.ITEMS.filter { it.active }
private val claudeIndex = sampleItems.indexOfFirst { it.name == "Claude Max 5x" }.coerceAtLeast(0)

@Composable
internal fun ShowcaseContent(state: ShowcaseState) {
    val pager = rememberPagerState(initialPage = claudeIndex, pageCount = { sampleItems.size })
    val overviewScroll = rememberScrollState()
    val calendarScroll = rememberScrollState()
    MaterialTheme {
        Box(Modifier.fillMaxSize()) {
            AnimatedContent(targetState = state.page, transitionSpec = {
                if (Motion.enabled()) fadeIn(tween(210)) togetherWith fadeOut(tween(160))
                else fadeIn(snap()) togetherWith fadeOut(snap())
            }, label = "sample pages") { page ->
                when (page) {
                    0 -> OverviewScene(state, pager, overviewScroll)
                    1 -> CalendarScene(state, calendarScroll)
                    2 -> SampleReport(state)
                    else -> SampleWallet(state)
                }
            }
            state.dialog?.let { ShowcaseDialogContent(state, it) }
        }
    }
}

@Composable
private fun OverviewScene(state: ShowcaseState, pager: PagerState, scroll: androidx.compose.foundation.ScrollState) {
    val selected = sampleItems[pager.currentPage.coerceIn(0, sampleItems.lastIndex)]
    val remaining = selected.day - ShowcaseSample.TODAY
    val title = when { remaining > 0 -> "$remaining 天后"; remaining == 0 -> "今天"; else -> "${-remaining} 天前" }
    val weekday = weekday(selected.day)
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to Color(0xff754333),
        .36f to Color(0xffb57057), .69f to Color(0xffe4a38d), 1f to Color(0xfff3d0c2)))) {
        Canvas(Modifier.fillMaxSize()) {
            drawCircle(Brush.radialGradient(listOf(Color(0xfff2b29b).copy(alpha = .38f), Color.Transparent),
                center = Offset(size.width*.54f, size.height*.50f), radius = size.width*.9f),
                radius = size.width*.9f, center = Offset(size.width*.54f, size.height*.50f))
        }
        Column(Modifier.fillMaxSize().statusBarsPadding().verticalScroll(scroll).padding(bottom = 100.dp)) {
            Row(Modifier.fillMaxWidth().padding(start = 18.dp, end = 18.dp, top = 36.dp), verticalAlignment = Alignment.Top) {
                Column(Modifier.weight(1f)) {
                    Text(title, color = white, fontSize = 25.sp, fontWeight = FontWeight.Bold,
                        style = TextStyle(fontFeatureSettings = "tnum"), modifier = Modifier.semantics { heading() })
                    Text("$weekday · 12月${selected.day}日", color = white.copy(alpha = .88f), fontSize = 13.sp)
                }
                SampleCircleAction("样例说明", "bot") { state.dialog = ShowcaseDialog.Info }
                Spacer(Modifier.width(8.dp))
                SampleCircleAction("添加示例", "plus") { state.dialog = ShowcaseDialog.Info }
            }
            Spacer(Modifier.height(13.dp))
            ShowcaseDeck(pager) { state.dialog = ShowcaseDialog.Detail(it) }
            ShowcaseTimeline(pager)
            Spacer(Modifier.height(12.dp))
            OverviewSheet(state)
        }
    }
}

@Composable
private fun ShowcaseDeck(pager: PagerState, open: (ShowcaseSample.Item) -> Unit) {
    BoxWithConstraints(Modifier.fillMaxWidth().heightIn(min = 258.dp), contentAlignment = Alignment.Center) {
        val scale = androidx.compose.ui.platform.LocalConfiguration.current.fontScale
        val width = (maxWidth * .46f).coerceIn(150.dp, 190.dp)
        val height = (240f + (scale - 1f).coerceIn(0f, 1f) * 115f).dp
        val shape = remember { ShowcaseTicketShape() }
        Box(Modifier.fillMaxWidth().height(height + 46.dp), contentAlignment = Alignment.Center) {
            val shades = listOf(Color(0xffe8f2ef), Color(0xffe7ecf6), Color(0xfff5efd9), Color(0xffe3f2ed), Color(0xfff6e6e2), Color(0xffe9edf5))
            for (i in 5 downTo 0) {
                val side = if (i % 2 == 0) -1 else 1
                val step = i / 2 + 1
                Box(Modifier.width(width).height(height).graphicsLayer {
                    val drag = pager.currentPageOffsetFraction
                    rotationZ = side * (5f + step * 4.5f) - drag * 2f
                    translationX = (side * (10 + step * 10) - drag * 3f).dp.toPx()
                    translationY = (step * 6).dp.toPx()
                }.shadow(5.dp, shape, clip = false).clip(shape)
                    .background(Brush.verticalGradient(listOf(Color.White, shades[i])))
                    .border(.8.dp, Color.White.copy(alpha = .65f), shape))
            }
            HorizontalPager(state = pager, modifier = Modifier.fillMaxSize(), key = { it }) { index ->
                val item = sampleItems[index]
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    SampleTicket(item, Modifier.width(width).height(height)) { open(item) }
                }
            }
        }
    }
}

@Composable
private fun SampleTicket(item: ShowcaseSample.Item, modifier: Modifier, open: () -> Unit) {
    val shape = remember { ShowcaseTicketShape() }
    Box(modifier.shadow(10.dp, shape, clip = false).clip(shape)
        .background(Brush.verticalGradient(listOf(Color(0xfffffbf7), Color(0xfff8e6de))))
        .border(1.dp, Color.White.copy(alpha = .7f), shape)
        .clickable(role = Role.Button, onClick = open).semantics(mergeDescendants = true) {
            contentDescription = "${item.name}，12月${item.day}日，${ShowcaseSample.amount(item.cents)}，样例详情"
        }) {
        Canvas(Modifier.fillMaxSize()) {
            val y=size.height*.67f;val left=18.dp.toPx();val right=size.width-left;var x=left
            while(x<right){drawLine(Color(0xffc8b5ad).copy(alpha=.72f), Offset(x,y), Offset(min(right,x+4.dp.toPx()),y),1.dp.toPx());x+=9.dp.toPx()}
        }
        Column(Modifier.align(Alignment.TopCenter).fillMaxWidth().padding(horizontal = 10.dp, vertical = 17.dp),
            horizontalAlignment = Alignment.CenterHorizontally) {
            ShowcaseBrand(item.brand, 61.dp)
            Spacer(Modifier.height(11.dp))
            Text(item.name, color = dark, fontSize = 16.sp, fontWeight = FontWeight.Medium,
                maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
            Text("12月${item.day}日 ${weekday(item.day)}", Modifier.padding(top = 3.dp), color = muted, fontSize = 11.sp,
                style = TextStyle(fontFeatureSettings = "tnum"))
        }
        Column(Modifier.align(Alignment.BottomCenter).padding(bottom = 18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            SampleRichAmount(item.cents, 25.sp, dark)
            if (item.foreign.isNotBlank()) Text(item.foreign, color = muted, fontSize = 12.sp,
                style = TextStyle(fontFeatureSettings = "tnum"))
        }
    }
}

@Composable
private fun ShowcaseTimeline(pager: PagerState) {
    val scope = rememberCoroutineScope()
    val current = sampleItems[pager.currentPage.coerceIn(0, sampleItems.lastIndex)].day
    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
        Canvas(Modifier.fillMaxWidth().height(25.dp)) {
            val w=size.width;val step=w/32f
            repeat(33) { i ->
                val long = i % 4 == 0
                drawLine(white.copy(alpha = if(long) .42f else .24f), Offset(i*step, size.height),
                    Offset(i*step, size.height-(if(long) 15.dp else 7.dp).toPx()),1.dp.toPx())
            }
            drawLine(Color(0xfff74b56),Offset(w/2f,0f),Offset(w/2f,size.height),2.dp.toPx())
        }
        Row(Modifier.fillMaxWidth()) {
            repeat(9) { i ->
                val day=current+i-4
                val nearest=sampleItems.indexOfFirst { it.day == day }
                Box(Modifier.weight(1f).heightIn(min = 32.dp).clickable(enabled = nearest >= 0, role = Role.Button) {
                    scope.launch { if(Motion.enabled())pager.animateScrollToPage(nearest) else pager.scrollToPage(nearest) }
                }.semantics { contentDescription = if (day in 1..31) "12月${day}日" else "" }, contentAlignment = Alignment.Center) {
                    Text(if(day in 1..31) day.toString() else "", color = white.copy(alpha = if(i==4) .92f else .44f),
                        fontSize = 11.sp, fontWeight = if(i==4) FontWeight.Bold else FontWeight.Normal,
                        style = TextStyle(fontFeatureSettings = "tnum"))
                }
            }
        }
    }
}

@Composable
private fun OverviewSheet(state: ShowcaseState) {
    val shape=RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp).shadow(10.dp,shape,clip=false)
        .clip(shape).background(Brush.verticalGradient(listOf(Color(0xfff7d9cb),Color(0xfff8e7df),Color(0xfff7efeb))))
        .border(1.dp,Color.White.copy(alpha=.52f),shape).padding(horizontal=16.dp,vertical=10.dp)) {
        Box(Modifier.align(Alignment.CenterHorizontally).width(30.dp).height(4.dp).clip(RoundedCornerShape(50)).background(Color(0xffc29486)))
        Row(Modifier.fillMaxWidth().padding(top=11.dp), verticalAlignment=Alignment.Bottom) {
            Column(Modifier.weight(1f)) {
                Text("12月",color=Color(0xff8a6d65),fontSize=11.sp)
                SampleRichAmount(ShowcaseSample.total(),26.sp,dark)
            }
            Text("${ShowcaseSample.activeCount()} 笔",color=Color(0xff856e68),fontSize=11.sp,modifier=Modifier.padding(bottom=4.dp))
        }
        Spacer(Modifier.height(12.dp)); SummarySplit()
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(9.dp)) {
            SampleWalletCard("Plasma 卡","$69.05","¥460.91，12月10日不足",true,Modifier.weight(1f)) { state.dialog=ShowcaseDialog.Info }
            SampleWalletCard("美国区","-$133.03","-¥887.97",false,Modifier.weight(1f)) { state.dialog=ShowcaseDialog.Info }
        }
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(9.dp)) {
            MiniSummary("本周","¥834.31",Modifier.weight(1f)) { state.dialog=ShowcaseDialog.Info }
            MiniSummary("6 张不足","查看钱包",Modifier.weight(1f)) { state.page=3 }
        }
    }
}

@Composable
private fun SummarySplit() {
    Row(Modifier.fillMaxWidth().height(56.dp).clip(RoundedCornerShape(12.dp))) {
        Column(Modifier.weight(.31f).fillMaxHeight().background(Color(0xffd9ddf7)).padding(start=12.dp,top=6.dp)) {
            Text("已扣",color=Color(0xff747992),fontSize=10.sp)
            Text(ShowcaseSample.amount(ShowcaseSample.paid()),color=dark,fontSize=15.sp,fontWeight=FontWeight.SemiBold,
                maxLines=1,style=TextStyle(fontFeatureSettings="tnum"))
        }
        Box(Modifier.weight(.69f).fillMaxHeight().background(Color(0xfff7f1ec))) {
            Canvas(Modifier.fillMaxSize()) {
                val gap=5.dp.toPx();var x=-size.height
                while(x<size.width){drawLine(Color(0xffbdb8bd).copy(alpha=.28f),Offset(x,size.height),Offset(x+size.height,0f),1.dp.toPx());x+=gap}
            }
            Column(Modifier.align(Alignment.CenterEnd).padding(end=12.dp),horizontalAlignment=Alignment.End) {
                Text("待扣",color=muted,fontSize=10.sp)
                Text(ShowcaseSample.amount(ShowcaseSample.pending()),color=dark,fontSize=15.sp,fontWeight=FontWeight.SemiBold,
                    maxLines=1,style=TextStyle(fontFeatureSettings="tnum"))
            }
        }
    }
}

@Composable
private fun CalendarScene(state: ShowcaseState, scroll: androidx.compose.foundation.ScrollState) {
    val selected = ShowcaseSample.ITEMS.filter { it.active && it.day == state.selectedDay }
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to Color(0xff44474c),.34f to Color(0xff666a70),
        .63f to Color(0xffdbdadd),1f to Color(0xfff7f5f3)))) {
        Column(Modifier.fillMaxSize().statusBarsPadding().verticalScroll(scroll).padding(bottom=102.dp)) {
            Row(Modifier.fillMaxWidth().padding(start=18.dp,end=18.dp,top=37.dp),verticalAlignment=Alignment.CenterVertically) {
                Text("12月",Modifier.weight(1f).semantics{heading()},color=white,fontSize=25.sp,fontWeight=FontWeight.Bold)
                Box(Modifier.size(width=55.dp,height=42.dp).clip(RoundedCornerShape(50))
                    .background(Color.White.copy(alpha=.16f)).border(.8.dp,Color.White.copy(alpha=.3f),RoundedCornerShape(50))
                    .clickable { state.dialog=ShowcaseDialog.Info },contentAlignment=Alignment.Center) {
                    Text("年",color=white,fontSize=14.sp,fontWeight=FontWeight.Medium)
                }
            }
            Text("${ShowcaseSample.activeCount()} 笔",Modifier.padding(start=18.dp,top=19.dp),color=white.copy(alpha=.75f),fontSize=11.sp)
            Row(Modifier.fillMaxWidth().padding(start=18.dp,end=18.dp,top=1.dp),verticalAlignment=Alignment.Bottom) {
                SampleRichAmount(ShowcaseSample.total(),34.sp,white,Modifier.weight(1f))
                Text("待扣 ${ShowcaseSample.amount(ShowcaseSample.pending())}",Modifier.padding(bottom=7.dp),color=white.copy(alpha=.8f),fontSize=11.sp,
                    style=TextStyle(fontFeatureSettings="tnum"))
            }
            Spacer(Modifier.height(24.dp))
            SampleCalendar(state)
            Spacer(Modifier.height(19.dp))
            Row(Modifier.fillMaxWidth().padding(horizontal=18.dp),verticalAlignment=Alignment.CenterVertically) {
                Text("12月${state.selectedDay}日 ${weekday(state.selectedDay)}"+(if(state.selectedDay==ShowcaseSample.TODAY)" · 今天" else ""),
                    Modifier.weight(1f),color=dark,fontSize=14.sp,fontWeight=FontWeight.SemiBold)
                val total=selected.sumOf { it.cents }
                if(selected.isNotEmpty())Text(ShowcaseSample.amount(total),color=Color(0xff777579),fontSize=11.sp,
                    style=TextStyle(fontFeatureSettings="tnum"))
            }
            if(selected.isEmpty()) Text("这一天没有示例记录",Modifier.padding(start=19.dp,top=13.dp),color=Color(0xff6e6d70),fontSize=13.sp)
            else selected.forEach { item ->
                Spacer(Modifier.height(10.dp)); SampleReceipt(item,Modifier.padding(horizontal=14.dp)) { state.dialog=ShowcaseDialog.Detail(item) }
            }
            Row(Modifier.fillMaxWidth().padding(start=18.dp,end=18.dp,top=19.dp),verticalAlignment=Alignment.CenterVertically) {
                Text("12月",Modifier.weight(1f),color=dark,fontSize=15.sp,fontWeight=FontWeight.SemiBold)
                Text("${ShowcaseSample.ITEMS.size} 笔",color=muted,fontSize=11.sp)
            }
            Text("已扣 ${ShowcaseSample.amount(ShowcaseSample.paid())} · 待扣 / 预计 ${ShowcaseSample.amount(ShowcaseSample.pending())}",
                Modifier.fillMaxWidth().padding(top=7.dp),color=muted,fontSize=10.sp,textAlign=TextAlign.Center,
                style=TextStyle(fontFeatureSettings="tnum"))
            ShowcaseSample.ITEMS.forEach { item ->
                Spacer(Modifier.height(9.dp)); SampleReceipt(item,Modifier.padding(horizontal=14.dp)) { state.dialog=ShowcaseDialog.Detail(item) }
            }
        }
    }
}

@Composable
private fun SampleCalendar(state: ShowcaseState) {
    val shape=RoundedCornerShape(25.dp)
    val days=remember { ShowcaseSample.ITEMS.filter{it.active}.groupBy{it.day} }
    Column(Modifier.fillMaxWidth().padding(horizontal=14.dp).shadow(12.dp,shape,clip=false).clip(shape)
        .background(Brush.verticalGradient(listOf(Color(0xffa5a9af).copy(alpha=.94f),Color(0xffe5e4e5).copy(alpha=.96f))))
        .border(1.dp,Color.White.copy(alpha=.45f),shape).padding(horizontal=10.dp,vertical=12.dp)) {
        Row(Modifier.fillMaxWidth()) {
            listOf("一","二","三","四","五","六","日").forEach {
                Text(it,Modifier.weight(1f).padding(vertical=3.dp),color=Color(0xff54565b),fontSize=10.sp,textAlign=TextAlign.Center)
            }
        }
        val month=YearMonth.of(ShowcaseSample.YEAR,ShowcaseSample.MONTH)
        val offset=CalendarDateMath.monthOffset(month)
        repeat(CalendarDateMath.monthRows(month)) { row -> Row(Modifier.fillMaxWidth()) {
            repeat(7) { col ->
                val day=row*7+col-offset+1
                if(day !in 1..month.lengthOfMonth()) Spacer(Modifier.weight(1f).height(48.dp))
                else {
                    val event=days[day]?.firstOrNull()
                    Box(Modifier.weight(1f).height(48.dp).padding(horizontal=2.dp,vertical=2.dp)
                        .clip(RoundedCornerShape(13.dp)).clickable(role=Role.RadioButton){state.selectedDay=day}
                        .semantics { contentDescription="12月${day}日"+(if(event!=null)"，${days[day]?.size} 条示例" else "，无示例");selected=day==state.selectedDay },
                        contentAlignment=Alignment.Center) {
                        if(event==null) Box(Modifier.fillMaxSize().padding(bottom=3.dp).clip(RoundedCornerShape(12.dp))
                            .background(Color.White.copy(alpha=.37f)),contentAlignment=Alignment.Center) {
                            Text(day.toString(),color=Color(0xff4d4e52),fontSize=12.sp,style=TextStyle(fontFeatureSettings="tnum"))
                        } else ShowcaseBrand(event.brand,38.dp,Modifier.padding(bottom=3.dp))
                        if(day==state.selectedDay) Box(Modifier.align(Alignment.BottomCenter).padding(bottom=1.dp).width(17.dp).height(3.dp)
                            .clip(RoundedCornerShape(50)).background(rose))
                    }
                }
            }
        } }
    }
}

internal fun weekday(day: Int): String {
    val value=LocalDate.of(ShowcaseSample.YEAR,ShowcaseSample.MONTH,day).dayOfWeek.value
    return listOf("周一","周二","周三","周四","周五","周六","周日")[value-1]
}
