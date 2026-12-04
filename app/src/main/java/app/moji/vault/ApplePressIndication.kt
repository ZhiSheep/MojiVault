package app.moji.vault

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.invalidateDraw
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** A short, non-ripple response for the Apple-inspired appearance. */
internal object ApplePressIndication : IndicationNodeFactory {
    override fun create(interactionSource: InteractionSource): DelegatableNode = ApplePressNode(interactionSource)
    override fun equals(other: Any?): Boolean = other === this
    override fun hashCode(): Int = javaClass.hashCode()
}

private class ApplePressNode(private val source: InteractionSource) : Modifier.Node(), DrawModifierNode {
    private val progress = Animatable(0f)
    private val presses = mutableSetOf<PressInteraction.Press>()
    private val paint = Paint()
    private var animation: Job? = null

    override fun onAttach() {
        coroutineScope.launch {
            // A node can be reattached after a press was interrupted by navigation.
            progress.snapTo(0f)
            invalidateDraw()
            source.interactions.collect { event ->
                when (event) {
                    is PressInteraction.Press -> presses.add(event)
                    is PressInteraction.Release -> presses.remove(event.press)
                    is PressInteraction.Cancel -> presses.remove(event.press)
                    else -> return@collect
                }
                animation?.cancel()
                animation = coroutineScope.launch {
                    if (!Motion.enabled()) { progress.snapTo(0f); invalidateDraw() }
                    else progress.animateTo(if (presses.isEmpty()) 0f else 1f,
                        spring(dampingRatio = .82f, stiffness = 700f)) { invalidateDraw() }
                }
            }
        }
    }

    override fun onDetach() { presses.clear(); animation = null }

    override fun ContentDrawScope.draw() {
        val p = progress.value.coerceIn(0f, 1f)
        if (p < .0001f) { drawContent(); return }
        paint.alpha = 1f - .12f * p
        drawContext.canvas.saveLayer(Rect(Offset.Zero, size), paint)
        val content = this
        scale(1f - .03f * p) { content.drawContent() }
        drawContext.canvas.restore()
    }
}
