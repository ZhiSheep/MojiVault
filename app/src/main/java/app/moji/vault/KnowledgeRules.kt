package app.moji.vault

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONArray

internal object KnowledgeRules {
    @Composable fun locations(cloud:Boolean,onSwitch:()->Unit){
        val c=MojiTheme.colors
        val chosen=if(cloud)1 else 0
        MotionSegments(listOf("本机","云端"),chosen,c.raised,c.surface,c.foreground,c.muted,
            MojiTheme.corner(16),MojiTheme.corner(12),androidx.compose.ui.semantics.Role.Tab,42.dp){
            if(it!=chosen)onSwitch()
        }
    }
    @JvmStatic fun locationsView(owner:KnowledgeActivity)=ComposeView(owner).apply{
        setContent{MojiTheme(Ui.style(owner),Ui.theme(owner)){locations(false,owner::openCloud)}}
    }
    @JvmStatic fun view(owner:KnowledgeActivity)=ComposeView(owner).apply {
        val prefs=owner.getSharedPreferences("knowledge-shortcuts",0)
        setContent {
            MojiTheme(Ui.style(owner),Ui.theme(owner)){
                val c=MojiTheme.colors
                var rules by remember{mutableStateOf(prefs.getStringSet("rules",emptySet()).orEmpty().sorted())}
                Row(Modifier.horizontalScroll(rememberScrollState()),verticalAlignment=Alignment.CenterVertically){
                    TextButton(onClick=owner::storeRule){Text("＋ 保存筛选",color=c.accent,fontSize=13.sp)}
                    rules.forEach{raw->
                        val rule=remember(raw){JSONArray(raw)}
                        val term=rule.getString(0)
                        val folder=rule.getString(1)
                        val type=rule.getInt(2)
                        val title=listOf(term.take(18),folder,listOf("","笔记","网页")[type]).filter{it.isNotBlank()}.joinToString(" · ")
                        Row(Modifier.padding(end=6.dp).background(c.surface,RoundedCornerShape(16.dp)),verticalAlignment=Alignment.CenterVertically){
                            Text(title,Modifier.clickable{owner.useRule(term,folder,type)}.padding(start=12.dp,top=10.dp,bottom=10.dp),color=c.foreground,fontSize=13.sp)
                            Text("×",Modifier.clickable{
                                rules=rules-raw
                                prefs.edit().putStringSet("rules",rules.toSet()).apply()
                            }.padding(horizontal=12.dp,vertical=10.dp),color=c.muted,fontSize=15.sp)
                        }
                    }
                }
            }
        }
    }
}
