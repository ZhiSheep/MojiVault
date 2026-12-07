package app.moji.vault

import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.function.IntConsumer

/** Compose presentation only: notification filters and state stay owned by the activity. */
internal object NotificationSegments {
    @JvmStatic
    fun create(owner: ComponentActivity, labels: Array<String>, selected: Int, select: IntConsumer): ComposeView {
        return ComposeView(owner).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindowOrReleasedFromPool)
            setContent {
                val appearance = rememberMojiAppearance()
                MojiTheme(appearance.style, appearance.theme) {
                    Segments(labels, selected, select)
                }
            }
        }
    }
}

@Composable
internal fun Segments(labels: Array<String>, selected: Int, select: IntConsumer) {
    val colors = MojiTheme.colors
    val apple = MojiTheme.style == 2
    if (MojiTheme.style == 1 || MojiTheme.style == 3) {
        MotionSegments(labels.toList(), selected, colors.raised, MojiTheme.subtleSelection,
            colors.foreground, colors.muted, 14.dp, 10.dp, Role.Tab, 48.dp) { select.accept(it) }
        return
    }
    val selectedColor = if (apple) {
        if (MojiTheme.isDark) lerp(colors.raised, colors.foreground, .14f)
        else colors.surface
    } else colors.action
    Row(
        modifier = Modifier.fillMaxWidth().background(colors.raised, RoundedCornerShape(MojiTheme.corner(if (apple) 12 else 26)))
            .padding(3.dp).selectableGroup(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        labels.forEachIndexed { index, label ->
            val on = index == selected
            Box(
                modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                    .background(if (on) selectedColor else Color.Transparent, RoundedCornerShape(MojiTheme.corner(if (apple) 9 else 23)))
                    .selectable(selected = on, role = Role.Tab, onClick = { select.accept(index) }),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = label,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 3.dp, vertical = 8.dp),
                    style = TextStyle(
                        color = if (on) { if (apple) colors.foreground else colors.onAction } else colors.muted,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center,
                        platformStyle = PlatformTextStyle(includeFontPadding = false),
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
