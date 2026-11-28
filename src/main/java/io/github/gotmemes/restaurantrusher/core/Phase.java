package io.github.gotmemes.restaurantrusher.core;

/** Where a seated customer is in the order life cycle. */
public enum Phase {
  /** Indicators exist but none is shown yet. */
  SEATED,
  /** {@code rr:alert} shown: the order must be taken within 30 s. */
  WAITING,
  /** {@code rr:speech} shown: a chef is taking the order. */
  ORDERING,
  /** Mood icon shown: the order has a number and a card timer. */
  ORDERED,
  /** The food was handed over. */
  SERVED,
  /** The order card ran out (chat {@code Order #N expired}). */
  EXPIRED,
  /** The alert hid after 30 s with no order taken. */
  LEFT
}
