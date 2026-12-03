package app.moji.vault

import android.view.View
import android.widget.LinearLayout
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Vault status is presentation-only and never contains passwords or account data. */
internal object VaultStatusCompose {
    @JvmStatic
    fun loading(activity: VaultActivity, parent: LinearLayout, message: String) {
        attach(activity, parent) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(top = 30.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                CircularProgressIndicator(Modifier.size(40.dp), color = MojiTheme.colors.accent)
                Text(message, color = MojiTheme.colors.muted, fontSize = 14.sp)
            }
        }
    }

    @JvmStatic
    fun note(activity: VaultActivity, parent: LinearLayout, message: String, top: Int) {
        if (message.isEmpty()) return
        attach(activity, parent) {
            Text(message, Modifier.fillMaxWidth().padding(top = top.dp),
                color = MojiTheme.colors.muted, fontSize = 14.sp)
        }
    }

    private fun attach(activity: VaultActivity, parent: LinearLayout, content: @Composable () -> Unit) {
        val view = ComposeView(activity).apply {
            isSaveEnabled = false
            importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
            setContent {
                MojiTheme(Ui.style(activity), Ui.theme(activity), content)
            }
        }
        parent.addView(view, LinearLayout.LayoutParams(-1, -2))
    }
}
