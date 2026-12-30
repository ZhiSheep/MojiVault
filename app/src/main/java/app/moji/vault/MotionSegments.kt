package app.moji.vault

import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** A single indicator follows the selection; labels retain stable hit and accessibility bounds. */
@Composable
internal fun MotionSegments(
    labels: List<String>, selectedIndex: Int, track: Color, indicator: Color,
    activeText: Color, inactiveText: Color, containerRadius: Dp, indicatorRadius: Dp,
    role: Role, minimumHeight: Dp, enabled: Boolean = true, onSelect: (Int) -> Unit,
) {
    if (labels.isEmpty()) return
    val chosen = selectedIndex.coerceIn(0, labels.lastIndex)
    val designed = MojiTheme.designed
    val position by animateFloatAsState(chosen.toFloat(),
        animationSpec = if (!Motion.enabled()) snap() else if (designed) spring(dampingRatio = .86f, stiffness = 520f)
            else tween(240, easing = CubicBezierEasing(.32f, .72f, 0f, 1f)),
        label = "segment selection")
    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(containerRadius)).background(track).padding(4.dp)) {
        Canvas(Modifier.matchParentSize()) {
            val width = size.width / labels.size
            val corner = indicatorRadius.toPx().coerceAtMost(size.height / 2f)
            drawRoundRect(indicator, topLeft = Offset(width * (if (layoutDirection == androidx.compose.ui.unit.LayoutDirection.Rtl) labels.lastIndex - position else position), 0f), size = Size(width, size.height),
                cornerRadius = CornerRadius(corner, corner))
        }
        Row(Modifier.fillMaxWidth().selectableGroup()) {
            labels.forEachIndexed { index, label ->
                val active = index == chosen
                Box(Modifier.weight(1f).heightIn(min = minimumHeight).clip(RoundedCornerShape(indicatorRadius))
                    .clickable(enabled = enabled, role = role) { if (!active) onSelect(index) }
                    .semantics { selected = active }.padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
                    Text(label, color = if (active) activeText else inactiveText, fontSize = 14.sp,
                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium)
                }
            }
        }
    }
}
