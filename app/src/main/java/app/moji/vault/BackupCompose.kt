package app.moji.vault

import android.app.Activity
import android.view.View
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicSecureTextField
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Arrays
import java.util.function.BiConsumer
import java.util.function.Consumer

internal data class BackupItem(val title: String,val detail: String,val action: Runnable)
internal data class DavInput(val endpoint: String,val user: String,val secret: String)

/** Does not persist password inputs. Only UI progress and list position are retained. */
internal class BackupUiState {
    var busy by mutableStateOf(false); private set
    var notice by mutableStateOf(""); private set
    private var listScroll: ScrollState? = null
    fun updateBusy(value: Boolean) { busy=value }
    fun updateNotice(value: String) { notice=value }
    fun makeListScroll(position: Int): ScrollState = ScrollState(position).also { listScroll=it }
    fun listPosition(): Int = listScroll?.value?:0
}

internal object BackupCompose {
    private fun view(activity: Activity,content: @Composable () -> Unit): ComposeView = ComposeView(activity).apply {
        importantForAutofill=View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS
        isSaveEnabled=false;isSaveFromParentEnabled=false
        setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindowOrReleasedFromPool)
        setContent { val a=rememberMojiAppearance();MojiTheme(a.style,a.theme,content) }
    }

    @JvmStatic fun home(activity: Activity,state: BackupUiState,connected: Boolean,hasVault: Boolean,auto: Boolean,
                        location: String,primary: Runnable,versions: Runnable,setup: Runnable,export: Runnable,restore: Runnable): ComposeView = view(activity) {
        BackupPage("备份与恢复") {
            Muted("仅备份密码库；知识库、时间记录和通知记录不包含在内。",0)
            Card {
                Muted(if(connected)"WebDAV · 已配置" else "WebDAV · 未连接",0)
                Heading(if(connected)"个人备份空间" else "连接你的网盘",24,6)
                Muted(if(connected)location else "把账号和历史密码加密后保存到自己的网盘。",6)
                Action(if(!connected)"连接 WebDAV" else if(hasVault)"备份到网盘" else "查看网盘备份",true,!state.busy,primary,8)
                Status(state)
            }
            if(connected){Card(14){Heading("网盘",18);if(hasVault)Entry("查看网盘备份","按时间选择要恢复的版本",!state.busy,versions);Entry("连接设置","更换目录或网盘凭据",!state.busy,setup)}}
            Card(14){Heading("加密文件",18);if(hasVault)Entry("导出加密文件",if(auto)"自设备份口令，可在其他设备恢复" else "使用当前主密码保护备份",!state.busy,export);Entry("从文件恢复","导入备份，并保留本机已有的密码",!state.busy,restore)}
        }
    }

    @JvmStatic fun list(activity: Activity,state: BackupUiState,items: List<BackupItem>,empty: Boolean,more: Boolean,position: Int,
                        loadMore: Runnable,refresh: Runnable): ComposeView {
        val scroll=state.makeListScroll(position)
        return view(activity){BackupPage("网盘备份",scroll){Card { Heading("已保存的版本",18);Status(state);if(empty)Muted("这个目录还没有墨记备份。",8)
            items.forEach{Entry(it.title,it.detail,!state.busy,it.action)};if(more)Action("显示更多备份",false,!state.busy,loadMore,8);Action("刷新备份列表",false,!state.busy,refresh,8) }}}
    }

    @JvmStatic fun setup(activity: Activity,state: BackupUiState,url: String,username: String,password: String,
                         connected: Boolean,save: Consumer<DavInput>,disconnect: Runnable): ComposeView = view(activity){
        var endpoint by remember { mutableStateOf(url) };var user by remember { mutableStateOf(username) }
        val secret=remember { TextFieldState(password) };var prefilled by remember { mutableStateOf(password.isNotEmpty()) }
        DisposableEffect(secret){onDispose{erase(secret)}}
        SecureIme { BackupPage("WebDAV 连接"){Card {
            Heading("网盘目录",18);Muted("使用网盘已创建的 HTTPS 目录和 WebDAV 应用密码。",6)
            FieldLabel("目录地址");PlainField(endpoint,{value->endpoint=value;if(prefilled){prefilled=false;erase(secret)}},"https://…/dav/",KeyboardType.Uri)
            FieldLabel("用户名");PlainField(user,{value->user=value;if(prefilled){prefilled=false;erase(secret)}},"匿名目录可留空",KeyboardType.Text)
            FieldLabel("网盘密码");SecretField(secret,"WebDAV 应用密码")
            Action("测试并保存",true,!state.busy,Runnable{save.accept(DavInput(endpoint.trim(),user.trim(),secret.text.toString()))},8)
            if(connected)Action("断开连接",false,!state.busy,disconnect,8)
            Status(state)
        }} }
    }

    @JvmStatic fun export(activity: Activity,state: BackupUiState,cloud: Boolean,submit: Consumer<CharArray>): ComposeView = view(activity){
        val first=remember { TextFieldState() };val again=remember { TextFieldState() }
        DisposableEffect(first,again){onDispose{erase(first);erase(again)}}
        var error by remember { mutableStateOf("") }
        SecureIme { BackupPage(if(cloud)"备份到网盘" else "导出加密文件"){Card {
            Heading("设置备份口令",18);Muted("在另一台设备恢复时需要这次设置的口令。请将口令妥善保管。",6)
            FieldLabel("备份口令");SecretField(first,"至少 8 个字符");FieldLabel("确认口令");SecretField(again,"再次输入备份口令")
            Action(if(cloud)"加密并上传" else "加密并选择保存位置",true,!state.busy,Runnable{
                if(first.text.length<8){error="备份口令至少需要 8 个字符。";return@Runnable}
                val pass=copyChars(first);val check=copyChars(again);val same=Arrays.equals(pass,check);Arrays.fill(check,'\u0000')
                if(!same){Arrays.fill(pass,'\u0000');error="两次输入的口令不同，请再核对一次。";return@Runnable}
                erase(first);erase(again);submit.accept(pass)
            },8)
            if(error.isNotEmpty())Muted(error,8);Status(state)
        }} }
    }

    @JvmStatic fun restore(activity: Activity,state: BackupUiState,title: String,existing: Boolean,localPassword: Boolean,
                          submit: BiConsumer<CharArray,CharArray>): ComposeView = view(activity){
        val source=remember { TextFieldState() };val local=remember { TextFieldState() }
        DisposableEffect(source,local){onDispose{erase(source);erase(local)}}
        var error by remember { mutableStateOf("") }
        SecureIme { BackupPage("恢复加密备份"){Card {
            Heading(title,18);Muted(if(existing)"与本机密码库合并。已有账号保留当前密码，备份中的其他版本加入历史。" else "将创建本机加密密码库。如需在打开时验证，可在设置中开启主密码。",6)
            FieldLabel("备份口令");SecretField(source,"旧版备份请填写当时的主密码")
            if(localPassword){FieldLabel("本机主密码");SecretField(local,"与备份口令相同可留空")}
            Action(if(existing)"解密并合并" else "恢复到本机",true,!state.busy,Runnable{
                if(source.text.isEmpty()){error="请输入这份备份的口令。";return@Runnable}
                val a=copyChars(source);val b=if(localPassword&&local.text.isNotEmpty())copyChars(local) else if(localPassword)a.clone() else CharArray(0)
                erase(source);erase(local);submit.accept(a,b)
            },8)
            if(error.isNotEmpty())Muted(error,8);Status(state)
        }} }
    }
}

private fun copyChars(state: TextFieldState): CharArray=CharArray(state.text.length){state.text[it]}
private fun erase(state: TextFieldState){state.edit{replace(0,length,"")}}
@Composable private fun BackupPage(title: String,scroll: ScrollState=rememberScrollState(),content: @Composable () -> Unit){val c=MojiTheme.colors
    Column(Modifier.fillMaxSize().background(c.background)){
        Text(title,Modifier.fillMaxWidth().heightIn(min=56.dp).padding(start=18.dp,end=18.dp,top=15.dp).semantics{heading()},color=c.foreground,fontSize=21.sp,fontWeight=FontWeight.Bold)
        Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(start=18.dp,end=18.dp,top=14.dp,bottom=30.dp)){content()}
    }
}
@Composable private fun Card(top: Int=0,content: @Composable () -> Unit){Column(Modifier.fillMaxWidth().padding(top=top.dp).background(MojiTheme.colors.surface,RoundedCornerShape(MojiTheme.corner(23))).padding(17.dp)){content()}}
@Composable private fun Heading(value: String,size: Int,top: Int=0){Text(value,Modifier.padding(top=top.dp).semantics{heading()},color=MojiTheme.colors.foreground,fontSize=size.sp,fontWeight=FontWeight.Bold)}
@Composable private fun Muted(value: String,top: Int){Text(value,Modifier.padding(top=top.dp),color=MojiTheme.colors.muted,fontSize=14.sp,lineHeight=20.sp)}
@Composable private fun Status(state: BackupUiState){if(state.busy)LinearProgressIndicator(Modifier.fillMaxWidth().padding(top=8.dp),color=MojiTheme.colors.accent);if(state.notice.isNotEmpty())Muted(state.notice,8)}
@Composable private fun Entry(title: String,detail: String,enabled: Boolean,action: Runnable){Column(Modifier.fillMaxWidth().padding(top=4.dp).clickable(enabled=enabled){action.run()}.heightIn(min=64.dp).padding(vertical=8.dp)){Text(title,color=MojiTheme.colors.foreground,fontSize=16.sp,fontWeight=FontWeight.SemiBold);if(detail.isNotEmpty())Muted(detail,3)}}
@Composable private fun FieldLabel(value: String){Text(value,Modifier.padding(top=12.dp),color=MojiTheme.colors.foreground,fontSize=14.sp,fontWeight=FontWeight.SemiBold)}
@Composable private fun PlainField(value: String,onChange: (String)->Unit,hint: String,type: KeyboardType){val c=MojiTheme.colors
    BasicTextField(value,onChange,Modifier.fillMaxWidth().padding(top=4.dp).heightIn(min=49.dp).background(c.raised,RoundedCornerShape(MojiTheme.corner(12))).padding(14.dp),
        singleLine=true,textStyle=TextStyle(color=c.foreground,fontSize=16.sp),keyboardOptions=KeyboardOptions(keyboardType=type,autoCorrectEnabled=false),cursorBrush=SolidColor(c.accent),
        decorationBox={inner->androidx.compose.foundation.layout.Box{if(value.isEmpty())Text(hint,color=c.muted,fontSize=16.sp);inner()}})
}
@Composable private fun SecretField(state: TextFieldState,hint: String){val c=MojiTheme.colors
    BasicSecureTextField(state,Modifier.fillMaxWidth().padding(top=4.dp).heightIn(min=49.dp).background(c.raised,RoundedCornerShape(MojiTheme.corner(12))).padding(14.dp),
        textStyle=TextStyle(color=c.foreground,fontSize=16.sp),cursorBrush=SolidColor(c.accent),
        decorator={inner->androidx.compose.foundation.layout.Box{if(state.text.isEmpty())Text(hint,color=c.muted,fontSize=16.sp);inner()}})
}
@Composable private fun Action(label: String,primary: Boolean,enabled: Boolean,action: Runnable,top: Int){val c=MojiTheme.colors
    Button(onClick={action.run()},modifier=Modifier.fillMaxWidth().padding(top=top.dp).heightIn(min=48.dp),enabled=enabled,
        shape=RoundedCornerShape(MojiTheme.corner(15)),colors=ButtonDefaults.buttonColors(containerColor=if(primary)c.action else c.raised,contentColor=if(primary)c.onAction else c.foreground)){Text(label,fontSize=15.sp,fontWeight=FontWeight.Medium)}
}
