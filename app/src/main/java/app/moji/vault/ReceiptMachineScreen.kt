package app.moji.vault

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val RECEIPT_DAY=DateTimeFormatter.ofPattern("yyyy 年 M 月 d 日",Locale.CHINA)
private val RECEIPT_SHORT_DAY=DateTimeFormatter.ofPattern("MM/dd  EEE",Locale.CHINA)
private val RECEIPT_TIME=DateTimeFormatter.ofPattern("HH:mm",Locale.ROOT)

@Composable
internal fun ReceiptMachineScreen(owner:ReceiptMachineActivity) {
    val c=MojiTheme.colors
    val doc=owner.document
    val image by produceState<Bitmap?>(initialValue=null,doc?.id) {
        value=doc?.let { snapshot -> withContext(Dispatchers.Default) { runCatching { ReceiptRenderer.render(snapshot) }.getOrNull() } }
    }
    Column(Modifier.fillMaxSize().background(c.background).verticalScroll(rememberScrollState())
        .padding(start=18.dp,end=18.dp,bottom=28.dp)) {
        Row(Modifier.fillMaxWidth().heightIn(min=60.dp),verticalAlignment=Alignment.CenterVertically) {
            WorkspaceHeadingMark()
            Text("小票机",Modifier.weight(1f).semantics { heading() },color=MojiTheme.titleColor,fontSize=21.sp,fontWeight=MojiTheme.titleWeight)
            SmallAction("小票箱",R.drawable.lucide_history,{owner.openHistory()},enabled=!owner.working)
        }
        Spacer(Modifier.height(10.dp))
        ReceiptPrinter(owner)
        ReceiptStage(doc,image,owner.animatePrint,owner.recentReceipts.size,{owner.openHistory()}) { owner.previewOpen=true }
        if(doc!=null) {
            Spacer(Modifier.height(15.dp))
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                ActionButton("查看小票",Modifier.weight(1f),false,!owner.working) { owner.previewOpen=true }
                ActionButton("保存图片",Modifier.weight(1f),true,!owner.working) { owner.export() }
            }
        }
    }
    if(owner.selectOpen) SelectionSheet(owner)
    if(owner.historyOpen) HistorySheet(owner)
    if(owner.previewOpen&&doc!=null) ReceiptPreview(doc,image,{owner.previewOpen=false},{owner.export()})
}

@Composable
private fun ReceiptPrinter(owner:ReceiptMachineActivity) {
    val ink=Color(0xff272724)
    val muted=Color(0xff70706b)
    val count=owner.selected.size
    val shape=RoundedCornerShape(22.dp)
    Column(Modifier.fillMaxWidth().shadow(10.dp,shape,ambientColor=Color.Black.copy(alpha=.14f),spotColor=Color.Black.copy(alpha=.18f))
        .clip(shape).background(Brush.verticalGradient(listOf(Color(0xfff0efeb),Color(0xffd8d7d2))))
        .border(1.dp,Color(0xffbab9b3),shape)
        .padding(start=13.dp,end=13.dp,top=12.dp,bottom=11.dp)) {
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
            PrinterMark(ink)
            Spacer(Modifier.weight(1f))
            Box(Modifier.size(6.dp).clip(RoundedCornerShape(50))
                .background(if(owner.loading||owner.working)Color(0xffc18e56) else Color(0xff76a58b)))
            Spacer(Modifier.width(5.dp))
        }
        Spacer(Modifier.height(11.dp))
        val screenShape=RoundedCornerShape(12.dp)
        Row(Modifier.fillMaxWidth().clip(screenShape)
            .background(Brush.verticalGradient(listOf(Color(0xffc1c1bb),Color(0xffd2d2cc))))
            .border(1.dp,Color(0xffb4b4ad),screenShape)
            .clickable { owner.chooseDate() }.padding(start=12.dp,end=11.dp,top=9.dp,bottom=8.dp),
            verticalAlignment=Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(owner.day.format(RECEIPT_SHORT_DAY),color=ink,fontSize=11.sp,fontWeight=FontWeight.SemiBold)
                Spacer(Modifier.height(3.dp))
                val message=when {
                    owner.loading -> "正在整理当天记录…"
                    owner.error.isNotEmpty() -> "记录暂时无法读取"
                    count==0 -> "选择这一天想留下的记录"
                    else -> "已选择 $count 条记录 · 轻点更换日期"
                }
                Text(message,color=Color(0xff595a55),fontSize=11.sp,maxLines=1,overflow=TextOverflow.Ellipsis)
                Spacer(Modifier.height(3.dp))
                Text(if(owner.paper==1)"牛皮纸  ·  点击切换日期" else "白纸  ·  点击切换日期",color=muted,fontSize=10.sp,maxLines=1)
            }
            PrinterPixels(Modifier.size(24.dp),owner.loading||owner.working)
        }
        Spacer(Modifier.height(6.dp))
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
            Row(Modifier.clip(RoundedCornerShape(10.dp)).background(Color(0xffbcbcb6))
                .border(1.dp,Color(0xffaaa9a3),RoundedCornerShape(10.dp)).padding(horizontal=1.dp),
                verticalAlignment=Alignment.CenterVertically) {
                PrinterKey("日期",R.drawable.koboyo_calendar_days,ink) { owner.chooseDate() }
                PrinterKey("选择记录",R.drawable.moji_receipt,ink) { owner.selectOpen=true }
                PrinterKey("选择照片",R.drawable.koboyo_images,ink) { owner.pickPhotos() }
                PrinterKey("生成小票",R.drawable.koboyo_check,ink) {
                    if(count in 1..ReceiptStore.MAX_ITEMS&&!owner.loading&&!owner.working)owner.printReceipt() else owner.selectOpen=true
                }
            }
            Spacer(Modifier.weight(1f))
            Row(Modifier.height(48.dp).semantics { contentDescription=if(owner.paper==0)"当前白纸，切换牛皮纸" else "当前牛皮纸，切换白纸" }
                .clickable { owner.setPaper(if(owner.paper==0)1 else 0) },verticalAlignment=Alignment.CenterVertically) {
                Image(painterResource(R.drawable.lucide_palette),null,Modifier.size(14.dp),colorFilter=ColorFilter.tint(muted))
                Spacer(Modifier.width(4.dp))
                Box(Modifier.size(width=42.dp,height=23.dp).clip(RoundedCornerShape(50))
                    .background(Brush.horizontalGradient(listOf(Color(0xffa67548),Color(0xffe0c495),Color(0xffe9ebe6))))
                    .border(1.dp,Color(0xff898780),RoundedCornerShape(50))) {
                    Box(Modifier.align(if(owner.paper==0)Alignment.CenterEnd else Alignment.CenterStart).padding(2.dp)
                        .size(18.dp).shadow(1.dp,RoundedCornerShape(50)).background(Color(0xfffafaf8),RoundedCornerShape(50)))
                }
            }
        }
        Spacer(Modifier.height(3.dp))
        Box(Modifier.fillMaxWidth().height(9.dp).clip(RoundedCornerShape(50))
            .background(Brush.verticalGradient(listOf(Color(0xff484843),Color(0xff0d0e0d),Color(0xff171817))))
            .border(.5.dp,Color.White.copy(alpha=.55f),RoundedCornerShape(50)))
    }
}

@Composable
private fun PrinterMark(ink:Color) {
    Canvas(Modifier.size(width=27.dp,height=17.dp).semantics { contentDescription="墨记" }) {
        val p=Path().apply {
            moveTo(size.width*.04f,size.height*.58f)
            cubicTo(size.width*.15f,-size.height*.18f,size.width*.45f,size.height*.03f,size.width*.34f,size.height*.46f)
            cubicTo(size.width*.28f,size.height*.70f,size.width*.13f,size.height*.93f,size.width*.10f,size.height*.76f)
            cubicTo(size.width*.06f,size.height*.55f,size.width*.41f,size.height*.19f,size.width*.48f,size.height*.30f)
            cubicTo(size.width*.56f,size.height*.40f,size.width*.38f,size.height*.86f,size.width*.50f,size.height*.79f)
            cubicTo(size.width*.68f,size.height*.67f,size.width*.70f,size.height*.20f,size.width*.84f,size.height*.36f)
            cubicTo(size.width*.98f,size.height*.50f,size.width*.74f,size.height*.94f,size.width*.96f,size.height*.70f)
        }
        drawPath(p,ink,style=Stroke(width=1.5.dp.toPx(),cap=StrokeCap.Round))
    }
}

@Composable
private fun PrinterPixels(modifier:Modifier,working:Boolean) {
    Canvas(modifier) {
        val step=size.width/6f
        for(row in 0..4) for(col in 0..4) {
            val strong=if(working)row==col || row+col==4 else row==4 || col==4 || (row==2&&col in 1..3)
            drawRect(Color(0xff777a71).copy(alpha=if(strong).58f else .15f),
                topLeft=Offset(col*step,row*step),size=androidx.compose.ui.geometry.Size(step*.58f,step*.58f))
        }
    }
}

@Composable
private fun PrinterKey(label:String,icon:Int,ink:Color,action:()->Unit) {
    Box(Modifier.size(width=48.dp,height=48.dp).semantics { contentDescription=label }.clickable(onClick=action),
        contentAlignment=Alignment.Center) {
        Box(Modifier.padding(horizontal=1.dp).fillMaxWidth().height(34.dp).clip(RoundedCornerShape(6.dp))
            .background(Brush.verticalGradient(listOf(Color(0xfffcfbf9),Color(0xffefeeeb))))
            .border(.5.dp,Color(0xffc5c4be),RoundedCornerShape(6.dp)),contentAlignment=Alignment.Center) {
            Image(painterResource(icon),null,Modifier.size(15.dp),colorFilter=ColorFilter.tint(ink.copy(alpha=.8f)))
        }
    }
}

@Composable
private fun ReceiptStage(doc:ReceiptDocument?,image:Bitmap?,animate:Boolean,recentCount:Int,onBox:()->Unit,onPreview:()->Unit) {
    val outer=Color(0xffa97d57)
    val inner=Color(0xffc99d73)
    BoxWithConstraints(Modifier.fillMaxWidth().height(400.dp).clipToBounds(),contentAlignment=Alignment.BottomCenter) {
        val boxSize=minOf(maxWidth-16.dp,320.dp)
        Box(Modifier.size(boxSize).shadow(12.dp,RoundedCornerShape(4.dp)).background(
            Brush.linearGradient(listOf(Color(0xffc79a70),outer,Color(0xff8b6547)))),contentAlignment=Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                val edge=size.width*.085f
                drawRect(Brush.verticalGradient(listOf(Color(0xffbb8c64),inner,Color(0xffc1966e)),startY=edge,endY=size.height-edge),
                    topLeft=Offset(edge,edge),size=androidx.compose.ui.geometry.Size(size.width-edge*2,size.height-edge*2))
                val shade=Path().apply { moveTo(0f,0f);lineTo(edge,edge);lineTo(edge,size.height-edge);lineTo(0f,size.height);close() }
                drawPath(shade,Color.Black.copy(alpha=.16f))
                val top=Path().apply { moveTo(0f,0f);lineTo(size.width,0f);lineTo(size.width-edge,edge);lineTo(edge,edge);close() }
                drawPath(top,Color.Black.copy(alpha=.10f))
                val right=Path().apply { moveTo(size.width,0f);lineTo(size.width-edge,edge);lineTo(size.width-edge,size.height-edge);lineTo(size.width,size.height);close() }
                drawPath(right,Color.Black.copy(alpha=.08f))
                drawLine(Color.White.copy(alpha=.16f),Offset(edge,edge),Offset(size.width-edge,edge),1.dp.toPx())
                drawLine(Color.Black.copy(alpha=.20f),Offset(edge,size.height-edge),Offset(size.width-edge,size.height-edge),1.dp.toPx())
                val step=3.dp.toPx()
                var x=step
                while(x<size.width-step) {
                    drawLine(Color(0xff563d2b).copy(alpha=.33f),Offset(x,1.dp.toPx()),Offset(x,3.dp.toPx()),.6.dp.toPx())
                    drawLine(Color(0xff563d2b).copy(alpha=.33f),Offset(x,size.height-3.dp.toPx()),Offset(x,size.height-1.dp.toPx()),.6.dp.toPx())
                    x+=step
                }
            }
            if(doc==null&&recentCount==0) Text("把这一天放进小票箱",color=Color.Black.copy(alpha=.53f),fontSize=13.sp)
            if(doc==null&&recentCount>0) Box(Modifier.size(width=160.dp,height=155.dp).clickable(onClick=onBox)
                .semantics { contentDescription="打开小票箱" },contentAlignment=Alignment.Center) {
                repeat(recentCount.coerceAtMost(3)) { index ->
                    Column(Modifier.offset(x=(index-1).times(20).dp,y=index.times(7).dp)
                        .graphicsLayer { rotationZ=(index-1)*-9f }.size(width=70.dp,height=104.dp)
                        .shadow(4.dp,RoundedCornerShape(2.dp)).background(Color(0xfffcfbf7)).padding(10.dp)) {
                        Text("墨记",color=Color(0xff44413c),fontSize=7.sp,fontWeight=FontWeight.Bold)
                        Spacer(Modifier.height(7.dp))
                        repeat(5){ Box(Modifier.fillMaxWidth(if(it==3).65f else 1f).height(1.dp).background(Color(0xffc9c5bc)));Spacer(Modifier.height(5.dp)) }
                    }
                }
            }
        }
        if(doc!=null&&image!=null) {
            val progress=remember(doc.id,animate) { Animatable(if(animate&&Motion.enabled())0f else 1f) }
            val travel=with(LocalDensity.current){400.dp.toPx()}
            LaunchedEffect(doc.id,animate) { if(animate&&Motion.enabled())progress.animateTo(1f,tween(920,easing=FastOutSlowInEasing)) }
            Image(image.asImageBitmap(),"查看生成的小票",Modifier.align(Alignment.TopCenter).width(260.dp)
                .wrapContentHeight(Alignment.Top,unbounded=true)
                .aspectRatio(image.width.toFloat()/image.height.toFloat())
                .graphicsLayer { translationY=-(1f-progress.value)*minOf(size.height,travel);alpha=(progress.value*4f).coerceIn(0f,1f) }
                .clickable(onClick=onPreview),contentScale=ContentScale.FillWidth,alignment=Alignment.TopCenter)
        } else if(doc!=null) {
            Text("正在准备小票…",Modifier.align(Alignment.Center),color=MojiTheme.colors.muted,fontSize=13.sp)
        }
    }
}

@Composable
private fun SmallAction(label:String,icon:Int,action:()->Unit,enabled:Boolean=true) {
    val c=MojiTheme.colors
    Row(Modifier.heightIn(min=48.dp).clip(RoundedCornerShape(50)).background(c.surface).clickable(enabled=enabled,onClick=action)
        .padding(horizontal=13.dp),verticalAlignment=Alignment.CenterVertically) {
        Image(painterResource(icon),null,Modifier.size(17.dp),colorFilter=ColorFilter.tint(c.foreground))
        Spacer(Modifier.width(6.dp));Text(label,color=c.foreground,fontSize=13.sp,fontWeight=FontWeight.Medium)
    }
}

@Composable
private fun ActionButton(label:String,modifier:Modifier=Modifier,primary:Boolean=false,enabled:Boolean=true,action:()->Unit) {
    val c=MojiTheme.colors
    Button(onClick=action,modifier=modifier.heightIn(min=48.dp),enabled=enabled,
        shape=RoundedCornerShape(MojiTheme.corner(16)),colors=ButtonDefaults.buttonColors(
            containerColor=if(primary)c.action else c.raised,contentColor=if(primary)c.onAction else c.foreground)) {
        Text(label,fontSize=14.sp,fontWeight=FontWeight.SemiBold,maxLines=1)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SelectionSheet(owner:ReceiptMachineActivity) {
    val c=MojiTheme.colors
    val entries=owner.photos+owner.items
    val selectedCount=entries.count { it.key in owner.selected }
    val sheetState=rememberModalBottomSheetState(skipPartiallyExpanded=true)
    ModalBottomSheet(onDismissRequest={owner.selectOpen=false},sheetState=sheetState,containerColor=c.surface,contentColor=c.foreground) {
        Column(Modifier.fillMaxWidth().fillMaxHeight(.84f).padding(horizontal=18.dp)) {
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("选择记录",color=c.foreground,fontSize=20.sp,fontWeight=FontWeight.Bold)
                    Text(owner.day.format(RECEIPT_DAY),Modifier.padding(top=3.dp),color=c.muted,fontSize=13.sp)
                }
                TextButton(onClick={owner.selectAll()},enabled=entries.isNotEmpty()) { Text("全选",color=c.foreground) }
                TextButton(onClick={owner.clearSelection()},enabled=selectedCount>0) { Text("清空",color=c.muted) }
            }
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(top=8.dp,bottom=4.dp),
                horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                SourceChip(if(owner.includeUsage&&!owner.usageGranted)"手机使用 · 去授权" else "手机使用",owner.includeUsage&&owner.usageGranted) { owner.toggleUsage() }
                SourceChip("通知内容",owner.includeNotices) { owner.toggleNotices() }
                SourceChip(if(owner.photos.isEmpty())"选择照片" else "更换照片",owner.photos.isNotEmpty()) { owner.pickPhotos() }
            }
            if(owner.includeUsage&&!owner.usageGranted) Text("开启系统使用情况访问后，可选择最近几天的使用记录。",
                Modifier.padding(top=5.dp,bottom=3.dp),color=c.muted,fontSize=12.sp)
            if(owner.includeUsage&&owner.usageGranted) Text("系统仅保留最近几天的使用明细；请勾选需要的记录。",
                Modifier.padding(top=5.dp,bottom=3.dp),color=c.muted,fontSize=12.sp)
            if(owner.includeNotices) Text("仅显示已保存正文的通知，请按需勾选。",Modifier.padding(top=5.dp,bottom=3.dp),color=c.muted,fontSize=12.sp)
            if(entries.any { it.kind==ReceiptKind.NOTE || it.kind==ReceiptKind.WEB }) Text("笔记与网页按更新时间显示。",
                Modifier.padding(top=5.dp,bottom=3.dp),color=c.muted,fontSize=12.sp)
            if(owner.limited) Text("当天记录较多，仅显示最近的部分记录。",Modifier.padding(top=5.dp),color=c.muted,fontSize=12.sp)
            Row(Modifier.fillMaxWidth().padding(top=8.dp,bottom=5.dp),verticalAlignment=Alignment.CenterVertically) {
                Text("已选 $selectedCount / ${entries.size}",Modifier.weight(1f),color=c.muted,fontSize=13.sp)
                if(owner.loading) CircularProgressIndicator(Modifier.size(16.dp),strokeWidth=2.dp,color=c.muted)
            }
            if(owner.error.isNotEmpty()) {
                Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                    Text(owner.error,Modifier.weight(1f),color=c.muted,fontSize=13.sp)
                    TextButton(onClick={owner.retry()}) { Text("重试",color=c.foreground) }
                }
            }
            if(entries.isEmpty()&&!owner.loading&&owner.error.isEmpty()) {
                Box(Modifier.weight(1f).fillMaxWidth(),contentAlignment=Alignment.Center) {
                    Text("这一天还没有可选记录",color=c.muted,fontSize=14.sp)
                }
            } else LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
                items(entries,key={it.key}) { item ->
                    ReceiptSelectionRow(item,item.key in owner.selected) { owner.setSelected(item,it) }
                }
            }
            Row(Modifier.fillMaxWidth().padding(top=8.dp),verticalAlignment=Alignment.CenterVertically) {
                Text("纸张",Modifier.weight(1f),color=c.muted,fontSize=13.sp)
                SourceChip("白纸",owner.paper==0) { owner.setPaper(0) }
                Spacer(Modifier.width(8.dp))
                SourceChip("牛皮纸",owner.paper==1) { owner.setPaper(1) }
            }
            if(selectedCount>ReceiptStore.MAX_ITEMS) Text("单张最多 ${ReceiptStore.MAX_ITEMS} 条，请减少选择。",
                Modifier.padding(top=8.dp),color=c.danger,fontSize=12.sp)
            ActionButton("打印小票",Modifier.fillMaxWidth().padding(top=12.dp,bottom=16.dp),true,
                selectedCount in 1..ReceiptStore.MAX_ITEMS&&!owner.loading&&!owner.working) { owner.printReceipt() }
        }
    }
}

@Composable
private fun SourceChip(label:String,selected:Boolean,action:()->Unit) {
    val c=MojiTheme.colors
    Row(Modifier.heightIn(min=48.dp).clip(RoundedCornerShape(50)).background(if(selected)c.tint else c.raised)
        .clickable(onClick=action).padding(horizontal=12.dp),verticalAlignment=Alignment.CenterVertically) {
        if(selected){Image(painterResource(R.drawable.koboyo_check),null,Modifier.size(14.dp),colorFilter=ColorFilter.tint(c.foreground));Spacer(Modifier.width(4.dp))}
        Text(label,color=if(selected)c.foreground else c.muted,fontSize=12.sp,maxLines=1)
    }
}

@Composable
private fun ReceiptSelectionRow(item:ReceiptItem,checked:Boolean,onChange:(Boolean)->Unit) {
    val c=MojiTheme.colors
    Row(Modifier.fillMaxWidth().heightIn(min=60.dp).toggleable(value=checked,role=Role.Checkbox,onValueChange=onChange)
        .padding(vertical=7.dp),verticalAlignment=Alignment.CenterVertically) {
        val time=item.at?.let { RECEIPT_TIME.format(Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault())) } ?: if(item.kind==ReceiptKind.PHOTO)"照片" else "全天"
        if(item.kind==ReceiptKind.PHOTO) {
            val thumbnail by produceState<Bitmap?>(initialValue=null,item.key) {
                value=withContext(Dispatchers.Default) { runCatching {
                    val bytes=Base64.decode(item.thumbnail,Base64.NO_WRAP);BitmapFactory.decodeByteArray(bytes,0,bytes.size)
                }.getOrNull() }
            }
            val image=thumbnail
            if(image!=null)Image(image.asImageBitmap(),null,Modifier.size(40.dp).clip(RoundedCornerShape(6.dp)),contentScale=ContentScale.Crop)
            else Box(Modifier.size(40.dp).clip(RoundedCornerShape(6.dp)).background(c.raised))
            Spacer(Modifier.width(10.dp))
        } else Text(time,Modifier.width(50.dp),color=c.muted,fontSize=12.sp,maxLines=1)
        Column(Modifier.weight(1f)) {
            Text(item.title,color=c.foreground,fontSize=15.sp,fontWeight=FontWeight.SemiBold,maxLines=1,overflow=TextOverflow.Ellipsis)
            Text(if(item.detail.isEmpty())item.kind.label else "${item.kind.label} · ${item.detail}",Modifier.padding(top=3.dp),
                color=c.muted,fontSize=12.sp,maxLines=1,overflow=TextOverflow.Ellipsis)
        }
        Checkbox(checked=checked,onCheckedChange=null)
    }
    Box(Modifier.fillMaxWidth().padding(start=50.dp).height(1.dp).background(c.line))
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HistorySheet(owner:ReceiptMachineActivity) {
    val c=MojiTheme.colors
    var delete by remember { mutableStateOf<ReceiptSummary?>(null) }
    val sheetState=rememberModalBottomSheetState(skipPartiallyExpanded=true)
    ModalBottomSheet(onDismissRequest={owner.historyOpen=false},sheetState=sheetState,containerColor=c.surface,contentColor=c.foreground) {
        Column(Modifier.fillMaxWidth().fillMaxHeight(.7f).padding(horizontal=18.dp)) {
            Text("小票箱",color=c.foreground,fontSize=20.sp,fontWeight=FontWeight.Bold)
            Text("加密保存在本机的小票",Modifier.padding(top=4.dp,bottom=14.dp),color=c.muted,fontSize=13.sp)
            if(owner.history.isEmpty()&&!owner.working) Box(Modifier.weight(1f).fillMaxWidth(),contentAlignment=Alignment.Center) {
                Text("还没有小票",color=c.muted,fontSize=14.sp)
            } else LazyColumn(Modifier.weight(1f)) {
                items(owner.history,key={it.id}) { item ->
                    Row(Modifier.fillMaxWidth().heightIn(min=64.dp),verticalAlignment=Alignment.CenterVertically) {
                        Column(Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).clickable { owner.openDocument(item.id) }.padding(vertical=9.dp)) {
                            Text(item.day.format(RECEIPT_DAY),color=c.foreground,fontSize=15.sp,fontWeight=FontWeight.SemiBold)
                            Text("${item.count} 条记录 · ${if(item.paper==1)"牛皮纸" else "白纸"}",Modifier.padding(top=4.dp),color=c.muted,fontSize=12.sp)
                        }
                        Box(Modifier.size(48.dp).clip(RoundedCornerShape(50)).clickable { delete=item }
                            .semantics { contentDescription="删除 ${item.day} 的小票" },contentAlignment=Alignment.Center) {
                            Image(painterResource(R.drawable.koboyo_trash_2),null,Modifier.size(18.dp),colorFilter=ColorFilter.tint(c.muted))
                        }
                    }
                    Box(Modifier.fillMaxWidth().height(1.dp).background(c.line))
                }
                if(owner.historyMore) item {
                    TextButton(onClick={owner.moreHistory()},enabled=!owner.working,modifier=Modifier.fillMaxWidth()) {
                        Text("查看更多",color=c.muted)
                    }
                }
            }
        }
    }
    delete?.let { item ->
        AlertDialog(onDismissRequest={delete=null},title={Text("删除这张小票？")},text={Text("删除后无法恢复。")},
            confirmButton={TextButton(onClick={owner.deleteDocument(item.id);delete=null}) { Text("删除",color=c.danger) }},
            dismissButton={TextButton(onClick={delete=null}) { Text("取消",color=c.foreground) }})
    }
}

@Composable
private fun ReceiptPreview(doc:ReceiptDocument,image:Bitmap?,dismiss:()->Unit,save:()->Unit) {
    val c=MojiTheme.colors
    Dialog(onDismissRequest=dismiss,properties=DialogProperties(usePlatformDefaultWidth=false)) {
        Column(Modifier.fillMaxWidth().fillMaxHeight(.92f).padding(horizontal=16.dp)
            .clip(RoundedCornerShape(20.dp)).background(c.background)) {
            Row(Modifier.fillMaxWidth().padding(horizontal=15.dp,vertical=8.dp),verticalAlignment=Alignment.CenterVertically) {
                Text(doc.day.format(RECEIPT_DAY),Modifier.weight(1f),color=c.foreground,fontSize=15.sp,fontWeight=FontWeight.SemiBold)
                TextButton(onClick=dismiss) { Text("关闭",color=c.muted) }
                TextButton(onClick=save) { Text("保存图片",color=c.foreground) }
            }
            Box(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(start=14.dp,end=14.dp,bottom=18.dp),
                contentAlignment=Alignment.TopCenter) {
                if(image==null)Text("正在准备小票…",color=c.muted,fontSize=13.sp)
                else Image(image.asImageBitmap(),"小票预览",Modifier.fillMaxWidth(),contentScale=ContentScale.FillWidth)
            }
        }
    }
}
