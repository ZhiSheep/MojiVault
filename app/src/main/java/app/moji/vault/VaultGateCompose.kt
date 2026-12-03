package app.moji.vault

import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.LinearLayout
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicSecureTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.TextObfuscationMode
import androidx.compose.foundation.text.input.maxLength
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.InterceptPlatformTextInput
import androidx.compose.ui.platform.PlatformTextInputInterceptor
import androidx.compose.ui.platform.PlatformTextInputMethodRequest
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.function.Consumer

internal object VaultGateCompose {
    @JvmStatic fun attach(activity: VaultActivity, parent: LinearLayout, automatic: Boolean, error: String?, hasCapture: Boolean,
                          unlock: Consumer<CharArray>, retry: Runnable, backup: Runnable) {
        val view = ComposeView(activity).apply {
            isSaveEnabled = false
            importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
            setContent {
                val appearance = rememberMojiAppearance()
                MojiTheme(appearance.style, appearance.theme) { Gate(automatic, error, hasCapture, unlock, retry, backup) }
            }
        }
        parent.addView(view, LinearLayout.LayoutParams(-1, -2))
    }
}

/** Preserve the existing vault policy against IME personalization for all secure fields. */
@Composable internal fun VaultPrivateTextInput(content: @Composable () -> Unit) {
    val interceptor = remember {
        PlatformTextInputInterceptor { request, next ->
            next.startInputMethod(PlatformTextInputMethodRequest { info ->
                val connection = request.createInputConnection(info)
                info.imeOptions = info.imeOptions or EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING
                connection
            })
        }
    }
    InterceptPlatformTextInput(interceptor, content)
}

@Composable private fun Gate(automatic: Boolean, error: String?, hasCapture: Boolean,
                             unlock: Consumer<CharArray>, retry: Runnable, backup: Runnable) {
    val c = MojiTheme.colors
    // Deliberately avoid rememberTextFieldState: it uses a Saver and can persist secrets.
    val password = remember { TextFieldState() }
    var missing by remember { mutableStateOf(false) }
    DisposableEffect(password) { onDispose { password.edit { replace(0, length, "") } } }
    val submit = {
        if (password.text.isEmpty()) missing = true
        else {
            val chars = CharArray(password.text.length) { password.text[it] }
            password.edit { replace(0, length, "") }
            unlock.accept(chars)
        }
    }
    Column(Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().padding(top = 8.dp).background(c.surface, RoundedCornerShape(MojiTheme.corner(23))).padding(17.dp)) {
            Text(if (automatic) "暂时无法打开密码库" else "解锁密码库", color = c.foreground, fontSize = 23.sp, fontWeight = FontWeight.Bold)
            Text(if (automatic) error ?: "请重试。" else "输入主密码，查看账号和历史版本。", Modifier.padding(top = 8.dp), color = c.muted, fontSize = 14.sp)
            if (!automatic) {
                if (hasCapture) Text("截图已经识别。解锁后可核对并保存。", Modifier.padding(top = 10.dp), color = c.muted, fontSize = 14.sp)
                Text("主密码", Modifier.padding(top = 12.dp), color = c.foreground, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                VaultPrivateTextInput {
                    Box(Modifier.fillMaxWidth().padding(top = 4.dp).heightIn(min = 49.dp)
                        .background(c.raised, RoundedCornerShape(MojiTheme.corner(12))).padding(horizontal = 14.dp, vertical = 8.dp),
                        contentAlignment = Alignment.CenterStart) {
                        if (password.text.isEmpty()) Text("输入主密码", color = c.muted, fontSize = 16.sp)
                        BasicSecureTextField(state = password, modifier = Modifier.fillMaxWidth().semantics { contentDescription = "主密码" },
                            inputTransformation = InputTransformation.maxLength(1024),
                            textStyle = TextStyle(color = c.foreground, fontSize = 16.sp), cursorBrush = SolidColor(c.accent),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false, imeAction = ImeAction.Done),
                            onKeyboardAction = { submit() }, textObfuscationMode = TextObfuscationMode.Hidden)
                    }
                }
                if (missing) Text("请输入主密码", Modifier.padding(top = 6.dp), color = c.accent, fontSize = 14.sp)
                if (error != null) Text(error, Modifier.padding(top = 8.dp), color = c.foreground, fontSize = 14.sp)
            }
            Box(Modifier.fillMaxWidth().padding(top = 15.dp).heightIn(min = 48.dp)
                .background(c.action, RoundedCornerShape(MojiTheme.corner(15)))
                .clickable { if (automatic) retry.run() else submit() }, contentAlignment = Alignment.Center) {
                Text(if (automatic) "重试" else "解锁", color = c.onAction, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            }
        }
        Box(Modifier.fillMaxWidth().padding(top = 14.dp).heightIn(min = 48.dp)
            .background(c.raised, RoundedCornerShape(MojiTheme.corner(15))).clickable { backup.run() }, contentAlignment = Alignment.Center) {
            Text("备份与恢复", color = c.foreground, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}
