package app.moji.vault

import android.view.View
import androidx.compose.foundation.background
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import java.util.function.IntConsumer

/** Compose content for the existing activity-owned bottom window. */
internal class TimeDetailCompose(
    private val activity: TimeActivity,
    private val name: String, count: String, date: String,
    private val cycle: String, private val note: String,
    showProgress: Boolean, mode: Int,
    private val onEdit: Runnable, private val onCalendar: Runnable, private val onDelete: Runnable,
    private val onStart: Runnable, private val onMode: IntConsumer,
) {
    private var countValue by mutableStateOf(count)
    private var dateValue by mutableStateOf(date)
    private var showStart by mutableStateOf(showProgress)
    private var startBusy by mutableStateOf(false)
    private var started by mutableStateOf(false)
    private var modeValue by mutableIntStateOf(mode)
    private var modeBusy by mutableStateOf(false)
    val view: View = ComposeView(activity).apply {
        setViewTreeViewModelStoreOwner(activity)
        setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
        setContent { MojiTheme(Ui.style(activity), Ui.theme(activity)) { this@TimeDetailCompose.Content() } }
    }
    fun update(count: String, date: String, showProgress: Boolean) {
        countValue = count; dateValue = date
        showStart = showProgress
    }
    fun startLoading() { startBusy = true }
    fun startFailed() { startBusy = false }
    fun startSucceeded() { startBusy = false; started = true; showStart = true }
    fun modeLoading() { modeBusy = true }
    fun modeFailed() { modeBusy = false }
    fun modeSucceeded(value: Int, showProgress: Boolean) { modeValue = value; modeBusy = false; showStart = showProgress }
    @Composable private fun Content() {
        val c = MojiTheme.colors
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = 12.dp)) {
            TimeHero(name, countValue, dateValue)
            Text("展示方式", Modifier.padding(top = 20.dp, bottom = 9.dp), color = c.foreground, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            TimeDisplayPicker(modeValue, enabled = !modeBusy) { if (it != modeValue) onMode.accept(it) }
            if (note.isNotEmpty() || (cycle.isNotEmpty() && cycle != "不重复")) Column(Modifier.fillMaxWidth().padding(top = 14.dp)
                .background(c.raised, RoundedCornerShape(MojiTheme.corner(18))).padding(15.dp)) {
                if (cycle.isNotEmpty() && cycle != "不重复") DetailFact("重复方式", cycle)
                if (note.isNotEmpty()) DetailFact("备注", note)
            }
            if (showStart) Column(Modifier.fillMaxWidth().padding(top = 12.dp).background(c.raised, RoundedCornerShape(MojiTheme.corner(18))).padding(15.dp)) {
                Text(if (started) "进度已从现在开始" else "设置进度起点", color = c.foreground, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                if (!started) DetailButton("从现在开始计算进度", Modifier.fillMaxWidth().padding(top = 10.dp), false, !startBusy, onStart)
            }
            Row(Modifier.fillMaxWidth().padding(top = 15.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DetailButton("编辑", Modifier.weight(1f), false, true, onEdit)
                DetailButton("加入系统日历", Modifier.weight(1f), true, true, onCalendar)
            }
            DetailButton("删除记录", Modifier.fillMaxWidth().padding(top = 14.dp), false, true, onDelete)
        }
    }
}

@Composable private fun TimeHero(name: String, count: String, date: String) {
    val c = MojiTheme.colors
    Box(Modifier.fillMaxWidth().padding(top = 8.dp).clip(RoundedCornerShape(MojiTheme.corner(22))).background(c.raised)) {
        Column(Modifier.fillMaxWidth().heightIn(min = 174.dp).padding(horizontal = 18.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Text(name, Modifier.semantics { heading() }, color = c.foreground, fontSize = 21.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
            Text(count, Modifier.fillMaxWidth().padding(top = 9.dp), color = c.foreground,
                fontSize = if (count.contains(":")) 30.sp else 42.sp, fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center, style = TextStyle(fontFeatureSettings = "tnum"))
            Text(date, Modifier.padding(top = 7.dp), color = c.muted, fontSize = 14.sp, textAlign = TextAlign.Center)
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
