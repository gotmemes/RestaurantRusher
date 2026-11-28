package io.github.gotmemes.restaurantrusher.config;

/**
 * Font of the arrow labels. OneConfig labels each choice with the entry at its ordinal in the
 * {@code options} of {@link RestaurantRusherConfig#labelFont}'s {@code @Dropdown}, so keep the two
 * in the same order.
 */
public enum LabelFont {
  /** The game's own font, as OneConfig's HUDs draw it. */
  MINECRAFT,
  /** OneConfig's Poppins, the font of its "Poppins" HUD option. */
  POPPINS
}
