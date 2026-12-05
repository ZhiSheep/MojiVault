package app.moji.vault

import android.view.View
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import java.util.Locale

internal data class SourceRow(val pkg: String, val label: String, val mode: String, val ad: Boolean)

/** Declarative source chooser; package discovery remains on the Activity IO worker. */
internal class NotificationSourcesCompose(private val owner: NotificationsActivity, initialFilter: String,
    authorized: Boolean, connected: Boolean, ads: Boolean) {
    private var access by mutableStateOf(authorized)
    private var linked by mutableStateOf(connected)
    private var retrying by mutableStateOf(false)
    private var rows by mutableStateOf<List<SourceRow>?>(null)
    private var enabled by mutableIntStateOf(0)
    private var failure by mutableStateOf(false)
    private var query by mutableStateOf(initialFilter)
    private var adEnabled by mutableStateOf(ads)
    val view = ComposeView(owner).apply {
        setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
        setContent { val a = rememberMojiAppearance(); MojiTheme(a.style, a.theme) {
            SourcesContent(owner, access, linked, retrying, adEnabled, query, rows, enabled, failure,
                { query = it; owner.notificationSourceFilter(it) },
                { adEnabled = it; owner.notificationSourceAds(it) })
        } }
    }
    fun loaded(value: List<SourceRow>, count: Int) { rows = value.toList(); enabled = count; failure = false }
    fun failed() { failure = true }
    fun connection(authorized: Boolean, connected: Boolean) { access = authorized; linked = connected }
    fun reconnecting(value: Boolean) { retrying = value }
}

@Composable private fun SourcesContent(owner: NotificationsActivity, authorized: Boolean, connected: Boolean, retrying: Boolean, ads: Boolean, query: String,
    rows: List<SourceRow>?, enabled: Int, failure: Boolean, onQuery: (String) -> Unit, onAds: (Boolean) -> Unit) {
    val c = MojiTheme.colors
    var term by remember { mutableStateOf(query) }
    LaunchedEffect(query) { delay(120); term = query }
    Column(Modifier.fillMaxWidth().padding(top = 12.dp)) {
        NCard {
            Column(Modifier.fillMaxWidth().heightIn(min = 62.dp).clickable {
                if (authorized && !connected) owner.notificationReconnect() else owner.notificationAccess()
            }, verticalArrangement = Arrangement.Center) {
                NText("通知访问",16,true); NText(when { !authorized -> "在 Android 中授权墨记读取通知 · 前往授权"; connected -> "已授权 · 服务已连接"; retrying -> "已授权 · 正在重新连接"; else -> "已授权 · 服务未连接，等待自动恢复" },12,color=c.muted)
            }
        }
        if (!authorized) {
            NText("如果系统提示受限，可在应用信息中允许受限设置。",12,color=c.muted,modifier=Modifier.padding(top=8.dp))
            NLink("打开应用信息") { owner.notificationAppInfo() }
        } else if (!connected && !retrying) {
            NLink("立即重试") { owner.notificationReconnect() }
            NLink("打开系统通知访问设置") { owner.notificationAccess() }
            if (NotificationAccess.xiaomi()) {
                NText("若仍断开，请在应用信息中检查自启动和省电策略。",12,color=c.muted,modifier=Modifier.padding(top=4.dp))
                NLink("打开应用信息") { owner.notificationAppInfo() }
            }
        }
        Spacer(Modifier.height(10.dp)); NCard {
            Row(Modifier.fillMaxWidth().heightIn(min = 62.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) { NText("广告推送消除",16,true); NText("仅移除所选来源明确标记的推广",12,color=c.muted) }
                Switch(checked = ads, onCheckedChange = onAds, modifier = Modifier.semantics { contentDescription = "广告推送消除" })
            }
            NDivider()
            Column(Modifier.fillMaxWidth().heightIn(min = 62.dp).clickable { owner.notificationOpenConfig() },verticalArrangement=Arrangement.Center) {
                NText("AI 与配置导入",16,true); NText("绑定规则文件，或导入和导出 JSON",12,color=c.muted)
            }
        }
        Row(Modifier.fillMaxWidth().padding(top=19.dp),verticalAlignment=Alignment.CenterVertically) {
            NText("应用来源",20,true,modifier=Modifier.weight(1f).semantics { heading() })
            if (rows != null) NText("$enabled / ${rows.size} 个已开启",12,color=c.muted)
        }
        TextField(value=query,onValueChange=onQuery,modifier=Modifier.fillMaxWidth().padding(top=9.dp),singleLine=true,
            placeholder={Text("搜索应用名称或包名")}, colors=TextFieldDefaults.colors(
                focusedContainerColor=c.raised,unfocusedContainerColor=c.raised,focusedIndicatorColor=Color.Transparent,
                unfocusedIndicatorColor=Color.Transparent,focusedTextColor=c.foreground,unfocusedTextColor=c.foreground),
            shape=androidx.compose.foundation.shape.RoundedCornerShape(MojiTheme.corner(25)))
        Spacer(Modifier.height(8.dp))
        when {
            failure -> NText("来源列表暂时无法读取，可使用规则文件导入。",12,color=c.muted)
            rows == null -> NText("正在读取来源…",12,color=c.muted)
            else -> {
                val q=term.trim().lowercase(Locale.ROOT)
                val matches=remember(rows, q) { rows.filter { it.pkg.lowercase(Locale.ROOT).contains(q) || it.label.lowercase(Locale.ROOT).contains(q) }.toMutableList() }
                val entered=term.trim()
                if (NotificationRules.isPackage(entered) && matches.none { it.pkg==entered } && entered != owner.packageName)
                    matches.add(SourceRow(entered,entered,NotificationRules.OFF,false))
                if (matches.isEmpty()) NText("未找到来源。可以输入完整安卓包名添加。",12,color=c.muted)
                else NCard {
                    matches.take(50).forEachIndexed { i, item ->
                        if (i>0) NDivider()
                        Row(Modifier.fillMaxWidth().heightIn(min=62.dp).clickable { owner.notificationEditSource(item.pkg) }.padding(vertical=9.dp),verticalAlignment=Alignment.CenterVertically) {
                            NAppIcon(item.pkg); Spacer(Modifier.width(12.dp)); Column(Modifier.weight(1f)) {
                                NText(item.label,16,true,max=1)
                                val hint=if (item.ad) "已选入推广筛选" else if (item.pkg==item.label) "使用包名配置" else item.pkg
                                NText(hint,12,color=c.muted,max=2)
                            }
                            NText(when(item.mode){NotificationRules.FULL->"含正文";NotificationRules.COUNT->"仅计数";else->"不记录"},12,color=c.accent,modifier=Modifier.padding(start=6.dp))
                        }
                    }
                }
                if(matches.size>50)NText("还有 ${matches.size-50} 个来源，输入应用名称可定位。",12,color=c.muted,modifier=Modifier.padding(top=8.dp))
            }
        }
    }
}

internal object NotificationAppSettingsCompose {
    @JvmStatic fun create(owner: NotificationsActivity, pkg: String, label: String, mode: String, ad: Boolean, adsEnabled: Boolean): View =
        ComposeView(owner).apply { setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
            setContent { val a=rememberMojiAppearance(); MojiTheme(a.style,a.theme) { AppSettingsContent(owner,pkg,label,mode,ad,adsEnabled) } } }
}
@Composable private fun AppSettingsContent(owner: NotificationsActivity,pkg:String,label:String,mode:String,ad:Boolean,adsEnabled:Boolean) {
    val c=MojiTheme.colors
    Column(Modifier.fillMaxWidth().padding(top=5.dp)) {
        Row(verticalAlignment=Alignment.CenterVertically) {
            NAppIcon(pkg); Spacer(Modifier.width(14.dp)); Column { NText(label,24,true); NText(pkg,12,color=c.muted) }
        }
        NText("记录方式",19,true,modifier=Modifier.padding(top=18.dp).semantics { heading() })
        Spacer(Modifier.height(8.dp)); NCard {
            val values=arrayOf(NotificationRules.FULL,NotificationRules.COUNT,NotificationRules.OFF)
            val titles=arrayOf("记录内容与数量","仅记录数量","不记录")
            val hints=arrayOf("保留标题和正文，可搜索和查看更新。","统计来源与收取时段。","停止记录这个应用的新通知。")
            values.forEachIndexed { i,value ->
                if(i>0)NDivider(); val selected=value==mode
                Row(Modifier.fillMaxWidth().heightIn(min=64.dp).selectable(selected=selected,role=Role.RadioButton) { if(!selected)owner.notificationSaveSource(pkg,value,ad) }.padding(horizontal=3.dp,vertical=10.dp),verticalAlignment=Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) { NText(titles[i],16,true); NText(hints[i],12,color=c.muted) }
                    NText(if(selected) "●" else "○",22,true,if(selected)c.accent else c.muted)
                }
            }
        }
        NText("推广筛选",19,true,modifier=Modifier.padding(top=18.dp).semantics { heading() }); Spacer(Modifier.height(8.dp))
        NCard {
            Row(Modifier.fillMaxWidth().heightIn(min=48.dp),verticalAlignment=Alignment.CenterVertically) {
                NText("移除该应用的明确推广",15,modifier=Modifier.weight(1f)); Switch(checked=ad,onCheckedChange={owner.notificationSaveSource(pkg,mode,it)})
            }
            NText(if(adsEnabled) "会话、支付、安全提醒和高优先级通知会保留。" else "需在记录范围中开启「广告推送消除」后才会移除。",12,color=c.muted)
        }
        NText("这些设置会用于之后收到的通知。既有记录可以单独清除。",12,color=c.muted,modifier=Modifier.padding(top=15.dp))
        NLink("清除该来源的历史") { owner.notificationClearSource(pkg,label) }
    }
}
