package app.moji.vault

import android.app.Activity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** OCR never exposes image or recognized text to a saved Compose state. */
internal object OcrCompose {
    @JvmStatic fun screen(activity: Activity,problem: String?,loading: Boolean,pick: Runnable,manual: Runnable,cancel: Runnable): ComposeView = ComposeView(activity).apply {
        setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindowOrReleasedFromPool)
        setContent {
            val a=rememberMojiAppearance();MojiTheme(a.style,a.theme) { Content(problem,loading,pick,manual,cancel) }
        }
    }
    @Composable private fun Content(problem: String?,loading: Boolean,pick: Runnable,manual: Runnable,cancel: Runnable) {
        val c=MojiTheme.colors
        Column(Modifier.fillMaxSize().background(c.background)) {
            Text("截图导入",Modifier.fillMaxWidth().heightIn(min=56.dp).padding(start=18.dp,end=18.dp,top=15.dp).semantics{heading()},color=c.foreground,fontSize=21.sp,fontWeight=FontWeight.Bold)
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start=18.dp,end=18.dp,top=18.dp,bottom=30.dp)) {
                Column(Modifier.fillMaxWidth().background(c.surface,RoundedCornerShape(MojiTheme.corner(23))).padding(17.dp)) {
                    Text(if(loading)"正在识别截图" else if(problem==null)"选择一张截图" else "无法识别这张截图",color=c.foreground,fontSize=24.sp,fontWeight=FontWeight.Bold)
                    Text(if(loading)"识别在本机完成，接下来可以核对服务、账号和密码。" else problem?:"从相册或文件中选择，识别后可逐项核对。",
                        Modifier.padding(top=8.dp),color=c.muted,fontSize=14.sp,lineHeight=20.sp)
                    if(!loading)Button(onClick={pick.run()},modifier=Modifier.fillMaxWidth().padding(top=14.dp).heightIn(min=48.dp),
                        shape=RoundedCornerShape(MojiTheme.corner(15)),colors=ButtonDefaults.buttonColors(containerColor=c.action,contentColor=c.onAction)) {
                        Text(if(problem==null)"选择图片" else "重新选择图片",fontSize=15.sp)
                    }
                }
                if(loading){
                    LinearProgressIndicator(Modifier.fillMaxWidth().padding(top=16.dp).semantics{contentDescription="正在识别截图"},color=c.accent,trackColor=c.raised)
                    TextButton(onClick={cancel.run()},modifier=Modifier.padding(top=4.dp).heightIn(min=48.dp)){Text("取消识别",color=c.accent)}
                }else TextButton(onClick={manual.run()},modifier=Modifier.padding(top=8.dp).heightIn(min=48.dp)){Text("手动录入",color=c.accent)}
            }
        }
    }
}
