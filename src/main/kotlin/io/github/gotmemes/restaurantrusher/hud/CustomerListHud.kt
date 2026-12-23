package io.github.gotmemes.restaurantrusher.hud

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.gotmemes.restaurantrusher.RestaurantRusherClient
import io.github.gotmemes.restaurantrusher.config.LabelFont
import io.github.gotmemes.restaurantrusher.config.RestaurantRusherConfig
import io.github.gotmemes.restaurantrusher.config.TextEffect
import io.github.gotmemes.restaurantrusher.core.Labels
import io.github.gotmemes.restaurantrusher.core.UrgencyColours
import io.github.gotmemes.restaurantrusher.render.LabelStyle
import io.github.gotmemes.restaurantrusher.render.MarkerPainter
import net.minecraft.client.Minecraft
import org.polyfrost.compose.composables.NodeBox
import org.polyfrost.compose.composables.NodeCanvas
import org.polyfrost.compose.composables.PolyModifier
import org.polyfrost.compose.composables.padding
import org.polyfrost.compose.composables.size
import org.polyfrost.compose.layout.PolyInsets
import org.polyfrost.compose.render.RenderContext
import org.polyfrost.oneconfig.api.hud.v1.Font
import org.polyfrost.oneconfig.api.hud.v1.Hud

/**
 * Every waiting customer as a OneConfig HUD, most urgent first:
 * `#7  burger+lettuce, fries  41s` or `new  waiting to order  23s`, in the urgency colours from
 * the mod's colour pickers.
 * Rows come from [Labels.rows] (pure Java, shared with the arrows). Position, scale, background and
 * the text options (font, bold, shadow, full shadow, shadow colour) are OneConfig's HUD settings;
 * the text is drawn by [MarkerPainter], like the arrow labels. "Show Customer List HUD" on the
 * mod's page turns it on and off.
 *
 * The canvas is recorded and replayed, so [update] calls [contentChanged] when the rows' text
 * changes (about once a second while something counts down).
 */
class CustomerListHud : Hud(ID, "Restaurant Rush Customers", Hud.Category.INFO) {

    private var rows by mutableStateOf<List<Labels.Row>>(emptyList())

    /** The colour pickers' values, so the HUD editor's preview rows follow them too. */
    private var colours by mutableStateOf(UrgencyColours.DEFAULT)

    /** The style last painted, so a change in the HUD editor repaints the recorded canvas. */
    private var paintedStyle: LabelStyle? = null

    init {
        padLeft = 3f
        padTop = 3f
        padRight = 3f
        padBottom = 3f
        // OneConfig's default is off; the list always had a shadow before it honoured the option.
        showShadow = true
    }

    override fun update(): Boolean {
        val snap = RestaurantRusherClient.tracker().snapshot()
        val palette = RestaurantRusherConfig.urgencyColours()
        val fresh = if (snap.active()) {
            Labels.rows(
                snap,
                RestaurantRusherClient.now(),
                RestaurantRusherConfig.showOrderSeconds,
                palette,
            )
        } else {
            emptyList()
        }
        val style = style()
        if (fresh != rows || style != paintedStyle || palette != colours) {
            rows = fresh
            paintedStyle = style
            colours = palette
            contentChanged()
        }
        return true
    }

    /**
     * This HUD's own text options from the HUD editor, as the painter the arrow labels use takes
     * them: Shadow off = no effect, Full Shadow = outline in the shadow colour. Like OneConfig's
     * own HUDs, a plain shadow on the Minecraft font is the game's; Poppins uses the colour and
     * offset.
     * The box behind is OneConfig's [hudBackground], so the painter draws none. The getters are
     * Compose state, so reading them in [Content] recomposes when they change.
     */
    private fun style(): LabelStyle = LabelStyle(
        if (font == Font.Poppins) LabelFont.POPPINS else LabelFont.MINECRAFT,
        when {
            !showShadow -> TextEffect.NONE
            fullShadow -> TextEffect.OUTLINE
            else -> TextEffect.SHADOW
        },
        shadowColor,
        shadowOffsetX,
        shadowOffsetY,
        /* vanillaShadow = */ true,
        textBold,
        textScale,
        /* background = */ false,
        /* backgroundArgb = */ 0,
        /* radius = */ 0f,
    )

    /** Not consulted in the HUD editor, where [preview] stands in for an empty list. */
    override fun shouldShow(): Boolean =
        RestaurantRusherConfig.modEnabled
            && RestaurantRusherConfig.showCustomerList
            && rows.isNotEmpty()
            && !Minecraft.getInstance().gui.hud.isHidden

    override fun showByDefault(): Boolean = true

    override fun deletable(): Boolean = false

    override fun multipleInstancesAllowed(): Boolean = false

    override fun defaultPosition(): Pair<Float, Float> = 10f to 60f

    @Composable
    override fun Content() {
        val list = rows.ifEmpty { preview(colours) }
        val style = style()
        val whoW = list.maxOf { MarkerPainter.textSize(it.who, style)[0] }
        val whatW = list.maxOf { MarkerPainter.textSize(it.what, style)[0] }
        val timeW = list.maxOf { MarkerPainter.textSize(it.time, style)[0] }
        val textH = MarkerPainter.textSize("Ag", style)[1]
        val line = maxOf(LINE * style.scale, textH + 2 * style.scale)
        val gap = GAP * style.scale
        val width = whoW + gap + whatW + gap + timeW
        val height = (list.size - 1) * line + textH
        NodeBox(hudBackground().padding(PolyInsets(padLeft, padTop, padRight, padBottom))) {
            NodeCanvas(PolyModifier.size(width, height)) { x, y, _, _ ->
                paint(this, x, y, list, whoW, whatW, timeW, gap, line, style)
            }
        }
    }

    companion object {
        const val ID = RestaurantRusherClient.MOD_ID + "_customers.json"

        /** Line height and column gap in Minecraft-font pixels, before the HUD's scale. */
        private const val LINE = 10f
        private const val GAP = 6f
        private const val DIM = 0xFFBBBBBB.toInt()

        /** Sample rows for the HUD editor, in the current colours. */
        private fun preview(colours: UrgencyColours) = listOf(
            Labels.Row("new", "waiting to order", "4s", colours.red()),
            Labels.Row("#7", "hot chocolate", "23s", colours.yellow()),
            Labels.Row("#8", "christmas pudding, roast potatoes", "96s", colours.green()),
        )

        private fun paint(
            ctx: RenderContext,
            x: Float,
            y: Float,
            list: List<Labels.Row>,
            whoW: Float,
            whatW: Float,
            timeW: Float,
            gap: Float,
            line: Float,
            style: LabelStyle,
        ) {
            var top = y
            for (row in list) {
                val colour = row.argb
                MarkerPainter.text(ctx, row.who, x, top, colour, style)
                MarkerPainter.text(ctx, row.what, x + whoW + gap, top, DIM, style)
                // Right-align the time column.
                val timeRight = x + whoW + gap + whatW + gap + timeW
                val tx = timeRight - MarkerPainter.textSize(row.time, style)[0]
                MarkerPainter.text(ctx, row.time, tx, top, colour, style)
                top += line
            }
        }
    }
}
