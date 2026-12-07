package app.moji.vault

import android.view.View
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import java.util.function.IntConsumer

/** Compose content for the existing activity-owned bottom window. */
internal class TimeDetailCompose(
    private val activity: TimeActivity,
    private val name: String, count: String, date: String, fraction: Float, ascending: Boolean,
    private val cycle: String, private val note: String,
    showProgress: Boolean, mode: Int,
    private val onEdit: Runnable, private val onCalendar: Runnable, private val onDelete: Runnable,
    private val onStart: Runnable, private val onMode: IntConsumer,
) {
    private var countValue by mutableStateOf(count)
    private var dateValue by mutableStateOf(date)
    private var fractionValue by mutableFloatStateOf(fraction)
    private var ascendingValue by mutableStateOf(ascending)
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
    fun update(count: String, date: String, showProgress: Boolean, fraction: Float, ascending: Boolean) {
        countValue = count; dateValue = date; fractionValue = fraction; ascendingValue = ascending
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
        var resumed by remember { mutableStateOf(activity.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) }
        DisposableEffect(activity) {
            val observer = LifecycleEventObserver { _, _ -> resumed = activity.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) }
            activity.lifecycle.addObserver(observer)
            onDispose { activity.lifecycle.removeObserver(observer) }
        }
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = 12.dp)) {
            TimeHero(name, countValue, dateValue, fractionValue, ascendingValue, resumed, modeValue)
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
            if (MojiTheme.style == 2) Box(Modifier.fillMaxWidth().padding(top = 14.dp).heightIn(min = 48.dp)
                .clip(RoundedCornerShape(12.dp)).background(if (MojiTheme.isDark) c.raised else Color.White)
                .clickable { onDelete.run() }, contentAlignment = Alignment.Center) {
                Text("删除记录", color = c.danger, fontSize = 15.sp, fontWeight = FontWeight.Medium)
            } else DetailButton("删除记录", Modifier.fillMaxWidth().padding(top = 14.dp), false, true, onDelete)
        }
    }
}

@Composable private fun TimeHero(name: String, count: String, date: String, fraction: Float,
                                 ascending: Boolean, resumed: Boolean, mode: Int) {
    val c = MojiTheme.colors
    val runMotion = resumed && Motion.enabled()
    val ink = if (MojiTheme.style == 2) c.accent else c.foreground
    val shape = RoundedCornerShape(MojiTheme.corner(20))
    val fontScale = LocalConfiguration.current.fontScale
    val fontSize = when {
        fontScale >= 1.5f || count.length > 15 -> 21.sp
        count.length > 10 -> 25.sp
        else -> 32.sp
    }
    Box(Modifier.fillMaxWidth().padding(top = 4.dp).clip(shape).background(if (MojiTheme.onyx || MojiTheme.coral) c.surface else c.raised).semantics(mergeDescendants = true) {
        val sky = if (mode != DateRecords.DISPLAY_SKY) "" else if (fraction.isNaN()) "，天光进度未知"
            else "，天光已过 ${kotlin.math.round(fraction.coerceIn(0f, 1f) * 100).toInt()}%"
        contentDescription = "$name，$count，$date$sky"
    }) {
        when (mode) {
            DateRecords.DISPLAY_PROGRESS -> TimeProgressBackdrop(fraction, ascending, false, ink, runMotion, Modifier.matchParentSize())
            DateRecords.DISPLAY_BLOCKS -> TimeGridBackdrop(fraction, ascending, false, ink, runMotion, Modifier.matchParentSize())
            DateRecords.DISPLAY_SKY -> TimeSkyBackground(Modifier.matchParentSize())
        }
        Row(Modifier.fillMaxWidth().heightIn(min = 154.dp).padding(horizontal = 20.dp, vertical = 18.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(name, Modifier.semantics { heading() }, color = MojiTheme.titleColor, fontSize = 17.sp,
                    fontWeight = MojiTheme.sectionWeight, maxLines = 2)
                Spacer(Modifier.height(10.dp))
                if (count.contains(':')) {
                    // Keep the full clock readable when days and an exact time are both present.
                    val clock = count.substringAfterLast(' ')
                    val days = count.substringBeforeLast(' ', "")
                    if (days.isNotEmpty()) {
                        Text(days, color = MojiTheme.numberColor, fontSize = fontSize, fontWeight = FontWeight.Bold,
                            maxLines = 2, style = TextStyle(fontFeatureSettings = "tnum"))
                        Spacer(Modifier.height(3.dp))
                    }
                    RollingTimeText(clock, if (fontScale >= 1.5f) 18.sp else 21.sp,
                        MojiTheme.numberColor, FontWeight.Bold, runMotion, ascending)
                } else Text(count, color = MojiTheme.numberColor, fontSize = fontSize, fontWeight = FontWeight.Bold,
                    maxLines = 2, style = TextStyle(fontFeatureSettings = "tnum"))
                Text(date, Modifier.padding(top = 7.dp), color = c.muted, fontSize = 13.sp, maxLines = 2)
            }
            if (mode == DateRecords.DISPLAY_SKY) {
                Spacer(Modifier.width(8.dp))
                TimeSkySun(fraction, runMotion, Modifier.width(if (fontScale >= 1.5f) 48.dp else 72.dp).height(100.dp))
            }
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
