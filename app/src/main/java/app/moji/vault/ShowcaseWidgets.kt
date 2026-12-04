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
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

private val ink = Color(0xff1e1e21)
private val secondary = Color(0xff77767a)
private val accent = Color(0xff087feb)

@Composable
internal fun SampleRichAmount(cents: Int, size: TextUnit, color: Color, modifier: Modifier = Modifier) {
    val amount=ShowcaseSample.amount(cents)
    val dot=amount.lastIndexOf('.')
    val formatted=buildAnnotatedString {
        withStyle(SpanStyle(fontSize=size*.55f,fontWeight=FontWeight.Medium)){append("¥")}
        withStyle(SpanStyle(fontSize=size,fontWeight=FontWeight.Bold)){append(amount.substring(1,if(dot<0)amount.length else dot))}
        if(dot>=0)withStyle(SpanStyle(fontSize=size*.55f,fontWeight=FontWeight.SemiBold)){append(amount.substring(dot))}
    }
    Text(formatted,modifier=modifier,color=color,maxLines=1,style=TextStyle(fontFeatureSettings="tnum"))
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
internal fun SampleWalletCard(title: String, amount: String, caption: String, dark: Boolean, modifier: Modifier, action: () -> Unit) {
    val shape=RoundedCornerShape(20.dp)
    val colors=if(dark) listOf(Color(0xff3159a2),Color(0xff173a80)) else listOf(Color(0xffe4f0f5),Color(0xffded8ee))
    val fg=if(dark)Color.White else ink
    Column(modifier.heightIn(min=120.dp).shadow(4.dp,shape,clip=false).clip(shape).background(Brush.linearGradient(colors))
        .clickable(role=Role.Button,onClick=action).padding(horizontal=12.dp,vertical=12.dp)) {
        Row(verticalAlignment=Alignment.CenterVertically) {
            if(dark) Box(Modifier.size(22.dp).clip(RoundedCornerShape(50)).background(Color.White.copy(alpha=.78f)),contentAlignment=Alignment.Center) {
                Canvas(Modifier.size(15.dp)){drawCircle(Color(0xff7487aa),style=Stroke(2.dp.toPx()));drawCircle(Color(0xffb6c8df),radius=size.width*.23f)}
            } else ShowcaseBrand("appstore",24.dp)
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
internal fun SampleReceipt(item: ShowcaseSample.Item, modifier: Modifier = Modifier, action: () -> Unit) {
    val shape=remember { ShowcaseReceiptShape() }
    Box(modifier.fillMaxWidth().heightIn(min=72.dp).shadow(5.dp,shape,clip=false).clip(shape)
        .background(Brush.horizontalGradient(listOf(Color(0xfffaf9f7),Color(0xffe9e9ed))))
        .border(.8.dp,Color.White.copy(alpha=.8f),shape).clickable(role=Role.Button,onClick=action)
        .semantics(mergeDescendants=true) { contentDescription="${item.name}，12月${item.day}日，${ShowcaseSample.amount(item.cents)}，示例详情" }) {
        Canvas(Modifier.matchParentSize()) {
            val x=size.width*.70f;val gap=5.dp.toPx();var y=5.dp.toPx()
            while(y<size.height-5.dp.toPx()){
                drawLine(Color.White.copy(alpha=.8f),Offset(x,y),Offset(x,(y+gap*.5f).coerceAtMost(size.height)),1.dp.toPx());y+=gap
            }
        }
        Row(Modifier.fillMaxWidth().heightIn(min=72.dp).padding(horizontal=11.dp,vertical=8.dp),verticalAlignment=Alignment.CenterVertically) {
            ShowcaseBrand(item.brand,40.dp)
            Column(Modifier.weight(1f).padding(start=9.dp,end=5.dp)) {
                Text(item.name,color=ink,fontSize=13.sp,fontWeight=FontWeight.SemiBold,maxLines=1,overflow=TextOverflow.Ellipsis)
                Row(verticalAlignment=Alignment.CenterVertically) {
                    Text("12月${item.day}日 ${weekday(item.day)}",color=secondary,fontSize=10.sp,maxLines=1,style=TextStyle(fontFeatureSettings="tnum"))
                    if(item.account.isNotEmpty()) {
                        Spacer(Modifier.width(4.dp))
                        Box(Modifier.size(12.dp).clip(RoundedCornerShape(50)).background(Color(0xff2394ef)),contentAlignment=Alignment.Center) {
                            Image(painterResource(R.drawable.sample_brand_appstore),null,Modifier.size(8.dp),colorFilter=ColorFilter.tint(Color.White))
                        }
                        Text(item.account,Modifier.padding(start=3.dp).widthIn(max=48.dp),color=secondary,fontSize=9.sp,
                            maxLines=1,overflow=TextOverflow.Ellipsis)
                    }
                }
            }
            if(item.paid) Box(Modifier.size(32.dp).graphicsLayer { rotationZ=-11f }.clip(RoundedCornerShape(50))
                .border(.8.dp,Color(0xffb79090),RoundedCornerShape(50)),contentAlignment=Alignment.Center) {
                Text("已扣",color=Color(0xffa57d7d),fontSize=9.sp)
            }
            Column(Modifier.width(96.dp),horizontalAlignment=Alignment.CenterHorizontally) {
                Text(ShowcaseSample.amount(item.cents),color=ink,fontSize=17.sp,fontWeight=FontWeight.SemiBold,maxLines=1,
                    style=TextStyle(fontFeatureSettings="tnum"))
                if(item.foreign.isNotBlank()) Text(item.foreign,color=secondary,fontSize=10.sp,style=TextStyle(fontFeatureSettings="tnum"))
                else if(!item.active) Text("已停用",color=secondary,fontSize=10.sp)
            }
        }
    }
}

@Composable
internal fun SampleReport(state: ShowcaseState) {
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xff565a63),Color(0xffeeeded))))) {
        Column(Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState()).padding(start=18.dp,end=18.dp,top=17.dp,bottom=110.dp)) {
            Text("报告",Modifier.semantics{heading()},color=Color.White,fontSize=26.sp,fontWeight=FontWeight.Bold)
            Text("12月 · 示例统计",Modifier.padding(top=5.dp),color=Color.White.copy(alpha=.74f),fontSize=12.sp)
            Column(Modifier.fillMaxWidth().padding(top=22.dp).clip(RoundedCornerShape(23.dp)).background(Color.White.copy(alpha=.91f)).padding(18.dp)) {
                Text("本月总额",color=secondary,fontSize=12.sp)
                Text(ShowcaseSample.amount(ShowcaseSample.total()),Modifier.padding(top=5.dp),color=ink,fontSize=30.sp,fontWeight=FontWeight.Bold,
                    style=TextStyle(fontFeatureSettings="tnum"))
                Spacer(Modifier.height(18.dp))
                ReportBar("已扣",ShowcaseSample.amount(ShowcaseSample.paid()),ShowcaseSample.paid().toFloat()/ShowcaseSample.total(),Color(0xff8baee9))
                Spacer(Modifier.height(14.dp))
                ReportBar("待扣",ShowcaseSample.amount(ShowcaseSample.pending()),ShowcaseSample.pending().toFloat()/ShowcaseSample.total(),Color(0xffe5a286))
            }
            Text("应用",Modifier.padding(top=24.dp,bottom=10.dp),color=ink,fontSize=16.sp,fontWeight=FontWeight.SemiBold)
            ShowcaseSample.ITEMS.filter{it.active}.sortedByDescending{it.cents}.take(5).forEach { item ->
                SampleReceipt(item,Modifier.padding(bottom=8.dp)) { state.dialog=ShowcaseDialog.Detail(item) }
            }
        }
    }
}

@Composable
private fun ReportBar(label: String, value: String, fraction: Float, color: Color) {
    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
        Text(label,Modifier.weight(1f),color=secondary,fontSize=13.sp)
        Text(value,color=ink,fontSize=13.sp,fontWeight=FontWeight.SemiBold)
    }
    Box(Modifier.fillMaxWidth().padding(top=6.dp).height(6.dp).clip(RoundedCornerShape(50)).background(Color(0xffeeeeef))) {
        Box(Modifier.fillMaxWidth(fraction.coerceIn(0f,1f)).fillMaxHeight().clip(RoundedCornerShape(50)).background(color))
    }
}

@Composable
internal fun SampleWallet(state: ShowcaseState) {
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xff794b3d),Color(0xfff5dfd6))))) {
        Column(Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState()).padding(start=18.dp,end=18.dp,top=17.dp,bottom=110.dp)) {
            Text("钱包",Modifier.semantics{heading()},color=Color.White,fontSize=26.sp,fontWeight=FontWeight.Bold)
            Text("示例账户",Modifier.padding(top=5.dp,bottom=22.dp),color=Color.White.copy(alpha=.76f),fontSize=12.sp)
            SampleWalletCard("Plasma 卡","$69.05","¥460.91，12月10日不足",true,Modifier.fillMaxWidth()) { state.dialog=ShowcaseDialog.Info }
            Spacer(Modifier.height(12.dp))
            SampleWalletCard("美国区","-$133.03","-¥887.97",false,Modifier.fillMaxWidth()) { state.dialog=ShowcaseDialog.Info }
        }
    }
}

@Composable
internal fun ShowcaseDialogContent(state: ShowcaseState, dialog: ShowcaseDialog) {
    Dialog(onDismissRequest={state.dialog=null},properties=DialogProperties(usePlatformDefaultWidth=false)) {
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha=.36f)).clickable { state.dialog=null }) {
            Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding().imePadding()
                .clip(RoundedCornerShape(topStart=26.dp,topEnd=26.dp)).background(Color(0xfff8f5f3))
                .clickable(indication=null,interactionSource=remember{androidx.compose.foundation.interaction.MutableInteractionSource()}){}
                .padding(start=20.dp,end=20.dp,top=12.dp,bottom=22.dp)) {
                Box(Modifier.align(Alignment.CenterHorizontally).width(32.dp).height(4.dp).clip(RoundedCornerShape(50)).background(Color(0xffc4bebc)))
                when(dialog) {
                    is ShowcaseDialog.Detail -> SampleDetail(dialog.item)
                    ShowcaseDialog.Info -> {
                        Text("视觉样例",Modifier.padding(top=19.dp),color=ink,fontSize=20.sp,fontWeight=FontWeight.Bold)
                        Text("这里的项目和金额仅用于展示，不会写入记录或产生扣费。",Modifier.padding(top=9.dp),color=secondary,fontSize=14.sp,lineHeight=21.sp)
                    }
                    ShowcaseDialog.Search -> SampleSearch(state)
                }
                Box(Modifier.fillMaxWidth().padding(top=18.dp).heightIn(min=48.dp).clip(RoundedCornerShape(14.dp))
                    .background(Color(0xffe9e5e2)).clickable(role=Role.Button){state.dialog=null},contentAlignment=Alignment.Center) {
                    Text("关闭",color=ink,fontSize=15.sp,fontWeight=FontWeight.Medium)
                }
            }
        }
    }
}

@Composable private fun SampleDetail(item: ShowcaseSample.Item) {
    Row(Modifier.fillMaxWidth().padding(top=20.dp),verticalAlignment=Alignment.CenterVertically) {
        ShowcaseBrand(item.brand,52.dp)
        Column(Modifier.weight(1f).padding(start=12.dp)) {
            Text(item.name,color=ink,fontSize=18.sp,fontWeight=FontWeight.SemiBold,maxLines=2,overflow=TextOverflow.Ellipsis)
            Text("12月${item.day}日 ${weekday(item.day)} · 样例",Modifier.padding(top=4.dp),color=secondary,fontSize=12.sp)
        }
    }
    Text(ShowcaseSample.amount(item.cents),Modifier.padding(top=20.dp),color=ink,fontSize=29.sp,fontWeight=FontWeight.Bold,
        style=TextStyle(fontFeatureSettings="tnum"))
    if(item.foreign.isNotBlank())Text(item.foreign,Modifier.padding(top=3.dp),color=secondary,fontSize=14.sp)
    Text(if(!item.active)"已停用" else if(item.paid)"已扣 · 示例" else "待扣 · 示例",Modifier.padding(top=12.dp),color=secondary,fontSize=13.sp)
}

@Composable private fun SampleSearch(state: ShowcaseState) {
    var query by remember { mutableStateOf("") }
    Text("搜索示例",Modifier.padding(top=18.dp),color=ink,fontSize=20.sp,fontWeight=FontWeight.Bold)
    BasicTextField(value=query,onValueChange={query=it.take(80)},singleLine=true,
        textStyle=TextStyle(color=ink,fontSize=16.sp),cursorBrush=SolidColor(accent),
        modifier=Modifier.fillMaxWidth().padding(top=12.dp).clip(RoundedCornerShape(14.dp)).background(Color(0xffeae8e7)).padding(14.dp)
            .semantics { contentDescription="搜索示例项目" },
        decorationBox={inner -> Box { if(query.isEmpty())Text("搜索项目",color=secondary,fontSize=15.sp);inner() }})
    Column(Modifier.fillMaxWidth().heightIn(max=280.dp).verticalScroll(rememberScrollState()).padding(top=10.dp)) {
        val matches=ShowcaseSample.ITEMS.filter{it.active&&it.name.contains(query,ignoreCase=true)}.take(8)
        if(matches.isEmpty())Text("没有匹配的示例",Modifier.padding(vertical=12.dp),color=secondary,fontSize=13.sp)
        matches.forEach { item ->
            Row(Modifier.fillMaxWidth().heightIn(min=48.dp).clickable { state.dialog=ShowcaseDialog.Detail(item) },verticalAlignment=Alignment.CenterVertically) {
                ShowcaseBrand(item.brand,30.dp);Text(item.name,Modifier.weight(1f).padding(start=10.dp),color=ink,fontSize=14.sp,maxLines=1,overflow=TextOverflow.Ellipsis)
                Text(ShowcaseSample.amount(item.cents),color=secondary,fontSize=12.sp)
            }
        }
    }
}
