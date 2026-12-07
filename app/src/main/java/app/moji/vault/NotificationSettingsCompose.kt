package app.moji.vault

import android.view.View
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.function.IntConsumer

/** Settings content is Compose; permission pickers and destructive confirmation remain system dialogs. */
internal object NotificationSettingsCompose {
    @JvmStatic fun settings(owner: NotificationsActivity, week: Boolean, day: String, source: String, retention: String): View =
        ComposeView(owner).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
            setContent { val a = rememberMojiAppearance(); MojiTheme(a.style, a.theme) {
                SettingsContent(owner, week, day, source, retention)
            } }
        }
    @JvmStatic fun storage(owner: NotificationsActivity, current: Int, exporting: Boolean, busy: Boolean): View =
        ComposeView(owner).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
            setContent { val a = rememberMojiAppearance(); MojiTheme(a.style, a.theme) {
                StorageContent(owner, current, exporting, busy)
            } }
        }
}
@Composable private fun SIcon(name: String) {
    val c = MojiTheme.colors
    val res = when (name) {
        "clock" -> if (MojiTheme.referenceIcons) R.drawable.phosphor_clock else R.drawable.koboyo_clock
        "grid" -> if (MojiTheme.referenceIcons) R.drawable.phosphor_squares_four else R.drawable.lucide_layout_grid
        "history" -> if (MojiTheme.referenceIcons) R.drawable.phosphor_clock_counter_clockwise else R.drawable.lucide_history
        "upload" -> if (MojiTheme.referenceIcons) R.drawable.phosphor_upload_simple else R.drawable.koboyo_upload
        else -> if (MojiTheme.referenceIcons) R.drawable.phosphor_bell else R.drawable.koboyo_bell
    }
    Box(Modifier.size(40.dp).clip(RoundedCornerShape(MojiTheme.corner(13))).background(c.raised), Alignment.Center) {
        Image(painterResource(res), null, Modifier.size(20.dp), colorFilter = ColorFilter.tint(c.accent))
    }
}
@Composable private fun SRow(icon: String, title: String, hint: String, end: String = "", enabled: Boolean = true, action: () -> Unit) {
    val c = MojiTheme.colors
    Row(Modifier.fillMaxWidth().heightIn(min = 62.dp).clip(RoundedCornerShape(MojiTheme.corner(13)))
        .clickable(enabled = enabled, onClick = action).padding(vertical = 9.dp, horizontal = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        SIcon(icon); Spacer(Modifier.width(12.dp)); Column(Modifier.weight(1f)) {
            NText(title, 16, true); if (hint.isNotEmpty()) { Spacer(Modifier.height(3.dp)); NText(hint, 12, color = c.muted, max = 2) }
        }
        if (end.isNotEmpty()) NText(end, 12, color = c.accent, modifier = Modifier.padding(start = 6.dp))
    }
}
@Composable private fun SButton(text: String, action: () -> Unit) {
    val c = MojiTheme.colors
    Button(onClick = action, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
        shape = RoundedCornerShape(MojiTheme.corner(15)), colors = ButtonDefaults.buttonColors(containerColor = c.action, contentColor = c.onAction)) {
        Text(text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
    }
}
@Composable private fun SHeading(text: String) {
    NText(text, 19, true, modifier = Modifier.padding(top = 14.dp).semantics { heading() })
}
@Composable private fun SettingsContent(owner: NotificationsActivity, week: Boolean, day: String, source: String, retention: String) {
    val c = MojiTheme.colors
    Column(Modifier.fillMaxWidth().padding(top = 8.dp)) {
        NText("查看范围", 25, true, modifier = Modifier.semantics { heading() })
        Spacer(Modifier.height(18.dp)); NCard {
            NText("时间范围", 15, true, modifier = Modifier.semantics { heading() }); Spacer(Modifier.height(10.dp))
            Segments(arrayOf("单日", "近 7 日"), if (week) 1 else 0, IntConsumer { owner.notificationPeriod(it) })
            Spacer(Modifier.height(6.dp)); SRow("clock", if (week) "结束日期" else "选择日期", if (week) "展示所选日期之前的 7 天" else "查看所选日期的通知", day) { owner.notificationPickDay() }
        }
        Spacer(Modifier.height(12.dp)); NCard { SRow("grid", "筛选应用", source) { owner.notificationPickSource() } }
        NText("统计包含通知更新，不包含分组摘要。", 12, color = c.muted, modifier = Modifier.padding(top = 9.dp))
        NText("记录与权限", 17, true, modifier = Modifier.padding(top = 22.dp).semantics { heading() })
        Spacer(Modifier.height(10.dp)); NCard {
            SRow("bell", "记录来源与广告处理", "选择要记录的应用和推广通知处理") { owner.notificationScope() }
            NDivider(); SRow("bell", "选择性提醒", "为各应用选择需要提醒的消息") { owner.notificationReminders() }
            NDivider(); SRow("history", "通知存储", "保存期限与数据导出", retention) { owner.notificationStorage() }
        }
        Spacer(Modifier.height(22.dp)); SButton("完成") { owner.onBackPressed() }
    }
}
@Composable private fun StorageContent(owner: NotificationsActivity, current: Int, exporting: Boolean, busy: Boolean) {
    val c = MojiTheme.colors
    Column(Modifier.fillMaxWidth()) {
        SHeading("正文保存时间"); NCard {
            val values = intArrayOf(7, 30, 365, 0)
            values.forEachIndexed { index, value ->
                if (index > 0) NDivider()
                val label = when(value) { 0 -> "永久"; 365 -> "1 年"; else -> "$value 天" }
                Row(Modifier.fillMaxWidth().heightIn(min = 50.dp).clickable { if (value != current) owner.notificationRetention(current, value) }.padding(horizontal = 3.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    NText(label, 16, value == current, modifier = Modifier.weight(1f))
                    NText(if (value == current) "●" else "○", 21, true, if (value == current) c.accent else c.muted)
                }
            }
        }
        NText("到期后清理通知正文和更新记录；数量统计继续保留。已清理的内容无法恢复。", 12, color = c.muted, modifier = Modifier.padding(top = 10.dp))
        SHeading("导出数据"); NCard {
            SRow("upload", if (exporting) "正在导出…" else "导出 JSONL", "适合 AI 和程序直接读取", enabled = !busy) { owner.notificationExport(false) }
            NDivider(); SRow("upload", "导出压缩文件", "JSONL.GZ · 适合大量数据，读取前需解压", enabled = !busy) { owner.notificationExport(true) }
        }
        NText("包含现存正文、更新记录、统计和通知设置。导出文件是明文，请妥善保存；已清理的正文无法导出。导出时请保持应用运行。", 12, color = c.muted, modifier = Modifier.padding(top = 10.dp))
    }
}
