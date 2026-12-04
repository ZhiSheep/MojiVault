package app.moji.vault

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URI
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.concurrent.TimeUnit

@Composable
internal fun ContentHubScreen(owner:ContentHubActivity) {
    BackHandler(enabled=owner.page!="hub") { owner.back() }
    when(owner.page) {
        "reading" -> ReadingScreen(owner)
        "detail" -> ReadingDetailScreen(owner)
        "music" -> MusicScreen(owner)
        else -> ContentHome(owner)
    }
    if(owner.showReadSettings) ReadingConnectDialog(owner)
    if(owner.showMusicSettings) MusicConnectDialog(owner)
    if(owner.showNeteaseLogin) NeteaseLoginDialog(owner)
    if(owner.showNeteaseAccount) NeteaseAccountDialog(owner)
}

@Composable
private fun ContentHome(owner:ContentHubActivity) {
    val c=MojiTheme.colors
    Column(Modifier.fillMaxSize().background(c.background).padding(horizontal=20.dp)) {
        Spacer(Modifier.height(20.dp))
        Text("阅读与音乐",Modifier.semantics { heading() },color=c.foreground,fontSize=28.sp,fontWeight=FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        Text("让喜欢的内容，都有地方回看。",color=c.muted,fontSize=14.sp)
        Spacer(Modifier.height(26.dp))
        HubCard("微信读书","书架 · 划线 · 想法",R.drawable.koboyo_book_open,Color(0xff4d8ac9),owner.readLinked) { owner.openReading() }
        Spacer(Modifier.height(12.dp))
        HubCard("网易云音乐","搜索 · 歌单",R.drawable.koboyo_music_2,Color(0xffb44947),owner.directMusicLinked||owner.musicLinked,"浏览") { owner.openMusic() }
    }
}

@Composable
private fun HubCard(title:String,subtitle:String,icon:Int,tint:Color,connected:Boolean,unlinkedLabel:String="连接",onClick:()->Unit) {
    val c=MojiTheme.colors
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(MojiTheme.corner(18))).background(c.surface).clickable(onClick=onClick)
        .padding(18.dp),verticalAlignment=Alignment.CenterVertically) {
        Box(Modifier.size(48.dp).clip(RoundedCornerShape(14.dp)).background(tint.copy(alpha=.16f)),contentAlignment=Alignment.Center) {
            Image(painterResource(icon),null,Modifier.size(23.dp),colorFilter=ColorFilter.tint(tint))
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title,color=c.foreground,fontSize=17.sp,fontWeight=FontWeight.SemiBold)
            Text(subtitle,Modifier.padding(top=4.dp),color=c.muted,fontSize=13.sp)
        }
        Text(if(connected)"已设置" else unlinkedLabel,color=c.muted,fontSize=12.sp)
    }
}

@Composable
private fun ContentHeader(title:String,action:String?=null,onAction:()->Unit={}) {
    val c=MojiTheme.colors
    Row(Modifier.fillMaxWidth().heightIn(min=64.dp),verticalAlignment=Alignment.CenterVertically) {
        Text(title,Modifier.weight(1f).semantics { heading() },color=c.foreground,fontSize=25.sp,fontWeight=FontWeight.Bold)
        if(action!=null)TextButton(onClick=onAction) { Text(action,color=c.foreground,fontSize=14.sp) }
    }
}

@Composable
private fun StatusLine(owner:ContentHubActivity,retry:()->Unit) {
    val c=MojiTheme.colors
    if(owner.loading) Row(Modifier.fillMaxWidth().padding(vertical=9.dp),verticalAlignment=Alignment.CenterVertically) {
        CircularProgressIndicator(Modifier.size(16.dp),strokeWidth=2.dp,color=c.muted)
        Text("正在处理…",Modifier.padding(start=8.dp),color=c.muted,fontSize=12.sp)
    }
    if(owner.error.isNotBlank()) Row(Modifier.fillMaxWidth().padding(vertical=4.dp),verticalAlignment=Alignment.CenterVertically) {
        Text(owner.error,Modifier.weight(1f),color=c.danger,fontSize=13.sp)
        TextButton(onClick=retry) { Text("重试",color=c.foreground) }
    }
}

@Composable
private fun ReadingScreen(owner:ContentHubActivity) {
    val c=MojiTheme.colors
    var filter by remember { mutableStateOf("全部") }
    val shelf=owner.shelf
    Column(Modifier.fillMaxSize().background(c.background).padding(horizontal=20.dp)) {
        ContentHeader("微信读书",if(owner.readLinked)"管理" else null) { owner.showReadSettings=true }
        if(!owner.readLinked) {
            IntroCard("连接你的书架","使用微信读书的官方 Key，查看书架、划线和想法。","连接微信读书") { owner.showReadSettings=true }
            StatusLine(owner) { owner.showReadSettings=true }
        } else {
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                Text(if(shelf==null)"书架" else "书架 · ${shelf.books.size+(if(shelf.articles)1 else 0)} 项",Modifier.weight(1f),color=c.muted,fontSize=13.sp)
                TextButton(onClick={owner.refreshReading()},enabled=!owner.loading) { Text("刷新",color=c.foreground) }
            }
            StatusLine(owner) { owner.refreshReading() }
            if(shelf!=null) {
                Row(Modifier.fillMaxWidth().padding(top=3.dp,bottom=14.dp),horizontalArrangement=Arrangement.spacedBy(7.dp)) {
                    listOf("全部","未读完","已读","有声").forEach { value -> FilterPill(value,filter==value) { filter=value } }
                }
                val visible=remember(shelf,filter) { shelf.books.filter { when(filter){"未读完"->!it.audio&&!it.finished;"已读"->!it.audio&&it.finished;"有声"->it.audio;else->true} } }
                if(visible.isEmpty()) Box(Modifier.weight(1f).fillMaxWidth(),contentAlignment=Alignment.Center) {
                    Text(if(filter=="全部"&&shelf.articles)"书架里有文章收藏" else if(filter=="全部")"书架还是空的" else "这里还没有内容",color=c.muted,fontSize=14.sp)
                } else LazyVerticalGrid(GridCells.Fixed(3),Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(20.dp),
                    horizontalArrangement=Arrangement.spacedBy(12.dp),contentPadding=PaddingValues(bottom=28.dp)) {
                    items(visible,key={ (if(it.audio)"audio:" else "book:")+it.id }) { book -> BookTile(book) { owner.selectBook(book) } }
                    if(shelf.truncated||shelf.articles) item(span={androidx.compose.foundation.lazy.grid.GridItemSpan(3)}) {
                        Text(listOfNotNull(if(shelf.articles)"书架还有文章收藏入口" else null,if(shelf.truncated)"书架较大，仅显示前 2000 项" else null).joinToString(" · "),
                            color=c.muted,fontSize=12.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun FilterPill(label:String,selected:Boolean,action:()->Unit) {
    val c=MojiTheme.colors
    Box(Modifier.heightIn(min=40.dp).clip(RoundedCornerShape(50)).background(if(selected)MojiTheme.subtleSelection else Color.Transparent)
        .clickable(onClick=action).padding(horizontal=12.dp),contentAlignment=Alignment.Center) {
        Text(label,color=if(selected)c.foreground else c.muted,fontSize=13.sp,maxLines=1)
    }
}

@Composable
private fun BookTile(book:ReadingBook,onClick:()->Unit) {
    val c=MojiTheme.colors
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp)).clickable(onClick=onClick)) {
        RemoteCover(book.cover,book.title,Modifier.fillMaxWidth().aspectRatio(.70f))
        Text(book.title,Modifier.padding(top=8.dp),color=c.foreground,fontSize=13.sp,fontWeight=FontWeight.SemiBold,maxLines=2,overflow=TextOverflow.Ellipsis)
        Text(if(book.audio)"有声书" else book.author,Modifier.padding(top=3.dp),color=c.muted,fontSize=11.sp,maxLines=1,overflow=TextOverflow.Ellipsis)
    }
}

@Composable
private fun ReadingDetailScreen(owner:ContentHubActivity) {
    val c=MojiTheme.colors;val book=owner.chosen ?: return;val details=owner.details
    LazyColumn(Modifier.fillMaxSize().background(c.background).padding(horizontal=20.dp),contentPadding=PaddingValues(bottom=30.dp)) {
        item { ContentHeader("阅读记录",if(book.link.isNotBlank())"继续阅读" else null) { owner.openLink(book.link) } }
        item {
            Row(Modifier.fillMaxWidth().padding(top=8.dp,bottom=24.dp),verticalAlignment=Alignment.Top) {
                RemoteCover(book.cover,book.title,Modifier.width(80.dp).aspectRatio(.70f))
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f)) {
                    Text(book.title,color=c.foreground,fontSize=19.sp,fontWeight=FontWeight.Bold,maxLines=3,overflow=TextOverflow.Ellipsis)
                    Text(book.author,Modifier.padding(top=7.dp),color=c.muted,fontSize=13.sp)
                    if(details?.progress!=null)Text("阅读进度 ${details.progress}%",Modifier.padding(top=12.dp),color=c.muted,fontSize=12.sp)
                    if(book.audio)Text("有声书",Modifier.padding(top=12.dp),color=c.muted,fontSize=12.sp)
                }
            }
        }
        item { Row(Modifier.fillMaxWidth().padding(bottom=4.dp),verticalAlignment=Alignment.CenterVertically) {
            Text("划线与想法",Modifier.weight(1f).semantics { heading() },color=c.foreground,fontSize=17.sp,fontWeight=FontWeight.SemiBold)
            if(details!=null&&details.excerpts.isNotEmpty())TextButton(onClick={owner.saveReadingNote()},enabled=!owner.loading) { Text("保存到知识库",color=c.foreground,fontSize=12.sp) }
        } }
        item { StatusLine(owner) { owner.retryBook() } }
        if(book.audio) item { Text("有声书暂无划线内容",Modifier.padding(vertical=24.dp),color=c.muted,fontSize=14.sp) }
        else if(details!=null&&details.excerpts.isEmpty()) item { Text("还没有划线或想法",Modifier.padding(vertical=24.dp),color=c.muted,fontSize=14.sp) }
        if(details!=null) {
            items(details.excerpts) { excerpt -> ExcerptCard(excerpt) }
            if(details.incomplete)item { Text("部分内容暂时不可用或未显示",Modifier.padding(top=12.dp),color=c.muted,fontSize=12.sp) }
        }
    }
}

@Composable
private fun ExcerptCard(excerpt:ReadingExcerpt) {
    val c=MojiTheme.colors
    Column(Modifier.fillMaxWidth().padding(bottom=10.dp).clip(RoundedCornerShape(MojiTheme.corner(16))).background(c.surface).padding(16.dp)) {
        Text(if(excerpt.thought)"想法" else "划线",color=c.muted,fontSize=12.sp)
        if(excerpt.original.isNotBlank())Text(excerpt.original,Modifier.padding(top=10.dp),color=c.muted,fontSize=14.sp,lineHeight=22.sp)
        Text(excerpt.text,Modifier.padding(top=8.dp),color=c.foreground,fontSize=15.sp,lineHeight=24.sp)
        val date=if(excerpt.timestamp>0)runCatching { DateTimeFormatter.ofPattern("yyyy.MM.dd").format(Instant.ofEpochSecond(excerpt.timestamp).atZone(ZoneId.systemDefault())) }.getOrDefault("") else ""
        val footer=listOf(excerpt.chapter,date).filter { it.isNotBlank() }.joinToString(" · ")
        if(footer.isNotEmpty())Text(footer,Modifier.padding(top=12.dp),color=c.muted,fontSize=11.sp,maxLines=1,overflow=TextOverflow.Ellipsis)
    }
}

@Composable
private fun MusicScreen(owner:ContentHubActivity) {
    val c=MojiTheme.colors;var query by remember { mutableStateOf("") }
    Column(Modifier.fillMaxSize().background(c.background).padding(horizontal=20.dp)) {
        ContentHeader("网易云音乐",if(owner.musicSource=="mcp")"连接" else if(owner.directMusicLinked)"账号" else "登录") {
            if(owner.musicSource=="mcp")owner.showMusicSettings=true else if(owner.directMusicLinked)owner.showNeteaseAccount=true else owner.showNeteaseLogin=true
        }
        StatusLine(owner) { owner.retryMusic() }
        if(owner.musicReady) {
                val canSearch="music_search" in owner.musicTools;val canLibrary="get_user_library" in owner.musicTools
                if(!canSearch&&!canLibrary)Text("服务已连接，但没有提供兼容的音乐查询工具。",Modifier.padding(vertical=14.dp),color=c.muted,fontSize=13.sp)
                if(canSearch) Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(MojiTheme.corner(14))).background(c.surface)
                    .padding(start=14.dp),verticalAlignment=Alignment.CenterVertically) {
                    BasicTextField(value=query,onValueChange={query=it.take(120)},singleLine=true,modifier=Modifier.weight(1f),
                        textStyle=androidx.compose.ui.text.TextStyle(color=c.foreground,fontSize=15.sp),decorationBox={ inner ->
                            Box { if(query.isEmpty())Text("搜索歌曲",color=c.muted,fontSize=15.sp);inner() }
                        })
                    TextButton(onClick={owner.searchMusic(query)},enabled=!owner.loading&&query.isNotBlank()) { Text("搜索",color=c.foreground) }
                }
                Row(Modifier.fillMaxWidth().padding(top=8.dp),verticalAlignment=Alignment.CenterVertically) {
                    if(canLibrary) TextButton(onClick={owner.loadPlaylists()},enabled=!owner.loading) {
                        Text("我的歌单",color=c.foreground,fontWeight=FontWeight.SemiBold)
                    }
                    Spacer(Modifier.weight(1f))
                    if(owner.musicSource=="mcp") TextButton(onClick={owner.useDirectMusic()},enabled=!owner.loading) {
                        Text("切回本机直连",color=c.muted,fontSize=12.sp)
                    } else TextButton(onClick={owner.showMusicSettings=true},enabled=!owner.loading) {
                        Text("其他连接方式",color=c.muted,fontSize=12.sp)
                    }
                }
                if(owner.musicTitle.isNotBlank())Text(owner.musicTitle,Modifier.padding(top=8.dp,bottom=10.dp),color=c.muted,fontSize=13.sp)
                if(owner.musicTitle.isNotBlank()&&owner.music.isEmpty()&&!owner.loading)Box(Modifier.weight(1f).fillMaxWidth(),contentAlignment=Alignment.Center) {
                    Text("没有找到内容",color=c.muted,fontSize=14.sp)
                } else LazyColumn(Modifier.weight(1f),contentPadding=PaddingValues(bottom=24.dp)) {
                    items(owner.music,key={it.id}) { entry -> MusicRow(entry) { owner.openLink(entry.url) } }
                    if(owner.musicMore)item { TextButton(onClick={owner.moreMusic()},enabled=!owner.loading) { Text("加载更多",color=c.foreground) } }
                }
        }
    }
}

@Composable
private fun MusicRow(entry:MusicEntry,onClick:()->Unit) {
    val c=MojiTheme.colors
    Row(Modifier.fillMaxWidth().heightIn(min=76.dp).clickable(enabled=entry.url.isNotBlank(),onClick=onClick).padding(vertical=9.dp),verticalAlignment=Alignment.CenterVertically) {
        RemoteCover(entry.cover,entry.title,Modifier.size(52.dp))
        Column(Modifier.weight(1f).padding(start=12.dp)) {
            Text(entry.title,color=c.foreground,fontSize=15.sp,fontWeight=FontWeight.Medium,maxLines=1,overflow=TextOverflow.Ellipsis)
            Text(entry.subtitle,Modifier.padding(top=4.dp),color=c.muted,fontSize=12.sp,maxLines=1,overflow=TextOverflow.Ellipsis)
        }
    }
    Box(Modifier.fillMaxWidth().padding(start=64.dp).height(1.dp).background(c.line))
}

@Composable
private fun IntroCard(title:String,body:String,button:String,action:()->Unit) {
    val c=MojiTheme.colors
    Column(Modifier.fillMaxWidth().padding(top=14.dp).clip(RoundedCornerShape(MojiTheme.corner(20))).background(c.surface).padding(20.dp)) {
        Text(title,color=c.foreground,fontSize=18.sp,fontWeight=FontWeight.SemiBold)
        Text(body,Modifier.padding(top=8.dp),color=c.muted,fontSize=14.sp,lineHeight=22.sp)
        Button(onClick=action,modifier=Modifier.padding(top=18.dp)) { Text(button) }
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

@Composable
private fun NeteaseLoginDialog(owner:ContentHubActivity) {
    val c=MojiTheme.colors
    AlertDialog(onDismissRequest={owner.showNeteaseLogin=false},containerColor=c.surface,titleContentColor=c.foreground,textContentColor=c.muted,
        title={Text("登录网易云音乐")},text={
            Text("将在网易云网页中登录，用于查看你的歌单。读取使用第三方兼容接口，登录信息加密保存在本机。",fontSize=14.sp,lineHeight=22.sp)
        },confirmButton={TextButton(onClick={owner.startNeteaseLogin()}) { Text("继续") }},
        dismissButton={TextButton(onClick={owner.showNeteaseLogin=false}) { Text("取消") }})
}

@Composable
private fun NeteaseAccountDialog(owner:ContentHubActivity) {
    val c=MojiTheme.colors
    AlertDialog(onDismissRequest={if(!owner.loading)owner.showNeteaseAccount=false},containerColor=c.surface,titleContentColor=c.foreground,textContentColor=c.muted,
        title={Text("网易云账号")},text={
            Column {
                Text("登录信息加密保存在本机，仅在使用时连接网易云。",fontSize=14.sp,lineHeight=22.sp)
                if(owner.error.isNotBlank())Text(owner.error,Modifier.padding(top=8.dp),color=c.danger,fontSize=12.sp)
                TextButton(onClick={owner.disconnectDirectMusic()},enabled=!owner.loading) { Text("退出本机账号",color=c.danger) }
            }
        },confirmButton={TextButton(onClick={owner.showNeteaseAccount=false},enabled=!owner.loading) { Text("完成") }})
}

@Composable
private fun MusicConnectDialog(owner:ContentHubActivity) {
    var url by remember { mutableStateOf("") };var token by remember { mutableStateOf("") };val c=MojiTheme.colors
    AlertDialog(onDismissRequest={if(!owner.loading)owner.showMusicSettings=false},containerColor=c.surface,titleContentColor=c.foreground,textContentColor=c.muted,title={Text("其他连接方式")},text={
        Column(Modifier.verticalScroll(rememberScrollState())) {
            Text("填写你自己的 HTTPS MCP 服务地址。网易云账号需在服务端授权。",color=c.muted,fontSize=13.sp,lineHeight=20.sp)
            OutlinedTextField(value=url,onValueChange={url=it.take(2048)},label={Text("MCP 服务地址")},singleLine=true,
                keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Uri),modifier=Modifier.padding(top=10.dp))
            OutlinedTextField(value=token,onValueChange={token=it.take(2048)},label={Text("访问令牌（可选）")},singleLine=true,
                visualTransformation=PasswordVisualTransformation(),keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Password),modifier=Modifier.padding(top=8.dp))
            Text("支持 Streamable HTTP；音乐浏览需要兼容的音乐查询工具。示例服务来自第三方，需自行部署。",Modifier.padding(top=9.dp),color=c.muted,fontSize=12.sp,lineHeight=18.sp)
            TextButton(onClick={owner.openMusicGuide()}) { Text("查看第三方兼容服务") }
            if(owner.error.isNotBlank())Text(owner.error,Modifier.padding(top=8.dp),color=c.danger,fontSize=12.sp)
            if(owner.musicLinked) {
                TextButton(onClick={owner.useSavedMusic()},enabled=!owner.loading) { Text("使用已保存的连接") }
                TextButton(onClick={owner.disconnectMusic()},enabled=!owner.loading) { Text("解除连接",color=c.danger) }
            }
        }
    },confirmButton={TextButton(onClick={owner.connectMusic(url,token)},enabled=!owner.loading&&url.isNotBlank()) { Text(if(owner.loading)"连接中…" else "连接") }},
        dismissButton={TextButton(onClick={owner.showMusicSettings=false},enabled=!owner.loading) { Text("取消") }})
}

/** Covers are bounded, loaded only while visible, and never contain account credentials. */
private object ContentCovers {
    private val http=OkHttpClient.Builder().connectTimeout(5,TimeUnit.SECONDS).readTimeout(8,TimeUnit.SECONDS)
        .callTimeout(12,TimeUnit.SECONDS).followRedirects(false).followSslRedirects(false).build()
    private val cache=object:LruCache<String,Bitmap>(8*1024*1024) { override fun sizeOf(key:String,value:Bitmap)=value.byteCount }
    fun load(url:String):Bitmap? {
        val uri=runCatching { URI(url) }.getOrNull() ?: return null;val host=uri.host?.lowercase().orEmpty()
        val isMusic=host.endsWith(".music.126.net")||host.endsWith(".music.163.com")
        if(uri.userInfo!=null||!(host.endsWith(".qq.com")||host.endsWith(".qpic.cn")||host.endsWith(".myqcloud.com")||isMusic))return null
        val secureUrl=when { uri.scheme=="https" -> url;uri.scheme=="http"&&isMusic&&uri.port==-1 -> "https"+url.substring(4);else -> return null }
        cache.get(secureUrl)?.let { return it }
        return runCatching {
            http.newCall(Request.Builder().url(secureUrl).get().build()).execute().use { response ->
                if(!response.isSuccessful) return@use null
                val source=response.body?.source() ?: return@use null;val buffer=okio.Buffer();var total=0L
                while(true){val n=source.read(buffer,8192);if(n<0)break;total+=n;if(total>2*1024*1024)return@use null}
                val bytes=buffer.readByteArray();val options=BitmapFactory.Options().apply { inJustDecodeBounds=true }
                BitmapFactory.decodeByteArray(bytes,0,bytes.size,options);if(options.outWidth<=0||options.outHeight<=0)return@use null
                var sample=1;while(maxOf(options.outWidth,options.outHeight)/sample>512)sample*=2
                BitmapFactory.decodeByteArray(bytes,0,bytes.size,BitmapFactory.Options().apply { inSampleSize=sample })?.also { cache.put(secureUrl,it) }
            }
        }.getOrNull()
    }
}

@Composable
private fun RemoteCover(url:String,label:String,modifier:Modifier=Modifier) {
    val c=MojiTheme.colors
    val image by produceState<Bitmap?>(null,url) { value=null;if(url.isNotBlank())value=withContext(Dispatchers.IO) { ContentCovers.load(url) } }
    Box(modifier.clip(RoundedCornerShape(6.dp)).background(c.raised).border(.5.dp,c.line,RoundedCornerShape(6.dp)),contentAlignment=Alignment.Center) {
        val bitmap=image
        if(bitmap!=null)Image(bitmap.asImageBitmap(),null,Modifier.fillMaxSize(),contentScale=ContentScale.Crop)
        else Text(label,Modifier.padding(9.dp),color=c.muted,fontSize=12.sp,maxLines=3,overflow=TextOverflow.Ellipsis)
    }
}
