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
internal fun Segments(labels: Array<String>, selected: Int, select: IntConsumer) =
    Segments(labels, selected, select, true)

@Composable
internal fun Segments(labels: Array<String>, selected: Int, select: IntConsumer, enabled: Boolean) {
    val c = MojiTheme.colors
    val apple = MojiTheme.style == 2
    val subtle = apple || MojiTheme.style == 1 || MojiTheme.style == 3
    val radius = MojiTheme.corner(if (apple) 12 else 20)
    MotionSegments(labels.toList(), selected, c.raised,
        when {
            apple && !MojiTheme.isDark -> c.surface
            subtle -> MojiTheme.subtleSelection
            else -> c.action
        }, if (subtle) c.foreground else c.onAction, c.muted,
        radius, (radius - 4.dp).coerceAtLeast(4.dp), Role.Tab, 48.dp, enabled) { select.accept(it) }
}
