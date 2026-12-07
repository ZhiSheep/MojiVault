package app.moji.vault

import android.view.View
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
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
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.function.IntConsumer

/** Compose screen chrome; navigation and search state remain controlled by the Activity. */
internal object NotificationHeaderCompose {
    @JvmStatic fun header(owner: NotificationsActivity,title:String,settings:Boolean):View = ComposeView(owner).apply {
        setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
        setContent {val a=rememberMojiAppearance();MojiTheme(a.style,a.theme){
            Row(Modifier.fillMaxWidth().heightIn(min=60.dp).padding(horizontal=18.dp,vertical=4.dp),verticalAlignment=Alignment.CenterVertically) {
                WorkspaceHeadingMark()
                NText(title,if(MojiTheme.designed) DesignTokens.PAGE_TITLE_SP else 21,true,color=MojiTheme.titleColor,modifier=Modifier.weight(1f).semantics { heading() })
                if(settings){
                    Row(Modifier.heightIn(min=48.dp).clip(RoundedCornerShape(MojiTheme.corner(24))).background(MojiTheme.colors.raised)
                        .semantics { contentDescription="通知设置，选择时间和应用" }.clickable { owner.notificationOpenSettings() }.padding(horizontal=14.dp),verticalAlignment=Alignment.CenterVertically) {
                        val icon=if(MojiTheme.referenceIcons)R.drawable.phosphor_sliders_horizontal else R.drawable.koboyo_sliders_horizontal
                        Image(painterResource(icon),null,Modifier.size(18.dp),colorFilter=ColorFilter.tint(MojiTheme.colors.foreground))
                        Spacer(Modifier.width(5.dp));NText("范围",14,true)
                    }
                }
            }
        }}
    }
    @JvmStatic fun controls(owner: NotificationsActivity,log:Boolean,query:String,range:String,hour:String):View=ComposeView(owner).apply {
        setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
        setContent {val a=rememberMojiAppearance();MojiTheme(a.style,a.theme){ Controls(owner,log,query,range,hour) }}
    }
}
@Composable private fun Controls(owner:NotificationsActivity,log:Boolean,initialQuery:String,range:String,hour:String) {
    var query by remember(initialQuery) { mutableStateOf(initialQuery) }
    val c=MojiTheme.colors
    Column(Modifier.fillMaxWidth().padding(top=3.dp)) {
        Segments(arrayOf("概览","记录"),if(log)1 else 0,IntConsumer { owner.notificationSelectTab(it) })
        if(log){
            TextField(value=query,onValueChange={query=it;owner.notificationSearchChanged(it)},singleLine=true,
                modifier=Modifier.fillMaxWidth().padding(top=14.dp),placeholder={Text("搜索通知标题或内容")},
                shape=RoundedCornerShape(MojiTheme.corner(24)),colors=TextFieldDefaults.colors(
                    focusedContainerColor=c.raised,unfocusedContainerColor=c.raised,focusedIndicatorColor=Color.Transparent,
                    unfocusedIndicatorColor=Color.Transparent,focusedTextColor=c.foreground,unfocusedTextColor=c.foreground))
            NText(range+"  ›",12,color=c.muted,modifier=Modifier.fillMaxWidth().heightIn(min=48.dp)
                .clickable { owner.notificationOpenSettings() }.wrapContentHeight().padding(horizontal=2.dp,vertical=7.dp),max=1)
            if(hour.isNotEmpty())NText(hour+"  ×",13,true,color=c.foreground,modifier=Modifier.padding(top=6.dp)
                .clip(RoundedCornerShape(MojiTheme.corner(28))).background(c.raised).clickable { owner.notificationClearHour() }.padding(horizontal=12.dp,vertical=10.dp))
        }
    }
}
