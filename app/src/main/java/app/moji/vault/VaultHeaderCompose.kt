package app.moji.vault

import android.view.View
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import java.util.function.Consumer

/** Password-free Compose header. The one-pixel View is only the secure menu's positioning anchor. */
internal object VaultHeaderCompose {
    @JvmStatic fun create(activity: VaultActivity, title: String, overview: Boolean, lockAvailable: Boolean,
                          lock: Runnable, more: Consumer<View>): View = ComposeView(activity).apply {
        isSaveEnabled = false
        importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS
        setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
        setContent {
            val appearance = rememberMojiAppearance()
            MojiTheme(appearance.style, appearance.theme) {
                VaultHeader(activity, title, overview, lockAvailable, lock, more)
            }
        }
    }
}

@Composable private fun VaultHeader(activity: VaultActivity, title: String, overview: Boolean,
                                    lockAvailable: Boolean, lock: Runnable, more: Consumer<View>) {
    val c = MojiTheme.colors
    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 18.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f).semantics { heading() }, color = c.foreground, fontSize = 21.sp,
            fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (overview) {
            Row(Modifier.heightIn(min = 48.dp).clip(RoundedCornerShape(MojiTheme.corner(25)))
                .background(androidx.compose.ui.graphics.lerp(c.surface, c.raised, .20f)).padding(horizontal = 2.dp),
                verticalAlignment = Alignment.CenterVertically) {
                if (lockAvailable) VaultHeaderButton(activity, "lock", "立即锁定") { lock.run() }
                var anchor by remember { mutableStateOf<View?>(null) }
                Box(Modifier.size(48.dp).clip(RoundedCornerShape(MojiTheme.corner(22)))
                    .clickable { anchor?.let(more::accept) }.semantics { contentDescription = "密码库更多操作" },
                    contentAlignment = Alignment.Center) {
                    Image(painterResource(ToolIcon.resourceFor(activity, "ellipsis")), null, Modifier.size(19.dp),
                        colorFilter = ColorFilter.tint(c.foreground))
                    AndroidView(factory = { context -> View(context).apply {
                        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                        anchor = this
                    } }, modifier = Modifier.size(1.dp), onRelease = { if (anchor === it) anchor = null })
                }
            }
        }
    }
}

@Composable private fun VaultHeaderButton(activity: VaultActivity, icon: String, label: String, action: () -> Unit) {
    Box(Modifier.size(48.dp).clip(RoundedCornerShape(MojiTheme.corner(22))).clickable { action() }
        .semantics { contentDescription = label }, contentAlignment = Alignment.Center) {
        Image(painterResource(ToolIcon.resourceFor(activity, icon)), null, Modifier.size(19.dp),
            colorFilter = ColorFilter.tint(MojiTheme.colors.foreground))
    }
}
