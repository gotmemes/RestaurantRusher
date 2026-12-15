package io.github.gotmemes.restaurantrusher.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

class DrainEstimatorTest {

  /**
   * A card that really drains at {@code rate} s/px, with {@code left0} seconds left at t = 0. The
   * fill is the time left rounded to the nearest px, as the game draws it.
   */
  private static int fillAt(double t, double rate, double left0) {
    double left = left0 - t;
    return left <= 0 ? 0 : fillOf(left / rate);
  }

  @Test
  void learnsTheRateFromDrops() {
    double rate = 1.22; // tenders
    double left0 = 41.0;
    DrainEstimator d = new DrainEstimator(70.0 / 36); // wrong default (burger) on purpose
    for (double t = 0; t <= 20; t += 0.05) {
      d.observe(t, fillAt(t, rate, left0));
    }
    assertEquals(rate, d.rate(), 0.05);
    double t = 20.0;
    assertEquals(left0 - t, d.secondsLeft(t), 1.0);
    // Counts down between bar updates, within what the shown fill allows.
    assertEquals(left0 - (t + 0.5), d.secondsLeft(t + 0.5), 1.3);
  }

  @Test
  void usesTheDefaultUntilTwoDrops() {
    DrainEstimator d = new DrainEstimator(1.5);
    d.observe(0, 34);
    assertEquals(1.5, d.rate(), 1e-9);
    assertEquals(34 * 1.5, d.secondsLeft(0), 1e-9, "no drop yet: mid-px");
    d.observe(1.0, 33);
    assertEquals(1.5, d.rate(), 1e-9, "one drop gives no interval yet");
    assertEquals(33.5 * 1.5, d.secondsLeft(1.0), 1e-9, "just dropped: half a px above the fill");
  }

  @Test
  void neverBelowWhatTheFillGuarantees() {
    DrainEstimator d = new DrainEstimator(1.5);
    d.observe(0, 10);
    d.observe(1, 9);
    d.observe(2.5, 8);
    // Long without an update (lag): still at least (8 - 0.5) px worth.
    assertEquals(7.5 * 1.5, d.secondsLeft(100), 1e-9);
  }

  @Test
  void emptyFillMeansExpiring() {
    DrainEstimator d = new DrainEstimator(1.5);
    d.observe(0, 1);
    d.observe(1.5, 0);
    // The card expires half a px after its fill reaches 0 (11 of 11 recorded expiries).
    assertEquals(0.5 * 1.5 - 0.1, d.secondsLeft(1.6), 1e-9);
    assertEquals(0, d.secondsLeft(2.4), 1e-9);
  }

  @Test
  void measuredRateIsClamped() {
    DrainEstimator d = new DrainEstimator(1.5);
    for (int i = 0; i <= 10; i++) {
      d.observe(i * 0.1, 30 - i); // 0.1 s/px: faster than any real card
    }
    assertEquals(DrainEstimator.MIN_RATE, d.rate(), 1e-9);
  }

  private static final double TICK = 0.05;

  /** Px left on a card with {@code p0} px at t = 0 that drains at r1 s/px, then at r2 from t1. */
  private static double pxLeft(double t, double p0, double r1, double t1, double r2) {
    return t < t1 ? p0 - t / r1 : p0 - t1 / r1 - (t - t1) / r2;
  }

  private static int fillOf(double px) {
    return px <= 0 ? 0 : Math.max(0, (int) Math.ceil(px - 0.5 - 1e-9));
  }

  /** The whole-life rate DishTimers learns from: first to latest timed drop. */
  @Test
  void measuresTheWholeLife() {
    double r = 2.5;
    DrainEstimator d = new DrainEstimator(55.0 / 36);
    for (double t = 0; t < 40; t += TICK) {
      d.observe(t, fillOf(35.3 - t / r));
    }
    assertTrue(d.measuredPx() >= 15, "px " + d.measuredPx());
    assertEquals(r, d.measuredRate(), 0.01);
    d.stageChanged();
    assertEquals(0, d.measuredPx(), "a stage change starts the measurement again");
  }

  @Test
  void stagePatienceScalesTheDefault() {
    OrderCard fries = new OrderCard(1, List.of(Dish.FRIES), 36, 36, -1);
    assertEquals(55.0 / 36, DrainEstimator.forCard(fries, 55).rate(), 1e-9);
    assertEquals(55.0 * 0.4 / 36, DrainEstimator.forCard(fries, 55 * 0.4).rate(), 1e-9);
  }

  /** Food Fight speeds up an open fries card 2.5×: two drops later the new rate is in use. */
  @Test
  void followsASpeedUpAfterAStageChange() {
    double r1 = 55.0 / 36;
    double r2 = r1 * 0.4;
    double p0 = 30.3;
    double t1 = 10.0;
    DrainEstimator d = new DrainEstimator(r1);
    double t = 0;
    for (; t < t1; t += TICK) {
      d.observe(t, fillOf(pxLeft(t, p0, r1, t1, r2)));
    }
    assertEquals(r1, d.rate(), 0.05 * r1);
    d.stageChanged();
    for (; t < t1 + 2 * r2 + 0.1; t += TICK) {
      d.observe(t, fillOf(pxLeft(t, p0, r1, t1, r2)));
    }
    assertEquals(r2, d.rate(), 0.1 * r2);
    double truth = pxLeft(t - TICK, p0, r1, t1, r2) * r2;
    assertEquals(truth, d.secondsLeft(t - TICK), r2);
  }

  /** The same speed-up with no stage line: the window catches up within its drops. */
  @Test
  void followsAnUnannouncedSpeedUp() {
    double r1 = 55.0 / 36;
    double r2 = r1 * 0.4;
    double p0 = 30.3;
    double t1 = 10.0;
    DrainEstimator d = new DrainEstimator(r1);
    double end = t1 + (DrainEstimator.WINDOW_DROPS + 1) * r2 + 0.1;
    for (double t = 0; t < end; t += TICK) {
      d.observe(t, fillOf(pxLeft(t, p0, r1, t1, r2)));
    }
    assertEquals(r2, d.rate(), 0.05 * r2);
  }

  /** A fill cut (30 -> 12 px in one reading) re-seeds; it is not a drain at 0.0x s/px. */
  @Test
  void fillCutKeepsTheRate() {
    double r = 1.5;
    DrainEstimator d = new DrainEstimator(70.0 / 36);
    double t = 0;
    for (; t < 15; t += TICK) {
      d.observe(t, fillOf(30.3 - t / r));
    }
    assertEquals(r, d.rate(), 0.05);
    double cutAt = t;
    double cutPx = 12.6;
    for (; t < cutAt + 6; t += TICK) {
      d.observe(t, fillOf(cutPx - (t - cutAt) / r));
    }
    assertEquals(r, d.rate(), 0.05);
    double last = t - TICK;
    assertEquals((cutPx - (last - cutAt) / r) * r, d.secondsLeft(last), r);
  }

  /** No readings for 6 s (lag, or the bar hidden): the 4-px drop is drain, not a cut. */
  @Test
  void lagSpikeCountsAsDrain() {
    double r = 1.5;
    DrainEstimator d = new DrainEstimator(r);
    double t = 0;
    for (; t < 15; t += TICK) {
      d.observe(t, fillOf(30.3 - t / r));
    }
    t += 6;
    d.observe(t, fillOf(30.3 - t / r));
    assertEquals(r, d.rate(), 0.05);
    assertEquals((30.3 - t / r) * r, d.secondsLeft(t), r);
  }

  /**
   * A card that really runs {@code rate} s/px on a {@code track} px track. Its timer starts at t =
   * 0, and the speech bubble is seen {@link DrainEstimator#ANCHOR_LEAD} later, at {@link #SEEN}.
   */
  private static int anchoredFill(double t, double rate, int track) {
    return fillOf(track - t / rate);
  }

  private static int anchoredFill(double t, double rate) {
    return anchoredFill(t, rate, 36);
  }

  private static final double SEEN = DrainEstimator.ANCHOR_LEAD;

  /** A fries card that runs 1.40 s/px (the table says 55 s, 1.53 s/px); it shows 2.65 s in. */
  @Test
  void anchorGivesTheRateAtTheFirstDrop() {
    double r = 1.40;
    DrainEstimator d = new DrainEstimator(55.0 / 36, 36);
    // At least 2.65 s after the bubble (its card can't be seen earlier), on the 0.05 s tick grid.
    double t = 2.70;
    d.observe(t, anchoredFill(t, r));
    d.setStart(SEEN);
    assertTrue(d.anchored());
    assertFalse(d.settled(), "no drop yet: the rate is still the table's");
    int first = anchoredFill(t, r);
    for (; anchoredFill(t, r) == first; t += TICK) {
      d.observe(t, anchoredFill(t, r));
      if (anchoredFill(t, r) == first) {
        assertFalse(d.settled());
      }
    }
    d.observe(t, anchoredFill(t, r));
    assertTrue(d.settled(), "one drop after the anchor");
    assertEquals(r, d.rate(), 0.02 * r);
    assertEquals(36 * r - t, d.secondsLeft(t), 0.15);
    // From there on it only counts down: no jump at the second drop or later.
    double prev = d.secondsLeft(t);
    for (t += TICK; t < 30; t += TICK) {
      d.observe(t, anchoredFill(t, r));
      double now = d.secondsLeft(t);
      assertEquals(36 * r - t, now, 0.15, "t " + t);
      assertTrue(now <= prev + 0.05, "jumped up at t " + t);
      prev = now;
    }
  }

  /**
   * A 3-dish card stretches the start's jitter over 106 px: it waits for more drops before its
   * deadline is good to a second.
   */
  @Test
  void threeDishCardSettlesAfterMoreDrops() {
    double r = 300.0 / 106;
    DrainEstimator d = new DrainEstimator(300.0 / 106, 106);
    d.setStart(SEEN);
    int drops = 0;
    int fill = -1;
    double t = 3.85;
    for (; !d.settled(); t += TICK) {
      int f = anchoredFill(t, r, 106);
      if (fill >= 0 && f < fill) {
        drops++;
      }
      fill = f;
      d.observe(t, f);
    }
    assertTrue(drops >= 2, "settled after " + drops + " drops");
    assertTrue(d.uncertainty() <= DrainEstimator.SHOW_TOLERANCE);
    assertEquals(300 - t + TICK, d.secondsLeft(t - TICK), DrainEstimator.SHOW_TOLERANCE);
  }

  /**
   * The bar stalls for 3 s and catches up: the late drop is not timed, the countdown keeps going
   * meanwhile instead of waiting on the stale fill, and nothing jumps.
   */
  @Test
  void stalledBarDoesNotMoveTheDeadline() {
    double r = 2.17;
    DrainEstimator d = new DrainEstimator(80.0 / 36, 36);
    d.setStart(SEEN);
    double stallFrom = 15;
    double stallTo = 18;
    double before = Double.NaN;
    for (double t = 2.65; t < 40; t += TICK) {
      double readAt = t >= stallFrom && t < stallTo ? stallFrom : t;
      d.observe(t, anchoredFill(readAt, r));
      double end = t + d.secondsLeft(t);
      if (t < stallFrom) {
        before = end;
      } else if (t < stallTo + 0.4) {
        // Through the stall and its late drop, the deadline doesn't move.
        assertEquals(before, end, 1e-6, "t " + t);
      }
      if (t > 10) {
        assertEquals(36 * r, end, 0.3, "t " + t);
      }
    }
  }

  /** Without an anchor, the rate needs two drops. */
  @Test
  void unanchoredSettlesAfterTwoDrops() {
    DrainEstimator d = new DrainEstimator(1.5);
    d.observe(0, 34);
    d.observe(1.0, 33);
    assertFalse(d.settled());
    d.observe(2.5, 32);
    assertTrue(d.settled());
    d.stageChanged();
    assertTrue(d.settled(), "a stage change keeps the measured rate");
  }

  /** A start 8 s off (another seat's bubble) doesn't fit the first reading: it is dropped. */
  @Test
  void wrongAnchorIsDropped() {
    double r = 1.40;
    DrainEstimator d = new DrainEstimator(55.0 / 36, 36);
    d.setStart(SEEN - 8);
    for (double t = 2.65; t < 20; t += TICK) {
      d.observe(t, anchoredFill(t, r));
    }
    assertFalse(d.anchored());
    assertEquals(r, d.rate(), 0.05 * r);
    assertEquals(36 * r - 19.95, d.secondsLeft(19.95), r);
    d.setStart(SEEN);
    assertFalse(d.anchored(), "a dropped anchor is not taken again");
  }

  /** A start 2 s off fits the first readings, but not the card's own rate 10 px later. */
  @Test
  void slightlyWrongAnchorIsDroppedOnceTheCardDisagrees() {
    double r = 1.40;
    DrainEstimator d = new DrainEstimator(55.0 / 36, 36);
    d.setStart(SEEN - 2);
    for (double t = 2.65; t < 25; t += TICK) {
      d.observe(t, anchoredFill(t, r));
    }
    assertFalse(d.anchored());
    assertEquals(r, d.rate(), 0.05 * r);
  }

  /** Food Fight may speed up an open card: its start no longer predicts the deadline. */
  @Test
  void stageChangeDropsTheAnchor() {
    double r = 1.40;
    DrainEstimator d = new DrainEstimator(55.0 / 36, 36);
    d.setStart(SEEN);
    for (double t = 2.65; t < 10; t += TICK) {
      d.observe(t, anchoredFill(t, r));
    }
    assertTrue(d.anchored());
    d.stageChanged();
    assertFalse(d.anchored());
    assertEquals(r, d.rate(), 0.02 * r, "the measured rate stays provisional");
  }
}
