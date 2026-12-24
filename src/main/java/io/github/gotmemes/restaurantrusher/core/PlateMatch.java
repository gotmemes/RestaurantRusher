package io.github.gotmemes.restaurantrusher.core;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * The customers whose whole order is on the plate you hold.
 *
 * @param seatIds every customer it can be served to
 * @param urgentSeatId the one of them with the least time left, or -1 if there are none
 */
public record PlateMatch(Set<Integer> seatIds, int urgentSeatId) {

  public static final PlateMatch NONE = new PlateMatch(Set.of(), -1);

  public PlateMatch {
    seatIds = Set.copyOf(seatIds);
  }

  /** Matches {@code held} against the orders: the same dishes and counts, in any order. */
  public static PlateMatch of(List<CustomerView> customers, double now, List<Dish> held) {
    if (held.isEmpty()) {
      return NONE;
    }
    List<Dish> plate = held.stream().sorted().toList();
    List<CustomerView> matches =
        customers.stream()
            .filter(c -> c.phase() == Phase.ORDERED)
            .filter(c -> c.dishes().stream().sorted().toList().equals(plate))
            .sorted(CustomerView.mostUrgentFirst(now))
            .toList();
    if (matches.isEmpty()) {
      return NONE;
    }
    Set<Integer> ids = matches.stream().map(CustomerView::seatId).collect(Collectors.toSet());
    return new PlateMatch(ids, matches.getFirst().seatId());
  }

  /** Whether {@code c} is left out while the plate matches someone else. */
  public boolean excludes(CustomerView c) {
    return !seatIds.isEmpty() && !seatIds.contains(c.seatId());
  }
}
