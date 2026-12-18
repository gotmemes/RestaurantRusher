package io.github.gotmemes.restaurantrusher.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class DishTimersTest {

  @Test
  void startsFromTheTable() {
    DishTimers t = new DishTimers();
    assertEquals(55, t.seconds(Dish.FRIES), 1e-9);
    assertEquals(119, t.seconds(Dish.CHOCOLATE_CAKE), 1e-9);
    assertEquals(
        119 + 88 + 88,
        t.fullSeconds(List.of(Dish.CARROT_CAKE, Dish.VANILLA_DONUT, Dish.STRAWBERRY_DONUT)),
        1e-9);
    assertEquals(
        80 + 128,
        t.fullSeconds(List.of(Dish.VANILLA_GELATO, Dish.PIZZA_PEPPERONI_MUSHROOM_ONION)),
        1e-9);
    assertEquals(Dish.UNKNOWN_SECONDS, t.fullSeconds(List.of()), 1e-9);
  }

  /** A recorded value counts as 3 cards, so one card moves it a quarter of the way. */
  @Test
  void oneCardBlendsWithTheTable() {
    DishTimers t = new DishTimers();
    assertTrue(t.learn(List.of(Dish.FRIES), 59));
    assertEquals(56, t.seconds(Dish.FRIES), 1e-9);
  }

  @Test
  void weightStopsGrowing() {
    DishTimers t = new DishTimers();
    for (int i = 0; i < 100; i++) {
      t.learn(List.of(Dish.FRIES), 55);
    }
    t.learn(List.of(Dish.FRIES), 55 + DishTimers.MAX_WEIGHT);
    assertEquals(56, t.seconds(Dish.FRIES), 1e-9, "a rebalance still moves it 1/20 per card");
  }

  @Test
  void cardsItCantSplitTeachNothing() {
    DishTimers t = new DishTimers();
    assertFalse(t.learn(List.of(Dish.CHOCOLATE_CAKE, Dish.CARROT_CAKE), 240), "two dishes");
    assertFalse(t.learn(List.of(Dish.VANILLA_DONUT, Dish.VANILLA_DONUT), 180));
    assertFalse(t.learn(List.of(Dish.CHOCOLATE_CAKE), 5), "out of range");
    assertFalse(t.learn(List.of(), 60));
    assertEquals(119, t.seconds(Dish.CHOCOLATE_CAKE), 1e-9);
    assertEquals(88, t.seconds(Dish.VANILLA_DONUT), 1e-9);
  }

  @Test
  void savesOnlyWhatWasLearned(@TempDir Path dir) throws Exception {
    Path file = dir.resolve("timers.properties");
    DishTimers t = new DishTimers();
    t.learn(List.of(Dish.CHOCOLATE_CAKE), 123);
    t.learn(List.of(Dish.FRIES), 59);
    t.save(file);
    String text = Files.readString(file);
    assertTrue(text.contains("CHOCOLATE_CAKE=120.00,4"), text);
    assertTrue(text.contains("FRIES=56.00,4"), text);
    assertFalse(text.contains("BURGER="), "untaught dishes keep following the table: " + text);

    DishTimers back = new DishTimers();
    back.load(file);
    assertEquals(120, back.seconds(Dish.CHOCOLATE_CAKE), 1e-9);
    assertEquals(56, back.seconds(Dish.FRIES), 1e-9);
    assertTrue(back.learn(List.of(Dish.FRIES), 61), "the saved weight carries on");
    assertEquals(57, back.seconds(Dish.FRIES), 1e-9);
  }

  @Test
  void badLinesAndMissingFilesKeepTheDefaults(@TempDir Path dir) throws Exception {
    DishTimers t = new DishTimers();
    t.load(dir.resolve("missing.properties"));
    Path file = dir.resolve("timers.properties");
    Files.writeString(file, "FRIES=abc\nBURGER=5,3\nNOT_A_DISH=60,1\nCARROT_CAKE=70\n");
    t.load(file);
    assertEquals(55, t.seconds(Dish.FRIES), 1e-9);
    assertEquals(70, t.seconds(Dish.BURGER), 1e-9, "5 s is out of range");
    assertEquals(70, t.seconds(Dish.CARROT_CAKE), 1e-9);
  }
}
