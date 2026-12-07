package app.moji.vault

import android.animation.ValueAnimator
import android.view.View
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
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
                        if (index > 0) Spacer(Modifier.height(if (MojiTheme.style == 1) 8.dp else 9.dp))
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
    fun hasSeconds(): Boolean = cards.any { it.visible && !it.entry.past && it.entry.row.timeMinute >= 0 }
}

private data class TimeDisplay(val value: String, val unit: String, val seconds: String, val progress: Float, val ascending: Boolean)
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
    val ascending = r.kind == DateRecords.ANNIVERSARY && AnniversaryMath.since(r.anchor, r.timeMinute, now, ZoneId.systemDefault()).started
    return TimeDisplay(parts.value, parts.unit, parts.seconds, fraction, ascending)
}

@Composable
private fun TimeCard(activity: TimeActivity, card: TimeCardState, open: Consumer<TimeListEntry>) {
    val row = card.entry.row
    val mode = row.displayMode
    val theme = MojiTheme.colors
    val ink = theme.foreground
    val secondary = theme.muted
    val apple = Ui.apple(activity)
    val shape = RoundedCornerShape(MojiTheme.corner(if (apple) 20 else 25))
    val count = card.display
    val animationEnabled = card.visible && !card.entry.past && Motion.enabled()
    val urgent = row.kind != DateRecords.ANNIVERSARY && row.timeMinute >= 0 && !card.entry.past &&
        count.seconds.isNotEmpty() && (count.value == "今天" || count.value == "明天")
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
        if (card.visible != wasVisible) activity.onCardVisibilityChanged()
    }.clip(shape).background(theme.surface).then(if (apple || MojiTheme.designed) Modifier else Modifier.border(1.dp, theme.line, shape))
        .clickable { open.accept(card.entry) }.semantics(mergeDescendants = true) {
            val sky = if (mode != DateRecords.DISPLAY_SKY) "" else if (count.progress.isNaN()) "，天光，${missingProgress(row.kind == DateRecords.ANNIVERSARY, card.entry.past)}"
                else "，天光，已过 ${kotlin.math.round(count.progress.coerceIn(0f, 1f) * 100).toInt()}%"
            contentDescription = "${row.name}，$date，${count.value}${count.unit} ${count.seconds}$sky"
        }) {
        when (mode) {
            DateRecords.DISPLAY_PROGRESS -> TimeProgressBackdrop(count.progress, row.kind == DateRecords.ANNIVERSARY, card.entry.past,
                if (apple) theme.accent else ink, animationEnabled, Modifier.matchParentSize())
            DateRecords.DISPLAY_BLOCKS -> TimeGridBackdrop(count.progress, row.kind == DateRecords.ANNIVERSARY, card.entry.past,
                if (apple) theme.accent else ink, animationEnabled, Modifier.matchParentSize())
            DateRecords.DISPLAY_SKY -> TimeSkyBackground(Modifier.matchParentSize())
        }
        UnifiedTimeCard(row.name, date, count, mode, row.kind == DateRecords.ANNIVERSARY, card.entry.past,
            urgent, animationEnabled, ink, secondary)
    }
}

@Composable
private fun UnifiedTimeCard(name: String, date: String, count: TimeDisplay, mode: Int, anniversary: Boolean, past: Boolean,
                            urgent: Boolean, animate: Boolean, ink: Color, secondary: Color) {
    val minimal = MojiTheme.style == 1 || MojiTheme.style == 3 || MojiTheme.designed
    Row(Modifier.fillMaxWidth().heightIn(min = if (minimal) 82.dp else 96.dp)
        .padding(horizontal = if (minimal) 16.dp else 19.dp, vertical = if (minimal) 11.dp else 14.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (urgent) { UrgencyDot(animate); Spacer(Modifier.width(6.dp)) }
                TimeTitle(name, ink)
            }
            Text(date, Modifier.padding(top = 5.dp), color = secondary, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (mode != DateRecords.DISPLAY_SIMPLE && count.progress.isNaN()) Text(missingProgress(anniversary, past), Modifier.padding(top = 4.dp),
                color = secondary, fontSize = 11.sp, maxLines = 1)
        }
        if (mode == DateRecords.DISPLAY_SKY) {
            Spacer(Modifier.width(4.dp))
            TimeSkySun(count.progress, animate, Modifier.width(48.dp).height(64.dp))
            Spacer(Modifier.width(8.dp))
        } else Spacer(Modifier.width(12.dp))
        Column(horizontalAlignment = Alignment.End) {
            TimeNumber(count, if (minimal) 27 else 29, MojiTheme.numberColor, secondary, animate)
            if (count.seconds.isNotEmpty()) RollingTimeText(count.seconds, 12.sp, secondary, FontWeight.Medium,
                animate, count.ascending, Modifier.padding(top = 2.dp))
        }
    }
}

@Composable private fun UrgencyDot(animate: Boolean) {
    val color = if (MojiTheme.style == 2) MojiTheme.colors.warning else MojiTheme.colors.accent
    val opacity = if (animate) {
        val pulse = rememberInfiniteTransition(label = "time urgency")
        val value by pulse.animateFloat(.48f, 1f, infiniteRepeatable(tween(700, easing = LinearEasing), RepeatMode.Reverse), label = "pulse")
        value
    } else 1f
    Box(Modifier.size(6.dp).background(color.copy(alpha = opacity), RoundedCornerShape(50)))
}

private fun missingProgress(anniversary: Boolean, past: Boolean) = when {
    anniversary -> "尚未开始"
    past -> "暂无进度"
    else -> "设置进度起点"
}

@Composable private fun TimeTitle(name: String, ink: Color) {
    Text(name, color = ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
}

@Composable private fun TimeNumber(count: TimeDisplay, size: Int, ink: Color, secondary: Color, animate: Boolean) {
    Row(verticalAlignment = Alignment.Bottom) {
        if (count.value.all(Char::isDigit)) RollingTimeText(count.value, size.sp, ink, FontWeight.Bold, animate, count.ascending)
        else Text(count.value, color = ink, fontSize = size.sp, fontWeight = FontWeight.Bold, maxLines = 1,
            style = TextStyle(fontFeatureSettings = "tnum"))
        Text(count.unit, Modifier.padding(start = 4.dp, bottom = 3.dp), color = secondary, fontSize = 11.sp, maxLines = 1)
    }
}

@Composable
internal fun TimeProgressBackdrop(fraction: Float, anniversary: Boolean, past: Boolean, ink: Color, animate: Boolean, modifier: Modifier) {
    val target = if (fraction.isNaN()) 0f else kotlin.math.round(fraction.coerceIn(0f, 1f) * 400f) / 400f
    val value = remember { Animatable(0f) }
    var entered by remember { mutableStateOf(false) }
    LaunchedEffect(target, animate) {
        if (!animate || fraction.isNaN()) value.snapTo(target)
        else if (!entered) { entered = true; value.snapTo(0f); value.animateTo(target, tween(500)) }
        else value.animateTo(target, tween(220))
    }
    val progress = value.value
    val description = if (fraction.isNaN()) missingProgress(anniversary, past)
        else "${if (anniversary) "周年" else "时间"}进度，已过 ${kotlin.math.round(progress * 100).toInt()}%"
    Canvas(modifier.semantics { contentDescription = description }) {
        if (progress > 0f) {
            val width = size.width * progress
            drawRect(brush = Brush.horizontalGradient(listOf(ink.copy(alpha = .01f), ink.copy(alpha = .16f)), endX = width),
                size = Size(width, size.height))
            if (progress < 1f) drawLine(ink.copy(alpha = .25f), Offset(width, 12.dp.toPx()),
                Offset(width, size.height - 12.dp.toPx()), 1.5.dp.toPx())
            drawLine(ink.copy(alpha = .42f), Offset(0f, size.height - 1.25.dp.toPx()),
                Offset(width, size.height - 1.25.dp.toPx()), 2.5.dp.toPx())
        }
    }
}

@Composable
internal fun TimeGridBackdrop(fraction: Float, anniversary: Boolean, past: Boolean, ink: Color, animate: Boolean, modifier: Modifier) {
    val progress = if (fraction.isNaN()) 0f else fraction.coerceIn(0f, 1f)
    val entrance = remember { Animatable(0f) }
    var entered by remember { mutableStateOf(false) }
    LaunchedEffect(animate) {
        if (!animate) entrance.snapTo(1f)
        else if (!entered) { entered = true; entrance.snapTo(0f); entrance.animateTo(1f, tween(500, easing = LinearEasing)) }
    }
    val description = if (fraction.isNaN()) missingProgress(anniversary, past)
        else "${if (anniversary) "周年" else "时间"}进度，已过 ${kotlin.math.round(progress * 100).toInt()}%"
    Canvas(modifier.semantics { contentDescription = description }) {
        val columns = 24; val rows = 6; val cells = columns * rows
        val gap = 2.dp.toPx(); val width = (size.width - gap * (columns - 1)) / columns; val height = (size.height - gap * (rows - 1)) / rows
        if (width > 0 && height > 0) repeat(cells) { index ->
            val remaining = if (fraction.isNaN()) .45f else (index + 1 - progress * cells).coerceIn(0f, 1f)
            val column = index % columns
            val fade = ((column.toFloat() / (columns - 1) - .10f) / .90f).coerceIn(0f, 1f)
            val reveal = ((entrance.value * 500f - column * 12f) / 180f).coerceIn(0f, 1f)
            val position = Offset(column * (width + gap), (index / columns) * (height + gap))
            drawRoundRect(ink.copy(alpha = (.025f + remaining * .09f) * fade * reveal), position, Size(width, height), CornerRadius(3.dp.toPx()))
        }
    }
}

@Composable private fun TimeEmpty(history: Boolean) {
    val colors = MojiTheme.colors
    Column(Modifier.fillMaxWidth().background(colors.surface, RoundedCornerShape(MojiTheme.corner(23))).padding(horizontal = 19.dp, vertical = 23.dp)) {
        Text(if (history) "还没有到期记录" else "从一个重要时刻开始", color = colors.foreground, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
        Text(if (history) "单次记录到期后会出现在这里；重复记录会保留每次已到期的时间。" else if (MojiTheme.style == 2) "点击右上角，添加日期或具体时间。" else "点击右下角，添加日期或具体时间。", Modifier.padding(top = 7.dp), color = colors.muted, fontSize = 13.sp, lineHeight = 18.sp)
    }
}

@Composable private fun TimeTabs(activity: TimeActivity, history: Boolean, changeHistory: Consumer<Boolean>) {
    val apple = Ui.apple(activity)
    val minimal = Ui.style(activity) == 1
    val containerRadius = when { apple -> 12.dp; minimal -> 14.dp; else -> 22.dp }
    val selectedRadius = when { apple -> 9.dp; minimal -> 10.dp; else -> 17.dp }
    val selectedSurface = when {
        minimal -> MojiTheme.subtleSelection
        apple -> Color(if (Ui.theme(activity) == 1) Ui.surface(activity) else Ui.mix(Ui.raised(activity), Ui.fg(activity), .14f))
        else -> Color(Ui.action(activity))
    }
    MotionSegments(listOf("进行中", "历史"), if (history) 1 else 0, Color(Ui.raised(activity)), selectedSurface,
        Color(if (apple || minimal) Ui.fg(activity) else Ui.onAction(activity)), Color(Ui.mutedColor(activity)),
        containerRadius, selectedRadius, Role.Tab, 48.dp) { changeHistory.accept(it == 1) }
}

@Composable private fun MoreHistory(activity: TimeActivity, loadMore: Runnable) {
    Box(Modifier.fillMaxWidth().heightIn(min = 48.dp).background(Color(Ui.raised(activity)), RoundedCornerShape(15.dp))
        .clickable(role = Role.Button) { loadMore.run() }.padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
        BasicText("查看更多历史", style = TextStyle(color = Color(Ui.fg(activity)), fontSize = 15.sp, fontWeight = FontWeight.Medium))
    }
}
