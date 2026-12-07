package app.moji.vault

import android.Manifest
import android.app.NotificationManager
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.PersistableBundle
import android.provider.Settings
import android.widget.FrameLayout
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.GoogleApiAvailability
import com.google.firebase.FirebaseApp
import com.google.firebase.messaging.FirebaseMessaging

/** The test entry is opt-in and keeps the device identifier on this device. */
internal class RemotePushActivity : MojiActivity() {
    var busy by mutableStateOf(false)
        private set
    var feedback by mutableStateOf("")
        private set
    var permissionRevision by mutableIntStateOf(0)
        private set

    private val requestNotifications = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        permissionRevision++
        if (granted && notificationsAllowed()) activate()
        else feedback = "通知权限或远程推送通道未开启，请在系统设置中允许墨记发送通知。"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        SecurityWindow.apply(this, window)
        val content = ComposeView(this).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setContent { val a = rememberMojiAppearance(); MojiTheme(a.style, a.theme) { RemotePushScreen(this@RemotePushActivity) } }
        }
        Ui.window(this, FrameLayout(this).apply { addView(content, FrameLayout.LayoutParams(-1, -1)) })
    }

    override fun onResume() { super.onResume(); SecurityWindow.apply(this, window); permissionRevision++ }

    fun configured(): Boolean = FirebaseApp.getApps(this).isNotEmpty()

    fun notificationsAllowed(): Boolean {
        val manager = getSystemService(NotificationManager::class.java) ?: return false
        return manager.areNotificationsEnabled() &&
            (Build.VERSION.SDK_INT < 33 || checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) &&
            (manager.getNotificationChannel(RemotePush.CHANNEL)?.importance != NotificationManager.IMPORTANCE_NONE)
    }

    fun startRegistration() {
        if (busy) return
        if (!configured()) { feedback = "尚未配置 Firebase，请先添加此应用的配置文件。"; return }
        val playServices = try { GoogleApiAvailability.getInstance().isGooglePlayServicesAvailable(this) }
            catch (_: RuntimeException) { ConnectionResult.SERVICE_MISSING }
        if (playServices != ConnectionResult.SUCCESS) {
            feedback = "Google Play 服务不可用或需要更新，请检查后重试。"
            return
        }
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
            return
        }
        if (!notificationsAllowed()) {
            feedback = "墨记的通知或远程推送通道已关闭，请在系统设置中开启。"
            return
        }
        activate()
    }

    private fun activate() {
        if (busy || !configured()) return
        RemotePush.ensureChannel(this)
        RemotePush.preferences(this).edit().putBoolean(RemotePush.ENABLED, true)
            .putBoolean(RemotePush.STOPPING, false).remove(RemotePush.IDENTIFIER).apply()
        feedback = "正在向 Google 注册设备；网络不可用时可能需要重试。"
        busy = true
        try {
            val messaging = FirebaseMessaging.getInstance()
            messaging.isAutoInitEnabled = true
            messaging.token.addOnCompleteListener(this) { result ->
                busy = false
                if(result.isSuccessful) result.result?.let { RemotePush.registered(this,it) }
                feedback = if (result.isSuccessful && RemotePush.preferences(this).getString(RemotePush.IDENTIFIER, "").orEmpty().isNotEmpty())
                    "设备已注册，可以复制标识。"
                else if (result.isSuccessful) "注册请求已完成，等待设备标识。"
                    else "注册未完成，请检查 Google Play 服务和网络后重试。"
            }
        } catch (_: RuntimeException) {
            busy = false
            feedback = "注册未完成，请检查 Firebase 配置和网络后重试。"
        }
    }

    fun stopRegistration() {
        if (busy) return
        RemotePush.preferences(this).edit().putBoolean(RemotePush.ENABLED, false)
            .putBoolean(RemotePush.STOPPING, true).remove(RemotePush.IDENTIFIER).apply()
        VpsLink.kick(this)
        busy = true
        feedback = "正在取消设备注册。"
        try {
            val messaging = FirebaseMessaging.getInstance()
            messaging.isAutoInitEnabled = false
            messaging.deleteToken().addOnCompleteListener(this) { result ->
                busy = false
                if (result.isSuccessful) { RemotePush.unregistered(this); feedback = "远程推送已关闭。" }
                else feedback = "关闭尚未完成，请连接网络后重试。"
            }
        } catch (_: RuntimeException) {
            busy = false
            feedback = "关闭尚未完成，请检查 Firebase 配置和网络后重试。"
        }
    }

    fun copyIdentifier() {
        val identifier = RemotePush.preferences(this).getString(RemotePush.IDENTIFIER, "").orEmpty()
        if (identifier.isEmpty()) return
        val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
        val clip = ClipData.newPlainText("Firebase 设备标识", identifier)
        if (Build.VERSION.SDK_INT >= 33) clip.description.extras = PersistableBundle().apply {
            putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true)
        }
        clipboard.setPrimaryClip(clip)
        feedback = "设备标识已复制，可粘贴到 Firebase 控制台。"
    }

    fun identifierUpdated() {
        if (RemotePush.enabled(this) && RemotePush.preferences(this).getString(RemotePush.IDENTIFIER, "").orEmpty().isNotEmpty()) {
            feedback = "设备已注册，可以复制标识。"
        }
    }

    fun notificationSettings() {
        try { startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName)) }
        catch (_: ActivityNotFoundException) { feedback = "请在系统设置中找到墨记的通知设置。" }
    }
}

@Composable
private fun RemotePushScreen(owner: RemotePushActivity) {
    val c = MojiTheme.colors
    val prefs = remember(owner) { RemotePush.preferences(owner) }
    var revision by remember { mutableIntStateOf(0) }
    DisposableEffect(prefs) {
        val listener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            revision++
            if (key == RemotePush.IDENTIFIER) owner.identifierUpdated()
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    val enabled = remember(revision) { prefs.getBoolean(RemotePush.ENABLED, false) }
    val stopping = remember(revision) { prefs.getBoolean(RemotePush.STOPPING, false) }
    val identifier = remember(revision) { prefs.getString(RemotePush.IDENTIFIER, "").orEmpty() }
    val configured = owner.configured()
    val notificationsAllowed = remember(owner.permissionRevision, revision) { owner.notificationsAllowed() }
    val status = when {
        !configured -> "尚未配置"
        stopping -> "关闭待完成"
        !enabled -> "未启用"
        identifier.isNotEmpty() -> "设备已注册"
        else -> "等待设备注册"
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp)) {
        Row(Modifier.fillMaxWidth().heightIn(min = 60.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(48.dp).clip(RoundedCornerShape(MojiTheme.corner(12))).clickable { owner.finish() }
                .semantics { contentDescription = "返回" }, contentAlignment = Alignment.Center) {
                Image(painterResource(if (MojiTheme.referenceIcons) R.drawable.phosphor_arrow_left else R.drawable.koboyo_arrow_left),
                    contentDescription = null, colorFilter = ColorFilter.tint(c.foreground), modifier = Modifier.size(21.dp))
            }
            WorkspaceHeadingMark()
            Text("远程推送", Modifier.semantics { heading() }, color = MojiTheme.titleColor, fontSize = 21.sp, fontWeight = MojiTheme.titleWeight)
        }
        Spacer(Modifier.height(12.dp))
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(MojiTheme.corner(20))).background(c.surface).padding(18.dp)) {
            Text("Google 推送", color = c.muted, fontSize = 13.sp)
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(7.dp).clip(RoundedCornerShape(50)).background(if (enabled && identifier.isNotEmpty()) c.success else c.muted))
                Text(status, Modifier.padding(start = 8.dp), color = c.foreground, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
            }
            Spacer(Modifier.height(8.dp))
            Text(if (enabled && identifier.isNotEmpty()) "设备标识已就绪，通知是否送达仍取决于网络和系统设置。"
                else "开启后，墨记会向 Firebase 注册此设备，用于接收远程通知。",
                color = c.muted, fontSize = 13.sp, lineHeight = 19.sp)
            if (owner.feedback.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                Text(owner.feedback, color = c.foreground, fontSize = 13.sp, lineHeight = 19.sp)
            }
            Spacer(Modifier.height(16.dp))
            when {
                stopping -> PushButton("重试关闭", primary = true, enabled = !owner.busy) { owner.stopRegistration() }
                !enabled -> PushButton("启用远程推送", primary = true, enabled = configured && !owner.busy) { owner.startRegistration() }
                identifier.isEmpty() -> PushButton("重试注册", primary = true, enabled = !owner.busy) { owner.startRegistration() }
                else -> PushButton("复制设备标识", primary = true, enabled = !owner.busy) { owner.copyIdentifier() }
            }
            if (enabled) {
                Spacer(Modifier.height(8.dp))
                PushButton("关闭远程推送", primary = false, enabled = !owner.busy) { owner.stopRegistration() }
            }
            if (!notificationsAllowed) {
                Spacer(Modifier.height(8.dp))
                PushButton("打开通知设置", primary = false, enabled = true) { owner.notificationSettings() }
            }
        }
        Spacer(Modifier.height(24.dp))
        Text("发送一条测试通知", Modifier.semantics { heading() }, color = MojiTheme.titleColor, fontSize = 16.sp, fontWeight = MojiTheme.sectionWeight)
        Spacer(Modifier.height(10.dp))
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(MojiTheme.corner(20))).background(c.surface).padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(9.dp)) {
            Text("1  启用推送，复制设备标识。", color = c.foreground, fontSize = 14.sp, lineHeight = 20.sp)
            Text("2  在 Firebase 控制台创建通知，选择“发送测试消息”并粘贴标识。", color = c.foreground, fontSize = 14.sp, lineHeight = 20.sp)
            Text("3  将墨记切到后台，发送测试消息。", color = c.foreground, fontSize = 14.sp, lineHeight = 20.sp)
        }
        Text("启用订阅提醒后，注册标识会同步到你配对的 VPS。接收推送需要 Google Play 服务和可用网络。",
            Modifier.padding(top = 14.dp, bottom = 28.dp), color = c.muted, fontSize = 12.sp, lineHeight = 18.sp)
    }
}

@Composable
private fun PushButton(title: String, primary: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val c = MojiTheme.colors
    Button(onClick = onClick, enabled = enabled, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
        shape = RoundedCornerShape(MojiTheme.corner(12)), colors = ButtonDefaults.buttonColors(
            containerColor = if (primary) c.action else c.raised, contentColor = if (primary) c.onAction else c.foreground)) {
        Text(title, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
    }
}
