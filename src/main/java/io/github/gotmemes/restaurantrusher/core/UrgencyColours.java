package io.github.gotmemes.restaurantrusher.core;

/**
 * The ARGB colours drawn for each {@link Urgency} and while ordering, from the config's colour
 * pickers.
 *
 * @param green plenty of time left
 * @param yellow running low (half the time or less)
 * @param red about to expire (15% or less)
 * @param ordering the order is being taken, so no time is running
 */
public record UrgencyColours(int green, int yellow, int red, int ordering) {

  /** The game's own card colours and white, opaque. */
  public static final UrgencyColours DEFAULT =
      new UrgencyColours(
          0xFF000000 | Urgency.GREEN.cardRgb,
          0xFF000000 | Urgency.YELLOW.cardRgb,
          0xFF000000 | Urgency.RED.cardRgb,
          0xFFFFFFFF);

  /** The ARGB colour for {@code u}. */
  public int of(Urgency u) {
    return switch (u) {
      case GREEN -> green;
      case YELLOW -> yellow;
      case RED -> red;
    };
  }
}
