package app.moji.vault

import android.app.Activity
import android.view.View
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import java.util.function.Consumer

internal data class ConfigEventRow(val title: String, val subtitle: String, val action: Runnable?)
internal data class ConfigLine(val title: String, val from: String, val to: String)
internal class ConfigBusy { internal val state = mutableStateOf(false); fun set(value: Boolean) { state.value=value } }

/** Compose views for configuration; rule parsing, persistence and permission checks stay in the activity. */
internal object ConfigCompose {
    private fun view(activity: Activity, content: @Composable () -> Unit): ComposeView = ComposeView(activity).apply {
        setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindowOrReleasedFromPool)
        setContent { val appearance=rememberMojiAppearance(); MojiTheme(appearance.style,appearance.theme,content) }
    }

    @JvmStatic fun home(activity: Activity,bound: Boolean,enabled: Boolean,name: String,status: String,
                        select: Runnable,check: Runnable,pause: Runnable,change: Runnable,unbind: Runnable,
                        guide: Runnable,importConfig: Runnable,export: Runnable,events: List<ConfigEventRow>): ComposeView = view(activity) {
        Screen("配置中心") {
            Muted("让外部 AI 按同一份规范修改通知记录和广告移除设置。",4)
            Card(15) {
                Muted(if(bound) { if(enabled) "●  正在监听" else "○  已暂停" } else "●  未绑定",0)
                Text(if(bound) name else "绑定配置源",Modifier.padding(top=9.dp),fontSize=23.sp,fontWeight=FontWeight.Bold,color=MojiTheme.colors.foreground)
                Muted(status,7)
                Row(Modifier.padding(top=12.dp),horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                    Action(if(!bound) "选择 JSON 文件" else if(enabled) "立即检查" else "恢复监听",true,if(bound)check else select)
                    if(bound) {
                        val safeSource=LocalView.current
                        var anchor by remember { mutableStateOf<View?>(null) }
                        androidx.compose.foundation.layout.Box {
                            AndroidView(factory={context->View(context).apply {
                                importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO
                                anchor=this
                            }},modifier=Modifier.matchParentSize())
                            Action("管理 ▾",false,Runnable {
                                anchor?.let { view ->
                                    val menu=GlassMenu(activity,view,safeSource).title("管理配置")
                                    if(enabled)menu.item("settings","暂停监听",pause)
                                    menu.item("pen-tool","更换绑定文件",change)
                                        .item("back","解除绑定",unbind).show()
                                }
                            })
                        }
                    }
                }
            }
            Section("配置文件","JSON · v1")
            Group {
                Entry("给 AI 的规范","复制编写说明或下载 JSON Schema",guide)
                Divider()
                Entry("导入配置","打开文件或粘贴 JSON，预览后应用",importConfig)
                Divider()
                Entry("导出当前设置","保存可编辑的 JSON 文件",export)
            }
            Section("应用记录",if(events.isEmpty()) "" else "最近 ${events.size} 次")
            Group {
                if(events.isEmpty()) Muted("绑定配置源或导入文件后，变更记录会出现在这里。",8)
                events.forEachIndexed { i,e -> if(i>0)Divider();Entry(e.title,e.subtitle,e.action) }
            }
        }
    }

    @JvmStatic fun event(activity: Activity,title: String,date: String,lines: List<ConfigLine>,more: String): ComposeView = view(activity) {
        Screen("应用记录") { Heading(title,24);Muted(date,4);if(lines.isNotEmpty())Card(13){lines.forEachIndexed { i,d -> if(i>0)Divider();Diff(d) }};if(more.isNotEmpty())Muted(more,8) }
    }

    @JvmStatic fun imports(activity: Activity,open: Runnable,edit: Runnable): ComposeView = view(activity) {
        Screen("导入配置") { Group { Entry("打开 JSON 文件","从系统文件选择器读取单次配置",open);Divider();Entry("粘贴或编写规则","使用 AI 生成的内容或手动输入",edit) } }
    }

    @JvmStatic fun editor(activity: Activity,initial: String,limit: Int,changed: Consumer<String>,submit: Runnable): ComposeView = view(activity) {
        var text by remember { mutableStateOf(initial) }
        val c=MojiTheme.colors
        Screen("编写规则") {
            BasicTextField(value=text,onValueChange={ if(it.length<=limit){text=it;changed.accept(it)} },
                modifier=Modifier.fillMaxWidth().heightIn(min=210.dp).background(c.raised,RoundedCornerShape(MojiTheme.corner(12))).padding(14.dp),
                textStyle=TextStyle(color=c.foreground,fontSize=16.sp,fontFamily=FontFamily.Monospace),cursorBrush=SolidColor(c.accent),
                decorationBox={inner->androidx.compose.foundation.layout.Box {if(text.isEmpty())Text("粘贴 JSON 配置",color=c.muted,fontSize=16.sp);inner()}})
            Action("检查并预览",true,submit,Modifier.fillMaxWidth().padding(top=8.dp))
        }
    }

    @JvmStatic fun review(activity: Activity,title: String,source: String,lines: List<ConfigLine>,hint: String,
                          button: String,busy: ConfigBusy,apply: Runnable): ComposeView = view(activity) {
        var count by remember { mutableStateOf(24) }
        Screen("规则预览") {
            Heading(title,25);Muted(source,4)
            if(lines.isNotEmpty()) Card(12) {
                lines.take(count).forEachIndexed { i,d -> if(i>0)Divider();Diff(d) }
                if(count<lines.size)Action("再显示 ${minOf(24,lines.size-count)} 项",false,Runnable{count+=24},Modifier.padding(top=5.dp))
            }
            if(hint.isNotEmpty())Muted(hint,18)
            Action(button,true,apply,Modifier.fillMaxWidth().padding(top=20.dp),enabled=!busy.state.value)
        }
    }

    @JvmStatic fun guide(activity: Activity,intro: String,sample: String,copy: Runnable,schema: Runnable): ComposeView = view(activity) {
        Screen("给 AI 的规范") {
            Heading("通知规则 · v1",25);Muted(intro,7);Section("JSON 示例","")
            Card(8) { SelectionContainer { Text(sample,color=MojiTheme.colors.foreground,fontSize=14.sp,fontFamily=FontFamily.Monospace) } }
            Row(Modifier.padding(top=13.dp),horizontalArrangement=Arrangement.spacedBy(8.dp)) { Action("复制说明和示例",true,copy);Action("保存 Schema",false,schema) }
        }
    }
}

@Composable private fun Screen(title: String,content: @Composable () -> Unit) {
    val c=MojiTheme.colors
    Column(Modifier.fillMaxSize().background(c.background)) {
        if(MojiTheme.style==3) Row(Modifier.fillMaxWidth().heightIn(min=56.dp).padding(horizontal=18.dp),verticalAlignment=Alignment.CenterVertically) {
            WorkspaceHeadingMark();Text(title,Modifier.semantics{heading()},color=MojiTheme.titleColor,fontSize=21.sp,fontWeight=MojiTheme.titleWeight)
        } else Text(title,Modifier.fillMaxWidth().heightIn(min=56.dp).padding(start=18.dp,end=18.dp,top=15.dp).semantics{heading()},color=c.foreground,fontSize=21.sp,fontWeight=FontWeight.Bold)
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start=18.dp,end=18.dp,top=14.dp,bottom=30.dp)) { content() }
    }
}
@Composable private fun Heading(s: String,size: Int){Text(s,Modifier.semantics{heading()},color=MojiTheme.colors.foreground,fontSize=size.sp,fontWeight=FontWeight.Bold)}
@Composable private fun Muted(s: String,top: Int){Text(s,Modifier.padding(top=top.dp),color=MojiTheme.colors.muted,fontSize=14.sp,lineHeight=20.sp)}
@Composable private fun Section(s: String,detail: String){
    if(MojiTheme.style==3) Row(Modifier.fillMaxWidth().padding(top=20.dp,bottom=8.dp),verticalAlignment=Alignment.CenterVertically){
        WorkspaceHeadingMark();Text(s,Modifier.weight(1f).semantics{heading()},color=MojiTheme.titleColor,fontSize=17.sp,fontWeight=MojiTheme.sectionWeight);Text(detail,color=MojiTheme.colors.muted,fontSize=12.sp)
    } else Row(Modifier.fillMaxWidth().padding(top=20.dp,bottom=8.dp),horizontalArrangement=Arrangement.SpaceBetween){Text(s,Modifier.semantics{heading()},color=MojiTheme.colors.foreground,fontSize=17.sp,fontWeight=FontWeight.SemiBold);Text(detail,color=MojiTheme.colors.muted,fontSize=12.sp)}
}
@Composable private fun Card(top: Int,content: @Composable () -> Unit){Column(Modifier.fillMaxWidth().padding(top=top.dp).background(MojiTheme.colors.surface,RoundedCornerShape(MojiTheme.corner(23))).padding(17.dp),content={content()})}
@Composable private fun Group(content: @Composable () -> Unit){Column(Modifier.fillMaxWidth().background(MojiTheme.colors.surface,RoundedCornerShape(MojiTheme.corner(23))).padding(horizontal=12.dp,vertical=3.dp),content={content()})}
@Composable private fun Divider(){Spacer(Modifier.fillMaxWidth().height(1.dp).background(MojiTheme.colors.line))}
@Composable private fun Entry(title: String,subtitle: String,action: Runnable?){
    val click=if(action!=null)Modifier.clickable{action.run()} else Modifier
    Column(click.fillMaxWidth().heightIn(min=58.dp).padding(vertical=9.dp,horizontal=3.dp)){
        Text(title,color=MojiTheme.colors.foreground,fontSize=15.sp,fontWeight=FontWeight.SemiBold)
        if(subtitle.isNotEmpty())Muted(subtitle,3)
    }
}
@Composable private fun Diff(line: ConfigLine){Column(Modifier.fillMaxWidth().padding(vertical=8.dp)){Text(line.title,color=MojiTheme.colors.foreground,fontSize=15.sp,fontWeight=FontWeight.SemiBold);Text(line.from+"   →   "+line.to,Modifier.padding(top=3.dp),color=MojiTheme.colors.accent,fontSize=13.sp)}}
@Composable private fun Action(label: String,primary: Boolean,action: Runnable,modifier: Modifier=Modifier,enabled: Boolean=true){val c=MojiTheme.colors;Button(onClick={action.run()},modifier=modifier.heightIn(min=48.dp),enabled=enabled,shape=RoundedCornerShape(MojiTheme.corner(15)),colors=ButtonDefaults.buttonColors(containerColor=if(primary)c.action else c.raised,contentColor=if(primary)c.onAction else c.foreground)){Text(label,fontSize=15.sp,fontWeight=FontWeight.Medium)}}
