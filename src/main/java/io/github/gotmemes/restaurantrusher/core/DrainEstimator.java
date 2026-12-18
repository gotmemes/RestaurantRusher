package io.github.gotmemes.restaurantrusher.core;

import java.util.ArrayDeque;
import java.util.Iterator;

/**
 * Seconds left on one order card, from how fast its fill drains.
 *
 * <p>The drain speed depends on the dishes (about 1.2 s per px for tenders up to 3.4 s for a cake)
 * and on the patience at the order's speech bubble (40% in Food Fight). A card keeps its speed for
 * life, across stage lines. Cards of one dish also vary by about ±4%, so it is measured per card.
 * Two ways, best first:
 *
 * <ol>
 *   <li><b>Anchored</b> ({@link #setStart}): a card's timer starts when its customer's speech
 *       bubble shows and runs {@code track × rate}. In the readings, the drops put the start {@link
 *       #ANCHOR_LEAD} before the bubble is seen (−0.066 to +0.004 s on 94 cards). The fill drops to
 *       {@code f} when {@code f + 0.5} px are left, so a 1-px drop gives the rate: {@code (dropAt −
 *       start) / (track − f − 0.5)}, the smallest over the last {@link #ANCHOR_DROPS} drops. The
 *       deadline is {@code start + track × rate}. Its error is the start's jitter times {@code
 *       track / (track − f − 0.5)}, so it shrinks with each drop.
 *   <li><b>Windowed</b>, for cards whose start wasn't seen (the mod started mid-round) or whose
 *       anchor didn't fit: rate = time between the oldest and the newest of the last {@link
 *       #WINDOW_DROPS} 1-px drops, divided by the px dropped.
 * </ol>
 *
 * <p>Until either has a measurement, a provisional rate is used: first the dishes' timer ({@link
 * DishTimers}, scaled by the stage's patience) spread over the track, later the last rate measured
 * before {@link #remeasure()} (a fill cut). {@link #settled()} says when the deadline is known to
 * about a second, so the countdown can stay hidden instead of showing a number that jumps.
 *
 * <p>The fill is the time left rounded to the nearest px: all recorded expiries (Diner and Pizza)
 * came 0.47–0.50 px after the fill dropped to 0. So right after the fill drops to {@code f}, {@code
 * (f + 0.5) × rate} seconds are left, and while it still shows {@code f} at least {@code (f − 0.5)
 * × rate} are.
 *
 * <p>A reading can come late (the bar stalls in a lag and catches up) but never early. A 1-px drop
 * well after it was due is not timed. A fill that drops more px than the time since the last
 * reading explains (a fill cut, not a drain) or that grows is treated as a new card that keeps the
 * current rate. A lag spike's multi-px drop fits the elapsed time and counts as drain, but is not
 * timed.
 */
public final class DrainEstimator {

  // Sanity bounds on a measured rate (s per px); the recordings saw 1.2–3.4, Food Fight 1.33.
  static final double MIN_RATE = 0.3;
  static final double MAX_RATE = 6.0;

  /** How many recent 1-px drops the rate is measured over. */
  static final int WINDOW_DROPS = 6;

  /** Px a reading may drop beyond what the elapsed time explains before it counts as a cut. */
  static final int JUMP_SLACK_PX = 2;

  /** How long before the speech bubble is seen the timer starts, on average. */
  static final double ANCHOR_LEAD = 0.03;

  /**
   * How far the start and a drop together may be off, in seconds. The bot's recordings (packet
   * stamps) needed 0.035; a live client sees both at the end of a client tick, so one tick (0.05):
   * that waits about one more drop on the biggest cards, and keeps the first number within 1 s on
   * the 12 Dec live rounds.
   */
  static final double ANCHOR_JITTER = 0.05;

  /**
   * How long after its bubble a 1-dish card first shows; each further dish adds {@link
   * #CARD_SHOW_PER_DISH} (2.65 / 3.25 / 3.85 s, on every recorded card).
   */
  static final double CARD_SHOW_DELAY = 2.65;

  static final double CARD_SHOW_PER_DISH = 0.6;

  /**
   * The card's own start estimate is only trusted this far before the bubble's: further means the
   * card is not this seat's.
   */
  static final double CARD_START_WINDOW = 0.5;

  /** The deadline error {@link #settled()} accepts, in seconds. */
  static final double SHOW_TOLERANCE = 1.0;

  /**
   * A 1-px drop this much later than its predicted time was a stalled bar (or a client lag)
   * catching up, and isn't timed. 0.25 on the bot's recordings; 0.15 since a live 0.22 s stall
   * moved one 12 Dec card's first number by +3.8 s.
   */
  static final double LATE_TOLERANCE = 0.15;

  /**
   * How many of the latest timed drops the anchored rate looks at; it takes the smallest rate they
   * give. A reading is never early, so a drop seen late (a client tick, or a lag under {@link
   * #LATE_TOLERANCE}) gives too high a rate; its neighbour corrects it. On the 14 Dec live Bakery
   * rounds single drops 0.07–0.11 s late moved 3-dish deadlines by +1.4 s and +1.8 s; with 2 every
   * first number in the 12 recordings is within −0.74..+0.97 s. 3 over-corrects when the start was
   * seen a little late (one card −1.2 s).
   */
  static final int ANCHOR_DROPS = 2;

  /** Late drops in a row after which the prediction, not the bar, is taken to be wrong. */
  static final int MAX_LATE_DROPS = 2;

  /** Px the first reading may differ from what the anchored rate predicts for it. */
  static final double ANCHOR_SLACK_PX = 1.0;

  /** Px of timed drain after which the anchor is checked against the card's own rate. */
  static final int ANCHOR_CHECK_PX = 10;

  /** Seconds the anchored and the measured deadline may differ before the anchor is dropped. */
  static final double ANCHOR_DISAGREE = 3.0;

  /** Track width of a 1-dish card, assumed when a card's track was not read. */
  private static final int ONE_DISH_TRACK_PX = 36;

  private final int track;
  private double provisionalRate;
  private int fill = -1;
  private double firstSeenAt = Double.NaN;
  private double lastDropAt = Double.NaN;
  private double lastSeenAt = Double.NaN;
  private int lateDrops;

  // The first reading of the card, to check an anchor against.
  private double cardSeenAt = Double.NaN;
  private int cardSeenFill;

  /** When the card's timer started, or NaN when unknown or no longer valid. */
  private double startAt = Double.NaN;

  /** An anchor was dropped (wrong, or the timer may have changed speed): don't take another. */
  private boolean anchorRefused;

  /** Whether the rate has ever been measured from this card's own drops. */
  private boolean measured;

  // The first and latest timed 1-px drop since the card appeared, a fill cut or a stage change:
  // the whole-life rate that DishTimers learns from.
  private double firstTimedAt = Double.NaN;
  private int firstTimedFill;
  private double lastTimedAt = Double.NaN;
  private int lastTimedFill;

  /** Recent drops as {time, fill}, oldest first; at most {@code WINDOW_DROPS + 1} points. */
  private final ArrayDeque<double[]> drops = new ArrayDeque<>();

  /** A 1-dish card's estimator. */
  public DrainEstimator(double defaultRate) {
    this(defaultRate, ONE_DISH_TRACK_PX);
  }

  public DrainEstimator(double defaultRate, int track) {
    this.provisionalRate = defaultRate;
    this.track = track;
  }

  /** A card whose full timer is expected to be {@code fullSeconds}, spread over its track. */
  public static DrainEstimator forCard(OrderCard card, double fullSeconds) {
    int track = trackOf(card);
    return new DrainEstimator(fullSeconds / track, track);
  }

  /** The card's track width, or a 1-dish card's when the track was not read. */
  public static int trackOf(OrderCard card) {
    return card.trackPx() > 0 ? card.trackPx() : ONE_DISH_TRACK_PX;
  }

  /**
   * When the card's customer's speech bubble was first seen, which starts its timer. Only the first
   * call counts, and none after the anchor was dropped.
   *
   * <p>The card itself shows a fixed time after the bubble ({@link #cardShowDelay}), so its first
   * sighting is a second estimate of the bubble. A live client sees both only late (at the end of a
   * client tick, later still in a lag: one recorded bubble was seen 0.3 s late, which moved its
   * first number by 4 s), never early, so the earlier of the two is used.
   */
  public void setStart(double speechAt) {
    if (!anchorRefused && Double.isNaN(startAt) && !Double.isNaN(speechAt)) {
      double bubble = speechAt;
      if (!Double.isNaN(cardSeenAt)) {
        double fromCard = cardSeenAt - cardShowDelay(track);
        if (fromCard < bubble && fromCard > bubble - CARD_START_WINDOW) {
          bubble = fromCard;
        }
      }
      startAt = bubble - ANCHOR_LEAD;
      checkAnchor();
    }
  }

  /** How long after its bubble a card with this track first shows (36/71/106 px: 1/2/3 dishes). */
  static double cardShowDelay(int trackPx) {
    int dishes = Math.max(1, (trackPx + 1) / 35);
    return CARD_SHOW_DELAY + CARD_SHOW_PER_DISH * (dishes - 1);
  }

  /** Whether the card's timer start is known and still trusted. */
  public boolean anchored() {
    return !Double.isNaN(startAt);
  }

  /** Records the card's fill as read at {@code now}; call it on every tick the card is seen. */
  public void observe(double now, int fillPx) {
    double prevSeenAt = lastSeenAt;
    lastSeenAt = now;
    if (fill < 0) {
      fill = fillPx;
      firstSeenAt = now;
      cardSeenAt = now;
      cardSeenFill = fillPx;
      return;
    }
    if (fillPx < fill) {
      int dropped = fill - fillPx;
      double due = dueAt(fillPx);
      if (dropped > (now - prevSeenAt) / rate() + JUMP_SLACK_PX) {
        reseed(now); // a fill cut: no px boundary to time from
      } else if (dropped > 1) {
        // Drain, but readings were missed (lag, hidden bar), so this is not when a px ended. The
        // window keeps its timed drops; the estimate assumes mid-px until the next 1-px drop.
        lastDropAt = Double.NaN;
        firstSeenAt = now;
      } else if (now - due > LATE_TOLERANCE && lateDrops < MAX_LATE_DROPS) {
        // The bar stalled and caught up: the px ended when it was due, not now.
        lateDrops++;
        lastDropAt = due;
      } else {
        lateDrops = 0;
        timed(now, fillPx);
      }
    } else if (fillPx > fill) {
      reseed(now); // a timer never refills; if it does, start measuring again
    }
    fill = fillPx;
  }

  private void timed(double now, int fillPx) {
    lastDropAt = now;
    if (Double.isNaN(firstTimedAt)) {
      firstTimedAt = now;
      firstTimedFill = fillPx;
    }
    lastTimedAt = now;
    lastTimedFill = fillPx;
    drops.addLast(new double[] {now, fillPx});
    if (drops.size() > WINDOW_DROPS + 1) {
      drops.removeFirst();
    }
    if (drops.size() >= 2) {
      measured = true;
    }
    checkAnchor();
  }

  /** When the fill should drop to {@code f} at the measured rate; NaN before it is measured. */
  private double dueAt(int f) {
    if (!Double.isNaN(anchoredRate())) {
      return startAt + (track - f - 0.5) * rate();
    }
    if (!Double.isNaN(windowRate())) {
      return lastTimedAt + (lastTimedFill - f) * rate();
    }
    return Double.NaN;
  }

  /** Drops the anchor if the drops don't fit it: it belonged to another seat, or none. */
  private void checkAnchor() {
    if (!anchored() || Double.isNaN(lastTimedAt)) {
      return;
    }
    double r = anchoredRate();
    boolean fits = r >= MIN_RATE && r <= MAX_RATE;
    if (fits && !Double.isNaN(cardSeenAt)) {
      double pxLeftThen = track - (cardSeenAt - startAt) / r;
      fits = Math.abs(pxLeftThen - cardSeenFill) <= 0.5 + ANCHOR_SLACK_PX;
    }
    if (fits && measuredPx() >= ANCHOR_CHECK_PX) {
      double own = lastTimedAt + (lastTimedFill + 0.5) * measuredRate();
      fits = Math.abs(startAt + track * r - own) <= ANCHOR_DISAGREE;
    }
    if (!fits) {
      dropAnchor();
    }
  }

  private void dropAnchor() {
    startAt = Double.NaN;
    anchorRefused = true;
  }

  /**
   * Measures the rate again from the next drops (after a fill cut): drops before may not fit, and
   * the timer start no longer predicts the deadline. Until two drops are seen, the current rate
   * stays.
   */
  public void remeasure() {
    provisionalRate = rate();
    drops.clear();
    firstTimedAt = Double.NaN;
    lastTimedAt = Double.NaN;
    dropAnchor();
  }

  private void reseed(double now) {
    remeasure();
    firstSeenAt = now;
    lastDropAt = Double.NaN;
  }

  /**
   * Seconds per px: anchored once a drop has been seen, else measured over recent drops once two
   * have been seen, else provisional.
   */
  public double rate() {
    double r = anchoredRate();
    if (!Double.isNaN(r)) {
      return r;
    }
    r = windowRate();
    return Double.isNaN(r) ? provisionalRate : r;
  }

  /**
   * The rate from the timer start and the latest {@link #ANCHOR_DROPS} timed drops, whichever is
   * smallest; NaN without a start and a timed drop.
   */
  public double anchoredRate() {
    if (!anchored() || Double.isNaN(lastTimedAt)) {
      return Double.NaN;
    }
    double best = Double.POSITIVE_INFINITY;
    Iterator<double[]> newestFirst = drops.descendingIterator();
    for (int i = 0; i < ANCHOR_DROPS && newestFirst.hasNext(); i++) {
      double[] d = newestFirst.next();
      best = Math.min(best, (d[0] - startAt) / (track - d[1] - 0.5));
    }
    return best;
  }

  private double windowRate() {
    if (drops.size() >= 2) {
      double[] oldest = drops.peekFirst();
      double[] newest = drops.peekLast();
      if (newest[0] > oldest[0] && oldest[1] > newest[1]) {
        double m = (newest[0] - oldest[0]) / (oldest[1] - newest[1]);
        return Math.max(MIN_RATE, Math.min(MAX_RATE, m));
      }
    }
    return Double.NaN;
  }

  /**
   * How far off the anchored deadline may be: the start's jitter, scaled by how far the latest drop
   * is extrapolated. Infinite before an anchored drop.
   */
  public double uncertainty() {
    if (Double.isNaN(anchoredRate())) {
      return Double.POSITIVE_INFINITY;
    }
    return ANCHOR_JITTER * track / (track - lastTimedFill - 0.5);
  }

  /**
   * Whether the deadline is known well enough to show: anchored, once {@link #uncertainty()} is
   * within {@link #SHOW_TOLERANCE} (the first drop on a 1-dish card, about the third on a 3-dish
   * one); else once two drops have been timed. It stays true after a fill cut, which keeps the
   * measured rate.
   */
  public boolean settled() {
    if (anchored()) {
      return uncertainty() <= SHOW_TOLERANCE;
    }
    return measured;
  }

  public double lastSeenAt() {
    return lastSeenAt;
  }

  /** Px between the first and the latest timed drop: how much drain {@link #measuredRate} spans. */
  public int measuredPx() {
    return Double.isNaN(firstTimedAt) ? 0 : firstTimedFill - lastTimedFill;
  }

  /** Seconds per px over {@link #measuredPx}, unclamped; NaN before two timed drops. */
  public double measuredRate() {
    int px = measuredPx();
    return px > 0 ? (lastTimedAt - firstTimedAt) / px : Double.NaN;
  }

  /** Estimated seconds left at {@code now}. */
  public double secondsLeft(double now) {
    double r = rate();
    double upper = (fill + 0.5) * r;
    if (anchored()) {
      // The start keeps time even while the bar stalls, so the fill only caps it.
      return Math.max(0, Math.min(upper, startAt + track * r - now));
    }
    if (fill <= 0) {
      return Double.isNaN(lastDropAt) ? 0 : Math.max(0, 0.5 * r - (now - lastDropAt));
    }
    double est =
        Double.isNaN(lastDropAt)
            ? fill * r - (now - firstSeenAt) // no drop seen yet: assume mid-px
            : upper - (now - lastDropAt);
    return Math.max(lowerBound(), Math.min(upper, est));
  }

  /**
   * The least time left while the fill still shows its current value; 0 when anchored, since a
   * stalled bar's fill guarantees nothing.
   */
  public double lowerBound() {
    return fill <= 0 || anchored() ? 0 : (fill - 0.5) * rate();
  }
}
