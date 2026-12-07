package app.moji.vault

import androidx.activity.ComponentActivity
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.function.IntConsumer
import kotlinx.coroutines.delay

/** Compose chart for counts only. Notification content stays in the existing store and detail flow. */
internal object NotificationChart {
    @JvmStatic
    fun create(owner: ComponentActivity, values: IntArray, labels: Array<String>, descriptions: Array<String>, animate: Boolean, select: IntConsumer): ComposeView {
        val snapshot = values.copyOf()
        val labelSnapshot = labels.copyOf()
        val descriptionSnapshot = descriptions.copyOf()
        return ComposeView(owner).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindowOrReleasedFromPool)
            setContent {
                val appearance = rememberMojiAppearance()
                MojiTheme(appearance.style, appearance.theme) {
                    Histogram(snapshot, labelSnapshot, descriptionSnapshot, animate, select)
                }
            }
        }
    }
}

@Composable
internal fun Histogram(values: IntArray, labels: Array<String>, descriptions: Array<String>, animate: Boolean, select: IntConsumer) {
    val colors = MojiTheme.colors
    val apple = MojiTheme.style == 2
    val maximum = values.maxOrNull()?.coerceAtLeast(1) ?: 1
    val fontScale = LocalDensity.current.fontScale.coerceAtLeast(1f)
    val textHeight = (16f * fontScale).dp
    val chartHeight = (68f + 32f * fontScale).dp
    Box(Modifier.fillMaxWidth().height(chartHeight)) {
        Canvas(Modifier.fillMaxSize()) {
            listOf(22.dp, 48.dp, 74.dp).forEach { y ->
                val fromTop = size.height - (100.dp - y).toPx()
                drawLine(colors.line, Offset(0f, fromTop), Offset(size.width, fromTop), strokeWidth = 1.dp.toPx())
            }
        }
        Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.Bottom) {
            values.forEachIndexed { index, count ->
                val barHeight = if (count == 0) 3 else (64L * count / maximum).toInt().coerceAtLeast(5)
                val color = when {
                    count == 0 -> colors.raised
                    MojiTheme.style == 3 && count == maximum -> colors.success
                    MojiTheme.style == 3 -> lerp(colors.surface, colors.success, .50f)
                    apple && count == maximum -> colors.accent
                    apple -> lerp(colors.surface, colors.accent, .68f)
                    count == maximum -> colors.foreground
                    else -> colors.muted.copy(alpha = .66f)
                }
                val enabled = animate && count > 0 && Motion.enabled()
                val progress = remember(index, enabled) { Animatable(if (enabled) .35f else 1f) }
                LaunchedEffect(progress, enabled) {
                    if (enabled) {
                        delay(index * 15L)
                        progress.animateTo(1f, tween(230, easing = FastOutSlowInEasing))
                    }
                }
                Column(
                    modifier = Modifier.weight(1f).height(chartHeight)
                        .semantics(mergeDescendants = true) { contentDescription = descriptions[index] }
                        .clickable { select.accept(index) },
                    verticalArrangement = Arrangement.Bottom,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(if (count == 0) "" else count.toString(), Modifier.fillMaxWidth().height(textHeight), color = colors.muted, fontSize = 10.sp, textAlign = TextAlign.Center, maxLines = 1)
                    Box(Modifier.width(15.dp).height(barHeight.dp)
                        .graphicsLayer { scaleY = progress.value; transformOrigin = TransformOrigin(.5f, 1f) }
                        .alpha(.5f + .5f * ((progress.value - .35f) / .65f).coerceIn(0f, 1f))
                        .background(color, RoundedCornerShape(MojiTheme.corner(5))))
                    Text(labels[index], Modifier.fillMaxWidth().padding(top = 4.dp).height(textHeight), color = colors.muted, fontSize = 10.sp, textAlign = TextAlign.Center, maxLines = 1)
                }
            }
        }
    }
}
