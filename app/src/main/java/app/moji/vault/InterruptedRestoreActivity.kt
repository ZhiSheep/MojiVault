package app.moji.vault

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import java.util.concurrent.Executors

/** Rare cold-start path. Keep disk recovery off the main thread and provide a way back if space is exhausted. */
internal class InterruptedRestoreActivity:ComponentActivity() {
    companion object {
        @Volatile private var guarded=false
        private val worker=Executors.newSingleThreadExecutor()
        @JvmStatic fun checkStartup(c:Context) {guarded=PersonalArchive.hasPending(c)}
        @JvmStatic fun guard(activity:MojiActivity) {
            if(guarded)activity.startActivity(Intent(activity,InterruptedRestoreActivity::class.java))
        }
    }
    private var error by mutableStateOf(false)
    private fun resumeRestore(undo:Boolean) {
        error=false
        worker.execute {
            val result=runCatching { if(undo)PersonalArchive.recoverPrevious(this) else PersonalArchive.recover(this) }
            if(result.isSuccess){guarded=false;VpsLink.kick(this)}
            runOnUiThread { if(!isDestroyed){
                if(result.isSuccess) {
                    startActivity(Intent(this,MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
                    finish()
                } else error=true
            } }
        }
    }
    override fun onCreate(state:Bundle?) {
        super.onCreate(state);SecurityWindow.apply(this,window)
        setContent {
            val a=rememberMojiAppearance()
            MojiTheme(a.style,a.theme) {
                val c=MojiTheme.colors
                Column(Modifier.fillMaxSize().background(c.background).padding(24.dp),verticalArrangement=Arrangement.Center) {
                    Text(if(error)"恢复暂时中断" else "正在完成上次恢复",color=c.foreground)
                    Spacer(Modifier.height(12.dp))
                    if(error){
                        Text("请检查设备可用空间，然后重试。也可以回到操作前保留的完整版本。",color=c.muted)
                        TextButton(onClick={resumeRestore(false)}){Text("重试恢复")}
                        TextButton(onClick={resumeRestore(true)}){Text("回到恢复前版本")}
                    } else LinearProgressIndicator()
                }
            }
        }
        resumeRestore(false)
    }
}
