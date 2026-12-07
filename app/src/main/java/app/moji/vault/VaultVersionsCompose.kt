package app.moji.vault

import android.view.View
import android.widget.LinearLayout
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.DateFormat
import java.util.Date

internal interface VaultVersionActions {
    fun showAccount()
    fun tab(value: String)
    fun openVersion(index: Int)
    fun choose(first: Boolean)
    fun more()
}
internal object VaultVersionsCompose {
    @JvmStatic fun attach(activity: VaultActivity, parent: LinearLayout, account: VaultStore.Account,
                          selected: Int, against: Int, fromHistory: Boolean, tab: String,
                          limit: Int, actions: VaultVersionActions) {
        val view = ComposeView(activity).apply {
            isSaveEnabled = false
            importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
            setContent {
                val appearance = rememberMojiAppearance()
                MojiTheme(appearance.style, appearance.theme) {
                    Versions(account, selected, against, fromHistory, tab, limit, actions)
                }
            }
        }
        parent.addView(view, LinearLayout.LayoutParams(-1, -2))
    }
}

@Composable private fun Versions(account: VaultStore.Account, selectedIndex: Int, otherIndex: Int,
                                 fromHistory: Boolean, tab: String, limit: Int, actions: VaultVersionActions) {
    val c = MojiTheme.colors
    var showFirst by remember(account.id, selectedIndex, otherIndex, tab) { mutableStateOf(false) }
    var showSecond by remember(account.id, selectedIndex, otherIndex, tab) { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().padding(top = 7.dp), verticalAlignment = Alignment.CenterVertically) {
            ServiceBadge(account.service, 47)
            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                Text(account.service, color = c.foreground, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                Text(account.user.ifEmpty { "未填写账号" }, Modifier.padding(top = 2.dp), color = c.muted, fontSize = 14.sp)
            }
            if (fromHistory) Text("账号详情", Modifier.heightIn(min = 48.dp).wrapContentHeight(Alignment.CenterVertically)
                .clickable { actions.showAccount() }.padding(horizontal = 10.dp), color = c.accent, fontSize = 14.sp)
        }
        val choices = if (account.versions.size < 2) listOf("详情" to "details", "时间线" to "timeline")
            else listOf("详情" to "details", "时间线" to "timeline", "对比" to "compare")
        Row(Modifier.fillMaxWidth().padding(top = 14.dp)) {
            choices.forEach { (title, id) ->
                val active = tab == id
                Column(Modifier.weight(1f).clickable(role = Role.Tab) { if (!active) actions.tab(id) }
                    .semantics { selected = active }, horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.fillMaxWidth().heightIn(min = 48.dp), contentAlignment = Alignment.Center) {
                        Text(title, color = if (active) c.foreground else c.muted, fontSize = 16.sp, fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal)
                    }
                    Spacer(Modifier.fillMaxWidth().height(2.dp).background(if (active) c.accent else Color.Transparent))
                }
            }
        }
        Spacer(Modifier.fillMaxWidth().height(1.dp).background(c.line))
        when (tab) {
            "timeline" -> {
                Column(Modifier.fillMaxWidth().padding(top = 16.dp).background(c.surface, RoundedCornerShape(MojiTheme.corner(20)))) {
                    account.versions.take(limit).forEachIndexed { index, version ->
                        if (index > 0) Spacer(Modifier.fillMaxWidth().padding(start = 40.dp, end = 14.dp).height(1.dp).background(c.line))
                        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable { actions.openVersion(index) }
                            .padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(10.dp).background(if (index == 0) c.accent else c.raised, RoundedCornerShape(5.dp)))
                            Column(Modifier.weight(1f).padding(start = 15.dp)) {
                                Text("版本 ${account.versions.size - index}${if (index == 0) " · 当前" else ""}", color = c.foreground, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                                Text(stampVersion(version.at), Modifier.padding(top = 5.dp), color = c.muted, fontSize = 14.sp)
                            }
                            VersionChip(version.source)
                        }
                    }
                }
                if (account.versions.size > limit) VersionButton("加载更多版本", Modifier.padding(top = 8.dp)) { actions.more() }
            }
            "compare" -> {
                val first = account.versions.getOrNull(selectedIndex)
                val second = account.versions.getOrNull(otherIndex)
                if (first != null && second != null) {
                    if (LocalConfiguration.current.screenWidthDp >= 620) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            VersionCard(account, selectedIndex, first, true, true, showFirst, showSecond, second.password, actions,
                                Modifier.weight(1f)) { showFirst = !showFirst }
                            VersionCard(account, otherIndex, second, true, false, showSecond, showFirst, first.password, actions,
                                Modifier.weight(1f)) { showSecond = !showSecond }
                        }
                    } else {
                        VersionCard(account, selectedIndex, first, true, true, showFirst, showSecond, second.password, actions) { showFirst = !showFirst }
                        VersionCard(account, otherIndex, second, true, false, showSecond, showFirst, first.password, actions) { showSecond = !showSecond }
                    }
                    Text("同时显示两个密码后，会标出变更范围。", Modifier.padding(top = 8.dp), color = c.muted, fontSize = 14.sp)
                }
            }
            else -> account.versions.getOrNull(selectedIndex)?.let { version ->
                VersionCard(account, selectedIndex, version, false, true, showFirst, false, "", actions) { showFirst = !showFirst }
            }
        }
    }
}

@Composable private fun VersionCard(account: VaultStore.Account, index: Int, version: VaultStore.Version,
                                    compare: Boolean, first: Boolean, visible: Boolean, otherVisible: Boolean,
                                    otherPassword: String, actions: VaultVersionActions, modifier: Modifier = Modifier,
                                    toggle: () -> Unit) {
    val c = MojiTheme.colors
    Column(modifier.fillMaxWidth().padding(top = 12.dp).background(c.surface, RoundedCornerShape(MojiTheme.corner(23))).padding(17.dp)) {
        if (compare) {
            Text(if (first) "选中版本" else "对照版本", color = c.muted, fontSize = 14.sp)
            Box(Modifier.fillMaxWidth().padding(top = 8.dp).heightIn(min = 48.dp).background(c.raised, RoundedCornerShape(MojiTheme.corner(12)))
                .clickable { actions.choose(first) }.padding(horizontal = 14.dp).semantics {
                    contentDescription = (if (first) "选择查看版本" else "选择对照版本") + "，版本 ${account.versions.size - index}"
                }, contentAlignment = Alignment.CenterStart) {
                Text("版本 ${account.versions.size - index}${if (index == 0) " · 当前" else ""}", color = c.foreground, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            }
        } else Text("版本 ${account.versions.size - index}", color = c.foreground, fontSize = 19.sp, fontWeight = FontWeight.SemiBold)
        Row(Modifier.fillMaxWidth().padding(top = 15.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(if (index == 0) "当前密码" else "历史密码", Modifier.weight(1f), color = c.foreground, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            VersionChip(version.source)
        }
        Row(Modifier.fillMaxWidth().padding(top = 3.dp), verticalAlignment = Alignment.CenterVertically) {
            val text = if (!visible) AnnotatedString("••••••••••") else if (compare && otherVisible)
                passwordDiff(version.password, otherPassword, c.accent) else AnnotatedString(version.password)
            Text(text, Modifier.weight(1f), color = c.foreground, fontFamily = FontFamily.Monospace, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
            Box(Modifier.size(48.dp).clickable { toggle() }.semantics { contentDescription = if (visible) "隐藏密码" else "显示密码" }, contentAlignment = Alignment.Center) {
                Image(painterResource(if (MojiTheme.referenceIcons) R.drawable.phosphor_eye else R.drawable.koboyo_eye), null,
                    Modifier.size(20.dp), colorFilter = ColorFilter.tint(c.accent))
            }
        }
        Text(stampVersion(version.at), Modifier.padding(top = 8.dp), color = c.muted, fontSize = 14.sp)
    }
}

private fun passwordDiff(text: String, other: String, accent: Color): AnnotatedString {
    var first = 0; var last = text.length; var otherLast = other.length
    while (first < last && first < otherLast) {
        val cp = Character.codePointAt(text, first)
        if (cp != Character.codePointAt(other, first)) break
        first += Character.charCount(cp)
    }
    while (first < last && first < otherLast) {
        val cp = Character.codePointBefore(text, last)
        if (cp != Character.codePointBefore(other, otherLast)) break
        last -= Character.charCount(cp); otherLast -= Character.charCount(cp)
    }
    return buildAnnotatedString {
        append(text)
        if (first < last) addStyle(SpanStyle(color = accent, textDecoration = TextDecoration.Underline), first, last)
    }
}

private fun stampVersion(at: Long): String = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(at))
@Composable private fun VersionChip(text: String) {
    val c = MojiTheme.colors
    Text(text, Modifier.background(c.tint, RoundedCornerShape(MojiTheme.corner(16))).padding(horizontal = 9.dp, vertical = 4.dp),
        color = c.accent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
}
@Composable private fun VersionButton(text: String, modifier: Modifier = Modifier, click: () -> Unit) {
    val c = MojiTheme.colors
    Box(modifier.fillMaxWidth().heightIn(min = 48.dp).background(c.raised, RoundedCornerShape(MojiTheme.corner(15)))
        .clickable { click() }, contentAlignment = Alignment.Center) { Text(text, color = c.foreground, fontSize = 15.sp) }
}
