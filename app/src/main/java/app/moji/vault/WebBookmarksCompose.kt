package app.moji.vault

import android.app.Activity
import android.widget.LinearLayout
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.function.IntConsumer

/** Compose collection rows. Storage and conflict checking remain in the activity. */
internal object WebBookmarksCompose {
    @JvmStatic fun attach(activity: Activity, parent: LinearLayout, items: List<Bookmarks.Row>, more:Boolean,
                          open:IntConsumer, edit:IntConsumer, loadMore:Runnable) {
        val view=ComposeView(activity)
        view.setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
        view.setContent { MojiTheme(Ui.style(activity),Ui.theme(activity)) { Rows(activity,items,more,open,edit,loadMore) } }
        parent.addView(view,LinearLayout.LayoutParams(-1,-2))
    }
    @Composable private fun Rows(activity:Activity,items:List<Bookmarks.Row>,more:Boolean,open:IntConsumer,edit:IntConsumer,loadMore:Runnable) {
        val c=MojiTheme.colors
        Column(Modifier.fillMaxWidth()) {
            var previous:String?=null
            items.forEachIndexed { index,item ->
                if(previous!=item.folder){previous=item.folder;Text(item.folder,Modifier.padding(top=10.dp,bottom=5.dp).semantics{heading()},color=c.muted,fontSize=14.sp)}
                val first=index==0||items[index-1].folder!=item.folder
                val last=index==items.lastIndex||items[index+1].folder!=item.folder
                val radius=MojiTheme.corner(23)
                Row(Modifier.fillMaxWidth().background(c.surface,RoundedCornerShape(
                    topStart=if(first)radius else 0.dp,topEnd=if(first)radius else 0.dp,
                    bottomStart=if(last)radius else 0.dp,bottomEnd=if(last)radius else 0.dp)),verticalAlignment=Alignment.CenterVertically) {
                    Row(Modifier.weight(1f).heightIn(min=56.dp).clickable{open.accept(index)}.padding(start=13.dp,top=7.dp,bottom=7.dp),verticalAlignment=Alignment.CenterVertically) {
                        WebsiteBadge(item.url,21,Modifier.size(40.dp))
                        Column(Modifier.weight(1f).padding(start=9.dp)) {
                            Text(item.title,color=c.foreground,fontSize=16.sp,fontWeight=FontWeight.SemiBold,maxLines=1,overflow=TextOverflow.Ellipsis)
                            val metadata=WebAddress.origin(item.url)+(if(item.tags.isEmpty())"" else " · ${item.tags}")
                            Text(metadata,color=c.muted,fontSize=14.sp,maxLines=1,overflow=TextOverflow.Ellipsis)
                            if(item.note.isNotEmpty())Text(item.note,color=c.muted,fontSize=14.sp,maxLines=2,overflow=TextOverflow.Ellipsis)
                        }
                    }
                    Box(Modifier.size(48.dp).clickable{edit.accept(index)}.semantics{contentDescription="编辑 ${item.title}"},contentAlignment=Alignment.Center) {
                        androidx.compose.foundation.Image(androidx.compose.ui.res.painterResource(if(Ui.referenceIcons(activity))R.drawable.phosphor_pen_nib else R.drawable.koboyo_pencil),null,Modifier.size(19.dp),colorFilter=androidx.compose.ui.graphics.ColorFilter.tint(c.muted))
                    }
                }
            }
            if(more)Box(Modifier.fillMaxWidth().padding(top=8.dp).heightIn(min=48.dp).background(c.raised,RoundedCornerShape(MojiTheme.corner(15))).clickable{loadMore.run()},contentAlignment=Alignment.Center){Text("显示更多",color=c.foreground,fontSize=15.sp)}
        }
    }
    @JvmStatic fun attachTiles(activity:Activity,parent:LinearLayout,items:List<Bookmarks.Row>,open:IntConsumer,add:Runnable) {
        val view=ComposeView(activity)
        view.setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
        view.setContent { MojiTheme(Ui.style(activity),Ui.theme(activity)) { Tiles(items,open,add) } }
        parent.addView(view,LinearLayout.LayoutParams(-1,-2))
    }
    @Composable private fun Tiles(items:List<Bookmarks.Row>,open:IntConsumer,add:Runnable) {
        val c=MojiTheme.colors
        if(items.isEmpty()) {
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                AddTile(add,Modifier.width(76.dp))
                Text("把常看的网页放在这里。",Modifier.padding(start=12.dp),color=c.muted,fontSize=14.sp)
            }
            return
        }
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val columns=if(maxWidth>=650.dp)6 else if(maxWidth>=330.dp)4 else 3
            val total=items.size+(if(items.size<8)1 else 0)
            Column(verticalArrangement=Arrangement.spacedBy(11.dp)) {
                (0 until total step columns).forEach { start ->
                    Row(Modifier.fillMaxWidth()) {
                        repeat(columns) { column ->
                            val index=start+column
                            when {
                                index>=total -> Spacer(Modifier.weight(1f))
                                index==items.size -> AddTile(add,Modifier.weight(1f))
                                else -> {
                                    val item=items[index]
                                    Column(Modifier.weight(1f).clickable { open.accept(index) }.padding(horizontal=3.dp,vertical=2.dp)
                                        .semantics {contentDescription="${item.title}，${WebAddress.origin(item.url)}"},horizontalAlignment=Alignment.CenterHorizontally) {
                                        WebsiteBadge(item.url,27,Modifier.size(51.dp))
                                        Text(item.title,Modifier.padding(top=6.dp),color=c.foreground,fontSize=13.sp,maxLines=1,overflow=TextOverflow.Ellipsis)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    @Composable private fun AddTile(add:Runnable,modifier:Modifier=Modifier) {
        val c=MojiTheme.colors
        Column(modifier.clickable {add.run()}.semantics {contentDescription="添加常用网页"}.padding(horizontal=5.dp,vertical=2.dp),horizontalAlignment=Alignment.CenterHorizontally) {
            Box(Modifier.size(51.dp).background(c.surface,RoundedCornerShape(MojiTheme.corner(16))),contentAlignment=Alignment.Center) {
                androidx.compose.foundation.Image(androidx.compose.ui.res.painterResource(if(MojiTheme.referenceIcons)R.drawable.phosphor_bookmark_simple else R.drawable.koboyo_bookmark),null,Modifier.size(23.dp),colorFilter=androidx.compose.ui.graphics.ColorFilter.tint(c.accent))
            }
            Text("添加收藏",Modifier.padding(top=6.dp),color=c.foreground,fontSize=13.sp)
        }
    }

}
