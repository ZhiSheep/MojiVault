package app.moji.vault

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

/** A quiet, monochrome sky; all geometry is drawn locally and only changes with time. */
@Composable
internal fun TimeSkyBackground(modifier: Modifier = Modifier) {
    val ink = MojiTheme.colors.foreground
    val dark = MojiTheme.isDark
    Canvas(modifier) {
        drawRect(Brush.verticalGradient(listOf(
            ink.copy(alpha = if (dark) .10f else .055f),
            ink.copy(alpha = if (dark) .035f else .018f),
            Color.Transparent
        )))
        val horizon = Path().apply {
            moveTo(0f, size.height * .83f)
            cubicTo(size.width * .26f, size.height * .78f, size.width * .64f, size.height * .87f, size.width, size.height * .79f)
            lineTo(size.width, size.height); lineTo(0f, size.height); close()
        }
        drawPath(horizon, ink.copy(alpha = if (dark) .045f else .035f))
    }
}

/** No frame loop: the sun advances only when the existing visible countdown clock updates. */
@Composable
internal fun TimeSkySun(fraction: Float, animate: Boolean, modifier: Modifier = Modifier) {
    val remaining = TimeSkyMath.remainingHeight(fraction)
    val known = !remaining.isNaN()
    val target = if (known) (remaining * 360f).roundToInt() / 360f else 0f
    val height = remember { Animatable(target) }
    LaunchedEffect(target, animate, known) {
        if (animate && known && Motion.enabled()) height.animateTo(target, tween(300, easing = CubicBezierEasing(.2f,.72f,.2f,1f)))
        else height.snapTo(target)
    }
    val ink = MojiTheme.colors.foreground
    val muted = MojiTheme.colors.muted
    Canvas(modifier) {
        val horizon = size.height * .82f
        val radius = 7.dp.toPx().coerceAtMost(size.minDimension * .16f)
        drawLine(muted.copy(alpha = .42f), Offset(size.width * .12f, horizon), Offset(size.width * .88f, horizon), 1.dp.toPx())
        drawLine(muted.copy(alpha = .18f), Offset(size.width * .25f, horizon + 4.dp.toPx()),
            Offset(size.width * .75f, horizon + 4.dp.toPx()), 1.dp.toPx())
        if (known) {
            val top = radius + 4.dp.toPx()
            val y = (horizon + radius) - (horizon + radius - top) * height.value
            val center = Offset(size.width / 2f, y)
            clipRect(bottom = horizon) {
                drawCircle(brush = Brush.radialGradient(listOf(ink.copy(alpha = .16f), Color.Transparent),
                    center = center, radius = radius * 2.4f), radius = radius * 2.4f, center = center)
                drawCircle(ink.copy(alpha = .72f), radius = radius, center = center)
            }
        }
    }
}
