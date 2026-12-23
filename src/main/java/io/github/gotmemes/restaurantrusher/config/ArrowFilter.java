package io.github.gotmemes.restaurantrusher.config;

import io.github.gotmemes.restaurantrusher.core.Urgency;
import java.util.Arrays;

/**
 * Which customers you can't see get an arrow: at the screen edge in third person, on the ring
 * around the crosshair in first person. One that fits any picked kind gets it. The components are
 * in the order of the {@code options} of {@link RestaurantRusherConfig#arrowsFor}.
 *
 * @param matching the plate you hold is their whole order
 */
public record ArrowFilter(boolean green, boolean yellow, boolean red, boolean matching) {

  private static final int KINDS = 4;

  /** From the multi-select's flags; missing ones count as not picked. */
  public static ArrowFilter of(boolean[] picked) {
    boolean[] p = Arrays.copyOf(picked, KINDS);
    return new ArrowFilter(p[0], p[1], p[2], p[3]);
  }

  /**
   * Whether a customer gets an arrow. One with no colour ({@code urgency} is {@code null}:
   * ordering, or the time is not known yet) does when every colour is picked.
   */
  public boolean shows(Urgency urgency, boolean matches) {
    if (matching && matches) {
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
    return green || yellow || red || matching;
  }
}
