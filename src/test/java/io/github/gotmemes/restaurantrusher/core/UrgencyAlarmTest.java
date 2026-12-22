package io.github.gotmemes.restaurantrusher.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * The urgency sound fires once per turn to red, never for a customer first seen red; the client
 * plays one sound a tick, however many are listed.
 */
class UrgencyAlarmTest {

  private static CustomerView ordered(int seat, Urgency card) {
    return new CustomerView(
        seat,
        0,
        0,
        0,
        Phase.ORDERED,
        seat,
        List.of(Dish.HOT_CHOCOLATE),
        Double.NaN,
        0,
        20,
        0,
        true,
        card,
        null,
        Double.NaN);
  }

  /** Waiting since {@code alertAt}: green until 15 s left, yellow until 4.5 s, then red. */
  private static CustomerView waiting(int seat, double alertAt) {
    return new CustomerView(
        seat,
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

  private static boolean fires(UrgencyAlarm alarm, List<CustomerView> customers, double now) {
    return !alarm.update(customers, now).isEmpty();
  }

  @Test
  void turningRedFiresOnce() {
    UrgencyAlarm alarm = new UrgencyAlarm();
    assertFalse(fires(alarm, List.of(ordered(1, Urgency.GREEN)), 0));
    assertFalse(fires(alarm, List.of(ordered(1, Urgency.YELLOW)), 0));
    assertTrue(fires(alarm, List.of(ordered(1, Urgency.RED)), 0));
    assertFalse(fires(alarm, List.of(ordered(1, Urgency.RED)), 0));
  }

  @Test
  void greenStraightToRedFires() {
    UrgencyAlarm alarm = new UrgencyAlarm();
    alarm.update(List.of(ordered(1, Urgency.GREEN)), 0);
    assertTrue(fires(alarm, List.of(ordered(1, Urgency.RED)), 0));
  }

  @Test
  void takeCountdownFiresAtFourAndAHalfSeconds() {
    UrgencyAlarm alarm = new UrgencyAlarm();
    CustomerView c = waiting(1, 0);
    assertFalse(fires(alarm, List.of(c), 1)); // 29 s left: green
    assertFalse(fires(alarm, List.of(c), 20)); // 10 s: yellow
    assertFalse(fires(alarm, List.of(c), 25.4)); // 4.6 s: still yellow
    assertTrue(fires(alarm, List.of(c), 25.6)); // 4.4 s: red
    assertFalse(fires(alarm, List.of(c), 29));
  }

  @Test
  void firstSeenRedIsSilent() {
    UrgencyAlarm alarm = new UrgencyAlarm();
    assertFalse(fires(alarm, List.of(ordered(1, Urgency.RED)), 0));
    assertFalse(fires(alarm, List.of(ordered(1, Urgency.RED)), 0));
  }

  @Test
  void neutralToRedIsSilent() {
    UrgencyAlarm alarm = new UrgencyAlarm();
    alarm.update(List.of(ordered(1, null)), 0);
    assertFalse(fires(alarm, List.of(ordered(1, Urgency.RED)), 0));
  }

  @Test
  void twoSeatsTurningRedTogetherAreBothListed() {
    UrgencyAlarm alarm = new UrgencyAlarm();
    alarm.update(List.of(ordered(1, Urgency.YELLOW), ordered(2, Urgency.GREEN)), 0);
    assertEquals(
        2, alarm.update(List.of(ordered(1, Urgency.RED), ordered(2, Urgency.RED)), 0).size());
  }

  @Test
  void aWaitingCustomerWhoseOrderLaterTurnsRedFiresAgain() {
    UrgencyAlarm alarm = new UrgencyAlarm();
    alarm.update(List.of(waiting(1, 0)), 20);
    assertTrue(fires(alarm, List.of(waiting(1, 0)), 26));
    alarm.update(List.of(ordered(1, Urgency.GREEN)), 27);
    assertTrue(fires(alarm, List.of(ordered(1, Urgency.RED)), 28));
  }

  @Test
  void aSeatThatLeavesStartsFresh() {
    UrgencyAlarm alarm = new UrgencyAlarm();
    alarm.update(List.of(ordered(1, Urgency.YELLOW)), 0);
    alarm.update(List.of(), 0);
    assertFalse(fires(alarm, List.of(ordered(1, Urgency.RED)), 0));
  }

  @Test
  void resetForgetsEverySeat() {
    UrgencyAlarm alarm = new UrgencyAlarm();
    alarm.update(List.of(ordered(1, Urgency.YELLOW)), 0);
    alarm.reset();
    assertFalse(fires(alarm, List.of(ordered(1, Urgency.RED)), 0));
  }
}
