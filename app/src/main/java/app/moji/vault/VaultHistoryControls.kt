package app.moji.vault

import android.view.View
import android.widget.LinearLayout
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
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
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

internal interface VaultHistoryControlsActions {
    fun mode(secret: Boolean)
    fun query(value: String)
    fun approximate(value: Boolean)
    fun filters()
}
internal object VaultHistoryControls {
    @JvmStatic fun attach(activity: VaultActivity, parent: LinearLayout, owner: VaultStore.Account?, secret: Boolean,
                          query: String, near: Boolean, activeFilters: Int, actions: VaultHistoryControlsActions) {
        val view = ComposeView(activity).apply {
            isSaveEnabled = false
            importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
            setContent {
                val appearance = rememberMojiAppearance()
                MojiTheme(appearance.style, appearance.theme) { Controls(owner, secret, query, near, activeFilters, actions) }
            }
        }
        parent.addView(view, LinearLayout.LayoutParams(-1, -2))
    }
}

@Composable private fun Controls(owner: VaultStore.Account?, secret: Boolean, initialQuery: String,
                                 near: Boolean, active: Int, actions: VaultHistoryControlsActions) {
    val c = MojiTheme.colors
    val query = remember { TextFieldState(initialQuery) }
    var approximate by remember { mutableStateOf(near) }
    DisposableEffect(query) { onDispose { query.edit { replace(0, length, "") } } }
    val change = remember(actions) { InputTransformation { actions.query(asCharSequence().toString()) } }
    Column(Modifier.fillMaxWidth()) {
        if (owner != null) Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            ServiceBadge(owner.service, 43)
            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                Text(owner.service, color = c.foreground, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                Text(owner.user.ifEmpty { "未填写账号" }, Modifier.padding(top = 2.dp), color = c.muted, fontSize = 14.sp)
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 12.dp).background(c.surface, RoundedCornerShape(MojiTheme.corner(17))).padding(3.dp)) {
            for (choice in listOf(false, true)) {
                val activeChoice = choice == secret
                Box(Modifier.weight(1f).heightIn(min = 48.dp).background(if (activeChoice) c.tint else androidx.compose.ui.graphics.Color.Transparent,
                    RoundedCornerShape(MojiTheme.corner(14))).selectable(selected = activeChoice, role = Role.Tab) { if (!activeChoice) actions.mode(choice) },
                    contentAlignment = Alignment.Center) {
                    Text(if (choice) "按密码片段" else "按账号", color = if (activeChoice) c.accent else c.muted,
                        fontSize = 14.sp, fontWeight = if (activeChoice) FontWeight.SemiBold else FontWeight.Normal)
                }
            }
        }
        VaultPrivateTextInput {
            Box(Modifier.fillMaxWidth().padding(top = 10.dp).heightIn(min = 49.dp)
                .background(c.raised, RoundedCornerShape(MojiTheme.corner(22))).padding(horizontal = 14.dp, vertical = 8.dp), contentAlignment = Alignment.CenterStart) {
                if (query.text.isEmpty()) Text(if (secret) "输入至少 3 个密码字符" else "搜索服务名或账号", color = c.muted, fontSize = 16.sp)
                if (secret) BasicSecureTextField(state = query, modifier = Modifier.fillMaxWidth().semantics { contentDescription = "输入密码片段" },
                    inputTransformation = InputTransformation.maxLength(160).then(change), textStyle = TextStyle(color = c.foreground, fontSize = 16.sp),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false, imeAction = ImeAction.Search),
                    cursorBrush = SolidColor(c.accent), textObfuscationMode = TextObfuscationMode.Hidden)
                else BasicTextField(state = query, modifier = Modifier.fillMaxWidth().semantics { contentDescription = "搜索服务名或账号" },
                    inputTransformation = InputTransformation.maxLength(160).then(change), lineLimits = TextFieldLineLimits.SingleLine,
                    textStyle = TextStyle(color = c.foreground, fontSize = 16.sp), cursorBrush = SolidColor(c.accent),
                    keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Search))
            }
        }
        if (secret) {
            Row(Modifier.fillMaxWidth().padding(top = 4.dp).heightIn(min = 48.dp).clickable {
                approximate = !approximate; actions.approximate(approximate)
            }, verticalAlignment = Alignment.CenterVertically) {
                Text("允许近似片段", Modifier.weight(1f), color = c.foreground, fontSize = 14.sp)
                Switch(checked = approximate, onCheckedChange = { approximate = it; actions.approximate(it) },
                    modifier = Modifier.semantics { contentDescription = "允许近似密码片段，至少需要 5 个字符" })
            }
            Text("近似匹配从 5 个字符起生效。", Modifier.padding(top = 1.dp), color = c.muted, fontSize = 14.sp)
        }
        Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("版本记录", Modifier.weight(1f), color = c.foreground, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
            Box(Modifier.heightIn(min = 48.dp).clickable { actions.filters() }.padding(horizontal = 10.dp), contentAlignment = Alignment.Center) {
                Text(if (active == 0) "筛选版本" else "筛选版本 · $active", color = c.accent, fontSize = 14.sp)
            }
        }
    }
}
