package app.moji.vault

import androidx.compose.foundation.layout.*
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

@Composable
internal fun SectionHeader(
    title: String,
    back: () -> Unit,
    actions: @Composable RowScope.() -> Unit = {}
) {
    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = back, modifier = Modifier.size(48.dp).semantics { contentDescription = "返回" }) {
            MainIcon("back", MojiTheme.colors.foreground, Modifier.size(22.dp))
        }
        WorkspaceHeadingMark()
        Text(title, Modifier.weight(1f).semantics { heading() }, color = MojiTheme.titleColor,
            style = androidx.compose.material3.MaterialTheme.typography.titleLarge,
            maxLines = 2, overflow = TextOverflow.Ellipsis)
        actions()
    }
}
