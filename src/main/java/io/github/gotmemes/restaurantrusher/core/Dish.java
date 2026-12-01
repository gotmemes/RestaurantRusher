package io.github.gotmemes.restaurantrusher.core;

/**
 * A dish as drawn on an order card: one glyph of font {@code rr:hud_left} per dish.
 *
 * <p>{@link #defaultSeconds} is the card's full timer for that dish, fitted from the recordings. A
 * card with several dishes gets the sum. Diner: tenders ~44 s, fries and onion rings ~55 s, burgers
 * ~70 s, +cheese ~72 s, +lettuce ~84 s. Boardwalk Pizza: gelato ~80 s, pizza ~100 s with 1 topping,
 * ~115 s with 2, ~128 s with 3. It is only a starting guess: {@link DrainEstimator} replaces it
 * with the rate it measures on the card. Bakery dishes were never timed, so they use {@link
 * #UNKNOWN_SECONDS}.
 *
 * <p>Last Updated:
 *
 * <ul>
 *   <li>Bakery: Needs updating
 *   <li>Boardwalk Pizza: 2026 Nov 30
 *   <li>Diner: 2026 Nov 19
 * </ul>
 */
public enum Dish {
  BURGER(0xE040, "burger", 70),
  BURGER_LETTUCE(0xE041, "burger+lettuce", 84),
  BURGER_CHEESE(0xE042, "burger+cheese", 72),
  BURGER_LETTUCE_CHEESE(0xE043, "burger+lettuce+cheese", 86),
  CHICKEN_BURGER(0xE044, "chicken burger", 70),
  CHICKEN_BURGER_LETTUCE(0xE045, "chicken burger+lettuce", 84),
  CHICKEN_BURGER_CHEESE(0xE046, "chicken burger+cheese", 72),
  CHICKEN_BURGER_LETTUCE_CHEESE(0xE047, "chicken burger+lettuce+cheese", 86),
  FRIES(0xE048, "fries", 55),
  ONION_RINGS(0xE049, "onion rings", 55),
  CHICKEN_TENDERS(0xE04A, "tenders", 44),
  CHOCOLATE_CAKE(0xE04B, "chocolate cake", Dish.UNKNOWN_SECONDS),
  CARROT_CAKE(0xE04C, "carrot cake", Dish.UNKNOWN_SECONDS),
  VANILLA_CAKE(0xE04D, "vanilla cake", Dish.UNKNOWN_SECONDS),
  STRAWBERRY_CAKE(0xE04E, "strawberry cake", Dish.UNKNOWN_SECONDS),
  CHOCOLATE_DONUT(0xE04F, "chocolate donut", Dish.UNKNOWN_SECONDS),
  VANILLA_DONUT(0xE050, "vanilla donut", Dish.UNKNOWN_SECONDS),
  STRAWBERRY_DONUT(0xE051, "strawberry donut", Dish.UNKNOWN_SECONDS),
  // Boardwalk Pizza: one glyph per topping combination; there is no plain cheese pizza order.
  PIZZA_PEPPERONI(0xE097, "pepperoni pizza", 100),
  PIZZA_MUSHROOM(0xE098, "mushroom pizza", 100),
  PIZZA_ONION(0xE099, "onion pizza", 100),
  PIZZA_PEPPERONI_MUSHROOM(0xE09A, "pepperoni+mushroom pizza", 115),
  PIZZA_PEPPERONI_ONION(0xE09B, "pepperoni+onion pizza", 115),
  PIZZA_MUSHROOM_ONION(0xE09C, "mushroom+onion pizza", 115),
  PIZZA_PEPPERONI_MUSHROOM_ONION(0xE09D, "pepperoni+mushroom+onion pizza", 128),
  VANILLA_GELATO(0xE0F3, "vanilla gelato", 80),
  CHOCOLATE_GELATO(0xE0F4, "chocolate gelato", 80),
  STRAWBERRY_GELATO(0xE0F5, "strawberry gelato", 80);

  /** Full timer assumed for dishes that were never timed. */
  public static final double UNKNOWN_SECONDS = 55;

  public final int glyph;
  public final String label;
  public final double defaultSeconds;

  Dish(int glyph, String label, double defaultSeconds) {
    this.glyph = glyph;
    this.label = label;
    this.defaultSeconds = defaultSeconds;
  }

  /** The dish for a card glyph, or {@code null} if the code point is not a dish. */
  public static Dish fromGlyph(int codePoint) {
    for (Dish d : values()) {
      if (d.glyph == codePoint) {
        return d;
      }
    }
    return null;
  }
}
