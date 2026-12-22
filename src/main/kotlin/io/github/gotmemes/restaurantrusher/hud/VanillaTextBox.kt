package io.github.gotmemes.restaurantrusher.hud

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ComposeNode
import io.github.gotmemes.restaurantrusher.render.VanillaText
import kotlin.math.roundToInt
import org.polyfrost.compose.layout.LayoutType
import org.polyfrost.compose.node.PolyNode
import org.polyfrost.compose.render.PolyRenderer
import org.polyfrost.compose.render.RenderContext
import org.polyfrost.compose.runtime.PolyApplier

/**
 * Draws Minecraft-font text inside [content] with [VanillaText] instead of OneConfig's own copy of
 * it, whose shadow ignores mods that change the game's.
 *
 * @param shadowArgb the shadow's colour, or null for the game's
 */
@Composable
internal fun VanillaTextBox(shadowArgb: Int?, content: @Composable () -> Unit) {
    ComposeNode<VanillaTextNode, PolyApplier>(
        factory = { VanillaTextNode().also { it.style.layoutType = LayoutType.Box } },
        update = { set(shadowArgb) { this.shadowArgb = it } },
        content = content,
    )
}

private class VanillaTextNode : PolyNode() {
    var shadowArgb: Int? = null

    override fun render(ctx: RenderContext) =
        super.render(RenderContext(VanillaTextRenderer(ctx.renderer, shadowArgb)))
}

private class VanillaTextRenderer(
    private val target: PolyRenderer,
    private val shadowArgb: Int?,
) : PolyRenderer by target {

    override fun mcText(
        text: String,
        x: Float,
        y: Float,
        color: Int,
        shadow: Boolean,
        scale: Float,
        literal: Boolean,
        snapX: Boolean,
    ) {
        // Onto whole screen pixels, so the text stays sharp wherever the HUD is dragged.
        val m = target.deviceTransform()
        val left = if (m == null || m[0] == 0f) x else ((x * m[0] + m[2]).roundToInt() - m[2]) / m[0]
        val top = if (m == null || m[1] == 0f) y else ((y * m[1] + m[3]).roundToInt() - m[3]) / m[1]
        if (!VanillaText.draw(target, text, left, top, color, shadow, shadowArgb, scale)) {
            target.mcText(text, x, y, color, shadow, scale, literal, snapX)
        }
    }

    override fun live(draw: (PolyRenderer) -> Unit) =
        target.live { draw(VanillaTextRenderer(it, shadowArgb)) }
}
