package app.moji.vault

import android.view.View
import android.widget.LinearLayout
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

internal interface VaultFiltersActions { fun apply(version: Int, source: Int, time: Int); fun clear() }
internal object VaultFiltersCompose {
    @JvmStatic fun attach(activity: VaultActivity, parent: LinearLayout, version: Int, source: Int, time: Int, actions: VaultFiltersActions) {
        val view = ComposeView(activity).apply {
            isSaveEnabled = false
            importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
            setContent {
                val appearance = rememberMojiAppearance()
                MojiTheme(appearance.style, appearance.theme) { FilterPage(version, source, time, actions) }
            }
        }
        parent.addView(view, LinearLayout.LayoutParams(-1, -2))
    }
}

@Composable private fun FilterPage(version: Int, source: Int, time: Int, actions: VaultFiltersActions) {
    var v by remember { mutableIntStateOf(version) }; var s by remember { mutableIntStateOf(source) }; var t by remember { mutableIntStateOf(time) }
    val c = MojiTheme.colors
    Column(Modifier.fillMaxWidth()) {
        FilterGroup("版本", listOf("全部版本", "仅历史版本", "仅当前版本"), v) { v = it }
        FilterGroup("来源", listOf("全部来源", "截图导入", "手动录入或更新"), s) { s = it }
        FilterGroup("保存时间", listOf("全部时间", "最近 7 天", "最近 30 天", "最近 90 天"), t) { t = it }
        Box(Modifier.fillMaxWidth().padding(top = 16.dp).heightIn(min = 48.dp)
            .background(c.action, RoundedCornerShape(MojiTheme.corner(15))).clickable { actions.apply(v, s, t) }, contentAlignment = Alignment.Center) {
            Text("应用筛选", color = c.onAction, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        }
        Box(Modifier.fillMaxWidth().padding(top = 4.dp).heightIn(min = 48.dp).clickable { actions.clear() }, contentAlignment = Alignment.Center) {
            Text("清除筛选", color = c.accent, fontSize = 14.sp)
        }
    }
}

@Composable private fun FilterGroup(title: String, labels: List<String>, selected: Int, select: (Int) -> Unit) {
    val c = MojiTheme.colors
    Text(title, Modifier.padding(top = 13.dp), color = c.foreground, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
    Column(Modifier.fillMaxWidth().padding(top = 8.dp).background(c.surface, RoundedCornerShape(MojiTheme.corner(20))).selectableGroup()) {
        labels.forEachIndexed { index, label ->
            if (index > 0) Spacer(Modifier.fillMaxWidth().padding(horizontal = 12.dp).height(1.dp).background(c.line))
            Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).selectable(selected = index == selected, role = Role.RadioButton) { select(index) }
                .padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(label, Modifier.weight(1f), color = c.foreground, fontSize = 15.sp)
                if (index == selected) Text("✓", color = c.accent, fontSize = 18.sp)
            }
        }
    }
}
