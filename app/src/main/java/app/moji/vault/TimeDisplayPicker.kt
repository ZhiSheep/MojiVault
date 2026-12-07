package app.moji.vault

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** A choice belongs to one record, whether made in its editor or detail sheet. */
@Composable
internal fun TimeDisplayPicker(selected: Int, onImage: Boolean = false, enabled: Boolean = true, select: (Int) -> Unit) {
    val colors = MojiTheme.colors
    val track = if (onImage) Color.Black.copy(alpha = .28f) else colors.raised
    val active = when {
        onImage -> Color.White
        MojiTheme.style == 1 || MojiTheme.style == 3 || MojiTheme.onyx -> MojiTheme.subtleSelection
        else -> colors.surface
    }
    val activeText = if (onImage) Color(0xFF181818) else colors.foreground
    val inactiveText = if (onImage) Color.White.copy(alpha = .85f) else colors.muted
    val labels = listOf("简洁", "进度", "时间格", "天光")
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        if (maxWidth < 300.dp || LocalConfiguration.current.fontScale >= 1.5f) {
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(15.dp)).background(track).padding(4.dp)) {
                labels.chunked(2).forEachIndexed { row, pair ->
                    Row(Modifier.fillMaxWidth()) {
                        pair.forEachIndexed { column, label ->
                            val index = row * 2 + column
                            val chosen = index == selected
                            Box(Modifier.weight(1f).heightIn(min = 48.dp).clip(RoundedCornerShape(11.dp))
                                .background(if (chosen) active else Color.Transparent)
                                .clickable(enabled = enabled, role = Role.RadioButton) { if (!chosen) select(index) }
                                .semantics { this.selected = chosen }.padding(8.dp), contentAlignment = Alignment.Center) {
                                Text(label, color = if (chosen) activeText else inactiveText, fontSize = 14.sp,
                                    fontWeight = if (chosen) FontWeight.SemiBold else FontWeight.Medium)
                            }
                        }
                    }
                }
            }
        } else MotionSegments(labels, selected, track, active, activeText, inactiveText,
            containerRadius = 15.dp, indicatorRadius = 11.dp, role = Role.RadioButton,
            minimumHeight = if (MojiTheme.style == 1 || MojiTheme.style == 3 || MojiTheme.designed) 48.dp else 44.dp, enabled = enabled, onSelect = select)
    }
}
