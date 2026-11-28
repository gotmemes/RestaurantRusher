package io.github.gotmemes.restaurantrusher.core;

import java.util.List;

/**
 * What the tracker knew at the end of a tick; published for the renderers.
 *
 * @param time tracker time of the tick
 * @param active a Restaurant Rush round is running (banner seen, order bar up, or seated customers)
 * @param customers waiting customers, in seating order
 */
public record TrackerSnapshot(double time, boolean active, List<CustomerView> customers) {

  public static final TrackerSnapshot EMPTY = new TrackerSnapshot(0, false, List.of());

  public TrackerSnapshot {
    customers = List.copyOf(customers);
  }
}
