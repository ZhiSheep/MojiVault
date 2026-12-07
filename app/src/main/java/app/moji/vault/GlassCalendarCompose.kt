package app.moji.vault

import android.app.Activity
import android.view.View
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.function.Consumer

/** Compose calendar contents hosted by the existing same-window secure overlay. */
internal object GlassCalendarCompose {
    @JvmStatic fun create(activity: Activity, date: LocalDate, min: LocalDate, max: LocalDate,
                          maxHeightPx: Int, confirmed: Consumer<LocalDate>, cancel: Runnable): View =
        createStyled(activity,date,min,max,maxHeightPx,Ui.style(activity),Ui.theme(activity),confirmed,cancel)
    @JvmStatic fun createStyled(activity: Activity, date: LocalDate, min: LocalDate, max: LocalDate,
                          maxHeightPx: Int, style:Int, theme:Int, confirmed: Consumer<LocalDate>, cancel: Runnable): View =
        ComposeView(activity).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
            setContent {
                MojiTheme(style, theme) {
                    val maxHeight = with(LocalDensity.current) { maxHeightPx.toDp() }
                    CalendarPanel(date, min, max, maxHeight, confirmed, cancel)
                }
            }
        }
}

private val calendarFull = DateTimeFormatter.ofPattern("yyyy 年 M 月 d 日")
@Composable
private fun CalendarPanel(initial: LocalDate, min: LocalDate, max: LocalDate,
                          maxHeight: androidx.compose.ui.unit.Dp, confirmed: Consumer<LocalDate>, cancel: Runnable) {
    val c = MojiTheme.colors
    var selected by remember { mutableStateOf(CalendarDateMath.clamp(initial, min, max)) }
    var shown by remember { mutableStateOf(YearMonth.from(selected)) }
    var mode by remember { mutableIntStateOf(0) } // 0 days, 1 months, 2 years
    var yearStart by remember { mutableIntStateOf(CalendarDateMath.yearPageStart(shown.year)) }
    fun chooseMonth(month: YearMonth) {
        selected = CalendarDateMath.chooseMonth(month, selected, min, max)
        shown = YearMonth.from(selected)
        mode = 0
    }
    val firstYear = CalendarDateMath.yearPageStart(min.year)
    val lastYear = CalendarDateMath.yearPageStart(max.year)
    val canPrevious = when (mode) { 0 -> shown > YearMonth.from(min); 1 -> shown.year > min.year; else -> yearStart > firstYear }
    val canNext = when (mode) { 0 -> shown < YearMonth.from(max); 1 -> shown.year < max.year; else -> yearStart < lastYear }
    fun move(amount: Int) {
        when (mode) {
            0 -> shown = shown.plusMonths(amount.toLong())
            1 -> shown = shown.plusYears(amount.toLong())
            else -> yearStart += amount * 12
        }
    }
    Column(Modifier.fillMaxWidth().heightIn(max = maxHeight).verticalScroll(rememberScrollState())
        .padding(start = 16.dp, top = 14.dp, end = 16.dp, bottom = 15.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("选择日期", Modifier.weight(1f).semantics { heading() }, color = c.foreground,
                fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            CalendarIcon("关闭日期选择", if (MojiTheme.referenceIcons) R.drawable.phosphor_x else R.drawable.koboyo_x, true) { cancel.run() }
        }
        Text(calendarFull.format(selected), Modifier.padding(top = 6.dp), color = c.foreground,
            fontSize = 23.sp, fontWeight = FontWeight.Bold)
        Row(Modifier.fillMaxWidth().padding(top = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            CalendarIcon(when(mode){0->"上一个月";1->"上一年";else->"前十二年"},
                if (MojiTheme.referenceIcons) R.drawable.phosphor_arrow_left else R.drawable.koboyo_arrow_left,
                canPrevious) { move(-1) }
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                CalendarLabel(if(mode==2) "${maxOf(min.year,yearStart)}–${minOf(max.year,yearStart+11)}" else "${shown.year} 年", "选择年份") {
                    mode = if (mode == 2) 0 else 2; yearStart = CalendarDateMath.yearPageStart(shown.year)
                }
                if(mode!=2) CalendarLabel("${shown.monthValue} 月", "选择月份") { mode = if(mode==1) 0 else 1 }
            }
            CalendarIcon(when(mode){0->"下一个月";1->"下一年";else->"后十二年"},
                if (MojiTheme.referenceIcons) R.drawable.phosphor_arrow_right else R.drawable.koboyo_arrow_right,
                canNext) { move(1) }
        }
        Spacer(Modifier.height(8.dp))
        when(mode) {
            0 -> {
                Row(Modifier.fillMaxWidth()) {
                    listOf("一","二","三","四","五","六","日").forEach { day ->
                        Text(day, Modifier.weight(1f).heightIn(min=30.dp), color=c.muted, fontSize=12.sp, textAlign=TextAlign.Center)
                    }
                }
                val offset=CalendarDateMath.monthOffset(shown)
                val rows=CalendarDateMath.monthRows(shown)
                repeat(rows) { row -> Row(Modifier.fillMaxWidth()) {
                    repeat(7) { col ->
                        val day=row*7+col-offset+1
                        if(day<1||day>shown.lengthOfMonth()) Spacer(Modifier.weight(1f).height(48.dp))
                        else {
                            val value=shown.atDay(day); val enabled=!value.isBefore(min)&&!value.isAfter(max)
                            CalendarCell(day.toString(),calendarFull.format(value),value==selected,enabled,Modifier.weight(1f),48) { selected=value }
                        }
                    }
                } }
            }
            1 -> repeat(4) { row -> Row(Modifier.fillMaxWidth()) {
                repeat(3) { col ->
                    val month=row*3+col+1;val value=YearMonth.of(shown.year,month)
                    CalendarCell("$month 月","$month 月",value==YearMonth.from(selected),
                        CalendarDateMath.monthInRange(value,min,max),Modifier.weight(1f),48) { chooseMonth(value) }
                }
            } }
            else -> repeat(4) { row -> Row(Modifier.fillMaxWidth()) {
                repeat(3) { col ->
                    val year=yearStart+row*3+col
                    CalendarCell(year.toString(),"$year 年",year==selected.year,year in min.year..max.year,Modifier.weight(1f),48) {
                        chooseMonth(YearMonth.of(year,shown.monthValue))
                    }
                }
            } }
        }
        Row(Modifier.fillMaxWidth().padding(top=14.dp), horizontalArrangement=Arrangement.spacedBy(6.dp)) {
            CalendarAction("今天",false,Modifier.weight(1f)) { selected=CalendarDateMath.clamp(LocalDate.now(),min,max);shown=YearMonth.from(selected);mode=0 }
            CalendarAction("取消",false,Modifier.weight(1f)) { cancel.run() }
            CalendarAction("确定",true,Modifier.weight(1f)) { confirmed.accept(selected) }
        }
    }
}

@Composable private fun CalendarIcon(description: String, image: Int, enabled: Boolean, action: () -> Unit) {
    val c=MojiTheme.colors
    Box(Modifier.size(48.dp).alpha(if(enabled) 1f else .35f).clip(RoundedCornerShape(MojiTheme.corner(22)))
        .background(c.raised).clickable(enabled=enabled,onClick=action).semantics { contentDescription=description }, contentAlignment=Alignment.Center) {
        Image(painterResource(image), contentDescription=null, colorFilter=ColorFilter.tint(c.foreground), modifier=Modifier.size(18.dp))
    }
}
@Composable private fun CalendarLabel(text: String, description: String, action: () -> Unit) {
    Box(Modifier.heightIn(min=48.dp).clip(RoundedCornerShape(MojiTheme.corner(13))).clickable(onClick=action)
        .semantics { contentDescription="$description，$text" }, contentAlignment=Alignment.Center) {
        Text(text,Modifier.padding(horizontal=8.dp,vertical=10.dp),color=MojiTheme.colors.foreground,
            fontSize=16.sp,fontWeight=FontWeight.SemiBold,textAlign=TextAlign.Center)
    }
}
@Composable private fun CalendarCell(text: String, description: String, active: Boolean, enabled: Boolean,
                                     modifier: Modifier, height: Int, action: () -> Unit) {
    val c=MojiTheme.colors
    Box(modifier.heightIn(min=height.dp).alpha(if(enabled) 1f else .4f).clip(RoundedCornerShape(MojiTheme.corner(20)))
        .background(if(active) c.action else Color.Transparent).clickable(enabled=enabled,onClick=action)
        .semantics { contentDescription=description+(if(active) "，已选择" else "");selected=active },contentAlignment=Alignment.Center) {
        Text(text,color=if(!enabled) c.muted else if(active) c.onAction else c.foreground,fontSize=15.sp,
            fontWeight=if(active) FontWeight.SemiBold else FontWeight.Normal)
    }
}
@Composable private fun CalendarAction(text: String, primary: Boolean, modifier: Modifier, action: () -> Unit) {
    val c=MojiTheme.colors
    Box(modifier.heightIn(min=48.dp).clip(RoundedCornerShape(MojiTheme.corner(15)))
        .background(if(primary)c.action else c.raised).clickable(onClick=action), contentAlignment=Alignment.Center) {
        Text(text,color=if(primary)c.onAction else c.foreground,fontSize=14.sp,fontWeight=FontWeight.SemiBold)
    }
}
