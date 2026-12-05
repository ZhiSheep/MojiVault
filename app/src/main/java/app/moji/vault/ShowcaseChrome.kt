package app.moji.vault

import android.view.View
import android.widget.FrameLayout
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView

@Composable
internal fun ShowcaseChrome(activity: ShowcaseActivity, safeSource: View, state: ShowcaseState) {
    if(state.dialog!=null)return
    val labels=listOf("概览","日历","报告","钱包")
    val icons=listOf(R.drawable.phosphor_list,R.drawable.phosphor_calendar_blank,R.drawable.phosphor_chart_line_up,R.drawable.phosphor_credit_card)
    val indicator by animateFloatAsState(state.page.toFloat(),
        animationSpec=if(Motion.enabled())tween(230,easing=CubicBezierEasing(.2f,.72f,.2f,1f)) else snap(),label="sample navigation")
    Box(Modifier.fillMaxSize()) {
        Row(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().fillMaxWidth().padding(start=15.dp,end=15.dp,bottom=8.dp),
            horizontalArrangement=Arrangement.spacedBy(7.dp),verticalAlignment=Alignment.CenterVertically) {
            BoxWithConstraints(Modifier.weight(1f).height(62.dp).clip(RoundedCornerShape(50))) {
                AndroidView(factory={ context -> FrameLayout(context).apply {
                    importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO
                    Glass.showcaseDock(this,safeSource,android.graphics.Color.rgb(244,244,244),32)
                } },modifier=Modifier.matchParentSize())
                val slot=(maxWidth-8.dp)/labels.size
                Box(Modifier.offset(x=4.dp+slot*indicator,y=4.dp).width(slot).height(54.dp)
                    .clip(RoundedCornerShape(50)).background(Color(0xffd8dde3).copy(alpha=.78f)))
                Row(Modifier.fillMaxSize().padding(horizontal=4.dp),verticalAlignment=Alignment.CenterVertically) {
                    labels.forEachIndexed { index,label ->
                        val active=state.page==index
                        Column(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(50))
                            .clickable(role=Role.Tab){state.page=index}.semantics { selected=active;contentDescription=label },
                            horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center) {
                            val color=if(active)Color(0xff087feb) else Color(0xff1e2022)
                            Image(painterResource(icons[index]),null,Modifier.size(21.dp),colorFilter=ColorFilter.tint(color))
                            Text(label,Modifier.padding(top=2.dp),color=color,fontSize=10.sp,
                                fontWeight=if(active)FontWeight.SemiBold else FontWeight.Normal)
                        }
                    }
                }
            }
            Box(Modifier.size(62.dp).clip(RoundedCornerShape(50)).clickable(role=Role.Button){state.dialog=ShowcaseDialog.Search}
                .semantics { contentDescription="搜索订阅" },contentAlignment=Alignment.Center) {
                AndroidView(factory={ context -> FrameLayout(context).apply {
                    importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO
                    Glass.showcaseDock(this,safeSource,android.graphics.Color.rgb(244,244,244),32)
                } },modifier=Modifier.matchParentSize())
                Image(painterResource(R.drawable.phosphor_magnifying_glass),null,Modifier.size(24.dp),colorFilter=ColorFilter.tint(Color(0xff1b1d1f)))
            }
        }
    }
}
