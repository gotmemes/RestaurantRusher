package io.github.gotmemes.restaurantrusher.game;

import io.github.gotmemes.restaurantrusher.RestaurantRusherClient;
import io.github.gotmemes.restaurantrusher.config.RestaurantRusherConfig;
import io.github.gotmemes.restaurantrusher.core.IndicatorKind;
import java.util.regex.Pattern;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;

/** Which of the game's own displays over customers the player chose not to see. */
public final class IndicatorHider {

  /** Only glyphs from the server's resource pack (private-use characters) and spaces. */
  private static final Pattern ICONS = Pattern.compile("[\\p{Co}\\s]+");

  private static final double BUBBLE_REACH = 1;

  private IndicatorHider() {}

  /** Whether {@code entity} is an indicator to leave undrawn. Only in Restaurant Rush. */
  public static boolean hides(Entity entity) {
    if (!(entity instanceof Display)
        || !RestaurantRusherConfig.modEnabled
        || !RestaurantRusherClient.tracker().inRestaurantRush()) {
      return false;
    }
    IndicatorKind kind = IndicatorScanner.kindOf(entity);
    if (kind != null) {
      return RestaurantRusherConfig.hidesIndicator(kind);
    }
    return RestaurantRusherConfig.hideBubbles
        && entity instanceof Display.TextDisplay t
        && ICONS.matcher(IndicatorScanner.text(t)).matches()
        && besideBubble(t);
  }

  /**
   * The dishes in a bubble are their own displays, and stations use some of the same glyphs, so
   * only the bubble next to them tells them apart. It counts while scaled to 0 too: the dishes may
   * still be shrinking then.
   */
  private static boolean besideBubble(Display.TextDisplay t) {
    return !t.level()
        .getEntitiesOfClass(
            Display.class,
            t.getBoundingBox().inflate(BUBBLE_REACH),
            d -> IndicatorScanner.kindOf(d) == IndicatorKind.SPEECH)
        .isEmpty();
  }
}
