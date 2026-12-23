package io.github.gotmemes.restaurantrusher.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class PlateMatchTest {

  private static CustomerView customer(int seat, Phase phase, double left, Dish... dishes) {
    return new CustomerView(
        seat, 0, 0, 0, phase, seat, List.of(dishes), Double.NaN, 0, left, 0, true, null, null, 0.5);
  }

  private static CustomerView ordered(int seat, double left, Dish... dishes) {
    return customer(seat, Phase.ORDERED, left, dishes);
  }

  @Test
  void leastTimeLeftIsTheUrgentOne() {
    List<CustomerView> customers =
        List.of(
            ordered(1, Double.NaN, Dish.FRIES),
            ordered(2, 40, Dish.FRIES),
            ordered(3, 12, Dish.FRIES),
            ordered(4, 3, Dish.BURGER));
    PlateMatch match = PlateMatch.of(customers, 0, List.of(Dish.FRIES));
    assertEquals(Set.of(1, 2, 3), match.seatIds());
    assertEquals(3, match.urgentSeatId());
    assertFalse(match.excludes(customers.get(1)));
    assertTrue(match.excludes(customers.get(3)));
  }

  @Test
  void onlyTheWholeOrderInAnySequence() {
    List<CustomerView> customers =
        List.of(
            ordered(1, 5, Dish.BURGER, Dish.FRIES),
            ordered(2, 5, Dish.FRIES),
            ordered(3, 5, Dish.FRIES, Dish.FRIES));
    assertEquals(
        Set.of(1), PlateMatch.of(customers, 0, List.of(Dish.FRIES, Dish.BURGER)).seatIds());
    assertEquals(Set.of(2), PlateMatch.of(customers, 0, List.of(Dish.FRIES)).seatIds());
    assertEquals(Set.of(3), PlateMatch.of(customers, 0, List.of(Dish.FRIES, Dish.FRIES)).seatIds());
  }

  @Test
  void noMatchLeavesEveryoneIn() {
    CustomerView waiting = customer(1, Phase.WAITING, 5);
    CustomerView unread = ordered(2, 5);
    List<CustomerView> customers = List.of(waiting, unread);
    assertEquals(PlateMatch.NONE, PlateMatch.of(customers, 0, List.of(Dish.FRIES)));
    assertEquals(PlateMatch.NONE, PlateMatch.of(customers, 0, List.of()));
    assertFalse(PlateMatch.NONE.excludes(waiting));
  }
}
