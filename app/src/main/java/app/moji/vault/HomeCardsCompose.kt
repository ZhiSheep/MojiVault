package app.moji.vault

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** UI state is fed by MainActivity's existing lifecycle-aware, background data loaders. */
internal class HomeCardsCompose(
    private val onTime: Runnable,
    private val onNotification: Runnable,
    private val onKnowledge: Runnable,
    private val onCredit: Runnable,
) {
    private var data by mutableStateOf(HomeSnapshot())
    @Composable fun Content() {
        HomeCards(data, onTime, onNotification, onKnowledge, onCredit)
    }

    fun updateTime(name: String, caption: String, number: String, unit: String, description: String) {
        data = data.copy(name = name, caption = caption, number = number, unit = unit, timeDescription = description)
    }
    fun updateTimeCaption(caption: String) { data = data.copy(caption = caption) }
    fun updateNotification(count: String, source: String, description: String) {
        data = data.copy(count = count, source = source, notificationDescription = description)
    }
    fun updateNotificationSource(source: String) { data = data.copy(source = source) }
    fun updateKnowledge(count: String, caption: String, description: String) {
        data = data.copy(knowledgeCount = count, knowledgeCaption = caption, knowledgeDescription = description)
    }
    fun updateKnowledgeCaption(caption: String) { data = data.copy(knowledgeCaption = caption) }
    fun updateBackdrop(bitmap: Bitmap?, credit: String) { data = data.copy(bitmap = bitmap, credit = credit) }
}

private data class HomeSnapshot(
    val name: String = "记录一个重要的日子", val caption: String = "日期、纪念日与倒计时",
    val number: String = "", val unit: String = "", val count: String = "—", val source: String = "正在读取",
    val knowledgeCount: String = "—", val knowledgeCaption: String = "正在读取",
    val timeDescription: String = "时间记录", val notificationDescription: String = "今日通知",
    val knowledgeDescription: String = "知识库", val bitmap: Bitmap? = null, val credit: String = "",
)

@Composable
private fun HomeIcon(resource: Int, color: Color, modifier: Modifier = Modifier) {
    Image(painterResource(resource), contentDescription = null, colorFilter = ColorFilter.tint(color), modifier = modifier)
}

@Composable
private fun HomeCards(data: HomeSnapshot, onTime: Runnable, onNotification: Runnable,
                      onKnowledge: Runnable, onCredit: Runnable) {
    val c = MojiTheme.colors
    val apple = MojiTheme.style == 2
    val clock = if (apple) R.drawable.phosphor_clock else R.drawable.koboyo_clock
    val bell = if (apple) R.drawable.phosphor_bell else R.drawable.koboyo_bell
    val book = if (apple) R.drawable.phosphor_book_open_text else R.drawable.koboyo_book_open
    val image = data.bitmap?.takeUnless { it.isRecycled }
    val text = if (image == null) c.foreground else Color.White
    val secondary = if (image == null) c.muted else Color(0xffe3e3e3)
    val symbol = if (image != null) Color.White else if (apple) c.foreground else c.accent
    val cardBg = if (apple) c.surface else androidx.compose.ui.graphics.lerp(c.surface, c.action, .12f)
    Column(Modifier.fillMaxWidth()) {
        Spacer(Modifier.height(14.dp))
        Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(MojiTheme.corner(23))).background(cardBg)
            .clickable { onTime.run() }.semantics(mergeDescendants = true) { contentDescription = data.timeDescription }) {
            if (image != null) {
                Image(image.asImageBitmap(), contentDescription = null, modifier = Modifier.matchParentSize(), contentScale = ContentScale.Crop)
                Box(Modifier.matchParentSize().background(Brush.verticalGradient(listOf(Color(0xae000000), Color(0x99000000), Color(0xc0000000)))))
            }
            Column(Modifier.fillMaxWidth().padding(start = 18.dp, top = 16.dp, end = 18.dp, bottom = 17.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    HomeIcon(clock, symbol, Modifier.size(17.dp))
                    Spacer(Modifier.width(5.dp))
                    Text("时间记录", color = text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
                Spacer(Modifier.height(16.dp))
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(data.name, color = text, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Spacer(Modifier.height(6.dp))
                        Text(data.caption, color = secondary, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                    if (data.number.isNotEmpty()) {
                        Column(horizontalAlignment = Alignment.End) {
                            Text(data.number, color = if (image != null) Color.White else if (apple) c.foreground else c.accent,
                                fontSize = 40.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                            Text(data.unit, color = secondary, fontSize = 11.sp)
                        }
                    }
                }
                if (image != null && data.credit.isNotEmpty()) {
                    Spacer(Modifier.height(10.dp))
                    Text(data.credit, modifier = Modifier.clickable { onCredit.run() }
                        .semantics { contentDescription = "图片来源：" + data.credit }, color = Color(0xffe7e7e7),
                        fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        Spacer(Modifier.height(if (apple) 22.dp else 20.dp))
        Text("我的组件", modifier = Modifier.padding(start = if (apple) 4.dp else 0.dp),
            color = if (apple) c.muted else c.foreground, fontSize = if (apple) 14.sp else 17.sp,
            fontWeight = if (apple) FontWeight.Normal else FontWeight.SemiBold)
        Spacer(Modifier.height(10.dp))
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val stack = maxWidth < 306.dp || LocalConfiguration.current.fontScale >= 1.3f
            if (stack) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    HomeWidget("今日通知", data.count, "条", data.source, data.notificationDescription, bell, onNotification, Modifier.fillMaxWidth())
                    HomeWidget("知识库", data.knowledgeCount, "个", data.knowledgeCaption, data.knowledgeDescription, book, onKnowledge, Modifier.fillMaxWidth())
                }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    HomeWidget("今日通知", data.count, "条", data.source, data.notificationDescription, bell, onNotification, Modifier.weight(1f))
                    HomeWidget("知识库", data.knowledgeCount, "个", data.knowledgeCaption, data.knowledgeDescription, book, onKnowledge, Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun HomeWidget(title: String, value: String, unit: String, caption: String,
                       description: String, icon: Int, action: Runnable, modifier: Modifier = Modifier) {
    val c = MojiTheme.colors
    Column(modifier.clip(RoundedCornerShape(MojiTheme.corner(21))).background(c.surface)
        .clickable { action.run() }.semantics(mergeDescendants = true) { contentDescription = description }
        .heightIn(min = 120.dp).padding(15.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            HomeIcon(icon, if (MojiTheme.style == 2) c.foreground else c.accent, Modifier.size(17.dp))
            Spacer(Modifier.width(6.dp))
            Text(title, color = c.foreground, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        }
        Spacer(Modifier.height(14.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            Text(value, color = c.foreground, fontSize = 30.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
            Text(unit, modifier = Modifier.padding(start = 5.dp, bottom = 4.dp), color = c.muted, fontSize = 12.sp)
        }
        Spacer(Modifier.height(6.dp))
        Text(caption, color = c.muted, fontSize = 11.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}
