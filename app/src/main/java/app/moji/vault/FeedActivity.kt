package app.moji.vault

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.compose.foundation.lazy.rememberLazyListState
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import okhttp3.*
import java.util.concurrent.TimeUnit

private val storyDate = DateTimeFormatter.ofPattern("yyyy.MM.dd")
private fun Story.byline(): String = buildList {
    add(android.net.Uri.parse(feed).host.orEmpty())
    if (published > 0) add(Instant.ofEpochMilli(published).atZone(ZoneId.systemDefault()).format(storyDate))
    if (saved) add("稍后读")
}.joinToString("  ·  ")

private object FeedStore {
    private val client=OkHttpClient.Builder().followRedirects(false).callTimeout(15,TimeUnit.SECONDS).build()
    fun fetch(feed:String):List<Story>{
        val request=Request.Builder().url(feed).build()
        val xml=client.newCall(request).execute().use { response->
            require(response.isSuccessful)
            val source=requireNotNull(response.body).source()
            require(!source.request(2097153))
            source.readUtf8()
        }
        fun plain(raw:String)=android.text.Html.fromHtml(raw,0).toString().trim()
        return FeedXml.parse(feed,xml).map{Story(feed,plain(it[0]).take(180).ifEmpty{android.net.Uri.parse(it[1]).host.orEmpty()},it[1],plain(it[2]).take(3500), published = it[3].toLong())}.also{require(it.isNotEmpty())}
    }
}

internal class FeedActivity:MojiActivity(){
    private var inReader = false
    override fun previewRootOnBack() = !inReader

    override fun onCreate(state:Bundle?){
        super.onCreate(state)
        SecurityWindow.apply(this,window)
        val view=ComposeView(this).apply{setContent{
            val a=rememberMojiAppearance()
            MojiTheme(a.style,a.theme){Reader()}
        }}
        Ui.window(this,FrameLayout(this).apply{addView(view)})
    }

    @Composable private fun Reader(){
        val c=MojiTheme.colors
        val scope=rememberCoroutineScope()
        var rows by remember { mutableStateOf<List<Story>>(emptyList()) }
        var revision by remember { mutableLongStateOf(-1L) }
        var ready by remember { mutableStateOf(false) }
        var busy by remember { mutableStateOf(false) }
        var message by remember { mutableStateOf("") }
        var source by remember { mutableStateOf("") }
        var entry by remember { mutableStateOf("") }
        var query by remember { mutableStateOf(intent.getStringExtra("rssQuery").orEmpty().take(256)) }
        var panel by remember { mutableStateOf(false) }
        var selected by remember { mutableStateOf("") }
        var filter by remember { mutableIntStateOf(0) }
        var markAll by remember { mutableStateOf(false) }
        var remove by remember { mutableStateOf("") }
        val listState = rememberLazyListState()
        val feeds = remember(rows) { rows.map { it.feed }.distinct() }
        val active = remember(rows, selected) { rows.firstOrNull { it.key == selected } }
        var refreshing by remember { mutableStateOf(false) }
        var textSize by remember { mutableIntStateOf(getPreferences(0).getInt("readerSp",17).coerceIn(15,23)) }

        suspend fun reload() {
            try {
                val snapshot = withContext(Dispatchers.IO) { FeedCache.read(applicationContext) }
                revision = snapshot.first
                rows = snapshot.second
                if (rows.none { it.feed == source }) source = ""
                if (rows.none { it.key == selected }) selected = ""
                ready = true
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { ready=false; message="本机阅读记录无法加载，已暂停写入" }
        }
        fun change(done: () -> Unit = {}, task: (List<Story>) -> List<Story>) {
            if (busy || !ready) return
            busy = true
            message = ""
            val before = rows
            val expected = revision
            scope.launch {
                try {
                    val written = withContext(Dispatchers.IO) {
                        val next = task(before)
                        ensureActive()
                        FeedCache.commit(applicationContext,before,next,expected) to next
                    }
                    revision = written.first
                    rows = written.second
                    done()
                } catch (e: CancellationException) { throw e }
                catch (e: java.util.ConcurrentModificationException) {
                    message = "其他窗口已更新阅读记录，已重新加载，请重试"
                    reload()
                }
                catch (e: Exception) { message = "未能保存更改，请检查存储空间或重新进入阅读页" }
                finally { busy = false }
            }
        }
        LaunchedEffect(Unit) { reload() }

        fun refresh(newFeed: String?) {
            if (!ready || refreshing || busy) return
            val targets = if (newFeed != null) listOf(newFeed) else feeds.filter { source.isEmpty() || it == source }
            refreshing = true
            message = ""
            scope.launch {
                try {
                    val results = targets.chunked(3).flatMap { batch ->
                        ensureActive()
                        batch.map { feed ->
                            async(Dispatchers.IO) {
                                feed to try { FeedStore.fetch(feed) } catch (e: Exception) { null }
                            }
                        }.awaitAll()
                    }
                    val failed = results.count { it.second == null }
                    snapshotFlow { busy }.first { !it }
                    change(done = {
                        if (failed > 0) message = "$failed 个源未更新，已保留原内容。请检查直达 HTTPS 地址。"
                        else if (newFeed != null) {
                            entry = ""; panel = false; source = newFeed; filter = 0; query = ""
                        } else message = "已刷新 ${targets.size} 个订阅源"
                    }) { current ->
                        FeedLogic.merge(current, results.toMap(), selected)
                    }
                } finally { refreshing = false }
            }
        }
        fun update(story: Story) = change { current -> current.map { if (it.key == story.key) story else it } }
        val scoped = remember(rows,source) { if (source.isEmpty()) rows else rows.filter { it.feed==source } }
        val unread = remember(scoped) { scoped.count { !it.read } }
        // Keep the results and scroll anchor alive behind the article. A new query
        // gets its own state so bulk actions cannot accidentally use old results.
        val results = remember(scoped,filter,query) { mutableStateOf<List<Story>?>(null) }
        LaunchedEffect(results) {
            val term = query.trim()
            val mode = filter
            if (term.isNotEmpty()) delay(160)
            results.value = withContext(Dispatchers.Default) {
                scoped.filter {
                    ensureActive()
                    FeedLogic.matches(it, mode, term)
                }.sortedByDescending { it.published }
            }
        }
        val visible = results.value.orEmpty()
        var anchor by remember { mutableStateOf("") }
        var offset by remember { mutableIntStateOf(0) }
        fun leaveArticle() {
            selected = ""
        }
        LaunchedEffect(query,filter,source) {
            anchor = ""
            listState.requestScrollToItem(0)
        }
        LaunchedEffect(visible,active,panel) {
            if (active == null && !panel && results.value != null && anchor.isNotEmpty()) {
                val index = visible.indexOfFirst { it.key == anchor }
                if (index >= 0) listState.requestScrollToItem(index,offset)
                anchor = ""
            }
        }
        SideEffect { inReader = active != null || panel }
        BackHandler(enabled=active!=null||panel){if(active!=null)leaveArticle() else panel=false}
        Column(Modifier.fillMaxSize().background(c.background).padding(horizontal=18.dp)){
            Row(verticalAlignment=Alignment.CenterVertically){
                TextButton(onClick={when{active!=null->leaveArticle();panel->panel=false;else->finish()}}){Text("‹ 返回",color=c.accent)}
                Spacer(Modifier.weight(1f))
                if(active==null && feeds.isNotEmpty()){
                    TextButton(enabled=ready&&!busy&&!refreshing&&feeds.isNotEmpty(),onClick={refresh(null)}){Text("刷新",color=c.accent)}
                    TextButton(onClick={panel=!panel}){Text(if(panel)"完成" else "订阅源",color=c.accent)}
                }
            }
            Box(Modifier.fillMaxWidth().height(4.dp)) {
                if (refreshing || (!ready && message.isEmpty())) LinearProgressIndicator(Modifier.fillMaxWidth(),color=c.accent)
            }
            if(message.isNotEmpty())Text(message,color=c.muted,fontSize=13.sp)
            if (!ready) return@Column
            if(active!=null){
                Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom=32.dp)){
                    Text(remember(active) { active.byline() }, color=c.muted, fontSize=13.sp)
                    Text(active.title,Modifier.padding(vertical=16.dp),color=c.foreground,fontSize=25.sp,lineHeight=34.sp,fontWeight=MojiTheme.titleWeight)
                    Row(Modifier.horizontalScroll(rememberScrollState())){
                        TextButton(enabled=!busy,onClick={update(active.copy(saved=!active.saved))}){Text(if(active.saved)"移出稍后读" else "稍后读",color=c.accent)}
                        TextButton(onClick={startActivity(Intent(this@FeedActivity,ShareActivity::class.java).apply{
                            action=Intent.ACTION_SEND;type="text/plain";putExtra(Intent.EXTRA_TEXT,active.url);putExtra(Intent.EXTRA_SUBJECT,active.title)
                        })}){Text("存知识库",color=c.accent)}
                        TextButton(onClick={WebOpener.open(this@FeedActivity,active.url)}){Text("原文 ↗",color=c.accent)}
                        TextButton(onClick={CloudActivity.send(this@FeedActivity,active.title,active.url,active.body,0L,"","")}){Text("存云端",color=c.accent)}
                    }
                    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                        TextButton(enabled=!busy,onClick={update(active.copy(read=!active.read))}) {
                            Text(if(active.read) "标为未读" else "标为已读")
                        }
                        Spacer(Modifier.weight(1f))
                        for (step in listOf(-2,2)) {
                            TextButton(enabled=textSize+step in 15..23,onClick={
                                textSize += step
                                getPreferences(0).edit().putInt("readerSp",textSize).apply()
                            }) { Text(if(step<0) "小字" else "大字") }
                        }
                    }
                    HorizontalDivider(color=c.line)
                    Spacer(Modifier.height(18.dp))
                    Text(active.body.ifEmpty{"此订阅源没有正文，请打开原文。"},color=c.foreground,lineHeight=(textSize+12).sp,fontSize=textSize.sp)
                }
            }else if(panel||feeds.isEmpty()){
                Column(Modifier.verticalScroll(rememberScrollState())){
                    Text("订阅源",color=c.foreground,fontSize=26.sp,fontWeight=MojiTheme.titleWeight)
                    Text("本机保存 · 每个源缓存最近 60 篇和稍后读。手动刷新，不与 VPS 数据库同步。",Modifier.padding(vertical=14.dp),color=c.muted,fontSize=14.sp)
                    OutlinedTextField(entry,{entry=it.take(2048)},Modifier.fillMaxWidth(),singleLine=true,placeholder={Text("https://…/feed.xml")})
                    TextButton(enabled=ready&&!busy&&!refreshing&&feeds.size<20,onClick={
                        val url=runCatching{FeedXml.url(entry)}.getOrNull()
                        when {
                            url==null -> message="请输入有效的 HTTPS 地址"
                            url in feeds -> message="已订阅此来源"
                            else -> refresh(url)
                        }
                    }){Text(if(feeds.size>=20)"最多订阅 20 个源" else "添加并读取",color=c.accent)}
                    if(feeds.isNotEmpty()) TextButton(onClick={panel=false;source=""}){Text("查看全部",color=c.accent)}
                    feeds.forEach{feed->Row(verticalAlignment=Alignment.CenterVertically){
                        Text(android.net.Uri.parse(feed).let { it.host.orEmpty()+it.path.orEmpty() },Modifier.weight(1f).clickable{source=feed;panel=false}.padding(vertical=14.dp),color=c.foreground,maxLines=2,overflow=TextOverflow.Ellipsis)
                        TextButton(enabled=!busy&&!refreshing,onClick={remove=feed}){Text("移除",color=c.danger)}
                    }}
                }
            }else{
                Text(if(source.isEmpty())"RSS 阅读" else android.net.Uri.parse(source).host.orEmpty(),color=c.foreground,fontSize=26.sp,fontWeight=MojiTheme.titleWeight)
                MojiSearch(query, { query = it.take(256) }, "搜索标题或正文", Modifier.padding(vertical=12.dp))
                Segments(arrayOf("全部","未读 $unread","稍后读"),filter) { filter=it }
                if (results.value == null) {
                    Text("正在筛选…", color=c.muted,modifier=Modifier.padding(vertical=14.dp))
                    return@Column
                }
                Row(verticalAlignment=Alignment.CenterVertically) {
                    Text("${visible.size} 篇",Modifier.weight(1f),color=c.muted,fontSize=13.sp)
                    TextButton(enabled=!busy && !refreshing && visible.any{!it.read},onClick={markAll=true}) {
                        Text("全部标为已读")
                    }
                }
                if (markAll) AlertDialog(
                    onDismissRequest={ markAll=false },
                    title={Text("将筛选出的 ${visible.count{!it.read}} 篇未读文章标为已读？")},
                    confirmButton={TextButton(onClick={
                        markAll=false
                        val keys=visible.mapTo(hashSetOf()){it.key}
                        change { current -> current.map { if(it.key in keys) it.copy(read=true) else it } }
                    }) { Text("确定") }},
                    dismissButton={TextButton(onClick={markAll=false}) { Text("取消") }}
                )
                if(visible.isEmpty()) Text("没有符合条件的文章",color=c.muted)
                LazyColumn(state=listState,verticalArrangement=Arrangement.spacedBy(10.dp),contentPadding=PaddingValues(bottom=30.dp)){
                    items(visible,key={it.key}){story->
                        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(MojiTheme.corner(18))).background(c.surface)
                            .clickable(enabled=!busy){
                                anchor = visible.getOrNull(listState.firstVisibleItemIndex)?.key.orEmpty()
                                offset = listState.firstVisibleItemScrollOffset
                                selected=story.key
                                if(!story.read)update(story.copy(read=true))
                            }.padding(16.dp)){
                            Text(remember(story) { story.byline() },color=if(story.read)c.muted else c.accent,fontSize=12.sp)
                            Text(story.title,Modifier.padding(vertical=6.dp),color=if(story.read)c.muted else c.foreground,fontWeight=MojiTheme.sectionWeight,fontSize=17.sp,lineHeight=24.sp,maxLines=3,overflow=TextOverflow.Ellipsis)
                            if(story.body.isNotEmpty())Text(story.body.take(160),color=c.muted,maxLines=2,overflow=TextOverflow.Ellipsis,fontSize=14.sp)
                        }
                    }
                }
            }
        }
        if(remove.isNotEmpty())AlertDialog(onDismissRequest={remove=""},title={Text("移除订阅和本机文章？")},text={Text("此源的稍后读也会删除，已存入知识库的网页会保留。")},confirmButton={
            TextButton(onClick={val target=remove;remove="";source="";change{current -> current.filter{it.feed!=target}}}){Text("移除",color=c.danger)}
        },dismissButton={TextButton(onClick={remove=""}){Text("取消")}})
    }
}
