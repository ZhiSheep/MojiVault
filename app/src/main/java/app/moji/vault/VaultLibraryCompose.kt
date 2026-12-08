package app.moji.vault

import android.view.View
import android.widget.LinearLayout
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.maxLength
import androidx.compose.foundation.text.input.then
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.Image
import androidx.compose.ui.graphics.ColorFilter

/** The encrypted data and session stay in VaultActivity; this is presentation only. */
internal interface VaultLibraryActions {
    fun queryChanged(value: String)
    fun history()
    fun favoriteFilter()
    fun open(id: String)
    fun toggleFavorite(id: String)
    fun more()
}

internal object VaultLibraryCompose {
    @JvmStatic fun attach(activity: VaultActivity, parent: LinearLayout,
                          accounts: List<VaultStore.Account>, initialQuery: String,
                          favorite: Boolean, limit: Int, actions: VaultLibraryActions) {
        val view = ComposeView(activity).apply {
            isSaveEnabled = false
            importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
            setContent {
                val appearance = rememberMojiAppearance()
                MojiTheme(appearance.style, appearance.theme) {
                    LibraryScreen(activity, accounts, initialQuery, favorite, limit, actions)
                }
            }
        }
        parent.addView(view, LinearLayout.LayoutParams(-1, -2))
    }
}

@Composable
private fun LibraryScreen(activity: VaultActivity, accounts: List<VaultStore.Account>, initialQuery: String,
                          favorites: Boolean, limit: Int, actions: VaultLibraryActions) {
    val c = MojiTheme.colors
    val queryState = remember { TextFieldState(initialQuery) }
    val query = queryState.text.toString()
    var visibleLimit by remember { mutableIntStateOf(limit) }
    DisposableEffect(queryState) { onDispose { queryState.edit { replace(0, length, "") } } }
    val queryChange = remember(actions) { InputTransformation { visibleLimit = 60; actions.queryChanged(asCharSequence().toString()) } }
    val found = remember(accounts, query, favorites) {
        accounts.asSequence().filter { !favorites || it.favorite }
            .map { it to VaultSearch.identity(query, it) }.filter { it.second > 0 }
            .sortedWith(compareByDescending<Pair<VaultStore.Account, Int>> { it.second }
                .thenByDescending { it.first.versions.firstOrNull()?.at ?: 0L }).map { it.first }.toList()
    }
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().background(c.raised, RoundedCornerShape(MojiTheme.corner(22)))
            .padding(start = 12.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            VaultSymbol(if (MojiTheme.referenceIcons) R.drawable.phosphor_magnifying_glass else R.drawable.koboyo_search,
                c.muted, Modifier.size(20.dp))
            VaultPrivateTextInput {
                Box(Modifier.weight(1f).heightIn(min = 48.dp).padding(start = 9.dp), contentAlignment = Alignment.CenterStart) {
                    if (query.isEmpty()) Text("搜索名称、账号或网址", color = c.muted, fontSize = 16.sp,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                    BasicTextField(state = queryState, inputTransformation = InputTransformation.maxLength(160).then(queryChange),
                        lineLimits = TextFieldLineLimits.SingleLine, textStyle = androidx.compose.ui.text.TextStyle(color = c.foreground, fontSize = 16.sp),
                        cursorBrush = SolidColor(c.accent), keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Search),
                        modifier = Modifier.fillMaxWidth().semantics { contentDescription = "搜索名称、账号或网址" })
                }
            }
            val star = if (MojiTheme.referenceIcons) R.drawable.phosphor_star else R.drawable.koboyo_star
            Row(Modifier.heightIn(min = 48.dp).clip(RoundedCornerShape(MojiTheme.corner(22)))
                .background(if (favorites) c.tint else Color.Transparent).clickable { actions.favoriteFilter() }
                .padding(horizontal = 10.dp).semantics { contentDescription = if (favorites) "显示全部账号" else "只显示星标账号" },
                verticalAlignment = Alignment.CenterVertically) {
                VaultSymbol(star, if (favorites) c.accent else c.foreground, Modifier.size(18.dp))
                Spacer(Modifier.width(5.dp)); Text("星标", color = c.foreground, fontSize = 14.sp)
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(Modifier.background(c.surface, RoundedCornerShape(MojiTheme.corner(16))).padding(3.dp),
            verticalAlignment = Alignment.CenterVertically) {
            VaultNavItem("账号", true, {})
            VaultNavItem("历史密码", false) { actions.history() }
        }
        Row(Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(if (favorites) "星标账号" else "全部账号", Modifier.weight(1f), color = c.foreground,
                fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            Text("${found.size} 个", color = c.muted, fontSize = 13.sp)
        }
        if (found.isEmpty()) {
            val title = if (accounts.isEmpty()) "还没有账号" else if (favorites && query.isEmpty()) "还没有星标账号" else "没有找到匹配账号"
            val description = if (accounts.isEmpty()) (if (MojiTheme.style == 2) "点击右上角添加账号或导入截图。" else "点击右下角添加账号或导入截图。") else if (favorites && query.isEmpty()) "点击账号右侧的星形即可收藏。" else "试试服务名或账号，也可以输入近似拼写。"
            Column(Modifier.fillMaxWidth().background(c.surface, RoundedCornerShape(MojiTheme.corner(23))).padding(17.dp)) {
                Text(title, color = c.foreground, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(6.dp)); Text(description, color = c.muted, fontSize = 14.sp)
            }
        } else {
            Column(Modifier.fillMaxWidth().background(c.surface, RoundedCornerShape(MojiTheme.corner(20))).padding(horizontal = 5.dp, vertical = 3.dp)) {
                found.take(visibleLimit).forEachIndexed { index, account ->
                    if (index > 0) Spacer(Modifier.fillMaxWidth().padding(start = 59.dp, end = 14.dp).height(1.dp).background(c.line))
                    VaultAccountRow(activity, account, actions)
                }
            }
            if (found.size > visibleLimit) {
                Spacer(Modifier.height(8.dp))
                Box(Modifier.fillMaxWidth().heightIn(min = 48.dp).background(c.raised, RoundedCornerShape(MojiTheme.corner(15)))
                    .clickable { actions.more() }, contentAlignment = Alignment.Center) {
                    Text("加载更多", color = c.foreground, fontSize = 15.sp)
                }
            }
        }
    }
}

@Composable private fun RowScope.VaultNavItem(label: String, selected: Boolean, action: () -> Unit) {
    val c = MojiTheme.colors
    Box(Modifier.heightIn(min = 48.dp).clip(RoundedCornerShape(MojiTheme.corner(24)))
        .background(if (selected) c.tint else Color.Transparent).clickable { action() }
        .padding(horizontal = 16.dp).semantics { this.selected = selected }, contentAlignment = Alignment.Center) {
        Text(label, color = if (selected) c.accent else c.muted, fontSize = 13.sp, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal)
    }
}

@Composable private fun VaultSymbol(id: Int, color: Color, modifier: Modifier) {
    Image(painterResource(id), contentDescription = null, colorFilter = ColorFilter.tint(color), modifier = modifier)
}

@Composable private fun VaultAccountRow(activity: VaultActivity, account: VaultStore.Account, actions: VaultLibraryActions) {
    val c = MojiTheme.colors
    Row(Modifier.fillMaxWidth().heightIn(min = 62.dp).padding(start = 8.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f).clickable { actions.open(account.id) }.padding(vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically) {
            ServiceBadge(account.service, 39)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(account.service, color = c.foreground, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                val host = if (account.website.isNotEmpty()) android.net.Uri.parse(account.website).host.orEmpty() else ""
                val subtitle = listOf(account.user, host).filter { it.isNotBlank() }.joinToString("  ·  ").ifEmpty { "未填写账号" }
                Spacer(Modifier.height(2.dp)); Text(subtitle, color = c.muted, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        Box(Modifier.size(48.dp).clickable { actions.toggleFavorite(account.id) }.semantics {
            contentDescription = (if (account.favorite) "取消星标 " else "添加星标 ") + account.service
            selected = account.favorite
        }, contentAlignment = Alignment.Center) {
            val star = if (MojiTheme.referenceIcons) R.drawable.phosphor_star else R.drawable.koboyo_star
            VaultSymbol(star, if (account.favorite) c.accent else c.muted, Modifier.size(20.dp))
        }
    }
}
