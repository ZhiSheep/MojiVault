package app.moji.vault

import android.animation.ValueAnimator
import android.view.View
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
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
import androidx.compose.ui.graphics.Brush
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

/** A history occurrence is a distinct item even when it shares a database row. */
internal class TimeListEntry(val row: DateRecords.Row, val date: LocalDate, val past: Boolean)

private data class TimeCardKey(val id: Long, val date: LocalDate, val past: Boolean, val revision: String)
private fun cardKey(entry: TimeListEntry) = TimeCardKey(entry.row.id, entry.date, entry.past, entry.row.revision)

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
) {
    private var cards by mutableStateOf(entries.map { TimeCardState(it, now) })
    private var currentHistory by mutableStateOf(history)
    private var currentMore by mutableStateOf(more)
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
                    TimeTabs(activity, currentHistory, changeHistory)
                    Spacer(Modifier.height(if (cards.isEmpty()) 14.dp else 12.dp))
                    if (cards.isEmpty()) TimeEmpty(currentHistory)
                    cards.forEachIndexed { index, card ->
                        if (index > 0) Spacer(Modifier.height(9.dp))
                        key(card.entry.row.id, card.entry.date) { TimeCard(activity, card, open) }
                    }
                    if (currentMore) { Spacer(Modifier.height(14.dp)); MoreHistory(activity, loadMore) }
                }
            }
        }
    }
    fun update(now: Instant) { cards.forEach { it.refreshVisibility(activity); if (it.visible) it.update(now) } }
    fun updateEntries(history: Boolean, entries: List<TimeListEntry>, more: Boolean, now: Instant) {
        val previous = cards.associateBy { cardKey(it.entry) }.toMutableMap()
        val next = entries.map { entry -> previous.remove(cardKey(entry))?.also { it.update(now) } ?: TimeCardState(entry, now) }
        previous.values.forEach { it.hide(); it.coordinates = null }
        cards = next
        currentHistory = history
        currentMore = more
    }
    fun hasSeconds(): Boolean = cards.any { !it.entry.past && it.entry.row.timeMinute >= 0 }
}

private data class TimeDisplay(val value: String, val unit: String, val seconds: String, val progress: Float)
private class TimeCardState(val entry: TimeListEntry, now: Instant) {
    var visible by mutableStateOf(false); private set
    var coordinates: LayoutCoordinates? = null
    var display by mutableStateOf(makeDisplay(entry, now))
    fun update(now: Instant) { val next = makeDisplay(entry, now); if (next != display) display = next }
    fun hide() { visible = false }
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

private fun makeDisplay(entry: TimeListEntry, now: Instant): TimeDisplay {
    val parts = TimeActivity.cardParts(entry.row, entry.date, entry.past, now)
    val r = entry.row
    val fraction = when {
        r.displayMode == DateRecords.DISPLAY_SIMPLE -> Float.NaN
        r.kind == DateRecords.ANNIVERSARY -> TimeProgressMath.anniversaryFraction(r.anchor, r.timeMinute, now, ZoneId.systemDefault())
        else -> TimeProgressMath.fraction(r.createdAt, r.anchor, r.cycle, r.timeMinute, entry.date, now, ZoneId.systemDefault())
    }
    return TimeDisplay(parts.value, parts.unit, parts.seconds, fraction)
}

@Composable
private fun TimeCard(activity: TimeActivity, card: TimeCardState, open: Consumer<TimeListEntry>) {
    val row = card.entry.row
    val mode = row.displayMode
    val theme = MojiTheme.colors
    val ink = theme.foreground
    val secondary = theme.muted
    val shape = RoundedCornerShape(MojiTheme.corner(if (Ui.apple(activity)) 19 else 25))
    val count = card.display
    val date = remember(card.entry.date, row.timeMinute, row.cycle, row.kind) {
        card.entry.date.format(DateTimeFormatter.ofPattern("yyyy.MM.dd")) +
            (if (row.timeMinute < 0) "" else String.format(Locale.ROOT, "  %02d:%02d", row.timeMinute / 60, row.timeMinute % 60)) +
            (if (row.kind == DateRecords.ANNIVERSARY) " · 纪念日" else if (row.cycle == DateMath.ONCE) "" else " · " + DateMath.cycleLabel(row.cycle))
    }
    Box(Modifier.fillMaxWidth().onGloballyPositioned { coordinates ->
        val wasVisible = card.visible
        card.coordinates = coordinates
        card.refreshVisibility(activity)
        if (card.visible && !wasVisible) card.update(Instant.now())
    }.clip(shape).background(theme.surface).border(1.dp, theme.line, shape)
        .clickable { open.accept(card.entry) }) {
        when (mode) {
            DateRecords.DISPLAY_PROGRESS -> TimeProgressBackdrop(count.progress, row.kind == DateRecords.ANNIVERSARY, card.entry.past, ink, Modifier.matchParentSize())
            DateRecords.DISPLAY_BLOCKS -> TimeGridBackdrop(count.progress, row.kind == DateRecords.ANNIVERSARY, card.entry.past, ink, Modifier.matchParentSize())
        }
        when (mode) {
            DateRecords.DISPLAY_PROGRESS -> ProgressTimeCard(row.name, date, count, row.kind == DateRecords.ANNIVERSARY, card.entry.past, ink, secondary)
            DateRecords.DISPLAY_BLOCKS -> GridTimeCard(row.name, date, count, row.kind == DateRecords.ANNIVERSARY, card.entry.past, ink, secondary)
            else -> CompactTimeCard(row.name, date, count, ink, secondary)
        }
    }
}

@Composable
private fun CompactTimeCard(name: String, date: String, count: TimeDisplay, ink: Color, secondary: Color) {
    Row(Modifier.fillMaxWidth().heightIn(min = 84.dp).padding(horizontal = 19.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            TimeTitle(name, ink)
            Text(date, Modifier.padding(top = 5.dp), color = secondary, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.width(12.dp))
        Column(horizontalAlignment = Alignment.End) {
            TimeNumber(count, 29, ink, secondary)
            if (count.seconds.isNotEmpty()) Text(count.seconds, Modifier.padding(top = 2.dp), color = secondary, fontSize = 11.sp, maxLines = 1, style = TextStyle(fontFeatureSettings = "tnum"))
        }
    }
}

@Composable
private fun ProgressTimeCard(name: String, date: String, count: TimeDisplay, anniversary: Boolean, past: Boolean, ink: Color, secondary: Color) {
    Column(Modifier.fillMaxWidth().heightIn(min = 112.dp).padding(horizontal = 19.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.SpaceBetween) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) { TimeTitle(name, ink) }
            Spacer(Modifier.width(10.dp))
            Text(date, Modifier.widthIn(max = 160.dp), color = secondary, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.height(9.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
            Column(Modifier.weight(1f)) {
                TimeNumber(count, 33, ink, secondary)
                if (count.seconds.isNotEmpty()) Text(count.seconds, color = secondary, fontSize = 12.sp, maxLines = 1, style = TextStyle(fontFeatureSettings = "tnum"))
            }
            Text(if (count.progress.isNaN()) missingProgress(anniversary, past)
                else "${if (anniversary) "周年进度" else "已过"} ${kotlin.math.round(count.progress * 100).toInt()}%",
                Modifier.padding(bottom = 3.dp), color = secondary, fontSize = 12.sp, maxLines = 1)
        }
    }
}

@Composable
private fun GridTimeCard(name: String, date: String, count: TimeDisplay, anniversary: Boolean, past: Boolean, ink: Color, secondary: Color) {
    Row(Modifier.fillMaxWidth().heightIn(min = 112.dp).padding(horizontal = 19.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Column {
            TimeNumber(count, 34, ink, secondary)
            if (count.seconds.isNotEmpty()) Text(count.seconds, color = secondary, fontSize = 11.sp, maxLines = 1, style = TextStyle(fontFeatureSettings = "tnum"))
        }
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f),horizontalAlignment = Alignment.End) {
            Text(name, color = ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(date, Modifier.padding(top = 5.dp), color = secondary, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (count.progress.isNaN()) Text(missingProgress(anniversary, past), Modifier.padding(top = 4.dp),
                color = secondary, fontSize = 11.sp, maxLines = 1)
        }
    }
}

private fun missingProgress(anniversary: Boolean, past: Boolean) = when {
    anniversary -> "尚未开始"
    past -> "暂无进度"
    else -> "设置进度起点"
}

@Composable private fun TimeTitle(name: String, ink: Color) {
    Text(name, color = ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
}

@Composable private fun TimeNumber(count: TimeDisplay, size: Int, ink: Color, secondary: Color) {
    Row(verticalAlignment = Alignment.Bottom) {
        Text(count.value, color = ink, fontSize = size.sp, fontWeight = FontWeight.Bold, maxLines = 1,
            style = TextStyle(fontFeatureSettings = "tnum"))
        Text(count.unit, Modifier.padding(start = 4.dp, bottom = 3.dp), color = secondary, fontSize = 11.sp, maxLines = 1)
    }
}

@Composable
private fun TimeProgressBackdrop(fraction: Float, anniversary: Boolean, past: Boolean, ink: Color, modifier: Modifier) {
    val progress by animateFloatAsState(if (fraction.isNaN()) 0f else fraction.coerceIn(0f, 1f),
        animationSpec = if (ValueAnimator.areAnimatorsEnabled()) tween(220) else snap(), label = "time progress")
    val description = if (fraction.isNaN()) missingProgress(anniversary, past)
        else "${if (anniversary) "周年" else "时间"}进度，已过 ${kotlin.math.round(progress * 100).toInt()}%"
    Canvas(modifier.semantics { contentDescription = description }) {
        if (progress > 0f) {
            val width = size.width * progress
            drawRect(brush = Brush.horizontalGradient(listOf(ink.copy(alpha = .04f), ink.copy(alpha = .10f)), endX = width),
                size = Size(width, size.height))
            if (progress < 1f) drawLine(ink.copy(alpha = .18f), Offset(width, 13.dp.toPx()),
                Offset(width, size.height - 13.dp.toPx()), 1.dp.toPx())
        }
    }
}

@Composable
private fun TimeGridBackdrop(fraction: Float, anniversary: Boolean, past: Boolean, ink: Color, modifier: Modifier) {
    val target = if (fraction.isNaN()) 0f else fraction.coerceIn(0f, 1f)
    val progress by animateFloatAsState(target, animationSpec = if (ValueAnimator.areAnimatorsEnabled()) tween(220) else snap(), label = "time grid")
    val description = if (fraction.isNaN()) missingProgress(anniversary, past)
        else "${if (anniversary) "周年" else "时间"}进度，已过 ${kotlin.math.round(progress * 100).toInt()}%"
    Canvas(modifier.semantics { contentDescription = description }) {
        val columns = 24; val rows = 6; val cells = columns * rows
        val gap = 1.dp.toPx(); val width = (size.width - gap * (columns - 1)) / columns; val height = (size.height - gap * (rows - 1)) / rows
        if (width > 0 && height > 0) repeat(cells) { index ->
            val remaining = if (fraction.isNaN()) .45f else (index + 1 - progress * cells).coerceIn(0f, 1f)
            val position = Offset((index % columns) * (width + gap), (index / columns) * (height + gap))
            drawRoundRect(ink.copy(alpha = .025f + remaining * .065f), position, Size(width, height), CornerRadius(1.dp.toPx()))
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
    MotionSegments(listOf("进行中", "历史"), if (history) 1 else 0, Color(Ui.raised(activity)), Color(selectedSurface),
        Color(if (apple) Ui.fg(activity) else Ui.onAction(activity)), Color(Ui.mutedColor(activity)),
        containerRadius, selectedRadius, Role.Tab, 48.dp) { changeHistory.accept(it == 1) }
}

@Composable private fun MoreHistory(activity: TimeActivity, loadMore: Runnable) {
    Box(Modifier.fillMaxWidth().heightIn(min = 48.dp).background(Color(Ui.raised(activity)), RoundedCornerShape(15.dp))
        .clickable(role = Role.Button) { loadMore.run() }.padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
        BasicText("查看更多历史", style = TextStyle(color = Color(Ui.fg(activity)), fontSize = 15.sp, fontWeight = FontWeight.Medium))
    }
}
