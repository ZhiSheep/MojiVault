package app.moji.vault

import android.view.View
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.setViewTreeViewModelStoreOwner

/** Compose content for the existing activity-owned bottom window. */
internal class TimeDetailCompose(
    private val activity: TimeActivity,
    private val name: String, status: String, intro: String, count: String, date: String,
    private val anchor: String, private val cycle: String, private val note: String,
    showProgress: Boolean, private val credit: String,
    private val onEdit: Runnable, private val onCalendar: Runnable, private val onDelete: Runnable,
    private val onStart: Runnable, private val onCredit: Runnable,
) {
    private var statusValue by mutableStateOf(status)
    private var introValue by mutableStateOf(intro)
    private var countValue by mutableStateOf(count)
    private var dateValue by mutableStateOf(date)
    private var showStart by mutableStateOf(showProgress)
    private var startBusy by mutableStateOf(false)
    private var started by mutableStateOf(false)
    val view: View = ComposeView(activity).apply {
        setViewTreeViewModelStoreOwner(activity)
        setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
        setContent { MojiTheme(Ui.style(activity), Ui.theme(activity)) { this@TimeDetailCompose.Content() } }
    }
    fun update(status: String, intro: String, count: String, date: String, showProgress: Boolean) {
        statusValue = status; introValue = intro; countValue = count; dateValue = date
        showStart = showProgress
    }
    fun startLoading() { startBusy = true }
    fun startFailed() { startBusy = false }
    fun startSucceeded() { startBusy = false; started = true; showStart = true }
    @Composable private fun Content() {
        val c = MojiTheme.colors
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = 12.dp)) {
            Text(name, Modifier.padding(top = 14.dp).semantics { heading() }, color = c.foreground, fontSize = 25.sp, fontWeight = FontWeight.Bold)
            Text(statusValue, Modifier.padding(top = 5.dp), color = c.muted, fontSize = 13.sp)
            Column(Modifier.fillMaxWidth().padding(top = 15.dp).background(c.surface, RoundedCornerShape(MojiTheme.corner(23))).padding(18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(introValue, color = c.muted, fontSize = 13.sp, textAlign = TextAlign.Center)
                AnimatedContent(countValue, modifier = Modifier.padding(top = 8.dp), transitionSpec = {
                    if (android.animation.ValueAnimator.areAnimatorsEnabled()) fadeIn(tween(150)) togetherWith fadeOut(tween(150))
                    else fadeIn(snap()) togetherWith fadeOut(snap())
                }, label = "time countdown") { value ->
                    Text(value, color = c.foreground, fontSize = if (value.contains(":")) 28.sp else 40.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                }
                Text(dateValue, Modifier.padding(top = 6.dp), color = c.muted, fontSize = 13.sp, textAlign = TextAlign.Center)
            }
            Column(Modifier.fillMaxWidth().padding(top = 12.dp).background(c.surface, RoundedCornerShape(MojiTheme.corner(23))).padding(17.dp)) {
                DetailFact(if (cycle.isEmpty()) "起始时间" else "设定时间", anchor)
                if (cycle.isNotEmpty()) DetailFact("重复方式", cycle)
                if (note.isNotEmpty()) DetailFact("备注", note)
            }
            if (showStart) Column(Modifier.fillMaxWidth().padding(top = 12.dp).background(c.surface, RoundedCornerShape(MojiTheme.corner(23))).padding(15.dp)) {
                Text(if (started) "进度已从现在开始" else "进度起点", color = c.foreground, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                Text(if (started) "可在进度条视图中查看。" else "从现在开始计算，不会改变目标时间。", Modifier.padding(top = 5.dp), color = c.muted, fontSize = 12.sp)
                if (!started) DetailButton("从现在开始计算进度", Modifier.fillMaxWidth().padding(top = 10.dp), false, !startBusy, onStart)
            }
            if (credit.isNotEmpty()) Text("图片：$credit", Modifier.padding(top = 4.dp).clickable { onCredit.run() }
                .padding(horizontal = 2.dp, vertical = 7.dp).semantics { contentDescription = "图片来源：$credit，打开来源网页" }, color = c.muted, fontSize = 12.sp)
            Row(Modifier.fillMaxWidth().padding(top = 15.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DetailButton("编辑", Modifier.weight(1f), false, true, onEdit)
                DetailButton("加入系统日历", Modifier.weight(1f), true, true, onCalendar)
            }
            Text("在系统日历设置提醒；墨记修改后不会自动更新日历。", Modifier.padding(top = 8.dp), color = c.muted, fontSize = 12.sp)
            DetailButton("删除记录", Modifier.fillMaxWidth().padding(top = 14.dp), false, true, onDelete)
        }
    }
}
@Composable private fun DetailFact(label: String, value: String) {
    val c = MojiTheme.colors
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.width(72.dp), color = c.muted, fontSize = 14.sp)
        Text(value, Modifier.weight(1f), color = c.foreground, fontSize = 14.sp, textAlign = TextAlign.End)
    }
}
@Composable private fun DetailButton(label: String, modifier: Modifier, primary: Boolean, enabled: Boolean, action: Runnable) {
    val c = MojiTheme.colors
    Button(onClick = { action.run() }, enabled = enabled, modifier = modifier.heightIn(min = 48.dp), shape = RoundedCornerShape(MojiTheme.corner(15)),
        colors = ButtonDefaults.buttonColors(containerColor = if (primary) c.action else c.raised, contentColor = if (primary) c.onAction else c.foreground)) {
        Text(label, fontSize = 15.sp, fontWeight = FontWeight.Medium)
    }
}
