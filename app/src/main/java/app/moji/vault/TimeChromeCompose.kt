package app.moji.vault

import android.view.View
import android.view.ViewGroup
import android.widget.ScrollView
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import java.util.function.Consumer
import java.util.function.IntConsumer

/** Time screen chrome rendered in Compose, with an Activity-owned dialog window. */
internal object TimeChromeCompose {
    @JvmStatic fun header(activity: TimeActivity, title: String, showOptions: Boolean,
                          mode: Int, changeMode: IntConsumer): View = ComposeView(activity).apply {
        setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
        setContent { MojiTheme(Ui.style(activity), Ui.theme(activity)) { Header(activity, title, showOptions, mode, changeMode) } }
    }
    @JvmStatic fun detailHeader(activity: TimeActivity, close: Runnable,
                                drag: Consumer<Float>, settle: Runnable): View = ComposeView(activity).apply {
        setViewTreeViewModelStoreOwner(activity)
        setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
        setContent { MojiTheme(Ui.style(activity), Ui.theme(activity)) { DetailHeader(close, drag, settle) } }
    }
    @JvmStatic fun error(activity: TimeActivity, message: String): View = ComposeView(activity).apply {
        setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
        setContent { MojiTheme(Ui.style(activity), Ui.theme(activity)) { Text(message, color = MojiTheme.colors.muted, fontSize = 14.sp) } }
    }
}

/** The scroll content is a sibling of the header, not an ancestor of the glass overlay. */
private fun safeScrollSource(anchor: View): View? {
    var child: View = anchor
    while (true) {
        val parent = child.parent as? ViewGroup ?: return null
        for (index in 0 until parent.childCount) {
            val sibling = parent.getChildAt(index)
            if (sibling !== child && sibling is ScrollView) return sibling
        }
        child = parent
    }
}

@Composable private fun Header(activity: TimeActivity, title: String, showOptions: Boolean, initialMode: Int, changeMode: IntConsumer) {
    val c = MojiTheme.colors
    var mode by remember { mutableIntStateOf(initialMode) }
    var anchor by remember { mutableStateOf<View?>(null) }
    val host = LocalView.current
    Row(Modifier.fillMaxWidth().heightIn(min = 60.dp).padding(horizontal = 18.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f).semantics { heading() }, color = c.foreground, fontSize = 21.sp, fontWeight = FontWeight.Bold)
        if (showOptions) Box {
            Box(Modifier.size(48.dp).clip(RoundedCornerShape(24.dp)).background(c.raised)
                .clickable {
                    anchor?.let { target ->
                        val names = arrayOf("默认列表", "进度条", "时间块")
                        val icons = arrayOf("clock", "arrow", "grid")
                        val menu = GlassMenu(activity, target, safeScrollSource(host)).title("展示方式")
                        names.forEachIndexed { index, text ->
                            menu.item(if (index == mode) "check" else icons[index],
                                if (index == mode) "$text（已选择）" else text) {
                                if (index != mode) { mode = index; changeMode.accept(index) }
                            }
                        }
                        menu.show()
                    }
                }.semantics { contentDescription = "切换展示方式" }, contentAlignment = Alignment.Center) {
                AndroidView(factory = { context -> View(context).apply {
                    importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                    anchor = this
                } }, modifier = Modifier.matchParentSize())
                Image(painterResource(if (MojiTheme.style == 2) R.drawable.phosphor_sliders_horizontal else R.drawable.koboyo_sliders_horizontal),
                    contentDescription = null, colorFilter = ColorFilter.tint(c.foreground), modifier = Modifier.size(20.dp))
            }
        }
    }
}

@Composable private fun DetailHeader(close: Runnable, drag: Consumer<Float>, settle: Runnable) {
    val c = MojiTheme.colors
    val density = LocalDensity.current
    val threshold = with(density) { 70.dp.toPx() }
    var distance by remember { mutableFloatStateOf(0f) }
    Column(Modifier.fillMaxWidth()) {
        Box(Modifier.fillMaxWidth().height(32.dp)
            .semantics { contentDescription = "下滑关闭时间详情" }
            .clickable { close.run() }
            .pointerInput(threshold) {
                detectVerticalDragGestures(
                    onDragStart = { distance = 0f },
                    onVerticalDrag = { change, amount -> change.consume(); distance = (distance + amount).coerceAtLeast(0f); drag.accept(distance) },
                    onDragEnd = { if (distance > threshold) close.run() else settle.run(); distance = 0f },
                    onDragCancel = { settle.run(); distance = 0f },
                )
            }, contentAlignment = Alignment.Center) {
            Box(Modifier.width(35.dp).height(4.dp).background(androidx.compose.ui.graphics.lerp(c.surface, c.foreground, .48f), RoundedCornerShape(3.dp)))
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("时间详情", Modifier.weight(1f).semantics { heading() }, color = c.foreground, fontSize = 19.sp, fontWeight = FontWeight.Bold)
            Box(Modifier.size(48.dp).clip(RoundedCornerShape(24.dp)).background(c.raised)
                .clickable { close.run() }.semantics { contentDescription = "关闭时间详情" }, contentAlignment = Alignment.Center) {
                Image(painterResource(if (MojiTheme.style == 2) R.drawable.phosphor_x else R.drawable.koboyo_x),
                    contentDescription = null, colorFilter = ColorFilter.tint(c.foreground), modifier = Modifier.size(20.dp))
            }
        }
    }
}
