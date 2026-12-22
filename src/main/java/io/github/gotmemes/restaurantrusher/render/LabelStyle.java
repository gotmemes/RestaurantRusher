package io.github.gotmemes.restaurantrusher.render;

import io.github.gotmemes.restaurantrusher.config.LabelFont;
import io.github.gotmemes.restaurantrusher.config.RestaurantRusherConfig;
import io.github.gotmemes.restaurantrusher.config.TextEffect;

/**
 * How {@link MarkerPainter} draws text: from the mod's "Label Style" options for the arrow labels
 * ({@link #fromConfig()}), or from a OneConfig HUD's own text options for the customer list.
 *
 * @param font the Minecraft font or Poppins
 * @param effect what is drawn behind the text: nothing, a shadow or an outline
 * @param effectArgb colour of the shadow or outline
 * @param shadowDx shadow offset to the right, in label pixels (before {@code scale})
 * @param shadowDy shadow offset downwards, in label pixels (before {@code scale})
 * @param vanillaShadow Minecraft-font shadows use the game's own (text colour darkened, 1 px), as
 *     OneConfig's HUDs do, instead of {@code effectArgb} and the offset
 * @param bold draw the text bold
 * @param scale text scale (1 = the Minecraft font's own size)
 * @param background fill a box behind the text
 * @param backgroundArgb colour of that box
 * @param radius corner radius of that box in label pixels
 */
public record LabelStyle(
    LabelFont font,
    TextEffect effect,
    int effectArgb,
    float shadowDx,
    float shadowDy,
    boolean vanillaShadow,
    boolean bold,
    float scale,
    boolean background,
    int backgroundArgb,
    float radius) {

  /** This style with its text scale multiplied by {@code factor}. */
  public LabelStyle withScale(float factor) {
    return scaledTo(scale * factor);
  }

  /**
   * This style with a Minecraft-font scale rounded to a whole number of framebuffer pixels per font
   * pixel: the font is a bitmap, so any other size draws strokes of uneven thickness. Poppins is
   * smooth at every size and keeps its scale.
   */
  public LabelStyle crisp(float guiScale) {
    return font == LabelFont.MINECRAFT
        ? scaledTo(Math.max(1, Math.round(scale * guiScale)) / guiScale)
        : this;
  }

  private LabelStyle scaledTo(float newScale) {
    return newScale == scale
        ? this
        : new LabelStyle(
            font,
            effect,
            effectArgb,
            shadowDx,
            shadowDy,
            vanillaShadow,
            bold,
            newScale,
            background,
            backgroundArgb,
            radius);
  }

  /** The arrow labels' style, from the mod's "Label Style" options. */
  public static LabelStyle fromConfig() {
    return new LabelStyle(
        RestaurantRusherConfig.labelFont != null
            ? RestaurantRusherConfig.labelFont
            : LabelFont.MINECRAFT,
        RestaurantRusherConfig.labelEffect != null
            ? RestaurantRusherConfig.labelEffect
            : TextEffect.SHADOW,
        RestaurantRusherConfig.labelEffectColor != null
            ? RestaurantRusherConfig.labelEffectColor.getArgb()
            : 0xFF000000,
        1,
        1,
        false,
        RestaurantRusherConfig.labelBold,
        RestaurantRusherConfig.labelScale,
        RestaurantRusherConfig.labelBackground,
        RestaurantRusherConfig.labelBackgroundColor != null
            ? RestaurantRusherConfig.labelBackgroundColor.getArgb()
            : 0x90000000,
        RestaurantRusherConfig.labelRadius);
  }
}
