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
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.ui.semantics.heading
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
    private val onVault: Runnable,
) {
    private var data by mutableStateOf(HomeSnapshot())
    @Composable fun Content() {
        HomeCards(data, onTime, onNotification, onKnowledge, onVault)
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
        data = data.copy(count = count, source = source, notificationDescription = description, notificationBars = bars,
            notificationHours = if (hours.size >= 24) hours.take(24).map { it.coerceAtLeast(0) } else emptyList())
    }
    fun updateNotificationSource(source: String) {
        data = data.copy(count = "—", source = source, notificationDescription = "通知概览，$source", notificationBars = emptyList(), notificationHours = emptyList())
    }
    fun updateKnowledge(count: String, caption: String, description: String) {
        data = data.copy(knowledgeCount = count, knowledgeCaption = caption, knowledgeDescription = description)
    }
    fun updateKnowledgeCaption(caption: String) { data = data.copy(knowledgeCaption = caption) }
}

private data class HomeSnapshot(
    val name: String = "记录一个重要的日子", val caption: String = "日期、纪念日与倒计时",
    val number: String = "", val unit: String = "", val count: String = "—", val source: String = "正在读取",
    val notificationBars: List<Int> = emptyList(), val notificationHours: List<Int> = emptyList(),
    val knowledgeCount: String = "—", val knowledgeCaption: String = "正在读取",
    val timeDescription: String = "时间记录", val notificationDescription: String = "今日通知",
    val knowledgeDescription: String = "知识库",
)

@Composable
private fun HomeIcon(resource: Int, color: Color, modifier: Modifier = Modifier) {
    Image(painterResource(resource), contentDescription = null, colorFilter = ColorFilter.tint(color), modifier = modifier)
}

@Composable
private fun HomeCards(data: HomeSnapshot, onTime: Runnable, onNotification: Runnable, onKnowledge: Runnable, onVault: Runnable) {
    if (MojiTheme.onyx) {
        OnyxHome(data, onTime, onNotification, onKnowledge, onVault)
        return
    }
    if (MojiTheme.ivory) {
        IvoryHome(data, onTime, onNotification, onKnowledge)
        return
    }
    if (MojiTheme.coral) {
        CoralHome(data, onTime, onNotification, onKnowledge)
        return
    }
    if (MojiTheme.style == 3) {
        WorkspaceHome(data, onTime, onNotification, onKnowledge)
        return
    }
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
private fun IvoryHome(data: HomeSnapshot, onTime: Runnable, onNotification: Runnable, onKnowledge: Runnable) {
    val c = MojiTheme.colors
    Column(Modifier.fillMaxWidth().padding(top = 26.dp)) {
        Column(Modifier.fillMaxWidth().clickable { onNotification.run() }
            .semantics(mergeDescendants = true) { contentDescription = data.notificationDescription }
            .heightIn(min = 88.dp).padding(vertical = 8.dp)) {
            Text("今日通知", color = c.muted, fontSize = 13.sp)
            Text(if (data.count == "—") "通知记录" else "${data.count} 条通知", Modifier.padding(top = 6.dp),
                color = c.foreground, fontSize = 25.sp, fontWeight = FontWeight.SemiBold,
                fontFamily = androidx.compose.ui.text.font.FontFamily.Serif, style = TextStyle(fontFeatureSettings = "tnum"))
            Text(data.source, Modifier.padding(top = 5.dp), color = c.muted, fontSize = 13.sp,
                maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.fillMaxWidth().padding(top = 15.dp).height(1.dp).background(c.line))
        IvoryHomeRow("时间记录", data.name, data.caption, data.number, data.unit,
            data.timeDescription, Color(DesignTokens.IVORY_BLUE), onTime)
        Spacer(Modifier.fillMaxWidth().height(1.dp).background(c.line))
        IvoryHomeRow("知识库", "笔记与网页", data.knowledgeCaption, data.knowledgeCount, "",
            data.knowledgeDescription, Color(DesignTokens.IVORY_BLUSH), onKnowledge)
        Spacer(Modifier.fillMaxWidth().height(1.dp).background(c.line))
    }
}

@Composable
private fun IvoryHomeRow(label: String, title: String, caption: String, value: String, unit: String,
                         description: String, marker: Color, action: Runnable) {
    val c = MojiTheme.colors
    Row(Modifier.fillMaxWidth().heightIn(min = 94.dp).clickable { action.run() }
        .semantics(mergeDescendants = true) { contentDescription = description }.padding(vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Spacer(Modifier.width(3.dp).height(48.dp).clip(RoundedCornerShape(50)).background(marker.copy(alpha = if (MojiTheme.isDark) .7f else 1f)))
        Column(Modifier.weight(1f).padding(start = 14.dp, end = 8.dp)) {
            Text(label, color = c.muted, fontSize = 12.sp)
            Text(title, Modifier.padding(top = 4.dp), color = c.foreground, fontSize = 18.sp, fontWeight = FontWeight.Medium,
                fontFamily = androidx.compose.ui.text.font.FontFamily.Serif, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(caption, Modifier.padding(top = 4.dp), color = c.muted, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        if (value.isNotEmpty()) Text(value + unit, color = c.foreground, fontSize = 17.sp,
            fontWeight = FontWeight.SemiBold, maxLines = 1, style = TextStyle(fontFeatureSettings = "tnum"))
    }
}

@Composable
private fun CoralHome(data: HomeSnapshot, onTime: Runnable, onNotification: Runnable, onKnowledge: Runnable) {
    val c = MojiTheme.colors
    Column(Modifier.fillMaxWidth().padding(top = 20.dp)) {
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(c.surface)
            .clickable { onNotification.run() }.semantics(mergeDescendants = true) { contentDescription = data.notificationDescription }
            .padding(20.dp)) {
            Text("今日通知", color = c.muted, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            Row(Modifier.padding(top = 7.dp), verticalAlignment = Alignment.Bottom) {
                Text(data.count, color = c.foreground, fontSize = 44.sp, fontWeight = FontWeight.Bold,
                    maxLines = 1, style = TextStyle(fontFeatureSettings = "tnum"))
                if (data.count != "—") Text("条", Modifier.padding(start = 5.dp, bottom = 8.dp), color = c.muted, fontSize = 16.sp)
            }
            Text(data.source, color = c.muted, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (data.notificationBars.any { it > 0 })
                NotificationMiniBars(data.notificationBars, Modifier.fillMaxWidth().padding(top = 14.dp).height(44.dp))
        }
        Text("时间记录", Modifier.padding(top = 24.dp, bottom = 10.dp).semantics { heading() },
            color = c.foreground, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        CoralHomeRow(data.name, data.caption, data.number, data.unit, data.timeDescription, R.drawable.phosphor_clock, onTime)
        Text("知识库", Modifier.padding(top = 24.dp, bottom = 10.dp).semantics { heading() },
            color = c.foreground, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        CoralHomeRow("笔记与网页", data.knowledgeCaption, data.knowledgeCount, "", data.knowledgeDescription,
            R.drawable.phosphor_book_open_text, onKnowledge)
    }
}

@Composable
private fun CoralHomeRow(title: String, caption: String, value: String, unit: String, description: String,
                         icon: Int, action: Runnable) {
    val c = MojiTheme.colors
    val tint = Color(DesignTokens.coralTint(if (MojiTheme.isDark) 0 else 1))
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(c.surface)
        .clickable { action.run() }.semantics(mergeDescendants = true) { contentDescription = description }
        .heightIn(min = 86.dp).padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(42.dp).clip(RoundedCornerShape(50)).background(tint), contentAlignment = Alignment.Center) {
            HomeIcon(icon, c.accent, Modifier.size(20.dp))
        }
        Column(Modifier.weight(1f).padding(start = 13.dp, end = 8.dp)) {
            Text(title, color = c.foreground, fontSize = 16.sp, fontWeight = FontWeight.SemiBold,
                maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(caption, Modifier.padding(top = 4.dp), color = c.muted, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        if (value.isNotEmpty()) Text(value + unit, color = c.foreground, fontSize = 18.sp,
            fontWeight = FontWeight.Bold, maxLines = 1, style = TextStyle(fontFeatureSettings = "tnum"))
    }
}

@Composable
private fun OnyxHome(data: HomeSnapshot, onTime: Runnable, onNotification: Runnable, onKnowledge: Runnable, onVault: Runnable) {
    val c = MojiTheme.colors
    val type = MojiTheme.type
    Column(Modifier.fillMaxWidth().padding(top = 16.dp)) {
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(DesignTokens.ROW_RADIUS_DP.dp)).background(c.surface)
            .clickable { onNotification.run() }
            .semantics(mergeDescendants = true) { contentDescription = data.notificationDescription }
            .padding(horizontal = MojiTheme.space.card, vertical = 14.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                HomeIcon(R.drawable.phosphor_bell, c.foreground, Modifier.size(20.dp))
                Text("今日通知", Modifier.weight(1f).padding(start = 9.dp), color = c.foreground,
                    style = type.rowTitle)
                HomeIcon(R.drawable.phosphor_caret_right, c.muted, Modifier.size(16.dp))
            }
            Spacer(Modifier.height(8.dp))
            Text(if (data.count == "—") "—" else "${data.count} 条", color = c.foreground, style = type.metric, maxLines = 1)
            Text(data.source, Modifier.padding(top = 4.dp), color = c.muted, style = type.caption,
                maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (data.notificationBars.any { it > 0 }) {
                NotificationMiniBars(data.notificationBars, Modifier.fillMaxWidth().padding(top = 10.dp).height(32.dp))
            }
        }
        Spacer(Modifier.height(22.dp))
        Text("常用入口", Modifier.padding(start = 14.dp).semantics { heading() }, color = c.muted,
            fontSize = 14.sp, fontWeight = FontWeight.Medium)
        Spacer(Modifier.height(7.dp))
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(DesignTokens.ROW_RADIUS_DP.dp)).background(c.surface)) {
            OnyxEntry(R.drawable.phosphor_clock, "时间记录", data.name, data.timeDescription,
                if (data.number.isEmpty()) "" else data.number + data.unit, onTime)
            OnyxEntryDivider()
            OnyxEntry(R.drawable.phosphor_book_open_text, "知识库", data.knowledgeCaption,
                data.knowledgeDescription, "", onKnowledge)
            OnyxEntryDivider()
            OnyxEntry(R.drawable.phosphor_lock_key, "密码库", "账号与历史密码", "打开密码库", "", onVault)
        }
    }
}

@Composable
private fun OnyxEntry(icon: Int, title: String, detail: String, description: String, value: String, onClick: Runnable) {
    val c = MojiTheme.colors
    val type = MojiTheme.type
    val inlineValue = LocalConfiguration.current.fontScale < 1.3f
    Row(Modifier.fillMaxWidth().heightIn(min = 58.dp).clickable { onClick.run() }
        .semantics(mergeDescendants = true) { contentDescription = description }
        .padding(horizontal = 14.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(34.dp).clip(RoundedCornerShape(10.dp)).background(c.raised), contentAlignment = Alignment.Center) {
            HomeIcon(icon, c.foreground, Modifier.size(19.dp))
        }
        Column(Modifier.weight(1f).padding(start = 10.dp, end = 6.dp)) {
            Text(title, color = c.foreground, style = type.rowTitle,
                maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (detail.isNotBlank()) Text(detail, Modifier.padding(top = 3.dp), color = c.muted, style = type.caption,
                maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (value.isNotEmpty() && !inlineValue) Text(value, Modifier.padding(top = 3.dp), color = c.muted,
                style = type.caption.copy(fontFeatureSettings = "tnum"))
        }
        if (value.isNotEmpty() && inlineValue) {
            Text(value, Modifier.padding(end = 4.dp).widthIn(max = 70.dp), color = c.muted, fontSize = 13.sp,
                maxLines = 1, overflow = TextOverflow.Ellipsis, style = TextStyle(fontFeatureSettings = "tnum"))
        }
        HomeIcon(R.drawable.phosphor_caret_right, c.muted, Modifier.size(16.dp))
    }
}

@Composable
private fun OnyxEntryDivider() {
    Spacer(Modifier.fillMaxWidth().padding(start = 58.dp, end = 14.dp).height(1.dp).background(MojiTheme.colors.line))
}

/** One overview of existing local data. No history is synthesized for the chart. */
@Composable
private fun WorkspaceHome(data: HomeSnapshot, onTime: Runnable, onNotification: Runnable, onKnowledge: Runnable) {
    val c = MojiTheme.colors
    Column(Modifier.fillMaxWidth()) {
        WorkspaceHomeTitle("概览", Modifier.padding(top = 22.dp))
        Spacer(Modifier.height(10.dp))
        BoxWithConstraints(Modifier.fillMaxWidth().clip(RoundedCornerShape(MojiTheme.corner(12))).background(c.surface)) {
            val stacked = maxWidth < 300.dp || LocalConfiguration.current.fontScale >= 1.3f
            if (stacked) {
                Column(Modifier.padding(horizontal = 14.dp)) {
                    WorkspaceMetric("今日通知", data.count, "条", data.notificationDescription, onNotification, Modifier.fillMaxWidth())
                    Spacer(Modifier.fillMaxWidth().height(1.dp).background(c.line))
                    WorkspaceMetric("知识库", data.knowledgeCount, "条", data.knowledgeDescription, onKnowledge, Modifier.fillMaxWidth())
                    Spacer(Modifier.fillMaxWidth().height(1.dp).background(c.line))
                    WorkspaceMetric("最近时间", data.number.ifEmpty { "—" }, data.unit, data.timeDescription, onTime, Modifier.fillMaxWidth())
                }
            } else {
                Row(Modifier.fillMaxWidth().padding(vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                    WorkspaceMetric("今日通知", data.count, "条", data.notificationDescription, onNotification, Modifier.weight(1f))
                    Spacer(Modifier.width(1.dp).height(48.dp).background(c.line))
                    WorkspaceMetric("知识库", data.knowledgeCount, "条", data.knowledgeDescription, onKnowledge, Modifier.weight(1f))
                    Spacer(Modifier.width(1.dp).height(48.dp).background(c.line))
                    WorkspaceMetric("最近时间", data.number.ifEmpty { "—" }, data.unit, data.timeDescription, onTime, Modifier.weight(1f))
                }
            }
        }
        WorkspaceHomeTitle("时间记录", Modifier.padding(top = 24.dp))
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(MojiTheme.corner(12))).background(c.surface)
            .clickable { onTime.run() }.semantics(mergeDescendants = true) { contentDescription = data.timeDescription }
            .heightIn(min = 76.dp).padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(7.dp).clip(RoundedCornerShape(50)).background(if (MojiTheme.isDark) Color(0xff719dea) else Color(0xff4778c4)))
            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                Text(data.name, color = c.foreground, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(data.caption, Modifier.padding(top = 5.dp), color = c.muted, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            HomeIcon(R.drawable.koboyo_chevron_right, c.muted, Modifier.size(18.dp))
        }
        WorkspaceHomeTitle("通知动态", Modifier.padding(top = 24.dp))
        Spacer(Modifier.height(10.dp))
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(MojiTheme.corner(12))).background(c.surface)
            .clickable { onNotification.run() }.semantics(mergeDescendants = true) {
                contentDescription = data.notificationDescription + if (data.notificationHours.isNotEmpty()) "，包含今日每小时分布" else ""
            }.padding(horizontal = 16.dp, vertical = 14.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("今日通知", Modifier.weight(1f), color = c.foreground, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                Text(data.count + if (data.count == "—") "" else " 条", color = c.success, fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold, style = TextStyle(fontFeatureSettings = "tnum"))
            }
            Text(data.source, Modifier.padding(top = 5.dp), color = c.muted, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (data.notificationHours.isNotEmpty()) {
                Spacer(Modifier.height(14.dp))
                WorkspaceHourGrid(data.notificationHours, Modifier.fillMaxWidth().height(11.dp))
                Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("00:00", color = c.muted, fontSize = 10.sp, style = TextStyle(fontFeatureSettings = "tnum"))
                    Text("24:00", color = c.muted, fontSize = 10.sp, style = TextStyle(fontFeatureSettings = "tnum"))
                }
            }
        }
    }
}

@Composable
private fun WorkspaceHomeTitle(title: String, modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        WorkspaceHeadingMark()
        Text(title, Modifier.semantics { heading() }, color = MojiTheme.titleColor, fontSize = 15.sp, fontWeight = MojiTheme.sectionWeight)
    }
}

@Composable
private fun WorkspaceMetric(title: String, value: String, unit: String, description: String, action: Runnable, modifier: Modifier) {
    val c = MojiTheme.colors
    Column(modifier.clickable { action.run() }.semantics(mergeDescendants = true) { contentDescription = description }
        .heightIn(min = 64.dp).padding(horizontal = 14.dp, vertical = 7.dp)) {
        Text(title, color = c.muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Row(Modifier.padding(top = 7.dp), verticalAlignment = Alignment.Bottom) {
            Text(value, Modifier.weight(1f, fill = false), color = MojiTheme.numberColor, fontSize = if (value.length > 4) 19.sp else 23.sp,
                fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, style = TextStyle(fontFeatureSettings = "tnum"))
            if (unit.isNotEmpty() && value != "—") Text(unit, Modifier.padding(start = 3.dp, bottom = 3.dp), color = c.muted, fontSize = 10.sp, maxLines = 1)
        }
    }
}

@Composable
private fun WorkspaceHourGrid(values: List<Int>, modifier: Modifier) {
    val c = MojiTheme.colors
    val maximum = values.maxOrNull()?.coerceAtLeast(1) ?: 1
    Canvas(modifier) {
        val gap = 3.dp.toPx()
        val width = ((size.width - gap * 23) / 24).coerceAtLeast(0f)
        values.take(24).forEachIndexed { index, count ->
            val color = if (count == 0) c.line else c.success.copy(alpha = (.25f + .75f * count.toFloat() / maximum).coerceIn(.25f, 1f))
            drawRoundRect(color, Offset(index * (width + gap), 0f), Size(width, size.height), CornerRadius(2.dp.toPx()))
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
