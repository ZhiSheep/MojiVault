package app.moji.vault

import android.app.Activity
import android.view.View
import androidx.compose.foundation.background
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import java.util.function.Consumer

/** Compose controls are UI-only; the Activity owns persistence and back handling. */
internal class KnowledgeEditorCompose(
    private val activity: Activity, private val web: Boolean, initial: Array<String>,
    private val existing: Boolean, private val shared: Boolean,
    private val onSave: Runnable, private val onDelete: Runnable,
) {
    private val fields = mutableStateListOf(*initial)
    private var busyState by mutableStateOf(false)
    private var errorMessage by mutableStateOf("")
    private val urlFocus = FocusRequester()
    val view = ComposeView(activity).apply {
        setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
        setContent { MojiTheme(Ui.style(activity), Ui.theme(activity)) { Editor() } }
    }
    fun form(): Array<String> = fields.toTypedArray()
    fun setBusy(value: Boolean) { busyState = value }
    fun setMessage(value: String) { errorMessage = value }
    fun invalidUrl() { errorMessage = "请输入有效的网页地址"; try { urlFocus.requestFocus() } catch (_: IllegalStateException) {} }

    @Composable private fun Editor() {
        val c=MojiTheme.colors
        Column(Modifier.fillMaxWidth()) {
            Field(0, "标题", if(web) "网页标题" else "标题", 160, Modifier.fillMaxWidth().padding(top=6.dp).heightIn(min=54.dp), size=25, bold=true)
            if(web) {
                Box(Modifier.fillMaxWidth().padding(top=8.dp).background(c.surface,RoundedCornerShape(MojiTheme.corner(15))).padding(horizontal=16.dp)) {
                    Field(1,"网址","粘贴网页地址",8192,Modifier.fillMaxWidth().heightIn(min=50.dp).focusRequester(urlFocus), keyboard=KeyboardType.Uri)
                }
            }
            Field(2,if(web) "笔记" else "正文",if(web) "写下关于这个网页的想法…" else "开始记录…",if(web)14000 else 50000,
                Modifier.fillMaxWidth().padding(top=if(web)17.dp else 12.dp).heightIn(min=if(web)155.dp else 220.dp), multiline=true)
            Text("整理",Modifier.padding(top=17.dp),color=c.muted,fontSize=13.sp,fontWeight=FontWeight.SemiBold)
            Column(Modifier.fillMaxWidth().padding(top=8.dp).background(c.surface,RoundedCornerShape(MojiTheme.corner(18))).padding(horizontal=14.dp,vertical=2.dp)) {
                Meta("文件夹",3,if(web) "常用网页" else "未分类",80)
                Spacer(Modifier.fillMaxWidth().height(1.dp).background(c.line))
                Meta("标签",4,"用逗号分隔",240)
            }
            if(shared) Text("本机知识库未加密 · 不含在密码库备份中",Modifier.padding(top=12.dp),color=c.muted,fontSize=12.sp)
            if(errorMessage.isNotEmpty()) Text(errorMessage,Modifier.padding(top=10.dp).semantics { liveRegion=LiveRegionMode.Polite },color=c.muted,fontSize=14.sp)
            if(existing) Action("删除记录",false,Modifier.padding(top=20.dp),onDelete)
            Action("保存",true,Modifier.padding(top=if(existing)10.dp else 20.dp),onSave)
        }
    }
    @Composable private fun Field(index:Int,label:String,hint:String,max:Int,modifier:Modifier,size:Int=16,bold:Boolean=false,multiline:Boolean=false,keyboard:KeyboardType=KeyboardType.Text,align:TextAlign=TextAlign.Start) {
        val c=MojiTheme.colors
        BasicTextField(value=fields[index],onValueChange={ if(it.length<=max) { fields[index]=it; if(errorMessage.isNotEmpty())errorMessage="" } },
            modifier=modifier.semantics { contentDescription=label }, enabled=!busyState, singleLine=!multiline,
            textStyle=TextStyle(color=c.foreground,fontSize=size.sp,fontWeight=if(bold)FontWeight.Bold else FontWeight.Normal,textAlign=align,lineHeight=24.sp),
            cursorBrush=SolidColor(c.accent),keyboardOptions=KeyboardOptions(keyboardType=keyboard),
            decorationBox={ inner -> Box(Modifier.fillMaxWidth().padding(vertical=8.dp),contentAlignment=if(align==TextAlign.End)Alignment.CenterEnd else Alignment.TopStart) {
                if(fields[index].isEmpty()) Text(hint,color=c.muted,fontSize=size.sp,textAlign=align)
                inner()
            } })
    }
    @Composable private fun Meta(label:String,index:Int,hint:String,max:Int) {
        Row(Modifier.fillMaxWidth().heightIn(min=51.dp),verticalAlignment=Alignment.CenterVertically) {
            Text(label,Modifier.width(72.dp),color=MojiTheme.colors.foreground,fontSize=14.sp,fontWeight=FontWeight.SemiBold)
            Field(index,label,hint,max,Modifier.weight(1f),size=14,align=TextAlign.End)
        }
    }
    @Composable private fun Action(label:String,primary:Boolean,modifier:Modifier,action:Runnable) {
        val c=MojiTheme.colors
        val destructive=MojiTheme.style==2 && label=="删除记录"
        Box(modifier.fillMaxWidth().heightIn(min=48.dp).background(if(destructive) { if(MojiTheme.isDark)c.raised else androidx.compose.ui.graphics.Color.White } else if(primary)c.action else c.raised,RoundedCornerShape(MojiTheme.corner(15)))
            .clickable(enabled=!busyState){action.run()}.padding(horizontal=14.dp,vertical=13.dp),contentAlignment=Alignment.Center) {
            Text(label,color=if(destructive)c.danger else if(primary)c.onAction else c.foreground,fontSize=15.sp,fontWeight=FontWeight.SemiBold)
        }
    }
}

internal class KnowledgeSearchCompose @JvmOverloads constructor(activity: Activity, initial: String, private val onChange: Consumer<String>, submit: Runnable, hint:String="搜索标题、内容或标签", description:String="搜索知识库") {
    private var searchText by mutableStateOf(initial)
    val view=ComposeView(activity).apply {
        setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
        setContent { MojiTheme(Ui.style(activity),Ui.theme(activity)) {
            val c=MojiTheme.colors
            Row(Modifier.fillMaxWidth().heightIn(min=49.dp).background(c.raised,RoundedCornerShape(MojiTheme.corner(16))).padding(start=14.dp),verticalAlignment=Alignment.CenterVertically) {
                Image(painterResource(if(Ui.apple(activity))R.drawable.phosphor_magnifying_glass else R.drawable.koboyo_search),null,Modifier.size(21.dp),colorFilter=ColorFilter.tint(c.muted))
                BasicTextField(value=searchText,onValueChange={ searchText=it; onChange.accept(it) },modifier=Modifier.weight(1f).padding(start=10.dp,top=12.dp,bottom=12.dp).semantics{contentDescription=description},
                    singleLine=true,textStyle=TextStyle(color=c.foreground,fontSize=16.sp),cursorBrush=SolidColor(c.accent),
                    keyboardOptions=KeyboardOptions(imeAction=ImeAction.Search),keyboardActions=KeyboardActions(onSearch={submit.run()}),
                    decorationBox={inner->Box {if(searchText.isEmpty())Text(hint,color=c.muted,fontSize=16.sp);inner()}})
                if(searchText.isNotEmpty()) Box(Modifier.size(48.dp).clickable { searchText="";onChange.accept("") }.semantics{contentDescription="清除搜索"},contentAlignment=Alignment.Center){Image(painterResource(if(Ui.apple(activity))R.drawable.phosphor_x else R.drawable.koboyo_x),null,Modifier.size(18.dp),colorFilter=ColorFilter.tint(c.muted))}
            }
        } }
    }
    fun setText(value:String) {if(searchText!=value){searchText=value;onChange.accept(value)}}
}

internal class KnowledgeFoldersCompose(private val activity: Activity, private val select: Consumer<String>) {
    private var names by mutableStateOf<List<String>>(emptyList())
    private var selected by mutableStateOf("")
    val view=ComposeView(activity).apply {
        setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
        setContent { MojiTheme(Ui.style(activity),Ui.theme(activity)) {
            val c=MojiTheme.colors
            if (names.isNotEmpty()) {
                val anchor = remember { arrayOfNulls<View>(1) }
                val label = if (selected.isEmpty()) "全部文件夹" else selected
                Box(Modifier.wrapContentWidth(Alignment.Start).heightIn(min = 44.dp).clip(RoundedCornerShape(MojiTheme.corner(16))).background(c.surface)
                    .clickable {
                        anchor[0]?.let { target ->
                            val menu = GlassMenu(activity, target, Ui.scrollLayer(target)).title("文件夹")
                            names.forEach { name -> menu.item(if (name == selected) "check" else "folder",
                                if (name.isEmpty()) "全部文件夹" else name) { select.accept(name) } }
                            menu.show()
                        }
                    }.semantics { contentDescription = "筛选文件夹，当前$label" }) {
                    AndroidView(factory = { context -> View(context).apply {
                        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO; anchor[0] = this
                    } }, modifier = Modifier.matchParentSize(), onRelease = { anchor[0] = null })
                    Row(Modifier.heightIn(min = 44.dp).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(label, color = c.foreground, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Spacer(Modifier.width(5.dp))
                        Image(painterResource(if (Ui.apple(activity)) R.drawable.phosphor_caret_down else R.drawable.koboyo_chevron_down),
                            null, Modifier.size(14.dp), colorFilter = ColorFilter.tint(c.muted))
                    }
                }
            }
        } }
    }
    fun update(values:List<String>, current:String) {names=if(values.isEmpty())emptyList() else listOf("")+values;selected=current}
}

internal class WebStartCompose(private val activity: Activity, initial:String, private val open:Runnable) {
    private var text by mutableStateOf(initial)
    private var message by mutableStateOf("")
    private var tabs by mutableStateOf(WebOpener.browserTabs(activity))
    private var focusRequest by mutableIntStateOf(0)
    private val focus=FocusRequester()
    val view=ComposeView(activity).apply {
        setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
        setContent { MojiTheme(Ui.style(activity),Ui.theme(activity)) {
            val c=MojiTheme.colors
            val keyboard=androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
            LaunchedEffect(focusRequest) { if(focusRequest>0) {focus.requestFocus();keyboard?.show()} }
            Column(Modifier.fillMaxWidth()) {
                Text(if(tabs)"输入网址，使用浏览器标签页打开。" else "输入网址，在墨记中全屏浏览。",Modifier.padding(top=2.dp),color=c.muted,fontSize=14.sp)
                Row(Modifier.fillMaxWidth().padding(top=18.dp).background(c.raised,RoundedCornerShape(MojiTheme.corner(16))).padding(start=14.dp),verticalAlignment=Alignment.CenterVertically) {
                    Image(painterResource(if(Ui.apple(activity))R.drawable.phosphor_globe else R.drawable.lucide_globe),null,Modifier.size(20.dp),colorFilter=ColorFilter.tint(c.muted))
                    BasicTextField(value=text,onValueChange={if(it.length<=8192){text=it;message=""}},modifier=Modifier.weight(1f).focusRequester(focus).padding(horizontal=9.dp,vertical=14.dp).semantics{contentDescription="网址"},
                        singleLine=true,textStyle=TextStyle(color=c.foreground,fontSize=16.sp),cursorBrush=SolidColor(c.accent),keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Uri,imeAction=ImeAction.Go),
                        keyboardActions=KeyboardActions(onGo={open.run()}),decorationBox={inner->Box {if(text.isEmpty())Text("输入网址，例如 example.org",color=c.muted,fontSize=16.sp);inner()}})
                    Box(Modifier.size(48.dp).background(c.action,RoundedCornerShape(MojiTheme.corner(15))).clickable{open.run()}.semantics{contentDescription="打开网址"},contentAlignment=Alignment.Center){
                        Image(painterResource(if(Ui.apple(activity))R.drawable.phosphor_arrow_right else R.drawable.koboyo_arrow_right),null,Modifier.size(21.dp),colorFilter=ColorFilter.tint(c.onAction))}
                }
                if(message.isNotEmpty())Text(message,Modifier.padding(top=8.dp).semantics{liveRegion=LiveRegionMode.Polite},color=c.muted,fontSize=14.sp)
                Text(if(tabs)"浏览器标签页通常使用浏览器的登录状态。" else "浏览时可将网页保存到知识库，并添加笔记与标签。",Modifier.padding(top=16.dp),color=c.muted,fontSize=14.sp)
            }
        } }
    }
    fun value():String=text
    fun invalid(value:String){message=value;focusRequest++}
    fun requestInput(){focusRequest++}
    fun updateTabs(){tabs=WebOpener.browserTabs(activity)}
}

internal class KnowledgeHeaderCompose(private val activity:Activity, private val heading:String,
                                      private val list:Boolean, private val selected:Int,
                                      private val onMenu:Consumer<View>, private val onAdd:Consumer<View>) {
    private var editAction by mutableStateOf<Runnable?>(null)
    val view=ComposeView(activity).apply {
        setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
        setContent { MojiTheme(Ui.style(activity),Ui.theme(activity)) {
            val c=MojiTheme.colors
            Row(Modifier.fillMaxWidth().heightIn(min=60.dp).padding(horizontal=18.dp,vertical=6.dp),verticalAlignment=Alignment.CenterVertically) {
                Text(heading,Modifier.weight(1f).semantics { heading() },color=c.foreground,fontSize=if(list&&Ui.apple(activity))28.sp else if(list)25.sp else 22.sp,fontWeight=FontWeight.Bold,maxLines=1,overflow=TextOverflow.Ellipsis)
                if(list){
                    val anchor=remember { arrayOfNulls<View>(1) }
                    Box {
                        val label=when(selected){1->"笔记";2->"网页";else->if(activity.resources.configuration.fontScale>=1.5f)"全部" else "全部内容"}
                        Box(Modifier.heightIn(min=48.dp).background(c.surface,RoundedCornerShape(MojiTheme.corner(24)))
                            .clickable{anchor[0]?.let(onMenu::accept)}.semantics {contentDescription="筛选记录，当前$label"}) {
                            AndroidView(factory={ context -> View(context).apply {
                                importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO
                                anchor[0]=this
                            } },modifier=Modifier.matchParentSize(),onRelease={anchor[0]=null})
                            Row(Modifier.padding(horizontal=13.dp).heightIn(min=48.dp),verticalAlignment=Alignment.CenterVertically) {
                                Text(label,color=c.foreground,fontSize=14.sp);Spacer(Modifier.width(6.dp))
                                Image(painterResource(if(Ui.apple(activity))R.drawable.phosphor_caret_down else R.drawable.koboyo_chevron_down),null,Modifier.size(14.dp),colorFilter=ColorFilter.tint(c.muted))
                            }
                        }
                    }
                    if (Ui.apple(activity)) {
                        val addAnchor=remember { arrayOfNulls<View>(1) }
                        Box(Modifier.size(48.dp).clip(RoundedCornerShape(24.dp)).clickable { addAnchor[0]?.let(onAdd::accept) }
                            .semantics { contentDescription="新建记录" },contentAlignment=Alignment.Center) {
                            AndroidView(factory={context->View(context).apply {
                                importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO;addAnchor[0]=this
                            }},modifier=Modifier.matchParentSize(),onRelease={addAnchor[0]=null})
                            Image(painterResource(R.drawable.phosphor_plus),null,Modifier.size(23.dp),colorFilter=ColorFilter.tint(c.accent))
                        }
                    }
                }
                editAction?.let { action ->
                    Box(Modifier.size(48.dp).background(c.raised,RoundedCornerShape(MojiTheme.corner(24))).clickable{action.run()}.semantics { contentDescription="编辑" },contentAlignment=Alignment.Center) {
                        Image(painterResource(if(Ui.apple(activity))R.drawable.phosphor_pen_nib else R.drawable.koboyo_pen_tool),null,Modifier.size(19.dp),colorFilter=ColorFilter.tint(c.foreground))
                    }
                }
            }
        } }
    }
    fun setEdit(action:Runnable){editAction=action}
}

internal object KnowledgeMessagesCompose {
    @JvmStatic fun create(activity:Activity,title:String,detail:String,button:String,action:Runnable?):ComposeView = ComposeView(activity).apply {
        setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
        setContent { MojiTheme(Ui.style(activity),Ui.theme(activity)) {
            val c=MojiTheme.colors
            Column(Modifier.fillMaxWidth()) {
                if(title.isNotEmpty())Text(title,color=c.foreground,fontSize=18.sp,fontWeight=FontWeight.SemiBold)
                if(detail.isNotEmpty())Text(detail,Modifier.padding(top=if(title.isEmpty())0.dp else 9.dp),color=c.muted,fontSize=14.sp)
                if(button.isNotEmpty()&&action!=null)Box(Modifier.fillMaxWidth().padding(top=8.dp).heightIn(min=48.dp)
                    .background(c.raised,RoundedCornerShape(MojiTheme.corner(15))).clickable{action.run()},contentAlignment=Alignment.Center){Text(button,color=c.foreground,fontSize=15.sp)}
            }
        } }
    }
}
