package io.github.gotmemes.restaurantrusher.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class DrainEstimatorTest {

  /** A card that really drains at {@code rate} s/px, with {@code left0} seconds left at t = 0. */
  private static int fillAt(double t, double rate, double left0) {
    double left = left0 - t;
    return left <= 0 ? 0 : (int) Math.ceil(left / rate - 1e-9);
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
    assertEquals(33.5 * 1.5, d.secondsLeft(0), 1e-9);
    d.observe(1.0, 33);
    assertEquals(1.5, d.rate(), 1e-9, "one drop gives no interval yet");
    assertEquals(33 * 1.5, d.secondsLeft(1.0), 1e-9);
  }

  @Test
  void neverBelowWhatTheFillGuarantees() {
    DrainEstimator d = new DrainEstimator(1.5);
    d.observe(0, 10);
    d.observe(1, 9);
    d.observe(2.5, 8);
    // Long without an update (lag): still at least (8 - 1) px worth.
    assertEquals(7 * 1.5, d.secondsLeft(100), 1e-9);
  }

  @Test
  void emptyFillMeansExpiring() {
    DrainEstimator d = new DrainEstimator(1.5);
    d.observe(0, 1);
    d.observe(1.5, 0);
    assertEquals(0, d.secondsLeft(1.6), 1e-9);
  }

  @Test
  void measuredRateIsClamped() {
    DrainEstimator d = new DrainEstimator(1.5);
    d.observe(0, 30);
    d.observe(0.01, 29);
    d.observe(0.02, 10);
    assertTrue(d.rate() >= DrainEstimator.MIN_RATE);
  }
}
