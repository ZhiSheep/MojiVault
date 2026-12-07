package app.moji.vault

import android.view.View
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
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import java.util.function.Consumer

/** Time screen chrome rendered in Compose, with an Activity-owned dialog window. */
internal object TimeChromeCompose {
    @JvmStatic fun header(activity: TimeActivity, title: String, add: Runnable?): View = ComposeView(activity).apply {
        setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
        setContent { MojiTheme(Ui.style(activity), Ui.theme(activity)) { Header(title, add) } }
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

@Composable private fun Header(title: String, add: Runnable?) {
    val c = MojiTheme.colors
    val apple = MojiTheme.style == 2
    Row(Modifier.fillMaxWidth().heightIn(min = if (apple && add != null) 66.dp else 60.dp).padding(horizontal = 18.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        WorkspaceHeadingMark()
        Text(title, Modifier.weight(1f).semantics { heading() }, color = MojiTheme.titleColor,
            fontSize = if (MojiTheme.designed) DesignTokens.PAGE_TITLE_SP.sp else if (apple && add != null) 28.sp else 21.sp,
            fontWeight = MojiTheme.titleWeight)
        if (apple && add != null) Box(Modifier.size(48.dp).clip(RoundedCornerShape(24.dp)).clickable { add.run() }
            .semantics { contentDescription = "添加时间记录" }, contentAlignment = Alignment.Center) {
            Image(painterResource(R.drawable.phosphor_plus), null, Modifier.size(24.dp), colorFilter = ColorFilter.tint(c.accent))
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
            Spacer(Modifier.weight(1f))
            Box(Modifier.size(48.dp).clip(RoundedCornerShape(24.dp)).background(c.raised)
                .clickable { close.run() }.semantics { contentDescription = "关闭时间详情" }, contentAlignment = Alignment.Center) {
                Image(painterResource(if (MojiTheme.referenceIcons) R.drawable.phosphor_x else R.drawable.koboyo_x),
                    contentDescription = null, colorFilter = ColorFilter.tint(c.foreground), modifier = Modifier.size(20.dp))
            }
        }
    }
}
