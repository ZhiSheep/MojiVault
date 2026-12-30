package app.moji.vault

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.util.Size
import android.view.View
import android.widget.LinearLayout
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicSecureTextField
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.TextObfuscationMode
import androidx.compose.foundation.text.input.maxLength
import androidx.compose.foundation.text.input.then
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext

internal interface VaultEditorActions {
    fun dirty()
    fun save(service: String, user: String, password: String, website: String, cleanup: Boolean)
}
internal object VaultEditorCompose {
    @JvmStatic fun attach(activity: VaultActivity, parent: LinearLayout, existing: VaultStore.Account?,
                          sample: OcrActivity.Result?, known: Set<String>, actions: VaultEditorActions) {
        val view = ComposeView(activity).apply {
            isSaveEnabled = false
            importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
            setContent {
                val appearance = rememberMojiAppearance()
                MojiTheme(appearance.style, appearance.theme) { Editor(activity, existing, sample, known, actions) }
            }
        }
        parent.addView(view, LinearLayout.LayoutParams(-1, -2))
    }
}

@Composable private fun Editor(context: Context, existing: VaultStore.Account?, sample: OcrActivity.Result?,
                               known: Set<String>, actions: VaultEditorActions) {
    val c = MojiTheme.colors
    // Plain remember deliberately avoids state saving of account/password text.
    val service = remember { TextFieldState(existing?.service ?: sample?.service ?: "") }
    val user = remember { TextFieldState(sample?.user ?: "") }
    val password = remember { TextFieldState(sample?.password ?: existing?.versions?.firstOrNull()?.password ?: "") }
    val website = remember { TextFieldState(existing?.website ?: "") }
    var revealed by remember { mutableStateOf(false) }; var cleanup by remember { mutableStateOf(false) }
    var showServiceError by remember { mutableStateOf(false) }; var showPasswordError by remember { mutableStateOf(false) }
    var showWebsiteError by remember { mutableStateOf(false) }
    DisposableEffect(service, user, password, website) { onDispose {
        service.edit { replace(0, length, "") }; user.edit { replace(0, length, "") }; password.edit { replace(0, length, "") }; website.edit { replace(0, length, "") }
    } }
    val changed = remember(actions) { InputTransformation { actions.dirty() } }
    val submit = {
        val s = service.text.toString().trim()
        val u = existing?.user ?: user.text.toString().trim()
        showServiceError = s.isEmpty(); showPasswordError = password.text.isEmpty()
        val address = website.text.toString().trim()
        showWebsiteError = address.isNotEmpty() && WebAddress.input(address) == null
        if (!showServiceError && !showPasswordError && !showWebsiteError) actions.save(s, u, password.text.toString(), address, cleanup)
    }
    Column(Modifier.fillMaxWidth()) {
        if (sample?.source != null) ScreenshotPreview(context, sample.source)
        if (existing != null) Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            val displayName = service.text.toString().ifBlank { existing.service }
            ServiceBadge(displayName, 48)
            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                Text(displayName, color = c.foreground, fontSize = 25.sp, fontWeight = FontWeight.Bold)
                Text(existing.user.ifEmpty { "未填写账号" }, Modifier.padding(top = 2.dp), color = c.muted, fontSize = 14.sp)
            }
        }
        Text(if (sample != null) "识别结果" else "账号信息",
            Modifier.padding(top = 16.dp), color = c.foreground, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
        if (sample != null) Text(
            if (sample.service.isEmpty() && sample.user.isEmpty() && sample.password.isEmpty()) "识别到了文字，但没有找到明确的账号字段。请对照原截图填写。"
            else if (sample.password.isEmpty()) "密码未能识别，请对照原截图填写。" else "核对识别内容，再保存到密码库。",
            Modifier.padding(top = 7.dp), color = c.muted, fontSize = 14.sp)
        VaultPrivateTextInput {
            EditorTextField("服务名称", "例如 GitHub", service, 240, KeyboardType.Text, changed)
            if (showServiceError) Text("请填写服务名称", Modifier.padding(top = 4.dp), color = c.accent, fontSize = 13.sp)
            if (existing == null) {
                EditorTextField("账号", "用户名或邮箱", user, 500, KeyboardType.Email, changed)
            }
            EditorTextField("网址（选填）", "例如 example.com", website, 8192, KeyboardType.Uri, changed)
            if (showWebsiteError) Text("请输入有效的网页地址", Modifier.padding(top = 4.dp), color = c.accent, fontSize = 13.sp)
            Text("密码", Modifier.padding(top = 12.dp), color = c.foreground, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Row(Modifier.fillMaxWidth().padding(top = 4.dp).background(c.raised, RoundedCornerShape(MojiTheme.corner(13)))
                .padding(start = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f).heightIn(min = 49.dp), contentAlignment = Alignment.CenterStart) {
                    if (password.text.isEmpty()) Text("输入或核对密码", color = c.muted, fontSize = 16.sp)
                    BasicSecureTextField(state = password, modifier = Modifier.fillMaxWidth().semantics { contentDescription = "密码" },
                        inputTransformation = InputTransformation.maxLength(VaultStore.MAX_PASSWORD).then(changed),
                        textStyle = TextStyle(color = c.foreground, fontSize = 16.sp), cursorBrush = SolidColor(c.accent),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false, imeAction = ImeAction.Done),
                        onKeyboardAction = { submit() }, textObfuscationMode = if (revealed) TextObfuscationMode.Visible else TextObfuscationMode.Hidden)
                }
                Box(Modifier.size(48.dp).clickable { revealed = !revealed }.semantics { contentDescription = if (revealed) "隐藏密码" else "显示密码" }, contentAlignment = Alignment.Center) {
                    Text(if (revealed) "隐藏" else "显示", color = c.accent, fontSize = 13.sp)
                }
            }
            Row(verticalAlignment=Alignment.CenterVertically) {
                Text(if(password.text.isNotEmpty() && password.text.length < 12) "建议至少 12 位" else "随机生成 20 位",Modifier.weight(1f),color=c.muted,fontSize=13.sp)
                androidx.compose.material3.TextButton(onClick={
                    val random=java.security.SecureRandom()
                    val groups=listOf("ABCDEFGHJKLMNPQRSTUVWXYZ","abcdefghijkmnopqrstuvwxyz","23456789","!@#$%*-_+?")
                    val all=groups.joinToString("")
                    val chars=MutableList(20) { i -> val pool=groups.getOrNull(i) ?: all; pool[random.nextInt(pool.length)] }
                    java.util.Collections.shuffle(chars,random)
                    password.edit { replace(0,length,chars.joinToString("")) }
                    showPasswordError=false
                    revealed=false
                    actions.dirty()
                }) { Text("生成强密码",color=c.accent) }
            }
            if (showPasswordError) Text("请填写密码", Modifier.padding(top = 4.dp), color = c.accent, fontSize = 13.sp)
        }
        if (existing != null) Text("更改密码时，原密码会保留在历史记录中。", Modifier.padding(top = 10.dp), color = c.muted, fontSize = 14.sp)
        else if (known.contains(VaultStore.identity(service.text.toString(), user.text.toString())))
            Text("已匹配已有账号，更新后会保留原密码。", Modifier.padding(top = 10.dp), color = c.muted, fontSize = 14.sp)
        if (sample != null) Row(Modifier.fillMaxWidth().padding(top = 18.dp).background(c.surface, RoundedCornerShape(MojiTheme.corner(18)))
            .clickable { cleanup = !cleanup; actions.dirty() }.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("保存后询问删除原截图", color = c.foreground, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                Text("保存成功后，再确认是否清理原图。", Modifier.padding(top = 4.dp), color = c.muted, fontSize = 14.sp)
            }
            Switch(checked = cleanup, onCheckedChange = { cleanup = it; actions.dirty() }, modifier = Modifier.semantics { contentDescription = "保存后询问删除原截图" })
        }
        Box(Modifier.fillMaxWidth().padding(top = 18.dp).heightIn(min = 48.dp).background(c.action, RoundedCornerShape(MojiTheme.corner(15)))
            .clickable { submit() }, contentAlignment = Alignment.Center) {
            Text("保存", color = c.onAction, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable private fun EditorTextField(label: String, hint: String, state: TextFieldState, limit: Int,
                                        keyboard: KeyboardType, changed: InputTransformation) {
    val c = MojiTheme.colors
    Text(label, Modifier.padding(top = 12.dp), color = c.foreground, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
    Box(Modifier.fillMaxWidth().padding(top = 4.dp).heightIn(min = 49.dp).background(c.raised, RoundedCornerShape(MojiTheme.corner(12)))
        .padding(horizontal = 14.dp, vertical = 8.dp), contentAlignment = Alignment.CenterStart) {
        if (state.text.isEmpty()) Text(hint, color = c.muted, fontSize = 16.sp)
        BasicTextField(state = state, modifier = Modifier.fillMaxWidth().semantics { contentDescription = label },
            inputTransformation = InputTransformation.maxLength(limit).then(changed), lineLimits = TextFieldLineLimits.SingleLine,
            textStyle = TextStyle(color = c.foreground, fontSize = 16.sp), cursorBrush = SolidColor(c.accent),
            keyboardOptions = KeyboardOptions(keyboardType = keyboard, autoCorrectEnabled = false, imeAction = ImeAction.Next))
    }
}

@Composable private fun ScreenshotPreview(context: Context, uri: Uri) {
    val c = MojiTheme.colors
    var expanded by remember(uri) { mutableStateOf(false) }
    val preview by produceState(ScreenshotResult(null, false), uri, expanded) {
        value = if (!expanded) ScreenshotResult(null, false)
        else ScreenshotResult(withContext(Dispatchers.IO) {
            val image = loadScreenshot(context, uri)
            if (!currentCoroutineContext().isActive) { image?.recycle(); null } else image
        }, true)
    }
    Column(Modifier.fillMaxWidth().padding(top = 4.dp).background(c.surface, RoundedCornerShape(MojiTheme.corner(20))).padding(12.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("原截图", Modifier.weight(1f), color = c.foreground, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            Text(if (expanded) "收起原截图" else "查看原截图", Modifier.heightIn(min = 48.dp).wrapContentHeight(Alignment.CenterVertically)
                .clickable { expanded = !expanded }, color = c.accent, fontSize = 14.sp)
        }
        if (expanded) {
            if (preview.bitmap != null) Image(preview.bitmap!!.asImageBitmap(), "待核对的截图", Modifier.fillMaxWidth().heightIn(max = 260.dp), contentScale = ContentScale.Fit)
            else Text(if (preview.complete) "图片来源暂时无法提供预览" else "正在打开截图…", color = c.muted, fontSize = 14.sp)
        }
    }
}

private data class ScreenshotResult(val bitmap: Bitmap?, val complete: Boolean)

private fun loadScreenshot(context: Context, uri: Uri): Bitmap? {
    try { return context.contentResolver.loadThumbnail(uri, Size(900, 900), null) } catch (_: Exception) { }
    return try {
        ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { decoder, info, _ ->
            val w = info.size.width; val h = info.size.height
            require(w > 0 && h > 0 && maxOf(w, h) <= 32000 && w.toLong() * h <= 160_000_000L)
            val scale = minOf(1.0, 1000.0 / maxOf(w, h))
            decoder.setTargetSize(maxOf(1, (w * scale).toInt()), maxOf(1, (h * scale).toInt()))
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        }
    } catch (_: Exception) { null } catch (_: OutOfMemoryError) { null }
}
