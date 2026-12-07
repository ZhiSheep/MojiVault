package app.moji.vault

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.dp

/** A segmented rail for real progress values in the Onyx theme. */
@Composable
internal fun OnyxProgressRail(fraction: Float, modifier: Modifier = Modifier) {
    val target = fraction.coerceIn(0f, 1f)
    val progress by animateFloatAsState(target, animationSpec = if (Motion.enabled()) tween(220) else snap(), label = "progress")
    val track = MojiTheme.subtleSelection
    val reached = MojiTheme.colors.foreground
    Canvas(modifier.height(DesignTokens.RAIL_HEIGHT_DP.dp)) {
        val count = 6
        val gap = DesignTokens.RAIL_GAP_DP.dp.toPx()
        val segment = ((size.width - gap * (count - 1)) / count).coerceAtLeast(0f)
        val radius = CornerRadius(size.height / 2f)
        repeat(count) { index ->
            val x = index * (segment + gap)
            drawRoundRect(track, topLeft = Offset(x, 0f), size = Size(segment, size.height), cornerRadius = radius)
            val fill = ((progress * count) - index).coerceIn(0f, 1f)
            if (fill > 0f) drawRoundRect(reached, topLeft = Offset(x, 0f),
                size = Size(segment * fill, size.height), cornerRadius = radius)
        }
    }
}
