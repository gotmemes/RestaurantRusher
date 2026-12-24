package io.github.gotmemes.restaurantrusher.core;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import org.junit.jupiter.api.Test;

/** Stacks as carried in the 16 Dec (Diner, Bakery) and 22 Dec (Peppermint Parlor) recordings. */
class PlateParserTest {

  private static void reads(String models, Dish... dishes) {
    assertEquals(List.of(dishes), PlateParser.dishes(List.of(models.split(" "))), models);
  }

  @Test
  void singleItemDishes() {
    reads("plate hot_chocolate", Dish.HOT_CHOCOLATE);
    reads(
        "plate roast_potatoes turkey_slice hot_chocolate",
        Dish.ROAST_POTATOES,
        Dish.ROAST_TURKEY,
        Dish.HOT_CHOCOLATE);
    reads("plate pudding_slice", Dish.CHRISTMAS_PUDDING);
    reads(
        "plate donut_strawberry donut_vanilla donut_vanilla",
        Dish.STRAWBERRY_DONUT,
        Dish.VANILLA_DONUT,
        Dish.VANILLA_DONUT);
    reads(
        "plate chicken_tenders restaurant_fries onion_rings",
        Dish.CHICKEN_TENDERS,
        Dish.FRIES,
        Dish.ONION_RINGS);
  }

  @Test
  void burgersAreStacks() {
    reads("plate bun_bottom beef_patty_cooked bun_top", Dish.BURGER);
    reads(
        "plate bun_bottom beef_patty_cooked cheese lettuce_sliced bun_top",
        Dish.BURGER_LETTUCE_CHEESE);
    reads(
        "plate bun_bottom beef_patty_cooked lettuce_sliced cheese bun_top onion_rings",
        Dish.BURGER_LETTUCE_CHEESE,
        Dish.ONION_RINGS);
    reads(
        "plate bun_bottom chicken_patty_cooked cheese bun_top"
            + " bun_bottom chicken_patty_cooked bun_top",
        Dish.CHICKEN_BURGER_CHEESE,
        Dish.CHICKEN_BURGER);
  }

  @Test
  void nothingToServe() {
    reads("hot_chocolate"); // not on a plate yet
    reads("plate");
    reads("plate bun_bottom beef_patty_cooked");
    reads("plate bun_bottom bun_top");
    reads("plate restaurant_fries bun_bottom chicken_patty_cooked");
    reads("plate hot_chocolate something_new");
    assertEquals(List.of(), PlateParser.dishes(List.of()));
  }
}
