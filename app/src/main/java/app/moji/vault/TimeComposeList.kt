package app.moji.vault

import android.animation.ValueAnimator
import android.graphics.Bitmap
import android.view.View
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.function.Consumer
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** A history occurrence is a distinct item even when it shares a database row. */
internal class TimeListEntry(val row: DateRecords.Row, val date: LocalDate, val past: Boolean)

/** Compose owns the cards; the Activity still owns persistence, navigation and the shared clock. */
internal class TimeComposeList(
    private val activity: TimeActivity,
    history: Boolean,
    entries: List<TimeListEntry>,
    more: Boolean,
    changeHistory: Consumer<Boolean>,
    loadMore: Runnable,
    private val open: Consumer<TimeListEntry>,
    now: Instant,
    private val mode: Int,
) {
    private val cards = entries.map { TimeCardState(it, now, mode) }
    val view: View = ComposeView(activity).apply {
        setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
        setContent {
            // onPause can happen before another frame is composed. Clear references
            // and cancel pending loads directly, instead of waiting for recomposition.
            DisposableEffect(activity) {
                val observer = LifecycleEventObserver { _, event ->
                    when (event) {
                        Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP, Lifecycle.Event.ON_DESTROY ->
                            cards.forEach { it.hide() }
                        Lifecycle.Event.ON_RESUME -> cards.forEach { it.refreshVisibility(activity) }
                        else -> Unit
                    }
                }
                activity.lifecycle.addObserver(observer)
                onDispose {
                    activity.lifecycle.removeObserver(observer)
                    cards.forEach { it.hide(); it.coordinates = null }
                }
            }
            MojiTheme(Ui.style(activity), Ui.theme(activity)) {
                Column(Modifier.fillMaxWidth()) {
                    TimeTabs(activity, history, changeHistory)
                    Spacer(Modifier.height(if (cards.isEmpty()) 14.dp else 10.dp))
                    if (cards.isEmpty()) TimeEmpty(history)
                    cards.forEachIndexed { index, card ->
                        if (index > 0) Spacer(Modifier.height(10.dp))
                        key(card.entry.row.id, card.entry.date) { TimeCard(activity, card, mode, open) }
                    }
                    if (more) { Spacer(Modifier.height(14.dp)); MoreHistory(activity, loadMore) }
                }
            }
        }
    }
    fun update(now: Instant) { cards.forEach { it.refreshVisibility(activity); if (it.visible) it.update(now, mode) } }
    fun hasSeconds(): Boolean = cards.any { !it.entry.past && it.entry.row.timeMinute >= 0 }
}

private data class TimeDisplay(val value: String, val unit: String, val seconds: String, val progress: Float)
private class TimeCardState(val entry: TimeListEntry, now: Instant, mode: Int) {
    var visible by mutableStateOf(false); private set
    var coordinates: LayoutCoordinates? = null
    var image by mutableStateOf<Bitmap?>(null); private set
    var imageEpoch by mutableIntStateOf(0); private set
    private var imageJob: Job? = null
    var display by mutableStateOf(makeDisplay(entry, now, mode))
    fun update(now: Instant, mode: Int) { val next = makeDisplay(entry, now, mode); if (next != display) display = next }
    fun hide() {
        if (visible || image != null || imageJob != null) imageEpoch++
        visible = false
        imageJob?.cancel(); imageJob = null
        // Bitmaps may be shared with TimeVisuals' LRU or another card. Never recycle here.
        image = null
    }
    fun track(job: Job) { imageJob = job }
    fun untrack(job: Job) { if (imageJob === job) imageJob = null }
    fun showImage(bitmap: Bitmap?) { image = bitmap }
    fun refreshVisibility(activity: TimeActivity) {
        if (!activity.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) { hide(); return }
        val position=coordinates
        if (position == null || !position.isAttached) { hide(); return }
        val bounds=position.boundsInWindow()
        val metrics=activity.resources.displayMetrics
        val onScreen=bounds.width > 0f && bounds.height > 0f && bounds.bottom > 0f && bounds.top < metrics.heightPixels && bounds.right > 0f && bounds.left < metrics.widthPixels
        if (onScreen) visible = true else hide()
    }
}

/** At most two blocking image decodes, with fixed stripes to coalesce equal keys. */
private object TimeImageDecoder {
    @OptIn(ExperimentalCoroutinesApi::class)
    val dispatcher = Dispatchers.IO.limitedParallelism(2)
    private val locks = Array(32) { Mutex() }
    fun lock(key: String): Mutex = locks[(key.hashCode() and Int.MAX_VALUE) % locks.size]
}
private fun makeDisplay(entry: TimeListEntry, now: Instant, mode: Int): TimeDisplay {
    val parts = TimeActivity.cardParts(entry.row, entry.date, entry.past, now)
    val r = entry.row
    val fraction = if (mode == 0 || r.kind == DateRecords.ANNIVERSARY) Float.NaN else
        TimeProgressMath.fraction(r.createdAt, r.anchor, r.cycle, r.timeMinute, entry.date, now, ZoneId.systemDefault())
    return TimeDisplay(parts.value, parts.unit, parts.seconds, fraction)
}

@Composable
private fun TimeCard(activity: TimeActivity, card: TimeCardState, mode: Int, open: Consumer<TimeListEntry>) {
    val row = card.entry.row
    val colors = MojiTheme.colors
    val shape = RoundedCornerShape(MojiTheme.corner(if (Ui.apple(activity)) 16 else 23))
    val count = card.display
    val date = remember(card.entry.date, row.timeMinute, row.cycle, row.kind) {
        card.entry.date.format(DateTimeFormatter.ofPattern("yyyy.MM.dd")) +
            (if (row.timeMinute < 0) "" else String.format(Locale.ROOT, "  %02d:%02d", row.timeMinute / 60, row.timeMinute % 60)) +
            (if (row.kind == DateRecords.ANNIVERSARY) " · 纪念日" else if (row.cycle == DateMath.ONCE) "" else " · " + DateMath.cycleLabel(row.cycle))
    }
    Column(Modifier.fillMaxWidth().onGloballyPositioned { coordinates ->
        val wasVisible = card.visible
        card.coordinates = coordinates
        card.refreshVisibility(activity)
        if (card.visible && !wasVisible) card.update(Instant.now(), mode)
    }.clip(shape).background(colors.surface)
        .then(if (Ui.apple(activity)) Modifier else Modifier.border(1.dp, colors.line, shape))
        .clickable { open.accept(card.entry) }.padding(start = 12.dp, top = 11.dp, end = 15.dp, bottom = 11.dp)
        .heightIn(min = 56.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TimeBadge(activity, card, Modifier.size(48.dp))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(row.name, color = colors.foreground, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(5.dp))
                Text(date, color = colors.muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Spacer(Modifier.width(8.dp))
            Column(horizontalAlignment = Alignment.End) {
                Row(verticalAlignment = Alignment.Bottom) {
                    AnimatedContent(count.value, transitionSpec = {
                        if (ValueAnimator.areAnimatorsEnabled()) fadeIn(tween(150)) togetherWith fadeOut(tween(150))
                        else fadeIn(snap()) togetherWith fadeOut(snap())
                    }, label = "time value") { value ->
                        Text(value, color = colors.foreground, fontSize = 25.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                    }
                    Text(count.unit, Modifier.padding(start = 3.dp, bottom = 2.dp), color = colors.muted, fontSize = 11.sp)
                }
                if (count.seconds.isNotEmpty()) Text(count.seconds, Modifier.padding(top = 2.dp), color = colors.muted, fontSize = 11.sp, maxLines = 1)
            }
        }
        if (mode != 0 && row.kind != DateRecords.ANNIVERSARY) {
            if (count.progress.isNaN()) Text("这条记录没有可用的进度起点", Modifier.padding(top = 5.dp), color = colors.muted, fontSize = 11.sp)
            else {
                Spacer(Modifier.height(5.dp))
                TimeProgress(count.progress, mode, Modifier.fillMaxWidth().height(if (mode == 1) 27.dp else 17.dp))
            }
        }
    }
}

@Composable
private fun TimeBadge(activity: TimeActivity, card: TimeCardState, modifier: Modifier) {
    val row = card.entry.row
    val seed = if (row.id > 0) "time-record-${row.id}" else row.icon
    val target = Ui.dp(activity, 128)
    val visible = card.visible
    LaunchedEffect(visible, row.id, row.imageUri, card.imageEpoch) {
        if (!visible) return@LaunchedEffect
        val job = currentCoroutineContext()[Job] ?: return@LaunchedEffect
        card.track(job)
        try {
            val key = (row.imageUri?.takeIf { it.isNotEmpty() } ?: seed) + "@" + target
            val loaded = withContext(TimeImageDecoder.dispatcher) {
                TimeImageDecoder.lock(key).withLock {
                    currentCoroutineContext().ensureActive()
                    TimeVisuals.picture(activity.applicationContext, seed, row.imageUri, target)
                }
            }
            if (card.visible && activity.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) card.showImage(loaded)
        } finally { card.untrack(job) }
    }
    Box(modifier.clip(RoundedCornerShape(15.dp)).background(MojiTheme.colors.raised)) {
        card.image?.takeUnless { it.isRecycled }?.let {
            Image(it.asImageBitmap(), contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        }
    }
}

@Composable
private fun TimeProgress(fraction: Float, mode: Int, modifier: Modifier) {
    val colors = MojiTheme.colors
    val foreground = if (MojiTheme.style == 2) colors.accent else colors.foreground
    val quiet = androidx.compose.ui.graphics.lerp(colors.surface, foreground, .13f)
    val progress by animateFloatAsState(fraction.coerceIn(0f, 1f),
        animationSpec = if (ValueAnimator.areAnimatorsEnabled()) tween(420) else snap(), label = "time progress")
    Canvas(modifier.semantics { contentDescription = "时间进度，已过 ${kotlin.math.round(progress * 100).toInt()}%" }) {
        if (mode == 2) {
            val gap = 3.dp.toPx(); val h = 6.dp.toPx(); val width = (size.width - gap * 11) / 12
            if (width > 0) repeat(12) { i ->
                val x = i * (width + gap); val y = (size.height - h) / 2; val remain = (i + 1 - progress * 12).coerceIn(0f, 1f)
                drawRoundRect(quiet, Offset(x, y), Size(width, h), CornerRadius(h / 2))
                if (remain > 0) drawRoundRect(foreground.copy(alpha = (40 + remain * 200) / 255f), Offset(x, y), Size(width, h), CornerRadius(h / 2))
            }
        } else {
            val left = 7.dp.toPx(); val right = size.width - left; val y = size.height - 4.dp.toPx(); val thickness = 3.dp.toPx()
            if (right > left) {
                drawLine(colors.raised, Offset(left, y), Offset(right, y), thickness)
                val x = left + (right - left) * progress
                drawLine(foreground, Offset(left, y), Offset(x, y), thickness)
                val top = y - 14.dp.toPx(); drawCircle(foreground, 2.dp.toPx(), Offset(x, top))
                val stroke = 1.5.dp.toPx()
                drawLine(foreground, Offset(x, top + 3.dp.toPx()), Offset(x, top + 8.dp.toPx()), stroke)
                drawLine(foreground, Offset(x, top + 5.dp.toPx()), Offset(x - 3.dp.toPx(), top + 7.dp.toPx()), stroke)
                drawLine(foreground, Offset(x, top + 5.dp.toPx()), Offset(x + 3.dp.toPx(), top + 6.dp.toPx()), stroke)
                drawLine(foreground, Offset(x, top + 8.dp.toPx()), Offset(x - 2.5.dp.toPx(), top + 11.dp.toPx()), stroke)
                drawLine(foreground, Offset(x, top + 8.dp.toPx()), Offset(x + 2.5.dp.toPx(), top + 11.dp.toPx()), stroke)
            }
        }
    }
}

@Composable private fun TimeEmpty(history: Boolean) {
    val colors = MojiTheme.colors
    Column(Modifier.fillMaxWidth().background(colors.surface, RoundedCornerShape(MojiTheme.corner(23))).padding(horizontal = 19.dp, vertical = 23.dp)) {
        Text(if (history) "还没有到期记录" else "从一个重要时刻开始", color = colors.foreground, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
        Text(if (history) "单次记录到期后会出现在这里；重复记录会保留每次已到期的时间。" else "点击右下角，添加日期或具体时间。", Modifier.padding(top = 7.dp), color = colors.muted, fontSize = 13.sp, lineHeight = 18.sp)
    }
}

@Composable private fun TimeTabs(activity: TimeActivity, history: Boolean, changeHistory: Consumer<Boolean>) {
    val apple = Ui.apple(activity)
    val minimal = Ui.style(activity) == 1
    val containerRadius = when { apple -> 12.dp; minimal -> 9.dp; else -> 22.dp }
    val selectedRadius = when { apple -> 9.dp; minimal -> 7.dp; else -> 17.dp }
    val selectedSurface = if (apple) { if (Ui.theme(activity) == 1) Ui.surface(activity) else Ui.mix(Ui.raised(activity), Ui.fg(activity), .14f) } else Ui.action(activity)
    Row(Modifier.fillMaxWidth().background(Color(Ui.raised(activity)), RoundedCornerShape(containerRadius)).padding(4.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
        for (isHistory in listOf(false, true)) {
            val active = history == isHistory
            val text = if (isHistory) "历史" else "进行中"
            val fg = if (active) (if (apple) Ui.fg(activity) else Ui.onAction(activity)) else Ui.mutedColor(activity)
            Box(Modifier.weight(1f).heightIn(min = 48.dp).background(if (active) Color(selectedSurface) else Color.Transparent, RoundedCornerShape(selectedRadius))
                .semantics { selected = active }.clickable(role = Role.Tab) { if (!active) changeHistory.accept(isHistory) }.padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
                BasicText(text, style = TextStyle(color = Color(fg), fontSize = 14.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center))
            }
        }
    }
}

@Composable private fun MoreHistory(activity: TimeActivity, loadMore: Runnable) {
    Box(Modifier.fillMaxWidth().heightIn(min = 48.dp).background(Color(Ui.raised(activity)), RoundedCornerShape(15.dp))
        .clickable(role = Role.Button) { loadMore.run() }.padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
        BasicText("查看更多历史", style = TextStyle(color = Color(Ui.fg(activity)), fontSize = 15.sp, fontWeight = FontWeight.Medium))
    }
}
