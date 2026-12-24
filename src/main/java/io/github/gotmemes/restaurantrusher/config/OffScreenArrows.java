package io.github.gotmemes.restaurantrusher.config;

/** The single choice {@link RestaurantRusherConfig#arrowsFor} replaced, to read older files. */
public enum OffScreenArrows {
  ALWAYS(true, true, true, true, true),
  YELLOW_AND_RED(false, true, true, false, false),
  RED_ONLY(false, false, true, false, false),
  NEVER(false, false, false, false, false);

  private final boolean[] picked;

  OffScreenArrows(boolean... picked) {
    this.picked = picked;
  }

  /** The same choice as {@link RestaurantRusherConfig#arrowsFor} flags. */
  public boolean[] picked() {
    return picked.clone();
  }
}
