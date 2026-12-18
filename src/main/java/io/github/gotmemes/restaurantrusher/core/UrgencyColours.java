package io.github.gotmemes.restaurantrusher.core;

/**
 * The ARGB colour drawn for each {@link Urgency}, from the config's colour pickers.
 *
 * @param green plenty of time left
 * @param yellow running low (half the time or less)
 * @param red about to expire (15 % or less)
 */
public record UrgencyColours(int green, int yellow, int red) {

  /** The game's own card colours, opaque. */
  public static final UrgencyColours DEFAULT =
      new UrgencyColours(
          0xFF000000 | Urgency.GREEN.cardRgb,
          0xFF000000 | Urgency.YELLOW.cardRgb,
          0xFF000000 | Urgency.RED.cardRgb);

  /** The ARGB colour for {@code u}. */
  public int of(Urgency u) {
    return switch (u) {
      case GREEN -> green;
      case YELLOW -> yellow;
      case RED -> red;
    };
  }
}
