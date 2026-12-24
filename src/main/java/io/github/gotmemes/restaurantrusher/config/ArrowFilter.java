package io.github.gotmemes.restaurantrusher.config;

import io.github.gotmemes.restaurantrusher.core.Urgency;
import java.util.Arrays;

/**
 * Which customers are shown: those you can't see, as an arrow ({@link
 * RestaurantRusherConfig#arrowsFor}), and those the plate you hold doesn't match, as an arrow or a
 * label ({@link RestaurantRusherConfig#othersShown}). One that fits any picked kind is.
 *
 * @param matching the plate you hold is their whole order
 * @param waiting they are waiting to order
 */
public record ArrowFilter(
    boolean green, boolean yellow, boolean red, boolean matching, boolean waiting) {

  private static final int KINDS = 5;

  /** From the multi-select's flags; missing ones count as not picked. */
  public static ArrowFilter of(boolean[] picked) {
    boolean[] p = Arrays.copyOf(picked, KINDS);
    return new ArrowFilter(p[0], p[1], p[2], p[3], p[4]);
  }

  /** From the flags of {@link RestaurantRusherConfig#othersShown}, which has no matching orders. */
  public static ArrowFilter ofOthers(boolean[] picked) {
    boolean[] p = Arrays.copyOf(picked, KINDS - 1);
    return new ArrowFilter(p[0], p[1], p[2], false, p[3]);
  }

  /**
   * Whether a customer is shown. One with no colour ({@code urgency} is {@code null}: ordering, or
   * the time is not known yet) is when every colour is picked.
   */
  public boolean shows(Urgency urgency, boolean matches, boolean isWaiting) {
    if (matching && matches || waiting && isWaiting) {
      return true;
    }
    return switch (urgency) {
      case null -> green && yellow && red;
      case GREEN -> green;
      case YELLOW -> yellow;
      case RED -> red;
    };
  }

  /** Whether any kind is picked at all. */
  public boolean any() {
    return green || yellow || red || matching || waiting;
  }
}
