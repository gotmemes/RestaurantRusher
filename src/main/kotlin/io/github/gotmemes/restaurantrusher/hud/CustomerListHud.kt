package io.github.gotmemes.restaurantrusher.hud

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.gotmemes.restaurantrusher.RestaurantRusherClient
import io.github.gotmemes.restaurantrusher.config.RestaurantRusherConfig
import io.github.gotmemes.restaurantrusher.core.Labels
import io.github.gotmemes.restaurantrusher.core.UrgencyColours
import net.minecraft.client.Minecraft
import org.polyfrost.compose.render.PolyColor
import org.polyfrost.oneconfig.api.config.v1.annotations.Switch
import org.polyfrost.oneconfig.api.hud.v1.Hud
import org.polyfrost.oneconfig.api.hud.v1.HudCellText
import org.polyfrost.oneconfig.api.hud.v1.TextRun
import org.polyfrost.oneconfig.api.ui.v1.ExperimentalOneConfigUiApi

/**
 * Every waiting customer as a OneConfig HUD, most urgent first:
 * `#7  burger+lettuce, fries  41s` or `new  waiting to order  23s`, in the urgency colours from
 * the mod's colour pickers.
 * Rows come from [Labels.rows] (pure Java, shared with the arrows). OneConfig lays out the text,
 * so every text option in its HUD editor applies, fonts the player added included.
 */
class CustomerListHud : Hud(ID, "Restaurant Rush Customers", Hud.Category.INFO) {

    private var rows by mutableStateOf<List<Labels.Row>>(emptyList())

    @Switch(
        title = "Override Shadow Colour",
        description = "For the Minecraft font's shadow. Off: Minecraft's own shadow colours, with " +
            "any changes other mods make to them. On: this HUD's shadow colour.",
    )
    var overrideShadowColour = false

    /** [overrideShadowColour] as Compose state, so [Content] follows it. */
    private var shadowOverridden by mutableStateOf(false)

    /** The colour pickers' values, so the HUD editor's preview rows follow them too. */
    private var colours by mutableStateOf(UrgencyColours.DEFAULT)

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
        val now = RestaurantRusherClient.now()
        val fresh = if (snap.active()) {
            Labels.rows(
                snap,
                now,
                RestaurantRusherConfig.showOrderSeconds,
                palette,
                RestaurantRusherConfig.highlight(RestaurantRusherClient.plateMatch(snap, now)),
            )
        } else {
            emptyList()
        }
        rows = fresh
        colours = palette
        shadowOverridden = overrideShadowColour
        return true
    }

    /** Not consulted in the HUD editor, where [preview] stands in for an empty list. */
    override fun shouldShow(): Boolean =
        RestaurantRusherConfig.modEnabled
            && rows.isNotEmpty()
            && !Minecraft.getInstance().gui.hud.isHidden

    override fun showByDefault(): Boolean = true

    override fun deletable(): Boolean = false

    override fun multipleInstancesAllowed(): Boolean = false

    override fun defaultPosition(): Pair<Float, Float> = 10f to 60f

    @OptIn(ExperimentalOneConfigUiApi::class)
    @Composable
    override fun Content() {
        val lines = rows.ifEmpty { preview(colours) }.map { row ->
            val colour = PolyColor(row.argb)
            listOf(
                listOf(TextRun(row.who + GAP, colour)),
                listOf(TextRun(row.what + GAP, DIM)),
                listOf(TextRun(row.time, colour)),
            )
        }
        VanillaTextBox(if (shadowOverridden) shadowPolyColor.argb else null) {
            HudCellText(lines, alignColumns = true)
        }
    }

    companion object {
        const val ID = RestaurantRusherClient.MOD_ID + "_customers.json"

        /** Between columns. */
        private const val GAP = "  "
        private val DIM = PolyColor(0xFFBBBBBB.toInt())

        /** Sample rows for the HUD editor, in the current colours. */
        private fun preview(colours: UrgencyColours) = listOf(
            Labels.Row("new", "waiting to order", "4s", colours.red()),
            Labels.Row("#7", "hot chocolate", "23s", colours.yellow()),
            Labels.Row("#8", "christmas pudding, roast potatoes", "96s", colours.green()),
        )
    }
}
