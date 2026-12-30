package app.moji.vault

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// Stateful and private text editors supply their own field and keyboard policy.
@Composable
internal fun SearchFrame(
    modifier: Modifier = Modifier,
    onClear: (() -> Unit)? = null,
    trailing: @Composable () -> Unit = {},
    field: @Composable RowScope.() -> Unit
) {
    val c = MojiTheme.colors
    val shape = if (MojiTheme.onyx || MojiTheme.ivory) RoundedCornerShape(50)
                else RoundedCornerShape(MojiTheme.corner(16))
    Row(modifier.fillMaxWidth().clip(shape).background(c.raised).heightIn(min = 48.dp)
        .padding(start = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        MainIcon("search", c.muted, Modifier.size(20.dp))
        Spacer(Modifier.width(10.dp))
        field()
        if (onClear != null) IconButton(onClick = onClear, modifier = Modifier.size(48.dp)
            .semantics { contentDescription = "清除搜索" }) {
            MainIcon("close", c.muted, Modifier.size(16.dp))
        } else Spacer(Modifier.width(12.dp))
        trailing()
    }
}

@Composable
internal fun MojiSearch(
    value: String, onChange: (String) -> Unit, hint: String,
    modifier: Modifier = Modifier, description: String = hint, submit: () -> Unit = {}
) {
    val c = MojiTheme.colors
    val keyboard = LocalSoftwareKeyboardController.current
    SearchFrame(modifier, if (value.isEmpty()) null else ({ onChange("") })) {
        BasicTextField(value, onChange, Modifier.weight(1f).padding(vertical = 12.dp)
            .semantics { contentDescription = description }, singleLine = true,
            textStyle = MaterialTheme.typography.bodyLarge.copy(color = c.foreground),
            cursorBrush = SolidColor(c.accent),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search, autoCorrectEnabled = false),
            keyboardActions = KeyboardActions(onSearch = { keyboard?.hide(); submit() }),
            decorationBox = { inner -> Box {
                if (value.isEmpty()) Text(hint, color = c.muted, fontSize = 16.sp, maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                inner()
            } })
    }
}
