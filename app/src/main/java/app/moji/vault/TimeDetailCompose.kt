package app.moji.vault

import android.view.View
import android.graphics.Bitmap
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.Image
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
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
import java.util.function.IntConsumer
import java.util.function.Consumer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/** Compose content for the existing activity-owned bottom window. */
internal class TimeDetailCompose(
    private val activity: TimeActivity,
    private val name: String, count: String, date: String,
    private val cycle: String, private val note: String,
    showProgress: Boolean, private val credit: String, mode: Int,
    private val imageSeed: String, private val image: String, private val onHeroBounds: Consumer<android.graphics.Rect>,
    private val onEdit: Runnable, private val onCalendar: Runnable, private val onDelete: Runnable,
    private val onStart: Runnable, private val onCredit: Runnable, private val onMode: IntConsumer,
) {
    private var countValue by mutableStateOf(count)
    private var dateValue by mutableStateOf(date)
    private var showStart by mutableStateOf(showProgress)
    private var startBusy by mutableStateOf(false)
    private var started by mutableStateOf(false)
    private var modeValue by mutableIntStateOf(mode)
    private var modeBusy by mutableStateOf(false)
    private var heroAlphaValue by mutableFloatStateOf(1f)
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
    fun setHeroOpacity(value: Float) { heroAlphaValue = value.coerceIn(0f, 1f) }
    @Composable private fun Content() {
        val c = MojiTheme.colors
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = 12.dp)) {
            TimeHero(activity, imageSeed, image, name, countValue, dateValue, heroAlphaValue, onHeroBounds)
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
            if (credit.isNotEmpty()) Text("图片：$credit", Modifier.padding(top = 4.dp).clickable { onCredit.run() }
                .padding(horizontal = 2.dp, vertical = 7.dp).semantics { contentDescription = "图片来源：$credit，打开来源网页" }, color = c.muted, fontSize = 12.sp)
            Row(Modifier.fillMaxWidth().padding(top = 15.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DetailButton("编辑", Modifier.weight(1f), false, true, onEdit)
                DetailButton("加入系统日历", Modifier.weight(1f), true, true, onCalendar)
            }
            DetailButton("删除记录", Modifier.fillMaxWidth().padding(top = 14.dp), false, true, onDelete)
        }
    }
}

@Composable private fun TimeHero(activity: TimeActivity, seed: String, image: String, name: String, count: String, date: String,
                                 opacity: Float, onBounds: Consumer<android.graphics.Rect>) {
    val c = MojiTheme.colors
    val noImage = TimeImageChoice.isNone(image)
    val target = activity.resources.displayMetrics.widthPixels.coerceIn(480, 960)
    val bitmap by produceState<Bitmap?>(null, seed, image, target) {
        value = if (noImage) null else withContext(Dispatchers.IO) { TimeVisuals.picture(activity.applicationContext, seed, image, target) }
    }
    val ink = if (noImage) c.foreground else Color.White
    val secondary = if (noImage) c.muted else Color.White.copy(alpha = .88f)
    Box(Modifier.fillMaxWidth().padding(top = 8.dp).onGloballyPositioned { coordinates ->
        val bounds = coordinates.boundsInWindow()
        if (bounds.width > 0 && bounds.height > 0) onBounds.accept(android.graphics.Rect(
            bounds.left.roundToInt(), bounds.top.roundToInt(), bounds.right.roundToInt(), bounds.bottom.roundToInt()))
    }.graphicsLayer { alpha = opacity }.clip(RoundedCornerShape(MojiTheme.corner(22)))
        .background(if (noImage) c.raised else Color(0xFF303438))) {
        if (!noImage) {
            bitmap?.takeUnless { it.isRecycled }?.let {
                Image(it.asImageBitmap(), null, Modifier.matchParentSize(), contentScale = ContentScale.Crop)
            }
            Box(Modifier.matchParentSize().background(Brush.verticalGradient(listOf(
                Color.Black.copy(alpha = .50f), Color.Black.copy(alpha = .42f), Color.Black.copy(alpha = .64f)))))
        }
        Column(Modifier.fillMaxWidth().heightIn(min = 174.dp).padding(horizontal = 18.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Text(name, Modifier.semantics { heading() }, color = ink, fontSize = 21.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
            AnimatedContent(count, modifier = Modifier.padding(top = 9.dp), transitionSpec = {
                if (android.animation.ValueAnimator.areAnimatorsEnabled()) fadeIn(tween(150)) togetherWith fadeOut(tween(150))
                else fadeIn(snap()) togetherWith fadeOut(snap())
            }, label = "time countdown") { value ->
                Text(value, color = ink, fontSize = if (value.contains(":")) 30.sp else 42.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
            }
            Text(date, Modifier.padding(top = 7.dp), color = secondary, fontSize = 14.sp, textAlign = TextAlign.Center)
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
