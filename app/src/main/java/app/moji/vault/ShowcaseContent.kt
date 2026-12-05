package app.moji.vault

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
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
import androidx.compose.ui.graphics.graphicsLayer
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
import java.time.temporal.ChronoUnit
import kotlin.math.min

private val white=Color(0xfffbf9f7)
private val dark=Color(0xff1d1d20)
private val muted=Color(0xff78777b)
private val rose=Color(0xffe95b56)

@Composable
internal fun ShowcaseContent(state:ShowcaseState) {
    val entries=remember(state.plans,state.payments,state.month) { SubscriptionMath.inMonth(state.plans,state.payments,state.month) }
    val upcoming=remember(state.plans,state.payments,state.today) { SubscriptionMath.upcoming(state.plans,state.payments,state.today) }
    val pager=rememberPagerState(pageCount={ maxOf(1,upcoming.size) })
    val overviewScroll=rememberScrollState();val calendarScroll=rememberScrollState()
    MaterialTheme {
        Box(Modifier.fillMaxSize()) {
            AnimatedContent(targetState=state.page,transitionSpec={if(Motion.enabled())fadeIn(tween(210)) togetherWith fadeOut(tween(160)) else fadeIn(snap()) togetherWith fadeOut(snap())},label="订阅页面") { page ->
                when(page){0->OverviewScene(state,pager,overviewScroll,upcoming,entries);1->CalendarScene(state,calendarScroll,entries);2->SampleReport(state,entries);else->SampleWallet(state)}
            }
            if(state.dialog==null)state.error?.let { message ->
                Text("$message · 点击重试",Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top=8.dp)
                    .clip(RoundedCornerShape(12.dp)).background(Color(0xfff8f5f3)).clickable { state.reload() }.padding(12.dp),color=Color(0xffa33333),fontSize=13.sp)
            }
            state.dialog?.let { ShowcaseDialogContent(state,it) }
        }
    }
}

@Composable
private fun OverviewScene(state:ShowcaseState,pager:PagerState,scroll:androidx.compose.foundation.ScrollState,items:List<SubscriptionMath.Entry>,entries:List<SubscriptionMath.Entry>) {
    val selected=items.getOrNull(pager.currentPage)
    val remaining=selected?.let { ChronoUnit.DAYS.between(state.today,it.date) }
    val title=when { remaining==null -> "订阅日历";remaining==0L->"今天";remaining>0->"$remaining 天后";else->"${-remaining} 天前" }
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to Color(0xff754333),.36f to Color(0xffb57057),.69f to Color(0xffe4a38d),1f to Color(0xfff3d0c2)))) {
        Canvas(Modifier.fillMaxSize()) { drawCircle(Brush.radialGradient(listOf(Color(0xfff2b29b).copy(alpha=.38f),Color.Transparent),center=Offset(size.width*.54f,size.height*.50f),radius=size.width*.9f),radius=size.width*.9f,center=Offset(size.width*.54f,size.height*.50f)) }
        Column(Modifier.fillMaxSize().statusBarsPadding().verticalScroll(scroll).padding(bottom=100.dp)) {
            Row(Modifier.fillMaxWidth().padding(start=18.dp,end=18.dp,top=36.dp),verticalAlignment=Alignment.Top) {
                Column(Modifier.weight(1f)) {
                    Text(title,color=white,fontSize=25.sp,fontWeight=FontWeight.Bold,style=TextStyle(fontFeatureSettings="tnum"),modifier=Modifier.semantics{heading()})
                    Text(selected?.date?.let { "${weekday(it)} · ${it.monthValue}月${it.dayOfMonth}日" } ?: "把重要的订阅放在一起",color=white.copy(alpha=.88f),fontSize=13.sp)
                }
                SampleCircleAction("使用说明","bot"){state.dialog=ShowcaseDialog.Info};Spacer(Modifier.width(8.dp))
                SampleCircleAction("添加订阅","plus"){state.dialog=ShowcaseDialog.PlanEditor()}
            }
            Spacer(Modifier.height(13.dp))
            if(items.isEmpty()) EmptyDeck(state) else { ShowcaseDeck(pager,items){state.dialog=ShowcaseDialog.Detail(it)};ShowcaseTimeline(pager,items) }
            Spacer(Modifier.height(12.dp));OverviewSheet(state,entries)
        }
    }
}

@Composable private fun EmptyDeck(state:ShowcaseState) {
    Box(Modifier.fillMaxWidth().height(318.dp),contentAlignment=Alignment.Center) {
        val shape=remember{ShowcaseTicketShape()}
        Column(Modifier.width(190.dp).height(240.dp).shadow(8.dp,shape,clip=false).clip(shape)
            .background(Brush.verticalGradient(listOf(Color(0xfffffbf7),Color(0xfff8e6de))))
            .clickable{state.dialog=ShowcaseDialog.PlanEditor()}.padding(20.dp),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center) {
            ShowcaseBrand("wave",60.dp);Spacer(Modifier.height(16.dp));Text(if(state.loaded)"添加第一笔订阅" else "正在读取",color=dark,fontSize=15.sp,fontWeight=FontWeight.SemiBold)
            Text("记录日期与金额",Modifier.padding(top=6.dp),color=muted,fontSize=12.sp)
        }
    }
}

@Composable private fun ShowcaseDeck(pager:PagerState,items:List<SubscriptionMath.Entry>,open:(SubscriptionMath.Entry)->Unit) {
    BoxWithConstraints(Modifier.fillMaxWidth().heightIn(min=258.dp),contentAlignment=Alignment.Center) {
        val scale=androidx.compose.ui.platform.LocalConfiguration.current.fontScale
        val width=(maxWidth*.46f).coerceIn(150.dp,190.dp);val height=(240f+(scale-1f).coerceIn(0f,1f)*115f).dp;val shape=remember{ShowcaseTicketShape()}
        Box(Modifier.fillMaxWidth().height(height+46.dp),contentAlignment=Alignment.Center) {
            val shades=listOf(Color(0xffe8f2ef),Color(0xffe7ecf6),Color(0xfff5efd9),Color(0xffe3f2ed),Color(0xfff6e6e2),Color(0xffe9edf5))
            for(i in 5 downTo 0){val side=if(i%2==0)-1 else 1;val step=i/2+1
                Box(Modifier.width(width).height(height).graphicsLayer{val drag=pager.currentPageOffsetFraction;rotationZ=side*(5f+step*4.5f)-drag*2f;translationX=(side*(10+step*10)-drag*3f).dp.toPx();translationY=(step*6).dp.toPx()}
                    .shadow(5.dp,shape,clip=false).clip(shape).background(Brush.verticalGradient(listOf(Color.White,shades[i]))).border(.8.dp,Color.White.copy(alpha=.65f),shape))
            }
            HorizontalPager(state=pager,modifier=Modifier.fillMaxSize(),key={items.getOrNull(it)?.key()?:"pending-page-$it"}){ index ->
                val item=items.getOrNull(index)
                if(item!=null)Box(Modifier.fillMaxSize(),contentAlignment=Alignment.Center){SampleTicket(item,Modifier.width(width).height(height)){open(item)}}
            }
        }
    }
}

@Composable private fun SampleTicket(item:SubscriptionMath.Entry,modifier:Modifier,open:()->Unit) {
    val shape=remember{ShowcaseTicketShape()}
    Box(modifier.shadow(10.dp,shape,clip=false).clip(shape).background(Brush.verticalGradient(listOf(Color(0xfffffbf7),Color(0xfff8e6de))))
        .border(1.dp,Color.White.copy(alpha=.7f),shape).clickable(role=Role.Button,onClick=open)
        .semantics(mergeDescendants=true){contentDescription="${item.plan.name}，${item.date}，${SubscriptionMath.amount(item.amountMinor,item.currency)}"}) {
        Canvas(Modifier.fillMaxSize()){val y=size.height*.67f;val left=18.dp.toPx();val right=size.width-left;var x=left;while(x<right){drawLine(Color(0xffc8b5ad).copy(alpha=.72f),Offset(x,y),Offset(min(right,x+4.dp.toPx()),y),1.dp.toPx());x+=9.dp.toPx()}}
        Column(Modifier.align(Alignment.TopCenter).fillMaxWidth().padding(horizontal=10.dp,vertical=17.dp),horizontalAlignment=Alignment.CenterHorizontally){
            ShowcaseBrand(item.plan.brand,61.dp);Spacer(Modifier.height(11.dp));Text(item.plan.name,color=dark,fontSize=16.sp,fontWeight=FontWeight.Medium,maxLines=2,overflow=TextOverflow.Ellipsis,textAlign=TextAlign.Center)
            Text("${item.date.monthValue}月${item.date.dayOfMonth}日 ${weekday(item.date)}",Modifier.padding(top=3.dp),color=muted,fontSize=11.sp,style=TextStyle(fontFeatureSettings="tnum"))
        }
        Column(Modifier.align(Alignment.BottomCenter).padding(bottom=18.dp),horizontalAlignment=Alignment.CenterHorizontally){
            if(item.cnyMinor!=null)SampleRichAmount(item.cnyMinor,25.sp,dark) else Text(SubscriptionMath.amount(item.amountMinor,item.currency),color=dark,fontSize=22.sp,fontWeight=FontWeight.Bold,maxLines=1)
            if(item.currency!="CNY"&&item.cnyMinor!=null)Text(SubscriptionMath.amount(item.amountMinor,item.currency),color=muted,fontSize=12.sp,style=TextStyle(fontFeatureSettings="tnum"))
        }
    }
}

@Composable private fun ShowcaseTimeline(pager:PagerState,items:List<SubscriptionMath.Entry>){
    val scope=rememberCoroutineScope();val current=items.getOrNull(pager.currentPage)?.date?:return
    Column(Modifier.fillMaxWidth().padding(horizontal=20.dp)){
        Canvas(Modifier.fillMaxWidth().height(25.dp)){val w=size.width;val step=w/32f;repeat(33){i->val long=i%4==0;drawLine(white.copy(alpha=if(long).42f else .24f),Offset(i*step,size.height),Offset(i*step,size.height-(if(long)15.dp else 7.dp).toPx()),1.dp.toPx())};drawLine(Color(0xfff74b56),Offset(w/2f,0f),Offset(w/2f,size.height),2.dp.toPx())}
        Row(Modifier.fillMaxWidth()){repeat(9){i->val date=current.plusDays((i-4).toLong());val nearest=items.indexOfFirst{it.date==date}
            Box(Modifier.weight(1f).heightIn(min=32.dp).clickable(enabled=nearest>=0,role=Role.Button){scope.launch{if(Motion.enabled())pager.animateScrollToPage(nearest) else pager.scrollToPage(nearest)}}.semantics{contentDescription="${date.monthValue}月${date.dayOfMonth}日"},contentAlignment=Alignment.Center){Text(date.dayOfMonth.toString(),color=white.copy(alpha=if(i==4).92f else .44f),fontSize=11.sp,fontWeight=if(i==4)FontWeight.Bold else FontWeight.Normal,style=TextStyle(fontFeatureSettings="tnum"))}
        }}
    }
}

@Composable private fun OverviewSheet(state:ShowcaseState,entries:List<SubscriptionMath.Entry>){
    val shape=RoundedCornerShape(topStart=28.dp,topEnd=28.dp);val sum=remember(entries){SubscriptionMath.summarize(entries)}
    Column(Modifier.fillMaxWidth().padding(horizontal=14.dp).shadow(10.dp,shape,clip=false).clip(shape).background(Brush.verticalGradient(listOf(Color(0xfff7d9cb),Color(0xfff8e7df),Color(0xfff7efeb)))).border(1.dp,Color.White.copy(alpha=.52f),shape).padding(horizontal=16.dp,vertical=10.dp)){
        Box(Modifier.align(Alignment.CenterHorizontally).width(30.dp).height(4.dp).clip(RoundedCornerShape(50)).background(Color(0xffc29486)))
        Row(Modifier.fillMaxWidth().padding(top=11.dp),verticalAlignment=Alignment.Bottom){Column(Modifier.weight(1f)){Text("${state.month.monthValue}月",color=Color(0xff8a6d65),fontSize=11.sp);SampleRichAmount(sum.totalCny,26.sp,dark)};Text("${sum.count} 笔",color=Color(0xff856e68),fontSize=11.sp,modifier=Modifier.padding(bottom=4.dp))}
        if(sum.unconverted>0)Text("另有 ${sum.unconverted} 笔未填写人民币参考金额",Modifier.padding(top=5.dp),color=muted,fontSize=10.sp)
        Spacer(Modifier.height(12.dp));SummarySplit(sum);Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(9.dp)){
            val visible=state.wallets.take(2)
            if(visible.isEmpty())MiniSummary("钱包","+ 添加钱包",Modifier.fillMaxWidth()){state.dialog=ShowcaseDialog.WalletEditor()}
            else repeat(2){i->val wallet=visible.getOrNull(i)
                if(wallet==null)MiniSummary("钱包","+ 添加钱包",Modifier.weight(1f)){state.dialog=ShowcaseDialog.WalletEditor()}
                else SampleWalletCard(wallet.name,SubscriptionMath.amount(wallet.balanceMinor,wallet.currency),wallet.cnyMinor?.takeIf{wallet.currency!="CNY"}?.let{"参考 ${SubscriptionMath.amount(it,"CNY")}"}?:"手动记录的余额",wallet.dark,Modifier.weight(1f),wallet.brand){state.dialog=ShowcaseDialog.WalletEditor(wallet)}
            }
        }
        Spacer(Modifier.height(10.dp));Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(9.dp)){
            MiniSummary("订阅日历","查看本月",Modifier.weight(1f)){state.page=1};MiniSummary("钱包","管理余额",Modifier.weight(1f)){state.page=3}
        }
    }
}

@Composable private fun SummarySplit(sum:SubscriptionMath.Summary){
    Row(Modifier.fillMaxWidth().height(56.dp).clip(RoundedCornerShape(12.dp))){
        Column(Modifier.weight(.4f).fillMaxHeight().background(Color(0xffd9ddf7)).padding(start=12.dp,top=6.dp)){Text("已确认",color=Color(0xff747992),fontSize=10.sp);Text(SubscriptionMath.amount(sum.confirmedCny,"CNY"),color=dark,fontSize=15.sp,fontWeight=FontWeight.SemiBold,maxLines=1,style=TextStyle(fontFeatureSettings="tnum"))}
        Box(Modifier.weight(.6f).fillMaxHeight().background(Color(0xfff7f1ec))){Canvas(Modifier.fillMaxSize()){val gap=5.dp.toPx();var x=-size.height;while(x<size.width){drawLine(Color(0xffbdb8bd).copy(alpha=.28f),Offset(x,size.height),Offset(x+size.height,0f),1.dp.toPx());x+=gap}}
            Column(Modifier.align(Alignment.CenterEnd).padding(end=12.dp),horizontalAlignment=Alignment.End){Text("待确认",color=muted,fontSize=10.sp);Text(SubscriptionMath.amount(sum.pendingCny(),"CNY"),color=dark,fontSize=15.sp,fontWeight=FontWeight.SemiBold,maxLines=1,style=TextStyle(fontFeatureSettings="tnum"))}
        }
    }
}

@Composable private fun CalendarScene(state:ShowcaseState,scroll:androidx.compose.foundation.ScrollState,entries:List<SubscriptionMath.Entry>){
    val selected=entries.filter{it.date.dayOfMonth==state.selectedDay};val sum=remember(entries){SubscriptionMath.summarize(entries)}
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to Color(0xff44474c),.34f to Color(0xff666a70),.63f to Color(0xffdbdadd),1f to Color(0xfff7f5f3)))){
        Column(Modifier.fillMaxSize().statusBarsPadding().verticalScroll(scroll).padding(bottom=102.dp)){
            Row(Modifier.fillMaxWidth().padding(start=18.dp,end=18.dp,top=37.dp),verticalAlignment=Alignment.CenterVertically){
                Text("${state.month.year}年 ${state.month.monthValue}月",Modifier.weight(1f).semantics{heading()},color=white,fontSize=25.sp,fontWeight=FontWeight.Bold)
                MonthButton("上个月","‹"){state.changeMonth(-1)};Spacer(Modifier.width(8.dp));MonthButton("下个月","›"){state.changeMonth(1)}
            }
            Text("${sum.count} 笔",Modifier.padding(start=18.dp,top=19.dp),color=white.copy(alpha=.75f),fontSize=11.sp)
            Row(Modifier.fillMaxWidth().padding(start=18.dp,end=18.dp,top=1.dp),verticalAlignment=Alignment.Bottom){SampleRichAmount(sum.totalCny,34.sp,white,Modifier.weight(1f));Text("待确认 ${SubscriptionMath.amount(sum.pendingCny(),"CNY")}",Modifier.padding(bottom=7.dp),color=white.copy(alpha=.8f),fontSize=11.sp,style=TextStyle(fontFeatureSettings="tnum"))}
            if(sum.unconverted>0)Text("另有 ${sum.unconverted} 笔未换算",Modifier.padding(start=18.dp,top=3.dp),color=white.copy(alpha=.78f),fontSize=11.sp)
            Spacer(Modifier.height(24.dp));SampleCalendar(state,entries);Spacer(Modifier.height(19.dp))
            val date=state.month.atDay(state.selectedDay)
            Row(Modifier.fillMaxWidth().padding(horizontal=18.dp),verticalAlignment=Alignment.CenterVertically){Text("${date.monthValue}月${date.dayOfMonth}日 ${weekday(date)}"+(if(date==state.today)" · 今天" else ""),Modifier.weight(1f),color=dark,fontSize=14.sp,fontWeight=FontWeight.SemiBold)
                if(selected.isNotEmpty())Text(SubscriptionMath.amount(SubscriptionMath.summarize(selected).totalCny,"CNY"),color=muted,fontSize=11.sp)}
            if(selected.isEmpty())Text("这一天没有订阅",Modifier.padding(start=19.dp,top=13.dp),color=Color(0xff6e6d70),fontSize=13.sp)
            else selected.forEach{item->Spacer(Modifier.height(10.dp));SampleReceipt(item,state.wallets,Modifier.padding(horizontal=14.dp)){state.dialog=ShowcaseDialog.Detail(item)}}
            Row(Modifier.fillMaxWidth().padding(start=18.dp,end=18.dp,top=19.dp),verticalAlignment=Alignment.CenterVertically){Text("${state.month.monthValue}月",Modifier.weight(1f),color=dark,fontSize=15.sp,fontWeight=FontWeight.SemiBold);Text("${sum.count} 笔",color=muted,fontSize=11.sp)}
            Text("已确认 ${SubscriptionMath.amount(sum.confirmedCny,"CNY")} · 待确认 ${SubscriptionMath.amount(sum.pendingCny(),"CNY")}",Modifier.fillMaxWidth().padding(top=7.dp),color=muted,fontSize=10.sp,textAlign=TextAlign.Center,style=TextStyle(fontFeatureSettings="tnum"))
            entries.forEach{item->Spacer(Modifier.height(9.dp));SampleReceipt(item,state.wallets,Modifier.padding(horizontal=14.dp)){state.dialog=ShowcaseDialog.Detail(item)}}
        }
    }
}

@Composable private fun MonthButton(description:String,text:String,onClick:()->Unit){Box(Modifier.size(40.dp).clip(RoundedCornerShape(50)).background(Color.White.copy(alpha=.16f)).border(.8.dp,Color.White.copy(alpha=.3f),RoundedCornerShape(50)).clickable(role=Role.Button,onClick=onClick).semantics{contentDescription=description},contentAlignment=Alignment.Center){Text(text,color=white,fontSize=26.sp)}}

@Composable private fun SampleCalendar(state:ShowcaseState,entries:List<SubscriptionMath.Entry>){
    val shape=RoundedCornerShape(25.dp);val days=remember(entries){entries.groupBy{it.date.dayOfMonth}};val month=state.month
    Column(Modifier.fillMaxWidth().padding(horizontal=14.dp).shadow(12.dp,shape,clip=false).clip(shape).background(Brush.verticalGradient(listOf(Color(0xffa5a9af).copy(alpha=.94f),Color(0xffe5e4e5).copy(alpha=.96f)))).border(1.dp,Color.White.copy(alpha=.45f),shape).padding(horizontal=10.dp,vertical=12.dp)){
        Row(Modifier.fillMaxWidth()){listOf("一","二","三","四","五","六","日").forEach{Text(it,Modifier.weight(1f).padding(vertical=3.dp),color=Color(0xff54565b),fontSize=10.sp,textAlign=TextAlign.Center)}}
        val offset=CalendarDateMath.monthOffset(month)
        repeat(CalendarDateMath.monthRows(month)){row->Row(Modifier.fillMaxWidth()){repeat(7){col->val day=row*7+col-offset+1
            if(day !in 1..month.lengthOfMonth())Spacer(Modifier.weight(1f).height(48.dp)) else {val event=days[day]?.firstOrNull()
                Box(Modifier.weight(1f).height(48.dp).padding(horizontal=2.dp,vertical=2.dp).clip(RoundedCornerShape(13.dp)).clickable(role=Role.RadioButton){state.selectedDay=day}.semantics{contentDescription="${month.monthValue}月${day}日"+(if(event!=null)"，${days[day]?.size} 笔订阅" else "，无订阅");selected=day==state.selectedDay},contentAlignment=Alignment.Center){
                    if(event==null)Box(Modifier.fillMaxSize().padding(bottom=3.dp).clip(RoundedCornerShape(12.dp)).background(Color.White.copy(alpha=.37f)),contentAlignment=Alignment.Center){Text(day.toString(),color=Color(0xff4d4e52),fontSize=12.sp,style=TextStyle(fontFeatureSettings="tnum"))} else ShowcaseBrand(event.plan.brand,38.dp,Modifier.padding(bottom=3.dp))
                    if(day==state.selectedDay)Box(Modifier.align(Alignment.BottomCenter).padding(bottom=1.dp).width(17.dp).height(3.dp).clip(RoundedCornerShape(50)).background(rose))
                }
            }
        }}}
    }
}
internal fun weekday(date:LocalDate):String=listOf("周一","周二","周三","周四","周五","周六","周日")[date.dayOfWeek.value-1]
