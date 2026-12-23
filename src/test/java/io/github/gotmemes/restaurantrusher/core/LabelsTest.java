package io.github.gotmemes.restaurantrusher.core;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import org.junit.jupiter.api.Test;

/** The urgency and "ordering" colours come from the colour pickers; unknown stays opaque white. */
class LabelsTest {

  private static final UrgencyColours PICKED =
      new UrgencyColours(0xFF112233, 0x80445566, 0xFF778899, 0xFFAABBCC);

  private static CustomerView waiting(double alertAt) {
    return new CustomerView(
        1,
        0,
        0,
        0,
        Phase.WAITING,
        -1,
        List.of(),
        alertAt,
        0,
        Double.NaN,
        0,
        false,
        null,
        null,
        Double.NaN);
  }

  private static CustomerView ordered(Urgency card) {
    return new CustomerView(
        1,
        0,
        0,
        0,
        Phase.ORDERED,
        7,
        List.of(Dish.HOT_CHOCOLATE),
        Double.NaN,
        0,
        20,
        0,
        true,
        card,
        null,
        0.5);
  }

  @Test
  void colourPickersColourEachUrgency() {
    assertEquals(0xFF112233, Labels.argb(waiting(0), 1, PICKED)); // 29 s left: green
    assertEquals(0x80445566, Labels.argb(waiting(0), 20, PICKED)); // 10 s left: yellow, alpha kept
    assertEquals(0xFF778899, Labels.argb(waiting(0), 27, PICKED)); // 3 s left: red
    assertEquals(0xFF778899, Labels.argb(ordered(Urgency.RED), 0, PICKED));
    assertEquals(
        UrgencyColours.DEFAULT.yellow(),
        Labels.argb(ordered(Urgency.YELLOW), 0, UrgencyColours.DEFAULT));
  }

  @Test
  void orderingHasItsColourAndUnknownIsWhite() {
    CustomerView ordering =
        new CustomerView(
            1,
            0,
            0,
            0,
            Phase.ORDERING,
            -1,
            List.of(),
            Double.NaN,
            0,
            Double.NaN,
            0,
            false,
            null,
            null,
            Double.NaN);
    assertEquals(0xFFAABBCC, Labels.argb(ordering, 0, PICKED));
    assertEquals(0xFFFFFFFF, Labels.argb(waiting(Double.NaN), 0, PICKED));
  }

  @Test
  void defaultsAreTheCardColours() {
    assertEquals(0xFF5AC846, UrgencyColours.DEFAULT.green());
    assertEquals(0xFFF0C828, UrgencyColours.DEFAULT.yellow());
    assertEquals(0xFFE63C28, UrgencyColours.DEFAULT.red());
  }
}
