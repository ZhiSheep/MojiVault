package app.moji.vault

import android.content.Context
import android.graphics.Bitmap
import android.util.LruCache
import android.view.View
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.asCoroutineDispatcher
import java.util.concurrent.Executors
import java.time.LocalDate
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.function.IntConsumer

/** UI-only presentation; the Activity owns queries, settings, and permissions. */
internal object NotificationBody {
    @JvmStatic fun statistics(owner: NotificationsActivity, report: NotificationsActivity.Report,
        day: LocalDate, week: Boolean, source: String, authorized: Boolean, connected: Boolean, configured: Boolean,
        animate: Boolean): View = ComposeView(owner).apply {
        setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
        setContent { val ap = rememberMojiAppearance(); MojiTheme(ap.style, ap.theme) {
            StatsBody(owner, report, day, week, source, authorized, connected, configured, animate)
        } }
    }
    @JvmStatic fun records(owner: NotificationsActivity, report: NotificationsActivity.Report,
        take: Int, hour: Int, query: String, retention: String): View = ComposeView(owner).apply {
        setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
        setContent { val ap = rememberMojiAppearance(); MojiTheme(ap.style, ap.theme) {
            RecordsBody(owner, report, take, hour, query, retention)
        } }
    }
}
private val NDATE = DateTimeFormatter.ofPattern("M月d日")
private val NCLOCK = DateTimeFormatter.ofPattern("HH:mm")
private val notificationIcons = LruCache<String, Bitmap>(96)
private val iconWorker = Executors.newSingleThreadExecutor().asCoroutineDispatcher()
private fun nTime(t: Long, formatter: DateTimeFormatter) = formatter.format(Instant.ofEpochMilli(t).atZone(ZoneId.systemDefault()))
private fun nRange(h: Int) = String.format(Locale.ROOT, "%02d:00–%02d:59", h, h + 2)

@Composable internal fun NCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.fillMaxWidth().clip(RoundedCornerShape(MojiTheme.corner(23)))
        .background(MojiTheme.colors.surface).padding(horizontal = 17.dp, vertical = 16.dp), content = content)
}
@Composable internal fun NText(text: String, size: Int = 14, bold: Boolean = false,
    color: Color = MojiTheme.colors.foreground, modifier: Modifier = Modifier, max: Int = Int.MAX_VALUE, tabular: Boolean = false) {
    Text(text, modifier, color = color, fontSize = size.sp,
        fontWeight = if (bold) FontWeight.SemiBold else FontWeight.Normal,
        maxLines = max, overflow = TextOverflow.Ellipsis,
        style = if (tabular) androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum") else androidx.compose.ui.text.TextStyle.Default)
}
@Composable internal fun NDivider() { Spacer(Modifier.fillMaxWidth().height(1.dp).background(MojiTheme.colors.line)) }
@Composable internal fun NLink(text: String, action: () -> Unit) {
    Box(Modifier.heightIn(min = 48.dp).clip(RoundedCornerShape(MojiTheme.corner(16)))
        .clickable(onClick = action).padding(horizontal = 8.dp), contentAlignment = Alignment.Center) {
        NText(text, 13, true, MojiTheme.colors.accent)
    }
}
@Composable internal fun NAppIcon(pkg: String) {
    val context = LocalContext.current.applicationContext
    var bitmap by remember(pkg) { mutableStateOf(notificationIcons.get(pkg)) }
    LaunchedEffect(pkg) {
        if (bitmap != null) return@LaunchedEffect
        bitmap = withContext(iconWorker) {
            try { context.packageManager.getApplicationIcon(pkg).toBitmap(72, 72).also { notificationIcons.put(pkg,it) } }
            catch (_: Exception) { null }
        }
    }
    Box(Modifier.size(36.dp).clip(RoundedCornerShape(MojiTheme.corner(12))).background(MojiTheme.colors.raised), Alignment.Center) {
        val icon = bitmap
        if (icon != null) Image(icon.asImageBitmap(), null, Modifier.size(32.dp))
        else Image(painterResource(if (MojiTheme.style == 2) R.drawable.phosphor_bell else R.drawable.koboyo_bell), null,
            Modifier.size(18.dp), colorFilter = ColorFilter.tint(MojiTheme.colors.muted))
    }
}
@Composable private fun RecordRow(owner: NotificationsActivity, item: NotificationStore.Item) {
    val colors = MojiTheme.colors
    val appName = owner.notificationName(item.pkg)
    Row(Modifier.fillMaxWidth().heightIn(min = 60.dp).clip(RoundedCornerShape(MojiTheme.corner(12)))
        .clickable { owner.notificationOpenRecord(item) }.padding(vertical = 9.dp, horizontal = 2.dp),
        verticalAlignment = Alignment.CenterVertically) {
        NAppIcon(item.pkg); Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            NText(item.last.title.ifEmpty { appName }, 15, true, max = 1)
            Spacer(Modifier.height(3.dp)); NText(item.last.body.ifEmpty { appName }, 12, color = colors.muted, max = 1)
        }
        Spacer(Modifier.width(6.dp)); NText(nTime(item.last.at, NCLOCK), 12, color = colors.muted)
    }
    NDivider()
}
@Composable private fun StatsBody(owner: NotificationsActivity, r: NotificationsActivity.Report,
    day: LocalDate, week: Boolean, source: String, authorized: Boolean, connected: Boolean, configured: Boolean, animate: Boolean) {
    val c = MojiTheme.colors
    val sourceLabel = if (source.isEmpty()) "全部应用" else owner.notificationName(source)
    val span = if (week) "${NDATE.format(day.minusDays(6))} – ${NDATE.format(day)}" else if (day == LocalDate.now()) "今天" else NDATE.format(day)
    Column(Modifier.fillMaxWidth().padding(top = 12.dp)) {
        NCard {
            NText("收到的通知", 15, true)
            Spacer(Modifier.height(5.dp)); NText("$span · $sourceLabel", 12, color = c.muted, max = 1)
            Spacer(Modifier.height(14.dp)); Row(verticalAlignment = Alignment.Bottom) {
                NText(r.total.toString(), 44, true, tabular = true); NText("条", 12, color = c.muted, modifier = Modifier.padding(start = 7.dp, bottom = 7.dp))
            }
            val delta = r.total - r.previous
            val comparison = if (week) { if (r.total > 0) "日均 ${String.format(Locale.CHINA, "%.1f", r.total / 7.0)} 条" else "" }
                else if (r.total == 0 && r.previous == 0) "" else if (delta == 0) "与前日相同" else "较前日${if (delta > 0) "多" else "少"} ${kotlin.math.abs(delta)} 条"
            Row(Modifier.fillMaxWidth().padding(top = 3.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                NText("${r.apps.size} 个应用来源", 12, color = c.muted); NText(comparison, 12, color = c.muted)
            }
            if (r.total > 0) {
                Spacer(Modifier.height(18.dp)); NDivider(); Spacer(Modifier.height(17.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    NText(if (week) "每日分布" else "时段分布", 15, true); NText("点击查看记录", 12, color = c.muted)
                }
                Spacer(Modifier.height(11.dp))
                val labels = Array(r.bins.size) { if (week) day.minusDays((6-it).toLong()).dayOfMonth.toString() else String.format(Locale.ROOT, "%02d", it*3) }
                val desc = Array(r.bins.size) { "${if (week) NDATE.format(day.minusDays((6-it).toLong())) else nRange(it*3)}，${r.bins[it]} 条通知，查看记录" }
                Histogram(r.bins, labels, desc, animate, IntConsumer { owner.notificationSelectChart(it) })
            }
        }
        val recentError = owner.notificationRecentError()
        if (!authorized || !connected || !configured || recentError || (r.total == 0 && r.records.isEmpty())) {
            Spacer(Modifier.height(10.dp)); NCard {
                val title = when { !authorized -> "开启通知访问"; !connected -> "通知服务未连接"; !configured -> "选择记录来源"; recentError -> "部分通知未能保存"; else -> "等待新通知" }
                val hint = when {
                    !authorized -> "授权后，还需要选择要记录的应用。"
                    !connected -> "点击重新连接；连接期间的通知可能无法补录。"
                    !configured -> "选择应用，并开启记录内容或仅计数。"
                    recentError -> "过去一天有通知未能读取或保存；请检查可用存储空间。"
                    else -> "已连接。所选应用产生新的系统通知后会显示在这里。"
                }
                Column(Modifier.fillMaxWidth().heightIn(min = 60.dp).clickable {
                    when { !authorized -> owner.notificationAccess(); !connected -> owner.notificationReconnect(); recentError -> owner.notificationStorage(); else -> owner.notificationScope() }
                }) {
                    NText(title, 16, true)
                    Spacer(Modifier.height(3.dp)); NText(hint, 12, color = c.muted, max = 2)
                }
                if (!authorized) NLink("先选择应用") { owner.notificationScope() }
            }
        }
        if (r.total > 0 || r.records.isNotEmpty()) {
            Spacer(Modifier.height(12.dp)); NCard {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    NText("应用来源", 17, true, modifier = Modifier.semantics { heading() }); NText("${r.apps.size} 个", 12, color = c.muted)
                }
                if (r.apps.isEmpty()) NText("所选时间内还没有通知记录。", 12, color = c.muted, modifier = Modifier.padding(top = 8.dp))
                else r.apps.entries.sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { owner.notificationName(it.key).lowercase(Locale.ROOT) }).forEachIndexed { i, e ->
                    if (i == 0) Spacer(Modifier.height(8.dp))
                    Row(Modifier.fillMaxWidth().heightIn(min = 58.dp).clickable { owner.notificationDrillApp(e.key) }.padding(vertical = 7.dp)
                        .semantics { contentDescription = "${owner.notificationName(e.key)}，${e.value} 条通知，查看记录" }, verticalAlignment = Alignment.CenterVertically) {
                        NAppIcon(e.key); Spacer(Modifier.width(11.dp))
                        Column(Modifier.weight(1f)) {
                            NText(owner.notificationName(e.key), 14, true, max = 1); Spacer(Modifier.height(7.dp))
                            Box(Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(4.dp)).background(c.raised)) {
                                Box(Modifier.fillMaxWidth((e.value.toFloat()/r.total.coerceAtLeast(1)).coerceIn(0f,1f)).height(4.dp)
                                    .background(if (MojiTheme.style == 2) c.accent else c.foreground))
                            }
                        }
                        Spacer(Modifier.width(13.dp)); Column(horizontalAlignment = Alignment.End) {
                            NText("${e.value} 条", 14, true); NText("${if (r.total == 0) 0 else (e.value*100f/r.total).toInt()}%", 12, color = c.muted)
                        }
                    }
                    if (i < r.apps.size - 1) NDivider()
                }
            }
            Spacer(Modifier.height(12.dp)); NCard {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    NText("最近通知", 17, true, modifier = Modifier.weight(1f).semantics { heading() }); NLink("全部记录 ›") { owner.notificationViewAll() }
                }
                if (r.records.isEmpty()) NText(if (r.total == 0) "有新记录时会显示在这里。" else "所选范围没有保留正文的通知。", 12, color = c.muted)
                r.records.forEach { RecordRow(owner, it) }
            }
        }
        if (r.total > 0) NText("通知更新也计入统计，数量不一定等于消息数。", 12, color = c.muted, modifier = Modifier.padding(top = 12.dp))
        if (r.summaries > 0) NText("已排除 ${r.summaries} 条分组摘要。", 12, color = c.muted, modifier = Modifier.padding(top = 12.dp))
    }
}
@Composable private fun RecordsBody(owner: NotificationsActivity, r: NotificationsActivity.Report,
    take: Int, hour: Int, query: String, retention: String) {
    val c = MojiTheme.colors
    NCard(Modifier.padding(top = 12.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            NText("通知记录", 19, true); NText("${if (hour >= 0) r.bins[hour/3] else r.total} 条新增", 12, color = c.muted)
        }
        if (r.records.isEmpty()) {
            Spacer(Modifier.height(8.dp)); NText(if (query.isEmpty()) "没有可查看的正文" else "没有匹配的通知", 16, true)
            Spacer(Modifier.height(5.dp)); NText(if (query.isEmpty()) "请为所选应用开启「记录内容与数量」。仅计数来源只显示统计；正文保存时间：$retention。" else "可以更换日期、应用或搜索词。", 14, color = c.muted)
            Row { NLink("清除筛选") { owner.notificationClearFilters() }; NLink("设置记录范围") { owner.notificationScope() } }
        } else {
            var last = ""; val bands = arrayOf("凌晨", "上午", "下午", "晚间")
            r.records.take(take).forEach { item ->
                val t = Instant.ofEpochMilli(item.last.at).atZone(ZoneId.systemDefault()); val seg = t.hour / 6
                val period = NDATE.format(t) + " · " + bands[seg]
                if (period != last) {
                    Row(Modifier.fillMaxWidth().padding(top = 15.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                        NText(period, 14, true); NText(String.format(Locale.ROOT, "%02d:00–%02d:59", seg*6, seg*6+5), 12, color = c.muted)
                    }; last = period
                }
                RecordRow(owner, item)
            }
            if (r.records.size > take) NLink("显示更多") { owner.notificationMore() }
        }
    }
}
