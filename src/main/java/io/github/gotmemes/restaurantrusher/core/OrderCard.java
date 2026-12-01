package io.github.gotmemes.restaurantrusher.core;

import java.util.List;

/**
 * One order card from the order boss bar.
 *
 * @param number the order number, or -1 if the card had no {@code #} digits
 * @param dishes dishes in card order (may be empty for dishes not in {@link Dish})
 * @param trackPx width of the timer track: 36, 71 or 106 px for 1, 2 or 3 dishes
 * @param fillPx coloured (time left) part of the track; 0 when the card is about to expire
 * @param fillColour RGB of the fill, or -1 when unknown (plain-text input, or fill 0)
 */
public record OrderCard(int number, List<Dish> dishes, int trackPx, int fillPx, int fillColour) {

  public OrderCard {
    dishes = List.copyOf(dishes);
  }

  /** The card's full timer if it drained at the dishes' default rates (several dishes: the sum). */
  public double defaultFullSeconds() {
    if (dishes.isEmpty()) {
      return Dish.UNKNOWN_SECONDS;
    }
    double sum = 0;
    for (Dish d : dishes) {
      sum += d.defaultSeconds;
    }
    return sum;
  }

  /** Fraction of the timer left, 0..1. */
  public double fraction() {
    return trackPx > 0 ? Math.min(1.0, fillPx / (double) trackPx) : 0;
  }
}
