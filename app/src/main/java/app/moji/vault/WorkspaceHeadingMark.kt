package app.moji.vault

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/** Shared section marker; it is decorative and only appears in the workspace style. */
@Composable
internal fun WorkspaceHeadingMark() {
    if (MojiTheme.style == 3) {
        Spacer(Modifier.width(3.dp).height(16.dp).background(MojiTheme.titleColor, RoundedCornerShape(2.dp)))
        Spacer(Modifier.width(9.dp))
    }
}
