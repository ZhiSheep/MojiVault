package app.moji.vault

import android.content.Context
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.zIndex
import kotlin.math.roundToInt

@Composable
internal fun OrderedTools(defaults: List<ToolItem>): List<ToolItem> {
    val c = MojiTheme.colors
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("tool_layout", Context.MODE_PRIVATE) }
    var order by remember {
        val byKey = defaults.associateBy { it.key }
        val stored = prefs.getString("order", "").orEmpty().split(',').mapNotNull(byKey::get)
        mutableStateOf((stored + defaults).distinctBy { it.key })
    }
    var editing by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text("全部工具", Modifier.weight(1f), color = c.muted, fontSize = 14.sp)
        TextButton(onClick = { editing = true }) { Text("调整顺序", color = c.accent) }
    }
    if (editing) Dialog(onDismissRequest = { editing = false }) {
        var draft by remember { mutableStateOf(order) }
        Column(Modifier.fillMaxWidth().background(c.surface, RoundedCornerShape(MojiTheme.corner(20))).padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("调整顺序", Modifier.weight(1f), fontSize = 18.sp, fontWeight = FontWeight.Bold, color = c.foreground)
                TextButton(onClick = { draft = defaults }) { Text("恢复默认", color = c.muted) }
            }
            SortRows(draft, Modifier.weight(1f, fill = false)) { draft = it }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = { editing = false }) { Text("取消", color = c.muted) }
                TextButton(onClick = {
                    prefs.edit().putString("order", draft.joinToString(",") { it.key }).apply()
                    order = draft
                    editing = false
                }) { Text("完成", color = c.accent) }
            }
        }
    }
    return order
}

@Composable
internal fun SortRows(items: List<ToolItem>, modifier: Modifier, update: (List<ToolItem>) -> Unit) {
    val c = MojiTheme.colors
    val scroll = rememberScrollState()
    val step = with(LocalDensity.current) { 56.dp.roundToPx() }
    val feedback = LocalHapticFeedback.current
    var moving by remember { mutableStateOf<String?>(null) }
    var finger by remember { mutableFloatStateOf(0f) }
    val latest by rememberUpdatedState(items)
    var before by remember { mutableStateOf(items) }
    fun move(item: ToolItem, to: Int) {
        val index = latest.indexOf(item)
        if (index == to || to !in latest.indices) return
        update(latest.toMutableList().apply { add(to, removeAt(index)) })
        feedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }
    LaunchedEffect(moving, step) {
        val item = latest.firstOrNull { it.key == moving } ?: return@LaunchedEffect
        while (true) {
            withFrameNanos { }
            val edge = step * .65f
            val delta = when {
                finger < edge -> finger - edge
                finger > scroll.viewportSize - edge -> finger - scroll.viewportSize + edge
                else -> 0f
            }
            if (delta != 0f) scroll.scrollBy(delta.coerceIn(-step*.15f, step*.15f))
            move(item, ((finger + scroll.value) / step - .5f).roundToInt().coerceIn(latest.indices))
        }
    }
    Box(modifier.fillMaxWidth().verticalScroll(scroll).height(56.dp * items.size)) {
        items.forEachIndexed { index, item -> key(item.key) {
            val active = moving == item.key
            val resting by animateFloatAsState(index * step.toFloat(),
                if (active || !Motion.enabled()) snap() else tween(170), label = "tool position")
            Row(Modifier.fillMaxWidth().height(56.dp).zIndex(if (active) 1f else 0f)
                .graphicsLayer {
                    translationY = if (active) (finger + scroll.value - step/2f).coerceIn(0f, step * items.lastIndex.toFloat()) else resting
                }.background(if (active) c.raised else c.surface, RoundedCornerShape(12.dp))
                .padding(start = 10.dp).semantics(mergeDescendants = true) {
                    traversalIndex = index.toFloat()
                    customActions = buildList {
                        if (index > 0) add(CustomAccessibilityAction("上移") { move(item,index-1); true })
                        if (index < items.lastIndex) add(CustomAccessibilityAction("下移") { move(item,index+1); true })
                    }
                }, verticalAlignment = Alignment.CenterVertically) {
                MainIcon(item.icon, c.foreground, Modifier.size(20.dp))
                Text(item.title, Modifier.weight(1f).padding(start=12.dp), color=c.foreground, fontSize=15.sp)
                Box(Modifier.size(48.dp).pointerInput(item.key, step) {
                    detectDragGestures(onDragStart = {
                        before = latest
                        finger = (latest.indexOf(item)+.5f)*step - scroll.value
                        moving = item.key
                    }, onDragEnd = { moving = null }, onDragCancel = { if (moving == item.key) { update(before); moving = null } }) { change, delta ->
                        change.consume()
                        finger += delta.y
                    }
                }.semantics { contentDescription = "拖动排序" }, contentAlignment=Alignment.Center) {
                    MainIcon("reorder", c.muted, Modifier.size(20.dp))
                }
            }
        } }
    }
}
