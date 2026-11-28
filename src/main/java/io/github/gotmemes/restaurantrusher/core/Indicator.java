package io.github.gotmemes.restaurantrusher.core;

/**
 * One seat-indicator entity as seen this tick.
 *
 * @param shown its target scale is above 0 (the server toggles indicators by scale)
 * @param number the order number an {@link IndicatorKind#ORDER_TAG} reads, else -1
 */
public record Indicator(
    int entityId, IndicatorKind kind, double x, double y, double z, boolean shown, int number) {

  /** An indicator that carries no order number. */
  public Indicator(int entityId, IndicatorKind kind, double x, double y, double z, boolean shown) {
    this(entityId, kind, x, y, z, shown, -1);
  }
}
