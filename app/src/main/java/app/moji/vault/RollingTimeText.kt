package app.moji.vault

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.SideEffect
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit

/** Only changed digit slots animate; callers disable it for off-screen or stopped content. */
@Composable
internal fun RollingTimeText(text: String, size: TextUnit, color: Color, weight: FontWeight,
                             enabled: Boolean, ascending: Boolean, modifier: Modifier = Modifier) {
    val style = TextStyle(color = color, fontSize = size, fontWeight = weight,
        fontFamily = FontFamily.Monospace, fontFeatureSettings = "tnum")
    RollingDigits(text, style, enabled, ascending, modifier)
}

// Keep the prior value outside snapshot state so the direction stays fixed during a transition.
@Composable
internal fun numberAscending(value: Long): Boolean {
    val previous = remember { longArrayOf(value) }
    val direction = remember(value) { value >= previous[0] }
    SideEffect { previous[0] = value }
    return direction
}

@Composable
internal fun MetricNumber(text: String, size: TextUnit, color: Color, weight: FontWeight,
                          modifier: Modifier = Modifier) {
    val style = TextStyle(color = color, fontSize = size, fontWeight = weight, fontFeatureSettings = "tnum")
    val value = text.toLongOrNull()
    val direction = numberAscending(value ?: 0)
    BoxWithConstraints(modifier) {
        val measure = rememberTextMeasurer()
        if (value == null || measure.measure(text, style, maxLines = 1).size.width + text.length > constraints.maxWidth)
            Text(text, style = style, maxLines = 1, overflow = TextOverflow.Ellipsis)
        else RollingDigits(text, style, true, direction)
    }
}

@Composable
internal fun RollingDigits(text: String, style: TextStyle, enabled: Boolean, ascending: Boolean,
                           modifier: Modifier = Modifier) {
    if (!enabled || !Motion.enabled()) {
        Text(text, modifier, maxLines = 1, style = style)
        return
    }
    Row(modifier.clearAndSetSemantics { contentDescription = text }, verticalAlignment = Alignment.CenterVertically) {
        text.forEachIndexed { index, char ->
            key(text.lastIndex - index) {
                if (!char.isDigit()) Text(char.toString(), maxLines = 1, style = style)
                else AnimatedContent(targetState = char, modifier = Modifier.clipToBounds(),
                    transitionSpec = {
                        val inDirection: (Int) -> Int = { if (ascending) it else -it }
                        val outDirection: (Int) -> Int = { if (ascending) -it else it }
                        (slideInVertically(tween(180), initialOffsetY = inDirection) + fadeIn(tween(150))) togetherWith
                            (slideOutVertically(tween(180), targetOffsetY = outDirection) + fadeOut(tween(150)))
                    }, contentAlignment = Alignment.Center, label = "time digit") { digit ->
                    Text(digit.toString(), maxLines = 1, style = style)
                }
            }
        }
    }
}
