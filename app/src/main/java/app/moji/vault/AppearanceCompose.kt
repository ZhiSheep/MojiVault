package app.moji.vault

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.function.IntConsumer

@Composable
internal fun AppearancePage(onTheme: IntConsumer) {
    val mode = Ui.colorMode(LocalContext.current)
    val c = MojiTheme.colors
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(c.surface).selectableGroup()) {
        for (option in listOf(Ui.SYSTEM, Ui.LIGHT, Ui.DARK)) {
            if (option != Ui.SYSTEM) HorizontalDivider(Modifier.padding(start=18.dp), color=c.line)
            Row(Modifier.fillMaxWidth().selectable(mode == option, role=Role.RadioButton) {
                onTheme.accept(option)
            }.heightIn(min=60.dp).padding(horizontal=18.dp), verticalAlignment=Alignment.CenterVertically) {
                Text(Ui.colorLabel(option),Modifier.weight(1f),color=c.foreground,fontSize=16.sp)
                RadioButton(selected=mode == option,onClick=null,
                    colors=RadioButtonDefaults.colors(selectedColor=c.accent,unselectedColor=c.muted))
            }
        }
    }
}
