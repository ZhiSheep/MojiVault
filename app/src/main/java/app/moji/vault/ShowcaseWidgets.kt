package app.moji.vault

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

private val ink = Color(0xff1e1e21)
private val secondary = Color(0xff77767a)
private val accent = Color(0xff087feb)

@Composable
internal fun SampleRichAmount(cents: Long, size: TextUnit, color: Color, modifier: Modifier = Modifier) {
    val amount=SubscriptionMath.amount(cents,"CNY")
    val dot=amount.lastIndexOf('.')
    val formatted=buildAnnotatedString {
        withStyle(SpanStyle(fontSize=size*.55f,fontWeight=FontWeight.Medium)){append("¥")}
        withStyle(SpanStyle(fontSize=size,fontWeight=FontWeight.Bold)){append(amount.substring(1,if(dot<0)amount.length else dot))}
        if(dot>=0)withStyle(SpanStyle(fontSize=size*.55f,fontWeight=FontWeight.SemiBold)){append(amount.substring(dot))}
    }
    val direction = numberAscending(cents)
    val style = TextStyle(color = color, fontFeatureSettings = "tnum")
    val measure = rememberTextMeasurer()
    BoxWithConstraints(modifier) {
        if (!Motion.enabled() || dot < 1 || cents < 0 ||
            measure.measure(formatted, style, maxLines = 1).size.width + amount.length > constraints.maxWidth) {
            Text(formatted, maxLines = 1, style = style, overflow = TextOverflow.Ellipsis)
        } else Row(Modifier.clearAndSetSemantics { contentDescription = amount }) {
            Text("¥", Modifier.alignByBaseline(), style = style, fontSize = size*.55f, fontWeight = FontWeight.Medium)
            RollingDigits(amount.substring(1,dot), style.copy(fontSize=size, fontWeight=FontWeight.Bold),
                true, direction, Modifier.alignByBaseline())
            RollingDigits(amount.substring(dot), style.copy(fontSize=size*.55f, fontWeight=FontWeight.SemiBold),
                true, direction, Modifier.alignByBaseline())
        }
    }
}

@Composable
internal fun SampleCircleAction(description: String, icon: String, action: () -> Unit) {
    val shape=RoundedCornerShape(50)
    Box(Modifier.size(42.dp).clip(shape).background(Color.White.copy(alpha=.14f))
        .border(.8.dp,Color.White.copy(alpha=.3f),shape).clickable(role=Role.Button,onClick=action)
        .semantics { contentDescription=description },contentAlignment=Alignment.Center) {
        if(icon=="plus") Image(painterResource(R.drawable.phosphor_plus),null,Modifier.size(20.dp),colorFilter=ColorFilter.tint(Color.White))
        else Canvas(Modifier.size(22.dp)) {
            val w=size.width;val h=size.height;val stroke=1.5.dp.toPx()
            drawRoundRect(Color.White.copy(alpha=.95f),topLeft=Offset(w*.19f,h*.32f),size=androidx.compose.ui.geometry.Size(w*.62f,h*.45f),
                cornerRadius=CornerRadius(w*.12f),style=Stroke(stroke))
            drawLine(Color.White,Offset(w*.5f,h*.32f),Offset(w*.5f,h*.18f),stroke,cap=StrokeCap.Round)
            drawCircle(Color.White,radius=w*.045f,center=Offset(w*.5f,h*.15f))
            drawCircle(Color.White,radius=w*.045f,center=Offset(w*.38f,h*.52f))
            drawCircle(Color.White,radius=w*.045f,center=Offset(w*.62f,h*.52f))
        }
    }
}

@Composable
internal fun SampleWalletCard(title: String, amount: String, caption: String, dark: Boolean, modifier: Modifier, brand: String = "appstore", action: () -> Unit) {
    val shape=RoundedCornerShape(20.dp)
    val colors=if(dark) listOf(Color(0xff3159a2),Color(0xff173a80)) else listOf(Color(0xffe4f0f5),Color(0xffded8ee))
    val fg=if(dark)Color.White else ink
    Column(modifier.heightIn(min=120.dp).shadow(4.dp,shape,clip=false).clip(shape).background(Brush.linearGradient(colors))
        .clickable(role=Role.Button,onClick=action).padding(horizontal=12.dp,vertical=12.dp)) {
        Row(verticalAlignment=Alignment.CenterVertically) {
            ShowcaseBrand(brand,24.dp)
            Spacer(Modifier.width(6.dp));Text(title,color=fg,fontSize=13.sp,fontWeight=FontWeight.SemiBold,maxLines=1,overflow=TextOverflow.Ellipsis)
        }
        Spacer(Modifier.height(20.dp))
        Text(amount,color=fg,fontSize=17.sp,fontWeight=FontWeight.SemiBold,maxLines=1,style=TextStyle(fontFeatureSettings="tnum"))
        Text(caption,Modifier.padding(top=3.dp),color=fg.copy(alpha=.64f),fontSize=10.sp,maxLines=1,overflow=TextOverflow.Ellipsis)
    }
}

@Composable
internal fun MiniSummary(title: String, value: String, modifier: Modifier, action: () -> Unit) {
    val shape=RoundedCornerShape(18.dp)
    Column(modifier.heightIn(min=68.dp).clip(shape).background(Color.White.copy(alpha=.77f))
        .clickable(role=Role.Button,onClick=action).padding(12.dp)) {
        Text(title,color=secondary,fontSize=11.sp)
        Text(value,Modifier.padding(top=6.dp),color=ink,fontSize=14.sp,fontWeight=FontWeight.SemiBold,maxLines=1)
    }
}

@Composable
internal fun SampleReceipt(item:SubscriptionMath.Entry,wallets:List<SubscriptionMath.Wallet>,modifier:Modifier=Modifier,action:()->Unit) {
    val shape=remember{ShowcaseReceiptShape()};val wallet=wallets.firstOrNull{it.id==item.plan.walletId}
    Box(modifier.fillMaxWidth().heightIn(min=72.dp).shadow(5.dp,shape,clip=false).clip(shape)
        .background(Brush.horizontalGradient(listOf(Color(0xfffaf9f7),Color(0xffe9e9ed))))
        .border(.8.dp,Color.White.copy(alpha=.8f),shape).clickable(role=Role.Button,onClick=action)
        .semantics(mergeDescendants=true){contentDescription="${item.plan.name}，${item.date}，${SubscriptionMath.amount(item.amountMinor,item.currency)}，${if(item.paid)"已确认" else "待确认"}"}) {
        Canvas(Modifier.matchParentSize()){val x=size.width*.70f;val gap=5.dp.toPx();var y=5.dp.toPx();while(y<size.height-5.dp.toPx()){drawLine(Color.White.copy(alpha=.8f),Offset(x,y),Offset(x,(y+gap*.5f).coerceAtMost(size.height)),1.dp.toPx());y+=gap}}
        Row(Modifier.fillMaxWidth().heightIn(min=72.dp).padding(horizontal=11.dp,vertical=8.dp),verticalAlignment=Alignment.CenterVertically){
            ShowcaseBrand(item.plan.brand,40.dp)
            Column(Modifier.weight(1f).padding(start=9.dp,end=5.dp)) {
                Text(item.plan.name,color=ink,fontSize=13.sp,fontWeight=FontWeight.SemiBold,maxLines=1,overflow=TextOverflow.Ellipsis)
                Row(verticalAlignment=Alignment.CenterVertically){Text("${item.date.monthValue}月${item.date.dayOfMonth}日 ${weekday(item.date)}",color=secondary,fontSize=10.sp,maxLines=1,style=TextStyle(fontFeatureSettings="tnum"))
                    if(wallet!=null){Spacer(Modifier.width(4.dp));ShowcaseBrand(wallet.brand,12.dp);Text(wallet.name,Modifier.padding(start=3.dp).widthIn(max=48.dp),color=secondary,fontSize=9.sp,maxLines=1,overflow=TextOverflow.Ellipsis)}
                }
            }
            if(item.paid)Box(Modifier.size(32.dp).graphicsLayer{rotationZ=-11f}.clip(RoundedCornerShape(50)).border(.8.dp,Color(0xffb79090),RoundedCornerShape(50)),contentAlignment=Alignment.Center){Text("已确认",color=Color(0xffa57d7d),fontSize=8.sp)}
            Column(Modifier.width(96.dp),horizontalAlignment=Alignment.CenterHorizontally){
                Text(item.cnyMinor?.let{SubscriptionMath.amount(it,"CNY")}?:SubscriptionMath.amount(item.amountMinor,item.currency),color=ink,fontSize=16.sp,fontWeight=FontWeight.SemiBold,maxLines=1,style=TextStyle(fontFeatureSettings="tnum"))
                if(item.currency!="CNY"&&item.cnyMinor!=null)Text(SubscriptionMath.amount(item.amountMinor,item.currency),color=secondary,fontSize=10.sp,style=TextStyle(fontFeatureSettings="tnum"))
                else if(item.currency!="CNY")Text("未换算",color=secondary,fontSize=10.sp)
            }
        }
    }
}

@Composable internal fun SampleReport(state:ShowcaseState,entries:List<SubscriptionMath.Entry>){
    val sum=remember(entries){SubscriptionMath.summarize(entries)}
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xff565a63),Color(0xffeeeded))))){
        Column(Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState()).padding(start=18.dp,end=18.dp,top=17.dp,bottom=110.dp)){
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){Column(Modifier.weight(1f)){Text("报告",Modifier.semantics{heading()},color=Color.White,fontSize=26.sp,fontWeight=FontWeight.Bold);Text("${state.month.year}年${state.month.monthValue}月",Modifier.padding(top=5.dp),color=Color.White.copy(alpha=.74f),fontSize=12.sp)}
                Text("‹",Modifier.clip(RoundedCornerShape(50)).clickable{state.changeMonth(-1)}.padding(horizontal=12.dp),color=Color.White,fontSize=25.sp);Text("›",Modifier.clip(RoundedCornerShape(50)).clickable{state.changeMonth(1)}.padding(horizontal=12.dp),color=Color.White,fontSize=25.sp)}
            Column(Modifier.fillMaxWidth().padding(top=22.dp).clip(RoundedCornerShape(23.dp)).background(Color.White.copy(alpha=.91f)).padding(18.dp)){
                Text("本月参考总额",color=secondary,fontSize=12.sp);Text(SubscriptionMath.amount(sum.totalCny,"CNY"),Modifier.padding(top=5.dp),color=ink,fontSize=30.sp,fontWeight=FontWeight.Bold,style=TextStyle(fontFeatureSettings="tnum"))
                if(sum.unconverted>0)Text("另有 ${sum.unconverted} 笔未换算",Modifier.padding(top=5.dp),color=secondary,fontSize=11.sp)
                Spacer(Modifier.height(18.dp));val total=sum.totalCny.coerceAtLeast(1).toFloat()
                ReportBar("已确认",SubscriptionMath.amount(sum.confirmedCny,"CNY"),sum.confirmedCny/total,Color(0xff8baee9));Spacer(Modifier.height(14.dp))
                ReportBar("待确认",SubscriptionMath.amount(sum.pendingCny(),"CNY"),sum.pendingCny()/total,Color(0xffe5a286))
            }
            AnnualReport(state)
            Text("本月订阅",Modifier.padding(top=24.dp,bottom=10.dp),color=ink,fontSize=16.sp,fontWeight=FontWeight.SemiBold)
            if(entries.isEmpty())Text("这个月还没有记录",color=secondary,fontSize=13.sp)
            entries.sortedByDescending{it.cnyMinor?:0L}.forEach{item->SampleReceipt(item,state.wallets,Modifier.padding(bottom=8.dp)){state.dialog=ShowcaseDialog.Detail(item)}}
        }
    }
}
@Composable private fun ReportBar(label:String,value:String,fraction:Float,color:Color){
    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){Text(label,Modifier.weight(1f),color=secondary,fontSize=13.sp);Text(value,color=ink,fontSize=13.sp,fontWeight=FontWeight.SemiBold)}
    Box(Modifier.fillMaxWidth().padding(top=6.dp).height(6.dp).clip(RoundedCornerShape(50)).background(Color(0xffeeeeef))){Box(Modifier.fillMaxWidth(fraction.coerceIn(0f,1f)).fillMaxHeight().clip(RoundedCornerShape(50)).background(color))}
}
@Composable internal fun SampleWallet(state:ShowcaseState){
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xff794b3d),Color(0xfff5dfd6))))){
        Column(Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState()).padding(start=18.dp,end=18.dp,top=17.dp,bottom=110.dp)){
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){Column(Modifier.weight(1f)){Text("钱包",Modifier.semantics{heading()},color=Color.White,fontSize=26.sp,fontWeight=FontWeight.Bold);Text("余额由你手动记录",Modifier.padding(top=5.dp,bottom=22.dp),color=Color.White.copy(alpha=.76f),fontSize=12.sp)};SampleCircleAction("添加钱包","plus"){state.dialog=ShowcaseDialog.WalletEditor()}}
            if(state.wallets.isEmpty())Text("添加钱包，记录订阅使用的账户",color=Color.White.copy(alpha=.88f),fontSize=14.sp)
            state.wallets.forEach{w->SampleWalletCard(w.name,SubscriptionMath.amount(w.balanceMinor,w.currency),w.cnyMinor?.takeIf{w.currency!="CNY"}?.let{"参考 ${SubscriptionMath.amount(it,"CNY")}"}?:"手动记录的余额",w.dark,Modifier.fillMaxWidth(),w.brand){state.dialog=ShowcaseDialog.WalletEditor(w)};Spacer(Modifier.height(12.dp))}
        }
    }
}

@Composable private fun AnnualReport(state:ShowcaseState){
    val year=state.month.year
    val chart=androidx.compose.runtime.produceState<List<SubscriptionMath.Summary>>(emptyList(),year,state.plans,state.payments){
        val plans=state.plans
        val payments=state.payments
        value=kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default){
            (1..12).map{month->SubscriptionMath.summarize(SubscriptionMath.inMonth(plans,payments,java.time.YearMonth.of(year,month)))}
        }
    }.value
    if(chart.size!=12)return
    Column(Modifier.fillMaxWidth().padding(top=14.dp).clip(RoundedCornerShape(23.dp)).background(Color.White.copy(alpha=.91f)).padding(18.dp)){
        val total=chart.sumOf{it.totalCny}
        val missing=chart.sumOf{it.unconverted}
        Text("${year} 年预计总额 · 含已确认",color=secondary,fontSize=12.sp)
        SampleRichAmount(total,26.sp,ink)
        val peak=chart.maxOf{it.totalCny}.coerceAtLeast(1L)
        Row(Modifier.fillMaxWidth().padding(top=12.dp),horizontalArrangement=Arrangement.spacedBy(3.dp)){
            chart.forEachIndexed{index,sum->
                val focused=index+1==state.month.monthValue
                Column(Modifier.weight(1f).clickable(enabled=!state.busy){
                    state.changeMonth((index+1-state.month.monthValue).toLong())
                }.semantics{contentDescription="${index+1} 月 "+SubscriptionMath.amount(sum.totalCny,"CNY")},horizontalAlignment=Alignment.CenterHorizontally){
                    Box(Modifier.fillMaxWidth().height(58.dp),contentAlignment=Alignment.BottomCenter){
                        Spacer(Modifier.fillMaxWidth(.72f).height((2+56*sum.totalCny.toFloat()/peak).dp)
                            .background(if(focused)Color(0xff496bbe) else Color(0xffccd6ea),RoundedCornerShape(4.dp)))
                    }
                    Text((index+1).toString(),color=if(focused)ink else secondary,fontSize=10.sp)
                }
            }
        }
        Text("已确认 "+SubscriptionMath.amount(chart.sumOf{it.confirmedCny},"CNY")+
            if(missing>0)" · ${missing} 笔未换算" else "",Modifier.padding(top=9.dp),color=secondary,fontSize=12.sp)
    }
}
