package app.moji.vault

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.Context
import android.text.InputType
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.FrameLayout
import androidx.activity.compose.LocalActivity
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.updateTransition
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.InterceptPlatformTextInput
import androidx.compose.ui.platform.PlatformTextInputInterceptor
import androidx.compose.ui.platform.PlatformTextInputMethodRequest
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import java.util.function.Consumer
import java.util.function.IntConsumer
import kotlinx.coroutines.flow.collect

internal class MainSearchRow(val group: String, val icon: String, val title: String, val subtitle: String, val action: Runnable)
// Only graphicsLayer observes movement. Keep the page stack and its effects stable throughout a drag.
private class MainBackPreview(val source: String, val target: String, val fromRight: Boolean) {
    var progress by mutableFloatStateOf(0f)
}

/** Screen chrome and user controls live in Compose; legacy Glass only paints the dock backdrop. */
internal class MainShellCompose(
    private val activity: MainActivity,
    page: String,
    previousPage: String,
    private val style: Int,
    private val theme: Int,
    private val home: HomeCardsCompose?,
    private val command: Consumer<String>,
    private val onQuery: Consumer<String>,
    private val onStyle: IntConsumer,
    private val onTheme: IntConsumer,
    private val initialPreview: Boolean,
    private val onPreview: Consumer<Boolean>,
) {
    // Deliberately not rememberSaveable: search text can contain account clues.
    private val searchState = TextFieldState()
    private var rows by mutableStateOf<List<MainSearchRow>>(emptyList())
    private var focusSerial by mutableIntStateOf(0)
    private var dismissSerial by mutableIntStateOf(0)
    private var navVisible by mutableStateOf(true)
    private var browserTabs by mutableStateOf(WebOpener.browserTabs(activity))
    private var secure by mutableStateOf(SecurityWindow.enabled(activity))
    private var currentPage by mutableStateOf(page)
    private var lastPage by mutableStateOf(previousPage)
    private var backPreview by mutableStateOf<MainBackPreview?>(null)
    private var backAnimator: ValueAnimator? = null
    // Retain visited page compositions, including their scroll state, until the shell is rebuilt.
    private val visitedPages = mutableStateListOf(page)

    val content = ComposeView(activity).apply {
        isSaveEnabled = false
        importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS
        setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
        setContent {
            MojiTheme(style, theme) {
                PageStack(currentPage, visitedPages, backPreview, onPreviewSettled = { source, target ->
                    if (backPreview?.source == source && backPreview?.target == target) backPreview = null
                }) { screen ->
                    ScreenBody(screen, screen == currentPage, home, searchState, rows, focusSerial, dismissSerial,
                        onText = { onQuery.accept(it) },
                        onSubmit = { dismissKeyboard() }, onCommand = { command.accept(it) },
                        onStyle = onStyle, onTheme = onTheme, initialPreview = initialPreview, onPreview = onPreview,
                        secure = secure, onSecure = { secure = it; SecurityWindow.enabled(activity,it) },
                        browserTabs = browserTabs, onBrowser = { browserTabs = it; WebOpener.browserTabs(activity,it) })
                }
            }
        }
    }
    val chrome = ComposeView(activity).apply {
        setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
        setContent {
            MojiTheme(style, theme) {
                if (navVisible && currentPage != "appearance") {
                    BottomChrome(activity, content, currentPage, lastPage) { command.accept(it) }
                }
            }
        }
    }
    fun showPage(page: String) {
        if (page == currentPage) return
        val preview = backPreview
        if (preview != null && !(preview.target == page && preview.progress >= .999f)) cancelBackPreview()
        if (page !in visitedPages) visitedPages.add(page)
        lastPage = currentPage
        currentPage = page
    }
    fun startBackPreview(target: String, fromRight: Boolean) {
        cancelBackPreview()
        if (target !in visitedPages) visitedPages.add(target)
        backPreview = MainBackPreview(currentPage, target, fromRight)
    }
    fun updateBackPreview(progress: Float) {
        backPreview?.progress = progress.coerceIn(0f, 1f)
    }
    fun finishBackPreview(commit: Boolean, done: Runnable) {
        val preview = backPreview ?: return
        val destination = if (commit) 1f else 0f
        val animator = ValueAnimator.ofFloat(preview.progress, destination).apply {
            val distance = kotlin.math.abs(destination - preview.progress)
            duration = if (!Motion.enabled() || distance < .001f) 0L
                else (70L + (if (commit) 120f else 100f) * distance).toLong()
            interpolator = Motion.EASE_OUT
            addUpdateListener { updateBackPreview(it.animatedValue as Float) }
            addListener(object : AnimatorListenerAdapter() {
                private var cancelled = false
                override fun onAnimationCancel(animation: Animator) { cancelled = true }
                override fun onAnimationEnd(animation: Animator) {
                    if (cancelled || backPreview !== preview) return
                    backAnimator = null
                    if (!commit) { backPreview = null; return }
                    done.run()
                    // PageStack clears the preview when the actual Compose transition finishes.
                    if (currentPage != preview.target) backPreview = null
                }
            })
        }
        backAnimator = animator
        animator.start()
    }
    fun cancelBackPreview() {
        backAnimator?.cancel()
        backAnimator = null
        backPreview = null
    }
    fun dispose() {
        cancelBackPreview()
        content.disposeComposition()
        chrome.disposeComposition()
    }
    fun updateResults(items: List<MainSearchRow>) { rows = items }
    fun currentQuery(): String = searchState.text.toString()
    fun clearSearch() { clearSearchState(searchState); rows = emptyList(); onQuery.accept(""); dismissKeyboard() }
    fun requestSearch() { focusSerial++ }
    fun dismissKeyboard() { dismissSerial++ }
    fun setNavigationVisible(visible: Boolean) { navVisible = visible }
}

/** Keep visited screens alive without placing, drawing or exposing inactive screens. */
@Composable
private fun PageStack(page: String, visited: List<String>, preview: MainBackPreview?,
                      onPreviewSettled: (String, String) -> Unit, content: @Composable (String) -> Unit) {
    val order = listOf("home", "tools", "settings", "appearance")
    val transition = updateTransition(page, label = "main pages")
    LaunchedEffect(transition.currentState, transition.targetState, preview, page) {
        if (preview != null && preview.progress >= .999f && preview.target == page &&
            transition.currentState == transition.targetState) onPreviewSettled(preview.source, preview.target)
    }
    Box(Modifier.fillMaxSize()) {
        // The entering screen is drawn last. Keys keep each page's composition and scroll position.
        val pages = if (preview == null) visited.filter { it != page } + page
                    else visited.filter { it != preview.source && it != preview.target } + preview.target + preview.source
        pages.forEach { screen ->
            key(screen) {
                val opacity by transition.animateFloat(
                    transitionSpec = { if (preview == null && Motion.enabled()) tween(220, easing = CubicBezierEasing(.2f,.72f,.2f,1f)) else snap() },
                    label = "$screen visibility"
                ) { selected -> if (selected == screen) 1f else 0f }
                val offset by transition.animateFloat(
                    transitionSpec = { if (preview == null && Motion.enabled()) tween(220, easing = CubicBezierEasing(.2f,.72f,.2f,1f)) else snap() },
                    label = "$screen position"
                ) { selected ->
                    if (selected == screen) 0f else order.indexOf(screen).compareTo(order.indexOf(selected)) * 12f
                }
                val active = screen == page
                val semantics = if (active) Modifier else Modifier.clearAndSetSemantics { }
                Box(Modifier.fillMaxSize().then(semantics).layout { measurable, constraints ->
                    // Keep the previous page measured so a back gesture can reveal it immediately.
                    val placeable = measurable.measure(constraints)
                    layout(placeable.width, placeable.height) {
                        val visible = if (preview != null) screen == preview.source || screen == preview.target
                            else active || opacity > .001f
                        if (visible) placeable.place(0, 0)
                    }
                }.graphicsLayer {
                    if (preview != null && (screen == preview.source || screen == preview.target)) {
                        val direction = if (preview.fromRight) -1f else 1f
                        this.alpha = 1f
                        translationX = if (screen == preview.source) direction * size.width * preview.progress
                            else -direction * 24.dp.toPx() * (1f - preview.progress)
                    } else { this.alpha = opacity; translationX = offset.dp.toPx() }
                }) {
                    content(screen)
                }
            }
        }
    }
}

@Composable
internal fun MainIcon(name: String, tint: Color, modifier: Modifier = Modifier) {
    val apple = MojiTheme.referenceIcons
    val resource = when (name) {
        "reorder" -> if (apple) R.drawable.phosphor_list else R.drawable.koboyo_menu
        "home" -> if (apple) R.drawable.phosphor_house else R.drawable.koboyo_house
        "grid" -> if (apple) R.drawable.phosphor_squares_four else R.drawable.lucide_layout_grid
        "settings" -> if (apple) R.drawable.phosphor_sliders_horizontal else R.drawable.koboyo_sliders_horizontal
        "vault", "key-round" -> if (apple) R.drawable.phosphor_key else R.drawable.koboyo_key_round
        "images" -> if (apple) R.drawable.phosphor_images else R.drawable.koboyo_images
        "scan" -> if (apple) R.drawable.phosphor_scan else R.drawable.koboyo_scan_line
        "history" -> if (apple) R.drawable.phosphor_clock_counter_clockwise else R.drawable.lucide_history
        "receipt" -> R.drawable.moji_receipt
        "search" -> if (apple) R.drawable.phosphor_magnifying_glass else R.drawable.koboyo_search
        "close" -> if (apple) R.drawable.phosphor_x else R.drawable.koboyo_x
        "plus" -> if (apple) R.drawable.phosphor_plus else R.drawable.koboyo_plus
        "clock", "time" -> if (apple) R.drawable.phosphor_clock else R.drawable.koboyo_clock
        "calendar" -> if (apple) R.drawable.phosphor_calendar_blank else R.drawable.koboyo_calendar_days
        "bell", "inbox" -> if (apple) R.drawable.phosphor_bell else R.drawable.koboyo_bell
        "web", "globe" -> if (apple) R.drawable.phosphor_globe else R.drawable.lucide_globe
        "book-open-text" -> if (apple) R.drawable.phosphor_book_open_text else R.drawable.koboyo_book_open
        "palette" -> if (apple) R.drawable.phosphor_palette else R.drawable.lucide_palette
        "config" -> if (apple) R.drawable.phosphor_code else R.drawable.koboyo_code_xml
        "shield" -> if (apple) R.drawable.phosphor_shield_check else R.drawable.koboyo_shield_check
        "backup" -> if (apple) R.drawable.phosphor_cloud_arrow_up else R.drawable.koboyo_cloud_upload
        "forward" -> if (apple) R.drawable.phosphor_caret_right else R.drawable.koboyo_chevron_right
        "back" -> if (apple) R.drawable.phosphor_arrow_left else R.drawable.koboyo_arrow_left
        else -> if (apple) R.drawable.phosphor_question else R.drawable.lucide_circle_help
    }
    Image(painterResource(resource), contentDescription = null, colorFilter = ColorFilter.tint(tint), modifier = modifier)
}

@Composable
private fun ScreenBody(page: String, current: Boolean, home: HomeCardsCompose?, searchState: TextFieldState, results: List<MainSearchRow>,
                       focusSerial: Int, dismissSerial: Int, onText: (String) -> Unit,
                       onSubmit: () -> Unit, onCommand: (String) -> Unit,
                       onStyle: IntConsumer, onTheme: IntConsumer, initialPreview: Boolean,
                       onPreview: Consumer<Boolean>, secure: Boolean, onSecure: (Boolean) -> Unit,
                       browserTabs: Boolean, onBrowser: (Boolean) -> Unit) {
    val c = MojiTheme.colors
    val focus = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val maxSlide = with(androidx.compose.ui.platform.LocalDensity.current) { 8.dp.roundToPx() }
    val query = if (page == "home") searchState.text.toString() else ""
    if (page == "home") LaunchedEffect(searchState) { snapshotFlow { searchState.text.toString() }.collect { onText(it) } }
    if (page == "home") {
        var handledFocus by remember { mutableIntStateOf(0) }
        var handledDismiss by remember { mutableIntStateOf(0) }
        LaunchedEffect(focusSerial, dismissSerial) {
            if (dismissSerial != handledDismiss) { keyboard?.hide(); focusManager.clearFocus(); handledDismiss = dismissSerial }
            if (focusSerial != handledFocus) { focus.requestFocus(); keyboard?.show(); handledFocus = focusSerial }
        }
    }
    val tide = if (MojiTheme.ivory) Color(DesignTokens.IVORY_SAND).copy(alpha = if (MojiTheme.isDark) .22f else .48f) else Color.Transparent
    Column(Modifier.fillMaxSize().background(c.background).then(if (MojiTheme.ivory) Modifier.drawBehind {
        drawRect(Brush.verticalGradient(listOf(Color.Transparent, tide), startY = size.height * .70f, endY = size.height))
    } else Modifier)) {
        if (page == "appearance") {
            Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(start = 18.dp, top = 15.dp, bottom = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                if (MojiTheme.designed) HeaderIcon("back", "返回设置") { onCommand("settings") }
                WorkspaceHeadingMark()
                Text("主题外观", Modifier.semantics { heading() }, color = MojiTheme.titleColor, fontSize = 21.sp, fontWeight = MojiTheme.titleWeight)
            }
        } else Header(page, onCommand)
        Column(Modifier.fillMaxSize()
            .verticalScroll(rememberScrollState()).padding(start = 17.dp, end = 17.dp, top = 12.dp, bottom = 100.dp)) {
            when (page) {
                "home" -> {
                    SearchInput(searchState, focus, onSubmit)
                    AnimatedContent(targetState = query.isBlank(), transitionSpec = {
                        if (Motion.enabled())
                            (fadeIn(tween(160, delayMillis = 30)) + slideInVertically(tween(190)) { minOf(it / 25, maxSlide) }) togetherWith fadeOut(tween(100))
                        else fadeIn(androidx.compose.animation.core.snap()) togetherWith fadeOut(androidx.compose.animation.core.snap())
                    }, label = "home search") { empty ->
                        Column(Modifier.fillMaxWidth()) {
                            if (empty) {
                                StudioShortcuts(onCommand)
                                home?.Content(onCommand, current && query.isBlank())
                            } else SearchRows(results)
                        }
                    }
                }
                "tools" -> Tools(onCommand)
                "appearance" -> AppearancePage(MojiTheme.style, if (MojiTheme.isDark) 0 else 1,
                    onStyle, onTheme, initialPreview, onPreview)
                else -> Settings(onCommand, secure, onSecure, browserTabs, onBrowser)
            }
        }
    }
}

@Composable
private fun Header(page: String, onCommand: (String) -> Unit) {
    val c = MojiTheme.colors
    if (MojiTheme.designed) {
        Row(Modifier.fillMaxWidth().heightIn(min = 72.dp).padding(start = DesignTokens.HORIZONTAL_MARGIN_DP.dp, end = 12.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Text(if (page == "settings") "设置" else if (page == "tools") "工具" else "墨记",
                Modifier.weight(1f).semantics { heading() }, color = c.foreground,
                fontSize = DesignTokens.PAGE_TITLE_SP.sp, fontWeight = if (MojiTheme.ivory) FontWeight.SemiBold else FontWeight.ExtraBold,
                fontFamily = if (MojiTheme.ivory) androidx.compose.ui.text.font.FontFamily.Serif else androidx.compose.ui.text.font.FontFamily.Default)
            HeaderIcon("images", "片刻：图片和短句") { onCommand("moment") }
            if (page == "home") {
                HeaderIcon("scan", "从截图保存账号") { onCommand("scan") }
                HeaderIcon("history", "查找历史密码") { onCommand("history") }
            } else HeaderIcon("search", "搜索工具、账号或笔记") { onCommand("search") }
        }
        return
    }
    if (MojiTheme.style == 3) {
        Row(Modifier.fillMaxWidth().heightIn(min = 60.dp).padding(start = 18.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            WorkspaceHeadingMark()
            Text(if (page == "settings") "设置" else if (page == "tools") "工具" else "墨记",
                Modifier.weight(1f).semantics { heading() }, color = MojiTheme.titleColor, fontSize = 21.sp, fontWeight = MojiTheme.titleWeight)
            HeaderIcon("images", "片刻：图片和短句") { onCommand("moment") }
            if (page == "home") {
                HeaderIcon("scan", "从截图保存账号") { onCommand("scan") }
                HeaderIcon("history", "查找历史密码") { onCommand("history") }
            } else HeaderIcon("search", "搜索工具、账号或笔记") { onCommand("search") }
        }
        return
    }
    if (MojiTheme.style == 2) {
        Row(Modifier.fillMaxWidth().heightIn(min = 66.dp).padding(start = 20.dp, end = 14.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Text(if (page == "settings") "设置" else if (page == "tools") "工具" else "首页",
                Modifier.weight(1f).semantics { heading() }, color = c.foreground, fontSize = 28.sp, fontWeight = FontWeight.Bold)
            Box(Modifier.size(48.dp).clickable { onCommand("moment") }.semantics { contentDescription = "片刻：图片和短句" },
                contentAlignment = Alignment.Center) { MainIcon("images", c.accent, Modifier.size(21.dp)) }
        }
        return
    }
    Box(Modifier.fillMaxWidth().height(50.dp)) {
        Text("墨记", Modifier.align(Alignment.Center), color = c.foreground, fontSize = 17.sp, fontWeight = FontWeight.Bold)
        HeaderAction("images", "片刻", "片刻：图片和短句", Modifier.align(Alignment.CenterStart).padding(start = 14.dp)) { onCommand("moment") }
        if (page == "home") {
            Row(Modifier.align(Alignment.CenterEnd).padding(end = 14.dp).clip(RoundedCornerShape(50)).background(c.surface), verticalAlignment = Alignment.CenterVertically) {
                HeaderIcon("scan", "从截图保存账号") { onCommand("scan") }
                HeaderIcon("history", "查找历史密码") { onCommand("history") }
            }
        } else HeaderAction("search", "", "搜索工具、账号或笔记", Modifier.align(Alignment.CenterEnd).padding(end = 14.dp)) { onCommand("search") }
    }
}
@Composable
private fun HeaderAction(icon: String, title: String, description: String, modifier: Modifier, action: () -> Unit) {
    val c = MojiTheme.colors
    val showTitle=title.isNotEmpty() && LocalConfiguration.current.fontScale < 2f
    Row(modifier.clip(RoundedCornerShape(50)).background(c.surface).clickable(onClick = action)
        .semantics { contentDescription = description }.heightIn(min = 48.dp).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        MainIcon(icon, c.foreground, Modifier.size(18.dp))
        if (showTitle) { Spacer(Modifier.width(5.dp)); Text(title, color = c.foreground, fontSize = 13.sp, fontWeight = FontWeight.Medium) }
    }
}
@Composable
private fun HeaderIcon(icon: String, description: String, action: () -> Unit) {
    val c = MojiTheme.colors
    Box(Modifier.size(48.dp).clickable(onClick = action).semantics { contentDescription = description }, contentAlignment = Alignment.Center) {
        if (MojiTheme.ivory) MainIcon(icon, c.muted, Modifier.size(19.dp))
        else if (MojiTheme.designed) Box(Modifier.size(38.dp).clip(if (MojiTheme.coral) RoundedCornerShape(16.dp) else RoundedCornerShape(50)).background(c.raised), contentAlignment = Alignment.Center) {
            MainIcon(icon, c.foreground, Modifier.size(18.dp))
        } else MainIcon(icon,c.foreground,Modifier.size(18.dp))
    }
}
@Composable
private fun SearchInput(state: TextFieldState, focus: FocusRequester, onSubmit: ()->Unit) {
    val c = MojiTheme.colors
    val value = state.text.toString()
    val privateInput = remember {
        PlatformTextInputInterceptor { request, next ->
            next.startInputMethod(PlatformTextInputMethodRequest { info ->
                val connection = request.createInputConnection(info)
                info.imeOptions = info.imeOptions or EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING
                info.inputType = info.inputType or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
                connection
            })
        }
    }
    SearchFrame(Modifier.padding(top = 13.dp), if (value.isEmpty()) null else ({ clearSearchState(state) })) {
        InterceptPlatformTextInput(privateInput) {
            BasicTextField(state = state, modifier = Modifier.weight(1f).focusRequester(focus).semantics { contentDescription = "搜索工具、账号或笔记" },
                lineLimits = TextFieldLineLimits.SingleLine, textStyle = TextStyle(color = c.foreground,fontSize = 16.sp), cursorBrush = SolidColor(c.accent),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search, autoCorrectEnabled = false), onKeyboardAction = { onSubmit() },
                decorator = { inner -> Box { if(value.isEmpty()) Text("搜索工具、账号或笔记",color = c.muted,fontSize = 16.sp); inner() } })
        }

    }
}

private fun clearSearchState(state: TextFieldState) {
    state.edit { replace(0,length,"") }
    state.undoState.clearHistory()
}
@Composable
private fun SearchRows(rows: List<MainSearchRow>) {
    val c = MojiTheme.colors
    rows.groupBy { it.group }.forEach { (name, group) ->
        GroupTitle(if (group.size > 1) "$name  ·  ${group.size}" else name)
        Column(Modifier.fillMaxWidth().padding(top = 8.dp).clip(RoundedCornerShape(MojiTheme.corner(20)))
            .background(c.surface).padding(horizontal = 12.dp)) {
            group.forEachIndexed { index, item ->
                if (index > 0) Spacer(Modifier.fillMaxWidth().padding(start = 48.dp).height(1.dp).background(c.line))
                SettingsRow(item.icon, item.title, item.subtitle, { item.action.run() }, false)
            }
        }
    }
}
internal data class ToolItem(val icon: String, val title: String, val subtitle: String, val key: String)
private val defaultTools = listOf(
    ToolItem("plus","快捷记录","文字、照片与语音","capture"),
    ToolItem("book-open-text","AI 对话","整理笔记与文章","chat"),
    ToolItem("book-open-text","云端资料库","笔记与网页同步","cloudKB"),ToolItem("vault","加密剪贴板","设备间安全传递","cloudClip"),ToolItem("globe","我的服务器","运行状态、提醒与迁移","server"),ToolItem("vault","密码库","账号与历史版本","vault"),ToolItem("bell","通知助手","统计与通知记录","inbox"),
    ToolItem("book-open-text","知识库","笔记与网页记录","web"),ToolItem("globe","RSS 阅读","未读与稍后阅读","rss"),ToolItem("clock","时间记录","日期与倒计时","time"),
    ToolItem("calendar","订阅日历","订阅、日历和账单","showcase"),ToolItem("receipt","小票机","把一天装进小票","receipt"),
    ToolItem("book-open-text","微信读书","书架与阅读记录","content"))
@Composable
private fun Tools(onCommand: (String)->Unit) {
    val tools = OrderedTools(defaultTools)
    val c = MojiTheme.colors
    if (MojiTheme.designed) {
        Column(Modifier.fillMaxWidth().padding(top = 12.dp)) {
            tools.forEach { item ->
                val rowStyle = if (MojiTheme.coral) Modifier.padding(bottom = 10.dp).clip(RoundedCornerShape(20.dp)).background(c.surface).padding(horizontal = 12.dp) else Modifier
                Row(Modifier.fillMaxWidth().then(rowStyle).heightIn(min = 68.dp).clickable { onCommand(item.key) }
                    .padding(vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(40.dp).clip(RoundedCornerShape(50)).background(if (MojiTheme.ivory) Color.Transparent else c.raised), contentAlignment = Alignment.Center) {
                        MainIcon(item.icon, c.foreground, Modifier.size(20.dp))
                    }
                    Column(Modifier.weight(1f).padding(start = 14.dp, end = 8.dp)) {
                        Text(item.title, color = c.foreground, fontSize = DesignTokens.ROW_TITLE_SP.sp, fontWeight = FontWeight.Bold)
                        Text(item.subtitle, Modifier.padding(top = 4.dp), color = c.muted, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                    MainIcon("forward", MojiTheme.tertiary, Modifier.size(18.dp))
                }
                if (MojiTheme.ivory) Spacer(Modifier.fillMaxWidth().height(0.5.dp).background(c.line))
            }
        }
        return
    }
    val minimal = MojiTheme.style == 1 || MojiTheme.style == 3
    tools.chunked(2).forEachIndexed { row, pair ->
        if(pair.size==1) {
            val item=pair.first()
            Row(Modifier.fillMaxWidth().padding(top=8.dp).clip(RoundedCornerShape(MojiTheme.corner(24))).background(c.surface)
                .clickable { onCommand(item.key) }.heightIn(min=74.dp).padding(horizontal=18.dp,vertical=12.dp),
                verticalAlignment=Alignment.CenterVertically) {
                MainIcon(item.icon,if(MojiTheme.style==2)c.foreground else c.accent,Modifier.size(22.dp))
                Column(Modifier.padding(start=16.dp)) {
                    Text(item.title,color=c.foreground,fontSize=16.sp,fontWeight=FontWeight.SemiBold)
                    Text(item.subtitle,Modifier.padding(top=4.dp),color=c.muted,fontSize=12.sp)
                }
            }
            return@forEachIndexed
        }
        Row(Modifier.fillMaxWidth().padding(top = if(row==0) 15.dp else 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            pair.forEach { item ->
                Column(Modifier.weight(1f).heightIn(min = if(minimal) 118.dp else 136.dp).clip(RoundedCornerShape(MojiTheme.corner(24))).background(c.surface)
                    .clickable {onCommand(item.key)}.padding(start = 16.dp,top = if(minimal) 14.dp else 16.dp,end = 14.dp,bottom = if(minimal) 14.dp else 16.dp)) {
                    val tint = if(MojiTheme.style==2)c.foreground else c.accent
                    Box(Modifier.size(if(minimal) 36.dp else 44.dp).clip(RoundedCornerShape(MojiTheme.corner(14))).background(if(minimal) Color.Transparent else c.raised),contentAlignment = Alignment.Center) {
                        MainIcon(item.icon,tint,Modifier.size(if(minimal) 22.dp else 25.dp))
                    }
                    Spacer(Modifier.height(if(minimal) 11.dp else 17.dp)); Text(item.title,color=c.foreground,fontSize=16.sp,fontWeight=FontWeight.SemiBold)
                    Spacer(Modifier.height(5.dp)); Text(item.subtitle,color=c.muted,fontSize=12.sp)
                }
            }
        }
    }
}
@Composable
private fun Settings(onCommand: (String)->Unit, secure: Boolean, onSecure: (Boolean)->Unit, browserTabs: Boolean, onBrowser: (Boolean)->Unit) {
    GroupTitle("外观与配置")
    SettingsGroup {
        SettingsRow("palette","主题外观",Ui.STYLES[MojiTheme.style]+" · "+Ui.THEMES[if(MojiTheme.isDark)0 else 1],{onCommand("palette")})
        Divider(); SettingsRow("config","配置中心","规则文件与 AI 规范",{onCommand("config")})
    }
    GroupTitle("密码库"); SettingsGroup {
        SettingsRow("shield","进入密码库时验证","选择直接进入或使用主密码",{onCommand("shield")})
    }
    GroupTitle("数据"); SettingsGroup {
        SettingsRow("backup","备份中心","本机版本、定时备份与 WebDAV",{onCommand("backup")})
        Divider(); SettingsRow("globe","我的服务器","VPS、订阅提醒与 RSS 数据库",{onCommand("server")})
    }
    GroupTitle("隐私"); SettingsGroup {
        val c = MojiTheme.colors
        Row(Modifier.fillMaxWidth().heightIn(min=61.dp).clickable {onSecure(!secure)}.padding(vertical=10.dp),verticalAlignment=Alignment.CenterVertically) {
            MainIcon("shield",c.foreground,Modifier.size(35.dp).padding(7.dp))
            Column(Modifier.weight(1f).padding(start=11.dp,end=7.dp)) {
                Text("安全窗口保护",color=c.foreground,fontSize=15.sp,fontWeight=FontWeight.SemiBold)
                Text(if(secure)"密码库、截图识别和通知等页面禁止截图与录屏" else "允许截图和录屏，最近任务可能显示敏感内容",
                    Modifier.padding(top=3.dp),color=c.muted,fontSize=12.sp,maxLines=3)
            }
            Switch(checked=secure,onCheckedChange=onSecure,colors=if(MojiTheme.style==3)
                SwitchDefaults.colors(checkedThumbColor=c.onAction,checkedTrackColor=c.action,uncheckedThumbColor=c.muted,
                    uncheckedTrackColor=c.raised,uncheckedBorderColor=c.line)
                else SwitchDefaults.colors(checkedThumbColor=if(MojiTheme.style==2)Color.White else c.onAction,
                    checkedTrackColor=if(MojiTheme.style==2)c.success else c.action))
        }
    }
    GroupTitle("通知与知识库"); SettingsGroup {
        SettingsRow("bell","通知记录范围","选择应用、记录内容与推广处理",{onCommand("sources")})
        Divider(); SettingsRow("bell","到期提醒","服务器同步与 Google 推送",{onCommand("server")})
        Divider(); SettingsRow("book-open-text","管理知识库","笔记、网页、文件夹与标签",{onCommand("bookmarks")})
        Divider()
        val activity=LocalActivity.current
        val safeSource=LocalView.current
        var anchor by remember { mutableStateOf<View?>(null) }
        Box {
            AndroidView(factory={context->View(context).apply {
                importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO
                anchor=this
            }},modifier=Modifier.matchParentSize())
            SettingsRow("globe","网页打开方式",if(browserTabs)"浏览器标签页 · 通常使用浏览器登录状态" else "内置网页 · 登录状态单独保存",{
                if(activity!=null) anchor?.let { view -> GlassMenu(activity,view,safeSource).title("网页打开方式")
                    .item(if(browserTabs)"globe" else "check","内置网页"){onBrowser(false)}
                    .item(if(browserTabs)"check" else "globe","浏览器标签页"){onBrowser(true)}.show() }
            })
        }
    }
}
@Composable
private fun GroupTitle(title: String) {
    val c=MojiTheme.colors;val apple=MojiTheme.style==2;val minimal=MojiTheme.style==1
    if (MojiTheme.designed) {
        Text(title, Modifier.padding(top = 24.dp).semantics { heading() }, color = c.foreground,
            fontSize = DesignTokens.SECTION_TITLE_SP.sp, fontWeight = FontWeight.Bold)
        return
    }
    Row(Modifier.padding(start=if(apple)4.dp else 0.dp,top=if(apple)22.dp else 20.dp),verticalAlignment=Alignment.CenterVertically) {
        WorkspaceHeadingMark()
        Text(title,Modifier.semantics{heading()},color=if(apple||minimal)c.muted else MojiTheme.titleColor,
            fontSize=if(apple||minimal||MojiTheme.style==3)14.sp else 17.sp,fontWeight=if(apple)FontWeight.Normal else MojiTheme.sectionWeight)
    }
}
@Composable
private fun SettingsGroup(content: @Composable ColumnScope.()->Unit) {
    val c=MojiTheme.colors
    Column(Modifier.fillMaxWidth().padding(top=10.dp).clip(RoundedCornerShape(MojiTheme.corner(if(MojiTheme.style==2)20 else 23))).background(if (MojiTheme.onyx || MojiTheme.ivory) c.background else c.surface)
        .padding(horizontal=12.dp,vertical=3.dp), content=content)
}
@Composable
private fun Divider() { val c=MojiTheme.colors; if (MojiTheme.onyx) Spacer(Modifier.height(2.dp)) else Spacer(Modifier.fillMaxWidth().padding(start=if(MojiTheme.style==2||MojiTheme.style==1||MojiTheme.style==3)46.dp else 0.dp).height(1.dp).background(c.line)) }
@Composable
private fun SettingsRow(icon:String,title:String,subtitle:String,action:()->Unit, showArrow:Boolean=true) {
    val c=MojiTheme.colors
    Row(Modifier.fillMaxWidth().heightIn(min=61.dp).clickable(onClick=action).padding(start=2.dp,top=9.dp,end=1.dp,bottom=9.dp),verticalAlignment=Alignment.CenterVertically) {
        val back = if (MojiTheme.ivory) Color.Transparent else if (MojiTheme.designed) c.raised else if(MojiTheme.style==1 || MojiTheme.style==2 || MojiTheme.style==3) Color.Transparent else c.raised
        Box(Modifier.size(35.dp).clip(if (MojiTheme.designed) RoundedCornerShape(50) else RoundedCornerShape(MojiTheme.corner(12))).background(back),contentAlignment=Alignment.Center) {MainIcon(icon,c.foreground,Modifier.size(if(MojiTheme.style==2)20.dp else 18.dp))}
        Column(Modifier.weight(1f).padding(start=11.dp,end=5.dp)) {
            Text(title,color=c.foreground,fontSize=15.sp,fontWeight=FontWeight.SemiBold)
            if(subtitle.isNotEmpty())Text(subtitle,Modifier.padding(top=3.dp),color=c.muted,fontSize=12.sp,maxLines=3,overflow=TextOverflow.Ellipsis)
        }
        if(showArrow)MainIcon("forward",c.muted,Modifier.size(19.dp))
    }
}
@Composable
private fun BottomChrome(activity: MainActivity, safeSource: View, page: String, previousPage: String, onCommand: (String)->Unit) {
    val c=MojiTheme.colors
    val minimal=MojiTheme.style==1 || MojiTheme.style==3 || MojiTheme.designed
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val navWidth = (maxWidth - 104.dp).coerceIn(144.dp,420.dp)
        val nav=listOf(Triple("home","home","首页"),Triple("tools","grid","工具"),Triple("settings","settings","设置"))
        val selectedIndex=nav.indexOfFirst { it.first == page }.coerceAtLeast(0)
        val oldIndex=nav.indexOfFirst { it.first == previousPage }.let { if(it<0) selectedIndex else it }
        val lens = remember { Animatable(activity.navIndicatorStart(oldIndex.toFloat())) }
        val designed = MojiTheme.designed
        LaunchedEffect(page) {
            if(Motion.enabled())
                lens.animateTo(selectedIndex.toFloat(),if (designed) spring(dampingRatio = .86f, stiffness = 520f) else tween(260,easing=CubicBezierEasing(.32f,.72f,0f,1f))) { activity.rememberNavIndicator(value) }
            else { lens.snapTo(selectedIndex.toFloat()); activity.rememberNavIndicator(selectedIndex.toFloat()) }
        }
        Row(Modifier.align(Alignment.BottomEnd).padding(end=18.dp,bottom=18.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            val navShape=RoundedCornerShape(50)
            Box(Modifier.width(navWidth).height(62.dp).clip(navShape)) {
                if(minimal) Box(Modifier.matchParentSize().background(if (MojiTheme.ivory) c.raised else c.surface))
                else AndroidView(factory={context->FrameLayout(context).apply {Glass.dock(this,safeSource,Ui.mix(Ui.surface(context),Ui.raised(context),.27f),36)}},modifier=Modifier.matchParentSize())
                val tabWidth=(navWidth-8.dp)/nav.size
                val selectedFill=if (MojiTheme.onyx) MojiTheme.subtleSelection else if(minimal) androidx.compose.ui.graphics.lerp(c.surface,c.foreground,.14f) else c.tint
                Box(Modifier.offset(x=4.dp+tabWidth*lens.value,y=4.dp).width(tabWidth).height(54.dp).clip(navShape).background(selectedFill))
                Row(Modifier.fillMaxSize().padding(4.dp),verticalAlignment=Alignment.CenterVertically) {
                    nav.forEach { (key,icon,title) ->
                        val selected=key==page
                        Column(Modifier.weight(1f).fillMaxHeight().clip(navShape)
                            .clickable{if(!selected)onCommand(key)}
                            .semantics{this.selected=selected;contentDescription=title},verticalArrangement=Arrangement.Center,horizontalAlignment=Alignment.CenterHorizontally) {
                            val selectedColor=if(MojiTheme.style==3)c.foreground else c.accent
                            MainIcon(icon,if(selected)selectedColor else c.muted,Modifier.size(22.dp))
                            Text(title,color=if(selected)selectedColor else c.muted,fontSize=11.sp,fontWeight=if(selected)FontWeight.SemiBold else FontWeight.Normal)
                        }
                    }
                }
            }
            QuickAdd(activity,safeSource,onCommand)
        }
    }
}

@Composable
private fun QuickAdd(activity:MainActivity,safeSource:View,onCommand:(String)->Unit){
    val c=MojiTheme.colors
    val minimal=MojiTheme.style==1 || MojiTheme.style==3 || MojiTheme.designed
    var anchor by remember{mutableStateOf<View?>(null)}
    Box {
        val shape=RoundedCornerShape(50)
        val fill = when { MojiTheme.designed -> c.action; minimal -> c.raised; else -> Color.Transparent }
        Box(Modifier.size(60.dp).clip(shape).background(fill)
            .then(if(minimal && !MojiTheme.designed) Modifier.border(1.dp,c.line,shape) else Modifier).clickable{
            anchor?.let { view ->
                GlassMenu(activity,view,safeSource).title("快捷操作")
                    .item("clock","添加日期"){onCommand("timeAdd")}
                    .item("scan","从截图保存账号"){onCommand("scan")}
                    .item("key-round","手动添加账号"){onCommand("add")}
                    .item("globe","打开网址"){onCommand("address")}.show()
            }
        }.semantics{contentDescription="快捷操作"},contentAlignment=Alignment.Center) {
            AndroidView(factory={context->FrameLayout(context).apply {
                importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO
                if(!minimal) Glass.dock(this,safeSource,Ui.action(context),31)
                anchor=this
            }},modifier=Modifier.matchParentSize())
            MainIcon("plus",if(MojiTheme.coral)Color.White else if(MojiTheme.designed)c.onAction else if(minimal)c.foreground else c.onAction,Modifier.size(27.dp))
        }
    }
}
