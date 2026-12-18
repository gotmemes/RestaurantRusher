package io.github.gotmemes.restaurantrusher.core;

/**
 * Seconds left on one order card, from how fast its fill drains.
 *
 * <p>The drain speed depends on the dishes (about 1.2 s per px for tenders up to 2.3 s for a burger
 * with lettuce), so it is measured per card: rate = time between the first and the latest 1-px
 * drop, divided by the px dropped. Until two drops have been seen, the dishes' default rate is
 * used.
 *
 * <p>The fill is the time left rounded up to whole px: a card expired about 0.4 s after its fill
 * reached 0. So right after the fill drops to {@code f}, about {@code f × rate} seconds are left,
 * and while it still shows {@code f} at least {@code (f − 1) × rate} are.
 */
public final class DrainEstimator {

  // Sanity bounds on a measured rate (s per px); the recordings saw 1.2–2.3.
  static final double MIN_RATE = 0.3;
  static final double MAX_RATE = 6.0;

  /** Track width of a 1-dish card, assumed when a card's track was not read. */
  private static final int ONE_DISH_TRACK_PX = 36;

  private final double defaultRate;
  private int fill = -1;
  private double firstSeenAt = Double.NaN;
  private double firstDropAt = Double.NaN;
  private int firstDropFill;
  private double lastDropAt = Double.NaN;
  private int lastDropFill;
  private double lastSeenAt = Double.NaN;

  public DrainEstimator(double defaultRate) {
    this.defaultRate = defaultRate;
  }

  /** A card whose full timer is expected to be {@code fullSeconds}, spread over its track. */
  public static DrainEstimator forCard(OrderCard card, double fullSeconds) {
    return new DrainEstimator(fullSeconds / trackOf(card));
  }

  /** The card's track width, or a 1-dish card's when the track was not read. */
  public static int trackOf(OrderCard card) {
    return card.trackPx() > 0 ? card.trackPx() : ONE_DISH_TRACK_PX;
  }

  /** Records the card's fill as read at {@code now}; call it on every tick the card is seen. */
  public void observe(double now, int fillPx) {
    lastSeenAt = now;
    if (fill < 0) {
      fill = fillPx;
      firstSeenAt = now;
      return;
    }
    if (fillPx < fill) {
      if (Double.isNaN(firstDropAt)) {
        firstDropAt = now;
        firstDropFill = fillPx;
      }
      lastDropAt = now;
      lastDropFill = fillPx;
    } else if (fillPx > fill) {
      // A timer never refills; if it does, start measuring again.
      firstSeenAt = now;
      firstDropAt = Double.NaN;
      lastDropAt = Double.NaN;
    }
    fill = fillPx;
  }

  /** Seconds per px: measured once two drops have been seen, else the dishes' default. */
  public double rate() {
    if (!Double.isNaN(firstDropAt) && lastDropAt > firstDropAt && firstDropFill > lastDropFill) {
      double measured = (lastDropAt - firstDropAt) / (firstDropFill - lastDropFill);
      return Math.max(MIN_RATE, Math.min(MAX_RATE, measured));
    }
    return defaultRate;
  }

  public double lastSeenAt() {
    return lastSeenAt;
  }

  /** Px between the first and the latest drop: how much drain {@link #measuredRate} spans. */
  public int measuredPx() {
    return Double.isNaN(firstDropAt) || Double.isNaN(lastDropAt) ? 0 : firstDropFill - lastDropFill;
  }

  /** Seconds per px over {@link #measuredPx}, unclamped; NaN before two drops. */
  public double measuredRate() {
    int px = measuredPx();
    return px > 0 ? (lastDropAt - firstDropAt) / px : Double.NaN;
  }

  /** Estimated seconds left at {@code now}, never below what the shown fill still guarantees. */
  public double secondsLeft(double now) {
    if (fill <= 0) {
      return 0;
    }
    double r = rate();
    double upper = fill * r;
    double est =
        Double.isNaN(lastDropAt)
            ? (fill - 0.5) * r - (now - firstSeenAt) // no drop seen yet: assume mid-px
            : upper - (now - lastDropAt);
    return Math.max(lowerBound(), Math.min(upper, est));
  }

  /** The least time left while the fill still shows its current value. */
  public double lowerBound() {
    return fill <= 0 ? 0 : (fill - 1) * rate();
  }
}
