package app.moji.vault

import android.app.Activity
import android.view.View
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.function.IntConsumer

/** Compose content inside the existing anchored, secure-window-aware menu overlay. */
internal object GlassMenuCompose {
    @JvmStatic fun create(activity: Activity, heading: String, icons: Array<String>, labels: Array<String>,
                          foreground: Int, muted: Int, maxHeightPx: Int, wrapLabels: Boolean, selected: IntConsumer): View =
        ComposeView(activity).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
            setContent {
                MojiTheme(Ui.style(activity), Ui.theme(activity)) {
                    val maxHeight = with(LocalDensity.current) { maxHeightPx.toDp() }
                    MenuContent(heading, icons, labels, Color(foreground), Color(muted), maxHeight, wrapLabels, selected)
                }
            }
        }
}

@Composable private fun MenuContent(title: String, icons: Array<String>, labels: Array<String>, foreground: Color,
                                    muted: Color, maxHeight: androidx.compose.ui.unit.Dp, wrapLabels: Boolean, selected: IntConsumer) {
    val apple=MojiTheme.style==2
    Column(Modifier.fillMaxWidth().heightIn(max=maxHeight).verticalScroll(rememberScrollState()).padding(6.dp)) {
        if(title.isNotEmpty()) Text(title,Modifier.padding(start=12.dp,top=8.dp,end=12.dp,bottom=6.dp)
            .semantics { heading() },color=muted,fontSize=12.sp,fontWeight=FontWeight.SemiBold)
        labels.forEachIndexed { index,label ->
            if(apple&&index>0) Spacer(Modifier.fillMaxWidth().padding(horizontal=12.dp).height(1.dp)
                .background(MojiTheme.colors.line))
            Row(Modifier.fillMaxWidth().heightIn(min=48.dp).clip(RoundedCornerShape(MojiTheme.corner(16)))
                .clickable { selected.accept(index) }.semantics { contentDescription=label }
                .padding(horizontal=11.dp,vertical=7.dp),verticalAlignment=Alignment.CenterVertically) {
                Image(painterResource(menuIcon(icons.getOrElse(index){""},apple || MojiTheme.designed)),contentDescription=null,
                    colorFilter=ColorFilter.tint(foreground),modifier=Modifier.size(width=28.dp,height=30.dp).padding(4.dp))
                Text(label,Modifier.weight(1f).padding(start=9.dp),color=foreground,fontSize=15.sp,
                    fontWeight=if(apple)FontWeight.Normal else FontWeight.SemiBold,
                    maxLines=if(wrapLabels)Int.MAX_VALUE else 2,overflow=if(wrapLabels)TextOverflow.Clip else TextOverflow.Ellipsis)
            }
        }
    }
}
private fun menuIcon(name: String, apple: Boolean): Int = when(name) {
    "arrow" -> if(apple) R.drawable.phosphor_arrow_right else R.drawable.koboyo_arrow_right
    "back" -> if(apple) R.drawable.phosphor_arrow_left else R.drawable.koboyo_arrow_left
    "backup" -> if(apple) R.drawable.phosphor_cloud_arrow_up else R.drawable.koboyo_cloud_upload
    "book-open" -> if(apple) R.drawable.phosphor_book_open else R.drawable.koboyo_book_open
    "book-open-text" -> if(apple) R.drawable.phosphor_book_open_text else R.drawable.koboyo_book_open
    "check" -> if(apple) R.drawable.phosphor_check else R.drawable.koboyo_check
    "folder" -> R.drawable.moji_folder
    "clock", "time" -> if(apple) R.drawable.phosphor_clock else R.drawable.koboyo_clock
    "globe", "web" -> if(apple) R.drawable.phosphor_globe else R.drawable.lucide_globe
    "history" -> if(apple) R.drawable.phosphor_clock_counter_clockwise else R.drawable.lucide_history
    "key-round", "vault" -> if(apple) R.drawable.phosphor_key else R.drawable.koboyo_key_round
    "scan" -> if(apple) R.drawable.phosphor_scan else R.drawable.koboyo_scan_line
    "settings" -> if(apple) R.drawable.phosphor_sliders_horizontal else R.drawable.koboyo_sliders_horizontal
    "pen-tool" -> if(apple) R.drawable.phosphor_pen_nib else R.drawable.koboyo_pen_tool
    "menu" -> if(apple) R.drawable.phosphor_list else R.drawable.koboyo_menu
    "waypoints" -> if(apple) R.drawable.phosphor_share_network else R.drawable.koboyo_waypoints
    "grid" -> if(apple) R.drawable.phosphor_squares_four else R.drawable.lucide_layout_grid
    else -> if(apple) R.drawable.phosphor_question else R.drawable.lucide_circle_help
}
