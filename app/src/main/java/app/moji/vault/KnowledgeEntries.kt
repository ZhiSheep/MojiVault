package app.moji.vault

import android.app.Activity
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.Image
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView

/** UI-only snapshot; storage, actions and visibility-aware favicon loading remain in the activity. */
internal data class KnowledgeEntry(
    val title: String, val preview: String, val metadata: String,
    val web: Boolean, val url: String
)

internal interface KnowledgeEntriesActions {
    fun open(index: Int)
    fun options(index: Int, anchor: View)
    fun iconAttached(target: ImageView, fallback: View, url: String)
    fun iconDetached(target: ImageView)
}

internal object KnowledgeEntries {
    @JvmStatic fun attach(
        activity: Activity, parent: LinearLayout, rows: List<KnowledgeEntry>, actions: KnowledgeEntriesActions
    ) {
        val view = ComposeView(activity)
        view.setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
        view.setContent {
            MojiTheme(Ui.style(activity), Ui.theme(activity)) {
                Entries(activity, rows, actions)
            }
        }
        parent.addView(view, LinearLayout.LayoutParams(-1, -2))
    }

    @JvmStatic fun attachDetail(
        activity: Activity, parent: LinearLayout, title: String, info: String, tags: String,
        web: Boolean, url: String, body: String, open: Runnable
    ) {
        val view = ComposeView(activity)
        view.setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
        view.setContent {
            MojiTheme(Ui.style(activity), Ui.theme(activity)) {
                Detail(title,info,tags,web,url,body,open)
            }
        }
        parent.addView(view, LinearLayout.LayoutParams(-1, -2))
    }

    @Composable private fun Detail(title: String, info: String, tags: String, web: Boolean,
                                   url: String, body: String, open: Runnable) {
        val colors = MojiTheme.colors
        Column(Modifier.fillMaxWidth().padding(top = 15.dp)) {
            Text(title, color = colors.foreground, fontSize = 29.sp, fontWeight = FontWeight.Bold)
            Text(info, Modifier.padding(top = 10.dp), color = colors.muted, fontSize = 14.sp)
            if (tags.isNotBlank()) Text("# $tags", Modifier.padding(top = 8.dp), color = colors.muted, fontSize = 14.sp)
            if (web) {
                Column(Modifier.fillMaxWidth().padding(top = 23.dp)
                    .background(colors.surface, RoundedCornerShape(MojiTheme.corner(23)))
                    .padding(horizontal = 17.dp, vertical = 16.dp)) {
                    Text("网页链接", color = colors.muted, fontSize = 14.sp)
                    SelectionContainer {
                        Text(url, Modifier.padding(top = 7.dp), color = colors.foreground, fontSize = 14.sp)
                    }
                    Button(onClick = { open.run() }, modifier = Modifier.fillMaxWidth().padding(top = 14.dp).heightIn(min = 48.dp),
                        shape = RoundedCornerShape(MojiTheme.corner(15)),
                        colors = ButtonDefaults.buttonColors(containerColor = colors.action, contentColor = colors.onAction)) {
                        Text("打开网页", fontSize = 15.sp, fontWeight = FontWeight.Medium)
                    }
                }
            }
            if (body.isNotBlank()) {
                SelectionContainer { Text(body, Modifier.padding(top = 25.dp), color = colors.foreground, fontSize = 16.sp, lineHeight = 24.sp) }
            } else if (!web) Text("暂无正文", Modifier.padding(top = 25.dp), color = colors.muted, fontSize = 14.sp)
        }
    }

    @Composable private fun Entries(activity: Activity, rows: List<KnowledgeEntry>, actions: KnowledgeEntriesActions) {
        val colors = MojiTheme.colors
        val radius = MojiTheme.corner(if (Ui.apple(activity)) 14 else 20)
        val iconTracker = rememberComposeSiteIconTracker(activity)
        if (MojiTheme.designed) {
            Column {
                rows.forEachIndexed { index, entry ->
                    key(index) {
                        if (MojiTheme.coral) {
                            Column(Modifier.fillMaxWidth().padding(bottom = 10.dp)
                                .clip(RoundedCornerShape(20.dp)).background(colors.surface)) {
                                EntryRow(activity, entry, index, actions, iconTracker)
                            }
                        } else EntryRow(activity, entry, index, actions, iconTracker)
                        if ((MojiTheme.ivory || MojiTheme.mist) && index < rows.lastIndex)
                            Spacer(Modifier.fillMaxWidth().height(1.dp).background(colors.line))
                    }
                }
            }
            return
        }
        Column {
            rows.forEachIndexed { index, entry ->
                val first = index == 0
                val last = index == rows.lastIndex
                val shape = RoundedCornerShape(
                    topStart = if (first) radius else 0.dp, topEnd = if (first) radius else 0.dp,
                    bottomStart = if (last) radius else 0.dp, bottomEnd = if (last) radius else 0.dp
                )
                key(index) {
                    Column(Modifier.fillMaxWidth().clip(shape).background(colors.surface)) {
                        if (!first) Spacer(Modifier.fillMaxWidth().padding(start = 48.dp, end = 16.dp)
                            .height(1.dp).background(colors.line))
                        EntryRow(activity, entry, index, actions, iconTracker)
                    }
                }
            }
        }
    }

    @Composable private fun EntryRow(activity: Activity, entry: KnowledgeEntry, index: Int, actions: KnowledgeEntriesActions,
                                     iconTracker: ComposeSiteIconTracker) {
        val colors = MojiTheme.colors
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f).heightIn(min = 64.dp).clickable { actions.open(index) }
                .semantics { contentDescription = "${entry.title}，${if (entry.web) "网页，点击打开" else "笔记，点击查看"}，${entry.preview}" }
                .padding(if(MojiTheme.mist) PaddingValues(vertical=12.dp) else PaddingValues(start=14.dp,top=8.dp,bottom=8.dp,end=2.dp)),
                verticalAlignment = Alignment.CenterVertically) {
                if (entry.web) {
                    ComposeSiteIcon(activity, entry.url, iconTracker)
                } else {
                    Box(Modifier.size(width = 26.dp, height = 28.dp), contentAlignment = Alignment.Center) {
                        androidx.compose.foundation.Image(
                            painter = androidx.compose.ui.res.painterResource(if (Ui.referenceIcons(activity)) R.drawable.phosphor_book_open_text else R.drawable.koboyo_book_open),
                            contentDescription = null, modifier = Modifier.size(17.dp),
                            colorFilter = androidx.compose.ui.graphics.ColorFilter.tint(colors.muted),
                        )
                    }
                }
                Column(Modifier.weight(1f).padding(start = 7.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(entry.title, color = colors.foreground, fontSize = 16.sp, fontWeight = FontWeight.SemiBold,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(entry.preview, color = colors.muted, fontSize = 13.sp,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(entry.metadata, color = colors.muted, fontSize = 12.sp,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            val anchor=remember { arrayOfNulls<View>(1) }
            androidx.compose.foundation.layout.Box {
                androidx.compose.foundation.layout.Box(Modifier.size(48.dp).clickable{anchor[0]?.let { actions.options(index,it) }}
                    .semantics { contentDescription="更多操作：${entry.title}" },contentAlignment=Alignment.Center){
                    // Nonvisual same-window anchor; the button itself is Compose.
                    AndroidView(factory={ context -> View(context).apply {
                        importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO
                        anchor[0]=this
                    } },modifier=Modifier.matchParentSize(),onRelease={anchor[0]=null})
                    Image(painterResource(if(Ui.referenceIcons(activity))R.drawable.phosphor_dots_three else R.drawable.lucide_ellipsis),null,
                        Modifier.size(20.dp),colorFilter=ColorFilter.tint(colors.muted))
                }
            }
        }
    }
}
