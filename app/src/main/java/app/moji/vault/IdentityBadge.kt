package app.moji.vault

import android.app.UiModeManager
import android.content.Context
import android.graphics.Color as AndroidColor
import android.os.Build
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp

/** Local-only brand lookup and vector rendering; never performs a network request. */
@Composable
internal fun ServiceBadge(service: String, size: Int, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val mark = remember(service) { WebMarks.knownServiceMark(service) }
    val glyphSize = if (size >= 46) 26 else 21
    if (mark != null) {
        MarkBadge(mark, glyphSize, modifier.size(size.dp))
    } else {
        val foreground = Ui.accent(context)
        val background = Ui.mix(Ui.surface(context), foreground, .10f)
        val border = Ui.mix(Ui.surface(context), foreground, .23f)
        val radius = MojiTheme.corner(if (size >= 46) 16 else 12)
        val shape = RoundedCornerShape(radius)
        val glyph = remember(service) { VaultUi.serviceGlyph(service) }
        Box(modifier.size(size.dp).clip(shape).background(Color(background)).border(1.dp, Color(border), shape),
            contentAlignment = Alignment.Center) {
            Image(painterResource(ToolIcon.resourceFor(context, glyph)), contentDescription = null,
                modifier = Modifier.size(glyphSize.dp), colorFilter = ColorFilter.tint(Color(foreground)))
        }
    }
}

@Composable
internal fun WebsiteBadge(url: String, glyphSize: Int, modifier: Modifier = Modifier) {
    val mark = remember(url) { WebMarks.identify(url) }
    MarkBadge(mark, glyphSize, modifier)
}

@Composable
private fun MarkBadge(mark: WebMarks.Mark, glyphSize: Int, modifier: Modifier) {
    val context = LocalContext.current
    val dark = AndroidColor.luminance(Ui.bg(context)) < .35
    val large = glyphSize >= 24
    val tint = Ui.mix(if (dark) Ui.surface(context) else AndroidColor.WHITE, mark.color, if (dark) .27f else .16f)
    val ink = when (mark) {
        WebMarks.Mark.GITHUB, WebMarks.Mark.NOTION, WebMarks.Mark.APPLE,
        WebMarks.Mark.X, WebMarks.Mark.WIKIPEDIA -> if (dark) 0xfff0f2f5.toInt() else 0xff262b32.toInt()
        else -> Ui.mix(mark.color, if (dark) AndroidColor.WHITE else 0xff101725.toInt(), if (dark) .61f else .28f)
    }
    val shape = RoundedCornerShape(MojiTheme.corner(if (large) 16 else 12))
    val isLight = AndroidColor.luminance(tint) > .42
    val apple = Ui.apple(context)
    val highContrast = Build.VERSION.SDK_INT >= 34 &&
        (context.getSystemService(UiModeManager::class.java)?.contrast ?: 0f) >= .5f
    val upper = Ui.mix(tint, AndroidColor.WHITE, if (apple) { if (isLight) .055f else .07f } else { if (isLight) .12f else .085f })
    val lower = Ui.mix(tint, AndroidColor.BLACK, if (apple) { if (isLight) .012f else .035f } else { if (isLight) .02f else .08f })
    val alpha = if (highContrast) 1f else if (isLight) 232 / 255f else 224 / 255f
    val brush = Brush.verticalGradient(listOf(Color(upper).copy(alpha = alpha), Color(tint).copy(alpha = if (highContrast) 1f else alpha - 12 / 255f), Color(lower).copy(alpha = alpha)))
    val graphic = if (mark.graphic == 0) ToolIcon.resourceFor(context, mark.glyph) else mark.graphic
    val surface = if (Ui.style(context) == 1) Modifier.background(Color(tint)) else Modifier.background(brush)
    val stroke = if (Ui.style(context) == 1) Color(Ui.line(context)) else Color.White.copy(alpha = if (dark) .24f else .48f)
    Box(modifier.clip(shape).then(surface).border(1.dp, stroke, shape), contentAlignment = Alignment.Center) {
        Image(painterResource(graphic), contentDescription = null, modifier = Modifier.size(glyphSize.dp),
            colorFilter = ColorFilter.tint(Color(ink)))
    }
}
