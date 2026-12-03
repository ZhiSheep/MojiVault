package app.moji.vault

import android.animation.ValueAnimator
import android.app.Activity
import android.graphics.Bitmap
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Presentation only: fetching, cache and background writes remain activity-owned. */
internal class InspirationScreen(
    activity: Activity,
    private val openPhoto: Runnable,
    private val openQuote: Runnable,
    private val setBackground: Runnable,
    private val clearBackground: Runnable,
    private val next: Runnable,
    private val togglePlay: Runnable,
    canClear: Boolean,
    playing: Boolean,
) {
    private var data by mutableStateOf(InspirationState(canClear = canClear, playing = playing))
    val view = ComposeView(activity).apply {
        setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindowOrReleasedFromPool)
        setContent {
            val appearance = rememberMojiAppearance()
            MojiTheme(appearance.style, appearance.theme) {
                Content(data, openPhoto, openQuote, setBackground, clearBackground, next, togglePlay)
            }
        }
    }

    fun setPhoto(bitmap: Bitmap, credit: String) { data = data.copy(bitmap = bitmap, credit = credit) }
    fun getCurrentBitmap(): Bitmap? = data.bitmap
    fun getCredit(): String = data.credit
    fun setStatus(status: String) { data = data.copy(status = status) }
    fun setQuote(text: String, source: String, hasLink: Boolean) { data = data.copy(quote = text, quoteSource = source, quoteLink = hasLink) }
    fun setPlaying(playing: Boolean) { data = data.copy(playing = playing) }
    fun setBackgroundBusy(busy: Boolean) { data = data.copy(backgroundBusy = busy) }
    fun setCanClear(canClear: Boolean) { data = data.copy(canClear = canClear) }
}

private data class InspirationState(
    val bitmap: Bitmap? = null,
    val credit: String = "NASA · Earthrise",
    val status: String = "正在更新…",
    val quote: String = "留一点空白，给新的发现。",
    val quoteSource: String = "墨记 · 离线短句",
    val quoteLink: Boolean = false,
    val backgroundBusy: Boolean = false,
    val canClear: Boolean = false,
    val playing: Boolean = true,
)

@Composable
private fun Content(data: InspirationState, openPhoto: Runnable, openQuote: Runnable,
                    setBackground: Runnable, clearBackground: Runnable, next: Runnable, togglePlay: Runnable) {
    val colors = MojiTheme.colors
    Column(Modifier.fillMaxSize().background(colors.background)) {
        Text("片刻", Modifier.fillMaxWidth().heightIn(min = 60.dp).padding(start = 18.dp, end = 18.dp, top = 16.dp).semantics { heading() },
            color = colors.foreground, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start = 18.dp, end = 18.dp, top = 14.dp, bottom = 30.dp),
            horizontalAlignment = Alignment.CenterHorizontally) {
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val height = (maxWidth.value * 1.04f).coerceIn(270f, 430f).dp
                val opacity = remember { Animatable(1f) }
                LaunchedEffect(data.bitmap) {
                    if (data.bitmap != null && ValueAnimator.areAnimatorsEnabled()) {
                        opacity.snapTo(.68f); opacity.animateTo(1f, animationSpec = tween(240))
                    } else opacity.snapTo(1f)
                }
                Box(Modifier.fillMaxWidth().height(height).clip(RoundedCornerShape(MojiTheme.corner(26))).background(colors.raised)) {
                    val image = data.bitmap?.takeUnless { it.isRecycled }
                    if (image == null) Image(painterResource(R.drawable.web_earthrise), "精选图片", Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                    else Image(image.asImageBitmap(), "精选图片", Modifier.fillMaxSize().alpha(opacity.value), contentScale = ContentScale.Crop)
                    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent,Color(0x12000000),Color(0xb5000000)))))
                    Text(data.credit, Modifier.align(Alignment.BottomStart).fillMaxWidth().clickable { openPhoto.run() }.padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 14.dp),
                        color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 3, overflow = TextOverflow.Ellipsis)
                }
            }
            Text(data.status, Modifier.fillMaxWidth().padding(top = 9.dp), color = colors.muted, fontSize = 12.sp)
            Row(Modifier.fillMaxWidth().padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Action("设为首页时间背景", false, !data.backgroundBusy, setBackground, Modifier.weight(1f))
                if (data.canClear) Action("清除背景", false, !data.backgroundBusy, clearBackground, Modifier)
            }
            QuotePaper(data, openQuote)
            Row(Modifier.fillMaxWidth().padding(top = 23.dp), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                Action("换一组", true, true, next, Modifier.weight(1f))
                Action(if (data.playing) "暂停播放" else "继续播放", false, true, togglePlay, Modifier.weight(1f))
            }
        }
    }
}

/** A restrained paper edge, used for the existing sentence rather than extra content. */
private object QuotePaperShape : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val radius = with(density) { 11.dp.toPx() }.coerceAtMost(size.minDimension / 4)
        val notch = with(density) { 3.dp.toPx() }
        val step = with(density) { 21.dp.toPx() }
        val path = Path().apply {
            moveTo(radius, 0f); lineTo(size.width - radius, 0f)
            quadraticTo(size.width, 0f, size.width, radius)
            lineTo(size.width, size.height - radius); quadraticTo(size.width, size.height, size.width - radius, size.height)
            lineTo(radius, size.height); quadraticTo(0f, size.height, 0f, size.height - radius)
            var y = size.height - radius - step / 2
            while (y > radius + notch) {
                lineTo(0f, y + notch); quadraticTo(notch * 1.6f, y, 0f, y - notch); y -= step
            }
            lineTo(0f, radius); quadraticTo(0f, 0f, radius, 0f); close()
        }
        return Outline.Generic(path)
    }
}

@Composable
private fun QuotePaper(data: InspirationState, openQuote: Runnable) {
    val dark = MojiTheme.isDark
    val paper = if (dark) Color(0xFF252525) else Color(0xFFF8F7F3)
    val ink = if (dark) Color(0xFFF3F2EE) else Color(0xFF282827)
    val muted = if (dark) Color(0xFFB7B6B2) else Color(0xFF706E68)
    val marker = when {
        dark -> Color(0xFF49535A)
        MojiTheme.style == 1 -> Color(0xFFE1E1DF)
        else -> Color(0xFFDCE6EC)
    }
    val note = if (dark) Color(0xFF343433) else Color(0xFFEDEBE5)
    val marked = remember(data.quote, marker) {
        buildAnnotatedString { withStyle(SpanStyle(background = marker)) { append(data.quote) } }
    }
    Column(Modifier.fillMaxWidth().padding(top = 23.dp, bottom = 4.dp)
        .shadow(if (dark) 0.dp else 2.dp, QuotePaperShape).clip(QuotePaperShape).background(paper)
        .border(1.dp, ink.copy(alpha = .08f), QuotePaperShape).padding(start = 22.dp, end = 18.dp, top = 15.dp, bottom = 18.dp)) {
        Text("“", color = muted.copy(alpha = .8f), fontSize = 45.sp, lineHeight = 42.sp, fontFamily = FontFamily.Serif)
        Text(marked, Modifier.padding(top = 3.dp), color = ink, fontSize = 20.sp, lineHeight = 32.sp, fontFamily = FontFamily.Serif)
        val source = if (data.quoteLink) Modifier.clickable { openQuote.run() } else Modifier
        Column(Modifier.fillMaxWidth().padding(top = 20.dp).clip(RoundedCornerShape(7.dp)).background(note)
            .then(source).padding(horizontal = 13.dp, vertical = 11.dp)) {
            Text("出处", color = muted, fontSize = 12.sp, fontWeight = FontWeight.Medium)
            Text("${data.quoteSource}${if (data.quoteLink) "  ↗" else ""}", Modifier.padding(top = 5.dp),
                color = ink, fontSize = 14.sp, lineHeight = 20.sp)
        }
    }
}

@Composable
private fun Action(label: String, primary: Boolean, enabled: Boolean, action: Runnable, modifier: Modifier) {
    val colors = MojiTheme.colors
    Button(onClick = { action.run() }, modifier = modifier.heightIn(min = 48.dp), enabled = enabled,
        shape = RoundedCornerShape(MojiTheme.corner(15)),
        colors = ButtonDefaults.buttonColors(containerColor = if (primary) colors.action else colors.raised,
            contentColor = if (primary) colors.onAction else colors.foreground)) {
        Text(label, fontSize = 15.sp, fontWeight = FontWeight.Medium)
    }
}
