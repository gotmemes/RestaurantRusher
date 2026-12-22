package io.github.gotmemes.restaurantrusher.config;

import io.github.gotmemes.restaurantrusher.core.Urgency;

/**
 * Which customers you can't see get an arrow: at the screen edge in third person, on the ring
 * around the crosshair in first person. Customers you can see keep their label over the seat either
 * way. OneConfig labels each choice with the entry at its ordinal in the {@code options} of {@link
 * RestaurantRusherConfig#offScreenArrows}'s {@code @Dropdown}, so keep the two in the same order.
 */
public enum OffScreenArrows {
  /** Every customer you can't see, neutral ones (ordering, time not known yet) included. */
  ALWAYS,
  /** Only customers at yellow or red. */
  YELLOW_AND_RED,
  /** Only customers at red. */
  RED_ONLY,
  /** None: only the labels over the seats you can see. */
  NEVER;

  /** Whether a customer you can't see at {@code urgency} ({@code null} = neutral) gets an arrow. */
  public boolean shows(Urgency urgency) {
    return switch (this) {
      case ALWAYS -> true;
      case YELLOW_AND_RED -> urgency == Urgency.YELLOW || urgency == Urgency.RED;
      case RED_ONLY -> urgency == Urgency.RED;
      case NEVER -> false;
    };
  }
}
