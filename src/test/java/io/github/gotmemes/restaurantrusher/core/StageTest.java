package io.github.gotmemes.restaurantrusher.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;

class StageTest {

  private static final String HEATING_UP =
      "Game> ★ Heating Up! Customers are losing patience faster. Reach 30 orders to increase your"
          + " rewards!";
  private static final String FULL_HOUSE =
      "Game> ★★ Full House! The restaurant is packed! Customer patience is decreasing, payouts have"
          + " increased to +15%!";
  private static final String RUSH_HOUR =
      "Game> ★★★ Rush Hour has begun! Peak chaos has begun. Survive the rush for +30% rewards!";
  private static final String FOOD_FIGHT =
      "Game> ★★★★ FOOD FIGHT! Customers are at 40% patience, orders no longer earn time and every"
          + " lost customer costs more time. Close out the night for +50% rewards!";

  @Test
  void currentLines() {
    assertEquals(Stage.HEATING_UP, Stage.fromChat(HEATING_UP));
    assertEquals(Stage.FULL_HOUSE, Stage.fromChat(FULL_HOUSE));
    assertEquals(Stage.RUSH_HOUR, Stage.fromChat(RUSH_HOUR));
    assertEquals(Stage.FOOD_FIGHT, Stage.fromChat(FOOD_FIGHT));
  }

  /** The older wording, in the 19 Nov 2026 recordings and the Bakery console logs. */
  @Test
  void recordedLines() {
    assertEquals(
        Stage.HEATING_UP,
        Stage.fromChat("Game> Heating Up! Serves now give 90% time, failed orders cost 5s."));
    assertEquals(
        Stage.FULL_HOUSE,
        Stage.fromChat("Game> Full House! Serves now give 80% time, failed orders cost 10s."));
    assertEquals(
        Stage.RUSH_HOUR,
        Stage.fromChat(
            "Game> Rush Hour has begun! Serves now give 70% time, failed orders cost 15s."));
  }

  @Test
  void patienceComesFromTheLine() {
    assertEquals(0.4, Stage.FOOD_FIGHT.patienceFrom(FOOD_FIGHT), 1e-9);
    assertEquals(
        0.25,
        Stage.FOOD_FIGHT.patienceFrom("Game> FOOD FIGHT! Customers are at 25% patience"),
        1e-9);
    // "+15%" is a payout, not patience.
    assertEquals(Stage.FULL_HOUSE.patience, Stage.FULL_HOUSE.patienceFrom(FULL_HOUSE), 1e-9);
    assertEquals(0.4, Stage.FOOD_FIGHT.patienceFrom("Game> FOOD FIGHT!"), 1e-9);
  }

  @Test
  void otherLinesAreNotStages() {
    assertNull(Stage.fromChat("Game> Order #3 completed. +27 seconds"));
    assertNull(Stage.fromChat("Game - Restaurant Rush"));
    assertNull(Stage.fromChat("Steve: food fight!"));
    assertNull(Stage.fromChat("[Player] Game> FOOD FIGHT!"));
    assertNull(Stage.fromChat(null));
  }
}
