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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.DateFormat
import java.util.Date

internal interface VaultAccountActions {
    fun toggleFavorite()
    fun copyUser()
    fun copyPassword()
    fun openWebsite()
    fun updatePassword()
    fun timeline()
    fun searchHistory()
    fun remove()
}

/** Password visibility is transient, never saveable, and the enclosing activity owns FLAG_SECURE. */
internal object VaultAccountCompose {
    @JvmStatic fun attach(activity: VaultActivity, parent: LinearLayout, account: VaultStore.Account,
                          actions: VaultAccountActions) {
        val view = ComposeView(activity).apply {
            isSaveEnabled = false
            importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
            setContent {
                val appearance = rememberMojiAppearance()
                MojiTheme(appearance.style, appearance.theme) { AccountPage(account, actions) }
            }
        }
        parent.addView(view, LinearLayout.LayoutParams(-1, -2))
    }
}

@Composable private fun AccountPage(account: VaultStore.Account, actions: VaultAccountActions) {
    val c = MojiTheme.colors
    val version = account.versions.firstOrNull() ?: return
    var visible by remember(account.id, version.id) { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            ServiceBadge(account.service, 50)
            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                Text(account.service, color = c.foreground, fontSize = 25.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(account.user.ifEmpty { "未填写账号" }, Modifier.padding(top = 2.dp), color = c.muted, fontSize = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            Box(Modifier.size(48.dp).clip(RoundedCornerShape(MojiTheme.corner(24)))
                .background(if (account.favorite) c.tint else c.surface).clickable { actions.toggleFavorite() }
                .semantics { contentDescription = if (account.favorite) "取消星标" else "添加星标" }, contentAlignment = Alignment.Center) {
                AccountSymbol(if (MojiTheme.referenceIcons) R.drawable.phosphor_star else R.drawable.koboyo_star,
                    if (account.favorite) c.accent else c.muted)
            }
        }
        if (account.website.isNotEmpty()) Column(Modifier.fillMaxWidth().padding(top = 20.dp)
            .clip(RoundedCornerShape(MojiTheme.corner(20))).background(c.surface)
            .clickable { actions.openWebsite() }.padding(horizontal = 17.dp, vertical = 13.dp)) {
            Text("网址", color = c.muted, fontSize = 13.sp)
            Text(account.website, Modifier.padding(top = 4.dp), color = c.accent, fontSize = 15.sp,
                maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        Column(Modifier.fillMaxWidth().padding(top = if (account.website.isEmpty()) 20.dp else 10.dp)
            .background(c.surface, RoundedCornerShape(MojiTheme.corner(23))).padding(17.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("当前密码", Modifier.weight(1f), color = c.foreground, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                Text(version.source, Modifier.background(c.tint, RoundedCornerShape(MojiTheme.corner(16))).padding(horizontal = 9.dp, vertical = 4.dp), color = c.accent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }
            Row(Modifier.fillMaxWidth().padding(top = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(if (visible) version.password else "••••••••••", Modifier.weight(1f), color = c.foreground,
                    fontFamily = FontFamily.Monospace, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                Box(Modifier.size(48.dp).clickable { visible = !visible }
                    .semantics { contentDescription = if (visible) "隐藏密码" else "显示密码" }, contentAlignment = Alignment.Center) {
                    AccountSymbol(if (MojiTheme.referenceIcons) R.drawable.phosphor_eye else R.drawable.koboyo_eye, c.accent)
                }
            }
            Text(DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(version.at)),
                Modifier.padding(top = 7.dp), color = c.muted, fontSize = 14.sp)
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                CopyAccountAction("复制账号", account.user.isNotBlank(), Modifier.weight(1f)) { actions.copyUser() }
                CopyAccountAction("复制密码", true, Modifier.weight(1f)) { actions.copyPassword() }
            }
        }
        AccountButton("编辑账号", true, Modifier.padding(top = 13.dp)) { actions.updatePassword() }
        Text("历史记录", Modifier.padding(top = 23.dp), color = c.foreground, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
        Text("${account.versions.size} 个版本", Modifier.padding(top = 2.dp), color = c.muted, fontSize = 14.sp)
        Column(Modifier.fillMaxWidth().padding(top = 9.dp).background(c.surface, RoundedCornerShape(MojiTheme.corner(20)))) {
            AccountMenu("版本记录", "浏览时间线，查看每次变更") { actions.timeline() }
            Spacer(Modifier.fillMaxWidth().padding(start = 48.dp, end = 14.dp).height(1.dp).background(c.line))
            AccountMenu("查找此账号的历史", "可按密码片段查找") { actions.searchHistory() }
        }
        Box(Modifier.fillMaxWidth().padding(top = 14.dp).heightIn(min = 48.dp)
            .background(if (MojiTheme.style == 2) { if (MojiTheme.isDark) c.raised else androidx.compose.ui.graphics.Color.White } else androidx.compose.ui.graphics.Color.Transparent,
                RoundedCornerShape(MojiTheme.corner(15))).clickable { actions.remove() }, contentAlignment = Alignment.Center) {
            Text("移除账号", color = if (MojiTheme.style == 2) c.danger else c.muted, fontSize = 14.sp)
        }
    }
}

@Composable private fun CopyAccountAction(label: String, enabled: Boolean, modifier: Modifier, click: () -> Unit) {
    val c = MojiTheme.colors
    Row(modifier.heightIn(min = 48.dp).clip(RoundedCornerShape(MojiTheme.corner(12)))
        .background(c.raised).clickable(enabled = enabled, onClick = click).padding(horizontal = 10.dp),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
        val color = if (enabled) c.foreground else c.muted
        Image(painterResource(R.drawable.moji_copy), null, Modifier.size(17.dp), colorFilter = ColorFilter.tint(color))
        Spacer(Modifier.width(6.dp))
        Text(label, color = color, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1)
    }
}

@Composable private fun AccountSymbol(id: Int, color: Color) {
    Image(painterResource(id), contentDescription = null, colorFilter = ColorFilter.tint(color), modifier = Modifier.size(20.dp))
}

@Composable private fun AccountButton(text: String, primary: Boolean, modifier: Modifier = Modifier, click: () -> Unit) {
    val c = MojiTheme.colors
    Box(modifier.fillMaxWidth().heightIn(min = 48.dp).background(if (primary) c.action else c.raised, RoundedCornerShape(MojiTheme.corner(15)))
        .clickable { click() }, contentAlignment = Alignment.Center) {
        Text(text, color = if (primary) c.onAction else c.foreground, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable private fun AccountMenu(title: String, subtitle: String, click: () -> Unit) {
    val c = MojiTheme.colors
    Column(Modifier.fillMaxWidth().clickable { click() }.padding(horizontal = 17.dp, vertical = 12.dp)) {
        Text(title, color = c.foreground, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        Text(subtitle, Modifier.padding(top = 4.dp), color = c.muted, fontSize = 14.sp)
    }
}
