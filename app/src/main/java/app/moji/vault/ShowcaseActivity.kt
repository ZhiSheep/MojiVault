package app.moji.vault

import android.graphics.Color
import android.os.Bundle
import android.view.WindowInsetsController
import android.widget.FrameLayout
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy

/** Isolated in-memory reference UI. It never reads or writes the user's records. */
internal class ShowcaseActivity : MojiActivity() {
    private val sample = ShowcaseState()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        sample.page = savedInstanceState?.getInt("samplePage", 0)?.coerceIn(0, 3) ?: 0
        sample.selectedDay = savedInstanceState?.getInt("sampleDay", 4)?.coerceIn(1, 31) ?: 4
        window.setDecorFitsSystemWindows(false)
        window.statusBarColor = Color.TRANSPARENT
        window.navigationBarColor = Color.TRANSPARENT
        window.isNavigationBarContrastEnforced = false
        val root = FrameLayout(this)
        val content = ComposeView(this).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
            setContent { ShowcaseContent(sample) }
        }
        val chrome = ComposeView(this).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
            setContent { ShowcaseChrome(this@ShowcaseActivity, content, sample) }
        }
        root.addView(content, FrameLayout.LayoutParams(-1, -1))
        root.addView(chrome, FrameLayout.LayoutParams(-1, -1))
        setContentView(root)
        root.post {
            root.windowInsetsController?.setSystemBarsAppearance(
                WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS,
                WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS,
            )
        }
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                when {
                    sample.dialog != null -> sample.dialog = null
                    sample.page != 0 -> sample.page = 0
                    else -> finish()
                }
            }
        })
        if (savedInstanceState == null) Toast.makeText(this, "独立视觉样例，数据仅供展示", Toast.LENGTH_SHORT).show()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putInt("samplePage", sample.page)
        outState.putInt("sampleDay", sample.selectedDay)
        super.onSaveInstanceState(outState)
    }
}

internal class ShowcaseState {
    var page by mutableIntStateOf(0)
    var selectedDay by mutableIntStateOf(4)
    var dialog by mutableStateOf<ShowcaseDialog?>(null)
}

internal sealed interface ShowcaseDialog {
    data class Detail(val item: ShowcaseSample.Item) : ShowcaseDialog
    data object Info : ShowcaseDialog
    data object Search : ShowcaseDialog
}
