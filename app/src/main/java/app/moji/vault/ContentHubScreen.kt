package app.moji.vault

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.Callback
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.IOException
import java.net.URI
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume

@Composable
internal fun ContentHubScreen(owner:ContentHubActivity) {
    BackHandler(enabled=owner.page!="reading") { owner.back() }
    val saved=rememberSaveableStateHolder()
    AnimatedContent(targetState=owner.page,transitionSpec={
        if(Motion.enabled()) fadeIn(tween(180)) togetherWith fadeOut(tween(120))
        else fadeIn(snap()) togetherWith fadeOut(snap())
    },label="reading navigation") { page ->
        saved.SaveableStateProvider(page) {
            when(page) {
                "detail" -> ReadingDetailScreen(owner)
                "yearbook" -> ReadingYearbookScreen(owner)
                "mosaic" -> ReadingMosaicScreen(owner)
                else -> ReadingScreen(owner)
            }
        }
    }
    if(owner.showReadSettings)ReadingConnectDialog(owner)
    if(owner.showModelSettings)ReadingModelDialog(owner)
}

@Composable
internal fun ContentHeader(title:String,action:String?=null,onAction:()->Unit={}) {
    val c=MojiTheme.colors
    Row(Modifier.fillMaxWidth().heightIn(min=64.dp),verticalAlignment=Alignment.CenterVertically) {
        Text(title,Modifier.weight(1f).semantics { heading() },color=c.foreground,fontSize=25.sp,fontWeight=FontWeight.Bold)
        if(action!=null)TextButton(onClick=onAction) { Text(action,color=c.foreground,fontSize=14.sp) }
    }
}

@Composable
internal fun StatusLine(owner:ContentHubActivity,retry:()->Unit) {
    val c=MojiTheme.colors
    if(owner.loading)Row(Modifier.fillMaxWidth().padding(vertical=8.dp),verticalAlignment=Alignment.CenterVertically) {
        CircularProgressIndicator(Modifier.size(16.dp),strokeWidth=2.dp,color=c.muted)
        Text("正在更新…",Modifier.padding(start=8.dp),color=c.muted,fontSize=13.sp)
    }
    if(owner.error.isNotBlank())Row(Modifier.fillMaxWidth().padding(vertical=4.dp),verticalAlignment=Alignment.CenterVertically) {
        Text(owner.error,Modifier.weight(1f),color=c.danger,fontSize=13.sp)
        TextButton(onClick=retry) { Text("重试",color=c.foreground) }
    }
}

@Composable
private fun ReadingScreen(owner:ContentHubActivity) {
    val c=MojiTheme.colors
    var filter by rememberSaveable { mutableStateOf("全部") }
    var query by rememberSaveable { mutableStateOf("") }
    Column(Modifier.fillMaxSize().background(c.background).padding(horizontal=20.dp)) {
        ReadingHubHeader(owner)
        if(!owner.readLinked) {
            ReadingWelcome { owner.showReadSettings=true }
            StatusLine(owner) { owner.showReadSettings=true }
        } else {
            ReadingTabs(listOf("书架","笔记"),if(owner.libraryTab=="shelf")0 else 1) {
                owner.selectLibraryTab(if(it==0)"shelf" else "notebooks")
            }
            ReadingSearch(query,{query=it},if(owner.libraryTab=="shelf")"搜索书名或作者" else "搜索已加载的书名或作者")
            StatusLine(owner) { owner.retryLibrary() }
            if(owner.libraryTab=="shelf") {
                val shelf=owner.shelf
                if(shelf!=null) {
                    val visible=remember(shelf,filter,query) {
                        val word=query.trim()
                        shelf.books.filter { book ->
                            val kind=when(filter){"未读完"->!book.audio&&!book.finished;"已读完"->!book.audio&&book.finished;"有声"->book.audio;else->true}
                            kind&&(word.isEmpty()||book.title.contains(word,true)||book.author.contains(word,true))
                        }
                    }
                    Row(Modifier.fillMaxWidth().padding(top=8.dp),verticalAlignment=Alignment.CenterVertically) {
                        Text("${shelf.books.size+(if(shelf.articles)1 else 0)} 个条目",Modifier.weight(1f),color=c.muted,fontSize=13.sp)
                        TextButton(onClick={owner.refreshLibrary()},enabled=!owner.loading) { Text("刷新",color=c.foreground,fontSize=13.sp) }
                    }
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(bottom=15.dp),
                        horizontalArrangement=Arrangement.spacedBy(5.dp)) {
                        listOf("全部","未读完","已读完","有声").forEach { value -> FilterPill(value,filter==value) { filter=value } }
                    }
                    if(visible.isEmpty()) {
                        val text=when {
                            query.isNotBlank()->"没有找到相关书籍"
                            filter!="全部"->"这里还没有书籍"
                            shelf.articles->"文章收藏请在微信读书中查看"
                            else->"书架还是空的"
                        }
                        ReadingEmpty(text,Modifier.weight(1f))
                    } else LazyVerticalGrid(GridCells.Adaptive(96.dp),Modifier.weight(1f),
                        verticalArrangement=Arrangement.spacedBy(22.dp),horizontalArrangement=Arrangement.spacedBy(14.dp),
                        contentPadding=PaddingValues(bottom=32.dp)) {
                        items(visible,key={ (if(it.audio)"audio:" else "book:")+it.id }) { book ->
                            BookTile(book) { owner.selectBook(book) }
                        }
                        if((shelf.articles&&filter=="全部"&&query.isBlank())||shelf.truncated) item(span={GridItemSpan(maxLineSpan)}) {
                            Text(listOfNotNull(if(shelf.articles&&filter=="全部"&&query.isBlank())"文章收藏请在微信读书中查看" else null,
                                if(shelf.truncated)"书架较大，仅显示前 2000 项" else null).joinToString(" · "),color=c.muted,fontSize=12.sp)
                        }
                    }
                } else if(!owner.loading&&owner.error.isBlank())ReadingEmpty("书架暂时不可用",Modifier.weight(1f))
            } else {
                val books=owner.notebooks
                if(books!=null) {
                    val visible=remember(books,query) { val word=query.trim();books.filter { word.isEmpty()||it.book.title.contains(word,true)||it.book.author.contains(word,true) } }
                    Row(Modifier.fillMaxWidth().padding(top=8.dp),verticalAlignment=Alignment.CenterVertically) {
                        Text(owner.notebookTotal?.let { "有笔记的书 · $it 本" } ?: "有笔记的书 · ${books.size} 本",
                            Modifier.weight(1f),color=c.muted,fontSize=13.sp)
                        TextButton(onClick={owner.refreshLibrary()},enabled=!owner.loading) { Text("刷新",color=c.foreground,fontSize=13.sp) }
                    }
                    if(visible.isEmpty()&&owner.notebookCursor==null&&!owner.notebookIncomplete)ReadingEmpty(if(query.isBlank())"还没有阅读笔记" else "没有找到相关笔记",Modifier.weight(1f))
                    else LazyColumn(Modifier.weight(1f),contentPadding=PaddingValues(bottom=32.dp)) {
                        if(query.isNotBlank()&&owner.notebookCursor!=null)item {
                            Text("仅搜索已加载的书籍",Modifier.padding(bottom=8.dp),color=c.muted,fontSize=12.sp)
                        }
                        items(visible,key={"notebook:"+it.book.id}) { notebook ->
                            NotebookRow(notebook) {
                                val book=owner.shelf?.books?.firstOrNull { !it.audio&&it.id==notebook.book.id } ?: notebook.book
                                owner.selectBook(book)
                            }
                        }
                        if(owner.notebookCursor!=null)item {
                            Box(Modifier.fillMaxWidth().padding(top=10.dp),contentAlignment=Alignment.Center) {
                                TextButton(onClick={owner.loadNotebooks(false)},enabled=!owner.loading) { Text("加载更多",color=c.foreground) }
                            }
                        }
                        if(owner.notebookIncomplete)item { Text("部分笔记暂时无法加载",Modifier.padding(vertical=14.dp),color=c.muted,fontSize=12.sp) }
                    }
                } else if(!owner.loading&&owner.error.isBlank())ReadingEmpty("笔记暂时不可用",Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun ReadingHubHeader(owner:ContentHubActivity) {
    val c=MojiTheme.colors
    Row(Modifier.fillMaxWidth().heightIn(min=64.dp),verticalAlignment=Alignment.CenterVertically) {
        WorkspaceHeadingMark()
        Text("微信读书",Modifier.weight(1f).semantics { heading() },color=MojiTheme.titleColor,fontSize=25.sp,fontWeight=MojiTheme.titleWeight,
            maxLines=1,overflow=TextOverflow.Ellipsis)
        if(owner.readLinked) {
            TextButton(onClick={owner.openYearbook()},contentPadding=PaddingValues(horizontal=8.dp)) { Text("年鉴",color=c.foreground,fontSize=13.sp) }
            TextButton(onClick={owner.openMosaic()},contentPadding=PaddingValues(horizontal=8.dp)) { Text("拼图",color=c.foreground,fontSize=13.sp) }
            IconButton(onClick={owner.showReadSettings=true},modifier=Modifier.size(40.dp)) {
                Icon(painterResource(R.drawable.lucide_settings_2),"连接设置",Modifier.size(20.dp),tint=c.foreground)
            }
        }
    }
}

@Composable
private fun ReadingWelcome(connect:()->Unit) {
    val c=MojiTheme.colors
    Column(Modifier.fillMaxWidth().padding(top=18.dp).clip(RoundedCornerShape(MojiTheme.corner(20))).background(c.surface).padding(22.dp)) {
        Icon(painterResource(R.drawable.lucide_book_open_text),null,Modifier.size(28.dp),tint=c.foreground)
        Text("把读过的书，留在这里",Modifier.padding(top=22.dp),color=c.foreground,fontSize=20.sp,fontWeight=FontWeight.SemiBold)
        Text("连接微信读书，回看书架、划线和想法。",Modifier.padding(top=8.dp),color=c.muted,fontSize=14.sp,lineHeight=22.sp)
        Button(onClick=connect,modifier=Modifier.padding(top=20.dp)) { Text("连接微信读书") }
    }
}

@Composable
internal fun ReadingTabs(labels:List<String>,selected:Int,onSelect:(Int)->Unit) {
    val c=MojiTheme.colors
    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(28.dp)) {
        labels.forEachIndexed { index,label ->
            Column(Modifier.semantics { this.selected=index==selected }.clickable { onSelect(index) }.padding(top=10.dp),horizontalAlignment=Alignment.CenterHorizontally) {
                Text(label,Modifier.padding(horizontal=2.dp,vertical=10.dp),color=if(index==selected)c.foreground else c.muted,
                    fontSize=15.sp,fontWeight=if(index==selected)FontWeight.SemiBold else FontWeight.Normal)
                Box(Modifier.width(28.dp).height(2.dp).background(if(index==selected)c.foreground else Color.Transparent,RoundedCornerShape(50)))
            }
        }
    }
}

@Composable
private fun ReadingSearch(value:String,onValueChange:(String)->Unit,hint:String) {
    val c=MojiTheme.colors
    val keyboard=LocalSoftwareKeyboardController.current
    Row(Modifier.fillMaxWidth().padding(top=18.dp).heightIn(min=48.dp).clip(RoundedCornerShape(MojiTheme.corner(12))).background(c.surface).padding(horizontal=14.dp),
        verticalAlignment=Alignment.CenterVertically) {
        Icon(painterResource(R.drawable.lucide_search),null,Modifier.size(19.dp),tint=c.muted)
        BasicTextField(value=value,onValueChange={onValueChange(it.take(120))},modifier=Modifier.weight(1f).padding(start=10.dp,top=12.dp,bottom=12.dp),
            singleLine=true,textStyle=androidx.compose.ui.text.TextStyle(color=c.foreground,fontSize=15.sp),cursorBrush=SolidColor(c.foreground),
            keyboardOptions=KeyboardOptions(imeAction=ImeAction.Search),keyboardActions=KeyboardActions(onSearch={keyboard?.hide()}),decorationBox={ inner ->
                Box { if(value.isEmpty())Text(hint,color=c.muted,fontSize=15.sp);inner() }
            })
        if(value.isNotEmpty())IconButton(onClick={onValueChange("")},modifier=Modifier.size(36.dp)) {
            Icon(painterResource(R.drawable.web_close),"清除搜索",Modifier.size(16.dp),tint=c.muted)
        }
    }
}

@Composable
internal fun FilterPill(label:String,selected:Boolean,action:()->Unit) {
    val c=MojiTheme.colors
    Box(Modifier.heightIn(min=38.dp).semantics { this.selected=selected }.clip(RoundedCornerShape(50)).background(if(selected)MojiTheme.subtleSelection else Color.Transparent)
        .clickable(onClick=action).padding(horizontal=12.dp),contentAlignment=Alignment.Center) {
        Text(label,color=if(selected)c.foreground else c.muted,fontSize=13.sp,maxLines=1)
    }
}

@Composable
private fun ReadingEmpty(message:String,modifier:Modifier=Modifier) {
    val c=MojiTheme.colors
    Box(modifier.fillMaxWidth(),contentAlignment=Alignment.Center) {
        Text(message,color=c.muted,fontSize=14.sp,textAlign=TextAlign.Center)
    }
}

@Composable
private fun BookTile(book:ReadingBook,onClick:()->Unit) {
    val c=MojiTheme.colors
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp)).clickable(onClick=onClick)) {
        RemoteCover(book.cover,book.title,Modifier.fillMaxWidth().aspectRatio(.70f))
        Text(book.title,Modifier.padding(top=9.dp),color=c.foreground,fontSize=14.sp,fontWeight=FontWeight.SemiBold,maxLines=2,overflow=TextOverflow.Ellipsis,lineHeight=19.sp)
        val subtitle=if(book.audio)"有声书" else book.author
        if(subtitle.isNotBlank())Text(subtitle,Modifier.padding(top=4.dp),color=c.muted,fontSize=12.sp,maxLines=1,overflow=TextOverflow.Ellipsis)
    }
}

@Composable
private fun NotebookRow(notebook:ReadingNotebook,onClick:()->Unit) {
    val c=MojiTheme.colors;val book=notebook.book
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(MojiTheme.corner(12))).clickable(onClick=onClick).padding(vertical=12.dp),
        verticalAlignment=Alignment.CenterVertically) {
        RemoteCover(book.cover,book.title,Modifier.width(57.dp).aspectRatio(.70f))
        Column(Modifier.weight(1f).padding(start=15.dp)) {
            Text(book.title,color=c.foreground,fontSize=15.sp,fontWeight=FontWeight.SemiBold,maxLines=2,overflow=TextOverflow.Ellipsis,lineHeight=20.sp)
            if(book.author.isNotBlank())Text(book.author,Modifier.padding(top=5.dp),color=c.muted,fontSize=13.sp,maxLines=1,overflow=TextOverflow.Ellipsis)
            val counts=listOfNotNull(if(notebook.highlights>0)"${notebook.highlights} 条划线" else null,
                if(notebook.thoughts>0)"${notebook.thoughts} 个想法" else null,if(notebook.bookmarks>0)"${notebook.bookmarks} 个书签" else null)
            if(counts.isNotEmpty())Text(counts.joinToString(" · "),Modifier.padding(top=8.dp),color=c.muted,fontSize=12.sp,maxLines=2)
        }
    }
    Box(Modifier.fillMaxWidth().padding(start=72.dp).height(.5.dp).background(c.line))
}

@Composable
private fun ReadingDetailScreen(owner:ContentHubActivity) {
    val c=MojiTheme.colors;val book=owner.chosen ?: return;val details=owner.details
    var filter by rememberSaveable(book.id) { mutableStateOf("全部") }
    var section by rememberSaveable(book.id) { mutableIntStateOf(0) }
    val notebook=owner.notebooks?.firstOrNull { it.book.id==book.id }
    val progress=details?.progress ?: notebook?.progress
    val cards=remember(details,filter) { readingCards(details?.excerpts.orEmpty(),filter) }
    LazyColumn(Modifier.fillMaxSize().background(c.background).padding(horizontal=20.dp),contentPadding=PaddingValues(bottom=36.dp)) {
        item { ContentHeader("阅读记录",if(book.link.isNotBlank())"继续阅读" else null) { owner.openLink(book.link) } }
        item {
            Row(Modifier.fillMaxWidth().padding(top=12.dp,bottom=24.dp),verticalAlignment=Alignment.Top) {
                RemoteCover(book.cover,book.title,Modifier.width(82.dp).aspectRatio(.70f))
                Column(Modifier.weight(1f).padding(start=18.dp)) {
                    Text(book.title,color=c.foreground,fontSize=20.sp,fontWeight=FontWeight.Bold,maxLines=3,overflow=TextOverflow.Ellipsis,lineHeight=27.sp)
                    if(book.author.isNotBlank())Text(book.author,Modifier.padding(top=7.dp),color=c.muted,fontSize=13.sp,maxLines=2,overflow=TextOverflow.Ellipsis)
                    val state=if(book.audio)"有声书" else if(book.finished)"已读完" else "未读完"
                    val duration=details?.readSeconds?.takeIf { it>0 }?.let { formatReadingTime(it) }
                    Text(listOfNotNull(state,duration).joinToString(" · "),Modifier.padding(top=12.dp),color=c.muted,fontSize=13.sp)
                    if(progress!=null&&!book.audio) {
                        Row(Modifier.fillMaxWidth().padding(top=9.dp),verticalAlignment=Alignment.CenterVertically) {
                            Box(Modifier.weight(1f).height(4.dp).clip(RoundedCornerShape(50)).background(c.raised)) {
                                Box(Modifier.fillMaxWidth(progress/100f).fillMaxHeight().background(c.foreground.copy(alpha=.75f)))
                            }
                            Text("$progress%",Modifier.padding(start=9.dp),color=c.muted,fontSize=12.sp)
                        }
                    }
                }
            }
        }
        item { ReadingTabs(listOf("总览","卡片","认知","下一步"),section) { section=it } }
        item { StatusLine(owner) {
            if(section>=2) { if(owner.modelConfigured)owner.generateInsights() else owner.openModelSettings() }
            else owner.retryBook()
        } }
        if(book.audio)item { Text("有声书暂无划线内容",Modifier.padding(vertical=28.dp),color=c.muted,fontSize=14.sp) }
        else if(details!=null) {
            when(section) {
                0 -> item { ReadingOverview(details,{section=1},{section=3}) }
                1 -> {
                    item {
                        Row(Modifier.fillMaxWidth().padding(top=10.dp),verticalAlignment=Alignment.CenterVertically) {
                            Text("阅读笔记",Modifier.weight(1f),color=c.foreground,fontSize=18.sp,fontWeight=FontWeight.SemiBold)
                            if(details.excerpts.isNotEmpty())TextButton(onClick={owner.saveReadingNote()},enabled=!owner.loading) {
                                Text("保存到知识库",color=c.foreground,fontSize=13.sp)
                            }
                        }
                        val highlights=details.excerpts.count { !it.thought };val thoughts=details.excerpts.count { it.thought }
                        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(top=3.dp,bottom=14.dp),
                            horizontalArrangement=Arrangement.spacedBy(5.dp)) {
                            listOf("全部","划线","想法").forEach { value ->
                                val label=when(value){"划线"->"划线 $highlights";"想法"->"想法 $thoughts";else->"全部"}
                                FilterPill(label,filter==value) { filter=value }
                            }
                        }
                    }
                    if(cards.isEmpty())item {
                        Text(if(details.excerpts.isEmpty())"还没有划线或想法" else "这里还没有内容",
                            Modifier.fillMaxWidth().padding(vertical=30.dp),color=c.muted,fontSize=14.sp,textAlign=TextAlign.Center)
                    }
                    itemsIndexed(cards,key={index,card -> "$index:${card.chapter.hashCode()}:${card.quote.hashCode()}:${card.timestamp}" }) { _,card ->
                        ReadingRecordCard(card)
                    }
                    if(notebook!=null&&notebook.bookmarks>0)item {
                        Text("${notebook.bookmarks} 个书签可在微信读书中查看",Modifier.padding(top=8.dp),color=c.muted,fontSize=12.sp)
                    }
                    if(details.incomplete)item { Text("部分内容暂时不可用或未显示",Modifier.padding(top=12.dp),color=c.muted,fontSize=12.sp) }
                }
                2 -> item { ReadingInsightsPanel(owner,true) }
                else -> item { ReadingInsightsPanel(owner,false) }
            }
        }
    }
}

internal fun formatReadingTime(seconds:Long):String {
    val hours=seconds/3600;val minutes=(seconds%3600)/60
    return when {
        hours>0&&minutes>0->"阅读 $hours 小时 $minutes 分钟"
        hours>0->"阅读 $hours 小时"
        minutes>0->"阅读 $minutes 分钟"
        else->"阅读不到 1 分钟"
    }
}

@Composable
internal fun ReadingRecordCard(card:ReadingCard) {
    val c=MojiTheme.colors
    val date=if(card.timestamp>0)runCatching { DateTimeFormatter.ofPattern("yyyy.MM.dd").format(Instant.ofEpochSecond(card.timestamp).atZone(ZoneId.systemDefault())) }.getOrDefault("") else ""
    Column(Modifier.fillMaxWidth().padding(bottom=12.dp).clip(RoundedCornerShape(MojiTheme.corner(16))).background(c.surface).padding(17.dp)) {
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
            Text(card.chapter.ifBlank { if(card.quote.isNotBlank())"划线" else "想法" },Modifier.weight(1f),color=c.muted,fontSize=12.sp,maxLines=1,overflow=TextOverflow.Ellipsis)
            if(date.isNotEmpty())Text(date,Modifier.padding(start=10.dp),color=c.muted,fontSize=12.sp)
        }
        if(card.quote.isNotBlank()) {
            Row(Modifier.fillMaxWidth().padding(top=14.dp)) {
                Box(Modifier.padding(top=2.dp).width(3.dp).height(20.dp).clip(RoundedCornerShape(50)).background(c.foreground.copy(alpha=.38f)))
                ReadingLongText(card.quote,Modifier.weight(1f).padding(start=12.dp),serif=true)
            }
        }
        card.thoughts.forEachIndexed { index,thought ->
            if(card.quote.isNotBlank()||index>0)Box(Modifier.fillMaxWidth().padding(top=15.dp).height(.5.dp).background(c.line))
            if(card.quote.isNotBlank())Text("想法",Modifier.padding(top=13.dp,bottom=6.dp),color=c.muted,fontSize=12.sp)
            ReadingLongText(thought.text,Modifier.padding(top=if(card.quote.isBlank())14.dp else 0.dp),serif=false)
        }
    }
}

@Composable
internal fun ReadingLongText(value:String,modifier:Modifier=Modifier,serif:Boolean) {
    val c=MojiTheme.colors
    var expanded by rememberSaveable(value) { mutableStateOf(false) }
    var overflow by remember(value) { mutableStateOf(false) }
    Column(modifier) {
        Text(value,color=c.foreground,fontSize=15.sp,lineHeight=25.sp,fontFamily=if(serif)FontFamily.Serif else FontFamily.Default,
            maxLines=if(expanded)Int.MAX_VALUE else 8,overflow=TextOverflow.Ellipsis,
            onTextLayout={if(!expanded)overflow=it.hasVisualOverflow})
        if(overflow||expanded)Text(if(expanded)"收起" else "展开",Modifier.clickable { expanded=!expanded }.padding(top=7.dp, bottom=4.dp),
            color=c.muted,fontSize=13.sp)
    }
}

@Composable
private fun ReadingConnectDialog(owner:ContentHubActivity) {
    var key by remember { mutableStateOf("") };val c=MojiTheme.colors
    AlertDialog(onDismissRequest={if(!owner.loading)owner.showReadSettings=false},containerColor=c.surface,titleContentColor=c.foreground,textContentColor=c.muted,title={Text("连接微信读书")},text={
        Column(Modifier.verticalScroll(rememberScrollState())) {
            Text("在微信读书获取 Key，连接后查看你的书架和阅读记录。",color=c.muted,fontSize=13.sp,lineHeight=20.sp)
            TextButton(onClick={owner.openWeReadKeyPage()}) { Text("前往获取 Key") }
            OutlinedTextField(value=key,onValueChange={key=it.take(512)},label={Text("微信读书 Key")},singleLine=true,
                visualTransformation=PasswordVisualTransformation(),keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Password))
            if(owner.error.isNotBlank())Text(owner.error,Modifier.padding(top=8.dp),color=c.danger,fontSize=12.sp)
            if(owner.readLinked)TextButton(onClick={owner.disconnectReading()},enabled=!owner.loading) { Text("解除连接",color=c.danger) }
        }
    },confirmButton={TextButton(onClick={owner.connectReading(key)},enabled=!owner.loading&&key.isNotBlank()) { Text(if(owner.loading)"连接中…" else "连接") }},
        dismissButton={TextButton(onClick={owner.showReadSettings=false},enabled=!owner.loading) { Text("取消") }})
}

/** Covers are bounded, loaded only while visible, and never contain account credentials. */
internal object ContentCovers {
    private val http=OkHttpClient.Builder().connectTimeout(5,TimeUnit.SECONDS).readTimeout(8,TimeUnit.SECONDS)
        .callTimeout(12,TimeUnit.SECONDS).followRedirects(false).followSslRedirects(false).build()
    private val cache=object:LruCache<String,Bitmap>(8*1024*1024) { override fun sizeOf(key:String,value:Bitmap)=value.byteCount }
    private val permits=Semaphore(4)
    suspend fun load(url:String):Bitmap? {
        val uri=runCatching { URI(url) }.getOrNull() ?: return null;val host=uri.host?.lowercase().orEmpty()
        if(uri.scheme!="https"||uri.userInfo!=null||(uri.port!=-1&&uri.port!=443)||
            !(host.endsWith(".qq.com")||host.endsWith(".qpic.cn")||host.endsWith(".myqcloud.com")))return null
        cache.get(url)?.let { return it }
        return permits.withPermit {
            cache.get(url) ?: fetch(url)?.let { bytes -> withContext(Dispatchers.IO) {
                runCatching {
                    val options=BitmapFactory.Options().apply { inJustDecodeBounds=true }
                    BitmapFactory.decodeByteArray(bytes,0,bytes.size,options)
                    if(options.outWidth<=0||options.outHeight<=0)return@runCatching null
                    var sample=1;while(maxOf(options.outWidth,options.outHeight)/sample>512)sample*=2
                    BitmapFactory.decodeByteArray(bytes,0,bytes.size,BitmapFactory.Options().apply { inSampleSize=sample })?.also { cache.put(url,it) }
                }.getOrNull()
            } }
        }
    }
    private suspend fun fetch(url:String):ByteArray? = suspendCancellableCoroutine { continuation ->
        val call=runCatching { http.newCall(Request.Builder().url(url).get().build()) }.getOrNull()
            ?: run { continuation.resume(null);return@suspendCancellableCoroutine }
        continuation.invokeOnCancellation { call.cancel() }
        call.enqueue(object:Callback {
            override fun onFailure(call:Call,e:IOException) { if(continuation.isActive)continuation.resume(null) }
            override fun onResponse(call:Call,response:Response) {
                val bytes=runCatching { response.use {
                    if(!it.isSuccessful)return@use null
                    val source=it.body?.source() ?: return@use null;val buffer=okio.Buffer();var total=0L
                    while(true){val n=source.read(buffer,8192);if(n<0)break;total+=n;if(total>2*1024*1024)return@use null}
                    buffer.readByteArray()
                } }.getOrNull()
                if(continuation.isActive)continuation.resume(bytes)
            }
        })
    }
}

@Composable
internal fun RemoteCover(url:String,label:String,modifier:Modifier=Modifier) {
    val c=MojiTheme.colors
    val image by produceState<Bitmap?>(null,url) { value=null;if(url.isNotBlank())value=ContentCovers.load(url) }
    Box(modifier.clip(RoundedCornerShape(6.dp)).background(c.raised).border(.5.dp,c.line,RoundedCornerShape(6.dp)),contentAlignment=Alignment.Center) {
        val bitmap=image
        if(bitmap!=null)Image(bitmap.asImageBitmap(),null,Modifier.fillMaxSize(),contentScale=ContentScale.Fit)
        else Text(label,Modifier.padding(9.dp),color=c.muted,fontSize=12.sp,maxLines=3,overflow=TextOverflow.Ellipsis)
    }
}
