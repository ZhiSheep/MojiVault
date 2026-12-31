package app.moji.vault

import android.Manifest
import android.content.pm.PackageManager
import android.media.MediaRecorder
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import java.io.File

@Composable
internal fun VoiceCapture(owner:StudioActivity, enabled:Boolean, error:(String)->Unit, submit:(File)->Unit) {
    val c = MojiTheme.colors
    var granted by remember { mutableStateOf(owner.checkSelfPermission(Manifest.permission.RECORD_AUDIO)==PackageManager.PERMISSION_GRANTED) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        granted=it
        if(!it) error("未授权麦克风，可继续手动输入。")
    }
    var recorder by remember { mutableStateOf<MediaRecorder?>(null) }
    var file by remember { mutableStateOf<File?>(null) }
    val handler = remember { Handler(Looper.getMainLooper()) }
    val send by rememberUpdatedState(submit)
    fun finish(accept:Boolean) {
        val r = recorder ?: return
        recorder=null
        handler.removeCallbacksAndMessages(null)
        val output=file
        file=null
        val stopped=runCatching { r.stop() }.isSuccess
        runCatching { r.release() }
        if (accept && stopped && output!=null && output.length() in 1..6291456) send(output)
        else {
            output?.delete()
            if(accept)error("录音过短或文件过大，请重试。")
        }
    }
    @Suppress("DEPRECATION")
    fun begin() {
        if(!VpsLink.paired(owner)){error("请先在「我的服务器」配对并开启语音。");return}
        if(owner.checkSelfPermission(Manifest.permission.RECORD_AUDIO)!=PackageManager.PERMISSION_GRANTED){
            granted=false
            return
        }
        try {
            val output=File.createTempFile("speech-", ".m4a", owner.cacheDir)
            file=output
            val r=if(Build.VERSION.SDK_INT>=31) MediaRecorder(owner) else MediaRecorder()
            recorder=r
            r.setAudioSource(MediaRecorder.AudioSource.MIC)
            r.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            r.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            r.setAudioSamplingRate(16000)
            r.setAudioEncodingBitRate(64000)
            r.setOutputFile(output)
            r.setMaxDuration(60000)
            r.setMaxFileSize(6291456L)
            r.setOnInfoListener { source,what,_ ->
                if (source===recorder && (what==MediaRecorder.MEDIA_RECORDER_INFO_MAX_DURATION_REACHED ||
                    what==MediaRecorder.MEDIA_RECORDER_INFO_MAX_FILESIZE_REACHED)) finish(false)
            }
            r.prepare()
            r.start()
            handler.postDelayed({ if(recorder===r){finish(false);error("已达录音时限，录音已清除。")} },59500)
        } catch (_:Exception) {
            finish(false)
            file?.delete()
            error("麦克风无法启动，请检查权限和占用情况。")
        }
    }
    DisposableEffect(owner) {
        val observer=LifecycleEventObserver { _,event -> if(event==Lifecycle.Event.ON_PAUSE) finish(false) }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer);finish(false) }
    }
    Text("松手将录音发给已配对服务器的 TinyASR 转写，最长 60 秒。滑出按钮取消。",fontSize=13.sp,color=c.muted)
    if(!granted) OutlinedButton(enabled=enabled,onClick={permission.launch(Manifest.permission.RECORD_AUDIO)}){Text("允许麦克风")}
    else Box(Modifier.fillMaxWidth().heightIn(min=54.dp).clip(MaterialTheme.shapes.medium)
        .background(if(recorder!=null)c.action else c.raised)
        .semantics { contentDescription="按住录音，松手转写，滑出取消" }
        .pointerInput(enabled) {
            if(enabled) awaitEachGesture {
                awaitFirstDown().consume()
                begin()
                try {
                    val up=waitForUpOrCancellation()
                    up?.consume()
                    finish(up!=null && up.position.x in 0f..size.width.toFloat() && up.position.y in 0f..size.height.toFloat())
                } finally { finish(false) }
            }
        },contentAlignment=Alignment.Center) {
        Text(if(recorder!=null)"松手转写 · 滑出取消" else "按住说话",
            color=if(recorder!=null)c.onAction else if(enabled)c.foreground else c.muted)
    }
}
