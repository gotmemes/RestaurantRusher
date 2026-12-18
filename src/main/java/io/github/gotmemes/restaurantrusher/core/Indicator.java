package io.github.gotmemes.restaurantrusher.core;

/**
 * One seat-indicator entity as seen this tick.
 *
 * @param shown its target scale is above 0 (the server toggles indicators by scale)
 * @param number the order number an {@link IndicatorKind#ORDER_TAG} reads, else -1
 * @param glyph it is a {@code text_display} glyph (the December 2026 indicators) rather than an
 *     {@code rr:} item model; glyphs are generic private-use characters, see {@link
 *     #restaurantRush()}
 * @param scale its target scale (x), 0 when hidden
 */
public record Indicator(
    int entityId,
    IndicatorKind kind,
    double x,
    double y,
    double z,
    boolean shown,
    int number,
    boolean glyph,
    double scale) {

  /** An item-model indicator. */
  public Indicator(
      int entityId, IndicatorKind kind, double x, double y, double z, boolean shown, int number) {
    this(entityId, kind, x, y, z, shown, number, false, shown ? 1 : 0);
  }

  /** An item-model indicator that carries no order number. */
  public Indicator(int entityId, IndicatorKind kind, double x, double y, double z, boolean shown) {
    this(entityId, kind, x, y, z, shown, -1);
  }

  /**
   * Whether this entity alone shows that a Restaurant Rush round is on screen: an {@code rr:} item
   * model, an order tag, or a glyph shown at exactly the scale the game uses for it. A bare glyph
   * such as {@code U+E000} could belong to any Mineplex game's font.
   */
  public boolean restaurantRush() {
    if (!glyph || kind == IndicatorKind.ORDER_TAG) {
      return true;
    }
    double expected = kind.glyphScale();
    return shown && !Double.isNaN(expected) && Math.abs(scale - expected) <= 0.01;
  }
}
