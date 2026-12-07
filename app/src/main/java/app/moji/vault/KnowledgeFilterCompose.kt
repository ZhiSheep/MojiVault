package app.moji.vault

import android.animation.ValueAnimator
import android.app.Activity
import android.view.View
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import java.util.function.Consumer
import java.util.function.IntConsumer

/** A single, stable filter row; the activity owns the query and selected values. */
internal class KnowledgeFilterCompose(
    private val activity: Activity,
    initialType: Int,
    private val onType: IntConsumer,
    private val onFolder: Consumer<String>,
) {
    private var selectedType by mutableIntStateOf(initialType.coerceIn(0, 2))
    private var folders by mutableStateOf<List<String>>(emptyList())
    private var selectedFolder by mutableStateOf("")

    val view = ComposeView(activity).apply {
        setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
        setContent { MojiTheme(Ui.style(activity), Ui.theme(activity)) { Filters() } }
    }

    fun setType(value: Int) { selectedType = value.coerceIn(0, 2) }
    fun setFolder(value: String) { selectedFolder = value }
    fun updateFolders(values: List<String>, current: String) { folders = values; selectedFolder = current }

    @Composable private fun Filters() {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val stacked = maxWidth < 320.dp || LocalConfiguration.current.fontScale >= 1.35f
            if (stacked) {
                Column(Modifier.fillMaxWidth()) {
                    TypeTabs(Modifier.fillMaxWidth())
                    if (folders.isNotEmpty()) FolderChooser(Modifier.align(Alignment.End).widthIn(max = 220.dp))
                }
            } else {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    TypeTabs(Modifier.width(180.dp))
                    Spacer(Modifier.weight(1f))
                    if (folders.isNotEmpty()) FolderChooser(Modifier.widthIn(max = 154.dp))
                }
            }
        }
    }

    @Composable private fun TypeTabs(modifier: Modifier) {
        val c = MojiTheme.colors
        val labels = listOf("全部", "笔记", "网页")
        val position by animateFloatAsState(selectedType.toFloat(),
            animationSpec = if (ValueAnimator.areAnimatorsEnabled()) tween(200, easing = CubicBezierEasing(.2f, .72f, .2f, 1f)) else snap(),
            label = "knowledge type")
        Box(modifier.selectableGroup()) {
            Canvas(Modifier.matchParentSize()) {
                val slot = size.width / labels.size
                val width = minOf(22.dp.toPx(), slot * .5f)
                val height = 2.dp.toPx()
                drawRoundRect(c.accent, topLeft = Offset(slot * position + (slot - width) / 2, size.height - height),
                    size = Size(width, height), cornerRadius = CornerRadius(height / 2))
            }
            Row(Modifier.fillMaxWidth()) {
                labels.forEachIndexed { index, label ->
                    val selected = selectedType == index
                    Box(Modifier.weight(1f).heightIn(min = 48.dp)
                        .selectable(selected = selected, role = Role.Tab) { if (!selected) onType.accept(index) }
                        .semantics { contentDescription = "内容类型：$label" }, contentAlignment = Alignment.Center) {
                        Text(label, color = if (selected) c.foreground else c.muted, fontSize = 14.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium, maxLines = 1)
                    }
                }
            }
        }
    }

    @Composable private fun FolderChooser(modifier: Modifier) {
        val c = MojiTheme.colors
        val anchor = remember { arrayOfNulls<View>(1) }
        val label = selectedFolder.ifEmpty { "全部文件夹" }
        val active = selectedFolder.isNotEmpty()
        val tint = if (active) c.accent else c.muted
        Box(modifier.heightIn(min = 48.dp).clip(RoundedCornerShape(MojiTheme.corner(12)))
            .background(if (active) c.raised else Color.Transparent)
            .clickable(role = Role.Button) {
                anchor[0]?.let { target ->
                    val menu = GlassMenu(activity, target, Ui.scrollLayer(target)).title("文件夹").wrapLabels()
                        .item(if (selectedFolder.isEmpty()) "check" else "folder", "全部文件夹") { onFolder.accept("") }
                    folders.forEach { name -> menu.item(if (name == selectedFolder) "check" else "folder", name) { onFolder.accept(name) } }
                    menu.show()
                }
            }.semantics { contentDescription = "文件夹筛选，当前$label" }) {
            AndroidView(factory = { context -> View(context).apply {
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO; anchor[0] = this
            } }, modifier = Modifier.matchParentSize(), onRelease = { anchor[0] = null })
            Row(Modifier.heightIn(min = 48.dp).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Image(painterResource(R.drawable.moji_folder), null, Modifier.size(16.dp), colorFilter = ColorFilter.tint(tint))
                Spacer(Modifier.width(6.dp))
                Text(label, Modifier.weight(1f, fill = false), color = if (active) c.foreground else c.muted,
                    fontSize = 13.sp, fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.width(4.dp))
                Image(painterResource(if (Ui.referenceIcons(activity)) R.drawable.phosphor_caret_down else R.drawable.koboyo_chevron_down),
                    null, Modifier.size(14.dp), colorFilter = ColorFilter.tint(tint))
            }
        }
    }
}
