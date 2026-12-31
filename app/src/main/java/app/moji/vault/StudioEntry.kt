package app.moji.vault

import android.app.Activity
import android.app.PendingIntent
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.service.quicksettings.TileService
import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

class CaptureTile : TileService() {
    @Suppress("DEPRECATION")
    override fun onClick() {
        super.onClick()
        unlockAndRun {
            val open = Intent(this,StudioActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (Build.VERSION.SDK_INT >= 34)
                startActivityAndCollapse(PendingIntent.getActivity(this,0,open,PendingIntent.FLAG_IMMUTABLE))
            else startActivityAndCollapse(open)
        }
    }
}

/** Never forward arbitrary extras or grant access to private providers. */
class CaptureShare : Activity() {
    @Suppress("DEPRECATION")
    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        try {
            require(intent.action == Intent.ACTION_SEND)
            val next = Intent(this,StudioActivity::class.java)
            val text = intent.getCharSequenceExtra(Intent.EXTRA_TEXT) ?: intent.clipData?.let {
                if (it.itemCount > 0) it.getItemAt(0).text else null
            }
            if (!text.isNullOrBlank()) {
                require(text.length <= SharedText.MAX_BODY)
                val draft = SharedText.parse(intent.getStringExtra(Intent.EXTRA_SUBJECT),text.toString())
                next.putExtra("title",draft.title).putExtra("body",draft.body).putExtra("url",draft.url)
            }
            if (intent.type?.startsWith("image/") == true) {
                val uri = requireNotNull(intent.getParcelableExtra<Uri>(Intent.EXTRA_STREAM))
                require(uri.scheme == "content" && uri.authority?.contains(packageName) == false)
                next.data = uri
                next.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            } else require(!text.isNullOrBlank())
            startActivity(next)
        } catch (_: Exception) { Toast.makeText(this,"无法读取分享内容",Toast.LENGTH_SHORT).show() }
        finish()
    }
}

@Composable internal fun StudioShortcuts(command: (String)->Unit) {
    Row(Modifier.fillMaxWidth().padding(top=10.dp),horizontalArrangement=Arrangement.spacedBy(10.dp)) {
        for ((key,label) in listOf("capture" to "快捷记录","chat" to "AI 对话")) {
            FilledTonalButton(onClick={command(key)},modifier=Modifier.weight(1f).heightIn(min=48.dp)) {
                MainIcon(if(key=="chat")"book-open-text" else "plus",MojiTheme.colors.foreground,Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(label)
            }
        }
    }
}

@Composable internal fun ServiceLinks(owner:Activity, origin:String) {
    val prefs = remember(owner) { owner.getSharedPreferences("independent-services",0) }
    val c = MojiTheme.colors
    Text("在系统浏览器标签页独立登录，不附带设备凭据。", color=c.muted)
    for ((name,prefix) in mapOf("Vaultwarden" to "vault","Memos" to "memos","Wallos" to "wallos")) {
        val key = "$origin/$prefix"
        val initial = defaultService(origin,prefix)
        var url by remember(key){mutableStateOf(prefs.getString(key,initial).orEmpty())}
        var edit by remember(key){mutableStateOf(false)}
        Row(Modifier.fillMaxWidth()) {
            TextButton(onClick={if(url.isEmpty()) edit=true else WebOpener.openBrowser(owner,Uri.parse(serviceOrigin(url)))}) {Text(name)}
            Spacer(Modifier.weight(1f))
            TextButton(onClick={edit=true}) { Text(if(url.isEmpty())"配置" else "编辑地址") }
        }
        if(edit) {
            var draft by remember {mutableStateOf(url)}
            val valid = draft.isBlank() || runCatching{ serviceOrigin(draft) }.isSuccess
            AlertDialog(onDismissRequest={edit=false},title={Text(name)},text={
                OutlinedTextField(draft,{draft=it.take(2048)},label={Text("HTTPS 地址，留空停用")},isError=!valid,
                    supportingText={Text("不含登录信息、查询参数或片段")},singleLine=true)
            },confirmButton={TextButton(enabled=valid,onClick={
                url=draft.trim()
                prefs.edit().putString(key,url).apply()
                edit=false
            }){Text("保存")}},dismissButton={TextButton(onClick={edit=false}){Text("取消")}})
        }
    }
}
