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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** A choice belongs to one record, whether made in its editor or detail sheet. */
@Composable
internal fun TimeDisplayPicker(selected: Int, onImage: Boolean = false, enabled: Boolean = true, select: (Int) -> Unit) {
    val colors = MojiTheme.colors
    val track = if (onImage) Color.Black.copy(alpha = .28f) else colors.raised
    val active = if (onImage) Color.White else colors.surface
    val activeText = if (onImage) Color(0xFF181818) else colors.foreground
    val inactiveText = if (onImage) Color.White.copy(alpha = .85f) else colors.muted
    MotionSegments(listOf("简洁", "进度", "时间格"), selected, track, active, activeText, inactiveText,
        containerRadius = 15.dp, indicatorRadius = 11.dp, role = Role.RadioButton,
        minimumHeight = 44.dp, enabled = enabled, onSelect = select)
}
