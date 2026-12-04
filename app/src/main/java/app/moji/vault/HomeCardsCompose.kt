package app.moji.vault

import androidx.compose.foundation.Image
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** UI state is fed by MainActivity's existing lifecycle-aware, background data loaders. */
internal class HomeCardsCompose(
    private val onTime: Runnable,
    private val onNotification: Runnable,
    private val onKnowledge: Runnable,
) {
    private var data by mutableStateOf(HomeSnapshot())
    @Composable fun Content() {
        HomeCards(data, onTime, onNotification, onKnowledge)
    }

    fun updateTime(name: String, caption: String, number: String, unit: String, description: String) {
        data = data.copy(name = name, caption = caption, number = number, unit = unit, timeDescription = description)
    }
    fun updateTimeCaption(caption: String) { data = data.copy(caption = caption) }
    fun updateNotification(count: String, source: String, description: String, hours: IntArray) {
        // The existing daily query already contains hourly counts; no extra database work or timer.
        val bars = if (hours.size >= 24) List(8) { index ->
            (index * 3 until index * 3 + 3).sumOf { hours[it].coerceAtLeast(0).toLong() }
                .coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
        } else emptyList()
        data = data.copy(count = count, source = source, notificationDescription = description, notificationBars = bars)
    }
    fun updateNotificationSource(source: String) {
        data = data.copy(count = "—", source = source, notificationDescription = "通知概览，$source", notificationBars = emptyList())
    }
    fun updateKnowledge(count: String, caption: String, description: String) {
        data = data.copy(knowledgeCount = count, knowledgeCaption = caption, knowledgeDescription = description)
    }
    fun updateKnowledgeCaption(caption: String) { data = data.copy(knowledgeCaption = caption) }
}

private data class HomeSnapshot(
    val name: String = "记录一个重要的日子", val caption: String = "日期、纪念日与倒计时",
    val number: String = "", val unit: String = "", val count: String = "—", val source: String = "正在读取",
    val notificationBars: List<Int> = emptyList(),
    val knowledgeCount: String = "—", val knowledgeCaption: String = "正在读取",
    val timeDescription: String = "时间记录", val notificationDescription: String = "今日通知",
    val knowledgeDescription: String = "知识库",
)

@Composable
private fun HomeIcon(resource: Int, color: Color, modifier: Modifier = Modifier) {
    Image(painterResource(resource), contentDescription = null, colorFilter = ColorFilter.tint(color), modifier = modifier)
}

@Composable
private fun HomeCards(data: HomeSnapshot, onTime: Runnable, onNotification: Runnable, onKnowledge: Runnable) {
    val c = MojiTheme.colors
    val apple = MojiTheme.style == 2
    val minimal = MojiTheme.style == 1
    val clock = if (apple) R.drawable.phosphor_clock else R.drawable.koboyo_clock
    val bell = if (apple) R.drawable.phosphor_bell else R.drawable.koboyo_bell
    val book = if (apple) R.drawable.phosphor_book_open_text else R.drawable.koboyo_book_open
    val text = c.foreground
    val secondary = c.muted
    val symbol = if (apple) c.foreground else c.accent
    val cardBg = when {
        apple -> c.surface
        minimal -> androidx.compose.ui.graphics.lerp(c.surface, c.foreground, .045f)
        else -> androidx.compose.ui.graphics.lerp(c.surface, c.action, .12f)
    }
    Column(Modifier.fillMaxWidth()) {
        Spacer(Modifier.height(14.dp))
        Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(MojiTheme.corner(23))).background(cardBg)
            .clickable { onTime.run() }.semantics(mergeDescendants = true) { contentDescription = data.timeDescription }) {
            Column(Modifier.fillMaxWidth().padding(start = 18.dp, top = if (minimal) 14.dp else 16.dp,
                end = 18.dp, bottom = if (minimal) 14.dp else 17.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    HomeIcon(clock, symbol, Modifier.size(17.dp))
                    Spacer(Modifier.width(5.dp))
                    Text("时间记录", color = text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
                Spacer(Modifier.height(if (minimal) 12.dp else 16.dp))
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(data.name, color = text, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Spacer(Modifier.height(6.dp))
                        Text(data.caption, color = secondary, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                    if (data.number.isNotEmpty()) {
                        Column(horizontalAlignment = Alignment.End) {
                            Text(data.number, color = if (apple) c.foreground else c.accent,
                                fontSize = if (minimal) 34.sp else 40.sp, fontWeight = FontWeight.Bold, maxLines = 1, style = TextStyle(fontFeatureSettings = "tnum"))
                            Text(data.unit, color = secondary, fontSize = 11.sp)
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(if (apple) 22.dp else 20.dp))
        Text("我的组件", modifier = Modifier.padding(start = if (apple) 4.dp else 0.dp),
            color = if (apple || minimal) c.muted else c.foreground, fontSize = if (apple || minimal) 14.sp else 17.sp,
            fontWeight = if (apple) FontWeight.Normal else FontWeight.SemiBold)
        Spacer(Modifier.height(10.dp))
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val stack = maxWidth < 306.dp || LocalConfiguration.current.fontScale >= 1.3f
            if (stack) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    HomeWidget("今日通知", data.count, "条", data.source, data.notificationDescription, bell, onNotification, Modifier.fillMaxWidth(), data.notificationBars)
                    HomeWidget("知识库", data.knowledgeCount, "个", data.knowledgeCaption, data.knowledgeDescription, book, onKnowledge, Modifier.fillMaxWidth())
                }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    HomeWidget("今日通知", data.count, "条", data.source, data.notificationDescription, bell, onNotification, Modifier.weight(1f), data.notificationBars)
                    HomeWidget("知识库", data.knowledgeCount, "个", data.knowledgeCaption, data.knowledgeDescription, book, onKnowledge, Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun HomeWidget(title: String, value: String, unit: String, caption: String,
                       description: String, icon: Int, action: Runnable, modifier: Modifier = Modifier,
                       distribution: List<Int> = emptyList()) {
    val c = MojiTheme.colors
    val minimal = MojiTheme.style == 1
    val showDistribution = minimal && distribution.any { it > 0 }
    Column(modifier.clip(RoundedCornerShape(MojiTheme.corner(21))).background(c.surface)
        .clickable { action.run() }.semantics(mergeDescendants = true) {
            contentDescription = description + if (showDistribution) "，包含今日分时分布" else ""
        }
        .heightIn(min = if (minimal) 104.dp else 120.dp).padding(15.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            HomeIcon(icon, if (MojiTheme.style == 2) c.foreground else c.accent, Modifier.size(17.dp))
            Spacer(Modifier.width(6.dp))
            Text(title, color = c.foreground, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        }
        Spacer(Modifier.height(if (minimal) 8.dp else 14.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
            Row(Modifier.weight(1f), verticalAlignment = Alignment.Bottom) {
                Text(value, Modifier.weight(1f, fill = false), color = c.foreground, fontSize = if (minimal) 24.sp else 30.sp,
                    fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    style = TextStyle(fontFeatureSettings = "tnum"))
                Text(unit, modifier = Modifier.padding(start = 5.dp, bottom = 4.dp), color = c.muted, fontSize = 12.sp)
            }
            if (showDistribution) {
                Spacer(Modifier.width(8.dp))
                NotificationMiniBars(distribution, Modifier.width(58.dp).height(24.dp).padding(bottom = 3.dp))
            }
        }
        Spacer(Modifier.height(if (minimal) 4.dp else 6.dp))
        Text(caption, color = c.muted, fontSize = if (minimal) 12.sp else 11.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

/** Eight three-hour buckets, drawn once from real counts and updated with the home snapshot. */
@Composable
private fun NotificationMiniBars(values: List<Int>, modifier: Modifier = Modifier) {
    val colors = MojiTheme.colors
    val highest = values.maxOrNull()?.coerceAtLeast(1) ?: 1
    Canvas(modifier) {
        val gap = 2.5.dp.toPx()
        val width = ((size.width - gap * (values.size - 1)) / values.size).coerceAtLeast(0f)
        val radius = CornerRadius(width / 2f)
        values.forEachIndexed { index, value ->
            val height = if (value <= 0) 2.dp.toPx() else (size.height * value.toFloat() / highest).coerceAtLeast(3.dp.toPx())
            val color = if (value <= 0) colors.line else if (value == highest) colors.foreground else colors.muted
            drawRoundRect(color, topLeft = Offset(index * (width + gap), size.height - height),
                size = Size(width, height), cornerRadius = radius)
        }
    }
}
