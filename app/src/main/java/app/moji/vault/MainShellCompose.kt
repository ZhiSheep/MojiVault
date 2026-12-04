package app.moji.vault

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
import androidx.compose.animation.core.tween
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.InterceptPlatformTextInput
import androidx.compose.ui.platform.PlatformTextInputInterceptor
import androidx.compose.ui.platform.PlatformTextInputMethodRequest
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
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

internal class MainSearchRow(val icon: String, val title: String, val subtitle: String, val action: Runnable)

/** Screen chrome and user controls live in Compose; legacy Glass only paints the dock backdrop. */
internal class MainShellCompose(
    private val activity: MainActivity,
    private val page: String,
    private val previousPage: String,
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

    val content = ComposeView(activity).apply {
        isSaveEnabled = false
        importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS
        setContent {
            MojiTheme(style, theme) {
                ScreenBody(page, previousPage, home, searchState, rows, focusSerial, dismissSerial,
                    onText = { onQuery.accept(it) },
                    onSubmit = { dismissKeyboard() }, onCommand = { command.accept(it) },
                    onStyle = onStyle, onTheme = onTheme, initialPreview = initialPreview, onPreview = onPreview,
                    secure = secure, onSecure = { secure = it; SecurityWindow.enabled(activity,it) },
                    browserTabs = browserTabs, onBrowser = { browserTabs = it; WebOpener.browserTabs(activity,it) })
            }
        }
    }
    val chrome = ComposeView(activity).apply {
        setContent {
            MojiTheme(style, theme) {
                if (navVisible && page != "appearance") {
                    if (style == 2) Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
                        AppleNavigation.Bar(content, page) { command.accept(if (it == "vault") "vaultTab" else it) }
                    } else BottomChrome(activity, content, page, previousPage) { command.accept(it) }
                }
            }
        }
    }
    fun updateResults(items: List<MainSearchRow>) { rows = items }
    fun currentQuery(): String = searchState.text.toString()
    fun clearSearch() { clearSearchState(searchState); rows = emptyList(); onQuery.accept(""); dismissKeyboard() }
    fun requestSearch() { focusSerial++ }
    fun dismissKeyboard() { dismissSerial++ }
    fun setNavigationVisible(visible: Boolean) { navVisible = visible }
}

@Composable
private fun MainIcon(name: String, tint: Color, modifier: Modifier = Modifier) {
    val apple = MojiTheme.style == 2
    val resource = when (name) {
        "home" -> if (apple) R.drawable.phosphor_house else R.drawable.koboyo_house
        "grid" -> if (apple) R.drawable.phosphor_squares_four else R.drawable.lucide_layout_grid
        "settings" -> if (apple) R.drawable.phosphor_sliders_horizontal else R.drawable.koboyo_sliders_horizontal
        "vault", "key-round" -> if (apple) R.drawable.phosphor_key else R.drawable.koboyo_key_round
        "images" -> if (apple) R.drawable.phosphor_images else R.drawable.koboyo_images
        "scan" -> if (apple) R.drawable.phosphor_scan else R.drawable.koboyo_scan_line
        "history" -> if (apple) R.drawable.phosphor_clock_counter_clockwise else R.drawable.lucide_history
        "search" -> if (apple) R.drawable.phosphor_magnifying_glass else R.drawable.koboyo_search
        "close" -> if (apple) R.drawable.phosphor_x else R.drawable.koboyo_x
        "plus" -> if (apple) R.drawable.phosphor_plus else R.drawable.koboyo_plus
        "clock", "time" -> if (apple) R.drawable.phosphor_clock else R.drawable.koboyo_clock
        "bell", "inbox" -> if (apple) R.drawable.phosphor_bell else R.drawable.koboyo_bell
        "web", "globe" -> if (apple) R.drawable.phosphor_globe else R.drawable.lucide_globe
        "book-open-text" -> if (apple) R.drawable.phosphor_book_open_text else R.drawable.koboyo_book_open
        "palette" -> if (apple) R.drawable.phosphor_palette else R.drawable.lucide_palette
        "config" -> if (apple) R.drawable.phosphor_code else R.drawable.koboyo_code_xml
        "shield" -> if (apple) R.drawable.phosphor_shield_check else R.drawable.koboyo_shield_check
        "backup" -> if (apple) R.drawable.phosphor_cloud_arrow_up else R.drawable.koboyo_cloud_upload
        "forward" -> if (apple) R.drawable.phosphor_caret_right else R.drawable.koboyo_chevron_right
        else -> if (apple) R.drawable.phosphor_question else R.drawable.lucide_circle_help
    }
    Image(painterResource(resource), contentDescription = null, colorFilter = ColorFilter.tint(tint), modifier = modifier)
}

@Composable
private fun ScreenBody(page: String, previousPage: String, home: HomeCardsCompose?, searchState: TextFieldState, results: List<MainSearchRow>,
                       focusSerial: Int, dismissSerial: Int, onText: (String) -> Unit,
                       onSubmit: () -> Unit, onCommand: (String) -> Unit,
                       onStyle: IntConsumer, onTheme: IntConsumer, initialPreview: Boolean,
                       onPreview: Consumer<Boolean>, secure: Boolean, onSecure: (Boolean) -> Unit,
                       browserTabs: Boolean, onBrowser: (Boolean) -> Unit) {
    val c = MojiTheme.colors
    val focus = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val query = searchState.text.toString()
    LaunchedEffect(searchState) { snapshotFlow { searchState.text.toString() }.collect { onText(it) } }
    val animate = page in setOf("home","tools","settings") && previousPage in setOf("home","tools","settings") &&
        previousPage != page && android.animation.ValueAnimator.areAnimatorsEnabled()
    val direction = listOf("home", "tools", "settings").indexOf(page)
        .compareTo(listOf("home", "tools", "settings").indexOf(previousPage))
    val entrance = remember(page,previousPage) { Animatable(if(animate) 0f else 1f) }
    LaunchedEffect(page,previousPage) { if(animate) entrance.animateTo(1f,tween(190,easing=CubicBezierEasing(.18f,.8f,.25f,1f))) }
    LaunchedEffect(focusSerial) { if (focusSerial > 0 && page == "home") { focus.requestFocus(); keyboard?.show() } }
    LaunchedEffect(dismissSerial) { if (dismissSerial > 0) { keyboard?.hide(); focusManager.clearFocus() } }
    Column(Modifier.fillMaxSize().background(c.background)) {
        if (page == "appearance") {
            Text("主题外观", Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(start = 18.dp, top = 15.dp, bottom = 14.dp)
                .semantics { heading() }, color = c.foreground, fontSize = 21.sp, fontWeight = FontWeight.Bold)
        } else Header(page, onCommand)
        Column(Modifier.fillMaxSize().graphicsLayer { alpha=entrance.value;translationX=direction*(1f-entrance.value)*12.dp.toPx() }
            .verticalScroll(rememberScrollState()).padding(start = 17.dp, end = 17.dp, top = 12.dp, bottom = 100.dp)) {
            when (page) {
                "home" -> {
                    SearchInput(searchState, focus, onSubmit)
                    AnimatedContent(targetState = query.isBlank(), transitionSpec = {
                        if (android.animation.ValueAnimator.areAnimatorsEnabled())
                            (fadeIn(tween(160, delayMillis = 30)) + slideInVertically(tween(190)) { it / 25 }) togetherWith fadeOut(tween(100))
                        else fadeIn(androidx.compose.animation.core.snap()) togetherWith fadeOut(androidx.compose.animation.core.snap())
                    }, label = "home search") { empty ->
                        Column(Modifier.fillMaxWidth()) {
                            if (empty) home?.Content() else SearchRows(results)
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
    if (MojiTheme.style == 2) {
        val activity = LocalActivity.current
        val safeSource = LocalView.current
        var anchor by remember { mutableStateOf<View?>(null) }
        Row(Modifier.fillMaxWidth().heightIn(min = 66.dp).padding(start = 20.dp, end = 14.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Text(if (page == "settings") "设置" else if (page == "tools") "工具" else "首页",
                Modifier.weight(1f).semantics { heading() }, color = c.foreground, fontSize = 28.sp, fontWeight = FontWeight.Bold)
            Box(Modifier.size(48.dp).clickable { onCommand("moment") }.semantics { contentDescription = "片刻：图片和短句" },
                contentAlignment = Alignment.Center) { MainIcon("images", c.accent, Modifier.size(21.dp)) }
            Box(Modifier.size(48.dp).clip(RoundedCornerShape(24.dp)).clickable {
                if (activity != null) anchor?.let { view ->
                    GlassMenu(activity, view, safeSource).title("快捷操作")
                        .item("clock", "添加日期") { onCommand("timeAdd") }
                        .item("scan", "从截图保存账号") { onCommand("scan") }
                        .item("key-round", "手动添加账号") { onCommand("add") }
                        .item("globe", "打开网址") { onCommand("address") }.show()
                }
            }.semantics { contentDescription = "快捷操作" }, contentAlignment = Alignment.Center) {
                AndroidView(factory = { context -> View(context).apply {
                    importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO; anchor = this
                } }, modifier = Modifier.matchParentSize(), onRelease = { anchor = null })
                MainIcon("plus", c.accent, Modifier.size(24.dp))
            }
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
        MainIcon(icon,c.foreground,Modifier.size(18.dp))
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
    Row(Modifier.fillMaxWidth().padding(top = 13.dp).clip(RoundedCornerShape(MojiTheme.corner(19))).background(c.surface)
        .heightIn(min = 48.dp).padding(start = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        MainIcon("search",c.muted,Modifier.size(20.dp)); Spacer(Modifier.width(9.dp))
        InterceptPlatformTextInput(privateInput) {
            BasicTextField(state = state, modifier = Modifier.weight(1f).focusRequester(focus).semantics { contentDescription = "搜索工具、账号或笔记" },
                lineLimits = TextFieldLineLimits.SingleLine, textStyle = TextStyle(color = c.foreground,fontSize = 14.sp), cursorBrush = SolidColor(c.accent),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search, autoCorrectEnabled = false), onKeyboardAction = { onSubmit() },
                decorator = { inner -> Box { if(value.isEmpty()) Text("搜索工具、账号或笔记",color = c.muted,fontSize = 14.sp); inner() } })
        }
        if(value.isNotEmpty()) Box(Modifier.size(48.dp).clickable { clearSearchState(state) }.semantics { contentDescription = "清除搜索" }, contentAlignment = Alignment.Center) {
            MainIcon("close",c.muted,Modifier.size(16.dp))
        } else Spacer(Modifier.width(12.dp))
    }
}

private fun clearSearchState(state: TextFieldState) {
    state.edit { replace(0,length,"") }
    state.undoState.clearHistory()
}
@Composable
private fun SearchRows(rows: List<MainSearchRow>) {
    val c = MojiTheme.colors
    Spacer(Modifier.height(10.dp))
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(MojiTheme.corner(23))).background(c.surface).padding(horizontal = 12.dp)) {
        rows.forEachIndexed { index, item ->
            if(index > 0) Spacer(Modifier.fillMaxWidth().height(1.dp).background(c.line))
            SettingsRow(item.icon,item.title,item.subtitle, {item.action.run()}, false)
        }
    }
}
private data class ToolItem(val icon: String, val title: String, val subtitle: String, val key: String)
private val tools = listOf(ToolItem("vault","密码库","账号与历史版本","vault"),ToolItem("bell","通知助手","统计与通知记录","inbox"),
    ToolItem("book-open-text","知识库","笔记与网页记录","web"),ToolItem("config","配置中心","规则文件与 AI 规范","config"),ToolItem("clock","时间记录","日期与倒计时","time"))
@Composable
private fun Tools(onCommand: (String)->Unit) {
    val c = MojiTheme.colors
    tools.chunked(2).forEachIndexed { row, pair ->
        Row(Modifier.fillMaxWidth().padding(top = if(row==0) 15.dp else 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            pair.forEach { item ->
                Column(Modifier.weight(1f).heightIn(min = 136.dp).clip(RoundedCornerShape(MojiTheme.corner(24))).background(c.surface)
                    .clickable {onCommand(item.key)}.padding(start = 16.dp,top = 16.dp,end = 14.dp,bottom = 16.dp)) {
                    val tint = if(MojiTheme.style==2)c.foreground else c.accent
                    Box(Modifier.size(44.dp).clip(RoundedCornerShape(MojiTheme.corner(14))).background(if(MojiTheme.style==1) Color.Transparent else c.raised),contentAlignment = Alignment.Center) {
                        MainIcon(item.icon,tint,Modifier.size(25.dp))
                    }
                    Spacer(Modifier.height(17.dp)); Text(item.title,color=c.foreground,fontSize=16.sp,fontWeight=FontWeight.SemiBold)
                    Spacer(Modifier.height(5.dp)); Text(item.subtitle,color=c.muted,fontSize=12.sp)
                }
            }
            if(pair.size==1) Spacer(Modifier.weight(1f))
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
        Divider(); SettingsRow("backup","备份与恢复","WebDAV 网盘与加密文件",{onCommand("backup")})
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
            Switch(checked=secure,onCheckedChange=onSecure,colors=SwitchDefaults.colors(
                checkedThumbColor=if(MojiTheme.style==2)Color.White else c.onAction,
                checkedTrackColor=if(MojiTheme.style==2)c.success else c.action))
        }
    }
    GroupTitle("通知与知识库"); SettingsGroup {
        SettingsRow("bell","通知记录范围","选择应用、记录内容与推广处理",{onCommand("sources")})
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
    val c=MojiTheme.colors;val apple=MojiTheme.style==2
    Text(title,Modifier.padding(start=if(apple)4.dp else 0.dp,top=if(apple)22.dp else 20.dp).semantics{heading()},
        color=if(apple)c.muted else c.foreground,fontSize=if(apple)14.sp else 17.sp,fontWeight=if(apple)FontWeight.Normal else FontWeight.SemiBold)
}
@Composable
private fun SettingsGroup(content: @Composable ColumnScope.()->Unit) {
    val c=MojiTheme.colors
    Column(Modifier.fillMaxWidth().padding(top=10.dp).clip(RoundedCornerShape(MojiTheme.corner(if(MojiTheme.style==2)20 else 23))).background(c.surface)
        .padding(horizontal=12.dp,vertical=3.dp), content=content)
}
@Composable
private fun Divider() { val c=MojiTheme.colors; Spacer(Modifier.fillMaxWidth().padding(start=if(MojiTheme.style==2)46.dp else 0.dp).height(1.dp).background(c.line)) }
@Composable
private fun SettingsRow(icon:String,title:String,subtitle:String,action:()->Unit, showArrow:Boolean=true) {
    val c=MojiTheme.colors
    Row(Modifier.fillMaxWidth().heightIn(min=61.dp).clickable(onClick=action).padding(start=2.dp,top=9.dp,end=1.dp,bottom=9.dp),verticalAlignment=Alignment.CenterVertically) {
        val back = if(MojiTheme.style==1 || MojiTheme.style==2) Color.Transparent else c.raised
        Box(Modifier.size(35.dp).clip(RoundedCornerShape(MojiTheme.corner(12))).background(back),contentAlignment=Alignment.Center) {MainIcon(icon,c.foreground,Modifier.size(if(MojiTheme.style==2)20.dp else 18.dp))}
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
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val navWidth = (maxWidth - 104.dp).coerceIn(144.dp,420.dp)
        val nav=listOf(Triple("home","home","首页"),Triple("tools","grid","工具"),Triple("settings","settings","设置"))
        val selectedIndex=nav.indexOfFirst { it.first == page }.coerceAtLeast(0)
        val oldIndex=nav.indexOfFirst { it.first == previousPage }.let { if(it<0) selectedIndex else it }
        val lens = remember(page,previousPage) { Animatable(activity.navIndicatorStart(oldIndex.toFloat())) }
        LaunchedEffect(page,previousPage) {
            if(android.animation.ValueAnimator.areAnimatorsEnabled())
                lens.animateTo(selectedIndex.toFloat(),tween(260,easing=CubicBezierEasing(.32f,.72f,0f,1f))) { activity.rememberNavIndicator(value) }
            else { lens.snapTo(selectedIndex.toFloat()); activity.rememberNavIndicator(selectedIndex.toFloat()) }
        }
        Row(Modifier.align(Alignment.BottomEnd).padding(end=18.dp,bottom=18.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            val navShape=RoundedCornerShape(50)
            Box(Modifier.width(navWidth).height(62.dp).clip(navShape)) {
                AndroidView(factory={context->FrameLayout(context).apply {Glass.dock(this,safeSource,Ui.mix(Ui.surface(context),Ui.raised(context),.27f),36)}},modifier=Modifier.matchParentSize())
                val tabWidth=(navWidth-8.dp)/nav.size
                Box(Modifier.offset(x=4.dp+tabWidth*lens.value,y=4.dp).width(tabWidth).height(54.dp).clip(navShape).background(c.tint))
                Row(Modifier.fillMaxSize().padding(4.dp),verticalAlignment=Alignment.CenterVertically) {
                    nav.forEach { (key,icon,title) ->
                        val selected=key==page
                        Column(Modifier.weight(1f).fillMaxHeight().clip(navShape)
                            .clickable{if(!selected)onCommand(key)}
                            .semantics{this.selected=selected;contentDescription=title},verticalArrangement=Arrangement.Center,horizontalAlignment=Alignment.CenterHorizontally) {
                            MainIcon(icon,if(selected)c.accent else c.muted,Modifier.size(22.dp))
                            Text(title,color=if(selected)c.accent else c.muted,fontSize=11.sp,fontWeight=if(selected)FontWeight.SemiBold else FontWeight.Normal)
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
    var anchor by remember{mutableStateOf<View?>(null)}
    Box {
        val shape=RoundedCornerShape(50)
        Box(Modifier.size(60.dp).clip(shape).clickable{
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
                if(Ui.style(context)==1)background=Ui.shape(context,Ui.action(context),31)
                else Glass.dock(this,safeSource,Ui.action(context),31)
                anchor=this
            }},modifier=Modifier.matchParentSize())
            MainIcon("plus",c.onAction,Modifier.size(27.dp))
        }
    }
}
