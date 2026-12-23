package io.github.gotmemes.restaurantrusher.core;

import java.util.ArrayList;
import java.util.List;

/**
 * Reads the finished dishes on a plate from its items' {@code rr:} model names, bottom to top. A
 * burger is a stack ({@code bun_bottom}, patty, lettuce and cheese in either order, {@code
 * bun_top}); every other dish is one item.
 */
public final class PlateParser {

  private static final String PLATE = "plate";

  private PlateParser() {}

  /**
   * The dishes, or an empty list if there is no plate or anything on it is not a finished dish: an
   * order is only served whole, so a partly read plate must not match one.
   */
  public static List<Dish> dishes(List<String> models) {
    if (!models.contains(PLATE)) {
      return List.of();
    }
    List<Dish> dishes = new ArrayList<>();
    List<String> burger = null;
    for (String model : models) {
      if (model.equals(PLATE)) {
        continue;
      }
      if (burger != null) {
        if (model.equals("bun_top")) {
          Dish dish = burger(burger);
          if (dish == null) {
            return List.of();
          }
          dishes.add(dish);
          burger = null;
        } else {
          burger.add(model);
        }
      } else if (model.equals("bun_bottom")) {
        burger = new ArrayList<>();
      } else {
        Dish dish = single(model);
        if (dish == null) {
          return List.of();
        }
        dishes.add(dish);
      }
    }
    return burger == null ? List.copyOf(dishes) : List.of();
  }

  private static Dish burger(List<String> filling) {
    List<String> toppings = new ArrayList<>(filling);
    boolean beef = toppings.remove("beef_patty_cooked");
    boolean chicken = toppings.remove("chicken_patty_cooked");
    boolean lettuce = toppings.remove("lettuce_sliced");
    boolean cheese = toppings.remove("cheese");
    if (beef == chicken || !toppings.isEmpty()) {
      return null;
    }
    if (lettuce && cheese) {
      return beef ? Dish.BURGER_LETTUCE_CHEESE : Dish.CHICKEN_BURGER_LETTUCE_CHEESE;
    }
    if (lettuce) {
      return beef ? Dish.BURGER_LETTUCE : Dish.CHICKEN_BURGER_LETTUCE;
    }
    if (cheese) {
      return beef ? Dish.BURGER_CHEESE : Dish.CHICKEN_BURGER_CHEESE;
    }
    return beef ? Dish.BURGER : Dish.CHICKEN_BURGER;
  }

  private static Dish single(String model) {
    return switch (model) {
      case "restaurant_fries" -> Dish.FRIES;
      case "onion_rings" -> Dish.ONION_RINGS;
      case "chicken_tenders" -> Dish.CHICKEN_TENDERS;
      case "cake_slice_chocolate" -> Dish.CHOCOLATE_CAKE;
      case "cake_slice_carrot" -> Dish.CARROT_CAKE;
      case "cake_slice_vanilla" -> Dish.VANILLA_CAKE;
      case "cake_slice_strawberry" -> Dish.STRAWBERRY_CAKE;
      case "donut_chocolate" -> Dish.CHOCOLATE_DONUT;
      case "donut_vanilla" -> Dish.VANILLA_DONUT;
      case "donut_strawberry" -> Dish.STRAWBERRY_DONUT;
      case "pizza_slice_pepperoni" -> Dish.PIZZA_PEPPERONI;
      case "pizza_slice_mushroom" -> Dish.PIZZA_MUSHROOM;
      case "pizza_slice_onion" -> Dish.PIZZA_ONION;
      case "pizza_slice_pepperoni_mushroom" -> Dish.PIZZA_PEPPERONI_MUSHROOM;
      case "pizza_slice_pepperoni_onion" -> Dish.PIZZA_PEPPERONI_ONION;
      case "pizza_slice_mushroom_onion" -> Dish.PIZZA_MUSHROOM_ONION;
      case "pizza_slice_pepperoni_mushroom_onion" -> Dish.PIZZA_PEPPERONI_MUSHROOM_ONION;
      case "gelato_vanilla" -> Dish.VANILLA_GELATO;
      case "gelato_chocolate" -> Dish.CHOCOLATE_GELATO;
      case "gelato_strawberry" -> Dish.STRAWBERRY_GELATO;
      case "gingerbread_cookie" -> Dish.GINGERBREAD_MAN;
      case "pudding_slice" -> Dish.CHRISTMAS_PUDDING;
      case "hot_chocolate" -> Dish.HOT_CHOCOLATE;
      case "turkey_slice" -> Dish.ROAST_TURKEY;
      case "roast_potatoes" -> Dish.ROAST_POTATOES;
      default -> null;
    };
  }
}
