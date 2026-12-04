package app.moji.vault

import android.view.View
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import java.util.function.IntConsumer
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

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
            TimeHero(name, countValue, dateValue, fractionValue, ascendingValue, resumed)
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

private data class HeroClock(val days: String, val hours: String, val minutes: String, val seconds: String)
private val preciseCount = Regex("^(?:(\\d+)\\s*天\\s*)?(\\d{2}):(\\d{2}):(\\d{2})$")

@Composable private fun TimeHero(name: String, count: String, date: String, fraction: Float, ascending: Boolean, resumed: Boolean) {
    val c = MojiTheme.colors
    val clock = remember(count) { preciseCount.matchEntire(count)?.let { HeroClock(it.groupValues[1].ifEmpty { "0" }, it.groupValues[2], it.groupValues[3], it.groupValues[4]) } }
    val target = if (fraction.isNaN()) 0f else (fraction.coerceIn(0f, 1f) * 400f).roundToInt() / 400f
    val runMotion = resumed && Motion.enabled()
    val progress = remember { Animatable(0f) }
    var entered by remember { mutableStateOf(false) }
    LaunchedEffect(target, runMotion) {
        if (!runMotion || fraction.isNaN()) progress.snapTo(target)
        else if (!entered) { entered = true; progress.snapTo(0f); progress.animateTo(target, tween(500)) }
        else progress.animateTo(target, tween(220))
    }
    val seconds = clock?.seconds?.toIntOrNull() ?: 0
    val secondArc = remember { Animatable(seconds / 60f) }
    LaunchedEffect(seconds, runMotion) {
        val next = seconds / 60f
        if (!runMotion || abs(next - secondArc.value) > .5f) secondArc.snapTo(next)
        else secondArc.animateTo(next, tween(220))
    }
    val ring = if (MojiTheme.style == 2) c.accent else c.foreground
    Column(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(name, Modifier.semantics { heading() }, color = c.foreground, fontSize = 19.sp, fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center, maxLines = 2)
        Box(Modifier.padding(top = 8.dp).size(172.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                val center = Offset(size.width / 2f, size.height / 2f)
                val radius = size.minDimension / 2f - 6.dp.toPx()
                repeat(60) { index ->
                    val angle = (index * 6.0 - 90.0) * PI / 180.0
                    val outer = radius
                    val inner = radius - (if (index % 5 == 0) 5.dp else 2.dp).toPx()
                    drawLine(c.muted.copy(alpha = if (index % 5 == 0) .46f else .24f),
                        Offset(center.x + cos(angle).toFloat() * inner, center.y + sin(angle).toFloat() * inner),
                        Offset(center.x + cos(angle).toFloat() * outer, center.y + sin(angle).toFloat() * outer), 1.dp.toPx())
                }
                val arcRadius = radius - 11.dp.toPx()
                val origin = Offset(center.x - arcRadius, center.y - arcRadius)
                val extent = Size(arcRadius * 2, arcRadius * 2)
                drawArc(c.line, -90f, 360f, false, origin, extent, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round))
                if (!fraction.isNaN()) drawArc(ring.copy(alpha = .82f), -90f, 360f * progress.value, false,
                    origin, extent, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round))
                if (clock != null) {
                    val innerRadius = arcRadius - 5.dp.toPx()
                    drawArc(ring.copy(alpha = .38f), -90f, 360f * secondArc.value, false,
                        Offset(center.x - innerRadius, center.y - innerRadius), Size(innerRadius * 2, innerRadius * 2),
                        style = Stroke(1.2.dp.toPx(), cap = StrokeCap.Round))
                }
            }
            Column(Modifier.width(132.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                val headline = if (clock == null) count else if (clock.days == "0") "今天" else "${clock.days} 天"
                Text(headline, Modifier.fillMaxWidth(), color = c.foreground,
                    fontSize = if (headline.length > 6 || LocalConfiguration.current.fontScale > 1.5f) 23.sp else 31.sp,
                    fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, maxLines = 1,
                    style = TextStyle(fontFeatureSettings = "tnum"))
                if (!fraction.isNaN()) Text("已过 ${(fraction.coerceIn(0f, 1f) * 100).roundToInt()}%",
                    Modifier.padding(top = 3.dp), color = c.muted, fontSize = 12.sp)
            }
        }
        Text(date, Modifier.padding(top = 3.dp), color = c.muted, fontSize = 13.sp, textAlign = TextAlign.Center)
        if (clock != null) {
            Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("天" to clock.days, "时" to clock.hours, "分" to clock.minutes, "秒" to clock.seconds).forEachIndexed { index, (label, value) ->
                    Column(Modifier.weight(1f).clip(RoundedCornerShape(MojiTheme.corner(11)))
                        .background(if (index == 3) androidx.compose.ui.graphics.lerp(c.raised, ring, .12f) else c.raised)
                        .padding(vertical = 7.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        RollingTimeText(value, if (value.length > 3) 14.sp else 18.sp,
                            if (index == 3 && MojiTheme.style == 2) c.accent else c.foreground,
                            FontWeight.SemiBold, runMotion, ascending)
                        Text(label, color = c.muted, fontSize = 11.sp)
                    }
                }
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
