package app.moji.vault

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import kotlinx.coroutines.*
import java.time.Instant
import java.time.ZoneId

@Composable
internal fun ReadingLocation(cloud: Boolean, switch: () -> Unit) {
    val c = MojiTheme.colors
    val index = if (cloud) 1 else 0
    if(MojiTheme.mist) {
        MistReadingTabs(listOf("本机订阅","Fusion 云阅读"),index){ if(it!=index) switch() }
        return
    }
    MotionSegments(listOf("本机订阅", "Fusion 云阅读"), index, c.raised, c.surface, c.foreground, c.muted,
        MojiTheme.corner(16), MojiTheme.corner(12), androidx.compose.ui.semantics.Role.Tab, 42.dp) {
        if (it != index) switch()
    }
}

private fun FusionItem.byline() = listOfNotNull(
    feed.ifBlank { android.net.Uri.parse(url).host },
    if (published > 0) Instant.ofEpochSecond(published).atZone(ZoneId.systemDefault()).toLocalDate().toString() else null,
    if (saved) "稍后读" else null
).joinToString("  ·  ")

@Composable
internal fun FusionReader(owner: FeedActivity, size: Int, resize: (Int) -> Unit, exit: () -> Unit) {
    val c = MojiTheme.colors
    val scope = rememberCoroutineScope()
    var api by remember { mutableStateOf<FusionFeed?>(null) }
    var page by remember { mutableStateOf(FusionPage(emptyList(), null)) }
    var selected by remember { mutableLongStateOf(0) }
    var body by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    var query by remember { mutableStateOf("") }
    var filter by remember { mutableIntStateOf(0) }
    var resume by remember { mutableIntStateOf(0) }
    var identity by remember { mutableStateOf<String?>(null) }
    var paired by remember { mutableStateOf(VpsLink.paired(owner)) }
    val list = rememberLazyListState()
    val active = page.items.find { it.id == selected }

    var job by remember { mutableStateOf<Job?>(null) }
    fun run(work: suspend (FusionFeed) -> Unit) {
        if (busy) return
        busy = true
        message = ""
        job = scope.launch {
            try {
                val client = api ?: withContext(Dispatchers.IO) {
                    val link = VpsLink.connection(owner)
                    FusionFeed(VpsLink.client(link), LibraryDevice.open(owner, link))
                }.also { api = it }
                work(client)
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                message = readingError(e)
            } finally { if (isActive) busy = false }
        }
    }
    fun refresh(more: Boolean = false) = run { client ->
        val cached = withContext(Dispatchers.IO) { client.cached() }
        page = cached
        page = withContext(Dispatchers.IO) { client.refresh(cached, more) }
    }
    fun open(item: FusionItem) = run { client ->
        selected = item.id
        body = withContext(Dispatchers.IO) { client.cachedText(item) }
        val text = withContext(Dispatchers.IO) { client.article(item) }
        if (selected == item.id) body = text
    }
    fun back() {
        if (selected == 0L) exit() else {
            job?.cancel()
            busy = false
            selected = 0
            body = null
        }
    }
    BackHandler { back() }
    DisposableEffect(owner) {
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_RESUME) resume++ }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(resume) {
        if (resume == 0) return@LaunchedEffect
        val current = withContext(Dispatchers.IO) {
            runCatching { ArchiveDelivery.originId(VpsLink.connection(owner)) }.getOrNull()
        }
        paired = current != null
        if (identity != current || !paired) {
            job?.cancel()
            busy = false
            identity = current
            api = null
            page = FusionPage(emptyList(), null)
            selected = 0
            body = null
            message = ""
        }
        if (paired && selected == 0L && !busy) refresh()
    }
    Column(Modifier.fillMaxSize().background(c.background).padding(horizontal=if(MojiTheme.mist)22.dp else DesignTokens.HORIZONTAL_MARGIN_DP.dp)) {
        SectionHeader(if (active == null && !MojiTheme.mist) "RSS 阅读" else "阅读", { back() }) {
            if (paired && identity != null) TextButton(enabled = !busy, onClick = { if (active == null) refresh() else open(active) }) {
                Text("刷新", color=if (busy) c.muted else c.accent)
            }
        }
        Box(Modifier.fillMaxWidth().height(4.dp)) {
            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth(), color=c.accent)
        }
        if (active == null) ReadingLocation(true, exit)
        if (message.isNotEmpty()) Text(message, Modifier.padding(vertical=10.dp), color=c.muted, fontSize=14.sp)
        if (!paired) {
            Text("配对个人 VPS 后，在工作台设备页开启阅读，即可查看 Fusion 文章。",Modifier.padding(vertical=18.dp),color=c.muted)
            Button(onClick={owner.startActivity(Intent(owner,BackupActivity::class.java).putExtra("startAction","server"))}) { Text("我的服务器") }
            return@Column
        }
        if (active != null) {
            val story = Story(active.feed,active.title,active.url,"",!active.unread,active.saved)
            owner.Article(story,remember(active){active.byline()},body,body==null && !busy,busy,size,resize,
                {open(active)}, { changed ->
                    val field = if (changed.saved != active.saved) "saved" else "unread"
                    run { client -> page = withContext(Dispatchers.IO) { client.toggle(page,active,field) } }
                }, { back() })
            return@Column
        }
        MojiSearch(query,{query=it.take(256)},"搜索已加载的标题或来源",Modifier.padding(vertical=12.dp))
        Segments(arrayOf("全部","未读 ${page.items.count { it.unread }}","稍后读"),filter) {filter=it}
        val visible = remember(page,query,filter) {
            val term = query.trim()
            page.items.filter { (filter==0 || filter==1 && it.unread || filter==2 && it.saved) &&
                (it.title.contains(term,true) || it.feed.contains(term,true)) }
        }
        LaunchedEffect(query,filter) { list.requestScrollToItem(0) }
        Text("${visible.size} 篇  ·  已打开的正文可离线阅读",Modifier.padding(vertical=12.dp),color=c.muted,fontSize=13.sp)
        LazyColumn(state=list,verticalArrangement=Arrangement.spacedBy(10.dp),contentPadding=PaddingValues(bottom=32.dp)) {
            if (visible.isEmpty() && !busy) item { Text("暂无符合条件的文章",color=c.muted) }
            itemsIndexed(visible,key={_,row->row.id}) { index,row ->
                if(MojiTheme.mist) {
                    MistStory(Story(row.feed,row.title,row.url,"",!row.unread,row.saved),
                        remember(row){row.byline()},index==0,!busy){open(row)}
                } else Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(MojiTheme.corner(DesignTokens.ROW_RADIUS_DP)))
                    .background(if(MojiTheme.ivory)c.raised else c.surface)
                    .clickable(enabled=!busy){open(row)}.padding(16.dp)) {
                    Text(remember(row){(if(row.unread)"●  未读  ·  " else "")+row.byline()},
                        color=if(row.unread)c.accent else c.muted,fontSize=12.sp,maxLines=2,overflow=TextOverflow.Ellipsis)
                    Text(row.title,Modifier.padding(top=6.dp),color=if(row.unread)c.foreground else c.muted,
                        style=MaterialTheme.typography.titleMedium,maxLines=3,overflow=TextOverflow.Ellipsis)
                }
            }
            if (page.next != null) item {
                TextButton(onClick={refresh(true)},enabled=!busy,modifier=Modifier.fillMaxWidth()){Text("加载更早文章")}
            }
        }
    }
}
