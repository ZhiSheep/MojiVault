package app.moji.vault

import android.app.Activity
import android.view.View
import android.widget.FrameLayout
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import java.util.function.Consumer

/** Shared edge-aligned navigation; protected windows never sample their content. */
internal object AppleNavigation {
    @JvmStatic fun create(activity: Activity, selected: String, onSelect: Consumer<String>): View = ComposeView(activity).apply {
        isSaveEnabled = false
        setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
        setContent { MojiTheme(Ui.style(activity), Ui.theme(activity)) { Bar(null, selected) { onSelect.accept(it) } } }
    }

    @Composable fun Bar(safeSource: View?, selected: String, onSelect: (String) -> Unit) {
        val c = MojiTheme.colors
        Box(Modifier.fillMaxWidth().height(64.dp).background(c.surface)) {
            if (safeSource != null) AndroidView(factory = { context ->
                FrameLayout(context).apply {
                    importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                    Glass.dock(this, safeSource, Ui.surface(context), 0)
                }
            }, modifier = Modifier.matchParentSize())
            Spacer(Modifier.fillMaxWidth().height(.5.dp).align(Alignment.TopCenter).background(c.line))
            Row(Modifier.fillMaxSize().selectableGroup(), verticalAlignment = Alignment.CenterVertically) {
                listOf(Triple("home", R.drawable.phosphor_house, "首页"),
                    Triple("vault", R.drawable.phosphor_key, "密码库"),
                    Triple("settings", R.drawable.phosphor_sliders_horizontal, "设置")).forEach { (key, icon, label) ->
                    val active = key == selected
                    Column(Modifier.weight(1f).fillMaxHeight().selectable(selected = active, role = Role.Tab) {
                        if (!active) onSelect(key)
                    }, verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                        Image(painterResource(icon), null, Modifier.size(22.dp), colorFilter = ColorFilter.tint(if (active) c.accent else c.muted))
                        Text(label, color = if (active) c.accent else c.muted, fontSize = 11.sp,
                            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal)
                    }
                }
            }
        }
    }
}
