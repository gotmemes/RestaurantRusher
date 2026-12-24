package io.github.gotmemes.restaurantrusher.core;

import java.util.Comparator;
import java.util.List;

/**
 * An immutable view of one waiting customer, as the renderers see it. Time-dependent values are
 * computed for any {@code now}, so labels count down every frame between tracker ticks.
 *
 * @param seatId stable id for this customer while seated
 * @param x seat indicator x (with {@code y}, {@code z}: where the arrow points)
 * @param y seat indicator y
 * @param z seat indicator z
 * @param phase {@link Phase#WAITING}, {@link Phase#ORDERING} or {@link Phase#ORDERED}
 * @param number the order number, or -1 if not known (not ordered yet, or seen mid-round with no
 *     tag read)
 * @param dishes from the order card, empty until it is read
 * @param alertAt when the alert showed; NaN if it was already showing when first seen
 * @param snapshotTime tracker time this view was taken
 * @param orderLeftAtSnapshot seconds left on the order card at {@code snapshotTime}, or NaN
 * @param orderLeftFloor least seconds left while the card still shows its current fill
 * @param orderSettled whether the card's drain rate has been measured; until then its seconds are a
 *     guess from the dishes, good for sorting but not to show
 * @param cardUrgency the card fill's colour, or {@code null}
 * @param mood the mood icon shown, or {@code null}
 * @param fraction fill / track of the card, or NaN
 */
public record CustomerView(
    int seatId,
    double x,
    double y,
    double z,
    Phase phase,
    int number,
    List<Dish> dishes,
    double alertAt,
    double snapshotTime,
    double orderLeftAtSnapshot,
    double orderLeftFloor,
    boolean orderSettled,
    Urgency cardUrgency,
    IndicatorKind mood,
    double fraction) {

  public CustomerView {
    dishes = List.copyOf(dishes);
  }

  /**
   * Seconds left: to take the order while {@link Phase#WAITING}, on the order card once {@link
   * Phase#ORDERED}. NaN when unknown, and while {@link Phase#ORDERING}.
   */
  public double secondsLeft(double now) {
    return switch (phase) {
      case WAITING ->
          Double.isNaN(alertAt)
              ? Double.NaN
              : Math.max(0, alertAt + CustomerTracker.TAKE_LIMIT_SECONDS - now);
      case ORDERED ->
          Double.isNaN(orderLeftAtSnapshot)
              ? Double.NaN
              : Math.max(orderLeftFloor, orderLeftAtSnapshot - (now - snapshotTime));
      default -> Double.NaN;
    };
  }

  /** Least time left at {@code now} first; unknown times last. */
  static Comparator<CustomerView> mostUrgentFirst(double now) {
    return Comparator.comparingDouble(
            (CustomerView c) -> {
              double s = c.secondsLeft(now);
              return Double.isNaN(s) ? Double.MAX_VALUE : s;
            })
        .thenComparingInt(CustomerView::seatId);
  }

  /** Colour class, or {@code null} for neutral (ordering, or nothing known yet). */
  public Urgency urgency(double now) {
    if (phase == Phase.WAITING) {
      double s = secondsLeft(now);
      return Double.isNaN(s) ? null : Urgency.forTakeCountdown(s);
    }
    if (phase == Phase.ORDERED) {
      if (cardUrgency != null) {
        return cardUrgency;
      }
      Urgency fromMood = Urgency.fromMood(mood);
      if (fromMood != null) {
        return fromMood;
      }
      return Double.isNaN(fraction) ? null : Urgency.fromFraction(fraction);
    }
    return null;
  }
}
