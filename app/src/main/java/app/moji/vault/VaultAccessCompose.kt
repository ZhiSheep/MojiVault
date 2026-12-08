package app.moji.vault

import android.app.Activity
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import android.view.View
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicSecureTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.KeyboardActionHandler
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.maxLength
import androidx.compose.foundation.text.input.then
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.InterceptPlatformTextInput
import androidx.compose.ui.platform.PlatformTextInputInterceptor
import androidx.compose.ui.platform.PlatformTextInputMethodRequest
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Arrays
import java.util.function.BiConsumer

/** Composable access screens keep password buffers out of saved-state and autofill. */
internal object VaultAccessCompose {
    private fun view(activity: Activity, content: @Composable () -> Unit): ComposeView = ComposeView(activity).apply {
        importantForAutofill=View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS
        isSaveEnabled=false; isSaveFromParentEnabled=false
        setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindowOrReleasedFromPool)
        setContent { val a=rememberMojiAppearance();MojiTheme(a.style,a.theme,content) }
    }
    @JvmStatic fun summary(activity: Activity,auto: Boolean,enable: Runnable,change: Runnable,disable: Runnable): ComposeView = view(activity) {
        AccessScreen("密码库访问") {
            AccessCard {
                Text("当前访问方式",color=MojiTheme.colors.accent,fontSize=13.sp,fontWeight=FontWeight.SemiBold)
                Text(if(auto)"直接打开" else "主密码验证",Modifier.padding(top=8.dp),color=MojiTheme.colors.foreground,fontSize=31.sp,fontWeight=FontWeight.Bold)
                Muted(if(auto)"使用本机密钥加密。在这台设备上，打开密码库即可查看账号。" else "每次进入密码库都需要主密码；切到后台时会锁定。",8)
            }
            Action(if(auto)"开启主密码验证" else "更改主密码",true,if(auto)enable else change,Modifier.padding(top=18.dp))
            if(!auto)Action("关闭主密码验证",false,disable,Modifier.padding(top=8.dp))
            Text("备份的口令",Modifier.padding(top=24.dp),color=MojiTheme.colors.foreground,fontSize=17.sp,fontWeight=FontWeight.SemiBold)
            Muted(if(auto)"创建备份时另设备份口令；换设备恢复时需要它。" else "备份口令在创建时另行设置。创建备份或覆盖本机密码库时，还需验证本机主密码。",6)
        }
    }
    @JvmStatic fun form(activity: Activity,mode: Int,error: String?,dirty: Runnable,submit: BiConsumer<CharArray,CharArray>): ComposeView = view(activity) {
        val disable=mode==2; val hasCurrent=mode!=0
        val title=if(disable)"关闭主密码验证" else if(hasCurrent)"更改主密码" else "开启主密码验证"
        val current=remember { TextFieldState() };val next=remember { TextFieldState() };val confirm=remember { TextFieldState() }
        var errorMessage by remember { mutableStateOf(error.orEmpty()) }
        DisposableEffect(current,next,confirm) { onDispose { clear(current);clear(next);clear(confirm) } }
        val save=Runnable {
            if(hasCurrent&&current.text.isEmpty()){errorMessage="请输入当前主密码";return@Runnable}
            if(!disable&&next.text.length<8){errorMessage="请至少输入 8 个字符";return@Runnable}
            val newChars=chars(next);val repeated=chars(confirm)
            val same=Arrays.equals(newChars,repeated);Arrays.fill(repeated,'\u0000')
            if(!same){Arrays.fill(newChars,'\u0000');errorMessage="两次输入的主密码不同";return@Runnable}
            val oldChars=chars(current);clear(current);clear(next);clear(confirm);submit.accept(oldChars,newChars)
        }
        SecureIme {
            AccessScreen(title) {
                AccessCard {
                    Text(if(disable)"改为直接打开" else "设置主密码",color=MojiTheme.colors.foreground,fontSize=23.sp,fontWeight=FontWeight.Bold)
                    Muted(if(disable)"验证当前主密码后，任何能打开本应用的人都可以查看密码库。" else "请记住新主密码，它用于打开本机密码库；备份口令需要在创建备份时另行设置。",7)
                    if(hasCurrent)Password("当前主密码",current,dirty,disable,save)
                    if(!disable){Password("新主密码（至少 8 个字符）",next,dirty,false,save);Password("确认新主密码",confirm,dirty,true,save)}
                    if(errorMessage.isNotEmpty())Text(errorMessage,Modifier.padding(top=11.dp),color=MojiTheme.colors.foreground,fontSize=14.sp,fontWeight=FontWeight.SemiBold)
                }
                Action(if(disable)"验证并关闭" else "保存主密码",true,save,Modifier.padding(top=14.dp))
            }
        }
    }
    @JvmStatic fun progress(activity: Activity): ComposeView = view(activity) {
        AccessScreen("密码库访问") { CircularProgressIndicator(Modifier.padding(top=30.dp),color=MojiTheme.colors.accent);Muted("正在更新加密设置…",8) }
    }
}

private fun chars(state: TextFieldState): CharArray = CharArray(state.text.length) { state.text[it] }
private fun clear(state: TextFieldState) { state.edit { replace(0,length,"") } }

/** Preserve the native password field's no-keyboard-personalization contract. */
@OptIn(ExperimentalComposeUiApi::class)
@Composable internal fun SecureIme(content: @Composable () -> Unit) {
    val interceptor=remember { PlatformTextInputInterceptor { request,next ->
        next.startInputMethod(object: PlatformTextInputMethodRequest {
            override fun createInputConnection(outAttributes: EditorInfo): InputConnection {
                val result=request.createInputConnection(outAttributes)
                outAttributes.imeOptions=outAttributes.imeOptions or EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING
                return result
            }
        })
    } }
    InterceptPlatformTextInput(interceptor,content)
}

@Composable private fun AccessScreen(title: String,content: @Composable () -> Unit) {
    Column(Modifier.fillMaxSize().background(MojiTheme.colors.background)) {
        Text(title,Modifier.fillMaxWidth().heightIn(min=56.dp).padding(start=18.dp,end=18.dp,top=15.dp).semantics{heading()},color=MojiTheme.colors.foreground,fontSize=21.sp,fontWeight=FontWeight.Bold)
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start=18.dp,end=18.dp,top=18.dp,bottom=30.dp)){content()}
    }
}
@Composable private fun AccessCard(content: @Composable () -> Unit){Column(Modifier.fillMaxWidth().background(MojiTheme.colors.surface,RoundedCornerShape(MojiTheme.corner(23))).padding(17.dp)){content()}}
@Composable private fun Muted(value: String,top: Int){Text(value,Modifier.padding(top=top.dp),color=MojiTheme.colors.muted,fontSize=14.sp,lineHeight=20.sp)}
@Composable private fun Password(label: String,state: TextFieldState,dirty: Runnable,last: Boolean,save: Runnable){
    Text(label,Modifier.padding(top=13.dp),color=MojiTheme.colors.foreground,fontSize=14.sp,fontWeight=FontWeight.SemiBold)
    val filter=remember(dirty) { InputTransformation.maxLength(1024).then { if(changes.changeCount>0)dirty.run() } }
    BasicSecureTextField(state=state,modifier=Modifier.fillMaxWidth().padding(top=5.dp).heightIn(min=49.dp).semantics { contentDescription=label }
        .background(MojiTheme.colors.raised,RoundedCornerShape(MojiTheme.corner(12))).padding(horizontal=14.dp,vertical=12.dp),
        inputTransformation=filter,textStyle=TextStyle(color=MojiTheme.colors.foreground,fontSize=16.sp),cursorBrush=SolidColor(MojiTheme.colors.accent),
        keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Password,imeAction=if(last)ImeAction.Done else ImeAction.Next),
        onKeyboardAction=if(last)KeyboardActionHandler { save.run() } else null,
        decorator={inner-> androidx.compose.foundation.layout.Box { if(state.text.isEmpty())Text(label,color=MojiTheme.colors.muted,fontSize=16.sp);inner() }})
}
@Composable private fun Action(label: String,primary: Boolean,action: Runnable,modifier: Modifier=Modifier){val c=MojiTheme.colors;Button(onClick={action.run()},modifier=modifier.fillMaxWidth().heightIn(min=48.dp),shape=RoundedCornerShape(MojiTheme.corner(15)),colors=ButtonDefaults.buttonColors(containerColor=if(primary)c.action else c.raised,contentColor=if(primary)c.onAction else c.foreground)){Text(label,fontSize=15.sp,fontWeight=FontWeight.Medium)}}
