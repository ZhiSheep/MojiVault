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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal object TimeDetailBackdrop {
    @JvmStatic fun create(activity: TimeActivity, seed: String, image: String): View = ComposeView(activity).apply {
        setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
        setContent {
            val target = activity.resources.displayMetrics.widthPixels.coerceIn(720, 1280)
            val bitmap by produceState<Bitmap?>(null, seed, image, target) {
                value = withContext(Dispatchers.IO) { TimeVisuals.picture(activity.applicationContext, seed, image, target) }
            }
            Box(Modifier.fillMaxSize().background(Color(0xFF24272A))) {
                bitmap?.takeUnless { it.isRecycled }?.let {
                    Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                }
                Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(
                    Color.Black.copy(alpha = .48f), Color.Black.copy(alpha = .57f), Color.Black.copy(alpha = .82f)))))
            }
        }
    }
}

/** Compose content for the existing activity-owned bottom window. */
internal class TimeDetailCompose(
    private val activity: TimeActivity,
    private val name: String, count: String, date: String,
    private val cycle: String, private val note: String,
    showProgress: Boolean, private val credit: String, mode: Int,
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
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = 12.dp)) {
            Column(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(name, Modifier.semantics { heading() }, color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center)
                AnimatedContent(countValue, modifier = Modifier.padding(top = 9.dp), transitionSpec = {
                    if (android.animation.ValueAnimator.areAnimatorsEnabled()) fadeIn(tween(150)) togetherWith fadeOut(tween(150))
                    else fadeIn(snap()) togetherWith fadeOut(snap())
                }, label = "time countdown") { value ->
                    Text(value, color = Color.White, fontSize = if (value.contains(":")) 30.sp else 44.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                }
                Text(dateValue, Modifier.padding(top = 7.dp), color = Color.White.copy(alpha = .86f), fontSize = 14.sp, textAlign = TextAlign.Center)
            }
            Text("展示方式", Modifier.padding(top = 14.dp, bottom = 9.dp), color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            TimeDisplayPicker(modeValue, onImage = true, enabled = !modeBusy) { if (it != modeValue) onMode.accept(it) }
            if (note.isNotEmpty() || (cycle.isNotEmpty() && cycle != "不重复")) Column(Modifier.fillMaxWidth().padding(top = 14.dp)
                .background(Color.Black.copy(alpha = .25f), RoundedCornerShape(MojiTheme.corner(18))).padding(15.dp)) {
                if (cycle.isNotEmpty() && cycle != "不重复") DetailFact("重复方式", cycle)
                if (note.isNotEmpty()) DetailFact("备注", note)
            }
            if (showStart) Column(Modifier.fillMaxWidth().padding(top = 12.dp).background(Color.Black.copy(alpha = .25f), RoundedCornerShape(MojiTheme.corner(18))).padding(15.dp)) {
                Text(if (started) "进度已从现在开始" else "设置进度起点", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                if (!started) DetailButton("从现在开始计算进度", Modifier.fillMaxWidth().padding(top = 10.dp), false, !startBusy, onStart)
            }
            if (credit.isNotEmpty()) Text("图片：$credit", Modifier.padding(top = 4.dp).clickable { onCredit.run() }
                .padding(horizontal = 2.dp, vertical = 7.dp).semantics { contentDescription = "图片来源：$credit，打开来源网页" }, color = Color.White.copy(alpha = .8f), fontSize = 12.sp)
            Row(Modifier.fillMaxWidth().padding(top = 15.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DetailButton("编辑", Modifier.weight(1f), false, true, onEdit)
                DetailButton("加入系统日历", Modifier.weight(1f), true, true, onCalendar)
            }
            DetailButton("删除记录", Modifier.fillMaxWidth().padding(top = 14.dp), false, true, onDelete)
        }
    }
}
@Composable private fun DetailFact(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.width(72.dp), color = Color.White.copy(alpha = .8f), fontSize = 14.sp)
        Text(value, Modifier.weight(1f), color = Color.White, fontSize = 14.sp, textAlign = TextAlign.End)
    }
}
@Composable private fun DetailButton(label: String, modifier: Modifier, primary: Boolean, enabled: Boolean, action: Runnable) {
    Button(onClick = { action.run() }, enabled = enabled, modifier = modifier.heightIn(min = 48.dp), shape = RoundedCornerShape(MojiTheme.corner(15)),
        colors = ButtonDefaults.buttonColors(containerColor = if (primary) Color.White else Color.White.copy(alpha = .17f), contentColor = if (primary) Color(0xFF191919) else Color.White)) {
        Text(label, fontSize = 15.sp, fontWeight = FontWeight.Medium)
    }
}
