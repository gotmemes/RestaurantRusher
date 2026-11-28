package io.github.gotmemes.restaurantrusher.config;

/**
 * How the edge arrows are drawn. OneConfig labels each choice with the entry at its ordinal in the
 * {@code options} of {@link RestaurantRusherConfig#arrowStyle}'s {@code @Dropdown}, so keep the two
 * in the same order.
 */
public enum ArrowStyle {
  /**
   * An anti-aliased vector dart drawn with OneConfig's renderer; moves and turns without pixel
   * crawl.
   */
  SMOOTH,
  /** The original 16 px sprite, rotated. */
  PIXEL
}
