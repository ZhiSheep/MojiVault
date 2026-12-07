package app.moji.vault

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.Rect
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.ViewTreeObserver
import android.widget.ImageView
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import java.lang.ref.WeakReference

/** Shares one debounced visibility scan across rows in the host's native ScrollView. */
internal class ComposeSiteIconTracker(private val host: View, private val lifecycle: Lifecycle) {
    private val main = Handler(Looper.getMainLooper())
    private val slots = LinkedHashSet<ComposeSiteIconSlot>()
    private val viewport = Rect()
    private val location = IntArray(2)
    private var observer: ViewTreeObserver? = null
    private val scan = Runnable { scanVisible() }
    private val scrollListener = ViewTreeObserver.OnScrollChangedListener { schedule() }
    private val layoutListener = ViewTreeObserver.OnGlobalLayoutListener { schedule() }
    private val lifecycleListener = LifecycleEventObserver { _, event ->
        when (event) {
            Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP, Lifecycle.Event.ON_DESTROY -> {
                main.removeCallbacks(scan)
                slots.forEach { it.stop() }
            }
            else -> schedule()
        }
    }
    private val attachListener = object : View.OnAttachStateChangeListener {
        override fun onViewAttachedToWindow(v: View) { listen(); schedule() }
        override fun onViewDetachedFromWindow(v: View) { stopListening(); slots.forEach { it.stop() } }
    }

    fun attach() {
        host.addOnAttachStateChangeListener(attachListener)
        lifecycle.addObserver(lifecycleListener)
        if (host.isAttachedToWindow) listen()
        schedule()
    }
    fun dispose() {
        main.removeCallbacks(scan)
        host.removeOnAttachStateChangeListener(attachListener)
        lifecycle.removeObserver(lifecycleListener)
        stopListening()
        slots.forEach { it.stop() }
        slots.clear()
    }
    fun add(slot: ComposeSiteIconSlot) { slots.add(slot); schedule() }
    fun remove(slot: ComposeSiteIconSlot) { slots.remove(slot); slot.stop() }
    fun schedule() { main.removeCallbacks(scan); main.postDelayed(scan, 100) }
    private fun listen() {
        stopListening()
        val current = host.viewTreeObserver
        if (current.isAlive) {
            observer = current
            current.addOnScrollChangedListener(scrollListener)
            current.addOnGlobalLayoutListener(layoutListener)
        }
    }
    private fun stopListening() {
        observer?.let {
            if (it.isAlive) {
                it.removeOnScrollChangedListener(scrollListener)
                it.removeOnGlobalLayoutListener(layoutListener)
            }
        }
        observer = null
    }
    private fun scanVisible() {
        val shown = lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) && host.isAttachedToWindow &&
            host.isShown && host.getGlobalVisibleRect(viewport)
        if (!shown) { slots.forEach { it.stop() }; return }
        host.getLocationInWindow(location)
        slots.forEach { slot ->
            val coordinates = slot.coordinates
            if (coordinates == null || !coordinates.isAttached) { slot.stop(); return@forEach }
            val bounds = coordinates.boundsInRoot()
            val left = bounds.left + location[0]
            val top = bounds.top + location[1]
            val right = bounds.right + location[0]
            val bottom = bounds.bottom + location[1]
            val visible = SiteIconViewport.intersects(left, top, right, bottom,
                viewport.left, viewport.top, viewport.right, viewport.bottom)
            if (visible) slot.start() else slot.stop()
        }
    }
}

internal class ComposeSiteIconSlot(activity: Activity, private val url: String) {
    // WebsiteIcon already enforces public DNS/same-origin access, bounded requests,
    // shared caches and cancellation. The ImageView is an off-screen loader target;
    // all visible rendering below is Compose.
    private val target = ImageView(activity)
    private var requesting = false
    var coordinates: LayoutCoordinates? = null
    var bitmap by mutableStateOf<Bitmap?>(null)
        private set
    var background by mutableStateOf(Color.Transparent)
        private set
    var paddingPx by mutableStateOf(0)
        private set

    fun start() {
        if (requesting || bitmap != null) return
        requesting = true
        val weak = WeakReference(this)
        WebsiteIcon.bind(target, url) {
            weak.get()?.acceptLoaded()
        }
    }
    private fun acceptLoaded() {
        if (!requesting) return
        val loaded = (target.drawable as? BitmapDrawable)?.bitmap ?: return
        if (loaded.isRecycled) return
        val fill = (target.background as? GradientDrawable)?.color?.defaultColor
        background = if (fill == null) Color.Transparent else Color(fill)
        paddingPx = target.paddingLeft
        bitmap = loaded
    }
    fun stop() {
        if (requesting) WebsiteIcon.cancel(target)
        requesting = false
    }
}

@Composable
internal fun rememberComposeSiteIconTracker(activity: Activity): ComposeSiteIconTracker {
    val host = LocalView.current
    val lifecycle = (activity as LifecycleOwner).lifecycle
    val tracker = remember(host, lifecycle) { ComposeSiteIconTracker(host, lifecycle) }
    DisposableEffect(tracker) { tracker.attach(); onDispose { tracker.dispose() } }
    return tracker
}

@Composable
internal fun ComposeSiteIcon(activity: Activity, url: String, tracker: ComposeSiteIconTracker) {
    val slot = remember(activity, url, tracker) { ComposeSiteIconSlot(activity, url) }
    DisposableEffect(slot, tracker) { tracker.add(slot); onDispose { tracker.remove(slot) } }
    val icon = slot.bitmap?.takeUnless { it.isRecycled }
    Box(Modifier.size(width = 26.dp, height = 28.dp).onGloballyPositioned {
        slot.coordinates = it
        tracker.schedule()
    }, contentAlignment = Alignment.Center) {
        if (icon == null) {
            val fallback = if (Ui.referenceIcons(activity)) R.drawable.phosphor_globe else R.drawable.lucide_globe
            Image(painterResource(fallback), contentDescription = null, modifier = Modifier.size(17.dp),
                colorFilter = ColorFilter.tint(MojiTheme.colors.muted))
        } else {
            val padding = with(LocalDensity.current) { slot.paddingPx.toDp() }
            Box(Modifier.size(22.dp).clip(RoundedCornerShape(MojiTheme.corner(6))).background(slot.background),
                contentAlignment = Alignment.Center) {
                Image(icon.asImageBitmap(), contentDescription = null, modifier = Modifier.size(22.dp).padding(padding))
            }
        }
    }
}
