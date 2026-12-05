package app.moji.vault

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters

private val paper=Color(0xfff4ecdf)
private val paperInk=Color(0xff342c2b)
private val paperMuted=Color(0xff887a70)
private val wine=Color(0xff913e4c)
private val paperRule=Color(0xffd9cfc1)

@Composable
internal fun ReadingYearbookScreen(owner:ContentHubActivity) {
    val c=MojiTheme.colors;val report=owner.yearbook
    Column(Modifier.fillMaxSize().background(c.background).padding(horizontal=20.dp)) {
        ContentHeader("阅读年鉴")
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
            Text("${owner.year} 年",Modifier.weight(1f),color=c.foreground,fontSize=15.sp,fontWeight=FontWeight.Medium)
            TextButton(onClick={owner.changeYear(-1)},enabled=!owner.loading&&owner.year>1970) { Text("上一年") }
            TextButton(onClick={owner.changeYear(1)},enabled=!owner.loading&&owner.year<LocalDate.now().year) { Text("下一年") }
        }
        StatusLine(owner) { owner.loadYearbook() }
        if(report!=null)LazyColumn(Modifier.weight(1f),contentPadding=PaddingValues(top=10.dp,bottom=32.dp)) {
            item(key=report.year) { ReadingYearbookPaper(report) }
        } else if(!owner.loading&&owner.error.isBlank()) {
            Text("暂时没有这年的阅读数据",Modifier.padding(top=40.dp),color=c.muted,fontSize=14.sp)
        }
    }
}

@Composable
private fun ReadingYearbookPaper(report:ReadingYearbook) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(paper).padding(horizontal=20.dp,vertical=20.dp)) {
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
            Text("墨记",Modifier.weight(1f),fontFamily=FontFamily.Serif,color=paperInk,fontSize=12.sp)
            Text("阅读年鉴",Modifier.weight(1f),textAlign=TextAlign.Center,color=paperMuted,fontSize=11.sp)
            Text(report.year.toString(),Modifier.weight(1f),textAlign=TextAlign.End,fontFamily=FontFamily.Serif,color=paperInk,fontSize=12.sp)
        }
        PaperLine(Modifier.padding(top=10.dp,bottom=16.dp))
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.Top) {
            Text(report.year.toString(),Modifier.weight(1f),fontFamily=FontFamily.Serif,color=wine,fontSize=47.sp,lineHeight=50.sp)
            Text("READING JOURNAL",Modifier.padding(top=7.dp),color=paperMuted,fontSize=9.sp)
        }
        Text("我的阅读手记",Modifier.padding(top=10.dp),fontFamily=FontFamily.Serif,color=wine,fontSize=27.sp,lineHeight=36.sp)
        BookFan(report.covers)
        PaperLine(Modifier.padding(top=9.dp,bottom=13.dp))
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) {
            listOf("读过","读完","阅读","笔记").forEach { label ->
                val raw=report.statistics[label].orEmpty()
                val number=raw.takeWhile { it.isDigit()||it=='.'||it==',' }.ifEmpty { if(raw.isBlank())"—" else raw }
                val unit=if(number==raw)"" else raw.removePrefix(number)
                val caption=when(label){"读过"->"本读过";"读完"->"本读完";"阅读"->"天阅读";else->"条笔记"}
                Column(Modifier.weight(1f),horizontalAlignment=Alignment.CenterHorizontally) {
                    Text(number,color=paperInk,fontFamily=FontFamily.Serif,fontSize=23.sp,maxLines=1,overflow=TextOverflow.Ellipsis)
                    Text(if(unit.isNotEmpty())caption else if(raw.isBlank())label else label,Modifier.padding(top=4.dp),color=paperMuted,fontSize=10.sp,maxLines=1)
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(top=22.dp),verticalAlignment=Alignment.CenterVertically) {
            Text("全年阅读日历",Modifier.weight(1f),color=paperInk,fontSize=13.sp,fontWeight=FontWeight.SemiBold)
            Text(report.totalSeconds?.let { "累计 ${formatYearTime(it)}" } ?: "时长暂无数据",color=wine,fontSize=11.sp)
        }
        Row(Modifier.fillMaxWidth().padding(top=10.dp)) {
            (1..12).forEach { Text("${it}月",Modifier.weight(1f),color=paperMuted,fontSize=8.sp,textAlign=TextAlign.Center,maxLines=1) }
        }
        var selected by remember(report.year,report.days) { mutableStateOf<LocalDate?>(null) }
        YearHeatmap(report,Modifier.fillMaxWidth().padding(top=5.dp).height(63.dp)) { selected=it }
        val date=selected
        val selection=when {
            date==null&&report.days==null -> "微信读书未返回每日明细"
            date==null -> "点选日期查看阅读时长"
            date>LocalDate.now() -> "${date.monthValue} 月 ${date.dayOfMonth} 日 · 尚未到来"
            report.days?.containsKey(date)!=true -> "${date.monthValue} 月 ${date.dayOfMonth} 日 · 缺少明细"
            else -> "${date.monthValue} 月 ${date.dayOfMonth} 日 · ${formatYearTime(report.days?.get(date) ?: 0L)}"
        }
        Text(selection,Modifier.padding(top=8.dp),color=paperMuted,fontSize=10.sp)
        Row(Modifier.fillMaxWidth().padding(top=9.dp),verticalAlignment=Alignment.CenterVertically) {
            Text("缺记录",color=paperMuted,fontSize=9.sp)
            Spacer(Modifier.weight(1f));Text("少",color=paperMuted,fontSize=9.sp)
            listOf(Color(0xffe3d8cd),Color(0xffeac6c4),Color(0xffd99ca2),Color(0xffb96672),wine).forEach {
                Spacer(Modifier.padding(start=3.dp).size(7.dp).background(it))
            }
            Text("多",Modifier.padding(start=5.dp),color=paperMuted,fontSize=9.sp)
        }
        PaperLine(Modifier.padding(top=14.dp,bottom=10.dp))
        Row(Modifier.fillMaxWidth()) {
            Text("WECHAT READING",Modifier.weight(1f),color=paperMuted,fontSize=9.sp)
            Text("我的阅读年鉴",color=paperMuted,fontSize=10.sp)
        }
    }
}

@Composable private fun PaperLine(modifier:Modifier=Modifier) { Spacer(modifier.fillMaxWidth().height(.6.dp).background(paperRule)) }

@Composable
private fun BookFan(books:List<ReadingBook>) {
    Box(Modifier.fillMaxWidth().height(162.dp).padding(top=12.dp),contentAlignment=Alignment.BottomCenter) {
        if(books.isEmpty())Text("暂无年度书封",Modifier.align(Alignment.Center),color=paperMuted,fontSize=12.sp)
        books.forEachIndexed { index,book ->
            val center=(books.size-1)/2f
            RemoteCover(book.cover,book.title,Modifier.align(Alignment.BottomCenter)
                .offset(x=((index-center)*72).dp,y=if(index==1)(-4).dp else 0.dp)
                .width(99.dp).height(140.dp).graphicsLayer { rotationZ=(index-center)*7f })
        }
    }
}

@Composable
private fun YearHeatmap(report:ReadingYearbook,modifier:Modifier=Modifier,onDay:(LocalDate)->Unit) {
    val first=remember(report.year) { LocalDate.of(report.year,1,1).with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)) }
    val last=remember(report.year) { LocalDate.of(report.year,12,31) }
    val weeks=remember(report.year) { (ChronoUnit.DAYS.between(first,last)/7+1).toInt() }
    val today=LocalDate.now()
    val unknown=Color(0xffe2d8cb);val future=Color(0xffeee7dd)
    Canvas(modifier.semantics { contentDescription="${report.year} 年阅读日历，已载入 ${report.days?.size ?: 0} 天明细" }
        .pointerInput(report.year,report.days) {
            detectTapGestures { point ->
                val gap=1.dp.toPx();val cell=minOf((size.width-gap*(weeks-1))/weeks,(size.height-gap*6)/7)
                if(cell>0) {
                    val col=(point.x/(cell+gap)).toInt();val row=(point.y/(cell+gap)).toInt()
                    val date=first.plusDays((col*7+row).toLong())
                    if(col in 0 until weeks&&row in 0..6&&date.year==report.year)onDay(date)
                }
            }
        }) {
        val gap=1.dp.toPx();val cell=minOf((size.width-gap*(weeks-1))/weeks,(size.height-gap*6)/7)
        if(cell>0)for(col in 0 until weeks)for(row in 0..6) {
            val date=first.plusDays((col*7+row).toLong());if(date.year!=report.year)continue
            val seconds=report.days?.get(date)
            val color=when {
                date>today->future
                seconds==null->unknown
                seconds==0L->Color(0xffeee4dc)
                seconds<1800->Color(0xffeac6c4)
                seconds<3600->Color(0xffd99ca2)
                seconds<10800->Color(0xffb96672)
                else->wine
            }
            drawRect(color,Offset(col*(cell+gap),row*(cell+gap)),Size(cell,cell))
        }
    }
}

internal fun formatYearTime(seconds:Long):String {
    val hours=seconds/3600;val minutes=(seconds%3600)/60
    return when {
        hours>0&&minutes>0->"${hours} 小时 ${minutes} 分钟"
        hours>0->"${hours} 小时"
        seconds>0&&seconds<60->"不到 1 分钟"
        else->"${minutes} 分钟"
    }
}
