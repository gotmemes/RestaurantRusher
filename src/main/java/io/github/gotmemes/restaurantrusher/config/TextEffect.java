package io.github.gotmemes.restaurantrusher.config;

/**
 * What is drawn behind label text (and the smooth arrow), in the effect colour. OneConfig labels
 * each choice with the entry at its ordinal in the {@code options} of {@link
 * RestaurantRusherConfig#labelEffect}'s {@code @Dropdown}, so keep the two in the same order.
 */
public enum TextEffect {
  NONE,
  /** A copy offset down and right, like OneConfig's HUD text shadow. */
  SHADOW,
  /** A ring all round, OneConfig's "full shadow". */
  OUTLINE
}
