package app.moji.vault

import android.app.Activity
import android.view.View
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.getValue
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

/** Compose hit target and symbol; the host retains the anchored glass backdrop. */
internal object GlassFabCompose {
    @JvmStatic fun create(activity: Activity, anchor: View, description: String, action: Runnable): View =
        ComposeView(activity).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
            setContent {
                MojiTheme(Ui.style(activity),Ui.theme(activity)) {
                    val interaction=remember { MutableInteractionSource() }
                    val pressed by interaction.collectIsPressedAsState()
                    LaunchedEffect(pressed) {
                        anchor.animate().cancel()
                        if(!Motion.enabled()){ anchor.scaleX=1f;anchor.scaleY=1f }
                        else anchor.animate().scaleX(if(pressed) .95f else 1f).scaleY(if(pressed) .95f else 1f)
                            .setDuration(if(pressed) 100 else 180).setInterpolator(Motion.EASE_OUT).start()
                    }
                    DisposableEffect(anchor) { onDispose { anchor.animate().cancel();anchor.scaleX=1f;anchor.scaleY=1f } }
                    Box(Modifier.fillMaxSize().clip(CircleShape)
                        .clickable(interactionSource=interaction,indication=null,role=Role.Button) { action.run() }
                        .semantics { contentDescription=description }, contentAlignment=Alignment.Center) {
                        val ink = if(MojiTheme.coral) Color.White else if(MojiTheme.style==1 || MojiTheme.style==3) MojiTheme.colors.foreground else MojiTheme.colors.onAction
                        Image(painterResource(if(MojiTheme.referenceIcons) R.drawable.phosphor_plus else R.drawable.koboyo_plus),
                            contentDescription=null,colorFilter=ColorFilter.tint(ink),modifier=Modifier.size(27.dp))
                    }
                }
            }
        }
}
