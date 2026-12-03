package app.moji.vault

import android.view.View
import android.widget.LinearLayout
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.function.IntConsumer

/** Result rows contain no password values; all searching remains in VaultActivity. */
internal data class VaultHistoryRow(val service: String, val user: String, val metadata: String, val badge: String)
internal object VaultHistoryCompose {
    @JvmStatic fun attach(activity: VaultActivity, parent: LinearLayout, rows: List<VaultHistoryRow>,
                          more: Boolean, select: IntConsumer, loadMore: Runnable) {
        val view = ComposeView(activity).apply {
            isSaveEnabled = false
            importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
            setContent {
                val appearance = rememberMojiAppearance()
                MojiTheme(appearance.style, appearance.theme) { HistoryRows(rows, more, select, loadMore) }
            }
        }
        parent.addView(view, LinearLayout.LayoutParams(-1, -2))
    }
}

@Composable private fun HistoryRows(rows: List<VaultHistoryRow>, more: Boolean, select: IntConsumer, loadMore: Runnable) {
    val c = MojiTheme.colors
    Column(Modifier.fillMaxWidth()) {
        if (rows.isEmpty()) {
            Column(Modifier.fillMaxWidth().padding(top = 7.dp).background(c.surface, RoundedCornerShape(MojiTheme.corner(23))).padding(17.dp)) {
                Text("没有找到匹配的版本", color = c.foreground, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                Text("试试其他关键词或调整筛选条件。", Modifier.padding(top = 6.dp), color = c.muted, fontSize = 14.sp)
            }
        }
        rows.forEachIndexed { index, row ->
            Spacer(Modifier.fillMaxWidth().height(1.dp).background(c.line))
            Row(Modifier.fillMaxWidth().clickable { select.accept(index) }.padding(start = 2.dp, top = 12.dp, end = 4.dp, bottom = 12.dp)
                .semantics { contentDescription = "${row.service}，${row.user}，${row.metadata}，${row.badge}" }, verticalAlignment = Alignment.CenterVertically) {
                ServiceBadge(row.service, 35)
                Column(Modifier.weight(1f).padding(start = 10.dp)) {
                    Text(row.service, color = c.foreground, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    if (row.user.isNotEmpty()) Text(row.user, Modifier.padding(top = 3.dp), color = c.muted, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(row.metadata, Modifier.padding(top = 5.dp), color = c.muted, fontSize = 14.sp)
                }
                Text(row.badge, Modifier.padding(start = 5.dp).background(c.tint, RoundedCornerShape(MojiTheme.corner(16)))
                    .padding(horizontal = 9.dp, vertical = 4.dp), color = c.accent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }
        }
        if (more) Box(Modifier.fillMaxWidth().padding(top = 10.dp).heightIn(min = 48.dp)
            .background(c.raised, RoundedCornerShape(MojiTheme.corner(15))).clickable { loadMore.run() }, contentAlignment = Alignment.Center) {
            Text("加载更多", color = c.foreground, fontSize = 15.sp)
        }
    }
}
